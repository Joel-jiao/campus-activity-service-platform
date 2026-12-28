# 个人中心资料卡中文化改造 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-profile-09-41-38 |
| 日期 | 2026-12-28 |
| 依据 | 用户浏览器选中个人中心 `.card`（id/userName/userRole/studentNo 四行），要求改为中文显示角色、学号、姓名、学院、班级，字段名使用中文；AskUserQuestion 关于「账号」字段，用户选择「不显示账号」 |
| 类型 | 前端页面文案/字段映射（uni-app H5 + 微信小程序双端） |
| 根因 | `pages/mine/index.vue` 资料卡直接展示后端字段名与原始枚举值，未做中文化，且缺少学院/班级 |
| 目标 | ① 资料卡改为 角色、学号、姓名、学院、班级 五行中文标签；② 角色值用 `userRoleText` 显示中文（管理员/用户/活动发起人/已封禁）；③ 不显示账号（后端 LoginUserVO 无 userAccount，按用户裁决不补后端） |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 中文字段与顺序 | 五行：角色→`userRoleText(profile?.userRole)`、学号→`profile?.studentNo`、姓名→`profile?.userName`、学院→`profile?.userCollege`、班级→`profile?.userClass`，空值统一 `-` |
| D-1 | 不显示账号 | 用户裁决「不显示账号」；不改后端 `LoginUserVO`、不重新生成 `api/generated`、不改 `/user/get/vo` |
| D-2 | 不改项 | 不改登录/登出接口、`stores/user.ts`、`utils/auth.ts`、`utils/format.ts`（复用既有 `userRoleText`）、`utils/notify.ts`、后端、`sql/**`；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-MP-1 | 个人中心资料卡恰好 5 行，标签依次为 角色/学号/姓名/学院/班级，无 id/userName/userRole/studentNo 英文标签 |
| G-MP-2 | 角色值显示中文（admin→管理员），空值显示 `-` |
| G-MP-3 | `type-check`、`test` 33/33、`build:h5`、`build:mp-weixin` 均 EXIT=0 |
| G-MP-4 | 三件套落盘 + 根 `plan.md` 回写；仅改 `mine/index.vue`；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/pages/mine/index.vue` 单文件，可 `git diff` 回退；无接口/数据/依赖变更。
