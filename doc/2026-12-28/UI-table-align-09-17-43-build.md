# 活动页表格与 Tab 左右对齐及显示延迟修复 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-table-align-09-17-43 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-table-align-09-17-43-plan.md)（D-0～D-3）· [task](./UI-table-align-09-17-43-task.md) |
| 入口基线 | `CaspTable.vue` 基于 `wd-table`（`:fixed-header="false"`）：列宽合计 870px < 容器 1002px，右侧留白约 132px；`.wd-table` content-box + 边框导致内部滚动区偏移 0.67px；仍带 100ms 防抖 `@scroll` + `:scrollLeft` 回写与 `wd-table-col` 子组件注册 |
| 出口结论 | **G-TA-1～G-TA-4 全部达成**；`CaspTable` 改为轻量行主序表格，外框与 Tab 左右完全对齐、列宽铺满、无滚动防抖回写与列注册延迟；`type-check` / `test` 33/33 / 双端 build 全绿；未 commit |

---

## 0. 门禁对照（G-TA-1～G-TA-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-TA-1** 外框与 Tab 对齐 | ✅ 达成 | 浏览器实测：`.wd-tabs__nav-container` 32..1034（1002），`.casp-table` 32..1034（1002），left/right 完全一致 |
| **G-TA-2** 列宽铺满 | ✅ 达成 | 最后表头单元格（操作）right = 1033.344，`.casp-table__inner` right = 1033.333（Δ0.01px）；8 列宽度按比例铺满（161.03/115.02/161.03/161.03/126.52/92.01/115.02/69.01） |
| **G-TA-3** 同步渲染与滚动 | ✅ 达成 | [CaspTable.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/components/CaspTable.vue) 改为 `scroll-view(scroll-x)` + `view`/`text`，无 `wd-table`/`wd-table-col`、无 `@scroll`/`scrollLeft`/`debounce`；表头与数据行由 props 同步渲染；实测表头首列与表体首列 left 均为 32.667（Δ0） |
| **G-TA-4** 验证、文档与合规 | ✅ 达成 | `type-check` EXIT=0；`test` 33/33 PASS；`build:h5` EXIT=0；`build:mp-weixin` EXIT=0；三件套落盘 + 根 `plan.md` 回写；仅改 `CaspTable.vue` 1 个前端源码文件；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/components/CaspTable.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/components/CaspTable.vue) | 整体重写为轻量跨端表格：① 根 `.casp-table` `box-sizing: border-box; width: 100%; border: 1px solid #e8e8ed; border-radius: 12px`，外框左右边界与 Tab 一致；② `scroll-view(scroll-x)` 内 `.casp-table__inner` 行主序渲染表头行 + 数据行，表头与表体同一滚动容器原生同步，无 `@scroll`/`:scrollLeft`/防抖回写；③ `innerStyle` 为 `width: 列宽合计px; min-width: 100%`，单元格 `flex: <w> 0 <w>px`，宽屏按列宽比例拉伸铺满、窄屏保持列宽横向滚动；④ 保留 `CaspTableColumn` 接口、`columns/rows/emptyText` props、`action/completed/totalScore` 静态插槽、`formatter`、空态、斑马纹、44px 行高与苹果色板配色 |
| [doc/2026-12-28/UI-table-align-09-17-43-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-table-align-09-17-43-plan.md)（新增） | 根因、D-0～D-3、G-TA-1～4、回滚 |
| [doc/2026-12-28/UI-table-align-09-17-43-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-table-align-09-17-43-task.md)（新增） | T0 基线 / T1 重构 / T2 验证 / T3 回写 |
| [doc/2026-12-28/UI-table-align-09-17-43-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-table-align-09-17-43-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.13→**v3.10.14**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：活动页分页逻辑、`usePagedList.ts`、其他页面、后端 Java/测试、`api/**`、`api/generated/**`、受保护文件、`sql/**`；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 3 文件 33/33 PASS |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 浏览器实测（修复前） | `localhost:5174` 活动页 evaluate | Tab 32..1034；`.wd-table` 32..1035.33；`.wd-table__wrapper` 32.67..1034.67；`.wd-table__inner` 32.67..902.67（宽 870，右侧留白约 132px） |
| H5 浏览器实测（修复后） | `localhost:5174` 活动页 evaluate | Tab 32..1034（1002）；`.casp-table` 32..1034（1002）；`.casp-table__scroll`/`.casp-table__inner`/表头行/数据行 32.67..1033.33（1000.67，1px 边框内缩）；最后表头 right 1033.344 vs inner right 1033.333；表头首列与表体首列 left 均 32.667 |

**边界说明**：当前桌面视口容器宽 1000.67px > 列宽合计 870px，列宽自动铺满、无水平溢出（浏览器实测 scrollWidth=clientWidth）；窄视口下 inner 保持 870px 由 `scroll-view(scroll-x)` 原生横向滚动，表头与表体同容器同步，未在窄视口单独复测。实测后 dev server 已停止。
