# BUS-04 定时任务分布式锁与唯一键受控运维方案 · 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | BUS-04 中优先级部署/一致性缺陷修复（总纲 v3.9.17 → **v3.9.18**；漏洞清单 v1.15 → v1.16） |
| 主题前缀 | `BUS-04-multinstance-10-43-31`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 10-43-31 |
| 分支基线 | `feature/p0-baseline` HEAD `547934d`；SEC-10/BUS-01/02/03 未提交改动保持原样；本轮未 commit |
| 关联 | [plan](./BUS-04-multinstance-10-43-31-plan.md) · [task](./BUS-04-multinstance-10-43-31-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) |

---

## 0. 结论速览（门禁对照）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-BUS4-1** 代码收敛 | ✅ 达成。新增 `cache/ScheduledJobLockManager`（`casp:job:lock:{jobName}`，`SET NX EX` + Lua 比对持有者 token 释放，Redis 异常/被占用跳过本轮 fail-safe）；`ActivityStatusJob`（`activity-status`，TTL 120s）与 `SignUpAbsentJob`（`signup-absent`，TTL 280s）入口统一 `runWithLock`，原扫描体下沉 `doXxx`；业务 CAS 幂等不变；无新依赖、不改 pom/yml/cron | [ScheduledJobLockManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/ScheduledJobLockManager.java)、[ActivityStatusJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/ActivityStatusJob.java)、[SignUpAbsentJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/SignUpAbsentJob.java) |
| **G-BUS4-2** 锁测试 | ✅ 达成。`ScheduledJobLockManagerTest` 5/5：互斥/错 token 不释放/TTL>0/正确释放；锁被占跳过与释放后执行；6 线程并发仅 1 执行；两 Job 执行后锁键释放；Redis 异常 fail-safe 跳过；定向 **14/14**（锁 5 + `ActivityCheckInServiceTest` 9，含 n6 直调 `scanAndMarkAbsent` 穿锁） | `target/bus04-targeted-test.log` |
| **G-BUS4-3** 运维与部署文档 | ✅ 达成。新增 [sql/bus04_unique_key_cleanup.sql](file:///d:/Code/campus-activity-service-platform/sql/bus04_unique_key_cleanup.sql)（只读预览重复活跃/历史组 + 逐行错秒单条 UPDATE 建议 + 复核查询；头部备份/禁批量/禁物理删除/禁 DDL 警示，**未执行**）；[README.md](file:///d:/Code/campus-activity-service-platform/README.md#L55-L69) 新增「多实例部署与定时任务（BUS-04）」章节 | 文件内容 / `git diff` |
| **G-BUS4-4** 回归与打包 | ✅ 达成。全量 `Tests run: 171, Failures: 0, Errors: 0, Skipped: 1`（170 执行 + 既有 `CosManagerTest` 1 skip）；`package -DskipTests` BUILD SUCCESS；jar 134,087,481 B / SHA256 `9dbe829f…cbccd`；dev jar 冷启动 `Started MainApplication in 5.843 seconds`，日志 ERROR 0；api-docs 65 键、`/activityCategory/list` `code=0`、Redis 无 `casp:job:lock:*` 残留 | `target/bus04-full-test.log`、`target/bus04-package.log`、`target/bus04-app.log`、`target/bus04-http/T-BUS04-01-smoke.txt` |
| **G-BUS4-5** 清洁与回写 | ✅ 达成。测试新增活跃通知 155 行逻辑删除（583→428）；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=428`，`operation_log` 139→148 只增；Redis DB2=0（无锁键/会话键残留）；8101 无 LISTENING（仅 TIME_WAIT）；MySQL 3306 / Redis 6379 存活；证据/日志无口令/token；漏洞清单 v1.16（BUS-04 关闭、未关闭 19→18、中 0、§4 无未关闭业务缺陷）、根 plan v3.9.18、README；未 commit | `target/bus04-http/T-BUS04-02-cleanup.txt`、`netstat`、凭据复扫 |

---

## 1. 交付物清单

### 1.1 新增文件（本轮 3 个）

| 文件 | 说明 |
| --- | --- |
| [ScheduledJobLockManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/ScheduledJobLockManager.java) | Redis 分布式任务锁：`lockKey`/`tryLock`（UUID token + `setIfAbsent` TTL）/`unlock`（`DefaultRedisScript<Long>` Lua GET 比对再 DEL，异常 warn 由 TTL 兜底）/`runWithLock`（异常或被占跳过，`finally` 释放）；中文 Javadoc |
| [ScheduledJobLockManagerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/cache/ScheduledJobLockManagerTest.java) | `@SpringBootTest` 真实 Redis 集成测试 5 用例：`lockIsExclusiveAndReleasedByOwner`、`runWithLockSkipsWhenHeldAndReleasesAfterRun`、`concurrentRunWithLockOnlyOneExecutes`、`jobsRunUnderLockAndRelease`、`redisFailureIsFailSafe`（Mockito + `ReflectionTestUtils`）；唯一 jobName 并在 finally 清 key |
| [bus04_unique_key_cleanup.sql](file:///d:/Code/campus-activity-service-platform/sql/bus04_unique_key_cleanup.sql) | 受控运维模板（未执行）：强制警示 + Step1/2 只读预览 + Step3 逐行错秒单条 UPDATE 建议生成 + Step4 复核查询 + 重报规则 |

### 1.2 修改文件（本轮 3 个）

| 文件 | 改动要点 |
| --- | --- |
| [ActivityStatusJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/ActivityStatusJob.java) | 新增 `LOCK_NAME="activity-status"`、`LOCK_TTL_SECONDS=120L`、注入 `ScheduledJobLockManager`；`scanAndTransfer()` 走 `runWithLock(LOCK_NAME, LOCK_TTL_SECONDS, this::doScanAndTransfer)`；原扫描体移入私有 `doScanAndTransfer()` 逻辑不变；类 Javadoc 更新 |
| [SignUpAbsentJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/SignUpAbsentJob.java) | `LOCK_NAME="signup-absent"`、`LOCK_TTL_SECONDS=280L`；`scanAndMarkAbsent()` 走 `runWithLock(..., this::doScanAndMarkAbsent)`；原扫描体移入 `doScanAndMarkAbsent()`；类 Javadoc 更新 |
| [README.md](file:///d:/Code/campus-activity-service-platform/README.md#L55-L69) | 新增「多实例部署与定时任务（BUS-04）」：默认单实例；多实例 Redis 锁键/TTL/fail-safe 要求；会话/限流/微信缓存均 Redis 无本地态；唯一键运维规则（走接口重报、受控脚本、禁批量/DDL/物理删除、备份前置、DDL 优化另评审） |

### 1.3 文档产物

- 本三件套：[plan](./BUS-04-multinstance-10-43-31-plan.md) · [task](./BUS-04-multinstance-10-43-31-task.md) · [build](./BUS-04-multinstance-10-43-31-build.md)。
- 回写：根 `plan.md` v3.9.18；`当前项目漏洞或缺陷.md` v1.16；README BUS-04 章节（本轮不涉及前端，不改前端开发文档/F6 检查单）。

---

## 2. 构建与自动化测试

### 2.1 定向测试（`target/bus04-targeted-test.log`）

| 测试类 | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- |
| `cache.ScheduledJobLockManagerTest` | 5 | 0 | 0 | 0 |
| `service.ActivityCheckInServiceTest`（含直调 `scanAndMarkAbsent` 穿锁回归） | 9 | 0 | 0 | 0 |
| **合计** | **14** | **0** | **0** | **0** |

- 日志中 1 条 `ERROR ... ScheduledJobLockManager` 为 `redisFailureIsFailSafe` 用例故意触发的 fail-safe 分支日志（预期）。

### 2.2 全量测试（`target/bus04-full-test.log`）

- 命令：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; export CASP_DB_PASSWORD='<本机 env>'; ./mvnw.cmd test`
- 汇总：`Tests run: 171, Failures: 0, Errors: 0, Skipped: 1` → `BUILD SUCCESS`（170 执行 + 1 既有 skip `CosManagerTest`）；较上轮 166 新增 5 个用例。
- 写库副作用：通知新增活跃 155 行（见 §7 已逻辑删除）；`operation_log` 只增（测试 +9）。

### 2.3 打包（`target/bus04-package.log`）

- 命令：`./mvnw.cmd package -DskipTests` → `BUILD SUCCESS`。
- `target/springboot-init-0.0.1-SNAPSHOT.jar` **134,087,481 B**，SHA256 `9dbe829fecbb8129ae5d657725c48be83f1ad368aa28f302d664f667b74cbccd`。
- 未执行 `mvn clean`，历史 `target/` 证据保留。

---

## 3. 取证环境与夹具

| 项 | 实测 |
| --- | --- |
| 分支/HEAD | `feature/p0-baseline` / `547934d`；工作区含 SEC-10/BUS-01/02/03 未提交改动（未触碰） |
| 本机服务 | MySQL 8.0.46 `localhost:3306` LISTENING（PID 8492）；Redis `127.0.0.1:6379` LISTENING；8101 轮前空闲 / 轮后仅 TIME_WAIT |
| 轮前/轮后基线 | `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；`operation_log=139` → **148**（只增 +9）；Redis DB2 0→0 |
| 启动命令 | `CASP_DB_PASSWORD=<本机 env> java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（dev profile）；日志 `target/bus04-app.log`（`Tomcat started on port(s): 8101`、`Started MainApplication in 5.843 seconds`、ERROR 0 条） |
| 夹具 | 本轮无需业务夹具；锁测试使用唯一 `bus04-*` jobName 并在 finally 清理；无临时用户/活动/报名写入 |

---

## 4. T-BUS04 取证结果

| 用例 | 结果 | 关键输出/证据 |
| --- | --- | --- |
| **T-BUS04-01** dev jar 冷启动只读冒烟 | ✅ PASS | `T-BUS04-01-smoke.txt`：`GET /api/v2/api-docs` 65 键；`GET /api/activityCategory/list` `{"code":0,"message":"ok"}`；Redis `KEYS casp:job:lock:*` 为空、DB2 `DBSIZE=0`；断言 `apiDocs65=true / categoryOk=true / noJobLockResidual=true / redisDb2Empty=true`；应用日志无 ERROR/调度异常 |
| **T-BUS04-02** 清理与基线对账 | ✅ PASS | `T-BUS04-02-cleanup.txt`：测试新增活跃通知 155 行逻辑删除（583→428）；DB 基线 `4/2/5/0/0/0/0/428/148`；`bus04` 残留 `0/0`；Redis 锁键空、DB2=0；8101 无 LISTENING；MySQL/Redis 存活 |
| 锁集成（`ScheduledJobLockManagerTest`） | ✅ PASS | 5/5：互斥/错 token 不释放/TTL>0/正确释放；锁被占跳过、释放后执行且 key 清空；6 线程并发恰 1 执行；两 Job 执行后锁键释放；Redis 异常 fail-safe 跳过不抛 |
| 业务穿锁回归（`ActivityCheckInServiceTest`） | ✅ PASS | 9/9，其中 n6 直接调用 `signUpAbsentJob.scanAndMarkAbsent()`（经 `runWithLock`）正常执行并幂等 |

---

## 5. 独立验算

- 锁互斥由**真实 Redis + 6 线程同起竞争**验证（`CountDownLatch` 同步起跑、action 内 sleep 300ms 持锁），非仅 mock；`hasKey`/`getExpire` 直接查 Redis 证明锁键与 TTL 实际生效、结束后释放。
- 释放安全性由「错 token 调用 `unlock` 后 `hasKey` 仍为 true」独立验证 Lua 比对逻辑；fail-safe 由 Mockito 抛 `RedisConnectionFailureException` 验证 action 执行数 = 0 且不抛。
- Job 接入由 `ActivityCheckInServiceTest.n6` 真实调用 `scanAndMarkAbsent()` 穿锁执行 + `jobsRunUnderLockAndRelease` 验证执行后无锁键残留双证。
- 清理以 SQL 前后计数与基线复核为准（`583→428`、基线 `4/2/5/0/0/0/0/428/148`、残留 `0/0`、Redis DB2=0）。

---

## 6. 一致性与 SQL 对账

| 项 | 轮前 | 轮后 | 结论 |
| --- | --- | --- | --- |
| user（活跃） / activity / category | 4 / 2 / 5 | 4 / 2 / 5 | 回基线 |
| signup / checkin / credit / feedback（活跃） | 0 / 0 / 0 / 0 | 0 / 0 / 0 / 0 | 回基线 |
| notification（活跃） | 428 | 428 | 回基线（本轮 155 行逻辑删除） |
| operation_log | 139 | 148 | 只增 +9 |
| Redis DB2 / `casp:job:lock:*` | 0 / 空 | 0 / 空 | 通过 |
| 8101 | 空闲 | 无 LISTENING（仅 TIME_WAIT） | 通过 |
| MySQL 3306 / Redis 6379 | 存活 | 存活 | 通过 |

---

## 7. 数据清理记录

- 零 DDL、零物理 `DELETE/TRUNCATE`、未执行 `sql/create_table.sql`、**未执行** `sql/bus04_unique_key_cleanup.sql`（仅交付模板）。
- 无业务夹具写入（无临时用户/活动/报名/签到/评价）；锁测试键在 `finally` 清理，Redis `casp:job:lock:*` 残留 0、DB2=0。
- 测试副作用：定向 + 全量新增活跃通知 155 行（`notification` 583 → 428）→ `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND createTime >= '2026-12-24 00:00:00'`（影响 155 行），活跃回 428。
- 自建 jar（PID 31832）已停止，8101 无 LISTENING；无临时脚本残留（本轮取证用内联 Python，未落仓库外脚本文件）。

---

## 8. 合规检索

- 证据/日志复扫：`grep -a -r -E "password|loginToken|CASP_DB_PASSWORD" target/bus04-http target/bus04-app.log target/bus04-targeted-test.log` → **0 命中**。
- 代码范围：新增 `ScheduledJobLockManager`、`ScheduledJobLockManagerTest`、`sql/bus04_unique_key_cleanup.sql`；修改 `ActivityStatusJob`、`SignUpAbsentJob`、`README.md`（另有根 plan/漏洞清单回写）；未改 `pom.xml`、`application*.yml`、`ErrorCode`、业务 DTO/接口/Service 条件更新、前端、`sql/create_table.sql`、`agent.md`；SEC-10/BUS-01/02/03 未提交改动保持原样。
- 未做 `git commit`。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处理/行为 | 回归与边界 |
| --- | --- | --- | --- | --- |
| **DV-BUS4-01** | BUS-04 无 HTTP 接口/返回变化，未构造业务 HTTP 用例，仅做 dev jar 冷启动只读冒烟（api-docs/分类列表/Redis 锁键检查） | 改动为调度协调与运维模板，HTTP 层无可观测行为差异 | 以真实 Redis 集成测试（6 线程互斥、Job 穿锁、fail-safe）+ 全量 171 用例 + 冷启动冒烟共同承担证明 | 边界：未在 HTTP 层模拟多实例进程并发；锁互斥由同 JVM 多线程对同一 Redis 锁键的竞争等价验证 |
| **DV-BUS4-02** | 全量测试向活跃共享库新增通知 155 行 | 既有测试副作用（ENG-01），通知相关用例正常写入 | 收尾按 `createTime >= 2026-12-24` 逻辑删除 155 行回 428；未改测试规避（属 ENG-01） | 清理后活跃计数回基线；ENG-01 仍开放 |

**风险边界**：
- 锁采用固定 TTL（`activity-status` 120s、`signup-absent` 280s）不自动续期：若 200 条批量扫描极端超时超过 TTL，锁可能提前过期导致多实例并行扫描；业务侧条件 UPDATE/CAS 幂等仍是最终一致性兜底，后续超大数据量可评估续期或调度中心。
- Redis 不可用时两个定时任务会 fail-safe 跳过本轮并记录 error 日志（优先不重复执行），需部署 Redis 高可用与日志告警；活动「进行中」判定本身有状态/时间窗 OR 兜底，短时任务暂停不阻断签到等主流程。
- `sql/bus04_unique_key_cleanup.sql` 仅为受控模板且未执行；唯一键定义本身的 DDL 优化（生成列/条件唯一索引）未实施，仍属后续 DDL 评审专项。
- 多实例下除定时任务外无其他本地内存态（token/限流/频控/微信会话均 Redis）；如后续新增本地缓存需重新评估。

---

## 10. 对下一阶段交接

1. **BUS-04 已关闭**：两个定时 Job 通过 Redis 分布式锁（`casp:job:lock:{activity-status|signup-absent}`，SET NX EX + Lua 比对 token 释放）实现多实例互斥，Redis 异常 fail-safe 跳过；业务 CAS 幂等不变；无接口/错误码/配置/依赖/前端变化。
2. 漏洞清单 §4 业务缺陷已清零（§1.2 BUS 全部关闭）；剩余未关闭 18 项均为工程质量/发布前置（ENG-01～08、FUNC 发布前置等；高 0/中 0/低 8/发布前置 10）。
3. 上线/多实例部署按 README「多实例部署与定时任务（BUS-04）」执行：默认单实例；多实例须保证 Redis 可用并监控锁/任务日志；唯一键清理只用 `sql/bus04_unique_key_cleanup.sql` 受控模板（备份前置、逐行错秒、禁批量/DDL/物理删除），取消重报走接口。
4. 后续可选增强：唯一键 DDL 专项（条件唯一索引/生成列）另走评审；超大任务量时评估锁续期/调度中心；ENG-01 测试通知清理仍持续存在。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 定向测试日志 | `target/bus04-targeted-test.log`（14/14） |
| 全量测试日志 | `target/bus04-full-test.log`（171 = 170 + 1 skip） |
| 打包日志 | `target/bus04-package.log`（jar 134,087,481 B / SHA256 `9dbe829f…cbccd`） |
| 应用日志 | `target/bus04-app.log`（Started MainApplication in 5.843 s，ERROR 0） |
| HTTP 取证 | `target/bus04-http/T-BUS04-01-smoke.txt`、`T-BUS04-02-cleanup.txt` |
| 交付脚本/文档 | `sql/bus04_unique_key_cleanup.sql`（未执行）、`README.md` BUS-04 章节 |
| 历史对照 | `plan.md` §7 TD-19/TD-20、`agent.md` §（条件更新多实例幂等）、`当前项目漏洞或缺陷.md` 原 §4 BUS-04 |
| 文档 | 本三件套 + 根 `plan.md` v3.9.18 + `当前项目漏洞或缺陷.md` v1.16 + `README.md` |
