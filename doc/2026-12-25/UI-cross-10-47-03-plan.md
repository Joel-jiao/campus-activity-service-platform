# 前端 UI 组件化美化（跨端组件库）— Plan

| 项目 | 内容                                                                                                                                                                                                                           |
| -- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 轮次 | UI-cross-10-47-03                                                                                                                                                                                                            |
| 日期 | 2026-12-25                                                                                                                                                                                                                   |
| 阶段 | **Plan（仅方案，未改任何代码/依赖/配置）**                                                                                                                                                                                                   |
| 目标 | 用**支持 H5 + 微信小程序双端的 UI 组件库**替换 21 个页面的手写 `view/text/button/input/picker` 组件，套用 Ant Design 视觉规范，统一并美化学生端（9 页）与管理端（12 页）界面                                                                                                     |
| 范围 | 仅前端 `caspUniapp/`：`package.json` 依赖、`pages.json`（easycom）、全局样式/设计 token、通用组件、21 个 `.vue` 页面模板与样式、必要的受保护文件（已获用户授权）；不改后端 Java、`src/api/**`、`src/api/generated/**`、`stores/user.ts`、`utils/auth.ts`、tabBar 结构与业务路由；不写库；不 commit |

## 0. 本轮已确认决策（AskUserQuestion）

| 决策项   | 用户选择            | 结论                                                                                                                                                                                               |
| ----- | --------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| 平台策略  | **改用跨端 UI 组件库** | **不引入 `ant-design-vue`**。Ant Design Vue 4.x 是基于浏览器 DOM 的 Web 组件库（依赖 `document`/`window`/DOM 事件），无法在微信小程序运行时工作，且与 `plan.md` §3.1「不引入与小程序不兼容的 Web 组件库」冲突；改为选用跨端 UI 组件库 + 套用 Ant Design 视觉规范，双端同时生效 |
| 改造范围  | **分两批全量 21 页**  | 第一批：全局设施 + 学生端核心页 + 管理端模板页（9 页）验证风格与组件能力；第二批：其余 12 页补齐，最终 21 页全量统一                                                                                                                               |
| 受保护文件 | **允许修改**        | 允许按需修改 `App.vue`、`utils/notify.ts`、`pages/login/**`、`pages/wx-login/**` 等此前受保护文件（仅限 UI 展示/主题/提示适配，不改变鉴权与登录逻辑）                                                                                    |
| 主题色   | **待定，后续提供色值**   | 先沿用现有蓝紫主色（`#2563eb → #4f46e5`）作为默认 token，全部颜色集中在 `design-tokens` 一处，后续给色值后只改 token 文件                                                                                                            |

## 1. 现状（执行前核对）

- 前端技术栈：uni-app `3.0.0-alpha-5020720260921001` + Vue `3.4.21` + Vite `5.2.8` + TS strict，双端脚本 `dev:h5`/`dev:mp-weixin`/`build:h5`/`build:mp-weixin`/`type-check`；**当前零 UI 组件库依赖**（仅 `vue`/`vue-i18n`/`@dcloudio/*`）。
- 页面规模：**21 个 `.vue` 页面**（学生端 9：activity、activity-detail、checkin、credit、feedback、login、mine、notification、wx-login；管理端 12：index、dashboard、activity-manage、activity-form、activity-audit、signup-manage、checkin-manage、credit-manage、notification-send、operation-log、user-manage、category-manage）+ 1 个组件 `src/components/DateTimePicker.vue`。
- 模板现状统计（21 页）：`<view>` 414 处、`<text>` 288 处、`<button>` 72 处、`<input>` 53 处、`<picker>` 21 处、`<textarea>` 8 处、`<scroll-view>` 6 处、`<switch>` 2 处；`uni.showModal` 13 处；活动页 5 个 Tab 为横向滚动自定义表格，管理端以卡片列表 + 自定义弹层（`modal` 类 25 处）为主。
- 主题现状：`src/styles/casp-theme.scss`（2,289 行）统一配色/卡片/按钮/响应式/H5 桌面壳层（56px 导航、居中悬浮 tabBar、768/900/1024/1600/1920/2400 断点）；`src/main.ts` 引入主题；`pages.json` 无 `easycom` 配置；`src/uni.scss` 为 uni-app 默认变量。
- 约束事实：`plan.md` §3.1 样式/组件口径为「uni-ui 或项目自选，不引入与小程序不兼容的 Web 组件库」；本轮选跨端组件库与该口径一致（Build 时回写技术基线具名组件库与版本）。
- 环境观察：本机 5173（`dev:h5`）与 `dev:mp-weixin` 开发进程在运行；本机 `npm view wot-design-uni` 访问 `registry.npmjs.org` 出现 `ENOTFOUND`（网络/镜像不稳定），**安装可行性列为开工前置风险**（见 §5）。

## 2. 方案

### 2.1 组件库选型

**首选：`wot-design-uni`**（Vue3 + TS 原生 uni-app 组件库，官方支持 H5 / 微信小程序 / 支付宝等多端；组件覆盖表单、输入、选择器、弹窗、提示、标签、卡片、导航、列表等；支持通过 CSS 变量/ConfigProvider 定制主题，适合套用 Ant Design 视觉规范）。

备选与取舍：

- `@dcloudio/uni-ui`（DCloud 官方）：兼容性最稳，但视觉风格偏旧、主题定制弱，美化幅度有限；若首选库安装/兼容受阻则回落此方案。
- 自建轻量组件层：不引入第三方依赖、只重写设计 token 与通用组件；作为网络完全不可用时的兜底。
- 明确不选：`ant-design-vue` / `@ant-design/icons-vue`（Web DOM 库，小程序不可用）、Element Plus（同属 Web DOM 库）。

> 版本锁定：安装时记录 `package.json` 与 `package-lock.json` 的精确版本；Build 前先核对 `node_modules` 实际组件清单与事件/插槽契约，再落地页面改造（本 Plan 中组件名为预期清单，以实际安装版本为准）。

### 2.2 全局设施（第一批先行）

| 编号  | 设施          | 说明                                                                                                                                                                                                                                                                                                                                                                           |
| --- | ----------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| D-1 | 依赖与 easycom | `caspUniapp/package.json` 增加 `wot-design-uni`（dependencies）；`pages.json` 增加 `easycom` 规则（`^wd-(.*)` 指向库组件），保持现有 `pages`/`subPackages`/`tabBar` 不变                                                                                                                                                                                                                            |
| D-2 | 设计 token    | 新增 `src/styles/design-tokens.scss`：主色/成功/警告/错误/文本层级/背景/边框/圆角/阴影/间距/字号，默认沿用现状（主色 `#2563eb→#4f46e5`、背景 `#f4f7fb`），并在 `main.ts` 随主题引入；所有页面不再硬编码色值，主题色后续只改此文件                                                                                                                                                                                                                    |
| D-3 | 组件库主题适配     | 用 token 覆盖 wot-design-uni 主题变量（CSS 变量/全局配置），新增 `src/styles/wd-desktop.scss` 处理 H5 桌面端密度与尺寸（组件库移动优先，桌面需在现有断点上做壳层适配）                                                                                                                                                                                                                                                           |
| D-4 | 保留全局壳层      | `casp-theme.scss` 保留 H5 桌面壳层（56px 导航、居中悬浮 tabBar、容器定宽、断点栅格）与原生 tabBar 样式（原生 tabBar 不走组件库）；页面级旧规则随迁移逐页移除，第二批结束后清理残留，避免一次性删 2,289 行造成回归                                                                                                                                                                                                                                        |
| D-5 | 通用组件        | ① `src/components/CaspTable.vue`：跨端表格（横向滚动、表头、空态、操作列），供活动页 5 Tab 与管理端列表复用（组件库无完整表格能力时自建，兼容 H5/MP）；② `DateTimePicker.vue` 改基于组件库日期时间选择器，**保持 `modelValue/placeholder/disabled/update:modelValue` 契约不变**；③ 确认弹窗统一封装（替换 13 处 `uni.showModal`）；④ 通知提示：`utils/notify.ts` 保持 `errorToast/successToast` 签名不变（内部可继续走 `uni.showToast`，保证守卫/工具函数等非组件上下文跨端可用），页面内交互反馈用组件库 Toast/Message |
| D-6 | 受保护文件边界     | 允许修改 `login`/`wx-login` 页面视觉与 `App.vue`/`utils/notify.ts` 的主题/提示适配；**不得改动**登录、鉴权、token 存取、业务请求逻辑；`src/api/**`、`generated/**`、`stores/user.ts`、`utils/auth.ts` 逻辑保持不动                                                                                                                                                                                                         |

### 2.3 组件与页面映射（范式）

| 现状写法                               | 目标跨端组件/方式                                                                    |
| ---------------------------------- | ---------------------------------------------------------------------------- |
| `<button size="mini">` + 自定义 class | 组件库 Button（primary/success/warning/danger/default 与尺寸、图标），保留现有 `@click` 处理函数 |
| `<input>` / `<textarea>`           | 组件库 Input / Textarea（清除、密码、校验态、字数）                                           |
| `<picker>`                         | 组件库 Picker / 时间选择器（保留原 `range` 数据源与 change 处理）                               |
| `<switch>`                         | 组件库 Switch                                                                   |
| 自定义 `.modal` 弹层                    | 组件库 Popup / Dialog / MessageBox                                              |
| `uni.showModal` 确认                 | 组件库确认弹窗（统一圆角/按钮/遮罩）                                                          |
| 卡片列表（管理端）                          | 组件库 Card / Cell / Tag / Badge + token 布局                                     |
| 活动页 5 Tab 表格                       | `CaspTable`（保留 3 下拉筛选、5 Tab、放大镜操作与分页/触底加载逻辑）                                 |
| `view/text` 排版                     | 保留 `view/text` 结构语义（小程序兼容），样式收敛到 token 与公共类，不在页面零散写色值                        |
| 图标/操作                              | 组件库图标（放大镜、刷新、空态等），不新增二进制资源文件                                                 |

**逻辑不变原则**：不改 `<script>` 中接口调用、`usePagedList`、`onLoad/onShow/onPullDownRefresh/onReachBottom`、`requireLogin/requireRole`、错误码处理与 toast 文案；仅调整模板结构/组件 props/事件转接与样式；所有 21 页原有业务入口、按钮文案与操作路径不变。

### 2.4 分批实施

| 批次                | 页面                                                                                                                                                                                                       | 出口                                                      |
| ----------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------- |
| **Batch 1**（10 项） | 全局 D-1～D-6 + 学生端核心 5 页（activity、activity-detail、login、notification、mine）+ 管理端模板 4 页（pages-admin/index、dashboard、activity-manage、activity-form）                                                           | 组件库安装与双端构建通过；核心页视觉定稿（主题色确认/默认色）；H5 桌面与移动端实测通过；形成可复制页面范式 |
| **Batch 2**（12 页） | 学生端剩余 4 页（checkin、credit、feedback、wx-login）+ 管理端剩余 8 页（activity-audit、signup-manage、checkin-manage、credit-manage、notification-send、operation-log、user-manage、category-manage）+ `casp-theme.scss` 旧页面规则清理 | 21 页全部组件化完成；全量回归通过；双端构建通过；回写 plan.md 与前端开发文档            |

页面细节提示：

- `pages/activity/index.vue`（660 行）：3 个 picker 改组件库 Select/Filter；5 Tab 改组件库 Tabs；5 张表统一用 `CaspTable`；放大镜按钮改图标按钮；保留“我的活动”Tab。
- `pages-admin/activity-form/index.vue`（591 行）：最长表单页，Input/Select/DateTimePicker/Switch 全面替换，桌面双列布局保留。
- `pages-admin/user-manage/index.vue`（413 行）：4 处自定义 modal 改组件库弹窗。
- 其余列表页（signup/checkin/credit/notification-send/operation-log/category/audit）统一「筛选条 + 工具条 + 卡片/表格 + 分页」范式。

## 3. 验证门禁（每批必过）

| 门禁                | 标准                                                                                                                                                                        |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| G-UIKIT-1 构建      | `npm run type-check` 0 error；`npm run build:h5` EXIT=0；`npm run build:mp-weixin` EXIT=0；MP `app.json` 页面/3 项 tabBar 不变                                                    |
| G-UIKIT-2 静态边界    | 无 `ant-design-vue`/`element-plus` 等 Web DOM 库依赖；`src` 无 `document`/`window` 直接依赖；`src/api/**`、`generated/**`、`stores/user.ts`、`utils/auth.ts` 逻辑零改动；`git diff` 仅涉及声明范围内文件 |
| G-UIKIT-3 H5 功能回归 | 5173 实测：登录/登出、活动页 3 下拉 + 5 Tab、活动详情报名/取消/评价、签到、我的评价、学分、通知未读角标、mine、管理端 12 页核心操作；页面无控制台报错、无白屏、无 toast 回归                                                                   |
| G-UIKIT-4 视觉与响应式  | H5 390px 移动端 + 1440/1920 桌面端截图复核：组件风格统一、无旧样式错位/溢出/遮挡、无重复边框；主题 token 生效且后续可单点换色                                                                                            |
| G-UIKIT-5 文档与清理   | 三件套落盘 `doc/<日期>/<轮次>-plan/task/build.md`；build 文档列改动文件/组件映射/验证结果；回写根 `plan.md` 与《前端开发文档》                                                                                  |

## 4. 风险与应对

| 风险                                                        | 影响                | 应对                                                                                        |
| --------------------------------------------------------- | ----------------- | ----------------------------------------------------------------------------------------- |
| 组件库与 `@dcloudio/* alpha` + Vue 3.4.21 + Vite 5.2.8 兼容性未验证 | 构建失败或组件事件不兼容      | Task 第一步先装库 + 单页最小接入验证 + 双端 build；不通过即切备选 `@dcloudio/uni-ui` 或自建组件层（Plan 保留切换点）           |
| npm registry 访问不稳定（10:48 复核：`wot-design-uni` 与 `@dcloudio/uni-ui` 查询均返回 `getaddrinfo ENOTFOUND registry.npmjs.org`）    | 无法安装依赖            | 开工前先验证 `npm install` 可达（必要时换镜像/代理）；若长期不可达，改用 `@dcloudio/uni-ui` 或零依赖自建 token+组件方案并回写计划    |
| 21 页模板 + 2,289 行主题样式，回归面大                                 | 样式冲突、旧样式残留        | 分两批 + 逐页 `casp-theme` 规则清理；每批过 G-UIKIT 门禁再进下一批；保留现有业务脚本与关键文案                              |
| H5 桌面端组件偏大/栅格错位（组件库移动优先）                                  | 桌面观感下降            | `wd-desktop.scss` 按现有断点调整密度与宽度；桌面截图逐页验收                                                   |
| 微信小程序端真机不可自动化（既有 EXT-F6 限制）                               | 小程序视觉仅能结合模拟器/构建核验 | 保证 `build:mp-weixin` 通过且不使用 Web API；组件实现跨端由库保证；真机核验沿用既有外部前置口径                             |
| 主题色尚未提供                                                   | 视觉定稿延后            | 默认沿用现有蓝紫 token；用户提供色值后仅替换 `design-tokens.scss`，不改页面                                       |
| 受保护文件授权放开后误改业务逻辑                                          | 登录/鉴权回退           | Build 时对 `App.vue`、`login/wx-login`、`notify.ts` 做 diff 审查：仅允许模板/样式/提示实现变化，鉴权与 token 逻辑零变化 |

## 5. 不做范围

- 不引入 `ant-design-vue`/`@ant-design/icons-vue`/Element Plus 等 Web DOM 组件库。
- 不改后端 Java、SQL、配置、`src/api/**`、`src/api/generated/**`；不重跑 `gen:api`。
- 不改路由结构、tabBar 3 项、`stores/user.ts`、`utils/auth.ts` 逻辑。
- 不做原生 tabBar 的自定义组件替换（继续用 uni-app 原生 tabBar + 现有悬浮胶囊样式）。
- 不做主题色最终定稿（等用户提供色值）、不做暗色模式、不做多语言扩展。
- 不执行 `git commit`。

## 6. 交付物与下一步

- 本轮（Plan）：仅本文件 `doc/2026-12-25/UI-cross-10-47-03-plan.md`，无代码改动。
- 评审通过后进入 **Task**：拆出 T1（依赖安装/easycom/token/组件库验证）→ T2（Batch 1 页面）→ T3（Batch 2 页面）→ T4（回归/清理）→ T5（文档回写）任务书。
- 再进入 **Build**：按 Task 改代码并取证，落盘 `-build.md` 并回写根 `plan.md`（表头版本、前端基线、§3.1 技术选型具名组件库、§10 看板、§11、§12 变更记录）与《前端开发文档》。

用户色值提供：

前端色彩体系的核心是克制：大面积中性背景搭配单一蓝色强调色，通过黑白灰的明暗交替来衬托产品本身。  一、核心色值 主色与背景 纯黑 #000000：沉浸式 Hero 主视觉、高戏剧张力的产品章节 苹果浅灰 #f5f5f7：功能展示带、交替章节背景（略带蓝调） 纯白 #ffffff：零售/产品列表页背景、深色背景上的文字 近黑墨色 #1d1d1f：浅色背景上的主文本、深色按钮填充（比纯黑略暖，阅读更舒适） 交互蓝色（界面中唯一的彩色） 苹果蓝 #0071e3：主 CTA 按钮填充、焦点环 链接蓝 #0066cc：正文行内链接（比苹果蓝略深，提升可读性） 亮蓝 #2997ff：深色背景上的链接（对比度更高） Hover 态 #0077ed：按钮悬停时提亮而非压暗 文本与中性灰 次级文本 #6e6e73：辅助说明、元数据 分隔线/边框 #d2d2d7，更轻的可用 #e8e8ed 深灰过渡 #424245  二、深色表面层级 深色场景并非只用纯黑，还有一组石墨色做分层：#272729、#262629、#28282b、#2a2a2c，用于深色卡片、控件分组的抬升层级。  三、落地建议 可直接用 CSS 变量管理： css :root {   bg: #ffffff;   surface: #f5f5f7;   fg: #1d1d1f;   muted: #6e6e73;   accent: #0071e3;   accent-hover: #0077ed;   accent-active: #0066cc;   border: #d2d2d7; } 关键细节： 1. 白底正文别用纯黑，用 #1d1d1f 才有"苹果味"的暖意 2. 深浅章节交替是标志性节奏：黑色 Hero → 浅灰区块 → 白色功能区 3. 避免高饱和装饰色，彩色几乎只留给蓝色交互元素
