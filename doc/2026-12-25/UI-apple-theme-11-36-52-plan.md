# 苹果风格配色体系样式改造（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-apple-theme-11-36-52 |
| 日期 | 2026-12-25 |
| 目标 | 按用户提供的苹果风格色值（`doc/2026-12-25/UI-cross-10-47-03-plan.md#L124-125`）改造前端配色：中性背景 + 单一苹果蓝强调 + 近黑文本 + 中性灰边框，替换原蓝紫渐变/冷灰蓝配色 |
| 范围 | 仅前端样式与颜色相关配置：`styles/design-tokens.scss`、`styles/casp-theme.scss`、`styles/wd-desktop.scss`、6 个页面/组件内残留硬编码色值、`pages.json` 导航/tabBar 颜色；不改布局/交互/业务逻辑/接口/后端；不写库；不 commit |
| 本轮交付 | 仅 Plan 文档；用户批准后再写 Task 并进入 Build |

## 0. 决策点（D-0～D-5，需确认）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与数据隔离 | 本轮纯前端样式改造，不涉及数据库与接口 | 零 DDL、零写库、零物理删除；仅改前端样式源码与文档 |
| D-1 | 苹果色板映射 | 现状主色 `#2563eb` + 蓝紫渐变 `#4f46e5/#7c3aed`，背景 `#f4f7fb`，边框 `#e8eef6/#dbe4f0`，文本 `#172033/#334155/#475569/#7b879c/#94a3b8`；用户提供苹果色板：蓝 `#0071e3`、hover `#0077ed`、active/链接 `#0066cc`、浅灰背景 `#f5f5f7`、白 `#ffffff`、近黑 `#1d1d1f`、次级文本 `#6e6e73`、深灰 `#424245`、边框 `#d2d2d7` / 轻边框 `#e8e8ed`、纯黑 `#000000` | 按右表映射统一替换（见 §2 色板映射表）；蓝紫渐变全部收敛为苹果蓝/中性灰，不再出现紫色与高饱和装饰色 |
| D-2 | 功能状态色（成功/警告/错误） | 现有 `#16a34a/#d97706/#dc2626` 用于报名状态、审核状态、错误/成功提示等语义表达；用户色板只给了蓝色强调与中性灰，明确「彩色几乎只留给蓝色交互元素」 | 语义状态色**保留原有绿/橙/红**（不把错误/成功改成灰蓝，避免语义丢失）；仅收敛装饰性多色：看板 4 张指标卡的紫/绿/琥珀装饰条与数值改为「首项苹果蓝 + 其余中性墨色/灰阶」；状态徽标仍用语义色但底色统一为中性浅灰/极浅色 |
| D-3 | 深色表面层级的使用范围 | 用户提供纯黑 `#000000` 及石墨层级 `#272729/#262629/#28282b/#2a2a2c`、深色链接蓝 `#2997ff`；现状应用为纯浅色主题（无暗色模式、无深色 Hero 区块） | 将深色色板写入 `design-tokens.scss` 作为预留 token 并补注释；**本轮不做暗色模式、不新增深色 Hero/改版式**，页面仍以浅灰背景 + 白卡片 + 黑字呈现（登录/小程序登录页保持浅色卡片，仅更新主色与边框） |
| D-4 | 改动边界 | 颜色分布在 `design-tokens.scss`（CSS 变量 + wot 映射）、`casp-theme.scss`（17 个 SCSS 变量 + 133 处 hex + 30 处 rgba + 16 处渐变）、`wd-desktop.scss`、`pages.json`（tabBar/nav 颜色），以及 6 个 `.vue` 文件中 28 处硬编码色值 | 只改颜色相关值（hex/rgba/渐变/阴影色相/边框/背景/文字/选中态/焦点态）与必要注释；不改布局、尺寸、字号、间距、组件结构、脚本逻辑、路由；受保护登录页仅改 `<style>` 内颜色值 |
| D-5 | 文档与验证 | 根 `plan.md` 前端基线记录「主题色待定，默认蓝紫」；需要在主题落地后更新口径 | Build 后回写根 `plan.md`（版本/前端基线/当前阶段/§2.3/§10/§11/§12）与《前端开发文档》；验证 `type-check` + 双端 build + H5 目视关键页（登录/活动/个人中心/看板）与 tabBar 选中色 |

## 1. 现状核对

- 样式入口 [main.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/main.ts) 顺序：`design-tokens.scss` → `casp-theme.scss` → `wd-desktop.scss`。
- [design-tokens.scss](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/styles/design-tokens.scss)：`--casp-*` 语义 token + `--wot-*` 组件库主题映射，当前为蓝紫主色与冷灰蓝背景/边框；注释写明「主题色待定，后续换肤只改本文件」。
- [casp-theme.scss](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/styles/casp-theme.scss)（2,582 行）：顶部 17 个 SCSS 变量、133 处 hex、30 处 rgba、16 处渐变；其中含蓝紫渐变（按钮/选中 Tab/section-title 竖条/登录主按钮/悬浮 Tab）、浅蓝紫底渐变、多色看板指标卡、少量 `#f8fafc/#eef2f7/#f1f5f9` 冷灰背景。
- `wd-desktop.scss`：主要为尺寸布局，少量 `var(--casp-*)` 与 `#fff` 背景。
- 6 个 `.vue` 文件残留硬编码色值（共 28 处）：`pages/login`、`pages/wx-login`（`#007aff` 主按钮、`#333/#888/#ddd/#f5f5f5` 等）、`pages/activity`（`#2b7de9` 等）、`pages-admin/activity-form`（`#2b7de9/#909399/#f5f7fa`）、`components/CaspTable.vue`（`#7b879c`）、`components/DateTimePicker.vue`（`#2563eb/#334155/#dbe4f0/#94a3b8/#f8fafc`）。
- [pages.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages.json)：`tabBar.color=#999999`、`selectedColor=#007aff`、`backgroundColor=#ffffff`；`globalStyle.navigationBarBackgroundColor=#F8F8F8`、`backgroundColor=#F8F8F8`。
- 本机 5173（`dev:h5`）开发进程运行中，改动后可热更新验证；有未提交历史改动，回滚不可整文件 `git checkout`。

## 2. 色板映射表（D-1）

| 语义 | 旧值（现状） | 新值（苹果色板） |
| --- | --- | --- |
| 主色 / CTA | `#2563eb` | `#0071e3` |
| 主色 hover | `#1d4ed8` / `#4f46e5` | `#0077ed` / `#0077ed` |
| 主色 active / 链接 | `#4f46e5` / `#2563eb` | `#0066cc` |
| 主渐变 | `linear-gradient(135deg, #2563eb, #4f46e5)` | 收敛为纯苹果蓝 `#0071e3` 或 `linear-gradient(135deg, #0071e3, #0066cc)`（无紫） |
| 页面背景 | `#f4f7fb` / `#f8fafc` / `#f1f5f9` | `#f5f5f7`（次级浅灰背景同用 `#f5f5f7`） |
| 卡片 / 白底 | `#ffffff` | `#ffffff` |
| 标题 / 正文主文本 | `#172033` / `#334155` | `#1d1d1f` |
| 次级文本 | `#475569` / `#7b879c` | `#6e6e73` |
| 弱化/占位文本 | `#94a3b8` | `#6e6e73`（保留透明度/字号层级区分） |
| 分隔线/边框 | `#e8eef6` / `#dbe4f0` / `#e2e8f0` | `#d2d2d7`（主边框）/ `#e8e8ed`（轻边框/分割线） |
| 深灰过渡 | `#475569` | `#424245` |
| 深色表面（预留 token） | 无 | `#000000`、`#272729`、`#262629`、`#28282b`、`#2a2a2c` |
| 深色链接（预留 token） | 无 | `#2997ff` |
| 输入框/选中/焦点/hover 阴影 | 旧蓝紫 `rgba(37,99,235,*)` / `rgba(15,23,42,*)` | 苹果蓝 `rgba(0,113,227,*)` / 中性黑 `rgba(0,0,0,*)` 低透明 |
| 看板多色装饰 | `$c-violet`、`#10b981/#059669`、`#f59e0b/#d97706` | 首项蓝 `#0071e3`，其余中性墨色 `#1d1d1f` / 次级灰 `#6e6e73` |
| tabBar / 导航 | 选中 `#007aff`、未选 `#999999`、导航底 `#F8F8F8` | 选中 `#0071e3`、未选 `#6e6e73`、导航底/页面底 `#F5F5F7` |

功能状态色（成功/警告/错误）保留，见 D-2。

## 3. 改动面

| 文件 | 动作 | 要点 |
| --- | --- | --- |
| `caspUniapp/src/styles/design-tokens.scss` | 修改 | `--casp-*` 与 `--wot-*` 全部切换苹果色板；新增深色表面/深色链接预留 token；更新顶部注释（主题色已定稿为苹果蓝） |
| `caspUniapp/src/styles/casp-theme.scss` | 修改 | 更新 17 个 `$c-*` 变量；替换 133 处 hex、30 处 rgba、16 处渐变中的旧蓝紫与冷灰蓝值；看板多色收敛；阴影/焦点/选中态色相改蓝/中性黑；保留语义状态色与受保护页面选择器 |
| `caspUniapp/src/styles/wd-desktop.scss` | 修改 | 硬编码 `#fff` / 旧透明阴影如有统一到新 token（无布局改动） |
| `caspUniapp/src/components/CaspTable.vue`、`DateTimePicker.vue` | 修改 | 仅替换 `<style>` 内硬编码色值（`#7b879c→#6e6e73`、`#2563eb→#0071e3`、`#dbe4f0→#d2d2d7` 等） |
| `caspUniapp/src/pages/login/index.vue`、`pages/wx-login/index.vue` | 修改 | 仅替换 `<style>` 内 `#007aff→#0071e3`、`#333→#1d1d1f`、`#888/#aaa→#6e6e73`、`#ddd→#d2d2d7`、`#f5f5f5→#f5f5f7`；脚本零改动 |
| `caspUniapp/src/pages/activity/index.vue`、`pages-admin/activity-form/index.vue` | 修改 | 仅替换 `<style>` 内 `#2b7de9/#2563eb→#0071e3`、`#303133/#172033→#1d1d1f`、`#909399→#6e6e73`、`#f5f7fa→#f5f5f7`、`#dcdfe6/#dbe4f0→#d2d2d7`；脚本零改动 |
| `caspUniapp/src/pages.json` | 修改 | `selectedColor` `#007aff→#0071e3`、`color` `#999999→#6e6e73`、导航/页面底 `#F8F8F8→#F5F5F7` |

不做：不改后端/接口/路由/页面结构/布局尺寸/字号间距/组件事件/受保护脚本逻辑；不做暗色模式与深色 Hero 版式；不引入新依赖；不 commit。

## 4. 验证计划

1. 静态：`caspUniapp/src` 中旧主色 `#2563eb/#1d4ed8/#4f46e5/#7c3aed/#007aff` 与旧背景/边框主值 `#f4f7fb/#e8eef6/#dbe4f0` 命中 0（仅允许历史注释/文档）；`design-tokens.scss` 内含全部苹果色板与预留深色 token。
2. `npm run type-check` 0 error；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
3. H5 实测（`http://localhost:5173`）：登录页（白卡 + 苹果蓝按钮/输入聚焦）、活动页（浅灰底/白卡/黑色文本/蓝色交互）、个人中心（菜单卡片与按钮）、数据看板（单蓝+中性指标）、底部 tabBar 选中蓝 `#0071e3`；无配色错位、无不可读文本。
4. 回写根 `plan.md`（v3.10.4→v3.10.5）与《前端开发文档》（v1.17→v1.18），记录主题定稿色值。

## 5. 回滚

本轮改动均为颜色值替换；回滚按 §3 文件还原旧色值即可（工作区含历史未提交改动，禁止整文件 `git checkout --`）。
