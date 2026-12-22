package com.yupi.springbootinit.config;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.binarywang.wx.miniapp.api.impl.WxMaServiceImpl;
import cn.binarywang.wx.miniapp.config.impl.WxMaDefaultConfigImpl;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Arrays;

/**
 * 微信小程序服务装配（R8）
 * <p>
 * appid/secret 通过环境变量占位 wx.miniapp.appid / wx.miniapp.secret 注入，禁止明文写死；
 * 为空时仍允许应用启动（Web 功能不受影响），真实调用失败由 WxMiniManager 转业务错误码。
 * 不打印 secret。
 *
 * @author campus-activity
 */
@Slf4j
@Configuration
public class WxMiniConfig {

    /**
     * 装配 WxMaService（starter 自动装配通过 @ConditionalOnMissingBean 让位）
     *
     * @param appid  小程序 appid
     * @param secret 小程序 secret
     * @return WxMaService
     */
    @Bean
    public WxMaService wxMaService(@Value("${wx.miniapp.appid:}") String appid,
                                   @Value("${wx.miniapp.secret:}") String secret,
                                   WxMiniProperties wxMiniProperties,
                                   Environment environment) {
        boolean prodProfile = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile));
        if (prodProfile && (StringUtils.isBlank(environment.getProperty("CASP_DB_URL"))
                || StringUtils.isBlank(environment.getProperty("CASP_DB_USERNAME"))
                || StringUtils.isBlank(environment.getProperty("CASP_DB_PASSWORD")))) {
            // 占位符未解析不会阻止 Spring Boot 启动，这里对生产数据库环境变量做启动期 fail-fast（R9 DV-R9-02）
            throw new IllegalStateException("生产环境必须配置数据库环境变量 CASP_DB_URL/CASP_DB_USERNAME/CASP_DB_PASSWORD");
        }
        if (prodProfile && wxMiniProperties.isStubEnabled()) {
            throw new IllegalStateException("生产环境禁止启用微信测试桩");
        }
        if (prodProfile && wxMiniProperties.isEnabled()
                && (StringUtils.isBlank(appid) || StringUtils.isBlank(secret))) {
            throw new IllegalStateException("生产环境开启小程序功能必须配置 appid/secret");
        }
        WxMaDefaultConfigImpl config = new WxMaDefaultConfigImpl();
        config.setAppid(StringUtils.trimToEmpty(appid));
        config.setSecret(StringUtils.trimToEmpty(secret));
        WxMaService wxMaService = new WxMaServiceImpl();
        wxMaService.setWxMaConfig(config);
        log.info("wx mini service initialized, appIdConfigured={}", StringUtils.isNotBlank(appid));
        return wxMaService;
    }
}
