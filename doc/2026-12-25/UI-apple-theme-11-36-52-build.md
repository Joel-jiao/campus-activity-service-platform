# 苹果风格配色体系样式改造（Build）

> Plan：[UI-apple-theme-11-36-52-plan.md](./UI-apple-theme-11-36-52-plan.md) · Task：[UI-apple-theme-11-36-52-task.md](./UI-apple-theme-11-36-52-task.md)
> 执行时间：2026-12-25 11:36～11:50（Asia/Shanghai）· 执行环境：前端 `caspUniapp/`（本机 `dev:h5` 5173 开发进程运行中）

## 1. 改动文件清单

| 类型 | 路径 | 说明 |
| --- | --- | --- |
| 修改 | [caspUniapp/src/styles/design-tokens.scss](../../caspUniapp/src/styles/design-tokens.scss) | `--casp-*` 与 `--wot-*` 全部切换苹果色板（主色 `#0071e3`、hover `#0077ed`、active/链接 `#0066cc`、背景 `#f5f5f7`、卡片 `#fff`、文本 `#1d1d1f`、次级 `#6e6e73`、深灰 `#424245`、边框 `#d2d2d7` / 轻边框 `#e8e8ed`）；`--casp-gradient-primary` 收敛为纯苹果蓝；新增深色表面/深色链接预留 token；阴影改中性黑透明 |
| 修改 | [caspUniapp/src/styles/casp-theme.scss](../../caspUniapp/src/styles/casp-theme.scss) | 顶部 17 个 `$c-*` 变量与正文 133 处 hex、30 处 rgba、16 处渐变完成苹果色板替换；蓝紫渐变收敛为苹果蓝/中性灰；看板 4 指标卡多色装饰改为「首蓝 + 中性墨/灰」、趋势条改蓝/墨色；保留语义成功/警告/错误色；顶部注释同步 |
| 修改 | [caspUniapp/src/uni.scss](../../caspUniapp/src/uni.scss) | uni-app 内置样式变量（主色/文本/背景/边框/文章色）对齐苹果色板（DV-APPLE-01） |
| 修改 | [caspUniapp/src/components/CaspTable.vue](../../caspUniapp/src/components/CaspTable.vue)、[DateTimePicker.vue](../../caspUniapp/src/components/DateTimePicker.vue) | 仅替换 `<style>` 硬编码色值（`#7b879c→#6e6e73`、`#2563eb→#0071e3`、`#dbe4f0→#d2d2d7`、`#94a3b8→#6e6e73`、`#f8fafc→#f5f5f7`、`#334155→#1d1d1f`） |
| 修改 | [caspUniapp/src/pages/login/index.vue](../../caspUniapp/src/pages/login/index.vue)、[wx-login/index.vue](../../caspUniapp/src/pages/wx-login/index.vue) | 仅替换 `<style>` 颜色值（`#007aff→#0071e3`、`#333→#1d1d1f`、`#888/#aaa→#6e6e73`、`#ddd→#d2d2d7`、`#f5f5f5→#f5f5f7`）；脚本零改动 |
| 修改 | [caspUniapp/src/pages/activity/index.vue](../../caspUniapp/src/pages/activity/index.vue)、[pages-admin/activity-form/index.vue](../../caspUniapp/src/pages-admin/activity-form/index.vue) | 仅替换 `<style>` 颜色值（`#2b7de9/#2563eb→#0071e3`、`#303133→#1d1d1f`、`#909399→#6e6e73`、`#f5f7fa→#f5f5f7`、`#dcdfe6→#d2d2d7`）；脚本零改动 |
| 修改 | [caspUniapp/src/pages.json](../../caspUniapp/src/pages.json) | tabBar `color=#6e6e73`、`selectedColor=#0071e3`；`navigationBarBackgroundColor`/`backgroundColor=#F5F5F7` |
| 新增 | `doc/2026-12-25/UI-apple-theme-11-36-52-plan.md` / `-task.md` / `-build.md` | 本轮三件套 |
| 回写 | [plan.md](../../plan.md) | 表头版本 v3.10.4→**v3.10.5**、前端基线主题口径、§2.3、§10 看板、§11、§12 变更记录 |
| 回写 | [doc/2026-12-18/前端开发文档.md](../../doc/2026-12-18/前端开发文档.md) | 版本 v1.17→**v1.18**，记录苹果风格配色定稿 |

未改动：后端 Java、数据库、`api/**`、`generated`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、页面脚本/模板结构/路由/布局尺寸；`wd-desktop.scss` 仅保留既有无彩色 `#fff`（无旧色值需替换）；未写库、未 commit。

## 2. 改动要点

- **单一蓝色强调**：主色统一 `#0071e3`、hover `#0077ed`、active/链接 `#0066cc`，移除原蓝紫渐变与紫色装饰；`--casp-gradient-primary` 改为纯苹果蓝。
- **中性明暗层级**：页面底 `#f5f5f7`、卡片 `#ffffff`、标题/正文 `#1d1d1f`、次级 `#6e6e73`、深灰 `#424245`、主边框 `#d2d2d7`、轻边框 `#e8e8ed`；阴影透明色统一为中性黑。
- **看板去多色**：4 张指标卡数值统一为首页蓝 + 墨色，顶部装饰条改为蓝/深灰/中灰/次级灰，趋势条改蓝/墨色。
- **语义色保留**：成功/警告/错误仍为原绿/橙/红，只用于状态与提示语义。
- **深色预留**：`design-tokens.scss` 写入 `#000000`、`#272729`、`#262629`、`#28282b`、`#2a2a2c`、`#2997ff` 预留 token，不做暗色模式/版式改动。

## 3. 验证结果

| # | 校验项 | 结果 |
| --- | --- | --- |
| 1 | 静态扫描 `caspUniapp/src` 旧色值（`#2563eb/#1d4ed8/#4f46e5/#7c3aed/#007aff/#f4f7fb/#e8eef6/#dbe4f0/#2b7de9/#909399/#f5f7fa/#dcdfe6/#303133/#f8fafc/#7b879c/rgba(15,23,42/rgba(37,99,235`） | 首轮 1 命中 `uni.scss` 的 `#007aff`，更新后 0 命中 |
| 2 | `npm run type-check`（`vue-tsc --noEmit`） | EXIT=0，0 error |
| 3 | `npm run build:h5` | EXIT=0（`DONE  Build complete.`），uni.scss 更新后复跑仍 EXIT=0 |
| 4 | `npm run build:mp-weixin` | EXIT=0（`DONE  Build complete.`），`dist/build/mp-weixin/app.json` 主包 9 页 + 分包 11 页不变 |
| 5 | H5 实测登录页（`http://localhost:5173/#/pages/login/index`） | 卡片背景 `rgb(255,255,255)`；登录按钮 `rgb(0,113,227)` = `#0071e3`；页面底 `rgb(245,245,247)` = `#f5f5f7`；无紫色渐变 |
| 6 | H5 实测活动页 | 页面底 `#f5f5f7`、白色卡片、文字 `rgb(29,29,31)`、选中 Tab 指示器 `rgb(0,113,227)`、无紫色元素 |
| 7 | H5 实测个人中心 | 8 个管理菜单卡片白底、文字 `rgb(29,29,31)`、无紫色；底部「我的」选中色 `rgb(0,113,227)`、未选中 `rgb(110,110,115)` |
| 8 | H5 实测数据看板 | 4 张统计卡片白底、边框 `rgb(232,232,237)`、条形图 `rgb(0,113,227)`、无紫色元素 |

截图证据（浏览器临时目录）：`login_page.jpg`、`activity_page.jpg`、`mine_page.jpg`、`dashboard.jpg`、`bottom_tab_activity.jpg`（`C:\Users\joel\AppData\Local\Temp\trae\screenshots\`）。

## 4. 偏差与处理

| 编号 | 现象 | 处理 |
| --- | --- | --- |
| DV-APPLE-01 | 静态扫描首轮发现 `src/uni.scss` 仍含 `$uni-color-primary: #007aff` 等旧色值 | 同步更新为苹果色板（主色/文本/背景/边框/文章色），更新后静态扫描 0 命中并复跑双端 build 通过 |
| DV-APPLE-02 | `wd-desktop.scss` 仅含无色值的 `#fff` 白底 | 保持不动，白底符合苹果色板 `#ffffff`，无多余改动 |
| DV-APPLE-03 | `casp-theme.scss` 存在成功/警告/错误语义色（绿/橙/红） | 按 D-2 保留语义色，只收敛看板指标卡与趋势条的装饰性多色 |
| DV-APPLE-04 | `build:h5`/`build:mp-weixin` 重写 `dist/build/` 产物 | 属正常构建产物更替；源码改动仅上表样式/页面 `<style>` 与 `pages.json` |

## 5. 回滚方式

本轮涉及文件均含历史未提交改动，禁止 `git checkout --` 整文件覆盖。回滚按 §1 逆向恢复旧色值（旧主色 `#2563eb/#1d4ed8/#4f46e5/#7c3aed`、旧背景 `#f4f7fb/#f8fafc`、旧边框 `#e8eef6/#dbe4f0`、旧文本 `#172033/#334155/#475569/#7b879c/#94a3b8`、旧 tabBar `#007aff/#999999/#F8F8F8` 等）。
