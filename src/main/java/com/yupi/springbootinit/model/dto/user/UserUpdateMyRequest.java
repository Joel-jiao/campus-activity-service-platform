package com.yupi.springbootinit.model.dto.user;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户更新个人信息请求
 * <p>
 * 刻意不包含 userRole / userAccount / userPassword，避免用户自行提权或改密。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@Data
public class UserUpdateMyRequest implements Serializable {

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
