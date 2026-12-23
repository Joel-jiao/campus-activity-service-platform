package com.yupi.springbootinit.config;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/**
 * 生产 Knife4j 凭据启动守卫单测（SEC-02 / TD-F6-01）
 * <p>
 * 覆盖 prod 缺失/空值/占位符/basic 关闭 fail-fast、prod 有效凭据放行、dev/test 不受影响。
 * 纯单元测试，不启动 Spring 容器、不访问数据库/Redis。
 *
 * @author campus-activity-service-platform
 */
class Knife4jProdGuardConfigTest {

    /**
     * 构造 prod profile 且开启 basic 认证的环境
     *
     * @return MockEnvironment
     */
    private MockEnvironment prodEnv() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        // 模拟 Spring Boot 运行时：未解析占位符保留字面量而不抛异常
        environment.setIgnoreUnresolvableNestedPlaceholders(true);
        environment.setProperty("knife4j.basic.enable", "true");
        return environment;
    }

    /**
     * prod 未配置 username/password 时 fail-fast
     */
    @Test
    void testProdMissingPropertiesFails() {
        MockEnvironment environment = prodEnv();

        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> Knife4jProdGuardConfig.validate(environment));
        Assertions.assertTrue(exception.getMessage().contains("CASP_KNIFE4J_USERNAME"),
                "报错应提示所需环境变量 username");
        Assertions.assertTrue(exception.getMessage().contains("CASP_KNIFE4J_PASSWORD"),
                "报错应提示所需环境变量 password");
    }

    /**
     * prod 用户名为空串时 fail-fast
     */
    @Test
    void testProdBlankUsernameFails() {
        MockEnvironment environment = prodEnv();
        environment.setProperty("knife4j.basic.username", "");
        environment.setProperty("knife4j.basic.password", "fake-password-for-unit-test");

        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> Knife4jProdGuardConfig.validate(environment));
        Assertions.assertTrue(exception.getMessage().contains("CASP_KNIFE4J_USERNAME"));
    }

    /**
     * prod 凭据为未解析占位符字面量（${...}）时 fail-fast
     */
    @Test
    void testProdPlaceholderValuesFail() {
        MockEnvironment environment = prodEnv();
        environment.setProperty("knife4j.basic.username", "${CASP_KNIFE4J_USERNAME}");
        environment.setProperty("knife4j.basic.password", "${CASP_KNIFE4J_PASSWORD}");

        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> Knife4jProdGuardConfig.validate(environment));
        Assertions.assertTrue(exception.getMessage().contains("CASP_KNIFE4J_USERNAME"));
    }

    /**
     * prod 凭据包含部分占位符片段时 fail-fast
     */
    @Test
    void testProdPartialPlaceholderFails() {
        MockEnvironment environment = prodEnv();
        environment.setProperty("knife4j.basic.username", "knife4j-ops");
        environment.setProperty("knife4j.basic.password", "prefix${CASP_KNIFE4J_PASSWORD}");

        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> Knife4jProdGuardConfig.validate(environment));
        Assertions.assertTrue(exception.getMessage().contains("CASP_KNIFE4J_PASSWORD"));
    }

    /**
     * prod 关闭 basic 认证（即使配置了凭据）时 fail-fast
     */
    @Test
    void testProdBasicDisabledFails() {
        MockEnvironment environment = prodEnv();
        environment.setProperty("knife4j.basic.enable", "false");
        environment.setProperty("knife4j.basic.username", "knife4j-ops");
        environment.setProperty("knife4j.basic.password", "fake-password-for-unit-test");

        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> Knife4jProdGuardConfig.validate(environment));
        Assertions.assertTrue(exception.getMessage().contains("knife4j.basic.enable"),
                "报错应提示需开启 knife4j.basic.enable");
    }

    /**
     * prod 有效凭据允许启动
     */
    @Test
    void testProdValidCredentialsPass() {
        MockEnvironment environment = prodEnv();
        environment.setProperty("knife4j.basic.username", "knife4j-ops");
        environment.setProperty("knife4j.basic.password", "fake-password-for-unit-test");

        Assertions.assertDoesNotThrow(() -> Knife4jProdGuardConfig.validate(environment));
    }

    /**
     * dev / test profile 不受守卫影响
     */
    @Test
    void testNonProdProfilesAllowed() {
        MockEnvironment devEnvironment = new MockEnvironment();
        devEnvironment.setActiveProfiles("dev");
        Assertions.assertDoesNotThrow(() -> Knife4jProdGuardConfig.validate(devEnvironment));

        MockEnvironment testEnvironment = new MockEnvironment();
        testEnvironment.setActiveProfiles("test");
        testEnvironment.setProperty("knife4j.basic.enable", "false");
        Assertions.assertDoesNotThrow(() -> Knife4jProdGuardConfig.validate(testEnvironment));
    }
}
