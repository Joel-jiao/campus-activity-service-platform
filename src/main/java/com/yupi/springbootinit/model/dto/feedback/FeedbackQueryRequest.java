package com.yupi.springbootinit.model.dto.feedback;

import com.yupi.springbootinit.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 活动评价分页查询请求（M8 / G7）
 * <p>
 * 同一模型服务两个端点：
 * 1. POST /activityFeedback/my/list/page/vo（登录）：服务端强制 userId=当前登录人，
 *    activityId 可选；
 * 2. POST /activityFeedback/list/page/vo（公开匿名）：<b>activityId 必填</b>，
 *    缺失/非正报 40000，禁止公开全表分页（R6 D-7）。
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class FeedbackQueryRequest extends PageRequest implements Serializable {

    /**
     * 活动 id：公开列表必填；我的列表可选（用于只看某活动下本人评价）
     */
    private Long activityId;

    private static final long serialVersionUID = 1L;
}
