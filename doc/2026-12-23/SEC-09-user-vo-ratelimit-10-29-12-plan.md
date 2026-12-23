# SEC-09 `/user/get/vo` 接口频控加固 + 手机号落库加密评估 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-09 低优先级漏洞加固**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.11 → **v3.9.12**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-09-user-vo-ratelimit-10-29-12`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/` |
| 编写时间 | 2026-12-23 10-29-12 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `ca08c20`（工作区 clean）；后端全量测试 138（137 执行 + 1 既有 skip）；MySQL/Redis 存活（Redis `save ""`、DB1/DB2=0）；8101 空闲 |
| 出口门禁 | **G-SEC9-1～5**（见 §1.2） |
| 本轮交付 | plan → task → build 三件套 + `/user/get/vo` 账号/IP 双维度 Redis 频控 + 手机号落库加密评估结论（登记 SEC-10 后续 DDL 专项）+ 单测 + 定向/全量测试/打包 + HTTP 61 次取证与清理 + 漏洞清单/根 plan/前端开发文档回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-09 · SEC-08 见 [SEC-08 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-23/SEC-08-dev-config-10-14-16-build.md) |

---

## 0. 提请评审的决策点（用户已明确指令修复 SEC-09，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库与取证安全 | 漏洞清单 §2 仅剩 SEC-09；HTTP 取证需登录态调用 `/user/get/vo`，需临时用户；全量 `mvn test` 固定新增 ~120 条通知（DV-F6-02）；本机 MySQL/Redis 均需显式凭据/路径 | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；HTTP 临时用户前缀 `sec9` + 时间戳，结束后 `UPDATE user SET deleteTime=NOW()` 逻辑删除并复扫；测试通知按主键区间+时间窗逻辑删除并扫残留；Redis 仅精确 DEL 本轮键（`casp:ratelimit:user-vo:*`、`casp:auth:token:*`）；证据不落 token/口令/手机号明文；保护账号 1/2/4/5 |
| D-1 | 频控口径（`/user/get/vo`） | 现状 `UserController.getUserVOById` 仅 `@AuthCheck` + 登录校验 + 查库 + 视角裁剪，无任何频控；`ErrorCode` 无 429 专用码，频控可复用 `FORBIDDEN_ERROR(40300)` | 固定窗口计数：`casp.rate-limit.user-vo.window-seconds: 60`、`account-max: 60`、`ip-max: 120`（`application.yml` 可配）；键 `casp:ratelimit:user-vo:account:{userId}`、`casp:ratelimit:user-vo:ip:{ip}`；`increment` 后首次（count==1）设窗口 TTL；账号或 IP 任一计数超过阈值 → `BusinessException(ErrorCode.FORBIDDEN_ERROR, "请求过于频繁，请稍后再试")`（40300，不新增错误码）；IP 取 `NetUtils.getIpAddress(request)`（与审计同口径；XFF 可伪造属已知边界，账号维度兜底）；不记录用户 PII，日志仅输出维度与阈值 |
| D-2 | 组件与接入位置 | `cache/LoginAttemptManager`（SEC-05）已提供同风格组件模板 | 新增 `cache/UserVoRateLimitManager`（`@Component`，`StringRedisTemplate`，`@Value` 配置，public static 键前缀常量）；`UserController.getUserVOById` 在 `getLoginUser` 之后、`getById` 之前调用 `checkAndAcquire(loginUser.getId(), NetUtils.getIpAddress(request))`——匿名仍先 40100、`id<=0` 仍先 40000，超限不查库；不改 DTO/VO/前端；`/user/list/page/vo`（admin-only）保持原样不加频控 |
| D-3 | 测试策略 | 既有 `LoginAttemptManagerTest` 用 `@SpringBootTest` + 唯一键 + `finally` 精确 DEL；全量基线 138 | 新增 `cache/UserVoRateLimitManagerTest`（`@SpringBootTest`，4 用例）：①账号 60 次通过、第 61 次 40300 且文案「请求过于频繁，请稍后再试」，账号键 TTL>0；②同 IP 120 个不同账号通过、第 121 个账号 40300（IP 维度）；③维度隔离：账号 A 超限不阻断账号 B + 新 IP，但账号 A 换 IP 仍被账号维度拦截；④首次请求即设窗口 TTL（0 < TTL ≤ 60）；每用例唯一 userId/IP，`finally` 精确 DEL 账号/IP 键；既有 `UserControllerSecurityTest` 不改（调用次数远低于阈值，IP 键 TTL 60s 自然过期，全量后精确清理）；定向 4/4，全量预期 **142=141+1 skip** |
| D-4 | HTTP 取证与清理 | 需要 61 次真实 HTTP 请求验证 60 次 `code=0`、第 61 次 `code=40300`；需登录 token | 启动 dev jar（8101，环境变量注入本机 DB 口令，不落盘）；注册临时用户 `sec9<tstamp>` 并登录取 token（仅存于 shell 变量/证据打码，不写明文）；连续 61 次 `GET /api/user/get/vo?id=<self>`：第 1～60 次 `code=0`（本人完整字段含手机号，由服务端返回）、第 61 次 `code=40300` + message「请求过于频繁，请稍后再试」；证据落 `target/sec9-http/T-SEC9-01..03` + `run-summary.txt`；结束后停 jar、逻辑删除临时用户（含其默认通知，如有）、精确 DEL Redis 限流键与 token 键、测试通知区间逻辑删除、确认 DB 回基线（`operation_log` 只增）、Redis DB2/DB1=0、8101 释放 |
| D-5 | 手机号落库加密评估 | `user.userPhone` 为 `varchar(20)`（[User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java#L91-L94)、[sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql)）；可逆加密（AES-GCM + Base64/前缀）密文明显超过 20 字符；零 DDL 约束下无法改列宽/改类型；存量回显还涉及加密密钥管理（KMS/env）与历史数据回填/双写方案 | 本轮**不改库、不改落库格式**（不改 `User.userPhone`/SQL/迁移脚本）；在 build 与漏洞清单中给出评估结论：`varchar(20)` 无法容纳可逆密文，需单独 DDL 评审（列扩宽至 `varchar(128)`/`text` + 密钥 env 注入 + 存量加密迁移 + 回显解密 + 检索口径），**登记为 SEC-10（低，后续 DDL 专项）**；SEC-09 关闭（频控已落地 + 落库加密评估完成）→ 未关闭总数仍 23（高 0 / 中 3 / 低 10 / 发布前置 10），低优先级项由 SEC-09 换为 SEC-10 |
| D-6 | 文档回写与范围 | 漏洞清单 v1.10（SEC-09 是 §2 唯一行）、根 plan v3.9.11、前端开发文档 v1.7 | 漏洞清单 v1.11：SEC-09 移入 §1 已修复、§2 新增 SEC-10（手机号落库加密迁移，低，需 DDL 评审）、统计保持 23（低保持 10）、§6 下一步去掉 SEC-09；根 plan v3.9.12（表头/当前阶段/关联文档/§2.2/§2.3/§2.4/§7/§10/§11/§12）；前端开发文档 v1.8（§13 补 SEC-09 条目，前端零改动，超限按 `message` 提示）；不 commit |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. `/user/get/vo` 增加按账号 + IP 双维度 Redis 固定窗口频控，超限返回中文提示且不查库。
2. 完成手机号落库加密可行性评估并给出可执行后续项（SEC-10），零 DDL 不改表。
3. 保持 `/user/get/vo` 既有视角裁剪与错误码语义（40000/40100/40400），补齐单测、HTTP 证据与文档回写。

### 1.2 G-SEC9 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC9-1 | 频控组件与配置落地：`casp.rate-limit.user-vo.{window-seconds:60,account-max:60,ip-max:120}`；键前缀 `casp:ratelimit:user-vo:{account,ip}:`；超限 `40300 "请求过于频繁，请稍后再试"` | `git diff`/配置摘录 + 单测 |
| G-SEC9-2 | 单测覆盖账号阈值、IP 跨账号阈值、维度隔离、首请求设 TTL；`UserVoRateLimitManagerTest` 4/4；既有 `UserControllerSecurityTest` 6/6 保持 | `target/sec9-targeted-test.log` |
| G-SEC9-3 | HTTP 实测：登录后连续 60 次 `GET /api/user/get/vo?id=<self>` 均 `code=0`，第 61 次 `code=40300`+中文提示；匿名仍 `40100`、非法 id 仍 `40000` | `target/sec9-http/T-SEC9-01..03`、`run-summary.txt` |
| G-SEC9-4 | 回归：全量 0 Fail/0 Err（预期 142=141+1 既有 skip）；package 成功；dev jar 冷启动 | `target/sec9-full-test.log`、`sec9-package.log` |
| G-SEC9-5 | 清洁与回写：临时用户逻辑删除、测试通知残留 0、DB 回基线（`operation_log` 只增）、Redis DB2/DB1=0、限流键/测试 token 清理、8101 释放、MySQL/Redis 存活、证据无口令/token/手机号明文；漏洞清单 v1.11（SEC-09 关闭 + SEC-10 登记）、根 plan v3.9.12、前端开发文档 v1.8；未 commit | SQL 对账、`redis-cli`、`netstat`、凭据复扫、文档链接 |

### 1.3 不在本轮范围

- 不改表结构/不执行 DDL（手机号列扩宽与存量加密迁移登记 SEC-10 另评审）；不改 `UserServiceImpl.getLoginUser/getUserVO`；不改前端/`pom.xml`/`sql/*`/其他 Controller/Service；不引入新依赖；不 `mvn clean`；不 commit。

---

## 2. 现状核对结论（2026-12-23 10:29 实测）

- Git：HEAD `ca08c20`（与 origin 同步，工作区 clean）。
- [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L204-L223)：`getUserVOById(long id, HttpServletRequest request)` 仅 `@GetMapping("/get/vo") @AuthCheck`；`id<=0` 抛 `PARAMETERS_ERROR(40000)`；`getLoginUser(request)`（匿名 40100）；`getById(id)`（不存在 40400）；`getUserVO(user, loginUser)` 视角裁剪；无频控。
- [ErrorCode.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/ErrorCode.java)：无 429/TOO_MANY；`FORBIDDEN_ERROR(40300, "禁止访问")`。
- [LoginAttemptManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/LoginAttemptManager.java)：SEC-05 固定窗口/锁键模板（`@Component`、`StringRedisTemplate`、`@Value` 配置、`increment`+首次 `expire`、`BusinessException`）。
- [NetUtils.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/utils/NetUtils.java#L20-L53)：`getIpAddress` 优先 `x-forwarded-for`（多代理取第一个），否则 `remoteAddr`（127.0.0.1 会映射本机网卡 IP），null 回落 `127.0.0.1`。
- [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L113-L121)：已有 `casp.login.*`，无 `casp.rate-limit.*`。
- [User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java#L91-L94)：`userPhone` 对应 `varchar(20)`；零 DDL 下无法容纳可逆密文。
- 前端 [user.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/api/modules/user.ts#L44-L46)：`getUserVOById` 仅模块声明，页面未调用；零改动。
- 环境：MySQL 3306、Redis 6379 存活（`save ""`、DB1/DB2=0）；8101 空闲；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1077`。

---

## 3. 技术方案

### 3.1 频控组件（D-1/D-2）

`src/main/java/com/yupi/springbootinit/cache/UserVoRateLimitManager.java`：

```java
@Component
@Slf4j
public class UserVoRateLimitManager {
    public static final String ACCOUNT_KEY_PREFIX = "casp:ratelimit:user-vo:account:";
    public static final String IP_KEY_PREFIX = "casp:ratelimit:user-vo:ip:";
    private static final int MAX_IP_KEY_LENGTH = 64;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Value("${casp.rate-limit.user-vo.window-seconds:60}")
    private long windowSeconds;
    @Value("${casp.rate-limit.user-vo.account-max:60}")
    private int accountMax;
    @Value("${casp.rate-limit.user-vo.ip-max:120}")
    private int ipMax;

    /** 账号/IP 双维度固定窗口计数；任一超限抛 40300 */
    public void checkAndAcquire(long userId, String ip) {
        if (userId > 0) {
            checkDimension(ACCOUNT_KEY_PREFIX + userId, accountMax, "account");
        }
        String normalizedIp = StringUtils.left(StringUtils.trimToEmpty(ip), MAX_IP_KEY_LENGTH);
        if (StringUtils.isNotBlank(normalizedIp)) {
            checkDimension(IP_KEY_PREFIX + normalizedIp, ipMax, "ip");
        }
    }

    private void checkDimension(String key, int max, String dimension) {
        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count == null) {
            return;
        }
        if (count == 1L) {
            stringRedisTemplate.expire(key, windowSeconds, TimeUnit.SECONDS);
        }
        if (count > max) {
            log.warn("user vo query rate limited, dimension={}, max={}, windowSeconds={}",
                    dimension, max, windowSeconds);
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "请求过于频繁，请稍后再试");
        }
    }
}
```

- 账号维度键用 userId（数值，无需规范化）；IP 键 `trim + left(64)`，空白跳过 IP 维度（账号维度兜底）。
- 固定窗口：首次自增设 TTL；窗口内计数只增不减，超限不删除计数键/不额外锁键（窗口到期自动恢复）。
- 超限日志不输出 IP/账号明文，仅维度与阈值。

### 3.2 控制器接入（D-2）

[UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L204-L223)：

```java
    @GetMapping("/get/vo")
    @AuthCheck
    public BaseResponse<UserVO> getUserVOById(long id, HttpServletRequest request) {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        // SEC-09：/user/get/vo 按账号 + IP 双维度频控，超限不查库
        userVoRateLimitManager.checkAndAcquire(loginUser.getId(), NetUtils.getIpAddress(request));
        User user = userService.getById(id);
        ThrowUtils.throwIf(user == null, ErrorCode.NOT_FOUND_ERROR);
        return ResultUtils.success(userService.getUserVO(user, loginUser));
    }
```

- 注入 `@Resource private UserVoRateLimitManager userVoRateLimitManager;` 与 `NetUtils` 导入。
- 顺序：`id<=0`（40000）→ 登录校验（40100）→ 频控（40300）→ 查库（40400）→ 视角裁剪；既有 SEC-01 行为不变。
- 前端零改动（超限按统一响应 `message` 展示；页面未直调该端点）。

### 3.3 配置（D-1）

`application.yml` `casp:` 下新增：

```yaml
  # 用户详情接口频控（SEC-09：/user/get/vo 按账号 + IP 双维度固定窗口计数）
  rate-limit:
    user-vo:
      # 计数窗口（秒）
      window-seconds: 60
      # 同一账号窗口内最大请求次数
      account-max: 60
      # 同一 IP 跨账号窗口内最大请求次数
      ip-max: 120
```

### 3.4 单测（D-3）

`src/test/java/com/yupi/springbootinit/cache/UserVoRateLimitManagerTest.java`（`@SpringBootTest`，依赖本地 Redis DB2）：

1. `testAccountLimitAtThreshold`：唯一 userId + 唯一 IP，循环 60 次 `checkAndAcquire` 不抛异常；第 61 次抛 `BusinessException`（code 40300，message「请求过于频繁，请稍后再试」）；账号键 TTL > 0；IP 计数 = 60。
2. `testIpLimitAtThresholdAcrossAccounts`：唯一 IP + 120 个唯一 userId，各 1 次通过；第 121 个新 userId 抛 40300；IP 键 TTL > 0；账号键已在 finally 清理。
3. `testDimensionsIsolated`：账号 A + IP1 连续 60 次通过、第 61 次 40300；随后账号 B + IP2 通过（不受影响）；账号 A + IP2 仍 40300（账号维度独立生效）；finally 清理本轮全部键。
4. `testWindowTtlSetOnFirstRequest`：单次调用后账号键与 IP 键均存在且 `0 < TTL <= 60`；`window-seconds` 配置为 60。

> 每个用例唯一键（`userId = 900000000L + nano`，IP 用 `10.249.x.x-<nano>` 字符串形式），`finally` 精确 `stringRedisTemplate.delete(accountKey/ipKey)`，不触碰其他键；不创建用户/不写业务表。

### 3.5 HTTP 取证（D-4）

1. 打包后启动 dev jar（8101，`CASP_DB_PASSWORD` 仅进程环境注入，日志 `target/sec9-app.log`），等待 `Started`。
2. 注册临时用户 `POST /api/user/register`（账号 `sec9<tstamp>`、口令随机临时值仅存 shell 变量），`POST /api/user/login` 取 `token`（网络往返打码保存，不写明文 token/local password）。
3. `GET /api/user/get/vo?id=<self>` 携带 `X-Login-Token` 连续 61 次：记录第 1～60 次 `code`（均 0）、第 61 次 `code=40300` 与 `message=请求过于频繁，请稍后再试`；`T-SEC9-01` 为次数统计摘要，`T-SEC9-02` 为第 61 次响应体，`T-SEC9-03` 为边界（匿名 40100、非法 id 40000、`id` 不存在且未超限前的 40400 可选）。
4. `run-summary.txt` 汇总（不写口令/token/手机号明文）。

### 3.6 手机号落库加密评估（D-5）

- 结论：**零 DDL 下不可行**。`user.userPhone varchar(20)`；11 位手机号经 AES-GCM（12B IV + 16B tag + ~11B 密文 ≈ 39B，Base64 后 ≥52 字符，加算法/版本前缀更长）或 SM4 同样超出 20 字符；且需密钥环境变量/KMS、存量数据回填、双写兼容、解密回显与查询口径评审。
- 处置：本轮不改表/不改落库格式；在 `当前项目漏洞或缺陷.md` 新增 **SEC-10（低）** 记录该 DDL 专项评估项（列扩宽方案、密钥注入与管理、存量迁移与回滚、脱敏回显与检索影响），SEC-09 因频控落地 + 评估完成关闭。

---

## 4. 改动面

| 文件 | 动作 |
| --- | --- |
| `src/main/java/com/yupi/springbootinit/cache/UserVoRateLimitManager.java` | 新增账号/IP 双维度固定窗口频控组件 |
| [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java) | `getUserVOById` 登录后查库前接入频控；注入组件 + `NetUtils` |
| [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml) | 新增 `casp.rate-limit.user-vo.{window-seconds,account-max,ip-max}` |
| `src/test/java/com/yupi/springbootinit/cache/UserVoRateLimitManagerTest.java` | 新增 4 用例 |
| `doc/2026-12-23/SEC-09-user-vo-ratelimit-10-29-12-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` / `doc/2026-12-18/前端开发文档.md` | 文档回写（漏洞清单登记 SEC-10） |

不改：前端、`pom.xml`、`sql/*`、`UserServiceImpl`、`ErrorCode`、其他 Controller/Service、`application-prod/test.yml`。

---

## 5. 数据与 SQL 口径

- 本轮无 DDL；HTTP 取证创建 1 个临时用户 `sec9<tstamp>`（注册可能产生一条通知，按主键与时间窗一并逻辑删除），不触碰保护账号 1/2/4/5。
- 全量 `mvn test` 通知增量：记录轮前/轮后计数与主键区间，按区间+时间窗 `UPDATE notification SET deleteTime=NOW()` 并扫残留 0；`operation_log` 只增（登录/注册/查询日志）。
- Redis：全量/HTTP 结束后精确 DEL `casp:ratelimit:user-vo:*` 与临时用户 token 键；DB2/DB1 回 0。
- 清理后只读 SQL 对账：DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`；Redis 0/0；8101 空闲；MySQL/Redis 存活。
- 证据与命令不写入口令/token/手机号明文（手机号展示字段为临时测试号码，证据中以 `code` 与响应结构摘要为主）。

---

## 6. 测试与取证计划

- 定向：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='UserVoRateLimitManagerTest,UserControllerSecurityTest'`（`target/sec9-targeted-test.log`），预期 10/10（4+6）。
- 全量：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test`（`target/sec9-full-test.log`），预期 `Tests run: 142, Failures: 0, Errors: 0, Skipped: 1`。
- 打包：`./mvnw.cmd package -DskipTests`（`target/sec9-package.log`）。
- HTTP 取证：见 §3.5 与 `target/sec9-http/`。
- 独立验算：配置 grep；单测阈值边界（60/61、120/121）；HTTP 次数与响应码；清理后 SQL/Redis/端口对账。

---

## 7. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| 固定窗口边界 | 窗口到期后计数重置；窗口内最后一秒集中请求可能触发阈值（符合"按产品需要"的低优先级加固预期） | 阈值/窗口在 `application.yml` 可配；如需更平滑可另立评审改滑动窗口/令牌桶 |
| XFF 可伪造 | `NetUtils.getIpAddress` 优先 `x-forwarded-for`，攻击者可轮换 XFF 绕过 IP 维度，但账号维度（60/分钟）仍生效；伪造 IP 也污染审计口径（既有约束） | 账号维度兜底；如需抗伪造需另立评审改可信代理链解析 |
| 测试污染 Redis | `@SpringBootTest` 会写限流键/既有 `UserControllerSecurityTest` 共享 IP 键 | 新测试用唯一 userId/IP 并 `finally` 精确 DEL；全量后精确清理 `casp:ratelimit:user-vo:*`；键 TTL 60s 自动过期 |
| 测试新增通知 | 全量固定 ~120 条通知（DV-F6-02）；HTTP 注册临时用户可能 +1 通知 | 按 D-0 主键区间+时间窗逻辑删除并扫残留；`operation_log` 只增 |
| 手机号明文仍在库 | 零 DDL 无法可逆加密；本轮仅完成评估 | 漏洞清单登记 SEC-10（低），后续单独 DDL 评审（扩列/密钥/迁移/回显） |

---

## 8. 验收命令

```bash
# 1) 测试与打包（本机 MySQL 口令仅以环境变量注入，不落盘）
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='UserVoRateLimitManagerTest,UserControllerSecurityTest' > target/sec9-targeted-test.log 2>&1
./mvnw.cmd test > target/sec9-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec9-package.log 2>&1
# 2) 启动 dev jar 8101 → 临时用户登录 → 61 次 /api/user/get/vo 取证（60×0 + 第 61 次 40300）
# 3) 停 jar → 临时用户/测试通知逻辑删除 → Redis 键/DB/端口对账 → 文档回写
```

---

## 9. 交接

- 下一代码项：**SEC-10**（低，手机号落库加密迁移 —— 需单独 DDL 评审：`user.userPhone` 扩列 + 密钥 env/KMS + 存量回填与回显/检索口径）；发布前置 FUNC-01～10 另行推进。
- 本轮三件套：`./SEC-09-user-vo-ratelimit-10-29-12-plan.md` / `-task.md` / `-build.md`。
