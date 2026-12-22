# F1 接口层生成 · 门禁 G-F1 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F1**（根 plan.md v3.3 §4 F1；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `F1-api-layer-09-00-43`（与 plan/build 共用） |
| 时间 | 2026-12-21（plan 09-00-43） |
| 依据 | [./F1-api-layer-09-00-43-plan.md](./F1-api-layer-09-00-43-plan.md)（已评审，用户批准 D-0～D-15 默认口径） |
| 出口 | G-F1-1～G-F1-5 全部可测结论；`src/api/generated`（models-only）+ 65 端点模块封装；`type-check`/双端 build 不回退；后端零改动；DB/Redis 终态干净 |
| 编码基线 | 前端：uni-app + Vue3（Vite/CLI）· TS strict · `@dcloudio/* 3.0.0-alpha-5020720260921001` · `vue 3.4.21` · `vite 5.2.8` · npm；生成器 `openapi-typescript-codegen@0.32.0`（devDependency）；后端只读不改（Spring Boot 2.7.2 / JDK 8 / 8101） |

> **批准口径锁定**（D-0～D-15 最终结论，执行期不得悄悄改口径）：
> - **D-0** 零 DDL、零物理删除、不执行 `sql/create_table.sql`；优先匿名端点抽样；需登录态时注册 1 个 `fx` 前缀账号（`user` +1、`operation_log` 追加），阶段末带主键+前缀条件逻辑删除、Redis 显式 `DEL`（禁 `FLUSHDB`）；保留账号 id=1/2/4/5 与种子数据不触碰；证据落 `target/fx-http/`（`F1-` 前缀）；不停 MySQL/Redis。
> - **D-1** `openapi-typescript-codegen@0.32.0` 作 devDependency（精确锁定）；不引入 swagger2openapi/hey-api；不升级 F0 依赖。
> - **D-2** 生成参数固定 `--exportModels true --exportCore false --exportServices false --exportSchemas false --useUnionTypes --indent 2`；产物仅 models；`src/api/generated` 禁止手改与新增文件；业务代码只 `import type` 模型，运行时走 `src/api/http.ts`。
> - **D-3** `scripts/gen-api.mjs`：拉取 `/v2/api-docs` → 递归把 `{type:"integer",format:"int64"}` 改写为 `{type:"string"}`（删 format）→ 落盘 `target/fx-http/F1-api-docs-normalized.json`（另存 raw）→ 以归一化文件为 `--input` 生成；仅改 int64，int32/number/boolean/date-time 不改；请求侧 int64 以 string 传。
> - **D-4** 日期期望生成 `string`（非 `Date`）；执行期核验，出现异常登记 DV 并在归一化中处理。
> - **D-5** 默认输入 `http://localhost:8101/api/v2/api-docs`（需启动现有 jar，dev，不重新打包、不 `mvn clean`）；支持 `--input <url|file>` 覆盖；脚本与 `src/**` 均**不读 `process.env`**。
> - **D-6** `src/api/generated/` 不加入 .gitignore；本轮不 commit。
> - **D-7** `src/api/types.ts`：保留 `ApiError` 与信封 `BaseResponse<T>`；**删除手写 `PageResult`**（确认无引用）；不改 `http.ts` 行为。
> - **D-8** 覆盖全部 **65 个业务端点**（68 operations − `/api/` POST/GET − `/api/setMenu` GET），模块 `src/api/modules/{user,activity,activityCategory,signUp,checkIn,feedback,credit,notification,dashboard,operationLog,wx,file}.ts` + `src/api/index.ts`；方法/路径/入参/返回以 spec 为准；模块内路径**不含 `/api`**；返回 `Promise<T>`（`http.ts` 已解包 data）；不做页面改动。
> - **D-9** 上传 `uni.uploadFile` 独立封装（`name:'file'`、`formData:{biz}`、带 `X-Login-Token`），不走 `http.ts`；导出仅提供 `arraybuffer` 原始请求封装（先判 `Content-Type`，非二进制按 JSON 抛 `ApiError`），**落盘留 F4**（DV-FE-01）；`/api/`、`/api/setMenu` 不封装。
> - **D-10** spec 无 enum（0 个），状态字段保持 `number`；F1 不引入枚举常量表。
> - **D-11** 门禁取证：覆盖脚本（65 operation → `$ref` → 生成模型存在 + 模块路径覆盖）、抽样 ≥5 端点 curl 逐字段比对、泛型模型字段/命名核验、两次生成 SHA256 一致、运行时关键字扫描 0 命中、回归（type-check/双端 build/`process.env` 扫描）。
> - **D-12** 启动现有 jar（dev，JDK Corretto 8u514）；不启 `CASP_WX_ENABLED`、不注入 COS、不改后端；阶段末停 jar 确认 8101 释放。
> - **D-13** 仅新增 devDependency `openapi-typescript-codegen@0.32.0`；记录 lock 变化。
> - **D-14** build 完成后回写《前端开发文档》§10 与根 plan.md 至 **v3.4**（含 G-F0-4 真机放行裁决记录）。
> - **D-15** 不做页面/交互、导出落盘、上传 UI、Pinia/UI 库/测试框架、小程序登录联调、swagger2openapi、`git commit`、`mvn clean`/重新打包；不在 generated 内手改。

---

## 0. 实施顺序

```
T1 基线快照(T-F1-00)
  → T2 安装生成器(T-F1-01)
  → T3 编写 scripts/gen-api.mjs（拉取+归一化+调用 openapi+摘要）
  → T4 启动 jar + 首次生成(T-F1-02)
  → T5 覆盖/模型核验脚本 + 65 端点矩阵(T-F1-03/05)
  → T6 types.ts 处置 + 65 端点模块封装 + index.ts(T-F1-08)
  → T7 抽样 ≥5 端点 curl 比对(T-F1-04)
  → T8 二次生成可重复性 + 运行时扫描(T-F1-06/07)
  → T9 回归 type-check/双端 build/process.env(T-F1-09) + 探针页冒烟(T-F1-10)
  → T10 清理与对账(T-F1-11)
  → T11 写 build.md + 勾选 task + 回写前端开发文档 §10 + 回写根 plan v3.4
```

---

## 1. 任务清单（可勾选）

### T1 基线快照（T-F1-00）

- [x] 采集到 `target/fx-http/F1-T00-baseline.txt`：`node -v`/`npm -v`、`git rev-parse HEAD`、`git status --short` 行数、8101/6379 端口状态、jar 字节/时间、`caspUniapp/src` 文件清单与字节、`package.json` 现有脚本与依赖版本、DB 9 表活跃计数、`operation_log` 计数、Redis db2 `DBSIZE`。
- [x] 验收：与 plan §2 一致（8101 未运行、Redis 存活、`src/api` 无 generated/modules/index、无 `scripts/`）。

### T2 安装生成器（T-F1-01）

- [x] 在 `caspUniapp/package.json` 的 `devDependencies` 增加 `"openapi-typescript-codegen": "0.32.0"`（精确锁定，不动其他依赖），并新增脚本 `"gen:api": "node scripts/gen-api.mjs"`。
- [x] 执行 `npm install --no-fund --no-audit` → `target/fx-http/F1-T01-npm-install.log`；记录退出码、`package-lock.json` 变化、`npx openapi --version` 输出。
- [x] 验收：安装成功；`openapi` CLI 可用；既有依赖版本未变。

### T3 生成流水线脚本（D-3/D-5）

- [x] 新增 `caspUniapp/scripts/gen-api.mjs`：① 参数解析（`--input <url|file>`、`--out`，默认 `http://localhost:8101/api/v2/api-docs` / `src/api/generated`）；② 拉取（或读本地文件）原始 spec，落盘 `target/fx-http/F1-api-docs-raw.json`；③ 递归归一化：任何对象满足 `type === 'integer' && format === 'int64'` → 置 `type='string'` 并删除 `format`（覆盖 definitions / paths.parameters / responses.schema / items / additionalProperties 全树），统计改写次数；④ 落盘 `target/fx-http/F1-api-docs-normalized.json`；⑤ 以归一化文件为 `--input` 调用 `openapi`（`--output src/api/generated --exportModels true --exportCore false --exportServices false --exportSchemas false --useUnionTypes --indent 2`）；⑥ 输出摘要（模型文件数、总字节、改写计数、耗时、退出码）。
- [x] 约束：脚本不读 `process.env`；不手改 `src/api/generated`；生成前清空 `src/api/generated`（保证可重复）。
- [x] 验收：脚本可执行；归一化只影响 int64；摘要与快照落盘。

### T4 启动 jar + 首次生成（T-F1-02）

- [x] 后台启动现有 jar（`$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`），记录 command id/PID/日志 `target/fx-http/F1-T02-app.log`；等待 `Started`；确认 8101 LISTENING。
- [x] 执行 `npm run gen:api` → `target/fx-http/F1-T02-gen-1.log`；记录模型文件数、字节、int64→string 改写计数、产物目录结构（应只有 `models/*.ts` + `index.ts`，无 `core/`、`services/`）。
- [x] 验收：退出码 0；产物仅 models；`index.ts` 仅导出 models；无 `axios/fetch/xhr` 运行时文件。

### T5 覆盖与模型核验脚本（T-F1-03 / T-F1-05）

- [x] 新增 `caspUniapp/scripts/verify-coverage.mjs`：解析 raw spec → 过滤业务 operation（排除 path `/api/` 与 `/api/setMenu`）→ 断言数量 = **65** → 收集每个 operation 的 body `$ref`、query/formData 参数类型、response200 `$ref`（或无 schema 的二进制）→ 映射为生成模型名（按生成器清洗规则：`«»` 与 `,` 等去除、驼峰拼接）→ 核对 `src/api/generated/models/*.ts` 存在且 `index.ts` 导出 → 输出 `target/fx-http/F1-T03-coverage.txt`（65 行表 + 缺失项）。
- [x] 新增 `caspUniapp/scripts/verify-models.mjs`：输出 `Page«FeedbackVO»`、`FeedbackPageVO`、`BaseResponse«Page«FeedbackVO»`、`BaseResponse«long»`、`Page«UserVO»`、`BaseResponse«List«ActivityCategoryVO»»` 等模型名映射、字段清单与类型；检查清洗后标识符合法、无重名冲突（不同 `«»` 组合不得映射到同一文件）→ `target/fx-http/F1-T05-generic-models.txt`。
- [x] 验收：覆盖表 65 条全部命中；`Page«FeedbackVO»`/`FeedbackPageVO` 字段与 plan §2.1 一致（`countId/current/maxLimit/optimizeCountSql/orders/pages/records/searchCount/size/total` + `avgScore/totalCount/scoreDistribution`）；无模型名冲突。

### T6 类型处置 + 65 端点模块封装（T-F1-08）

- [x] 修改 `caspUniapp/src/api/types.ts`：删除 `PageResult<T>`（确认无引用）；保留 `BaseResponse<T>`（信封）与 `ApiError`。
- [x] 新增 `caspUniapp/src/api/modules/*.ts`（12 个模块：user/activity/activityCategory/signUp/checkIn/feedback/credit/notification/dashboard/operationLog/wx/file）与 `caspUniapp/src/api/index.ts`（统一导出模块与常用类型）。
- [x] 每个端点一个函数：方法/路径取自 spec（**去掉 `/api` 前缀**），入参用 body/query 对应生成模型类型，返回 `Promise<T>`（T = 响应 `BaseResponse«X»` 的 data 类型；`«long»`/`«string»`→`string`，`«boolean»`→`boolean`，`«int»`→`number`）；GET 用 `get`，POST 用 `post`；仅 `import type` 生成模型，不引用 services/core。
- [x] 特殊端点：`file.ts` 用 `uni.uploadFile`（`name:'file'`、`formData:{biz}`、`X-Login-Token`、解包 `code===0`、失败抛 `ApiError`）；`signUp.ts`/`credit.ts` 的导出提供 `arraybuffer` 原始请求封装（返回 `{ data, header }`，先判 `Content-Type`），**不实现落盘**；`/api/`、`/api/setMenu` 不封装。
- [x] 输出端点矩阵证据 `target/fx-http/F1-T08-endpoint-matrix.txt`（65 行：模块 / 函数名 / method / 路径（无 `/api`）/ 入参类型 / 返回类型），并用脚本核对模块路径覆盖 65 条（`F1-T03-coverage.txt` 追加模块覆盖段）。
- [x] 验收：`npm run type-check` 0 error；模块内无 `/api` 前缀；除 `http.ts` 与上传封装外无直接 `uni.request`。

### T7 抽样 ≥5 端点 curl 比对（T-F1-04）

- [x] 选取 ≥5 端点（须含：`Page«FeedbackVO»` 或 `FeedbackPageVO` 的公开评价分页、`BaseResponse«long»`（如 `/notification/unread/count`，需登录）、`LoginUserVO`（`/user/get/login`）、分页 `Page«X»`、含 int64 id 的列表/详情）；优先匿名端点，需要登录时按 D-0 注册 `fx` 账号（凭据仅内存，不落盘）。〔受控偏离 DV-F1-02：注册/登录 API 被本机安全钩子拦截，经用户批准改 SQL 夹具 + Redis 令牌完成登录态抽样；零 DDL、逻辑删除、显式 DEL，见 build §3/§9〕
- [x] 保存响应 `target/fx-http/F1-T04-sample-*.json`；新增 `caspUniapp/scripts/verify-sample.mjs` 或在同脚本中做「响应 JSON 实际类型 vs 生成模型类型」逐字段比对 → `target/fx-http/F1-T04-type-diff.txt`。
- [x] 验收：差异为 0；重点确认 `id/total/current/size/pages` 为 **string**、`createTime/updateTime` 为 **string**（格式 `yyyy-MM-dd HH:mm:ss`）、`code/sort/status` 为 **number**、`records` 为数组且元素字段齐全。

### T8 可重复生成 + 运行时扫描（T-F1-06 / T-F1-07）

- [x] 再次执行 `npm run gen:api` → `target/fx-http/F1-T06-gen-2.log`；比对两次产物的文件清单与逐文件 SHA256 → `target/fx-http/F1-T06-artifacts-sha.txt`（期望完全一致；若因生成器写入顺序导致差异，改为比对归一化内容哈希并登记 DV）。
- [x] 扫描 `caspUniapp/src/**`（含 `generated/`）：`axios`、`fetch(`、`XMLHttpRequest`、`ApiClient`、`CancelablePromise`、`from '../core'`、`from './core'`、`services/` → `target/fx-http/F1-T07-runtime-scan.txt`（期望 0 命中，注释/字符串误报需精确排除并说明）。
- [x] 验收：两次生成一致；运行时关键字 0 命中；业务代码无生成物 services/core 引用。

### T9 回归 + 探针页冒烟（T-F1-09 / T-F1-10）

- [x] `npm run type-check` → `target/fx-http/F1-T09-type-check.log`（0 error）。
- [x] `npm run build:h5` → `F1-T09-build-h5.log`；`npm run build:mp-weixin` → `F1-T09-build-mp.log`（均 EXIT=0，记录产物文件数/字节）。
- [x] `process.env` 扫描（`caspUniapp/**` 排除 `node_modules/`、`dist/`、`unpackage/`）→ `F1-T09-process-env-scan.txt`（0 命中）；`src/**` 直接 `uni.request` 扫描（仅 `http.ts` 与上传封装允许）→ 记录命中清单。
- [x] （可选冒烟）H5 dev 探针页改用新模块（如 `listActivityCategory`）拉分类，确认 `code=0`、5 条 → `target/fx-http/F1-T10-probe-smoke.txt`（如改动探针页需保持 F0 能力不回退）。〔受控偏离：本项可选；D-15 明确不做页面改动，改以 BASE_URL 静态契约核验替代，见 `F1-T09-scan.txt` §3 与 build §9〕
- [x] 验收：全部 0 error / EXIT=0 / 0 命中。

### T10 清理与对账（T-F1-11）

- [x] 停自建 jar（StopCommand/按 PID）→ `netstat` 确认 8101 无 LISTENING；确认 3306/6379 存活 → `target/fx-http/F1-T11-env-final.txt`。
- [x] 若创建了 `fx` 账号：先 SELECT 计数 → `UPDATE user SET deleteTime=NOW() WHERE id=<fxId> AND userAccount LIKE 'fx%' AND deleteTime IS NULL` → 记录影响行数 → 残留扫描 0；Redis 显式 `DEL casp:auth:token:{token}`（禁 `FLUSHDB`），记录 db2 `DBSIZE` 前后值 → `target/fx-http/F1-T11-cleanup.txt`。
- [x] 对账：活跃计数回到基线（`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426`）；`operation_log` 只增（记录入口值与终态值）→ `target/fx-http/F1-T11-reconcile.txt`。
- [x] 凭据复扫：`target/fx-http/**` 与 `caspUniapp/**`（排除 `node_modules/`）中口令字面值与非空 `loginToken` 0 命中 → `target/fx-http/F1-T11-cred-scan.txt`；删除任何临时凭据文件。
- [x] 验收：8101 FREE；残留 0；基线一致；凭据 0 命中；`target/r9-http` 未受影响；未 commit。

### T11 收尾文档

- [x] 写同前缀 `./F1-api-layer-09-00-43-build.md`（§0 结论速览 G-F1-1～5 · §1 交付物 · §2 生成与构建 · §3 取证环境与夹具 · §4 T-F1-00～11 结果 · §5 独立验算 · §6 覆盖/抽样/模型对账 · §7 清理记录 · §8 合规检索 · §9 偏差 DV-F1-NN 与未达成边界 · §10 对 F2 交接 · §11 证据索引）。
- [x] 勾选本文件全部复选框（受控偏离在原行追加标注，不删改原条目）。
- [x] 回写 [前端开发文档](../../2026-12-18/前端开发文档.md) §10：hey-api → openapi-typescript-codegen（models-only、int64→string 归一化、生成命令与纪律、删除 swagger2openapi 回退表述），并同步 §10.x 相关小节与 §11 引用。
- [x] 回写根 `plan.md` 至 **v3.4**：表头（版本/日期/前端基线/当前阶段/关联文档）、§2.3（接口类型行）、§4 F1 状态注记、§10 看板（F0 真机放行裁决 + F1 状态）、§11 下一步、§12 变更记录（新增 v3.4 行）。
- [x] 中文汇报（三件套 `computer://` 链接 + G-F1 门禁结论 + DV/TD + 数据与环境终态 + F2 入口）。
