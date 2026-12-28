# 新建追加式演示数据脚本 demo_data_v2.sql · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEMO-v2-script-22-14-01 |
| 日期 | 2026-12-27 |
| 依据 | 用户指令：新建演示数据脚本（承接 host 初始账号入 `create_table.sql` 种子、RBAC 四角色、状态 5「已取消/已下架」统一） |
| 类型 | 新增演示数据 SQL 脚本（仅仓库文件，不执行/不写库） |
| 现状 | 旧 [sql/demo_data.sql](file:///d:/Code/campus-activity-service-platform/sql/demo_data.sql) 为 2026-12-25 DEMO 轮产物：需先 TRUNCATE 9 表整库导入，用户 id 1~10 与新版 `create_table.sql` 种子（id 1 admin / id 2 2023010101 / id 3 host）冲突，且 T2026001/T2026002 角色仍为 `user`（未对齐 RBAC `host`）；本机 `casp_db` 当前不存在 |

---

## 1. 方案

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 写库安全 | 仅新增 `sql/demo_data_v2.sql`，不修改旧 `sql/demo_data.sql`；不执行建表/演示脚本、不创建/恢复数据库、不写库、不 commit |
| D-1 | 追加式兼容 | 脚本紧接 `sql/create_table.sql` 直接执行、**无需 TRUNCATE**：复用种子 `user` id=1 `admin` / id=2 `2023010101` 张同学 / id=3 `host` 王老师（T2026001）、种子 `activity_category` 1~4；演示数据使用不冲突的新 id 追加 |
| D-2 | 用户与角色 | 追加 user 7 行（id 4~10）：6 名学生（id 4~9）+ 1 名发起人（id 10 `T2026002` 李强 `userRole='host'`）；合计 10 人 = admin 1 / host 2 / user 7，统一 BCrypt 口令 `12345678` |
| D-3 | 演示内容 | 活动 13 行（id 3~15，状态 0~5 与 A/B/C/D/STUDY_HOURS 全覆盖，发起人 id=3 王老师 / id=10 李强）；报名 34、签到 18、学分 16、评价 10、通知 22、操作日志 15，口径与旧演示数据一致（名额/签到/学分/评价/时间窗全部自洽）；用 1 条 `UPDATE` 逻辑隐藏建表脚本内置示例活动 id 1~2（不物理删除） |
| D-4 | 文案与角色口径 | 状态 5 文案统一「已取消/已下架」；旧演示中 `T2026001` 王芳（host）映射到种子 id=3 `host` 王老师；`T2026002` 李强设为 host；快照姓名 `张明` 对齐种子 id=2 `张同学` |
| D-5 | 不改项 | 不改 `create_table.sql`、旧 `demo_data.sql`、Java/前端代码；纯 SQL 数据脚本（无 DDL/DELETE/TRUNCATE） |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-DEMO2-1 | 脚本静态校验：无 DDL/DELETE/TRUNCATE；表行数 user 7（合计 10）/activity 13/signup 34/checkin 18/credit 16/feedback 10/notification 22/operation_log 15 |
| G-DEMO2-2 | 引用与一致性校验：角色 admin 1/host 2/user 7；活动状态 0~5 与属性 A/B/C/D/STUDY_HOURS 全覆盖；报名快照与用户一致；`currentParticipants` = 有效报名数；签到 = status 3 报名一一对应；学分/评价仅针对已签到；通知 bizId 存在；日志 userId/targetId 存在；时间窗与 Job 兼容（以 2026-12-27 校验） |
| G-DEMO2-3 | 三件套落盘 + 根 `plan.md` 回写；未执行脚本/未写库/未 commit |

## 3. 回滚

删除新增文件 `sql/demo_data_v2.sql` 即可；无数据库变更。
