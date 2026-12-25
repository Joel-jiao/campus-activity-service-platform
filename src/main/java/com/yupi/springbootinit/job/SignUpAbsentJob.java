package com.yupi.springbootinit.job;

import com.yupi.springbootinit.cache.ScheduledJobLockManager;
import com.yupi.springbootinit.service.ActivitySignUpService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.List;

/**
 * 报名爽约定时流转（R4 M5 / G5）
 * <p>
 * 默认每 5 分钟扫描一批（限量 200）：活动已结束超过 30 分钟宽限（ABSENT_DELAY_MINUTES=30；
 * 注意区别于签到迟到容忍窗 CHECK_IN_LATE_TOLERANCE_MINUTES=15）、
 * 报名仍为 1(已报名) 且不存在未删有效签到（status∈1,2,3）的记录，CAS 置为 4(爽约)。
 * <p>
 * 候选扫描与 CAS 更新均为条件 SQL，天然幂等；CAS 语句内置 NOT EXISTS 有效签到兜底，
 * 扫描后签到事务提交时更新 0 行自动跳过。单条失败仅告警并继续，Job 方法不加事务
 * （每条独立提交，避免一条失败回滚整批）。
 * 多实例部署（BUS-04 / TD-19）：入口通过 {@link ScheduledJobLockManager} 获取 Redis 分布式锁
 * （casp:job:lock:signup-absent，TTL 280s），未获取到锁或 Redis 异常时跳过本轮，
 * 条件 CAS 幂等仍是核心一致性兜底。
 *
 * @author campus-activity
 */
@Component
@Slf4j
public class SignUpAbsentJob {

    /**
     * 单批最大处理条数（与 ActivityStatusJob 保持一致）
     */
    private static final int BATCH_LIMIT = 200;

    /**
     * 分布式任务锁名称
     */
    private static final String LOCK_NAME = "signup-absent";

    /**
     * 分布式任务锁过期时间（秒），覆盖 200 条批量扫描预期耗时；异常崩溃由 TTL 自动释放
     */
    private static final long LOCK_TTL_SECONDS = 280L;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private ScheduledJobLockManager scheduledJobLockManager;

    /**
     * 扫描爽约候选并逐条 CAS 置爽约。
     * <p>
     * cron 使用 Spring 6 段格式（秒 分 时 日 月 周），默认每 5 分钟第 0 秒；
     * 可通过 casp.checkin.absent-job-cron 覆盖（D-2：R4 不修改 application.yml）。
     */
    @Scheduled(cron = "${casp.checkin.absent-job-cron:0 */5 * * * *}")
    public void scanAndMarkAbsent() {
        // 多实例互斥（BUS-04）：持有锁的实例执行，其余实例本轮跳过
        scheduledJobLockManager.runWithLock(LOCK_NAME, LOCK_TTL_SECONDS, this::doScanAndMarkAbsent);
    }

    /**
     * 实际扫描与爽约流转执行体（在分布式锁内执行）
     */
    private void doScanAndMarkAbsent() {
        try {
            List<Long> candidateIds = activitySignUpService.listAbsentCandidateIds(BATCH_LIMIT);
            for (Long signUpId : candidateIds) {
                try {
                    boolean changed = activitySignUpService.casMarkAbsent(signUpId);
                    if (changed) {
                        log.info("报名定时流转 1(已报名) -> 4(爽约)，signUpId={}", signUpId);
                    }
                } catch (Exception e) {
                    // 单条隔离：失败不中断本轮其余报名
                    log.warn("报名 1->4 爽约流转异常，signUpId={}", signUpId, e);
                }
            }
        } catch (Exception e) {
            log.error("报名爽约扫描整体异常", e);
        }
    }
}
