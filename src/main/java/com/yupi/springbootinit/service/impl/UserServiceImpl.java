package com.yupi.springbootinit.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.springbootinit.aop.LoginTokenInterceptor;
import com.yupi.springbootinit.cache.LoginAttemptManager;
import com.yupi.springbootinit.cache.LoginTokenManager;
import com.yupi.springbootinit.cache.WxSessionCache;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.CommonConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.UserMapper;
import com.yupi.springbootinit.model.context.UserContext;
import com.yupi.springbootinit.model.dto.user.UserQueryRequest;
import com.yupi.springbootinit.model.dto.user.UserUpdateMyRequest;
import com.yupi.springbootinit.model.dto.user.UserUpdateRequest;
import com.yupi.springbootinit.model.entity.OperationLog;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.UserRoleEnum;
import com.yupi.springbootinit.model.vo.LoginUserVO;
import com.yupi.springbootinit.model.vo.UserVO;
import com.yupi.springbootinit.service.OperationLogService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.utils.NetUtils;
import com.yupi.springbootinit.utils.SqlUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.yupi.springbootinit.constant.UserConstant.USER_LOGIN_STATE;

/**
 * 用户服务实现
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@Service
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    /**
     * 存量口令前缀：历史密文为 md5(前缀 + 明文)，仅用于登录时的兼容校验。
     * 校验通过后立即用 BCrypt 覆盖，登录一次即完成升级。
     */
    private static final String LEGACY_PASSWORD_PREFIX = "yupi";

    /**
     * 存量 MD5 密文长度
     */
    private static final int LEGACY_PASSWORD_LENGTH = 32;

    /**
     * 用户分页可排序字段白名单（前端字段名与驼峰列名同名；未列入字段禁止排序）
     */
    private static final Set<String> SORT_FIELD_WHITELIST = new HashSet<>(Arrays.asList(
            "id", "userName", "studentNo", "userRole", "createTime", "updateTime"));

    /**
     * 个人资料字段上限（与 user 表列宽一致，SEC-06）
     */
    private static final int MAX_USER_NAME_LENGTH = 64;
    private static final int MAX_USER_AVATAR_LENGTH = 512;
    private static final int MAX_USER_PROFILE_LENGTH = 512;
    private static final int MAX_STUDENT_NO_LENGTH = 32;
    private static final int MAX_USER_COLLEGE_LENGTH = 64;
    private static final int MAX_USER_CLASS_LENGTH = 64;
    private static final int MAX_USER_PHONE_LENGTH = 20;

    /**
     * 手机号格式（中国大陆 11 位：1[3-9] 开头，SEC-06）
     */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    @Resource
    private PasswordEncoder passwordEncoder;

    @Resource
    private LoginTokenManager loginTokenManager;

    @Resource
    private WxSessionCache wxSessionCache;

    @Resource
    private LoginAttemptManager loginAttemptManager;

    @Resource
    private OperationLogService operationLogService;

    /**
     * 角色变更日志 JSON 序列化（独立实例，不依赖 MVC 配置）
     */
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public long userRegister(String userAccount, String userPassword, String checkPassword) {
        // 1. 校验
        if (StringUtils.isAnyBlank(userAccount, userPassword, checkPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if (userAccount.length() < 4) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户账号过短");
        }
        if (userPassword.length() < 8 || checkPassword.length() < 8) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户密码过短");
        }
        // 密码和校验密码相同
        if (!userPassword.equals(checkPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "两次输入的密码不一致");
        }
        synchronized (userAccount.intern()) {
            // 账户不能重复
            QueryWrapper<User> queryWrapper = new QueryWrapper<>();
            queryWrapper.eq("userAccount", userAccount);
            long count = this.baseMapper.selectCount(queryWrapper);
            if (count > 0) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号重复");
            }
            // 2. 加密
            String encryptPassword = passwordEncoder.encode(userPassword);
            // 3. 插入数据（注册固定为普通用户角色，不依赖库默认值）
            User user = new User();
            user.setUserAccount(userAccount);
            user.setUserPassword(encryptPassword);
            user.setUserRole(UserRoleEnum.USER.getValue());
            boolean saveResult = this.save(user);
            if (!saveResult) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "注册失败，数据库错误");
            }
            return user.getId();
        }
    }

    @Override
    public LoginUserVO userLogin(String userAccount, String userPassword, HttpServletRequest request) {
        // 1. 校验
        if (StringUtils.isAnyBlank(userAccount, userPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "参数为空");
        }
        if (userAccount.length() < 4) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号错误");
        }
        // SEC-05：登录失败限流（账号 + IP 双维度），锁定期间即使口令正确也拒绝
        String clientIp = NetUtils.getIpAddress(request);
        if (loginAttemptManager.isAccountLocked(userAccount) || loginAttemptManager.isIpLocked(clientIp)) {
            log.warn("user login rejected by failure lock");
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "登录失败次数过多，请稍后再试");
        }
        // 登录只校验非空：存量账号存在短口令，长度策略仅在注册时约束
        // 2. 按账号查询后校验口令（BCrypt，兼容存量 MD5 并自动升级）
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("userAccount", userAccount);
        User user = this.baseMapper.selectOne(queryWrapper);
        if (user == null || !matchesLoginPassword(user, userPassword)) {
            loginAttemptManager.recordFailure(userAccount, clientIp);
            log.info("user login failed, userAccount cannot match userPassword");
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户不存在或密码错误");
        }
        // 被封号，禁止登录
        if (UserRoleEnum.BAN.getValue().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "该用户已被封，禁止登录");
        }
        // 登录成功：清除该账号失败计数（IP 计数保留，避免跨账号猜测借成功登录重置）
        loginAttemptManager.clearAccountFailures(userAccount);
        // 3. 记录用户的登录态：session 通道保持不变（老前端只带 cookie 仍可用）
        request.getSession().setAttribute(USER_LOGIN_STATE, user);
        // 4. 签发 token，供小程序/H5 走 header 通道（同一请求中 token 优先于 session）
        LoginUserVO loginUserVO = this.getLoginUserVO(user);
        loginUserVO.setLoginToken(loginTokenManager.createToken(user.getId()));
        return loginUserVO;
    }

    /**
     * 校验明文口令与库中密文是否匹配
     * <p>
     * 存量密文为 32 位十六进制 MD5，校验通过后立即改写为 BCrypt，实现「登录一次即完成升级」。
     *
     * @param user          库中用户（含 id 与密文）
     * @param rawPassword   明文口令
     * @return 是否匹配
     */
    @Override
    public boolean matchesLoginPassword(User user, String rawPassword) {
        String encryptedPassword = user.getUserPassword();
        if (StringUtils.isBlank(encryptedPassword)) {
            return false;
        }
        if (!isLegacyMd5(encryptedPassword)) {
            return passwordEncoder.matches(rawPassword, encryptedPassword);
        }
        String legacyCipher = DigestUtil.md5Hex(LEGACY_PASSWORD_PREFIX + rawPassword);
        if (!legacyCipher.equalsIgnoreCase(encryptedPassword)) {
            return false;
        }
        // 存量 MD5 校验通过：立即用 BCrypt 覆盖该用户密码
        User upgradeUser = new User();
        upgradeUser.setId(user.getId());
        upgradeUser.setUserPassword(passwordEncoder.encode(rawPassword));
        boolean upgraded = this.updateById(upgradeUser);
        if (upgraded) {
            user.setUserPassword(upgradeUser.getUserPassword());
            log.info("user password upgraded to BCrypt, userId = {}", user.getId());
        }
        return true;
    }

    /**
     * 是否为存量 MD5 密文（32 位十六进制）
     *
     * @param encryptedPassword 密文
     * @return 是否存量密文
     */
    private boolean isLegacyMd5(String encryptedPassword) {
        if (encryptedPassword.length() != LEGACY_PASSWORD_LENGTH) {
            return false;
        }
        for (int i = 0; i < encryptedPassword.length(); i++) {
            char c = encryptedPassword.charAt(i);
            boolean isHex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!isHex) {
                return false;
            }
        }
        return true;
    }

    /**
     * 获取当前登录用户（双通道：token 优先，session 兜底）
     *
     * @param request 当前请求
     * @return 当前登录用户
     */
    @Override
    public User getLoginUser(HttpServletRequest request) {
        User currentUser = resolveTokenUser(request);
        if (currentUser == null) {
            currentUser = resolveSessionUser(request);
        }
        if (currentUser == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        return currentUser;
    }

    /**
     * 获取当前登录用户（允许未登录）
     *
     * @param request 当前请求
     * @return 当前登录用户，未登录时返回 null
     */
    @Override
    public User getLoginUserPermitNull(HttpServletRequest request) {
        User currentUser = resolveTokenUser(request);
        if (currentUser == null) {
            currentUser = resolveSessionUser(request);
        }
        return currentUser;
    }

    /**
     * 仅解析登录态（供全局角色权限中间件使用）
     * <p>
     * token 通道优先（{@link UserContext} 或 X-Login-Token），session 通道兜底（不创建新会话）；
     * 不做封禁校验、不抛 40100，角色合法性与封禁判定由中间件统一完成。
     *
     * @param request 当前请求
     * @return 当前登录用户；未登录返回 null
     */
    @Override
    public User getAuthUserPermitNull(HttpServletRequest request) {
        Long tokenUserId = UserContext.getUserId();
        if (tokenUserId == null) {
            try {
                tokenUserId = loginTokenManager.getUserId(
                        request.getHeader(LoginTokenInterceptor.LOGIN_TOKEN_HEADER));
            } catch (Exception e) {
                log.error("login token channel unavailable: {}", e.getMessage());
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "登录服务暂不可用，请稍后重试");
            }
        }
        if (tokenUserId != null) {
            return this.getById(tokenUserId);
        }
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object userObj = session.getAttribute(USER_LOGIN_STATE);
        if (!(userObj instanceof User)) {
            return null;
        }
        User sessionUser = (User) userObj;
        if (sessionUser.getId() == null) {
            return null;
        }
        return this.getById(sessionUser.getId());
    }

    /**
     * token 通道：拦截器已解析时直接复用 {@link UserContext}，避免重复访问 Redis
     *
     * @param request 请求
     * @return 用户；token 不存在时返回 null
     */
    private User resolveTokenUser(HttpServletRequest request) {
        Long tokenUserId = UserContext.getUserId();
        if (tokenUserId == null) {
            try {
                tokenUserId = loginTokenManager.getUserId(request.getHeader(LoginTokenInterceptor.LOGIN_TOKEN_HEADER));
            } catch (Exception e) {
                // Redis 不可用：token 通道快速失败并返回结构化错误，不降级为"放行"（避免鉴权被绕过）
                log.error("login token channel unavailable: {}", e.getMessage());
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "登录服务暂不可用，请稍后重试");
            }
        }
        if (tokenUserId == null) {
            return null;
        }
        User user = this.getById(tokenUserId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        checkLoginable(user);
        return user;
    }

    /**
     * session 通道：保持改造前的行为，仅新增封禁校验
     *
     * @param request 请求
     * @return 用户；未登录或已被删除时返回 null
     */
    private User resolveSessionUser(HttpServletRequest request) {
        Object userObj = request.getSession().getAttribute(USER_LOGIN_STATE);
        User sessionUser = (User) userObj;
        if (sessionUser == null || sessionUser.getId() == null) {
            return null;
        }
        User user = this.getById(sessionUser.getId());
        if (user == null) {
            return null;
        }
        checkLoginable(user);
        return user;
    }

    /**
     * 登录态可用性校验：控制器接口的 token 通道封禁由全局角色权限中间件统一拦截，此处兜底
     *
     * @param user 用户
     */
    private void checkLoginable(User user) {
        if (UserRoleEnum.BAN.getValue().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "该用户已被封，禁止访问");
        }
    }

    /**
     * 是否为管理员
     *
     * @param request 当前请求
     * @return 是否为管理员
     */
    @Override
    public boolean isAdmin(HttpServletRequest request) {
        // 双通道兼容（token 优先，session 兜底），修复仅读 session 导致 token 通道失效的问题（TD-15）
        return isAdmin(getLoginUserPermitNull(request));
    }

    @Override
    public boolean isAdmin(User user) {
        return user != null && UserRoleEnum.ADMIN.getValue().equals(user.getUserRole());
    }

    /**
     * 用户注销
     *
     * @param request 当前请求
     * @return 是否注销成功
     */
    @Override
    public boolean userLogout(HttpServletRequest request) {
        String token = request.getHeader(LoginTokenInterceptor.LOGIN_TOKEN_HEADER);
        Object userObj = request.getSession().getAttribute(USER_LOGIN_STATE);
        if (userObj == null && StringUtils.isBlank(token)) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        // 双通道同时失效：session 属性 + Redis token + 小程序会话缓存 + 线程上下文
        request.getSession().removeAttribute(USER_LOGIN_STATE);
        loginTokenManager.removeToken(token);
        wxSessionCache.remove(token);
        UserContext.clear();
        return true;
    }

    @Override
    public LoginUserVO getLoginUserVO(User user) {
        if (user == null) {
            return null;
        }
        LoginUserVO loginUserVO = new LoginUserVO();
        BeanUtils.copyProperties(user, loginUserVO);
        return loginUserVO;
    }

    @Override
    public UserVO getUserVO(User user) {
        if (user == null) {
            return null;
        }
        UserVO userVO = new UserVO();
        BeanUtils.copyProperties(user, userVO);
        return userVO;
    }

    @Override
    public UserVO getUserVO(User user, User viewer) {
        if (user == null) {
            return null;
        }
        UserVO userVO = this.getUserVO(user);
        boolean isSelf = viewer != null && viewer.getId() != null && viewer.getId().equals(user.getId());
        if (!isSelf && !isAdmin(viewer)) {
            // 非本人且非管理员：仅保留最小公开字段，避免学号/学院/班级/手机号泄露
            userVO.setStudentNo(null);
            userVO.setUserCollege(null);
            userVO.setUserClass(null);
            userVO.setUserPhone(null);
            userVO.setCreateTime(null);
        }
        return userVO;
    }

    @Override
    public List<UserVO> getUserVO(List<User> userList) {
        if (CollUtil.isEmpty(userList)) {
            return new ArrayList<>();
        }
        return userList.stream().map(this::getUserVO).collect(Collectors.toList());
    }

    @Override
    public QueryWrapper<User> getQueryWrapper(UserQueryRequest userQueryRequest) {
        if (userQueryRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请求参数为空");
        }
        Long id = userQueryRequest.getId();
        String miniOpenId = userQueryRequest.getMiniOpenId();
        String studentNo = userQueryRequest.getStudentNo();
        String userName = userQueryRequest.getUserName();
        String userCollege = userQueryRequest.getUserCollege();
        String userClass = userQueryRequest.getUserClass();
        String userProfile = userQueryRequest.getUserProfile();
        String userRole = userQueryRequest.getUserRole();
        String sortField = userQueryRequest.getSortField();
        String sortOrder = userQueryRequest.getSortOrder();
        QueryWrapper<User> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq(id != null, "id", id);
        // 小程序 openid 仅管理端排障使用，精确匹配
        queryWrapper.eq(StringUtils.isNotBlank(miniOpenId), "miniOpenId", miniOpenId);
        queryWrapper.eq(StringUtils.isNotBlank(studentNo), "studentNo", studentNo);
        queryWrapper.like(StringUtils.isNotBlank(userName), "userName", userName);
        queryWrapper.like(StringUtils.isNotBlank(userCollege), "userCollege", userCollege);
        queryWrapper.like(StringUtils.isNotBlank(userClass), "userClass", userClass);
        queryWrapper.like(StringUtils.isNotBlank(userProfile), "userProfile", userProfile);
        queryWrapper.eq(StringUtils.isNotBlank(userRole), "userRole", userRole);
        // 排序：先过非法字符校验，再命中字段白名单；非法/非白名单回落 id ASC，保证分页稳定
        if (SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)) {
            queryWrapper.orderBy(true, isAscOrder(sortOrder), sortField);
        } else {
            queryWrapper.orderByAsc("id");
        }
        return queryWrapper;
    }

    @Override
    public boolean resetPassword(Long userId, String rawPassword) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户 id 非法");
        }
        if (StringUtils.isBlank(rawPassword) || rawPassword.length() < 8) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "新口令长度不能少于 8 位");
        }
        if (this.getById(userId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "用户不存在");
        }
        // 只更新口令列，其余字段不动（避免全字段覆盖造成并发写丢失）
        User updateUser = new User();
        updateUser.setId(userId);
        updateUser.setUserPassword(passwordEncoder.encode(rawPassword));
        boolean result = this.updateById(updateUser);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "重置口令失败");
        // TD-14：改密后立即吊销该用户最新 token 及小程序会话
        String revokedToken = loginTokenManager.revokeByUserId(userId);
        if (StringUtils.isNotBlank(revokedToken)) {
            wxSessionCache.remove(revokedToken);
        }
        log.info("user password reset by admin, userId = {}", userId);
        return true;
    }

    @Override
    public boolean updateUserBan(Long userId, boolean banned) {
        return updateUserBan(userId, banned, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateUserBan(Long userId, boolean banned, User operator) {
        ThrowUtils.throwIf(userId == null || userId <= 0, ErrorCode.PARAMS_ERROR, "用户 id 非法");
        User existUser = this.getById(userId);
        ThrowUtils.throwIf(existUser == null, ErrorCode.NOT_FOUND_ERROR, "用户不存在");
        ThrowUtils.throwIf(Long.valueOf(1L).equals(userId), ErrorCode.PARAMS_ERROR, "不能封禁超级管理员账号");
        ThrowUtils.throwIf(UserRoleEnum.ADMIN.getValue().equals(existUser.getUserRole()),
                ErrorCode.OPERATION_ERROR, "不能封禁管理员账号");
        boolean result = updateUserRole(userId,
                banned ? UserRoleEnum.BAN.getValue() : UserRoleEnum.USER.getValue(), operator);
        log.info("user ban state changed, userId = {}, banned = {}", userId, banned);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateUserRole(Long targetUserId, String targetRole, User operator) {
        ThrowUtils.throwIf(targetUserId == null || targetUserId <= 0, ErrorCode.PARAMS_ERROR, "用户 id 非法");
        ThrowUtils.throwIf(!UserRoleEnum.isValidValue(targetRole), ErrorCode.PARAMS_ERROR,
                "非法角色，仅支持 user/host/admin/ban");
        User targetUser = this.getById(targetUserId);
        ThrowUtils.throwIf(targetUser == null, ErrorCode.NOT_FOUND_ERROR, "用户不存在");
        // 护栏：不能修改自己的角色，不能修改超级管理员（id=1）角色，保证系统始终有管理员
        ThrowUtils.throwIf(operator != null && operator.getId() != null
                && operator.getId().equals(targetUserId), ErrorCode.PARAMS_ERROR, "不能修改自己的角色");
        ThrowUtils.throwIf(Long.valueOf(1L).equals(targetUserId), ErrorCode.PARAMS_ERROR, "不能修改超级管理员角色");

        String oldRole = targetUser.getUserRole();
        if (targetRole.equals(oldRole)) {
            // 无变化：no-op，不写日志
            return true;
        }
        // 条件更新 CAS：仅当库中角色仍为旧角色且未删除时生效，避免并发覆盖
        UpdateWrapper<User> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", targetUserId)
                .eq("userRole", oldRole)
                .isNull("deleteTime")
                .set("userRole", targetRole)
                .setSql("updateTime = NOW()");
        int rows = this.baseMapper.update(null, updateWrapper);
        ThrowUtils.throwIf(rows == 0, ErrorCode.CONCURRENT_ERROR, "角色已被并发修改，请刷新后重试");

        // 与角色 CAS 同一事务写审计日志：日志写失败整体回滚（保证有变更必有日志）
        saveRoleChangeLog(targetUser, oldRole, targetRole, operator);

        // TD-14：目标角色为封禁时立即吊销该用户最新 token 及小程序会话
        if (UserRoleEnum.BAN.getValue().equals(targetRole)) {
            String revokedToken = loginTokenManager.revokeByUserId(targetUserId);
            if (StringUtils.isNotBlank(revokedToken)) {
                wxSessionCache.remove(revokedToken);
            }
        }
        log.info("user role changed, targetUserId = {}, oldRole = {}, newRole = {}",
                targetUserId, oldRole, targetRole);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean adminUpdateUser(UserUpdateRequest request, User operator) {
        ThrowUtils.throwIf(request == null || request.getId() == null || request.getId() <= 0,
                ErrorCode.PARAMS_ERROR, "用户 id 非法");
        User existUser = this.getById(request.getId());
        ThrowUtils.throwIf(existUser == null, ErrorCode.NOT_FOUND_ERROR, "用户不存在");
        // 非角色字段按非 null 更新（沿用 updateById 语义，不整体覆盖 userRole）
        boolean hasNonRoleField = request.getUserName() != null || request.getUserAvatar() != null
                || request.getUserProfile() != null || request.getStudentNo() != null
                || request.getUserCollege() != null || request.getUserClass() != null
                || request.getUserPhone() != null;
        if (hasNonRoleField) {
            User updateUser = new User();
            updateUser.setId(request.getId());
            updateUser.setUserName(request.getUserName());
            updateUser.setUserAvatar(request.getUserAvatar());
            updateUser.setUserProfile(request.getUserProfile());
            updateUser.setStudentNo(request.getStudentNo());
            updateUser.setUserCollege(request.getUserCollege());
            updateUser.setUserClass(request.getUserClass());
            updateUser.setUserPhone(request.getUserPhone());
            boolean result = this.updateById(updateUser);
            ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "更新用户失败");
        }
        if (request.getUserRole() != null) {
            updateUserRole(request.getId(), request.getUserRole(), operator);
        }
        return true;
    }

    /**
     * 写角色变更审计日志（operation_log，与调用方同一事务；写入失败抛异常触发整体回滚）
     */
    private void saveRoleChangeLog(User targetUser, String oldRole, String newRole, User operator) {
        String targetAccount = StringUtils.defaultIfBlank(targetUser.getUserAccount(), targetUser.getUserName());
        HttpServletRequest request = currentRequest();
        OperationLog logEntity = new OperationLog();
        logEntity.setUserId(operator == null ? null : operator.getId());
        logEntity.setUserName(operator == null ? null
                : StringUtils.defaultIfBlank(operator.getUserAccount(), operator.getUserName()));
        logEntity.setOperationType("UPDATE");
        logEntity.setModule("user");
        logEntity.setTargetId(String.valueOf(targetUser.getId()));
        logEntity.setDescription("角色变更：" + targetAccount + " 原角色=" + oldRole + "，目标角色=" + newRole);
        logEntity.setRequestMethod(request == null ? null : request.getMethod());
        logEntity.setRequestUrl(request == null ? null : request.getRequestURI());
        logEntity.setRequestParam(buildRoleChangeRequestParam(targetUser.getId(), targetAccount, oldRole, newRole));
        logEntity.setIpAddress(request == null ? null : NetUtils.getIpAddress(request));
        logEntity.setStatus(1);
        logEntity.setCostTime(0L);
        boolean saved = operationLogService.saveOperationLog(logEntity);
        ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "角色变更日志写入失败");
    }

    /**
     * 组装角色变更日志 requestParam（无敏感字段）
     */
    private String buildRoleChangeRequestParam(Long targetUserId, String targetAccount,
                                               String oldRole, String newRole) {
        Map<String, Object> param = new LinkedHashMap<>();
        param.put("targetUserId", targetUserId);
        param.put("targetAccount", targetAccount);
        param.put("oldRole", oldRole);
        param.put("newRole", newRole);
        try {
            return objectMapper.writeValueAsString(param);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "角色变更日志序列化失败");
        }
    }

    /**
     * 获取当前 HTTP 请求（非 Web 上下文返回 null）
     */
    private HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes) {
            return ((ServletRequestAttributes) attributes).getRequest();
        }
        return null;
    }

    @Override
    public boolean updateMyUser(Long userId, UserUpdateMyRequest request) {
        ThrowUtils.throwIf(userId == null || userId <= 0, ErrorCode.PARAMS_ERROR, "用户 id 非法");
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        // SEC-06：字段格式/长度/控制字符校验并 trim；null 表示不更新
        String userName = validateText("姓名", request.getUserName(), MAX_USER_NAME_LENGTH, true);
        String userAvatar = validateText("头像地址", request.getUserAvatar(), MAX_USER_AVATAR_LENGTH, false);
        String userProfile = validateText("简介", request.getUserProfile(), MAX_USER_PROFILE_LENGTH, false);
        String studentNo = validateText("学号", request.getStudentNo(), MAX_STUDENT_NO_LENGTH, true);
        String userCollege = validateText("学院", request.getUserCollege(), MAX_USER_COLLEGE_LENGTH, false);
        String userClass = validateText("班级", request.getUserClass(), MAX_USER_CLASS_LENGTH, false);
        String userPhone = validatePhone(request.getUserPhone());
        User existUser = this.getById(userId);
        ThrowUtils.throwIf(existUser == null, ErrorCode.NOT_FOUND_ERROR, "用户不存在");
        if (userName == null && userAvatar == null && userProfile == null && studentNo == null
                && userCollege == null && userClass == null && userPhone == null) {
            // 无任何需更新字段：no-op 成功，不触发写库
            return true;
        }
        User updateUser = new User();
        updateUser.setId(userId);
        if (userName != null) {
            updateUser.setUserName(userName);
        }
        if (userAvatar != null) {
            updateUser.setUserAvatar(userAvatar);
        }
        if (userProfile != null) {
            updateUser.setUserProfile(userProfile);
        }
        if (studentNo != null) {
            updateUser.setStudentNo(studentNo);
        }
        if (userCollege != null) {
            updateUser.setUserCollege(userCollege);
        }
        if (userClass != null) {
            updateUser.setUserClass(userClass);
        }
        if (userPhone != null) {
            updateUser.setUserPhone(userPhone);
        }
        boolean result = this.updateById(updateUser);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR, "更新个人信息失败");
        return true;
    }

    /**
     * 校验文本字段：拒绝控制字符，trim 后校验长度（必填字段不允许空串）
     *
     * @param label                字段中文名
     * @param value                原始值（null=不更新）
     * @param maxLength            最大长度
     * @param requiredWhenPresent  字段存在时是否必须非空
     * @return 规范化后的值；null 表示不更新
     */
    private String validateText(String label, String value, int maxLength, boolean requiredWhenPresent) {
        if (value == null) {
            return null;
        }
        if (containsControlChar(value)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, label + "包含非法字符");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            if (requiredWhenPresent) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, label + "不能为空");
            }
            return "";
        }
        if (trimmed.length() > maxLength) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, label + "长度不能超过" + maxLength);
        }
        return trimmed;
    }

    /**
     * 校验手机号：非 null 时必填且符合 11 位中国大陆手机号格式
     *
     * @param value 原始手机号（null=不更新）
     * @return 规范化后的手机号；null 表示不更新
     */
    private String validatePhone(String value) {
        if (value == null) {
            return null;
        }
        if (containsControlChar(value)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "手机号格式不正确");
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "手机号不能为空");
        }
        if (trimmed.length() > MAX_USER_PHONE_LENGTH || !PHONE_PATTERN.matcher(trimmed).matches()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "手机号格式不正确");
        }
        return trimmed;
    }

    /**
     * 是否包含 ISO 控制字符（含 \r \n \t 等，防止日志/存储注入）
     *
     * @param value 文本
     * @return true=包含控制字符
     */
    private boolean containsControlChar(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return true;
            }
        }
        return false;
    }

    /**
     * 解析排序方向：兼容前端 ascend/descend 与 asc/desc；仅显式升序取值返回 true（其余按降序）
     *
     * @param sortOrder 排序方向
     * @return 是否升序
     */
    private static boolean isAscOrder(String sortOrder) {
        return CommonConstant.SORT_ORDER_ASC.equalsIgnoreCase(sortOrder)
                || "asc".equalsIgnoreCase(sortOrder);
    }
}
