package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 报名展示对象（我的报名分页 / 活动报名名单分页共用）
 * <p>
 * 包含 activity_sign_up 的 15 个业务字段（不含逻辑删除标记 deleteTime），
 * 扩展状态中文文案与活动冗余展示字段（批量装配，避免 N+1）。
 *
 * @author campus-activity
 */
@Data
public class SignUpVO implements Serializable {

    /**
     * 报名记录 id
     */
    private Long id;

    /**
     * 活动 id
     */
    private Long activityId;

    /**
     * 报名用户 id
     */
    private Long userId;

    /**
     * 学号（报名快照）
     */
    private String studentNo;

    /**
     * 姓名（报名快照）
     */
    private String userName;

    /**
     * 学院（报名快照）
     */
    private String userCollege;

    /**
     * 班级（报名快照）
     */
    private String userClass;

    /**
     * 报名时间
     */
    private Date signUpTime;

    /**
     * 报名状态：0-待审核 1-已报名 2-已取消 3-已签到 4-爽约 5-报名驳回
     */
    private Integer status;

    /**
     * 报名审核人 id
     */
    private Long auditUserId;

    /**
     * 报名审核时间
     */
    private Date auditTime;

    /**
     * 报名审核意见/驳回原因
     */
    private String auditRemark;

    /**
     * 报名留言/备注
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

    /**
     * 状态中文文案（SignUpStatusEnum）
     */
    private String statusText;

    /**
     * 活动标题（冗余自 activity）
     */
    private String activityTitle;

    /**
     * 活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消
     */
    private Integer activityStatus;

    /**
     * 活动开始时间（冗余自 activity.startTime）
     */
    private Date activityStartTime;

    /**
     * 活动结束时间（冗余自 activity.endTime）
     */
    private Date activityEndTime;

    /**
     * 活动地点（冗余自 activity.location）
     */
    private String activityLocation;

    // region CORE 专项新增字段（我的活动 10 列）

    /**
     * 发起单位（冗余自 activity.organizerUnit）
     */
    private String organizerUnit;

    /**
     * 活动大类名称（冗余自 activity_category.categoryName）
     */
    private String activityMajorName;

    /**
     * 活动属性/活动类别值（冗余自 activity.activityAttr）
     */
    private String activityAttr;

    /**
     * 活动属性/活动类别中文名（CreditTypeEnum）
     */
    private String activityAttrText;

    /**
     * 活动积分/学分（冗余自 activity.credit）
     */
    private BigDecimal credit;

    /**
     * 活动学时（冗余自 activity.studyHours）
     */
    private BigDecimal studyHours;

    /**
     * 发起者电话（冗余自 activity.organizerPhone）
     */
    private String organizerPhone;

    /**
     * 本人是否完成活动：报名状态 status=3（已签到）→ true，其余 false
     */
    private Boolean completed;

    // endregion

    private static final long serialVersionUID = 1L;
}
