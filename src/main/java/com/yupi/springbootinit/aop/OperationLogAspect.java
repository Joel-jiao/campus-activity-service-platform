package com.yupi.springbootinit.aop;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.yupi.springbootinit.annotation.OperationLog;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.LoginUserVO;
import com.yupi.springbootinit.service.OperationLogService;
import com.yupi.springbootinit.service.UserService;
import com.yupi.springbootinit.utils.NetUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.Resource;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 操作日志切面（R7 M9 / G8）
 * <p>
 * 语义（R7 D-2 / D-4）：
 * 1. 仅拦截 {@link OperationLog} 注解方法；@Order(1) 使其位于认证/请求日志切面之外层，
 *    鉴权失败也能记录 status=0 的审计日志；
 * 2. 业务成功 status=1；异常 status=0，errorMsg 截断 1024 后原样重抛；
 * 3. 日志落库放在 finally 的独立 try-catch 中，记录失败只打 error 日志，绝不影响业务；
 * 4. 只序列化请求参数（跳过 Servlet/MultipartFile），敏感键掩码 ***、手机号中间四位打码，
 *    不序列化返回值（避免登录 loginToken 入库）、不记录异常堆栈。
 *
 * @author campus-activity
 */
@Aspect
@Component
@Slf4j
@Order(1)
public class OperationLogAspect {

    /**
     * requestParam 最大长度
     */
    private static final int MAX_PARAM_LENGTH = 4000;

    /**
     * description 最大长度（对齐 varchar(512)）
     */
    private static final int MAX_DESCRIPTION_LENGTH = 512;

    /**
     * errorMsg 最大长度（对齐 varchar(1024)）
     */
    private static final int MAX_ERROR_MSG_LENGTH = 1024;

    /**
     * 请求地址最大长度（对齐 varchar(512)）
     */
    private static final int MAX_URL_LENGTH = 512;

    /**
     * targetId 最大长度（对齐 varchar(100)）
     */
    private static final int MAX_TARGET_ID_LENGTH = 100;

    /**
     * module 最大长度（对齐 varchar(64)）
     */
    private static final int MAX_MODULE_LENGTH = 64;

    /**
     * userName 最大长度（对齐 varchar(64)）
     */
    private static final int MAX_USER_NAME_LENGTH = 64;

    /**
     * ip 最大长度（对齐 varchar(64)）
     */
    private static final int MAX_IP_LENGTH = 64;

    /**
     * requestMethod 最大长度（对齐 varchar(16)）
     */
    private static final int MAX_METHOD_LENGTH = 16;

    /**
     * 敏感键：keys 匹配 JSON 字段名（忽略大小写）
     */
    private static final Pattern SENSITIVE_JSON_PATTERN = Pattern.compile(
            "(?i)(\"(?:[a-z0-9_]*password|loginToken|token|sessionKey|session_key|accessKey|secretKey|authorization)\"\\s*:\\s*)\"(?:\\\\.|[^\"\\\\])*\"");

    /**
     * 手机号字段：保留字段名，对字符串值中间四位打码
     */
    private static final Pattern PHONE_FIELD_PATTERN = Pattern.compile(
            "(?i)(\"(?:[a-z0-9_]*phone|mobile)\"\\s*:\\s*)\"((?:\\\\.|[^\"\\\\])*)\"");

    /**
     * 文本中裸露的 11 位大陆手机号兜底打码
     */
    private static final Pattern PHONE_IN_TEXT_PATTERN = Pattern.compile(
            "(?<!\\d)(1[3-9]\\d)\\d{4}(\\d{4})(?!\\d)");

    /**
     * 掩码值
     */
    private static final String MASK = "***";

    /**
     * 敏感键名集合（用于占位/说明，实际按正则匹配）
     */
    private static final Set<String> SENSITIVE_KEYS = new HashSet<>(Arrays.asList(
            "password", "userpassword", "checkpassword", "oldpassword", "newpassword",
            "loginToken".toLowerCase(Locale.ROOT), "token", "sessionkey", "session_key",
            "accesskey", "secretkey", "authorization"));

    @Resource
    private UserService userService;

    @Resource
    private OperationLogService operationLogService;

    /**
     * 独立 ObjectMapper：不依赖 MVC 配置，空 bean 不抛异常
     */
    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);

    /**
     * 环绕拦截并记录审计日志
     *
     * @param joinPoint    连接点
     * @param operationLog 注解元数据
     * @return 业务返回值
     * @throws Throwable 业务异常原样重抛
     */
    @Around("@annotation(operationLog)")
    public Object around(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        long start = System.currentTimeMillis();
        HttpServletRequest request = currentRequest();
        User loginUser = resolveLoginUser(request);

        Object result = null;
        Throwable error = null;
        int status = 1;
        try {
            result = joinPoint.proceed();
            return result;
        } catch (Throwable throwable) {
            status = 0;
            error = throwable;
            throw throwable;
        } finally {
            try {
                long costTime = Math.max(0L, System.currentTimeMillis() - start);
                saveLog(joinPoint, operationLog, request, loginUser, result, error, status, costTime);
            } catch (Exception saveException) {
                log.error("操作日志记录失败，method={}", joinPoint.getSignature().toShortString(), saveException);
            }
        }
    }

    /**
     * 组装并落库审计日志
     */
    private void saveLog(ProceedingJoinPoint joinPoint, OperationLog operationLog,
                         HttpServletRequest request, User loginUser, Object result,
                         Throwable error, int status, long costTime) {
        Long operatorId = loginUser == null ? null : loginUser.getId();
        String operatorName = loginUser == null ? null : StringUtils.defaultIfBlank(
                loginUser.getUserAccount(), loginUser.getUserName());
        if (operatorId == null && result instanceof BaseResponse) {
            Object data = ((BaseResponse<?>) result).getData();
            if (data instanceof LoginUserVO) {
                LoginUserVO loginUserVO = (LoginUserVO) data;
                operatorId = loginUserVO.getId();
                operatorName = loginUserVO.getUserName();
            }
        }

        com.yupi.springbootinit.model.entity.OperationLog logEntity =
                new com.yupi.springbootinit.model.entity.OperationLog();
        logEntity.setUserId(operatorId);
        logEntity.setUserName(truncate(operatorName, MAX_USER_NAME_LENGTH));
        logEntity.setOperationType(truncate(operationLog.operationType(), 32));
        logEntity.setModule(truncate(StringUtils.trimToNull(operationLog.module()), MAX_MODULE_LENGTH));
        logEntity.setDescription(truncate(StringUtils.trimToNull(operationLog.description()),
                MAX_DESCRIPTION_LENGTH));
        logEntity.setTargetId(resolveTargetId(joinPoint, operationLog, result, operatorId));
        logEntity.setRequestMethod(truncate(request == null ? null : request.getMethod(), MAX_METHOD_LENGTH));
        logEntity.setRequestUrl(truncate(request == null ? null : request.getRequestURI(), MAX_URL_LENGTH));
        logEntity.setRequestParam(buildRequestParam(joinPoint.getArgs()));
        logEntity.setIpAddress(truncate(request == null ? null : NetUtils.getIpAddress(request), MAX_IP_LENGTH));
        logEntity.setStatus(status);
        logEntity.setErrorMsg(error == null ? null : truncate(extractErrorMessage(error), MAX_ERROR_MSG_LENGTH));
        logEntity.setCostTime(costTime);

        boolean saved = operationLogService.saveOperationLog(logEntity);
        if (!saved) {
            log.error("操作日志写入返回 false，method={}", joinPoint.getSignature().toShortString());
        }
    }

    /**
     * 获取当前请求，非 Web 上下文返回 null
     */
    private HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes) {
            return ((ServletRequestAttributes) attributes).getRequest();
        }
        return null;
    }

    /**
     * 安全解析当前登录用户（匿名/失败登录返回 null）
     */
    private User resolveLoginUser(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        try {
            return userService.getLoginUserPermitNull(request);
        } catch (Exception e) {
            log.warn("操作日志解析登录用户失败，按匿名记录: {}", e.getMessage());
            return null;
        }
    }

    /**
     * targetId 解析（R7 D-4）：
     * 显式 targetIdField（取到即返回，允许 null）→ 参数 getId() → 返回值 data 为 Long 或含 getId 的 POJO
     * → 参数 activityId/signUpId/bizId/userId → 登录用户 id → null
     */
    private String resolveTargetId(ProceedingJoinPoint joinPoint, OperationLog operationLog,
                                   Object result, Long operatorId) {
        Object[] args = joinPoint.getArgs();
        String targetField = StringUtils.trimToNull(operationLog.targetIdField());
        if (targetField != null) {
            for (Object arg : args) {
                if (isIgnoredArg(arg)) {
                    continue;
                }
                if (hasGetter(arg, targetField)) {
                    Object value = invokeGetter(arg, targetField);
                    return value == null ? null : truncate(String.valueOf(value), MAX_TARGET_ID_LENGTH);
                }
            }
            return null;
        }
        for (Object arg : args) {
            if (isIgnoredArg(arg)) {
                continue;
            }
            Object value = invokeGetter(arg, "id");
            if (value instanceof Number || value instanceof CharSequence) {
                return truncate(String.valueOf(value), MAX_TARGET_ID_LENGTH);
            }
        }
        if (result instanceof BaseResponse) {
            Object data = ((BaseResponse<?>) result).getData();
            if (data instanceof Long) {
                return truncate(String.valueOf(data), MAX_TARGET_ID_LENGTH);
            }
            if (data != null && !(data instanceof Number) && !(data instanceof Boolean)
                    && !(data instanceof CharSequence)) {
                Object id = invokeGetter(data, "id");
                if (id instanceof Number || id instanceof CharSequence) {
                    return truncate(String.valueOf(id), MAX_TARGET_ID_LENGTH);
                }
            }
        }
        for (String field : Arrays.asList("activityId", "signUpId", "bizId", "userId")) {
            for (Object arg : args) {
                if (isIgnoredArg(arg)) {
                    continue;
                }
                Object value = invokeGetter(arg, field);
                if (value instanceof Number || value instanceof CharSequence) {
                    return truncate(String.valueOf(value), MAX_TARGET_ID_LENGTH);
                }
            }
        }
        if (operatorId != null) {
            return String.valueOf(operatorId);
        }
        return null;
    }

    /**
     * 序列化并脱敏请求参数（跳过 Servlet/MultipartFile/BindingResult），截断 4000 字符
     */
    private String buildRequestParam(Object[] args) {
        List<Object> serializableArgs = new ArrayList<>();
        if (args != null) {
            for (Object arg : args) {
                if (arg != null && isIgnoredArg(arg)) {
                    continue;
                }
                serializableArgs.add(arg);
            }
        }
        String raw;
        try {
            raw = objectMapper.writeValueAsString(serializableArgs);
        } catch (Exception e) {
            raw = String.valueOf(Arrays.toString(args));
        }
        return truncate(maskSensitive(raw), MAX_PARAM_LENGTH);
    }

    /**
     * 脱敏：敏感键 *** → 手机号字段中四位打码 → 文本 11 位手机号兜底打码
     */
    private String maskSensitive(String raw) {
        if (StringUtils.isBlank(raw)) {
            return raw;
        }
        String masked = replaceMatches(SENSITIVE_JSON_PATTERN, raw,
                matcher -> matcher.group(1) + "\"" + MASK + "\"");
        masked = replaceMatches(PHONE_FIELD_PATTERN, masked,
                matcher -> matcher.group(1) + "\"" + maskPhone(matcher.group(2)) + "\"");
        return replaceMatches(PHONE_IN_TEXT_PATTERN, masked,
                matcher -> matcher.group(1) + "****" + matcher.group(2));
    }

    /**
     * Java 8 下的正则函数替换辅助
     */
    private String replaceMatches(Pattern pattern, String input, Function<Matcher, String> replacer) {
        Matcher matcher = pattern.matcher(input);
        StringBuffer sb = new StringBuffer();
        boolean found = false;
        while (matcher.find()) {
            found = true;
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacer.apply(matcher)));
        }
        if (!found) {
            return input;
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /**
     * 手机号中间四位打码（11 位 13800001234 → 138****1234；其他非空串兜底 ***）
     */
    private String maskPhone(String value) {
        if (StringUtils.isBlank(value)) {
            return value;
        }
        if (value.length() >= 7) {
            return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
        }
        return MASK;
    }

    /**
     * 异常摘要：优先异常 message，空白时降级为异常类名（不记录堆栈）
     */
    private String extractErrorMessage(Throwable error) {
        String message = StringUtils.trimToNull(error.getMessage());
        if (message != null) {
            return message;
        }
        Throwable cause = error.getCause();
        if (cause != null) {
            String causeMessage = StringUtils.trimToNull(cause.getMessage());
            if (causeMessage != null) {
                return causeMessage;
            }
        }
        return error.getClass().getSimpleName();
    }

    /**
     * 忽略不可序列化/非业务参数
     */
    private boolean isIgnoredArg(Object arg) {
        if (arg == null) {
            return false;
        }
        if (arg instanceof ServletRequest || arg instanceof ServletResponse
                || arg instanceof MultipartFile || arg instanceof BindingResult) {
            return true;
        }
        String className = arg.getClass().getName();
        return className.startsWith("org.springframework.");
    }

    /**
     * 是否含指定字段的 getter
     */
    private boolean hasGetter(Object target, String field) {
        if (target == null || StringUtils.isBlank(field)) {
            return false;
        }
        try {
            target.getClass().getMethod(buildGetterName(field));
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /**
     * 通过 getter 读取字段（无 getter/异常返回 null）
     */
    private Object invokeGetter(Object target, String field) {
        if (target == null || StringUtils.isBlank(field)) {
            return null;
        }
        try {
            Method method = target.getClass().getMethod(buildGetterName(field));
            return method.invoke(target);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 构造 getter 方法名
     */
    private String buildGetterName(String field) {
        return "get" + Character.toUpperCase(field.charAt(0)) + field.substring(1);
    }

    /**
     * 按最大字符数截断（空返回 null）
     */
    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
