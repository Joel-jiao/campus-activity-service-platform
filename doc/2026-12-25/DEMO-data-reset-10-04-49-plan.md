# DEMO 数据重置与演示内容脚本（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEMO-data-reset-10-04-49 |
| 日期 | 2026-12-25 |
| 目标 | 清空 `casp_db` 全部 9 张业务表记录，交付可重复导入的演示数据脚本 `sql/demo_data.sql`（导入后作为当前演示基线） |
| 范围 | 仅本机 dev MySQL `casp_db`（`--login-path=casp`）、新增 `sql/demo_data.sql`、证据 `target/demo-backup/` 与 `target/demo-http/`；不改业务代码、前端、`pom.xml`、`application*.yml`、`sql/create_table.sql`；不 commit |
| 授权前提 | 用户本轮明确指令「清空所有表记录并编写一个演示内容脚本.sql」→ 授权对 9 张表执行 `TRUNCATE`（物理清空、自增归 1）；执行前必须先 `mysqldump` 全库备份 |

## 1. 现状（执行前只读核对）

- MySQL 8.0.46 存活，`casp_db` 含 9 张业务表：`user` / `activity_category` / `activity` / `activity_sign_up` / `activity_check_in` / `student_credit_record` / `notification` / `activity_feedback` / `operation_log`。
- 活跃基线（`deleteTime IS NULL`）：`user=4 / activity=2 / activity_category=9（启用 4 + 停用 5）/ activity_sign_up=0 / activity_check_in=0 / student_credit_record=0 / activity_feedback=0 / notification=428`，`operation_log=304`（只增无逻辑删除）；另存在大量逻辑删除的历史测试夹具行（全表物理存在行数远大于活跃数）。
- 已应用 CORE 受控 DDL：`activity` 含 15 个对齐新列，`student_credit_record` 含 `schoolYear/semester`，`activity_category` 复用为 4 个活动大类；`user.userPhone` 为 `varchar(128)`（SEC-10）。
- 本机 8101 正在运行应用实例（PID 28792，非本轮启动，不擅自终止），可作为数据重置后的 API 冒烟验证入口；定时任务 `ActivityStatusJob`（每分钟）与 `SignUpAbsentJob`（每 5 分钟）会随该实例运行，演示数据时间窗必须与之兼容。

## 2. 方案

### 2.1 清空（本轮一次性执行）

1. `mysqldump --login-path=casp --single-transaction --routines --triggers casp_db` 备份到 `target/demo-backup/casp_db-<yyyyMMdd-HHmmss>.sql`，记录字节数与 SHA256。
2. 记录清空前各表总行数/活跃行数到 `target/demo-http/T-DEMO-01-before.txt`。
3. `SET FOREIGN_KEY_CHECKS=0; TRUNCATE TABLE <9 张表>; SET FOREIGN_KEY_CHECKS=1;`，清空后复核 9 张表均为 0 行且自增归 1（`T-DEMO-02-reset.txt`）。
4. Redis DB2 当前无 `casp:*` 会话键（`DBSIZE=0`），无需清理；不改 DB1。

### 2.2 演示数据脚本 `sql/demo_data.sql`

纯 `INSERT` 脚本（无 DDL / DELETE / TRUNCATE），固定主键，按业务依赖顺序插入，`SET NAMES utf8mb4` + `USE casp_db`：

| 表 | 行数 | 演示内容 |
| --- | --- | --- |
| `user` | 10 | 1 管理员（`admin`）+ 7 学生（`2023010101`～`2023010106`、`2023020101`）+ 2 发起人（`T2026001` 王芳 校团委、`T2026002` 李强 体育学院）；统一 BCrypt 口令 `12345678`（沿用种子哈希）；虚构手机号 `13800000001/101-107/201/202`（SEC-10 存量明文透传兼容） |
| `activity_category` | 4 | CORE 四大活动大类：社会实践活动 / 社团活动 / 素质教育活动 / 劳动教育活动（均启用，id 1～4） |
| `activity` | 13 | 覆盖全部状态：已结束 6（status=3）、进行中 1（status=2）、已通过 3（status=1：OPEN×2 + PREVIEW×1）、待审核 1（status=0）、已驳回 1（status=4）、已取消 1（status=5）；覆盖 A/B/C/D/STUDY_HOURS 与 2025-2026 第二学期、2026-2027 第一学期、2026-2027 第二学期；含 `needAudit=0/1` |
| `activity_sign_up` | 34 | 覆盖状态 0/1/2/3/4/5；`currentParticipants` 严格等于有效报名数（`status IN (0,1,3)`）；已结束活动不保留 status=1（避免会被爽约 Job 流转） |
| `activity_check_in` | 18 | 与报名 status=3 一一对应（signUpId 关联），覆盖扫码/手动/定位/补签与正常/迟到/补签状态 |
| `student_credit_record` | 16 | 仅对已签到学生、按活动 `activityAttr` 发放；`credit` 取活动 `credit`（ABCD）或 `studyHours`（STUDY_HOURS）；`schoolYear/semester` 快照与活动一致；覆盖 A/B/C/D/STUDY_HOURS，含 2026-2027 第一学期 A/B/C/D 完整组合供综测统计演示（张明 2.40 分） |
| `activity_feedback` | 10 | 仅已结束活动且报名为已签到（status=3）的学生，每活动每人一条，评分 4～5 星 |
| `notification` | 22 | 覆盖 system/activity/audit/signUp/checkIn/credit，含已读/未读（`isRead=1` 带 `readTime`） |
| `operation_log` | 15 | LOGIN/CREATE/UPDATE/EXPORT 抽样，`requestParam` 不含口令明文，仅抽样脱敏参数 |

### 2.3 时间窗与 Job 兼容（2026-12-25 基线）

- status=3 的活动 `endTime` 均早于当前时间；status=2 的活动 `endTime` 晚于当前时间（2026-12-31）；status=1 的活动 `startTime` 均晚于当前时间（2027-01 及之后），其中 `signUpStartTime > NOW()` 的仅 1 条（PREVIEW）、其余在报名窗口内（OPEN）。
- 已结束活动不存在 status=1 且无有效签到的报名（`SignUpAbsentJob` 候选为 0）。
- status=0/4/5 不在两个 Job 的扫描范围内。

### 2.4 验证

1. **SQL 对账**（`target/demo-http/T-DEMO-03-verify.txt`）：
   - 9 表行数与预期一致；
   - 名额对账：`activity.currentParticipants` ≠ 有效报名数的活动为 0；
   - 签到对账：报名 status=3 无签到为 0、签到对应报名非 3 为 0、签到总数 = 报名 status=3 数；
   - 学分对账：每条学分类别 = 活动 `activityAttr`、数值 = 活动 `credit`/`studyHours`、学年学期 = 活动快照；已发放活动的已签到人数与学分记录数一致；
   - 评价资格：评价人无有效报名（status 1/3）为 0；
   - 孤儿数据：分类/发起人/活动/用户/签到/通知/日志关联缺失均为 0；
   - 状态时间窗与 Job 候选：`listDueStartIds` / `listDueFinishIds` / `listAbsentCandidateIds` 口径结果为 0。
2. **API 冒烟**（本机 8101 已运行实例，`target/demo-http/T-DEMO-04-smoke.txt`）：管理员与学生登录、分类列表（4 条）、公开活动列表（默认 / 2026-2027 第一学期 / PREVIEW / OPEN）、学生学分汇总、综测统计、通知未读数、活动详情字段；冒烟产生的登录 token 全部 logout，冒烟会新增少量 `operation_log`。
3. **最终基线重置**：冒烟后再次清空 9 表并重新导入 `sql/demo_data.sql`，复核 9 表行数与 SQL 对账全绿（`target/demo-http/T-DEMO-05-final.txt`），确保演示库处于脚本定义的纯净初始状态（operation_log 回到 15 行）。
4. 数据文件/证据不含真实凭据与密钥；脚本内手机号为虚构演示号段。

### 2.5 回滚

- 若需恢复清空前状态：`mysql --login-path=casp casp_db < target/demo-backup/casp_db-<timestamp>.sql`（备份含全部 9 张表结构与数据）。

## 3. 风险与边界

| 风险 | 应对 |
| --- | --- |
| 物理清空不可逆 | 执行前强制 `mysqldump` 全量备份并校验文件大小/SHA256；备份在独立目录 `target/demo-backup/` |
| 8101 运行中实例的定时 Job 改写演示数据 | 演示时间窗与 Job 条件严格兼容；SQL 对账中含 Job 候选为 0 的断言 |
| 冒烟污染最终演示基线 | 冒烟后再次 TRUNCATE + 导入，最终复核并留存 `T-DEMO-05-final.txt` |
| 幂等重跑 | `sql/demo_data.sql` 为纯 INSERT 固定主键，重复执行前需先清空 9 表；脚本头部注明前置与演示账号 |
| 与既有红线冲突 | 既往「零物理删除」红线针对阶段/发布流程；本轮用户显式指令清空表记录，已登记为本轮授权例外，且备份前置 |
