package com.yupi.springbootinit.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.yupi.springbootinit.cache.LoginTokenManager;
import com.yupi.springbootinit.cache.WxSession;
import com.yupi.springbootinit.cache.WxSessionCache;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.config.WxMiniProperties;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.manager.WxMiniManager;
import com.yupi.springbootinit.manager.WxMiniSession;
import com.yupi.springbootinit.mapper.UserMapper;
import com.yupi.springbootinit.model.context.UserContext;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniBindRequest;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniLoginRequest;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniPhoneRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.UserRoleEnum;
import com.yupi.springbootinit.model.vo.WxMiniBindVO;
import com.yupi.springbootinit.model.vo.WxMiniLoginVO;
import com.yupi.springbootinit.model.vo.WxMiniPhoneVO;
import com.yupi.springbootinit.model.vo.WxMiniSessionVO;
import com.yupi.springbootinit.model.vo.WxMiniUserVO;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.service.WxMiniAuthService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 小程序认证服务实现（R8）
 * <p>
 * 约束：session_key 只进 Redis（WxSessionCache），绝不入库/入日志/出接口；
 * 登录外部调用在 DB 事务外，建号/重查每轮新事务避免 RR 快照看不到并发提交行；
 * 绑定合并只做列级条件更新，禁止 updateById 全字段覆盖。
 *
 * @author campus-activity
 */
@Slf4j
@Service
public class WxMiniAuthServiceImpl implements WxMiniAuthService {

    private static final String CODE_KEY_PREFIX = "casp:wx:code:";

    private static final String BIND_KEY_PREFIX = "casp:wx:bind:fail:";

    private static final String BIND_LOCK_KEY_PREFIX = "casp:wx:bind:lock:";

    private static final int MAX_CODE_LENGTH = 128;

    private static final int MAX_STUDENT_NO_LENGTH = 32;

    private static final int MAX_PASSWORD_LENGTH = 128;

    private static final int MAX_ACCOUNT_KEY_LENGTH = 64;

    private static final int MAX_CONCURRENT_RETRY = 3;

    @Resource
    private WxMiniProperties wxMiniProperties;

    @Resource
    private WxMiniManager wxMiniManager;

    @Resource
    private UserService userService;

    @Resource
    private UserMapper userMapper;

    @Resource
    private LoginTokenManager loginTokenManager;

    @Resource
    private WxSessionCache wxSessionCache;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private PasswordEncoder passwordEncoder;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Override
    public WxMiniLoginVO login(WxMiniLoginRequest request) {
        checkEnabled();
        String code = request == null ? null : request.getCode();
        if (StringUtils.isBlank(code)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "登录 code 不能为空");
        }
        code = code.trim();
        if (code.length() > MAX_CODE_LENGTH) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "登录 code 过长");
        }
        // 1. 防重放：同一 code 仅允许通过一次
        String replayKey = CODE_KEY_PREFIX + code;
        Boolean first = stringRedisTemplate.opsForValue().setIfAbsent(replayKey, "1",
                wxMiniProperties.getLoginCodeTtl(), TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(first)) {
            throw new BusinessException(ErrorCode.WX_CODE_INVALID, "登录 code 无效或已使用");
        }
        // 2. 微信侧换取身份（外部调用，DB 事务外）
        WxMiniSession wxSession = wxMiniManager.code2Session(code);
        if (wxSession == null || StringUtils.isBlank(wxSession.getOpenId())) {
            throw new BusinessException(ErrorCode.WX_OPENID_MISSING);
        }
        if (StringUtils.isBlank(wxSession.getSessionKey())) {
            throw new BusinessException(ErrorCode.WX_SESSION_ERROR);
        }
        String openId = wxSession.getOpenId();
        String unionId = StringUtils.trimToNull(wxSession.getUnionId());
        // 3. DB 事务内归一化账号（每次重试使用新事务，解决并发唯一键冲突后重查可见性）
        User user = resolveOrCreateUser(openId, unionId);
        // 4. 签发 token 与 Redis 会话
        String token = loginTokenManager.createToken(user.getId());
        wxSessionCache.save(token, user.getId(), openId, unionId, wxSession.getSessionKey());
        WxMiniLoginVO vo = buildLoginVO(token, user);
        log.info("wx mini login success, userId = {}", user.getId());
        return vo;
    }

    @Override
    public WxMiniPhoneVO getPhone(WxMiniPhoneRequest request, String loginToken) {
        checkEnabled();
        String code = request == null ? null : request.getCode();
        if (StringUtils.isBlank(code)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "手机号 code 不能为空");
        }
        code = code.trim();
        if (code.length() > MAX_CODE_LENGTH) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "手机号 code 过长");
        }
        User currentUser = resolveTokenUser(loginToken);
        String rawPhone = wxMiniManager.getPhoneNumber(code);
        if (StringUtils.isBlank(rawPhone)) {
            throw new BusinessException(ErrorCode.WX_CODE_INVALID, "手机号获取失败");
        }
        log.info("wx mini phone fetched, userId = {}", currentUser.getId());
        return new WxMiniPhoneVO(maskPhone(rawPhone));
    }

    @Override
    public WxMiniBindVO bind(WxMiniBindRequest request, String loginToken) {
        checkEnabled();
        if (request == null || StringUtils.isBlank(request.getStudentNo()) || StringUtils.isBlank(request.getPassword())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "学号和密码不能为空");
        }
        String studentNo = request.getStudentNo().trim();
        String password = request.getPassword();
        if (studentNo.length() > MAX_STUDENT_NO_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "学号或密码格式非法");
        }
        User currentUser = resolveTokenUser(loginToken);
        Long currentUserId = currentUser.getId();
        // 失败限流维度为「用户输入的学号账户」：同一账户 5 次密码错误锁定 5 分钟，到期自动解锁
        String accountKey = normalizeAccountKey(studentNo);
        if (isBindLocked(accountKey)) {
            throw new BusinessException(ErrorCode.BIND_FAILED,
                    "密码错误次数过多，请 " + resolveLockRemainMinutes(accountKey) + " 分钟后再试");
        }
        // 目标必须是唯一有效的普通用户（按账号或学号匹配）
        LambdaQueryWrapper<User> targetQuery = new LambdaQueryWrapper<>();
        targetQuery.eq(User::getUserRole, UserRoleEnum.USER.getValue())
                .and(wrapper -> wrapper.eq(User::getUserAccount, studentNo)
                        .or()
                        .eq(User::getStudentNo, studentNo));
        List<User> candidates = userService.list(targetQuery);
        if (candidates == null || candidates.size() != 1) {
            recordBindFailure(accountKey);
            log.info("wx mini bind failed, userId = {}, reason = target_not_unique", currentUserId);
            throw new BusinessException(ErrorCode.BIND_FAILED);
        }
        User target = candidates.get(0);
        if (!userService.matchesLoginPassword(target, password)) {
            recordBindFailure(accountKey);
            log.info("wx mini bind failed, userId = {}, reason = password", currentUserId);
            throw new BusinessException(ErrorCode.BIND_FAILED);
        }
        clearBindFailures(accountKey);

        WxSession session = wxSessionCache.get(loginToken);
        if (session == null || StringUtils.isBlank(session.getOpenId())) {
            throw new BusinessException(ErrorCode.WX_SESSION_ERROR);
        }
        String openId = session.getOpenId();
        String unionId = session.getUnionId();
        Long targetUserId = target.getId();

        // 已绑定同一微信：幂等返回
        if (currentUserId.equals(targetUserId) && openId.equals(target.getMiniOpenId())) {
            return new WxMiniBindVO(targetUserId);
        }
        // F6 D-6（OBS-F5-02）：当前用户已绑定（已有提交人身份）时禁止再绑定其他账号，避免原账号被软删/改绑；
        // 微信登录自动创建的临时占位账号（wx_ 前缀且未绑定学号）仍允许首次绑定走 mergeBind 合并
        if (!currentUserId.equals(targetUserId)
                && (StringUtils.isNotBlank(currentUser.getStudentNo())
                        || (StringUtils.isNotBlank(currentUser.getMiniOpenId())
                                && !isWxTempAccount(currentUser)))) {
            throw new BusinessException(ErrorCode.WX_ACCOUNT_BOUND);
        }
        if (StringUtils.isNotBlank(target.getMiniOpenId()) && !openId.equals(target.getMiniOpenId())) {
            throw new BusinessException(ErrorCode.STUDENT_NO_BOUND);
        }
        if (StringUtils.isNotBlank(target.getUnionId()) && StringUtils.isNotBlank(unionId)
                && !unionId.equals(target.getUnionId())) {
            throw new BusinessException(ErrorCode.WX_ACCOUNT_BOUND);
        }
        boolean fillUnionId = StringUtils.isNotBlank(unionId) && StringUtils.isBlank(target.getUnionId());
        try {
            transactionTemplate.execute(status -> {
                mergeBind(currentUserId, targetUserId, openId, unionId, fillUnionId);
                return null;
            });
        } catch (DuplicateKeyException e) {
            if (StringUtils.containsIgnoreCase(e.getMessage(), "unionId")) {
                throw new BusinessException(ErrorCode.WX_ACCOUNT_BOUND);
            }
            throw new BusinessException(ErrorCode.STUDENT_NO_BOUND);
        }
        // 事务提交后再迁移 Redis（避免回滚后缓存不一致）
        loginTokenManager.rebind(loginToken, currentUserId, targetUserId);
        wxSessionCache.updateUserId(loginToken, targetUserId, openId, unionId);
        log.info("wx mini bind success, fromUserId = {}, targetUserId = {}", currentUserId, targetUserId);
        return new WxMiniBindVO(targetUserId);
    }

    @Override
    public WxMiniSessionVO getSession(String loginToken) {
        checkEnabled();
        User user = resolveTokenUser(loginToken);
        WxMiniSessionVO vo = new WxMiniSessionVO();
        vo.setUserId(user.getId());
        vo.setNeedBind(StringUtils.isBlank(user.getStudentNo()));
        return vo;
    }

    @Override
    public boolean logout(String loginToken) {
        checkEnabled();
        if (StringUtils.isBlank(loginToken)) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        Long userId = loginTokenManager.getUserId(loginToken);
        if (userId == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        wxSessionCache.remove(loginToken);
        loginTokenManager.removeToken(loginToken);
        UserContext.clear();
        log.info("wx mini logout success, userId = {}", userId);
        return true;
    }

    /**
     * 开关关闭时全部 /wx/** 拒绝
     */
    private void checkEnabled() {
        if (!wxMiniProperties.isEnabled()) {
            throw new BusinessException(ErrorCode.WX_DISABLED);
        }
    }

    /**
     * 仅通过 X-Login-Token 解析有效用户（不接受 session 兜底）
     */
    private User resolveTokenUser(String loginToken) {
        if (StringUtils.isBlank(loginToken)) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        Long userId = loginTokenManager.getUserId(loginToken);
        if (userId == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        User user = userService.getById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        if (UserRoleEnum.BAN.getValue().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "该用户已被封，禁止访问");
        }
        return user;
    }

    /**
     * 登录账号解析：unionId → miniOpenId → 新建；每轮重试由外层开启新事务
     */
    private User resolveOrCreateUser(String openId, String unionId) {
        for (int attempt = 0; attempt < MAX_CONCURRENT_RETRY; attempt++) {
            final int currentAttempt = attempt;
            try {
                User resolved = transactionTemplate.execute(status -> resolveOrCreateInTx(openId, unionId, currentAttempt));
                if (resolved != null) {
                    return resolved;
                }
            } catch (DuplicateKeyException e) {
                log.info("wx mini login unique conflict, retry attempt = {}", attempt + 1);
            }
        }
        throw new BusinessException(ErrorCode.CONCURRENT_ERROR);
    }

    private User resolveOrCreateInTx(String openId, String unionId, int attempt) {
        if (StringUtils.isNotBlank(unionId)) {
            User active = userService.getOne(new LambdaQueryWrapper<User>()
                    .eq(User::getUnionId, unionId), false);
            if (active != null) {
                return prepareExisting(active, openId, unionId);
            }
            User deleted = userMapper.selectByUnionIdIncludingDeleted(unionId);
            if (deleted != null) {
                if (deleted.getDeleteTime() != null) {
                    throw new BusinessException(ErrorCode.ACCOUNT_CANCELLED);
                }
                return prepareExisting(deleted, openId, unionId);
            }
        }
        User active = userService.getOne(new LambdaQueryWrapper<User>()
                .eq(User::getMiniOpenId, openId), false);
        if (active != null) {
            return prepareExisting(active, openId, unionId);
        }
        User deleted = userMapper.selectByMiniOpenIdIncludingDeleted(openId);
        if (deleted != null) {
            if (deleted.getDeleteTime() != null) {
                throw new BusinessException(ErrorCode.ACCOUNT_CANCELLED);
            }
            return prepareExisting(deleted, openId, unionId);
        }
        // 新建临时小程序账号（随机 BCrypt 口令，等绑定学号后归并）
        User newUser = new User();
        newUser.setUserAccount(generateWxAccount(openId, attempt));
        newUser.setUserPassword(passwordEncoder.encode(UUID.randomUUID().toString().replace("-", "")));
        newUser.setUserRole(UserRoleEnum.USER.getValue());
        newUser.setMiniOpenId(openId);
        if (StringUtils.isNotBlank(unionId)) {
            newUser.setUnionId(unionId);
        }
        boolean saved = userService.save(newUser);
        if (!saved) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "创建小程序用户失败");
        }
        return newUser;
    }

    private User prepareExisting(User user, String openId, String unionId) {
        if (UserRoleEnum.BAN.getValue().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "该用户已被封，禁止登录");
        }
        boolean needFillMini = StringUtils.isBlank(user.getMiniOpenId()) && StringUtils.isNotBlank(openId);
        boolean needFillUnion = StringUtils.isBlank(user.getUnionId()) && StringUtils.isNotBlank(unionId);
        if (!needFillMini && !needFillUnion) {
            return user;
        }
        LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<>();
        update.eq(User::getId, user.getId()).set(User::getUpdateTime, new Date());
        if (needFillMini) {
            update.set(User::getMiniOpenId, openId).isNull(User::getMiniOpenId);
        }
        if (needFillUnion) {
            update.set(User::getUnionId, unionId).isNull(User::getUnionId);
        }
        boolean updated = userService.update(update);
        if (updated) {
            if (needFillMini) {
                user.setMiniOpenId(openId);
            }
            if (needFillUnion) {
                user.setUnionId(unionId);
            }
        } else {
            log.info("wx mini login fill openid skipped by concurrent update, userId = {}", user.getId());
        }
        return user;
    }

    private String generateWxAccount(String openId, int attempt) {
        if (attempt == 0) {
            String suffix = openId.length() > 8 ? openId.substring(openId.length() - 8) : openId;
            return "wx_" + suffix;
        }
        return "wx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private WxMiniLoginVO buildLoginVO(String token, User user) {
        WxMiniUserVO userVO = new WxMiniUserVO();
        userVO.setId(user.getId());
        userVO.setUserName(user.getUserName());
        userVO.setUserAvatar(user.getUserAvatar());
        userVO.setUserRole(user.getUserRole());
        userVO.setStudentNo(user.getStudentNo());
        WxMiniLoginVO vo = new WxMiniLoginVO();
        vo.setLoginToken(token);
        vo.setUserId(user.getId());
        vo.setNeedBind(StringUtils.isBlank(user.getStudentNo()));
        vo.setNeedPhone(StringUtils.isBlank(user.getUserPhone()));
        vo.setUserInfo(userVO);
        return vo;
    }

    /**
     * 是否为微信登录自动创建的临时占位账号（wx_ 前缀且尚未绑定学号）
     */
    private boolean isWxTempAccount(User user) {
        return StringUtils.startsWith(user.getUserAccount(), "wx_")
                && StringUtils.isBlank(user.getStudentNo());
    }

    /**
     * 账户失败计数键是否已锁定（锁键带 TTL，Redis 到期即自动解锁）
     */
    private boolean isBindLocked(String accountKey) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(BIND_LOCK_KEY_PREFIX + accountKey));
    }

    /**
     * 剩余锁定分钟数（向上取整，最小 1 分钟）
     */
    private long resolveLockRemainMinutes(String accountKey) {
        Long seconds = stringRedisTemplate.getExpire(BIND_LOCK_KEY_PREFIX + accountKey, TimeUnit.SECONDS);
        if (seconds == null || seconds <= 0L) {
            return 1L;
        }
        return (seconds + 59L) / 60L;
    }

    /**
     * 记录一次绑定失败：窗口内计数，达到阈值时写入带 TTL 的锁定键并清理计数键
     */
    private void recordBindFailure(String accountKey) {
        String failKey = BIND_KEY_PREFIX + accountKey;
        Long count = stringRedisTemplate.opsForValue().increment(failKey);
        if (count == null) {
            return;
        }
        if (count == 1L) {
            stringRedisTemplate.expire(failKey, wxMiniProperties.getBindLockTtl(), TimeUnit.SECONDS);
        }
        if (count >= wxMiniProperties.getBindMaxFail()) {
            stringRedisTemplate.opsForValue().set(BIND_LOCK_KEY_PREFIX + accountKey, "1",
                    wxMiniProperties.getBindLockTtl(), TimeUnit.SECONDS);
            stringRedisTemplate.delete(failKey);
            log.warn("wx mini bind locked, lockTtlSeconds = {}", wxMiniProperties.getBindLockTtl());
        }
    }

    /**
     * 绑定成功：清空账户失败计数与锁定键
     */
    private void clearBindFailures(String accountKey) {
        stringRedisTemplate.delete(BIND_KEY_PREFIX + accountKey);
        stringRedisTemplate.delete(BIND_LOCK_KEY_PREFIX + accountKey);
    }

    /**
     * 账户键规范化：去首尾空白 + 小写 + 截断，避免大小写/空白变体绕过同一账户计数
     */
    private String normalizeAccountKey(String account) {
        String normalized = StringUtils.trimToEmpty(account).toLowerCase(Locale.ROOT);
        return StringUtils.left(normalized, MAX_ACCOUNT_KEY_LENGTH);
    }

    /**
     * 绑定合并：清理并逻辑删除临时占位账号，目标账号仅补写 openid/unionId（条件列更新）
     */
    private void mergeBind(Long currentUserId, Long targetUserId, String openId, String unionId, boolean fillUnionId) {
        Date now = new Date();
        if (!currentUserId.equals(targetUserId)) {
            LambdaUpdateWrapper<User> clear = new LambdaUpdateWrapper<>();
            clear.eq(User::getId, currentUserId)
                    .eq(User::getMiniOpenId, openId)
                    .isNull(User::getDeleteTime)
                    .set(User::getMiniOpenId, null)
                    .set(User::getUnionId, null)
                    .set(User::getDeleteTime, now)
                    .set(User::getUpdateTime, now);
            int cleared = userMapper.update(null, clear);
            if (cleared != 1) {
                throw new BusinessException(ErrorCode.WX_SESSION_ERROR, "账号状态已变化，请重新登录");
            }
        }
        LambdaUpdateWrapper<User> update = new LambdaUpdateWrapper<>();
        update.eq(User::getId, targetUserId)
                .isNull(User::getDeleteTime)
                .set(User::getMiniOpenId, openId)
                .set(User::getUpdateTime, now)
                .isNull(User::getMiniOpenId);
        if (fillUnionId) {
            update.set(User::getUnionId, unionId).isNull(User::getUnionId);
        }
        int updated = userMapper.update(null, update);
        if (updated != 1) {
            throw new BusinessException(ErrorCode.STUDENT_NO_BOUND);
        }
    }

    private String maskPhone(String phone) {
        if (phone.length() < 7) {
            return "***";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
