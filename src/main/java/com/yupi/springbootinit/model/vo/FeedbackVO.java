package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 活动评价视图对象（M8 / G7，我的评价分页与公开评价分页的 records 元素）
 * <p>
 * 在 {@link com.yupi.springbootinit.model.entity.ActivityFeedback} 业务列基础上补充：
 * {@link #imageList}（images 逗号串拆分后的数组，空 images 为空列表而非 null）与
 * {@link #activityTitle}（活动标题，批量 IN 装配禁止 N+1；活动被逻辑删除时为 null）。
 * 不返回 deleteTime 逻辑删除标记。
 *
 * @author campus-activity
 */
@Data
public class FeedbackVO implements Serializable {

    /**
     * 评价 id
     */
    private Long id;

    /**
     * 活动 id
     */
    private Long activityId;

    /**
     * 评价用户 id
     */
    private Long userId;

    /**
     * 学号（提交时从报名行/用户快照）
     */
    private String studentNo;

    /**
     * 姓名（提交时快照）
     */
    private String userName;

    /**
     * 评分 1~5
     */
    private Integer score;

    /**
     * 评价正文
     */
    private String content;

    /**
     * 图片 URL 原始逗号串（已规范化）
     */
    private String images;

    /**
     * 图片 URL 列表（由 images 拆分，保证非 null）
     */
    private List<String> imageList;

    /**
     * 活动标题（批量装配；活动缺失/已删时为 null）
     */
    private String activityTitle;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间（覆写评价时刷新；id 与 createTime 不变）
     */
    private Date updateTime;

    private static final long serialVersionUID = 1L;
}
