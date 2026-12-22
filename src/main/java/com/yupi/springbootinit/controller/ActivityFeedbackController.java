package com.yupi.springbootinit.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.OperationLog;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.model.dto.feedback.FeedbackAddRequest;
import com.yupi.springbootinit.model.dto.feedback.FeedbackQueryRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.FeedbackPageVO;
import com.yupi.springbootinit.model.vo.FeedbackVO;
import com.yupi.springbootinit.service.ActivityFeedbackService;
import com.yupi.springbootinit.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

/**
 * 活动评价接口（M8 / G7）：提交/覆写、我的分页、公开分页（含统计）、删除，共 4 个端点。
 * <p>
 * 路径与归档权威契约 plan-backend.md §5.2.8、M8 模块表严格一致（统一 context-path /api）。
 * 鉴权分工（R6 D-4/D-7/D-8）：
 * <ul>
 *     <li>/add、/my/list/page/vo、/delete 需登录，资格/归属/管理员判定在 Service；</li>
 *     <li>/list/page/vo 为公开匿名端点，方法不读取登录态，且 activityId 必填，禁止全表分页；</li>
 *     <li>匿名访问需登录端点由登录解析/拦截器统一返回 40100。</li>
 * </ul>
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/activityFeedback")
@Slf4j
public class ActivityFeedbackController {

    @Resource
    private ActivityFeedbackService activityFeedbackService;

    @Resource
    private UserService userService;

    /**
     * 提交/覆写我的活动评价（重复提交按同一 id 覆写）
     *
     * @param feedbackAddRequest 评价内容
     * @param httpRequest        HTTP 请求（取登录态）
     * @return 评价 id（覆写时为原 id；Long 经全局 Jackson 序列化为字符串）
     */
    @PostMapping("/add")
    @OperationLog(module = "feedback", operationType = "CREATE", description = "提交/覆写活动评价")
    public BaseResponse<Long> addFeedback(@RequestBody FeedbackAddRequest feedbackAddRequest,
                                           HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(activityFeedbackService.addFeedback(feedbackAddRequest, loginUser));
    }

    /**
     * 我的评价分页（强制本人；可按 activityId 过滤）
     *
     * @param feedbackQueryRequest 查询请求
     * @param httpRequest          HTTP 请求（取登录态）
     * @return 评价 VO 分页
     */
    @PostMapping("/my/list/page/vo")
    public BaseResponse<Page<FeedbackVO>> listMyFeedbackVOByPage(
            @RequestBody FeedbackQueryRequest feedbackQueryRequest, HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(activityFeedbackService.listMyFeedbackVOPage(feedbackQueryRequest, loginUser));
    }

    /**
     * 公开活动评价分页（匿名可访问；activityId 必填），响应额外携带均分/总数/五档分布。
     * <p>
     * 刻意不声明 HttpServletRequest、不调用 getLoginUser，保证匿名可达。
     *
     * @param feedbackQueryRequest 查询请求（activityId 必填）
     * @return 评价分页 + 聚合统计
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<FeedbackPageVO> listFeedbackVOByPage(
            @RequestBody FeedbackQueryRequest feedbackQueryRequest) {
        return ResultUtils.success(activityFeedbackService.listFeedbackVOPage(feedbackQueryRequest));
    }

    /**
     * 删除评价（本人或管理员；不存在 40400，无权 40310）
     *
     * @param deleteRequest 删除请求（评价 id）
     * @param httpRequest   HTTP 请求（取登录态）
     * @return 是否成功
     */
    @PostMapping("/delete")
    @OperationLog(module = "feedback", operationType = "DELETE", description = "删除活动评价")
    public BaseResponse<Boolean> deleteFeedback(@RequestBody DeleteRequest deleteRequest,
                                                HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(activityFeedbackService.deleteFeedback(deleteRequest, loginUser));
    }
}
