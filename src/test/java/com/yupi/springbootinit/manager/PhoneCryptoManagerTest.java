package com.yupi.springbootinit.manager;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 手机号落库加密管理器测试（SEC-10）
 * <p>
 * 覆盖加解密回环与格式、随机 IV、存量明文透传、篡改/错密钥/非法 Base64 失败、
 * old-key 轮换解密、prod 密钥守卫与 dev 默认密钥。不依赖数据库/Redis。
 *
 * @author campus-activity-service-platform
 */
class PhoneCryptoManagerTest {

    private static final String PLAIN_PHONE = "13800000000";

    /**
     * T-SEC10-U1：加密→解密回环、密文格式 v1:Base64、11 位手机号密文长度 55≤128、空值原样
     */
    @Test
    void testEncryptDecryptRoundTripAndFormat() {
        PhoneCryptoManager manager = new PhoneCryptoManager(devEnvironment(), "", "");
        String cipher = manager.encrypt(PLAIN_PHONE);
        Assertions.assertNotNull(cipher);
        Assertions.assertTrue(cipher.startsWith(PhoneCryptoManager.CIPHER_PREFIX), "密文应以 v1: 开头");
        Assertions.assertNotEquals(PLAIN_PHONE, cipher, "密文不应等于明文");
        Assertions.assertEquals(55, cipher.length(), "11 位手机号密文长度应为 55");
        Assertions.assertTrue(cipher.length() <= 128, "密文应能落入 varchar(128)");
        Assertions.assertEquals(PLAIN_PHONE, manager.decrypt(cipher));
        Assertions.assertNull(manager.encrypt(null));
        Assertions.assertNull(manager.decrypt(null));
        Assertions.assertEquals("", manager.encrypt(""));
        Assertions.assertEquals("", manager.decrypt(""));
    }

    /**
     * T-SEC10-U2：同一明文两次加密使用不同随机 IV，密文不同且均可解密
     */
    @Test
    void testRandomIvMakesCiphertextDifferent() {
        PhoneCryptoManager manager = new PhoneCryptoManager(devEnvironment(), "", "");
        String cipher1 = manager.encrypt(PLAIN_PHONE);
        String cipher2 = manager.encrypt(PLAIN_PHONE);
        Assertions.assertNotEquals(cipher1, cipher2, "随机 IV 应使两次密文不同");
        Assertions.assertEquals(PLAIN_PHONE, manager.decrypt(cipher1));
        Assertions.assertEquals(PLAIN_PHONE, manager.decrypt(cipher2));
    }

    /**
     * T-SEC10-U3：不带 v1: 前缀的存量明文解密原样透传（兼容迁移前后）
     */
    @Test
    void testLegacyPlaintextPassthrough() {
        PhoneCryptoManager manager = new PhoneCryptoManager(devEnvironment(), "", "");
        Assertions.assertFalse(manager.isEncrypted("13900001111"));
        Assertions.assertEquals("13900001111", manager.decrypt("13900001111"));
        Assertions.assertTrue(manager.isEncrypted("v1:abcdef"));
    }

    /**
     * T-SEC10-U4：篡改密文、非法 Base64、截断密文均抛 50001 中文提示
     */
    @Test
    void testTamperedCiphertextRejected() {
        PhoneCryptoManager manager = new PhoneCryptoManager(devEnvironment(), "", "");
        String cipher = manager.encrypt(PLAIN_PHONE);
        char original = cipher.charAt(10);
        char replaced = original == 'A' ? 'B' : 'A';
        String tampered = cipher.substring(0, 10) + replaced + cipher.substring(11);
        assertDecryptFailed(manager, tampered);
        assertDecryptFailed(manager, "v1:not-base64!!!");
        assertDecryptFailed(manager, "v1:AAAA");
    }

    /**
     * T-SEC10-U5：使用不同密钥无法解密（密文不被跨密钥接受）
     */
    @Test
    void testWrongKeyRejected() {
        PhoneCryptoManager managerA = new PhoneCryptoManager(devEnvironment(), base64Key("key-a-0123456789"), "");
        PhoneCryptoManager managerB = new PhoneCryptoManager(devEnvironment(), base64Key("key-b-0123456789"), "");
        String cipher = managerA.encrypt(PLAIN_PHONE);
        Assertions.assertEquals(PLAIN_PHONE, managerA.decrypt(cipher));
        assertDecryptFailed(managerB, cipher);
    }

    /**
     * T-SEC10-U6：轮换期新密钥 + old-key 可解旧密文，新密文只能由新密钥解
     */
    @Test
    void testOldKeyDecryptsLegacyCiphertext() {
        String oldKey = base64Key("old-key-0123456789");
        String newKey = base64Key("new-key-0123456789");
        PhoneCryptoManager oldManager = new PhoneCryptoManager(devEnvironment(), oldKey, "");
        String oldCipher = oldManager.encrypt(PLAIN_PHONE);

        PhoneCryptoManager rotated = new PhoneCryptoManager(devEnvironment(), newKey, oldKey);
        Assertions.assertEquals(PLAIN_PHONE, rotated.decrypt(oldCipher), "轮换期应能解旧密钥密文");
        String newCipher = rotated.encrypt(PLAIN_PHONE);
        Assertions.assertEquals(PLAIN_PHONE, rotated.decrypt(newCipher));

        PhoneCryptoManager newOnly = new PhoneCryptoManager(devEnvironment(), newKey, "");
        assertDecryptFailed(newOnly, oldCipher);
        Assertions.assertEquals(PLAIN_PHONE, newOnly.decrypt(newCipher));
    }

    /**
     * T-SEC10-U7：prod 缺密钥/占位符/非法 Base64/长度不足均 fail-fast；合法密钥可正常加解密
     */
    @Test
    void testProdGuardFailFast() {
        MockEnvironment prod = prodEnvironment();
        IllegalStateException missing = Assertions.assertThrows(IllegalStateException.class,
                () -> new PhoneCryptoManager(prod, "", ""));
        Assertions.assertTrue(missing.getMessage().contains("CASP_PHONE_KEY"));
        Assertions.assertThrows(IllegalStateException.class,
                () -> new PhoneCryptoManager(prod, "${CASP_PHONE_KEY}", ""));
        Assertions.assertThrows(IllegalStateException.class,
                () -> new PhoneCryptoManager(prod, "not-base64", ""));
        String shortKey = Base64.getEncoder().encodeToString("short".getBytes(StandardCharsets.UTF_8));
        Assertions.assertThrows(IllegalStateException.class,
                () -> new PhoneCryptoManager(prod, shortKey, ""));

        String validKey = base64Key("prod-key-0123456789abc");
        Assertions.assertThrows(IllegalStateException.class,
                () -> new PhoneCryptoManager(prod, validKey, "bad-old-key"));
        PhoneCryptoManager manager = new PhoneCryptoManager(prod, validKey, "");
        Assertions.assertEquals(PLAIN_PHONE, manager.decrypt(manager.encrypt(PLAIN_PHONE)));
    }

    /**
     * T-SEC10-U8：非 prod 缺密钥跌落 dev 默认密钥；显式传入非法密钥仍 fail-fast
     */
    @Test
    void testDevDefaultAndInvalidExplicitKey() {
        PhoneCryptoManager devDefault = new PhoneCryptoManager(devEnvironment(), "", "");
        Assertions.assertEquals(PLAIN_PHONE, devDefault.decrypt(devDefault.encrypt(PLAIN_PHONE)));
        PhoneCryptoManager devPlaceholder = new PhoneCryptoManager(devEnvironment(), "${CASP_PHONE_KEY}", "");
        Assertions.assertEquals(PLAIN_PHONE, devPlaceholder.decrypt(devDefault.encrypt(PLAIN_PHONE)));
        Assertions.assertThrows(IllegalStateException.class,
                () -> new PhoneCryptoManager(devEnvironment(), "bad-key", ""));
    }

    /**
     * 断言解密失败抛出 50001 且消息为中文提示
     *
     * @param manager 管理器
     * @param stored  非法密文
     */
    private void assertDecryptFailed(PhoneCryptoManager manager, String stored) {
        BusinessException exception = Assertions.assertThrows(BusinessException.class,
                () -> manager.decrypt(stored));
        Assertions.assertEquals(ErrorCode.SYSTEM_ERROR.getCode(), exception.getCode());
        Assertions.assertTrue(exception.getMessage().contains("手机号数据解密失败"));
    }

    /**
     * 非 prod 环境
     *
     * @return MockEnvironment
     */
    private MockEnvironment devEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("dev");
        return environment;
    }

    /**
     * prod 环境
     *
     * @return MockEnvironment
     */
    private MockEnvironment prodEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        return environment;
    }

    /**
     * 生成 32 字节 Base64 密钥
     *
     * @param seed 种子文本
     * @return Base64 密钥
     */
    private static String base64Key(String seed) {
        byte[] key = new byte[32];
        byte[] seedBytes = seed.getBytes(StandardCharsets.UTF_8);
        System.arraycopy(seedBytes, 0, key, 0, Math.min(seedBytes.length, key.length));
        return Base64.getEncoder().encodeToString(key);
    }
}
