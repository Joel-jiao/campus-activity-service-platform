package com.yupi.springbootinit.job;

import com.yupi.springbootinit.manager.UserPhoneMigrationManager;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Locale;

/**
 * 手机号落库加密迁移启动器（SEC-10）
 * <p>
 * 默认不执行（{@code casp.phone-crypto.migration-mode=none}）；仅当显式配置为
 * {@code encrypt}（存量明文回填加密）、{@code rotate}（密钥轮换重加密）或
 * {@code decrypt}（回滚解密）时执行一次。非法模式值直接抛异常，避免误配置。
 *
 * @author campus-activity-service-platform
 */
@Component
@Slf4j
public class UserPhoneMigrationRunner implements CommandLineRunner {

    private static final String MODE_NONE = "none";
    private static final String MODE_ENCRYPT = "encrypt";
    private static final String MODE_ROTATE = "rotate";
    private static final String MODE_DECRYPT = "decrypt";

    @Resource
    private UserPhoneMigrationManager userPhoneMigrationManager;

    @Value("${casp.phone-crypto.migration-mode:none}")
    private String migrationMode;

    @Override
    public void run(String... args) {
        String mode = StringUtils.trimToEmpty(migrationMode).toLowerCase(Locale.ROOT);
        if (StringUtils.isEmpty(mode) || MODE_NONE.equals(mode)) {
            return;
        }
        switch (mode) {
            case MODE_ENCRYPT:
                userPhoneMigrationManager.encryptLegacyPhones();
                break;
            case MODE_ROTATE:
                userPhoneMigrationManager.rotatePhones();
                break;
            case MODE_DECRYPT:
                userPhoneMigrationManager.decryptPhones();
                break;
            default:
                throw new IllegalArgumentException("未知的手机号迁移模式: " + mode);
        }
    }
}
