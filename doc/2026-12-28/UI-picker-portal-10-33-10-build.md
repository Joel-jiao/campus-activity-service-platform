# 弹窗内选择器无法关闭修复 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-picker-portal-10-33-10 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-picker-portal-10-33-10-plan.md)（D-0～D-3）· [task](./UI-picker-portal-10-33-10-task.md) |
| 入口基线 | 分类管理「新增/编辑分类」弹窗内「状态」`wd-picker`（选项 启用/停用）：选择器弹层出现在页面中部，点「完成/取消」后仍停留在视口内（`wd-slide-up-leave-to`），遮挡弹窗下方区域且无法再次点击状态选择器；`user-manage` 弹窗内「角色」选择器同因 |
| 出口结论 | **G-PK-1～G-PK-5 全部达成**：两处弹窗内 `wd-picker` 增加 `root-portal` 后弹层脱离 modal 的 `transform` 包含块，打开锚定视口底部、确认/取消完全滑出视口、选值正常回填；`type-check` EXIT=0、`test` 33/33、双端 build EXIT=0、H5 实测通过；未 commit |

---

## 0. 门禁对照（G-PK-1～G-PK-5）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-PK-1** 分类管理弹层定位与关闭 | ✅ 达成 | CDP 实测（admin，390×844）：修复前弹层打开 rect `[27,289,335,266]`、点完成后仍可见 `[27,555,335,266]`（class `wd-slide-up-leave-to`）、祖先 modal `wd-popup--center` `transform: matrix(1,0,0,1,-167.695,-133.188)`；修复后打开 rect `[0,573,390,271]`（573+271=844 视口底）、`portaledToBody=true`，点完成后 rect `[0,844,390,271]`（完全出屏） |
| **G-PK-2** 选值与交互 | ✅ 达成 | 拖动选择器至「停用」并点「完成」后，弹窗状态单元格显示 `状态\|停用`；弹窗「确定」按钮中心 `elementFromPoint` 为 `UNI-BUTTON.wd-button is-primary is-small is-round`（无遮挡）；截图确认页面无残留弹层 |
| **G-PK-3** 用户管理弹层定位与关闭 | ✅ 达成 | CDP 实测（admin，390×844）：角色选择器打开 rect `[0,573,390,271]`、`portaledToBody=true`；点「完成」后 rect `[0,844,390,271]` |
| **G-PK-4** 构建与测试 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| **G-PK-5** 文档与合规 | ✅ 达成 | 三件套落盘 + 根 `plan.md` 回写；仅改 `category-manage/index.vue`、`user-manage/index.vue`；未改后端/`api/**`/`api/generated`/受保护文件/`sql/**`；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages-admin/category-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/category-manage/index.vue#L53-L59) | 弹窗内「状态」`wd-picker` 增加 `root-portal` 属性（弹层经 `wd-root-portal` teleport 到 body，脱离 modal 的 transform 包含块） |
| [caspUniapp/src/pages-admin/user-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/user-manage/index.vue#L67-L73) | 弹窗内「角色」`wd-picker` 增加 `root-portal` 属性（同类隐患一并修复） |
| [doc/2026-12-28/UI-picker-portal-10-33-10-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-picker-portal-10-33-10-plan.md)（新增） | 根因、D-0～D-3、G-PK-1～5、回滚 |
| [doc/2026-12-28/UI-picker-portal-10-33-10-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-picker-portal-10-33-10-task.md)（新增） | T0 基线 / T1 修复 / T2 验证 / T3 回写 |
| [doc/2026-12-28/UI-picker-portal-10-33-10-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-picker-portal-10-33-10-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.20→**v3.10.21**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：`wot-design-uni` 源码、页面级筛选选择器（活动页/分类/用户/活动管理/签到管理/报名管理/学分管理/审计日志/通知发送/看板/活动表单）、后端、`api/**`、`api/generated/**`、受保护文件、`sql/**`；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 3 文件 33/33 PASS |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 实测（分类管理） | `localhost:5173/#/pages-admin/category-manage/index`（admin，CDP 无头 Chrome，真实鼠标事件） | 打开「新增分类」→ 点「状态」：弹层 rect `[0,573,390,271]`、`portaledToBody=true`；拖动选「停用」→ 点「完成」：弹层 rect `[0,844,390,271]` 完全出屏，单元格显示 `状态\|停用`，弹窗「确定」可点击；截图确认无残留遮挡 |
| H5 实测（用户管理） | `localhost:5173/#/pages-admin/user-manage/index`（admin，CDP） | 打开「新增用户」→ 点「角色」：弹层 rect `[0,573,390,271]`、`portaledToBody=true`；点「完成」：弹层 rect `[0,844,390,271]` 完全出屏 |

**边界说明**：H5 已按真实鼠标事件实测两处弹窗内选择器；页面级筛选选择器未逐一回归（未改动，且不在 transform 容器内）；微信小程序端 `root-portal` 走 `<root-portal>` 分支，仅构建通过，未真机复测。
