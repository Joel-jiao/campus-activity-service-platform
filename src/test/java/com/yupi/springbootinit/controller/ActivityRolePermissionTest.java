package com.yupi.springbootinit.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.model.dto.activity.ActivityAddRequest;
import com.yupi.springbootinit.model.dto.activity.ActivityEditRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.entity.Notification;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.service.ActivityCategoryService;
import com.yupi.springbootinit.service.ActivityService;
import com.yupi.springbootinit.service.ActivitySignUpService;
import com.yupi.springbootinit.service.NotificationService;
import com.yupi.springbootinit.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * 四角色权限边界集成测试（G-RBAC-4）
 * <p>
 * T-RBAC-A01～A14：MockMvc 走真实全局角色中间件链路，覆盖 user/host/admin/ban 边界、
 * 活动发布→待审不可见→审核→公开可见、上下架状态机、属主 40310、审核与越权拒绝。
 * 夹具前缀 rbac（用户/活动标题 RBAC-），@AfterEach 逻辑删除夹具用户/活动/报名/通知；
 * operation_log 只追加不删除。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
@AutoConfigureMockMvc
class ActivityRolePermissionTest {

    @Autowired
    private MockMvc mockMvc;

    /**
     * 使用应用统一的 ObjectMapper（Long→String、Date→yyyy-MM-dd HH:mm:ss），与真实前端请求体格式一致
     */
    @Autowired
    private ObjectMapper objectMapper;

    @Resource
    private UserService userService;

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivityCategoryService activityCategoryService;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private NotificationService notificationService;

    private User admin;

    private User host1;

    private User host2;

    private User student;

    private Long categoryId;

    private final List<Long> createdUserIds = new ArrayList<>();

    private final List<Long> createdActivityIds = new ArrayList<>();

    private final List<Long> createdSignUpIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 必须存在");
        host1 = createFixtureUser("host1", "host");
        host2 = createFixtureUser("host2", "host");
        student = createFixtureUser("user1", "user");
        categoryId = activityCategoryService.listCategoryVO().get(0).getId();
    }

    @AfterEach
    void tearDown() {
        if (!createdSignUpIds.isEmpty()) {
            activitySignUpService.removeByIds(createdSignUpIds);
        }
        if (!createdActivityIds.isEmpty()) {
            activityService.removeByIds(createdActivityIds);
        }
        if (!createdUserIds.isEmpty()) {
            // 通知表逻辑删除（审核/下架通知均发给夹具用户）
            notificationService.remove(new QueryWrapper<Notification>().in("userId", createdUserIds));
            for (Long userId : createdUserIds) {
                userService.removeById(userId);
            }
        }
        createdSignUpIds.clear();
        createdActivityIds.clear();
        createdUserIds.clear();
    }

    // region A01～A14

    /**
     * T-RBAC-A01：user 角色创建活动 → HTTP 403 + 40300
     */
    @Test
    void a01_userCannotAddActivity() throws Exception {
        assertForbidden(post("/activity/add", baseActivity("A01"), sessionFor(student)));
    }

    /**
     * T-RBAC-A02：host 发布 → code=0 且 status=0 待审核；公开详情 40400、公开列表不可见
     */
    @Test
    void a02_hostAddPendingAndInvisibleBeforeAudit() throws Exception {
        ActivityAddRequest request = baseActivity("A02");
        MvcResult addResult = post("/activity/add", request, sessionFor(host1));
        JsonNode addNode = json(addResult);
        Assertions.assertEquals(200, addResult.getResponse().getStatus());
        Assertions.assertEquals(0, addNode.path("code").asInt(), "host 发布应成功");
        long activityId = addNode.path("data").asLong();
        createdActivityIds.add(activityId);

        Activity saved = activityService.getById(activityId);
        Assertions.assertNotNull(saved);
        Assertions.assertEquals(Integer.valueOf(0), saved.getStatus(), "host 发布进入待审核 status=0");
        Assertions.assertEquals(host1.getId(), saved.getOrganizerId());

        // 公开详情不可见 → 40400
        MvcResult detail = get("/activity/get/vo?id=" + activityId, null);
        Assertions.assertEquals(200, detail.getResponse().getStatus());
        Assertions.assertEquals(40400, json(detail).path("code").asInt(), "待审核活动公开详情不可见");

        // 公开列表不可见
        MvcResult list = post("/activity/list/page/vo",
                queryBody(request.getActivityTitle()), null);
        JsonNode listNode = json(list);
        Assertions.assertEquals(0, listNode.path("code").asInt());
        Assertions.assertFalse(containsRecordId(listNode, activityId), "待审核活动不应出现在公开列表");
    }

    /**
     * T-RBAC-A03：admin 审核 0→1 后公开详情/列表可见
     */
    @Test
    void a03_adminAuditMakesActivityPublic() throws Exception {
        long activityId = createActivity(host1, "A03");
        MvcResult audit = post("/activity/audit", auditBody(activityId, true), sessionFor(admin));
        Assertions.assertEquals(0, json(audit).path("code").asInt(), "admin 审核应成功");
        Assertions.assertEquals(Integer.valueOf(1), activityService.getById(activityId).getStatus());

        MvcResult detail = get("/activity/get/vo?id=" + activityId, null);
        JsonNode detailNode = json(detail);
        Assertions.assertEquals(0, detailNode.path("code").asInt(), "审核通过后公开详情可见");
        Assertions.assertEquals(activityId, detailNode.path("data").path("id").asLong());

        MvcResult list = post("/activity/list/page/vo",
                queryBody(activityService.getById(activityId).getActivityTitle()), null);
        JsonNode listNode = json(list);
        Assertions.assertEquals(0, listNode.path("code").asInt());
        Assertions.assertTrue(containsRecordId(listNode, activityId), "审核通过后应出现在公开列表");
    }

    /**
     * T-RBAC-A04：host 调用审核端点 → HTTP 403 + 40300
     */
    @Test
    void a04_hostCannotAudit() throws Exception {
        long activityId = createActivity(host1, "A04");
        assertForbidden(post("/activity/audit", auditBody(activityId, true), sessionFor(host1)));
        Assertions.assertEquals(Integer.valueOf(0), activityService.getById(activityId).getStatus(),
                "越权审核不得改变活动状态");
    }

    /**
     * T-RBAC-A05：host 编辑/删除本人活动成功（逻辑删除）
     */
    @Test
    void a05_hostEditAndDeleteOwnActivity() throws Exception {
        ActivityAddRequest addRequest = baseActivity("A05");
        long activityId = createActivity(host1, addRequest);

        ActivityEditRequest edit = new ActivityEditRequest();
        BeanUtils.copyProperties(addRequest, edit);
        edit.setId(activityId);
        edit.setActivityTitle("RBAC-A05-EDITED-" + System.nanoTime());
        MvcResult editResult = post("/activity/edit", edit, sessionFor(host1));
        Assertions.assertEquals(0, json(editResult).path("code").asInt(), "host 编辑本人活动应成功");
        Assertions.assertEquals(edit.getActivityTitle(),
                activityService.getById(activityId).getActivityTitle());

        MvcResult deleteResult = post("/activity/delete", idBody(activityId), sessionFor(host1));
        Assertions.assertEquals(0, json(deleteResult).path("code").asInt(), "host 删除本人活动应成功");
        Assertions.assertNull(activityService.getById(activityId), "活动应已逻辑删除");
    }

    /**
     * T-RBAC-A06：另一 host 对他人活动编辑/删除/取消/统计/上下架 → 40310
     */
    @Test
    void a06_otherHostGets40310OnOwnerResources() throws Exception {
        ActivityAddRequest addRequest = baseActivity("A06");
        long activityId = createActivity(host1, addRequest);
        MockHttpSession otherHost = sessionFor(host2);

        ActivityEditRequest edit = new ActivityEditRequest();
        BeanUtils.copyProperties(addRequest, edit);
        edit.setId(activityId);
        assertBizCode(post("/activity/edit", edit, otherHost), 40310);
        assertBizCode(post("/activity/delete", idBody(activityId), otherHost), 40310);
        assertBizCode(post("/activity/cancel", idBody(activityId), otherHost), 40310);
        assertBizCode(get("/activity/statistics?id=" + activityId, otherHost), 40310);
        assertBizCode(post("/activity/shelf", shelfBody(activityId, false), otherHost), 40310);
        Assertions.assertNotNull(activityService.getById(activityId), "他人操作不得影响活动");
    }

    /**
     * T-RBAC-A07：user 对活动编辑/删除/取消/上下架 → HTTP 403 + 40300
     */
    @Test
    void a07_userForbiddenOnActivityManageEndpoints() throws Exception {
        ActivityAddRequest addRequest = baseActivity("A07");
        long activityId = createActivity(host1, addRequest);
        MockHttpSession studentSession = sessionFor(student);

        ActivityEditRequest edit = new ActivityEditRequest();
        BeanUtils.copyProperties(addRequest, edit);
        edit.setId(activityId);
        assertForbidden(post("/activity/edit", edit, studentSession));
        assertForbidden(post("/activity/delete", idBody(activityId), studentSession));
        assertForbidden(post("/activity/cancel", idBody(activityId), studentSession));
        assertForbidden(post("/activity/shelf", shelfBody(activityId, false), studentSession));
    }

    /**
     * T-RBAC-A08：上下架状态机——下架 1→5、上架 5→0 待审核、非法状态 40311
     */
    @Test
    void a08_shelfStateMachine() throws Exception {
        long activityId = createActivity(host1, "A08");
        Assertions.assertEquals(0, json(post("/activity/audit", auditBody(activityId, true),
                sessionFor(admin))).path("code").asInt());
        Assertions.assertEquals(Integer.valueOf(1), activityService.getById(activityId).getStatus());

        // 下架 1→5
        MvcResult offShelf = post("/activity/shelf", shelfBody(activityId, false), sessionFor(host1));
        Assertions.assertEquals(0, json(offShelf).path("code").asInt(), "下架应成功");
        Assertions.assertEquals(Integer.valueOf(5), activityService.getById(activityId).getStatus());
        Assertions.assertEquals(40400, json(get("/activity/get/vo?id=" + activityId, null)).path("code").asInt(),
                "下架后公开详情不可见");

        // 非法状态：5 再次下架 → 40311
        assertBizCode(post("/activity/shelf", shelfBody(activityId, false), sessionFor(host1)), 40311);

        // 上架 5→0 待审核
        MvcResult onShelf = post("/activity/shelf", shelfBody(activityId, true), sessionFor(host1));
        Assertions.assertEquals(0, json(onShelf).path("code").asInt(), "上架应成功");
        Assertions.assertEquals(Integer.valueOf(0), activityService.getById(activityId).getStatus());
        Assertions.assertEquals(40400, json(get("/activity/get/vo?id=" + activityId, null)).path("code").asInt(),
                "上架后待审核阶段公开详情不可见");

        // 非法状态：0 再次上架 → 40311
        assertBizCode(post("/activity/shelf", shelfBody(activityId, true), sessionFor(host1)), 40311);

        // 再审核 0→1 后重新公开可见
        Assertions.assertEquals(0, json(post("/activity/audit", auditBody(activityId, true),
                sessionFor(admin))).path("code").asInt());
        Assertions.assertEquals(Integer.valueOf(1), activityService.getById(activityId).getStatus());
        Assertions.assertEquals(0, json(get("/activity/get/vo?id=" + activityId, null)).path("code").asInt());
    }

    /**
     * T-RBAC-A09：user 报名成功、user 报名审核 403、host 审核本人活动报名进入业务层并成功
     */
    @Test
    void a09_signUpAndAuditBoundary() throws Exception {
        ActivityAddRequest addRequest = baseActivity("A09");
        addRequest.setNeedAudit(1);
        long activityId = createActivity(host1, addRequest);
        Assertions.assertEquals(0, json(post("/activity/audit", auditBody(activityId, true),
                sessionFor(admin))).path("code").asInt());

        MvcResult signUp = post("/activitySignUp/add", Collections.singletonMap("activityId", activityId),
                sessionFor(student));
        JsonNode signUpNode = json(signUp);
        Assertions.assertEquals(0, signUpNode.path("code").asInt(), "user 报名应成功");
        long signUpId = signUpNode.path("data").asLong();
        createdSignUpIds.add(signUpId);
        Assertions.assertEquals(Integer.valueOf(0), activitySignUpService.getById(signUpId).getStatus(),
                "needAudit=1 报名进入待审核");

        assertForbidden(post("/activitySignUp/audit", auditBody(signUpId, true), sessionFor(student)));

        MvcResult hostAudit = post("/activitySignUp/audit", auditBody(signUpId, true), sessionFor(host1));
        Assertions.assertEquals(0, json(hostAudit).path("code").asInt(), "host 审核本人活动报名应成功");
        Assertions.assertEquals(Integer.valueOf(1), activitySignUpService.getById(signUpId).getStatus());
    }

    /**
     * T-RBAC-A10：host 访问用户管理 → 403；admin → code=0
     */
    @Test
    void a10_userManageHostForbiddenAdminAllowed() throws Exception {
        assertForbidden(post("/user/list/page/vo", pageBody(10), sessionFor(host1)));
        MvcResult adminList = post("/user/list/page/vo", pageBody(10), sessionFor(admin));
        Assertions.assertEquals(0, json(adminList).path("code").asInt(), "admin 访问用户管理应成功");
    }

    /**
     * T-RBAC-A11：host 访问学分发放/签到管理进入业务层（非 403）；user 调用 → 403
     */
    @Test
    void a11_hostCreditAndCheckInEnterBusinessUserForbidden() throws Exception {
        long activityId = createActivity(host1, "A11");
        MockHttpSession hostSession = sessionFor(host1);
        MockHttpSession studentSession = sessionFor(student);

        MvcResult grant = post("/studentCredit/grant",
                Collections.singletonMap("activityId", activityId), hostSession);
        Assertions.assertEquals(200, grant.getResponse().getStatus(), "host 发放学分应进入业务层");
        Assertions.assertNotEquals(40300, json(grant).path("code").asInt());

        MvcResult code = get("/activityCheckIn/code?activityId=" + activityId, hostSession);
        Assertions.assertEquals(200, code.getResponse().getStatus(), "host 获取签到码应进入业务层");

        MvcResult manual = post("/activityCheckIn/manual",
                manualCheckInBody(activityId, student.getId()), hostSession);
        Assertions.assertEquals(200, manual.getResponse().getStatus(), "host 补签应进入业务层");

        assertForbidden(post("/studentCredit/grant",
                Collections.singletonMap("activityId", activityId), studentSession));
        assertForbidden(get("/activityCheckIn/code?activityId=" + activityId, studentSession));
        assertForbidden(post("/activityCheckIn/manual",
                manualCheckInBody(activityId, student.getId()), studentSession));
    }

    /**
     * T-RBAC-A12：host 可访问「我发起的活动」与统计；user 访问 → 403
     */
    @Test
    void a12_hostMyActivityAndStatisticsUserForbidden() throws Exception {
        long activityId = createActivity(host1, "A12");

        MvcResult myList = post("/activity/my/list/page/vo", pageBody(20), sessionFor(host1));
        JsonNode myNode = json(myList);
        Assertions.assertEquals(0, myNode.path("code").asInt(), "host 应可查看我发起的活动");
        Assertions.assertTrue(containsRecordId(myNode, activityId), "我的活动应包含本人发布的活动");

        MvcResult statistics = get("/activity/statistics?id=" + activityId, sessionFor(host1));
        Assertions.assertEquals(0, json(statistics).path("code").asInt(), "host 应可查看本人活动统计");

        assertForbidden(post("/activity/my/list/page/vo", pageBody(20), sessionFor(student)));
        assertForbidden(get("/activity/statistics?id=" + activityId, sessionFor(student)));
    }

    /**
     * T-RBAC-A13：host 访问管理端专属端点（学分管理/通知群发/看板/日志/活动管理/分类/重算）→ 403
     */
    @Test
    void a13_hostForbiddenOnAdminOnlyEndpoints() throws Exception {
        MockHttpSession hostSession = sessionFor(host1);
        assertForbidden(post("/studentCredit/list/page/vo", pageBody(10), hostSession));
        assertForbidden(post("/studentCredit/export", pageBody(10), hostSession));
        assertForbidden(post("/notification/send", Collections.emptyMap(), hostSession));
        assertForbidden(get("/dashboard/overview", hostSession));
        assertForbidden(post("/operationLog/list/page", pageBody(10), hostSession));
        assertForbidden(post("/activity/admin/list/page", pageBody(10), hostSession));
        assertForbidden(post("/activityCategory/add", Collections.emptyMap(), hostSession));
        assertForbidden(post("/activity/recount", idBody(1L), hostSession));
    }

    /**
     * T-RBAC-A14：admin 全权限冒烟（用户管理/看板/日志/管理端活动列表）
     */
    @Test
    void a14_adminSmokeOnManageEndpoints() throws Exception {
        MockHttpSession adminSession = sessionFor(admin);
        Assertions.assertEquals(0, json(post("/user/list/page/vo", pageBody(10), adminSession)).path("code").asInt());
        Assertions.assertEquals(0, json(get("/dashboard/overview", adminSession)).path("code").asInt());
        Assertions.assertEquals(0, json(post("/operationLog/list/page", pageBody(10), adminSession)).path("code").asInt());
        Assertions.assertEquals(0, json(post("/activity/admin/list/page", pageBody(10), adminSession)).path("code").asInt());
    }

    // endregion

    // region 辅助方法

    private User createFixtureUser(String suffix, String role) {
        User user = new User();
        user.setUserAccount("rbac_" + suffix + "_" + System.nanoTime());
        user.setUserPassword("rbac-fixture-password");
        user.setUserName("rbac权限" + suffix);
        user.setStudentNo("RBAC-" + suffix + "-" + System.nanoTime());
        user.setUserCollege("rbac测试学院");
        user.setUserPhone("13800000001");
        user.setUserRole(role);
        userService.save(user);
        createdUserIds.add(user.getId());
        return user;
    }

    private ActivityAddRequest baseActivity(String tag) {
        Date now = new Date();
        ActivityAddRequest request = new ActivityAddRequest();
        request.setActivityTitle("RBAC-" + tag + "-" + System.nanoTime());
        request.setActivityDesc("RBAC 权限测试活动介绍");
        request.setCategoryId(categoryId);
        request.setLocation("RBAC 测试地点");
        request.setMaxParticipants(50);
        request.setNeedAudit(0);
        request.setCredit(new BigDecimal("1.00"));
        request.setActivityAttr("A");
        request.setOrganizerPhone("13800000001");
        request.setOrganizerStudentNo("RBAC-ORG-001");
        request.setOrganizerUnit("rbac测试学院");
        request.setTargetGrade("2026级");
        request.setTargetObject("全体学生");
        request.setTargetGroup("在校学生");
        request.setIsClubActivity(0);
        request.setSchoolYear("2026-2027");
        request.setSemester("第一学期");
        request.setStudyHours(BigDecimal.ZERO);
        request.setSignUpStartTime(new Date(now.getTime() - 24L * 3600_000L));
        request.setSignUpEndTime(new Date(now.getTime() + 24L * 3600_000L));
        request.setStartTime(new Date(now.getTime() + 48L * 3600_000L));
        request.setEndTime(new Date(now.getTime() + 72L * 3600_000L));
        return request;
    }

    /**
     * 以 host 身份通过接口创建活动（MockMvc 走中间件），返回活动 id 并登记清理
     */
    private long createActivity(User host, String tag) throws Exception {
        return createActivity(host, baseActivity(tag));
    }

    private long createActivity(User host, ActivityAddRequest request) throws Exception {
        MvcResult result = post("/activity/add", request, sessionFor(host));
        JsonNode node = json(result);
        Assertions.assertEquals(0, node.path("code").asInt(), "夹具活动创建应成功：" + node.toString());
        long id = node.path("data").asLong();
        createdActivityIds.add(id);
        return id;
    }

    private MockHttpSession sessionFor(User user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(UserConstant.USER_LOGIN_STATE, user);
        return session;
    }

    private MvcResult post(String path, Object body, MockHttpSession session) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body == null ? Collections.emptyMap() : body));
        if (session != null) {
            builder.session(session);
        }
        return mockMvc.perform(builder).andReturn();
    }

    private MvcResult get(String path, MockHttpSession session) throws Exception {
        MockHttpServletRequestBuilder builder = MockMvcRequestBuilders.get(path);
        if (session != null) {
            builder.session(session);
        }
        return mockMvc.perform(builder).andReturn();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private void assertForbidden(MvcResult result) throws Exception {
        Assertions.assertEquals(403, result.getResponse().getStatus(), "应返回 HTTP 403");
        JsonNode node = json(result);
        Assertions.assertEquals(40300, node.path("code").asInt(), "业务码应为 40300");
    }

    private void assertBizCode(MvcResult result, int expectedCode) throws Exception {
        Assertions.assertEquals(200, result.getResponse().getStatus(),
                "业务错误应保持 HTTP 200，实际 code=" + expectedCode);
        JsonNode node = json(result);
        Assertions.assertEquals(expectedCode, node.path("code").asInt(),
                "业务码应为 " + expectedCode + "，实际响应=" + node.toString());
    }

    private boolean containsRecordId(JsonNode pageNode, long id) {
        JsonNode records = pageNode.path("data").path("records");
        if (!records.isArray()) {
            return false;
        }
        for (JsonNode record : records) {
            if (record.path("id").asLong() == id) {
                return true;
            }
        }
        return false;
    }

    private java.util.Map<String, Object> queryBody(String keyword) {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("current", 1);
        body.put("pageSize", 20);
        body.put("keyword", keyword);
        return body;
    }

    private java.util.Map<String, Object> pageBody(int pageSize) {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("current", 1);
        body.put("pageSize", pageSize);
        return body;
    }

    private java.util.Map<String, Object> idBody(Long id) {
        return Collections.singletonMap("id", id);
    }

    private java.util.Map<String, Object> auditBody(Long id, boolean approved) {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("id", id);
        body.put("approved", approved);
        return body;
    }

    private java.util.Map<String, Object> shelfBody(Long id, boolean onShelf) {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("id", id);
        body.put("onShelf", onShelf);
        return body;
    }

    private java.util.Map<String, Object> manualCheckInBody(Long activityId, Long userId) {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("activityId", activityId);
        body.put("userId", userId);
        return body;
    }

    // endregion
}
