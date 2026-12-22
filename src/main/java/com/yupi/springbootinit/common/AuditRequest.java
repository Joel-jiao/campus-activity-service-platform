package com.yupi.springbootinit.common;

import lombok.Data;

import java.io.Serializable;

/**
 * 通用审核请求体
 * <p>
 * M3 活动审核（/activity/audit）与后续 M4 报名审核共用：
 * approved=true 通过，false 驳回（驳回时 remark 必填）。
 *
 * @author campus-activity
 */
@Data
public class AuditRequest implements Serializable {

    /**
     * 被审核的业务记录 id（R2 为活动 id）
     */
    private Long id;

    /**
     * 是否审核通过：true-通过，false-驳回
     */
    private Boolean approved;

    /**
     * 审核意见 / 驳回原因（驳回时必填，长度 ≤ 500）
     */
    private String remark;

    private static final long serialVersionUID = 1L;
}
