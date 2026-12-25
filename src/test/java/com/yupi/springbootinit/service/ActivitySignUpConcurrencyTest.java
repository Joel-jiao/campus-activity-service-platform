package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.mapper.ActivitySignUpMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.signup.SignUpAddRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * R3 G4 并发门禁测试（plan §7.3，A1/A2 自动化主证据）
 * <p>
 * 1. 50 个不同用户线程同时抢 10 个名额：成功恰 10、40 个失败均为 40313，无其他异常，
 *    活动 currentParticipants=10、有效报名行=10、未删行=10、distinct userId=10；
 * 2. 同一用户 报名→取消→重报：返回同一报名行 id，未删行恒 1，状态与名额 1→0→1。
 * <p>
 * 夹具全部使用时间戳前缀账号/活动，@AfterEach 按 报名→活动→用户 顺序逻辑删除，可重复执行。
 *
 * @author campus-activity
 */
@SpringBootTest
class ActivitySignUpConcurrencyTest {

    private static final String PASSWORD = "r3cc12345";

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private ActivitySignUpMapper activitySignUpMapper;

    @Resource
    private ActivityService activityService;

    @Resource
    private UserService userService;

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
            activitySignUpService.remove(new QueryWrapper<ActivitySignUp>()
                    .in("activityId", createdActivityIds));
            activityService.removeByIds(createdActivityIds);
        }
        if (!createdUserIds.isEmpty()) {
            userService.removeByIds(createdUserIds);
        }
    }

    /**
     * G4-1：50 线程抢 10 名额，恰好 10 成功 / 40 个 40313，数据库无超卖、无幽灵行。
     */
    @Test
    void fiftyThreadsCompeteForTenSlots() throws InterruptedException {
        long ts = System.currentTimeMillis();
        Long activityId = createOpenActivity("R3-G4-CC-" + ts, 10, 0);
        int threadCount = 50;
        List<User> users = new ArrayList<>(threadCount);
        for (int i = 0; i < threadCount; i++) {
            users.add(registerTestUser(ts, i));
        }

        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger fullCount = new AtomicInteger();
        AtomicInteger otherCount = new AtomicInteger();
        List<String> otherErrors = new ArrayList<>();

        for (User user : users) {
            pool.submit(() -> {
                try {
                    ready.countDown();
                    start.await();
                    SignUpAddRequest request = new SignUpAddRequest();
                    request.setActivityId(activityId);
                    activitySignUpService.addSignUp(request, user);
                    successCount.incrementAndGet();
                } catch (BusinessException e) {
                    if (e.getCode() == ErrorCode.SIGN_UP_FULL_ERROR.getCode()) {
                        fullCount.incrementAndGet();
                    } else {
                        otherCount.incrementAndGet();
                        synchronized (otherErrors) {
                            otherErrors.add("BusinessException code=" + e.getCode() + " msg=" + e.getMessage());
                        }
                    }
                } catch (Exception e) {
                    otherCount.incrementAndGet();
                    synchronized (otherErrors) {
                        otherErrors.add(e.getClass().getSimpleName() + ": " + e.getMessage());
                    }
                } finally {
                    done.countDown();
                }
            });
        }

        Assertions.assertTrue(ready.await(30, TimeUnit.SECONDS), "所有工作线程应在 30s 内就绪");
        start.countDown();
        Assertions.assertTrue(done.await(120, TimeUnit.SECONDS), "50 个并发报名应在 120s 内全部结束");
        pool.shutdownNow();

        Assertions.assertEquals(10, successCount.get(), "报名成功数应恰好为 10");
        Assertions.assertEquals(40, fullCount.get(), "满员失败数应恰好为 40，且均为 40313");
        Assertions.assertEquals(0, otherCount.get(),
                "不应出现 40313 之外的异常（含唯一键/死锁/50000）：" + otherErrors);

        Activity activity = activityService.getById(activityId);
        Assertions.assertNotNull(activity);
        Assertions.assertEquals(10, activity.getCurrentParticipants(), "活动 currentParticipants 应为 10");

        long effectiveCount = activitySignUpService.count(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", activityId)
                .in("status", Arrays.asList(0, 1, 3)));
        long aliveCount = activitySignUpService.count(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", activityId));
        Assertions.assertEquals(10, effectiveCount, "有效报名行（0/1/3）应为 10");
        Assertions.assertEquals(10, aliveCount, "未逻辑删除报名行应为 10（失败事务回滚无幽灵行）");

        List<ActivitySignUp> distinctRows = activitySignUpMapper.selectList(new QueryWrapper<ActivitySignUp>()
                .select("DISTINCT userId")
                .eq("activityId", activityId));
        long distinctUsers = distinctRows.stream().map(ActivitySignUp::getUserId).distinct().count();
        Assertions.assertEquals(10, distinctUsers, "成功报名应来自 10 个不同用户");
    }

    /**
     * G4-2 / A2：取消后重报复用同一报名行 id，不新增行；状态与名额 1→0→1。
     */
    @Test
    void cancelAndReuseSameRow() {
        long ts = System.currentTimeMillis();
        Long activityId = createOpenActivity("R3-G4-REUSE-" + ts, 5, 0);
        User user = registerTestUser(ts, 0);

        SignUpAddRequest request = new SignUpAddRequest();
        request.setActivityId(activityId);
        Long firstId = activitySignUpService.addSignUp(request, user);
        Assertions.assertNotNull(firstId, "首次报名应返回报名 id");
        Assertions.assertEquals(1, activitySignUpService.getById(firstId).getStatus(), "needAudit=0 应落 status=1");
        Assertions.assertEquals(1, activityService.getById(activityId).getCurrentParticipants(), "报名后名额应为 1");

        Boolean canceled = activitySignUpService.cancelSignUp(firstId, user);
        Assertions.assertTrue(canceled);
        Assertions.assertEquals(2, activitySignUpService.getById(firstId).getStatus(), "取消后 status=2");
        Assertions.assertNull(activitySignUpService.getById(firstId).getDeleteTime(),
                "业务取消只改状态，deleteTime 必须仍为 NULL");
        Assertions.assertEquals(0, activityService.getById(activityId).getCurrentParticipants(), "取消后名额回补为 0");

        Long secondId = activitySignUpService.addSignUp(request, user);
        Assertions.assertEquals(firstId, secondId, "取消后重报应 UPDATE 复用原行，返回同一 id");
        long aliveRows = activitySignUpService.count(new QueryWrapper<ActivitySignUp>()
                .eq("activityId", activityId)
                .eq("userId", user.getId()));
        Assertions.assertEquals(1, aliveRows, "同一 (活动,用户) 未删行必须恒为 1");
        Assertions.assertEquals(1, activitySignUpService.getById(firstId).getStatus(), "重报后 status=1");
        Assertions.assertEquals(1, activityService.getById(activityId).getCurrentParticipants(), "重报后名额重新占为 1");
    }

    // region 夹具

    /**
     * 经 ActivityService 以管理员身份创建报名中（status=1）活动，保证全部业务校验/默认值与生产一致
     */
    private Long createOpenActivity(String title, int maxParticipants, int needAudit) {
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle(title);
        request.setActivityDesc("CORE 夹具活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("R3并发测试地点");
        request.setMaxParticipants(maxParticipants);
        request.setNeedAudit(needAudit);
        request.setActivityAttr("A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-CC-001");
        request.setOrganizerUnit("测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear("2026-2027");
        request.setSemester("第一学期");
        request.setStudyHours(new java.math.BigDecimal("0.00"));
        Date now = new Date();
        request.setSignUpStartTime(new Date(now.getTime() - 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 86400_000L));
        request.setStartTime(new Date(now.getTime() + 2L * 86400_000L));
        request.setEndTime(new Date(now.getTime() + 3L * 86400_000L));
        Long activityId = activityService.addActivity(request, admin);
        createdActivityIds.add(activityId);
        return activityId;
    }

    /**
     * 注册带毫秒时间戳的唯一账号（user.uk_userAccount 为不含 deleteTime 的单列唯一键）
     */
    private User registerTestUser(long timestamp, int index) {
        String userAccount = "r3cc" + timestamp + String.format("%03d", index);
        long userId = userService.userRegister(userAccount, PASSWORD, PASSWORD);
        createdUserIds.add(userId);
        User user = userService.getById(userId);
        Assertions.assertNotNull(user);
        return user;
    }

    // endregion
}
