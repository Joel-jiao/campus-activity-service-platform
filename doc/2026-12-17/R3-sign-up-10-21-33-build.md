# R3 报名与并发名额 · 执行记录（build）

| 项 | 内容 |
| --- | --- |
| 三件套前缀 | `R3-sign-up-10-21-33`（同目录 `-plan.md` / `-task.md` / 本文） |
| 执行时间 | 2026-12-17 10:21–11:20（GMT+8） |
| 环境 | JDK `corretto-1.8.0_514`（`JAVA_HOME` 显式指定）· Maven Wrapper · MySQL 8.0.46 `127.0.0.1:3306/casp_db`（root）· Redis 6379 database 2（PID 30120，用户既有进程，全程未动）· 应用端口 8101（context-path `/api`） |
| 执行方式 | Git Bash 调 `./mvnw.cmd`（前缀 `JAVA_HOME=...`）；`curl.exe --data-binary @file`（UTF-8 无 BOM 请求体）；MySQL 经 `MYSQL_PWD=password "/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe"` |
| 总结论 | **G4-1 ～ G4-6 全部达成，R3 门禁通过**；6 个报名接口实测符合 plan §4 契约，业务接口 31 → **37**；全量 **15 个测试方法（实际执行 14，1 个既有 `@Disabled` skipped）0 失败 0 错误**；未执行 `git commit`、未执行 `sql/create_table.sql`、无物理 DELETE/TRUNCATE |

---

## 1. 门禁判定总览

| 门禁 | 判据（plan §1.2） | 结论 | 关键证据 |
| --- | --- | --- | --- |
| G4-1 | 50 线程抢 10 名额：成功恰 10、40 个失败均为 40313、无超卖/50000 | **PASS** | `ActivitySignUpConcurrencyTest#fiftyThreadsCompeteForTenSlots` 通过（surefire 2 方法 0 Error，全量类耗时 2.819s）；收尾 SQL 可见两轮 G4-CC 物理活动 id=13/39 均 `currentParticipants=10/max=10`、各 10 行 status=1 报名（§5.1） |
| G4-2 | 报名→取消→重报复用同一 id；未删行恒 1；状态/名额正确 | **PASS** | 自动化 `cancelAndReuseSameRow` 通过；HTTP 侧 SA1 链 `124 →取消→ 124`、SB2 链 `129 →驳回→ 129`，Q4 核对 `(48,4)`/`(49,142)` 各仅 1 物理行（§5.2、§6） |
| G4-3 | 全库名额差额 0；无同 `(activityId,userId)` 多条未删行 | **PASS** | §7.4 第 1/2 组 SQL 均 **Empty set**（§6.1/§6.2） |
| G4-4 | 报名即占名额全状态机 + 错误码 + 通知 | **PASS** | T-S02～T-S13、T-S18 全符合：40314/40313/40312/40311/40310/40315/40400/40000 分支逐一实测；审核通过名额不变、驳回/取消回补；`notification` 落 `signUp/activitySignUp` 与 sendBatch 两条活动取消通知（§4、§5.4） |
| G4-5 | api-docs 31→37；导出可打开 xlsx 10 列；registered 批量正确无 N+1 | **PASS** | `/v2/api-docs` 39 个原始键（扣 2 个历史根端点）= **37 业务路径**，6 个 `/activitySignUp/**` 全在册；导出文件 `PK\x03\x04`、Python 回读 10 列表头与 3/2 数据行；三视角 registered 矩阵正确；SQL 日志每页仅一条 `activityId IN (?,?,?,?,?)` 查询（§4.4、§5.5） |
| G4-6 | 固定四步全绿 + §7.5 检索符合白名单 | **PASS** | 编码期 `compile` exit 0；测试夹具两次修正后全量 `Tests run: 15, Failures: 0, Errors: 0, Skipped: 1`（22.946s）；`package` 成功（134,026,670 字节）；jar 5.759s 启动、日志 ERROR=0；取证后复跑 `clean compile` BUILD SUCCESS；§7 十项检索全过 |

---

## 2. 固定四步构建（G4-6）

### 2.1 编译：编码期 1 个 lambda 闭包错误，修复后通过；收尾复跑 clean compile

编码完成后首次编译出现 1 个与 R2 DV-08 同型的错误：`ActivitySignUpServiceImpl` 批量 VO 装配中 `activityMap` 先以 `Collections.emptyMap()` 初始化再二次赋值，随后在 lambda 中被捕获，不满足 effectively final。

修复（无契约变化）：改为 `Map<Long,Activity> loadedActivityMap = ...` 承接二次赋值，再声明 `final Map<Long,Activity> activityMap = loadedActivityMap;` 供闭包捕获。此后 `./mvnw.cmd -q compile` 与 `test-compile` 均 **exit 0**。

取证结束、停掉后台 jar 后，为归档最终状态复跑：

```bash
JAVA_HOME='C:\Users\joel\.jdks\corretto-1.8.0_514' ./mvnw.cmd clean compile
# [INFO] BUILD SUCCESS，MVN_EXIT=0
```

> 该次 `clean` 回收了 `target/` 全部内容（含 jar、surefire 报告与 `target/r3-curl/` 取证文件）；本文所有数字与响应均在清理前摘录入档。R4 如需本地复查报告，重跑 `mvnw test` 即可（DV-R3-09）。

### 2.2 测试：夹具时间窗两次修正后，全量 15 个方法 / 1 skipped 全绿

**第一轮（target/r3-test1.log，三测试类联合首跑）**：`ActivityMapperTest` 2/2 通过（23.3s，含 Spring 上下文冷启动）、`ActivitySignUpConcurrencyTest` 2/2 通过（4.569s）；`ActivitySignUpServiceTest` 3 方法中 2 个 ERROR：

```
com.yupi.springbootinit.exception.BusinessException: 报名已结束
  at ActivitySignUpServiceTest.auditAndCancelQuotaFlow(ActivitySignUpServiceTest.java:91)
  at ActivitySignUpServiceTest.signUpGuardsAndReuse(ActivitySignUpServiceTest.java:213)
```

根因（测试夹具缺陷，非生产代码）：夹具 `createActivity(title,max,needAudit,signUpEndOffsetHours)` 把 `signUpEnd = now + offset*3600_000`，开放活动多处传 `offset=0`，截止时间≈夹具构造时刻，执行到报名时 `new Date().after(signUpEnd)` 严格成立 → 40312。

**修正 1**：4 处开放活动调用末参 `0 → 24`（审核流 L86、ENDED L204、FULL L212、分页 L248；过期活动 `-1` 保持）。

**第二轮（target/r3-test2.log）**：3 个方法全部 ERROR，但错误变为 `报名尚未开始`（L91/L249/L213，27.096s）。根因：夹具把 `signUpStartTime` 锚成 `signUpEnd - 1h`，offset=+24 时开始时间落在当前时刻 +23h（未来）。

**修正 2（最终）**：开始时间取两者较早值，开放窗口固定为 `[now-1h, now+24h]`，过期窗口固定为 `[end-1h, end]`：

```java
Date signUpEnd = new Date(now.getTime() + signUpEndOffsetHours * 3600_000L);
Date signUpStart = new Date(Math.min(now.getTime() - 3600_000L, signUpEnd.getTime() - 3600_000L));
```

**第三轮（target/r3-test3.log）**：

```
Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 13.389 s
BUILD SUCCESS
```

**全量 `./mvnw.cmd test`（target/r3-test-full.log，Finished at 2026-12-17T10:55:42+08:00，Total time 22.946s）**：

| 测试类 | 方法数 | 耗时(s) | 结果 |
| --- | --- | --- | --- |
| `cache.LoginTokenManagerTest` | 2 | 12.759 | PASS |
| `MainApplicationTests` | 1 | 0.008 | PASS |
| `manager.CosManagerTest` | 1 | 0.001 | **Skipped**（R0 `@Disabled`，TD-04） |
| `mapper.ActivityMapperTest`（R3 新） | 2 | 0.055 | PASS |
| `service.ActivityCategoryServiceTest` | 2 | 0.882 | PASS |
| `service.ActivitySignUpConcurrencyTest`（R3 新） | 2 | 2.819 | PASS |
| `service.ActivitySignUpServiceTest`（R3 新） | 3 | 0.551 | PASS |
| `service.UserServiceTest` | 1 | 0.015 | PASS |
| `utils.EasyExcelTest` | 1 | 0.843 | PASS |
| **合计** | **15**（执行 14 + skipped 1） | 22.946 | **0 Failures / 0 Errors** |

> Surefire 汇总行口径为 `Tests run: 15, Failures: 0, Errors: 0, Skipped: 1`——其中 15 含 skipped 方法（与 R2 时"8 项 / 1 skipped"同口径），实际执行 14 个全部通过。新增恰好 7 个测试方法（2+3+2），与 plan §7.3 / task T5 一致。

### 2.3 `mvnw -q -DskipTests package`

```
BUILD SUCCESS
target/springboot-init-0.0.1-SNAPSHOT.jar  Length = 134,026,670 字节  LastWrite = 2026-12-17 10:56
```

### 2.4 启动与接口文档

```
Tomcat started on port(s): 8101 (http) with context path '/api'
Started MainApplication in 5.759 seconds (JVM running for 6.239)
```

- 启动日志 `ERROR` 计数 **0**；无 `BeanCreationException` / `BindingException` / `Invalid bound statement` / `Unknown column` / `APPLICATION FAILED TO START`。
- `GET /api/v2/api-docs` → 200：`paths` 原始键 **39** 个（本工程 Springfox 输出键带 `/api` 前缀），其中 `/api/` 与 `/api/setMenu` 为历史/根端点，**业务路径 37 = R2 基线 31 + 本轮 6**；6 个新键全部在册且均为 POST：

```
/api/activitySignUp/add
/api/activitySignUp/audit
/api/activitySignUp/cancel
/api/activitySignUp/export
/api/activitySignUp/list/page/vo
/api/activitySignUp/my/list/page/vo
```

---

## 3. 实际改动清单

### 3.1 新增主代码 7 个 + 测试 3 个（磁盘实测，合计 1880 行含测试）

| 层 | 文件 | 行数 |
| --- | --- | --- |
| 请求 DTO | [SignUpAddRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/signup/SignUpAddRequest.java)（`activityId`、`remark`） | 29 |
| 请求 DTO | [SignUpQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/signup/SignUpQueryRequest.java)（extends PageRequest；`activityId/status/keyword`，**无 userId**） | 38 |
| VO | [SignUpVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/SignUpVO.java)（15 业务字段 + `statusText` + 5 活动冗余字段） | 125 |
| VO | [SignUpExcelVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/SignUpExcelVO.java)（`@ExcelProperty(index=0..9)` 十列 + 日期/列宽注解） | 88 |
| Service 接口 | [ActivitySignUpService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivitySignUpService.java)（6 方法） | 76 |
| Service 实现 | [ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java)（extends `ServiceImpl<ActivitySignUpMapper, ActivitySignUp>`） | 555 |
| Controller | [ActivitySignUpController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java)（`/activitySignUp` 6 个 POST + EasyExcel 流） | 151 |
| 测试 | [ActivitySignUpConcurrencyTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivitySignUpConcurrencyTest.java)（50/10 并发 + 取消复用） | 229 |
| 测试 | [ActivitySignUpServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivitySignUpServiceTest.java)（审核名额流/守卫复用/分页 VO，3 方法） | 416 |
| 测试 | [ActivityMapperTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/mapper/ActivityMapperTest.java)（C1 超卖 + C2 非负/recount，2 方法） | 173 |

### 3.2 修改文件（2 个主代码）

| 文件 | 改动 |
| --- | --- |
| [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) | 整文件重写为 interface（保留原 4 常量）；新增 `SIGN_UP_REMARK_MAX_LENGTH=500`、`SIGN_UP_EXPORT_MAX_ROWS=10000`、`List<Integer> EFFECTIVE_SIGN_UP_STATUSES=Arrays.asList(0,1,3)`；写入 D-1 名额策略块注释，明确 plan-backend"通过时才占名额"为**废弃措辞** |
| [ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java) | ① 删除私有 `EFFECTIVE_SIGNUP_STATUSES`，detail 与 cancel 两处改用 `ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES`；② `buildActivityVOList` 的 registered 占位改为批量：收集本页 activityId → viewerId 非空时**一条** `select("activityId").eq("userId",viewerId).in("activityId",ids).in("status",常量)` → `final Set<Long> registeredIdSet` 回填（D-9）；③ 新增 `import ...constant.ActivityConstant`。审核/取消/Job/统计等 R2 已验收逻辑未动 |

关键行号（最终磁盘态）：名额调用 `increaseParticipants` [L197](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L197)、`decreaseParticipants` [L247](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L247)/[L326](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L326)；`DuplicateKeyException` 捕获转 40314 [L189](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L189)；三个写方法事务 [L113](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L113)/[L224](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L224)/[L274](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L274)；导出上限校验 [L387-L391](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L387-L391)；全仓唯一 `setCurrentParticipants` 仍为建活动初始化 [ActivityServiceImpl.java:L158](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L158)。

### 3.3 明确未改动（git/mtime 实测）

- `pom.xml`：不在 `git status` 修改列表，mtime 停留在 2026-12-16 11:15（R3 零新依赖，EasyExcel 3.1.1 为既有依赖）。
- `sql/` 目录：`git status -- sql/` 无输出，仅历史 `create_table.sql`；**未执行其中任何语句**。
- `application.yml` / `application-prod.yml` / `application-test.yml` / `MainApplication.java` 虽在 `git status` 为 M，但 mtime 均为 **2026-12-16**（11:45/12:17/12:11），其 diff 全部来自 R0/R1（Redis database 2、session store-type none、wx 配置、token 拦截器注册等），**R3 对 yml/启动类零编辑**。
- 未改任何 Entity、ErrorCode（40310–40315 已齐）、Mapper 接口/XML（名额 SQL R2 已就位，TD-08 直接启用）。
- 未执行 `git commit`（用户未明确要求）。

---

## 4. 接口用例结果总表（T-S00 ～ T-S19）

执行账号：`admin/123456`（id=1）、`r2stu01/r2stu12345`（id=4，资料补全后学号 R3S01）、`r2stu02/r2stu12345`（id=5，R3S02）、备用 `r3stu1217105906/r3stu12345`（注册返回 id=142，T-S19 已逻辑删除）。所有登录经 `POST /api/user/login` 取 `data.loginToken`（32 位），后续带 `X-Login-Token` 头。

### 4.1 T-S00/T-S01 准备与活动夹具

| 用例 | 实测结果 | 判定 |
| --- | --- | --- |
| T-S00 三用户登录 | admin/s1/s2 均 `code=0`，token 长度 32；s1/s2 `POST /user/update/my` 均 `{"code":0,"data":true}`；SQL 确认 id=4=`R3S01/R3学生甲/计算机学院/软工2301`、id=5=`R3S02/R3学生乙/计算机学院/软工2302` | PASS |
| T-S00 备用账号 | `r3stu<MMddHHmmss>=r3stu1217105906` 注册 `{"code":0,"data":"142"}` 并登录成功 | PASS |
| T-S01 建 A/B/C/E/F | s1 建 5 活动均 `code=0`：**A=48**（max=2,needAudit=0）、**B=49**（10,1）、**C=50**（过期报名窗）、**E=51**（10,1，删除阻断用）、**F=52**（10,0，取消通知用）；admin `/activity/audit` 5 次均 `code=0`；SQL 确认 48–52 全部 `status=1,currentParticipants=0`，中文 auditRemark「R3取证审核通过」无乱码 | PASS |

### 4.2 T-S02 ～ T-S09 报名主流程与守卫（活动 A=48）

| 用例 | 操作 | 实测响应 / SQL | 判定 |
| --- | --- | --- | --- |
| T-S02 | s1 报 A | `{"code":0,"data":"124"}`；行 124 `status=1`，四快照=`R3S01/R3学生甲/计算机学院/软工2301`，signUpTime 非空；A `current=1` | PASS |
| T-S03 | s1 重复报 A | `{"code":40314,"message":"请勿重复报名"}`；`current` 仍 1 | PASS |
| T-S04 | s1 取消 124 | `{"code":0,"data":true}`；SQL `status=2`、**deleteTime IS NULL**；A `current=0` | PASS |
| T-S05 | s1 再报 A | `{"code":0,"data":"124"}` —— **与 SA1 同 id**；该行 `status=1`、remark 刷新为「R3-T-S05-甲取消后重报」、signUpTime 刷新、`(48,4)` 未删行 count=1；`current=1` | PASS |
| T-S06a | s2 报 A | `{"code":0,"data":"125"}`（快照 R3S02）；`current=2` 满员 | PASS |
| T-S06b | r3 报 A | `{"code":40313,"message":"报名人数已满"}`；`current` 仍 2；无 r3 的未删报名行（失败 INSERT 随事务回滚，自增 id 留下 126 间隙，DV-R3-11） | PASS |
| T-S07a | s2 取消 125 | `code=0`；`current=1`；notification id=65「报名取消通知」`userId=4,bizType=activitySignUp,bizId=125`（通知发起人） | PASS |
| T-S07b | r3 再报 A | `{"code":0,"data":"127"}`；`current=2`；notification id=66「报名成功通知」userId=142 | PASS |
| T-S08a | s2 越权取消 124 | `{"code":40310,"message":"只能取消本人的报名记录"}`；行状态不变 | PASS |
| T-S08b | s1 取消 124 | `code=0`；A `current 2→1`（仅 127 有效）；notification id=67（bizId=124） | PASS |
| T-S08c | s1 再次取消 124 | `{"code":40315,"message":"当前报名状态不可取消"}` | PASS |
| T-S09a | s1 报过期活动 C=50 | `{"code":40312,"message":"报名已结束"}` | PASS |
| T-S09b | s1 报自建待审活动 D=53（不审核） | 先建 D=`{"code":0,"data":"53"}`（学生建活动 status=0）；报名 → `{"code":40311,"message":"活动当前不在报名中状态"}` | PASS |
| T-S09c | s1 报种子活动 id=1（status=3） | `{"code":40311,...}`；种子行只读未改 | PASS |

### 4.3 T-S10 ～ T-S13 审核状态机（活动 B=49）

| 用例 | 操作 | 实测响应 / SQL / 通知 | 判定 |
| --- | --- | --- | --- |
| T-S10a | s2 报 B（SB1=128） | `code=0,data=128`；`status=0`、B `current=1`；notification id=68「报名已提交，等待审核」userId=5 | PASS |
| T-S10b | s1（发起人）审核通过 128 | `code=0`；行 `status=1,auditUserId=4,auditTime 非空,auditRemark=NULL`；**B current 仍=1**（通过不动名额）；notification id=69「报名审核通过通知」userId=5 | PASS |
| T-S11a | r3 报 B（SB2=129） | `code=0,data=129`；`status=0`；B `current=2`；notification id=70 | PASS |
| T-S11b | 驳回 129 不带 remark | `{"code":40000,"message":"驳回报名必须填写审核意见"}`；行仍 `status=0`、`current=2` | PASS |
| T-S11c | 驳回 129 带「R3材料不全」 | `code=0`；行 `status=5,auditUserId=4,auditRemark=R3材料不全`；**B current 2→1**（驳回回补）；notification id=71「报名审核未通过通知」userId=142 | PASS |
| T-S12a | r3 重新报 B | `{"code":0,"data":"129"}` —— **复用 SB2 同 id**；`status=0`；审核三字段被清空（`auditUserId/auditTime/auditRemark` 均 NULL）；`current=2`；notification id=72 | PASS |
| T-S12b | r3 取消 129 | `code=0`；`status=2`；`current=1`（0→2 回补）；notification id=73 通知发起人 userId=4 | PASS |
| T-S13a | 审核已取消的 129 | `{"code":40315,"message":"仅待审核状态的报名可以审核"}` | PASS |
| T-S13b | 审核不存在 id=99999999 | `{"code":40400,"message":"报名记录不存在或已删除"}` | PASS |
| T-S13c | s2（非 B 发起人/非管理员）审核 128 | `{"code":40310,"message":"无权审核该活动的报名"}` | PASS |

### 4.4 T-S14 ～ T-S17 分页、导出与 registered

| 用例 | 实测结果 | 判定 |
| --- | --- | --- |
| T-S14a s1 我的报名 `{pageSize:10}` | `code=0,total="1"`，仅 124（s1 在 HTTP 流程唯一成功报名行）；含 `statusText="已取消"` 与 `activityTitle/activityStatus/activityStartTime/activityEndTime/activityLocation` 装配 | PASS |
| T-S14b 请求体注入 `"userId":5` | 响应与 T-S14a 完全相同：仍只返回 userId=4 的 124，注入被忽略（DTO 无 userId 字段 + 服务端强制本人） | PASS |
| T-S14c `pageSize=21` | `{"code":40000,"message":"分页大小需在 1~20 之间"}` | PASS |
| T-S14d 匿名 | `{"code":40100,"message":"未登录"}` | PASS |
| T-S15a s1 查 A=48 全状态名单 | `code=0,total="3"`，records=127/125/124（**含已取消**），快照与 statusText/活动字段齐全 | PASS |
| T-S15b `keyword="R3S01"` | `total="1"`，仅 124（学号快照命中） | PASS |
| T-S15c `status=2` | `total="2"`，仅 125/124 | PASS |
| T-S15d 缺 activityId | `{"code":40000,"message":"活动 id 不能为空"}` | PASS |
| T-S15e r3（非发起人）查 A | `{"code":40310,"message":"无权查看该活动的报名名单"}` | PASS |
| T-S15f 匿名查名单 | `{"code":40100,"message":"未登录"}` | PASS |
| T-S16a s1 导出 A 全量 | HTTP 200；`Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet;charset=UTF-8`；`Content-Disposition: attachment; filename="activity-sign-up-48.xlsx"; filename*=UTF-8''%E6%8A%A5%E5%90%8D%E5%90%8D%E5%8D%95-48-1797476493102.xlsx`（解码=`报名名单-48-<ts>.xlsx`）；4085 字节，头 4 字节 `50 4b 03 04`（PK 魔数） | PASS |
| T-S16b 导出 `status=2` | 同样 200/xlsx/PK，2670 字节；Python 回读 3 行（1 表头 + 2 数据） | PASS |
| T-S16c r3 导出 A | **不返回文件流**：`Content-Type: application/json`，体为 `{"code":40310,...}`（校验先于响应提交，D-4） | PASS |
| T-S16 回读内容 | 全量文件 4 行 = 表头 `['学号','姓名','学院','班级','活动标题','报名时间','状态','报名留言','审核意见','审核时间']`（**恰 10 列**）+ 3 数据行（127 已报名/r3 快照为 NULL、125 已取消/R3S02、124 已取消/R3S01），日期单元格回读 `2026-12-17 10:59:41` 等；筛选文件仅 125/124 两行 | PASS |
| T-S17a s1 重新报 A | `code=0,data=124`（再次复用，为卡片态准备有效关系） | PASS |
| T-S17b 三视角活动分页 registered（`/activity/list/page/vo`，pageSize=20） | **s1**：48(A)=true、49(B)=false、50/51/52=false；**s2**：49(B)=true（128 有效）、48(A)=false（125 已取消）、其余 false；**匿名**：全部 false。与有效报名口径 `status IN (0,1,3)` 完全一致 | PASS |
| T-S17c 无 N+1 | 应用日志实测本页仅一条：`SELECT activityId FROM activity_sign_up WHERE deleteTime IS NULL AND (userId = ? AND activityId IN (?,?,?,?,?) AND status IN (?,?,?))`（5 个活动 id 一个 IN） | PASS |

> 过程偏差：T-S17 首次请求体用 `pageSize=100`，被 R2 既有分页校验拒绝 `40000 分页大小需在 1~20 之间`（R2 DV-12 已将活动三分页统一收紧到 20）；改为 20 后通过（DV-R3-03）。

### 4.5 T-S18 R2 遗留补证与 T-S19 清理

| 用例 | 实测结果 | 判定 |
| --- | --- | --- |
| T-S18a s1 查 `GET /activity/statistics?id=48` | `code=0`：`{"activityId":"48","effectiveCount":2,"pendingCount":0,"approvedCount":2,"checkedInCount":0,"canceledCount":1,"absentCount":0,"rejectedCount":0}`（effective=current=2，非零 approved/canceled） | PASS |
| T-S18a s2 查 A 统计 | `{"code":40310,"message":"无权操作他人发起的活动"}` | PASS |
| T-S18b1 s2 报 E=51（待审） | `code=0,data=130`，`status=0` 占名额 | PASS |
| T-S18b2 s1 删除 E | `{"code":40311,"message":"该活动存在待审核的报名记录，暂不能删除"}`（R2 未实证分支补证） | PASS |
| T-S18b3 s2 取消 130 | `code=0`（0→2 回补，E `current=0`） | PASS |
| T-S18b4 s1 再删 E | `{"code":0,"data":true}`；SQL `id=51 deleteTime 非空` | PASS |
| T-S18c1/2 s1、s2 各报 F=52 | `data=131`、`data=132`，均 `status=1` | PASS |
| T-S18c3 s1 取消活动 F | `POST /activity/cancel {id:52}` → `code=0`；SQL F `status=5`、`currentParticipants=2` 保持 R2 取消语义（报名行 131/132 仍 status=1 不动）；**sendBatch 补证**：notification id=79（userId=4）、id=80（userId=5）「活动取消通知」，`notifyType=activity,bizType=activity,bizId=52`，createTime 同为 `2026-12-17 11:03:11`（连续 id、同批两条） | PASS |
| T-S19 接口清理 | s1/r3/s2/s1/s2 分别取消 124/127/128/131/132 均 `code=0`；admin 调 `/activity/delete` 删除 48/49/50/52/53 均 `code=0`（51 已由属主删除）；admin `/user/delete {id:142}` → `code=0` | PASS |
| T-S19 报名行逻辑清理 | 报名域无对外删除端点（D-2 负面清单），对 8 行 HTTP 报名执行与 MP `@TableLogic(delval="now()")` 同语义的 `UPDATE activity_sign_up SET deleteTime=NOW() WHERE activityId IN (48,49,50,51,52,53) AND deleteTime IS NULL`，`ROW_COUNT()=8`；**无物理 DELETE**（DV-R3-04） | PASS |

---

## 5. G4 关键证据

### 5.1 G4-1 并发（自动化主证据）

`ActivitySignUpConcurrencyTest#fiftyThreadsCompeteForTenSlots`：admin(id=1) 经 `ActivityService.addActivity` 建 `maxParticipants=10,needAudit=0` 活动；`userService.userRegister` 造 50 个 `r3cc<ts>000..049` 用户（口令 `r3cc12345`）；固定 50 线程池 + `CountDownLatch` 发令 + `await(120s)`，线程内经注入的代理 Bean 调 `addSignUp`（事务边界生效）。测试方法通过即代表其全部断言成立：成功恰 10、`BusinessException` code=40313 恰 40、无其他异常，并重读断言 `currentParticipants=10`、有效报名行=10、未删行=10、distinct userId=10。

收尾后物理行（夹具经 `@AfterEach` MP 逻辑删除，物理保留）显示两轮运行痕迹：

```
id  activityTitle                  status  current  max  deleted
13  R3-G4-CC-1797475955979         1       10       10   1
14  R3-G4-REUSE-1797475960114      1       1        5    1
39  R3-G4-CC-1797476137398         1       10       10   1
40  R3-G4-REUSE-1797476139992      1       1        5    1

activityId  status  physicalRows  aliveRows
13          1       10            0
39          1       10            0
```

> Hikari 默认池 10 导致获取连接排队（plan §7.3 已预期），不影响正确性：条件 UPDATE 在 activity 行锁上串行化；全类 2 方法仅 2.819s。

### 5.2 G4-2 复用同一行（接口 + SQL 双证据）

- HTTP 链 SA1=**124**：T-S02 INSERT 124 → T-S04 取消(status=2) → T-S05 重报返回 **124**（UPDATE 复用，刷新 signUpTime/快照/remark）→ T-S08 再取消 → T-S17 再报仍返回 **124** → T-S19 取消后逻辑删除。
- HTTP 链 SB2=**129**：T-S11 INSERT 129（status=0）→ 驳回 status=5 → T-S12 重报返回 **129** 且审核三字段清空 → 取消。
- 收尾 Q4（含逻辑删物理行）：

```
id   activityId  userId  status  signUpTime           deleted
124  48          4       2       2026-12-17 11:02:10  1
129  49          142     2       2026-12-17 11:00:29  1
```

每个 `(activityId,userId)` 物理行数 = 1；signUpTime 为最后一次重报时间，证明走 UPDATE 而非 INSERT（RK-05）。

### 5.3 G4-3 全库对账

见 §6.1/§6.2：名额差额查询与重复未删行查询均 Empty set。

### 5.4 G4-4 通知闭环（afterCommit，D-6）

HTTP 流程 `notification` 表实测关键行（均 `notifyType=signUp`，`bizType=activitySignUp`）：

| id | userId | 标题 | bizId | 触发点 |
| --- | --- | --- | --- | --- |
| 63 | 4 | 报名成功通知 | 124 | T-S02 |
| 64 | 5 | 报名成功通知 | 125 | T-S06 |
| 65 | 4 | 报名取消通知 | 125 | T-S07（通知发起人） |
| 66 | 142 | 报名成功通知 | 127 | T-S07 |
| 67 | 4 | 报名取消通知 | 124 | T-S08 |
| 68 | 5 | 报名已提交，等待审核 | 128 | T-S10 |
| 69 | 5 | 报名审核通过通知 | 128 | T-S10 |
| 70 | 142 | 报名已提交，等待审核 | 129 | T-S11 |
| 71 | 142 | 报名审核未通过通知 | 129 | T-S11 |
| 72 | 142 | 报名已提交，等待审核 | 129 | T-S12 重报 |
| 73 | 4 | 报名取消通知 | 129 | T-S12 |

活动取消 sendBatch 两条：id=79/80（§4.5 T-S18c）。通知统一在事务 `afterCommit` 触发、逐条 try-catch（复制 R2 `registerAfterCommit` 同语义私有实现，DV-R3-06）；通知查询/已读属 R6，本轮不做。

### 5.5 G4-5 导出与 registered

见 §4.4（PK 魔数、10 列回读、越权 JSON、三视角矩阵、IN 单条日志）。

### 5.6 G4-6 构建与合规检索

见 §2 与 §7。

---

## 6. plan §7.4 数据对账（T-S19 清理后实测）

### 6.1 全库名额一致性（期望 Empty set）

```sql
SELECT a.id, a.currentParticipants AS cur,
 (SELECT COUNT(1) FROM activity_sign_up s
   WHERE s.activityId=a.id AND s.deleteTime IS NULL AND s.status IN (0,1,3)) AS realCnt
FROM activity a WHERE a.deleteTime IS NULL
HAVING a.currentParticipants <> realCnt;
```

结果：**Empty set**（表头后无数据行；清理后未删活动仅种子 id=1/2，均无有效报名）。

### 6.2 同一活动同一用户多条未删行（期望 Empty set）

```sql
SELECT activityId, userId, COUNT(*) AS aliveRows FROM activity_sign_up
 WHERE deleteTime IS NULL GROUP BY activityId, userId HAVING COUNT(*) > 1;
```

结果：**Empty set**。

### 6.3 G4 专项与复用行

见 §5.1（G4-CC 物理活动 cur=10/10 行）与 §5.2（复用键各 1 行）。

### 6.4 通知核对（§7.4 第 5 组，收尾汇总）

```
bizType           notifyType  cnt
activitySignUp    signUp      72
activity          audit       5
activity          activity    2
```

- 72 条 `activitySignUp/signUp` 为自动化测试多轮运行 + HTTP 取证的累计事件流水（测试夹具不清理通知，与 R2 口径一致；通知表无唯一键、不影响复跑，DV-R3-10）。
- `activity/audit=5` 为 T-S01 五个活动的管理员审核通知；`activity/activity=2` 为 T-S18c sendBatch 的 79/80。

### 6.5 R3 残留核对（§7.4 第 6 组，前缀扩为 `R3-%` 与 `R3HTTP-%`、四类 r3 账号）

```
r3_acts  r3_signups  r3_users
0        0           0

alive_signups  alive_activities
0              2
```

未删报名总数 0；未删活动 2（种子 id=1/2，R3 全程未改其核心字段）。逻辑删除行物理保留（deleteTime 非空），符合 D-0。

---

## 7. plan §7.5 残留与合规检索（十项）

| # | 检查项 | 方法 | 结果 |
| --- | --- | --- | --- |
| 1 | 新增报名代码 `setCurrentParticipants` 0 命中 | 全 `src/main/java` Grep | 仅 [ActivityServiceImpl.java:L158](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L158) 建活动初始化 0（R2 既有行，因 R3 改动行号由文稿的 L162 漂移到 L158）；报名/审核/取消链路 0 命中 |
| 2 | 名额调用点白名单 | Grep `increaseParticipants\|decreaseParticipants` | 业务调用仅 `ActivitySignUpServiceImpl` L197/L247/L326；其余命中为 Mapper 接口声明（L23/L31）与常量/Javadoc 说明；不存在对 activity 的 `updateById` 写名额 |
| 3 | `DuplicateKeyException` 捕获分支 | Grep 新 Impl | import L31、`catch (DuplicateKeyException e)` L189 → 抛 `BusinessException(40314)`，唯一键兜底成立 |
| 4 | `SignUpAddRequest` 无服务端字段 | Grep `currentParticipants\|version\|auditUserId\|organizerId\|status\|userId` | 仅类 Javadoc 说明文字命中 1 行；实际字段仅 `activityId`/`remark`；Query DTO 的 `status` 为合法筛选字段（枚举校验），`userId` 不设字段 |
| 5 | R3 新文件禁用 token | 分目录 Grep `isDelete\|ASSIGN_ID\|DigestUtils\|userPassword\|sessionKey\|session_key`（signup DTO 目录、SignUp*.VO、Controller） | **0 命中** |
| 6 | 事务与定时任务 | Grep `@Transactional`/`@Scheduled` 于 SignUpServiceImpl | 3 个写方法各带 `@Transactional(rollbackFor = Exception.class)`（L113/L224/L274，均 public 代理方法）；报名域 **0 个 `@Scheduled`**（爽约 Job 归 R4） |
| 7 | pom/yml/sql/启动类零增量 | `git status --short` + mtime | `pom.xml`、`sql/` 无修改条目；三份 yml 与 MainApplication 的 M 状态全部是 R0/R1 既有 diff（mtime 2026-12-16），R3 零编辑（§3.3） |
| 8 | git 改动面与清单一致、无临时文件入库 | `git status --short` | R3 条目恰为：M `ActivityConstant.java`、`ActivityServiceImpl.java`；`??` 报名 7 主文件 + 3 测试 + `doc/2026-12-17/` 三件套；`target/` 被忽略，无任何 `target/r3-*`、xlsx、日志进入 Git 状态 |
| 9 | 导出错误路径返回 JSON | T-S16c 实测 | 越权响应 `Content-Type: application/json` + 40310 JSON；成功文件 PK 魔数且 Python 可回读 10 列（EasyExcel 产物为标准 OOXML zip） |
| 10 | 收尾残留为 0 | §6.5 SQL | r3 活动/报名/用户未删计数均 0；时间戳账号（`r3cc*`/`r3su*`/`r3mc*`/`r3stu1217105906`）均逻辑删除且账号带时间戳，不影响复跑（user 唯一键不含 deleteTime，D-0 已接受） |

---

## 8. 偏差与实现说明（相对 plan/task 文稿）

| 编号 | 偏差/说明 | 处置 |
| --- | --- | --- |
| DV-R3-01 | ServiceTest 夹具报名窗口两次修正：offset=0 导致截止≈当前（40312），改 +24h 后开始时间又被锚到未来（40312「尚未开始」），最终开始取 `min(now-1h, end-1h)`（§2.2） | **仅测试夹具代码缺陷**，生产代码与契约未变；第三次起 3/3 通过，全量无回归 |
| DV-R3-02 | plan-backend 接口表"审核通过时才占名额"与名额策略段/C8/recount SQL 冲突 | 按 plan D-1 裁决顺序执行**报名即占名额**（0/1 均 increase，通过 0→1 不动名额，驳回/取消 decrease）；废弃措辞已以注释写入 [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java)，建议 R9 文档收敛时回改 plan-backend |
| DV-R3-03 | T-S17 首查用 pageSize=100 被 R2 既有 `PAGE_SIZE_MAX=20` 拒绝（活动分页同样 ≤20，R2 DV-12） | 改 20 后通过；R3 两个报名分页本就按 D-8 用 20，无代码改动；若 R7 需要大页看板再按 R2 DV-12 流程评估 |
| DV-R3-04 | 报名域无删除端点（D-2 不新增组织者端点），T-S19 的 8 行 HTTP 报名以手工 SQL `UPDATE ... SET deleteTime=NOW()` 逻辑清理 | 与 MP `@TableLogic(value="null",delval="now()")` 生成的 SQL 同语义，**非物理 DELETE**；活动 6 个（48/49/50/52/53 admin、51 属主）与用户 142 全部经应用接口删除；自动化测试夹具则全部走 MP `delete` 清理 |
| DV-R3-05 | `/v2/api-docs` 原始 path 键为 **39** 个（R2 文稿口径 33）：本工程 Springfox 键统一带 `/api` 前缀，且含 `/api/`、`/api/setMenu` 两个历史/根端点 | 扣 2 个历史端点后业务路径 **37 = 31 + 6**，与 plan"31→37"一致；计数口径差异，无功能问题 |
| DV-R3-06 | `registerAfterCommit(Runnable)` 在 ActivitySignUpServiceImpl 内复制 R2 [ActivityServiceImpl.java:L859](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L859) 同语义私有实现（R2 方法体 L859–L878，含无事务立即执行分支与兜底 try-catch；R3 副本位于 [L533](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L533)） | D-6 明确不重构 R2 已验收类；R9 收敛为公共事务后回调组件 |
| DV-R3-07 | 导出 10000 上限（D-4）未做运行时超限实测（需造 10001 行，污染大、收益低） | 以代码为证：[L387-L391](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L387-L391) 先 `count`，`>10000` 在写响应前抛 40000，再以 `LIMIT 10000` 兜底 count 与取数间增量；正常/筛选/越权三条路径均已实测 |
| DV-R3-08 | Surefire 汇总 `Tests run: 15` 含 1 个 `@Disabled`（实际执行 14） | 与 R2"8 项/1 skipped"同口径；plan §1.2 G4-6"约 15 项/1 skipped，以 surefire 为准"的预期精确命中 |
| DV-R3-09 | 取证后复跑 `clean compile` 归档，`target/`（jar、surefire 报告、r3-curl 全部请求/响应/xlsx、r3-*.log）被 Maven clean 回收（系统回收站另有记录） | 关键响应/SQL/文件解析结果已全文摘入本文；R4 需要机器可读报告时重跑 `mvnw test`（约 23s）即可再生成 |
| DV-R3-10 | `notification` 表不被测试夹具清理，累计 72 条 `activitySignUp/signUp`（含测试多轮与 HTTP） | 通知为只增事件流水（R6 才做查询/已读），无唯一键、不影响业务与复跑；HTTP 关键行 id=63–73、79/80 已在 §5.4 留证 |
| DV-R3-11 | T-S06b 满员失败的报名尝试在自增主键上留下 id=126 间隙（成功行 125 之后直接是 127） | InnoDB auto-increment 不随事务回滚回收，属正常现象；失败事务无报名行、无名额变化（40313 由条件 UPDATE 返回 0 触发整体回滚） |

---

## 9. 未验证项与 R4 交接

1. **G4 已闭环，TD-08 关闭**：`increaseParticipants/decreaseParticipants` 现有 3 个业务调用点（报名占名额、取消回补、驳回回补），`ActivityMapperTest` 实测 C1（max=1 第二次 increase 返回 0 不超卖；max=0 两次均返回 1 兼容不限）与 C2（current=0 时 decrease 返回 0 不为负；increase→decrease 归零；recount 对 status 0/1/2/3/5 五行返回 3），并发由 50/10 自动化用例背书。
2. **可复用账号（保留在库）**：`admin/123456`（id=1）；`r2stu01/r2stu12345`（id=4，资料已补为 R3S01/R3学生甲/计算机学院/软工2301）、`r2stu02/r2stu12345`（id=5，R3S02/R3学生乙/同院/软工2302）。注意 id=4/5 的学号已由 NULL 更新为 R3S01/R3S02（T-S00 计划内授权）；种子 id=2（2023010101）未动。
3. **环境状态**：后台 jar 已停止（8101 实测 down）；Redis PID 30120 为用户既有进程，保持运行未杀；最终 `clean compile` 后 `target/` 仅含编译产物（无 jar）；MySQL 全程零 DDL、零物理 DELETE/TRUNCATE。
4. **R4（签到 G5）入口事实**：`SignUpStatusEnum` 的 3 已签到/4 爽约本轮只被识别（有效集 `0,1,3`、可复用集 `2,4,5`），**不产生 3/4 流转**；R4 需实现 HMAC 时间片签到码（60s 切片容忍 1 片）、扫码签到（活动进行中 + 有效报名 + 重复 40316 + 迟到判定）、手动补签/作废、`SignUpAbsentJob`（`ActivityConstant.ABSENT_DELAY_MINUTES=30` 已就位，活动 endTime+30min 未签到置 4）、签到名单分页；错误码 40317 等按 plan-backend 增补（R3 未新增错误码）。
5. **留给 R6/R9 的收敛项**：通知查询/已读/未读数与 `/notification/**` 归 R6；`registerAfterCommit` 双份私有实现、plan-backend D-1 废弃措辞、TD-11/TD-12 凭据与 yml 重复、TD-13 全量备份（A9）仍未执行——R3 再次全程无 DDL/无物理删除，风险面可控，但建议 R4 开工前由用户完成一次 `casp_db` 备份或书面接受继续无备份。
6. **根总纲回写**：本文完成后按 §0.2 回写 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v2.2 → v2.3（表头、§2.1/2.2、§2.3、§2.4、§3/§7、§8、§9），并同步勾选 [R3 task](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R3-sign-up-10-21-33-task.md) 全部条目。

---

## 10. 产出物

- 方案：[R3-sign-up-10-21-33-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R3-sign-up-10-21-33-plan.md)（十章，D-0～D-9 已批准）
- 任务：[R3-sign-up-10-21-33-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R3-sign-up-10-21-33-task.md)（T1～T8 全部完成）
- 执行记录：本文
- 代码：7 个新增主文件 + 3 个新增测试类 + 2 个修改文件（§3）
- 测试：全量 15 方法（14 执行 + 1 skipped）0 失败 0 错误；G4-1/G4-2 自动化证据 + T-S00～T-S19 接口/SQL/文件/通知证据（§4～§6）
- 根总纲：build 完成后已按 §0.2 回写 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)（v2.3）
