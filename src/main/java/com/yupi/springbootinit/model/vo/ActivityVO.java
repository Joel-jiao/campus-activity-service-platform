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
     * 当前登录人是否已有效报名（详情实时计算；分页列表 R3 批量填充）
     */
    private Boolean registered;

    // region CORE 专项新增字段（活动详情表 25 字段）

    /**
     * 活动属性/活动类别值：A/B/C/D/STUDY_HOURS
     */
    private String activityAttr;

    /**
     * 活动属性/活动类别中文名（由 Service 按 CreditTypeEnum 填充）
     */
    private String activityAttrText;

    /**
     * 发起者电话
     */
    private String organizerPhone;

    /**
     * 发起者学工号
     */
    private String organizerStudentNo;

    /**
     * 发起单位
     */
    private String organizerUnit;

    /**
     * 面向年级
     */
    private String targetGrade;

    /**
     * 面向对象
     */
    private String targetObject;

    /**
     * 是否为社团活动：0-否 1-是
     */
    private Integer isClubActivity;

    /**
     * 活动学年（YYYY-YYYY）
     */
    private String schoolYear;

    /**
     * 活动学期：第一学期/第二学期
     */
    private String semester;

    /**
     * 学时
     */
    private BigDecimal studyHours;

    /**
     * 视频链接
     */
    private String videoLink;

    /**
     * 面向群体
     */
    private String targetGroup;

    /**
     * 注意事项
     */
    private String notes;

    /**
     * 活动图片 URL（多个逗号分隔）
     */
    private String activityImages;

    /**
     * 申请时间（服务端创建时写入，只读）
     */
    private Date applyTime;

    /**
     * 当前登录人是否完成活动（仅详情按 viewer 派生：sign_up.status=3 已签到 → true；列表为 null）
     */
    private Boolean completed;

    // endregion

    private static final long serialVersionUID = 1L;
}
