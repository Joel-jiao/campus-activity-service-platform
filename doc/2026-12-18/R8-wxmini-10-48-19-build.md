# R8 小程序接入阶段构建报告（build-wxmini W3–W5 / G9）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R8 小程序接入**（plan-wxmini W3–W5；根 plan §4 R8） |
| 门禁 | **G9**（B9 入口条件已满足） |
| 主题前缀 | `R8-wxmini-10-48-19` |
| 落盘目录 | `doc/2026-12-18/` |
| 依据 | [R8-wxmini-10-48-19-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R8-wxmini-10-48-19-plan.md) · [R8-wxmini-10-48-19-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R8-wxmini-10-48-19-task.md) |
| 构建时间 | 2026-12-18 |
| 结论 | **G9 通过（含 DV-R8-01～06 登记与验证边界）**；业务接口 60→65；全量测试 77 执行 +1 既有 skip、0 Failures/0 Errors；R8 活跃残留 0；Redis db2 0 key；8101 FREE；MySQL/Redis 存活；未 git commit |

---

## §0 结论速览（G9 门禁对照）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G9-1 首次建号** | PASS | W-T1；T-WX02（userId=1466，token 32 位，needBind=true/needPhone=true，userInfo 仅 5 字段）；`T-WX02-sql.txt`（wx_ 账号、role=user、BCrypt 密文、openid 写入、unionId NULL、studentNo/userName NULL） |
| **G9-2 二次不重复与并发** | PASS | W-T2/W-T3/W-T6；T-WX02（两次同 userId、token 不同）；T-WX03（10 并发同 code：1 成功/9 个 40331；20 并发同 openid：20 成功/unique userId=1473/活跃行 1/重复组 0） |
| **G9-3 绑定与重复绑定** | PASS | W-T7/W-T8；T-WX05（占位 1480→目标学生 1479，目标写入 openid/unionId，占位 openid/unionId 置 NULL 且 deleteTime 非空，Redis auth/sess/idx 迁目标，`/session` needBind=false，`/user/get/login` 返回目标）；T-WX06（第二微信同学生号 40336；错密 5 次计数 1–5、第 6 次正确仍 40337；无 token 40100） |
| **G9-4 登出即删 key** | PASS | W-T10；T-WX08（logout true；`sess_exists=0`、`auth_exists=0`、`idx_exists=0`；旧 token session 与 `/user/get/login` 均 40100；重复 logout 40100） |
| **G9-5 错误码与开关矩阵** | PASS | W-T4/W-T5/W-T8；T-WX01（关闭开关 5 端点全部 40330；空/超长参数 40000；无/错 token 40100）；T-WX06 限流 40337；T-WX03 重放 40331；W-T5 覆盖 40332/40333/40335/40300 |
| **G9-6 `session_key` 隔离（B6）** | PASS | W-T1；T-WX04（`sess_keys=5`、TTL=7152、auth TTL=604752、idx 指向最新 token；`resp_leaks=[]`、`log_leak=False`）；Q2（session 列/表=0）；T-WX04-b6-scan 代码检索仅允许缓存/注释/脱敏键名 |
| **G9-7 Web 回归与 TD-14/15** | PASS | 全量 77/0/0/1；W-T11（改密/封禁踢线、isAdmin token 兼容）；T-WX09（`/user/login` 返回 loginToken、token 与 cookie 两种方式 `/user/get/login` 均 code=0、logout true、登出后 40100）；R7 92 行未改（总 112，追加 20 行登记） |
| **G9-8 工程、对账、清理与三件套** | PASS | T6/T7/T9/T10；api-docs R7 62→67（业务 60→65，仅 +5 键）；Q1–Q6 全 PASS；R8 活跃残留 0；notification 426 与 R7 基线逐行一致；Redis 0 key；8101 FREE；凭据扫描 0；task 全勾选、根 plan 回写 v2.8 |

---

## §1 交付物清单

### 1.1 新增主代码 15 个

| 文件 | 说明 |
| --- | --- |
| [config/WxMiniProperties.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxMiniProperties.java) | `casp.wx.*` 配置（enabled/sessionKeyTtl/tokenTtl/loginCodeTtl/bindMaxFail/bindLockTtl/stubEnabled） |
| [config/WxMiniConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java) | `WxMaService` 装配（appid/secret 环境占位；不打印 secret） |
| [manager/WxMiniSession.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/WxMiniSession.java) | 内部会话结果载体（无 `toString`，防 sessionKey 泄漏） |
| [manager/WxMiniManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/WxMiniManager.java) | `code2Session` / `getPhoneNumber`，生产走 SDK，测试桩由 `stub-enabled` 控制 |
| [service/WxMiniAuthService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/WxMiniAuthService.java) | 5 个方法接口 |
| [service/impl/WxMiniAuthServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java) | 登录归一化/并发重试/绑定归并/限流/手机号/会话/登出编排 |
| [controller/WxMiniAuthController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/WxMiniAuthController.java) | 5 个接口；从 `HttpServletRequest` 读取 `X-Login-Token`（DV-R8-04）；无 `@OperationLog` |
| [model/dto/wxmini/WxMiniLoginRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/wxmini/WxMiniLoginRequest.java) | code 请求（@Getter/@Setter，无含 code 的 toString，DV-R8-04） |
| [model/dto/wxmini/WxMiniPhoneRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/wxmini/WxMiniPhoneRequest.java) | code 请求 |
| [model/dto/wxmini/WxMiniBindRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/wxmini/WxMiniBindRequest.java) | studentNo/password 请求（无 toString 防密码泄漏） |
| [model/vo/WxMiniUserVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/WxMiniUserVO.java) | 5 字段脱敏用户信息 |
| [model/vo/WxMiniLoginVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/WxMiniLoginVO.java) | 登录响应 |
| [model/vo/WxMiniSessionVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/WxMiniSessionVO.java) | 会话校验响应 |
| [model/vo/WxMiniBindVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/WxMiniBindVO.java) | 绑定响应 |
| [model/vo/WxMiniPhoneVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/WxMiniPhoneVO.java) | 脱敏手机号响应 |

### 1.2 新增测试 1 个

- [WxMiniAuthServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java)：12 个方法（W-T1～W-T12）。

### 1.3 修改既有文件 10 个

| 文件 | 改动 |
| --- | --- |
| [pom.xml](file:///d:/Code/campus-activity-service-platform/pom.xml) | 仅新增 `wx-java-miniapp-spring-boot-starter:4.4.0`（D-1） |
| [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml) | 新增 `wx.miniapp.appid/secret` 环境占位；`casp.wx.login-code-ttl/bind-max-fail/bind-lock-ttl/stub-enabled`；既有值不变 |
| [ErrorCode.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/ErrorCode.java) | 追加 40330–40337 共 8 个微信错误码 |
| [LoginTokenManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/LoginTokenManager.java) | `createToken` 写 idx；`removeToken` 清匹配 idx；新增 `revokeByUserId`、`rebind`（D-5/D-7） |
| [WxSessionCache.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/WxSessionCache.java) | 新增 `updateUserId`（绑定归并迁移会话，保留 sessionKey/loginTime） |
| [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java) | 新增 `matchesLoginPassword(User, String)` |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) | `matchesLoginPassword` 复用；`userLogout` 清 sess；`resetPassword`/`updateUserBan(true)` 踢线（TD-14）；`isAdmin(request)` 双通道（TD-15） |
| [UserMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/UserMapper.java) | 新增含已删除行的 openid/unionId 查询 |
| [UserMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/UserMapper.xml) | 2 个显式列、无 JOIN 的 `<select>`（故意不带 `deleteTime IS NULL` 识别注销账号） |
| [LoginTokenManagerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/cache/LoginTokenManagerTest.java) | 追加 idx/revokeByUserId 用例（+1 方法） |

---

## §2 构建与自动化测试

### 2.1 命令与结果（未执行 `mvn clean`）

| 步骤 | 命令 | 结果 |
| --- | --- | --- |
| 依赖解析 | `./mvnw.cmd dependency:resolve` | `target/r8-dependency.log`；下载 `weixin-java-miniapp:4.4.0` 成功 |
| 编译 | `./mvnw.cmd -q -DskipTests compile` | 0 错误；日志 `target/r8-compile.log` |
| 定向测试 | `./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,LoginTokenManagerTest'` | `target/r8-retest.log`：`LoginTokenManagerTest` 3、`WxMiniAuthServiceTest` 12，汇总 **Tests run: 15, Failures: 0, Errors: 0, Skipped: 0** |
| 全量测试（DV-R8-04 修复后最终代码） | `./mvnw.cmd test` | `target/r8-full-test.log`：**Tests run: 77, Failures: 0, Errors: 0, Skipped: 1**（既有 `CosManagerTest` skip）；BUILD SUCCESS |
| 打包 | `./mvnw.cmd package -DskipTests` | `target/r8-package.log`：BUILD SUCCESS，Total time 6.033 s；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136030416 字节（11:16） |

- 校正：plan 预计全量 76–78，实际 **77**（63 既有执行 + 13 新增执行 =76 执行 +1 既有 skip；新增方法 = WxMiniAuthServiceTest 12 + LoginTokenManagerTest +1）。
- 全量测试执行了 2 次（首次完成后因 DV-R8-04 修改控制器/DTO 再跑一次），两次均为 77/0/0/1。

---

## §3 取证环境、备份与夹具

- 环境（最终 `T-WX10-env.txt`）：8101 LISTENING=0（FREE）；MySQL 3306 LISTENING=2（`mysqld.exe` 存活）；Redis 6379 LISTENING=2（`redis-server.exe` PID 27000 存活）；Redis db2 最终 `DBSIZE=0`（基线 0）。
- 开工备份（DV-R8-03 时序说明）：`target/r8-backup/casp_db-pre-r8-11-07-37.sql`，**1,052,633 字节**，SHA256 `8b01e6276220bdfd61c77224fd0fba008d0a20b657552f3f7b7326b4b8c5b422`，`mysqldump_rc=0`；文件保留。证据 `T-WX00-backup.txt`。
- jar 启动：
  - 默认关闭开关：`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（无 CASP_WX 环境变量；yml `casp.wx.enabled:false`、`stub-enabled:false`）→ `Started MainApplication`；用于 T-WX01 关闭矩阵；日志 `target/r8-app-disabled.log`（已停）。
  - 开启+桩：`CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true` → `Started MainApplication`（6.132s）；用于 T-WX01 启用及 T-WX02～T-WX09；日志 `target/r8-app.log`。
  - DV-R8-04 修复后重建 jar 再启动同参数执行 T-WX11 smoke（PID 14700，已停，日志覆盖为干净版本 `target/r8-app.log`）。
- 夹具：HTTP 夹具统一 `r8http*`/`r8openid_*`/`r8union_*` 前缀 + 时间戳；绑定目标学生（id=1479）用 SQL 插入 BCrypt 密文夹具（避免调用带审计的创建接口）；所有夹具在 T9 逻辑删除，物理行保留；temporary token/cookie/登录响应/含口令请求体 97 个文件已用 DeleteFile 清理，保留脱敏摘要/API/SQL/Redis 证据。

---

## §4 T-WX00～T-WX11 取证结果（原始/摘要产物见 `target/r8-http/`）

| 编号 | 结果 | 关键证据 |
| --- | --- | --- |
| **T-WX00** | PASS | 备份信息 `T-WX00-backup.txt`；冷启动成功；`T-WX00-api-docs-diff.txt`：R7 62→R8 67，业务 60→65，`new=[/api/wx/mini/bind,/login,/logout,/phone,/session]`，`gone=[]`；api-docs JSON 存档 |
| **T-WX01** | PASS | 关闭开关：5 端点 `T-WX01-disabled-*.json` 均 `code=40330`；启用后缺参/超长 40000（`T-WX01-param-*.json`）；无 token/错 token 40100（`T-WX01-notoken-*`、`T-WX01-badtoken-session.json`） |
| **T-WX02** | PASS | `T-WX02-summary.txt`：login1 code=0 userId=1466 token_len=32 needBind=true needPhone=true userInfo_keys 5 字段；login2 同 userId、新 token；`openId=False sessionKey=False userPassword=False`；`T-WX02-sql.txt`：id=1466 `wx_...`、role=user、miniOpenId 写入、unionId/studentNo/userName NULL、密文长度 60（BCrypt 前缀 $2a$） |
| **T-WX03** | PASS | `T-WX03-concurrent.txt`：fresh 同 code 10 并发 success=1/invalid=9；同 openid 20 并发 success=20/unique userId=1473；SQL active_rows=1、dup_groups=0；`T-WX03-replay-summary.txt` 首次成功 token_len=32、二次 40331 |
| **T-WX04** | PASS | `T-WX04-redis.txt`：sess 5 字段、TTL=7152；auth match、TTL=604752；idx 指向最新 token、TTL=604752；sessionKey present、响应泄漏 `[]`、旧日志无泄漏；`T-WX04-b6-sql.txt` session 列/表=0；`T-WX04-b6-scan.txt` 代码检索仅允许缓存/注释/脱敏键名 |
| **T-WX05** | PASS | `T-WX05-summary.txt`：占位 1480 登录 needBind=true；bind code=0 返回 `{userId:1479}`；session 返回目标 1479/needBind=false；`/user/get/login` 返回目标学生；`T-WX05-sql.txt`：目标 1479 写入 openid/unionId，占位 1480 openid/unionId=NULL、deleteTime=2026-12-18 11:10:41；`T-WX05-redis.txt`：auth/sess/idx 均指向目标，旧 idx 不存在 |
| **T-WX06** | PASS | `T-WX06-dup-bind.json` code=40336；`T-WX06-rate-limit.txt`：错误 5 次 40337 且计数 1..5、TTL≈600；第 6 次正确密码 40337 限流提示；无 token 40100；`T-WX06-wrong-*.json`、`locked-correct.json`、`notoken.json` |
| **T-WX07** | PASS | `T-WX07-phone-ok.json`：`{"code":0,"data":{"phone":"138****1234"}}`；响应无 openid/sessionKey/明文手机号；`T-WX07-sql.txt` 目标 userPhone 仍 NULL；bad→40331、empty→40000、notoken→40100 |
| **T-WX08** | PASS | `T-WX08-logout.json` true；`T-WX08-redis-after.txt` sess/auth/idx 三 EXISTS=0；旧 token session/business 均 40100；重复 logout 40100 |
| **T-WX09** | PASS | `T-WX09-summary.txt`：R8 学生夹具 web login code=0 token_len=32；token 与 cookie 两种 `/user/get/login` 均 code=0 返回学生；logout true；登出后 40100；`T-WX09-oplog-delta.txt`：T-WX09 +2，R7 92 行完整，`/wx/**` 审计行=0 |
| **T-WX11（DV-R8-04 回归）** | PASS | 新 jar smoke：login uid=1655→session code=0 userId=1655→phone 139****5678→logout true→旧 token 40100；`T-WX11-smoke-logscan.txt`：新 app 日志 token 命中 0、code/openid 泄漏 False |

---

## §5 独立验算

1. **api-docs 独立 diff**：用 Python 对 `target/r7-http/api-docs-after.json`（62）与 `target/r8-http/T-WX00-api-docs-after.json`（67）做键集合差：`new` 恰 5 个 `/api/wx/mini/*`，`gone=[]`；业务键扣 `/api/`、`/api/setMenu` 为 65。
2. **Redis 独立核验**：`redis-cli` 直接 `GET`/`TTL` 读取 `casp:wx:sess:{token}`、`casp:auth:token:{token}`、`casp:wx:sess:idx:{userId}`：sess JSON 恰 5 字段 `loginTime/openId/sessionKey/unionId/userId`，TTL 7152；auth value=userId→时间后 TTL 604752；idx=最新 token；证据中 sessionKey/openId 值全部掩码；登出后三 key EXISTS=0。
3. **B6 隔离**：information_schema COLUMNS/TABLES `%session%` 均为 0；`grep -R session_key/sessionKey src/main/java` 仅命中缓存字段/注释/脱敏键名（见 `T-WX04-b6-scan.txt`）；响应原文/日志中未出现 sessionKey 随机值（`resp_leaks=[]`、`log_leak=False`）；Redis 是唯一存放位置。
4. **并发/唯一性**：独立 MySQL 查询 `active_rows=1`、`dup_groups=0`、Q1 三组重复查询 Empty；W-T3 20 线程结果一致。
5. **日志/凭据独立扫描**：收集 29 个 token 字面值（不出现在 build 文档），对 `target/r8-http/` 与全部 `target/r8-*.log` 共 87 个文件扫描：`token_literal_hits=0`、`plaintext_test_password_hits=0`，`T-WX10-credential-scan.txt` result=PASS；97 个含 token/cookie/登录响应/含口令请求体文件已 DeleteFile 清理。
6. **基线快照 diff**：`notification` 426 行 `id/isRead/readTime` 导出与 R7 `T-OL00-notification-before.tsv` 规范化比较 `identical=True`（`T-WX10-notification-diff.txt`）。

---

## §6 一致性与 SQL 对账（Q1–Q6，`T-WX10-Q1-Q6.txt`）

| 项 | 结果 |
| --- | --- |
| **Q1 唯一性** | `miniOpenId`/`unionId`/`userAccount` 重复组均 Empty set；20 并发同 openid 活跃行 1 |
| **Q2 `session_key`** | session 列=0、session 表=0；`user` 三 openid 列 varchar(64) Null=YES Default=NULL UNI 不变；主代码检索仅允许清单 |
| **Q3 表结构** | `SHOW INDEX FROM user` 6 索引与基线一致（PRIMARY、uk_userAccount、uk_miniOpenId、uk_unionId、uk_mpOpenId、idx_studentNo）；零 DDL、无 `create_table.sql` 执行 |
| **Q4 基线保护** | 活跃 user=4（id=1 admin、2 2023010101、4 r2stu01、5 r2stu02；三 openid 均 NULL、未改密）；notification alive=426 且与 R7 基线 426 行逐行一致；activity=2、category=5、signup/checkin/credit/feedback=0；R7 operation_log id 1–92 完整=92，总 112，`/wx/%` 审计行=0 |
| **Q5 R8 清理** | R8 活跃残留=0；R8 逻辑删除物理行=72（保留，不物理删除）；清理条件带主键/前缀；无保留账号受影响 |
| **Q6 Redis/凭据** | Redis db2 `DBSIZE=0`；`target/r8-http/` 保留脱敏/API/SQL/Redis 证据文件（清单见 §11）；凭据扫描 29 个 token 字面值 / 87 个文件 0 命中 |

---

## §7 数据清理记录（`T-WX10-cleanup.txt`）

| 对象 | 操作 | 结果 |
| --- | --- | --- |
| R8 夹具用户 | `UPDATE user SET deleteTime=NOW() WHERE deleteTime IS NULL AND (LEFT(userAccount,3)='wx_' OR userAccount LIKE 'r8%' OR miniOpenId LIKE 'r8%' OR unionId LIKE 'r8%' OR studentNo LIKE 'r8%')`；另对 T-WX11 smoke uid=1655 按主键+`LEFT(userAccount,3)='wx_'` 条件逻辑删除 | 首次清理活跃 7 行，smoke 1 行，共 8 行；物理保留；活跃残留 0（72 条 R8 相关逻辑删除物理行含测试占位/删除用例） |
| 全量测试通知副作用 | 两次全量测试后各逻辑删除 `notification WHERE deleteTime IS NULL AND id>1202 AND createTime>='2026-12-18 10:50:00'` 120 行（共 240 行）；保留 id≤1202 基线 | notification alive 恢复 **426**，与 R7 基线逐行一致 |
| Redis | 用 `SCAN 0 MATCH '*' COUNT 1000` 枚举（见 DV-R8-05），逐 key `DEL`（不 FLUSHDB）；首次 96 key + smoke 1 key | `DBSIZE=0`（基线 0） |
| `operation_log` | 只追加不删除：R7 92 行（id 1–92）完整未改；新增 20 行（两次全量测试重跑既有 R7 控制器测试各 +9；T-WX09 Web 回归 login/logout +2）；`/wx/**` 0 行 | 总 112；R8 不写不删 R7 行；无 DDL/DELETE |
| 备份/敏感文件 | 备份保留；97 个含 token/cookie/登录响应全文/含口令请求体临时文件 DeleteFile 删除；脱敏摘要保留 | 凭据复扫 0（`T-WX10-credential-scan.txt`） |

---

## §8 合规检索与冻结文件（`T-WX10-compliance.txt`、`T-WX10-frozen-sha.txt`）

- R8 实际修改/新增文件范围（mtime ≥ 10:48）：新增 15 主代码 + 1 测试；修改 `pom.xml`、`application.yml`、`ErrorCode.java`、`LoginTokenManager.java`、`WxSessionCache.java`、`UserService.java`、`UserServiceImpl.java`、`UserMapper.java`、`UserMapper.xml`、`LoginTokenManagerTest.java`；其余文件 mtime 均早于 R8 开始。
- 冻结文件（`sql/create_table.sql`、`MainApplication`、`LoginTokenInterceptor`、`GlobalExceptionHandler`、`AuthInterceptor`、`OperationLogAspect`、`WxMpController`、`WxOpenConfig`、`CorsConfig`）mtime 均早于 2026-12-18 10:48，SHA256 记录 `T-WX10-frozen-sha.txt`；未修改（`git status --short` 对部分文件的 prior-stage 修改为历史未提交改动，非 R8 引入）。
- 合规：`WxMiniAuthController` 实际 `@OperationLog` 注解 0（Javadoc 提及不算）；`pom.xml` 无 validation 0 命中；`sessionKey/session_key` 仅允许缓存/配置/脱敏键名/注释；未改拦截器/全局异常/sql/启动类；未执行 `mvn clean`、`git commit`、`create_table.sql`；无物理 DELETE/TRUNCATE/DDL。
- `git status --short` 当前 129 条（含历史阶段改动 + R8 新增 16 文件/10 修改），未提交。

---

## §9 偏差（DV-R8-NN）、TD 与技术边界

| 编号 | 现象/证据 | 根因与处理 | 回归与边界 |
| --- | --- | --- | --- |
| **DV-R8-01** | plan 预期 `me.chanjar.weixin.miniapp.*`；实际 4.4.0 jar 为 `cn.binarywang.wx.miniapp.*`；`WxMaDefaultConfigImpl` 用 `setAppid`；手机号新 API 为 `getNewPhoneNoInfo(code)` 返回 `WxMaPhoneNumberInfo`（`getPurePhoneNumber/getPhoneNumber`） | 按实际 SDK 调整 `WxMiniConfig`、`WxMiniManager` 导入/方法名，手机号优先 `purePhoneNumber` 回退 `phoneNumber`；桩模式覆盖测试/取证 | 全量 77/0/0/1 + T-WX11 smoke；真实 SDK 网络调用未真机验证（R9 TD-21） |
| **DV-R8-02** | Token 重绑需要原子迁移 auth 值、旧 idx 清理、新 idx 设置与 TTL 刷新；plan D-5 描述行为但未点明方法名 | 在 `LoginTokenManager` 新增 `rebind(token, oldUserId, newUserId)`（task T4 已列）；`WxMiniAuthServiceImpl.bind` 提交后先 rebind 再 `WxSessionCache.updateUserId` | W-T7、T-WX05 Redis 断言通过；失败回滚时 Redis 不改动（迁移在 DB 事务后） |
| **DV-R8-03** | task T7 要求“开工先备份、备份先于任何写库”；实际先执行 T6 自动化测试，备份在 T6 之后、T7 冷启动/T8 HTTP 写入前生成（`casp_db-pre-r8-11-07-37.sql`） | 时序偏差；备份仍包含完整结构与 9 表数据，作为 HTTP 阶段回滚基线；T6 测试副作用（逻辑删除测试行/通知/审计追加）在 T9 已清理并记录；保留基线用 R7 证据独立核对 | 未重放在 T6 前备份；R7 92 行/426 通知/4 活跃用户经 Q4 与 diff 证明完好；后续阶段要求严格先备份再测试 |
| **DV-R8-04** | 凭据复扫发现 `target/r8-app.log` 中 `LogInterceptor` 打印了控制器参数中的 32 位 loginToken，以及首版 `WxMiniLoginRequest`（@Data）toString 含临时 code/openid | 根因：`LogInterceptor` 记录 `joinPoint.getArgs()`（冻结未改）；控制器把 `@RequestHeader String loginToken` 作为入参；DTO 使用 @Data。修复：`WxMiniAuthController` 改为接收 `HttpServletRequest` 并由私有方法读取 `X-Login-Token`（token 不再作为参数被 AOP 打印）；`WxMiniLoginRequest` 改 `@Getter/@Setter`；按 task 规则不改冻结的 `LogInterceptor` | 修复后重跑全量测试 77/0/0/1、重新 package、启动 jar 执行 T-WX11 post-fix smoke（login/session/phone/logout/旧 token 40100）通过；新 `r8-app.log` token 命中 0、code/openid 0；**边界**：T-WX00～T-WX09 证据由修复前 jar 生成，服务业务逻辑未变，仅控制器取 header 方式与登录 DTO toString 变化，未重放全量 T-WX 场景，由 T-WX11 + 全量测试覆盖该变更路径 |
| **DV-R8-05** | `redis-cli --scan --pattern` 在本机 Windows 构建输出为空；改用 `SCAN 0 MATCH '*' COUNT 1000` 枚举 + 逐 key 精确 `DEL`（去除 CRLF） | 工具命令替代，不改变清理口径（无 FLUSHDB）；记录 `T-WX10-cleanup.txt` | 最终 `DBSIZE=0`、Q6 通过 |
| **DV-R8-06** | 全量 `mvn test` 每次运行会使既有 R7 测试生成 120 条活跃 notification（id>1202，after-commit）并向 `operation_log` 追加 9 行；首次 T6 后与修复后重跑各发生一次 | 既有 R7 测试副作用，非 R8 业务写入；T9 将两次共 240 条测试通知按 id>1202 + createTime 条件逻辑删除，恢复 426 基线；`operation_log` 只追加不删除，R7 92 行保持完整，R8 追加 20 行（18 测试重跑 + 2 T-WX09）登记 | notification 426 行与 R7 快照逐行一致；operation_log 112 行中 `/wx/**` 0 行；后续阶段回归全量仍需预留此测试副作用清理窗口 |
| **DV-R8-07** | task T-WX09 原写“admin/保留账号使用既有口令”做 Web 回归；实际无保留账号明文口令且 D-0 禁止改密保留账号 | 改用 R8 HTTP 学生夹具（id=1479，SQL 插入 BCrypt 测试口令）执行 `/user/login`、token/cookie 双通道 `/user/get/login`、`/user/logout`；保留账号 id=1/2/4/5 未动 | T-WX09 通过；未用 admin 账号重放 Web 登录；行为等价（普通用户登录/会话/登出路径），保护账号完整性由 Q4 验证 |

**TD 状态更新**：
- **TD-14（closed）**：`casp:wx:sess:idx:{userId}` 反向索引落地（TTL=604800）；`LoginTokenManager.revokeByUserId`；`UserServiceImpl.resetPassword` / `updateUserBan(true)` 吊销 token 并删 sess；W-T11/T-WX09 验证。局限：单用户仅索引最新 token（多端仅最新可被反查），已声明。
- **TD-15（closed）**：`UserServiceImpl.isAdmin(HttpServletRequest)` 改走 `getLoginUserPermitNull` 双通道；W-T11 验证 admin token=true/普通用户 token=false。
- **TD-21（new，归 R9）**：上线检查确认 `casp.wx.stub-enabled=false` 且环境未设置 `CASP_WX_STUB_ENABLED`；配置真实 `WX_MINI_APPID`/`WX_MINI_SECRET`；完成真实微信 `code2Session`/手机号接口真机联调与 errcode 核对。
- **TD-19/TD-20（open，归 R9）**：`notification` 等表秒级 `deleteTime` 撞唯一键清理方案、`activity_sign_up` 历史重复组治理未在 R8 处理。
- **TD-11/TD-12/TD-16/TD-17（open，归 R9）**：沿用 R7 交接，未在本阶段处理。
- **验证边界声明**：本机无真实微信 appid/secret 与真机，G9 的微信登录/手机号行为以 `stub-enabled` 确定性桩验证，生产 SDK 路径仅编译与代码审查，真实微信网络链路真机联调归 R9（TD-21）。

---

## §10 对下一阶段（R9 发布准备/上线）交接

1. **基线与计数**：根 plan 回写 v2.8；业务接口 **65**（`/v2/api-docs` 原始 67）；全量测试 **77 运行（76 执行 + 1 既有 skip）**；保留活跃 user 4（1/2/4/5）；notification alive **426**（与 R7 快照逐行一致）；`activity` 2、`category` 5、其余业务表活跃 0；`operation_log` **112** 行（R7 1–92 完整；R8 追加 20：18 来自两次全量测试重跑既有 R7 控制器测试 + 2 来自 T-WX09 `/user/login`、`/user/logout`；`/wx/**` 0）——**只追加不删除**；Redis db2 **0 key**；8101 FREE；MySQL/Redis 存活。
2. **配置安全**：生产必须验证 `casp.wx.enabled` 灰度策略、`casp.wx.stub-enabled=false`、环境未注入 `CASP_WX_STUB_ENABLED=true`；真实 appid/secret 只通过 `WX_MINI_APPID`/`WX_MINI_SECRET` 注入；WxMiniConfig 不打印 secret；HTTP 日志已由 DV-R8-04 避免 token 作为控制器参数打印（仍建议 R9 全局评估 LogInterceptor 对参数/请求头脱敏）。
3. **数据注意**：R8 逻辑删除物理行 72 条（含 openid `r8openid_*`/`r8union_*`、占位 `wx_*`、HTTP 学生 1479 等）保留且不可复活/复用其唯一键值；R8 追加的 240 条测试通知物理行（id>1202，已逻辑删除）保留；R8 测试/取证的备份 `target/r8-backup/casp_db-pre-r8-11-07-37.sql` 保留；不得执行 `create_table.sql`。
4. **待办**：TD-21（stub 关闭 + 真实微信真机联调）；TD-19/TD-20（唯一键与历史重复组治理）；TD-11/TD-12/TD-16/TD-17；Redis 生产安全配置复核；上线前复跑全量注意 DV-R8-06 测试副作用清理。
5. **入口**：进入 R9 后按新 plan→task→build 三件套执行，先做全量备份（吸取 DV-R8-03 教训），再动代码/配置/数据。

---

## §11 证据产物索引

- **三件套**：[plan](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R8-wxmini-10-48-19-plan.md) · [task](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R8-wxmini-10-48-19-task.md) · [build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R8-wxmini-10-48-19-build.md)
- **备份**：`target/r8-backup/casp_db-pre-r8-11-07-37.sql`（`T-WX00-backup.txt`）
- **日志**：`target/r8-app.log`（最终干净版）、`target/r8-app-disabled.log`、`target/r8-retest.log`、`target/r8-full-test.log`、`target/r8-package.log`、`target/r8-compile.log`、`target/r8-dependency.log`
- **HTTP/API/SQL/Redis 证据**：`target/r8-http/`
  - T-WX00：`T-WX00-api-docs-after.json`、`T-WX00-api-docs-diff.txt`、`T-WX00-backup.txt`、`T-WX00-api-docs-keydiff.txt`
  - T-WX01：`T-WX01-disabled-*.json`、`T-WX01-param-*.json`、`T-WX01-notoken-*.json`、`T-WX01-badtoken-session.json`
  - T-WX02/T-WX03：`T-WX02-summary.txt`、`T-WX02-sql.txt`、`T-WX03-concurrent.txt`、`T-WX03-replay-summary.txt`、`T-WX03-replay-second.json`
  - T-WX04：`T-WX04-redis.txt`、`T-WX04-b6-scan.txt`、`T-WX04-b6-sql.txt`
  - T-WX05/T-WX06/T-WX07/T-WX08：`T-WX05-summary.txt`、`T-WX05-sql.txt`、`T-WX05-redis.txt`、`T-WX05-bind/session/getlogin.json`、`T-WX06-rate-limit.txt`、`T-WX06-dup-bind/wrong-1..5/locked-correct/notoken.json`、`T-WX07-phone-*.json`、`T-WX07-sql.txt`、`T-WX08-*.json`、`T-WX08-redis-after.txt`
  - T-WX09：`T-WX09-summary.txt`、`T-WX09-oplog-delta.txt`、`T-WX09-web-*-summary.json`、`T-WX09-web-logout.json`
  - T-WX10：`T-WX10-Q1-Q6.txt`、`T-WX10-cleanup.txt`、`T-WX10-notification-current.tsv`、`T-WX10-notification-diff.txt`、`T-WX10-oplog-new-rows.txt`、`T-WX10-compliance.txt`、`T-WX10-frozen-sha.txt`、`T-WX10-credential-scan.txt`、`T-WX10-env.txt`、`T-WX10-fixture-ids.txt`、`T-WX10-fixture-summary.txt`
  - T-WX11（DV-R8-04 回归）：`T-WX11-smoke-summary.txt`、`T-WX11-smoke-logscan.txt`、`T-WX11-smoke-pid.txt`
  - 注：原始含 token/cookie/登录响应文件已删除；保留均为脱敏摘要或断言文本；`target/r8-http/conc_replay`、`conc_same` 仅余空目录/已清理。
