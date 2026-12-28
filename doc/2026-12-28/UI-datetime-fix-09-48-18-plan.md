# 日期时间选择器时间戳显示与参数错误修复 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-datetime-fix-09-48-18 |
| 日期 | 2026-12-28 |
| 依据 | 用户浏览器选中 `.dtp-box`（显示 `1451577600`），反馈「请求参数错误，初步判断为选择时间后出现错误，不出现日期而是出现 10 位数字，且点击应默认选择当前时间」 |
| 类型 | 前端组件缺陷修复（uni-app H5 + 微信小程序双端） |
| 根因 | `DateTimePicker.vue` 对 `wd-datetime-picker`（wot-design-uni 1.14.0）契约使用错误：① `date` 类型 `model-value` 要求**毫秒时间戳**，组件传 `yyyy-MM-dd` 字符串 → `correctValue` 判定非法回落 `minDate`（10 年前 2016-01-01），打开不定位当前日期；② `confirm` 回传毫秒时间戳（13 位），组件直接 `String(value)` 拼成 `1451577600000 00:00:00`，`.dtp-box` 取前 10 位显示 `1451577600`，提交给后端的日期非法 → `40000 请求参数错误`；③ `time` 类型未选值时传空串，打开回落 `00:00` 而非当前时间 |
| 目标 | ① 日期/时间选择器打开默认定位当前日期/当前时间；② 确认后 `modelValue` 恒为 `yyyy-MM-dd HH:mm:ss` 合法格式，`.dtp-box` 显示正常日期/时间；③ 兼容秒级时间戳回传；④ 所有使用处（活动表单 4 个、审计日志 2 个、学分管理 2 个）一并修复 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 传入合法 picker 值 | 新增 `datePickerValue`（解析 `modelValue` 日期前缀为本地日期毫秒时间戳，空/非法时取 `new Date().getTime()`）与 `timePickerValue`（`timeValue` 或当前 `HH:mm`）传给 `wd-datetime-picker` |
| D-1 | 确认值归一化 | `onDateConfirm` 将数值/纯数字字符串按时间戳解析（`<1e12` 视为秒级乘 1000），格式化为本地 `yyyy-MM-dd`；`onTimeConfirm` 取 `HH:mm` 前缀；未选时间时默认当前 `HH:mm`（原 `00:00`） |
| D-2 | 显示值校验 | `dateValue`/`timeValue` 改为经 `yyyy-MM-dd` 前缀解析后再展示，非法值不再原样显示数字 |
| D-3 | 不改项 | 不改页面、后端、`api/**`、`api/generated`、受保护文件、`sql/**`；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-DT-1 | 空值点击日期框，选择器默认定位当前日期（2026-12-28）；确认后 `.dtp-box` 显示 `yyyy-MM-dd`，不出现纯数字 |
| G-DT-2 | 空值点击时间框，选择器默认定位当前时间（HH:mm）；确认后 `modelValue` 为 `yyyy-MM-dd HH:mm:00` |
| G-DT-3 | `type-check`、`test` 33/33、`build:h5`、`build:mp-weixin` 均 EXIT=0 |
| G-DT-4 | 三件套落盘 + 根 `plan.md` 回写；仅改 `DateTimePicker.vue`；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/components/DateTimePicker.vue` 单文件，可 `git diff` 回退；无接口/数据/依赖变更。
