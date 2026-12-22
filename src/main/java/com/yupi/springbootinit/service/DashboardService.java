package com.yupi.springbootinit.service;

import com.yupi.springbootinit.model.vo.DashboardOverviewVO;
import com.yupi.springbootinit.model.vo.TrendVO;

import java.util.List;

/**
 * 管理端看板服务（R7 M9 / G8）
 * <p>
 * 统计口径见 R7 D-7：全部只统计有效行（deleteTime IS NULL），
 * 有效报名状态为 ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES = [0,1,3]。
 *
 * @author campus-activity
 */
public interface DashboardService {

    /**
     * 看板总览：有效用户数/有效活动数/有效报名数/有效学分总量
     *
     * @return 总览 VO
     */
    DashboardOverviewVO getOverview();

    /**
     * 近 N 天活动新建与有效报名趋势（缺省 7 天，允许 1~30 天，非法返回 40000）
     *
     * @param days 天数参数（字符串接收，避免类型转换落 500）
     * @return 日期升序、连续补零的趋势列表
     */
    List<TrendVO> getActivityTrend(String days);
}
