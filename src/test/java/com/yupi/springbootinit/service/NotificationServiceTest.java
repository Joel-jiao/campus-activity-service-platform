package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.mapper.ActivityCheckInMapper;
import com.yupi.springbootinit.mapper.ActivityFeedbackMapper;
import com.yupi.springbootinit.mapper.NotificationMapper;
import com.yupi.springbootinit.mapper.StudentCreditRecordMapper;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.checkin.ManualCheckInRequest;
import com.yupi.springbootinit.model.dto.credit.CreditGrantRequest;
import com.yupi.springbootinit.model.dto.notification.NotificationQueryRequest;
import com.yupi.springbootinit.model.dto.notification.NotificationSendRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivityCheckIn;
import com.yupi.springbootinit.model.entity.ActivityFeedback;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.Notification;
import com.yupi.springbootinit.model.entity.StudentCreditRecord;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.CreditTypeEnum;
import com.yupi.springbootinit.model.vo.NotificationVO;
import com.yupi.springbootinit.service.ActivityCategoryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * R6 站内通知服务集成测试（plan §5.2.7 / M7，G7 服务层证据，N1–N10）。
 * <p>
 * 十个用例：
 * N1 send/sendBatch 落库、去重过滤、空类型回落 system、超长截断回归；
 * N2 sendAfterCommit/sendBatchAfterCommit 无事务即时发送 + 异常安全吞掉；
 * N3 我的分页强制本人、类型/已读过滤、createTime 排序、VO 中文文本与脏值回落、分页上限；
 * N4 未读数增减双源对账（临时零基线用户，避免 readAll 污染 426 基线已读快照）；
 * N5 单读幂等保留首次 readTime、40400、40310、40100；
 * N6 readAll 仅影响本人未读、返回受影响数、再次调用 0、跨用户隔离；
 * N7 删除本人成功且逻辑删物理行保留、越权 40310、重复删 40400、非法 id 40000；
 * N8 管理员群发：去重 + 存活过滤返回 3、参数矩阵 40000 且失败零写入；
 * N9 manualCheckIn 与 grantCredit 业务触发 afterCommit 通知端到端、全 skip 不重复通知；
 * N10 BUS-03 管理员群发正文校验：null/空白/1025 → 40000 且零写入，1024 边界可发送。
 * <p>
 * <b>关键隔离（DV-R6，由 T0 实测基线触发）</b>：T0 快照显示保留账号 id=4 有 30 条、id=5 有 9 条
 * 历史未读；{@code readAllNotifications} 无 id 边界会更新该用户全部未读，若在 4/5 上执行将破坏
 * T9.3 对 426 条历史通知 isRead/readTime 的零差异校验。因此 N4/N5/N6/N7 等含 readAll/状态变更的
 * 用例一律使用本轮注册的零基线临时用户；N3/N8 仍按批准口径对 id=4/5 做插入/读取/群发覆盖
 * （仅插入本轮前缀新行并由 @AfterEach 逻辑删，绝不更新/删除其历史行）。
 * <p>
 * 类上无 &#64;Transactional：真实提交以保证 afterCommit 回调与并发/行锁语义；&#64;AfterEach 按
 * 通知→评价→学分→签到→报名→活动→临时用户顺序 MP 逻辑清理，通知只按 id 集合 + 唯一前缀 +
 * bizId 圈定，严禁按 userId=4/5 全量删除。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class NotificationServiceTest {

    private static final String PASSWORD = "r6ntest12345";

    /**
     * 本轮测试统一标题前缀（含类加载时间戳，surefire 单 JVM 内跨方法恒定）
     */
    private static final String PREFIX = "R6N-UT-" + System.currentTimeMillis() + "-";

    private static final AtomicInteger SEQ = new AtomicInteger(0);

    @Resource
    private NotificationService notificationService;

    @Resource
    private NotificationMapper notificationMapper;

    @Resource
    private UserService userService;

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private ActivityCheckInService activityCheckInService;

    @Resource
    private StudentCreditService studentCreditService;

    @Resource
    private ActivityFeedbackMapper activityFeedbackMapper;

    @Resource
    private StudentCreditRecordMapper studentCreditRecordMapper;

    @Resource
    private ActivityCheckInMapper activityCheckInMapper;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private ActivityCategoryService activityCategoryService;

    private User admin;

    private final List<Long> createdNotifIds = new ArrayList<>();

    private final List<Long> createdActivityIds = new ArrayList<>();

    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 必须存在");
    }

    @AfterEach
    void cleanUp() {
        // 1) 通知：按收集的 id + 本轮唯一标题前缀 + 本轮活动通知三重圈定（全部 MP 逻辑删）。
        // bizId 是跨业务表复用的数值，必须同时限定 bizType=activity；否则新建活动 id 与历史
        // activitySignUp 报名 id 数值重叠时，会误删历史报名通知（DV-R6 实测）。
        if (!createdNotifIds.isEmpty()) {
            notificationMapper.deleteBatchIds(createdNotifIds);
        }
        notificationMapper.delete(new QueryWrapper<Notification>().likeRight("title", PREFIX));
        if (!createdActivityIds.isEmpty()) {
            notificationMapper.delete(new QueryWrapper<Notification>()
                    .eq("bizType", "activity")
                    .in("bizId", createdActivityIds));
            // 2) 评价（本类一般不产生，保留统一顺序兜底）
            activityFeedbackMapper.delete(new QueryWrapper<ActivityFeedback>()
                    .in("activityId", createdActivityIds));
            // 3) 学分
            studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>()
                    .in("activityId", createdActivityIds));
            // 4) 签到
            activityCheckInMapper.delete(new QueryWrapper<ActivityCheckIn>()
                    .in("activityId", createdActivityIds));
            // 5) 报名
            activitySignUpService.remove(new QueryWrapper<ActivitySignUp>()
                    .in("activityId", createdActivityIds));
            // 6) 活动
            activityService.removeByIds(createdActivityIds);
        }
        // 7) 仅清理本轮注册临时用户（id=1/4/5 永不进入此集合）
        if (!createdUserIds.isEmpty()) {
            userService.removeByIds(createdUserIds);
        }
        createdNotifIds.clear();
        createdActivityIds.clear();
        createdUserIds.clear();
    }

    // ==================== N1：send/sendBatch 基础与截断回归 ====================

    @Test
    void n1_sendAndBatch_persistDedupDefaultTypeAndTruncate() {
        Long uid = freshUser("N1").getId();

        Long id = notificationService.send(uid, PREFIX + "N1-single", "正文",
                null, "activity", 999001L);
        Assertions.assertNotNull(id);
        createdNotifIds.add(id);
        Notification row = notificationMapper.selectById(id);
        Assertions.assertNotNull(row);
        Assertions.assertEquals(0, row.getIsRead());
        Assertions.assertEquals("system", row.getNotifyType(), "空类型必须回落 system");
        Assertions.assertEquals("activity", row.getBizType());
        Assertions.assertEquals(999001L, row.getBizId());
        Assertions.assertNotNull(row.getCreateTime());
        Assertions.assertNull(row.getDeleteTime());

        // sendBatch 集合含 null 与重复 id：过滤 + 去重后恰 2 人（id=4/5 为保留账号，仅插入前缀行）
        String batchTitle = PREFIX + "N1-batch-" + SEQ.incrementAndGet();
        int written = notificationService.sendBatch(
                Arrays.asList(4L, 5L, 4L, null), batchTitle, "批量正文",
                "activity", "activity", 999002L);
        Assertions.assertEquals(2, written, "null 过滤、4 重复去重后应为 2");
        List<Notification> batchRows = notificationMapper.selectList(
                new QueryWrapper<Notification>().eq("title", batchTitle));
        Assertions.assertEquals(2, batchRows.size());
        Assertions.assertEquals(Arrays.asList(4L, 5L), batchRows.stream()
                .map(Notification::getUserId).sorted().collect(Collectors.toList()));
        batchRows.forEach(r -> createdNotifIds.add(r.getId()));

        // 超长标题 300 / 正文 1200：统一出口保守截断到列长，不抛异常
        StringBuilder longTitle = new StringBuilder(PREFIX + "N1-long-");
        StringBuilder longContent = new StringBuilder();
        while (longTitle.length() < 300) {
            longTitle.append('T');
        }
        for (int i = 0; i < 1200; i++) {
            longContent.append('C');
        }
        Long longId = notificationService.send(uid, longTitle.toString(), longContent.toString(),
                "credit", "activity", null);
        createdNotifIds.add(longId);
        Notification longRow = notificationMapper.selectById(longId);
        Assertions.assertEquals(256, longRow.getTitle().length(), "标题截断到 varchar(256)");
        Assertions.assertEquals(1024, longRow.getContent().length(), "正文截断到 varchar(1024)");
        Assertions.assertEquals("credit", longRow.getNotifyType());
    }

    // ==================== N2：afterCommit 旁路失败隔离 ====================

    @Test
    void n2_afterCommit_immediateSendAndSafeSwallow() {
        User u = freshUser("N2");

        // 测试方法本身无事务：走「无活跃事务立即发送」分支
        String immediateTitle = PREFIX + "N2-immediate-" + SEQ.incrementAndGet();
        notificationService.sendAfterCommit(u.getId(), immediateTitle, "x",
                "checkIn", "activity", 1L);
        List<Notification> immediate = notificationMapper.selectList(
                new QueryWrapper<Notification>().eq("title", immediateTitle));
        Assertions.assertEquals(1, immediate.size(), "无事务上下文应立即落库");
        createdNotifIds.add(immediate.get(0).getId());

        // 空集合批量旁路：安全返回，不抛
        Assertions.assertDoesNotThrow(() -> notificationService.sendBatchAfterCommit(
                Collections.emptyList(), PREFIX + "N2-empty", "x",
                "system", null, null));

        // userId=null 触发内部 send 参数异常，safe 体系吞掉，不向外抛、不落库
        String badTitle = PREFIX + "N2-null-" + SEQ.incrementAndGet();
        Assertions.assertDoesNotThrow(() -> notificationService.sendAfterCommit(
                null, badTitle, "x", "system", null, null));
        Assertions.assertEquals(0L, notificationMapper.selectCount(
                new QueryWrapper<Notification>().eq("title", badTitle)),
                "被吞掉的失败发送不得落库");
    }

    // ==================== N3：我的分页 / 过滤 / 排序 / VO 文本 ====================

    @Test
    void n3_myPage_forcedSelf_filterOrderAndText() {
        // ---- A. 保留账号 id=4/5 各插一条前缀通知，验证 user4 列表只见本人 ----
        User user4 = userService.getById(4L);
        User user5 = userService.getById(5L);
        Assertions.assertNotNull(user4, "保留账号 id=4 必须存在");
        Assertions.assertNotNull(user5, "保留账号 id=5 必须存在");
        String r4Title = PREFIX + "N3-R4-" + SEQ.incrementAndGet();
        String r5Title = PREFIX + "N3-R5-" + SEQ.incrementAndGet();
        createdNotifIds.add(notificationService.send(4L, r4Title, "x", "checkIn", "activity", 1L));
        createdNotifIds.add(notificationService.send(5L, r5Title, "x", "checkIn", "activity", 1L));

        NotificationQueryRequest q4 = new NotificationQueryRequest();
        q4.setCurrent(1);
        q4.setPageSize(20);
        Page<NotificationVO> page4 = notificationService.listNotificationVOPage(q4, user4);
        Assertions.assertTrue(page4.getRecords().stream()
                        .allMatch(vo -> Long.valueOf(4L).equals(vo.getUserId())),
                "我的通知分页不得返回他人通知（含 id=5 的前缀行）");
        Assertions.assertTrue(page4.getRecords().stream().anyMatch(vo -> r4Title.equals(vo.getTitle())),
                "user4 应能在第一页看到自己最新的 R6 前缀通知");
        Assertions.assertTrue(page4.getRecords().stream().noneMatch(vo -> r5Title.equals(vo.getTitle())),
                "user5 的通知绝不能出现在 user4 列表");

        // ---- B. 全新零基线临时用户做精确的顺序/过滤/文本断言 ----
        User n3 = freshUser("N3");
        long base = System.currentTimeMillis();
        Long c1 = insertControlled(n3.getId(), "checkIn", 0, new Date(base - 30_000L));
        Long c2 = insertControlled(n3.getId(), "credit", 1, new Date(base - 20_000L));
        Long c3 = insertControlled(n3.getId(), "checkIn", 0, new Date(base - 10_000L));
        Long c4 = insertControlled(n3.getId(), "weirdType", 0, new Date(base - 5_000L));
        User other = freshUser("N3O");
        insertControlled(other.getId(), "system", 0, new Date(base - 1_000L));

        NotificationQueryRequest q = new NotificationQueryRequest();
        q.setCurrent(1);
        q.setPageSize(20);
        Page<NotificationVO> page = notificationService.listNotificationVOPage(q, n3);
        Assertions.assertEquals(4L, page.getTotal(), "临时用户零基线，恰为 4 条受控通知");
        Assertions.assertEquals(Arrays.asList(c4, c3, c2, c1),
                page.getRecords().stream().map(NotificationVO::getId).collect(Collectors.toList()),
                "默认 createTime DESC, id DESC 顺序");
        Assertions.assertTrue(page.getRecords().stream()
                .allMatch(vo -> n3.getId().equals(vo.getUserId())));

        // notifyType=checkIn 过滤：2 条，倒序 [c3, c1]
        NotificationQueryRequest typeQ = new NotificationQueryRequest();
        typeQ.setNotifyType("checkIn");
        typeQ.setPageSize(20);
        Page<NotificationVO> typePage = notificationService.listNotificationVOPage(typeQ, n3);
        Assertions.assertEquals(2L, typePage.getTotal());
        Assertions.assertEquals(Arrays.asList(c3, c1),
                typePage.getRecords().stream().map(NotificationVO::getId).collect(Collectors.toList()));

        // isRead=1 过滤：仅 c2
        NotificationQueryRequest readQ = new NotificationQueryRequest();
        readQ.setIsRead(1);
        readQ.setPageSize(20);
        Page<NotificationVO> readPage = notificationService.listNotificationVOPage(readQ, n3);
        Assertions.assertEquals(1L, readPage.getTotal());
        Assertions.assertEquals(c2, readPage.getRecords().get(0).getId());

        // 升序排序生效：[c1, c2, c3, c4]
        NotificationQueryRequest ascQ = new NotificationQueryRequest();
        ascQ.setSortField("createTime");
        ascQ.setSortOrder("asc");
        ascQ.setPageSize(20);
        Page<NotificationVO> ascPage = notificationService.listNotificationVOPage(ascQ, n3);
        Assertions.assertEquals(Arrays.asList(c1, c2, c3, c4),
                ascPage.getRecords().stream().map(NotificationVO::getId).collect(Collectors.toList()));

        // VO 中文文本：checkIn=签到通知、credit=学分通知、脏值回落原值
        Map<Long, String> textMap = page.getRecords().stream()
                .collect(Collectors.toMap(NotificationVO::getId, NotificationVO::getNotifyTypeText));
        Assertions.assertEquals("签到通知", textMap.get(c3));
        Assertions.assertEquals("学分通知", textMap.get(c2));
        Assertions.assertEquals("weirdType", textMap.get(c4), "未知类型文本回落原始值");

        // pageSize=21 → 40000
        NotificationQueryRequest overQ = new NotificationQueryRequest();
        overQ.setPageSize(21);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> notificationService.listNotificationVOPage(overQ, n3));

        // 非法 sortField（含空格，SqlUtils 判非法）回落默认双倒序，不拼错 SQL、不抛
        NotificationQueryRequest badSortQ = new NotificationQueryRequest();
        badSortQ.setSortField("bad field");
        badSortQ.setPageSize(20);
        Page<NotificationVO> badSortPage = notificationService.listNotificationVOPage(badSortQ, n3);
        Assertions.assertEquals(4L, badSortPage.getTotal());
        Assertions.assertEquals(c4, badSortPage.getRecords().get(0).getId());
    }

    // ==================== N4：未读数增减（临时零基线用户） ====================

    @Test
    void n4_unreadCount_deltaAndDualSource() {
        User u = freshUser("N4");
        Assertions.assertEquals(0L, notificationService.getUnreadCount(u), "新用户基线未读为 0");

        for (int i = 0; i < 3; i++) {
            Long id = notificationService.send(u.getId(), PREFIX + "N4-" + i + "-" + SEQ.incrementAndGet(),
                    "x", "system", null, null);
            createdNotifIds.add(id);
        }
        Assertions.assertEquals(3L, notificationService.getUnreadCount(u));
        Assertions.assertEquals(3L, notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("userId", u.getId()).eq("isRead", 0)));

        // 读 1 条 → -1
        Long firstId = notificationMapper.selectList(new QueryWrapper<Notification>()
                .eq("userId", u.getId()).eq("isRead", 0).orderByAsc("id").last("LIMIT 1"))
                .get(0).getId();
        Assertions.assertTrue(notificationService.readNotification(idReq(firstId), u));
        Assertions.assertEquals(2L, notificationService.getUnreadCount(u));

        // readAll → 剩余 2 条全部已读，返回 affected=2，未读 0
        Integer affected = notificationService.readAllNotifications(u);
        Assertions.assertEquals(Integer.valueOf(2), affected);
        Assertions.assertEquals(0L, notificationService.getUnreadCount(u));

        // 再造 1 条未读，删除后未读回落（删除逻辑删，未读计数排除）
        Long extraId = notificationService.send(u.getId(), PREFIX + "N4-extra-" + SEQ.incrementAndGet(),
                "x", "system", null, null);
        createdNotifIds.add(extraId);
        Assertions.assertEquals(1L, notificationService.getUnreadCount(u));
        Assertions.assertTrue(notificationService.deleteNotification(deleteReq(extraId), u));
        Assertions.assertEquals(0L, notificationService.getUnreadCount(u));
    }

    // ==================== N5：单读幂等 / 404 / 40310 / 40100 ====================

    @Test
    void n5_read_idempotentNotFoundAndOwner() {
        User owner = freshUser("N5A");
        User other = freshUser("N5B");
        Long id = notificationService.send(owner.getId(), PREFIX + "N5-" + SEQ.incrementAndGet(),
                "x", "activity", "activity", 1L);
        createdNotifIds.add(id);

        // 匿名 → 40100
        assertErrorCode(ErrorCode.NOT_LOGIN_ERROR,
                () -> notificationService.readNotification(idReq(id), null));

        // 他人读 → 40310，行保持未读
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> notificationService.readNotification(idReq(id), other));
        Notification untouched = notificationMapper.selectById(id);
        Assertions.assertEquals(0, untouched.getIsRead());
        Assertions.assertNull(untouched.getReadTime());

        // 本人读 → 已读，readTime 落库
        Assertions.assertTrue(notificationService.readNotification(idReq(id), owner));
        Notification afterFirst = notificationMapper.selectById(id);
        Assertions.assertEquals(1, afterFirst.getIsRead());
        Assertions.assertNotNull(afterFirst.getReadTime());

        // 重复读幂等：返回 true 且不覆盖首次 readTime（秒级精度下两次持久化值相等）
        Assertions.assertTrue(notificationService.readNotification(idReq(id), owner));
        Notification afterSecond = notificationMapper.selectById(id);
        Assertions.assertEquals(afterFirst.getReadTime(), afterSecond.getReadTime(),
                "重复已读不得刷新首次 readTime");

        // 不存在 id → 40400
        assertErrorCode(ErrorCode.NOT_FOUND_ERROR,
                () -> notificationService.readNotification(idReq(999_999_99L), owner));

        // 非法 id → 40000
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> notificationService.readNotification(idReq(0L), owner));
    }

    // ==================== N6：全部已读隔离与返回数 ====================

    @Test
    void n6_readAll_onlySelfAndReturnAffected() {
        User a = freshUser("N6A");
        User b = freshUser("N6B");
        for (int i = 0; i < 2; i++) {
            createdNotifIds.add(notificationService.send(a.getId(),
                    PREFIX + "N6A-" + i + "-" + SEQ.incrementAndGet(), "x", "system", null, null));
        }
        createdNotifIds.add(notificationService.send(b.getId(),
                PREFIX + "N6B-" + SEQ.incrementAndGet(), "x", "system", null, null));

        // 匿名 readAll → 40100
        assertErrorCode(ErrorCode.NOT_LOGIN_ERROR,
                () -> notificationService.readAllNotifications(null));

        Integer affectedA = notificationService.readAllNotifications(a);
        Assertions.assertEquals(Integer.valueOf(2), affectedA, "零基线临时用户恰有 2 条未读");
        Assertions.assertEquals(0L, notificationService.getUnreadCount(a));
        Assertions.assertEquals(1L, notificationService.getUnreadCount(b), "他人未读不受影响");

        // 再次 readAll 返回 0
        Assertions.assertEquals(Integer.valueOf(0), notificationService.readAllNotifications(a));
        // b 仍可自己 readAll 掉那 1 条
        Assertions.assertEquals(Integer.valueOf(1), notificationService.readAllNotifications(b));
        Assertions.assertEquals(0L, notificationService.getUnreadCount(b));
    }

    // ==================== N7：删除 / 越权 / 重复删 / 物理行保留 ====================

    @Test
    void n7_delete_ownerLogicalDeleteAndGuards() {
        User owner = freshUser("N7A");
        User other = freshUser("N7B");
        Long id = notificationService.send(owner.getId(), PREFIX + "N7-" + SEQ.incrementAndGet(),
                "x", "system", null, null);
        createdNotifIds.add(id);

        // 匿名删除 → 40100
        assertErrorCode(ErrorCode.NOT_LOGIN_ERROR,
                () -> notificationService.deleteNotification(deleteReq(id), null));

        // 他人删除 → 40310，行仍存活
        assertErrorCode(ErrorCode.NOT_OWNER_ERROR,
                () -> notificationService.deleteNotification(deleteReq(id), other));
        Assertions.assertNotNull(notificationMapper.selectById(id), "越权删除不得生效");

        // 本人删除 → true，MP 逻辑删后 selectById 为 null
        Assertions.assertTrue(notificationService.deleteNotification(deleteReq(id), owner));
        Assertions.assertNull(notificationMapper.selectById(id));

        // 物理行保留且 deleteTime 非空（绕过 @TableLogic 的原生 SQL）
        Map<String, Object> physical = jdbcTemplate.queryForMap(
                "SELECT id, isRead, deleteTime FROM notification WHERE id = ?", id);
        Assertions.assertNotNull(physical.get("deleteTime"), "逻辑删除必须写入 deleteTime 而非物理删除");

        // 重复删（已逻辑删，getById=null）→ 40400
        assertErrorCode(ErrorCode.NOT_FOUND_ERROR,
                () -> notificationService.deleteNotification(deleteReq(id), owner));
        // 不存在 id → 40400
        assertErrorCode(ErrorCode.NOT_FOUND_ERROR,
                () -> notificationService.deleteNotification(deleteReq(999_999_99L), owner));
        // 非法 id → 40000
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> notificationService.deleteNotification(deleteReq(-1L), owner));
    }

    // ==================== N8：管理员群发口径与参数矩阵 ====================

    @Test
    void n8_adminSend_dedupAliveFilterAndParamMatrix() {
        User temp = freshUser("N8");
        String okTitle = PREFIX + "N8-ok-" + SEQ.incrementAndGet();

        NotificationSendRequest req = new NotificationSendRequest();
        // 4/5 保留账号 + 1 临时用户 + 重复 temp + 不存在 id；null 元素在参数矩阵单独验证（实现逐元素校验）
        req.setUserIds(new ArrayList<>(Arrays.asList(4L, 5L, temp.getId(), temp.getId(), 999_999_99L)));
        req.setTitle(okTitle);
        req.setContent("R6-N8 群发正文");
        req.setNotifyType("activity");
        req.setBizType("activity");
        req.setBizId(999003L);
        Integer written = notificationService.sendNotifications(req, admin);
        Assertions.assertEquals(Integer.valueOf(3), written, "去重后存活为 4/5/temp 共 3，fakeUid 过滤");

        List<Notification> rows = notificationMapper.selectList(
                new QueryWrapper<Notification>().eq("title", okTitle));
        Assertions.assertEquals(3, rows.size());
        Assertions.assertEquals(
                new java.util.HashSet<>(Arrays.asList(4L, 5L, temp.getId())),
                rows.stream().map(Notification::getUserId).collect(Collectors.toSet()));
        Assertions.assertTrue(rows.stream().allMatch(r -> "activity".equals(r.getNotifyType())
                && "activity".equals(r.getBizType()) && Long.valueOf(999003L).equals(r.getBizId())
                && Integer.valueOf(0).equals(r.getIsRead())));
        rows.forEach(r -> createdNotifIds.add(r.getId()));
        Assertions.assertEquals(0L, notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("title", okTitle).eq("userId", 999_999_99L)), "不存在用户 0 行");

        // 匿名（未登录）调用 → 40100（角色 40101 由 HTTP T-CN03 覆盖，Service 不重复做角色 AOP）
        NotificationSendRequest anonReq = new NotificationSendRequest();
        anonReq.setUserIds(Collections.singletonList(temp.getId()));
        anonReq.setTitle(PREFIX + "N8-anon");
        assertErrorCode(ErrorCode.NOT_LOGIN_ERROR,
                () -> notificationService.sendNotifications(anonReq, null));

        // 参数矩阵：全部 40000 且失败零写入
        // 1) userIds=null
        assertSend40000(null, PREFIX + "N8-null-users");
        // 2) userIds=空
        assertSend40000(new ArrayList<>(), PREFIX + "N8-empty-users");
        // 3) 含 null 元素
        assertSend40000(new ArrayList<>(Arrays.asList(temp.getId(), null)), PREFIX + "N8-null-element");
        // 4) 含 0 / 负数
        assertSend40000(Arrays.asList(temp.getId(), 0L), PREFIX + "N8-zero-id");
        assertSend40000(Arrays.asList(-7L), PREFIX + "N8-neg-id");
        // 5) 去重后 201 个 id（长度校验先于 listByIds，id 无需真实）
        List<Long> tooMany = new ArrayList<>();
        for (long i = 0; i < 201; i++) {
            tooMany.add(900_000_000L + i);
        }
        assertSend40000(tooMany, PREFIX + "N8-too-many");
        // 6) title 空白
        NotificationSendRequest blankTitle = baseSendReq(Collections.singletonList(temp.getId()));
        blankTitle.setTitle("   ");
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> notificationService.sendNotifications(blankTitle, admin));
        Assertions.assertEquals(0L, notificationMapper.selectCount(new QueryWrapper<Notification>()
                .likeRight("title", PREFIX + "N8-blank-title")));
        // 7) notifyType 非法
        NotificationSendRequest badType = baseSendReq(Collections.singletonList(temp.getId()));
        badType.setTitle(PREFIX + "N8-bad-type-" + SEQ.incrementAndGet());
        badType.setNotifyType("bad");
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> notificationService.sendNotifications(badType, admin));
        Assertions.assertEquals(0L, notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("title", badType.getTitle())));
    }

    // ==================== N10：BUS-03 管理员群发正文校验 ====================

    @Test
    void n10_adminSend_contentValidation() {
        User temp = freshUser("N10");

        // 1) content=null → 40000 且零写入
        String missingTitle = PREFIX + "N10-missing-" + SEQ.incrementAndGet();
        NotificationSendRequest missing = baseSendReq(Collections.singletonList(temp.getId()));
        missing.setTitle(missingTitle);
        missing.setContent(null);
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> notificationService.sendNotifications(missing, admin));
        Assertions.assertEquals(0L, notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("title", missingTitle)), "正文缺失必须零写入");

        // 2) content 全空白 → 40000 且零写入
        String blankTitle = PREFIX + "N10-blank-" + SEQ.incrementAndGet();
        NotificationSendRequest blank = baseSendReq(Collections.singletonList(temp.getId()));
        blank.setTitle(blankTitle);
        blank.setContent("   ");
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> notificationService.sendNotifications(blank, admin));
        Assertions.assertEquals(0L, notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("title", blankTitle)), "正文空白必须零写入");

        // 3) content 1025 字符（超列长）→ 40000 且零写入
        String tooLongTitle = PREFIX + "N10-toolong-" + SEQ.incrementAndGet();
        NotificationSendRequest tooLong = baseSendReq(Collections.singletonList(temp.getId()));
        tooLong.setTitle(tooLongTitle);
        tooLong.setContent(String.join("", Collections.nCopies(1025, "a")));
        assertErrorCode(ErrorCode.PARAMS_ERROR, () -> notificationService.sendNotifications(tooLong, admin));
        Assertions.assertEquals(0L, notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("title", tooLongTitle)), "正文超长必须零写入");

        // 4) content 1024 字符边界 → 允许发送，落库正文长度 1024
        String okTitle = PREFIX + "N10-ok-" + SEQ.incrementAndGet();
        NotificationSendRequest ok = baseSendReq(Collections.singletonList(temp.getId()));
        ok.setTitle(okTitle);
        ok.setContent(String.join("", Collections.nCopies(1024, "a")));
        Integer written = notificationService.sendNotifications(ok, admin);
        Assertions.assertEquals(Integer.valueOf(1), written, "1024 字符正文应允许发送 1 条");
        List<Notification> rows = notificationMapper.selectList(
                new QueryWrapper<Notification>().eq("title", okTitle));
        Assertions.assertEquals(1, rows.size());
        Assertions.assertEquals(1024, rows.get(0).getContent().length(), "落库正文应保持 1024 长度");
        rows.forEach(r -> createdNotifIds.add(r.getId()));
    }

    // ==================== N9：业务触发 afterCommit 端到端 ====================

    @Test
    void n9_businessTriggers_manualCheckInAndCreditNotifications() {
        Long activityId = createN9Activity();
        User student = freshUser("N9");

        // 报名（needAudit=0 → status=1 已报名），补签前置满足
        com.yupi.springbootinit.model.dto.signup.SignUpAddRequest signUpReq =
                new com.yupi.springbootinit.model.dto.signup.SignUpAddRequest();
        signUpReq.setActivityId(activityId);
        Long signUpId = activitySignUpService.addSignUp(signUpReq, student);
        Assertions.assertNotNull(signUpId);

        // 管理员补签：接收人必须是被补签学生（而非 admin）
        ManualCheckInRequest manualReq = new ManualCheckInRequest();
        manualReq.setActivityId(activityId);
        manualReq.setUserId(student.getId());
        manualReq.setType(4);
        Boolean manualOk = activityCheckInService.manualCheckIn(manualReq, admin, "127.0.0.1");
        Assertions.assertTrue(manualOk);

        List<Notification> checkInNotifs = notificationMapper.selectList(new QueryWrapper<Notification>()
                .eq("userId", student.getId())
                .eq("notifyType", "checkIn")
                .eq("bizType", "activity")
                .eq("bizId", activityId)
                .eq("title", "补签成功通知"));
        Assertions.assertEquals(1, checkInNotifs.size(), "补签成功后应恰好 1 条「补签成功通知」");
        Assertions.assertEquals(student.getId(), checkInNotifs.get(0).getUserId());
        createdNotifIds.add(checkInNotifs.get(0).getId());

        // 补签后报名 CAS 1→3，满足学分发放候选
        ActivitySignUp afterManual = activitySignUpService.getById(signUpId);
        Assertions.assertEquals(3, afterManual.getStatus(), "补签应将报名置为已签到 3");

        // 首次发放学分成功 1 人 → 1 条学分通知
        CreditGrantRequest grantReq = new CreditGrantRequest();
        grantReq.setActivityId(activityId);
        grantReq.setCreditType(CreditTypeEnum.A.getValue());
        grantReq.setOverrideCredit(null);
        grantReq.setRemark("R6-N9");
        studentCreditService.grantCredit(grantReq, admin);

        List<Notification> creditNotifs = notificationMapper.selectList(new QueryWrapper<Notification>()
                .eq("userId", student.getId())
                .eq("notifyType", "credit")
                .eq("bizType", "activity")
                .eq("bizId", activityId)
                .eq("title", "学分发放通知"));
        Assertions.assertEquals(1, creditNotifs.size(), "学分真正发放成功应产生 1 条通知");
        createdNotifIds.add(creditNotifs.get(0).getId());

        // 重复发放：该生全 skip（success=0），不得再注册/新增学分通知
        studentCreditService.grantCredit(grantReq, admin);
        List<Notification> creditNotifsAfterRepeat = notificationMapper.selectList(new QueryWrapper<Notification>()
                .eq("userId", student.getId())
                .eq("notifyType", "credit")
                .eq("bizType", "activity")
                .eq("bizId", activityId)
                .eq("title", "学分发放通知"));
        Assertions.assertEquals(1, creditNotifsAfterRepeat.size(),
                "全 skip（success=0）时不得新增学分通知");
    }

    // ==================== 辅助方法 ====================

    /**
     * 注册本轮临时学生（账号/学号均带唯一前缀与序列），收集 id 供 @AfterEach 清理（绝不使用 1/4/5）。
     */
    private User freshUser(String tag) {
        int seq = SEQ.incrementAndGet();
        String account = "r6n" + Long.toString(System.currentTimeMillis(), 36)
                + Integer.toHexString(seq) + tag.charAt(0);
        long userId = userService.userRegister(account, PASSWORD, PASSWORD);
        User user = userService.getById(userId);
        user.setStudentNo("R6N" + System.currentTimeMillis() + seq);
        user.setUserName("R6通知" + tag + seq + "号");
        userService.updateById(user);
        createdUserIds.add(userId);
        return userService.getById(userId);
    }

    /**
     * 直接经 Mapper 插入受控通知（可指定 createTime/isRead），用于精确排序/过滤测试。
     */
    private Long insertControlled(Long userId, String notifyType, Integer isRead, Date createTime) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setTitle(PREFIX + "N3-ctrl-" + SEQ.incrementAndGet());
        n.setContent("controlled");
        n.setNotifyType(notifyType);
        n.setBizType("activity");
        n.setBizId(1L);
        n.setIsRead(isRead);
        n.setCreateTime(createTime);
        if (Integer.valueOf(1).equals(isRead)) {
            n.setReadTime(createTime);
        }
        notificationMapper.insert(n);
        createdNotifIds.add(n.getId());
        return n.getId();
    }

    private Long createN9Activity() {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("R6-UT-N9-" + System.currentTimeMillis() + "-" + SEQ.incrementAndGet());
        request.setActivityDesc("CORE 夹具活动介绍");
        request.setCategoryId(activityCategoryService.listCategoryVO().get(0).getId());
        request.setLocation("R6N9测试地点");
        request.setMaxParticipants(100);
        request.setNeedAudit(0);
        request.setCredit(new java.math.BigDecimal("2.00"));
        request.setActivityAttr(CreditTypeEnum.A.getValue());
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("CORE-N9-001");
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
        Long id = activityService.addActivity(request, admin);
        createdActivityIds.add(id);
        return id;
    }

    private NotificationSendRequest baseSendReq(List<Long> userIds) {
        NotificationSendRequest req = new NotificationSendRequest();
        req.setUserIds(userIds);
        req.setTitle(PREFIX + "N8-base-" + SEQ.incrementAndGet());
        req.setNotifyType("system");
        return req;
    }

    private void assertSend40000(List<Long> userIds, String title) {
        NotificationSendRequest req = new NotificationSendRequest();
        req.setUserIds(userIds);
        req.setTitle(title);
        assertErrorCode(ErrorCode.PARAMS_ERROR,
                () -> notificationService.sendNotifications(req, admin));
        Assertions.assertEquals(0L, notificationMapper.selectCount(new QueryWrapper<Notification>()
                .eq("title", title)), "参数校验失败必须零写入：" + title);
    }

    private IdRequest idReq(Long id) {
        IdRequest req = new IdRequest();
        req.setId(id);
        return req;
    }

    private DeleteRequest deleteReq(Long id) {
        DeleteRequest req = new DeleteRequest();
        req.setId(id);
        return req;
    }

    private void assertErrorCode(ErrorCode expected, Executable executable) {
        BusinessException exception = Assertions.assertThrows(BusinessException.class, executable);
        Assertions.assertEquals(expected.getCode(), exception.getCode(),
                "预期错误码 " + expected.getCode() + " 实际 " + exception.getCode());
    }
}
