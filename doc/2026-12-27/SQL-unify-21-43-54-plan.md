# 库/脚本/代码三处状态文案统一（受控 DDL）· 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-unify-21-43-54 |
| 日期 | 2026-12-27 |
| 依据 | 用户指令：把库、脚本和代码三处统一，执行受控 DDL；承接 [SQL-align plan](./SQL-align-21-40-03-plan.md) 的 DV-SQL-01 |
| 类型 | 受控 DDL（仅列注释）+ 脚本同步 + 代码核对 |
| 现状 | 代码侧 `ActivityStatusEnum.CANCELED` / 类 Javadoc / `Activity` 实体注释已为「已取消/已下架」；`casp_db.activity.status` 列注释为「5-已取消」；`sql/create_table.sql` 上一轮已对齐现库为「5-已取消」 |

---

## 1. 目标口径

三处统一为 **「5-已取消/已下架」**（与代码枚举及 RBAC 文档一致）：

- 库：`activity.status` 列注释改为 `活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消/已下架`
- 脚本：`sql/create_table.sql` `activity.status` 注释同步为「5-已取消/已下架」
- 代码：核对 `ActivityStatusEnum`、`Activity` 实体注释已一致，无需改动（前端页面标签文案不在本次统一范围）

## 2. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 备份前置 | 执行任何 DDL 前先 `mysqldump --login-path=casp casp_db` 全库备份到仓库外/忽略目录 `target/sql-unify/backup/`，记录字节数与 SHA256；备份失败则终止 |
| D-1 | 受控 DDL 范围 | 仅 `ALTER TABLE activity MODIFY COLUMN status tinyint NOT NULL DEFAULT '0' COMMENT '活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消/已下架'`；列类型/可空/默认值/数据零变更，不改其他列、索引、表注释，不做任何 DML |
| D-2 | 补丁与回滚 | 新增 `sql/patch_20261227_activity_status_comment.sql` 与 `sql/rollback_20261227_activity_status_comment.sql`（仅注释互转），补丁经 `mysql --login-path=casp casp_db` 执行 |
| D-3 | 脚本同步 | `sql/create_table.sql` 第 135 行 `activity.status` 注释改回「5-已取消/已下架」 |
| D-4 | 红线 | 不执行 `sql/create_table.sql`；零 `DROP/DELETE/TRUNCATE`；不改业务 Java 代码（仅核对）；不 commit |

## 3. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-UNI-1 | 备份存在且 SHA256 记录完整 |
| G-UNI-2 | `SHOW CREATE TABLE activity` 前后差异仅 `status` 列 COMMENT 一处；`information_schema` 注释为「5-已取消/已下架」；活动行数/状态分布不变 |
| G-UNI-3 | `sql/create_table.sql` 与现库 9 表列/索引逐项比对 `COLUMN_DIFFS=0`/`INDEX_DIFFS=0`；代码枚举/实体注释一致 |
| G-UNI-4 | 三件套落盘 + 根 `plan.md` 回写；未 commit |

## 4. 回滚

执行 `sql/rollback_20261227_activity_status_comment.sql`（将 `status` 注释改回「5-已取消」），并恢复 `sql/create_table.sql` 对应注释；无数据变更，无需数据回滚。
