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
     * 活动简介/详情（≤5000）
     */
    private String activityDesc;

    /**
     * 活动分类 id（必填，须为启用状态）
     */
    private Long categoryId;

    /**
     * 活动封面图 URL（≤512）
     */
    private String coverImage;

    /**
     * 活动地点（≤256）
     */
    private String location;

    /**
     * 人数上限，空/0 表示不限名额；不得为负
     */
    private Integer maxParticipants;

    /**
     * 报名开始时间（可空，格式 yyyy-MM-dd HH:mm:ss）
     */
    private Date signUpStartTime;

    /**
     * 报名结束时间（可空）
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

    private static final long serialVersionUID = 1L;
}
