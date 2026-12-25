# 前端 UI 组件化美化（跨端组件库 wot-design-uni）— Build

> Plan：[UI-cross-10-47-03-plan.md](./UI-cross-10-47-03-plan.md) · Task：[UI-cross-10-47-03-task.md](./UI-cross-10-47-03-task.md)
> 执行时间：2026-12-25 10:50～11:20（Asia/Shanghai）· 范围：仅前端 `caspUniapp/`；不改后端/SQL/`api/**`/`stores/user.ts`/`utils/auth.ts`；不写库；未 commit。

## 1. 改动文件清单

### 1.1 新增（本轮）
| 路径 | 说明 |
| --- | --- |
| `caspUniapp/src/styles/design-tokens.scss` | 设计 token（Ant Design 视觉规范）：品牌色（默认沿用 `#2563eb→#4f46e5`）、中性灰阶、圆角/阴影/间距，并映射 wot-design-uni CSS 变量（`--wot-color-theme`、`--wot-button-*`、`--wot-input-*` 等）；**主题色待定，后续只改此文件** |
| `caspUniapp/src/styles/wd-desktop.scss` | 跨端组件在 H5 桌面断点的密度/对齐适配（筛选区、表单字段、弹层 `.modal`、`CaspTable`） |
| `caspUniapp/src/components/CaspTable.vue` | 跨端表格封装（`wd-table` + `wd-table-col`），支持列定义/格式化/静态插槽 `action`/`completed`/`totalScore` |

### 1.2 修改（本轮）
| 路径 | 说明 |
| --- | --- |
| `caspUniapp/package.json` / `package-lock.json` | 新增 `wot-design-uni@^1.14.0`（实际锁定 1.14.0，peer `vue>=3.2.47`，满足 3.4.21） |
| `caspUniapp/src/pages.json` | 新增 `easycom.custom`: `"^wd-(.*)": "wot-design-uni/components/wd-$1/wd-$1.vue"`；页面/分包/tabBar 3 项未变 |
| `caspUniapp/tsconfig.json` | `types` 增加 `wot-design-uni/global`（easycom 组件类型提示） |
| `caspUniapp/src/main.ts` | 引入 `design-tokens.scss`、`wd-desktop.scss` |
| `caspUniapp/src/components/DateTimePicker.vue` | 改基于 `wd-datetime-picker`（date + time 两段），保持 `modelValue/placeholder/disabled/update:modelValue` 契约与 `yyyy-MM-dd HH:mm:ss` 字符串格式 |
| 学生端 9 页（`src/pages/**`） | activity（3 个 `wd-picker`、5 Tab `wd-tabs`、5 表 `CaspTable` + `wd-icon` 操作）、activity-detail（`wd-button`/`wd-textarea`/`wd-popup`/`useMessage`）、login/wx-login（`wd-input` + `show-password`、`wd-button`）、notification/feedback（`wd-button`/`useMessage` 确认）、mine（`wd-button`）、checkin（`wd-input` + `wd-button`）、credit（仅样式配套，无原生表单控件可替换） |
| 管理端 12 页（`src/pages-admin/**`） | index/dashboard（`wd-button`/`wd-picker`/`wd-loading`/`wd-status-tip`）、activity-manage/activity-form（`wd-input`/`wd-textarea`/`wd-picker`/`wd-switch`/`wd-button`/`wd-tag`/`useMessage`）、activity-audit/signup-manage/checkin-manage/credit-manage/notification-send/operation-log/user-manage/category-manage（筛选/表单/按钮/弹层统一组件化，自定义 `.mask` 改 `wd-popup`，`uni.showModal` 改 `useMessage().confirm`） |

> 说明：仓库中 `src/App.vue`、`src/api/**`、`src/utils/format.ts`、`src/styles/casp-theme.scss`（仅含上轮 `.my-signups` 删除）、后端 Java/SQL 等 `git status` 显示为修改，均为**此前轮次遗留未提交改动**，本轮未触碰（`notify.ts` 保持 `uni.showToast` 签名与实现不变；`auth.ts`/`stores/user.ts` 零改动）。
> 组件使用量：21 页合计 185 处 `<wd-*`。

## 2. 组件映射摘要

| 旧写法 | 新组件 | 覆盖 |
| --- | --- | --- |
| `<button>`（72 处） | `wd-button`（primary/error/info、small/large/block/plain） | 全量清零 |
| `<input>`（53 处） | `wd-input`（clearable / `show-password` / 数字键盘 type） | 全量清零 |
| `<textarea>`（8 处） | `wd-textarea`（`show-word-limit`，保留原 maxlength） | 全量清零 |
| `<picker>`（21 处） | `wd-picker`（`columns` + `model-value`，`@confirm` 按标签映射回索引） | 全量清零 |
| `<switch>` | `wd-switch` | 全量清零 |
| 自定义 5 Tab | `wd-tabs` / `wd-tab` | activity 页 |
| 活动页 5 张表 | `CaspTable`（`wd-table` + `wd-table-col`） | activity 页 |
| `.mask > .modal` 弹层 | `wd-popup`（居中，保留 `.modal` 内容结构与样式） | 管理端审核/驳回/用户/分类等弹层 |
| `uni.showModal`（13 处） | `useMessage().confirm` + `<wd-message-box />` | 全量清零 |
| 自绘日期时间 | `DateTimePicker.vue`（`wd-datetime-picker`） | 管理端表单/日志/学分页沿用 |

## 3. 验证结果

| # | 校验项 | 结果 |
| --- | --- | --- |
| 1 | `npm run type-check`（`vue-tsc --noEmit`） | EXIT=0，0 error |
| 2 | `npm run build:h5` | EXIT=0（`DONE Build complete.`） |
| 3 | `npm run build:mp-weixin` | EXIT=0；`dist/build/mp-weixin/app.json`：主包 9 页、tabBar 3 项（活动/通知/我的）、分包 12 页；产物已按需包含 `node-modules/wot-design-uni/components`（easycom 生效） |
| 4 | 原生控件清零扫描（21 页） | `<button>` 0、`<input>` 0、`<textarea>` 0、`<picker>` 0、`<switch>` 0、`uni.showModal` 0、`class="mask"` 0；剩余 `class="modal"` 12 处均为 `wd-popup` 内部卡片（由 `wd-desktop.scss .wd-popup .modal` 承载样式） |
| 5 | 静态边界 | `package.json` 仅新增 `wot-design-uni`，无 `ant-design-vue`/`element-plus`；`src` 无新引入 Web DOM API（仅既有 `utils/export.ts` H5 导出分支使用 `document`）；`api/**`、`stores/user.ts`、`utils/auth.ts` 本轮无 diff |
| 6 | H5 运行实测（`http://localhost:5173`，学生 `2023010101`） | 登录页 `wd-input` 密码显隐正常；活动页 3 筛选项 + 5 Tab + 表格数据行 + 放大镜操作正常渲染；切换「我的活动」「综测成绩统计」表格列与数据切换正常；放大镜打开活动详情（25 字段/按钮）正常；通知页列表 + 未读角标落「通知」正常；个人中心正常 |
| 7 | H5 运行实测（管理端 `admin`） | portal 8 入口；dashboard 4 指标卡 + 趋势；activity-manage 15 条活动、`wd-tag` 状态、筛选/按钮正常；activity-form 完整表单字段渲染；user-manage 10 条用户 + 新增用户 `wd-popup` 正常；管理端控制台 0 报错 |
| 8 | 本地验证环境 | 为实测启动本地 H5 dev（5173）与后端 dev jar（8101，`CASP_DB_PASSWORD` 仅进程环境变量注入，未落盘/未写入本文件，日志输出到系统 TEMP）；后端只读/正常登录请求，无写库、无 DDL；未 commit |

实测截图（临时目录）：学生活动页 `page-2026-12-25T03-12-45-901Z.jpg`、我的活动 `…03-12-57-602Z.jpg`、综测 `…03-13-03-656Z.jpg`、详情 `…03-13-10-284Z.jpg`、通知 `…03-13-35-564Z.jpg`、我的 `…03-13-41-999Z.jpg`；管理端 `admin_portal.jpg`、`admin_dashboard.png`、`activity_manage.png`、`activity_form.png`、`user_manage.png`、`add_user_popup.png`。

## 4. 偏差与处理（DV-UIKIT）

| 编号 | 现象 | 处理 |
| --- | --- | --- |
| DV-UIKIT-01 | 本机 `registry.npmjs.org` DNS 不可达（`ENOTFOUND`） | 通过 `https://registry.npmmirror.com` 安装 `wot-design-uni@1.14.0`，锁定版本；`package-lock.json` resolved 指向镜像，若 CI 需官方源可按 lock 重装 |
| DV-UIKIT-02 | 主题色待用户提供 | 暂沿用现有蓝紫主色作为默认值，全部集中于 `design-tokens.scss`，后续给色值后单点替换即可 |
| DV-UIKIT-03 | 学生端 `credit/index.vue` 无原生表单/按钮控件（仅卡片与文案空态） | 保持其主题卡片视觉，未强行替换组件（已在静态扫描与实测中确认正常） |
| DV-UIKIT-04 | `casp-theme.scss` 旧页面规则未整批删除 | 为降低 21 页同时改造的回归风险，保留旧主题作为壳层/兜底（H5 桌面壳、原生 tabBar、既有布局类），后续可另轮清理无效选择器 |
| DV-UIKIT-05 | `wd-table` 在 `CaspTable` 中动态插槽名对微信小程序兼容性有风险 | 改为静态插槽 `action`/`completed`/`totalScore`，列定义通过 `slot` 字段声明，双端构建通过 |
| DV-UIKIT-06 | `wd-picker` 以标签字符串回传，按 `indexOf` 映射索引 | 约定筛选/枚举标签唯一（当前各页面满足）；`message.confirm` 取消时 Promise reject，页面统一 `.catch(() => {})` 防止未处理拒绝 |
| DV-UIKIT-07 | `utils/notify.ts` 位于非组件上下文（守卫/工具函数），不宜依赖组件库 toast 实例 | 保持 `uni.showToast` 封装不变（受保护文件本轮零改动），跨端稳定 |
| DV-UIKIT-08 | H5 学生端首次加载控制台出现 3 条 `Unhandled Promise rejection`（发生在登录重定向/初始化阶段），管理端 0 条 | 与本次组件替换无直接关联（登录前接口/守卫初始化链路），未在本次改动范围内修改，后续可单独排查 |
| DV-UIKIT-09 | 微信小程序真机无法自动化验证（既有 EXT-F6 限制） | 已完成 `build:mp-weixin` 通过、产物页面/组件检查、无 Web DOM 直接依赖；真机视觉核验沿用既有外部前置口径 |

## 5. 回滚方式

```powershell
# 1) 还原依赖与配置文件
git checkout -- caspUniapp/package.json caspUniapp/package-lock.json caspUniapp/src/pages.json caspUniapp/tsconfig.json caspUniapp/src/main.ts
# 2) 还原本轮页面与组件（注意保留其他轮次未提交改动，按文件清单精确 checkout）
git checkout -- caspUniapp/src/components/DateTimePicker.vue caspUniapp/src/pages caspUniapp/src/pages-admin
# 3) 删除本轮新增文件
Remove-Item caspUniapp/src/components/CaspTable.vue, caspUniapp/src/styles/design-tokens.scss, caspUniapp/src/styles/wd-desktop.scss
# 4) 还原依赖目录
cd caspUniapp; npm install
```
