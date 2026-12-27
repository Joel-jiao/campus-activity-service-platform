package com.yupi.springbootinit.aop;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.config.RoleAccessPolicyRegistry;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.RoleAccessPolicyEnum;
import com.yupi.springbootinit.model.enums.UserRoleEnum;
import com.yupi.springbootinit.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 全局角色权限校验中间件
 * <p>
 * 统一拦截全部业务请求：按 {@link RoleAccessPolicyRegistry} 端点白名单解析策略并校验角色；
 * 未登记路径 fail-closed 返回 403。角色不足/封禁/库中非法角色返回 HTTP 403 + 40300；
 * 未登录保持 HTTP 200 + 40100（兼容前端登录跳转链路）。OPTIONS 预检与非控制器处理器放行。
 *
 * @author campus-activity-service-platform
 */
@Slf4j
@Component
public class RoleAccessInterceptor implements HandlerInterceptor {

    private static final String JSON_CONTENT_TYPE = "application/json;charset=UTF-8";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Resource
    private RoleAccessPolicyRegistry roleAccessPolicyRegistry;

    @Resource
    private UserService userService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        // CORS 预检请求放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        // 仅校验控制器方法（静态资源/文档等非 HandlerMethod 放行）
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        String path = resolvePath(request);
        RoleAccessPolicyEnum policy = roleAccessPolicyRegistry.resolve(request.getMethod(), path);
        if (policy == null) {
            // 未登记端点 fail-closed
            writeJson(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.FORBIDDEN_ERROR.getCode(),
                    "无权限访问该接口");
            return false;
        }
        if (policy == RoleAccessPolicyEnum.PUBLIC) {
            return true;
        }
        // 只解析登录态，不在此处做封禁校验（角色判定统一在本中间件完成）
        User user = userService.getAuthUserPermitNull(request);
        if (user == null) {
            writeJson(response, HttpServletResponse.SC_OK, ErrorCode.NOT_LOGIN_ERROR.getCode(),
                    ErrorCode.NOT_LOGIN_ERROR.getMessage());
            return false;
        }
        UserRoleEnum roleEnum = UserRoleEnum.getEnumByValue(user.getUserRole());
        if (roleEnum == null) {
            // 库中角色非法：拒绝访问
            writeJson(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.FORBIDDEN_ERROR.getCode(),
                    "无权限访问该接口");
            return false;
        }
        if (roleEnum == UserRoleEnum.BAN) {
            if (policy == RoleAccessPolicyEnum.BASIC) {
                return true;
            }
            writeJson(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.FORBIDDEN_ERROR.getCode(),
                    "账号已被封禁，禁止访问");
            return false;
        }
        if (policy == RoleAccessPolicyEnum.BASIC) {
            return true;
        }
        if (!policy.allows(roleEnum)) {
            writeJson(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.FORBIDDEN_ERROR.getCode(),
                    "无权限访问该接口");
            return false;
        }
        return true;
    }

    /**
     * 解析业务路径：优先 servletPath；容器/MockMvc 未填充时回退 requestURI 并剥离 context-path
     */
    private String resolvePath(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
            String contextPath = request.getContextPath();
            if (path != null && contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
                path = path.substring(contextPath.length());
            }
        }
        return path;
    }

    /**
     * 写出统一 JSON 响应体（BaseResponse 结构）
     */
    private void writeJson(HttpServletResponse response, int httpStatus, int code, String message)
            throws IOException {
        response.setStatus(httpStatus);
        response.setContentType(JSON_CONTENT_TYPE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(ResultUtils.error(code, message)));
        response.getWriter().flush();
    }
}
