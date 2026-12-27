package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 活动
 * <p>
 * 与 casp_db.activity 表列一一对应（驼峰列名）。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "activity")
@Data
public class Activity implements Serializable {

    /**
     * 活动id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 活动标题
     */
    private String activityTitle;

    /**
     * 活动简介/详情
     */
    private String activityDesc;

    /**
     * 活动分类id（关联 activity_category.id）
     */
    private Long categoryId;

    /**
     * 活动封面图 URL
     */
    private String coverImage;

    /**
     * 活动地点
     */
    private String location;

    /**
     * 发起人id（关联 user.id）
     */
    private Long organizerId;

    /**
     * 发起人姓名（冗余快照）
     */
    private String organizerName;

    /**
     * 人数上限，0 表示不限
     */
    private Integer maxParticipants;

    /**
     * 当前有效报名人数（配合 version 条件更新，防超卖）
     */
    private Integer currentParticipants;

    /**
     * 乐观锁版本号
     */
    @Version
    private Integer version;

    /**
     * 报名开始时间
     */
    private Date signUpStartTime;

    /**
     * 报名结束时间
     */
    private Date signUpEndTime;

    /**
     * 活动开始时间
     */
    private Date startTime;

    /**
     * 活动结束时间
     */
    private Date endTime;

    /**
     * 本活动可获得的学分/综测加分
     */
    private BigDecimal credit;

    /**
     * 报名是否需组织者审核：0-直接报名 1-需审核
     */
    private Integer needAudit;

    /**
     * 活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消/已下架
     */
    private Integer status;

    /**
     * 审核人id（关联 user.id）
     */
    private Long auditUserId;

    /**
     * 审核时间
     */
    private Date auditTime;

    /**
     * 审核意见/驳回原因
     */
    private String auditRemark;

    /**
     * 活动属性/活动类别：A/B/C/D/STUDY_HOURS（CreditTypeEnum）
     */
    private String activityAttr;

    /**
     * 发起者电话（发布活动者联系电话）
     */
    private String organizerPhone;

    /**
     * 发起者学工号
     */
    private String organizerStudentNo;

    /**
     * 发起单位
     */
    private String organizerUnit;

    /**
     * 面向年级
     */
    private String targetGrade;

    /**
     * 面向对象
     */
    private String targetObject;

    /**
     * 是否为社团活动：0-否 1-是
     */
    private Integer isClubActivity;

    /**
     * 活动学年（YYYY-YYYY，相邻年）
     */
    private String schoolYear;

    /**
     * 活动学期：第一学期/第二学期
     */
    private String semester;

    /**
     * 学时（0~99.99，活动属性为 STUDY_HOURS 时须大于 0）
     */
    private BigDecimal studyHours;

    /**
     * 视频链接（http/https）
     */
    private String videoLink;

    /**
     * 面向群体
     */
    private String targetGroup;

    /**
     * 注意事项
     */
    private String notes;

    /**
     * 活动图片URL（多个逗号分隔）
     */
    private String activityImages;

    /**
     * 申请时间（服务端创建活动时写入，只读）
     */
    private Date applyTime;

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
