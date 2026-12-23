package com.yupi.springbootinit.config;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/**
 * 非 prod 数据源守卫单元测试（SEC-08，纯 JUnit 不启动 Spring/不访问数据库）
 *
 * @author campus-activity-service-platform
 */
class NonProdDataSourceGuardTest {

    private static NonProdDataSourceGuard guard(String profile, String url) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profile);
        return new NonProdDataSourceGuard(environment, url);
    }

    @Test
    void dev_localhost_allowed() {
        Assertions.assertDoesNotThrow(() ->
                guard("dev", "jdbc:mysql://localhost:3306/casp_db?useSSL=false&serverTimezone=Asia/Shanghai")
                        .validate());
    }

    @Test
    void dev_127_0_0_1_allowed() {
        Assertions.assertDoesNotThrow(() ->
                guard("dev", "jdbc:mysql://127.0.0.1:3306/casp_db").validate());
    }

    @Test
    void dev_ipv6_loopback_allowed() {
        Assertions.assertDoesNotThrow(() ->
                guard("dev", "jdbc:mysql://[::1]:3306/casp_db").validate());
        Assertions.assertTrue(NonProdDataSourceGuard.isLoopbackHost("::1"));
        Assertions.assertTrue(NonProdDataSourceGuard.isLoopbackHost("[::1]"));
    }

    @Test
    void dev_remote_host_rejected() {
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class, () ->
                guard("dev", "jdbc:mysql://10.0.0.5:3306/casp_db").validate());
        Assertions.assertTrue(exception.getMessage().contains("仅允许连接本机数据库"),
                "错误提示应说明本机限制，实际=" + exception.getMessage());
        Assertions.assertTrue(exception.getMessage().contains("SEC-08"),
                "错误提示应包含 SEC-08，实际=" + exception.getMessage());
    }

    @Test
    void test_remote_host_rejected() {
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class, () ->
                guard("test", "jdbc:mysql://db.example.com:3306/casp_db").validate());
        Assertions.assertTrue(exception.getMessage().contains("非 prod 配置仅允许连接本机数据库"));
    }

    @Test
    void prod_remote_host_allowed_and_host_parsing() {
        Assertions.assertDoesNotThrow(() ->
                guard("prod", "jdbc:mysql://10.0.0.5:3306/casp_db?useSSL=true").validate());
        Assertions.assertEquals("localhost",
                NonProdDataSourceGuard.extractHost("jdbc:mysql://LOCALHOST:3306/casp_db"));
        Assertions.assertEquals("::1",
                NonProdDataSourceGuard.extractHost("jdbc:mysql://[::1]:3306/casp_db?useSSL=false"));
        Assertions.assertEquals("", NonProdDataSourceGuard.extractHost("not-a-jdbc-url"));
        Assertions.assertFalse(NonProdDataSourceGuard.isLoopbackHost(""));
    }
}
