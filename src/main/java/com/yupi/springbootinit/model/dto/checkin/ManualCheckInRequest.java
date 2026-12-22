package com.yupi.springbootinit.model.dto.checkin;

import lombok.Data;

import java.io.Serializable;

/**
 * 发起人/管理员补签请求（M5 /activityCheckIn/manual）
 * <p>
 * 按 R4 裁决 D-4：本端点为<b>管理员补签</b>，落库固定
 * {@code checkInType=4（补签）}、{@code status=3（补签）}、报名 {@code 1→3}；
 * {@code type} 仅作契约占位与合法性校验，可空（缺省 4），非空时只接受 4。
 *
 * @author campus-activity
 */
@Data
public class ManualCheckInRequest implements Serializable {

    /**
     * 活动 id（必填）
     */
    private Long activityId;

    /**
     * 被补签学生的用户 id（必填；操作人取登录的发起人/管理员）
     */
    private Long userId;

    /**
     * 签到类型（可空，缺省 4-补签；本端点仅接受 4，传 1/2/3 或非法值返回 40000）
     */
    private Integer type;

    /**
     * 补签原因（R7 D-5 承接 TD-18，可选）：仅用于 operation_log 审计追溯，
     * 不落 activity_check_in / activity_sign_up；trim 后空归 null，最长 255 字符，超长返回 40000
     */
    private String reason;

    private static final long serialVersionUID = 1L;
}
