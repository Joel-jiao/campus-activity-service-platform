# demo_data_v2.sql operation_log 主键冲突修复 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEMO-v2-fix-08-35-00 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./DEMO-v2-fix-08-35-00-plan.md)（D-0～D-4） |
| 出口 | G-FIX-1～G-FIX-4 全部达成；脚本修复并补写当前库 15 条演示日志；未 commit |

---

## T0 基线

- [x] T0.1 只读查询当前 `casp_db`：user 10 / activity 15 / sign_up 34 / check_in 18 / credit 16 / feedback 10 / notification 22 / operation_log 3（id 1~3，运行期登录日志）。
- [x] T0.2 确认报错根因：脚本 `operation_log` 段显式写 id=1~15，与运行期自增日志 id 1~3 冲突。

## T1 备份与脚本修复

- [x] T1.1 `mysqldump` 全库备份到 `target/demo-v2-fix/backup/`，记录字节数/SHA256/`Dump completed`。
- [x] T1.2 `sql/demo_data_v2.sql` `operation_log` 段去掉 `id` 列与各行首列 id；头部口径补充自增说明与「仅干净库执行一次」提示。
- [x] T1.3 静态校验：`operation_log` 15 行 × 15 值、列清单无 id；其余段落未变。

## T2 补执行与验证

- [x] T2.1 提取修复后的 `operation_log` INSERT，以 `mysql --login-path=casp casp_db` 执行，rc=0。
- [x] T2.2 复核：`operation_log` 18 行（id 1~3 运行期 + 4~18 演示），演示日志 userId/targetId/时间与脚本一致；其余 8 表行数不变。
- [x] T2.3 确认无 DDL/DELETE/TRUNCATE，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/当前阶段、§2.1、§2.4、§10、§12。
- [x] T3.3 清理临时脚本与临时 SQL 文件，确认仓库无多余临时文件。
