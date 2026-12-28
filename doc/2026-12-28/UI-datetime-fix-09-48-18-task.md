# 日期时间选择器时间戳显示与参数错误修复 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-datetime-fix-09-48-18 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-datetime-fix-09-48-18-plan.md)（D-0～D-3） |
| 出口 | G-DT-1～G-DT-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 读取 `components/DateTimePicker.vue`：`date` 传 `yyyy-MM-dd` 字符串、`confirm` 直接 `String(event.value)`；`time` 空值传空串。
- [x] T0.2 核对 `wot-design-uni@1.14.0` 源码：`wd-datetime-picker-view` `date` 类型 `modelValue` 为毫秒时间戳，非法回落 `minDate`（`now-10y` → 2016-01-01，`getTime()`=1451577600000，前 10 位即 1451577600）；`confirm` 回传毫秒时间戳；`time` 类型为 `HH:mm` 字符串。
- [x] T0.3 检索使用处：`activity-form`（4 个）、`operation-log`（2 个）、`credit-manage`（2 个）均经该组件。

## T1 组件修复

- [x] T1.1 新增 `datePickerValue`（毫秒时间戳，空值取当前日期）与 `timePickerValue`（`HH:mm`，空值取当前时间）。
- [x] T1.2 `onDateConfirm` 按时间戳（兼容秒级）格式化本地 `yyyy-MM-dd`；未选时间默认当前 `HH:mm`。
- [x] T1.3 `onTimeConfirm` 取 `HH:mm` 前缀，日期默认今天；`dateValue`/`timeValue` 经前缀解析后展示。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 浏览器实测（`localhost:5173/#/pages-admin/activity-form/index`，admin）：日期框打开默认 2026-12-28，确认后显示 `2026-12-28`（非 1451577600）；时间框打开默认 09:48。
- [x] T2.4 `git diff` 本轮仅 `DateTimePicker.vue`（及本轮文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段、§2.1、§2.3、§2.4、§10、§12。
