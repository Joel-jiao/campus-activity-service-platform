package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 学生学分/综测获得记录
 * <p>
 * 与 casp_db.student_credit_record 表列一一对应（驼峰列名）。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "student_credit_record")
@Data
public class StudentCreditRecord implements Serializable {

    /**
     * 记录id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 获得学生id（关联 user.id）
     */
    private Long userId;

    /**
     * 学号（快照）
     */
    private String studentNo;

    /**
     * 姓名（快照）
     */
    private String userName;

    /**
     * 来源活动id（关联 activity.id）
     */
    private Long activityId;

    /**
     * 本次获得学分/综测分
     */
    private BigDecimal credit;

    /**
     * 分值类型：second_class-第二课堂 / comprehensive-综测 / volunteer-志愿时长
     */
    private String creditType;

    /**
     * 获得时间
     */
    private Date acquireTime;

    /**
     * 发放备注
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
