# 库/脚本/代码三处状态文案统一（受控 DDL）· 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-unify-21-43-54 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./SQL-unify-21-43-54-plan.md)（D-0～D-4） |
| 出口 | G-UNI-1～G-UNI-4 全部达成；库/脚本/代码统一为「已取消/已下架」；未 commit |

---

## T0 基线

- [x] T0.1 记录 `git log --oneline -2`、`git status --short`。
- [x] T0.2 导出 `SHOW CREATE TABLE casp_db.activity` 基线到 `target/sql-unify/`，记录活动行数与 `status` 分布。
- [x] T0.3 核对代码侧：`ActivityStatusEnum`、`Activity` 实体注释均为「已取消/已下架」。

## T1 备份与受控 DDL

- [x] T1.1 `mysqldump --login-path=casp casp_db` 备份到 `target/sql-unify/backup/casp_db-<时间戳>.sql`，记录字节数与 SHA256。
- [x] T1.2 新增 `sql/patch_20261227_activity_status_comment.sql` 与 `sql/rollback_20261227_activity_status_comment.sql`。
- [x] T1.3 执行补丁 SQL（仅 `ALTER TABLE activity MODIFY COLUMN status ... COMMENT`）。
- [x] T1.4 导出执行后 `SHOW CREATE TABLE`，核对差异仅 `status` 注释一处；活动行数/状态分布不变。

## T2 脚本与代码统一

- [x] T2.1 `sql/create_table.sql` `activity.status` 注释改回「5-已取消/已下架」。
- [x] T2.2 逐列/逐索引比对 `sql/create_table.sql` 与现库：`COLUMN_DIFFS=0`、`INDEX_DIFFS=0`。
- [x] T2.3 复核代码侧枚举/实体注释与目标口径一致（无需改动）。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build），记录 DDL 前后证据与 SHA256。
- [x] T3.2 回写根 `plan.md`：表头版本/当前阶段、§2.1、§2.4、§10、§12（关闭 DV-SQL-01）。
- [x] T3.3 清理系统临时校验脚本，确认仓库无多余临时文件。
