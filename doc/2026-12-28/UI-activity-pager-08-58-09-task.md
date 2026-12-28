# 活动页表格横向滚动表头延迟修复与分页显示 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-activity-pager-08-58-09 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-activity-pager-08-58-09-plan.md)（D-0～D-4） |
| 出口 | G-UI-1～G-UI-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 确认 `CaspTable.vue` 使用 `wd-table` 默认 `fixedHeader=true`；阅读 `wd-table.vue` 确认表头/表体双 `scroll-view` + `debounce(handleScroll, 100, { leading: false })` 为延迟根因。
- [x] T0.2 确认活动页 5 个 Tab 当前为 `usePagedList` + `onReachBottom` 无限追加，`usePagedList` 无按页替换能力。

## T1 表格横向滚动修复

- [x] T1.1 `src/components/CaspTable.vue` `wd-table` 显式传 `:fixed-header="false"`，使表头行与表体位于同一 `scroll-view` 内同步滚动。
- [x] T1.2 复核 `CaspTable` 列宽、边框、空态、插槽（action/completed/totalScore）不受影响。

## T2 分页能力与活动页改造

- [x] T2.1 `src/hooks/usePagedList.ts` 新增 `page`、`totalPages`、`goPage(target)`（按页替换列表、页码钳制），保持 `refresh/loadMore/reload` 原语义不变。
- [x] T2.2 `src/pages/activity/index.vue` 5 个 Tab 传 `PAGE_SIZE = 10`；移除 `onReachBottom`/`loadMoreActive`/`activeCount`/`activeFinished` 与 foot 上拉提示。
- [x] T2.3 新增分页栏（`wd-pagination` + 共 N 条，无数据隐藏）；翻页调用 `goPage` 并捕获 `handleAuthError`；Tab 切换/筛选/下拉刷新回第 1 页。

## T3 验证

- [x] T3.1 静态检索活动页无 `onReachBottom`/`上拉加载更多`/`loadMoreActive`；`CaspTable` 含 `:fixed-header="false"`。
- [x] T3.2 `npm run type-check`、`npm run test`、`npm run build:h5`、`npm run build:mp-weixin` 均 EXIT=0。
- [x] T3.3 检查 `git diff` 仅涉及 3 个前端源码文件，无后端/受保护文件改动，未 commit。

## T4 文档与回写

- [x] T4.1 落盘三件套（plan/task/build）。
- [x] T4.2 回写根 `plan.md`：表头版本/当前阶段/前端基线、§2.1、§2.4、§10、§12。
