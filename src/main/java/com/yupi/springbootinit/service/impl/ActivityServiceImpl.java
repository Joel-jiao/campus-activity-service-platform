package com.yupi.springbootinit.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.common.AuditRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.constant.CommonConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.ActivityMapper;
import com.yupi.springbootinit.mapper.ActivitySignUpMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityEditRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityQueryRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityShelfRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivityCategory;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.ActivityStatusEnum;
import com.yupi.springbootinit.model.enums.CreditTypeEnum;
import com.yupi.springbootinit.model.enums.NotifyTypeEnum;
import com.yupi.springbootinit.model.enums.SignUpStatusEnum;
import com.yupi.springbootinit.model.vo.ActivityStatisticsVO;
import com.yupi.springbootinit.model.vo.ActivityVO;
import com.yupi.springbootinit.service.ActivityCategoryService;
import com.yupi.springbootinit.service.ActivityService;
import com.yupi.springbootinit.service.NotificationService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.utils.SqlUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 活动服务实现（M3）
 * <p>
 * 关键约束（见 R2 plan §5）：
 * 1. 只读/服务端字段（organizer*、status、currentParticipants、version、audit*）绝不从请求 DTO 取；
 * 2. 编辑先鉴权(40310)再做状态字段冻结(40311)，白名单 UpdateWrapper + version CAS，禁止 updateById 全字段覆盖；
 * 3. 公开分页强制 status=1，我的分页强制 organizerId=本人；
 * 4. 审核/取消的通知在事务 afterCommit 触发，通知失败仅记录日志，不影响主事务；
 * 5. 名额主链路不在 R2 实现，唯一新增 UPDATE 是管理端 recount 对账 SQL。
 *
 * @author campus-activity
 */
@Service
@Slf4j
public class ActivityServiceImpl extends ServiceImpl<ActivityMapper, Activity> implements ActivityService {

    /**
     * 活动标题列长 varchar(256)
     */
    private static final int TITLE_MAX_LENGTH = 256;

    /**
     * 活动详情 text 列内的保守应用层上限
     */
    private static final int DESC_MAX_LENGTH = 5000;

    /**
     * 封面 URL 列长 varchar(512)
     */
    private static final int COVER_MAX_LENGTH = 512;

    /**
     * 活动地点列长 varchar(256)
     */
    private static final int LOCATION_MAX_LENGTH = 256;

    /**
     * 审核意见列长 varchar(500)
     */
    private static final int REMARK_MAX_LENGTH = 500;

    /**
     * 学分上限 decimal(5,2) → 99.99
     */
    private static final BigDecimal CREDIT_MAX = new BigDecimal("99.99");

    /**
     * 学时上限 decimal(5,2) → 99.99
     */
    private static final BigDecimal STUDY_HOURS_MAX = new BigDecimal("99.99");

    /**
     * 发起者电话：11 位手机号
     */
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");

    /**
     * 学年格式：YYYY-YYYY
     */
    private static final Pattern SCHOOL_YEAR_PATTERN = Pattern.compile("^\\d{4}-\\d{4}$");

    /**
     * 控制字符（C0 与 DEL）
     */
    private static final Pattern CONTROL_CHAR_PATTERN = Pattern.compile("[\\u0000-\\u001F\\u007F]");

    /**
     * 学期白名单
     */
    private static final Set<String> SEMESTER_WHITELIST = new HashSet<>(Arrays.asList("第一学期", "第二学期"));

    /**
     * 公开列表报名场景筛选白名单
     */
    private static final Set<String> SIGN_UP_STATE_WHITELIST = new HashSet<>(Arrays.asList("PREVIEW", "OPEN"));

    /**
     * 发起者电话列长 varchar(20)
     */
    private static final int PHONE_MAX_LENGTH = 20;

    /**
     * 发起者学工号列长 varchar(32)
     */
    private static final int STUDENT_NO_MAX_LENGTH = 32;

    /**
     * 发起单位/面向年级/面向对象/面向群体列长 varchar(64)
     */
    private static final int SHORT_TEXT_MAX_LENGTH = 64;

    /**
     * 视频链接列长 varchar(512)
     */
    private static final int VIDEO_LINK_MAX_LENGTH = 512;

    /**
     * 注意事项/活动图片列长 varchar(1024)
     */
    private static final int LONG_TEXT_MAX_LENGTH = 1024;

    /**
     * 全端统一分页大小上限（管理端也不放宽）
     */
    private static final int PAGE_SIZE_MAX = 20;

    /**
     * 定时任务单批扫描上限
     */
    private static final int JOB_BATCH_MAX = 200;

    /**
     * 编辑受限状态：2-进行中、3-已结束、5-已取消（D-3 字段级冻结）
     */
    private static final Set<Integer> EDIT_LOCKED_STATUSES = new HashSet<>(Arrays.asList(
            ActivityStatusEnum.PROCESSING.getValue(),
            ActivityStatusEnum.FINISHED.getValue(),
            ActivityStatusEnum.CANCELED.getValue()));

    /**
     * 活动分页可排序字段白名单（前端字段名与驼峰列名同名）
     */
    private static final Set<String> SORT_FIELD_WHITELIST = new HashSet<>(Arrays.asList(
            "createTime", "startTime", "endTime", "signUpStartTime",
            "currentParticipants", "maxParticipants", "credit"));

    @Resource
    private ActivityCategoryService activityCategoryService;

    @Resource
    private ActivitySignUpMapper activitySignUpMapper;

    @Resource
    private NotificationService notificationService;

    @Resource
    private UserService userService;

    // region 创建与编辑

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addActivity(ActivityAddRequest activityAddRequest, User loginUser) {
        ThrowUtils.throwIf(activityAddRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        // CORE D-5：发起者电话/学工号/发起单位缺省带出登录人资料
        applyOrganizerDefaults(activityAddRequest, loginUser.getUserPhone(),
                loginUser.getStudentNo(), loginUser.getUserCollege());
        // 统一业务校验，返回 trim 后的标题
        String title = validateActivityFields(activityAddRequest);
        // 创建时分类必须存在且为启用状态
        ActivityCategory category = activityCategoryService.validCategory(activityAddRequest.getCategoryId());
        ThrowUtils.throwIf(!Integer.valueOf(1).equals(category.getStatus()),
                ErrorCode.PARAMS_ERROR, "所选分类已停用，不能发布活动");

        Activity activity = new Activity();
        BeanUtils.copyProperties(activityAddRequest, activity);
        activity.setActivityTitle(title);
        // 服务端托管字段：组织者快照、名额、版本、状态、审核字段、申请时间
        activity.setId(null);
        activity.setOrganizerId(loginUser.getId());
        String organizerName = StringUtils.defaultIfBlank(loginUser.getUserName(), loginUser.getUserAccount());
        activity.setOrganizerName(organizerName);
        activity.setCurrentParticipants(0);
        activity.setVersion(0);
        activity.setMaxParticipants(normalizeMax(activityAddRequest.getMaxParticipants()));
        activity.setCredit(normalizeCredit(activityAddRequest.getCredit()));
        activity.setNeedAudit(normalizeNeedAudit(activityAddRequest.getNeedAudit()));
        activity.setApplyTime(new Date());
        // 管理员创建直接通过；普通用户创建进入待审核
        Integer initialStatus = userService.isAdmin(loginUser)
                ? ActivityStatusEnum.AUDIT_PASS.getValue()
                : ActivityStatusEnum.WAIT_AUDIT.getValue();
        activity.setStatus(initialStatus);
        activity.setAuditUserId(null);
        activity.setAuditTime(null);
        activity.setAuditRemark(null);

        boolean saved = this.save(activity);
        ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "创建活动失败");
        return activity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean editActivity(ActivityEditRequest activityEditRequest, User loginUser) {
        ThrowUtils.throwIf(activityEditRequest == null || activityEditRequest.getId() == null
                || activityEditRequest.getId() <= 0, ErrorCode.PARAMS_ERROR, "活动 id 非法");
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        Long id = activityEditRequest.getId();
        Activity oldActivity = this.getById(id);
        ThrowUtils.throwIf(oldActivity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");

        // 1. 鉴权先于状态判断，保证非 owner 在任何状态下都得到 40310（G3-4）
        checkOwnerOrAdmin(oldActivity, loginUser);

        // CORE D-5：编辑为整表单提交，发起者三项为空时保留原记录值（兼容存量活动/部分表单）
        applyOrganizerDefaults(activityEditRequest, oldActivity.getOrganizerPhone(),
                oldActivity.getOrganizerStudentNo(), oldActivity.getOrganizerUnit());

        // 2. D-3 状态字段冻结：进行中/已结束/已取消 禁止变更受限字段
        Integer oldStatus = oldActivity.getStatus();
        if (oldStatus != null && EDIT_LOCKED_STATUSES.contains(oldStatus)) {
            ThrowUtils.throwIf(isRestrictedChanged(activityEditRequest, oldActivity),
                    ErrorCode.ACTIVITY_STATUS_ERROR,
                    "活动处于进行中/已结束/已取消状态，时间、报名窗口、人数上限、分类与学分等关键信息不可修改");
        }

        // 3. 通用业务校验
        String title = validateActivityFields(activityEditRequest);

        // 人数上限下调不得低于当前已占人数（0=不限，不受此约束）
        int newMax = normalizeMax(activityEditRequest.getMaxParticipants());
        int current = oldActivity.getCurrentParticipants() == null ? 0 : oldActivity.getCurrentParticipants();
        if (newMax > 0) {
            ThrowUtils.throwIf(newMax < current, ErrorCode.PARAMS_ERROR,
                    "人数上限不能小于当前已报名人数（" + current + " 人）");
        }

        // 分类仅在「发生变更」时校验新分类存在且启用；未改分类时允许保留后来被停用的原分类
        if (!Objects.equals(activityEditRequest.getCategoryId(), oldActivity.getCategoryId())) {
            ActivityCategory targetCategory =
                    activityCategoryService.validCategory(activityEditRequest.getCategoryId());
            ThrowUtils.throwIf(!Integer.valueOf(1).equals(targetCategory.getStatus()),
                    ErrorCode.PARAMS_ERROR, "目标分类已停用，请选择启用中的分类");
        }

        // R6 T5.1：更新前快照旧活动起止时间，用于判定是否需要发送「活动时间变更通知」
        final Date oldStartTime = oldActivity.getStartTime();
        final Date oldEndTime = oldActivity.getEndTime();

        // 4. 白名单条件更新（禁止 updateById 全字段覆盖，避免 currentParticipants 旧值回写）
        UpdateWrapper<Activity> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", id)
                .eq("version", oldActivity.getVersion())
                .isNull("deleteTime")
                .set("activityTitle", title)
                .set("activityDesc", activityEditRequest.getActivityDesc())
                .set("categoryId", activityEditRequest.getCategoryId())
                .set("coverImage", activityEditRequest.getCoverImage())
                .set("location", activityEditRequest.getLocation())
                .set("maxParticipants", newMax)
                .set("signUpStartTime", activityEditRequest.getSignUpStartTime())
                .set("signUpEndTime", activityEditRequest.getSignUpEndTime())
                .set("startTime", activityEditRequest.getStartTime())
                .set("endTime", activityEditRequest.getEndTime())
                .set("credit", normalizeCredit(activityEditRequest.getCredit()))
                .set("needAudit", normalizeNeedAudit(activityEditRequest.getNeedAudit()))
                // CORE 专项：14 个可编辑新字段（applyTime 只读不更新）
                .set("activityAttr", activityEditRequest.getActivityAttr())
                .set("organizerPhone", activityEditRequest.getOrganizerPhone())
                .set("organizerStudentNo", activityEditRequest.getOrganizerStudentNo())
                .set("organizerUnit", activityEditRequest.getOrganizerUnit())
                .set("targetGrade", activityEditRequest.getTargetGrade())
                .set("targetObject", activityEditRequest.getTargetObject())
                .set("isClubActivity", activityEditRequest.getIsClubActivity())
                .set("schoolYear", activityEditRequest.getSchoolYear())
                .set("semester", activityEditRequest.getSemester())
                .set("studyHours", activityEditRequest.getStudyHours())
                .set("videoLink", activityEditRequest.getVideoLink())
                .set("targetGroup", activityEditRequest.getTargetGroup())
                .set("notes", activityEditRequest.getNotes())
                .set("activityImages", activityEditRequest.getActivityImages())
                .setSql("version = version + 1")
                .setSql("updateTime = NOW()");
        // 5. 驳回态(4)编辑提交后重新进入待审核(0)；历史审核意见保留作为痕迹
        if (ActivityStatusEnum.AUDIT_REJECT.getValue().equals(oldStatus)) {
            updateWrapper.set("status", ActivityStatusEnum.WAIT_AUDIT.getValue());
        }
        int rows = this.baseMapper.update(null, updateWrapper);
        ThrowUtils.throwIf(rows == 0, ErrorCode.CONCURRENT_ERROR, "活动已被并发修改，请刷新后重试");

        // R6 T5.1：主更新成功后，仅当开始/结束时间任一真正变化时，向有效报名人
        // （0 待审核 / 1 已报名 / 3 已签到，对齐 EFFECTIVE_SIGN_UP_STATUSES）在事务提交后
        // 旁路群发「活动时间变更通知」；通知失败不影响改期结果（D-2②）。时间无变化不发送。
        Date newStartTime = activityEditRequest.getStartTime();
        Date newEndTime = activityEditRequest.getEndTime();
        boolean timeChanged = !isSameInstant(oldStartTime, newStartTime)
                || !isSameInstant(oldEndTime, newEndTime);
        if (timeChanged) {
            List<ActivitySignUp> effectiveSignUps = activitySignUpMapper.selectList(
                    new QueryWrapper<ActivitySignUp>()
                            .select("userId")
                            .eq("activityId", id)
                            .in("status", ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES));
            List<Long> recipientIds = effectiveSignUps.stream()
                    .map(ActivitySignUp::getUserId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());
            if (!recipientIds.isEmpty()) {
                final String changedTitle = oldActivity.getActivityTitle();
                final String changedLocation = oldActivity.getLocation();
                java.text.SimpleDateFormat changeTimeFormat =
                        new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm");
                final String oldStartText = oldStartTime == null
                        ? "未设置" : changeTimeFormat.format(oldStartTime);
                final String oldEndText = oldEndTime == null
                        ? "未设置" : changeTimeFormat.format(oldEndTime);
                final String newStartText = newStartTime == null
                        ? "未设置" : changeTimeFormat.format(newStartTime);
                final String newEndText = newEndTime == null
                        ? "未设置" : changeTimeFormat.format(newEndTime);
                final String changeContent = "您报名的活动《" + changedTitle + "》时间已变更："
                        + oldStartText + " ~ " + oldEndText + " 调整为 "
                        + newStartText + " ~ " + newEndText
                        + (StringUtils.isNotBlank(changedLocation)
                                ? "，活动地点：" + changedLocation : "") + "。";
                notificationService.sendBatchAfterCommit(recipientIds, "活动时间变更通知",
                        changeContent, NotifyTypeEnum.ACTIVITY.getValue(), "activity", id);
            }
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean deleteActivity(Long id, User loginUser) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "活动 id 非法");
        Activity activity = this.getById(id);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        checkOwnerOrAdmin(activity, loginUser);
        // 存在待审核(status=0)报名时拒绝删除（契约：有待审报名先处理）
        Long pendingCount = activitySignUpMapper.selectCount(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", id)
                .eq("status", 0));
        ThrowUtils.throwIf(pendingCount != null && pendingCount > 0,
                ErrorCode.ACTIVITY_STATUS_ERROR, "该活动存在待审核的报名记录，暂不能删除");
        boolean removed = this.removeById(id);
        ThrowUtils.throwIf(!removed, ErrorCode.OPERATION_ERROR, "删除活动失败");
        return true;
    }

    // endregion

    // region 查询与分页

    @Override
    public ActivityVO getActivityVO(Long id, User viewer) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "活动 id 非法");
        Activity activity = this.getById(id);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        boolean privileged = isPrivileged(activity, viewer);
        Integer status = activity.getStatus();
        // 待审核/已驳回/已取消属于非公开状态：对非发起人且非管理员统一按 404 处理，不泄露存在性
        if (!privileged && status != null
                && (ActivityStatusEnum.WAIT_AUDIT.getValue().equals(status)
                || ActivityStatusEnum.AUDIT_REJECT.getValue().equals(status)
                || ActivityStatusEnum.CANCELED.getValue().equals(status))) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "活动不存在或未公开");
        }
        ActivityVO vo = new ActivityVO();
        BeanUtils.copyProperties(activity, vo);
        // 分类名
        if (activity.getCategoryId() != null) {
            ActivityCategory category = activityCategoryService.getById(activity.getCategoryId());
            if (category != null) {
                vo.setCategoryName(category.getCategoryName());
            }
        }
        // 活动属性中文名
        CreditTypeEnum attrEnum = CreditTypeEnum.getEnumByValue(activity.getActivityAttr());
        vo.setActivityAttrText(attrEnum == null ? null : attrEnum.getText());
        // 剩余名额：max=0（不限）→ null
        vo.setRemainingParticipants(calcRemaining(activity));
        // 当前查看人是否已有效报名（详情实时查询）
        boolean registered = false;
        // CORE D-4：本人是否完成活动（sign_up.status=3 已签到 → 已完成），按当前登录人派生
        boolean completed = false;
        if (viewer != null && viewer.getId() != null) {
            Long count = activitySignUpMapper.selectCount(new QueryWrapper<ActivitySignUp>()
                    .eq("activityId", id)
                    .eq("userId", viewer.getId())
                    .in("status", ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES));
            registered = count != null && count > 0;
            Long completedCount = activitySignUpMapper.selectCount(new QueryWrapper<ActivitySignUp>()
                    .eq("activityId", id)
                    .eq("userId", viewer.getId())
                    .eq("status", SignUpStatusEnum.CHECKED_IN.getValue()));
            completed = completedCount != null && completedCount > 0;
        }
        vo.setRegistered(registered);
        vo.setCompleted(completed);
        // 非特权视角裁剪审核人与驳回原因
        if (!privileged) {
            vo.setAuditUserId(null);
            vo.setAuditRemark(null);
        }
        return vo;
    }

    @Override
    public Page<ActivityVO> listPublicActivityVOPage(ActivityQueryRequest activityQueryRequest, User viewer) {
        validatePageRequest(activityQueryRequest);
        QueryWrapper<Activity> queryWrapper = buildBaseQueryWrapper(activityQueryRequest);
        // D-4：公开列表强制 status=1，忽略请求中的 status / organizerId
        queryWrapper.eq("status", ActivityStatusEnum.AUDIT_PASS.getValue());
        // CORE D-6：可选报名场景筛选（PREVIEW 活动预告 / OPEN 可参加活动）；缺省保持旧行为
        String signUpState = StringUtils.trimToNull(activityQueryRequest.getSignUpState());
        if (signUpState != null) {
            ThrowUtils.throwIf(!SIGN_UP_STATE_WHITELIST.contains(signUpState),
                    ErrorCode.PARAMS_ERROR, "signUpState 仅支持 PREVIEW 或 OPEN");
            if ("PREVIEW".equals(signUpState)) {
                queryWrapper.apply("signUpStartTime > NOW()");
            } else {
                queryWrapper.apply("(signUpStartTime IS NULL OR signUpStartTime <= NOW())");
                queryWrapper.apply("(signUpEndTime IS NULL OR signUpEndTime >= NOW())");
                queryWrapper.apply("(maxParticipants = 0 OR currentParticipants < maxParticipants)");
            }
        }
        Page<Activity> activityPage = this.page(
                new Page<>(activityQueryRequest.getCurrent(), activityQueryRequest.getPageSize()), queryWrapper);
        List<ActivityVO> voList = buildActivityVOList(activityPage.getRecords(), viewer);
        Page<ActivityVO> voPage = new Page<>(activityPage.getCurrent(), activityPage.getSize(), activityPage.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public Page<ActivityVO> listMyActivityVOPage(ActivityQueryRequest activityQueryRequest, User loginUser) {
        validatePageRequest(activityQueryRequest);
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        QueryWrapper<Activity> queryWrapper = buildBaseQueryWrapper(activityQueryRequest);
        // 强制 organizerId=当前用户（覆盖前端入参，防越权查看他人活动）；不强制 status
        queryWrapper.eq("organizerId", loginUser.getId());
        if (activityQueryRequest.getStatus() != null) {
            queryWrapper.eq("status", activityQueryRequest.getStatus());
        }
        Page<Activity> activityPage = this.page(
                new Page<>(activityQueryRequest.getCurrent(), activityQueryRequest.getPageSize()), queryWrapper);
        List<ActivityVO> voList = buildActivityVOList(activityPage.getRecords(), loginUser);
        Page<ActivityVO> voPage = new Page<>(activityPage.getCurrent(), activityPage.getSize(), activityPage.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public Page<Activity> listAdminActivityPage(ActivityQueryRequest activityQueryRequest) {
        validatePageRequest(activityQueryRequest);
        QueryWrapper<Activity> queryWrapper = buildBaseQueryWrapper(activityQueryRequest);
        // 管理端不强制 status / organizerId，允许按入参筛选
        if (activityQueryRequest.getStatus() != null) {
            queryWrapper.eq("status", activityQueryRequest.getStatus());
        }
        if (activityQueryRequest.getOrganizerId() != null) {
            queryWrapper.eq("organizerId", activityQueryRequest.getOrganizerId());
        }
        return this.page(
                new Page<>(activityQueryRequest.getCurrent(), activityQueryRequest.getPageSize()), queryWrapper);
    }

    /**
     * 构建活动分页的公共过滤与排序（keyword/categoryId/时间范围/排序白名单）。
     * 注意：status 与 organizerId 不在此处理，由三个入口按各自权限强制追加。
     */
    private QueryWrapper<Activity> buildBaseQueryWrapper(ActivityQueryRequest req) {
        QueryWrapper<Activity> queryWrapper = new QueryWrapper<>();
        if (req == null) {
            queryWrapper.orderByDesc("createTime");
            return queryWrapper;
        }
        String keyword = StringUtils.trim(req.getKeyword());
        queryWrapper.like(StringUtils.isNotBlank(keyword), "activityTitle", keyword);
        queryWrapper.eq(req.getCategoryId() != null, "categoryId", req.getCategoryId());
        queryWrapper.ge(req.getStartTimeBegin() != null, "startTime", req.getStartTimeBegin());
        queryWrapper.le(req.getStartTimeEnd() != null, "startTime", req.getStartTimeEnd());
        String schoolYear = StringUtils.trimToNull(req.getSchoolYear());
        queryWrapper.eq(schoolYear != null, "schoolYear", schoolYear);
        String semester = StringUtils.trimToNull(req.getSemester());
        queryWrapper.eq(semester != null, "semester", semester);
        // 排序：字符校验 + 白名单，否则默认 createTime DESC
        String sortField = req.getSortField();
        if (SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)) {
            queryWrapper.orderBy(true, isAscOrder(req.getSortOrder()), sortField);
        } else {
            queryWrapper.orderByDesc("createTime");
        }
        return queryWrapper;
    }

    /**
     * 批量装配 VO：分类名一次性 IN 查询后内存映射，避免 N+1；列表场景 registered 固定 false（R3 批量填充）
     */
    private List<ActivityVO> buildActivityVOList(List<Activity> activityList, User viewer) {
        if (CollUtil.isEmpty(activityList)) {
            return Collections.emptyList();
        }
        Set<Long> categoryIds = activityList.stream()
                .map(Activity::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> loadedCategoryNameMap = Collections.emptyMap();
        if (!categoryIds.isEmpty()) {
            loadedCategoryNameMap = activityCategoryService.listByIds(categoryIds).stream()
                    .collect(Collectors.toMap(ActivityCategory::getId, ActivityCategory::getCategoryName, (a, b) -> a));
        }
        final Map<Long, String> categoryNameMap = loadedCategoryNameMap;
        Long viewerId = viewer == null ? null : viewer.getId();
        boolean viewerAdmin = viewer != null && userService.isAdmin(viewer);
        // R3 D-9：当前查看人对本页活动的有效报名关系，每页仅一条 IN SQL，禁止 N+1；匿名跳过查询
        Set<Long> activityIds = activityList.stream()
                .map(Activity::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> registeredActivityIds = Collections.emptySet();
        if (viewerId != null && !activityIds.isEmpty()) {
            List<ActivitySignUp> mySignUps = activitySignUpMapper.selectList(new QueryWrapper<ActivitySignUp>()
                    .select("activityId")
                    .eq("userId", viewerId)
                    .in("activityId", activityIds)
                    .in("status", ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES));
            registeredActivityIds = mySignUps.stream()
                    .map(ActivitySignUp::getActivityId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
        }
        final Set<Long> registeredIdSet = registeredActivityIds;
        return activityList.stream().map(activity -> {
            ActivityVO vo = new ActivityVO();
            BeanUtils.copyProperties(activity, vo);
            vo.setCategoryName(categoryNameMap.get(activity.getCategoryId()));
            CreditTypeEnum attrEnum = CreditTypeEnum.getEnumByValue(activity.getActivityAttr());
            vo.setActivityAttrText(attrEnum == null ? null : attrEnum.getText());
            vo.setRemainingParticipants(calcRemaining(activity));
            // R3 批量填充：与详情/C8 同口径 status IN (0,1,3)；匿名或无关系为 false
            vo.setRegistered(registeredIdSet.contains(activity.getId()));
            boolean privileged = viewerAdmin
                    || (viewerId != null && viewerId.equals(activity.getOrganizerId()));
            if (!privileged) {
                vo.setAuditUserId(null);
                vo.setAuditRemark(null);
            }
            return vo;
        }).collect(Collectors.toList());
    }

    // endregion

    // region 审核 / 取消 / 统计 / 对账

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean auditActivity(AuditRequest auditRequest, User admin) {
        ThrowUtils.throwIf(auditRequest == null || auditRequest.getId() == null
                || auditRequest.getId() <= 0, ErrorCode.PARAMS_ERROR, "活动 id 非法");
        ThrowUtils.throwIf(auditRequest.getApproved() == null,
                ErrorCode.PARAMS_ERROR, "审核结果 approved 不能为空");
        ThrowUtils.throwIf(admin == null || admin.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        Long id = auditRequest.getId();
        Activity activity = this.getById(id);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        ThrowUtils.throwIf(!ActivityStatusEnum.WAIT_AUDIT.getValue().equals(activity.getStatus()),
                ErrorCode.ACTIVITY_STATUS_ERROR, "仅待审核状态的活动可以执行审核");

        boolean approved = Boolean.TRUE.equals(auditRequest.getApproved());
        String remark = StringUtils.trimToNull(auditRequest.getRemark());
        if (!approved) {
            ThrowUtils.throwIf(StringUtils.isBlank(remark),
                    ErrorCode.PARAMS_ERROR, "驳回活动必须填写审核意见");
        }
        if (remark != null) {
            ThrowUtils.throwIf(remark.length() > REMARK_MAX_LENGTH,
                    ErrorCode.PARAMS_ERROR, "审核意见不能超过 500 个字符");
        }
        Integer newStatus = approved
                ? ActivityStatusEnum.AUDIT_PASS.getValue()
                : ActivityStatusEnum.AUDIT_REJECT.getValue();

        UpdateWrapper<Activity> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", id)
                .eq("status", ActivityStatusEnum.WAIT_AUDIT.getValue())
                .isNull("deleteTime")
                .set("status", newStatus)
                .set("auditUserId", admin.getId())
                .set("auditRemark", remark)
                .setSql("auditTime = NOW()")
                .setSql("updateTime = NOW()");
        int rows = this.baseMapper.update(null, updateWrapper);
        ThrowUtils.throwIf(rows == 0, ErrorCode.ACTIVITY_STATUS_ERROR, "活动状态已变化，审核失败，请刷新后重试");

        // 事务提交后通知发起人；通知失败不影响审核结果
        final Long organizerId = activity.getOrganizerId();
        final String title = approved ? "活动审核通过通知" : "活动审核未通过通知";
        final String content = approved
                ? "您发起的活动《" + activity.getActivityTitle() + "》已审核通过。"
                : "您发起的活动《" + activity.getActivityTitle() + "》审核未通过。"
                + (remark == null ? "" : "原因：" + remark);
        registerAfterCommit(() -> {
            try {
                notificationService.send(organizerId, title, content,
                        NotifyTypeEnum.AUDIT.getValue(), "activity", id);
            } catch (Exception e) {
                log.error("审核结果通知发送失败，activityId={}, organizerId={}", id, organizerId, e);
            }
        });
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean cancelActivity(Long id, User operator) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "活动 id 非法");
        ThrowUtils.throwIf(operator == null || operator.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        Activity activity = this.getById(id);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        checkOwnerOrAdmin(activity, operator);
        ThrowUtils.throwIf(!ActivityStatusEnum.AUDIT_PASS.getValue().equals(activity.getStatus()),
                ErrorCode.ACTIVITY_STATUS_ERROR, "仅已审核通过（报名中）的活动可以取消");

        // 事务内先取有效报名人快照（C8 口径），提交后据此批量通知
        List<ActivitySignUp> effectiveSignUps = activitySignUpMapper.selectList(new QueryWrapper<ActivitySignUp>()
                .select("userId")
                .eq("activityId", id)
                .in("status", ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES));
        List<Long> recipientIds = effectiveSignUps.stream()
                .map(ActivitySignUp::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());

        UpdateWrapper<Activity> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", id)
                .eq("status", ActivityStatusEnum.AUDIT_PASS.getValue())
                .isNull("deleteTime")
                .set("status", ActivityStatusEnum.CANCELED.getValue())
                .setSql("updateTime = NOW()");
        int rows = this.baseMapper.update(null, updateWrapper);
        ThrowUtils.throwIf(rows == 0, ErrorCode.ACTIVITY_STATUS_ERROR, "活动状态已变化，取消失败，请刷新后重试");

        boolean operatorIsAdmin = userService.isAdmin(operator);
        boolean notifyOrganizerSeparately =
                operatorIsAdmin && !operator.getId().equals(activity.getOrganizerId());
        final Long organizerId = activity.getOrganizerId();
        final String activityTitle = activity.getActivityTitle();
        registerAfterCommit(() -> {
            // 报名人批量通知与发起人通知相互隔离，任一失败不影响另一条
            try {
                if (!recipientIds.isEmpty()) {
                    notificationService.sendBatch(recipientIds, "活动取消通知",
                            "您报名的活动《" + activityTitle + "》已被取消。",
                            NotifyTypeEnum.ACTIVITY.getValue(), "activity", id);
                }
            } catch (Exception e) {
                log.error("活动取消-报名人批量通知失败，activityId={}", id, e);
            }
            try {
                if (notifyOrganizerSeparately && organizerId != null) {
                    notificationService.send(organizerId, "活动已被管理员取消",
                            "您发起的活动《" + activityTitle + "》已被管理员取消。",
                            NotifyTypeEnum.ACTIVITY.getValue(), "activity", id);
                }
            } catch (Exception e) {
                log.error("活动取消-发起人通知失败，activityId={}, organizerId={}", id, organizerId, e);
            }
        });
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean shelfActivity(ActivityShelfRequest request, User operator) {
        ThrowUtils.throwIf(request == null || request.getId() == null || request.getId() <= 0
                || request.getOnShelf() == null, ErrorCode.PARAMS_ERROR, "活动上下架参数非法");
        ThrowUtils.throwIf(operator == null || operator.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        Long id = request.getId();
        Activity activity = this.getById(id);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        checkOwnerOrAdmin(activity, operator);
        if (!request.getOnShelf()) {
            // 下架：仅已通过（报名中）活动可下架，1→5
            ThrowUtils.throwIf(!ActivityStatusEnum.AUDIT_PASS.getValue().equals(activity.getStatus()),
                    ErrorCode.ACTIVITY_STATUS_ERROR, "仅已审核通过（报名中）的活动可以下架");
            // 事务内先取有效报名人快照（C8 口径），提交后据此批量通知（与取消活动同口径）
            List<ActivitySignUp> effectiveSignUps = activitySignUpMapper.selectList(
                    new QueryWrapper<ActivitySignUp>()
                            .select("userId")
                            .eq("activityId", id)
                            .in("status", ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES));
            List<Long> recipientIds = effectiveSignUps.stream()
                    .map(ActivitySignUp::getUserId)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());
            UpdateWrapper<Activity> updateWrapper = new UpdateWrapper<>();
            updateWrapper.eq("id", id)
                    .eq("status", ActivityStatusEnum.AUDIT_PASS.getValue())
                    .isNull("deleteTime")
                    .set("status", ActivityStatusEnum.CANCELED.getValue())
                    .setSql("updateTime = NOW()");
            int rows = this.baseMapper.update(null, updateWrapper);
            ThrowUtils.throwIf(rows == 0, ErrorCode.ACTIVITY_STATUS_ERROR, "活动状态已变化，请刷新后重试");
            final String activityTitle = activity.getActivityTitle();
            registerAfterCommit(() -> {
                try {
                    if (!recipientIds.isEmpty()) {
                        notificationService.sendBatch(recipientIds, "活动取消通知",
                                "您报名的活动《" + activityTitle + "》已被取消。",
                                NotifyTypeEnum.ACTIVITY.getValue(), "activity", id);
                    }
                } catch (Exception e) {
                    log.error("活动下架-报名人批量通知失败，activityId={}", id, e);
                }
            });
            return true;
        }
        // 上架：仅已取消/已下架活动可上架，5→0 进入待审核（保留历史审核痕迹，须管理员审核 0→1 后才公开可见）
        ThrowUtils.throwIf(!ActivityStatusEnum.CANCELED.getValue().equals(activity.getStatus()),
                ErrorCode.ACTIVITY_STATUS_ERROR, "仅已取消/已下架的活动可以上架");
        UpdateWrapper<Activity> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", id)
                .eq("status", ActivityStatusEnum.CANCELED.getValue())
                .isNull("deleteTime")
                .set("status", ActivityStatusEnum.WAIT_AUDIT.getValue())
                .setSql("updateTime = NOW()");
        int rows = this.baseMapper.update(null, updateWrapper);
        ThrowUtils.throwIf(rows == 0, ErrorCode.ACTIVITY_STATUS_ERROR, "活动状态已变化，请刷新后重试");
        return true;
    }

    @Override
    public ActivityStatisticsVO getStatistics(Long id, User loginUser) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "活动 id 非法");
        Activity activity = this.getById(id);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        checkOwnerOrAdmin(activity, loginUser);

        // 一次查询该活动全部有效报名记录的状态列，内存分组计数（R2 无报名数据时全 0）
        List<ActivitySignUp> signUpList = activitySignUpMapper.selectList(new QueryWrapper<ActivitySignUp>()
                .select("status")
                .eq("activityId", id));
        ActivityStatisticsVO statistics = new ActivityStatisticsVO();
        statistics.setActivityId(id);
        int pending = 0;
        int approved = 0;
        int checkedIn = 0;
        int canceled = 0;
        int absent = 0;
        int rejected = 0;
        int effective = 0;
        for (ActivitySignUp signUp : signUpList) {
            Integer status = signUp.getStatus();
            if (status == null) {
                continue;
            }
            switch (status) {
                case 0:
                    pending++;
                    effective++;
                    break;
                case 1:
                    approved++;
                    effective++;
                    break;
                case 3:
                    checkedIn++;
                    effective++;
                    break;
                case 2:
                    canceled++;
                    break;
                case 4:
                    absent++;
                    break;
                case 5:
                    rejected++;
                    break;
                default:
                    break;
            }
        }
        statistics.setPendingCount(pending);
        statistics.setApprovedCount(approved);
        statistics.setCheckedInCount(checkedIn);
        statistics.setCanceledCount(canceled);
        statistics.setAbsentCount(absent);
        statistics.setRejectedCount(rejected);
        statistics.setEffectiveCount(effective);
        return statistics;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Integer recountParticipants(Long id) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "活动 id 非法");
        Activity activity = this.getById(id);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        int affected = this.baseMapper.recountParticipants(id);
        log.info("活动名额对账完成，activityId={}, affectedRows={}", id, affected);
        Activity latest = this.getById(id);
        Integer current = latest.getCurrentParticipants();
        return current == null ? 0 : current;
    }

    // endregion

    // region 定时任务支撑

    @Override
    public List<Long> listDueStartIds(int limit) {
        int batchSize = normalizeJobLimit(limit);
        List<Activity> list = this.list(new QueryWrapper<Activity>()
                .select("id")
                .eq("status", ActivityStatusEnum.AUDIT_PASS.getValue())
                .isNotNull("startTime")
                .apply("startTime <= NOW()")
                .orderByAsc("startTime")
                .last("LIMIT " + batchSize));
        return list.stream().map(Activity::getId).collect(Collectors.toList());
    }

    @Override
    public List<Long> listDueFinishIds(int limit) {
        int batchSize = normalizeJobLimit(limit);
        List<Activity> list = this.list(new QueryWrapper<Activity>()
                .select("id")
                .eq("status", ActivityStatusEnum.PROCESSING.getValue())
                .isNotNull("endTime")
                .apply("endTime <= NOW()")
                .orderByAsc("endTime")
                .last("LIMIT " + batchSize));
        return list.stream().map(Activity::getId).collect(Collectors.toList());
    }

    @Override
    public boolean casTransfer(Long id, Integer fromStatus, Integer toStatus) {
        if (id == null || fromStatus == null || toStatus == null) {
            return false;
        }
        UpdateWrapper<Activity> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", id)
                .eq("status", fromStatus)
                .isNull("deleteTime")
                .set("status", toStatus)
                .setSql("updateTime = NOW()");
        return this.baseMapper.update(null, updateWrapper) > 0;
    }

    // endregion

    // region 私有校验与工具

    /**
     * 活动表单统一校验（创建与编辑共用），返回 trim 后的标题
     */
    private String validateActivityFields(ActivityAddRequest req) {
        ThrowUtils.throwIf(req == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        String title = StringUtils.trim(req.getActivityTitle());
        ThrowUtils.throwIf(StringUtils.isBlank(title), ErrorCode.PARAMS_ERROR, "活动标题不能为空");
        ThrowUtils.throwIf(title.length() > TITLE_MAX_LENGTH,
                ErrorCode.PARAMS_ERROR, "活动标题不能超过 256 个字符");
        // CORE D-4：活动介绍/活动地点收紧为必填
        req.setActivityDesc(requireText(req.getActivityDesc(), "活动介绍不能为空",
                DESC_MAX_LENGTH, "活动介绍"));
        req.setLocation(requireText(req.getLocation(), "活动地点不能为空",
                LOCATION_MAX_LENGTH, "活动地点"));
        String coverImage = StringUtils.trimToNull(req.getCoverImage());
        if (coverImage != null) {
            ThrowUtils.throwIf(coverImage.length() > COVER_MAX_LENGTH,
                    ErrorCode.PARAMS_ERROR, "封面图地址不能超过 512 个字符");
        }
        req.setCoverImage(coverImage);
        ThrowUtils.throwIf(req.getCategoryId() == null || req.getCategoryId() <= 0,
                ErrorCode.PARAMS_ERROR, "请选择活动分类");
        // CORE D-4：招募人数必填（0 表示不限）
        ThrowUtils.throwIf(req.getMaxParticipants() == null,
                ErrorCode.PARAMS_ERROR, "招募人数不能为空");
        ThrowUtils.throwIf(req.getMaxParticipants() < 0,
                ErrorCode.PARAMS_ERROR, "人数上限不能为负数（0 表示不限名额）");
        BigDecimal credit = req.getCredit();
        if (credit != null) {
            ThrowUtils.throwIf(credit.compareTo(BigDecimal.ZERO) < 0,
                    ErrorCode.PARAMS_ERROR, "学分不能为负数");
            ThrowUtils.throwIf(credit.compareTo(CREDIT_MAX) > 0,
                    ErrorCode.PARAMS_ERROR, "学分不能超过 99.99");
        }
        Integer needAudit = req.getNeedAudit();
        ThrowUtils.throwIf(needAudit != null && needAudit != 0 && needAudit != 1,
                ErrorCode.PARAMS_ERROR, "报名审核标记仅允许 0(直接报名) 或 1(需审核)");
        // D-2：活动起止时间必填且 start < end
        ThrowUtils.throwIf(req.getStartTime() == null, ErrorCode.PARAMS_ERROR, "活动开始时间不能为空");
        ThrowUtils.throwIf(req.getEndTime() == null, ErrorCode.PARAMS_ERROR, "活动结束时间不能为空");
        ThrowUtils.throwIf(!req.getStartTime().before(req.getEndTime()),
                ErrorCode.PARAMS_ERROR, "活动开始时间必须早于活动结束时间");
        // CORE D-4：活动申请开始/结束时间收紧为必填；申请开始 < 申请结束，且申请截止不晚于活动开始
        Date signUpStart = req.getSignUpStartTime();
        Date signUpEnd = req.getSignUpEndTime();
        ThrowUtils.throwIf(signUpStart == null, ErrorCode.PARAMS_ERROR, "活动申请开始时间不能为空");
        ThrowUtils.throwIf(signUpEnd == null, ErrorCode.PARAMS_ERROR, "活动申请结束时间不能为空");
        ThrowUtils.throwIf(!signUpStart.before(signUpEnd),
                ErrorCode.PARAMS_ERROR, "报名开始时间必须早于报名结束时间");
        ThrowUtils.throwIf(signUpEnd.after(req.getStartTime()),
                ErrorCode.PARAMS_ERROR, "报名结束时间不能晚于活动开始时间");
        validateCoreFields(req);
        return title;
    }

    /**
     * CORE D-4/D-5：活动详情表新增字段必填/格式/边界校验（并就地 trim 规范化）
     */
    private void validateCoreFields(ActivityAddRequest req) {
        // 活动属性（A/B/C/D/STUDY_HOURS）
        CreditTypeEnum attrEnum = CreditTypeEnum.getEnumByValue(StringUtils.trim(req.getActivityAttr()));
        ThrowUtils.throwIf(attrEnum == null,
                ErrorCode.PARAMS_ERROR, "活动属性非法，可选值 A/B/C/D/STUDY_HOURS");
        req.setActivityAttr(attrEnum.getValue());
        // 发起者电话（11 位手机号）
        String organizerPhone = requireText(req.getOrganizerPhone(), "发起者电话不能为空",
                PHONE_MAX_LENGTH, "发起者电话");
        ThrowUtils.throwIf(!PHONE_PATTERN.matcher(organizerPhone).matches(),
                ErrorCode.PARAMS_ERROR, "发起者电话格式不正确（须为 11 位手机号）");
        req.setOrganizerPhone(organizerPhone);
        // 发起者学工号
        req.setOrganizerStudentNo(requireText(req.getOrganizerStudentNo(), "发起者学工号不能为空",
                STUDENT_NO_MAX_LENGTH, "发起者学工号"));
        // 发起单位（可空）
        req.setOrganizerUnit(optionalText(req.getOrganizerUnit(), SHORT_TEXT_MAX_LENGTH, "发起单位"));
        // 面向年级/面向对象/面向群体
        req.setTargetGrade(requireText(req.getTargetGrade(), "面向年级不能为空",
                SHORT_TEXT_MAX_LENGTH, "面向年级"));
        req.setTargetObject(requireText(req.getTargetObject(), "面向对象不能为空",
                SHORT_TEXT_MAX_LENGTH, "面向对象"));
        req.setTargetGroup(requireText(req.getTargetGroup(), "面向群体不能为空",
                SHORT_TEXT_MAX_LENGTH, "面向群体"));
        // 是否为社团活动
        Integer isClubActivity = req.getIsClubActivity();
        ThrowUtils.throwIf(isClubActivity == null || (isClubActivity != 0 && isClubActivity != 1),
                ErrorCode.PARAMS_ERROR, "是否为社团活动仅允许 0(否) 或 1(是)");
        // 活动学年（YYYY-YYYY 且相邻年）
        String schoolYear = StringUtils.trim(req.getSchoolYear());
        ThrowUtils.throwIf(StringUtils.isBlank(schoolYear),
                ErrorCode.PARAMS_ERROR, "活动学年不能为空");
        ThrowUtils.throwIf(!SCHOOL_YEAR_PATTERN.matcher(schoolYear).matches(),
                ErrorCode.PARAMS_ERROR, "活动学年格式不正确（示例 2026-2027）");
        int startYear = Integer.parseInt(schoolYear.substring(0, 4));
        int endYear = Integer.parseInt(schoolYear.substring(5, 9));
        ThrowUtils.throwIf(endYear != startYear + 1,
                ErrorCode.PARAMS_ERROR, "活动学年须为相邻的两个年份（如 2026-2027）");
        req.setSchoolYear(schoolYear);
        // 活动学期（第一学期/第二学期）
        String semester = StringUtils.trim(req.getSemester());
        ThrowUtils.throwIf(StringUtils.isBlank(semester),
                ErrorCode.PARAMS_ERROR, "活动学期不能为空");
        ThrowUtils.throwIf(!SEMESTER_WHITELIST.contains(semester),
                ErrorCode.PARAMS_ERROR, "活动学期仅支持 第一学期/第二学期");
        req.setSemester(semester);
        // 学时（必填 0~99.99，最多两位小数；属性=STUDY_HOURS 时须 >0）
        BigDecimal studyHours = req.getStudyHours();
        ThrowUtils.throwIf(studyHours == null, ErrorCode.PARAMS_ERROR, "学时不能为空");
        ThrowUtils.throwIf(studyHours.signum() < 0, ErrorCode.PARAMS_ERROR, "学时不能为负数");
        ThrowUtils.throwIf(studyHours.compareTo(STUDY_HOURS_MAX) > 0,
                ErrorCode.PARAMS_ERROR, "学时不能超过 99.99");
        ThrowUtils.throwIf(studyHours.scale() > 2,
                ErrorCode.PARAMS_ERROR, "学时最多两位小数");
        if (attrEnum == CreditTypeEnum.STUDY_HOURS) {
            ThrowUtils.throwIf(studyHours.signum() <= 0,
                    ErrorCode.PARAMS_ERROR, "活动属性为学时，学时须大于 0");
        }
        // 视频链接（可空，http/https）
        String videoLink = optionalText(req.getVideoLink(), VIDEO_LINK_MAX_LENGTH, "视频链接");
        if (videoLink != null) {
            ThrowUtils.throwIf(!videoLink.startsWith("http://") && !videoLink.startsWith("https://"),
                    ErrorCode.PARAMS_ERROR, "视频链接须以 http:// 或 https:// 开头");
        }
        req.setVideoLink(videoLink);
        // 注意事项/活动图片（可空，≤1024）
        req.setNotes(optionalText(req.getNotes(), LONG_TEXT_MAX_LENGTH, "注意事项"));
        req.setActivityImages(optionalText(req.getActivityImages(), LONG_TEXT_MAX_LENGTH, "活动图片"));
    }

    /**
     * 必填文本：trim 非空、长度上限、拒绝控制字符
     */
    private static String requireText(String raw, String blankMessage, int maxLength, String label) {
        String value = StringUtils.trim(raw);
        ThrowUtils.throwIf(StringUtils.isBlank(value), ErrorCode.PARAMS_ERROR, blankMessage);
        ThrowUtils.throwIf(value.length() > maxLength,
                ErrorCode.PARAMS_ERROR, label + "不能超过 " + maxLength + " 个字符");
        ThrowUtils.throwIf(CONTROL_CHAR_PATTERN.matcher(value).find(),
                ErrorCode.PARAMS_ERROR, label + "不能包含控制字符");
        return value;
    }

    /**
     * 可选文本：空白归一为 null，非空时校验长度与控制字符
     */
    private static String optionalText(String raw, int maxLength, String label) {
        String value = StringUtils.trimToNull(raw);
        if (value == null) {
            return null;
        }
        ThrowUtils.throwIf(value.length() > maxLength,
                ErrorCode.PARAMS_ERROR, label + "不能超过 " + maxLength + " 个字符");
        ThrowUtils.throwIf(CONTROL_CHAR_PATTERN.matcher(value).find(),
                ErrorCode.PARAMS_ERROR, label + "不能包含控制字符");
        return value;
    }

    /**
     * CORE D-5：发起者电话/学工号/发起单位缺省补齐（仅补空白项）
     */
    private static void applyOrganizerDefaults(ActivityAddRequest req, String phone,
                                                String studentNo, String unit) {
        if (StringUtils.isBlank(req.getOrganizerPhone())) {
            req.setOrganizerPhone(phone);
        }
        if (StringUtils.isBlank(req.getOrganizerStudentNo())) {
            req.setOrganizerStudentNo(studentNo);
        }
        if (StringUtils.isBlank(req.getOrganizerUnit())) {
            req.setOrganizerUnit(unit);
        }
    }

    /**
     * D-3：判断 7 个受限字段在编辑请求与库记录之间是否发生变化（null 安全，BigDecimal 用 compareTo）
     */
    private boolean isRestrictedChanged(ActivityEditRequest req, Activity old) {
        if (isDateChanged(req.getStartTime(), old.getStartTime())) {
            return true;
        }
        if (isDateChanged(req.getEndTime(), old.getEndTime())) {
            return true;
        }
        if (isDateChanged(req.getSignUpStartTime(), old.getSignUpStartTime())) {
            return true;
        }
        if (isDateChanged(req.getSignUpEndTime(), old.getSignUpEndTime())) {
            return true;
        }
        int reqMax = normalizeMax(req.getMaxParticipants());
        int oldMax = normalizeMax(old.getMaxParticipants());
        if (reqMax != oldMax) {
            return true;
        }
        if (!Objects.equals(req.getCategoryId(), old.getCategoryId())) {
            return true;
        }
        BigDecimal reqCredit = normalizeCredit(req.getCredit());
        BigDecimal oldCredit = normalizeCredit(old.getCredit());
        if (reqCredit.compareTo(oldCredit) != 0) {
            return true;
        }
        // CORE：活动属性/学年/学期/学时影响发分与统计，一并纳入受限字段冻结
        if (!Objects.equals(StringUtils.trimToNull(req.getActivityAttr()),
                StringUtils.trimToNull(old.getActivityAttr()))) {
            return true;
        }
        if (!Objects.equals(StringUtils.trimToNull(req.getSchoolYear()),
                StringUtils.trimToNull(old.getSchoolYear()))) {
            return true;
        }
        if (!Objects.equals(StringUtils.trimToNull(req.getSemester()),
                StringUtils.trimToNull(old.getSemester()))) {
            return true;
        }
        BigDecimal reqStudyHours = req.getStudyHours() == null ? BigDecimal.ZERO : req.getStudyHours();
        BigDecimal oldStudyHours = old.getStudyHours() == null ? BigDecimal.ZERO : old.getStudyHours();
        return reqStudyHours.compareTo(oldStudyHours) != 0;
    }

    /**
     * 日期字段变更判断：null 与非 null 视为变更；均非 null 比较时间戳
     */
    private static boolean isDateChanged(Date requestDate, Date oldDate) {
        if (requestDate == null && oldDate == null) {
            return false;
        }
        if (requestDate == null || oldDate == null) {
            return true;
        }
        return requestDate.getTime() != oldDate.getTime();
    }

    /**
     * 鉴权：仅发起人本人或管理员可操作，否则 40310
     */
    private void checkOwnerOrAdmin(Activity activity, User loginUser) {
        boolean owner = loginUser.getId().equals(activity.getOrganizerId());
        boolean admin = userService.isAdmin(loginUser);
        ThrowUtils.throwIf(!owner && !admin, ErrorCode.NOT_OWNER_ERROR, "无权操作他人发起的活动");
    }

    /**
     * 视角特权判断：管理员或发起人本人
     */
    private boolean isPrivileged(Activity activity, User viewer) {
        if (viewer == null || viewer.getId() == null) {
            return false;
        }
        if (userService.isAdmin(viewer)) {
            return true;
        }
        return viewer.getId().equals(activity.getOrganizerId());
    }

    /**
     * 剩余名额：max 为空或 0（不限）返回 null；否则返回 max-current 且下限为 0
     */
    private static Integer calcRemaining(Activity activity) {
        Integer max = activity.getMaxParticipants();
        if (max == null || max == 0) {
            return null;
        }
        int current = activity.getCurrentParticipants() == null ? 0 : activity.getCurrentParticipants();
        return Math.max(0, max - current);
    }

    /**
     * 分页参数统一校验：current≥1，1≤pageSize≤20
     */
    private static void validatePageRequest(ActivityQueryRequest req) {
        ThrowUtils.throwIf(req == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        ThrowUtils.throwIf(req.getCurrent() < 1, ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(req.getPageSize() < 1 || req.getPageSize() > PAGE_SIZE_MAX,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~20 之间");
    }

    /**
     * Job 批量上限收敛到 1~200，防止外部传入非法 LIMIT
     */
    private static int normalizeJobLimit(int limit) {
        if (limit <= 0) {
            return JOB_BATCH_MAX;
        }
        return Math.min(limit, JOB_BATCH_MAX);
    }

    private static int normalizeMax(Integer maxParticipants) {
        return maxParticipants == null ? 0 : maxParticipants;
    }

    private static BigDecimal normalizeCredit(BigDecimal credit) {
        return credit == null ? BigDecimal.ZERO : credit;
    }

    private static int normalizeNeedAudit(Integer needAudit) {
        return needAudit == null ? 0 : needAudit;
    }

    /**
     * 解析排序方向：兼容前端 ascend/descend 与 asc/desc；非显式升序一律按降序处理
     */
    private static boolean isAscOrder(String sortOrder) {
        return CommonConstant.SORT_ORDER_ASC.equalsIgnoreCase(sortOrder)
                || "asc".equalsIgnoreCase(sortOrder);
    }

    /**
     * R6 T5.1：比较两个时间是否同一时刻（null 安全；按 getTime 比较，
     * 规避 java.sql.Timestamp 与 java.util.Date 的 equals 类型陷阱）。
     */
    private static boolean isSameInstant(Date a, Date b) {
        if (a == null || b == null) {
            return a == b;
        }
        return a.getTime() == b.getTime();
    }

    /**
     * 在当前事务提交后执行动作；无事务上下文时立即执行。动作内部需自行捕获异常，
     * 这里再包一层兜底，保证通知等旁路逻辑绝不影响主业务返回。
     */
    private void registerAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        action.run();
                    } catch (Exception e) {
                        log.error("afterCommit 旁路动作执行失败", e);
                    }
                }
            });
        } else {
            try {
                action.run();
            } catch (Exception e) {
                log.error("无事务上下文的旁路动作执行失败", e);
            }
        }
    }

    // endregion
}
