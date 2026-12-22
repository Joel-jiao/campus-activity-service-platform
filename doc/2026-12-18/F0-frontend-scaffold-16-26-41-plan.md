# F0 前端工程化与联调基线 · 门禁 G-F0 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F0**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.2 §4 F0、§3.1/§3.2/§3.3/§3.4、§6.2/§6.3/§6.4；交付规程 `.trae/skills/casp-stage-workflow`；[agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) 仅适用 §8 禁止事项与 §9 变更控制精神，后端分层/编码准则不适用于前端） |
| 主题前缀 | `F0-frontend-scaffold-16-26-41`（三件套共用，task/build 不换时间戳） |
| 落盘目录 | `doc/2026-12-18/`（连字符日期；`doc/2026_12_16/` 为历史归档，不再新增） |
| 编写时间 | 2026-12-18 16-26-41 |
| 入口条件 | 根 plan v3.2（前端双端总纲）；后端 R0–R9 完成：65 业务端点 / 67 api-docs 键 / 77 测试（76 执行 + 1 既有 skip `CosManagerTest`）；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B @2026-12-18 14:04:36；**8101 端口 FREE**；MySQL 3306/33060、Redis 6379 存活；DB 与 Redis 实测基线见 §2.2 |
| 出口门禁 | **G-F0**（根 plan §4 F0 五条，本 plan 展开为 G-F0-1…G-F0-6，见 §1.2） |
| 本轮交付 | **仅本 plan 文档**。批准后才写同前缀 task 并进入编码；本轮不改代码、不建工程、不回写根 plan（回写是 build 完成后的强制动作，版本 v3.2 → v3.3） |
| 上游交接 | [R9 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R9-delivery-11-24-30-build.md) · [根总纲备份 v2.9.2](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/plan-root-v2.9.2-backup.md) · [前端开发文档 v1.0](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) · `target/r9-http/`（82 个文件） |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实/冲突（实测） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试数据隔离 | F0 需验证 token 注入与 `40100`，必然产生一次登录；`/user/login`、`/user/logout` 带 `@OperationLog`（[UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L76-L99)）；基线 user=4 / operation_log=441 / Redis db2 `DBSIZE=0`（§2.2） | 零 DDL、不执行 `sql/create_table.sql`、零物理 `DELETE`/`TRUNCATE`；唯一业务写库为注册 1 个 `fx` 前缀账号（`user` 1 行）；`operation_log` 只追加不清理（记录增量）；Redis 仅显式 `DEL casp:auth:token:{token}`（禁 `FLUSHDB`）；保留账号 id=1/2/4/5、种子活动 id=1/2 **不触碰**；证据落 `target/fx-http/`（与 `r9-http` 分离）；**不停** MySQL/Redis |
| **D-1** | 脚手架来源（根 plan 写 `@dcloudio/uni-preset-vite`） | ① 该包 **npm 404**，`@dcloudio/uni-preset-vue3`、`@dcloudio/uni-cli` 同样 404（官方模板只在 GitHub/Gitee 仓库）；② **GitHub 不可达**（`curl` exit 6 / HTTP 000），`degit` 不可用；③ Gitee `dcloud/uni-preset-vue3` 返回 404；④ 本机 HBuilderX 已装（`D:\HBuilderX`），其 `plugins/uniapp-cli-vite/package.json`（v5.33.2026102116.3435）给出**已验证可用的依赖矩阵**；⑤ npm registry 可达、npmmirror 可达（HTTP 200） | **手工创建 CLI 工程骨架**（`package.json`/`tsconfig.json`/`vite.config.ts`/`src/`），依赖版本**以 HBuilderX `uniapp-cli-vite` 矩阵为基准**：`@dcloudio/* = 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、`vue-i18n 9.1.9`、`@dcloudio/types ^3.4.8`（版本存在性已 `npm view` 逐个核验）。备选 B：改用 npm `vue3` dist-tag 最新 `3.0.0-alpha-5040120261218001`（其 peer 仍为 `vite 5.2.8`），但与 HBuilderX 内置编译器版本不一致，**默认不选**。registry 默认 npmjs，慢则切 npmmirror |
| **D-2** | 目录形态与旧文件处置 | 根 plan §3.2 写 `caspUniapp/src/`（原地改造）；现有 11 个文件已被 git 跟踪，另有 2 个未跟踪的微信开发者工具配置；`unpackage/dist/dev/mp-weixin/` 为 HBuilderX 历史产物（根 plan 标注勿手改） | **原地把 `caspUniapp/` 改造为 Vite/CLI 工程**：`main.js→src/main.ts`、`App.vue/pages.json/manifest.json/uni.scss/pages/static→src/`、根 `index.html` 改指向 `/src/main.ts`；**`unpackage/` 原样保留不动**；CLI 产物落 `dist/`（`.gitignore` 追加 `node_modules/`、`dist/`、`.env*.local`）；**删除 `uni.promisify.adaptor.js`**（仅 Vue2 分支引用，Vue3 CLI 不再引用；若需保留请在审批时说明）；不新建第二个前端目录；本轮不 `git commit` |
| **D-3** | Node 版本与包管理器 | 本机 `node v24.23.0`（PATH 首位为 Volta shim）、`npm 11.21.3`、`pnpm 8.15.9`；`vite 5.2.8` 官方支持 Node `^18 \|\| >=20`，Node 24 **未验证** | 默认 **npm**（不用 pnpm，避免 uni-app 依赖提升问题）；先用现 Node 24 实测，**若编译失败改用 `volta run --node 20 npm ...`**（不改 `package.json`、不写 `volta` 字段），并在 build 记录实际 Node 版本 |
| **D-4** | F0 依赖范围（防膨胀） | 根 plan §6.2 要求「无 TS 类型错误」，需要类型检查工具；F1 才需要 `openapi-typescript-codegen` | 只装**双端编译必需 + 类型检查**：`@dcloudio/uni-app`、`uni-components`、`uni-h5`、`uni-mp-weixin`、`vue`、`vue-i18n`（与 HBuilderX 矩阵一致，避免运行时缺失）+ devDeps `@dcloudio/vite-plugin-uni`、`@dcloudio/types`、`vite@5.2.8`（peer 精确版本）、`typescript`、`vue-tsc`、`sass`（`uni.scss` 为 SCSS，CLI 必须自带编译器）。**不引入** UI 组件库、Pinia、axios、hey-api、openapi-typescript-codegen、eslint/prettier、vitest |
| **D-5** | `.env` 与 baseURL【端 × 环境】二维 + `process.env` 口径 | 根 plan §3.3-3a 要求二维 baseURL、禁 `process.env`、禁动态键名；F0 门禁 ⑤「工程内无 `process.env` 引用」 | 键名 `VITE_API_BASE_URL_H5` / `VITE_API_BASE_URL_MP`；文件 `.env.development` / `.env.production`（`.env.test` 留 F1/F5）；本地覆盖用 **`.env.development.local`（不入库）**；代码用条件编译**静态引用**（`#ifdef H5` / `#ifdef MP-WEIXIN`）。dev 默认两端均 `http://localhost:8101/api`（小程序仅模拟器可用，真机走 `.env.development.local` 改局域网 IP）；prod 两端 `https://<待定域名>/api`（占位，F6 定）。**门禁 ⑤ 口径 = `caspUniapp/**`（排除 `node_modules/`、`dist/`、`unpackage/`）零 `process.env` 命中，含 `vite.config.ts`**（构建期配置用 `loadEnv`/`import.meta.env`） |
| **D-6** | 门禁 ④「小程序真机验证 `.env`」的执行口径 | 微信开发者工具已装（`C:\Program Files (x86)\Tencent\微信web开发者工具`，含 `cli.bat`）；但 ① 真机需手机 + 同局域网 + 关闭合法域名校验；② `caspUniapp/project.private.config.json` 当前 `urlCheck: true`（会拦截 localhost）；③ 本期合法域名/https 属 §6.3 F6 门禁 | 默认：F0 以**开发者工具模拟器 + 关闭合法域名校验**完成 `.env` 注入与匿名端点验证（截图 + BASE_URL 显示），G-F0-4 记为**「模拟器达成、真机待补」**；允许在本阶段调整未跟踪的 `project.private.config.json` 的 `urlCheck`（记录证据）；**若审批时确认具备真机条件（手机 + 同局域网 + 8101 放行），则本阶段补做真机验证并记为达成**；若模拟器亦不可用，G-F0-4 记未达成并**阻塞 F1**，由用户裁决 |
| **D-7** | 小程序 appid 三处不一致 | `caspUniapp/manifest.json` 的 `mp-weixin.appid` 为空；未跟踪的 `caspUniapp/project.config.json` 为 `wx2a05810a17a69f38`；历史产物 `unpackage/dist/dev/mp-weixin/project.config.json` 为 `wxb777aa786d0e9363`；R8/R9 文档未记录联调所用 appid（仅仓库内 1 处命中） | **F0 不写入 manifest appid**（不猜测、不擅自采用任一值），仅在 build 记录三处不一致并登记为 §6.3 门禁前置（需账号方确认）；模拟器验证使用开发者工具「测试号」或现有 `project.config.json`，**不作为本期 appid 结论**；`manifest.json` 的 `mp-weixin.setting.urlCheck` 保持现状不改 |
| **D-8** | 账号与 token 取证方式 | 保留账号 id=1（admin）/2/4/5 的口令不在仓库与文档中；R9 范式为 API 注册临时账号 + 逻辑删除（[R9 build §3](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R9-delivery-11-24-30-build.md)） | 默认按 R9 范式：`POST /user/register` 注册 `fx` 前缀 + 时间戳账号 → 登录取 token → 验证注入/`40100` → 阶段末带主键+前缀条件 `UPDATE user SET deleteTime=NOW()`；备选 B：用户提供的保留账号口令（零业务表写入）。**口令/token 只存 `target/fx-http/.work/`，收尾整目录删除并复扫，文档只写机制不写值** |
| **D-9** | F0 页面范围 | 根 plan F0 交付物为「可编译双端工程 + 请求层骨架 + 联调环境说明」，完整登录/业务页属 F2–F4 | 只做**联调探针页**（改造 `src/pages/index/index.vue`）：显示端类型、BASE_URL、token 是否存在；按钮触发「拉分类（匿名）/登录/当前用户/登出/清 token」；展示最近一次请求的 `code/message/data` 摘要。**不做**完整登录页、绑定页、业务页、样式美化 |
| **D-10** | 状态管理 | 根 plan §3.1 标 Pinia「可选」；D-4 最小依赖集 | **F0 不引入 Pinia**，仅 `tokenStore`（`uni.setStorageSync`）+ 探针页局部状态；F2 视需要引入（届时用 `pinia 2.1.7`，与 HBuilderX 矩阵一致） |
| **D-11** | 请求层形态与类型来源 | 根 plan §3.3-10 要求运行时统一走 `http.ts`、生成物只取类型（F1 才有） | `src/api/http.ts`（`uni.request` 封装：baseURL 注入、token 注入、`BaseResponse` 解包、错误码、`40100` 清 token + 抛 `ApiError`）+ `src/api/token.ts`（tokenStore）+ `src/api/base-url.ts`（条件编译二维 baseURL）+ `src/utils/notify.ts`（统一 `uni.showToast`）。类型用**手写最小集**（`BaseResponse<T>`/`PageResult<T>`/`ApiError`），F1 用生成物替换；**上传/导出仅留注释占位，不实现**（F3/F4） |
| **D-12** | 后端启动与取证边界 | F0 门禁 ②③ 需真实后端；jar 已存在；`casp.wx.enabled=false`（[application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L114-L129)） | 用现有 jar 以 dev profile 启动（`java -jar`，JDK Corretto 8u514），**不重新打包、不跑 `mvn clean`**（保护 `target/r9-http` 等证据）；仅访问匿名端点 + 账号登录链路；**不启 `CASP_WX_ENABLED`**（F2 才需要）、不注入 COS；取证后停 jar 并确认 8101 释放 |
| **D-13** | 证据目录与命名 | 根 plan §2.4 约定 `target/fx-http/` 且含端类型 | 证据统一 `target/fx-http/`，文件名带 `F0-` 前缀 + 端类型 `h5`/`mp-weixin`（如 `F0-T06-h5-category.json`、`F0-T09-mp-sim.png`）；token/口令/请求体放 `target/fx-http/.work/`，收尾整目录删除 + 复扫 |
| **D-14** | 文档回写边界 | [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) §10 仍写 hey-api，与根 plan v3.2 的 `openapi-typescript-codegen` 冲突 | **F0 不改《前端开发文档》**，登记为 F1 任务（生成结论回写 §10.3）；F0 build 完成后按规程回写根 plan.md（v3.2 → v3.3：表头、§2.3、§4 F0 状态、§10 看板、§12 变更记录） |
| **D-15** | 明确不做（防蔓延） | 根 plan §8.3 | 不生成接口类型（F1）；不做小程序登录/绑定/手机号（F2）；不做学生端/管理端页面（F3/F4）；不实现上传/导出落盘；不接 COS；**不改后端任何代码/配置/pom/sql**；不做 H5 部署与 SPA fallback（§6.4 F6）；不引入 UI 组件库；不 `git commit`；不执行 `mvn clean`/重新打包 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标

1. 把 `caspUniapp/` 重建为 **Vite/CLI 工程**（`src/` 结构 + `package.json` + `tsconfig.json` + `vite.config.ts` + `@dcloudio/types`），`vite.config` 同时支撑 **h5 与 mp-weixin 双端 build**。
2. 建立 **`.env`【端 × 环境】二维 baseURL**（条件编译静态引用 `import.meta.env`），工程内零 `process.env`。
3. 落地**请求层骨架**：`http.ts`（token 注入、`BaseResponse` 解包、错误码、`40100` 处理）+ `tokenStore` + 统一错误提示，双端共用同一运行时。
4. 提供**联调探针页**，用真实后端验证：匿名端点 `GET /activityCategory/list` → `code=0`、token 注入生效、`40100` 处理生效。
5. 建立联调基线：`fx` 前缀夹具约定、`target/fx-http/` 证据目录（含端类型）、账号与清理口径，为 F1–F6 提供可复用起点。

### 1.2 G-F0 出口判据（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G-F0-1** | 双端均可编译运行：`build:h5` 与 `build:mp-weixin` 均成功，H5 dev server 可访问，小程序产物可被开发者工具加载 | `target/fx-http/F0-T03-build-h5.log`、`F0-T04-build-mp-weixin.log`、产物文件清单（路径/字节数）、H5 页面截图、小程序模拟器截图 |
| **G-F0-2** | 调通 1 个匿名端点：`GET /api/activityCategory/list` → `code=0`（后端 curl 侧 + 前端运行态各一次） | `F0-T05-category-curl.json`（含 `code=0`）、`F0-T06-h5-probe.png`、`F0-T09-mp-sim.png` |
| **G-F0-3** | token 注入与 `40100` 处理可用：登录后带 `X-Login-Token` 调 `GET /user/get/login` → `code=0`；无 token / 登出后旧 token → `40100`，前端清 token | `F0-T07-*.json`、`F0-T08-*.json`、探针页截图（含清 token 后状态） |
| **G-F0-4** | `.env` 注入在小程序侧验证生效（**默认口径：模拟器达成、真机待补**，见 D-6） | 模拟器截图（显示 BASE_URL 与匿名端点 `code=0`）+ 模拟器 console 记录；真机未做则显式声明未达成边界 |
| **G-F0-5** | 工程内无 `process.env` 引用（排除 `node_modules/`、`dist/`、`unpackage/`） | `F0-T10-process-env-scan.txt`（命中数 0） |
| **G-F0-6** | 类型检查通过 + 数据与环境终态干净：`vue-tsc --noEmit` 0 error；`fx` 夹具逻辑清理后残留 0；Redis db2 `DBSIZE=0`；jar 已停、8101 FREE；MySQL/Redis 存活；凭据临时文件删除并复扫 0 命中 | `F0-T02-type-check.log`、`F0-T11-*.txt/sql`、`F0-T12-*.txt` |

> 任一判据未达成必须在 build §0 如实标注，不得写「达成」；G-F0-4 若仅模拟器达成，需用户裁决是否放行 F1。

### 1.3 明确不在本阶段范围（防蔓延）

- 接口类型生成与业务 API 模块封装（F1）；账号注册页/小程序登录绑定/手机号（F2）；学生端与管理端页面（F3/F4）；上传与导出分端落盘（F3/F4）；全量冒烟与回归（F5）；分端上线门禁与部署（F6）。
- 后端任何代码/配置/依赖/表结构改动；COS 凭据；`CASP_WX_ENABLED`；生产域名与合法域名；隐私协议。
- 状态管理（Pinia）、UI 组件库、测试框架、代码规范工具（eslint/prettier）。
- `git commit`/`git add`；`mvn clean`、重新打包后端。

---

## 2. 现状核对结论（2026-12-18 实测，事实与设计分离）

### 2.1 仓库 / 文档 / Git / 进程 / 工具链 / 网络

| 项 | 实测事实 |
| --- | --- |
| Git | `HEAD = 3173ee8 docs: 补充 P0-03 Git 基线已完成记录`；`git status --short` **130 行**（含后端 R 阶段改动、`?? plan.md`、`?? doc/2026-12-16|17|18/`、`?? caspUniapp/project.config.json`、`?? caspUniapp/project.private.config.json`）；`target/` 被 `.gitignore` 忽略 |
| 后端进程/端口 | **8101 无 LISTENING**（应用已停）；MySQL `3306/33060` LISTENING（PID 8016）；Redis `6379` LISTENING（PID 28424）；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B @2026-12-18 14:04:36 |
| JDK | `C:\Users\joel\.jdks\corretto-1.8.0_514`（Corretto 8u514）可用 |
| DB / Redis 客户端 | `mysql.exe` = `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe`（`--login-path=casp` **可用**，已实测 `SELECT 1`）；`redis-cli.exe` = `D:\dev-env\redis\redis-cli.exe` |
| Node 工具链 | `node v24.23.0`（PATH 首位 `C:\Program Files\Volta\node.exe`）、`npm 11.21.3`、`pnpm 8.15.9`；`npm config get registry = https://registry.npmjs.org/` |
| 前端 IDE / 小程序工具 | HBuilderX 已装 `D:\HBuilderX`（含 `plugins/uniapp-cli-vite` v5.33.2026102116.3435）；微信开发者工具已装 `C:\Program Files (x86)\Tencent\微信web开发者工具`（含 `cli.bat`） |
| 网络 | **GitHub 不可达**（`curl` exit 6 / HTTP 000，`api.github.com` 与 `raw.githubusercontent.com` 均失败）；Gitee `dcloud/uni-preset-vue3` 返回 404；**npm registry 可达**（`npm view` 正常）；`registry.npmmirror.com` HTTP 200 |
| npm 包事实 | `@dcloudio/uni-preset-vite`、`@dcloudio/uni-preset-vue3`、`@dcloudio/uni-cli` 均 **404**；`@dcloudio/*` 的 `vue3` dist-tag = `3.0.0-alpha-5040120261218001`、`latest` = `2.0.2-5030920261208001`（Vue2 线）；`@dcloudio/vite-plugin-uni@vue3` 的 **peer 为 `vite 5.2.8`（精确）**；`@dcloudio/types` 最新 `3.4.32`；`openapi-typescript-codegen` 最新 `0.32.0`（F1 用）；`create-uni-app@0.0.19` 为第三方，**不采用** |
| 版本存在性核验 | `3.0.0-alpha-5020720260921001`（uni-app / vite-plugin-uni / uni-h5 / uni-mp-weixin / uni-components）、`vue 3.4.21`、`vite 5.2.8`、`vue-i18n 9.1.9`、`pinia 2.1.7`、`sass 1.77.8`、`vue-tsc 2.0.29`、`typescript 5.4.5` 全部 `npm view` 命中 |
| 文档 | 根 plan v3.2（48,394 B）；[前端开发文档 v1.0](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md)（49,611 B，§10 仍为 hey-api）；`doc/2026-12-18/` 现有 R7/R8/R9 三件套 + 备份总纲；`target/r9-http/` 82 个文件 |

### 2.2 库表与数据实测（只读，`mysql --login-path=casp casp_db`）

- 9 张表：`activity`、`activity_category`、`activity_check_in`、`activity_feedback`、`activity_sign_up`、`notification`、`operation_log`、`student_credit_record`、`user`。
- 活跃计数（`deleteTime IS NULL`，`operation_log` 无逻辑删除）：

| 表 | 活跃数 | 备注 |
| --- | --- | --- |
| `user` | **4** | 保留账号 id=1 `admin`（userRole=admin，studentNo=000000）、id=2 `2023010101`（user）、id=4 `r2stu01`（R3S01）、id=5 `r2stu02`（R3S02）；三列 openid（mini/union/mp）均为 NULL |
| `activity` | **2** | id=1「2026 春季校园科技讲座」status=3、organizerId=1、max=200、current=0；id=2「校园环保志愿服务」status=0、organizerId=1、max=50、current=0 |
| `activity_category` | **5** | 种子分类 |
| `activity_sign_up` / `activity_check_in` / `student_credit_record` / `activity_feedback` | **0 / 0 / 0 / 0** | 干净 |
| `notification` | **426** | 与 R9 终态一致 |
| `operation_log` | **441** | R9 build 记录终态 437，**现为 441（+4，R9 之后产生）**；本轮不追溯、不修改，作为 F0 入口基线 |
| Redis | db2 `DBSIZE=0`、db1 `DBSIZE=0` | `casp:*` 键扫描 0 命中 |

### 2.3 前端工程现状盘点（`caspUniapp/`）

| 文件 | 现状 | F0 处置 |
| --- | --- | --- |
| `main.js` | Vue3 `createSSRApp` + `#ifndef VUE3` 旧分支（引用 `uni.promisify.adaptor`） | 迁 `src/main.ts`，只保留 Vue3 分支 |
| `App.vue` / `pages.json` / `manifest.json` / `uni.scss` / `pages/index/index.vue` / `static/logo.png` | HBuilderX 工程根目录结构；`manifest.json` 声明 `vueVersion: 3`，`mp-weixin.appid` **为空** | 迁 `src/`（`pages.json`/`manifest.json` 内容不改，appid 见 D-7） |
| `index.html` | 引用 `/main.js` | 改为 `/src/main.ts`（H5 入口） |
| `uni.promisify.adaptor.js` | 仅 Vue2 分支引用 | D-2 默认删除（记录） |
| `.editorconfig` / `.gitignore`（`unpackage/`、`.DS_Store`、`.hbuilderx/`） | 现有 | `.gitignore` 追加 `node_modules/`、`dist/`、`.env*.local` |
| `project.config.json`（**未跟踪**） | `appid = wx2a05810a17a69f38`，`setting.urlCheck=false` | 不作为 appid 结论（D-7）；本地开发工具配置 |
| `project.private.config.json`（**未跟踪**） | `libVersion 3.18.3`、`setting.urlCheck=true` | D-6 允许调整 `urlCheck` 以便模拟器访问 localhost（记录证据） |
| `unpackage/dist/dev/mp-weixin/` | HBuilderX 历史产物，其 `project.config.json` 的 appid 为 `wxb777aa786d0e9363`（与根 `project.config.json` 不一致） | **原样保留、不手改**；CLI 产物另落 `dist/` |
| 无 `package.json` / `tsconfig.json` / `vite.config.*` / `.env*` / `src/` | — | F0 新建 |

### 2.4 上游交接逐条接收与裁决

| 上游结论 | F0 接收口径 |
| --- | --- |
| 65 业务端点 / 67 api-docs 键 / Swagger 2.0（`/api/v2/api-docs`） | F0 只用 2 个端点（`/activityCategory/list`、`/user/get/login`）+ 登录/登出；接口生成留 F1 |
| 鉴权双通道，小程序仅 `X-Login-Token` | F0 请求层**只实现 token 头**，不依赖 Cookie/Session |
| `Long`→string、日期 `yyyy-MM-dd HH:mm:ss` | F0 手写最小类型按此约定；F1 由生成物校验 |
| 导出为 POST 二进制、`uni.downloadFile` 不适用（DV-FE-01） | F0 **不实现**导出，仅在 `http.ts` 预留 `responseType` 参数 |
| COS 未打通（上传 `50000`）、生产缺 COS env 不 fail-fast（DV-R9-07） | F0 不涉及上传；不改后端配置 |
| 小程序开关默认关闭（`casp.wx.enabled=false`）、手机号正向未联调、隐私协议未声明 | F0 **不启小程序开关**、不碰 `/wx/**` |
| TD-21（真实微信联调）已关闭 | F0 不重复联调；F2 沿用既有结论 |
| 前端开发文档 §10 仍写 hey-api | D-14：F0 不改，F1 回写 |

---

## 3. 技术方案

### 3.1 工程形态与目录（F0 落地范围）

```
caspUniapp/
├── index.html                 # 改：<script type="module" src="/src/main.ts">
├── package.json               # 新增：依赖矩阵 + 双端脚本
├── tsconfig.json              # 新增：strict + @dcloudio/types + vite/client
├── vite.config.ts             # 新增：plugins: [uni()]
├── .env.development           # 新增：二维 baseURL（dev）
├── .env.production            # 新增：二维 baseURL（prod 占位）
├── .gitignore                 # 改：追加 node_modules/ dist/ .env*.local
├── src/
│   ├── main.ts                # 由 main.js 迁移（仅 Vue3 分支）
│   ├── App.vue                # 迁移（内容不改）
│   ├── pages.json             # 迁移（内容不改）
│   ├── manifest.json          # 迁移（内容不改，appid 见 D-7）
│   ├── uni.scss               # 迁移（内容不改）
│   ├── env.d.ts               # 新增：vite/client + @dcloudio/types + ImportMetaEnv 声明
│   ├── api/
│   │   ├── base-url.ts        # 新增：条件编译二维 baseURL
│   │   ├── http.ts            # 新增：uni.request 封装
│   │   ├── token.ts           # 新增：tokenStore
│   │   └── types.ts           # 新增：BaseResponse / PageResult / ApiError（手写最小集）
│   ├── utils/
│   │   └── notify.ts          # 新增：统一错误/成功提示
│   ├── pages/index/index.vue  # 改造为联调探针页
│   └── static/logo.png        # 迁移
├── unpackage/                 # 保持不动（HBuilderX 历史产物）
└── dist/                      # CLI 产物（build 后生成，已 gitignore）
```

> F0 **不预建**空目录（`stores/`、`components/`、`pages-admin/`、`api/modules/` 属 F1–F4）。

### 3.2 依赖矩阵与版本锁定（D-1/D-4）

```jsonc
// package.json 关键片段（版本以 HBuilderX uniapp-cli-vite v5.33.2026102116.3435 矩阵为基准）
"dependencies": {
  "@dcloudio/uni-app": "3.0.0-alpha-5020720260921001",
  "@dcloudio/uni-components": "3.0.0-alpha-5020720260921001",
  "@dcloudio/uni-h5": "3.0.0-alpha-5020720260921001",
  "@dcloudio/uni-mp-weixin": "3.0.0-alpha-5020720260921001",
  "vue": "3.4.21",
  "vue-i18n": "9.1.9"
},
"devDependencies": {
  "@dcloudio/types": "^3.4.8",
  "@dcloudio/vite-plugin-uni": "3.0.0-alpha-5020720260921001",
  "sass": "1.77.8",
  "typescript": "5.4.5",
  "vite": "5.2.8",
  "vue-tsc": "2.0.29"
}
```

约束：
- **版本一律精确锁定**（`@dcloudio/*` 必须同版本；`vite` 必须 `5.2.8`，为 `vite-plugin-uni` 的 peer 精确值），禁止 `latest`/范围漂移。
- 仅安装 H5 + mp-weixin 两端所需包（不装 harmony/app-plus/其他小程序平台）。
- `sass` 固定 1.77.x：vite 5.2.8 走 legacy JS API，新版 sass 会打印弃用告警（执行期以实际告警为准，必要时调整）。
- 安装后必须记录 `package-lock.json` 与 `node_modules` 顶层包清单作为证据；`npm install` 失败按 §6 风险处置（切 npmmirror / 换 D-1 备选 B）。

### 3.3 npm scripts 与构建/运行命令

```jsonc
"scripts": {
  "dev:h5": "uni",
  "dev:mp-weixin": "uni -p mp-weixin",
  "build:h5": "uni build",
  "build:mp-weixin": "uni build -p mp-weixin",
  "type-check": "vue-tsc --noEmit"
}
```

- `uni` 可执行文件由 `@dcloudio/vite-plugin-uni` 提供；产物目录约定 `dist/dev/mp-weixin`、`dist/build/h5`、`dist/build/mp-weixin`（执行期以实际输出为准并记录）。
- H5 dev server 默认端口以 vite 默认为准（记录实际端口）；**不修改后端 CORS**（`allowedOriginPatterns("*")` + `allowCredentials(true)` 已满足）。
- H5 `publicPath`/路由模式（history vs hash）本阶段**不做决策**，沿用 uni 默认，登记为 §6.4 F6 待决项。

### 3.4 TypeScript 配置

- `tsconfig.json`：`strict: true`、`target/module` 走 ESNext、`moduleResolution` 与 `types: ["@dcloudio/types", "vite/client"]`、`paths: { "@/*": ["src/*"] }`、`skipLibCheck: true`、`include: ["src/**/*.ts", "src/**/*.d.ts", "src/**/*.vue", "vite.config.ts"]`（执行期以 `vue-tsc --noEmit` 0 error 为准，必要时微调）。
- `src/env.d.ts`：`/// <reference types="vite/client" />` + `/// <reference types="@dcloudio/types" />` + `ImportMetaEnv` 显式声明两个 `VITE_*` 键（**静态键名**，配合 D-5 禁动态键名）。
- 页面脚本统一 `<script setup lang="ts">`；探针页不使用 `any` 兜底（用 `unknown` + 收窄）。

### 3.5 `.env` 与 baseURL【端 × 环境】二维（D-5）

```dotenv
# .env.development
VITE_API_BASE_URL_H5=http://localhost:8101/api
VITE_API_BASE_URL_MP=http://localhost:8101/api

# .env.production（占位，F6 定域名）
VITE_API_BASE_URL_H5=https://<待定域名>/api
VITE_API_BASE_URL_MP=https://<待定域名>/api
```

```ts
// src/api/base-url.ts —— 条件编译静态引用，禁止 import.meta.env[动态键] 与 process.env
// #ifdef H5
export const BASE_URL = import.meta.env.VITE_API_BASE_URL_H5
// #endif
// #ifdef MP-WEIXIN
export const BASE_URL = import.meta.env.VITE_API_BASE_URL_MP
// #endif
```

> 若执行期发现 `.ts` 条件编译不生效，退回平台后缀文件方案（`base-url.h5.ts` / `base-url.mp-weixin.ts`）并在 build 记录偏差。`.env.development.local`（不入库）用于真机/局域网 IP 覆盖。

### 3.6 请求层骨架规格（D-11）

`src/api/types.ts`（手写最小集，F1 由生成物替换）：

```ts
export interface BaseResponse<T> { code: number; data: T; message: string }
export interface PageResult<T> { records: T[]; total: string; size: number; current: number; pages: number }
export class ApiError extends Error {
  constructor(public code: number, message: string) { super(message); this.name = 'ApiError' }
}
```

`src/api/token.ts`：`TOKEN_KEY = 'casp_login_token'`；`tokenStore.get()/set()/clear()` 走 `uni.getStorageSync/setStorageSync/removeStorageSync`（双端一致，不依赖 Cookie）。

`src/api/http.ts` 要点（**运行时唯一出口**，页面禁止直接 `uni.request`）：
1. `request<T>({ url, method='GET', data, header, responseType })`：`url` 为**不含 `/api` 前缀**的业务路径，拼接 `BASE_URL`。
2. 自动注入 `X-Login-Token`（token 存在时）与 `Content-Type: application/json`。
3. 成功判定以 `code === 0` 为准（不依赖 HTTP 状态码）；`code !== 0` → `reject(new ApiError(code, message))`。
4. `code === 40100` → `tokenStore.clear()` 后 reject，并由调用侧/探针页跳转或提示（F2 接入统一守卫）。
5. HTTP 非 200 或响应体非 `BaseResponse` 结构 → `ApiError(-1, '网络或响应异常（HTTP xxx）')`。
6. `responseType: 'arraybuffer'` 参数**仅预留**（导出/上传在 F3/F4 实现）。
7. `src/utils/notify.ts`：`errorToast(err)` 统一取 `ApiError.message`（后端中文 message）提示。

### 3.7 联调探针页规格（D-9）

`src/pages/index/index.vue`（改造现有模板页，不做美化）：
- 展示区：端类型（`#ifdef H5` / `#ifdef MP-WEIXIN` 文案）、`BASE_URL`、token 是否存在（**不显示 token 值**）、最近一次请求的 `code / message / data` 摘要（`data` 只显示条数或前若干字符，避免大 payload）。
- 操作区（按钮）：① 拉取分类 `GET /activityCategory/list`（匿名）；② 账号登录 `POST /user/login`（账号/口令输入框，成功后 `tokenStore.set`）；③ 当前用户 `GET /user/get/login`；④ 登出 `POST /user/logout`；⑤ 清 token。
- 覆盖验证：G-F0-2（匿名 `code=0`）、G-F0-3（token 注入 + `40100` 清 token）、G-F0-4（BASE_URL 显示）。

### 3.8 分端差异在 F0 的落点

| 能力 | F0 处理 |
| --- | --- |
| baseURL | 分端（条件编译 + 二维 env） |
| 网络请求 | 共用 `uni.request` 封装 |
| token 存取 | 共用 `uni.setStorageSync`（不依赖 Cookie/Session） |
| 二进制下载 / 上传 / 导出 | **不实现**（F3/F4） |
| `getPhoneNumber` / 合法域名 / 隐私协议 | **不涉及**（F2/F6） |
| H5 路由模式 / SPA fallback / `publicPath` | 沿用默认，登记 F6 |

---

## 4. 数据、一致性与清理方案

### 4.1 零 DDL / 零物理删除声明

本阶段**不改表结构、不执行 `sql/create_table.sql`、不执行 `DELETE`/`TRUNCATE`**；所有写操作仅来自后端接口（注册/登录/登出）。

### 4.2 写库与写缓存清单

| 动作 | 通道 | 写入 |
| --- | --- | --- |
| 注册 `fx` 账号 | `POST /api/user/register` | `user` +1 行；`operation_log` +1 行（CREATE） |
| 登录 | `POST /api/user/login` | `operation_log` +1 行（LOGIN）；Redis `casp:auth:token:{token}` +1 键（TTL 604800s） |
| 当前用户 | `GET /api/user/get/login` | 无写库（无审计注解） |
| 登出 | `POST /api/user/logout` | `operation_log` +1 行（LOGOUT）；Redis token 键被吊销 |
| 匿名分类 | `GET /api/activityCategory/list` | 无写库 |

> 口令/token/请求体只落 `target/fx-http/.work/`，**不入证据正文、不入文档**。

### 4.3 清理方案（阶段末执行）

1. `user` 逻辑删除（带主键 + 前缀 + `deleteTime IS NULL` 条件，先 SELECT 计数再执行并记录影响行数）：
   ```sql
   UPDATE user SET deleteTime = NOW()
   WHERE id = <fxId> AND userAccount LIKE 'fx%' AND deleteTime IS NULL;
   ```
2. Redis：显式 `DEL casp:auth:token:{token}`（若登出已吊销则核验键不存在），记录 `DBSIZE` 前后值；**禁止 `FLUSHDB`**。
3. `operation_log` **不清理**（只追加），在 build 记录本轮新增行数与终态计数。
4. 残留扫描（期望 0）：
   ```sql
   SELECT COUNT(*) FROM user WHERE deleteTime IS NULL AND userAccount LIKE 'fx%';
   ```

### 4.4 对账口径（Q1–Q3）

- **Q1 基线一致性**：清理后活跃计数必须回到入口基线 `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426`；`operation_log` 允许**只增不减**（记录 441 → 终态值）。
- **Q2 夹具残留**：`fx` 前缀活跃行 = 0（`user` 表）；物理行保留（`deleteTime` 已置）。
- **Q3 缓存与环境**：Redis db2 `DBSIZE=0`；8101 无 LISTENING；3306/6379 存活；保留账号 id=1/2/4/5 字段未变（抽验 `userRole`/`studentNo`/openid 三列）。

---

## 5. 测试与取证计划

### 5.1 自动化验证形态

F0 **不引入测试框架**（D-4）；验证 = `type-check` + 双端 `build` + 运行态取证（curl / 浏览器 / 开发者工具模拟器）。所有命令与日志落 `target/fx-http/`。

### 5.2 T-F0 用例表

| 编号 | 场景 | 前置 | 请求/动作 | 期望 |
| --- | --- | --- | --- | --- |
| **T-F0-00** | 环境与基线快照 | — | node/npm/registry、8101、DB 计数、Redis `DBSIZE` | 与 §2 一致，落 `F0-T00-baseline.txt` |
| **T-F0-01** | 依赖安装 | 骨架已建 | `npm install` | 退出码 0；`package-lock.json` 生成；记录顶层包清单与告警 |
| **T-F0-02** | 类型检查 | T-01 | `npm run type-check` | 0 error |
| **T-F0-03** | H5 构建 | T-01 | `npm run build:h5` | 成功；记录 `dist/build/h5` 文件数/字节 |
| **T-F0-04** | 小程序构建 | T-01 | `npm run build:mp-weixin` | 成功；记录 `dist/build/mp-weixin` 文件数/字节（含 `app.json`/`project.config.json`） |
| **T-F0-05** | 后端可用性 + 匿名端点 | jar 启动（dev） | `curl.exe http://localhost:8101/api/activityCategory/list`；`curl.exe .../v2/api-docs` | `code=0`；api-docs `paths` 键数 = **67**（独立验算，后端零改动） |
| **T-F0-06** | H5 运行态匿名调通 | `dev:h5` + jar | 浏览器打开探针页 → 点「拉取分类」 | 页面显示 `code=0` 与分类条数；截图 |
| **T-F0-07** | token 注入 | 注册 `fx` 账号 | 页面登录 → 点「当前用户」；同时 curl 带 `X-Login-Token` 调 `/user/get/login` | 两路均 `code=0`，返回 `LoginUserVO`（不含 token 字段值） |
| **T-F0-08** | `40100` 处理 | T-07 | ① 无 token 调 `/user/get/login`；② 登出后用旧 token 调同一端点 | 均 `code=40100`；页面 token 被清空并提示后端 message |
| **T-F0-09** | 小程序 `.env` 注入 | `dev:mp-weixin` 产物 + 开发者工具（关闭合法域名校验） | 模拟器打开探针页 → 点「拉取分类」 | 页面显示 `BASE_URL` 与 `code=0`；截图 + console 记录（**真机口径见 D-6**） |
| **T-F0-10** | `process.env` 扫描 | — | 排除 `node_modules/`、`dist/`、`unpackage/` 全量检索 | 命中 0 |
| **T-F0-11** | 清理与对账 | 上述完成 | §4.3 清理 + Q1–Q3 | `fx` 残留 0；基线计数一致；`operation_log` 只增 |
| **T-F0-12** | 收尾 | — | 停 jar、`netstat` 查 8101、删除 `.work/` 凭据文件并复扫 | 8101 FREE；3306/6379 存活；token/口令字面值 0 命中 |

### 5.3 独立验算

- api-docs `paths` 键数（`jq`/脚本计数）= 67，证明后端零改动。
- DB 计数前后对比（§4.4 Q1）与 `fx` 残留扫描（Q2）。
- 产物清单：双端 `dist` 文件数与总字节（记录实际值）。
- `process.env` 与 token/口令字面值全仓复扫。

---

## 6. 风险、回滚与偏差管理

### 6.1 风险与缓解

| 风险 | 影响 | 缓解 |
| --- | --- | --- |
| **GitHub 不可达 + 官方模板非 npm 包** | 无法用 `degit`/模板拉取脚手架 | D-1：手工骨架 + HBuilderX 已验证版本矩阵；执行期逐包 `npm view` 校验，失败切 npmmirror 或备选 B（`vue3` dist-tag） |
| **Node 24 与 vite 5.2.8 兼容性未验证** | 安装/构建失败 | D-3：先实测；失败用 `volta run --node 20`（不改 `package.json`），记录实际 Node 版本 |
| **`@dcloudio/*` 版本必须全量一致、vite 必须 5.2.8** | 版本漂移导致编译异常 | 精确锁定版本 + 安装后核对 `node_modules/@dcloudio/*` 版本一致；禁止 `npm update` |
| **`sass` 与 vite 5 legacy API 告警** | 噪音/潜在失败 | 固定 `sass 1.77.8`；如仍异常按实际告警调整并登记 DV |
| **`.ts` 条件编译未生效** | baseURL 取错端 | §3.5 备选：平台后缀文件方案；F0 门禁含小程序侧 BASE_URL 显示验证 |
| **`urlCheck: true` 拦截 localhost** | 模拟器请求失败 | D-6：调整未跟踪的 `project.private.config.json`（记录证据）；不作为 appid/域名结论 |
| **真机条件不具备** | G-F0-4 无法完全达成 | D-6：模拟器达成 + 真机待补，如实标注并由用户裁决是否放行 F1 |
| **appid 三处不一致** | 误用错误 appid | D-7：F0 不写入 manifest appid，登记为 §6.3 前置 |
| **HBuilderX 与 CLI 双编译器并存** | 版本/产物混淆 | F0 只用 CLI 产物（`dist/`）；`unpackage/` 冻结不动；build 记录两端编译器版本 |
| **误触后端证据/环境** | `target/r9-http` 丢失、MySQL/Redis 中断 | D-12/D-15：不跑 `mvn clean`、不重新打包、不停 MySQL/Redis；只启停自建 jar |
| **口令/token 泄漏** | 安全问题 | D-8/D-13：仅存 `.work/`，收尾删除 + 复扫；文档只写机制 |
| **范围膨胀**（提前做 F1/F2/F3 内容） | 阶段拖期、门禁失焦 | D-15 + §1.3；task 阶段逐条对照 |

### 6.2 回滚点

- **前端**：本轮不 `git commit`；`caspUniapp/` 现有文件均被 git 跟踪或可从磁盘恢复，迁移属「移动/改写」，回滚 = 手工还原文件位置与内容（`unpackage/` 从未改动）。
- **数据库**：仅 `fx` 账号逻辑删除（`deleteTime` 置值，物理行保留），无需物理回滚；`operation_log` 只追加不可回滚（记录增量）。
- **缓存**：Redis 仅显式 `DEL` 本轮 token 键。
- **进程**：自建 jar 用 `StopCommand` 停止；MySQL/Redis 不动。

### 6.3 偏差通道

实现期发现的问题统一编号 `DV-F0-NN`，登记在 build §9（现象/证据 → 根因 → 修改文件与行为 → 回归与未重放边界），必要时回写根 plan §2.3/§12。典型预留：条件编译方案变更、Node 版本降级、依赖版本调整、`urlCheck` 调整、真机未验证边界。

---

## 7. 验收命令与证据清单

> 每个新 Shell 环境不持久；JDK 需显式指定，npm 命令在 `caspUniapp/` 下执行。

```powershell
# 环境与基线
node -v; npm -v; npm config get registry
netstat -ano | Select-String ":8101"
& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" --login-path=casp casp_db -e "<§2.2 计数 SQL>"
& "D:\dev-env\redis\redis-cli.exe" -n 2 DBSIZE

# 前端工程（在 caspUniapp/ 下）
npm install                       # 日志 target/fx-http/F0-T01-npm-install.log
npm run type-check                # F0-T02-type-check.log
npm run build:h5                  # F0-T03-build-h5.log
npm run build:mp-weixin           # F0-T04-build-mp-weixin.log
npm run dev:h5                    # 后台运行，记录端口与日志

# 后端（不重新打包）
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar   # 后台启动，记录 PID/日志
curl.exe -s http://localhost:8101/api/activityCategory/list
curl.exe -s http://localhost:8101/api/v2/api-docs      # 统计 paths 键数 = 67

# 收尾
# StopCommand 停 jar → netstat 确认 8101 FREE → 清理 SQL/Redis → 删除 target/fx-http/.work/ → 复扫
```

证据目录：`target/fx-http/`（`F0-Txx-*` 命名，含端类型 `h5`/`mp-weixin`）；凭据类文件仅在 `target/fx-http/.work/` 且收尾删除。

---

## 8. 对 F1（接口层生成）的交接备忘（plan 预判，build 定稿）

1. **生成输入**：`http://localhost:8101/api/v2/api-docs`（Swagger 2.0，67 个 `paths` 键 / 65 业务端点）；工具 `openapi-typescript-codegen@0.32.0`（原生吃 v2，无需 swagger2openapi）。
2. **生成物纪律**：只采用生成的 models 类型，**不调用内置 services/core**；运行时继续走 `src/api/http.ts`；`src/api/types.ts` 手写最小类型在 F1 被生成物替换。
3. **F1 必须核验**：`$ref`/`allOf` 平铺、`Long`→`string`、日期为 `string`（非 `Date`）、`Page«FeedbackVO»` 继承模型字段无丢失与模型名无异常。
4. **文档回写**：《前端开发文档》§10（hey-api → openapi-typescript-codegen）与 §10.3 结论；根 plan §4 F1 门禁同步。
5. **F0 遗留待办**：小程序 appid 确认（D-7）、真机 `.env` 验证（D-6）、H5 路由模式与 `publicPath`（§6.4 F6）、Pinia 是否引入（F2）。
6. **可复用资产**：`http.ts`/`token.ts`/`base-url.ts`/`notify.ts`、探针页、`.env` 二维约定、`target/fx-http/` 证据规范、`fx` 夹具与清理 SQL 范式。
