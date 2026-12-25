# BUS-04 定时任务分布式锁与唯一键受控运维方案 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | BUS-04 中优先级部署/一致性缺陷修复（v3.9.17 → v3.9.18） |
| 主题前缀 | `BUS-04-multinstance-10-43-31`（与 plan/build 共用） |
| 时间 | 2026-12-24 |
| 依据 | [BUS-04 plan](./BUS-04-multinstance-10-43-31-plan.md)（用户当轮明确指令修复 BUS-04，D-0～D-5 默认口径） |
| 出口 | G-BUS4-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除/不执行运维脚本；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除/不执行 `create_table.sql`/不执行运维脚本/不 `mvn clean`/不 commit；Redis 锁键测试唯一 jobName + finally 清理，DB 基线保持 `4/2/5/0/0/0/0/428`，`operation_log` 只增；测试新增通知按 `createTime >= 2026-12-24` 逻辑删除回 428。D-1 新增 `cache/ScheduledJobLockManager`（`casp:job:lock:{jobName}`，SET NX EX + Lua 比对 token 释放；`runWithLock` 获取失败/Redis 异常时 log 并跳过 fail-safe）；`ActivityStatusJob`（`activity-status`，TTL 120s）与 `SignUpAbsentJob`（`signup-absent`，TTL 280s）原扫描体下沉 `doXxx`，入口统一 `runWithLock`；CAS 幂等不变；不引入 ShedLock/Redisson、不改 pom/yml/cron。D-2 新增 `sql/bus04_unique_key_cleanup.sql`（仅交付不执行：只读预览重复活跃/历史组 + 逐行错秒单条 UPDATE 建议 + 复核查询，头部备份/禁批量/禁物理删除/禁 DDL 警示）；README 新增「多实例部署与定时任务（BUS-04）」章节（默认单实例、多实例 Redis 锁与 fail-safe、唯一键运维规则）。D-3 新增 `cache/ScheduledJobLockManagerTest`（排斥/错 token/TTL、锁被占跳过与释放、6 线程仅 1 执行、两 Job 执行后锁释放、Redis 异常 fail-safe）。D-4 定向/全量/打包 + dev jar 冷启动只读冒烟 + api-docs 65 键 + 无 `casp:job:lock:*` 残留；无 HTTP 行为变更边界在 build §9 声明。D-5 漏洞清单 v1.16（BUS-04 关闭、未关闭 19→18、中 0、§4 标注无未关闭业务缺陷、§5 TD-19/TD-20 状态更新）、根 plan v3.9.18（含 TD 表/风险表/看板/§12）；不改前端/前端文档/`ErrorCode`/DTO/`pom.xml`/`application*.yml`/`sql/create_table.sql`/`agent.md`；不 commit。

---

## 0. 实施顺序

```
T1 ScheduledJobLockManager（Redis SET NX EX + Lua 释放 + fail-safe）
T2 ActivityStatusJob / SignUpAbsentJob 接入 runWithLock
T3 ActivityStatusJob / SignUpAbsentJob 等
 → T4 新增 ScheduledJobLockManagerTest（含 fail-safe Mockito）
 → T5 新增 sql/bus04_unique_key_cleanup.sql + README 部署章节
 → T6 定向测试 → 全量测试 → 打包
 → T7 dev jar 冷启动只读冒烟 + 无锁键残留 + 清理
 → T8 写 build / 勾选 task / 回写根 plan、漏洞清单 / 汇报
```

---

## 1. 任务清单（可勾选）

### T1 分布式任务锁（D-1）

- [x] 新增 `src/main/java/com/yupi/springbootinit/cache/ScheduledJobLockManager.java`：`LOCK_KEY_PREFIX="casp:job:lock:"`；`public static String lockKey(String jobName)`；`tryLock(jobName, ttlSeconds)` 用 UUID token + `setIfAbsent(key, token, ttl, SECONDS)`；`unlock(jobName, token)` 用 `DefaultRedisScript<Long>` Lua（GET 比对 token 再 DEL），异常 warn 由 TTL 兜底；`runWithLock(jobName, ttlSeconds, Runnable action)`：`tryLock` 异常 → `log.error` 并 return；null → `log.info` 跳过；成功 → try action finally unlock；中文 Javadoc

### T2 Job 接入（D-1）

- [x] `src/main/java/com/yupi/springbootinit/job/ActivityStatusJob.java`：新增 `LOCK_NAME="activity-status"`、`LOCK_TTL_SECONDS=120L`、注入 `ScheduledJobLockManager`；`scanAndTransfer()` 改为 `scheduledJobLockManager.runWithLock(LOCK_NAME, LOCK_TTL_SECONDS, this::doScanAndTransfer)`；原扫描逻辑移入私有 `doScanAndTransfer()`；类 Javadoc 更新为「单实例默认 + 多实例 Redis 分布式锁」
- [x] `src/main/java/com/yupi/springbootinit/job/SignUpAbsentJob.java`：`LOCK_NAME="signup-absent"`、`LOCK_TTL_SECONDS=280L`；`scanAndMarkAbsent()` 改为 `runWithLock(..., this::doScanAndMarkAbsent)`；原逻辑下沉；类 Javadoc 同步
- [x] 不改 `@Scheduled` cron 属性、不改 Service/Mapper 条件更新

### T3 自动化测试（D-3）

- [x] 新增 `src/test/java/com/yupi/springbootinit/cache/ScheduledJobLockManagerTest.java`（`@SpringBootTest`，真实 Redis + 唯一 jobName 清理）：
  - [x] `lockIsExclusiveAndReleasedByOwner`：首个 `tryLock` 非 null、二次 null、TTL>0、错 token 不释放、正确 token 释放（`hasKey=false`）
  - [x] `runWithLockSkipsWhenHeldAndReleasesAfterRun`：锁被占时不执行 action；释放后执行 1 次且 key 不存在
  - [x] `concurrentRunWithLockOnlyOneExecutes`：6 线程同起（action 内 sleep 持锁），仅 1 次执行
  - [x] `jobsRunUnderLockAndRelease`：`activityStatusJob.scanAndTransfer()`、`signUpAbsentJob.scanAndMarkAbsent()` 正常执行且锁键不存在
  - [x] `redisFailureIsFailSafe`：Mockito mock `StringRedisTemplate` 令 `setIfAbsent` 抛 `RedisConnectionFailureException` + `ReflectionTestUtils` 注入 → `runWithLock` 不执行 action 且不抛异常
- [x] 既有 `ActivityCheckInServiceTest`（含 `scanAndMarkAbsent` 直调）等全量回归

### T4 运维脚本与部署文档（D-2）

- [x] 新增 `sql/bus04_unique_key_cleanup.sql`：头部警示（仅受控运维、先 mysqldump 备份、禁 DDL/物理 DELETE/TRUNCATE、禁批量统一 `deleteTime`、禁止整文件执行）；Step1 重复活跃组只读预览；Step2 重复历史组只读预览 + 生成逐行错秒单条 `UPDATE ... INTERVAL 1 SECOND WHERE id=<id>;` 建议；Step3 执行后复核查询；重报走接口说明；**不执行**
- [x] `README.md` 新增「多实例部署与定时任务（BUS-04）」章节：默认单实例；多实例 Redis 锁（键名/TTL/Lua 释放/fail-safe）；会话限流均为 Redis 无本地态；唯一键维护规则与受控脚本路径

### T5 定向/全量测试与打包

- [x] 定向：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; CASP_DB_PASSWORD=<本机 env> ./mvnw.cmd test -Dtest='ScheduledJobLockManagerTest,ActivityCheckInServiceTest' > target/bus04-targeted-test.log 2>&1`，全绿
- [x] 全量：`./mvnw.cmd test > target/bus04-full-test.log 2>&1`，记录 `Tests run/Failures/Errors/Skipped`，0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）
- [x] 打包：`./mvnw.cmd package -DskipTests > target/bus04-package.log 2>&1`，记录 jar 字节/SHA256

### T6 dev jar 冷启动只读冒烟与清理（D-4）

- [x] `CASP_DB_PASSWORD=<本机 env>` 后台启 dev jar（8101，`target/bus04-app.log`），等待 `Started MainApplication`；记录启动耗时、日志无 ERROR/调度异常
- [x] 只读冒烟：`GET /api/v2/api-docs` 65 键；`GET /api/activityCategory/list` `code=0`；Redis `KEYS casp:job:lock:*` 为空；证据 `target/bus04-http/`
- [x] 停 jar，`netstat` 确认 8101 无 LISTENING；MySQL 3306 / Redis 6379 存活
- [x] 清理与对账：测试新增活跃通知（如有）逻辑删除回 428；Redis 残留锁键/会话键精确清理 DB2=0；DB 基线 `4/2/5/0/0/0/0/428`、`operation_log` 只增记录、无业务残留；证据/日志无口令/token

### T7 文档回写与汇报（D-5）

- [x] 写同前缀 `BUS-04-multinstance-10-43-31-build.md`（§0–§11，含 G-BUS4 门禁、测试/冒烟证据、DV、边界声明、证据索引）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.18（表头/当前阶段/关联文档/§2.1/§2.2/§2.4/§7 TD 表与风险表/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.16：BUS-04 移入 §1 已修复、§4 标注无未关闭业务缺陷、未关闭 19→18（中 0/低 8/发布前置 10）、表头基线/§5 TD-19/TD-20 状态/§6 P2/§7 附录
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
