# BUS-01 并发签到 CAS 失败错误码统一 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | BUS-01 中优先级业务缺陷修复（v3.9.14 → v3.9.15） |
| 主题前缀 | `BUS-01-checkin-cas-10-05-50`（与 plan/build 共用） |
| 时间 | 2026-12-24 |
| 依据 | [BUS-01 plan](./BUS-01-checkin-cas-10-05-50-plan.md)（用户当轮明确指令修复 BUS-01，D-0～D-5 默认口径） |
| 出口 | G-BUS1-1～6（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除/不执行 `create_table.sql`/不 `mvn clean`/不 commit；HTTP 临时用户前缀 `bus01`+时间戳逻辑删除；保护 admin id=1 与种子数据。D-1 `casMarkCheckedIn=false` 时当前读报名行：状态 3 → `40316`（文案与顺序重复一致：`doCheckIn`「请勿重复签到」、`manualCheckIn`「该用户已签到，请勿重复操作」）；其他/缺失 → `40315`「报名状态已变更，请刷新后重试」；不新增错误码。D-2 新增包级可见 `resolveCasMarkFailure(Long signUpId, String repeatMessage)`，`FOR UPDATE` 当前读；两处 CAS 失败分支统一调用；同步类 Javadoc。D-3 新增 2 个并发断言用例（扫码+补签，各 6 线程：1 成功 + 5×40316）+ 新增 `ActivityCheckInCasFailureTest`（Mockito 分支单测含 FOR UPDATE 校验）。D-4 dev jar HTTP T-BUS01-01..04 + 清理对账 T-BUS01-05；`CASP_DB_PASSWORD` 仅进程 env，不入文档/证据。D-5 漏洞清单 v1.13（BUS-01 移入已修复、未关闭 22→21、中 2）、根 plan v3.9.15、前端文档 v1.11、F6 检查单注记；不改 `ErrorCode`/前端/`pom.xml`/`application*.yml`/`sql/`；不 commit。

---

## 0. 实施顺序

```
T1 ActivityCheckInServiceImpl CAS 失败分类改造 + Javadoc
 → T2 并发断言测试（ActivityCheckInServiceTest 新增 2 用例）
 → T3 分支单测 ActivityCheckInCasFailureTest
 → T4 定向测试 → 全量测试 → 打包
 → T5 dev jar 启动 + T-BUS01-01..04 HTTP 取证（含 DB 对账）
 → T6 清理与收尾（bus01 数据逻辑删除、Redis、停 jar、DB/端口对账、凭据复扫）
 → T7 写 build / 勾选 task / 回写根 plan、漏洞清单、前端文档、F6 检查单 / 汇报
```

---

## 1. 任务清单（可勾选）

### T1 代码改造（D-1/D-2）

- [x] `src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java`：新增包级可见 `BusinessException resolveCasMarkFailure(Long signUpId, String repeatMessage)`：`activitySignUpService.getOne(new QueryWrapper<ActivitySignUp>().eq("id", signUpId).last("LIMIT 1 FOR UPDATE"), false)`；`latest != null && SignUpStatusEnum.CHECKED_IN.getValue().equals(latest.getStatus())` → `CHECK_IN_REPEAT_ERROR(40316)` + `repeatMessage`；否则 `SIGN_UP_INVALID_ERROR(40315)` +「报名状态已变更，请刷新后重试」
- [x] `doCheckIn` CAS 失败分支改为 `if (!marked) { throw resolveCasMarkFailure(signUp.getId(), "请勿重复签到"); }`
- [x] `manualCheckIn` CAS 失败分支改为 `if (!marked) { throw resolveCasMarkFailure(signUp.getId(), "该用户已签到，请勿重复操作"); }`
- [x] 类 Javadoc 第 1/4 条与 `writeCheckInWithReuse` 注释同步 BUS-01 口径（CAS 失败分类）

### T2 并发断言测试（D-3）

- [x] `src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java` 新增 `concurrentQrCheckInUnifiedRepeatError`：6 线程同起调 `doQrCheckIn`，断言成功 1、`40316` 5、其他异常 0；活跃签到 1 行、报名 status=3
- [x] 同文件新增 `concurrentManualCheckInUnifiedRepeatError`：6 线程同起管理员并发 `manualCheckIn`，断言成功 1、`40316` 5、其他异常 0；活跃签到 1 行、报名 status=3
- [x] 既有 7 个用例不改语义、保持通过

### T3 分支单测（D-3）

- [x] 新增 `src/test/java/com/yupi/springbootinit/service/ActivityCheckInCasFailureTest.java`（Mockito `@ExtendWith(MockitoExtension.class)`）：状态 3 → `40316` 且文案透传（扫码/补签两文案）；状态 2 → `40315`「报名状态已变更，请刷新后重试」；状态 null → `40315`；校验 wrapper 含 `FOR UPDATE`【受控偏离 · 以 DV-BUS1-01 为准】实际落盘路径为同包 `src/test/java/com/yupi/springbootinit/service/impl/ActivityCheckInCasFailureTest.java`（访问包级 `resolveCasMarkFailure`）

### T4 定向/全量测试与打包

- [x] 定向：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; CASP_DB_PASSWORD=<本机 env> ./mvnw.cmd test -Dtest='ActivityCheckInServiceTest,ActivityCheckInCasFailureTest' > target/bus01-targeted-test.log 2>&1`，全绿
- [x] 全量：`CASP_DB_PASSWORD=<本机 env> ./mvnw.cmd test > target/bus01-full-test.log 2>&1`，记录 `Tests run/Failures/Errors/Skipped`，0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）
- [x] 打包：`./mvnw.cmd package -DskipTests > target/bus01-package.log 2>&1`，记录 jar 字节/SHA256

### T5 HTTP 取证（D-4）

- [x] `CASP_DB_PASSWORD=<本机 env>` 后台启 dev jar（8101，`target/bus01-app.log`），等待 `Started`；证据目录 `target/bus01-http/`
- [x] `T-BUS01-01`：注册组织者 `bus01org<ts>` 与学生 `bus01s1<ts>` → 组织者建活动（未来时间）→ dev SQL 按 `id + 标题前缀 bus01` 更新 `status=1` 与进行中时间窗 → s1 报名 → 组织者取签到码 → s1 两次顺序签到：`code=0` + `code=40316`「请勿重复签到」；证据 `T-BUS01-01-sequential-repeat.txt`
- [x] `T-BUS01-02`：学生 `bus01s2<ts>` 报名同活动；6 并发 `POST /api/activityCheckIn/do`（同活动/用户/码，结果落独立文件）→ 汇总 1×`code=0` + 5×`code=40316`，DB 活跃签到 1 行、报名 status=3；证据 `T-BUS01-02-concurrent-qr.txt`
- [x] `T-BUS01-03`：学生 `bus01s4<ts>` 报名同活动；6 并发 `POST /api/activityCheckIn/manual`（组织者 token）→ 汇总 1×`code=0` + 5×`code=40316`，DB 核对；证据 `T-BUS01-03-concurrent-manual.txt`
- [x] `T-BUS01-04`：学生 `bus01s3<ts>` 报名后取消（`status=2`）→ 调用 `/do` 返回 `code=40315`；证据 `T-BUS01-04-cancelled-signup.txt`
- [x] 补充 api-docs 键数 65 复核与匿名 `40100` 负控记录入 `T-BUS01-05-reconcile.txt`

### T6 清理与收尾

- [x] 停 jar（StopCommand），`netstat` 确认 8101 无 LISTENING
- [x] `bus01` 临时数据逻辑删除（checkin→signup→notification→activity→user；先 SELECT 计数、`UPDATE ... SET deleteTime=NOW()`、复扫残留 0）；`operation_log` 只增；DB 活跃基线恢复并记录
- [x] Redis 本轮 token/会话键精确清理；MySQL 3306 / Redis 6379 存活；8101 空闲
- [x] 证据与日志凭据复扫：无口令/token/签到码明文；删除临时请求/响应/token 文件

### T7 文档回写与汇报（D-5）

- [x] 写同前缀 `BUS-01-checkin-cas-10-05-50-build.md`（§0–§11，含门禁对照、测试/HTTP 取证、对账、DV、证据索引）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.15（按回写手册十处）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.13：BUS-01 移入 §1 已修复、§4 移除、未关闭 22→21（中 2/低 9/发布前置 10）、表头基线/§6 修复顺序/§7 附录
- [x] 更新 `doc/2026-12-18/前端开发文档.md` v1.11（OBS-F5-03 已修复注记，前端零改动）、`target/fx-http/F6-release-checklist.md` 已知行为 OBS-F5-03 注记
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
