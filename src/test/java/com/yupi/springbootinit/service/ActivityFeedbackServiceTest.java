package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.mapper.ActivityFeedbackMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.feedback.FeedbackAddRequest;
import com.yupi.springbootinit.model.dto.feedback.FeedbackQueryRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivityFeedback;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.ActivityStatusEnum;
import com.yupi.springbootinit.model.vo.FeedbackPageVO;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 活动评价与评分聚合集成测试（R6 Build-T6，F1～F10 共 10 个用例）。
 *
 * <p>无类级 {@code @Transactional}：并发用例依赖独立事务提交与行锁，全部夹具按
 * 「本轮 R6-F 前缀活动 / 本轮新建用户」圈定，{@link #cleanupR6Fixtures()} 按
 * notification → feedback → credit → checkin → signup → activity → user 顺序逻辑清理。
 * 不执行物理 DELETE / TRUNCATE。既有 id=1/4/5 仅作为登录人与报名人使用，绝不删除。</p>
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
@Slf4j
class ActivityFeedbackServiceTest {

    private static final long TS = System.currentTimeMillis();

    private static final String PREFIX = "R6F-UT-" + TS + "-";

    private static final String PASSWORD = "12345678";

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Resource
    private ActivityFeedbackService activityFeedbackService;

    @Resource
    private ActivityFeedbackMapper activityFeedbackMapper;

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private UserService userService;

    @Resource
    private NotificationService notificationService;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private ActivityCategoryService activityCategoryService;

    private final List<Long> createdActivityIds = Collections.synchronizedList(new ArrayList<>());

    private final List<Long> createdUserIds = Collections.synchronizedList(new ArrayList<>());

    // ==================== 夹具清理 ====================

    @AfterEach
    void cleanupR6Fixtures() {
        if (!createdActivityIds.isEmpty()) {
            List<Long> actIds = new ArrayList<>(new HashSet<>(createdActivityIds));
            try {
                // bizId 为跨业务表数值，必须限定 activity；仅按 bizId 会把数值相同的历史
                // activitySignUp 报名通知一并逻辑删除（DV-R6 实测）。
                notificationService.remove(new QueryWrapper<com.yupi.springbootinit.model.entity.Notification>()
                        .eq("bizType", "activity")
                        .in("bizId", actIds));
            } catch (Exception e) {
                log.warn("[R6F-CLEAN] notification failed: {}", e.getMessage());
            }
            try {
                activityFeedbackService.remove(new QueryWrapper<ActivityFeedback>()
                        .in("activityId", actIds));
            } catch (Exception e) {
                log.warn("[R6F-CLEAN] feedback failed: {}", e.getMessage());
            }
            for (String table : Arrays.asList("student_credit_record", "activity_check_in")) {
                try {
                    jdbcTemplate.update("UPDATE " + table + " SET deleteTime = NOW() "
                            + "WHERE activityId IN (" + placeholders(actIds.size()) + ") "
                            + "AND deleteTime IS NULL", actIds.toArray());
                } catch (Exception e) {
                    log.warn("[R6F-CLEAN] {} failed: {}", table, e.getMessage());
                }
            }
            try {
                activitySignUpService.remove(new QueryWrapper<ActivitySignUp>()
                        .in("activityId", actIds));
            } catch (Exception e) {
                log.warn("[R6F-CLEAN] signup failed: {}", e.getMessage());
            }
            try {
                activityService.removeByIds(actIds);
            } catch (Exception e) {
                log.warn("[R6F-CLEAN] activity failed: {}", e.getMessage());
            }
        }
        if (!createdUserIds.isEmpty()) {
            List<Long> userIds = new ArrayList<>(new HashSet<>(createdUserIds));
            try {
                userService.removeByIds(userIds);
            } catch (Exception e) {
                log.warn("[R6F-CLEAN] user failed: {}", e.getMessage());
            }
        }
    }

    // ==================== F1：合格报名可评价 + 快照 ====================

    @Test
    void f1_eligibleSignupsCanFeedbackWithSnapshot() {
        User user4 = userService.getById(4L);
        Assertions.assertNotNull(user4);
        // 活动 A：先在 status=1 报名中建报名，再置为已结束（endTime 仍在未来，验证 status 分支放行）
        Long activityA = createActivity("f1-a", 48);
        Long signUpA = createSignUp(activityA, user4);
        forceSignUpStatus(signUpA, 1);
        forceActivityStatus(activityA, ActivityStatusEnum.FINISHED.getValue(), null);
        // 活动 B：报名建完后保持 status=1，仅把 endTime 改到过去（验证时间分支即可放行）
        Long activityB = createActivity("f1-b", 48);
        Long signUpB = createSignUp(activityB, user4);
        forceSignUpStatus(signUpB, 3);
        forceActivityStatus(activityB, ActivityStatusEnum.AUDIT_PASS.getValue(),
                new Date(System.currentTimeMillis() - 60_000L));

        Long idA = addFeedback(activityA, 5, PREFIX + "F1-A", null, user4);
        Long idB = addFeedback(activityB, 4, PREFIX + "F1-B", null, user4);
        Assertions.assertNotNull(idA);
        Assertions.assertNotNull(idB);

        ActivityFeedback fbA = activityFeedbackMapper.selectById(idA);
        Assertions.assertNotNull(fbA);
        Assertions.assertEquals(activityA, fbA.getActivityId());
        Assertions.assertEquals(4L, fbA.getUserId());
        Assertions.assertEquals(5, fbA.getScore());
        Assertions.assertEquals(PREFIX + "F1-A", fbA.getContent());
        Assertions.assertNull(fbA.getImages());
        Assertions.assertNotNull(fbA.getCreateTime());
        Assertions.assertNotNull(fbA.getUpdateTime());
        // 快照取自报名行
        ActivitySignUp suA = activitySignUpService.getById(signUpA);
        Assertions.assertEquals(suA.getStudentNo(), fbA.getStudentNo());
        Assertions.assertEquals(suA.getUserName(), fbA.getUserName());
    }

    // ==================== F2：结束条件 OR 与 40318 优先级 ====================

    @Test
    void f2_finishConditionOrAnd40318Precedence() {
        User user4 = userService.getById(4L);
        // 未结束 + 合格报名 → 40318（即使报名合法，时间门槛先于资格）
        Long activityNotFinished = createActivity("f2-open", 48);
        Long su = createSignUp(activityNotFinished, user4);
        forceSignUpStatus(su, 1);
        // 报名完成后显式固定为 status=1 + 未来 endTime（未结束）
        forceActivityStatus(activityNotFinished, ActivityStatusEnum.AUDIT_PASS.getValue(),
                new Date(System.currentTimeMillis() + 86_400_000L));
        Long before = countFeedback(activityNotFinished);
        assertErrorCode(ErrorCode.FEEDBACK_CLOSED_ERROR,
                () -> addFeedback(activityNotFinished, 5, PREFIX + "F2-should-fail", null, user4));
        Assertions.assertEquals(before, countFeedback(activityNotFinished), "40318 不得落库");

        // status=3 + 未来 endTime → 成功（OR 第一支）
        Long activityStatus3 = createActivity("f2-status3", 48);
        Long su2 = createSignUp(activityStatus3, user4);
        forceSignUpStatus(su2, 1);
        forceActivityStatus(activityStatus3, ActivityStatusEnum.FINISHED.getValue(),
                new Date(System.currentTimeMillis() + 86_400_000L));
        Assertions.assertNotNull(addFeedback(activityStatus3, 5, PREFIX + "F2-status3", null, user4));

        // endTime 已过 1 分钟 + status=报名中 → 成功（OR 第二支，边界 endTime<=now）
        Long activityTimeUp = createActivity("f2-timeup", 48);
        Long su3 = createSignUp(activityTimeUp, user4);
        forceSignUpStatus(su3, 1);
        forceActivityStatus(activityTimeUp, ActivityStatusEnum.AUDIT_PASS.getValue(),
                new Date(System.currentTimeMillis() - 60_000L));
        Assertions.assertNotNull(addFeedback(activityTimeUp, 4, PREFIX + "F2-timeup", null, user4));
    }

    // ==================== F3：报名资格矩阵 40315 ====================

    @Test
    void f3_signUpEligibilityMatrix() {
        User fresh = registerUser("f3");
        Long activityId = createActivity("f3", 48);

        // 报名仅允许在 status=1 时创建：先把全部报名夹具建好并强制到目标状态
        // 每个无效状态使用独立新用户，避免同一 (活动,用户) 产生多条报名行触发唯一键
        int[] invalidStatuses = {0, 2, 4, 5};
        List<User> invalidUsers = new ArrayList<>();
        for (int status : invalidStatuses) {
            User invalidUser = registerUser("f3s" + status);
            invalidUsers.add(invalidUser);
            Long su = createSignUp(activityId, invalidUser);
            forceSignUpStatus(su, status);
        }
        // 两个全新用户验证 1 / 3 放行
        User ok1 = registerUser("f3ok1");
        Long su1 = createSignUp(activityId, ok1);
        forceSignUpStatus(su1, 1);
        User ok3 = registerUser("f3ok3");
        Long su3 = createSignUp(activityId, ok3);
        forceSignUpStatus(su3, 3);

        // 全部报名就绪后再结束活动，使评价时间门槛放行、进入报名资格校验
        forceActivityStatus(activityId, ActivityStatusEnum.FINISHED.getValue(), null);

        // 无任何报名
        assertErrorCode(ErrorCode.SIGN_UP_INVALID_ERROR,
                () -> addFeedback(activityId, 5, PREFIX + "F3-no-signup", null, fresh));

        // status=0/2/4/5 均拒绝（40315）
        for (int i = 0; i < invalidStatuses.length; i++) {
            final int status = invalidStatuses[i];
            User invalidUser = invalidUsers.get(i);
            assertErrorCode(ErrorCode.SIGN_UP_INVALID_ERROR,
                    () -> addFeedback(activityId, 3, PREFIX + "F3-status-" + status, null, invalidUser));
        }

        // status=1 / 3 放行
        Assertions.assertNotNull(addFeedback(activityId, 5, PREFIX + "F3-ok1", null, ok1));
        Assertions.assertNotNull(addFeedback(activityId, 4, PREFIX + "F3-ok3", null, ok3));
    }

    // ==================== F4：参数边界与 images 规范化 ====================

    @Test
    void f4_paramBoundariesAndImageNormalize() {
        User user4 = userService.getById(4L);
        Long activityId = createFinishedEligibleActivity("f4", user4, 1);

        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> addFeedback(null, 5, PREFIX + "x", null, user4));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> addFeedback(0L, 5, PREFIX + "x", null, user4));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> addFeedback(activityId, null, PREFIX + "x", null, user4));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> addFeedback(activityId, 0, PREFIX + "x", null, user4));
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> addFeedback(activityId, 6, PREFIX + "x", null, user4));

        String content1025 = repeat('a', 1025);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> addFeedback(activityId, 5, content1025, null, user4));

        // images 规范化后恰 1025 字符（单片段，无逗号）→ 拒绝且不截断
        String images1025 = repeat('u', 1025);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> addFeedback(activityId, 5, PREFIX + "F4-long-images", images1025, user4));

        // 正向边界：content 恰 1024、images 规范化后合法
        String content1024 = repeat('b', 1024);
        Long okId = addFeedback(activityId, 5, content1024,
                " http://a/1.png , , http://a/2.png ", user4);
        ActivityFeedback fb = activityFeedbackMapper.selectById(okId);
        Assertions.assertEquals(1024, fb.getContent().length());
        Assertions.assertEquals("http://a/1.png,http://a/2.png", fb.getImages());
    }

    // ==================== F5：重复评价覆写，同一 id ====================

    @Test
    void f5_duplicateFeedbackOverwritesSameId() throws Exception {
        User user4 = userService.getById(4L);
        Long activityId = createFinishedEligibleActivity("f5", user4, 1);

        Long id1 = addFeedback(activityId, 3, PREFIX + "F5-v1", "http://a/v1.png", user4);
        ActivityFeedback first = activityFeedbackMapper.selectById(id1);
        Assertions.assertEquals(3, first.getScore());
        Assertions.assertEquals(PREFIX + "F5-v1", first.getContent());

        Thread.sleep(1100L);
        Long id2 = addFeedback(activityId, 5, PREFIX + "F5-v2-overwrite",
                "http://a/v2-1.png,http://a/v2-2.png", user4);
        Assertions.assertEquals(id1, id2, "重复评价必须返回同一 id（覆写）");

        List<ActivityFeedback> rows = activityFeedbackMapper.selectList(
                new QueryWrapper<ActivityFeedback>()
                        .eq("activityId", activityId).eq("userId", 4L));
        Assertions.assertEquals(1, rows.size(), "有效评价行必须恰 1 条");
        ActivityFeedback overwritten = rows.get(0);
        Assertions.assertEquals(5, overwritten.getScore());
        Assertions.assertEquals(PREFIX + "F5-v2-overwrite", overwritten.getContent());
        Assertions.assertEquals("http://a/v2-1.png,http://a/v2-2.png", overwritten.getImages());
        Assertions.assertEquals(first.getCreateTime(), overwritten.getCreateTime());
        Assertions.assertNotNull(overwritten.getUpdateTime());
        Assertions.assertFalse(overwritten.getUpdateTime().before(first.getUpdateTime()));

        // Q4 同款重复活跃行检查
        Integer duplicates = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM (SELECT activityId, userId FROM activity_feedback "
                        + "WHERE deleteTime IS NULL AND activityId = ? AND userId = 4 "
                        + "GROUP BY activityId, userId HAVING COUNT(*) > 1) t",
                Integer.class, activityId);
        Assertions.assertEquals(0, duplicates);
    }

    // ==================== F6：并发重复提交只保留一条 ====================

    @Test
    void f6_concurrentFeedbackSingleRow() throws Exception {
        User user4 = userService.getById(4L);
        Long activityId = createFinishedEligibleActivity("f6", user4, 1);

        int threads = 2;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        Set<Long> ids = Collections.synchronizedSet(new HashSet<>());
        List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

        Runnable task = () -> {
            try {
                start.await();
                FeedbackAddRequest req = new FeedbackAddRequest();
                req.setActivityId(activityId);
                req.setScore(5);
                req.setContent(PREFIX + "F6-concurrent-" + Thread.currentThread().getName());
                Long id = activityFeedbackService.addFeedback(req, user4);
                ids.add(id);
            } catch (Throwable t) {
                errors.add(t);
            } finally {
                done.countDown();
            }
        };
        new Thread(task, "r6f6-a").start();
        new Thread(task, "r6f6-b").start();
        start.countDown();
        Assertions.assertTrue(done.await(30, TimeUnit.SECONDS), "并发评价线程超时");

        Assertions.assertTrue(errors.isEmpty(),
                "并发评价不应有异常，实际：" + errors);
        Assertions.assertEquals(1, ids.size(), "两个并发调用必须返回同一个评价 id");
        List<ActivityFeedback> rows = activityFeedbackMapper.selectList(
                new QueryWrapper<ActivityFeedback>()
                        .eq("activityId", activityId).eq("userId", 4L));
        Assertions.assertEquals(1, rows.size(), "有效评价必须恰 1 条");
        Assertions.assertEquals(ids.iterator().next(), rows.get(0).getId());
        Assertions.assertTrue(rows.get(0).getContent().startsWith(PREFIX + "F6-concurrent-"));
    }

    // ==================== F7：我的评价分页 / 过滤 / 越权隔离 ====================

    @Test
    void f7_myFeedbackPageAndIsolation() {
        User user4 = userService.getById(4L);
        User user5 = userService.getById(5L);
        // 活动 A 有 user4/user5 两个报名：都必须在活动结束（status→3）前创建
        Long activityA = createActivity("f7a", 48);
        Long suA4 = createSignUp(activityA, user4);
        forceSignUpStatus(suA4, 1);
        Long suA5 = createSignUp(activityA, user5);
        forceSignUpStatus(suA5, 1);
        forceActivityStatus(activityA, ActivityStatusEnum.FINISHED.getValue(), null);
        // 活动 B 仅 user4
        Long activityB = createActivity("f7b", 48);
        Long suB4 = createSignUp(activityB, user4);
        forceSignUpStatus(suB4, 1);
        forceActivityStatus(activityB, ActivityStatusEnum.FINISHED.getValue(), null);

        // user5 对活动 A 的评价（user4 视角不得看到）
        addFeedback(activityA, 2, PREFIX + "F7-u5", null, user5);
        addFeedback(activityA, 5, PREFIX + "F7-u4-a", null, user4);
        addFeedback(activityB, 4, PREFIX + "F7-u4-b", "http://a/f7.png", user4);

        FeedbackQueryRequest allReq = new FeedbackQueryRequest();
        allReq.setCurrent(1);
        allReq.setPageSize(20);
        Page<com.yupi.springbootinit.model.vo.FeedbackVO> page =
                activityFeedbackService.listMyFeedbackVOPage(allReq, user4);
        Assertions.assertTrue(page.getTotal() >= 2, "user4 至少有两条 R6 评价");
        Assertions.assertTrue(page.getRecords().stream()
                .allMatch(vo -> Long.valueOf(4L).equals(vo.getUserId())));
        Assertions.assertTrue(page.getRecords().stream()
                .noneMatch(vo -> (PREFIX + "F7-u5").equals(vo.getContent())));
        // activityTitle / imageList 装配
        com.yupi.springbootinit.model.vo.FeedbackVO voB = page.getRecords().stream()
                .filter(vo -> activityB.equals(vo.getActivityId())).findFirst().orElse(null);
        Assertions.assertNotNull(voB);
        Assertions.assertTrue(voB.getActivityTitle().startsWith(PREFIX + "f7b-"),
                "活动标题应由 createActivity 以 PREFIX+tag 生成，实际：" + voB.getActivityTitle());
        Assertions.assertEquals(Collections.singletonList("http://a/f7.png"), voB.getImageList());

        // activityId 过滤
        FeedbackQueryRequest filterReq = new FeedbackQueryRequest();
        filterReq.setActivityId(activityA);
        filterReq.setPageSize(20);
        Page<com.yupi.springbootinit.model.vo.FeedbackVO> filtered =
                activityFeedbackService.listMyFeedbackVOPage(filterReq, user4);
        Assertions.assertTrue(filtered.getRecords().stream()
                .allMatch(vo -> activityA.equals(vo.getActivityId())));
        Assertions.assertTrue(filtered.getRecords().stream()
                .anyMatch(vo -> (PREFIX + "F7-u4-a").equals(vo.getContent())));

        // 分页：pageSize=1 时 pages/total 正确
        FeedbackQueryRequest oneReq = new FeedbackQueryRequest();
        oneReq.setCurrent(1);
        oneReq.setPageSize(1);
        Page<com.yupi.springbootinit.model.vo.FeedbackVO> onePage =
                activityFeedbackService.listMyFeedbackVOPage(oneReq, user4);
        Assertions.assertEquals(1, onePage.getRecords().size());
        Assertions.assertEquals(page.getTotal(), onePage.getTotal());
        Assertions.assertEquals(page.getTotal(), onePage.getPages());

        // pageSize=21 → 40000
        FeedbackQueryRequest tooLarge = new FeedbackQueryRequest();
        tooLarge.setPageSize(21);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> activityFeedbackService.listMyFeedbackVOPage(tooLarge, user4));

        // 未登录 → 40100
        assertErrorCode(ErrorCode.NOT_LOGIN_ERROR,
                () -> activityFeedbackService.listMyFeedbackVOPage(new FeedbackQueryRequest(), null));
    }

    // ==================== F8：公开统计 / 分布 / 聚合一致 ====================

    @Test
    void f8_publicStatAndDistribution() {
        Long activityId = createActivity("f8", 48);

        // 空活动（活动 status=1 不影响公开统计查询）：avg=0、total=0、五档齐 0
        FeedbackQueryRequest emptyReq = new FeedbackQueryRequest();
        emptyReq.setActivityId(activityId);
        FeedbackPageVO emptyPage = activityFeedbackService.listFeedbackVOPage(emptyReq);
        Assertions.assertEquals(0L, emptyPage.getTotal());
        Assertions.assertEquals(0, emptyPage.getAvgScore().compareTo(BigDecimal.ZERO));
        Assertions.assertEquals(0L, emptyPage.getTotalCount());
        Assertions.assertEquals(5, emptyPage.getScoreDistribution().size());
        Assertions.assertEquals(Arrays.asList(5, 4, 3, 2, 1),
                emptyPage.getScoreDistribution().stream()
                        .map(com.yupi.springbootinit.model.vo.FeedbackScoreDistVO::getScore)
                        .collect(java.util.stream.Collectors.toList()));
        Assertions.assertTrue(emptyPage.getScoreDistribution().stream()
                .allMatch(d -> d.getCount() == 0L));

        // 评分集合 5,5,4,3：先在 status=1 期间建 4 个报名并置为已报名
        int[] scores = {5, 5, 4, 3};
        List<User> graders = new ArrayList<>();
        for (int i = 0; i < scores.length; i++) {
            User u = registerUser("f8u" + i);
            graders.add(u);
            Long su = createSignUp(activityId, u);
            forceSignUpStatus(su, 1);
        }
        // 报名就绪后结束活动，再提交评价
        forceActivityStatus(activityId, ActivityStatusEnum.FINISHED.getValue(), null);
        for (int i = 0; i < scores.length; i++) {
            addFeedback(activityId, scores[i], PREFIX + "F8-" + i, null, graders.get(i));
        }

        FeedbackQueryRequest req = new FeedbackQueryRequest();
        req.setActivityId(activityId);
        req.setCurrent(1);
        req.setPageSize(20);
        FeedbackPageVO result = activityFeedbackService.listFeedbackVOPage(req);
        Assertions.assertEquals(4L, result.getTotal());
        Assertions.assertEquals(0, new BigDecimal("4.25").compareTo(result.getAvgScore()));
        Assertions.assertEquals(4L, result.getTotalCount());
        List<com.yupi.springbootinit.model.vo.FeedbackScoreDistVO> dist = result.getScoreDistribution();
        Assertions.assertEquals(5, dist.size());
        long[] expectedCounts = {2L, 1L, 1L, 0L, 0L};
        for (int i = 0; i < 5; i++) {
            Assertions.assertEquals(5 - i, dist.get(i).getScore());
            Assertions.assertEquals(expectedCounts[i], dist.get(i).getCount());
        }

        // 与 Mapper 直查一致
        Assertions.assertEquals(0, result.getAvgScore().compareTo(
                activityFeedbackMapper.selectScoreStat(activityId).getAvgScore()));
        Assertions.assertEquals(result.getTotalCount(),
                activityFeedbackMapper.selectScoreStat(activityId).getTotalCount());
        List<com.yupi.springbootinit.model.vo.FeedbackScoreDistVO> mapperDist =
                activityFeedbackMapper.selectScoreDistribution(activityId);
        Assertions.assertEquals(3, mapperDist.size());

        // activityId 缺失 / 0 → 40000
        FeedbackQueryRequest missing = new FeedbackQueryRequest();
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> activityFeedbackService.listFeedbackVOPage(missing));
        FeedbackQueryRequest zero = new FeedbackQueryRequest();
        zero.setActivityId(0L);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> activityFeedbackService.listFeedbackVOPage(zero));

        // 默认分页 size=10、排序 createTime/id 双 desc（四条数据一页全取，顺序校验）
        Assertions.assertEquals(4, result.getRecords().size());
        Assertions.assertTrue(result.getRecords().get(0).getCreateTime()
                .getTime() >= result.getRecords().get(3).getCreateTime().getTime());
    }

    // ==================== F9：删除鉴权 + 删除后重建 ====================

    @Test
    void f9_deleteAuthAndRecreate() throws Exception {
        User user4 = userService.getById(4L);
        User user5 = userService.getById(5L);
        User admin = userService.getById(1L);
        Long activityId = createFinishedEligibleActivity("f9", user4, 1);
        Long fid = addFeedback(activityId, 5, PREFIX + "F9-owner", null, user4);

        // 非本人（user5 非管理员）→ 40310
        DeleteRequest deleteByOther = new DeleteRequest();
        deleteByOther.setId(fid);
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> activityFeedbackService.deleteFeedback(deleteByOther, user5));

        // 不存在 → 40400
        DeleteRequest missing = new DeleteRequest();
        missing.setId(Long.MAX_VALUE - 7);
        assertErrorCode(ErrorCode.NOT_FOUND_ERROR,
                () -> activityFeedbackService.deleteFeedback(missing, user4));

        // 本人删除成功，统计随之变化
        Assertions.assertTrue(activityFeedbackService.deleteFeedback(deleteByOther, user4));
        Assertions.assertNull(activityFeedbackMapper.selectById(fid));
        FeedbackQueryRequest req = new FeedbackQueryRequest();
        req.setActivityId(activityId);
        Assertions.assertEquals(0L,
                activityFeedbackService.listFeedbackVOPage(req).getTotalCount());

        // 删除 → 重建（新活跃行新 id）→ 再删除；秒级 deleteTime 唯一键碰撞用 sleep 规避
        Thread.sleep(1100L);
        Long fid2 = addFeedback(activityId, 4, PREFIX + "F9-recreate", null, user4);
        Assertions.assertNotEquals(fid, fid2);
        Assertions.assertTrue(activityFeedbackService.deleteFeedback(deleteRequest(fid2), user4));

        // 管理员删除 user5 的评价
        Long activity2 = createFinishedEligibleActivity("f9b", user5, 1);
        Long fid3 = addFeedback(activity2, 3, PREFIX + "F9-admin-delete", null, user5);
        Assertions.assertTrue(activityFeedbackService.deleteFeedback(deleteRequest(fid3), admin));
        Assertions.assertNull(activityFeedbackMapper.selectById(fid3));
    }

    // ==================== F10：活动被逻辑删后聚合不炸 ====================

    @Test
    void f10_deletedActivityFeedbackVoSafe() {
        User user4 = userService.getById(4L);
        Long activityId = createFinishedEligibleActivity("f10", user4, 1);
        Long fid = addFeedback(activityId, 5, PREFIX + "F10",
                "http://a/f10-1.png,http://a/f10-2.png", user4);

        Assertions.assertTrue(activityService.removeById(activityId));

        // 我的评价：activityTitle=null，imageList 正常
        FeedbackQueryRequest myReq = new FeedbackQueryRequest();
        myReq.setPageSize(20);
        Page<com.yupi.springbootinit.model.vo.FeedbackVO> myPage =
                activityFeedbackService.listMyFeedbackVOPage(myReq, user4);
        com.yupi.springbootinit.model.vo.FeedbackVO myVo = myPage.getRecords().stream()
                .filter(vo -> fid.equals(vo.getId())).findFirst().orElse(null);
        Assertions.assertNotNull(myVo, "活动逻辑删后评价仍应出现在我的列表");
        Assertions.assertNull(myVo.getActivityTitle());
        Assertions.assertEquals(Arrays.asList("http://a/f10-1.png", "http://a/f10-2.png"),
                myVo.getImageList());

        // 公开列表同样不抛错
        FeedbackQueryRequest pubReq = new FeedbackQueryRequest();
        pubReq.setActivityId(activityId);
        Page<com.yupi.springbootinit.model.vo.FeedbackVO> pubPage =
                activityFeedbackService.listFeedbackVOPage(pubReq);
        Assertions.assertEquals(1L, pubPage.getTotal());
        Assertions.assertNull(pubPage.getRecords().get(0).getActivityTitle());
    }

    // ==================== 辅助方法 ====================

    private Long addFeedback(Long activityId, Integer score, String content, String images, User user) {
        FeedbackAddRequest req = new FeedbackAddRequest();
        req.setActivityId(activityId);
        req.setScore(score);
        req.setContent(content);
        req.setImages(images);
        return activityFeedbackService.addFeedback(req, user);
    }

    private Long createFinishedEligibleActivity(String tag, User signUpUser, int signUpStatus) {
        Long activityId = createActivity(tag, 48);
        // addSignUp 仅接受 status=1 的活动：必须先建报名并强制报名状态，最后再结束活动
        Long signUpId = createSignUp(activityId, signUpUser);
        forceSignUpStatus(signUpId, signUpStatus);
        forceActivityStatus(activityId, ActivityStatusEnum.FINISHED.getValue(), null);
        return activityId;
    }

    private Long createActivity(String tag, int durationHours) {
        User admin = userService.getById(1L);
        Assertions.assertNotNull(admin);
        long now = System.currentTimeMillis();
        ActivityAddRequest addRequest = new ActivityAddRequest();
        addRequest.setActivityTitle(PREFIX + tag + "-" + SEQ.incrementAndGet());
        addRequest.setActivityDesc("CORE 夹具活动介绍");
        addRequest.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        addRequest.setLocation("R6-UT 场地");
        addRequest.setMaxParticipants(100);
        addRequest.setNeedAudit(0);
        addRequest.setCredit(new BigDecimal("1.0"));
        addRequest.setActivityAttr("A");
        addRequest.setOrganizerPhone("13800000001");
        addRequest.setOrganizerStudentNo("CORE-FB-001");
        addRequest.setOrganizerUnit("测试学院");
        addRequest.setTargetGrade("2026级");
        addRequest.setTargetObject("全体学生");
        addRequest.setTargetGroup("在校学生");
        addRequest.setIsClubActivity(0);
        addRequest.setSchoolYear("2026-2027");
        addRequest.setSemester("第一学期");
        addRequest.setStudyHours(new BigDecimal("0.00"));
        addRequest.setSignUpStartTime(new Date(now - 86_400_000L));
        addRequest.setSignUpEndTime(new Date(now + 86_400_000L));
        addRequest.setStartTime(new Date(now + 48L * 3_600_000L));
        addRequest.setEndTime(new Date(now + 48L * 3_600_000L + durationHours * 3_600_000L));
        Long activityId = activityService.addActivity(addRequest, admin);
        Assertions.assertNotNull(activityId);
        createdActivityIds.add(activityId);
        return activityId;
    }

    private Long createSignUp(Long activityId, User user) {
        com.yupi.springbootinit.model.dto.signup.SignUpAddRequest signUpAddRequest =
                new com.yupi.springbootinit.model.dto.signup.SignUpAddRequest();
        signUpAddRequest.setActivityId(activityId);
        Long signUpId = activitySignUpService.addSignUp(signUpAddRequest, user);
        Assertions.assertNotNull(signUpId);
        return signUpId;
    }

    private void forceSignUpStatus(Long signUpId, int status) {
        boolean ok = activitySignUpService.update(new UpdateWrapper<ActivitySignUp>()
                .eq("id", signUpId)
                .set("status", status));
        Assertions.assertTrue(ok, "强制报名状态失败 signUpId=" + signUpId);
    }

    private void forceActivityStatus(Long activityId, Integer status, Date endTime) {
        UpdateWrapper<Activity> uw = new UpdateWrapper<Activity>().eq("id", activityId);
        if (status != null) {
            uw.set("status", status);
        }
        if (endTime != null) {
            uw.set("endTime", endTime);
        }
        Assertions.assertTrue(activityService.update(uw), "强制活动状态失败 activityId=" + activityId);
    }

    private User registerUser(String tag) {
        long now = System.currentTimeMillis();
        String account = "r6f" + Long.toString(now, 36) + Integer.toHexString(SEQ.incrementAndGet()) + tag;
        if (account.length() > 32) {
            account = account.substring(0, 32);
        }
        long userId = userService.userRegister(account, PASSWORD, PASSWORD);
        Assertions.assertTrue(userId > 0);
        createdUserIds.add(userId);
        User user = userService.getById(userId);
        user.setStudentNo("R6F" + Long.toString(now, 36).toUpperCase() + SEQ.get());
        user.setUserName(PREFIX + tag);
        userService.updateById(user);
        return userService.getById(userId);
    }

    private Long countFeedback(Long activityId) {
        return activityFeedbackMapper.selectCount(new QueryWrapper<ActivityFeedback>()
                .eq("activityId", activityId));
    }

    private DeleteRequest deleteRequest(Long id) {
        DeleteRequest req = new DeleteRequest();
        req.setId(id);
        return req;
    }

    private static String repeat(char c, int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, c);
        return new String(chars);
    }

    private static String placeholders(int size) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < size; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('?');
        }
        return sb.toString();
    }

    private static void assertErrorCode(ErrorCode expected, ThrowingRunnable runnable) {
        try {
            runnable.run();
            Assertions.fail("期望 BusinessException code=" + expected.getCode() + "，但未抛出");
        } catch (BusinessException e) {
            Assertions.assertEquals(expected.getCode(), e.getCode(),
                    "错误码不一致，message=" + e.getMessage());
        } catch (Exception e) {
            Assertions.fail("期望 BusinessException(" + expected.getCode() + ")，实际 "
                    + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
