package com.yupi.springbootinit.service;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.vo.DashboardOverviewVO;
import com.yupi.springbootinit.model.vo.TrendVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 看板总览与趋势测试（R7 M9 / G8）
 * <p>
 * 覆盖：总览四字段与独立 SQL 一致且仅统计有效行/有效报名 [0,1,3]；
 * 趋势默认 7 天升序连续补零；days=1/3/30 及非法值 40000；
 * 按 createTime 分日统计且排除逻辑删除/取消/爽约/驳回。
 * 夹具全部为 R7-UT- 前缀，@AfterEach 仅逻辑删除夹具行并清零计数器；
 * operation_log 不在本测试范围（只追加不删除，R7 D-8）。
 *
 * @author campus-activity
 */
@SpringBootTest
class DashboardServiceTest {

    private static final ZoneId ZONE_ID = ZoneId.of("Asia/Shanghai");

    @Resource
    private DashboardService dashboardService;

    @Resource
    private JdbcTemplate jdbcTemplate;

    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> activityIds = new ArrayList<>();
    private final List<Long> signUpIds = new ArrayList<>();
    private final List<Long> creditIds = new ArrayList<>();

    private int activeUsersCreated;
    private int activeActivitiesCreated;
    private int activeEffectiveSignUpsCreated;
    private BigDecimal activeCreditSum;

    private long uniqueSeq;

    @BeforeEach
    void setUp() {
        clearFixtureTracking();
    }

    @AfterEach
    void tearDown() {
        for (Long id : signUpIds) {
            jdbcTemplate.update("UPDATE activity_sign_up SET deleteTime = NOW() "
                    + "WHERE id = ? AND deleteTime IS NULL", id);
        }
        for (Long id : creditIds) {
            jdbcTemplate.update("UPDATE student_credit_record SET deleteTime = NOW() "
                    + "WHERE id = ? AND deleteTime IS NULL", id);
        }
        for (Long id : activityIds) {
            jdbcTemplate.update("UPDATE activity SET deleteTime = NOW() "
                    + "WHERE id = ? AND deleteTime IS NULL", id);
        }
        for (Long id : userIds) {
            jdbcTemplate.update("UPDATE user SET deleteTime = NOW() "
                    + "WHERE id = ? AND deleteTime IS NULL", id);
        }
        clearFixtureTracking();
    }

    /**
     * D-T1：总览四字段与独立 SQL 相等，且仅统计有效行/有效报名 [0,1,3]
     */
    @Test
    void testOverviewMatchesSqlAndActiveRules() {
        long beforeUsers = scalarLong("SELECT COUNT(*) FROM user WHERE deleteTime IS NULL");
        long beforeActivities = scalarLong("SELECT COUNT(*) FROM activity WHERE deleteTime IS NULL");
        long beforeSignUps = scalarLong("SELECT COUNT(*) FROM activity_sign_up "
                + "WHERE deleteTime IS NULL AND status IN (0,1,3)");
        BigDecimal beforeCredit = scalarDecimal("SELECT CAST(IFNULL(SUM(credit), 0) AS DECIMAL(10,2)) "
                + "FROM student_credit_record WHERE deleteTime IS NULL");

        LocalDate today = LocalDate.now(ZONE_ID);
        newUser(false);
        newUser(true);
        Long activeActivityId = newActivity(today, false);
        newActivity(today, true);

        // 有效报名 3 行（status 0/1/3）+ 非有效 2 行（2/4）+ 已删除有效报名 1 行
        newSignUp(activeActivityId, newUser(false), 0, today, false);
        newSignUp(activeActivityId, newUser(false), 1, today, false);
        newSignUp(activeActivityId, newUser(false), 3, today, false);
        newSignUp(activeActivityId, newUser(false), 2, today, false);
        newSignUp(activeActivityId, newUser(false), 4, today, false);
        newSignUp(activeActivityId, newUser(false), 1, today, true);

        // 有效学分 2 行（1.25 + 2.25）+ 已删除 1 行（9.99）
        newCredit(newUser(false), newActivity(today, false), new BigDecimal("1.25"), today, false);
        newCredit(newUser(false), newActivity(today, false), new BigDecimal("2.25"), today, false);
        newCredit(newUser(false), newActivity(today, false), new BigDecimal("9.99"), today, true);

        DashboardOverviewVO overview = dashboardService.getOverview();
        Assertions.assertNotNull(overview);
        long expectedUsers = scalarLong("SELECT COUNT(*) FROM user WHERE deleteTime IS NULL");
        long expectedActivities = scalarLong("SELECT COUNT(*) FROM activity WHERE deleteTime IS NULL");
        long expectedSignUps = scalarLong("SELECT COUNT(*) FROM activity_sign_up "
                + "WHERE deleteTime IS NULL AND status IN (0,1,3)");
        BigDecimal expectedCredit = scalarDecimal("SELECT CAST(IFNULL(SUM(credit), 0) AS DECIMAL(10,2)) "
                + "FROM student_credit_record WHERE deleteTime IS NULL");

        Assertions.assertEquals(expectedUsers, overview.getUserCount().longValue());
        Assertions.assertEquals(expectedActivities, overview.getActivityCount().longValue());
        Assertions.assertEquals(expectedSignUps, overview.getSignUpCount().longValue());
        Assertions.assertEquals(0, expectedCredit.compareTo(overview.getTotalCredit()),
                "totalCredit 应与独立 SQL 相等");
        Assertions.assertEquals(2, overview.getTotalCredit().scale(),
                "totalCredit 应保留 2 位小数");

        // 增量断言：有效行口径
        Assertions.assertEquals(activeUsersCreated, overview.getUserCount() - beforeUsers,
                "userCount 增量应等于有效用户新增数（已删除用户不计）");
        Assertions.assertEquals(activeActivitiesCreated, overview.getActivityCount() - beforeActivities,
                "activityCount 增量应等于有效活动新增数（已删除活动不计）");
        Assertions.assertEquals(activeEffectiveSignUpsCreated, overview.getSignUpCount() - beforeSignUps,
                "signUpCount 增量应仅统计 status IN (0,1,3) 且未删除报名");
        Assertions.assertEquals(0, beforeCredit.add(activeCreditSum).compareTo(overview.getTotalCredit()),
                "totalCredit 增量应只统计未删除学分行");
    }

    /**
     * D-T2：趋势默认 7 天、日期升序连续含今天，并与独立 GROUP BY SQL 一致
     */
    @Test
    void testTrendDefaultSevenDaysAscendingAndMatchesSql() {
        LocalDate today = LocalDate.now(ZONE_ID);
        Long activityDayMinus2 = newActivity(today.minusDays(2), false);
        Long activityDayMinus1 = newActivity(today.minusDays(1), false);
        newActivity(today.minusDays(1), true);
        newSignUp(activityDayMinus2, newUser(false), 1, today.minusDays(2), false);
        newSignUp(activityDayMinus1, newUser(false), 3, today.minusDays(1), false);
        newSignUp(activityDayMinus1, newUser(false), 0, today.minusDays(1), false);

        List<TrendVO> trend = dashboardService.getActivityTrend(null);
        Assertions.assertEquals(7, trend.size(), "缺省应返回 7 天");
        assertTrendMatchesSql(trend, 7, today);
    }

    /**
     * D-T3：days 参数长度、首尾日期与非法值 40000（字符串接收）
     */
    @Test
    void testTrendDaysBoundsAndValidation() {
        LocalDate today = LocalDate.now(ZONE_ID);
        for (int days : new int[]{1, 3, 30}) {
            List<TrendVO> trend = dashboardService.getActivityTrend(String.valueOf(days));
            Assertions.assertEquals(days, trend.size(), "days=" + days + " 应返回对应长度");
            assertTrendMatchesSql(trend, days, today);
        }
        Assertions.assertEquals(7, dashboardService.getActivityTrend("").size(), "空串应按缺省 7 天");
        Assertions.assertEquals(7, dashboardService.getActivityTrend("   ").size(), "空白应按缺省 7 天");

        for (String invalid : new String[]{"0", "31", "-1", "abc", "7.5"}) {
            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> dashboardService.getActivityTrend(invalid),
                    "days=" + invalid + " 应返回 40000");
            Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode(),
                    "days 非法错误码应为 40000");
        }
    }

    /**
     * D-T4：趋势只统计有效行且排除取消/爽约/驳回/逻辑删除；按 createTime 分日
     */
    @Test
    void testTrendCountsOnlyActiveRowsAndExcludesInvalidStatus() {
        LocalDate today = LocalDate.now(ZONE_ID);
        LocalDate targetDay = today.minusDays(3);
        Timestamp windowStart = Timestamp.valueOf(today.minusDays(6).atStartOfDay());
        Timestamp windowEnd = Timestamp.valueOf(today.plusDays(1).atStartOfDay());
        long beforeActivity = scalarLongByDay("activity", targetDay, windowStart, windowEnd);
        long beforeSignUp = scalarLongSignUpByDay(targetDay, windowStart, windowEnd);

        Long activeActivityId = newActivity(targetDay, false);
        newActivity(targetDay, true);
        newSignUp(activeActivityId, newUser(false), 1, targetDay, false);
        newSignUp(activeActivityId, newUser(false), 2, targetDay, false);
        newSignUp(activeActivityId, newUser(false), 4, targetDay, false);
        newSignUp(activeActivityId, newUser(false), 5, targetDay, false);
        newSignUp(activeActivityId, newUser(false), 1, targetDay, true);

        List<TrendVO> trend = dashboardService.getActivityTrend("7");
        assertTrendMatchesSql(trend, 7, today);

        TrendVO dayVo = null;
        for (TrendVO item : trend) {
            if (targetDay.toString().equals(item.getDate())) {
                dayVo = item;
                break;
            }
        }
        Assertions.assertNotNull(dayVo, "目标日应包含在趋势内");
        Assertions.assertEquals(1L, dayVo.getActivityCount() - beforeActivity,
                "当日新建活动增量应只计有效活动（已删除不计）");
        Assertions.assertEquals(1L, dayVo.getSignUpCount() - beforeSignUp,
                "当日报名增量应只计有效报名（取消/爽约/驳回/已删除不计）");
    }

    private void assertTrendMatchesSql(List<TrendVO> trend, int days, LocalDate today) {
        LocalDate startDate = today.minusDays(days - 1L);
        Timestamp startTs = Timestamp.valueOf(startDate.atStartOfDay());
        Timestamp endTs = Timestamp.valueOf(today.plusDays(1L).atStartOfDay());
        Map<String, Long> activityDaily = queryActivityDaily(startTs, endTs);
        Map<String, Long> signUpDaily = querySignUpDaily(startTs, endTs);

        for (int i = 0; i < days; i++) {
            String expectedDate = startDate.plusDays(i).toString();
            TrendVO row = trend.get(i);
            Assertions.assertNotNull(row, "趋势行不能为空");
            Assertions.assertEquals(expectedDate, row.getDate(), "趋势日期应升序连续");
            Assertions.assertNotNull(row.getActivityCount(), "activityCount 不能为 null");
            Assertions.assertNotNull(row.getSignUpCount(), "signUpCount 不能为 null");
            Assertions.assertEquals(activityDaily.getOrDefault(expectedDate, 0L),
                    row.getActivityCount().longValue(), "activityCount 应与 SQL 一致: " + expectedDate);
            Assertions.assertEquals(signUpDaily.getOrDefault(expectedDate, 0L),
                    row.getSignUpCount().longValue(), "signUpCount 应与 SQL 一致: " + expectedDate);
        }
        Assertions.assertEquals(today.toString(), trend.get(days - 1).getDate(), "最后一天应为今天");
    }

    private Map<String, Long> queryActivityDaily(Timestamp startTs, Timestamp endTs) {
        return jdbcTemplate.query(
                "SELECT DATE_FORMAT(createTime, '%Y-%m-%d') AS d, COUNT(*) AS c FROM activity "
                        + "WHERE deleteTime IS NULL AND createTime >= ? AND createTime < ? "
                        + "GROUP BY DATE_FORMAT(createTime, '%Y-%m-%d')",
                new Object[]{startTs, endTs},
                rs -> {
                    Map<String, Long> map = new HashMap<>();
                    while (rs.next()) {
                        map.put(rs.getString("d"), rs.getLong("c"));
                    }
                    return map;
                });
    }

    private Map<String, Long> querySignUpDaily(Timestamp startTs, Timestamp endTs) {
        return jdbcTemplate.query(
                "SELECT DATE_FORMAT(createTime, '%Y-%m-%d') AS d, COUNT(*) AS c FROM activity_sign_up "
                        + "WHERE deleteTime IS NULL AND status IN (0,1,3) "
                        + "AND createTime >= ? AND createTime < ? "
                        + "GROUP BY DATE_FORMAT(createTime, '%Y-%m-%d')",
                new Object[]{startTs, endTs},
                rs -> {
                    Map<String, Long> map = new HashMap<>();
                    while (rs.next()) {
                        map.put(rs.getString("d"), rs.getLong("c"));
                    }
                    return map;
                });
    }

    private long scalarLong(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }

    private long scalarLongByDay(String table, LocalDate day, Timestamp startTs, Timestamp endTs) {
        Long value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE deleteTime IS NULL "
                        + "AND DATE_FORMAT(createTime, '%Y-%m-%d') = ? "
                        + "AND createTime >= ? AND createTime < ?",
                new Object[]{day.toString(), startTs, endTs}, Long.class);
        return value == null ? 0L : value;
    }

    private long scalarLongSignUpByDay(LocalDate day, Timestamp startTs, Timestamp endTs) {
        Long value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_sign_up WHERE deleteTime IS NULL "
                        + "AND status IN (0,1,3) AND DATE_FORMAT(createTime, '%Y-%m-%d') = ? "
                        + "AND createTime >= ? AND createTime < ?",
                new Object[]{day.toString(), startTs, endTs}, Long.class);
        return value == null ? 0L : value;
    }

    private BigDecimal scalarDecimal(String sql) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class);
        return value == null ? BigDecimal.ZERO : value;
    }

    private Long newUser(boolean deleted) {
        String account = "R7-UT-" + System.nanoTime() + "-" + (++uniqueSeq);
        Long id = insertAndReturnId(
                "INSERT INTO user(userAccount, userPassword, userName, userRole, deleteTime) VALUES(?,?,?,?,?)",
                account, "r7ut-not-used", "R7-UT-用户", "user",
                deleted ? Timestamp.valueOf(LocalDateTime.now()) : null);
        userIds.add(id);
        if (!deleted) {
            activeUsersCreated++;
        }
        return id;
    }

    private Long newActivity(LocalDate date, boolean deleted) {
        Timestamp createTime = Timestamp.valueOf(date.atTime(12, 0));
        Timestamp deleteTime = deleted ? Timestamp.valueOf(LocalDateTime.now()) : null;
        Long id = insertAndReturnId(
                "INSERT INTO activity(activityTitle, status, createTime, deleteTime) VALUES(?,?,?,?)",
                "R7-UT-看板活动-" + (++uniqueSeq), 1, createTime, deleteTime);
        activityIds.add(id);
        if (!deleted) {
            activeActivitiesCreated++;
        }
        return id;
    }

    private Long newSignUp(Long activityId, Long userId, int status, LocalDate date, boolean deleted) {
        Timestamp createTime = Timestamp.valueOf(date.atTime(12, 0));
        Timestamp deleteTime = deleted ? Timestamp.valueOf(LocalDateTime.now()) : null;
        Long id = insertAndReturnId(
                "INSERT INTO activity_sign_up(activityId, userId, status, createTime, deleteTime) "
                        + "VALUES(?,?,?,?,?)",
                activityId, userId, status, createTime, deleteTime);
        signUpIds.add(id);
        if (!deleted && (status == 0 || status == 1 || status == 3)) {
            activeEffectiveSignUpsCreated++;
        }
        return id;
    }

    private Long newCredit(Long userId, Long activityId, BigDecimal credit, LocalDate date, boolean deleted) {
        Timestamp createTime = Timestamp.valueOf(date.atTime(12, 0));
        Timestamp deleteTime = deleted ? Timestamp.valueOf(LocalDateTime.now()) : null;
        Long id = insertAndReturnId(
                "INSERT INTO student_credit_record(userId, activityId, credit, creditType, createTime, deleteTime) "
                        + "VALUES(?,?,?,?,?,?)",
                userId, activityId, credit, "second_class", createTime, deleteTime);
        creditIds.add(id);
        if (!deleted) {
            activeCreditSum = activeCreditSum.add(credit);
        }
        return id;
    }

    private Long insertAndReturnId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        Assertions.assertNotNull(key, "夹具插入应返回主键");
        return key.longValue();
    }

    private void clearFixtureTracking() {
        userIds.clear();
        activityIds.clear();
        signUpIds.clear();
        creditIds.clear();
        activeUsersCreated = 0;
        activeActivitiesCreated = 0;
        activeEffectiveSignUpsCreated = 0;
        activeCreditSum = new BigDecimal("0.00");
    }
}
