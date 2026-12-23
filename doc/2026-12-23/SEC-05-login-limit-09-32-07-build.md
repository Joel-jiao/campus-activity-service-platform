# SEC-05 登录失败限流/锁定（账号 + IP 维度 Redis 计数与短时锁定）· 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-05 低优先级漏洞加固（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.7 → **v3.9.8**） |
| 主题前缀 | `SEC-05-login-limit-09-32-07`（plan / task / build 共用） |
| 完成时间 | 2026-12-23 09-32-07 起 |
| 改动面 | 新增 `LoginAttemptManager` + 2 个测试类；修改 `UserServiceImpl`、`application.yml`；文档 3 处回写；前端/其他 Service/pom/sql 零改动 |
| 上游 | [SEC-05 plan](./SEC-05-login-limit-09-32-07-plan.md) · [SEC-05 task](./SEC-05-login-limit-09-32-07-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-05 |

---

## 0. 结论速览（G-SEC5 门禁对照）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-SEC5-1 | 账号维度：5 次失败锁定；锁定期间正确口令仍 `40300`；成功清账号计数；大小写/空白规范化 | **达成** | `LoginAttemptManagerTest`（4/4，含账号阈值/清计数/规范化）+ `UserLoginRateLimitTest`（2/2：5 次错误后第 6 次正确口令 40300 且换 IP 仍锁；2 次错误后成功登录且清计数） |
| G-SEC5-2 | IP 维度：同一 IP 跨账号 20 次失败锁定；锁定期间该 IP 登录被拒 `40300` | **达成** | `LoginAttemptManagerTest#testIpFailureLockAtThreshold` + `T-SEC5-03/04`（20 次 `40000` 后有效账号正确口令 `40300`） |
| G-SEC5-3 | HTTP 账号锁 / IP 锁 / 正常登录 / 失败审计 | **达成** | `target/sec5-http/` 7 文件：5/5 PASS（见 §4）；`operation_log` 只读 SQL：`/api/user/login` 失败 28 行（密码错误 25 + 锁定 3），总登录行 29（含 1 成功） |
| G-SEC5-4 | 定向 6/6；全量 0 Fail/0 Err（121=120+1 既有 skip）；package；dev jar 冷启动 | **达成** | [sec5-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/sec5-targeted-test.log)、[sec5-full-test.log](file:///d:/Code/campus-activity-service-platform/target/sec5-full-test.log)、[sec5-package.log](file:///d:/Code/campus-activity-service-platform/target/sec5-package.log)、[sec5-app.log](file:///d:/Code/campus-activity-service-platform/target/sec5-app.log)（Started 7.918s，ERROR 0） |
| G-SEC5-5 | 清洁与回写：临时用户/测试通知/Redis 限流键清理残留 0；DB 回基线；8101 释放；MySQL/Redis 存活；文档回写；未 commit | **达成** | §6/§7 对账、文档回写见 §8 |

**一句话结论**：`/user/login` 已接入账号 + IP 双维度 Redis 失败计数与短时锁定（账号 5 次/10 分钟、IP 20 次/10 分钟，锁 10 分钟），锁定在查库/验密前生效，失败尝试由既有 `@OperationLog(LOGIN)` 留痕；单测 6/6、HTTP 5/5、全量 121 全绿。

---

## 1. 交付物清单

| 文件 | 变更 |
| --- | --- |
| [LoginAttemptManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/LoginAttemptManager.java) | 新增登录失败限流组件：账号/IP 失败计数与锁定键（`casp:auth:login:{fail,lock}:{account,ip}:*`）；账号键 `trim + lowercase + left 64`；`recordFailure` 首次设窗口 TTL、达阈值设锁 TTL 并删失败键；`clearAccountFailures`；日志不打印账号/IP/口令 |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L125-L152) | `userLogin` 注入 `LoginAttemptManager`：查库前检查账号/IP 锁定 → `40300 "登录失败次数过多，请稍后再试"`；口令失败记录失败后仍抛 `40000 "用户不存在或密码错误"`；成功清除账号失败计数；封禁判定不计失败 |
| [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L111-L121) | 新增 `casp.login.{account-max-fail:5, ip-max-fail:20, fail-window-ttl:600, lock-ttl:600}` |
| [LoginAttemptManagerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/cache/LoginAttemptManagerTest.java) | 新增 4 用例（账号阈值锁定/清计数/大小写空白规范化/IP 跨 20 账号锁定），`finally` 精确清理 Redis 键 |
| [UserLoginRateLimitTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/UserLoginRateLimitTest.java) | 新增 2 用例（5 次错误→第 6 次正确口令 40300 且换 IP 仍锁；2 次错误→成功登录清账号失败计数），`finally` 逻辑删除临时用户并清理 token/限流键 |
| [SEC-05 plan](./SEC-05-login-limit-09-32-07-plan.md) / [SEC-05 task](./SEC-05-login-limit-09-32-07-task.md) / 本文件 | 三件套 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | v3.9.7 → **v3.9.8**（表头、当前阶段、关联文档、§2.2-14、§2.3、§2.4、§7、§10、§11、§12） |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) | v1.7：SEC-05 移入已修复、§2 删除、统计 27→26（低 14→13）、§6 下一项改 SEC-06、§7 附录 |
| [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | v1.4：§3.4 登录失败锁定错误说明 + §13 补 SEC-05 项 |

不改：前端源码/生成物、`pom.xml`、`sql/*`、其他 Controller/Service、`ErrorCode` 枚举、登录响应结构。

---

## 2. 构建与自动化测试

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 定向测试 | `./mvnw.cmd test -Dtest='LoginAttemptManagerTest,UserLoginRateLimitTest'` | `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`（Manager 4 + 登录流程 2），`BUILD SUCCESS` |
| 全量测试 | `./mvnw.cmd test` | `Tests run: 121, Failures: 0, Errors: 0, Skipped: 1`（Skipped 为既有 `CosManagerTest`），`BUILD SUCCESS`；基线 115 + 新增 6 = 121 |
| 打包 | `./mvnw.cmd package -DskipTests` | `BUILD SUCCESS`；jar 134,064,614 B；SHA256 `6aa1cbb0034e542ba0c07db1b729ff02f3cb40c56b030263866c4b95ec6336b7` |

未执行 `mvn clean`（保护 `target/` 证据目录）。

---

## 3. 取证环境与夹具

- dev profile，8101；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar --server.port=8101`；`Started MainApplication in 7.918 seconds`，ERROR 0（[sec5-app.log](file:///d:/Code/campus-activity-service-platform/target/sec5-app.log)）。
- 轮前基线：`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification（未删除）=426（物理 2919）/ operation_log=996`；Redis DB2=0、DB1=0；8101 空闲。
- HTTP 临时夹具：`sec5acc990195` → id 3597（被锁账号）；`sec5ok990195` → id 3598（正常登录）；20 个不存在账号 `sec5ghost990195i0..19`（仅用于触发 IP 阈值，不落库）；XFF 测试 IP：`10.253.0.1`（账号错误 5 次）、`10.253.0.11`（换 IP 验证账号锁）、`10.253.0.2`（跨 20 账号触发 IP 锁）、`10.253.0.3`（正常登录）；脚本与夹具位于 `target/sec5-tmp/`，取证后已删除；token 仅内存，成功登录响应保存前移除 `loginToken` 并调用 logout。

---

## 4. T-SEC5 HTTP 取证结果（5/5 PASS）

原始响应位于 `target/sec5-http/`（5 JSON + [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec5-http/run-summary.txt) + `T-SEC5-06-audit.txt`）。

| 用例 | 请求 | 响应 | 断言 | 证据 |
| --- | --- | --- | --- | --- |
| T-SEC5-01 | `sec5acc` 5 次错误口令（IP `10.253.0.1`） | 均 `40000` | codes = `[40000×5]` | [json](file:///d:/Code/campus-activity-service-platform/target/sec5-http/T-SEC5-01-account-fail5.json) |
| T-SEC5-02 | 第 6 次正确口令（同 IP 与换 IP `10.253.0.11`） | 均 `40300` | message 含「登录失败次数过多」，换 IP 仍锁（账号维度） | [json](file:///d:/Code/campus-activity-service-platform/target/sec5-http/T-SEC5-02-account-locked.json) |
| T-SEC5-03 | 同一 IP `10.253.0.2` 对 20 个不存在账号错误登录 | 均 `40000` | 第 20 次触发 IP 锁 | [json](file:///d:/Code/campus-activity-service-platform/target/sec5-http/T-SEC5-03-ip-fail20.json) |
| T-SEC5-04 | 同 IP `10.253.0.2` 用 `sec5ok` 正确口令登录 | `40300` | message「登录失败次数过多，请稍后再试」（IP 维度） | [json](file:///d:/Code/campus-activity-service-platform/target/sec5-http/T-SEC5-04-ip-locked.json) |
| T-SEC5-05 | `sec5ok` 从新 IP `10.253.0.3` 正确登录 | `code=0` | 返回 id=3598；保存前移除 `loginToken`；logout `code=0` | [json](file:///d:/Code/campus-activity-service-platform/target/sec5-http/T-SEC5-05-normal-login.json) |
| T-SEC5-06 | 只读 SQL 审计 | — | `requestUrl='/api/user/login' AND status=0`：28 行（密码错误 25 + 锁定 3）；总登录行 29（含成功 1） | [audit](file:///d:/Code/campus-activity-service-platform/target/sec5-http/T-SEC5-06-audit.txt) |

---

## 5. 独立验算

1. **单测直接断言 Redis 状态**：`LoginAttemptManagerTest` 通过 `StringRedisTemplate` 读取锁键 TTL、失败计数键是否删除、规范化后同一键是否命中；`UserLoginRateLimitTest` 断言第 6 次正确口令返回 `40300`、换 IP 仍拒、成功登录后账号失败计数键为 null 且未锁。
2. **HTTP 脚本断言**：Python 对 5 组用例校验 `code`、锁定 message、20 个 ghost 全 40000、正常登录 id 与 logout；不打印/不落盘 token。
3. **失败审计 SQL**：`operation_log` 中 `/api/user/login` 失败行 28（含 3 条锁定文案）证明既有 `@OperationLog(LOGIN)` 对失败/锁定尝试留痕；`operation_log` 自 996 增至 1037（+41：全量测试 +9、HTTP 注册 2 + 登录 29 + 登出 1 = 32）。
4. **隔离验证**：`KEYS casp:auth:login:*` 清理前 23 个键（ghost 20 + ipA fail + ipC lock + acc lock），清理后 0；DB2/DB1=0。

---

## 6. 一致性与 SQL 对账

| 时点 | `user`（未删除） | `notification` 物理 / 未删除 | `operation_log` | Redis DB2 / DB1 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 轮前基线 | 4 | 2919 / 426 | 996 | 0 / 0 | 入口状态 |
| 定向测试后 | 4 | 2919 / 426 | 996 | 0 / 0 | 测试用户逻辑删除、限流键精确清理 |
| 全量测试后 | 4 | 3065 / 546 | 1005 | 0 / 0 | 新增通知 id 2920–3065（146 物理 / 120 未删除）；日志 +9 只增 |
| HTTP 取证后 | 6（3597/3598） | 3065 / 546 | 1037 | 23 / 0 | +2 注册/+29 登录/+1 登出；Redis 23 个 `casp:auth:login:*` 键 |
| 清理后终态 | **4** | 3065 / **426** | 1037（只增，保留） | **0 / 0** | 临时用户 2 行逻辑删除；通知区间 120 行逻辑删除；Redis 限流键 23→0 |

其他表终态：`activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0`；`sec5%` 未删除用户 0；8101 无 LISTENING；MySQL 3306 / Redis 6379 存活。

---

## 7. 数据清理记录

| 对象 | 清理前 | 操作 | 影响行数 | 残留扫描 |
| --- | --- | --- | --- | --- |
| HTTP 临时用户 id 3597/3598（`sec5acc*`/`sec5ok*`） | 2 未删除 | `UPDATE user SET deleteTime=NOW() WHERE id IN (3597,3598) AND deleteTime IS NULL` | 2 | `userAccount LIKE 'sec5%' AND deleteTime IS NULL` = **0**；未删除用户=4 |
| 全量测试新增通知 id 2920–3065（createTime 09:39–09:45 窗口） | 未删除 120（物理 146） | `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN 2920 AND 3065 AND deleteTime IS NULL AND createTime BETWEEN '2026-12-23 09:39:00' AND '2026-12-23 09:45:00'` | 120 | 区间 `deleteTime IS NULL` = **0**；未删除通知=426 |
| Redis DB2 限流键 | 23（ghost 失败键 20 + `fail:ip:10.253.0.1` + `lock:ip:10.253.0.2` + `lock:account:sec5acc990195`） | 按 `casp:auth:login:*` 精确键 `DEL` | 23 | `login_keys_after=0`；`DBSIZE` DB2=0、DB1=0 |
| 临时脚本/夹具 | `target/sec5-tmp/run_sec5_http.py`、`fixtures.json` | DeleteFile + rmdir | 2 | `target/sec5-tmp` 不存在 |
| jar 进程 | 1（PID 18840，8101） | StopCommand | 1 | `netstat` 8101 无 LISTENING；MySQL/Redis 存活 |

物理行均保留（逻辑删除）；未执行 `DELETE/TRUNCATE`/DDL，未执行 `sql/create_table.sql`；`signup/checkin/credit/feedback` 保持 0。

---

## 8. 合规检索与文档回写

- 未改前端、`pom.xml`、`sql/*`、其他 Controller/Service、`ErrorCode`；未新增端点/依赖/数据表。
- 日志无账号/口令/IP 明文：`LoginAttemptManager` 仅记录锁定维度与 TTL；`UserServiceImpl` 保持原 `log.info` 文案；HTTP 成功响应保存前移除 `loginToken`；`target/sec5-http/` 无 token 字面值。
- 未执行 `git commit`（用户未要求；当前工作区仅 SEC-05 相关 7 项变更）。
- 文档回写：
  - 漏洞清单 v1.6→**v1.7**：SEC-05 从 §2 移入 §1 已修复，§2 删除该行；统计未关闭 **27→26**（高 0 / 中 3 / 低 **14→13** / 发布前置 10）；§6 下一代码项改 **SEC-06**；§7 附录补 SEC-05 证据。
  - 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.7→**v3.9.8**：表头、当前阶段、关联文档、§2.2-14、§2.3、§2.4 SEC-05 终态、§7 风险行、§10 看板、§11 第 16 条、§12 变更记录。
  - 《前端开发文档》v1.3→**v1.4**：§3.4 鉴权补登录失败锁定说明（`40300 "登录失败次数过多，请稍后再试"`，前端按 message 提示）；§13 补 SEC-05 条目。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处置与回归 |
| --- | --- | --- | --- |
| **DV-SEC5-01** | 首轮定向测试报 `No tests were executed`（此前一次批量写入的 SEC-05 文件未落入工作区，重新落盘后编译仅含旧类） | 工作区写入未持久化（环境异常，非代码问题） | 重新落盘 SEC-05 配置/组件/测试并核对文件存在后复跑：定向 6/6、全量 121 全绿；口径未变 |
| **DV-SEC5-02** | 首次失败审计 SQL 用 `requestUrl='/user/login'` 统计为 0，改为 `/api/user/login` 后得到 28 行失败 | `OperationLogAspect` 记录 `request.getRequestURI()` 含 context-path `/api` | 修正查询口径；证据 `T-SEC5-06-audit.txt` 记录失败 28（密码错误 25 + 锁定 3）、总登录 29 |
| — | 账号锁定可被恶意触发（连续 5 次错误锁他人账号 10 分钟） | 阈值/锁定时长策略权衡 | 阈值与锁时长可配置（`casp.login.*`），短时自动恢复；后续可叠加验证码/指数退避（本轮未做） |
| — | IP 维度依赖 `NetUtils.getIpAddress`（优先 X-Forwarded-For，可伪造） | 与审计 IP 同口径；账号维度为主防线 | 记录为边界；生产建议网关清洗 XFF 并加网关限流 |
| — | 成功登录仅清账号失败计数，保留 IP 计数 | 防攻击者用自有账号成功登录重置 IP 维度 | 设计口径 D-1/D-3；IP 阈值 20 较宽松，误伤低 |

---

## 10. 对下一阶段交接

- **已完成**：SEC-01/SEC-02/SEC-03/SEC-04/SEC-05 关闭；P0 级全部收口并已推送新公开仓库；SEC-05 本轮改动未 commit（待指令）。
- **下一代码项**：漏洞清单 §2 **SEC-06**（`/user/update/my` 手机号/学号/姓名字段校验）→ **SEC-07**（上传文件头魔数）→ **SEC-08**（默认配置口令/日志）→ **SEC-09**（手机号落库/频控）；发布前置 FUNC-01～10 另行推进。
- **环境终态**：分支 `feature/p0-baseline` HEAD `de0e5e8`（与 `origin/feature/p0-baseline` 同步）；工作区仅 SEC-05 改动（2 改 + 3 新 + 三件套）；8101 空闲；MySQL 3306 / Redis 6379 存活（Redis `save ""`、DB1/DB2=0）；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1037`（只增）。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-23/SEC-05-login-limit-09-32-07-{plan,task,build}.md` |
| 自动化日志 | `target/sec5-targeted-test.log`、`target/sec5-full-test.log`、`target/sec5-package.log` |
| 启动日志 | `target/sec5-app.log` |
| HTTP 取证 | `target/sec5-http/T-SEC5-01-account-fail5.json`、`T-SEC5-02-account-locked.json`、`T-SEC5-03-ip-fail20.json`、`T-SEC5-04-ip-locked.json`、`T-SEC5-05-normal-login.json`、`T-SEC5-06-audit.txt`、`run-summary.txt` |
| 源码/单测 | `src/main/java/com/yupi/springbootinit/cache/LoginAttemptManager.java`、`service/impl/UserServiceImpl.java`、`resources/application.yml`；`src/test/java/com/yupi/springbootinit/cache/LoginAttemptManagerTest.java`、`service/UserLoginRateLimitTest.java` |
