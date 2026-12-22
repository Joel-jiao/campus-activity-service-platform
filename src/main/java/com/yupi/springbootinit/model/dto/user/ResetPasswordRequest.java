package com.yupi.springbootinit.model.dto.user;

import lombok.Data;

import java.io.Serializable;

/**
 * 管理员重置口令请求
 *
 * @author campus-activity-service-platform
 */
@Data
public class ResetPasswordRequest implements Serializable {

    /**
     * 目标用户 id
     */
    private Long id;

    /**
     * 新口令明文（服务端 BCrypt 加密后入库，不落日志）
     */
    private String userPassword;

    private static final long serialVersionUID = 1L;
}
