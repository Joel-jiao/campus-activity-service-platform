# 下线「我的报名」页并收敛 tabBar 为 3 项（Task）

> 对应 Plan：[DEL-my-signups-10-30-05-plan.md](./DEL-my-signups-10-30-05-plan.md)
> 约束：仅前端 `caspUniapp/`；不改后端/接口封装/受保护文件；不写库；不 commit。

## T1 删除页面与路由

- [x] T1.1 删除 `caspUniapp/src/pages/my-signups/index.vue` 及空目录。
- [x] T1.2 `caspUniapp/src/pages.json` 移除 `pages/my-signups/index` 页面注册项。
- [x] T1.3 `caspUniapp/src/pages.json` 移除 `tabBar.list` 中「我的报名」项，保留活动/通知/我的 3 项。

## T2 联动修正

- [x] T2.1 `caspUniapp/src/pages/notification/index.vue`：`NOTIFICATION_TAB_INDEX` 2→1，注释同步 `0 活动 / 1 通知 / 2 我的`。
- [x] T2.2 `caspUniapp/src/styles/casp-theme.scss`：删除 9 处 `.my-signups` 选择器及组合选择器中的该项。
- [x] T2.3 `caspUniapp/src/pages/checkin/index.vue`：第 63 行注释「我的报名/详情」→「详情」。

## T3 静态与构建验证

- [x] T3.1 全 `caspUniapp/src` 检索 `my-signups`：仅剩 `signUp.ts` 接口业务注释（可接受），无页面/路由/样式引用。
- [x] T3.2 `npm run type-check` EXIT=0。
- [x] T3.3 `npm run build:h5` EXIT=0。
- [x] T3.4 `npm run build:mp-weixin` EXIT=0。

## T4 H5 实测（localhost:5173）

- [x] T4.1 打开 `http://localhost:5173/#/pages/activity/index`：底部 tabBar 为 3 项（活动/通知/我的），无「我的报名」。
- [x] T4.2 活动页「我的活动」Tab 正常渲染。
- [x] T4.3 通知页未读角标落在「通知」tab（index=1）。
- [x] T4.4 访问 `/#/pages/my-signups/index` 不再渲染我的报名页。

## T5 文档回写

- [x] T5.1 写 build 文档 `doc/2026-12-25/DEL-my-signups-10-30-05-build.md`。
- [x] T5.2 回写根 `plan.md`：表头版本 v3.10.1→v3.10.2 / 前端基线、§2.3 现状注、§10 看板、§11、§12 变更记录。
- [x] T5.3 回写 `doc/2026-12-18/前端开发文档.md` tabBar 口径（4 项→3 项、通知角标 index=1、页面清单）。
