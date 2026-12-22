# F1 接口层生成 · 门禁 G-F1 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F1**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.3 §4 F1、§3.1/§3.2/§3.3、§6.2；交付规程 `.trae/skills/casp-stage-workflow`；[agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) 仅适用 §8 禁止事项与红线精神） |
| 主题前缀 | `F1-api-layer-09-00-43`（三件套共用） |
| 落盘目录 | `doc/2026-12-21/` |
| 编写时间 | 2026-12-21 09-00-43 |
| 入口条件 | F0 已完成（2026-12-21）：`caspUniapp/` 为 Vite/CLI 工程（`@dcloudio/* 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、TS strict、`vue-tsc` 0 error、双端 build 成功）；已有 `src/api/http.ts`（token 注入/解包/40100）、`token.ts`、`base-url.ts`（二维 `.env`）、`types.ts`（手写最小集）、`utils/notify.ts`、探针页。**用户 2026-12-21 裁决：放行 G-F0-4 真机部分，进入 F1**（真机 `.env` 验证并入 §6.3 F6 门禁）。实测：8101 未运行（jar 136,032,159 B 现存）、Redis 6379 存活（PID 7428）、Node v24.23.0 / npm 11.21.3 |
| 出口门禁 | **G-F1**（根 plan §4 F1 四条 + 本轮新增回归判据 G-F1-5，见 §1.2） |
| 本轮交付 | **仅本 plan 文档**；批准后写同前缀 task 并进入 build；本轮不改代码、不装依赖、不回写根 plan（回写为 build 完成后的强制动作，v3.3 → v3.4） |
| 上游交接 | [F0 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/F0-frontend-scaffold-16-26-41-build.md) · [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md)（§10 仍写 hey-api，待 F1 回写） · `target/fx-http/F0-T05-api-docs.json`（F0 取证快照，67 paths 键） |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实/冲突（实测） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试数据隔离 | F1 以「类型生成 + 封装层」为主，取证需读接口文档与抽样响应；`/api/v2/api-docs` 匿名可读，多数抽样端点匿名可读（`/activityCategory/list`、`/activityFeedback/list/page/vo` 等），登录态抽样才需要账号 | 零 DDL、零物理删除、不执行 `sql/create_table.sql`；**优先匿名端点抽样**；确需登录态抽样时按 F0 范式注册 1 个 `fx` 前缀账号（`user` 1 行 + `operation_log` 追加），阶段末带主键+前缀条件逻辑删除、Redis 显式 `DEL` token 键（禁 `FLUSHDB`）；保留账号 id=1/2/4/5 与种子数据不触碰；证据落 `target/fx-http/`（`F1-` 前缀）；不停 MySQL/Redis |
| **D-1** | 生成器与版本 | `openapi-typescript-codegen@0.32.0` 存在于 npm；其 README 明确「Supports OpenAPI specification v2.0 and v3.0」，CLI bin 为 `openapi`，支持 `-i/--input`、`-o/--output`、`--exportCore/--exportServices/--exportModels/--exportSchemas <value>`、`--useUnionTypes`、`--useOptions`、`--indent`、`--client`、`--request` | 采用 `openapi-typescript-codegen@0.32.0` 作为 **devDependency**（精确锁定）；**不引入** swagger2openapi、hey-api、`@hey-api/*`；不升级 F0 已锁定依赖 |
| **D-2** | 产物范围（models-only） | 根 plan §3.1/§3.3-10：生成物默认含 models+services+core（axios/fetch/xhr 运行时，小程序不可执行），只采用类型 models | 生成命令固定 `--exportModels true --exportCore false --exportServices false --exportSchemas false --useUnionTypes --indent 2` → 产物仅 models（无 axios/fetch/xhr/ApiClient/CancelablePromise 运行时）；产物目录 `src/api/generated`（**禁止手改、禁止在目录内新增文件**）；业务代码只 `import type` 其中的模型，运行时一律走 `src/api/http.ts` |
| **D-3** | **Long→string 契约对齐（本轮最关键）** | 实测 spec：`definitions` 中 **133 个属性为 `integer/int64`**（如 `UserVO.id`、`Page*.total/current/size/pages`、`BaseResponse«long».data`），而运行时 JSON 为**字符串**（F0 实测 `id:"1"`、`id:"2069"`）；`openapi-typescript-codegen` 会把 int64 生成为 `number` → 类型与运行时不符，属根 plan §7 P0「ID 精度丢失」风险 | **默认方案 A：`gen:api` 前置「规格归一化」**——Node 脚本 `caspUniapp/scripts/gen-api.mjs` 拉取 `/v2/api-docs` → 递归把 `type:"integer" && format:"int64"` 改写为 `type:"string"`（删除 `format`）→ 落盘快照 `target/fx-http/F1-api-docs-normalized.json`（证据）→ 以该文件为 `--input` 调用 `openapi`。`int32`/`number` **保持不变**（实测 `code`、`sort`、`status` 为数字）。备选 B：模板覆盖（0.32.0 README 未列出 `--templates`，执行期核验，不作为默认）；备选 C：类型层包装（复杂度高，不采用）。请求侧 int64 入参以 string 传（Jackson 可解析），与 §3.3-1「ID 一律 string」一致 |
| **D-4** | 日期类型 | spec 中 `createTime/updateTime` 为 `string/date-time`；运行时为 `yyyy-MM-dd HH:mm:ss` 字符串（F0 实测 `2026-12-16 10:47:15`） | 期望生成 `string`（**非 `Date`**）；执行期核验生成结果，若出现 `Date` 或其他类型则登记 DV 并在归一化脚本中处理（默认不改 spec 的 date-time 标注，仅核验）；格式化留在业务层，不在类型层做转换 |
| **D-5** | 输入源与可重复性 | 生成需后端在线；`/v2/api-docs` 匿名可读；F0 已留存快照 `target/fx-http/F0-T05-api-docs.json` | `npm run gen:api` 默认从 `http://localhost:8101/api/v2/api-docs` 拉取（需启动现有 jar，dev profile，**不重新打包、不 `mvn clean`**）；脚本支持 `--input <url|file>` 覆盖（便于离线复核）；**不使用 `process.env`**（`src/**` 继续零命中；`scripts/**` 为 Node 构建期脚本，默认也不读 env，避免与 F0 门禁口径冲突） |
| **D-6** | 生成物入库策略 | 根 plan §3.2「generated 禁止手改」；前端开发文档建议「纳入 .gitignore 或明确标注生成物」 | `src/api/generated/` **不加入 .gitignore**（随仓库演进、便于复核；本轮不 commit）；目录内不手改、不新增说明文件；生成纪律写入本三件套与根 plan |
| **D-7** | `src/api/types.ts` 处置 | 现含手写 `BaseResponse<T>`、`PageResult<T>`、`ApiError`；生成物只有具体模型（如 `BaseResponseActivityVO`），**无泛型信封** | 保留 `ApiError` 与**传输信封** `BaseResponse<T>`（`http.ts` 解包需要）；**删除手写 `PageResult`**（由生成物 `Page*` 模型替代），执行期确认无其他引用；不改动 `http.ts` 行为 |
| **D-8** | 业务 API 模块范围 | 根 plan F1 交付物含「业务 API 模块封装」；spec 实测 68 个 operation，剔除 `/api/`（POST+GET）与 `/api/setMenu`（GET）后 = **65 个业务端点**；方法以 spec 为准（如 `/activity/list/page/vo` 为 **POST + body `activityQueryRequest`**，非 GET） | 覆盖全部 **65 个业务端点**，按模块拆分 `src/api/modules/{user,activity,activityCategory,signUp,checkIn,feedback,credit,notification,dashboard,operationLog,wx,file}.ts` + `src/api/index.ts` 统一导出；每个函数：方法/路径/入参/返回类型全部来自 spec 与生成模型，返回 `Promise<T>`（`http.ts` 已解包 `data`）；**模块内路径不含 `/api` 前缀**（`http.ts` 的 BASE_URL 已含 `/api`）；不做任何页面改动（F2–F4） |
| **D-9** | 特殊端点封装 | 实测：`/file/upload` 为 `multipart/form-data`（`biz` query + `file` formData）→ `BaseResponse«string»`；`/activitySignUp/export`、`/studentCredit/export` 为 POST + JSON body，**resp200 无 schema（二进制）**；`/wx/mini/*` 为 POST + body（参数名 `request`）；`/notification/unread/count` 为 GET 无参 → `BaseResponse«long»`（data 为字符串） | ① 上传：`uni.uploadFile` 独立封装（`name:'file'`、`formData:{biz}`、带 `X-Login-Token`），不走 `http.ts`（`http.ts` 仅 JSON）；② 导出：仅提供**原始二进制请求**封装（`responseType:'arraybuffer'`，返回 `{ data, header }` 供 F4 分端落盘），F1 **不实现落盘**，仅在类型/注释中标注 DV-FE-01；③ `/api/`、`/api/setMenu`（公众号回调/菜单）**不封装**；④ 导出/上传的 UI 与分端落盘留 F3/F4 |
| **D-10** | 枚举 | 实测 spec **无 enum 定义**（0 个），状态类字段为 `int32`（如 `status`、`sort` 实测为数字） | 类型层保持 `number`；取值语义以《前端开发文档》枚举表为准；F1 **不额外引入枚举常量表**（避免与生成物冲突），需要时在 F2/F3 以业务常量形式补充 |
| **D-11** | 门禁取证方式 | 根 plan §4 F1 门禁四条 | ① **覆盖**：脚本从 spec 枚举 65 个业务 operation，收集其 body/query/response 的 `$ref` 与基础类型，核对 `src/api/generated` 中均有对应导出，并核对 `src/api/modules` 路径表覆盖 65 条；② **抽样 ≥5 端点**：选含 `Page«FeedbackVO»`/`FeedbackPageVO`、`BaseResponse«long»`、`LoginUserVO`、分页、int64 id 的端点，curl 实测响应与生成类型逐字段比对（重点 `id/total/current` 为 **string**、`createTime` 为 string 且格式 `yyyy-MM-dd HH:mm:ss`、`status/sort` 为 number）；③ **泛型/继承核验**：实测 spec **`allOf` 出现 0 次**（springfox 已平铺），核验 `Page«FeedbackVO»` 与 `FeedbackPageVO` 字段**无丢失**（`countId/current/maxLimit/optimizeCountSql/orders/pages/records/searchCount/size/total` + `avgScore/totalCount/scoreDistribution`）且清洗后模型名合法、无重名冲突；④ **可重复 + 无运行时**：连续生成两次比对文件清单与 SHA256 一致；`src/**`（含 generated）中 `axios|fetch|XMLHttpRequest|ApiClient|CancelablePromise` 命中 0；⑤ **回归**（本轮新增）：`type-check` 0 error、双端 build 成功、`src/**` 零 `process.env` |
| **D-12** | 环境与后端边界 | 8101 未运行；Redis 存活；F0 已验证 jar 可用 | 启动现有 jar（dev profile，JDK Corretto 8u514）取文档与抽样；**不启 `CASP_WX_ENABLED`、不注入 COS、不改后端任何代码/配置/pom/sql**；阶段末停 jar 并确认 8101 释放；MySQL/Redis 不停 |
| **D-13** | 依赖变更 | F0 已锁定依赖矩阵 | 仅新增 devDependency `openapi-typescript-codegen@0.32.0`；记录 `package-lock.json` 变化；不升级/不新增其他依赖 |
| **D-14** | 文档回写 | 《前端开发文档》§10 仍写 hey-api（含 swagger2openapi 回退、types-only 口径），与根 plan v3.2/v3.3 冲突 | F1 build 完成后回写《前端开发文档》§10（改为 openapi-typescript-codegen、models-only、int64→string 归一化、生成纪律与命令），并回写根 plan.md 至 **v3.4**（表头、§2.3、§4 F1 状态、§10 看板、§11、§12；同时记录 G-F0-4 真机放行裁决） |
| **D-15** | 明确不做（防蔓延） | 根 plan §8.3 | 不改后端；不做页面/交互（F2–F4）；不实现导出落盘与上传 UI；不引入 Pinia/UI 库/测试框架；不做小程序登录联调（F2）；不写 swagger2openapi 转换；不 `git commit`；不 `mvn clean`/重新打包；不在 `src/api/generated` 内手改或新增文件 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标

1. 建立 **knife4j Swagger 2.0 → openapi-typescript-codegen（models-only）** 的可重复生成流水线（`npm run gen:api`），使前端接口类型与后端契约自动同步。
2. 消除 **Long→string 契约偏差**：通过规格归一化让生成类型与运行时 JSON 一致（ID/分页计数为 `string`，日期为 `string`）。
3. 产出 `src/api/generated`（仅 models）并完成 **65 个业务端点的模块化封装**（`src/api/modules/*` + `src/api/index.ts`），运行时统一走 F0 的 `http.ts`。
4. 以可复核证据通过 G-F1 四条门禁 + 回归判据，并回写《前端开发文档》§10 与根 plan。

### 1.2 G-F1 出口判据（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G-F1-1** | 生成类型覆盖 **65 个业务端点**（spec 68 operations − `/api/` POST/GET − `/api/setMenu` GET） | `target/fx-http/F1-T01-coverage.txt`：65 条 operation → body/query/response `$ref` → 生成模型导出存在性核对；`F1-T01-module-paths.txt`：模块函数路径覆盖 65 条 |
| **G-F1-2** | 抽样 **≥5 端点**与 knife4j/运行时字段一致（重点：`Long`→**string**、日期为 **string** 非 `Date`、分页结构 `records/total/size/current/pages`） | `F1-T02-sample-*.json`（curl 实测响应）+ `F1-T02-type-diff.txt`（逐字段类型比对表） |
| **G-F1-3** | 专门核验 `Page«FeedbackVO»` / `FeedbackPageVO` 等泛型继承模型：**字段无丢失、模型名无异常**（实测 `allOf` 0 次，需核验清洗后标识符合法且无重名冲突） | `F1-T03-generic-models.txt`（模型名映射表 + 字段清单 + 冲突检查） |
| **G-F1-4** | 生成命令**可重复执行**（两次生成产物清单与 SHA256 一致），且产物**不含 axios/fetch 运行时** | `F1-T04-gen-1.log` / `F1-T04-gen-2.log`、`F1-T04-artifacts-sha.txt`、`F1-T04-runtime-scan.txt`（`axios|fetch|XMLHttpRequest|ApiClient|CancelablePromise` 命中 0） |
| **G-F1-5** | **回归判据（本轮新增）**：`vue-tsc --noEmit` 0 error；`build:h5` 与 `build:mp-weixin` 成功；`src/**` 零 `process.env`；`src/**` 无直接 `uni.request`（除 `http.ts` 与上传封装） | `F1-T05-type-check.log`、`F1-T05-build-h5.log`、`F1-T05-build-mp.log`、`F1-T05-scan.txt` |

> 任一判据未达成必须在 build §0 如实标注；未达成不得进入 F2。

### 1.3 明确不在本阶段范围

- 页面与交互（F2–F4）、路由守卫与登录态恢复（F2）、小程序登录/绑定联调（F2，需 `CASP_WX_ENABLED=true` 与真实 code）。
- 导出分端落盘实现（H5 Blob+a / 小程序 `getFileSystemManager`+`openDocument`）与上传 UI（F3/F4）。
- 后端任何改动（含「导出改 GET」技术债 DV-FE-01）、COS 凭据、合法域名/隐私协议、appid 确认（D-7 遗留）。
- Pinia、UI 组件库、测试框架、eslint/prettier；`git commit`；`mvn clean`。

---

## 2. 现状核对结论（2026-12-21 实测，事实与设计分离）

### 2.1 接口文档（`/v2/api-docs`，基于 F0 快照 `target/fx-http/F0-T05-api-docs.json`，后端零改动）

| 项 | 实测事实 |
| --- | --- |
| 规范 | `swagger: "2.0"`；`paths` 键 **67**；operation 总数 **68** |
| 非业务 operation | `/api/`（POST + GET，公众号回调）、`/api/setMenu`（GET）→ **业务端点 = 65** |
| 路径前缀 | spec 路径**含 `/api` 前缀**（如 `/api/activity/list/page/vo`）；而 `http.ts` 的 BASE_URL 已含 `/api` → 模块内路径须去掉 `/api` |
| definitions | **103** 个；含 `BaseResponse«...»`（31 个）、`Page«...»`（10 个）等带书名号泛型名 |
| `allOf` | **出现 0 次**（springfox 已平铺为普通 object + `properties`） |
| enum | definitions 中 **0 个 enum**（状态字段为 `integer`） |
| int64 / 其他整型 | definitions 属性中 `integer/int64` **133 个**；非 int64 整型 **101 个** |
| `PageRequest` | **无该 definition**（分页参数随各 `XxxQueryRequest` body DTO 传递） |
| 代表性 operation | `/api/activity/list/page/vo` = **POST** + body `activityQueryRequest` → `BaseResponse«Page«ActivityVO»»`；`/api/activity/add` = POST + body `activityAddRequest` → `BaseResponse«long»`；`/api/activitySignUp/export` = POST + body `signUpQueryRequest`，**resp200 无 schema（二进制）**；`/api/file/upload` = POST `multipart/form-data`（`biz` query、`file` formData）→ `BaseResponse«string»`；`/api/wx/mini/login` = POST + body 参数名 `request` → `BaseResponse«WxMiniLoginVO»`；`/api/notification/unread/count` = GET 无参 → `BaseResponse«long»` |
| 泛型模型样例 | `Page«FeedbackVO»`：`countId(string)/current(int64)/maxLimit(int64)/optimizeCountSql(bool)/orders(OrderItem[])/pages(int64)/records(FeedbackVO[])/searchCount(bool)/size(int64)/total(int64)`；`FeedbackPageVO` = 上述字段 + `avgScore(number)/totalCount(int64)/scoreDistribution(FeedbackScoreDistVO[])`，且 `records` 指向 `FeedbackVO` |

### 2.2 运行时序列化（F0 实测响应，事实）

- `GET /api/activityCategory/list` → `{"code":0,"data":[{"id":"1","categoryName":"讲座","categoryCode":"lecture","sort":1,"status":1,"createTime":"2026-12-16 10:47:15"}, ...],"message":"ok"}`：**`id` 为字符串**、`sort`/`status` 为数字、`createTime` 为 `yyyy-MM-dd HH:mm:ss` 字符串。
- `GET /api/user/get/login` → `{"code":0,"data":{"id":"2069","userName":null,...,"loginToken":null},"message":"ok"}`：**`id` 为字符串**。
- 结论：spec 的 `integer/int64` ↔ 运行时 **string**（133 处），`string/date-time` ↔ 运行时 **`yyyy-MM-dd HH:mm:ss` 字符串**（非 ISO、非 `Date`）。

### 2.3 生成器能力（npm 核验）

- `openapi-typescript-codegen@0.32.0`：README 声明 **支持 OpenAPI v2.0 与 v3.0**；bin `openapi`；CLI：`--input/-i`、`--output/-o`、`--client/-c [fetch|xhr|node|axios|angular]`、`--name`、`--useOptions`、`--useUnionTypes`、`--exportCore <value>`（默认 true）、`--exportServices <value>`（默认 true）、`--exportModels <value>`（默认 true）、`--exportSchemas <value>`（默认 false）、`--indent [4|2|tab]`、`--postfixServices`、`--request <value>`。
- README **未列出 `--templates`**（备选 B 需执行期核验，不作为默认）。
- 0.32.0 对 `integer/int64` 的默认映射为 `number`（需 D-3 归一化）；对 `string/date-time` 期望映射为 `string`（执行期核验）。

### 2.4 前端现状（F0 后）

- `caspUniapp/src/api/`：`http.ts`（`request/get/post`，解包 `code===0`、40100 清 token、`ApiError`）、`token.ts`、`base-url.ts`（条件编译二维 baseURL）、`types.ts`（`BaseResponse<T>`/`PageResult<T>`/`ApiError`）；`src/utils/notify.ts`；探针页 `src/pages/index/index.vue`。
- 无 `src/api/generated`、无 `src/api/modules`、无 `src/api/index.ts`、无 `scripts/`、无 `gen:api` 脚本。
- `package.json` 现有脚本：`dev:h5`/`dev:mp-weixin`/`build:h5`/`build:mp-weixin`/`type-check`。

### 2.5 上游交接接收

| 上游结论 | F1 接收口径 |
| --- | --- |
| F0 G-F0-4 真机待补 | **用户 2026-12-21 裁决放行**；真机 `.env` 验证并入 §6.3 F6 门禁，F1 不阻塞 |
| F0 DV-F0-01（Redis 需手动启动） | F1 若需登录态抽样，先确认 6379 存活（本轮实测存活，PID 7428） |
| F0 凭据内存处理范式（DV-F0-07） | F1 沿用：token/口令不落盘，仅脱敏摘要入证据 |
| 前端开发文档 §10 仍写 hey-api | D-14：F1 build 回写 |
| appid 三处不一致（D-7） | F1 不涉及，继续挂 §6.3 前置 |

---

## 3. 技术方案

### 3.1 生成流水线（`gen:api`）

```
npm run gen:api
  └─ node scripts/gen-api.mjs [--input <url|file>] [--out src/api/generated]
       1) 拉取 /v2/api-docs（默认 http://localhost:8101/api/v2/api-docs；可用 --input 覆盖）
       2) 规格归一化：递归将 { type:"integer", format:"int64" } → { type:"string" }（删除 format）
          —— 覆盖 definitions / paths.parameters / responses.schema / items / additionalProperties 全树
       3) 落盘快照 target/fx-http/F1-api-docs-normalized.json（证据；原始快照另存 F1-api-docs-raw.json）
       4) 调用 openapi：--input <normalized.json> --output src/api/generated
          --exportModels true --exportCore false --exportServices false --exportSchemas false
          --useUnionTypes --indent 2
       5) 输出生成摘要：模型文件数、总字节、归一化改写计数（int64→string 数量）
```

约束：
- `src/api/generated` **禁止手改、禁止新增文件**；需要说明时写在本三件套与根 plan，不放进生成目录。
- 脚本位于 `caspUniapp/scripts/`（Node 构建期），**不读 `process.env`**（URL 通过常量 + `--input` 参数）；`src/**` 继续零 `process.env`。
- 生成必须**可重复**：同一输入两次生成产物清单与 SHA256 一致（G-F1-4）。
- 归一化只改 `int64`（D-3），不改 `int32`/`number`/`boolean`/`date-time`（D-4 仅核验）。

### 3.2 目录与文件（新增/改动面）

```
caspUniapp/
├── package.json                    # 改：devDependency + "gen:api" 脚本
├── scripts/gen-api.mjs             # 新增：拉取 + 归一化 + 调用 openapi + 摘要
└── src/api/
    ├── generated/                  # 新增（生成物，禁止手改）：models/*.ts + index.ts
    ├── modules/                    # 新增：65 端点封装
    │   ├── user.ts  activity.ts  activityCategory.ts  signUp.ts  checkIn.ts
    │   ├── feedback.ts  credit.ts  notification.ts  dashboard.ts  operationLog.ts
    │   └── wx.ts  file.ts
    ├── index.ts                    # 新增：统一导出（modules + 常用类型）
    ├── http.ts                     # 不改行为（仅在需要时补二进制/上传辅助，见 §3.4）
    └── types.ts                    # 改：删除 PageResult；保留 BaseResponse<T> 信封 + ApiError
```

模块封装规范（每个端点一个函数）：

```ts
// 示例：src/api/modules/activity.ts（路径不含 /api；方法与 body 以 spec 为准）
import type { ActivityQueryRequest, PageActivityVO, ActivityVO } from '@/api/generated'
import { post } from '@/api/http'

/** 公开活动分页（POST /api/activity/list/page/vo） */
export function listActivityPage(body: ActivityQueryRequest): Promise<PageActivityVO> {
  return post<PageActivityVO>('/activity/list/page/vo', body as unknown as Record<string, unknown>)
}
```

- 返回类型 = 响应 `BaseResponse«X»` 的 `data` 类型（`http.ts` 已解包）；`BaseResponse«long»`/`«string»`/`«boolean»` → `Promise<string>`/`Promise<string>`/`Promise<boolean>`。
- 入参类型来自 body/query 的 `$ref` 模型；GET 无 body 的端点用 `get<T>(url, query?)`。
- **不引用**生成物 services/core；不新增运行时依赖。

### 3.3 类型对齐规则（写入 build 与文档）

| 场景 | spec | 运行时 | 生成类型（归一化后） |
| --- | --- | --- | --- |
| ID / 计数（`Long`） | `integer/int64` | `"1"` / `"2069"` | `string` |
| 状态 / 排序（`Integer`） | `integer/int32` | `1` | `number` |
| 日期时间 | `string/date-time` | `"2026-12-16 10:47:15"` | `string`（**核验非 `Date`**） |
| 分页 | `Page«X»`（已平铺） | `records/total/size/current/pages`（`total/current/size/pages` 为 string） | `PageX` 模型，字段无丢失 |
| 泛型包装 | `BaseResponse«X»` | `code/data/message` | 仅作 `data` 类型来源；信封仍用 `types.ts` 的 `BaseResponse<T>` |

### 3.4 特殊端点

- **上传**（`src/api/modules/file.ts`）：`uni.uploadFile({ url: BASE_URL + '/file/upload', filePath, name: 'file', formData: { biz }, header: { 'X-Login-Token': token } })` → 解析 JSON → `code===0` 解包返回 string；失败抛 `ApiError`。**不走 `http.ts`**。
- **导出**（`signUp.ts` / `credit.ts`）：`exportSignUp(body): Promise<{ data: ArrayBuffer; header: Record<string, string> }>`，内部 `uni.request({ responseType: 'arraybuffer' })`，并**先判 `Content-Type`**（非二进制则按 JSON 解析 `message` 抛 `ApiError`）；**落盘实现留 F4**（DV-FE-01）。
- **非业务端点**（`/api/`、`/api/setMenu`）：不封装。

### 3.5 门禁取证脚本要点（D-11）

- 覆盖脚本：解析 spec → 过滤业务 operation（排除 `/api/` 与 `/api/setMenu`）→ 收集 `parameters[].schema.$ref`、`parameters[].type`（query/formData）、`responses.200.schema.$ref` → 映射到生成模型名（按生成器命名规则清洗 `«»`）→ 核对 `src/api/generated/models/*.ts` 存在且 `index.ts` 导出；输出 65 行覆盖表。
- 抽样比对：curl 实测 5+ 端点响应 JSON，与生成模型字段类型逐项比对（脚本输出差异表，重点 `id/total/current/size/pages` 为 string、`createTime` 为 string、`status/sort` 为 number）。
- 泛型核验：输出 `Page«FeedbackVO»` / `FeedbackPageVO` / `BaseResponse«Page«FeedbackVO»` 等模型名映射与字段清单，检查清洗后无非法标识符、无重名冲突。
- 运行时扫描：`src/**`（含 `generated/`）检索 `axios|fetch\(|XMLHttpRequest|ApiClient|CancelablePromise` → 期望 0（`fetch(` 需排除注释/字符串误报，脚本按需精确匹配）。

---

## 4. 数据、环境与清理

- **零 DDL / 零物理删除**；不执行 `sql/create_table.sql`。
- 写库仅在需要登录态抽样时发生：注册 1 个 `fx` 前缀账号（`user` +1、`operation_log` 追加）；阶段末 `UPDATE user SET deleteTime=NOW() WHERE id=<fxId> AND userAccount LIKE 'fx%' AND deleteTime IS NULL`（先 SELECT 计数、记录影响行数、清理后残留扫描 0）；Redis 显式 `DEL casp:auth:token:{token}`（禁 `FLUSHDB`），记录 `DBSIZE` 前后值。
- 凭据：token/口令仅在单条命令内存中流转，**不写入任何文件**；证据只记存在性与长度。
- 环境：启动现有 jar（dev，8101），阶段末停 jar 并确认 8101 释放；MySQL/Redis 不停；不启 `CASP_WX_ENABLED`、不注入 COS。
- 对账：阶段末复核 `user=4 / activity=2 / activity_category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426` 基线与 `operation_log` 只增。

---

## 5. 测试与取证计划

F1 不引入测试框架；验证 = 生成 + 静态核对脚本 + `type-check` + 双端 build + curl 抽样。

| 编号 | 场景 | 动作 | 期望 |
| --- | --- | --- | --- |
| **T-F1-00** | 环境基线 | node/npm、8101、Redis、jar、`src` 现状快照 | 与 §2 一致，落 `F1-T00-baseline.txt` |
| **T-F1-01** | 安装生成器 | `npm install`（新增 devDependency） | 退出码 0；lock 更新；`npx openapi --version` 可用 |
| **T-F1-02** | 生成（第一次） | 启动 jar → `npm run gen:api` | 退出码 0；`src/api/generated` 仅 models；记录模型文件数/字节、int64→string 改写计数、原始与归一化快照 |
| **T-F1-03** | 覆盖 65 端点 | 覆盖脚本 | 65 条 operation 的入参/响应类型均在生成物中；模块路径覆盖 65 条 |
| **T-F1-04** | 抽样 ≥5 端点 | curl 5+ 端点（含 `Page«FeedbackVO»`/`FeedbackPageVO`、`BaseResponse«long»`、`LoginUserVO`、分页、int64 id） | 逐字段类型比对无差异（id/total/current 为 string、日期为 string、status/sort 为 number） |
| **T-F1-05** | 泛型/继承核验 | 输出模型名映射与字段清单 | `Page«FeedbackVO»`/`FeedbackPageVO` 字段无丢失；清洗后模型名合法、无重名冲突 |
| **T-F1-06** | 可重复生成 | 再次 `npm run gen:api` | 文件清单与 SHA256 与第一次一致 |
| **T-F1-07** | 无运行时 | 扫描 `src/**`（含 generated） | `axios/fetch/XMLHttpRequest/ApiClient/CancelablePromise` 命中 0；业务代码无 `import` 生成物 services/core |
| **T-F1-08** | 模块封装 | 65 端点模块 + `index.ts` | `type-check` 0 error；模块内路径无 `/api` 前缀；无直接 `uni.request`（除 `http.ts` 与上传封装） |
| **T-F1-09** | 回归 | `type-check` + `build:h5` + `build:mp-weixin` + `process.env` 扫描 | 全部 0 error / EXIT=0 / 0 命中 |
| **T-F1-10** | 探针页冒烟（可选） | H5 探针页用新模块拉分类 | `code=0`、5 条（证明模块封装可用） |
| **T-F1-11** | 清理与对账 | 停 jar、清理 `fx`（若创建）、Redis DEL、基线复核、凭据复扫 | 8101 FREE；残留 0；基线一致；凭据 0 命中 |

---

## 6. 风险、回滚与偏差管理

| 风险 | 影响 | 缓解 |
| --- | --- | --- |
| **int64→number 与运行时 string 不符**（133 处） | ID 精度丢失、比较/存储错误（P0） | D-3 规格归一化；抽样逐字段比对；门禁 G-F1-2 强制核验 |
| 归一化误伤（把非 Long 的整型改错） | 类型错误 | 仅改 `format:"int64"`；`int32` 保持 number；抽样验证 `code/sort/status` 为 number |
| 生成器把 `date-time` 生成为 `Date` | 序列化漂移为 ISO8601，违反 §3.3-2 | 执行期核验；若出现则在归一化中处理并登记 DV；业务层统一按字符串处理 |
| `«»` 泛型名清洗后重名/非法标识符 | 编译失败或类型错乱 | 门禁 G-F1-3 核验模型名映射与冲突；必要时在归一化阶段重命名（登记 DV） |
| 生成物含 services/core 运行时 | 小程序不可执行（P0） | D-2 固定 `--exportCore false --exportServices false`；G-F1-4 扫描 0 命中 |
| 生成不可重复（时间戳/顺序差异） | 门禁 ④ 不达标 | 固定参数 + 同一输入两次比对 SHA256；如因生成器写入顺序导致差异，改为比对归一化内容哈希并登记 DV |
| 后端未启动 / 文档不可读 | 无法生成 | 先启动现有 jar；`--input` 支持本地快照兜底（`target/fx-http/F0-T05-api-docs.json`） |
| 模块封装 65 端点工作量与遗漏 | 覆盖不全 | 由 spec 驱动生成「端点 → 方法/路径/入参/响应」矩阵，逐条实现并用脚本核对覆盖 |
| 误改 `src/api/generated` | 生成物污染 | 目录禁止手改；每次生成前后比对清单 |
| 误触后端证据/环境 | `target/r9-http` 丢失、MySQL/Redis 中断 | 不跑 `mvn clean`、不重新打包、不停 MySQL/Redis；只启停自建 jar |
| 范围膨胀（提前做 F2/F3/F4） | 阶段失焦 | D-15 + §1.3；task 阶段逐条对照 |

**回滚点**：前端改动均为新增文件 + `package.json`/`types.ts` 小改（本轮不 commit）→ 回滚 = 删除 `src/api/generated`、`src/api/modules`、`src/api/index.ts`、`scripts/gen-api.mjs`，还原 `package.json`/`types.ts`（F0 状态可从 F0 build §1 复原）；数据库仅 `fx` 逻辑删除（无需物理回滚）；Redis 仅显式 `DEL`；jar 停止即可。

**偏差通道**：统一编号 `DV-F1-NN`，登记在 build §9（现象/证据 → 根因 → 修改文件与行为 → 回归与未重放边界），必要时回写根 plan §2.3/§12。预留：归一化范围调整、模型重命名、生成器参数微调、日期类型处理、抽样端点替换。

---

## 7. 验收命令与证据清单

```powershell
# 环境与基线
node -v; npm -v; netstat -ano | Select-String ":8101|:6379.*LISTENING"
Get-ChildItem caspUniapp\src -Recurse -File | Select-Object FullName,Length

# 依赖与生成（在 caspUniapp/ 下）
npm install --no-fund --no-audit                     # F1-T01-npm-install.log
npx openapi --version
# 后端（不重新打包）
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar  # 后台，记录 PID/日志
npm run gen:api                                       # F1-T02-gen-1.log（+ 归一化快照）
npm run gen:api                                       # F1-T06-gen-2.log（可重复性）
# 核对
node scripts/verify-coverage.mjs                      # F1-T03-coverage.txt（65 端点）
node scripts/verify-sample.mjs                        # F1-T04-type-diff.txt（≥5 端点）
node scripts/verify-models.mjs                        # F1-T05-generic-models.txt
# 回归
npm run type-check; npm run build:h5; npm run build:mp-weixin
# 收尾：停 jar → 8101 FREE → fx 逻辑删除（若创建）→ Redis DEL → 凭据复扫
```

证据目录：`target/fx-http/`（沿用 F0 约定，文件名带 `F1-` 前缀；凭据类临时文件不入证据，收尾复扫）。辅助脚本（`scripts/verify-*.mjs`）为取证工具，纳入本轮交付并记录。

---

## 8. 对 F2（鉴权与登录）的交接备忘（plan 预判，build 定稿）

1. **接口层就绪**：`src/api/generated`（models-only）+ `src/api/modules/*`（65 端点）+ `src/api/index.ts`；F2 直接复用 `user`/`wx` 模块做登录、绑定、会话。
2. **类型口径**：ID/计数为 `string`、日期为 `string`（`yyyy-MM-dd HH:mm:ss`）、状态为 `number`；枚举取值语义以《前端开发文档》为准。
3. **F2 需注意**：`/wx/mini/*` body 参数名为 `request`；`/user/get/login` 返回 `LoginUserVO`（`loginToken` 仅登录接口返回）；`40100`/`40101`/`40330`/`40331`/`40337` 处理在 `http.ts` + 业务层；小程序仅 `X-Login-Token`。
4. **F1 遗留待办**：真机 `.env` 验证（并入 §6.3 F6）、appid 三处不一致确认（D-7）、导出分端落盘（F4）、上传 UI（F3/F4）、Pinia 决策（F2）。
5. **可复用资产**：`scripts/gen-api.mjs`（含 int64→string 归一化）、`scripts/verify-*.mjs`（覆盖/抽样/模型核验）、`target/fx-http/F1-*` 证据规范。
