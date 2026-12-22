package com.yupi.springbootinit.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.AuthCheck;
import com.yupi.springbootinit.annotation.OperationLog;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.model.dto.notification.NotificationQueryRequest;
import com.yupi.springbootinit.model.dto.notification.NotificationSendRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.NotificationVO;
import com.yupi.springbootinit.service.NotificationService;
import com.yupi.springbootinit.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

/**
 * 站内通知接口（M7 / G7）：我的分页、未读数、单读、全部已读、删除、管理员群发，共 6 个端点。
 * <p>
 * 路径与归档权威契约 plan-backend.md §5.2.7、M7 模块表严格一致（统一 context-path /api）。
 * 鉴权分工（R6 D-3）：
 * <ul>
 *     <li>前 5 个端点仅登录即可，Service 强制资源归属本人，越权返回 40310；</li>
 *     <li>/send 加 {@link AuthCheck} 管理员角色，普通用户得到 40101；</li>
 *     <li>匿名访问任意端点由登录解析/拦截器统一返回 40100；</li>
 *     <li>/read/all 不声明 @RequestBody，规避零字节 POST body 触发消息转换异常（R6 D-3）。</li>
 * </ul>
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/notification")
@Slf4j
public class NotificationController {

    @Resource
    private NotificationService notificationService;

    @Resource
    private UserService userService;

    /**
     * 我的通知分页（强制本人；可按 notifyType/isRead 过滤）
     *
     * @param request     查询请求
     * @param httpRequest HTTP 请求（取登录态）
     * @return 通知 VO 分页
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<Page<NotificationVO>> listNotificationVOByPage(
            @RequestBody NotificationQueryRequest request, HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(notificationService.listNotificationVOPage(request, loginUser));
    }

    /**
     * 我的未读通知数（GET 无请求体；Long 经全局 Jackson 序列化为字符串）
     *
     * @param httpRequest HTTP 请求（取登录态）
     * @return 未读条数
     */
    @GetMapping("/unread/count")
    public BaseResponse<Long> getUnreadCount(HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(notificationService.getUnreadCount(loginUser));
    }

    /**
     * 标记单条通知已读（幂等，保留首次 readTime）
     *
     * @param idRequest   通知 id
     * @param httpRequest HTTP 请求（取登录态）
     * @return 是否成功
     */
    @PostMapping("/read")
    @OperationLog(module = "notification", operationType = "UPDATE", description = "标记单条通知已读")
    public BaseResponse<Boolean> readNotification(@RequestBody IdRequest idRequest,
                                                   HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(notificationService.readNotification(idRequest, loginUser));
    }

    /**
     * 一键已读我的全部未读通知。
     * <p>
     * 刻意不声明 @RequestBody：该端点不需要参数，空 body/零字节 POST 也必须正常工作，
     * 避免触发既有全局消息转换异常（R6 D-3，本轮不修改全局异常处理）。
     *
     * @param httpRequest HTTP 请求（取登录态）
     * @return 本次被置为已读的条数
     */
    @PostMapping("/read/all")
    @OperationLog(module = "notification", operationType = "UPDATE", description = "标记全部通知已读")
    public BaseResponse<Integer> readAllNotifications(HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(notificationService.readAllNotifications(loginUser));
    }

    /**
     * 删除本人通知（逻辑删除；不存在 40400，非本人 40310）
     *
     * @param deleteRequest 通知 id（DeleteRequest 与 read 的 IdRequest 同构但语义分离）
     * @param httpRequest   HTTP 请求（取登录态）
     * @return 是否成功
     */
    @PostMapping("/delete")
    @OperationLog(module = "notification", operationType = "DELETE", description = "删除本人通知")
    public BaseResponse<Boolean> deleteNotification(@RequestBody DeleteRequest deleteRequest,
                                                    HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(notificationService.deleteNotification(deleteRequest, loginUser));
    }

    /**
     * 管理员群发站内通知（普通用户访问由 @AuthCheck 拦截为 40101）
     *
     * @param sendRequest 群发请求（接收人/标题/类型/业务关联）
     * @param httpRequest HTTP 请求（取登录态）
     * @return 实际写入条数（无效接收人被跳过）
     */
    @PostMapping("/send")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @OperationLog(module = "notification", operationType = "CREATE",
            description = "管理员群发通知（去重 1–200）", targetIdField = "bizId")
    public BaseResponse<Integer> sendNotifications(@RequestBody NotificationSendRequest sendRequest,
                                                   HttpServletRequest httpRequest) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(notificationService.sendNotifications(sendRequest, loginUser));
    }
}
