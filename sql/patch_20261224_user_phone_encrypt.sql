-- =============================================================================
-- SEC-10 手机号落库加密：user.userPhone 扩列补丁
-- 说明：AES-256-GCM 密文格式为 v1: + Base64(12B IV || ciphertext || 16B tag)，
--       11 位手机号密文约 55 字符，原 varchar(20) 无法容纳。
-- 执行前：必须先执行 mysqldump 备份（见 target/sec10-backup/）；
--         不得在生产/共享库直接执行，须按发布流程评审后执行。
-- 执行后：需配置环境变量 CASP_PHONE_KEY（Base64 32 字节）并执行存量回填：
--         java -jar springboot-init-0.0.1-SNAPSHOT.jar --casp.phone-crypto.migration-mode=encrypt
-- 回滚：先执行 migration-mode=decrypt 并确认无 v1:% 行，再执行
--       sql/rollback_20261224_user_phone_encrypt.sql
-- =============================================================================
ALTER TABLE `user`
    MODIFY COLUMN `userPhone` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL
    COMMENT '联系电话(AES-256-GCM 密文 v1:Base64，兼容存量明文，SEC-10)';
