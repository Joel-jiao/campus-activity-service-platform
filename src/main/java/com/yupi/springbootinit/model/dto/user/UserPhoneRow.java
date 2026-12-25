package com.yupi.springbootinit.model.dto.user;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户手机号原始行（SEC-10 迁移工具使用，绕过 TypeHandler 读取库中原值）
 *
 * @author campus-activity-service-platform
 */
@Data
public class UserPhoneRow implements Serializable {

    /**
     * 用户 id
     */
    private Long id;

    /**
     * 库中存储的手机号原值（密文或存量明文）
     */
    private String userPhone;

    private static final long serialVersionUID = 1L;
}
