# demo_data_v2.sql operation_log 主键冲突修复 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEMO-v2-fix-08-35-00 |
| 日期 | 2026-12-28 |
| 依据 | 用户执行 `sql/demo_data_v2.sql` 报错：`[23000][1062] Duplicate entry '1' for key 'operation_log.PRIMARY'` |
| 类型 | 演示脚本修复 + 补执行缺失段（受控写库） |
| 根因 | 应用运行期会向 `operation_log` 自动写入登录/操作日志（自增 id）。用户先启动后端并登录后，`operation_log` 已有 id 1~3（2026-12-27 22:08~22:10 的 LOGIN 日志）；随后执行 `demo_data_v2.sql`，前 8 张表插入成功（user 10 / activity 15 / sign_up 34 / check_in 18 / credit 16 / feedback 10 / notification 22），到第 9 段 `INSERT INTO operation_log` 显式写 id=1 时主键冲突中断，15 条演示日志未写入 |
| 目标 | ① 脚本 `operation_log` 段改为不指定 `id`（使用自增），避免与运行期日志冲突；② 备份后把缺失的 15 条演示日志补入当前库；③ 其余 8 表数据与旧脚本保持不动 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 备份前置 | 补写库前 `mysqldump` 全库备份到 `target/demo-v2-fix/backup/`，记录字节数与 SHA256 |
| D-1 | 脚本修复 | `sql/demo_data_v2.sql` 第 9 段 `operation_log` 去掉 `id` 列与各行首列 id（15 列 → 15 值，自增分配）；其余段落不变；头部口径补充说明 |
| D-2 | 补执行范围 | 仅执行修复后的 `operation_log` INSERT（15 行）到当前 `casp_db`；不重跑其他段（其他表已导入完成，重复执行会主键冲突）；零 DDL、零 DELETE/TRUNCATE |
| D-3 | 验证 | 执行后 `operation_log` 共 18 行（运行期 3 + 演示 15），演示日志字段/引用与脚本一致；其余 8 表行数不变；脚本静态解析 15 行 × 15 值 |
| D-4 | 不改项 | 不改 `create_table.sql`、旧 `demo_data.sql`、Java/前端代码；不删除运行期已有日志；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-FIX-1 | 备份成功（文件存在、字节数与 SHA256 记录、`Dump completed`） |
| G-FIX-2 | 脚本 `operation_log` 段无显式 id，15 行 × 15 值；其余段落与修复前一致 |
| G-FIX-3 | 当前库 `operation_log` = 18 行（id 1~3 运行期 + id 4~18 演示 15 条），无冲突；其他 8 表行数不变（10/15/34/18/16/10/22） |
| G-FIX-4 | 三件套落盘 + 根 `plan.md` 回写；未 commit |

## 3. 回滚

补写库仅新增 `operation_log` 15 行，可用备份恢复或按 id 4~18 逻辑清理；脚本改动可 `git diff` 回退。
