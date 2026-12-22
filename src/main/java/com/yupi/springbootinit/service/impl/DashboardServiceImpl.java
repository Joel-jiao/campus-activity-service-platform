package com.yupi.springbootinit.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.ActivityMapper;
import com.yupi.springbootinit.mapper.ActivitySignUpMapper;
import com.yupi.springbootinit.mapper.StudentCreditRecordMapper;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.model.vo.DashboardOverviewVO;
import com.yupi.springbootinit.model.vo.TrendVO;
import com.yupi.springbootinit.service.ActivityService;
import com.yupi.springbootinit.service.ActivitySignUpService;
import com.yupi.springbootinit.service.DashboardService;
import com.yupi.springbootinit.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 管理端看板服务实现（R7 M9 / G8）
 * <p>
 * 口径（R7 D-7）：
 * 1. 总览四项均为单表标量统计，全部显式只统计有效行；有效报名 status IN (0,1,3)；
 * 2. 趋势窗口 [今天-(days-1) 00:00:00, 明天 00:00:00)，Asia/Shanghai 本地日期；
 * 3. 分日聚合走单表 GROUP BY XML（无 JOIN，避免扇出），Java 侧按日期升序连续补零。
 *
 * @author campus-activity
 */
@Service
@Slf4j
public class DashboardServiceImpl implements DashboardService {

    /**
     * 趋势默认天数
     */
    private static final int TREND_DEFAULT_DAYS = 7;

    /**
     * 趋势最小天数
     */
    private static final int TREND_MIN_DAYS = 1;

    /**
     * 趋势最大天数
     */
    private static final int TREND_MAX_DAYS = 30;

    /**
     * 业务时区（与库 TIME_ZONE=+08:00 对齐）
     */
    private static final ZoneId ZONE_ID = ZoneId.of("Asia/Shanghai");

    @Resource
    private UserService userService;

    @Resource
    private ActivityService activityService;

    @Resource
    private ActivitySignUpService activitySignUpService;

    @Resource
    private ActivityMapper activityMapper;

    @Resource
    private ActivitySignUpMapper activitySignUpMapper;

    @Resource
    private StudentCreditRecordMapper studentCreditRecordMapper;

    @Override
    public DashboardOverviewVO getOverview() {
        DashboardOverviewVO overviewVO = new DashboardOverviewVO();
        // MP 自动拼接逻辑删除条件 deleteTime IS NULL
        overviewVO.setUserCount(userService.count());
        overviewVO.setActivityCount(activityService.count());
        QueryWrapper<ActivitySignUp> signUpWrapper = new QueryWrapper<>();
        signUpWrapper.in("status", ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES);
        overviewVO.setSignUpCount(activitySignUpService.count(signUpWrapper));
        BigDecimal totalCredit = studentCreditRecordMapper.selectTotalCredit();
        overviewVO.setTotalCredit(totalCredit == null
                ? BigDecimal.ZERO.setScale(2) : totalCredit);
        return overviewVO;
    }

    @Override
    public List<TrendVO> getActivityTrend(String days) {
        int dayCount = parseDays(days);
        LocalDate today = LocalDate.now(ZONE_ID);
        LocalDate startDate = today.minusDays(dayCount - 1L);
        Date startTime = Date.from(startDate.atStartOfDay(ZONE_ID).toInstant());
        Date endTime = Date.from(today.plusDays(1L).atStartOfDay(ZONE_ID).toInstant());

        Map<String, TrendVO> merged = new HashMap<>(dayCount * 2);
        List<TrendVO> activityRows = activityMapper.countDailyCreated(startTime, endTime);
        if (activityRows != null) {
            for (TrendVO row : activityRows) {
                if (row == null || StringUtils.isBlank(row.getDate())) {
                    continue;
                }
                TrendVO target = merged.computeIfAbsent(row.getDate(), this::newZeroTrend);
                target.setActivityCount(row.getActivityCount() == null ? 0L : row.getActivityCount());
            }
        }
        List<TrendVO> signUpRows = activitySignUpMapper.countDailyEffective(startTime, endTime);
        if (signUpRows != null) {
            for (TrendVO row : signUpRows) {
                if (row == null || StringUtils.isBlank(row.getDate())) {
                    continue;
                }
                TrendVO target = merged.computeIfAbsent(row.getDate(), this::newZeroTrend);
                target.setSignUpCount(row.getSignUpCount() == null ? 0L : row.getSignUpCount());
            }
        }

        List<TrendVO> result = new ArrayList<>(dayCount);
        for (int i = 0; i < dayCount; i++) {
            String dateKey = startDate.plusDays(i).toString();
            TrendVO day = merged.get(dateKey);
            if (day == null) {
                day = newZeroTrend(dateKey);
            }
            if (day.getActivityCount() == null) {
                day.setActivityCount(0L);
            }
            if (day.getSignUpCount() == null) {
                day.setSignUpCount(0L);
            }
            result.add(day);
        }
        return result;
    }

    /**
     * 解析并校验天数参数：缺省/空白为 7，允许 1~30 的整数，其余返回 40000
     *
     * @param days 原始 days 参数
     * @return 合法天数
     */
    private int parseDays(String days) {
        String trimmed = StringUtils.trimToNull(days);
        if (trimmed == null) {
            return TREND_DEFAULT_DAYS;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(trimmed);
        } catch (NumberFormatException e) {
            throw new com.yupi.springbootinit.exception.BusinessException(
                    ErrorCode.PARAMS_ERROR, "days 必须为 1~30 的整数");
        }
        ThrowUtils.throwIf(parsed < TREND_MIN_DAYS || parsed > TREND_MAX_DAYS,
                ErrorCode.PARAMS_ERROR, "days 必须为 1~30 的整数");
        return parsed;
    }

    /**
     * 构造零值趋势日对象
     *
     * @param date 日期字符串 yyyy-MM-dd
     * @return 零值 VO
     */
    private TrendVO newZeroTrend(String date) {
        TrendVO vo = new TrendVO();
        vo.setDate(date);
        vo.setActivityCount(0L);
        vo.setSignUpCount(0L);
        return vo;
    }
}
