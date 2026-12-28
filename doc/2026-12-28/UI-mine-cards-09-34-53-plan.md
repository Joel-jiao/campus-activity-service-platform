# 个人中心三个操作按钮统一为菜单卡片样式 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-cards-09-34-53 |
| 日期 | 2026-12-28 |
| 依据 | 用户浏览器选中 `.btns`（我的学分/我的评价/登出 三个 `wd-button`）与 `.menu-item`（学分管理卡片），要求三个按钮样式统一为 `menu-item` 一致的卡片样式；AskUserQuestion 选择「卡片+标题描述」 |
| 类型 | 前端页面样式统一（uni-app H5 + 微信小程序双端） |
| 根因 | 个人中心 `pages/mine/index.vue` 底部操作区仍是 `.btns` + 3 个 `wd-button`，与上方 `.menu` 中的 `menu-item` 卡片视觉不统一 |
| 目标 | ① 「我的学分 / 我的评价 / 登出」改为 `menu-item` 卡片（标题 + 一行说明），并入同一 `.menu` 网格；② 角色菜单逻辑与登出逻辑不变；③ 移除失效的 `.btns` 结构与 `.mine .btns` 样式 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 卡片化并入菜单网格 | 新增 `ACTION_MENUS`（我的学分-查看学分明细与汇总 / 我的评价-查看我提交的活动评价 / 登出-退出当前登录账号），`menus` 按角色返回 `[...ADMIN_MENUS, ...ACTION_MENUS]`、`[...HOST_MENUS, ...ACTION_MENUS]`、`ACTION_MENUS` |
| D-1 | 统一点击分发 | `MenuItem` 增加可选 `action?: 'logout'`；模板 `@click="onMenuClick(item)"`，`action==='logout'` 走既有 `onLogout()`，其余 `uni.navigateTo(item.url)`；删除 `goCredit`/`goFeedback` |
| D-2 | 清理失效样式 | 删除 `casp-theme.scss` 中 `.mine .btns`（基础 + 768px 桌面两处），保留 `.mine .menu*` 与通用 `.btns` |
| D-3 | 不改项 | 不改登录/登出接口与守卫、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`api/**`、后端、`sql/**`；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-MC-1 | 个人中心 `.menu-item` 卡片包含「我的学分 / 我的评价 / 登出」三项及各自说明文案，页面无 `.btns` / `uni-button` |
| G-MC-2 | 管理员 8+3=11 张卡片、host 1+3=4 张、user 3 张；登出点击仍执行登出并跳登录页 |
| G-MC-3 | `type-check`、`test` 33/33、`build:h5`、`build:mp-weixin` 均 EXIT=0 |
| G-MC-4 | 三件套落盘 + 根 `plan.md` 回写；仅改 `mine/index.vue` 与 `casp-theme.scss`；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/pages/mine/index.vue` 与 `caspUniapp/src/styles/casp-theme.scss` 两个前端文件，可 `git diff` 回退；无接口/数据/依赖变更。
