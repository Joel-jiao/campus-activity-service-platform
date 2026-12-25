# 下线「我的报名」页并收敛 tabBar 为 3 项（Build）

> Plan：[DEL-my-signups-10-30-05-plan.md](./DEL-my-signups-10-30-05-plan.md) · Task：[DEL-my-signups-10-30-05-task.md](./DEL-my-signups-10-30-05-task.md)
> 执行时间：2026-12-25 10:30～10:35（Asia/Shanghai）· 执行环境：前端 `caspUniapp/`（本机 `dev:h5` 5173、`dev:mp-weixin` 开发进程保持运行未重启）

## 1. 改动文件清单

| 类型 | 路径 | 说明 |
| --- | --- | --- |
| 删除 | `caspUniapp/src/pages/my-signups/index.vue` | 下线「我的报名」页（107 行），清空目录 `pages/my-signups/` |
| 修改 | [caspUniapp/src/pages.json](../../caspUniapp/src/pages.json) | 移除 `pages/my-signups/index` 注册项；移除 `tabBar.list` 中「我的报名」项（tabBar 收敛为 活动 / 通知 / 我的 3 项） |
| 修改 | [caspUniapp/src/pages/notification/index.vue](../../caspUniapp/src/pages/notification/index.vue#L50-L51) | `NOTIFICATION_TAB_INDEX` 2→1，注释同步 `0 活动 / 1 通知 / 2 我的`（未读角标仍落在「通知」） |
| 修改 | [caspUniapp/src/styles/casp-theme.scss](../../caspUniapp/src/styles/casp-theme.scss) | 删除 9 处 `.my-signups` 选择器（tab 页底部留白 4 处、信息行/标题 hover/卡片内边距/超宽屏上限 5 处），不动其他页面样式 |
| 修改 | [caspUniapp/src/pages/checkin/index.vue](../../caspUniapp/src/pages/checkin/index.vue#L63) | 注释「返回来源页（我的报名/详情）」→「返回来源页（详情）」，无逻辑改动 |
| 新增 | `doc/2026-12-25/DEL-my-signups-10-30-05-plan.md` / `-task.md` / `-build.md` | 本轮三件套 |
| 回写 | [plan.md](../../plan.md) | 表头版本 v3.10.1→**v3.10.2**、前端基线、§2.3 现状注、§10 看板、§11、§12 变更记录 |
| 回写 | [doc/2026-12-18/前端开发文档.md](../../doc/2026-12-18/前端开发文档.md) | 文档版本 v1.14→**v1.15**；主包页数 10→9、tabBar 4 项→3 项、通知角标 index=2→1 |

未改动：后端 Java 代码、`api/modules/signUp.ts`（`/activitySignUp/my/list/page/vo` 仍被活动页「我的活动」Tab 与详情页使用）、`pages/activity/index.vue`、`pages/mine/index.vue`、受保护文件、配置与 SQL；不写库；未 commit。

## 2. 改动要点

- **页面下线**：`pages/my-signups/index.vue` 删除并移除路由注册，原地址 `/#/pages/my-signups/index` 不再有页面组件；「我的报名」既有能力已被替代——活动页「我的活动」Tab 查看报名记录与完成状态，详情页提供「取消报名」「去签到」入口。
- **tabBar 收敛**：`pages.json` tabBar 仅保留 3 项：`pages/activity/index`（活动）、`pages/notification/index`（通知）、`pages/mine/index`（我的）。
- **角标索引联动**：通知页 `setTabBarBadge/removeTabBarBadge` 索引随 tabBar 调整由 2 改为 1。
- **样式清理**：`casp-theme.scss` 仅移除 `.my-signups` 选择器项，组合选择器其余页面（`.activity-list`/`.notification`/`.mine`/`.feedback`/`.credit`/`.dashboard` 等）保持不变。
- **静态核对**：`caspUniapp/src` 全量检索 `my-signups` 命中 0；活动页 5 个 Tab、详情页 25 字段、接口封装均未受影响。

## 3. 验证结果

| # | 校验项 | 结果 |
| --- | --- | --- |
| 1 | `caspUniapp/src` 检索 `my-signups` | 0 命中（样式/路由/页面全部清零） |
| 2 | `npm run type-check`（`vue-tsc --noEmit`） | EXIT=0，0 error |
| 3 | `npm run build:h5` | EXIT=0（`DONE  Build complete.`） |
| 4 | `npm run build:mp-weixin` | EXIT=0（`DONE  Build complete.`）；`dist/build/mp-weixin/app.json` 主包 9 页、tabBar 3 项（活动/通知/我的），`dist/build` 内 `my-signups` 检索 0 |
| 5 | H5 实测（`http://localhost:5173`，账号 `2023010101` 登录） | 底部 tabBar 仅 3 项「活动 / 通知 / 我的」，无「我的报名」；活动页渲染 5 个 Tab（活动预告/可参加活动/我的活动/综测成绩统计/活动分数统计） |
| 6 | H5 通知角标实测 | 切到「通知」页后未读角标显示在中间「通知」tab（`通知 4`），「我的」tab 无角标 |
| 7 | H5 旧地址实测 | 访问 `http://localhost:5173/#/pages/my-signups/index` 内容区空白，无「我的报名」页面渲染 |

截图证据（浏览器临时目录）：`activity_page.jpg`（活动页 3 项 tabBar + 5 Tab）、`my-signups-page.jpg`（旧地址空白页）。

## 4. 偏差与处理

| 编号 | 现象 | 处理 |
| --- | --- | --- |
| DV-DEL-01 | 通知页未读角标索引原硬编码 `2`（对应旧 4 项 tabBar 的通知位） | 同步改为 `1`，H5 实测角标正确落在「通知」tab，避免回归为打到「我的」 |
| DV-DEL-02 | `npm run build:h5`/`build:mp-weixin` 重写 `dist/build/` 产物，触发系统回收站记录旧构建产物 | 属正常构建产物更替；`dist/` 非源码，源码改动仅上表 5 个文件 |
| DV-DEL-03 | 本机 5173 为既有开发进程，未重启 | `pages.json` 变更由 uni-app vite 开发服务自动热更新，浏览器实测已生效（tabBar 3 项 + 旧路由空白） |

## 5. 回滚方式

```powershell
git checkout -- caspUniapp/src/pages.json caspUniapp/src/pages/notification/index.vue caspUniapp/src/pages/checkin/index.vue caspUniapp/src/styles/casp-theme.scss
git restore --source=HEAD -- caspUniapp/src/pages/my-signups/index.vue
```

（`checkin/index.vue` 含更早轮次未提交的 CORE 改动，回滚时需仅恢复注释行，避免覆盖既有改动。）
