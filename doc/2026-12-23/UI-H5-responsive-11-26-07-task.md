# 前端 H5 视觉统一与桌面端响应式布局优化 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | 前端视觉与布局优化（v3.9.12 → v3.9.13） |
| 主题前缀 | `UI-H5-responsive-11-26-07`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [plan](./UI-H5-responsive-11-26-07-plan.md)（D-1～D-7 默认口径） |
| 出口 | G-UI-1～5（见 plan §1.2） |
| 编码基线 | uni-app Vue3 + TS；仅样式/布局；不修改受保护文件；不新增依赖；不 commit |

> 锁定口径：D-1 新增 `src/styles/casp-theme.scss` + `main.ts` 引入，受保护文件零改动；D-2 可编辑页面只加布局类/容器/按钮语义类并清理旧 `<style>`，`<script>` 零改动；D-3 统一色彩/间距/圆角/阴影/按钮/输入/弹窗；D-4 移动优先 + 768/900/1024/1920/2400 断点；D-5 居中定宽、自动栅格、长文本可断、弹窗限高、底部留白；D-6 静态/构建 + 9 视口 × 23 路由状态（22 页 + 表单编辑态）验证 + Chrome/Edge/Firefox；D-7 只读夹具、不写库、证据 `target/ui-verify/`、不 commit。

---

## 0. 实施顺序

T1 新增主题样式并在 `main.ts` 引入 → T2 改造主包可编辑页面（8 页）→ T3 改造管理端页面（12 页）与 `DateTimePicker` → T4 受保护登录/小程序登录 H5 样式适配（仅主题 CSS）→ T5 type-check + H5/MP 构建 + diff 审查 → T6 多视口/多浏览器验证（23 路由状态 × 9 视口 + 交互冒烟）→ T7 清理临时脚本/进程 → T8 写 build、勾选 task、回写根 plan/前端文档

---

## 1. 任务清单（可勾选）

### T1 主题样式基础设施

- [x] 新增 `caspUniapp/src/styles/casp-theme.scss`：设计变量（主色 `#2563eb/#4f46e5`、文字/边框/背景/状态色）、移动端基线、卡片/信息行/徽标/按钮/输入/筛选/工具条/弹窗/空态/页脚/tabs/统计/时间选择器样式
- [x] 桌面壳层（`@media (min-width:768px)`）：`body` 渐变背景、`uni-page-head` 56px 毛玻璃导航、`.uni-tabbar-bottom > .uni-tabbar` 居中悬浮胶囊导航、tab 页底部 112px 留白、选择器弹层圆角阴影
- [x] 响应式栅格：`.casp-grid`（<900 单列；≥900 `auto-fill + minmax`；筛选/工具条/空态/页脚跨列；学生列表 340px、管理列表 420px）；断点 768/900/1024/1120
- [x] 受保护页 `#app .login`、`#app .wxlogin` H5 桌面卡片样式（不修改 `pages/login/**`、`pages/wx-login/**`）
- [x] `caspUniapp/src/main.ts` 引入 `@/styles/casp-theme.scss`（不修改 `App.vue`）

### T2 主包可编辑页面改造（8 页）

- [x] `pages/activity/index.vue`：根 `casp-page casp-grid`；清理旧 `<style>`；筛选栏/空态/页脚跨列；卡片栅格、标题不截断、按钮/徽标统一
- [x] `pages/activity-detail/index.vue`：根 `casp-page detail`；清理旧 `<style>`；主卡/评价卡/分布条/评价弹窗样式；主按钮/危险按钮类；不改脚本
- [x] `pages/my-signups/index.vue`：根 `casp-page casp-grid`；卡片栅格与按钮层级；清理旧 `<style>`
- [x] `pages/notification/index.vue`：根 `casp-page casp-grid`；工具条跨列、未读左侧强调、删除/时间行；清理旧 `<style>`
- [x] `pages/feedback/index.vue`：根 `casp-page casp-grid`；评价卡栅格；清理旧 `<style>`
- [x] `pages/credit/index.vue`：根 `casp-page casp-grid`；汇总 hero 跨列、记录栅格；清理旧 `<style>`
- [x] `pages/checkin/index.vue`：根 `casp-page checkin`；签到码输入居中大字号、提交按钮全宽主按钮；清理旧 `<style>`
- [x] `pages/mine/index.vue`：根 `casp-page mine`；资料卡、按钮网格、管理工作台主按钮；清理旧 `<style>`

### T3 管理端页面与公共组件改造（12 页 + 1 组件）

- [x] `pages-admin/index/index.vue`：根 `casp-page portal`；渐变 hero、菜单 1/2/4 列响应式；清理旧 `<style>`
- [x] `pages-admin/dashboard/index.vue`：根 `casp-page dashboard`；指标卡 4 列/色条、趋势条网格化；清理旧 `<style>`
- [x] `pages-admin/activity-manage/index.vue`：根 `casp-page casp-grid`；筛选/工具条跨列、卡片栅格、统计标签、按钮语义；清理旧 `<style>`
- [x] `pages-admin/activity-form/index.vue`：根 `casp-page activity-form`；标题/简介 `field-full`、桌面双列表单、提交全宽主按钮；清理旧 `<style>`
- [x] `pages-admin/activity-audit/index.vue`：根 `casp-page casp-grid`；胶囊 tabs、卡片栅格、驳回弹窗受控；通过/驳回按钮语义；清理旧 `<style>`
- [x] `pages-admin/signup-manage/index.vue`：`content` 包裹启用栅格、上下文条、导出主按钮、驳回弹窗；清理旧 `<style>`
- [x] `pages-admin/checkin-manage/index.vue`：`content` 内动态码/手动补签双栏、`records-section` 内部栅格、签到码大字；清理旧 `<style>`
- [x] `pages-admin/credit-manage/index.vue`：`grant-section` + `records-section` 双栏、`time-range` 双列、记录栅格、非管理员居中；清理旧 `<style>`
- [x] `pages-admin/notification-send/index.vue`：根 `casp-page notification-send`；居中表单卡、发送主按钮；清理旧 `<style>`
- [x] `pages-admin/operation-log/index.vue`：`content` 栅格 + `time-range` + 详情嵌套面板；清理旧 `<style>`
- [x] `pages-admin/user-manage/index.vue`：`content` 栅格、弹窗限宽限高、表单统一；清理旧 `<style>`
- [x] `pages-admin/category-manage/index.vue`：`content` 栅格、弹窗受控；清理旧 `<style>`
- [x] `components/DateTimePicker.vue`：清理旧 `<style>`，统一 `.dtp` 样式

### T4 受保护页样式适配（仅 CSS，不改源文件）

- [x] 主题内 `#app .login` 移动/桌面样式覆盖：卡片居中 440px、输入/按钮 44px、主按钮渐变；验证 H5 1440×900
- [x] 主题内 `#app .wxlogin` 移动/桌面样式覆盖：H5 提示卡居中 480px；不改 `pages/wx-login/index.vue`

### T5 静态与构建门禁

- [x] `cd caspUniapp && npm run type-check > ../target/ui-verify/type-check.log 2>&1` → EXIT=0
- [x] `npm run build:h5 > ../target/ui-verify/build-h5.log 2>&1` → EXIT=0
- [x] `npm run build:mp-weixin > ../target/ui-verify/build-mp.log 2>&1` → EXIT=0
- [x] `git diff` 审查：受保护文件零改动（`api/**`、`generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、`pages/login/**`、`pages/wx-login/**`）；各页 `<script>` 区零改动；仅样式/模板类名/主题文件
- [x] `git diff --stat` 与文件清单写入 build

### T6 多视口/多浏览器渲染与交互验证

- [x] 启动 H5 dev（5173）+ 127.0.0.1:8101 临时只读 mock API；登录态/管理员角色通过 mock 响应建立
- [x] 23 个路由状态（22 页 + 表单新增/编辑）× 9 视口（390×844、768×1024、1024×768、1280×600、1366×768、1440×900、1920×1080、2560×1080、3440×1440）矩阵：断言无横向溢出、根容器不越界、关键文案渲染、固定栏/弹窗不越界
- [x] 代表页截图：Chrome 全量 207 张（9 视口 × 23 状态）+ Firefox 14 张代表页（1920/1440/1024/1280×600/3440/390）
- [x] 交互冒烟：卡片进入详情、评价弹窗开关、审核驳回弹窗、表单校验提示、签到码获取、工作台菜单跳转、登录成功跳转、短屏管理页（均通过 mock API，不写库）
- [x] 浏览器兼容：Chrome 157.0.8103.79 全矩阵；Edge 159.0.4402.78 独立 profile 全矩阵；Firefox 162.0.1（临时 Playwright 构建）全矩阵
- [x] 产出 `target/ui-verify/ui-matrix-{chrome,edge,firefox}.txt/.json`（逐项 PASS/FAIL 与异常摘要）、`ui-summary.txt`、截图清单

### T7 清理与收尾

- [x] 停止 5173 dev 服务、9222 Chrome；`netstat` 确认端口释放
- [x] 删除系统 Temp 下临时 CDP 脚本/Chrome profile；工作区仅保留 `target/ui-verify/` 证据与源码/文档改动
- [x] 复扫无临时凭据/无 `fxui` 写库痕迹（本轮无 DB 写入）

### T8 文档回写与汇报

- [x] 写同前缀 `UI-H5-responsive-11-26-07-build.md`（改动清单、逐项验证结果、截图索引、兼容边界、未 commit）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.13（表头/当前阶段/关联文档/§2.2/§2.3/§2.4/§7/§10/§11/§12 对应现状与进度）
- [x] 回写 `doc/2026-12-18/前端开发文档.md`（版本号 + 视觉/响应式约定小节）
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 截图/兼容结论 + 未 commit）
