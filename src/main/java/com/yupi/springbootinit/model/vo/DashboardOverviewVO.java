package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 管理端看板总览视图（R7 M9，GET /dashboard/overview，仅管理员）
 * <p>
 * 口径（R7 D-7）：全部只统计有效行（deleteTime IS NULL）；
 * signUpCount 统计有效报名 status IN (0,1,3)（待审核/已通过/已签到）；
 * totalCredit 为有效学分行 SUM(credit)，无记录时固定 0.00。
 *
 * @author campus-activity
 */
@Data
public class DashboardOverviewVO implements Serializable {

    /**
     * 有效用户数（user.deleteTime IS NULL）
     */
    private Long userCount;

    /**
     * 有效活动数（activity.deleteTime IS NULL）
     */
    private Long activityCount;

    /**
     * 有效报名数（activity_sign_up.deleteTime IS NULL AND status IN (0,1,3)）
     */
    private Long signUpCount;

    /**
     * 有效学分总量（student_credit_record.deleteTime IS NULL 的 credit 求和，保留 2 位小数）
     */
    private BigDecimal totalCredit;

    private static final long serialVersionUID = 1L;
}
