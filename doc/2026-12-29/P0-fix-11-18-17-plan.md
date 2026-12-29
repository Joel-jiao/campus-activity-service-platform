# P0 上线阻塞项修复 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | P0-fix-11-18-17 |
| 日期 | 2026-12-29 |
| 依据 | [RELEASE-blockers 评估](../RELEASE-blockers-11-05-14-build.md) P0-01～P0-07 + 本轮用户决策 |
| 目标 | 按用户决策修复 P0-01～P0-07 中本地可闭环部分，同步文档与发布基线，提交并打发布 tag |
| 约束 | 不改后端业务代码/SQL 结构；不写库/不执行 SQL；不提交任何真实凭据；不改 `.env.development.local` |

---

## 1. 用户决策（本轮输入）

| 编号 | 决策 |
| --- | --- |
| D-1 小程序登录 | **恢复微信登录，且微信登录授权后必须绑定学号（系统已有账户）才能进入系统** |
| D-2 生产域名 | **改为构建时注入**：前端构建从环境变量读取 API 地址，仓库保留占位示例与部署说明 |
| D-3 凭据/DB/真机 | **仅做本地可闭环项**：代码、脚本、文档与守卫验证；生产注入、补丁执行、COS 正向与真机回归输出外部执行清单 |
| D-4 Git | **提交并打 tag**（如 `v1.0.0-rc1`），不 push |

---

## 2. 阻塞项处置方案

| 编号 | 阻塞项 | 本轮方案 | 闭环判定 |
| --- | --- | --- | --- |
| P0-01 | 生产前端域名占位 | 新增 `caspUniapp/scripts/build.mjs`：校验 `VITE_API_BASE_URL_H5` / `VITE_API_BASE_URL_MP` 注入，生成临时 `.env.production.local` 后构建并清理；`.env.production` 去占位改为说明，新增 `.env.production.example`；`package.json` `build:h5`/`build:mp-weixin` 改走脚本；README/检查单补部署说明 | 缺 env 构建 fail-fast；注入 env 构建成功且产物含注入域名 |
| P0-02 | 基线不干净/单测失败/文档不一致 | 恢复 `wx-login` 后 `auth.spec.ts` 回归全绿；新增 `needBind` 守卫用例；移除登录页调试 `code/message` 输出；同步 `plan.md`、`release-checklist.md`、`当前项目漏洞或缺陷.md` 口径；全部提交并打 tag | `npm run test` 33/33（或更多）全绿；`type-check`/双端构建通过；`git status` 干净；tag 存在 |
| P0-03 | 小程序登录未定稿 | 恢复 `pages/wx-login/index.vue` 并重写为生产版绑定页（仅保留学号+密码绑定）；恢复 `App.vue` 静默 `wx.login` + `needBind` 强制跳绑定页；`utils/auth.ts` 恢复 wx 错误码分支并在 `requireLogin` 增加 `needBind` 拦截；`pages.json` 恢复页面注册；登录页小程序端补「微信登录」按钮（H5 仅账号密码） | 未绑定用户无法进入业务页（App 与 requireLogin 双重拦截）；绑定成功后 `reLaunch` 活动页；`auth.spec.ts` 覆盖 `needBind` 拦截 |
| P0-04 | 生产 env/COS 未注入 | 本地不注入真实凭据；更新检查单 §2/§3（新增前端构建变量说明）与外部执行清单 | 输出外部执行步骤与验收命令 |
| P0-05 | 数据库发布步骤未执行 | 不连接/不写生产库；检查单 §3 明确备份→补丁→部署→`encrypt` 回填→校验步骤与禁止项 | 外部执行清单可照单执行 |
| P0-06 | 初始/演示口令 `12345678` | 不修改种子/演示脚本（本地演示需要）；检查单 §3 增加「账号口令处置」强制步骤：生产禁导演示数据、初始/管理账号改强口令 | 检查单含强制步骤与核验 SQL |
| P0-07 | 小程序平台前置未闭环 | 本地可做：`build:mp-weixin` 产物核对 `project.config.json` appid；检查单更新 FUNC-01（恢复微信登录+强制绑定学号，手机号入口保持关闭）、FUNC-08（20 页口径恢复）；平台侧项登记外部清单 | 产物 appid 一致；文档口径与代码一致 |

---

## 3. 风险与回滚

- 风险：`requireLogin` 增加 `needBind` 拦截可能影响既有 H5/账号登录流程 → `needBind` 默认 `false`，仅小程序微信临时账号为 `true`，H5 不受影响；`npm run test` 覆盖。
- 风险：构建脚本改写 `.env.production.local` → 已做备份/恢复；若构建失败仍恢复原文件。
- 风险：提交范围混入敏感/无关文件 → 提交前检查 `git status`/`git diff`，不提交 `.env.development.local`、`dist/`、`target/`。
- 回滚：`git revert` 本轮提交 / 删除 tag；文档改动可单独回退。
