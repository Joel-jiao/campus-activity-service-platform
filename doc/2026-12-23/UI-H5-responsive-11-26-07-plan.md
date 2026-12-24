# 前端 H5 视觉统一与桌面端响应式布局优化 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | 前端视觉与布局优化（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.12 → **v3.9.13**） |
| 主题前缀 | `UI-H5-responsive-11-26-07`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/` |
| 编写时间 | 2026-12-23 11-26-07 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `41a422b`（工作区 clean）；H5 dev 服务 5173 可启动；前端 22 个页面（主包 10 + 分包 12）+ 1 个公共组件；其中可编辑 20 页、受保护 2 页（登录/小程序登录） |
| 出口门禁 | **G-UI-1～5**（见 §1.2） |
| 本轮交付 | plan → task → build 三件套 + 统一视觉主题样式 + H5 桌面端响应式布局 + 多视口/多浏览器截图与溢出检测 + 根 plan 回写（不 commit） |
| 上游交接 | 本轮用户明确要求：视觉美化、电脑端长宽屏适配、响应式、**保留原有功能逻辑**（仅样式与布局调整） |

---

## 0. 现状诊断与决策口径

### 0.1 实测基线（H5 dev 5173 + Chrome 157，1920×1080）

| 现象 | 实测/源码事实 | 影响 |
| --- | --- | --- |
| rpx 在桌面被固定按 375 基准换算 | `.activity-list` 计算 padding `12px`、font-size `14px`；页面宽度 `1920px` | 桌面端整体“手机字号 + 全屏拉伸”，卡片/输入框超长、比例失调 |
| 页面无最大宽度约束 | 所有页面根容器无 `max-width`；1920 下筛选栏宽 `1896px`，三控件横贯整屏 | 超宽屏内容不可读、交互控件距离过远 |
| 列表无栅格 | 主包与管理端 12 处列表均为单列堆叠 | 桌面端一屏只显示 1 条，空间利用率低 |
| 桌面端导航/tabBar 仍为移动端形态 | `uni-page-head` 高 44px、标题居中；tabBar 高 50px 横贯全宽、文案 `10px` | 桌面端像“被放大的手机页”，底部导航视觉过弱/过散 |
| 表单/弹窗不适配宽屏 | 登录页输入框宽 `1358px`；详情评价弹窗 `width:80%`；分类/用户弹窗 `620/640rpx=310/320px` | 宽屏输入区过长、弹窗在宽屏过宽或过窄 |
| 筛选栏固定单行 | `.filters` 仅 `display:flex`，无 `flex-wrap`；关键字 `flex:2` | 窄桌面/长文本时控件挤压、溢出或截断 |
| 视觉语言不统一 | 各页硬编码 `#f7f7f7/#f5f5f5/#f8f8f8`、`#007aff`、`8rpx` 圆角、无层次阴影 | 页面间观感割裂，缺少主按钮/危险按钮层级 |
| 长宽屏极端比例风险 | 21:9、短屏（高度 ≤600）下固定头/底栏与弹窗高度未约束 | 内容被遮挡或弹窗超出视口 |

### 0.2 决策点（默认口径，不改功能）

| 编号 | 决策点 | 默认方案 |
| --- | --- | --- |
| D-1 | 全局样式落点 | 新增 `src/styles/casp-theme.scss`，在 `src/main.ts` 引入；**不修改受保护文件** `App.vue`、`api/**`、`generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`pages/login/**`、`pages/wx-login/**`。登录/小程序登录通过 `#app .login`/`#app .wxlogin` 高优先级选择器做 H5 美化 |
| D-2 | 页面改造边界 | 可编辑页面仅做：根节点增加 `casp-page` / `casp-grid` 等布局类；增加 `content`、`field-full`、`time-range`、`records-section` 等纯布局容器/类；按钮增加 `btn-primary`/`btn-danger` 语义类；删除各页旧的重复 `<style>` 块改由主题统一提供。**不改 `<script>`、不增删 API 调用、不改 v-if/v-for/事件/路由/字段** |
| D-3 | 视觉体系 | 主色 `#2563eb → #4f46e5` 渐变；中性色 `#172033/#475569/#7b879c/#94a3b8`；背景 `#f4f7fb` + 轻径向渐变；白色卡片、`1px #e8eef6` 描边、柔和阴影；统一 12/16/20px 圆角、13/14/16/22/28px 字号层级、胶囊徽标、统一按钮/输入/弹窗反馈 |
| D-4 | 响应式断点 | 移动优先基线（<768）；`>=768px` H5 桌面壳（居中容器、56px 毛玻璃导航、底部居中悬浮 tabBar、桌面间距与字号）；`>=900px` 列表自动栅格（`auto-fill + minmax`）/活动表单双列；`>=1024px` 管理端工作台 4 列、签到/学分双栏；`>=1920`/`>=2400` 分级放宽超宽屏上限（学生列表 1440/1600、管理列表 1560/1720、详情 1040、表单 1040、签到 720、登录 440） |
| D-5 | 长宽屏与短屏 | 容器 `width:100%; max-width:...; margin:0 auto; box-sizing:border-box`；筛选栏 `flex-wrap:wrap`，关键字可伸缩、选择器定宽/换行；卡片内部 `min-width:0`、`overflow-wrap:anywhere`、长文本不撑破；弹窗 `max-width + max-height:86vh + overflow-y:auto`；tab 页底部预留 112px 避免悬浮导航遮挡；短屏（≤720 高）弹窗/悬浮栏不超出视口 |
| D-6 | 功能回归与兼容验证 | `npm run type-check`、`build:h5`、`build:mp-weixin` 全部 EXIT=0；`git diff` 核对无 `<script>` 逻辑改动、受保护文件零改动；Chrome 157 + Edge（Chromium）+ Firefox 162，覆盖 1024×768、1280×600、1366×768、1440×900、1920×1080、2560×1080、3440×1440、768×1024、390×844 视口；通过 8101 临时只读 mock API 注入 `fxui` 夹具验证 22 个页面（23 个路由状态，含活动表单新增/编辑）渲染、无横向溢出、无元素重叠/截断、关键交互可点击。**不写业务库** |
| D-7 | 数据与环境安全 | 不启动真实写库流程；截图/夹具仅用 `fxui` 前缀内存数据（127.0.0.1:8101 临时只读 mock API，不落库）；证据落 `target/ui-verify/`；临时脚本放系统 Temp 并在 build 前清理；不执行 DDL/物理删除；不 commit |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 统一全站视觉语言：配色、间距、圆角、阴影、字体层级、按钮/输入/徽标/弹窗/空态反馈一致。
2. 修复 H5 桌面端显示异常：全屏拉伸、元素过小、布局错乱、控件溢出、长文本截断、弹窗比例失调、固定栏遮挡。
3. 用响应式方案覆盖移动端、常规桌面、宽屏、超宽屏与短屏，并保持小程序端逻辑与可用性不受影响。
4. 保留全部原有功能逻辑，仅调整样式与布局结构。

### 1.2 G-UI 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-UI-1 | 统一主题落地：新增 `casp-theme.scss` 并在 `main.ts` 引入；可编辑页面统一 `casp-page`；旧重复样式清理完成；登录/小程序登录 H5 视觉一致 | `git diff --stat`、主题文件、构建日志 |
| G-UI-2 | H5 桌面端壳层适配：≥768px 内容居中定宽；导航 56px；tabBar 居中悬浮；tab 页底部留白；筛选栏可换行；表单/弹窗宽度受控 | 1920×1080 截图 + 计算样式采集 |
| G-UI-3 | 响应式布局：列表在桌面自动 2～4 列栅格；工作台 4 列、表单双列、看板 4 卡、学分发放/记录双栏；移动端保持单列 | 各断点截图 + 布局 DOM 宽度/列数数据 |
| G-UI-4 | 多视口兼容：9 个视口 × 23 个路由状态（22 页 + 表单编辑态）无横向溢出（`scrollWidth <= innerWidth + 1`）、无关键内容截断/重叠；短屏 1280×600 与超宽 3440×1440 通过 | `target/ui-verify/ui-matrix-{chrome,edge,firefox}.txt`、各视口截图 |
| G-UI-5 | 功能与构建回归：`type-check`/`build:h5`/`build:mp-weixin` EXIT=0；无 `<script>` 逻辑改动；受保护文件零改动；Chrome + Edge（+Firefox 可用）兼容；证据与文档齐备；不 commit | `type-check.log`、`build-h5.log`、`build-mp.log`、`protected-diff.txt`、`ui-matrix.txt`、build 文档 |

### 1.3 不在本轮范围

- 不改任何接口、状态管理、鉴权、请求层、字段、业务校验、路由与页面跳转逻辑；不新增依赖；不修改后端与数据库；不新增页面/功能；不 commit。

---

## 2. 技术方案

### 2.1 主题样式架构

`caspUniapp/src/styles/casp-theme.scss`：
- 基础：`body/page` 背景、字体栈、盒模型、`.casp-page` 移动端基线（14px/1.6、16px 边距、tab 页底部留白）。
- 通用组件：`.card/.section` 白色浮层、`.row-head/.row/.k/.v` 信息行、`.badge-*` 胶囊、`.btns`、`uni-button/button`（含 `.btn-primary`、`.btn-danger`、`disabled`）、`.kw/.picker/.input/.textarea/.label/.field`、`.filters/.toolbar`、`.tabs/.tab`、`.mask/.modal/.modal-title`、`.empty/.empty-sm/.foot/.muted/.context/.notice/.result` 等。
- 桌面壳层（H5，`@media (min-width:768px)`）：`body` 径向渐变背景；`.uni-page-head` 高 56px、白底毛玻璃、17px 标题；`.uni-tabbar-bottom > .uni-tabbar` 居中 `520px` 悬浮胶囊（bottom 18px、圆角 20px、阴影、13px 标签）；选择器弹层圆角/阴影增强。移动端不生效。
- 栅格：`.casp-grid` 在 `<900px` 单列；`>=900px` 自动栅格，筛选/工具栏/空态/页脚跨列；密集管理页 `minmax(420px,1fr)`，学生列表 `minmax(340px,1fr)`。
- 页面定制：活动详情、签到码、看板、工作台 hero、登录/小程序登录等；所有选择器带 `.casp-page` 或页面根类作用域，避免互相污染。
- 兼容性：不使用 WCAG 高危特性；WXSS 可解析的普通 CSS/SCSS 变量编译为静态值；H5 专属 hover/毛玻璃仅置于桌面媒体查询内；小程序端仅继承基础视觉与布局，不受桌面规则影响。

### 2.2 页面布局改造点

| 页面 | 布局改法 |
| --- | --- |
| `pages/activity`、`my-signups`、`notification`、`feedback` | 根节点 `casp-page casp-grid`；筛选/工具条跨列；卡片自动 2～3 列；tab 页底部 112px 留白；通知卡片未读左侧强调 |
| `pages/activity-detail` | 居中定宽 960px；详情卡/评价卡浮层化；评价分布条使用网格轨道避免 100% 宽度挤压；评价弹窗最大 480px、可滚动；按钮分层（立即报名/去签到主按钮、取消报名危险描边） |
| `pages/credit` | 根节点 `casp-grid`；汇总卡跨列渐变 hero；学分记录自动栅格 |
| `pages/checkin` | 居中 720px；签到码输入框加大居中；提交按钮全宽主按钮 |
| `pages/mine` | 居中 960px；资料卡浮层；操作按钮 2～3 列网格；管理工作台为主按钮 |
| `pages/login`、`pages/wx-login`（受保护，仅 CSS） | `#app .login/.wxlogin` 在桌面居中 440/480px 白色卡片，输入框/主按钮统一高度与圆角；不修改源码 |
| `pages-admin/index` | 居中 1200px；顶部渐变 hero；菜单 1→2→4 列响应式卡片 |
| `pages-admin/dashboard` | 居中 1280px；4 指标卡（>=900 四列，不同色条）；趋势卡进度条网格化 |
| `pages-admin/activity-manage` | 居中 1400px；筛选/工具条跨列；活动卡 2～3 列；统计标签栅格 |
| `pages-admin/activity-form` | 居中 980px 白色表单卡；>=900 双列（标题/简介跨列），时间/分类/人数/学分成对排列；提交全宽主按钮 |
| `pages-admin/activity-audit` | 居中 1400px；胶囊 tabs 工具条；卡片栅格；驳回弹窗 520px 可滚动 |
| `pages-admin/signup-manage`、`user-manage`、`category-manage`、`operation-log` | `content` 包裹层启用栅格；`context` 上下文条；筛选工具条跨列；卡片自动列；弹窗受控宽度/高度；审计详情嵌套面板；时间范围双列 |
| `pages-admin/checkin-manage` | `content` 内动态码/手动补签双栏（>=1024），签到记录区跨列并在内部卡片栅格；签到码大字卡片 |
| `pages-admin/credit-manage` | >=1024 发放区 420px + 记录区自适应双栏；记录区内部栅格；时间范围双列；非管理员仅发放区时居中 |
| `pages-admin/notification-send` | 居中 820px 单列表单卡；标签/说明/错误提示统一 |
| `components/DateTimePicker.vue` | 统一高度 40px、圆角 10px、禁用态与清除按钮；时间范围成对排列时各占一半 |

### 2.3 验证方案

1. **静态/构建**：`npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin`；`git diff` 检查脚本区无改动、受保护文件零改动。
2. **页面渲染矩阵（CDP/Firefox + 只读 mock API）**：
   - 启动 `npm run dev:h5 -- --host 127.0.0.1 --port 5173`；Chrome headless CDP（9222）。
   - 启动 `127.0.0.1:8101` 临时只读 mock API，按 URL 返回含 `fxui` 夹具的 `BaseResponse`：登录/当前用户（admin）、分类、活动分页/详情/统计、报名/签到/学分/评价/通知/看板/日志/用户；所有页面用真实页面脚本渲染。
   - 注入 token 后遍历 23 个路由状态 × 9 个视口（390×844、768×1024、1024×768、1280×600、1366×768、1440×900、1920×1080、2560×1080、3440×1440），每页检查：`documentElement.scrollWidth <= innerWidth + 1`、根容器越界元素数、关键文本不为空、固定栏不重叠最后内容、弹窗/输入框宽度在阈值内；截图关键代表页。
   - 交互冒烟：活动卡片跳转/评价与驳回弹窗开关/表单校验提示/签到码获取/菜单跳转/登录跳转，确认样式改造未破坏事件与路由。
3. **浏览器兼容**：Chrome 157 headless（主）；Edge 159 独立用户目录复跑全矩阵；Firefox 162 采用 Playwright 临时构建补跑全矩阵并记录版本。
4. **证据归档**：`target/ui-verify/`（`ui-matrix-{chrome,edge,firefox}.txt/.json`、`ui-summary.txt`、`*-desktop-*.png`、`*-wide-*.png`、`*-short-*.png`、`*-mobile-*.png`、`type-check.log`、`build-*.log`）；中间脚本留系统 Temp 并在收尾删除。

---

## 3. 风险与回滚

| 风险 | 说明 | 缓解/回滚 |
| --- | --- | --- |
| 全局样式影响小程序 | `main.ts` 引入的主题会进入 app.wxss | 全部桌面规则置于 `min-width` 媒体查询；移动端基线只做等价视觉增强；`build:mp-weixin` + 产物扫描验证 |
| 删除旧 `<style>` 漏类 | 主题需覆盖原页面全部类 | 逐页对照类清单；CDP 计算样式/截图复核；如有遗漏在同文件补规则 |
| 受保护登录页样式优先级不足 | 旧样式带 `data-v` 作用域 | 使用 `#app .login` / `#app .wxlogin` 更高优先级；仅 H5 生效且不改源文件 |
| H5 平台 uni 组件内部结构差异 | button/input/picker/textarea 为自定义标签 | 针对 `uni-button`/`uni-input`/`uni-picker`/`uni-textarea` 写兼容规则，并保留原生 `button/input` 选择器兼容 MP；实测 |
| 宽屏布局过密 | 3 列管理卡片按钮换行过碎 | 管理页容器 1400、卡片最小 420px；超宽屏仍限宽；截图人工复核 |
| 夹具 API mock 偏差 | 仅用于视觉/交互验证，不代表真实后端 | 不写库；功能正确性仍以 type-check、构建与既有后端测试结论为准；build 如实标注验证边界 |

---

## 4. 交接

- 本轮仅视觉/布局；不改变任何业务逻辑与接口；不 commit。
- 下一项（若用户确认）：可将视觉验证纳入前端发布检查单；后续功能项仍按 SEC-10 / FUNC-01～10 推进。
