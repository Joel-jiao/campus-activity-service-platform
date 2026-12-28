# 活动页表格与 Tab 左右对齐及显示延迟修复 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-table-align-09-17-43 |
| 日期 | 2026-12-28 |
| 依据 | 用户补充反馈：选中的表格滚动容器（`.uni-scroll-view`）与 Tab 容器（`.wd-tabs__nav-container`）未左右对齐，且表格显示延迟 |
| 类型 | 前端组件重构（uni-app H5 + 微信小程序双端） |
| 根因 | ① `wd-table` 列宽固定求和 870px，容器宽 1002px 时表格内容只占左侧 870px，右侧留白 132px，与上方 Tab 右边界不齐；② `wd-table` 根节点 `content-box` + 1px 边框使内部 `scroll-view` 左移 0.67px、右溢 0.67px（`.wd-table` right 1035.33 vs Tab right 1034）；③ `wd-table` 仍保留 `@scroll` 100ms 防抖回写 `state.scrollLeft` 并绑定 `:scrollLeft`，且表头依赖 `wd-table-col` 子组件异步注册列定义，导致表头/列宽首帧与滚动显示延迟 |
| 目标 | ① 表格外框左右边界与 Tab 容器完全对齐，列宽在宽屏按比例铺满、窄屏保持横向滚动；② 表头与表体行同一 `scroll-view` 内同步滚动，移除滚动事件防抖回写与 `scrollLeft` 绑定；③ 表格同步渲染、无首帧列注册延迟；④ 保持既有列配置、插槽（action/completed/totalScore）、空态与分页交互不变 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 自研轻量表格 | `CaspTable.vue` 不再使用 `wd-table`/`wd-table-col`，改为 `scroll-view(scroll-x)` + `view`/`text` 行主序表格；表头与数据行由 props 同步渲染，无子组件注册、无 `@scroll`/`:scrollLeft` 回写 |
| D-1 | 对齐与铺满 | 根节点 `box-sizing: border-box; width: 100%; border: 1px solid #e8e8ed`，外框与 Tab 左右边界一致；内层 `width: 列宽合计 px; min-width: 100%`，单元格 `flex: <w> 0 <w>px`，宽屏按列宽比例拉伸铺满，窄屏保持列宽横向滚动 |
| D-2 | 视觉与 API 兼容 | 保持 `CaspTableColumn`（prop/label/width/align/slot/formatter）、`columns/rows/emptyText` props 与三类静态插槽不变；44px 行高、斑马纹、边框、空态与苹果色板保持一致 |
| D-3 | 不改项 | 不改活动页分页逻辑、其他页面、后端/`api/**`/`api/generated`/受保护文件/`sql/**`；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-TA-1 | `.casp-table` 与 `.wd-tabs__nav-container` 的 left/right 完全一致（32/1034） |
| G-TA-2 | 宽屏下最后一列表头 right 与表格 inner right 对齐（差值 < 0.1px），列宽铺满容器无右侧留白 |
| G-TA-3 | 表头首列与表体首列 left 一致；组件内无 `@scroll` / `scrollLeft` / `debounce`；表头与数据行同步渲染 |
| G-TA-4 | `type-check`、`test`、`build:h5`、`build:mp-weixin` 均 EXIT=0；三件套落盘 + 根 `plan.md` 回写；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/components/CaspTable.vue` 单文件，可 `git diff` 回退；无接口/数据/依赖变更。
