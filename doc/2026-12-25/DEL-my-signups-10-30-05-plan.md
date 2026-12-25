# 下线「我的报名」页并收敛 tabBar 为 3 项（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEL-my-signups-10-30-05 |
| 日期 | 2026-12-25 |
| 目标 | 删除学生端「我的报名」页 `pages/my-signups/index`，底部原生 tabBar 仅保留「活动 / 通知 / 我的」3 项 |
| 范围 | 仅前端 `caspUniapp/`：删除页面文件、`pages.json`（注册项 + tabBar 项）、通知页角标索引与注释、主题样式中的 `.my-signups` 选择器、相关注释；不改后端代码、不改接口封装、不改受保护文件；不 commit |

## 1. 现状（执行前核对）

- `caspUniapp/src/pages/my-signups/index.vue` 为 F3 引入的 tab2 页面（我的报名：`listMySignUpVOByPage` 分页 + 状态徽标 + 取消报名 / 去签到）。
- 活动页 `pages/activity/index.vue` 已重构为核心页，第二个 Tab 行含「我的活动」（第 3 个 Tab），数据源同为 `POST /api/activitySignUp/my/list/page/vo`（`listMySignUpVOByPage`），展示 10 列（活动名称/发起单位/起止时间/活动大类/活动类别/积分学时/完成状态/联系电话/放大镜操作）。
- 活动详情页 `pages/activity-detail/index.vue` 已提供「取消报名」（`cancelSignUp`）与「去签到」（跳 `pages/checkin/index`）入口，删除「我的报名」后原有操作能力不缺失。
- 通知页 `pages/notification/index.vue` 顶部通知角标使用硬编码 `NOTIFICATION_TAB_INDEX = 2`（注释口径 `0 活动 / 1 我的报名 / 2 通知 / 3 我的`）；删除「我的报名」tab 后必须改为 `1`，否则未读角标会错打到「我的」。
- `caspUniapp/src/styles/casp-theme.scss` 共 9 处 `.my-signups` 选择器（tab 页底部留白/信息行/标题 hover/卡片内边距/超宽屏上限），仅服务被删页面。
- `caspUniapp/src` 内 `my-signups` 其余引用仅剩 `pages.json`（page 注册 + tabBar）与上述样式；`api/modules/signUp.ts` 的「我的报名分页」注释对应接口仍被活动页与详情页使用，保持不动。
- 本机 `npm run dev:h5`（5173）与 `npm run dev:mp-weixin` 两个开发进程正在运行，改动后需确认 H5 热更新生效及双端 build 通过。

## 2. 方案

| 编号 | 改动 | 说明 |
| --- | --- | --- |
| D-1 | 删除 `caspUniapp/src/pages/my-signups/index.vue`（及空目录 `pages/my-signups/`） | 页面彻底下线，保留 `/pages/my-signups/index` 历史 URL 不再可访问 |
| D-2 | `caspUniapp/src/pages.json`：移除 `pages` 数组中 `pages/my-signups/index` 注册项；移除 `tabBar.list` 中「我的报名」项 | tabBar 收敛为 3 项：活动（`pages/activity/index`）、通知（`pages/notification/index`）、我的（`pages/mine/index`） |
| D-3 | `caspUniapp/src/pages/notification/index.vue`：`NOTIFICATION_TAB_INDEX` 由 `2` 改为 `1`，注释同步为 `0 活动 / 1 通知 / 2 我的` | 修正未读角标索引，避免指向「我的」 |
| D-4 | `caspUniapp/src/styles/casp-theme.scss`：删除 9 处 `.my-signups` 选择器（含逗号分隔组合选择器中的该项） | 清理失效样式，不影响其他页面 |
| D-5 | `caspUniapp/src/pages/checkin/index.vue` 第 63 行注释「返回来源页（我的报名/详情）」→「返回来源页（详情）」 | 仅注释文案与实际入口对齐，无逻辑改动 |

不做：不改 `api/modules/signUp.ts`（接口仍被活动页「我的活动」与详情页使用）；不改活动页 5 个 Tab；不改 `mine/index.vue`；不删 `casp-theme.scss` 中其他页面样式；不改后端、不写库、不 commit。

## 3. 验证

1. 静态：`caspUniapp/src` 内 `my-signups` 代码引用归零（仅允许接口注释/历史文档）。
2. `npm run type-check` 0 error。
3. `npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
4. H5 实测（http://localhost:5173）：底部 tabBar 仅 3 项「活动 / 通知 / 我的」；活动页「我的活动」Tab 正常；通知页未读角标落在「通知」；访问 `/#/pages/my-signups/index` 不再渲染我的报名页（404/无该页）。
5. 回写根 `plan.md`（表头版本/前端基线/§2.3 现状注/§10 看板/§11/§12 变更记录）与《前端开发文档》tabBar 口径。

## 4. 回滚

- `git checkout -- caspUniapp/src/pages.json caspUniapp/src/pages/notification/index.vue caspUniapp/src/styles/casp-theme.scss caspUniapp/src/pages/checkin/index.vue`，并恢复 `caspUniapp/src/pages/my-signups/index.vue`（可从 `git show HEAD:caspUniapp/src/pages/my-signups/index.vue` 取回）。
