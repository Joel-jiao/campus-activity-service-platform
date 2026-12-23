package com.yupi.springbootinit.config;

import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Arrays;

/**
 * 生产接口文档凭据启动守卫（SEC-02 / TD-F6-01）
 * <p>
 * 仅 prod profile 生效：要求 Knife4j 文档认证已开启，且解析后的 Basic 凭据非空、非未解析占位符。
 * 不满足时在容器实例化期直接抛异常 fail-fast，避免占位符字面值成为可登录 Basic 凭据；
 * 报错不打印任何凭据值。dev/test 行为不变。
 *
 * @author campus-activity-service-platform
 */
@Configuration
public class Knife4jProdGuardConfig {

    public Knife4jProdGuardConfig(Environment environment) {
        validate(environment);
    }

    /**
     * 校验生产 Knife4j 文档认证配置（包级可见以便单测直接验证）
     *
     * @param environment Spring 环境
     */
    static void validate(Environment environment) {
        boolean prodProfile = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile));
        if (!prodProfile) {
            return;
        }
        if (!Boolean.parseBoolean(environment.getProperty("knife4j.basic.enable", "false"))) {
            throw new IllegalStateException("生产环境必须开启 Knife4j 文档认证（knife4j.basic.enable=true）");
        }
        String username = getPropertySafely(environment, "knife4j.basic.username");
        String password = getPropertySafely(environment, "knife4j.basic.password");
        if (isMissingOrPlaceholder(username) || isMissingOrPlaceholder(password)) {
            throw new IllegalStateException(
                    "生产环境必须配置 Knife4j 文档认证环境变量 CASP_KNIFE4J_USERNAME/CASP_KNIFE4J_PASSWORD");
        }
    }

    /**
     * 安全读取配置值：严格解析模式下未解析占位符可能抛异常，按缺失处理
     *
     * @param environment Spring 环境
     * @param key         配置键
     * @return 配置值；不可解析时返回 null
     */
    private static String getPropertySafely(Environment environment, String key) {
        try {
            return environment.getProperty(key);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 判断凭据是否为空或包含未解析占位符字面量
     *
     * @param value 配置值
     * @return true 表示不可用
     */
    private static boolean isMissingOrPlaceholder(String value) {
        return StringUtils.isBlank(value) || value.trim().contains("${");
    }
}
