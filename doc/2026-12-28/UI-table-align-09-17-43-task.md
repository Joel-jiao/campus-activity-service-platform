# 活动页表格与 Tab 左右对齐及显示延迟修复 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-table-align-09-17-43 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-table-align-09-17-43-plan.md)（D-0～D-3） |
| 出口 | G-TA-1～G-TA-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 浏览器实测：Tab 容器 32..1034（1002），`.casp-table` 32..1034，`.wd-table` 32..1035.33，`.wd-table__wrapper` 32.67..1034.67，`.wd-table__inner` 宽 870（右侧留白约 132px）。
- [x] T0.2 确认 `wd-table` 仍保留 `debounce(handleScroll, 100)` + `:scrollLeft` 绑定及 `wd-table-col` 子组件注册。

## T1 重构 CaspTable

- [x] T1.1 `CaspTable.vue` 改为 `scroll-view(scroll-x)` + `view`/`text` 行主序表格，移除 `wd-table`/`wd-table-col`。
- [x] T1.2 根节点 `box-sizing: border-box; width: 100%`，边框计入宽度，左右边界与 Tab 一致。
- [x] T1.3 内层 `width: 列宽合计 px; min-width: 100%`，单元格按列宽比例 `flex-grow` 铺满宽屏、窄屏保持列宽横向滚动。
- [x] T1.4 保留列接口、三类静态插槽、空态、斑马纹、44px 行高与苹果色板样式。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run test` 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 浏览器复测：`.casp-table` 32..1034 与 Tab 对齐；表头首列/表体首列 left 均为 32.667；最后表头 right 1033.344 vs inner right 1033.333（Δ0.01px）。
- [x] T2.4 `git diff` 仅 `CaspTable.vue`（及本轮文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段、§2.1、§2.3、§2.4、§10、§12。
