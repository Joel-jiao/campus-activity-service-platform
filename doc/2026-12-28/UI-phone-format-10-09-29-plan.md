# 活动表单发起者电话格式判断修复 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-phone-format-10-09-29 |
| 日期 | 2026-12-28 |
| 依据 | 用户浏览器选中活动表单「发起者电话」`input`（`type="number"`、`maxlength="20"`），反馈「电话格式判断出错」，并确认现象为「合法手机号被拒」 |
| 类型 | 前端管理表单输入与校验修复（uni-app H5 + 微信小程序双端） |
| 根因/背景 | 「发起者电话」使用 `wd-input type="number"`：H5 渲染为 `<input type="number" step="0.000000000000000001">`，受浏览器 number 约束（小数/科学计数法/非法字符直接清空、`+`/`-`/空格/`+86` 等常见电话写法无法正常保留），且 `uni-h5` 对 number 类型走 `useCache`/`validity` 特殊分支；`validate()` 仅对原值 `trim()` 后直接匹配 `^1[3-9]\d{9}$`，用户键入带空格/`+86`/横线或输入法引入的格式字符时会被判为格式不正确 |
| 目标 | ① 电话输入框改用 `type="tel"`，值始终按字符串处理，避免 number 输入框清空/小数/科学计数法问题；② 校验前对手机号做规范化（去空白、横线、括号，去 `+86`/`86` 前缀），合法 11 位手机号不再被拒；③ 提交时使用规范化后的号码；④ 其余字段与后端校验口径不变 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 输入类型改 `tel` | `pages-admin/activity-form/index.vue` 电话 `wd-input` `type="number"` → `type="tel"`，保留 `:maxlength="20"`、`clearable`、placeholder |
| D-1 | 规范化函数 | 新增 `normalizePhone(raw)`：去除空白字符与 `-`、`(`、`)`；若以 `+86`/`86` 开头且长度大于 11，去掉前缀 |
| D-2 | 校验与提交 | `validate()` 用 `normalizePhone(form.organizerPhone)` 判空与匹配 `PHONE_PATTERN`；`buildBody()` 提交 `normalizePhone(form.organizerPhone)` |
| D-3 | 不改项 | 不改后端 `ActivityServiceImpl`（`PHONE_PATTERN`/`PHONE_MAX_LENGTH` 口径一致）、`api/**`、`api/generated`、受保护文件、`sql/**`；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-PHONE-1 | 电话输入框 DOM 为 `type="tel"`，不再是 `type="number"` |
| G-PHONE-2 | `13800138000`、`138 0013 8000`、`+86 13800138000`、`138-0013-8000` 规范化后均通过 `^1[3-9]\d{9}$`；非法号码仍被拒 |
| G-PHONE-3 | `type-check`、`test` 33/33、`build:h5`、`build:mp-weixin` 均 EXIT=0 |
| G-PHONE-4 | 三件套落盘 + 根 `plan.md` 回写；仅改 `activity-form/index.vue`；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/pages-admin/activity-form/index.vue` 单文件，可 `git diff` 回退；无接口/数据/依赖变更。
