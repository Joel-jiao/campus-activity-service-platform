package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 站内通知视图对象（M7 / G7，/notification/list/page/vo 的 records 元素）
 * <p>
 * 在 {@link com.yupi.springbootinit.model.entity.Notification} 业务列基础上补充
 * {@link #notifyTypeText} 类型中文文本（由 NotifyTypeEnum 装配，未知值回落原始 value）。
 * 不返回 deleteTime 逻辑删除标记；本表无 updateTime 列。
 *
 * @author campus-activity
 */
@Data
public class NotificationVO implements Serializable {

    /**
     * 通知 id（Long 经全局 Jackson 序列化为字符串）
     */
    private Long id;

    /**
     * 接收人 id
     */
    private Long userId;

    /**
     * 通知标题
     */
    private String title;

    /**
     * 通知正文
     */
    private String content;

    /**
     * 通知类型值：system / activity / audit / signUp / checkIn / credit
     */
    private String notifyType;

    /**
     * 通知类型中文文本（枚举装配；历史/未知类型回落为 notifyType 原值）
     */
    private String notifyTypeText;

    /**
     * 关联业务类型
     */
    private String bizType;

    /**
     * 关联业务主键 id
     */
    private Long bizId;

    /**
     * 是否已读：0-未读 1-已读
     */
    private Integer isRead;

    /**
     * 首次阅读时间（重复已读不刷新该值）
     */
    private Date readTime;

    /**
     * 创建（推送）时间
     */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}
