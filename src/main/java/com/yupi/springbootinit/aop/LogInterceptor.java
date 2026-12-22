package com.yupi.springbootinit.aop;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.util.StopWatch;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;
import java.util.UUID;

/**
 * 请求响应日志 AOP
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 **/
@Aspect
@Component
@Slf4j
public class LogInterceptor {

    /**
     * 需要脱敏的参数名：登录口令、会话密钥、云存储密钥
     */
    private static final String[] SENSITIVE_KEYS = {
            "userPassword", "checkPassword", "password", "oldPassword", "newPassword",
            "sessionKey", "session_key", "accessKey", "secretKey"
    };

    /**
     * 参数脱敏掩码
     */
    private static final String MASK = "***";

    /**
     * 执行拦截
     */
    @Around("execution(* com.yupi.springbootinit.controller.*.*(..))")
    public Object doInterceptor(ProceedingJoinPoint point) throws Throwable {
        // 计时
        StopWatch stopWatch = new StopWatch();
        stopWatch.start();
        // 获取请求路径
        RequestAttributes requestAttributes = RequestContextHolder.currentRequestAttributes();
        HttpServletRequest httpServletRequest = ((ServletRequestAttributes) requestAttributes).getRequest();
        // 生成请求唯一 id
        String requestId = UUID.randomUUID().toString();
        String url = httpServletRequest.getRequestURI();
        // 获取请求参数（打印前脱敏，避免登录口令、会话密钥、云存储密钥落日志）
        Object[] args = point.getArgs();
        String reqParam = maskSensitive("[" + StringUtils.join(args, ", ") + "]");
        // 输出请求日志
        log.info("request start，id: {}, path: {}, ip: {}, params: {}", requestId, url,
                httpServletRequest.getRemoteHost(), reqParam);
        // 执行原方法
        Object result = point.proceed();
        // 输出响应日志
        stopWatch.stop();
        long totalTimeMillis = stopWatch.getTotalTimeMillis();
        log.info("request end, id: {}, cost: {}ms", requestId, totalTimeMillis);
        return result;
    }

    /**
     * 对请求参数中的敏感字段值做掩码，保留键名与整体结构便于排障
     *
     * @param raw 原始参数串
     * @return 脱敏后的参数串
     */
    private String maskSensitive(String raw) {
        if (StringUtils.isBlank(raw)) {
            return raw;
        }
        String masked = raw;
        for (String key : SENSITIVE_KEYS) {
            // 对象 toString 形态：userPassword=xxx
            masked = masked.replaceAll("(" + key + "=)([^,)\\]}\\s]*)", "$1" + MASK);
            // JSON 形态："userPassword":"xxx"
            masked = masked.replaceAll("(\"" + key + "\"\\s*:\\s*\")([^\"]*)(\")", "$1" + MASK + "$3");
        }
        return masked;
    }
}

