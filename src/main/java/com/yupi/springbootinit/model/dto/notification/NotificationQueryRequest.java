package com.yupi.springbootinit.model.dto.notification;

import com.yupi.springbootinit.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 我的通知分页查询请求（M7 站内通知 / G7，POST /notification/list/page/vo）
 * <p>
 * 仅支持按通知类型与已读状态过滤。<b>刻意不提供 userId 字段</b>：服务端在构造 QueryWrapper 时
 * 强制写入当前登录人 id，请求体即使夹带 userId 也无法绑定、不产生越权（R6 D-3）。
 * <p>
 * 分页与排序沿用 {@link PageRequest}：pageSize 服务端限制 1~20；排序白名单仅 createTime，
 * 默认 createTime DESC, id DESC 双倒序保证同秒顺序稳定。
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class NotificationQueryRequest extends PageRequest implements Serializable {

    /**
     * 通知类型（可选精确过滤）：system / activity / audit / signUp / checkIn / credit；
     * 非空时必须命中 {@code NotifyTypeEnum}，否则 40000
     */
    private String notifyType;

    /**
     * 已读状态（可选精确过滤）：0-未读，1-已读；非空时仅允许 0 或 1，否则 40000
     */
    private Integer isRead;

    private static final long serialVersionUID = 1L;
}
