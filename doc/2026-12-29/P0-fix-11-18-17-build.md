# P0 上线阻塞项修复 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | P0-fix-11-18-17 |
| 日期 | 2026-12-29 |
| 依据 | [plan](./P0-fix-11-18-17-plan.md) · [task](./P0-fix-11-18-17-task.md) · [RELEASE-blockers 评估](./RELEASE-blockers-11-05-14-build.md) |
| 用户决策 | D-1 恢复微信登录且必须绑定学号（系统已有账户）才能进入系统；D-2 前端构建时注入接口地址；D-3 凭据/DB/真机仅做本地可闭环项并输出外部执行清单；D-4 提交并打 tag（不 push） |
| 出口结论 | **本地可闭环项全部完成**：P0-01 构建时注入 fail-fast 与双端构建验证通过；P0-02 前端单测 34/34、文档口径同步、工作区提交并打 tag `v1.0.0-rc1`；P0-03 恢复微信登录 + 强制绑定学号（App 与 requireLogin 双重拦截）；P0-04/P0-05/P0-07 输出外部执行清单；P0-06 检查单新增账号口令强制步骤 |

---

## 0. 阻塞项处置对照（P0-01～P0-07）

| 编号 | 阻塞项 | 本轮处置 | 状态 |
| --- | --- | --- | --- |
| P0-01 | 生产前端域名占位 | 新增 `caspUniapp/scripts/build.mjs` 构建时注入并校验 `VITE_API_BASE_URL_H5`/`VITE_API_BASE_URL_MP`（缺 env/占位/非 URL 即非 0 退出）；`.env.production` 去占位改为说明；新增 `.env.production.example`；`package.json` 双端 build 走脚本；README/检查单补注入命令 | ✅ 本地闭环；正式域名由部署侧注入 |
| P0-02 | 基线不干净/单测失败/文档不一致 | 恢复 wx 登录后 `auth.spec.ts` 10 项恢复通过并新增 1 项 `needBind` 拦截用例（**34/34**）；登录页移除调试 `code/message`；`plan.md`/`release-checklist.md`/`当前项目漏洞或缺陷.md` 口径同步（20 页、FUNC-01/03）；全部提交并打 tag `v1.0.0-rc1` | ✅ 已闭环 |
| P0-03 | 小程序登录未定稿 | 恢复并重写 `pages/wx-login/index.vue`（学号+密码绑定已有账号，无调试输出）；`App.vue` 恢复静默 `wx.login` + `needBind=true` 强制跳绑定页；`utils/auth.ts` 恢复 `wxEntry`/40330/40331/40337 并在 `requireLogin` 增加 `needBind` 拦截；`pages.json` 恢复页面注册；登录页小程序端增加「微信登录」按钮（H5 仅账号密码） | ✅ 本地闭环；真机与平台前置见外部清单 |
| P0-04 | 生产 env/COS 未注入 | 不注入真实凭据；检查单 §2 新增前端构建变量、§3 补 `CASP_WX_ENABLED` 等注入项；外部执行清单见 §3 | ⏳ 外部待执行 |
| P0-05 | 数据库发布步骤未执行 | 未连接/未写库；检查单 §3 明确 备份→已评审补丁→部署→`encrypt` 回填→校验；外部执行清单见 §3 | ⏳ 外部待执行 |
| P0-06 | 初始/演示口令 `12345678` | 检查单 §3 新增第 6 步「账号口令处置（P0-06）」：生产禁导演示数据、初始/管理账号改强口令、核验 SQL | ✅ 流程闭环；生产执行待办 |
| P0-07 | 小程序平台前置未闭环 | 产物核对 `project.config.json` appid=`wxb777aa786d0e9363` 与 `manifest.json` 一致；构建产物 `app.json` 主包 9（含 `pages/wx-login`）+ 分包 11 = 20 页；检查单 FUNC-01/08 口径更新；平台/真机项入外部清单 | ⏳ 外部待执行 |

---

## 1. 实际改动文件清单与要点

| 文件 | 改动要点 |
| --- | --- |
| [caspUniapp/src/pages/wx-login/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/wx-login/index.vue) | 重写为生产版绑定页：进入先 `wxSession()` 复核（未登录去登录页、已绑定去活动页）；表单仅 学号 + 密码，`wxBind` 成功后再次 `wxSession()` 确认 `needBind=false` 才 `store.restore()` 并 `reLaunch` 活动页；失败展示错误文案 + `handleAuthError(err, true)`；提供「使用账号密码登录」切换（清 token/store 回登录页）；移除原调试 code/message、校验会话/登出按钮与手机号占位 |
| [caspUniapp/src/App.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/App.vue) | 恢复小程序静默登录：无 token 时 `uni.login()` → `wxLogin({ code })` → 写 token/needBind/userInfo → `wxSession()` 复核；无 token 跳登录页；`needBind=true` 强制 `reLaunch('/pages/wx-login/index')`；H5 行为不变 |
| [caspUniapp/src/utils/auth.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/utils/auth.ts) | 恢复 `wxEntry` 导出与 40330（隐藏入口+toast）/40331（wx=true 跳绑定页）/40337（toast）分支；`requireLogin` 增加 `needBind` 拦截：已登录但未绑定学号时 `reLaunch` 绑定页并返回 false |
| [caspUniapp/src/pages.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages.json) | 恢复 `pages/wx-login/index` 注册（标题「微信登录」），主包 9 页 + 分包 11 页 |
| [caspUniapp/src/pages/login/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/login/index.vue) | 移除登录后调试 `code/message` 输出与 `.result`/`last`；小程序端（`#ifdef MP-WEIXIN`）新增「微信登录」按钮：`uni.login` → `wxLogin` → `needBind` 则跳绑定页、否则恢复并进入活动页 |
| [caspUniapp/tests/unit/auth.spec.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/tests/unit/auth.spec.ts) | 新增用例「微信用户未绑定学号（needBind）时强制跳绑定页并返回 false」；原 10 项随 `auth.ts` 恢复通过 |
| [caspUniapp/scripts/build.mjs](file:///d:/Code/campus-activity-service-platform/caspUniapp/scripts/build.mjs)（新增） | 生产构建入口：按目标校验 `VITE_API_BASE_URL_H5`/`VITE_API_BASE_URL_MP`（缺失/含 `<>` 占位/非 http(s) 即退出 1；非 HTTPS 警告）；临时写入 `.env.production.local` 后 `npx uni build`（小程序加 `-p mp-weixin`），结束后恢复原文件或删除 |
| [caspUniapp/.env.production](file:///d:/Code/campus-activity-service-platform/caspUniapp/.env.production) | 去掉 `https://<待定域名>/api` 占位，改为构建时注入说明，两个变量置空 |
| [caspUniapp/.env.production.example](file:///d:/Code/campus-activity-service-platform/caspUniapp/.env.production.example)（新增） | 示例域名 `https://campus.example.edu/api` 与 PowerShell/bash 注入示例 |
| [caspUniapp/package.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/package.json) | `build:h5` → `node scripts/build.mjs h5`；`build:mp-weixin` → `node scripts/build.mjs mp-weixin` |
| [README.md](file:///d:/Code/campus-activity-service-platform/README.md) | 前端章节改为生产构建注入命令；补小程序微信登录必须绑定学号及 `CASP_WX_ENABLED`/`WX_MINI_*` 说明 |
| [doc/release/release-checklist.md](file:///d:/Code/campus-activity-service-platform/doc/release/release-checklist.md) | 基线更新 v3.10.27 / 前端 20 页 / 前端单测 34/34；§1 新增小程序登录口径；§2 新增前端构建变量；§3 第 3 步补 `CASP_WX_ENABLED`/`WX_MINI_*`、第 4 步补前端注入构建、新增第 6 步账号口令处置；FUNC-01/03/08 口径更新；§7 验收命令补注入环境变量 |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/%E5%BD%93%E5%89%8D%E9%A1%B9%E7%9B%AE%E6%BC%8F%E6%B4%9E%E6%88%96%E7%BC%BA%E9%99%B7.md) | FUNC-01 更新为「小程序微信登录与学号绑定」现状/解除方式；FUNC-03 更新为构建时注入口径 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.26→**v3.10.27**、前端基线、当前阶段；§2.4 终态、§10 看板、§11 下一步、§12 变更记录 |
| 既有未提交改动（随本轮一并提交） | `pages-admin` 7 页 ID 输入改列表选择、`UserPickerPopup.vue`、`mine/index.vue` 编辑资料、`casp-theme.scss`、`plan.md` 既有 UI 轮记录等（来自 2026-12-29 前序 UI 轮次，本轮前已在工作区） |
| [doc/2026-12-29/P0-fix-11-18-17-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/P0-fix-11-18-17-plan.md) / [-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/P0-fix-11-18-17-task.md) / [-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/P0-fix-11-18-17-build.md)（新增） | 本轮三件套 |

**未改动**：后端 Java/测试、`pom.xml`、`application*.yml`、`sql/**`、`api/**`、`api/generated/**`、`stores/user.ts`、`utils/notify.ts`；未连接/写入数据库与 Redis；未执行任何 SQL/DDL；未 push。

---

## 2. 验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| 前端单测 | `cd caspUniapp; npm run test` | **3 文件 34/34 passed**（format 12 + http 11 + auth 11，含新增 needBind 拦截用例） |
| 类型检查 | `npm run type-check` | EXIT=0 |
| 构建 fail-fast（未注入） | `npm run build:h5`（无 env） | **EXIT=1**，输出 `[build:h5] 缺少构建时环境变量 VITE_API_BASE_URL_H5。示例：...` |
| H5 注入构建 | `$env:VITE_API_BASE_URL_H5="https://casp-test.example.edu/api"; npm run build:h5` | EXIT=0，`DONE Build complete.`；`dist/build/h5/assets/*.js` 命中注入域名 1 处 |
| 小程序注入构建 | `$env:VITE_API_BASE_URL_MP="https://casp-test.example.edu/api"; npm run build:mp-weixin` | EXIT=0，`DONE Build complete.`；产物 JS 命中注入域名 1 处 |
| 构建临时文件清理 | `Test-Path caspUniapp/.env.production.local` | `False`（构建后已删除/恢复） |
| 小程序页面产物 | 解析 `dist/build/mp-weixin/app.json` | 主包 **9** 页（含 `pages/wx-login/index`）+ 分包 **11** 页 = **20 页**；`pages/wx-login/` 产物存在 |
| 小程序 appid | 读取 `dist/build/mp-weixin/project.config.json` | `"appid": "wxb777aa786d0e9363"`，与 `manifest.json` `mp-weixin.appid` 一致（FUNC-09 本地核对通过） |
| 注入域名说明 | `https://casp-test.example.edu/api` 为测试用虚构域名，仅存在于被忽略的 `dist/` 产物中，未写入任何入库文件 | 确认无凭据/真实域名入库 |

---

## 3. 外部执行清单（本地不可闭环项）

### 3.1 生产前端构建（P0-01 / FUNC-03）

1. 确定正式 HTTPS 域名与 Nginx 反代（`/api` 转发到后端 8101，context-path `/api`）。
2. 注入环境变量并构建：
   ```powershell
   cd caspUniapp
   $env:VITE_API_BASE_URL_H5="https://<正式域名>/api"
   $env:VITE_API_BASE_URL_MP="https://<正式域名>/api"
   npm run build:h5
   npm run build:mp-weixin
   ```
3. 部署 `dist/build/h5` 到 H5 站点（hash 路由、根路径 `/`），做部署态回归；小程序导入 `dist/build/mp-weixin` 上传。

### 3.2 生产环境变量与凭据（P0-04 / FUNC-02/06/07/10）

按 [release-checklist.md](../release/release-checklist.md) §2 全表注入：`CASP_DB_URL/USERNAME/PASSWORD`、`REDIS_HOST/PORT/PASSWORD`、`CASP_CORS_ALLOWED_ORIGIN_PATTERNS`、`CASP_KNIFE4J_USERNAME/PASSWORD`、`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`、`CASP_COS_HOST`、`CASP_PHONE_KEY`（Base64 32 字节）、`CASP_CHECKIN_SECRET`；启用小程序时注入 `CASP_WX_ENABLED=true`、`WX_MINI_APPID`、`WX_MINI_SECRET`（`CASP_WX_STUB_ENABLED=false`）。

验收：prod 启动日志无 ERROR；`/api/v2/api-docs` 68 键且 Basic 认证 401/401/200；三类 biz 正向上传返回可访问 URL；仓库/产物凭据复扫 0。

### 3.3 生产数据库发布（P0-05）

按 [release-checklist.md](../release/release-checklist.md) §3：`mysqldump` 备份并校验 → 执行已评审补丁（`patch_20261224_user_phone_encrypt.sql`、`patch_20261224_core_align.sql`、按需 `patch_20261227_activity_status_comment.sql`，**禁止执行 `sql/create_table.sql`**）→ 部署 jar（`--spring.profiles.active=prod`）→ `--casp.phone-crypto.migration-mode=encrypt` 回填 → 校验无 `v1:` 外明文手机号。回滚按 §4。

### 3.4 账号口令处置（P0-06）

生产禁止导入 `sql/demo_data.sql` / `sql/demo_data_v2.sql`；`admin` 等初始/管理账号上线前改强口令；核验无演示/测试账号残留。

### 3.5 小程序平台与真机（P0-07 / FUNC-01/04/05/08/09）

1. 账号方确认 appid `wxb777aa786d0e9363` 归属；微信公众平台登记 request/upload/download 合法域名。
2. 发布隐私协议（`getPhoneNumber` 未启用，手机号入口保持关闭）。
3. 生产开启 `CASP_WX_ENABLED=true` 并注入 `WX_MINI_APPID`/`WX_MINI_SECRET`。
4. 真机回归：微信登录 → 未绑定用户强制进入绑定页 → 使用系统已有学号+密码绑定成功 → 进入系统；已绑定用户直接进入；导出 xlsx 后 `openDocument` 可打开。
5. 微信开发者工具逐页冒烟 20 页（主包 9 含 `pages/wx-login` + `pages-admin` 11）并留存证据。

---

## 4. 遗留与边界

- 后端本次零改动，未重跑后端 254 测试（本机 MySQL/Redis 未启动）；后端基线仍为 2026-12-27 记录。
- 微信登录真机链路依赖 `CASP_WX_ENABLED=true` 与真实 appid/secret，本地仅做静态/构建与单测验证，未做真机联调。
- 外部项（正式域名、生产凭据、生产库补丁、平台配置、真机回归）需项目方/运维执行后按检查单回填证据。
- 提交与 tag：本轮全部改动已提交至 `feature/p0-baseline` 并打 tag `v1.0.0-rc1`（未 push；提交内容见 `git show v1.0.0-rc1`）。
