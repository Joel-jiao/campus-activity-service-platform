# CORE 核心功能对齐专项（含受控 DDL）· 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **CORE 核心功能对齐专项**（依据 [核心功能对齐.md](file:///d:/Code/campus-activity-service-platform/核心功能对齐.md) v最新 12-03 修订版；总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.18 → **v3.10.0**；规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `CORE-align-12-03-40`（plan / task / build 共用，后续不换时间戳） |
| 落盘目录 | `doc/2026-12-24/`（连字符日期） |
| 编写时间 | 2026-12-24 12-03-40 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `547934d`；工作区含 SEC-10 / BUS-01～04 未提交改动（保持不动）；后端业务接口 **65 个**、api-docs 65 键、全量测试 **171（170 执行 + 1 既有 skip）**；DB 文档基线 `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；MySQL 3306 / Redis 6379 存活；8101 空闲 |
| 出口门禁 | **G-CORE-1～10**（见 §1.2） |
| 本轮交付 | **仅本 plan**。批准后写同前缀 task 并进入编码：受控 DDL（备份 + patch + rollback）+ 后端活动模型/筛选/VO/发分/统计接口扩展 + 前端 5 Tab 核心页与登录强制 + 测试/HTTP 取证/清理 + 文档回写（不 commit） |
| 上游交接 | [BUS-04 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-24/BUS-04-multinstance-10-43-31-build.md)（P1/P2 业务缺陷全关，工程/发布前置剩余）· [核心功能对齐.md](file:///d:/Code/campus-activity-service-platform/核心功能对齐.md)（本专项唯一需求源）· [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实/冲突（证据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全、DDL 授权与测试数据隔离 | 本专项需扩展 `activity` 与 `student_credit_record` 表结构（注 2 明确要求 `creditType` 注释/语义改版）；项目红线「未经评审不得改表结构」（[plan.md §8.4](file:///d:/Code/campus-activity-service-platform/plan.md#L445-L453)），SEC-10 已确立「备份→patch→rollback→SHOW CREATE TABLE 复核」范式 | **本轮 DDL 经批准 plan 视为评审通过**：① 执行前 `mysqldump` 备份 dev 库到独立目录 `target/core-backup/`；② 新增 `sql/patch_20261224_core_align.sql`（仅 `ALTER` + 字典 `INSERT` + 旧大类 `UPDATE status=0`）与 `sql/rollback_20261224_core_align.sql`，**不执行 `sql/create_table.sql`**；③ `sql/create_table.sql` 仅同步最终表结构/注释定义（不运行）；④ 零物理 `DELETE/TRUNCATE`；⑤ 测试夹具 `core` 前缀+时间戳，清理仅逻辑删除/受控 `UPDATE` 回基线；⑥ 保留账号 `id=1/2/4/5` 不动；⑦ 不 `git commit` |
| D-1 | 活动大类建模 | 现有 `activity_category` 为分类字典（讲座/文艺/体育/志愿服务/竞赛，[create_table.sql L96-108](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L96-L108)、种子 L324-330）；新需求「活动大类」为 4 项固定值（社会实践活动/社团活动/素质教育活动/劳动教育活动），且筛选下拉可走已有 `categoryId`/`/activityCategory/list` | **复用 `activity_category` 作为「活动大类」字典**（不新建表/不加列）：patch 新增 4 条（`categoryCode`：`social_practice`/`club`/`quality_education`/`labor_education`，sort 1～4，status=1）；旧 5 条置 `status=0` 停用（不删行）；活动 `categoryId` 语义收敛为「活动大类 id」；新增/编辑校验大类存在且启用；前端下拉取启用项（后端 `/activityCategory/list` 仅返回启用） |
| D-2 | 活动属性 / 活动类别与 `creditType` 统一命名 | 现 `student_credit_record.creditType` 注释为 `second_class / comprehensive / volunteer`（[create_table.sql L221](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L221)）；`CreditTypeEnum` 三值（[CreditTypeEnum.java L17-21](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/CreditTypeEnum.java#L17-L21)）；前端 `format.ts` 与 `credit-manage` 硬编码旧三值（[format.ts L112-124](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/utils/format.ts#L112-L124)、[credit-manage L91-92](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/credit-manage/index.vue#L91-L92)）；注 2 要求改为「ABCD 类综测分 + 学时」且前后端命名同改 | 统一枚举 **`CreditTypeEnum`** 五值：`A`（A类思想品德素质）、`B`（B类科学文化素质）、`C`（C类身体心理素质）、`D`（D类就业创业能力）、`STUDY_HOURS`（学时）；`activity.activityAttr` 与 `student_credit_record.creditType` 共用同一枚举值与中文名；`creditType` 列注释/default 改为新口径（default `A`）；旧三值全部拒绝（`40000`）；DB 注释、实体/DTO/VO Javadoc、前端文案映射、管理端选项、生成类型同步；存量 `credit=0` 行无需映射，另交付「旧值排查只读 SQL + 受控 UPDATE 模板」不执行 |
| D-3 | 学年 / 学期建模与取值 | 当前 `activity` 与 `student_credit_record` 均无学年/学期列；需求第一行有学年/学期下拉，综测成绩统计按学年+学期成行；活动详情表要求填写活动学年/活动学期 | `activity` 与 `student_credit_record` 均新增 `schoolYear varchar(16)`、`semester varchar(32)`；学年格式 `^\d{4}-\d{4}$` 且相邻年（如 `2026-2027`），学期白名单 `第一学期`/`第二学期`；发放学分时把活动学年/学期快照写入记录；前端学年选项 = 当前学年（2026-2027，按 9 月切年）起向前 5 年 |
| D-4 | 活动详情表 25 字段映射、必填与「申请时间 / 本人是否完成活动」口径 | 需求注 3（[核心功能对齐.md L112-125](file:///d:/Code/campus-activity-service-platform/核心功能对齐.md#L112-L125)）列 25 字段；现有 `activity` 仅 ~11 个可对应列（[Activity.java L26-147](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/Activity.java#L26-L147)）；现有表单仅 10 字段（[activity-form L11-74](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/activity-form/index.vue#L11-L74)） | 复用既有列：活动名称=`activityTitle`、活动申请开始/结束=`signUpStartTime/EndTime`、招募人数=`maxParticipants`、活动开始/结束=`startTime/endTime`、活动地点=`location`、活动介绍=`activityDesc`、发起者姓名=`organizerName`；**新增 15 列**：`activityAttr`、`organizerPhone`、`organizerStudentNo`、`organizerUnit`、`targetGrade`、`targetObject`、`isClubActivity`、`schoolYear`、`semester`、`studyHours`、`videoLink`、`targetGroup`、`notes`、`activityImages`、`applyTime`；「申请时间」= 服务端创建时写入的申请提交时间（`applyTime`，只读）；「本人是否完成活动」不入活动表，详情页对当前登录人派生（默认 `sign_up.status=3` 已签到 → 已完成，否则未完成）；带 `*` 字段新增/编辑必填校验 |
| D-5 | 发起者电话 / 学工号 / 发起单位的来源与隐私 | 需求要求发起者电话（发布活动者电话）、学工号、发起单位为活动字段；系统 `user.userPhone` 已由 SEC-10 加密落库（[User.java L93-98](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java#L93-L98)），`studentNo/userName/userCollege` 在 user 表 | 活动表明文存储 `organizerPhone`（公开展示字段，仅登录用户可见；校验 11 位手机号 `1[3-9]\d{9}`；日志/证据脱敏）；创建时若请求未填，默认带出登录人 `user.userPhone`/`studentNo`/`userCollege`；`organizerStudentNo` 必填、`organizerPhone` 必填、`organizerUnit` 可空；编辑仅发起人/管理员可按既有冻结规则修改 |
| D-6 | 「活动预告 / 可参加活动」口径与查询入口 | 现 `/activity/list/page/vo` 强制 `status=1`，仅支持 keyword/categoryId/startTime 范围/排序（[ActivityServiceImpl L357-368](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L357-L368)、L408-427），无报名窗口/余位筛选 | 同一端点新增可选入参 `signUpState`：`PREVIEW` = `status=1` 且 `signUpStartTime > NOW()`；`OPEN` = `status=1` 且 `(signUpStartTime IS NULL OR signUpStartTime <= NOW())` 且 `(signUpEndTime IS NULL OR signUpEndTime >= NOW())` 且 `(maxParticipants=0 OR currentParticipants<maxParticipants)`；**缺省不传保持现状**（兼容 F5 匿名矩阵与 65 端点契约）；同时支持 `schoolYear`/`semester`/`categoryId`（活动大类）筛选；两 Tab 均已报名仍展示并保留 `registered` 标记，不额外排除 |
| D-7 | 「我的活动」数据源、筛选与完成状态 | 现 `SignUpVO` 仅冗余活动标题/状态/起止/地点（[SignUpVO.java L99-122](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/SignUpVO.java#L99-L122)）；`SignUpQueryRequest` 仅 activityId/status/keyword（[SignUpQueryRequest.java L20-37](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/signup/SignUpQueryRequest.java#L20-L37)）；前端「我的报名」仅有报名时间/活动时间/地点（[my-signups/index.vue L5-26](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/my-signups/index.vue#L5-L26)） | 复用 `POST /activitySignUp/my/list/page/vo`（不改路径/鉴权/分页上限）：`SignUpVO` 追加 `organizerUnit`、`activityMajorName`（大类名）、`activityAttr`、`activityAttrText`、`credit`、`studyHours`、`organizerPhone`、`completed`（Boolean，`status==3`）；`SignUpQueryRequest` 追加 `categoryId`、`schoolYear`、`semester`（按活动过滤，`/my` 生效）；前端「我的活动」Tab 展示 10 列：活动名称/发起单位/活动开始时间/活动结束时间/活动大类/活动类别/积分/学时/完成状态/联系电话/操作 |
| D-8 | 综测成绩统计接口与计算口径 | 当前无任何学年/学期统计端点；`getMySummary` 固定旧三类型补零（[CreditSummaryVO.java L12-37](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CreditSummaryVO.java#L12-L37)）；需求注：按比例 ABCD 乘权求和总分 | 新增 `POST /studentCredit/my/comprehensive/page/vo`（登录本人，`Page<ComprehensiveScoreVO>`）：请求 `{schoolYear?, semester?, current, pageSize}`（pageSize≤20）；按 `(schoolYear, semester)` 分组；`scoreA/B/C/D` = 该组 `creditType=A/B/C/D` 的 `credit` 求和（无记录=0），`STUDY_HOURS` 不计入；`totalScore = A×0.35 + B×0.30 + C×0.20 + D×0.15`，`BigDecimal` 2 位小数 `HALF_UP`；无记录不补行（返回空分页）；数据源 `student_credit_record`（强制 `userId=本人`、`deleteTime IS NULL`） |
| D-9 | 活动分数统计接口 | 现无活动维度分数页；`/studentCredit/my/list/page/vo` 返回全部类型记录，含学时与旧三类型（[CreditQueryRequest.java L37-40](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/credit/CreditQueryRequest.java#L37-L40)） | 新增 `POST /studentCredit/my/activityScore/page/vo`（登录本人，`Page<ActivityScoreVO>`）：请求 `{schoolYear?, semester?, current, pageSize}`；仅返回 `creditType IN (A,B,C,D)` 的本人记录，字段 `id/activityId/activityTitle/creditType/creditTypeText/score/schoolYear/semester`；按 `acquireTime DESC, id DESC`；学时记录不在本表 |
| D-10 | 发分逻辑与活动属性对齐、汇总调整 | `CreditGrantRequest.creditType` 必填且限旧三值（[CreditGrantRequest.java L24-28](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/credit/CreditGrantRequest.java#L24-L28)、[StudentCreditServiceImpl L129-132](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/StudentCreditServiceImpl.java#L129-L132)）；活动 `credit` 单值（[Activity.java L103-106](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/Activity.java#L103-L106)） | `grantCredit` 以活动 `activityAttr` 为准：请求 `creditType` 可空，非空必须与活动一致（否则 `40000`「分值类型与活动属性不一致」）；发放分值 = `overrideCredit` 优先，否则 `activityAttr∈ABCD` 取 `activity.credit`、`STUDY_HOURS` 取 `activity.studyHours`；记录写入活动 `schoolYear/semester` 快照；`getMySummary` 的 `typeList` 固定 5 项（A/B/C/D/STUDY_HOURS）补零；管理端 `credit-manage` 类型选项与导出列同步新枚举 |
| D-11 | 「必须登录才可进入系统」实现层 | 前端仅部分页调用 `requireLogin`：启动页 `pages/activity/index.vue` 为匿名页（[activity/index.vue L82-85](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/activity/index.vue#L82-L85)）、详情页仅操作时校验（[activity-detail L166/181/216/223](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/activity-detail/index.vue#L166)）、`App.vue` 仅恢复登录态不强制跳页（[App.vue L8-41](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/App.vue#L8-L41)）；后端 `/activity/list/page/vo`、`/activity/get/vo`、`/activityCategory/list` 允许匿名 | **前端强制**：`App.vue` 启动时无 token（且小程序静默登录未成功）→ `reLaunch('/pages/login/index')`；启动页 `activity/index`、`activity-detail` 及所有主包页加载即 `requireLogin()`；登录成功回跳核心页；**后端既有公开端点不收紧**（保持 F5 匿名矩阵与 65 端点契约；新增/修改端点均要求登录）；可选 B（后端公开接口改登录）不采纳，登记技术债说明 |
| D-12 | 前端核心页结构与图标呈现 | 现 `pages/activity/index.vue` 为筛选+卡片流（[activity/index.vue L3-34](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/activity/index.vue#L3-L34)），无 5 Tab；`pages.json` tabBar 4 项（[pages.json L156-178](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages.json#L156-L178)）；无 `.ico` 放大镜资源 | 重构 `pages/activity/index.vue` 为「第一行 3 下拉（活动大类/学年/学期）+ 第二行 5 Tab（活动预告/可参加活动/我的活动/综测成绩统计/活动分数统计）+ 第三行 横向滚动表格 + 分页加载」；保留现 tabBar 4 项、`my-signups`、`credit` 等既有页面不删除（避免破坏既有回归）；操作列用字符/CSS 放大镜按钮（不新增二进制 `.ico`，后续提供资源可替换），点击进入详情页；表格采用 `scroll-view` 横向滚动 + 固定列宽（H5/微信小程序双端通用） |
| D-13 | 存量数据与基线处置 | 当前基线 `activity=2 / category=5 / credit=0 / signup=0`；`create_table.sql` 与 SEC-10 DB 已有漂移（`userPhone varchar(20)` vs patch `varchar(128)`）；本轮只读核对未能连库（shell 未注入 `CASP_DB_PASSWORD`） | patch 仅：新增 `activity` 15 列（可空/默认，兼容存量 2 行）、`student_credit_record` 2 列 + 修改 `creditType` 注释/default、新增 4 条活动大类、旧 5 条大类 `status=0`；**不修改既有 2 条活动/1 条种子用户/保留账号**；`create_table.sql` 仅同步定义（含 `userPhone varchar(128)` 一并纠偏，不执行）；build 首步 `SHOW CREATE TABLE` 双核对；测试数据用 `core` 前缀+时间戳，清理后活跃行回基线（activity=2、credit=0、signup=0、checkin=0、feedback=0、notification=428，category 活跃=4+旧 5 停用） |
| D-14 | 前端生成物与文档回写 | F1 建立 `npm run gen:api`（Swagger 2.0 → models，生成物 `src/api/generated`）；接口数 65、api-docs 65 键；根 plan v3.9.18 | 后端改动完成后冷启动 jar → `npm run gen:api` 重生成 models（数量以实测为准）+ 更新 `src/api/modules`（新增 2 端点）与 `format.ts`/页面；**api-docs 65→67 键**；回写根 `plan.md`（v3.9.18→**v3.10.0**：表头/§2.1/§2.2/§2.3/§2.4/§3/§4/§7/§8/§9/§10/§11/§12）、[前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md)（接口表/枚举/页面口径/§5.1）、README（如涉及字典/部署说明）；不新增 `ErrorCode`（复用 40000/40100/40400） |
| D-15 | 测试、取证与范围边界 | 既有全量 171（170+1 skip）；`StudentCreditServiceTest`/`DashboardServiceTest` 含旧 `creditType` 夹具（需同步改新枚举）；禁止 `mvn clean` 以免清掉 `target/` 证据 | 新增 6 个测试类（详见 §5）；改造既有 2 个测试夹具；定向 → 全量 `mvn test` → `package -DskipTests` → dev jar 冷启动 + api-docs 67 键 + `target/core-http/` T-CORE-01..xx 取证 → SQL 对账/逻辑清理 → 停 jar/凭据复扫 → build 文档与根 plan 回写；前端 `type-check`/`build:h5`/`build:mp-weixin` + 浏览器/H5 冒烟（登录强制/5 Tab/筛选/详情/统计）；**不做**：App 端、真实 COS/微信外部联调、删除既有页面/端点、引入新依赖（Pinia/校验框架等） |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. **功能对齐**：按《核心功能对齐.md》落地「强制登录 + 第一行三下拉 + 第二行五 Tab + 第三行各 Tab 列 + 注 3 活动详情表 25 字段」。
2. **数据模型对齐**：扩展 `activity` 与 `student_credit_record`（含 `creditType` 语义改版为 ABCD 综测分 + 学时），受控 DDL 先行、备份/回滚齐备。
3. **前后端与生成链路对齐**：后端枚举/DTO/VO/统计接口 → `gen:api` 重生成 → 前端页面/守卫/表单/详情/管理端类型选项。
4. **可验证**：每条需求对应可测门禁与 HTTP/SQL/单测证据，双端构建通过。

### 1.2 G-CORE 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-CORE-1 | 登录强制：无 token 打开启动页/详情页/任一主包页 → 跳转登录页；登录后进入；后端需登录端点匿名 `40100` 保持 | 前端守卫代码 + H5 浏览器冒烟记录 + 既有匿名负控回归 |
| G-CORE-2 | 第一行 3 下拉（活动大类/学年/学期）+ 第二行 5 Tab 全部渲染并可切换；三下拉联动刷新当前 Tab | 页面代码 diff + 双端构建日志 + H5 冒烟截图/记录 |
| G-CORE-3 | 活动预告：8 列齐全（活动名称/发起单位/申请开始/申请结束/活动类别 ABCD 完整名/招募人数/联系电话/放大镜操作）+ `signUpState=PREVIEW` 口径正确 + 放大镜进详情 | `T-CORE-01/02` HTTP + SQL 对账 + 单测 |
| G-CORE-4 | 可参加活动：9 列齐全（含活动大类）+ `signUpState=OPEN`（窗口内且有余位）口径正确，满员/未开始/已结束/取消/待审均不命中 | `T-CORE-03/04` HTTP + SQL 对账 + 单测 |
| G-CORE-5 | 我的活动：10 列齐全（含发起单位/活动大类/活动类别/积分学时/完成状态/联系电话/操作）+ 三下拉筛选生效 + 仅本人数据 | `T-CORE-05/06` HTTP + 单测 |
| G-CORE-6 | 综测成绩统计：按学年学期分组，A/B/C/D 汇总与加权总分正确（含 80/90/70/60→78.00、空集、学时排除、权重 35/30/20/15） | 单测 + `T-CORE-07` HTTP + 独立手算验算 |
| G-CORE-7 | 活动分数统计：仅 ABCD 记录（学时排除），列=活动名称/分数类别/分数，分页与筛选正确，仅本人 | 单测 + `T-CORE-08` HTTP |
| G-CORE-8 | `creditType` 命名口径统一：DB 注释/default、`CreditTypeEnum` 5 值、实体/DTO/VO、前端 `creditTypeText`/管理端选项/生成类型全部切换；旧值 `second_class/comprehensive/volunteer` 在查询/发分返回 `40000`；grant 派生与不一致校验 | 代码 diff + 单测 + `T-CORE-09` HTTP + `SHOW FULL COLUMNS` |
| G-CORE-9 | 活动详情表 25 字段：新增/编辑必填与格式校验矩阵、详情返回/展示齐全、「申请时间」服务端写入、「本人是否完成活动」按登录人派生；`activity`/`student_credit_record` DDL 经备份→patch→`SHOW CREATE TABLE` 复核，rollback 脚本齐备 | 单测 + `T-CORE-10/11` HTTP + `target/core-backup/` + SHOW CREATE TABLE 输出 |
| G-CORE-10 | 工程收口：全量 `mvn test` 0 Fail/0 Err（Skipped 仅既有 1 项）、`package` 成功、jar 冷启动 `Started`、api-docs **65→67 键**、`type-check` + `build:h5` + `build:mp-weixin` EXIT=0；夹具逻辑清理残留 0、DB 回基线、Redis DB2=0、8101 释放、MySQL/Redis 存活、证据无凭据；三件套 + 根 plan v3.10.0 + 前端开发文档回写；未 commit | surefire/package/前端构建日志 + 对账 SQL + 清理/进程/凭据复扫输出 + 文档链接 |

### 1.3 明确不在本轮范围

- 不做 App 端、不新增第三方依赖（不引 Pinia/validation/ShedLock 等）、不改 `pom.xml`、不改既有公开端点鉴权语义、不改 `agent.md`/受保护历史文档。
- 不删除既有 `my-signups`/`credit`/`pages-admin` 页面与旧接口；旧三类型存量数据不做破坏性映射（当前 `credit=0`，仅交付排查/迁移模板不执行）。
- 不修复“建议 B”（后端公开活动接口强制登录），不处理发布前置外部项（EXT-F6-01～08）与 P1/P2 业务缺陷（已全关）。
- 不执行 `sql/create_table.sql`、不执行任何物理 `DELETE/TRUNCATE`、不执行回滚脚本（仅交付）、不 `git commit`。

---

## 2. 现状核对结论（2026-12-24 12:00～12:03 只读实测）

### 2.1 需求满足度总览（结论：**当前项目基本不满足**）

| # | 需求（核心功能对齐.md） | 当前实现事实 | 判定 |
| --- | --- | --- | --- |
| 1 | 必须登录才可进入系统（L110） | 有 token 登录/守卫基础设施（`utils/auth.ts`、`stores/user.ts`），但启动页 `activity/index` 匿名可看、详情页仅操作时校验、`App.vue` 不强制跳登录；后端公开接口允许匿名 | **部分满足（未强制）** |
| 2 | 第一行：活动大类/学年/学期 下拉（L2-18） | 活动页仅有标题关键字 + 旧分类（讲座/文艺/体育/志愿服务/竞赛）+ 状态 picker（[activity/index.vue L3-11](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/activity/index.vue#L3-L11)）；`activity` 无学年/学期/ABCD 字段；无 4 类活动大类字典 | **不满足** |
| 3 | 第二行：活动预告/可参加活动/我的活动/综测成绩统计/活动分数统计 5 Tab（L20-23、41、61、83、100） | 无分段 Tab；现为 tabBar 4 项（活动/我的报名/通知/我的，[pages.json L156-178](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages.json#L156-L178)）+ 活动卡片流 + 我的报名 + 学分页 | **不满足** |
| 4 | 活动预告列：活动名称/发起单位/申请开始/申请结束/活动类别（ABCD 名）/招募人数/联系电话/操作放大镜（L23-40） | 列表 VO 有标题/分类/时间/地点/名额/学分；缺发起单位、ABCD 活动类别、联系电话；无放大镜列（整卡点击）；无「预告」时间口径筛选（`listPublicActivityVOPage` 仅 `status=1`，[ActivityServiceImpl L357-368](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L357-L368)） | **不满足** |
| 5 | 可参加活动列（9 列，含活动大类）（L42-60） | 同上，且无「可参加（报名窗口内+有余位）」筛选 | **不满足** |
| 6 | 我的活动列：活动名称/发起单位/活动开始/结束/活动大类/活动类别/积分学时/完成状态/联系电话/操作（L62-82） | 我的报名 VO 仅冗余活动标题/状态/起止/地点（[SignUpVO L99-122](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/SignUpVO.java#L99-L122)），页面仅展示报名时间/活动时间/地点/状态（[my-signups L5-26](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/my-signups/index.vue#L5-L26)）；无完成状态/积分学时/大类/类别/联系电话/发起单位 | **不满足** |
| 7 | 综测成绩统计：学年/学期/A(35%)/B(30%)/C(20%)/D(15%)/加权总分（L84-98） | 无该接口/页面/字段；现有 `getMySummary` 仅按旧三类型（第二课堂/综测/志愿时长）汇总（[CreditSummaryVO L12-37](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CreditSummaryVO.java#L12-L37)） | **不满足** |
| 8 | 活动分数统计：活动名称/分数类别（ABCD 名）/分数（L100-106） | 无该接口/页面；`credit` 页为「学分总览+明细」，类型为旧三值（[credit/index.vue L3-25](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/credit/index.vue#L3-L25)） | **不满足** |
| 9 | 注 2：`student_credit_record.creditType` 注释/枚举改为 ABCD 类综测分 + 学时，前后端同改（L111） | DB 注释 `second_class/comprehensive/volunteer`（[create_table.sql L221](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L221)）、`CreditTypeEnum` 三值（[L17-21](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/CreditTypeEnum.java#L17-L21)）、`StudentCreditRecord`/`CreditVO`/`CreditGrantRequest`/`CreditQueryRequest`/`CreditTypeSummaryVO` 与前端 `format.ts`/`credit-manage` 全为旧三值 | **不满足** |
| 10 | 注 3：活动详情表 25 字段（L112-125） | `activity` 仅可对应 ~10 个既有列（标题/描述/分类/封面/地点/发起人/人数/报名与活动时间/学分/报名审核，[Activity.java L26-147](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/Activity.java#L26-L147)）；缺活动属性、发起者电话/学工号/单位、面向年级/对象/群体、是否社团活动、学年/学期、学时、视频链接、注意事项、活动图片、申请时间、本人是否完成活动；表单仅 10 字段（[activity-form L11-74](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/activity-form/index.vue#L11-L74)） | **不满足** |

**结论**：10 项核心需求中 **0 项完全满足、1 项部分满足（登录强制）、9 项不满足**；需立项 CORE 专项一次补齐（含受控 DDL、后端契约扩展、前端重构、测试取证）。

### 2.2 仓库/基线事实

- 分支 `feature/p0-baseline` HEAD `547934d`；工作区 36 项未提交改动（SEC-10/BUS-01～04），本轮保持不动、不 commit。
- 后端 65 业务接口、api-docs 65 键、全量测试 171（170+1 skip）、jar 134,087,481 B（BUS-04）。
- `sql/`：`create_table.sql`（含 9 表定义与种子）、`patch_20261224_user_phone_encrypt.sql`、`rollback_20261224_user_phone_encrypt.sql`、`bus04_unique_key_cleanup.sql`。
- 只读连库未成功（当前 shell 未注入 `CASP_DB_PASSWORD`）；DB 基线以 [BUS-04 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-24/BUS-04-multinstance-10-43-31-build.md) 实测为准，build 阶段第一步必须 `SHOW CREATE TABLE`/`SHOW INDEX`/基线 COUNT 复核。
- 受旧 `creditType` 影响的既有测试：`src/test/java/com/yupi/springbootinit/service/StudentCreditServiceTest.java`、`DashboardServiceTest.java`（含旧三值夹具，需同步改新枚举）。

### 2.3 既有可复用资产

- 后端：`ActivityServiceImpl`（白名单/version CAS/查询包装器/批量 VO 装配，[L408-427](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L408-L427)）、`ActivitySignUpServiceImpl`（my 分页与批量活动装配）、`StudentCreditServiceImpl`（grant 三层幂等 + 行锁 + 汇总补零）、`CreditTypeEnum`、`PageRequest`/`ThrowUtils`/`ErrorCode` 规范。
- 前端：`usePagedList`、`format.ts`、`casp-theme.scss`（响应式壳层/表格可扩展样式）、`utils/auth.ts` 守卫、`api/http.ts`、`scripts/gen-api.mjs`。
- 规程资产：`casp-stage-workflow`、SEC-10 DDL 备份/补丁/回滚范式、BUS HTTP 取证范式。

---

## 3. 技术方案

### 3.1 数据模型与受控 DDL

**`activity` 新增 15 列（全部可空/默认以兼容存量 2 行；应用层必填校验）**：

| 列名 | 类型/默认 | 对应需求字段 | 校验口径 |
| --- | --- | --- | --- |
| `activityAttr` | `varchar(32) DEFAULT NULL` | 活动属性/活动类别 | 必填，命中 `CreditTypeEnum`（A/B/C/D/STUDY_HOURS） |
| `organizerPhone` | `varchar(20) DEFAULT NULL` | 发起者电话 | 必填，`1[3-9]\d{9}` |
| `organizerStudentNo` | `varchar(32) DEFAULT NULL` | 发起者学工号 | 必填，≤32，拒绝控制字符 |
| `organizerUnit` | `varchar(64) DEFAULT NULL` | 发起单位 | 可空，≤64 |
| `targetGrade` | `varchar(64) DEFAULT NULL` | 面向年级 | 必填，≤64 |
| `targetObject` | `varchar(64) DEFAULT NULL` | 面向对象 | 必填，≤64 |
| `isClubActivity` | `tinyint NOT NULL DEFAULT '0'` | 是否为社团活动 | 必填 0/1 |
| `schoolYear` | `varchar(16) DEFAULT NULL` | 活动学年 | 必填，`^\d{4}-\d{4}$` 且相邻年 |
| `semester` | `varchar(32) DEFAULT NULL` | 活动学期 | 必填，`第一学期`/`第二学期` |
| `studyHours` | `decimal(5,2) NOT NULL DEFAULT '0.00'` | 学时 | 必填 ≥0 且 ≤99.99、≤2 位小数；`activityAttr=STUDY_HOURS` 时须 >0 |
| `videoLink` | `varchar(512) DEFAULT NULL` | 视频链接 | 可空，`http://`/`https://` 开头，≤512 |
| `targetGroup` | `varchar(64) DEFAULT NULL` | 面向群体 | 必填，≤64 |
| `notes` | `varchar(1024) DEFAULT NULL` | 注意事项 | 可空，≤1024 |
| `activityImages` | `varchar(1024) DEFAULT NULL` | 活动图片 | 可空，逗号分隔 URL ≤1024 |
| `applyTime` | `datetime DEFAULT NULL` | 申请时间 | 服务端创建时写入 `NOW()`，编辑不可改 |

索引：`KEY idx_major_term (categoryId, schoolYear, semester, status)`（列表筛选组合索引）；`activity.categoryId` 语义=活动大类字典 id（D-1）。

**`student_credit_record` 调整**：

- `creditType`：`MODIFY COLUMN creditType varchar(32) NOT NULL DEFAULT 'A' COMMENT '分值类型：A-A类思想品德素质 / B-B类科学文化素质 / C-C类身体心理素质 / D-D类就业创业能力 / STUDY_HOURS-学时'`。
- 新增 `schoolYear varchar(16) DEFAULT NULL`、`semester varchar(32) DEFAULT NULL`（发放时从活动快照写入）。
- 新增 `KEY idx_user_term (userId, schoolYear, semester)`；既有唯一键 `(userId, activityId, creditType, deleteTime)` 不动（一个活动仅一个属性，天然不撞）。

**活动大类字典（复用 `activity_category`）**：patch 内 `INSERT` 4 行（`social_practice` 社会实践活动 / `club` 社团活动 / `quality_education` 素质教育活动 / `labor_education` 劳动教育活动，sort 1～4，status 1）；`UPDATE activity_category SET status=0 WHERE categoryCode IN ('lecture','art','sports','volunteer','competition')`（旧 5 条停用，不删）。`/activityCategory/list` 仅返回启用项（现有实现已过滤启用，build 核对）。

**DDL 执行顺序（build 阶段）**：`mysqldump` 全库备份 → `sql/patch_20261224_core_align.sql` 执行（逐条） → `SHOW CREATE TABLE activity/student_credit_record/activity_category` 复核 → `sql/create_table.sql` 同步定义（不执行）→ 交付 `sql/rollback_20261224_core_align.sql`（先校验新列无业务数据/恢复旧注释与默认，再 `DROP COLUMN` 新列与索引；不执行）。

### 3.2 后端接口与字段扩展（65 → 67 端点）

| # | 方法/路径 | 变更 | 请求/响应 | 鉴权/错误码 |
| --- | --- | --- | --- | --- |
| 1 | `POST /activity/add`、`/activity/edit` | 扩展 `ActivityAddRequest`/`ActivityEditRequest` 15 字段；编辑沿用状态冻结（进行中/已结束/已取消禁改新增受限字段） | 新字段校验见 §3.1；`organizerName` 仍服务端快照（空则 `userName/userAccount`）；`applyTime` 仅创建写入 | 登录（现有）；违规 `40000`，非 owner `40310`，状态 `40311` |
| 2 | `GET /activity/get/vo`、`POST /activity/list/page/vo`、`/activity/my/list/page/vo`、`/admin/list/page` | `ActivityVO` 追加 `activityAttr/activityAttrText/organizerPhone/organizerStudentNo/organizerUnit/targetGrade/targetObject/isClubActivity/schoolYear/semester/studyHours/videoLink/targetGroup/notes/activityImages/applyTime/completed`（`completed` 仅详情按 viewer 计算，列表可空/不填）；`ActivityQueryRequest` 追加 `schoolYear/semester/signUpState`（`categoryId` 语义=活动大类） | `signUpState=PREVIEW/OPEN` 口径见 D-6；非法枚举值 `40000`；缺省保持旧行为 | 现有鉴权不变（公开/我的/管理员） |
| 3 | `POST /activitySignUp/my/list/page/vo` | `SignUpVO` 追加 `organizerUnit/activityMajorName/activityAttr/activityAttrText/credit/studyHours/organizerPhone/completed`；`SignUpQueryRequest` 追加 `categoryId/schoolYear/semester`（`/my` 按关联活动过滤） | `completed = status==3`；批量装配（活动 IN 查询 + 大类 IN 查询，禁止 N+1） | 登录本人（现有）；pageSize≤20 |
| 4 | `POST /studentCredit/grant` | `CreditGrantRequest.creditType` 可空；非空须等于活动 `activityAttr`（否则 `40000`「分值类型与活动属性不一致」）；分值按 D-10；记录写 `schoolYear/semester` | 其余幂等/行锁/候选 `status=3`/通知不变 | 发起人/管理员（现有 40310） |
| 5 | `GET /studentCredit/my/summary` | `typeList` 固定 5 项（A/B/C/D/STUDY_HOURS）补零；`totalCredit` 注释单位提示更新 | VO 结构不变 | 登录本人 |
| 6 | **新增** `POST /studentCredit/my/comprehensive/page/vo` | 综测成绩统计 | 请求 `ComprehensiveQueryRequest{schoolYear?, semester?, current, pageSize}`；响应 `Page<ComprehensiveScoreVO>{schoolYear, semester, scoreA, scoreB, scoreC, scoreD, totalScore}` | 登录本人；pageSize≤20；非法分页 `40000` |
| 7 | **新增** `POST /studentCredit/my/activityScore/page/vo` | 活动分数统计 | 请求 `ActivityScoreQueryRequest{schoolYear?, semester?, current, pageSize}`；响应 `Page<ActivityScoreVO>{id, activityId, activityTitle, creditType, creditTypeText, score, schoolYear, semester}` | 登录本人；仅 ABCD；非法分页 `40000` |

> 既有 `CreditQueryRequest.creditType` 过滤改为新枚举校验（旧值 `40000`）；`CreditVO`/`CreditTypeSummaryVO`/`CreditExcelVO` Javadoc 与 `creditTypeText` 改为新 5 值（`CreditExcelVO` 列名可保留）。

### 3.3 算法口径

- **加权综测成绩**：`totalScore = scoreA × 0.35 + scoreB × 0.30 + scoreC × 0.20 + scoreD × 0.15`，各分项与总分 `setScale(2, HALF_UP)`；空组按 0 计；`STUDY_HOURS` 不入分项。独立验算样例：A=80.00,B=90.00,C=70.00,D=60.00 → 28.00+27.00+14.00+9.00 = **78.00**；A=100,B=0,C=0,D=0 → **35.00**；全 0 → **0.00**。
- **活动预告/可参加**（SQL 条件见 D-6）：`PREVIEW` 仅 `signUpStartTime > NOW()`；`OPEN` 同时满足已到/未过窗口与名额未满（`maxParticipants=0` 视为不限）；两查询均强制 `status=1` 且忽略入参 `status/organizerId`。
- **完成状态**：`activity_sign_up.status = 3（已签到）` → 已完成，其余（0/1/2/4/5）→ 未完成。
- **时间口径**：统一 JVM 时区（`Asia/Shanghai`，`SET TIME_ZONE='+08:00'` 既有）；列表时间沿用 Jackson `Date`→字符串。

### 3.4 前端改造面

| 文件 | 改动 |
| --- | --- |
| `caspUniapp/src/App.vue` | onLaunch 无 token 且小程序静默登录未成功 → `uni.reLaunch({url:'/pages/login/index'})`；已有 token 恢复逻辑保留 |
| `caspUniapp/src/pages/activity/index.vue` | 重构为核心页：① 第一行 3 个 `picker`（活动大类来自 `listCategory()` 启用项；学年 2026-2027 起前 5 年；学期第一/第二学期）；② 第二行 5 个 Tab；③ 第三行各 Tab 表格（`scroll-view` 横向滚动，列见需求）+ 分页（`usePagedList` 或翻页按钮）；操作列放大镜 → `/pages/activity-detail/index?id=`；页面 `onLoad`/`onShow` 调 `requireLogin()`；Tab 数据：活动预告/可参加→`listPublicActivityVOByPage`（`signUpState` + 三筛选）；我的活动→`listMySignUpVOByPage`；综测成绩统计→新接口；活动分数统计→新接口 |
| `caspUniapp/src/pages/activity-detail/index.vue` | 页级 `requireLogin()`；展示注 3 全部 25 字段（含申请时间、本人是否完成活动、视频链接、注意事项、活动图片等），无值显示 `-` |
| `caspUniapp/src/pages-admin/activity-form/index.vue` | 新增 15 字段输入/选择（活动属性 picker 5 项、活动大类 picker、学年/学期 picker、是否社团活动 switch、学时/学分联动展示），前端预校验与后端一致；编辑态 `applyTime` 只读 |
| `caspUniapp/src/pages-admin/credit-manage/index.vue`、`pages/credit/index.vue`、`utils/format.ts` | `creditType` 5 值文案（A类思想品德素质/B类科学文化素质/C类身体心理素质/D类就业创业能力/学时）与发放/筛选选项；学分页汇总适配 5 类型 |
| `caspUniapp/src/api/modules/*`、`src/api/generated/*` | `npm run gen:api` 重生 models；`credit.ts` 新增 2 端点封装；`types.ts` 如涉及 |
| `pages.json` | 按需注册新页（默认不新增页面，复用 `pages/activity/index`；若拆分表格组件放 `components/`） |

> 前端不新增依赖、不改 `api/http.ts` 鉴权主链路；表格在 H5/微信小程序均用 `scroll-view` 横滚，避免 `table` 标签跨端差异。

### 3.5 注 3 活动详情表字段映射（25 项）

| 需求字段 | 存储/来源 | 备注 |
| --- | --- | --- |
| 活动名称 * | `activity.activityTitle` | 必填 ≤256 |
| 活动属性 *（ABCD/学时） | `activity.activityAttr` | 5 选 1，存值+中文名 `activityAttrText` |
| 发起者电话 * | `activity.organizerPhone` | 11 位手机号，默认带出登录人电话 |
| 发起者学工号 * | `activity.organizerStudentNo` | ≤32，默认带出登录人学号，缺失须手填 |
| 发起者姓名 | `activity.organizerName` | 服务端快照，空则 `userName/userAccount` |
| 发起单位 | `activity.organizerUnit` | 可空 ≤64，默认带出 `userCollege` |
| 面向年级 * | `activity.targetGrade` | 必填 ≤64 |
| 面向对象 * | `activity.targetObject` | 必填 ≤64 |
| 是否为社团活动 * | `activity.isClubActivity` | 0/1 必填 |
| 活动申请开始时间 * | `activity.signUpStartTime` | 必填，须早于申请结束 |
| 活动申请结束时间 * | `activity.signUpEndTime` | 必填 |
| 招募人数 * | `activity.maxParticipants` | 必填 ≥0（0 不限） |
| 活动开始时间 * | `activity.startTime` | 必填 |
| 活动结束时间 * | `activity.endTime` | 必填，晚于开始 |
| 活动学年 * | `activity.schoolYear` | `YYYY-YYYY` |
| 活动学期 * | `activity.semester` | 第一学期/第二学期 |
| 学时 * | `activity.studyHours` | 必填 ≥0；属性=学时 >0 |
| 视频链接 | `activity.videoLink` | 可空 URL |
| 面向群体 * | `activity.targetGroup` | 必填 ≤64 |
| 活动地点 * | `activity.location` | 必填（由可选收紧）≤256 |
| 活动介绍 * | `activity.activityDesc` | 必填（由可选收紧）≤5000 |
| 注意事项 | `activity.notes` | 可空 ≤1024 |
| 活动图片 | `activity.activityImages` | 可空，逗号分隔 URL（`coverImage` 保留作封面） |
| 申请时间 * | `activity.applyTime` | 服务端创建时间，只读 |
| 本人是否完成活动 * | 派生 `completed` | 详情按当前登录人：`sign_up.status=3` → 已完成 |

---

## 4. 数据、一致性与清理方案

- DDL：备份（`mysqldump` → `target/core-backup/`）→ patch → `SHOW CREATE TABLE` 复核 → create_table.sql 同步定义（不执行）；rollback 脚本只交付不执行。
- 字典数据：新增 4 条大类 + 旧 5 条 `UPDATE status=0`，影响行数预期 4 / 5，执行后 `SELECT categoryCode,status FROM activity_category` 复核；无物理删除。
- 业务写：
  - 测试夹具活动统一标题前缀 `core-` + 时间戳，创建/编辑走接口；学年 `2026-2027`、学期按场景。
  - 报名/签到/发分/评价/通知测试数据清理：通知按 `createTime` 区间逻辑删除回 428；活动/报名/签到/学分/评价按主键+前缀 `UPDATE ... SET deleteTime=NOW()`（先同条件 SELECT 计数）；残留扫描 SQL 期望 0；物理行保留。
- 对账 SQL（示例）：
  - 活动新列非空/枚举/学年格式：`SELECT COUNT(*) FROM activity WHERE deleteTime IS NULL AND (activityAttr IS NULL OR activityAttr NOT IN (...))` 期望 0（存量 2 行旧活动为 NULL 需在 build 登记为基线豁免或 patch 回填默认——见下）。
  - **存量 2 条旧活动**：新列 NULL；为避免对账歧义，patch 对这 2 行做基线回填（`UPDATE activity SET activityAttr='A', isClubActivity=0, schoolYear='2025-2026', semester='第二学期', ... WHERE deleteTime IS NULL AND activityAttr IS NULL`）？**默认不修改存量业务行**，对账 SQL 仅统计 `applyTime >= 本次执行时间` 的新建行；旧行前端显示 `-`；如用户希望补全存量数据可在审批时改为回填（D-13 可改项）。
  - 综测统计：按 `SELECT schoolYear, semester, creditType, SUM(credit) FROM student_credit_record WHERE userId=? AND deleteTime IS NULL AND creditType IN ('A','B','C','D') GROUP BY ...` 与接口结果逐项比对。
- Redis：测试登录会话/限流键结束后清理，DB2 期望 0。
- 清理后 DB 基线：`user=4 / activity=2 / category 活跃=4（旧 5 停用） / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；`operation_log` 只增。

---

## 5. 测试与 HTTP 取证计划

### 5.1 新增/改造测试类

| 测试类 | 覆盖 | 方法数（估） |
| --- | --- | --- |
| `ActivityCoreFieldsServiceTest` | 新增/编辑 15 字段必填/格式/边界（电话、学号、学年相邻、学期白名单、属性枚举、学时分值联动、视频链接、长度、时间窗、申请时间只读、编辑冻结） | ~8 |
| `ActivityListSceneTest` | `signUpState=PREVIEW/OPEN` 口径、活动大类+学年+学期筛选、`status=1` 强制、非法 `signUpState` 40000、缺省兼容旧行为、VO 新字段 | ~6 |
| `ActivitySignUpCoreFieldsTest` | my 分页扩展字段、`completed`（3→true，其余 false）、三筛选、仅本人、批量装配无 N+1 | ~5 |
| `StudentCreditCoreTypeTest` | 新枚举 5 值校验、grant 按活动属性派生、请求类型不一致 40000、旧三值 40000、`schoolYear/semester` 快照、summary 5 项补零 | ~6 |
| `ComprehensiveStatisticsTest` | 加权 78.00 等样例、空集、学时排除、分组/筛选/分页、仅本人越权防护 | ~6 |
| `ActivityScoreStatisticsTest` | 仅 ABCD、学时排除、字段（活动名/类别/分数）、筛选/分页/仅本人 | ~4 |
| **改造** `StudentCreditServiceTest`、`DashboardServiceTest` | 旧 `second_class/comprehensive/volunteer` 夹具 → 新 5 值 | 既有 |

全量预期：既有 171 + 新增约 35 → 以 surefire 实测为准，0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）。

### 5.2 HTTP 取证用例（`target/core-http/`，T-CORE-01..）

| 编号 | 场景 | 期望 |
| --- | --- | --- |
| T-CORE-01 | admin 创建带 15 新字段的活动（`core-` 前缀，attr=A，学年 2026-2027 第一学期，credit=10，start=未来） | `code=0` + 返回 id；GET detail 字段齐全、申请时间=服务端时间 |
| T-CORE-02 | 两活动：预告（signUpStartTime 未来）/可参加（窗口内+有余位）；另建满员/已结束/待审对照；`list/page/vo` `signUpState=PREVIEW/OPEN` + 三筛选 | 各自仅命中预期行、VO 8/9 列字段齐全 |
| T-CORE-03 | 非法枚举/缺必填/电话非法/学年非相邻/学期非法/attr=STUDY_HOURS 且 studyHours=0/时间倒置 | 均 `40000`，零写入 |
| T-CORE-04 | 学生创建活动（待审核）→ 编辑；非 owner 编辑 `40310`；进行中改受限字段 `40311` | 符合既有码矩阵 |
| T-CORE-05 | 学生报名→签到→发分（attr=A，credit=80）与 attr=B（90）、C（70）、D（60），以及 attr=STUDY_HOURS（2 学时）活动 | grant `code=0`；记录 `creditType` 与活动一致、快照学年/学期 |
| T-CORE-06 | grant 传旧值 `comprehensive`/与活动属性不一致 | `40000` |
| T-CORE-07 | 我的活动 `my/list/page/vo` + 三筛选 | 10 列字段齐全（单位/大类/类别/积分学时/完成状态/电话），`completed` 正确，仅本人 |
| T-CORE-08 | 综测成绩统计 `comprehensive/page/vo` 按学年学期/筛选 | A=80/B=90/C=70/D=60 组 `totalScore=78.00`；学时不计入；无记录空 |
| T-CORE-09 | 活动分数统计 `activityScore/page/vo` | 仅 ABCD 记录，字段=活动名/分数类别/分数；学时排除；分页正确 |
| T-CORE-10 | `SHOW CREATE TABLE`/`SHOW FULL COLUMNS`（activity/student_credit_record/activity_category）+ 字典启用/停用查询 + 备份文件存在 | 结构/注释/索引/字典与方案一致 |
| T-CORE-11 | api-docs 键数、匿名需登录端点 `40100`、学生访问他人统计/管理员端点 `40101`/`40310`、旧公开接口匿名回归 | 67 键；错误码符合既有矩阵 |
| T-CORE-12 | 清理：测试活动/报名/签到/学分/评价逻辑删除、通知回 428、残留扫描 0、Redis 0、8101 释放 | 对账通过；DB 回基线（category 活跃 4） |

### 5.3 前端验证

- `npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- H5 浏览器冒烟（dev jar + H5 dev/build 预览）：无 token 访问启动页/详情 → 登录页；登录后 5 Tab 切换、三下拉筛选、活动预告/可参加/我的活动列展示、放大镜进详情、综测/分数统计展示、管理端活动表单 15 新字段提交（`core-` 夹具清理）。
- 微信小程序端以 `build:mp-weixin` 产物静态核验为主（页面/条件编译/无 process.env），真机项沿用 F6 外部前置边界（不在本轮）。

---

## 6. 风险、回滚与偏差管理

| 风险 | 缓解/回滚 |
| --- | --- |
| DDL 影响存量数据/基线 | 先 `mysqldump` 全库备份到 `target/core-backup/`；新增列可空/默认；不修改既有业务行；rollback 脚本交付；执行后 `SHOW CREATE TABLE` + COUNT 复核；失败立即停手并汇报 |
| 旧 `creditType` 测试/代码回归面 | 全仓 grep `second_class/comprehensive/volunteer`（后端 main/test、前端、文档）；同步改 2 个测试夹具与前端映射；全量回归 |
| 公开列表新筛选破坏 F5 契约 | `signUpState` 缺省不追加条件、保持旧行为；`categoryId` 语义仍为分类 id；仅新增可选参数，不新增错误码；T-CORE-11 回归匿名列表 |
| 表格 10 列在移动端可用性 | `scroll-view` 横向滚动 + 固定列宽 + 操作列固定/尾部；H5/MP 通用 CSS；冒烟验证 |
| 现有 `my-signups`/`credit` 页与新核心页口径重复 | 不删除旧页/旧接口，新核心页为启动页主入口；旧页保留回归兼容（后续可另立项收敛） |
| 生成类型漂移 | 后端改完再冷启动 jar 跑 `npm run gen:api`，生成物 diff 审阅，双端 build 验证 |
| 偏差通道 | 实现期偏差编号 `DV-CORE-NN`，登记 build §9 + 根 plan §2.3/§9；受控偏离不涂改已批准口径 |

---

## 7. 验收命令与证据清单

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
export CASP_DB_PASSWORD='<本机 env>'
# 1) 备份 + DDL（build 阶段执行，按 D-0）
# mysqldump ... > target/core-backup/casp_db-YYYYMMDD-HHMMSS.sql
# mysql ... < sql/patch_20261224_core_align.sql ; SHOW CREATE TABLE 复核
# 2) 后端测试/打包
./mvnw.cmd test -Dtest='ActivityCoreFieldsServiceTest,ActivityListSceneTest,ActivitySignUpCoreFieldsTest,StudentCreditCoreTypeTest,ComprehensiveStatisticsTest,ActivityScoreStatisticsTest'
./mvnw.cmd test > target/core-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/core-package.log 2>&1
# 3) dev jar 冷启动（8101，target/core-app.log）→ api-docs 67 键 → T-CORE-01..11 → 清理 → 停 jar
# 4) 前端（caspUniapp）
npm run gen:api
npm run type-check
npm run build:h5
npm run build:mp-weixin
```

证据清单：`target/core-backup/`（dump）、`target/core-http/`（T-CORE-01..12 响应/SQL/SHOW 输出/cleanup）、`target/core-*.log`（定向/全量/打包/jar/前端构建）、三件套 `doc/2026-12-24/CORE-align-12-03-40-{plan,task,build}.md`、根 plan v3.10.0、前端开发文档更新。

---

## 8. 对下一阶段的交接备忘（plan 预判，build 定稿）

- 活动大类已收敛到 `activity_category`（旧 5 类停用不删）；后续如需多级分类需另评审。
- `creditType` 5 值（A/B/C/D/STUDY_HOURS）为唯一口径，旧三值不再兼容；综测总分权重固化 35/30/20/15（如需可配置另立项）。
- 公开活动列表新增 `signUpState` 可选参数，缺省保持 F5 匿名契约；后续若收紧公开接口登录需另立阶段并回归 F5 矩阵。
- 前端启动页已重构为 5 Tab 核心页；旧 `my-signups`/`credit` 页保留，后续可评估合并。
- 本轮完成发布后：api-docs 67 键、全量测试数（实测）、DB 基线（activity=2、category 活跃=4、credit=0…）；发布前置 EXT-F6-01～08 与工程债（ENG）不受本轮影响。
