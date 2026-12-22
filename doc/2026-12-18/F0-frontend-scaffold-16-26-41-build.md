# F0 前端工程化与联调基线 · 门禁 G-F0 · 构建与取证报告（build）

> 前缀 `F0-frontend-scaffold-16-26-41`（与 [plan](./F0-frontend-scaffold-16-26-41-plan.md) / [task](./F0-frontend-scaffold-16-26-41-task.md) 共用）；执行时间 2026-12-21 08:30–08:46；结论：**G-F0-1/2/3/5/6 达成，G-F0-4 按 D-6 口径「模拟器达成、真机待补」**；前端 Vite/CLI 双端可编译运行；后端 67 api-docs 键零改动；DB 回到入口基线（`operation_log` 只增 441→447）；Redis db2=0；8101 已释放；凭据临时目录已删除并复扫 0 命中。

---

## 0. 结论速览（门禁对照）

| 门禁 | 判据摘要 | 结果 | 关键证据链接 |
| --- | --- | --- | --- |
| **G-F0-1** | 双端均可编译运行（`build:h5` + `build:mp-weixin` 成功、H5 dev 可访问、小程序产物可加载） | **PASS** | [F0-T03-build-h5.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T03-build-h5.log)（EXIT=0）、[F0-T04-build-mp-weixin.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T04-build-mp-weixin.log)（EXIT=0）、[F0-T03-T04-artifacts.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T03-T04-artifacts.txt)（H5 7 文件 173,896 B / MP 15 文件 78,218 B）、[F0-T06-h5-dev.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T06-h5-dev.log)（localhost:5173）、[F0-T09-mp-sim.png](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-sim.png) |
| **G-F0-2** | 匿名端点 `GET /api/activityCategory/list` → `code=0`（后端 curl + 前端双端运行态） | **PASS** | [F0-T05-category-curl.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T05-category-curl.json)（code=0，5 条）、[F0-T06-T08-h5-runtime.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T06-T08-h5-runtime.txt)（H5：code 0 / 数组(5)）、[F0-T09-mp-auto-result.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-auto-result.txt)（MP：`d:"0", e:"ok", f:"数组(5)"`）+ 截图 |
| **G-F0-3** | token 注入与 `40100` 处理可用（curl 侧 + H5 探针页侧） | **PASS** | [F0-T07-curl-get-login.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T07-curl-get-login.json)（带 token code=0）、[F0-T08-curl-no-token.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T08-curl-no-token.json)（40100）、[F0-T08-curl-after-logout.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T08-curl-after-logout.json)（40100）、[F0-T07-login-summary.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T07-login-summary.txt)（Redis EXISTS=1 / TTL=604800 → 登出后 0）、[F0-T06-T08-h5-runtime.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T06-T08-h5-runtime.txt)（登录 token 有 → 当前用户 code 0 → 登出 token 无 → 当前用户 40100 token 无） |
| **G-F0-4** | `.env` 注入在小程序侧生效 | **PARTIAL（模拟器达成、真机待补）** | [F0-T09-env-probe.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-env-probe.txt)（二维键探针：H5 仅取 H5 键、MP 仅取 MP 键）、[F0-T09-mp-auto-result.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-auto-result.txt)（`a:"MP-WEIXIN", b:"http://localhost:8101/api"`）、[F0-T09-mp-sim.png](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-sim.png)（模拟器截图）。真机未验证，见 §9.3 |
| **G-F0-5** | 工程内无 `process.env` 引用 | **PASS** | [F0-T10-process-env-scan.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T10-process-env-scan.txt)（`process.env` 0 命中、`import.meta.env[` 动态键 0 命中；范围排除 `node_modules/`、`dist/`、`unpackage/`） |
| **G-F0-6** | 类型检查 0 error + 数据/环境终态干净 | **PASS** | [F0-T02-type-check.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T02-type-check.log)（EXIT=0）、[F0-T02-type-check-files.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T02-type-check-files.txt)（含 `index.vue`）、[F0-T11-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T11-cleanup.txt)、[F0-T11-reconcile.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T11-reconcile.txt)、[F0-T12-env-final.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T12-env-final.txt)、[F0-T12-cred-scan.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T12-cred-scan.txt) |

> 按 plan §1.2：G-F0-4 仅模拟器达成，是否放行 F1 由用户裁决（其余门禁已全部通过，不阻塞 F1 工程准备）。

---

## 1. 交付物清单

### 1.1 新增文件（`caspUniapp/`）

| 路径 | 职责 | 字节 |
| --- | --- | --- |
| `package.json` | 依赖矩阵（精确锁定）+ 双端脚本 + `type-check` | — |
| `package-lock.json` | npm 锁定文件（551 packages 安装后生成） | — |
| `tsconfig.json` | TS strict + `@dcloudio/types` + `vite/client` + `@/*` 别名 | — |
| `vite.config.ts` | `plugins: [uni()]` | — |
| `.env.development` | 二维 baseURL（dev：两端 `http://localhost:8101/api`） | — |
| `.env.production` | 二维 baseURL（prod 占位 `https://<待定域名>/api`） | — |
| `src/main.ts` | Vue3 `createSSRApp` 入口（仅 Vue3 分支） | 152 |
| `src/env.d.ts` | vite/client + @dcloudio/types + `ImportMetaEnv` 两个 `VITE_*` 键 + `*.vue` 模块声明 | 549 |
| `src/api/types.ts` | `BaseResponse<T>` / `PageResult<T>` / `ApiError`（手写最小集，F1 由生成物替换） | 609 |
| `src/api/token.ts` | `tokenStore`（`casp_login_token`，uni storage，不依赖 Cookie/Session） | 433 |
| `src/api/base-url.ts` | 条件编译二维 baseURL（静态引用 `import.meta.env` 固定键） | 477 |
| `src/api/http.ts` | `request/get/post`：拼 BASE_URL、注入 `X-Login-Token`、`code===0` 解包、40100 清 token、`ApiError` | 2,162 |
| `src/utils/notify.ts` | `errorToast`（取 `ApiError.message`）/ `successToast` | 363 |
| `src/pages/index/index.vue` | 联调探针页（端类型/BASE_URL/token/最近响应 + 5 个操作按钮） | 5,230 |
| `src/App.vue` / `src/pages.json` / `src/manifest.json` / `src/uni.scss` / `src/static/logo.png` | 由根目录迁移，内容未改（appid 保持空，D-7） | 254 / 413 / 2,663 / 2,217 / 4,023 |

### 1.2 修改文件

| 路径 | 改动 | 是否在 plan 授权范围 |
| --- | --- | --- |
| `caspUniapp/index.html` | `/main.js` → `/src/main.ts` | 是（plan §3.1） |
| `caspUniapp/.gitignore` | 追加 `node_modules/`、`dist/`、`.env*.local` | 是（D-2） |

### 1.3 删除 / 迁移（git 视角）

- 根目录旧文件已迁入 `src/`（git 显示为 `D` + 未跟踪 `src/`）：`main.js`、`App.vue`、`pages.json`、`manifest.json`、`uni.scss`、`pages/index/index.vue`、`static/logo.png`。
- 删除 `uni.promisify.adaptor.js`（仅 Vue2 分支引用，D-2）。
- `caspUniapp/unpackage/` **未触碰**（历史产物原样保留）。
- `caspUniapp/project.config.json`、`project.private.config.json` 未改动（保持未跟踪）。
- 未触碰后端任何文件（`src/`、`pom.xml`、`sql/`、`application*.yml` 零改动）；未 `git commit`。

### 1.4 证据文件概览

`target/fx-http/` 共 **31** 个文件（见 §11）；`target/fx-http/.work/` 临时目录（3,466 文件，含凭据与 `miniprogram-automator`）已整目录删除。

---

## 2. 构建与自动化测试

- 环境：Windows · Node `v24.23.0`（Volta shim）· npm `11.21.3` · registry `https://registry.npmjs.org/` · 无降级（未用 `volta run --node 20`）。
- 安装：`npm install --no-fund --no-audit` → **EXIT=0**，`added 551 packages in 1m`；`package-lock.json` 生成；顶层包 297 个（`node_modules` 目录数）。
  - 依赖核对（[F0-T01-dep-check.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T01-dep-check.txt)）：`@dcloudio/uni-app|uni-components|uni-h5|uni-mp-weixin|vite-plugin-uni|uni-cli-shared|uni-shared` 全部 `3.0.0-alpha-5020720260921001`；`vue 3.4.21`、`vite 5.2.8`、`typescript 5.4.5`、`vue-tsc 2.0.29`、`sass 1.77.8`、`vue-i18n 9.1.9`、`@dcloudio/types 3.4.31`（`^3.4.8` 范围内）。
  - 告警：npm 11 `install-scripts` 提示 `esbuild@0.20.2` / `core-js` postinstall 未自动执行；但 `@esbuild/win32-x64/esbuild.exe` 与 `@rollup/rollup-win32-x64-msvc` 平台包已存在，编译正常（DV-F0-02）。
- 类型检查：`npx vue-tsc --noEmit` → **EXIT=0**（[F0-T02-type-check.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T02-type-check.log)）；`--listFiles` 确认纳入 `src/main.ts`、`src/api/*.ts`、`src/utils/notify.ts`、`src/App.vue`、`src/pages/index/index.vue`（[F0-T02-type-check-files.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T02-type-check-files.txt)）。
- H5 构建：`npm run build:h5` → **EXIT=0**，`编译器版本：5.27（vue3）`，`DONE Build complete.`；产物 `dist/build/h5` **7 文件 / 173,896 B**。
- 小程序构建：`npm run build:mp-weixin` → **EXIT=0**，`DONE Build complete.`；产物 `dist/build/mp-weixin` **15 文件 / 78,218 B**（含 `app.js`/`app.json`/`project.config.json`/`api/base-url.js`/`pages/index/index.*`）。
- 产物清单：[F0-T03-T04-artifacts.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T03-T04-artifacts.txt)。生产产物 base-url 注入值：`https://<待定域名>/api`（`.env.production` 占位，H5 bundle 与 MP `api/base-url.js` 均已替换）。
- 未执行 `mvn clean` / 未重新打包后端；`target/r9-http/` 等历史证据未受影响。

---

## 3. 取证环境与夹具

- 后端：现有 jar `target/springboot-init-0.0.1-SNAPSHOT.jar`（136,032,159 B @2026-12-18 14:04:36），dev profile，`java -jar`（Corretto 8u514），后台 command `aykjxsthhu`、PID 31688，日志 [F0-T05-app.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T05-app.log)；`Started MainApplication in 9.647 seconds`，`Tomcat started on port(s): 8101 (http) with context path '/api'`；**未启 `CASP_WX_ENABLED`、未注入 COS**。
- 前端 dev：H5 `npm run dev:h5`（vite `localhost:5173`，[F0-T06-h5-dev.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T06-h5-dev.log)）；小程序 `npm run dev:mp-weixin` → `dist/dev/mp-weixin`（[F0-T09-mp-dev.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-dev.log)）。
- 小程序工具：微信开发者工具 `C:\Program Files (x86)\Tencent\微信web开发者工具`（`islogin` → `{"login":true}`）；自动化 `cli.bat auto --project ... --auto-port 9420` + `miniprogram-automator` `connect(ws://127.0.0.1:9420)`。
- 夹具：`fx` 前缀临时账号 `fx12211434`（id=**2069**，`POST /user/register` 创建于 2026-12-21 08:35:34；口令仅存在于临时 `.work/` 并在清理时随目录删除，文档不记录）；**保留账号 id=1/2/4/5 与种子活动 id=1/2 未触碰**。
- 入口基线（[F0-T00-baseline.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T00-baseline.txt)）：`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426 / operation_log=441`；Redis db2=0；8101 FREE；jar 未变。
- 环境偏差：本轮开始时 **Redis 6379 未运行**（机器自 12-18 后重启未启动），为 token 通道验证已启动本机 Redis（`D:\dev-env\redis\redis-server.exe redis.windows.conf`，PID 7428，日志 [F0-redis-server.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-redis-server.log)，`PING=PONG`），未改配置、未停 MySQL（DV-F0-01）。
- 凭据：登录/登出 curl 全程在单条 PowerShell 进程内存变量中流转，token 不落盘；仅落脱敏摘要 [F0-T07-login-summary.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T07-login-summary.txt)（只记存在性与长度 32）。临时 `.work/` 已整目录删除并复扫（DV-F0-07）。

---

## 4. T-F0 取证结果

| 编号 | 结果 | 关键事实 / 响应摘要 | 证据 |
| --- | --- | --- | --- |
| **T-F0-00** | PASS | node v24.23.0 / npm 11.21.3 / registry npmjs；HEAD `3173ee8`；status 130 行；8101 FREE；DB 计数与 plan §2.2 一致；Redis 启动后 db2=0 | [F0-T00-baseline.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T00-baseline.txt) |
| **T-F0-01** | PASS | `npm install` EXIT=0，551 packages，lock 生成，`@dcloudio/*` 版本一致，esbuild/rollup 平台包齐备 | [F0-T01-npm-install.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T01-npm-install.log)、[F0-T01-dep-check.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T01-dep-check.txt) |
| **T-F0-02** | PASS | `vue-tsc --noEmit` EXIT=0（含 `index.vue` 纳入检查） | [F0-T02-type-check.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T02-type-check.log)、[F0-T02-type-check-files.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T02-type-check-files.txt) |
| **T-F0-03** | PASS | `build:h5` EXIT=0；`dist/build/h5` 7 文件 173,896 B | [F0-T03-build-h5.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T03-build-h5.log)、[F0-T03-T04-artifacts.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T03-T04-artifacts.txt) |
| **T-F0-04** | PASS | `build:mp-weixin` EXIT=0；`dist/build/mp-weixin` 15 文件 78,218 B | [F0-T04-build-mp-weixin.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T04-build-mp-weixin.log)、[F0-T03-T04-artifacts.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T03-T04-artifacts.txt) |
| **T-F0-05** | PASS | jar 启动成功（Started 9.647s）；`GET /api/activityCategory/list` → `{"code":0,"data":[5 条],"message":"ok"}`；`/api/v2/api-docs` swagger 2.0，**paths 键数 = 67** | [F0-T05-category-curl.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T05-category-curl.json)、[F0-T05-api-docs-count.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T05-api-docs-count.txt)、[F0-T05-api-docs.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T05-api-docs.json)、[F0-T05-app.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T05-app.log) |
| **T-F0-06** | PASS | H5 探针页：端类型 H5、BASE_URL `http://localhost:8101/api`、token 无；拉取分类 → `code 0 / message ok / data 数组(5)` | [F0-T06-T08-h5-runtime.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T06-T08-h5-runtime.txt)、[F0-T06-h5-dev.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T06-h5-dev.log) |
| **T-F0-07** | PASS | curl：登录 `code=0`、`loginToken` 长度 32、Redis `EXISTS=1 TTL=604800`；带 `X-Login-Token` 调 `/user/get/login` → `code=0`（`loginToken:null`，不泄漏）；H5 页：登录 → token 有 → 当前用户 `code 0 / id=2069 / userRole=user` | [F0-T07-login-summary.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T07-login-summary.txt)、[F0-T07-curl-get-login.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T07-curl-get-login.json)、[F0-T06-T08-h5-runtime.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T06-T08-h5-runtime.txt) |
| **T-F0-08** | PASS | 无 token → `{"code":40100,"data":null,"message":"未登录"}`；登出 `code=0,data=true`，旧 token 再调 → `40100`，Redis `EXISTS=0`；H5 页登出后 token 无，再点当前用户 → `code 40100 / 未登录`，token 保持无 | [F0-T08-curl-no-token.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T08-curl-no-token.json)、[F0-T08-curl-logout.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T08-curl-logout.json)、[F0-T08-curl-after-logout.json](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T08-curl-after-logout.json)、[F0-T06-T08-h5-runtime.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T06-T08-h5-runtime.txt) |
| **T-F0-09** | **PASS（模拟器）/ 真机待补** | 二维键探针：H5 bundle 含 `h5-probe.invalid` 不含 `mp-probe.invalid`；MP `api/base-url.js` 含 `mp-probe.invalid` 不含 `h5-probe.invalid`；dev 产物 `api/base-url.js` 注入 `http://localhost:8101/api`；模拟器（自动化）before：`a="MP-WEIXIN", b="http://localhost:8101/api", c="无"`；点击「拉取分类(匿名)」后：`d="0", e="ok", f="数组(5)"`；截图已保存 | [F0-T09-env-probe.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-env-probe.txt)、[F0-T09-mp-auto-result.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-auto-result.txt)、[F0-T09-mp-sim.png](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-sim.png)、[F0-T09-mp-sim-before.png](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-sim-before.png)、[F0-T09-mp-dev.log](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-mp-dev.log) |
| **T-F0-10** | PASS | `process.env` 命中 **0**；`import.meta.env[` 动态键命中 **0** | [F0-T10-process-env-scan.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T10-process-env-scan.txt) |
| **T-F0-11** | PASS | `fx` 账号逻辑删除 affectedRows=1、残留 0、物理行保留（deleteTime=2026-12-21 08:44:28）；Q1 活跃计数回到基线（`operation_log` 441→447 只增）；Q2 残留 0；Q3 保留账号/种子活动/Redis/端口符合 | [F0-T11-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T11-cleanup.txt)、[F0-T11-reconcile.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T11-reconcile.txt) |
| **T-F0-12** | PASS | 8101/5173/9420/12086 均 FREE；java=0、redis-server=1（PONG）、微信开发者工具=0；MySQL 3306/33060 存活；`.work` 已删（3,466 文件），密码字面值与 `"loginToken":"..."` 非空值复扫 **0 命中** | [F0-T12-env-final.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T12-env-final.txt)、[F0-T12-cred-scan.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T12-cred-scan.txt) |

---

## 5. 关键独立验算

1. **后端零改动**：`/api/v2/api-docs` 的 `paths` 键数实测 **67**（与 R9 基线 67 一致，[F0-T05-api-docs-count.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T05-api-docs-count.txt)）；`git status` 中 `src/`、`pom.xml`、`sql/`、`application*.yml` 无本轮新增改动。
2. **二维 env 键独立探针**：临时写 `.env.production.local`（H5=`http://h5-probe.invalid/api`、MP=`http://mp-probe.invalid/api`）→ 分别 `build:h5` / `build:mp-weixin` → 检查产物：H5 bundle 含 h5-probe（True）/不含 mp-probe（False）；MP `api/base-url.js` 含 mp-probe（True）/不含 h5-probe（False）；随后删除探针文件并重新构建终版（[F0-T09-env-probe.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T09-env-probe.txt)）。
3. **Redis 键 TTL 验算**：登录后 `EXISTS=1`、`TTL=604800`（= `casp.wx.token-ttl` 604800s）；登出后 `EXISTS=0`；全程 `DBSIZE` 最终 0。
4. **小程序模拟器数据验算**：`page.data()` 前后对比，端类型 `a="MP-WEIXIN"`、`b="http://localhost:8101/api"`，点击匿名按钮后 `d="0"`、`e="ok"`、`f="数组(5)"`，与 H5 侧及 curl 侧一致。
5. **`process.env` 复扫**：初扫命中 1 处为 `base-url.ts` 注释文字（非引用），改写注释后复扫 0 命中（DV-F0-05）。

---

## 6. 一致性与 SQL 对账（Q1–Q3）

| 项 | 结果 | 证据 |
| --- | --- | --- |
| **Q1 基线一致性** | **PASS**：`user=4 / activity=2 / activity_category=5 / activity_sign_up=0 / activity_check_in=0 / student_credit_record=0 / activity_feedback=0 / notification=426`；`operation_log` **441 → 447（+6，只增）** | [F0-T11-reconcile.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T11-reconcile.txt) |
| **Q2 夹具残留** | **PASS**：`SELECT COUNT(*) FROM user WHERE deleteTime IS NULL AND userAccount LIKE 'fx%'` = **0**；物理行保留（id=2069，deleteTime=2026-12-21 08:44:28） | [F0-T11-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T11-cleanup.txt) |
| **Q3 缓存与环境** | **PASS**：Redis db2 `DBSIZE=0`、db1 `DBSIZE=0`、`casp:*` 0 键；8101/5173/9420/12086 FREE；3306/33060/6379 LISTENING；保留账号 id=1/2/4/5（`admin`/`2023010101`/`r2stu01`/`r2stu02`，角色/学号/openid 三列）与种子活动 id=1/2 逐项与基线一致 | [F0-T11-reconcile.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T11-reconcile.txt)、[F0-T12-env-final.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T12-env-final.txt) |

- `operation_log` +6 构成：register 1（CREATE）+ curl 登录 1（LOGIN）+ curl 登出 1（LOGOUT）+ H5 页登录 1（LOGIN）+ H5 页登出 1（LOGOUT）+ 首次登录失败 1（50000，Redis 未起时产生，仍记审计）≈ 6；只追加不清理。
- 入口口径说明：plan 记录入口 `operation_log=441`（R9 build 终态 437，+4 为 R9 之后产生），本轮不追溯、不修改。

---

## 7. 数据清理执行记录（零物理删除）

- 清理通道：`mysql --login-path=casp casp_db`，带主键 + 前缀 + `deleteTime IS NULL` 条件：
  ```sql
  UPDATE user SET deleteTime = NOW()
  WHERE id = 2069 AND userAccount LIKE 'fx%' AND deleteTime IS NULL;
  -- affectedRows = 1
  ```
- 清理前：`SELECT id,userAccount,userRole,createTime,deleteTime FROM user WHERE deleteTime IS NULL AND userAccount LIKE 'fx%'` → 1 行（id=2069，`fx12211434`，user）。
- 清理后残留扫描：0；物理行保留（`deleteTime=2026-12-21 08:44:28`）。
- Redis：登录后键由登出吊销（`EXISTS=0`），最终 `DBSIZE=0`；未执行 `FLUSHDB`。
- `operation_log`：不清理（只追加，见 §6）。
- 未执行任何 DDL、`DELETE`、`TRUNCATE`、`sql/create_table.sql`。

---

## 8. 合规检索结果

- 后端零改动：未修改 `src/main/java/**`、`src/main/resources/**`、`pom.xml`、`sql/**`；未运行 `mvn clean` / `package`；`target/r9-http/`（82 文件）未受影响。
- 未 `git commit` / `git add` / `git push`；`caspUniapp/unpackage/` 未改动。
- `process.env` 检索 0 命中；`import.meta.env[` 动态键 0 命中（[F0-T10-process-env-scan.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T10-process-env-scan.txt)）。
- 页面/组件内无直接 `uni.request`（仅 `src/api/http.ts` 一处调用）；上传/导出未实现（`http.ts` 仅预留 `responseType` 参数，F3/F4 实现）。
- 凭据检索：`target/fx-http/` 与 `caspUniapp/`（排除 `node_modules/`）中密码字面值 0 命中、`"loginToken":"<非空>"` 0 命中；`.work/` 已删除（[F0-T12-cred-scan.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T12-cred-scan.txt)）。
- 后端日志 `F0-T05-app.log`：仅 SQL 标准输出（含测试账号名与 BCrypt 哈希，无明文口令、无 token）；复扫 0 命中。
- 保留账号 id=1/2/4/5 与种子活动 id=1/2 未触碰（§6 Q3）。

---

## 9. 偏差登记（DV-F0-01～10）与风险/边界

### 9.1 环境/工具型偏差

| 编号 | 现象/证据 | 根因 | 修改文件与行为 | 回归/边界 |
| --- | --- | --- | --- | --- |
| **DV-F0-01** | 本轮开始 Redis 6379 未监听，`redis-cli` 连接拒绝；首次登录返回 `50000 系统错误`，app log 显示 `Unable to connect to 127.0.0.1:6379` | 机器自 12-18 后重启，本地 Redis 服务未自启（无 Windows 服务） | 启动 `D:\dev-env\redis\redis-server.exe redis.windows.conf`（后台，PID 7428）；未改任何配置、未停 MySQL | 重新登录 `code=0`、`EXISTS=1 TTL=604800`；终态 6379 LISTENING、`PING=PONG` |
| **DV-F0-02** | npm 11 提示 `install-scripts not yet covered by allowScripts`（esbuild/core-js postinstall 被跳过） | npm 11 默认策略 | 未改配置；核对 `@esbuild/win32-x64/esbuild.exe` 与 `@rollup/rollup-win32-x64-msvc` 已存在 | 双端 build 成功（EXIT=0）；Node 24 实测可用，未降级 Node |
| **DV-F0-06** | `miniprogram-automator.launch` 报 `Failed to launch wechat web devTools`；`cli.bat auto` 用 `touristappid` 报 `APPID_ERROR 不存在此 AppID` | Node 24 下 spawn `.bat` 失败；manifest appid 为空导致产物 `project.config.json` 为 `touristappid`，开发者工具拒绝 | 改为「`cli.bat auto` 保持进程存活 + `automator.connect(ws://127.0.0.1:9420)`」；按 D-7 临时将构建产物 `caspUniapp/dist/dev/mp-weixin/project.config.json`（gitignored）的 appid 设为仓库现有未跟踪 `caspUniapp/project.config.json` 中的 `wx2a05810a17a69f38` 完成模拟器验证 | 模拟器自动化成功（`F0-T09-mp-auto-result.txt` + 截图）；**不作为 appid 结论**，`src/manifest.json` appid 仍为空（D-7） |
| **DV-F0-07** | 计划将口令/token 存 `target/fx-http/.work/`；安全策略拦截了「将明文口令与登录 token 持久化写入文件」的命令 | 凭据落盘高风险 | 改为单命令内存处理：登录/登出 curl 在 PowerShell 内存变量流转，token 不落盘；仅落脱敏摘要；H5 探针页登录由浏览器自动化输入完成 | 复扫密码字面值 0 命中、非空 `loginToken` 0 命中；`.work/` 已整目录删除 |
| **DV-F0-08** | 浏览器自动化工具报告「截图不可用」 | 工具能力限制 | H5 运行态以页面快照文本落 `F0-T06-T08-h5-runtime.txt`；小程序模拟器截图由 automator `miniProgram.screenshot` 生成成功 | H5 证据为文本快照（端类型/BASE_URL/token/code/message/data 逐项记录）；小程序有 PNG 截图 |

### 9.2 代码/文档型偏差

| 编号 | 现象/证据 | 根因 | 修改文件与行为 | 回归/边界 |
| --- | --- | --- | --- | --- |
| **DV-F0-03** | 首次 `vue-tsc --noEmit` 报 `src/main.ts(2,17): error TS7016: Could not find a declaration file for module './App.vue'` | vue-tsc 2.0.29 未解析 `.vue` 模块声明 | 在 `src/env.d.ts` 增加 `declare module '*.vue'`（`DefineComponent<Record<string, never>, Record<string, never>, unknown>`，未用 `any`） | 复跑 `vue-tsc --noEmit` EXIT=0；`--listFiles` 确认 `src/pages/index/index.vue` 在检查列表内 |
| **DV-F0-04** | 条件编译在 `.ts` 中若两分支各写一次 `export const BASE_URL` 会触发 TS 重名错误 | TS 不处理条件编译注释 | `src/api/base-url.ts` 改为 `let baseUrl` + 两个 `#ifdef` 分支赋值后统一 `export const BASE_URL` | 二维键探针证明 H5/MP 各取本端键（§5.2）；dev/build 双端产物注入正确 |
| **DV-F0-05** | 首轮 `process.env` 扫描命中 1 处：`base-url.ts:2` 注释文字含该字面量 | 注释说明写法 | 改写注释为「不使用 Node 全局 process 的环境变量」等表述，去除字面量 | 复扫 `process.env` 0 命中、`import.meta.env[` 0 命中 |
| **DV-F0-09** | `@dcloudio/types` 实际安装 `3.4.31`（package.json 写 `^3.4.8`） | 与 HBuilderX 矩阵一致的范围写法 | 未改（lock 文件已锁定 3.4.31） | `vue-tsc` 0 error；记录于 [F0-T01-dep-check.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T01-dep-check.txt) |

### 9.3 未验证项与残留风险（如实声明）

1. **G-F0-4 真机未验证**：`.env` 注入在微信开发者工具模拟器已达成；真机需手机 + 同局域网（或 https 合法域名）+ 关闭域名校验，属 §6.3 F6 门禁前置（D-6）。
2. **appid 三处不一致未裁决**：`src/manifest.json` 为空 / `caspUniapp/project.config.json` `wx2a05810a17a69f38` / `unpackage` 历史产物 `wxb777aa786d0e9363`；F0 未写入 manifest appid，需账号方在 F6 前确认（D-7）。
3. **H5 无 PNG 截图**：浏览器自动化截图不可用，以文本快照为证据（DV-F0-08）。
4. **`project.private.config.json` 未改动**：模拟器自动化使用的是 `dist/dev/mp-weixin/project.config.json`（CLI 产物自带 `urlCheck:false`），未修改根目录 `project.private.config.json`（其 `urlCheck:true` 仍为原值）。
5. **H5 路由模式 / `publicPath` / SPA fallback**：未决策，沿用 uni 默认，归 §6.4 F6。
6. **Redis 由本轮启动**：终态 6379 LISTENING、`PING=PONG`；如机器再次重启需重新启动（与 12-18 前状态一致）。

### 9.4 临时凭据与过期文件清理

- 已删除：`target/fx-http/.work/` 整目录（含 `account.txt`、`password.txt`、`register.json`、`login.json`、`login-resp.json`、`register-resp.json`、`fx-id.txt`、`token.txt`、`probe-*.log`、`mp-auto/`（含 `run.js`、`cli-auto.log`、`ide.log`、`node_modules`）等，共 3,466 文件）；`F0-T09-mp-auto-result.txt` 已移出至 `target/fx-http/` 保留。
- 复扫：`target/fx-http/**` 与 `caspUniapp/**`（排除 `node_modules/`）中测试口令字面值 0 命中、非空 `loginToken` 值 0 命中（[F0-T12-cred-scan.txt](file:///d:/Code/campus-activity-service-platform/target/fx-http/F0-T12-cred-scan.txt)）。
- 保留：`target/fx-http/` 31 个证据文件（§11）；未删除任何非敏感证据；`target/r9-http/` 未动。

---

## 10. 对 F1（接口层生成）的交接

1. **工程已就绪**：`caspUniapp/` 为 Vite/CLI 工程（`package.json`/`tsconfig.json`/`vite.config.ts`/`src/`），双端 build 与 `type-check` 均 0 error；F1 只需新增生成脚本与 API 模块，无需再动构建骨架。
2. **生成输入**：`http://localhost:8101/api/v2/api-docs`（Swagger 2.0，67 `paths` 键 / 65 业务端点；启动现有 jar 即可，无需重新打包）；工具 `openapi-typescript-codegen@0.32.0`（原生吃 v2，无需 swagger2openapi）。
3. **生成物纪律**：仅采用生成的 models 类型，**不调用内置 services/core**；运行时继续走 `src/api/http.ts`；`src/api/types.ts` 手写最小类型在 F1 被生成物替换（`PageResult` 可按生成物 `Page«VO»` 对齐）。
4. **F1 必须核验**：`$ref`/`allOf` 平铺、`Long`→`string`、日期为 `string`（非 `Date`）、`Page«FeedbackVO»` 继承字段无丢失与模型名无异常。
5. **可复用资产**：`src/api/http.ts`（token 注入/解包/40100 清 token）、`token.ts`、`base-url.ts`（二维 env）、`notify.ts`、探针页（可扩展为 F2 登录联调页）、`target/fx-http/` 证据规范（`F0-` 前缀 + 端类型）、`fx` 夹具与清理 SQL 范式、`miniprogram-automator` 模拟器自动化方法（`cli.bat auto` + `connect`）。
6. **F0 遗留待办**：小程序 appid 确认（D-7）、真机 `.env` 验证（D-6 / G-F0-4 真机部分）、H5 路由模式与 `publicPath`（F6）、Pinia 是否引入（F2）、《前端开发文档》§10 hey-api→openapi-typescript-codegen 回写（F1）。
7. **环境状态**：MySQL 3306/33060、Redis 6379 存活；8101/5173/9420/12086 已释放；jar 未变（136,032,159 B）；未 commit。

---

## 11. 证据产物索引（`target/fx-http/`，31 文件）

| 分类 | 文件 |
| --- | --- |
| 基线/环境 | `F0-T00-baseline.txt`、`F0-T12-env-final.txt`、`F0-T12-cred-scan.txt`、`F0-redis-server.log` |
| 依赖/类型/构建 | `F0-T01-npm-install.log`、`F0-T01-dep-check.txt`、`F0-T02-type-check.log`、`F0-T02-type-check-files.txt`、`F0-T03-build-h5.log`、`F0-T04-build-mp-weixin.log`、`F0-T03-T04-artifacts.txt` |
| 后端取证 | `F0-T05-app.log`、`F0-T05-category-curl.json`、`F0-T05-api-docs.json`、`F0-T05-api-docs-count.txt` |
| token/40100 | `F0-T07-login-summary.txt`、`F0-T07-curl-get-login.json`、`F0-T08-curl-no-token.json`、`F0-T08-curl-logout.json`、`F0-T08-curl-after-logout.json`、`F0-T08-fx-user-id.txt` |
| H5 运行态 | `F0-T06-h5-dev.log`、`F0-T06-T08-h5-runtime.txt` |
| 小程序运行态 | `F0-T09-mp-dev.log`、`F0-T09-env-probe.txt`、`F0-T09-mp-auto-result.txt`、`F0-T09-mp-sim-before.png`、`F0-T09-mp-sim.png` |
| 扫描/清理/对账 | `F0-T10-process-env-scan.txt`、`F0-T11-cleanup.txt`、`F0-T11-reconcile.txt` |

> 所有凭据类临时文件（`.work/`）已删除；`F0-T07-login-summary.txt` 仅含存在性与长度；`F0-T08-fx-user-id.txt` 仅含账号名与 id；`F0-T05-app.log` 含测试账号名与 BCrypt 哈希（无明文口令/token）。
