package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.model.dto.notification.NotificationQueryRequest;
import com.yupi.springbootinit.model.dto.notification.NotificationSendRequest;
import com.yupi.springbootinit.model.entity.Notification;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.NotificationVO;

import java.util.Collection;

/**
 * 站内通知服务（R2 最小写入能力）
 * <p>
 * R2 仅提供单条/批量落库，接入「审核结果、活动取消」两个触发点；
 * 通知查询、已读、未读数等接口在 R6/M7 实现。
 *
 * @author campus-activity
 */
public interface NotificationService extends IService<Notification> {

    /**
     * 发送单条通知
     *
     * @param userId     接收人 id
     * @param title      标题（必填，超长截断到列长 256）
     * @param content    正文（可空，超长截断到列长 1024）
     * @param notifyType 通知类型：system/activity/audit/signUp
     * @param bizType    关联业务类型，如 activity
     * @param bizId      关联业务主键
     * @return 新通知 id
     */
    Long send(Long userId, String title, String content, String notifyType, String bizType, Long bizId);

    /**
     * 批量发送通知（自动过滤 null、按接收人去重）
     *
     * @param userIds    接收人 id 集合
     * @param title      标题
     * @param content    正文
     * @param notifyType 通知类型
     * @param bizType    关联业务类型
     * @param bizId      关联业务主键
     * @return 实际写入条数
     */
    int sendBatch(Collection<Long> userIds, String title, String content, String notifyType, String bizType, Long bizId);

    // ==================== R6/M7 通知查询、已读、删除、群发与事务提交后旁路（G7） ====================

    /**
     * 我的通知分页（服务端强制 userId=当前登录人；排序白名单仅 createTime，默认 createTime,id 双倒序）
     *
     * @param request   查询请求（notifyType/isRead 可选）
     * @param loginUser 当前登录用户
     * @return 通知 VO 分页（含 notifyTypeText）
     */
    Page<NotificationVO> listNotificationVOPage(NotificationQueryRequest request, User loginUser);

    /**
     * 我的未读通知数
     *
     * @param loginUser 当前登录用户
     * @return 未读条数
     */
    long getUnreadCount(User loginUser);

    /**
     * 标记单条通知已读（幂等：已读直接成功并保留首次 readTime；不存在 40400；非本人 40310）
     *
     * @param idRequest 通知 id
     * @param loginUser 当前登录用户
     * @return 是否成功
     */
    Boolean readNotification(IdRequest idRequest, User loginUser);

    /**
     * 一键已读当前用户全部未读通知（无请求体；返回本次 affected 条数）
     *
     * @param loginUser 当前登录用户
     * @return 被置为已读的条数
     */
    Integer readAllNotifications(User loginUser);

    /**
     * 删除本人通知（逻辑删除；不存在/已删 40400；非本人 40310；重复删除 40400）
     *
     * @param deleteRequest 通知 id
     * @param loginUser     当前登录用户
     * @return 是否成功
     */
    Boolean deleteNotification(DeleteRequest deleteRequest, User loginUser);

    /**
     * 管理员群发通知的服务端编排：参数校验、去重截断 200、仅对存活用户写入，返回实际写入数。
     * 管理员角色由 Controller 的 {@code @AuthCheck} 保证（普通用户 40101）。
     *
     * @param sendRequest 群发请求
     * @param loginUser   当前管理员
     * @return 实际写入条数（无效/已删接收人被跳过且不报错）
     */
    Integer sendNotifications(NotificationSendRequest sendRequest, User loginUser);

    /**
     * 事务提交后发送单条通知的安全旁路：存在事务同步则注册 afterCommit 发送，无事务立即发送；
     * 内部捕获并记录全部异常，绝不向调用方抛出（R6 D-1）。
     *
     * @param userId     接收人 id
     * @param title      标题
     * @param content    正文
     * @param notifyType 通知类型
     * @param bizType    关联业务类型
     * @param bizId      关联业务主键
     */
    void sendAfterCommit(Long userId, String title, String content, String notifyType, String bizType, Long bizId);

    /**
     * 事务提交后批量发送通知的安全旁路，语义同 {@link #sendAfterCommit}（R6 D-1）。
     *
     * @param userIds    接收人 id 集合
     * @param title      标题
     * @param content    正文
     * @param notifyType 通知类型
     * @param bizType    关联业务类型
     * @param bizId      关联业务主键
     */
    void sendBatchAfterCommit(Collection<Long> userIds, String title, String content, String notifyType,
                              String bizType, Long bizId);
}
