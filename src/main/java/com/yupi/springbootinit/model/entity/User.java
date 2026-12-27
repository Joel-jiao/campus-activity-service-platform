package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.yupi.springbootinit.handler.EncryptedPhoneTypeHandler;
import lombok.Data;
import org.apache.ibatis.type.JdbcType;

import java.io.Serializable;
import java.util.Date;

/**
 * 用户
 * <p>
 * 与 casp_db.user 表 17 列严格一一对应（驼峰列名，未开启下划线转换）。
 * 注意：userName 语义为「姓名」，不是昵称。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "user", autoResultMap = true)
@Data
public class User implements Serializable {

    /**
     * 主键id（库中为 AUTO_INCREMENT，禁止使用雪花 id）
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 登录账号（学号或工号）
     */
    private String userAccount;

    /**
     * 密码密文（BCrypt，约 60 字符）
     */
    private String userPassword;

    /**
     * 用户头像 URL
     */
    private String userAvatar;

    /**
     * 用户简介
     */
    private String userProfile;

    /**
     * 角色：user / host / admin / ban（应用层白名单校验）
     */
    private String userRole;

    /**
     * 小程序 openid；小程序注册用户必填（应用层校验），非微信用户为 NULL
     */
    private String miniOpenId;

    /**
     * 开放平台全局唯一 id；绑定开放平台后返回，非必填
     */
    private String unionId;

    /**
     * 公众号 openid；仅服务号场景使用，非必填
     */
    private String mpOpenId;

    /**
     * 学号
     */
    private String studentNo;

    /**
     * 姓名
     */
    private String userName;

    /**
     * 学院
     */
    private String userCollege;

    /**
     * 班级
     */
    private String userClass;

    /**
     * 联系电话（SEC-10：落库为 AES-256-GCM 密文 v1:Base64，读写由 TypeHandler 透明加解密）
     */
    @TableField(value = "userPhone", typeHandler = EncryptedPhoneTypeHandler.class, jdbcType = JdbcType.VARCHAR)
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
     * 逻辑删除时间，NULL 表示未删除
     */
    @TableLogic(value = "null", delval = "now()")
    private Date deleteTime;
}
