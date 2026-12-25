# DEMO 数据重置与演示内容脚本（Task）

> 对应 Plan：[DEMO-data-reset-10-04-49-plan.md](./DEMO-data-reset-10-04-49-plan.md)
> 约束：先备份后清空；`sql/demo_data.sql` 纯 INSERT；不改业务代码/前端/配置；不 commit；证据落 `target/demo-http/`。

## T1 备份与清空前取证

- [ ] T1.1 `mysqldump --login-path=casp --single-transaction --routines --triggers casp_db` → `target/demo-backup/casp_db-<yyyyMMdd-HHmmss>.sql`，记录大小与 SHA256。
- [ ] T1.2 记录清空前 9 表总行数 / 活跃行数与 Redis DB2 键数 → `target/demo-http/T-DEMO-01-before.txt`。

## T2 编写 `sql/demo_data.sql`

- [ ] T2.1 追加头部说明：用途、前置（9 表已清空）、演示账号口令、虚构数据声明、SEC-10 明文透传说明。
- [ ] T2.2 `user` 10 行（1 admin + 7 学生 + 2 发起人；BCrypt `12345678` 哈希沿用种子；虚构手机号）。
- [ ] T2.3 `activity_category` 4 行（CORE 四大类启用）。
- [ ] T2.4 `activity` 13 行（状态 0～5 全覆盖、A/B/C/D/STUDY_HOURS 全覆盖、三个学年学期、needAudit 0/1、时间窗与 Job 兼容）。
- [ ] T2.5 `activity_sign_up` 34 行（状态 0～5、名额与有效报名严格一致、已结束活动无 status=1）。
- [ ] T2.6 `activity_check_in` 18 行（与 status=3 报名一一对应，signUpId 对齐）。
- [ ] T2.7 `student_credit_record` 16 行（已签到学生、类型与额度/学年学期与活动一致）。
- [ ] T2.8 `activity_feedback` 10 行（已结束活动、已签到学生、每人每活动一条）。
- [ ] T2.9 `notification` 22 行（6 种类型、已读/未读混合）。
- [ ] T2.10 `operation_log` 15 行（无口令明文）。
- [ ] T2.11 静态检查：无 DDL/DELETE/TRUNCATE；列数/引号/分号闭合；固定主键无重复。

## T3 清空与首次导入

- [ ] T3.1 `SET FOREIGN_KEY_CHECKS=0; TRUNCATE TABLE` 9 张表后复核全部 0 行 → `T-DEMO-02-reset.txt`。
- [ ] T3.2 `mysql --login-path=casp --default-character-set=utf8mb4 casp_db` 执行 `sql/demo_data.sql`，退出码 0。

## T4 SQL 对账验证

- [ ] T4.1 9 表行数 = 预期（10/4/13/34/18/16/10/22/15）。
- [ ] T4.2 名额对账异常数 = 0。
- [ ] T4.3 签到/报名一致（status=3 无签到 = 0；签到对应报名非 3 = 0）。
- [ ] T4.4 学分类型/额度/学年学期/人数对账异常 = 0。
- [ ] T4.5 评价资格、孤儿数据、状态时间窗、Job 候选（due start/due finish/absent candidate）= 0。
- [ ] T4.6 输出证据 `target/demo-http/T-DEMO-03-verify.txt`。

## T5 API 冒烟（本机 8101 已运行实例）

- [ ] T5.1 管理员 `admin` 与学生 `2023010101` 登录（`12345678`）成功。
- [ ] T5.2 `GET /api/activityCategory/list` 返回 4 条启用大类。
- [ ] T5.3 `POST /api/activity/list/page/vo`：默认、`schoolYear=2026-2027 + semester=第一学期`、`signUpState=PREVIEW`、`signUpState=OPEN` 均 `code=0` 且数量符合预期。
- [ ] T5.4 学生 `GET /api/studentCredit/my/summary`（5 类型、张明 A2/B3/C2.5/D2/学时4）、`POST /api/studentCredit/my/comprehensive/page/vo`（2026-2027 第一学期 2.40）、`GET /api/notification/unread/count`（2 条未读）。
- [ ] T5.5 `GET /api/activity/get/vo?id=2` 返回 25 字段（含活动属性文案/发起单位/学年学期）。
- [ ] T5.6 冒烟账号 logout 释放 token；输出 `target/demo-http/T-DEMO-04-smoke.txt`。

## T6 最终纯净基线

- [ ] T6.1 再次 TRUNCATE 9 表并重新导入 `sql/demo_data.sql`。
- [ ] T6.2 复核 9 表行数、关键对账断言全绿，输出 `target/demo-http/T-DEMO-05-final.txt`。
- [ ] T6.3 复核 Redis DB2 无 `casp:auth:token:*` 残留。

## T7 文档回写

- [ ] T7.1 写 build 文档 `doc/2026-12-25/DEMO-data-reset-10-04-49-build.md`（改动文件、脚本概要、验证结果、偏差）。
- [ ] T7.2 回写根 `plan.md`（表头版本 v3.10.0→v3.10.1、§2.4 终态、§10 看板、§11、§12 变更记录）。
- [ ] T7.3 更新 `当前项目漏洞或缺陷.md` 表头「当前数据基线」为演示基线。
