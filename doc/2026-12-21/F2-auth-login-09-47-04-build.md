# F2 鉴权与登录 · 门禁 G-F2 · 实施报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F2**（根 plan.md v3.4 §4 F2；前端 Vite/CLI 双端 H5 + 微信小程序） |
| 主题前缀 | `F2-auth-login-09-47-04`（plan / task / build 共用） |
| 依据 | [plan](./F2-auth-login-09-47-04-plan.md) · [task](./F2-auth-login-09-47-04-task.md)（D-0～D-8 批准口径锁定） |
| 执行时间 | 2026-12-21 09:47–10:49（T1 基线 → T10 收尾） |
| 出口 | G-F2-1/3/4/5 达成；G-F2-2 **条件达成**（stub 契约层全绿 + MP 模拟器页面渲染，**真实 code 前端补测顺延 F6**）；后端零改动；DB/Redis 终态干净；未 commit |

---

## 0. 结论速览

| 门禁 | 判据 | 结论 | 关键证据 |
| --- | --- | --- | --- |
| **G-F2-1** | 账号登录正向 + 错误密码负向 | ✅ PASS | `F2-T04-login-h5.txt`（H5 浏览器：正向 code=0/token 32 位/getLoginUser id=2071；负向 code=40000 停留登录页） |
| **G-F2-2** | 小程序全链路（stub）+ 40330 | ⚠️ 条件达成 | `F2-T05-wx-h5.txt`（HTTP 契约层 8 步全绿：login/replay 40331/session/bind 40337+成功/needBind=false/logout/40100）；`F2-T05-wx-mp.txt`（MP 模拟器页面渲染 + 按钮绑定，端到端成功路径受 stub code 格式限制未走通，DV-F2-03）；真实 code 继承 R9 T-DL16 + 顺延 F6 |
| **G-F2-3** | 小程序登录态不依赖 cookie/session | ✅ PASS | `F2-T06-no-cookie.txt`（源码 0 命中 + 双端仅 token 运行态） |
| **G-F2-4** | 登录态恢复与守卫 | ✅ PASS | `F2-T07-guard.txt`（onLaunch 恢复 profile、requireLogin 正/负向、40100 清态） |
| **G-F2-5** | 回归：type-check 0 error、双端 build、零 process.env、generated 未改、F0 能力不回退 | ✅ PASS | `F2-T08-type-check.log`、`F2-T08-build-h5.log`、`F2-T08-build-mp.log`、`F2-T08-scan.txt`、`F2-T08-generated-sha.txt` |

**总评：G-F2 五条门禁中 4 条 PASS、1 条条件达成（G-F2-2）**。条件项不影响进入 F3——小程序全链路契约层已全绿、真实 code 后端层 R9 已验证并关闭 TD-21，前端真实 code 补测并入 §6.3 F6（与 G-F0-4 同口径）。遗留偏差见 §9。

---

## 1. 交付物

| 交付物 | 路径 | 说明 |
| --- | --- | --- |
| 用户态 store | `src/stores/user.ts` | Vue `reactive` 模块单例 `useUserStore`（profile/role/needBind/restored + restore/setLogin/setNeedBind/clear）；不引入 Pinia |
| 守卫与错误码工具 | `src/utils/auth.ts` | `requireLogin`/`requireRole`/`handleAuthError` + `wxEntry.visible`；40100/40330/40331/40337 分码处理 |
| App 生命周期 | `src/App.vue`（改） | onLaunch 恢复登录态；MP 分支无 token 时静默 `uni.login`→`wx.login`；不读写 cookie/session |
| 登录页 | `src/pages/login/index.vue`（新） | 账号+口令登录，token 注入 + store 写入 + reLaunch |
| 小程序登录页 | `src/pages/wx-login/index.vue`（新） | `#ifdef MP-WEIXIN` 全链路页；手机号入口 `v-if=false` 隐藏；H5 分支提示不可用 |
| 个人中心页 | `src/pages/mine/index.vue`（新） | 展示 profile，刷新/登出，`requireLogin()` 守卫 |
| 路由注册 | `src/pages.json`（改） | 追加 3 页，探针页保持启动页 |
| 探针页入口 | `src/pages/index/index.vue`（改） | 追加「登录页/小程序登录页/我的」入口，token 徽标读 store；F0 5 按钮保留 |
| 证据 | `target/fx-http/F2-*` | 24 个文件（基线/扫描/登录/小程序/守卫/回归/清理） |

**未改文件**：`http.ts`、`notify.ts`、`token.ts`、`base-url.ts`、`types.ts`、`src/api/generated/**`（逐文件 SHA256 与 F1 全等）、`main.ts`、`package.json`、后端任何文件。

---

## 2. 构建与运行态取证

| 命令 | 结果 | 证据 |
| --- | --- | --- |
| `npm run type-check` | EXIT=0，0 error | `F2-T08-type-check.log` |
| `npm run build:h5` | EXIT=0，16 文件 / 213,395 B（含「登录页/我的」入口） | `F2-T08-build-h5.log` |
| `npm run build:mp-weixin` | EXIT=0，31 文件 / 88,984 B（4 页：index/login/mine/wx-login） | `F2-T08-build-mp.log` |
| `npm run dev:h5` | http://localhost:5173，浏览器自动化取 H5 页证据 | `F2-T05-h5-dev.log` |
| 默认 jar（wx 关闭） | Started，8101 LISTENING，验账号登录 + 40330 | `F2-T05-app-default.log` |
| stub jar（enabled+stub） | Started，验 wx 全链路 | `F2-T05-app-stub.log` |
| `npm run dev:mp-weixin` | dist/dev/mp-weixin（localhost baseURL），DevTools 模拟器 | `F2-T05-mp-dev.log` |

静态核对：

- `document.cookie`/`JSESSIONID`/`process.env`/越界 `uni.request` 全部 0 命中（`F2-T01-scan.txt`、`F2-T08-scan.txt`）。
- generated 104 文件逐文件 SHA256 与 F1 基线全等（差异 0，`F2-T08-generated-sha.txt`）。

---

## 3. 取证环境与夹具

- **后端**：现有 jar `target/springboot-init-0.0.1-SNAPSHOT.jar`（136,032,159 B），JDK Corretto 8u514，dev profile，端口 8101；未重新打包、未 `mvn clean`、未启 COS、后端零改动。启动参数注入 `CASP_WX_ENABLED=true`/`CASP_WX_STUB_ENABLED=true`（stub 阶段），不改配置文件。
- **前端工具链**：Node v24.23.0 / npm 11.21.3；H5 dev server + IDE 内置浏览器（CDP 驱动）；微信开发者工具（cli.bat auto --auto-port 9420）+ miniprogram-automator（临时安装于 `target/fx-http/.f2work`，收尾已删）。
- **夹具**：
  - 登录夹具：fx 账号 id=2071（`fx12211028`，SQL INSERT 存量 MD5 密文，登录成功后后端自动升级 BCrypt）。
  - 绑定夹具：fx 学生 id=2075（`fxstu12211036`，带 studentNo，使 bind 成功后 needBind=false）。
  - wx 占位用户：id=2072/2073（stub login 自动创建）。
  - 口令/token 仅内存流转，证据只记 code/message/id/needBind/token 存在性与长度。
- **appid 口径**：MP 模拟器自动化时，临时把 gitignored 构建产物 `dist/{build,dev}/mp-weixin/project.config.json` 的 `touristappid` 改为 `wx2a05810a17a69f38`（取自 `project.config.json`，非 appid 结论；D-7 待账号方确认不变）。

---

## 4. T-F2-00～08 结果

| 任务 | 结果 | 证据 |
| --- | --- | --- |
| T-F2-00 基线 | ✅ node/npm/git/端口/jar/src/DB/Redis 快照；采集瞬间 Redis 曾退出，已后台重启并记修正注记 | `F2-T00-baseline.txt` |
| T-F2-01 静态核对 | ✅ cookie/session/env/越界请求 0 命中；generated SHA 与 F1 全等 | `F2-T01-scan.txt`、`F2-T08-generated-sha.txt` |
| T-F2-02 账号登录 | ✅ 正向 code=0 + token 32 位 + getLoginUser；负向 code=40000 | `F2-T04-login-h5.txt` |
| T-F2-03 小程序全链路 | ✅（契约层）8 步全绿；⚠️ MP 模拟器端到端受 stub code 格式限制 | `F2-T05-wx-h5.txt`、`F2-T05-wx-mp.txt` |
| T-F2-04 40330 | ✅ 关闭时提示「小程序登录未开启」、wx 入口隐藏 | `F2-T04-login-h5.txt`、`F2-T05-wx-h5.txt` |
| T-F2-05 无 cookie | ✅ 源码 + 运行态双证 | `F2-T06-no-cookie.txt` |
| T-F2-06 守卫/恢复 | ✅ 正/负向 + 40100 清态 | `F2-T07-guard.txt` |
| T-F2-07 回归 | ✅ type-check 0 error；双端 build EXIT=0；process.env 0 命中 | `F2-T08-*.log`、`F2-T08-scan.txt` |
| T-F2-08 清理对账 | ✅ 8101/5173/9420 FREE；DB 基线一致；凭据 0；未 commit | `F2-T11-*.txt` |

---

## 5. 独立验算

- **generated 未改独立复算**：逐文件重算 104 个 `.ts` 的 SHA256，与 F1 `F1-T06-artifacts-sha.txt` 逐条比对，差异 0（`F2-T08-generated-sha.txt`）。
- **needBind 语义独立核验**：后端 `WxMiniAuthServiceImpl` L239/L400 以 `isBlank(studentNo)` 定 needBind；首轮用无 studentNo 的 fx 账号 bind 后 needBind 仍 true（符合源码语义，非缺陷 DV-F2-02），改用带 studentNo 的 fx 学生夹具后 needBind=false 复验通过。
- **stub code 格式独立核验**：`WxMiniManager.stubCode2Session` L93-95 要求 `stub|openid|unionId|nonce` 四段；模拟器 `uni.login()` 返回真实格式 code，被 stub 拒绝（40331）——解释 MP 模拟器端到端受限的根因（DV-F2-03）。
- **DB 对账独立复核**：清理后活跃非保留账号 0、保留账号 id=1/2/4/5 deleteTime 均 NULL；9 表活跃计数回到基线（`F2-T11-cleanup.txt`、`F2-T11-reconcile.txt`）。

---

## 6. 覆盖/守卫/状态对账

| 维度 | 期望 | 实测 | 结论 |
| --- | --- | --- | --- |
| 账号登录 | 正向 code=0 + 负向错误码 | 正向 0 / 负向 40000 | ✅ |
| wx 全链路（stub 契约） | login/replay/session/bind/needBind/logout/40100 | 8 步全绿 | ✅ |
| 40330 | 关闭时正确提示 + 入口隐藏 | code=40330 + H5 分支提示 | ✅ |
| 无 cookie | 双端零 cookie/session | 源码 0 + 运行态 token-only | ✅ |
| 守卫 | 恢复 + 正反跳转 + 40100 | 全绿 | ✅ |
| 页面数 | 探针 + 3 新页 | mp 产物 4 页 | ✅ |
| 双端 build | 0 error | type-check 0 + build EXIT=0 | ✅ |

---

## 7. 清理记录

- **进程**：默认 jar、stub jar（TaskStop）、H5 dev server、MP dev watch 全部停止；微信开发者工具 auto 进程（PID 29752）已 taskkill；8101/5173/9420 全 FREE，无 java 进程（`F2-T11-env-final.txt`）。
- **DB 夹具**：4 个账号（2071/2072/2073/2075）带主键+前缀条件逻辑删除（fx 用 `LIKE 'fx%'`，wx 占位用 `LIKE 'wx_%'`），活跃残留 0，物理行保留 deleteTime 已置；保留账号 id=1/2/4/5 未触碰（`F2-T11-cleanup.txt`）。
- **Redis**：19 个 `casp:wx:*` stub 会话/重放 key 显式 DEL（禁 FLUSHDB），db1/db2 DBSIZE=0、casp 残留 0。
- **DB 对账**：活跃计数回到基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）；`operation_log` 只增 449→452。
- **凭据**：临时目录 `.f2work`（含 automator 与口令字面值脚本）已 rm；app 日志中的 MD5/BCrypt 密文已 sed 脱敏为 `<REDACTED-*>`；口令字面值/非空 token 0 命中（`F2-T11-cred-scan.txt`）。
- **构建产物 appid**：临时改动的 `dist/{build,dev}/mp-weixin/project.config.json` 为 gitignored 构建产物，不影响源码；下次 build 会由 manifest 重新生成。
- **未 commit**：HEAD 保持 3173ee8，git status 149 行。

---

## 8. 合规检索

| 检索项 | 范围 | 结果 |
| --- | --- | --- |
| `document.cookie` / `JSESSIONID` | `caspUniapp/src/**` | 0 命中（`F2-T01-scan.txt`） |
| `process.env` | `caspUniapp/**`（排除 node_modules/dist/unpackage） | 0 命中（`F2-T08-scan.txt`） |
| 越界 `uni.request` | `src/**` | 0（仅 `http.ts` 2 处 + `modules/file.ts` 1 处） |
| generated 未改 | `src/api/generated/**` | 逐文件 SHA256 与 F1 全等，差异 0 |
| 口令/token 字面值 | `target/fx-http/**` + `caspUniapp/**` | 0（密文已脱敏、临时凭据目录已删） |
| DDL / 物理删除 | 全流程 | 未执行；仅逻辑删除 + 显式 DEL |
| 保留账号 id=1/2/4/5 | `user` 表 | deleteTime 均 NULL，未修改 |
| 后端改动 | `src/main/**`、`pom.xml`、`application*.yml` | 零改动（仅启动参数注入） |

---

## 9. 偏差与未达成边界

| 编号 | 现象 | 根因 | 处理 / 回归 | 影响 |
| --- | --- | --- | --- | --- |
| **DV-F2-01** | 基线采集瞬间 Redis 6379 退出（沙箱后台进程不持久），DBSIZE 读取失败 | 与 F1 DV-F1-01 同类：沙箱下后台进程不持久 | 以 `redis-server --save "" --appendonly no` 后台任务重启，PING=PONG/db=0；全程不再停止；基线文件追加修正注记 | 低；测试环境瞬时，未改配置 |
| **DV-F2-02** | 首轮用无 studentNo 的 fx 账号 bind 后 session 仍 `needBind=true`，与门禁「绑定成功 needBind=false」不符 | 后端 `needBind = isBlank(studentNo)`（源码语义），fx 账号 studentNo 为空 | 改用带 studentNo 的 fx 学生夹具（id=2075）复验，`needBind=false` 通过 | 无；夹具设计修正，非应用缺陷 |
| **DV-F2-03** | MP 模拟器点击「微信登录」后页面未走通「绑定成功 needBind=false」端到端 | ① stub 后端要求 code 格式 `stub\|openid\|\|nonce`，模拟器 `uni.login()` 返回真实格式 code 被拒 40331；② `<script setup>` 响应式变量未暴露到 `page.data()`（返回 `{}`），无法读数 | 以 HTTP 契约层全链路（`F2-T05-wx-h5.txt`）+ MP 页面渲染截图（`F2-T05-mp-sim-*.png`）+ H5 页面逻辑（`F2-T04`）共同承担证明；真实 code 前端补测顺延 §6.3 F6 | 中；G-F2-2 因此标条件达成；不影响进入 F3 |
| **DV-F2-04** | app 日志出现存量 MD5/BCrypt 密文（MyBatis SQL 参数日志） | 后端登录时 MD5→BCrypt 升级与 bind 的 UPDATE 参数被 MyBatis 打印 | sed 替换为 `<REDACTED-MD5>`/`<REDACTED-BCRYPT>`，复扫 0 命中 | 低；证据已脱敏 |

**未达成边界**：

- 小程序真实 code 的前端端到端补测：继承 R9 T-DL16（后端层真实联调已关闭 TD-21），前端层顺延 §6.3 F6（需账号方提供真机 code + 隐私协议）。
- `getPhoneNumber` 正向：D-6 隐藏入口，补测并入 F6（R9 TD-21 残余边界）。
- 管理端入口隐藏（`requireRole('admin')`）：F2 未提供管理端页面，属 F4 范围，本轮只提供工具不取证业务入口。

---

## 10. 对 F3（学生端核心业务）的交接

1. **可直接复用**：`src/stores/user.ts`（用户态镜像）、`src/utils/auth.ts`（`requireLogin`/`requireRole`/`handleAuthError`）、`src/pages/mine/index.vue`（个人中心）、login/wx-login 页；F3 页面 `onLoad` 调 `requireLogin()` 即可。
2. **鉴权口径**：双端统一 `X-Login-Token`；`40100` 清 token 跳登录（http.ts 已清、auth.ts 跳）；`40101` 用 `requireRole('admin')` 隐藏入口（F4）；token 真值只在 `tokenStore`，store 只镜像 profile。
3. **页面清单**：F2 新增 3 页 + 探针页入口；F3 接活动/报名/签到/评价/学分/通知页，建议 F3 起引入 TabBar（届时再决策）。
4. **F2 遗留待办**：真实 code 前端补测 + 手机号 `getPhoneNumber` 正向（并入 §6.3 F6）、小程序真机 `.env` 验证（F6）、appid 三处不一致确认（D-7）、Pinia 升级评估（页面规模扩大后）、MP 自动化读数受限（`<script setup>` 暴露或改用截图比对，F5 联调时优化）。
5. **可复用资产**：`target/fx-http/F2-*` 证据规范、`auth.ts` 分码处理范式、stub code 格式与 fx 学生夹具方案（`like 'fx%'`/`like 'wx_%'` 逻辑清理）。

---

## 11. 证据索引

| 类别 | 文件（`target/fx-http/`） |
| --- | --- |
| 基线/静态 | `F2-T00-baseline.txt`、`F2-T01-scan.txt`、`F2-T08-scan.txt`、`F2-T08-generated-sha.txt` |
| 登录/守卫 | `F2-T04-login-h5.txt`、`F2-T07-guard.txt`、`F2-T06-no-cookie.txt` |
| 小程序 | `F2-T05-wx-h5.txt`、`F2-T05-wx-mp.txt`、`F2-T05-mp-sim-*.png`（4 张） |
| 运行日志 | `F2-T05-app-default.log`、`F2-T05-app-stub.log`、`F2-T05-h5-dev.log`、`F2-T05-mp-dev.log`（密文已脱敏） |
| 回归 | `F2-T08-type-check.log`、`F2-T08-build-h5.log`、`F2-T08-build-mp.log` |
| 清理/对账 | `F2-T11-cleanup.txt`、`F2-T11-reconcile.txt`、`F2-T11-env-final.txt`、`F2-T11-cred-scan.txt` |

> 收尾注记：本 build 全程未改后端、未 commit、未停 MySQL/Redis；G-F2 条件达成（G-F2-2 顺延 F6），可进入 F3。
