package com.yupi.springbootinit.model.dto.activity;

import com.yupi.springbootinit.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 活动分页查询请求（公开 / 我的 / 管理端共用，服务端按入口强制不同条件）
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class ActivityQueryRequest extends PageRequest implements Serializable {

    /**
     * 标题关键字（模糊匹配 activityTitle）
     */
    private String keyword;

    /**
     * 分类 id（精确）
     */
    private Long categoryId;

    /**
     * 活动状态（公开列表由服务端强制为 1，忽略此入参；我的/管理端可用）
     */
    private Integer status;

    /**
     * 发起人 id（我的列表由服务端强制为当前登录人，忽略此入参；管理端可用）
     */
    private Long organizerId;

    /**
     * 活动开始时间范围-下界（按 startTime 过滤，&gt;=）
     */
    private Date startTimeBegin;

    /**
     * 活动开始时间范围-上界（按 startTime 过滤，&lt;=）
     */
    private Date startTimeEnd;

    private static final long serialVersionUID = 1L;
}
