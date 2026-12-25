# 管理工作台按钮迁入个人中心并精简个人中心按钮（Task）

> 对应 Plan：[UI-mine-admin-menu-11-25-49-plan.md](./UI-mine-admin-menu-11-25-49-plan.md)
> 批准口径锁定：D-0 零写库/零 DDL；D-1 菜单原样平铺到个人中心（admin 8 项 / 普通用户「我发起的活动」）；D-2 删除管理工作台/发起人工作台入口按钮；D-3 删除上传头像、刷新用户信息按钮及对应逻辑；D-4 删除 `pages-admin/index/index` 页面并将 7 个管理子页兜底跳转改为个人中心；D-5 `.portal` 菜单样式迁移为 `.mine .menu*`；D-6 Build 后回写根 `plan.md` 与《前端开发文档》。
> 约束：仅前端 `caspUniapp/`；不改后端/接口封装/受保护文件；不写库；不 commit。

## ASCII 实施顺序图

```
T1 mine 页菜单迁移与按钮精简 → T2 工作台页下线与路由/子页兜底 → T3 样式迁移
  → T4 静态检索 + type-check + 双端 build → T5 H5 实测 → T6 build 文档 + 回写文档
```

## T1 个人中心页面改造

- [x] T1.1 `caspUniapp/src/pages/mine/index.vue`：迁入 `ADMIN_MENUS`（8 项）与 `USER_MENUS`（1 项）及按 `role === 'admin'` 切换的 `menus` computed，模板新增菜单区块（`menu`/`menu-item`/`menu-name`/`menu-desc`，`@click="go(item.url)"`）。
- [x] T1.2 删除「刷新用户信息」「上传头像」「管理工作台/发起人工作台」三处按钮，以及 `onRefresh`/`onChooseAvatar`/`doUploadAvatar`/`goAdmin`/`adminLabel`/`AVATAR_MAX_BYTES`/`AVATAR_EXTS` 与未用导入（`getLoginUser`、`uploadFile`、`errorToast`）。
- [x] T1.3 保留资料卡、我的学分、我的评价、登出、`requireLogin()` 与登出逻辑。

## T2 工作台页下线与联动

- [x] T2.1 删除 `caspUniapp/src/pages-admin/index/index.vue` 及空目录 `pages-admin/index/`。
- [x] T2.2 `caspUniapp/src/pages.json` 移除 `subPackages[pages-admin].pages` 中 `index/index` 项。
- [x] T2.3 7 个管理子页（activity-form、dashboard、user-manage、category-manage、operation-log、notification-send、activity-audit）兜底跳转改为 `uni.switchTab({ url: '/pages/mine/index' })`。

## T3 样式迁移

- [x] T3.1 `caspUniapp/src/styles/casp-theme.scss`：`.portal .menu*` 迁移为 `.mine .menu*`（含 768px 2 列、1024px 4 列、hover 反馈）。
- [x] T3.2 删除 `.portal` header/btns 及媒体查询中的 `.portal` 页面宽度规则，更新注释。

## T4 静态与构建验证

- [x] T4.1 `caspUniapp/src` 检索 `pages-admin/index/index`、上传头像/刷新用户信息/管理工作台按钮文案：代码命中 0。
- [x] T4.2 `npm run type-check` EXIT=0。
- [x] T4.3 `npm run build:h5` EXIT=0。
- [x] T4.4 `npm run build:mp-weixin` EXIT=0，`dist/build/mp-weixin/app.json` 分包页数 11。

## T5 H5 实测（localhost:5173）

- [x] T5.1 管理员账号登录：个人中心展示 8 个管理菜单 + 我的学分/我的评价/登出，无被删按钮；点击菜单可进入。
- [x] T5.2 普通学生账号（如 `2023010101`）：个人中心仅展示「我发起的活动」+ 我的学分/我的评价/登出。
- [x] T5.3 原地址 `/#/pages-admin/index/index` 不再渲染管理工作台。

## T6 文档

- [x] T6.1 写 build 文档 `doc/2026-12-25/UI-mine-admin-menu-11-25-49-build.md`。
- [x] T6.2 回写根 `plan.md`（版本/现状/看板/变更记录）。
- [x] T6.3 回写 `doc/2026-12-18/前端开发文档.md` 对应口径。
