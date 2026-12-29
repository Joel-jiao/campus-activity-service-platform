# 个人中心新增个人信息与编辑资料 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-edit-10-50-20 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./UI-mine-edit-10-50-20-plan.md)（D-0～D-5） |
| 出口 | G-ME-1～G-ME-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 核对 `pages/mine/index.vue`：资料卡仅 角色/学号/姓名/学院/班级 五行，无编辑入口；`menus`/登出逻辑保持不动。
- [x] T0.2 核对后端与前端接口：`POST /user/update/my`（`RoleAccessPolicyEnum.LOGIN`）→ `UserService.updateMyUser`（SEC-06：`userName`≤64 必填、`studentNo`≤32 必填、`userCollege/userClass`≤64、`userProfile/userAvatar`≤512、`userPhone` 11 位 `1[3-9]\d{9}` 且不可为空串、拒绝控制字符、null 不更新）；前端 `updateMyUser`/`getLoginUser` 已存在。
- [x] T0.3 核对 `LoginUserVO` 字段含 `userName/studentNo/userCollege/userClass/userPhone/userProfile/userRole`；`useUserStore().setLogin` 可刷新 `profile/role`。

## T1 改动

- [x] T1.1 `mine/index.vue` 资料卡顶部加 `.section-title`「个人信息」，追加「手机号」「简介」两行（空值 `-`），卡片底部加「编辑资料」`wd-button`。
- [x] T1.2 新增 `wd-popup` 编辑弹窗（`position="center"` + `.modal`）：姓名/学号/学院/班级/手机号/个人简介 六个 `wd-input`，打开时回填 `store.state.profile`。
- [x] T1.3 新增 `openEdit`/`submitEdit` 与校验：姓名/学号必填，长度上限 64/32/64/64/512，手机号选填但非空需匹配 `^1[3-9]\d{9}$`，拒绝控制字符；构造 `UserUpdateMyRequest`（手机号为空不提交、选填项清空提交空串）。
- [x] T1.4 保存成功：`updateMyUser` → `getLoginUser` → `store.setLogin` → 关闭弹窗 + `successToast('保存成功')`；失败走 `handleAuthError`；提交中按钮禁用防重复。
- [x] T1.5 `casp-theme.scss` `.mine` 段追加弹窗内 `.wd-input` 间距样式。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 H5 实测（`localhost:5173/#/pages/mine/index`，学生账号）：资料卡展示七行 + 编辑按钮；弹窗回填；非法手机号/空姓名被前端拦截；合法修改保存成功、资料卡即时更新、刷新页面仍生效；测试后恢复原资料。
- [x] T2.4 `git status` / `git diff` 核对本轮仅改 `mine/index.vue`、`casp-theme.scss`（及文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段、§2.1、§2.3、§2.4、§10、§12。
