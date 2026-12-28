# 活动表单发起者电话格式判断修复 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-phone-format-10-09-29 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-phone-format-10-09-29-plan.md)（D-0～D-3） |
| 出口 | G-PHONE-1～G-PHONE-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 读取 `pages-admin/activity-form/index.vue`：电话 `wd-input` 位于模板 88-98 行（`type="number"`、`:maxlength="20"`）；`PHONE_PATTERN = /^1[3-9]\d{9}$/`（263 行）；`validate()` 电话校验 535-541 行；`buildBody()` 620 行。
- [x] T0.2 核对后端 `ActivityServiceImpl`：`PHONE_PATTERN = ^1[3-9]\d{9}$`（110 行）、`PHONE_MAX_LENGTH = 20`（135 行），前后端口径一致，后端不改。

## T1 页面改动

- [x] T1.1 电话 `wd-input` 的 `type="number"` 改为 `type="tel"`。
- [x] T1.2 新增 `normalizePhone(raw: string): string`：去除 `\s`、`-`、`(`、`)`，去掉 `+86`/`86` 前缀。
- [x] T1.3 `validate()` 电话校验改用 `normalizePhone`；`buildBody()` 提交 `normalizePhone(form.organizerPhone)`。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 浏览器实测（`localhost:5173/#/pages-admin/activity-form/index`）：电话框 `type="tel"`；`normalizePhone` 对 `13800138000`/`138 0013 8000`/`+86 13800138000`/`138-0013-8000` 均得 `13800138000`，非法号码不通过。
- [x] T2.4 `git diff` 本轮仅 `activity-form/index.vue`（及本轮文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段、§2.1、§2.3、§2.4、§10、§12。
