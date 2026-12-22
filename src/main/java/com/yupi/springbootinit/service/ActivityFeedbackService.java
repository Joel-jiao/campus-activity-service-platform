package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.model.dto.feedback.FeedbackAddRequest;
import com.yupi.springbootinit.model.dto.feedback.FeedbackQueryRequest;
import com.yupi.springbootinit.model.entity.ActivityFeedback;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.FeedbackPageVO;
import com.yupi.springbootinit.model.vo.FeedbackVO;

/**
 * 活动评价服务（M8 / G7）：提交/覆写、我的分页、公开分页（含评分统计）、删除。
 *
 * @author campus-activity
 */
public interface ActivityFeedbackService extends IService<ActivityFeedback> {

    /**
     * 提交评价；同一用户对同一活动已有有效评价时按原 id 覆写（upsert），返回评价 id（覆写为原 id）。
     * <p>
     * 校验顺序固定：登录 → 参数 → 活动存在(40400) → 活动已结束(40318) → 报名资格(40315)；
     * 事务内对活动行 FOR UPDATE 加锁后查-写，唯一键冲突再兜底转覆写。
     *
     * @param request   评价提交请求
     * @param loginUser 当前登录用户
     * @return 评价 id（重复提交覆写时为首次评价 id）
     */
    Long addFeedback(FeedbackAddRequest request, User loginUser);

    /**
     * 我的评价分页（服务端强制 userId=当前登录人；activityId 可选）。
     *
     * @param request   查询请求
     * @param loginUser 当前登录用户
     * @return 评价 VO 分页
     */
    Page<FeedbackVO> listMyFeedbackVOPage(FeedbackQueryRequest request, User loginUser);

    /**
     * 公开活动评价分页（匿名可访问；activityId 必填），并携带均分、总数与 5→1 评分分布。
     *
     * @param request 查询请求（activityId 必填）
     * @return 评价分页 + 聚合统计载体
     */
    FeedbackPageVO listFeedbackVOPage(FeedbackQueryRequest request);

    /**
     * 删除评价（逻辑删除）：评价不存在 40400；仅评价本人或管理员可删，否则 40310。
     *
     * @param deleteRequest 评价 id
     * @param loginUser     当前登录用户
     * @return 是否成功
     */
    Boolean deleteFeedback(DeleteRequest deleteRequest, User loginUser);
}
