package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 活动实时统计 VO（/activity/statistics）
 * <p>
 * 各计数对应 activity_sign_up.status：
 * 0-待审核 1-已报名 2-已取消 3-已签到 4-爽约 5-报名驳回。
 * 计数字段使用 Integer（活动报名规模在 int 范围内），以保持 JSON 数值类型。
 *
 * @author campus-activity
 */
@Data
public class ActivityStatisticsVO implements Serializable {

    /**
     * 活动 id
     */
    private Long activityId;

    /**
     * 有效报名总数（C8 口径：status IN (0,1,3)，待审先占名额 + 已通过 + 已签到）
     */
    private Integer effectiveCount = 0;

    /**
     * 待审核报名数（status=0）
     */
    private Integer pendingCount = 0;

    /**
     * 已通过/已报名数（status=1）
     */
    private Integer approvedCount = 0;

    /**
     * 已签到数（status=3）
     */
    private Integer checkedInCount = 0;

    /**
     * 已取消数（status=2）
     */
    private Integer canceledCount = 0;

    /**
     * 爽约数（status=4）
     */
    private Integer absentCount = 0;

    /**
     * 报名驳回数（status=5）
     */
    private Integer rejectedCount = 0;

    private static final long serialVersionUID = 1L;
}
