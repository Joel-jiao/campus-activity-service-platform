# 前端 UI 组件化美化（跨端组件库）— Task

> 对应 Plan：[UI-cross-10-47-03-plan.md](./UI-cross-10-47-03-plan.md)
> 约束：仅前端 `caspUniapp/`；不改后端 Java/SQL/配置、`src/api/**`、`src/api/generated/**`、`stores/user.ts`、`utils/auth.ts` 逻辑；不改路由与 tabBar 3 项；不引入 `ant-design-vue`/Element Plus 等 Web DOM 库；不写库；不 commit。受保护文件（`App.vue`、`utils/notify.ts`、`pages/login/**`、`pages/wx-login/**`）已获授权，仅限 UI/主题/提示适配。

## T0 开工前置检查

- [x] T0.1 核实依赖可安装性：`npm view wot-design-uni`（本机 `registry.npmjs.org` 对 `wot-design-uni` 与 `@dcloudio/uni-ui` 均返回 `ENOTFOUND`，需先确认网络/镜像/代理可用，必要时切换镜像）。
- [x] T0.2 若仍不可达：与用户确认切换备选方案（`@dcloudio/uni-ui` 或零依赖自建 token + 组件层），并在 build 文档登记方案变更。
- [x] T0.3 记录 Node/npm 版本、最终锁定依赖版本、既有 5173 与 `dev:mp-weixin` 进程状态（不终止用户进程）。

## T1 全局设施（Batch 1 前置）

- [x] T1.1 `caspUniapp/package.json` 增加 `wot-design-uni`（dependencies）并安装，锁定版本（同步 `package-lock.json`）。
- [x] T1.2 `caspUniapp/src/pages.json` 增加 `easycom` 规则（`^wd-(.*)` 指向库组件）；核对 `pages`/`subPackages`/`tabBar` 3 项（活动/通知/我的）未变。
- [x] T1.3 新增 `src/styles/design-tokens.scss`：主色默认沿用 `#2563eb → #4f46e5`、背景 `#f4f7fb` 等 token（成功/警告/错误/文本/边框/圆角/阴影/间距/字号），`main.ts` 引入；主题色待用户提供后仅改此文件。
- [x] T1.4 新增 `src/styles/wd-desktop.scss`（H5 桌面断点 768/900/1024/1600/1920/2400 下的组件密度与尺寸适配）及组件库主题变量覆盖（与 token 对齐）。
- [x] T1.5 通用组件：新增 `src/components/CaspTable.vue`（跨端表格：横向滚动/表头/空态/操作列）；新增统一确认弹窗封装（承载原 `uni.showModal` 确认场景）；改造 `src/components/DateTimePicker.vue` 基于组件库选择器并保持 `modelValue/placeholder/disabled/update:modelValue` 契约不变。
- [x] T1.6 `src/utils/notify.ts` 对外签名保持 `errorToast/successToast` 不变（内部按需适配，保证非组件上下文跨端可用）。
- [x] T1.7 最小接入冒烟：选 1 页验证组件渲染、v-model、事件回调与样式加载；`type-check`/`build:h5`/`build:mp-weixin` 通过后再进入 T2（验证代码随 T2 落地，不保留临时文件）。

## T2 Batch 1 页面（学生端核心 5 页 + 管理端模板 4 页）

- [x] T2.1 学生端 `pages/activity/index.vue`：第一行 3 个 `picker` → 组件库选择器、第二行 5 Tab → 组件库 Tabs、5 张表 → `CaspTable`、放大镜操作 → 图标按钮；保留 3 下拉筛选、5 Tab、`我的活动`、分页/触底加载逻辑。
- [x] T2.2 学生端 `pages/activity-detail/index.vue`：详情 25 字段展示、报名/取消/评价弹层与操作按钮组件化；保留五态报名逻辑与评价聚合。
- [x] T2.3 学生端 `pages/login/index.vue`：账号/口令表单与按钮组件化、提示样式统一；登录/token/跳转逻辑与错误码处理不变。
- [x] T2.4 学生端 `pages/notification/index.vue`：分页列表、已读/删除确认、全部已读、未读角标组件化；保留 `NOTIFICATION_TAB_INDEX=1` 与 `onShow` 逻辑。
- [x] T2.5 学生端 `pages/mine/index.vue`：个人信息卡、操作按钮组（刷新/头像/学分/评价/工作台/登出）组件化；业务流程与头像预校验规则不变。
- [x] T2.6 管理端 `pages-admin/index/index.vue`、`pages-admin/dashboard/index.vue`：菜单入口与指标卡组件化，权限与跳转逻辑不变。
- [x] T2.7 管理端 `pages-admin/activity-manage/index.vue`、`pages-admin/activity-form/index.vue`：筛选条/工具条/卡片列表/统计展开/长表单（Input/Select/DateTimePicker/Switch）组件化；保留 14 表单字段、校验、只读/锁定态与提交逻辑。
- [x] T2.8 Batch 1 出口：`type-check` EXIT=0、双端 build EXIT=0；H5 5173 实测 9 页 + 未迁移页无回退；390/1440/1920 截图复核；MP `app.json` 页面与 tabBar 不变；偏差登记到 build 文档。

## T3 Batch 2 页面（剩余 12 页 + 旧样式清理）

- [x] T3.1 学生端 `checkin`、`credit`、`feedback`、`wx-login` 4 页组件化；`wx-login` 仅 UI/提示样式，不改小程序登录链路、降级提示与 `#ifdef` 逻辑。
- [x] T3.2 管理端 `activity-audit`、`signup-manage`、`checkin-manage`、`credit-manage` 4 页组件化（自定义 `modal` 弹层 → 组件库弹窗，保留导出一致性）。
- [x] T3.3 管理端 `notification-send`、`operation-log`、`user-manage`、`category-manage` 4 页组件化（`user-manage` 4 处自定义弹层替换；保留权限/导出/通知校验逻辑）。
- [x] T3.4 清理 `src/styles/casp-theme.scss` 中已迁移页面的旧规则，保留：H5 桌面壳层（56px 导航/居中悬浮 tabBar/容器定宽/断点栅格）、原生 tabBar、登录页必要覆盖、uni-app 基础布局；删除前 grep 确认类名无引用。
- [x] T3.5 全量 21 页静态复核：无残留旧 `.modal` 自定义弹层、无未迁移的 `picker`（合理保留项逐条登记）、页面内硬编码主题色值收敛至 token。

## T4 全量回归与验收

- [x] T4.1 `npm run type-check` 0 error；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0；MP `app.json` 主包 9 页 + 分包 12 页 + tabBar 3 项。
- [x] T4.2 静态边界：`package.json` 无 `ant-design-vue`/`element-plus`/`vant`；`src` 无 `document`/`window` 直接依赖；`api/**`、`generated/**`、`stores/user.ts`、`utils/auth.ts` 逻辑零 diff；`git diff --stat` 文件清单在范围内（含受保护文件改动说明）。
- [x] T4.3 H5 功能回归（5173）：学生 `2023010101` 登录→活动 3 下拉 + 5 Tab（活动预告/可参加活动/我的活动/综测/活动分数）→详情报名/取消/评价→签到→我的评价→学分→通知未读/角标（落通知 tab）→mine；管理端 `admin` 12 页核心操作；控制台无报错、无白屏、无 toast/角标回归。
- [x] T4.4 视觉验收：390×844 移动端 + 1440×900 / 1920×1080 桌面端关键页截图；组件风格统一、无溢出/遮挡/重复边框；临时改 `design-tokens.scss` 主色验证可单点换色后还原。
- [x] T4.5 清理：临时验证代码/脚本与证据归位（不保留 `.vue` 临时文件）；不写库；不终止用户既有 5173/MP 开发进程；不 commit。

## T5 文档回写

- [x] T5.1 落盘 `doc/2026-12-25/UI-cross-10-47-03-build.md`：改动文件清单、依赖版本、组件映射表、Batch 1/2 验证结果、偏差（DV-UIKIT-xx）。
- [x] T5.2 回写根 `plan.md`：表头版本（v3.10.2→v3.10.3）、前端基线、§3.1 技术选型（具名跨端组件库与版本）、§10 进度看板、§11 下一步、§12 变更记录。
- [x] T5.3 回写 `doc/2026-12-18/前端开发文档.md`：UI 组件库口径、受保护文件授权变更说明、21 页组件映射与主题 token 说明。

## 执行顺序与门禁

`T0 → T1 → T2 →（Batch 1 门禁）→ T3 → T4 → T5`；T0/T1 任一失败（依赖不可安装、与 uni-app alpha 不兼容）即暂停并与用户确认备选方案，不强行改造页面。
