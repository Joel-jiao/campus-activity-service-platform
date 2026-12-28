# 个人中心三个操作按钮统一为菜单卡片样式 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | UI-mine-cards-09-34-53 |
| 日期 | 2026-12-28 |
| 依据 | [plan](./UI-mine-cards-09-34-53-plan.md)（D-0～D-3） |
| 出口 | G-MC-1～G-MC-4 全部达成；未 commit |

---

## T0 基线

- [x] T0.1 读取 `pages/mine/index.vue`：`.btns` 内 3 个 `wd-button`（我的学分/我的评价/登出），上方 `.menu` 为 `menu-item` 卡片。
- [x] T0.2 读取 `styles/casp-theme.scss`：`.mine .btns` 基础（2 列）与 768px（3 列）两处样式，仅被个人中心使用。

## T1 页面与样式改动

- [x] T1.1 `mine/index.vue`：新增 `ACTION_MENUS`（三项含标题+描述），`menus` 按角色拼接（admin 8+3 / host 1+3 / user 3）。
- [x] T1.2 `MenuItem` 增 `action?: 'logout'`；模板 `@click="onMenuClick(item)"`；删除 `.btns` 区块、`go`/`goCredit`/`goFeedback`。
- [x] T1.3 `casp-theme.scss` 删除 `.mine .btns` 基础与桌面两处规则。

## T2 验证

- [x] T2.1 `npm run type-check` EXIT=0。
- [x] T2.2 `npm run test` 3 文件 33/33 PASS；`npm run build:h5`、`npm run build:mp-weixin` EXIT=0。
- [x] T2.3 浏览器实测（`localhost:5173/#/pages/mine/index`，admin）：`.menu-item` 11 张，末尾三项为 我的学分/我的评价/登出 及说明文案；`.btns` 0 个、`uni-button` 0 个。
- [x] T2.4 `git diff` 仅 `mine/index.vue`、`casp-theme.scss`（及本轮文档/plan 回写），未改后端/受保护文件，未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/前端基线/当前阶段、§2.1、§2.3、§2.4、§10、§12。
