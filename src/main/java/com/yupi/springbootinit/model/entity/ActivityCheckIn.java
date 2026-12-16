package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 活动签到
 * <p>
 * 与 casp_db.activity_check_in 表列一一对应（驼峰列名）。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "activity_check_in")
@Data
public class ActivityCheckIn implements Serializable {

    /**
     * 签到记录id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 活动id（关联 activity.id）
     */
    private Long activityId;

    /**
     * 签到用户id（关联 user.id）
     */
    private Long userId;

    /**
     * 对应报名记录id（关联 activity_sign_up.id）
     */
    private Long signUpId;

    /**
     * 学号（签到快照）
     */
    private String studentNo;

    /**
     * 姓名（签到快照）
     */
    private String userName;

    /**
     * 签到时间
     */
    private Date checkInTime;

    /**
     * 签到方式：1-扫码 2-手动 3-定位 4-管理员补签
     */
    private Integer checkInType;

    /**
     * 签到码/动态口令
     */
    private String checkInCode;

    /**
     * 签到地点/经纬度
     */
    private String location;

    /**
     * 签到IP
     */
    private String ipAddress;

    /**
     * 签到状态：1-正常 2-迟到 3-补签 4-无效
     */
    private Integer status;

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
