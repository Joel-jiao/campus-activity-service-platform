# 报名管理用户筛选改为列表选择 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-signup-user-selector-10-43-05 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./UI-signup-user-selector-10-43-05-plan.md)（D-0～D-4） |
| 出口 | G-SU-1～G-SU-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 核对 `pages-admin/signup-manage/index.vue`：无「用户 ID」输入框；L8 展示「活动 ID：{{ activityId }}」；L12-18 为「搜索学号/姓名」`wd-input`（`keyword`）；L19-23 为状态 `wd-picker`。
- [x] T0.2 核对接口：`SignUpQueryRequest` 无 `userId`，`keyword` 对 `studentNo`/`userName` OR 模糊；`listActivitySignUpVOByPage` 为 HOST/ADMIN 可用，`pageSize≤20`；`UserPickerPopup` 已支持 `source="activity"` 与 `keyword` 搜索。
- [x] T0.3 核对 `usePagedList.reload` 为合并式 patch，`onSearch()` 仅更新 `keyword` 不影响 `activityId`/`status`。

## T1 改动

- [x] T1.1 移除顶部「活动 ID」文本展示。
- [x] T1.2 筛选区「搜索学号/姓名」`wd-input` 替换为「全部用户/已选用户」只读触发条（带「清除」按钮）。
- [x] T1.3 新增 `UserPickerPopup source="activity"`，选中用户后回填「姓名（学号）」、`selectedUserId`、`keyword`，调用 `onSearch()`；清除恢复全部。
- [x] T1.4 保持状态筛选、导出、通过/驳回、下拉刷新与上滑加载逻辑不变。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 H5 实测（activityId=3）：无搜索学号/姓名输入框、无活动 ID 文本；点击「全部用户」弹「筛选报名用户」列表，选中「陈静」后触发条回填「陈静（2023010105）」并过滤；点「清除」恢复全部报名记录。
- [x] T2.4 `git diff` 核对本轮仅改 `signup-manage/index.vue`（及文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段/更新日期、§2.1、§2.3、§2.4、§10、§12。
