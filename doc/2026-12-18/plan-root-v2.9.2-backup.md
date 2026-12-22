# 校园活动服务平台 · 整体改造计划（根目录总纲）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | v2.9.2（R9 交付与上线 + 门禁 G10 条件达成 + TD-21 真实微信实联关闭补测 + T-DL17 COS 凭据环境变量化补丁；取代 v2.8 及 `doc/2026_12_16/plan.md` v1.0） |
| 更新日期 | 2026-12-18 |
| 工程路径 | `d:\Code\campus-activity-service-platform` |
| 技术基线 | JDK 1.8（Corretto 8u514）· Spring Boot 2.7.2 · MyBatis-Plus 3.5.2 · MySQL 8.0.46（3306/33060，实测存活；历史记录 PID 8016，2026-12-18 实测 mysqld PID 6880）· Redis 5.0.14.1（R6/R7/R8 取证由本机便携实例提供 6379，PID 27000，数据目录 `target/r6-redis-data`，收尾保持运行；应用配置 database 2，R8 收尾 DBSIZE=0）· 应用端口 8101 / context-path `/api`，业务接口 **65 个**（R8 后；`/v2/api-docs` 原始 **67** 键扣 `/api/`、`/api/setMenu` 两非业务键）· 全量测试 **77 个**（76 执行 + 1 skipped；R8 新增 13 = WxMiniAuthServiceTest 12 + LoginTokenManagerTest 1，唯一 skip 为既有 `CosManagerTest`）；R9 后接口/测试基数不变（65/67/77），最终制品 jar 136,031,822 B SHA256 `4efea446…1f443`（含 DV-R9-02 prod DB env fail-fast guard） |；R9 后补丁（T-DL17 COS 凭据环境变量化）重打包 jar 136,032,159 B SHA256 `4EF92DBD…750B98`（覆盖 R9 终版 jar，R8 回滚 jar 保留）
| 当前阶段 | **R9 已完成（G10 条件达成，2026-12-18）** —— R1–R9 全部阶段完成；R9 备份 `target/r9-backup/casp_db-pre-r9-11-32-51.sql`（1,166,863 B，SHA256 `565aa828b29019510ea5cae0baec7ec5e63517647abe10e83dc5c809e1977be0`，Build 第一写动作 11:33:13，9 表 CREATE TABLE + Dump completed），R8 回滚 jar `target/r9-backup/springboot-init-r8.jar`（SHA256 `9b0dd391…478f`）；65/65 业务接口冒烟（pass=64 boundary=1 `/file/upload` COS 未配置）、全量测试 77 个（76 执行 + 1 既有 skip）0 失败 0 错误、`mvn clean package` 与 DV 后重打包均 BUILD SUCCESS、回滚演练接口级 9.14s/9.08s（<60s）与应用级 8.29s（≤300s）；R9 夹具逻辑清理 affected 34/2/3/4/18/7/2/56 后活跃残留 0、物理行保留、保留账号 id=1/2/4/5 未变、notification 426 与 R8 逐行 diff 为空、`operation_log` 441 行（112 原始完整 + 325 R9 追加 + 4 T-DL17 冒烟追加，`/wx/**` 0 行）、Redis db2 0 key、8101 FREE、MySQL/Redis 存活、未 git commit；TD-11/12/16/17 关闭，TD-10 决策保留 ES starter，TD-19/20 评估后保持 OPEN（已接受风险），TD-05 待产品决策，**TD-21 已关闭（2026-12-18 13:53–13:56 分支 A 真实微信联调：真实 code2Session 登录 code=0、同 code 重放 40331、session、bind 合并、logout 40100 + Redis key DEL；手机号 getPhoneNumber 成功路径保留为残余边界）**，G10 为**条件通过**（TD-21 已关闭；剩余外部边界为 COS 未配置上传 50000 与手机号成功路径）；偏差 DV-R9-01～07（含 prod DB env fail-fast 受控修正；DV-R9-07 为 T-DL17 COS env 缺失不 fail-fast） |
| 文档定位 | 全局唯一入口：定义阶段、边界、顺序、执行规程与验收门禁；施工细节下沉到各阶段 plan/task/build 三件套 |

---

## 0. 文档地图与落盘规程

### 0.1 现有文档关系

| 文档 | 角色 | 状态 |
| --- | --- | --- |
| `plan.md`（本文，项目根目录） | **总纲**：阶段、边界、规程、门禁 | 生效 |
| `agent.md`（项目根目录） | 编码规范、禁止事项、高频陷阱 | 生效，每次编码前必读 |
| `doc/2026_12_16/plan-backend.md` | 后端模块级细则（M0–M10、字段、接口、错误码） | 作为 R0–R7 的权威细则 |
| `doc/2026_12_16/plan-wxmini.md` | 微信登录、Redis 缓存、上线验证细则 | 作为 R1/R8 的权威细则 |
| `doc/2026_12_16/task.md` | P0 十八项任务书（已完成） | 归档，仅作追溯 |
| `doc/2026_12_16/task-m0-exec.md` | M0 五阶段执行手册 | 归档 |
| `doc/2026_12_16/build.md` | P0 执行记录与实测证据 | **现状事实源**，冲突时以本文 + 实测为准 |
| `doc/2026_12_16/校园活动平台后端开发计划.md` | 历史对话与文档合并稿 | 冗余，不再维护 |

> 冲突裁决顺序：**本文的阶段边界与门禁 > 专项文档的实现细节 > 归档文档**。

### 0.2 每阶段固定产出（plan → task → build）

每一轮改造固定三步，顺序不可颠倒、不可跳过：

| 步骤 | 产出 | 必含内容 |
| --- | --- | --- |
| **Plan** | `doc/<yyyy-MM-dd>/<主题>-<HH-mm-ss>-plan.md` | 目标、现状核对结论、方案与取舍、改动面、风险、验收口径 |
| **Task** | `doc/<yyyy-MM-dd>/<主题>-<HH-mm-ss>-task.md` | 可勾选任务清单（ID/文件/依赖/门禁）、执行顺序、回滚点、验收命令 |
| **Build** | `doc/<yyyy-MM-dd>/<主题>-<HH-mm-ss>-build.md` | 实际改动文件清单、关键代码要点、实测证据（命令输出/接口响应/SQL 结果）、偏差与未验证项 |

命名规则：同一轮三份文档共用 `<主题>-<HH-mm-ss>` 前缀；日期目录用连字符 `yyyy-MM-dd`，`doc/2026_12_16/` 为历史归档不再新增。

**Build 收尾必做（硬性）**：每轮 build 完成后必须回写本文，否则该轮视为未完成。回写范围固定 5 处：

| 回写位置 | 内容 |
| --- | --- |
| 表头 | 文档版本 +1、当前阶段、技术基线（含 Redis 等中间件实际版本） |
| §2.1 / §2.2 | 新增的已完成项、代码结构盘点（Controller/Service/Mapper/缓存/认证通道） |
| §2.3 | 门禁未闭环项（闭环掉的移出，新发现的补入） |
| §2.4 | 技术债：新登记的追加、已解决的标注完成阶段 |
| §3 / §7 | 路线图状态、进度看板 plan/task/build 状态与门禁结论 |

---

## 1. 目标与硬约束

### 1.1 阶段目标（对应验收门禁）

| 编号 | 目标 | 量化判据 |
| --- | --- | --- |
| G1 | 工程基线可运行、可放行 | 编译 0 错、启动 0 未知列/表、`mvn test` 全绿、9 表可读写 |
| G2 | 双端认证可用 | Web session + 小程序 token 双通道；Redis key 可见且正常过期 |
| G3 | 活动全生命周期可跑通 | 待审→通过→进行→结束 自动流转，越权全部拦截 |
| G4 | 名额强一致 | 50 并发抢 10 名额恰好成功 10；`currentParticipants` 与有效报名数对账差额 0 |
| G5 | 签到可用 | 有效码通过、过期码 40317、未报名 40315、重复 40316 |
| G6 | 学分可发放 | 仅已签到者获分；重复发放"成功 0 / 跳过 N" |
| G7 | 运营闭环 | 关键节点必发通知；活动结束可评价且可覆写 |
| G8 | 可追溯 | 关键写操作落 `operation_log`，参数脱敏，看板数据与库一致 |
| G9 | 小程序接入 | 首次建号、二次不重复、绑定学号成功、登出即删 key |
| G10 | 可交付 | DoD 全绿、接口清单可用、回滚演练 ≤ 5 分钟 |

### 1.2 硬约束（违反即返工）

| 编号 | 约束 |
| --- | --- |
| B1 | 包名 `com.yupi.springbootinit` 不改；分层 `Controller → Service → Mapper` 不推翻 |
| B2 | 表结构以 `sql/create_table.sql` 为准，代码适配库；**不得改表结构**，老库改造只走增量 DDL |
| B3 | 名额一致性只允许单条条件 UPDATE，**禁止**"查-改-写"与 `updateById` 全字段覆盖 |
| B4 | 签到码采用无状态时间片 HMAC，**不引入** Redis 依赖 |
| B5 | 不引入 validation 依赖，沿用 `validXxx` + `ThrowUtils` 手写校验 |
| B6 | `session_key` 只存 Redis（TTL 7200s），**严禁**入库、入日志、出接口 |
| B7 | 依赖白名单：`spring-security-crypto`（已引入）、`wx-java-miniapp-spring-boot-starter`（R8 引入）；其余需评审 |
| B8 | 逻辑删除字段为 `deleteTime`（`@TableLogic(value="null", delval="now()")`），主键统一 `IdType.AUTO`，口令统一 BCrypt |
| B9 | 每个阶段结束必须过门禁，未通过不得进入下一阶段 |

---

## 2. 现状快照（截至 2026-12-18 R8 完成后，实测）

### 2.1 已完成（P0 代码侧，依据 `build.md`）

| 项 | 结果 |
| --- | --- |
| 逻辑删除 | 全局 `deleteTime` + `now()`，实测 SQL 正确，`user` 表端到端验证通过 |
| 主键策略 | 全部 `IdType.AUTO`，新用户 id 为小整数 |
| 用户域对齐 | `user` 17 列与 DDL 一致，DTO/VO 已收敛（无 `userPassword`、无三个 openid 外泄） |
| 口令 | BCrypt（`$2a$`，长 60），保留 MD5 存量密文登录即升级 |
| 死代码 | Post 域 35 文件 + ES 映射 + 4 个测试已删除，检索 0 命中 |
| 插件 | 乐观锁已注册，分页插件置链尾 |
| 序列化 | 日期统一 `yyyy-MM-dd HH:mm:ss`，`Long → String` 保留 |
| 枚举/错误码 | 6 个业务枚举、13 个新错误码、`ActivityConstant` |
| 实体与 Mapper | 9 实体 + 9 Mapper + 2 个 XML（`ActivityMapper.xml` 含名额条件更新 SQL） |
| 数据库 | `casp_db` 9 表；`user=2`、`activity_category=5`、`activity=2`；`admin/123456` 登录成功 |
| Git | `main`：`24a758b`（基线）、`3173ee8`；当前分支 `feature/p0-baseline` |
| R2 分类与活动 | 新增主代码 20 个 + 测试 1 个，修改 `ActivityMapper.java`/`ActivityMapper.xml`（合计 +27 行）；业务接口 15 → 31（新增 16：分类 5 + 活动 11）；**G3-1～G3-6 全部达成**；`mvn test` 8 项全绿（1 skipped 仍为 CosManagerTest）；新增学生 id=4/5 与 R2 测试活动/分类均经接口逻辑清理，`activity_sign_up` 0 行、`notification` 留 6 行；`ActivityStatusJob` 实测 1→2→3 自动流转。详见 [R2 build](doc/2026-12-17/R2-category-and-activity-08-52-31-build.md) |
| R3 报名与并发名额 | 新增主代码 7 个（2 DTO + 2 VO + Service/Impl + Controller）+ 测试 3 个（并发/状态机/Mapper），修改 `ActivityConstant.java`、`ActivityServiceImpl.java`；业务接口 31 → **37**（新增 6：add/cancel/audit/my/list/export）；**G4-1～G4-6 全部达成**：50 线程抢 10 名额恰 10 成功/40×40313、取消与驳回后重报复用同一行 id、全库名额差额 0；`mvn test` **15 方法（14 执行 + 1 skipped）0 失败 0 错误**；T-S00～T-S19 接口/SQL/xlsx/通知取证全过，测试数据全部逻辑删除、残留 0；启用 `increase/decreaseParticipants` 条件 UPDATE（TD-08 关闭），registered 列表改批量 IN 无 N+1。详见 [R3 build](doc/2026-12-17/R3-sign-up-10-21-33-build.md) |
| R4 签到与爽约 | 新增主代码 10 个 Java（签到 DTO×3 `CheckInRequest`/`ManualCheckInRequest`/`CheckInQueryRequest`、VO×2 `CheckInCodeVO`/`CheckInVO`、`manager/CheckInCodeManager` 无状态 HMAC 时间片、`ActivityCheckInService`+`Impl`、`ActivityCheckInController`、`job/SignUpAbsentJob`）+ 新增 [ActivitySignUpMapper.xml](src/main/resources/mapper/ActivitySignUpMapper.xml)（爽约候选扫描 + `casMarkAbsent` 两条自定义 SQL，三表显式 `deleteTime IS NULL`）；修改 `ActivitySignUpService`/`Impl`（新增 `casMarkCheckedIn`/`casRevertCheckedIn`/`listAbsentCandidateIds`/`casMarkAbsent` 4 方法）、`ActivitySignUpMapper.java`、`ActivityConstant`（+6 个 `CHECK_IN_*` 常量）；新增测试 2 个（`CheckInCodeManagerTest` 4 用例、`ActivityCheckInServiceTest` 7 用例）；业务接口 37 → **42**（`/activityCheckIn` 下新增 5：GET `/code`、POST `/do`、`/manual`、`/invalid`、`/list/page/vo`）；**G5 全部达成**：有效码签到、错/过期码 40317、未报名/状态不符 40315、重复签到 40316、越权 40310、非签到时间 40311 全矩阵实测，HMAC 码经 openssl 独立复算逐字符一致，爽约 Job 按 `endTime+30min` 幂等翻转 `1→4`（默认 cron 5 分钟、批量 200、逐 id 隔离）；全量 `mvn test` **26 方法（25 执行 + 1 skipped）0 失败 0 错误**；T-C01～T-C18 接口/SQL/openssl/定时日志取证全过，R4 测试数据全部逻辑删除、Q1–Q4 三表对账为空；修复 **DV-R4-03**（爽约 `1→4` 同事务回补名额，见 §2.3/§2.4）。详见 [R4 build](doc/2026-12-17/R4-check-in-11-57-01-build.md) |
| R5 学生学分 | 新增 **12 个文件**（DTO×2 `CreditGrantRequest`/`CreditQueryRequest`、VO×5 `CreditGrantResultVO`/`CreditTypeSummaryVO`/`CreditSummaryVO`/`CreditVO`/`CreditExcelVO`、`StudentCreditService` + `StudentCreditServiceImpl`、`StudentCreditController`、`StudentCreditRecordMapper.xml`、测试 `StudentCreditServiceTest` 10 用例）+ 修改 **4 个**（`ActivityConstant` 增 `CREDIT_EXPORT_MAX_ROWS=10000`、`ActivityMapper.java`/`ActivityMapper.xml` 增 `selectIdForUpdate` 主键当前读 + X 行锁、`StudentCreditRecordMapper.java` 增 `selectTypeSummary`）；业务接口 42 → **47**（`/studentCredit` 下新增 5：POST `grant`、POST `my/list/page/vo`、GET `my/summary`、POST `list/page/vo`、POST `export`）；**G6-1～G6-10 全部达成**：仅 `activity_sign_up.status=3` 候选发放、全重复返回 `{total:N,success:0,skip:N}` 且有效行 id 集合不变、2 线程并发双发放无重复活跃行、summary 按枚举固定三类型顺序补零且与独立 SQL 逐值一致、权限矩阵 40100/40101/40310 正确、override 3.50 覆盖与中文备注落库、导出 7 列 xlsx；全量 `mvn test` **36 个（35 执行 + 1 skipped）0 失败 0 错误**（R5 新增 10，唯一 skip 为既有 `CosManagerTest`），T-CR00～T-CR18 共 **91 项 HTTP 断言 PASS / 0 FAIL**（Phase A 22 / B 21 / C 35 / Q 13），Q1–Q6 独立对账全过；T-CR18a 五步逻辑清理 affected **4/2/3/2/1**、Q5 六项残留计数全 0、物理行全部保留且 id=4/5 账号未触碰；偏差 **DV-R5-01**（plan「修改 3 个既有文件」计数笔误订正为 **4 个**，纯文档无代码影响）、**DV-R5-02**（用例 10「删后重发再删」同秒二次逻辑删除撞秒级 `deleteTime` 唯一键，测试侧 `Thread.sleep(1100L)` 跨秒适配并改用前后计数相等断言，**产品代码未改**），新增技术债 **TD-19 / TD-20**（见 §2.4）；导出 10001 行超限分支仅做常量断言 + 代码审查、未做 HTTP 全量重放（build §9.3 事先声明的验证边界）。详见 [R5 build](doc/2026-12-17/R5-student-credit-16-59-53-build.md) |
| R6 通知与评价 | 新增 **16 个文件**（通知 DTO×2 + 评价 DTO×2、VO×5、`ActivityFeedbackService` + Impl、`NotificationController` + `ActivityFeedbackController`、`ActivityFeedbackMapper.xml`、测试 `NotificationServiceTest` 9 用例 + `ActivityFeedbackServiceTest` 10 用例）+ 修改 **9 个**既有文件（`NotificationService`/Impl、`NotifyTypeEnum` 追加 checkIn/credit、`ActivityConstant` 追加群发上限 200 与资格状态集 `[1,3]`、`ActivityFeedbackMapper`、`ActivityServiceImpl` 改期通知、`ActivityCheckInServiceImpl` 三触发点、`ActivitySignUpServiceImpl` 爽约通知、`StudentCreditServiceImpl` 学分通知）；业务接口 47 → **57**（`/notification` 6 + `/activityFeedback` 4）；**G7-1～G7-7 全部达成**：通知 6 端点与未读/已读幂等/删除/群发、6 类业务通知（改期/签到/补签/作废/爽约/学分）afterCommit 旁路，评价门槛 40318、资格 40315、参数 40000、越权 40310、40400 全矩阵，重复评价同一 id 覆写且并发单活跃行（活动行锁 + 锁内 `LIMIT 1 FOR UPDATE` 当前读，DV-R6-04），公开列表匿名可访，3/5/5/4 → avg=4.25/total=4/分布 5:2,4:1,3:1 与独立 SQL 一致，删除后 4.50/total=2；全量 `mvn test` **55 个（54 执行 + 1 既有 skip）0 失败 0 错误**（R6 新增 19）；T-CN00～CN11 与 T-CF00～CF09 取证完成；Q1–Q9 全 PASS，Q9 经用户批准执行精确 53 id 恢复后基线 alive=426、总 alive=426、426 行 id/isRead/readTime diff 为空；七步逻辑清理 affected **478/3/1/2/8/3/4** 残留 0、物理行保留（本轮新增 notification 609 物理行 alive=0）；偏差 **DV-R6-01～09**（api-docs v2 勘误、Mapper +3→+2 笔误、CN07/相关测试临时用户、F6 并发当前读修复、测试清理误删 53 条历史通知事故与批准恢复、CN05/CF08 脚本补正、CF00/04/06 断言校正、CF05 Jackson 分数边界、Q9 按 426 基线 id 过滤），TD-19/TD-20 仍开放（R6 复核归 R9）。详见 [R6 build](doc/2026-12-17/R6-notification-feedback-20-38-52-build.md) |
| R7 审计与统计 | 新增 **15 个文件**（主代码 13：`annotation/OperationLog`、`aop/OperationLogAspect`、`OperationTypeEnum`、`OperationLogQueryRequest`、`DashboardOverviewVO`、`TrendVO`、`OperationLogService` + Impl、`DashboardService` + Impl、`OperationLogController`、`DashboardController`、`CheckInInvalidRequest`；测试 2：`OperationLogServiceTest` 5 用例 + `DashboardServiceTest` 4 用例）+ 修改 **16 个**（8 个 Controller 共 **33** 个写/管理方法加 `@OperationLog`，其中 `ActivityCheckInController /invalid` 入参改 `CheckInInvalidRequest`；`ManualCheckInRequest` 追加可选 `reason`；`ActivityCheckInServiceImpl` reason trim/≤255 校验；3 个 Mapper 接口 + 3 个 XML 追加趋势/总览单表聚合 SQL，无 JOIN、显式 `deleteTime IS NULL`）；业务接口 57 → **60**（`/operationLog/list/page`、`/dashboard/overview`、`/dashboard/activity/trend` 均 admin；api-docs 原始 59 → **62** 仅多 3 键）；**G8-1～G8-8 全部达成**：`@Order(1)` 切面成功 status=1/失败 status=0 原样重抛、独立 try-catch 落库、敏感键 `***`/手机号 `138****1234`/requestParam≤4000/errorMsg≤1024、不序列化响应体；T-OL00～T-OL10 取证 166 ASSERT PASS / 0 FAIL（T-OL02 成功矩阵 49 条覆盖全部 33 端点，T-OL03 失败 3 场景，T-OL07 趋势与独立 GROUP BY SQL 逐日一致），Q1–Q6 全 PASS，`operation_log` 终态保留 **92 行**（module 8 模块全覆盖，status 1=83/0=9，无明文口令/token/手机号/堆栈）；TD-18 关闭（manual/invalid 日志含操作人、reason 与前后状态语义，无 reason 兼容、256 字符→40000 且状态不变）；全量 `mvn test` **64 个（63 执行 + 1 既有 skip）0 失败 0 错误**，package 成功、jar 134,152,524 B 冷启动 6.219 s；R7 业务夹具逻辑清理 affected notification 140 / activity 4 / signup 4 / checkin 2 / credit 2 / feedback 0 / category 0 / user 1，残留 0、物理行保留、notification 基线 426 行 diff 为空、保留账号 id=1/2/4/5 未变；偏差 **DV-R7-01～03**（首轮 HTTP 脚本时间窗误配、T-OL04 扫描 SQL null 误报、R6 冻结 SHA 期望值未落盘改等价复核），无 D-0～D-12 口径偏离；TD-19/TD-20 仍开放归 R9。详见 [R7 build](doc/2026-12-18/R7-audit-and-statistics-09-48-54-build.md) |
| R8 小程序接入 | 新增 **16 个文件**（主代码 15：`config/WxMiniProperties`、`config/WxMiniConfig`、`manager/WxMiniSession`、`manager/WxMiniManager`、`WxMiniAuthService` + Impl、`WxMiniAuthController`、DTO×3 `WxMiniLoginRequest`/`WxMiniPhoneRequest`/`WxMiniBindRequest`、VO×5 `WxMiniUserVO`/`WxMiniLoginVO`/`WxMiniSessionVO`/`WxMiniBindVO`/`WxMiniPhoneVO`；测试 1：`WxMiniAuthServiceTest` 12 用例 W-T1～W-T12）+ 修改 **10 个**（`pom.xml` 仅新增 `wx-java-miniapp-spring-boot-starter:4.4.0`；`application.yml` 新增 `wx.miniapp.appid/secret` 环境占位与 `casp.wx.*`；`ErrorCode` 追加 40330–40337；`LoginTokenManager` idx 索引/`revokeByUserId`/`rebind`；`WxSessionCache.updateUserId`；`UserService`/`Impl` 新增 `matchesLoginPassword`、登出清 sess、改密/封禁踢线、`isAdmin(request)` 双通道；`UserMapper.java/.xml` 新增 2 个含已删除行查询；`LoginTokenManagerTest` +1 方法）；业务接口 60 → **65**（`POST /wx/mini/login`、`POST /wx/mini/phone`、`POST /wx/mini/bind`、`GET /wx/mini/session`、`POST /wx/mini/logout`；`/v2/api-docs` 原始 62 → **67** 仅多 5 键）；**G9-1～G9-8 全部达成**：首次建号（T-WX02 userId=1466）、二次不重复与并发（10 并发同 code 1 成功/9×40331；20 并发同 openid 活跃行 1/重复组 0）、绑定归并（占位 1480→学生 1479，openid/unionId 迁移、Redis auth/sess/idx 迁目标）、重复绑定 40336、错误密码 5 次/600s 限流 40337（第 6 次正确仍限流）、登出三 key EXISTS=0 且旧 token 40100、开关关闭 5 端点全 40330、`session_key` 仅存 Redis（TTL 7200，SQL 列/表 0、响应/日志 0 泄漏）、错误码 40330–40337 矩阵与 40300/40100/40000 全实测；T-WX00～T-WX11（含 DV-R8-04 修复后新 jar T-WX11 smoke）取证 PASS；全量 `mvn test` **77 个（76 执行 + 1 既有 skip）0 失败 0 错误**（R8 新增 13），package 成功、jar 136,030,416 B 冷启动成功；Q1–Q6 全 PASS，R8 活跃残留 0、物理行 72 保留、notification 426 与 R7 基线逐行一致、Redis db2 0 key、保留账号 id=1/2/4/5 未变；`operation_log` 112 行（R7 92 完整 + 20 追加，`/wx/**` 0 行）；偏差 **DV-R8-01～07**（SDK 实包名 `cn.binarywang.wx.miniapp` 与 API 适配、`rebind` 新增、备份时序在 T6 后、App 日志泄漏 token/code 修复为控制器读 `HttpServletRequest` + DTO `@Getter/@Setter`、`redis-cli --scan` 为空改 `SCAN`+去 CRLF、全量测试产生 240 条通知副作用逻辑清理、T-WX09 改用 R8 学生夹具 id=1479）；TD-14/TD-15 关闭，新增 TD-21（真实微信/stub=false 真机联调，归 R9），TD-19/TD-20 仍开放归 R9。详见 [R8 build](doc/2026-12-18/R8-wxmini-10-48-19-build.md) |
| R9 交付与上线 | 改动 **仅 5 个文件**（`application.yml` prod/test 凭据环境变量化、`CheckInCodeManager` 空白密钥 fail-fast、`WxMiniConfig` prod 防误开 guard + DV-R9-02 DB env fail-fast），无新增接口/文件/依赖/DDL/错误码；**G10 条件达成**：65/65 业务接口冒烟（`T-DL11` pass=64 boundary=1，`/file/upload` 因 COS 占位返回 50000 未伪造成功）、全量 **77 个（76 执行 + 1 skipped）0 失败 0 错误**、`mvn clean package` BUILD SUCCESS（`.r9-preserve` 906/906 SHA 恢复历史证据）、最终 jar 136,031,822 B SHA256 `4efea446…1f443`；并发专项 50 线程抢 10 名额恰 10 成功/40×40313、20 并发同 openid 活跃行 1、重复 grant 全 skip、评价覆写同 id、同 code 重放 40331、logout 旧 token 40100；回滚演练接口级 9.14s/DV 后 9.08s、应用级 8.29s（R8 jar Started + api-docs 67）；prod guard 4 项 fail-fast + 配齐 env 启动成功；Q1–Q7 全 PASS（活跃 user=4/activity=2/category=5/其余 0/notification 426 与 R8 diff 空/`operation_log` 437 = 112+325）；R9 夹具逻辑清理 affected 34/2/3/4/18/7/2/56 残留 0、物理行保留、Redis db2 179→0（逐 key DEL）、凭据临时目录删除复扫 0、8101 FREE、MySQL/Redis 存活、冻结/授权 5 CHANGED/12 SAME；TD-11/12/16/17 关闭、TD-10 决策保留、TD-19/20 评估保持 OPEN 已接受风险、TD-05 待决策、**TD-21 已关闭（真实微信实联，手机号成功路径残余边界）**；偏差 **DV-R9-01～06**（证据重建、prod DB env fail-fast 受控修正、register 空体既有契约、删除前巡检输出异常、上传边界 50000）；**G10 签署为条件通过（TD-21 已关闭，余 COS/手机号边界）**。详见 [R9 build](doc/2026-12-18/R9-delivery-11-24-30-build.md) |

### 2.2 代码结构盘点

| 层 | 现状 | 缺口 |
| --- | --- | --- |
| Controller | **13 个**：`User`（14 个接口）、`File`、`WxMp`、`ActivityCategoryController`（`/activityCategory` 5 接口）、`ActivityController`（`/activity` 11 接口）、`ActivitySignUpController`（`/activitySignUp` 6 接口：add/cancel/audit/my/list/export，export 为 EasyExcel 流式 xlsx）、`ActivityCheckInController`（`/activityCheckIn` 5 接口：GET `code` 取动态签到码、`do` 扫码签到、`manual` 发起人/管理员补签、`invalid` 作废签到、`list/page/vo` 签到名单）、**R5 新增 `StudentCreditController`**（`/studentCredit` 5 接口：POST `grant` 发起人/管理员行级鉴权、POST `my/list/page/vo`、GET `my/summary`、POST `list/page/vo` 与 POST `export` 均 `@AuthCheck(admin)`，导出为 EasyExcel 7 列 xlsx）；**R6 新增 `NotificationController`**（`/notification` 6 接口：POST `list/page/vo`、GET `unread/count`、POST `read`、POST `read/all`、POST `delete`、POST `send` 为 admin 群发）与 **`ActivityFeedbackController`**（`/activityFeedback` 4 接口：POST `add`、POST `my/list/page/vo`、公开 POST `list/page/vo`、POST `delete`）；**R7 新增 `OperationLogController`**（`POST /operationLog/list/page`，admin 日志分页查询，返回 `Page<OperationLog>`，不提供增改删）与 **`DashboardController`**（`GET /dashboard/overview`、`GET /dashboard/activity/trend?days=`，均 admin）；**R8 新增 `WxMiniAuthController`**（`/wx/mini` 5 接口：POST `login`、POST `phone`、POST `bind`、GET `session`、POST `logout`；`/wx/**` 不埋 `@OperationLog`；需 token 接口从 `HttpServletRequest` 读取 `X-Login-Token`，DV-R8-04）；业务接口合计 **65 个**（`/v2/api-docs` 原始 **67** 键扣 `/api/`、`/api/setMenu` 两非业务键；R6 实测 `/v3/api-docs` 为 404，取数统一用 Swagger 2.0 `/v2/api-docs`） | — |
| Service | **11 个接口 + 11 实现**：`UserService`（含重置口令、封禁）、`ActivityCategoryService`、`ActivityService`、`NotificationService`（统一通知入口：既有 send/sendBatch + R6 追加 sendAfterCommit/sendBatchAfterCommit 旁路与本人分页/未读/幂等单读/全读/逻辑删除/admin 群发 6 方法）、`ActivitySignUpService`（报名状态机/名额/复用/分页/导出装配/afterCommit 通知；R4 新增 `casMarkCheckedIn`/`casRevertCheckedIn`/`listAbsentCandidateIds`/`casMarkAbsent` 4 个签到/爽约方法）、`ActivityCheckInService`（HMAC 码校验、扫码签到、补签、作废、签到名单 VO 批量装配；签到写库与报名状态 CAS 在同一 `@Transactional`）、**R5 新增 `StudentCreditService` + `StudentCreditServiceImpl`**（`grantCredit` 活动行锁 + 锁内判重 + `DuplicateKeyException` 兜底三层幂等、`listMyCreditVOPage` 强制覆盖本人 userId、`getMySummary` 三类型固定顺序补零与 count 交叉校验、`listAdminCreditVOPage`、`listExportRows` 先 count 拦截 10000 再 LIMIT）；**R6 新增 `ActivityFeedbackService` + `ActivityFeedbackServiceImpl`**（`addFeedback` 资格/门槛校验 + 活动行锁 + 锁内当前读 upsert 与 DuplicateKey 兜底、`listMyFeedbackVOPage` 强制本人、`listFeedbackVOPage` 公开统计五档补零与批量 IN 装配、`deleteFeedback` 本人/admin 鉴权）；**R7 新增 `OperationLogService` + `OperationLogServiceImpl`**（仅 `listOperationLogPage` 条件筛选/白名单排序/分页与 `saveOperationLog` 追加写，无 update/delete 方法；切面落库失败不影响业务）与 **`DashboardService` + `DashboardServiceImpl`**（overview 四条单表标量；trend days 缺省 7/1～30/非法 40000、Asia/Shanghai 日期升序补零合并单表分日聚合）；**R8 新增 `WxMiniAuthService` + `WxMiniAuthServiceImpl`**（login 归一化建号 `unionId → miniOpenId`、code 防重放 SETNX、事务外 code2Session、并发唯一键冲突外循环最多 3 轮新事务重查、getPhone 返回脱敏手机号、bind 限流+占位账号归并、getSession、logout 清会话；`UserService` 追加 `matchesLoginPassword(User, String)` 复用 BCrypt/存量 MD5 升级，`userLogout` 清 sess，`resetPassword`/`updateUserBan(true)` 踢线） | 注解/AOP 覆盖 33 写端点，查询/看板/微信端点不埋点 |
| Mapper | 9 接口 + **5 XML**；R7 追加 3 个单表聚合方法：`ActivityMapper.countDailyCreated`（`activity` 有效行按 `DATE_FORMAT(createTime,'%Y-%m-%d')` 分组）、`ActivitySignUpMapper.countDailyEffective`（有效报名 `status IN (0,1,3)` 分组）、`StudentCreditRecordMapper.selectTotalCredit`（`CAST(IFNULL(SUM(credit),0) AS DECIMAL(10,2))`），对应 3 个 XML 片段均显式 `deleteTime IS NULL`、`#{}`、无 JOIN；`ActivityMapper` 含 `increaseParticipants`/`decreaseParticipants`（条件 UPDATE，`status=1` 与 `max=0` 不限兼容）与 `recountParticipants`（有效报名口径 `status IN (0,1,3)`），R3 起由报名域全部启用（`ActivityMapperTest` + 50 并发验证）；R4 新增 `ActivitySignUpMapper.xml`（`listAbsentCandidateIds` 爽约候选扫描与 `casMarkAbsent` 内置 `NOT EXISTS` 的 `1→4` 条件 UPDATE，三表显式 `deleteTime IS NULL`），签到 `1→3`/`3→1` CAS 走 MP `UpdateWrapper`；**R5 新增 `StudentCreditRecordMapper.xml`** 的 `selectTypeSummary`（单表 `GROUP BY creditType`，camelCase 别名、显式 `deleteTime IS NULL`），`StudentCreditRecordMapper.java` 同步加方法；`ActivityMapper.java`/`ActivityMapper.xml` R5 追加 `selectIdForUpdate`（显式 `SELECT id, organizerId, credit ... WHERE id=? AND deleteTime IS NULL FOR UPDATE`，禁 `SELECT *`，仅 grant 事务内调用）；**R6 新增 `ActivityFeedbackMapper.xml`**（`selectScoreStat` 标量 `IFNULL(ROUND(AVG(score),2),0)` / `selectScoreDistribution` `GROUP BY score`，显式 `deleteTime IS NULL`、仅 `#{}`、无 JOIN），`ActivityFeedbackMapper.java` 追加对应 2 方法；**R8 在 `UserMapper.java`/`UserMapper.xml` 各新增 2 个查询** `selectByMiniOpenIdIncludingDeleted`/`selectByUnionIdIncludingDeleted`（显式列、无 JOIN、故意不带 `deleteTime IS NULL` 以识别注销账号） | 其余 Mapper 无自定义 SQL |
| 实体 | 9 个，字段与 DDL 逐列同名 | 无 |
| DTO/VO | 用户域（含 `ResetPasswordRequest`、`UserBanRequest`）+ 文件上传；**R7 新增** `OperationLogQueryRequest`（继承 `PageRequest`，手写 `valid`）、`DashboardOverviewVO`、`TrendVO`、`CheckInInvalidRequest`（`extends IdRequest`，可选 `reason`）；`ManualCheckInRequest` 追加可选 `reason`；公共 `IdRequest`/`AuditRequest`；分类 DTO×3、活动 DTO×3、VO×3（Category/Activity/Statistics）；R3 新增报名 DTO×2（`SignUpAddRequest` 仅 activityId/remark、`SignUpQueryRequest` 无 userId）、VO×2（`SignUpVO` 15+6 字段、`SignUpExcelVO` 固定 10 列）；**R4 新增签到 DTO×3**（`CheckInRequest` 活动+签到码+定位、`ManualCheckInRequest` 补签、`CheckInQueryRequest` 名单分页）、**VO×2**（`CheckInCodeVO` 签到码/过期时间/时间片、`CheckInVO` 签到记录 + 学生与活动快照）；**R5 新增学分 DTO×2**（`CreditGrantRequest` 活动+类型+备注+覆盖学分、`CreditQueryRequest` 继承 `PageRequest` 的六筛选字段）、**VO×5**（`CreditGrantResultVO` 三计数、`CreditTypeSummaryVO` 单类型汇总兼 XML resultType、`CreditSummaryVO` 总汇总、`CreditVO` 明细 + 类型中文 + 活动标题、`CreditExcelVO` 固定 7 列导出） ；**R6 新增通知 DTO×2**（`NotificationQueryRequest` 刻意无 userId、`NotificationSendRequest`）、**评价 DTO×2**（`FeedbackAddRequest`、`FeedbackQueryRequest`）、**VO×5**（`NotificationVO` 11 字段 + notifyTypeText、`FeedbackVO` + imageList/activityTitle、`FeedbackPageVO` 手工分页 + avgScore/totalCount/scoreDistribution、`FeedbackScoreDistVO`、`FeedbackScoreStatVO`）；**R8 新增微信域 DTO×3**（`WxMiniLoginRequest`/`WxMiniPhoneRequest`/`WxMiniBindRequest`，均无含 code/口令的 `toString`）与 **VO×5**（`WxMiniUserVO` 5 字段、`WxMiniLoginVO`、`WxMiniSessionVO`、`WxMiniBindVO`、`WxMiniPhoneVO`） | —（R7 已补齐审计/看板 DTO/VO；R8 微信域 DTO/VO 已齐） |
| 枚举 | **9 个**（6 业务：`ActivityStatusEnum`、`SignUpStatusEnum`、`CheckInStatusEnum`、`CheckInTypeEnum`、`CreditTypeEnum`、`NotifyTypeEnum`；+ 文件 + 角色）；R4 首次引用 `CheckInStatusEnum`（1 正常/2 迟到/3 补签/4 无效）与 `CheckInTypeEnum`（1 扫码/2 手动/3 定位/4 补签）；此前已引用 `ActivityStatusEnum`、`NotifyTypeEnum`（audit/activity/signUp 通知）、`SignUpStatusEnum`（0/1/2/3/4/5 与 statusText）；**R5 首次正式引用 P0 既有 `CreditTypeEnum`**（声明顺序 `second_class` 第二课堂 / `comprehensive` 综测 / `volunteer` 志愿时长，summary 固定按此顺序返回并补零；志愿时长为小时口径）；**R6 在 `NotifyTypeEnum` 追加 `CHECK_IN("签到通知","checkIn")` 与 `CREDIT("学分通知","credit")`**（既有 system/activity/audit/signUp 不动；不新增 feedback 类型，评价不触发通知）；通知 `bizType` 统一 `activity`、`bizId=activityId`；**R7 新增 `OperationTypeEnum`**（`CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT` + 严格 `fromValue`），供日志查询校验与埋点口径共用 | 其余枚举后续阶段引用 |
| 认证 | **双通道**：`X-Login-Token` → Redis 优先，`HttpSession` 兜底；`UserContext` 请求结束强制清理；**R8** `UserServiceImpl.isAdmin(HttpServletRequest)` 改为 `isAdmin(getLoginUserPermitNull(request))` 双通道兼容（TD-15 关闭，W-T11 实测 token 用户判定为管理员）；`LoginTokenManager` 增加 `casp:wx:sess:idx:{userId}` 反向索引与 `revokeByUserId`（改密/封禁立即踢线，TD-14 关闭）、`rebind`（绑定迁移 token）；`userLogout` 同步清理 `casp:wx:sess` | idx 仅记录最新 token，多端并发登录时旧 token 仍按 TTL 失效（TD-14 残余说明，不阻塞 G9） |
| Redis | **已启用**：本地 5.0.14.1，database 2，连接池就绪，`MainApplication` 已移除 exclude，`spring.session.store-type: none`；R5 取证由 PID 5256（`target/r5-redis-data`）提供，R6 取证复用本机便携实例 `C:\Users\joel\redis\bin\redis-server.exe`（PID 27000，数据目录定向 `target/r6-redis-data`），R7/R8 继续复用，`PING→PONG`，R8 收尾 db2 `DBSIZE=0` 且按 D-12 保持运行（机器重启后需手动启动该便携实例） | 生产需设密码并限内网（TD-16） |
| 缓存 Key | `casp:auth:token:{token}`（TTL 604800）、`casp:wx:sess:{token}`（TTL 7200，JSON 5 字段 `userId/openId/unionId/sessionKey/loginTime`）、`casp:wx:sess:idx:{userId}`（TTL 604800，仅最新 token）、`casp:wx:code:{code}`（TTL 300，防重放）、`casp:wx:bind:{userId}`（TTL 600，绑定失败计数/限流）；R8 收尾 db2 DBSIZE=0 | —（TD-14 已关闭） |
| 微信 | **R8** 引入 `wx-java-miniapp-spring-boot-starter:4.4.0`（`WxMiniConfig` 自建 `WxMaService`，`wx.miniapp.appid/secret` 环境占位、不打印 secret；`WxMiniManager` 生产走 SDK `cn.binarywang.wx.miniapp` 的 `code2Session`/`getNewPhoneNoInfo`，测试桩由 `casp.wx.stub-enabled` 控制且默认 false）；`wx-java-mp`（公众号，保留但不接主流程） | 真实微信凭据与真机联调待 R9（TD-21） |
| 文件 | `FileUploadBizEnum` 已扩 3 类 | COS 为占位配置，真机上传未验证 |
| 定时任务 | **2 个**：R2 `job/ActivityStatusJob`（Spring 6 段 cron 默认 `0 * * * * *` 每分钟，条件更新 `1→2`/`2→3`，两段各 `LIMIT 200`、逐 id try-catch 隔离，Job 方法不加 `@Transactional`）；**R4 新增 `job/SignUpAbsentJob`**（cron 可经 `casp.checkin.absent-job-cron` 覆盖，默认 `0 */5 * * * *` 每 5 分钟，`BATCH_LIMIT=200`，先查候选 id 再逐条 CAS `1→4`，CAS 内置 `NOT EXISTS` 有效签到兜底，逐 id try-catch、类与 `scanAndMarkAbsent()` 均无 `@Transactional`） | 多实例重复触发由条件更新保证幂等（RK-07），分布式锁待 R9 评估 |

> **R9 交付改动说明（无新增接口/文件）**：13 Controller / 11 Service / 9 Mapper + 5 XML / 77 测试基数不变；仅 3 份 yml 改为环境变量占位（dev 保留本地 fallback）、`CheckInCodeManager` 构造器空白密钥 fail-fast、`WxMiniConfig` 增加 prod 防误开与 DB env 启动校验（DV-R9-02）；`pom.xml`/冻结文件/`sql/create_table.sql` 未改，无 validation、无新依赖；TD-10 ES starter 保留决策、TD-19/20 评估保持 OPEN（详见 R9 build §9）。

### 2.3 门禁未闭环项

G1（R0 出口）已闭环：V-12 测试全绿、V-11 接口文档逐条核对、V-14 台账齐备、TD-01~TD-04 修复完成。

G2（R1）、G3（R2）已闭环：R1 双通道认证与 Redis token 实测通过；R2 活动全生命周期（建活动为待审 0 → 审核通过 1/驳回 4 → Job 自动 1→2→3 → 取消 5）与越权矩阵（40100/40101/40310/40311/40321）全部实测通过。**R2 无新增未闭环门禁项**；12 条实现偏差（DV-01～DV-12）见 [R2 build](doc/2026-12-17/R2-category-and-activity-08-52-31-build.md) §8，其中仅文案级差异 DV-07 不改码。

G4（R3）已闭环：50 线程抢 10 名额恰成功 10、40 个失败均 40313（无超卖）；取消/驳回后重报走 UPDATE 复用同一行 id（`(activityId,userId,deleteTime)` 唯一键陷阱已验证）；全库 `currentParticipants` 与有效报名 `status IN (0,1,3)` 差额 0、无重复未删行；报名即占名额（needAudit=1 落 status=0 也占，审核通过不动名额，取消/驳回回补）；T-S00～T-S19 覆盖 40314/40313/40312/40311/40310/40315/40400/40000 错误码、导出 xlsx 10 列、registered 批量 IN 与通知 sendBatch。**R3 无新增未闭环门禁项**；11 条实现偏差（DV-R3-01～DV-R3-11，主要为测试夹具窗口修正与计数口径）见 [R3 build](doc/2026-12-17/R3-sign-up-10-21-33-build.md) §8。

G1 唯一流程性遗留 **A9（`casp_db` 全量备份）已闭环（2026-12-17 11:23）**：由用户本人执行 `mysql_config_editor` 建立加密登录路径 `casp`（凭据存于 `%APPDATA%\MySQL\.mylogin.cnf`，全程无明文口令进入命令行 / 仓库 / 明文文件），再以 `mysqldump --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db` 落盘仓库外 `C:\Users\joel\casp-backup\casp_db_20261217_112333.sql`（89,959 字节，SHA256 `f64cb3c70887cf5b1e70041188d469a4b2c8c9dd3713a7881f73b910fe305642`，9 张表 `CREATE TABLE` 与 `Dump completed` 标记齐全）；并完成临时库 `casp_db_a9verify` 恢复演练——9 表 `COUNT(*)` 与源库逐一相等（共 336 物理行：activity 51 / activity_category 10 / activity_check_in 0 / activity_feedback 0 / activity_sign_up 49 / notification 85 / operation_log 0 / student_credit_record 0 / user 141），`CHECKSUM TABLE ... EXTENDED` 9 表全部 MATCH；演练后临时库已 DROP、源库完好。详见 [IS08 build](doc/2026-12-16/IS08-db-config-and-backup-11-45-13-build.md) §7 补记。

G5（R4）已闭环：`/activityCheckIn` 5 个接口（code/do/manual/invalid/list）与爽约 Job 全部实测——有效 HMAC 码（60s 时间片、容忍 ±1 片）签到成功，错码/过期码 **40317**，未报名或 `status≠1` 给 **40315**（status=4 爽约不做 `4→3` 纠正），重复签到 **40316**，非发起人/管理员 **40310**，非签到时间窗 **40311**；正常/迟到/补签/作废（checkin status 1/2/3/4）落库正确，签到写库与报名 `1→3`、作废 `3→1` CAS 在同一事务；爽约 Job 把 `endTime+30min` 后仍 `status=1` 且无有效签到（checkin `status IN (1,2,3)`）者幂等置 **4**，持有效签到、仅持作废签到两类负控正确，第二次执行 affected=0；T-C15 逻辑清理后 Q1–Q4 签到/报名/活动名额三表对账全 Empty、`r4` 前缀残留 0（物理行保留、deleteTime 已置）；全量 **26** 测试 0 失败 0 错误（唯一 skipped 为既有 `CosManagerTest`）。偏差共 4 条，详见 [R4 build](doc/2026-12-17/R4-check-in-11-57-01-build.md) §8/§9：DV-R4-01（`GET /code` 的 activityId 改 `required=false`，缺参进 Service 统一抛 40000，不改全局异常处理）、DV-R4-02（signup×checkin 直接 JOIN 会扇出翻倍，对账改用相关标量子查询）、DV-R4-03（见下，代码修复型）、DV-R4-04（收尾把 3 处爽约宽限误写的「15 分钟」注释订正为 30 分钟，纯注释、无行为与字节码变更）。

> **DV-R4-03 最终裁决（爽约释放名额，覆盖 Task 原禁令 #3/#6 的字面表述）**：取证发现爽约 Job 原实现只做报名 `1→4`、不回补 `currentParticipants`，与 R3 确立的占名额状态集 `status IN (0,1,3)` 冲突（爽约后名额被永久占用，G5 三表对账出现差异行：活动 102 `currentParticipants=2` 而有效报名计数 0）。修复为 [ActivitySignUpServiceImpl.casMarkAbsent](src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) 在 CAS 成功的**单条本地事务**（`@Transactional(rollbackFor = Exception.class)`）内追加一次 `ActivityMapper.decreaseParticipants(activityId)`：CAS 0 行/返回 false 时不动名额（幂等）；名额回补 0 行则抛 `OPERATION_ERROR` 回滚 CAS，由 Job 下一轮重试。**最终名额语义：status=4（爽约）不占名额，爽约 `1→4` 同步释放 1 个名额；爽约学生经 R3 既有重报复用分支（可复用状态集 `{2,4,5}`）`4→1` 时再次占用名额**，名额账实持续一致。该事务只包裹「单条 CAS + 一次回补」，`SignUpAbsentJob` 类与 `scanAndMarkAbsent()` 仍**无** `@Transactional`、逐 id try-catch；签到 `/do`、`/manual`、`/invalid` 与 Controller/Job 仍保持 **0 次名额写**，名额写唯一新增点位于报名域爽约路径，与 R3 取消/驳回回补同范式。

G6（R5）已闭环：`/studentCredit` 5 个接口与全量取证实测——匿名访问 5 端点均 **40100**、学生访问管理端分页与导出均 **40101**（匿名/越权 export 在写流前返回 JSON 错误而非 xlsx）、学生对他人活动 grant 行级 **40310**（发起人本人与 admin 放行，grant 不加 `@AuthCheck(admin)`）；grant 仅取 `activity_sign_up.status=3` 候选（活动 256 候选 2 人；status=1 的 user665 不发放，Q4 `outside_rows=0`），首次 `{totalCount:2,successCount:2,skipCount:0}`、两次重复均 `{2,0,2}` 且有效行 id 集合 `['121','122']` 前后 diff **IDENTICAL**；跨类型 comprehensive + `overrideCredit=3.50` + 中文备注独立落库、再发 `{2,0,2}`，second_class 2.00 两行不受影响；空候选活动返回 `{0,0,0}` 且无学分行；我的分页在构造 wrapper 前强制覆盖 userId（请求体夹带 `userId:5` 被忽略，结果全为本人），summary 固定按枚举顺序返回 second_class 2.00/count1、comprehensive 3.50/count1、volunteer 0/count0 三项补零，与 Q3 独立 SQL `GROUP BY` 逐值一致（user4/user5 均 totalCredit=5.50、totalCount=2，无记录用户三项补零结构完整）；管理端分页/组合筛选/时间窗/`credit ASC` 排序矩阵正确，导出 HTTP 200 + 合法 xlsx（`PK` 魔数、RFC5987 中文文件名、7 个中文表头、2 数据行）；Q1–Q6 共 **13/13 PASS**，T-CR00～T-CR18 合计 **91 项 HTTP 断言 0 FAIL**（A22/B21/C35/Q13），并发双发放由 surefire 用例 6 `concurrent_doubleGrant_serialized_noDuplicate` 证明（单 JVM 双线程经真实连接竞争行锁：有效行恰 N、success 之和=N、skip 之和=N、无死锁/500）；全量 **36 个测试（35 执行 + 1 skipped）0 失败 0 错误**（R5 新增 10，唯一 skip 为既有 `CosManagerTest`）；T-CR18a 五步逻辑清理 affected **4/2/3/2/1**、Q5 六项残留计数全 0、物理行保留，id=4/5 账号 `deleteTime` 始终 NULL。偏差 **DV-R5-01**（plan「修改 3 个既有文件」计数笔误订正为 4，纯文档）与 **DV-R5-02**（用例 10 同秒二次逻辑删除撞秒级唯一键，测试侧 `Thread.sleep(1100L)` 跨秒适配 + 计数相等断言，产品代码未改）；验证边界：导出 10001 行超限分支未做 HTTP 全量重放（常量断言 + 代码审查，build §9.3），并发未做多实例/跨进程压测（关联 TD-19）。

G7（R6）已闭环（2026-12-18）：6 个通知端点 + 4 个评价端点、6 类业务通知（活动改期、签到、补签、作废、爽约、学分发放）全部实测——业务接口 47→**57**（`/v2/api-docs` 原始 59 键）；匿名 40100、非 admin 群发 40101、本人隔离 40310/40400、评价未结束稳定 **40318**、无资格 **40315**（无报名与 status=0/2/4/5）、参数矩阵 40000、重复评价同一 id 覆写且并发单活跃行、公开列表匿名可访且 avg/total/五档分布与独立 SQL 逐值一致（3/5/5/4→4.25/4/5:2,4:1,3:1，删除后 4.50/2）、评价删除权限本人/admin/40310/40400；全量 `mvn test` **55 个（54 执行 + 1 既有 skip）0 失败 0 错误**（R6 新增 Notification 9 + Feedback 10）；Q1–Q9 独立对账全 PASS（Q9 经用户批准执行精确 53 id 恢复，基线 426 全存活、总 alive=426、426 行 id/isRead/readTime diff 为空；本轮新增 609 通知物理行保留且 alive=0）；七步逻辑清理 affected 478/3/1/2/8/3/4、残留 0、无物理删除；冻结文件 10 项 SHA256 全 OK、凭据复扫 0、8101 FREE、MySQL/Redis 存活。偏差 **DV-R6-01～09** 见 [R6 build](doc/2026-12-17/R6-notification-feedback-20-38-52-build.md) §9（命令/文档型 01/02/09、临时用户 03、并发修复 04、测试清理误删 53 行事故与批准恢复 05、取证脚本 06/07、Jackson 分数边界 08）；40319 继续只定义不抛出。无新增未闭环门禁项。

G8（R7）已闭环（2026-12-18）：`@OperationLog` 注解 + `@Order(1)` 切面落地，8 个 Controller / **33 个写与管理端点**全部埋点（静态注解 33、查询/看板端点 0）；成功写操作落 `operation_log`（T-OL02 矩阵 49 条覆盖全部 33 端点），失败写操作 `status=0`、`errorMsg` 非空且错误码不变（T-OL03 3 场景），敏感键 `***`、手机号 `138****1234`、requestParam≤4000、errorMsg≤1024、无响应体/堆栈（T-OL04 全表扫描 0 命中）；日志分页查询仅 admin（匿名 40100/学生 40101）、筛选/分页/排序与独立 SQL 一致、非法参数 40000（T-OL01/T-OL05）；看板 overview 基线与夹具后均与标量 SQL 相等（T-OL06/Q2），trend days=7/1/3/30/回拨后 7/3 与独立 GROUP BY SQL 逐日一致、非法 `0/31/-1/abc` → 40000（T-OL07/Q3）；TD-18 经 `ManualCheckInRequest` + `CheckInInvalidRequest` 可选 `reason`（≤255，零 DDL）关闭，T-OL08 验证操作人/reason/状态语义/无 reason 兼容/256 字符 40000 且状态不变；全量 `mvn test` **64 个（63 执行 + 1 既有 skip）0 失败 0 错误**（R7 新增 OperationLog 5 + Dashboard 4），package 成功、jar 冷启动成功；Q1–Q6 全 PASS，`operation_log` 按 D-8 保留 **92 行**只追加不清理，7 类业务夹具逻辑清理残留 0、物理行保留，notification 426 基线 diff 为空、保留账号未变；冻结文件、凭据清理（8 文件，复扫 0）、8101 FREE、MySQL/Redis 存活均已核实。偏差 DV-R7-01～03 见 [R7 build](doc/2026-12-18/R7-audit-and-statistics-09-48-54-build.md) §9（均为取证过程/证据方式，无 D-0～D-12 口径偏离）。无新增未闭环门禁项。

G9（R8）已闭环（2026-12-18）：`/wx/mini` 5 个接口（login/phone/bind/session/logout）全部实测——业务接口 60→**65**（`/v2/api-docs` 原始 62→**67**，独立 diff 新增恰 5 键、gone=[]）；G9-1 首次建号（T-WX02 userId=1466、`wx_` 账号 role=user、BCrypt 密文、openid 写入、unionId/studentNo/userName NULL）；G9-2 二次不重复与并发（同 openid 两次同 userId 不同 token；同 code 10 并发 1 成功/9×40331；同 openid 20 并发 unique userId=1473、active_rows=1、dup_groups=0）；G9-3 绑定（T-WX05 占位 1480→目标学生 1479，目标写入 openid/unionId、占位 openid/unionId 置 NULL 并逻辑删除、Redis auth/sess/idx 迁目标、`/session` needBind=false、`/user/get/login` 返回目标；T-WX06 第二微信同学生号 40336、错密 5 次/600s 限流计数 1..5 且第 6 次正确仍 40337、无 token 40100）；G9-4 登出即删 key（T-WX08 logout true、sess/auth/idx 三 EXISTS=0、旧 token 40100、重复 logout 40100）；G9-5 错误码与开关矩阵（开关关闭 5 端点全 40330、空/超长 40000、无/错 token 40100、40331 重放、40332/40333/40335/40300 测试与 HTTP 覆盖）；G9-6 `session_key` 隔离（B6：仅 Redis `casp:wx:sess:{token}` 5 字段 TTL 7200、SQL 列/表 0、响应/日志泄漏 0、代码检索仅允许缓存/注释/脱敏键名）；G9-7 Web 回归与 TD-14/15（全量 77/0/0/1，W-T11 改密/封禁踢线、isAdmin token 兼容，T-WX09 `/user/login` 返回 token、token 与 cookie 双方式 `/user/get/login` code=0、登出后 40100；`operation_log` R7 92 行完整、总 112、`/wx/**` 0 行）；G9-8 工程/对账/清理/三件套（T-WX00～T-WX11 取证 PASS 含 DV-R8-04 修复后新 jar smoke；Q1–Q6 全 PASS；R8 活跃残留 0、物理行 72 保留；notification 426 与 R7 基线逐行一致；Redis db2 0 key；凭据扫描 0；8101 FREE；MySQL/Redis 存活；table/task 全部勾选、根 plan 回写 v2.8）。偏差 **DV-R8-01～07** 见 [R8 build](doc/2026-12-18/R8-wxmini-10-48-19-build.md) §9（01 SDK 实包名/API 适配；02 `rebind` 新增；03 备份时序在 T6 测试后、T7/T8 HTTP 写前；04 App 日志泄漏 token/code，控制器改 `HttpServletRequest` 取 header + 登录 DTO `@Getter/@Setter`；05 `redis-cli --scan` 为空改 `SCAN`+去 CRLF；06 全量测试每次 120 条 notification 副作用共 240 行逻辑清理；07 T-WX09 改用 R8 学生夹具 id=1479）。验证边界：G9 仅以 `casp.wx.stub-enabled=true` 桩模式验证，真实微信 `WX_MINI_APPID/WX_MINI_SECRET` 与真机 code2Session/手机号联调未做，登记 **TD-21** 归 R9；R8 无新增未闭环门禁项。

**G10（R9）条件达成（2026-12-18）**：65/65 业务接口冒烟（`T-DL01`～`T-DL10` + `T-DL11` 矩阵 total=65/hit=65/pass=64/boundary=1/fail=0；唯一 boundary `/file/upload` 依赖真实 COS 凭据，合法 multipart 返回系统错误 50000 未伪造成功，DV-R9-05）、并发/幂等/状态机专项（50/10、重复 grant、评价覆写、同 code 重放、同 openid 20 并发、logout，`T-DL12`）、`mvn clean package` 与全量 77 测试 0 失败 0 错误（`target/r9-package.log` / `r9-full-test-dv02.log`）、jar 冷启动 + api-docs 67、接口清单/环境清单/发布回滚手册/签署单（R9 build §12–§16）、回滚演练接口级 9.14s/9.08s 与应用级 8.29s（<60s / ≤300s）、Q1–Q7 全 PASS、零 DDL/零物理删除/未 commit。配置安全：三份 yml 有效明文口令 0，prod 缺 DB env（DV-R9-02 修正后）/缺 `CASP_CHECKIN_SECRET`/开 stub/开 wx 无 appid·secret 均启动 fail-fast，prod 配齐 env 启动成功；TD-11/12/16/17 关闭、TD-10 决策保留 ES starter、TD-19/TD-20 评估后保持 OPEN（已接受风险：单实例+应用层幂等规避，多实例/DDL 专项为触发条件）、TD-05 待产品决策；**TD-21 已关闭（2026-12-18 13:53–13:56 分支 A 真实微信实联：真实 `WX_MINI_APPID`/`WX_MINI_SECRET` 经临时 env 文件注入并已删除、真实 `wx.login` code → login code=0、重放 40331、session、bind 合并、logout 40100、Redis 键 DEL 至 0；临时夹具逻辑删除；残余边界 `/wx/mini/phone` getPhoneNumber 成功路径未联调）**。偏差 **DV-R9-01～06**（01 clean 清空 r9-http 后从同一未写库态重建基线；02 prod 缺 DB env 非启动 fail-fast，在已授权 WxMiniConfig 增 prod DB env guard 并重打包/全量测试/复跑 guard 与回滚演练；03 register 空体既有契约；04 `.r9-preserve` 删除前最后一次 diff 巡检输出异常，以 SHA 清单/文件数复核确认恢复；05 `/file/upload` 边界 50000；06 13:53 本机 Redis 6379 被外部停止已重启恢复并保持存活、手机号成功路径边界）。**G10 结论：条件通过（仓内可验证项全 PASS；TD-21 已关闭，剩余外部边界为 COS 上传 50000 与手机号成功路径，不得宣告无条件全绿）**。详见 [R9 plan](doc/2026-12-18/R9-delivery-11-24-30-plan.md) · [task](doc/2026-12-18/R9-delivery-11-24-30-task.md) · [build](doc/2026-12-18/R9-delivery-11-24-30-build.md)。

> **D-1 最终裁决（错误码 40320 `CREDIT_GRANTED_ERROR` 在 R5「只定义、不抛出」）**：`POST /studentCredit/grant` 永远 HTTP 200 且业务 `code=0`，返回 `CreditGrantResultVO(totalCount, successCount, skipCount)` 并自洽 `totalCount = successCount + skipCount`；全部重复时为 `{totalCount:N, successCount:0, skipCount:N}`，**不抛 40320**。该错误码保留给未来单条发放/学分编辑类端点；R5 可执行错误站点仅使用 40000 / 40100 / 40101 / 40310 / 40400（T-CR03 矩阵与 T-CR18b 扫描核实 `CREDIT_GRANTED_ERROR` 标识符在 R5 文件 0 个可执行引用，字面量 40320 仅存于 Javadoc 说明）。
>
> **D-2 最终裁决（学分发放三层幂等，本阶段最关键契约）**：唯一键 `uk_user_activity_credit(userId, activityId, creditType, deleteTime)` 含可空 `deleteTime`，MySQL 唯一索引中多个 NULL 互不冲突，故库级对**活跃行不去重**（多实例/绕过应用写入缺口登记 **TD-19**，本轮零 DDL）。`grantCredit` 在**同一 `@Transactional(rollbackFor = Exception.class)`** 内严格执行三层：① 首条 `ActivityMapper.selectIdForUpdate`（显式 `SELECT id, organizerId, credit FROM activity WHERE id = ? AND deleteTime IS NULL FOR UPDATE`，禁 `SELECT *`）对活动行加 X 锁，活动不存在/已删除 → 40400；② 锁内查询本活动 + 学分类型的有效记录 userId 集合，内存判重，已存在者计入 skip；③ 逐条 `save` 并 `catch DuplicateKeyException` 兜底计入 skip（不向调用方抛重复）。候选严格为 `activity_sign_up` 中 `activityId=? AND status=3 AND deleteTime IS NULL`，按 userId 以 LinkedHashMap 去重；**不校验活动 status/时间窗**（已结束活动是发放主场景），活动不存在/已删才 40400。并发用例 6 与 Q2（`GROUP BY ... HAVING COUNT(*)>1` → duplicate_groups=0）证明该机制有效。秒级 `deleteTime` 在「同秒 删除→重建→再删除」序列撞唯一键的问题登记 **TD-20**（DV-R5-02 已实测；R5 无学分撤销/删除端点，HTTP 取证每业务键仅一代删除行，不触发该序列）。

> **DV-R6-04 最终裁决（评价并发 upsert 当前读，代码修复型）**：背景：初版 `addFeedback` 虽有活动行锁，但锁内现存评价查询为 RR 普通一致性读，第二事务可能沿用自身 read-view 看不到第一事务刚提交的评价而再次 INSERT，F6 并发用例出现双活跃行。修复：`ActivityFeedbackServiceImpl.addFeedback` 保持 `@Transactional(rollbackFor = Exception.class)`，锁内查询与 `DuplicateKeyException` 重查统一改为 `LIMIT 1 FOR UPDATE` 当前读；仍以 DuplicateKey 兜底并转一次覆写，再失败抛 50002。最终语义：同一 `(activityId,userId)` 活跃评价恒为 1 条（Q4 duplicate_groups=0），重复提交返回同一 id、保留 id/createTime、刷新 score/content/images/快照/updateTime；未结束 40318 与资格 40315 校验顺序在锁前，40319 只定义不抛出。验证范围为单 JVM 双线程 + 单 MySQL 实例；可空 deleteTime 唯一键不在库级去重的结构性风险仍归 TD-19（R9）。

| 编号 | 未闭环项 | 现状 | 归属 |
| --- | --- | --- | --- |
| TD-05 | 登录口令长度校验是否恢复 | R1 未决策、R2/R3 未触碰认证逻辑，登录仍"仅校验非空"，注册要求 ≥8 位 | 待产品决策 |

### 2.4 技术债清单（来自 `build.md` §7/§8 未验证项与遗留风险）

| 编号 | 技术债 | 影响 | 状态 / 处置阶段 |
| --- | --- | --- | --- |
| TD-01 | `LogInterceptor` 打印请求参数，登录会输出明文 `userPassword` | 口令泄露到日志 | **已解决（R0）**：敏感键掩码 |
| TD-02 | `@MapperScan` 在 `MainApplication` 与 `MyBatisPlusConfig` 重复 | 启动 WARN：`Bean already defined` | **已解决（R0）**：启动 0 命中 |
| TD-03 | `GlobalExceptionHandler` 对业务异常打 ERROR 全栈 | 日志噪音、误判故障 | **已解决（R0）**：降为 WARN 不打栈 |
| TD-04 | `CosManagerTest` 长期失败 | 门禁恒红，掩盖真实回归 | **已解决（R0）**：`@Disabled` + 回收条件 |
| TD-05 | 登录口令长度校验被放宽为"仅非空" | 弱口令风险 | **待产品决策**（注册仍要求 ≥8 位） |
| TD-06 | 改造前状态无版本记录 | 无法 `git revert` 回改造前 | 接受，后续一工作包一提交 |
| TD-07 | 库与 `create_table.sql` 存在列顺序差异（`user` openid 三列） | 脚本重跑与现库非严格等价 | 接受，重跑前先备份 |
| TD-08 | 名额条件更新 SQL 已就位但无调用方 | **已解决（R3）**：`increaseParticipants`/`decreaseParticipants` 由 `ActivitySignUpServiceImpl` 在报名占名额（L197）、取消回补（L247）、驳回回补（L326）三处调用；`ActivityMapperTest` 实测 C1 超卖防护 + max=0 不限、C2 decrease 非负 + recount=3；50 线程抢 10 并发用例恰 10 成功/40×40313；全库名额差额 Empty set（G4-1/G4-3） | **已解决（R3）** |
| TD-09 | 逻辑删除仅在 `user` 表实测 | **已解决（R2）**：activity / activity_category 的逻辑删除与 deleteTime 过滤经接口 + SQL 实测（分类引用保护 40321、删除后公开列表不可见、清理后恰好恢复 5 条种子分类）；残余限制：分类唯一键为单列 `categoryCode` 不含 deleteTime，删除后 code 物理行仍占索引不可复用，按 D-1 接受（DV-11） | **已解决（R2）**，D-1 残余限制已接受 |
| TD-10 | ES starter 仍保留 | 无数据源，应用未使用，启动/测试无副作用（77/0/0/1） | **已决策（R9）**：保留 `spring-boot-starter-data-elasticsearch` 不删（删 pom 超出 R9 零业务/零依赖变更授权，且需全量回归）；理由/方案记录于 R9 build §9.2，后续依赖瘦身专项再评估移除 |
| TD-11 | `application-prod.yml` 数据库口令与 `knife4j.basic` 口令明文硬编码 | 凭据泄露风险 | **已解决（R9）**：DB/Redis/ES/knife4j 全部环境变量占位，prod/test DB 与 knife4j 无默认；生效配置无明文口令（唯一遗留 `application.yml` 注释 `# password: 123456` 非生效，记录未越权清理） |
| TD-12 | `application-test.yml` / `prod.yml` 各自重复声明 datasource 全字段 | 配置易再次漂移 | **已解决（R9）**：prod 与 test 使用同一组 `CASP_DB_*`/`REDIS_*`/`CASP_REDIS_DATABASE`/`CASP_ES_*` 占位，消除重复明文；`CASP_CHECKIN_SECRET` 纳入 prod 且空值 fail-fast |
| TD-13 | 全量备份（A9） | **已解决（2026-12-17，R4 开工前补票）**：仓库外全量产物 `C:\Users\joel\casp-backup\casp_db_20261217_112333.sql`（89,959 B，SHA256 `f64cb3c7…305642`，含 9 表结构+数据/触发器/事件/例程位；源库实际无 trigger/event/routine/view）；加密 `--login-path=casp` 无凭据导出；临时库 `casp_db_a9verify` 恢复演练 9 表行数一致 + EXTENDED 校验和全 MATCH，演练库已清理。R2/R3 期间无 DDL/物理 DELETE 的风险窗口已由该恢复点覆盖；后续 R4 爽约 Job 批量 UPDATE 上线后建议再做例行备份 | **已解决（2026-12-17）** |
| TD-14 | 缺 `userId → token` 索引，改密/封禁无法立即踢线 | 旧凭据在 TTL 内仍可用 | **已解决（R8）**：新增 `casp:wx:sess:idx:{userId}`（TTL 604800，`createToken` 写入、`removeToken` 清理匹配 idx）；`LoginTokenManager.revokeByUserId` + `WxSessionCache.remove` 由 `resetPassword`/`updateUserBan(true)` 调用立即踢线，`rebind` 迁移 token 索引，`userLogout` 清 sess；W-T11 实测改密/封禁旧 token 立即 40100。残余说明：idx 仅记录最新 token，多端并发登录的旧 token 仍按 TTL 自然失效 |
| TD-15 | `isAdmin(HttpServletRequest)` 仍只读 session | token 用户调用会判定为非管理员；R2 已规避（统一 `getLoginUser(PermitNull)` + `isAdmin(User)`），债务本身仍开放 | **已解决（R8）**：`UserServiceImpl.isAdmin(HttpServletRequest)` 改为 `isAdmin(getLoginUserPermitNull(request))`，token 与 session 双通道兼容；W-T11 实测 token 用户调用判定为管理员，既有调用方行为不变 |
| TD-16 | 本地 Redis 无密码，生产必须设密码并限内网 | Redis 被外部访问即会话泄露 | **已解决（R9，配置/清单侧）**：prod `redis.password: ${REDIS_PASSWORD:}`、host/port/db 环境变量化；上线检查清单强制生产密码+内网绑定/TLS（R9 build §13/§14），本机便携 Redis 仅本地开发不改 |
| TD-17 | 签到 HMAC 密钥 `casp.checkin.secret` 使用开发默认值 | 开发密钥可离线伪造签到码 | **已解决（R9）**：`application-prod.yml` 新增 `casp.checkin.secret: ${CASP_CHECKIN_SECRET:}`，`CheckInCodeManager` 构造器空白密钥抛 `IllegalStateException("签到码密钥未配置")`（不打印值）；dev 保留 `@Value` 开发默认；prod 缺变量实测启动 fail-fast（`T-DL14-prod-guard-missing-checkin-dv02.log`），且纠偏示例“缺 DB env”已由 DV-R9-02 补齐 prod DB env guard |
| TD-18 | 补签 `/manual` 与作废 `/invalid` 仅落 checkin 行与 `updateTime`，缺少独立的「操作人 + 补签/作废原因」审计列（当前仅签到行 `ipAddress` 与报名/签到时间可追溯） | 事后无法完整回答「谁依据什么补签/作废」，不满足 G8 可追溯 | **已解决（R7）**：统一 `operation_log` 切面承接（module=checkin、记录操作人/可选 reason/前后状态语义，参数脱敏），`ManualCheckInRequest` + `CheckInInvalidRequest` 零 DDL 扩展可选 `reason`（≤255、不落业务表），T-OL08 验收通过（无 reason 兼容、256 字符→40000 且状态不变），R7 build 关闭 |
| TD-19 | 唯一键含可空 `deleteTime`，MySQL 唯一索引对多个 NULL 不去重（学分/评价等表同受约束） | 多实例部署/绕过应用写入/新增入口可能产生重复活跃行；活动行锁仅单实例事务内串行化 | **R9 已评估，保持 OPEN（已接受风险）**：方案 A 生成列唯一索引 / B 非空删除标记 / C 应用层锁幂等（现状）/ D 删除行复活；R9 零 DDL 不改键。规避：生产保持单实例写入口，多实例前必须完成 A/B DDL 专项或分布式锁；触发条件：多实例部署/新增写入端点；R9 实测 Q5 名额差额 0、活跃重复组 0 |
| TD-20 | 秒级 `deleteTime` 进入唯一键，「删除→重建→同秒再删除」撞唯一键（DV-R5-02 已实测） | 未来开放撤销/删除/快速重建或多实例同秒删除时清理事务可能回滚残留 | **R9 已评估，保持 OPEN（已接受风险）**：R9 无撤销/删除端点、夹具与清理均单代逻辑删除未触发；规避：避免同业务键同秒删除重建、监控唯一键冲突；长期与 TD-19 合并做 DDL 专项（毫秒时间戳/生成列/非空删除标记/删除行复活）；触发条件：新增撤销/删除端点或多实例 |
| TD-21 | 微信能力仅 stub 验证；默认真实 SDK 路径无真实 `WX_MINI_APPID`/`WX_MINI_SECRET`，未做真实 code2Session/手机号真机联调 | 真实小程序登录/手机号未端到端验证；stub 误开风险 | **已解决（R9 实联补测 2026-12-18 13:53–13:56，分支 A）**：用户提供真实 `WX_MINI_APPID`/`WX_MINI_SECRET`（仅临时 env 注入、未打印/未落证据，已删除）与真实 `wx.login` code；最终 jar 在 `CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=false` 下实测：真实 code2Session 登录 `code=0`（userId=2065）、同 code 重放 40331、session 通过、bind 合并到临时学生 2066（`needBind=false`）、logout 后旧 token 40100、Redis db2 key 显式 DEL 至 0；临时夹具 2065/2066 逻辑删除，基线恢复（user=4/notification=426/`operation_log`=437=112+325/`/wx` 审计 0）；通用模式复扫 94 文件 0 泄漏。已关闭 TD-21；DDL 期间防误开 guard 保留（prod+stub=true、prod+enabled 无凭据 fail-fast）。残余边界：`/wx/mini/phone` 的 `getPhoneNumber` 成功路径未联调（未提供 code）；另 13:53 发现本机 Redis 6379 被外部停止，已重启恢复并保持存活（DV-R9-06）。证据：`target/r9-http/T-DL16-wx-real.txt` |

---

## 3. 阶段路线图

| 阶段 | 名称 | 对应细则 | 核心交付 | 出口门禁 | 状态 |
| --- | --- | --- | --- | --- | --- |
| **P0/M0** | 基线治理 | `task.md` 全 18 项 | 工程可启动、结构对齐、死代码清零 | G1（代码侧已达成） | **已完成**（门禁待补票） |
| **R0** | 基线收尾与门禁闭环 | 本文 §2.3/§2.4 | 测试全绿、日志脱敏、文档核对、台账 | G1 全绿 | **已完成**（A9 备份 2026-12-17 补做并通过恢复演练，TD-13 关闭） |
| **R1** | 认证与用户 | `plan-backend.md` M1 + `plan-wxmini.md` W2 | Web 登录闭环、Redis 接入、双通道鉴权、token 骨架 | G2 | **已完成**（token TTL 604799 实测） |
| **R2** | 分类与活动 | M2 + M3 | 分类 CRUD、活动 CRUD、审核、状态流转 Job | G3 | **已完成**（2026-12-17，G3-1～G3-6 达成，16 个新接口实测） |
| **R3** | 报名 | M4 | 报名/取消/审核、并发名额、名单导出、对账 | G4 | **已完成**（2026-12-17，G4-1～G4-6 达成，6 个新接口实测） |
| **R4** | 签到 | M5 | HMAC 签到码、扫码签到、补签/作废、爽约 Job | G5 | **已完成**（2026-12-17，G5 达成，5 个新接口 + 爽约 Job 实测，DV-R4-03 名额修复） |
| **R5** | 学分 | M6 | 批量发放、成绩单、汇总、导出 | G6 | **已完成**（2026-12-17，G6 达成，5 个新接口 + 91 项 HTTP 断言；三层幂等 + Q1–Q6 全过；DV-R5-01/02，TD-19/20） |
| **R6** | 通知与评价 | M7 + M8 | 通知统一入口 + 业务接入、评价与平均分 | G7 | **已完成**（2026-12-18，G7 达成，10 个新接口 / 57 业务接口、55 测试 0 失败、Q1–Q9 全 PASS、Q9 批准恢复 53 行后基线 426 全存活；DV-R6-01～09，TD-19/20 仍开放） |
| **R7** | 审计与统计 | M9 | `@OperationLog` 切面、日志查询、看板 | G8 | **已完成**（2026-12-18，G8 达成，3 个新接口 / 60 业务接口、33 端点埋点、`operation_log` 保留 92 行、64 测试 0 失败、Q1–Q6 全 PASS、TD-18 关闭；DV-R7-01～03，TD-19/20 仍开放） |
| **R8** | 小程序接入 | `plan-wxmini.md` W3–W5 | 小程序登录/绑定/手机号/登出、灰度开关 | G9 | **已完成**（2026-12-18，G9 达成，5 个新接口 / 65 业务接口、77 测试 0 失败、Q1–Q6 全 PASS、TD-14/15 关闭、TD-21 新增、DV-R8-01～07；TD-19/20 仍开放） |
| **R9** | 交付与上线 | M10 | 全量冒烟、并发回归、接口清单、回滚演练 | G10 | **已完成（条件通过）**（2026-12-18：65/65 冒烟、77 测试 0 失败、回滚 9.14s/9.08s/8.29s、Q1–Q7 全 PASS；TD-11/12/16/17 关闭、TD-19/20 评估保持 OPEN、**TD-21 已关闭（真实微信实联，手机号成功路径残余边界）**、TD-05 待决策；DV-R9-01～05） |

依赖链：`P0 → R0 → R1 → R2 → R3 → R4 → R5 → R6 → R7 → R8 → R9`

可并行说明：

- R1 的 Redis 接入必须在 R2 之前完成，为后续所有模块提供 token 通道；
- R6 的 `NotificationService` 可提前到 R2 期间落地最小实现，供审核/报名直接调用，避免返工；
- R8 的资质、域名备案、小程序认证属长周期外部依赖，**应在 R0 期间启动申请**；
- R7 的审计切面可在 R2 开始时先落地骨架，后续模块逐步埋点。

---

## 4. 各阶段任务定义

### R0 基线收尾与门禁闭环（已完成）

> 执行记录：`doc/2026-12-16/R0-baseline-closeout-11-31-23-build.md`；A1–A8 通过，A9 备份当时未执行（转 TD-13），**已于 2026-12-17 补做并通过临时库恢复演练、TD-13 关闭**（证据见 [IS08 build](doc/2026-12-16/IS08-db-config-and-backup-11-45-13-build.md) §7 与本文 §2.3）。

| 任务 | 内容 | 出口条件 |
| --- | --- | --- |
| R0-1 | 修复 `CosManagerTest`：补测试资源或按预存缺陷显式禁用并登记 | `mvn test` 全绿 |
| R0-2 | `LogInterceptor` 对 `userPassword` 等字段脱敏 | 日志检索无明文口令 |
| R0-3 | 去掉重复 `@MapperScan`（保留 `MainApplication` 一处） | 启动无 `Bean already defined` WARN |
| R0-4 | `GlobalExceptionHandler` 业务异常降为 WARN 且不打全栈 | 无 ERROR 噪音 |
| R0-5 | knife4j 逐组核对 `/v2/api-docs` 与现有 3 个 Controller 一致 | 分组、路径、参数与代码一致 |
| R0-6 | 补齐问题台账（IS 台账 + P0 十八项状态流转） | 台账可查、状态可追溯 |
| R0-7 | 流程补票：`mysqldump` 全量备份脚本化、建库授权书面化 | 备份文件可恢复 |

**出口 G1**：`mvn clean compile` 0 错、`mvn test` 全绿、启动 0 未知列/表/0 WARN 噪音、文档与代码一致、台账齐备。

### R1 认证与用户（已完成）

> 执行记录：`doc/2026-12-16/R1-auth-and-redis-12-05-36-build.md`；G2 达成。

- 移除 `RedisAutoConfiguration` 排除，接入 `StringRedisTemplate` + JSON 序列化，配置连接池；
- **修正**：`spring-session-data-redis` 在 classpath 会让 Boot 隐式接管 HttpSession，已显式 `spring.session.store-type: none`，Redis 只承载 token 与 `session_key`；
- 双通道鉴权：`X-Login-Token` → Redis 优先，`HttpSession` 兜底，`UserContext` 在 `afterCompletion` 强制清理；Redis 故障时 token 通道返回结构化 50000，session 通道不受影响；
- Web：注册/登录/登出/取当前用户/改资料（字段白名单，禁改角色与账号）；
- 管理端：增改删查、分页（原已有）+ **重置口令 `/user/reset/password`、封禁/解封 `/user/ban`**；
- `WxSessionCache` 骨架：实际 key 为 `casp:wx:sess:{loginToken}`（按 `plan-wxmini.md` §5.3，非 `session:{openId}`），TTL 7200；
- TD-05 未决策，登录仍"仅校验非空"。

**出口 G2**：双通道均可取到当前用户；Redis 中 token key 可见且正常过期；H5 行为与改造前一致。**已达成**（`TTL=604799`、三通道对照实测）。

### R2 分类与活动（已完成）

> 执行记录：[R2-category-and-activity-08-52-31-build.md](doc/2026-12-17/R2-category-and-activity-08-52-31-build.md)；G3-1～G3-6 全部达成（`mvn test` 8 项 / 1 skipped，16 个新接口实测，12 条偏差 DV-01～DV-12 见 build §8）。

- 分类字典 CRUD、`categoryCode` 唯一、`sort` 排序、被引用不可删（40321）；
- 活动 CRUD：`organizerId` 取登录人、`organizerName` 快照、分类有效性与启用校验、时间区间校验、`credit ∈ [0,99.99]`；
- 审核 `0 → 1/4`（写 `auditUserId/auditTime/auditRemark`，驳回理由必填）；
- 列表分流：公开列表强制 `status=1`；我的活动；管理端全量；
- `@Scheduled` 状态流转：`1→2`（`startTime ≤ now`）、`2→3`（`endTime ≤ now`），条件更新幂等；
- 通知最小实现接入（审核结果），为 R3 复用。

**出口 G3**：学生建活动为待审；管理员审核后可变进行/结束；到点自动流转；非发起人编辑 40310。

### R3 报名（并发核心，已完成）

> 执行记录：[R3-sign-up-10-21-33-build.md](doc/2026-12-17/R3-sign-up-10-21-33-build.md)；G4-1～G4-6 全部达成（`mvn test` 15 方法 / 1 skipped，6 个新接口 + T-S00～T-S19 实测，11 条偏差 DV-R3-01～11 见 build §8）。关键裁决：**报名即占名额**（D-1，0 待审也 increase、审核通过不动名额、驳回/取消 decrease）；取消严格仅本人（D-2）；my 强制本人、list/export activityId 必填 + 行级权限（D-3）；导出上限 10000 校验后再写流（D-4）；afterCommit 通知（D-6）。

- 启用 `increaseParticipants` / `decreaseParticipants` 条件更新；
- 报名：状态、时间窗、名额、重复校验，`needAudit` 分支，快照写入，事务 + 唯一键兜底；
- 取消：`status=2` + 名额回补 + 通知；重报复用原记录（`(activityId,userId,deleteTime)` 唯一键陷阱）；
- 报名审核 `0 → 1/5`，驳回回补名额；
- 报名名单分页 + Excel 导出 + 对账接口。

**出口 G4**：50 线程抢 10 名额恰好成功 10；取消后重报不新增行；`currentParticipants` 与有效报名数差额 0。

### R4 签到（已完成）

> 执行记录：[plan](doc/2026-12-17/R4-check-in-11-57-01-plan.md) · [task](doc/2026-12-17/R4-check-in-11-57-01-task.md) · [build](doc/2026-12-17/R4-check-in-11-57-01-build.md)；**G5 全部达成**：全量 `mvn test` 26 方法（25 执行 + 1 skipped，R4 新增 11：签到码 4 + 签到服务 7），`/activityCheckIn` 5 个新接口与 T-C01～T-C18 场景/SQL/openssl/定时日志取证全过，测试数据逻辑清理后三表对账为空。4 条偏差 DV-R4-01～04 见 build §8/§9；**DV-R4-03 爽约名额回补的最终裁决见本文 §2.3**（status=4 不占名额、爽约同事务 decrease 一次），新增技术债 TD-17/TD-18 见 §2.4。

- `CheckInCodeManager`：时间片 HMAC-SHA256（60s 切片，容忍 ±1 片，取 hex 前 6 位，`activityId+slot` 无分隔符拼接），密钥经 `casp.checkin.secret` 配置化（默认开发值，TD-17）；
- 生成签到码 `GET /code`（仅发起人/管理员；activityId 缺参由 Service 统一 40000，DV-R4-01）、扫码签到 `POST /do`（活动进行中 OR 时间窗 + 报名 `status=1` + 重复/复用判定 + 15 分钟迟到判定，写 checkin type=1 并 CAS `1→3`，同事务）；
- 手动补签 `POST /manual`（发起人/管理员，落 checkin type=4/status=3 并 CAS `1→3`）、作废签到 `POST /invalid`（checkin `→4` 并把报名 `3→1` 回退，同事务）；
- `SignUpAbsentJob`：`endTime + 30min`（`ABSENT_DELAY_MINUTES=30`）后仍 `status=1` 且无有效签到者，经候选扫描 + 带 `NOT EXISTS` 的条件 UPDATE 幂等置爽约 4；默认 cron 每 5 分钟、批量 200、逐 id 隔离；DV-R4-03 后成功翻转同事务回补 1 个名额；
- 签到名单分页 `POST /list/page/vo`（发起人/管理员，批量装配学生与活动快照，无 N+1）。

**出口 G5（已达成）**：有效码通过、错/过期码 40317、未报名/状态不符 40315、重复 40316、越权 40310、非签到时间 40311；爽约定时任务生效且二次执行幂等；签到/报名/名额三表对账一致。

### R5 学分（已完成）

> 执行记录：[plan](doc/2026-12-17/R5-student-credit-16-59-53-plan.md) · [task](doc/2026-12-17/R5-student-credit-16-59-53-task.md) · [build](doc/2026-12-17/R5-student-credit-16-59-53-build.md)；**G6-1～G6-10 全部达成**：全量 `mvn test` **36 个（35 执行 + 1 既有 skip，R5 新增 10）0 失败 0 错误**，5 个新接口与 T-CR00～T-CR18 共 **91 项 HTTP 断言全过**（A22/B21/C35/Q13），Q1–Q6 对账 13/13，T-CR18a 五步逻辑清理 affected 4/2/3/2/1、残留 0；DV-R5-01/02 与 TD-19/20 见本文 §2.3/§2.4 及 build §9。

- 批量发放 `POST /studentCredit/grant`：候选严格为 `activity_sign_up.status=3`（按 userId 去重，不校验活动状态/时间），执行 **D-2 三层幂等**（事务内活动行 `SELECT id,organizerId,credit ... FOR UPDATE` → 锁内有效 userId 集合内存判重 → 逐条 save 并 catch `DuplicateKeyException` 计 skip）；永远 HTTP 200 + 业务 `code=0` 返回 `{totalCount,successCount,skipCount}` 且自洽，全重复为 `{N,0,N}`，**40320 只定义不抛出**（D-1）；行级权限：匿名 40100、学生访问他人活动 grant 40310、发起人本人与 admin 放行（grant 不加 `@AuthCheck(admin)`）；
- 学分值：`overrideCredit` 非空时校验 `0 ≤ x ≤ 99.99` 且最多两位小数（拒绝 `2.345`，不静默四舍五入），落库统一 `setScale(2, HALF_UP)`，允许 0.00；为空取锁内 `activity.credit`（null 兜底 ZERO）；remark `trimToNull` 后长度 ≤512，空串归 null；
- 我的成绩单 `POST /studentCredit/my/list/page/vo`：构造 wrapper 前强制 `setUserId(loginUser.getId())`，请求体夹带 userId 一律忽略；pageSize 统一 1–20、排序过白名单 `acquireTime,createTime,credit,id`（默认 acquireTime DESC, id DESC）；`GET /studentCredit/my/summary` 返回独立 `CreditSummaryVO`，`typeList` 固定按 `CreditTypeEnum` 声明顺序返回 3 项、无记录补 0，`totalCredit` 为三项合计（volunteer 为小时口径），并用 `selectCount` 交叉校验 totalCount；
- 管理端 `POST /studentCredit/list/page/vo`（`@AuthCheck(admin)`，userId/activityId/creditType/keyword/时间区间六筛选，批量 IN 装配 `creditTypeText` 与 `activityTitle`，无 N+1）与 `POST /studentCredit/export`（admin；先 count，超过 `CREDIT_EXPORT_MAX_ROWS=10000` 抛 40000，再 `last("LIMIT 10000")`；EasyExcel `CreditExcelVO` 固定 7 列，sheet「学分记录」，文件名 `学分记录-<ts>.xlsx` + ASCII fallback 与 RFC5987 `filename*`；全部校验通过后才写响应流）。

**出口 G6（已达成，2026-12-17）**：仅已签到（signup `status=3`）者获学分，资格外 status=1 用户 0 发放；重复发放「成功 0 / 跳过 N」且有效行 id 集合不变；2 线程并发双发放无重复活跃行（surefire 用例 6 + Q2 duplicate_groups=0）；summary 与独立 SQL `GROUP BY` 逐值一致、三类型固定顺序补零；权限码 40100/40101/40310 与参数/状态码 40000/40400 矩阵实测；导出为合法 7 列 xlsx（T-CR16）；Q1–Q6 全过、清理后 Q5 六项残留 0、物理行保留。已知验证边界：10001 行超限分支未做 HTTP 全量重放（常量断言 + 代码审查，build §9.3）。

### R6 通知与评价（已完成）

> 执行记录：[plan](doc/2026-12-17/R6-notification-feedback-20-38-52-plan.md) · [task](doc/2026-12-17/R6-notification-feedback-20-38-52-task.md) · [build](doc/2026-12-17/R6-notification-feedback-20-38-52-build.md)；**G7-1～G7-7 全部达成（2026-12-18）**：业务接口 47→**57**（通知 6 + 评价 4），全量 `mvn test` **55 个（54 执行 + 1 既有 skip，R6 新增 19）0 失败 0 错误**，T-CN00～CN11 / T-CF00～CF09 取证与 Q1–Q9 全 PASS，七步逻辑清理 affected 478/3/1/2/8/3/4、残留 0；DV-R6-01～09 见 build §9（其中 04 为评价并发当前读修复，05 为测试清理误删 53 条历史通知事故及经用户批准的精确恢复）；40319 只定义不抛出；TD-19/20 仍开放归 R9。

- 通知 6 端点：`POST /notification/list/page/vo`（强制本人，createTime/id 倒序，pageSize≤20）、`GET /notification/unread/count`（Long→JSON 字符串）、`POST /notification/read`（40400→40310，幂等且保留首次 readTime）、`POST /notification/read/all`（无 @RequestBody，返回 affected）、`POST /notification/delete`（本人逻辑删除，重复删 40400）、`POST /notification/send`（admin，@AuthCheck，去重后 1–200、存活用户过滤、返回实际写入数）；
- 统一入口 `NotificationService.send/sendBatch` 保持既有签名，追加 `sendAfterCommit`/`sendBatchAfterCommit`：事务内注册 afterCommit、无事务立即发送，内部 try-catch 吞异常不影响主事务；6 类业务通知：活动改期（有效报名人 status IN (0,1,3)）、扫码签到、补签（发给被补签学生）、作废签到、爽约标记（CAS 名额回补成功后）、学分发放（仅本轮新成功学生）；`NotifyTypeEnum` 追加 `checkIn`/`credit`，不新增 feedback 类型；`bizType="activity"`、`bizId=activityId`；
- 评价：资格 `activity_sign_up.status IN (1,3)`（不强制签到），时间门槛 `activity.status=3 OR activity.endTime<=now`，校验顺序 活动存在 40400 → 未结束 40318 → 无资格 40315；`addFeedback` 事务内活动行 `FOR UPDATE` + 锁内 `LIMIT 1 FOR UPDATE` 当前读 upsert，重复提交返回同一 id 并覆写 score/content/images/快照/updateTime、保留 id/createTime，`DuplicateKeyException` 兜底后仍失败抛 50002，40319 只定义不抛出（DV-R6-04）；score 1–5 整数、content trim 后 ≤1024、images 逗号规范化后 ≤1024（超长 40000 不截断）；公开 `POST /activityFeedback/list/page/vo` 匿名可访、activityId 必填，`FeedbackPageVO` 手工装配 avgScore（ROUND 2）/totalCount/五档 5→1 补零（`ActivityFeedbackMapper.xml` 标量聚合、无 JOIN）；本人分页强制本人，删除本人或 admin、他人 40310、重复删 40400；
- 测试清理教训：`@AfterEach` 通知清理必须同时限定 `bizType="activity"` + 本轮 bizId，防止数值 bizId 与历史 `activitySignUp` 通知碰撞（DV-R6-05）；评价删除→重评沿用 `Thread.sleep(1100L)` 跨秒规避 TD-20。

**出口 G7（已达成，2026-12-18）**：关键节点必发通知（6 类业务触发 + admin 群发）且未读数增减正确；未结束评价稳定 40318；重复提交同一 id 覆写、有效行恒 1 条；公开平均分/分布与独立 SQL 一致；Q1–Q9 全 PASS，历史 426 条通知恢复后全部存活。

### R7 审计与统计（已完成）

> 执行记录：[plan](doc/2026-12-18/R7-audit-and-statistics-09-48-54-plan.md) · [task](doc/2026-12-18/R7-audit-and-statistics-09-48-54-task.md) · [build](doc/2026-12-18/R7-audit-and-statistics-09-48-54-build.md)；**G8-1～G8-8 全部达成（2026-12-18）**：新增 15 文件（主代码 13 + 测试 2）+ 修改 16 文件，业务接口 57→**60**（api-docs 原始 59→**62** 仅多 3 键），全量 `mvn test` **64 个（63 执行 + 1 既有 skip，R7 新增 9）0 失败 0 错误**；T-OL00～T-OL10 断言 166 PASS / 0 FAIL，Q1–Q6 全 PASS，`operation_log` 按 D-8 保留 92 行，业务夹具逻辑清理残留 0；DV-R7-01～03 见 build §9；TD-18 关闭，TD-19/20 仍开放归 R9。

- `@OperationLog` 注解 + `@Order(1)` 环绕切面：成功 status=1、异常 status=0 记录后原样重抛、`finally` 独立 try-catch 落库不影响业务；记录操作人/模块/类型/目标/请求参数（敏感键 `***`、手机号中四位 `****`、≤4000）/IP/耗时/异常摘要（≤1024），不序列化响应体、不存堆栈；33 个写与管理端点（8 个 Controller）全部埋点，查询/只读/上传/wx 不埋点；
- 日志分页查询 `POST /operationLog/list/page`（admin）：`OperationLogQueryRequest` 筛选词与手写 valid 40000 校验、pageSize 1～100、排序白名单 `operationTime/createTime/id/costTime`（非法回落 `operationTime desc,id desc`）、返回 `Page<OperationLog>`，无增改删接口；`operation_log` 无 deleteTime/updateTime、只追加；
- 看板 `GET /dashboard/overview`（有效用户/活动/有效报名 status IN (0,1,3)/学分 SUM 2 位小数 0.00）与 `GET /dashboard/activity/trend?days=`（字符串接收、缺省 7、1～30、非法 40000、Asia/Shanghai 日期升序补零、单表 GROUP BY 无 JOIN、显式 `deleteTime IS NULL`）；
- TD-18：`ManualCheckInRequest` 与 `CheckInInvalidRequest extends IdRequest` 追加可选 `reason`（trim 空归 null、>255 →40000、不落业务表），日志 description 写明补签/作废前后状态语义，无 reason 兼容、Service 签名不变、零 DDL；
- T-OL00～T-OL10 取证与 Q1–Q6 对账完成：overview/trend 与独立 SQL 逐值/逐日一致、脱敏全表扫描 0、notification 426 基线 diff 为空、保留账号未变、冻结文件与凭据清理合规、8101 FREE、MySQL/Redis 存活。

**出口 G8（已达成，2026-12-18）**：任一写操作可查到日志且无明文口令；趋势数据与 `activity.createTime` 分布一致。

### R8 小程序接入（已完成）

> 执行记录：[plan](doc/2026-12-18/R8-wxmini-10-48-19-plan.md) · [task](doc/2026-12-18/R8-wxmini-10-48-19-task.md) · [build](doc/2026-12-18/R8-wxmini-10-48-19-build.md)；**G9-1～G9-8 全部达成（2026-12-18）**：新增 16 文件（主代码 15 + 测试 1 `WxMiniAuthServiceTest` 12 用例）+ 修改 10 文件，业务接口 60→**65**（api-docs 原始 62→**67** 仅多 5 键），全量 `mvn test` **77 个（76 执行 + 1 既有 skip，R8 新增 13）0 失败 0 错误**；T-WX00～T-WX11 取证 PASS，Q1–Q6 全 PASS，R8 活跃残留 0（物理行 72 保留）、notification 426 与基线逐行一致、Redis db2 0 key、`operation_log` 112 行（R7 92 完整 + 20 追加、`/wx/**` 0 行）；DV-R8-01～07 见 build §9；TD-14/TD-15 关闭，新增 TD-21 归 R9，TD-19/20 仍开放归 R9。

- 引入 `wx-java-miniapp-spring-boot-starter:4.4.0`（`WxMiniConfig` 自建 `WxMaService`，`wx.miniapp.appid/secret` 环境占位、不打印 secret），禁止明文入库/入日志/入接口；
- `/wx/mini/login`（code 防重放、事务外 code2Session、归一化建号 `unionId → miniOpenId`、并发冲突 3 轮新事务重查）、`/session`、`/logout`（清 sess+auth）、`/bind`（`casp:wx:bind:{userId}` 5 次/600s 限流、重复绑定 40336、占位 `wx_` 账号归并逻辑删除并迁移 Redis auth/sess/idx）、`/phone`（返回脱敏手机号，新 API `getNewPhoneNoInfo`）；
- 灰度开关 `casp.wx.enabled`（默认 false，关闭时 5 端点全返 40330 降级仅 Web）；测试桩 `casp.wx.stub-enabled` 默认 false（真实微信联调归 R9 / TD-21）；错误码 40330–40337；`session_key` 仅存 Redis TTL 7200（B6）；`/wx/**` 不埋 `@OperationLog`；TD-14（idx 反向索引 + `revokeByUserId` 踢线）、TD-15（`isAdmin(request)` 双通道）关闭。

**出口 G9（已达成，2026-12-18）**：首次建号、二次不重复（含 20 并发同 openid 单活跃行）、绑定学号成功、重复绑定 40336、登出即删 key（sess/auth/idx 三 key 清零且旧 token 40100）。

### R9 交付与上线（已完成，条件通过）

**目标**：M10 验收与交付 + G10 门禁；阶段内不改业务语义、不新增接口/依赖/DDL/错误码，仅完成配置安全改造（凭据环境变量化 + 防误开/fail-fast guard）与全量交付验证。

**实际交付**：仅改 5 文件（3 yml + `CheckInCodeManager` + `WxMiniConfig`）；65/65 业务接口冒烟（`T-DL11` pass=64 boundary=1 `/file/upload`）；全量测试 77（76 执行 + 1 既有 skip）0 失败 0 错误；`mvn clean package` 与 DV 后重打包 BUILD SUCCESS；jar 冷启动 + api-docs 67；接口清单（65 行）/环境配置清单/发布回滚手册/回滚演练/DoD 签署单落于 R9 build §12–§16；回滚接口级 9.14s（DV 后 9.08s）与应用级 8.29s；Q1–Q7 全 PASS（notification 426 diff 空、`operation_log` 437=112+325、活跃残留 0、保留账号未变、Redis db2 0、8101 FREE、MySQL/Redis 存活、未 commit）。

**出口 G10**：**条件通过**（仓内门禁全 PASS；TD-21 已于 2026-12-18 13:53–13:56 通过真实微信实联关闭（`T-DL16-wx-real.txt`）；残余外部边界为 COS 未配置上传 50000 与 `/wx/mini/phone` 的 getPhoneNumber 成功路径；TD-19/20 已评估保持 OPEN 已接受风险；TD-05 待决策；DV-R9-01～06）。三件套：[plan](doc/2026-12-18/R9-delivery-11-24-30-plan.md) · [task](doc/2026-12-18/R9-delivery-11-24-30-task.md) · [build](doc/2026-12-18/R9-delivery-11-24-30-build.md)

---

## 5. 质量门禁与通用 DoD

### 5.1 每个工作包完成定义

1. 接口在 knife4j 可调通，返回统一 `BaseResponse`；
2. 参数异常、越权、状态非法三类错误均返回明确 `ErrorCode` + 中文提示；
3. Controller 无业务逻辑，Service 有 `validXxx`，DTO 不含只读字段（如 `currentParticipants`）；
4. 写多表方法带 `@Transactional(rollbackFor = Exception.class)`；
5. 名额/学分/通知满足 §1.2 的一致性约束；
6. `mvn clean compile` 通过，无新增 warning、无未使用 import；
7. 关键分支有测试或在接口用例中覆盖；
8. 数据对账 SQL 结果一致。

### 5.2 阶段收尾固定校验

```powershell
# 编译与测试
.\mvnw.cmd -q clean compile
.\mvnw.cmd test

# 打包与启动
.\mvnw.cmd -q -DskipTests package
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar

# 敏感与残留检索（全部应为 0 命中，@PostMapping 除外）
# isDelete / IdType.ASSIGN_ID / DigestUtils|SALT / getUnionId|getMpOpenId / session_key 出入库
```

数据一致性对账 SQL：

```sql
-- 名额与有效报名数必须相等（无差异行）
SELECT a.id, a.currentParticipants,
       (SELECT COUNT(*) FROM activity_sign_up s
         WHERE s.activityId = a.id AND s.deleteTime IS NULL AND s.status IN (0,1,3)) AS realCnt
  FROM activity a
 WHERE a.deleteTime IS NULL
HAVING a.currentParticipants <> realCnt;
```

### 5.3 提交规范

一个工作包一个提交，提交信息前缀为阶段任务号（如 `R0-1:`、`R3-5:`），禁止混提；不通过门禁的代码不合入 `main`。

---

## 6. 风险登记

| 编号 | 风险 | 等级 | 应对 |
| --- | --- | --- | --- |
| RK-01 | 误执行 `create_table.sql`（含 9 条 `DROP TABLE`）致数据丢失 | 高 | 强制备份 + 书面授权 + 执行前 `SELECT DATABASE()` |
| RK-02 | 名额扣减写成"查-改-写"导致超卖 | 高 | 只允许条件 UPDATE；并发用例为门禁 |
| RK-03 | `session_key` 入库/入日志/出接口 | 高 | 三重检索门禁 + 唯一写入口 |
| RK-04 | 实体与库结构再次漂移 | 高 | 新模块开工前先逐表 `SELECT * LIMIT 1` |
| RK-05 | 取消报名后重报直接 INSERT 撞唯一键 | 中高 | 复用原记录 UPDATE，用例覆盖 |
| RK-06 | 双 `@MapperScan`/重复 Bean 类启动 WARN 累积 | 中 | R0 清理，后续新增配置类需评审 |
| RK-07 | 多实例定时任务重复流转 | 中 | 状态流转一律条件更新 |
| RK-08 | 快照字段被回填致历史失真 | 中 | 更新逻辑禁止跨表反写 |
| RK-09 | 小程序资质/备案阻塞上线 | 中高 | R0 即启动申请；保留"仅 Web"降级预案 |
| RK-10 | 分页无上限被爬 | 中 | 统一 `pageSize ≤ 20`，管理端 ≤ 100 并留痕 |

---

## 7. 进度看板

| 阶段 | 计划步骤 | plan | task | build | 门禁 |
| --- | --- | --- | --- | --- | --- |
| P0/M0 | — | `doc/2026_12_16/plan.md` | `task.md` | `build.md` | G1 代码侧达成 |
| R0 | 3 | 已完成 | 已完成 | 已完成 | A1–A9 全通过（A9 备份 2026-12-17 补做 + 恢复演练 9 表校验和 MATCH，见 IS08 build §7） |
| R1 | 3 | 已完成 | 已完成 | 已完成 | G2 达成（双通道 + Redis token TTL 实测） |
| R2 | 3 | 已完成（[plan](doc/2026-12-17/R2-category-and-activity-08-52-31-plan.md)） | 已完成（[task](doc/2026-12-17/R2-category-and-activity-08-52-31-task.md)） | 已完成（[build](doc/2026-12-17/R2-category-and-activity-08-52-31-build.md)） | **G3 达成**（16 接口实测；G3-1～G3-6 全过，详见 build） |
| R3 | 3 | 已完成（[plan](doc/2026-12-17/R3-sign-up-10-21-33-plan.md)） | 已完成（[task](doc/2026-12-17/R3-sign-up-10-21-33-task.md)） | 已完成（[build](doc/2026-12-17/R3-sign-up-10-21-33-build.md)） | **G4 达成**（50/10 并发 + 复用同 id + 对账差额 0，详见 build） |
| R4 | 3 | 已完成（[plan](doc/2026-12-17/R4-check-in-11-57-01-plan.md)） | 已完成（[task](doc/2026-12-17/R4-check-in-11-57-01-task.md)） | 已完成（[build](doc/2026-12-17/R4-check-in-11-57-01-build.md)） | **G5 达成**（5 接口 + 爽约 Job 实测；26 测试 0 失败；三表对账为空；DV-R4-03 已修复回归，详见 build） |
| R5 | 3 | 已完成（[plan](doc/2026-12-17/R5-student-credit-16-59-53-plan.md)） | 已完成（[task](doc/2026-12-17/R5-student-credit-16-59-53-task.md)） | 已完成（[build](doc/2026-12-17/R5-student-credit-16-59-53-build.md)） | **G6 达成**（业务接口 47；全量 36 测试 = 35 执行 + 1 既有 skip，R5 +10；91 项 HTTP 断言 0 FAIL、Q1–Q6 13/13；五步清理 4/2/3/2/1 残留 0；DV-R5-01/02、TD-19/20；10001 行分支为声明式验证边界，详见 build §9.3） |
| R6 | 3 | 已完成（[plan](doc/2026-12-17/R6-notification-feedback-20-38-52-plan.md)） | 已完成（[task](doc/2026-12-17/R6-notification-feedback-20-38-52-task.md)） | 已完成（[build](doc/2026-12-17/R6-notification-feedback-20-38-52-build.md)） | **G7 达成**（业务接口 57；全量 55 测试 = 54 执行 + 1 既有 skip，R6 +19；通知 6 + 评价 4 接口、6 类业务通知、40318/40315/覆写单活跃行；Q1–Q9 全 PASS，Q9 批准恢复 53 条后基线 alive=426 且 426 行 diff 为空；七步清理 478/3/1/2/8/3/4 残留 0；DV-R6-01～09、TD-19/20，详见 build） |
| R7 | 3 | 已完成（[plan](doc/2026-12-18/R7-audit-and-statistics-09-48-54-plan.md)） | 已完成（[task](doc/2026-12-18/R7-audit-and-statistics-09-48-54-task.md)） | 已完成（[build](doc/2026-12-18/R7-audit-and-statistics-09-48-54-build.md)） | **G8 达成**（业务接口 60；全量 64 测试 = 63 执行 + 1 既有 skip，R7 +9；33 端点埋点 + 日志分页 + overview/trend + TD-18 关闭；Q1–Q6 全 PASS；`operation_log` 保留 92 行；业务残留 0、notification 426 diff 为空；DV-R7-01～03、TD-19/20，详见 build） |
| R8 | 3 | 已完成（[plan](doc/2026-12-18/R8-wxmini-10-48-19-plan.md)） | 已完成（[task](doc/2026-12-18/R8-wxmini-10-48-19-task.md)，54 项全勾选） | 已完成（[build](doc/2026-12-18/R8-wxmini-10-48-19-build.md)） | **G9 达成**（业务接口 65；全量 77 测试 = 76 执行 + 1 既有 skip，R8 +13；`/wx/mini` 5 接口、api-docs 62→67；首次建号/二次不重复/绑定 40336/登出三 key 清零；Q1–Q6 全 PASS；R8 活跃残留 0、notification 426 diff 为空、Redis db2 0 key、`operation_log` 112 行（R7 92 完整 + 20 追加）；TD-14/15 关闭、TD-21 新增、TD-19/20 仍开放；DV-R8-01～07，详见 build） |
| R9 | 3 | 已完成（[plan](doc/2026-12-18/R9-delivery-11-24-30-plan.md)，D-0～D-7 批准） | 已完成（[task](doc/2026-12-18/R9-delivery-11-24-30-task.md)，50 项全勾选） | 已完成（[build](doc/2026-12-18/R9-delivery-11-24-30-build.md)，含 §12–§16 交付专章） | **G10 条件达成**（65/65 冒烟 pass=64 boundary=1、77 测试 0 失败、clean package 成功且证据恢复 906/906、回滚 9.14s/9.08s/8.29s、Q1–Q7 全 PASS、notification 426 diff 空、`operation_log` 437=112+325、清理残留 0、Redis 0、8101 FREE；TD-11/12/16/17 关闭、TD-10 保留、TD-19/20 评估 OPEN、**TD-21 已关闭（真实微信实联 13:53–13:56；手机号成功路径残余边界）**、TD-05 待决策；`operation_log` 437=112+325；DV-R9-01～06，详见 build） |

---

## 8. 下一步

**R0–R9 全部阶段完成**（R9 于 2026-12-18 条件达成 G10）；无后续 R 阶段代码计划，进入上线执行与运维阶段。依据 [R9 build](doc/2026-12-18/R9-delivery-11-24-30-build.md) §10/§13/§14/§16：

1. **上线前必须闭环的外部项**：
   - **TD-21 真实微信联调（已关闭，2026-12-18 13:53–13:56）**：真实 code2Session 登录/重放 40331/session/bind/logout 已验证（见 R9 build `T-DL16-wx-real.txt`）；若需手机号完整能力，补充 `getPhoneNumber` 真实 code 按 R9 build §12.3 验证 `/wx/mini/phone` 正向（当前残余边界），并复核 G9。
   - **COS 上传边界（已环境变量化，2026-12-18 T-DL17）**：`cos.client.*` 已改为 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET` 环境变量注入（dev 默认占位 `xxx` 不变，prod/test 无默认值）；生产注入真实凭据后验证 `/file/upload` 正向成功（当前无凭据返回 50000，`T-DL10-summary.txt`、`T-DL17-cos-env.txt`）。注意：prod 未注入时不会 fail-fast（占位符字面量，DV-R9-07），发布清单必须显式包含这 4 个变量。
2. **生产发布**：按 R9 build §13 注入全部生产 env（`CASP_DB_URL/USERNAME/PASSWORD`、`REDIS_HOST/PORT/PASSWORD`、`CASP_REDIS_DATABASE=1`、`CASP_KNIFE4J_USERNAME/PASSWORD`、`CASP_CHECKIN_SECRET`、`WX_MINI_APPID/SECRET`、`CASP_WX_ENABLED`；禁设 `CASP_WX_STUB_ENABLED`）；执行发布前备份并记录 SHA → 按 §14 停旧/启动/健康检查；保留上一版本 jar 与 pre-release 备份以支持回滚（接口级 <1 分钟 / 应用级 ≤5 分钟已验证）。
3. **已评估/决策项**：TD-19/TD-20 保持 OPEN（单实例+应用层幂等规避；多实例部署或新增撤销/删除端点前必须完成生成列/非空删除标记 DDL 专项或分布式锁）；TD-10 保留 ES starter；TD-05 待产品决策；`application.yml` 注释 `# password: 123456` 非生效（可随下次配置整理清理）。
4. **可复用资产与避雷**：R9 三件套（65 行接口矩阵/环境清单/发布回滚手册/签署单）、`target/r9-http/` 全套取证、`target/r9-backup/` 备份与 R8 回滚 jar、`api-docs-r9.json`；脚本化 HTTP 取证（Python urllib + curl multipart）与 SHA 清单保护证据；`mvn clean` 前必须外置保护历史证据（DV-R9-01 教训）。
5. **门禁红线**：未完成 COS 配置与手机号 getPhoneNumber 正向（如需）前不得宣告“G10 无条件全绿”；上线回滚/恢复操作须审批并记录；禁止 DDL/物理删除/执行 `sql/create_table.sql`；禁止停止本机 MySQL/Redis；不 `git commit`（除非用户明确要求）。

---

## 9. 变更记录

| 版本 | 变更 |
| --- | --- |
| v1.0 | `doc/2026_12_16/plan.md`：P0–P6 六阶段总纲（改造前视角） |
| v2.0 | 本文：改为根目录唯一总纲；按 P0 实测结果重排为 R0–R9 十阶段；新增 plan-task-build 落盘规程、质量门禁、技术债清单、进度看板；原 v1.0 转入归档 |
| v2.1 | R0/R1 完成后回写：表头阶段与技术基线（Redis 已启用）、§0.2 增加"Build 收尾必做"硬性回写规程、§2.2 补认证/缓存 Key 现状、§2.3 收敛为 A9 与 TD-05、§2.4 更新 TD-01~TD-13 状态并新增 TD-14~TD-16、§3/§4 标注 R0/R1 完成、§8 下一步改为 R2 |
| v2.2 | R2 完成后回写：表头版本/日期/技术基线（Corretto 8u514、端口 8101、业务接口 31 个）与当前阶段；§2 快照日期更新为 R2 完成后，§2.1 追加 R2 交付行（20 主文件 +1 测试 +2 修改、16 接口、G3 全达成、清理结果），§2.2 盘点更新为 5 Controller / 4 Service、recount SQL、6 DTO + 3 VO、枚举引用与新增 ActivityStatusJob 行，认证行补注规避 TD-15；§2.3 记录 G2/G3 闭环、A9 顺延 R3 开工前；§2.4 TD-09 关闭（R2 实测两业务表逻辑删除，D-1 接受 code 不可复用）、TD-12 按 D-5 推迟 R9、TD-08 保留 R3 并注明名额 SQL 已兼容 0 名额、TD-13/TD-15 更新；§3/§4/§7 标注 R2 完成与 G3 达成；§8 改为 R3 启动指引（新时间戳 + 五项交接事实） |
| v2.3 | R3 完成后回写：表头版本/技术基线（业务接口 37 个、全量测试 15 方法/1 skipped）与当前阶段（R3 完成、下一步 R4）；§2 快照日期更新为 R3 完成后，§2.1 追加 R3 交付行（7 主文件 +3 测试 +2 修改、6 接口、G4-1～G4-6 全达成、残留 0），§2.2 盘点更新为 6 Controller / 5 Service、报名 DTO×2+VO×2、SignUpStatusEnum 引用、名额 SQL 已被三处调用、registered 批量 IN；§2.3 记录 G4 闭环（50/10 并发、复用同 id、差额 0、T-S00～T-S19）、A9 顺延 R4 开工前；§2.4 **TD-08 关闭**（名额条件 UPDATE 经 MapperTest + 并发用例验证）、TD-13 更新为 R4 前；§3/§4/§7 标注 R3 完成与 G4 达成；§8 改为 R4 启动指引（签到状态 3/4、40315/40316/40317、爽约 Job 30min、HMAC 密钥配置化、可复用账号） |
| v2.3.1 | A9/TD-13 补票闭环（R4 开工前）：用户本人经 `mysql_config_editor` 建加密登录路径 `casp`，以 `mysqldump --login-path` 无凭据完成 `casp_db` 全量备份（仓库外 `C:\Users\joel\casp-backup\casp_db_20261217_112333.sql`，89,959 B，SHA256 `f64cb3c7…305642`，9 表）；临时库 `casp_db_a9verify` 恢复演练 9 表 COUNT 一致 + EXTENDED 校验和全 MATCH，演练库已清理；§2.3 未闭环表移除 A9 行并追加闭环段、§2.4 TD-13 标记已解决、§3/§4/§7 R0 门禁与 §8 第 1 项同步更新；IS08 build 追加 §7 补记。无代码变更、无 git 提交 |
| v2.4 | R4 签到阶段完成后回写（2026-12-17）：表头版本 v2.3.1→**v2.4**、当前阶段改 R4 完成/G5 达成、业务接口 37→**42**（`/activityCheckIn` 新增 code/do/manual/invalid/list 共 5 个）、全量测试 15→**26 方法（25 执行 + 1 skipped，R4 新增 11：签到码 4 + 签到服务 7）**；§2 快照日期更新为 R4 完成后，§2.1 追加 R4 交付行（10 个新 Java + 1 个新 XML + 2 个测试类、报名域 4 个 CAS/扫描方法、6 个 `CHECK_IN_*` 常量、G5 错误码矩阵与 openssl 复算、Q1–Q4 三表对账为空、R4 数据逻辑清理残留 0），§2.2 盘点更新为 7 Controller / 6 Service+Impl / 9 Mapper+3 XML / 签到 DTO×3+VO×2 / `CheckInStatusEnum`+`CheckInTypeEnum` 首次引用 / 2 个定时任务；§2.3 追加 G5 闭环段与 **DV-R4-03 爽约同事务回补名额裁决**（status=4 不占名额、CAS 成功才 decrease 一次、回补 0 行抛错回滚待重试、重报 `4→1` 再占名额；Job 与签到三接口仍 0 名额写）；§2.4 新增 **TD-17**（HMAC 开发默认密钥 `casp-dev-checkin-secret-r4-20261217` 须 R9 经 `CASP_CHECKIN_SECRET`/`casp.checkin.secret` 注入，与 TD-11/12 合并）、**TD-18**（补签/作废缺操作人+原因审计列，归 R7 `operation_log`）；§3 R4 行与 §4 R4 小节标记完成并挂三件套链接、§7 看板 R4 行更新；§8 改为 **R5 启动指引**（接口基数 42→47 与 `/studentCredit` 五接口权威路径、严格按 `sign_up.status=3` 发放、`uk_user_activity_credit`+DuplicateKey 幂等、DV-R4-03 后名额口径、可复用 CheckInCodeManager/VO/XML、R6 通知缺口、保留账号 id=1/4/5、TD-17/18、零 DDL/零物理删除）；§9 追加本行。另在收尾修正 3 处把爽约宽限误写为「15 分钟」的注释（实际 `ABSENT_DELAY_MINUTES=30`，15 为迟到容忍窗；**仅注释变更、无字节码/行为影响，记 DV-R4-04**，最终 jar 行为与全量测试结果不变）。三件套：[R4 plan](doc/2026-12-17/R4-check-in-11-57-01-plan.md) · [task](doc/2026-12-17/R4-check-in-11-57-01-task.md) · [build](doc/2026-12-17/R4-check-in-11-57-01-build.md)；全程零 DDL、未执行 create_table.sql、零物理 DELETE/TRUNCATE、未做 git commit |
| v2.5 | R5 学生学分阶段完成后回写（2026-12-17）：表头版本 v2.4→**v2.5**、当前阶段改 **R5 已完成/G6 达成、下一步 R6 通知与评价（G7）**、业务接口 42→**47**（`/studentCredit` 新增 grant、my/list/page/vo、my/summary、list/page/vo、export 共 5 个；`/v3/api-docs` 原始 49 键扣 `/api/` 与 `/api/setMenu` 两非业务键）、全量测试 26 方法→**36 个（35 执行 + 1 skipped，R5 新增 10 个 `StudentCreditServiceTest` 用例，唯一 skip 为既有 `CosManagerTest`）**，技术基线补注 MySQL PID 8016 / 便携 Redis PID 5256 与 R5 开工备份 SHA256；§2 快照标题改 R5 完成后，§2.1 追加 R5 交付行（**12 新增 + 4 修改**、5 接口、T-CR00～18 共 **91 项 HTTP 断言** A22/B21/C35/Q13、Q1–Q6 13/13、T-CR18a 五步清理 affected **4/2/3/2/1** 且 Q5 残留 0、DV-R5-01/02、TD-19/20、10001 行超限为声明式验证边界），§2.2 盘点更新为 **8 Controller / 7 Service+Impl / 9 Mapper + 4 XML**、学分 DTO×2 + VO×5、`CreditTypeEnum` 首次正式引用、新增 `CREDIT_EXPORT_MAX_ROWS=10000`、Redis 便携实例注记；§2.3 追加 **G6 闭环段**与 **D-1（40320 只定义不抛出：grant 永远 code=0 + `{total,success,skip}` 三计数，全重复 `{N,0,N}`）/ D-2（活动行 `FOR UPDATE` + 锁内 userId 集合判重 + catch `DuplicateKeyException` 三层幂等）最终裁决引用块**；§2.4 新增 **TD-19**（可空 deleteTime 入唯一键对活跃 NULL 不去重 + 多实例/绕过写入缺口，归 R9）、**TD-20**（秒级 deleteTime 致「删除→重建→同秒再删除」撞唯一键，DV-R5-02 已实测，归 R9）；§3 R5 行、§4 R5 小节（改「已完成」并挂三件套相对链接与实测错误码/幂等/汇总结果）、§7 看板 R5 行（**G6 达成**）同步更新；§8 整节重写为 **R6 启动指引**（新时间戳三件套命名 `R6-notification-feedback-*`、接口基数 47→规划 57 与通知 §5.2.7 六端点 / 评价 §5.2.8 四端点权威契约、`NotificationService.send` 统一入口与 afterCommit/try-catch 旁路事务边界、评价 40318 与「重复覆写 vs 40319」契约张力的 R6 裁决建议、可复用固定顺序补零/三层幂等/显式 deleteTime XML/防 JOIN 扇出等资产、保留账号 id=1/4/5 与 R5 夹具活动 256/257 等已逻辑删除物理保留且勿复用（TD-20）、MySQL/Redis 收尾存活与便携 Redis 重启注意、TD-17/18/19/20 移交、G7 不过不进 R7）；§9 追加本行。偏差 **DV-R5-01**（R5 plan「修改 3 个既有文件」计数笔误订正为实际 **4 个**，纯文档无代码影响）、**DV-R5-02**（用例 10 同秒二次逻辑删除撞秒级唯一键，测试侧 `Thread.sleep(1100L)` 跨秒适配并改前后计数相等断言，**产品代码未改**）。三件套：[R5 plan](doc/2026-12-17/R5-student-credit-16-59-53-plan.md) · [task](doc/2026-12-17/R5-student-credit-16-59-53-task.md) · [build](doc/2026-12-17/R5-student-credit-16-59-53-build.md)；开工前备份 `target/r5-backup/casp_db-pre-r5-180627.sql`（206,390 B，SHA256 `0159f3f3…0f3276`）；全程零 DDL、未执行 `sql/create_table.sql`、零物理 DELETE/TRUNCATE、未 `mvn clean`、未做 git commit |
| v2.6 | R6 通知与评价阶段完成后回写（2026-12-18）：表头版本 v2.5→**v2.6**、当前阶段改 **R6 已完成/G7 达成、下一步 R7 审计与统计（G8）**、业务接口 47→**57**（`/notification` 6 + `/activityFeedback` 4；`/v2/api-docs` 原始 59 键扣 2 非业务键）、全量测试 36→**55 个（54 执行 + 1 skipped，R6 新增 19：Notification 9 + Feedback 10，唯一 skip 为既有 `CosManagerTest`）**，技术基线补注 Redis PID 27000 / `target/r6-redis-data` 与 R6 开工备份 SHA256；§2 快照标题改 R6 完成后，§2.1 追加 R6 交付行（**16 新增 + 9 修改**、10 新接口、G7-1～G7-7 全达成、40318/40315/覆写单活跃行/公开统计一致、Q1–Q9 全 PASS、Q9 批准恢复 53 条后基线 426 全存活且 426 行 diff 为空、七步清理 478/3/1/2/8/3/4 残留 0），§2.2 盘点更新为 **10 Controller / 8 Service+Impl / 9 Mapper + 5 XML**、通知 DTO×2 + 评价 DTO×2 + VO×5、`NotifyTypeEnum` 追加 checkIn/credit、`ActivityFeedbackMapper.xml`；§2.3 追加 **G7 闭环段**与 **DV-R6-04 评价并发 upsert 当前读裁决块**（40319 只定义不抛出、活跃行恒 1）；§2.4 **TD-19/TD-20 复核仍开放（R6 评价表同受约束，归 R9）**；§3 R6 行、§4 R6 小节（改「已完成」并挂三件套相对链接与实测错误码/统计/KPI）、§7 看板 R6 行（**G7 达成**）同步更新；§8 整节重写为 **R7 启动指引**（接口基数 57 与 M9 权威范围、R6 已落地语义、`@OperationLog` 切面/埋点/脱敏/TD-18 承接、可复用资产、保留账号与 R6 物理行/426 历史通知保护、环境 PID 与便携 Redis、TD/零 DDL/G8 门禁）；§9 追加本行。偏差 **DV-R6-01～09**（01 api-docs v3→v2 命令勘误；02 Mapper +3→+2 计数笔误；03 CN07/相关 N 测试改用临时用户；04 评价并发当前读修复；05 测试清理误删 53 条历史通知事故、修复为 bizType+本轮 bizId 并获用户批准精确恢复；06 CN05/CF08 脚本补正；07 CF00/04/06 断言校正；08 CF05 Jackson 非整数 score 边界；09 Q9 校验和按 426 基线 id 过滤）。三件套：[R6 plan](doc/2026-12-17/R6-notification-feedback-20-38-52-plan.md) · [task](doc/2026-12-17/R6-notification-feedback-20-38-52-task.md) · [build](doc/2026-12-17/R6-notification-feedback-20-38-52-build.md)；开工前备份 `target/r6-backup/casp_db-pre-r6-210233.sql`（409,885 B，SHA256 `56cea0d1…fe345f`）；全程零 DDL、未执行 `sql/create_table.sql`、零物理 DELETE/TRUNCATE、未 `mvn clean`、未做 git commit |
| v2.7 | R7 审计与统计阶段完成后回写（2026-12-18）：表头版本 v2.6→**v2.7**、当前阶段改 **R7 已完成/G8 达成、下一步 R8 小程序接入（G9）**、业务接口 57→**60**（`/operationLog/list/page`、`/dashboard/overview`、`/dashboard/activity/trend`；`/v2/api-docs` 原始 **62** 键）、全量测试 55→**64 个（63 执行 + 1 skipped，R7 新增 9：OperationLog 5 + Dashboard 4，唯一 skip 为既有 `CosManagerTest`）**，技术基线补注 R7 开工备份 SHA256 与 Redis PID 27000 复用；§2 快照标题改 R7 完成后，§2.1 追加 R7 交付行（**15 新增 + 16 修改**、33 端点埋点、G8-1～G8-8 全达成、T-OL 166 ASSERT PASS/0 FAIL、Q1–Q6 全 PASS、`operation_log` 保留 92 行、清理 affected 140/4/4/2/2/0/0/1 残留 0、TD-18 关闭），§2.2 盘点更新为 **12 Controller / 10 Service+Impl / 9 Mapper + 5 XML**、新增 `OperationLog` 注解/切面、`OperationTypeEnum`、`OperationLogQueryRequest`/`DashboardOverviewVO`/`TrendVO`/`CheckInInvalidRequest`、`ManualCheckInRequest.reason`；§2.3 追加 **G8 闭环段**，§2.4 **TD-18 已解决（R7）**、TD-19/TD-20 复核仍开放归 R9；§3 R7 行、§4 R7 小节（改「已完成」并挂三件套链接与实测 KPI）、§7 看板 R7 行（**G8 达成**）同步更新；§8 整节重写为 **R8 启动指引**（接口基数 60、R7 已落地语义兼容、W3–W5 微信接口/灰度/B6、可复用资产、保留账号与 R7 物理行/426 通知保护、环境 PID、TD 与 G9 门禁）；§9 追加本行。偏差 **DV-R7-01～03**（01 首轮 HTTP 脚本活动报名时间窗误配触发 40000，修正后重跑，失败日志保留；02 T-OL04 首版扫描 SQL 将 `userPhone:null` 误报，修正后 0；03 R6 冻结文件仅留 OK 结论未落 SHA 期望值，改用 R6 OK + 当前 SHA256/mtime 早于开工 + entity/mapper git diff 空等价复核）。三件套：[R7 plan](doc/2026-12-18/R7-audit-and-statistics-09-48-54-plan.md) · [task](doc/2026-12-18/R7-audit-and-statistics-09-48-54-task.md) · [build](doc/2026-12-18/R7-audit-and-statistics-09-48-54-build.md)；开工前备份 `target/r7-backup/casp_db-pre-r7-09-55-28.sql`（794,144 B，SHA256 `97ffbb99…750cc3`）；全程零 DDL、未执行 `sql/create_table.sql`、零物理 DELETE/TRUNCATE、未 `mvn clean`、未做 git commit |
| v2.8 | R8 小程序接入阶段完成后回写（2026-12-18）：表头版本 v2.7→**v2.8**、当前阶段改 **R8 已完成/G9 达成、下一步 R9 交付与上线（G10）**、业务接口 60→**65**（`/wx/mini/login`、`/phone`、`/bind`、`/session`、`/logout`；`/v2/api-docs` 原始 62→**67** 仅多 5 键）、全量测试 64→**77 个（76 执行 + 1 skipped，R8 新增 13：WxMiniAuthServiceTest 12 + LoginTokenManagerTest 1，唯一 skip 为既有 `CosManagerTest`）**，技术基线补注 MySQL 实测 PID 6880 与便携 Redis PID 27000 复用、R8 备份 SHA256；§2 快照标题改 R8 完成后，§2.1 追加 R8 交付行（**16 新增 + 10 修改**、5 新接口、G9-1～G9-8 全达成、T-WX00～T-WX11 含 DV-R8-04 回归 smoke、Q1–Q6 全 PASS、R8 活跃残留 0/物理行 72、notification 426 diff 为空、Redis db2 0 key、`operation_log` 112 行、TD-14/15 关闭、TD-21 新增），§2.2 盘点更新为 **13 Controller / 11 Service+Impl / 9 Mapper + 5 XML**、微信域 DTO×3 + VO×5、5 类缓存 Key、`wx-java-miniapp-starter:4.4.0` + stub 默认 false、认证 TD-15 双通道与 TD-14 idx 机制、`UserMapper.java/.xml` 2 个含删除行查询；§2.3 追加 **G9 闭环段**（含验证边界：真实微信未真机，stub 验证，TD-21 归 R9），§2.4 **TD-14/TD-15 已解决（R8）**、新增 **TD-21**、TD-19/TD-20 复核仍开放归 R9；§3 R8 行、§4 R8 小节（已完成 + 三件套链接与实测 KPI）、§7 看板 R8 行（**G9 达成**）同步更新；§8 整节重写为 **R9 启动指引**（备份先于写库吸收 DV-R8-03、基线 65 接口/67 api-docs/77 测试/活跃 user=4/notification 426/`operation_log` 112/Redis db2 0、M10 交付与回滚演练 ≤5min、TD-21 必须完成、DV-R8-06 通知副作用清理、G10 不过不交付）；§9 追加本行。偏差 **DV-R8-01～07**（01 SDK 实包名 `cn.binarywang.wx.miniapp` 与 API 适配；02 `rebind` 新增；03 备份时序在 T6 测试后、T7/T8 HTTP 写前；04 App 日志泄漏 token/code 修复为控制器读 `HttpServletRequest` + DTO `@Getter/@Setter`；05 `redis-cli --scan` 为空改 `SCAN` 去 CRLF；06 全量测试 240 条 notification 副作用逻辑清理；07 T-WX09 改用 R8 学生夹具 id=1479）。三件套：[R8 plan](doc/2026-12-18/R8-wxmini-10-48-19-plan.md) · [task](doc/2026-12-18/R8-wxmini-10-48-19-task.md) · [build](doc/2026-12-18/R8-wxmini-10-48-19-build.md)；备份 `target/r8-backup/casp_db-pre-r8-11-07-37.sql`（1,052,633 B，SHA256 `8b01e627…b422`）；全程零 DDL、未执行 `sql/create_table.sql`、零物理 DELETE/TRUNCATE、未 `mvn clean`、未做 git commit |
| v2.9 | R9 交付与上线阶段完成后回写（2026-12-18）：表头版本 v2.8→**v2.9**、当前阶段改 **R9 已完成（G10 条件达成）**、接口/测试基数保持 **65 业务 / 67 api-docs / 77 测试（76 执行 + 1 既有 skip）**，补注最终 jar SHA256 `4efea446…1f443`（含 DV-R9-02 guard）；§2 快照标题改 R9 完成后，§2.1 追加 R9 交付行（仅 5 文件改动、65/65 冒烟 pass=64 boundary=1、77 测试 0 失败、回滚 9.14s/9.08s/8.29s、Q1–Q7 全 PASS、清理 affected 34/2/3/4/18/7/2/56 残留 0、notification 426 diff 空、`operation_log` 436=112+324、TD 收口、DV-R9-01～05），§2.2 追加 R9 改动说明（无新增 Controller/接口/依赖/文件；yml 占位 + 两个 guard；pom/冻结文件/sql 未改），§2.3 追加 **G10 条件达成段**（仓内全 PASS；TD-21 OPEN 外部阻塞、COS 边界、TD-19/20 已接受风险、TD-05 待决策；偏差 01～05），§2.4 **TD-11/TD-12/TD-16/TD-17 已解决（R9）**、**TD-10 已决策保留 ES starter**、**TD-19/TD-20 已评估保持 OPEN 已接受风险**、**TD-21 保持 OPEN 外部阻塞（分支 B）**；§3 R9 行、§4 R9 小节（已完成条件通过 + 三件套链接）、§7 看板 R9 行（G10 条件达成）同步更新；§8 重写为上线执行与运维交接（TD-21 真机 SOP、COS 凭据、生产 env 与发布/回滚、TD 规避红线）；§9 追加本行。偏差 **DV-R9-01**（clean 清空 r9-http 基线证据后从未写库同一状态重建）、**DV-R9-02**（prod 缺 DB env 初始非 fail-fast，在已授权 WxMiniConfig 增 prod DB env guard，重打包+全量 77 测试 0 失败+4 项 guard 与回滚复测+通知再清理+Q 重跑全 PASS）、**DV-R9-03**（register 空体既有返回 200 空响应，不改业务语义）、**DV-R9-04**（`.r9-preserve` 删除前最后一次 diff 巡检输出异常，依据 T3-4 906/906 SHA 清单与删除后文件数/关键 SHA 复核确认恢复）、**DV-R9-05**（`/file/upload` 合法 multipart 返回系统错误 50000 非 50001，外部 COS 占位边界未伪造成功）。三件套：[R9 plan](doc/2026-12-18/R9-delivery-11-24-30-plan.md) · [task](doc/2026-12-18/R9-delivery-11-24-30-task.md) · [build](doc/2026-12-18/R9-delivery-11-24-30-build.md)；备份 `target/r9-backup/casp_db-pre-r9-11-32-51.sql`（1,166,863 B，SHA256 `565aa828…7be0`）与 R8 回滚 jar；全程零 DDL、未执行 `sql/create_table.sql`、零物理 DELETE/TRUNCATE、仅 R9 执行一次 `mvn clean package`（DV 后增量 package）、未做 git commit；G10 条件通过，不得宣告无条件全绿 |
| v2.9.1 | R9 补测回写（2026-12-18 13:56）：表头版本 v2.9→**v2.9.1**，补充 TD-21 真实微信实联关闭（分支 A：真实 `WX_MINI_APPID`/`WX_MINI_SECRET` 经临时 env 文件仅注入进程、未落证据已删除；真实 `wx.login` code → `/wx/mini/login` code=0 userId=2065、同 code 重放 40331、`/wx/mini/session` 通过、`/wx/mini/bind` 合并到临时学生 2066 后 `needBind=false`、`/wx/mini/logout` 后旧 token 40100、Redis 键显式 DEL 至 0；临时夹具 2065/2066 逻辑删除）；终态 user=4/activity=2/category=5/notification=426、`operation_log` **437=112+325**（+1 来自夹具注册 API，`/wx/**` 审计 0）、Redis db2=0、8101 FREE、3306/6379 存活（13:53 发现本机 Redis 6379 被外部停止，已重启恢复并保持存活，DV-R9-06）；§2.1/§2.3/§2.4（TD-21 **已关闭**，残余边界 `/wx/mini/phone` getPhoneNumber 成功路径未联调）、§4 R9、§7 R9 行与 §8 同步更新；**TD-11/12/16/17 关闭、TD-10 保留、TD-19/20 保持 OPEN 已接受风险、TD-21 关闭、TD-05 待决策**；G10 仍为**条件通过**（剩余外部边界 COS 上传 50000 与手机号成功路径；DV-R9-01～06）。三件套：R9 plan/task/build（build 含 §4 T-DL16 与 §9.1 DV-R9-06）；证据 `target/r9-http/T-DL16-wx-real.txt`、`target/r9-wxreal.log`；零 DDL/零物理删除/未 `git commit`/未停止 MySQL 与 Redis（重启外部停止的 Redis） |
| v2.9.2 | R9 后补丁回写（2026-12-18 14:12）：COS 凭据环境变量化（T-DL17，仅改 3 个 yml 的 `cos.client.*`；dev 保留占位 `xxx`、prod/test 无默认值 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`）；重打包 jar 136,032,159 B SHA256 `4EF92DBD…750B98`；dev 冒烟（启动 7.78s、`/activityCategory/list` code=0、`/wx/mini/login` 40330、匿名上传 40100）与 prod 冒烟（未注入 COS env 仍启动=无 fail-fast；注入 dummy env 上传返回 `CosServiceException NoSuchBucket(404)`，证明 bucket/region 绑定自 env，日志无密钥）；新增 **DV-R9-07**；夹具 2067/2068 逻辑删除、Redis db1 逐 key DEL→0（db1=0/db2=0），基线 user=4/activity=2/category=5/notification=426、`operation_log` **441=437+4**（`/wx/**` 审计 0）、8101 FREE、3306/6379 存活；G10 仍为**条件通过**（COS 正向未验证、手机号成功路径未联调）；零 DDL/零物理删除/未 `git commit`/`dump.rdb` 按要求不动；证据 `target/r9-http/T-DL17-cos-env.txt` |
