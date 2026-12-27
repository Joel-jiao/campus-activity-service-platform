package com.yupi.springbootinit.aop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.method.HandlerMethod;

import javax.annotation.Resource;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 全局角色权限中间件策略矩阵测试（G-RBAC-3）
 * <p>
 * T-RBAC-M01～M10：PUBLIC 匿名放行、受保护匿名 200/40100、非法角色 403/40300、
 * ban 四档矩阵、user/host/admin 越级与放行、OPTIONS 放行、未登记路径 fail-closed。
 * 夹具用户前缀 rbacm_ + 时间戳，@AfterEach 逻辑删除。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class RoleAccessInterceptorTest {

    @Resource
    private RoleAccessInterceptor roleAccessInterceptor;

    @Resource
    private UserService userService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void tearDown() {
        for (Long userId : createdUserIds) {
            userService.removeById(userId);
        }
        createdUserIds.clear();
    }

    /**
     * T-RBAC-M01：PUBLIC 端点匿名放行（不查登录态）
     */
    @Test
    void m01_publicEndpointAllowsAnonymous() throws Exception {
        MockHttpServletRequest request = buildRequest("GET", "/activity/get/vo");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Assertions.assertTrue(roleAccessInterceptor.preHandle(request, response, dummyHandler()));
    }

    /**
     * T-RBAC-M02：受保护端点匿名 → HTTP 200 + body code=40100
     */
    @Test
    void m02_protectedEndpointAnonymousReturns40100() throws Exception {
        MockHttpServletRequest request = buildRequest("POST", "/user/list/page/vo");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Assertions.assertFalse(roleAccessInterceptor.preHandle(request, response, dummyHandler()));
        Assertions.assertEquals(200, response.getStatus());
        Assertions.assertEquals(40100, readCode(response));
    }

    /**
     * T-RBAC-M03：库中非法角色（guest）→ HTTP 403 + code=40300
     */
    @Test
    void m03_illegalRoleInDbReturns403() throws Exception {
        User guest = createFixtureUser("guest");
        MockHttpServletRequest request = buildRequest("POST", "/user/list/page/vo", guest);
        MockHttpServletResponse response = new MockHttpServletResponse();
        Assertions.assertFalse(roleAccessInterceptor.preHandle(request, response, dummyHandler()));
        Assertions.assertEquals(403, response.getStatus());
        Assertions.assertEquals(40300, readCode(response));
    }

    /**
     * T-RBAC-M04：ban 角色仅放行 BASIC（logout），LOGIN/HOST/ADMIN 均 403/40300
     */
    @Test
    void m04_banOnlyAllowedOnBasicPolicy() throws Exception {
        User banned = createFixtureUser("ban");
        Assertions.assertFalse(preHandle("POST", "/activitySignUp/add", banned, 403));
        Assertions.assertFalse(preHandle("POST", "/activity/add", banned, 403));
        Assertions.assertFalse(preHandle("POST", "/user/list/page/vo", banned, 403));
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("POST", "/user/logout", banned), new MockHttpServletResponse(), dummyHandler()),
                "ban 允许访问 BASIC 策略 /user/logout");
    }

    /**
     * T-RBAC-M05：user 访问 HOST/ADMIN 策略 → 403/40300
     */
    @Test
    void m05_userForbiddenOnHostAndAdmin() throws Exception {
        User user = createFixtureUser("user");
        Assertions.assertFalse(preHandle("POST", "/activity/add", user, 403));
        Assertions.assertFalse(preHandle("POST", "/activity/shelf", user, 403));
        Assertions.assertFalse(preHandle("POST", "/user/list/page/vo", user, 403));
    }

    /**
     * T-RBAC-M06：host 访问 HOST 放行、ADMIN 拒绝
     */
    @Test
    void m06_hostAllowedOnHostForbiddenOnAdmin() throws Exception {
        User host = createFixtureUser("host");
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("POST", "/activity/add", host), new MockHttpServletResponse(), dummyHandler()));
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("GET", "/activity/statistics", host), new MockHttpServletResponse(), dummyHandler()));
        Assertions.assertFalse(preHandle("POST", "/user/list/page/vo", host, 403));
        Assertions.assertFalse(preHandle("POST", "/activity/audit", host, 403));
    }

    /**
     * T-RBAC-M07：admin 访问 ADMIN 策略放行
     */
    @Test
    void m07_adminAllowedOnAdminPolicy() throws Exception {
        User admin = createFixtureUser("admin");
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("POST", "/user/list/page/vo", admin), new MockHttpServletResponse(), dummyHandler()));
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("POST", "/activity/audit", admin), new MockHttpServletResponse(), dummyHandler()));
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("GET", "/dashboard/overview", admin), new MockHttpServletResponse(), dummyHandler()));
    }

    /**
     * T-RBAC-M08：user 访问 LOGIN 策略放行
     */
    @Test
    void m08_userAllowedOnLoginPolicy() throws Exception {
        User user = createFixtureUser("user");
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("POST", "/activitySignUp/add", user), new MockHttpServletResponse(), dummyHandler()));
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("GET", "/user/get/login", user), new MockHttpServletResponse(), dummyHandler()));
        Assertions.assertTrue(roleAccessInterceptor.preHandle(
                buildRequest("POST", "/notification/list/page/vo", user), new MockHttpServletResponse(), dummyHandler()));
    }

    /**
     * T-RBAC-M09：OPTIONS 预检请求放行（匿名）
     */
    @Test
    void m09_optionsRequestAllowed() throws Exception {
        MockHttpServletRequest request = buildRequest("OPTIONS", "/user/list/page/vo");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Assertions.assertTrue(roleAccessInterceptor.preHandle(request, response, dummyHandler()));
    }

    /**
     * T-RBAC-M10：未登记路径 fail-closed → 403/40300（即使 admin 已登录）
     */
    @Test
    void m10_unregisteredPathFailClosed() throws Exception {
        User admin = createFixtureUser("admin");
        Assertions.assertFalse(preHandle("POST", "/rbac/not/registered", admin, 403));
        Assertions.assertFalse(preHandle("GET", "/user/login", admin, 403), "方法不匹配同样 fail-closed");
    }

    // region 辅助方法

    private boolean preHandle(String method, String path, User user, int expectedStatus) throws Exception {
        MockHttpServletRequest request = buildRequest(method, path, user);
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean passed = roleAccessInterceptor.preHandle(request, response, dummyHandler());
        Assertions.assertFalse(passed, "预期被拦截：" + method + " " + path);
        Assertions.assertEquals(expectedStatus, response.getStatus(),
                "HTTP 状态不符：" + method + " " + path);
        Assertions.assertEquals(40300, readCode(response), "业务码应为 40300：" + method + " " + path);
        return passed;
    }

    private MockHttpServletRequest buildRequest(String method, String path) {
        return buildRequest(method, path, null);
    }

    private MockHttpServletRequest buildRequest(String method, String path, User sessionUser) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        if (sessionUser != null) {
            MockHttpSession session = new MockHttpSession();
            session.setAttribute(UserConstant.USER_LOGIN_STATE, sessionUser);
            request.setSession(session);
        }
        return request;
    }

    private HandlerMethod dummyHandler() throws NoSuchMethodException {
        return new HandlerMethod(new Object(), Object.class.getMethod("toString"));
    }

    private int readCode(MockHttpServletResponse response) throws Exception {
        JsonNode node = objectMapper.readTree(response.getContentAsString(StandardCharsets.UTF_8));
        return node.path("code").asInt();
    }

    private User createFixtureUser(String role) {
        User user = new User();
        user.setUserAccount("rbacm_" + role + "_" + System.nanoTime());
        user.setUserPassword("rbac-fixture-password");
        user.setUserName("rbac中间件" + role);
        user.setUserRole(role);
        userService.save(user);
        createdUserIds.add(user.getId());
        return user;
    }

    // endregion
}
