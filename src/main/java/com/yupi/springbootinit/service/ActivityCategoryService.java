package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yupi.springbootinit.model.dto.category.CategoryAddRequest;
import com.yupi.springbootinit.model.dto.category.CategoryQueryRequest;
import com.yupi.springbootinit.model.dto.category.CategoryUpdateRequest;
import com.yupi.springbootinit.model.entity.ActivityCategory;
import com.yupi.springbootinit.model.vo.ActivityCategoryVO;

import java.util.List;

/**
 * 活动分类服务（M2 分类字典）
 *
 * @author campus-activity
 */
public interface ActivityCategoryService extends IService<ActivityCategory> {

    /**
     * 新增分类（管理员）
     *
     * @param categoryAddRequest 分类信息
     * @return 新分类 id
     */
    Long addCategory(CategoryAddRequest categoryAddRequest);

    /**
     * 修改分类（管理员）
     *
     * @param categoryUpdateRequest 分类信息（含 id）
     * @return 是否成功
     */
    Boolean updateCategory(CategoryUpdateRequest categoryUpdateRequest);

    /**
     * 逻辑删除分类（管理员）；被未删除活动引用时拒绝（40321）
     *
     * @param id 分类 id
     * @return 是否成功
     */
    Boolean deleteCategory(Long id);

    /**
     * 查询全部启用分类（公开下拉），按 sort、id 升序
     *
     * @return 分类 VO 列表
     */
    List<ActivityCategoryVO> listCategoryVO();

    /**
     * 构建分类分页查询条件（含排序白名单）
     *
     * @param categoryQueryRequest 查询请求
     * @return QueryWrapper
     */
    QueryWrapper<ActivityCategory> getQueryWrapper(CategoryQueryRequest categoryQueryRequest);

    /**
     * 按 id 获取存在的分类，不存在抛 40000 活动分类不存在（BUS-03，不校验启用状态）
     *
     * @param id 分类 id
     * @return 分类实体
     */
    ActivityCategory validCategory(Long id);
}
