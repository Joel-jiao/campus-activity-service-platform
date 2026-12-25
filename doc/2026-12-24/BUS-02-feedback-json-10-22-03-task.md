# BUS-02 评价 images 数组等请求体解析错误统一 40000 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | BUS-02 中优先级业务缺陷修复（v3.9.15 → v3.9.16） |
| 主题前缀 | `BUS-02-feedback-json-10-22-03`（与 plan/build 共用） |
| 时间 | 2026-12-24 |
| 依据 | [BUS-02 plan](./BUS-02-feedback-json-10-22-03-plan.md)（用户当轮明确指令修复 BUS-02，D-0～D-5 默认口径） |
| 出口 | G-BUS2-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除/不执行 `create_table.sql`/不 `mvn clean`/不 commit；HTTP 临时用户前缀 `bus02`+时间戳逻辑删除；测试通知按 `createTime >= 2026-12-24` 逻辑清理回 428；保护 admin id=1 与种子数据。D-1 采用**全局异常映射**：`GlobalExceptionHandler` 新增 `@ExceptionHandler(HttpMessageNotReadableException.class)` → `40000`「请求参数格式错误」；不改 `FeedbackAddRequest`/`FeedbackVO` 字段与类型、不放宽 `images` 契约、不改前端与 `ErrorCode`。D-2 日志仅记录根因类名，不打印请求体；`BusinessException`/`RuntimeException` 兜底保持不变。D-3 新增 `GlobalExceptionHandlerTest`（handler 直接调用 1 用例 + MockMvc standalone 3 条解析失败路径），既有全量回归。D-4 dev jar HTTP `T-BUS02-01..03` + 清理对账 `T-BUS02-04`；`CASP_DB_PASSWORD` 仅进程 env，不入文档/证据。D-5 漏洞清单 v1.14（BUS-02 移入已修复、未关闭 21→20、中 1）、根 plan v3.9.16、前端文档 v1.12、F6 检查单注记；不 commit、不处理 BUS-03。

---

## 0. 实施顺序

```
T1 GlobalExceptionHandler 新增 HttpMessageNotReadableException → 40000 handler
 → T2 新增 GlobalExceptionHandlerTest（直接调用 + MockMvc standalone）
 → T3 定向测试 → 全量测试 → 打包
 → T4 dev jar 启动 + T-BUS02-01..03 HTTP 取证
 → T5 清理与收尾（bus02 用户、测试通知、Redis、停 jar、DB/端口对账、凭据复扫）
 → T6 写 build / 勾选 task / 回写根 plan、漏洞清单、前端文档、F6 检查单 / 汇报
```

---

## 1. 任务清单（可勾选）

### T1 代码改造（D-1/D-2）

- [x] `src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java`：新增 import `org.springframework.http.converter.HttpMessageNotReadableException`；新增 `@ExceptionHandler(HttpMessageNotReadableException.class)` 方法 `httpMessageNotReadableExceptionHandler(HttpMessageNotReadableException e)`：`log.warn("请求体解析失败（返回 40000）：{}", e.getMostSpecificCause().getClass().getSimpleName())` + `return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请求参数格式错误");`；中文 Javadoc 说明覆盖范围与不打印请求体
- [x] 保持 `BusinessException` / `RuntimeException` 两个既有 handler 语义不变；不改 `FeedbackAddRequest`/`ErrorCode`/前端

### T2 自动化测试（D-3）

- [x] 新增 `src/test/java/com/yupi/springbootinit/exception/GlobalExceptionHandlerTest.java`：
  - [x] `httpMessageNotReadableMapsToParamsError`：直接调用 handler → `code=40000`、`message=请求参数格式错误`
  - [x] `imagesArrayBodyReturns40000`：MockMvc standalone（`MockMvcBuilders.standaloneSetup(new ActivityFeedbackController()).setControllerAdvice(new GlobalExceptionHandler())`）POST `/activityFeedback/add` body `{"activityId":1,"score":5,"images":["a","b"]}` → `$.code=40000`、`$.message=请求参数格式错误`
  - [x] `malformedJsonBodyReturns40000`：`{"activityId":` → `40000`
  - [x] `missingBodyReturns40000`：POST `/activityFeedback/list/page/vo` 无 body → `40000`
- [x] 既有 `ActivityFeedbackServiceTest` 等全部保持通过

### T3 定向/全量测试与打包

- [x] 定向：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; CASP_DB_PASSWORD=<本机 env> ./mvnw.cmd test -Dtest='GlobalExceptionHandlerTest,ActivityFeedbackServiceTest' > target/bus02-targeted-test.log 2>&1`，全绿
- [x] 全量：`CASP_DB_PASSWORD=<本机 env> ./mvnw.cmd test > target/bus02-full-test.log 2>&1`，记录 `Tests run/Failures/Errors/Skipped`，0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）
- [x] 打包：`./mvnw.cmd package -DskipTests > target/bus02-package.log 2>&1`，记录 jar 字节/SHA256

### T4 HTTP 取证（D-4）

- [x] 证据目录 `target/bus02-http/`；`CASP_DB_PASSWORD=<本机 env>` 后台启 dev jar（8101，`target/bus02-app.log`），等待 `Started`
- [x] 注册临时用户 `bus02u<ts>` 登录取 token（不落盘）
- [x] `T-BUS02-01`：带 token `POST /api/activityFeedback/add` body `{"activityId":1,"score":5,"images":["a","b"]}` → `code=40000`「请求参数格式错误」；证据 `T-BUS02-01-images-array.txt`
- [x] `T-BUS02-02`：截断 JSON `{"activityId":` → `40000`；`images` 传对象 `{"a":1}` → `40000`；公开端点 `/activityFeedback/list/page/vo` 空 body（匿名）→ `40000`；证据 `T-BUS02-02-parse-errors.txt`
- [x] `T-BUS02-03`：合法 body `{"activityId":1,"score":5,"content":"bus02-regression","images":"https://x/a.png"}` → 业务校验错误（`40318` 或 `40315`，非 `40000/50000`）；公开列表 `{"activityId":1}` 匿名 → `code=0`；证据 `T-BUS02-03-regression.txt`
- [x] `T-BUS02-04`：清理与基线对账（含 api-docs 65 键与匿名负控记录）；证据 `T-BUS02-04-cleanup.txt`

### T5 清理与收尾

- [x] 停 jar（StopCommand），`netstat` 确认 8101 无 LISTENING
- [x] 临时用户 `bus02u<ts>` 逻辑删除（先 SELECT 计数、`UPDATE ... SET deleteTime=NOW()`、残留 0）；测试新增活跃通知（`createTime >= 2026-12-24 00:00:00`）逻辑删除回 428；`operation_log` 只增记录增量
- [x] Redis 本轮 token/会话键精确清理；MySQL 3306 / Redis 6379 存活；8101 空闲
- [x] 证据与日志凭据复扫：无口令/token 明文；删除临时脚本/请求体文件

### T6 文档回写与汇报（D-5）

- [x] 写同前缀 `BUS-02-feedback-json-10-22-03-build.md`（§0–§11，含门禁对照、测试/HTTP 取证、对账、DV、证据索引）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.16（表头/当前阶段/关联文档/§2.1/§2.2/§2.3/§2.4/§7/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.14：BUS-02 移入 §1 已修复、§4 移除、未关闭 21→20（中 1/低 9/发布前置 10）、表头基线/§6 修复顺序/§7 附录
- [x] 更新 `doc/2026-12-18/前端开发文档.md` v1.12（OBS-F5-04 已修复注记 + 请求体解析失败 `40000` 口径，前端零改动）、`target/fx-http/F6-release-checklist.md` OBS-F5-04 注记
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
