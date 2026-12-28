# 个人中心资料卡中文化改造 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-profile-09-41-38 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-mine-profile-09-41-38-plan.md)（D-0～D-2） |
| 出口 | G-MP-1～G-MP-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 读取 `pages/mine/index.vue`：资料卡四行 `id/userName/userRole/studentNo` 原始字段名与值。
- [x] T0.2 核对 `LoginUserVO`（generated）：含 `userName/userRole/studentNo/userCollege/userClass`，无 `userAccount`；`utils/format.ts` 已有 `userRoleText`（admin→管理员、host→活动发起人、user→用户、ban→已封禁）。

## T1 页面改动

- [x] T1.1 资料卡改为五行：角色（`userRoleText(profile?.userRole)`）/ 学号 / 姓名 / 学院 / 班级，空值 `-`；按用户裁决不显示账号。
- [x] T1.2 引入 `userRoleText`（`@/utils/format`）。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 浏览器实测（`localhost:5173/#/pages/mine/index`，admin）：资料卡 5 行 角色→管理员 / 学号→000000 / 姓名→超级管理员 / 学院→信息中心 / 班级→-，无英文标签。
- [x] T2.4 `git diff` 本轮仅 `mine/index.vue`（及本轮文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段、§2.1、§2.3、§2.4、§10、§12。
