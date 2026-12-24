# 前端 H5 视觉统一与桌面端响应式布局优化 · 交付（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | 前端视觉与布局优化（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.12 → **v3.9.13**） |
| 主题前缀 | `UI-H5-responsive-11-26-07`（plan / task / build 共用） |
| 交付日期 | 2026-12-23 |
| 编码基线 | `feature/p0-baseline`（本轮未新增 commit；未改后端、未改 DB/Redis、未新增依赖） |
| 交付结论 | **G-UI-1～5 全部达成**；Chrome / Edge / Firefox 三浏览器 × 9 视口 × 23 路由状态 = **207/207 PASS**；交互冒烟 Chrome 8/8、Edge 8/8、Firefox 3/3；`type-check` / `build:h5` / `build:mp-weixin` 全 EXIT=0 |
| 关联文档 | [plan](./UI-H5-responsive-11-26-07-plan.md) · [task](./UI-H5-responsive-11-26-07-task.md) · 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.13 · [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) v1.9 |

---

## 1. 实际改动文件清单

### 1.1 新增（1）

| 文件 | 说明 |
| --- | --- |
| `caspUniapp/src/styles/casp-theme.scss` | 全站统一视觉主题 + H5 桌面端响应式布局；含设计 token、通用组件、页面定制、H5 壳层（导航/tabBar/选择器弹层）、断点 768/900/1024/1600/1920/2400、受保护登录页 `#app .login/.wxlogin` 样式 |

### 1.2 修改（22）

| 分类 | 文件 | 改动要点 |
| --- | --- | --- |
| 入口 | `caspUniapp/src/main.ts` | 仅新增 `import './styles/casp-theme.scss'` 一行 |
| 学生端 | `src/pages/activity/index.vue` | 根 `casp-page casp-grid`；删除旧 22 行 `<style>`；卡片/筛选/栅格由主题接管 |
| 学生端 | `src/pages/activity-detail/index.vue` | 根 `casp-page detail`；报名/取消/签到/写评价/提交按钮加 `btn-primary`/`btn-danger`；删除旧 `<style>` |
| 学生端 | `src/pages/my-signups/index.vue` | 根 `casp-page casp-grid`；删除旧 `<style>` |
| 学生端 | `src/pages/notification/index.vue` | 根 `casp-page casp-grid`；删除旧 `<style>` |
| 学生端 | `src/pages/feedback/index.vue` | 根 `casp-page casp-grid`；删除旧 `<style>` |
| 学生端 | `src/pages/credit/index.vue` | 根 `casp-page casp-grid`；删除旧 `<style>` |
| 学生端 | `src/pages/checkin/index.vue` | 根 `casp-page checkin`；提交签到 `btn-primary`；删除旧 `<style>` |
| 学生端 | `src/pages/mine/index.vue` | 根 `casp-page mine`；管理工作台 `btn-primary`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/index/index.vue` | 根 `casp-page portal`；删除旧 `<style>`；hero/菜单栅格由主题接管 |
| 管理端 | `src/pages-admin/dashboard/index.vue` | 根 `casp-page dashboard`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/activity-manage/index.vue` | 根 `casp-page casp-grid`；新增活动 `btn-primary`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/activity-form/index.vue` | 根 `casp-page activity-form`；标题/简介字段加 `field-full` 供桌面双列跨列；删除旧 `<style>` |
| 管理端 | `src/pages-admin/activity-audit/index.vue` | 根 `casp-page casp-grid`；通过/确认驳回 `btn-primary`、驳回 `btn-danger`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/signup-manage/index.vue` | 根 `casp-page signup-manage`；`v-else` 内容包裹层加 `content casp-grid`；导出/通过/确认驳回 `btn-primary`、驳回 `btn-danger`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/checkin-manage/index.vue` | 根 `casp-page checkin-manage`；`content` 包裹；分区加 `code-section`/`manual-section`/`records-section casp-grid`；获取签到码/补签 `btn-primary`、作废 `btn-danger`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/credit-manage/index.vue` | 根 `casp-page credit-manage`；分区加 `grant-section`/`records-section casp-grid`；时间选择器包入 `time-range`；确认发放/查询 `btn-primary`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/notification-send/index.vue` | 根 `casp-page notification-send`；发送按钮 `btn-primary`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/operation-log/index.vue` | 根 `casp-page operation-log`；`content casp-grid` 包裹；时间选择器包入 `time-range`；查询 `btn-primary`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/user-manage/index.vue` | 根 `casp-page user-manage`；`content casp-grid` 包裹；查询 `btn-primary`；删除旧 `<style>` |
| 管理端 | `src/pages-admin/category-manage/index.vue` | 根 `casp-page category-manage`；`content casp-grid` 包裹；查询 `btn-primary`；删除旧 `<style>` |
| 公共组件 | `src/components/DateTimePicker.vue` | 删除旧 `<style>`，`.dtp` 样式由主题统一提供 |

- `git diff --stat`：22 个已跟踪文件变更（+65 / -472，含删除各页重复 `<style>`）；新增未跟踪 `src/styles/casp-theme.scss`（2,649 行，含空行）。
- **受保护文件零改动**：`App.vue`、`api/**`、`generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`pages/login/**`、`pages/wx-login/**` 均未出现在 `git diff --name-only`。
- **脚本逻辑零改动**：对 21 个修改的 `.vue` 文件逐文件对比 `HEAD` 与工作区 `<script>` 区块（统一 CRLF/LF 后比较），`scriptChanged=0`；模板仅新增 `class` 属性与 `view` 布局包裹，无事件/指令/字段/路由变化。

---

## 2. 核心实现要点

### 2.1 视觉体系（全端基线）

- 配色：主色 `#2563eb → #4f46e5` 渐变；文字 `#172033/#334155/#7b879c/#94a3b8`；背景 `#f4f7fb`；卡片白 + `#e8eef6` 描边 + 柔和阴影；状态胶囊（绿/橙/灰/红/蓝）、主按钮/危险按钮/禁用态统一。
- 组件：`.casp-page` 移动优先基线（16px 边距/14px 字号/tab 页底部 86px）；卡片/面板、标题、信息行（长文本 `overflow-wrap:anywhere`）、按钮（`uni-button`/`button` 双兼容）、输入/文本域/选择器（含 H5 `<uni-view class="input">` 选择器显示态）、筛选栏/工具条、tabs、上下文条、弹窗/遮罩、空态/页脚、时间选择器。
- 原有各页重复 `<style>` 全部收口到主题，避免页面间硬编码 `#f7f7f7/#007aff` 与不同圆角/间距割裂。

### 2.2 H5 桌面端壳层（`min-width: 768px`）

- 背景：`html body` 径向与线性渐变（覆盖 uni-app 运行时注入的白色 body 背景）；`uni-page-body` 透明。
- 顶部导航：`uni-page-head .uni-page-head` 高 56px、白底 90% 毛玻璃、底部细边、标题 17px/700；占位高度同步 56px。
- 底部 tabBar：`uni-tabbar.uni-tabbar-bottom > .uni-tabbar` 居中悬浮胶囊（宽 520px、高 58px、bottom 18px、圆角 20px、阴影 + 毛玻璃、标签 13px）；占位隐藏；tab 页底部留白 112px（短屏 ≤720 高时 96px，tabBar 高 52px/bottom 12px）。
- 桌面选择器弹层：`uni-picker-custom` 宽 360px、圆角 16px、阴影；选中项高亮。

### 2.3 响应式布局（断点 768 / 900 / 1024 / 1600 / 1920 / 2400）

| 场景 | 实现 |
| --- | --- |
| 容器约束 | 基础 1280px；详情/个人中心 960→1040、签到 720、登录 440、小程序登录 480、工作台 1200→1320、表单 980→1040、通知群发 820、管理列表 1400；`>=1920` 管理列表 1560、`>=2400` 学生列表 1600 / 管理列表 1720，超宽屏保持居中且行宽可读 |
| 列表栅格 | `.casp-grid`（`>=900`）`auto-fill + minmax(340px,1fr)`；管理密集列表 `minmax(410px,1fr)`，`>=2400` `minmax(390px,1fr)`；`align-content:start` 防止大屏内容过少时行高被拉伸；筛选/工具条/tabs/上下文/空态/页脚跨列 |
| 筛选栏 | `flex-wrap:wrap`；关键字可伸缩、选择器桌面固定 148px；移动端自动换行 |
| 表单 | 活动表单 `>=900` 双列，标题/简介/提示/提交跨列；时间范围 `time-range` `>=768` 双列；弹窗输入框/文本域限宽并可滚动 |
| 弹窗 | 遮罩 flex 居中 + 内边距；面板 `max-width:520px`（评价弹窗 480px）、`max-height:86vh`（短屏 90vh）、`overflow-y:auto` |
| 管理端特化 | 工作台 hero + 菜单 1/2/4 列；看板 4 指标卡（色条）+ 趋势条网格轨道；活动审核/报名/日志/用户/分类内容区栅格；签到管理动态码 + 手动补签双栏 + 记录区内部栅格；学分管理 420px 发放区 + 自适应记录区（仅单一分区时 720px 居中） |
| 学生端特化 | 活动详情分布条与评价列表；签到码大字号居中；个人中心资料行 + 3 列操作网格；学分汇总渐变 hero；通知未读左侧强调；评价/报名卡片栅格 |
| 受保护登录页 | 不修改源文件，通过 `#app .login` / `#app .wxlogin` 高优先级选择器覆盖：移动端 440px 卡片基线、桌面 56px 上下间距/圆角 24px/输入 44px/主按钮 46px 渐变 |

---

## 3. 门禁验证结果（G-UI-1～5）

| 门禁 | 结果 | 证据 |
| --- | --- | --- |
| **G-UI-1** 统一主题落地 | **PASS**：新增 `casp-theme.scss` 并由 `main.ts` 引入；20 个可编辑页面统一 `casp-page`；旧重复样式清理（-472 行）；登录/小程序登录 H5 视觉一致（源文件零改动） | `git diff --stat`、`casp-theme.scss`、截图 `chrome-desktop-1440x900-login.png`、`chrome-desktop-1920x1080-wx-login.png` |
| **G-UI-2** 桌面端壳层与比例 | **PASS**：1920×1080 活动页根宽 1440、3 列 445px；1440×900 登录卡片 440px 居中；tabBar 520px 居中悬浮；导航 56px；详情弹窗 480px 居中；活动表单 1040 居中双列 | 矩阵数据 `ui-matrix-chrome.txt` + 截图 `chrome-desktop-1920x1080-activity.png`、`chrome-desktop-1440x900-login.png`、`chrome-desktop-1920x1080-activity-form-add.png` |
| **G-UI-3** 响应式布局 | **PASS**：1920 活动 3 列、3440 活动 4 列（容器 1600）；工作台 4 菜单列/看板 4 指标卡；签到管理/学分管理双栏；表单桌面双列；390 移动端单列 | 矩阵 `cols`/`cards` 字段、截图 `chrome-ultrawide-3440x1440-activity.png`、`chrome-desktop-1920x1080-dashboard.png`、`chrome-desktop-1920x1080-checkin-manage.png`、`chrome-desktop-1920x1080-credit-manage.png` |
| **G-UI-4** 多视口兼容 | **PASS**：Chrome / Edge / Firefox 各 207/207（23 路由状态 × 9 视口）；无横向溢出、无元素越界、无关键文本截断、无过小按钮、桌面 tab 页滚动到底不被悬浮导航遮挡 | `ui-matrix-{chrome,edge,firefox}.txt/.json`、230 张截图/证据（47MB） |
| **G-UI-5** 功能与构建回归 | **PASS**：`type-check`=0、`build:h5`=0、`build:mp-weixin`=0；受保护文件零改动；`<script>` 逻辑零变化；三浏览器交互冒烟通过；未 commit | `type-check.log`、`build-h5.log`、`build-mp.log`、`ui-summary.txt`、§1.2 审查结论 |

### 3.1 构建门禁原文

- `npm run type-check` → `vue-tsc --noEmit`，EXIT=0（日志仅脚本头部，无 error 输出）。
- `npm run build:h5` → `DONE  Build complete.`，EXIT=0。
- `npm run build:mp-weixin` → `DONE  Build complete.`，EXIT=0。
- 构建过程 .gitignore 下 `dist/build/` 被 Vite 重建并覆盖旧产物（仅影响 `dist/` 忽略目录，不影响已保存的 `target/ui-verify/` 证据与源码）。

---

## 4. 多视口矩阵验证

- 验证方式：`npm run dev:h5 -- --host 127.0.0.1 --port 5173` + 临时只读 mock API（`127.0.0.1:8101`，全部 `fxui` 内存夹具，**不连接业务 DB/Redis、不写库**）+ Chrome headless CDP / Edge headless CDP / Playwright Firefox。
- 路由状态 23 个：22 个页面（主包 10 + 分包 12）+ 活动表单新增/编辑 2 状态。
- 视口 9 个：`390×844`、`768×1024`、`1024×768`、`1280×600`、`1366×768`、`1440×900`、`1920×1080`、`2560×1080`、`3440×1440`。
- 每项断言：路由命中 / `docW <= vw + 1` 且 `bodyW <= vw + 1` / 无可见元素越出视口（排除隐藏的选择器/遮罩层）/ 根容器存在且不超宽 / 关键文本已渲染且无“加载中…”/ 关键标题/正文无 `overflow:hidden` 截断 / 可见按钮高度 ≥30px 且宽度 ≥28px / 桌面视口 tab 页滚动到底最后内容底部 ≤ tabBar 顶部。

| 浏览器 | 版本 | 视口×状态 | 矩阵 | 交互 | 截图 |
| --- | --- | --- | --- | --- | --- |
| Chrome | 157.0.8103.79 | 9 × 23 | **207/207 PASS** | **8/8 PASS** | 207 张（`chrome-*.png`） |
| Edge | 159.0.4402.78 | 9 × 23 | **207/207 PASS** | **8/8 PASS** | 复用 Chrome 布局核验（`NO_SHOTS=1`） |
| Firefox | 162.0.1 | 9 × 23 | **207/207 PASS** | **3/3 PASS** | 14 张代表页（`firefox-*.png`） |

Chrome/Edge 交互 8 项：活动卡片进详情、详情评价弹窗开关 + 宽度 480 居中、审核驳回弹窗 520 居中、活动表单空标题校验提示、签到码获取 `a1b2c3`、工作台菜单进看板、登录提交跳转活动页并写 token、1280×600 短屏活动管理页无溢出。
Firefox 交互 3 项：详情评价弹窗、登录提交跳转、签到码获取。

关键尺寸实测（Chrome，节选）：

| 页面/视口 | 根宽 | 列数/布局 | 结论 |
| --- | --- | --- | --- |
| activity 1920×1080 | 1440（含 32px 内边距，内容 1376） | 3 列 445px | 无拉伸、无溢出 |
| activity 3440×1440 | 1600 | 4 列 369px | 超宽屏行宽受控 |
| activity 1024×768 | 1024 | 2 列 | 窄桌面自动降列 |
| activity 390×844 | 390 | 单列 | 移动端基线保留 |
| login 1440×900 | 440 | 居中白色卡片 | 输入框宽约 330（不再 1358） |
| activity-form 1024×768 | 980 | 桌面双列 | 标题/简介跨列，时间选择器成对 |
| checkin-manage 1280×600 | 1280 | 动态码/补签双栏 + 记录 2 列 | 短屏无遮挡 |
| credit-manage 1920×1080 | 1560 | 420 发放 + 自适应记录 2 列 | 高度不拉伸 |
| checkin 1920×1080 | 720 | 卡片 560 居中 | 签到码输入/按钮比例正常 |

完整逐项结果见 `target/ui-verify/ui-matrix-{chrome,edge,firefox}.txt`（每行含视口、路由、`docW/vw`、根宽、列数、卡片数、溢出/截断/小按钮计数、页面路由、tab 底部检查）。

---

## 5. 过程缺陷与修正（DV-UI）

| 编号 | 发现问题 | 处置 |
| --- | --- | --- |
| DV-UI-01 | 初版将 `.credit` 直接放入 tab 页底部留白选择器组，与活动卡片内 `.credit` 学分标签类名冲突，导致每个学分标签被加上 112px 下内边距、卡片异常变高 | 收窄为仅 4 个 tab 根页面（activity-list/my-signups/notification/mine），移除 `.credit`/`.feedback`；1920 复测卡片高度恢复正常 |
| DV-UI-02 | `.casp-page .detail .section` 选择器误把 `.detail` 当后代，而详情根节点同时拥有 `casp-page detail`，规则未命中，评价标题被桌面面板样式套上 22px 内边距与阴影 | 改为 `.casp-page.detail .section` / `.casp-page.detail .row-head .section`，以 3 类优先级覆盖，评价标题恢复纯文本标题 |
| DV-UI-03 | H5 `<picker>` 内的 `<view class="input">` 实际渲染为 `uni-view.input`，原输入框样式只命中 `uni-input.input`/`input.input`，学分/分类/通知类型/用户角色选择器显示为无边框文本 | 增加通用 `.casp-page .input` 规则 + picker 内箭头 `::after`；学分管理/活动表单/通知群发复测恢复统一输入框外观 |
| DV-UI-04 | 超宽屏（3440×1440）内容较短时 Grid 默认 `align-content: normal/stretch` 将剩余高度分摊到各行，活动卡片行间距被拉到约 152px | `.casp-grid`、`credit-manage`、`checkin-manage .content` 增加 `align-content: start`；3440 复测行距恢复 20px |
| DV-UI-05 | 超宽屏初版容器固定 1280px，仅占 3440 屏宽约 37%，视觉偏窄；随后在 1920 媒体查询中补宽导致签到/通知群发等窄表单被误放宽 | 增加 `>=1920` / `>=2400` 分级上限（列表 1600、管理 1720），并单独恢复 checkin 720 / notification-send 820；3440 活动页 4 列 + 1600 居中 |
| DV-UI-06 | 初版验证脚本检测隐藏 tabBar 时把非 tab 页残留的 0×0 节点当作可见 tabBar，产生假失败；`<script>` 对比未归一化换行符产生假差异 | 脚本仅在 tabBar 可见（宽高 >0 且 display≠none）时检查遮挡；`<script>` 对比统一换行后 21 文件 `scriptChanged=0`；最终三浏览器全部通过 |

---

## 6. 验证边界与未做项（如实登记）

1. **不使用真实后端写库**：为避免依赖本机数据库口令与写业务库，H5 视觉/交互验证使用 8101 临时只读 mock API（`fxui` 夹具）；真实后端联调下的视觉复核未执行。页面 `<script>` 零改动，功能正确性由 type-check、`build:h5`、`build:mp-weixin` 与真实页面脚本交互（mock 响应）共同佐证。
2. **微信小程序端仅构建核验**：`build:mp-weixin` EXIT=0；未启动微信开发者工具模拟器重跑交互。桌面布局规则全部位于 `min-width` 媒体查询内，移动端仅样式基线统一（同 390×844 H5 实测通过），小程序交互逻辑未变。
3. **Firefox 为 Playwright 临时构建 162.0.1**：仅安装于系统 Temp，验证后连同浏览器缓存一并清理；未写入 `caspUniapp/package.json` 或锁文件。
4. **受保护文件**：`App.vue`、`api/**`、`generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`pages/login/**`、`pages/wx-login/**` 零改动；登录/小程序登录视觉通过在主题中用 `#app` 优先级选择器实现（H5 生效）。
5. **超宽屏容器上限**：3440 采用 1600/1720 内容上限而非全屏铺满，属于可读性设计取舍；若后续产品要求 4K 全宽铺满，可在 `casp-theme.scss` 的 `min-width: 2400px` 段调整。
6. **不 commit**：按项目约定本轮不执行 git 提交。

---

## 7. 证据与环境清理

- 证据目录：`target/ui-verify/`（47MB，230 文件）
  - `ui-summary.txt`
  - `ui-matrix-chrome.txt/.json`、`ui-matrix-edge.txt/.json`、`ui-matrix-firefox.txt/.json`
  - `type-check.log`、`build-h5.log`、`build-mp.log`
  - `chrome-*.png` 207 张（9 视口 × 23 路由状态）
  - `firefox-*.png` 14 张（1920/1440/1024/1280×600/3440/390 代表页）
- 清理：
  - H5 dev（5173）、mock API（8101）、Chrome CDP（9222）、Edge CDP（9223）进程全部停止，`netstat` 确认 LISTENING 清零；
  - 系统 Temp 下 `casp-ui-verify/`（验证脚本、mock 夹具、Playwright Firefox 与 Chrome/Edge profile）已删除；确认 `TEMP_CLEANED`；
  - 未启动真实后端，无 DB/Redis 变更，无测试数据残留，无凭据写入证据文件；
  - 工作区仅源码/主题/文档改动与 `target/ui-verify/` 证据（`target/` 为忽略目录）。

---

## 8. 根 plan 回写与后续

- 根 `plan.md` 回写至 **v3.9.13**：表头（版本/当前阶段/前端基线/关联文档）、§2.3 前端现状（页面与视觉/响应式行）、§2.4 联调环境基线（新增 UI 终态）、§10 进度看板（新增行）、§11 下一步（第 21 项）、§12 变更记录（v3.9.13）。
- `doc/2026-12-18/前端开发文档.md` 回写至 **v1.9**：表头版本、§1.3 补充视觉/响应式现状、新增 §4.10 视觉主题与 H5 响应式口径、§13 新增 UI 验证边界项。
- 本轮仅样式与布局；下一项功能/安全建议仍为 SEC-10（手机号落库加密 DDL 专项，需单独评审）或用户指定的后续事项。
