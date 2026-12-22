# R4 签到与爽约闭环 · 构建/验证报告（Build）

- 前缀：`R4-check-in-11-57-01`
- 对应 Plan：[R4-check-in-11-57-01-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R4-check-in-11-57-01-plan.md)（已批准）
- 对应 Task：[R4-check-in-11-57-01-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R4-check-in-11-57-01-task.md)
- 构建日期：2026-12-17（编码/取证窗口 11:57–13:00，UTC+8）
- 运行环境：Windows + Corretto JDK `1.8.0_514`、Maven Wrapper、MySQL 8.0.46（127.0.0.1:3306 / `casp_db`，PID 8048）、Redis 6379（PID 30120）
- 最终结论：**R4 范围全部完成，T-C00～T-C18 全项闭合；全量测试 26 个（0 失败 / 0 错误 / 1 既有跳过）；G5 三表一致在“存活数据”口径下通过。** 过程发现并闭环 3 个偏差（**DV-R4-01 / DV-R4-02 / DV-R4-03**），其中 DV-R4-03 为计划内部冲突导致的真实名额缺陷，已修复并以集成断言回归。**未执行任何 git commit。**

---

## 0. 结论速览（门禁对照）

| 门禁 | 计划要求 | 实际结果 | 结论 |
| --- | --- | --- | --- |
| 5 个签到接口 | GET `/code`、POST `/do`、`/manual`、`/list/page/vo`、`/invalid` | 全部实现并经 HTTP 实测；api-docs 共 44 path，扣 2 个根/菜单路径后 **42 个业务接口**（R3 37 + R4 5） | PASS |
| G5 关键错误码 | 40317 过期码 / 40315 未报名 / 40316 重复签到，另含 40310/40100/40311/40000/40400 | 均有 HTTP 或集成测试证据（§5、§6） | PASS |
| G5 三表一致 | 同 `(activityId,userId)` 未删签到唯一；status=3 报名必有有效签到；名额对账为空 | 清理前仅 Q1 因 DV-R4-03 出现 **id=102 一行差异**；修复后最终 Q1/Q2/Q3/Q4/Q4b 全 Empty（§7） | PASS（含 DV-R4-03 修复） |
| 自动化测试 | 新增 4 Manager 单测 + 7 集成用例，全量不回归 | R4 新增 **11/11 通过**；全量 **26**：Failures 0、Errors 0、Skipped 1（既有 `CosManagerTest`） | PASS |
| 打包/启动 | `mvn package` 成功，jar 可独立启动 | 12:54:12 重新打包；最终 jar 12:58:08 冷启动 12.264s 成功，冒烟通过后已停 | PASS |
| 数据安全 | 零 DDL、不执行 `create_table.sql`、零物理 DELETE/TRUNCATE；仅 MP/`UPDATE deleteTime` 逻辑清理 | 全程无 DDL、无物理删除；清理 4 活动/3 签到/6 报名/1 用户全部为逻辑删除，物理行保留（§7.3） | PASS |
| 变更控制 | 不改 `pom.xml`、`application*.yml`、`sql/`、启动类、拦截器 | R4 时间窗（≥12-17 11:57）内上述文件 **零修改**（§8.1） | PASS |
| 文档回写 | 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) 至 v2.4、勾选 task | 本报告 + task 勾选 + 根 plan v2.4 同批完成 | PASS |

> 重要如实说明：T-C14 的 HTTP/Job 取证发生在 **DV-R4-03 修复前的第三实例 jar（PID 18016，12:37 构建）**，该证据真实记录了缺陷现象（C4 名额 2 vs 有效报名 0）。缺陷在取证后修复，修复正确性由 `ActivityCheckInServiceTest.absentJobMarking` 新增名额断言（连真实 MySQL）保证，最终 jar 另做冷启动冒烟；**未再为修复重放全套 HTTP 场景**（理由与边界见 §9.3）。

---

## 1. 交付物清单

### 1.1 新增主代码（10 个 Java + 1 个 XML，共 1241 行）

| # | 文件 | 行数 | 职责 |
| --- | --- | ---: | --- |
| 1 | [CheckInRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInRequest.java) | 34 | 学生签到入参：`activityId/code/location`（**无 userId**，身份取登录态） |
| 2 | [ManualCheckInRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/checkin/ManualCheckInRequest.java) | 35 | 管理员补签入参：`activityId/userId/type` |
| 3 | [CheckInQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInQueryRequest.java) | 42 | 分页名单查询：`activityId/status/checkInType/keyword` + 继承 `PageRequest`（**无 userId**） |
| 4 | [CheckInCodeVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CheckInCodeVO.java) | 30 | 签到码出参：`code/expireTime` |
| 5 | [CheckInVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CheckInVO.java) | 120 | 名单行：签到字段 + 3 个文案/冗余（statusText、checkInTypeText、activityTitle/起止/地点） |
| 6 | [CheckInCodeManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/CheckInCodeManager.java) | 147 | 无状态 HMAC-SHA256 时间片码：`generate/verify/codeForSlot`，构造注入密钥，容忍 ±1 片 |
| 7 | [ActivityCheckInService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityCheckInService.java) | 70 | 签到领域接口（5 个业务方法） |
| 8 | [ActivityCheckInServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java) | 532 | 核心实现：固定写入顺序、作废复用同 id、条件 CAS、分页白名单、VO 装配 |
| 9 | [ActivityCheckInController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityCheckInController.java) | 123 | `/activityCheckIn`：1 GET + 4 POST；IP 经 `NetUtils` 取得后透传 |
| 10 | [SignUpAbsentJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/SignUpAbsentJob.java) | 60 | 爽约扫描：cron 可配（默认 5 分钟）、批量 200、逐 id try-catch 隔离，**类/方法均无 `@Transactional`** |
| 11 | [ActivitySignUpMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivitySignUpMapper.xml) | 48 | `listAbsentCandidateIds` + `casMarkAbsent` 两条自定义 SQL，所有表显式 `deleteTime IS NULL` |

### 1.2 新增测试（2 个，共 684 行，11 个用例）

| 文件 | 行数 | 用例数 | 内容 |
| --- | ---: | ---: | --- |
| [CheckInCodeManagerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/manager/CheckInCodeManagerTest.java) | 96 | 4 | 格式/同片稳定、±1 片通过、±2 与篡改/跨活动失败、expireTime 边界 |
| [ActivityCheckInServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java) | 588 | 7 | 正常/迟到、码与报名门禁、补签/作废/复用、分页 VO、爽约 Job（**含 DV-R4-03 名额断言**）、进行中/时间窗 OR 判定 |

### 1.3 修改的既有文件（4 个，均为追加式）

| 文件 | 当前总行数 | R4 追加内容 |
| --- | ---: | --- |
| [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) | 92 | 6 个签到常量：迟到 15 分钟、码长 6、片长 60s、容忍 1 片、码/地点长度上限 |
| [ActivitySignUpMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivitySignUpMapper.java) | 39 | `listAbsentCandidateIds`、`casMarkAbsent` 声明 + 中文 Javadoc |
| [ActivitySignUpService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivitySignUpService.java) | 113 | 4 个报名域方法：`casMarkCheckedIn`（1→3）、`casRevertCheckedIn`（3→1）、候选扫描、`casMarkAbsent` |
| [ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) | 618 | 文件末尾 R4 region 实现 4 方法；**DV-R4-03 强化 `casMarkAbsent`：加事务并在 CAS 成功后回补名额**（§4.3） |

> [ActivityCheckInMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityCheckInMapper.java)、[ActivityCheckIn.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivityCheckIn.java)、两个签到枚举、[IdRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/IdRequest.java) 均为 R1 已存在文件，本轮直接使用，未修改。

---

## 2. 构建与自动化测试

### 2.1 构建命令与结果

```bash
export JAVA_HOME="C:\\Users\\joel\\.jdks\\corretto-1.8.0_514"
./mvnw.cmd test                 # 全量，日志 target/r4-full-test-dv03.log
./mvnw.cmd -q -DskipTests package   # 产物 target/springboot-init-0.0.1-SNAPSHOT.jar
```

- R4 定向（修复后）：`Tests run: 11, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS`（约 1m39s，含 Spring 上下文）。
- 全量（2026-12-17 12:53:44 完成，Total 1:17 min）：

```text
LoginTokenManagerTest ............ Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
MainApplicationTests ............. Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
CheckInCodeManagerTest ........... Tests run: 4, Failures: 0, Errors: 0, Skipped: 0   (0.008s)
CosManagerTest ................... Tests run: 1, Skipped: 1（既有 @Disabled，未改动）
ActivityMapperTest ............... Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
ActivityCategoryServiceTest ...... Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
ActivityCheckInServiceTest ....... Tests run: 7, Failures: 0, Errors: 0, Skipped: 0   (15.057s)
ActivitySignUpConcurrencyTest .... Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
ActivitySignUpServiceTest ........ Tests run: 3, Failures: 0, Errors: 0, Skipped: 0
UserServiceTest .................. Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
EasyExcelTest .................... Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
Total: Tests run: 26, Failures: 0, Errors: 0, Skipped: 1 — BUILD SUCCESS
```

- 打包：`target/springboot-init-0.0.1-SNAPSHOT.jar`，134,055,116 字节，**2026-12-17 12:54:12** 重新生成，`PKG_EXIT=0`。

### 2.2 最终 jar 冷启动冒烟（修复后产物）

```bash
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar \
  "--casp.activity.status-job-cron=0 0 3 1 1 *" \
  "--casp.checkin.absent-job-cron=0 0 3 1 1 *"   # 冒烟期间禁用两个定时任务
```

- 12:58:08 `Tomcat started on port(s): 8101 (http) with context path '/api'`；12:58:09 `Started MainApplication in 12.264 seconds`，无异常堆栈（PID 20760）。
- `GET /api/v2/api-docs` → HTTP 200，64970 字节，**44 个 path key**，5 个 R4 路径全部在册（`/code` GET、`/do`、`/manual`、`/list/page/vo`、`/invalid` POST）。
- 匿名 `GET /code?activityId=999`、匿名 `POST /list/page/vo`、匿名 `POST /do`（空体）均在参数解析前被登录拦截，统一：

```json
{"code":40100,"data":null,"message":"未登录"}
```

- 冒烟后已用 StopCommand 停止该 jar，PID 20760 退出，8101 无 LISTENING。

---

## 3. HTTP 取证环境与夹具（T-C00/T-C01）

证据目录：[target/r4-http/](file:///d:/Code/campus-activity-service-platform/target/r4-http/)（构建中间产物，`mvn clean` 会清除；关键摘录已固化在本报告）。

### 3.1 账号（token 不落文档）

| 角色 | 账号 / 口令 | id | 用途 |
| --- | --- | ---: | --- |
| 管理员 | `admin/123456` | 1 | 取码、补签、作废、名单、删活动 |
| 学生甲 | `r2stu01/r2stu12345` | 4 | 学号 R3S01 / 姓名 R3学生甲 |
| 学生乙 | `r2stu02/r2stu12345` | 5 | 学号 R3S02 / 姓名 R3学生乙 |
| HTTP 新学生 | `r4stu1797481730/r4stu12345` | 246 | 注册返回 `"data":"246"`；studentNo/userName 为 NULL，验证 VO 快照回退 |

登录 `POST /api/user/login`，响应 `data.loginToken`；后续请求头 `X-Login-Token: <token>`。token 仅存于 `target/r4-http/token-*.txt` 与 `login-*.json`，**本报告不记录明文**，收尾已按 Task T-C18 清理这些含 token 临时文件（§9.4）。

### 3.2 四个活动（admin 经 `/api/activity/add` 创建，code=0，再以条件 UPDATE 改写精确时间窗）

| 编号 | activityId | 标题（时间戳后缀 1797481777） | 相对 12:30 的时间窗 |
| --- | ---: | --- | --- |
| C1 | **99** | `R4-HTTP-C1-1797481777` | start 12:24:49（-5m）/ end 14:29:49（+120m）：进行中 |
| C2 | **100** | `R4-HTTP-C2-1797481777` | start 13:29:49（+60m）/ end 15:29:49（+180m）：未开始 |
| C3 | **101** | `R4-HTTP-C3-1797481777` | start 12:09:49（-20m）/ end 13:29:49（+60m）：迟到窗口 |
| C4 | **102** | `R4-HTTP-C4-1797481777` | start 09:19:49（-190m）/ end 11:58:49（-31m）：已结束超 30 分钟，爽约候选 |

公共字段：categoryId=1、location=`R4-Lab`、maxParticipants=10、needAudit=0（报名直接 status=1 并占名额）。

### 3.3 六条报名（`POST /api/activitySignUp/add`，响应 data 为 signupId）

| signupId | 活动 | 用户 | 终态 status | 业务含义 |
| ---: | ---: | ---: | ---: | --- |
| 236 | 99 | 4 | **3 已签到** | SA1；签到 id=33 作废后同 id 复用重签 |
| 237 | 99 | 5 | **3 已签到** | SA2；管理员补签，签到 id=35 |
| 238 | 100 | 4 | 1 已报名 | C2 未开始，保持未签到 |
| 239 | 101 | 5 | **3 已签到** | C3 迟到扫码，签到 id=34 |
| 240 | 102 | 4 | **4 爽约** | 12:38:20 被 `SignUpAbsentJob` 翻转 |
| 241 | 102 | 246 | **4 爽约** | 12:38:20 被 `SignUpAbsentJob` 翻转 |

### 3.4 三条未物理删除的签到行（清理后仍保留，仅 deleteTime 置值）

| checkinId | 活动/用户/报名 | 终态 | 关键事实 |
| ---: | --- | --- | --- |
| **33** | 99 / 4 / 236 | type=1 扫码 / status=1 正常 | 首码 `4b9d97` 建 status=1；T-C12 置 status=4（不写 deleteTime）；T-C13 用新码 `4cf323` **复用同一 id=33** 条件 UPDATE 回 status=1，`(99,4)` 未删行恒为 1；createTime 保留 12:32:14，updateTime 收尾为 12:47:46 |
| **34** | 101 / 5 / 239 | type=1 / status=2 迟到 | 码 `71abd6`；SQL 实测签到时间晚于 start 约 24 分钟（>15 分钟容忍窗） |
| **35** | 99 / 5 / 237 | type=4 补签 / status=3 补签 | code/location 为 NULL；ipAddress 落库 `172.31.96.1`（见 DV 备注 §9.2） |

---

## 4. T-C00～T-C18 取证结果

> 表中“证据”列对应 `target/r4-http/` 内文件名或本报告章节。所有 HTTP 均经 `curl.exe` 实发；响应体为实际落档内容（仅做格式截断）。

### 4.1 接口功能与权限（T-C02～T-C13）

| 用例 | 场景 | 实际响应 / 结果 | 结论 | 证据 |
| --- | --- | --- | --- | --- |
| T-C02a | admin 取 C1 签到码 | `code=0`，`data.code="4b9d97"`（6 位 `[0-9a-f]`），`expireTime="2026-12-17 12:34:00"` | PASS | `resp-code-C1.json` |
| T-C02b | 学生取码 | `40310 无权获取该活动的签到码` | PASS | 会话 HTTP |
| T-C02c | 匿名取码 | `40100 未登录` | PASS | 会话 HTTP / 终验 §2.2 |
| T-C02d | 不存在活动 id=999999 | `40400 活动不存在或已删除` | PASS | 会话 HTTP |
| T-C02e | **缺 activityId**（DV-R4-01 复验） | 修复后统一 `40000 活动 id 非法`（不再是 Spring 默认 400 错误体） | PASS | 会话 HTTP；§8.2 |
| T-C03 | OpenSSL 独立验算 | slot=`29958032`，message=`9929958032`，`printf %s "$message" | openssl dgst -sha256 -hmac "$secret"` 全值 `4b9d97e0c4530fa87f6a10a15a4c0340cc542a83955dd361fa7a06e15d8cb133`，前 6 位与 API 完全一致 | PASS | `ossl-digest.txt` |
| T-C04 | s1 用有效码首次签到 C1 | `{"code":0,"data":true}`；checkin id=33、signup 236→3 | PASS | `do-C1-s1.json`、`resp-do-C1-s1.json` |
| T-C05 | 同码重复 / slot+1 新码重复 | 两次均 `40316 请勿重复签到`（新码 `4cf323` 也被幂等拦截，直至作废） | PASS | `resp-T-C05a.json`、`resp-T-C05b.json` |
| T-C06a | slot-5 过期码 `0f569b` | `40317 签到码错误或已过期` | PASS | `resp-T-C06a.json` |
| T-C06b | 篡改码 `000000` | `40317` | PASS | `resp-T-C06.json`/`resp-T-C06b.json` |
| T-C06c | 跨活动码（用 C2 activityId 计算后提交 C1，`a09b76`） | `40317`（message 参与 HMAC 绑定 activityId） | PASS | `resp-T-C06c.json` |
| T-C07a | r4stu（未报 C1）签到 C1 | `40315 未查询到有效报名记录，无法签到` | PASS | `resp-T-C07a.json` |
| T-C07b | r4stu 对已结束 C4 签到 | `40311 活动未在签到时间内，无法签到` | PASS | `resp-T-C07.json`、`resp-T-C07b.json` |
| T-C08a | s1 对未开始 C2 签到 | `40311` | PASS | `resp-T-C08a.json` |
| T-C08b | s1 对无报名的活动 id=1 签到 | `40315` | PASS | `resp-T-C08b.json` |
| T-C09 | s2 对 C3 迟到签到（码 `71abd6`） | `code=0`；checkin id=34 `status=2`（迟到），signup 239→3 | PASS | `resp-T-C09.json`、§3.4 |
| T-C10a | admin 补签 C1 / user5 / type=4 | `code=0`；checkin id=35 type=4/status=3，signup 237→3 | PASS | `manual-T-C10a.json`、`resp-manual-T-C10a.json` |
| T-C10b | 重复补签同一用户 | `40316 该用户已签到，请勿重复操作` | PASS | `resp-manual-T-C10b.json` |
| T-C10c | 给未报名 C1 的 user246 补签 | `40315 该用户未查询到有效报名记录，无法补签` | PASS | `resp-manual-T-C10c.json` |
| T-C10d | 学生越权调 manual | `40310 无权为该活动补签` | PASS | `resp-manual-T-C10d.json` |
| T-C10e | type=1（扫码）走手动接口 | `40000 手动操作仅支持补签类型` | PASS | `resp-manual-T-C10e.json` |
| T-C10f | type=99 非法枚举 | `40000 签到类型值非法` | PASS | `resp-manual-T-C10f.json` |
| T-C11a | C1 分页默认（pageSize=10） | `code=0`，total=2（id=33、35），默认 `checkInTime DESC`；记录含 `statusText`（正常/补签）、`checkInTypeText`（扫码/补签）与 activityTitle/start/end/location 冗余 | PASS | `resp-list-T-C11a.json` |
| T-C11b | `status=1` 筛选 | 仅 id=33 一条 | PASS | `resp-list-T-C11b.json` |
| T-C11c | `checkInType=4` 筛选 | 仅 id=35 一条 | PASS | `resp-list-T-C11c.json` |
| T-C11d | `keyword=R3S01` | 命中 id=33（按 studentNo 分组 OR 匹配） | PASS | `resp-list-T-C11d.json` |
| T-C11e | pageSize=21 | `40000 分页大小需在 1~20 之间` | PASS | `resp-list-T-C11e.json` |
| T-C11f | 缺 activityId | `40000 活动 id 不能为空` | PASS | `resp-list-T-C11f.json` |
| T-C11g | 学生越权查名单 | `40310 无权查看该活动的签到名单` | PASS | `resp-list-T-C11g.json` |
| T-C11h | 匿名查名单 | `40100 未登录` | PASS | `resp-list-T-C11h.json` |
| T-C12a | admin 作废 checkin id=33 | `code=0`；行置 `status=4` 且 **deleteTime 仍为 NULL**；signup 236 由 3 条件 CAS 回 1 | PASS | `invalid-CI1.json`、SQL 对账 |
| T-C12b | 重复作废 id=33 | `40315`（状态已不在 1/2/3，条件 UPDATE 0 行） | PASS | 会话 HTTP |
| T-C12c | 学生越权作废 | `40310` | PASS | 会话 HTTP |
| T-C13 | 作废后取新码 `4cf323` 并由 s1 重新 `/do` | `code=0`；**仍为 checkin id=33**，status=1/type=1，`(99,4)` 未删行 count=1；signup 236 由 1→3；未新增行、未撞唯一键 | PASS（G5-4 关键证据） | `resp-code-C1-new.json`、`do-T-C13.json`、`sql-final-rowstate.txt` |

### 4.2 定时爽约 Job（T-C14，含 DV-R4-03 发现）

第三实例以分钟级 cron 启动（仅用于取证）：

```bash
--casp.activity.status-job-cron=0 0 3 1 1 *      # 禁用活动状态 Job
--casp.checkin.absent-job-cron=20 * * * * *      # 每分钟第 20 秒触发爽约 Job
```

- Job 前候选查询恰好返回 signup **240、241**（C4 已结束 31 分钟 > 30 分钟延迟，且无 status∈(1,2,3) 的有效签到）；236/237/239 有有效签到被 `NOT EXISTS` 排除，238 所属 C2 未结束被时间条件排除。
- 日志 [r4-app3.log](file:///d:/Code/campus-activity-service-platform/target/r4-app3.log) 第 54、62 行（文件中文因 Windows 编码呈 mojibake，但类名/时间/id 清晰）：

```text
2026-12-17 12:38:20.788  INFO 18016 --- [scheduling-1] c.y.springbootinit.job.SignUpAbsentJob : ... signUpId=240
2026-12-17 12:38:20.793  INFO 18016 --- [scheduling-1] c.y.springbootinit.job.SignUpAbsentJob : ... signUpId=241
```

- 两条报名 `updateTime=2026-12-17 12:38:20`、`status=4`；第二次 cron 触发后无新翻转日志、updateTime 不变 → **Job 幂等通过**。
- **但同轮名额对账 Q1 出现 1 行差异（DV-R4-03）**：活动 102 `currentParticipants=2`，而 `status IN (0,1,3)` 有效报名计数为 0（240/241 已为 4）。详见 §8.3，已在代码层修复并回归。

### 4.3 文档/接口契约（T-C16）

- 正确文档地址为 `GET http://127.0.0.1:8101/api/v2/api-docs`（直接访问 `/v2/api-docs` 因 context-path 为 `/api` 得到 404 HTML）。
- 共 **44 个 path key**；扣除历史根路径 `/api/` 与 `/api/setMenu` 两个非业务键，得 **42 个业务接口**（R3 37 + R4 5）。
- R4 五个路径与方法逐一核对无误（§2.2 终验再次确认）。
- `GET /api/doc.html` → HTTP 200，1892 字节，为 knife4j-vue 入口 HTML（`doc-html.txt` 存档）。

### 4.4 清理、合规与最终对账（T-C15/T-C17/T-C18）

见 §7（清理与对账）、§8（合规检索）。

---

## 5. 关键独立验算：HMAC 签到码（T-C03）

签到码算法（[CheckInCodeManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/CheckInCodeManager.java)）：

1. `slot = floor(currentTimeMillis / 1000 / 60)`（60 秒一个时间片）；
2. `message = activityId + "" + slot`（**无分隔符**，避免 `9|95` 与 `99|5` 之类拼接歧义）；
3. `HmacSHA256(message, secret)` 输出 hex 小写，截取前 6 位；
4. 校验接受 `slot-1 / slot / slot+1`；`expireTime = new Date((slot + 2) * 60 * 1000L)`。

T-C03 对 C1（activityId=99）当前片独立验算：`slot=29958032`、`message=9929958032`，openssl 结果前 6 位 `4b9d97`，与 `GET /code` 返回逐字符一致，证明服务端无状态算法与设计相符、可被外部独立复算。

---

## 6. G5 一致性与 SQL 对账口径

对账 SQL 完全采用 Plan §7.4（[plan L517-L568](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R4-check-in-11-57-01-plan.md#L517-L568)），其中名额对账使用 `HAVING currentParticipants <> realCnt`。

### 6.1 清理前（2026-12-17 12:47:05，存档 `sql-T-C15-T-C18-before.txt`）

| 检查 | 结果 |
| --- | --- |
| Q1 名额不一致 | **1 行：id=102 / C4 / cur=2 / realCnt=0（DV-R4-03）** |
| Q2 同 `(activityId,userId)` 多条未删签到 | Empty |
| Q3 有效签到但报名非 status=3 | Empty |
| Q4 status=3 报名缺有效签到 | Empty |
| Q4b 爽约候选（Job 后） | Empty |
| Q6 R4 残留 | 活动 4 / 签到 3 / 报名 6 / r4 用户 1 |
| Q5 总览（标量子查询修正版，DV-R4-02） | C1 cur=2：su(1)=0、su(3)=2、ci 正常 1 + 补签 1；C2 cur=1：su(1)=1；C3 cur=1：su(3)=1、ci 迟到 1；C4 cur=2：su(4)=2 |

### 6.2 清理后 / 最终（2026-12-17 12:47:45 清理；12:57:15 终验，存档 `sql-T-C15-cleanup.txt`、`sql-T-C18-final.txt`）

- Q1（仅存活活动）、Q2、Q3、Q4、Q4b：**全部 Empty**。
- Q6 R4 残留：**0 / 0 / 0 / 0**（含 JUnit 的 `R4-SVC-*` 活动与 `r4t*` 用户，均由测试 `@AfterEach` 逻辑删除）。
- 物理行保留且已标记删除（`deleteTime IS NOT NULL`）：

```text
phys_acts=4  acts_del=4 | phys_ci=3  ci_del=3 | phys_su=6  su_del=6 | user246_del=1
```

- 收尾物理终态（`sql-final-rowstate.txt`，不带 deleteTime 过滤）：
  - checkin 33：type=1/status=1/code=`4cf323`（复用行，createTime 仍为 12:32:14）；34：type=1/status=2；35：type=4/status=3；三行 del=1。
  - signup 236/237/239 status=3，238 status=1，240/241 status=4；六行 del=1。
  - 活动 99/100/101/102 均 del=1；其 `currentParticipants` 冻结为 2/1/1/2（**C4 的 2 是 DV-R4-03 修复前的历史冻结值**，因活动已逻辑删除不参与 Q1，按“不额外改写业务数据”原则未追溯调整，见 §8.3/§9.3）。

---

## 7. T-C15 数据清理执行记录（零物理删除）

### 7.1 API 逻辑删除活动

`POST /api/activity/delete`，body `{"id":99|100|101|102}`，均：

```json
{"code":0,"data":true,"message":"ok"}
```

[ActivityServiceImpl.deleteActivity](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java) 仅拦截存在 `status=0` 待审核报名的活动；本批报名为 1/3/4，故允许删除；该方法经 MyBatis-Plus 逻辑删除把活动 `deleteTime` 置值（清理前复查四活动 `deleted=1`）。

### 7.2 SQL 逻辑清理（只 UPDATE，不 DELETE）

```sql
UPDATE activity_check_in c JOIN activity a ON a.id = c.activityId
   SET c.deleteTime = NOW() WHERE a.activityTitle LIKE 'R4-%' AND c.deleteTime IS NULL;  -- 3
UPDATE activity_sign_up s JOIN activity a ON a.id = s.activityId
   SET s.deleteTime = NOW() WHERE a.activityTitle LIKE 'R4-%' AND s.deleteTime IS NULL;   -- 6
UPDATE activity SET deleteTime = NOW() WHERE activityTitle LIKE 'R4-%' AND deleteTime IS NULL; -- 0（API 已删）
UPDATE user SET deleteTime = NOW() WHERE userAccount LIKE 'r4%' AND deleteTime IS NULL;      -- 1（仅 r4stu…，不波及 r2stu）
```

影响行数依次为 **3 / 6 / 0 / 1**；清理后残留 0/0/0/0，物理行计数 4/3/6/1 不变。全程**未执行** `create_table.sql`，无任何 `DELETE FROM` / `TRUNCATE`（§8.1 检索佐证）。

---

## 8. T-C17 合规检索结果

### 8.1 硬约束与禁改清单

| 检查项 | 方法 | 结果 |
| --- | --- | --- |
| `pom.xml` 未改 | `git status --short -- pom.xml` 空；mtime 2026-12-16 11:15 | R4 窗口零修改 |
| `sql/` 未改 | `git status` 无条目；`create_table.sql` mtime 2026-12-16 10:50 | 未执行、未修改 |
| `application*.yml` 未改 | 三个 yml mtime 均为 12-16；`grep -i "checkin\|absent"` **无任何键** | R4 零 yml 改动；密钥/cron 全部走 `@Value` 默认值与命令行覆盖 |
| 启动类未改 | [MainApplication.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/MainApplication.java) mtime 12-16 12:11；其相对 HEAD 的唯一 diff 是 **R2** 的移除 `RedisAutoConfiguration` exclude（启用 Redis），与 R4 无关 | R4 零修改 |
| 拦截器/跨域/MP 配置未改 | `aop/`、`config/` 相关文件 mtime 均为 12-16；`find -newermt 2026-12-17 11:57` 对禁改路径集输出为空 | R4 零修改 |
| 登录拦截覆盖 | [CorsConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java) 注册 [LoginTokenInterceptor](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/LoginTokenInterceptor.java) 于 `/**`，仅排除 `/user/login`、`/user/register`、`/v2/api-docs`、`/doc.html`、`/webjars/**` 等 | `/activityCheckIn/**` 默认受保护，匿名 40100 实测一致 |
| 禁用 token | 全 `src` 检索 `isDelete`、`ASSIGN_ID`、`DigestUtils` | **0 命中**（逻辑删除统一 `deleteTime` + `@TableLogic(delval="now()")`，主键走默认雪花，HMAC 用 JDK `javax.crypto.Mac`） |
| 物理删除 | 签到相关文件检索 `DELETE FROM` / `TRUNCATE` | 0 命中；清理仅 `UPDATE ... SET deleteTime=NOW()` |
| 密钥管理 | [CheckInCodeManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/CheckInCodeManager.java) 仅构造器 `@Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}")`；Javadoc 注明默认值仅供本地开发，生产须环境变量化（TD-17）；类内**无** Redis/RedisTemplate 依赖（grep 命中仅为“不依赖 Redis”的注释文字） | PASS |
| 日志脱敏 | Job/Service 日志仅 id、slot、状态、行数；不打印 secret、完整 HMAC、token、密码 | PASS |

### 8.2 状态写入与事务规范

- [ActivityCheckInServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java) 中 **无 `updateById`**；签到作废使用带 `id=? AND status IN (1,2,3)` 期望条件的 `UpdateWrapper`（0 行→40315）；作废后重签使用带 `id=? AND activityId=? AND userId=?` 的条件 UPDATE 复用同一行；报名 1↔3 走 `casMarkCheckedIn` / `casRevertCheckedIn` 条件 CAS（0 行抛 50001 回滚）。
- `doCheckIn`（约 L126）、`manualCheckIn`（约 L193）、`invalidCheckIn`（约 L313）三个 public 实现方法均标注 `@Transactional(rollbackFor = Exception.class)`；Controller 仅做参数接收、IP 解析与结果包装，无业务分支。
- [SignUpAbsentJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/SignUpAbsentJob.java) 类与 `scanAndMarkAbsent()` **均无 `@Transactional`**；逐 id 调用 Service 代理方法，单条失败被捕获并记录，不中断整批。
- DTO 身份约束：`CheckInRequest`、`CheckInQueryRequest` 均无 `userId` 字段（grep 仅命中 Javadoc 说明）；仅管理员补签 DTO `ManualCheckInRequest` 含目标 `userId`。
- 分页排序使用白名单 `{checkInTime, createTime, id, status}`，默认 `checkInTime DESC`，`asc/ascend` 判定升序，杜绝 orderBy 拼接注入。

### 8.3 名额调用：计划措辞与 DV-R4-03 受控例外（必须显性记录）

- R4 计划 §6.3 与 Task 禁令第 3/6 条曾写明：“签到域 0 个 `increase/decreaseParticipants` 调用”“`casMarkAbsent` 单条 SQL 不加整批事务”。
- 但同一计划的 G5、T-C14、T-C18 与根 plan §5.2 又要求“爽约后名额对账为 Empty”，且 R3 既有取消（[ActivitySignUpServiceImpl.java L247 附近](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java)）、驳回（L326 附近）在报名离开占名额状态集 `status IN (0,1,3)` 时均回补名额。两处要求在“爽约 1→4”路径上互相冲突，构成 **DV-R4-03**（详见 §9.1）。
- 最终裁决：采用更高优先级的 **G5 三表一致 + 根 plan 名额语义**，对计划措辞做最小偏离：
  - 签到三写方法 `do/manual/invalid` 与 Controller、Job **仍保持 0 个名额写入**（签到本身不改变报名是否占名额：1→3 与 3→1 都仍在 `(0,1,3)` 集合内）；
  - 唯一新增名额调用位于报名域 `casMarkAbsent`：条件 CAS `1→4` 影响行数 = 1 后，调用 **恰好一次** `activityMapper.decreaseParticipants(activityId)`；CAS 0 行（幂等跳过）时不调用；
  - 该 Service 方法加 `@Transactional(rollbackFor = Exception.class)`（是“单条报名 CAS + 名额回补”的本地原子事务，**不是 Job 整批事务**；Job 仍无事务、逐行隔离）；`decreaseParticipants` 返回 0 时抛 `OPERATION_ERROR` 回滚 CAS，由下一轮 Job 重试，避免名额静默分叉。
- 除上述例外，未引入 `setCurrentParticipants` 等直接改名额的写法（R4 签到相关文件检索仅命中这一处 `decreaseParticipants`，`increaseParticipants` 0 命中）。

### 8.4 Git 基线与改动面

- 仓库 HEAD 仅两个 P0 提交：`3173ee8 docs: 补充 P0-03 Git 基线`、`24a758b chore: 初始化仓库并提交 P0 工程基线`。R1–R4 业务代码绝大部分为未跟踪新文件（`??`），少数 P0 已纳入跟踪的文件为累积修改（`M`），**本轮未 `git add` / `git commit`**。
- 工作区存在 ` D build.md`（仓库根的模板 build.md 删除），为 **R4 之前既存的工作区状态**，非本轮操作；R4 正式构建产物位于 `doc/2026-12-17/`，未使用根目录 `build.md`。
- R4 实际新增/修改文件与 Plan §6.1/§6.2 清单一一对应，无清单外的主代码改动；`ActivitySignUpMapper.xml` 为 R4 新建（P0 仅存在 `ActivityMapper.xml`）。

---

## 9. 偏差登记（DV-R4-01 ～ DV-R4-04）与风险/边界

### 9.1 DV-R4-03（重要，已修复）：爽约 1→4 未释放名额导致名额对账不一致

- **发现**：T-C14 执行后，Plan §7.4-1 名额对账 Q1 返回唯一差异行——活动 id=102（C4）`currentParticipants=2`，有效报名 `status IN (0,1,3)` 计数 0（240/241 已被 Job 置 4）。
- **根因**：R4 初版 [ActivitySignUpServiceImpl.casMarkAbsent](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) 仅执行 XML 的 `1→4` CAS，未像 R3 取消/驳回那样调用 `decreaseParticipants`；而 `status=4` 不在占名额集合，且 R3 已把 4 放入可复用状态集 `{2,4,5}`（爽约重报会再次 increase），长期会造成名额虚高与重报重复计数。
- **计划冲突**：R4 Plan §6.3/Task 禁令的“0 名额调用、casMarkAbsent 不加事务”与 G5/T-C18/根 plan §5.2 的“名额对账 Empty”冲突；按变更控制原则，以 G5 数据一致性这一更高门禁为准并登记本偏差，而非静默偏离。
- **修复**（2026-12-17 12:49 完成）：
  1. `casMarkAbsent` 先 `selectById` 取活动（不存在/非法 id 返回 false）；
  2. 执行 XML CAS，`rows != 1` 直接返回 false（不动名额）；
  3. `rows == 1` 后调用一次 `activityMapper.decreaseParticipants(activityId)`；返回 0 抛 `40001/50001` 类 `OPERATION_ERROR`（消息“爽约名额回补失败，请联系管理员对账”）并随 `@Transactional(rollbackFor=Exception.class)` 回滚 CAS；
  4. 接口 Javadoc 同步写明“CAS 未生效不动名额、成功才回补、失败回滚待 Job 重试”的幂等契约。
- **回归**：[ActivityCheckInServiceTest.absentJobMarking](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java) 新增三段断言——Job 前 `currentParticipants=3`；A/C 爽约、B 保留有效签到后 `=1`；重复 `casMarkAbsent(A)` 返回 false 且名额仍为 1，再跑 Job 名额仍为 1。修复后该用例与全量 26 测试全绿（§2.1）。
- **历史数据说明**：HTTP 夹具 C4（id=102）在修复前已被 Job 置 4，其活动行 `currentParticipants` 冻结为 2；收尾按 Plan 仅做逻辑删除，未追溯 `UPDATE current_participants`。该活动已 `deleteTime` 置值，不进入 Q1 与任何业务查询；修复后的长期正确性由集成断言保证。生产/R5 前若存在同类历史脏数据，建议由管理员按 `status IN (0,1,3)` 口径做一次只读对账后决定是否人工修正（本项目零 DDL/受限环境下不自动改数）。

### 9.2 其他偏差与环境现象

- **DV-R4-01（已修复并复验）**：`GET /activityCheckIn/code` 初版 `activityId` 为必填 `@RequestParam`，缺失时抛 `MissingServletRequestParameterException`，而 [GlobalExceptionHandler](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java) 未处理该异常，返回 Spring 默认 400 错误体，不符合统一 `BaseResponse` 契约。修复方式严格限定在 R4 新增 Controller 内：改为 `@RequestParam(value="activityId", required=false) Long activityId`，由 Service 统一抛 `40000 活动 id 非法`；12:37 重打包后 HTTP 复验通过。**未改 GlobalExceptionHandler**（其工作区 diff 仅为 R1 的业务异常日志降级，mtime 12-16）。
- **DV-R4-02（取证 SQL 修正）**：Plan §7.4-5 的“signup × checkin 直接 LEFT JOIN 总览”在 C1（2 报名 × 2 签到）产生扇出，SUM 计数翻倍。已改用相关标量子查询（每个指标独立 `SELECT COUNT(1)`），得到正确 Q5 总览（§6.1）；建议 R5 汇总 SQL 直接采用标量子查询或 `COUNT(DISTINCT ...)` 口径。
- **来源 IP 现象（非缺陷）**：HTTP 签到落库 `ipAddress=172.31.96.1` 而非 `127.0.0.1`，系本机多网卡/NetUtils 取到虚拟网卡地址；集成测试显式传 `127.0.0.1` 断言。仅影响审计字段展示，不影响鉴权与业务。
- **日志中文 mojibake（非缺陷）**：Windows 下 `java -jar` 重定向到文件时，Appender 输出编码与查看编码不一致，[r4-app3.log](file:///d:/Code/campus-activity-service-platform/target/r4-app3.log) 内中文为乱码；时间戳、线程、类名、`signUpId` 与 SQL 参数均为 ASCII 可辨，数据库 `utf8mb4` 与 HTTP 响应中文（如 `40317 签到码错误或已过期`）完全正常。
- **`CheckInTypeEnum.LOCATION(3)` 保留未用**：R4 范围（M5）只交付扫码（type=1，`/do`）与补签（type=4，`/manual`）；`location` 仅作为扫码签到的文本位置备注落库，**不存在独立的“定位签到”写接口**，type=3 为枚举契约完整性预留，是否启用待产品确认（不影响 R5 学分按 signup.status=3 取人）。
- **DV-R4-04（收尾注释订正，仅注释、无行为/字节码变更）**：根 plan v2.4 回写核对口径时发现 3 处注释把爽约宽限误写为「15 分钟」——[SignUpAbsentJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/SignUpAbsentJob.java#L14-L15) 类 Javadoc、[ActivitySignUpService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivitySignUpService.java#L96) 方法 Javadoc、[ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L589) 行内注释；权威值为 `ActivityConstant.ABSENT_DELAY_MINUTES=30`（R4 plan §5.6、§5.6 第 380 行与 T-C14「endTime-31min 入候选」取证一致；15 是 `CHECK_IN_LATE_TOLERANCE_MINUTES` 签到迟到判定窗，二者被混淆）。已把 3 处注释订正为 30 分钟并注明区别，**未改动任何可执行代码/注解/SQL**；Java 注释不进入 class 字节码，12:54 最终 jar 的行为与 26 测试结果不受影响，故不重新打包、不重跑全量；另跑增量 `mvn compile`（日志 [r4-compile-dv04.log](file:///d:/Code/campus-activity-service-platform/target/r4-compile-dv04.log)，`COMPILE_EXIT=0`、BUILD SUCCESS）确认编辑后源码语法/绑定无误。

### 9.3 未验证项 / 残留风险

1. DV-R4-03 修复后的“爽约释放名额”路径由 Spring 集成测试（真实 MySQL + 真实 Job 直调）覆盖，但**未在修复后的最终 jar 上重放 T-C14 的真实定时 HTTP 场景**；最终 jar 仅做启动与鉴权冒烟。考虑到 Job→Service→Mapper 调用链在集成测试中与运行时同为 Spring 代理、事务与 XML 完全一致，风险评估为低；如需更强证据，可在 R5 联调环境用分钟级 cron 再做一次端到端观察。
2. HMAC 默认密钥为开发值（TD-17），**生产部署必须**通过环境变量 `CASP_CHECKIN_SECRET`（或 `casp.checkin.secret`）注入高强度随机密钥；多实例部署需保证各实例密钥一致，否则跨实例签到码校验失败。
3. 补签/作废缺少“操作人 + 作废原因”审计列（TD-18）；当前仅 `updateTime` 与签到行 `ipAddress`，完整审计待 R7 `operation_log` 承接。
4. 时间相关用例依赖精确夹具窗口（SQL 条件 UPDATE 改写活动起止时间）；跨午夜/跨环境复跑时以测试内 `System.currentTimeMillis()` 动态计算为准，集成测试本身不依赖固定日期。

### 9.4 临时凭据与过期日志清理（T-C18）

为满足「含 token 临时文件收尾清理」，通过文件删除工具（Windows 回收站可恢复，非物理销毁）移除 13 个敏感/过期文件：

- 4 个 token 文件：`target/r4-http/token-admin.txt`、`token-s1.txt`、`token-s2.txt`、`token-r4stu.txt`；
- 5 个含真实 `loginToken` 的登录响应：`login-admin.json`、`login-admin3.json`、`login-s1.json`、`login-s2.json`、`login-r4stu-resp.json`；
- 2 个含明文口令的请求体：`login-r4stu.json`、`reg-r4stu.json`；
- 2 个已完成取证且不再被引用的早期旧 jar 日志：`target/r4-app.log`、`target/r4-app2.log`（R4 正式运行证据保留在 `target/r4-app3.log` 与 `target/r4-final-smoke.log`）。

清理后对 `target/` 全目录复扫：4 个真实 token 字面值（各取前 16 位）命中数均为 0；`api-docs.json` / `final-smoke-apidocs.json` 中出现的 `loginToken`/`userPassword` 仅为 OpenAPI 模型属性名，非凭据值，属接口文档正常内容，予以保留。其余 107 个 R4 证据文件（请求/响应/SQL/openssl/代码，2026-12-17 13:23 实测 `find target/r4-http -type f | wc -l` = 107）均保留在 `target/r4-http/`；测试与打包日志 `r4-retest-dv03.log`、`r4-full-test-dv03.log`、`r4-package-dv03.log` 不含 token。

---

## 10. 对 R5 的交接（与 Plan §9 一致并补充 DV-R4-03）

1. **学分发放人群**：严格按 `activity_sign_up.status=3` 取人；R4 的 `/do`、`/manual` 是仅有的两个 `1→3` 入口，`/invalid` 会 `3→1`，故发放时点应在签到/补签与作废处理稳定后；幂等仍由学分唯一键 + `DuplicateKeyException` 跳过保证。
2. **爽约 status=4 与名额**：status=4 不进学分名单；**DV-R4-03 后爽约 `1→4` 会在同一事务内释放 1 个名额**，爽约学生经 R3 复用状态集 `{2,4,5}` 重报时 `4→1` 并再次占名额，名额账实保持一致；R5 若做报名/学分汇总，名额口径继续使用 `status IN (0,1,3)`。
3. **可复用资产**：`CheckInCodeManager` 无状态、可被 R8 小程序复用同一 verify 口径；`CheckInVO` 批量装配可作为 R7 签到统计参考；[ActivitySignUpMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivitySignUpMapper.xml) 已建立报名域自定义 SQL（显式 `deleteTime IS NULL`）落点，R5 汇总 XML 可仿此组织，并吸取 DV-R4-02 避免 JOIN 扇出。
4. **通知缺口**：R4 按 D-8 不发通知；签到成功/补签/作废/爽约通知作为 R6 统一通知入口的候选接入点，本轮未预留半成品。
5. **账号与数据**：`admin/123456`(id=1)、`r2stu01/r2stu12345`(id=4)、`r2stu02/r2stu12345`(id=5) 保留；R4 的 `r4*` 用户与 `R4-*` 活动及签到/报名已全部逻辑删除（物理行保留备查）。
6. **接口基数**：R4 后 **42 个业务接口 / 7 个 Controller**（User/File/WxMp/Category/Activity/SignUp/CheckIn）；R5 规划新增 5 个 `/studentCredit/**`（grant、my/page、my/summary、list/page、export），基数 42→47。
7. **技术债**：TD-17（签到密钥生产环境变量化，与 TD-11/12 合并管理）、TD-18（补签/作废审计列归 R7 `operation_log`）已在根 plan §2.4 登记。

---

## 11. 证据产物索引

- 本目录三件套：[Plan](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R4-check-in-11-57-01-plan.md) ｜ [Task](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R4-check-in-11-57-01-task.md) ｜ **Build（本文件）**
- HTTP/SQL 原始证据目录：[target/r4-http/](file:///d:/Code/campus-activity-service-platform/target/r4-http/)
  - SQL：`sql-T-C15-T-C18-before.txt`（清理前/Q1 差异）、`sql-T-C15-cleanup.txt`（清理行数+残留）、`sql-T-C18-final.txt`（终验全 Empty）、`sql-final-rowstate.txt`（物理行终态）
  - 接口响应：`resp-code-C1*.json`、`resp-T-C*.json`、`resp-manual-T-C10*.json`、`resp-list-T-C11*.json`、`cleanup-delete-C*.json`、`resp-su-SA*.json`
  - 算法/文档：`ossl-digest.txt`、`final-smoke-apidocs.json`、`api-docs.json`、`doc-html.txt`
- 运行/测试日志：[target/r4-app3.log](file:///d:/Code/campus-activity-service-platform/target/r4-app3.log)（T-C14 Job 第 54/62 行）、`target/r4-final-smoke.log`（最终 jar 冒烟）、`target/r4-full-test-dv03.log`（全量 26 测试）、`target/r4-retest-dv03.log`（R4 定向 11 测试）、`target/r4-package-dv03.log`（打包）
- 可执行产物：[target/springboot-init-0.0.1-SNAPSHOT.jar](file:///d:/Code/campus-activity-service-platform/target/springboot-init-0.0.1-SNAPSHOT.jar)（2026-12-17 12:54:12，含 DV-R4-03 修复）

> 收尾状态：所有自建 jar 均已停止，8101 无 LISTENING；MySQL PID 8048（3306/33060）、Redis PID 30120（6379）未受影响并保持运行；未执行 git commit。
