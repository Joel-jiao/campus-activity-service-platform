package com.yupi.springbootinit.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 非 prod 数据源守卫（SEC-08）
 * <p>
 * 明确禁止 dev/test 等非 prod 配置接入非本机数据库（防误连生产库）：
 * 仅允许 localhost / 127.0.0.1 / ::1；prod profile 直接放行（生产凭据由部署环境注入）。
 * 仅解析主机名，不打印完整 JDBC URL 或口令。
 *
 * @author campus-activity-service-platform
 */
@Component
@Slf4j
public class NonProdDataSourceGuard {

    /**
     * 允许的本机主机集合
     */
    private static final Set<String> LOOPBACK_HOSTS = new HashSet<>(Arrays.asList(
            "localhost", "127.0.0.1", "::1"));

    private final Environment environment;

    private final String datasourceUrl;

    public NonProdDataSourceGuard(Environment environment,
            @Value("${spring.datasource.url:}") String datasourceUrl) {
        this.environment = environment;
        this.datasourceUrl = datasourceUrl;
    }

    /**
     * 启动期校验：非 prod 只允许连接本机数据库
     */
    @PostConstruct
    public void validate() {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        String host = extractHost(datasourceUrl);
        if (!isLoopbackHost(host)) {
            log.error("non-prod profile refuses non-local datasource host, SEC-08");
            throw new IllegalStateException("非 prod 配置仅允许连接本机数据库（SEC-08）：请使用 prod profile 或本机数据库");
        }
        log.info("non-prod datasource guard passed, host={}", host);
    }

    /**
     * 从 JDBC URL 解析主机名（兼容 mysql 前缀、参数、IPv6 方括号与大小写）
     *
     * @param jdbcUrl JDBC URL
     * @return 小写主机名；无法解析返回空串
     */
    static String extractHost(String jdbcUrl) {
        if (jdbcUrl == null) {
            return "";
        }
        String url = jdbcUrl.trim();
        int schemeIndex = url.indexOf("://");
        if (schemeIndex < 0) {
            return "";
        }
        String rest = url.substring(schemeIndex + 3);
        int slashIndex = rest.indexOf('/');
        if (slashIndex >= 0) {
            rest = rest.substring(0, slashIndex);
        }
        int queryIndex = rest.indexOf('?');
        if (queryIndex >= 0) {
            rest = rest.substring(0, queryIndex);
        }
        int atIndex = rest.lastIndexOf('@');
        if (atIndex >= 0) {
            rest = rest.substring(atIndex + 1);
        }
        String host;
        if (rest.startsWith("[")) {
            int closeIndex = rest.indexOf(']');
            if (closeIndex < 0) {
                return "";
            }
            host = rest.substring(1, closeIndex);
        } else {
            int colonIndex = rest.indexOf(':');
            host = colonIndex >= 0 ? rest.substring(0, colonIndex) : rest;
        }
        return host.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 是否为本机回环主机
     *
     * @param host 主机名
     * @return true=本机
     */
    static boolean isLoopbackHost(String host) {
        if (host == null) {
            return false;
        }
        String normalized = host.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("[") && normalized.endsWith("]")) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        return LOOPBACK_HOSTS.contains(normalized);
    }
}
