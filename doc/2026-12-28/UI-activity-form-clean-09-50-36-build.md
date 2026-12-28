# 活动表单安全移除封面图地址与活动图片字段 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-activity-form-clean-09-50-36 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-activity-form-clean-09-50-36-plan.md)（D-0～D-3）· [task](./UI-activity-form-clean-09-50-36-task.md) |
| 入口基线 | 活动表单「补充信息」区含「封面图地址」「视频链接」「活动图片」「注意事项」四个输入；`form.coverImage`/`form.activityImages` 参与校验与提交 |
| 出口结论 | **G-AF-1～G-AF-4 全部达成**：两个字段从表单移除且校验清理；`coverImage`/`activityImages` 作为隐藏透传字段在编辑时原样回传，避免后端整表单更新清空存量值；`type-check` / `test` 33/33 / 双端 build 全绿；H5 实测通过；未 commit |

---

## 0. 门禁对照（G-AF-1～G-AF-4）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-AF-1** 表单不再展示两字段 | ✅ 达成 | 浏览器实测（`localhost:5173/#/pages-admin/activity-form/index`，admin）检索「封面图」「活动图片」0 命中；`补充信息` 仅「视频链接」「注意事项」，其余字段正常渲染 |
| **G-AF-2** 存量值安全透传 | ✅ 达成 | `fillForm` 仍执行 `form.coverImage = vo.coverImage ?? ''`、`form.activityImages = vo.activityImages ?? ''`；`buildBody` 仍输出 `coverImage` 与 `activityImages`；新建时两者为空串，后端 `validateActivityFields`/`validateCoreFields` 均为可空（≤512 / ≤1024） |
| **G-AF-3** 构建与测试 | ✅ 达成 | `npm run type-check` EXIT=0；`npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0 |
| **G-AF-4** 文档与合规 | ✅ 达成 | 三件套落盘 + 根 `plan.md` 回写；仅改 `activity-form/index.vue`；未改后端/`api/**`/`api/generated`/受保护文件/`sql/**`；未 commit |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages-admin/activity-form/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/activity-form/index.vue) | ① 模板删除「封面图地址」「活动图片」两个 `.field` 块（含 `wd-input`），`补充信息` 保留「视频链接」「注意事项」；② `form.coverImage`/`form.activityImages` 保留并加注释「隐藏透传字段：表单不展示，编辑时原样回传，避免整表单覆盖清空存量值」；③ `validate()` 删除 `validateText(form.activityImages, ...)` 与 `validateText(form.coverImage, ...)` 两条；④ `fillForm`/`buildBody` 原样保留以保证存量值回传 |
| [doc/2026-12-28/UI-activity-form-clean-09-50-36-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-activity-form-clean-09-50-36-plan.md)（新增） | 背景、D-0～D-3、G-AF-1～4、回滚 |
| [doc/2026-12-28/UI-activity-form-clean-09-50-36-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-activity-form-clean-09-50-36-task.md)（新增） | T0 基线 / T1 改动 / T2 验证 / T3 回写 |
| [doc/2026-12-28/UI-activity-form-clean-09-50-36-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-28/UI-activity-form-clean-09-50-36-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.18→**v3.10.19**、前端基线、当前阶段；§2.1、§2.3、§2.4、§10、§12 |

未改动：后端 `ActivityServiceImpl`/`ActivityAddRequest`、`api/**`、`api/generated/**`、`activity-detail` 详情展示、受保护文件、`sql/**`；未 commit。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| TypeScript 类型检查 | `npm run type-check`（`caspUniapp`） | EXIT=0 |
| 前端单测 | `npm run test`（`caspUniapp`） | 3 文件 33/33 PASS |
| H5 生产构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序生产构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| H5 浏览器实测 | `localhost:5173/#/pages-admin/activity-form/index`（admin） | 「封面图」「活动图片」文本 0 命中；`补充信息` 仅「视频链接」「注意事项」；基础信息/时间信息字段正常渲染 |

**边界说明**：未在浏览器执行活动编辑整单提交以实测 `coverImage`/`activityImages` 透传落库（静态核对 `fillForm`/`buildBody` 保留回传路径）；新建表单同样未提交。
