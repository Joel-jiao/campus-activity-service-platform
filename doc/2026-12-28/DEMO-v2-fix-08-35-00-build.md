# demo_data_v2.sql operation_log 主键冲突修复 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEMO-v2-fix-08-35-00 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./DEMO-v2-fix-08-35-00-plan.md)（D-0～D-4）· [task](./DEMO-v2-fix-08-35-00-task.md) |
| 入口基线 | `casp_db` 已导入 v2 前 8 张表（user 10 / activity 15 / sign_up 34 / check_in 18 / credit 16 / feedback 10 / notification 22），`operation_log` 仅 3 条运行期登录日志（id 1~3，2026-12-27 22:08~22:10） |
| 出口结论 | **G-FIX-1～G-FIX-4 全部达成**；脚本 `operation_log` 段改为自增无 id 列；备份后补写 15 条演示日志（id 4~18），当前库 `operation_log` 共 18 行；其他 8 表行数不变；未 commit |

---

## 0. 门禁对照（G-FIX-1～G-FIX-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-FIX-1** 备份前置 | ✅ 达成 | `target/demo-v2-fix/backup/casp_db-20261228-083500.sql`；55,246 B；SHA256 `6CFA6935ED095F28B8766B16427EA482E34C3AC92202C99D442C09E08710EF89`；`-- Dump completed on 2026-12-28  8:35:24` |
| **G-FIX-2** 脚本修复 | ✅ 达成 | 静态解析：`operation_log: cols=15 rows=15 bad_rows=0`、`has_id_col: False`；其余 7 段行数不变（user 7 / activity 13 / sign_up 34 / check_in 18 / credit 16 / feedback 10 / notification 22）；`SCRIPT_FIX_OK=True`；无 DDL/DELETE/TRUNCATE 关键字 |
| **G-FIX-3** 补执行与对账 | ✅ 达成 | `source %TEMP%\demo_v2_operation_log.sql` 返回 `apply_rc=0`；`operation_log` 18 行（id 1~3 运行期 + id 4~18 演示 15 条：管理员登录/王老师登录/发布活动 11·12/审核 12·15·14/取消 13/张同学登录+签到 8/王老师发学时 7/管理员发学分 15/导出报名 15/导出学分/李强登录）；其余 8 表行数不变（10/15/34/18/16/10/22） |
| **G-FIX-4** 文档与合规 | ✅ 达成 | 三件套落盘；根 `plan.md` 回写（表头 v3.10.11→**v3.10.12**、当前阶段、§2.1、§2.4、§10、§12）；零 DDL/DELETE/TRUNCATE、未 commit |

---

## 1. 实际改动文件清单与要点

### 1.1 脚本

| 文件 | 改动要点 |
| --- | --- |
| [sql/demo_data_v2.sql](file:///d:/Code/campus-activity-service-platform/sql/demo_data_v2.sql#L230-L253) | ① 第 9 段 `operation_log` 去掉列清单中的 `id` 与 15 行首列显式 id（改为 15 列 × 15 值，由表自增分配），避免与运行期自动写入的登录/操作日志主键冲突；② 段落注释与头部口径说明补充第 6 条：`operation_log` 自增不冲突，其余表固定 id 追加、仅可在刚执行完 `create_table.sql` 的干净库上执行一次 |

未改动：脚本其他 7 张表数据块、`sql/create_table.sql`、旧 `sql/demo_data.sql`、Java/前端代码。

### 1.2 数据库补写（受控）

- 备份：`target/demo-v2-fix/backup/casp_db-20261228-083500.sql`（55,246 B，SHA256 `6CFA6935…EF89`）。
- 补执行：仅将修复后的 `operation_log` INSERT 段（15 行）以 `mysql --login-path=casp casp_db` 执行一次，`apply_rc=0`。
- 结果：`operation_log` 从 3 行 → 18 行（id 1~3 为运行期日志保留，id 4~18 为演示日志）；未执行其他 8 表插入（已成功导入，避免主键冲突）；零 DDL、零 DELETE/TRUNCATE。

### 1.3 文档

| 文件 | 改动要点 |
| --- | --- |
| [doc/2026-12-28/DEMO-v2-fix-08-35-00-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/DEMO-v2-fix-08-35-00-plan.md)（新增） | 根因、D-0～D-4、G-FIX-1～4、回滚 |
| [doc/2026-12-28/DEMO-v2-fix-08-35-00-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/DEMO-v2-fix-08-35-00-task.md)（新增） | T0 基线 / T1 备份与修复 / T2 补执行验证 / T3 回写 |
| [doc/2026-12-28/DEMO-v2-fix-08-35-00-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/DEMO-v2-fix-08-35-00-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.11→**v3.10.12**、当前阶段追加；§2.1 新增行；§2.4 追加终态；§10 新增看板行；§12 新增 v3.10.12 记录 |

---

## 2. 根因与约束

- **根因**：应用运行期会向 `operation_log` 自动写入登录/操作日志（自增 id）。执行 `demo_data_v2.sql` 前已启动后端并登录产生 id 1~3，脚本第 9 段显式写 id=1 触发 `Duplicate entry '1' for key 'operation_log.PRIMARY'`，前 8 张表已提交成功、仅第 9 段失败。
- **使用提示**：新脚本 `operation_log` 段使用自增 id，即使导入前已有运行期日志也不会冲突；其余表仍为固定 id 追加，请仅在刚执行完 `create_table.sql` 的干净库上执行一次。
- **约束**：未删运行期 3 条登录日志；未重跑前 8 表；未执行任何 DDL/DELETE/TRUNCATE；未 commit。
- 临时脚本/临时 SQL（`%TEMP%\fix_demo_v2.py`、`%TEMP%\verify_demo_v2_fix.py`、`%TEMP%\demo_v2_operation_log.sql`）已删除，仓库无多余临时文件。
