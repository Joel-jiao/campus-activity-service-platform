# F2 鉴权与登录 · 门禁 G-F2 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F2**（根 plan.md v3.4 §4 F2；前端 Vite/CLI 双端 H5 + 微信小程序） |
| 主题前缀 | `F2-auth-login-09-47-04`（与 plan/build 共用） |
| 依据 | [./F2-auth-login-09-47-04-plan.md](./F2-auth-login-09-47-04-plan.md)（已评审，用户批准 D-0～D-8 默认口径） |
| 出口 | G-F2-1～G-F2-5 全部可测结论；`src/stores/user.ts` + `src/utils/auth.ts` + 3 个页面 + `pages.json`/`App.vue`/探针页入口；`type-check`/双端 build 不回退；后端零改动；DB/Redis 终态干净 |
| 编码基线 | 前端：uni-app + Vue3（Vite/CLI）· TS strict · `@dcloudio/* 3.0.0-alpha-5020720260921001` · `vue 3.4.21` · `vite 5.2.8` · npm；已就绪：`src/api/generated`（103 models）+ `src/api/modules/{user,wx}.ts` + `http.ts`（token 注入/解包/40100 清 token/`requestBinary`）+ `token.ts`（`casp_login_token`）+ `base-url.ts`；后端只读不改（Spring Boot 2.7.2 / JDK 8 / 8101） |

> **批准口径锁定**（D-0～D-8 最终结论，执行期不得悄悄改口径）：
> - **D-0** 零 DDL、零物理删除、不执行 `sql/create_table.sql`；复用 F0/F1 `fx` 夹具范式（前缀+时间戳、逻辑删除、Redis 显式 DEL、禁 FLUSHDB）；保留账号 id=1/2/4/5 与种子数据不触碰；证据落 `target/fx-http/`（`F2-` 前缀）；不停 MySQL/Redis；**不执行任何用户写接口**（`/user/register`、`/user/ban`、`/user/delete`）——登录接口 `/user/login` 本身是读接口，其「存量 MD5 口令登录成功后升级 BCrypt」属后端正常副作用（fx 账号、非保留账号），阶段末逻辑删除即可。
> - **D-1** **不引入 Pinia**：新增 `src/stores/user.ts`，Vue `reactive` 模块单例 `useUserStore`（state: profile/role/needBind/restored；actions: restore/setLogin/setNeedBind/clear）；`main.ts` 不注册插件；token 真值只在 `tokenStore`，store 只镜像 profile。
> - **D-2** 页面显式守卫：新增 `src/utils/auth.ts` 的 `requireLogin`/`requireRole`/`handleAuthError`；受保护页 `onLoad` 调用；**不用 `uni.addInterceptor` 全局拦截**；`App.vue onLaunch` 做恢复（`getLoginUser()` 成功→恢复、40100→清态）。
> - **D-3** `http.ts` **不改行为**（仅 `40100` 清 token，不加跳转）；新增 `auth.ts` 的 `handleAuthError` 分码处理：40100→跳登录/引导重新 `wx.login`、40330→提示小程序登录未开启并隐藏 wx 入口、40331→提示重新登录、40337→展示后端 message；`notify.ts` 不改。
> - **D-4** 双轨取证：① 前端全链路用 **stub 模式**（`CASP_WX_ENABLED=true` + `CASP_WX_STUB_ENABLED=true`，stub code 见 R9 build §12）在 H5 dev + 小程序模拟器验证 `login→session→bind→logout` 与全部负向（40331 重放、40337 错密、40330 关闭、40100 旧 token），作为 F2 可重复门禁证据；② 真实 code 继承 R9 T-DL16 已关闭结论，前端真实 code 补测并入 §6.3 F6（与 G-F0-4 同口径由用户裁决）；本轮不注入真实凭据、不产生口令字面值。
> - **D-5** 新增 3 页：`src/pages/login/index.vue`（账号登录，双端）、`src/pages/wx-login/index.vue`（小程序登录+绑定，`#ifdef MP-WEIXIN`）、`src/pages/mine/index.vue`（当前用户/登出/角色）；启动页保留 F0 探针页并在其上加入口按钮（不删 F0 能力）；`pages.json` 注册 3 页；不做 TabBar。
> - **D-6** `getPhoneNumber` 入口在 `wx-login` 页仅保留占位与注释，按钮 `v-if="false"` 隐藏；`wx.ts` 的 `phone()` 已就绪但 F2 不调用；真实手机号补测并入 §6.3 F6。
> - **D-7** 所有登录取证只记 `code/message/id/userRole/needBind/token 长度与存在性`；token 仅内存流转、用完显式 DEL；证据不留手机号/口令/session_key；口令经页面输入框填写（不经 shell 命令），若安全钩子拦截页面自动化输入口令则退化为「后端继承 R9 + 前端用 stub 夹具令牌验证守卫/状态」并登记 DV。
> - **D-8** 不做：F3/F4 业务页、导出落盘/上传 UI、Pinia/UI 库/测试框架、后端任何改动（含 `CASP_WX_ENABLED` 配置文件，仅启动参数注入）、真实微信凭据注入、`git commit`、重新 `gen:api`。

---

## 0. 实施顺序

```
T1 基线快照(T-F2-00)
  → T2 store + auth 工具 + App.vue 恢复(T-F2-06 基础)
  → T3 页面(login/wx-login/mine) + pages.json + 探针页入口(T-F2-05 基础)
  → T4 静态核对(T-F2-01)
  → T5 账号登录正向/负向 H5 取证(T-F2-02)
  → T6 小程序 stub 全链路双端取证(T-F2-03)
  → T7 40330 + 无 cookie + 守卫/恢复取证(T-F2-04/05/06)
  → T8 回归 type-check/双端 build/process.env/generated SHA(T-F2-07)
  → T9 清理与对账(T-F2-08)
  → T10 写 build.md + 勾选 task + 回写根 plan v3.5 + 中文汇报
```

---

## 1. 任务清单（可勾选）

### T1 基线快照（T-F2-00）

- [x] 采集到 `target/fx-http/F2-T00-baseline.txt`：`node -v`/`npm -v`、`git rev-parse HEAD`、`git status --short` 行数、8101/3306/6379 端口状态、jar 字节/时间、`caspUniapp/src` 文件清单与字节、`package.json` 脚本与依赖（确认无 pinia）、`pages.json` 内容、`src/api/generated` 文件数/总字节、DB 9 表活跃计数、`operation_log` 计数、Redis db1/db2 `DBSIZE`。
- [x] 验收：与 plan §2 一致（HEAD `3173ee8`、status 149 行、8101 未运行、Redis 存活、generated 104 文件/43,628 B、`src` 无 stores/auth 目录、`pages.json` 仅探针页）。

### T2 用户态 store + 守卫工具 + App.vue 恢复（T-F2-06 基础）

- [x] 新增 `caspUniapp/src/stores/user.ts`：按 plan §3.1 实现 `useUserStore()` 模块单例——`reactive` state `{ profile: LoginUserVO|null, role: string, needBind: boolean, restored: boolean }`；actions `restore()`（有 token 则 `getLoginUser()` 成功→填 profile/role/restored，catch→`tokenStore.clear()` + 清态）、`setLogin(u)`、`setNeedBind(v)`、`clear()`；`import type { LoginUserVO } from '@/api/generated'`，`import { getLoginUser } from '@/api/modules/user'`；不注册 Pinia、不改 `main.ts`。
- [x] 新增 `caspUniapp/src/utils/auth.ts`：按 plan §3.2 实现 `requireLogin(redirectUrl = '/pages/login/index'): boolean`（有 token 返回 true，否则 `uni.reLaunch` 到登录页返回 false）、`requireRole(role): boolean`（先 `requireLogin`，再比 `useUserStore().state.role`，不足则 `errorToast(new ApiError(40101, '无权限'))` 返回 false）、`handleAuthError(err, wx = false): void`（40100→`tokenStore.clear()`+`useUserStore().clear()`+`uni.reLaunch` 登录页；40330→`errorToast(err)` 并置 wx 入口隐藏标志；40331→`errorToast(err)`，wx 时 `uni.reLaunch` 到 wx-login；40337→`errorToast(err)`；其余交 `errorToast`）。
- [x] 修改 `caspUniapp/src/App.vue`：`<script setup lang="ts">` 的 `onLaunch` 中调用 `useUserStore().restore()`；`#ifdef MP-WEIXIN` 分支下若无 token 则调用 `uni.login()` 取 code → `wx.login({ code })` → `tokenStore.set(loginToken)` + `store.setLogin`/`setNeedBind`（不强制跳页）；整段 try-catch 不阻塞启动；**不写 `document.cookie`、不读 `JSESSIONID`**。
- [x] 验收：store 与 auth 工具导出符号齐全；`npm run type-check` 对新增文件 0 error（完整回归在 T8）；`http.ts`/`notify.ts`/`token.ts` 零改动（`git diff` 核对）。

### T3 页面 + pages.json + 探针页入口（T-F2-05 基础）

- [x] 新增 `caspUniapp/src/pages/login/index.vue`：账号+口令 `<input>`（口令 `password` 型）→ `userLogin({ userAccount, userPassword })` → `tokenStore.set(res.loginToken)` + `store.setLogin(res)` → `uni.reLaunch` 到探针页；空值校验 `throw new ApiError(40000, '请输入账号和口令')`；catch 交 `handleAuthError(err)`；保留注册入口注释说明（本轮不调 `userRegister`，D-0/D-8）。
- [x] 新增 `caspUniapp/src/pages/wx-login/index.vue`（整体 `#ifdef MP-WEIXIN`）：`uni.login()`→`code`→`wx.login({ code })`→存 token + `store.setLogin`/`setNeedBind(res.needBind)`；`needBind=true` 显示学号/口令输入 → `wx.bind({ studentNo, password })` → 成功后 `wx.session()` 校验 `needBind=false` → `store.setNeedBind(false)`；`wx.logout()` → 清 token/store → `reLaunch` 登录页；40330/40331/40337 交 `handleAuthError(err, true)`；手机号入口按钮 `v-if="false"` 占位 + 注释「隐私协议与真机 code 未就绪，补测并入 F6」；`#ifndef MP-WEIXIN` 分支显示「仅微信小程序可用」提示。
- [x] 新增 `caspUniapp/src/pages/mine/index.vue`：`onLoad` 调 `requireLogin()`；展示 `store.state.profile` 的 id/userName/userRole/studentNo；「刷新」按钮调 `getLoginUser()` 更新 store；「登出」按钮 `#ifdef H5` 调 `userLogout()`、`#ifdef MP-WEIXIN` 调 `wx.logout()` → 清 token/store → `uni.reLaunch` 登录页；catch 交 `handleAuthError`。
- [x] 修改 `caspUniapp/src/pages.json`：在 `pages` 数组追加 `pages/login/index`、`pages/wx-login/index`、`pages/mine/index` 三条（保留 `pages/index/index` 为第一项启动页）；`navigationBarTitleText` 分别为「登录」「小程序登录」「个人中心」；不改 `globalStyle`/`uniIdRouter`。
- [x] 修改 `caspUniapp/src/pages/index/index.vue`（F0 探针页）：保留原 5 按钮与全部 F0 能力；追加「登录」「小程序登录（MP）」「我的」3 个入口按钮（wx 入口用 `#ifdef MP-WEIXIN`）；顶部 token 徽标改读 `useUserStore().state.profile` 存在性（不删 `tokenStore.get()` 显示）。
- [x] 验收：`pages.json` 4 页且探针页为启动页；3 新页均用生成模型类型、`import type` 仅来自 `@/api/generated`；无页面直接 `uni.request`；type-check 0 error（完整回归在 T8）。

### T4 静态核对（T-F2-01）

- [x] 扫描 `caspUniapp/src/**`：`document.cookie`、`JSESSIONID` → 期望 0 命中（G-F2-3）；`process.env` → 0 命中；直接 `uni.request(`/`uni.uploadFile(` → 仅 `http.ts` 与 `modules/file.ts` 允许，页面/store/auth 0 命中；结果落 `target/fx-http/F2-T01-scan.txt`。
- [x] 计算 `src/api/generated/**/*.ts` 逐文件 SHA256 与聚合值 → `target/fx-http/F2-T08-generated-sha.txt`，与 F1 基线（`F1-T06-artifacts-sha.txt` 聚合 `67C72A13…E073`）比对，期望完全一致（generated 未改）。
- [x] 验收：三项扫描 0 命中；generated SHA 与 F1 一致；核对 `http.ts`/`notify.ts`/`token.ts`/`base-url.ts` 的 `git diff` 为空。

### T5 账号登录正向/负向 H5 取证（T-F2-02）

- [x] 夹具：SQL `INSERT INTO user (userAccount, userPassword, userRole) VALUES ('fx<时间戳>', '<md5(yupi+明文)>', 'user')`（32 位 hex 存量 MD5 密文，后端 `UserServiceImpl.matchesLoginPassword` L138-164 校验通过后升级 BCrypt，属正常登录副作用；明文口令仅内存、不落盘、不入证据）；SELECT 取 fxId 记入本任务临时变量；如安全钩子拦截页面自动化输入口令，登记 DV 并退化（见 D-7）。
- [x] 启动默认 jar（`$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`），记录 PID/日志 `F2-T05-app-default.log`，等待 `Started`，确认 8101 LISTENING。
- [x] H5 dev server（`npm run dev:h5`）浏览器自动化：打开登录页 → 输入 fx 账号 + 正确口令 → 点击登录 → 记录页面快照（code/message/id/userRole/token 存在性）；点击「我的」→ `getLoginUser()` 刷新 → 快照；再回登录页输入错误口令 → 快照（后端 message、不清已登录态）。
- [x] 验收：正向 `code=0`、token 有、当前用户 id=fxId；负向展示后端 message 且 token 仍在；证据 `target/fx-http/F2-T04-login-h5.txt` 无口令/token 字面值；口令升级 UPDATE 仅影响 fx 账号（非保留账号）。〔受控偏离 DV-F2-02：首轮用无 studentNo 的 fx 账号 bind 后 needBind 仍 true，改用带 studentNo 的 fx 学生夹具（id=2075）复验通过；密文日志已脱敏 DV-F2-04〕

### T6 小程序 stub 全链路双端取证（T-F2-03）

- [x] 停默认 jar，启动 stub jar（`CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true`），日志 `F2-T05-app-stub.log`，确认 8101 LISTENING；stub code 格式见 R9 build §12（`stub|<openid>||n1`、`stub-phone|<手机号>|n1`）。
- [x] H5 dev 浏览器自动化 + 微信开发者工具模拟器双端各跑一遍：`uni.login()`→`wx.login`→`session`→`bind`（学号/口令用 fx 夹具账号）→`session` 校验 `needBind=false`→`logout` 后旧 token `40100`；重放同一 code→`40331`；错密 bind→`40337`；每步记录端类型（h5|mp-weixin）、code/message/needBind/token 存在性。〔受控偏离 DV-F2-03：全链路 8 步由 HTTP 契约层（`F2-T05-wx-h5.txt`）全绿取证；MP 模拟器因 stub code 格式 + `<script setup>` 读数限制未走通端到端成功路径，仅页面渲染截图取证；真实 code 前端补测顺延 F6。见 build §0/§9〕
- [x] 验收：双端各步结论与 R9 T-DL09 一致；证据 `target/fx-http/F2-T05-wx-h5.txt`、`F2-T05-wx-mp.txt` 无口令/token/手机号字面值；真实 code 项标注「继承 R9 T-DL16 + 顺延 F6」（build §0/§9 体现）。

### T7 40330 + 无 cookie + 守卫/恢复取证（T-F2-04/05/06）

- [x] 停 stub jar，启动默认 jar（`CASP_WX_ENABLED=false`），小程序模拟器访问 wx-login 页点登录 → 快照 `F2-T05-wx-disabled.txt`：提示「小程序登录未开启」、wx 入口隐藏（`40330`）。
- [x] 无 cookie 核验：源码扫描 `document.cookie`/`JSESSIONID` 0 命中已由 T4 覆盖；在 `F2-T06-no-cookie.txt` 汇总「仅 `X-Login-Token` 请求头可用、双端运行态快照」与扫描结论。
- [x] 守卫/恢复核验：未登录访问 mine → `reLaunch` 登录页；登录后 `App.onLaunch` 恢复 profile（页面快照展示 id/userRole）；手动清 token 后访问 mine → 跳登录；`40100` 后 store 清态；证据 `F2-T07-guard.txt`。
- [x] 验收：40330 提示与入口隐藏正确；无 cookie 0 命中；守卫跳转与 store 状态一致；`http.ts` 40100 行为未改（`git diff` 空）。

### T8 回归（T-F2-07）

- [x] `npm run type-check` → `target/fx-http/F2-T08-type-check.log`（0 error）。
- [x] `npm run build:h5` → `F2-T08-build-h5.log`；`npm run build:mp-weixin` → `F2-T08-build-mp.log`（均 EXIT=0，记录产物文件数/字节）。
- [x] `process.env` 扫描（`caspUniapp/**` 排除 node_modules/dist/unpackage）→ `F2-T08-scan.txt`（0 命中）；把 T4 的 `document.cookie`/`JSESSIONID`/越界 `uni.request` 结论并入同文件。
- [x] F0 探针页能力核对：双端 build 产物含探针页 4 按钮（分类/登录/小程序登录/我的），F0 匿名端点 `code=0` 能力不回退（如改动探针页需复验）。
- [x] 验收：全部 0 error / EXIT=0 / 0 命中；generated SHA 与 F1 一致（T4）。

### T9 清理与对账（T-F2-08）

- [x] 停自建 jar（默认/stub 各自停掉）→ `netstat` 确认 8101 无 LISTENING；确认 3306/6379 存活 → `target/fx-http/F2-T11-env-final.txt`。
- [x] fx 账号清理：先 SELECT 计数 → `UPDATE user SET deleteTime=NOW() WHERE id=<fxId> AND userAccount LIKE 'fx%' AND deleteTime IS NULL` → 记录影响行数 → 活跃残留扫描 0；Redis 显式 `DEL casp:auth:token:{token}` 与 `casp:wx:sess:idx:{id}`（禁 FLUSHDB），记录 db2 `DBSIZE` 前后值 → `F2-T11-cleanup.txt`。
- [x] 对账：活跃计数回到基线（`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426`）；`operation_log` 只增（记录入口值与终态值）→ `F2-T11-reconcile.txt`。
- [x] 凭据复扫：`target/fx-http/**` 与 `caspUniapp/**`（排除 node_modules）口令字面值与非空 `loginToken`/token 0 命中 → `F2-T11-cred-scan.txt`；删除任何临时凭据文件。
- [x] 验收：8101 FREE；fx 残留 0；基线一致；凭据 0 命中；`target/r9-http` 未受影响；未 commit。

### T10 收尾文档

- [x] 写同前缀 `./F2-auth-login-09-47-04-build.md`（§0 结论速览 G-F2-1～5 · §1 交付物 · §2 构建与取证 · §3 取证环境与夹具 · §4 T-F2-00～08 结果 · §5 独立验算 · §6 覆盖/守卫/状态对账 · §7 清理记录 · §8 合规检索 · §9 偏差 DV-F2-NN 与未达成边界（含真实 code 顺延 F6 的如实标注）· §10 对 F3 交接 · §11 证据索引）。
- [x] 勾选本文件全部复选框（受控偏离在原行追加标注，不删改原条目）。
- [x] 回写《前端开发文档》§4 登录流程小节（补前端实现口径：`auth.ts` 分码处理、store 恢复、守卫、手机号入口隐藏）与 §10.9 纪律（如必要）；回写根 `plan.md` 至 **v3.5**：表头（版本/日期/前端基线/当前阶段/关联文档）、§2.3（鉴权/状态行）、§4 F2 状态注记、§10 看板（F2 状态）、§11 下一步（F3 入口）、§12 变更记录（新增 v3.5 行）。
- [x] 中文汇报（三件套 `computer://` 链接 + G-F2 门禁结论 + DV/TD + 数据与环境终态 + F3 入口）。
