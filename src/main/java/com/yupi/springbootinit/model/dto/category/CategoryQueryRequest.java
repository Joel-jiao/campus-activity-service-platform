package com.yupi.springbootinit.model.dto.category;

import com.yupi.springbootinit.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 活动分类分页查询请求（管理端）
 *
 * @author campus-activity
 */
@EqualsAndHashCode(callSuper = true)
@Data
public class CategoryQueryRequest extends PageRequest implements Serializable {

    /**
     * 分类名称（模糊）
     */
    private String categoryName;

    /**
     * 分类编码（精确）
     */
    private String categoryCode;

    /**
     * 状态：1-启用 0-停用
     */
    private Integer status;

    private static final long serialVersionUID = 1L;
}
