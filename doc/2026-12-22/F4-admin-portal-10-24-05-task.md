# F4 发起人/管理端 · 门禁 G-F4 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F4**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.6 §4 F4；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `F4-admin-portal-10-24-05`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-22/` |
| 编写时间 | 2026-12-22 |
| 依据 | [F4 plan](./F4-admin-portal-10-24-05-plan.md)（用户已批准 D-0～D-10 默认口径） |
| 出口门禁 | **G-F4-1～G-F4-6**（见 plan §1.2） |
| 前端基线 | uni-app + Vue3（Vite/CLI）· TS strict · vue 3.4.21 · vite 5.2.8 · 11 页 + tabBar 4 项；新增分包 `pages-admin/` 12 页 + `utils/export.ts` + `components/DateTimePicker.vue` |
| 后端基线 | 零改动；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B（2026-12-18 14:04）未重打包；端口 8101；MySQL 3306 / Redis 6379 存活 |

> **批准口径锁定（D-0～D-10）**：
> - **D-0**：零 DDL、零物理 DELETE/TRUNCATE、不执行 `sql/create_table.sql`；fx4 前缀 + 时间戳夹具；业务造数优先 API，必要时 SQL 夹具（先 SELECT 计数、带前缀/主键、阶段末逻辑删除并登记 DV）；不触碰保留账号 id=1/2/4/5 与种子活动/分类；不停 MySQL/Redis；`operation_log` 只增；证据 `target/fx-http/F4-*`，凭据/口令/token/手机号/签到码明文不入证据。
> - **D-1**：新增分包 `pages-admin/`（12 页：index/dashboard/activity-manage/activity-form/activity-audit/signup-manage/checkin-manage/credit-manage/notification-send/operation-log/user-manage/category-manage）；`pages.json` 用 `subPackages` root=`pages-admin`；mine 页加管理台入口；统计不单开页，在 activity-manage 展开。
> - **D-2**：`utils/export.ts` 条件编译分端：H5 `Blob`+`a.download`；MP `wx.getFileSystemManager().writeFileSync(wx.env.USER_DATA_PATH/...)`+`wx.openDocument({fileType:'xlsx',showMenu:true})`；文件名取 `Content-Disposition` ASCII `filename`，清洗非法字符，无则 fallback；H5 下载+xlsx 解析必须，MP `writeFile`+`openDocument` 调用链必须，真机打开并入 F6 §6.3 条件项；登记 DV-FE-01。
> - **D-3**：mine 管理台入口登录可见；工作台按 `role==='admin'` 过滤菜单（普通用户仅「我发起的活动」）；admin 专属页 `onLoad` 调 `requireRole('admin')`，失败 toast 40101 并返回；发起人页仅 `requireLogin()`，越权由后端 40310 toast；`handleAuthError` 管鉴权码；不新增全局拦截；`/user/list/page/vo`、`/user/get/vo` 缺 `@AuthCheck` 为后端观察项，不修复、不将其作为 40101 证据，用户管理只用 VO 端点、禁用 `/user/list/page` 与 `/user/get`。
> - **D-4**：活动管理按角色取数（admin→`/activity/admin/list/page` 实体；user→`/activity/my/list/page/vo`）；表单字段与校验对齐后端（标题≤256/简介≤5000/分类必选启用/封面 URL≤512 无上传/地点≤256/人数上限≥0(0不限)/开始<结束/报名窗口规则/学分 0~99.99 两位小数/needAudit 0|1）；`DateTimePicker` 产出 `yyyy-MM-dd HH:mm:ss`；编辑 status∈{2,3,5} 锁定 7 受限字段，status=4 提示重审；统计卡、取消(仅1)、删除、审核(admin)、重算(admin)、关联入口。
> - **D-5**：signup-manage/checkin-manage 必须由 activity-manage 带 `activityId`+`title` 进入，缺失显示空态；credit-manage 发放区 query 预填可编辑，管理列表/导出仅 admin 渲染。
> - **D-6**：用户管理只用 `/user/list/page/vo`（pageSize=10），编辑用行 VO 数据，新增提示初始口令 `12345678`，重置口令≥8 位且不记录明文，保留账号 id∈{1,2,4,5} 禁用写操作，admin 账号禁用封禁按钮；分类管理 `listCategoryByPage`+增改删，40321/编码重复 40000 toast。
> - **D-7**：通知群发接收人去重校验 1~200、标题必填≤256、内容必填≤1024、notifyType picker 默认 system、bizType/bizId 可选、提交前确认、成功 toast 实际条数；只发给 fx4 用户。
> - **D-8**：签到管理动态码展示刷新（证据脱敏）、手动补签 type 固定 4、记录分页筛选、作废确认+可选 reason≤255。
> - **D-9**：看板 overview 4 卡 + trend 7/14/30 天纯 view 柱状条；审计多条件筛选+分页+行展开详情，默认不传排序（后端默认 operationTime desc）。
> - **D-10**：不改后端/不重跑 gen:api/不改 generated/不改既有 http/token/base-url/modules/auth/user 行为；不接入上传；不引入依赖；不做 F6/F5 项；不 `git commit`。

---

## 0. 实施顺序

```
T1 基线/静态/夹具（T-F4-00/01/02）
 → T2 工具与组件（export.ts / DateTimePicker.vue / format.ts 追加）
 → T3 分包与入口（pages.json / mine / pages-admin/index）
 → T4 活动域页面（activity-manage / activity-form / activity-audit）
 → T5 报名/签到页（signup-manage / checkin-manage）
 → T6 学分/通知页（credit-manage / notification-send）
 → T7 看板/审计/用户/分类页（dashboard / operation-log / user-manage / category-manage）
 → T8 构建与回归（type-check / build h5+mp / scan / generated SHA / F0-F3 regress）
 → T9 运行态取证与负向（T-F4-03～11，双端 + HTTP）
 → T10 清理对账（T-F4-13）
 → T11 收尾（build.md / 勾选 task / 回写根 plan v3.7 / 回写前端开发文档 / 中文汇报）
```

---

## 1. 任务清单（可勾选）

### T1 基线、静态核对与夹具

- [x] T-F4-00：记录基线到 `target/fx-http/F4-T00-baseline.txt`：`node -v`、`npm -v`、`git log --oneline -3`、`git status --short | wc -l`、8101/3306/6379 端口、jar 大小/时间、`caspUniapp/src` 文件清单、DB 9 表活跃计数（user/activity/activity_category/activity_sign_up/activity_check_in/student_credit_record/activity_feedback/notification/operation_log）、Redis DBSIZE、`target/fx-http` 文件数。
- [x] T-F4-01：静态核对到 `target/fx-http/F4-T01-scan.txt` 与 `F4-T01-generated-sha.txt`：`src/**` 无 `process.env`、`document.cookie`/`JSESSIONID`；`uni.request(` 仅 `src/api/http.ts`；`uni.uploadFile(` 仅 `src/api/modules/file.ts`；生成物运行时关键字 0；`src/api/generated` 逐文件 SHA256 与 F1 基线一致（差异 0）。
- [x] T-F4-02：准备 fx4 夹具并记录 `F4-T02-fixtures.txt`：fx4 管理员/发起人/学生账号（SQL INSERT，fx4 前缀，不修改 id=1/2/4/5，口令不入证据）、fx4 分类、多状态 fx4 活动（`[FX4]` 前缀）、报名、签到、学分、通知；API 造数优先，SQL 退化项登记 DV；确认 8101 服务启动方式与 token 获取（页面登录或 SQL 夹具 + Redis 令牌抽样）。

### T2 工具与通用组件

- [x] 新增 `caspUniapp/src/utils/export.ts`：
  - `resolveExportFileName(header, fallback)`：大小写不敏感取 `content-disposition`，解析 ASCII `filename="..."`，清洗 `/\\:*?"<>|` 与空白，无则 fallback；
  - `saveExportFile(res: BinaryResponse, fallback: string): Promise<string>`：`#ifdef H5` 用 `Blob([res.data], {type})` + `URL.createObjectURL` + `document.createElement('a')`（href/download/click）+ `URL.revokeObjectURL`；`#ifdef MP-WEIXIN` 用 `wx.getFileSystemManager().writeFileSync(path, res.data)`（`path = ${wx.env.USER_DATA_PATH}/${filename}`）+ `wx.openDocument({filePath, fileType:'xlsx', showMenu:true, success, fail})` 包装 Promise；写失败/打开失败给出明确错误或提示；不直接 `uni.request`。
- [x] 新增 `caspUniapp/src/components/DateTimePicker.vue`：props `modelValue: string`、`placeholder?`、`disabled?`；date picker + time picker 组合输出 `yyyy-MM-dd HH:mm:ss`（补 `:00` 秒）；支持空值与清除；禁用态不可选；样式与 F3 页面一致（rpx）。
- [x] 修改 `caspUniapp/src/utils/format.ts`（仅追加，不改既有导出行为）：追加 `userRoleText`、`notifyTypeText`、`creditTypeText`、`operationTypeText`、`checkInStatusText`、`checkInTypeText`、`formatRemaining` 等管理端纯函数；如 `wx` 全局类型缺失导致 `vue-tsc` 报错，在 `caspUniapp/src/env.d.ts` 追加最小声明并登记 DV。
- [x] 运行 `npm run type-check` 确认新增工具/组件 0 error（日志 `target/fx-http/F4-T02-type-check.log`）。

### T3 分包与入口

- [x] 修改 `caspUniapp/src/pages.json`：保持主包 11 页与 tabBar 4 项不变；追加 `subPackages: [{ "root": "pages-admin", "pages": [12 页配置] }]`；列表页配置 `enablePullDownRefresh` 等与 F3 风格一致；页面 `navigationBarTitleText` 明确。
- [x] 修改 `caspUniapp/src/pages/mine/index.vue`：追加「管理台」按钮（登录可见，admin 文案「管理工作台」/普通用户「发起人工作台」），跳 `/pages-admin/index/index`；不改既有头像上传/学分/评价/探针/登出逻辑。
- [x] 新增 `caspUniapp/src/pages-admin/index/index.vue`：`requireLogin()`；按 `useUserStore().state.role === 'admin'` 过滤菜单：admin 显示看板/活动管理/活动审核/分类管理/学分管理/通知群发/审计日志/用户管理；普通用户仅显示「我发起的活动」；提供返回个人中心；样式简洁卡片式。

### T4 活动域页面

- [x] 新增 `caspUniapp/src/pages-admin/activity-manage/index.vue`：
  - `requireLogin()`；`role==='admin'` 用 `listAdminActivityByPage`（实体），否则 `listMyActivityVOByPage`（VO）；`usePagedList` pageSize=10；状态筛选（全部/0~5）+ 关键字搜索；
  - 展示标题/分类/状态徽标（`activityStatusText`/`statusClass`）/报名与活动时间/名额（`formatRemaining`）/发起人/学分；
  - 操作：新增活动→`activity-form`；统计→`getActivityStatistics(id)` 展开统计卡；编辑→`activity-form?id=`；取消（仅 status=1，确认）；删除（确认）；审核入口（admin）；重算名额（admin，确认→toast 返回人数）；报名名单/签到管理/学分发放→带 `activityId`+`title` 跳转；
  - 错误处理：`handleAuthError`；40311/40310 toast 后刷新；50002 用 `withConcurrentRetry` 或提示重试。
- [x] 新增 `caspUniapp/src/pages-admin/activity-form/index.vue`：
  - `requireLogin()`；编辑时 `getActivityVO(id)` 回填；分类选项 `listCategory()`（启用项）；字段：activityTitle/activityDesc/categoryId/coverImage/location/maxParticipants/signUpStartTime/signUpEndTime/startTime/endTime/credit/needAudit；
  - 校验：标题必填≤256、简介≤5000、分类必选、封面≤512、地点≤256、人数上限整数≥0、活动开始/结束必填且 start<end、报名窗口规则（signUpStart<signUpEnd 且 signUpEnd≤startTime）、学分 0~99.99 最多两位小数、needAudit 0|1；空日期不提交空串；
  - 编辑锁定：status∈{2,3,5} 禁用 7 受限字段并提示；status=4 提示重新提交进入待审核；
  - 提交：新增 `addActivity` / 编辑 `editActivity({...body,id})`；成功 toast + `navigateBack`；提交中禁用防重复；40000/40310/40311/50002 toast。
- [x] 新增 `caspUniapp/src/pages-admin/activity-audit/index.vue`：
  - `requireRole('admin')`；`usePagedList(listAdminActivityByPage, {status:0})` pageSize=10；可切换 0 待审核/4 已驳回/全部；
  - 通过：确认→`auditActivity({id, approved:true, remark?})`；驳回：弹层 remark 必填≤500→`auditActivity({id, approved:false, remark})`；成功后刷新列表；错误 40311/40101 toast。

### T5 报名与签到页

- [x] 新增 `caspUniapp/src/pages-admin/signup-manage/index.vue`：
  - `requireLogin()`；`onLoad` 取 `activityId`/`title`，缺失显示空态「请从活动管理进入」并阻止请求；
  - `usePagedList(listActivitySignUpVOByPage, {activityId, status?, keyword?})` pageSize=10；状态筛选 0~5 + 关键字；
  - 行展示 studentNo/userName/college/class/statusText/signUpTime/remark/auditRemark；`status===0` 显示通过/驳回（驳回弹层 remark 必填≤500）；
  - 导出：`exportSignUp({activityId, status?, keyword?})` → `saveExportFile(res, 'activity-sign-up-{activityId}.xlsx')`；H5 下载/MP 打开提示；错误 40310/40100/40000 toast。
- [x] 新增 `caspUniapp/src/pages-admin/checkin-manage/index.vue`：
  - `requireLogin()`；`activityId` 必填，缺失空态；
  - 动态码区：`getCheckInCode(activityId)` 展示 code+expireTime+刷新按钮（证据脱敏）；
  - 补签区：`userId`（string 必填）+ `reason`（可选≤255），type 固定 4 → `manualCheckIn({activityId,userId,reason})`，成功 toast + 刷新记录；
  - 记录区：`usePagedList(listCheckInVOByPage,{activityId,status?,checkInType?,keyword?})` pageSize=10；状态/类型/关键字筛选；有效态（1/2/3）行作废（弹层可选 reason≤255→`invalidCheckIn({id,reason})`）；40310/40000/40315/40316/40400 toast。

### T6 学分与通知页

- [x] 新增 `caspUniapp/src/pages-admin/credit-manage/index.vue`：
  - `requireLogin()`；发放区：activityId（query 预填可编辑）、creditType picker（second_class/comprehensive/volunteer）、overrideCredit（可选 0~99.99 两位小数，空不传）、remark（可选≤512）；确认→`grantCredit`→结果卡 totalCount/successCount/skipCount + toast；
  - 管理区（仅 admin 渲染）：`usePagedList(listCreditVOByPage,{userId?,activityId?,creditType?,keyword?,acquireTimeStart?,acquireTimeEnd?})` pageSize=10；筛选 + DateTimePicker 时间范围；导出→`exportCredit(同筛选)`→`saveExportFile`；
  - 错误 40310/40101/40000/40400 toast。
- [x] 新增 `caspUniapp/src/pages-admin/notification-send/index.vue`：
  - `requireRole('admin')`；接收人文本域（逗号/空格/换行分隔）→去空去重→校验纯数字 1~200（前端拦截并显示人数）；
  - 标题必填≤256、内容必填≤1024、notifyType picker（system/activity/audit/signUp/checkIn/credit，默认 system）、bizType/bizId 可选；
  - 提交前 `showModal` 确认人数→`sendNotifications`→toast 实际条数；错误 40000/40101/50002 toast。

### T7 看板、审计、用户、分类页

- [x] 新增 `caspUniapp/src/pages-admin/dashboard/index.vue`：`requireRole('admin')`；`getOverview()` 4 卡（前 3 项 string，totalCredit number 两位展示）；`getActivityTrend(days)` 天数 7/14/30 切换；纯 view 双系列柱状条（按最大值百分比缩放，空数据显示 0）；`onShow`/下拉刷新重载。
- [x] 新增 `caspUniapp/src/pages-admin/operation-log/index.vue`：`requireRole('admin')`；筛选 userId/module/operationType picker/status picker（1 成功 0 失败）/keyword/DateTimePicker 起止（前端校验 start≤end）；`usePagedList(listOperationLogByPage, query)` pageSize=10；行展开详情（requestMethod/requestUrl/requestParam/ipAddress/costTime/errorMsg/targetId）；默认不传排序；错误 40000/40101 toast。
- [x] 新增 `caspUniapp/src/pages-admin/user-manage/index.vue`：
  - `requireRole('admin')`；列表只用 `listUserVOByPage`（pageSize=10；筛选 id/userName/studentNo/userRole）；
  - 新增弹窗（userAccount 必填、userName、userRole 默认 user、studentNo/userCollege/userClass/userPhone/userAvatar，提示初始口令 12345678）→`addUser`；
  - 编辑弹窗用行 VO 数据→`updateUser({id,...})`；封禁/解封→`banUser({id,banned})` 确认；重置口令弹窗（≥8 位，确认，不记录明文）→`resetPassword`；删除确认→`deleteUser`；
  - 保留账号 id∈{1,2,4,5} 禁用全部写操作并提示；admin 账号禁用封禁；错误 40000/40101/40400/50001 toast；严禁调用 `/user/list/page`、`/user/get`。
- [x] 新增 `caspUniapp/src/pages-admin/category-manage/index.vue`：`requireRole('admin')`；`usePagedList(listCategoryByPage,{categoryName?,categoryCode?,status?})` pageSize=10；新增/编辑弹窗（categoryName/categoryCode/sort/status，默认 sort=0、status=1）；删除确认→`deleteCategory`；40321/40000/40101/40400 toast 后端 message。

### T8 构建与回归

- [x] `cd caspUniapp && npm run type-check` → EXIT=0，0 error（`target/fx-http/F4-T12-type-check.log`）。
- [x] `npm run build:h5` → EXIT=0（`target/fx-http/F4-T12-build-h5.log`），记录产物文件数/字节数。
- [x] `npm run build:mp-weixin` → EXIT=0（`target/fx-http/F4-T12-build-mp.log`），确认分包 `pages-admin` 12 页进入产物。
- [x] 静态扫描到 `F4-T12-scan.txt`：`process.env` 0；`document.cookie`/`JSESSIONID` 0；`uni.request(` 仅 `http.ts`；`uni.uploadFile(` 仅 `file.ts`；生成物运行时 0；确认 `src/api/**`、`stores/user.ts`、`utils/auth.ts`、`notify.ts`、`App.vue`、login/wx-login/index 页零改动（`git diff --stat` 为空）。
- [x] generated SHA256 与 F1 基线一致（`F4-T12-generated-sha.txt`，差异 0）。
- [x] 回归到 `F4-T12-regress.txt`：F0 探针页 5 按钮、F2 登录/登出/守卫、F3 tabBar 4 项 + 7 业务页关键流程不回退（H5 + MP 快照）。

### T9 运行态取证与负向（T-F4-03～T-F4-11）

- [x] T-F4-03 权限与入口：H5+MP 快照（admin 全菜单 vs user 仅发起人菜单；user 直入 admin 页 toast 40101 并返回）；HTTP 负向矩阵（学生 token 调 admin 端点 40101、无关学生调属主端点 40310、匿名 40100；记录 `/user/list/page/vo` 学生实测行为）→ `F4-T03-perm-{h5,mp}.txt`、`F4-T03-perm-http.txt`。
- [x] T-F4-04 活动管理与表单：新增/编辑/受限字段锁定/驳回重提/审核通过驳回/取消/删除（含待审报名 40311）/重算/统计；负向 40000/40310 → `F4-T04-activity-{h5,mp}.txt`、`F4-T04-activity-http.txt`。
- [x] T-F4-05 分类管理：列表/筛选/新增/编辑/删除；重复编码 40000；被引用删除 40321 → `F4-T05-category-{h5,mp}.txt`。
- [x] T-F4-06 报名名单/审核/导出：名单分页筛选、通过/驳回（remark 必填/超 500→40000）、导出 H5 下载并校验 xlsx（PK 魔数 + 可解析/表头行数）、MP `writeFile`+`openDocument` 调用链与提示；负向 40310/40100 → `F4-T06-signup-{h5,mp}.txt`、`F4-T06-export-{h5,mp}.txt`。
- [x] T-F4-07 签到管理：动态码获取/刷新、补签成功/40316/40315/type 非 4 40000、记录分页筛选、作废成功/重复 40315、负向 40310 → `F4-T07-checkin-{h5,mp}.txt`。
- [x] T-F4-08 学分管理：发放成功/重复 skip/非法类型 40000/覆盖学分小数位 40000/非属主 40310；管理列表筛选；导出 H5+MP；学生管理列表/导出 40101 → `F4-T08-credit-{h5,mp}.txt`、`F4-T08-export-{h5,mp}.txt`。
- [x] T-F4-09 通知群发：发给 fx4 学生（去重/实际条数）、空接收人/非法类型 40000、学生 40101、无效 userId 跳过、页面 200 上限预校验 → `F4-T09-notify-{h5,mp}.txt`。
- [x] T-F4-10 看板与审计：overview 4 字段、trend days=7/30 与 0/31/abc 负向；审计筛选/分页/排序/展开详情、pageSize>100 与 start>end 40000、学生 40101 → `F4-T10-dashboard-{h5,mp}.txt`、`F4-T10-audit-{h5,mp}.txt`。
- [x] T-F4-11 用户管理：新增/编辑/封禁解封/重置口令（<8 位 40000）/删除/列表筛选分页（pageSize>20 40000）、保留账号按钮禁用、学生 40101（`/user/list/page` 等）、记录 `/user/list/page/vo` 学生实测 → `F4-T11-user-{h5,mp}.txt`、`F4-T11-user-http.txt`。

### T10 清理与对账（T-F4-13）

- [x] 停自建 jar（确认 8101 FREE）、停 H5 dev server、停 MP 开发工具/automator；确认 MySQL 3306 / Redis 6379 仍存活。
- [x] fx4 数据逻辑删除（先 SELECT 计数 → 带 fx4 前缀/主键条件 `UPDATE ... SET deleteTime=NOW()` → 记录影响行数）：`activity_sign_up`、`activity_check_in`、`student_credit_record`、`notification`、`activity`、`activity_category`、`user`；残留扫描 0。
- [x] Redis 显式 DEL fx4 token/签到码/会话键（禁止 FLUSHDB），记录 DBSIZE 前后值。
- [x] DB 对账到 `F4-T13-reconcile.txt`：活跃计数 user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；`operation_log` 只增（记录入口/终态）。
- [x] 凭据复扫到 `F4-T13-cred-scan.txt`：扫描 `target/fx-http/F4-*` 与 `caspUniapp/**`（排除 node_modules/dist/unpackage）中 token/口令/手机号/密文字面值 0 命中；删除含凭据临时文件；`F4-T13-env-final.txt` 记录端口/服务终态。
- [x] 未执行 `git commit`；确认零 DDL、零物理删除、保留账号/种子数据未触碰。

### T11 收尾文档

- [x] 写同前缀 `F4-admin-portal-10-24-05-build.md`（§0 门禁结论表、§1 交付物、§2 构建与测试、§3 取证环境与夹具、§4 T-F4 结果、§5 独立验算、§6 一致性与对账、§7 清理记录、§8 合规检索、§9 偏差 DV-F4 与边界、§10 对 F5 交接、§11 证据索引）。
- [x] 勾选本文件全部复选框（受控偏离在原行追加标注，不删改原条目）。
- [x] 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) 至 **v3.7**：表头（版本/F4 状态/前端基线）、§2.3 前端现状、§4 F4 执行注记、§10 进度看板 F4 完成、§11 下一步、§12 变更记录 v3.7。
- [x] 回写《前端开发文档》管理端口径（新增 §4.7 或相应章节：管理端页面/权限/导出分端/已知后端观察项）。
- [x] 中文汇报：三件套 `computer://` 链接 + 门禁结论 + 关键 DV/遗留 + 环境终态 + F5 一句话入口。
