package com.yupi.springbootinit.model.dto.user;

import lombok.Data;

import java.io.Serializable;

/**
 * 管理员封禁 / 解封用户请求
 *
 * @author campus-activity-service-platform
 */
@Data
public class UserBanRequest implements Serializable {

    /**
     * 目标用户 id
     */
    private Long id;

    /**
     * true=封禁（userRole 置 ban），false=解封（userRole 回落 user）；角色调整写审计日志
     */
    private Boolean banned;

    private static final long serialVersionUID = 1L;
}
