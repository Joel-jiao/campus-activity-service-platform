package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 已登录用户视图（脱敏）
 * <p>
 * 不包含 userPassword，也不暴露 miniOpenId / unionId / mpOpenId。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 **/
@Data
public class LoginUserVO implements Serializable {

    /**
     * 用户 id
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

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 登录 token（双通道鉴权使用；客户端后续请求放入 X-Login-Token 请求头）
     * <p>
     * 仅登录接口返回，其余查询接口不填充。
     */
    private String loginToken;

    private static final long serialVersionUID = 1L;
}
