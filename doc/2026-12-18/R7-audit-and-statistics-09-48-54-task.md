# R7 审计与统计阶段任务书（同前缀 task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R7 审计与统计**（M9，门禁 G8） |
| 主题前缀 | `R7-audit-and-statistics-09-48-54` |
| 落盘目录 | `doc/2026-12-18/` |
| 上游 | [R7 plan](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R7-audit-and-statistics-09-48-54-plan.md)（已获用户确认 D-0～D-12） |
| 入口基线 | 根 plan v2.6；业务接口 57（api-docs 原始 59 键）；全量测试 55（54 执行 + 1 skip）；`operation_log` 0 行；8101 FREE；MySQL PID 8016 / Redis PID 27000 |
| 出口门禁 | G8-1～G8-8 |

> **批准口径锁定（D-0～D-12，实现不得悄悄改变；被迫偏离时在本行末追加受控偏离并在 build §9 登记）**
> - D-0 零 DDL、零物理删除、R7 前缀+时间戳、逻辑清理、保护保留账号与 426 历史通知。
> - D-1 仅新增 3 个 admin 接口：`POST /operationLog/list/page`、`GET /dashboard/overview`、`GET /dashboard/activity/trend`；业务接口 57→60、api-docs 原始 59→62。
> - D-2 注解仅贴 Controller 写方法；切面 `@Order(1)`；失败记录后原样重抛；落库独立 try-catch 不影响业务；不序列化响应体。
> - D-3 埋点 33 个写/管理端点（8 个 Controller）；查询/上传/wx 不埋点；R6 业务通知触发点不写叶子日志。
> - D-4 操作人/ targetId 解析/脱敏规则（敏感键 `***`、手机号中四位 `****`、requestParam≤4000、errorMsg≤1024）。
> - D-5 TD-18：`ManualCheckInRequest` + `CheckInInvalidRequest extends IdRequest` 可选 `reason`，≤255，零 DDL，不落签到/报名表；`description` 写前后状态语义；Service 签名不变。
> - D-6 日志查询字段/校验/分页≤100/白名单排序/默认 `operationTime desc,id desc`/返回 `Page<OperationLog>`；无增改删接口。
> - D-7 看板仅有效行：userCount/activityCount 有效行、signUpCount 有效报名 status IN (0,1,3)、totalCredit 有效学分行 SUM 且无记录 0.00；趋势 days 缺省 7、1～30、非法字符/越界 40000，日期升序含今天补零，按 createTime 有效行统计。
> - D-8 `operation_log` 只追加不清理（无 deleteTime/不物理删除），R7 产生审计行保留并登记；其余业务夹具清理残留 0。
> - D-9 响应/错误码/手写校验/Long 字符串/不加 swagger；不改 GlobalExceptionHandler。
> - D-10 新增 2 测试类约 9–10 用例；Controller 代理 + MockHttpServletRequest 触发切面；T-OL00～T-OL10。
> - D-11 不改既有业务语义与冻结文件（pom/yml/启动类/拦截器/GlobalExceptionHandler/OperationLog 实体与 Mapper）。
> - D-12 build 后 task 全勾选、build §0–§11、根 plan 回写 v2.7、不 git commit。

## §0 实施顺序

```
T0 基线备份与只读记录
  → T1 常量/注解/枚举/DTO/VO
  → T2 切面与日志 Service
  → T3 看板 Service + Mapper/XML
  → T4 两个 Controller
  → T5 TD-18 reason 扩展
  → T6 8 个 Controller 埋点（33 端点）
  → T7 新增自动化测试（定向 → 全量）
  → T8 打包、jar 冷启动、api-docs 基线、T-OL00～T-OL08 HTTP 取证
  → T9 Q1–Q6 对账、R7 夹具逻辑清理、合规/冻结文件/凭据清理、停 jar
  → T10 写 build、勾选 task、回写根 plan v2.7、最终汇报
```

## §1 可勾选任务清单

### T0 开工备份与基线

- [x] T0.1 取时间戳执行 `mysqldump --login-path=casp --default-character-set=utf8mb4 --databases casp_db` 到 `target/r7-backup/casp_db-pre-r7-<HH-mm-ss>.sql`，记录字节数与 SHA256，备份先于任何写库；`target/r7-backup/` 留存不删。
- [x] T0.2 记录 `git log --oneline -3`、`git status --short` 基线到 `target/r7-http/T-OL00-baseline.txt`；记录 8101/MySQL/Redis 端口状态与 JDK 版本；确认 `doc/2026-12-18/` 已有 plan/task、`doc/2026-12-16/` 只读。
- [x] T0.3 记录 `operation_log` 空表 0 行与 `SHOW COLUMNS FROM operation_log` 基线到 `target/r7-http/T-OL00-schema-before.txt`；记录关键表有效行与保留账号、notification 426 基线。

### T1 注解、枚举、DTO、VO

- [x] T1.1 新增 `src/main/java/com/yupi/springbootinit/annotation/OperationLog.java`（`@Target(METHOD)`、`@Retention(RUNTIME)`、`@Documented`；属性 `module`、`operationType`、`description`、`targetIdField`；中文 Javadoc）。
- [x] T1.2 新增 `src/main/java/com/yupi/springbootinit/model/enums/OperationTypeEnum.java`（`CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT` + 严格解析方法；中文 Javadoc）。
- [x] T1.3 新增 `src/main/java/com/yupi/springbootinit/model/dto/operationlog/OperationLogQueryRequest.java`（继承 `PageRequest`；`userId/module/operationType/status/keyword/startTime/endTime`；手写 `valid` 校验方法；不加 Swagger 注解）。
- [x] T1.4 新增 `src/main/java/com/yupi/springbootinit/model/vo/DashboardOverviewVO.java` 与 `src/main/java/com/yupi/springbootinit/model/vo/TrendVO.java`（中文 Javadoc，`TrendVO` 计数字段默认 0L）。
- [x] T1.5 新增 `src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInInvalidRequest.java`（`extends IdRequest`，新增可空 `reason`）；修改 `ManualCheckInRequest.java` 追加可空 `reason`（保留既有字段/Javadoc 兼容）。

### T2 切面与日志 Service

- [x] T2.1 新增 `aop/OperationLogAspect.java`：`@Aspect @Component @Slf4j @Order(1)`，`@Around("@annotation(...)")`；从 `RequestContextHolder` 取请求，`NetUtils.getIpAddress`，`UserService.getLoginUserPermitNull` 取操作人；登录成功仅从 `BaseResponse<LoginUserVO>` 回填 id/userName 且不序列化响应体。
- [x] T2.2 切面 targetId 解析按 D-4 固定顺序（`targetIdField` → 参数 `getId()` → 返回值 data Number/含 id → 参数 `activityId/signUpId/bizId` → 登录用户 id → null）；`requestParam` Jackson 序列化跳过 Servlet/MultipartFile，脱敏（敏感键 `***`、手机号中四位 `****`）并截断 ≤4000；各字段按列宽截断；不存堆栈/响应体。
- [x] T2.3 切面异常与落库语义：成功 `status=1`，异常 `status=0`、`errorMsg` 截断 1024 后原样重抛；日志写入放 `finally` 独立 try-catch，写日志失败只 `log.error` 不影响业务；`operationTime/createTime` 由数据库默认或显式时间填充，`costTime≥0`。
- [x] T2.4 新增 `service/OperationLogService.java` 与 `service/impl/OperationLogServiceImpl.java`：`listOperationLogPage(OperationLogQueryRequest)`（MP QueryWrapper + Page，筛选/校验/白名单排序，默认 `operationTime desc,id desc`，pageSize 1～100）与 `saveOperationLog(OperationLog)`；不提供 update/delete 方法；不修改 `OperationLog` 实体与 `OperationLogMapper`。

### T3 看板 Service 与 Mapper/XML

- [x] T3.1 修改 `mapper/ActivityMapper.java` 与 `resources/mapper/ActivityMapper.xml`：新增 `countDailyCreated(startTime,endTime)`，XML 单表 `deleteTime IS NULL`、`DATE_FORMAT(createTime,'%Y-%m-%d')` 分组、仅 `#{}`、无 JOIN，结果映射 `TrendVO`（`date`/`activityCount`）。
- [x] T3.2 修改 `mapper/ActivitySignUpMapper.java` 与 `resources/mapper/ActivitySignUpMapper.xml`：新增 `countDailyEffective(startTime,endTime)`，条件 `deleteTime IS NULL AND status IN (0,1,3)`，结果映射 `TrendVO`（`date`/`signUpCount`）。
- [x] T3.3 修改 `mapper/StudentCreditRecordMapper.java` 与 `resources/mapper/StudentCreditRecordMapper.xml`：新增 `selectTotalCredit()`，`CAST(IFNULL(SUM(credit),0) AS DECIMAL(10,2))`，显式 `deleteTime IS NULL`。
- [x] T3.4 新增 `service/DashboardService.java` 与 `service/impl/DashboardServiceImpl.java`：`getOverview()` 四条单表标量；`getActivityTrend(String days)` 解析/校验（缺省 7、1～30、非整数/越界 40000）、Asia/Shanghai 本地日期升序连续补零、左闭右开窗口调用两个 Mapper 合并。

### T4 新 Controller

- [x] T4.1 新增 `controller/OperationLogController.java`：`@RequestMapping("/operationLog")`，`POST /list/page`，`@AuthCheck(mustRole=ADMIN_ROLE)`，返回 `BaseResponse<Page<OperationLog>>`，Controller 仅非空校验并调 Service。
- [x] T4.2 新增 `controller/DashboardController.java`：`@RequestMapping("/dashboard")`，`GET /overview` 返回 `BaseResponse<DashboardOverviewVO>`，`GET /activity/trend` 以 `@RequestParam(value="days", required=false) String days` 接收并返回 `BaseResponse<List<TrendVO>>`，均 `@AuthCheck(mustRole=ADMIN_ROLE)`。

### T5 TD-18 reason 扩展

- [x] T5.1 修改 `controller/ActivityCheckInController.java` 的 `/invalid` 入参为 `CheckInInvalidRequest`（Service 仍调用 `invalidCheckIn(IdRequest, User)`，多态兼容）；保留 `/manual` 入参 `ManualCheckInRequest`。
- [x] T5.2 修改 `service/impl/ActivityCheckInServiceImpl.java`：`manualCheckIn` 与 `invalidCheckIn` 对可选 `reason` 做 trim 空归 null、长度>255 抛 `PARAMS_ERROR` 校验；不改签到/报名 SQL、状态机、通知发送与既有错误码；`reason` 不落业务表。

### T6 埋点（8 Controller / 33 方法）

- [x] T6.1 `controller/UserController.java` 9 个写方法加 `@OperationLog`：register(CREATE)、login(LOGIN)、logout(LOGOUT)、addUser(CREATE)、deleteUser(DELETE)、updateUser(UPDATE)、resetPassword(UPDATE)、banUser(UPDATE)、updateMyUser(UPDATE)，module=`user`，description 中文语义。
- [x] T6.2 `controller/ActivityCategoryController.java` 3 方法（module=`category`：add CREATE/update UPDATE/delete DELETE）。
- [x] T6.3 `controller/ActivityController.java` 6 方法（module=`activity`：add CREATE/edit UPDATE/delete DELETE/audit AUDIT/cancel UPDATE/recount UPDATE）。
- [x] T6.4 `controller/ActivitySignUpController.java` 4 方法（module=`signup`：add CREATE/cancel UPDATE/audit AUDIT/export EXPORT）。
- [x] T6.5 `controller/ActivityCheckInController.java` 3 方法（module=`checkin`：do CREATE/manual CREATE `targetIdField="activityId"`/invalid UPDATE；description 写明补签与作废状态语义）。
- [x] T6.6 `controller/StudentCreditController.java` 2 方法（module=`credit`：grant CREATE/export EXPORT）。
- [x] T6.7 `controller/ActivityFeedbackController.java` 2 方法（module=`feedback`：add CREATE/delete DELETE）。
- [x] T6.8 `controller/NotificationController.java` 4 方法（module=`notification`：read UPDATE/readAll UPDATE/delete DELETE/send CREATE `targetIdField="bizId"`）。
- [x] T6.9 静态核对：`grep -R "@OperationLog(" controller | wc -l` =33，且 8 个 Controller 注解清单与 §3.2 矩阵一致；未埋点只读接口。

### T7 自动化测试

- [x] T7.1 新增 `src/test/java/com/yupi/springbootinit/service/OperationLogServiceTest.java`（`@SpringBootTest`）：OL-T1 成功写审计完整字段、OL-T2 失败写 status=0 且原样抛业务异常、OL-T3 登录日志回填 userId/userName 且口令掩码/无 loginToken、OL-T4 脱敏与手机号中四位打码、OL-T5 日志分页筛选/排序/边界校验（invalid type/status、pageSize=101、keyword>100 →40000）。
- [x] T7.2 新增 `src/test/java/com/yupi/springbootinit/service/DashboardServiceTest.java`（`@SpringBootTest`）：D-T1 总览与独立 SQL 相等、D-T2 趋势默认 7 天升序补零与 SQL 一致、D-T3 days=1/3/30 及非法 0/31/-1/abc →40000、D-T4 仅有效行/排除逻辑删除与取消爽约驳回（可选 D-T5 空窗口补零）。夹具全部 `R7-UT-` 前缀，`UserContext`/`RequestContextHolder` 在 `finally` 清理，业务夹具逻辑删除并残留 0；`operation_log` 行按 D-8 保留。
- [x] T7.3 定向执行 `export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"` 后 `./mvnw.cmd test -Dtest='OperationLogServiceTest,DashboardServiceTest'`，记录 surefire 原始汇总；再执行全量 `./mvnw.cmd test`，要求 0 Failures/0 Errors，预计 64～65 个（63～64 执行 + 1 既有 skip），不跑 `mvn clean`。

### T8 打包、冷启动与 HTTP 取证（T-OL00～T-OL08）

- [x] T8.1 `./mvnw.cmd package -DskipTests` 打包成功并记录日志；后台启动 jar（记录 command id/PID/日志 `target/r7-app.log`），确认冷启动成功、8101 LISTENING。
- [x] T8.2 T-OL00：抓 `/v2/api-docs` 到 `target/r7-http/`，核对原始键 59→**62**、业务 57→**60**，新键恰为 3 个且既有 57 键无变化；准备 admin/stu/临时用户登录态（token 仅内存/临时文件，收尾清理）。
- [x] T8.3 T-OL01：3 个新接口匿名→40100、学生→40101、admin→0 的鉴权矩阵取证。
- [x] T8.4 T-OL02：按 8 模块使用 `R7-HTTP-` 夹具执行成功写操作审计矩阵（尽量覆盖 33 个端点），逐次查 `operation_log` 校验字段/status=1/targetId/description/requestParam，生成 `T-OL02-audit-matrix.tsv`。
- [x] T8.5 T-OL03：至少 3 个失败写场景，核对客户端错误码不变且 `operation_log` 新增 status=0/errorMsg 非空/无堆栈/无业务状态变化。
- [x] T8.6 T-OL04：登录/注册/重置口令/更新手机号后扫描日志脱敏（敏感键 `***`、手机号 `138****xxxx`），全表 `operation_log` 复扫无明文口令/token/sessionKey/完整手机号/响应 token。
- [x] T8.7 T-OL05：admin 日志查询筛选/分页/排序/非法参数 40000 取证并与独立 SQL 比对。
- [x] T8.8 T-OL06：`/dashboard/overview` 与独立标量 SQL 比对（基线与夹具后），核对字段类型/小数位。
- [x] T8.9 T-OL07：趋势缺省 7、days=1/3/30、非法 `0/31/-1/abc`→40000；用 R7 夹具条件回拨 `createTime` 到近 3 日，逐日与独立 GROUP BY SQL 比对并验证取消/爽约/驳回/删除行排除。
- [x] T8.10 T-OL08：`/activityCheckIn/manual`、`/invalid` 带 reason 日志含操作人/理由/状态语义，不带 reason 兼容，>255 →40000 且签到/报名状态不变；核对 TD-18 证据。

### T9 对账、清理、合规与停机

- [x] T9.1 T-OL09 Q1–Q6：注解数 33 与审计调用计数、总览 SQL、趋势 SQL、日志完整性/脱敏全表扫描、业务表 R7 残留 0 与 `operation_log` 保留行数登记、notification 426 与保留账号基线未变、`operation_log` schema 无变化且 api-docs 只多 3 键；保存 `T-OL09-Q1-Q6-verify.txt`。
- [x] T9.2 T-OL10 清理：7 张业务表 R7 夹具（user/activity_category/activity/activity_sign_up/activity_check_in/student_credit_record/activity_feedback/notification 中 R7 新增部分）先 SELECT 计数、再逻辑删除 UPDATE 记录 affected、残留扫描全 0；记录物理行保留；`operation_log` 行保留并登记终态；不动保留账号/R6 历史 426。
- [x] T9.3 合规与冻结文件：`git status --short` 确认仅 R7 计划内文件变化；对照 R6 冻结文件 SHA256 复核未变；静态核对无 `operation_log` 删除/修改代码、实体无 `@TableLogic`/deleteTime；零 DDL 与未执行 `sql/create_table.sql`；未 `mvn clean`、未 git commit。
- [x] T9.4 T-OL10 停机与凭据：停止自建 jar 并确认 8101 FREE；确认 MySQL/Redis 仍存活；用 DeleteFile 清理 token/登录响应/含口令请求体/临时凭据文件，复扫字面值 0；生成 `T-OL10-env.txt` 与凭据复扫记录。

### T10 文档收尾

- [x] T10.1 编写同前缀 build 文档（§0 结论与 G8-1～G8-8 对照、§1 交付物、§2 构建与测试、§3 环境与夹具、§4 T-OL 取证、§5 独立验算、§6 Q1–Q6 对账、§7 清理与日志保留记录、§8 合规检索、§9 DV/TD、§10 R8 交接、§11 证据索引）。
- [x] T10.2 勾选本 task 全部条目；如有受控偏离，不涂改原文，在对应行末追加「【受控偏离 · 以 DV-R7-NN 为准】…」并在 build §9 登记。
- [x] T10.3 完整 Read 根 plan.md 后按规程十处回写 **v2.7**（表头、§2.1–§2.4、§3 路线图、§4 R7 小节、§7 看板、§8 R8 启动指引、§9 变更行），自检无旧口径残留。
- [x] T10.4 最终中文汇报：三件套 `computer://` 链接、G8 门禁对照、接口 57→60 / api-docs 59→62、测试计数、TD-18 关闭与 TD-19/20 状态、Q1–Q6 与 `operation_log` 保留结论、环境状态与 R8 入口。
