# F4 发起人/管理端 · 门禁 G-F4 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F4**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.6 §4 F4、§3.3-8、§3.4、§6.2、附录 A；交付规程 `.trae/skills/casp-stage-workflow`；[agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) 仅适用 §8 禁止事项与红线精神） |
| 主题前缀 | `F4-admin-portal-10-24-05`（plan / task / build 共用，后续不换时间戳） |
| 落盘目录 | `doc/2026-12-22/`（连字符日期；历史 `doc/2026_12_16/` 保持不动） |
| 编写时间 | 2026-12-22 10-24-05（Git Bash `date "+%H-%M-%S"`） |
| 入口条件 | F3 已完成（2026-12-22）：G-F3-1～5 全部达成，学生端 7 业务页 + tabBar 4 项 + `usePagedList` 就绪；实测：HEAD `98bf277`、status 81 行、8101 未监听（jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B，2026-12-18 14:04）、MySQL 3306（PID 9140）与 Redis 6379（PID 20964）存活、Node v24.23.0 / npm 11.21.3、`target/fx-http/` 151 文件、`caspUniapp/src` 144 文件；DB 活跃计数以 F3 build §5/§6 终态为参照（user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；operation_log 527），F4 build T-F4-00 实测复核 |
| 出口门禁 | **G-F4**（根 plan §4 F4 四条 + 本轮新增回归 G-F4-5 与清理 G-F4-6，见 §1.2） |
| 本轮交付 | **仅本 plan 文档**；批准后才写同前缀 task 并进入编码；本轮不改代码、不装依赖、不启动服务、不回写根 plan（回写为 build 完成后的强制动作，v3.6 → v3.7） |
| 上游交接 | [F3 build](./F3-student-core-11-12-55-build.md) §10 对 F4 交接 5 条 · [F3 plan](./F3-student-core-11-12-55-plan.md) §8 · [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) §3–§9/§12（管理端端点、数据结构、枚举、导出）· R9 端点矩阵 [T-DL11-endpoint-matrix.csv](file:///d:/Code/campus-activity-service-platform/target/r9-http/T-DL11-endpoint-matrix.csv) 与 T-DL01～T-DL08 实测摘要 |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实/冲突（实测，带依据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试数据隔离 | F4 是全量管理写接口阶段：活动增删改/审核/取消/重算、分类增删改、报名审核、补签/作废、学分发放、通知群发、用户增删改/封禁/重置口令均落库；当前 DB 活跃基线参照 F3 终态（user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；operation_log 527）；保留账号 id=1/2/4/5 不得修改（根 plan §8.4） | 零 DDL、零物理 DELETE/TRUNCATE、不执行 `sql/create_table.sql`；**业务造数优先走 API**（fx4 管理员/发起人 token 调 `/activity/add`、`/activity/audit`、`/activitySignUp/audit`、`/activityCheckIn/manual`、`/studentCredit/grant`、`/notification/send`、`/activityCategory/add`、`/user/add` 等）；仅时间窗/状态/夹具账号等 API 不便构造项退化为 SQL 夹具（先 SELECT 计数 → 带 `fx4` 前缀/主键 INSERT/UPDATE → 阶段末逻辑删除，登记 DV）；夹具统一 `fx4`/`[FX4]` 前缀 + 时间戳，**不触碰 id=1/2/4/5 与种子活动/分类**；证据落 `target/fx-http/`（`F4-` 前缀）；不停 MySQL/Redis；`operation_log` 只增允许 |
| **D-1** | 管理端页面组织与分包 | 根 plan §3.2 建议 `pages-admin/`（可用分包）；当前 `pages.json` 共 11 页、无分包；F4 需新增 12 页；微信小程序主包体积需控制；uni-app CLI 支持 `subPackages`（H5 + MP 双端） | 新增分包 `pages-admin/`（`pages.json` 加 `subPackages: [{ root: "pages-admin", pages: [...] }]`），共 12 页：`index`（工作台）、`dashboard`（看板）、`activity-manage`（活动管理）、`activity-form`（新增/编辑）、`activity-audit`（活动审核）、`signup-manage`（报名名单/审核/导出）、`checkin-manage`（签到码/补签/作废/名单）、`credit-manage`（学分发放/管理列表/导出）、`notification-send`（通知群发）、`operation-log`（审计日志）、`user-manage`（用户管理）、`category-manage`（分类管理）；mine 页新增「管理台」入口；**统计不单开页**，在 `activity-manage` 行内展开统计卡 |
| **D-2** | 导出分端落盘实现与验收口径 | 根 plan §3.3-8 已定 H5 Blob+a / MP `getFileSystemManager`+`openDocument`；`src/api/http.ts requestBinary` 已就绪（先判 Content-Type，JSON 错误抛 `ApiError`）；F3 build §10 明确导出为 F4 首务；当前无真机连接，MP 模拟器对 `openDocument` 支持有限（F2/F3 已有 DV-F2-03、DV-F3-04 同类边界） | 新增 `src/utils/export.ts`：`saveExportFile(res, fallbackName)` 用 `#ifdef H5`（`Blob` + `URL.createObjectURL` + `a.download` + `revokeObjectURL`）与 `#ifdef MP-WEIXIN`（`wx.getFileSystemManager().writeFileSync(USER_DATA_PATH/...)` + `wx.openDocument({filePath, fileType:'xlsx', showMenu:true})`），文件名解析 `Content-Disposition` 的 ASCII `filename="..."`（无则 fallback），做文件名清洗；两个导出页共用。**验收**：H5 浏览器下载落地并校验 xlsx（PK 魔数 + 可解析）为**必须**；MP 以模拟器/基础库验证 `writeFile` 落盘成功 + `openDocument` 调用链（成功/失败回调与提示）为**必须**，**真机 `openDocument` 打开**因当前无真机，作为 G-F4-3 条件项并入 F6 §6.3 真机门禁（build 如实标注，不冒充真机通过）；登记 DV-FE-01（导出 POST，`uni.downloadFile` 不适用） |
| **D-3** | 权限入口与 `40101`/`40310` 分层 | 后端权限两类：**admin 专属**端点 `@AuthCheck` → 非管理员 `40101`（dashboard、operationLog、user 管理多数端点、activity audit/admin list/recount、category 管理、credit admin list/export、notification send）；**发起人/资源属主**端点 Service 行级校验 → 非属主 `40310`（activity edit/delete/cancel/statistics、signup audit/list/export、checkin code/manual/list/invalid、credit grant）。另实测发现：`UserController.listUserVOByPage`（`/user/list/page/vo`）与 `getUserVOById`（`/user/get/vo`）**未加 `@AuthCheck`**（内部自调用亦绕过代理），文档标注 admin/登录但后端实际未校验角色（R9 T-DL01 仅测 admin 正向） | mine 页「管理台」入口对所有登录用户可见（发起人能力属普通登录用户）；`pages-admin/index` 按 `role === 'admin'` 过滤菜单：admin 可见全部，普通用户仅见「我发起的活动」；**每个 admin 专属页 `onLoad` 调 `requireRole('admin')`**，不足时 toast `40101` 并返回工作台/个人中心；发起人页仅 `requireLogin()`，越权由后端返回 `40310` 并 toast。`handleAuthError` 继续负责 40100/40101 等鉴权码；不新增全局拦截。**后端缺陷不在本轮修复**：F4 用户管理只用 VO 端点，不用 `/user/list/page`、`/user/get`（实体含 `userPassword`）；build 以学生 token 实测 `/user/list/page/vo` 行为并登记 DV/观察项，G-F4-2 的 40101 证据使用受保护端点（如 `/dashboard/overview`、`/user/list/page`、`/operationLog/list/page`、`/user/add`、`/notification/send`） |
| **D-4** | 活动管理形态与编辑限制 | `POST /activity/my/list/page/vo` 返回 `Page<ActivityVO>`（强制 organizerId=本人）；`POST /activity/admin/list/page` 返回 `Page<Activity>` 实体（含 deleteTime/version）；`add` 管理员直接 status=1、普通用户 status=0；`edit` 在 status∈{2,3,5} 时禁止变更 7 个受限字段（时间窗/人数上限/分类/学分，违反 `40311`），status=4 编辑后回到 0 待审核；`delete` 有待审报名拒绝（40311）；`cancel` 仅 status=1→5；`recount` admin；`statistics` 发起人/admin | 活动管理页按角色取数：admin 用 `/activity/admin/list/page`，普通用户用 `/activity/my/list/page/vo`；列表展示标题/分类/状态/时间窗/名额（`max=0` 显示不限，admin 实体按 `max-current` 计算余位）/发起人；行内操作：统计（`getActivityStatistics` 展开统计卡）、编辑、取消（status=1）、删除、审核入口（admin）、重算名额（admin）、报名名单/签到管理/学分发放（带 `activityId`+标题跳转）。新增/编辑共用 `activity-form`：字段对齐 `ActivityAddRequest`/`ActivityEditRequest`（标题≤256、简介≤5000、分类必选启用项、封面 URL≤512 文本框（**不接入上传，COS 正向留 F6**）、地点≤256、人数上限≥0（0=不限）、活动开始/结束必填且开始<结束、报名窗口可空且开始<结束且报名结束≤活动开始、学分 0~99.99 最多两位小数、`needAudit` 0/1 开关）；日期统一用新增 `DateTimePicker` 产出 `yyyy-MM-dd HH:mm:ss`；编辑时 status∈{2,3,5} 禁用 7 个受限字段并提示，status=4 提示重新提交后进入待审核；提交前前端校验 + 提交中防重复 |
| **D-5** | 活动关联操作页的取数上下文 | 报名名单/签到码/补签/作废/学分发放均以 `activityId` 为必填上下文（后端 `activityId` 必填并做发起人/admin 行级校验）；学分管理列表/导出仅 admin（`40101`）；当前无“选择活动”统一组件 | `signup-manage`/`checkin-manage` 必须由 `activity-manage` 行内按钮带 `?activityId=&title=` 进入；缺失 `activityId` 时页面显示空态「请从活动管理进入」并阻止请求。`credit-manage` 的「发放学分」区域取 query `activityId` 预填（可编辑，便于 admin 直接发放）；「学分记录/导出」区域仅 admin 可见（普通发起人隐藏，后端仍 40101 兜底） |
| **D-6** | 用户管理与分类管理范围 | `/user/list/page/vo` 限 `pageSize ≤ 20` 且返回 `UserVO`（脱敏）；`/user/list/page` 返回实体含 `userPassword`；`/user/add` 默认口令 `12345678`（BCrypt）；`/user/update` 不接收 `userAccount`；`/user/reset/password` 要求新口令 ≥8 位并吊销 token；`/user/ban` 不能封禁 admin 且封禁会吊销 token；保留账号 id=1/2/4/5 不得修改；分类编码全局唯一（含已逻辑删除行，删除后不可复用），分类被活动引用时删除返回 `40321` | 用户管理页**只用 `/user/list/page/vo`**（pageSize=10，筛选 id/userName/studentNo/userRole），编辑直接使用行内 VO 数据（不调 `/user/get` 实体）；新增表单提示初始口令 `12345678`；对保留账号 id∈{1,2,4,5} 在前端禁用编辑/封禁/重置/删除并标注「保留账号不可修改」；封禁/删除/重置口令均二次确认，重置口令输入 ≥8 位且**不写入证据/日志**。分类管理页用 `/activityCategory/list/page`（pageSize=10）+ 新增/修改弹窗 + 删除确认，`40321`/编码重复 `40000` 用后端 message toast |
| **D-7** | 通知群发交互与范围 | `/notification/send` 仅 admin（40101）；`userIds` 去重后 1~200 人；`title` 必填；`notifyType` 可空（枚举 system/activity/audit/signUp/checkIn/credit，缺省 system）；`bizType`/`bizId` 可选；无效/已删用户跳过，返回实际写入条数；标题/内容按 256/1024 截断 | 通知群发页：接收人文本域支持逗号/空格/换行分隔 → 去空格 → 去重 → 校验纯数字且 1~200 个；标题必填（≤256）、内容必填（≤1024）、`notifyType` picker（默认 system）、`bizType`/`bizId` 可选；提交前 `showModal` 确认接收人数，成功后 toast 后端返回的发送条数并清空/保留表单；测试只发给 fx4 学生，禁止发给保留账号 |
| **D-8** | 签到码/补签/作废交互 | `GET /activityCheckIn/code?activityId=` 返回 6 位码 + 硬过期 `expireTime`；`/manual` 的 `type` 仅允许 4（缺省 4，传 1/2/3 → 40000），被补签人报名须 status=1；`/invalid` 仅有效态 1/2/3→4 并回退报名 3→1，`reason` 仅审计 ≤255；`/list/page/vo` 分页 1~20、`activityId` 必填 | 签到管理页三段：① 动态码：点击获取/刷新显示 `code` + `expireTime`（页面需给操作者展示完整码，**证据文件中对码脱敏**）；② 手动补签：输入 `userId`（string）+ 可选 `reason`（≤255），type 固定 4 不暴露；③ 签到记录：`usePagedList`（pageSize=10）+ 状态（1 正常/2 迟到/3 补签/4 无效）/类型（1 扫码/2 手动/3 定位/4 补签）/关键字筛选，有效态行提供「作废」（确认 + 可选 reason），操作后刷新列表；40315/40316/40310/40000 均 toast 后端 message |
| **D-9** | 看板与审计展示 | `GET /dashboard/overview` 返回 `userCount/activityCount/signUpCount`（string）与 `totalCredit`（number）；`GET /dashboard/activity/trend?days=` 允许 1~30 整数，缺省 7，非法 40000，返回日期升序连续补零的 `List<TrendVO>`；`POST /operationLog/list/page` 仅 admin，`pageSize` 1~100，`module` 精确匹配 ≤64，`operationType` ∈ CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT，`status` ∈ 0/1，`keyword` 匹配 description/userName/targetId，`startTime/endTime` 闭区间且 start≤end，默认按 `operationTime` 降序；`OperationLog` 实体含 `requestParam`（AOP 已脱敏口令/token/手机号） | 看板页：总览 4 卡片 + 天数切换（7/14/30）+ 纯 view 柱状条双系列（活动数/报名数，按最大值缩放，不引入图表库），加载/空态/错误态；审计页：筛选区（userId/module/operationType picker/status picker/keyword/DateTimePicker 起止时间，前端校验 start≤end）+ `usePagedList`（pageSize=10）+ 行展开显示 requestMethod/requestUrl/requestParam/ipAddress/costTime/errorMsg/targetId；不引入任何 UI/图表依赖 |
| **D-10** | 本轮不做范围（防蔓延） | 根 plan §8.3、F3 D-8、F4 阶段边界 | 不改后端任何源码/配置/jar、不重跑 `gen:api`、不改 `src/api/generated/**`、不改 `http.ts/token.ts/base-url.ts/modules/*/auth.ts/user.ts` 既有行为；不接入封面/评价图片上传（COS 正向留 F6）；不引入 Pinia/UI 组件库/图表库/测试框架/eslint；不做真实 `getPhoneNumber`/appid/合法域名（F6）；不做 F5 全量冒烟与缺陷收敛；不 `git commit`；Plan 阶段不写 task/build、不改代码 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标

1. 落地**发起人/管理端**双端页面（分包 `pages-admin/` 12 页），覆盖根 plan 附录 A 管理端全部端点：活动管理（创建/编辑/删除/审核/取消/统计/重算）、分类管理（增删改查）、报名审核与名单分页 + 导出、签到码/补签/作废/名单、学分发放 + 管理列表/导出、通知群发、看板（总览/趋势）、审计日志、用户管理（增删改查/封禁/重置口令）。
2. **导出分端**为 F4 首务：新增 `src/utils/export.ts`，H5 走 Blob + a 下载，MP 走 `wx.getFileSystemManager` 落盘 + `wx.openDocument`；`requestBinary` 已就绪，不在页面直调 `uni.request`。
3. 权限分层落地：admin 专属页 `requireRole('admin')` 守卫 + 工作台/个人中心入口按角色隐藏；发起人/属主页由后端行级 `40310` 兜底；`40101`/`40100` 统一由 `handleAuthError` 处理。
4. 复用 F1 接口层（65 端点模块已封装）与 F2/F3 资产（`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`utils/format.ts`、`hooks/usePagedList.ts`、tabBar/学生端页面），不重复造轮子。
5. 以可复核证据通过 G-F4 门禁，并在 build 完成后回写根 plan.md（v3.6→v3.7）与《前端开发文档》管理端口径。

### 1.2 G-F4 出口判据（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G-F4-1** | **管理员/发起人正向通过**：看板 overview/trend、活动管理（add/edit/delete/cancel/audit/recount/statistics/my list/admin list）、分类 CRUD、报名名单/审核/导出、签到码/补签/名单/作废、学分发放/管理列表/导出、通知群发、审计列表、用户管理（add/update/delete/ban/reset password/list VO）在 H5 与 MP 模拟器各跑通一轮 | `F4-T04`～`F4-T11-*.txt`（H5 页面快照 + MP automator 快照/截图 + 真实后端请求/响应摘要，敏感字段脱敏） |
| **G-F4-2** | **非管理员 `40101` 且入口隐藏**：学生 token 访问 admin 专属端点返回 `40101`（dashboard/overview、operationLog/list/page、user/list/page、user/add、notification/send 等）；普通用户工作台不显示 admin 菜单、直接进入 admin 页被 `requireRole('admin')` 拦截并 toast `40101`；另附发起人端点越权 `40310` 对照（signup list/export、checkin code/manual、credit grant、activity edit/delete） | `F4-T03-perm-*.txt`（HTTP 正/负向摘要 + H5/MP 工作台快照：admin 全菜单 vs user 仅发起人菜单 + 直入拦截快照） |
| **G-F4-3** | **导出分端达标**：① H5 浏览器点击导出触发下载，落地文件存在、PK 魔数正确、可解析为 xlsx（表头/行数与接口一致）；② MP 端 `writeFile` 落盘成功（USER_DATA_PATH 文件存在/大小>0）+ `openDocument` 调用链与回调提示正确；真机 `openDocument` 打开作为条件项并入 F6 §6.3（当前无真机，build 如实标注边界） | `F4-T06-export-{h5,mp}.txt`、`F4-T08-export-{h5,mp}.txt`、下载的 `.xlsx` 证据（或校验摘要）、MP 落盘路径/字节数/回调记录 |
| **G-F4-4** | **审计列表可用**：admin 可按 userId/module/operationType/status/keyword/时间范围筛选并分页，展开详情显示 requestUrl/requestParam/costTime/errorMsg 等；`pageSize>100`/start>end 返回 `40000`；学生访问 `40101` | `F4-T10-audit-*.txt`（H5/MP 快照 + 请求响应摘要 + 负向码） |
| **G-F4-5** | **构建与回归**：`npm run type-check` 0 error；`npm run build:h5` 与 `npm run build:mp-weixin` EXIT=0；`src/**` 零 `process.env`；`src/api/generated` 未改（SHA256 与 F1 基线一致）；无越界 `uni.request`（仅 `http.ts`）/`uni.uploadFile`（仅 `modules/file.ts`）；F0 探针 5 按钮、F2 登录/登出/守卫、F3 学生端 tabBar 4 项与 7 业务页不回退 | `F4-T12-type-check.log`、`F4-T12-build-{h5,mp}.log`、`F4-T12-scan.txt`、`F4-T12-generated-sha.txt`、`F4-T12-regress.txt` |
| **G-F4-6** | **数据与环境清理**：8101 FREE；MySQL 3306 / Redis 6379 存活；DB 活跃计数回基线（user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426）；`operation_log` 只增；fx4 夹具残留 0；Redis fx4 键显式 DEL 至基线；凭据/口令/token 证据复扫 0；未 commit | `F4-T13-{cleanup,reconcile,env-final,cred-scan}.txt` |

> 任一判据未达成必须在 build §0 如实标注；未达成不得进入 F5。G-F4-3 的 MP 真机项按 D-2 条件口径记录（不冒充通过）。

### 1.3 明确不在本阶段范围（防蔓延）

- 后端任何改动（含 `/user/list/page/vo`、`/user/get/vo` 缺 `@AuthCheck` 的后端修复，另立评审）、重跑 `gen:api`、修改 `src/api/generated/**`。
- 封面图/评价图片上传与 COS 正向（F6）；`getPhoneNumber`/真实 wx code/隐私协议/合法域名/appid（F6）；H5 SPA fallback/publicPath（F6）；F5 全量冒烟、缺陷收敛、弱网/并发专项。
- 新依赖（Pinia、UI 库、图表库、测试框架、eslint）；学生端页面功能改造（仅 mine 页加入口 + `pages.json` 加分包）。
- 真实微信真机自动化；`git commit`；Plan 阶段写 task/build。

---

## 2. 现状核对结论（2026-12-22 实测，事实与设计分离）

### 2.1 仓库 / 环境 / Git / 进程

| 项 | 实测事实 |
| --- | --- |
| Git | HEAD `98bf277`（`项目初始上传`）；`git status --short` 81 行；未 commit |
| 工具链 | Node v24.23.0 / npm 11.21.3；`@dcloudio/* 3.0.0-alpha-5020720260921001`、vue 3.4.21、vite 5.2.8、TS 5.4.5 strict、vue-tsc 2.0.29；无 pinia / UI 库 / 图表库 |
| 进程/端口 | **8101 未监听**（jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B，2026-12-18 14:04，未重打包）；**MySQL 3306/33060（PID 9140）存活**；**Redis 6379（PID 20964）存活** |
| 前端规模 | `caspUniapp/src` 144 文件；`pages.json` 11 页 + 原生 tabBar 4 项；无 `pages-admin/`、无 `components/`、无 `utils/export.ts` |
| 证据目录 | `target/fx-http/` 151 文件（F0 31 + F1 34 + F2 24 + F3 61 + 其他）；本轮新增 `F4-` 前缀 |
| 数据基线 | 以 F3 build §5/§6 终态为参照：user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；operation_log 527（入口 452→527 只增）；F4 build T-F4-00 用实测复核 |
| 文档现状 | 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.6（F3 完成、F4 待启动）；《前端开发文档》v1.0 含 F3 口径（§4.6），无 F4 管理端口径；新三件套落 `doc/2026-12-22/` |

### 2.2 前端代码盘点（可复用资产，带路径）

| 资产 | 事实 |
| --- | --- |
| 接口模块（F1） | 12 模块 / 65 端点已封装，管理端函数齐备：`activity.ts`（`addActivity`/`editActivity`/`deleteActivity`/`listMyActivityVOByPage`/`listAdminActivityByPage`/`auditActivity`/`cancelActivity`/`getActivityStatistics`/`recountParticipants`/`getActivityVO`）、`activityCategory.ts`（`listCategoryByPage`/`addCategory`/`updateCategory`/`deleteCategory`/`listCategory`）、`signUp.ts`（`auditSignUp`/`listActivitySignUpVOByPage`/`exportSignUp`）、`checkIn.ts`（`getCheckInCode`/`manualCheckIn`/`listCheckInVOByPage`/`invalidCheckIn`）、`credit.ts`（`grantCredit`/`listCreditVOByPage`/`exportCredit`）、`notification.ts`（`sendNotifications`）、`dashboard.ts`（`getOverview`/`getActivityTrend`）、`operationLog.ts`（`listOperationLogByPage`）、`user.ts`（`addUser`/`deleteUser`/`updateUser`/`listUserVOByPage`/`resetPassword`/`banUser`/`getUserVOById` 等） |
| 请求层（F0/F1） | `src/api/http.ts`：`request`（token 注入、`code===0` 解包、40100 清 token、`ApiError`）、`requestBinary`（`responseType:'arraybuffer'`，先判 Content-Type，JSON/文本按错误信封解析并抛 `ApiError`，非 200 拒绝，返回 `{data, header}`）；`token.ts`；`base-url.ts`（端×环境二维） |
| 鉴权/用户态（F2） | `src/stores/user.ts`（reactive 单例：`state.profile/role/needBind/restored` + `restore/setLogin/setNeedBind/clear`）；`src/utils/auth.ts`（`requireLogin`/`requireRole(role)`（不足 toast 40101 返回 false）/`handleAuthError`（40100 清态跳登录、40330/40331/40337/默认 toast））；`App.vue onLaunch` 恢复 |
| 分页/工具（F3） | `src/hooks/usePagedList.ts`（`list/total/loading/finished/query/refresh/loadMore/reload`，loading 期间忽略触发，失败上抛保留数据）；`src/utils/format.ts`（`activityStatusText`/`statusClass`/`signUpStatusClass`/`sleep`/`withConcurrentRetry` 50002 单次 800ms 重试）；`src/utils/notify.ts`（`errorToast`/`successToast`） |
| 页面 | 11 页：activity（启动页）、activity-detail、my-signups、checkin、feedback、credit、notification、mine、index（探针）、login、wx-login；`mine/index.vue` 现有头像上传/学分/评价/探针入口；`pages.json` 首项 activity、tabBar 4 项 |
| 类型 | `src/api/generated` 103 models-only（含 `Activity`/`ActivityVO`/`ActivityStatisticsVO`/`ActivityCategory`/`ActivityCategoryVO`/`SignUpVO`/`CheckInVO`/`CheckInCodeVO`/`CreditVO`/`CreditGrantResultVO`/`TrendVO`/`DashboardOverviewVO`/`OperationLog`/`User`/`UserVO` 等），ID/计数 string、日期 string、状态 number |
| 缺口 | 无 `pages-admin/` 分包与管理端 12 页；无 `utils/export.ts`；无通用日期时间选择组件；`format.ts` 缺 `userRoleText`/`notifyTypeText`/`creditTypeText`/`operationTypeText`/`moduleText` 等管理端文案映射；mine 页无管理台入口 |

### 2.3 后端接口事实与边界（只读，不改；详见前端开发文档 §5–§9）

| 项 | 事实 |
| --- | --- |
| 活动 | `/activity/add`（登录；admin 直接 status=1，普通用户 status=0）、`/edit`（发起人/admin；status 2/3/5 冻结 7 受限字段→40311；status=4 编辑后回 0）、`/delete`（发起人/admin；有待审报名→40311）、`/cancel`（发起人/admin；仅 status=1→5）、`/statistics`（发起人/admin→`ActivityStatisticsVO`：effectiveCount/pendingCount/approvedCount/checkedInCount/canceledCount/absentCount/rejectedCount）、`/recount`（admin→当前有效报名数）、`/my/list/page/vo`（登录，强制 organizerId=本人，返回 `Page<ActivityVO>`）、`/admin/list/page`（admin，返回 `Page<Activity>` 实体）；`ActivityQueryRequest` 分页 1~20，支持 keyword/categoryId/status/organizerId/startTimeBegin/startTimeEnd；`validateActivityFields` 校验标题≤256、简介≤5000、封面≤512、地点≤256、分类必选且启用、max≥0、credit 0~99.99、needAudit∈{0,1}、start<end、报名窗口规则 |
| 分类 | `/activityCategory/list`（匿名，仅启用项）；`/list/page`（admin，实体分页，pageSize 1~20）、`/add`/`/update`/`/delete`（admin）；编码全局唯一（含已删除，重复→40000）；被活动引用删除→40321 |
| 报名 | `/activitySignUp/list/page/vo`（发起人/admin；activityId 必填；分页 1~20；keyword 匹配 studentNo/userName；status 过滤）；`/audit`（发起人/admin；仅 status=0 可审；驳回必须填 remark≤500，0→5 回补名额；通过 0→1 不调名额；非属主 40310）；`/export`（发起人/admin；activityId 必填；上限 10000 条→40000；成功直接写 xlsx 流，`Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`，`Content-Disposition: attachment; filename="activity-sign-up-{id}.xlsx"; filename*=UTF-8''...`；失败写 JSON） |
| 签到 | `/activityCheckIn/code?activityId=`（发起人/admin；缺参 40000；返回 `{code, expireTime}`；非属主 40310）；`/manual`（发起人/admin；`type` 缺省 4，只接受 4；目标报名须 status=1，已签到 40316，无效 40315）；`/list/page/vo`（发起人/admin；activityId 必填；分页 1~20；status/checkInType/keyword 过滤）；`/invalid`（发起人/admin；有效态 1/2/3→4 且报名 3→1；重复/不存在 40315）；`CheckInVO` 含 statusText/checkInTypeText/activityTitle 等 |
| 学分 | `/studentCredit/grant`（发起人/admin；activityId+creditType 必填（second_class/comprehensive/volunteer）；overrideCredit 0~99.99 且最多 2 位小数；remark≤512；候选为报名 status=3；重复发放返回 success=0/skip=N 不报 40320；非属主 40310；返回 `CreditGrantResultVO{totalCount,successCount,skipCount}`）；`/list/page/vo`（admin；`CreditQueryRequest` 分页 1~20？以实测为准，字段 userId/activityId/creditType/keyword/acquireTimeStart/acquireTimeEnd）；`/export`（admin；上限 10000 条；xlsx 流，ASCII 文件名 `student-credit-{timestamp}.xlsx`） |
| 通知 | `/notification/send`（admin；userIds 去重后 1~200；title 必填；notifyType 可空枚举 system/activity/audit/signUp/checkIn/credit；bizType/bizId 可选；无效/已删用户跳过；返回实际写入条数；标题/内容按 256/1024 截断） |
| 看板/审计 | `/dashboard/overview`（admin→`{userCount,activityCount,signUpCount,totalCredit}`，前 3 项 string）；`/dashboard/activity/trend?days=`（admin；days 1~30 整数，缺省 7，非法 40000；返回日期升序补零 `List<TrendVO>`）；`/operationLog/list/page`（admin；pageSize 1~100；module 精确≤64；operationType ∈ CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT；status ∈ 0/1；keyword 匹配 description/userName/targetId≤100；startTime/endTime `yyyy-MM-dd HH:mm:ss` 闭区间且 start≤end；默认 operationTime desc；返回 `Page<OperationLog>` 实体，含 requestParam（AOP 已脱敏口令/token/手机号）） |
| 用户 | `/user/add`（admin；默认口令 12345678 BCrypt）；`/user/update`（admin；`UserUpdateRequest` 含 id/userName/userAvatar/userProfile/userRole/studentNo/userCollege/userClass/userPhone，**不含 userAccount**）；`/user/delete`（admin；逻辑删除）；`/user/list/page`（admin，实体含 userPassword，**前端禁用**）；`/user/list/page/vo`（文档 admin，pageSize≤20，返回 `Page<UserVO>` 脱敏；**代码实测无 `@AuthCheck`**）；`/user/get`（admin，实体）；`/user/get/vo`（无 `@AuthCheck`）；`/user/reset/password`（admin；新口令≥8 位；吊销 token）；`/user/ban`（admin；banned true→userRole=ban 且吊销 token，false→user；不能封禁 admin→50001/OPERATION_ERROR）；保留账号 id=1/2/4/5 不得修改 |
| 通用 | 成功判定 `code===0`；ID string；日期 `yyyy-MM-dd HH:mm:ss`（GMT+8，入参严格）；`40100` 未登录、`40101` 无权限（admin 专属）、`40310` 非属主、`40311` 状态不允许、`40315` 报名/签到状态无效、`40316` 重复签到、`40321` 分类被引用、`40000` 参数错误、`40400` 不存在、`50001` 操作失败、`50002` 并发冲突；排序降序常量前导空格缺陷（§2.2-4）→ 页面默认不传 `sortOrder`，需要降序用后端默认 |
| 边界/观察 | ① `/user/list/page/vo` 与 `/user/get/vo` 缺 `@AuthCheck`（后端现状，F4 不改，登记观察/DV）；② 实体直出端点仅 admin，但 `/user/list/page` 含口令哈希，前端严禁调用；③ `Page<Activity>`（admin 活动列表）含 deleteTime/version 字段，展示时忽略；④ 导出 `Content-Disposition` 同时给 ASCII 与 UTF-8 文件名；⑤ 日期入参严格 `yyyy-MM-dd HH:mm:ss`，禁止 ISO8601/时间戳 |

### 2.4 上游交接接收（F3 build §10）

| 上游结论 | F4 接收口径 |
| --- | --- |
| `usePagedList`、活动列表/详情、`modules/*` 管理端函数已封装 | 直接复用；管理端页面禁止新写分页状态机、禁止直调 `uni.request` |
| 导出分端为 F4 首务；`requestBinary` 已就绪；登记 DV-FE-01 | D-2：新增 `utils/export.ts`，H5/MP 条件编译，两导出页共用 |
| 管理页 `onLoad` 调 `requireRole('admin')`；发起人按 organizerId 或 admin 判定入口 | D-3：admin 页 `requireRole('admin')`，工作台菜单按 role 过滤，发起人页 `requireLogin()` + 后端 40310 |
| F3 遗留：`images` 格式、MP 扫码真机、头像上传 COS 正向、appid 三处不一致、H5 toast 捕获 | 继续挂 F6/F5；F4 不处理（D-10） |
| fx 夹具范式（SQL 夹具 + 逻辑删除 + Redis 显式 DEL + 证据脱敏） | D-0：沿用 `fx4` 前缀与同范式；admin 能力用 fx4 管理员夹具账号，不修改 id=1/2/4/5 |

---

## 3. 技术方案

### 3.1 页面与导航（D-1）

```
caspUniapp/src/
├── pages-admin/                 # 新增分包（pages.json subPackages root=pages-admin）
│   ├── index/index.vue          # 工作台：按 role 显示菜单（看板/活动管理/活动审核/分类管理/学分管理/通知群发/审计/用户管理）；普通用户仅「我发起的活动」；返回个人中心
│   ├── dashboard/index.vue      # 看板（admin）：总览 4 卡 + 趋势 7/14/30 天双系列柱状条（纯 view，无图表库）
│   ├── activity-manage/index.vue# 活动管理（admin→admin/list/page 实体；user→my/list/page/vo）：筛选/新增/统计卡/编辑/取消/删除/审核入口/重算/报名名单/签到管理/学分发放
│   ├── activity-form/index.vue  # 新增/编辑活动：字段校验 + DateTimePicker + 受限字段锁定 + needAudit 开关
│   ├── activity-audit/index.vue # 活动审核（admin）：待审核列表 + 通过/驳回（驳回 remark 必填 ≤500）
│   ├── signup-manage/index.vue  # 报名名单（activityId 必填）：分页/筛选/审核通过或驳回/导出（分端）
│   ├── checkin-manage/index.vue # 签到管理（activityId 必填）：动态码展示刷新/手动补签/签到记录分页/作废
│   ├── credit-manage/index.vue  # 学分管理：发放学分（发起人/admin）+ 学分记录/导出（admin 可见）
│   ├── notification-send/index.vue # 通知群发（admin）：接收人去重校验 1~200 + 标题/内容/类型
│   ├── operation-log/index.vue  # 审计日志（admin）：多条件筛选 + 分页 + 行展开详情
│   ├── user-manage/index.vue    # 用户管理（admin）：VO 列表/新增/编辑/封禁解封/重置口令/删除；保留账号禁用操作
│   └── category-manage/index.vue# 分类管理（admin）：分页/新增/编辑/删除（40321/重复编码提示）
├── components/
│   └── DateTimePicker.vue       # 新增通用日期时间选择：date picker + time picker → yyyy-MM-dd HH:mm:ss（可空）
├── utils/
│   ├── export.ts                # 新增分端落盘：H5 Blob+a / MP getFileSystemManager+openDocument；文件名解析与清洗
│   └── format.ts                # 追加管理端文案映射/剩余名额/日期组合等纯函数（不破坏 F3 已有导出）
└── pages/
    ├── mine/index.vue           # 追加「管理台」入口（登录可见；admin 文案「管理工作台」，普通用户「发起人工作台」）
    └── pages.json（src/pages.json）# 追加 subPackages: [{ root: "pages-admin", pages: [12 页] }]；主包 11 页与 tabBar 不变
```

- 导航：mine → `pages-admin/index/index`（`navigateTo`）；工作台/活动管理 → 子页（`navigateTo`，带 `activityId`/`title`/`id` query）；子页返回用 `navigateBack`。
- 分包路径不含前导 `/` 的 root 拼接：跳转 URL 用 `/pages-admin/xxx/index`。
- 所有页面保持 F3 视觉规范：`rpx`、卡片/行/徽标/弹层，无第三方组件。

### 3.2 权限模型与入口隐藏（D-3）

| 角色/页面 | 守卫 | 入口 | 后端兜底 |
| --- | --- | --- | --- |
| mine「管理台」 | `requireLogin()` | 登录用户可见 | — |
| 工作台 `pages-admin/index` | `requireLogin()` | mine 入口 | — |
| admin 专属页（dashboard/activity-audit/category-manage/notification-send/operation-log/user-manage；credit-manage 的列表区、activity-manage 的审核/重算操作） | `onLoad` 调 `requireRole('admin')`，失败 toast 40101 并 `navigateBack` 到工作台/个人中心 | 工作台菜单按 `role==='admin'` 过滤；非 admin 不渲染 | 40101 |
| 发起人/属主页（activity-manage 的我的列表/新增、activity-form、signup-manage、checkin-manage、credit-manage 发放区） | `requireLogin()` | 登录用户可见（工作台「我发起的活动」） | 非属主 40310（toast 后端 message） |
| 公开/学生端页面 | 保持 F3 行为不变 | tabBar 4 项不变 | — |

- `requireRole('admin')` 已存在（`src/utils/auth.ts`），返回 false 时已 toast `40101`；页面需再阻止后续加载并返回。
- 权限负向矩阵：admin 专属端点用学生 token 期望 `40101`；属主端点用无关学生 token 期望 `40310`；匿名期望 `40100`；build 逐条留证。
- **后端观察项**：`/user/list/page/vo`、`/user/get/vo` 未加 `@AuthCheck`；F4 不改后端，用户管理页仍以 `requireRole('admin')` 守卫，并在 build 用学生 token 实测记录真实行为（登记 DV-F4-XX），不将其作为 40101 正向证据。

### 3.3 导出分端实现（`src/utils/export.ts`，D-2）

```ts
import type { BinaryResponse } from '@/api/http'

/** 解析 Content-Disposition 的 ASCII filename="..."，无则用 fallback；清洗非法文件名字符 */
export function resolveExportFileName(header: Record<string, string>, fallback: string): string
/** 分端落盘：H5 触发浏览器下载；MP 写 USER_DATA_PATH 并 openDocument；返回展示用文件名/路径 */
export function saveExportFile(res: BinaryResponse, fallback: string): Promise<string>
```

- `#ifdef H5`：`new Blob([res.data], { type: xlsxMime })` → `URL.createObjectURL` → `document.createElement('a')` 设 `href/download` → `click()` → `URL.revokeObjectURL`；返回文件名（成功 toast「已开始下载：xxx.xlsx」）。
- `#ifdef MP-WEIXIN`：`const fs = wx.getFileSystemManager()`；`const path = `${wx.env.USER_DATA_PATH}/${filename}``；`fs.writeFileSync(path, res.data)`；`wx.openDocument({ filePath: path, fileType: 'xlsx', showMenu: true, success, fail })` 包装为 Promise；成功 toast「已打开」，失败 toast「文件已保存，打开失败：{errMsg}」并保留路径；写文件异常直接 reject 由页面 `handleAuthError` 提示。
- 文件名来源：`requestBinary` 返回的 `header`（大小写不敏感取 `content-disposition`），优先 ASCII `filename="..."`（活动报名导出为 `activity-sign-up-{id}.xlsx`，学分导出为 `student-credit-{ts}.xlsx`），无则 fallback `export.xlsx`；清洗 `/\\:*?"<>|` 与空白。
- 错误：`requestBinary` 已把 JSON 错误信封解析为 `ApiError`（含 40100 清 token、40101/40310/40000 message），页面 catch 后走 `handleAuthError`；不重复解析。
- 类型说明：`wx` 全局类型如 `vue-tsc` 报缺失，在 `src/env.d.ts` 追加最小 `declare const wx`（仅用于 `#ifdef MP-WEIXIN` 分支），并登记 DV；H5 分支依赖已开启的 `DOM` lib。
- 证据口径：H5 用浏览器自动化点击导出并验证下载文件（存在、PK 魔数、xlsx 可解析）；MP 用模拟器/基础库记录 `writeFile` 结果与 `openDocument` 回调；真机项按 D-2 顺延 F6。

### 3.4 活动管理与表单（D-4）

- **列表取数**：`role === 'admin'` → `listAdminActivityByPage(query)`（`Page<Activity>` 实体，按 `status`/`keyword`/`organizerId` 过滤）；否则 `listMyActivityVOByPage(query)`（`Page<ActivityVO>`，强制本人）。`usePagedList` pageSize=10（后端上限 20）。
- **展示**：标题、分类（admin 实体无 categoryName 时按 `categoryId` 映射 `listCategory()` 或显示 id）、状态徽标（`activityStatusText`/`statusClass`）、报名窗口/活动时间、名额 `current/max`（max=0 显示「不限」，余位 = max>0 ? max(0, max-current) : '不限'）、发起人（VO 有 organizerName；实体有 organizerId/organizerName 快照）、学分。
- **行内操作**：
  - 统计：`getActivityStatistics(id)` 展开统计卡（有效/待审核/已通过/已签到/已取消/爽约/驳回），再点收起。
  - 编辑：跳 `activity-form?id=`。
  - 取消：仅 `status===1` 显示，确认后 `cancelActivity({id})`，成功刷新；40311/40310 toast + 刷新。
  - 删除：确认后 `deleteActivity({id})`；有待审报名→40311 toast + 刷新。
  - 审核（admin）：跳 `activity-audit`（或定位待审核筛选）。
  - 重算名额（admin）：确认后 `recountParticipants({id})` → toast 返回人数 + 刷新。
  - 关联入口：报名名单 → `signup-manage?activityId=&title=`；签到管理 → `checkin-manage?activityId=&title=`；学分发放 → `credit-manage?activityId=&title=`。
- **新增/编辑表单**（`activity-form`）：
  - 加载：编辑时 `getActivityVO(id)` 回填（发起人/admin 可看非公开状态）；分类选项 `listCategory()`（仅启用项）；若编辑的是已停用分类的原活动，保留显示当前分类名并提示（仅未改分类时允许提交）。
  - 字段与前端校验：标题必填≤256；简介≤5000；分类必选；封面 URL≤512（文本框，无上传）；地点≤256；人数上限整数≥0（空按 0 不限）；活动开始/结束必填且 `start < end`；报名开始/结束可空，若都填 `signUpStart < signUpEnd`，且 `signUpEnd <= startTime`；学分数字 0~99.99 最多两位小数；`needAudit` 0/1（0 直接报名 / 1 需审核）。
  - 日期：`DateTimePicker` 输出 `yyyy-MM-dd HH:mm:ss`；为空则提交 `undefined`（不传空串）。
  - 编辑锁定：`status ∈ {2,3,5}` 时禁用并只读 7 个受限字段（startTime/endTime/signUpStartTime/signUpEndTime/maxParticipants/categoryId/credit），展示提示「进行中/已结束/已取消状态关键信息不可修改」；`status === 4` 提示「重新提交后将进入待审核」。
  - 提交：新增 `addActivity(body)` → toast + `navigateBack`；编辑 `editActivity({...body, id})` → toast + `navigateBack`；40000/40310/40311/50002 统一 toast 后端 message（50002 用 `withConcurrentRetry` 或提示重试）；提交中禁用按钮防重复。
- **活动审核**（`activity-audit`）：`requireRole('admin')`；默认查 `status=0` 待审核列表（`listAdminActivityByPage`，pageSize=10），可切换筛选（0 待审核/4 已驳回/全部）；通过：确认后 `auditActivity({id, approved:true, remark?})`；驳回：弹层必填 remark≤500 后 `auditActivity({id, approved:false, remark})`；成功 toast + 刷新；40311（状态已变）/40101 toast。

### 3.5 报名 / 签到 / 学分 / 通知 / 看板 / 审计 / 用户 / 分类

| 页面 | 核心交互与端点 | 负向/边界 |
| --- | --- | --- |
| `signup-manage` | `activityId` 必填（query，缺失空态）；`usePagedList(listActivitySignUpVOByPage, {activityId, status?, keyword?})` pageSize=10；状态筛选 0~5 + 关键字；行展示 studentNo/userName/college/class/statusText/signUpTime/remark/auditRemark；`status===0` 显示「通过」（确认→`auditSignUp({id,approved:true})`）与「驳回」（弹层 remark 必填≤500→`auditSignUp({id,approved:false,remark})`）；导出按钮→`exportSignUp({activityId, status?, keyword?})`→`saveExportFile(res,'activity-sign-up-{activityId}.xlsx')`；操作后刷新列表 | 40310（非属主）/40100/40000（超 10000 条或参数）/40315（状态已变）toast + 刷新 |
| `checkin-manage` | `activityId` 必填；动态码区：`getCheckInCode(activityId)` 显示 `code`+`expireTime`+刷新按钮（证据脱敏）；补签区：`userId`（string 必填）+ `reason`（可选≤255），type 固定 4 → `manualCheckIn({activityId,userId,reason})` 成功 toast + 刷新记录；记录区：`usePagedList(listCheckInVOByPage,{activityId,status?,checkInType?,keyword?})` pageSize=10，状态/类型/关键字筛选，行展示 studentNo/userName/checkInTime/checkInTypeText/statusText/checkInCode/location；有效态（1/2/3）行「作废」→弹层可选 reason≤255→`invalidCheckIn({id,reason})` 成功刷新 | 40310/40000（type 非 4/缺参）/40315/40316/40400 toast 后端 message；动态码不写日志/证据明文 |
| `credit-manage` | 发放区（登录用户可用，后端校验发起人/admin）：`activityId`（query 预填，可编辑）、`creditType` picker（second_class/comprehensive/volunteer）、`overrideCredit`（可选 0~99.99 两位小数，空则不传）、`remark`（可选≤512）；确认后 `grantCredit` → 结果卡展示 totalCount/successCount/skipCount + toast；管理区（仅 admin 渲染）：`usePagedList(listCreditVOByPage,{userId?,activityId?,creditType?,keyword?,acquireTimeStart?,acquireTimeEnd?})` pageSize=10，筛选（userId/activityId/creditType/keyword/时间范围 DateTimePicker）；导出→`exportCredit(同筛选)`→`saveExportFile` | 40310（非属主）/40101（非 admin 管理区）/40000（类型/学分小数位/超 10000 条）/40400；重复发放展示 success=0/skip=N |
| `notification-send` | `requireRole('admin')`；接收人文本域（逗号/空格/换行分隔）→ 去空去重 → 校验纯数字 1~200（超限/空/非数字前端拦截）；标题必填≤256；内容必填≤1024；`notifyType` picker（system/activity/audit/signUp/checkIn/credit，默认 system）；`bizType`/`bizId` 可选；提交前 `showModal` 显示人数；`sendNotifications` → toast 实际条数 | 40000/40101/50002；测试只发给 fx4 用户，绝不发给保留账号 |
| `dashboard` | `requireRole('admin')`；`getOverview()` 4 卡（userCount/activityCount/signUpCount string，totalCredit number 保留两位展示）；`getActivityTrend(days)` 天数 7/14/30 切换；纯 view 柱状条双系列（活动/报名，最大值为基准百分比，空数据显示 0）；`onShow`/下拉刷新重载 | 40101/40100；days 仅允许 7/14/30（不触发 40000） |
| `operation-log` | `requireRole('admin')`；筛选：userId/module/operationType picker/status picker（1 成功 0 失败）/keyword/DateTimePicker 起止（前端校验 start≤end）；`usePagedList(listOperationLogByPage, query)` pageSize=10（≤100）；行展示 operationTime/userName/module/operationType/description/status/costTime；点击展开详情（requestMethod/requestUrl/requestParam/ipAddress/errorMsg/targetId）；默认不传 sortField/sortOrder（后端默认 operationTime desc） | 40101/40100/40000（pageSize、时间区间、非法枚举）toast；requestParam 展示时若含敏感字段已由后端脱敏，证据中不整段落敏感内容 |
| `user-manage` | `requireRole('admin')`；列表仅 `listUserVOByPage`（pageSize=10；筛选 id/userName/studentNo/userRole）；新增弹窗（userAccount 必填、userName、userRole 默认 user、studentNo/userCollege/userClass/userPhone/userAvatar，提示初始口令 12345678）→ `addUser`；编辑弹窗用行 VO 数据 → `updateUser({id, ...})`；封禁/解封 → `banUser({id,banned})` 确认；重置口令弹窗（≥8 位，确认，**不记录明文**）→ `resetPassword({id,userPassword})`；删除确认 → `deleteUser({id})`；保留账号 id∈{1,2,4,5} 禁用全部写操作并提示；admin 账号禁用封禁按钮 | 40101/40100/40000/40400/50001（如不能封禁管理员）toast；**严禁调用 `/user/list/page`、`/user/get`（实体含口令）** |
| `category-manage` | `requireRole('admin')`；`usePagedList(listCategoryByPage,{categoryName?,categoryCode?,status?})` pageSize=10；新增/编辑弹窗（categoryName/categoryCode/sort/status；默认 sort=0、status=1）；删除确认→`deleteCategory({id})`；成功后刷新 | 40321（被活动引用）/40000（编码重复/字段非法）/40101/40400 toast 后端 message；编码删除后不可复用提示 |

### 3.6 通用组件与工具（新增/扩展）

- `src/components/DateTimePicker.vue`：props `modelValue: string`（`yyyy-MM-dd HH:mm:ss` 或空串）、`placeholder?`、`disabled?`；内部 `<picker mode="date">` + `<picker mode="time">` 组合，选中后 emit `update:modelValue`（补 `:00` 秒）；空值支持清除按钮；展示值与提交值一致；不做时区换算（GMT+8 本地）。
- `src/utils/format.ts` 追加纯函数（不改既有导出行为）：
  - `userRoleText(role)`：user 用户 / admin 管理员 / ban 已封禁；
  - `notifyTypeText(type)`：system 系统 / activity 活动 / audit 审核 / signUp 报名 / checkIn 签到 / credit 学分；
  - `creditTypeText(type)`：second_class 第二课堂 / comprehensive 综测 / volunteer 志愿时长；
  - `operationTypeText(type)`：CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT → 中文；
  - `checkInStatusText`/`checkInTypeText` 兜底映射（优先用后端 `statusText`/`checkInTypeText`）；
  - `formatRemaining(max, current)`：`max=0` → 不限，否则 `max(0, max-current)`；
  - `isBlank(v)`/`combineDateTime` 等表单辅助（按需最小实现）。
- 页面统一三态：loading / empty / error；提交类操作统一 `withConcurrentRetry` 仅对 50002 重试一次或直接 toast；列表失败保留已加载数据；`handleAuthError` 统一处理 40100/40101 等。
- 日期与数字：日期字符串直显；提交严格 `yyyy-MM-dd HH:mm:ss`；ID 一律 string，禁止 `Number(id)` 比较/存储（展示可原样）；`BigDecimal` 展示 `toFixed(2)` 或原值，提交数字类型。
- 类型纪律：只 `import type` 生成模型；不改 `generated/`；运行时只走 `modules/*`（内部走 `http.ts`）；不直接 `uni.request`/`uni.uploadFile`。

### 3.7 错误码处理（管理端）

| 码 | 场景 | 处理 |
| --- | --- | --- |
| 40100 | token 失效/未登录 | `handleAuthError` 清态并 reLaunch 登录页（`http.ts` 已清 token） |
| 40101 | 非管理员访问 admin 端点/页面 | `requireRole` 或 `handleAuthError` toast 后端 message「无权限」；页面返回工作台/个人中心 |
| 40310 | 非属主操作活动/名单/签到/学分 | toast 后端 message，保留页面态可重试 |
| 40311 | 活动状态不允许（编辑受限字段/取消/删除/审核状态变化） | toast + 刷新活动/审核列表 |
| 40315/40316 | 报名/签到状态无效、重复签到 | toast + 刷新报名/签到列表 |
| 40321 | 分类被活动引用 | toast 后端 message，保留弹窗/列表 |
| 40000 | 参数校验（日期格式、pageSize、导出超 10000、type 非 4、重置口令<8 位等） | 前端尽量预校验；后端 message 直接 toast |
| 40400 | 数据不存在 | toast + 刷新列表 |
| 50001 | 操作失败（如封禁管理员） | toast 后端 message |
| 50002 | 并发冲突 | `withConcurrentRetry` 800ms 重试一次，仍失败 toast 并刷新 |
| -1/网络 | 请求失败 | toast 错误信息，不清空页面 |

---

## 4. 数据、环境与清理方案

### 4.1 夹具设计（fx4 前缀，API 造数优先，D-0）

| 夹具 | 造数方式 | 用途 |
| --- | --- | --- |
| `fx4adm*`（userRole=admin）×1 | SQL INSERT（fx4 前缀，口令占位/BCrypt 或 MD5(`yupi`+口令) 规则，口令仅内存/页面输入，不入证据；登录获取 token） | 全部 admin 专属端点正向 + admin 页面 |
| `fx4org*`（userRole=user，发起人）×1、`fx4stu1*`/`fx4stu2*`（学生）×2 | 同上 | 发起人能力、非属主 40310、非管理员 40101、报名/签到/学分/通知被操作人 |
| fx4 分类 `fx4_cat_*`（编码 `fx4_cat_01` 等） | API `POST /activityCategory/add`（admin token）或 SQL 夹具 | 分类 CRUD、40321（被引用）、编码重复 |
| fx4 活动 `[FX4]` 标题前缀（待审核 0 / 已通过 1 / 进行中 2 / 已结束 3 / 已驳回 4 / 已取消 5） | API `/activity/add`（admin 直接 1；fx4org 生成 0）+ `audit`（0→1/4）+ `cancel`（1→5）+ SQL 调整时间窗/状态（先 SELECT 计数，带主键/前缀 UPDATE） | 列表筛选、审核、编辑、取消、删除、重算、统计 |
| fx4 报名（status 0 待审核 / 1 已报名 / 3 已签到 / 5 驳回等） | API `addSignUp`（fx4 学生）+ `auditSignUp`；必要时 SQL 夹具（先例 DV-F3-03） | 报名名单/审核/导出、学分候选（status=3） |
| fx4 签到（正常/补签/作废） | API `manualCheckIn` / `invalidCheckIn`；`GET /activityCheckIn/code` 造数 | 签到记录分页、作废、补签 |
| fx4 学分 | API `POST /studentCredit/grant`（fx4org/admin，对已签到 fx4 活动） | 发放结果（含重复发放 skip）、管理列表/导出 |
| fx4 通知 | API `POST /notification/send`（admin，发给 fx4 学生） | 通知群发正向/去重/无效用户跳过 |
| fx4 用户（新增/编辑/封禁/重置/删除目标） | API `POST /user/add`（admin）创建 `fx4u_*`，再 update/ban/reset/delete | 用户管理全流程；保留账号不触碰 |
| 时间窗/状态调整 | SQL UPDATE（仅 fx4 活动/报名/签到，带主键+前缀条件，先 SELECT 计数后执行，记录影响行数） | 让活动处于报名中/进行中/已结束等测试所需状态；阶段末统一逻辑删除 |

- 所有登录取证只记账号 id/账号名与 token 长度/存在性，口令仅内存或页面输入；证据不落明文口令/token/手机号。
- 若 API 造数被安全钩子/业务限制阻断，退化为 SQL 夹具并登记 DV-F4-XX（先 SELECT 计数 → INSERT/UPDATE 带 fx4 前缀/主键 → 阶段末逻辑删除）。

### 4.2 环境与启动

- 后端：使用现存 jar（136,032,159 B）默认 profile 启动，端口 8101；MySQL 3306 / Redis 6379 当前已存活（不得停止）；如 Redis 出现 MISCONF 写保护按 DV-F1-01/DV-F3-01 运行时解除并登记；启动前记录 Redis DBSIZE 基线。
- 前端：`caspUniapp/` 下 `npm run dev:h5`（H5 浏览器自动化）+ `npm run dev:mp-weixin`（微信开发者工具模拟器 automator）；构建用 `npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin`。
- 管理员登录：用 fx4 管理员夹具登录获取 token（不修改 id=1/2/4/5）；如登录接口受安全钩子限制，按 F1 DV-F1-02/F3 DV-F3-05 范式用 SQL 夹具密文 + 页面登录/Redis 令牌抽样，并登记 DV。
- 导出验证：H5 用浏览器自动化触发下载并保存到 `target/fx-http/`（校验文件存在、PK 魔数、可解析）；MP 用模拟器/基础库记录 `writeFile` 与 `openDocument` 回调；真机项按 D-2 并入 F6。

### 4.3 清理与对账

- 顺序：停自建 jar（8101 FREE）→ 停 H5 dev server / MP 开发工具 → fx4 业务数据逻辑删除（`activity`、`activity_sign_up`、`activity_check_in`、`student_credit_record`、`notification`、`activity_category`、`user`，均带 fx4 前缀/主键条件，先 SELECT 计数 → `UPDATE ... SET deleteTime=NOW()` → 记录影响行数 → 残留扫描 0）→ Redis 显式 DEL fx4 token/签到码/会话键（禁 FLUSHDB，记 DBSIZE 前后）→ 凭据复扫。
- 对账：DB 活跃计数回基线（user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426）；`operation_log` 只增（记录入口值与终态值）；fx4 残留 0；8101 FREE；3306/6379 存活；未 commit。
- 物理行保留、逻辑删除；严禁物理 DELETE/TRUNCATE/DDL；严禁执行 `sql/create_table.sql`。
- 凭据复扫：扫描 `target/fx-http/F4-*` 与 `caspUniapp/**`（排除 node_modules/dist/unpackage）中的 token/口令/手机号/密文字面值，期望 0 命中；临时含凭据文件用完删除。

---

## 5. 测试与取证计划

F4 不引入测试框架；验证 = 双端页面自动化（H5 浏览器快照 + MP 模拟器 automator 快照/截图）+ 真实后端 HTTP 契约摘要 + 静态扫描 + 构建回归。证据目录 `target/fx-http/`，文件名 `F4-` 前缀。

| 编号 | 场景 | 动作 | 期望 | 证据 |
| --- | --- | --- | --- | --- |
| T-F4-00 | 基线 | node/npm、git HEAD/status、8101/3306/6379、jar、src 清单、DB 9 表活跃计数、Redis DBSIZE、fx-http 文件数 | 与 §2.1 一致（DB 计数以实测为准并记录） | `F4-T00-baseline.txt` |
| T-F4-01 | 静态核对 | 扫描 `src/**` 无 `process.env`/越界 `uni.request`/`uni.uploadFile`（仅 `file.ts`）/`document.cookie`；`generated` SHA256 与 F1 基线比对；确认新增页面/工具仅 `import type` 生成模型 | 0 命中 / 差异 0 | `F4-T01-scan.txt`、`F4-T01-generated-sha.txt` |
| T-F4-02 | 夹具 | 创建 fx4 管理员/发起人/学生、分类、活动（多状态）、报名、签到、学分、通知夹具（API 优先，SQL 退化登记 DV） | 夹具 ID/前缀/状态清单可复核 | `F4-T02-fixtures.txt`、`F4-T02-*-fixture.txt` |
| T-F4-03 | 权限与入口（双端） | admin vs user vs 匿名进入 mine/工作台；admin 菜单全显、user 仅发起人菜单；user 直入 dashboard/operation-log/user-manage → toast 40101 并返回；HTTP 负向矩阵（学生 token 调 admin 端点 40101；无关学生调属主端点 40310；匿名 40100；记录 `/user/list/page/vo` 实际行为） | 40101/40310/40100 正确、入口隐藏、页面不白屏 | `F4-T03-perm-{h5,mp}.txt`、`F4-T03-perm-http.txt` |
| T-F4-04 | 活动管理与表单（双端） | 新增活动（admin→1、fx4org→0）→ 编辑（含受限字段锁定/驳回重提 0）→ 审核通过/驳回 → 取消 → 删除（含待审报名 40311 对照）→ 重算名额 → 统计卡；负向 40000（日期格式/时间关系/分类）/40310 | 各状态流转/字段校验/错误 message 正确 | `F4-T04-activity-{h5,mp}.txt`、`F4-T04-activity-http.txt` |
| T-F4-05 | 分类管理（双端） | 列表/筛选/新增/编辑/删除；重复编码 40000；被活动引用删除 40321 | 40321/40000 message 正确、列表刷新 | `F4-T05-category-{h5,mp}.txt` |
| T-F4-06 | 报名名单/审核/导出（双端） | 名单分页/筛选；通过/驳回（驳回 remark 必填/超 500→40000）；导出：H5 下载并校验 xlsx（PK/解析/表头行数），MP `writeFile`+`openDocument` 调用链与提示；负向 40310/40100 | 审核流转正确、导出分端达标（MP 真机项按 D-2 标注） | `F4-T06-signup-{h5,mp}.txt`、`F4-T06-export-{h5,mp}.txt`、下载 xlsx 校验摘要 |
| T-F4-07 | 签到管理（双端） | 获取/刷新动态码；手动补签（成功/重复 40316/无效 40315/type 非 4 40000）；签到记录筛选/分页；作废（成功/重复 40315）；负向 40310 | 码/expireTime 展示、状态流转正确 | `F4-T07-checkin-{h5,mp}.txt` |
| T-F4-08 | 学分管理（双端） | 发放（成功/重复 skip/非法类型 40000/覆盖学分小数位 40000/非属主 40310）；管理列表筛选；导出 H5+MP 分端；学生访问管理列表/导出 40101 | 发放结果三计数正确、导出分端达标 | `F4-T08-credit-{h5,mp}.txt`、`F4-T08-export-{h5,mp}.txt` |
| T-F4-09 | 通知群发（双端） | 群发 fx4 学生（去重/实际条数）；空接收人/非法类型 40000；学生 40101；无效 userId 跳过（返回 0 或减少）；页面 200 上限预校验 | 返回条数正确、负向 message 正确 | `F4-T09-notify-{h5,mp}.txt` |
| T-F4-10 | 看板与审计（双端） | 看板 overview 4 字段、trend days=7/30 与 days=0/31/abc 负向；审计筛选/分页/排序/展开详情、pageSize>100 与 start>end 40000、学生 40101 | 看板数据与接口一致、审计筛选与详情可用 | `F4-T10-dashboard-{h5,mp}.txt`、`F4-T10-audit-{h5,mp}.txt` |
| T-F4-11 | 用户管理（双端） | 新增（初始口令提示）、编辑、封禁/解封、重置口令（<8 位 40000）、删除、列表筛选/分页（pageSize>20 40000）、保留账号按钮禁用；学生 40101（`/user/list/page` 等）；记录 `/user/list/page/vo` 学生实测行为 | 全流程通过、负向码正确、未调用实体端点 | `F4-T11-user-{h5,mp}.txt`、`F4-T11-user-http.txt` |
| T-F4-12 | 构建与回归 | `npm run type-check`；`npm run build:h5`；`npm run build:mp-weixin`；F0 探针 5 按钮、F2 登录/登出/守卫、F3 学生端 tabBar/7 页回归；静态扫描/generated SHA | 0 error / EXIT=0 / 不回退 | `F4-T12-{type-check,build-h5,build-mp}.log`、`F4-T12-regress.txt`、`F4-T12-scan.txt`、`F4-T12-generated-sha.txt` |
| T-F4-13 | 清理对账 | 停 jar/dev server/MP 工具；fx4 逻辑删除；Redis DEL；DB 计数对账；operation_log 对账；凭据复扫；8101 FREE、3306/6379 存活 | 基线一致、残留 0、凭据 0 | `F4-T13-{cleanup,reconcile,env-final,cred-scan}.txt` |

> MP 模拟器对原生交互/文件打开能力受限时，按 F2 DV-F2-03、F3 DV-F3-04 口径以「MP automator 页面快照/截图 + HTTP 契约摘要」共同证明，并如实登记 DV；不把模拟器结果表述为真机通过。

---

## 6. 风险、回滚与偏差管理

| 风险 | 影响 | 缓解 |
| --- | --- | --- |
| Redis 未监听/MISCONF（DV-F1-01、DV-F3-01） | 登录/token/签到码不可用 | 当前 6379 存活；build 前记录 DBSIZE，遇 MISCONF 运行时解除并登记，不停止 Redis |
| 安全钩子拦截含明文口令命令（DV-F1-02/F3） | 夹具登录/取证被拦 | 夹具口令不写入命令/证据；用页面登录或 SQL 夹具 + Redis 令牌抽样；登记 DV |
| MP 模拟器不支持 `openDocument`/原生 picker/弹层自动化 | G-F4-3 MP 部分无法完全自动化 | H5 必须全验证；MP 验证 `writeFile` 落盘 + `openDocument` 调用链；真机项按 D-2 条件并入 F6，build 如实标注 |
| H5 浏览器下载自动化受限（F0 DV-F0-08） | 导出证据不足 | 用浏览器自动化下载到指定目录并校验文件；若下载事件不可捕获，用 HTTP 二进制响应 + 本地保存文件校验 + 页面触发记录组合证明，登记 DV |
| 导出 `Content-Disposition` 文件名解析/编码问题 | MP 文件名乱码/路径非法 | 仅取 ASCII `filename="..."` 并清洗非法字符；无则 fallback；UTF-8 `filename*` 仅作参考 |
| 权限 40101 vs 40310 混淆 | 负向门禁判据错位 | 按 §3.2 矩阵分别取证：admin 专属→40101，属主→40310，匿名→40100 |
| `/user/list/page/vo` 缺 `@AuthCheck` | 学生可能可读用户列表（后端缺陷） | 前端 `requireRole('admin')` 守卫 + 只用 VO；build 实测并登记观察/DV；不把该端点作为 40101 证据；后端修复另立阶段 |
| 实体端点泄露敏感字段 | 口令哈希进页面/证据 | 用户管理只用 `/user/list/page/vo`，禁止 `/user/list/page`、`/user/get`；证据不落 `requestParam` 敏感内容 |
| 日期格式严格（`yyyy-MM-dd HH:mm:ss`） | 40000/保存失败 | `DateTimePicker` 统一产出该格式；提交前校验时间关系；空值不传空串 |
| 活动编辑状态冻结/驳回重提 | 误判编辑失败 | 表单按 status 锁定受限字段并提示；40311 toast 后刷新 |
| 导出超 10000 条/分页上限 20/审计 100 | 40000 | 页面 pageSize 固定 10；导出前不额外预检，直接展示后端 40000 message |
| 保留账号被误改 | 红线违规 | 前端禁用 id=1/2/4/5 写操作；测试仅用 fx4 夹具账号 |
| 通知群发污染存量用户 | 基线破坏 | 仅发给 fx4 学生；阶段末逻辑删除 fx4 通知；对账 notification 回 426 |
| 范围膨胀（提前做 F6/改后端/加依赖） | 阶段失焦 | D-10 + §1.3；task 逐条对照 |

**回滚点**：新增分包页面/组件/工具/`pages.json`/`mine` 改动均可按 `git diff` 还原；`export.ts` 为新增文件，删除即回滚；数据仅 fx4 逻辑删除（无物理回滚需求）；Redis 仅显式 DEL；jar 停止即可。不 commit。

**偏差通道**：统一编号 `DV-F4-NN`，登记在 build §9（现象/证据 → 根因 → 修改文件与行为 → 回归与未重放边界），必要时回写根 plan §2.3/§12。预留：安全钩子夹具退化、Redis MISCONF、MP 模拟器/真机边界、H5 下载自动化边界、`/user/list/page/vo` 后端观察、`wx` 类型声明补充、导出文件名解析修正等。

---

## 7. 验收命令与证据清单

```powershell
# 环境与基线（仓库根）
node -v; npm -v; git log --oneline -3; git status --short | wc -l
netstat -ano | Select-String ":8101|:3306|:6379"
ls target/springboot-init-0.0.1-SNAPSHOT.jar

# 后端（使用现存 jar，不重新打包；不执行 mvn clean）
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
java -jar target\springboot-init-0.0.1-SNAPSHOT.jar

# 前端（caspUniapp/）
npm run dev:h5
npm run dev:mp-weixin
npm run type-check; npm run build:h5; npm run build:mp-weixin

# 静态核对（caspUniapp/）
Select-String -Path src\**\*.ts,src\**\*.vue -Pattern 'process.env','uni.request(','uni.uploadFile(','document.cookie'
Get-FileHash src\api\generated\**\*.ts -Algorithm SHA256   # 与 F1 基线一致

# 收尾：停 jar → 8101 FREE → fx4 逻辑删除（activity/activity_sign_up/activity_check_in/student_credit_record/notification/activity_category/user）
#       → Redis 显式 DEL → DB 对账 → 凭据复扫 → 确认 MySQL/Redis 存活
```

证据目录：`target/fx-http/`（`F4-` 前缀）；原始请求/响应、H5/MP 页面快照、导出文件校验摘要、构建日志、对账与清理记录；敏感信息（口令/token/手机号/签到码明文）不入证据。

---

## 8. 对 F5（联调与回归）的交接备忘（plan 预判，build 定稿）

1. **新增资产**：`src/pages-admin/` 12 页分包、`src/components/DateTimePicker.vue`、`src/utils/export.ts`（分端导出）、`src/utils/format.ts` 管理端映射；`pages.json` 分包配置与 mine 管理台入口；可直接用于 F5 全量端点冒烟（65 端点矩阵复用 R9，分端取证）。
2. **权限口径**：admin 专属→40101（页面 `requireRole('admin')` + 菜单隐藏）；属主→40310；匿名→40100；`/user/list/page/vo`、`/user/get/vo` 缺 `@AuthCheck` 为后端观察项，F5/F6 如需安全加固另立评审（不改前端证据口径）。
3. **导出口径**：H5 Blob+a 已验证；MP `writeFile`+`openDocument` 调用链已验证，真机 `openDocument` 打开并入 F6 §6.3；DV-FE-01（导出 POST）保持 OPEN。
4. **F4 遗留待办**：MP 真机 `openDocument` 与导出文件打开（F6 §6.3）；COS 正向（封面/头像/评价图，F6）；`/user/list/page/vo` 后端权限缺陷（另立后端评审）；H5 自动化下载/toast 捕获能力（F5 可优化）；评价 `images` 格式确认（F5/契约确认）。
5. **夹具与清理范式**：fx4 夹具账号/活动/报名/签到/学分/通知/用户清单与清理 SQL 模板见 `F4-T02-*`、`F4-T13-cleanup.txt`；F5 可沿用 `fx5` 前缀与同口径；保留账号 id=1/2/4/5 与种子数据始终不触碰。
