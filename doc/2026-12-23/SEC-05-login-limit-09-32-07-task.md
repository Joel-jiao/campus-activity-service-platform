# SEC-05 登录失败限流/锁定（账号 + IP 维度 Redis 计数与短时锁定）· 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-05 低优先级漏洞加固（v3.9.7 → v3.9.8） |
| 主题前缀 | `SEC-05-login-limit-09-32-07`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [SEC-05 plan](./SEC-05-login-limit-09-32-07-plan.md)（用户当轮明确指令修复 SEC-05，D-0～D-5 默认口径） |
| 出口 | G-SEC5-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除，限流键独立前缀测试精确清理，HTTP 夹具 `sec5` 前缀+时间戳逻辑清理扫残留，通知区间+时间窗清理扫残留；D-1 新增 `casp.login` 配置（账号 5/10min 锁 10min、IP 20/10min 锁 10min、窗口 600s、锁 600s），成功清账号计数不清 IP 计数；D-2 新增 `cache/LoginAttemptManager`（`casp:auth:login:{fail,lock}:{account,ip}:*`），账号键 trim+lowercase+left64，IP 取 `NetUtils.getIpAddress`，锁定在查库/验密前判定，锁定抛 `ErrorCode.FORBIDDEN_ERROR(40300)`「登录失败次数过多，请稍后再试」，不新增错误码、不打印账号/IP/口令；D-3 仅账号不存在/口令错误计数与锁定，失败文案保持 `40000`「用户不存在或密码错误」，成功清账号计数，封禁判定不计失败；D-4 复用既有 `@OperationLog(LOGIN)` 失败审计（`status=0`），HTTP 后用只读 SQL 计数取证；D-5 新增 `LoginAttemptManagerTest` 4 用例 + `UserLoginRateLimitTest` 2 用例 + HTTP 矩阵，文档回写漏洞清单 v1.7（SEC-05 关闭、统计 27→26〔低 14→13〕、下一项 SEC-06）、根 plan v3.9.8、前端开发文档 v1.4；不改前端/其他 Service/错误码枚举；不 commit。

---

## 0. 实施顺序

T1 `application.yml` 新增 `casp.login` 配置 → T2 新增 `LoginAttemptManager` → T3 `UserServiceImpl.userLogin` 接入 → T4 新增 2 个测试类 → T5 定向/全量测试与打包 → T6 dev jar 启动 + HTTP 取证（账号 5 次锁 / IP 20 次锁 / 正常登录 / 失败审计）→ T7 数据逻辑清理/Redis 清理/停 jar/凭据复扫 → T8 写 build/勾选 task/回写根 plan 与漏洞清单与前端开发文档

---

## 1. 任务清单（可勾选）

### T1 配置

- [x] `src/main/resources/application.yml`：`casp.login` 新增 `account-max-fail: 5`、`ip-max-fail: 20`、`fail-window-ttl: 600`、`lock-ttl: 600`（中文注释说明 SEC-05）
- [x] 不改 `application-prod.yml`（继承公共配置，`@Value` 提供默认值）

### T2 限流组件

- [x] 新增 `src/main/java/com/yupi/springbootinit/cache/LoginAttemptManager.java`（`@Component` + `@Slf4j`）：注入 `StringRedisTemplate` 与 4 个 `@Value`；前缀 `casp:auth:login:fail:account:`/`lock:account:`/`fail:ip:`/`lock:ip:`
- [x] 实现 `isAccountLocked`、`isIpLocked`、`recordFailure(userAccount, ip)`（首失败设窗口 TTL；达阈值设锁 TTL 并删 fail 键；不打印账号/IP/口令）、`clearAccountFailures`
- [x] 账号键规范化 `trim + toLowerCase(Locale.ROOT) + left 64`；IP 键 `trim + left 64`（空→跳过）

### T3 登录接入

- [x] `UserServiceImpl.java`：注入 `LoginAttemptManager`、引入 `NetUtils`；`userLogin` 在查库前检查账号/IP 锁 → `BusinessException(ErrorCode.FORBIDDEN_ERROR, "登录失败次数过多，请稍后再试")`
- [x] 口令失败分支调用 `recordFailure(userAccount, clientIp)` 后仍抛 `PARAMS_ERROR "用户不存在或密码错误"`；成功分支调用 `clearAccountFailures(userAccount)`；封禁判定保持不计失败；中文注释

### T4 新增单测

- [x] 新增 `src/test/java/com/yupi/springbootinit/cache/LoginAttemptManagerTest.java`（`@SpringBootTest`，唯一账号/IP，`finally` 精确 DEL）：账号阈值 5 锁定、清计数、大小写/空白规范化、IP 阈值 20 锁定（20 个不同账号）
- [x] 新增 `src/test/java/com/yupi/springbootinit/service/UserLoginRateLimitTest.java`（`@SpringBootTest`，`userRegister` 临时用户 + 唯一 `x-forwarded-for` IP，`finally` 逻辑删除用户与清 Redis）：错误 5 次后正确口令仍 40300；错误 2 次后正确登录成功且清账号计数；清理 token/idx

### T5 自动化验证与打包

- [x] 定向：`./mvnw.cmd test -Dtest='LoginAttemptManagerTest,UserLoginRateLimitTest' > target/sec5-targeted-test.log 2>&1`，预期 6/6
- [x] 全量：`./mvnw.cmd test > target/sec5-full-test.log 2>&1`，0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`），预期 121
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec5-package.log 2>&1`，记录 jar 字节/SHA256

### T6 HTTP 取证（dev jar，8101）

- [x] 启动 dev jar（`target/sec5-app.log`），等待 Started，确认 8101 LISTENING
- [x] 注册临时用户 `sec5acc<ts>`、`sec5ok<ts>`；脚本仅内存持有 token，不打印/不落盘
- [x] `T-SEC5-01-account-fail5.json`：`sec5acc` 连续 5 次错误口令（固定 `X-Forwarded-For`）均 `40000`
- [x] `T-SEC5-02-account-locked.json`：第 6 次正确口令 → `40300` + 锁定文案；换 IP 正确口令仍 `40300`
- [x] `T-SEC5-03-ip-fail20.json`：同一新 IP 对 20 个不存在账号错误登录均 `40000`；`T-SEC5-04-ip-locked.json`：同 IP 用 `sec5ok` 正确口令 → `40300`
- [x] `T-SEC5-05-normal-login.json`：`sec5ok` 新 IP 正确登录 → `code=0`（保存前移除 `loginToken`）
- [x] 失败审计：只读 SQL 统计 `operation_log` 中 `/user/login` 且 `status=0` 时间窗计数 >0，写入 `run-summary.txt`
- [x] `run-summary.txt` 汇总

### T7 清理与收尾

- [x] SQL 逻辑清理临时用户（精确 id `UPDATE user SET deleteTime=NOW()`，`sec5%` 残留 0）
- [x] 全量测试新增通知按主键区间 + 时间窗逻辑删除（先 SELECT 计数→UPDATE→残留 0），记录 `notification` 前后与 `operation_log` 只增
- [x] Redis：精确清理本轮 `casp:auth:login:*` 与临时 token/idx 键；确认 DB2/DB1=0、无 `casp:auth:login:*` 残留；MySQL/Redis 存活
- [x] StopCommand 停 jar；`netstat` 确认 8101 无 LISTENING
- [x] 删除 `target/sec5-tmp/` 临时脚本/夹具，复扫证据无 token/口令字面值

### T8 文档回写与汇报

- [x] 写同前缀 `SEC-05-login-limit-09-32-07-build.md`（§0–§11、证据索引、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.8（表头/当前阶段/关联文档/§2.2-14/§2.3/§2.4/§7/§8.1/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.7：SEC-05 移入已修复、§2 删除、统计 27→26（低 14→13）、§6 下一项 SEC-06、§7 附录
- [x] 更新 `doc/2026-12-18/前端开发文档.md` 至 v1.4：§3.4 鉴权/登录错误说明与 §13 补 SEC-05 项
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
