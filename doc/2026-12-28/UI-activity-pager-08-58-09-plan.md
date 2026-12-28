# 活动页表格横向滚动表头延迟修复与分页显示 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-activity-pager-08-58-09 |
| 日期 | 2026-12-28 |
| 依据 | 用户反馈：活动页/首页表格左右滑动时首行/表头跟随延迟，应分页显示提高性能（附 H5 活动页截图） |
| 类型 | 前端 UI 性能与交互修复（uni-app H5 + 微信小程序双端） |
| 根因 | ① `CaspTable.vue` 使用 `wd-table` 默认 `fixed-header=true`，表头与表体是两个独立 `scroll-view`，表体 `@scroll` 经 `debounce(handleScroll, 100, { leading: false })` 延迟 100ms 后才回写 `state.scrollLeft` 同步表头，故横向滑动时表头明显滞后；② 活动页 5 个 Tab 采用 `onReachBottom` 无限追加（`usePagedList.loadMore` concat），行数持续累积导致表格 DOM 膨胀，同时底部仅显示「上拉加载更多/没有更多了」 |
| 目标 | ① 表头与表体在同一滚动容器内同步横向滚动，消除跟随延迟；② 活动页 5 个 Tab 改为分页显示（每页 10 条，仅保留当前页记录），移除上拉追加，提供上一页/下一页分页栏；③ 其余列表页（通知/评价/学分/管理端）保持原无限追加行为不变 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 表头同步滚动 | `CaspTable.vue` 给 `wd-table` 显式传 `:fixed-header="false"`，走 wot-design-uni 单 `scroll-view` 分支：表头行与表体在同一 `.wd-table__inner` 内原生同步滚动，不再依赖 100ms 防抖的 `scrollLeft` 双向同步；分页后单页最多 10 行，无需纵向吸顶表头 |
| D-1 | 分页能力扩展 | `usePagedList` 新增 `page`（当前页码）、`totalPages`（总页数，至少 1）与 `goPage(target)`：仅保留目标页记录（替换而非 concat）、页码钳制在 `1..totalPages`；`refresh`/`loadMore`/`reload` 原有语义与返回值保持不变，其他页面零回归 |
| D-2 | 活动页分页 | `pages/activity/index.vue` 5 个 Tab 统一 `PAGE_SIZE = 10`；移除 `onReachBottom`、`loadMoreActive`、`activeCount/activeFinished` 与「上拉加载更多」foot；新增分页栏（`wd-pagination` 上一页/下一页 + 当前页/总页数 + 共 N 条，`hide-if-one-page=false`），无数据时不显示；切换 Tab / 筛选变更 / 下拉刷新回到第 1 页；翻页失败走 `handleAuthError` |
| D-3 | 双端与兼容 | 仅使用 `wd-pagination`（wot-design-uni 跨端组件）与既有 CSS，不引入新依赖；分页栏样式沿用苹果色板 token；`onPullDownRefresh` 仍刷新当前 Tab 第 1 页 |
| D-4 | 不改项 | 不改后端、`api/**`、`api/generated`、受保护文件（`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录/探针页）、`sql/**`；不改其他页面分页行为；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-UI-1 | `CaspTable.vue` 显式 `:fixed-header="false"`，活动页表格横向滚动为单 `scroll-view`（表头/表体同容器，无 `scrollLeft` 防抖同步） |
| G-UI-2 | 活动页 5 个 Tab 使用 `goPage` 分页：每页最多 10 行、切换页码替换列表；无 `onReachBottom` / `上拉加载更多` / `loadMoreActive` 残留；分页栏显示共 N 条与页码 |
| G-UI-3 | `usePagedList` 原 `refresh/loadMore/reload` 语义不变，其他页面调用零改动；`npm run test` 全绿 |
| G-UI-4 | `npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin` 均 EXIT=0；三件套落盘 + 根 `plan.md` 回写；未 commit |

## 3. 回滚

仅涉及前端 3 个文件（`CaspTable.vue`、`hooks/usePagedList.ts`、`pages/activity/index.vue`），可 `git diff` 单文件回退；无数据库、无接口、无依赖变更。
