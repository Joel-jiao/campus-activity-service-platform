# SEC-09 `/user/get/vo` 接口频控加固 + 手机号落库加密评估 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-09 低优先级漏洞加固（v3.9.11 → v3.9.12） |
| 主题前缀 | `SEC-09-user-vo-ratelimit-10-29-12`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [SEC-09 plan](./SEC-09-user-vo-ratelimit-10-29-12-plan.md)（用户当轮明确指令修复 SEC-09，D-0～D-6 默认口径） |
| 出口 | G-SEC9-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除，HTTP 临时用户前缀 `sec9`+时间戳逻辑删除，通知区间+时间窗逻辑删除扫残留，证据不落口令/token/手机号明文；D-1 固定窗口 `casp.rate-limit.user-vo.{window-seconds:60,account-max:60,ip-max:120}`，键 `casp:ratelimit:user-vo:{account,ip}:`，超限 `BusinessException(FORBIDDEN_ERROR, "请求过于频繁，请稍后再试")`（40300，不新增错误码）；D-2 新增 `cache/UserVoRateLimitManager`，控制器在 `getLoginUser` 后、`getById` 前调用；D-3 新增 `UserVoRateLimitManagerTest` 4 用例，全量预期 142（141+1 skip）；D-4 HTTP 60×0 + 第 61 次 40300 取证与清理；D-5 手机号落库加密评估结论（零 DDL 不可行，登记 SEC-10 低优先级 DDL 专项）；D-6 漏洞清单 v1.11（SEC-09 关闭 + SEC-10 登记，统计保持 23/低 10）、根 plan v3.9.12、前端开发文档 v1.8；不 commit。

---

## 0. 实施顺序

T1 新增 `UserVoRateLimitManager` + `application.yml` 配置 → T2 `UserController.getUserVOById` 接入 → T3 新增 `UserVoRateLimitManagerTest` 4 用例 → T4 定向/全量测试与打包 → T5 HTTP 61 次取证（临时用户 + 登录 + 60×0 + 第 61 次 40300 + 边界）→ T6 清理与收尾（临时用户/通知逻辑删除、Redis 键、停 jar、DB/端口对账、凭据复扫）→ T7 写 build/勾选 task/回写根 plan/漏洞清单（SEC-10）/前端文档

---

## 1. 任务清单（可勾选）

### T1 频控组件与配置

- [x] 新增 `src/main/java/com/yupi/springbootinit/cache/UserVoRateLimitManager.java`：`@Component` + `StringRedisTemplate`；public static `ACCOUNT_KEY_PREFIX = "casp:ratelimit:user-vo:account:"`、`IP_KEY_PREFIX = "casp:ratelimit:user-vo:ip:"`；`@Value` 读取 `casp.rate-limit.user-vo.{window-seconds:60,account-max:60,ip-max:120}`
- [x] `checkAndAcquire(long userId, String ip)`：`userId > 0` 校验账号维度；IP `trim + left(64)` 非空校验 IP 维度；`increment` 首次（count==1）设窗口 TTL；任一 `count > max` 抛 `BusinessException(ErrorCode.FORBIDDEN_ERROR, "请求过于频繁，请稍后再试")`；日志仅维度/阈值，不打印账号/IP 明文
- [x] `src/main/resources/application.yml` `casp:` 下新增 `rate-limit.user-vo.{window-seconds,account-max,ip-max}` + 中文注释

### T2 控制器接入

- [x] `UserController` 注入 `@Resource private UserVoRateLimitManager userVoRateLimitManager;`，导入 `NetUtils`
- [x] `getUserVOById`：在 `User loginUser = userService.getLoginUser(request);` 之后、`userService.getById(id)` 之前调用 `userVoRateLimitManager.checkAndAcquire(loginUser.getId(), NetUtils.getIpAddress(request));`；保持 `id<=0 → 40000`、匿名 `40100`、不存在 `40400`、SEC-01 视角裁剪不变

### T3 新增单测

- [x] 新增 `src/test/java/com/yupi/springbootinit/cache/UserVoRateLimitManagerTest.java`（`@SpringBootTest`，4 用例，唯一 userId/IP，`finally` 精确 DEL 账号/IP 键）：
  - [x] `testAccountLimitAtThreshold`：60 次通过、第 61 次 40300 + 文案「请求过于频繁，请稍后再试」，账号键 TTL > 0
  - [x] `testIpLimitAtThresholdAcrossAccounts`：同 IP 120 个不同账号通过、第 121 个账号 40300，IP 键 TTL > 0
  - [x] `testDimensionsIsolated`：账号 A 超限不影响账号 B + 新 IP；账号 A 换 IP 仍被账号维度拦截
  - [x] `testWindowTtlSetOnFirstRequest`：首次调用后账号/IP 键存在且 `0 < TTL <= 60`

### T4 自动化验证与打包

- [x] 定向：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='UserVoRateLimitManagerTest,UserControllerSecurityTest' > target/sec9-targeted-test.log 2>&1`，预期 10/10（4+6）
- [x] 全量：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test > target/sec9-full-test.log 2>&1`，0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`），预期 142
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec9-package.log 2>&1`，记录 jar 字节/SHA256

### T5 HTTP 取证（dev jar，8101）

- [x] `CASP_DB_PASSWORD=<本机>` 启 dev jar（`target/sec9-app.log`），等待 Started，确认 8101 LISTENING；证据目录 `target/sec9-http/`
- [x] 注册临时用户 `sec9<tstamp>` + 登录取 token（token/口令仅 shell 变量，不落证据）
- [x] 连续 61 次 `GET /api/user/get/vo?id=<self>` 携带 token：第 1～60 次 `code=0`、第 61 次 `code=40300` + `message=请求过于频繁，请稍后再试` → `T-SEC9-01-ratelimit-60-61.txt`、`T-SEC9-02-61st-response.json`
- [x] 边界：匿名 `40100`、`id=0` `40000`、未超限的新维度不存在目标 `40400`（可选，换账号/IP 维度）→ `T-SEC9-03-boundaries.txt`
- [x] `run-summary.txt` 汇总（不写口令/token/手机号明文）

### T6 清理与收尾

- [x] 停 jar（StopCommand）；`netstat` 确认 8101 无 LISTENING
- [x] 临时用户 `sec9<tstamp>` 逻辑删除（`UPDATE user SET deleteTime=NOW()`，复扫 `deleteTime IS NULL` 为 0）；其通知（如有）与全量测试新增通知按主键区间+时间窗逻辑删除并扫残留 0
- [x] 精确 DEL Redis `casp:ratelimit:user-vo:*`（及临时用户 token 键），确认 DB2/DB1=0
- [x] DB 回基线：`user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log` 只增；MySQL/Redis 存活
- [x] 复扫仓库与证据无口令/token/手机号明文；删除临时文件（如有）

### T7 文档回写与汇报

- [x] 写同前缀 `SEC-09-user-vo-ratelimit-10-29-12-build.md`（§0–§11、证据索引、手机号加密评估结论、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.12（表头/当前阶段/关联文档/§2.2/§2.3/§2.4/§7/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.11：SEC-09 移入已修复、§2 新增 SEC-10（低，手机号落库加密迁移 DDL 专项）、统计保持 23（低 10）、§6 下一步去除 SEC-09、§7 附录更新
- [x] 更新 `doc/2026-12-18/前端开发文档.md` 至 v1.8：§13 补 SEC-09 项（前端零改动，超限按 `message` 提示）
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
