package com.yupi.springbootinit.job;

import com.yupi.springbootinit.cache.ScheduledJobLockManager;
import com.yupi.springbootinit.service.ActivityService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.List;

/**
 * 活动状态定时流转（A-12）
 * <p>
 * 每分钟扫描两段，各限量 200 条：
 * 段一：status=1(已通过) 且 startTime&lt;=NOW() → 2(进行中)；
 * 段二：status=2(进行中) 且 endTime&lt;=NOW() → 3(已结束)。
 * <p>
 * 流转使用带 status 期望值的条件 UPDATE，天然幂等；单条失败仅告警并继续，
 * Job 方法不加事务（每条独立提交，避免一条失败回滚整批）。
 * 多实例部署（BUS-04 / TD-19）：入口通过 {@link ScheduledJobLockManager} 获取 Redis 分布式锁
 * （casp:job:lock:activity-status，TTL 120s），未获取到锁或 Redis 异常时跳过本轮，
 * 条件 UPDATE 幂等仍是核心一致性兜底。
 *
 * @author campus-activity
 */
@Component
@Slf4j
public class ActivityStatusJob {

    /**
     * 单段单批最大处理条数
     */
    private static final int BATCH_LIMIT = 200;

    /**
     * 分布式任务锁名称
     */
    private static final String LOCK_NAME = "activity-status";

    /**
     * 分布式任务锁过期时间（秒），覆盖 200 条批量扫描预期耗时；异常崩溃由 TTL 自动释放
     */
    private static final long LOCK_TTL_SECONDS = 120L;

    @Resource
    private ActivityService activityService;

    @Resource
    private ScheduledJobLockManager scheduledJobLockManager;

    /**
     * 扫描并推进活动状态。
     * <p>
     * cron 使用 Spring 6 段格式（秒 分 时 日 月 周），默认每分钟第 0 秒；
     * 可通过 casp.activity.status-job-cron 覆盖（D-5：R2 不修改 application.yml）。
     */
    @Scheduled(cron = "${casp.activity.status-job-cron:0 * * * * *}")
    public void scanAndTransfer() {
        // 多实例互斥（BUS-04）：持有锁的实例执行，其余实例本轮跳过
        scheduledJobLockManager.runWithLock(LOCK_NAME, LOCK_TTL_SECONDS, this::doScanAndTransfer);
    }

    /**
     * 实际扫描与流转执行体（在分布式锁内执行）
     */
    private void doScanAndTransfer() {
        // 段一：已通过 → 进行中
        try {
            List<Long> dueStartIds = activityService.listDueStartIds(BATCH_LIMIT);
            for (Long activityId : dueStartIds) {
                try {
                    boolean changed = activityService.casTransfer(activityId, 1, 2);
                    if (changed) {
                        log.info("活动状态定时流转 1(已通过) -> 2(进行中)，activityId={}", activityId);
                    }
                } catch (Exception e) {
                    // 单条隔离：失败不中断本轮其余活动
                    log.warn("活动 1->2 定时流转异常，activityId={}", activityId, e);
                }
            }
        } catch (Exception e) {
            log.error("活动开始状态扫描整体异常", e);
        }

        // 段二：进行中 → 已结束
        try {
            List<Long> dueFinishIds = activityService.listDueFinishIds(BATCH_LIMIT);
            for (Long activityId : dueFinishIds) {
                try {
                    boolean changed = activityService.casTransfer(activityId, 2, 3);
                    if (changed) {
                        log.info("活动状态定时流转 2(进行中) -> 3(已结束)，activityId={}", activityId);
                    }
                } catch (Exception e) {
                    log.warn("活动 2->3 定时流转异常，activityId={}", activityId, e);
                }
            }
        } catch (Exception e) {
            log.error("活动结束状态扫描整体异常", e);
        }
    }
}
