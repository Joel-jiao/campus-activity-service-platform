package com.yupi.springbootinit.model.dto.notification;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 管理员群发站内通知请求（M7 / G7，POST /notification/send，仅 admin）
 * <p>
 * 服务端口径（R6 D-3）：
 * 1. userIds 必填、元素非 null/正数，去重后数量 1~{@code NOTIFICATION_SEND_MAX_USERS}=200；
 * 2. title 必填非空白（落库时仍由 NotificationService 截断到列长 256）；
 * 3. content 必填非空白且长度 ≤ 1024，空白或超长由 /send 参数校验拒绝（BUS-03，40000）；
 * 4. notifyType 可空（空回落 system），非空必须命中 NotifyTypeEnum（含 R6 新增 checkIn/credit）；
 * 5. userIds 中不存在或已逻辑删除的用户 id 不插入、不报错，实际写入数由响应 data 返回。
 *
 * @author campus-activity
 */
@Data
public class NotificationSendRequest implements Serializable {

    /**
     * 接收人用户 id 集合（必填；服务端去重并过滤存活用户，单次最多 200 个有效去重 id）
     */
    private List<Long> userIds;

    /**
     * 通知标题（必填非空白，最长 256，超长由统一发送入口截断）
     */
    private String title;

    /**
     * 通知正文（必填非空白，最长 1024；空白或超长由 /send 参数校验拒绝并返回 40000）
     */
    private String content;

    /**
     * 通知类型值（可选）：system / activity / audit / signUp / checkIn / credit；空回落 system
     */
    private String notifyType;

    /**
     * 关联业务类型（可选），如 activity / signUp / checkIn / credit
     */
    private String bizType;

    /**
     * 关联业务主键 id（可选），如活动 id
     */
    private Long bizId;

    private static final long serialVersionUID = 1L;
}
