# 活动表单发起者电话格式判断修复 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-phone-format-10-09-29 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-phone-format-10-09-29-plan.md)（D-0～D-3）· [task](./UI-phone-format-10-09-29-task.md) |
| 入口基线 | 活动表单「发起者电话」为 `wd-input type="number"`（H5 渲染 `<input type="number" step="0.000000000000000001" maxlength="20">`）；`validate()` 仅 `trim()` 后直接匹配 `^1[3-9]\d{9}$` |
| 出口结论 | **G-PHONE-1～G-PHONE-4 全部达成**：电话输入框改 `type="tel"`；校验与提交前统一 `normalizePhone` 规范化（去空白/横线/括号、去 `+86`/`86` 前缀）；合法 11 位手机号及常见书写格式均通过，非法号码仍被拒；`type-check` / `test` 33/33 / 双端 build 全绿；H5 实测通过；未 commit |

---

## 0. 门禁对照（G-PHONE-1～G-PHONE-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-PHONE-1** 输入框 `type="tel"` | ✅ 达成 | 浏览器实测（`localhost:5173/#/pages-admin/activity-form/index`，host）`input[type="tel"]` 存在，`maxlength=20`、初始值 `13800000001`；不存在 `type="number" && maxlength===20` 的电话输入框 |
| **G-PHONE-2** 合法号码规范化通过、非法仍拒 | ✅ 达成 | 实测 `normalizePhone` + `PHONE_PATTERN`：`13800138000`/`138 0013 8000`/`+86 13800138000`/`138-0013-8000`/`8613800138000` → 均得 `13800138000` 且 `test=true`；`12345`/`1380013800`/`23800138000` → `test=false`；输入框输入 `+86 138 0013 8000` 后 `form.organizerPhone` 完整保留，规范化 `13800138000` 通过电话校验（`validate()` 继续到「活动标题不能为空」） |
| **G-PHONE-3** 构建与测试 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| **G-PHONE-4** 文档与合规 | ✅ 达成 | 三件套落盘 + 根 `plan.md` 回写；仅改 `activity-form/index.vue`；未改后端/`api/**`/`api/generated`/受保护文件/`sql/**`；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages-admin/activity-form/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/activity-form/index.vue) | ① 电话 `wd-input` `type="number"` → `type="tel"`（保留 `:maxlength="20"`、`clearable`、placeholder）；② 新增 `normalizePhone(raw)`：`raw.replace(/[\s\-()]/g, '')` 去除空白/横线/括号，长度 >11 且以 `+86`/`86` 开头时去前缀；③ `validate()` 电话校验改用 `normalizePhone(form.organizerPhone)` 判空与匹配 `PHONE_PATTERN`；④ `buildBody()` 的 `organizerPhone` 改为 `normalizePhone(form.organizerPhone)`，提交规范化号码 |
| [doc/2026-12-28/UI-phone-format-10-09-29-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-phone-format-10-09-29-plan.md)（新增） | 背景、D-0～D-3、G-PHONE-1～4、回滚 |
| [doc/2026-12-28/UI-phone-format-10-09-29-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-phone-format-10-09-29-task.md)（新增） | T0 基线 / T1 改动 / T2 验证 / T3 回写 |
| [doc/2026-12-28/UI-phone-format-10-09-29-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-phone-format-10-09-29-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.19→**v3.10.20**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：后端 `ActivityServiceImpl`（`PHONE_PATTERN = ^1[3-9]\d{9}$`、`PHONE_MAX_LENGTH = 20` 与前端一致）、`api/**`、`api/generated/**`、受保护文件、`sql/**`；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 3 文件 33/33 PASS |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 浏览器实测 | `localhost:5173/#/pages-admin/activity-form/index`（host） | 电话框 `type="tel"`、`maxlength=20`；`normalizePhone` 9 组样例（5 组合法格式通过 / 3 组非法拒绝）；输入 `+86 138 0013 8000` 值完整保留且电话校验通过 |

**边界说明**：未在浏览器执行活动表单整单提交（其余必填字段未填）；通过组件 `validate()` 调用确认电话校验通过后继续进入「活动标题不能为空」，`buildBody()` 静态核对使用 `normalizePhone`。
