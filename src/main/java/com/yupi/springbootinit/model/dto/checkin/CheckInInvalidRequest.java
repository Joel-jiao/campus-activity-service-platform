package com.yupi.springbootinit.model.dto.checkin;

import com.yupi.springbootinit.common.IdRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 作废签到请求（R7 D-5 承接 TD-18）
 * <p>
 * 在既有通用 IdRequest（签到记录 id）基础上追加可选审计原因 reason：
 * reason 仅用于 operation_log 审计追溯，不写入 activity_check_in / activity_sign_up；
 * 向后兼容旧请求体 {"id":...}，trim 后空归 null，长度 >255 返回 40000。
 *
 * @author campus-activity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CheckInInvalidRequest extends IdRequest {

    /**
     * 作废原因（可选，仅审计用；trim 后空归 null，最长 255 字符）
     */
    private String reason;

    private static final long serialVersionUID = 1L;
}
