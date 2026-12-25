# BUS-01 并发签到 CAS 失败错误码统一 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **BUS-01 中优先级业务缺陷修复**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.14 → **v3.9.15**；漏洞清单 v1.12 → v1.13；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `BUS-01-checkin-cas-10-05-50`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 10-05-50 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `547934d`；工作区含 SEC-10 未提交改动（保持不动）；8101 空闲；MySQL 3306 / Redis 6379 存活；库活跃基线 `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`，`operation_log=33` |
| 出口门禁 | **G-BUS1-1～6**（见 §1.2） |
| 本轮交付 | **仅本 plan**。批准后写同前缀 task 并进入编码：`ActivityCheckInServiceImpl` CAS 失败错误分类收敛 + 并发断言单测/集成测试 + 缓存/测试/HTTP 取证 + 清理 + 漏洞清单/根 plan/前端文档/F6 检查单回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §4 **BUS-01**（原 OBS-F5-03）· [F5 build §9 DV-F5-03](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F5-smoke-regression-11-13-08-build.md) |

---

## 0. 提请评审的决策点（用户当轮明确指令修复 BUS-01，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与测试数据隔离 | 本轮为纯 Java 逻辑修复，不涉及 DDL；测试会写 `user/activity/signup/checkin/notification/operation_log`；历史 `target/` 证据不可清理 | ① 零 DDL、零物理 `DELETE/TRUNCATE`、不执行 `sql/create_table.sql`、不 `mvn clean`；② 测试夹具沿用时间戳前缀账号（`bus01`/既有 `r4t`）+ `@AfterEach` MP 逻辑删除；HTTP 临时用户前缀 `bus01`+时间戳，收尾 `UPDATE ... SET deleteTime=NOW()` 逻辑删除并扫残留 0；③ 临时活动时间窗/状态夹具走带主键+前缀条件的 `UPDATE`（同 R4/F5 夹具口径，build 记 DV）；④ 保护 admin id=1、种子账号 2/4/5、种子分类 1–5、种子活动 1–2；不 commit |
| D-1 | 错误码口径：CAS 失败如何分类 | 现状 [ActivityCheckInServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java#L195-L197) `doCheckIn` 与 [L266-L268](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java#L266-L268) `manualCheckIn` 在 `casMarkCheckedIn` 返回 false 时一律抛 `40315`「报名状态已变更，请刷新后重试」；而顺序重复签到在步骤 2/3 读 `signUp.status=3` 返回 `40316`。MySQL 唯一键 `uk_activity_user(activityId,userId,deleteTime)` 因 `deleteTime=NULL` 互不冲突（`sql/create_table.sql:203` 注释与 MySQL NULL 语义），并发 6 请求可同时 INSERT，随后 CAS 1→3 仅 1 个成功，其余 5 个落到 40315（F5 实测 `0=1/40315=5`） | **统一为 `40316` 的精确分类**：`casMarkCheckedIn=false` 时在当前事务内以 `SELECT ... FOR UPDATE` 当前读报名行最新状态——若为 `3`（已签到，并发其他请求已完成签到）→ 抛 `CHECK_IN_REPEAT_ERROR(40316)`，文案与顺序重复一致（`doCheckIn`「请勿重复签到」、`manualCheckIn`「该用户已签到，请勿重复操作」）；其他状态（取消/驳回/爽约/行不存在）→ 保持 `SIGN_UP_INVALID_ERROR(40315)`「报名状态已变更，请刷新后重试」。理由：与 BUS-01 建议「将 CAS 失败与重复签到统一为 40316」一致；不新增错误码；前端 `checkin` 页 `handleAuthError` 直接 toast 后端 message，零改动；`40315` 对真正的报名状态无效语义保留 |
| D-2 | 实现位置与当前读方式 | `ActivityCheckInServiceImpl` 已注入 `activitySignUpService`；项目已有 `FOR UPDATE` 当前读范式（[ActivityFeedbackServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityFeedbackServiceImpl.java#L162-L169) 注明 RR 下普通 SELECT 为旧快照） | 新增包级可见辅助方法 `resolveCasMarkFailure(Long signUpId, String repeatMessage)`：`activitySignUpService.getOne(new QueryWrapper<ActivitySignUp>().eq("id", signUpId).last("LIMIT 1 FOR UPDATE"), false)`，返回 `3` → `BusinessException(40316, repeatMessage)`，否则（含 null）→ `BusinessException(40315, "报名状态已变更，请刷新后重试")`。`doCheckIn`/`manualCheckIn` 的 CAS 失败分支改为 `if (!marked) { throw resolveCasMarkFailure(signUp.getId(), <对应重复文案>); }`；类 Javadoc 第 1 条同步订正口径。事务/回滚行为不变（失败仍回滚已写 checkin 行） |
| D-3 | 自动化测试策略 | 既有 `ActivityCheckInServiceTest` 7 用例（集成）；全量基线 154（153 执行 + 1 既有 `CosManagerTest` skip）；项目单测已有 Mockito 可用（`spring-boot-starter-test`） | ① `ActivityCheckInServiceTest` 新增 2 个并发断言用例：`concurrentQrCheckInUnifiedRepeatError`（6 线程同活动/用户/码并发 → 恰 1 成功、其余 5 个全部 `40316`、无其他异常；活跃签到行 1、报名 status=3）、`concurrentManualCheckInUnifiedRepeatError`（6 线程并发补签 → 恰 1 成功、其余 5 个全部 `40316`；活跃签到行 1、报名 status=3）；② 新增纯单测 `ActivityCheckInCasFailureTest`（Mockito）：报名最新状态 3 → `40316` 且文案透传；状态 2 → `40315`「报名状态已变更，请刷新后重试」；行不存在 null → `40315`；并校验查询带 `FOR UPDATE`；③ 既有用例（顺序重复 40316、无/取消报名 40315、作废重复 40315 等）全部保持通过 |
| D-4 | HTTP 取证计划 | 需实测复现 BUS-01 并发场景；admin 种子口令不可登录（SEC-10 DV-SEC10-02），活动创建者为普通临时用户需夹具把活动置报名中/进行中；需要当前时间片签到码 | 打包后 `CASP_DB_PASSWORD=<本机 env>` 启 dev jar（8101，`target/bus01-app.log`）；注册临时组织者 `bus01org<ts>` + 学生 `bus01s1..s4<ts>`；组织者建活动（未来时间）→ 本机 dev SQL 按 `id + 活动标题前缀 bus01` 条件 UPDATE 活动 `status=1` 与 `startTime/endTime/signUpStartTime/signUpEndTime` 为进行中窗口；学生报名、组织者 `GET /api/activityCheckIn/code` 取码：① `T-BUS01-01` 顺序重复签到 → 1×`code=0` + 1×`code=40316`；② `T-BUS01-02` 6 并发 `POST /api/activityCheckIn/do`（同活动/用户/码）→ 1×`code=0` + 5×`code=40316`（修复前后对比：原为 5×`40315`），DB 校验活跃签到 1 行/报名 status=3；③ `T-BUS01-03` 6 并发 `POST /api/activityCheckIn/manual` → 1×`code=0` + 5×`code=40316`，DB 校验；④ `T-BUS01-04` 学生取消报名后签到 → `40315`（非法报名状态语义保留）+ 即时空闲冒烟；证据 `target/bus01-http/`（token/口令/签到码不落证据） |
| D-5 | 文档回写与范围 | 漏洞清单 v1.12 §4 BUS-01（中）；根 plan v3.9.14；前端 `handleAuthError` 对 40316 已 toast 后端 message，无需改代码；前端开发文档/F6 检查单含 OBS-F5-03 旧观察 | ① 漏洞清单 v1.13：BUS-01 移出 §4 未关闭并写入 §1 已修复表；未关闭 22 → **21**（高 0 / 中 **2** / 低 9 / 发布前置 10），表头基线、§6 修复顺序、§7 附录同步；② 根 `plan.md` v3.9.15（按回写手册：表头/§2.1/§2.2/§2.3/§2.4/§3/§4/§7/§8/§9）；③ `doc/2026-12-18/前端开发文档.md` 回写 OBS-F5-03 已修复（v1.10 → v1.11，前端零改动）；④ `target/fx-http/F6-release-checklist.md` 已知行为 OBS-F5-03 标注已修复（本地产物）；⑤ 不改 `ErrorCode`、不改前端、不改 `pom.xml`/`application*.yml`/`sql/`、不新增端点、不 commit、不处理 BUS-02/03/04 |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 并发重复签到（扫码签到与管理员补签）失败请求不再返回 `40315`，而与顺序重复签到统一为 `40316`，文案与顺序重复一致；数据一致性（签到 1 行、报名 status=3、失败事务无幽灵行）不变。
2. 真正的报名状态无效/并发状态变更（取消、驳回、爽约、行缺失）仍返回 `40315`。
3. 补齐并发断言测试与确定性分支单测，完成定向/全量测试、打包、HTTP 取证、数据清理与文档回写。

### 1.2 G-BUS1 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-BUS1-1 | 代码收敛：`doCheckIn` 与 `manualCheckIn` 的 CAS 失败分支统一走 `resolveCasMarkFailure`；当前读为 `FOR UPDATE`；顺序重复与并发重复均为 `40316`，状态无效仍 `40315`；无新增错误码 | 代码 diff / `git diff` |
| G-BUS1-2 | 并发断言测试：6 线程并发扫码签到与 6 线程并发补签均恰 1 成功、其余全 `40316`、无其他异常；活跃签到行 1、报名 status=3 | `target/bus01-targeted-test.log` |
| G-BUS1-3 | 分支单测：最新状态 3 → `40316` 透传文案；状态 2 与 null → `40315`；查询带 `LIMIT 1 FOR UPDATE` | `target/bus01-targeted-test.log` |
| G-BUS1-4 | 回归与打包：全量 `mvn test` 0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）；`package -DskipTests` BUILD SUCCESS | `target/bus01-full-test.log`、`target/bus01-package.log` |
| G-BUS1-5 | HTTP 取证：dev jar 冷启动 `Started`；`T-BUS01-01..04`（顺序重复 40316、扫码并发 1×0+5×40316、补签并发 1×0+5×40316、取消态 40315）与 DB 对账 | `target/bus01-http/` |
| G-BUS1-6 | 清洁与回写：`bus01` 临时数据逻辑删除残留 0、DB 回基线、Redis 本轮键清理、8101 释放、MySQL/Redis 存活、证据无口令/token/签到码；漏洞清单 v1.13、根 plan v3.9.15、前端文档 v1.11、F6 检查单注记；未 commit | SQL 对账、`netstat`、凭据复扫、文档链接 |

### 1.3 不在本轮范围

- 不修复 BUS-02/BUS-03/BUS-04、ENG 系列；不改 `ErrorCode` 新增错误码；不改前端页面/受保护文件；不改 `pom.xml`、`application*.yml`、`sql/`；不改 `doc/2026_12_16/plan-backend.md`；不执行 `sql/create_table.sql`；不 `mvn clean`；不 commit。

---

## 2. 现状核对结论（2026-12-24 10:00～10:05 实测）

- Git：分支 `feature/p0-baseline`，HEAD `547934d`（前端页面美化）；工作区为 SEC-10 未提交改动（`M README.md / plan.md / 前端开发文档.md / sql/create_table.sql / UserMapper.java / User.java / application.yml / UserMapper.xml / 当前项目漏洞或缺陷.md` + 新增 `sql/patch_20261224_*`、`handler/`、`PhoneCryptoManager` 等），本轮保持不动。
- 代码现状：
  - `ActivityCheckInServiceImpl.doCheckIn` L162-170 报名前置：无行/非 1 → `40315`；`status=3` → `40316`「请勿重复签到」。L195-197 `casMarkCheckedIn` 失败 → `40315`「报名状态已变更，请刷新后重试」。
  - `ActivityCheckInServiceImpl.manualCheckIn` L246-254 前置同上（`status=3` → `40316`「该用户已签到，请勿重复操作」）；L266-268 CAS 失败 → `40315`「报名状态已变更，请刷新后重试」。
  - `ActivitySignUpServiceImpl.casMarkCheckedIn` L559-570：条件 UPDATE `id=? AND status=1` → `status=3`。
  - `ActivityCheckInServiceImpl.writeCheckInWithReuse` L526-552：无旧行 INSERT 撞 `DuplicateKeyException` → `40316`；旧行 status=4 复用 UPDATE 0 行 → `40316`。
  - `sql/create_table.sql:203`：`UNIQUE KEY uk_activity_user (activityId,userId,deleteTime)`，`deleteTime NULL` 不参与唯一冲突 → 并发请求 INSERT 均成功，靠 CAS 决出唯一成功者（F5 实测 `0=1/40315=5`）。
- 文档：`plan.md` v3.9.14；漏洞清单 v1.12 §4 BUS-01（中）；前端开发文档 v1.10（L287/L848 记录 OBS-F5-03 只记录不修）；`target/fx-http/F6-release-checklist.md` L111 已知行为 OBS-F5-03。
- 运行环境：JDK `C:\Users\joel\.jdks\corretto-1.8.0_514`；MySQL 8.0.46 存活（`mysql.exe --login-path=casp`）；Redis 6379 存活；8101 空闲；库活跃基线 `user=4/activity=2/category=5/signup=0/checkin=0/notification=428`，`operation_log=33`（只增）。

---

## 3. 技术方案

### 3.1 `ActivityCheckInServiceImpl` 改造

```
doCheckIn:
  ...
  boolean marked = activitySignUpService.casMarkCheckedIn(signUp.getId());
  if (!marked) {
      throw resolveCasMarkFailure(signUp.getId(), "请勿重复签到");
  }

manualCheckIn:
  ...
  boolean marked = activitySignUpService.casMarkCheckedIn(signUp.getId());
  if (!marked) {
      throw resolveCasMarkFailure(signUp.getId(), "该用户已签到，请勿重复操作");
  }

resolveCasMarkFailure(Long signUpId, String repeatMessage):
  ActivitySignUp latest = activitySignUpService.getOne(
      new QueryWrapper<ActivitySignUp>().eq("id", signUpId).last("LIMIT 1 FOR UPDATE"), false);
  if (latest != null && CHECKED_IN(3).equals(latest.getStatus())) -> BusinessException(40316, repeatMessage)
  return BusinessException(40315, "报名状态已变更，请刷新后重试")
```

- `FOR UPDATE` 当前读：RR 事务内前面步骤已建立 read-view，普通 SELECT 会读到旧快照（status=1）而误判 `40315`，因此必须当前读最新已提交状态。
- 抛出异常即触发 `@Transactional(rollbackFor=Exception.class)` 回滚，已写 checkin 行不会残留。
- 类 Javadoc 第 1/4 条与常量注释同步更新（CAS 失败分类口径）。

### 3.2 测试

1. `src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java` 新增：
   - `concurrentQrCheckInUnifiedRepeatError`：6 线程 `CountDownLatch` 同起，调用 `doQrCheckIn`；断言成功 1、`40316` 5、其他异常 0；活跃签到 1 行、报名 status=3；`@AfterEach` 既有逻辑清理。
   - `concurrentManualCheckInUnifiedRepeatError`：6 线程同起，管理员并发 `manualCheckIn`；断言成功 1、`40316` 5、其他异常 0；活跃签到 1 行、报名 status=3。
2. 新增 `src/test/java/com/yupi/springbootinit/service/ActivityCheckInCasFailureTest.java`（Mockito 纯单测，不依赖容器）：
   - 最新状态 3 → 40316 且 message 等于传入重复文案（分别覆盖扫码/补签文案）；
   - 最新状态 2 → 40315「报名状态已变更，请刷新后重试」；
   - 最新状态 null → 40315；
   - 校验 `getOne(wrapper, false)` 调用的 wrapper 含 `FOR UPDATE` 当前读。

### 3.3 HTTP 取证（`target/bus01-http/`）

- `T-BUS01-01-sequential-repeat.txt`：顺序重复签到 → `0` + `40316`。
- `T-BUS01-02-concurrent-qr.txt`：6 并发扫码签到 → 1×`code=0` + 5×`code=40316`；DB 对账。
- `T-BUS01-03-concurrent-manual.txt`：6 并发补签 → 1×`code=0` + 5×`code=40316`；DB 对账。
- `T-BUS01-04-cancelled-signup.txt`：取消报名后签到 → `40315`。
- `T-BUS01-05-cleanup.txt`：逻辑清理与基线对账。

---

## 4. 数据、一致性与清理方案

- 写入数据：5 个临时账号（`bus01` 前缀+时间戳）、1 个活动（标题 `bus01-...`+时间戳，经 HTTP 创建后按 id+前缀条件 UPDATE 时间窗与 status=1）、4 条报名（学生 s1–s4）、3 条签到（s1 顺序、s2 并发、s4 补签并发；s3 仅报名后取消用于 40315 用例）、通知若干（签到/补签/取消产生）。
- 清理：按前缀/主键条件先 `SELECT` 计数 → `UPDATE ... SET deleteTime=NOW()`（签到→报名→活动→通知→用户，FK 关系以逻辑删除为主，操作顺序记录）；`operation_log` 只增；Redis 仅精确 `DEL` 本轮 `casp:auth:token:*`/`casp:wx:sess:*` 键；残留扫描 0。
- 基线回归：`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / notification=428`；保护账号/种子活动分类未变。

---

## 5. 风险与回滚

| 风险 | 应对 |
| --- | --- |
| 并发测试偶发死锁/锁等待导致偶发失败 | 断言捕获所有异常类型并输出明细；若出现死锁按 DV 记录并评估（预期无，沿用 F5 并发实测路径） |
| `FOR UPDATE` 在失败事务中额外锁等待 | CAS 失败时其他事务已提交，行锁立即返回；超时受 InnoDB 默认 50s，测试设置 120s 总等待 |
| 回滚 | 纯逻辑改动；回滚仅需还原 `ActivityCheckInServiceImpl` 三处改动与两个测试文件（删新增、还原既有） |

---

## 6. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
export CASP_DB_PASSWORD='<本机 env>'

# 1) 编译 / 定向测试
./mvnw.cmd compile -q
./mvnw.cmd test -Dtest='ActivityCheckInServiceTest,ActivityCheckInCasFailureTest' > target/bus01-targeted-test.log 2>&1

# 2) 全量测试 / 打包（不 clean）
./mvnw.cmd test > target/bus01-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/bus01-package.log 2>&1

# 3) dev jar 启动（8101）→ T-BUS01-01..04 → 清理对账 T-BUS01-05 → 停 jar
```

---

## 7. 交接（plan 预判）

- 下一待处理项：BUS-02（`images` JSON 数组反序列化 `50000`）、BUS-03（通知空内容/非法分类错误码）、BUS-04（多实例约束）。
- 本轮无新增错误码、无接口变更、无配置/依赖变化，前端零改动。
