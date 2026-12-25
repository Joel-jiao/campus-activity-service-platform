package com.yupi.springbootinit.service;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.dto.category.CategoryAddRequest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;

/**
 * 活动分类服务测试（R2）
 * <p>
 * 覆盖三个不依赖 HTTP/Redis 的服务层关键规则：
 * 1. 唯一编码重复新增被拒绝（40000），测试数据逻辑清理；
 * 2. 种子分类 id=1 被种子活动引用，删除必须返回 40321 且不改动种子；
 * 3. BUS-03：validCategory 非法分类不存在返回 40000（原 40400）、null 返回 40000、合法 id=1 正常返回。
 *
 * @author campus-activity
 */
@SpringBootTest
class ActivityCategoryServiceTest {

    @Resource
    private ActivityCategoryService activityCategoryService;

    /**
     * 新增唯一 code 成功；同 code 再次新增抛 40000；finally 逻辑删除清理
     */
    @Test
    void testAddDuplicateCodeThenCleanup() {
        String uniqueCode = "r2ut" + System.currentTimeMillis();
        Long categoryId = null;
        try {
            CategoryAddRequest addRequest = new CategoryAddRequest();
            addRequest.setCategoryName("R2单元测试分类");
            addRequest.setCategoryCode(uniqueCode);
            addRequest.setSort(99);
            addRequest.setStatus(1);
            categoryId = activityCategoryService.addCategory(addRequest);
            Assertions.assertNotNull(categoryId, "新增分类应返回 id");

            CategoryAddRequest duplicateRequest = new CategoryAddRequest();
            duplicateRequest.setCategoryName("R2单元测试分类-重复编码");
            duplicateRequest.setCategoryCode(uniqueCode);
            BusinessException exception = Assertions.assertThrows(BusinessException.class,
                    () -> activityCategoryService.addCategory(duplicateRequest));
            Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), exception.getCode(),
                    "重复分类编码应返回 40000");
        } finally {
            if (categoryId != null) {
                // 逻辑删除，避免污染公开列表；删除后的 code 受单列唯一键约束不可复用（D-1），故每次用时间戳新 code
                activityCategoryService.removeById(categoryId);
            }
        }
    }

    /**
     * 种子分类 id=1 被未删除活动引用，删除应返回 40321（只读校验，不产生删除）
     */
    @Test
    void testDeleteReferencedCategoryRejected() {
        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> activityCategoryService.deleteCategory(1L));
        Assertions.assertEquals(ErrorCode.CATEGORY_IN_USE_ERROR.getCode(), exception.getCode(),
                "被活动引用的分类删除应返回 40321");
    }

    /**
     * BUS-03：提交活动时的分类参数校验——不存在/非法分类 40000（原 40400），合法种子分类 id=1 正常返回
     */
    @Test
    void testValidCategoryInvalidReturnsParamsError() {
        BusinessException notExist = Assertions.assertThrows(BusinessException.class,
                () -> activityCategoryService.validCategory(9999999L));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), notExist.getCode(),
                "不存在的活动分类应返回 40000 参数错误");
        Assertions.assertEquals("活动分类不存在", notExist.getMessage());

        BusinessException nullId = Assertions.assertThrows(BusinessException.class,
                () -> activityCategoryService.validCategory(null));
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), nullId.getCode(),
                "分类 id 为空应返回 40000");
        Assertions.assertEquals("请选择活动分类", nullId.getMessage());

        Assertions.assertEquals(Long.valueOf(1L), activityCategoryService.validCategory(1L).getId(),
                "合法种子分类应正常返回");
    }
}
