package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 活动报名
 * <p>
 * 与 casp_db.activity_sign_up 表列一一对应（驼峰列名）。
 * studentNo/userName/userCollege/userClass 为报名时刻快照，用户资料变更后不回填。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "activity_sign_up")
@Data
public class ActivitySignUp implements Serializable {

    /**
     * 报名记录id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 活动id（关联 activity.id）
     */
    private Long activityId;

    /**
     * 报名用户id（关联 user.id）
     */
    private Long userId;

    /**
     * 学号（报名快照）
     */
    private String studentNo;

    /**
     * 姓名（报名快照）
     */
    private String userName;

    /**
     * 学院（报名快照）
     */
    private String userCollege;

    /**
     * 班级（报名快照）
     */
    private String userClass;

    /**
     * 报名时间
     */
    private Date signUpTime;

    /**
     * 报名状态：0-待审核 1-已报名 2-已取消 3-已签到 4-爽约 5-报名驳回
     */
    private Integer status;

    /**
     * 报名审核人id（关联 user.id）
     */
    private Long auditUserId;

    /**
     * 报名审核时间
     */
    private Date auditTime;

    /**
     * 报名审核意见/驳回原因
     */
    private String auditRemark;

    /**
     * 备注/报名留言
     */
    private String remark;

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
