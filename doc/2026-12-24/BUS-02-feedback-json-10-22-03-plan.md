# BUS-02 评价 images 数组等请求体解析错误统一 40000 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **BUS-02 中优先级业务缺陷修复**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.15 → **v3.9.16**；漏洞清单 v1.13 → v1.14；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `BUS-02-feedback-json-10-22-03`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 10-22-03 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `547934d`；工作区含 SEC-10 与 BUS-01 未提交改动（保持不动）；8101 空闲；MySQL 3306 / Redis 6379 存活；库活跃基线 `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`，`operation_log=82` |
| 出口门禁 | **G-BUS2-1～6**（见 §1.2） |
| 本轮交付 | **仅本 plan**。批准后写同前缀 task 并进入编码：`GlobalExceptionHandler` 新增 `HttpMessageNotReadableException` → `40000` 映射 + 新增异常处理单测（含 MockMvc 解析路径证据） + 定向/全量测试 + 打包 + HTTP 取证 + 清理 + 漏洞清单/根 plan/前端文档/F6 检查单回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §4 **BUS-02**（原 OBS-F5-04）· [F5-T09-defects.md](file:///d:/Code/campus-activity-service-platform/target/fx-http/F5-T09-defects.md) |

---

## 0. 提请评审的决策点（用户当轮明确指令修复 BUS-02，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与测试数据隔离 | 本轮为纯异常处理逻辑修复，不涉及 DDL；定向/全量测试仍会写 `notification`/`operation_log`，HTTP 取证需注册临时用户；历史 `target/` 证据不可清理 | ① 零 DDL、零物理 `DELETE/TRUNCATE`、不执行 `sql/create_table.sql`、不 `mvn clean`；② 测试夹具沿用既有时间戳账号 + 各测试 `@AfterEach` MP 逻辑删除；HTTP 临时用户前缀 `bus02`+时间戳，收尾按主键/前缀条件 `UPDATE ... SET deleteTime=NOW()` 逻辑删除并扫残留 0；③ 测试新增活跃通知按 `createTime >= 2026-12-24 00:00:00` 收尾逻辑删除回基线 428（与 BUS-01 同口径）；④ 保护 admin id=1、保护账号 2/4/5、种子分类 1–5、种子活动 1–2；不 commit |
| D-1 | 修复路线：全局异常映射 vs DTO 兼容类型 | 现状：`FeedbackAddRequest.images` 为 `String`（[FeedbackAddRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/feedback/FeedbackAddRequest.java#L41)），前端契约只传字符串；传 JSON 数组时 Jackson 抛 `HttpMessageNotReadableException`（继承 `RuntimeException`），被 [GlobalExceptionHandler.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java#L27-L31) 的 `RuntimeException` 兜底 → `50000 "系统错误"` | **采用全局异常映射**：`GlobalExceptionHandler` 新增 `@ExceptionHandler(HttpMessageNotReadableException.class)` → `ResultUtils.error(ErrorCode.PARAMS_ERROR, "请求参数格式错误")`（`40000`）。不把 `images` 改为 `JsonNode`/自定义反序列化：避免放宽接口契约、改变 Swagger schema 与前端 codegen 产物，且全局映射同时覆盖所有端点的 JSON 语法错误/字段类型不匹配/缺少请求体；`images` 仍为逗号分隔字符串，前端零改动 |
| D-2 | 异常处理实现细节 | `HttpMessageNotReadableException extends NestedRuntimeException extends RuntimeException`，Spring 按最具体 handler 匹配，新增专用 handler 优先于 `RuntimeException` 兜底；项目日志红线：不打印口令/token/请求体敏感值 | 新增方法 `httpMessageNotReadableExceptionHandler(HttpMessageNotReadableException e)`：`log.warn("请求体解析失败：{}", e.getMostSpecificCause().getClass().getSimpleName())`（仅根因类名，不打印请求体与字段值）；返回 `ResultUtils.error(ErrorCode.PARAMS_ERROR, "请求参数格式错误")`；`BusinessException`/`RuntimeException` 两个既有 handler 保持不变；不新增错误码 |
| D-3 | 自动化测试策略 | 既有全量基线 160（159 执行 + 1 既有 `CosManagerTest` skip）；尚无异常处理单测；`spring-boot-starter-test` 含 JUnit5/MockMvc/Mockito；`ActivityFeedbackController` 依赖可延迟（解析失败发生在进入控制器方法之前） | 新增 `src/test/java/com/yupi/springbootinit/exception/GlobalExceptionHandlerTest.java`：① 直接调用 handler 断言 `code=40000`、`message=请求参数格式错误`（含根因为 `HttpMessageNotReadableException` 场景）；② MockMvc standalone（`MockMvcBuilders.standaloneSetup(new ActivityFeedbackController()).setControllerAdvice(new GlobalExceptionHandler())`）三条解析失败路径：`/activityFeedback/add` body `images` 为 JSON 数组 → `40000`；`/activityFeedback/add` 非法 JSON 语法（截断）→ `40000`；公开端点 `/activityFeedback/list/page/vo` 空 body → `40000`；③ 断言不会落入 `RuntimeException` 兜底的 `50000 "系统错误"`；既有 `ActivityFeedbackServiceTest` 等全部保持通过 |
| D-4 | HTTP 取证计划 | 需实测复现 OBS-F5-04（修复前 `50000`）并在修复后验证 `40000` 与业务正常路径回归；admin 种子口令不可登录但不影响本用例（评价 add 需登录，临时学生账号即可） | 打包后 `CASP_DB_PASSWORD=<本机 env>` 启 dev jar（8101，`target/bus02-app.log`）；注册临时用户 `bus02u<ts>` 登录取值：① `T-BUS02-01` `POST /activityFeedback/add`（带 token）body `{"activityId":1,"score":5,"images":["a","b"]}` → `code=40000`「请求参数格式错误」；② `T-BUS02-02` 解析错误矩阵：截断 JSON → `40000`、`images` 传对象 → `40000`、公开端点 `/activityFeedback/list/page/vo` 空 body（匿名）→ `40000`；③ `T-BUS02-03` 回归：`images` 为字符串的合法 body 进入业务校验（活动 1 非已结束/无报名 → 业务错误码 `40318`/`40315`，非 `40000/50000`）；公开列表合法 body `{"activityId":1}` 匿名 → `code=0`；④ 证据 `target/bus02-http/`（token/口令不落盘） |
| D-5 | 文档回写与范围 | 漏洞清单 v1.13 §4 BUS-02（中，原 OBS-F5-04）；根 plan v3.9.15；前端开发文档 v1.11（L287/L848 含 OBS-F5-04 观察、错误处理约定）；F6 检查单 L112 OBS-F5-04；前端仅按 string 提交不受影响 | ① 漏洞清单 v1.14：BUS-02 移入 §1 已修复并从 §4 移除；未关闭 21 → **20**（高 0 / 中 **1** / 低 9 / 发布前置 10），表头基线、§6 修复顺序、§7 附录同步；② 根 `plan.md` v3.9.16（表头/当前阶段/关联文档/§2.1/§2.2/§2.3/§2.4/§7/§10/§11/§12）；③ `doc/2026-12-18/前端开发文档.md` v1.11 → v1.12（OBS-F5-04 已修复注记 + 请求体解析失败 `40000` 口径，前端零改动）；④ `target/fx-http/F6-release-checklist.md` OBS-F5-04 标注已修复；⑤ 不改 DTO/`ErrorCode`/前端/`pom.xml`/`application*.yml`/`sql/`、不新增端点、不 commit、不处理 BUS-03 |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. `POST /api/activityFeedback/add` 传 `images` 为 JSON 数组（或任意字段类型不匹配、JSON 语法错误、缺少请求体）时返回 `40000 "请求参数格式错误"`，不再返回 `50000 "系统错误"`。
2. 所有使用 `@RequestBody` 的端点同样受益（全局 `HttpMessageNotReadableException` 映射）；业务异常与其它运行时异常语义不变。
3. 补齐异常处理单测（含 MockMvc 解析链路）与 HTTP 取证，完成测试、打包、数据清理与文档回写。

### 1.2 G-BUS2 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-BUS2-1 | 代码收敛：`GlobalExceptionHandler` 新增 `HttpMessageNotReadableException` 专用 handler → `40000`「请求参数格式错误」；日志仅根因类名；`BusinessException`/`RuntimeException` 兜底不变；无新增错误码、DTO 不变 | 代码 diff |
| G-BUS2-2 | 单测：handler 直接调用 + MockMvc standalone 三条解析失败路径（`images` 数组/截断 JSON/空 body）均 `40000`，不出现 `50000` | `target/bus02-targeted-test.log` |
| G-BUS2-3 | 回归与打包：全量 `mvn test` 0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）；`package -DskipTests` BUILD SUCCESS；既有 `ActivityFeedbackServiceTest` 全绿 | `target/bus02-full-test.log`、`target/bus02-package.log` |
| G-BUS2-4 | HTTP 取证：dev jar 冷启动 `Started`；`T-BUS02-01` images 数组 → `40000`；`T-BUS02-02` 解析错误矩阵 `40000`；`T-BUS02-03` 字符串 images 业务错误/公开列表 `code=0` 回归 | `target/bus02-http/` |
| G-BUS2-5 | 清洁与回写：`bus02` 临时数据与测试通知逻辑删除残留 0、DB 回基线、Redis 本轮键清理、8101 释放、MySQL/Redis 存活、证据无口令/token；漏洞清单 v1.14、根 plan v3.9.16、前端文档 v1.12、F6 检查单注记；未 commit | SQL 对账、`netstat`、凭据复扫、文档链接 |

### 1.3 不在本轮范围

- 不修复 BUS-03（通知空内容/非法分类错误码）；不改 `FeedbackAddRequest`/`FeedbackVO` 字段与类型；不改前端；不改 `ErrorCode`、`pom.xml`、`application*.yml`、`sql/`；不改 `doc/2026_12_16/plan-backend.md`；不执行 `sql/create_table.sql`；不 `mvn clean`；不 commit。

---

## 2. 现状核对结论（2026-12-24 10:20～10:22 实测）

- Git：分支 `feature/p0-baseline`，HEAD `547934d`；工作区含 SEC-10（已回写文档）与 BUS-01（`ActivityCheckInServiceImpl`/`ActivityCheckInServiceTest`/新增 `ActivityCheckInCasFailureTest`）未提交改动，本轮保持不动。
- 代码现状：
  - `FeedbackAddRequest.images` 为 `String`（L41），DTO Javadoc 明确「英文逗号分隔」（L38-40）。
  - `ActivityFeedbackController.addFeedback` L57-61 使用 `@RequestBody FeedbackAddRequest`；`/my/list/page/vo`、`/list/page/vo`、`/delete` 同样 `@RequestBody`。
  - `GlobalExceptionHandler` 仅两个 handler：`BusinessException` → WARN 原码原消息；`RuntimeException` → ERROR 打栈 + `50000 "系统错误"`。`HttpMessageNotReadableException`（`NestedRuntimeException` 子类）当前落入后者，F5 实测 `images` 数组返回 `50000`（`target/fx-http/F5-T09-defects.md` OBS-F5-04、`F5-T08-feedback-images.txt`）。
  - `ErrorCode.PARAMS_ERROR` 为 `40000`「请求参数错误」，项目统一手写校验返回 `40000` + 中文提示。
- 文档：`plan.md` v3.9.15；漏洞清单 v1.13 §4 BUS-02（中）；前端开发文档 v1.11（L287/L848 OBS-F5-04 只记录不修，L179 错误处理约定）；F6 检查单 L112。
- 运行环境：JDK `C:\Users\joel\.jdks\corretto-1.8.0_514`；MySQL 8.0.46 存活；Redis 6379 存活；8101 空闲；库活跃基线 `user=4/activity=2/category=5/signup=0/checkin=0/notification=428`，`operation_log=82`。

---

## 3. 技术方案

### 3.1 `GlobalExceptionHandler` 新增映射

```java
@ExceptionHandler(HttpMessageNotReadableException.class)
public BaseResponse<?> httpMessageNotReadableExceptionHandler(HttpMessageNotReadableException e) {
    // 请求体 JSON 语法错误、字段类型不匹配、缺少请求体等属调用方参数问题（BUS-02），
    // 统一返回 40000，避免落入 RuntimeException 兜底的 50000 系统错误；仅记录根因类名，不输出请求体
    log.warn("请求体解析失败（返回 40000）：{}", e.getMostSpecificCause().getClass().getSimpleName());
    return ResultUtils.error(ErrorCode.PARAMS_ERROR, "请求参数格式错误");
}
```

- 覆盖范围：所有 `@RequestBody` 端点的 body 缺失 / JSON 语法错误 / 字段类型不匹配（如 `images` 传数组或对象、`score` 传不可转换值）。
- 不影响：业务校验 `BusinessException`（40000/40315/40316/40318 等）、任意非解析类 `RuntimeException`（仍 `50000 "系统错误"`）。

### 3.2 测试

1. 新增 `src/test/java/com/yupi/springbootinit/exception/GlobalExceptionHandlerTest.java`：
   - `httpMessageNotReadableMapsToParamsError`：`new GlobalExceptionHandler().httpMessageNotReadableExceptionHandler(new HttpMessageNotReadableException("bad", new MockHttpInputMessage(new byte[0])))` → `code=40000`、`message=请求参数格式错误`；
   - `imagesArrayBodyReturns40000`：MockMvc standalone（advice=`GlobalExceptionHandler`，controller=`new ActivityFeedbackController()`）POST `/activityFeedback/add` body `{"activityId":1,"score":5,"images":["a","b"]}` → HTTP 200 JSON `code=40000`、message `请求参数格式错误`、非 `50000`；
   - `malformedJsonBodyReturns40000`：同上 body `{"activityId":` → `40000`；
   - `missingBodyReturns40000`：POST `/activityFeedback/list/page/vo` 无 body（匿名公开端点）→ `40000`。
2. 既有 `ActivityFeedbackServiceTest`（合法/非法业务路径）与其余全量用例回归。

### 3.3 HTTP 取证（`target/bus02-http/`）

- `T-BUS02-01-images-array.txt`：带 token `POST /api/activityFeedback/add`，`images` 为 `["a","b"]` → `code=40000`「请求参数格式错误」。
- `T-BUS02-02-parse-errors.txt`：截断 JSON、`images` 对象、公开端点空 body → 全 `40000`。
- `T-BUS02-03-regression.txt`：`images` 字符串合法 body → 进入业务校验（`40318` 或 `40315`，非 `40000/50000`）；公开列表 `{"activityId":1}` → `code=0`。
- `T-BUS02-04-cleanup.txt`：临时用户/通知逻辑删除与基线对账。

---

## 4. 数据、一致性与清理方案

- HTTP 仅写 1 个临时用户（`bus02u<ts>` 注册/登录）与少量 `operation_log`（只增）；解析失败请求不进入业务方法，不写评价/通知。
- 测试副作用：全量测试新增活跃通知（按前轮实测约 124～155 行）收尾按 `createTime >= 2026-12-24 00:00:00` 逻辑删除回 428；测试临时用户/活动/报名/签到由各测试 `@AfterEach` 逻辑删除。
- Redis：登录会话键按前缀/键值精确 `DEL`（不 `FLUSHDB`）；脚本与临时请求体删除。

---

## 5. 风险与回滚

| 风险 | 应对 |
| --- | --- |
| 全局映射影响既有端点错误码预期 | 仅新增更具体的 `HttpMessageNotReadableException` handler，不触碰 `BusinessException`/`RuntimeException`；全量 160+ 用例回归验证既有语义 |
| 错误日志泄漏请求体 | 只打根因异常类名，不打印 `e.getMessage()` 与任何字段值 |
| 回滚 | 删除新增 handler 与新增测试文件即可（纯逻辑改动） |

---

## 6. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
export CASP_DB_PASSWORD='<本机 env>'

./mvnw.cmd test -Dtest='GlobalExceptionHandlerTest,ActivityFeedbackServiceTest' > target/bus02-targeted-test.log 2>&1
./mvnw.cmd test > target/bus02-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/bus02-package.log 2>&1
# dev jar 启动（8101）→ T-BUS02-01..03 → 清理对账 T-BUS02-04 → 停 jar
```

---

## 7. 交接（plan 预判）

- 下一待处理项：**BUS-03**（通知空内容 `code=0` / 评价非法分类 `40400` 口径）、BUS-04（多实例约束）。
- 本轮无接口字段/路径变更、无新增错误码、无配置/依赖变化，前端零改动；错误码映射变化：`HttpMessageNotReadableException` → `40000`。
