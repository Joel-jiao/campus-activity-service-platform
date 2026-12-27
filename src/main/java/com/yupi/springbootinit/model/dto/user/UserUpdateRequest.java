package com.yupi.springbootinit.model.dto.user;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户更新请求
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@Data
public class UserUpdateRequest implements Serializable {
    /**
     * id
     */
    private Long id;

    /**
     * 姓名
     */
    private String userName;

    /**
     * 用户头像
     */
    private String userAvatar;

    /**
     * 简介
     */
    private String userProfile;

    /**
     * 用户角色：user/host/admin/ban（为空不修改，非空走角色变更校验与审计日志）
     */
    private String userRole;

    /**
     * 学号
     */
    private String studentNo;

    /**
     * 学院
     */
    private String userCollege;

    /**
     * 班级
     */
    private String userClass;

    /**
     * 联系电话
     */
    private String userPhone;

    private static final long serialVersionUID = 1L;
}
