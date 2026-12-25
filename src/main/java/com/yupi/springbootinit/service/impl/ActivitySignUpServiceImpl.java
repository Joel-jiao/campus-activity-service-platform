package com.yupi.springbootinit.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.common.AuditRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.ActivityMapper;
import com.yupi.springbootinit.mapper.ActivitySignUpMapper;
import com.yupi.springbootinit.model.dto.signup.SignUpAddRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpQueryRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivityCategory;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.CreditTypeEnum;
import com.yupi.springbootinit.model.enums.NotifyTypeEnum;
import com.yupi.springbootinit.model.enums.SignUpStatusEnum;
import com.yupi.springbootinit.model.vo.SignUpExcelVO;
import com.yupi.springbootinit.model.vo.SignUpVO;
import com.yupi.springbootinit.service.ActivityCategoryService;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 活动报名服务实现（M4）
 * <p>
 * 关键约束（见 R3 plan §5、agent.md §5.8-§5.12）：
 * 1. 名额只走 {@link ActivityMapper#increaseParticipants} / {@link ActivityMapper#decreaseParticipants}
 *    两条条件 UPDATE，禁止查-改-写与 updateById 覆盖名额；
 * 2. 报名固定顺序：活动四校验 → 查本人报名行 → 有效态 40314 / 可复用态 UPDATE 原行 / 不存在 INSERT
 *    → 条件占名额（0 行抛 40313 整体回滚）→ afterCommit 通知；
 * 3. 取消仅本人且仅 0/1 可取消；审核仅发起人/管理员且仅 0 可审，通过不动名额、驳回回补；
 * 4. 两个分页 pageSize ≤ 20；/my 强制 userId=本人；/list、/export 的 activityId 必填 + 行级权限；
 * 5. 通知在事务 afterCommit 触发，失败仅 log.error，不影响主事务。
 *
 * @author campus-activity
 */
@Service
@Slf4j
public class ActivitySignUpServiceImpl
        extends ServiceImpl<ActivitySignUpMapper, ActivitySignUp>
        implements ActivitySignUpService {

    /**
     * 报名域业务 bizType（notification.bizType）
     */
    private static final String BIZ_TYPE_SIGN_UP = "activitySignUp";

    /**
     * 报名分页大小上限（两个 VO 分页统一 20，D-8）
     */
    private static final int PAGE_SIZE_MAX = 20;

    /**
     * 取消操作允许的报名状态：0-待审核、1-已报名
     */
    private static final List<Integer> CANCELABLE_STATUSES = Arrays.asList(
            SignUpStatusEnum.WAIT_AUDIT.getValue(),
            SignUpStatusEnum.SIGNED_UP.getValue());

    /**
     * 允许复用原行重报的状态：2-已取消、4-爽约、5-驳回
     */
    private static final List<Integer> REUSABLE_STATUSES = Arrays.asList(
            SignUpStatusEnum.CANCELED.getValue(),
            SignUpStatusEnum.ABSENT.getValue(),
            SignUpStatusEnum.AUDIT_REJECT.getValue());

    /**
     * 报名分页可排序字段白名单（前端字段名与驼峰列名同名）
     */
    private static final Set<String> SORT_FIELD_WHITELIST = new java.util.HashSet<>(Arrays.asList(
            "signUpTime", "createTime", "status", "id"));

    @Resource
    private ActivitySignUpMapper activitySignUpMapper;

    @Resource
    private ActivityMapper activityMapper;

    @Resource
    private NotificationService notificationService;

    @Resource
    private UserService userService;

    @Resource
    private ActivityCategoryService activityCategoryService;

    // region 报名

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addSignUp(SignUpAddRequest signUpAddRequest, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ThrowUtils.throwIf(signUpAddRequest == null || signUpAddRequest.getActivityId() == null
                        || signUpAddRequest.getActivityId() <= 0,
                ErrorCode.PARAMS_ERROR, "活动 id 非法");
        String remark = StringUtils.trimToNull(signUpAddRequest.getRemark());
        ThrowUtils.throwIf(remark != null && remark.length() > ActivityConstant.SIGN_UP_REMARK_MAX_LENGTH,
                ErrorCode.PARAMS_ERROR, "报名留言不能超过 500 个字符");

        Long activityId = signUpAddRequest.getActivityId();
        Activity activity = activityMapper.selectById(activityId);
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        ThrowUtils.throwIf(!isActivityOpenForSignUp(activity),
                ErrorCode.ACTIVITY_STATUS_ERROR, "活动当前不在报名中状态");

        // 报名时间窗（两端均可空，NULL 表示不限制）
        Date now = new Date();
        if (activity.getSignUpStartTime() != null && now.before(activity.getSignUpStartTime())) {
            throw new BusinessException(ErrorCode.SIGN_UP_TIME_ERROR, "报名尚未开始");
        }
        if (activity.getSignUpEndTime() != null && now.after(activity.getSignUpEndTime())) {
            throw new BusinessException(ErrorCode.SIGN_UP_TIME_ERROR, "报名已结束");
        }

        Integer newStatus = normalizeNeedAudit(activity.getNeedAudit()) == 1
                ? SignUpStatusEnum.WAIT_AUDIT.getValue()
                : SignUpStatusEnum.SIGNED_UP.getValue();

        // 查本人报名行（不带 status；唯一键含 deleteTime，业务取消不写 deleteTime，正常至多一条未删行）
        List<ActivitySignUp> existList = activitySignUpMapper.selectList(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", activityId)
                .eq("userId", loginUser.getId())
                .last("LIMIT 1"));
        ActivitySignUp existing = CollUtil.isEmpty(existList) ? null : existList.get(0);

        final Long signUpId;
        if (existing != null && ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES.contains(existing.getStatus())) {
            // 0 待审核 / 1 已报名 / 3 已签到：有效报名，拒绝重复
            throw new BusinessException(ErrorCode.SIGN_UP_REPEAT_ERROR);
        } else if (existing != null) {
            // 2 已取消 / 4 爽约 / 5 驳回：UPDATE 复用同一行（RK-05，取消后重报不新增行）
            UpdateWrapper<ActivitySignUp> updateWrapper = new UpdateWrapper<>();
            updateWrapper.eq("id", existing.getId())
                    .in("status", REUSABLE_STATUSES)
                    .set("status", newStatus)
                    .set("signUpTime", now)
                    .set("studentNo", loginUser.getStudentNo())
                    .set("userName", loginUser.getUserName())
                    .set("userCollege", loginUser.getUserCollege())
                    .set("userClass", loginUser.getUserClass())
                    .set("remark", remark)
                    // 新一轮报名清空旧审核三字段
                    .set("auditUserId", null)
                    .set("auditTime", null)
                    .set("auditRemark", null)
                    .setSql("updateTime = NOW()");
            int rows = activitySignUpMapper.update(null, updateWrapper);
            ThrowUtils.throwIf(rows == 0, ErrorCode.SIGN_UP_REPEAT_ERROR, "报名状态已变化，请刷新后重试");
            signUpId = existing.getId();
        } else {
            // 不存在历史行：INSERT 新报名（四快照取自当前登录用户）
            ActivitySignUp signUp = new ActivitySignUp();
            signUp.setActivityId(activityId);
            signUp.setUserId(loginUser.getId());
            signUp.setStudentNo(loginUser.getStudentNo());
            signUp.setUserName(loginUser.getUserName());
            signUp.setUserCollege(loginUser.getUserCollege());
            signUp.setUserClass(loginUser.getUserClass());
            signUp.setSignUpTime(now);
            signUp.setStatus(newStatus);
            signUp.setRemark(remark);
            try {
                boolean saved = this.save(signUp);
                ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "报名失败，请稍后重试");
            } catch (DuplicateKeyException e) {
                // 并发同用户提交兜底（agent §5.6），转业务异常并随事务回滚，不允许 50000 外溢
                throw new BusinessException(ErrorCode.SIGN_UP_REPEAT_ERROR);
            }
            signUpId = signUp.getId();
        }

        // 报名即占名额（D-1）：单条条件 UPDATE，affected=0 即满员/状态不符，整体回滚（报名行不落库）
        int increased = activityMapper.increaseParticipants(activityId);
        ThrowUtils.throwIf(increased == 0, ErrorCode.SIGN_UP_FULL_ERROR);

        // 事务提交后通知报名学生本人；通知失败仅记录日志
        final boolean needAudit = newStatus.equals(SignUpStatusEnum.WAIT_AUDIT.getValue());
        final String activityTitle = activity.getActivityTitle();
        final Long recipientId = loginUser.getId();
        registerAfterCommit(() -> {
            try {
                String title = needAudit ? "报名已提交，等待审核" : "报名成功通知";
                String content = needAudit
                        ? "您报名的活动《" + activityTitle + "》已提交，等待发起人审核。"
                        : "您已成功报名活动《" + activityTitle + "》。";
                notificationService.send(recipientId, title, content,
                        NotifyTypeEnum.SIGN_UP.getValue(), BIZ_TYPE_SIGN_UP, signUpId);
            } catch (Exception e) {
                log.error("报名通知发送失败，signUpId={}, activityId={}", signUpId, activityId, e);
            }
        });
        return signUpId;
    }

    // endregion

    // region 取消

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean cancelSignUp(Long id, User loginUser) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "报名记录 id 非法");
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");

        ActivitySignUp signUp = activitySignUpMapper.selectById(id);
        ThrowUtils.throwIf(signUp == null, ErrorCode.NOT_FOUND_ERROR, "报名记录不存在或已删除");
        // D-2：/cancel 严格仅报名本人（Long 使用 equals 比较）
        ThrowUtils.throwIf(!loginUser.getId().equals(signUp.getUserId()),
                ErrorCode.NOT_OWNER_ERROR, "只能取消本人的报名记录");
        ThrowUtils.throwIf(!CANCELABLE_STATUSES.contains(signUp.getStatus()),
                ErrorCode.SIGN_UP_INVALID_ERROR, "当前报名状态不可取消");

        UpdateWrapper<ActivitySignUp> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", id)
                .in("status", CANCELABLE_STATUSES)
                .set("status", SignUpStatusEnum.CANCELED.getValue())
                .setSql("updateTime = NOW()");
        int rows = activitySignUpMapper.update(null, updateWrapper);
        ThrowUtils.throwIf(rows == 0, ErrorCode.SIGN_UP_INVALID_ERROR, "报名状态已变化，取消失败，请刷新后重试");

        // 回补名额；返回 0 属于数据异常，抛错回滚取消动作，避免名额账实不符
        int decreased = activityMapper.decreaseParticipants(signUp.getActivityId());
        ThrowUtils.throwIf(decreased == 0, ErrorCode.OPERATION_ERROR, "名额回补失败，请联系管理员对账");

        // 通知活动发起人（发起人即操作人本人时也落一条，保持事件可追溯，D-6）
        Activity activity = activityMapper.selectById(signUp.getActivityId());
        final Long organizerId = activity == null ? null : activity.getOrganizerId();
        if (organizerId != null) {
            final String activityTitle = activity == null ? "" : activity.getActivityTitle();
            final String studentName = StringUtils.defaultIfBlank(signUp.getUserName(), loginUser.getUserAccount());
            registerAfterCommit(() -> {
                try {
                    notificationService.send(organizerId, "报名取消通知",
                            "学生 " + studentName + " 取消了活动《" + activityTitle + "》的报名。",
                            NotifyTypeEnum.SIGN_UP.getValue(), BIZ_TYPE_SIGN_UP, id);
                } catch (Exception e) {
                    log.error("取消报名通知发送失败，signUpId={}, organizerId={}", id, organizerId, e);
                }
            });
        }
        return true;
    }

    // endregion

    // region 审核

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean auditSignUp(AuditRequest auditRequest, User loginUser) {
        ThrowUtils.throwIf(auditRequest == null || auditRequest.getId() == null
                        || auditRequest.getId() <= 0,
                ErrorCode.PARAMS_ERROR, "报名记录 id 非法");
        ThrowUtils.throwIf(auditRequest.getApproved() == null,
                ErrorCode.PARAMS_ERROR, "审核结果 approved 不能为空");
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");

        Long id = auditRequest.getId();
        boolean approved = Boolean.TRUE.equals(auditRequest.getApproved());
        String remark = StringUtils.trimToNull(auditRequest.getRemark());
        if (!approved) {
            ThrowUtils.throwIf(StringUtils.isBlank(remark),
                    ErrorCode.PARAMS_ERROR, "驳回报名必须填写审核意见");
        }
        if (remark != null) {
            ThrowUtils.throwIf(remark.length() > ActivityConstant.SIGN_UP_REMARK_MAX_LENGTH,
                    ErrorCode.PARAMS_ERROR, "审核意见不能超过 500 个字符");
        }

        ActivitySignUp signUp = activitySignUpMapper.selectById(id);
        ThrowUtils.throwIf(signUp == null, ErrorCode.NOT_FOUND_ERROR, "报名记录不存在或已删除");
        Activity activity = activityMapper.selectById(signUp.getActivityId());
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "报名所属活动不存在或已删除");

        // 行级权限：活动发起人或管理员（不用 @AuthCheck(admin)，普通学生越权得到 40310）
        boolean privileged = userService.isAdmin(loginUser)
                || loginUser.getId().equals(activity.getOrganizerId());
        ThrowUtils.throwIf(!privileged, ErrorCode.NOT_OWNER_ERROR, "无权审核该活动的报名");
        ThrowUtils.throwIf(!SignUpStatusEnum.WAIT_AUDIT.getValue().equals(signUp.getStatus()),
                ErrorCode.SIGN_UP_INVALID_ERROR, "仅待审核状态的报名可以审核");

        UpdateWrapper<ActivitySignUp> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", id)
                .eq("status", SignUpStatusEnum.WAIT_AUDIT.getValue());
        if (approved) {
            // 通过：0→1，不调整名额（D-1：报名时已占名额）
            updateWrapper.set("status", SignUpStatusEnum.SIGNED_UP.getValue());
        } else {
            // 驳回：0→5，写驳回原因，随后回补名额
            updateWrapper.set("status", SignUpStatusEnum.AUDIT_REJECT.getValue())
                    .set("auditRemark", remark);
        }
        updateWrapper.set("auditUserId", loginUser.getId())
                .setSql("auditTime = NOW()")
                .setSql("updateTime = NOW()");
        int rows = activitySignUpMapper.update(null, updateWrapper);
        ThrowUtils.throwIf(rows == 0, ErrorCode.SIGN_UP_INVALID_ERROR, "报名状态已变化，审核失败，请刷新后重试");

        if (!approved) {
            int decreased = activityMapper.decreaseParticipants(signUp.getActivityId());
            ThrowUtils.throwIf(decreased == 0, ErrorCode.OPERATION_ERROR, "名额回补失败，请联系管理员对账");
        }

        // 通知报名学生审核结果
        final Long recipientId = signUp.getUserId();
        final String activityTitle = activity.getActivityTitle();
        registerAfterCommit(() -> {
            try {
                String title = approved ? "报名审核通过通知" : "报名审核未通过通知";
                String content = approved
                        ? "您报名的活动《" + activityTitle + "》已审核通过。"
                        : "您报名的活动《" + activityTitle + "》审核未通过。"
                        + (remark == null ? "" : "原因：" + remark);
                notificationService.send(recipientId, title, content,
                        NotifyTypeEnum.SIGN_UP.getValue(), BIZ_TYPE_SIGN_UP, id);
            } catch (Exception e) {
                log.error("报名审核通知发送失败，signUpId={}, approved={}", id, approved, e);
            }
        });
        return true;
    }

    // endregion

    // region 查询 / 分页 / 导出

    @Override
    public Page<SignUpVO> listMySignUpVOPage(SignUpQueryRequest signUpQueryRequest, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        validatePageRequest(signUpQueryRequest);
        QueryWrapper<ActivitySignUp> queryWrapper = buildSignUpQueryWrapper(signUpQueryRequest);
        // D-3：我的报名强制 userId=当前登录人；DTO 无 userId 字段，请求体任何用户标识均不读取
        queryWrapper.eq("userId", loginUser.getId());
        return doPage(signUpQueryRequest, queryWrapper);
    }

    @Override
    public Page<SignUpVO> listActivitySignUpVOPage(SignUpQueryRequest signUpQueryRequest, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        validatePageRequest(signUpQueryRequest);
        Activity activity = loadAndCheckActivityOwner(signUpQueryRequest, loginUser);
        QueryWrapper<ActivitySignUp> queryWrapper = buildSignUpQueryWrapper(signUpQueryRequest);
        // activityId 已在 buildSignUpQueryWrapper 中按非空加入，这里显式 eq 保证语义清晰
        queryWrapper.eq("activityId", activity.getId());
        return doPage(signUpQueryRequest, queryWrapper);
    }

    @Override
    public List<SignUpExcelVO> listExportRows(SignUpQueryRequest signUpQueryRequest, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ThrowUtils.throwIf(signUpQueryRequest == null || signUpQueryRequest.getActivityId() == null
                        || signUpQueryRequest.getActivityId() <= 0,
                ErrorCode.PARAMS_ERROR, "活动 id 不能为空");
        validateStatus(signUpQueryRequest.getStatus());
        loadAndCheckActivityOwner(signUpQueryRequest, loginUser);

        QueryWrapper<ActivitySignUp> queryWrapper = buildSignUpQueryWrapper(signUpQueryRequest);
        long total = this.count(queryWrapper);
        ThrowUtils.throwIf(total > ActivityConstant.SIGN_UP_EXPORT_MAX_ROWS,
                ErrorCode.PARAMS_ERROR, "导出结果超过 10000 条，请缩小筛选范围后重试");
        // LIMIT 兜底，防止 count 与取数之间的增量突破上限
        queryWrapper.last("LIMIT " + ActivityConstant.SIGN_UP_EXPORT_MAX_ROWS);
        List<ActivitySignUp> records = this.list(queryWrapper);
        return buildSignUpVOList(records).stream().map(vo -> {
            SignUpExcelVO excelVO = new SignUpExcelVO();
            BeanUtils.copyProperties(vo, excelVO);
            return excelVO;
        }).collect(Collectors.toList());
    }

    /**
     * 执行分页并批量装配 VO
     */
    private Page<SignUpVO> doPage(SignUpQueryRequest request, QueryWrapper<ActivitySignUp> queryWrapper) {
        Page<ActivitySignUp> signUpPage = this.page(
                new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);
        List<SignUpVO> voList = buildSignUpVOList(signUpPage.getRecords());
        Page<SignUpVO> voPage = new Page<>(signUpPage.getCurrent(), signUpPage.getSize(), signUpPage.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    /**
     * 批量装配报名 VO：一次 IN 查询活动后内存映射，禁止在 stream 内查库（N+1）
     */
    private List<SignUpVO> buildSignUpVOList(List<ActivitySignUp> signUpList) {
        if (CollUtil.isEmpty(signUpList)) {
            return Collections.emptyList();
        }
        Set<Long> activityIds = signUpList.stream()
                .map(ActivitySignUp::getActivityId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Activity> loadedActivityMap = Collections.emptyMap();
        if (!activityIds.isEmpty()) {
            loadedActivityMap = activityMapper.selectBatchIds(activityIds).stream()
                    .collect(Collectors.toMap(Activity::getId, activity -> activity, (a, b) -> a));
        }
        final Map<Long, Activity> activityMap = loadedActivityMap;
        // CORE D-7：活动大类名称批量装配（一次 IN 查询，禁止 N+1）
        Set<Long> categoryIds = activityMap.values().stream()
                .map(Activity::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> loadedCategoryNameMap = Collections.emptyMap();
        if (!categoryIds.isEmpty() && activityCategoryService != null) {
            loadedCategoryNameMap = activityCategoryService.listByIds(categoryIds).stream()
                    .collect(Collectors.toMap(ActivityCategory::getId, ActivityCategory::getCategoryName, (a, b) -> a));
        }
        final Map<Long, String> categoryNameMap = loadedCategoryNameMap;
        return signUpList.stream().map(signUp -> {
            SignUpVO vo = new SignUpVO();
            BeanUtils.copyProperties(signUp, vo);
            SignUpStatusEnum statusEnum = SignUpStatusEnum.getEnumByValue(signUp.getStatus());
            vo.setStatusText(statusEnum == null ? null : statusEnum.getText());
            // CORE D-7：完成状态 = 报名状态 3（已签到）
            vo.setCompleted(SignUpStatusEnum.CHECKED_IN.getValue().equals(signUp.getStatus()));
            Activity activity = activityMap.get(signUp.getActivityId());
            if (activity != null) {
                vo.setActivityTitle(activity.getActivityTitle());
                vo.setActivityStatus(activity.getStatus());
                vo.setActivityStartTime(activity.getStartTime());
                vo.setActivityEndTime(activity.getEndTime());
                vo.setActivityLocation(activity.getLocation());
                vo.setOrganizerUnit(activity.getOrganizerUnit());
                vo.setActivityMajorName(categoryNameMap.get(activity.getCategoryId()));
                vo.setActivityAttr(activity.getActivityAttr());
                CreditTypeEnum attrEnum = CreditTypeEnum.getEnumByValue(activity.getActivityAttr());
                vo.setActivityAttrText(attrEnum == null ? null : attrEnum.getText());
                vo.setCredit(activity.getCredit());
                vo.setStudyHours(activity.getStudyHours());
                vo.setOrganizerPhone(activity.getOrganizerPhone());
            }
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 构造报名查询公共条件：activityId/status 精确、keyword 分组 OR、排序白名单
     */
    private QueryWrapper<ActivitySignUp> buildSignUpQueryWrapper(SignUpQueryRequest request) {
        QueryWrapper<ActivitySignUp> queryWrapper = new QueryWrapper<>();
        if (request == null) {
            queryWrapper.orderByDesc("signUpTime");
            return queryWrapper;
        }
        queryWrapper.eq(request.getActivityId() != null, "activityId", request.getActivityId());
        queryWrapper.eq(request.getStatus() != null, "status", request.getStatus());
        String keyword = StringUtils.trimToNull(request.getKeyword());
        if (keyword != null) {
            queryWrapper.and(wrapper -> wrapper.like("studentNo", keyword).or().like("userName", keyword));
        }
        // CORE D-7：按关联活动筛选（活动大类/学年/学期），子查询显式过滤活动逻辑删除
        StringBuilder activityFilter = new StringBuilder("activityId IN (SELECT id FROM activity WHERE deleteTime IS NULL");
        List<Object> activityFilterParams = new ArrayList<>();
        if (request.getCategoryId() != null) {
            activityFilter.append(" AND categoryId = {").append(activityFilterParams.size()).append("}");
            activityFilterParams.add(request.getCategoryId());
        }
        String schoolYear = StringUtils.trimToNull(request.getSchoolYear());
        if (schoolYear != null) {
            activityFilter.append(" AND schoolYear = {").append(activityFilterParams.size()).append("}");
            activityFilterParams.add(schoolYear);
        }
        String semester = StringUtils.trimToNull(request.getSemester());
        if (semester != null) {
            activityFilter.append(" AND semester = {").append(activityFilterParams.size()).append("}");
            activityFilterParams.add(semester);
        }
        if (!activityFilterParams.isEmpty()) {
            activityFilter.append(")");
            queryWrapper.apply(activityFilter.toString(), activityFilterParams.toArray());
        }
        String sortField = request.getSortField();
        if (SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)) {
            queryWrapper.orderBy(true, isAscOrder(request.getSortOrder()), sortField);
        } else {
            queryWrapper.orderByDesc("signUpTime");
        }
        return queryWrapper;
    }

    /**
     * 加载活动并做发起人/管理员行级校验（/list、/export 共用）
     */
    private Activity loadAndCheckActivityOwner(SignUpQueryRequest request, User loginUser) {
        ThrowUtils.throwIf(request == null || request.getActivityId() == null
                        || request.getActivityId() <= 0,
                ErrorCode.PARAMS_ERROR, "活动 id 不能为空");
        Activity activity = activityMapper.selectById(request.getActivityId());
        ThrowUtils.throwIf(activity == null, ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");
        boolean privileged = userService.isAdmin(loginUser)
                || loginUser.getId().equals(activity.getOrganizerId());
        ThrowUtils.throwIf(!privileged, ErrorCode.NOT_OWNER_ERROR, "无权查看该活动的报名名单");
        return activity;
    }

    /**
     * 分页参数统一校验：current≥1，1≤pageSize≤20，status 必须为合法枚举值
     */
    private void validatePageRequest(SignUpQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        ThrowUtils.throwIf(request.getCurrent() < 1, ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(request.getPageSize() < 1 || request.getPageSize() > PAGE_SIZE_MAX,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~20 之间");
        validateStatus(request.getStatus());
    }

    /**
     * 报名状态值校验：非空时必须命中 SignUpStatusEnum
     */
    private void validateStatus(Integer status) {
        if (status != null) {
            ThrowUtils.throwIf(SignUpStatusEnum.getEnumByValue(status) == null,
                    ErrorCode.PARAMS_ERROR, "报名状态值非法");
        }
    }

    // endregion

    // region 通用辅助

    /**
     * 活动是否处于报名中（审核通过 status=1；报名时间窗另行校验）
     */
    private static boolean isActivityOpenForSignUp(Activity activity) {
        return Integer.valueOf(1).equals(activity.getStatus());
    }

    private static int normalizeNeedAudit(Integer needAudit) {
        return needAudit == null ? 0 : needAudit;
    }

    /**
     * 解析排序方向：兼容 ascend/descend 与 asc/desc；非显式升序一律按降序处理（同 R2）
     */
    private static boolean isAscOrder(String sortOrder) {
        return "asc".equalsIgnoreCase(sortOrder) || "ascend".equalsIgnoreCase(sortOrder);
    }

    /**
     * 在当前事务提交后执行动作；无事务上下文时立即执行。动作内部需自行捕获异常，
     * 这里再包一层兜底，保证通知等旁路逻辑绝不影响主业务返回（复制自 R2 ActivityServiceImpl 同语义实现，
     * 不重构已验收类；R9 评估收敛为公共事务工具）。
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

    // region R4 M5 签到 / 爽约：报名状态 CAS 与爽约候选扫描

    @Override
    public boolean casMarkCheckedIn(Long signUpId) {
        if (signUpId == null || signUpId <= 0) {
            return false;
        }
        // 仅允许 1（已报名）→ 3（已签到），条件更新防止并发重复签到覆盖
        UpdateWrapper<ActivitySignUp> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", signUpId)
                .eq("status", SignUpStatusEnum.SIGNED_UP.getValue())
                .set("status", SignUpStatusEnum.CHECKED_IN.getValue())
                .setSql("updateTime = NOW()");
        return activitySignUpMapper.update(null, updateWrapper) == 1;
    }

    @Override
    public boolean casRevertCheckedIn(Long signUpId) {
        if (signUpId == null || signUpId <= 0) {
            return false;
        }
        // 仅允许 3（已签到）→ 1（已报名），与签到翻转互为逆操作
        UpdateWrapper<ActivitySignUp> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", signUpId)
                .eq("status", SignUpStatusEnum.CHECKED_IN.getValue())
                .set("status", SignUpStatusEnum.SIGNED_UP.getValue())
                .setSql("updateTime = NOW()");
        return activitySignUpMapper.update(null, updateWrapper) == 1;
    }

    @Override
    public List<Long> listAbsentCandidateIds(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        // 活动结束超过 ABSENT_DELAY_MINUTES（=30 分钟，R4 plan §5.6；勿与签到迟到容忍窗 15 分钟混淆）宽限才允许置爽约
        Date beforeTime = new Date(System.currentTimeMillis()
                - ActivityConstant.ABSENT_DELAY_MINUTES * 60L * 1000L);
        return activitySignUpMapper.listAbsentCandidateIds(beforeTime, safeLimit);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean casMarkAbsent(Long signUpId) {
        if (signUpId == null || signUpId <= 0) {
            return false;
        }
        ActivitySignUp signUp = activitySignUpMapper.selectById(signUpId);
        if (signUp == null) {
            return false;
        }
        // XML 内带 status=1 与 NOT EXISTS 有效签到双条件，0 行即扫描后状态已变化
        int rows = activitySignUpMapper.casMarkAbsent(signUpId);
        if (rows != 1) {
            return false;
        }
        // DV-R4-03：爽约 1→4 后报名离开占名额状态集（0,1,3），须与取消/驳回一致回补名额；
        // 返回 0 属于账实异常，抛错回滚本次 CAS，由 Job 下一轮重新扫描重试，避免名额静默分叉
        int decreased = activityMapper.decreaseParticipants(signUp.getActivityId());
        ThrowUtils.throwIf(decreased == 0, ErrorCode.OPERATION_ERROR, "爽约名额回补失败，请联系管理员对账");

        // R6 T5.3：爽约标记与名额回补均成功后，事务提交旁路通知被标记学生；
        // 仅通知，不触碰 DV-R4-03 同事务名额回补逻辑；通知失败不影响 Job 下轮幂等。
        Activity absentActivity = activityMapper.selectById(signUp.getActivityId());
        String absentTitle = absentActivity != null
                && StringUtils.isNotBlank(absentActivity.getActivityTitle())
                ? absentActivity.getActivityTitle() : "活动#" + signUp.getActivityId();
        final String absentContent = "您在活动《" + absentTitle
                + "》中因未在规定时间内签到，报名已被标记为爽约，占用名额已释放；如有异议请联系活动发起人。";
        notificationService.sendAfterCommit(signUp.getUserId(), "爽约标记通知", absentContent,
                NotifyTypeEnum.CHECK_IN.getValue(), "activity", signUp.getActivityId());
        return true;
    }

    // endregion
}
