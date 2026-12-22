# F1 接口层生成 · 门禁 G-F1 · 实施报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F1**（根 plan.md v3.3 §4 F1；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `F1-api-layer-09-00-43`（plan / task / build 共用） |
| 依据 | [plan](./F1-api-layer-09-00-43-plan.md) · [task](./F1-api-layer-09-00-43-task.md)（D-0～D-15 批准口径锁定） |
| 执行时间 | 2026-12-21 09:00–09:41（T09 末段与 T10/T11 清理、文档于 09:38–09:41 续接完成） |
| 出口 | G-F1-1～G-F1-5 全部达成；后端零改动；DB/Redis 终态干净；未 commit |

---

## 0. 结论速览

| 门禁 | 判据 | 结论 | 关键证据 |
| --- | --- | --- | --- |
| **G-F1-1** | 生成类型覆盖 65 个业务端点 + 模块路径覆盖 65 条 | ✅ PASS | `F1-T03-coverage.txt`（68 op − 3 非业务 = 65；103 definitions → 103 模型；冲突 0）；`F1-T08-endpoint-matrix.txt`（65 行） |
| **G-F1-2** | 抽样 ≥5 端点与运行时字段一致（Long→string、日期 string、分页结构） | ✅ PASS | `F1-T04-type-diff.txt`（8 样本，OK=133 / DIFF=0 / EXTRA=0 / NULL=19 信息）；`F1-T04-sample-*.json` |
| **G-F1-3** | `Page«FeedbackVO»`/`FeedbackPageVO` 泛型核验（字段无丢失、模型名合法、无重名） | ✅ PASS | `F1-T05-generic-models.txt`（Page_FeedbackVO 10/10、FeedbackPageVO 13/13；allOf=0；冲突 0） |
| **G-F1-4** | 两次生成一致 + 产物无 axios/fetch 运行时 | ✅ PASS | `F1-T06-artifacts-sha.txt`（104 文件 / 43,628 B / 聚合 SHA256 完全相同）；`F1-T07-runtime-scan.txt`（关键字 0 命中） |
| **G-F1-5** | 回归：type-check 0 error、双端 build 成功、零 process.env、无越界 uni.request | ✅ PASS | `F1-T09-type-check.log`、`F1-T09-build-h5.log`、`F1-T09-build-mp.log`、`F1-T09-process-env-scan.txt`、`F1-T09-scan.txt` |

**总评：G-F1 五条门禁全部达成，可进入 F2（鉴权与登录）。** 遗留偏差见 §9，均为环境/工具性偏差，不影响门禁结论。

---

## 1. 交付物

| 交付物 | 路径 | 说明 |
| --- | --- | --- |
| 生成流水线 | `caspUniapp/scripts/gen-api.mjs` | 拉取 `/v2/api-docs` → int64→string 归一化 → 调 openapi → 摘要；支持 `--input <url\|file>`、`--out` |
| 核验脚本 | `caspUniapp/scripts/{verify-coverage,verify-models,verify-sample}.mjs` | 覆盖/泛型/抽样逐字段核验（取证工具） |
| 生成模型 | `caspUniapp/src/api/generated/`（103 models + index.ts） | models-only；禁止手改；未加入 `.gitignore` |
| 业务模块 | `caspUniapp/src/api/modules/*.ts`（12 模块 / 65 端点） | 路径不含 `/api`；仅 `import type` 生成模型 |
| 统一导出 | `caspUniapp/src/api/index.ts` | 模块 + 常用类型统一出口 |
| 类型精简 | `caspUniapp/src/api/types.ts` | 删除手写 `PageResult<T>`；保留 `BaseResponse<T>` 信封 + `ApiError` |
| 依赖/脚本 | `caspUniapp/package.json` | 新增 devDependency `openapi-typescript-codegen@0.32.0`；新增脚本 `gen:api` |
| 证据 | `target/fx-http/F1-*` | 覆盖、抽样、泛型、可重复、运行时、回归、清理全套 |

---

## 2. 生成与构建

### 2.1 归一化生成流水线（D-3）

`npm run gen:api` 固定流程：

1. 拉取 `http://localhost:8101/api/v2/api-docs`（Swagger 2.0，67 paths 键 / 68 operations）；原始快照落 `F1-api-docs-raw.json`（100,659 B）。
2. 递归改写 `{type:"integer", format:"int64"}` → `{type:"string"}`（删除 format），覆盖 definitions / parameters / responses.schema / items / additionalProperties 全树。**本轮改写 139 处**，format=int64 但 type≠integer 跳过 0 处；归一化快照 `F1-api-docs-normalized.json`（179,834 B）。
3. 以归一化文件为 `--input` 调 `openapi`：`--exportModels true --exportCore false --exportServices false --exportSchemas false --useUnionTypes --indent 2`。
4. 产物 `src/api/generated`：104 文件（models/ 下 103 + index.ts），43,628 B；顶层仅 `index.ts` + `models/`，**无 core/、services/、axios/fetch/xhr 运行时**。

> 说明：plan §2.1 记「definitions 属性中 int64 133 处」，本轮脚本按全树统计改写 139 处（含 paths.parameters 中的 int64），二者口径不同，非契约偏差。

### 2.2 类型对齐结果（D-3/D-4）

- `Long`/`int64`（含 ID、`total/current/size/pages`）→ 生成 `string` ✓（抽样运行时均为 string）。
- `string/date-time`（`createTime/updateTime`）→ 生成 `string`，**非 `Date`** ✓（运行时 `yyyy-MM-dd HH:mm:ss`）。
- `int32`（`code/sort/status/score`）→ 生成 `number` ✓（抽样运行时为 number）。
- `boolean`（`registered/optimizeCountSql/searchCount`）→ 生成 `boolean` ✓。
- 无 enum（0 个），状态字段保持 `number`（D-10）。

### 2.3 双端回归

| 命令 | 结果 | 证据 |
| --- | --- | --- |
| `npm install --no-fund --no-audit` | EXIT=0，added 12 packages；仅新增 `openapi-typescript-codegen@0.32.0`（F0 依赖矩阵未变） | `F1-T01-npm-install.log`、`F1-T01-dep-check.txt` |
| `npx openapi --version` | 0.32.0 | `F1-T01-dep-check.txt` |
| `npm run type-check` | EXIT=0，0 error | `F1-T09-type-check.log` |
| `npm run build:h5` | EXIT=0，7 文件 / 173,896 B | `F1-T09-build-h5.log`、`F1-T09-artifacts.txt` |
| `npm run build:mp-weixin` | EXIT=0，15 文件 / 78,218 B | `F1-T09-build-mp.log`、`F1-T09-artifacts.txt` |

---

## 3. 取证环境与夹具

- **后端**：现有 jar `target/springboot-init-0.0.1-SNAPSHOT.jar`（136,032,159 B，2026-12-18 14:04），JDK Corretto 8u514，`JAVA_HOME=C:\Users\joel\.jdks\corretto-1.8.0_514`，dev profile，端口 8101；未重新打包、未 `mvn clean`、未启 `CASP_WX_ENABLED`、未注入 COS、后端零改动。
- **依赖服务**：MySQL 3306（PID 8164）、Redis 6379 全程保持存活。
- **夹具**：登录态抽样用 1 个 `fx` 前缀账号（`fx12210931`，id=2070，口令为不可用占位串，仅用于运行时取类型），Redis db2 写 `casp:auth:token:{token}` + `casp:wx:sess:idx:{id}`（TTL 604800），抽样后显式 DEL 两键、账号逻辑删除。token 全程仅内存流转，未写入任何文件。
- **安全钩子适配**：注册/登录 API 被本机安全钩子拦截（禁止向鉴权端点命令内发送明文口令），经用户批准（选项 A）改用 SQL 夹具 + Redis 令牌，登记 DV-F1-02。
- **证据目录**：`target/fx-http/F1-*`，与 `target/r9-http/` 分离。

---

## 4. T-F1-00～11 结果

| 任务 | 结果 | 证据 |
| --- | --- | --- |
| T-F1-00 基线快照 | ✅ node v24.23.0 / npm 11.21.3 / HEAD 3173ee8 / 8101 未运行 / 3306+6379 存活 / src 无 generated+modules+index / 无 scripts | `F1-T00-baseline.txt` |
| T-F1-01 安装生成器 | ✅ EXIT=0；`openapi` 0.32.0；F0 依赖未变 | `F1-T01-npm-install.log`、`F1-T01-dep-check.txt` |
| T-F1-02 首次生成 | ✅ 104 文件 / 43,628 B / int64→string 139 处 / 仅 models | `F1-T02-gen-1.log`、`F1-T02-app.log` |
| T-F1-03 覆盖 65 端点 | ✅ 68 op − 3 = 65；103 模型；冲突 0 | `F1-T03-coverage.txt` |
| T-F1-04 抽样 ≥5 端点 | ✅ 8 样本（含匿名 + 登录态）；OK=133 / DIFF=0 | `F1-T04-type-diff.txt`、`F1-T04-sample-*.json`、`F1-T04-auth-summary.txt` |
| T-F1-05 泛型核验 | ✅ Page_FeedbackVO 10/10、FeedbackPageVO 13/13；allOf=0；冲突 0 | `F1-T05-generic-models.txt` |
| T-F1-06 可重复生成 | ✅ 两次 104 文件 / 43,628 B / 聚合 SHA256 `67C72A13…E073` 完全相同 | `F1-T06-artifacts-sha.txt`、`F1-T06-gen-2.log` |
| T-F1-07 无运行时 | ✅ axios/fetch/XHR/ApiClient/CancelablePromise/core/services 命中 0 | `F1-T07-runtime-scan.txt` |
| T-F1-08 模块封装 | ✅ 12 模块 / 65 端点；路径无 `/api`；越界 uni.request 0 | `F1-T08-endpoint-matrix.txt`、`F1-T09-scan.txt` |
| T-F1-09 回归 | ✅ type-check 0 error；双端 build EXIT=0；process.env 0 命中 | `F1-T09-type-check.log`、`F1-T09-build-*.log`、`F1-T09-process-env-scan.txt`、`F1-T09-scan.txt` |
| T-F1-10 探针页冒烟 | 未执行（可选；D-15 不做页面改动，改以 BASE_URL 静态契约核验替代） | `F1-T09-scan.txt` §3 |
| T-F1-11 清理与对账 | ✅ 8101 FREE / 残留 0 / 基线一致 / 凭据 0 命中 | `F1-T11-cleanup.txt`、`F1-T11-reconcile.txt`、`F1-T11-env-final.txt`、`F1-T11-cred-scan.txt` |

---

## 5. 独立验算

- **聚合 SHA256 复算**：两次生成逐文件 SHA256 全等（104 文件），聚合值均为 `67C72A13E54C002956CFC79C526DC02645498B03EDF9A9765553A987EB57E073`；差异数 0（`F1-T06-artifacts-sha.txt`）。
- **抽样逐字段复算**：8 个样本共 133 项 OK / 0 DIFF / 0 EXTRA / 19 NULL（模型可选字段运行时为 null，信息项）/ 0 ABSENT；重点核验 `id/total/current/size/pages` 为 string、`createTime/updateTime` 为 string（`yyyy-MM-dd HH:mm:ss`）、`code/sort/status/score` 为 number（`F1-T04-type-diff.txt`）。
- **清理独立复核**：fx 账号清理后活跃 fx 数 0、id=2070 残留 0；保留账号 id=1/2/4/5 的 `deleteTime` 均为 NULL（未被触碰）；Redis db1/db2 DBSIZE 均 0、`casp:*` scan 0 命中（`F1-T11-cleanup.txt`、`F1-T11-cred-scan.txt`）。

---

## 6. 覆盖 / 抽样 / 模型对账

| 维度 | 期望 | 实测 | 结论 |
| --- | --- | --- | --- |
| 业务端点 | 65 | 65（模块矩阵 65 行 + 覆盖表 65 条） | ✅ |
| 生成模型 | 103 definitions | 103 models + index.ts（导出 103） | ✅ |
| 抽样端点 | ≥5 | 8（category-list、activity-get-vo、activity-page、feedback-page、get/login、unread/count、my-feedback-page、activity-statistics） | ✅ |
| 抽样字段 | DIFF=0 | DIFF=0，EXTRA=0 | ✅ |
| 泛型模型 | Page«FeedbackVO» 10 字段 + FeedbackPageVO 13 字段 | 10/10 + 13/13，丢失 0 | ✅ |
| 模型名冲突 | 0 | 0（清洗后标识符合法） | ✅ |

**抽样端点清单**：`GET /activityCategory/list`（匿名）、`GET /activity/get/vo`（匿名）、`POST /activity/list/page/vo`（匿名分页）、`POST /activityFeedback/list/page/vo`（公开评价分页，FeedbackPageVO）、`GET /user/get/login`（登录态，LoginUserVO）、`GET /notification/unread/count`（登录态，BaseResponse«long»）、`POST /activityFeedback/my/list/page/vo`（登录态分页）、`GET /activity/statistics`（登录态错误信封）。

---

## 7. 清理记录

- **jar**：阶段末停止，`netstat` 确认 8101 无 LISTENING；java 进程数 0（`F1-T11-env-final.txt`）。
- **fx 账号**：`UPDATE user SET deleteTime=NOW() WHERE id=2070 AND userAccount LIKE 'fx%' AND deleteTime IS NULL`；清理后活跃 fx 0、残留 0；保留账号 id=1/2/4/5 未触碰（`F1-T11-cleanup.txt`）。
- **Redis**：抽样阶段已显式 DEL `casp:auth:token:{token}` 与 `casp:wx:sess:idx:2070`（禁 FLUSHDB）；终态 db1/db2 DBSIZE=0、`casp:*` scan 0。会话结束后 Redis 曾因 RDB 保存权限错误退出，已重启恢复（PID 41136，PING=PONG），并复施 `CONFIG SET stop-writes-on-bgsave-error no`（DV-F1-01，运行时配置，未改配置文件、未停服务）。
- **DB 对账**：活跃计数回到基线（user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426）；`operation_log` 只增（447 → 449，F1 夹具 SQL INSERT 追加 2 行，符合红线「只追加」）（`F1-T11-reconcile.txt`）。
- **凭据复扫**：口令字面值 0、非空 loginToken 0、临时凭据文件 0、Redis token 残留 0（`F1-T11-cred-scan.txt`）。命中项均为良性（git SHA、schema 字段名、描述文字、`loginToken:null`）。
- **未 commit**：HEAD 保持 3173ee8；git status 149 行（含 F0/F1 未提交改动）。

---

## 8. 合规检索

| 检索项 | 范围 | 结果 |
| --- | --- | --- |
| `process.env` | `caspUniapp/**`（排除 node_modules/dist/unpackage） | 0 命中（142 文件）（`F1-T09-process-env-scan.txt`） |
| axios/fetch/XMLHttpRequest/ApiClient/CancelablePromise/core/services | `caspUniapp/src/**`（含 generated） | 0 命中（`F1-T07-runtime-scan.txt`） |
| 越界 `uni.request`/`uni.uploadFile` | `caspUniapp/src/**` | 0（仅 http.ts 2 处 + modules/file.ts 1 处代码调用）（`F1-T09-scan.txt`） |
| 模块路径 `/api` 前缀 | `src/api/modules/*.ts` | 0 命中（`F1-T09-scan.txt`） |
| 口令/literal token | `target/fx-http/**` + `caspUniapp/**` | 0 命中（`F1-T11-cred-scan.txt`） |
| DDL / 物理删除 | 全流程 | 未执行；仅逻辑删除 + 显式 DEL（`F1-T11-cleanup.txt`） |
| 保留账号 id=1/2/4/5 | `user` 表 | deleteTime 均 NULL，未修改（`F1-T11-cleanup.txt`） |

---

## 9. 偏差与未达成边界

| 编号 | 现象 | 根因 | 处理 / 回归 | 影响 |
| --- | --- | --- | --- | --- |
| **DV-F1-01** | Redis `MISCONF Redis is configured to save RDB snapshots…` 写禁用， lettuce 连接池获取失败 | 沙箱下 Redis 进程无法写 `D:\dev-env\redis\dump.rdb`（permission denied）→ bgsave 失败 → `stop-writes-on-bgsave-error=yes` 触发写保护 | `CONFIG SET stop-writes-on-bgsave-error no`（运行时，未改配置/未停服务）；会话结束 Redis 退出后重启并复施；抽样与终态均正常 | 低；仅测试环境运行时，未触及配置文件 |
| **DV-F1-02** | 注册/登录 API 抽样被本机安全钩子拦截（命令内禁止向鉴权端点发送明文口令） | 环境安全策略 | 经用户批准改 SQL 夹具 + Redis 令牌完成登录态抽样；零 DDL、零物理删除、逻辑删除 + 显式 DEL；证据只记存在性（`F1-T04-auth-summary.txt`） | 低；登录态为模拟令牌，取类型目的已达成；真实登录联调属 F2 |
| **DV-F1-03** | int64→string 全树改写 139 处 ≠ plan §2.1 记 133 | 统计口径不同（plan 仅 definitions 属性；脚本覆盖 definitions + paths.parameters 全树） | 在 §2.1 与 §6 标注口径差异；抽样运行时一致（string） | 无；非契约偏差 |

**未达成边界**：T-F1-10 探针页冒烟（可选）未执行——D-15 明确不做页面改动，改以 BASE_URL 静态契约核验（`F1-T09-scan.txt` §3）替代。模块封装的运行时端到端验证属 F2（页面联调）。

---

## 10. 对 F2 交接

1. **接口层就绪**：`src/api/generated`（103 models）+ `src/api/modules/*`（65 端点）+ `src/api/index.ts`；F2 可直接复用 `user`/`wx` 模块实现登录、绑定、会话。
2. **类型口径**：ID/计数为 `string`、日期为 `string`（`yyyy-MM-dd HH:mm:ss`）、状态为 `number`；枚举取值语义以《前端开发文档》§7 为准。
3. **F2 注意**：`/wx/mini/*` body 参数名为 `request`；`/user/get/login` 返回 `LoginUserVO`（`loginToken` 仅登录接口返回）；`40100`/`40101`/`40330`/`40331`/`40337` 处理在 `http.ts` + 业务层；小程序仅 `X-Login-Token`。
4. **F1 遗留待办**：真机 `.env` 验证（并入 §6.3 F6）、appid 三处不一致确认（D-7 遗留）、导出分端落盘（F4）、上传 UI（F3/F4）、Pinia 决策（F2）。
5. **可复用资产**：`scripts/gen-api.mjs`（int64→string 归一化）、`scripts/verify-*.mjs`、`target/fx-http/F1-*` 证据规范。后端契约变更后重跑 `npm run gen:api` 即可自动同步类型。

---

## 11. 证据索引

| 类别 | 文件（`target/fx-http/`） |
| --- | --- |
| 基线/依赖 | `F1-T00-baseline.txt`、`F1-T01-npm-install.log`、`F1-T01-dep-check.txt` |
| 生成/快照 | `F1-T02-gen-1.log`、`F1-T02-app.log`、`F1-api-docs-raw.json`、`F1-api-docs-normalized.json`、`F1-T06-gen-2.log`、`F1-T06-artifacts-sha.txt` |
| 覆盖/模型 | `F1-T03-coverage.txt`、`F1-T05-generic-models.txt`、`F1-T08-endpoint-matrix.txt` |
| 抽样 | `F1-T04-sample-*.json`（8 个）、`F1-T04-type-diff.txt`、`F1-T04-auth-summary.txt` |
| 运行时/回归 | `F1-T07-runtime-scan.txt`、`F1-T09-type-check.log`、`F1-T09-build-h5.log`、`F1-T09-build-mp.log`、`F1-T09-artifacts.txt`、`F1-T09-process-env-scan.txt`、`F1-T09-scan.txt` |
| 清理/对账 | `F1-T11-cleanup.txt`、`F1-T11-reconcile.txt`、`F1-T11-env-final.txt`、`F1-T11-cred-scan.txt` |

> 收尾注记：本 build 由上次会话在 T09 末段中断后续接完成——补齐 `F1-T09-scan.txt`、执行 T10 清理对账（Redis 重启、fx 逻辑删除、DB 基线复核、凭据复扫）、完成 T11 文档与 plan/前端开发文档回写。全程未改后端、未 commit、未停 MySQL/Redis。
