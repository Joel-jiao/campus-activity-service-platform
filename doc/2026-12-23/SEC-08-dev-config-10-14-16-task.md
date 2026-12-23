# SEC-08 默认开发配置弱口令与 SQL 明文日志收敛（+ 非 prod 禁止接生产库守卫）· 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-08 低优先级漏洞加固（v3.9.10 → v3.9.11） |
| 主题前缀 | `SEC-08-dev-config-10-14-16`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [SEC-08 plan](./SEC-08-dev-config-10-14-16-plan.md)（用户当轮明确指令修复 SEC-08，D-0～D-5 默认口径） |
| 出口 | G-SEC8-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除，通知区间+时间窗逻辑删除扫残留，环境变量口令不写入文件/日志/证据；D-1 `application.yml` `password: ${CASP_DB_PASSWORD:}`（无默认）、`mybatis-plus.configuration.log-impl: org.apache.ibatis.logging.nologging.NoLoggingImpl`（无 StdOutImpl）；prod/test yml 不改；D-2 新增 `config/NonProdDataSourceGuard`（非 prod 仅允许 localhost/127.0.0.1/::1，远端拒绝中文 `IllegalStateException`，prod 放行；仅记录主机名）；D-3 新增 `NonProdDataSourceGuardTest` 6 纯 JUnit 用例，全量预期 138（137+1 skip），测试/启动命令仅以环境变量注入本机口令；D-4 取证：无 `CASP_DB_PASSWORD` 启动失败摘要、带 env 启动成功+分类接口 code=0、日志 SQL 关键字 0；D-5 文档回写漏洞清单 v1.10（SEC-08 关闭、统计 24→23〔低 11→10〕、下一项 SEC-09）、根 plan v3.9.11、前端开发文档 v1.7、README 本地运行；不 commit。

---

## 0. 实施顺序

T1 `application.yml` 去弱口令默认 + 关 SQL 日志 → T2 新增 `NonProdDataSourceGuard` → T3 新增 `NonProdDataSourceGuardTest` 6 用例 → T4 定向/全量测试与打包（环境变量注入本机口令）→ T5 启动/日志/HTTP 取证（无 env 失败 + 带 env 成功 + 日志扫描）→ T6 通知区间清理/环境对账/停 jar/凭据复扫 → T7 写 build/勾选 task/回写 README/根 plan/漏洞清单/前端文档

---

## 1. 任务清单（可勾选）

### T1 默认配置收敛

- [x] `src/main/resources/application.yml`：`password: ${CASP_DB_PASSWORD:password}` → `password: ${CASP_DB_PASSWORD:}` + 中文注释（仓库禁止口令默认值；dev/test 需环境变量注入）
- [x] `mybatis-plus.configuration.log-impl`: `org.apache.ibatis.logging.stdout.StdOutImpl` → `org.apache.ibatis.logging.nologging.NoLoggingImpl` + 中文注释（默认关闭 SQL 明文日志，调试本地临时覆盖勿提交）
- [x] 不改 `application-prod.yml`、`application-test.yml`

### T2 非 prod 数据源守卫

- [x] 新增 `src/main/java/com/yupi/springbootinit/config/NonProdDataSourceGuard.java`（`@Component`，构造注入 `Environment` 与 `@Value("${spring.datasource.url:}")`；`@PostConstruct validate()`）
- [x] active profiles 含 `prod` 放行；非 prod 解析 JDBC URL 主机（支持 `jdbc:mysql://host[:port]/db?params`、大小写、IPv6 `[::1]`），仅允许 `localhost`/`127.0.0.1`/`::1`/`[::1]`，否则抛 `IllegalStateException("非 prod 配置仅允许连接本机数据库（SEC-08）：请使用 prod profile 或本机数据库")`；日志仅输出主机名
- [x] 提供包级可见静态 `extractHost(String)`、`isLoopbackHost(String)` 便于纯单测；解析失败/空 URL 视为非本机拒绝

### T3 新增单测

- [x] 新增 `src/test/java/com/yupi/springbootinit/config/NonProdDataSourceGuardTest.java`（纯 JUnit + `MockEnvironment`，6 用例）：dev+localhost 通过、dev+127.0.0.1 通过、dev+`[::1]` 通过、dev+`10.0.0.5` 拒绝（中文提示含 SEC-08）、test+`db.example.com` 拒绝、prod+`10.0.0.5` 放行；含 URL query/大小写解析断言

### T4 自动化验证与打包

- [x] 定向：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='NonProdDataSourceGuardTest' > target/sec8-targeted-test.log 2>&1`，预期 6/6
- [x] 全量：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test > target/sec8-full-test.log 2>&1`，0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`），预期 138
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec8-package.log 2>&1`，记录 jar 字节/SHA256

### T5 启动 / 日志 / HTTP 取证（dev jar，8101）

- [x] 无 `CASP_DB_PASSWORD` 启 dev jar（超时保护）→ 预期启动失败/连接被拒；截取失败摘要至 `target/sec8-http/T-SEC8-01-no-default.txt`（不含秘密）；确认进程结束、8101 空闲
- [x] `CASP_DB_PASSWORD=<本机>` 启 dev jar（`target/sec8-app.log`），等待 Started，确认 8101 LISTENING
- [x] `GET /api/activityCategory/list` → `code=0`，保存 `target/sec8-http/T-SEC8-03-api-ok.json`
- [x] 日志扫描 `Preparing:`/`Parameters:`/`==>  Preparing`/`<==    Columns`/`select .* from` 计数=0 → `target/sec8-http/T-SEC8-02-sql-log-scan.txt`
- [x] `run-summary.txt` 汇总（不打印/不落盘口令环境变量值）

### T6 清理与收尾

- [x] 全量测试新增通知按主键区间 + 时间窗逻辑删除（先 SELECT 计数→UPDATE→残留 0），记录 `notification` 前后与 `operation_log` 只增/不变
- [x] StopCommand 停 jar；`netstat` 确认 8101 无 LISTENING；Redis DB2/DB1=0；MySQL/Redis 存活
- [x] 复扫仓库与证据无口令默认字面/环境变量值、无 `StdOutImpl`（仅历史文档可提及）；删除 `target/sec8-tmp/`（如有）

### T7 文档回写与汇报

- [x] README 本地运行补 `export CASP_DB_PASSWORD='<本机口令>'` 步骤、无默认口令/建议强口令、非 prod 仅本机数据库、SQL 日志默认关闭说明
- [x] 写同前缀 `SEC-08-dev-config-10-14-16-build.md`（§0–§11、证据索引、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.11（表头/当前阶段/关联文档/§2.2-17/§2.3/§2.4/§7/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.10：SEC-08 移入已修复、§2 删除、统计 24→23（低 11→10）、§6 下一项 SEC-09、§7 附录
- [x] 更新 `doc/2026-12-18/前端开发文档.md` 至 v1.7：§13 补 SEC-08 项（前端零改动）
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
