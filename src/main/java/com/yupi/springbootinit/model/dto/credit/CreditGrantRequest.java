package com.yupi.springbootinit.model.dto.credit;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 活动学分批量发放请求（M6 /studentCredit/grant）
 * <p>
 * 发放对象不由请求指定：服务端严格选取该活动 activity_sign_up.status=3（已签到）的学生，
 * 按 userId 去重后逐人发放；重复发放通过活动行锁 + 锁内判重 + 唯一键异常兜底保证幂等（R5 D-2）。
 *
 * @author campus-activity
 */
@Data
public class CreditGrantRequest implements Serializable {

    /**
     * 来源活动 id（必填；活动须存在且未逻辑删除，否则 40400）
     */
    private Long activityId;

    /**
     * 分值类型（可空；CORE D-10）：以活动 activityAttr 为准；
     * 非空时必须命中 CreditTypeEnum（A/B/C/D/STUDY_HOURS）且与活动 activityAttr 一致，否则 40000
     */
    private String creditType;

    /**
     * 发放备注（可选，trim 后为空按 null；最长 512 字符，否则 40000）
     */
    private String remark;

    /**
     * 本次每人学分覆盖值（可选）：为 null 时取 activity.credit；
     * 非 null 时必须满足 0 ≤ 值 ≤ 99.99 且小数位不超过 2（拒绝 2.345，不做静默四舍五入）
     */
    private BigDecimal overrideCredit;

    private static final long serialVersionUID = 1L;
}
