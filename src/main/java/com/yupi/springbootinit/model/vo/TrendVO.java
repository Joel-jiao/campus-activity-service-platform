package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 看板活动/报名日趋势视图（R7 M9，GET /dashboard/activity/trend，仅管理员）
 * <p>
 * 口径（R7 D-7）：按 Asia/Shanghai 本地日期，窗口内日期升序连续补零；
 * activityCount = 当日新建有效活动数（activity.createTime，deleteTime IS NULL）；
 * signUpCount = 当日新增有效报名数（activity_sign_up.createTime，deleteTime IS NULL 且 status IN (0,1,3)）。
 *
 * @author campus-activity
 */
@Data
public class TrendVO implements Serializable {

    /**
     * 日期（yyyy-MM-dd）
     */
    private String date;

    /**
     * 当日新建有效活动数（无数据为 0）
     */
    private Long activityCount = 0L;

    /**
     * 当日新增有效报名数（无数据为 0）
     */
    private Long signUpCount = 0L;

    private static final long serialVersionUID = 1L;
}
