# 个人中心新增个人信息与编辑资料 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-edit-10-50-20 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./UI-mine-edit-10-50-20-plan.md)（D-0～D-5）· [task](./UI-mine-edit-10-50-20-task.md) |
| 入口基线 | `pages/mine/index.vue` 资料卡仅 角色/学号/姓名/学院/班级 五行只读，无手机号/简介与编辑入口；后端 `POST /api/user/update/my`（SEC-06 校验）与前端 `updateMyUser`/`getLoginUser` 已存在 |
| 出口结论 | **G-ME-1～G-ME-4 全部达成**：资料卡新增 手机号/简介 展示与「编辑资料」入口，弹窗可修改 姓名/学号/学院/班级/手机号/个人简介，校验失败弹窗内红色提示，保存成功刷新 store 即时生效；`type-check` EXIT=0、双端 build EXIT=0、H5 实测通过并已恢复测试数据；未 commit |

---

## 0. 门禁对照（G-ME-1～G-ME-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-ME-1** 资料卡七行 + 编辑按钮 | ✅ 达成 | H5 实测卡片展示 角色=管理员 / 学号=000000 / 姓名=超级管理员 / 学院=信息中心 / 班级=- / 手机号 / 简介 七行 + 「编辑资料」按钮；卡片标题「个人信息」 |
| **G-ME-2** 弹窗编辑、校验与保存生效 | ✅ 达成 | 点击「编辑资料」弹「编辑个人信息」，含 姓名 */学号 */学院/班级/手机号/个人简介 六个带标签输入框并回填当前资料；手机号填 `123` 点保存 → 弹窗不关闭、弹窗内 `.error-text` 红色 `rgb(220,38,38)` 显示「手机号格式不正确」；改为 `13800000000` 保存 → 弹窗关闭、提示「保存成功」、卡片手机号即时更新 |
| **G-ME-3** 构建 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run build:h5` EXIT=0（`DONE Build complete.`）；`npm run build:mp-weixin` EXIT=0（`DONE Build complete.`） |
| **G-ME-4** 实测/清理/文档/合规 | ✅ 达成 | H5 实测（`localhost:5173/#/pages/mine/index`）通过；测试写入的管理员资料已恢复原值（`userPhone=NULL`、`userProfile='系统管理员'`，affected=1）；三件套落盘 + 根 `plan.md` 回写；本轮仅改 `mine/index.vue`、`casp-theme.scss`（及文档/plan 回写）；未改后端/受保护文件；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages/mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue) | ① 资料卡顶部加 `.section-title`「个人信息」，追加「手机号」「简介」两行（空值 `-`），卡片底部加「编辑资料」`wd-button`；② 新增 `wd-popup`（`position="center"` + `.modal`）「编辑个人信息」弹窗：姓名 */学号 */学院/班级/手机号/个人简介 六个 `.field` + `.label` + `wd-input`（`maxlength` 64/32/64/64/20/512，手机号 `type="tel"`），打开时回填 `store.state.profile` 并清空错误；③ 新增 `openEdit`/`validateText`/`submitEdit`：校验控制字符、必填（姓名/学号）、长度、手机号选填且匹配 `^1[3-9]\d{9}$`，失败设置 `formError` 并 `showTip`；④ 构造 `UserUpdateMyRequest` 调 `updateMyUser`（`userName/studentNo/userCollege/userClass/userProfile` 始终提交、选填项清空提交空串、手机号为空不提交、不提交 `userAvatar`），成功后 `getLoginUser` → `store.setLogin` → 关弹窗 + `successToast('保存成功')`，提交中禁用按钮防重复；⑤ 原有 `menus`/登出逻辑不变 |
| [caspUniapp/src/styles/casp-theme.scss](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/styles/casp-theme.scss) | `.mine` 段追加：`.mine .card .section-title { margin-bottom: 10px; }`、`.mine .modal .field { margin-bottom: 0; }`、`.mine .modal .error-text { margin-top: 4px; }`（弹窗字段间距与错误提示样式） |
| [doc/2026-12-29/UI-mine-edit-10-50-20-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-mine-edit-10-50-20-plan.md)（新增） | 现状核对、D-0～D-5、G-ME-1～4、回滚 |
| [doc/2026-12-29/UI-mine-edit-10-50-20-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-mine-edit-10-50-20-task.md)（新增） | T0 基线 / T1 改动 / T2 验证 / T3 回写 |
| [doc/2026-12-29/UI-mine-edit-10-50-20-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/UI-mine-edit-10-50-20-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.24→**v3.10.25**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：后端 Java/测试、`api/**`、`api/generated/**`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录页、其他页面、`sql/**`；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 实测（mine 编辑资料） | `http://localhost:5173/#/pages/mine/index`（当前登录管理员账号） | 资料卡七行 + 编辑按钮；弹窗标签/回填正常；手机号 `123` → 弹窗保持打开、红色「手机号格式不正确」；手机号 `13800000000` 保存 → 弹窗关闭、提示「保存成功」、卡片手机号即时更新；刷新后仍生效 |
| 改动范围核对 | `git status --short` / `git diff --stat` | 本轮改动仅 `mine/index.vue`、`casp-theme.scss` + 本轮三件套 + `plan.md` 回写；工作区其他改动为本轮前既有 |

**测试数据清理**：浏览器实测写入管理员（id=1）资料（`userPhone` 由 `NULL` 改为 `13800000000`、`userProfile` 由 `系统管理员` 改为 `测试简介fx2`）；验证后执行 `UPDATE casp_db.user SET userPhone = NULL, userProfile = '系统管理员' WHERE id = 1`（affected=1），复查 `userPhone=NULL`、`userProfile=系统管理员`，其余字段（`userName=超级管理员`、`studentNo=000000`、`userCollege=信息中心`、`userClass=-`）未变；零 DDL、零物理删除。

**边界说明**：① 编辑表单覆盖后端 `UserUpdateMyRequest` 的文本字段（姓名/学号/学院/班级/手机号/简介），不包含 `userAvatar`（保持原头像不变）；② 后端不允许手机号传空串，前端约定手机号留空表示保持原手机号不变并给出提示；③ 微信小程序端仅构建通过，未真机复测；④ 未新增前端单元测试（现有 vitest 用例未改动，既有 `auth.spec.ts` 10 项失败为本轮前既有问题）。
