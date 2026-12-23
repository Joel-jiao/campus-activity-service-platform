# SEC-09 `/user/get/vo` 接口频控加固 + 手机号落库加密评估 · 交付（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-09 低优先级漏洞加固**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.11 → **v3.9.12**） |
| 主题前缀 | `SEC-09-user-vo-ratelimit-10-29-12` |
| 落盘目录 | `doc/2026-12-23/` |
| 执行时间 | 2026-12-23 10:29～10:38 |
| 依据 | [SEC-09 plan](./SEC-09-user-vo-ratelimit-10-29-12-plan.md) / [SEC-09 task](./SEC-09-user-vo-ratelimit-10-29-12-task.md) |
| 入口基线 | HEAD `ca08c20`（clean）；后端全量 138（137+1 skip）；DB `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1077`；Redis DB2/DB1=0；8101 空闲 |
| 本轮结论 | **G-SEC9-1～5 全部达成**；SEC-09 关闭；手机号落库加密评估完成并登记 **SEC-10**（低，后续 DDL 专项）；未 commit |

---

## 0. 结论速览（G-SEC9 门禁对照）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| G-SEC9-1 频控组件与配置 | **达成**：新增 `UserVoRateLimitManager`；`application.yml` 新增 `casp.rate-limit.user-vo.{window-seconds:60,account-max:60,ip-max:120}`；键 `casp:ratelimit:user-vo:{account,ip}:*`；超限 `40300 "请求过于频繁，请稍后再试"` | [UserVoRateLimitManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/UserVoRateLimitManager.java)、[application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L122-L131)、[UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L218-L230) |
| G-SEC9-2 单测 | **达成**：`UserVoRateLimitManagerTest` 4/4；定向 10/10（含既有 `UserControllerSecurityTest` 6/6） | `target/sec9-targeted-test.log` |
| G-SEC9-3 HTTP 实测 | **达成**：第 1～60 次 `code=0`，第 61 次 `code=40300`「请求过于频繁，请稍后再试」；匿名 `40100`、`id=0` `40000`、第二账号隔离 `0`、不存在目标 `40400` | `target/sec9-http/T-SEC9-01..03` |
| G-SEC9-4 回归与打包 | **达成**：全量 `Tests run: 142, Failures: 0, Errors: 0, Skipped: 1`（+4 用例）；`package` BUILD SUCCESS；dev jar 冷启动 `Started` | `target/sec9-full-test.log`、`target/sec9-package.log`、`target/sec9-app.log` |
| G-SEC9-5 清洁与回写 | **达成**：临时用户逻辑删除残留 0；测试通知区间逻辑删除后 `notification=426`；DB 回基线（`operation_log=1090` 只增 +13）；Redis DB2/DB1=0；8101 释放；证据无口令/token 明文；文档回写 v3.9.12 / v1.11 / v1.8 | `target/sec9-http/T-SEC9-04..05`、SQL 对账、凭据复扫 |

---

## 1. 交付物清单

| 类别 | 文件 | 说明 |
| --- | --- | --- |
| 频控组件 | [UserVoRateLimitManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/UserVoRateLimitManager.java) | 新增；账号 + IP 双维度 Redis 固定窗口计数，超限 40300 |
| 控制器 | [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L218-L230) | `getUserVOById`：`getLoginUser` 后、`getById` 前调用频控；注入组件 + `NetUtils` |
| 配置 | [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L122-L131) | 新增 `casp.rate-limit.user-vo.{window-seconds,account-max,ip-max}` |
| 单测 | [UserVoRateLimitManagerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/cache/UserVoRateLimitManagerTest.java) | 新增 4 用例（账号阈值/IP 阈值/维度隔离/首请求 TTL） |
| 三件套 | `doc/2026-12-23/SEC-09-user-vo-ratelimit-10-29-12-{plan,task,build}.md` | 本轮交付 |
| 文档回写 | `plan.md` v3.9.12、`当前项目漏洞或缺陷.md` v1.11（SEC-09 关闭 + SEC-10 登记）、`doc/2026-12-18/前端开发文档.md` v1.8 | 见 §8 |
| 证据 | `target/sec9-targeted-test.log`、`sec9-full-test.log`、`sec9-package.log`、`sec9-app.log`、`sec9-http/T-SEC9-01..05*` | 本地产物不入库 |

不改：前端、`pom.xml`、`sql/*`、`UserServiceImpl`、`ErrorCode`、其他 Controller/Service、`application-prod/test.yml`。

---

## 2. 构建与自动化测试

| 项 | 命令（口令仅进程环境变量注入，不落盘） | 结果 |
| --- | --- | --- |
| 定向测试 | `CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='UserVoRateLimitManagerTest,UserControllerSecurityTest' > target/sec9-targeted-test.log 2>&1` | **10/10 PASS**（新增 4 + 既有 6），BUILD SUCCESS |
| 全量测试 | `CASP_DB_PASSWORD=<本机> ./mvnw.cmd test > target/sec9-full-test.log 2>&1` | **142 run / 0 Fail / 0 Err / 1 Skipped**（既有 `CosManagerTest`），BUILD SUCCESS；较基线 138 +4 |
| 打包 | `./mvnw.cmd package -DskipTests > target/sec9-package.log 2>&1` | BUILD SUCCESS；`target/springboot-init-0.0.1-SNAPSHOT.jar` **134,071,963 B**，SHA256 `e1b2b888c229b4e5785c32ab19a7ecc50fb00a9c2791526beeb71f807d6e5c75` |

新增单测覆盖（`@SpringBootTest` + 唯一 userId/IP + `finally` 精确 DEL 键）：

1. `testAccountLimitAtThreshold`：同账号 60 次通过；第 61 次抛 `BusinessException`（code=40300、message「请求过于频繁，请稍后再试」）；账号键存在且 TTL>0。
2. `testIpLimitAtThresholdAcrossAccounts`：同 IP 120 个不同账号各 1 次通过；第 121 个账号 40300；IP 键 TTL>0。
3. `testDimensionsIsolated`：账号 A 60 次后第 61 次 40300；账号 A 换 IP 仍 40300（账号维度独立）；账号 B + 新 IP 通过（互不影响）。
4. `testWindowTtlSetOnFirstRequest`：首次请求后账号键/IP 键计数均为 1，`0 < TTL ≤ 60`。

---

## 3. 取证环境与夹具

- 分支/基线：`feature/p0-baseline` HEAD `ca08c20`，轮前工作区 clean；JDK `C:\Users\joel\.jdks\corretto-1.8.0_514`；MySQL 3306、Redis 6379 存活（Redis `save ""`、DB2/DB1=0）；8101 空闲。
- 轮前 DB：`user=4 / activity=2 / activity_category=5 / activity_sign_up=0 / activity_check_in=0 / student_credit_record=0 / activity_feedback=0 / notification(未删除)=426 / operation_log=1077`。
- HTTP 临时夹具（前后缀 `sec9` + 时间戳）：
  - 账号 1：`sec91797993403`（id=4365），用于账号维度 60 次 + 第 61 次；
  - 账号 2：`sec9b1797993403`（id=4366），用于账号维度隔离 + 不存在目标 40400；
  - 临时口令与 `loginToken` 仅存在于取证 shell 进程变量，不写入任何文件/日志/证据。
- 取证设备：`application.yml` dev profile 默认端口 8101、context-path `/api`；启动仅用 `CASP_DB_PASSWORD` 环境变量注入本机口令。

---

## 4. T-SEC9 HTTP 取证结果（dev jar，8101）

| 编号 | 用例 | 结果 | 证据 |
| --- | --- | --- | --- |
| T-SEC9-01 | 同账号（id=4365）连续 60 次 `GET /api/user/get/vo?id=4365` 携带 token | 60 次全部 `code=0`（非 0 计 0） | `target/sec9-http/T-SEC9-01-ratelimit-60-61.txt` |
| T-SEC9-02 | 第 61 次同请求 | `code=40300`、`message=请求过于频繁，请稍后再试`、HTTP 200 | `target/sec9-http/T-SEC9-02-61st-response.json` |
| T-SEC9-03 | 边界：匿名、`id=0`、第二账号隔离、目标不存在 | 匿名 `40100`；`id=0`（带 token）`40000`；第二账号（id=4366）查本人 `code=0`（账号 A 超限不影响账号 B）；查不存在的 `id=999999999` `40400`（IP 维度 61 < 120 放行） | `target/sec9-http/T-SEC9-03-boundaries.txt` |

- 启动日志：`Tomcat started on port(s): 8101 (http) with context path '/api'`、`Started MainApplication in 6.908 seconds`（`target/sec9-app.log`）。
- 证据与日志复扫：`Sec9Tmp` 计数 0、`loginToken` 计数 0（证据目录与 `target/sec9-app.log`），未落明文口令/token/手机号；第 61 次响应体仅含 `code/data/message`。

---

## 5. 独立验算

- 配置：`grep -n "user-vo\|rate-limit" src/main/resources/application.yml` → 124/125 行及子项，值 `window-seconds:60`、`account-max:60`、`ip-max:120`。
- 顺序与语义：`UserController.getUserVOById` 源码核对——`id<=0`（40000）→ `getLoginUser`（40100）→ `checkAndAcquire`（40300）→ `getById`（40400）→ `getUserVO(user, loginUser)` 视角裁剪；超限不发生查库。
- 单测边界：单测 4/4 直接断言 60 通过/第 61 抛 40300，IP 120/121，账号/IP 维度隔离，TTL 窗口；`UserControllerSecurityTest` 6/6 未改仍通过，证明 SEC-01 视角裁剪无回归。
- HTTP 次数核对：60 次 `code=0` 计数 = 60；第 61 次 `code=40300`；第二账号 2 次请求（隔离 `0` + 不存在 `40400`）均在 IP 阈值 120 内。

---

## 6. 一致性与 SQL 对账

| 表/指标 | 轮前 | 轮后（清理后） | 说明 |
| --- | --- | --- | --- |
| `user`（未删除） | 4 | **4** | 临时用户 4365/4366 已逻辑删除，`sec9%` 未删除残留 0 |
| `activity` | 2 | **2** | 无变化 |
| `activity_category` | 5 | **5** | 无变化 |
| `activity_sign_up` / `activity_check_in` / `student_credit_record` / `activity_feedback` | 0 | **0** | 无业务写入 |
| `notification`（未删除） | 426 | **426** | 全量测试新增区间 id 3504～3649（146 物理行/120 未删除）已逻辑删除；临时用户通知 0 |
| `operation_log` | 1077 | **1090** | 只增 +13（全量测试 +9、HTTP 注册/登录 2+2；无物理删除） |
| Redis DB2 / DB1 | 0 / 0 | **0 / 0** | 本轮 token/限流/会话索引键已精确 DEL |
| 8101 LISTENING | 0 | **0** | jar 已停止，仅 TIME_WAIT 残留连接 |

---

## 7. 数据清理记录

- 全量测试通知：`id BETWEEN 3504 AND 3649 AND createTime >= '2026-12-23 10:30:00'`，清理前 146 物理行/120 未删除 → `UPDATE notification SET deleteTime=NOW()` 影响 120 → 未删除总数回 426（`target/sec9-http/T-SEC9-04-notification-cleanup.txt`）。
- HTTP 临时用户：id 4365/4366（`sec91797993403`/`sec9b1797993403`），通知 0 → 逻辑删除 2 行 → `sec9%` 未删除残留 0（`target/sec9-http/T-SEC9-05-cleanup.txt`）。
- Redis：删除本轮 `casp:ratelimit:user-vo:*`（账号/userId + IP 键）、`casp:auth:token:*`（2 个临时 token）、`casp:wx:sess:idx:*`（2 个临时用户会话索引）→ DB2=0、DB1=0。
- 停 jar：`StopCommand` 终止后台启动命令；`netstat` 确认 8101 无 LISTENING；MySQL/Redis 存活；临时文件 `target/sec9-http/tmp-accounts.txt` 已删除；工作区无 `record.md` 等杂项。

---

## 8. 合规检索与文档回写

- 凭据复扫：`grep -rn "Sec9Tmp\|loginToken\|X-Login-Token:" target/sec9-http/` → 0 命中；`grep -c "Sec9Tmp" target/sec9-app.log` → 0；`grep -c "loginToken" target/sec9-app.log` → 0；未写入任何口令/token/手机号明文。
- 回写：`当前项目漏洞或缺陷.md` v1.11（SEC-09 移入已修复；§2 新增 SEC-10 手机号落库加密迁移 DDL 专项；统计保持 23〔低 10〕；§6 更新下一步）、根 `plan.md` v3.9.12（表头/当前阶段/关联文档/§2.2/§2.3/§2.4/§7/§10/§11/§12）、`doc/2026-12-18/前端开发文档.md` v1.8（§13 补 SEC-09 条目，前端零改动）。
- 未 commit（工作区保留本轮源码/测试/文档改动，等待用户指令）。

---

## 9. 手机号落库加密评估（D-5）与偏差/风险边界

**评估结论（不改库）**：

- 现状：[User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java#L91-L94) `userPhone` 对应 `user.userPhone varchar(20)`（[create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L80)）。
- 不可行性：11 位手机号经 AES-GCM（12B IV + ≥16B tag + ~11B 密文 ≈ 39B，Base64 后 ≥52 字符，再加算法/版本前缀更长）或 SM4 等可逆加密后均超出 20 字符；零 DDL 约束下无法扩列/改类型，也无法在不改全链路的情况下切到密文落库。
- 后续专项（**SEC-10，低**）：需单独 DDL 评审——`user.userPhone` 扩列（如 `varchar(128)`）或拆密文列；密钥由环境变量/KMS 注入并纳入发布检查单；存量手机号回填加密与回滚脚本；`getUserVO`/登录/绑定/校验等回显与查询口径同步改造；`operation_log`/导出等可能持有手机号的位置一并评审。
- 本轮处置：SEC-09 关闭（`/user/get/vo` 频控已落地 + 落库加密评估完成）；SEC-10 登记于漏洞清单 §2，统计保持 23（高 0 / 中 3 / 低 10 / 发布前置 10）。

**边界与未覆盖**：

- `NetUtils.getIpAddress` 优先 `x-forwarded-for`（既有审计口径），攻击者可轮换 XFF 绕过 IP 维度，但同账号 60 次/分钟仍生效；如后续需抗伪造，另行评审可信代理链解析。
- 固定窗口在窗口边界存在突刺可能（60 次/分钟为低优先级加固默认值），阈值与窗口已配置化。
- 未重放：多实例并发下 Redis 计数为共享单点（与既有 token/限流一致）；未做真实生产部署；`/user/list/page/vo`（仅管理员）保持不加频控。
- 执行中检测到工作区出现空文件 `record.md`（非本轮代码/命令产出，疑为环境旁路残留），已清理；未纳入交付。

---

## 10. 对下一阶段交接

- 下一代码项：**SEC-10**（低，手机号落库加密/脱敏迁移 —— 需单独 DDL 评审，不得在共享/生产库直接执行 DDL）。
- 发布前置 FUNC-01～10 / EXT 项维持不变，仍按 `plan.md` 与 `F6-release-checklist.md` 推进。
- 本轮源码/测试/文档改动保留工作区，未 commit。

---

## 11. 证据产物索引

| 证据 | 路径 |
| --- | --- |
| 定向测试日志 | `target/sec9-targeted-test.log` |
| 全量测试日志 | `target/sec9-full-test.log` |
| 打包日志 / jar | `target/sec9-package.log`、`target/springboot-init-0.0.1-SNAPSHOT.jar`（134,071,963 B / SHA256 `e1b2b888…6e5c75`） |
| 启动日志 | `target/sec9-app.log` |
| 频控 60→61 取证 | `target/sec9-http/T-SEC9-01-ratelimit-60-61.txt` |
| 第 61 次响应体 | `target/sec9-http/T-SEC9-02-61st-response.json` |
| 边界取证 | `target/sec9-http/T-SEC9-03-boundaries.txt` |
| 通知清理对账 | `target/sec9-http/T-SEC9-04-notification-cleanup.txt` |
| 临时用户/Redis/端口清理对账 | `target/sec9-http/T-SEC9-05-cleanup.txt` |
