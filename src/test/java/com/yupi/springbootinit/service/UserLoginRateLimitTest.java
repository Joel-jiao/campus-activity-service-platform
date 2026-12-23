package com.yupi.springbootinit.service;

import com.yupi.springbootinit.cache.LoginAttemptManager;
import com.yupi.springbootinit.cache.LoginTokenManager;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.vo.LoginUserVO;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;

import javax.annotation.Resource;
import java.util.Locale;

/**
 * 账号登录失败限流集成测试（SEC-05）
 * <p>
 * 使用临时注册用户与唯一 X-Forwarded-For IP；finally 逻辑删除用户并清理 Redis 键/token。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest
class UserLoginRateLimitTest {

    @Resource
    private UserService userService;

    @Resource
    private LoginAttemptManager loginAttemptManager;

    @Resource
    private LoginTokenManager loginTokenManager;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 连续 5 次错误口令后账号锁定：第 6 次即使口令正确也返回 40300，换 IP 仍被账号锁拒绝
     */
    @Test
    void testWrongPasswordLocksAccountAndRejectsCorrectPassword() {
        String account = "sec5lock" + System.nanoTime();
        String password = "Sec5Pass#2026";
        String ip = "10.251.0.1-" + System.nanoTime();
        String otherIp = "10.251.0.2-" + System.nanoTime();
        Long userId = null;
        try {
            userId = userService.userRegister(account, password, password);
            MockHttpServletRequest request = buildRequest(ip);
            for (int i = 0; i < 5; i++) {
                BusinessException exception = Assertions.assertThrows(BusinessException.class,
                        () -> userService.userLogin(account, "WrongPass#1", request));
                Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode(),
                        "错误口令应返回 40000");
            }
            Assertions.assertTrue(loginAttemptManager.isAccountLocked(account), "5 次错误后账号应锁定");

            BusinessException locked = Assertions.assertThrows(BusinessException.class,
                    () -> userService.userLogin(account, password, request));
            Assertions.assertEquals(ErrorCode.FORBIDDEN_ERROR.getCode(), locked.getCode(),
                    "锁定期间正确口令也应返回 40300");
            Assertions.assertTrue(locked.getMessage().contains("登录失败次数过多"),
                    "错误文案应提示稍后再试，实际=" + locked.getMessage());

            BusinessException lockedFromOtherIp = Assertions.assertThrows(BusinessException.class,
                    () -> userService.userLogin(account, password, buildRequest(otherIp)));
            Assertions.assertEquals(ErrorCode.FORBIDDEN_ERROR.getCode(), lockedFromOtherIp.getCode(),
                    "换 IP 仍应被账号维度锁定拒绝");
        } finally {
            loginTokenManager.revokeByUserId(userId);
            deleteLimitKeys(account, ip);
            deleteLimitKeys(null, otherIp);
            if (userId != null) {
                userService.removeById(userId);
            }
        }
    }

    /**
     * 两次错误后正确登录成功，并清除账号失败计数
     */
    @Test
    void testSuccessfulLoginClearsAccountFailureCount() {
        String account = "sec5ok" + System.nanoTime();
        String password = "Sec5Pass#2026";
        String ip = "10.251.1.1-" + System.nanoTime();
        Long userId = null;
        try {
            userId = userService.userRegister(account, password, password);
            MockHttpServletRequest request = buildRequest(ip);
            for (int i = 0; i < 2; i++) {
                BusinessException exception = Assertions.assertThrows(BusinessException.class,
                        () -> userService.userLogin(account, "WrongPass#1", request));
                Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode());
            }
            Assertions.assertNotNull(stringRedisTemplate.opsForValue()
                            .get(LoginAttemptManager.ACCOUNT_FAIL_PREFIX + account),
                    "失败后应有账号失败计数");

            LoginUserVO loginUserVO = userService.userLogin(account, password, request);

            Assertions.assertNotNull(loginUserVO, "正确口令应登录成功");
            Assertions.assertNotNull(loginUserVO.getLoginToken(), "应签发 loginToken");
            Assertions.assertNull(stringRedisTemplate.opsForValue()
                            .get(LoginAttemptManager.ACCOUNT_FAIL_PREFIX + account),
                    "成功登录后账号失败计数应清除");
            Assertions.assertFalse(loginAttemptManager.isAccountLocked(account), "不应被锁定");
        } finally {
            loginTokenManager.revokeByUserId(userId);
            deleteLimitKeys(account, ip);
            if (userId != null) {
                userService.removeById(userId);
            }
        }
    }

    private MockHttpServletRequest buildRequest(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("x-forwarded-for", ip);
        return request;
    }

    private void deleteLimitKeys(String account, String ip) {
        if (account != null) {
            String normalized = account.toLowerCase(Locale.ROOT);
            stringRedisTemplate.delete(LoginAttemptManager.ACCOUNT_FAIL_PREFIX + normalized);
            stringRedisTemplate.delete(LoginAttemptManager.ACCOUNT_LOCK_PREFIX + normalized);
        }
        if (ip != null) {
            stringRedisTemplate.delete(LoginAttemptManager.IP_FAIL_PREFIX + ip);
            stringRedisTemplate.delete(LoginAttemptManager.IP_LOCK_PREFIX + ip);
        }
    }
}
