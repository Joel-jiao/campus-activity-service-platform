# 个人中心新增个人信息与编辑资料 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-edit-10-50-20 |
| 日期 | 2026-12-29 |
| 依据 | 用户要求：`http://localhost:5173/#/pages/mine/index` 新增个人信息，用户可以更改自己的信息 |
| 现状核对 | `pages/mine/index.vue` 资料卡当前仅展示 角色/学号/姓名/学院/班级 五行只读信息，无手机号、简介展示，也无任何修改入口；后端已存在 `POST /api/user/update/my`（`LOGIN` 策略，仅更新当前登录用户，`UserUpdateMyRequest` 支持 `userName/userAvatar/userProfile/studentNo/userCollege/userClass/userPhone`，服务层 SEC-06 已做长度/格式/控制字符校验与部分更新），前端 `api/modules/user.ts` 已封装 `updateMyUser`、`getLoginUser`，本轮无需改后端 |
| 类型 | 前端学生端页面改造（uni-app H5 + 微信小程序双端） |
| 目标 | ① 个人中心资料卡补充展示 手机号、个人简介（空值统一 `-`），并增加「编辑资料」入口；② 点击弹出「编辑个人信息」弹窗，可修改 姓名/学号/学院/班级/手机号/个人简介 并保存；③ 保存成功后刷新用户 store 使资料卡即时更新 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 写库安全 | 不改表结构、不改后端 Java/测试/受保护文件；联调测试仅修改既有演示账号资料并在验证后通过同一接口恢复原值，不新增/物理删除数据 |
| D-1 | 编辑交互 | 在资料卡内增加「编辑资料」按钮，点击弹出 `wd-popup`（`position="center"`，复用 `.modal` 样式，与 `user-manage`/`category-manage` 弹窗一致），弹窗内表单字段：姓名（必填，≤64）、学号（必填，≤32）、学院（选填，≤64）、班级（选填，≤64）、手机号（选填，11 位 `1[3-9]\d{9}`）、个人简介（选填，≤512） |
| D-2 | 提交口径 | 调用已有 `updateMyUser`；`userName/studentNo/userCollege/userClass/userProfile` 始终提交（选填项清空时提交空串以清除原值）；`userPhone` 留空时不提交（后端不允许空串，保持原手机号不变）；不提交 `userAvatar`（保持原头像不变）；前端校验与后端 SEC-06 规则对齐（控制字符、长度、手机号格式） |
| D-3 | 保存后刷新 | 保存成功后调用 `getLoginUser()` 并将结果写入 `useUserStore().setLogin()`，资料卡立即反映最新值；40100 等错误沿用 `handleAuthError` 统一处理 |
| D-4 | 展示字段 | 资料卡保持既有 角色/学号/姓名/学院/班级 五行不变，追加 手机号、个人简介 两行；卡片顶部使用 `.section-title`「个人信息」，不引入新的页面级样式结构 |
| D-5 | 不改项 | 不改后端 Java、`api/**`、`api/generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录页、其他页面、`sql/**`；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-ME-1 | `mine` 页资料卡展示 角色/学号/姓名/学院/班级/手机号/简介 七行，且有「编辑资料」按钮 |
| G-ME-2 | 点击「编辑资料」弹出表单并回填当前资料；修改姓名/学院/班级/手机号/简介后保存成功，提示「保存成功」，弹窗关闭且资料卡立即显示新值；必填为空或手机号非法时前端提示且不提交 |
| G-ME-3 | `npm run type-check` EXIT=0；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| G-ME-4 | H5 实测（`localhost:5173/#/pages/mine/index`）通过且测试后账号资料恢复原值；三件套落盘 + 根 `plan.md` 回写；未改后端/受保护文件；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/pages/mine/index.vue` 与 `caspUniapp/src/styles/casp-theme.scss`（弹窗内输入间距），可 `git diff` 回退；无接口、数据、依赖变更。
