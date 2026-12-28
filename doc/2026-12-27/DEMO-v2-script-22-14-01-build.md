# 新建追加式演示数据脚本 demo_data_v2.sql · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEMO-v2-script-22-14-01 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./DEMO-v2-script-22-14-01-plan.md)（D-0～D-5）· [task](./DEMO-v2-script-22-14-01-task.md) |
| 入口基线 | 旧 `sql/demo_data.sql`（TRUNCATE 后整库导入口径，T2026001/T2026002 角色为 user）；`sql/create_table.sql` 种子 user id 1/2/3（admin/user/host）、分类 1~4、示例活动 1~2；本机 `casp_db` 当前不存在 |
| 出口结论 | **G-DEMO2-1～G-DEMO2-3 全部达成**；新增 `sql/demo_data_v2.sql`（追加式，紧接 `create_table.sql` 执行）；静态一致性校验 `ERRORS: 0`、`VALIDATION_OK=True`；未执行脚本/未写库/未 commit |

---

## 0. 门禁对照（G-DEMO2-1～G-DEMO2-3）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-DEMO2-1** 脚本规模与合规 | ✅ 达成 | 临时校验脚本解析：`users 10`（种子 3 + 追加 7）、`cats 4`、`acts 13`、`signs 34`、`checks 18`、`credits 16`、`fbs 10`、`notifs 22`、`logs 15`；脚本正文无 `DROP/TRUNCATE/DELETE/ALTER/CREATE` 关键字（仅 `INSERT` + 1 条 `UPDATE` 逻辑删除） |
| **G-DEMO2-2** 引用与口径一致性 | ✅ 达成 | `roles: {'admin': 1, 'user': 7, 'host': 2}`；hosts=`[('3','host','T2026001','王老师'),('10','T2026002','T2026002','李强')]`；活动状态 `{0:1,1:3,2:1,3:6,4:1,5:1}`、属性 `{A:3,B:3,C:4,D:1,STUDY_HOURS:2}`；报名状态 `{0:1,1:3,2:5,3:18,4:6,5:1}`；快照/名额/签到↔报名/学分/评价/通知 bizId/日志 userId+targetId/时间窗（以 2026-12-27 22:00 校验）全部通过：`ERRORS: 0`、`VALIDATION_OK=True` |
| **G-DEMO2-3** 文档与合规 | ✅ 达成 | 三件套落盘；根 `plan.md` 回写（表头 v3.10.10→**v3.10.11**、当前阶段、§2.1、§2.4、§10、§12）；未执行脚本/未建库/未写库/未 commit |

---

## 1. 实际改动文件清单与要点

### 1.1 新增脚本

| 文件 | 改动要点 |
| --- | --- |
| [sql/demo_data_v2.sql](file:///d:/Code/campus-activity-service-platform/sql/demo_data_v2.sql)（新增，未执行） | 追加式演示数据脚本（紧接 `sql/create_table.sql` 执行，无需 TRUNCATE）：① `user` 追加 7 行（id 4~10：6 学生 + id=10 `T2026002` 李强 `host`），复用种子 id 1 `admin` / id 2 `2023010101` 张同学 / id 3 `host` 王老师；② `UPDATE activity` 逻辑隐藏建表脚本示例活动 id 1~2；③ `activity` 13 行（id 3~15，状态 0~5 / A-B-C-D-STUDY_HOURS 全覆盖，发起人 id=3 王老师、id=10 李强）；④ `activity_sign_up` 34 行；⑤ `activity_check_in` 18 行；⑥ `student_credit_record` 16 行；⑦ `activity_feedback` 10 行；⑧ `notification` 22 行；⑨ `operation_log` 15 行；头部说明演示账号、数据规模与口径（状态 5「已取消/已下架」、RBAC 角色） |

未改动：`sql/create_table.sql`、旧 `sql/demo_data.sql`、其他 `sql/*`、Java/前端代码与配置。

### 1.2 文档

| 文件 | 改动要点 |
| --- | --- |
| [doc/2026-12-27/DEMO-v2-script-22-14-01-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/DEMO-v2-script-22-14-01-plan.md)（新增） | D-0～D-5、G-DEMO2-1～3、回滚 |
| [doc/2026-12-27/DEMO-v2-script-22-14-01-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/DEMO-v2-script-22-14-01-task.md)（新增） | T0 基线 / T1 生成 / T2 验证 / T3 回写 |
| [doc/2026-12-27/DEMO-v2-script-22-14-01-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/DEMO-v2-script-22-14-01-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.10→**v3.10.11**、当前阶段追加；§2.1 新增行；§2.4 追加终态；§10 新增看板行；§12 新增 v3.10.11 记录 |

---

## 2. 静态校验输出（临时脚本 `%TEMP%\validate_demo_v2.py`）

```
counts: users 10 cats 4 acts 13 signs 34 checks 18 credits 16 fbs 10 notifs 22 logs 15
roles: {'admin': 1, 'user': 7, 'host': 2}
hosts: [('3', 'host', 'T2026001', '王老师'), ('10', 'T2026002', 'T2026002', '李强')]
activity status: {'0': 1, '1': 3, '2': 1, '3': 6, '4': 1, '5': 1}
activity attr: {'A': 3, 'B': 3, 'C': 4, 'D': 1, 'STUDY_HOURS': 2}
signup status: {'0': 1, '1': 3, '2': 5, '3': 18, '4': 6, '5': 1}
ERRORS: 0
VALIDATION_OK=True
```

校验覆盖项：
1. 脚本无 DDL/DELETE/TRUNCATE；仅 INSERT + 1 条逻辑删除 UPDATE。
2. 用户：id 唯一、账号唯一、角色分布 admin 1 / host 2 / user 7、口令哈希 `$2a$10$` 60 字符、host 含种子 `host` 与 `T2026002`。
3. 活动：id 3~15、状态 0~5 与属性 A/B/C/D/STUDY_HOURS 全覆盖、发起人为 host、审核人存在、时间窗与 Job 兼容（status=1 未开始 / status=2 进行中 / status=3 已结束）。
4. 报名：活动/用户存在且为普通学生、快照与用户表一致、无重复（活动,用户）、`currentParticipants` = 有效报名数（status IN 0,1,3）、审核人存在。
5. 签到：与报名 status=3 一一对应、快照一致。
6. 学分：仅已签到学生、`creditType` 与活动属性一致、数值（credit/studyHours）与学年学期快照一致、无重复。
7. 评价：仅已签到学生、活动为已结束、每活动每人一条、快照一致。
8. 通知：userId 存在、`bizType=activity` 的 bizId 为活动 id、`bizType=signUp` 的 bizId 为报名 id。
9. 操作日志：userId 存在、活动类 targetId 为活动 id、user 类 targetId 为用户 id。

---

## 3. 约束与边界

- **未执行、未写库**：本轮仅生成/校验脚本；本机 `casp_db` 当前不存在，未创建/恢复数据库、未执行 `create_table.sql` 或 `demo_data_v2.sql`、未 commit。
- **与旧脚本关系**：旧 `sql/demo_data.sql` 保留不动（清空后整库导入口径）；新 `sql/demo_data_v2.sql` 为追加式，两者不要在同一库重复执行。
- **使用方式**（供后续建库时执行）：
  1. `mysql --login-path=casp < sql/create_table.sql`
  2. `mysql --login-path=casp casp_db < sql/demo_data_v2.sql`
  演示账号统一口令 `12345678`：管理员 `admin`、发起人 `host` 与 `T2026002`、学生 `2023010101` 及 `2023010102`~`2023010106`、`2023020101`。
- **快照对齐**：种子用户 id=2 姓名为「张同学」，演示数据中其报名/签到/学分/评价/日志快照与通知均同步为「张同学」；旧演示 `王芳`（T2026001）映射为种子 `host` 账号「王老师」。
- 临时脚本（`%TEMP%\gen_demo_v2.py`、`%TEMP%\validate_demo_v2.py`）已删除，仓库无多余临时文件。
