# BUS-01 并发签到 CAS 失败错误码统一 · 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | BUS-01 中优先级业务缺陷修复（总纲 v3.9.14 → **v3.9.15**；漏洞清单 v1.12 → v1.13） |
| 主题前缀 | `BUS-01-checkin-cas-10-05-50`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 10-05-50 |
| 分支基线 | `feature/p0-baseline` HEAD `547934d`；SEC-10 未提交改动保持原样；本轮未 commit |
| 关联 | [plan](./BUS-01-checkin-cas-10-05-50-plan.md) · [task](./BUS-01-checkin-cas-10-05-50-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) |

---

## 0. 结论速览（门禁对照）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-BUS1-1** 代码收敛 | ✅ 达成。`doCheckIn`/`manualCheckIn` 的 `casMarkCheckedIn=false` 统一走 `resolveCasMarkFailure`，`FOR UPDATE` 当前读最新报名行：状态 3 → `40316`（文案与顺序重复一致）；其他状态/缺失 → `40315`「报名状态已变更，请刷新后重试」；无新增错误码 | [ActivityCheckInServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java#L196-L200)、[#L268-L272](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java#L268-L272)、[#L526-L546](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java#L526-L546) |
| **G-BUS1-2** 并发断言测试 | ✅ 达成。扫码 6 并发：1 成功 + 5×`40316`；补签 6 并发：1 成功 + 5×`40316`；均无其他异常；活跃签到 1 行、报名 status=3 | `target/bus01-targeted-test.log`（`ActivityCheckInServiceTest` 9/9） |
| **G-BUS1-3** 分支单测 | ✅ 达成。状态 3 → `40316` 文案透传（扫码/补签两套）；状态 2/null → `40315`；查询含 `FOR UPDATE` | `target/bus01-targeted-test.log`（`impl/ActivityCheckInCasFailureTest` 4/4） |
| **G-BUS1-4** 回归与打包 | ✅ 达成。全量 `Tests run: 160, Failures: 0, Errors: 0, Skipped: 1`（159 执行 + 既有 `CosManagerTest` 1 skip）；`package -DskipTests` BUILD SUCCESS；jar 134,084,048 B / SHA256 `63dc5c64933550a6f36a007e430e5dad4ef7ccc1a7f336dd2cc86cc816933318` | `target/bus01-full-test.log`、`target/bus01-package.log` |
| **G-BUS1-5** HTTP 取证 | ✅ 达成。dev jar 冷启动 `Started MainApplication in 5.895 seconds`；`T-BUS01-01` 顺序重复 `0`+`40316`；`T-BUS01-02` 并发扫码 `1×0 + 5×40316`；`T-BUS01-03` 并发补签 `1×0 + 5×40316`；`T-BUS01-04` 取消态 `40315` + 匿名 `40100`；api-docs 65 键 | `target/bus01-http/`、`target/bus01-app.log` |
| **G-BUS1-6** 清洁与回写 | ✅ 达成。bus01 夹具逻辑删除残留 0；测试新增活跃通知 155 行逻辑删除；DB 活跃回基线 `user=4/activity=2/category=5/signup=0/checkin=0/notification=428`，`operation_log` 33→82 只增；Redis DB2 3→0；8101 无 LISTENING（仅 TIME_WAIT）；MySQL 3306 / Redis 6379 存活；证据复扫无口令/token/签到码；文档回写完成；未 commit | `target/bus01-http/T-BUS01-05-reconcile.txt`、`netstat`、凭据复扫 |

---

## 1. 交付物清单

### 1.1 修改文件（本轮仅 2 个）

| 文件 | 改动要点 |
| --- | --- |
| [ActivityCheckInServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java) | ① 新增包级可见 `resolveCasMarkFailure(Long signUpId, String repeatMessage)`：`activitySignUpService.getOne(new QueryWrapper<ActivitySignUp>().eq("id", signUpId).last("LIMIT 1 FOR UPDATE"), false)` 当前读；`latest != null && CHECKED_IN(3).equals(latest.getStatus())` → `BusinessException(CHECK_IN_REPEAT_ERROR, repeatMessage)`，否则 → `BusinessException(SIGN_UP_INVALID_ERROR, "报名状态已变更，请刷新后重试")`；② `doCheckIn` CAS 失败分支 → `throw resolveCasMarkFailure(signUp.getId(), "请勿重复签到")`；③ `manualCheckIn` CAS 失败分支 → `throw resolveCasMarkFailure(signUp.getId(), "该用户已签到，请勿重复操作")`；④ 类 Javadoc 第 1/3 条同步 BUS-01 口径 |
| [ActivityCheckInServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java) | 新增 2 个并发断言用例（扫码/补签各 6 线程 `CountDownLatch` 同起）与辅助 `runConcurrently`/`ConcurrentResult`；类 Javadoc 七→九用例 |

### 1.2 新增文件（本轮 1 个测试）

| 文件 | 说明 |
| --- | --- |
| [ActivityCheckInCasFailureTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/impl/ActivityCheckInCasFailureTest.java) | Mockito 纯单测 4 用例：状态 3 → 40316 透传两套文案；状态 2 → 40315；null → 40315；SQL 段含 `FOR UPDATE`（位于 `service/impl` 包以访问包级方法，见 DV-BUS1-01） |

### 1.3 文档产物

- 本三件套：[plan](./BUS-01-checkin-cas-10-05-50-plan.md) · [task](./BUS-01-checkin-cas-10-05-50-task.md) · [build](./BUS-01-checkin-cas-10-05-50-build.md)。
- 回写：根 `plan.md` v3.9.15；`当前项目漏洞或缺陷.md` v1.13；`doc/2026-12-18/前端开发文档.md` v1.11；`target/fx-http/F6-release-checklist.md` 已知行为注记（本地产物）。

---

## 2. 构建与自动化测试

### 2.1 编译

- 命令：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; ./mvnw.cmd test -Dtest=...`（compiler 3.10.1 随测试阶段编译）
- 首次定向编译失败 2 处并修正：① `ThrowingSupplier.get()` 抛 `Throwable`，辅助 catch 由 `Exception` 改 `Throwable`；② 单测需要访问包级方法，由 `service` 包移至 `service/impl` 包（DV-BUS1-01）。修正后编译通过。

### 2.2 定向测试（`target/bus01-targeted-test.log`）

| 测试类 | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- |
| `ActivityCheckInServiceTest` | 9 | 0 | 0 | 0 |
| `com.yupi.springbootinit.service.impl.ActivityCheckInCasFailureTest` | 4 | 0 | 0 | 0 |
| **合计** | **13** | **0** | **0** | **0** |

### 2.3 全量测试（`target/bus01-full-test.log`）

- 命令：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; export CASP_DB_PASSWORD='<本机 env>'; ./mvnw.cmd test`
- 汇总：`Tests run: 160, Failures: 0, Errors: 0, Skipped: 1` → `BUILD SUCCESS`（159 执行 + 1 既有 skip `CosManagerTest`）。
- 相较基线 154 新增 6 个用例（并发断言 2 + 分支单测 4）。
- 写库副作用：通知新增活跃 155 行（定向 + 全量，见 §7 已逻辑删除）；`operation_log` 只增（测试侧 +9）。

### 2.4 打包（`target/bus01-package.log`）

- 命令：`./mvnw.cmd package -DskipTests`
- 结果：`BUILD SUCCESS`；`target/springboot-init-0.0.1-SNAPSHOT.jar` **134,084,048 B**，SHA256 `63dc5c64933550a6f36a007e430e5dad4ef7ccc1a7f336dd2cc86cc816933318`。
- 未执行 `mvn clean`，历史 `target/` 证据保留。

---

## 3. 取证环境与夹具

| 项 | 实测 |
| --- | --- |
| 分支/HEAD | `feature/p0-baseline` / `547934d`；工作区含 SEC-10 未提交改动（未触碰） |
| 本机服务 | MySQL 8.0.46 `localhost:3306` LISTENING（PID 8492）；Redis `127.0.0.1:6379` LISTENING（PID 22236）；轮前 8101 空闲 |
| 轮前/轮后基线 | `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；`operation_log=33` → **82**（只增 +49：测试 +9、HTTP +40）；Redis DB2 0→本轮 3→0 |
| HTTP 夹具 | 组织者 `bus01org1798078317` + 学生 `bus01s1..s4 1798078317`（`bus01` 前缀+时间戳）；活动 `bus01-cas-1798078317`（id=187，经 HTTP 创建后按 `id + 标题前缀` 条件 UPDATE `status=1` 与进行中时间窗，见 DV-BUS1-02）；4 条报名（s1 顺序、s2 并发签到、s3 取消态、s4 并发补签） |
| 启动命令 | `CASP_DB_PASSWORD=<本机 env> java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（dev profile，不注入 `CASP_PHONE_KEY`，dev 默认 key）；日志 `target/bus01-app.log`（`Tomcat started on port(s): 8101`、`Started MainApplication in 5.895 seconds`） |
| 凭据处理 | `CASP_DB_PASSWORD` 仅在 shell 进程环境变量使用，未写入任何文档/日志/证据；HTTP 临时脚本仅存系统 Temp，取证中不记录口令/loginToken/签到码明文，收尾已删除脚本与临时登录请求体 |

---

## 4. T-BUS01 取证结果

| 用例 | 结果 | 关键输出/证据 |
| --- | --- | --- |
| **T-BUS01-01** 顺序重复签到 | ✅ PASS | `T-BUS01-01-sequential-repeat.txt`：学生 id=5001 两次 `/activityCheckIn/do` → `{"code":0}` + `{"code":40316,"message":"请勿重复签到"}`；DB `activeCheckIn=1, signUpStatus=3` |
| **T-BUS01-02** 6 并发扫码签到（BUS-01 复现场景） | ✅ PASS | `T-BUS01-02-concurrent-qr.txt`：学生 id=5002 同活动/同码 6 线程同起 → `codeDistribution={"0":1,"40316":5}`，5 个失败 message 均为「请勿重复签到」（修复前 F5 实测为 `0=1/40315=5`）；DB `activeCheckIn=1, signUpStatus=3` |
| **T-BUS01-03** 6 并发管理员补签 | ✅ PASS | `T-BUS01-03-concurrent-manual.txt`：目标学生 id=5004、组织者 token 6 线程同起 `/activityCheckIn/manual` → `codeDistribution={"0":1,"40316":5}`，5 个失败 message 均为「该用户已签到，请勿重复操作」；DB `activeCheckIn=1, signUpStatus=3` |
| **T-BUS01-04** 取消态保留 40315 + 匿名负控 | ✅ PASS | `T-BUS01-04-cancelled-signup.txt`：学生 id=5003 取消报名（`code=0`）后 `/do` → `{"code":40315,"message":"当前报名状态无效，无法签到"}`；匿名 `/do` → `{"code":40100}`；DB `activeCheckIn=0, signUpStatus=2` |
| **T-BUS01-05** 对账与冒烟 | ✅ PASS | `T-BUS01-05-reconcile.txt`：夹具清理前 `checkIn=3/signUp=4/notification=8/activity=1/user=5` → 清理后全 0；基线 `4/2/5/0/0/0/0/428/82`；`bus01` 残留 0/0/0/0；Redis DB2=0；api-docs 65 键；`/activityCategory/list` `code=0` |

---

## 5. 独立验算

- 并发结果以**数据库二次核对**（`activity_check_in` 活跃行数、`activity_sign_up.status`、`notification` 计数）而非仅看响应码：`T-BUS01-02/03` 均 `activeCheckIn=1, signUpStatus=3`。
- 错误码分布由 Python 对 6 个独立 HTTP 响应聚合计数（非单测自证），并逐条检查 `message` 与顺序重复一致。
- 非重复语义保留由 `T-BUS01-04`（取消态 40315）与分支单测状态 2/null → 40315 双重覆盖。
- `FOR UPDATE` 必要性由并发集成测试隐式验证：若为普通快照读，并发失败请求将读回旧快照 `status=1` 而返回 40315（测试断言全 40316 可捕获回归）；分支单测另直接断言 SQL 段含 `FOR UPDATE`。

---

## 6. 一致性与 SQL 对账

| 项 | 轮前 | 轮后 | 结论 |
| --- | --- | --- | --- |
| user（活跃） / activity / category | 4 / 2 / 5 | 4 / 2 / 5 | 回基线 |
| signup / checkin（活跃） | 0 / 0 | 0 / 0 | 回基线 |
| credit / feedback（活跃） | 0 / 0 | 0 / 0 | 回基线 |
| notification（活跃） | 428 | 428 | 回基线（本轮测试/夹具新增 155+8=163 行已逻辑删除） |
| operation_log | 33 | 82 | 只增 +49 |
| bus01 临时夹具残留（user/activity/signup/checkin） | — | 0/0/0/0 | 通过 |
| Redis DB2 | 0 | 0 | 通过（本轮 3 键精确 DEL） |
| 8101 | 空闲 | 无 LISTENING（TIME_WAIT 自然回收） | 通过 |
| MySQL 3306 / Redis 6379 | 存活 | 存活 | 通过 |

---

## 7. 数据清理记录

- 零 DDL、零物理 `DELETE/TRUNCATE`、未执行 `sql/create_table.sql`。
- HTTP 夹具（`T-BUS01-05`）：`bus01-cas-1798078317` 活动 1 + 报名 4 + 签到 3 + 通知 8 + 用户 5，按 `checkIn → signUp → notification → activity → user` 顺序 `UPDATE ... SET deleteTime=NOW()`（带主键/前缀条件），清理前后计数见 §4；残留扫描全 0。
- 首次 HTTP 脚本因登录响应字段名为 `loginToken` 中断，遗留的 `bus01org1798078305`（id=4999）已逻辑删除（影响 1 行），其 Redis 会话键 2 个已精确 `DEL`。
- 自动化测试写库副作用：本轮定向 + 全量新增活跃通知 **155** 行（`createTime >= 2026-12-24`，基线 428 行均为 2026-12-17/23 历史数据）→ `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND createTime >= '2026-12-24 00:00:00'`，影响 155 行，活跃回 428；测试临时用户/活动/报名/签到由各测试 `@AfterEach` 逻辑删除，活跃残留 0。
- Redis：清理前 DB2 3 键（本轮登录会话 `casp:auth:token:*` + `casp:wx:sess:idx:*`），逐键精确 `DEL` 后 `DBSIZE=0`；DB1=0；未使用 `FLUSHDB`。
- 临时文件：`bus01_http.py` 与临时登录请求体 `bus01_login.json`（系统 Temp，仓库外）已删除；自建 jar 已停（StopCommand），8101 无 LISTENING。

---

## 8. 合规检索

- 证据/日志复扫：`grep -a -r -E "bus01test12345|loginToken|password" target/bus01-http target/bus01-app.log target/bus01-targeted-test.log` → **0 命中**；证据中签到码仅记录长度与格式（`<CODE>` 脱敏口径），loginToken 不落盘；`T-BUS01-05` 初稿中的 Redis 键名（含会话键）已移除后重写。
- 代码范围：仅修改 `ActivityCheckInServiceImpl.java`、`ActivityCheckInServiceTest.java`，新增 `impl/ActivityCheckInCasFailureTest.java`；未改 `ErrorCode`、前端、`pom.xml`、`application*.yml`、`sql/`、受保护文件；SEC-10 未提交改动保持原样。
- 未做 `git commit`。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处理/行为 | 回归与边界 |
| --- | --- | --- | --- | --- |
| **DV-BUS1-01** | 计划中分支单测路径为 `service/ActivityCheckInCasFailureTest.java`，实际落盘为 `service/impl/ActivityCheckInCasFailureTest.java` | `resolveCasMarkFailure` 为包级可见（沿用 `PhoneCryptoManager.validateConfig` 范式），跨包单测无法访问 | 单测移至 `service/impl` 包（与实现同包），测试类名与 4 个用例不变 | 定向/全量均通过；plan/task 中路径按本 DV 口径理解 |
| **DV-BUS1-02** | HTTP 取证需活动处于报名中且进行中，但 admin 种子口令不可登录（SEC-10 DV-SEC10-02），普通临时组织者经 HTTP 创建活动初始为待审核 | 无法通过公开接口让实名普通用户活动直接审核通过并进入时间窗 | 沿用 R4/F5 夹具口径：HTTP 正常创建活动（未来时间）后，按 `id + 标题前缀 bus01` 条件 UPDATE `status=1` 与时间窗（影响 1 行），仅本机 dev 库临时夹具，收尾逻辑删除 | 创建走真实接口校验；状态/时间窗仅为并发签到前置；DB 回基线、残留 0 |
| **DV-BUS1-03** | 并发失败请求分类依赖 `FOR UPDATE` 当前读 | InnoDB RR 下事务内首个普通 SELECT 建立 read-view，并发提交的 status=3 对后续普通读不可见 | `resolveCasMarkFailure` 用 `LIMIT 1 FOR UPDATE` 当前读；失败抛异常即回滚释放锁 | 并发集成测试 9/9 + HTTP 6 并发实测全 40316；未出现死锁/锁超时 |
| **DV-BUS1-04** | 全量/定向测试向活跃共享库新增通知 155 行 | 既有测试副作用（ENG-01），本轮测试签到来宾通知正常写入 | 收尾按 `createTime >= 2026-12-24` 逻辑删除 155 行回基线 428；未改测试代码规避（属 ENG-01 范围） | 清理后活跃计数回基线；ENG-01 仍开放 |

**风险边界**：
- 并发测试使用真实 MySQL 连接池并发，未人为注入 Interleaving 钩子；确定性分类由 Mockito 分支单测覆盖，二者互补。
- 未在新进程重放「修复前代码」对比（修复前 `0=1/40315=5` 为 F5 历史实测证据 `F5-T07-concurrency.txt`，本轮修复后同场景实测 `0=1/40316=5`）。

---

## 10. 对下一阶段交接

1. **BUS-01 已关闭**：`/activityCheckIn/do` 与 `/activityCheckIn/manual` 并发 CAS 失败在报名已为 `status=3` 时统一返回 `40316`（文案与顺序重复一致）；其他状态变化仍 `40315`；无接口/错误码/配置/前端变化。
2. 下一待处理 P1 项：**BUS-02**（`FeedbackAddRequest.images` 传 JSON 数组反序列化 `50000`，建议全局异常映射 `40000` 或兼容类型）、**BUS-03**（通知空内容 `code=0` / 评价非法分类 `40400` 口径）。
3. `ActivityCheckInServiceImpl` 现有语义（后续修改勿破坏）：报名前置 `40315/40316` → 活动进行中 `40311` → 签到码 `40317` → 旧行复用/重复 `40316` → 报名 CAS 1→3（失败经 `resolveCasMarkFailure` 分类）→ afterCommit 通知。
4. 记分/测试注意：`mvn test` 会向 `notification` 写入测试通知（ENG-01 未关闭），收尾仍需按 `createTime` 窗口逻辑清理；测试/HTTP 临时用户使用 `bus01` 前缀清理。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 定向测试日志 | `target/bus01-targeted-test.log`（13/13） |
| 全量测试日志 | `target/bus01-full-test.log`（160 = 159 + 1 skip） |
| 打包日志 | `target/bus01-package.log`（jar 134,084,048 B / SHA256 `63dc5c64…3318`） |
| 应用日志 | `target/bus01-app.log`（Started MainApplication in 5.895 s） |
| HTTP 证据 | `target/bus01-http/T-BUS01-01-sequential-repeat.txt`、`T-BUS01-02-concurrent-qr.txt`、`T-BUS01-03-concurrent-manual.txt`、`T-BUS01-04-cancelled-signup.txt`、`T-BUS01-05-reconcile.txt` |
| 历史对照 | `target/f5-http/F5-T07-concurrency.txt`（修复前并发签到 `0=1/40315=5`，OBS-F5-03） |
| 文档 | 本三件套 + 根 `plan.md` v3.9.15 + `当前项目漏洞或缺陷.md` v1.13 + `doc/2026-12-18/前端开发文档.md` v1.11 + `target/fx-http/F6-release-checklist.md` |
