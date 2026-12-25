# 管理工作台按钮迁入个人中心并精简个人中心按钮（Build）

> Plan：[UI-mine-admin-menu-11-25-49-plan.md](./UI-mine-admin-menu-11-25-49-plan.md) · Task：[UI-mine-admin-menu-11-25-49-task.md](./UI-mine-admin-menu-11-25-49-task.md)
> 执行时间：2026-12-25 11:25～11:40（Asia/Shanghai）· 执行环境：前端 `caspUniapp/`（本机 `dev:h5` 5173 开发进程保持运行未重启）

## 1. 改动文件清单

| 类型 | 路径 | 说明 |
| --- | --- | --- |
| 修改 | [caspUniapp/src/pages/mine/index.vue](../../caspUniapp/src/pages/mine/index.vue) | 新增工作台菜单区块（`ADMIN_MENUS` 8 项 / `USER_MENUS`「我发起的活动」，按 `role==='admin'` 切换）；删除「刷新用户信息」「上传头像」「管理工作台/发起人工作台」按钮及 `onRefresh`/`onChooseAvatar`/`doUploadAvatar`/`goAdmin`/`adminLabel`/头像常量/未用导入；保留资料卡、我的学分、我的评价、登出、`requireLogin()` |
| 删除 | `caspUniapp/src/pages-admin/index/index.vue` | 下线管理工作台页（原菜单 + 返回个人中心），清空目录 `pages-admin/index/` |
| 修改 | [caspUniapp/src/pages.json](../../caspUniapp/src/pages.json) | `subPackages[pages-admin].pages` 移除 `index/index`，分包页数 12→11 |
| 修改 | [caspUniapp/src/pages-admin/activity-form/index.vue](../../caspUniapp/src/pages-admin/activity-form/index.vue#L681)、[dashboard/index.vue](../../caspUniapp/src/pages-admin/dashboard/index.vue#L127)、[user-manage/index.vue](../../caspUniapp/src/pages-admin/user-manage/index.vue#L192)、[category-manage/index.vue](../../caspUniapp/src/pages-admin/category-manage/index.vue#L142)、[operation-log/index.vue](../../caspUniapp/src/pages-admin/operation-log/index.vue#L116)、[notification-send/index.vue](../../caspUniapp/src/pages-admin/notification-send/index.vue#L102)、[activity-audit/index.vue](../../caspUniapp/src/pages-admin/activity-audit/index.vue#L115) | 7 处兜底跳转 `uni.reLaunch({ url: '/pages-admin/index/index' })` → `uni.switchTab({ url: '/pages/mine/index' })` |
| 修改 | [caspUniapp/src/styles/casp-theme.scss](../../caspUniapp/src/styles/casp-theme.scss) | `.portal` 菜单样式迁移为 `.mine .menu*`（含 768px 2 列、1024px 4 列、hover 反馈）；删除 `.portal` header/btns 与媒体查询中的 `.portal` 页面宽度规则；`/* 个人中心菜单 */` 注释同步 |
| 新增 | `doc/2026-12-25/UI-mine-admin-menu-11-25-49-plan.md` / `-task.md` / `-build.md` | 本轮三件套 |
| 回写 | [plan.md](../../plan.md) | 表头版本 v3.10.3→**v3.10.4**、前端基线、当前阶段、§2.3 现状、§10 看板、§11、§12 变更记录 |
| 回写 | [doc/2026-12-18/前端开发文档.md](../../doc/2026-12-18/前端开发文档.md) | 版本 v1.16→**v1.17**；管理端分包 12→11 页、个人中心口径、头像上传下线、工作台入口下线 |

未改动：后端 Java 代码、数据库、`api/**`、`generated`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录/探针页、管理子页业务逻辑与权限守卫、tabBar；未写库、未 commit。

## 2. 改动要点

- **菜单迁移**：原工作台页按角色过滤的 8 项管理菜单（数据看板/活动管理/活动审核/分类管理/学分管理/通知群发/审计日志/用户管理）与普通用户 1 项（我发起的活动）平铺到个人中心资料卡下方，名称/描述/跳转 URL 与原工作台一致；`requireLogin()` 仍保留。
- **按钮精简**：个人中心仅保留「我的学分」「我的评价」「登出」三个按钮；删除「上传头像」「刷新用户信息」「管理工作台/发起人工作台」及其对应逻辑与未用导入，避免死代码。
- **工作台页下线**：删除 `pages-admin/index/index.vue` 与路由注册；7 个管理子页在无历史页面栈时的兜底返回改 `uni.switchTab({ url: '/pages/mine/index' })`（个人中心为 tabBar 页）。
- **样式迁移**：`.portal .menu*` 规则迁为 `.mine .menu*`，保留 1→2→4 列响应式、卡片阴影与 hover 上浮；删除已无页面的 `.portal` header/btns/页面宽度规则。
- **静态核对**：`caspUniapp/src` 检索 `pages-admin/index/index`、`上传头像`、`刷新用户信息`、`管理工作台`、`发起人工作台`、`.portal` 均 0 命中。

## 3. 验证结果

| # | 校验项 | 结果 |
| --- | --- | --- |
| 1 | `caspUniapp/src` 静态检索 | `pages-admin/index/index`、`上传头像`、`刷新用户信息`、`管理工作台`、`发起人工作台`、`.portal` 均 0 命中 |
| 2 | `npm run type-check`（`vue-tsc --noEmit`） | EXIT=0，0 error |
| 3 | `npm run build:h5` | EXIT=0（`DONE  Build complete.`） |
| 4 | `npm run build:mp-weixin` | EXIT=0（`DONE  Build complete.`）；`dist/build/mp-weixin/app.json` 主包 9 页、分包 11 页（`index/index` 已移除），产物检索 `pages-admin/index/index` 0 命中 |
| 5 | H5 实测管理员（`http://localhost:5173`，账号 `admin`） | 个人中心展示 8 个管理菜单（数据看板/活动管理/活动审核/分类管理/学分管理/通知群发/审计日志/用户管理）+ 3 个按钮（我的学分/我的评价/登出）；无上传头像/刷新用户信息/管理工作台按钮；点击「数据看板」进入 `/#/pages-admin/dashboard/index` 并正常展示 |
| 6 | H5 实测学生（账号 `2023010101`） | 个人中心仅展示 1 个菜单「我发起的活动」+ 3 个按钮（我的学分/我的评价/登出）；8 个管理菜单与上传头像/刷新用户信息/管理工作台均不存在 |
| 7 | H5 旧地址实测 | 访问 `http://localhost:5173/#/pages-admin/index/index` 页面空白（0 节点），不再渲染管理工作台 |

截图证据（浏览器记录）：管理员个人中心 `shot-06660adf-721f-4cc1-9c84-26772cf32a1a.jpg`、数据看板 `shot-230e6445-5d8d-44ab-abd5-5f7744be2686.jpg`、学生个人中心 `shot-3c88f5b3-d4f0-4d02-9c08-48406c93d709.jpg`、旧地址空白 `C:\Users\joel\AppData\Local\Temp\trae\screenshots\admin_workbench_check.jpg`。

## 4. 偏差与处理

| 编号 | 现象 | 处理 |
| --- | --- | --- |
| DV-MINE-01 | 删除 `pages-admin/index/index` 后，7 个管理子页无页面栈时的兜底 `reLaunch` 会指向已下线路由 | 同步将 7 处兜底改为 `uni.switchTab({ url: '/pages/mine/index' })`，指向 tabBar 个人中心 |
| DV-MINE-02 | `.portal` 多套响应式规则同时作用于菜单与页面容器宽度 | 仅迁移 `.mine .menu*` 菜单规则，删除 `.portal` header/btns/页面宽度规则，个人中心宽度沿用 `.mine` 既有 960/1040 上限 |
| DV-MINE-03 | `npm run build:h5`/`build:mp-weixin` 重写 `dist/build/` 产物 | 属正常构建产物更替；源码改动仅上表 5 组文件 |
| DV-MINE-04 | 本机 5173 为既有开发进程，未重启 | `pages.json` 与页面改动由 uni-app vite 开发服务热更新生效，H5 实测已验证 |

## 5. 回滚方式

本轮涉及文件均含历史未提交改动，禁止 `git checkout --` 整文件覆盖。回滚需按 §1 逆向恢复：恢复 `pages-admin/index/index.vue`、`pages.json` 的 `index/index` 注册、7 处 `switchTab` 为 `reLaunch`、还原 `mine/index.vue` 被删按钮/逻辑与菜单区块、还原 `casp-theme.scss` 的 `.portal` 规则。
