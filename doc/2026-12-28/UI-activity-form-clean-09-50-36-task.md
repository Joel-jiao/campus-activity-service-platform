# 活动表单安全移除封面图地址与活动图片字段 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-activity-form-clean-09-50-36 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-activity-form-clean-09-50-36-plan.md)（D-0～D-3） |
| 出口 | G-AF-1～G-AF-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 读取 `pages-admin/activity-form/index.vue`：模板 205-234 行为「封面图地址」「活动图片」两个 `wd-input`；`form` 含 `coverImage`/`activityImages`；`fillForm` 回填；`validate` 两条校验；`buildBody` 回传。
- [x] T0.2 核对后端 `ActivityServiceImpl.editActivity`：`UpdateWrapper` 无条件 `.set("coverImage", ...)`、`.set("activityImages", ...)`，字段缺失会写 NULL → 必须隐藏透传；`validateActivityFields` 两者均可空（≤512 / ≤1024）。

## T1 页面改动

- [x] T1.1 模板删除「封面图地址」「活动图片」两个 `.field` 块，保留「视频链接」「注意事项」。
- [x] T1.2 `form.coverImage`/`form.activityImages` 加注释标明隐藏透传；`fillForm`/`buildBody` 原样保留。
- [x] T1.3 `validate()` 删除两条对应 `validateText`。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 浏览器实测（`localhost:5173/#/pages-admin/activity-form/index`，admin）：页面检索「封面图」「活动图片」0 命中；`补充信息` 仅「视频链接」「注意事项」；其余表单正常渲染。
- [x] T2.4 `git diff` 本轮仅 `activity-form/index.vue`（及本轮文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段、§2.1、§2.3、§2.4、§10、§12。
