# R7 审计与统计阶段执行记录（Build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R7 审计与统计**（M9，门禁 **G8**） |
| 主题前缀 | `R7-audit-and-statistics-09-48-54` |
| 落盘目录 | `doc/2026-12-18/` |
| 上游 | [R7 plan](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R7-audit-and-statistics-09-48-54-plan.md) · [R7 task](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R7-audit-and-statistics-09-48-54-task.md)（D-0～D-12 已获确认） |
| 入口基线 | 根 plan v2.6；业务接口 57（api-docs 原始 59 键）；全量测试 55（54 执行 + 1 skip）；`operation_log` 0 行；8101 FREE；MySQL PID 8016 / Redis PID 27000 |
| 出口实测 | 业务接口 **60**（api-docs 原始 **62** 键，只新增 3 路径）；全量测试 **64 个（63 执行 + 1 既有 skip，0 Failures / 0 Errors）**；`operation_log` 保留 **92 行**；R7 业务残留 **0**；notification 基线 **426** 行 diff 为空；8101 FREE、MySQL/Redis 存活 |
| 执行时间 | 2026-12-18（开工备份 09:55:28，构建/取证/清理/停机至 10:13） |

> 证据统一位于 [target/r7-http/](file:///d:/Code/campus-activity-service-platform/target/r7-http/)、[target/r7-backup/](file:///d:/Code/campus-activity-service-platform/target/r7-backup/) 与 `target/r7-*.log`。本文不记录任何有效 token 或明文口令。

---

## 0. 结论与门禁 G8 对照

R7 已完成 `@OperationLog` 注解 + `@Order(1)` AOP 切面、8 个 Controller / **33 个写与管理端点**埋点、`POST /operationLog/list/page` 日志分页查询、`GET /dashboard/overview` 与 `GET /dashboard/activity/trend` 看板接口，并以零 DDL 的可选 `reason` 扩展关闭 **TD-18**。全量回归 **0 Failures / 0 Errors**，Q1–Q6 全部 PASS，R7 业务夹具逻辑清理残留 0，`operation_log` 按 D-8 追加保留。

| 门禁 | 判据与实测 | 结论 |
| --- | --- | --- |
| **G8-1 审计切面与埋点** | 静态 `@OperationLog(` 计数 **33**（User 9 / Category 3 / Activity 6 / SignUp 4 / CheckIn 3 / Credit 2 / Feedback 2 / Notification 4）；T-OL02 成功矩阵 **49** 条审计（覆盖全部 33 个端点），逐条核对 `module/operationType/targetId/userId/userName/requestMethod/requestUrl/ipAddress/status=1/costTime`；T-OL03 失败场景 3 个 `status=0` 且客户端错误码不变（40400×2、40318）；`OperationLogServiceTest` 5 用例通过 | **PASS** |
| **G8-2 脱敏与防泄漏** | T-OL04 全表 `operation_log` 扫描：`userPassword/checkPassword` 非 `***` = 0、手机号字段非 `138****1234` 形态 = 0、`loginToken` 键行 = 0、测试口令/完整手机号/8 个 token 字面值命中均 = 0；不序列化响应体；max requestParam=304、max errorMsg=16；`stack_like=0` | **PASS** |
| **G8-3 日志查询接口** | T-OL01 匿名 40100 / 学生 40101 / admin 0（3 接口×3 角色全部符合）；T-OL05 组合筛选 total=1 且与独立 SQL 相等，升序/降序 id 有序，page2 正常，非法 type/status/pageSize=101/keyword 101/module 65/start>end 均 40000，非法 sortField 回落 code=0；无增改删日志接口 | **PASS** |
| **G8-4 看板总览** | 基线 `4/2/0/0.00`；夹具后 `5/6/3/3.00` 与独立标量 SQL 逐字段相等；清理后回归 `4/2/0/0.00` 与 SQL 相等；`DashboardServiceTest` 4 用例通过；Long 字段经全局 Jackson 为字符串、`totalCredit` 为数字 | **PASS** |
| **G8-5 趋势接口** | T-OL07 缺省 7、`1/3/30` 长度/L 升序/补零/含今天；`0/31/-1/abc` 均 40000；回拨 R7 夹具 `createTime` 到近 3 日后 days=7/3 与独立 GROUP BY SQL 逐日一致；取消(status=2)、逻辑删除排除在 HTTP 与 D-T4 覆盖（D-T4 同时覆盖爽约 4/驳回 5） | **PASS** |
| **G8-6 TD-18 闭环** | T-OL08：manual 带 reason 日志 74（操作人 admin、targetId=547、reason、description 含「报名 1→3；签到 checkInType=4/status=3」）；invalid 带 reason 日志 75（targetId=146、说明「签到 1/2/3→4；报名 3→1」）；无 reason 日志 76 成功且 reason=null；256 字符 reason 日志 77 `status=0`、errorMsg=「操作原因长度不能超过 255」、签到仍 status=3/报名仍 status=3；R4 既有测试全量通过 | **PASS** |
| **G8-7 工程、对账与清理** | 定向 9/9（Dashboard 4 + OperationLog 5）；全量 **64 = 63 执行 + 1 既有 skip** 0/0；package BUILD SUCCESS；jar 134,152,524 B 冷启动 6.219 s；Q1–Q6 全 PASS；7 类业务夹具残留 0；`operation_log` 保留 92 行并登记；冻结文件 SHA256/mtime 未变；8 个凭据文件已清理、复扫 0；8101 FREE，MySQL PID 8016 / Redis PID 27000 存活 | **PASS** |
| **G8-8 三件套与根 plan** | plan / task / build 同前缀齐备；task 全部勾选；根 plan 已回写 **v2.7**（表头/§2/§3/§4/§7/§8/§9 十处） | **PASS** |

G8-1～G8-8 全部达成，R7 正式闭环，允许进入 R8（B9）。

---

## 1. 交付物与关键实现

### 1.1 新增文件（15 个：主代码 13 + 测试 2）

| # | 文件 | 要点 |
| --: | --- | --- |
| 1 | [OperationLog.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/annotation/OperationLog.java) | `@Target(METHOD)`/`@Retention(RUNTIME)` 注解，属性 `module/operationType/description/targetIdField` |
| 2 | [OperationLogAspect.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/OperationLogAspect.java) | `@Order(1)` 环绕切面；请求/操作人解析、登录成功只取 `LoginUserVO.id/userName` 不回填 token、targetId 固定顺序、独立 Jackson 脱敏、成功 status=1/异常 status=0 原样重抛、`finally` 独立 try-catch 落库不影响业务 |
| 3 | [OperationTypeEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/OperationTypeEnum.java) | `CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT` + 严格 `fromValue` |
| 4 | [OperationLogQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/operationlog/OperationLogQueryRequest.java) | 继承 `PageRequest`；`userId/module/operationType/status/keyword/startTime/endTime`；手写 `valid()` 全量 40000 校验 |
| 5 | [DashboardOverviewVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/DashboardOverviewVO.java) | `userCount/activityCount/signUpCount`（Long）+ `totalCredit`（BigDecimal） |
| 6 | [TrendVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/TrendVO.java) | `date` + `activityCount/signUpCount` 默认 0L |
| 7 | [OperationLogService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/OperationLogService.java) | 仅 `listOperationLogPage` + `saveOperationLog`，无 update/delete 方法 |
| 8 | [OperationLogServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/OperationLogServiceImpl.java) | MP `QueryWrapper` 条件筛选 + OR LIKE；排序白名单 `operationTime/createTime/id/costTime`，默认 `operationTime desc, id desc`；`saveOperationLog` 仅 `this.save` |
| 9 | [DashboardService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/DashboardService.java) | 看板接口 |
| 10 | [DashboardServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/DashboardServiceImpl.java) | overview 四条单表标量；trend days 缺省 7/1～30/非法 40000、Asia/Shanghai 日期升序补零、窗口左闭右开、合并两个 Mapper 结果 |
| 11 | [OperationLogController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/OperationLogController.java) | `POST /operationLog/list/page`，`@AuthCheck(mustRole=ADMIN_ROLE)`，返回 `BaseResponse<Page<OperationLog>>` |
| 12 | [DashboardController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/DashboardController.java) | `GET /dashboard/overview`、`GET /dashboard/activity/trend?days=`（String 接收），均 admin |
| 13 | [CheckInInvalidRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInInvalidRequest.java) | `extends IdRequest`，可选 `reason` |
| 14 | [OperationLogServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/OperationLogServiceTest.java) | OL-T1～T5：成功审计、失败重抛、登录回填/脱敏、手机号/重置口令脱敏、分页筛选/排序/边界，5/5 通过 |
| 15 | [DashboardServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/DashboardServiceTest.java) | D-T1～T4：overview SQL 对账与增量、趋势默认 7 天/SQL、days 边界、有效行过滤，4/4 通过 |

### 1.2 修改既有文件（16 个）

| 类别 | 文件 | 改动 |
| --- | --- | --- |
| Controller（8） | [UserController](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java)（9）、[ActivityCategoryController](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityCategoryController.java)（3）、[ActivityController](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityController.java)（6）、[ActivitySignUpController](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java)（4）、[ActivityCheckInController](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityCheckInController.java)（3；`/invalid` 入参改 `CheckInInvalidRequest`）、[StudentCreditController](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/StudentCreditController.java)（2）、[ActivityFeedbackController](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityFeedbackController.java)（2）、[NotificationController](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/NotificationController.java)（4） | 共 **33** 个写/管理方法加 `@OperationLog`（module/type/description/targetIdField 按 plan §3.2），查询接口不埋点 |
| DTO（1） | [ManualCheckInRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/checkin/ManualCheckInRequest.java) | 追加可选 `reason`（仅审计，不落业务表） |
| Service Impl（1） | [ActivityCheckInServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java) | `manualCheckIn`/`invalidCheckIn` 对 reason `trimToNull`；长度>255 抛 40000；不改状态机/通知/Service 签名 |
| Mapper 接口（3） | [ActivityMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityMapper.java)、[ActivitySignUpMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivitySignUpMapper.java)、[StudentCreditRecordMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/StudentCreditRecordMapper.java) | 追加 `countDailyCreated`、`countDailyEffective`、`selectTotalCredit` |
| Mapper XML（3） | [ActivityMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml)、[ActivitySignUpMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivitySignUpMapper.xml)、[StudentCreditRecordMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/StudentCreditRecordMapper.xml) | 单表聚合、显式 `deleteTime IS NULL`、`status IN (0,1,3)`、仅 `#{}`、无 JOIN；标量 `CAST(IFNULL(SUM(credit),0) AS DECIMAL(10,2))` |

### 1.3 关键实现口径

- **切面**：`@Around("@annotation(operationLog)")`；`requestParam` 通过独立 `ObjectMapper` 序列化非 Servlet/Response/MultipartFile/BindingResult 参数，敏感键（password/loginToken/token/sessionKey/session_key/accessKey/secretKey/authorization 等）→ `***`、phone/mobile 字段与 11 位手机号中四位 → `****`、截断 4000；`errorMsg` 取 message/根因 message 截断 1024；不保存响应体/异常堆栈；`operationTime/createTime` 留空由数据库默认。
- **targetId**：`targetIdField`（manual=`activityId`、send=`bizId`）→ 参数 `getId()` → 返回值 data Long/含 id POJO → 参数 `activityId/signUpId/bizId/userId` → 登录用户 id → null。
- **TD-18**：`reason` 只进入日志 `requestParam` 与 `description` 状态语义；不改签到/报名 SQL、状态机与错误码；无 reason 仍成功。
- **看板**：入口保持长期复用的 `ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES`；总览四条独立标量；趋势按 `createTime` 单表 GROUP BY，Java 侧按 Asia/Shanghai 日期升序补零。
- **D-11 冻结**：未改 `pom.xml`/yml/启动类/拦截器/`GlobalExceptionHandler`/`OperationLog` 实体与 `OperationLogMapper`；未新增依赖；未改已有 57 接口语义。

---

## 2. 构建与测试

| 项 | 结果 | 证据 |
| --- | --- | --- |
| 定向测试 | `Tests run: 9, Failures: 0, Errors: 0, Skipped: 0`：DashboardServiceTest 4（12.876 s）+ OperationLogServiceTest 5（1.543 s） | [r7-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/r7-targeted-test.log) |
| 全量测试 | `Tests run: 64, Failures: 0, Errors: 0, Skipped: 1`（既有 `CosManagerTest` 唯一 skip；R6 基线 55 → R7 +9） | [r7-full-test.log](file:///d:/Code/campus-activity-service-platform/target/r7-full-test.log) |
| 打包 | `./mvnw.cmd package -DskipTests` **BUILD SUCCESS**，8.354 s；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` **134,152,524 B**，mtime 2026-12-18 10:04:11 | [r7-package.log](file:///d:/Code/campus-activity-service-platform/target/r7-package.log) |
| 冷启动 | 后台进程 PID **7932**，Tomcat 8101/context `/api`，`Started MainApplication in 6.219 seconds (JVM running for 6.72)`；取证结束已停止，8101 FREE | [r7-app.log](file:///d:/Code/campus-activity-service-platform/target/r7-app.log) |
| 过程约束 | 全程未执行 `mvn clean`（`target/classes`、`target/r5-http`、`target/r6-backup`、`target/r7-backup`、`target/r7-http` 等历史证据目录均保留） | [T-OL10-compliance.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-compliance.txt) |

首次定向测试曾因测试代码 `currentRequest()` 返回类型写成 `MockHttpServletRequest` 而编译失败，已改为 `HttpServletRequest` 后重跑通过（仅测试代码修正，无产品代码偏差）。

---

## 3. 环境、备份与夹具

### 3.1 环境与基线

- 开工备份：[casp_db-pre-r7-09-55-28.sql](file:///d:/Code/campus-activity-service-platform/target/r7-backup/casp_db-pre-r7-09-55-28.sql)，**794,144 B**，SHA256 `97ffbb997ebbeb3f05e4d7c8864d3b5002f8934fd5675acb29ea72e143750cc3`，先于任何写库；备份目录留存未删。
- 基线记录：[T-OL00-baseline.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL00-baseline.txt)、[T-OL00-schema-before.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL00-schema-before.txt)（`operation_log` 16 列、无 deleteTime/updateTime）、[T-OL00-notification-before.tsv](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL00-notification-before.tsv)（426 行 id/isRead/readTime）。
- 开工：8101 FREE；MySQL PID 8016（3306/33060）、Redis PID 27000（6379）；JDK Corretto 8u514。收尾：8101 FREE，MySQL/Redis 仍存活（详见 §8.4）。

### 3.2 R7 业务夹具与最终清理

全部 HTTP 夹具使用 `R7-HTTP-`/`r7http` 前缀 + 时间戳；自动化测试夹具 `R7-UT-`；主键与状态见 [T-OL02-fixture-ids.json](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL02-fixture-ids.json)。本轮业务夹具逻辑清理执行与残留见 §7；所有物理行保留，保留账号 id=1/2/4/5 与 R6/R5 历史行未触碰。

---

## 4. HTTP 取证（T-OL00～T-OL10）

断言总表：[T-OL02-T-OL08-assertions.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL02-T-OL08-assertions.txt) —— **166 PASS / 0 FAIL**（T-OL04 手机号扫描 SQL 误报修正见 §9 DV-R7-02）。

| 编号 | 取证结果 | 主要文件 |
| --- | --- | --- |
| **T-OL00** | `/v2/api-docs` 原始键 **59→62**，业务键 **57→60**；新增恰为 `/api/dashboard/activity/trend`（get）、`/api/dashboard/overview`（get）、`/api/operationLog/list/page`（post），移除 0；admin/stu1/stu2 登录成功 | [T-OL00-api-docs-summary.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL00-api-docs-summary.txt)、[api-docs-after.json](file:///d:/Code/campus-activity-service-platform/target/r7-http/api-docs-after.json) |
| **T-OL01** | 3 个新接口 × 匿名/学生/admin：匿名 40100、学生 40101、admin code=0；overview admin `{"userCount":"4","activityCount":"2","signUpCount":"0","totalCredit":0.00}`；trend admin 7 天 `2026-12-12`～`2026-12-18`（12-16 活动数 2） | [T-OL01-auth-summary.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL01-auth-summary.txt)、`T-OL01-*.json` |
| **T-OL02** | 8 模块成功写操作矩阵 **49** 条日志（覆盖全部 33 个端点；含重复登录、3 次群发、export 等）；逐条校验 module/type/status/targetId/操作人/description/requestParam/IP/耗时，日志 id 覆盖 40～89；导出 xlsx 正常；通知读/全读/删除用临时用户 U3 避免触碰基线 | [T-OL02-audit-matrix.tsv](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL02-audit-matrix.tsv)、`T-OL02-*.json/.xlsx` |
| **T-OL03** | 3 个失败场景客户端错误码保持：删除不存在分类 40400（日志 id90）、审核不存在活动 40400（id91）、未结束活动评价 40318（id92）；均新增 `status=0`、errorMsg 非空、无堆栈、无业务残留 | `T-OL03-*.json`、§5 全表扫描 |
| **T-OL04** | 登录/注册/重置口令/更新手机号样本脱敏正确；`userPassword`/`checkPassword` 未掩码 0、手机号字段未掩码 0、`loginToken` 键 0；明文测试口令/完整手机号/token 字面值全表命中 0 | [T-OL04-mask-scan.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL04-mask-scan.txt) |
| **T-OL05** | `module=category,operationType=CREATE,userId=1,status=1,keyword=<id>` total=1 与独立 SQL=1；pageSize=2 分页、page2、id 升序/降序正确、非法 sortField 回落成功；非法 type/status/pageSize=101/keyword>100/module>64/start>end 全部 40000 | `T-OL05-*.json` |
| **T-OL06** | 夹具后 overview `userCount=5, activityCount=6, signUpCount=3, totalCredit=3.00` 与独立 SQL 相等；清理后回归基线 `4/2/0/0.00` 与 SQL 相等 | [T-OL06-overview.json](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL06-overview.json)、[T-OL06-overview-sql.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL06-overview-sql.txt) |
| **T-OL07** | 缺省 7、days=1/3/30 均与独立 GROUP BY SQL 逐日一致（升序连续补零含今天）；`0/31/-1/abc` → 40000；夹具 A/B/C/D 与报名按 id+`R7-HTTP-%` 条件回拨至 12-16/12-17 后 days=7/3 再次逐日对平；取消(status=2)与逻辑删除行不计入 | `T-OL07-*.json`、`T-OL07-sql-*.txt` |
| **T-OL08** | manual 带 reason 日志 id74（操作人 admin、targetId=547、description 含「报名 1→3；签到 checkInType=4/status=3」、requestParam 含 userId=5 与 reason）；invalid 带 reason 日志 id75（targetId=146、含「签到 1/2/3→4；报名 3→1」）；无 reason 日志 id76 成功（reason=null）；256 字符 reason 日志 id77 `status=0` + errorMsg「操作原因长度不能超过 255」，签到/报名状态仍 3 | [T-OL08-td18.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL08-td18.txt) |
| **T-OL09** | Q1–Q6 全 PASS | [T-OL09-Q1-Q6-verify.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL09-Q1-Q6-verify.txt) |
| **T-OL10** | 清理/合规/冻结/环境/凭据复扫全部完成 | [T-OL10-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-cleanup.txt)、[T-OL10-compliance.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-compliance.txt)、[T-OL10-env.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-env.txt)、[T-OL10-credential-rescan.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-credential-rescan.txt) |

---

## 5. 独立验算与全表扫描

- **operation_log 终态**：**92 行**，与清理前一致（清理不触碰）。分布：
  - module：activity 13 / category 15 / checkin 5 / credit 2 / feedback 3 / notification 6 / signup 7 / user 41（8 模块全覆盖）；
  - status：1 = 83，0 = 9（既有测试失败 2 + T-OL00 错误口令登录 2 + 首轮脚本失败活动创建 1 + TD-18 超长 reason 1 + T-OL03 3）；
  - 来源：R7 自动化测试 2 次运行共 18 行 + T-OL00 登录/错误登录 5 行 + HTTP 取证 69 行。
- **完整性与脱敏**：必填项缺失/非法 = 0；requestParam 超 4000 = 0（max 304 字符）；errorMsg 超 1024 = 0（max 16 字符）；costTime<0 = 0；堆栈形态 = 0；密码/手机号/token 键扫描均 0。
- **总览 SQL**：`user=4, activity=2, signUp(0,1,3)=0, totalCredit=0.00`（清理后），与 `/dashboard/overview` 逐字段相等；夹具后增量 `5/6/3/3.00` 相等。
- **趋势 SQL**：清理后默认 7 天仅 `2026-12-16` activityCount=2（种子活动），其余日期 0，与 GROUP BY SQL 逐日相等（[T-OL09-trend-after-sql.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL09-trend-after-sql.txt)）。

---

## 6. Q1–Q6 对账

| 编号 | 对账项 | 结果 | 说明 |
| --- | --- | --- | --- |
| **Q1** | 埋点覆盖与调用计数 | **PASS** | 静态注解 33（User9/Category3/Activity6/SignUp4/CheckIn3/Credit2/Feedback2/Notification4）；范围外 Controller 0；T-OL02 矩阵 49 条成功日志覆盖全部 33 端点，失败调用亦有且仅有一条对应日志 |
| **Q2** | 总览与 SQL | **PASS** | 基线与清理后 `4/2/0/0.00`、夹具后 `5/6/3/3.00` 均与独立标量 SQL 相等；Long 按字符串、金额按数值比较 |
| **Q3** | 趋势与 SQL | **PASS** | 缺省/1/3/30/回拨后 7/3 与独立 GROUP BY 逐日相等；取消与逻辑删除排除在 HTTP 与 D-T4 覆盖，爽约/驳回由 D-T4 覆盖 |
| **Q4** | 日志完整性与脱敏 | **PASS** | 92 行全表扫描无非法枚举/status/负耗时/超长/堆栈；口令、手机号、token 扫描全 0 |
| **Q5** | 清理与保留终态 | **PASS** | 7 类业务 R7 残留 0、业务有效行回到基线（user4/category5/activity2/signup0/checkin0/credit0/feedback0）；notification alive=426 且 426 行 `id/isRead/readTime` diff=0；保留账号 id1/2/4/5 未变；`operation_log` 保留 92 行 |
| **Q6** | Schema 与接口边界 | **PASS** | `operation_log` 16 列与开工基线逐列一致；api-docs 59→62 / 业务 57→60 仅 +3；无 `operation_log` 删除/修改接口与代码 |

---

## 7. 清理与日志保留

### 7.1 业务夹具逻辑清理（[T-OL10-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-cleanup.txt)）

先 `SELECT COUNT(*)` 待清理，再执行条件 `UPDATE ... SET deleteTime=NOW()`，记录 affected 与残留：

| 对象 | 待清理/affected | 清理后有效残留 | 说明 |
| --- | --: | --: | --- |
| notification（仅不在基线 426 id 集合内的 alive 行） | 140 / 140 | 0（总 alive=426） | 含 R7 测试 120、HTTP 19、Job 触发 1；426 基线行零触碰 |
| activity（`R7-HTTP-%`） | 4 / 4 | 0 | 活动 id 547～550（551 已由接口删除）；物理行保留 5 |
| activity_sign_up（关联 R7 活动） | 4 / 4 | 0 | 含取消行；物理行保留 4 |
| activity_check_in | 2 / 2 | 0 | 物理行保留 2 |
| student_credit_record | 2 / 2 | 0 | 物理行保留 2 |
| activity_feedback | 0 / 0 | 0 | 已由接口删除；物理行保留 1 |
| activity_category（`r7http%`） | 0 / 0 | 0 | 已由接口删除；物理行保留 2 |
| user（`r7%` 且 id 不在 1/2/4/5） | 1 / 1 | 0 | 通知临时用户 id=1264；R7 其余临时用户已由接口删除；保留账号未触碰 |
| **业务有效基线** | — | — | user_active=4、category_active=5、activity_active=2、signup/checkin/credit/feedback active=0、notification_alive=426 |

### 7.2 `operation_log` 保留（D-8）

- 表无 `deleteTime`/`updateTime`，R7 未对其执行任何 `UPDATE/DELETE/TRUNCATE`，无删除接口；终态保留 **92 行**（分布见 §5），作为审计与取证证据；QA/Q5 已登记。
- 清理前后 `operation_log` 行数均为 92，未被业务清理误触碰。

---

## 8. 合规检索、冻结文件与停机

### 8.1 静态合规（[T-OL10-compliance.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-compliance.txt)）

- `grep -R "@OperationLog(" controller | wc -l` = **33**；`OperationLogController` / `DashboardController` 无埋点注解（0）。
- R7 新/改审计相关代码中 `removeById/deleteById/deleteByMap/delete(/UPDATE operation_log/DELETE FROM/TRUNCATE` 检索结果 **NONE**。
- `OperationLog` 实体与 `OperationLogMapper`：`@TableLogic/deleteTime` 检索仅命中注释说明「无 deleteTime，也不使用 @TableLogic」；`git diff --stat` 对两文件为空（与 HEAD 一致，未修改）。
- 未新增依赖/未引入 validation；Python/SQL 取证只执行 `SELECT` 与带主键/前缀条件的逻辑删除 `UPDATE`；零 DDL，未执行 `sql/create_table.sql`；未 `mvn clean`，未 `git commit`（`git status --short` 中均为 R2–R7 计划内新增/修改，无计划外删除；`build.md` 删除为 P0 既有历史状态）。

### 8.2 冻结文件（[T-OL10-frozen-sha.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-frozen-sha.txt)）

- R6 冻结 10 文件（`pom.xml`、3 个 yml、`sql/create_table.sql`、`MainApplication`、`CorsConfig`、`LoginTokenInterceptor`、`AuthInterceptor`、`GlobalExceptionHandler`）全部 SHA256 已重算记录，mtime 均早于 R7 开工（2026-12-16 / AuthInterceptor 2024-05-09），R7 期间未修改；另记录 `LogInterceptor`、`OperationLog` 实体与 Mapper 的 SHA256/mtime，均早于 R7 开工且后两者 git diff 为空。
- R6 冻结检查仅留存「10 个文件 OK」结论、未落原始 SHA 期望值，R7 以「R6 OK 记录 + 当前 SHA256 记录 + mtime 早于 R7 开工 + entity/mapper git 干净」等价复核（见 §9 DV-R7-03）。

### 8.3 凭据清理与复扫

- 用 `DeleteFile` 清理 **8 个临时凭据/脚本文件**：`target/r7-http/.token_admin`、`.token_stu1`、`.token_stu2`、`T-OL00-login-admin.json`、`T-OL00-login-stu1.json`、`T-OL00-login-stu2.json`、含测试口令字面值的 `ev_r7_http.py`、`ev_r7_t9.py`。
- 删除前扫描确认 3 个 token 字面值仅命中各自 `.token_*` 与 `T-OL00-login-*.json`（每个 2 文件）；删除后对 `target/r7-http`、`doc/2026-12-18`、`target/r7-*.log` 复扫：`loginToken` 非掩码 0、token 文件名引用 0、32 位 hex 0、测试口令字面值 0、明文 `userPassword` 0（[T-OL10-credential-rescan.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-credential-rescan.txt)）。`T-OL02-user-login-*.json` 保存前已把 `loginToken` 脱敏为 `***`。

### 8.4 停机与环境终态（[T-OL10-env.txt](file:///d:/Code/campus-activity-service-platform/target/r7-http/T-OL10-env.txt)）

- 自建 jar PID 7932 已停止，**8101 FREE**；MySQL PID **8016**（3306/33060）与 Redis PID **27000**（6379）保持 LISTENING；JDK Corretto 8u514 正常。

---

## 9. 偏差、技术债与验证边界

### 9.1 受控偏差（DV-R7）

| 编号 | 事项 | 性质与处置 |
| --- | --- | --- |
| **DV-R7-01** | 首轮 HTTP 脚本构造活动时把 `signUpEndTime` 写成 start 之后（+24h > start +2h），接口按既有规则返回 40000「报名结束时间不能晚于活动开始时间」 | 纯取证脚本错误；修正为 signupEnd=+1h 后重跑通过；产品校验正确、无代码改动。首轮产生的 15 条操作日志与 1 条失败日志（status=0）按 D-8 保留在 operation_log 中，已计入 §5 的 9 条失败统计 |
| **DV-R7-02** | T-OL04 首版脱敏 SQL 把 `"userPhone":null` 误判为「未打码」导致 phone_field_not_masked=1 | 取证查询误报（产品日志实际为 null 无敏感值）；修正 SQL 仅统计字符串值后复扫 0，全部断言 0 FAIL；未改产品代码 |
| **DV-R7-03** | R6 冻结文件只留存「全部 OK」结论、未落 SHA 期望值 | 复核采用 R6 OK 结论 + 当前 SHA256 记录 + mtime 均早于 R7 开工 + `OperationLog` 实体/Mapper `git diff` 空；结论为冻结文件未变，证据见 §8.2 |

无 D-0～D-12 口径偏离。

### 9.2 技术债状态

- **TD-18 关闭（R7）**：补签/作废操作人、可选 reason、targetId 与前后状态语义均由 `operation_log` 记录，T-OL08 与 R4 回归测试通过；零 DDL、Service 签名不变。
- **TD-19 仍开放**（可空 `deleteTime` 唯一键库级不去重；归 R9）；**TD-20 仍开放**（秒级 `deleteTime` 同键重建撞键；归 R9）。
- **TD-05** 待产品决策；**TD-14/15/16/17** 仍按原归属（R8 前/R9）。

### 9.3 验证边界

- T-OL05 HTTP 正向组合筛选覆盖 module/operationType/userId/status/keyword 与分页/排序/SQL 比对；`startTime/endTime` 在 HTTP 验证了 `start>end→40000`，正向时间窗由 Service `ge/le` 条件实现（未另造时间窗样本重放，不影响 G8-3 结论）。
- T-OL07 爽约(status=4)/驳回(status=5) 排除由 `DashboardServiceTest` D-T4 覆盖；HTTP 趋势取证覆盖取消(status=2)与逻辑删除行。
- `operation_log` 按 D-8 保留 92 行不清理，R7 业务表残留 0；审计表只追加无删除接口/无 deleteTime 属设计约束。

---

## 10. R8 交接

- **接口基线**：业务接口 **60**（`/v2/api-docs` 原始 62 键）；R7 新增 3 个 admin 接口与既有 57 接口语义保持不变；下一步 R8 小程序接入（`plan-wxmini.md` W3–W5，G9），引入 `wx-java-miniapp` 前须先评审 B7 依赖白名单。
- **数据库状态**：`casp_db` 回到 R7 开工业务基线：活跃 user=4（admin id1 / 2023010101 id2 / r2stu01 id4 / r2stu02 id5）、category=5、activity=2（种子 1/2）、signup/checkin/credit/feedback active=0、notification alive=426（基线 426 行未变）；`operation_log` 保留 **92 行**只读审计数据，禁止清理/DDL。
- **环境**：8101 FREE；MySQL PID 8016、便携 Redis PID 27000 保持运行（机器重启后需手动启动便携 Redis，并注意 `target/r6-redis-data` 现有数据目录）；`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`，不 `mvn clean`、不 `git commit`。
- **可复用资产**：`@OperationLog` 注解与切面（新写操作可直接埋点并按需扩展 module/type）、`OperationLogService` 查询范式、看板 Mapper 单表聚合 XML（显式 `deleteTime IS NULL`、无 JOIN）、`ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES` 有效报名口径、`getLoginUserPermitNull` 安全取登录人。
- **R8 注意**：`user` 表 openid 列、`casp:wx:sess:{token}` TTL 7200、`casp.wx.enabled` 灰度开关；微信 `session_key` 严禁入库/入日志（B6），若新增微信写端点应评估是否埋点；TD-14（userId→token 反向索引）与 TD-15（isAdmin 请求重载）在 R8 前评估；TD-19/20、TD-11/12/16/17 留 R9。

---

## 11. 证据索引与当前结论

- 三件套：[plan](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R7-audit-and-statistics-09-48-54-plan.md) · [task](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R7-audit-and-statistics-09-48-54-task.md) · build（本文）
- 基线备份：[casp_db-pre-r7-09-55-28.sql](file:///d:/Code/campus-activity-service-platform/target/r7-backup/casp_db-pre-r7-09-55-28.sql)（794,144 B，SHA256 `97ffbb99…750cc3`）
- 构建日志：[r7-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/r7-targeted-test.log) · [r7-full-test.log](file:///d:/Code/campus-activity-service-platform/target/r7-full-test.log) · [r7-package.log](file:///d:/Code/campus-activity-service-platform/target/r7-package.log) · [r7-app.log](file:///d:/Code/campus-activity-service-platform/target/r7-app.log)
- HTTP 证据目录：[target/r7-http/](file:///d:/Code/campus-activity-service-platform/target/r7-http/)：`T-OL00-*`（基线/api-docs）、`T-OL01-*`（鉴权）、`T-OL02-*`（矩阵/fixture/断言）、`T-OL03-*`（失败）、`T-OL04-mask-scan.txt`、`T-OL05-*`、`T-OL06-*`、`T-OL07-*`、`T-OL08-td18.txt`、`T-OL09-*`、`T-OL10-*`（清理/合规/冻结/环境/凭据复扫）

**当前结论**：R7 审计与统计阶段已完成，G8-1～G8-8 全部达成。业务接口 **57→60**、api-docs 原始 **59→62**，全量测试 **55→64（63 执行 + 1 既有 skip）0 失败 0 错误**，TD-18 关闭，TD-19/TD-20 仍开放归 R9；Q1–Q6 全 PASS，R7 业务夹具残留 0，`operation_log` 保留 92 行，notification 基线 426 行与保留账号未变，冻结文件与凭据清理合规，环境已恢复（8101 FREE、MySQL/Redis 存活）。task 已全部勾选，根 plan 已回写 v2.7，可进入 R8。
