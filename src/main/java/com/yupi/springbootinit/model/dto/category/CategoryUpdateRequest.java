package com.yupi.springbootinit.model.dto.category;

import lombok.Data;

import java.io.Serializable;

/**
 * 修改活动分类请求
 *
 * @author campus-activity
 */
@Data
public class CategoryUpdateRequest implements Serializable {

    /**
     * 分类 id（必填）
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
     * 展示排序，越小越靠前
     */
    private Integer sort;

    /**
     * 状态：1-启用 0-停用
     */
    private Integer status;

    private static final long serialVersionUID = 1L;
}
