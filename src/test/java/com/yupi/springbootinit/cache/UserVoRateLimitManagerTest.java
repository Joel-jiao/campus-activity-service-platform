package com.yupi.springbootinit.cache;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户详情接口频控管理器测试（SEC-09，依赖本地 Redis DB2）
 * <p>
 * 覆盖账号阈值（60/61）、IP 跨账号阈值（120/121）、账号/IP 维度隔离、首请求设置窗口 TTL。
 * 每个用例使用唯一 userId/IP，finally 精确删除本轮键。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest
class UserVoRateLimitManagerTest {

    @Resource
    private UserVoRateLimitManager userVoRateLimitManager;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 账号维度：60 次通过，第 61 次 40300 且文案为中文频控提示；账号键带 TTL
     */
    @Test
    void testAccountLimitAtThreshold() {
        long userId = 900000000L + System.nanoTime() % 100000000L;
        String ip = "10.249.1.1-" + System.nanoTime();
        try {
            for (int i = 1; i <= 60; i++) {
                userVoRateLimitManager.checkAndAcquire(userId, ip);
            }
            Assertions.assertNotNull(stringRedisTemplate.opsForValue()
                            .get(UserVoRateLimitManager.ACCOUNT_KEY_PREFIX + userId),
                    "60 次请求后账号计数键应存在");
            Assertions.assertTrue(stringRedisTemplate.getExpire(
                            UserVoRateLimitManager.ACCOUNT_KEY_PREFIX + userId) > 0L,
                    "账号计数键应带 TTL");

            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> userVoRateLimitManager.checkAndAcquire(userId, ip));
            Assertions.assertEquals(ErrorCode.FORBIDDEN_ERROR.getCode(), exception.getCode(),
                    "第 61 次请求应返回 40300");
            Assertions.assertEquals("请求过于频繁，请稍后再试", exception.getMessage(),
                    "超限文案应统一为中文频控提示");
        } finally {
            deleteKeys(userId, ip);
        }
    }

    /**
     * IP 维度：同一 IP 跨 120 个账号各 1 次通过，第 121 个账号触发 40300；IP 键带 TTL
     */
    @Test
    void testIpLimitAtThresholdAcrossAccounts() {
        String ip = "10.249.2.1-" + System.nanoTime();
        long base = 900000000L + System.nanoTime() % 10000000L;
        List<Long> userIds = new ArrayList<>();
        try {
            for (int i = 0; i < 120; i++) {
                long userId = base * 1000L + i;
                userIds.add(userId);
                userVoRateLimitManager.checkAndAcquire(userId, ip);
            }
            Assertions.assertTrue(stringRedisTemplate.getExpire(
                            UserVoRateLimitManager.IP_KEY_PREFIX + ip) > 0L,
                    "IP 计数键应带 TTL");

            long extraUserId = base * 1000L + 120;
            userIds.add(extraUserId);
            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> userVoRateLimitManager.checkAndAcquire(extraUserId, ip));
            Assertions.assertEquals(ErrorCode.FORBIDDEN_ERROR.getCode(), exception.getCode(),
                    "第 121 个账号在同一 IP 下应返回 40300");
        } finally {
            stringRedisTemplate.delete(UserVoRateLimitManager.IP_KEY_PREFIX + ip);
            for (Long userId : userIds) {
                stringRedisTemplate.delete(UserVoRateLimitManager.ACCOUNT_KEY_PREFIX + userId);
            }
        }
    }

    /**
     * 维度隔离：账号 A 超限不影响账号 B + 新 IP；账号 A 换 IP 仍被账号维度拦截
     */
    @Test
    void testDimensionsIsolated() {
        long userIdA = 900000000L + System.nanoTime() % 100000000L;
        long userIdB = 900000000L + (System.nanoTime() + 7919L) % 100000000L;
        String ip1 = "10.249.3.1-" + System.nanoTime();
        String ip2 = "10.249.3.2-" + System.nanoTime();
        try {
            for (int i = 1; i <= 60; i++) {
                userVoRateLimitManager.checkAndAcquire(userIdA, ip1);
            }
            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> userVoRateLimitManager.checkAndAcquire(userIdA, ip1));
            Assertions.assertEquals(ErrorCode.FORBIDDEN_ERROR.getCode(), exception.getCode());

            // 账号 A 换 IP 仍受账号维度 60 次限制
            BusinessException otherIpException = Assertions.assertThrows(BusinessException.class,
                    () -> userVoRateLimitManager.checkAndAcquire(userIdA, ip2));
            Assertions.assertEquals(ErrorCode.FORBIDDEN_ERROR.getCode(), otherIpException.getCode(),
                    "同一账号换 IP 仍应被账号维度拦截");

            // 账号 B + 新 IP 不受影响
            Assertions.assertDoesNotThrow(() -> userVoRateLimitManager.checkAndAcquire(userIdB, ip2),
                    "不同账号 + 新 IP 不应被账号 A 的超限影响");
        } finally {
            deleteKeys(userIdA, ip1);
            deleteKeys(userIdA, ip2);
            deleteKeys(userIdB, ip1);
            deleteKeys(userIdB, ip2);
        }
    }

    /**
     * 首次请求即设置窗口 TTL：账号键与 IP 键均存在且 0 < TTL <= 60
     */
    @Test
    void testWindowTtlSetOnFirstRequest() {
        long userId = 900000000L + System.nanoTime() % 100000000L;
        String ip = "10.249.4.1-" + System.nanoTime();
        try {
            userVoRateLimitManager.checkAndAcquire(userId, ip);

            String accountKey = UserVoRateLimitManager.ACCOUNT_KEY_PREFIX + userId;
            String ipKey = UserVoRateLimitManager.IP_KEY_PREFIX + ip;
            Assertions.assertEquals("1", stringRedisTemplate.opsForValue().get(accountKey));
            Assertions.assertEquals("1", stringRedisTemplate.opsForValue().get(ipKey));

            Long accountTtl = stringRedisTemplate.getExpire(accountKey);
            Long ipTtl = stringRedisTemplate.getExpire(ipKey);
            Assertions.assertNotNull(accountTtl);
            Assertions.assertNotNull(ipTtl);
            Assertions.assertTrue(accountTtl > 0L && accountTtl <= 60L, "账号键 TTL 应在窗口内，实际=" + accountTtl);
            Assertions.assertTrue(ipTtl > 0L && ipTtl <= 60L, "IP 键 TTL 应在窗口内，实际=" + ipTtl);
        } finally {
            deleteKeys(userId, ip);
        }
    }

    private void deleteKeys(long userId, String ip) {
        stringRedisTemplate.delete(UserVoRateLimitManager.ACCOUNT_KEY_PREFIX + userId);
        stringRedisTemplate.delete(UserVoRateLimitManager.IP_KEY_PREFIX + ip);
    }
}
