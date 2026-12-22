package com.yupi.springbootinit.config;

import com.qcloud.cos.COSClient;
import com.qcloud.cos.ClientConfig;
import com.qcloud.cos.auth.BasicCOSCredentials;
import com.qcloud.cos.auth.COSCredentials;
import com.qcloud.cos.region.Region;
import lombok.Data;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.Arrays;

/**
 * 腾讯云对象存储客户端
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@Configuration
@ConfigurationProperties(prefix = "cos.client")
@Data
public class CosClientConfig {

    /**
     * accessKey
     */
    private String accessKey;

    /**
     * secretKey
     */
    private String secretKey;

    /**
     * 区域
     */
    private String region;

    /**
     * 桶名
     */
    private String bucket;

    /**
     * 装配腾讯云 COS 客户端
     * <p>
     * F6 D-5：prod profile 下对 COS 四个环境变量做启动期 fail-fast（关闭 DV-R9-07），
     * 仅判断非空不打印任何值；dev/test 行为不变。
     *
     * @param environment Spring 环境（用于读取环境变量）
     * @return COSClient
     */
    @Bean
    public COSClient cosClient(Environment environment) {
        boolean prodProfile = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile));
        if (prodProfile && (StringUtils.isBlank(environment.getProperty("CASP_COS_ACCESS_KEY"))
                || StringUtils.isBlank(environment.getProperty("CASP_COS_SECRET_KEY"))
                || StringUtils.isBlank(environment.getProperty("CASP_COS_REGION"))
                || StringUtils.isBlank(environment.getProperty("CASP_COS_BUCKET")))) {
            throw new IllegalStateException(
                    "生产环境必须配置 COS 环境变量 CASP_COS_ACCESS_KEY/CASP_COS_SECRET_KEY/CASP_COS_REGION/CASP_COS_BUCKET");
        }
        // 初始化用户身份信息(secretId, secretKey)
        COSCredentials cred = new BasicCOSCredentials(accessKey, secretKey);
        // 设置bucket的区域, COS地域的简称请参照 https://www.qcloud.com/document/product/436/6224
        ClientConfig clientConfig = new ClientConfig(new Region(region));
        // 生成cos客户端
        return new COSClient(cred, clientConfig);
    }
}