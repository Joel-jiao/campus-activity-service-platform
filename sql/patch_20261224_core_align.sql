-- =============================================================================
-- CORE 核心功能对齐专项（受控 DDL，2026-12-24 方案 D-0 批准）
-- 目标库：casp_db（仅增量 ALTER / 字典 INSERT / 旧大类 UPDATE status=0）
-- 执行前必须已 mysqldump 全库备份到 target/core-backup/
-- 说明：
--   1) 不执行 DROP / DELETE / TRUNCATE，不修改存量业务行数据；
--   2) activity 新增 15 列均为可空/带默认，兼容存量 2 条活动（新列为 NULL）；
--   3) student_credit_record.creditType 语义改为 ABCD 类综测分 + 学时，default 'A'；
--   4) activity_category 新增 4 条活动大类并停用旧 5 条（status=0，不删行）；
--   5) 回滚脚本见 sql/rollback_20261224_core_align.sql（仅交付不执行）。
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. activity：新增 15 列（对应《核心功能对齐.md》注 3 活动详情表）
-- -----------------------------------------------------------------------------
ALTER TABLE `activity`
    ADD COLUMN `activityAttr` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动属性/活动类别：A-A类思想品德素质 / B-B类科学文化素质 / C-C类身体心理素质 / D-D类就业创业能力 / STUDY_HOURS-学时' AFTER `auditRemark`,
    ADD COLUMN `organizerPhone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发起者电话（发布活动者联系电话）' AFTER `activityAttr`,
    ADD COLUMN `organizerStudentNo` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发起者学工号' AFTER `organizerPhone`,
    ADD COLUMN `organizerUnit` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发起单位' AFTER `organizerStudentNo`,
    ADD COLUMN `targetGrade` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '面向年级' AFTER `organizerUnit`,
    ADD COLUMN `targetObject` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '面向对象' AFTER `targetGrade`,
    ADD COLUMN `isClubActivity` tinyint NOT NULL DEFAULT '0' COMMENT '是否为社团活动：0-否 1-是' AFTER `targetObject`,
    ADD COLUMN `schoolYear` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动学年（YYYY-YYYY，相邻年）' AFTER `isClubActivity`,
    ADD COLUMN `semester` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动学期：第一学期/第二学期' AFTER `schoolYear`,
    ADD COLUMN `studyHours` decimal(5,2) NOT NULL DEFAULT '0.00' COMMENT '学时（0~99.99，活动属性为 STUDY_HOURS 时须大于 0）' AFTER `semester`,
    ADD COLUMN `videoLink` varchar(512) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '视频链接（http/https）' AFTER `studyHours`,
    ADD COLUMN `targetGroup` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '面向群体' AFTER `videoLink`,
    ADD COLUMN `notes` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '注意事项' AFTER `targetGroup`,
    ADD COLUMN `activityImages` varchar(1024) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '活动图片URL（多个逗号分隔）' AFTER `notes`,
    ADD COLUMN `applyTime` datetime DEFAULT NULL COMMENT '申请时间（服务端创建活动时写入，只读）' AFTER `activityImages`,
    ADD KEY `idx_major_term` (`categoryId`,`schoolYear`,`semester`,`status`) COMMENT '活动大类+学年+学期+状态组合筛选索引';

-- -----------------------------------------------------------------------------
-- 2. student_credit_record：creditType 口径改版 + 学年/学期快照列
-- -----------------------------------------------------------------------------
ALTER TABLE `student_credit_record`
    MODIFY COLUMN `creditType` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'A' COMMENT '分值类型：A-A类思想品德素质 / B-B类科学文化素质 / C-C类身体心理素质 / D-D类就业创业能力 / STUDY_HOURS-学时',
    ADD COLUMN `schoolYear` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学年（发放时快照自活动，YYYY-YYYY）' AFTER `creditType`,
    ADD COLUMN `semester` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学期（发放时快照自活动：第一学期/第二学期）' AFTER `schoolYear`,
    ADD KEY `idx_user_term` (`userId`,`schoolYear`,`semester`) COMMENT '按学生+学年+学期统计索引';

-- -----------------------------------------------------------------------------
-- 3. activity_category：复用为「活动大类」字典（新增 4 条启用，旧 5 条停用不删）
-- -----------------------------------------------------------------------------
INSERT INTO `activity_category` (`categoryName`, `categoryCode`, `sort`, `status`) VALUES
    ('社会实践活动', 'social_practice', 1, 1),
    ('社团活动', 'club', 2, 1),
    ('素质教育活动', 'quality_education', 3, 1),
    ('劳动教育活动', 'labor_education', 4, 1);

UPDATE `activity_category`
SET `status` = 0
WHERE `categoryCode` IN ('lecture', 'art', 'sports', 'volunteer', 'competition')
  AND `deleteTime` IS NULL;
