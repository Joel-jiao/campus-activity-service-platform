# 建表脚本与现库结构对齐 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-align-21-40-03 |
| 日期 | 2026-12-27 |
| 依据 | 用户指令：`sql/create_table.sql` sql 更新，参照 [RBAC build](../2026-12-25/RBAC-role-permission-11-53-31-build.md)；AskUserQuestion 确认口径为「脚本对齐当前库」 |
| 类型 | 初始化 SQL 脚本结构对齐（只改仓库文件，不动数据库） |
| 现状 | RBAC build §G-RBAC-8/§1.2 仅同步了脚本侧两处注释（`userRole` 含 `host`、`activity.status` 5 文案「已取消/已下架」），未对现库执行 DDL；经 `information_schema` 逐列/逐索引比对，脚本与 `casp_db` 现库存在 **6 处差异**：`user` 表列顺序（`miniOpenId/unionId/mpOpenId` 在脚本位于 `userRole` 后、现库位于 `userPhone` 后）、`user.userPhone`/`miniOpenId`/`unionId`/`mpOpenId` 4 条列注释不一致、`activity.status` 注释不一致（脚本多「/已下架」） |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 写库安全 | 仅修改仓库文件 `sql/create_table.sql`；**不执行**该脚本、不执行任何 `ALTER/CREATE/DROP/DELETE/TRUNCATE`，不写 `casp_db`，不 `git commit` |
| D-1 | 对齐基准 | 以当前 `casp_db` 的 `information_schema.COLUMNS` / `STATISTICS`（等价 `SHOW CREATE TABLE`）为准，使新环境执行脚本建出的 9 张表与现库列顺序、类型、可空、默认值、注释、索引完全一致 |
| D-2 | 改动范围 | 仅修正：① `user` 表 `studentNo/userName/userCollege/userClass/userPhone` 置于 `userRole` 后、`miniOpenId/unionId/mpOpenId` 置于 `userPhone` 后；② `userPhone`/`miniOpenId`/`unionId`/`mpOpenId` 注释改为现库文本；③ `activity.status` 注释改为现库文本「5-已取消」 |
| D-3 | 不改项 | 不修改脚本头部说明、迁移提示注释、种子数据（`INSERT`）与表引擎/字符集；`sql/demo_data.sql` 等其他脚本不动 |
| D-4 | 口径边界（DV-SQL-01） | `activity.status` 脚本注释随现库对齐为「5-已取消」；`ActivityStatusEnum.CANCELED` 与 RBAC build 中的「已取消/已下架」表述保持不变（本轮不改代码/文档口径，若需统一另立评审） |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-SQL-1 | 脚本解析出的 9 表列定义（顺序/类型/可空/默认/注释）与 `casp_db` 现库比对 **0 差异** |
| G-SQL-2 | 脚本解析出的索引（名称/唯一性/列顺序）与现库比对 **0 差异** |
| G-SQL-3 | 仅 `sql/create_table.sql` 源码改动 + 三件套 + 根 `plan.md` 回写；零 DB 写入、未执行建表脚本、未 commit |

## 3. 验证方式

- 使用临时校验脚本（位于系统 `%TEMP%`，不落仓库）解析 `sql/create_table.sql` 的 `CREATE TABLE` 块，与 `information_schema.COLUMNS` / `STATISTICS` 逐列逐索引比对，输出 `COLUMN_DIFFS=0`、`INDEX_DIFFS=0`。
- `git diff --stat` / `git diff -- sql/create_table.sql` 复核改动范围。

## 4. 回滚

`git checkout -- sql/create_table.sql` 即可恢复脚本；本轮无数据库变更，无需数据回滚。
