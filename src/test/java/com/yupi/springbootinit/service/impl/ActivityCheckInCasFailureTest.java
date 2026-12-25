package com.yupi.springbootinit.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.entity.ActivitySignUp;
import com.yupi.springbootinit.service.ActivitySignUpService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * BUS-01：报名 CAS 1→3 失败后的错误分类单测（Mockito，不依赖 Spring 容器）
 * <p>
 * 1. 当前读最新报名状态为 3（已签到，并发下其他请求已成功）→ 40316 且透传与顺序重复一致的文案；
 * 2. 状态为 2（已取消）→ 40315「报名状态已变更，请刷新后重试」；
 * 3. 报名行缺失（null）→ 40315；
 * 4. 使用当前读：查询条件带 FOR UPDATE（RR 下普通 SELECT 为旧快照，会误判 40315）。
 *
 * @author campus-activity
 */
@ExtendWith(MockitoExtension.class)
class ActivityCheckInCasFailureTest {

    @Mock
    private ActivitySignUpService activitySignUpService;

    @InjectMocks
    private ActivityCheckInServiceImpl activityCheckInService;

    /**
     * 1. 并发下报名最新状态已为 3：扫码/补签两套重复文案均按 40316 透传
     */
    @Test
    void casFailureWhenLatestStatusCheckedInReturnsRepeatError() {
        Mockito.when(activitySignUpService.getOne(Mockito.any(Wrapper.class), Mockito.eq(false)))
                .thenReturn(signUp(10L, 3));

        BusinessException qrError = activityCheckInService.resolveCasMarkFailure(10L, "请勿重复签到");
        Assertions.assertEquals(ErrorCode.CHECK_IN_REPEAT_ERROR.getCode(), qrError.getCode());
        Assertions.assertEquals("请勿重复签到", qrError.getMessage());

        BusinessException manualError = activityCheckInService.resolveCasMarkFailure(10L, "该用户已签到，请勿重复操作");
        Assertions.assertEquals(ErrorCode.CHECK_IN_REPEAT_ERROR.getCode(), manualError.getCode());
        Assertions.assertEquals("该用户已签到，请勿重复操作", manualError.getMessage());
    }

    /**
     * 2. 报名被并发取消（status=2）：仍按 40315 报名状态无效返回
     */
    @Test
    void casFailureWhenStatusChangedReturnsInvalidError() {
        Mockito.when(activitySignUpService.getOne(Mockito.any(Wrapper.class), Mockito.eq(false)))
                .thenReturn(signUp(10L, 2));

        BusinessException error = activityCheckInService.resolveCasMarkFailure(10L, "请勿重复签到");
        Assertions.assertEquals(ErrorCode.SIGN_UP_INVALID_ERROR.getCode(), error.getCode());
        Assertions.assertEquals("报名状态已变更，请刷新后重试", error.getMessage());
    }

    /**
     * 3. 报名行已不存在（null）：按 40315 返回
     */
    @Test
    void casFailureWhenSignUpMissingReturnsInvalidError() {
        Mockito.when(activitySignUpService.getOne(Mockito.any(Wrapper.class), Mockito.eq(false)))
                .thenReturn(null);

        BusinessException error = activityCheckInService.resolveCasMarkFailure(10L, "请勿重复签到");
        Assertions.assertEquals(ErrorCode.SIGN_UP_INVALID_ERROR.getCode(), error.getCode());
        Assertions.assertEquals("报名状态已变更，请刷新后重试", error.getMessage());
    }

    /**
     * 4. 当前读校验：查询按报名 id 过滤且带 LIMIT 1 FOR UPDATE
     */
    @Test
    @SuppressWarnings("unchecked")
    void casFailureUsesForUpdateCurrentRead() {
        Mockito.when(activitySignUpService.getOne(Mockito.any(Wrapper.class), Mockito.eq(false)))
                .thenReturn(signUp(10L, 3));

        activityCheckInService.resolveCasMarkFailure(10L, "请勿重复签到");

        ArgumentCaptor<Wrapper<ActivitySignUp>> captor = ArgumentCaptor.forClass(Wrapper.class);
        Mockito.verify(activitySignUpService).getOne(captor.capture(), Mockito.eq(false));
        Wrapper<ActivitySignUp> wrapper = captor.getValue();
        Assertions.assertTrue(wrapper instanceof QueryWrapper, "应使用 QueryWrapper 条件查询");
        String sqlSegment = wrapper.getSqlSegment();
        Assertions.assertTrue(sqlSegment.contains("id"), "查询应按报名 id 过滤：" + sqlSegment);
        Assertions.assertTrue(sqlSegment.contains("FOR UPDATE"), "必须 FOR UPDATE 当前读：" + sqlSegment);
    }

    private ActivitySignUp signUp(Long id, Integer status) {
        ActivitySignUp signUp = new ActivitySignUp();
        signUp.setId(id);
        signUp.setStatus(status);
        return signUp;
    }
}
