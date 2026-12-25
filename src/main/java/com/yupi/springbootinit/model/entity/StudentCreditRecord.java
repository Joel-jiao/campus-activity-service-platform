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
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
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
     * 分值类型：A-A类思想品德素质 / B-B类科学文化素质 / C-C类身体心理素质 / D-D类就业创业能力 / STUDY_HOURS-学时
     */
    private String creditType;

    /**
     * 学年快照（发放时取自活动，YYYY-YYYY）
     */
    private String schoolYear;

    /**
     * 学期快照（发放时取自活动：第一学期/第二学期）
     */
    private String semester;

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
