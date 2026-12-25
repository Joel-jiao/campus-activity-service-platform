package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 学分记录视图对象（M6 我的分页与管理端分页的 records 元素）
 * <p>
 * 在 StudentCreditRecord 业务列基础上补充两个展示字段：
 * {@link #creditTypeText} 类型中文、{@link #activityTitle} 活动标题（批量 IN 装配，禁止 N+1）。
 * 不返回 deleteTime 逻辑删除标记。
 *
 * @author campus-activity
 */
@Data
public class CreditVO implements Serializable {

    /**
     * 学分记录 id
     */
    private Long id;

    /**
     * 获得学生 id
     */
    private Long userId;

    /**
     * 学号（发放时快照）
     */
    private String studentNo;

    /**
     * 姓名（发放时快照）
     */
    private String userName;

    /**
     * 来源活动 id
     */
    private Long activityId;

    /**
     * 本次学分/综测分/志愿时长
     */
    private BigDecimal credit;

    /**
     * 分值类型值：A / B / C / D / STUDY_HOURS
     */
    private String creditType;

    /**
     * 分值类型中文文本（A类思想品德素质 / B类科学文化素质 / C类身体心理素质 / D类就业创业能力 / 学时）
     */
    private String creditTypeText;

    /**
     * 学年快照（发放时取自活动，YYYY-YYYY）
     */
    private String schoolYear;

    /**
     * 学期快照（发放时取自活动：第一学期/第二学期）
     */
    private String semester;

    /**
     * 来源活动标题（活动被逻辑删除时为 null，与 R3 报名 VO 同行为）
     */
    private String activityTitle;

    /**
     * 获得时间
     */
    private Date acquireTime;

    /**
     * 发放备注
     */
    private String remark;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    private static final long serialVersionUID = 1L;
}
