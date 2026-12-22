package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 签到记录展示对象（活动签到名单分页 /activityCheckIn/list/page/vo）
 * <p>
 * 包含 activity_check_in 的 14 个业务字段（不含逻辑删除标记 deleteTime），
 * 扩展签到状态/方式中文文案与活动冗余展示字段（批量装配，避免 N+1）。
 *
 * @author campus-activity
 */
@Data
public class CheckInVO implements Serializable {

    /**
     * 签到记录 id
     */
    private Long id;

    /**
     * 活动 id
     */
    private Long activityId;

    /**
     * 签到用户 id
     */
    private Long userId;

    /**
     * 对应报名记录 id
     */
    private Long signUpId;

    /**
     * 学号（签到快照）
     */
    private String studentNo;

    /**
     * 姓名（签到快照）
     */
    private String userName;

    /**
     * 签到时间
     */
    private Date checkInTime;

    /**
     * 签到方式：1-扫码 2-手动 3-定位 4-补签
     */
    private Integer checkInType;

    /**
     * 签到码/动态口令（审计留存）
     */
    private String checkInCode;

    /**
     * 签到地点/定位文本
     */
    private String location;

    /**
     * 签到 IP
     */
    private String ipAddress;

    /**
     * 签到状态：1-正常 2-迟到 3-补签 4-无效
     */
    private Integer status;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 签到状态中文文案（CheckInStatusEnum）
     */
    private String statusText;

    /**
     * 签到方式中文文案（CheckInTypeEnum）
     */
    private String checkInTypeText;

    /**
     * 活动标题（冗余自 activity）
     */
    private String activityTitle;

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

    private static final long serialVersionUID = 1L;
}
