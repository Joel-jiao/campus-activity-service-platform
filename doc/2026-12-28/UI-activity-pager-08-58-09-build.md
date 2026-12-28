# 活动页表格横向滚动表头延迟修复与分页显示 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-activity-pager-08-58-09 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-activity-pager-08-58-09-plan.md)（D-0～D-4）· [task](./UI-activity-pager-08-58-09-task.md) |
| 入口基线 | `wd-table` 默认 `fixedHeader=true`（表头/表体双 `scroll-view` + `debounce(handleScroll, 100, { leading: false })` 同步）；活动页 5 Tab 为 `usePagedList` + `onReachBottom` 无限追加 |
| 出口结论 | **G-UI-1～G-UI-4 全部达成**；表头与表体单 `scroll-view` 同步横向滚动；活动页 5 Tab 改为每页 10 条分页显示（`wd-pagination` + 共 N 条），移除上拉追加；`type-check` / `test` / 双端 build 全绿；H5 实测分页栏与表头同步滚动通过；未 commit |

---

## 0. 门禁对照（G-UI-1～G-UI-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-UI-1** 表头同步滚动 | ✅ 达成 | [CaspTable.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/components/CaspTable.vue#L3-L4) `wd-table` 显式 `:fixed-header="false"`；走 `wd-table.vue` 非固定表头单 `scroll-view` 分支，表头行与表体位于同一 `.wd-table__inner` 内原生同步滚动 |
| **G-UI-2** 活动页分页 | ✅ 达成 | [pages/activity/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/activity/index.vue#L108-L117) 新增 `wd-pagination` + 共 N 条分页栏；5 个 Tab 统一 `PAGE_SIZE = 10` 与 `goPage`；`onReachBottom` / `loadMoreActive` / `activeCount` / `activeFinished` / 「上拉加载更多」全部移除（静态检索仅剩 `wd-pagination` 1 处命中） |
| **G-UI-3** hook 兼容与测试 | ✅ 达成 | [usePagedList.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/hooks/usePagedList.ts#L27-L91) 新增 `page` / `totalPages` / `goPage`，`refresh` / `loadMore` / `reload` 原语义未改，其余页面零改动；`npm run test` 3 文件 33/33 PASS |
| **G-UI-4** 构建、文档与合规 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run build:h5` EXIT=0；`npm run build:mp-weixin` EXIT=0；H5 实测（`localhost:5174`）分页栏可见、横向滚动表头与表体对齐、无「上拉加载更多」；三件套落盘 + 根 `plan.md` 回写；仅改 3 个前端源码文件；未 commit |

---

## 1. 实际改动文件清单与要点

### 1.1 前端源码（3 个文件）

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/components/CaspTable.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/components/CaspTable.vue#L3-L4) | `wd-table` 显式传 `:fixed-header="false"`，表头行与表体合并到同一 `scroll-view` 内，横向滑动原生同步，消除双滚动容器 100ms 防抖同步造成的表头跟随延迟；分页后单页 ≤10 行，无需纵向吸顶表头 |
| [caspUniapp/src/hooks/usePagedList.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/hooks/usePagedList.ts#L20-L91) | 新增 `page`（当前页码）、`totalPages`（总页数，至少 1）与 `goPage(target)`（页码钳制 `1..totalPages`，按页拉取后**替换**列表而非 concat，`finished` 按目标页与总页数判定）；`refresh` / `loadMore` / `reload` 保持原有追加模式语义与返回结构不变，其他列表页零回归 |
| [caspUniapp/src/pages/activity/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/activity/index.vue#L108-L117) | ① 模板底部「上拉加载更多」foot 替换为分页栏：`共 N 条`（加载中追加 `· 加载中…`）+ `wd-pagination`（上一页/下一页、当前页/总页数，`hide-if-one-page=false`），`activeTotal=0` 时隐藏；② 新增 `PAGE_SIZE = 10`，5 个 Tab 的 `usePagedList` 均按 10 条/页；③ 新增 `activePaged` / `activeTotal` / `activePage` / `onPageChange`，翻页调用 `goPage` 并 `handleAuthError`；④ 删除 `onReachBottom` 导入与监听、`loadMoreActive`、`activeCount`、`activeFinished`；⑤ Tab 切换 / 筛选变更 / 下拉刷新仍走 `refresh()` 回到第 1 页；⑥ 新增 `.pager` / `.pager-total` 样式（白底圆角、右对齐统计） |

### 1.2 文档

| 文件 | 改动要点 |
| --- | --- |
| [doc/2026-12-28/UI-activity-pager-08-58-09-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-activity-pager-08-58-09-plan.md)（新增） | 根因、D-0～D-4、G-UI-1～4、回滚 |
| [doc/2026-12-28/UI-activity-pager-08-58-09-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-activity-pager-08-58-09-task.md)（新增） | T0 基线 / T1 表头修复 / T2 分页改造 / T3 验证 / T4 回写 |
| [doc/2026-12-28/UI-activity-pager-08-58-09-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-activity-pager-08-58-09-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.12→**v3.10.13**、更新日期、前端基线、当前阶段；§2.1 新增行；§2.3 新增现状说明；§2.4 新增终态；§10 新增看板行；§12 新增 v3.10.13 记录 |

未改动：后端 Java/测试、`api/**`、`api/generated/**`、受保护文件（`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录/探针页）、`sql/**`、其他页面分页行为；工作区既有改动（`pages/login/index.vue`、`sql/create_table.sql` 等前序轮次遗留）未触碰；未 commit。

---

## 2. 根因与实现说明

- **表头延迟根因**：`CaspTable.vue` 未传 `fixedHeader`，`wd-table` 默认 `fixedHeader=true`，渲染为表头、表体两个独立 `scroll-view`；表体 `@scroll` 经 `debounce(handleScroll, 100, { leading: false })` 延迟 100ms 才更新 `state.scrollLeft`，再由 `:scrollLeft` 驱动表头滚动，导致横向滑动时表头明显滞后。
- **修复方式**：`:fixed-header="false"` 切换到 wot-design-uni 单 `scroll-view` 分支，表头行（`.wd-table__header-row`）与表体（`.wd-table__content`）同处 `.wd-table__inner` 内，横向滚动由浏览器/小程序原生同步完成，无防抖延迟；分页后单页最多 10 行，取消纵向吸顶不影响可用性。
- **分页方式**：`usePagedList` 追加 `goPage` 分页模式（仅保留当前页 records），活动页每页 10 条；Tab 切换、筛选变更、下拉刷新均 `refresh()` 回到第 1 页；分页栏使用跨端 `wd-pagination`，双端行为一致。

---

## 3. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0，0 error |
| 前端单测 | `npm run test`（`caspUniapp`） | 3 文件 33/33 PASS（format 12 / http 11 / auth 10） |
| H5 生产构建 | `npm run build:h5`（`caspUniapp`） | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin`（`caspUniapp`） | EXIT=0，`DONE Build complete.` |
| 静态检索 | 活动页检索 `onReachBottom` / `上拉加载更多` / `loadMoreActive` | 0 命中；`wd-pagination` 1 处；`CaspTable` 含 `:fixed-header="false"` |
| H5 浏览器实测 | `npm run dev:h5`（端口 5174）→ 浏览器登录 `2023010101 / 12345678` → 活动页 | 登录成功进入活动页；分页栏显示「共 1 条 / 上一页 / 1 / 1 / 下一页」；表格横向滚动后表头行与数据行保持对齐同步移动；页面无「上拉加载更多」；实测后已停止 dev server |

**边界说明**：当前本地库「活动预告」Tab 仅 1 条记录，浏览器实测无法触发多页翻页；`goPage` 多页替换逻辑由代码实现、`type-check` 与双端构建覆盖，待库中存在 >10 条数据时可直接观察第 2 页行变化。本次未改动数据/后端/接口。
