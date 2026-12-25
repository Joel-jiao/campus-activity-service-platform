# 苹果风格配色体系样式改造（Task）

> 对应 Plan：[UI-apple-theme-11-36-52-plan.md](./UI-apple-theme-11-36-52-plan.md)
> 批准口径锁定：D-0 零写库/零 DDL；D-1 按苹果色板映射（主色 `#0071e3`、hover `#0077ed`、active/链接 `#0066cc`、背景 `#f5f5f7`、卡片 `#fff`、文本 `#1d1d1f`、次级 `#6e6e73`、深灰 `#424245`、边框 `#d2d2d7/#e8e8ed`）；D-2 语义状态色（成功/警告/错误）保留，看板多色装饰收敛为蓝+中性灰；D-3 深色/黑色层级 token 预留，不做暗色模式与版式改动；D-4 只改颜色值与必要注释，不改布局/脚本/路由/受保护逻辑；D-5 Build 后回写根 `plan.md`（v3.10.5）与《前端开发文档》（v1.18）并验证双端构建与 H5 实测。
> 约束：仅前端 `caspUniapp/`；不写库；不 commit。

## ASCII 实施顺序图

```
T1 tokens 色板 → T2 casp-theme 配色替换 → T3 wd-desktop/组件/页面/ pages.json 色值
  → T4 静态扫描 + type-check + 双端 build → T5 H5 实测 → T6 build 文档 + 回写文档
```

## T1 设计 Token

- [x] T1.1 `caspUniapp/src/styles/design-tokens.scss`：`--casp-*` 切换苹果色板（主色/文本/背景/边框/圆角阴影色相），新增深色表面与亮蓝预留 token。
- [x] T1.2 同步 `--wot-*` 主题变量映射（theme/文本/背景/边框/输入框）并更新注释。

## T2 主题样式

- [x] T2.1 `caspUniapp/src/styles/casp-theme.scss`：更新 17 个 `$c-*` 变量与 rgba/渐变/阴影色相。
- [x] T2.2 替换全部旧蓝紫/冷灰蓝硬编码 hex；看板多色装饰收敛为蓝 + 中性墨色/灰阶；保留语义状态色。

## T3 组件、页面与配置

- [x] T3.1 `wd-desktop.scss`、`components/CaspTable.vue`、`components/DateTimePicker.vue` 硬编码色值对齐新色板。
- [x] T3.2 `pages/login/index.vue`、`pages/wx-login/index.vue`、`pages/activity/index.vue`、`pages-admin/activity-form/index.vue` 仅替换 `<style>` 颜色值。
- [x] T3.3 `pages.json`：tabBar `selectedColor`/`color` 与导航/页面背景色更新为苹果色板。

## T4 静态与构建验证

- [x] T4.1 `caspUniapp/src` 检索旧主色/旧背景边框值命中 0；苹果 token 齐全。
- [x] T4.2 `npm run type-check` EXIT=0。
- [x] T4.3 `npm run build:h5` EXIT=0。
- [x] T4.4 `npm run build:mp-weixin` EXIT=0。

## T5 H5 实测

- [x] T5.1 登录页白卡 + 苹果蓝按钮/聚焦正常。
- [x] T5.2 活动页浅灰底/白卡/黑字/蓝色交互正常。
- [x] T5.3 个人中心菜单卡片与按钮配色正常。
- [x] T5.4 数据看板单蓝+中性灰指标正常，底部 tabBar 选中蓝 `#0071e3`。

## T6 文档

- [x] T6.1 写 build 文档 `doc/2026-12-25/UI-apple-theme-11-36-52-build.md`。
- [x] T6.2 回写根 `plan.md`（v3.10.4→v3.10.5）。
- [x] T6.3 回写 `doc/2026-12-18/前端开发文档.md`（v1.17→v1.18）。
