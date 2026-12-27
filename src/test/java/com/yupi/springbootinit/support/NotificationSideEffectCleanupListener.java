package com.yupi.springbootinit.support;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.TestExecutionListener;

import javax.sql.DataSource;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 测试通知副作用清理监听器（ENG-01）
 * <p>
 * 通过 META-INF/spring.factories 自动注册到 Spring 测试上下文：
 * 每个测试类开始前记录 notification 当前最大 id 作为基线，测试类结束后仅对
 * id 大于基线且未删除的行执行逻辑删除（deleteTime = NOW()），不触碰历史数据；
 * 类级清理保留类内用例间状态；清理异常只记录告警，不覆盖测试断言结果。
 *
 * @author campus-activity-service-platform
 */
@Slf4j
public class NotificationSideEffectCleanupListener implements TestExecutionListener {

    /**
     * 各测试类的 notification 最大 id 基线
     */
    private static final Map<Class<?>, Long> BASELINE_MAX_ID = new ConcurrentHashMap<>();

    @Override
    public void beforeTestClass(TestContext testContext) {
        Class<?> testClass = testContext.getTestClass();
        try {
            DataSource dataSource = testContext.getApplicationContext().getBean(DataSource.class);
            Long maxId = new JdbcTemplate(dataSource).queryForObject(
                    "SELECT COALESCE(MAX(id), 0) FROM notification", Long.class);
            BASELINE_MAX_ID.put(testClass, maxId == null ? 0L : maxId);
        } catch (Exception e) {
            log.warn("notification cleanup baseline skipped, testClass={}, reason={}",
                    testClass.getSimpleName(), e.getClass().getSimpleName());
        }
    }

    @Override
    public void afterTestClass(TestContext testContext) {
        Class<?> testClass = testContext.getTestClass();
        Long baseline = BASELINE_MAX_ID.remove(testClass);
        if (baseline == null) {
            return;
        }
        try {
            DataSource dataSource = testContext.getApplicationContext().getBean(DataSource.class);
            int cleaned = new JdbcTemplate(dataSource).update(
                    "UPDATE notification SET deleteTime = NOW() WHERE id > ? AND deleteTime IS NULL", baseline);
            if (cleaned > 0) {
                log.info("notification cleanup logic-deleted rows={}, testClass={}", cleaned, testClass.getSimpleName());
            }
        } catch (Exception e) {
            log.warn("notification cleanup failed, testClass={}, reason={}",
                    testClass.getSimpleName(), e.getClass().getSimpleName());
        }
    }
}
