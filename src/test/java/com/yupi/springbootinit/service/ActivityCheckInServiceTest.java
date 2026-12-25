package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.job.SignUpAbsentJob;
import com.yupi.springbootinit.manager.CheckInCodeManager;
import com.yupi.springbootinit.mapper.ActivityCheckInMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.checkin.CheckInQueryRequest;
import com.yupi.springbootinit.model.dto.checkin.CheckInRequest;
import com.yupi.springbootinit.model.dto.checkin.ManualCheckInRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpAddRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivityCheckIn;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.CheckInStatusEnum;
import com.yupi.springbootinit.model.enums.CheckInTypeEnum;
import com.yupi.springbootinit.model.vo.CheckInVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * R4 签到服务状态机/门禁/分页/爽约 Job 集成测试（plan §7.3，G5 服务层证据）
 * <p>
 * 九个用例：
 * 1. qrCheckInNormalAndLate：准时 status=1、超 15 分钟 status=2，快照/IP/报名 CAS 3；
 * 2. codeGuardsAndAdjacentSlotAccepted：过期片/篡改/跨活动码 40317，slot-1 容忍成功；
 * 3. signUpStateGuards：无报名/取消态 40315、已签到 40316；
 * 4. manualInvalidAndReuse：补签 3/4、重复/非法类型/越权、作废回退、同 id 复用；
 * 5. pageAndVOAssembly：过滤/分页上限/排序/VO 装配/越权；
 * 6. absentJobMarking：候选 SQL 的有效签到 NOT EXISTS 与 Job 幂等；
 * 7. inProgressOrRule：status=2 与时间窗 OR 口径、未开始 40311；
 * 8. concurrentQrCheckInUnifiedRepeatError：BUS-01 扫码签到 6 并发，1 成功 + 5×40316；
 * 9. concurrentManualCheckInUnifiedRepeatError：BUS-01 管理员补签 6 并发，1 成功 + 5×40316。
 * <p>
 * 夹具活动统一先以合法时间（报名窗 now±1d、活动 start=now+2d）经 addActivity 创建，
 * 再用条件 UPDATE 改写为用例精确时间窗（plan 风险表 DV 口径，不放宽生产校验）。
 * 账号/标题带毫秒时间戳；@AfterEach 按 checkin→signup→activity→user 顺序逻辑删除。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class ActivityCheckInServiceTest {

    private static final String PASSWORD = "r4test12345";

    @Resource
    private ActivityCheckInService activityCheckInService;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private ActivityService activityService;

    @Resource
    private UserService userService;

    @Resource
    private CheckInCodeManager checkInCodeManager;

    @Resource
    private SignUpAbsentJob signUpAbsentJob;

    @Resource
    private ActivityCheckInMapper activityCheckInMapper;

    @Resource
    private ActivityCategoryService activityCategoryService;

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
            // 顺序：签到 → 报名 → 活动（全部 MP 逻辑删除，不发物理 DELETE）
            activityCheckInMapper.delete(new QueryWrapper<ActivityCheckIn>()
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

    /**
     * 1. 扫码签到：准时正常 / 超 15 分钟迟到；快照、IP、码、signUpId 与报名 CAS 正确
     */
    @Test
    void qrCheckInNormalAndLate() {
        long ts = System.currentTimeMillis();

        // 开始于 2 分钟前（未超 15 分钟宽限）→ 正常 status=1
        Long normalActivityId = createTimedActivity("NORMAL", -2, 120);
        User normalUser = registerStudent(ts, 1);
        Long normalSignUpId = signUp(normalActivityId, normalUser);
        String normalCode = checkInCodeManager.generate(normalActivityId).getCode();
        Assertions.assertTrue(doQrCheckIn(normalActivityId, normalUser, normalCode));

        ActivityCheckIn normal = getCheckIn(normalActivityId, normalUser.getId());
        Assertions.assertNotNull(normal);
        Assertions.assertEquals(normalSignUpId, normal.getSignUpId());
        Assertions.assertEquals(CheckInStatusEnum.NORMAL.getValue(), normal.getStatus());
        Assertions.assertEquals(1, normal.getCheckInType());
        Assertions.assertEquals(normalCode, normal.getCheckInCode());
        Assertions.assertEquals("127.0.0.1", normal.getIpAddress());
        Assertions.assertEquals(normalUser.getStudentNo(), normal.getStudentNo());
        Assertions.assertEquals(normalUser.getUserName(), normal.getUserName());
        Assertions.assertNotNull(normal.getCheckInTime());
        Assertions.assertEquals(3, activitySignUpService.getById(normalSignUpId).getStatus());

        // 开始于 20 分钟前（超过 15 分钟宽限）→ 迟到 status=2
        Long lateActivityId = createTimedActivity("LATE", -20, 60);
        User lateUser = registerStudent(ts, 2);
        Long lateSignUpId = signUp(lateActivityId, lateUser);
        String lateCode = currentCode(lateActivityId);
        Assertions.assertTrue(doQrCheckIn(lateActivityId, lateUser, lateCode));

        ActivityCheckIn late = getCheckIn(lateActivityId, lateUser.getId());
        Assertions.assertNotNull(late);
        Assertions.assertEquals(CheckInStatusEnum.LATE.getValue(), late.getStatus());
        Assertions.assertEquals(1, late.getCheckInType());
        Assertions.assertEquals(lateCode, late.getCheckInCode());
        Assertions.assertEquals(3, activitySignUpService.getById(lateSignUpId).getStatus());
    }

    /**
     * 2. 码门禁：过期片/篡改码/跨活动码 → 40317 且无写入；相邻 slot-1 片在 ±1 容忍内成功
     */
    @Test
    void codeGuardsAndAdjacentSlotAccepted() {
        long ts = System.currentTimeMillis();
        Long activityId = createTimedActivity("CODE", -5, 120);
        User user = registerStudent(ts, 1);
        Long signUpId = signUp(activityId, user);
        long slot = currentSlot();

        // 过期 5 个时间片
        assertErrorCode(ErrorCode.CHECK_IN_CODE_ERROR,
                () -> doQrCheckIn(activityId, user, checkInCodeManager.codeForSlot(activityId, slot - 5)));
        // 篡改当前片最后一位
        String validCode = checkInCodeManager.codeForSlot(activityId, slot);
        char lastChar = validCode.charAt(validCode.length() - 1);
        String tamperedCode = validCode.substring(0, validCode.length() - 1) + (lastChar == '0' ? '1' : '0');
        assertErrorCode(ErrorCode.CHECK_IN_CODE_ERROR,
                () -> doQrCheckIn(activityId, user, tamperedCode));
        // 跨活动码（HMAC message 含 activityId，活动间隔离）
        assertErrorCode(ErrorCode.CHECK_IN_CODE_ERROR,
                () -> doQrCheckIn(activityId, user,
                        checkInCodeManager.codeForSlot(activityId + 100000L, slot)));

        Assertions.assertEquals(0L, countCheckIns(activityId, user.getId()));
        Assertions.assertEquals(1, activitySignUpService.getById(signUpId).getStatus());

        // 相邻上一片（±1 容忍）校验通过并完成签到
        String previousSlotCode = checkInCodeManager.codeForSlot(activityId, slot - 1);
        Assertions.assertTrue(doQrCheckIn(activityId, user, previousSlotCode));
        Assertions.assertEquals(1L, countCheckIns(activityId, user.getId()));
        Assertions.assertEquals(3, activitySignUpService.getById(signUpId).getStatus());
    }

    /**
     * 3. 报名状态门禁：无报名/取消态 → 40315；已签到态 → 40316；全程不产生签到行
     */
    @Test
    void signUpStateGuards() {
        long ts = System.currentTimeMillis();
        Long activityId = createTimedActivity("SIGNUP", -5, 120);
        User user = registerStudent(ts, 1);
        String code = currentCode(activityId);

        // 无报名行
        assertErrorCode(ErrorCode.SIGN_UP_INVALID_ERROR, () -> doQrCheckIn(activityId, user, code));

        Long signUpId = signUp(activityId, user);
        // 取消态 status=2（条件更新构造夹具）
        forceSignUpStatus(signUpId, 2);
        assertErrorCode(ErrorCode.SIGN_UP_INVALID_ERROR, () -> doQrCheckIn(activityId, user, code));

        // 已签到态 status=3
        forceSignUpStatus(signUpId, 3);
        assertErrorCode(ErrorCode.CHECK_IN_REPEAT_ERROR, () -> doQrCheckIn(activityId, user, code));

        Assertions.assertEquals(0L, countCheckIns(activityId, user.getId()));
    }

    /**
     * 4. 补签 → 重复/非法类型/越权 → 作废回退 → 重复作废 → 重新扫码复用同一 checkin 行 id
     */
    @Test
    void manualInvalidAndReuse() {
        long ts = System.currentTimeMillis();
        Long activityId = createTimedActivity("MANUAL", -10, 120);
        User target = registerStudent(ts, 1);
        Long signUpId = signUp(activityId, target);

        // 管理员补签：固定 type=4/status=3，码与地点为空，记录操作者 IP
        Assertions.assertTrue(manualCheckIn(activityId, target.getId(),
                CheckInTypeEnum.SUPPLEMENT.getValue(), admin));
        ActivityCheckIn first = getCheckIn(activityId, target.getId());
        Assertions.assertNotNull(first);
        Long checkInId = first.getId();
        Assertions.assertEquals(CheckInStatusEnum.SUPPLEMENT.getValue(), first.getStatus());
        Assertions.assertEquals(4, first.getCheckInType());
        Assertions.assertNull(first.getCheckInCode());
        Assertions.assertNull(first.getLocation());
        Assertions.assertEquals("127.0.0.1", first.getIpAddress());
        Assertions.assertEquals(3, activitySignUpService.getById(signUpId).getStatus());

        // 重复补签 → 40316
        assertErrorCode(ErrorCode.CHECK_IN_REPEAT_ERROR,
                () -> manualCheckIn(activityId, target.getId(), 4, admin));
        // 非法 type（1 扫码、99 不存在）→ 40000
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> manualCheckIn(activityId, target.getId(), 1, admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> manualCheckIn(activityId, target.getId(), 99, admin));

        // 普通学生越权：manual / invalid / code / list 均 40310
        User outsider = registerStudent(ts, 2);
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> manualCheckIn(activityId, target.getId(), 4, outsider));
        IdRequest idRequest = new IdRequest();
        idRequest.setId(checkInId);
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> activityCheckInService.invalidCheckIn(idRequest, outsider));
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> activityCheckInService.getCheckInCode(activityId, outsider));
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> activityCheckInService.listCheckInVOPage(
                        pageQuery(activityId, null, null, null), outsider));

        // 管理员作废：checkin 1/2/3 → 4，报名 3 → 1
        Assertions.assertTrue(activityCheckInService.invalidCheckIn(idRequest, admin));
        Assertions.assertEquals(CheckInStatusEnum.INVALID.getValue(),
                getCheckIn(activityId, target.getId()).getStatus());
        Assertions.assertEquals(1, activitySignUpService.getById(signUpId).getStatus());

        // 重复作废（条件更新 0 行）→ 40315
        assertErrorCode(ErrorCode.SIGN_UP_INVALID_ERROR,
                () -> activityCheckInService.invalidCheckIn(idRequest, admin));

        // 学生重新扫码：复用同一行 id（D-5），不新增行；-10min 未迟到 → status=1，报名回 3
        Assertions.assertTrue(doQrCheckIn(activityId, target, currentCode(activityId)));
        ActivityCheckIn reused = getCheckIn(activityId, target.getId());
        Assertions.assertEquals(checkInId, reused.getId(), "作废后重签必须复用同一 checkin 行");
        Assertions.assertEquals(CheckInStatusEnum.NORMAL.getValue(), reused.getStatus());
        Assertions.assertEquals(1, reused.getCheckInType());
        Assertions.assertEquals(1L, countCheckIns(activityId, target.getId()));
        Assertions.assertEquals(3, activitySignUpService.getById(signUpId).getStatus());
    }

    /**
     * 5. 分页/筛选/VO 装配：状态、类型、关键字过滤；分页上限；默认 checkInTime 降序；枚举文本与活动冗余
     */
    @Test
    void pageAndVOAssembly() {
        long ts = System.currentTimeMillis();
        Long pageActivityId = createTimedActivity("PAGE1", -5, 120);
        Long lateActivityId = createTimedActivity("PAGE2", -20, 60);

        User user1 = registerStudent(ts, 1);
        User user2 = registerStudent(ts, 2);
        User user3 = registerStudent(ts, 3);
        signUp(pageActivityId, user1);
        signUp(pageActivityId, user2);
        signUp(lateActivityId, user3);

        // P1：user1 扫码正常，user2 管理员补签
        Assertions.assertTrue(doQrCheckIn(pageActivityId, user1, currentCode(pageActivityId)));
        Assertions.assertTrue(manualCheckIn(pageActivityId, user2.getId(), 4, admin));
        // P2：user3 扫码迟到
        Assertions.assertTrue(doQrCheckIn(lateActivityId, user3, currentCode(lateActivityId)));

        // P1 全量 2 行，默认 checkInTime 降序（后写入的补签排在前；同毫秒时允许相等）
        Page<CheckInVO> allPage = activityCheckInService.listCheckInVOPage(
                pageQuery(pageActivityId, null, null, null), admin);
        Assertions.assertEquals(2L, allPage.getTotal());
        List<CheckInVO> records = allPage.getRecords();
        for (int i = 1; i < records.size(); i++) {
            Assertions.assertFalse(records.get(i).getCheckInTime().after(records.get(i - 1).getCheckInTime()),
                    "默认排序应为 checkInTime DESC");
        }

        // 状态/类型精确过滤
        Assertions.assertEquals(1L, activityCheckInService.listCheckInVOPage(
                pageQuery(pageActivityId, CheckInStatusEnum.SUPPLEMENT.getValue(), null, null), admin).getTotal());
        Assertions.assertEquals(1L, activityCheckInService.listCheckInVOPage(
                pageQuery(pageActivityId, null, 1, null), admin).getTotal());
        Assertions.assertEquals(1L, activityCheckInService.listCheckInVOPage(
                pageQuery(pageActivityId, null, 4, null), admin).getTotal());

        // 关键字：学号与姓名分组 OR
        Assertions.assertEquals(1L, activityCheckInService.listCheckInVOPage(
                pageQuery(pageActivityId, null, null, user1.getStudentNo()), admin).getTotal());
        Assertions.assertEquals(1L, activityCheckInService.listCheckInVOPage(
                pageQuery(pageActivityId, null, null, user1.getUserName()), admin).getTotal());

        // P2 迟到 VO：枚举文本 + 活动冗余字段
        Page<CheckInVO> latePage = activityCheckInService.listCheckInVOPage(
                pageQuery(lateActivityId, CheckInStatusEnum.LATE.getValue(),
                        CheckInTypeEnum.QR_CODE.getValue(), null), admin);
        Assertions.assertEquals(1L, latePage.getTotal());
        CheckInVO lateVO = latePage.getRecords().get(0);
        Assertions.assertEquals("迟到", lateVO.getStatusText());
        Assertions.assertEquals("扫码", lateVO.getCheckInTypeText());
        Assertions.assertTrue(lateVO.getActivityTitle().startsWith("R4-SVC-PAGE2"));
        Assertions.assertEquals("R4测试地点-PAGE2", lateVO.getActivityLocation());
        Assertions.assertNotNull(lateVO.getActivityStartTime());
        Assertions.assertNotNull(lateVO.getActivityEndTime());

        // 分页/参数非法
        CheckInQueryRequest overSize = pageQuery(pageActivityId, null, null, null);
        overSize.setPageSize(21);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> activityCheckInService.listCheckInVOPage(overSize, admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> activityCheckInService.listCheckInVOPage(new CheckInQueryRequest(), admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> activityCheckInService.listCheckInVOPage(
                        pageQuery(pageActivityId, 99, null, null), admin));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> activityCheckInService.listCheckInVOPage(
                        pageQuery(pageActivityId, null, 88, null), admin));

        // 普通学生越权查看名单
        User outsider = registerStudent(ts, 9);
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> activityCheckInService.listCheckInVOPage(
                        pageQuery(pageActivityId, null, null, null), outsider));
    }

    /**
     * 6. 爽约 Job：有效签到（1/2/3）排除候选，无效签到 status=4 不排除；Job 翻转与幂等
     */
    @Test
    void absentJobMarking() {
        long ts = System.currentTimeMillis();
        // 活动结束于 31 分钟前（超过 15 分钟宽限），开始于 3 小时前
        Long activityId = createTimedActivity("ABSENT", -180, -31);
        User userA = registerStudent(ts, 1);
        User userB = registerStudent(ts, 2);
        User userC = registerStudent(ts, 3);
        Long signUpA = signUp(activityId, userA);
        Long signUpB = signUp(activityId, userB);
        Long signUpC = signUp(activityId, userC);

        // B 持有效签到 status=1；C 仅持无效签到 status=4（直接 Mapper 构造夹具）
        activityCheckInMapper.insert(fixtureCheckIn(activityId, userB, signUpB,
                CheckInStatusEnum.NORMAL.getValue()));
        activityCheckInMapper.insert(fixtureCheckIn(activityId, userC, signUpC,
                CheckInStatusEnum.INVALID.getValue()));

        List<Long> candidateIds = activitySignUpService.listAbsentCandidateIds(200);
        Assertions.assertTrue(candidateIds.contains(signUpA), "无签到的 A 应为爽约候选");
        Assertions.assertTrue(candidateIds.contains(signUpC), "仅无效签到的 C 应为爽约候选");
        Assertions.assertFalse(candidateIds.contains(signUpB), "持有效签到的 B 不应为爽约候选");

        // DV-R4-03 回归：三条有效报名（needAudit=0 直接 status=1）各占 1 个名额，Job 前为 3
        Assertions.assertEquals(3,
                activityService.getById(activityId).getCurrentParticipants(),
                "Job 前三条报名应占用 3 个名额");

        // 执行 Job：A/C → 4 爽约，B 保持 1；A/C 各回补 1 个名额，仅剩 B 占名额 → 1
        signUpAbsentJob.scanAndMarkAbsent();
        Assertions.assertEquals(4, activitySignUpService.getById(signUpA).getStatus());
        Assertions.assertEquals(4, activitySignUpService.getById(signUpC).getStatus());
        Assertions.assertEquals(1, activitySignUpService.getById(signUpB).getStatus());
        Assertions.assertEquals(1,
                activityService.getById(activityId).getCurrentParticipants(),
                "A/C 爽约离开占名额状态集后应各回补 1 个名额，仅 B 保留");

        // 单条 CAS 幂等：已为 4 的 A 再标记返回 false 且不重复回补；Job 再跑不抛异常，名额仍为 1
        Assertions.assertFalse(activitySignUpService.casMarkAbsent(signUpA));
        Assertions.assertEquals(1,
                activityService.getById(activityId).getCurrentParticipants(),
                "CAS 未生效时不得重复回补名额");
        Assertions.assertDoesNotThrow(() -> signUpAbsentJob.scanAndMarkAbsent());
        Assertions.assertEquals(1, activitySignUpService.getById(signUpB).getStatus());
        Assertions.assertEquals(1,
                activityService.getById(activityId).getCurrentParticipants(),
                "Job 重复扫描幂等，名额保持 1");
    }

    /**
     * 7. 进行中 OR 口径：status=2 即使时间窗在未来也放行；status=1 当前在窗放行；未开始 → 40311
     */
    @Test
    void inProgressOrRule() {
        long ts = System.currentTimeMillis();
        User user = registerStudent(ts, 1);

        // A：status=2（模拟 Job 已翻转）但时间窗在未来 → 状态口径放行
        Long statusTwoActivityId = createTimedActivity("OR-STATUS", 60, 180);
        Long signUpA = signUp(statusTwoActivityId, user);
        forceActivityStatus(statusTwoActivityId, 2);
        Assertions.assertTrue(doQrCheckIn(statusTwoActivityId, user, currentCode(statusTwoActivityId)));
        Assertions.assertEquals(3, activitySignUpService.getById(signUpA).getStatus());

        // B：status=1 且当前时间落在 start(-2min)/end(+120min) 区间 → 时间窗口径放行
        Long inWindowActivityId = createTimedActivity("OR-WINDOW", -2, 120);
        Long signUpB = signUp(inWindowActivityId, user);
        Assertions.assertTrue(doQrCheckIn(inWindowActivityId, user, currentCode(inWindowActivityId)));
        Assertions.assertEquals(3, activitySignUpService.getById(signUpB).getStatus());

        // C：status=1 且 now < start(+30min) → 40311
        Long futureActivityId = createTimedActivity("OR-FUTURE", 30, 120);
        Long signUpC = signUp(futureActivityId, user);
        assertErrorCode(ErrorCode.ACTIVITY_STATUS_ERROR,
                () -> doQrCheckIn(futureActivityId, user, currentCode(futureActivityId)));
        Assertions.assertEquals(1, activitySignUpService.getById(signUpC).getStatus());
    }

    /**
     * 8. BUS-01：同用户同码 6 并发扫码签到——恰 1 次成功，其余 5 次全部 40316（不再出现 40315）；
     * 活跃签到行恒 1、报名 status=3（失败事务回滚无幽灵行）
     */
    @Test
    void concurrentQrCheckInUnifiedRepeatError() throws InterruptedException {
        long ts = System.currentTimeMillis();
        Long activityId = createTimedActivity("BUS01-QR", -5, 120);
        User user = registerStudent(ts, 1);
        Long signUpId = signUp(activityId, user);
        String code = currentCode(activityId);

        ConcurrentResult result = runConcurrently(6, () -> doQrCheckIn(activityId, user, code));

        Assertions.assertEquals(1, result.successCount.get(), "并发扫码签到成功数应恰为 1");
        Assertions.assertEquals(5, result.repeatCount.get(), "其余请求应全部返回 40316（BUS-01）");
        Assertions.assertTrue(result.otherErrors.isEmpty(),
                "不应出现 40316 之外的异常：" + result.otherErrors);
        Assertions.assertEquals(1L, countCheckIns(activityId, user.getId()), "活跃签到行应恒为 1");
        Assertions.assertEquals(3, activitySignUpService.getById(signUpId).getStatus(), "报名应置为已签到 3");
    }

    /**
     * 9. BUS-01：6 并发管理员补签——恰 1 次成功，其余 5 次全部 40316；活跃签到行恒 1、报名 status=3
     */
    @Test
    void concurrentManualCheckInUnifiedRepeatError() throws InterruptedException {
        long ts = System.currentTimeMillis();
        Long activityId = createTimedActivity("BUS01-MANUAL", -5, 120);
        User target = registerStudent(ts, 1);
        Long signUpId = signUp(activityId, target);

        ConcurrentResult result = runConcurrently(6,
                () -> manualCheckIn(activityId, target.getId(), CheckInTypeEnum.SUPPLEMENT.getValue(), admin));

        Assertions.assertEquals(1, result.successCount.get(), "并发补签成功数应恰为 1");
        Assertions.assertEquals(5, result.repeatCount.get(), "其余请求应全部返回 40316（BUS-01）");
        Assertions.assertTrue(result.otherErrors.isEmpty(),
                "不应出现 40316 之外的异常：" + result.otherErrors);
        Assertions.assertEquals(1L, countCheckIns(activityId, target.getId()), "活跃签到行应恒为 1");
        Assertions.assertEquals(3, activitySignUpService.getById(signUpId).getStatus(), "报名应置为已签到 3");
    }

    // region 辅助

    /**
     * 并发断言辅助：threadCount 个工作线程同起执行 action，统计成功/40316/其他异常
     */
    private ConcurrentResult runConcurrently(int threadCount, org.junit.jupiter.api.function.ThrowingSupplier<Boolean> action)
            throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        ConcurrentResult result = new ConcurrentResult();
        for (int i = 0; i < threadCount; i++) {
            pool.submit(() -> {
                try {
                    ready.countDown();
                    start.await();
                    action.get();
                    result.successCount.incrementAndGet();
                } catch (BusinessException e) {
                    if (e.getCode() == ErrorCode.CHECK_IN_REPEAT_ERROR.getCode()) {
                        result.repeatCount.incrementAndGet();
                    } else {
                        result.otherErrors.add("BusinessException code=" + e.getCode() + " msg=" + e.getMessage());
                    }
                } catch (Throwable e) {
                    result.otherErrors.add(e.getClass().getSimpleName() + ": " + e.getMessage());
                } finally {
                    done.countDown();
                }
            });
        }
        Assertions.assertTrue(ready.await(30, TimeUnit.SECONDS), "所有工作线程应在 30s 内就绪");
        start.countDown();
        Assertions.assertTrue(done.await(120, TimeUnit.SECONDS), "并发请求应在 120s 内全部结束");
        pool.shutdownNow();
        return result;
    }

    /**
     * 并发结果统计容器（BUS-01 断言用）
     */
    private static class ConcurrentResult {
        private final AtomicInteger successCount = new AtomicInteger();
        private final AtomicInteger repeatCount = new AtomicInteger();
        private final List<String> otherErrors = Collections.synchronizedList(new ArrayList<>());
    }

    /**
     * 管理员建活动并把活动起止时间条件更新为相对当前的精确偏移（分钟）。
     * 创建时使用合法时间（报名窗 now±1d、活动 start=now+2d 满足 signUpEnd≤start 校验）。
     */
    private Long createTimedActivity(String tag, long startOffsetMinutes, long endOffsetMinutes) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("R4-SVC-" + tag + "-" + System.currentTimeMillis());
        request.setActivityDesc("CORE 夹具活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("R4测试地点-" + tag);
        request.setMaxParticipants(100);
        request.setNeedAudit(0);
        request.setActivityAttr("A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-CHK-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear("2026-2027");
        request.setSemester("第一学期");
        request.setStudyHours(new java.math.BigDecimal("0.00"));
        request.setSignUpStartTime(new Date(now.getTime() - 24L * 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 24L * 3600_000L));
        request.setStartTime(new Date(now.getTime() + 48L * 3600_000L));
        request.setEndTime(new Date(now.getTime() + 72L * 3600_000L));
        Long activityId = activityService.addActivity(request, admin);
        createdActivityIds.add(activityId);

        UpdateWrapper<Activity> timeWrapper = new UpdateWrapper<>();
        timeWrapper.eq("id", activityId)
                .set("startTime", new Date(now.getTime() + startOffsetMinutes * 60_000L))
                .set("endTime", new Date(now.getTime() + endOffsetMinutes * 60_000L));
        activityService.update(timeWrapper);
        return activityId;
    }

    /**
     * 注册带 R4 前缀与毫秒时间戳的学生，并补全学号/姓名快照字段
     */
    private User registerStudent(long timestamp, int index) {
        String suffix = String.format("%03d", index);
        String userAccount = "r4t" + timestamp + suffix;
        long userId = userService.userRegister(userAccount, PASSWORD, PASSWORD);
        User user = userService.getById(userId);
        user.setStudentNo("R4T" + timestamp + suffix);
        user.setUserName("R4签到" + index + "号");
        userService.updateById(user);
        createdUserIds.add(userId);
        return userService.getById(userId);
    }

    /**
     * 学生报名（needAudit=0 的活动报名后直接 status=1）
     */
    private Long signUp(Long activityId, User user) {
        SignUpAddRequest request = new SignUpAddRequest();
        request.setActivityId(activityId);
        return activitySignUpService.addSignUp(request, user);
    }

    /**
     * 以指定码（可为历史/未来时间片码）调学生签到
     */
    private Boolean doQrCheckIn(Long activityId, User user, String code) {
        CheckInRequest request = new CheckInRequest();
        request.setActivityId(activityId);
        request.setCode(code);
        request.setLocation("R4测试签到地点");
        return activityCheckInService.doCheckIn(request, user, "127.0.0.1");
    }

    /**
     * 调管理员补签
     */
    private Boolean manualCheckIn(Long activityId, Long userId, Integer type, User operator) {
        ManualCheckInRequest request = new ManualCheckInRequest();
        request.setActivityId(activityId);
        request.setUserId(userId);
        request.setType(type);
        return activityCheckInService.manualCheckIn(request, operator, "127.0.0.1");
    }

    private String currentCode(Long activityId) {
        return checkInCodeManager.generate(activityId).getCode();
    }

    private static long currentSlot() {
        return System.currentTimeMillis() / 1000L / 60L;
    }

    private ActivityCheckIn getCheckIn(Long activityId, Long userId) {
        return activityCheckInService.getOne(new QueryWrapper<ActivityCheckIn>()
                .eq("activityId", activityId)
                .eq("userId", userId)
                .last("LIMIT 1"));
    }

    private long countCheckIns(Long activityId, Long userId) {
        return activityCheckInService.count(new QueryWrapper<ActivityCheckIn>()
                .eq("activityId", activityId)
                .eq("userId", userId));
    }

    /**
     * 条件更新报名状态（测试夹具构造，模拟取消/已签到等前置态）
     */
    private void forceSignUpStatus(Long signUpId, int status) {
        activitySignUpService.update(new UpdateWrapper<ActivitySignUp>()
                .eq("id", signUpId)
                .set("status", status));
    }

    /**
     * 条件更新活动状态（测试夹具构造，模拟定时 Job 已翻转）
     */
    private void forceActivityStatus(Long activityId, int status) {
        activityService.update(new UpdateWrapper<Activity>()
                .eq("id", activityId)
                .set("status", status));
    }

    /**
     * 直接插入签到夹具（用于爽约 Job 的有效/无效签到前置数据）
     */
    private ActivityCheckIn fixtureCheckIn(Long activityId, User user, Long signUpId, int status) {
        ActivityCheckIn checkIn = new ActivityCheckIn();
        checkIn.setActivityId(activityId);
        checkIn.setUserId(user.getId());
        checkIn.setSignUpId(signUpId);
        checkIn.setStudentNo(user.getStudentNo());
        checkIn.setUserName(user.getUserName());
        checkIn.setCheckInTime(new Date());
        checkIn.setCheckInType(1);
        checkIn.setCheckInCode("r4fixturecode");
        checkIn.setIpAddress("127.0.0.1");
        checkIn.setStatus(status);
        return checkIn;
    }

    private CheckInQueryRequest pageQuery(Long activityId, Integer status,
                                          Integer checkInType, String keyword) {
        CheckInQueryRequest request = new CheckInQueryRequest();
        request.setCurrent(1);
        request.setPageSize(20);
        request.setActivityId(activityId);
        request.setStatus(status);
        request.setCheckInType(checkInType);
        request.setKeyword(keyword);
        return request;
    }

    private void assertErrorCode(ErrorCode expected, Executable executable) {
        BusinessException exception = Assertions.assertThrows(BusinessException.class, executable);
        Assertions.assertEquals(expected.getCode(), exception.getCode(),
                "预期错误码 " + expected.getCode() + " 实际 " + exception.getCode());
    }

    // endregion
}
