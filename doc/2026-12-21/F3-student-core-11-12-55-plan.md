# F3 学生端核心业务 · 门禁 G-F3 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F3**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.5 §4 F3、§3.3、§6.2、附录 A；交付规程 `.trae/skills/casp-stage-workflow`；[agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) 仅适用 §8 禁止事项与红线精神） |
| 主题前缀 | `F3-student-core-11-12-55`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-21/` |
| 编写时间 | 2026-12-21 11-12-55（Git Bash `date "+%H-%M-%S"`） |
| 入口条件 | F2 已完成（2026-12-21）：G-F2-1/3/4/5 达成、G-F2-2 条件达成（stub 契约层全绿，真实 code 顺延 F6）；`src/stores/user.ts` + `src/utils/auth.ts` + 3 页（login/wx-login/mine）+ 探针页入口就绪；G-F1 接口层 65 端点全可用。实测：HEAD `3173ee8`、status 149 行、8101 未运行（jar 136,032,159 B 现存）、MySQL 3306 存活、**Redis 6379 未监听（DV-F2-01 同因，build 启动时重启并记基线）**、Node v24.23.0 / npm 11.21.3 |
| 出口门禁 | **G-F3**（根 plan §4 F3 四条 + 本轮新增回归判据 G-F3-5，见 §1.2） |
| 本轮交付 | **仅本 plan 文档**；批准后写同前缀 task 并进入 build；本轮不改代码、不装依赖、不回写根 plan（回写为 build 完成后的强制动作，v3.5 → v3.6） |
| 上游交接 | [F2 build](./F2-auth-login-09-47-04-build.md) §10 对 F3 交接 5 条 · [F2 plan](./F2-auth-login-09-47-04-plan.md) §8 · [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) §5.3–5.8/§5.11/§6/§7/§8（学生端端点、数据结构、枚举、上传）· [R9 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R9-delivery-11-24-30-build.md) T-DL 端点矩阵（65 端点 R9 实测 PASS） |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实/冲突（实测，带依据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试数据隔离 | F3 是首个**大规模业务写接口**阶段：报名/取消/签到/评价/通知已读删除均落库；写接口不触发 F1 DV-F1-02 的口令类安全钩子（钩子拦截的是明文凭据命令）；夹具约定 `fx`/`FX` 前缀 + 逻辑删除（根 plan §2.4）；当前基线 user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426（F2-T11） | 零 DDL、零物理删除、不执行 `sql/create_table.sql`；**业务造数优先走 API**（fx 发起人账号调 `/activity/add` 造活动、fx 学生账号调 signup/checkin/feedback、admin 账号调 `/notification/send` 与 `/studentCredit/grant` 造通知与学分），仅当钩子拦截或接口造数不可行时退化为 SQL 夹具（先例 DV-F1-02，经本 plan 批准授权）；保留账号 id=1/2/4/5 与种子活动/分类不触碰；证据落 `target/fx-http/`（`F3-` 前缀）；不停 MySQL/Redis；`operation_log` 只增允许 |
| **D-1** | TabBar 引入与否与页面清单 | 根 plan §11-4「F3 起评估引入 TabBar」；F2 build §10-3 建议 F3 起引入；F3 学生端页面约 7 个，靠 mine 页按钮跳转层级过深；`pages.json` 当前 4 页无 tabBar；uni-app tabBar 双端原生支持（H5 + MP） | **引入原生 TabBar（4 项）**：活动列表（`pages/activity/index`，启动页）、我的报名（`pages/my-signups/index`）、通知（`pages/notification/index`）、我的（`pages/mine/index`，F2 已有）；`pages.json` 首项改为活动列表、注册 tabBar 与全部新页；F0 探针页保留注册但**不再是启动页**，入口改挂在 mine 页（能力不回退）；签到/详情/评价/学分等二级页用 `navigateTo` 进入，不放 tabBar |
| **D-2** | 分页/列表逻辑复用方式 | 6 个列表页（活动/我的报名/签到(只读不接)/评价/学分/通知）分页结构一致（`current/pageSize` + `Page<T>.records/total`）；根 plan §3.3-6「列表组件复用同一分页 hook」 | 新增 `src/hooks/usePagedList.ts`：入参 fetch 函数 + 初始查询，暴露 `list/loading/finished/refresh/loadMore/query`；下拉刷新（`onPullDownRefresh`）与触底加载（`onReachBottom`）接入；页面禁止各自手写分页状态机 |
| **D-3** | 签到交互形态（手输码 vs 扫码） | 根 plan §4 F3「签到（动态码/扫码）」；后端仅 `POST /activityCheckIn/do`（`CheckInRequest{activityId, code(6位), location?}`），**无扫码端点**——「扫码」= 前端 `uni.scanCode` 读二维码内容得到 code 后仍调 `do`；`uni.scanCode` 仅小程序支持 | **手输 6 位动态码为主路径（双端）**；`#ifdef MP-WEIXIN` 增加扫码按钮（`uni.scanCode` 解析出 code 回填后走同一 `doCheckIn`）；H5 不提供扫码（无能力）；签到入口从「我的报名」与活动详情进入，需 `status=1/3`（已报名/已签到）的报名记录上下文 |
| **D-4** | 评价图片（`images`）与上传取数 | `FeedbackAddRequest.images` 为 string（逗号分隔或 JSON，前端开发文档 §6.7 明示「需与后端确认」）；COS 未配置时上传一律 `50000`（§8）；F3 门禁只要求「上传在 COS 未配置时正确提示 50000」+「头像上传双端可用」 | **评价图片入口本轮隐藏**（`v-if="false"` + 注释），`images` 提交空串；格式确认与图片上传接入顺延（登记遗留）；头像上传在 mine 页实装（`uni.chooseImage` → `uploadFile(filePath, 'user_avatar')`，`modules/file.ts` F0 已就绪），预期 COS 未配置返回 `50000` 正确提示——这同时构成 G-F3-3 证据；头像上传正向留 F6 COS 注入后复验 |
| **D-5** | 业务错误码分层处理 | F3 负向码集中在 40310–40319、50002（前端开发文档 §3.5）；F2 `auth.ts` 仅覆盖鉴权码（40100/40101/40330/40331/40337）；`http.ts` 40100 清 token 行为不变 | `handleAuthError` 继续管鉴权码；**业务码页面内处理**：40311/40315/40318 → `errorToast` + 局部刷新列表/详情；40312/40313/40314/40316/40317/40319/40310 → `errorToast`（用后端 message）；40317 追加「重新获取」引导；50002 → 单次退避重试（800ms）再失败才提示；其余走 `errorToast` 默认分支。不新增全局拦截器 |
| **D-6** | 学分数据来源（F4 端点借用于造数） | `/studentCredit/grant` 是发起人/admin 端点（F4 范围）；但学分页需非空数据验证分页与汇总展示；credit 基线=0 | 造数用 **admin 账号调 API** `/studentCredit/grant`（对 fx 活动）生成 fx 学生学分记录，前端页面只读消费（my/list/summary）；grant 的**管理端页面**仍归 F4，本轮仅借接口造数；若钩子拦截则退化 SQL 夹具（D-0） |
| **D-7** | 通知夹具来源 | notification 基线 426 条均为存量用户数据（不可触碰）；fx 学生名下通知为 0；`/notification/send` 为 admin 端点（F4 范围管理页归 F4） | 同 D-6 口径：admin 账号调 API `/notification/send` 给 fx 学生发 2–3 条通知（不同 notifyType/isRead 组合）；fx 通知读/已读/删除操作只影响 fx 行；阶段末 fx 通知逻辑删除，活跃计数回 426 |
| **D-8** | 本次不做范围（防蔓延） | 根 plan §8.3 / F2 D-8 | 不做管理端/发起人页面与交互（F4：活动创建/编辑/审核/取消/统计、报名审核与名单导出、签到码/补签/作废、学分发放页、通知群发页、看板、审计、用户管理）；不做导出落盘 `utils/export.ts`（F4，`requestBinary` 已就绪但不接 UI）；不做评价图片上传实装（D-4）；不引入 Pinia/UI 组件库/测试框架/eslint；不改后端（含配置文件）、不重跑 `gen:api`、不 `git commit` |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标

1. 实现学生端可用闭环页面（双端）：活动列表/详情（含 `registered` 标记）、报名/取消/我的报名、签到（手输码 + MP 扫码）、评价（提交/覆写 + 公开聚合 `FeedbackPageVO`）、学分（我的分页/汇总）、通知（分页/未读/已读/删除）、头像上传入口。
2. 复用 F2 鉴权资产：所有业务页 `onLoad` 调 `requireLogin()`；40100 清态跳登录、40101 不涉及（F3 端点均为登录用户态）；token 真值只在 `tokenStore`。
3. 引入原生 TabBar（4 项）与 `usePagedList` 分页 hook，建立空态/加载态/错误态页面规范。
4. 以可复核证据通过 G-F3 门禁（双端正向 + 关键负向 + 上传 50000 提示），并回写《前端开发文档》与根 plan。

### 1.2 G-F3 出口判据（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G-F3-1** | 覆盖端点双端正向通过：`GET /activityCategory/list`、`POST /activity/list/page/vo`（含 `registered`）、`GET /activity/get/vo`、`POST /activitySignUp/add|cancel|my/list/page/vo`、`POST /activityCheckIn/do`、`POST /activityFeedback/add|my/list/page/vo|list/page/vo`、`POST /studentCredit/my/list/page/vo` + `GET /studentCredit/my/summary`、`POST /notification/list/page/vo|read|read/all|delete` + `GET /notification/unread/count` 在 H5 dev 与 MP 模拟器各跑通一轮 | `F3-T02-activity-*.txt`、`F3-T03-signup-*.txt`、`F3-T04-checkin-*.txt`、`F3-T05-feedback-*.txt`、`F3-T06-credit-*.txt`、`F3-T07-notification-*.txt`（各含 h5/mp 两份页面快照 + 响应摘要） |
| **G-F3-2** | 关键负向通过：`40313` 报名已满、`40314` 重复报名、`40316` 重复签到、`40317` 签到码错误/过期、`40312` 非报名时间——各返回后端 message 且页面态不损坏（可继续操作） | `F3-T03-signup-neg-*.txt`、`F3-T04-checkin-neg-*.txt`（H5 + MP） |
| **G-F3-3** | 上传在 COS 未配置时正确提示 `50000`（mine 页头像上传触发，双端） | `F3-T08-upload-*.txt`（请求链路 + toast 快照；COS 正向留 F6） |
| **G-F3-4** | 头像上传双端可用：`uni.chooseImage` → `uni.uploadFile`（`name=file` + `biz=user_avatar` + `X-Login-Token`）调用链路双端走通（失败态即 50000 提示）；小程序 `uploadFile` 合法域名就绪后 F6 复验 | `F3-T08-upload-*.txt` + 源码扫描（uploadFile 仅在 `modules/file.ts`） |
| **G-F3-5** | 回归判据（本轮新增）：`vue-tsc --noEmit` 0 error；`build:h5` 与 `build:mp-weixin` 成功；`src/**` 零 `process.env`；`src/api/generated` 未改（SHA256 与 F1 基线一致）；F0 探针页 5 按钮 + F2 登录/守卫能力不回退；页面无越界 `uni.request`（仅 `http.ts`/`modules/file.ts`） | `F3-T09-type-check.log`、`F3-T09-build-*.log`、`F3-T09-scan.txt`、`F3-T09-generated-sha.txt`、`F3-T09-regress.txt` |

> 任一判据未达成必须在 build §0 如实标注；未达成不得进入 F4。

### 1.3 明确不在本阶段范围（防蔓延）

- 发起人/管理端全部页面与交互（F4）；导出分端落盘（F4）；活动创建/编辑/审核/取消/统计页（F4）。
- 评价图片上传实装与 `images` 格式确认（D-4 遗留）；`getPhoneNumber`/真实 wx code/隐私协议（F6）。
- Pinia 升级、UI 组件库、测试框架、eslint；后端任何改动、重跑 `gen:api`、`git commit`。
- 管理端借接口造数（D-6/D-7）不建页面、不留 UI 入口。

---

## 2. 现状核对结论（2026-12-21 实测，事实与设计分离）

### 2.1 仓库 / 环境 / Git / 进程

| 项 | 实测事实 |
| --- | --- |
| Git | HEAD `3173ee8`（`docs: 补充 P0-03 Git 基线已完成记录`）；`git status --short` 149 行（含 F0/F1/F2 未提交产物）；未 commit |
| 工具链 | Node v24.23.0 / npm 11.21.3；`@dcloudio/* 3.0.0-alpha-5020720260921001`、vue 3.4.21、vite 5.2.8、TS strict；无 pinia、无 UI 库 |
| 进程/端口 | 8101 未 LISTENING（jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B，2026-12-18 14:04）；MySQL 3306 存活；**Redis 6379 未监听**（DV-F2-01 同因：后台进程不持久；build 启动时重启并记录 DBSIZE 基线） |
| 数据基线 | F2 收尾对账（F2-T11）：user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；operation_log 452（基线 449，只增）；fx/wx 夹具已逻辑删除、Redis key 已显式 DEL |
| 证据目录 | `target/fx-http/` 现有 F0 31 个 + F1 34 个 + F2 24 个证据文件 |

### 2.2 前端代码盘点（可复用资产，带路径）

| 资产 | 事实 |
| --- | --- |
| API 模块（F1） | 12 模块 65 端点全就绪：`activity.ts`（`getActivityVO`/`listPublicActivityVOByPage`/`listMyActivityVOByPage` 等 11）、`signUp.ts`（`addSignUp`/`cancelSignUp`/`listMySignUpVOByPage`/`exportSignUp` 等 6）、`checkIn.ts`（`getCheckInCode`/`doCheckIn` 等 5）、`credit.ts`（`listMyCreditVOByPage`/`getMySummary`/`exportCredit` 等 5）、`feedback.ts`（`addFeedback`/`listMyFeedbackVOByPage`/`listFeedbackVOByPage`→`FeedbackPageVO`/`deleteFeedback` 4）、`notification.ts`（`listNotificationVOByPage`/`getUnreadCount`→string/`readNotification`/`readAllNotifications`/`deleteNotification` 等 6）、`file.ts`（`uploadFile(filePath, biz)`，uni.uploadFile + token 注入 + 解包）、`activityCategory.ts`（list）、`user.ts`/`wx.ts`（F2 已用） |
| 状态/工具（F2） | `src/stores/user.ts`（profile/role/needBind/restored + restore/setLogin/clear）；`src/utils/auth.ts`（`requireLogin`/`requireRole`/`handleAuthError`）；`src/utils/notify.ts`（errorToast/successToast）；`src/api/http.ts`（token 注入/code===0 解包/40100 清 token/requestBinary） |
| 页面 | `pages.json` 4 页：index（F0 探针，启动页）、login、wx-login、mine；mine 页有当前用户/登出 |
| 类型 | 生成模型全齐：`ActivityVO`（含 `registered`、`remainingParticipants`）、`SignUpVO`、`CheckInCodeVO`/`CheckInRequest`、`FeedbackVO`/`FeedbackPageVO`（avgScore/totalCount/scoreDistribution）、`CreditVO`/`CreditSummaryVO`、`NotificationVO`；ID/计数 string、日期 string、状态 number |
| 缺口 | 无业务页（活动/报名/签到/评价/学分/通知 0 页）；无 `hooks/`（分页 hook）；无 tabBar 配置；无日期/状态文案映射工具（枚举→text：`statusText`/`notifyTypeText` 后端已给，前端仅补状态色映射）；mine 页无头像上传入口 |

### 2.3 后端接口事实（只读，不改；详见前端开发文档 §5–§8）

| 项 | 事实 |
| --- | --- |
| 活动 | `POST /activity/list/page/vo`（匿名，`ActivityQueryRequest`：分页+keyword/categoryId/status/organizerId/startTime 区间）→ `Page<ActivityVO>`；`GET /activity/get/vo?id=`（匿名）→ `ActivityVO`（`registered` 当前登录用户是否已报名）；分类 `GET /activityCategory/list`（匿名） |
| 报名 | `POST /activitySignUp/add`（`SignUpAddRequest{activityId, remark}`）→ id；`cancel`（`IdRequest`）→ boolean；`my/list/page/vo` → `Page<SignUpVO>`；负向：40312 非报名时间 / 40313 已满 / 40314 重复 / 40315 状态无效；状态枚举 0 待审核/1 已报名/2 已取消/3 已签到/4 爽约/5 驳回 |
| 签到 | `POST /activityCheckIn/do`（`CheckInRequest{activityId, code(6位), location?}`）→ boolean；负向 40316 重复 / 40317 码错或过期；`GET /activityCheckIn/code` 为发起人端点（F4，学生端不调）；签到枚举 1 扫码/2 手动/3 定位/4 补签、状态 1 正常/2 迟到/3 补签/4 无效 |
| 评价 | `POST /activityFeedback/add`（`FeedbackAddRequest{activityId, score:int, content, images:string}`，覆写返回原 id）→ id；`list/page/vo`（`activityId` 必填，匿名）→ `FeedbackPageVO`（+avgScore/totalCount/scoreDistribution 固定 5→1 五档补零）；`my/list/page/vo`；负向 40318 活动未结束 / 40319 重复（当前实现覆写通常不触发）；`images` 格式待确认（D-4） |
| 学分 | `POST /studentCredit/my/list/page/vo`（`CreditQueryRequest`）→ `Page<CreditVO>`；`GET /studentCredit/my/summary` → `CreditSummaryVO`（totalCredit/totalCount/typeList）；creditType 枚举 second_class/comprehensive/volunteer |
| 通知 | `POST /notification/list/page/vo`（分页+notifyType/isRead:int）→ `Page<NotificationVO>`；`GET /notification/unread/count` → Long(string)；`read`（IdRequest）/`read/all` → 更新条数/`delete`（DeleteRequest）；notifyType 枚举 system/activity/audit/signUp/checkIn/credit |
| 上传 | `POST /file/upload`（multipart：`file` + `biz=user_avatar|activity_cover|activity_feedback`）；头像 ≤1MB、后限 jpeg/jpg/svg/png/webp；COS 未注入 → `50000`「上传失败」；`COS_HOST` 占位 `https://yupi.icu` |
| 通用 | 成功判定 `code===0`；ID string；日期 `yyyy-MM-dd HH:mm:ss` 字符串直显；分页 `current/pageSize` 默认 1/10；50002 并发冲突退避重试 |

### 2.4 上游交接接收（F2 build §10）

| 上游结论 | F3 接收口径 |
| --- | --- |
| `stores/user.ts` + `utils/auth.ts` 可直接复用 | 业务页 `onLoad` 调 `requireLogin()`；catch 交 `handleAuthError`；不新增全局拦截 |
| 鉴权口径：双端统一 `X-Login-Token`；40100 清态跳登录 | `http.ts` 行为不改；`40101` 本轮不涉及（学生端点均为登录态，无 admin 端点调用 UI） |
| 页面清单：F2 3 页 + 探针页入口；F3 起建议引入 TabBar | 采纳为 D-1：原生 tabBar 4 项，探针页改挂 mine 入口 |
| F2 遗留：真实 code/手机号（F6）、appid（D-7）、Pinia 评估 | 继续挂 F6/后续；本轮不动 |
| fx 夹具范式 + stub code 格式可复用 | D-0 造数沿用；登录用 fx 学生账号（SQL 夹具 + Redis token 范式，DV-F1-02 先例） |

---

## 3. 技术方案

### 3.1 页面与导航（D-1）

```
src/pages/
├── activity/index.vue          # 【tab1·启动页】活动列表：分类筛选 + 关键词 + 状态筛选；卡片含
│                               #   标题/分类/时间/地点/余位/credit；已登录显示「已报名」标记(registered)
├── activity-detail/index.vue   # 活动详情：全字段 + 报名按钮（按时间窗/余位/registered 变态）+
│                               #   取消报名 + 去签到入口 + 评价区（公开聚合 + 提交/覆写弹层）
├── my-signups/index.vue        # 【tab2】我的报名：usePagedList + statusText 徽标 + 取消报名 + 去签到
├── checkin/index.vue           # 签到页：activityId 由路由参数带入；6 位码输入 + 提交；
│                               #   #ifdef MP-WEIXIN 扫码按钮（uni.scanCode 回填 code）
├── feedback/index.vue          # 我的评价（my/list/page/vo）+ 删除（deleteFeedback）
├── credit/index.vue            # 【入口挂 mine】学分页：汇总卡（totalCredit/totalCount/typeList）
│                               #   + 明细分页（creditTypeText 徽标）
├── notification/index.vue      # 【tab3】通知：分页 + isRead 徽标 + 单条已读 + 全部已读 + 左滑/按钮删除
│                               #   + 未读数徽标（tabBar 角标，onShow 刷新）
├── mine/index.vue              # 【tab4】F2 已有，追加：学分入口、我的评价入口、头像上传（D-4）、
│                               #   F0 探针页入口（能力不回退）
└── index/index.vue             # F0 探针页（保留注册，不再是启动页）
```

- `pages.json`：首项改为 `pages/activity/index`；注册全部新页；新增 `tabBar`（color/selectedColor + icon 静态图标或文字型，双端一致）；`notification` 页 `onShow` 拉未读数设 `uni.setTabBarBadge`。
- 启动链路：`App.onLaunch` 恢复逻辑不变（F2）；tab1 活动列表匿名可看，报名/签到/评价操作触发 `requireLogin()`。
- 跳转用 `uni.navigateTo`（二级页）+ `uni.switchTab`（tab 页）；详情页参数 `?id=`。

### 3.2 分页 hook（`src/hooks/usePagedList.ts`，D-2）

```ts
export function usePagedList<T, Q extends { current?: number; pageSize?: number }>(
  fetcher: (query: Q) => Promise<PageResult<T>>,  // 包装 modules/* 的 Page_«T»_
  initQuery: Q,
) {
  const list = ref<T[]>([]); const total = ref(0)
  const loading = ref(false); const finished = ref(false)
  const query = reactive({ ...initQuery })
  async function loadPage(reset: boolean) { /* reset: current=1 替换；否则 current+1 追加 */ }
  const refresh = () => loadPage(true)      // onPullDownRefresh / onShow
  const loadMore = () => loadPage(false)    // onReachBottom
  const reload = (patch: Partial<Q>) => { Object.assign(query, patch); return loadPage(true) }
  return { list, total, loading, finished, query, refresh, loadMore, reload }
}
```

- 失败态：`errorToast` 后保留已加载数据，不清空页面；40100 交 `handleAuthError`。
- 空态组件统一：`<view v-if="!loading && list.length===0">` 文案 + （可选）操作引导。

### 3.3 关键交互与状态机

| 场景 | 方案 |
| --- | --- |
| 报名按钮态 | 详情页按 `registered`/`status`(活动 0–5)/`signUpStartTime~EndTime`/`remainingParticipants>0` 计算：可报名 / 已报名（可取消）/ 不在报名时间内（禁用+提示）/ 已满（禁用）；提交 `addSignUp` → 成功 `successToast` + 刷新详情（`registered` 翻转）|
| 取消报名 | `cancelSignUp` → 刷新详情与我的报名；40311/40315 → toast + 刷新 |
| 签到 | 入口仅对 `signUp status IN (1)`（已报名）显示；提交 `doCheckIn` → 成功后刷新报名状态（3 已签到）；40316/40317 toast（40317 提示核对动态码）；MP 扫码 `uni.scanCode` → 解析 code 回填（只取纯码内容，不自动提交，留用户确认）|
| 评价 | 详情页评价区：`listFeedbackVOByPage({activityId})`（匿名可看）+ 汇总头（avgScore 星级 + 五档分布条）；提交弹层 score 星选 1–5 + content 必填 → `addFeedback`（覆写时后端返回原 id，前端不区分）；40318 → toast + 禁用提交入口；我的评价页可删除 `deleteFeedback` |
| 学分 | 汇总卡 + 类型分项（typeList）；明细分页 `creditTypeText` 徽标；空态文案「暂无学分记录」 |
| 通知 | tab3；`isRead===0` 徽标 + 点击行 `readNotification`；「全部已读」`readAllNotifications` → 返回条数 toast；删除二次确认（`uni.showModal`）→ `deleteNotification`；onShow 刷新未读角标 |
| 头像上传 | mine 页：`uni.chooseImage(count:1)` → 尺寸/后缀前端预校验（≤1MB、jpeg/jpg/png/webp/svg）→ `uploadFile(path,'user_avatar')` → 成功 `store.setLogin` 刷新 avatar / 失败 `errorToast`（COS 未配置 → 50000 message，即 G-F3-3）|
| 50002 | 统一在页面 catch 分支：800ms 后自动重试一次，仍失败才 `errorToast`（D-5）|

- 所有列表/详情页空态、加载态（`uni.showLoading` 或骨架）、错误态三态齐全；日期字符串直显不格式化重排（根 plan §3.3-2）。

### 3.4 类型对齐与纪律（继承 F1/F2）

- 只 `import type` 生成模型（`ActivityVO`/`Page_ActivityVO_` 等）；ID 一律 string 比较/传递，禁止 `Number(id)`；状态 number 用于映射文案/色值。
- 运行时只走 `http.ts` 与 `modules/file.ts`；页面禁止直接 `uni.request`/`uni.uploadFile`（上传仅经 `modules/file.ts`）。
- 不改 `generated/`、不重跑 `gen:api`；`http.ts`/`token.ts`/`base-url.ts` 行为不改。

---

## 4. 数据、环境与清理方案

### 4.1 夹具设计（fx 前缀，API 造数优先，D-0/D-6/D-7）

| 夹具 | 造数方式 | 用途 |
| --- | --- | --- |
| fx 学生账号 ×2（`fx3a*`/`fx3b*`） | SQL INSERT（F2 范式：口令占位/BCrypt 值 + Redis 令牌夹具，DV-F1-02 先例）| 双账号场景：40313 已满（fx3b 顶掉最后名额）、registered 标记对照 |
| fx 发起人账号 ×1（`fx3o*`，userRole=user） | 同上 | 调 `/activity/add` 造 fx 活动（审核走 admin API 或 `needAudit=0`） |
| fx 活动 ×3（`[FX3]` 标题前缀） | API `/activity/add`（fx 发起人 token）：①「报名开放中」maxParticipants=2、needAudit=0；②「未开始报名」signUpStart 在未来 → 40312；③「已结束」status/时间窗过去 → 签到 40317、评价正向与 40318 对照用 ①/③ | 列表筛选、详情、报名、签到、评价 |
| fx 报名/签到/评价 | API：fx3a 报名①/③ → doCheckIn(①用正确码——**签到码需 fx 发起人调 `GET /activityCheckIn/code` 获取**，学生端页面不提供该入口，仅造数用) → addFeedback(③) | 正向 + 40314/40316/40317 负向 |
| fx 通知 ×3 | admin 账号 API `/notification/send` 给 fx3a（不同 notifyType/isRead 组合） | 通知页读/已读/删除 |
| fx 学分 ×1 | admin 账号 API `/studentCredit/grant`（fx3a 对 fx 活动①，creditType=second_class） | 学分页非空验证 |

- 安全钩子拦截 API 造数时退化为 SQL 夹具（先 SELECT 计数 → INSERT 带 fx 前缀 → 阶段末逻辑删除），登记 DV。
- 所有登录取证只记 token 存在性/长度，口令仅内存流转（F2 D-7 口径）。

### 4.2 环境与启动

- jar 现存不重新打包：默认 profile 起服务（wx 关闭不影响 F3——本轮无 wx 专属端点）；**先重启 Redis**（6379，DV-F2-01 同因）并记录 DBSIZE 基线。
- H5：`npm run dev:h5` + 浏览器自动化（页面快照文本）；MP：`npm run dev:mp-weixin` + 微信开发者工具模拟器（截图 + 快照，F2 DV-F2-03 读数限制以截图为主）。
- 上传负向即门禁态：COS 凭据不注入，`50000` 为**期望结果**（G-F3-3）。

### 4.3 清理与对账

- 顺序：停 jar（8101 FREE）→ fx 业务数据逻辑删除（sign_up/check_in/feedback/notification/credit_record/activity，均带 `id IN (fxIds)` + 前缀条件，先 SELECT 后 UPDATE，记录影响行数）→ fx 用户逻辑删除（`userAccount LIKE 'fx3%'`）→ Redis 显式 `DEL` fx token/签到码/会话键（禁 FLUSHDB，记 DBSIZE 前后）。
- 对账：活跃计数回基线（user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426）；`operation_log` 只增（记入口值与终态值）；MySQL/Redis 保持存活。
- 凭据复扫：`target/fx-http/F3-*` 与 `caspUniapp/**` 口令/token 字面值 0 命中。

---

## 5. 测试与取证计划

F3 不引入测试框架；验证 = 页面自动化（H5 浏览器快照 + MP 模拟器截图）+ API 造数响应摘要 + 静态核对 + 回归。证据目录 `target/fx-http/`，文件名 `F3-` 前缀。

| 编号 | 场景 | 动作 | 期望 | 证据 |
| --- | --- | --- | --- | --- |
| T-F3-00 | 基线 | node/npm、git HEAD/status、8101/3306/6379（Redis 重启记录）、jar、DB 计数、Redis DBSIZE、src 清单 | 与 §2 一致 | `F3-T00-baseline.txt` |
| T-F3-01 | 静态核对 | 扫描 `src/**` 无 `process.env`/越界 `uni.request`/`uni.uploadFile`（仅 file.ts）/`document.cookie`；generated SHA 与 F1 一致 | 0 命中 / SHA 一致 | `F3-T01-scan.txt`、`F3-T01-generated-sha.txt` |
| T-F3-02 | 活动列表/详情（双端） | tab1 列表（分类/关键词/状态筛选 + registered 标记）→ 详情全字段 | 分页/筛选正确、registered 与夹具一致 | `F3-T02-activity-{h5,mp}.txt` |
| T-F3-03 | 报名正/负向（双端） | fx3a 报名①成功→列表/详情 registered=true→我的报名可见→取消；fx3a+fx3b 报满②→第 3 次 40313；重复报名 40314；报②（未开始）40312 | 各码 message 正确、页面态不损坏 | `F3-T03-signup-{pos,neg}-{h5,mp}.txt` |
| T-F3-04 | 签到正/负向（双端） | 发起人取①动态码→fx3a 手输码 doCheckIn 成功→状态 3；重复签到 40316；错码 40317；MP 扫码回填链路 | 正向 + 负向 + 扫码回填截图 | `F3-T04-checkin-{pos,neg}-{h5,mp}.txt` |
| T-F3-05 | 评价（双端） | fx3a 对③提交评价→公开聚合 avgScore/distribution 正确→覆写提交返回原 id→我的评价删除；对①（未结束）提交 40318 | 聚合字段与分布五档正确 | `F3-T05-feedback-{h5,mp}.txt` |
| T-F3-06 | 学分（双端） | 学分页汇总卡 + 明细分页（fx 夹具 1 条） | summary 与 list 一致 | `F3-T06-credit-{h5,mp}.txt` |
| T-F3-07 | 通知（双端） | tab3 列表 + 未读角标→单条已读→全部已读→删除；角标同步 | 条数/角标/状态流转正确 | `F3-T07-notification-{h5,mp}.txt` |
| T-F3-08 | 上传（双端） | mine 页头像上传（≤1MB png）→ `50000` 提示；超大/非法后缀前端预校验拦截 | 50000 message 正确；预校验生效 | `F3-T08-upload-{h5,mp}.txt` |
| T-F3-09 | 守卫/回归 | 未登录点报名→跳登录；40100 清态跳登录；type-check + 双端 build + F0 探针 5 按钮 + F2 登录/登出回归 | 0 error / EXIT=0 / 能力不回退 | `F3-T09-{type-check,build-h5,build-mp,regress}.*` |
| T-F3-10 | 清理对账 | 停 jar、fx 逻辑删除、Redis DEL、DB 计数、operation_log 对账、凭据复扫 | 8101 FREE、基线一致、凭据 0 | `F3-T10-{cleanup,reconcile,env-final,cred-scan}.txt` |

> MP 模拟器读数受限（DV-F2-03）以截图 + H5 快照双轨取证；浏览器自动化截图不可用时以页面快照文本 + 响应摘要为证（F0 同口径）。

---

## 6. 风险、回滚与偏差管理

| 风险 | 影响 | 缓解 |
| --- | --- | --- |
| Redis 未监听（DV-F2-01 复现） | 登录/签到码/token 全链路不可用 | build 前重启并记 DBSIZE 基线；登录态取证依赖 token 通道，必须先确认存活 |
| 业务写接口触发安全钩子（DV-F1-02 泛化） | API 造数/页面取证被拦截 | D-0 退化 SQL 夹具通道（已预授权）；登记 DV |
| `images` 格式未确认（§6.7） | 评价图片无法接入 | D-4：本轮隐藏图片入口、提交空串；格式确认登记遗留（F4 或契约变更流程） |
| 签到码获取需发起人端点（`/activityCheckIn/code`） | 学生端取证需造数侧配合 | 造数用 fx 发起人 token 调 code（页面不提供入口）；code TTL 与 `expireTime` 硬过期需在取证时即时取用 |
| tabBar 改启动页破坏 F0/F2 回归 | 探针/登录能力回退 | G-F3-5 明确回归项；探针页保留注册 + mine 入口；`App.onLaunch` 恢复逻辑不动 |
| MP `uni.scanCode` 模拟器受限 | 扫码链路无法模拟器验证 | 扫码为增强路径，主路径手输码双端必测；扫码真机验证并入 F6 §6.3（与真机项同批），build 如实标注 |
| 分页 hook 状态机缺陷（追加/刷新竞态） | 列表重复/丢页 | hook 内串行化（loading 期间忽略触发）；下拉刷新强制 current=1 |
| 凭据/口令入证据 | 红线违规 | 只记存在性/长度；收尾复扫 0 命中 |
| 范围膨胀（提前做 F4 管理页/导出） | 阶段失焦 | D-8 + §1.3；task 逐条对照 |

**回滚点**：新增页面/hooks/tabBar 配置删除即回滚；`pages.json`/`mine` 页改动可 git diff 对账还原；数据仅 fx 逻辑删除（无需物理回滚）；Redis 仅显式 DEL；jar 停止即可。不 commit。

**偏差通道**：统一编号 `DV-F3-NN`，登记在 build §9（现象/证据 → 根因 → 修改文件与行为 → 回归与未重放边界），必要时回写根 plan §2.3/§12。预留：安全钩子退化 SQL 夹具、Redis 重启、MP 扫码/读数受限、`images` 格式确认顺延、截图不可用改快照。

---

## 7. 验收命令与证据清单

```powershell
# 环境与基线（仓库根）
node -v; npm -v; git log --oneline -3; git status --short | wc -l
netstat -ano | Select-String ":8101|:3306|:6379"
# Redis 重启（DV-F2-01 同因）：启动本机 Redis 6379 并记录 DBSIZE

# 后端（不重新打包）
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
java -jar target\springboot-init-0.0.1-SNAPSHOT.jar     # 默认 profile，8101

# 前端运行态（caspUniapp/）
npm run dev:h5            # H5 浏览器自动化（快照文本）
npm run dev:mp-weixin     # 微信开发者工具模拟器（截图）
npm run type-check; npm run build:h5; npm run build:mp-weixin

# 静态核对（caspUniapp/）
Select-String -Path src\**\*.ts,src\**\*.vue -Pattern 'process.env','uni.request(','uni.uploadFile(','document.cookie'
Get-FileHash src\api\generated\**\*.ts -Algorithm SHA256   # 与 F1 基线一致

# 收尾：停 jar → 8101 FREE → fx 逻辑删除（sign_up/check_in/feedback/notification/credit/activity/user）
#       → Redis 显式 DEL → DB 对账 → 凭据复扫
```

证据目录：`target/fx-http/`（`F3-` 前缀，沿用 F2 证据规范；凭据类临时文件不入证据，收尾复扫）。

---

## 8. 对 F4（发起人/管理端）的交接备忘（plan 预判，build 定稿）

1. **可直接复用**：`usePagedList`（分页 hook）、活动列表/详情页（F4 管理入口可挂详情页发起人视角）、`modules/*` 的管理端函数（`auditActivity`/`getCheckInCode`/`grantCredit`/`sendNotifications`/`exportSignUp`/`exportCredit` 均已在 F1 封装）。
2. **导出落盘（F4 首务）**：`requestBinary` 已就绪，按根 plan §3.3-8 在 `utils/export.ts` 用 `#ifdef` 分端实现（H5 Blob+a / MP `getFileSystemManager`+`openDocument`）；登记 DV-FE-01。
3. **40101 入口隐藏**：管理页 `onLoad` 调 `requireRole('admin')`（F2 工具已备）；发起人端点（audit/statistics/code/grant）按 `organizerId===store.profile.id` 或 admin 判定入口。
4. **F3 遗留待办**：`images` 格式确认（评价图片接入）、MP 扫码真机验证（F6）、头像上传 COS 正向复验（F6）、appid 三处不一致（D-7）。
5. **夹具资产**：fx3 系列造数脚本与清理 SQL 模板（`F3-T10-*`）、fx 发起人账号取码范式。
