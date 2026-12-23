# SEC-05 登录失败限流/锁定（账号 + IP 维度 Redis 计数与短时锁定）· 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-05 低优先级漏洞加固**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.7 → **v3.9.8**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-05-login-limit-09-32-07`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/` |
| 编写时间 | 2026-12-23 09-32-07 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `de0e5e8`（P0 全部收口，工作区 clean，与 `origin/feature/p0-baseline` 同步）；后端全量测试 115（114 执行 + 1 既有 skip）；MySQL/Redis 存活，Redis `save ""`、DB1/DB2=0；8101 空闲 |
| 出口门禁 | **G-SEC5-1～5**（见 §1.2） |
| 本轮交付 | plan → task → build 三件套 + 登录失败限流组件/接入 + 配置 + 单测 + 定向/全量测试/打包 + HTTP 取证 + 漏洞清单/根 plan/前端开发文档回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-05 · P0 收口见 [SEC-03 build §12](file:///d:/Code/campus-activity-service-platform/doc/2026-12-23/SEC-03-git-history-08-59-36-build.md) |

---

## 0. 提请评审的决策点（用户已明确指令修复 SEC-05，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与隔离 | 全量 `mvn test` 固定新增约 120 条通知（既有 DV-F6-02）；登录限流单测/HTTP 需 Redis 键与临时用户 | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；限流键用独立前缀 `casp:auth:login:*`，测试用唯一账号/IP 并在 `finally` 精确 `DEL`；HTTP 临时用户前缀 `sec5` + 时间戳，精确 id 逻辑删除并扫残留；测试新增通知按主键区间 + 时间窗逻辑删除并扫残留；保护账号 id=1/2/4/5 |
| D-1 | 限流维度、阈值与配置 | 现状 `UserServiceImpl.userLogin` 仅校验口令，失败直接返回无计数/锁定；同项目微信绑定已有 `casp.wx.bind-max-fail=5`、`bind-lock-ttl=600` 的按用户计数范式 | 新增 `casp.login` 配置（`application.yml`）：`account-max-fail: 5`、`ip-max-fail: 20`、`fail-window-ttl: 600`、`lock-ttl: 600`；按**账号**（高敏感，5 次/10 分钟窗口 → 锁 10 分钟）与**IP**（补充，20 次/10 分钟 → 锁 10 分钟）双维度在 Redis 计数；窗口内首次失败设置 `fail-window-ttl`；成功登录仅清除该账号失败计数（不清 IP 计数，防跨账号猜测用自有账号重置 IP 计数） |
| D-2 | 实现落点与键规范 | `UserServiceImpl` 已较长，Redis 键与限流策略适合独立 `cache` 组件（对齐 `LoginTokenManager`/`WxSessionCache`） | 新增 `cache/LoginAttemptManager.java`（`@Component`）：键 `casp:auth:login:fail:account:{norm}` / `lock:account:{norm}` / `fail:ip:{ip}` / `lock:ip:{ip}`；账号规范化 `trim + toLowerCase(Locale.ROOT) + left 64`（避免大小写/首尾空格绕过计数键）；IP 取 `NetUtils.getIpAddress(request)`（与审计 IP 同口径；XFF 可伪造仅削弱 IP 补充维度，账号维度仍生效，生产可在网关另加限流）；锁定检查在查库/校验口令前执行；锁定返回 `BusinessException(ErrorCode.FORBIDDEN_ERROR(40300), "登录失败次数过多，请稍后再试")`（不新增错误码）；失败计数日志不记录账号/口令/IP 明文 |
| D-3 | 失败判定与成功口径 | 现有用户不存在/密码错误统一 `40000 "用户不存在或密码错误"`；封禁用户 `40300 "该用户已被封，禁止登录"`（口令正确后判定） | 仅“账号不存在 / 口令不匹配”触发计数与锁定（封禁判定在口令通过后，不计入失败）；失败响应文案保持 `40000 "用户不存在或密码错误"`（不泄露账号是否存在/剩余次数）；达到阈值当次仍返回该文案，下一次请求命中锁返回 `40300 "登录失败次数过多，请稍后再试"`；成功登录清除账号失败计数 |
| D-4 | 失败审计 | `UserController.userLogin` 已有 `@OperationLog(module="user", operationType="LOGIN")`，切面异常分支以 `status=0` + `errorMsg` 落 `operation_log`（敏感参数脱敏） | 复用既有审计，不新增表/注解；HTTP 取证后以只读 SQL 统计 `requestUrl='/user/login' AND status=0` 行数作为失败审计证据 |
| D-5 | 验证、文档与范围 | — | 新增 `LoginAttemptManagerTest`（真实 Redis，4 用例：账号阈值锁定/清计数/规范化、IP 阈值锁定）与 `UserLoginRateLimitTest`（`@SpringBootTest` 临时用户：5 次错误→第 6 次正确口令仍 40300；2 次错误后正确登录成功且清账号计数）；HTTP：账号锁定 5→第 6 次 40300、IP 维度 20 次后有效账号也被拒、正常登录 code=0、失败审计 SQL 计数 >0；文档回写漏洞清单 v1.7（SEC-05 关闭、统计 27→26〔低 14→13〕、下一项 SEC-06）、根 plan v3.9.8、前端开发文档 v1.4；不改前端/其他 Service；不 commit；不 `mvn clean` |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 对账号登录失败按“账号 + IP”在 Redis 计数，达到阈值后短时锁定，阻断口令暴力破解/撞库。
2. 保持正常登录体验：成功登录清除账号失败计数；合法请求不受影响；不改变既有响应结构与错误码体系。
3. 复用既有操作日志记录失败尝试；补齐单测、HTTP 证据与文档。

### 1.2 G-SEC5 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC5-1 | 账号维度：同一账号连续失败 5 次后锁定；锁定期间即使口令正确返回 `40300 "登录失败次数过多，请稍后再试"`；成功登录清除账号失败计数；`Sec5Acc`/`sec5acc`/首尾空格归一到同一键 | `LoginAttemptManagerTest`（账号锁定/清计数/规范化）+ `UserLoginRateLimitTest` |
| G-SEC5-2 | IP 维度：同一 IP 跨账号失败 20 次后锁定；锁定期间该 IP 登录被拒 `40300`（其他 IP 正常） | `LoginAttemptManagerTest#testIpFailureLockAtThreshold` + HTTP 取证 |
| G-SEC5-3 | HTTP：账号 5 次错误→第 6 次正确口令 `40300`；同一 XFF IP 20 次跨账号失败后有效账号登录 `40300`；正常登录 `code=0`；失败尝试在 `operation_log` 有 `status=0` 记录；响应不泄露账号是否存在/剩余次数 | `target/sec5-http/T-SEC5-*.json` + `run-summary.txt` + SQL 审计计数 |
| G-SEC5-4 | 回归：定向测试全绿；全量测试 0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）；package 成功；dev jar 冷启动通过 | `target/sec5-targeted-test.log`、`sec5-full-test.log`、`sec5-package.log`、`sec5-app.log` |
| G-SEC5-5 | 清洁与回写：测试/HTTP 限流键与临时用户清理、残留 0；测试新增通知逻辑删除残留 0；DB 回基线；Redis DB2/DB1=0；8101 释放；MySQL/Redis 存活；漏洞清单 v1.7、根 plan v3.9.8、前端开发文档 v1.4；未 commit | SQL 对账、`redis-cli`、`netstat`、文档链接 |

### 1.3 不在本轮范围

- 不处理 SEC-06～SEC-09、BUS/FUNC；不引入验证码/图形验证码；不改微信绑定限流；不改 token TTL/密码策略；不改前端页面（登录错误 toast 已通用）；不改 DDL/pom/其他服务。
- 不加新错误码/端点；不修改既有 `40000` 失败文案；不 commit、不 `mvn clean`、不停止 MySQL/Redis。

---

## 2. 现状核对结论（2026-12-23 09:32 实测）

- Git：HEAD `de0e5e8`（P0 全部收口），`feature/p0-baseline` 与 `origin/feature/p0-baseline` 同步，工作区 clean；最新全量测试 115（114 执行 + 1 既有 skip）。
- [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L114-L142)：`userLogin` 仅做非空/长度 <4 校验、查用户、`matchesLoginPassword`、封禁判断、写 session、签发 token；失败仅 `log.info` + `40000`，无计数/锁定。
- [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L70-L90)：`/user/login` 有 `@OperationLog(module="user", operationType="LOGIN")`，参数空校验后调 `userService.userLogin`。
- 既有 Redis 范式：[LoginTokenManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/LoginTokenManager.java)（`casp:auth:token:*`、`casp:wx:sess:idx:*`）；[WxMiniAuthServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java#L164-L193) 绑定失败限流（`casp:wx:bind:{userId}`，`bind-max-fail=5`、`bind-lock-ttl=600`）。
- [OperationLogAspect.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/OperationLogAspect.java#L155-L220)：异常路径 `status=0`、`errorMsg`、`ipAddress=NetUtils.getIpAddress(request)`，已覆盖失败登录审计（`buildRequestParam` 对敏感参数脱敏）。
- [NetUtils.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/utils/NetUtils.java#L20-L53)：优先 `x-forwarded-for` 首个 IP，否则 `getRemoteAddr()`（127.0.0.1 时取本机 IP）。
- 前端登录调用：`/api/user/login` 失败按后端 `message` toast，不依赖具体错误码分支；无需前端改动。
- 配置现状：`application.yml` 的 `casp.wx.*` 已有绑定限流配置（95–110 行），无 `casp.login.*`；`application-prod.yml` 继承公共配置。
- 环境：MySQL 3306、Redis 6379 存活；Redis `save ""`、DB1/DB2=0；8101 空闲；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log` 996。

---

## 3. 技术方案

### 3.1 配置（`application.yml`，D-1）

在 `casp:` 下新增：

```yaml
  # 登录失败限流/锁定（SEC-05）
  login:
    # 同一账号在窗口内失败次数阈值
    account-max-fail: 5
    # 同一 IP 跨账号在窗口内失败次数阈值（补充维度）
    ip-max-fail: 20
    # 失败计数窗口（秒）
    fail-window-ttl: 600
    # 达到阈值后的锁定时间（秒）
    lock-ttl: 600
```

`LoginAttemptManager` 用 `@Value("${casp.login.xxx:默认值}")` 读取，缺失时取同默认值，不破坏 `application-prod.yml`/测试。

### 3.2 `LoginAttemptManager`（`cache` 包，D-2）

- 键前缀：`casp:auth:login:fail:account:`、`lock:account:`、`fail:ip:`、`lock:ip:`；账号键 `trim + toLowerCase(Locale.ROOT) + left 64`；IP 键 `trim + left 64`。
- `isAccountLocked/isIpLocked`：`hasKey(lockKey)`；`recordFailure`：`increment` + 首次设窗口 TTL + 达阈值 `set(lockKey,"1",lockTtl)` 并删除 fail 键；`clearAccountFailures`：成功登录后删账号失败键（保留 IP 计数）。
- 日志仅记录锁定事件与 TTL（不打印账号/IP/口令）。

### 3.3 `UserServiceImpl.userLogin` 接入（D-2/D-3）

1. 参数非空、账号长度 <4 校验保持原样（不计数）。
2. `String clientIp = NetUtils.getIpAddress(request);` 后先检查账号锁/IP 锁 → `BusinessException(ErrorCode.FORBIDDEN_ERROR, "登录失败次数过多，请稍后再试")`。
3. 查用户并校验口令；失败时 `recordFailure(userAccount, clientIp)` 后仍抛 `PARAMS_ERROR "用户不存在或密码错误"`。
4. 封禁判定保持口令通过后判定（不计失败）。
5. 成功后 `clearAccountFailures(userAccount)` 再写 session / 签发 token。

### 3.4 测试（D-5）

- `LoginAttemptManagerTest`（4 用例）：账号 5 次锁定/锁键 TTL/失败键清理；IP 跨 20 账号锁定；`clearAccountFailures` 生效；`Sec5NormAcc`/小写/首尾空白累计同键。
- `UserLoginRateLimitTest`（2 用例）：5 次错误口令后第 6 次正确口令返回 40300（换 IP 仍被账号锁拒绝）；2 次错误后正确登录成功、签发 token 且账号失败计数被清除。

### 3.5 HTTP 取证（dev jar，8101）

- 临时用户 `sec5acc<ts>`（被锁）与 `sec5ok<ts>`（正常登录）。
- `T-SEC5-01-account-fail5.json`：`sec5acc` 5 次错误口令（固定 XFF）均 `40000`；
- `T-SEC5-02-account-locked.json`：第 6 次正确口令 → `40300`「登录失败次数过多，请稍后再试」；换 IP 正确口令仍 `40300`；
- `T-SEC5-03-ip-fail20.json`：另一固定 IP 对 20 个不存在账号错误登录均 `40000`；`T-SEC5-04-ip-locked.json`：同 IP 用 `sec5ok` 正确口令 → `40300`；
- `T-SEC5-05-normal-login.json`：`sec5ok` 新 IP 正确登录 → `code=0`（保存前移除 `loginToken`）；
- 只读 SQL 统计 `operation_log` 中 `/user/login` 且 `status=0` 时间窗计数 >0 写入 `run-summary.txt`。
- 清理：临时用户逻辑删除、Redis 限流键/token 清理、测试通知清理、停 jar。

---

## 4. 改动面

| 文件 | 动作 |
| --- | --- |
| `src/main/java/com/yupi/springbootinit/cache/LoginAttemptManager.java` | 新增登录失败限流组件 |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) | 注入 `LoginAttemptManager`、引入 `NetUtils`；`userLogin` 接入锁定检查/失败计数/成功清计数 |
| [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml) | `casp.login.{account-max-fail,ip-max-fail,fail-window-ttl,lock-ttl}` |
| `src/test/java/com/yupi/springbootinit/cache/LoginAttemptManagerTest.java` | 新增 4 用例 |
| `src/test/java/com/yupi/springbootinit/service/UserLoginRateLimitTest.java` | 新增 2 用例 |
| `doc/2026-12-23/SEC-05-login-limit-09-32-07-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` / `doc/2026-12-18/前端开发文档.md` | 文档回写 |

不改：前端源码/生成物、`pom.xml`、`sql/*`、其他 Controller/Service、错误码枚举、登录响应结构。

---

## 5. 数据与 SQL 口径

- 不写数据库表（HTTP 阶段注册临时用户 → 逻辑删除；`operation_log` 只增由审计切面写入）。
- Redis：测试/HTTP 新增键均以 `casp:auth:login:` 前缀，测试精确 DEL；HTTP 清理按测试账号/IP 精确键 + 扫描 `casp:auth:login:*` 计数；临时 token/idx 精确 DEL；不 `FLUSHDB`，DB1 不动。
- 全量 `mvn test` 通知增量：记录轮前/轮后计数与主键区间，按区间 + 时间窗逻辑删除并扫残留为 0。
- 只读 SQL 对账：DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`；`operation_log` 只增。

---

## 6. 测试与取证计划

- 定向：`./mvnw.cmd test -Dtest='LoginAttemptManagerTest,UserLoginRateLimitTest'`（`target/sec5-targeted-test.log`），预期 6/6。
- 全量：`./mvnw.cmd test`（`target/sec5-full-test.log`），预期 `Tests run: 121, Failures: 0, Errors: 0, Skipped: 1`（115 + 6）。
- 打包：`./mvnw.cmd package -DskipTests`（`target/sec5-package.log`）。
- HTTP：`target/sec5-http/T-SEC5-01..05*.json` + `run-summary.txt`（成功响应保存前移除 `loginToken`）。
- 独立验算：单测断言 Redis 锁键/计数键；HTTP 断言 5 次失败→第 6 次 40300、换 IP 仍锁、IP 20 次后有效账号被拒、正常登录成功；SQL 只读对账。

---

## 7. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| 正常用户被误锁 | 5 次错误/10 分钟锁 10 分钟；攻击者可故意输错 5 次锁他人账号（DoS 风险，低/短时） | 阈值/锁时长为配置项可调；过期自动恢复；后续可叠加验证码/指数退避（本轮未做） |
| IP 维度 XFF 可伪造 | `NetUtils.getIpAddress` 优先取 XFF；账号维度仍生效 | 账号锁定为主防线；生产建议网关清洗 XFF/加网关限流；记录为边界 |
| Redis 不可用 | 登录成功本就依赖 Redis 签发 token；限流键读写失败抛 Redis 异常（不降级放行） | Redis 为必需依赖（存活监控） |
| 测试污染 Redis | 单测使用真实 Redis；中断可能残留 `casp:auth:login:*` | 每用例唯一账号/IP + `finally` 精确 DEL；收尾扫描前缀残留为 0 |
| 测试副作用/密码 | 临时用户口令仅测试夹具；日志/证据不输出口令/token | D-0 清理；token 不落盘；凭据扫描复验 |

---

## 8. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='LoginAttemptManagerTest,UserLoginRateLimitTest' > target/sec5-targeted-test.log 2>&1
./mvnw.cmd test > target/sec5-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec5-package.log 2>&1
# dev jar 8101 + HTTP 取证（账号/密码/IP 锁定矩阵）→ target/sec5-http/
# SQL 逻辑清理临时用户/测试通知、Redis 清理本轮键、停 jar、netstat 8101 释放、文档回写
```

---

## 9. 交接

- 下一代码项：**SEC-06**（`/user/update/my` 字段校验）→ **SEC-07**（上传魔数）→ **SEC-08**（默认配置口令/日志）→ **SEC-09**（手机号落库/频控）；发布前置 FUNC-01～10 另行推进。
- 本轮三件套：`./SEC-05-login-limit-09-32-07-plan.md` / `-task.md` / `-build.md`。
