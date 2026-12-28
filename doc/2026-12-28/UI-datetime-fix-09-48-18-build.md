# 日期时间选择器时间戳显示与参数错误修复 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-datetime-fix-09-48-18 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-datetime-fix-09-48-18-plan.md)（D-0～D-3）· [task](./UI-datetime-fix-09-48-18-task.md) |
| 入口基线 | `DateTimePicker.vue` 对 `wd-datetime-picker` date 类型传 `yyyy-MM-dd` 字符串、confirm 直接 `String(value)`；选日期后 `.dtp-box` 显示 `1451577600`，提交 `1451577600000 00:00:00` 导致后端 `40000 请求参数错误` |
| 出口结论 | **G-DT-1～G-DT-4 全部达成**：date 类型按毫秒时间戳传值并归一化回 `yyyy-MM-dd HH:mm:ss`，空值默认当前日期/时间；`type-check` / `test` 33/33 / 双端 build 全绿；H5 实测通过；未 commit |

---

## 0. 门禁对照（G-DT-1～G-DT-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-DT-1** 日期默认当前且显示正常 | ✅ 达成 | 浏览器实测（admin，活动表单）：点击首个 `.dtp-box` 选择器默认选中 2026 / 12 / 28；确认后 `.dtp-box` 显示 `2026-12-28`，无纯数字时间戳 |
| **G-DT-2** 时间默认当前且格式合法 | ✅ 达成 | 点击相邻时间框选择器默认 09:48（当前北京时间）；`onDateConfirm` 未选时间时默认当前 `HH:mm`，输出恒为 `yyyy-MM-dd HH:mm:00` |
| **G-DT-3** 构建与测试 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| **G-DT-4** 文档与合规 | ✅ 达成 | 三件套落盘 + 根 `plan.md` 回写；仅改 `DateTimePicker.vue`；未改后端/`api/**`/受保护文件/`sql/**`；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/components/DateTimePicker.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/components/DateTimePicker.vue) | ① 模板 `wd-datetime-picker` date 改绑 `datePickerValue`、time 改绑 `timePickerValue`；② 新增纯函数 `pad/formatDate/formatTime/parseDatePrefix`；`dateValue`/`timeValue` 经 `yyyy-MM-dd` 前缀解析后再展示；③ `datePickerValue` 返回本地毫秒时间戳（解析 `modelValue` 日期前缀，空/非法取 `new Date().getTime()`）；`timePickerValue` 返回 `HH:mm`（空取当前时间）；④ `onDateConfirm` 把数值/纯数字字符串按时间戳解析（`<1e12` 视为秒级 ×1000）→ 本地 `yyyy-MM-dd`，未选时间默认当前 `HH:mm`；⑤ `onTimeConfirm` 取 `HH:mm` 前缀，日期默认今天 |
| [doc/2026-12-28/UI-datetime-fix-09-48-18-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-datetime-fix-09-48-18-plan.md)（新增） | 根因、D-0～D-3、G-DT-1～4、回滚 |
| [doc/2026-12-28/UI-datetime-fix-09-48-18-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-datetime-fix-09-48-18-task.md)（新增） | T0 基线 / T1 修复 / T2 验证 / T3 回写 |
| [doc/2026-12-28/UI-datetime-fix-09-48-18-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-datetime-fix-09-48-18-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.17→**v3.10.18**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：使用该组件的页面（`activity-form`/`operation-log`/`credit-manage`）、后端 Java/测试、`api/**`、`api/generated/**`、受保护文件、`sql/**`；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 3 文件 33/33 PASS |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 浏览器实测 | `localhost:5173/#/pages-admin/activity-form/index`（admin） | 日期选择器默认 2026-12-28，确认后 `.dtp-box` 显示 `2026-12-28`；时间选择器默认 09:48（当前时间），时间框显示 `09:48` |

**边界说明**：未在浏览器完成活动表单整单提交（表单其余必填项未逐项填写），「请求参数错误」根因（非法日期字符串）已由确认后 `.dtp-box` 显示与 `modelValue` 拼接逻辑消除；审计日志/学分管理两处筛选复用同一组件，未单独实测；微信小程序端仅构建通过，未真机复测。
