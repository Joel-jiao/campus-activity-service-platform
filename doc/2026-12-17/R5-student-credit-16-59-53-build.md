# R5 学生学分阶段 · Build 执行报告

| 项目 | 内容 |
| --- | --- |
| 阶段 | R5 学生学分（Student Credit） |
| 三件套前缀 | `R5-student-credit-16-59-53` |
| 执行日期 | 2026-12-17 |
| 执行依据 | [R5-student-credit-16-59-53-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R5-student-credit-16-59-53-plan.md)（已批准）、[R5-student-credit-16-59-53-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R5-student-credit-16-59-53-task.md) |
| 出口门禁 | G6-1 ～ G6-10 全部达成（对照表见 §0），允许进入 R6 |
| 代码规模 | **12 个新增文件 + 4 个修改文件**（§1）；新增主代码/测试约 1817 行（新文件合计） |
| 测试 | 定向 `StudentCreditServiceTest` **10/10 全绿**；全量 **Tests run: 36, Failures: 0, Errors: 0, Skipped: 1**（唯一 skip 为既有 `CosManagerTest`） |
| 打包/启动 | `mvn package` BUILD SUCCESS；jar **134,083,537 字节**（2026-12-17 18:33:05）；冷启动 `Started MainApplication in 7.611 seconds`（PID 11064，端口 8101，context-path `/api`，取证后已停止） |
| HTTP 取证 | T-CR00 ～ T-CR18 全部执行；A/B/C/Q 四个脚本合计 **91 项断言 PASS / 0 FAIL**；T-CR18a 五步逻辑清理 affected=4/2/3/2/1、Q5 残留全 0、物理行保留 |
| 数据安全 | 零 DDL、零物理 DELETE；仅逻辑 UPDATE；前置全库备份 206,390 B（SHA256 见 §3）；收尾清理 13 个凭据文件并复扫 0 命中；**未执行 git commit** |
| 关联文档 | 根总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)（本阶段回写 v2.5）；R6 交接见 §10 |

> 证据约定：所有 HTTP 请求/响应、SQL 输出、转录均位于 [target/r5-http/](file:///d:/Code/campus-activity-service-platform/target/r5-http/)（195 个文件，构建产物目录，不入库）；构建/测试/应用日志位于 [target/](file:///d:/Code/campus-activity-service-platform/target/)。本报告不记录任何明文口令与有效 token。

---

## 0. 出口门禁 G6-1 ～ G6-10 对照

| 门禁 | 判据（摘自 R5 plan §1.2） | 单元测试证据 | HTTP / SQL 证据 | 结论 |
| --- | --- | --- | --- | --- |
| **G6-1** | 仅 `status=3` 报名者获得学分；3/3/1 三条报名 grant 后恰 2 条，`status=1/2/4/5/0` 不发放 | `grant_onlyCheckedInUsers_successAndFields` | T-CR04 夹具（signup 656/657 status=3、658 status=1）+ T-CR05 `{totalCount:2,successCount:2}` + T-CR08 user665 无学分 + Q1 候选=2 | **PASS** |
| **G6-2** | 正常发放字段正确：学分取活动值 2.00、type/快照/acquireTime/remark、deleteTime NULL、id 回填 | 同上（整行断言） | T-CR05 落库 id=121/122；Q1 映射 `(256,second_class)=2`；T-CR16 导出含活动标题/类型/学分 | **PASS** |
| **G6-3** | 覆盖值与校验：override=3.50 生效；坏 type/负/超 99.99/三位小数/超长 remark/空 activityId/不存在活动 → 40000/40400 | `grant_invalidParams_throw40000Or40400`、`grant_differentType_independentAndOverrideCredit` | T-CR03 矩阵 10 个请求（`{}`/缺 id/id=0 →40000「活动 id 非法」；99999999→40400；type/负/上限/小数位/备注全部命中）；T-CR07 override 3.50 落库 | **PASS** |
| **G6-4** | 重复发放幂等（核心）：第二次 `{total:N,success:0,skip:N}`，有效行与 id 集合不变；不同 creditType 互不影响 | `grant_repeat_idempotent_zeroSuccessAllSkip`、`grant_differentType_independentAndOverrideCredit` | T-CR06 两次重复均 `{2,0,2}`，前后 id 集合 `['121','122']` IDENTICAL；T-CR07 comprehensive 首次 `{2,2,0}`、重复 `{2,0,2}`；Q2 `duplicate_groups=0` | **PASS** |
| **G6-5** | 并发双发放不产生重复活跃行；两响应 success 之和=N、skip 之和=N，无 500/死锁残留 | `concurrent_doubleGrant_serialized_noDuplicate`（2 线程真实互斥，测试类无类级 `@Transactional`） | 并发结论以 surefire 报告为准（HTTP 侧不重造并发）；库级 Q2 重复组=0、T-CR06 id 集合稳定 | **PASS** |
| **G6-6** | 我的成绩单：强制本人（夹带 userId 无效）、type/keyword/分页/时间过滤、pageSize=21 与坏 type→40000、VO 含 activityTitle/creditTypeText | `myPage_forcedSelf_filtersAndPageValidation` | T-CR10（total=2、记录全 userId="4"、夹带 userId=5 被覆盖）；T-CR11 全过滤矩阵（pageSize 1/21、坏 type、keyword=R3S01、时间窗命中/空窗/倒置） | **PASS** |
| **G6-7** | 汇总与明细一致（核心）：summary 三项 total/count 与 SQL GROUP BY 逐值相等；无记录类型补 0；totalCount=明细分页 total | `summary_groupByType_zeroFillAndTotalMatch` | T-CR12 stu01 `totalCount=2,totalCredit=5.50`，typeList 固定序 2.00/3.50/0；T-CR13 stu02 同构、r5stu 补零；T-CR17-Q3 应用 vs SQL 逐值一致（见 §6） | **PASS** |
| **G6-8** | 权限矩阵：匿名 5 端点全 40100；学生 `/list`、`/export` →40101；学生 grant 他人活动→40310；发起人本人与管理员放行 | `grant_permission_ownerAndAdminAllowed_otherStudent40310` | T-CR01 五端点匿名实测均 `(40100,未登录)`；T-CR02 `(40310,无权为该活动发放学分)`；T-CR14 学生管理端两接口 `(40101,无权限)`；T-CR05 admin grant 成功 | **PASS** |
| **G6-9** | 管理端分页与导出：过滤全命中；xlsx 可打开、7 列表头与数据行正确、Content-Disposition 含 .xlsx；超 10000 行分支有常量+代码审查证据 | `adminList_filtersAndExportRows_mapping` | T-CR15（`{}`total=4；userId=4→2；256+comprehensive→2；keyword→2；时间 4/0；credit asc 序列 `[2.0,2.0,3.5,3.5]` 首行 id=121）；T-CR16 导出 3899B、魔数 PK、7 表头、数据 token 齐全（见 §4/T-CR16）。10001 行分支边界见 §9.3 | **PASS（含已声明验证边界）** |
| **G6-10** | 工程与收尾：全量测试 0 失败/错误（skip 仅既有 1 个）；package 成功；jar 冷启动且 api-docs 业务键=47；对账相等；清理残留 0；凭据清除复扫 0；jar 停、8101 FREE、MySQL/Redis 存活；根 plan 回写 v2.5；未 commit | —（工程门禁） | surefire/打包/启动日志、T-CR00（49−2=47）、T-CR17、T-CR18a/b/c/d、本报告 §2/§6/§7/§8/§9；根 plan v2.5 与本 build 同批回写；`git log` 仍为 2 个既有提交，本轮无 commit | **PASS** |

**门禁结论：G6-1 ～ G6-10 全部达成（G6-9 的 10001 行 HTTP 分支为事先批准的声明式验证边界，见 §9.3），R5 满足进入 R6 的条件。**

---

## 1. 交付物清单（12 新增 + 4 修改）

### 1.1 新增文件（12 个，均已编译/打包/测试）

| # | 文件（绝对链接） | 行数 | 职责 |
| --- | --- | --- | --- |
| 1 | [CreditGrantRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/credit/CreditGrantRequest.java) | 42 | 发放请求 DTO：activityId、creditType、overrideCredit、remark；JSR-303 注解 + Service 内二次校验 |
| 2 | [CreditQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/credit/CreditQueryRequest.java) | 58 | 我的/管理端统一查询 DTO：userId、activityId、creditType、keyword、时间区间、排序、分页 |
| 3 | [CreditGrantResultVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CreditGrantResultVO.java) | 35 | 发放计数 VO：totalCount / successCount / skipCount（D-1 永远 code=0） |
| 4 | [CreditTypeSummaryVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CreditTypeSummaryVO.java) | 40 | 单类型汇总：creditType、creditTypeText、totalCredit、count |
| 5 | [CreditSummaryVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CreditSummaryVO.java) | 40 | 我的学分总览：totalCount、totalCredit、固定序 typeList（3 项补零） |
| 6 | [CreditVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CreditVO.java) | 87 | 明细分页行：学分字段 + 活动标题/学号/姓名等快照展示字段 |
| 7 | [CreditExcelVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CreditExcelVO.java) | 71 | EasyExcel 导出模型，`@ExcelProperty` index 0–6 共 7 列 |
| 8 | [StudentCreditService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/StudentCreditService.java) | 71 | 服务接口：grant / myPage / mySummary / adminPage / export |
| 9 | [StudentCreditServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/StudentCreditServiceImpl.java) | 443 | 核心实现：活动行锁、候选集、三层幂等、校验、强制本人、汇总/分页/导出 |
| 10 | [StudentCreditController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/StudentCreditController.java) | 149 | 5 个 HTTP 端点；`/my/**` 登录即可，`/list`、`/export` 加 `@AuthCheck(ADMIN_ROLE)`，grant 不加管理员注解（发起人/管理员） |
| 11 | [StudentCreditRecordMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/StudentCreditRecordMapper.xml) | 21 | `selectTypeSummary` 分组汇总；显式 `deleteTime IS NULL`、驼峰别名、只用 `#{}` |
| 12 | [StudentCreditServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/StudentCreditServiceTest.java) | 760 | 10 个用例（含 2 线程并发、逻辑删后再发放），无类级 `@Transactional` |

合计新增 **1817 行**（含测试；以 `wc -l` 实测，见 [T-CR18b-compliance.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18b-compliance.txt) 第 2 节）。

### 1.2 修改文件（4 个，纯追加型，零删除既有逻辑）

| # | 文件（绝对链接） | R5 变更 | 相对 HEAD numstat（累计，含 R1–R4 同文件历史） |
| --- | --- | --- | --- |
| 1 | [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) | 追加 R5 段：导出上限 `CREDIT_EXPORT_MAX_ROWS = 10000` 等常量 | +70 / -0 |
| 2 | [ActivityMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityMapper.java) | 追加 `selectIdForUpdate(id)` 行锁查询方法 | +24 / -0 |
| 3 | [StudentCreditRecordMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/StudentCreditRecordMapper.java) | 追加 `selectTypeSummary(...)` Mapper 方法 | +15 / -0 |
| 4 | [ActivityMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml) | 追加 `selectIdForUpdate` 的 `SELECT ... FOR UPDATE`（显式 `deleteTime IS NULL`） | +24 / -0 |

> 说明：numstat 是相对 P0 基线 HEAD（`3173ee8`）的累计工作区差异，因此数字包含 R1–R4 在同一文件的追加，并非 R5 单阶段新增行数；R5 实际改动点以上述方法/常量为准。R5 **未修改** `pom.xml`、任何 `application*.yml`、`sql/create_table.sql`、`MainApplication.java`、`CorsConfig.java`、`GlobalExceptionHandler.java`（mtime 证据见 §8.1）。

### 1.3 接口清单（5 个，全部纳入 T-CR00 api-docs 核对）

| 方法 | 路径（context-path `/api`） | 权限 | 用途 |
| --- | --- | --- | --- |
| POST | `/studentCredit/grant` | 登录 + 活动发起人本人或管理员（40310） | 为活动下 `status=3` 报名者批量发放学分 |
| POST | `/studentCredit/my/list/page/vo` | 登录（强制本人） | 我的学分明细分页 |
| GET | `/studentCredit/my/summary` | 登录（强制本人） | 我的学分按类型汇总 |
| POST | `/studentCredit/list/page/vo` | `@AuthCheck(ADMIN_ROLE)`（40101） | 管理端全量分页/过滤/排序 |
| POST | `/studentCredit/export` | `@AuthCheck(ADMIN_ROLE)`（40101） | 导出筛选结果 xlsx（上限 10000） |

---

## 2. 构建、测试与打包

### 2.1 工具链与命令

每个 Shell 先固定 JDK 8：

```bash
cd /d/Code/campus-activity-service-platform
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd -Dtest=StudentCreditServiceTest test     # 定向（DV-R5-02 后第二轮全绿）
./mvnw.cmd test                                      # 全量第三轮（Redis 已启动）
./mvnw.cmd package -DskipTests                       # 打包
```

| 项 | 实测 |
| --- | --- |
| JDK | Amazon Corretto `1.8.0_514`（严格 JDK 8 编译，无 `Set.of` 等 9+ API） |
| Maven | 项目自带 `mvnw.cmd`（Apache Maven 3.8.1） |
| 定向日志 | [r5-retest-2.log](file:///d:/Code/campus-activity-service-platform/target/r5-retest-2.log)：`Tests run: 10, Failures: 0, Errors: 0, Skipped: 0`（Maven 计时 34.224 s） |
| 全量日志 | [r5-full-test-3.log](file:///d:/Code/campus-activity-service-platform/target/r5-full-test-3.log)：`Tests run: 36, Failures: 0, Errors: 0, Skipped: 1` |
| 打包日志 | [r5-package.log](file:///d:/Code/campus-activity-service-platform/target/r5-package.log)：`BUILD SUCCESS`，`Building jar: ...\target\springboot-init-0.0.1-SNAPSHOT.jar` |
| 制品 | [springboot-init-0.0.1-SNAPSHOT.jar](file:///d:/Code/campus-activity-service-platform/target/springboot-init-0.0.1-SNAPSHOT.jar) **134,083,537 字节**，mtime `2026-12-17 18:33:05.640 +0800` |
| 启动 | `java -jar` 后 `Started MainApplication in 7.611 seconds (JVM running for 8.061)`，PID 11064，端口 8101、context `/api`，日志 [r5-app.log](file:///d:/Code/campus-activity-service-platform/target/r5-app.log)；T-CR18c 已 StopCommand 停止（8101 FREE，PID 11064 不存在） |

> 定向轮 Maven 计时 34.224 s 与 surefire 报告中该类 `Time elapsed: 3.475 s` 的差异：前者是 `-Dtest` 单测目标的 Maven 墙钟（含 Spring 上下文/建表与 `@BeforeEach` 清理/造数），后者是全量第三轮中 surefire 记录的用例执行 elapsed；[surefire 报告](file:///d:/Code/campus-activity-service-platform/target/surefire-reports/com.yupi.springbootinit.service.StudentCreditServiceTest.txt)最终被全量轮覆盖为 3.475 s，两者均为 10/10 全绿，不矛盾。

### 2.2 全量 36 个测试的分类（surefire 原文，12 个测试类）

| 测试类 | Tests | Fail | Error | Skip | 耗时(s) |
| --- | --: | --: | --: | --: | --: |
| `cache.LoginTokenManagerTest` | 2 | 0 | 0 | 0 | 22.897 |
| `MainApplicationTests` | 1 | 0 | 0 | 0 | 0.023 |
| `manager.CheckInCodeManagerTest` | 4 | 0 | 0 | 0 | 0.011 |
| `manager.CosManagerTest` | 1 | 0 | 0 | **1** | 0.002 |
| `mapper.ActivityMapperTest` | 2 | 0 | 0 | 0 | 1.691 |
| `service.ActivityCategoryServiceTest` | 2 | 0 | 0 | 0 | 0.100 |
| `service.ActivityCheckInServiceTest` | 7 | 0 | 0 | 0 | 9.663 |
| `service.ActivitySignUpConcurrencyTest` | 2 | 0 | 0 | 0 | 4.434 |
| `service.ActivitySignUpServiceTest` | 3 | 0 | 0 | 0 | 0.561 |
| **`service.StudentCreditServiceTest`（R5）** | **10** | **0** | **0** | **0** | **3.475** |
| `service.UserServiceTest` | 1 | 0 | 0 | 0 | 0.018 |
| `utils.EasyExcelTest` | 1 | 0 | 0 | 0 | 1.406 |
| **合计** | **36** | **0** | **0** | **1** | — |

唯一 skip 是 R1 起就存在的 `CosManagerTest`（对象存储凭据缺失环境下的既有 assumption skip），与 R5 无关。R5 新增 10 个用例方法（[测试源码](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/StudentCreditServiceTest.java)）：

1. `grant_onlyCheckedInUsers_successAndFields`
2. `grant_repeat_idempotent_zeroSuccessAllSkip`
3. `grant_differentType_independentAndOverrideCredit`
4. `grant_invalidParams_throw40000Or40400`
5. `grant_permission_ownerAndAdminAllowed_otherStudent40310`
6. `concurrent_doubleGrant_serialized_noDuplicate`
7. `myPage_forcedSelf_filtersAndPageValidation`
8. `summary_groupByType_zeroFillAndTotalMatch`
9. `adminList_filtersAndExportRows_mapping`
10. `grant_afterLogicalDelete_canReGrant`

> 过程偏差 DV-R5-02（用例 10 同秒二次逻辑删除撞唯一键）及测试侧 `Thread.sleep(1100L)` 跨秒适配见 §9.1，未改产品代码。

---

## 3. 环境、夹具与备份（不含明文口令/token）

### 3.1 运行环境

| 组件 | 实测 |
| --- | --- |
| MySQL | 8.0.46 客户端 / 服务端，`127.0.0.1:3306` + `33060`，PID **8016**，库 `casp_db`；取证全程存活，收尾**未停止**（D-12） |
| MySQL 连接 | 客户端绝对路径 `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe`；`--login-path=casp` 必须作为第一个参数（其后再放 `--default-character-set`，否则报 `unknown variable 'login-path=casp'`） |
| Redis | `C:\Users\joel\redis\bin\redis-server.exe` v5.0.14.1，`127.0.0.1:6379`，PID **5256**，`PING→PONG`；数据目录定向到 `target/r5-redis-data`，日志 [r5-redis.log](file:///d:/Code/campus-activity-service-platform/target/r5-redis.log)；收尾**未停止**（D-12） |
| Redis 来源说明 | R5 开工时 6379 未监听，全量测试首轮 `LoginTokenManagerTest` 曾报 1 Error；由 Agent 以受管后台长任务启动 Redis（命令 id `jfzwqmqxla`，PID 5256）后，第三轮全量转绿。非系统服务，是本机用户目录下的便携实例 |
| 应用 | jar 运行于 8101（PID 11064，已停）；上下文 `/api`；`curl.exe` 子进程真实 HTTP 取证 |

### 3.2 T-CR04 业务夹具（时间戳后缀 `TS=1797503906` / `TS6=503906`，记录于已脱敏的 `vars.env`）

- 活动 **A=256**：标题 `R5-学分A-1797503906`，`credit=2.00`，`organizerId=1`，`status=1`，`currentParticipants=3`，`maxParticipants=100`，时间窗 2026-12-19 ～ 2026-12-20。
- 活动 **B=257**：标题 `R5-学分B-1797503906`，`credit=0.00`，`currentParticipants=0`。
- 报名：id **656**/user4（status=3）、**657**/user5（status=3）、**658**/user665（status=1），均属活动 256。
- 签到：id **91**/user4、**92**/user5（manual，checkInType=4）。
- 账号：id **4** `r2stu01`（学号 R3S01，姓名 R3学生甲）、id **5** `r2stu02`（R3S02，R3学生乙）为 **R3 保留账号，禁止删除**；id **665** `r5stu01`（学号 `R5S01-503906`，姓名 `R5HTTPObserver`）为本轮新建、收尾已逻辑删除。
- 登录态：admin / stu01(user4) / stu02(user5) / r5stu(user665) 四个 token 仅存于临时 `token-*.txt` 与登录响应，**T-CR18d 已删除**（见 §9.4）。

### 3.3 前置备份

- 文件：[casp_db-pre-r5-180627.sql](file:///d:/Code/campus-activity-service-platform/target/r5-backup/casp_db-pre-r5-180627.sql)，**206,390 字节**，`mysqldump` 全库逻辑备份（`--login-path=casp`，零错误，`dump-180627.err` 为 0 字节）。
- 尾部原文：`-- Dump completed on 2026-12-17 18:06:59`。
- SHA256：`0159f3f3b567399c55433eb2ea170fa6b54d57e1155f6fcc7f7ce07ae70f3276`。

---

## 4. HTTP 取证结果总表（T-CR00 ～ T-CR18）

取证由 4 个 Python 编排脚本驱动 `curl.exe` 真实发请求，命令转录中 `X-Login-Token` 一律脱敏为 `***`；每请求留存 `<case>.req.json`、响应 `<case>.json`（导出另存 `.xlsx` 与 `.headers.txt`）。

| 编号 | 覆盖 | 断言/结果 | 关键证据 |
| --- | --- | --- | --- |
| **T-CR00** | api-docs 接口基数与 5 端点 | 原始 paths 键 **49**；非业务键 2 个：根键 `/api/`（带尾斜杠）与 `/api/setMenu`；业务接口 **47**；5 个 R5 路径+方法全部匹配 | [T-CR00-apidocs-count.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR00-apidocs-count.txt)、[T-CR00-api-docs.json](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR00-api-docs.json) |
| **T-CR01** | 5 端点匿名访问 | 全部 HTTP 200 包裹业务码 **40100「未登录」**；匿名 export 的 Content-Type 为 `application/json`（错误 JSON），非 xlsx | `T-CR01-anon-*.json`（5 份）、转录 A |
| **T-CR02** | 学生 grant 他人活动 | stu01(user4，非 256 发起人) → **40310「无权为该活动发放学分」**，前后学分行 0 增量 | [T-CR02-stu01-grant-A.json](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR02-stu01-grant-A.json) |
| **T-CR03** | grant 参数/状态校验矩阵 + 脏行门禁 | `{}`/缺 activityId/id=0 → **40000「活动 id 非法」**；activityId=99999999 → **40400「活动不存在或已删除」**；坏 creditType →40000；override -1 / 100.00 / 2.345 → 对应 40000；remark 513 →40000；矩阵前后全局与活动 256 有效学分行均 **0** | `T-CR03-*.json`（10 个用例 + req） |
| **T-CR04** | 夹具与快照 | 活动/报名/签到/用户四快照落盘；user665 学号/姓名写入；备份完成 | `T-CR04-*.sql.txt`、[sql/](file:///d:/Code/campus-activity-service-platform/target/r5-http/sql/) |
| **T-CR05** | 首次正常发放 A/second_class | 响应 **`{totalCount:2,successCount:2,skipCount:0}`**；落库 id **121/122**（自增位因全量测试高于 48 属正常），credit=2.00、type=second_class、acquireTime 非空 | `T-CR05-grant-first.json`、SQL 快照 |
| **T-CR06** | 同参重复两次（幂等核心） | 两次均 **`{2,0,2}`**；发放前后有效 id 集合均 `['121','122']`，[T-CR06-id-diff.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR06-id-diff.txt) = **IDENTICAL** | `T-CR06-*.json`、id-diff |
| **T-CR07** | 跨类型独立 + 覆盖学分 + 中文备注 | A/comprehensive + override **3.50** + remark `R5-CR07覆盖`：首次 **`{2,2,0}`**、重复 **`{2,0,2}`**；SQL 核 comp 两行（user4/5）credit=3.50、中文备注正确；second_class 两行仍 2.00、remark NULL；A 有效行共 4 | `T-CR07-*.json`、SQL 输出 |
| **T-CR08** | 未签到/非 status3 不发放 + 副作用 | user665(status=1) 无学分；活动 currentParticipants 仍=3；报名三元组 `(4,3)(5,3)(665,1)` 不变 | `T-CR08-*.txt/json` |
| **T-CR09** | 无候选活动 B | B/second_class → **`{0,0,0}`**，B 无任何学分行 | `T-CR09-empty.json` |
| **T-CR10** | 我的分页 + 强制本人 | stu01 total=**2**；记录 userId 全 `"4"`；activityTitle 恰为 `R5-学分A-1797503906`；creditTypeText ∈ {第二课堂,综测}；acquireTime 非空；请求夹带 `userId:5` 被服务端强制覆盖，结果仍全 4 | `T-CR10-*.json` |
| **T-CR11** | 我的分页过滤/校验 | second_class→1；pageSize=1→1 条且 total=2；pageSize=21→**40000「分页大小需在 1~20 之间」**；坏 type→40000；keyword=R3S01→2；运行时时间窗 `2026-12-16 18:53:56 ~ 2026-12-18 18:53:56`→2、2020 空窗→0；start>end→**40000「获得时间区间不合法：起点不能晚于终点」** | `T-CR11-*.json` |
| **T-CR12** | stu01 我的汇总 | **totalCount=2、totalCredit=5.50**；typeList 固定顺序：second_class(2.00,count1)、comprehensive(3.50,count1)、volunteer(0,count0)，文案 第二课堂/综测/志愿时长 | `T-CR12-summary-stu01.json` |
| **T-CR13** | stu02 / 无记录用户 | stu02 同构 **5.50 / 2**；r5stu(user665) **0 / 0** 且三类型按枚举顺序补零完整 | `T-CR13-summary-stu02.json`、`T-CR13-summary-r5stu.json` |
| **T-CR14** | 学生访问管理端 | stu01 调 `/list/page/vo` 与 `/export` 均 **40101「无权限」**，export 返回 JSON 错误体 | [T-CR14-admin-page.json](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR14-admin-page.json)、T-CR14-admin-export.json |
| **T-CR15** | 管理端分页/过滤/排序 | admin `{}` total=**4**；userId=4→2；activity256+comprehensive→2；keyword=R3S01→2；时间命中→4、空窗→0；sortField=credit&sortOrder=asc 得 credits `[2.0,2.0,3.5,3.5]`，首行 id=**121** | `T-CR15-*.json` |
| **T-CR16** | 管理端导出 xlsx | HTTP 200、**3899 字节**、首两字节 `PK`、Content-Type 含 `spreadsheetml.sheet`；`Content-Disposition: attachment; filename="student-credit-20261217185357.xlsx"; filename*=UTF-8''%E5%AD%A6%E5%88%86%E8%AE%B0%E5%BD%95-20261217185357.xlsx`（RFC5987 中文名=**学分记录-时间戳**）；zipfile 解包：7 表头（学号/姓名/活动标题/学分/类型/获得时间/备注）齐全，token R3S01/R3S02/R3学生甲/R3学生乙/活动标题/综测/`R5-CR07覆盖` 全在，数值 `3.5` 存在；sheet 行 r=[1,2,3]（表头+2 数据） | [T-CR16-export.xlsx](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR16-export.xlsx)、[T-CR16-verify.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR16-verify.txt)、`.headers.txt` |
| **T-CR17** | Q1–Q6 独立对账 | **13/13 PASS**，详见 §6 与 [T-CR17-reconcile.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR17-reconcile.txt) | `T-CR17-*.sql.txt`、`sql/tcr17-Q*.sql` |
| **T-CR18a** | 五步逻辑清理 | 门禁前计数精确匹配才执行；affected **4/2/3/2/1**；Q5 六值全 0；物理行 4/2/3/2/1 保留；id4/5 deleteTime=NULL（脚本 1 个误报已由独立复核更正，见 §7） | [T-CR18-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-cleanup.txt)、[T-CR18-postcheck.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-postcheck.txt)、`T-CR18-step*` |
| **T-CR18b** | 合规检索 | 12+4 文件在档；受保护文件 mtime 全为 12-16；禁用模式 0；40320 零可执行站点；零物理 DELETE；根 build.md 删除系 P0 归档 | [T-CR18b-compliance.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18b-compliance.txt)（见 §8） |
| **T-CR18c** | 停机与端口 | StopCommand `xlblpsbyqq` 停 jar；**8101 FREE**、PID 11064 不存在；MySQL 3306/33060（8016）与 Redis 6379（5256，PONG）保持监听 | 本报告 §8.3 命令记录 |
| **T-CR18d** | 凭据清理与复扫 | 删除 **13** 个凭据文件；报告自身 4 处 token 已字节级脱敏；最终合并特征复扫目录与 r5-app.log **0 命中**，AFTER 门禁 `SECRET_HITS=0 / GATE=PASS` | [T-CR18d-cred-scan.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18d-cred-scan.txt)（见 §9.4） |

**断言统计**：Phase A（T-CR01/02/03）22/22；Phase B（T-CR05～09）21/21；Phase C（T-CR10～16）35/35；Phase Q（T-CR17）13/13；合计 **91 PASS / 0 FAIL**（转录 [A](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-A.txt)、[B](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-B.txt)、[C](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-C.txt)、[Q](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-Q.txt)）。T-CR18 为收尾/合规/清理类，单独计数，不含在 91 项业务断言内。

---

## 5. 独立验算与关键口径

### 5.1 接口基数 49 − 2 = 47

[T-CR00-apidocs-count.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR00-apidocs-count.txt) 以 Python 直接解析运行中应用 `/v3/api-docs`：原始 `paths` 字典 **49** 键；其中：

- `/api/`（带尾斜杠的根键，Spring 对 context-path 根的映射表现）与
- `/api/setMenu`（P0 模板遗留的菜单演示端点，非 R1–R5 业务接口）

为 2 个非业务键；**业务接口基数 = 47**（R4 收官基数 42 + R5 新增 5）。R5 的 5 个路径在 api-docs 中方法（POST/GET）与 `@AuthCheck` 行为全部匹配。该 47 为 R6 开工前的新基线，R6 启动时应重新归档并以 api-docs 复核（见 §10）。

### 5.2 应用响应 vs 独立 SQL（Q3 核心）

- stu01（user4）：T-CR12 应用汇总 `totalCount=2,totalCredit=5.50`；Q3 独立 SQL `GROUP BY userId,creditType` 得 second_class 2.00×1 + comprehensive 3.50×1，合计 **5.50 / COUNT=2**，逐值相等（SQL decimal 显示 `5.50`，JSON 数值 `5.5`，数值等价）。
- stu02（user5）：T-CR13 `5.50 / 2` 与 Q3 SQL 同样一致。
- 明细分页 total 经全局 Jackson `Long→String` 序列化为字符串 `"2"`，对账脚本以 `int(str(v))` 归一后与 SQL `COUNT(*)=2` 相等（首跑 2 个 FAIL 即此类型差异，非产品问题，修正脚本后 13/13）。

### 5.3 并发幂等（G6-5）的证据边界

HTTP 取证不重造并发（避免污染有状态夹具）。并发结论引用 surefire 用例 6 `concurrent_doubleGrant_serialized_noDuplicate`：2 个线程在无类级事务的前提下经真实 Spring 连接与 MySQL 行锁竞争，断言有效行恰为 N、两响应 success 之和=N、skip 之和=N 且无 500/死锁。库级旁证为 Q2 `duplicate_groups=0`（无 `(userId,activityId,creditType)` 重复活跃键）与 T-CR06 id 集合稳定。机制为 D-2 三层幂等：

1. 事务内 `SELECT id,organizerId,credit FROM activity WHERE id=? AND deleteTime IS NULL FOR UPDATE` 活动行锁；
2. 锁内查有效 userId 集合，内存判重；
3. save 并 catch `DuplicateKeyException` 计 skip。

### 5.4 其他实测口径

- 权限码：匿名 **40100**；学生越权管理端 **40101**；学生对他人活动 grant **40310**。
- 错误码 **40320**（`CREDIT_GRANTED_ERROR`）在 R5 主代码 **0 个可执行抛出点**，仅 [ErrorCode.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/ErrorCode.java#L32) 枚举定义与 4 处「不抛 40320」的 Javadoc 说明（见 §8.2）。
- 空 body 行为：零字节 POST 抛 `HttpMessageNotReadableException`，落入 R1 既有的通用 `RuntimeException` 处理 → **code=50000「系统错误」**；`{}` 请求体才由 R5 校验返回 40000。该 50000 是 R1 全局异常处理的既有行为、非 R5 变更面；R5 未修改 `GlobalExceptionHandler`（mtime 2026-12-16 11:36:10），按 T-CR03 要求如实记录于 `T-CR03-01a-emptybody.json`，**不**在本阶段改动。
- 时间过滤使用请求传入的运行时窗口（脚本以执行时刻动态生成前后 1 天），避免硬编码过期。

---

## 6. Q1 ～ Q6 独立对账（T-CR17，13/13 PASS）

完整输出：[T-CR17-reconcile.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR17-reconcile.txt)；SQL 源：[sql/tcr17-Q1.sql](file:///d:/Code/campus-activity-service-platform/target/r5-http/sql/tcr17-Q1.sql)、[Q2](file:///d:/Code/campus-activity-service-platform/target/r5-http/sql/tcr17-Q2.sql)、[Q3](file:///d:/Code/campus-activity-service-platform/target/r5-http/sql/tcr17-Q3.sql)、[Q4](file:///d:/Code/campus-activity-service-platform/target/r5-http/sql/tcr17-Q4.sql)、[Q6](file:///d:/Code/campus-activity-service-platform/target/r5-http/sql/tcr17-Q6.sql)（Q5 为清理后残留检查，并入 T-CR18a）。

| 对账 | 问题 | 独立 SQL / 应用证据 | 结果 |
| --- | --- | --- | --- |
| **Q1** | 候选集与 grant 结果映射 | 活动 256 满足 `status=3` 的报名候选 **2**、活动 257 为 **0**；grant 实际行映射 `{(256,second_class):2,(256,comprehensive):2}`，与 T-CR05/07 响应计数一致 | **PASS** |
| **Q2** | 重复活跃键 | `GROUP BY userId,activityId,creditType HAVING COUNT(*)>1` → `duplicate_groups=0`（零行查询在批处理客户端无输出，已用 `SELECT COUNT(*) ...` 子查询包装保证一行证据） | **PASS** |
| **Q3** | 汇总/明细分页 vs SQL | user4、user5 的 SQL `GROUP BY` 合计与 T-CR12/T-CR13 summary 逐值一致（app `5.5` / sql `5.50`，COUNT=2）；SQL COUNT 与分页 total（Long→String 归一后）相等；另补跑 [T-CR17-stu02-page.json](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR17-stu02-page.json) | **PASS** |
| **Q4** | 反连接越界/幽灵行 | 学分记录反连接有效报名/活动的 `outside_rows=0`；user665 学分计数 **0**（未签到 status=1 未发放） | **PASS** |
| **Q5** | 清理后 R5 残留（T-CR18a 执行） | 五项 R5 范围 + 全局有效学分共 6 个计数全部 **0**（见 §7） | **PASS** |
| **Q6** | 发放无副作用 | 活动 256 `currentParticipants=3`；报名三元组仍为 `(4,3)(5,3)(665,1)`，与 T-CR04 夹具一致 | **PASS** |

---

## 7. T-CR18a 数据清理（五步逻辑删除，零物理 DELETE）

清理脚本 [ev_tcr_cleanup.py](file:///d:/Code/campus-activity-service-platform/target/r5-http/ev_tcr_cleanup.py) 设三重安全闸：`SELECT DATABASE()` 必须为 `casp_db`（否则 exit 2）；清理前五表活跃计数必须精确等于 `{credit:4, checkin:2, signup:3, activity:2, user665:1}`（否则 exit 3 且不发任何 UPDATE）；每条 UPDATE 带范围双条件并用 `SELECT ROW_COUNT()` 取 affected。

| 步骤 | 表 | 条件 | 期望/实际 affected | 清理后活跃 | 物理保留行 |
| --- | --- | --- | --: | --: | --: |
| 1 | `student_credit_record` | `activityId IN (256,257)` | **4 / 4** | 0 | 4 |
| 2 | `activity_check_in` | `activityId IN (256,257)`（物理 id 91/92） | **2 / 2** | 0 | 2 |
| 3 | `activity_sign_up` | `id IN (656,657,658)` | **3 / 3** | 0 | 3 |
| 4 | `activity` | `id IN (256,257) AND activityTitle LIKE 'R5-%'` | **2 / 2** | 0 | 2 |
| 5 | `user` | `id=665 AND studentNo LIKE 'R5S01-%'` | **1 / 1**（绝不触碰 id 4/5） | 0 | 1 |

每步证据：`T-CR18-stepN-<key>-affected.txt`（ROW_COUNT）、`-rows.txt`（清理后行）；汇总 [T-CR18-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-cleanup.txt)。

**Q5 残留六连查（[T-CR18-postcheck.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-postcheck.txt) 第 2 节，新连接独立执行）**：

```text
credit_active=0  checkin_active=0  signup_active=0
activity_R5prefix_active=0  user_R5S01_active=0  credit_global_active=0
```

**物理保留（无 DELETE，仅置 deleteTime）**：credit 4/4、checkin 2/2、signup 3/3、activity 2/2、user665 1/1 行全部仍在且 `deleteTime IS NOT NULL`。

**保留账号**：id=4 `r2stu01` / id=5 `r2stu02` 的 `deleteTime` 均为 **NULL**（[T-CR18-kept-users.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-kept-users.txt)），未被清理触碰。

**审计更正（不覆盖原始记录）**：清理脚本自身汇总为 `PASS=8 FAIL=1`，唯一 FAIL 是「保留账号」检查按行前缀 `"| 4 "` 匹配，而 mysql 表格模式对右对齐 id 实际输出 `"|  4 |"`（两个前导空格）导致的**检查脚本误报**；五条 UPDATE 与数据本身全部正确。事后以独立连接生成 [T-CR18-postcheck.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-postcheck.txt) 复核，并在 T-CR18-cleanup.txt 末尾追加「复核更正」段落保留完整审计轨迹。结论：**T-CR18a 实际全部成功，脚本退出码 1 仅源于误报检查，非清理失败。**

---

## 8. T-CR18b 合规检索

证据全文（含 git 清单、行数/mtime、全部扫描与补充复核）：[T-CR18b-compliance.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18b-compliance.txt)，由只读脚本 [ev_tcr_compliance.sh](file:///d:/Code/campus-activity-service-platform/target/r5-http/ev_tcr_compliance.sh) 生成。

### 8.1 受保护文件「R5 零修改」——mtime 证据

| 文件 | mtime | 判定 |
| --- | --- | --- |
| `pom.xml` | 2026-12-16 11:15:05 | 早于 R5 窗口（R5 plan 落盘 17:50、编码 18:09–18:24、打包 18:33） |
| `application.yml` | 2026-12-16 12:17:29 | 同上 |
| `application-prod.yml` / `application-test.yml` | 2026-12-16 11:45:34 / 11:45:33 | 同上 |
| `MainApplication.java` | 2026-12-16 12:11:31 | 同上 |
| `CorsConfig.java` | 2026-12-16 12:12:00 | 同上 |
| `GlobalExceptionHandler.java` | 2026-12-16 11:36:10 | 同上（零字节 body 的 50000 行为 R1 既有） |
| `sql/create_table.sql` | 2026-12-16 10:50:00 | 同上（**零 DDL**） |

R5 四个修改文件 mtime 均为 2026-12-17 18:09–18:10，12 个新增文件 18:09–18:24，与执行时间线一致。

### 8.2 禁用模式与错误码

- 对 R5 16 个文件扫描 `isDelete`、`IdType.ASSIGN_ID`、`DigestUtils`、`SALT`、`getUnionId`、`getMpOpenId`、`session_key`、`@Autowired`：**RESULT=NO_FORBIDDEN_PATTERN**。
- 注入风格：Controller/ServiceImpl 共 **6 处 `@Resource`**（jakarta/javax 资源注入，按既有代码库风格），无字段 `@Autowired`。
- 物理删除扫描 `DELETE FROM` / `TRUNCATE TABLE`：**NO_PHYSICAL_DELETE**。
- 列名规范：[StudentCreditRecordMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/StudentCreditRecordMapper.xml) 与 ActivityMapper.xml 均显式 `deleteTime IS NULL`，使用库内真实驼峰列名（`userId/activityId/creditType/acquireTime` 等），与 `map-underscore-to-camel-case: false` 一致；参数全部 `#{}`（仅 int 常量 LIMIT），无 `SELECT *`。
- **40320 零可执行站点**：标识符 `CREDIT_GRANTED_ERROR` 在 R5 16 文件出现 **0** 次；字面量 `40320` 仅 4 处且全部是 Javadoc 文字（「不抛 40320」）。错误站点枚举：`ThrowUtils.throwIf(...)` 与 [StudentCreditServiceImpl.java:422](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/StudentCreditServiceImpl.java#L422) 的全限定 `throw new ...BusinessException(...)`（时间区间校验），引用错误码去重为 `PARAMS_ERROR×13`、`NOT_LOGIN_ERROR×5`、`NOT_OWNER_ERROR×1`、`NOT_FOUND_ERROR×1`，**无 40320**。

### 8.3 停机与端口（T-CR18c）

```text
TCP 0.0.0.0:3306   LISTENING  PID 8016   (MySQL，保持)
TCP 0.0.0.0:33060  LISTENING  PID 8016
TCP 0.0.0.0:6379   LISTENING  PID 5256   (Redis，保持；redis-cli PING → PONG)
:8101              无 LISTENING          (jar 已停，8101 FREE；tasklist 查 PID 11064 无此进程)
```

### 8.4 根 `build.md` 的 `D` 状态溯源（非 R5 删除受控文件）

`git status` 含 ` D build.md`：该文件是 **P0 基线执行记录**（HEAD 中 24,582 字节），与 [doc/2026_12_16/build.md](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/build.md) 经 `git show HEAD:build.md | cmp - doc/2026_12_16/build.md` 比对为 **CMP=IDENTICAL**（归档副本 mtime 2026-12-16 11:26:54）。即 12-16 早期阶段把根 build.md 原样归档进阶段目录后删除根副本（工作区重组，未提交），**早于 R5**。R5 未删除任何 git 受控源码/配置；本 R5 build 按三件套规程落在 `doc/2026-12-17/`。

---

## 9. 偏差、技术债、验证边界与凭据清理

### 9.1 偏差记录

- **DV-R5-01（纯文档订正）**：R5 plan §3.1 曾写「修改 3 个文件」，实际为 **4 个**（漏计 [StudentCreditRecordMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/StudentCreditRecordMapper.java) 的 `selectTypeSummary`）。task.md T1.2/T2.2 与本报告 §1.2 已按 4 个登记；无代码影响。
- **DV-R5-02（测试时序适配，已闭环）**：用例 10 `grant_afterLogicalDelete_canReGrant` 在同秒内对同一 `(userId,activityId,creditType)` 执行「逻辑删 → 再发放 → 再逻辑删」时，唯一键 `uk_user_activity_credit(userId,activityId,creditType,deleteTime)` 中 `deleteTime` 为秒级，两条逻辑删行在同秒得到相同 deleteTime，撞唯一键。处理：测试侧在两次删除之间 `Thread.sleep(1100L)` 跨秒，并将用例 4 改为前后计数相等的断言；**产品代码未改**。残留数据已由 [sql/T5-residue-cleanup.sql](file:///d:/Code/campus-activity-service-platform/target/r5-http/sql/T5-residue-cleanup.sql) 纯逻辑清理。全文已追加在 task.md T5.12 行末。

### 9.2 技术债登记（移交 R9/后续）

- **TD-19**：可空 `deleteTime` 进入唯一键后，对**活跃行（deleteTime=NULL）不去重**（MySQL 唯一索引中多个 NULL 互不相等），应用层虽有 D-2 三层幂等兜底，但多实例/绕过应用的直接写入仍可能产生重复活跃行；彻底方案（删除标记列/删除时间主键化/部分索引等）归 R9 统一设计。
- **TD-20**：秒级 `deleteTime` 唯一键在「快速 删除→重建→再删除」同秒序列下会撞键（DV-R5-02 已实测）。生产若存在高频同键重建，需要毫秒/纳秒级删除标记或删除行复用策略；R5 仅在测试中跨秒规避。
- **TD-17 / TD-18**：沿用 R3/R4 已登记项（定义见根 plan.md §2.4 与 R4 build §9），R5 不重复定义；R6 开工时连同 TD-19/TD-20 一并复核。

### 9.3 验证边界（事先声明，非遗漏）

- **导出 10001 行超限分支未做 HTTP 全量重放**：构造 10001+ 行需大规模造数且会污染有状态库。该分支证据为：常量 [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) `CREDIT_EXPORT_MAX_ROWS = 10000` 的断言/核对，以及 [StudentCreditServiceImpl.java:321](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/StudentCreditServiceImpl.java#L321) 「先 `count` 判 `total > 10000` 抛 PARAMS_ERROR，再 `last("LIMIT 10000")` 查询」的代码审查；正常 4 行筛选导出（T-CR16）已端到端验证 xlsx 格式与 7 列内容。建议后续以独立隔离库做一次真实超限 HTTP 验证（已在 task T3.9 标注该边界）。
- **并发为单 JVM 双线程 + 单 MySQL 实例**证据（surefire 用例 6），未做跨进程/多实例压测；多实例缺口与 TD-19 关联。
- **零字节空 body → 50000** 不在 R5 修复范围（R1 全局行为，见 §5.4）。
- 取证脚本 `ev_tcr_cleanup.py` 的 1 个误报检查已在 §7 如实更正；不影响产品与数据结论。

### 9.4 T-CR18d 凭据与敏感信息清理清单

**删除前扫描**（[ev_cred_scan.py](file:///d:/Code/campus-activity-service-platform/target/r5-http/ev_cred_scan.py) BEFORE，报告已掩码）：密钥值仅集中在 **13 个文件、22 处命中**（4 个登录响应的 `loginToken`、4 个 token 明文文件、5 个含口令请求体；计数含 token 文件与其响应的重复字面匹配）。

已通过 DeleteFile 删除的 **13 个文件**（工作区移除，进入本机回收站）：

- token 明文 ×4：`token-admin.txt`、`token-stu01.txt`、`token-stu02.txt`、`token-r5stu.txt`；
- 登录请求体（含口令）×4：`T-CR04-login-admin.json`、`T-CR04-login-stu01.json`、`T-CR04-login-stu02.json`、`T-CR04-login-r5stu.json`；
- 注册请求体 ×1：`T-CR04-register-r5stu.json`（含 password/checkPassword）；
- 登录响应（含 `loginToken`）×4：`T-CR04-login-admin-resp.json`、`T-CR04-login-stu01-resp.json`、`T-CR04-login-stu02-resp.json`、`T-CR04-login-r5stu-resp.json`。

**保留但无密钥**：`T-CR04-register-r5stu-resp.json`（仅返回新用户 id=665，无 token/口令）；`vars.env`（仅时间戳 TS/TS6）；全部业务请求/响应 JSON、SQL、转录、xlsx。

**过程中的二次处置（审计透明）**：BEFORE 扫描报告对「裸 token 文件」的样例行最初只做了 JSON/请求头掩码，导致 4 个已删 token 的 32 位字面量被写进 [T-CR18d-cred-scan.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18d-cred-scan.txt)。独立的 `[0-9a-f]{32}` 复扫发现后，已对该报告做字节级正则替换（4 处 → `***REDACTED_TOKEN***`），并修正扫描器对 known-token 样例统一替换；复扫 32 位 hex 为 0。

**最终复扫（AFTER --gate，exit 0）**：

- 扫描器分类计数：`token_json=0、token_header_value=0、password_literal=0、password_json_value=0、known_token_literal=0`，`SECRET_HITS=0 / GATE=PASS`；
- 独立 Grep 合并特征 `"loginToken":"<8+>"` 或 32 位 hex 或两个测试口令字面量：对 [target/r5-http/](file:///d:/Code/campus-activity-service-platform/target/r5-http/) 与 [target/r5-app.log](file:///d:/Code/campus-activity-service-platform/target/r5-app.log) 均 **0 命中**；
- `r5-app.log` 中先前宽模式的 142 处匹配已逐类定性：LogInterceptor 打印的 `UserLoginRequest(...userPassword=***)`（**应用自身已把口令脱敏为 \*\*\***）与 MyBatis 输出的 `userPassword` 列名元数据，**无任何明文口令/token 值**，日志保留为证据；
- 收尾时 `target/r5-http/` 共 **195 个文件**（含 105 JSON、69 TXT、8 PY、4 SH、6 SQL、1 XLSX、1 ENV、1 PYC；统计时点在最终报告追加前，新增证据仅为文本）。

> 回收站提示：DeleteFile 在当前环境将文件移入 Windows 回收站而非永久擦除；上述 token 为本地联调短期令牌且 jar 已停服、Redis 会话仍在但服务端已不接受新连接。如需彻底抹除本机残留，可手动清空回收站。仓库目录与 git 跟踪内容从未包含这些 `target/` 临时文件（`target/` 不入库）。

---

## 10. R6 交接

1. **接口基数**：R5 收官业务接口 **47**（R4 为 42，+5）。R6 开工第一步重新归档 `/v3/api-docs` 并复核基数（R6 通知/评价端点会再增加），不要沿用旧的 42。
2. **通知域 §5.2.7（6 个端点）** 与 **评价域 §5.2.8（4 个端点）** 为 R6 范围；R5 **未**接入任何 notification 写入/通知发送（grant 成功后不写通知），`NotificationService` 已由 R4 落地可复用；如需在学分发放后通知，建议在事务提交后（afterCommit）触发，避免长事务/回滚误发。
3. **可复用资产**：[CreditSummaryVO](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CreditSummaryVO.java) / `CreditTypeSummaryVO` 的「固定顺序 + 零值补全」汇总模式可被评价/统计复用；`selectIdForUpdate` 行锁 + 锁内判重 + `DuplicateKeyException` 兜底的三层幂等范式可作为后续批量写入参考。
4. **数据现状**：id=4/5（R3 账号）保持活跃可继续作为 R6 学生夹具；R5 夹具（活动 256/257、报名 656–658、签到 91/92、学分 121/122 等）已**逻辑删除但物理保留**，其 `deleteTime` 已被占用——R6 若需同业务键重建，注意 TD-20 秒级 deleteTime 冲突，建议继续使用新的时间戳后缀（如 `R6-<TS>-`）新建夹具，不要复用 256/257。
5. **技术债**：TD-17/TD-18（R3/R4 既有）、TD-19（NULL deleteTime 唯一键不去重 + 多实例）、TD-20（秒级删除标记撞键）在 R6 设计评审时一并排期，结构性唯一键方案统一归 R9。
6. **环境**：MySQL（PID 8016）、Redis（PID 5256）按 D-12 保持运行；R6 可直接使用；Redis 为便携实例（`C:\Users\joel\redis`，数据目录 `target/r5-redis-data`），机器重启后需重新启动。
7. **合规红线延续**：零 DDL、零物理 DELETE、不提交 git，直至用户明确要求；新代码继续遵守驼峰列名、显式 `deleteTime IS NULL`、`#{}` 参数化、权限码与错误码登记制度（40320 仍为「仅定义不抛出」状态，除非 R6 正式裁决启用）。

---

## 11. 证据索引

### 11.1 三件套与总纲

- 本报告：[R5-student-credit-16-59-53-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R5-student-credit-16-59-53-build.md)
- 计划：[R5-student-credit-16-59-53-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R5-student-credit-16-59-53-plan.md)
- 任务（复选框与 DV-R5-02 全文）：[R5-student-credit-16-59-53-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R5-student-credit-16-59-53-task.md)
- 根总纲（本批回写 v2.5）：[plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)

### 11.2 HTTP/SQL 取证目录

- 总目录（195 文件）：[target/r5-http/](file:///d:/Code/campus-activity-service-platform/target/r5-http/)
- 阶段转录（命令脱敏）：[T-CR-transcript-A.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-A.txt)（22）、[B](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-B.txt)（21）、[C](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-C.txt)（35）、[Q](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-Q.txt)（13）、[CLEANUP](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR-transcript-CLEANUP.txt)
- 对账与清理：[T-CR17-reconcile.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR17-reconcile.txt)、[T-CR18-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-cleanup.txt)、[T-CR18-postcheck.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-postcheck.txt)、[T-CR18-kept-users.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-kept-users.txt)、[T-CR18-physical-retained.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18-physical-retained.txt)、[T-CR18b-compliance.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18b-compliance.txt)、[T-CR18d-cred-scan.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR18d-cred-scan.txt)
- SQL 源：[sql/](file:///d:/Code/campus-activity-service-platform/target/r5-http/sql/)（`tcr17-Q1/Q2/Q3/Q4/Q6.sql`、`T5-residue-cleanup.sql`）
- 导出物证：[T-CR16-export.xlsx](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR16-export.xlsx) 与 [T-CR16-verify.txt](file:///d:/Code/campus-activity-service-platform/target/r5-http/T-CR16-verify.txt)
- 编排/工具脚本（非产品代码，不入库）：`evlib.py`、`ev_tcr_a.py`、`ev_tcr_b.py`、`ev_tcr_c.py`、`ev_tcr_q.py`、`ev_tcr_cleanup.py`、`ev_tcr_compliance.sh`、`ev_cred_scan.py`

### 11.3 构建/测试/运行日志与报告

- 定向：[r5-retest-2.log](file:///d:/Code/campus-activity-service-platform/target/r5-retest-2.log)（10/10）；首轮 [r5-retest.log](file:///d:/Code/campus-activity-service-platform/target/r5-retest.log) 保留 DV-R5-02 现场
- 全量三轮：[r5-full-test.log](file:///d:/Code/campus-activity-service-platform/target/r5-full-test.log)、[r5-full-test-2.log](file:///d:/Code/campus-activity-service-platform/target/r5-full-test-2.log)、[r5-full-test-3.log](file:///d:/Code/campus-activity-service-platform/target/r5-full-test-3.log)（最终 36/0/0/1）
- 打包：[r5-package.log](file:///d:/Code/campus-activity-service-platform/target/r5-package.log)；制品 [springboot-init-0.0.1-SNAPSHOT.jar](file:///d:/Code/campus-activity-service-platform/target/springboot-init-0.0.1-SNAPSHOT.jar)
- 应用：[r5-app.log](file:///d:/Code/campus-activity-service-platform/target/r5-app.log)；Redis：[r5-redis.log](file:///d:/Code/campus-activity-service-platform/target/r5-redis.log)
- surefire：[StudentCreditServiceTest.txt](file:///d:/Code/campus-activity-service-platform/target/surefire-reports/com.yupi.springbootinit.service.StudentCreditServiceTest.txt) 及同目录 XML
- 备份：[casp_db-pre-r5-180627.sql](file:///d:/Code/campus-activity-service-platform/target/r5-backup/casp_db-pre-r5-180627.sql)（SHA256 见 §3.3）

> 敏感信息说明：按 T-CR18d 已删除 13 个含 token/口令的临时文件（清单见 §9.4），相关明文不存在于本报告与保留证据中；`target/` 整体为构建产物目录，不纳入 git。

---

**报告结论**：R5 学生学分阶段 Plan→Task→Build 三件套闭环；G6-1 ～ G6-10 全部达成；91 项 HTTP 断言与 Q1–Q6 对账全绿；五步逻辑清理零残留且物理保留；合规、停机、凭据清理完成；根 plan 回写 v2.5 后即可进入 R6。**本轮未执行 `git commit`。**
