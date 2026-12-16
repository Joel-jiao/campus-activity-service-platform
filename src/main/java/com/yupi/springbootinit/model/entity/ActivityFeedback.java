package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 活动评价反馈
 * <p>
 * 与 casp_db.activity_feedback 表列一一对应（驼峰列名）。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "activity_feedback")
@Data
public class ActivityFeedback implements Serializable {

    /**
     * 反馈id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 活动id（关联 activity.id）
     */
    private Long activityId;

    /**
     * 评价用户id（关联 user.id）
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
     * 活动评分 1-5 星
     */
    private Integer score;

    /**
     * 感想/评价内容
     */
    private String content;

    /**
     * 上传照片/证明 URL，多个用逗号分隔
     */
    private String images;

    /**
     * 提交时间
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
