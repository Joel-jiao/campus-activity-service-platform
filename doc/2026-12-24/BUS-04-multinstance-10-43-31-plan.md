# BUS-04 定时任务分布式锁与唯一键受控运维方案 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **BUS-04 中优先级部署/一致性缺陷修复**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.17 → **v3.9.18**；漏洞清单 v1.15 → v1.16；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `BUS-04-multinstance-10-43-31`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 10-43-31 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `547934d`；工作区含 SEC-10/BUS-01/02/03 未提交改动（保持不动）；8101 空闲；MySQL 3306 / Redis 6379 存活；库活跃基线 `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`，`operation_log=139`；Redis DB2=0 |
| 出口门禁 | **G-BUS4-1～5**（见 §1.2） |
| 本轮交付 | **仅本 plan**。批准后写同前缀 task 并进入编码：新增 Redis 分布式任务锁（`ScheduledJobLockManager`）+ 两个定时 Job 接入 + 锁集成测试 + 受控唯一键运维脚本（`sql/bus04_unique_key_cleanup.sql`，不执行）+ README 部署策略章节 + 定向/全量测试 + 打包 + jar 冷启动冒烟 + 清理 + 漏洞清单/根 plan 回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §4 **BUS-04**（TD-19 / TD-20）· [plan.md §7 TD-19/TD-20](file:///d:/Code/campus-activity-service-platform/plan.md) · [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) |

---

## 0. 提请评审的决策点（用户当轮明确指令修复 BUS-04，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与测试数据隔离 | 本轮为协调/运维能力修复：不涉及 DDL 与任何业务表写入；仅新增 Redis 锁键（测试用唯一 jobName，结束即删）、构建产物与文档；历史 `target/` 证据不可清理 | ① 零 DDL、零物理 `DELETE/TRUNCATE`、不执行 `sql/create_table.sql`、不执行新增运维脚本（仅交付模板）、不 `mvn clean`；② Redis 锁键使用唯一 jobName 并在测试 `finally`/解锁清理，DB 无需清理、基线保持不变；③ jar 冷启动冒烟只做只读冒烟（api-docs/分类列表），如测试仍写通知按 `createTime >= 2026-12-24` 逻辑删除回 428；④ 不 commit |
| D-1 | 多实例定时任务保护方式 | 现状：`ActivityStatusJob`（每分钟）与 `SignUpAbsentJob`（每 5 分钟）仅靠 `@Scheduled` 单机触发，无锁/占位；业务侧条件 UPDATE 天然幂等，但多实例会重复扫描、重复写日志/放大通知风险（TD-19）。项目已有 Redis（`StringRedisTemplate`，`WxMiniAuthServiceImpl` 已用 `setIfAbsent` 防重放），禁止新增重量级依赖；不引入 ShedLock/Redisson | 新增 `cache/ScheduledJobLockManager`：`tryLock(jobName, ttlSeconds)` 使用 `opsForValue().setIfAbsent(key, token, ttl, SECONDS)`（key 前缀 `casp:job:lock:{jobName}`，token=UUID）；`unlock` 用 Lua 脚本「GET 比对 token 再 DEL」避免误删他人锁；`runWithLock(jobName, ttlSeconds, action)` 获取失败/Redis 异常时记录日志并**跳过本轮**（fail-safe 不重复执行），执行完 `finally` 释放。两个 Job 将原扫描体下沉为私有 `doXxx`，入口统一走 `runWithLock`：`activity-status` TTL 120s、`signup-absent` TTL 280s（覆盖预期执行时长，异常崩溃由 TTL 自动释放；锁是额外保护，业务 CAS 幂等仍是核心兜底）。不改 `pom.xml`/`application*.yml`/调度 cron（沿用既有 `casp.*-cron` 属性） |
| D-2 | TD-20 唯一键 `(activityId,userId,deleteTime)` 运维陷阱处置 | 业务取消/重报由应用层复用原行（不写 `deleteTime`，`ActivitySignUpServiceImpl` L85/L143-155），正常接口路径无冲突；风险在于运维/脚本对**重复历史行**批量设相同非空 `deleteTime` 触发唯一键冲突，或手工 INSERT 重报行（TD-20）。上线发布约束要求本轮零 DDL（无法改唯一键定义） | ① 新增**受控运维脚本** `sql/bus04_unique_key_cleanup.sql`（只作模板交付、**本轮不执行**）：Step1 只读预览重复活跃行 `(activityId,userId)`；Step2 只读预览重复历史组 `(activityId,userId,deleteTime)` 并输出「逐行错秒」单条 `UPDATE activity_sign_up SET deleteTime = DATE_ADD(deleteTime, INTERVAL 1 SECOND) WHERE id = <id>;` 建议语句（按 `rn>1` 生成），严禁批量统一赋值/物理 DELETE/DDL；脚本头部写明执行前提（mysqldump 备份、先在从库/事务演练、逐条核对影响行数）；② README 新增「多实例部署与定时任务（BUS-04）」：默认**单实例**部署；多实例部署时须保证 Redis 可用（锁生效，Redis 不可用时 Job fail-safe 跳过并 error 日志告警），其余会话/限流/微信缓存均已在 Redis 无本地内存态；唯一键维护须走受控脚本 + 应用接口重报，禁止手工 INSERT/批量统一 `deleteTime` |
| D-3 | 自动化测试策略 | 既有全量基线 166（165 执行 + 1 既有 `CosManagerTest` skip）；`SignUpAbsentJob.scanAndMarkAbsent()` 已被 `ActivityCheckInServiceTest.n6` 直接调用；测试环境真实 Redis 可用（DB2） | 新增 `src/test/java/com/yupi/springbootinit/cache/ScheduledJobLockManagerTest.java`（`@SpringBootTest`，真实 Redis + 唯一 jobName 清理）：① `tryLock` 排斥第二持有者、错误 token 不释放、正确 token 释放、TTL>0；② `runWithLock` 锁被占时跳过（action 不执行）、释放后可执行且执行后 key 不存在；③ 6 线程同起 `runWithLock` 仅 1 个执行（action 内短暂持锁）；④ `activityStatusJob.scanAndTransfer()` 与 `signUpAbsentJob.scanAndMarkAbsent()` 可正常执行并释放各自锁键；⑤ Redis 不可用分支由 Mockito 单测/或直接验证 skip 逻辑（`ScheduledJobLockManager` 对 `setIfAbsent` 抛异常返回跳过，不抛出）。既有 `ActivityCheckInServiceTest` 等全量回归。不新增依赖 |
| D-4 | 构建与取证计划 | 纯后端部署/协调能力，无接口路径/字段/错误码变化；前端零改动；HTTP 层无新行为可测，需证明应用可冷启动、api-docs 65 键不变、锁在真实 Redis 下工作 | 定向 `./mvnw.cmd test -Dtest='ScheduledJobLockManagerTest,ActivityCheckInServiceTest'`；全量 `./mvnw.cmd test`；`package -DskipTests`；dev jar 冷启动（8101，`target/bus04-app.log`）验证 `Started MainApplication`、api-docs 65 键、`/activityCategory/list` `code=0`，并检查日志无启动/调度异常、Redis 无残留 `casp:job:lock:*`；证据 `target/bus04-http/`（`T-BUS04-01-*`、`T-BUS04-02-*`）；无 HTTP 行为变更的边界在 build §9 声明 |
| D-5 | 文档回写与范围 | 漏洞清单 v1.15 §4 BUS-04（中，TD-19/TD-20）；根 plan v3.9.17（§7 TD 表 TD-19/TD-20「保持 OPEN」）；前端零改动无需改前端开发文档/F6 检查单页面相关项；不引入 ShedLock/Redisson 依赖、不改 `pom.xml`/`application*.yml`/业务错误码/接口；不改 `agent.md`（已述条件更新多实例幂等） | ① 漏洞清单 v1.16：BUS-04 移入 §1 已修复并从 §4 移除（§4 标注「当前无未关闭业务缺陷」），未关闭 19 → **18**（高 0 / 中 **0** / 低 8 / 发布前置 10），表头基线/§5 TD-19/TD-20 状态/§6 P2/§7 附录同步；② 根 `plan.md` v3.9.18（表头/当前阶段/关联文档/§2.1/§2.2/§2.4/§7 TD 表与风险表/§10/§11/§12）；③ `README.md` 新增多实例部署与定时任务章节（含受控脚本路径）；④ 不改前端、`ErrorCode`、业务 DTO、`pom.xml`、`application*.yml`、`sql/create_table.sql`、`agent.md`；不 commit；不执行运维脚本 |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 两个定时 Job 在多实例部署下同一时刻仅一个实例执行（Redis 分布式锁 + 当前实例 token 释放；Redis 异常 fail-safe 跳过并告警），业务 CAS 幂等不变。
2. 固化唯一键 `(activityId,userId,deleteTime)` 的受控清理/重报运维流程（只读预览 + 逐行错秒 UPDATE 模板，禁止批量赋值/物理删除/DDL），并在 README 明确单实例/多实例部署策略。
3. 补齐锁集成测试与构建/冷启动验证，完成文档回写。

### 1.2 G-BUS4 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-BUS4-1 | 代码收敛：新增 `ScheduledJobLockManager`（SET NX EX + Lua 比对 token 释放 + Redis 异常跳过）；`ActivityStatusJob`/`SignUpAbsentJob` 入口统一 `runWithLock`（`activity-status` 120s / `signup-absent` 280s）；不改 pom/yml/cron；无新依赖 | 代码 diff |
| G-BUS4-2 | 锁测试：`ScheduledJobLockManagerTest` ①排斥/错 token 不释放/TTL>0；②锁被占跳过、释放后可执行、执行后 key 清；③6 线程并发仅 1 执行；④两 Job 执行后锁键释放；⑤Redis 异常 fail-safe 跳过不抛 | `target/bus04-targeted-test.log` |
| G-BUS4-3 | 运维与部署文档：`sql/bus04_unique_key_cleanup.sql` 提交（只读预览 + 逐行错秒 UPDATE 模板，头部有备份/禁批量/禁物理删除/禁 DDL 警示）；README 新增 BUS-04 部署章节；脚本未执行 | 文件内容、`git diff` |
| G-BUS4-4 | 回归与打包：全量 `mvn test` 0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）；`package -DskipTests` BUILD SUCCESS；jar 冷启动 `Started`、api-docs 65 键、分类列表 `code=0`、无 `casp:job:lock:*` 残留；DB 基线不变 | `target/bus04-full-test.log`、`target/bus04-package.log`、`target/bus04-app.log`、`target/bus04-http/` |
| G-BUS4-5 | 清洁与回写：测试通知（若有新增）逻辑删除回 428、Redis 锁键/会话键残留 0、8101 释放、MySQL/Redis 存活、证据无口令/token；漏洞清单 v1.16（BUS-04 关闭，未关闭 18〔中 0〕）、根 plan v3.9.18、README 章节；未 commit | SQL 对账、`netstat`、凭据复扫、文档链接 |

### 1.3 不在本轮范围

- 不执行任何 DDL（不修改 `activity_sign_up` 唯一键定义，如需改为函数索引/生成列归后续 DDL 专项）；不执行 `sql/bus04_unique_key_cleanup.sql`；不引入 ShedLock/Redisson 或新 Maven 依赖；不改 `pom.xml`/`application*.yml`/`cron` 配置；不改业务接口/错误码/DTO/前端；不改 `create_table.sql`/`agent.md`；不 commit。

---

## 2. 现状核对结论（2026-12-24 10:42～10:43 实测）

- 分支 `feature/p0-baseline` HEAD `547934d`；工作区含 SEC-10/BUS-01/02/03 未提交改动，本轮保持不动。
- 定时任务：`ActivityStatusJob.scanAndTransfer`（`@Scheduled(cron="${casp.activity.status-job-cron:0 * * * * *}")`，L42，直接扫描两段各限量 200）；`SignUpAbsentJob.scanAndMarkAbsent`（`@Scheduled(cron="${casp.checkin.absent-job-cron:0 */5 * * * *}")`，L42，直接扫描候选 200）；两者类 Javadoc 均注明「单实例阶段不引入分布式锁，多实例锁在 R9 评估」；`MainApplication` `@EnableScheduling`。全代码库无 ShedLock/Redisson/SETNX 任务锁；仅 `WxMiniAuthServiceImpl` L106 有 `setIfAbsent` 防重放。
- 缓存态：`LoginTokenManager`/`LoginAttemptManager`/`UserVoRateLimitManager`/`WxSessionCache` 均基于 `StringRedisTemplate`（无本地内存态）。
- 唯一键：`ActivitySignUpServiceImpl` L53/L85/L143-155——取消/重报复用原行（2/4/5 可复用态 UPDATE 原行，不写 `deleteTime`）；TD-20 风险为运维/脚本批量对重复历史行统一设 `deleteTime` 触发唯一键冲突、手工 INSERT 重报。`sql/` 现仅 `create_table.sql` 与 SEC-10 补丁/回滚脚本，无唯一键清理受控脚本。README 无多实例/部署策略章节。
- 文档：`plan.md` v3.9.17（L413 TD-19/TD-20 保持 OPEN）；漏洞清单 v1.15 §4 BUS-04（中，唯一未关闭业务缺陷）；无前端影响。
- 运行环境：JDK `C:\Users\joel\.jdks\corretto-1.8.0_514`；MySQL 8.0.46 存活；Redis 6379 存活 DB2=0；8101 空闲；库活跃基线 `4/2/5/0/0/0/0/428`，`operation_log=139`。

---

## 3. 技术方案

### 3.1 分布式任务锁 `cache/ScheduledJobLockManager`

- `LOCK_KEY_PREFIX = "casp:job:lock:"`；`tryLock(jobName, ttlSeconds)`：UUID token + `setIfAbsent(key, token, ttlSeconds, SECONDS)`，成功返回 token 否则 null（Key 不存在过期自动释放）。
- `unlock(jobName, token)`：`DefaultRedisScript<Long>` Lua `if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end`，仅持有者 token 匹配时删除；释放异常仅 warn，由 TTL 兜底。
- `runWithLock(jobName, ttlSeconds, Runnable action)`：`tryLock` 抛异常 → `log.error` 并 return（fail-safe，不执行不重复）；返回 null → `log.info` 本轮跳过；成功 → `try { action.run(); } finally { unlock(...); }`。
- 测试可读常量/方法：提供 `public static String lockKey(String jobName)` 便于断言。

### 3.2 Job 接入

- `ActivityStatusJob`：`LOCK_NAME="activity-status"`、`LOCK_TTL_SECONDS=120L`；`@Scheduled scanAndTransfer()` 调 `scheduledJobLockManager.runWithLock(LOCK_NAME, LOCK_TTL_SECONDS, this::doScanAndTransfer)`；原扫描逻辑移入私有 `doScanAndTransfer()`，代码不变；类 Javadoc 更新多实例锁口径。
- `SignUpAbsentJob`：`LOCK_NAME="signup-absent"`、`LOCK_TTL_SECONDS=280L`；同样 `runWithLock(..., this::doScanAndMarkAbsent)`；类 Javadoc 同步。
- 不改 `@Scheduled` cron 属性、不改 Service/Mapper 条件更新（CAS 幂等核心保留）。

### 3.3 TD-20 受控运维脚本与 README

- `sql/bus04_unique_key_cleanup.sql`：
  - 头部警示：仅受控运维使用；执行前必须 `mysqldump` 备份到独立目录；仅允许逻辑操作（禁止 DDL/物理 DELETE/TRUNCATE）；禁止对同一 `(activityId,userId)` 的多行统一赋相同 `deleteTime`；与 `sql/create_table.sql` 一样禁止直接整文件执行，需逐段/逐条人工核对。
  - Step1 只读预览：活跃重复 `(activityId,userId)` 组（`deleteTime IS NULL` 且 `COUNT(*)>1`）。
  - Step2 只读预览+生成逐行错秒语句：对 `deleteTime IS NOT NULL` 的重复组按 `ROW_NUMBER() OVER (PARTITION BY activityId,userId,deleteTime ORDER BY id)`，为 `rn>1` 生成 `UPDATE activity_sign_up SET deleteTime = DATE_ADD(deleteTime, INTERVAL 1 SECOND) WHERE id = <id>;` 建议（逐条执行，每执行一条复核影响行数=1）。
  - Step3 复核查询：执行后重复组应为空；若仍有冲突人工评估（禁止批量 UPDATE）。
  - 重报说明：业务取消后重报走 `POST /activitySignUp/add`（应用复用原行），禁止手工 INSERT。
- `README.md` 新增「多实例部署与定时任务（BUS-04）」章节：默认单实例；多实例要求 Redis 可用 + 锁键 `casp:job:lock:{activity-status|signup-absent}` 生效（SET NX EX + Lua 释放，Redis 异常 Job 跳过并 error 告警）；会话/限流/防重放均 Redis 无本地态；唯一键维护规则与受控脚本路径；执行脚本前备份要求。

### 3.4 测试

- 新增 `src/test/java/com/yupi/springbootinit/cache/ScheduledJobLockManagerTest.java`（`@SpringBootTest`，真实 Redis）：
  1. `lockIsExclusiveAndReleasedByOwner`：`tryLock` → token；二次 `tryLock` null；TTL > 0；错 token `unlock` 不删除；正确 token `unlock` 删除（`hasKey=false`）；`finally` 兜底清理。
  2. `runWithLockSkipsWhenHeldAndReleasesAfterRun`：先占锁 → `runWithLock` 不执行 action；释放后 `runWithLock` 执行 1 次且 key 不存在。
  3. `concurrentRunWithLockOnlyOneExecutes`：6 线程同起（action 内 sleep 300ms 持锁），仅 1 次执行，结束后 key 不存在。
  4. `jobsRunUnderLockAndRelease`：`activityStatusJob.scanAndTransfer()` 与 `signUpAbsentJob.scanAndMarkAbsent()` 不抛异常；对应锁键执行后不存在。
- Redis 异常 fail-safe：在测试中用 Mockito 构造 `ScheduledJobLockManager`？字段 `@Resource StringRedisTemplate` 私有；可新增包级测试？更简单：`ScheduledJobLockManagerTest` 中对真实 manager 用 `tryLock` 验证；fail-safe 分支加 Mockito 单测 `ScheduledJobLockManagerFailSafeTest`（同包注入 mock StringRedisTemplate，`setIfAbsent` 抛 `RedisConnectionFailureException` → `runWithLock` 不执行 action 且不抛）。放同一测试文件内使用 Mockito 手动构造 + `ReflectionTestUtils.setField`（spring-test 自带），避免额外类。

### 3.5 构建与取证

- 定向：`ScheduledJobLockManagerTest` + `ActivityCheckInServiceTest`（n6 直接调用 `signUpAbsentJob.scanAndMarkAbsent()` 穿过锁）；全量 `mvn test`；`package -DskipTests`。
- dev jar 冷启动冒烟：验证 Started、api-docs 65 键、`/activityCategory/list` `code=0`、日志无调度/锁异常、Redis `KEYS casp:job:lock:*` 空；证据 `target/bus04-http/`。无 HTTP 行为变更，故不构造业务 HTTP 用例（DV 边界声明）。

---

## 4. 数据、一致性与清理方案

- 无业务表写入（测试仅原有副作用：通知按 `createTime >= 2026-12-24` 逻辑删除回 428）；`operation_log` 只增。
- Redis：测试唯一 jobName 锁键在 `finally`/解锁清理；jar 冒烟后检查删除任何 `casp:job:lock:*`；登录/测试键保持 DB2=0。
- DB 基线：`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；`operation_log` 只增记录。
- 不执行 `sql/bus04_unique_key_cleanup.sql`（仅交付模板）。

---

## 5. 风险与回滚

| 风险 | 应对 |
| --- | --- |
| Redis 不可用导致定时任务停止推进 | fail-safe 设计明确为不重复执行优先；`log.error` 告警，README 要求多实例部署 Redis 高可用与监控；业务接口主流程不依赖任务实时性（活动进行中由时间窗 OR 口径兜底） |
| 锁 TTL 短于极端长任务导致锁提前过期 | 业务 CAS 条件更新幂等为核心兜底；TTL 取 120s/280s 覆盖当前 200 批量扫描预期耗时；超大数据量场景后续改为续期/调度中心 |
| 运维误用清理脚本 | 脚本只交付不执行；只读预览 + 逐行单条 UPDATE 模板 + 头部备份/禁批量/禁物理删除警示；README 同步 |
| 回滚 | 移除 `ScheduledJobLockManager` 与两 Job 入口包装（恢复原方法体）、删除测试/脚本/README 章节即可 |

---

## 6. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
export CASP_DB_PASSWORD='<本机 env>'

./mvnw.cmd test -Dtest='ScheduledJobLockManagerTest,ActivityCheckInServiceTest' > target/bus04-targeted-test.log 2>&1
./mvnw.cmd test > target/bus04-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/bus04-package.log 2>&1
# dev jar 启动（8101）只读冒烟 → 确认无 casp:job:lock:* 残留 → 停 jar
```

---

## 7. 交接（plan 预判）

- BUS-04 关闭后，漏洞清单 §4 业务缺陷清零（未关闭 18：高 0/中 0/低 8/发布前置 10，全部为工程质量/发布前置）。
- 后续增强（非本轮）：唯一键 DDL 专项（生成列/条件唯一索引）如需实施另走 DDL 评审；超大数据量下调度中心/锁续期评估。
- 本轮无接口/错误码/配置/依赖/前端变化。
