-- =============================================================================
-- SEC-10 手机号落库加密：user.userPhone 回滚补丁（仅在回滚时执行）
-- 前置条件（必须全部满足，否则禁止执行本脚本）：
--   1. 已停写或降级应用，已备份当前库；
--   2. 已执行应用层解密回填，将存量密文恢复为明文：
--        java -jar springboot-init-0.0.1-SNAPSHOT.jar --casp.phone-crypto.migration-mode=decrypt
--   3. 校验不存在 v1: 密文（期望返回 0）：
--        SELECT COUNT(*) FROM `user` WHERE `userPhone` LIKE 'v1:%';
--   4. 校验明文长度均不超过 20（期望返回 0）：
--        SELECT COUNT(*) FROM `user` WHERE `userPhone` IS NOT NULL AND CHAR_LENGTH(`userPhone`) > 20;
-- 执行后：旧版应用可读取明文手机号。
-- =============================================================================
ALTER TABLE `user`
    MODIFY COLUMN `userPhone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL
    COMMENT '联系电话';
