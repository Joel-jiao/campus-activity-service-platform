# 管理工作台按钮迁入个人中心并精简个人中心按钮（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-admin-menu-11-25-49 |
| 日期 | 2026-12-25 |
| 目标 | 将 `pages-admin/index/index` 管理工作台中的菜单按钮全部平铺到 `pages/mine/index` 个人中心；个人中心不再保留「管理工作台/发起人工作台」入口按钮；删除「上传头像」「刷新用户信息」按钮 |
| 范围 | 仅前端 `caspUniapp/`：`mine/index.vue`、`pages-admin/index/index.vue`（拟删除）、`pages.json`、`styles/casp-theme.scss`、7 个管理子页的兜底返回跳转；不改后端、不改接口封装、不改受保护文件；不 commit |
| 本轮交付 | 仅 Plan 文档；用户批准后再写 Task 并进入 Build |

## 0. 决策点（D-0～D-6，需确认）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与数据隔离 | 本轮纯前端页面/样式改动，不涉及数据库与后端接口 | 零 DDL、零写库、零物理删除；仅改前端源码与文档 |
| D-1 | 工作台菜单在个人中心的呈现 | 原 `pages-admin/index/index.vue` 按 `role==='admin'` 显示 8 项菜单（数据看板/活动管理/活动审核/分类管理/学分管理/通知群发/审计日志/用户管理），普通用户仅「我发起的活动」1 项 | 在 `pages/mine/index.vue` 资料卡与操作按钮之间平铺同一套菜单（名称/描述/跳转 URL 保持原样），按 `store.state.role === 'admin'` 切换；不新增二次确认或分组 |
| D-2 | 「管理工作台/发起人工作台」入口按钮 | 当前 mine 页有 `goAdmin()` 主按钮，跳 `/pages-admin/index/index`；用户明确「不要管理工作台按钮」 | 删除该按钮、`goAdmin`、`adminLabel` 及 `computed` 中的角色文案逻辑 |
| D-3 | 「上传头像」「刷新用户信息」按钮 | 当前 mine 页有 `onRefresh`（刷新用户信息）与 `onChooseAvatar`/`doUploadAvatar`（上传头像）；用户明确删除 | 删除两个按钮及对应方法、头像校验常量（`AVATAR_MAX_BYTES`/`AVATAR_EXTS`）、不再使用的导入（`getLoginUser`、`uploadFile`、`errorToast`）；保留「我的学分」「我的评价」「登出」及原有登录守卫/登出逻辑 |
| D-4 | `pages-admin/index/index` 工作台页面去留 | 页面仅包含菜单 + 「返回个人中心」；另有 7 个管理子页在 `getCurrentPages().length <= 1` 时 `uni.reLaunch` 兜底回 `/pages-admin/index/index`（activity-form、dashboard、user-manage、category-manage、operation-log、notification-send、activity-audit） | 删除 `pages-admin/index/index.vue` 与 `pages.json` 中该页面注册项；7 个子页兜底跳转改为 `uni.switchTab({ url: '/pages/mine/index' })`；原工作台地址不再渲染页面 |
| D-5 | 样式迁移 | `casp-theme.scss` 中 `.portal` 负责工作台 header/菜单/按钮及响应式 1→2→4 列、hover；`.mine` 负责个人中心标题/资料卡/按钮网格 | 把菜单样式迁移到 `.mine .menu` / `.mine .menu-item` / `.mine .menu-name` / `.mine .menu-desc`（含 768px 2 列、1024px 4 列、hover 反馈）；删除 `.portal` 全部选择器及媒体查询中的 `.portal` 规则；`.mine .btns` 保持现有 2 列网格（3 个按钮时第三个换行） |
| D-6 | 文档同步 | 根 `plan.md` 与《前端开发文档》记录了「mine 管理台入口」「工作台 8 菜单」「mine 上传头像/刷新用户信息」口径 | Build 完成后回写根 `plan.md`（版本/现状/看板/变更记录等）与《前端开发文档》对应口径；本轮 Plan 不改文档 |

## 1. 现状（执行前核对）

- [pages-admin/index/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/index/index.vue)：`requireLogin()`；`ADMIN_MENUS` 8 项、`USER_MENUS` 1 项（我发起的活动 → `/pages-admin/activity-manage/index`），按 `role === 'admin'` 切换；底部「返回个人中心」`uni.switchTab` 回 `/pages/mine/index`。
- [pages/mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue)：资料卡展示 id/userName/userRole/studentNo；按钮区共 6 个：刷新用户信息、上传头像、我的学分、我的评价、管理工作台/发起人工作台、登出。
- [pages.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages.json)：主包 9 页 + `pages-admin` 分包 12 页（含 `index/index`，标题「管理工作台」）；tabBar 3 项（活动/通知/我的）。
- [casp-theme.scss](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/styles/casp-theme.scss)：`.mine` 样式见 L1062–L1107；`.portal` 样式见 L1109–L1219，响应式见 L1797、L2058–L2087、L2296–L2302、L2336–L2338、L2455–L2459。
- 7 个管理子页的兜底返回：`uni.reLaunch({ url: '/pages-admin/index/index' })`，位置分别为 activity-form L681、dashboard L127、user-manage L192、category-manage L142、operation-log L116、notification-send L102、activity-audit L115。
- 代码内其余 `pages-admin/index` 引用仅 `mine/index.vue` 的 `goAdmin()`；`activity-manage`、`signup-manage`、`checkin-manage`、`credit-manage`、`activity-form` 均无指向该工作台页的入口（除活动表单保存后兜底）。
- 工作区存在大量历史未提交改动（含上述文件），回滚不可用 `git checkout --`，只能按本轮改动逆向恢复。

## 2. 方案与改动面

| 文件 | 动作 | 要点 |
| --- | --- | --- |
| `caspUniapp/src/pages/mine/index.vue` | 修改 | 新增菜单区块（结构对齐原工作台：`menu`/`menu-item`/`menu-name`/`menu-desc`，`@click="go(item.url)"`，`ADMIN_MENUS`/`USER_MENUS` 原样迁入）；删除「刷新用户信息」「上传头像」「管理工作台/发起人工作台」三处按钮与 `onRefresh`/`onChooseAvatar`/`doUploadAvatar`/`goAdmin`/`adminLabel`/头像常量及未用导入；保留资料卡、我的学分、我的评价、登出、`requireLogin()` |
| `caspUniapp/src/pages-admin/index/index.vue` | 删除 | 页面能力已全部迁入个人中心；同步删除空目录 `pages-admin/index/` |
| `caspUniapp/src/pages.json` | 修改 | 移除 `subPackages[pages-admin].pages` 中 `index/index` 项，其余 11 页不变 |
| `caspUniapp/src/pages-admin/{activity-form,dashboard,user-manage,category-manage,operation-log,notification-send,activity-audit}/index.vue` | 修改 | 7 处兜底跳转 `uni.reLaunch({ url: '/pages-admin/index/index' })` → `uni.switchTab({ url: '/pages/mine/index' })`，其余逻辑不动 |
| `caspUniapp/src/styles/casp-theme.scss` | 修改 | `.portal` 菜单相关选择器迁移为 `.mine .menu*` 并保留 768/1024 响应式与 hover；删除 `.portal` header/btns/页面宽度选择器；更新注释 |

不做：不改后端 Java、数据库、接口封装、`api/**`、`generated`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录/探针页；不改管理子页业务逻辑与权限守卫；不调整 tabBar；不 commit。

## 3. 验证计划

1. 静态检索：`caspUniapp/src` 内 `pages-admin/index/index` 命中 0；`上传头像`/`刷新用户信息`/`管理工作台` 按钮文案命中 0（允许文档/历史注释说明）。
2. `npm run type-check` 0 error；`npm run build:h5`、`npm run build:mp-weixin` 均 EXIT=0；检查 `dist/build/mp-weixin/app.json` 分包页数为 11。
3. H5 实测（`http://localhost:5173`）：
   - 管理员账号登录：个人中心展示 8 个管理菜单 + 我的学分/我的评价/登出，无上传头像/刷新用户信息/管理工作台按钮；点击菜单（如数据看板、活动管理）可正常进入。
   - 普通学生账号（如 `2023010101`）登录：个人中心仅展示「我发起的活动」+ 我的学分/我的评价/登出，无管理菜单。
   - 原地址 `/#/pages-admin/index/index` 不再渲染管理工作台。
   - 管理子页直接访问后保存/返回的兜底跳转落到个人中心。
4. 回写根 `plan.md` 与《前端开发文档》口径。

## 4. 回滚

本轮文件均含历史未提交改动，禁止 `git checkout --` 整文件覆盖。回滚方式：按 §2 表格逆向恢复（恢复已删除的工作台页面与 `pages.json` 注册项、还原 `mine/index.vue` 被删按钮与方法、还原 7 处 `reLaunch`、还原 `.portal` 样式），或使用执行前对本轮涉及文件生成的备份副本恢复。
