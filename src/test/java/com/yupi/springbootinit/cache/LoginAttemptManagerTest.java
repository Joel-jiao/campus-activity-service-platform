package com.yupi.springbootinit.cache;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;

/**
 * 登录失败限流管理器测试（SEC-05，依赖本地 Redis DB2）
 * <p>
 * 覆盖账号阈值锁定、IP 跨账号阈值锁定、成功清除账号计数、账号键大小写/空白规范化。
 * 每个用例使用唯一账号/IP，finally 精确删除本轮键。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest
class LoginAttemptManagerTest {

    @Resource
    private LoginAttemptManager loginAttemptManager;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 账号维度：5 次失败触发锁定，锁键有 TTL、失败计数键被清理
     */
    @Test
    void testAccountFailureLockAtThreshold() {
        String account = "Sec5Acc" + System.nanoTime();
        String ip = "10.250.1.1-" + System.nanoTime();
        String normalized = account.toLowerCase();
        try {
            for (int i = 0; i < 4; i++) {
                loginAttemptManager.recordFailure(account, ip);
                Assertions.assertFalse(loginAttemptManager.isAccountLocked(account), "第 " + (i + 1) + " 次失败不应锁定");
            }
            loginAttemptManager.recordFailure(account, ip);
            Assertions.assertTrue(loginAttemptManager.isAccountLocked(account), "第 5 次失败应锁定账号");
            String lockKey = LoginAttemptManager.ACCOUNT_LOCK_PREFIX + normalized;
            Long ttl = stringRedisTemplate.getExpire(lockKey);
            Assertions.assertNotNull(ttl);
            Assertions.assertTrue(ttl > 0L, "账号锁键应带 TTL，实际=" + ttl);
            Assertions.assertNull(stringRedisTemplate.opsForValue().get(LoginAttemptManager.ACCOUNT_FAIL_PREFIX + normalized),
                    "触发锁定后失败计数键应被清理");
        } finally {
            deleteAccountKeys(normalized);
            deleteIpKeys(ip);
        }
    }

    /**
     * IP 维度：同一 IP 跨 20 个账号失败触发 IP 锁定（各账号自身不锁）
     */
    @Test
    void testIpFailureLockAtThreshold() {
        String ip = "10.250.2.1-" + System.nanoTime();
        long suffix = System.nanoTime();
        List<String> accounts = new ArrayList<>();
        try {
            for (int i = 0; i < 20; i++) {
                String account = "sec5ip" + i + suffix;
                accounts.add(account);
                loginAttemptManager.recordFailure(account, ip);
                Assertions.assertFalse(loginAttemptManager.isAccountLocked(account), "单个账号只失败 1 次不应锁定");
                if (i < 19) {
                    Assertions.assertFalse(loginAttemptManager.isIpLocked(ip), "第 " + (i + 1) + " 次 IP 失败不应锁定");
                }
            }
            Assertions.assertTrue(loginAttemptManager.isIpLocked(ip), "第 20 次 IP 失败应锁定该 IP");
            String ipLockKey = LoginAttemptManager.IP_LOCK_PREFIX + ip;
            Assertions.assertTrue(stringRedisTemplate.getExpire(ipLockKey) > 0L, "IP 锁键应带 TTL");
            Assertions.assertNull(stringRedisTemplate.opsForValue().get(LoginAttemptManager.IP_FAIL_PREFIX + ip),
                    "触发锁定后 IP 失败计数键应被清理");
        } finally {
            deleteIpKeys(ip);
            for (String account : accounts) {
                deleteAccountKeys(account);
            }
        }
    }

    /**
     * 登录成功后清除账号失败计数
     */
    @Test
    void testClearAccountFailuresOnSuccess() {
        String account = "sec5clear" + System.nanoTime();
        String ip = "10.250.3.1-" + System.nanoTime();
        try {
            loginAttemptManager.recordFailure(account, ip);
            loginAttemptManager.recordFailure(account, ip);
            Assertions.assertFalse(loginAttemptManager.isAccountLocked(account));
            Assertions.assertNotNull(stringRedisTemplate.opsForValue().get(LoginAttemptManager.ACCOUNT_FAIL_PREFIX + account),
                    "2 次失败后应存在计数键");

            loginAttemptManager.clearAccountFailures(account);

            Assertions.assertNull(stringRedisTemplate.opsForValue().get(LoginAttemptManager.ACCOUNT_FAIL_PREFIX + account),
                    "成功登录后账号失败计数应被清除");
            Assertions.assertFalse(loginAttemptManager.isAccountLocked(account));
        } finally {
            deleteAccountKeys(account);
            deleteIpKeys(ip);
        }
    }

    /**
     * 账号键规范化：大小写/首尾空白累计到同一计数键并触发锁定
     */
    @Test
    void testAccountNormalizationCaseAndTrim() {
        String base = "Sec5Norm" + System.nanoTime();
        String lower = base.toLowerCase();
        String ip = "10.250.4.1-" + System.nanoTime();
        try {
            loginAttemptManager.recordFailure(base, ip);
            loginAttemptManager.recordFailure(lower, ip);
            loginAttemptManager.recordFailure("  " + lower + "  ", ip);
            loginAttemptManager.recordFailure(base.toUpperCase(), ip);
            loginAttemptManager.recordFailure(lower, ip);

            Assertions.assertTrue(loginAttemptManager.isAccountLocked(lower), "大小写/空白变体应累计并锁定");
            Assertions.assertTrue(loginAttemptManager.isAccountLocked(base), "查询原始账号也应命中同一锁键");
            Assertions.assertTrue(loginAttemptManager.isAccountLocked("  " + base + "  "), "带空白账号也应命中同一锁键");
        } finally {
            deleteAccountKeys(lower);
            deleteIpKeys(ip);
        }
    }

    private void deleteAccountKeys(String normalizedAccount) {
        stringRedisTemplate.delete(LoginAttemptManager.ACCOUNT_FAIL_PREFIX + normalizedAccount);
        stringRedisTemplate.delete(LoginAttemptManager.ACCOUNT_LOCK_PREFIX + normalizedAccount);
    }

    private void deleteIpKeys(String ip) {
        stringRedisTemplate.delete(LoginAttemptManager.IP_FAIL_PREFIX + ip);
        stringRedisTemplate.delete(LoginAttemptManager.IP_LOCK_PREFIX + ip);
    }
}
