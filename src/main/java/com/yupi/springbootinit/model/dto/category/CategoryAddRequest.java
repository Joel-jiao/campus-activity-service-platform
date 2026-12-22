package com.yupi.springbootinit.model.dto.category;

import lombok.Data;

import java.io.Serializable;

/**
 * 新增活动分类请求
 *
 * @author campus-activity
 */
@Data
public class CategoryAddRequest implements Serializable {

    /**
     * 分类名称
     */
    private String categoryName;

    /**
     * 分类编码（英文/数字/下划线/中划线，全局唯一，删除后编码仍不可复用，见 R2 plan D-1）
     */
    private String categoryCode;

    /**
     * 展示排序，越小越靠前；空则 0
     */
    private Integer sort;

    /**
     * 状态：1-启用 0-停用；空则 1
     */
    private Integer status;

    private static final long serialVersionUID = 1L;
}
