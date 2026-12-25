package com.yupi.springbootinit.model.dto.activity;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 新增活动请求
 * <p>
 * 严格只含前端可提交的业务字段；status / currentParticipants / version /
 * audit* / organizer* 均由服务端维护，禁止放入请求（agent.md §5.4）。
 *
 * @author campus-activity
 */
@Data
public class ActivityAddRequest implements Serializable {

    /**
     * 活动标题（必填，≤256）
     */
    private String activityTitle;

    /**
     * 活动简介/详情（必填，≤5000）
     */
    private String activityDesc;

    /**
     * 活动大类 id（必填，关联 activity_category，须为启用状态）
     */
    private Long categoryId;

    /**
     * 活动封面图 URL（≤512）
     */
    private String coverImage;

    /**
     * 活动地点（必填，≤256）
     */
    private String location;

    /**
     * 招募人数（必填，≥0；0 表示不限名额）
     */
    private Integer maxParticipants;

    /**
     * 活动申请开始时间（必填，格式 yyyy-MM-dd HH:mm:ss）
     */
    private Date signUpStartTime;

    /**
     * 活动申请结束时间（必填）
     */
    private Date signUpEndTime;

    /**
     * 活动开始时间（必填）
     */
    private Date startTime;

    /**
     * 活动结束时间（必填，须晚于开始时间）
     */
    private Date endTime;

    /**
     * 本活动可获得学分（0~99.99，空则 0）
     */
    private BigDecimal credit;

    /**
     * 报名是否需审核：0-直接报名 1-需审核；空则 0
     */
    private Integer needAudit;

    // region CORE 专项新增字段（活动详情表 25 字段，申请时间 applyTime 由服务端写入不入请求）

    /**
     * 活动属性/活动类别（必填）：A/B/C/D/STUDY_HOURS（CreditTypeEnum）
     */
    private String activityAttr;

    /**
     * 发起者电话（必填，11 位手机号；创建时为空默认带出登录人 userPhone）
     */
    private String organizerPhone;

    /**
     * 发起者学工号（必填，≤32；创建时为空默认带出登录人 studentNo）
     */
    private String organizerStudentNo;

    /**
     * 发起单位（可空，≤64；创建时为空默认带出登录人 userCollege）
     */
    private String organizerUnit;

    /**
     * 面向年级（必填，≤64）
     */
    private String targetGrade;

    /**
     * 面向对象（必填，≤64）
     */
    private String targetObject;

    /**
     * 是否为社团活动（必填）：0-否 1-是
     */
    private Integer isClubActivity;

    /**
     * 活动学年（必填，YYYY-YYYY 且相邻年，如 2026-2027）
     */
    private String schoolYear;

    /**
     * 活动学期（必填）：第一学期 / 第二学期
     */
    private String semester;

    /**
     * 学时（必填，0~99.99 最多两位小数；活动属性为 STUDY_HOURS 时须大于 0）
     */
    private BigDecimal studyHours;

    /**
     * 视频链接（可空，http:// 或 https:// 开头，≤512）
     */
    private String videoLink;

    /**
     * 面向群体（必填，≤64）
     */
    private String targetGroup;

    /**
     * 注意事项（可空，≤1024）
     */
    private String notes;

    /**
     * 活动图片 URL（可空，多个逗号分隔，≤1024）
     */
    private String activityImages;

    // endregion

    private static final long serialVersionUID = 1L;
}
