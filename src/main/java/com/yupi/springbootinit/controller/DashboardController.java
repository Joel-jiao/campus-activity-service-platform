package com.yupi.springbootinit.controller;

import com.yupi.springbootinit.annotation.AuthCheck;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.model.vo.DashboardOverviewVO;
import com.yupi.springbootinit.model.vo.TrendVO;
import com.yupi.springbootinit.service.DashboardService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

/**
 * 管理端看板接口（R7 M9 / G8）
 * <p>
 * 仅管理员可访问：GET /dashboard/overview、GET /dashboard/activity/trend；
 * 口径见 R7 D-7，days 以字符串接收由 Service 统一解析，非法值返回 40000。
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/dashboard")
@Slf4j
public class DashboardController {

    @Resource
    private DashboardService dashboardService;

    /**
     * 看板总览（有效用户/活动/有效报名/学分总量）
     *
     * @return 总览 VO
     */
    @GetMapping("/overview")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<DashboardOverviewVO> getOverview() {
        return ResultUtils.success(dashboardService.getOverview());
    }

    /**
     * 近 N 天活动与报名趋势（缺省 7 天，允许 1~30）
     *
     * @param days 天数参数（可选，字符串接收）
     * @return 日期升序、连续补零的趋势列表
     */
    @GetMapping("/activity/trend")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<TrendVO>> getActivityTrend(
            @RequestParam(value = "days", required = false) String days) {
        return ResultUtils.success(dashboardService.getActivityTrend(days));
    }
}
