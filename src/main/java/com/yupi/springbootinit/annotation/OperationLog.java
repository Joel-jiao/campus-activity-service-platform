package com.yupi.springbootinit.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解（R7 M9 / G8）
 * <p>
 * 仅标注在 Controller 的写/管理方法上，由 {@code OperationLogAspect} 统一记录
 * 操作人、模块、类型、目标、脱敏请求参数、耗时、IP 与异常摘要。
 * 审计日志写入失败不影响业务结果，不记录返回值（避免登录 token 入库）。
 *
 * @author campus-activity
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OperationLog {

    /**
     * 业务模块：user / category / activity / signup / checkin / credit / feedback / notification
     *
     * @return 模块名（最长 64）
     */
    String module() default "";

    /**
     * 操作类型：CREATE / UPDATE / DELETE / LOGIN / LOGOUT / EXPORT / AUDIT
     *
     * @return 操作类型
     */
    String operationType();

    /**
     * 操作描述（中文业务语义，例如补签/作废的前后状态）
     *
     * @return 描述（最长 512）
     */
    String description() default "";

    /**
     * 可选：显式指定从请求参数 DTO 的哪个字段提取 targetId（如 bizId、activityId）
     *
     * @return DTO 字段名（驼峰），空串表示按切面默认规则解析
     */
    String targetIdField() default "";
}
