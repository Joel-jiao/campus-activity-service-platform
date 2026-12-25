package com.yupi.springbootinit.exception;

import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.controller.ActivityFeedbackController;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * BUS-02：请求体解析失败统一 40000 单测（不依赖 Spring 容器）
 * <p>
 * 1. 直接调用 handler：HttpMessageNotReadableException → 40000「请求参数格式错误」；
 * 2. MockMvc standalone（Controller + GlobalExceptionHandler）：
 *    评价 images 传 JSON 数组、截断 JSON、公开端点空请求体均返回 40000，不落入 50000 系统错误。
 *
 * @author campus-activity
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc() {
        return MockMvcBuilders.standaloneSetup(new ActivityFeedbackController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    /**
     * 1. 直接调用：HttpMessageNotReadableException 返回 40000 参数错误
     */
    @Test
    void httpMessageNotReadableMapsToParamsError() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "JSON parse error", new MockHttpInputMessage(new byte[0]));
        BaseResponse<?> response = new GlobalExceptionHandler().httpMessageNotReadableExceptionHandler(ex);
        Assertions.assertEquals(ErrorCode.PARAMS_ERROR.getCode(), response.getCode());
        Assertions.assertEquals("请求参数格式错误", response.getMessage());
    }

    /**
     * 2. OBS-F5-04 复现：/activityFeedback/add 的 images 传 JSON 数组 → 40000 而非 50000
     */
    @Test
    void imagesArrayBodyReturns40000() throws Exception {
        mockMvc().perform(post("/activityFeedback/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activityId\":1,\"score\":5,\"images\":[\"a\",\"b\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAMS_ERROR.getCode()))
                .andExpect(jsonPath("$.message").value("请求参数格式错误"));
    }

    /**
     * 3. JSON 语法错误（截断请求体）→ 40000
     */
    @Test
    void malformedJsonBodyReturns40000() throws Exception {
        mockMvc().perform(post("/activityFeedback/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activityId\":"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAMS_ERROR.getCode()))
                .andExpect(jsonPath("$.message").value("请求参数格式错误"));
    }

    /**
     * 4. 公开端点缺少请求体 → 40000（全局映射覆盖所有 @RequestBody 端点）
     */
    @Test
    void missingBodyReturns40000() throws Exception {
        mockMvc().perform(post("/activityFeedback/list/page/vo")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAMS_ERROR.getCode()))
                .andExpect(jsonPath("$.message").value("请求参数格式错误"));
    }
}
