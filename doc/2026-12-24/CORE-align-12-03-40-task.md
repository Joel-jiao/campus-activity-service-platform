# CORE 核心功能对齐专项（含受控 DDL）· 任务清单（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **CORE 核心功能对齐专项**（批准口径以 [plan](./CORE-align-12-03-40-plan.md) 为准） |
| 主题前缀 | `CORE-align-12-03-40`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 12-20-00 |
| 入口条件 | HEAD `547934d`；后端业务接口 **65**、api-docs 65 键、全量测试 **171（170 执行 + 1 既有 skip）**；DB 活跃基线 `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；8101 空闲、MySQL 3306 存活（`mysql --login-path=casp`） |
| 出口门禁 | **G-CORE-1～10**（plan §1.2） |
| 上游交接 | [plan](./CORE-align-12-03-40-plan.md) · [核心功能对齐.md](file:///d:/Code/campus-activity-service-platform/核心功能对齐.md) |

> **批准口径锁定**（逐字沿用 plan §0 默认方案 D-0～D-15，实现不得悄悄改口径；偏差以 `DV-CORE-NN` 登记 build §9 与根 plan §2.3/§9）：
> - **D-0**：`mysqldump` 备份到 `target/core-backup/` → 执行 `sql/patch_20261224_core_align.sql` → `SHOW CREATE TABLE` 复核 → 同步 `sql/create_table.sql`（不执行）；交付 `sql/rollback_20261224_core_align.sql`（不执行）；零物理 `DELETE/TRUNCATE`；夹具 `core-` 前缀+时间戳；保留账号 `1/2/4/5` 不动；不 commit。
> - **D-1**：复用 `activity_category` 为「活动大类」字典：新增 `social_practice/club/quality_education/labor_education` 4 条启用，旧 5 条 `status=0` 停用不删。
> - **D-2**：`CreditTypeEnum` 统一 5 值 `A(A类思想品德素质)/B(B类科学文化素质)/C(C类身体心理素质)/D(D类就业创业能力)/STUDY_HOURS(学时)`；`activity.activityAttr` 与之同源；旧三值 `second_class/comprehensive/volunteer` 全拒绝（40000）。
> - **D-3**：`activity` 与 `student_credit_record` 增 `schoolYear varchar(16)`、`semester varchar(32)`；学年 `YYYY-YYYY` 相邻年、学期 `第一学期/第二学期`；grant 时快照。
> - **D-4**：`activity` 增 15 列（`activityAttr/organizerPhone/organizerStudentNo/organizerUnit/targetGrade/targetObject/isClubActivity/schoolYear/semester/studyHours/videoLink/targetGroup/notes/activityImages/applyTime`）；`applyTime` 服务端创建时间只读；本人是否完成=`sign_up.status==3` 派生；带 `*` 必填校验；`location/activityDesc/signUpStartTime/signUpEndTime/maxParticipants` 收紧为必填。
> - **D-5**：`organizerPhone` 明文展示（登录用户可见，11 位 `1[3-9]\d{9}`）；创建缺省带出登录人 `userPhone/studentNo/userCollege`，仍缺经校验拒绝。
> - **D-6**：`/activity/list/page/vo` 新增可选 `signUpState=PREVIEW|OPEN` 与 `schoolYear/semester/categoryId` 筛选，缺省保持 `status=1` 旧行为。
> - **D-7**：复用 `/activitySignUp/my/list/page/vo`：`SignUpVO` 追加 8 字段，`SignUpQueryRequest` 追加 3 筛选（按关联活动过滤，批量装配无 N+1）。
> - **D-8**：新增 `POST /studentCredit/my/comprehensive/page/vo`（按学年学期分组，A/B/C/D 求和，`totalScore=A*0.35+B*0.30+C*0.20+D*0.15` 2 位 HALF_UP，学时排除，空不补行，仅本人）。
> - **D-9**：新增 `POST /studentCredit/my/activityScore/page/vo`（仅 ABCD 记录，字段 `id/activityId/activityTitle/creditType/creditTypeText/score/schoolYear/semester`，`acquireTime DESC,id DESC`，仅本人）。
> - **D-10**：grant 以活动 `activityAttr` 为准；请求 `creditType` 可空且非空须一致否则 40000；分值 ABCD 取 `activity.credit`、STUDY_HOURS 取 `activity.studyHours`，`overrideCredit` 优先；记录写学年/学期快照；summary 固定 5 项补零。
> - **D-11**：登录强制仅前端：`App.vue` 无 token（且小程序静默登录未成功）→ 登录页；主包页加载即 `requireLogin()`；后端公开端点不收紧。
> - **D-12**：重构 `pages/activity/index.vue` 为 3 下拉 + 5 Tab + 横向表格（CSS 放大镜）；详情页展示注 3 25 字段；活动表单补新字段；管理端/学分页/format 改 5 值；`npm run gen:api` 重生成 types。
> - **D-13**：存量 2 条活动不改（新列 NULL，前端显示 `-`）；对账只统计新建行。
> - **D-14**：api-docs 65→67 键；回写根 `plan.md` v3.9.18→v3.10.0 十处 + 前端开发文档。
> - **D-15**：新增 6 测试类 + 改造既有旧值夹具；禁止 `mvn clean`；不引新依赖。

---

## 0. 实施顺序

```
T1 备份+patch/rollback SQL+执行+SHOW CREATE TABLE 复核+create_table.sql 同步
  → T2 后端枚举/实体/DTO/VO/新统计 VO
  → T3 ActivityServiceImpl 校验/查询/VO + ActivitySignUpServiceImpl my 筛选/VO
  → T4 StudentCreditServiceImpl grant/汇总/2 新统计 + Controller
  → T5 既有测试夹具适配（8 处活动夹具 + 2 处旧值）与新增 6 测试类
  → T6 定向测试 → 全量 mvn test → package -DskipTests
  → T7 dev jar 冷启动 + api-docs 67 键 + T-CORE-01..11 HTTP 取证
  → T8 前端：App.vue/守卫/核心页/详情/表单/credit-manage/credit/format/api 模块
  → T9 npm run gen:api → type-check → build:h5 → build:mp-weixin（+ H5 冒烟）
  → T10 逻辑清理 + 对账/残留 0 + 停 jar + 凭据复扫
  → T11 写 build.md、勾选本 task、回写根 plan v3.10.0 与前端开发文档、中文汇报
```

---

## 1. 可勾选任务清单

### T1 数据层：备份、受控 DDL 与定义同步

- [x] T1.1 `mysqldump --login-path=casp --single-transaction --routines --triggers casp_db > target/core-backup/casp_db-<yyyyMMdd-HHmmss>.sql`，记录字节数与 SHA256。
- [x] T1.2 新建 `sql/patch_20261224_core_align.sql`：`activity` 加 15 列 + `idx_major_term`；`student_credit_record` `MODIFY creditType`（default `A` + 新注释）+ 加 `schoolYear/semester` + `idx_user_term`；`activity_category` 新增 4 条大类并停用旧 5 条（`UPDATE status=0`，不删）。
- [x] T1.3 新建 `sql/rollback_20261224_core_align.sql`（只交付不执行）：恢复 `creditType` 旧注释/默认、删除新增列与索引、恢复旧 5 条 `status=1`、删除 4 条新大类。
- [x] T1.4 执行 patch（`mysql --login-path=casp casp_db < sql/patch_20261224_core_align.sql`），记录影响行数（4 新增 / 5 停用）。
- [x] T1.5 `SHOW CREATE TABLE activity/student_credit_record/activity_category` + `SHOW FULL COLUMNS` + `SELECT categoryCode,status` 复核并保存至 `target/core-http/T-CORE-10-*.txt`。
- [x] T1.6 同步 `sql/create_table.sql` 定义（不执行）：`activity` 15 列 + 索引、`student_credit_record` 新列/注释/索引、`activity_category` 种子改 4 大类、`user.userPhone varchar(128)` 纠偏。

### T2 后端模型层

- [x] T2.1 `CreditTypeEnum` 改 5 值（A/B/C/D/STUDY_HOURS），Javadoc 同步新口径。
- [x] T2.2 `Activity` 实体加 15 字段 Javadoc；`StudentCreditRecord` 加 `schoolYear/semester` 并更新 `creditType` Javadoc。
- [x] T2.3 `ActivityAddRequest` 加 14 个可提交字段（`applyTime` 只读不入请求）；`ActivityEditRequest` 继承；Javadoc 更新必填口径。
- [x] T2.4 `ActivityQueryRequest` 加 `schoolYear/semester/signUpState`；`SignUpQueryRequest` 加 `categoryId/schoolYear/semester`；`CreditGrantRequest`/`CreditQueryRequest` Javadoc 与可空口径更新。
- [x] T2.5 `ActivityVO` 加 15 字段 + `activityAttrText` + `completed`；`SignUpVO` 加 8 字段；`CreditVO` 加 `schoolYear/semester`；`CreditSummaryVO/CreditTypeSummaryVO/CreditExcelVO` Javadoc 改 5 值。
- [x] T2.6 新增 DTO：`ComprehensiveQueryRequest`、`ActivityScoreQueryRequest`；新增 VO：`ComprehensiveScoreVO`、`ActivityScoreVO`。

### T3 活动/报名服务层

- [x] T3.1 `ActivityServiceImpl.validateActivityFields`：新增字段必填/格式/边界校验（电话、学工号、学年相邻、学期白名单、属性枚举、学时>0 联动、视频链接、长度、时间窗必填、社团 0/1）；`activityDesc/location/signUp* / maxParticipants` 收紧必填。
- [x] T3.2 `addActivity`：`applyTime=now`；缺省带出登录人电话/学号/学院；`editActivity`：白名单更新追加 14 字段、`applyTime` 不改、受限字段含 `activityAttr/schoolYear/semester/studyHours`。
- [x] T3.3 `buildBaseQueryWrapper` 加 `schoolYear/semester` 等值筛选；`listPublicActivityVOPage` 支持 `signUpState=PREVIEW|OPEN`（非法 40000，缺省旧行为）；`buildActivityVOList`/`getActivityVO` 填 `activityAttrText`，详情按 viewer 计算 `completed`。
- [x] T3.4 `SignUpQueryRequest` 三筛选在 `/my` 生效（按关联活动子查询，含 `deleteTime IS NULL`）；`buildSignUpVOList` 批量装配 8 新字段（活动 IN + 大类 IN，无 N+1）；`completed=status==3`。

### T4 学分服务层与 Controller

- [x] T4.1 `grantCredit`：按活动 `activityAttr` 派生类型（旧值/非法 40000）；请求 `creditType` 可空且非空须一致（40000「分值类型与活动属性不一致」）；分值 ABCD=`activity.credit`、STUDY_HOURS=`activity.studyHours`，`overrideCredit` 优先；写入 `schoolYear/semester` 快照。
- [x] T4.2 `getMySummary` 5 项补零；`validateCreditQuery` 与过滤使用新枚举（旧值 40000）。
- [x] T4.3 新增 `StudentCreditRecordMapper` 统计查询（XML）：`selectComprehensiveGroups` / `countComprehensiveGroups`（`deleteTime IS NULL`、`userId` 强制、`creditType IN (A,B,C,D)`、按学年学期分组、`LIMIT`）。
- [x] T4.4 `StudentCreditServiceImpl` + `StudentCreditService` 新方法：`listMyComprehensiveScorePage`（加权 2 位 HALF_UP，空不补行）、`listMyActivityScorePage`（仅 ABCD，`acquireTime DESC,id DESC`，批量装活动标题）。
- [x] T4.5 `StudentCreditController` 新增 2 端点（登录本人）：`POST /studentCredit/my/comprehensive/page/vo`、`POST /studentCredit/my/activityScore/page/vo`。

### T5 测试：既有改造 + 新增 6 类

- [x] T5.1 既有测试夹具适配新必填字段与启用大类：`ActivitySignUpServiceTest`、`ActivitySignUpConcurrencyTest`、`ActivityCheckInServiceTest`、`ActivityFeedbackServiceTest`、`NotificationServiceTest`、`StudentCreditServiceTest`、`ActivityMapperTest`（动态取启用大类 id，避免硬编码已停用 id=1）。
- [x] T5.2 `DashboardServiceTest` 旧值 `second_class`→`A`；`NotificationServiceTest` 旧枚举→新枚举；`StudentCreditServiceTest` 按新 grant 语义改造（一个活动一个属性：多类型用例改为多活动，汇总 5 项断言，旧值 40000）。
- [x] T5.3 新增 `ActivityCoreFieldsServiceTest`（必填/格式矩阵、年份相邻、学时联动、视频链接、长度、时间窗、申请时间只读、编辑冻结）。
- [x] T5.4 新增 `ActivityListSceneTest`（PREVIEW/OPEN 口径、满员/未开始/已结束/待审/取消不命中、三筛选、非法 signUpState、缺省旧行为、VO 新字段）。
- [x] T5.5 新增 `ActivitySignUpCoreFieldsTest`（my 扩展字段、`completed`、三筛选、仅本人）。
- [x] T5.6 新增 `StudentCreditCoreTypeTest`（5 枚举、grant 派生、不一致/旧值 40000、学年学期快照、summary 5 项）。
- [x] T5.7 新增 `ComprehensiveStatisticsTest`（78.00 样例、空集、学时排除、分组/筛选/分页、仅本人）。
- [x] T5.8 新增 `ActivityScoreStatisticsTest`（仅 ABCD、学时排除、字段/筛选/分页/仅本人）。

### T6 构建与自动化测试

- [x] T6.1 `export JAVA_HOME=...` 定向跑 6 新测试类 → `target/core-targeted-test.log`（记录 Tests run）。
- [x] T6.2 全量 `./mvnw.cmd test > target/core-full-test.log 2>&1`：0 Failures/0 Errors（Skipped 仅既有 1 项），记录汇总行。
- [x] T6.3 `./mvnw.cmd package -DskipTests > target/core-package.log 2>&1`：记录 jar 大小与 SHA256。

### T7 冷启动与 HTTP 取证（`target/core-http/`）

- [x] T7.1 dev jar 冷启动（`CASP_DB_PASSWORD=<本机 env> java -jar ...`，8101，日志 `target/core-app.log`）：确认 `Started`、ERROR 0、api-docs **67 键**、分类列表仅 4 条启用。
- [x] T7.2 T-CORE-01 创建带新字段活动（admin，`core-` 前缀）→ detail 字段齐全、applyTime 服务端写入。
- [x] T7.3 T-CORE-02/03 `signUpState=PREVIEW/OPEN` + 三筛选（含满员/未开始/已结束/待审/取消对照）+ 字段与 SQL 对账。
- [x] T7.4 T-CORE-04 校验矩阵（非法枚举/缺必填/电话/学年/学期/学时联动/时间倒置/视频链接）全部 `40000` 零写入；学生建活动待审→编辑、非 owner `40310`、进行中受限字段 `40311`。
- [x] T7.5 T-CORE-05/06 学生报名→签到→grant（A=80/B=90/C=70/D=60、STUDY_HOURS=2h）记录类型/快照正确；旧值/不一致 `40000`。
- [x] T7.6 T-CORE-07 我的活动 `my/list/page/vo` + 三筛选（10 列字段、completed、仅本人）。
- [x] T7.7 T-CORE-08/09 综测统计（78.00、学时排除、空集）与活动分数统计（仅 ABCD、分页/筛选）。
- [x] T7.8 T-CORE-10 DDL 复核输出 + 备份文件；T-CORE-11 api-docs 67 键、匿名 40100、越权 40310/40101、旧公开接口匿名回归。
- [x] T7.9 独立验算：SQL 聚合复算与接口 A/B/C/D/总分逐项比对（相关子查询，避免 JOIN 扇出）。

### T8 前端改造

- [x] T8.1 `App.vue` 无 token（且小程序静默登录未成功）→ `reLaunch('/pages/login/index')`；`pages/activity/index.vue`、`activity-detail/index.vue` 及 `checkin` 加载即 `requireLogin()`。
- [x] T8.2 重构 `pages/activity/index.vue`：第一行 3 下拉（活动大类/学年/学期）+ 第二行 5 Tab + 第三行横向滚动表格（各 Tab 列齐全）+ 分页/刷新 + CSS 放大镜进详情；`onReachBottom`/`onPullDownRefresh` 对当前 Tab 生效。
- [x] T8.3 `pages/activity-detail/index.vue`：展示注 3 25 字段（含申请时间、本人是否完成活动），无值 `-`。
- [x] T8.4 `pages-admin/activity-form/index.vue`：新增 14 字段输入/选择（属性 5 项、大类、学年/学期、社团 switch、学时、视频/图片/注意事项），申请时间只读，前端校验对齐后端；锁定态覆盖新受限字段。
- [x] T8.5 `pages-admin/credit-manage/index.vue`、`pages/credit/index.vue`、`utils/format.ts`：creditType 5 值文案/选项/摘要单位。
- [x] T8.6 `api/modules/credit.ts` 新增 2 端点封装；`npm run gen:api` 重生成 `src/api/generated` 并核对 diff。

### T9 前端构建与冒烟

- [x] T9.1 `npm run type-check` EXIT=0（日志 `target/core-fe-typecheck.log`）。
- [x] T9.2 `npm run build:h5`、`npm run build:mp-weixin` EXIT=0（日志 `target/core-fe-build-*.log`）。
- [x] T9.3 H5 浏览器冒烟（dev jar）：无 token 访问启动页/详情 → 登录页；登录后 3 下拉 + 5 Tab 切换、表格列、放大镜进详情、统计展示（记录结果；夹具清理）。

### T10 清理与收尾取证

- [x] T10.1 T-CORE-12：测试活动/报名/签到/学分/评价按主键+`core-` 前缀逻辑删除；通知按 createTime 区间逻辑删除回 428；残留扫描 0；DB 回基线（`activity=2/credit=0/signup=0/checkin=0/feedback=0/user=4/notification=428`、category 活跃 4）。
- [x] T10.2 Redis 测试键清理（DB2=0）；`StopCommand` 停自建 jar；确认 8101 无 LISTENING、MySQL 3306/Redis 6379 存活。
- [x] T10.3 删除登录响应/token/含口令请求体临时文件，复扫 `loginToken`/口令字面值 0 残留；检查日志/证据无凭据。

### T11 文档回写与汇报

- [x] T11.1 写 `doc/2026-12-24/CORE-align-12-03-40-build.md`（§0 门禁对照、§1 交付物、§2 测试、§3 环境夹具、§4 T-CORE 结果、§5 独立验算、§6 一致性与对账、§7 清理、§8 合规检索、§9 偏差/风险/凭据、§10 交接、§11 证据索引）。
- [x] T11.2 勾选本 task 全部条目（`[x]`）。
- [x] T11.3 回写根 `plan.md` **v3.9.18→v3.10.0**（表头/§2.1/§2.2/§2.3/§2.4/§3/§4/§7/§8/§9 等十处）与 `doc/2026-12-18/前端开发文档.md`；grep 核对无旧计数/旧阶段表述残留。
- [x] T11.4 中文汇报：门禁表、接口 65→67、测试计数、三件套 `computer://`、DV/TD、数据与环境状态。
