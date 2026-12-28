# 建表脚本与现库结构对齐 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-align-21-40-03 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./SQL-align-21-40-03-plan.md)（D-0～D-4） |
| 出口 | G-SQL-1～G-SQL-3 全部达成；脚本与现库列/索引 0 差异；零 DB 写入、未 commit |

---

## T0 基线记录

- [x] T0.1 记录 `git log --oneline -3`（HEAD `3ec78dc`）与 `git status --short`（干净）。
- [x] T0.2 只读导出 `casp_db` 9 表 `SHOW CREATE TABLE` 与 `information_schema.COLUMNS`/`STATISTICS`。
- [x] T0.3 解析 `sql/create_table.sql` 与现库逐列比对，确认基线差异 **6 处**：`user` 列顺序 + 4 条列注释（`userPhone`/`miniOpenId`/`unionId`/`mpOpenId`）+ `activity.status` 注释。

## T1 脚本对齐（仅仓库文件）

- [x] T1.1 `user` 表列顺序对齐现库：`studentNo/userName/userCollege/userClass/userPhone` 紧跟 `userRole`，`miniOpenId/unionId/mpOpenId` 移至 `userPhone` 之后。
- [x] T1.2 `user.userPhone` 注释改为现库文本：`联系电话(AES-256-GCM 密文 v1:Base64，兼容存量明文，SEC-10)`。
- [x] T1.3 `user.miniOpenId/unionId/mpOpenId` 注释改为现库文本。
- [x] T1.4 `activity.status` 注释改为现库文本：`活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消`。
- [x] T1.5 不改脚本头部说明、迁移提示、种子 `INSERT`、引擎/字符集及其他 SQL 文件。

## T2 验证

- [x] T2.1 重新运行列/索引比对脚本：`COLUMN_DIFFS=0`、`INDEX_DIFFS=0`。
- [x] T2.2 `git diff --stat` 确认仅 `sql/create_table.sql` 源码改动；`git diff` 确认 6 处差异全部收敛、无多余改动。
- [x] T2.3 确认未执行任何 DDL/DML、未连接写入数据库、未 `git commit`。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/当前阶段、§2.1、§2.4、§10 进度看板、§12 变更记录。
- [x] T3.3 删除系统临时校验脚本，确认仓库无多余临时文件。
