package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.mapper.StudentCreditRecordMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.credit.CreditGrantRequest;
import com.yupi.springbootinit.model.dto.credit.CreditQueryRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.StudentCreditRecord;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.CreditTypeEnum;
import com.yupi.springbootinit.model.enums.SignUpStatusEnum;
import com.yupi.springbootinit.model.vo.CreditGrantResultVO;
import com.yupi.springbootinit.model.vo.CreditSummaryVO;
import com.yupi.springbootinit.model.vo.CreditTypeSummaryVO;
import com.yupi.springbootinit.model.vo.CreditVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * R5 学生学分服务集成测试（CORE 专项口径改造：creditType 统一为 A/B/C/D/STUDY_HOURS）。
 * <p>
 * 十个用例：
 * 1. 仅 status=3 获学分 + 字段快照正确（含 0/1/2/4/5 全非签到状态不发放矩阵）；grant 缺省请求类型时按活动属性派生并快照学年/学期；
 * 2. 重复发放幂等：成功 0/跳过 N，有效行 id 集合不变；
 * 3. 不同类型独立（不同活动各一属性）+ overrideCredit 覆盖值；
 * 4. 参数/状态校验错误码 40000/40400（含旧三值拒绝、请求类型与活动属性不一致 40000）；
 * 5. 行级权限：他人活动 40310、发起人/管理员放行；
 * 6. 两线程并发双发放：活动行锁串行化，无重复活跃行、success 和=N/skip 和=N；
 * 7. 我的分页强制本人 + 过滤/分页/校验/VO 装配；
 * 8. 汇总五类型固定补零 + 与 Mapper GROUP BY 直查一致 + 与分页 total 一致；
 * 9. 管理端过滤/排序/导出取数映射 + 导出上限常量；
 * 10. 逻辑删除后可重新发放（验证可空 deleteTime 唯一键语义下不撞历史行）。
 * <p>
 * CORE 规则：一个活动仅一个 activityAttr，grant 只能按该属性发放；多类型用例通过多活动构造。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class StudentCreditServiceTest {

    private static final String PASSWORD = "r5test12345";

    @Resource
    private StudentCreditService studentCreditService;

    @Resource
    private StudentCreditRecordMapper studentCreditRecordMapper;

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivityCategoryService activityCategoryService;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private UserService userService;

    private User admin;

    private final List<Long> createdActivityIds = new ArrayList<>();

    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 必须存在");
    }

    @AfterEach
    void cleanUp() {
        if (!createdActivityIds.isEmpty()) {
            // 顺序：学分 → 报名 → 活动（全部 MP 逻辑删除，不发物理 DELETE）
            studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>()
                    .in("activityId", createdActivityIds));
            activitySignUpService.remove(new QueryWrapper<ActivitySignUp>()
                    .in("activityId", createdActivityIds));
            activityService.removeByIds(createdActivityIds);
        }
        if (!createdUserIds.isEmpty()) {
            userService.removeByIds(createdUserIds);
        }
        createdActivityIds.clear();
        createdUserIds.clear();
    }

    // region 用例 1：仅已签到获学分 + 字段

    @Test
    void grant_onlyCheckedInUsers_successAndFields() {
        long ts = System.currentTimeMillis();
        Long activityId = createActivity("ONLY3", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));

        // 2 名已签到（3）
        User checkedA = registerStudent(ts, 1);
        User checkedB = registerStudent(ts, 2);
        checkedIn(activityId, checkedA);
        checkedIn(activityId, checkedB);

        // 5 名非已签到状态：0 待审核 / 1 已报名 / 2 已取消 / 4 爽约 / 5 驳回，均不得发放
        int[] nonCheckedStatuses = {0, 1, 2, 4, 5};
        for (int i = 0; i < nonCheckedStatuses.length; i++) {
            User u = registerStudent(ts, 10 + i);
            Long signUpId = enroll(activityId, u);
            forceSignUpStatus(signUpId, nonCheckedStatuses[i]);
        }

        // CORE D-10：请求 creditType 可空，按活动 activityAttr 派生为 A
        CreditGrantResultVO result = studentCreditService.grantCredit(
                grantRequest(activityId, null, null, null), admin);

        Assertions.assertEquals(2, result.getTotalCount(), "候选仅 status=3 两人（按 userId 去重）");
        Assertions.assertEquals(2, result.getSuccessCount());
        Assertions.assertEquals(0, result.getSkipCount());

        List<StudentCreditRecord> rows = listActiveCredits(activityId, CreditTypeEnum.A.getValue());
        Assertions.assertEquals(2, rows.size(), "非 status=3 不得产生学分");
        Set<Long> grantedUserIds = rows.stream()
                .map(StudentCreditRecord::getUserId).collect(Collectors.toSet());
        Assertions.assertEquals(
                new HashSet<>(Arrays.asList(checkedA.getId(), checkedB.getId())),
                grantedUserIds,
                "学分只能发给两名 status=3 学生");

        for (StudentCreditRecord row : rows) {
            Assertions.assertEquals(0, new BigDecimal("2.00").compareTo(row.getCredit()));
            Assertions.assertEquals(CreditTypeEnum.A.getValue(), row.getCreditType());
            Assertions.assertEquals("2026-2027", row.getSchoolYear(), "学年应快照自活动");
            Assertions.assertEquals("第一学期", row.getSemester(), "学期应快照自活动");
            Assertions.assertNotNull(row.getStudentNo(), "学号快照应非空（报名行快照）");
            Assertions.assertNotNull(row.getUserName(), "姓名快照应非空");
            Assertions.assertNotNull(row.getAcquireTime());
            Assertions.assertNull(row.getDeleteTime());
            Assertions.assertNotNull(row.getId(), "IdType.AUTO 应回填主键");
        }
    }

    // endregion

    // region 用例 2：重复发放幂等

    @Test
    void grant_repeat_idempotent_zeroSuccessAllSkip() {
        long ts = System.currentTimeMillis();
        Long activityId = createActivity("REPEAT", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);

        CreditGrantResultVO first = studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.A.getValue(), null, null), admin);
        Assertions.assertEquals(2, first.getSuccessCount());

        List<Long> firstIds = listActiveCredits(activityId, CreditTypeEnum.A.getValue())
                .stream().map(StudentCreditRecord::getId).collect(Collectors.toList());

        CreditGrantResultVO second = studentCreditService.grantCredit(
                grantRequest(activityId, null, null, null), admin);
        Assertions.assertEquals(2, second.getTotalCount());
        Assertions.assertEquals(0, second.getSuccessCount());
        Assertions.assertEquals(2, second.getSkipCount());

        CreditGrantResultVO third = studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.A.getValue(), null, null), admin);
        Assertions.assertEquals(0, third.getSuccessCount());
        Assertions.assertEquals(2, third.getSkipCount());

        List<StudentCreditRecord> afterRows = listActiveCredits(activityId, CreditTypeEnum.A.getValue());
        Assertions.assertEquals(2, afterRows.size(), "重复发放不得新增有效行");
        List<Long> afterIds = afterRows.stream()
                .map(StudentCreditRecord::getId).collect(Collectors.toList());
        Assertions.assertEquals(firstIds, afterIds, "重复发放后有效行 id 集合必须不变");
    }

    // endregion

    // region 用例 3：类型独立（不同活动）+ 覆盖值

    @Test
    void grant_differentType_independentAndOverrideCredit() {
        long ts = System.currentTimeMillis();
        Long activityA = createActivity("OVERRIDE-A", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));
        Long activityB = createActivity("OVERRIDE-B", CreditTypeEnum.B, new BigDecimal("2.00"), new BigDecimal("0.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityA, u1);
        checkedIn(activityA, u2);
        checkedIn(activityB, u1);
        checkedIn(activityB, u2);

        // 活动 A 默认 2.00 发 A 类
        studentCreditService.grantCredit(
                grantRequest(activityA, CreditTypeEnum.A.getValue(), null, null), admin);

        // 活动 B 发 B 类并覆盖为 3.50 + 备注
        CreditGrantResultVO bResult = studentCreditService.grantCredit(
                grantRequest(activityB, CreditTypeEnum.B.getValue(), new BigDecimal("3.50"), "R5-UT-覆盖"), admin);
        Assertions.assertEquals(2, bResult.getSuccessCount());

        List<StudentCreditRecord> bRows = listActiveCredits(activityB, CreditTypeEnum.B.getValue());
        Assertions.assertEquals(2, bRows.size());
        for (StudentCreditRecord row : bRows) {
            Assertions.assertEquals(0, new BigDecimal("3.50").compareTo(row.getCredit()));
            Assertions.assertEquals("R5-UT-覆盖", row.getRemark());
        }

        // 活动 B 重复发放（请求类型可空）→ 全跳过
        CreditGrantResultVO repeatB = studentCreditService.grantCredit(
                grantRequest(activityB, null, new BigDecimal("3.50"), "R5-UT-覆盖"), admin);
        Assertions.assertEquals(0, repeatB.getSuccessCount());
        Assertions.assertEquals(2, repeatB.getSkipCount());

        // 活动 A 的 A 类 2.00 行不受影响
        List<StudentCreditRecord> aRows = listActiveCredits(activityA, CreditTypeEnum.A.getValue());
        Assertions.assertEquals(2, aRows.size());
        for (StudentCreditRecord row : aRows) {
            Assertions.assertEquals(0, new BigDecimal("2.00").compareTo(row.getCredit()));
        }
    }

    // endregion

    // region 用例 4：参数校验

    @Test
    void grant_invalidParams_throw40000Or40400() {
        long ts = System.currentTimeMillis();
        Long activityId = createActivity("PARAM", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));
        User candidate = registerStudent(ts, 1);
        checkedIn(activityId, candidate);

        // 记录调用前有效学分总数：本用例全部非法调用都必须零写入（用前后差值断言，兼容库内其他阶段数据）
        long creditCountBefore = studentCreditRecordMapper.selectCount(null);

        // 空请求 / activityId 缺失或非法
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(new CreditGrantRequest(), admin));
        CreditGrantRequest zeroId = grantRequest(0L, CreditTypeEnum.A.getValue(), null, null);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(zeroId, admin));

        // 非法 creditType（含旧三值 second_class/comprehensive/volunteer → 40000）
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(grantRequest(activityId, "badType", null, null), admin));
        for (String legacyType : Arrays.asList("second_class", "comprehensive", "volunteer")) {
            assertErrorCode(ErrorCode.PARAMS_ERROR,
                    () -> studentCreditService.grantCredit(
                            grantRequest(activityId, legacyType, null, null), admin));
        }
        // 请求类型与活动属性不一致 → 40000（活动 attr=A，传 B）
        BusinessException mismatch = Assertions.assertThrows(BusinessException.class,
                () -> studentCreditService.grantCredit(
                        grantRequest(activityId, CreditTypeEnum.B.getValue(), null, null), admin));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), mismatch.getCode());
        Assertions.assertEquals("分值类型与活动属性不一致", mismatch.getMessage());

        // 覆盖值：负数 / 超 99.99 / 三位小数
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(activityId, CreditTypeEnum.A.getValue(), new BigDecimal("-1"), null), admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(activityId, CreditTypeEnum.A.getValue(), new BigDecimal("100.00"), null), admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(activityId, CreditTypeEnum.A.getValue(), new BigDecimal("2.345"), null), admin));

        // 超长备注（513 字符）
        StringBuilder longRemark = new StringBuilder();
        for (int i = 0; i < 513; i++) {
            longRemark.append('a');
        }
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(activityId, CreditTypeEnum.A.getValue(), null, longRemark.toString()), admin));

        // 不存在的活动 → 40400（id 远大于自增当前值）
        assertErrorCode(ErrorCode.NOT_FOUND_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(999_999_99L, null, null, null), admin));

        // 校验失败不得产生任何学分（全部非法调用前后有效行总数一致）
        Assertions.assertEquals(creditCountBefore, studentCreditRecordMapper.selectCount(null));
    }

    // endregion

    // region 用例 5：行级权限

    @Test
    void grant_permission_ownerAndAdminAllowed_otherStudent40310() {
        // 保留账号 id=4（R3学生甲）作为越权学生；不存在则跳过该断言环境（种子数据由 R2 保证）
        User student4 = userService.getById(4L);
        Assertions.assertNotNull(student4, "保留账号 id=4 必须存在");
        User student5 = userService.getById(5L);
        Assertions.assertNotNull(student5, "保留账号 id=5 必须存在");

        // admin 的活动（organizerId=1）：学生 4 越权 → 40310
        Long adminActivityId = createActivity("PERM-ADMIN", CreditTypeEnum.A, new BigDecimal("1.00"), new BigDecimal("0.00"));
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(adminActivityId, null, null, null), student4));

        // admin 本人放行（空候选也返回 0 计数，证明通过权限与活动锁）
        CreditGrantResultVO adminOk = studentCreditService.grantCredit(
                grantRequest(adminActivityId, null, null, null), admin);
        Assertions.assertEquals(0, adminOk.getTotalCount());

        // 构造 organizerId=4 的活动（夹具改写发起人，随活动统一清理）
        Long ownerActivityId = createActivity("PERM-OWNER", CreditTypeEnum.A, new BigDecimal("1.00"), new BigDecimal("0.00"));
        activityService.update(new UpdateWrapper<Activity>()
                .eq("id", ownerActivityId)
                .set("organizerId", student4.getId()));
        long ts = System.currentTimeMillis();
        User candidate = registerStudent(ts, 1);
        checkedIn(ownerActivityId, candidate);

        // 发起人 student4 本人放行并完成发放
        CreditGrantResultVO ownerOk = studentCreditService.grantCredit(
                grantRequest(ownerActivityId, CreditTypeEnum.A.getValue(), null, null), student4);
        Assertions.assertEquals(1, ownerOk.getSuccessCount());

        // 其他学生 student5 对该活动 → 40310
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(ownerActivityId, null, null, null), student5));
    }

    // endregion

    // region 用例 6：并发双发放

    @Test
    void concurrent_doubleGrant_serialized_noDuplicate() throws InterruptedException {
        long ts = System.currentTimeMillis();
        Long activityId = createActivity("CONC", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);

        CreditGrantRequest request = grantRequest(activityId, CreditTypeEnum.A.getValue(), null, null);

        int threads = 2;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        List<CreditGrantResultVO> results = Collections.synchronizedList(new ArrayList<>());
        Set<Throwable> errors = ConcurrentHashMap.newKeySet();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    results.add(studentCreditService.grantCredit(request, admin));
                } catch (Throwable t) {
                    errors.add(t);
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        Assertions.assertTrue(done.await(30, TimeUnit.SECONDS), "并发发放应在 30s 内完成");
        pool.shutdown();
        Assertions.assertTrue(errors.isEmpty(),
                "并发 grant 不得抛出异常：" + errors.stream().map(Throwable::toString).collect(Collectors.joining(";")));

        Assertions.assertEquals(2, results.size());
        int successSum = results.stream().mapToInt(CreditGrantResultVO::getSuccessCount).sum();
        int skipSum = results.stream().mapToInt(CreditGrantResultVO::getSkipCount).sum();
        int totalSum = results.stream().mapToInt(CreditGrantResultVO::getTotalCount).sum();
        Assertions.assertEquals(2, successSum, "两事务成功数之和应恰为候选人数 2");
        Assertions.assertEquals(2, skipSum, "两事务跳过数之和应恰为 2");
        Assertions.assertEquals(4, totalSum, "两事务各自看到候选 2 人");

        List<StudentCreditRecord> rows = listActiveCredits(activityId, CreditTypeEnum.A.getValue());
        Assertions.assertEquals(2, rows.size(), "活动行锁 + 判重后有效学分行必须恰为 2，无重复活跃行");
        Set<Long> rowUserIds = rows.stream().map(StudentCreditRecord::getUserId).collect(Collectors.toSet());
        Assertions.assertEquals(2, rowUserIds.size(), "同一学生不得出现重复活跃学分");
    }

    // endregion

    // region 用例 7：我的分页

    @Test
    void myPage_forcedSelf_filtersAndPageValidation() {
        long ts = System.currentTimeMillis();
        Long activityA = createActivity("MYPAGE-A", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));
        Long activityB = createActivity("MYPAGE-B", CreditTypeEnum.B, new BigDecimal("2.00"), new BigDecimal("0.00"));
        User me = registerStudent(ts, 1);
        checkedIn(activityA, me);
        checkedIn(activityB, me);
        studentCreditService.grantCredit(
                grantRequest(activityA, CreditTypeEnum.A.getValue(), null, null), admin);
        studentCreditService.grantCredit(
                grantRequest(activityB, CreditTypeEnum.B.getValue(), new BigDecimal("3.50"), null), admin);

        // 夹带他人 userId=1（admin）必须被覆盖为登录人 me
        CreditQueryRequest query = new CreditQueryRequest();
        query.setCurrent(1);
        query.setPageSize(20);
        query.setUserId(1L);
        Page<CreditVO> page = studentCreditService.listMyCreditVOPage(query, me);
        Assertions.assertEquals(2L, page.getTotal());
        Assertions.assertTrue(page.getRecords().stream()
                .allMatch(vo -> me.getId().equals(vo.getUserId())), "我的分页不得返回他人学分");
        for (CreditVO vo : page.getRecords()) {
            Assertions.assertNotNull(vo.getCreditTypeText());
            Assertions.assertTrue(vo.getActivityTitle().startsWith("R5-SVC-MYPAGE"));
        }

        // 类型过滤
        CreditQueryRequest typeQuery = myQuery(CreditTypeEnum.A.getValue(), null, null);
        Assertions.assertEquals(1L,
                studentCreditService.listMyCreditVOPage(typeQuery, me).getTotal());

        // 关键字（学号）命中
        CreditQueryRequest keywordQuery = myQuery(null, me.getStudentNo(), null);
        Assertions.assertEquals(2L,
                studentCreditService.listMyCreditVOPage(keywordQuery, me).getTotal());

        // 分页大小 1
        CreditQueryRequest sizeOne = myQuery(null, null, null);
        sizeOne.setPageSize(1);
        Page<CreditVO> onePage = studentCreditService.listMyCreditVOPage(sizeOne, me);
        Assertions.assertEquals(2L, onePage.getTotal());
        Assertions.assertEquals(1, onePage.getRecords().size());

        // pageSize=21 → 40000
        CreditQueryRequest overSize = myQuery(null, null, null);
        overSize.setPageSize(21);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.listMyCreditVOPage(overSize, me));

        // 非法 creditType（含旧三值）→ 40000
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.listMyCreditVOPage(myQuery("bad", null, null), me));
        for (String legacyType : Arrays.asList("second_class", "comprehensive", "volunteer")) {
            assertErrorCode(ErrorCode.PARAMS_ERROR,
                    () -> studentCreditService.listMyCreditVOPage(myQuery(legacyType, null, null), me));
        }

        // 时间区间起点晚于终点 → 40000
        CreditQueryRequest badRange = myQuery(null, null, null);
        badRange.setAcquireTimeStart(new Date(System.currentTimeMillis() + 60_000L));
        badRange.setAcquireTimeEnd(new Date(System.currentTimeMillis() - 60_000L));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.listMyCreditVOPage(badRange, me));
    }

    // endregion

    // region 用例 8：汇总

    @Test
    void summary_groupByType_zeroFillAndTotalMatch() {
        long ts = System.currentTimeMillis();
        Long activityA = createActivity("SUMMARY-A", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));
        Long activityB = createActivity("SUMMARY-B", CreditTypeEnum.B, new BigDecimal("3.50"), new BigDecimal("0.00"));
        Long activityC = createActivity("SUMMARY-C", CreditTypeEnum.C, new BigDecimal("1.00"), new BigDecimal("0.00"));
        Long activityD = createActivity("SUMMARY-D", CreditTypeEnum.D, new BigDecimal("1.50"), new BigDecimal("0.00"));
        Long activityH = createActivity("SUMMARY-H", CreditTypeEnum.STUDY_HOURS,
                new BigDecimal("0.00"), new BigDecimal("2.00"));
        User me = registerStudent(ts, 1);
        for (Long aid : Arrays.asList(activityA, activityB, activityC, activityD, activityH)) {
            checkedIn(aid, me);
        }

        // 五类型各发一条：A=2.00 B=3.50 C=1.00 D=1.50 STUDY_HOURS=2.00（学时由 studyHours 派生）
        studentCreditService.grantCredit(grantRequest(activityA, null, null, null), admin);
        studentCreditService.grantCredit(grantRequest(activityB, null, null, null), admin);
        studentCreditService.grantCredit(grantRequest(activityC, null, null, null), admin);
        studentCreditService.grantCredit(grantRequest(activityD, null, null, null), admin);
        studentCreditService.grantCredit(grantRequest(activityH, null, null, null), admin);

        // 学时记录分值为活动 studyHours=2.00
        List<StudentCreditRecord> hourRows = listActiveCredits(activityH, CreditTypeEnum.STUDY_HOURS.getValue());
        Assertions.assertEquals(1, hourRows.size());
        Assertions.assertEquals(0, new BigDecimal("2.00").compareTo(hourRows.get(0).getCredit()));

        CreditSummaryVO summary = studentCreditService.getMySummary(me);
        Assertions.assertNotNull(summary.getTypeList());
        Assertions.assertEquals(5, summary.getTypeList().size(), "固定返回五类型补零行");
        List<CreditTypeEnum> expectedOrder = Arrays.asList(CreditTypeEnum.A, CreditTypeEnum.B,
                CreditTypeEnum.C, CreditTypeEnum.D, CreditTypeEnum.STUDY_HOURS);
        for (int i = 0; i < expectedOrder.size(); i++) {
            Assertions.assertEquals(expectedOrder.get(i).getValue(), summary.getTypeList().get(i).getCreditType());
            Assertions.assertEquals(expectedOrder.get(i).getText(), summary.getTypeList().get(i).getCreditTypeText());
        }
        Assertions.assertEquals(5, summary.getTotalCount());
        Assertions.assertEquals(0, new BigDecimal("10.00").compareTo(summary.getTotalCredit()),
                "五类型分值合计应为 2.00+3.50+1.00+1.50+2.00=10.00（混合单位仅作数值合计）");

        // 与 Mapper GROUP BY 直查逐值比对
        List<CreditTypeSummaryVO> dbRows = studentCreditRecordMapper.selectTypeSummary(me.getId());
        Map<String, CreditTypeSummaryVO> dbMap = dbRows.stream()
                .collect(Collectors.toMap(CreditTypeSummaryVO::getCreditType, r -> r, (a, b) -> a));
        for (CreditTypeSummaryVO item : summary.getTypeList()) {
            CreditTypeSummaryVO dbItem = dbMap.get(item.getCreditType());
            Assertions.assertNotNull(dbItem);
            Assertions.assertEquals(dbItem.getCount(), item.getCount());
            Assertions.assertEquals(0, dbItem.getTotalCredit().compareTo(item.getTotalCredit()));
        }

        // 与明细分页 total 一致
        Page<CreditVO> page = studentCreditService.listMyCreditVOPage(myQuery(null, null, null), me);
        Assertions.assertEquals(summary.getTotalCount().longValue(), page.getTotal());

        // 逻辑删除学时类型后：该类型补 0、仍为 5 项、totalCount=4
        studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>()
                .eq("userId", me.getId())
                .eq("creditType", CreditTypeEnum.STUDY_HOURS.getValue()));
        CreditSummaryVO afterDelete = studentCreditService.getMySummary(me);
        Assertions.assertEquals(5, afterDelete.getTypeList().size());
        CreditTypeSummaryVO hoursItem = afterDelete.getTypeList().get(4);
        Assertions.assertEquals(CreditTypeEnum.STUDY_HOURS.getValue(), hoursItem.getCreditType());
        Assertions.assertEquals(0, hoursItem.getCount());
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(hoursItem.getTotalCredit()));
        Assertions.assertEquals(4, afterDelete.getTotalCount());
    }

    // endregion

    // region 用例 9：管理端过滤 + 导出取数

    @Test
    void adminList_filtersAndExportRows_mapping() {
        long ts = System.currentTimeMillis();
        Long activityA = createActivity("ADMIN-A", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));
        Long activityB = createActivity("ADMIN-B", CreditTypeEnum.B, new BigDecimal("3.50"), new BigDecimal("0.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityA, u1);
        checkedIn(activityA, u2);
        checkedIn(activityB, u1);
        checkedIn(activityB, u2);
        studentCreditService.grantCredit(
                grantRequest(activityA, CreditTypeEnum.A.getValue(), null, null), admin);
        studentCreditService.grantCredit(
                grantRequest(activityB, CreditTypeEnum.B.getValue(), null, null), admin);

        // 基础：活动 A + A 类 = 2 行
        CreditQueryRequest base = adminQuery();
        base.setActivityId(activityA);
        base.setCreditType(CreditTypeEnum.A.getValue());
        Page<CreditVO> aPage = studentCreditService.listAdminCreditVOPage(base, admin);
        Assertions.assertEquals(2L, aPage.getTotal());

        // 管理端可按 userId 精确过滤：两活动各一条 = 2 行
        CreditQueryRequest byUser = adminQuery();
        byUser.setUserId(u1.getId());
        byUser.setKeyword(u1.getStudentNo());
        Assertions.assertEquals(2L, studentCreditService.listAdminCreditVOPage(byUser, admin).getTotal(),
                "同一学生在两个活动各一条共 2 行");

        // 关键字（活动 A/B 两活动共 4 行，按学号命中本用例 4 行中的 2 行/学生）
        CreditQueryRequest keyword = adminQuery();
        keyword.setKeyword(u1.getStudentNo());
        Assertions.assertEquals(2L, studentCreditService.listAdminCreditVOPage(keyword, admin).getTotal());

        // 时间区间命中 / 不命中
        CreditQueryRequest inWindow = adminQuery();
        inWindow.setActivityId(activityA);
        inWindow.setAcquireTimeStart(new Date(System.currentTimeMillis() - 60_000L));
        inWindow.setAcquireTimeEnd(new Date(System.currentTimeMillis() + 60_000L));
        Assertions.assertEquals(2L, studentCreditService.listAdminCreditVOPage(inWindow, admin).getTotal());

        CreditQueryRequest outWindow = adminQuery();
        outWindow.setActivityId(activityA);
        outWindow.setAcquireTimeStart(new Date(System.currentTimeMillis() - 600_000L));
        outWindow.setAcquireTimeEnd(new Date(System.currentTimeMillis() - 540_000L));
        Assertions.assertEquals(0L, studentCreditService.listAdminCreditVOPage(outWindow, admin).getTotal());

        // 按学分升序：首行应为 2.00
        CreditQueryRequest ascCredit = adminQuery();
        ascCredit.setActivityId(activityA);
        ascCredit.setSortField("credit");
        ascCredit.setSortOrder("asc");
        Page<CreditVO> sorted = studentCreditService.listAdminCreditVOPage(ascCredit, admin);
        Assertions.assertEquals(2L, sorted.getTotal());
        Assertions.assertEquals(0, new BigDecimal("2.00").compareTo(sorted.getRecords().get(0).getCredit()));

        // 导出取数：与同条件 count 一致，VO 展示字段齐备
        CreditQueryRequest exportQuery = adminQuery();
        exportQuery.setActivityId(activityB);
        exportQuery.setCreditType(CreditTypeEnum.B.getValue());
        List<CreditVO> exportRows = studentCreditService.listExportRows(exportQuery, admin);
        Assertions.assertEquals(2, exportRows.size());
        for (CreditVO row : exportRows) {
            Assertions.assertEquals("B类科学文化素质", row.getCreditTypeText());
            Assertions.assertNotNull(row.getActivityTitle());
            Assertions.assertNotNull(row.getAcquireTime());
        }

        // 导出上限常量（10001 行分支不构造数据，沿用 R3 同构逻辑已验证，build 显式声明）
        Assertions.assertEquals(10000, ActivityConstant.CREDIT_EXPORT_MAX_ROWS);
    }

    // endregion

    // region 用例 10：逻辑删除后重发

    @Test
    void grant_afterLogicalDelete_canReGrant() throws InterruptedException {
        long ts = System.currentTimeMillis();
        Long activityId = createActivity("REGrant", CreditTypeEnum.A, new BigDecimal("2.00"), new BigDecimal("0.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);

        CreditGrantRequest request = grantRequest(
                activityId, CreditTypeEnum.A.getValue(), null, null);
        CreditGrantResultVO first = studentCreditService.grantCredit(request, admin);
        Assertions.assertEquals(2, first.getSuccessCount());
        List<Long> oldIds = listActiveCredits(activityId, CreditTypeEnum.A.getValue())
                .stream().map(StudentCreditRecord::getId).collect(Collectors.toList());

        // 模拟清理：按活动逻辑删除全部学分（deleteTime 置值，物理行保留）
        int deleted = studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>()
                .eq("activityId", activityId));
        Assertions.assertEquals(2, deleted);
        Assertions.assertEquals(0L, studentCreditRecordMapper.selectCount(new QueryWrapper<StudentCreditRecord>()
                .eq("activityId", activityId)));

        // 【DV-R5-02 / TD-20】uk_user_activity_credit 末列 deleteTime 为秒级 datetime，MP 逻辑删除 delval=now()；
        // 同一 (userId,activityId,creditType) 在同一秒内被第二次逻辑删除时，会与第一代删除行形成完全相同的
        // 唯一键而抛 DuplicateKey。等待 1.1s 确保本用例 @AfterEach 对重发后第二代行的删除 now() 与第一代删除落在不同秒。
        Thread.sleep(1100L);

        // 重新发放：活跃行无 NULL 唯一键冲突，成功 2 行且为新 id
        CreditGrantResultVO reGrant = studentCreditService.grantCredit(request, admin);
        Assertions.assertEquals(2, reGrant.getTotalCount());
        Assertions.assertEquals(2, reGrant.getSuccessCount());
        Assertions.assertEquals(0, reGrant.getSkipCount());

        List<StudentCreditRecord> newRows = listActiveCredits(activityId, CreditTypeEnum.A.getValue());
        Assertions.assertEquals(2, newRows.size());
        List<Long> newIds = newRows.stream().map(StudentCreditRecord::getId).collect(Collectors.toList());
        Assertions.assertTrue(Collections.disjoint(oldIds, newIds), "重发应插入新行而非复活旧逻辑删除行");
    }

    // endregion

    // region 辅助方法

    /**
     * 经 admin 合法建活动（含活动属性/分值/学时/学年学期），收集 id 供 @AfterEach 清理。
     */
    private Long createActivity(String tag, CreditTypeEnum attr, BigDecimal credit, BigDecimal studyHours) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("R5-SVC-" + tag + "-" + System.currentTimeMillis());
        request.setActivityDesc("CORE 夹具活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("R5测试地点-" + tag);
        request.setMaxParticipants(100);
        request.setNeedAudit(0);
        request.setCredit(credit);
        request.setNeedAudit(0);
        request.setActivityAttr(attr.getValue());
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("R5-CORE-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear("2026-2027");
        request.setSemester("第一学期");
        request.setStudyHours(studyHours);
        request.setSignUpStartTime(new Date(now.getTime() - 24L * 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 24L * 3600_000L));
        request.setStartTime(new Date(now.getTime() + 48L * 3600_000L));
        request.setEndTime(new Date(now.getTime() + 72L * 3600_000L));
        Long activityId = activityService.addActivity(request, admin);
        createdActivityIds.add(activityId);
        return activityId;
    }

    /**
     * 注册 R5 前缀学生并补全学号/姓名快照，收集 id 供清理。
     */
    private User registerStudent(long timestamp, int index) {
        String suffix = String.format("%02d", index);
        String userAccount = "r5t" + timestamp + suffix;
        long userId = userService.userRegister(userAccount, PASSWORD, PASSWORD);
        User user = userService.getById(userId);
        user.setStudentNo("R5T" + timestamp + suffix);
        user.setUserName("R5学分" + index + "号");
        userService.updateById(user);
        createdUserIds.add(userId);
        return userService.getById(userId);
    }

    /**
     * 报名（needAudit=0 活动报名后直接 status=1），返回报名 id。
     */
    private Long enroll(Long activityId, User user) {
        com.yupi.springbootinit.model.dto.signup.SignUpAddRequest request =
                new com.yupi.springbootinit.model.dto.signup.SignUpAddRequest();
        request.setActivityId(activityId);
        return activitySignUpService.addSignUp(request, user);
    }

    /**
     * 报名并直接条件更新为 status=3（已签到），稳定构造学分候选夹具（绕过签到码/时间窗）。
     */
    private void checkedIn(Long activityId, User user) {
        Long signUpId = enroll(activityId, user);
        forceSignUpStatus(signUpId, SignUpStatusEnum.CHECKED_IN.getValue());
    }

    private void forceSignUpStatus(Long signUpId, int status) {
        activitySignUpService.update(new UpdateWrapper<ActivitySignUp>()
                .eq("id", signUpId)
                .set("status", status));
    }

    private CreditGrantRequest grantRequest(Long activityId, String creditType,
                                            BigDecimal overrideCredit, String remark) {
        CreditGrantRequest request = new CreditGrantRequest();
        request.setActivityId(activityId);
        request.setCreditType(creditType);
        request.setOverrideCredit(overrideCredit);
        request.setRemark(remark);
        return request;
    }

    private CreditQueryRequest myQuery(String creditType, String keyword, Integer pageSize) {
        CreditQueryRequest request = new CreditQueryRequest();
        request.setCurrent(1);
        request.setPageSize(pageSize == null ? 20 : pageSize);
        request.setCreditType(creditType);
        request.setKeyword(keyword);
        return request;
    }

    private CreditQueryRequest adminQuery() {
        CreditQueryRequest request = new CreditQueryRequest();
        request.setCurrent(1);
        request.setPageSize(20);
        return request;
    }

    private List<StudentCreditRecord> listActiveCredits(Long activityId, String creditType) {
        return studentCreditRecordMapper.selectList(new QueryWrapper<StudentCreditRecord>()
                .eq("activityId", activityId)
                .eq("creditType", creditType)
                .orderByAsc("userId"));
    }

    private void assertErrorCode(ErrorCode expected, Executable executable) {
        BusinessException exception = Assertions.assertThrows(BusinessException.class, executable);
        Assertions.assertEquals(expected.getCode(), exception.getCode(),
                "预期错误码 " + expected.getCode() + " 实际 " + exception.getCode());
    }

    // endregion
}
