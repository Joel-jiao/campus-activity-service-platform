package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 学分批量发放结果（M6 /studentCredit/grant）
 * <p>
 * 即使全部候选均已发放过（重复请求），接口仍返回 HTTP 200 与计数
 * {@code {totalCount:N, successCount:0, skipCount:N}}，而不是抛出 40320（R5 D-1 裁决）。
 * 计数恒满足 {@code totalCount = successCount + skipCount}。
 *
 * @author campus-activity
 */
@Data
public class CreditGrantResultVO implements Serializable {

    /**
     * 候选总人数（activity_sign_up.status=3 按 userId 去重后的人数）
     */
    private Integer totalCount;

    /**
     * 本次新插入学分记录的人数
     */
    private Integer successCount;

    /**
     * 跳过人数（已有同活动同类型有效学分，或并发下唯一键兜底冲突）
     */
    private Integer skipCount;

    private static final long serialVersionUID = 1L;
}
