# F0 前端工程化与联调基线 · 门禁 G-F0 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F0**（根 plan.md v3.2 §4 F0；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `F0-frontend-scaffold-16-26-41`（与 plan/build 共用） |
| 时间 | 2026-12-18（计划编写 16-26-41；执行自 2026-12-21） |
| 依据 | [./F0-frontend-scaffold-16-26-41-plan.md](./F0-frontend-scaffold-16-26-41-plan.md)（已评审，用户批准 D-0～D-15 默认口径） |
| 出口 | G-F0-1～G-F0-6 全部可测结论；前端双端可编译运行；后端 65 接口/67 api-docs 键零改动；DB/Redis 终态回到基线 |
| 编码基线 | 前端：uni-app + Vue3（Vite/CLI）· TS strict · `@dcloudio/* 3.0.0-alpha-5020720260921001` · `vue 3.4.21` · `vite 5.2.8` · npm；后端只读不改（Spring Boot 2.7.2 / JDK 8 / 端口 8101） |

> **批准口径锁定**（D-0～D-15 最终结论，执行期不得悄悄改口径）：
> - **D-0** 零 DDL、不执行 `sql/create_table.sql`、零物理 DELETE/TRUNCATE；唯一业务写库 = 注册 1 个 `fx` 前缀账号（`user` 1 行）；`operation_log` 只追加不清理（记录增量）；Redis 仅显式 `DEL casp:auth:token:{token}`（禁 `FLUSHDB`）；保留账号 id=1/2/4/5、种子活动 id=1/2 不触碰；证据落 `target/fx-http/`；不停 MySQL/Redis。
> - **D-1** 手工创建 Vite/CLI 工程骨架（GitHub 不可达、官方模板非 npm 包）；依赖版本以本机 HBuilderX `uniapp-cli-vite@5.33.2026102116.3435` 矩阵为准：`@dcloudio/* = 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、`vue-i18n 9.1.9`、`@dcloudio/types ^3.4.8`；registry 默认 npmjs，慢则切 npmmirror；备选 B（`vue3` dist-tag）默认不用。
> - **D-2** 原地把 `caspUniapp/` 改造为 CLI 工程：旧文件迁 `src/`，`unpackage/` 原样保留，CLI 产物落 `dist/`，`.gitignore` 追加 `node_modules/`、`dist/`、`.env*.local`；删除 `uni.promisify.adaptor.js`；不 `git commit`。
> - **D-3** 包管理器用 npm；先用 Node v24.23.0 实测，失败则 `volta run --node 20 npm ...`（不改 `package.json`、不写 volta 字段），记录实际 Node 版本。
> - **D-4** 依赖仅限：deps `@dcloudio/uni-app|uni-components|uni-h5|uni-mp-weixin`、`vue`、`vue-i18n`；devDeps `@dcloudio/vite-plugin-uni`、`@dcloudio/types`、`vite@5.2.8`、`typescript@5.4.5`、`vue-tsc@2.0.29`、`sass@1.77.8`。不引 UI 库/Pinia/axios/hey-api/openapi-typescript-codegen/eslint/vitest。
> - **D-5** 键名 `VITE_API_BASE_URL_H5` / `VITE_API_BASE_URL_MP`；`.env.development` / `.env.production`；本地覆盖 `.env.development.local`（不入库）；条件编译静态引用；dev 两端 `http://localhost:8101/api`，prod 占位 `https://<待定域名>/api`；门禁 ⑤ = `caspUniapp/**` 排除 `node_modules/`、`dist/`、`unpackage/` 后零 `process.env` 命中（含 `vite.config.ts`）。
> - **D-6** 小程序 `.env` 验证默认以开发者工具模拟器 + 关闭合法域名校验完成，G-F0-4 记「模拟器达成、真机待补」；允许调整未跟踪的 `project.private.config.json` 的 `urlCheck`（记录证据）；模拟器不可用则 G-F0-4 未达成并阻塞 F1。
> - **D-7** F0 不写入 `manifest.json` appid；仅记录三处不一致（manifest 空 / `project.config.json` `wx2a05810a17a69f38` / `unpackage` 产物 `wxb777aa786d0e9363`）并登记 §6.3 前置；模拟器可用测试号或现有配置，不作为 appid 结论；`manifest.json` 的 `mp-weixin.setting.urlCheck` 不改。
> - **D-8** 按 R9 范式 API 注册 `fx` 前缀+时间戳账号取 token；口令/token 只存 `target/fx-http/.work/`，收尾整目录删除并复扫；文档只写机制不写值。
> - **D-9** 仅做联调探针页（改造 `src/pages/index/index.vue`）：显示端类型/BASE_URL/token 是否存在；按钮 ①拉分类 ②登录 ③当前用户 ④登出 ⑤清 token；展示最近一次 `code/message/data` 摘要；不美化。
> - **D-10** F0 不引入 Pinia。
> - **D-11** `src/api/http.ts`（唯一运行时出口）+ `token.ts` + `base-url.ts` + `types.ts`（手写最小集，F1 替换）+ `src/utils/notify.ts`；上传/导出仅注释占位。
> - **D-12** 用现有 jar 以 dev profile 启动（不重新打包、不跑 `mvn clean`）；不启 `CASP_WX_ENABLED`、不注入 COS；取证后停 jar 确认 8101 释放。
> - **D-13** 证据统一 `target/fx-http/`，文件名带 `F0-` 前缀与端类型 `h5`/`mp-weixin`；凭据类仅放 `target/fx-http/.work/`。
> - **D-14** F0 不改《前端开发文档》；F0 build 完成后回写根 plan.md 至 **v3.3**（表头、§2.3、§4 F0 状态、§10 看板、§12 变更记录）。
> - **D-15** 不做 F1–F6 内容；不改后端任何代码/配置/pom/sql；不 `git commit`；不 `mvn clean`/重新打包。

---

## 0. 实施顺序

```
T1 证据目录与基线快照(T-F0-00)
  → T2 工程骨架与配置(package.json/tsconfig/vite.config/index.html/.env/.gitignore/env.d.ts)
  → T3 旧文件迁移到 src/ + 删除 Vue2 适配文件
  → T4 请求层(types/token/base-url/http/notify)
  → T5 探针页 index.vue
  → T6 安装+类型检查+双端 build(T-F0-01~04)
  → T7 启 jar + 匿名端点/api-docs 取证(T-F0-05)
  → T8 注册 fx 账号 + curl 侧 token/40100 取证(T-F0-07/08 后端侧)
  → T9 H5 运行态验证(T-F0-06/07/08 前端侧)
  → T10 小程序模拟器运行态验证(T-F0-09)
  → T11 扫描/清理/对账/停 jar/凭据清理(T-F0-10/11/12)
  → T12 写 build.md + 勾选 task + 回写根 plan.md v3.3
```

---

## 1. 任务清单（可勾选）

### T1 证据目录与基线快照（T-F0-00）

- [x] 创建 `target/fx-http/` 与 `target/fx-http/.work/`（凭据临时目录，收尾删除）。
- [x] 采集基线到 `target/fx-http/F0-T00-baseline.txt`：`node -v`、`npm -v`、`npm config get registry`、`git rev-parse HEAD`、`git status --short` 行数、8101 端口状态、jar 字节/时间、MySQL 9 表活跃计数（`user/activity/activity_category/activity_sign_up/activity_check_in/student_credit_record/activity_feedback/notification/operation_log`）、Redis db2 `DBSIZE`、保留账号 id=1/2/4/5 关键字段快照。【说明 · DV-F0-01：本轮开始时 Redis 6379 未运行，启动本机 Redis 后采集，db2=0】
- [x] 验收：基线与 plan §2.1/§2.2 一致（`user=4 / activity=2 / category=5 / notification=426 / operation_log=441`，Redis db2=0，8101 FREE）。

### T2 工程骨架与配置（`caspUniapp/`）

- [x] 新增 `caspUniapp/package.json`：`name: casp-uniapp`、`private: true`、`version: 0.0.1`、`type` 不设（uni CLI 默认 CommonJS 配置）、scripts 按 plan §3.3（`dev:h5`/`dev:mp-weixin`/`build:h5`/`build:mp-weixin`/`type-check`）、deps/devDeps 按 D-4 精确锁定版本。
- [x] 新增 `caspUniapp/tsconfig.json`：`strict: true`、`target: ESNext`、`module: ESNext`、`moduleResolution: Bundler`、`types: ["@dcloudio/types", "vite/client"]`、`paths: {"@/*": ["src/*"]}`、`baseUrl: "."`、`skipLibCheck: true`、`noEmit: true`、`include: ["src/**/*.ts","src/**/*.d.ts","src/**/*.vue","vite.config.ts"]`。
- [x] 新增 `caspUniapp/vite.config.ts`：`import { defineConfig } from 'vite'` + `import uni from '@dcloudio/vite-plugin-uni'` + `export default defineConfig({ plugins: [uni()] })`（不含 `process.env`）。
- [x] 新增 `caspUniapp/.env.development`（`VITE_API_BASE_URL_H5=http://localhost:8101/api`、`VITE_API_BASE_URL_MP=http://localhost:8101/api`）与 `.env.production`（两端 `https://<待定域名>/api` 占位）。
- [x] 修改 `caspUniapp/.gitignore`：追加 `node_modules/`、`dist/`、`.env*.local`（保留原 `unpackage/`、`.DS_Store`、`.hbuilderx/`）。
- [x] 修改 `caspUniapp/index.html`：`<script type="module" src="/src/main.ts">`。
- [x] 新增 `caspUniapp/src/env.d.ts`：`/// <reference types="vite/client" />` + `/// <reference types="@dcloudio/types" />` + `interface ImportMetaEnv { readonly VITE_API_BASE_URL_H5: string; readonly VITE_API_BASE_URL_MP: string }` + `interface ImportMeta { readonly env: ImportMetaEnv }`。【受控偏离 · DV-F0-03：追加 `declare module '*.vue'` 声明以消除 TS7016】
- [x] 验收：上述文件齐备；`caspUniapp/` 根目录无残留旧 `main.js`/`App.vue`/`pages.json`/`manifest.json`/`uni.scss`/`pages/`/`static/`（T3 完成后）。

### T3 旧文件迁移到 `src/`（D-2）

- [x] 迁移 `main.js` → `src/main.ts`：只保留 Vue3 分支（`createSSRApp`），删 `#ifndef VUE3` 段与 `uni.promisify.adaptor` 引用。
- [x] 迁移 `App.vue`、`pages.json`、`manifest.json`、`uni.scss`、`pages/index/index.vue`、`static/logo.png` → `src/` 同名路径；**内容不改**（`manifest.json` appid 保持空，D-7）。
- [x] 删除 `caspUniapp/uni.promisify.adaptor.js`（仅 Vue2 分支引用）。
- [x] 删除根目录旧副本：`main.js`、`App.vue`、`pages.json`、`manifest.json`、`uni.scss`、`pages/`、`static/`（迁移完成后）。
- [x] 保持 `caspUniapp/unpackage/` 原样不动（禁止手改历史产物）；`project.config.json`、`project.private.config.json` 保留（D-6/D-7）。
- [x] 验收：`src/` 结构符合 plan §3.1；`unpackage/` 文件数与修改时间未变。

### T4 请求层骨架（D-11）

- [x] 新增 `caspUniapp/src/api/types.ts`：`BaseResponse<T>`、`PageResult<T>`、`ApiError`（`code`/`message`，`name='ApiError'`）。
- [x] 新增 `caspUniapp/src/api/token.ts`：`TOKEN_KEY='casp_login_token'`、`tokenStore.get()/set(t)/clear()` 走 `uni.getStorageSync/setStorageSync/removeStorageSync`。
- [x] 新增 `caspUniapp/src/api/base-url.ts`：`#ifdef H5` 取 `import.meta.env.VITE_API_BASE_URL_H5`，`#ifdef MP-WEIXIN` 取 `import.meta.env.VITE_API_BASE_URL_MP`；静态键名、无 `process.env`、无动态键。【受控偏离 · DV-F0-04/DV-F0-05：用 `let baseUrl` 条件赋值后统一导出，注释去除 `process.env` 字面量】
- [x] 新增 `caspUniapp/src/api/http.ts`：`request<T>({ url, method='GET', data, header, responseType })`；拼接 `BASE_URL`；注入 `X-Login-Token`（有 token 时）与 `Content-Type: application/json`；`code===0` 解包返回 `data`；`code!==0` 抛 `ApiError(code,message)`；`code===40100` 先 `tokenStore.clear()` 再抛；HTTP 非 200 或非 `BaseResponse` 结构抛 `ApiError(-1, ...)`；`responseType` 仅预留（导出/上传 F3/F4 实现，注释说明）；导出 `post<T>(url,data)`/`get<T>(url,data)` 便捷方法（可选）。
- [x] 新增 `caspUniapp/src/utils/notify.ts`：`errorToast(err: unknown)` 取 `ApiError.message`（否则 `'请求失败'`）调 `uni.showToast({ icon:'none', title })`；`successToast(msg)`。
- [x] 验收：五文件齐备；页面/组件中无直接 `uni.request`；无 `any`。

### T5 联调探针页（D-9）

- [x] 改造 `caspUniapp/src/pages/index/index.vue` 为 `<script setup lang="ts">` 探针页：展示端类型（`#ifdef H5` / `#ifdef MP-WEIXIN`）、`BASE_URL`、token 是否存在（只显示「有/无」，不显示值）、最近一次请求 `code/message/data` 摘要（`data` 数组显示条数、对象显示前 200 字符）。
- [x] 按钮与处理：① 拉分类 `GET /activityCategory/list`；② 登录 `POST /user/login`（账号/口令输入框，成功 `tokenStore.set(loginToken)`）；③ 当前用户 `GET /user/get/login`；④ 登出 `POST /user/logout`（成功后清 token）；⑤ 清 token。所有错误经 `errorToast` 提示。
- [x] 验收：`type-check` 0 error；页面无直接 `uni.request`；无 `process.env`。

### T6 安装依赖 + 类型检查 + 双端构建（T-F0-01～04）

- [x] 在 `caspUniapp/` 执行 `npm install`，输出重定向 `target/fx-http/F0-T01-npm-install.log`；记录退出码、`package-lock.json` 是否存在、`node_modules/@dcloudio/*` 版本一致性、顶层包清单、告警摘要。【说明 · DV-F0-02：Node v24.23.0 直接成功，未降级；allowScripts 告警已核对 esbuild/rollup 平台包存在】
  - 失败处置：切 `--registry=https://registry.npmmirror.com` 重试；仍失败按 D-3 用 `volta run --node 20 npm install`；仍失败按 D-1 备选 B 并在 build 登记 DV。
- [x] 执行 `npm run type-check` → `target/fx-http/F0-T02-type-check.log`；期望 0 error。
- [x] 执行 `npm run build:h5` → `target/fx-http/F0-T03-build-h5.log`；记录 `dist/build/h5` 文件数与总字节。
- [x] 执行 `npm run build:mp-weixin` → `target/fx-http/F0-T04-build-mp-weixin.log`；记录 `dist/build/mp-weixin` 文件数/总字节与关键文件（`app.json`/`project.config.json`/`app.js`）。
- [x] 验收：四命令均退出码 0；产物清单落盘 `target/fx-http/F0-T03-T04-artifacts.txt`。

### T7 启动后端 + 匿名端点 / api-docs 取证（T-F0-05）

- [x] 后台启动现有 jar（`$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`），记录 command id/PID/日志 `target/fx-http/F0-T05-app.log`；等待 `Started`。
- [x] `curl.exe -s http://localhost:8101/api/activityCategory/list` → `target/fx-http/F0-T05-category-curl.json`；期望 `code=0`、`data` 5 条。
- [x] `curl.exe -s http://localhost:8101/api/v2/api-docs` → `target/fx-http/F0-T05-api-docs.json`；统计 `paths` 键数 = **67**（独立验算，落 `F0-T05-api-docs-count.txt`）。
- [x] 验收：jar 启动成功；`code=0`；paths 键数 67。

### T8 注册 fx 账号 + curl 侧 token / 40100 取证（T-F0-07/08 后端侧）

- [x] 生成 `fx` 前缀+时间戳账号（如 `fx1221<hhmmss>`）与随机口令，请求体写入 `target/fx-http/.work/register.json`（收尾删除）；`POST /api/user/register` → 记录新用户 id 到 `target/fx-http/F0-T08-fx-user-id.txt`。【受控偏离 · DV-F0-07：安全策略拦截凭据持久化，登录/登出改为单命令内存处理，token 不落盘；.work 已整目录删除】
- [x] `POST /api/user/login`（请求体 `.work/login.json`）→ 响应存 `.work/login-resp.json`；提取 `loginToken` 存 `.work/token.txt`（**不入其他证据/文档**）。
- [x] 带 `X-Login-Token` 调 `GET /api/user/get/login` → `target/fx-http/F0-T07-curl-get-login.json`；期望 `code=0`、返回 `LoginUserVO`（不抄 token 值）。
- [x] 无 token 调 `GET /api/user/get/login` → `target/fx-http/F0-T08-curl-no-token.json`；期望 `code=40100`。
- [x] `POST /api/user/logout`（带 token）→ `target/fx-http/F0-T08-curl-logout.json`；再用旧 token 调 `GET /api/user/get/login` → `target/fx-http/F0-T08-curl-after-logout.json`；期望 `code=40100`。
- [x] 验收：四类响应码符合预期；token 值仅存在于 `.work/`。

### T9 H5 运行态验证（T-F0-06/07/08 前端侧）

- [x] 后台启动 `npm run dev:h5`（记录端口与日志 `target/fx-http/F0-T06-h5-dev.log`），确认页面可访问。
- [x] 浏览器打开探针页：确认显示 `端类型=H5`、`BASE_URL=http://localhost:8101/api`；点「拉取分类」→ 显示 `code=0`、条数 5；截图 `target/fx-http/F0-T06-h5-probe.png`。【受控偏离 · DV-F0-08：浏览器截图不可用，以快照文本 `F0-T06-T08-h5-runtime.txt` 为证据】
- [x] 在探针页输入 `fx` 账号/口令登录 → 显示登录成功、token=有；点「当前用户」→ `code=0`；截图 `target/fx-http/F0-T07-h5-login.png`。【受控偏离 · DV-F0-08：以快照文本记录，无 PNG】
- [x] 点「登出」→ 成功；再点「当前用户」→ 显示 `40100` 且 token 变为「无」（验证 `40100` 清 token）；截图 `target/fx-http/F0-T08-h5-40100.png`。【受控偏离 · DV-F0-08：以快照文本记录，无 PNG】
- [x] 验收：三项运行态均符合预期；截图可复核。

### T10 小程序模拟器运行态验证（T-F0-09，D-6 口径）

- [x] 执行 `npm run dev:mp-weixin` 生成 `dist/dev/mp-weixin`（记录产物路径与日志 `target/fx-http/F0-T09-mp-dev.log`）；核对产物中已注入 `http://localhost:8101/api`（构建期静态替换证据，落 `target/fx-http/F0-T09-mp-env-inject.txt`）。
- [x] 尝试用微信开发者工具（`cli.bat`）打开 `caspUniapp/dist/dev/mp-weixin`（必要时将 `project.private.config.json` 的 `urlCheck` 设为 `false`，记录调整证据 `target/fx-http/F0-T09-urlcheck.txt`）；在模拟器打开探针页 → 显示 `BASE_URL=http://localhost:8101/api`，点「拉取分类」→ `code=0`；截图 `target/fx-http/F0-T09-mp-sim.png` + console 记录。【受控偏离 · DV-F0-06：改用 `cli.bat auto` + `miniprogram-automator.connect`；产物 project.config.json 自带 `urlCheck:false`（未改根 project.private.config.json）；appid 临时用仓库现有 project.config.json 值完成模拟器验证，不作为 appid 结论】
- [x] （未触发）若开发者工具自动化不可用：至少完成产物注入核对 + 记录未达成边界；G-F0-4 记「未达成（模拟器自动化受限）」并交由用户裁决（不阻塞其他门禁取证）。【模拟器自动化成功，未进入该分支；真机仍待补（D-6）】
- [x] 验收：模拟器验证成功或边界如实记录。

### T11 扫描 / 清理 / 对账 / 停 jar / 凭据清理（T-F0-10/11/12）

- [x] `process.env` 扫描：`caspUniapp/` 排除 `node_modules/`、`dist/`、`unpackage/` 全量检索 `process\.env` → `target/fx-http/F0-T10-process-env-scan.txt`；期望 0 命中。
- [x] 清理 `fx` 账号（先 SELECT 计数 → 带 `id` + `userAccount LIKE 'fx%'` + `deleteTime IS NULL` 条件 `UPDATE user SET deleteTime=NOW()` → 记录影响行数）→ `target/fx-http/F0-T11-cleanup.txt`。
- [x] Redis：显式 `DEL casp:auth:token:{token}`（若键已不存在则记录），记录 db2 `DBSIZE` 前后值 → `target/fx-http/F0-T11-redis.txt`。【实际：登出已吊销键（EXISTS=0），无需 DEL；db2 DBSIZE 前后均 0，记录于 F0-T11-reconcile.txt】
- [x] 对账 Q1–Q3（§4.4）→ `target/fx-http/F0-T11-reconcile.txt`：活跃计数回到基线（`user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`）；`operation_log` 只增（记录 441 → 终态）；`fx` 残留 0；保留账号字段未变。
- [x] 停自建 jar（StopCommand / 按 PID）→ `netstat` 确认 8101 无 LISTENING；确认 3306/6379 仍存活 → `target/fx-http/F0-T12-env-final.txt`。
- [x] 删除 `target/fx-http/.work/` 整目录（含 token/口令/请求体/响应）；复扫 `target/fx-http/` 与 `caspUniapp/` 无 token/口令字面值 → `target/fx-http/F0-T12-cred-scan.txt`；停 `dev:h5` 后台进程。
- [x] 验收：残留 0；8101 FREE；3306/6379 存活；凭据文件已删且复扫 0 命中。

### T12 收尾文档

- [x] 写同前缀 `./F0-frontend-scaffold-16-26-41-build.md`（§0 结论速览 + §1 交付物 + §2 构建/类型检查 + §3 取证环境与夹具 + §4 T-F0-00～12 结果 + §5 独立验算 + §6 对账 + §7 清理记录 + §8 合规检索 + §9 偏差 DV-F0-NN 与未达成边界 + §10 对 F1 交接 + §11 证据索引）。
- [x] 勾选本文件全部复选框（受控偏离在原行追加标注，不删改原条目）。
- [x] 回写根 `plan.md` 至 **v3.3**：表头（版本/当前阶段/前端基线）、§2.3 前端现状、§4 F0 状态、§10 看板 F0、§12 变更记录（新增 v3.3 行）。
- [x] 中文汇报（三件套 `computer://` 链接 + G-F0 门禁结论 + DV/TD + 数据与环境终态 + F1 入口）。
