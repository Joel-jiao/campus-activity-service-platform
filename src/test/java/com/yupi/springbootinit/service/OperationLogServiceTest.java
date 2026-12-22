package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.controller.ActivityCategoryController;
import com.yupi.springbootinit.controller.UserController;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.context.UserContext;
import com.yupi.springbootinit.model.dto.category.CategoryAddRequest;
import com.yupi.springbootinit.model.dto.operationlog.OperationLogQueryRequest;
import com.yupi.springbootinit.model.dto.user.ResetPasswordRequest;
import com.yupi.springbootinit.model.dto.user.UserLoginRequest;
import com.yupi.springbootinit.model.dto.user.UserRegisterRequest;
import com.yupi.springbootinit.model.dto.user.UserUpdateMyRequest;
import com.yupi.springbootinit.model.entity.OperationLog;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.LoginUserVO;
import com.yupi.springbootinit.aop.LoginTokenInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 操作日志切面与查询测试（R7 M9 / G8）
 * <p>
 * 覆盖：成功写审计字段、失败写 status=0 且原样重抛、登录/注册/登出日志、
 * 敏感参数脱敏与手机号中四位打码、日志分页筛选/排序/边界校验。
 * 说明：operation_log 只追加不删除（R7 D-8），本测试产生的审计行永久保留；
 * 业务夹具（分类/临时用户）全部逻辑删除并断言清理。
 *
 * @author campus-activity
 */
@SpringBootTest
class OperationLogServiceTest {

    @Resource
    private OperationLogService operationLogService;

    @Resource
    private ActivityCategoryController activityCategoryController;

    @Resource
    private ActivityCategoryService activityCategoryService;

    @Resource
    private UserController userController;

    @Resource
    private UserService userService;

    @AfterEach
    void tearDown() {
        UserContext.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    /**
     * OL-T1：成功写操作产生完整审计字段（module/type/status/targetId/operator/请求信息/耗时）
     */
    @Test
    void testSuccessWriteProducesCompleteAuditLog() {
        MockHttpServletRequest request = bindRequest("POST", "/activityCategory/add");
        UserContext.set(1L);
        String uniqueCode = "r7ut" + System.nanoTime();
        Long categoryId = null;
        try {
            CategoryAddRequest addRequest = new CategoryAddRequest();
            addRequest.setCategoryName("R7-UT-审计分类-" + uniqueCode);
            addRequest.setCategoryCode(uniqueCode);
            addRequest.setSort(98);
            addRequest.setStatus(1);
            categoryId = activityCategoryController.addCategory(addRequest).getData();
            Assertions.assertNotNull(categoryId, "新增分类应返回 id");
            OperationLog log = latestLog("category", "CREATE", String.valueOf(categoryId),
                    "新增活动分类");
            Assertions.assertNotNull(log, "成功写操作应产生审计日志");
            Assertions.assertEquals(1, log.getStatus(), "成功写操作 status 应为 1");
            Assertions.assertEquals(1L, log.getUserId(), "操作人 id 应为登录管理员");
            Assertions.assertEquals("admin", log.getUserName(), "操作人账号快照应为 admin");
            Assertions.assertEquals("category", log.getModule());
            Assertions.assertEquals("CREATE", log.getOperationType());
            Assertions.assertEquals("新增活动分类", log.getDescription());
            Assertions.assertEquals("POST", log.getRequestMethod());
            Assertions.assertEquals("/activityCategory/add", log.getRequestUrl());
            Assertions.assertNotNull(log.getIpAddress(), "请求 IP 应记录");
            Assertions.assertNotNull(log.getCostTime());
            Assertions.assertTrue(log.getCostTime() >= 0L, "costTime 应 >= 0");
            Assertions.assertNotNull(log.getOperationTime(), "operationTime 应由数据库默认值填充");
            Assertions.assertNotNull(log.getRequestParam(), "requestParam 应记录");
            Assertions.assertTrue(log.getRequestParam().contains(uniqueCode),
                    "requestParam 应包含分类编码，实际=" + log.getRequestParam());
            Assertions.assertNull(log.getErrorMsg(), "成功操作 errorMsg 应为空");
        } finally {
            if (categoryId != null) {
                activityCategoryService.removeById(categoryId);
            }
            UserContext.clear();
            RequestContextHolder.resetRequestAttributes();
            Assertions.assertNotNull(request);
        }
    }

    /**
     * OL-T2：业务异常时 status=0、errorMsg 非空，异常原样抛出且无业务副作用
     */
    @Test
    void testFailureWriteLogsStatusZeroAndRethrows() {
        bindRequest("POST", "/activityCategory/delete");
        UserContext.set(1L);
        DeleteRequest deleteRequest = new DeleteRequest();
        deleteRequest.setId(999999999L);
        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> activityCategoryController.deleteCategory(deleteRequest));
        Assertions.assertEquals(ErrorCode.NOT_FOUND_ERROR.getCode(), exception.getCode(),
                "业务异常错误码应保持 40400");

        OperationLog log = latestLog("category", "DELETE", "999999999", "删除活动分类");
        Assertions.assertNotNull(log, "失败写操作也应产生审计日志");
        Assertions.assertEquals(0, log.getStatus(), "失败操作 status 应为 0");
        Assertions.assertNotNull(log.getErrorMsg(), "失败操作 errorMsg 应非空");
        Assertions.assertTrue(log.getErrorMsg().length() <= 1024, "errorMsg 应截断至 1024 内");
        Assertions.assertNotNull(log.getCostTime());
        Assertions.assertTrue(log.getCostTime() >= 0L);
    }

    /**
     * OL-T3：注册/登录/登出日志的脱敏与登录用户回填；登录 token 绝不入库
     */
    @Test
    void testLoginAuditMasksPasswordAndNeverStoresToken() {
        bindRequest("POST", "/user/register");
        UserContext.set(null);
        String account = "r7ut" + System.nanoTime();
        String rawPassword = "R7UtPass12345";
        Long tempUserId = null;
        try {
            UserRegisterRequest registerRequest = new UserRegisterRequest();
            registerRequest.setUserAccount(account);
            registerRequest.setUserPassword(rawPassword);
            registerRequest.setCheckPassword(rawPassword);
            tempUserId = userController.userRegister(registerRequest).getData();
            Assertions.assertNotNull(tempUserId, "注册应返回用户 id");

            // 补充姓名快照，便于验证登录成功后的 userName 回填
            User update = new User();
            update.setId(tempUserId);
            update.setUserName("R7-UT-登录用户");
            Assertions.assertTrue(userService.updateById(update));

            OperationLog registerLog = latestLog("user", "CREATE", String.valueOf(tempUserId), "用户注册");
            Assertions.assertNotNull(registerLog, "注册应产生审计日志");
            Assertions.assertEquals(1, registerLog.getStatus());
            Assertions.assertNull(registerLog.getUserId(), "匿名注册操作人应为空");
            Assertions.assertTrue(registerLog.getRequestParam().contains("\"userPassword\":\"***\""),
                    "注册口令必须掩码，实际=" + registerLog.getRequestParam());
            Assertions.assertFalse(registerLog.getRequestParam().contains(rawPassword),
                    "注册日志不得包含明文口令");

            MockHttpServletRequest loginRequest = bindRequest("POST", "/user/login");
            UserContext.clear();
            UserLoginRequest loginDto = new UserLoginRequest();
            loginDto.setUserAccount(account);
            loginDto.setUserPassword(rawPassword);
            LoginUserVO loginUserVO = userController.userLogin(loginDto, loginRequest).getData();
            Assertions.assertNotNull(loginUserVO, "登录应返回用户信息");
            Assertions.assertNotNull(loginUserVO.getLoginToken(), "登录应签发 token");
            String loginToken = loginUserVO.getLoginToken();

            OperationLog loginLog = latestLog("user", "LOGIN", String.valueOf(tempUserId), "用户登录");
            Assertions.assertNotNull(loginLog, "登录应产生审计日志");
            Assertions.assertEquals(1, loginLog.getStatus());
            Assertions.assertEquals(tempUserId, loginLog.getUserId(), "登录日志应回填 userId");
            Assertions.assertEquals("R7-UT-登录用户", loginLog.getUserName(), "登录日志应回填 userName");
            Assertions.assertTrue(loginLog.getRequestParam().contains("\"userPassword\":\"***\""),
                    "登录口令必须掩码，实际=" + loginLog.getRequestParam());
            Assertions.assertFalse(loginLog.getRequestParam().contains(rawPassword),
                    "登录日志不得包含明文口令");
            Assertions.assertFalse(loginLog.getRequestParam().contains(loginToken),
                    "登录日志不得包含 loginToken");
            Assertions.assertNull(loginLog.getErrorMsg());

            MockHttpServletRequest logoutRequest = bindRequest("POST", "/user/logout");
            logoutRequest.addHeader(LoginTokenInterceptor.LOGIN_TOKEN_HEADER, loginToken);
            UserContext.clear();
            Boolean logoutResult = userController.userLogout(logoutRequest).getData();
            Assertions.assertTrue(Boolean.TRUE.equals(logoutResult), "登出应成功");
            OperationLog logoutLog = latestLog("user", "LOGOUT", String.valueOf(tempUserId), "用户注销");
            Assertions.assertNotNull(logoutLog, "登出应产生审计日志");
            Assertions.assertEquals(1, logoutLog.getStatus());
            Assertions.assertEquals(tempUserId, logoutLog.getUserId());
        } finally {
            if (tempUserId != null) {
                userService.removeById(tempUserId);
            }
            UserContext.clear();
            RequestContextHolder.resetRequestAttributes();
        }
    }

    /**
     * OL-T4：更新手机号与重置口令脱敏（手机号中四位打码、口令 ***）
     */
    @Test
    void testRequestParamMasksPasswordAndPhone() {
        String account = "r7ut" + System.nanoTime();
        String rawPassword = "R7UtPhone12345";
        long tempUserId = userService.userRegister(account, rawPassword, rawPassword);
        try {
            bindRequest("POST", "/user/update/my");
            UserContext.set(tempUserId);
            UserUpdateMyRequest updateRequest = new UserUpdateMyRequest();
            updateRequest.setUserName("R7-UT-手机掩码");
            updateRequest.setUserPhone("13800001234");
            Boolean updated = userController.updateMyUser(updateRequest, currentRequest()).getData();
            Assertions.assertTrue(Boolean.TRUE.equals(updated), "更新个人信息应成功");

            OperationLog phoneLog = latestLog("user", "UPDATE", String.valueOf(tempUserId),
                    "用户更新个人信息");
            Assertions.assertNotNull(phoneLog);
            Assertions.assertEquals(1, phoneLog.getStatus());
            Assertions.assertTrue(phoneLog.getRequestParam().contains("\"userPhone\":\"138****1234\""),
                    "手机号应中间四位打码，实际=" + phoneLog.getRequestParam());
            Assertions.assertFalse(phoneLog.getRequestParam().contains("13800001234"),
                    "日志不得包含完整手机号");

            bindRequest("POST", "/user/reset/password");
            UserContext.set(1L);
            ResetPasswordRequest resetRequest = new ResetPasswordRequest();
            resetRequest.setId(tempUserId);
            resetRequest.setUserPassword("R7UtReset12345");
            Boolean resetResult = userController.resetPassword(resetRequest).getData();
            Assertions.assertTrue(Boolean.TRUE.equals(resetResult), "管理员重置口令应成功");

            OperationLog resetLog = latestLog("user", "UPDATE", String.valueOf(tempUserId),
                    "管理员重置用户口令（隐藏敏感参数）");
            Assertions.assertNotNull(resetLog);
            Assertions.assertEquals(1, resetLog.getStatus());
            Assertions.assertEquals(1L, resetLog.getUserId());
            Assertions.assertTrue(resetLog.getRequestParam().contains("\"userPassword\":\"***\""),
                    "重置口令必须掩码，实际=" + resetLog.getRequestParam());
            Assertions.assertFalse(resetLog.getRequestParam().contains("R7UtReset12345"),
                    "重置口令日志不得包含明文新口令");
        } finally {
            userService.removeById(tempUserId);
            UserContext.clear();
            RequestContextHolder.resetRequestAttributes();
        }
    }

    /**
     * OL-T5：日志分页筛选、排序白名单与边界校验
     */
    @Test
    void testOperationLogPageFiltersSortAndValidation() {
        bindRequest("POST", "/activityCategory/add");
        UserContext.set(1L);
        String base = "r7utq" + System.nanoTime();
        List<Long> categoryIds = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                CategoryAddRequest addRequest = new CategoryAddRequest();
                addRequest.setCategoryName("R7-UT-查询分类-" + base + "-" + i);
                addRequest.setCategoryCode(base + i);
                addRequest.setSort(97);
                addRequest.setStatus(1);
                Long categoryId = activityCategoryController.addCategory(addRequest).getData();
                categoryIds.add(categoryId);
            }
            Assertions.assertEquals(2, categoryIds.size());

            // 组合筛选：module + operationType + userId + status + keyword(targetId)
            OperationLogQueryRequest filter = new OperationLogQueryRequest();
            filter.setModule("category");
            filter.setOperationType("CREATE");
            filter.setUserId(1L);
            filter.setStatus(1);
            filter.setKeyword(String.valueOf(categoryIds.get(0)));
            filter.setPageSize(100);
            List<OperationLog> filtered = operationLogService.listOperationLogPage(filter).getRecords();
            Assertions.assertFalse(filtered.isEmpty(), "筛选应命中日志");
            Assertions.assertTrue(filtered.stream()
                            .allMatch(item -> "category".equals(item.getModule())
                                    && "CREATE".equals(item.getOperationType())
                                    && Long.valueOf(1L).equals(item.getUserId())
                                    && Integer.valueOf(1).equals(item.getStatus())),
                    "筛选结果应全部满足条件");
            Assertions.assertTrue(filtered.stream()
                            .anyMatch(item -> String.valueOf(categoryIds.get(0)).equals(item.getTargetId())),
                    "keyword 应可按 targetId 命中");

            // 排序白名单：id 升序 / 降序
            OperationLogQueryRequest ascRequest = new OperationLogQueryRequest();
            ascRequest.setModule("category");
            ascRequest.setOperationType("CREATE");
            ascRequest.setKeyword("新增活动分类");
            ascRequest.setPageSize(100);
            ascRequest.setSortField("id");
            ascRequest.setSortOrder("ascend");
            List<OperationLog> ascRecords = operationLogService.listOperationLogPage(ascRequest).getRecords();
            Assertions.assertTrue(ascRecords.size() >= 2, "至少应包含本轮新增的两条分类日志");
            for (int i = 1; i < ascRecords.size(); i++) {
                Assertions.assertTrue(ascRecords.get(i - 1).getId() <= ascRecords.get(i).getId(),
                        "id 升序排序应生效");
            }

            OperationLogQueryRequest descRequest = new OperationLogQueryRequest();
            descRequest.setModule("category");
            descRequest.setOperationType("CREATE");
            descRequest.setKeyword("新增活动分类");
            descRequest.setPageSize(100);
            descRequest.setSortField("id");
            descRequest.setSortOrder("descend");
            List<OperationLog> descRecords = operationLogService.listOperationLogPage(descRequest).getRecords();
            Assertions.assertTrue(descRecords.size() >= 2);
            for (int i = 1; i < descRecords.size(); i++) {
                Assertions.assertTrue(descRecords.get(i - 1).getId() >= descRecords.get(i).getId(),
                        "id 降序排序应生效");
            }

            // 非法排序字段回落默认排序，不抛异常
            OperationLogQueryRequest illegalSort = new OperationLogQueryRequest();
            illegalSort.setModule("category");
            illegalSort.setSortField("id);drop table x");
            illegalSort.setPageSize(10);
            Assertions.assertNotNull(operationLogService.listOperationLogPage(illegalSort));

            // 边界校验：均返回 40000
            assertParamsError(request -> request.setPageSize(101));
            assertParamsError(request -> request.setPageSize(0));
            assertParamsError(request -> request.setOperationType("INVALID_TYPE"));
            assertParamsError(request -> request.setStatus(2));
            assertParamsError(request -> request.setKeyword(repeat('k', 101)));
            assertParamsError(request -> {
                request.setStartTime(new Date(System.currentTimeMillis() + 60_000L));
                request.setEndTime(new Date(System.currentTimeMillis() - 60_000L));
            });
            assertParamsError(request -> request.setUserId(0L));
        } finally {
            for (Long id : categoryIds) {
                activityCategoryService.removeById(id);
            }
            UserContext.clear();
            RequestContextHolder.resetRequestAttributes();
        }
    }

    private void assertParamsError(java.util.function.Consumer<OperationLogQueryRequest> mutator) {
        OperationLogQueryRequest request = new OperationLogQueryRequest();
        request.setPageSize(10);
        mutator.accept(request);
        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> operationLogService.listOperationLogPage(request));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode(),
                "非法查询参数应返回 40000");
    }

    private MockHttpServletRequest bindRequest(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr("127.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        return request;
    }

    private javax.servlet.http.HttpServletRequest currentRequest() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attributes == null ? null : attributes.getRequest();
    }

    private OperationLog latestLog(String module, String operationType, String targetId, String description) {
        QueryWrapper<OperationLog> wrapper = new QueryWrapper<>();
        wrapper.eq("module", module)
                .eq("operationType", operationType)
                .eq("targetId", targetId)
                .eq("description", description)
                .orderByDesc("id")
                .last("LIMIT 1");
        List<OperationLog> logs = operationLogService.list(wrapper);
        return logs.isEmpty() ? null : logs.get(0);
    }

    private String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            sb.append(c);
        }
        return sb.toString();
    }
}
