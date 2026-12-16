package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 站内通知
 * <p>
 * 与 casp_db.notification 表列一一对应（驼峰列名）。
 * 特例：本表没有 updateTime 列，请勿补字段，否则 insert/select 会报 Unknown column。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "notification")
@Data
public class Notification implements Serializable {

    /**
     * 通知id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 接收人id（关联 user.id）
     */
    private Long userId;

    /**
     * 通知标题
     */
    private String title;

    /**
     * 通知正文
     */
    private String content;

    /**
     * 类型：system-系统 / activity-活动动态 / audit-审核结果 / signUp-报名结果
     */
    private String notifyType;

    /**
     * 关联业务：activity/signUp/checkin 等
     */
    private String bizType;

    /**
     * 关联业务主键id
     */
    private Long bizId;

    /**
     * 是否已读：0-未读 1-已读
     */
    private Integer isRead;

    /**
     * 阅读时间
     */
    private Date readTime;

    /**
     * 创建（推送）时间
     */
    private Date createTime;

    /**
     * 逻辑删除时间，NULL 表示未删除
     */
    @TableLogic(value = "null", delval = "now()")
    private Date deleteTime;
}
