package com.yupi.springbootinit.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yupi.springbootinit.annotation.AuthCheck;
import com.yupi.springbootinit.annotation.OperationLog;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.DeleteRequest;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.constant.UserConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.model.dto.category.CategoryAddRequest;
import com.yupi.springbootinit.model.dto.category.CategoryQueryRequest;
import com.yupi.springbootinit.model.dto.category.CategoryUpdateRequest;
import com.yupi.springbootinit.model.entity.ActivityCategory;
import com.yupi.springbootinit.model.vo.ActivityCategoryVO;
import com.yupi.springbootinit.service.ActivityCategoryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

/**
 * 活动分类接口（M2 分类字典）
 * <p>
 * 公开只读：GET /list；分页与增删改均需管理员。
 *
 * @author campus-activity
 */
@RestController
@RequestMapping("/activityCategory")
@Slf4j
public class ActivityCategoryController {

    /**
     * 全端统一分页大小上限
     */
    private static final int PAGE_SIZE_MAX = 20;

    @Resource
    private ActivityCategoryService activityCategoryService;

    /**
     * 查询全部启用分类（公开下拉）
     *
     * @return 启用分类列表（sort、id 升序）
     */
    @GetMapping("/list")
    public BaseResponse<List<ActivityCategoryVO>> listCategory() {
        return ResultUtils.success(activityCategoryService.listCategoryVO());
    }

    /**
     * 管理端分类分页（含停用项）
     *
     * @param categoryQueryRequest 查询条件
     * @return 分类实体分页
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<ActivityCategory>> listCategoryByPage(
            @RequestBody CategoryQueryRequest categoryQueryRequest) {
        ThrowUtils.throwIf(categoryQueryRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        checkPage(categoryQueryRequest.getCurrent(), categoryQueryRequest.getPageSize());
        Page<ActivityCategory> page = new Page<>(
                categoryQueryRequest.getCurrent(), categoryQueryRequest.getPageSize());
        return ResultUtils.success(
                activityCategoryService.page(page, activityCategoryService.getQueryWrapper(categoryQueryRequest)));
    }

    /**
     * 新增分类（管理员）
     *
     * @param categoryAddRequest 分类信息
     * @return 新分类 id
     */
    @PostMapping("/add")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @OperationLog(module = "category", operationType = "CREATE", description = "新增活动分类")
    public BaseResponse<Long> addCategory(@RequestBody CategoryAddRequest categoryAddRequest) {
        if (categoryAddRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        return ResultUtils.success(activityCategoryService.addCategory(categoryAddRequest));
    }

    /**
     * 修改分类（管理员）
     *
     * @param categoryUpdateRequest 分类信息（含 id）
     * @return 是否成功
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @OperationLog(module = "category", operationType = "UPDATE", description = "修改活动分类")
    public BaseResponse<Boolean> updateCategory(@RequestBody CategoryUpdateRequest categoryUpdateRequest) {
        if (categoryUpdateRequest == null || categoryUpdateRequest.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        return ResultUtils.success(activityCategoryService.updateCategory(categoryUpdateRequest));
    }

    /**
     * 删除分类（管理员，逻辑删除；被活动引用时返回 40321）
     *
     * @param deleteRequest 含分类 id
     * @return 是否成功
     */
    @PostMapping("/delete")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    @OperationLog(module = "category", operationType = "DELETE", description = "删除活动分类")
    public BaseResponse<Boolean> deleteCategory(@RequestBody DeleteRequest deleteRequest) {
        if (deleteRequest == null || deleteRequest.getId() == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        return ResultUtils.success(activityCategoryService.deleteCategory(deleteRequest.getId()));
    }

    /**
     * 分页参数校验：current≥1，pageSize 1~20
     */
    private void checkPage(int current, int pageSize) {
        ThrowUtils.throwIf(current < 1, ErrorCode.PARAMS_ERROR, "当前页号非法");
        ThrowUtils.throwIf(pageSize < 1 || pageSize > PAGE_SIZE_MAX,
                ErrorCode.PARAMS_ERROR, "分页大小需在 1~20 之间");
    }
}
