package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 活动分类展示对象（公开下拉与分类 VO 场景）
 *
 * @author campus-activity
 */
@Data
public class ActivityCategoryVO implements Serializable {

    /**
     * 分类 id
     */
    private Long id;

    /**
     * 分类名称
     */
    private String categoryName;

    /**
     * 分类编码
     */
    private String categoryCode;

    /**
     * 排序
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

    private static final long serialVersionUID = 1L;
}
