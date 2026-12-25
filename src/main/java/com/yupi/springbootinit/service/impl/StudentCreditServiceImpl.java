package com.yupi.springbootinit.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.ActivityMapper;
import com.yupi.springbootinit.mapper.StudentCreditRecordMapper;
import com.yupi.springbootinit.model.dto.credit.ActivityScoreQueryRequest;
import com.yupi.springbootinit.model.dto.credit.ComprehensiveQueryRequest;
import com.yupi.springbootinit.model.dto.credit.CreditGrantRequest;
import com.yupi.springbootinit.model.dto.credit.CreditQueryRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.StudentCreditRecord;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.CreditTypeEnum;
import com.yupi.springbootinit.model.enums.NotifyTypeEnum;
import com.yupi.springbootinit.model.enums.SignUpStatusEnum;
import com.yupi.springbootinit.model.vo.ActivityScoreVO;
import com.yupi.springbootinit.model.vo.ComprehensiveScoreVO;
import com.yupi.springbootinit.model.vo.CreditGrantResultVO;
import com.yupi.springbootinit.model.vo.CreditSummaryVO;
import com.yupi.springbootinit.model.vo.CreditTypeSummaryVO;
import com.yupi.springbootinit.model.vo.CreditVO;
import com.yupi.springbootinit.service.ActivitySignUpService;
import com.yupi.springbootinit.service.NotificationService;
import com.yupi.springbootinit.service.StudentCreditService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.utils.SqlUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 学生学分服务实现（M6 / G6）。
 * <p>
 * 关键口径（R5 plan D-1～D-10）：
 * 1. /grant 永远返回计数而非抛 40320；重复发放为 success=0/skip=N；
 * 2. 幂等三层：活动主键 FOR UPDATE 行锁（{@link ActivityMapper#selectIdForUpdate}）→
 *    锁内有效学分 userId 集合内存判重 → 逐条插入 catch {@link DuplicateKeyException} 兜底；
 *    背景是可空 deleteTime 唯一键对活跃行（deleteTime=NULL）不去重（TD-19）；
 * 3. 候选严格取 activity_sign_up.status=3（已签到），按 userId 去重；
 * 4. 我的分页强制覆盖 userId；管理端/导出 pageSize≤20、导出 10000 上限错误前置；
 * 5. 汇总固定 5 类型（A/B/C/D/STUDY_HOURS）补零，单表 GROUP BY，VO 装配批量 IN 防 N+1；
 * 6. 不新增 Job，不修改名额。
 * <p>
 * CORE 专项（D-2/D-3/D-10）：creditType 统一为 A/B/C/D/STUDY_HOURS；grant 以活动 activityAttr 为准，
 * 请求 creditType 可空且非空须一致，记录写入活动学年/学期快照；新增综测成绩统计与活动分数统计两个本人分页。
 * <p>
 * R6 变更（T5.4 / D-2⑥ 批准反转 R5 D-9）：grantCredit 在每条 record 真正 save 成功的分支收集
 * userId，返回前经 {@link NotificationService#sendBatchAfterCommit} 群发「学分发放通知」；
 * skip 与唯一键兜底跳过的学生不收集，success=0 时不注册不发送；R5 三层幂等、校验、汇总与导出逻辑不变。
 *
 * @author campus-activity
 */
@Service
@Slf4j
public class StudentCreditServiceImpl
        extends ServiceImpl<StudentCreditRecordMapper, StudentCreditRecord>
        implements StudentCreditService {

    /**
     * 学分分页大小上限（我的/管理端统一 20，R5 D-6）
     */
    private static final int PAGE_SIZE_MAX = 20;

    /**
     * 备注最大长度（student_credit_record.remark varchar(512)）
     */
    private static final int REMARK_MAX_LENGTH = 512;

    /**
     * 覆盖学分允许的最大值（decimal(5,2) 上限 99.99）
     */
    private static final BigDecimal MAX_CREDIT = new BigDecimal("99.99");

    /**
     * 学分分页可排序字段白名单（真实列名为驼峰）
     */
    private static final Set<String> SORT_FIELD_WHITELIST = new HashSet<>(java.util.Arrays.asList(
            "acquireTime", "createTime", "credit", "id"));

    /**
     * CORE D-8 综测成绩权重：A 35% / B 30% / C 20% / D 15%
     */
    private static final BigDecimal WEIGHT_A = new BigDecimal("0.35");
    private static final BigDecimal WEIGHT_B = new BigDecimal("0.30");
    private static final BigDecimal WEIGHT_C = new BigDecimal("0.20");
    private static final BigDecimal WEIGHT_D = new BigDecimal("0.15");

    /**
     * ABCD 类综测分类型值（活动分数统计/综测统计仅统计这 4 类，学时排除）
     */
    private static final List<String> SCORE_CREDIT_TYPES = Arrays.stream(CreditTypeEnum.values())
            .filter(CreditTypeEnum::isScoreType)
            .map(CreditTypeEnum::getValue)
            .collect(Collectors.toList());

    @Resource
    private StudentCreditRecordMapper studentCreditRecordMapper;

    @Resource
    private ActivityMapper activityMapper;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private UserService userService;

    /**
     * R6/T5.4：学分真正发放成功后事务提交旁路群发「学分发放通知」（D-2⑥ 反转 R5 D-9）
     */
    @Resource
    private NotificationService notificationService;

    // region 学分发放

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CreditGrantResultVO grantCredit(CreditGrantRequest request, User loginUser) {
        // 1. 登录防御（正常由拦截器保证；集成测试直接传实体）
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");

        // 2. 基础参数校验
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        Long activityId = request.getActivityId();
        ThrowUtils.throwIf(activityId == null || activityId <= 0,
                ErrorCode.PARAMS_ERROR, "活动 id 非法");
        // CORE D-10：请求 creditType 可空；非空先做枚举合法性校验（旧三值拒绝），再与活动属性比对
        String requestCreditType = StringUtils.trimToNull(request.getCreditType());
        CreditTypeEnum requestTypeEnum = null;
        if (requestCreditType != null) {
            requestTypeEnum = CreditTypeEnum.getEnumByValue(requestCreditType);
            ThrowUtils.throwIf(requestTypeEnum == null,
                    ErrorCode.PARAMS_ERROR, "学分类型非法，可选值 A/B/C/D/STUDY_HOURS");
        }
        String remark = StringUtils.trimToNull(request.getRemark());
        ThrowUtils.throwIf(remark != null && remark.length() > REMARK_MAX_LENGTH,
                ErrorCode.PARAMS_ERROR, "备注最长 512 个字符");
        BigDecimal overrideCredit = request.getOverrideCredit();
        if (overrideCredit != null) {
            ThrowUtils.throwIf(overrideCredit.signum() < 0,
                    ErrorCode.PARAMS_ERROR, "覆盖学分不能为负数");
            ThrowUtils.throwIf(overrideCredit.compareTo(MAX_CREDIT) > 0,
                    ErrorCode.PARAMS_ERROR, "覆盖学分不能超过 99.99");
            // 严格小数位校验：2.345（scale=3）拒绝，不做静默四舍五入（R5 D-4）
            ThrowUtils.throwIf(overrideCredit.scale() > 2,
                    ErrorCode.PARAMS_ERROR, "学分最多两位小数");
        }

        // 3. 活动行锁（事务内首条写/锁读；主键当前读对该行加 X 锁，同活动并发 grant 串行化）
        Activity lockedActivity = activityMapper.selectIdForUpdate(activityId);
        ThrowUtils.throwIf(lockedActivity == null,
                ErrorCode.NOT_FOUND_ERROR, "活动不存在或已删除");

        // 4. 行级权限：活动发起人或管理员（grant 不加 @AuthCheck，保证发起人可用；越权 40310）
        boolean privileged = userService.isAdmin(loginUser)
                || loginUser.getId().equals(lockedActivity.getOrganizerId());
        ThrowUtils.throwIf(!privileged,
                ErrorCode.NOT_OWNER_ERROR, "无权为该活动发放学分");

        // 4.1 CORE D-10：分值类型以活动 activityAttr 为准；请求非空时必须一致
        CreditTypeEnum typeEnum = CreditTypeEnum.getEnumByValue(lockedActivity.getActivityAttr());
        ThrowUtils.throwIf(typeEnum == null,
                ErrorCode.PARAMS_ERROR, "活动未设置有效的活动属性（A/B/C/D/STUDY_HOURS），无法发放");
        if (requestTypeEnum != null) {
            ThrowUtils.throwIf(requestTypeEnum != typeEnum,
                    ErrorCode.PARAMS_ERROR, "分值类型与活动属性不一致");
        }
        String creditType = typeEnum.getValue();

        // 5. 候选集：严格 status=3（已签到）；按 userId 去重（同一人多条 3 行只发一次）
        List<ActivitySignUp> checkedInList = activitySignUpService.list(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", activityId)
                .eq("status", SignUpStatusEnum.CHECKED_IN.getValue()));
        Map<Long, ActivitySignUp> candidateMap = new LinkedHashMap<>();
        for (ActivitySignUp signUp : checkedInList) {
            candidateMap.putIfAbsent(signUp.getUserId(), signUp);
        }
        int totalCount = candidateMap.size();

        // 6. 锁内预查已有有效学分（同活动 + 同类型），内存判重（幂等第二层）
        List<StudentCreditRecord> existingList = this.list(new QueryWrapper<StudentCreditRecord>()
                .select("userId")
                .eq("activityId", activityId)
                .eq("creditType", creditType));
        Set<Long> existingUserIds = existingList.stream()
                .map(StudentCreditRecord::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        // 7. 快照兜底：报名行缺失学号/姓名时，一次 IN 批量查 user（禁止逐条查库）
        Set<Long> missingSnapshotUserIds = candidateMap.values().stream()
                .filter(signUp -> StringUtils.isBlank(signUp.getStudentNo())
                        || StringUtils.isBlank(signUp.getUserName()))
                .map(ActivitySignUp::getUserId)
                .collect(Collectors.toSet());
        Map<Long, User> fallbackUserMap = Collections.emptyMap();
        if (!missingSnapshotUserIds.isEmpty()) {
            fallbackUserMap = userService.listByIds(missingSnapshotUserIds).stream()
                    .collect(Collectors.toMap(User::getId, user -> user, (a, b) -> a));
        }

        // 学分值：覆盖值优先（统一两位小数）；否则 ABCD 取活动 credit、STUDY_HOURS 取活动 studyHours
        BigDecimal creditValue;
        if (overrideCredit != null) {
            creditValue = overrideCredit.setScale(2, RoundingMode.HALF_UP);
        } else {
            BigDecimal activityValue = typeEnum == CreditTypeEnum.STUDY_HOURS
                    ? lockedActivity.getStudyHours() : lockedActivity.getCredit();
            creditValue = (activityValue == null ? BigDecimal.ZERO : activityValue)
                    .setScale(2, RoundingMode.HALF_UP);
        }
        Date acquireTime = new Date();

        // 8. 逐人发放：已存在计入 skip；插入异常（如非空 deleteTime 碰撞）兜底计入 skip
        int successCount = 0;
        int skipCount = 0;
        // R6 T5.4：仅收集本次真正 save 成功的 userId，用于返回前学分到账通知
        List<Long> successUserIds = new ArrayList<>();
        for (ActivitySignUp signUp : candidateMap.values()) {
            Long userId = signUp.getUserId();
            if (existingUserIds.contains(userId)) {
                skipCount++;
                continue;
            }
            StudentCreditRecord record = new StudentCreditRecord();
            record.setUserId(userId);
            record.setActivityId(activityId);
            record.setCreditType(creditType);
            // CORE D-3：发放时把活动学年/学期快照写入记录
            record.setSchoolYear(lockedActivity.getSchoolYear());
            record.setSemester(lockedActivity.getSemester());
            record.setCredit(creditValue);
            record.setStudentNo(resolveSnapshot(signUp.getStudentNo(),
                    fallbackUserMap.get(userId) == null ? null : fallbackUserMap.get(userId).getStudentNo()));
            record.setUserName(resolveSnapshot(signUp.getUserName(),
                    fallbackUserMap.get(userId) == null ? null : fallbackUserMap.get(userId).getUserName()));
            record.setAcquireTime(acquireTime);
            record.setRemark(remark);
            try {
                this.save(record);
                successCount++;
                // R6 T5.4：仅 save 真正成功才纳入通知接收人（skip/DuplicateKey 分支不收集）
                successUserIds.add(userId);
                // 同事务内防御性加入已存在集合（候选已按 userId 去重，正常不会重复）
                existingUserIds.add(userId);
            } catch (DuplicateKeyException e) {
                // 幂等第三层兜底：不抛出、不回滚整批；MySQL 单条 1062 仅该语句失败，事务仍可继续
                skipCount++;
                log.info("学分发放唯一键兜底跳过 activityId={}, userId={}, creditType={}",
                        activityId, userId, creditType);
            }
        }

        // 9. 计数自洽（理论恒等；不一致仅记录错误日志，不改变已提交结果）
        if (totalCount != successCount + skipCount) {
            log.error("学分发放计数不自洽 activityId={}, total={}, success={}, skip={}",
                    activityId, totalCount, successCount, skipCount);
        }

        // R6 T5.4（D-2⑥）：仅对本次真正发放成功的学生，在事务提交后旁路群发「学分发放通知」；
        // success=0（全 skip）时 successUserIds 为空，不注册、不发送。
        if (!successUserIds.isEmpty()) {
            List<Long> notifyUserIds = successUserIds.stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());
            if (!notifyUserIds.isEmpty()) {
                Activity creditActivity = activityMapper.selectById(activityId);
                String creditActivityTitle = creditActivity != null
                        && StringUtils.isNotBlank(creditActivity.getActivityTitle())
                        ? creditActivity.getActivityTitle() : "活动#" + activityId;
                BigDecimal totalGranted = creditValue.multiply(BigDecimal.valueOf(successCount))
                        .setScale(2, RoundingMode.HALF_UP);
                String unit = typeEnum == CreditTypeEnum.STUDY_HOURS ? "学时" : "分";
                final String creditContent = "你在活动《" + creditActivityTitle + "》中的「"
                        + typeEnum.getText() + "」已发放，每人到账 " + creditValue.toPlainString()
                        + " " + unit + "；本次共成功发放 " + successCount + " 人，合计 "
                        + totalGranted.toPlainString() + " " + unit + "。";
                notificationService.sendBatchAfterCommit(notifyUserIds, "学分发放通知", creditContent,
                        NotifyTypeEnum.CREDIT.getValue(), "activity", activityId);
            }
        }

        CreditGrantResultVO result = new CreditGrantResultVO();
        result.setTotalCount(totalCount);
        result.setSuccessCount(successCount);
        result.setSkipCount(skipCount);
        return result;
    }

    // endregion

    // region 我的分页 / 汇总

    @Override
    public Page<CreditVO> listMyCreditVOPage(CreditQueryRequest request, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        CreditQueryRequest query = request == null ? new CreditQueryRequest() : request;
        validateCreditQuery(query);
        // 强制覆盖为登录人，必须在 wrapper 构造之前；请求体夹带 userId 一律忽略（R5 D-5）
        query.setUserId(loginUser.getId());
        return doCreditPage(query);
    }

    @Override
    public CreditSummaryVO getMySummary(User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        Long userId = loginUser.getId();

        List<CreditTypeSummaryVO> rows = studentCreditRecordMapper.selectTypeSummary(userId);
        Map<String, CreditTypeSummaryVO> rowMap = rows.stream()
                .collect(Collectors.toMap(CreditTypeSummaryVO::getCreditType, item -> item, (a, b) -> a));

        // 固定按枚举顺序补零返回 5 项（A/B/C/D/STUDY_HOURS）
        List<CreditTypeSummaryVO> typeList = new ArrayList<>();
        BigDecimal totalCredit = BigDecimal.ZERO;
        int totalCount = 0;
        for (CreditTypeEnum typeEnum : CreditTypeEnum.values()) {
            CreditTypeSummaryVO item = rowMap.get(typeEnum.getValue());
            if (item == null) {
                item = new CreditTypeSummaryVO();
                item.setCreditType(typeEnum.getValue());
                item.setCreditTypeText(typeEnum.getText());
                item.setTotalCredit(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                item.setCount(0);
            } else {
                item.setCreditTypeText(typeEnum.getText());
                if (item.getTotalCredit() == null) {
                    item.setTotalCredit(BigDecimal.ZERO);
                }
                if (item.getCount() == null) {
                    item.setCount(0);
                }
            }
            typeList.add(item);
            totalCredit = totalCredit.add(item.getTotalCredit());
            totalCount += item.getCount();
        }

        // 交叉校验：汇总 count 之和应等于本人有效记录总数；不一致仅 warn（不改变返回契约）
        long dbCount = this.count(new QueryWrapper<StudentCreditRecord>().eq("userId", userId));
        if (dbCount != totalCount) {
            log.warn("学分汇总 count 交叉校验不一致 userId={}, summaryCount={}, dbCount={}",
                    userId, totalCount, dbCount);
        }

        CreditSummaryVO summary = new CreditSummaryVO();
        summary.setTotalCredit(totalCredit);
        summary.setTotalCount(totalCount);
        summary.setTypeList(typeList);
        return summary;
    }

    @Override
    public Page<ComprehensiveScoreVO> listMyComprehensiveScorePage(ComprehensiveQueryRequest request,
                                                                    User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ComprehensiveQueryRequest query = request == null ? new ComprehensiveQueryRequest() : request;
        validatePageParams(query.getCurrent(), query.getPageSize());
        String schoolYear = StringUtils.trimToNull(query.getSchoolYear());
        String semester = StringUtils.trimToNull(query.getSemester());
        int current = query.getCurrent();
        int pageSize = query.getPageSize();
        long total = studentCreditRecordMapper.countComprehensiveGroups(
                loginUser.getId(), schoolYear, semester);
        List<ComprehensiveScoreVO> records = Collections.emptyList();
        if (total > 0) {
            int offset = (current - 1) * pageSize;
            records = studentCreditRecordMapper.selectComprehensiveGroups(
                    loginUser.getId(), schoolYear, semester, offset, pageSize);
            for (ComprehensiveScoreVO vo : records) {
                vo.setScoreA(scaleScore(vo.getScoreA()));
                vo.setScoreB(scaleScore(vo.getScoreB()));
                vo.setScoreC(scaleScore(vo.getScoreC()));
                vo.setScoreD(scaleScore(vo.getScoreD()));
                // 综测成绩 = A×0.35 + B×0.30 + C×0.20 + D×0.15，2 位小数 HALF_UP
                BigDecimal totalScore = vo.getScoreA().multiply(WEIGHT_A)
                        .add(vo.getScoreB().multiply(WEIGHT_B))
                        .add(vo.getScoreC().multiply(WEIGHT_C))
                        .add(vo.getScoreD().multiply(WEIGHT_D))
                        .setScale(2, RoundingMode.HALF_UP);
                vo.setTotalScore(totalScore);
            }
        }
        Page<ComprehensiveScoreVO> voPage = new Page<>(current, pageSize, total);
        voPage.setRecords(records);
        return voPage;
    }

    @Override
    public Page<ActivityScoreVO> listMyActivityScorePage(ActivityScoreQueryRequest request, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        ActivityScoreQueryRequest query = request == null ? new ActivityScoreQueryRequest() : request;
        validatePageParams(query.getCurrent(), query.getPageSize());
        String schoolYear = StringUtils.trimToNull(query.getSchoolYear());
        String semester = StringUtils.trimToNull(query.getSemester());
        QueryWrapper<StudentCreditRecord> queryWrapper = new QueryWrapper<>();
        // 强制本人 + 仅 ABCD 类综测分（学时排除）
        queryWrapper.eq("userId", loginUser.getId());
        queryWrapper.in("creditType", SCORE_CREDIT_TYPES);
        queryWrapper.eq(schoolYear != null, "schoolYear", schoolYear);
        queryWrapper.eq(semester != null, "semester", semester);
        queryWrapper.orderByDesc("acquireTime").orderByDesc("id");
        Page<StudentCreditRecord> recordPage = this.page(
                new Page<>(query.getCurrent(), query.getPageSize()), queryWrapper);
        List<StudentCreditRecord> records = recordPage.getRecords();
        Set<Long> activityIds = records.stream()
                .map(StudentCreditRecord::getActivityId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> activityTitleMap = Collections.emptyMap();
        if (!activityIds.isEmpty()) {
            activityTitleMap = activityMapper.selectBatchIds(activityIds).stream()
                    .filter(activity -> activity.getActivityTitle() != null)
                    .collect(Collectors.toMap(Activity::getId, Activity::getActivityTitle, (a, b) -> a));
        }
        final Map<Long, String> finalTitleMap = activityTitleMap;
        List<ActivityScoreVO> voList = records.stream().map(record -> {
            ActivityScoreVO vo = new ActivityScoreVO();
            vo.setId(record.getId());
            vo.setActivityId(record.getActivityId());
            vo.setActivityTitle(finalTitleMap.get(record.getActivityId()));
            vo.setCreditType(record.getCreditType());
            CreditTypeEnum typeEnum = CreditTypeEnum.getEnumByValue(record.getCreditType());
            vo.setCreditTypeText(typeEnum == null ? null : typeEnum.getText());
            vo.setScore(scaleScore(record.getCredit()));
            vo.setSchoolYear(record.getSchoolYear());
            vo.setSemester(record.getSemester());
            return vo;
        }).collect(Collectors.toList());
        Page<ActivityScoreVO> voPage = new Page<>(recordPage.getCurrent(), recordPage.getSize(),
                recordPage.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    // endregion

    // region 管理端分页 / 导出

    @Override
    public Page<CreditVO> listAdminCreditVOPage(CreditQueryRequest request, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        CreditQueryRequest query = request == null ? new CreditQueryRequest() : request;
        validateCreditQuery(query);
        // 管理端不覆盖 userId：传入精确过滤，不传查全校
        return doCreditPage(query);
    }

    @Override
    public List<CreditVO> listExportRows(CreditQueryRequest request, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null,
                ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
        CreditQueryRequest query = request == null ? new CreditQueryRequest() : request;
        validateCreditQuery(query);
        QueryWrapper<StudentCreditRecord> queryWrapper = buildCreditQueryWrapper(query);
        long total = this.count(queryWrapper);
        ThrowUtils.throwIf(total > ActivityConstant.CREDIT_EXPORT_MAX_ROWS,
                ErrorCode.PARAMS_ERROR, "导出结果超过 10000 条，请缩小筛选范围后重试");
        // LIMIT 兜底，防止 count 与取数之间的增量突破上限（常量 int 拼接，无用户输入注入面）
        queryWrapper.last("LIMIT " + ActivityConstant.CREDIT_EXPORT_MAX_ROWS);
        List<StudentCreditRecord> records = this.list(queryWrapper);
        return buildCreditVOList(records);
    }

    // endregion

    // region 查询构造 / 装配 / 校验

    /**
     * 执行分页并批量装配 VO。
     */
    private Page<CreditVO> doCreditPage(CreditQueryRequest request) {
        QueryWrapper<StudentCreditRecord> queryWrapper = buildCreditQueryWrapper(request);
        Page<StudentCreditRecord> recordPage = this.page(
                new Page<>(request.getCurrent(), request.getPageSize()), queryWrapper);
        List<CreditVO> voList = buildCreditVOList(recordPage.getRecords());
        Page<CreditVO> voPage = new Page<>(recordPage.getCurrent(), recordPage.getSize(), recordPage.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    /**
     * 批量装配学分 VO：一次 IN 查询活动后内存映射标题，禁止 stream 内查库（N+1）。
     */
    private List<CreditVO> buildCreditVOList(List<StudentCreditRecord> records) {
        if (CollUtil.isEmpty(records)) {
            return Collections.emptyList();
        }
        Set<Long> activityIds = records.stream()
                .map(StudentCreditRecord::getActivityId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Activity> activityMap = Collections.emptyMap();
        if (!activityIds.isEmpty()) {
            activityMap = activityMapper.selectBatchIds(activityIds).stream()
                    .collect(Collectors.toMap(Activity::getId, activity -> activity, (a, b) -> a));
        }
        final Map<Long, Activity> finalActivityMap = activityMap;
        return records.stream().map(record -> {
            CreditVO vo = new CreditVO();
            BeanUtils.copyProperties(record, vo);
            CreditTypeEnum typeEnum = CreditTypeEnum.getEnumByValue(record.getCreditType());
            vo.setCreditTypeText(typeEnum == null ? null : typeEnum.getText());
            Activity activity = finalActivityMap.get(record.getActivityId());
            if (activity != null) {
                vo.setActivityTitle(activity.getActivityTitle());
            }
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 构造学分查询公共条件：userId/activityId/creditType 精确、获得时间闭区间、
     * keyword 分组 OR（学号/姓名）、排序白名单 + 默认 acquireTime DESC, id DESC 双字段稳定排序。
     */
    private QueryWrapper<StudentCreditRecord> buildCreditQueryWrapper(CreditQueryRequest request) {
        QueryWrapper<StudentCreditRecord> queryWrapper = new QueryWrapper<>();
        if (request == null) {
            queryWrapper.orderByDesc("acquireTime").orderByDesc("id");
            return queryWrapper;
        }
        queryWrapper.eq(request.getUserId() != null, "userId", request.getUserId());
        queryWrapper.eq(request.getActivityId() != null, "activityId", request.getActivityId());
        queryWrapper.eq(StringUtils.isNotBlank(request.getCreditType()),
                "creditType", StringUtils.trimToNull(request.getCreditType()));
        queryWrapper.ge(request.getAcquireTimeStart() != null,
                "acquireTime", request.getAcquireTimeStart());
        queryWrapper.le(request.getAcquireTimeEnd() != null,
                "acquireTime", request.getAcquireTimeEnd());
        String keyword = StringUtils.trimToNull(request.getKeyword());
        if (keyword != null) {
            // 分组 OR，避免污染其他 AND 条件
            queryWrapper.and(wrapper -> wrapper.like("studentNo", keyword).or().like("userName", keyword));
        }
        String sortField = request.getSortField();
        if (SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)) {
            queryWrapper.orderBy(true, isAscOrder(request.getSortOrder()), sortField);
        } else {
            queryWrapper.orderByDesc("acquireTime").orderByDesc("id");
        }
        return queryWrapper;
    }

    /**
     * 查询参数统一校验：分页 1~20、creditType 合法枚举、时间区间顺序合法。
     */
    private void validateCreditQuery(CreditQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        validatePageParams(request.getCurrent(), request.getPageSize());
        if (StringUtils.isNotBlank(request.getCreditType())) {
            ThrowUtils.throwIf(CreditTypeEnum.getEnumByValue(StringUtils.trimToNull(request.getCreditType())) == null,
                    ErrorCode.PARAMS_ERROR, "学分类型非法，可选值 A/B/C/D/STUDY_HOURS");
        }
        if (request.getAcquireTimeStart() != null && request.getAcquireTimeEnd() != null
                && request.getAcquireTimeStart().after(request.getAcquireTimeEnd())) {
            throw new com.yupi.springbootinit.exception.BusinessException(
                    ErrorCode.PARAMS_ERROR, "获得时间区间不合法：起点不能晚于终点");
        }
    }

    /**
     * 快照取值：报名行快照优先，缺失时使用 user 批量兜底值，仍缺失返回 null（列可空）。
     */
    private static String resolveSnapshot(String signUpValue, String userFallback) {
        String trimmed = StringUtils.trimToNull(signUpValue);
        return trimmed != null ? trimmed : StringUtils.trimToNull(userFallback);
    }

    /**
     * CORE 新增统计端点分页参数校验：current≥1，1≤pageSize≤20
     */
    private static void validatePageParams(int current, int pageSize) {
        ThrowUtils.throwIf(current < 1, ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(pageSize < 1 || pageSize > PAGE_SIZE_MAX,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~20 之间");
    }

    /**
     * 分值统一两位小数（null 以 0.00 兜底，HALF_UP）
     */
    private static BigDecimal scaleScore(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 解析排序方向：兼容 ascend/descend 与 asc/desc；非显式升序一律按降序处理（同 R2/R3）。
     */
    private static boolean isAscOrder(String sortOrder) {
        return "asc".equalsIgnoreCase(sortOrder) || "ascend".equalsIgnoreCase(sortOrder);
    }

    // endregion
}
