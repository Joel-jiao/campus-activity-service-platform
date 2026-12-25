# BUS-02 评价 images 数组等请求体解析错误统一 40000 · 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | BUS-02 中优先级业务缺陷修复（总纲 v3.9.15 → **v3.9.16**；漏洞清单 v1.13 → v1.14） |
| 主题前缀 | `BUS-02-feedback-json-10-22-03`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 10-22-03 |
| 分支基线 | `feature/p0-baseline` HEAD `547934d`；SEC-10 与 BUS-01 未提交改动保持原样；本轮未 commit |
| 关联 | [plan](./BUS-02-feedback-json-10-22-03-plan.md) · [task](./BUS-02-feedback-json-10-22-03-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) |

---

## 0. 结论速览（门禁对照）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-BUS2-1** 代码收敛 | ✅ 达成。`GlobalExceptionHandler` 新增 `@ExceptionHandler(HttpMessageNotReadableException.class)` → `40000 "请求参数格式错误"`，日志仅记录根因类名；`BusinessException`/`RuntimeException` 兜底不变；无新增错误码、DTO/契约不变 | [GlobalExceptionHandler.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java#L28-L43) |
| **G-BUS2-2** 单测 | ✅ 达成。直接调用 handler 1 用例 + MockMvc standalone 3 条解析失败路径（`images` 数组 / 截断 JSON / 空 body）均 `40000`，不出现 `50000`；定向 **14/14** | `target/bus02-targeted-test.log` |
| **G-BUS2-3** 回归与打包 | ✅ 达成。全量 `Tests run: 164, Failures: 0, Errors: 0, Skipped: 1`（163 执行 + 既有 `CosManagerTest` 1 skip）；`package -DskipTests` BUILD SUCCESS；jar 134,084,333 B / SHA256 `3cb7bfff…8e693`；`ActivityFeedbackServiceTest` 10/10 | `target/bus02-full-test.log`、`target/bus02-package.log` |
| **G-BUS2-4** HTTP 取证 | ✅ 达成。dev jar 冷启动 `Started MainApplication in 5.829 seconds`；`T-BUS02-01` images 数组 → `40000`「请求参数格式错误」；`T-BUS02-02` 截断 JSON / images 对象 / 空 body 全 `40000`；`T-BUS02-03` 字符串 images 进入业务校验 `40315`（非 `40000/50000`）+ 公开列表 `code=0`；匿名合法 body → `40100`；api-docs 65 键 | `target/bus02-http/`、`target/bus02-app.log` |
| **G-BUS2-5** 清洁与回写 | ✅ 达成。临时用户 id=5211 逻辑删除残留 0；本轮测试新增活跃通知 148 行逻辑删除回 428；DB 活跃回基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=428`，`operation_log` 82→96 只增；Redis DB2=0；8101 无 LISTENING（仅 TIME_WAIT）；MySQL 3306 / Redis 6379 存活；证据/日志复扫无口令/token；文档回写完成；未 commit | `target/bus02-http/T-BUS02-04-cleanup.txt`、`netstat`、凭据复扫 |

---

## 1. 交付物清单

### 1.1 修改文件（本轮 1 个）

| 文件 | 改动要点 |
| --- | --- |
| [GlobalExceptionHandler.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java) | 新增 import `org.springframework.http.converter.HttpMessageNotReadableException`；新增 `httpMessageNotReadableExceptionHandler(HttpMessageNotReadableException e)`：`log.warn("请求体解析失败（返回 40000）：{}", e.getMostSpecificCause().getClass().getSimpleName())` + `ResultUtils.error(ErrorCode.PARAMS_ERROR, "请求参数格式错误")`；中文 Javadoc；既有 `BusinessException`/`RuntimeException` handler 不变 |

### 1.2 新增文件（本轮 1 个测试）

| 文件 | 说明 |
| --- | --- |
| [GlobalExceptionHandlerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/exception/GlobalExceptionHandlerTest.java) | 4 用例：`httpMessageNotReadableMapsToParamsError`（直接调用）、`imagesArrayBodyReturns40000`、`malformedJsonBodyReturns40000`、`missingBodyReturns40000`（MockMvc standalone：`ActivityFeedbackController` + `GlobalExceptionHandler`） |

### 1.3 文档产物

- 本三件套：[plan](./BUS-02-feedback-json-10-22-03-plan.md) · [task](./BUS-02-feedback-json-10-22-03-task.md) · [build](./BUS-02-feedback-json-10-22-03-build.md)。
- 回写：根 `plan.md` v3.9.16；`当前项目漏洞或缺陷.md` v1.14；`doc/2026-12-18/前端开发文档.md` v1.12；`target/fx-http/F6-release-checklist.md` OBS-F5-04 注记（本地产物）。

---

## 2. 构建与自动化测试

### 2.1 定向测试（`target/bus02-targeted-test.log`）

| 测试类 | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- |
| `GlobalExceptionHandlerTest` | 4 | 0 | 0 | 0 |
| `ActivityFeedbackServiceTest` | 10 | 0 | 0 | 0 |
| **合计** | **14** | **0** | **0** | **0** |

### 2.2 全量测试（`target/bus02-full-test.log`）

- 命令：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; export CASP_DB_PASSWORD='<本机 env>'; ./mvnw.cmd test`
- 汇总：`Tests run: 164, Failures: 0, Errors: 0, Skipped: 1` → `BUILD SUCCESS`（163 执行 + 1 既有 skip `CosManagerTest`）；较上轮 160 新增 4 个用例。
- 写库副作用：通知新增活跃 148 行（见 §7 已逻辑删除）；`operation_log` 只增（测试 +9）。

### 2.3 打包（`target/bus02-package.log`）

- 命令：`./mvnw.cmd package -DskipTests` → `BUILD SUCCESS`。
- `target/springboot-init-0.0.1-SNAPSHOT.jar` **134,084,333 B**，SHA256 `3cb7bfffa248427173ff215284fc81b234ef2e8d1d24c5a32c87371979a8e693`。
- 未执行 `mvn clean`，历史 `target/` 证据保留。

---

## 3. 取证环境与夹具

| 项 | 实测 |
| --- | --- |
| 分支/HEAD | `feature/p0-baseline` / `547934d`；工作区含 SEC-10、BUS-01 未提交改动（未触碰） |
| 本机服务 | MySQL 8.0.46 `localhost:3306` LISTENING（PID 8492）；Redis `127.0.0.1:6379` LISTENING；8101 轮前空闲 / 轮后仅 TIME_WAIT |
| 轮前/轮后基线 | `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；`operation_log=82` → **96**（只增 +14：测试 +9、HTTP +5）；Redis DB2 0→0 |
| HTTP 夹具 | 临时用户 `bus02u1798079148`（id=5211，密码仅进程内使用不落盘）；请求 `activityId=1`（种子活动，评价资格不满足以触发业务校验回归） |
| 启动命令 | `CASP_DB_PASSWORD=<本机 env> java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（dev profile）；日志 `target/bus02-app.log`（`Tomcat started on port(s): 8101`、`Started MainApplication in 5.829 seconds`） |
| 凭据处理 | `CASP_DB_PASSWORD` 仅 shell 进程 env；临时 HTTP 脚本在系统 Temp，取证不输出口令/loginToken，收尾已删除 |

---

## 4. T-BUS02 取证结果

| 用例 | 结果 | 关键输出/证据 |
| --- | --- | --- |
| **T-BUS02-01** images JSON 数组（OBS-F5-04 复现） | ✅ PASS | `T-BUS02-01-images-array.txt`：带 token `POST /activityFeedback/add` body `{"activityId":1,"score":5,"images":["a","b"]}` → `{"code":40000,"message":"请求参数格式错误"}`（修复前 F5 实测 `50000`） |
| **T-BUS02-02** 解析错误矩阵 | ✅ PASS | `T-BUS02-02-parse-errors.txt`：截断 JSON `{"activityId":` → `40000`；`images` 传对象 `{"a":1}` → `40000`；公开端点 `/activityFeedback/list/page/vo` 空 body（匿名）→ `40000`；三者均非 `50000` |
| **T-BUS02-03** 合法请求回归 | ✅ PASS | `T-BUS02-03-regression.txt`：`images` 为字符串的合法 body → 进入业务校验返回 `{"code":40315,"message":"报名记录状态无效"}`（非 `40000/50000`）；公开列表 `{"activityId":1}` 匿名 → `code=0`（`FeedbackPageVO` 含 `avgScore/records/...`） |
| **T-BUS02-04** 清理与对账 | ✅ PASS | `T-BUS02-04-cleanup.txt`：临时用户清理前 1 → 清理后 0；通知活跃 576 → 428（148 行逻辑删除）；Redis 残留键 0、DB2=0；基线 `4/2/5/0/0/0/0/428/96`；bus02 残留 `0/0/0`；api-docs 65 键；匿名合法 body `/add` → `40100`（鉴权语义未受影响） |

---

## 5. 独立验算

- 解析路径由 **MockMvc standalone（真实 Spring MVC `RequestResponseBodyMethodProcessor` + Jackson 转换器 + `@RestControllerAdvice`）** 验证，不只是直接调用 handler；HTTP 再由真实内嵌 Tomcat 复测，两条链路独立印证。
- 「不落入 50000」显式断言（`code != 50000` / `not50000`），并验证业务分支（`40315`）与公开端点（`code=0`）未受影响，排除「所有请求都被误判 40000」的可能。
- 清理以 SQL 前后计数与基线复核为准（残留 `0/0/0`、通知 428、`operation_log` 只增）。

---

## 6. 一致性与 SQL 对账

| 项 | 轮前 | 轮后 | 结论 |
| --- | --- | --- | --- |
| user（活跃） / activity / category | 4 / 2 / 5 | 4 / 2 / 5 | 回基线 |
| signup / checkin / credit / feedback（活跃） | 0 / 0 / 0 / 0 | 0 / 0 / 0 / 0 | 回基线 |
| notification（活跃） | 428 | 428 | 回基线（本轮 148 行逻辑删除） |
| operation_log | 82 | 96 | 只增 +14 |
| Redis DB2 | 0 | 0 | 通过 |
| 8101 | 空闲 | 无 LISTENING（仅 TIME_WAIT） | 通过 |
| MySQL 3306 / Redis 6379 | 存活 | 存活 | 通过 |

---

## 7. 数据清理记录

- 零 DDL、零物理 `DELETE/TRUNCATE`、未执行 `sql/create_table.sql`。
- HTTP 临时用户 id=5211（`bus02u1798079148`）：先 logout 吊销 token，再 `UPDATE user SET deleteTime=NOW() WHERE id=5211 AND userAccount LIKE 'bus02%1798079148' AND deleteTime IS NULL`（影响 1 行），残留 0；解析失败请求未进入业务方法，无评价/通知写入。
- 测试副作用：定向 + 全量新增活跃通知 148 行（`createTime >= 2026-12-24 00:00:00`，基线 428 行均为 2026-12-17/23 历史数据）→ `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND createTime >= '2026-12-24 00:00:00'`（影响 148 行），活跃回 428。
- Redis：登出后无残留键（脚本记录 `redisLeftoverKeysDeleted=0`、`DB2=0`），未使用 `FLUSHDB`。
- 临时脚本 `bus02_http.py`（系统 Temp，仓库外）已删除；自建 jar 已停（StopCommand），8101 无 LISTENING。

---

## 8. 合规检索

- 证据/日志复扫：`grep -a -r -E "bus02test12345|loginToken|password" target/bus02-http target/bus02-app.log target/bus02-targeted-test.log` → **0 命中**。
- 代码范围：仅修改 `GlobalExceptionHandler.java`、新增 `GlobalExceptionHandlerTest.java`；未改 DTO、`ErrorCode`、前端、`pom.xml`、`application*.yml`、`sql/`、受保护文件；SEC-10/BUS-01 未提交改动保持原样。
- 未做 `git commit`。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处理/行为 | 回归与边界 |
| --- | --- | --- | --- | --- |
| **DV-BUS2-01** | HTTP 取证依赖合法登录用户访问 `/activityFeedback/add`，但 admin 种子口令不可登录（SEC-10 DV-SEC10-02） | 本端点需登录态即可触发解析错误，无需管理员 | 临时注册普通用户 `bus02u<ts>`（id=5211）取证并逻辑删除 | 匿名合法 body `/add` 仍 `40100`（鉴权语义未变）；残留 0 |
| **DV-BUS2-02** | 全量测试向活跃共享库新增通知 148 行 | 既有测试副作用（ENG-01），评价/签到等用例正常发通知 | 收尾按 `createTime >= 2026-12-24` 逻辑删除 148 行回 428；未改测试规避（属 ENG-01） | 清理后活跃计数回基线；ENG-01 仍开放 |

**风险边界**：
- `HttpMessageNotReadableException` 全局映射使所有 `@RequestBody` 端点的 body 解析失败统一返回 `40000 "请求参数格式错误"`（此前为 `50000 "系统错误"`）；对依赖旧 `50000` 的调用方属错误码收敛修正，项目前端仅按 message 提示且正常请求不受影响。
- 未将 `images` 改为 `JsonNode`/数组兼容：契约仍为逗号分隔字符串，传数组按参数格式错误 `40000` 拒绝（与 F5 建议二选一口径一致）。

---

## 10. 对下一阶段交接

1. **BUS-02 已关闭**：`POST /api/activityFeedback/add` 等所有 `@RequestBody` 端点请求体解析失败统一 `40000 "请求参数格式错误"`；`images` 契约不变（字符串），前端零改动。
2. 下一待处理 P1 项：**BUS-03**（`/notification/send` 空标题/空内容返回 `code=0`、评价非法分类返回 `40400` 口径）、**BUS-04**（多实例约束）。
3. 后续新增 `@RequestBody` DTO 无需再为类型不匹配单独兜底：`GlobalExceptionHandler.httpMessageNotReadableExceptionHandler` 已统一覆盖；业务校验仍走 `ThrowUtils` + `BusinessException`（`40000`/`403xx`）。
4. 全量 `mvn test` 仍会写入测试通知（ENG-01 未关闭），收尾仍需按 `createTime >= 2026-12-24` 逻辑清理回 428。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 定向测试日志 | `target/bus02-targeted-test.log`（14/14） |
| 全量测试日志 | `target/bus02-full-test.log`（164 = 163 + 1 skip） |
| 打包日志 | `target/bus02-package.log`（jar 134,084,333 B / SHA256 `3cb7bfff…8e693`） |
| 应用日志 | `target/bus02-app.log`（Started MainApplication in 5.829 s） |
| HTTP 证据 | `target/bus02-http/T-BUS02-01-images-array.txt`、`T-BUS02-02-parse-errors.txt`、`T-BUS02-03-regression.txt`、`T-BUS02-04-cleanup.txt` |
| 历史对照 | `target/fx-http/F5-T09-defects.md` OBS-F5-04、`target/fx-http/F5-T08-feedback-images.txt`（修复前 `50000`） |
| 文档 | 本三件套 + 根 `plan.md` v3.9.16 + `当前项目漏洞或缺陷.md` v1.14 + `doc/2026-12-18/前端开发文档.md` v1.12 + `target/fx-http/F6-release-checklist.md` |
