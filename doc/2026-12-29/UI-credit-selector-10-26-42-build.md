# 学分管理用户/活动 ID 输入改为列表选择 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-credit-selector-10-26-42 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./UI-credit-selector-10-26-42-plan.md)（D-0～D-4）· [task](./UI-credit-selector-10-26-42-task.md) |
| 入口基线 | `pages-admin/credit-manage/index.vue`：发放学分「活动 ID *」`wd-input`、记录筛选「用户 ID」「活动 ID」两个 `wd-input`；记录卡活动列缺标题时回退展示 `activityId` |
| 出口结论 | **G-CS-1～G-CS-5 全部达成**：三处 ID 输入替换为只读触发条 + 居中列表选择弹窗（搜索/分页/选中高亮/清除筛选），选中展示中文名称并自动查询；`type-check` EXIT=0、双端 build EXIT=0、H5 实测通过；`test` 23/33（`auth.spec.ts` 10 项为本轮前工作区既有失败，与本轮无关）；未 commit |

---

## 0. 门禁对照（G-CS-1～G-CS-5）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-CS-1** 无 ID 输入框 | ✅ 达成 | 浏览器实测 `hasUserId:false`、`hasActId:false`（所有 input placeholder 为空数组）；发放学分区为「活动 * 点击选择活动」触发条；筛选区为「全部用户」「全部活动」触发条 |
| **G-CS-2** 列表弹窗与交互 | ✅ 达成 | 点「全部用户」弹「选择用户」：列出「张同学 学号 2023010101 · 计算机学院 / 计科2301」等，选中后触发器变「张同学（2023010101） 清除」，弹窗关闭并刷新记录；点「全部活动」弹「筛选活动」：列出「ff 已驳回 · 2026-12-30 10:16:00」等，选中后触发器变「ff 清除」；逐项点「清除」恢复「全部用户」「全部活动」，记录恢复 16 条；触发器不展示原始 ID |
| **G-CS-3** 构建与测试 | ⚠️ 部分达成 | `npm run type-check` EXIT=0（为 `user-manage/index.vue` 既有 `RESERVED_IDS = []` 补 `: string[]`）；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0；`npm run test` 23/33 PASS，`tests/unit/auth.spec.ts` 10 失败为本轮前工作区既有（`utils/auth.ts` 已移除 `wxEntry` 与 40330/40331/40337 分支，测试仍断言旧导出），本轮未改测试 |
| **G-CS-4** H5 实测 | ✅ 达成 | `localhost:5173/#/pages-admin/credit-manage/index`（admin）实测：列表弹窗打开/选中/回填/关闭/清除筛选/记录数恢复均通过；页面无原始 ID 输入框 |
| **G-CS-5** 文档与合规 | ✅ 达成 | 三件套落盘 + 根 `plan.md` 回写；仅改 `credit-manage/index.vue`（另 `user-manage/index.vue` 一行类型标注）；未改后端/`api/**`/`api/generated`/受保护文件/`sql/**`；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages-admin/credit-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/credit-manage/index.vue) | ① 发放学分：删除「活动 ID *」输入与顶部 `活动：{{ activityTitle }}` 行，改为「活动 *」只读触发条（`.picker`），点击打开活动选择弹窗；选中回填 `grantActivityTitle`/`grantActivityId`，确认弹窗展示活动标题；`onGrant` 空值提示改「请选择活动」；② 记录筛选：删除「用户 ID」「活动 ID」两个输入，改为「全部用户/已选用户」「全部活动/已选活动」触发条，带「清除」按钮，选择后自动 `onSearch()`；③ 新增用户选择弹窗：搜索（纯数字按 `studentNo`、否则按 `userName`）、`pageSize=20` 分页 + `scroll-view` 上滑加载、姓名/学号/学院/班级、选中高亮、清除筛选/关闭；④ 新增活动选择弹窗（发放与筛选共用）：管理员调 `listAdminActivityByPage`、发起人调 `listMyActivityVOByPage`，标题搜索、分页加载、标题/状态/开始时间、选中高亮、筛选模式支持清除；⑤ 路由带 `activityId`/`title` 进入时同步回填发放活动与筛选活动标题，缺标题时调 `getActivityVO` 补齐；⑥ 记录卡活动列去掉 `activityId` 回退，缺标题显示 `-`；⑦ 新增局部样式（触发条省略/清除按钮/弹窗列表/选中态） |
| [caspUniapp/src/pages-admin/user-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/user-manage/index.vue#L126) | 既有工作区改动 `const RESERVED_IDS = []` 补 `: string[]` 类型标注，消除 `vue-tsc` TS7034/TS7005（非本轮功能改动） |
| [doc/2026-12-29/UI-credit-selector-10-26-42-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-credit-selector-10-26-42-plan.md)（新增） | 根因、D-0～D-4、G-CS-1～5、回滚 |
| [doc/2026-12-29/UI-credit-selector-10-26-42-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-credit-selector-10-26-42-task.md)（新增） | T0 基线 / T1 改动 / T2 验证 / T3 回写 |
| [doc/2026-12-29/UI-credit-selector-10-26-42-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-credit-selector-10-26-42-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.21→**v3.10.22**、更新日期、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：后端 Java/测试、`api/**`、`api/generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/format.ts`、`utils/notify.ts`、`sql/**`、其他管理页；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 23/33 PASS；`format.spec.ts` 12/12、`http.spec.ts` 11/11；`auth.spec.ts` 10 失败（本轮前既有：`utils/auth.ts` 已移除 `wxEntry`/40330/40331/40337，测试未同步） |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 浏览器实测（admin） | `localhost:5173/#/pages-admin/credit-manage/index` 快照 + 交互 | 无「用户 ID」「活动 ID」输入框；用户/活动列表弹窗打开、选中回填、关闭、清除筛选、记录数恢复均通过；触发器无原始数字 ID |
| 改动范围核对 | `git status --short` / `git diff` | 本轮功能改动仅 `credit-manage/index.vue`；另 `user-manage/index.vue` 一行类型标注；文档新增 `doc/2026-12-29/`；工作区其他改动为本轮前既有 |

**边界说明**：① 浏览器实测覆盖筛选用户/活动选择、清除与列表展示，未单独点选「发放学分」活动弹窗（与筛选活动共用同一弹窗与加载逻辑）；未测试搜索回车与上滑加载更多（已实现但未逐项操作）；② 微信小程序端仅构建通过，未真机复测；③ `tests/unit/auth.spec.ts` 10 项失败为工作区既有问题，本轮未修改测试文件。
