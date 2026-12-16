package com.yupi.springbootinit.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 活动分类字典
 * <p>
 * 与 casp_db.activity_category 表列一一对应（驼峰列名）。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@TableName(value = "activity_category")
@Data
public class ActivityCategory implements Serializable {

    /**
     * 分类id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 分类名称：讲座/文艺/体育/志愿服务/竞赛等
     */
    private String categoryName;

    /**
     * 分类编码（英文，供程序识别）
     */
    private String categoryCode;

    /**
     * 展示排序，越小越靠前
     */
    private Integer sort;

    /**
     * 状态：1-启用 0-停用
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
