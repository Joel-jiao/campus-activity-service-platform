# 报名管理用户筛选改为列表选择 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-signup-user-selector-10-43-05 |
| 日期 | 2026-12-29 |
| 依据 | 用户要求：把 `signup-manage` 的用户 ID 输入框也改为列表选择 |
| 现状核对 | `signup-manage/index.vue` 当前**不存在**「用户 ID」输入框；其用户筛选入口是「搜索学号/姓名」`wd-input`（绑定 `keyword`），页面顶部仍展示「活动 ID：{{ activityId }}」原始 ID |
| 类型 | 前端管理端交互改造（uni-app H5 + 微信小程序双端） |
| 目标 | ① 将 `signup-manage` 的「搜索学号/姓名」输入框改为「全部用户/已选用户」只读触发条 + 报名用户列表选择弹窗（数据源为当前活动报名名单，弹窗内可搜索姓名/学号，选中后按该用户学号过滤）；② 支持清除恢复全部；③ 移除顶部「活动 ID：xxx」原始 ID 展示 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 复用共享组件 | 复用 `src/components/UserPickerPopup.vue`，`source="activity"`、`:activity-id="activityId"`，数据源为当前活动报名名单（兼容 host/admin 角色，不调用仅 admin 可用的用户分页接口）；`pageSize=20`、搜索、上滑加载、选中高亮、关闭 |
| D-1 | 筛选口径 | `SignUpQueryRequest` 无 `userId` 字段，后端 `keyword` 对 `studentNo`/`userName` OR 模糊；选中用户后将 `keyword` 设为 `user.studentNo || user.userName` 并调用 `onSearch()`，导出沿用同一 `keyword`；触发条展示「姓名（学号）」，不展示原始 ID；清除后 `keyword=''` 并恢复全部 |
| D-2 | 选中态维护 | 新增 `selectedUserId` 仅用于弹窗选中高亮；`keyword` 继续作为查询/导出参数；`filterUserLabel` 用于触发条展示 |
| D-3 | 活动 ID 展示 | 移除上下文区「活动 ID：{{ activityId }}」文本，仅保留活动标题（与 `checkin-manage` 一致） |
| D-4 | 不改项 | 不改后端 Java、`api/**`、`api/generated/**`、受保护文件、`sql/**`、`UserPickerPopup.vue`、其他页面；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-SU-1 | `signup-manage` 页面不再存在「搜索学号/姓名」输入框与「活动 ID：xxx」文本；筛选区为「全部用户/已选用户」触发条 + 状态选择器 |
| G-SU-2 | 点击触发条打开「筛选报名用户」弹窗，列出当前活动报名用户（姓名/学号/学院班级/状态）；选中后触发条回填「姓名（学号）」并按该用户过滤列表；点「清除」恢复全部 |
| G-SU-3 | `npm run type-check` EXIT=0；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| G-SU-4 | H5 实测（activityId=3）通过；三件套落盘 + 根 `plan.md` 回写；仅改 `signup-manage/index.vue`（及文档/plan 回写）；未改后端/受保护文件；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/pages-admin/signup-manage/index.vue` 单文件，可 `git diff` 回退；无接口、数据、依赖变更。
