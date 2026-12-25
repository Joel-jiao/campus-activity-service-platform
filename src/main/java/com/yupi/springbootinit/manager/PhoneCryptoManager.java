package com.yupi.springbootinit.manager;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.handler.EncryptedPhoneTypeHandler;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * 手机号落库加密管理器（SEC-10）
 * <p>
 * 算法：AES-256-GCM（JDK 内置 JCE，不引入新依赖），每次写入生成 12 字节随机 IV，
 * 认证标签 128 bit；落库格式为 {@code v1:} + Base64(IV || ciphertext || tag)。
 * 11 位手机号密文约 55 字符，兼容 user.userPhone varchar(128)。
 * <p>
 * 密钥通过 {@code casp.phone-crypto.key}（环境变量 {@code CASP_PHONE_KEY}）注入，
 * 轮换期旧密钥通过 {@code casp.phone-crypto.old-key}（环境变量 {@code CASP_PHONE_KEY_OLD}）注入，
 * 仅用于解密旧密文，新写入始终使用当前密钥。
 * prod profile 启动期强校验密钥合法性并 fail-fast；非 prod 未配置时回落仅限本地开发的默认密钥。
 * 日志与异常均不输出密钥、密文与明文手机号。
 *
 * @author campus-activity-service-platform
 */
@Component
@Slf4j
public class PhoneCryptoManager {

    /**
     * 密文格式前缀（算法版本标记）
     */
    public static final String CIPHER_PREFIX = "v1:";

    /**
     * 加密算法变换名
     */
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    /**
     * GCM IV 字节长度
     */
    private static final int IV_LENGTH = 12;

    /**
     * GCM 认证标签位数
     */
    private static final int TAG_LENGTH_BITS = 128;

    /**
     * GCM 认证标签字节长度
     */
    private static final int TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8;

    /**
     * AES-256 密钥字节长度
     */
    private static final int KEY_LENGTH_BYTES = 32;

    /**
     * 仅本地开发默认密钥（32 字节 ASCII "casp-dev-phone-key-20261224-0000" 的 Base64）；
     * 生产 profile 由 validateConfig 强制要求注入 CASP_PHONE_KEY，禁止使用本默认值。
     */
    private static final String DEV_DEFAULT_KEY_BASE64 =
            "Y2FzcC1kZXYtcGhvbmUta2V5LTIwMjYxMjI0LTAwMDA=";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * 当前加密密钥（不提供 getter，避免泄漏）
     */
    private final byte[] currentKey;

    /**
     * 轮换期旧解密密钥，可为 null
     */
    private final byte[] oldKey;

    public PhoneCryptoManager(Environment environment,
            @Value("${casp.phone-crypto.key:}") String key,
            @Value("${casp.phone-crypto.old-key:}") String oldKey) {
        KeyConfig keyConfig = validateConfig(environment, key, oldKey);
        this.currentKey = keyConfig.currentKey;
        this.oldKey = keyConfig.oldKey;
        EncryptedPhoneTypeHandler.setCryptoManager(this);
    }

    /**
     * 校验并解析密钥配置（包级可见，供单测直接验证）
     *
     * @param environment Spring 环境
     * @param key         当前密钥配置值
     * @param oldKey      旧密钥配置值（可选）
     * @return 解析后的密钥字节
     */
    static KeyConfig validateConfig(Environment environment, String key, String oldKey) {
        boolean prodProfile = environment != null && Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile));
        String resolvedCurrent = key;
        if (isBlankOrPlaceholder(resolvedCurrent)) {
            if (prodProfile) {
                throw new IllegalStateException(
                        "生产环境必须配置手机号加密密钥环境变量 CASP_PHONE_KEY（Base64 32 字节）");
            }
            resolvedCurrent = DEV_DEFAULT_KEY_BASE64;
        }
        byte[] currentBytes = decodeKey(resolvedCurrent,
                prodProfile ? "生产环境手机号加密密钥 CASP_PHONE_KEY 格式非法（需 Base64 32 字节）"
                        : "手机号加密密钥格式非法（需 Base64 32 字节）");
        byte[] oldBytes = null;
        if (!isBlankOrPlaceholder(oldKey)) {
            oldBytes = decodeKey(oldKey, "手机号旧加密密钥 CASP_PHONE_KEY_OLD 格式非法（需 Base64 32 字节）");
        }
        return new KeyConfig(currentBytes, oldBytes);
    }

    /**
     * 判断配置值是否为空或未解析占位符
     *
     * @param value 配置值
     * @return true=不可用
     */
    private static boolean isBlankOrPlaceholder(String value) {
        return StringUtils.isBlank(value) || value.trim().contains("${");
    }

    /**
     * Base64 解码密钥并校验长度
     *
     * @param base64Key   Base64 密钥
     * @param errorMessage 校验失败提示（不含密钥值）
     * @return 32 字节密钥
     */
    private static byte[] decodeKey(String base64Key, String errorMessage) {
        try {
            byte[] decoded = Base64.getDecoder().decode(base64Key.trim());
            if (decoded.length != KEY_LENGTH_BYTES) {
                throw new IllegalStateException(errorMessage);
            }
            return decoded;
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(errorMessage);
        }
    }

    /**
     * 加密手机号明文：空/空白原样返回，非空返回 {@code v1:} 前缀密文
     *
     * @param plain 明文手机号
     * @return 密文或原空值
     */
    public String encrypt(String plain) {
        if (StringUtils.isBlank(plain)) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            SECURE_RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(currentKey, "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return CIPHER_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException e) {
            log.error("user phone encrypt failed");
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "手机号数据加密失败");
        }
    }

    /**
     * 解密手机号：空/空白原样返回；无 {@code v1:} 前缀视为存量明文原样返回；
     * 密文依次用当前密钥、旧密钥解密，全部失败抛业务异常
     *
     * @param stored 库中存储值（密文或存量明文）
     * @return 明文手机号
     */
    public String decrypt(String stored) {
        if (StringUtils.isBlank(stored)) {
            return stored;
        }
        if (!isEncrypted(stored)) {
            // 存量明文（迁移前/回滚后）直接透传，避免切换期读取失败
            return stored;
        }
        byte[] combined;
        try {
            combined = Base64.getDecoder().decode(stored.substring(CIPHER_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw decryptFailed();
        }
        if (combined.length <= IV_LENGTH + TAG_LENGTH_BYTES) {
            throw decryptFailed();
        }
        byte[] iv = Arrays.copyOfRange(combined, 0, IV_LENGTH);
        byte[] cipherBytes = Arrays.copyOfRange(combined, IV_LENGTH, combined.length);
        String plain = tryDecrypt(iv, cipherBytes, currentKey);
        if (plain == null && oldKey != null) {
            plain = tryDecrypt(iv, cipherBytes, oldKey);
        }
        if (plain == null) {
            throw decryptFailed();
        }
        return plain;
    }

    /**
     * 判断存储值是否为加密格式
     *
     * @param value 存储值
     * @return true=带 v1: 前缀
     */
    public boolean isEncrypted(String value) {
        return value != null && value.startsWith(CIPHER_PREFIX);
    }

    /**
     * 使用指定密钥尝试解密，失败返回 null（不打印任何敏感值）
     *
     * @param iv          12 字节 IV
     * @param cipherBytes 密文 + tag
     * @param key         32 字节密钥
     * @return 明文；失败返回 null
     */
    private String tryDecrypt(byte[] iv, byte[] cipherBytes, byte[] key) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            return null;
        }
    }

    /**
     * 解密失败统一处理：日志不含密文与明文
     *
     * @return 业务异常（由调用方抛出）
     */
    private BusinessException decryptFailed() {
        log.error("user phone decrypt failed, reason=invalid ciphertext or key mismatch");
        return new BusinessException(ErrorCode.SYSTEM_ERROR, "手机号数据解密失败");
    }

    /**
     * 解析后的密钥配置
     */
    static class KeyConfig {

        private final byte[] currentKey;

        private final byte[] oldKey;

        KeyConfig(byte[] currentKey, byte[] oldKey) {
            this.currentKey = currentKey;
            this.oldKey = oldKey;
        }

        byte[] getCurrentKey() {
            return currentKey;
        }

        byte[] getOldKey() {
            return oldKey;
        }
    }
}
