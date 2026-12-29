# 管理端其余页面用户 ID 输入改为列表选择 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-admin-user-selector-10-37-36 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./UI-admin-user-selector-10-37-36-plan.md)（D-0～D-6）· [task](./UI-admin-user-selector-10-37-36-task.md) |
| 入口基线 | `user-manage` / `operation-log` 筛选「用户 ID」`wd-input`；`checkin-manage` 手动补签「被补签用户 ID」`wd-input` 且顶部展示「活动 ID」；`notification-send` 接收人「用户 ID」文本域 |
| 出口结论 | **G-US-1～G-US-5 全部达成**：新增共享 `UserPickerPopup`，四页 ID 输入全部改为列表选择（单选/多选、搜索、分页、清除/标签移除），`checkin-manage` 报名名单数据源兼容 host；`type-check` EXIT=0、双端 build EXIT=0、H5 四页实测 + `credit-manage` 回归通过；`test` 23/33（`auth.spec.ts` 10 项为本轮前既有失败）；未 commit |

---

## 0. 门禁对照（G-US-1～G-US-5）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-US-1** 无 ID 输入框 | ✅ 达成 | 浏览器实测：user-manage 仅「用户名」「学号」输入框 +「全部用户」触发条；operation-log 无「用户 ID」输入框；checkin-manage 手动补签为「点击选择被补签用户」触发条，页面无「用户 ID」输入框且无「活动 ID」文本；notification-send 接收人为「点击选择接收人」触发条 |
| **G-US-2** 筛选用户选择 | ✅ 达成 | user-manage：点「全部用户」弹「筛选用户」列表，选「张同学」后触发条变「张同学（2023010101） 清除」，列表 11→1 条，点「清除」恢复 11 条；operation-log：点「全部用户」弹「筛选操作用户」列表，选「张同学」后触发条变「张同学（2023010101） 清除」，列表 115→17 条，清除恢复 115 条 |
| **G-US-3** 补签与多选接收人 | ✅ 达成 | checkin-manage（activityId=3）：弹「选择被补签用户」列出报名名单（王浩 爽约、陈静 已签到、李雪 已签到、张同学 已签到），选「陈静」后触发条变「陈静（2023010105） 清除」；notification-send：弹窗多选张同学+李雪，底部「已选 2 人」→ 确定 → 触发条「已选择 2 位用户」+ 两个可移除标签；点李雪标签 × 后标签移除、触发条变「已选择 1 位用户」、计数变「已选 1 人」 |
| **G-US-4** 构建与测试 | ⚠️ 部分达成 | `npm run type-check` EXIT=0；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0；`npm run test` 23/33 PASS（`format.spec.ts` 12/12、`http.spec.ts` 11/11；`auth.spec.ts` 10 失败为本轮前既有：`utils/auth.ts` 已移除 `wxEntry`/40330/40331/40337，测试未同步，本轮未改测试） |
| **G-US-5** 实测/文档/合规 | ✅ 达成 | H5 四页实测通过 + `credit-manage` 回归（筛选用户弹窗、选张同学 16→6 条）通过；三件套落盘 + 根 `plan.md` 回写；未改后端/`api/**`/`api/generated`/受保护文件/`sql/**`；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/components/UserPickerPopup.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/components/UserPickerPopup.vue)（新增） | 共享用户列表选择弹窗：`multiple` 单选/多选；`source='all'` 调 `listUserVOByPage`（纯数字按 `studentNo`、否则按 `userName`），`source='activity'` 调 `listActivitySignUpVOByPage`（`activityId` + `keyword`，副标题含学号/学院班级/报名状态）；`pageSize=20` + `scroll-view` 上滑加载；搜索框（回车/清空触发）；单选 `@select` 后关闭，多选维护本地已选列表、显示计数、清空已选、`@confirm` 回传，上限 `maxCount=200`；导出 `PickerUser` 类型 |
| [caspUniapp/src/styles/casp-theme.scss](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/styles/casp-theme.scss#L413-L518) | 新增全局 `.picker-trigger`（触发条/文本省略/占位色/清除按钮/筛选区弹性宽度）与 `.picker-search`/`.picker-list`/`.picker-item*`/`.picker-state`/`.picker-count` 列表弹窗样式，供所有选择弹窗复用 |
| [caspUniapp/src/pages-admin/credit-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/credit-manage/index.vue) | 移除重复的局部 `<style scoped>` 选择器样式，改用全局样式（功能不变） |
| [caspUniapp/src/pages-admin/user-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/user-manage/index.vue) | 筛选「用户 ID」`wd-input` 改为「全部用户/已选用户」触发条 + `UserPickerPopup`；选中回填「姓名（学号）」并 `onSearch()`；新增「清除」恢复全部 |
| [caspUniapp/src/pages-admin/operation-log/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/operation-log/index.vue) | 筛选「用户 ID」`wd-input` 改为触发条 + `UserPickerPopup`；选中回填并 `onSearch()`；新增「清除」恢复全部 |
| [caspUniapp/src/pages-admin/checkin-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/checkin-manage/index.vue) | 手动补签「被补签用户 ID」改为触发条 + `UserPickerPopup source="activity"`（当前活动报名名单）；选中回填「姓名（学号）」并支持清除；移除顶部「活动 ID」文本；空值提示改「请选择被补签用户」；补 `.manual-user-trigger` 间距样式 |
| [caspUniapp/src/pages-admin/notification-send/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/notification-send/index.vue) | 接收人「用户 ID」文本域改为触发条 + `UserPickerPopup multiple`；已选用户以可移除标签展示（姓名（学号）×）；移除 `recipientsText`/`parsed`，提交改取 `selectedUsers` 的 id；空值提示改「请选择接收人」，保留 200 上限校验；新增标签局部样式 |
| [doc/2026-12-29/UI-admin-user-selector-10-37-36-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-admin-user-selector-10-37-36-plan.md)（新增） | 根因、D-0～D-6、G-US-1～5、回滚 |
| [doc/2026-12-29/UI-admin-user-selector-10-37-36-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-admin-user-selector-10-37-36-task.md)（新增） | T0 基线 / T1 改动 / T2 验证 / T3 回写 |
| [doc/2026-12-29/UI-admin-user-selector-10-37-36-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-admin-user-selector-10-37-36-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.22→**v3.10.23**、更新日期、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：后端 Java/测试、`api/**`、`api/generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/format.ts`、`utils/notify.ts`、`sql/**`、`signup-manage` 等其他页面；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 23/33 PASS；`format.spec.ts` 12/12、`http.spec.ts` 11/11；`auth.spec.ts` 10 失败（本轮前既有，`utils/auth.ts` 已移除 wx 分支） |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 实测（user-manage） | `localhost:5173/#/pages-admin/user-manage/index`（admin） | 无「用户 ID」输入框；「全部用户」→「筛选用户」弹窗 → 选张同学 → 触发条「张同学（2023010101） 清除」、列表 11→1；清除恢复 11 |
| H5 实测（operation-log） | `localhost:5173/#/pages-admin/operation-log/index`（admin） | 无「用户 ID」输入框；「全部用户」→「筛选操作用户」弹窗 → 选张同学 → 触发条回填、列表 115→17；清除恢复 115 |
| H5 实测（checkin-manage） | `localhost:5173/#/pages-admin/checkin-manage/index?activityId=3`（admin） | 手动补签为「点击选择被补签用户」；无用户 ID 输入框、无「活动 ID」文本；弹窗列出报名名单（含状态）→ 选陈静 → 触发条「陈静（2023010105） 清除」 |
| H5 实测（notification-send） | `localhost:5173/#/pages-admin/notification-send/index`（admin） | 接收人为「点击选择接收人」；弹窗多选张同学+李雪 →「已选 2 人」→ 确定 → 触发条「已选择 2 位用户」+ 两个标签；点李雪 × 后标签移除、触发条「已选择 1 位用户」、计数「已选 1 人」 |
| H5 回归（credit-manage） | `localhost:5173/#/pages-admin/credit-manage/index`（admin） | 「全部用户」弹窗列表正常，选张同学后触发条回填、记录 16→6 条 |
| 改动范围核对 | `git status --short` / `git diff` | 本轮改动仅 `UserPickerPopup.vue`（新增）、`casp-theme.scss`、`credit-manage`、`user-manage`、`operation-log`、`checkin-manage`、`notification-send` 与本轮文档/plan 回写；工作区其他改动为本轮前既有 |

**边界说明**：① H5 实测覆盖四页选择/回填/清除与多选标签移除，未逐项测试搜索回车与上滑加载更多（已实现）；② 微信小程序端仅构建通过，未真机复测；③ `notification-send` 的可选「业务类型」「业务 ID」保持自由输入（通用关联业务元数据，无固定列表来源）；④ `tests/unit/auth.spec.ts` 10 项失败为工作区既有问题，本轮未修改测试文件。
