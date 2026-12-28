# 个人中心资料卡中文化改造 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-profile-09-41-38 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-mine-profile-09-41-38-plan.md)（D-0～D-2）· [task](./UI-mine-profile-09-41-38-task.md) |
| 入口基线 | `pages/mine/index.vue` 资料卡四行：`id`/`userName`/`userRole`/`studentNo`（英文标签 + 角色原值 admin），缺学院/班级 |
| 出口结论 | **G-MP-1～G-MP-4 全部达成**：资料卡改为 角色/学号/姓名/学院/班级 五行中文标签，角色值中文显示；按用户裁决不显示账号；`type-check` / `test` 33/33 / 双端 build 全绿；H5 实测通过；未 commit |

---

## 0. 门禁对照（G-MP-1～G-MP-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-MP-1** 五行中文标签 | ✅ 达成 | 浏览器实测（admin）资料卡：角色→管理员 / 学号→000000 / 姓名→超级管理员 / 学院→信息中心 / 班级→-；无 id/userName/userRole/studentNo 英文标签 |
| **G-MP-2** 角色中文与空值兜底 | ✅ 达成 | 角色使用 `userRoleText(profile?.userRole)`（admin→管理员、host→活动发起人、user→用户、ban→已封禁）；学号/姓名/学院/班级空值显示 `-`（实测 班级 无值显示 `-`） |
| **G-MP-3** 构建与测试 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| **G-MP-4** 文档与合规 | ✅ 达成 | 三件套落盘 + 根 `plan.md` 回写；仅改 `mine/index.vue`；未改后端/`api/**`/`api/generated`/受保护文件/`sql/**`；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages/mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue) | ① 资料卡由 `id/userName/userRole/studentNo` 四行改为 `角色/学号/姓名/学院/班级` 五行：角色 `userRoleText(profile?.userRole)`、学号 `profile?.studentNo ?? '-'`、姓名 `profile?.userName ?? '-'`、学院 `profile?.userCollege ?? '-'`、班级 `profile?.userClass ?? '-'`；② 引入 `userRoleText`（`@/utils/format`）；③ 按用户裁决不显示账号（未改后端 `LoginUserVO`/未重生成 `api/generated`） |
| [doc/2026-12-28/UI-mine-profile-09-41-38-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-mine-profile-09-41-38-plan.md)（新增） | 根因、D-0～D-2、G-MP-1～4、回滚 |
| [doc/2026-12-28/UI-mine-profile-09-41-38-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-mine-profile-09-41-38-task.md)（新增） | T0 基线 / T1 改动 / T2 验证 / T3 回写 |
| [doc/2026-12-28/UI-mine-profile-09-41-38-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-mine-profile-09-41-38-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.16→**v3.10.17**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：后端 Java/测试、`api/**`、`api/generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/format.ts`、`utils/notify.ts`、`sql/**`；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 3 文件 33/33 PASS |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 浏览器实测 | `localhost:5173/#/pages/mine/index`（admin）快照 + 截图 | 资料卡 5 行：角色→管理员、学号→000000、姓名→超级管理员、学院→信息中心、班级→-；无英文标签 |

**边界说明**：仅用 admin 账号实测；host/user 角色值中文映射由 `userRoleText` 既有单测（`format.spec.ts` 12/12）覆盖，未切账号实测。
