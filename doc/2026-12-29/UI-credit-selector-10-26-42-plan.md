# 学分管理用户/活动 ID 输入改为列表选择 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-credit-selector-10-26-42 |
| 日期 | 2026-12-29 |
| 依据 | 用户浏览器选中 `pages-admin/credit-manage/index.vue` 筛选区 `.filters`（「用户 ID」「活动 ID」两个 `wd-input`），要求 ID 不可见，改为列表直接选择以符合可视化操作 |
| 类型 | 前端页面交互改造（uni-app H5 + 微信小程序双端） |
| 根因 | 学分管理页三处 ID 依赖手工输入：① 发放学分的「活动 ID」；② 学分记录筛选的「用户 ID」；③ 学分记录筛选的「活动 ID」；用户需预先知道数据库主键，且无校验、易输错 |
| 目标 | ① 发放学分「活动」改为活动列表选择（展示活动标题/状态/开始时间，支持标题搜索与分页加载）；② 筛选「用户」改为用户列表选择（展示姓名/学号/学院/班级，支持姓名或学号搜索）；③ 筛选「活动」改为活动列表选择；④ 选中后仅展示中文名称，不展示原始 ID；支持清除筛选 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 列表选择替代 ID 输入 | 三处 ID 输入框替换为只读触发条 + 居中弹窗列表；弹窗内提供搜索框、`scroll-view` 分页列表、选中态高亮与「清除筛选」 |
| D-1 | 数据来源 | 活动列表：管理员调 `listAdminActivityByPage`，活动发起人调 `listMyActivityVOByPage`（与活动管理页口径一致）；用户列表：`listUserVOByPage`（仅管理员可见的记录区使用，后端策略为 ADMIN）。两者后端分页上限均为 20，故 `pageSize=20`，上滑加载更多 |
| D-2 | 搜索口径 | 活动按 `keyword`（后端对 `activityTitle` 模糊匹配）；用户输入纯数字按 `studentNo` 精确匹配，否则按 `userName` 模糊匹配（与后端 `getQueryWrapper` 一致） |
| D-3 | 选中展示与回填 | 选中用户显示「姓名（学号）」，选中活动显示活动标题；筛选选择后自动触发查询；路由携带 `activityId`/`title` 进入时继续回填发放活动与筛选活动，缺标题时调 `getActivityVO` 补齐标题；不展示原始 ID |
| D-4 | 不改项 | 不改后端 Java、`api/**`、`api/generated/**`、受保护文件、`sql/**`；不新增依赖；不改其他页面（user-manage / operation-log / checkin-manage / notification-send 的 ID 输入留待后续按需处理）；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-CS-1 | 学分管理页 DOM 中不再存在「用户 ID」「活动 ID」输入框；发放学分与筛选区均改为可点击的选择触发条 |
| G-CS-2 | 点击触发条打开列表弹窗，列表展示中文名称（用户：姓名/学号/学院/班级；活动：标题/状态/开始时间），支持搜索与加载更多，选中后回填名称并关闭弹窗；筛选选中后自动查询，支持清除 |
| G-CS-3 | `npm run type-check` EXIT=0；`npm run test` 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| G-CS-4 | H5 实测（admin）：发放活动选择、筛选用户选择、筛选活动选择、清除筛选、路由带 `activityId` 进入回填均正常；页面无原始 ID 展示 |
| G-CS-5 | 三件套落盘 + 根 `plan.md` 回写；仅改 `credit-manage/index.vue`；未改后端/`api/**`/受保护文件/`sql/**`；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/pages-admin/credit-manage/index.vue` 单文件，可 `git diff` 回退；无接口、数据、依赖变更。
