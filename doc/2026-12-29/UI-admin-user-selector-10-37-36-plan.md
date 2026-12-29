# 管理端其余页面用户 ID 输入改为列表选择 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-admin-user-selector-10-37-36 |
| 日期 | 2026-12-29 |
| 依据 | 用户在上一轮（UI-credit-selector）完成后要求：把 `user-manage`、`operation-log`、`checkin-manage`、`notification-send` 的 ID 输入框也改为列表选择 |
| 类型 | 前端管理端交互改造（uni-app H5 + 微信小程序双端） |
| 根因 | 四个管理页仍依赖手工输入用户主键：`user-manage` 筛选「用户 ID」、`operation-log` 筛选「用户 ID」、`checkin-manage` 手动补签「被补签用户 ID」、`notification-send` 接收人「用户 ID」文本域（逗号/空格分隔）；需预先知道主键且无可视化选择 |
| 目标 | ① 抽取可复用 `UserPickerPopup` 列表选择组件（单选/多选、全局用户/活动报名用户两种来源、搜索、分页加载）；② 四页 ID 输入全部替换为列表选择，选中展示中文姓名/学号，不再展示原始 ID；③ 多选接收人以可移除标签展示 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 共享选择组件 | 新增 `src/components/UserPickerPopup.vue`：`multiple` 控制单选/多选；`source='all'` 调 `listUserVOByPage`（纯数字按 `studentNo` 精确、否则按 `userName` 模糊），`source='activity'` 调 `listActivitySignUpVOByPage`（按 `activityId` + `keyword`，后端对学号/姓名 OR 模糊）；`pageSize=20`、`scroll-view` 上滑加载；单选 `@select` 后关闭，多选维护本地已选列表 `@confirm` 回传；多选上限 `maxCount=200` |
| D-1 | user-manage | 筛选「用户 ID」`wd-input` 改为「全部用户/已选用户」只读触发条 + `UserPickerPopup`，选中显示「姓名（学号）」并自动查询，支持清除 |
| D-2 | operation-log | 筛选「用户 ID」`wd-input` 改为「全部用户/已选用户」触发条 + `UserPickerPopup`，选中显示「姓名（学号）」并自动查询，支持清除 |
| D-3 | checkin-manage | 手动补签「被补签用户 ID」改为「点击选择被补签用户」触发条 + `UserPickerPopup source="activity"`（数据源为当前活动报名名单，兼容 host 角色，不调用仅 admin 可用的用户分页接口），列表副标题展示学号/学院班级/报名状态；同时移除顶部「活动 ID：xxx」原始 ID 展示；空值提示改「请选择被补签用户」 |
| D-4 | notification-send | 接收人「用户 ID」文本域改为「点击选择接收人」触发条 + `UserPickerPopup multiple`；已选用户以可移除标签（姓名（学号）×）展示；提交取已选用户 id 列表，校验改「请选择接收人」与上限 200；保留可选「业务类型」「业务 ID」自由输入（通用关联业务元数据，无对应列表来源） |
| D-5 | 样式收敛 | 将选择触发条与列表弹窗样式（`.picker-trigger`/`.picker-text`/`.picker-clear`/`.picker-search`/`.picker-list`/`.picker-item*`/`.picker-state`/`.picker-count`）统一放入 `casp-theme.scss`，移除 `credit-manage` 局部重复样式；各页共用同一视觉 |
| D-6 | 不改项 | 不改后端 Java、`api/**`、`api/generated/**`、受保护文件、`sql/**`；不新增依赖；不改 `signup-manage` 等其他页面；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-US-1 | 四页 DOM 中不再存在「用户 ID」「被补签用户 ID」「接收人用户 ID」输入框；`checkin-manage` 不再展示「活动 ID：xxx」 |
| G-US-2 | user-manage / operation-log 筛选触发器打开用户列表弹窗，选中回填「姓名（学号）」并自动筛选，清除恢复「全部用户」 |
| G-US-3 | checkin-manage 手动补签触发器打开当前活动报名用户列表（含学号/学院班级/状态），选中回填「姓名（学号）」；notification-send 接收人弹窗支持多选与确定，回填可移除标签，× 可移除并更新计数 |
| G-US-4 | `npm run type-check` EXIT=0；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0；`npm run test` 结果与上一轮一致（23/33，`auth.spec.ts` 10 项为本轮前既有失败） |
| G-US-5 | H5 实测四页通过 + credit-manage 回归通过；三件套落盘 + 根 `plan.md` 回写；未改后端/受保护文件；未 commit |

## 3. 回滚

涉及 `UserPickerPopup.vue`（新增）、`casp-theme.scss`、`credit-manage/index.vue`、`user-manage/index.vue`、`operation-log/index.vue`、`checkin-manage/index.vue`、`notification-send/index.vue`，可整体 `git diff` 回退；无接口/数据/依赖变更。
