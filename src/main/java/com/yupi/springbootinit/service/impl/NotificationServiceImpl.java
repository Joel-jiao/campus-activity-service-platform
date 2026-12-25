package com.yupi.springbootinit.service.impl;

import cn.hutool.core.collection.CollUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.IdRequest;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.NotificationMapper;
import com.yupi.springbootinit.model.dto.notification.NotificationQueryRequest;
import com.yupi.springbootinit.model.dto.notification.NotificationSendRequest;
import com.yupi.springbootinit.model.entity.Notification;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.NotifyTypeEnum;
import com.yupi.springbootinit.model.vo.NotificationVO;
import com.yupi.springbootinit.service.NotificationService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.utils.SqlUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 站内通知服务实现
 * <p>
 * R2 仅提供组装与写入（send/sendBatch），由审核/取消触发点在事务 afterCommit 中调用并自行兜底；
 * R6/M7（G7）追加我的分页、未读数、单读/全部已读、逻辑删除、管理员群发编排，以及统一的
 * {@link #sendAfterCommit}/{@link #sendBatchAfterCommit} 安全旁路（R6 D-1）。
 * notification 表无 updateTime 列，本类不设置该字段；已读时间只在未读→已读条件更新时写入一次。
 *
 * @author campus-activity
 */
@Service
@Slf4j
public class NotificationServiceImpl extends ServiceImpl<NotificationMapper, Notification> implements NotificationService {

    /**
     * notification.title 列长 varchar(256)
     */
    private static final int TITLE_MAX_LENGTH = 256;

    /**
     * notification.content 列长 varchar(1024)
     */
    private static final int CONTENT_MAX_LENGTH = 1024;

    @Resource
    private UserService userService;

    @Override
    public Long send(Long userId, String title, String content, String notifyType, String bizType, Long bizId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "通知接收人不能为空");
        }
        if (StringUtils.isBlank(title)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "通知标题不能为空");
        }
        Notification notification = buildNotification(userId, title, content, notifyType, bizType, bizId);
        boolean saved = this.save(notification);
        ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "通知写入失败");
        return notification.getId();
    }

    @Override
    public int sendBatch(Collection<Long> userIds, String title, String content, String notifyType,
                         String bizType, Long bizId) {
        if (CollUtil.isEmpty(userIds)) {
            return 0;
        }
        if (StringUtils.isBlank(title)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "通知标题不能为空");
        }
        // 过滤 null 并按接收人去重，避免同一人重复收到
        List<Notification> notifications = userIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .map(userId -> buildNotification(userId, title, content, notifyType, bizType, bizId))
                .collect(Collectors.toList());
        if (notifications.isEmpty()) {
            return 0;
        }
        boolean saved = this.saveBatch(notifications);
        ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "批量通知写入失败");
        return notifications.size();
    }

    // ==================== R6/M7 查询、已读、删除、群发 ====================

    @Override
    public Page<NotificationVO> listNotificationVOPage(NotificationQueryRequest request, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null, ErrorCode.NOT_LOGIN_ERROR);
        Long userId = loginUser.getId();
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        int current = request.getCurrent();
        int pageSize = request.getPageSize();
        ThrowUtils.throwIf(current < 1, ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(pageSize < 1 || pageSize > ActivityConstant.MAX_PAGE_SIZE,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~20 之间");

        String notifyType = StringUtils.trimToNull(request.getNotifyType());
        if (notifyType != null) {
            ThrowUtils.throwIf(NotifyTypeEnum.getEnumByValue(notifyType) == null,
                    ErrorCode.PARAMS_ERROR, "通知类型非法");
        }
        Integer isRead = request.getIsRead();
        if (isRead != null) {
            ThrowUtils.throwIf(isRead != 0 && isRead != 1, ErrorCode.PARAMS_ERROR, "已读状态值非法");
        }

        QueryWrapper<Notification> queryWrapper = new QueryWrapper<>();
        // 刻意不接收请求体 userId，强制本人范围，防止水平越权
        queryWrapper.eq("userId", userId);
        queryWrapper.eq(notifyType != null, "notifyType", notifyType);
        queryWrapper.eq(isRead != null, "isRead", isRead);
        // 排序白名单仅 createTime；非法/缺省一律 createTime,id 双倒序，保证同秒顺序稳定
        String sortField = request.getSortField();
        if (SqlUtils.validSortField(sortField) && "createTime".equals(sortField)) {
            queryWrapper.orderBy(true, isAscOrder(request.getSortOrder()), "createTime");
            queryWrapper.orderByDesc("id");
        } else {
            queryWrapper.orderByDesc("createTime").orderByDesc("id");
        }

        Page<Notification> page = new Page<>(current, pageSize);
        this.page(page, queryWrapper);

        Page<NotificationVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setPages(page.getPages());
        voPage.setRecords(buildNotificationVOList(page.getRecords()));
        return voPage;
    }

    @Override
    public long getUnreadCount(User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null, ErrorCode.NOT_LOGIN_ERROR);
        return this.count(new QueryWrapper<Notification>()
                .eq("userId", loginUser.getId())
                .eq("isRead", 0));
    }

    @Override
    public Boolean readNotification(IdRequest idRequest, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null, ErrorCode.NOT_LOGIN_ERROR);
        ThrowUtils.throwIf(idRequest == null || idRequest.getId() == null || idRequest.getId() <= 0,
                ErrorCode.PARAMS_ERROR, "通知 id 非法");
        Long userId = loginUser.getId();
        Notification notification = this.getById(idRequest.getId());
        ThrowUtils.throwIf(notification == null, ErrorCode.NOT_FOUND_ERROR, "通知不存在或已删除");
        ThrowUtils.throwIf(!userId.equals(notification.getUserId()),
                ErrorCode.NOT_OWNER_ERROR, "无权操作该通知");
        // 已读幂等：直接成功且不覆盖首次 readTime
        if (Integer.valueOf(1).equals(notification.getIsRead())) {
            return Boolean.TRUE;
        }
        // 仅在仍为未读时条件更新，避免并发重复已读刷新 readTime
        UpdateWrapper<Notification> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("id", notification.getId())
                .eq("userId", userId)
                .eq("isRead", 0)
                .set("isRead", 1)
                .set("readTime", new Date());
        this.update(updateWrapper);
        return Boolean.TRUE;
    }

    @Override
    public Integer readAllNotifications(User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null, ErrorCode.NOT_LOGIN_ERROR);
        UpdateWrapper<Notification> updateWrapper = new UpdateWrapper<>();
        updateWrapper.eq("userId", loginUser.getId())
                .eq("isRead", 0)
                .set("isRead", 1)
                .set("readTime", new Date());
        int affected = this.baseMapper.update(null, updateWrapper);
        return affected;
    }

    @Override
    public Boolean deleteNotification(DeleteRequest deleteRequest, User loginUser) {
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null, ErrorCode.NOT_LOGIN_ERROR);
        ThrowUtils.throwIf(deleteRequest == null || deleteRequest.getId() == null || deleteRequest.getId() <= 0,
                ErrorCode.PARAMS_ERROR, "通知 id 非法");
        Notification notification = this.getById(deleteRequest.getId());
        // 逻辑删除后 getById 为 null，故重复删除同样落到 40400
        ThrowUtils.throwIf(notification == null, ErrorCode.NOT_FOUND_ERROR, "通知不存在或已删除");
        ThrowUtils.throwIf(!loginUser.getId().equals(notification.getUserId()),
                ErrorCode.NOT_OWNER_ERROR, "无权操作该通知");
        boolean removed = this.removeById(notification.getId());
        ThrowUtils.throwIf(!removed, ErrorCode.OPERATION_ERROR, "通知删除失败");
        return Boolean.TRUE;
    }

    @Override
    public Integer sendNotifications(NotificationSendRequest sendRequest, User loginUser) {
        // Controller 已用 @AuthCheck 限定 admin；这里保留登录防御与全部参数/接收人校验
        ThrowUtils.throwIf(loginUser == null || loginUser.getId() == null, ErrorCode.NOT_LOGIN_ERROR);
        ThrowUtils.throwIf(sendRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        List<Long> rawUserIds = sendRequest.getUserIds();
        ThrowUtils.throwIf(CollUtil.isEmpty(rawUserIds), ErrorCode.PARAMS_ERROR, "接收人不能为空");
        for (Long id : rawUserIds) {
            ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "接收人 id 非法");
        }
        // 去重后再做上限校验（重复 id 不占用名额）
        List<Long> distinctIds = rawUserIds.stream().distinct().collect(Collectors.toList());
        ThrowUtils.throwIf(distinctIds.size() > ActivityConstant.NOTIFICATION_SEND_MAX_USERS,
                ErrorCode.PARAMS_ERROR, "单次群发接收人不能超过 " + ActivityConstant.NOTIFICATION_SEND_MAX_USERS + " 人");
        ThrowUtils.throwIf(StringUtils.isBlank(sendRequest.getTitle()),
                ErrorCode.PARAMS_ERROR, "通知标题不能为空");
        // BUS-03：管理员群发正文必填非空白且不超过列长（内部 send/sendBatch 仍保持截断语义）
        String content = sendRequest.getContent();
        ThrowUtils.throwIf(StringUtils.isBlank(content),
                ErrorCode.PARAMS_ERROR, "通知内容不能为空");
        ThrowUtils.throwIf(content.length() > CONTENT_MAX_LENGTH,
                ErrorCode.PARAMS_ERROR, "通知内容不能超过 " + CONTENT_MAX_LENGTH + " 个字符");
        String notifyType = StringUtils.trimToNull(sendRequest.getNotifyType());
        if (notifyType != null) {
            ThrowUtils.throwIf(NotifyTypeEnum.getEnumByValue(notifyType) == null,
                    ErrorCode.PARAMS_ERROR, "通知类型非法");
        }
        // 仅保留存活用户（@TableLogic 自动过滤已删除用户）；无效/已删 id 不插入也不报错
        List<User> aliveUsers = userService.listByIds(distinctIds);
        Set<Long> aliveIds = aliveUsers.stream().map(User::getId).collect(Collectors.toSet());
        List<Long> effectiveIds = distinctIds.stream().filter(aliveIds::contains).collect(Collectors.toList());
        if (effectiveIds.isEmpty()) {
            return 0;
        }
        int written = this.sendBatch(effectiveIds, sendRequest.getTitle(), content,
                notifyType, sendRequest.getBizType(), sendRequest.getBizId());
        return written;
    }

    // ==================== R6/D-1 事务提交后安全旁路 ====================

    @Override
    public void sendAfterCommit(Long userId, String title, String content, String notifyType,
                                String bizType, Long bizId) {
        runAfterCommitSafe(() -> this.send(userId, title, content, notifyType, bizType, bizId));
    }

    @Override
    public void sendBatchAfterCommit(Collection<Long> userIds, String title, String content, String notifyType,
                                     String bizType, Long bizId) {
        runAfterCommitSafe(() -> this.sendBatch(userIds, title, content, notifyType, bizType, bizId));
    }

    /**
     * 有活跃事务同步时注册 afterCommit 回调发送（主事务回滚则不发）；无事务上下文时立即发送。
     * 两种路径都用 try-catch 兜底并记录日志，确保通知失败绝不影响主业务（R6 D-1）。
     *
     * @param sendAction 实际发送动作
     */
    private void runAfterCommitSafe(Runnable sendAction) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        sendAction.run();
                    } catch (Exception e) {
                        log.error("通知 afterCommit 旁路发送异常，已吞掉以免影响主流程", e);
                    }
                }
            });
        } else {
            try {
                sendAction.run();
            } catch (Exception e) {
                log.error("通知即时旁路发送异常（无事务上下文），已吞掉以免影响主流程", e);
            }
        }
    }

    // ==================== 私有装配 ====================

    /**
     * 组装通知实体：默认未读、类型缺省回落到 system、文本按列长保守截断
     */
    private Notification buildNotification(Long userId, String title, String content, String notifyType,
                                           String bizType, Long bizId) {
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setTitle(truncate(title, TITLE_MAX_LENGTH));
        notification.setContent(truncate(content, CONTENT_MAX_LENGTH));
        notification.setNotifyType(StringUtils.defaultIfBlank(notifyType, NotifyTypeEnum.SYSTEM.getValue()));
        notification.setBizType(bizType);
        notification.setBizId(bizId);
        notification.setIsRead(0);
        return notification;
    }

    /**
     * 通知实体列表转 VO 并装配类型中文文本；空集合返回空列表。
     */
    private List<NotificationVO> buildNotificationVOList(List<Notification> notificationList) {
        if (CollUtil.isEmpty(notificationList)) {
            return Collections.emptyList();
        }
        List<NotificationVO> voList = new ArrayList<>(notificationList.size());
        for (Notification notification : notificationList) {
            NotificationVO vo = new NotificationVO();
            BeanUtils.copyProperties(notification, vo);
            NotifyTypeEnum typeEnum = NotifyTypeEnum.getEnumByValue(notification.getNotifyType());
            // 历史/未知类型不抛错，文本回落为原始类型值
            vo.setNotifyTypeText(typeEnum != null ? typeEnum.getText() : notification.getNotifyType());
            voList.add(vo);
        }
        return voList;
    }

    /**
     * 按字符长度截断，避免超长文本导致插入失败（标题可能拼接了最长 256 的活动名）
     */
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    /**
     * 排序方向判定：兼容前端 ascend/descend 与简写 asc/desc；缺省按降序处理（与既有模块一致）。
     */
    private static boolean isAscOrder(String sortOrder) {
        return "asc".equalsIgnoreCase(sortOrder) || "ascend".equalsIgnoreCase(sortOrder);
    }
}
