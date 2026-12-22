# R0 基线收尾与门禁闭环 · 执行记录（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R0 |
| 主题 | `R0-baseline-closeout` |
| 时间戳 | 2026-12-16 11-31-23 |
| 依据 | `R0-baseline-closeout-11-31-23-plan.md` / `-task.md` |
| 执行环境 | JDK 1.8.0_514（Corretto）· Maven 3.8.1（`mvnw.cmd`）· MySQL 8.0.46 `casp_db` · 端口 8101 |
| 执行结论 | **A1–A7 全部通过，A8 附录已产出，A9（全量备份）因凭据策略被阻断、未执行** |
| 代码改动 | 4 个文件，+39 / −5 行，无新增生产类 |

---

## 1. 门禁判定速览

| 编号 | 判定项 | 结论 | 证据 |
| --- | --- | --- | --- |
| A1 | 编译 | **通过** | `clean compile` exit 0 |
| A2 | 测试 | **通过** | `Tests run: 4, Failures: 0, Errors: 0, Skipped: 1`，`BUILD SUCCESS` |
| A3 | 打包 | **通过** | `springboot-init-0.0.1-SNAPSHOT.jar`，133,932,092 字节 |
| A4 | 启动 | **通过** | 8101 启动成功；四类异常关键字各 0 命中 |
| A5 | 接口文档 | **通过** | `/api/doc.html` 200；`/api/v2/api-docs` 15 paths / 3 groups，与代码逐条一致 |
| A6 | 脱敏 | **通过** | 日志中 `userPassword=***`；`request start` 行检索 `123456` = 0 |
| A7 | 异常分级 | **通过** | 40100 输出 WARN 单行；`at com.yupi` 堆栈行 = 0 |
| A8 | 台账 | **通过** | 见附录 A / B / C |
| A9 | 备份 | **仍未闭环** | 两次尝试均被凭据安全策略阻断，见 §4-3 与 `IS08-db-config-and-backup-11-45-13-build.md` §4 |

**G1 结论：代码与文档侧 14/14 判定项达成；唯一未闭环项为 A9（流程性备份），不阻断 R1 编码，但需在 R1 动数据前补齐。**

---

## 2. 代码改动

### 2.1 改动清单

| 文件 | 类型 | 改动 | 对应任务 |
| --- | --- | --- | --- |
| `src/test/java/.../manager/CosManagerTest.java` | 测试 | 类上加 `@Disabled`（含原因与回收条件） | R0-1 |
| `src/main/java/.../aop/LogInterceptor.java` | 生产 | 新增 `maskSensitive` 与敏感键常量，打印前脱敏 | R0-2 |
| `src/main/java/.../config/MyBatisPlusConfig.java` | 生产 | 删除类上 `@MapperScan` 与对应 import | R0-3 |
| `src/main/java/.../exception/GlobalExceptionHandler.java` | 生产 | 业务异常由 ERROR 全栈改为 WARN 单行 | R0-4 |

```text
git diff --stat -- src
 .../yupi/springbootinit/aop/LogInterceptor.java    | 37 ++++++++++++++++++++--
 .../springbootinit/config/MyBatisPlusConfig.java   |  2 --
 .../exception/GlobalExceptionHandler.java          |  3 +-
 .../springbootinit/manager/CosManagerTest.java     |  2 ++
 4 files changed, 39 insertions(+), 5 deletions(-)
```

### 2.2 关键实现要点

**R0-2 参数脱敏**（核心改动）

```java
private static final String[] SENSITIVE_KEYS = {
        "userPassword", "checkPassword", "password", "oldPassword", "newPassword",
        "sessionKey", "session_key", "accessKey", "secretKey"
};

private static final String MASK = "***";

private String maskSensitive(String raw) {
    if (StringUtils.isBlank(raw)) {
        return raw;
    }
    String masked = raw;
    for (String key : SENSITIVE_KEYS) {
        // 对象 toString 形态：userPassword=xxx
        masked = masked.replaceAll("(" + key + "=)([^,)\\]}\\s]*)", "$1" + MASK);
        // JSON 形态："userPassword":"xxx"
        masked = masked.replaceAll("(\"" + key + "\"\\s*:\\s*\")([^\"]*)(\")", "$1" + MASK + "$3");
    }
    return masked;
}
```

调用点：`String reqParam = maskSensitive("[" + StringUtils.join(args, ", ") + "]");`

设计取舍：

- 保留键名与结构（`params: [UserLoginRequest(userAccount=admin, userPassword=***)]`），排障信息不丢失；
- 同时覆盖对象 `toString` 与 JSON 两种形态，为 R8 小程序接口（JSON 入参）预留；
- 只处理打印用副本，不触碰 `point.getArgs()`；
- 未抽公共工具类 —— R7 的 `OperationLogAspect` 需要时再提取，避免一次性抽象。

**R0-4 异常日志分级**

```java
// 业务异常属预期内的拒绝（未登录、越权、状态非法等），降为 WARN 且不打栈，避免污染故障告警
log.warn("业务异常 code={}, message={}", e.getCode(), e.getMessage());
```

`RuntimeException` 分支保持 `log.error(msg, e)` 打全栈 —— 真故障仍需堆栈。

**R0-1 测试禁用**

```java
@SpringBootTest
@Disabled("COS 为占位配置（accessKey 为 xxx），无有效密钥；待 R9 接入真机环境后恢复为集成测试")
class CosManagerTest {
```

**R0-3 Mapper 扫描去重**：保留 `MainApplication` 的 `@MapperScan("com.yupi.springbootinit.mapper")`，`MyBatisPlusConfig` 收敛为"仅注册拦截器链"。Mapper 注册有效性已由登录接口实际落库 SQL 证明（见 §3.4）。

---

## 3. 实测证据

### 3.1 编译（A1）

```text
> .\mvnw.cmd -q clean compile
EXIT=0
```

### 3.2 测试（A2，V-12 转绿）

```text
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 - in ...MainApplicationTests
[WARNING] Tests run: 1, Failures: 0, Errors: 0, Skipped: 1 - in ...manager.CosManagerTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 - in ...service.UserServiceTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 - in ...utils.EasyExcelTest
[WARNING] Tests run: 4, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

对比改造前：`Tests run: 4, Failures: 0, Errors: 1`（`CosManagerTest.putObject` 抛 `FileNotFoundException`）。

补充：`EasyExcelTest` 依赖的 `classpath:test_excel.xlsx` 实际落位于 `src/main/resources/test_excel.xlsx`，可正常解析，**无需禁用**。

### 3.3 打包（A3）

```text
> .\mvnw.cmd -q -DskipTests package
EXIT=0
springboot-init-0.0.1-SNAPSHOT.jar   133,932,092 字节
```

### 3.4 启动（A4）

```text
2026-12-16 11:40:08.848  INFO ... TomcatWebServer : Tomcat started on port(s): 8101 (http) with context path '/api'
2026-12-16 11:40:09.056  INFO ... MainApplication : Started MainApplication in 5.224 seconds
```

关键字计数（`target/r0-app.log` 全文检索）：

```text
Unknown column              = 0
doesn't exist               = 0
Bean already defined        = 0     ← 改造前施工记录中存在的重复 Bean WARN 已消失
APPLICATION FAILED TO START = 0
ERROR                       = 0
```

Mapper 注册有效性（登录请求触发的实际 SQL）：

```text
==>  Preparing: SELECT id,userAccount,userPassword,...,deleteTime FROM user WHERE deleteTime IS NULL AND (userAccount = ?)
<==    Columns: id, userAccount, userPassword, ..., deleteTime
```

### 3.5 接口文档核对（A5，V-11）

```text
GET /api/doc.html        => 200
GET /api/v2/api-docs     => paths: 15, tags: file-controller, user-controller, wx-mp-controller
```

逐条比对结果见附录 C：**15 条路径与 3 个 Controller 的注解声明 100% 一致，无缺失、无多余**。

### 3.6 脱敏实测（A6）

请求与响应（功能未受脱敏影响）：

```text
POST /api/user/login  {"userAccount":"admin","userPassword":"123456"}
=> {"code":0,"data":{"id":"1","userName":"超级管理员",...,"createTime":"2026-12-16 10:47:15"},"message":"ok"}
```

日志实际输出：

```text
request start, id: 043e67e8-..., path: /api/user/login, ip: 127.0.0.1,
params: [UserLoginRequest(userAccount=admin, userPassword=***), org.apache.catalina.connector.RequestFacade@2114359f]
```

明文检索：`request start` 行中 `123456` 命中数 = **0**。

### 3.7 异常分级实测（A7）

```text
GET /api/user/get/login（无会话）
=> {"code":40100,"data":null,"message":"未登录"}

日志：
2026-12-16 11:40:22.929  WARN ... GlobalExceptionHandler : 业务异常 code=40100, message=未登录
```

堆栈检查：`at com.yupi` 行数 = **0**（改造前为 `log.error("BusinessException", e)` 全栈）。

> 说明：在 PowerShell 重定向捕获的日志文件里该行中文显示为乱码（`ҵ���쳣`），属捕获端字符集重编码问题 —— 同一响应的 JSON 中文（"未登录"）正常，`code`/`message` 占位符取值正确，非代码缺陷。

---

## 4. 偏差与说明

| 序号 | 偏差 | 原因与处置 |
| --- | --- | --- |
| 1 | 接口文档预期 16 条，实际 **15 条** | task 文档把 `WxMpController` 的 `/` 与 `/setMenu` 计为 2 条、用户域 12 条、文件 1 条共 15 条，原文"16"为笔误。实际与代码一致，无需处置 |
| 2 | 日志文件中文乱码 | PowerShell 重定向以控制台代码页解码原生输出后再写入文件，多字节字符被有损重编码。属**捕获环境**问题；应用侧 stdout 编码为平台默认，生产建议改 logback 文件 appender 并显式 `UTF-8`。已登记为环境改进项，不列 R0 范围 |
| 3 | **A9 全量备份未执行** | 备份命令需内嵌数据库口令（`-ppassword`），被安全策略拦截，未绕行。需你决策：手动执行，或提供不含明文口令的凭据方式（如 `--defaults-extra-file` 指向本地非仓库文件），我再重跑 |
| 4 | `application-test.yml` / `application-prod.yml` 仍指向 `my_db` | 本轮 task 明确禁止改动两文件，故未修（IS-08 当时仍开放）。**后续已在 `IS08-db-config-and-backup-11-45-13` 轮修复并通过 test/prod 两 profile 实跑验证** |
| 5 | `LogInterceptor` 对无 `@RequestBody` 的参数打印 `RequestFacade@hash` | 模板原有行为，本轮不扩范围；R7 做操作日志切面时统一收敛 |
| 6 | `WxMpController` 暴露 `POST /api/` 与 `GET /api/setMenu` 且无鉴权 | 公众号回调链路保留但未接主流程，属既有设计。安全评审建议 R9 决策是否下线，本轮不动 |

---

## 5. 未验证 / 待补项

| 项 | 状态 | 说明 |
| --- | --- | --- |
| A9 全量备份 | **未执行** | 见 §4-3，需你决策后补 |
| 生产环境 logback 文件输出编码 | **未验证** | 当前仅有控制台输出，未配置 file appender |
| `/file/upload` 真机上传 | **仍未验证** | COS 占位配置，与 P0 结论一致 |
| 脱敏规则对 `multipart` 表单的覆盖 | **未验证** | 现有接口均为 JSON，`/file/upload` 为文件流，无口令字段 |
| 逻辑删除在业务表上的行为 | **未验证** | 仍仅在 `user` 表验证（TD-09，R3 起随模块验证） |

---

## 附录 A：IS 台账（IS-01 ~ IS-14）

| 编号 | 级别 | 问题 | 处置阶段 | 当前状态 | 证据/说明 |
| --- | --- | --- | --- | --- | --- |
| IS-01 | P0 | `User` 实体字段缺学籍四字段、含多余 openid 与 `isDelete` | P1 | **已完成** | P0-07/P0-09；实体 17 字段与 DDL 一致 |
| IS-02 | P0 | 主键雪花策略与库自增冲突 | P1 | **已完成** | P0-08；全库 `IdType.ASSIGN_ID` 0 命中 |
| IS-03 | P0 | `post` 域全链路存活 | P1 | **已完成** | P0-12；删除 35 文件，检索 0 命中 |
| IS-04 | P0 | 口令为 MD5，不符合 BCrypt 要求 | P1 | **已完成** | P0-10；密文 `$2a$`、长度 60 |
| IS-05 | P1 | `/user/login/wx_open` 依赖被移除字段 | P1 | **已完成** | P0-11；`wx_open` 检索 0 命中 |
| IS-06 | P1 | Redis 被 exclude，会话单机 | R1 | **未开始** | `MainApplication:17` 仍 `exclude = RedisAutoConfiguration.class` |
| IS-07 | P1 | 无乐观锁插件、无名额条件更新 | P0/R3 | **部分完成** | 插件已注册；`ActivityMapper.xml` 条件更新 SQL 已就位但无调用方（TD-08） |
| IS-08 | P1 | `application-test/prod.yml` 指向 `my_db` | R0 追加轮 | **已修复** | 两文件改为 `casp_db` 并对齐口令；test/prod profile 实跑登录 `code=0`（见 `IS08-db-config-and-backup-11-45-13-build.md`） |
| IS-09 | P1 | 无业务枚举、错误码不足 | P1 | **已完成** | P0-15；6 枚举 + 13 错误码 |
| IS-10 | P2 | 日期序列化未统一 | P1 | **已完成** | P0-14；`yyyy-MM-dd HH:mm:ss` 实测 |
| IS-11 | P2 | `UserMapper.xml` 与实体不同步 | P1 | **已完成** | P0-09；resultMap 17 列 |
| IS-12 | P2 | 文件业务类型仅 `user_avatar` | P1 | **已完成** | P0-16；`getValues()` 长度 3 |
| IS-13 | P2 | 无操作审计表与切面 | R7 | **未开始** | 表已建，切面未写 |
| IS-14 | P3 | `README.md` 仍描述帖子模板 | R9 | **未开始** | — |

**本轮新增台账项：**

| 编号 | 级别 | 问题 | 处置阶段 | 状态 |
| --- | --- | --- | --- | --- |
| IS-15 | P2 | `LogInterceptor` 打印 `RequestFacade@hash` 等无意义参数串 | R7 | 待处置 |
| IS-16 | P3 | 应用无 logback 文件 appender，日志仅控制台输出 | R9 | 待处置 |
| IS-17 | P2 | `WxMpController` 暴露 `/` 与 `/setMenu` 且无鉴权 | R9 | 待决策 |

---

## 附录 B：P0 十八项状态流转

| 任务 | 结论 | 状态 | 证据位置 |
| --- | --- | --- | --- |
| P0-01 环境核对 | JDK 1.8.0_514 / Maven 3.8.1 / MySQL 8.0.46 | **降级完成** | `doc/2026_12_16/build.md` §1 |
| P0-02 全量备份 | 未做 `mysqldump` | **未执行 → 待补** | 本文 §4-3 |
| P0-03 分支快照 | `main` 基线 `24a758b`，分支 `feature/p0-baseline` | **降级完成** | 改造前非 Git 仓库，无法回溯改造前状态 |
| P0-04 建库授权 | 未取得书面授权，未执行 `create_table.sql` | **未执行 → 书面化闭环** | 结论：本期不执行清库脚本，仅维护脚本与库一致性 |
| P0-05 改造前基线存档 | 三项基线日志缺失 | **未执行** | 已不可回溯，接受 |
| P0-06 微信资质 | 流程事项 | **未执行** | 长周期外部依赖，应在 R1 启动申请 |
| P0-07 逻辑删除 `deleteTime` | 实测 `deleteTime IS NULL` / `=now()` | **已完成** | build.md §3.1 |
| P0-08 主键 `AUTO` | 新用户 id=3 | **已完成** | build.md §3.2 |
| P0-09 用户域对齐 | 17 列一致 | **已完成** | build.md §3.3 |
| P0-10 BCrypt | `$2a$`/60，MD5 登录即升级 | **已完成（方案 B）** | build.md §3.4 |
| P0-11 微信死链路清理 | 检索 0 命中 | **已完成** | build.md §3.5 |
| P0-12 `post` 域清除 | 35 文件 | **已完成** | build.md §3.6 |
| P0-13 MP 插件补齐 | 乐观锁 + 分页链尾 | **已完成** | build.md §3.7 |
| P0-14 日期序列化 | `yyyy-MM-dd HH:mm:ss` | **已完成** | build.md §3.8 |
| P0-15 枚举/错误码/常量 | 6 + 13 + 1 | **已完成** | build.md §3.9 |
| P0-16 文件业务类型 | 3 类 | **已完成** | build.md §3.10 |
| P0-17 九实体九 Mapper | 结构核对通过 | **已完成** | build.md §3.11 |
| P0-18 建库执行与登录验证 | 未跑脚本，改只读核对 + 冒烟 | **降级完成** | build.md §3.12 |

---

## 附录 C：接口文档核对表（`/api/v2/api-docs` ↔ 代码）

| # | 路径 | 来源 | 分组 | 一致性 |
| --- | --- | --- | --- | --- |
| 1 | `/api/user/register` | `UserController#userRegister` | user-controller | 一致 |
| 2 | `/api/user/login` | `UserController#userLogin` | user-controller | 一致 |
| 3 | `/api/user/logout` | `UserController#userLogout` | user-controller | 一致 |
| 4 | `/api/user/get/login` | `UserController#getLoginUser` | user-controller | 一致 |
| 5 | `/api/user/add` | `UserController#addUser` | user-controller | 一致 |
| 6 | `/api/user/delete` | `UserController#deleteUser` | user-controller | 一致 |
| 7 | `/api/user/update` | `UserController#updateUser` | user-controller | 一致 |
| 8 | `/api/user/get` | `UserController#getUserById` | user-controller | 一致 |
| 9 | `/api/user/get/vo` | `UserController#getUserVOById` | user-controller | 一致 |
| 10 | `/api/user/list/page` | `UserController#listUserByPage` | user-controller | 一致 |
| 11 | `/api/user/list/page/vo` | `UserController#listUserVOByPage` | user-controller | 一致 |
| 12 | `/api/user/update/my` | `UserController#updateMyUser` | user-controller | 一致 |
| 13 | `/api/file/upload` | `FileController#uploadFile` | file-controller | 一致 |
| 14 | `/api/` | `WxMpController`（POST/GET 重载） | wx-mp-controller | 一致 |
| 15 | `/api/setMenu` | `WxMpController#setMenu` | wx-mp-controller | 一致 |

结论：15 条路径与注解声明完全对应；3 个分组即 3 个 Controller；未发现文档与代码漂移。

---

## 附录 D：本轮产出物与追踪

| 类型 | 路径 |
| --- | --- |
| 总纲 | `plan.md`（项目根目录） |
| Plan | `doc/2026-12-16/R0-baseline-closeout-11-31-23-plan.md` |
| Task | `doc/2026-12-16/R0-baseline-closeout-11-31-23-task.md` |
| Build（本文） | `doc/2026-12-16/R0-baseline-closeout-11-31-23-build.md` |
| 运行期日志 | `target/r0-app.log`（临时产物，不入库） |

---

## 补记（2026-12-17）：A9 / P0-02 全量备份已闭环

§5 表"A9 全量备份：**未执行**"与附录 B"P0-02 全量备份：**未执行 → 待补**"均为 R0 当时状态，保留不改。**该项已于 2026-12-17 11:23 补做并通过恢复演练**：用户本人经 `mysql_config_editor` 建立加密登录路径 `casp`，执行侧以无凭据 `mysqldump --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db` 产出仓库外备份 `C:\Users\joel\casp-backup\casp_db_20261217_112333.sql`（89,959 字节，SHA256 `f64cb3c70887cf5b1e70041188d469a4b2c8c9dd3713a7881f73b910fe305642`，9 表）；临时库 `casp_db_a9verify` 恢复后 9 表行数与源库一致、`CHECKSUM TABLE ... EXTENDED` 全部 MATCH，演练库已删除、源库完好。完整过程见 [IS08 build §7](IS08-db-config-and-backup-11-45-13-build.md)；根 [plan.md](../../plan.md) v2.3.1 已将 TD-13 标记**已解决**，§7 看板 R0 更新为 A1–A9 全通过。
