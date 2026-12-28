# 库/脚本/代码三处状态文案统一（受控 DDL）· 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-unify-21-43-54 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./SQL-unify-21-43-54-plan.md)（D-0～D-4）· [task](./SQL-unify-21-43-54-task.md) |
| 入口基线 | HEAD `3ec78dc`；`activity.status` 列注释「5-已取消」；`sql/create_table.sql` 同现库；`ActivityStatusEnum`/`Activity` 注释已为「已取消/已下架」 |
| 出口结论 | **G-UNI-1～G-UNI-4 全部达成**；库/脚本/代码三处统一为「5-已取消/已下架」；仅列注释受控 DDL，数据零变更；`COLUMN_DIFFS=0`/`INDEX_DIFFS=0`；关闭 DV-SQL-01；未 commit |

---

## 0. 门禁对照（G-UNI-1～G-UNI-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-UNI-1** 备份前置 | ✅ 达成 | `mysqldump --login-path=casp --default-character-set=utf8mb4 --result-file=target/sql-unify/backup/casp_db-20261227-214500.sql casp_db`；字节 **962,563 B**；SHA256 `E83E96D4FF7044F7308A96577AC8E75B113A01E7D69EBA6667925D1EC31F8B1C`；尾部 `-- Dump completed on 2026-12-27 21:44:26` |
| **G-UNI-2** 受控 DDL 与数据不变 | ✅ 达成 | 执行 `sql/patch_20261227_activity_status_comment.sql`（`rc=0`）；`SHOW CREATE TABLE activity` 前后对比仅 `status` 注释 1 行变化（`DIFF_LINES=2`，即 1 减 1 加）；`information_schema`：`tinyint / NO / 0 / 活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消/已下架`；活动总行数 **577**、活跃 **15** 前后一致；status 分布 `0:61 / 1:442 / 2:7 / 3:46 / 4:2 / 5:19` 前后一致 |
| **G-UNI-3** 脚本与代码统一 | ✅ 达成 | `sql/create_table.sql` L135 `activity.status` 注释同步为「5-已取消/已下架」；临时校验脚本逐列/逐索引比对 9 表与现库：`COLUMN_DIFFS=0`、`INDEX_DIFFS=0`；代码侧 `ActivityStatusEnum.java:12/24`、`Activity.java:114` 本已为「已取消/已下架」，无需改动 |
| **G-UNI-4** 文档与合规 | ✅ 达成 | 三件套落盘；根 `plan.md` 回写（表头 v3.10.8→**v3.10.9**、当前阶段、§2.1、§2.4、§10、§12）；未执行 `sql/create_table.sql`、无 `DROP/DELETE/TRUNCATE`、无业务代码改动、未 commit |

---

## 1. 实际改动文件清单与要点

### 1.1 SQL 脚本

| 文件 | 改动要点 |
| --- | --- |
| [sql/patch_20261227_activity_status_comment.sql](file:///d:/Code/campus-activity-service-platform/sql/patch_20261227_activity_status_comment.sql)（新增，已执行） | 仅 `ALTER TABLE activity MODIFY COLUMN status tinyint NOT NULL DEFAULT '0' COMMENT '活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消/已下架'`；头部注明备份前置与回滚脚本 |
| [sql/rollback_20261227_activity_status_comment.sql](file:///d:/Code/campus-activity-service-platform/sql/rollback_20261227_activity_status_comment.sql)（新增，未执行） | 仅把 `activity.status` 注释改回「5-已取消」，无数据变更 |
| [sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L135)（修改） | `activity.status` 注释由「5-已取消」改为「5-已取消/已下架」，与现库/代码一致 |

### 1.2 代码

- 核对（未改动）：[ActivityStatusEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/ActivityStatusEnum.java#L12-L24)（类 Javadoc 与 `CANCELED("已取消/已下架", 5)`）、[Activity.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/Activity.java#L114) 状态注释均已为「5-已取消/已下架」，与目标口径一致。
- 说明：前端页面展示标签（`format.ts` `activityStatusText(5)='已取消'`、`activity-manage` 筛选标签）属 UI 文案且受既有 Vitest 断言约束，不在本次「库/脚本/代码（枚举/实体注释）」统一范围。

### 1.3 文档

| 文件 | 改动要点 |
| --- | --- |
| [doc/2026-12-27/SQL-unify-21-43-54-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-unify-21-43-54-plan.md)（新增） | 目标口径、D-0～D-4、G-UNI-1～4、回滚 |
| [doc/2026-12-27/SQL-unify-21-43-54-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-unify-21-43-54-task.md)（新增） | T0 基线 / T1 备份与 DDL / T2 脚本与代码 / T3 文档回写 |
| [doc/2026-12-27/SQL-unify-21-43-54-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-unify-21-43-54-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.8→**v3.10.9**、当前阶段追加；§2.1 新增 SQL-unify 行；§2.4 追加终态；§10 新增看板行；§12 新增 v3.10.9 记录 |

---

## 2. 受控 DDL 执行记录

| 步骤 | 命令/动作 | 结果 |
| --- | --- | --- |
| 1 备份 | `mysqldump --login-path=casp --default-character-set=utf8mb4 --result-file=target/sql-unify/backup/casp_db-20261227-214500.sql casp_db` | rc=0，962,563 B，SHA256 `E83E96D4…8B1C`，`Dump completed` |
| 2 基线 | `SHOW CREATE TABLE casp_db.activity\G` + 行数/状态分布 | 存 `target/sql-unify/T-UNI-01-activity-before.txt`、`T-UNI-01-baseline.txt`（577 行 / 活跃 15；`0:61 1:442 2:7 3:46 4:2 5:19`） |
| 3 执行 | `mysql --login-path=casp --default-character-set=utf8mb4 -e "source .../sql/patch_20261227_activity_status_comment.sql"` | `patch_rc=0` |
| 4 复核 | `SHOW CREATE TABLE` 前后 diff + `information_schema.COLUMNS` + 行数/分布 | 仅 `status` 注释 1 行变化（`DIFF_LINES=2`）；注释「5-已取消/已下架」；行数与分布不变；存 `target/sql-unify/T-UNI-02-activity-after.txt`、`T-UNI-02-verify.txt` |
| 5 脚本比对 | 临时 Python 脚本解析 `sql/create_table.sql` 9 表与现库逐列/逐索引比对 | `COLUMN_DIFFS=0`、`INDEX_DIFFS=0`；存 `target/sql-unify/T-UNI-03-verify.txt` |
| 6 代码核对 | 检索枚举/实体注释 | 已为「已取消/已下架」，存 `target/sql-unify/T-UNI-04-code-check.txt` |

---

## 3. 约束与边界

- 仅执行 1 条 `ALTER TABLE ... MODIFY COLUMN`（仅 COMMENT）；未执行 `sql/create_table.sql`、无 `DROP/TRUNCATE/DELETE`、无业务 DML、未改其他列/索引/表注释。
- 未改 Java/前端代码、配置与依赖；未 commit。
- DV-SQL-01 已关闭：库、脚本、代码三处状态 5 文案统一为「已取消/已下架」。
- 回滚方式：执行 `sql/rollback_20261227_activity_status_comment.sql` 并将 `sql/create_table.sql` 注释改回「5-已取消」；数据零变更无需回滚。
- 临时校验脚本（系统 `%TEMP%\sql_unify_verify.py`）已删除，仓库无多余临时文件。
