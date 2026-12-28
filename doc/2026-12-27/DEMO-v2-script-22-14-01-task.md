# 新建追加式演示数据脚本 demo_data_v2.sql · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEMO-v2-script-22-14-01 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./DEMO-v2-script-22-14-01-plan.md)（D-0～D-5） |
| 出口 | G-DEMO2-1～G-DEMO2-3 全部达成；`sql/demo_data_v2.sql` 落盘并通过静态校验；未执行脚本/未写库/未 commit |

---

## T0 基线

- [x] T0.1 读取旧 `sql/demo_data.sql`（10 用户/13 活动/142 行）与 `sql/create_table.sql` 最新种子（id 1/2/3 用户、分类 1~4、示例活动 1~2）。
- [x] T0.2 确定映射：旧 user id → 新 id（2→2 张同学、3→4、4→5、5→6、6→7、7→8、10→9、8→3 host 王老师、9→10 host 李强）；活动 id 1~13 → 3~15；发起人 8→3、9→10。

## T1 生成脚本

- [x] T1.1 编写临时生成脚本（`%TEMP%`），基于旧脚本数据做 id/角色/快照/关联映射，输出 `sql/demo_data_v2.sql`。
- [x] T1.2 头部说明：前置（先执行 `create_table.sql`）、演示账号（admin/host/T2026002 + 7 学生）、数据规模、角色与状态口径。
- [x] T1.3 种子隐藏段：`UPDATE activity SET deleteTime=NOW(), updateTime=NOW() WHERE id IN (1,2) AND deleteTime IS NULL`（逻辑删除）。
- [x] T1.4 9 张表数据块：user 7 / activity 13 / signup 34 / checkin 18 / credit 16 / feedback 10 / notification 22 / operation_log 15。
- [x] T1.5 旧 `demo_data.sql` 与 `create_table.sql` 零改动。

## T2 验证

- [x] T2.1 静态解析 `create_table.sql` 种子 + `demo_data_v2.sql`，校验行数、角色分布、账号唯一、口令哈希 60 字符。
- [x] T2.2 校验引用与口径：活动状态 0~5/属性全覆盖、发起人为 host、报名快照一致、`currentParticipants` 一致、签到↔报名 status=3 一一对应、学分/评价仅已签到、通知 bizId 与日志 userId/targetId 有效。
- [x] T2.3 校验时间窗与 Job 兼容（以 2026-12-27 22:00 为基准）：status=1 startTime 晚于当前、status=2 进行中、status=3 已结束。
- [x] T2.4 校验脚本无 DDL/DELETE/TRUNCATE 关键字。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/当前阶段、§2.1、§2.4、§10、§12。
- [x] T3.3 删除系统临时脚本，确认仓库无多余临时文件。
