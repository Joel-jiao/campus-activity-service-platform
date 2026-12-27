package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 用户视图（脱敏）
 * <p>
 * 不包含 userPassword，也不暴露 miniOpenId / unionId / mpOpenId。
 * 非本人且非管理员视角下仅返回 id/userName/userAvatar/userProfile/userRole，
 * 学号/学院/班级/手机/创建时间字段为 null。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@Data
public class UserVO implements Serializable {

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
     * 用户简介
     */
    private String userProfile;

    /**
     * 用户角色：user/host/admin/ban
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

    /**
     * 创建时间
     */
    private Date createTime;

    private static final long serialVersionUID = 1L;
}
