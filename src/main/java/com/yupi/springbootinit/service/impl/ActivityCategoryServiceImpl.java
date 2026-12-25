package com.yupi.springbootinit.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.CommonConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.exception.ThrowUtils;
import com.yupi.springbootinit.mapper.ActivityCategoryMapper;
import com.yupi.springbootinit.mapper.ActivityMapper;
import com.yupi.springbootinit.model.dto.category.CategoryAddRequest;
import com.yupi.springbootinit.model.dto.category.CategoryQueryRequest;
import com.yupi.springbootinit.model.dto.category.CategoryUpdateRequest;
import com.yupi.springbootinit.model.entity.Activity;
import com.yupi.springbootinit.model.entity.ActivityCategory;
import com.yupi.springbootinit.model.vo.ActivityCategoryVO;
import com.yupi.springbootinit.service.ActivityCategoryService;
import com.yupi.springbootinit.utils.SqlUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 活动分类服务实现
 *
 * @author campus-activity
 */
@Service
@Slf4j
public class ActivityCategoryServiceImpl extends ServiceImpl<ActivityCategoryMapper, ActivityCategory>
        implements ActivityCategoryService {

    /**
     * 分类名称列长 varchar(64)
     */
    private static final int NAME_MAX_LENGTH = 64;

    /**
     * 分类编码列长 varchar(32)
     */
    private static final int CODE_MAX_LENGTH = 32;

    /**
     * 排序上限（int 范围内的保守业务约束）
     */
    private static final int SORT_MAX_VALUE = 9999;

    /**
     * 分类编码合法字符：字母、数字、下划线、中划线
     */
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]+$");

    /**
     * 分类分页可排序字段白名单（前端字段名与驼峰列名同名）
     */
    private static final Set<String> SORT_FIELD_WHITELIST =
            new HashSet<>(Arrays.asList("sort", "createTime", "id"));

    @Resource
    private ActivityMapper activityMapper;

    @Override
    public Long addCategory(CategoryAddRequest categoryAddRequest) {
        ThrowUtils.throwIf(categoryAddRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        String categoryName = StringUtils.trim(categoryAddRequest.getCategoryName());
        String categoryCode = StringUtils.trim(categoryAddRequest.getCategoryCode());
        Integer sort = categoryAddRequest.getSort() == null ? 0 : categoryAddRequest.getSort();
        Integer status = categoryAddRequest.getStatus() == null ? 1 : categoryAddRequest.getStatus();
        validateFields(categoryName, categoryCode, sort, status);
        // 有效行编码唯一预查（逻辑删除行由 MP 自动过滤；单列唯一索引仍会拦截已删除编码，见 D-1）
        long exists = this.count(new QueryWrapper<ActivityCategory>()
                .eq("categoryCode", categoryCode));
        ThrowUtils.throwIf(exists > 0, ErrorCode.PARAMS_ERROR, "分类编码已存在");
        ActivityCategory category = new ActivityCategory();
        category.setCategoryName(categoryName);
        category.setCategoryCode(categoryCode);
        category.setSort(sort);
        category.setStatus(status);
        try {
            boolean saved = this.save(category);
            ThrowUtils.throwIf(!saved, ErrorCode.OPERATION_ERROR, "新增分类失败");
        } catch (DuplicateKeyException e) {
            // D-1：uk_categoryCode 为不含 deleteTime 的单列唯一键，删除后的编码物理行仍占用索引
            log.warn("category code duplicate on insert: {}", categoryCode);
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "分类编码已存在（删除后的编码不可复用，请更换编码）");
        }
        return category.getId();
    }

    @Override
    public Boolean updateCategory(CategoryUpdateRequest categoryUpdateRequest) {
        ThrowUtils.throwIf(categoryUpdateRequest == null || categoryUpdateRequest.getId() == null
                || categoryUpdateRequest.getId() <= 0, ErrorCode.PARAMS_ERROR, "分类 id 非法");
        Long id = categoryUpdateRequest.getId();
        ActivityCategory oldCategory = this.getById(id);
        ThrowUtils.throwIf(oldCategory == null, ErrorCode.NOT_FOUND_ERROR, "分类不存在");
        String categoryName = StringUtils.trim(categoryUpdateRequest.getCategoryName());
        String categoryCode = StringUtils.trim(categoryUpdateRequest.getCategoryCode());
        Integer sort = categoryUpdateRequest.getSort() == null ? 0 : categoryUpdateRequest.getSort();
        Integer status = categoryUpdateRequest.getStatus() == null ? 1 : categoryUpdateRequest.getStatus();
        validateFields(categoryName, categoryCode, sort, status);
        // 编码唯一预查：排除自身
        long exists = this.count(new QueryWrapper<ActivityCategory>()
                .eq("categoryCode", categoryCode)
                .ne("id", id));
        ThrowUtils.throwIf(exists > 0, ErrorCode.PARAMS_ERROR, "分类编码已存在");
        ActivityCategory update = new ActivityCategory();
        update.setId(id);
        update.setCategoryName(categoryName);
        update.setCategoryCode(categoryCode);
        update.setSort(sort);
        update.setStatus(status);
        try {
            boolean updated = this.updateById(update);
            ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR, "修改分类失败");
        } catch (DuplicateKeyException e) {
            log.warn("category code duplicate on update: {}", categoryCode);
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "分类编码已存在（删除后的编码不可复用，请更换编码）");
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean deleteCategory(Long id) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "分类 id 非法");
        ActivityCategory category = this.getById(id);
        ThrowUtils.throwIf(category == null, ErrorCode.NOT_FOUND_ERROR, "分类不存在");
        // 引用检查：统计引用该分类且未逻辑删除的活动（MP 自动追加 activity.deleteTime IS NULL）
        Long usedCount = activityMapper.selectCount(new QueryWrapper<Activity>()
                .eq("categoryId", id));
        ThrowUtils.throwIf(usedCount != null && usedCount > 0,
                ErrorCode.CATEGORY_IN_USE_ERROR, "该分类下存在活动，无法删除");
        boolean removed = this.removeById(id);
        ThrowUtils.throwIf(!removed, ErrorCode.OPERATION_ERROR, "删除分类失败");
        return true;
    }

    @Override
    public List<ActivityCategoryVO> listCategoryVO() {
        List<ActivityCategory> categoryList = this.list(new QueryWrapper<ActivityCategory>()
                .eq("status", 1)
                .orderByAsc("sort", "id"));
        if (categoryList == null || categoryList.isEmpty()) {
            return Collections.emptyList();
        }
        return categoryList.stream().map(category -> {
            ActivityCategoryVO vo = new ActivityCategoryVO();
            BeanUtils.copyProperties(category, vo);
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public QueryWrapper<ActivityCategory> getQueryWrapper(CategoryQueryRequest categoryQueryRequest) {
        ThrowUtils.throwIf(categoryQueryRequest == null, ErrorCode.PARAMS_ERROR, "请求参数为空");
        String categoryName = categoryQueryRequest.getCategoryName();
        String categoryCode = categoryQueryRequest.getCategoryCode();
        Integer status = categoryQueryRequest.getStatus();
        String sortField = categoryQueryRequest.getSortField();
        String sortOrder = categoryQueryRequest.getSortOrder();
        QueryWrapper<ActivityCategory> queryWrapper = new QueryWrapper<>();
        queryWrapper.like(StringUtils.isNotBlank(categoryName), "categoryName", categoryName);
        queryWrapper.eq(StringUtils.isNotBlank(categoryCode), "categoryCode", categoryCode);
        queryWrapper.eq(status != null, "status", status);
        // 排序：先过非法字符校验，再命中业务白名单；否则使用默认 sort ASC, id ASC
        if (SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)) {
            queryWrapper.orderBy(true, isAscOrder(sortOrder), sortField);
        } else {
            queryWrapper.orderByAsc("sort", "id");
        }
        return queryWrapper;
    }

    @Override
    public ActivityCategory validCategory(Long id) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "请选择活动分类");
        ActivityCategory category = this.getById(id);
        // BUS-03：提交活动时的分类字段属入参校验，不存在统一 40000（分类管理端点自身不存在仍 40400）
        ThrowUtils.throwIf(category == null, ErrorCode.PARAMS_ERROR, "活动分类不存在");
        return category;
    }

    /**
     * 分类字段统一校验（入参为已 trim 且已填默认值的规范值）
     */
    private void validateFields(String categoryName, String categoryCode, Integer sort, Integer status) {
        ThrowUtils.throwIf(StringUtils.isBlank(categoryName), ErrorCode.PARAMS_ERROR, "分类名称不能为空");
        ThrowUtils.throwIf(categoryName.length() > NAME_MAX_LENGTH,
                ErrorCode.PARAMS_ERROR, "分类名称不能超过 64 个字符");
        ThrowUtils.throwIf(StringUtils.isBlank(categoryCode), ErrorCode.PARAMS_ERROR, "分类编码不能为空");
        ThrowUtils.throwIf(categoryCode.length() > CODE_MAX_LENGTH,
                ErrorCode.PARAMS_ERROR, "分类编码不能超过 32 个字符");
        ThrowUtils.throwIf(!CODE_PATTERN.matcher(categoryCode).matches(),
                ErrorCode.PARAMS_ERROR, "分类编码仅支持字母、数字、下划线与中划线");
        ThrowUtils.throwIf(sort == null || sort < 0 || sort > SORT_MAX_VALUE,
                ErrorCode.PARAMS_ERROR, "排序值必须在 0~9999 之间");
        ThrowUtils.throwIf(status == null || (status != 0 && status != 1),
                ErrorCode.PARAMS_ERROR, "分类状态仅允许 0(停用) 或 1(启用)");
    }

    /**
     * 解析排序方向：兼容前端 ascend/descend 与 asc/desc；默认非 ascend 即降序由调用方语义决定，
     * 这里仅在显式升序取值时返回 true
     */
    private static boolean isAscOrder(String sortOrder) {
        return CommonConstant.SORT_ORDER_ASC.equalsIgnoreCase(sortOrder)
                || "asc".equalsIgnoreCase(sortOrder);
    }
}
