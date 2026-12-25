package com.yupi.springbootinit.exception;

import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.ResultUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public BaseResponse<?> businessExceptionHandler(BusinessException e) {
        // 业务异常属预期内的拒绝（未登录、越权、状态非法等），降为 WARN 且不打栈，避免污染故障告警
        log.warn("业务异常 code={}, message={}", e.getCode(), e.getMessage());
        return ResultUtils.error(e.getCode(), e.getMessage());
    }

    /**
     * 请求体不可读（缺失请求体、JSON 语法错误、字段类型不匹配等，BUS-02）
     * <p>
     * 属调用方参数问题，统一返回 40000 参数错误，避免落入 {@link #runtimeExceptionHandler} 的
     * 50000 系统错误；仅记录根因类名，不打印请求体与字段值。
     *
     * @param e 请求体解析异常
     * @return 40000 参数错误响应
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public BaseResponse<?> httpMessageNotReadableExceptionHandler(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败（返回 40000）：{}", e.getMostSpecificCause().getClass().getSimpleName());
        return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请求参数格式错误");
    }

    @ExceptionHandler(RuntimeException.class)
    public BaseResponse<?> runtimeExceptionHandler(RuntimeException e) {
        log.error("RuntimeException", e);
        return ResultUtils.error(ErrorCode.SYSTEM_ERROR, "系统错误");
    }
}
