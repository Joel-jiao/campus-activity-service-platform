# 活动表单安全移除封面图地址与活动图片字段 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-activity-form-clean-09-50-36 |
| 日期 | 2026-12-28 |
| 依据 | 用户浏览器选中活动表单「封面图地址」「活动图片」两个 `wd-input`，要求「安全删除」 |
| 类型 | 前端管理表单字段收敛（uni-app H5 + 微信小程序双端） |
| 根因/背景 | 两字段为手填 URL，暂不接上传；后端 `editActivity` 用 `UpdateWrapper` 对 `coverImage`/`activityImages` 无条件 `.set(...)`（整表单覆盖），若前端直接删掉字段回传 null 会清空存量活动的已有值，因此必须「隐藏透传」而非直接丢弃 |
| 目标 | ① 表单不再展示「封面图地址」「活动图片」两个输入项及其校验；② 编辑时把 `vo.coverImage`/`vo.activityImages` 原样回传，存量数据不被清空；③ 新建时两者为空不影响创建（后端均为可空字段）；④ 其余字段与布局不变 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 模板删除 | `pages-admin/activity-form/index.vue` 删除「封面图地址」「活动图片」两个 `.field` 块；`补充信息` 区保留「视频链接」「注意事项」 |
| D-1 | 隐藏透传 | `form` 保留 `coverImage`/`activityImages`（注释标明隐藏透传），`fillForm` 仍从 `ActivityVO` 回填，`buildBody` 仍回传，保证后端整表单更新不清空存量值 |
| D-2 | 校验清理 | `validate()` 移除 `activityImages`（活动图片）/`coverImage`（封面图地址）两条 `validateText`（字段已不可编辑，存量值由后端既有约束保证） |
| D-3 | 不改项 | 不改后端 `ActivityServiceImpl`、`ActivityAddRequest`、`api/**`、`api/generated`、`activity-detail` 展示、受保护文件、`sql/**`；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-AF-1 | 活动表单页面无「封面图」「活动图片」标签/占位符；`补充信息` 仅「视频链接」「注意事项」 |
| G-AF-2 | 编辑既有活动时 `buildBody` 仍携带原 `coverImage`/`activityImages`；新建时为空不报错 |
| G-AF-3 | `type-check`、`test` 33/33、`build:h5`、`build:mp-weixin` 均 EXIT=0 |
| G-AF-4 | 三件套落盘 + 根 `plan.md` 回写；仅改 `activity-form/index.vue`；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/pages-admin/activity-form/index.vue` 单文件，可 `git diff` 回退；无接口/数据/依赖变更。
