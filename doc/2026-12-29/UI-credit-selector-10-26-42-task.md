# 学分管理用户/活动 ID 输入改为列表选择 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-credit-selector-10-26-42 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./UI-credit-selector-10-26-42-plan.md)（D-0～D-4） |
| 出口 | G-CS-1～G-CS-5 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 读取 `pages-admin/credit-manage/index.vue`：L7-8 发放学分「活动 ID」输入、L39-40 筛选「用户 ID」「活动 ID」输入；L138-152 路由参数回填 `grantActivityId`/`filterActivityId`/`activityTitle`。
- [x] T0.2 核对接口与权限：`listAdminActivityByPage`（ADMIN）、`listMyActivityVOByPage`（HOST）、`listUserVOByPage`（ADMIN，`pageSize≤20`）；后端 `ActivityServiceImpl.validatePageRequest` 限制活动分页 `1~20`；用户搜索 `userName` 模糊 / `studentNo` 精确。
- [x] T0.3 核对组件能力：`wd-popup` 居中弹窗、`wd-input` 支持 `clearable` 与 `@confirm`/`@clear`、`scroll-view` 支持 `@scrolltolower`；全局 `.picker` 样式可复用为选择触发条。

## T1 页面改动

- [x] T1.1 发放学分：删除「活动 ID *」输入与顶部 `活动：{{ activityTitle }}` 行；改为「活动 *」只读触发条，点击打开活动选择弹窗；选中回填活动标题与 ID；确认弹窗文案展示活动标题。
- [x] T1.2 学分记录筛选：删除「用户 ID」「活动 ID」两个输入；改为「全部用户 / 已选用户」与「全部活动 / 已选活动」触发条；支持清除按钮与弹窗内「清除筛选」；选择后自动 `onSearch()`。
- [x] T1.3 新增用户选择弹窗：搜索（姓名/学号）、分页列表（姓名/学号/学院/班级）、选中高亮、加载更多、关闭/清除。
- [x] T1.4 新增活动选择弹窗（发放与筛选共用）：搜索（活动标题）、分页列表（标题/状态/开始时间）、选中高亮、加载更多、关闭/清除（筛选模式）。
- [x] T1.5 路由进入回填：带 `activityId`/`title` 时同步回填发放活动与筛选活动标题；缺标题时调 `getActivityVO` 补齐；`onGrant` 空值提示改为「请选择活动」。
- [x] T1.6 新增页面局部样式（触发条文本省略/清除按钮/弹窗列表/选中态/状态文案），复用全局 `.picker` 与 `.modal` 风格。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0（附带为 `user-manage/index.vue` 既有 `const RESERVED_IDS = []` 补 `: string[]` 类型标注，非本轮功能改动）。
- [x] T2.2 `npm run build:h5`、`npm run build:mp-weixin` EXIT=0；`npm run test` 23/33 PASS（`tests/unit/auth.spec.ts` 10 失败为本轮前工作区已存在：`utils/auth.ts` 已移除 `wxEntry` 及 40330/40331/40337 分支，测试仍断言旧导出，与本轮改动无关，本轮未改测试）。
- [x] T2.3 H5 实测（admin，`localhost:5173/#/pages-admin/credit-manage/index`）：页面无「用户 ID」「活动 ID」输入框；发放学分「活动」触发器存在；筛选「全部用户」「全部活动」触发器打开列表弹窗、选中后回填中文名称并关闭、清除恢复默认、触发查询；触发器不展示原始 ID。
- [x] T2.4 `git diff` 本轮仅 `credit-manage/index.vue`（及 `user-manage/index.vue` 一行类型标注、本轮文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段/更新日期、§2.1、§2.3、§2.4、§10、§12。
