package com.yupi.springbootinit.manager;

import com.yupi.springbootinit.mapper.UserMapper;
import com.yupi.springbootinit.model.dto.user.UserPhoneRow;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.List;

/**
 * 手机号落库加密迁移管理器（SEC-10）
 * <p>
 * 通过 {@link UserMapper} 的原始 SQL 读写库中手机号原值（绕过 TypeHandler），
 * 支持存量明文回填加密（encrypt）、密钥轮换重加密（rotate）与回滚解密（decrypt）。
 * 逐行幂等更新、无整批事务；日志仅输出模式与条数，不打印手机号、密文与密钥。
 *
 * @author campus-activity-service-platform
 */
@Component
@Slf4j
public class UserPhoneMigrationManager {

    @Resource
    private UserMapper userMapper;

    @Resource
    private PhoneCryptoManager phoneCryptoManager;

    /**
     * 存量明文手机号回填加密（仅处理非空且不带 v1: 前缀的行）
     *
     * @return 实际更新行数
     */
    public int encryptLegacyPhones() {
        List<UserPhoneRow> rows = userMapper.selectPlainPhoneRows();
        int processed = 0;
        for (UserPhoneRow row : rows) {
            String raw = row.getUserPhone();
            if (StringUtils.isBlank(raw) || phoneCryptoManager.isEncrypted(raw)) {
                continue;
            }
            processed += userMapper.updateUserPhoneRaw(row.getId(), phoneCryptoManager.encrypt(raw));
        }
        log.info("user phone migration finished, mode=encrypt, processed={}", processed);
        return processed;
    }

    /**
     * 密钥轮换：解密全部 v1: 密文后使用当前密钥重新加密
     *
     * @return 实际更新行数
     */
    public int rotatePhones() {
        List<UserPhoneRow> rows = userMapper.selectEncryptedPhoneRows();
        int processed = 0;
        for (UserPhoneRow row : rows) {
            String plain = phoneCryptoManager.decrypt(row.getUserPhone());
            processed += userMapper.updateUserPhoneRaw(row.getId(), phoneCryptoManager.encrypt(plain));
        }
        log.info("user phone migration finished, mode=rotate, processed={}", processed);
        return processed;
    }

    /**
     * 回滚解密：将全部 v1: 密文恢复为明文（回滚发布前使用，需配合回滚 DDL）
     *
     * @return 实际更新行数
     */
    public int decryptPhones() {
        List<UserPhoneRow> rows = userMapper.selectEncryptedPhoneRows();
        int processed = 0;
        for (UserPhoneRow row : rows) {
            String plain = phoneCryptoManager.decrypt(row.getUserPhone());
            processed += userMapper.updateUserPhoneRaw(row.getId(), plain);
        }
        log.info("user phone migration finished, mode=decrypt, processed={}", processed);
        return processed;
    }
}
