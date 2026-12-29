# 报名管理用户筛选改为列表选择 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-signup-user-selector-10-43-05 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./UI-signup-user-selector-10-43-05-plan.md)（D-0～D-4）· [task](./UI-signup-user-selector-10-43-05-task.md) |
| 入口基线 | `signup-manage/index.vue`：无「用户 ID」输入框；筛选入口为「搜索学号/姓名」`wd-input`（`keyword`）+ 状态 `wd-picker`；顶部展示「活动 ID：{{ activityId }}」 |
| 出口结论 | **G-SU-1～G-SU-4 全部达成**：用户筛选改为「全部用户」触发条 + 当前活动报名用户列表选择弹窗（选中回填「姓名（学号）」并按学号过滤、支持清除），移除「活动 ID」文本；`type-check` EXIT=0、双端 build EXIT=0、H5 实测通过；未 commit |

---

## 0. 门禁对照（G-SU-1～G-SU-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-SU-1** 无关键词输入/活动 ID 文本 | ✅ 达成 | 浏览器实测 `inputs: []`、`hasSearchInput:false`、`hasActivityId:false`；页面仅「全部用户」触发条 + 「全部状态」选择器 + 导出按钮 |
| **G-SU-2** 报名用户列表选择与过滤 | ✅ 达成 | 点「全部用户」弹「筛选报名用户」：搜索提示「输入姓名或学号后回车搜索」，列出王浩/陈静/李雪/张同学（含学号与状态）；选「陈静」后触发条变「陈静（2023010105） 清除」、列表「共 1 条」仅显示陈静；点「清除」恢复「全部用户」与「共 4 条」全部记录 |
| **G-SU-3** 构建 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0（`DONE Build complete.`） |
| **G-SU-4** 实测/文档/合规 | ✅ 达成 | H5 实测（activityId=3）通过；三件套落盘 + 根 `plan.md` 回写；本轮仅改 `signup-manage/index.vue`（及文档/plan 回写）；未改后端/受保护文件；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages-admin/signup-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/signup-manage/index.vue) | ① 移除顶部「活动 ID：{{ activityId }}」文本，仅保留活动标题；② 筛选区「搜索学号/姓名」`wd-input` 替换为「全部用户/已选用户」只读触发条（带「清除」），保留状态 `wd-picker`；③ 新增 `UserPickerPopup source="activity" :activity-id="activityId"`（数据源为当前活动报名名单，兼容 host/admin）；④ 选中用户后回填 `selectedUserId`/`filterUserLabel`，`keyword` 设为 `studentNo \|\| userName` 并调用 `onSearch()`，导出沿用同一 `keyword`；⑤ 清除时重置 `selectedUserId`/`filterUserLabel`/`keyword` 并 `onSearch()`；状态筛选、通过/驳回、导出、下拉刷新、上滑加载逻辑不变 |
| [doc/2026-12-29/UI-signup-user-selector-10-43-05-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-signup-user-selector-10-43-05-plan.md)（新增） | 现状核对、D-0～D-4、G-SU-1～4、回滚 |
| [doc/2026-12-29/UI-signup-user-selector-10-43-05-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-signup-user-selector-10-43-05-task.md)（新增） | T0 基线 / T1 改动 / T2 验证 / T3 回写 |
| [doc/2026-12-29/UI-signup-user-selector-10-43-05-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-signup-user-selector-10-43-05-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.23→**v3.10.24**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：后端 Java/测试、`api/**`、`api/generated/**`、`UserPickerPopup.vue`、`casp-theme.scss`、其他页面；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 实测（signup-manage） | `localhost:5173/#/pages-admin/signup-manage/index?activityId=3`（admin） | 无搜索输入框、无活动 ID 文本；「全部用户」→「筛选报名用户」弹窗列出 4 名报名用户 → 选陈静 → 触发条「陈静（2023010105） 清除」、列表「共 1 条」→ 清除恢复「全部用户」「共 4 条」 |
| 改动范围核对 | `git status --short` / `git diff` | 本轮仅改 `signup-manage/index.vue` + 新增本轮三件套 + `plan.md` 回写；工作区其他改动为本轮前既有 |

**边界说明**：① `signup-manage` 原本没有「用户 ID」输入框，用户筛选入口为「搜索学号/姓名」关键词输入，本轮按其筛选意图改为报名用户列表选择；② 选中用户后过滤口径为 `keyword = studentNo \|\| userName`（后端对学号/姓名 OR 模糊匹配），与原有搜索/导出共用 `keyword`；③ 微信小程序端仅构建通过，未真机复测；④ 本轮未改测试文件（`auth.spec.ts` 10 项失败仍为工作区既有问题）。
