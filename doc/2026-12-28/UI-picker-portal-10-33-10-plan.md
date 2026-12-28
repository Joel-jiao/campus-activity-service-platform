# 弹窗内选择器无法关闭修复 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-picker-portal-10-33-10 |
| 日期 | 2026-12-28 |
| 依据 | 用户浏览器选中分类管理弹窗内「状态」选择器（`uni-picker-view-group`，选项「启用/停用」），反馈「div 无法关闭，在选择启用或停用后应关闭，bug：无法关闭且无法再点击启停按钮」 |
| 类型 | 前端组件缺陷修复（uni-app H5 + 微信小程序双端） |
| 根因 | ① 新增/编辑弹窗为 `wd-popup position="center"`，其容器带 `transform: translate(-50%,-50%)`，成为 `position: fixed` 后代的包含块；② 弹窗内 `wd-picker` 的选择器弹层（`wd-popup position="bottom"`，`hide-when-close=false`）是 modal 的 `fixed` 后代，定位相对 modal 而非视口，打开时出现在页面中部而非底部；③ 点「完成/取消」后弹层进入 `wd-slide-up-leave-to`（`translateY(100%)`），但只下移自身高度，仍停留在视口内（`top≈555`，视口 844），遮挡弹窗下方区域且永不隐藏，表现为「无法关闭、无法再点击状态选择器」；④ 同类隐患：`user-manage` 弹窗内「角色」选择器（`wd-picker`） |
| 目标 | ① 弹窗内选择器弹层脱离 modal 的 transform 包含块，定位相对视口底部；② 确认/取消后完全滑出视口并解除遮挡；③ 选择值正常回填；④ 两处弹窗内选择器（`category-manage` 状态、`user-manage` 角色）一并修复 |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 使用 `wd-picker` 自带 `root-portal` 属性 | `wot-design-uni@1.14.0` `wd-picker` 支持 `rootPortal`：H5 用 `<teleport to="body">`、小程序用 `<root-portal>` 渲染弹层，脱离 modal 的 transform 包含块，`fixed` 重新相对视口 |
| D-1 | 仅给「弹窗内」的 `wd-picker` 加 `root-portal` | 页面级筛选选择器（活动页、分类/用户/活动管理筛选等）不在 transform 容器内，行为正常，不加避免无谓改动 |
| D-2 | 不改 wot-design-uni 源码、不改弹窗组件 | 组件库自带属性即可解决，不引入依赖、不改第三方包 |
| D-3 | 不改项 | 不改后端、`api/**`、`api/generated`、受保护文件、`sql/**`；不新增依赖；不 commit |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-PK-1 | 分类管理弹窗内状态选择器打开时弹层锚定视口底部（rect 顶 ≈ 视口高 − 弹层高）、已 teleport 到 body；确认/取消后弹层完全滑出视口（rect 顶 ≥ 视口高），不遮挡弹窗按钮 |
| G-PK-2 | 拖动选择「停用」并点「完成」后，弹窗内状态显示更新为「停用」，弹层关闭，弹窗「确定」按钮可点击 |
| G-PK-3 | 用户管理弹窗内角色选择器同样锚定视口底部、完成后完全滑出视口 |
| G-PK-4 | `type-check`、`test` 33/33、`build:h5`、`build:mp-weixin` 均 EXIT=0 |
| G-PK-5 | 三件套落盘 + 根 `plan.md` 回写；仅改 `category-manage/index.vue`、`user-manage/index.vue`；未 commit |

## 3. 回滚

仅涉及 `caspUniapp/src/pages-admin/category-manage/index.vue`、`caspUniapp/src/pages-admin/user-manage/index.vue` 两个前端文件的 `root-portal` 属性，可 `git diff` 回退；无接口/数据/依赖变更。
