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
 * R5 学生学分服务集成测试（plan §5.1，G6 服务层证据）。
 * <p>
 * 十个用例：
 * 1. 仅 status=3 获学分 + 字段快照正确（含 0/1/2/4/5 全非签到状态不发放矩阵）；
 * 2. 重复发放幂等：成功 0/跳过 N，有效行 id 集合不变；
 * 3. 不同类型独立 + overrideCredit 覆盖值；
 * 4. 参数/状态校验错误码 40000/40400；
 * 5. 行级权限：他人活动 40310、发起人/管理员放行；
 * 6. 两线程并发双发放：活动行锁串行化，无重复活跃行、success 和=N/skip 和=N；
 * 7. 我的分页强制本人 + 过滤/分页/校验/VO 装配；
 * 8. 汇总三类型固定补零 + 与 Mapper GROUP BY 直查一致 + 与分页 total 一致；
 * 9. 管理端过滤/排序/导出取数映射 + 导出上限常量；
 * 10. 逻辑删除后可重新发放（验证可空 deleteTime 唯一键语义下不撞历史行）。
 * <p>
 * 夹具活动经 {@code activityService.addActivity} 以合法时间窗创建（admin），报名经
 * {@code addSignUp} 后用条件 UPDATE 构造目标 status；全部测试真实提交（类上无 &#64;Transactional，
 * 保证并发用例 FOR UPDATE 跨连接互斥），&#64;AfterEach 按 学分→报名→活动→用户 顺序 MP 逻辑删除。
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
        Long activityId = createR5Activity("ONLY3", new BigDecimal("2.00"));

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

        CreditGrantResultVO result = studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);

        Assertions.assertEquals(2, result.getTotalCount(), "候选仅 status=3 两人（按 userId 去重）");
        Assertions.assertEquals(2, result.getSuccessCount());
        Assertions.assertEquals(0, result.getSkipCount());

        List<StudentCreditRecord> rows = listActiveCredits(activityId, CreditTypeEnum.SECOND_CLASS.getValue());
        Assertions.assertEquals(2, rows.size(), "非 status=3 不得产生学分");
        Set<Long> grantedUserIds = rows.stream()
                .map(StudentCreditRecord::getUserId).collect(Collectors.toSet());
        Assertions.assertEquals(
                new HashSet<>(Arrays.asList(checkedA.getId(), checkedB.getId())),
                grantedUserIds,
                "学分只能发给两名 status=3 学生");

        for (StudentCreditRecord row : rows) {
            Assertions.assertEquals(0, new BigDecimal("2.00").compareTo(row.getCredit()));
            Assertions.assertEquals(CreditTypeEnum.SECOND_CLASS.getValue(), row.getCreditType());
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
        Long activityId = createR5Activity("REPEAT", new BigDecimal("2.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);

        CreditGrantResultVO first = studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);
        Assertions.assertEquals(2, first.getSuccessCount());

        List<Long> firstIds = listActiveCredits(activityId, CreditTypeEnum.SECOND_CLASS.getValue())
                .stream().map(StudentCreditRecord::getId).collect(Collectors.toList());

        CreditGrantResultVO second = studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);
        Assertions.assertEquals(2, second.getTotalCount());
        Assertions.assertEquals(0, second.getSuccessCount());
        Assertions.assertEquals(2, second.getSkipCount());

        CreditGrantResultVO third = studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);
        Assertions.assertEquals(0, third.getSuccessCount());
        Assertions.assertEquals(2, third.getSkipCount());

        List<StudentCreditRecord> afterRows = listActiveCredits(activityId, CreditTypeEnum.SECOND_CLASS.getValue());
        Assertions.assertEquals(2, afterRows.size(), "重复发放不得新增有效行");
        List<Long> afterIds = afterRows.stream()
                .map(StudentCreditRecord::getId).collect(Collectors.toList());
        Assertions.assertEquals(firstIds, afterIds, "重复发放后有效行 id 集合必须不变");
    }

    // endregion

    // region 用例 3：类型独立 + 覆盖值

    @Test
    void grant_differentType_independentAndOverrideCredit() {
        long ts = System.currentTimeMillis();
        Long activityId = createR5Activity("OVERRIDE", new BigDecimal("2.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);

        // 先发放第二课堂（活动默认 2.00）
        studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);

        // 再发综测并覆盖为 3.50 + 备注
        CreditGrantResultVO compResult = studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.COMPREHENSIVE.getValue(),
                        new BigDecimal("3.50"), "R5-UT-覆盖"), admin);
        Assertions.assertEquals(2, compResult.getSuccessCount());

        List<StudentCreditRecord> compRows =
                listActiveCredits(activityId, CreditTypeEnum.COMPREHENSIVE.getValue());
        Assertions.assertEquals(2, compRows.size());
        for (StudentCreditRecord row : compRows) {
            Assertions.assertEquals(0, new BigDecimal("3.50").compareTo(row.getCredit()));
            Assertions.assertEquals("R5-UT-覆盖", row.getRemark());
        }

        // 重复综测 → 全跳过
        CreditGrantResultVO repeatComp = studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.COMPREHENSIVE.getValue(),
                        new BigDecimal("3.50"), "R5-UT-覆盖"), admin);
        Assertions.assertEquals(0, repeatComp.getSuccessCount());
        Assertions.assertEquals(2, repeatComp.getSkipCount());

        // 第二课堂 2.00 行不受影响
        List<StudentCreditRecord> secondRows =
                listActiveCredits(activityId, CreditTypeEnum.SECOND_CLASS.getValue());
        Assertions.assertEquals(2, secondRows.size());
        for (StudentCreditRecord row : secondRows) {
            Assertions.assertEquals(0, new BigDecimal("2.00").compareTo(row.getCredit()));
        }
    }

    // endregion

    // region 用例 4：参数校验

    @Test
    void grant_invalidParams_throw40000Or40400() {
        // 记录调用前有效学分总数：本用例全部非法调用都必须零写入（用前后差值断言，兼容库内其他阶段数据）
        long creditCountBefore = studentCreditRecordMapper.selectCount(null);

        // 空请求 / activityId 缺失或非法
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(new CreditGrantRequest(), admin));
        CreditGrantRequest zeroId = grantRequest(0L, CreditTypeEnum.SECOND_CLASS.getValue(), null, null);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(zeroId, admin));

        // 非法 creditType
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(1L, "badType", null, null), admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(1L, null, null, null), admin));

        // 覆盖值：负数 / 超 99.99 / 三位小数
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(1L, CreditTypeEnum.SECOND_CLASS.getValue(),
                                new BigDecimal("-1"), null), admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(1L, CreditTypeEnum.SECOND_CLASS.getValue(),
                                new BigDecimal("100.00"), null), admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(1L, CreditTypeEnum.SECOND_CLASS.getValue(),
                                new BigDecimal("2.345"), null), admin));

        // 超长备注（513 字符）
        StringBuilder longRemark = new StringBuilder();
        for (int i = 0; i < 513; i++) {
            longRemark.append('a');
        }
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(1L, CreditTypeEnum.SECOND_CLASS.getValue(),
                                null, longRemark.toString()), admin));

        // 不存在的活动 → 40400（id 远大于自增当前值）
        assertErrorCode(ErrorCode.NOT_FOUND_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(999_999_99L, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin));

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
        Long adminActivityId = createR5Activity("PERM-ADMIN", new BigDecimal("1.00"));
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(adminActivityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null),
                        student4));

        // admin 本人放行（空候选也返回 0 计数，证明通过权限与活动锁）
        CreditGrantResultVO adminOk = studentCreditService.grantCredit(
                grantRequest(adminActivityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);
        Assertions.assertEquals(0, adminOk.getTotalCount());

        // 构造 organizerId=4 的活动（夹具改写发起人，随活动统一清理）
        Long ownerActivityId = createR5Activity("PERM-OWNER", new BigDecimal("1.00"));
        activityService.update(new UpdateWrapper<Activity>()
                .eq("id", ownerActivityId)
                .set("organizerId", student4.getId()));
        long ts = System.currentTimeMillis();
        User candidate = registerStudent(ts, 1);
        checkedIn(ownerActivityId, candidate);

        // 发起人 student4 本人放行并完成发放
        CreditGrantResultVO ownerOk = studentCreditService.grantCredit(
                grantRequest(ownerActivityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), student4);
        Assertions.assertEquals(1, ownerOk.getSuccessCount());

        // 其他学生 student5 对该活动 → 40310
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> studentCreditService.grantCredit(
                        grantRequest(ownerActivityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null),
                        student5));
    }

    // endregion

    // region 用例 6：并发双发放

    @Test
    void concurrent_doubleGrant_serialized_noDuplicate() throws InterruptedException {
        long ts = System.currentTimeMillis();
        Long activityId = createR5Activity("CONC", new BigDecimal("2.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);

        CreditGrantRequest request = grantRequest(
                activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null);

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

        List<StudentCreditRecord> rows = listActiveCredits(activityId, CreditTypeEnum.SECOND_CLASS.getValue());
        Assertions.assertEquals(2, rows.size(), "活动行锁 + 判重后有效学分行必须恰为 2，无重复活跃行");
        Set<Long> rowUserIds = rows.stream().map(StudentCreditRecord::getUserId).collect(Collectors.toSet());
        Assertions.assertEquals(2, rowUserIds.size(), "同一学生不得出现重复活跃学分");
    }

    // endregion

    // region 用例 7：我的分页

    @Test
    void myPage_forcedSelf_filtersAndPageValidation() {
        long ts = System.currentTimeMillis();
        Long activityId = createR5Activity("MYPAGE", new BigDecimal("2.00"));
        User me = registerStudent(ts, 1);
        checkedIn(activityId, me);
        studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);
        studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.COMPREHENSIVE.getValue(),
                        new BigDecimal("3.50"), null), admin);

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
        CreditQueryRequest typeQuery = myQuery(CreditTypeEnum.SECOND_CLASS.getValue(), null, null);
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

        // 非法 creditType → 40000
        CreditQueryRequest badType = myQuery("bad", null, null);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> studentCreditService.listMyCreditVOPage(badType, me));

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
        Long activityId = createR5Activity("SUMMARY", new BigDecimal("2.00"));
        User me = registerStudent(ts, 1);
        checkedIn(activityId, me);

        // 三类型各发一条：2.00 + 3.50 + 1.50
        studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);
        studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.COMPREHENSIVE.getValue(),
                        new BigDecimal("3.50"), null), admin);
        studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.VOLUNTEER.getValue(),
                        new BigDecimal("1.50"), null), admin);

        CreditSummaryVO summary = studentCreditService.getMySummary(me);
        Assertions.assertNotNull(summary.getTypeList());
        Assertions.assertEquals(3, summary.getTypeList().size(), "固定返回三类型补零行");
        Assertions.assertEquals(CreditTypeEnum.SECOND_CLASS.getValue(), summary.getTypeList().get(0).getCreditType());
        Assertions.assertEquals(CreditTypeEnum.COMPREHENSIVE.getValue(), summary.getTypeList().get(1).getCreditType());
        Assertions.assertEquals(CreditTypeEnum.VOLUNTEER.getValue(), summary.getTypeList().get(2).getCreditType());
        Assertions.assertEquals("第二课堂", summary.getTypeList().get(0).getCreditTypeText());
        Assertions.assertEquals(3, summary.getTotalCount());
        Assertions.assertEquals(0, new BigDecimal("7.00").compareTo(summary.getTotalCredit()),
                "三类型分值合计应为 2.00+3.50+1.50=7.00（混合单位仅作数值合计）");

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

        // 逻辑删除志愿类型后：该类型补 0、仍为 3 项、totalCount=2
        studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>()
                .eq("userId", me.getId())
                .eq("creditType", CreditTypeEnum.VOLUNTEER.getValue()));
        CreditSummaryVO afterDelete = studentCreditService.getMySummary(me);
        Assertions.assertEquals(3, afterDelete.getTypeList().size());
        CreditTypeSummaryVO volunteer = afterDelete.getTypeList().get(2);
        Assertions.assertEquals(CreditTypeEnum.VOLUNTEER.getValue(), volunteer.getCreditType());
        Assertions.assertEquals(0, volunteer.getCount());
        Assertions.assertEquals(0, BigDecimal.ZERO.compareTo(volunteer.getTotalCredit()));
        Assertions.assertEquals(2, afterDelete.getTotalCount());
    }

    // endregion

    // region 用例 9：管理端过滤 + 导出取数

    @Test
    void adminList_filtersAndExportRows_mapping() {
        long ts = System.currentTimeMillis();
        Long activityId = createR5Activity("ADMIN", new BigDecimal("2.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);
        studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null), admin);
        studentCreditService.grantCredit(
                grantRequest(activityId, CreditTypeEnum.COMPREHENSIVE.getValue(),
                        new BigDecimal("3.50"), null), admin);

        // 基础：活动 + 第二课堂 = 2 行
        CreditQueryRequest base = adminQuery();
        base.setActivityId(activityId);
        base.setCreditType(CreditTypeEnum.SECOND_CLASS.getValue());
        Page<CreditVO> secondPage = studentCreditService.listAdminCreditVOPage(base, admin);
        Assertions.assertEquals(2L, secondPage.getTotal());

        // 管理端可按 userId 精确过滤
        CreditQueryRequest byUser = adminQuery();
        byUser.setActivityId(activityId);
        byUser.setUserId(u1.getId());
        Assertions.assertEquals(2L, studentCreditService.listAdminCreditVOPage(byUser, admin).getTotal(),
                "同一学生在该活动有两种类型共 2 行");

        // 关键字
        CreditQueryRequest keyword = adminQuery();
        keyword.setActivityId(activityId);
        keyword.setKeyword(u1.getStudentNo());
        Assertions.assertEquals(2L, studentCreditService.listAdminCreditVOPage(keyword, admin).getTotal());

        // 时间区间命中 / 不命中
        CreditQueryRequest inWindow = adminQuery();
        inWindow.setActivityId(activityId);
        inWindow.setAcquireTimeStart(new Date(System.currentTimeMillis() - 60_000L));
        inWindow.setAcquireTimeEnd(new Date(System.currentTimeMillis() + 60_000L));
        Assertions.assertEquals(4L, studentCreditService.listAdminCreditVOPage(inWindow, admin).getTotal());

        CreditQueryRequest outWindow = adminQuery();
        outWindow.setActivityId(activityId);
        outWindow.setAcquireTimeStart(new Date(System.currentTimeMillis() - 600_000L));
        outWindow.setAcquireTimeEnd(new Date(System.currentTimeMillis() - 540_000L));
        Assertions.assertEquals(0L, studentCreditService.listAdminCreditVOPage(outWindow, admin).getTotal());

        // 按学分升序：首行应为 2.00
        CreditQueryRequest ascCredit = adminQuery();
        ascCredit.setActivityId(activityId);
        ascCredit.setSortField("credit");
        ascCredit.setSortOrder("asc");
        Page<CreditVO> sorted = studentCreditService.listAdminCreditVOPage(ascCredit, admin);
        Assertions.assertEquals(4L, sorted.getTotal());
        Assertions.assertEquals(0, new BigDecimal("2.00").compareTo(sorted.getRecords().get(0).getCredit()));

        // 导出取数：与同条件 count 一致，VO 展示字段齐备
        CreditQueryRequest exportQuery = adminQuery();
        exportQuery.setActivityId(activityId);
        exportQuery.setCreditType(CreditTypeEnum.COMPREHENSIVE.getValue());
        List<CreditVO> exportRows = studentCreditService.listExportRows(exportQuery, admin);
        Assertions.assertEquals(2, exportRows.size());
        for (CreditVO row : exportRows) {
            Assertions.assertNotNull(row.getCreditTypeText());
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
        Long activityId = createR5Activity("REGrant", new BigDecimal("2.00"));
        User u1 = registerStudent(ts, 1);
        User u2 = registerStudent(ts, 2);
        checkedIn(activityId, u1);
        checkedIn(activityId, u2);

        CreditGrantRequest request = grantRequest(
                activityId, CreditTypeEnum.SECOND_CLASS.getValue(), null, null);
        CreditGrantResultVO first = studentCreditService.grantCredit(request, admin);
        Assertions.assertEquals(2, first.getSuccessCount());
        List<Long> oldIds = listActiveCredits(activityId, CreditTypeEnum.SECOND_CLASS.getValue())
                .stream().map(StudentCreditRecord::getId).collect(Collectors.toList());

        // 模拟清理：按活动逻辑删除全部学分（deleteTime 置值，物理行保留）
        int deleted = studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>()
                .eq("activityId", activityId));
        Assertions.assertEquals(2, deleted);
        Assertions.assertEquals(0L, studentCreditRecordMapper.selectCount(new QueryWrapper<StudentCreditRecord>()
                .eq("activityId", activityId)));

        // 【DV-R5-02 / TD-20】uk_user_activity_credit 末列 deleteTime 为秒级 datetime，MP 逻辑删除 delval=now()；
        // 同一 (userId,activityId,creditType) 在同一秒内被第二次逻辑删除时，会与第一代删除行形成完全相同的
        // 唯一键而抛 DuplicateKey（首轮实测 Duplicate entry '351-143-second_class-2026-12-17 18:20:21'）。
        // 等待 1.1s 确保本用例 @AfterEach 对重发后第二代行的删除 now() 与第一代删除落在不同秒。
        // 仅测试时序适配：仍走 mapper.delete 的 MP 逻辑删除，不改变 T5.12 的删除/重发/断言口径；
        // R5 无学分删除端点，生产路径不触发该同秒二次删除（见 build §9 与根 plan TD-20）。
        Thread.sleep(1100L);

        // 重新发放：活跃行无 NULL 唯一键冲突，成功 2 行且为新 id
        CreditGrantResultVO reGrant = studentCreditService.grantCredit(request, admin);
        Assertions.assertEquals(2, reGrant.getTotalCount());
        Assertions.assertEquals(2, reGrant.getSuccessCount());
        Assertions.assertEquals(0, reGrant.getSkipCount());

        List<StudentCreditRecord> newRows = listActiveCredits(activityId, CreditTypeEnum.SECOND_CLASS.getValue());
        Assertions.assertEquals(2, newRows.size());
        List<Long> newIds = newRows.stream().map(StudentCreditRecord::getId).collect(Collectors.toList());
        Assertions.assertTrue(Collections.disjoint(oldIds, newIds), "重发应插入新行而非复活旧逻辑删除行");
    }

    // endregion

    // region 辅助方法

    /**
     * 经 admin 合法建活动（含 credit），收集 id 供 @AfterEach 清理。
     */
    private Long createR5Activity(String tag, BigDecimal credit) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("R5-SVC-" + tag + "-" + System.currentTimeMillis());
        request.setCategoryId(1L);
        request.setLocation("R5测试地点-" + tag);
        request.setMaxParticipants(100);
        request.setNeedAudit(0);
        request.setCredit(credit);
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
