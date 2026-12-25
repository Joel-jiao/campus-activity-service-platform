# CORE 核心功能对齐专项（含受控 DDL）· 构建与取证报告（build）

> 依据 [plan](./CORE-align-12-03-40-plan.md) · [task](./CORE-align-12-03-40-task.md) · 需求源 [核心功能对齐.md](file:///d:/Code/campus-activity-service-platform/核心功能对齐.md)
> 结论：**G-CORE-1～10 全部达成**（含 1 项环境观察 DV-CORE-09）；后端业务接口 **65 → 67**、api-docs **65 → 67 键**、全量测试 **208（207 执行 + 1 既有 skip）0 Fail/0 Err**、前端 `type-check`/双端构建 EXIT=0、HTTP 取证 **91 PASS / 0 FAIL**、DB 回基线（category 启用 4 + 旧 5 停用保留）、未 commit。

---

## 0. 结论速览（门禁对照）

| 门禁 | 判据摘要 | 结果 | 关键证据 |
| --- | --- | --- | --- |
| G-CORE-1 | 登录强制：无 token 打开启动页/详情页 → 登录页；登录后进入；既有公开端点匿名回归不变 | **达成** | `App.vue` 无 token `reLaunch('/pages/login/index')`；`activity`/`activity-detail`/`checkin` 加载即 `requireLogin()`；H5 冒烟 [T-CORE-13](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-13-h5-smoke.txt)；[T-CORE-11](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-11-regression-security-apidocs.txt) 匿名旧公开端点 code=0 |
| G-CORE-2 | 第一行 3 下拉（活动大类/学年/学期）+ 第二行 5 Tab 全部渲染可切换；下拉联动刷新当前 Tab | **达成** | `pages/activity/index.vue` 重构（3 picker + 5 Tab + 横向表格 + 分页）；H5 冒烟记录 |
| G-CORE-3 | 活动预告 8 列 + `signUpState=PREVIEW` 口径 + 放大镜进详情 | **达成** | [T-CORE-01](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-01-activity-create-detail.txt)、[T-CORE-02-03](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-02-03-list-scene.txt)（PREVIEW 仅未开始报名；SQL 对账一致）；冒烟 8 列表头 + 放大镜 |
| G-CORE-4 | 可参加活动 9 列 + `signUpState=OPEN`（窗口内且有余位），满员/未开始/已结束/待审/取消不命中 | **达成** | [T-CORE-02-03](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-02-03-list-scene.txt) OPEN=[748..752]，full/expired/canceled/pending 不命中；`ActivityListSceneTest` 6/6 |
| G-CORE-5 | 我的活动 10 列 + 三下拉筛选生效 + 仅本人 | **达成** | [T-CORE-07](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-07-my-signups.txt)（单位/大类/类别/积分学时/完成状态/电话/`completed`）；`ActivitySignUpCoreFieldsTest` 5/5 |
| G-CORE-6 | 综测成绩统计按学年学期分组，ABCD 加权（35/30/20/15）总分正确（80/90/70/60→78.00、空集、学时排除） | **达成** | [T-CORE-08-09](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-08-09-statistics.txt)（总分 78.00、SQL 独立复算 7800 分、空集、学期筛选）；`ComprehensiveStatisticsTest` 6/6 |
| G-CORE-7 | 活动分数统计仅 ABCD（学时排除），列=活动名称/分数类别/分数，分页筛选，仅本人 | **达成** | [T-CORE-08-09](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-08-09-statistics.txt)（4 行、字段 8 项、term=4/mismatch=0/page2=2/stu2=0、pageSize=21→40000）；`ActivityScoreStatisticsTest` 4/4 |
| G-CORE-8 | `creditType` 命名统一：DB 注释/default、枚举 5 值、实体/DTO/VO、前端文案/管理端选项/生成类型；旧三值 40000；grant 派生与不一致校验 | **达成** | [T-CORE-10](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-10-ddl-verify.txt)（creditType default A + 新注释）；[T-CORE-05-06](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-05-06-signup-checkin-grant.txt)（A/B/C/D/STUDY_HOURS 快照、不一致 40000、重复发放 skip=1）；`StudentCreditCoreTypeTest` 6/6 |
| G-CORE-9 | 活动详情 25 字段：新增/编辑校验矩阵、详情返回/展示齐全、`applyTime` 服务端写入、`completed` 被登录人派生；DDL 备份→patch→SHOW CREATE TABLE 复核 + rollback 齐备 | **达成** | [T-CORE-01](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-01-activity-create-detail.txt)、[T-CORE-04](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-04-validation-permission.txt)（23 项 illegal 均 40000 + 零写入 + 40310/40311）、[T-CORE-10](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-10-ddl-verify.txt)；备份 `target/core-backup/casp_db-20261225-083346.sql`；`ActivityCoreFieldsServiceTest` 10/10 |
| G-CORE-10 | 全量测试 0 Fail/0 Err、package 成功、jar 冷启动 Started、api-docs 67 键、前端 type-check/双端构建 EXIT=0；逻辑清理残留 0、DB 回基线、Redis DB2=0、证据无凭据；文档回写；未 commit | **达成**（环境观察见 DV-CORE-09） | `core-full-test.log` 208/0/0/1；jar 134,111,954 B；`core-app.log` Started 6.462s、ERROR 0；[T-CORE-11](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-11-regression-security-apidocs.txt) paths=67；`core-fe-*.log`；[T-CORE-12](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-12-cleanup.txt) |

---

## 1. 交付物清单

### 1.1 新增文件

| 路径 | 职责 |
| --- | --- |
| [sql/patch_20261224_core_align.sql](file:///d:/Code/campus-activity-service-platform/sql/patch_20261224_core_align.sql) | 受控增量 DDL：`activity` +15 列 + `idx_major_term`；`student_credit_record` `creditType` MODIFY（default `A` + 新注释）+ `schoolYear/semester` + `idx_user_term`；`activity_category` 新增 4 大类 + 旧 5 类 `status=0`（已执行） |
| [sql/rollback_20261224_core_align.sql](file:///d:/Code/campus-activity-service-platform/sql/rollback_20261224_core_align.sql) | 回滚脚本（仅交付不执行：恢复旧 5 类启用/新 4 类停用保留行、删除新增列与索引、恢复 creditType 旧注释/默认） |
| [ComprehensiveQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/credit/ComprehensiveQueryRequest.java) | 综测统计请求 DTO（`schoolYear?/semester?` + 分页） |
| [ActivityScoreQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/credit/ActivityScoreQueryRequest.java) | 活动分数统计请求 DTO |
| [ComprehensiveScoreVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/ComprehensiveScoreVO.java) | 综测统计响应 VO（`schoolYear/semester/scoreA/scoreB/scoreC/scoreD/totalScore`） |
| [ActivityScoreVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/ActivityScoreVO.java) | 活动分数响应 VO（`id/activityId/activityTitle/creditType/creditTypeText/score/schoolYear/semester`） |
| [ActivityCoreFieldsServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCoreFieldsServiceTest.java) | 活动新字段校验/申请时间只读/编辑冻结（10） |
| [ActivityListSceneTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityListSceneTest.java) | PREVIEW/OPEN/三筛选/非法/缺省旧行为/VO（6） |
| [ActivitySignUpCoreFieldsTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivitySignUpCoreFieldsTest.java) | 我的活动扩展字段/`completed`/三筛选/仅本人（5） |
| [StudentCreditCoreTypeTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/StudentCreditCoreTypeTest.java) | 5 枚举/grant 派生/不一致与旧值 40000/快照/summary 5 项（6） |
| [ComprehensiveStatisticsTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ComprehensiveStatisticsTest.java) | 加权 78.00/空集/学时排除/分组筛选分页/仅本人（6） |
| [ActivityScoreStatisticsTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityScoreStatisticsTest.java) | 仅 ABCD/学时排除/字段/筛选分页/仅本人（4） |
| `caspUniapp/src/api/generated/models/` 8 个新模型 | `ComprehensiveQueryRequest`/`ComprehensiveScoreVO`/`Page_ComprehensiveScoreVO_`/`BaseResponse_Page_ComprehensiveScoreVO_`/`ActivityScoreQueryRequest`/`ActivityScoreVO`/`Page_ActivityScoreVO_`/`BaseResponse_Page_ActivityScoreVO_`（`npm run gen:api` 生成） |

### 1.2 修改文件（均在 plan 授权范围内）

**后端主代码**：`CreditTypeEnum`（5 值：A/B/C/D/STUDY_HOURS，Javadoc 同步）；`Activity`（+15 字段）；`StudentCreditRecord`（+`schoolYear/semester`，`creditType` 口径）；`ActivityAddRequest`（+14 可提交字段）；`ActivityQueryRequest`（+`schoolYear/semester/signUpState`）；`CreditGrantRequest`（`creditType` 可空 Javadoc）；`CreditQueryRequest`（新枚举过滤）；`SignUpQueryRequest`（+`categoryId/schoolYear/semester`）；`ActivityVO`（+15 字段 + `activityAttrText` + `completed`）；`SignUpVO`（+8 字段）；`CreditVO`（+`schoolYear/semester`）；`CreditSummaryVO`/`CreditTypeSummaryVO`/`CreditExcelVO`（5 值口径）；`ActivityServiceImpl`（新字段校验与默认带出、`applyTime`、白名单更新追加 14 字段、受限字段扩展、`buildBaseQueryWrapper` 学年/学期、`signUpState` PREVIEW/OPEN、VO 装配与详情 `completed`）；`ActivitySignUpServiceImpl`（`/my` 三筛选子查询 + 批量装配 8 字段无 N+1 + `completed=status==3`）；`StudentCreditService`/`StudentCreditServiceImpl`（grant 按 `activityAttr` 派生/一致性/快照/学时取值、summary 5 项补零、新枚举校验、`listMyComprehensiveScorePage`/`listMyActivityScorePage`）；`StudentCreditController`（+2 端点）；`StudentCreditRecordMapper`（+`selectComprehensiveGroups`/`countComprehensiveGroups`）；`StudentCreditRecordMapper.xml`（统计 SQL + `deleteTime IS NULL`/`userId` 强制）；`ActivityMapper.xml`（`selectIdForUpdate` 显式列追加 `activityTitle/activityAttr/studyHours/schoolYear/semester`）；`sql/create_table.sql`（同步最终定义：activity 15 列+索引、credit 新列/注释/索引、category 种子改 4 大类、`user.userPhone varchar(128)` 纠偏；**未执行**）。

**测试改造**：`ActivityMapperTest`、`ActivityCategoryServiceTest`、`ActivityCheckInServiceTest`、`ActivityFeedbackServiceTest`、`ActivitySignUpConcurrencyTest`、`ActivitySignUpServiceTest`、`DashboardServiceTest`、`NotificationServiceTest`、`StudentCreditServiceTest`（活动夹具补新必填字段并动态取启用大类 id；旧 `creditType` 夹具改新枚举；`StudentCreditServiceTest` 按“一活动一属性”重构多类型用例）。

**前端（18 文件，+1165/-163）**：`App.vue`（无 token → `reLaunch` 登录页）；`pages/activity/index.vue`（3 下拉 + 5 Tab + 横向表格 + 分页/刷新 + CSS 放大镜）；`pages/activity-detail/index.vue`（25 字段展示 + `requireLogin` + `completed` 文案）；`pages/checkin/index.vue`（`requireLogin`）；`pages-admin/activity-form/index.vue`（14 字段输入/选择 + 申请时间只读 + 前端校验对齐 + 锁定态受限字段）；`pages-admin/credit-manage/index.vue`、`pages/credit/index.vue`、`utils/format.ts`（5 值文案/选项/单位）；`api/modules/credit.ts`（2 新端点封装）；`api/generated`（9 文件更新 + 8 新模型）。

### 1.3 证据文件概览

- `target/core-backup/casp_db-20261225-083346.sql`（901,253 B）
- `target/core-http/`：`api-docs.json`、`run-core-http.out`、`T-CORE-01`～`T-CORE-12`、`T-CORE-13-h5-smoke.txt`
- 日志：`target/core-targeted-test.log`、`core-targeted-test2.log`、`core-full-test.log`、`core-package.log`、`core-app.log`、`core-fe-typecheck.log`、`core-fe-build-h5.log`、`core-fe-build-mp.log`

---

## 2. 构建与自动化测试

- 环境：Windows / JDK 1.8.0_514（Corretto）/ Spring Boot 2.7.2 / MySQL 8.0.46（3306）/ Redis（6379，dev db2）；执行日期 2026-12-25；全程未 `mvn clean`。
- **定向测试**（6 新类 + `StudentCreditServiceTest`，日志 [core-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/core-targeted-test.log) / [core-targeted-test2.log](file:///d:/Code/campus-activity-service-platform/target/core-targeted-test2.log)）：
  - 第一轮 47 用例：4 类 25 用例一次通过（`ActivityCoreFieldsServiceTest` 10、`ActivityListSceneTest` 6、`ActivitySignUpCoreFieldsTest` 5、`ActivityScoreStatisticsTest` 4）；其余 3 类首轮出现 3 Failures + 13 Errors（测试夹具/断言适配期问题）。
  - 修复后复跑 3 类：**Tests run: 22, Failures: 0, Errors: 0, Skipped: 0**（`ComprehensiveStatisticsTest` 6 + `StudentCreditCoreTypeTest` 6 + `StudentCreditServiceTest` 10）。
- **全量测试**（[core-full-test.log](file:///d:/Code/campus-activity-service-platform/target/core-full-test.log)）：`Tests run: 208, Failures: 0, Errors: 0, Skipped: 1` → **208（207 执行 + 1 既有 skip `CosManagerTest`）**，较入口 171 新增 37（6 新类：10+6+5+6+6+4）。
- **打包**（[core-package.log](file:///d:/Code/campus-activity-service-platform/target/core-package.log)）：`target/springboot-init-0.0.1-SNAPSHOT.jar` = **134,111,954 B**，LastWriteTime 2026-12-25 08:49:33，SHA256 `BC43C1EDEFE76C07147EDF172DD785E821206D1234E5E749DCB4BD6EBEF31253`。
- **jar 冷启动**（[core-app.log](file:///d:/Code/campus-activity-service-platform/target/core-app.log)）：PID 39196，`Started MainApplication in 6.462 seconds`（08:49:44），日志 ERROR 计数 **0**，api-docs **67 键**，分类启用 4 条；HTTP 取证结束后已停止自建 jar。

---

## 3. HTTP 取证环境与夹具

- 启动：`CASP_DB_PASSWORD=<本机 env> java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`，dev profile，8101；日志 `target/core-app.log`。
- 临时账号：`corehttp<ts>1`/`corehttp<ts>2`（口令仅在运行期临时文件，已随 T-CORE-12 清理与脚本删除，证据不含明文）。
- 夹具活动：`CORE-HTTP-<ts>-MAIN-A/B/C/D/H`（id 748/749/750/751/752，属性 A/B/C/D/STUDY_HOURS）、`PREVIEW`(753)/`FULL`(754)/`EXPIRED`(755)/`CANCELED`(756)/`PENDING`(757)/`LOCKED`(758)；`LOCKED` 的 status=2 通过受控 UPDATE 仅对自建行注入（DV-CORE-04）。
- 取证脚本输出通过 **91 PASS / 0 FAIL**（[run-core-http.out](file:///d:/Code/campus-activity-service-platform/target/core-http/run-core-http.out)）；脚本因含临时口令字面量已在收尾删除（DV-CORE-06）。

---

## 4. T-CORE 取证结果

| 编号 | 结果 | 关键证据 |
| --- | --- | --- |
| T-CORE-01 | 创建 5 活动 `code=0`；详情 25+ 字段齐全（含 `activityAttrText`/`applyTime`/`completed`/`categoryName`）；`applyTime` 服务端写入非空=1 | [T-CORE-01](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-01-activity-create-detail.txt) |
| T-CORE-02/03 | `signUpState=PREVIEW` 仅命中 753；`OPEN` 命中 [748..752]；缺省保持旧行为 8 条；大类筛选 cat31→[748,749]、cat32→[750,751,752]；学年+学期命中 5/不匹配 0；非法 `signUpState` 40000；SQL 对账一致 | [T-CORE-02-03](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-02-03-list-scene.txt) |
| T-CORE-04 | 23 项校验矩阵（旧属性/非法属性/电话/学工号/年级/对象/群体/社团/学年相邻/学期/学时联动/视频链接/介绍/地点/人数/申请与活动时间倒置等）**全部 40000 且零写入**；学生建活动待审→本人编辑成功；非 owner 编辑 `40310`；进行中改受限 `activityAttr`→`40311`，改 `notes`→`code=0` | [T-CORE-04](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-04-validation-permission.txt) |
| T-CORE-05/06 | stu1 报名 + admin 补签 5 活动 → status=3；grant（省略类型 / 指定类型 / overrideCredit）成功；记录 `A|80.00`、`B|90.00`、`C|70.00`、`D|60.00`、`STUDY_HOURS|2.00` 均含 `schoolYear=2026-2027/semester=第一学期` 快照；类型不一致 `40000`；重复发放 skip=1；有效记录总数 5 | [T-CORE-05-06](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-05-06-signup-checkin-grant.txt) |
| T-CORE-07 | `my/list/page/vo` 返回 8 新字段齐全（`organizerUnit/activityMajorName/activityAttr/activityAttrText/credit/studyHours/organizerPhone/completed=true`）；三筛选控制（term=5 / mismatch=0 由 02-03 与单测覆盖）；仅本人 | [T-CORE-07](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-07-my-signups.txt) |
| T-CORE-08/09 | 综测统计 2026-2027 第一学期 A=80/B=90/C=70/D=60、`totalScore=78.00`、学时排除、独立验算 7800 分→78.00、SQL 复算一致、stu2 空集、学期筛选；活动分数统计仅 ABCD 4 行、字段 8 项、term=4/mismatch=0/page2=2/stu2=0、pageSize=21 → 40000 | [T-CORE-08-09](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-08-09-statistics.txt) |
| T-CORE-10 | `SHOW CREATE TABLE activity/student_credit_record` + `SHOW FULL COLUMNS` + `activity_category` 字典核对（31～34 启用、旧 5 停用）与备份文件存在 | [T-CORE-10](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-10-ddl-verify.txt) |
| T-CORE-11 | api-docs **67 键**；2 新端点注册；匿名旧公开端点 `list/detail/cats=0`；匿名新/个人端点 40100；学生越权 grant `40310`；授权访问我的活动 `code=0` | [T-CORE-11](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-11-regression-security-apidocs.txt) |
| T-CORE-12 | 逻辑清理后：activity=2、signup=0、checkin=0、credit=0、feedback=0、notification=428、user=4；残留扫描全 0；category 9 行（4 启用 + 5 停用） | [T-CORE-12](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-12-cleanup.txt) |
| T-CORE-13 | H5 浏览器冒烟：无 token→登录页；登录后 3 下拉 + 5 Tab；预告 8 列 / 可参加 9 列 / 我的活动 10 列；综测 78；活动分数 4 行；CSS 放大镜进详情 27 字段（含申请时间、本人是否完成活动） | [T-CORE-13](file:///d:/Code/campus-activity-service-platform/target/core-http/T-CORE-13-h5-smoke.txt) |

---

## 5. 关键独立验算

- **综测加权**：A=80、B=90、C=70、D=60 → `80×35 + 90×30 + 70×20 + 60×15 = 2800+2700+1400+900 = 7800`（分）→ `78.00`（2 位 HALF_UP）；独立 SQL 复算 `2026-2027|第一学期|80.00|90.00|70.00|60.00` 与接口逐项一致。
- **列表口径**：PREVIEW/OPEN 以独立 SQL 条件复算 `PREVIEW=753`、`OPEN=748,749,750,751,752`，与接口 ids 一致；满员/已截止/待审/取消/未开始对照均不命中。
- **活动分数**：仅 ABCD 4 行（STUDY_HOURS 排除），`term=4/mismatch=0/page2=2/stu2=0`。
- **DDL 复核**：`activity` 15 新列 + `idx_major_term`、`student_credit_record` `schoolYear/semester` + `idx_user_term` + `creditType default 'A'` 新注释，与 patch 逐项一致。

---

## 6. 一致性与 SQL 对账

- 活动新列对账仅统计本次新建行（`applyTime >= 本次执行`）：`activityAttr` 全为 5 枚举、学年格式合法、学期白名单、学时联动满足，非法创建零写入（COUNT=0）；存量 2 条活动不改（新列 NULL，前端显示 `-`，D-13）。
- 学分记录：5 条记录类型与活动属性一致、`schoolYear/semester` 快照正确；重复发放 skip=1 无重复行；不一致/旧值 `40000`。
- 活动分数统计：接口 4 行与 SQL `creditType IN ('A','B','C','D')` 聚合一致；综测统计与 SQL 相关子查询复算一致。
- 清理前后计数：`activity 13→2`、`signup 6→0`、`checkin 5→0`、`credit 5→0`、`feedback 0→0`、`notification 444→428`、`user 6→4`；残留扫描 `residual_activity/user/signup/checkin/credit/feedback = 0/0/0/0/0/0`。
- 终检（2026-12-25 09:40 复核）：MySQL `user=4 / activity=2 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`，`activity_category` 共 9 行（启用 4、停用 5）；Redis DB2 `DBSIZE=0`。

---

## 7. 数据清理执行记录（零物理删除）

- 通道：受控 SQL `UPDATE ... SET deleteTime=NOW()`（按自建活动标题前缀 `CORE-`/`R5-SVC-` 与临时账号 `core%`/`r5t%` 条件；通知按当日 `createTime` 区间回 428）。
- 影响行数：activity 11、signup 6、checkin 5、credit 5、feedback 0、user 2、notification 16；物理行全部保留。
- 产物：`target/core-http/T-CORE-12-cleanup.txt`。
- Redis：DB2 测试键已清空并复核 `DBSIZE=0`；收尾复核发现 Redis 进程未存活，已用本机 `C:\Users\joel\redis\bin\redis-server.exe` + `redis.windows.conf` 重新拉起，6379 存活、DB2=0（DV-CORE-09）。

---

## 8. 合规检索结果

- 未新增第三方依赖、未改 `pom.xml`；未执行 `sql/create_table.sql`；patch 仅含 `ALTER`/字典 `INSERT`/旧类 `UPDATE status=0`；全程零物理 `DELETE`/`TRUNCATE`；未执行 rollback；未 `git commit`。
- 校验沿用 `ThrowUtils` + 手写 valid（未引 validation 依赖）；新增错误码 0（复用 40000/40100/40310/40311/40400）。
- 日志/证据脱敏：证据文件不含 token/口令明文；`loginToken` 仅作为字段名出现在 api-docs schema；临时登录响应/含口令请求体/取证脚本已删除（DV-CORE-06）。
- 保留账号 `id=1/2/4/5` 未改动；存量 2 条活动未修改。

---

## 9. 偏差、观察与风险（DV-CORE-01～09）

- **DV-CORE-01**：进行中/已结束/已取消受限字段冻结扩展至 `activityAttr/schoolYear/semester/studyHours`（plan D-4/§3.2 授权，前后端锁定一致；T-CORE-04 40311 实证）。
- **DV-CORE-02**：D-5 默认带出登录人电话/学号/学院仅对登录人已有资料生效，不豁免必填；资料缺失仍 40000。
- **DV-CORE-03**：综测统计仅对存在 ABCD 记录的分组成行（仅学时学期不成行，D-8“学时排除/空不补行”裁量）；前端页面总分显示 `78`（JSON 数值去尾零），接口/DB 语义 `78.00`。
- **DV-CORE-04**：`LOCKED` 活动 `status=2` 由受控 UPDATE 仅对自建行注入（无接口置进行中），其余夹具全走接口。
- **DV-CORE-05**：测试通知与清理按当日 `createTime` 区间 444→428（含既有测试残留，未触碰 428 历史行）。
- **DV-CORE-06**：HTTP 取证脚本因含临时账号口令字面量在收尾删除（输出证据保留）。
- **DV-CORE-07**：既有测试夹具适配扩至 9 个测试类（含 `ActivityCategoryServiceTest`，动态取启用大类 id 避免硬编码停用 id=1）。
- **DV-CORE-08**：rollback 脚本对新增 4 条大类采用 `status=0` 保留行而非物理删除（遵守零物理 DELETE 红线；T1.3 原文“删除 4 条新大类”按红线调整）。
- **DV-CORE-09（环境观察）**：自建 jar（PID 39196）已按 T10.2 停止并确认 8101 释放；收尾复核时检测到 IntelliJ IDEA 运行实例 `MainApplication`（PID 30792，09:37:47 启动，非本轮自建 jar）占用 8101，未擅自终止；同时 Redis 进程曾停止，已重新拉起（6379 存活、DB2=0）。
- **技术债**：`TD-CORE-01` 公开活动列表/详情/分类端点仍允许匿名（本轮按 D-11 仅前端强制登录，后端不收紧；后续收紧需另立阶段并回归 F5 匿名矩阵）；`TD-CORE-02` 综测权重 35/30/20/15 固化为常量不可配置。

---

## 10. 对下一阶段的交接

- 口径：`CreditTypeEnum` 仅 5 值（A/B/C/D/STUDY_HOURS），旧三值一律 40000；活动大类复用 `activity_category`（4 启用 + 旧 5 停用保留行）；`activity` 与 `student_credit_record` 含 `schoolYear/semester` 快照；综测总分权重固化。
- 接口：业务端点 67、api-docs 67 键；新增 `POST /studentCredit/my/comprehensive/page/vo` 与 `POST /studentCredit/my/activityScore/page/vo`；公开列表新增可选 `signUpState=PREVIEW|OPEN`（缺省旧行为）。
- 前端：`pages/activity/index.vue` 已成为 3 下拉 + 5 Tab 核心页；旧 `my-signups`/`credit` 页保留；`App.vue` 无 token 强制登录页；旧三值文案已全部替换。
- 数据现状：`user=4 / activity=2（存量新列 NULL）/ category 9（启用 4）/ signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；备份 `target/core-backup/casp_db-20261225-083346.sql` 与 rollback 脚本可回滚 DDL。
- 未变前置：EXT-F6-01～08（COS 凭据/真实域名/合法域名/隐私协议/真机 openDocument 等）仍为发布硬前置；TD-P0-01、TD-F6-01（已关闭）等不变。
- 无未提交冲突：本轮未 commit；工作区含此前 SEC-10/BUS-01～04 与 CORE 未提交改动。

---

## 11. 证据产物索引

- 备份：`target/core-backup/casp_db-20261225-083346.sql`（901,253 B，SHA256 `7DED606F723724039DA304FDD2FF029E5B068968E5DB04FF3BC139740EECDEDB`）
- HTTP：`target/core-http/`（`api-docs.json`、`run-core-http.out`、`T-CORE-01`～`T-CORE-13`）
- 测试/构建日志：`target/core-targeted-test.log`、`core-targeted-test2.log`、`core-full-test.log`、`core-package.log`、`core-app.log`、`core-fe-typecheck.log`、`core-fe-build-h5.log`、`core-fe-build-mp.log`
- 打包产物：`target/springboot-init-0.0.1-SNAPSHOT.jar`（134,111,954 B / SHA256 `BC43C1ED…31253`）
- 三件套：[plan](./CORE-align-12-03-40-plan.md) · [task](./CORE-align-12-03-40-task.md) · [build](./CORE-align-12-03-40-build.md)
