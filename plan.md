
# 校园活动服务平台 · 前端编写与前后端联调总体方案（H5 + 微信小程序双端上线）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | **v3.5**（F2 鉴权与登录完成；在 v3.4 基础上记录用户态 store/守卫/登录页落地、G-F2 门禁结论〔G-F2-2 条件达成、真实 code 顺延 F6〕与 F3 入口） |
| 更新日期 | 2026-12-21 |
| 本期目标端 | **H5 + 微信小程序双端同时交付**（App 暂不列入本期） |
| 工程路径 | `d:\Code\campus-activity-service-platform` |
| 原总纲备份 | `doc/2026-12-18/plan-root-v2.9.2-backup.md`（118,530 B，457 行，SHA256 `84C456BF75AFFB010A69C636654ADD3486D60BE3C4C614DD1FC6AD42F0B18873`，内容为 R0–R9 十阶段总纲 + 技术债 + 门禁 G10） |
| 后端基线 | JDK 1.8（Corretto 8u514）· Spring Boot 2.7.2 · MyBatis-Plus 3.5.2 · MySQL 8.0.46（3306）· Redis 5.0.14.1（6379；dev db2 / prod db1）· 端口 `8101` · context-path `/api` · 业务接口 **65 个** · knife4j（`knife4j-openapi2-spring-boot-starter`，**Swagger 2.0**）· R9 门禁 **G10 条件通过**（TD-21 真实微信联调已关闭） |
| 前端基线 | `caspUniapp/`：**F0 已重建为 Vite/CLI 工程**（`@dcloudio/* 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、TS strict、`npm` 脚本 `dev:h5`/`dev:mp-weixin`/`build:h5`/`build:mp-weixin`/`type-check`）；**F1 已落地接口层**：`openapi-typescript-codegen@0.32.0`（devDependency）+ `npm run gen:api`（Swagger 2.0 直吃 + int64→string 归一化）、`src/api/generated`（103 models-only）、`src/api/modules/*`（65 端点）+ `src/api/index.ts`；**F2 已落地鉴权层**：`src/stores/user.ts`（轻量 reactive 单例，不引入 Pinia）+ `src/utils/auth.ts`（守卫/40100/40330/40331/40337 分码）+ `src/pages/{login,wx-login,mine}/index.vue`；`src/api/http.ts`（token 注入/解包/40100 + requestBinary）+ `token.ts` + `base-url.ts`（二维 `.env`）+ `utils/notify.ts` + 探针页 `src/pages/index/index.vue`；`src/manifest.json` 的 `mp-weixin.appid` 仍为空（D-7 待账号方确认）；`unpackage/` 历史产物保留不动；`project.config.json`（未跟踪）appid `wx2a05810a17a69f38` |
| 当前阶段 | **F0 已完成**（2026-12-21；G-F0-1/2/3/5/6 达成，G-F0-4 用户裁决放行真机部分、并入 F6 门禁）；**F1 已完成**（2026-12-21；G-F1-1～5 全部达成）；**F2 已完成**（2026-12-21；G-F2-1/3/4/5 达成、G-F2-2 条件达成〔stub 契约层全绿 + 真实 code 顺延 F6〕）；**F3 学生端核心业务待启动** |
| 关联文档 | [前端开发文档](doc/2026-12-18/前端开发文档.md)（接口事实、鉴权、错误码、openapi-typescript-codegen 接入〔§10 已回写〕、代码生成器规范）· [F0 build](doc/2026-12-18/F0-frontend-scaffold-16-26-41-build.md)（F0 三件套与证据）· [F1 plan/task/build](doc/2026-12-21/F1-api-layer-09-00-43-*)（F1 三件套：生成流水线、门禁证据、偏差 DV-F1-01～03）· [F2 plan/task/build](doc/2026-12-21/F2-auth-login-09-47-04-*)（F2 三件套：store/守卫/登录页、G-F2 门禁、偏差 DV-F2-01～04）· [R9 build](doc/2026-12-18/R9-delivery-11-24-30-build.md)（发布/回滚手册、65 端点矩阵、取证）· `target/r9-http/`、`target/fx-http/`（R9 / F0+F1 证据） |

---

## 0. 文档定位与使用方式

1. 本文件是**前端双端（H5 + 微信小程序）编写与前后端联调的唯一总纲**：阶段划分、门禁、联调流程、风险与红线均以本文为准。
2. **双端口径原则**（本期核心，贯穿全文）：H5 与微信小程序是两套运行时能力集，凡依赖浏览器独有 API（`fetch`/`XHR`/`document`/`Blob`/`Cookie`/`CORS`/`process`）的方案一律标注「仅 H5」；凡依赖 `wx.*` 能力（`getFileSystemManager`/`openDocument`/`getPhoneNumber`/合法域名白名单/隐私协议）的方案一律标注「仅小程序」；公共层（类型生成、序列化契约、`uni.request` 封装、token store）双端共用，仅在运行时差异处用 uni-app 条件编译（`#ifdef H5` / `#ifdef MP-WEIXIN`）分叉。**H5 通过不等于小程序通过**，验收与发布按端分别判定。
3. **接口事实**（路径、字段、错误码、枚举、鉴权、序列化）以 [前端开发文档](doc/2026-12-18/前端开发文档.md) 与 knife4j 在线文档为准；本文不重复字段级细节。
4. **后端历史**（R0–R9 阶段、技术债 TD-01～TD-21、偏差 DV-R9-01～07、门禁 G10）见备份文件 `doc/2026-12-18/plan-root-v2.9.2-backup.md` 与 R9 三件套。
5. 变更必须回写本文 §12 变更记录；阶段推进需在 §10 进度看板更新状态并留存门禁证据。
6. 本方案遵循项目既有红线（见 §8.4），**不因前端阶段或双端而放宽**。

---

## 1. 目标与范围

### 1.1 目标

1. 交付可上线的 **uni-app（Vue3 + TypeScript）** 前端，**本期同时上线 H5 与微信小程序双端**（App 暂不列入），覆盖 65 个业务端点中前端所需能力，且双端各自达到可发布标准。
2. 建立 **knife4j（Swagger 2.0）→ openapi-typescript-codegen（原生吃 v2，仅采用生成的类型 models）** 的接口类型生成流水线，使前端接口层与后端契约自动同步，杜绝手写字段；生成物**只采用其中的类型声明（models），不使用其内置 services/core 运行时**（详见 §3.1、§3.2）。
3. 完成 **前后端联调与回归**（双端）：登录/鉴权、学生端核心业务、发起人与管理端能力、上传/导出、小程序登录绑定全链路；导出、鉴权通道、合法域名、隐私协议等按端分别验证。
4. 形成可复用的双端联调规范（环境、夹具、证据、缺陷分级、契约变更流程）与**分端上线检查单**。

### 1.2 范围内

- 前端工程化：重建为 **Vite/CLI 工程（`@dcloudio/uni-preset-vite`）**、TS、目录、环境变量、请求层、状态管理、错误处理、双端 build 脚本与 `publicPath` 差异。
- 接口层生成与封装（openapi-typescript-codegen 直接生成 Swagger 2.0 产物 + 仅取类型 models + `uni.request` 统一封装 + 业务 API 模块）。
- 页面与交互（双端）：登录/绑定、活动、分类、报名、签到、评价、学分、通知、看板、审计、用户管理、文件上传、Excel 导出。
- 联调：契约确认、夹具数据、冒烟与回归、缺陷闭环、证据留存，**双端分别取证**。
- 上线准备：**分端门禁** —— 小程序（合法域名、隐私协议、appid/secret、`CASP_WX_ENABLED`）、H5（SPA fallback、CORS 覆盖 H5 域名、`publicPath`/CDN）、共用（knife4j 鉴权、COS 注入）、发布与回滚配合。

### 1.3 范围外（需另立阶段或外部方操作）

- 后端新增/修改接口与表结构（**任何 DDL 必须单独评审**，见 §8.4）；「导出接口改 GET」本期仅登记为技术债，不在前端阶段实施（见 §8.1、§8.2）。
- COS 真实凭据申请与注入、微信公众平台（appid/secret、合法域名、隐私协议）配置 —— 需账号方操作。
- 生产部署与回滚执行：沿用 R9 build §13/§14 手册，由发布流程承接。
- 后端性能优化、TD-19/TD-20（唯一键/并发）专项：保持 OPEN，触发条件见备份总纲。
- **App 端**：本期不交付，仅保证接口层与封装为 App 预留复用空间。

---

## 2. 现状基线（事实，2026-12-18）

### 2.1 后端可用能力

| 项 | 事实 |
| --- | --- |
| 接口规模 | 65 个业务端点（12 个 Controller），另有非业务端点 `/api/v2/api-docs`、`/api/doc.html`、`/api/swagger-resources/**`、`/api/webjars/**`、公众号回调 `WxMpController`（`POST/GET /api/`、`GET /api/setMenu`） |
| 响应体 | 统一 `BaseResponse{code,data,message}`，`code=0` 成功；HTTP 状态通常仍为 200；导出接口成功时直接返回二进制流 |
| 序列化 | `Long/long` → **字符串**；`Date` → `yyyy-MM-dd HH:mm:ss`（GMT+8），**入参同样只接受该格式** |
| 分页 | 请求继承 `PageRequest{current=1,pageSize=10,sortField,sortOrder="ascend"}`；响应为 MyBatis-Plus `Page{records,total,size,current,pages}` |
| 鉴权 | 双通道：`X-Login-Token` 请求头（Redis `casp:auth:token:{token}`，TTL `casp.wx.token-ttl`=604800s）+ HttpSession 兜底（`JSESSIONID` 30 天）；未登录 `40100`、角色不足 `40101`；角色 `user`/`admin`/`ban`。**通道分端：小程序仅走 `X-Login-Token`（不依赖 cookie/session）；H5 可保留 Cookie 兜底（见 §3.3）** |
| 小程序 | 5 端点 `login/session/bind/phone/logout`；开关 `casp.wx.enabled` **默认 false → 40330**；`stub-enabled` 生产启用会拒绝启动；`code` 一次性（重放 `40331`）；绑定 10 分钟内最多失败 5 次、超限锁定 600s；`/wx/**` 不写审计 |
| 上传 | `POST /api/file/upload`，`multipart`：`file` + `biz`（`user_avatar`/`activity_cover`/`activity_feedback`）；头像 ≤1MB、后缀 `jpeg/jpg/svg/png/webp`；返回 `COS_HOST + 路径` |
| 导出 | `POST /api/activitySignUp/export`、`POST /api/studentCredit/export`：POST + JSON body → xlsx 二进制（EasyExcel），失败才返回 JSON。**双端落盘方式不同，见 §3.3** |
| CORS | `allowedOriginPatterns("*")` + `allowCredentials(true)` + 全方法/全头；token 拦截器排除文档路径。**CORS 仅对 H5（浏览器同源策略）生效；微信小程序不受 CORS 约束，靠微信公众平台合法域名白名单（见 §7）** |
| 文档 | dev：`http://localhost:8101/api/doc.html`；JSON：`http://localhost:8101/api/v2/api-docs`（**Swagger 2.0**）；生产 knife4j 开启 basic auth（`CASP_KNIFE4J_USERNAME/PASSWORD`） |

### 2.2 后端边界与缺陷（前端必须知晓）

1. **COS 未打通**：凭据已环境变量化（`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`），未注入真实凭据时上传返回 `code=50000`「上传失败」（非 50001）；`FileConstant.COS_HOST` 仍为占位 `https://yupi.icu`。
2. **生产缺 COS 环境变量不会 fail-fast**（占位符字面量，DV-R9-07）→ 发布清单必须显式包含 4 个变量。
3. **小程序手机号正向未联调**：`/wx/mini/phone`（`getPhoneNumber` 成功路径）未用真实 code 验证；login/session/bind/logout 已用真实凭据联调通过。**且 `getPhoneNumber` 需微信公众平台隐私协议声明作为上线硬前置（见 §6.3、§7）**。
4. **降序常量缺陷**：`CommonConstant.SORT_ORDER_DESC = " descend"`（带前导空格），排序需与后端确认取值。
5. **实体直出端点**（仅 admin）：`/user/get`、`/user/list/page`、`/activity/admin/list/page`、`/activityCategory/list/page`、`/operationLog/list/page` 返回实体（含管理字段），前端优先使用 VO 端点。
6. **评价公开分页**返回 `FeedbackPageVO`（继承 `Page<FeedbackVO>` + `avgScore/totalCount/scoreDistribution`），结构与普通分页不同；Swagger 2.0 常以 `Page«FeedbackVO»` 带书名号的泛型模型名出现，**接口生成阶段必须专门核验其 allOf 平铺后字段是否丢失、模型名是否异常（见 §4 F1 门禁）**。

### 2.3 前端现状与差距

| 能力 | 现状（2026-12-21 F0 后） | 目标（双端） |
| --- | --- | --- |
| 工程形态 | **Vite/CLI 工程已建成**（手工骨架，`package.json`/`tsconfig.json`/`vite.config.ts`/`src/`；GitHub 不可达未用官方模板，见 F0 build DV-F0-01） | **重建为 Vite/CLI 工程**（`@dcloudio/uni-preset-vite`），承载双端 build、TS、`.env`、构建期接口生成 |
| 依赖管理 | `package.json` + `package-lock.json`（`@dcloudio/* 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、TS 5.4.5、vue-tsc 2.0.29、sass 1.77.8）；脚本 `dev:h5`/`dev:mp-weixin`/`build:h5`/`build:mp-weixin`/`type-check` | npm 依赖 + 双端脚本（`dev:h5`/`build:h5`/`build:mp-weixin`/`gen:api` 等） |
| 语言 | TypeScript（`strict`）+ `@dcloudio/types`（`src/env.d.ts` 含 `*.vue` 模块声明）；`vue-tsc --noEmit` 0 error | TypeScript（`strict`）+ `@dcloudio/types` |
| 请求层 | `src/api/http.ts`（拼 BASE_URL、注入 `X-Login-Token`、`code===0` 解包、40100 清 token、`ApiError`）+ `token.ts`（`casp_login_token`）+ `utils/notify.ts`；`GET /activityCategory/list` 双端运行态 `code=0`；token 注入/40100 双端验证通过 | 统一 `uni.request` 封装（token 注入、`BaseResponse` 解包、错误码处理）——双端共用 |
| 接口类型 | **F1 已落地**：`openapi-typescript-codegen@0.32.0` + `gen:api`（Swagger 2.0 直吃 + int64→string 归一化 139 处）→ `src/api/generated`（103 models-only）；`src/api/modules/*`（65 端点）+ `index.ts`；`types.ts` 仅保留 `BaseResponse<T>`/`ApiError`（`PageResult` 已删）。两次生成 SHA256 一致、运行时关键字 0 命中 | openapi-typescript-codegen 生成（原生吃 Swagger 2.0），**仅取类型 models** 落 `src/api/generated` ✅ 已达成 |
| 鉴权 | **F2 已落地**：`tokenStore` + `40100` 清 token（`http.ts` 不改行为）+ `src/utils/auth.ts` 分码处理（40100/40101/40330/40331/40337）；`src/stores/user.ts` 轻量单例 + `App.vue onLaunch` 恢复；3 个登录/绑定/我的页 + 探针页入口；探针页登录/登出/当前用户保留；双端统一 `X-Login-Token`，零 cookie/session | token store + 40100 处理 + 路由守卫；**小程序仅 token，H5 可选 Cookie 兜底** + 小程序登录/绑定流程 ✅ 已达成（H5 不叠加 Cookie 兜底，与「推荐双端统一 token」一致） |
| 页面 | 联调探针页 `src/pages/index/index.vue`（端类型/BASE_URL/token/最近响应 + 5 操作）；业务页待 F2–F4 | 学生端 + 发起人/管理端页面（见附录 A），双端共用 |
| 环境配置 | `.env.development` / `.env.production`（`VITE_API_BASE_URL_H5`/`VITE_API_BASE_URL_MP` 二维）；`src/api/base-url.ts` 条件编译静态引用；工程内 `process.env` 0 命中；二维键探针实测两端各取本端键 | `.env`（`VITE_API_BASE_URL` 等）+ **baseURL 按【端 × 环境】二维配置** |
| 二进制下载 | 未实现（`http.ts` 仅预留 `responseType`），归 F3/F4 | **分端**：H5 Blob + a 标签下载；小程序 `getFileSystemManager` + `openDocument` |
| 小程序 | `mp-weixin.appid` 仍为空（三处不一致待账号方确认：manifest 空 / `project.config.json` `wx2a05810a17a69f38` / `unpackage` 产物 `wxb777aa786d0e9363`）；开发者工具模拟器已验证 `.env` 注入与匿名端点（真机待补） | appid/合法域名/隐私协议配置完成（小程序专属门禁，见 §6.3） |
| H5 部署 | 未决策（沿用 uni 默认，dev server `localhost:5173`）；SPA fallback/`publicPath` 归 F6 | 路由 history/hash + SPA fallback、`publicPath`/CDN（H5 专项，见 §6.4） |

### 2.4 联调环境基线

- 本地后端：`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（dev profile，端口 8101）；MySQL 3306、Redis 6379 均需保持存活（**禁止停止**）。
- 夹具数据约定：前端联调夹具统一使用 `fx`/`FX` 前缀（避免与 R9 历史证据的 `r9`/`R9` 混淆），测试完成后**仅逻辑删除**清理，并复核基线计数。
- 证据留存：联调证据统一放 `target/fx-http/`（与 `target/r9-http/` 分目录），记录请求/响应/账号/端点/时间/**端类型（h5|mp-weixin）**。

---

## 3. 总体技术方案

### 3.1 技术选型

| 层 | 选型 | 说明 |
| --- | --- | --- |
| 框架 | uni-app + Vue3（`createSSRApp`） | **本期重建为 Vite/CLI 工程**；HBuilderX 内置构建降为可选（理由见下「构建形态」）。 |
| 构建形态 | **CLI 为主：`@dcloudio/uni-preset-vite`（已决策）** | 双端产物、TS strict 链路、`.env` 注入、构建期接口生成均需 Vite/CLI 骨架才能确定跑通；`vite.config` 同时声明 `h5` 与 `mp-weixin` 两端 build 脚本，注意 H5 `publicPath` 与小程序目录差异。 |
| 语言 | TypeScript（`strict`） | 新增 `tsconfig.json`、`@dcloudio/types`。 |
| 接口类型 | `openapi-typescript-codegen` | 后端 knife4j 为 **Swagger 2.0（`/v2/api-docs`）**；openapi-typescript-codegen **原生内置 Swagger v2/v3 双解析器**，可直接吃 `/v2/api-docs`，**无需 swagger2openapi 转换**；产物 `src/api/generated`（禁止手改）。 |
| 生成物形态 | **仅采用生成的类型 models，不使用其内置运行时** | openapi-typescript-codegen 默认同时生成 models + services + core（axios/fetch/xhr 运行时），**小程序端 fetch/XHR 不可执行**；约定业务代码只 `import` 生成的 models 类型，不调用其内置 `ApiClient`/services，运行时统一走自研 `http.ts`。 |
| 传输层 | 自研 `uni.request` 封装（双端共用） | 小程序无 `fetch`/完整 XHR，H5 也走同一封装保证一致性；官方 client / 自定义 client 不采用。 |
| 状态 | Pinia（可选） | 用户态、token、未读数等跨页面状态。 |
| 样式/组件 | uni-ui 或项目自选 | 不引入与小程序不兼容的 Web 组件库。 |
| 环境 | `.env` + `import.meta.env.VITE_*`（编译期静态替换） | dev/test/prod 三套 baseURL，且按【端 × 环境】二维配置（见 §3.3-3a）。**禁用 `process.env`（小程序/App 无 process，真机报 `process is not defined`）；禁用动态键名 `import.meta.env[key]`。** |

### 3.2 分层与目录（建议）

```
caspUniapp/src/            # Vite/CLI 工程（@dcloudio/uni-preset-vite 重建）
├── api/
│   ├── generated/        # openapi-typescript-codegen 产物（只取类型 models，禁止手改；内置 services/core 不使用）
│   ├── http.ts           # uni.request 封装：token 注入、BaseResponse 解包、错误码、40100（双端共用运行时）
│   ├── modules/          # 业务 API 封装（user/activity/signup/checkin/credit/feedback/notification/dashboard/wx/file）
│   └── index.ts
├── stores/               # Pinia：user、token、notification 未读数
├── utils/                # 日期、格式化、错误提示、下载落盘（含 #ifdef 分端导出）
├── pages/                # 学生端页面
├── pages-admin/          # 发起人/管理端页面（可用分包）
├── components/
├── .env.*                # 按【端 × 环境】二维 baseURL
└── vite.config.ts        # 声明 h5 + mp-weixin 双端 build；构建期可挂 gen:api
```

### 3.3 关键约定（前端必须统一；标注分端处按 §0 原则二执行）

1. **ID 一律按 `string` 处理**（后端 `Long` 序列化为字符串），禁止 `Number(id)` 参与比较或存储。——双端一致。
2. **日期**：展示直接用后端字符串；提交必须 `yyyy-MM-dd HH:mm:ss`（不要传 ISO8601/时间戳）。——双端一致。**须确认生成器把日期字段生成为 `string` 而非原生 `Date`**，否则序列化会漂移成 ISO8601 违反本条（纳入 §4 F1 门禁）。
3. **3a baseURL 按【端 × 环境】二维配置**（新增）：用条件编译区分，H5 可用 `http://localhost:8101` 本地直连、线上 `https`；微信小程序必须 `https` 且加入合法域名白名单，**禁止 localhost**。**H5 通过不等于小程序通过**，F0 门禁须真机验证 `.env` 注入，不能只看 H5 编译通过。
4. **成功判定**：以 `code === 0` 为准，不依赖 HTTP 状态码；导出接口需先判 `Content-Type`。
5. **错误处理**：统一用后端 `message` 提示；`40100` → 清 token 并跳登录/重新 `wx.login`；`40101` → 隐藏入口并提示；`50002` → 退避重试；`40331` → 重新取 code。
6. **分页**：统一 `current/pageSize`（默认 1/10），列表组件复用同一分页 hook。
7. **上传**：`uni.uploadFile`，`name: 'file'`、`formData: { biz }`、带 `X-Login-Token`。——双端兼容；小程序需在合法域名配置 `uploadFile` 域名（见 §6.3）。
8. **导出（POST + JSON → xlsx 二进制）——双端分叉最大处，必须条件编译分端实现**：
   - **仅 H5**：`responseType: 'arraybuffer'` 取回后 `new Blob` + `URL.createObjectURL` + `a` 标签 `download` 触发浏览器下载，用户可下载后本地打开。
   - **仅小程序**：无 `Blob`/无 `document`，arraybuffer 只能经 `wx.getFileSystemManager().writeFile` 落盘到本地用户目录，再调 `wx.openDocument` 打开（对 xlsx 的支持依赖真机与基础库版本，**须真机实测**）；分享/转发是另一套 API，不等于「打开」。`uni.downloadFile` 仅支持 GET，当前导出为 POST，**不适用**。
   - 分端伪代码（写入 `utils/export.ts`，用 `#ifdef` 包裹）：

```js
// #ifdef MP-WEIXIN  —— 微信小程序导出（主路径）
const res = await uni.request({ url, method: "POST",
  header: { "X-Login-Token": token },
  data: body, responseType: "arraybuffer" })
if (!/spreadsheet|octet/.test(res.header["Content-Type"]))
  return toast(JSON.parse(utf8Decode(res.data)).message) // 失败返回的是 JSON
const fs = wx.getFileSystemManager()
const path = `${wx.env.USER_DATA_PATH}/report.xlsx`
fs.writeFileSync(path, res.data)
wx.openDocument({ filePath: path, fileType: "xlsx" }) // 真机验证

// #ifdef H5  —— 浏览器导出
const blob = new Blob([res.data],
  { type: "application/vnd.ms-excel" })
const a = document.createElement("a")
a.href = URL.createObjectURL(blob); a.download = "report.xlsx"
a.click(); URL.revokeObjectURL(a.href)
```

9. **token**：统一 `tokenStore`（`uni.setStorageSync`），请求层自动注入 `X-Login-Token`。**通道分端**：小程序链路**只走 `X-Login-Token` 请求头，不依赖 HttpSession/JSESSIONID**（小程序不自动管理 cookie，session 基本失效）；H5 可用 header，也可保留 Cookie 兜底（可 `localStorage` 持久化）。推荐双端统一以 token 为准，避免联调期误判登录态。
10. **生成物纪律**：生成目录不手改，且只 `import` 其中的类型 models；接口变更后重新执行 openapi-typescript-codegen 生成；业务封装只组装参数与复用类型，运行时一律走 `http.ts`（不调用生成物内置 services/core）。

---

## 3.4 H5 与微信小程序能力差异对照表（联调与验收判定基准）

> 凡「处理方式」列标注「分端」的，公共代码须用 `#ifdef` 分叉，禁止用单一实现通吃；标注「共用」的进公共层。

| 能力项 | H5 端 | 微信小程序端 | 处理方式 |
| --- | --- | --- | --- |
| 网络请求 | `uni.request` 可用（也有 fetch/XHR） | 仅 `uni.request`，无 fetch/完整 XHR | 统一 `uni.request`（共用） |
| 生成物运行时(axios/fetch/xhr) | 可运行 | 不可执行 | 只取 codegen 生成的 models 类型、不用内置 services/core（共用） |
| Cookie / Session | 可用 | 不自动管理，基本失效 | 只走 `X-Login-Token`（共用；H5 可叠加 Cookie 兜底） |
| CORS | 受同源策略约束 | 不受约束，靠域名白名单 | 后端配置仅影响 H5（分端） |
| 合法域名白名单 | 无需 | 必须登记 https 三类域名 | 仅小程序门禁（分端） |
| `process.env` | 存在 | 不存在，真机报错 | 禁用，用 `import.meta.env`（共用） |
| `import.meta.env` | 编译期静态替换 | 同左，但禁动态键名 | 编译期常量注入（共用） |
| 二进制下载落盘 | `Blob` + a 标签 download | `getFileSystemManager` + `openDocument` | `arraybuffer` + 条件编译（分端） |
| `uni.downloadFile` | 可用 | 可用但仅支持 GET | 导出为 POST 不适用（技术债） |
| `getPhoneNumber` | 不适用 | 需隐私协议 + 真机 code | 仅小程序门禁（分端） |
| 本地/localhost 直连 | 可 `http://localhost` | 不可，须 https 域名 | baseURL 分端（分端） |
| 路由 history fallback | 需 Nginx/后端配合 | 无此概念 | H5 专项（分端） |

---

## 4. 阶段划分与门禁（F0–F6，双端口径）

| 阶段 | 目标 | 关键任务 | 交付物 | 出口门禁（可验证，分端标注） |
| --- | --- | --- | --- | --- |
| **F0 工程化与联调基线** | 双端可开发、可联调 | 以 **Vite/CLI（`@dcloudio/uni-preset-vite`）重建** `caspUniapp`：`package.json`/`tsconfig`/`@dcloudio/types`；`vite.config` 声明 h5+mp-weixin 双端 build；目录与 `.env`（**baseURL 按端×环境二维**）；`http.ts` + `tokenStore` 骨架；统一错误提示；联调账号与 `fx` 夹具约定；`target/fx-http/` 证据目录（含端类型） | 可编译双端工程、请求层骨架、联调环境说明 | ① **双端均可编译运行**；② 调通 1 个匿名端点（`GET /activityCategory/list` → `code=0`）；③ token 注入与 `40100` 处理可用；④ **`.env` 注入在小程序真机验证生效**（不能只看 H5 编译通过）；⑤ 工程内无 `process.env` 引用 |
| **F1 接口层生成** | 类型与契约自动同步、双端可运行 | **直接用 openapi-typescript-codegen 吃 knife4j Swagger 2.0（`/v2/api-docs`）生成**（该工具原生支持 v2，去掉 swagger2openapi 转换环节，不再写「未知/失败再转」）；生成后验证 `$ref` 引用、`allOf` 平铺、`Long`/`Date` 的 format 标注不丢失；`BaseResponse`/`Page`/**`Page«VO»` 泛型继承**类型对齐；**只采用生成的 models 类型，不调用内置 services/core**；业务 API 模块封装 | `gen:api` 生成脚本（调 openapi-typescript-codegen，`--input` 指向 `/v2/api-docs`）、`src/api/generated`、API 模块 | ① 生成类型覆盖 65 端点；② 抽样 ≥5 端点与 knife4j 字段一致（尤其 `Long`→string、日期为 `string` 非 `Date`、分页结构）；③ **专门核验 `Page<FeedbackVO>` 等 allOf 平铺后字段无丢失、模型名无异常**；④ 生成命令可重复执行且产物不含 axios/fetch 运行时 |
| **F2 鉴权与登录** | 登录与会话全链路（分端） | 账号注册/登录/登出/当前用户；小程序 `wx.login` → `login` → `session` → `bind` → `logout`；**小程序仅 token（禁 cookie/session）**、H5 可选 Cookie 兜底；路由守卫与登录态恢复；`40100`/`40330`/`40331`/`40337` 处理 | 登录/绑定页、用户态 store、守卫 | ① 账号登录正向 + 错误密码负向；② 小程序真实 code 登录 `code=0`、同 code 重放 `40331`、绑定成功后会话 `needBind=false`、登出后旧 token `40100`；③ 开关关闭时 `40330` 提示正确；④ **小程序端确认登录态不依赖 cookie 亦正常** |
| **F3 学生端核心业务** | 学生可用闭环（双端） | 活动列表/详情（`registered` 标记）、报名/取消/我的报名、签到（动态码/扫码）、评价（提交/覆写 + 公开聚合 `FeedbackPageVO`）、学分（我的分页/汇总）、通知（分页/未读/已读/删除）、头像上传 | 学生端页面与交互 | ① 覆盖端点双端正向通过；② 关键负向通过（`40313` 已满、`40314` 重复报名、`40316` 重复签到、`40317` 错码、`40312` 非报名时间）；③ 上传在 COS 未配置时正确提示 `50000`；④ 头像上传双端可用（小程序 `uploadFile` 域名待 §6.3 就绪后复验） |
| **F4 发起人/管理端** | 管理与运营能力（双端） | 活动创建/编辑/审核/取消/统计/重算；报名审核与名单分页 + 导出；签到码、补签、作废；学分发放与导出；通知群发；看板（总览/趋势）；审计日志；用户管理（增删改查/封禁/重置密码） | 管理端页面（可分包） | ① 管理员正向通过；② 非管理员访问返回 `40101` 且入口隐藏；③ **导出分端达标：H5 触发浏览器下载并本地打开 xlsx；小程序 `writeFile` 落盘 + 真机 `openDocument` 成功打开**；④ 审计列表可用 |
| **F5 联调与回归** | 质量收敛（双端） | 全量端点冒烟（复用 R9 65 端点矩阵，分端取证）；小程序真机联调；H5 部署态联调；弱网/错误态/空态；并发与幂等抽测（报名/签到）；缺陷闭环；证据归档 | 冒烟报告（分端）、缺陷清单、证据包 | ① 冒烟清单 pass/fail 明确、无阻塞缺陷；② 回归用例双端全绿；③ 证据齐备（请求/响应/账号/时间/端类型） |
| **F6 上线准备** | **分端可发布** | 见 §6.3 小程序专属门禁 + §6.4 H5 专项 + 共用项（knife4j 鉴权、COS 注入、发布与回滚演练沿用 R9 §13/§14） | 分端上线检查单、发布与回滚记录 | ① **小程序门禁全绿（§6.3）；② H5 门禁全绿（§6.4）；③ 共用项达标**；④ `/file/upload` 正向成功；⑤ 回滚演练达标（接口级 <60s、应用级 ≤300s） |

> 阶段可并行：F1 与 F0 同步推进；F3/F4 可由不同人并行，但**共用 F1 的接口层**；F5 必须在 F3/F4 完成后进行。**双端共用一套代码（条件编译分叉），F6 按端分别验收、分别发布。**
>
> **F0 执行注记（2026-12-21，详见 [F0 build](doc/2026-12-18/F0-frontend-scaffold-16-26-41-build.md)）**：① 脚手架因 GitHub 不可达/官方模板非 npm 包改为手工 Vite/CLI 骨架 + 本机 HBuilderX 依赖矩阵（DV-F0-01/02）；② G-F0-1/2/3/5/6 **达成**，G-F0-4 原为「模拟器达成、真机待补」，**用户 2026-12-21 裁决放行真机部分**，真机 `.env` 验证并入 §6.3 F6 门禁；③ 偏差 DV-F0-01～09（Redis 启动、TS `.vue` 声明、条件编译写法、`process.env` 注释、模拟器自动化方式、凭据内存处理、H5 截图边界等）；④ 未 commit、后端零改动。

> **F1 执行注记（2026-12-21，详见 [F1 build](doc/2026-12-21/F1-api-layer-09-00-43-build.md)）**：① `openapi-typescript-codegen@0.32.0` 直吃 Swagger 2.0（去掉 swagger2openapi 转换），`gen:api` 前置 int64→string 归一化（139 处），产物仅 103 models（无 services/core）；② `src/api/generated` + `src/api/modules/*`（65 端点）+ `index.ts` 落地，`types.ts` 删除手写 `PageResult`；③ G-F1-1～5 **全部达成**（覆盖 65 / 抽样 8 端点 DIFF=0 / `Page«FeedbackVO»` 泛型无丢失 / 两次生成 SHA256 一致 / type-check 0 error + 双端 build + process.env 0 命中）；④ 偏差 DV-F1-01（Redis MISCONF 运行时解除）、DV-F1-02（注册/登录 API 被安全钩子拦截 → 经用户批准 SQL 夹具 + Redis 令牌抽样）、DV-F1-03（int64 改写计数口径差异）；⑤ 后端零改动、DB 基线复核一致、未 commit。

> **F2 执行注记（2026-12-21，详见 [F2 build](doc/2026-12-21/F2-auth-login-09-47-04-build.md)）**：① `src/stores/user.ts`（轻量 reactive 单例，不引入 Pinia）+ `src/utils/auth.ts`（守卫/40100/40330/40331/40337 分码）+ `App.vue onLaunch` 恢复 + 3 页（login/wx-login/mine）+ 探针页入口；② G-F2-1/3/4/5 **达成**（账号登录正向/负向、无 cookie、守卫恢复、type-check 0 error + 双端 build + generated 未改）；**G-F2-2 条件达成**（stub 契约层 8 步全绿 + MP 模拟器页面渲染，真实 code 前端补测顺延 F6，继承 R9 T-DL16）；③ 偏差 DV-F2-01（Redis 后台重启）、DV-F2-02（needBind 依赖 studentNo 的夹具修正）、DV-F2-03（MP 模拟器 stub code 格式 + `<script setup>` 读数限制 → 端到端未走通）、DV-F2-04（app 日志密文脱敏）；④ 后端零改动、DB 基线一致、fx/wx 夹具逻辑删除 + Redis 显式 DEL、未 commit。

---

## 5. 前后端联调方案

### 5.1 环境矩阵

| 环境 | H5 Base URL | 小程序 Base URL | 关键配置 | 注意事项 |
| --- | --- | --- | --- | --- |
| dev（本地） | `http://localhost:8101/api` | 不可直连 localhost（真机需 https 域名/内网穿透） | 默认 profile；`casp.wx.enabled=false`（小程序联调需 `CASP_WX_ENABLED=true`）；COS 未注入 | 本地 MySQL/Redis 必须存活；禁止执行 DDL/物理删除 |
| test | `http://<test-host>/api` | `https://<test-host>/api` | `application-test.yml`：DB/COS 全部走环境变量 | 需注入 `CASP_DB_*`、`CASP_COS_*`；小程序须 https 且登记合法域名 |
| prod | `https://<待定域名>/api` | `https://<待定域名>/api` | `application-prod.yml`：DB/Redis/COS/knife4j/wx 全部环境变量 | 域名未定；knife4j basic auth；**禁止 `CASP_WX_STUB_ENABLED=true`**；缺 COS env 不 fail-fast（DV-R9-07）；H5 CORS 须覆盖实际域名；小程序须登记合法域名 |

### 5.2 联调前置条件（后端侧 + 分端）

1. 服务可访问：`GET /api/activityCategory/list` 返回 `code=0`。
2. 小程序联调：`CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=false`、`WX_MINI_APPID`/`WX_MINI_SECRET` 注入；微信公众平台配置合法域名与**隐私协议**。
3. 上传联调：注入 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`，并替换 `FileConstant.COS_HOST`（否则返回 URL 不可访问）。
4. 账号准备：至少 1 个 `admin` 账号 + 若干 `user` 账号（学号/密码可用于小程序绑定）；**禁止修改保留账号 id=1/2/4/5**。
5. 文档可访问：dev 直接打开 `/api/doc.html`；prod 需 basic auth 凭据。
6. **手机号能力上线前置**：`getPhoneNumber` 须在微信公众平台声明隐私协议并在小程序端处理授权弹窗，配合真实 code 补测，未满足前隐藏入口（见 §6.3）。

### 5.3 联调流程（单接口/单页面，双端）

1. **契约确认**：knife4j 核对路径、字段、枚举、权限、错误码。
2. **类型生成**：执行 openapi-typescript-codegen 生成（原生吃 `/v2/api-docs`）→ 仅取类型 models → 业务 API 模块封装（运行时走 `http.ts`）。
3. **页面实现**：按 §3.3 约定实现，**分端差异处用 `#ifdef`**，空态/错误态/加载态齐全。
4. **自测**：本地用真实请求验证正向 + 至少 1 个负向；**导出、上传等分端项双端各验一次**。
5. **联调记录**：在 `target/fx-http/` 留存请求/响应/账号/端点/时间/**端类型**；敏感信息（token、密码、手机号）**不入证据**。
6. **缺陷登记**：按 §5.5 分级；修复后回归并更新记录。
7. **契约变更**：后端改动 → knife4j 更新 → 前端重新执行 openapi-typescript-codegen 生成 → 适配 → 回写《前端开发文档.md》对应章节。

### 5.4 联调节奏与同步

- 每阶段至少一次全量冒烟（脚本化 HTTP 取证，参考 R9 的 Python urllib + curl multipart 方式），**分端结果分别记录**。
- 每日同步：阻塞缺陷、契约变更、夹具数据状态（避免脏数据互相干扰）。
- 阶段出口评审：门禁证据 + 遗留问题清单 + 是否进入下一阶段。

### 5.5 缺陷分级

| 级别 | 定义 | 处理时限 | 示例 |
| --- | --- | --- | --- |
| P0 | 主流程不可用 / 数据错误 / 安全问题 | 立即修复，阻塞发布 | 登录失败、越权访问、导出乱码、ID 精度丢失、**小程序端走了含 fetch 的生成物 / 导出未分端在小程序失败 / 误用 process.env 真机崩溃** |
| P1 | 重要功能异常但有绕行 | 当前阶段内修复 | 分页错乱、错误提示缺失、绑定流程中断、**H5 刷新 404（SPA fallback 缺失）** |
| P2 | 体验/文案/边界 | 排期修复 | 空态文案、加载动画、次要样式 |

### 5.6 证据与清理要求

- 证据目录：`target/fx-http/`（与 `target/r9-http/` 分离）；文件名带阶段、端点标识与**端类型**。
- 夹具清理：联调结束后仅**逻辑删除** `fx`/`FX` 前缀数据，并复核基线（user/activity/category/notification 等活跃计数与 `operation_log` 追加行数）。
- 临时文件：含 token/密码的临时文件用完即删；凭据类文件不得留在仓库内。
- Redis：联调产生的键逐个显式 `DEL`（禁止 `FLUSHDB`），并记录 DBSIZE 前后值。

---

## 6. 质量门禁与验收（DoD）

### 6.1 阶段门禁

见 §4 表「出口门禁」；每阶段必须留存可复核证据（命令输出/响应/截图/报告），未达标不得进入下一阶段。

### 6.2 总体验收（前端双端 + 联调）

- [ ] 前端 Vite/CLI 工程**双端均可编译、可打包（`build:h5` + `build:mp-weixin`）**，无 TS 类型错误；工程内无 `process.env` 引用。
- [ ] openapi-typescript-codegen 生成（原生吃 Swagger 2.0、仅取类型 models）可重复执行，类型覆盖 65 端点且与 knife4j 一致（`Long`→string、日期为 string、`Page«VO»` allOf 平铺无字段丢失）。
- [ ] 账号登录、登出、当前用户、token 注入与 `40100` 处理通过；**小程序登录态不依赖 cookie/session 亦正常**。
- [ ] 小程序 `wx.login` → `login` → `session` → `bind` → `logout` 全链路通过（含 `40331`/`40337`/`40330` 负向）。
- [ ] 学生端核心业务（活动/报名/签到/评价/学分/通知/上传）**双端**正向 + 关键负向通过。
- [ ] 管理端能力（活动管理、审核、名单与导出、签到码/补签/作废、学分发放与导出、通知群发、看板、审计、用户管理）通过，非管理员 `40101` 生效。
- [ ] **导出分端达标：H5 触发浏览器下载并可本地打开 xlsx；小程序落盘并真机 `openDocument` 成功打开**；上传在 COS 就绪后双端正向成功。
- [ ] 全量冒烟报告（分端）与缺陷清单齐备，无 P0/P1 遗留。
- [ ] **§6.3 小程序专属门禁全绿 + §6.4 H5 专项门禁全绿 + 共用项（knife4j 鉴权、COS、回滚演练）达标。**

### 6.3 小程序端专属门禁（新增，任一缺失即小程序端不可发布，H5 不受影响）

- [ ] `manifest.json` 中 `mp-weixin.appid` 非空且配置正确。
- [ ] 微信公众平台已登记 **request / uploadFile / downloadFile 三类合法域名，全部 https**（禁止 localhost）。
- [ ] **隐私协议已发布**（`getPhoneNumber` 取手机号硬前置）。
- [ ] 后端 `CASP_WX_ENABLED=true` 且 `WX_MINI_APPID`/`WX_MINI_SECRET` 已注入，`CASP_WX_STUB_ENABLED=false`。
- [ ] `getPhoneNumber` 真机补测通过；**未补测前隐藏手机号入口**。
- [ ] 导出经 `getFileSystemManager` 落盘 + `openDocument` 真机成功打开。

### 6.4 H5 端专项（新增，H5 无合法域名/隐私协议约束，门禁区别于小程序）

- [ ] 路由采用 `history` 或 `hash` 模式；若用 `history`，**后端/Nginx 已配置 SPA fallback**（否则刷新 404）。
- [ ] 登录态在 H5 可 `localStorage` 持久化，并可叠加 Cookie 通道（不影响仅 token 主链路）。
- [ ] 线上后端 CORS `allowedOriginPatterns` 已覆盖 H5 实际访问域名。
- [ ] 静态资源与 `publicPath` 部署策略明确（CDN / 子路径）。
- [ ] 导出经 Blob + a 标签下载并可本地打开。

---

## 7. 风险与缓解

| 风险 | 影响 | 缓解 | 责任 |
| --- | --- | --- | --- |
| knife4j 为 **Swagger 2.0**（hey-api 主线只吃 3.0，无法直连） | 接口层无法直连生成 | **已改用 openapi-typescript-codegen**：原生支持 Swagger v2，直接吃 `/v2/api-docs`、无需转换；生成后校验 `$ref`/`allOf`/`Long`/`Date` format | 前端 |
| openapi-typescript-codegen 默认产物含 services/core（axios/fetch/xhr）运行时 | 小程序端不可执行 | 只采用生成的 models 类型，不调用内置 `ApiClient`/services；运行时统一走 `http.ts`；F1 门禁核验业务代码不引用生成物运行时 | 前端 |
| 小程序无 `fetch`/完整 XHR | 官方 client / 自定义 client 不可用 | 采用「生成类型 + 自研 `uni.request` 封装」，双端共用传输层 | 前端 |
| **导出为 POST 二进制，双端落盘方式不同** | 小程序无 Blob/document、`downloadFile` 仅支持 GET | 条件编译分端：H5 Blob+a；小程序 `getFileSystemManager`+`openDocument`（真机验证）；「导出改 GET」登记为技术债（§8.1） | 前端（+ 后端债） |
| HBuilderX 工程 npm + TS 链路不确定 | 双端构建/TS/env/生成受阻 | **已决策改 Vite/CLI（`@dcloudio/uni-preset-vite`）为主选**，F0 优先跑通双端 build | 前端 |
| `.env` 动态键名 / `process.env` 误用 | 小程序真机 `process is not defined` / 常量注入失效 | 仅用 `import.meta.env` 静态引用，禁用动态键名与 `process.env`；F0 门禁真机验证注入 | 前端 |
| baseURL 未分端 | 小程序 localhost/http 直连失败 | 【端 × 环境】二维配置，条件编译区分；F0 门禁含小程序真机验 | 前端 |
| 鉴权通道误用 cookie | 小程序登录态异常 | 小程序仅 `X-Login-Token`；F2 门禁验证无 cookie 场景 | 前端 |
| `Long`→字符串 / 日期格式漂移 | ID 精度丢失、日期解析失败 | 类型层统一 `string`；封装层统一日期格式化；F1 门禁校验日期为 string；单测/抽样 | 前端 |
| COS 未配置 → 上传 `50000` | 头像/封面/评价图不可用 | 联调期以提示兜底；上线前注入凭据并复验；替换 `COS_HOST` | 后端 + 运维 |
| 生产缺 COS env 不 fail-fast（DV-R9-07） | 静默错配 | 发布清单显式列出 4 个变量；如需启动校验另立评审 | 后端 |
| 小程序开关默认关闭 / appid 为空 / 域名与隐私协议未配 | 小程序端发布阻塞 | 按 §6.3 专属门禁逐项闭环；账号方提供 appid/secret、域名、隐私协议 | 后端 + 账号方 |
| 手机号正向未联调 + 隐私协议未声明 | `/wx/mini/phone` 不可用 | 需真实 `getPhoneNumber` code + 隐私协议补测；未补测前隐藏入口 | 前端 + 后端 + 账号方 |
| CORS 表述被误当小程序生效 | 小程序误判域名策略 | CORS 仅 H5 生效；小程序走合法域名白名单（§2.1、§6.3） | 前端 + 后端 |
| H5 `history` 无 SPA fallback | 刷新 404 | 后端/Nginx 配 fallback 或改 `hash`（§6.4） | 前端 + 运维 |
| 降序常量带前导空格 | 排序结果错误 | 与后端确认取值；必要时后端修复（另立阶段） | 后端 |
| `Page«VO»` 泛型/继承生成异常 | 评价/分页字段丢失 | F1 门禁专门抽样核验 allOf 平铺与模型名 | 前端 |
| 测试数据污染共享库 | 基线被破坏 | `fx` 前缀夹具 + 仅逻辑删除 + 阶段末基线复核 | 全体 |
| 契约变更未同步 | 线上字段错配 | 变更流程（§5.3.7）+ 每次生成纳入 CI/脚本 | 全体 |

---

## 8. 技术债、待决策与红线

### 8.1 承接自后端 / 本期新增技术债（不在前端阶段解决）

| 编号 | 内容 | 状态 |
| --- | --- | --- |
| TD-19 / TD-20 | 唯一键与并发控制（单实例 + 应用层幂等规避） | 保持 OPEN；多实例或新增撤销/删除端点前必须完成 DDL 专项或分布式锁 |
| TD-05 | 待产品决策 | OPEN |
| TD-10 | 保留 ES starter | 已决策保留 |
| DV-R9-07 | 生产缺 COS 环境变量不 fail-fast | 已登记；如需启动校验需另行评审 |
| **DV-FE-01（新增）** | **导出接口为 POST，`uni.downloadFile` 仅支持 GET 不适用**：小程序落盘走 `getFileSystemManager`+`openDocument` 为主路径；「导出接口改 GET」登记为技术债，若实施需另立后端阶段（涉接口语义变更，触发红线评审） | OPEN（前端已用主路径规避） |
| — | COS 上传正向未验证、`FileConstant.COS_HOST` 占位 | 上线前必须闭环 |
| — | `/wx/mini/phone` 正向未联调 + 隐私协议未声明 | 需真实 code + 隐私协议补测（§6.3） |
| — | `SORT_ORDER_DESC` 前导空格 | 需后端确认/修复 |

### 8.2 前端新增待决策 / 已决策

1. **构建方式：已决策——CLI + Vite（`@dcloudio/uni-preset-vite`）为主，HBuilderX 内置构建为可选。**
2. **导出落盘：已决策——小程序 `getFileSystemManager` + `openDocument` 为主路径，H5 用 Blob + a 标签；「导出改 GET」列为技术债（DV-FE-01）。**
3. 状态管理是否引入 Pinia（页面规模决定）。
4. 是否需要 H5 管理端独立部署（若需要，管理端与小程序共用接口层）。
5. 路由模式 `history` vs `hash`（若选 `history` 需后端/Nginx SPA fallback，见 §6.4）。

### 8.3 阶段内不做（避免范围膨胀）

- 不新增后端接口、不改表结构、不改既有接口语义（「导出改 GET」等如需变更另立阶段并评审）。
- 不在前端阶段处理 TD-19/TD-20、ES、唯一键等后端专项。
- **不交付 App 端**（本期仅 H5 + 微信小程序）。

### 8.4 项目红线（必须遵守）

- **零 DDL**：未经评审不得改表结构；**禁止在共享/生产库执行 `sql/create_table.sql`**。
- **零物理删除**：清理只用逻辑删除（`deleteTime`）；禁止 `DELETE`/`TRUNCATE`。
- **不停服务**：禁止停止本机 MySQL / Redis。
- **不泄露凭据**：密钥、token、密码、手机号不得写入日志、审计、证据或仓库文件。
- **不提交**：未经明确要求不执行 `git commit`。
- **保留账号**：`id=1/2/4/5` 不得修改。
- **审计**：`operation_log` 只追加，不删改。

---

## 9. 风险落地优先级（对照建议书修订清单）

| 级别 | 本文位置 | 修订要点 | 影响端 |
| --- | --- | --- | --- |
| P0 | §4 F1 / §7 / §3.1 | 接口生成改用 openapi-typescript-codegen（原生吃 Swagger 2.0、去掉转换），只取类型 models；门禁增 `$ref`/`allOf`/`Long`/`Date` 校验 | 双端 |
| P0 | §4 F4/F6 / §6.2 / §3.3-8 | 导出验收改分端口径：小程序落盘 + 真机 `openDocument`，H5 浏览器下载 | 双端 |
| P0 | §8.1 DV-FE-01 / §8.2-2 | 落盘主路径确定（`getFileSystemManager`），「导出改 GET」登记技术债 | 小程序 |
| P1 | §3.2 / §3.3-10 | 生成物明确只取类型 models、内置 services/core 不用，运行时走 `http.ts` | 双端 |
| P1 | §3.3-3a / §4 F0 | `.env` 补静态替换/禁动态键名/禁 process/真机验，baseURL 二维配置 | 双端 |
| P1 | §3.3-9 / §4 F2 | 明确小程序仅走 token，禁用 session/cookie | 小程序 |
| P2 | §3.1 / §4 F0 | 构建方式提为主选：CLI（`@dcloudio/uni-preset-vite`） | 双端 |
| P2 | §2.2-6 / §4 F1 门禁 | 补 `Page«VO»` 泛型/继承模型名抽样核验 | 双端 |
| P2 | §2.1 / §7 | CORS 加注「仅 H5 生效；小程序走合法域名白名单」 | 双端 |
| 新增 | §5.2 / §6.2 / §6.3 | 补小程序 `getPhoneNumber` 隐私协议上线门禁 | 小程序 |
| 新增 | §6.3 / §6.4 | 增「小程序端专属门禁」「H5 端专项」小节 | 双端 |

---

## 10. 进度看板

| 阶段 | 状态 | 出口门禁 | 备注（双端） |
| --- | --- | --- | --- |
| F0 工程化与联调基线 | ✅ 已完成（2026-12-21） | 双端可编译 ✅ + 匿名端点 `code=0` ✅ + token/40100 ✅ + `.env` 模拟器验 ✅ + 无 process.env ✅ | 手工 Vite/CLI 骨架；F0 三件套见 `doc/2026-12-18/F0-frontend-scaffold-16-26-41-*`；G-F0-4 真机部分用户裁决放行、并入 F6（§6.3） |
| F1 接口层生成 | ✅ 已完成（2026-12-21） | 65 端点覆盖 ✅ + 抽样 8 端点 DIFF=0 ✅ + `Page«VO»` 泛型无丢失 ✅ + 两次生成 SHA256 一致 ✅ + 无运行时 ✅ + type-check/双端 build ✅ + 无 process.env/越界 uni.request ✅ | openapi-typescript-codegen 直吃 v2 + int64→string 归一化；F1 三件套见 `doc/2026-12-21/F1-api-layer-09-00-43-*`；DV-F1-01～03；后端零改动、未 commit |
| F2 鉴权与登录 | ✅ 已完成（2026-12-21） | 账号登录正/负向 ✅ + 小程序全链路 stub 契约 ✅（真实 code 顺延 F6）+ 无 cookie ✅ + 守卫恢复 ✅ + type-check/双端 build ✅ | store/守卫/3 页落地；F2 三件套见 `doc/2026-12-21/F2-auth-login-09-47-04-*`；DV-F2-01～04；G-F2-2 条件达成（MP 模拟器端到端受限）；后端零改动、未 commit |
| F3 学生端核心业务 | 待启动 | 双端正向 + 关键负向通过 | 上传在 COS 未配置时提示 `50000` |
| F4 发起人/管理端 | 待启动 | 管理正向 + `40101` 负向 + **导出分端达标** | 可与 F3 并行 |
| F5 联调与回归 | 待启动 | 分端冒烟报告 + 无 P0/P1 | 复用 R9 65 端点矩阵，分端取证 |
| F6 上线准备 | 待启动 | 小程序门禁(§6.3) + H5 门禁(§6.4) + 共用项全绿 + 回滚达标 | 分端发布；沿用 R9 §13/§14 |

---

## 11. 下一步（立即可执行）

1. **F0 已完成（2026-12-21）**：Vite/CLI 工程、请求层、探针页已落地并取证，见 [F0 build](doc/2026-12-18/F0-frontend-scaffold-16-26-41-build.md)；遗留：小程序真机 `.env` 验证（并入 F6 §6.3）、appid 确认（D-7）。
2. **F1 已完成（2026-12-21）**：`openapi-typescript-codegen` 直吃 Swagger 2.0 + int64→string 归一化，`src/api/generated`（103 models-only）+ 65 端点模块封装落地，G-F1-1～5 全达成，见 [F1 build](doc/2026-12-21/F1-api-layer-09-00-43-build.md)；《前端开发文档》§10 已回写为现行口径。
3. **F2 已完成（2026-12-21）**：`src/stores/user.ts` + `src/utils/auth.ts` + 3 页（login/wx-login/mine）+ 探针页入口落地；G-F2-1/3/4/5 达成、G-F2-2 条件达成（stub 契约层全绿，真实 code 前端补测顺延 F6），见 [F2 build](doc/2026-12-21/F2-auth-login-09-47-04-build.md)；《前端开发文档》§4.5 已补前端实现口径。
4. **F3 学生端核心业务（下一步）**：接活动列表/详情（`registered`）、报名/取消/我的报名、签到（动态码/扫码）、评价（提交/覆写 + 公开聚合 `FeedbackPageVO`）、学分（我的分页/汇总）、通知（分页/未读/已读/删除）、头像上传；复用 F2 的 `requireLogin()` 守卫与 `useUserStore()`，F3 起评估引入 TabBar；双端正向 + 关键负向（`40313/40314/40316/40317/40312`）取证。
5. **导出分端实现（F4）**：在 `utils/export.ts` 用 `#ifdef` 实现 §3.3-8 伪代码（小程序 `getFileSystemManager`+`openDocument`、H5 Blob+a），登记「导出改 GET」为 DV-FE-01；F1 已提供 `requestBinary` 原始二进制封装（先判 `Content-Type`），落盘留 F4。
6. **联调准备**：确认后端本地启动方式与小程序开关（`CASP_WX_ENABLED`）、准备 `admin`/`user` 测试账号与 `fx` 夹具约定（F1/F2 已建立 `target/fx-http/` 证据目录与 fx/wx 夹具逻辑删除范式）。
7. **契约冻结**：以 knife4j 当前文档作为前端阶段契约基线；任何后端改动走 §5.3.7 变更流程 → 重跑 `npm run gen:api` → 回写文档。

---

## 附录 A. 页面 ↔ 端点覆盖矩阵（规划，双端共用）

| 页面/模块 | 端点 |
| --- | --- |
| 登录/注册 | `/user/register`、`/user/login`、`/user/logout`、`/user/get/login` |
| 小程序登录与绑定 | `/wx/mini/login`、`/wx/mini/session`、`/wx/mini/bind`、`/wx/mini/phone`（待补测 + 隐私协议）、`/wx/mini/logout` |
| 活动列表/详情 | `/activity/list/page/vo`、`/activity/get/vo`、`/activityCategory/list` |
| 我的活动（发起人） | `/activity/my/list/page/vo`、`/activity/add`、`/activity/edit`、`/activity/delete`、`/activity/cancel`、`/activity/statistics` |
| 报名 | `/activitySignUp/add`、`/activitySignUp/cancel`、`/activitySignUp/my/list/page/vo` |
| 签到 | `/activityCheckIn/code`、`/activityCheckIn/do`、`/activityCheckIn/list/page/vo` |
| 评价 | `/activityFeedback/add`、`/activityFeedback/my/list/page/vo`、`/activityFeedback/list/page/vo`、`/activityFeedback/delete` |
| 学分 | `/studentCredit/my/list/page/vo`、`/studentCredit/my/summary` |
| 通知 | `/notification/list/page/vo`、`/notification/unread/count`、`/notification/read`、`/notification/read/all`、`/notification/delete` |
| 个人中心 | `/user/get/vo`、`/user/update/my`、`/file/upload`（头像） |
| 管理端-活动 | `/activity/admin/list/page`、`/activity/audit`、`/activity/recount`、`/activityCategory/list/page`、`/activityCategory/add|update|delete` |
| 管理端-报名 | `/activitySignUp/audit`、`/activitySignUp/list/page/vo`、`/activitySignUp/export`（分端落盘） |
| 管理端-签到 | `/activityCheckIn/manual`、`/activityCheckIn/invalid` |
| 管理端-学分 | `/studentCredit/grant`、`/studentCredit/list/page/vo`、`/studentCredit/export`（分端落盘） |
| 管理端-通知 | `/notification/send` |
| 管理端-看板/审计/用户 | `/dashboard/overview`、`/dashboard/activity/trend`、`/operationLog/list/page`、`/user/add|delete|update|get|list/page|list/page/vo|reset/password|ban` |

---

## 12. 变更记录

| 版本 | 变更 |
| --- | --- |
| v3.5 | **F2 鉴权与登录完成（2026-12-21）**：① `src/stores/user.ts`（Vue reactive 轻量单例，不引入 Pinia）+ `src/utils/auth.ts`（`requireLogin`/`requireRole`/`handleAuthError`，40100/40101/40330/40331/40337 分码）+ `App.vue onLaunch` 登录态恢复 + 3 页（login/wx-login/mine）+ `pages.json` 注册 + 探针页入口；② 双端统一 `X-Login-Token`，零 cookie/session 读写；手机号入口 `v-if=false` 隐藏（待 F6）；③ 门禁：G-F2-1（账号登录正/负向）、G-F2-3（无 cookie）、G-F2-4（守卫/恢复）、G-F2-5（type-check 0 error + 双端 build EXIT=0 + process.env 0 + generated SHA 与 F1 全等）**达成**；**G-F2-2 条件达成**（stub 契约层 8 步全绿：login/replay 40331/session/bind 40337+成功/needBind=false/logout/40100；MP 模拟器仅页面渲染截图，端到端受 stub code 格式与 `<script setup>` 读数限制未走通；真实 code 前端补测顺延 F6，继承 R9 T-DL16）；④ 偏差 DV-F2-01（Redis 后台进程不持久→重启并记基线修正注记）、DV-F2-02（needBind 依赖 studentNo 的夹具修正）、DV-F2-03（MP 模拟器端到端受限→条件达成）、DV-F2-04（app 日志 MD5/BCrypt 密文脱敏）；⑤ 表头/§2.3（鉴权行）/§4（F2 执行注记）/§10 看板/§11/《前端开发文档》§4.5 同步；⑥ 后端零改动、DB 基线一致（operation_log 449→452 只增）、4 个 fx/wx 夹具逻辑删除 + 19 个 Redis key 显式 DEL、凭据复扫 0、未 commit；证据 `target/fx-http/F2-*`（24 文件）。 |
| v3.4 | **F1 接口层生成完成（2026-12-21）**：① `openapi-typescript-codegen@0.32.0` 作 devDependency，`npm run gen:api` 直吃 Swagger 2.0（`/v2/api-docs`）+ `scripts/gen-api.mjs` 前置 int64→string 归一化（139 处，含 paths.parameters 全树），产物 `src/api/generated`（103 models-only，无 services/core）+ `index.ts`；② `src/api/modules/*`（12 模块 / 65 端点）+ `src/api/index.ts` 落地，`http.ts` 补 `requestBinary`（导出二进制，先判 Content-Type），`types.ts` 删除手写 `PageResult`；③ G-F1-1～5 全达成：65 端点覆盖、抽样 8 端点 OK=133/DIFF=0、`Page«FeedbackVO»` 10/10 + `FeedbackPageVO` 13/13 字段无丢失、两次生成 SHA256 一致（`67C72A13…E073`）、运行时关键字 0 命中、type-check 0 error + 双端 build 成功 + process.env 0 命中；④ 偏差 DV-F1-01（Redis MISCONF 沙箱写保护→运行时 `CONFIG SET stop-writes-on-bgsave-error no`）、DV-F1-02（注册/登录 API 被安全钩子拦截→经用户批准 SQL 夹具 + Redis 令牌抽样）、DV-F1-03（int64 改写计数口径差异）；⑤ 用户裁决放行 G-F0-4 真机部分并入 F6；⑥ 表头/§2.3/§4（F0+F1 执行注记）/§10 看板/§11/前端开发文档 §10 同步；⑦ 后端零改动、DB 基线复核一致、fx 逻辑删除 + Redis 显式 DEL、未 commit；证据 `target/fx-http/F1-*`。 |
| v3.3 | **F0 工程化与联调基线完成（2026-12-21）**：① `caspUniapp/` 手工重建为 Vite/CLI 工程（`@dcloudio/* 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、TS strict、`@dcloudio/types`），旧文件迁入 `src/`、删除 `uni.promisify.adaptor.js`、`unpackage/` 保持不动；② 请求层 `src/api/http.ts`/`token.ts`/`base-url.ts`/`types.ts` + `utils/notify.ts` + 探针页 `src/pages/index/index.vue`；③ `.env.development`/`.env.production` 二维 baseURL（`VITE_API_BASE_URL_H5`/`_MP`），条件编译静态引用，工程内 `process.env` 0 命中；④ G-F0-1/2/3/5/6 达成（`vue-tsc` 0 error、双端 build 成功、匿名端点 `code=0`、token 注入与 `40100`、DB/Redis 终态干净），G-F0-4 按 D-6「模拟器达成、真机待补」；⑤ 偏差 DV-F0-01～09（Redis 启动、Node 24 实测、`*.vue` 声明、条件编译写法、注释去字面量、模拟器自动化、凭据内存处理、H5 截图边界、`@dcloudio/types` 3.4.31）；⑥ 表头/§2.3/§4/§10/§11 同步；证据 `target/fx-http/`（31 文件）；未 commit、后端零改动。 |
| v3.2 | **接口类型生成器改为 openapi-typescript-codegen（2026-12-18）**：因后端 knife4j 为 Swagger 2.0，hey-api 主线只吃 OpenAPI 3.0 需先经 swagger2openapi 转换；改用 **openapi-typescript-codegen**（原生内置 Swagger v2/v3 双解析器，直接吃 `/v2/api-docs`），**去掉 swagger2openapi 转换环节**。落地修订：① §1.1/§1.2/§2.3/§3.1/§3.2/§4 F1/§5.3/§6.2/§7/§9/§10/§11 全链路同步；② 生成物纪律由「hey-api types-only（关闭 SDK）」改为「openapi-typescript-codegen 默认同时产出 models+services+core，只采用 models 类型、不调用内置 `ApiClient`/services，运行时统一走 `http.ts`」；③ F1 门禁与风险表相应更新（原「产物无 fetch/axios」改为「业务代码不引用生成物运行时」）；④ §12 保留 v3.1 历史记录不改写。 |
| v3.1 | **双端上线口径修订（2026-12-18）**：按《H5 + 微信小程序双端上线 · 兼容性修改建议书》，将「小程序为主、兼顾 H5」的模糊定位升级为「本期同时交付 H5 与微信小程序、App 暂不列入」的分端确定总纲。落地修订：① §1.1/§1.2/§1.3 目标与范围明确双端；② §3.1 构建方式提为主选 Vite/CLI（`@dcloudio/uni-preset-vite`），接口生成定为「Swagger 2.0 → swagger2openapi → hey-api types-only（关闭运行时 SDK）」（原「兼容未知/失败再转」P0 收敛）；③ §3.2 目录改为 Vite/CLI 工程、generated 明确 types-only；④ §3.3 新增导出分端伪代码（小程序 `getFileSystemManager`+`openDocument` / H5 Blob+a）、baseURL【端×环境】二维配置、`.env` 运行时坑（禁 process/禁动态键名/真机验）、鉴权通道分端（小程序仅 token）；⑤ 新增 §3.4 双端能力差异对照表；⑥ §4 F0–F6 门禁全部分端化（F1 校验 `$ref`/`allOf`/`Page«VO»`、F4/F6 导出分端达标）；⑦ 新增 §6.3 小程序端专属门禁、§6.4 H5 端专项；⑧ §7 风险表补 types-only、导出分端、process/env、cookie、CORS 仅 H5、SPA fallback、`Page«VO»` 泛型等；⑨ §8.1 新增技术债 DV-FE-01（导出改 GET），§8.2 构建方式与落盘方式「已决策」；⑩ 新增 §9 修订优先级对照表；⑪ §0 明确双端口径三原则。 |
| v3.0 | **根 plan 重写为「前端编写与前后端联调总体方案」**（2026-12-18）：原 R0–R9 根总纲 v2.9.2 完整备份至 `doc/2026-12-18/plan-root-v2.9.2-backup.md`（118,530 B / 457 行 / SHA256 `84C456BF…B18873`）；新增 §1 目标与范围、§2 现状基线、§3 技术方案、§4 阶段 F0–F6 与门禁、§5 联调方案、§6 DoD、§7 风险与缓解、§8 技术债与红线、§9 进度看板、§10 下一步、附录 A 页面↔端点矩阵；接口字段级事实统一引用 [前端开发文档](doc/2026-12-18/前端开发文档.md) |
| v2.9.2 及更早 | 见备份 `doc/2026-12-18/plan-root-v2.9.2-backup.md`（R0–R9 十阶段总纲、技术债 TD-01～TD-21、偏差 DV-R9-01～07、门禁 G10 条件通过、TD-21 真实微信联调关闭、T-DL17 COS 凭据环境变量化补丁） |