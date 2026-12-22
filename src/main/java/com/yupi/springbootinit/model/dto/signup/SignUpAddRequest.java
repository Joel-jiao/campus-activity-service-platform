package com.yupi.springbootinit.model.dto.signup;

import lombok.Data;

import java.io.Serializable;

/**
 * 活动报名请求（M4 /activitySignUp/add）
 * <p>
 * 仅含前端可提交字段；userId、报名快照四字段、status、审核字段、signUpTime
 * 均由服务端托管，禁止放入请求体（agent.md §5.4）。
 *
 * @author campus-activity
 */
@Data
public class SignUpAddRequest implements Serializable {

    /**
     * 活动 id（必填）
     */
    private Long activityId;

    /**
     * 报名留言/备注（可选，应用层限制 ≤500 字符，库列为 varchar(512)）
     */
    private String remark;

    private static final long serialVersionUID = 1L;
}
