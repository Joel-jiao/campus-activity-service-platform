package com.yupi.springbootinit.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

/**
 * 生产环境启动守卫（ENG-03）
 * <p>
 * 将原混入 {@link WxMiniConfig} 的生产数据库环境变量 fail-fast 校验抽离为独立守卫：
 * 仅 prod profile 生效，校验 CASP_DB_URL / CASP_DB_USERNAME / CASP_DB_PASSWORD 非空白，
 * 缺失时抛中文 IllegalStateException 阻止启动（不打印变量值）。
 * 非 prod 直接放行。
 *
 * @author campus-activity-service-platform
 */
@Component
@Slf4j
public class ProdStartupGuard {

    /**
     * 生产数据库环境变量缺失提示（沿用原 WxMiniConfig 文案）
     */
    static final String DB_ENV_MISSING_MESSAGE =
            "生产环境必须配置数据库环境变量 CASP_DB_URL/CASP_DB_USERNAME/CASP_DB_PASSWORD";

    private final Environment environment;

    public ProdStartupGuard(Environment environment) {
        this.environment = environment;
    }

    /**
     * 启动期校验：prod 必须配置数据库环境变量
     */
    @PostConstruct
    public void validate() {
        validate(environment);
    }

    /**
     * 校验逻辑（包级可见便于纯单测）
     *
     * @param environment Spring 环境
     */
    static void validate(Environment environment) {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        if (StringUtils.isBlank(environment.getProperty("CASP_DB_URL"))
                || StringUtils.isBlank(environment.getProperty("CASP_DB_USERNAME"))
                || StringUtils.isBlank(environment.getProperty("CASP_DB_PASSWORD"))) {
            throw new IllegalStateException(DB_ENV_MISSING_MESSAGE);
        }
        log.info("prod startup guard passed: database environment variables configured");
    }
}
