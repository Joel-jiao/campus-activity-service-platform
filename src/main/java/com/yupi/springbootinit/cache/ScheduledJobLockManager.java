package com.yupi.springbootinit.cache;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 定时任务分布式锁（BUS-04 / TD-19）
 * <p>
 * 多实例部署时保证同一任务同一时刻仅一个实例执行：
 * 1. 加锁：{@code SET casp:job:lock:{jobName} {token} NX EX ttlSeconds}，成功持有锁；
 * 2. 释放：Lua 脚本比对 value 与当前 token 一致才 DEL，避免误删其他实例（锁过期后）持有的锁；
 * 3. 兜底：Redis 不可用或获取锁异常时记录 error 并跳过本轮（fail-safe 不重复执行），
 *    锁为额外保护，业务侧条件 UPDATE / CAS 幂等仍是核心一致性保障。
 *
 * @author campus-activity
 */
@Slf4j
@Component
public class ScheduledJobLockManager {

    /**
     * 定时任务锁 key 前缀
     */
    private static final String LOCK_KEY_PREFIX = "casp:job:lock:";

    /**
     * 仅释放当前持有者 token 匹配的锁，避免误删其他实例的锁
     */
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 构造任务锁 key
     *
     * @param jobName 任务名
     * @return Redis 锁 key
     */
    public static String lockKey(String jobName) {
        return LOCK_KEY_PREFIX + jobName;
    }

    /**
     * 尝试获取任务锁（SET NX EX）
     *
     * @param jobName    任务名
     * @param ttlSeconds 锁过期时间（秒），须大于任务预期执行耗时
     * @return 成功返回持有者 token，被占用返回 null
     */
    public String tryLock(String jobName, long ttlSeconds) {
        String token = UUID.randomUUID().toString().replace("-", "");
        Boolean locked = stringRedisTemplate.opsForValue()
                .setIfAbsent(lockKey(jobName), token, ttlSeconds, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(locked) ? token : null;
    }

    /**
     * 释放任务锁（仅删除 token 匹配的锁）
     *
     * @param jobName 任务名
     * @param token   持有者 token
     */
    public void unlock(String jobName, String token) {
        if (StringUtils.isBlank(token)) {
            return;
        }
        try {
            stringRedisTemplate.execute(RELEASE_SCRIPT, Collections.singletonList(lockKey(jobName)), token);
        } catch (Exception e) {
            // 释放失败由 TTL 自动过期兜底，不影响本轮主流程
            log.warn("释放定时任务分布式锁异常，将由 TTL 自动过期，job={}", jobName, e);
        }
    }

    /**
     * 持锁执行定时任务
     * <p>
     * 获取锁异常（如 Redis 不可用）或被其他实例占用时跳过本轮并记录日志，不抛出异常；
     * 获取成功后执行 action 并在 finally 释放当前持有者锁。
     *
     * @param jobName    任务名
     * @param ttlSeconds 锁过期时间（秒）
     * @param action     任务执行体
     */
    public void runWithLock(String jobName, long ttlSeconds, Runnable action) {
        if (action == null) {
            return;
        }
        String token;
        try {
            token = tryLock(jobName, ttlSeconds);
        } catch (Exception e) {
            log.error("获取定时任务分布式锁异常，本轮跳过以避免多实例重复执行，job={}", jobName, e);
            return;
        }
        if (token == null) {
            log.info("定时任务分布式锁已被其他实例持有，本轮跳过，job={}", jobName);
            return;
        }
        try {
            action.run();
        } finally {
            unlock(jobName, token);
        }
    }
}
