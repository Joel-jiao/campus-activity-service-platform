package com.yupi.springbootinit.config;

import com.yupi.springbootinit.aop.LoginTokenInterceptor;
import com.yupi.springbootinit.aop.RoleAccessInterceptor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.annotation.Resource;
import java.util.Arrays;

/**
 * 全局跨域配置
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Resource
    private LoginTokenInterceptor loginTokenInterceptor;

    @Resource
    private RoleAccessInterceptor roleAccessInterceptor;

    /**
     * 允许跨域的来源模式白名单（逗号分隔），默认仅本机开发地址；
     * 生产通过环境变量 CASP_CORS_ALLOWED_ORIGIN_PATTERNS 注入实际 H5 域名列表（P0 D-3）。
     */
    @Value("${casp.cors.allowed-origin-patterns:http://localhost:*,http://127.0.0.1:*}")
    private String allowedOriginPatterns;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String[] patterns = Arrays.stream(StringUtils.defaultString(allowedOriginPatterns).split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .toArray(String[]::new);
        CorsRegistration registration = registry.addMapping("/**");
        // P0 D-3：清空默认的 "*"，仅按白名单 patterns 回显允许来源；为空则不放行任何跨域来源
        registration.allowCredentials(true)
                .allowedOrigins(new String[0])
                .allowedOriginPatterns(patterns)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                // 仅暴露导出文件名响应头（导出下载读取 Content-Disposition），不再暴露全部响应头
                .exposedHeaders("Content-Disposition");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // token 通道解析：只解析不鉴权，顺序在其他业务拦截器之前
        registry.addInterceptor(loginTokenInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/doc.html", "/v2/api-docs", "/swagger-resources/**", "/webjars/**")
                .order(1);
        // 全局角色权限校验中间件：端点白名单 + 四角色边界，未登记路径 fail-closed
        registry.addInterceptor(roleAccessInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns("/doc.html", "/v2/api-docs", "/swagger-resources/**", "/webjars/**")
                .order(2);
    }
}
