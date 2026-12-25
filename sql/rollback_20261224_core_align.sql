-- =============================================================================
-- CORE 核心功能对齐专项 回滚脚本（仅交付，默认不执行）
-- 警告：
--   1) 执行前确认应用已停止且新列不承载业务数据（如已产生活动/学分记录，请先备份并评估数据丢失）；
--   2) 本脚本仅撤销 sql/patch_20261224_core_align.sql 的结构与字典变更，不做物理 DELETE；
--   3) 旧 5 条大类恢复 status=1；新 4 条大类保留物理行（仅停用，避免与活动引用/审计冲突），
--      如需彻底移除请人工确认无活动引用后按主键逻辑处理；
--   4) 执行前建议再次 mysqldump 备份。
-- =============================================================================

-- 1. 恢复旧 5 条分类启用，新 4 条大类停用（保留行）
UPDATE `activity_category` SET `status` = 1
WHERE `categoryCode` IN ('lecture', 'art', 'sports', 'volunteer', 'competition')
  AND `deleteTime` IS NULL;
UPDATE `activity_category` SET `status` = 0
WHERE `categoryCode` IN ('social_practice', 'club', 'quality_education', 'labor_education')
  AND `deleteTime` IS NULL;

-- 2. student_credit_record 撤销新增列/索引并恢复 creditType 旧注释与默认值
ALTER TABLE `student_credit_record`
    DROP KEY `idx_user_term`,
    DROP COLUMN `semester`,
    DROP COLUMN `schoolYear`,
    MODIFY COLUMN `creditType` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'second_class' COMMENT '分值类型：second_class-第二课堂 / comprehensive-综测 / volunteer-志愿时长';

-- 3. activity 撤销新增索引与 15 列
ALTER TABLE `activity`
    DROP KEY `idx_major_term`,
    DROP COLUMN `applyTime`,
    DROP COLUMN `activityImages`,
    DROP COLUMN `notes`,
    DROP COLUMN `targetGroup`,
    DROP COLUMN `videoLink`,
    DROP COLUMN `studyHours`,
    DROP COLUMN `semester`,
    DROP COLUMN `schoolYear`,
    DROP COLUMN `isClubActivity`,
    DROP COLUMN `targetObject`,
    DROP COLUMN `targetGrade`,
    DROP COLUMN `organizerUnit`,
    DROP COLUMN `organizerStudentNo`,
    DROP COLUMN `organizerPhone`,
    DROP COLUMN `activityAttr`;
