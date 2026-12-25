package com.yupi.springbootinit.cache;

import com.yupi.springbootinit.job.ActivityStatusJob;
import com.yupi.springbootinit.job.SignUpAbsentJob;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import javax.annotation.Resource;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * BUS-04：定时任务 Redis 分布式锁集成测试（真实 Redis，唯一 jobName 并清理）
 * <p>
 * 1. 互斥与持有者释放：二次获取失败、错 token 不释放、TTL>0、正确 token 释放；
 * 2. runWithLock：锁被占时跳过；释放后可执行且执行后 key 不存在；
 * 3. 并发：6 线程同起仅 1 个执行本轮任务；
 * 4. 两个定时 Job 接入锁后可正常执行并释放锁键；
 * 5. fail-safe：Redis 异常时跳过本轮且不抛异常。
 *
 * @author campus-activity
 */
@SpringBootTest
class ScheduledJobLockManagerTest {

    @Resource
    private ScheduledJobLockManager scheduledJobLockManager;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ActivityStatusJob activityStatusJob;

    @Resource
    private SignUpAbsentJob signUpAbsentJob;

    /**
     * 1. 同一任务锁互斥；错 token 不误删；正确 token 释放；TTL>0
     */
    @Test
    void lockIsExclusiveAndReleasedByOwner() {
        String job = "bus04-lock-" + System.currentTimeMillis();
        String key = ScheduledJobLockManager.lockKey(job);
        try {
            String token = scheduledJobLockManager.tryLock(job, 30L);
            Assertions.assertNotNull(token, "首次获取锁应成功");
            Assertions.assertNull(scheduledJobLockManager.tryLock(job, 30L), "锁被占用时二次获取应失败");
            Long ttl = stringRedisTemplate.getExpire(key, TimeUnit.SECONDS);
            Assertions.assertNotNull(ttl);
            Assertions.assertTrue(ttl > 0, "锁必须设置过期时间，TTL=" + ttl);

            // 错 token 不能释放他人锁
            scheduledJobLockManager.unlock(job, "not-owner-token");
            Assertions.assertEquals(Boolean.TRUE, stringRedisTemplate.hasKey(key), "错 token 不应删除锁");

            // 正确 token 释放
            scheduledJobLockManager.unlock(job, token);
            Assertions.assertEquals(Boolean.FALSE, stringRedisTemplate.hasKey(key), "持有者解锁后 key 应删除");
        } finally {
            stringRedisTemplate.delete(key);
        }
    }

    /**
     * 2. 锁被占用时跳过本轮；释放后可执行且执行后自动释放锁
     */
    @Test
    void runWithLockSkipsWhenHeldAndReleasesAfterRun() {
        String job = "bus04-run-" + System.currentTimeMillis();
        String key = ScheduledJobLockManager.lockKey(job);
        AtomicInteger executed = new AtomicInteger();
        try {
            String holder = scheduledJobLockManager.tryLock(job, 30L);
            Assertions.assertNotNull(holder);
            scheduledJobLockManager.runWithLock(job, 30L, executed::incrementAndGet);
            Assertions.assertEquals(0, executed.get(), "锁被其他实例持有时本轮应跳过");

            scheduledJobLockManager.unlock(job, holder);
            scheduledJobLockManager.runWithLock(job, 30L, executed::incrementAndGet);
            Assertions.assertEquals(1, executed.get(), "锁释放后应正常执行一轮");
            Assertions.assertEquals(Boolean.FALSE, stringRedisTemplate.hasKey(key), "执行结束应释放锁");
        } finally {
            stringRedisTemplate.delete(key);
        }
    }

    /**
     * 3. 6 线程同起竞争同一任务锁：恰 1 个执行本轮（action 内短暂持锁）
     */
    @Test
    void concurrentRunWithLockOnlyOneExecutes() throws InterruptedException {
        String job = "bus04-conc-" + System.currentTimeMillis();
        String key = ScheduledJobLockManager.lockKey(job);
        int threads = 6;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger executed = new AtomicInteger();
        try {
            for (int i = 0; i < threads; i++) {
                pool.submit(() -> {
                    try {
                        ready.countDown();
                        start.await();
                        scheduledJobLockManager.runWithLock(job, 30L, () -> {
                            executed.incrementAndGet();
                            try {
                                TimeUnit.MILLISECONDS.sleep(300L);
                            } catch (InterruptedException ignored) {
                                Thread.currentThread().interrupt();
                            }
                        });
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            Assertions.assertTrue(ready.await(30, TimeUnit.SECONDS), "6 个线程应在 30s 内就绪");
            start.countDown();
            Assertions.assertTrue(done.await(60, TimeUnit.SECONDS), "6 个线程应在 60s 内结束");
            Assertions.assertEquals(1, executed.get(), "同一起点 6 线程竞争同一任务应恰好 1 个执行");
            Assertions.assertEquals(Boolean.FALSE, stringRedisTemplate.hasKey(key), "本轮结束后锁应释放");
        } finally {
            pool.shutdownNow();
            stringRedisTemplate.delete(key);
        }
    }

    /**
     * 4. 两个定时 Job 入口已接入锁：可直接执行且执行后不残留锁键（等待锁自然释放）
     */
    @Test
    void jobsRunUnderLockAndRelease() throws InterruptedException {
        Assertions.assertDoesNotThrow(() -> activityStatusJob.scanAndTransfer());
        Assertions.assertDoesNotThrow(() -> signUpAbsentJob.scanAndMarkAbsent());
        Assertions.assertTrue(waitKeyAbsent(ScheduledJobLockManager.lockKey("activity-status"), 3000L),
                "活动状态流转 Job 执行后锁键应释放");
        Assertions.assertTrue(waitKeyAbsent(ScheduledJobLockManager.lockKey("signup-absent"), 3000L),
                "爽约流转 Job 执行后锁键应释放");
    }

    /**
     * 5. fail-safe：Redis 不可用导致 setIfAbsent 异常时跳过本轮且不抛出
     */
    @Test
    @SuppressWarnings("unchecked")
    void redisFailureIsFailSafe() {
        StringRedisTemplate mockTemplate = Mockito.mock(StringRedisTemplate.class);
        ValueOperations<String, String> mockOps = Mockito.mock(ValueOperations.class);
        Mockito.when(mockTemplate.opsForValue()).thenReturn(mockOps);
        Mockito.when(mockOps.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class)))
                .thenThrow(new RedisConnectionFailureException("redis down"));
        ScheduledJobLockManager manager = new ScheduledJobLockManager();
        ReflectionTestUtils.setField(manager, "stringRedisTemplate", mockTemplate);

        AtomicInteger executed = new AtomicInteger();
        Assertions.assertDoesNotThrow(
                () -> manager.runWithLock("bus04-fail-safe", 30L, executed::incrementAndGet));
        Assertions.assertEquals(0, executed.get(), "Redis 异常时应 fail-safe 跳过，避免多实例重复执行");
    }

    private boolean waitKeyAbsent(String key, long timeoutMillis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (Boolean.FALSE.equals(stringRedisTemplate.hasKey(key))) {
                return true;
            }
            TimeUnit.MILLISECONDS.sleep(100L);
        }
        return Boolean.FALSE.equals(stringRedisTemplate.hasKey(key));
    }
}
