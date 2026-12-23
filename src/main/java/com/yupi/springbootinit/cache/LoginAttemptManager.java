package com.yupi.springbootinit.cache;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 登录失败限流管理器（SEC-05）
 * <p>
 * 按「账号 + IP」双维度在 Redis 统计失败次数，窗口内达到阈值后短时锁定；
 * 不保存/打印口令，日志仅输出锁定事件与 TTL。
 * 账号键做 trim + 小写 + 截断，避免利用大小写或首尾空白绕过计数键。
 *
 * @author campus-activity-service-platform
 */
@Component
@Slf4j
public class LoginAttemptManager {

    /**
     * 账号失败计数键前缀
     */
    public static final String ACCOUNT_FAIL_PREFIX = "casp:auth:login:fail:account:";

    /**
     * 账号锁定键前缀
     */
    public static final String ACCOUNT_LOCK_PREFIX = "casp:auth:login:lock:account:";

    /**
     * IP 失败计数键前缀
     */
    public static final String IP_FAIL_PREFIX = "casp:auth:login:fail:ip:";

    /**
     * IP 锁定键前缀
     */
    public static final String IP_LOCK_PREFIX = "casp:auth:login:lock:ip:";

    /**
     * 账号键最大长度（与 userAccount 列宽一致）
     */
    private static final int MAX_ACCOUNT_KEY_LENGTH = 64;

    /**
     * IP 键最大长度
     */
    private static final int MAX_IP_KEY_LENGTH = 64;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 账号失败阈值（窗口内）
     */
    @Value("${casp.login.account-max-fail:5}")
    private int accountMaxFail;

    /**
     * IP 失败阈值（窗口内）
     */
    @Value("${casp.login.ip-max-fail:20}")
    private int ipMaxFail;

    /**
     * 失败计数窗口（秒）
     */
    @Value("${casp.login.fail-window-ttl:600}")
    private long failWindowTtl;

    /**
     * 锁定时间（秒）
     */
    @Value("${casp.login.lock-ttl:600}")
    private long lockTtl;

    /**
     * 账号是否处于失败锁定状态
     *
     * @param userAccount 登录账号
     * @return true=已锁定
     */
    public boolean isAccountLocked(String userAccount) {
        String normalized = normalizeAccount(userAccount);
        if (StringUtils.isBlank(normalized)) {
            return false;
        }
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(ACCOUNT_LOCK_PREFIX + normalized));
    }

    /**
     * IP 是否处于失败锁定状态
     *
     * @param ip 客户端 IP
     * @return true=已锁定
     */
    public boolean isIpLocked(String ip) {
        String normalized = normalizeIp(ip);
        if (StringUtils.isBlank(normalized)) {
            return false;
        }
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(IP_LOCK_PREFIX + normalized));
    }

    /**
     * 记录一次登录失败并累计账号/IP 维度计数；达到阈值时写入短时锁定键
     *
     * @param userAccount 登录账号
     * @param ip          客户端 IP
     */
    public void recordFailure(String userAccount, String ip) {
        String normalizedAccount = normalizeAccount(userAccount);
        if (StringUtils.isNotBlank(normalizedAccount)) {
            incrementAndMaybeLock(ACCOUNT_FAIL_PREFIX + normalizedAccount,
                    ACCOUNT_LOCK_PREFIX + normalizedAccount, accountMaxFail, "account");
        }
        String normalizedIp = normalizeIp(ip);
        if (StringUtils.isNotBlank(normalizedIp)) {
            incrementAndMaybeLock(IP_FAIL_PREFIX + normalizedIp,
                    IP_LOCK_PREFIX + normalizedIp, ipMaxFail, "ip");
        }
    }

    /**
     * 登录成功时清除账号维度失败计数（IP 计数保留，避免用自有账号成功登录重置 IP 维度）
     *
     * @param userAccount 登录账号
     */
    public void clearAccountFailures(String userAccount) {
        String normalized = normalizeAccount(userAccount);
        if (StringUtils.isNotBlank(normalized)) {
            stringRedisTemplate.delete(ACCOUNT_FAIL_PREFIX + normalized);
        }
    }

    /**
     * 计数自增；窗口内首次失败设置过期时间；达到阈值时设置锁定键并删除失败计数键
     *
     * @param failKey   失败计数键
     * @param lockKey   锁定键
     * @param threshold 阈值
     * @param dimension 维度标记（仅用于日志）
     */
    private void incrementAndMaybeLock(String failKey, String lockKey, int threshold, String dimension) {
        Long count = stringRedisTemplate.opsForValue().increment(failKey);
        if (count == null) {
            return;
        }
        if (count == 1L) {
            stringRedisTemplate.expire(failKey, failWindowTtl, TimeUnit.SECONDS);
        }
        if (count >= threshold) {
            stringRedisTemplate.opsForValue().set(lockKey, "1", lockTtl, TimeUnit.SECONDS);
            stringRedisTemplate.delete(failKey);
            log.warn("login {} locked by failure threshold, lockTtlSeconds={}", dimension, lockTtl);
        }
    }

    /**
     * 账号键规范化：去首尾空白 + 小写 + 截断到列宽
     *
     * @param userAccount 原始账号
     * @return 规范化账号键片段
     */
    private String normalizeAccount(String userAccount) {
        String normalized = StringUtils.trimToEmpty(userAccount).toLowerCase(Locale.ROOT);
        return StringUtils.left(normalized, MAX_ACCOUNT_KEY_LENGTH);
    }

    /**
     * IP 键规范化：去首尾空白 + 截断
     *
     * @param ip 原始 IP
     * @return 规范化 IP 键片段
     */
    private String normalizeIp(String ip) {
        return StringUtils.left(StringUtils.trimToEmpty(ip), MAX_IP_KEY_LENGTH);
    }
}
