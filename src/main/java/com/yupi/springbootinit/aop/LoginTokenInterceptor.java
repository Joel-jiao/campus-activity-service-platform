package com.yupi.springbootinit.aop;

import com.yupi.springbootinit.cache.LoginTokenManager;
import com.yupi.springbootinit.model.context.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 登录 token 解析拦截器（双通道鉴权之 token 通道）
 * <p>
 * 职责只有两个：解析 {@code X-Login-Token} 写入 {@link UserContext}；请求结束时清理上下文。
 * 刻意不做鉴权判断、不查库：鉴权由 Service 层（getLoginUser / @AuthCheck）负责，
 * 避免每个请求多一次数据库查询。
 *
 * @author campus-activity-service-platform
 */
@Slf4j
@Component
public class LoginTokenInterceptor implements HandlerInterceptor {

    /**
     * token 请求头名称（走 header 不走 URL，避免 Referer 与访问日志泄漏）
     */
    public static final String LOGIN_TOKEN_HEADER = "X-Login-Token";

    @Resource
    private LoginTokenManager loginTokenManager;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        try {
            String token = request.getHeader(LOGIN_TOKEN_HEADER);
            Long userId = loginTokenManager.getUserId(token);
            if (userId != null) {
                UserContext.set(userId);
            }
        } catch (Exception e) {
            // Redis 不可用时不阻断请求：降级为仅 session 通道
            log.warn("login token resolve failed, fallback to session channel: {}", e.getMessage());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
    }
}
