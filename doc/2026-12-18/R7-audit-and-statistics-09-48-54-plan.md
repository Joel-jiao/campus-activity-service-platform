# R7 审计与统计阶段计划（M9 / G8）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R7 审计与统计**（M9，`operation_log` 审计切面 + 日志查询 + 看板） |
| 门禁 | **G8** |
| 主题前缀 | `R7-audit-and-statistics-09-48-54`（后续 task/build 共用此前缀） |
| 落盘目录 | `doc/2026-12-18/` |
| 编写时间 | 2026-12-18 09:48:54 |
| 本轮交付 | **仅本 plan 文档**；不写 task、不改代码、不写库、不启动 jar |
| 入口条件 | 根 plan **v2.6**（R6 已完成、G7 达成）；业务接口 **57**（`/v2/api-docs` 原始 59 键扣 2 非业务键）；全量测试 **55**（54 执行 + 1 skip：既有 `CosManagerTest`）；`operation_log` **0 行**；8101 FREE；MySQL PID 8016 / Redis PID 27000 存活 |
| 出口门禁 | **G8**（§1.2 全部条目达成） |
| 上游交接 | [R6 build](../2026-12-17/R6-notification-feedback-20-38-52-build.md) §7.2、§9.11、§10 · [根 plan.md v2.6](file:///d:/Code/campus-activity-service-platform/plan.md) §4 R7、§8 · [plan-backend.md M9](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md) |

---

## 0. 决策点（批准本 plan 即授权以下默认口径）

| 编号 | 决策点 | 事实 / 冲突（证据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试隔离（固定项） | 根 plan §1.2 B1–B9；R6 教训 TD-19/TD-20 与 DV-R6-05 | **零 DDL**、不执行 `sql/create_table.sql`、零物理 DELETE/TRUNCATE；R7 夹具统一 `R7-`/`r7` 前缀 + `nanoTime`，仅逻辑删除；保留账号 `admin/123456`（id=1）、`r2stu01`（id=4）、`r2stu02`（id=5）及 426 条历史通知基线不动；`operation_log` 保留策略见 D-8。 |
| **D-1** | 新增接口与权限边界 | plan-backend M9 接口表：3 个管理端接口；当前业务接口 57、`/v2/api-docs` 原始 59 键 | 新增 3 个 admin-only 接口：`POST /operationLog/list/page`、`GET /dashboard/overview`、`GET /dashboard/activity/trend`；统一 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`，匿名 40100、学生 40101；业务接口 **57 → 60**，api-docs 原始键预计 **59 → 62**（只允许新增这 3 键，既有 57 键不变）。 |
| **D-2** | 切面位置与事务/异常语义 | 现有 `@AuthCheck` 与 `LogInterceptor` 均作用于 Controller 方法，无 `@Order`；服务层才带 `@Transactional`；`operation_log` 为独立追加表 | `@OperationLog` 只注解 **Controller 写方法**；`OperationLogAspect` 用 `@Around`，`@Order(1)` 使其位于拦截器默认最低优先级之外层（鉴权失败也可记日志）；`proceed()` 成功后 `status=1`，抛异常时 `status=0`、`errorMsg` 截断后**原样重抛**；日志插入放在 `finally` 的独立 try-catch 中，**记录失败只打印 error 日志、绝不影响业务结果与异常**；不记录返回值（防 `loginToken` 入库）；不把日志写入放进业务事务。 |
| **D-3** | 审计埋点范围 | R6 build §9.11「R6 的 10 个新端点和 6 类触发点纳入审计埋点，尤其 admin 群发与评价 add/delete」；plan-backend M9 验收「任一写操作可查」 | 覆盖 **8 个 Controller、33 个写/管理端点**（§3.2 逐端矩阵）；只记录写操作，查询/列表/计数/导出以外的只读接口不落审计。R6 10 个端点中 6 个写端点全部埋点（通知 read/read/all/delete/send + 评价 add/delete），4 个查询端点不埋点；6 类业务通知触发点不单独产生叶子日志（由父写操作审计覆盖；爽约 Job 无 HTTP 请求，由报名状态与通知表追溯，属显式边界）。文件上传、`/api/setMenu`、`/wx/**` 不埋点。 |
| **D-4** | 操作人、targetId、IP 与脱敏 | `UserService.getLoginUserPermitNull(request)` 可安全取登录态；`LoginUserVO` 含 `loginToken`（禁止入库）；`operation_log` 字段长度：module 64 / description 512 / targetId 100 / requestUrl 512 / errorMsg 1024 / requestParam text | 操作人优先 `getLoginUserPermitNull`，为空时若返回值为 `BaseResponse` 且 data 是 `LoginUserVO`（登录成功）则只回填 `id/userName`，**绝不序列化返回值**；`userName` 存登录名快照；IP 用 `NetUtils.getIpAddress`。targetId 解析顺序：Annotation 的 `targetIdField`（显式 DTO 字段，如 `bizId`）→ 参数对象 `getId()` → 返回值 `data` 为 `Number` 或含 `getId()`/`getUserId()` 的 POJO → 参数对象 `getActivityId()`/`getSignUpId()`/`getBizId()` → 登录用户 id → null。requestParam：用 Jackson 序列化非 Servlet/非 `MultipartFile` 参数后脱敏并截断 4000 字符；敏感键（`password`/`userPassword`/`checkPassword`/`oldPassword`/`newPassword`/`token`/`loginToken`/`sessionKey`/`session_key`/`accessKey`/`secretKey`，忽略大小写）值替换 `***`；手机号字段（`phone`/`userPhone`/`mobile`）及 11 位手机号模式中间四位打码（`138****1234`）；errorMsg 取异常 message 截断 1024，不存堆栈。 |
| **D-5** | TD-18 承接与 `reason` 扩展 | 根 plan §2.4 TD-18：`/manual` 与 `/invalid` 缺「操作人 + 原因」；`ManualCheckInRequest` 现含 activityId/userId/type，`/invalid` 复用通用 `IdRequest`；B2 禁止 DDL | **零 DDL、向后兼容地扩展请求契约**：`ManualCheckInRequest` 追加可选 `String reason`；新增 `CheckInInvalidRequest extends IdRequest`（`id` + 可选 `reason`），`ActivityCheckInController.invalidCheckIn` 入参改为该子类，Service 接口签名仍保留 `IdRequest` 不破坏既有调用与 R4 测试。`reason` 仅用于审计：Controller/Service trim 后空归 null，>255 字符返回 40000；不写签到表、不写报名表。`@OperationLog` 的 `requestParam` 记录操作人、`reason`、目标 id；`description` 固定写明状态语义（补签：报名 1→3、签到 `checkInType=4/status=3`；作废：签到 1/2/3→4、报名 3→1）。无 `reason` 仍成功、日志 reason 为空。R7 收尾凭 T-OL08 关闭 TD-18。 |
| **D-6** | 日志查询口径 | `operation_log` 已有列与索引（userId/operationType/module/operationTime 均有索引，无 deleteTime）；`map-underscore-to-camel-case:false`；分页插件已启用 | `POST /operationLog/list/page`，body `OperationLogQueryRequest extends PageRequest`：`userId`（精确）、`module`（trim 后精确，≤64，超长 40000）、`operationType`（可空，必须属于 `OperationTypeEnum` 7 值 `CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT`，否则 40000）、`status`（0/1，其余 40000）、`keyword`（≤100，对 `description`/`userName`/`targetId` OR LIKE）、`startTime`/`endTime`（`Date`，含边界；同时存在且 start>end → 40000）。`current≥1`、`pageSize∈[1,100]`（管理端上限 100，超限 40000）；排序字段白名单 `operationTime/createTime/id/costTime`，非法或为空回落 `operationTime DESC, id DESC`，`sortOrder` 仅 `ascend/descend` 生效；返回 `Page<OperationLog>`（实体无敏感原值，仍仅 admin 可查）；不提供新增/修改/删除接口。 |
| **D-7** | 看板统计口径 | plan-backend M9：用户数/活动数/报名数/学分总量 + 近 N 天新建/报名趋势；`ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES = [0,1,3]`；全站逻辑删除字段为 `deleteTime`；R6 迁移后有大量已逻辑删除历史行 | **全部只统计有效行（`deleteTime IS NULL`）**：`userCount`=有效用户数；`activityCount`=有效活动数；`signUpCount`=有效报名数（`status IN (0,1,3)`，复用 `EFFECTIVE_SIGN_UP_STATUSES`）；`totalCredit`=有效学分记录 `SUM(credit)`，无记录为 `0.00`（保留 2 位）。`GET /dashboard/activity/trend` 参数 `days` 以字符串接收（避免 Spring 类型转换落到 500）：缺省/空=7，允许整数 **1～30**，非整数/越界→40000；返回 `List<TrendVO>`，长度=days，日期升序、含今天、连续补零；`date`=`yyyy-MM-dd`；`activityCount`=当日新建有效活动数（按 `activity.createTime`）；`signUpCount`=当日新增有效报名数（按 `activity_sign_up.createTime` 且 status IN (0,1,3)）；窗口 `[今天-(days-1) 00:00:00, 明天 00:00:00)`，本地时区 Asia/Shanghai；只聚合有效行，已逻辑删除/已取消/爽约/驳回或爽约不计入；聚合 SQL 禁止 JOIN 扇出（DV-R4-02），使用单表 GROUP BY 或标量聚合。 |
| **D-8** | `operation_log` 的清理与保留 | `operation_log` 无 `deleteTime`/`updateTime` 列，C10 要求日志只追加、无删除接口；B2 禁止 DDL/物理 DELETE | **`operation_log` 不做清理、不做逻辑删除、不补删除接口**：R7 开工基线 0 行，R7 自动化测试与 HTTP 取证产生的审计行**永久保留**作为审计证据（build 记录终态行数、按 module/operationType 分布与脱敏复扫结果）；禁止对其执行 UPDATE/DELETE/TRUNCATE；其余 R7 业务夹具（user/activity_category/activity/activity_sign_up/activity_check_in/student_credit_record/activity_feedback/notification）全部逻辑删除并残留扫描为 0。该策略写入 build §7 与 Q5 对账说明。 |
| **D-9** | 响应、错误码与序列化 | 既有 `ResultUtils.success`、`BaseResponse`、`Page`；Long 统一 JSON 字符串（R6 CF06 已实测）；错误码沿用 `ErrorCode`（PARAMS_ERROR=40000、NOT_LOGIN=40100、NO_AUTH=40101、NOT_FOUND=40400），无新错误码 | 新接口全部返回 `BaseResponse<T>`；查询/校验统一 `ThrowUtils.throwIf` + 手写 `validXxx`，**不引入 validation 依赖**；`Long` 字段沿用全局字符串序列化，`totalCredit` 为 JSON 数字（2 位小数，如 `0.00`）；新 DTO/VO 不加 Swagger 注解；`OperationLogQueryRequest` 独立 `valid` 逻辑放在 Service；不修改 `GlobalExceptionHandler`。 |
| **D-10** | 自动化测试与取证策略 | 现有测试为 `@SpringBootTest` 直调 Service（无 MockMvc 用例）；Redis/MySQL 真实环境；`operation_log` 不可删除导致测试会留审计行 | 新增 2 个测试类、预计 9–10 个用例（`OperationLogServiceTest` 5、`DashboardServiceTest` 4～5，最终以 surefire 为准，预计全量 **64～65** = 63～64 执行 + 1 skip）；切面测试注入 Controller 代理 bean，使用 `MockHttpServletRequest` + `RequestContextHolder` + `UserContext.set(...)` 触发切面（不新增 MockMvc/依赖）；用例以唯一 marker `R7-UT-...` 定位并断言日志，不依赖用例执行顺序；趋势测试用 JdbcTemplate 仅对 R7 自建夹具行回拨 `createTime`（带主键 + `R7-` 条件）；日志行按 D-8 保留。HTTP 取证用 `target/r7-http/` 原始产物，编号 T-OL00～T-OL10。 |
| **D-11** | 既有行为兼容与冻结文件 | R6 冻结文件清单（pom/yml/启动类/拦截器/GlobalExceptionHandler 等）；R4 签到/补签/作废业务规则；R6 通知/评价语义 | 除 `@OperationLog` 注解与 D-5 可选 `reason` 字段外，不改 57 个既有接口路径/响应结构/错误码/状态机；`LogInterceptor`、`AuthInterceptor`、`LoginTokenInterceptor`、`GlobalExceptionHandler`、pom、yml、启动类、`sql/create_table.sql` 不修改；不改变 R6 40319/40318/40315 口径；`ActivityCheckInService` 接口签名不变；`OperationLog` 实体/`OperationLogMapper` 不修改（只读复用与追加查询）。 |
| **D-12** | 文档与回写口径 | `.trae/skills/casp-stage-workflow` 规程与根 plan §0.2 | 批准后写同前缀 task（全部 `[ ]` 初始态）；build 完成后 task 全勾选、build 含 §0–§11、根 plan 回写 **v2.7**（表头/§2/§3/§4/§7/§8/§9 十处）；阶段外不新增文档；不改 `doc/2026_12_16/` 归档；不 git commit。 |

---

## 1. 目标、门禁与范围

### 1.1 阶段目标

1. 落地统一 `@OperationLog` 注解 + AOP 切面：覆盖写操作的成功/失败审计，记录操作人、模块、类型、目标、请求参数（脱敏）、IP、耗时、异常摘要，且审计失败不影响业务、不泄漏口令/Token。
2. 落地 `POST /operationLog/list/page` 管理端日志分页查询（多维筛选、白名单排序、分页校验）。
3. 落地 `GET /dashboard/overview` 与 `GET /dashboard/activity/trend` 管理端看板：有效用户/活动/有效报名/学分总量，近 N 天新建活动与新增有效报名趋势（补零、边界校验）。
4. 承接并关闭 **TD-18**：补签/作废操作日志包含操作人、可选 `reason`、目标与状态语义；零 DDL、兼容旧请求。
5. 全量回归不破坏既有 57 个接口与 55 个测试，产出可追溯的测试/HTTP/SQL/清理证据，R6 历史 426 条通知与保留账号零受损。

### 1.2 门禁 G8

| 门禁 | 可测判据 | 证据形式 |
| --- | --- | --- |
| **G8-1 审计切面与埋点** | 33 个写/管理端点全部标注 `@OperationLog`（静态 grep 计数=33）；代表成功写操作落 `operation_log` 且 `module/operationType/description/targetId/userId/userName/requestMethod/requestUrl/ipAddress/status=1/costTime≥0/operationTime` 正确；代表失败写操作 `status=0`、`errorMsg` 非空且客户端收到的错误码与业务语义不变 | `OperationLogServiceTest` 5 个用例；T-OL02 各模块日志查询摘录；T-OL03；静态注解清单 |
| **G8-2 脱敏与防泄漏** | 登录/注册/重置口令/更新手机号日志的 `requestParam` 中敏感键为 `***`、手机号中间四位为 `****`；不含明文口令、登录返回 token、sessionKey、accessKey/secretKey；`operation_log` 全文无响应体/堆栈 | T-OL04 脱敏 SQL 扫描与摘录；T-OL08 reason 记录；代码核对不序列化 response |
| **G8-3 日志查询接口** | admin 查询 200/code=0，筛选（module/operationType/userId/status/keyword/时间范围）与独立 SQL 一致，分页/排序/边界校验（pageSize=101、非法 type/status、start>end →40000）；匿名 40100、学生 40101；`operation_log` 无删除/修改接口 | T-OL01、T-OL05；`api-docs-after.json` 原始 62 键/业务 60；`operation_log` 方法清单静态核对 |
| **G8-4 看板总览** | 4 字段 `userCount/activityCount/signUpCount/totalCredit` 与独立标量 SQL 逐字段相等；夹具前后差值符合预期（only active / status IN (0,1,3) / 逻辑删除排除） | `DashboardServiceTest`；T-OL06 与 Q2 SQL 对账 |
| **G8-5 趋势接口** | 缺省 7 天、days=1/3/30 返回对应长度；日期升序、连续补零、含今天；非法 `0/31/-1/abc` →40000；每日 `activityCount/signUpCount` 与独立 `GROUP BY DATE(createTime)`（仅有效行）逐日一致 | `DashboardServiceTest`；T-OL07；Q3 SQL 对账 |
| **G8-6 TD-18 闭环** | `/activityCheckIn/manual` 与 `/invalid` 携带 `reason` 时日志含操作人 + `reason` + 目标 + 状态语义；不带 `reason` 仍成功且日志为空；`reason` >255 →40000 且业务状态不变；既有签到业务语义与错误码不回归 | T-OL08；R4 回归用例全通过；根 plan TD-18 在 build 后标记关闭 |
| **G8-7 工程、对账与清理** | 全量 `mvn test` 0 Failures/0 Errors（预计 64～65 = 63～64 执行 + 1 既有 skip）；`mvn package` 成功；jar 冷启动成功；Q1–Q6 对账全过；R7 业务夹具残留 0；`operation_log` 保留行数与脱敏复扫登记；冻结文件 SHA256 不变；凭据复扫 0；8101 FREE；MySQL/Redis 存活 | surefire 日志、package 日志、Q1–Q6 输出、T-OL09、§7 清理记录、合规检索 |
| **G8-8 三件套与根 plan** | 同前缀 task 全部勾选；build 章节完整（含 DV/TD、交接、证据索引）；根 plan 回写 **v2.7** 十处无旧口径残留 | task/build 文件；根 plan v2.7；自检 grep |

### 1.3 不在本阶段范围

- R8 小程序登录/手机号解密、`user.miniOpenId/unionId/mpOpenId` 与微信域接口；
- 前端/小程序页面、ECharts、导出看板或日志 Excel；
- 日志归档/清理任务、日志物理删除、操作日志修改接口；
- 更复杂统计维度（分类分布、学院分布、活跃用户 UV、留存等）；
- 修改既有 57 个接口业务语义；新增 ErrorCode；新增依赖；DDL/索引改动；修改 `sql/create_table.sql`；
- 通知/评价/签到/学分业务规则调整与 TD-19/TD-20 结构性治理（仍归 R9）。

---

## 2. 现状实测与交接结论（2026-12-18 开工前只读核对）

### 2.1 工程与运行基线

- 根 plan 版本 **v2.6**（R6 已完成、G7 达成、下一步 R7）；根 plan §8 已明确 R7 权威范围为 plan-backend M9，不是前端联调。
- `git log --oneline -3` 与 `git status --short` 实测见 build 开工记录；根目录 `plan.md` 在 git 中为未跟踪状态（历史惯例，不因本次 plan 改变）。
- `doc/2026-12-18/` 当前仅本次新建 plan；`doc/2026-12-17/` R6 三件套齐备，不修改。
- 端口：8101 无 LISTENING；MySQL（3306/33060）PID **8016**、便携 Redis（6379）PID **27000** 存活，禁止停止。
- JDK：`C:\Users\joel\.jdks\corretto-1.8.0_514`；命令须 `export JAVA_HOME=...` 后使用 `./mvnw.cmd`，不跑 `mvn clean`。

### 2.2 数据库基线（`casp_db`）

- `operation_log` 表结构（`SHOW COLUMNS` 实测，与 `sql/create_table.sql` 一致）：`id BIGINT PK`、`userId BIGINT NULL(MUL)`、`userName VARCHAR(64) NULL`、`operationType VARCHAR(32) NOT NULL(MUL)`、`module VARCHAR(64) NULL(MUL)`、`targetId VARCHAR(100) NULL`、`description VARCHAR(512) NULL`、`requestMethod VARCHAR(16) NULL`、`requestUrl VARCHAR(512) NULL`、`requestParam TEXT NULL`、`ipAddress VARCHAR(64) NULL`、`status TINYINT NOT NULL DEFAULT 1`、`errorMsg VARCHAR(1024) NULL`、`costTime BIGINT NULL DEFAULT 0`、`operationTime DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP(MUL)`、`createTime DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP`；**无 `deleteTime`/`updateTime`**。
- 行数与关键基线：`operation_log=0`；活跃 user=4（保留账号 id=1/4/5，另有既有种子用户）；活跃 activity=2（种子 1/2）；activity_sign_up / activity_check_in / student_credit_record / activity_feedback 有效行均为 0；notification alive=426（R6 Q9 恢复后基线，任何 R7 测试不得误删/误改 isRead/readTime）。
- R6 物理保留行：notification 本轮新增 609（alive=0）、activity_feedback 3、student_credit_record 1、activity_check_in 2、activity_sign_up 8、activity 3、R6 临时用户 4；R7 不得复活/复用 R6 活动 id 410/411/412、R5 活动 256/257 及相关物理行（TD-20 秒级 deleteTime 撞键）。
- 表名核对：`user`、`activity_category`、`activity`、`activity_sign_up`、`activity_check_in`、`student_credit_record`、`activity_feedback`、`notification`、`operation_log` 共 9 张；`sql/create_table.sql` 只读不改。

### 2.3 代码与接口基线

- Controller 10 个、业务接口 57；`/v2/api-docs` 原始 59 键（扣 `/api/`、`/api/setMenu`）；`/v3/api-docs` 实测 404（DV-R6-01），R7 继续用 `/v2/api-docs`。
- 现有 `model/entity/OperationLog.java` 已按 camelCase 对应表字段，无 `@TableLogic`；`mapper/OperationLogMapper.java` 继承 `BaseMapper<OperationLog>`；尚无 `OperationLogService`、注解、切面、查询接口与看板接口。
- `annotation/` 目前仅 `AuthCheck`；`aop/` 有 `LogInterceptor`、`AuthInterceptor`、`LoginTokenInterceptor`；`AuthInterceptor` 与 `LogInterceptor` 未显式指定 `@Order`（默认最低优先级），新切面可用 `@Order(1)` 包在最外层。
- `application.yml`：`map-underscore-to-camel-case: false`、全局逻辑删除字段 `deleteTime`（仅实体含该字段时生效，`OperationLog` 实体无此字段）；`MyBatisPlusConfig` 已启用分页插件；`context-path=/api`、端口 8101；Redis database 2；`session.store-type=none`。
- `ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES = [0,1,3]`（第 91 行），`FEEDBACK_ELIGIBLE_SIGN_UP_STATUSES = [1,3]`（第 113 行）。
- `ActivityCheckInController`：`/manual` 入参 `ManualCheckInRequest(activityId,userId,type)`；`/invalid` 入参通用 `IdRequest(id)`；`ActivityCheckInService.invalidCheckIn(IdRequest, User)` 已存在并被 R4 测试调用。
- `UserServiceImpl`：`getLoginUserPermitNull(HttpServletRequest)` 可安全解析登录用户；登录成功返回 `LoginUserVO`（含 `id/userName/userPhone/loginToken`，禁止整体入库）。
- `SqlUtils.validSortField` 仅做字符黑名单，不足以约束日志排序，需在服务层用 R7 显式白名单。
- 既有 12 个测试类（均在 `src/test/java`），无 MockMvc 用例；`CosManagerTest` 为唯一既有 skip。

### 2.4 上游交接接收

- R6 6 类业务通知：改期（活动编辑）、扫码签到、补签、作废签到、爽约（Job，无 HTTP）、学分发放；`bizType="activity"`、`bizId=activityId`；通知写端点 4 个（read/read/all/delete/send），评价写端点 2 个（add/delete）。
- R6 40319 只定义不抛出；评价 `addFeedback` 锁内当前读 + DuplicateKey 兜底；admin 群发 1–200 去重并过滤存活用户；通知清理必须带 `bizType="activity"` + 本轮 bizId（DV-R6-05）。
- TD-18：补签 `/manual` 与作废 `/invalid` 缺操作人 + 原因审计，R7 以 `operation_log` 承接，零 DDL 边界已在本 plan D-5 设计为可选 `reason` 扩展。
- TD-19/TD-20 仍开放归 R9；R7 不新增可空 `deleteTime` 唯一键场景；若测试/夹具触发删除重建，沿用 R6 的秒级错开或仅单次逻辑删除策略。
- R7 权威范围：plan-backend M9 `@OperationLog` 切面、日志查询、看板统计，不是前端联调。

---

## 3. 技术方案

### 3.1 `@OperationLog` 注解与 `OperationLogAspect`

新增 `annotation/OperationLog.java`：

- `@Target(METHOD)`、`@Retention(RUNTIME)`、`@Documented`；
- 属性：`String module() default ""`（≤64）、`String operationType()`（对应 `OperationTypeEnum` 英文名）、`String description() default ""`（≤512）、`String targetIdField() default ""`（可选 DTO 字段名，如 `bizId`）；
- 不添加方法参数级注解；不改任何现有公共类签名。

新增 `aop/OperationLogAspect.java`（`@Aspect`、`@Component`、`@Slf4j`、`@Order(1)`）：

1. `@Around("@annotation(operationLog)")`（同时通过 `MethodSignature` 取 Controller 方法与注解）。
2. 请求上下文：优先从当前 `RequestContextHolder` 取 `HttpServletRequest`；取 `requestMethod`（`getMethod()`）、`requestUrl`（`getRequestURI()`）、`ipAddress`（`NetUtils.getIpAddress`）；无请求上下文时（非 Web 场景）字段留空但日志仍可落库。
3. 操作人解析：`UserService.getLoginUserPermitNull(request)` 成功则取 `id`（`userId`）、`userAccount`（`userName`）或实体对应字段；为空时在 `proceed()` 返回后，如果返回对象是 `BaseResponse` 且 `data` 为 `LoginUserVO`，只读取 `id`/`userName` 回填（不序列化 response）。
4. `proceed()`：记录 `start=System.currentTimeMillis()`；成功则 `status=1`；捕获 `Throwable` 设置 `status=0`、`errorMsg = truncate(根因 message, 1024)`，**记录日志后原样重抛**；`costTime = max(0, end-start)`。
5. targetId 解析按 D-4 固定顺序，统一 `truncate(String.valueOf(id), 100)`；解析不到为 null。
6. 请求参数：遍历 `joinPoint.getArgs()`，跳过 `HttpServletRequest`/`HttpServletResponse`/`MultipartFile` 等不可序列化对象，用 Jackson `ObjectMapper.writeValueAsString` 序列化（序列化异常则退化为 `toString` 并截断），再经脱敏与最长 4000 字符截断；**永远不序列化返回值或异常堆栈**。
7. 日志写入：构造 `OperationLog` 实体，`operationTime`/`createTime` 留空由数据库默认值写入（或显式 `new Date()` 均可，以 build 实测为准；测试断言用时间范围容差）；调用 `operationLogService.saveOperationLog(operationLog)` 或 mapper `insert`；**整段写入 try-catch**，异常只 `log.error` 不影响业务。`OperationLogService` 不暴露 update/delete 业务方法。
8. 模块/类型常量：新增 `model/enums/OperationTypeEnum`（`CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT`，含 `fromValue` 严格匹配），供注解与查询校验共用；注解里用字符串字面量，避免注解引用枚举的编译期限制。

### 3.2 埋点矩阵（8 个 Controller，33 个写/管理端点）

| Controller | module | 埋点方法与 operationType | 数量 |
| --- | --- | --- | --: |
| `UserController` | `user` | `register`(CREATE)、`login`(LOGIN)、`logout`(LOGOUT)、`addUser`(CREATE)、`deleteUser`(DELETE)、`updateUser`(UPDATE)、`resetPassword`(UPDATE)、`banUser`(UPDATE)、`updateMyUser`(UPDATE) | 9 |
| `ActivityCategoryController` | `category` | `addCategory`(CREATE)、`updateCategory`(UPDATE)、`deleteCategory`(DELETE) | 3 |
| `ActivityController` | `activity` | `addActivity`(CREATE)、`editActivity`(UPDATE)、`deleteActivity`(DELETE)、`auditActivity`(AUDIT)、`cancelActivity`(UPDATE)、`recountActivity`(UPDATE) | 6 |
| `ActivitySignUpController` | `signup` | `addSignUp`(CREATE)、`cancelSignUp`(UPDATE)、`auditSignUp`(AUDIT)、`exportSignUp`(EXPORT) | 4 |
| `ActivityCheckInController` | `checkin` | `doCheckIn`(CREATE)、`manualCheckIn`(CREATE，`targetIdField="activityId"`)、`invalidCheckIn`(UPDATE) | 3 |
| `StudentCreditController` | `credit` | `grantCredit`(CREATE)、`exportCredit`(EXPORT) | 2 |
| `ActivityFeedbackController` | `feedback` | `addFeedback`(CREATE，覆写时同一 targetId)、`deleteFeedback`(DELETE) | 2 |
| `NotificationController` | `notification` | `readNotification`(UPDATE)、`readAllNotification`(UPDATE)、`deleteNotification`(DELETE)、`sendNotification`(CREATE，`targetIdField="bizId"`) | 4 |
| **合计** | — | — | **33** |

- description 文案同时表达业务语义，例如：签到补签「管理员补签（报名 1→3；签到 checkInType=4/status=3）」、作废「作废签到（签到 1/2/3→4；报名 3→1）」、评价新增「提交/覆写活动评价」、群发「管理员群发通知（去重 1–200）」、用户重置口令「重置用户口令（隐藏敏感参数）」等。
- `login`：成功时从返回值只取 id/userName；失败时 userId/userName 保持 null、status=0，便于追溯失败登录；`requestParam` 中口令字段必须 `***`。
- 不埋点接口：所有查询/只读列表/计数/详情/签到码获取、文件上传、`/api/setMenu`、`/wx/**`；通知 6 类触发不单独写叶子日志（解释见 D-3）。
- 静态核对：`grep -R "@OperationLog" src/main/java/.../controller | wc -l` 必须=33；逐文件映射与上表一致。

### 3.3 日志分页查询

- 新增 `controller/OperationLogController.java`（`@RequestMapping("/operationLog")`），`@PostMapping("/list/page")` + `@AuthCheck(mustRole = ADMIN_ROLE)`，返回 `BaseResponse<Page<OperationLog>>`；Controller 只做参数非空检查并调 Service。
- 新增 `OperationLogQueryRequest extends PageRequest`：字段与校验见 D-6；无 userId 注入漏洞（这是管理端，显式允许按 `userId` 精确过滤）。
- 新增 `OperationLogService`/`Impl`（继承 `IService<OperationLog>`）：仅定义 `Page<OperationLog> listOperationLogPage(OperationLogQueryRequest request)` 与 `boolean saveOperationLog(OperationLog operationLog)`（切面落库用）；不新增 update/delete 业务方法，不覆盖 removeById 等外露到 Controller。
- 查询实现：MyBatis-Plus `QueryWrapper` + `Page`，条件按字段精确/范围/OR LIKE；排序字段经白名单映射（`operationTime`/`createTime`/`id`/`costTime`），否则回落 `operationTime desc, id desc`；不写自定义 XML；不触碰逻辑删除字段（实体无 `deleteTime`）。`keyword` 为绑定参数 LIKE，无 SQL 拼接；trim 后长度>100 返回 40000。

### 3.4 看板总览与趋势

- 新增 `controller/DashboardController.java`（`@RequestMapping("/dashboard")`，两个 `@GetMapping` + `@AuthCheck(mustRole = ADMIN_ROLE)`）：
  - `GET /dashboard/overview` → `BaseResponse<DashboardOverviewVO>`；
  - `GET /dashboard/activity/trend?days=7`（`@RequestParam(value="days", required=false) String days`）→ `BaseResponse<List<TrendVO>>`；Controller 只传参，解析/校验在 Service。
- 新增 `DashboardOverviewVO`：`Long userCount`、`Long activityCount`、`Long signUpCount`、`BigDecimal totalCredit`（中文 Javadoc 注明口径与有效行）。
- 新增 `TrendVO`：`String date`（`yyyy-MM-dd`）、`Long activityCount`、`Long signUpCount`（默认 `0L`，服务层保证每日两值均非 null）。
- 新增 `DashboardService`/`DashboardServiceImpl`：
  - `getOverview()`：`userService.count()`（MP 自动 `deleteTime IS NULL`）、`activityService.count()`、`activitySignUpService.count(活动报名 QueryWrapper in status [0,1,3])`、`studentCreditRecordMapper.selectTotalCredit()`（XML 标量 `CAST(IFNULL(SUM(credit), 0) AS DECIMAL(10,2))`，显式 `deleteTime IS NULL`）；均为单表标量，无 JOIN。
  - `getActivityTrend(String days)`：解析并校验 1～30（缺省 7）；用 `LocalDate.now(ZoneId.of("Asia/Shanghai"))` 生成从 `today-(days-1)` 到 `today` 的有序日期；窗口起点 `today-(days-1) 00:00:00`，终点次日 `00:00:00`（左闭右开）；分别调用 `activityMapper.countDailyCreated(start,end)`（`activity`，`deleteTime IS NULL`，`DATE_FORMAT(createTime,'%Y-%m-%d')` 分组）与 `activitySignUpMapper.countDailyEffective(start,end)`（`activity_sign_up`，`deleteTime IS NULL AND status IN (0,1,3)` 分组），把结果 Map 化后按日期升序补零合并；禁止在 SQL 中 JOIN 多表产生扇出。
  - 新增 3 个 Mapper 方法 + 3 个 XML 片段：`ActivityMapper.countDailyCreated` / `ActivitySignUpMapper.countDailyEffective` 返回 `List<TrendVO>`（XML 别名 `date` + 对应 count 字段；或等价内部 `DailyCountVO`，实现时二选一但必须保证 `TrendVO` 两字段非 null）；`StudentCreditRecordMapper.selectTotalCredit` 返回 `BigDecimal`。XML 只使用 `#{}`、显式 `deleteTime IS NULL`、无 JOIN、列名驼峰与项目一致。

### 3.5 TD-18 `reason` 扩展（零 DDL）

- `ManualCheckInRequest` 新增 `private String reason;`（中文 Javadoc：可选补签原因，仅用于操作审计，不落签到/报名表；trim 后空置 null；>255 字符 40000）。
- 新增 `model/dto/checkin/CheckInInvalidRequest extends IdRequest`，新增 `private String reason;`（同规则）；`ActivityCheckInController.invalidCheckIn(@RequestBody CheckInInvalidRequest, HttpServletRequest)` 传入 `activityCheckInService.invalidCheckIn(checkInInvalidRequest, loginUser)`（多态兼容原 `IdRequest` 参数）。
- `ActivityCheckInServiceImpl`：`manualCheckIn` 与 `invalidCheckIn` 在既有参数校验前/后统一校验 `reason`（若为 `CheckInInvalidRequest` 则取其 reason；trim 空→null；长度>255 → `PARAMS_ERROR` 40000）；不改任何签到/报名 SQL、状态流转、通知发送时机与错误码；`reason` 不写入 `activity_check_in`、`activity_sign_up`、`notification`。
- 审计验证：`/manual`、`/invalid` 的 `operation_log.requestParam` 含 `userId`、`reason`、目标 id；`description` 写明前后状态语义（见 §3.2）；无 reason 请求日志中 reason 缺省/null 且业务成功。TD-18 在 R7 build 中依据 T-OL08/T-OL02-e 证据关闭。

### 3.6 脱敏与安全边界

- 敏感键集合：`password`、`userPassword`、`checkPassword`、`oldPassword`、`newPassword`、`confirmPassword`、`loginToken`、`token`、`sessionKey`、`session_key`、`accessKey`、`secretKey`、`authorization`（大小写不敏感匹配 JSON 字段名）；值统一 `***`。
- 手机号：字段名含 `phone`/`mobile` 的字符串值中间四位打码；12→`138****5678` 形态；同时兜底替换 11 位大陆手机号模式（`(?<!\d)(1[3-9]\d)\d{4}(\d{4})(?!\d)` → `$1****$2`），避免嵌套在文本中的手机号泄漏。
- 长度保护：`requestParam` ≤4000 字符（截断后缀 `...[truncated]`）；`description` 512、`errorMsg` 1024、`requestUrl` 512、`targetId` 100、`module` 64、`userName` 64、`ipAddress` 64；全部截断 UTF-16 安全子串，不允许因超长导致 SQL 异常。
- 不记录：响应体（`login` 的 `loginToken` 绝不入库）、请求头原文、Authorization、Cookie、异常堆栈、文件二进制。
- 凭据清理沿用 R6：HTTP 登录响应/token 临时文件只在 `target/r7-http/` 临时保存，收尾删除并全文复扫 0。

---

## 4. 改动面（文件级）

### 4.1 新增文件（15 个，其中主代码 13 + 测试 2）

| # | 文件 | 说明 |
| --: | --- | --- |
| 1 | `src/main/java/com/yupi/springbootinit/annotation/OperationLog.java` | 审计注解（module/operationType/description/targetIdField） |
| 2 | `src/main/java/com/yupi/springbootinit/aop/OperationLogAspect.java` | `@Order(1)` 环绕切面：取用户/请求、脱敏、耗时、失败记录与原样重抛、独立落库 |
| 3 | `src/main/java/com/yupi/springbootinit/model/enums/OperationTypeEnum.java` | 7 种操作类型常量与严格解析 |
| 4 | `src/main/java/com/yupi/springbootinit/model/dto/operationlog/OperationLogQueryRequest.java` | 日志查询条件（继承 PageRequest）+ `valid` 校验辅助 |
| 5 | `src/main/java/com/yupi/springbootinit/model/vo/DashboardOverviewVO.java` | 看板总览 4 字段 VO |
| 6 | `src/main/java/com/yupi/springbootinit/model/vo/TrendVO.java` | 趋势日粒度 VO |
| 7 | `src/main/java/com/yupi/springbootinit/service/OperationLogService.java` | 日志查询 + 切面落库方法（不暴露删除/修改） |
| 8 | `src/main/java/com/yupi/springbootinit/service/impl/OperationLogServiceImpl.java` | 日志分页查询实现 |
| 9 | `src/main/java/com/yupi/springbootinit/service/DashboardService.java` | 看板服务接口 |
| 10 | `src/main/java/com/yupi/springbootinit/service/impl/DashboardServiceImpl.java` | 总览/趋势口径实现 |
| 11 | `src/main/java/com/yupi/springbootinit/controller/OperationLogController.java` | `POST /operationLog/list/page`（admin） |
| 12 | `src/main/java/com/yupi/springbootinit/controller/DashboardController.java` | `GET /dashboard/overview`、`GET /dashboard/activity/trend`（admin） |
| 13 | `src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInInvalidRequest.java` | 作废签到请求（继承 `IdRequest`，追加可选 `reason`） |
| 14 | `src/test/java/com/yupi/springbootinit/service/OperationLogServiceTest.java` | 切面成功/失败/脱敏/登录/分页校验 5 用例 |
| 15 | `src/test/java/com/yupi/springbootinit/service/DashboardServiceTest.java` | 总览/趋势/边界/有效行过滤 4～5 用例 |

### 4.2 修改既有文件（16 个）

| 类别 | 文件 | 改动 |
| --- | --- | --- |
| Controller（8） | `controller/UserController.java` | 9 个写方法加 `@OperationLog` |
| | `controller/ActivityCategoryController.java` | 3 个写方法加注解 |
| | `controller/ActivityController.java` | 6 个写方法加注解 |
| | `controller/ActivitySignUpController.java` | 4 个写方法加注解 |
| | `controller/ActivityCheckInController.java` | 3 个写方法加注解；`invalidCheckIn` 入参改 `CheckInInvalidRequest` |
| | `controller/StudentCreditController.java` | 2 个写/导出方法加注解 |
| | `controller/ActivityFeedbackController.java` | 2 个写方法加注解 |
| | `controller/NotificationController.java` | 4 个写方法加注解 |
| DTO（1） | `model/dto/checkin/ManualCheckInRequest.java` | 追加可选 `reason` 字段与 Javadoc（不改变既有字段/JSON 兼容） |
| Service Impl（1） | `service/impl/ActivityCheckInServiceImpl.java` | 补签/作废 `reason` trim + 长度校验（>255 →40000），不改业务状态/事务/通知 |
| Mapper 接口（3） | `mapper/ActivityMapper.java` | 追加 `countDailyCreated(@Param("startTime") Date startTime, @Param("endTime") Date endTime)` |
| | `mapper/ActivitySignUpMapper.java` | 追加 `countDailyEffective(...)` |
| | `mapper/StudentCreditRecordMapper.java` | 追加 `selectTotalCredit()` |
| Mapper XML（3） | `resources/mapper/ActivityMapper.xml` | 追加单表分日聚合 SQL（`deleteTime IS NULL`、`#{}`、无 JOIN） |
| | `resources/mapper/ActivitySignUpMapper.xml` | 追加分日有效报名聚合 SQL（`status IN (0,1,3)`） |
| | `resources/mapper/StudentCreditRecordMapper.xml` | 追加 `selectTotalCredit` 标量 SQL（`CAST(IFNULL(SUM(credit),0) AS DECIMAL(10,2))`、`deleteTime IS NULL`） |

### 4.3 明确不修改（冻结/只读）

- `pom.xml`、`application.yml`/`application-dev.yml`、启动类、`GlobalExceptionHandler`、`LogInterceptor`、`AuthInterceptor`、`LoginTokenInterceptor`、`MyBatisPlusConfig`、`JacksonConfig`（如存在）等配置/基础设施；
- `sql/create_table.sql` 与任何 DDL/索引；`model/entity/OperationLog.java`、`mapper/OperationLogMapper.java`（只读复用，不添加删除/修改方法）；
- 既有 Controller 业务代码（除注解与 D-5 入参类型外）；既有 Service 业务逻辑（除 `ActivityCheckInServiceImpl` reason 校验外）；R6 通知/评价/签到/学分/名额状态机与错误码；
- `doc/2026_12_16/` 归档、R6 三件套、根 plan §0–§8 现有已完成阶段内容（v2.7 只按规程回写）。

---

## 5. 数据、SQL 与清理口径

### 5.1 关键 SQL 口径（供 R7 实现与独立验算）

- 总览（四条独立标量，禁止 JOIN）：
  - `SELECT COUNT(*) FROM user WHERE deleteTime IS NULL;`
  - `SELECT COUNT(*) FROM activity WHERE deleteTime IS NULL;`
  - `SELECT COUNT(*) FROM activity_sign_up WHERE deleteTime IS NULL AND status IN (0,1,3);`
  - `SELECT CAST(IFNULL(SUM(credit), 0) AS DECIMAL(10,2)) FROM student_credit_record WHERE deleteTime IS NULL;`
- 趋势（左闭右开 `[start, end)`，`DATE_FORMAT(createTime,'%Y-%m-%d')`）：
  - `SELECT DATE_FORMAT(createTime,'%Y-%m-%d') AS date, COUNT(*) AS activityCount FROM activity WHERE deleteTime IS NULL AND createTime >= #{startTime} AND createTime < #{endTime} GROUP BY DATE_FORMAT(createTime,'%Y-%m-%d');`
  - `SELECT DATE_FORMAT(createTime,'%Y-%m-%d') AS date, COUNT(*) AS signUpCount FROM activity_sign_up WHERE deleteTime IS NULL AND status IN (0,1,3) AND createTime >= #{startTime} AND createTime < #{endTime} GROUP BY DATE_FORMAT(createTime,'%Y-%m-%d');`
- 日志查询：单表 `operation_log`，按 D-6 条件；无逻辑删除条件（表无 deleteTime）；不执行任何 `UPDATE/DELETE operation_log`。
- 指标口径与 R6 通知一致：有效报名状态 `[0,1,3]`（待审核/已通过/已签到）；已取消 2、爽约 4、驳回 5 与逻辑删除行不计入。
- 时间与日期：应用本地时区 `Asia/Shanghai`；`createTime` 为 `DATETIME`；测试回拨 `createTime` 仅允许 `UPDATE activity SET createTime=... WHERE id IN (R7 自建 id) AND activityTitle LIKE 'R7-%'`（同理 signup 按备注/自建 id + 关联 R7 活动），不得更新保留账号/R6 基线行。

### 5.2 数据保留与清理策略

- **`operation_log`（D-8）**：开工 0 行；测试与 HTTP 取证新增行永久保留，不 UPDATE/DELETE；build 记录终态行数、按 module/operationType 分组计数、status 分布与脱敏复扫 0 明文。R7 残留扫描豁免该表并显式说明原因（append-only 审计表无 deleteTime）。
- **其余 R7 业务夹具**：全部 `R7-`/`r7` 前缀 + `nanoTime`，创建后记录主键 id 清单到 `target/r7-http/T-OL10-fixture-ids.txt`；清理走接口逻辑删除或 `UPDATE ... SET deleteTime=NOW() WHERE id IN (...) AND 前缀条件`；先用同条件 `SELECT COUNT(*)` 记录待清理数，再记录 affected，最后残留扫描 7 张表有效 R7 行为 0；物理行保留。
- **只读保护**：user id=1/4/5 与既有活跃种子用户（4 个有效用户）、activity 种子 1/2 不删不改密；notification 基线 426 行不被 R7 清理或断言触碰；不复活 R6 已删物理行/活动 id。
- **R6 历史物理行与 R5 行**：不新增、不修改、不复用；趋势对账计入当前活跃行（种子活动 2 条 createTime 可能落在近 7 天/30 天窗口，T-OL07 需按实际窗口基线核对，不能硬编码总数为仅夹具数）。
- 收尾端口/进程：只停止 R7 自建 jar；禁止停止 MySQL/Redis；凭据临时文件用 `DeleteFile` 清理并复扫字面值。

### 5.3 Q1–Q6 独立对账（T-OL09 产出）

| 编号 | 对账项 | 判据 |
| --- | --- | --- |
| **Q1** | 埋点覆盖与调用计数 | 静态 `@OperationLog` 注解数=33；HTTP 审计矩阵（T-OL02）逐模块命中日志；对矩阵内调用逐项按时间窗 + marker 核对恰好产生对应条数（失败请求亦产生一条），无漏记/重复记 |
| **Q2** | 总览与 SQL | `GET /dashboard/overview` 四字段与 §5.1 四条标量 SQL 逐字段相等（API 的 Long 按字符串比较，`totalCredit` 数值比较）；夹具前后增量符合预期 |
| **Q3** | 趋势与 SQL | 对 days=7（以及 days=1/3/30）窗口内每日两指标与 §5.1 两条 GROUP BY SQL 逐日相等；日期连续补零、升序、含今天；已删除/取消/爽约/驳回行不计入 |
| **Q4** | 日志完整性与脱敏 | R7 新增日志 `operationType` 属于 7 枚举且非空、`status IN (0,1)`、`costTime >= 0`、HTTP 调用 `ipAddress` 非空；`operation_log` 全表（含保留行）requestParam/errorMsg 明文凭据/Token/手机号全号扫描为 0；无响应体入库 |
| **Q5** | 清理与保留终态 | 7 张业务表 R7 有效残留全 0；`operation_log` 保留行数 = Q1 统计总数 + 测试日志数，且与开工 0 基线差值可解释；notification alive 仍=426、基线 426 行 `isRead/readTime` 未变；保留账号 4 个有效用户未变 |
| **Q6** | Schema 与接口边界 | `SHOW COLUMNS FROM operation_log` 与开工基线逐列一致（无 deleteTime/updateTime、无 DDL）；api-docs 原始 59→62、业务 57→60 且只多 3 个新路径；无 operation_log 删除/修改路径；代码检索无 `deleteById/removeById/delete(QueryWrapper)/deleteByMap` 作用于 `operation_log` |

---

## 6. 测试与取证计划

### 6.1 自动化测试（新增 2 类，预计 9–10 用例）

| 测试类 | 用例 | 关键断言 |
| --- | --- | --- |
| `OperationLogServiceTest`（`@SpringBootTest`） | **OL-T1** 成功写审计 | 通过 Controller 代理调用带注解的分类新增（`R7-UT-` 唯一 code/name）；断言 `operation_log` 新增行 module=category、operationType=CREATE、status=1、userId=1、userName=admin、targetId=新 id、requestMethod/requestUrl/ipAddress 非空、costTime≥0、description 正确、requestParam 含唯一 code；逻辑删除清理分类夹具 |
| | **OL-T2** 失败写审计与原样重抛 | 调用带注解的删除不存在分类/活动，断言抛 `BusinessException(40400)`；日志行 status=0、errorMsg 非空、costTime≥0；无业务行残留 |
| | **OL-T3** 登录日志与 token 不入库 | 注册 R7 临时用户 → 登录成功；断言 LOGIN 日志 userId/userName/targetId 正确，requestParam 含 `***` 且不含明文口令，整行不含 `loginToken` 字段/值；逻辑删除临时用户 |
| | **OL-T4** 脱敏与手机号打码 | 用 R7 临时用户调用更新个人信息（含手机号与敏感字段）或重置口令；断言 requestParam 中口令 `***`、手机号 `138****xxxx` 且无明文；清理临时用户 |
| | **OL-T5** 查询过滤/排序/边界 | 基于 OL-T1 生成日志按 module/operationType/userId/status/keyword/targetId 过滤命中；`pageSize=101`、非法 operationType/status、keyword>100 返回 40000；默认排序 `operationTime desc,id desc`；结果来自真实表 |
| `DashboardServiceTest`（`@SpringBootTest`） | **D-T1** 总览与独立 SQL | 记录基线后插入 R7 夹具（临时有效用户、活动、status 0/1/3 报名各一 + status 2/4 各一、有效学分 2 行 + 已删除 1 行、已删除活动 1 行），断言 4 字段与独立 `JdbcTemplate` 标量 SQL 相等，且增量符合有效行口径；逻辑删除夹具 |
| | **D-T2** 趋势默认 7 天 | 插入当日/前 2 天/前 1 天 R7 活动与有效报名（JdbcTemplate 回拨 createTime），调用默认 days；断言返回 7 条、日期升序连续含今天、每日值与独立 GROUP BY SQL 相等；清理 |
| | **D-T3** 趋势边界与参数 | `days="1"/"3"/"30"` 返回对应长度；`"0"/"31"/"-1"/"abc"/"  "`→40000；结束日期=今天、首日=今天-(days-1) |
| | **D-T4** 有效行过滤 | 同一天创建有效活动 + 逻辑删除活动、有效报名 + 取消/爽约/驳回/删除报名，断言趋势只统计有效行、与 SQL 一致；清理 |
| | **D-T5**（可选）空窗口补零 | 若测试日窗口某日无数据，断言该日 `activityCount=0/signUpCount=0` 且仍占位；可并入 D-T2 |

- 测试隔离：`UserContext.set(1L)`/`UserContext.set(4L)` 后 `finally { UserContext.clear(); RequestContextHolder.resetRequestAttributes(); }`；所有夹具唯一 marker，`@AfterEach` 用定向 id 逻辑删除业务夹具并断言残留 0；`operation_log` 行不清理（D-8），断言按 marker/时间窗过滤。
- 注意测试会真实调用切面，可能受 Redis 登录态影响：优先使用 `UserContext` + `MockHttpServletRequest`，不依赖外部发放 token。
- 运行命令：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`（Git Bash 中 `export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`），定向 `./mvnw.cmd test -Dtest='OperationLogServiceTest,DashboardServiceTest'`，再全量 `./mvnw.cmd test`，记录 surefire 原始汇总；不得 `mvn clean`。

### 6.2 HTTP 取证计划（`target/r7-http/`，T-OL00～T-OL10）

| 编号 | 场景 | 关键步骤与断言 | 证据文件 |
| --- | --- | --- | --- |
| **T-OL00** | 冷启动、api-docs 基线与夹具登录 | 打包后启动 jar（记录 PID/日志）；抓 `/v2/api-docs`；原始键 59→**62**、业务 57→**60**，新键恰为 `/operationLog/list/page`、`/dashboard/overview`、`/dashboard/activity/trend`，既有键无变化；登录 admin/stu/temp 用户（token 不写入持久文档） | `T-OL00-api-docs-before/after.json`、键 diff、`api-docs-summary.txt`、启动日志 |
| **T-OL01** | 新接口鉴权矩阵 | 匿名访问 3 接口 → 40100；学生 token → 40101；admin → code=0；无 token 的 POST body 为空/非法仍先鉴权 | `T-OL01-auth-*.json` |
| **T-OL02** | 8 模块成功写操作审计矩阵 | 按 §3.2 对 33 个端点中的每个模块代表（尽量覆盖 33 个方法）：用户（注册/登录/登出/管理端新增/更新/重置/封禁/个人更新）、分类（增/改/删）、活动（增/改/审/取消/重算/删）、报名（报名/取消/审核/导出）、签到（扫码/补签/作废）、学分（发放/导出）、评价（新增/覆写/删除）、通知（read/read-all/delete/send）；每个模块以 `R7-HTTP-` 夹具执行，逐次查 `operation_log` 校验字段与状态=1；汇总成矩阵表（方法→日志 id/条数） | `T-OL02-*.json`、`T-OL02-audit-matrix.tsv` |
| **T-OL03** | 失败写操作审计 | 选至少 3 个业务失败场景（如删除不存在活动/分类 40400、非法参数 40000、非管理员/越权 40310 或 40101）；断言客户端错误码与既有语义一致，`operation_log` 新增 `status=0`、`errorMsg` 非空且无堆栈、无业务状态变化 | `T-OL03-*.json`、SQL 摘录 |
| **T-OL04** | 脱敏与凭据扫描 | 登录/注册/重置口令/更新手机号后 SQL 查询日志：敏感键 `***`、手机号中间四位打码；确认响应 token 未出现在 `operation_log`；全表 `operation_log` 扫描明文口令/Token/sessionKey/完整手机号 0 命中（脚本使用临时凭据变量，不落盘明文） | `T-OL04-mask-*.txt`、`T-OL04-scan.txt` |
| **T-OL05** | 日志分页查询 | admin 组合筛选（module/operationType/userId/status/keyword/startTime/endTime）、分页 pageSize=2/100、升序/降序/非法 sortField 回落、非法 type/status/pageSize=101/start>end →40000；结果与独立 SQL `SELECT COUNT(*) ...`/LIMIT 查询逐项核对 | `T-OL05-query-*.json`、`T-OL05-sql-compare.txt` |
| **T-OL06** | 看板总览 | 基线（4/2/0/0.00）与夹具后调用 `/dashboard/overview`；与 §5.1 四条标量 SQL 独立比对（Long 按 JSON 字符串比较）；字段类型/小数位检查 | `T-OL06-overview.json`、`T-OL06-sql.txt` |
| **T-OL07** | 趋势接口 | 缺省 days → 7 条升序含今天；days=1/3/30；`0/31/-1/abc` → 40000（非 50000）；用 R7 夹具活动/报名并经条件 UPDATE 回拨 createTime 到近 3 日不同日期，逐日与独立 GROUP BY SQL 比对，包含已删除/取消/爽约/驳回排除验证 | `T-OL07-trend-*.json`、`T-OL07-sql-groupby.txt` |
| **T-OL08** | TD-18 reason 与状态语义 | `/activityCheckIn/manual` 带 `reason="R7 补签原因"` → 日志 module=checkin、操作人 admin、requestParam 含 activityId/userId/reason、description 含报名 1→3/签到 4/3 语义；`/invalid` 带 reason → 日志含签到 1/2/3→4、报名 3→1 语义；无 reason 请求成功且日志 reason 为空；reason 长度 256 →40000 且签到状态未变；既有签到/报名/通知行为与 R4 回归用例一致 | `T-OL08-*.json`、SQL 摘录 |
| **T-OL09** | Q1–Q6 独立对账 | 执行 §5.3 全部 SQL/脚本，保存原始输出；核对 `operation_log` 保留行数与日志分布、脱敏全表扫描 0、7 张业务表 R7 残留 0、notification 基线 426 与 isRead/readTime 无变化、保留账号未变、schema 无变化 | `T-OL09-Q1-Q6-verify.txt` 及附属 SQL 文件 |
| **T-OL10** | 清理、合规、停机与凭据清理 | 7 张业务表逻辑清理：SELECT 待删→UPDATE affected→残留 0；`operation_log` 保留行数登记；冻结文件 SHA256 对比；`git status --short`；停止自建 jar，确认 8101 FREE；删除 token/登录响应/含口令请求体临时文件并复扫 0；确认 MySQL/Redis 仍存活 | `T-OL10-cleanup.txt`、`T-OL10-compliance.txt`、`T-OL10-env.txt` |

### 6.3 独立验算与静态核对清单

- 静态：`grep -R "@OperationLog(" controller | wc -l` =33 且方法清单与 §3.2 一致；`grep -R "delete.*OperationLog\|OperationLog.*delete\|removeById\|deleteById"` 确认无删除/修改操作日志的业务代码；`grep` 确认 `OperationLog` 实体无 `@TableLogic`、无 deleteTime。
- SQL：总览/趋势/日志查询用 mysql 客户端独立查询，不复用 Service 的 QueryWrapper 结果；对账文件保留查询语句与输出。
- 独立 API 文档：用 python/脚本统计 `/v2/api-docs` paths 键数与 `Api` 接口路径对比，确认 +3。
- 脱敏：非明文扫描使用临时环境变量注入口令/Token 字面值，避免明文写入证据文件；证据文件只保留布尔结果/掩码后的样本。

---

## 7. 风险、受控偏离预案与回滚

| 风险 | 影响 | 应对/预案 |
| --- | --- | --- |
| `@OperationLog` 与实体 `OperationLog` 同名 | 编译/导入冲突 | 切面用 `import com.yupi.springbootinit.model.entity.OperationLog` 与注解同文件全限定或分属包；Controller 只导入注解；编译阶段验证 |
| 切面与 `@AuthCheck`/`LogInterceptor` 顺序不确定 | 越权失败无日志或日志被重复包裹 | `@Order(1)` 置于最外层；T-OL01/T-OL03 验证失败也产生一条日志；若无法覆盖则登记 DV 并说明边界（不静默） |
| 日志落库失败影响业务 | 业务回滚/响应异常 | `finally` + 独立 try-catch，记录 error 日志；测试/HTTP 验证业务结果不受影响 |
| 登录返回 `loginToken` 泄漏 | 审计表泄露凭据 | 永不序列化返回值；登录只回填 userId/userName；T-OL04 全表扫描验证 |
| `Frame` 长参数/中文/特殊字符导致超长截断错误 | SQL 异常或乱码 | 统一 `truncate` 与 UTF-8 字符安全子串（按字符而非字节；或保守按字符截断到列宽内）；T-OL04/OL05 覆盖 |
| 趋势时区/跨日边界偏差 | 日统计不一致 | 统一 Asia/Shanghai、左闭右开区间、SQL 与 Java 同一 `yyyy-MM-dd`；T-OL07 在当天边界数据上比对 |
| 趋势测试回拨 `createTime` 误伤保留数据 | 破坏基线/R6 | UPDATE 必须带 `id IN R7 自建 id` + 前缀条件，先 SELECT 校验行数与标题前缀；清理后残留 0；Q6 校验种子未变 |
| `operation_log` 无法清理与「残留 0」要求冲突 | 门禁争议 | 已在 D-8 明确保留策略，build §7/Q5 显式登记保留行数与原因；不物理删除、不 DDL |
| 测试通过 Controller 代理触发切面失败（未代理/上下文缺失） | 切面测试失效 | 注入 Spring 代理 bean；用 `RequestContextHolder` 绑定 `MockHttpServletRequest`；若仍无法触发，退化为直接构造切面/显式代理测试并在 DV 登记，不能跳过审计断言 |
| TD-18 `reason` 扩展影响 R4 既有调用 | 编译/行为回归 | `CheckInInvalidRequest extends IdRequest` 保持 Service 签名；`reason` 可选、不写业务表；R4 现有测试与 R6 全量回归必须通过；>255 才 40000 |
| R6 历史数据/保留账号误改 | 数据回退、门禁失败 | 全部夹具带 `R7-` 前缀 + 新 id；禁止按 userId=4/5 批量清理；Q6 复核 notification 426 与 user 基线 |
| 新增 XML 语句/别名映射问题 | 趋势返回 null/映射失败 | 沿用 R6 XML 风格（显式 deleteTime、无 JOIN、仅 `#{}`），`TrendVO` 默认 0L，定向测试 D-T2/D-T4 覆盖 |

- 回滚：本阶段只有新增接口/注解/可选 `reason` 字段与 3 个 XML 查询，不改表结构、不改既有状态机；若需回滚，删除新增文件/恢复 16 个既有文件改动并重启旧 jar（保留数据库未受影响），但 `operation_log` 已产生的审计行按 D-8 保留且不会被回滚脚本修改。
- 受控偏离：实现中若被迫改变 D-0～D-12 中任一口径，按规程不涂改 task 原文，在对应行末追加「【受控偏离 · 以 DV-R7-NN 为准】…」，并在 build §9 与根 plan v2.7 §2.3/§9 登记；禁止静默偏离。

---

## 8. 验收命令与交付物

### 8.1 关键命令（Git Bash / PowerShell 等价）

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='OperationLogServiceTest,DashboardServiceTest'
./mvnw.cmd test
./mvnw.cmd package -DskipTests
MYSQL="/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe"
"$MYSQL" --login-path=casp --default-character-set=utf8mb4 casp_db -t -e "SELECT * FROM operation_log ORDER BY id DESC LIMIT 5;"
```

- 完整命中/断言命令由 task 逐条固化；证据统一落 `target/r7-http/`，日志落 `target/r7-*.log`，备份落 `target/r7-backup/`（Build 起始 `mysqldump`，记录字节数与 SHA256，先于任何写库）。
- 关键静态核对：

```bash
grep -R "@OperationLog(" src/main/java/com/yupi/springbootinit/controller | wc -l    # 期望 33
grep -R "TableLogic\|deleteTime" src/main/java/com/yupi/springbootinit/model/entity/OperationLog.java   # 期望无输出
```

### 8.2 本轮与后续交付物

- **本轮（Plan）**：仅本文档 `doc/2026-12-18/R7-audit-and-statistics-09-48-54-plan.md`；不写 task、不改代码、不写库。
- **批准后（Task）**：同前缀 `-task.md`，锁定 D-0～D-12。
- **完成后（Build）**：同前缀 `-build.md`（§0–§11，含 Q1–Q6、T-OL00～T-OL10、DV/TD、证据索引、R8 交接），task 全勾选，根 plan 回写 **v2.7**（表头/§2.1-§2.4/§3/§4/§7/§8/§9 十处），最终中文汇报。

### 8.3 审批提示

请确认本 plan 的 **D-0～D-12** 默认口径（尤其是 **D-5 可选 `reason` 契约扩展关闭 TD-18**、**D-7 看板仅统计有效行及有效报名状态 `[0,1,3]`**、**D-8 `operation_log` 追加保留不清理**、**D-3 埋点范围 33 个写端点**）。确认后我将按同前缀编写 task 并进入 R7 实现与取证；如对口径有调整，请指出编号，我会先更新 plan 再继续。
