-- ============================================================================
-- BUS-04 / TD-20 受控运维脚本：活动报名唯一键 (activityId,userId,deleteTime)
-- ============================================================================
-- 【强制警示】
-- 1. 本文件是「受控运维模板」，禁止像 sql/create_table.sql 一样整文件直接执行；
--    仅允许逐段执行只读预览查询，并按预览结果人工逐条执行生成出的单条 UPDATE 语句。
-- 2. 执行任何写操作前，必须先执行 mysqldump 备份数据库到仓库外独立目录并核对备份完整性；
--    建议先在从库/演练库确认结果，再在业务低峰期操作。
-- 3. 全程禁止 DDL（不得修改唯一键/索引定义）、禁止物理 DELETE / TRUNCATE；
--    仅允许逻辑字段 deleteTime 的受控调整。
-- 4. 禁止对同一 (activityId,userId) 的多条历史行批量统一赋值相同 deleteTime
--    （会触发唯一键冲突）；必须使用本脚本 Step 3 生成的「逐行错秒」单条语句，
--    每执行一条核对影响行数 = 1。
-- 5. 业务取消后重报走接口 POST /api/activitySignUp/add（应用复用原行，不写 deleteTime），
--    禁止手工 INSERT 新报名行或手工改动 deleteTime 伪造重报。
-- 6. 唯一键 DDL 优化（生成列/条件唯一索引）不在本脚本范围，须另走 DDL 评审专项。
-- ============================================================================

-- 0) 执行前记录环境与备份信息（只读）
-- SELECT NOW() AS run_at, DATABASE() AS db_name, USER() AS db_user;

-- 1) 只读预览：同一 (activityId,userId) 存在多条未删除活跃行（异常数据，需人工评估业务处置；
--    禁止物理删除，如需置无效请由业务确认后按状态有条件逐行处理）
SELECT activityId, userId, COUNT(*) AS active_cnt, GROUP_CONCAT(id ORDER BY id) AS ids
FROM activity_sign_up
WHERE deleteTime IS NULL
GROUP BY activityId, userId
HAVING COUNT(*) > 1;

-- 2) 只读预览：同一 (activityId,userId,deleteTime) 重复历史组（唯一键冲突来源）
SELECT activityId, userId, deleteTime, COUNT(*) AS dup_cnt, GROUP_CONCAT(id ORDER BY id) AS ids
FROM activity_sign_up
WHERE deleteTime IS NOT NULL
GROUP BY activityId, userId, deleteTime
HAVING COUNT(*) > 1;

-- 3) 只读预览：为重复历史组生成「逐行错秒」单条 UPDATE 建议语句（本查询不修改任何数据）
--    规则：组内按 id 升序，第 1 行保留原 deleteTime，第 rn 行（rn>=2）建议 deleteTime + (rn-1) 秒。
--    执行要求：逐条复制执行并核对 ROW_COUNT()=1；若错秒后的值与其他历史行冲突，先人工调整秒数。
SELECT CONCAT(
         'UPDATE activity_sign_up SET deleteTime = DATE_ADD(deleteTime, INTERVAL ',
         rn - 1, ' SECOND) WHERE id = ', id, ' AND deleteTime IS NOT NULL;'
       ) AS suggested_statement
FROM (
  SELECT id, activityId, userId, deleteTime,
         ROW_NUMBER() OVER (PARTITION BY activityId, userId, deleteTime ORDER BY id) AS rn
  FROM activity_sign_up
  WHERE deleteTime IS NOT NULL
) t
WHERE rn > 1
ORDER BY activityId, userId, id;

-- 4) 执行后复核（只读）：重复历史组应为空；重复活跃组应继续按 Step 1 人工评估处置
SELECT COUNT(*) AS remaining_duplicate_history_groups
FROM (
  SELECT activityId, userId, deleteTime
  FROM activity_sign_up
  WHERE deleteTime IS NOT NULL
  GROUP BY activityId, userId, deleteTime
  HAVING COUNT(*) > 1
) d;

-- 5) 回滚说明：Step 3 每条语句仅将目标行 deleteTime 增加指定秒数，原始备份可用于人工核对；
--    如需撤销某条，请在确认不重新制造唯一键冲突的前提下，按备份记录的原始 deleteTime 逐条还原。
-- ============================================================================
