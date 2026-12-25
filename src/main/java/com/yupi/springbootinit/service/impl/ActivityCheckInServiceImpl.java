package com.yupi.springbootinit.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.manager.CheckInCodeManager;
import com.yupi.springbootinit.mapper.ActivityCheckInMapper;
import com.yupi.springbootinit.model.dto.checkin.CheckInInvalidRequest;
import com.yupi.springbootinit.model.dto.checkin.CheckInQueryRequest;
import com.yupi.springbootinit.model.dto.checkin.CheckInRequest;
import com.yupi.springbootinit.model.dto.checkin.ManualCheckInRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivityCheckIn;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.ActivityStatusEnum;
import com.yupi.springbootinit.model.enums.CheckInStatusEnum;
import com.yupi.springbootinit.model.enums.CheckInTypeEnum;
import com.yupi.springbootinit.model.enums.NotifyTypeEnum;
import com.yupi.springbootinit.model.enums.SignUpStatusEnum;
import com.yupi.springbootinit.model.vo.CheckInCodeVO;
import com.yupi.springbootinit.model.vo.CheckInVO;
import com.yupi.springbootinit.service.ActivityCheckInService;
import com.yupi.springbootinit.service.ActivityService;
import com.yupi.springbootinit.service.ActivitySignUpService;
import com.yupi.springbootinit.service.NotificationService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.utils.SqlUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 活动签到服务实现（M5 / R4，门禁 G5）
 * <p>
 * 关键约束（见 R4 plan §4.2、§5.3-§5.6）：
 * 1. /do 固定顺序：登录参数 → 报名前置（无/非法 40315、已签到 40316）→ 活动进行中（40311）
 *    → HMAC 动态码（40317）→ 重复/复用判定 → 写 checkin → 报名 CAS 1→3，同事务；
 *    BUS-01：CAS 失败时按当前读最新报名状态分类——已签到（3，并发下其他请求已成功）统一 40316，
 *    其余状态变化（取消/驳回/爽约/行缺失）仍 40315；
 * 2. 唯一键 uk_activity_user(activityId,userId,deleteTime)：作废只置 status=4 不写 deleteTime，
 *    重签必须命中同 id 条件 UPDATE 复用，禁止 INSERT 撞键；
 * 3. /manual 仅接受补签 type=4，落 checkInType=4/status=3，不做爽约 4→3 纠正；CAS 失败分类同 /do（BUS-01）；
 * 4. /invalid 条件 UPDATE 1/2/3→4，报名为 3 时 CAS 回退 3→1，重复作废 40315；
 * 5. /list 的 activityId 必填 + 发起人/管理员行级权限，pageSize ≤ 20，排序白名单；
 * 6. 不发通知、不动 currentParticipants、不新增错误码。
 * <p>
 * R6 追加（T5.2 / D-2③）：学生签到成功、管理员补签成功、管理员作废签到三个主操作成功分支，
 * 经 {@link NotificationService#sendAfterCommit} 注册事务提交后旁路通知（补签接收人为被补签学生、
 * 作废接收人为被作废签到的学生）；通知失败只记日志，不改变上述 CAS 状态机、签到码校验与错误码。
 *
 * @author campus-activity
 */
@Service
@Slf4j
public class ActivityCheckInServiceImpl
        extends ServiceImpl<ActivityCheckInMapper, ActivityCheckIn>
        implements ActivityCheckInService {

    /**
     * 签到分页大小上限（对齐报名/活动分页 20）
     */
    private static final int PAGE_SIZE_MAX = 20;

    /**
     * 签到分页排序字段白名单（D-7）
     */
    private static final Set<String> SORT_FIELD_WHITELIST = new HashSet<>(Arrays.asList(
            "checkInTime", "createTime", "id", "status"));

    /**
     * 有效签到状态集合：1 正常、2 迟到、3 补签（4 为无效，不占有效语义但仍占唯一键）
     */
    private static final List<Integer> ACTIVE_CHECK_IN_STATUSES = Arrays.asList(
            CheckInStatusEnum.NORMAL.getValue(),
            CheckInStatusEnum.LATE.getValue(),
            CheckInStatusEnum.SUPPLEMENT.getValue());

    @Resource
    private ActivityCheckInMapper activityCheckInMapper;

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private UserService userService;

    @Resource
    private CheckInCodeManager checkInCodeManager;

    /**
     * R6/T5.2：签到成功、管理员补签、作废签到三个成功分支的站内通知统一入口（事务提交后旁路）
     */
    @Resource
    private NotificationService notificationService;

    // region 动态签到码

    @Override
    public CheckInCodeVO getCheckInCode(Long activityId, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ThrowUtils.throwIf(activityId == null || activityId <= 0,
                ErrorCode.PARAMS_ERROR, "活动 id 非法");
        Activity activity = activityService.getById(activityId);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        checkActivityOwner(activity, loginUser, "无权获取该活动的签到码");
        // 不限制活动状态：允许发起人在开始前准备二维码，能否签到由 /do 的进行中校验把关
        return checkInCodeManager.generate(activityId);
    }

    // endregion

    // region 学生签到

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean doCheckIn(CheckInRequest checkInRequest, User loginUser, String ipAddress) {
        // 1) 登录与参数校验
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ThrowUtils.throwIf(checkInRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        Long activityId = checkInRequest.getActivityId();
        Long userId = loginUser.getId();
        ThrowUtils.throwIf(activityId == null || activityId <= 0,
                ErrorCode.PARAMS_ERROR, "活动 id 非法");
        String rawCode = checkInRequest.getCode();
        ThrowUtils.throwIf(StringUtils.isBlank(rawCode),
                ErrorCode.PARAMS_ERROR, "签到码不能为空");
        String code = rawCode.trim();
        ThrowUtils.throwIf(code.length() > ActivityConstant.CHECK_IN_CODE_MAX_LENGTH,
                ErrorCode.PARAMS_ERROR, "签到码长度非法");
        String location = null;
        if (StringUtils.isNotBlank(checkInRequest.getLocation())) {
            location = checkInRequest.getLocation().trim();
            ThrowUtils.throwIf(location.length() > ActivityConstant.CHECK_IN_LOCATION_MAX_LENGTH,
                    ErrorCode.PARAMS_ERROR, "签到地点长度不能超过 250 个字符");
        }

        // 2) 报名前置：无行/非法状态 40315，已签到 40316（优先于活动与码校验，对齐契约）
        ActivitySignUp signUp = findSignUp(activityId, userId);
        ThrowUtils.throwIf(signUp == null,
                ErrorCode.SIGN_UP_INVALID_ERROR, "未查询到有效报名记录，无法签到");
        if (SignUpStatusEnum.CHECKED_IN.getValue().equals(signUp.getStatus())) {
            throw new BusinessException(ErrorCode.CHECK_IN_REPEAT_ERROR, "请勿重复签到");
        }
        ThrowUtils.throwIf(!SignUpStatusEnum.SIGNED_UP.getValue().equals(signUp.getStatus()),
                ErrorCode.SIGN_UP_INVALID_ERROR, "当前报名状态无效，无法签到");

        // 3) 活动存在性与进行中口径（status=2 OR 时间窗覆盖 now，满足其一）
        Activity activity = activityService.getById(activityId);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        Date now = new Date();
        ThrowUtils.throwIf(!isActivityInProgress(activity, now),
                ErrorCode.ACTIVITY_STATUS_ERROR, "活动未在签到时间内，无法签到");

        // 4) HMAC 动态码校验（任何写库之前失败，不留幽灵行）
        ThrowUtils.throwIf(!checkInCodeManager.verify(activityId, code),
                ErrorCode.CHECK_IN_CODE_ERROR, "签到码错误或已过期");

        // 5) 查 checkin 旧行：有效态重复 40316；status=4 同 id 复用；无行新增
        ActivityCheckIn oldCheckIn = findCheckIn(activityId, userId);
        if (oldCheckIn != null && !CheckInStatusEnum.INVALID.getValue().equals(oldCheckIn.getStatus())) {
            // status∈{1,2,3}（含未知非 4 状态）一律按重复签到拦截
            throw new BusinessException(ErrorCode.CHECK_IN_REPEAT_ERROR, "请勿重复签到");
        }

        // 6) 组装并写入 checkin
        ActivityCheckIn fresh = buildQrCheckIn(signUp, loginUser, activity, code, location, ipAddress, now);
        writeCheckInWithReuse(oldCheckIn, fresh);

        // 7) 报名 CAS 1→3；false 抛错回滚，第 6 步写入一并回滚（BUS-01：并发已签到统一 40316）
        boolean marked = activitySignUpService.casMarkCheckedIn(signUp.getId());
        if (!marked) {
            throw resolveCasMarkFailure(signUp.getId(), "请勿重复签到");
        }

        // R6 T5.2：签到成功后事务提交旁路通知签到学生本人；迟到结论直接复用 fresh 已判定状态，不重算窗口
        boolean lateCheckIn = CheckInStatusEnum.LATE.getValue().equals(fresh.getStatus());
        final String doCheckInContent = lateCheckIn
                ? "您已完成活动《" + activity.getActivityTitle() + "》的签到，本次签到被记录为迟到。"
                : "您已成功签到活动《" + activity.getActivityTitle() + "》。";
        notificationService.sendAfterCommit(signUp.getUserId(), "签到成功通知", doCheckInContent,
                NotifyTypeEnum.CHECK_IN.getValue(), "activity", activityId);
        return Boolean.TRUE;
    }

    // endregion

    // region 管理员补签

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean manualCheckIn(ManualCheckInRequest manualCheckInRequest, User loginUser, String ipAddress) {
        // 1) 登录与参数校验
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ThrowUtils.throwIf(manualCheckInRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        // R7 D-5 承接 TD-18：可选补签原因仅用于审计（trim 空归 null，>255 → 40000），不落业务表
        manualCheckInRequest.setReason(normalizeAuditReason(manualCheckInRequest.getReason()));
        Long activityId = manualCheckInRequest.getActivityId();
        Long targetUserId = manualCheckInRequest.getUserId();
        ThrowUtils.throwIf(activityId == null || activityId <= 0,
                ErrorCode.PARAMS_ERROR, "活动 id 非法");
        ThrowUtils.throwIf(targetUserId == null || targetUserId <= 0,
                ErrorCode.PARAMS_ERROR, "被补签用户 id 非法");
        Integer requestType = manualCheckInRequest.getType();
        if (requestType != null) {
            ThrowUtils.throwIf(CheckInTypeEnum.getEnumByValue(requestType) == null,
                    ErrorCode.PARAMS_ERROR, "签到类型值非法");
        }
        // D-4：type 缺省 4；显式传入时只接受补签 4（1/2/3 等一律 40000）
        Integer checkInType = requestType == null
                ? CheckInTypeEnum.SUPPLEMENT.getValue() : requestType;
        ThrowUtils.throwIf(!CheckInTypeEnum.SUPPLEMENT.getValue().equals(checkInType),
                ErrorCode.PARAMS_ERROR, "手动操作仅支持补签类型");

        // 2) 活动 + 行级权限 + 目标用户
        Activity activity = activityService.getById(activityId);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        checkActivityOwner(activity, loginUser, "无权为该活动补签");
        User targetUser = userService.getById(targetUserId);
        ThrowUtils.throwIf(targetUser == null, ErrorCode.NOT_FOUND_ERROR, "被补签用户不存在");

        // 3) 报名前置：无行/非 1（含爽约 4，D-4 不做纠正）→ 40315；status=3 → 40316
        ActivitySignUp signUp = findSignUp(activityId, targetUserId);
        ThrowUtils.throwIf(signUp == null,
                ErrorCode.SIGN_UP_INVALID_ERROR, "该用户未查询到有效报名记录，无法补签");
        if (SignUpStatusEnum.CHECKED_IN.getValue().equals(signUp.getStatus())) {
            throw new BusinessException(ErrorCode.CHECK_IN_REPEAT_ERROR, "该用户已签到，请勿重复操作");
        }
        ThrowUtils.throwIf(!SignUpStatusEnum.SIGNED_UP.getValue().equals(signUp.getStatus()),
                ErrorCode.SIGN_UP_INVALID_ERROR, "该用户报名状态无效，无法补签");

        // 4) checkin 旧行判定与写入（固定 type=4/status=3，code/location 留 null）
        ActivityCheckIn oldCheckIn = findCheckIn(activityId, targetUserId);
        if (oldCheckIn != null && !CheckInStatusEnum.INVALID.getValue().equals(oldCheckIn.getStatus())) {
            throw new BusinessException(ErrorCode.CHECK_IN_REPEAT_ERROR, "该用户已有有效签到记录，请勿重复操作");
        }
        Date now = new Date();
        ActivityCheckIn fresh = buildManualCheckIn(signUp, targetUser, ipAddress, now);
        writeCheckInWithReuse(oldCheckIn, fresh);

        // 5) 报名 CAS 1→3，失败整体回滚（BUS-01：并发已签到统一 40316）
        boolean marked = activitySignUpService.casMarkCheckedIn(signUp.getId());
        if (!marked) {
            throw resolveCasMarkFailure(signUp.getId(), "该用户已签到，请勿重复操作");
        }

        // R6 T5.2：补签通知接收人必须是被补签学生 targetUserId（即 signUp.userId），严禁发给操作管理员
        final String manualCheckInTime = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(now);
        final String manualContent = "管理员已为您完成活动《" + activity.getActivityTitle()
                + "》的补签，补签时间：" + manualCheckInTime + "。";
        notificationService.sendAfterCommit(targetUserId, "补签成功通知", manualContent,
                NotifyTypeEnum.CHECK_IN.getValue(), "activity", activityId);
        return Boolean.TRUE;
    }

    // endregion

    // region 签到名单分页

    @Override
    public Page<CheckInVO> listCheckInVOPage(CheckInQueryRequest checkInQueryRequest, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ThrowUtils.throwIf(checkInQueryRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        ThrowUtils.throwIf(checkInQueryRequest.getCurrent() < 1,
                ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(checkInQueryRequest.getPageSize() < 1
                        || checkInQueryRequest.getPageSize() > PAGE_SIZE_MAX,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~20 之间");
        Long activityId = checkInQueryRequest.getActivityId();
        ThrowUtils.throwIf(activityId == null || activityId <= 0,
                ErrorCode.PARAMS_ERROR, "活动 id 不能为空");
        if (checkInQueryRequest.getStatus() != null) {
            ThrowUtils.throwIf(CheckInStatusEnum.getEnumByValue(checkInQueryRequest.getStatus()) == null,
                    ErrorCode.PARAMS_ERROR, "签到状态值非法");
        }
        if (checkInQueryRequest.getCheckInType() != null) {
            ThrowUtils.throwIf(CheckInTypeEnum.getEnumByValue(checkInQueryRequest.getCheckInType()) == null,
                    ErrorCode.PARAMS_ERROR, "签到类型值非法");
        }

        // activityId 必填并做发起人/管理员行级校验
        Activity activity = activityService.getById(activityId);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        checkActivityOwner(activity, loginUser, "无权查看该活动的签到名单");

        QueryWrapper<ActivityCheckIn> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("activityId", activityId);
        queryWrapper.eq(checkInQueryRequest.getStatus() != null, "status", checkInQueryRequest.getStatus());
        queryWrapper.eq(checkInQueryRequest.getCheckInType() != null,
                "checkInType", checkInQueryRequest.getCheckInType());
        String keyword = StringUtils.trimToNull(checkInQueryRequest.getKeyword());
        if (keyword != null) {
            queryWrapper.and(w -> w.like("studentNo", keyword).or().like("userName", keyword));
        }
        // 排序：白名单字段 + 方向，非法或缺省回落 checkInTime DESC
        if (SqlUtils.validSortField(checkInQueryRequest.getSortField())
                && SORT_FIELD_WHITELIST.contains(checkInQueryRequest.getSortField())) {
            queryWrapper.orderBy(true, isAscOrder(checkInQueryRequest.getSortOrder()),
                    checkInQueryRequest.getSortField());
        } else {
            queryWrapper.orderByDesc("checkInTime");
        }

        Page<ActivityCheckIn> checkInPage = this.page(
                new Page<>(checkInQueryRequest.getCurrent(), checkInQueryRequest.getPageSize()),
                queryWrapper);
        List<CheckInVO> voList = buildCheckInVOList(checkInPage.getRecords());
        Page<CheckInVO> voPage = new Page<>(checkInPage.getCurrent(), checkInPage.getSize(),
                checkInPage.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    // endregion

    // region 作废签到

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean invalidCheckIn(IdRequest idRequest, User loginUser) {
        // 1) 参数与记录存在性
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ThrowUtils.throwIf(idRequest == null || idRequest.getId() == null || idRequest.getId() <= 0,
                ErrorCode.PARAMS_ERROR, "签到记录 id 非法");
        // R7 D-5 承接 TD-18：作废原因仅用于审计（trim 空归 null，>255 → 40000），不落业务表
        if (idRequest instanceof CheckInInvalidRequest) {
            CheckInInvalidRequest invalidRequest = (CheckInInvalidRequest) idRequest;
            invalidRequest.setReason(normalizeAuditReason(invalidRequest.getReason()));
        }
        Long checkInId = idRequest.getId();
        ActivityCheckIn checkIn = this.getById(checkInId);
        ThrowUtils.throwIf(checkIn == null, ErrorCode.NOT_FOUND_ERROR, "签到记录不存在");

        // 2) 活动与行级权限
        Activity activity = activityService.getById(checkIn.getActivityId());
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        checkActivityOwner(activity, loginUser, "无权作废该活动的签到记录");

        // 3) 条件更新 1/2/3 → 4（不写 deleteTime、不物理删除）；0 行即重复作废/状态已变化
        UpdateWrapper<ActivityCheckIn> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", checkInId)
                .in("status", ACTIVE_CHECK_IN_STATUSES)
                .set("status", CheckInStatusEnum.INVALID.getValue())
                .setSql("updateTime = NOW()");
        boolean updated = this.update(updateWrapper);
        ThrowUtils.throwIf(!updated,
                ErrorCode.SIGN_UP_INVALID_ERROR, "签到记录不存在或已作废");

        // 4) 报名为 3 已签到时 CAS 回退 3→1；不存在或已非 3 仅记录 info，不阻塞作废
        Long signUpId = checkIn.getSignUpId();
        // R6 T5.2：记录被作废签到的归属学生用于通知，优先取关联报名行 userId，缺失时回落签到行 userId
        Long affectedUserId = checkIn.getUserId();
        if (signUpId != null) {
            ActivitySignUp signUp = activitySignUpService.getById(signUpId);
            if (signUp != null) {
                affectedUserId = signUp.getUserId();
                if (SignUpStatusEnum.CHECKED_IN.getValue().equals(signUp.getStatus())) {
                    boolean reverted = activitySignUpService.casRevertCheckedIn(signUpId);
                    if (!reverted) {
                        // 命中 status=3 但 CAS 0 行属并发不一致，抛出以回滚作废事务，避免状态分叉
                        throw new BusinessException(ErrorCode.OPERATION_ERROR, "报名状态回退失败，请核对数据");
                    }
                } else {
                    log.info("作废签到时报名无需回退，checkInId={}, signUpId={}, signUpStatus={}",
                            checkInId, signUpId, signUp.getStatus());
                }
            } else {
                log.warn("作废签到通知：关联报名行不存在，回落签到行 userId，checkInId={}, signUpId={}",
                        checkInId, signUpId);
            }
        }

        // R6 T5.2：作废主操作成功后通知被作废签到的学生（文案含状态回退事实）；接收人无法确定时仅告警不注册
        if (affectedUserId != null) {
            final String invalidContent = "您在活动《" + activity.getActivityTitle()
                    + "》的签到记录已被管理员作废；若原报名状态为已签到，系统已将其回退为已报名，如有疑问请联系活动发起人。";
            notificationService.sendAfterCommit(affectedUserId, "签到作废通知", invalidContent,
                    NotifyTypeEnum.CHECK_IN.getValue(), "activity", checkIn.getActivityId());
        } else {
            log.warn("作废签到通知跳过：无法确定接收人，checkInId={}", checkInId);
        }
        return Boolean.TRUE;
    }

    // endregion

    // region 私有辅助

    /**
     * 规范化并校验审计原因（R7 D-5 / TD-18）：trim 后空归 null，长度 >255 抛 40000
     *
     * @param reason 原始原因
     * @return 规范化后的原因
     */
    private String normalizeAuditReason(String reason) {
        String normalized = StringUtils.trimToNull(reason);
        ThrowUtils.throwIf(normalized != null && normalized.length() > 255,
                ErrorCode.PARAMS_ERROR, "操作原因长度不能超过 255");
        return normalized;
    }

    /**
     * 加载 (activityId,userId) 未删报名行（MP 自动追加 deleteTime IS NULL，LIMIT 1 防多行异常）
     */
    private ActivitySignUp findSignUp(Long activityId, Long userId) {
        return activitySignUpService.getOne(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", activityId)
                .eq("userId", userId)
                .last("LIMIT 1"));
    }

    /**
     * 加载 (activityId,userId) 未删签到行（唯一键保证至多一行未删记录）
     */
    private ActivityCheckIn findCheckIn(Long activityId, Long userId) {
        return this.getOne(new QueryWrapper<ActivityCheckIn>()
                .eq("activityId", activityId)
                .eq("userId", userId)
                .last("LIMIT 1"));
    }

    /**
     * 行级权限：仅管理员或活动发起人可访问签到管理能力
     */
    private void checkActivityOwner(Activity activity, User loginUser, String message) {
        boolean privileged = userService.isAdmin(loginUser)
                || loginUser.getId().equals(activity.getOrganizerId());
        ThrowUtils.throwIf(!privileged, ErrorCode.NOT_OWNER_ERROR, message);
    }

    /**
     * 活动进行中 OR 口径（D-1/§4.2）：status=2 直接放行；否则要求起止时间均非空且 now 落在闭区间
     */
    private static boolean isActivityInProgress(Activity activity, Date now) {
        if (ActivityStatusEnum.PROCESSING.getValue().equals(activity.getStatus())) {
            return true;
        }
        Date startTime = activity.getStartTime();
        Date endTime = activity.getEndTime();
        return startTime != null && endTime != null
                && !now.before(startTime) && !now.after(endTime);
    }

    /**
     * 组装学生扫码签到实体（type=1；迟到按 start+15min 判定，startTime 为空按正常）
     */
    private ActivityCheckIn buildQrCheckIn(ActivitySignUp signUp, User loginUser, Activity activity,
                                            String code, String location, String ipAddress, Date now) {
        ActivityCheckIn checkIn = new ActivityCheckIn();
        checkIn.setActivityId(signUp.getActivityId());
        checkIn.setUserId(loginUser.getId());
        checkIn.setSignUpId(signUp.getId());
        // 学号/姓名优先报名快照，为空回退当前登录用户
        checkIn.setStudentNo(StringUtils.defaultIfBlank(signUp.getStudentNo(), loginUser.getStudentNo()));
        checkIn.setUserName(StringUtils.defaultIfBlank(signUp.getUserName(), loginUser.getUserName()));
        checkIn.setCheckInTime(now);
        checkIn.setCheckInType(CheckInTypeEnum.QR_CODE.getValue());
        checkIn.setCheckInCode(code);
        checkIn.setLocation(location);
        checkIn.setIpAddress(ipAddress);
        checkIn.setStatus(resolveCheckInStatus(activity, now));
        return checkIn;
    }

    /**
     * 组装管理员补签实体（固定 type=4/status=3；无动态码与定位；快照回退目标用户）
     */
    private ActivityCheckIn buildManualCheckIn(ActivitySignUp signUp, User targetUser,
                                               String ipAddress, Date now) {
        ActivityCheckIn checkIn = new ActivityCheckIn();
        checkIn.setActivityId(signUp.getActivityId());
        checkIn.setUserId(targetUser.getId());
        checkIn.setSignUpId(signUp.getId());
        checkIn.setStudentNo(StringUtils.defaultIfBlank(signUp.getStudentNo(), targetUser.getStudentNo()));
        checkIn.setUserName(StringUtils.defaultIfBlank(signUp.getUserName(), targetUser.getUserName()));
        checkIn.setCheckInTime(now);
        checkIn.setCheckInType(CheckInTypeEnum.SUPPLEMENT.getValue());
        checkIn.setCheckInCode(null);
        checkIn.setLocation(null);
        checkIn.setIpAddress(ipAddress);
        checkIn.setStatus(CheckInStatusEnum.SUPPLEMENT.getValue());
        return checkIn;
    }

    /**
     * 迟到判定：now 严格晚于 startTime + 15 分钟 → status=2，否则 1；startTime 为空按正常
     */
    private static Integer resolveCheckInStatus(Activity activity, Date now) {
        Date startTime = activity.getStartTime();
        if (startTime != null && now.getTime() > startTime.getTime()
                + ActivityConstant.CHECK_IN_LATE_TOLERANCE_MINUTES * 60L * 1000L) {
            return CheckInStatusEnum.LATE.getValue();
        }
        return CheckInStatusEnum.NORMAL.getValue();
    }

    /**
     * BUS-01：报名 CAS 1→3 失败后的错误分类。
     * <p>
     * 必须用 FOR UPDATE 当前读而非普通 SELECT：本事务步骤 2/3 的普通 SELECT 已在 RR 下建立 read-view，
     * 普通读看不到并发事务刚提交的报名状态（仍为 1），会误判为 40315。当前读最新已提交状态：
     * 若为 3（已签到，说明并发其他请求已完成签到）→ 与顺序重复签到统一为 40316 并透传重复文案；
     * 其他状态（取消/驳回/爽约/行缺失）→ 保留 40315「报名状态已变更，请刷新后重试」。
     *
     * @param signUpId      报名记录 id
     * @param repeatMessage 重复签到文案（与顺序重复签到保持一致）
     * @return 应抛出的业务异常
     */
    BusinessException resolveCasMarkFailure(Long signUpId, String repeatMessage) {
        ActivitySignUp latest = activitySignUpService.getOne(new QueryWrapper<ActivitySignUp>()
                .eq("id", signUpId)
                .last("LIMIT 1 FOR UPDATE"), false);
        if (latest != null && SignUpStatusEnum.CHECKED_IN.getValue().equals(latest.getStatus())) {
            return new BusinessException(ErrorCode.CHECK_IN_REPEAT_ERROR, repeatMessage);
        }
        return new BusinessException(ErrorCode.SIGN_UP_INVALID_ERROR, "报名状态已变更，请刷新后重试");
    }

    /**
     * 写入签到行：无旧行 INSERT（撞唯一键转 40316）；命中 status=4 旧行走同 id 条件 UPDATE 复用。
     * 复用 UPDATE 的 WHERE 额外带 status=4，affected=0 说明并发下状态已变化，转重复签到。
     */
    private void writeCheckInWithReuse(ActivityCheckIn oldCheckIn, ActivityCheckIn fresh) {
        if (oldCheckIn == null) {
            try {
                this.save(fresh);
            } catch (DuplicateKeyException e) {
                // 并发 INSERT 撞 uk_activity_user(activityId,userId,deleteTime)，不允许 50000 外溢
                throw new BusinessException(ErrorCode.CHECK_IN_REPEAT_ERROR, "请勿重复签到");
            }
            return;
        }
        UpdateWrapper<ActivityCheckIn> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", oldCheckIn.getId())
                .eq("status", CheckInStatusEnum.INVALID.getValue())
                .set("signUpId", fresh.getSignUpId())
                .set("studentNo", fresh.getStudentNo())
                .set("userName", fresh.getUserName())
                .set("checkInTime", fresh.getCheckInTime())
                .set("checkInType", fresh.getCheckInType())
                .set("checkInCode", fresh.getCheckInCode())
                .set("location", fresh.getLocation())
                .set("ipAddress", fresh.getIpAddress())
                .set("status", fresh.getStatus())
                .setSql("updateTime = NOW()");
        boolean reused = this.update(updateWrapper);
        ThrowUtils.throwIf(!reused,
                ErrorCode.CHECK_IN_REPEAT_ERROR, "签到状态已变化，请刷新后重试");
    }

    /**
     * 批量装配签到 VO：枚举文本 + 一次 IN 查询活动冗余字段，禁止 stream 内查库（N+1）
     */
    private List<CheckInVO> buildCheckInVOList(List<ActivityCheckIn> checkInList) {
        if (CollUtil.isEmpty(checkInList)) {
            return Collections.emptyList();
        }
        Set<Long> activityIds = checkInList.stream()
                .map(ActivityCheckIn::getActivityId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Activity> activityMap = Collections.emptyMap();
        if (!activityIds.isEmpty()) {
            activityMap = activityService.listByIds(activityIds).stream()
                    .collect(Collectors.toMap(Activity::getId, activity -> activity, (a, b) -> a));
        }
        final Map<Long, Activity> loadedActivityMap = activityMap;
        return checkInList.stream().map(checkIn -> {
            CheckInVO vo = new CheckInVO();
            BeanUtils.copyProperties(checkIn, vo);
            CheckInStatusEnum statusEnum = CheckInStatusEnum.getEnumByValue(checkIn.getStatus());
            vo.setStatusText(statusEnum == null ? null : statusEnum.getText());
            CheckInTypeEnum typeEnum = CheckInTypeEnum.getEnumByValue(checkIn.getCheckInType());
            vo.setCheckInTypeText(typeEnum == null ? null : typeEnum.getText());
            Activity activity = loadedActivityMap.get(checkIn.getActivityId());
            if (activity != null) {
                vo.setActivityTitle(activity.getActivityTitle());
                vo.setActivityStartTime(activity.getStartTime());
                vo.setActivityEndTime(activity.getEndTime());
                vo.setActivityLocation(activity.getLocation());
            }
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 解析排序方向：兼容 ascend/descend 与 asc/desc；非显式升序一律按降序处理（同 R2/R3）
     */
    private static boolean isAscOrder(String sortOrder) {
        return "asc".equalsIgnoreCase(sortOrder) || "ascend".equalsIgnoreCase(sortOrder);
    }

    // endregion
}
