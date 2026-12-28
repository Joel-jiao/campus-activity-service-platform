# 建表脚本与现库结构对齐 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-align-21-40-03 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./SQL-align-21-40-03-plan.md)（D-0～D-4）· [task](./SQL-align-21-40-03-task.md) |
| 入口基线 | HEAD `3ec78dc`；`git status --short` 干净；`casp_db` 9 表（MySQL 8.0.46 本机 3306，只读查询） |
| 出口结论 | **G-SQL-1～G-SQL-3 全部达成**；6 处差异全部收敛，`COLUMN_DIFFS=0`、`INDEX_DIFFS=0`；仅改仓库脚本，未执行 DDL/DML、未动数据库、未 commit |

---

## 0. 门禁对照（G-SQL-1～G-SQL-3）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-SQL-1** 列定义 0 差异 | ✅ 达成 | 临时校验脚本解析 `sql/create_table.sql` 9 表 `CREATE TABLE` 块，与 `information_schema.COLUMNS`（`COLUMN_TYPE/IS_NULLABLE/COLUMN_DEFAULT/COLUMN_COMMENT` 及 `ORDINAL_POSITION` 顺序）逐列比对：对齐前 6 差异 → 对齐后 `COLUMN_DIFFS=0` |
| **G-SQL-2** 索引 0 差异 | ✅ 达成 | 同脚本解析 `PRIMARY KEY/UNIQUE KEY/KEY`（名称/唯一性/列顺序），与 `information_schema.STATISTICS` 比对：`INDEX_DIFFS=0` |
| **G-SQL-3** 改动范围与合规 | ✅ 达成 | `git diff --stat` 源码仅 `sql/create_table.sql`（+6/-6）；未执行 `sql/create_table.sql`、无 `ALTER/CREATE/DROP/DELETE/TRUNCATE`、未写库、未 commit；三件套落盘 + 根 `plan.md` 回写（表头版本/当前阶段、§2.1、§2.4、§10、§12） |

---

## 1. 实际改动文件清单与要点

### 1.1 源码 / 脚本

| 文件 | 改动要点 |
| --- | --- |
| [sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql) | ① `user` 表列顺序对齐现库：`studentNo/userName/userCollege/userClass/userPhone` 紧跟 `userRole`，`miniOpenId/unionId/mpOpenId` 移至 `userPhone` 之后；② `user.userPhone` 注释改为 `联系电话(AES-256-GCM 密文 v1:Base64，兼容存量明文，SEC-10)`；③ `user.miniOpenId` 注释改为 `小程序openid(wx.login->code2Session 获取，小程序端登录唯一凭证)`；④ `user.unionId` 注释改为 `微信开放平台unionid(打通小程序/公众号/APP 多端身份，绑定开放平台后可得)`；⑤ `user.mpOpenId` 注释改为 `公众号openid(有服务号且需发模板消息时才用，否则留空)`；⑥ `activity.status` 注释改为 `活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消`（与现库一致） |

未改动：脚本头部说明、迁移提示注释、种子 `INSERT`、表引擎/字符集/索引定义；`sql/` 下其他脚本；任何 Java/前端/配置代码。

### 1.2 文档

| 文件 | 改动要点 |
| --- | --- |
| [doc/2026-12-27/SQL-align-21-40-03-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-align-21-40-03-plan.md)（新增） | 决策 D-0～D-4、门禁 G-SQL-1～3、验证方式与回滚 |
| [doc/2026-12-27/SQL-align-21-40-03-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-align-21-40-03-task.md)（新增） | T0 基线 / T1 对齐 / T2 验证 / T3 文档回写任务清单 |
| [doc/2026-12-27/SQL-align-21-40-03-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-align-21-40-03-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头文档版本 v3.10.7→**v3.10.8**、当前阶段追加完成注记；§2.1 新增「建表脚本与现库结构对齐（SQL-align，v3.10.8）」行；§2.4 追加 SQL-align 终态；§10 进度看板新增行；§12 变更记录新增 v3.10.8 行 |

---

## 2. 对齐前后差异（只读比对输出）

对齐前（`python %TEMP%\sql_align_verify.py`）：

```
[DIFF][Comment] activity.status
  file: 活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消/已下架
  db  : 活动状态：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消
[DIFF][ORDER] user
  file: ['id', ..., 'userRole', 'miniOpenId', 'unionId', 'mpOpenId', 'studentNo', ..., 'userPhone', 'createTime', 'updateTime', 'deleteTime']
  db  : ['id', ..., 'userRole', 'studentNo', ..., 'userPhone', 'miniOpenId', 'unionId', 'mpOpenId', 'createTime', 'updateTime', 'deleteTime']
[DIFF][Comment] user.userPhone / user.miniOpenId / user.unionId / user.mpOpenId
TOTAL_DIFFS=6
```

对齐后（同一脚本复跑）：

```
COLUMN_DIFFS=0
INDEX_DIFFS=0
```

---

## 3. 约束与边界

- **零数据库写入**：仅通过 `mysql --login-path=casp -e "SELECT ..."` 只读查询 `information_schema` 与 `SHOW CREATE TABLE`；未执行 `sql/create_table.sql`，无任何 `ALTER/CREATE/DROP/DELETE/TRUNCATE`。
- **未 commit**：改动保留在工作区。
- **DV-SQL-01（口径边界）**：按用户选择「脚本对齐当前库」，`activity.status` 脚本注释已对齐现库「5-已取消」；`ActivityStatusEnum.CANCELED`（「已取消/已下架」）与 RBAC build 文档表述保持不变，未改代码与历史文档；若后续需库、脚本、代码三处统一为「已取消/已下架」，需另立受控 DDL 评审。
- **非结构说明未改**：脚本尾部「5 个活动分类」与种子口令说明等历史说明性注释不在本轮范围（非列/索引结构差异），保持原样。
- 临时校验脚本位于系统 `%TEMP%`（`sql_align_verify.py`、`sql-align-verify.ps1`），已删除，仓库无临时文件残留。
