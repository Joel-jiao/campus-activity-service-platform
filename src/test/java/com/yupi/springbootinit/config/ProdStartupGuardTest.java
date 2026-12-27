package com.yupi.springbootinit.config;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/**
 * 生产环境启动守卫单测（ENG-03，纯 JUnit 不启动 Spring/不访问数据库）
 *
 * @author campus-activity-service-platform
 */
class ProdStartupGuardTest {

    private static MockEnvironment env(String profile) {
        MockEnvironment environment = new MockEnvironment();
        if (profile != null) {
            environment.setActiveProfiles(profile);
        }
        return environment;
    }

    private static MockEnvironment prodWithAllDbVars() {
        MockEnvironment environment = env("prod");
        environment.setProperty("CASP_DB_URL", "jdbc:mysql://db.example.com:3306/casp_db");
        environment.setProperty("CASP_DB_USERNAME", "casp");
        environment.setProperty("CASP_DB_PASSWORD", "unit-test-password");
        return environment;
    }

    @Test
    void dev_profile_skipped() {
        Assertions.assertDoesNotThrow(() -> ProdStartupGuard.validate(env("dev")));
    }

    @Test
    void test_profile_skipped() {
        Assertions.assertDoesNotThrow(() -> ProdStartupGuard.validate(env("test")));
    }

    @Test
    void no_profile_skipped() {
        Assertions.assertDoesNotThrow(() -> ProdStartupGuard.validate(env(null)));
    }

    @Test
    void prod_missing_all_db_vars_fails() {
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> ProdStartupGuard.validate(env("prod")));
        Assertions.assertTrue(exception.getMessage().contains("CASP_DB_URL"));
        Assertions.assertTrue(exception.getMessage().contains("CASP_DB_USERNAME"));
        Assertions.assertTrue(exception.getMessage().contains("CASP_DB_PASSWORD"));
    }

    @Test
    void prod_missing_url_fails() {
        MockEnvironment environment = prodWithAllDbVars();
        environment.setProperty("CASP_DB_URL", "");
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> ProdStartupGuard.validate(environment));
        Assertions.assertTrue(exception.getMessage().contains("CASP_DB_URL"));
    }

    @Test
    void prod_missing_username_fails() {
        MockEnvironment environment = prodWithAllDbVars();
        environment.setProperty("CASP_DB_USERNAME", "   ");
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> ProdStartupGuard.validate(environment));
        Assertions.assertTrue(exception.getMessage().contains("CASP_DB_USERNAME"));
    }

    @Test
    void prod_missing_password_fails() {
        MockEnvironment environment = prodWithAllDbVars();
        environment.setProperty("CASP_DB_PASSWORD", "");
        IllegalStateException exception = Assertions.assertThrows(IllegalStateException.class,
                () -> ProdStartupGuard.validate(environment));
        Assertions.assertTrue(exception.getMessage().contains("CASP_DB_PASSWORD"));
    }

    @Test
    void prod_all_db_vars_present_passes() {
        Assertions.assertDoesNotThrow(() -> ProdStartupGuard.validate(prodWithAllDbVars()));
    }
}
