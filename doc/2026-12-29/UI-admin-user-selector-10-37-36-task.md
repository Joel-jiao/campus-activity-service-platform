# 管理端其余页面用户 ID 输入改为列表选择 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-admin-user-selector-10-37-36 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./UI-admin-user-selector-10-37-36-plan.md)（D-0～D-6） |
| 出口 | G-US-1～G-US-5 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 读取四页：`user-manage` L7「用户 ID」、`operation-log` L7「用户 ID」、`checkin-manage` L23「被补签用户 ID」与 L8「活动 ID」展示、`notification-send` L7-13 接收人用户 ID 文本域。
- [x] T0.2 核对接口与权限：`listUserVOByPage`（ADMIN，`pageSize≤20`，`userName` 模糊 / `studentNo` 精确）；`listActivitySignUpVOByPage`（HOST，`keyword` 对 `studentNo`/`userName` OR 模糊，`pageSize≤20`）；`checkin-manage` 由 host/admin 使用，故数据源取活动报名名单。
- [x] T0.3 核对上一轮 `credit-manage` 内联选择器实现与样式，确定抽取共享组件并统一全局样式。

## T1 改动

- [x] T1.1 新增 `src/components/UserPickerPopup.vue`：单选/多选、`source=all|activity`、搜索、`scroll-view` 分页加载、选中高亮、多选计数/清空/确定、上限 200。
- [x] T1.2 `casp-theme.scss` 新增选择触发条与列表弹窗全局样式；移除 `credit-manage/index.vue` 重复局部样式。
- [x] T1.3 `user-manage/index.vue`：筛选「用户 ID」改为列表选择触发条 + `UserPickerPopup`，选中回填并查询，支持清除。
- [x] T1.4 `operation-log/index.vue`：筛选「用户 ID」改为列表选择触发条 + `UserPickerPopup`，选中回填并查询，支持清除。
- [x] T1.5 `checkin-manage/index.vue`：手动补签用户改为活动报名名单列表选择，移除「活动 ID」文本展示，空值提示改「请选择被补签用户」。
- [x] T1.6 `notification-send/index.vue`：接收人改为多选列表 + 可移除标签；移除 `recipientsText`/`parsed`，提交改取已选用户 id，校验与提示同步调整。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run build:h5`、`npm run build:mp-weixin` EXIT=0；`npm run test` 23/33（`auth.spec.ts` 10 项为本轮前既有失败，本轮未改测试）。
- [x] T2.3 H5 实测：user-manage 筛选用户（选择→回填→筛选 1 条→清除恢复 11 条）；operation-log 筛选操作用户（115→17→115）；checkin-manage 手动补签（活动 3 报名名单选择「陈静（2023010105）」）；notification-send 多选 2 人→确定→标签展示→× 移除后计数 2→1。
- [x] T2.4 H5 回归：credit-manage 筛选用户弹窗与选中回填仍正常（16→6 条）。
- [x] T2.5 `git diff` 核对改动范围，未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段/更新日期、§2.1、§2.3、§2.4、§10、§12。
