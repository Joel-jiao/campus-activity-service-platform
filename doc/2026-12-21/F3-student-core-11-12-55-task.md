# F3 学生端核心业务 · 门禁 G-F3 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F3**（根 plan.md v3.5 §4 F3；前端 Vite/CLI 双端 H5 + 微信小程序） |
| 主题前缀 | `F3-student-core-11-12-55`（与 plan/build 共用） |
| 依据 | [./F3-student-core-11-12-55-plan.md](./F3-student-core-11-12-55-plan.md)（已评审，用户批准 D-0～D-8 默认口径） |
| 出口 | G-F3-1～G-F3-5 全部可测结论；7 个业务页 + tabBar + `usePagedList` + mine 页追加；`type-check`/双端 build 不回退；后端零改动；DB/Redis 终态干净 |
| 编码基线 | 前端：uni-app + Vue3（Vite/CLI）· TS strict · vue 3.4.21 · vite 5.2.8；已就绪：`src/api/generated`（103 models）+ 12 个 `src/api/modules/*`（65 端点）+ `http.ts`/`token.ts`/`base-url.ts` + `stores/user.ts` + `utils/auth.ts`/`notify.ts` + 4 页（index/login/wx-login/mine）；后端只读不改（jar 136,032,159 B，8101） |

> **批准口径锁定**（D-0～D-8 最终结论，执行期不得悄悄改口径）：
> - **D-0** 零 DDL、零物理删除、不执行 `sql/create_table.sql`；业务造数**优先走 API**（fx 发起人调 `/activity/add`、fx 学生调 signup/checkin/feedback、admin 调 `/notification/send` 与 `/studentCredit/grant`）；钩子拦截时退化 SQL 夹具（DV-F1-02 先例）；保留账号 id=1/2/4/5 与种子活动/分类不触碰；证据 `target/fx-http/`（`F3-` 前缀）；不停 MySQL/Redis；`operation_log` 只增允许。
> - **D-1** 引入**原生 TabBar（4 项）**：`pages/activity/index`（启动页）/`pages/my-signups/index`/`pages/notification/index`/`pages/mine/index`；`pages.json` 首项改为活动列表、注册全部新页与 tabBar；探针页保留注册改挂 mine 入口；签到/详情/评价/学分二级页 `navigateTo`。
> - **D-2** 新增 `src/hooks/usePagedList.ts`：fetcher + initQuery → `list/loading/finished/query/refresh/loadMore/reload`；下拉刷新 `current=1` 替换、触底追加；loading 期间忽略触发；页面禁止手写分页状态机；失败保留已加载数据。
> - **D-3** 签到主路径手输 6 位码（双端）；`#ifdef MP-WEIXIN` 增 `uni.scanCode` 扫码回填（只取码不自动提交）；H5 不提供扫码；签到入口需 `signUp status=1` 上下文。
> - **D-4** 评价图片入口 `v-if="false"` 隐藏（`images` 格式待确认，提交空串）；mine 页头像上传实装：`uni.chooseImage(count:1)` → 前端预校验（≤1MB、jpeg/jpg/png/webp/svg）→ `uploadFile(path,'user_avatar')`；COS 未配置预期 `50000` 提示（即 G-F3-3 证据）；正向留 F6。
> - **D-5** 业务码页面内处理：40311/40315/40318 → toast + 局部刷新；40310/40312/40313/40314/40316/40317/40319 → toast（后端 message），40317 追加「重新获取」引导；50002 → 800ms 后自动重试一次再失败才提示；鉴权码仍交 `handleAuthError`；不新增全局拦截器。
> - **D-6** 学分造数用 admin 账号 API `/studentCredit/grant`（fx 活动对 fx 学生），页面只读消费；管理端页面归 F4。
> - **D-7** fx 通知用 admin 账号 API `/notification/send`（2–3 条、不同 notifyType/isRead 组合）；读/已读/删除只影响 fx 行；阶段末 fx 通知逻辑删除回基线 426。
> - **D-8** 不做：F4 管理端页面与交互、导出落盘 UI（`requestBinary` 已就绪不接 UI）、评价图片实装、Pinia/UI 库/测试框架/eslint、后端任何改动、重跑 `gen:api`、`git commit`。

---

## 0. 实施顺序

```
T1 基线快照 + Redis 重启(T-F3-00)
  → T2 分页 hook + 类型/文案工具(T-F3 基础)
  → T3 页面：活动列表/详情/我的报名/签到/我的评价/学分/通知 + tabBar + pages.json + mine 追加(T-F3-02~08 基础)
  → T4 静态核对(T-F3-01)
  → T5 造数夹具（fx 账号/活动/通知/学分，API 优先）
  → T6 运行态取证：活动列表/详情(T-F3-02)
  → T7 报名正/负向(T-F3-03)
  → T8 签到正/负向(T-F3-04)
  → T9 评价(T-F3-05) + 学分(T-F3-06) + 通知(T-F3-07)
  → T10 上传 50000 + 头像上传链路(T-F3-08)
  → T11 守卫/回归(T-F3-09)
  → T12 清理与对账(T-F3-10)
  → T13 写 build.md + 勾选 task + 回写根 plan v3.6 + 中文汇报
```

---

## 1. 任务清单（可勾选）

### T1 基线快照 + Redis 重启（T-F3-00）

- [x] **重启 Redis**（6379 当前未监听，DV-F2-01 同因）并确认 LISTENING；记录 db2 `DBSIZE` 基线。
- [x] 采集到 `target/fx-http/F3-T00-baseline.txt`：`node -v`/`npm -v`、`git rev-parse HEAD`、`git status --short` 行数、8101/3306/6379 端口状态、jar 字节/时间、`caspUniapp/src` 文件清单、`package.json` 脚本依赖、`pages.json` 内容、generated 文件数/总字节、DB 9 表活跃计数（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、`operation_log` 计数。
- [x] 验收：与 plan §2 一致（HEAD `3173ee8`、Redis 重启后 6379 存活、generated SHA 与 F1 基线一致）。

### T2 分页 hook + 工具（T-F3 基础）

- [x] 新增 `caspUniapp/src/hooks/usePagedList.ts`：按 plan §3.2 实现——泛型 `<T, Q extends {current?: number; pageSize?: number}>`，入参 `fetcher`/`initQuery`；暴露 `list/total/loading/finished/query/refresh/loadMore/reload`；`reset=true` 时 `current=1` 替换列表否则追加；`finished` 按 `current*pageSize>=total` 判定；`loading` 期间忽略新触发；catch 保留已加载数据并向上抛错（页面交 `handleAuthError`/`errorToast`）。
- [x] 新增 `caspUniapp/src/utils/format.ts`（如需）：活动状态/报名状态色值映射（文案用后端 `statusText`/`notifyTypeText`/`creditTypeText`，不重写映射表）；日期字符串直显不重排。
- [x] 验收：type-check 对新文件 0 error；`http.ts`/`token.ts`/`base-url.ts`/`stores/user.ts`/`utils/auth.ts`/`notify.ts` 零改动。

### T3 业务页 + tabBar + pages.json + mine 追加（T-F3-02～08 基础）

- [x] 新增 `caspUniapp/src/pages/activity/index.vue`（tab1·启动页）：分类筛选（`GET /activityCategory/list`）+ 关键词 + 状态筛选；`usePagedList` 接 `listPublicActivityVOByPage`；卡片展示标题/分类名/起止时间/地点/余位/credit/`registered` 标记；下拉刷新+触底加载；空态；点卡片 `navigateTo` 详情。
- [x] 新增 `caspUniapp/src/pages/activity-detail/index.vue`：`getActivityVO(id)` 全字段；报名按钮按 `registered`/活动 `status`/报名时间窗/`remainingParticipants` 计算五态（可报名/已报名可取消/不在时间内禁用/已满禁用/需登录）；取消报名 `cancelSignUp`；去签到入口（已报名时）；评价区：`listFeedbackVOByPage({activityId})` 匿名 + `avgScore`/`totalCount`/`scoreDistribution` 五档条 + 提交/覆写弹层（score 1–5 星选 + content 必填，图片入口 `v-if="false"`）；40311/40315/40318 toast+局部刷新、50002 重试一次（D-5）。
- [x] 新增 `caspUniapp/src/pages/my-signups/index.vue`（tab2）：`listMySignUpVOByPage` 分页；`statusText` 徽标；取消报名（状态 0/1 时）；「去签到」入口（status=1）。
- [x] 新增 `caspUniapp/src/pages/checkin/index.vue`：路由参数 `activityId`；6 位码输入 → `doCheckIn({activityId, code})`；成功 `successToast` 并提示刷新报名状态；40316/40317 toast（40317 提示核对动态码）；`#ifdef MP-WEIXIN` 扫码按钮：`uni.scanCode` → 解析内容回填输入框（不自动提交）。
- [x] 新增 `caspUniapp/src/pages/feedback/index.vue`：`listMyFeedbackVOByPage` 分页 + `deleteFeedback`（`uni.showModal` 确认）。
- [x] 新增 `caspUniapp/src/pages/credit/index.vue`：`getMySummary()` 汇总卡（totalCredit/totalCount/typeList 分项）+ `listMyCreditVOByPage` 分页（`creditTypeText` 徽标）；空态文案。
- [x] 新增 `caspUniapp/src/pages/notification/index.vue`（tab3）：`listNotificationVOByPage` 分页（notifyType/isRead 筛选可选）；未读 `isRead===0` 徽标；点行 `readNotification`；「全部已读」`readAllNotifications` → 返回条数 toast；删除 `deleteNotification`（showModal 确认）；`onShow` 刷 `getUnreadCount()` → `uni.setTabBarBadge`/`removeTabBarBadge`。
- [x] 修改 `caspUniapp/src/pages/mine/index.vue`：追加学分/我的评价入口、头像上传（`uni.chooseImage` → 预校验 → `uploadFile(path,'user_avatar')` → 成功 `getLoginUser()` 刷 store / 失败 `errorToast`，预期 50000）、F0 探针页入口。
- [x] 修改 `caspUniapp/src/pages.json`：首项改为 `pages/activity/index`；注册 7 个新页；新增 `tabBar` 4 项（activity/my-signups/notification/mine，list 与 pages 路径一致，含 iconPath/selectedIconPath 或文字型——以双端 build 通过为准）；`globalStyle` 开启 `enablePullDownRefresh` 按页配置。
- [x] 验收：全部页面 `onLoad`（或对应 tab 页 `onShow`）调 `requireLogin()`（活动列表/详情匿名可看，操作时触发）；只用生成模型类型（`import type`）；无页面直接 `uni.request`/`uni.uploadFile`；tabBar 双端配置合法。

### T4 静态核对（T-F3-01）

- [x] 扫描 `caspUniapp/src/**`：`process.env`/`document.cookie`/`JSESSIONID` → 0 命中；直接 `uni.request(` → 仅 `http.ts`；`uni.uploadFile(` → 仅 `modules/file.ts`；结果落 `target/fx-http/F3-T01-scan.txt`。
- [x] `src/api/generated/**/*.ts` 逐文件 SHA256 + 聚合值 → `F3-T01-generated-sha.txt`，与 F1 基线比对一致。
- [x] 验收：扫描 0 命中；generated 未改；`git diff` 确认 F2 资产文件未动。

### T5 造数夹具（API 优先，D-0/D-6/D-7）

- [x] 启动 jar（`$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`），日志 `F3-T05-app.log`，确认 8101 LISTENING。
- [x] fx 账号夹具：SQL INSERT 3 个 `fx3*` 前缀账号（`fx3o*` 发起人 + `fx3a*`/`fx3b*` 学生，带 studentNo，口令密文与 F2 范式一致，明文仅内存）；Redis 注入 token 夹具（`casp:auth:token:{token}`）登录态；SELECT 取 fxIds。（DV-F3-03：fx 账号 SQL INSERT + Redis token 夹具；fx3a 临时密文修正见 DV-F3-02）
- [x] API 造数（fx 发起人 token）：`/activity/add` ×3——①报名开放中（maxParticipants=2、needAudit=0）、②未开始报名（signUpStart 未来）、③已结束；标题 `[FX3]` 前缀；取 activityIds。如 `needAudit=0` 不生效需 admin 审核通过，则 admin token 调 `/activity/audit`。（DV-F3-03：活动/通知/学分走 API；部分报名/签到状态用 SQL 夹具）
- [x] API 造数（admin token）：`/notification/send` 给 fx3a 发 3 条（不同 notifyType/isRead 组合）；`/studentCredit/grant` fx3a 对活动①（creditType=second_class）。
- [x] 签到码：fx 发起人 token 调 `GET /activityCheckIn/code?activityId=①` 取 6 位码（页面不提供该入口，仅造数用）。
- [x] 验收：夹具 id/关系记录在案（不入口令）；钩子拦截任一 API 造数则退化 SQL 夹具并登记 DV。

### T6 活动列表/详情双端取证（T-F3-02）

- [x] H5 dev server（`npm run dev:h5`）浏览器自动化：tab1 列表（分类/关键词筛选、registered 标记）→ 详情全字段 → 快照。（已采集 H5 浏览器页面快照文本，追加于 F3-T02-activity-h5.txt）
- [x] MP 模拟器（`npm run dev:mp-weixin`）同场景截图。
- [x] 验收：分页/筛选正确、`registered` 与夹具一致；证据 `F3-T02-activity-{h5,mp}.txt`。

### T7 报名正/负向双端取证（T-F3-03）

- [x] fx3a 登录态：详情①报名成功 → registered 翻转 → tab2 我的报名可见 → 取消 → 再报名；fx3a+fx3b 报满②改造（或①名额耗尽）→ 第三账号/第二次提交触发 `40313`；重复报名触发 `40314`；对②（未开始）提交触发 `40312`。
- [x] 双端各跑一轮，记录各码 message 与页面态。
- [x] 验收：各负向码 message 正确、页面可继续操作；证据 `F3-T03-signup-{pos,neg}-{h5,mp}.txt`。

### T8 签到正/负向双端取证（T-F3-04）

- [x] fx3a 对①（已报名）手输动态码 `doCheckIn` 成功 → 我的报名状态 3 已签到；重复签到 `40316`；错码 `40317`（提示核对动态码）；MP 扫码回填链路截图。（MP 扫码按钮渲染已取证；真机扫码回填顺延 F6 §6.3，DV-F3-04）
- [x] 验收：正向 + 负向 + 扫码回填；证据 `F3-T04-checkin-{pos,neg}-{h5,mp}.txt`。

### T9 评价 + 学分 + 通知取证（T-F3-05/06/07）

- [x] 评价：fx3a 对③提交（score+content）→ 详情聚合 `avgScore`/`distribution` 正确 → 覆写提交返回原 id → 我的评价页删除；对①（未结束）提交 `40318` → toast + 提交入口禁用。
- [x] 学分：学分页汇总卡与夹具 1 条明细一致。
- [x] 通知：tab3 列表 3 条 fx 通知 → 未读角标 → 单条已读 → 全部已读（返回条数 toast）→ 删除 → 角标同步。
- [x] 验收：证据 `F3-T05-feedback-{h5,mp}.txt`、`F3-T06-credit-{h5,mp}.txt`、`F3-T07-notification-{h5,mp}.txt`。

### T10 上传取证（T-F3-08）

- [x] mine 页头像上传（≤1MB png）→ 期望 `50000`「上传失败」toast（COS 未配置即门禁态）；超大/非法后缀前端预校验拦截快照；双端各一轮。（MP 原生文件选择不可自动操作，以页面快照+截图+HTTP 契约 50000 取证，DV-F3-04）
- [x] 验收：`F3-T08-upload-{h5,mp}.txt`；uploadFile 调用仅在 `modules/file.ts` 链路。

### T11 守卫/回归（T-F3-09）

- [x] 未登录点报名 → `requireLogin` 跳登录；40100 清态跳登录；F0 探针页 5 按钮 + F2 登录/登出能力复验。（H5 浏览器自动化已验：探针 5 按钮/登录/登出/未登录报名跳登录/40100 清态跳登录）
- [x] `npm run type-check` → `F3-T09-type-check.log`（0 error）；`npm run build:h5`/`build:mp-weixin` → `F3-T09-build-{h5,mp}.log`（EXIT=0）。
- [x] 汇总静态扫描结论 → `F3-T09-scan.txt`；回归清单 → `F3-T09-regress.txt`。
- [x] 验收：0 error / EXIT=0 / generated SHA 与 F1 一致（T4）/ F0+F2 能力不回退。

### T12 清理与对账（T-F3-10）

- [x] 停 jar → `netstat` 确认 8101 无 LISTENING；3306/6379 存活 → `F3-T10-env-final.txt`。
- [x] fx 清理（先 SELECT 计数后 UPDATE 记录影响行数）：`activity_sign_up`/`activity_check_in`/`activity_feedback`/`notification`/`student_credit_record`/`activity`（`[FX3]` 前缀 + fxIds）→ `user`（`userAccount LIKE 'fx3%'`）逻辑删除；Redis 显式 `DEL casp:auth:token:{token}`、签到码键（禁 FLUSHDB，记 DBSIZE 前后）→ `F3-T10-cleanup.txt`。
- [x] 对账：活跃计数回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）；`operation_log` 只增（记入口/终态值）→ `F3-T10-reconcile.txt`。
- [x] 凭据复扫：`target/fx-http/F3-*` 与 `caspUniapp/**`（排除 node_modules）口令/token 字面值 0 命中 → `F3-T10-cred-scan.txt`。（token 证据仅记长度、日志密文与请求口令已脱敏，DV-F3-06；复扫 0 命中）
- [x] 验收：8101 FREE；fx 残留 0；基线一致；凭据 0；未 commit。

### T13 收尾文档

- [x] 写同前缀 `./F3-student-core-11-12-55-build.md`（§0 结论速览 G-F3-1～5 · §1 交付物 · §2 构建与取证 · §3 取证环境与夹具 · §4 T-F3-00～10 结果 · §5 独立验算 · §6 覆盖/守卫/状态对账 · §7 清理记录 · §8 合规检索 · §9 偏差 DV-F3-NN 与未达成边界 · §10 对 F4 交接 · §11 证据索引）。
- [x] 勾选本文件全部复选框（受控偏离在原行追加标注，不删改原条目）。
- [x] 回写《前端开发文档》（§1.3 工程现状、§5 端点表 F3 落地注记、新增 F3 页面口径小节）；回写根 `plan.md` 至 **v3.6**：表头（版本/日期/前端基线/当前阶段/关联文档）、§2.3、§4 F3 状态注记、§10 看板、§11 下一步（F4 入口）、§12 变更记录。
- [x] 中文汇报（三件套 `computer://` 链接 + G-F3 门禁结论 + DV/TD + 数据与环境终态 + F4 入口）。
