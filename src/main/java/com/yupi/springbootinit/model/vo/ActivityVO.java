package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 活动展示对象（详情与分页列表共用）
 * <p>
 * 在活动实体字段基础上补充：分类名、剩余名额、当前登录人是否已报名。
 * 审核字段对非发起人/非管理员视角由 Service 脱敏。
 *
 * @author campus-activity
 */
@Data
public class ActivityVO implements Serializable {

    /**
     * 活动 id
     */
    private Long id;

    /**
     * 活动标题
     */
    private String activityTitle;

    /**
     * 活动简介/详情
     */
    private String activityDesc;

    /**
     * 分类 id
     */
    private Long categoryId;

    /**
     * 分类名称（批量装配，避免 N+1）
     */
    private String categoryName;

    /**
     * 封面图 URL
     */
    private String coverImage;

    /**
     * 活动地点
     */
    private String location;

    /**
     * 发起人 id
     */
    private Long organizerId;

    /**
     * 发起人姓名快照
     */
    private String organizerName;

    /**
     * 人数上限，0 表示不限
     */
    private Integer maxParticipants;

    /**
     * 当前有效报名人数
     */
    private Integer currentParticipants;

    /**
     * 剩余名额；null 表示不限名额（maxParticipants=0），否则为 max-current（下限 0）
     */
    private Integer remainingParticipants;

    /**
     * 学分
     */
    private BigDecimal credit;

    /**
     * 报名是否需审核：0-否 1-是
     */
    private Integer needAudit;

    /**
     * 活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消
     */
    private Integer status;

    /**
     * 报名开始时间
     */
    private Date signUpStartTime;

    /**
     * 报名结束时间
     */
    private Date signUpEndTime;

    /**
     * 活动开始时间
     */
    private Date startTime;

    /**
     * 活动结束时间
     */
    private Date endTime;

    /**
     * 审核人 id（非特权视角脱敏为 null）
     */
    private Long auditUserId;

    /**
     * 审核时间
     */
    private Date auditTime;

    /**
     * 审核意见/驳回原因（非特权视角脱敏为 null）
     */
    private String auditRemark;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 当前登录人是否已有效报名（详情实时计算；分页列表 R2 固定 false 占位，R3 批量填充）
     */
    private Boolean registered;

    private static final long serialVersionUID = 1L;
}
