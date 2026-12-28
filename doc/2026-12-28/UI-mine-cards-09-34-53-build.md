# 个人中心三个操作按钮统一为菜单卡片样式 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-cards-09-34-53 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-mine-cards-09-34-53-plan.md)（D-0～D-3）· [task](./UI-mine-cards-09-34-53-task.md) |
| 入口基线 | `pages/mine/index.vue` 底部 `.btns` 内 3 个 `wd-button`（我的学分/我的评价/登出），与上方 `.menu` 的 `menu-item` 卡片样式不一致 |
| 出口结论 | **G-MC-1～G-MC-4 全部达成**：三项操作改为 `menu-item` 卡片（标题+说明）并入菜单网格，`.btns` 结构与 `.mine .btns` 样式清理；`type-check` / `test` 33/33 / 双端 build 全绿；H5 实测通过；未 commit |

---

## 0. 门禁对照（G-MC-1～G-MC-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-MC-1** 卡片化并入菜单 | ✅ 达成 | 浏览器实测 `.menu-item` 11 张，末尾三项：我的学分（查看学分明细与汇总）/ 我的评价（查看我提交的活动评价）/ 登出（退出当前登录账号）；`.btns` 0 个、`uni-button` 0 个 |
| **G-MC-2** 角色菜单与登出逻辑 | ✅ 达成 | admin 8+3=11 张（实测）；host 1+3、user 3 由 `menus` computed 拼接逻辑保证；登出项 `action='logout'` 仍调用原 `onLogout()`（接口登出 + 清 token/store + 跳登录页） |
| **G-MC-3** 构建与测试 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| **G-MC-4** 文档与合规 | ✅ 达成 | 三件套落盘 + 根 `plan.md` 回写；仅改 2 个前端源码文件；未改后端/`api/**`/受保护文件/`sql/**`；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages/mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue) | ① 删除 `.btns` 区块与 3 个 `wd-button`；② 新增 `ACTION_MENUS`：我的学分（查看学分明细与汇总 → `/pages/credit/index`）、我的评价（查看我提交的活动评价 → `/pages/feedback/index`）、登出（退出当前登录账号，`action: 'logout'`）；③ `MenuItem` 增可选 `action?: 'logout'`；`menus` 按角色返回 `[...ADMIN_MENUS, ...ACTION_MENUS]` / `[...HOST_MENUS, ...ACTION_MENUS]` / `ACTION_MENUS`；④ 模板 `@click="onMenuClick(item)"`，`onMenuClick` 对 `action==='logout'` 调 `onLogout()`、其余 `uni.navigateTo(item.url)`；删除 `go`/`goCredit`/`goFeedback` |
| [caspUniapp/src/styles/casp-theme.scss](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/styles/casp-theme.scss) | 删除 `.mine .btns`（2 列网格）与 `.mine .btns uni-button/button` 基础规则、768px 桌面 `.mine .btns`（3 列）规则；`.mine .menu*` 与通用 `.btns` 保持不变 |
| [doc/2026-12-28/UI-mine-cards-09-34-53-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-mine-cards-09-34-53-plan.md)（新增） | 根因、D-0～D-3、G-MC-1～4、回滚 |
| [doc/2026-12-28/UI-mine-cards-09-34-53-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-mine-cards-09-34-53-task.md)（新增） | T0 基线 / T1 改动 / T2 验证 / T3 回写 |
| [doc/2026-12-28/UI-mine-cards-09-34-53-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-mine-cards-09-34-53-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.15→**v3.10.16**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：登出/登录接口封装、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`api/**`、`api/generated/**`、后端 Java/测试、`sql/**`；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 3 文件 33/33 PASS |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 浏览器实测 | `localhost:5173/#/pages/mine/index`（admin）evaluate | `.menu-item` 共 11 张（8 管理菜单 + 我的学分/我的评价/登出），三项卡片含对应说明文案；`.btns` 0 个、`uni-button` 0 个 |

**边界说明**：host（1+3=4 张）与 user（3 张）卡片数量由 `menus` computed 拼接逻辑保证，未单独切换账号实测；登出点击沿用原 `onLogout()` 实现未改动，未在浏览器实际触发登出。
