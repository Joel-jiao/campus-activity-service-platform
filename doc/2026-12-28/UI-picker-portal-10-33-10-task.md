# 弹窗内选择器无法关闭修复 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-picker-portal-10-33-10 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-picker-portal-10-33-10-plan.md)（D-0～D-3） |
| 出口 | G-PK-1～G-PK-5 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 定位选中 DOM：`uni-picker-view-group` 选项「启用/停用」→ `pages-admin/category-manage/index.vue` 弹窗内「状态」`wd-picker`（`formStatusLabels = ['启用','停用']`）。
- [x] T0.2 核对 `wot-design-uni@1.14.0` 源码：`wd-picker` 弹层为 `wd-popup position="bottom" hide-when-close=false`，关闭后保留 DOM 并应用 `wd-slide-up-leave-to`（`translate3d(0,100%,0)`）；`wd-picker` 提供 `rootPortal` 属性（H5 `<teleport to="body">`）。
- [x] T0.3 无头 Chrome 复现（CDP，admin，390×844）：弹层打开 rect `[27,289,335,266]`（非底部）；点「完成」后仍可见 rect `[27,555,335,266]`、class 停在 `wd-slide-up-leave-to`；祖先链中 modal `wd-popup--center` 计算 `transform: matrix(1,0,0,1,-167.695,-133.188)`。
- [x] T0.4 排查全部 `wd-picker`：位于 `wd-popup` 弹窗内的仅 `category-manage`（状态）与 `user-manage`（角色）；其余为页面级筛选/表单选择器，不在 transform 容器内。

## T1 修复

- [x] T1.1 `pages-admin/category-manage/index.vue` 弹窗内状态 `wd-picker` 增加 `root-portal`。
- [x] T1.2 `pages-admin/user-manage/index.vue` 弹窗内角色 `wd-picker` 增加 `root-portal`。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 CDP 实测分类管理：弹层打开 rect `[0,573,390,271]`、`portaledToBody=true`；拖动选「停用」+ 点「完成」后 rect `[0,844,390,271]`（完全出屏）、状态单元格显示「停用」、弹窗「确定」按钮 `elementFromPoint` 为按钮本身。
- [x] T2.4 CDP 实测用户管理：弹层打开 rect `[0,573,390,271]`、`portaledToBody=true`；点「完成」后 rect `[0,844,390,271]`（完全出屏）。
- [x] T2.5 `git diff` 本轮仅两处 `root-portal`（及本轮文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段、§2.1、§2.3、§2.4、§10、§12。
