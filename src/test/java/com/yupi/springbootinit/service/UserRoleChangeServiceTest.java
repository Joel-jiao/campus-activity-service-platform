package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.controller.UserController;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.user.UserAddRequest;
import com.yupi.springbootinit.model.dto.user.UserBanRequest;
import com.yupi.springbootinit.model.dto.user.UserUpdateRequest;
import com.yupi.springbootinit.model.entity.OperationLog;
import com.yupi.springbootinit.model.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 用户角色白名单与角色变更审计日志测试（G-RBAC-1 / G-RBAC-5）
 * <p>
 * U01～U05：/user/add、/user/update 与 updateUserRole 的四值白名单校验；
 * L01～L06：角色变更写 operation_log 四要素（操作人/操作时间/原角色/目标角色）、
 * 无变化 no-op、改自己与改 id=1 护栏、/user/ban 封禁解封写日志、同事务回滚一致性。
 * 夹具用户前缀 rbac_ + 时间戳，@AfterEach 逻辑删除；operation_log 只追加不删除。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest(properties = "casp.checkin.absent-job-cron=0 0 3 1 1 *")
class UserRoleChangeServiceTest {

    @Resource
    private UserController userController;

    @Resource
    private UserService userService;

    @Resource
    private OperationLogService operationLogService;

    @Resource
    private PlatformTransactionManager transactionManager;

    private User admin;

    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        admin = userService.getById(1L);
        Assertions.assertNotNull(admin, "种子管理员 id=1 必须存在");
    }

    @AfterEach
    void tearDown() {
        for (Long userId : createdUserIds) {
            userService.removeById(userId);
            Assertions.assertNull(userService.getById(userId), "夹具用户应已逻辑删除，id=" + userId);
        }
        createdUserIds.clear();
    }

    // region U01～U05 白名单

    /**
     * T-RBAC-U01：/user/add 合法四值（user/host/admin/ban）均可创建并落库
     */
    @Test
    void u01_addUserAcceptsFourValidRoles() {
        for (String role : Arrays.asList("user", "host", "admin", "ban")) {
            String account = "rbac_add_" + role + "_" + System.nanoTime();
            UserAddRequest request = new UserAddRequest();
            request.setUserAccount(account);
            request.setUserName("rbac新增" + role);
            request.setUserRole(role);
            Long id = userController.addUser(request, adminRequest()).getData();
            Assertions.assertNotNull(id);
            createdUserIds.add(id);
            Assertions.assertEquals(role, userService.getById(id).getUserRole(), "角色应落库为 " + role);
        }
    }

    /**
     * T-RBAC-U02：/user/add 非法角色（guest/空串/ADMIN）→ 40000 且零写入
     */
    @Test
    void u02_addUserRejectsIllegalRolesWithZeroWrite() {
        for (String illegal : Arrays.asList("guest", "", "ADMIN", "HOST", " user")) {
            String account = "rbac_bad_" + System.nanoTime();
            UserAddRequest request = new UserAddRequest();
            request.setUserAccount(account);
            request.setUserName("rbac非法角色");
            request.setUserRole(illegal);
            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> userController.addUser(request, adminRequest()));
            Assertions.assertEquals(40000, exception.getCode());
            Assertions.assertTrue(exception.getMessage().contains("非法角色"), "文案应提示非法角色");
            long count = userService.count(new QueryWrapper<User>().eq("userAccount", account));
            Assertions.assertEquals(0L, count, "非法角色不得写入用户表");
        }
    }

    /**
     * T-RBAC-U03：/user/add 角色为 null → 默认 user
     */
    @Test
    void u03_addUserNullRoleDefaultsToUser() {
        String account = "rbac_null_" + System.nanoTime();
        UserAddRequest request = new UserAddRequest();
        request.setUserAccount(account);
        request.setUserName("rbac默认角色");
        Long id = userController.addUser(request, adminRequest()).getData();
        createdUserIds.add(id);
        Assertions.assertEquals("user", userService.getById(id).getUserRole());
    }

    /**
     * T-RBAC-U04：/user/update 携带非法角色 → 40000，库中角色不变
     */
    @Test
    void u04_updateUserIllegalRoleRejected() {
        User target = createFixtureUser("user");
        for (String illegal : Arrays.asList("guest", "", "ADMIN")) {
            UserUpdateRequest request = new UserUpdateRequest();
            request.setId(target.getId());
            request.setUserRole(illegal);
            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> userController.updateUser(request, adminRequest()));
            Assertions.assertEquals(40000, exception.getCode());
            Assertions.assertEquals("user", userService.getById(target.getId()).getUserRole(),
                    "非法角色不得改动库中角色");
        }
    }

    /**
     * T-RBAC-U05：updateUserRole 非法角色（含 null）→ 40000
     */
    @Test
    void u05_updateUserRoleIllegalRoleRejected() {
        User target = createFixtureUser("user");
        for (String illegal : Arrays.asList(null, "", "guest", "ADMIN")) {
            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> userService.updateUserRole(target.getId(), illegal, admin));
            Assertions.assertEquals(40000, exception.getCode());
        }
        Assertions.assertEquals("user", userService.getById(target.getId()).getUserRole());
    }

    // region L01～L06 角色变更审计日志

    /**
     * T-RBAC-L01：user→host 成功且 operation_log 恰好新增 1 行（操作人/时间/原角色/目标角色四要素）
     */
    @Test
    void l01_roleChangeWritesAuditLogWithFourElements() {
        User target = createFixtureUser("user");
        long before = countRoleLogs(target.getId());

        boolean result = userService.updateUserRole(target.getId(), "host", admin);
        Assertions.assertTrue(result);
        Assertions.assertEquals("host", userService.getById(target.getId()).getUserRole());
        Assertions.assertEquals(before + 1, countRoleLogs(target.getId()), "应恰好新增 1 条角色变更日志");

        OperationLog log = latestRoleLog(target.getId());
        Assertions.assertNotNull(log);
        // 操作人
        Assertions.assertEquals(admin.getId(), log.getUserId(), "操作人 id 应为管理员 id=1");
        Assertions.assertNotNull(log.getUserName(), "操作人姓名/账号应记录");
        // 操作时间
        Assertions.assertNotNull(log.getOperationTime(), "操作时间应非空（DB CURRENT_TIMESTAMP）");
        Assertions.assertNotNull(log.getCreateTime(), "创建时间应非空");
        // 原角色 / 目标角色
        Assertions.assertTrue(log.getDescription().contains("原角色=user"), "描述应含原角色");
        Assertions.assertTrue(log.getDescription().contains("目标角色=host"), "描述应含目标角色");
        Assertions.assertTrue(log.getDescription().contains(target.getUserAccount()), "描述应含目标账号");
        Assertions.assertTrue(log.getRequestParam().contains("\"oldRole\":\"user\""), "requestParam 应含 oldRole");
        Assertions.assertTrue(log.getRequestParam().contains("\"newRole\":\"host\""), "requestParam 应含 newRole");
        Assertions.assertTrue(log.getRequestParam().contains("\"targetUserId\":" + target.getId()));
        // 其余字段
        Assertions.assertEquals("user", log.getModule());
        Assertions.assertEquals("UPDATE", log.getOperationType());
        Assertions.assertEquals(String.valueOf(target.getId()), log.getTargetId());
        Assertions.assertEquals(Integer.valueOf(1), log.getStatus());
        Assertions.assertEquals(Long.valueOf(0L), log.getCostTime());
    }

    /**
     * T-RBAC-L02：角色无变化 no-op，不写日志
     */
    @Test
    void l02_sameRoleNoOpWithoutLog() {
        User target = createFixtureUser("host");
        long before = countRoleLogs(target.getId());

        Assertions.assertTrue(userService.updateUserRole(target.getId(), "host", admin));
        Assertions.assertEquals("host", userService.getById(target.getId()).getUserRole());
        Assertions.assertEquals(before, countRoleLogs(target.getId()), "无变化不得写日志");
    }

    /**
     * T-RBAC-L03：操作人修改自己的角色 → 40000 且不写日志
     */
    @Test
    void l03_selfRoleChangeRejected() {
        User self = createFixtureUser("host");
        long before = countRoleLogs(self.getId());

        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> userService.updateUserRole(self.getId(), "admin", self));
        Assertions.assertEquals(40000, exception.getCode());
        Assertions.assertTrue(exception.getMessage().contains("不能修改自己的角色"));
        Assertions.assertEquals("host", userService.getById(self.getId()).getUserRole());
        Assertions.assertEquals(before, countRoleLogs(self.getId()));
    }

    /**
     * T-RBAC-L04：禁止修改 id=1 超级管理员角色 → 40000 且不写日志
     */
    @Test
    void l04_superAdminRoleProtected() {
        long before = countRoleLogs(1L);
        // 使用另一管理员作为操作人，避免触发「不能修改自己的角色」护栏，专测 id=1 超级管理员保护
        User anotherAdmin = createFixtureUser("admin");

        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> userService.updateUserRole(1L, "user", anotherAdmin));
        Assertions.assertEquals(40000, exception.getCode());
        Assertions.assertTrue(exception.getMessage().contains("不能修改超级管理员角色"));
        Assertions.assertEquals("admin", userService.getById(1L).getUserRole());
        Assertions.assertEquals(before, countRoleLogs(1L));
    }

    /**
     * T-RBAC-L05：/user/ban 封禁→ban 写日志，解封→user 写日志（均含操作人）
     */
    @Test
    void l05_banAndUnbanWriteAuditLogs() {
        User target = createFixtureUser("user");
        long before = countRoleLogs(target.getId());

        UserBanRequest ban = new UserBanRequest();
        ban.setId(target.getId());
        ban.setBanned(true);
        Assertions.assertTrue(userController.banUser(ban, adminRequest()).getData());
        Assertions.assertEquals("ban", userService.getById(target.getId()).getUserRole());
        Assertions.assertEquals(before + 1, countRoleLogs(target.getId()));
        OperationLog banLog = latestRoleLog(target.getId());
        Assertions.assertEquals(admin.getId(), banLog.getUserId());
        Assertions.assertTrue(banLog.getDescription().contains("原角色=user"));
        Assertions.assertTrue(banLog.getDescription().contains("目标角色=ban"));

        UserBanRequest unban = new UserBanRequest();
        unban.setId(target.getId());
        unban.setBanned(false);
        Assertions.assertTrue(userController.banUser(unban, adminRequest()).getData());
        Assertions.assertEquals("user", userService.getById(target.getId()).getUserRole());
        Assertions.assertEquals(before + 2, countRoleLogs(target.getId()));
        OperationLog unbanLog = latestRoleLog(target.getId());
        Assertions.assertEquals(admin.getId(), unbanLog.getUserId());
        Assertions.assertTrue(unbanLog.getDescription().contains("原角色=ban"));
        Assertions.assertTrue(unbanLog.getDescription().contains("目标角色=user"));
    }

    /**
     * T-RBAC-L06：角色 CAS 与审计日志同事务——外层事务回滚时角色与日志一并回滚
     */
    @Test
    void l06_roleChangeAndLogRollbackTogether() {
        User target = createFixtureUser("user");
        long before = countRoleLogs(target.getId());
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        Assertions.assertThrows(RuntimeException.class, () -> transactionTemplate.executeWithoutResult(status -> {
            userService.updateUserRole(target.getId(), "host", admin);
            throw new RuntimeException("rbac-rollback-simulate");
        }));
        Assertions.assertEquals("user", userService.getById(target.getId()).getUserRole(),
                "外层事务回滚后角色应保持 user");
        Assertions.assertEquals(before, countRoleLogs(target.getId()),
                "外层事务回滚后角色变更日志应一并回滚（同事务）");
    }

    // endregion

    // region 辅助方法

    private User createFixtureUser(String role) {
        User user = new User();
        user.setUserAccount("rbac_" + role + "_" + System.nanoTime());
        user.setUserPassword("rbac-fixture-password");
        user.setUserName("rbac角色测试" + role);
        user.setUserRole(role);
        userService.save(user);
        createdUserIds.add(user.getId());
        return user;
    }

    private MockHttpServletRequest adminRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(UserConstant.USER_LOGIN_STATE, admin);
        request.setSession(session);
        return request;
    }

    private long countRoleLogs(Long targetUserId) {
        return operationLogService.count(new QueryWrapper<OperationLog>()
                .eq("module", "user")
                .eq("operationType", "UPDATE")
                .eq("targetId", String.valueOf(targetUserId))
                .likeRight("description", "角色变更："));
    }

    private OperationLog latestRoleLog(Long targetUserId) {
        List<OperationLog> logs = operationLogService.list(new QueryWrapper<OperationLog>()
                .eq("module", "user")
                .eq("operationType", "UPDATE")
                .eq("targetId", String.valueOf(targetUserId))
                .likeRight("description", "角色变更：")
                .orderByDesc("id")
                .last("LIMIT 1"));
        return logs.isEmpty() ? null : logs.get(0);
    }

    // endregion
}
