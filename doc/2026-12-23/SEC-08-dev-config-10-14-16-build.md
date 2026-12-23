# SEC-08 默认开发配置弱口令与 SQL 明文日志收敛（+ 非 prod 禁止接生产库守卫）· 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-08 低优先级漏洞加固（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.10 → **v3.9.11**） |
| 主题前缀 | `SEC-08-dev-config-10-14-16`（plan / task / build 共用） |
| 完成时间 | 2026-12-23 10-14-16 起 |
| 改动面 | 修改 `application.yml`、`README.md`；新增 `NonProdDataSourceGuard` + 单测；文档 3 处回写；`application-prod.yml`/`application-test.yml`/前端/pom/sql 零改动 |
| 入口基线 | HEAD `de0e5e8` + SEC-05/06/07 未提交修复（保留）；本轮新增 SEC-08 改动未 commit |
| 上游 | [SEC-08 plan](./SEC-08-dev-config-10-14-16-plan.md) · [SEC-08 task](./SEC-08-dev-config-10-14-16-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-08 |

---

## 0. 结论速览（G-SEC8 门禁对照）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-SEC8-1 | 默认配置无弱口令默认（`CASP_DB_PASSWORD:` 空默认）、`log-impl` 为 `NoLoggingImpl`、仓库源码/配置无 `StdOutImpl`；prod 配置保持 | **达成** | [T-SEC8-04-config-grep.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-04-config-grep.txt)：`password: ${CASP_DB_PASSWORD:}`、`log-impl: ...NoLoggingImpl`、`base_StdOutImpl_count=0`、`src_main_StdOutImpl_count=0`、`base_password_default_literal_count=0`、`prod_log_impl=''` |
| G-SEC8-2 | 非 prod 数据源守卫：dev/test 仅允许 localhost/127.0.0.1/::1（含 URL query/IPv6/大小写），远端拒绝中文 `IllegalStateException`；prod 放行 | **达成** | `NonProdDataSourceGuardTest` **6/6**（[sec8-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/sec8-targeted-test.log)） |
| G-SEC8-3 | 无 `CASP_DB_PASSWORD` 时数据库不可用（无弱口令默认）；带环境变量启动正常且 API `code=0`；日志无 SQL 明文关键字 | **达成**（无 env 口径按 DV-SEC8-01 调整） | [T-SEC8-01-no-default.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-01-no-default.txt)（API `50000`、`Access denied` 7 行、Hikari 懒连接说明）、[T-SEC8-02-sql-log-scan.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-02-sql-log-scan.txt)（6 类 SQL 关键字 + 正则 `SELECT .* FROM` 均 0）、[T-SEC8-03-api-ok.json](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-03-api-ok.json)（`http=200 code=0`）、[run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/run-summary.txt) |
| G-SEC8-4 | 定向 6/6；全量 0 Fail/0 Err（138=137+1 既有 skip）；package；dev jar 冷启动；prod 既有守卫测试通过 | **达成** | [sec8-full-test.log](file:///d:/Code/campus-activity-service-platform/target/sec8-full-test.log)（`Tests run: 138, Failures: 0, Errors: 0, Skipped: 1`；`Knife4jProdGuardConfigTest` 等均在列）、[sec8-package.log](file:///d:/Code/campus-activity-service-platform/target/sec8-package.log)、[sec8-app.log](file:///d:/Code/campus-activity-service-platform/target/sec8-app.log)（Started 1、guard host=localhost） |
| G-SEC8-5 | 清洁与回写：通知清理残留 0；DB 回基线；Redis 0/0；8101 释放；MySQL/Redis 存活；证据无口令值；文档回写；未 commit | **达成** | §6/§7/§8；[T-SEC8-04-config-grep.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-04-config-grep.txt)；凭据扫描 `cred_scan_done` 无命中 |

**一句话结论**：默认配置已移除数据库弱口令（`CASP_DB_PASSWORD` 无默认值）并关闭 SQL 明文日志（`NoLoggingImpl`），新增非 prod 仅本机数据库守卫（6/6 单测）；无环境变量时 DB 请求 `Access denied` 返回 `50000`，注入本机口令后启动正常、API `code=0`、日志 SQL 关键字全 0；全量 138 全绿。

---

## 1. 交付物清单

| 文件 | 变更 |
| --- | --- |
| [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L26-L28) | `password: ${CASP_DB_PASSWORD:password}` → `password: ${CASP_DB_PASSWORD:}` + 中文注释（禁止仓库写口令默认值）；L64-65 `log-impl` `StdOutImpl` → `org.apache.ibatis.logging.nologging.NoLoggingImpl` + 中文注释 |
| [NonProdDataSourceGuard.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/NonProdDataSourceGuard.java) | 新增非 prod 数据源守卫：`@PostConstruct validate()` 在非 prod 仅允许 localhost/127.0.0.1/::1；prod 放行；`extractHost` 支持 `jdbc:mysql://host[:port]/db?params`、大小写、IPv6 `[::1]`；违规抛 `IllegalStateException("非 prod 配置仅允许连接本机数据库（SEC-08）：请使用 prod profile 或本机数据库")`；不打印 URL/口令 |
| [NonProdDataSourceGuardTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/config/NonProdDataSourceGuardTest.java) | 新增 6 纯 JUnit 用例（dev localhost/127.0.0.1/`[::1]` 通过；dev 远端/test 远端拒绝；prod 远端放行 + `extractHost/isLoopbackHost` 解析断言），无 Spring/DB/Redis 依赖 |
| [README.md](file:///d:/Code/campus-activity-service-platform/README.md#L25-L37) | 本地运行补 `export CASP_DB_PASSWORD='<本机 MySQL 口令>'`；说明无默认口令/未注入时 DB 请求失败、非 prod 仅本机数据库、SQL 明文日志默认关闭、环境变量不落仓库/日志/证据 |
| [SEC-08 plan](./SEC-08-dev-config-10-14-16-plan.md) / [SEC-08 task](./SEC-08-dev-config-10-14-16-task.md) / 本文件 | 三件套 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | v3.9.10 → **v3.9.11**（表头、当前阶段、关联文档、§2.2-17、§2.3、§2.4、§7、§10、§11、§12） |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) | v1.10：SEC-08 移入已修复、§2 删除、统计 24→23（低 11→10）、§6 下一项改 SEC-09、§7 附录 |
| [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | v1.7：§13 补 SEC-08 条目（后端配置加固，前端零改动） |

不改：`application-prod.yml`、`application-test.yml`、前端、`pom.xml`、`sql/*`、其他 Controller/Service、MySQL 账号口令。

---

## 2. 构建与自动化测试

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 定向测试 | `CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='NonProdDataSourceGuardTest'` | `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS` |
| 全量测试 | `CASP_DB_PASSWORD=<本机> ./mvnw.cmd test` | `Tests run: 138, Failures: 0, Errors: 0, Skipped: 1`（Skipped 为既有 `CosManagerTest`），`BUILD SUCCESS`；基线 132 + 新增 6 = 138 |
| 打包 | `./mvnw.cmd package -DskipTests` | `BUILD SUCCESS`；最终 jar（含注释整理后重打包）134,069,656 B；SHA256 `0c12f58479bdbbd0d17dc13f9395a450eb83fae7b437bb5161ec7008878a1b17`（启动/HTTP 取证使用功能相同的同批构建，仅 yml 注释行差异） |

未执行 `mvn clean`（保护 `target/` 证据目录）。环境变量 `CASP_DB_PASSWORD` 仅存在于命令进程环境，未写入任何仓库文件/日志/证据。

---

## 3. 取证环境与夹具

- 环境：MySQL 3306、Redis 6379 存活（Redis `save ""`、DB1/DB2=0）；8101 初始空闲；dev profile。
- 轮前基线：`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification（未删除）=426（物理 3357）/ operation_log=1068`。
- 本轮无 HTTP 临时用户/登录 token；只读调用 `GET /api/activityCategory/list`。
- 两个启动场景：
  1. **不注入 `CASP_DB_PASSWORD`**（`unset`）：Hikari 懒连接，应用可启动（Started 1），`GET /api/activityCategory/list` → HTTP 200 `{"code":50000,"data":null,"message":"系统错误"}`，日志 `Access denied ... using password: NO` 7 行（[sec8-noenv-api.log](file:///d:/Code/campus-activity-service-platform/target/sec8-noenv-api.log)）；证明仓库无 `password` 弱口令默认（本机 MySQL 拒绝空口令）；取证后停止，8101 空闲。
  2. **注入本机口令 env**：dev jar 启动 `Started MainApplication`、`NonProdDataSourceGuard` 记录 `guard passed, host=localhost`；API HTTP 200 `code=0`（[sec8-app.log](file:///d:/Code/campus-activity-service-platform/target/sec8-app.log)）。

---

## 4. T-SEC8 启动 / 日志 / HTTP 取证结果

| 用例 | 操作 | 结果 | 证据 |
| --- | --- | --- | --- |
| T-SEC8-01 | 无 `CASP_DB_PASSWORD` 启动 + API 调用 | 应用可启动（Hikari 懒连接）；API `code=50000`「系统错误」；`Access denied` 7 行；无弱口令默认 | [T-SEC8-01-no-default.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-01-no-default.txt)、[T-SEC8-01-no-default-api.json](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-01-no-default-api.json) |
| T-SEC8-02 | 带 env 启动后扫描 `sec8-app.log` | `Preparing:`/`Parameters:`/`==>  Preparing`/`==> Parameters`/`<==    Columns`/`<==      Row`/`SELECT .* FROM` 均为 **0** | [T-SEC8-02-sql-log-scan.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-02-sql-log-scan.txt) |
| T-SEC8-03 | 带 env 调用分类接口 | HTTP 200，`code=0`，返回 5 个启用分类 | [T-SEC8-03-api-ok.json](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-03-api-ok.json) |
| T-SEC8-04 | 默认配置 grep | `password: ${CASP_DB_PASSWORD:}`；`log-impl: ...NoLoggingImpl`；`base_StdOutImpl_count=0`、`src_main_StdOutImpl_count=0`、`base_password_default_literal_count=0`、`prod_log_impl=''` | [T-SEC8-04-config-grep.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/T-SEC8-04-config-grep.txt) |
| — | 汇总 | 见 run-summary | [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec8-http/run-summary.txt) |

---

## 5. 独立验算

1. **配置静态核对**：`T-SEC8-04` 直接 grep `src/main/resources/application.yml` 与 `src/main/java`，确认默认口令字面量 0、`StdOutImpl` 0、`NoLoggingImpl` 生效、prod `log-impl: ''` 未变。
2. **守卫单测**：`NonProdDataSourceGuardTest` 6 用例逐一验证 profile/host 组合与 URL 解析边界；prod 远端放行、非 prod 远端抛中文 `IllegalStateException`。
3. **启动双场景对比**：无 env（空口令）→ DB 请求 `Access denied` 50000；带 env → Started + 分类接口 `code=0`，日志 SQL 关键字全 0；说明移除默认弱口令与关闭 SQL 日志均实际生效。
4. **SQL 对账**：见 §6；清理后通知未删除 426、临时/业务数据无变化。
5. **凭据复扫**：`grep -rlaE "CASP_DB_PASSWORD=password|password=password" target/sec8*.log target/sec8-http` 无命中；证据/日志不含口令环境变量值。

---

## 6. 一致性与 SQL 对账

| 时点 | `user`（未删除） | `notification` 物理 / 未删除 | `operation_log` | Redis DB2 / DB1 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 轮前基线 | 4 | 3357 / 426 | 1068 | 0 / 0 | 入口状态（SEC-05/06/07 未提交代码，DB 未变） |
| 定向测试后 | 4 | 3357 / 426 | 1068 | 0 / 0 | 守卫纯单测不写库 |
| 全量测试后 | 4 | 3503 / 546 | 1077 | 0 / 0 | 新增通知 id 3358–3503（146 物理 / 120 未删除）；日志 +9 只增 |
| 启动/HTTP 取证后 | 4 | 3503 / 546 | 1077 | 0 / 0 | 仅只读 `activityCategory/list`；无临时用户/token/审计写入 |
| 清理后终态 | **4** | 3503 / **426** | 1077（只增，保留） | **0 / 0** | 通知区间 120 行逻辑删除；临时用户 0；Redis 0/0 |

其他表终态：`activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0`；8101 无 LISTENING；MySQL 3306 / Redis 6379 存活。

---

## 7. 数据清理记录

| 对象 | 清理前 | 操作 | 影响行数 | 残留扫描 |
| --- | --- | --- | --- | --- |
| 全量测试新增通知 id 3358–3503（createTime 10:15–10:22 窗口） | 未删除 120（物理 146） | `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN 3358 AND 3503 AND deleteTime IS NULL AND createTime BETWEEN '2026-12-23 10:15:00' AND '2026-12-23 10:22:00'` | 120 | 区间 `deleteTime IS NULL` = **0**；未删除通知=426 |
| HTTP 临时用户 | 0（本轮只读接口，无注册） | — | 0 | 未删除用户=4（保护账号 1/2/4/5 未动） |
| Redis 键 | 0 | 无新增/无删除；对账 `DBSIZE` | 0 | DB2=0、DB1=0 |
| jar 进程 | 2 次启动（无 env / 带 env，均 8101） | 无 env 用 `timeout 35` 结束后清理；带 env 用 StopCommand 停止 | 2 | `netstat` 8101 无 LISTENING；MySQL/Redis 存活 |
| 临时脚本/夹具 | 无（本轮仅 curl + grep；无 `sec8-tmp`） | — | 0 | 无残留 |

物理行均保留（逻辑删除）；未执行 `DELETE/TRUNCATE`/DDL，未执行 `sql/create_table.sql`；业务表 `activity/signup/checkin/credit/feedback` 保持基线；临时文件 `target/sec8-noenv*.log` 作为证据保留（不含口令值）。

---

## 8. 合规检索与文档回写

- 未改前端、`pom.xml`、`sql/*`、`application-prod.yml`、`application-test.yml`、`ErrorCode`、其他 Controller/Service；未修改 MySQL 账号/口令。
- 证据/日志无口令值：环境变量仅在命令进程注入；`target/sec8-http/` 仅配置 grep、API 响应与 SQL 日志扫描计数；`cred_scan_done` 无匹配。
- 未执行 `git commit`（用户未要求）；工作区含 SEC-05～SEC-08 未提交改动。
- 文档回写：
  - 漏洞清单 v1.9→**v1.10**：SEC-08 从 §2 移入 §1 已修复，§2 删除；统计未关闭 **24→23**（高 0 / 中 3 / 低 **11→10** / 发布前置 10）；§6 下一代码项改 **SEC-09**；§7 附录补 SEC-08 证据。
  - 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.10→**v3.9.11**：表头、当前阶段、关联文档、§2.2-17、§2.3、§2.4 SEC-08 终态、§7 风险行、§10 看板、§11 第 19 条、§12 变更记录。
  - 《前端开发文档》v1.6→**v1.7**：§13 补 SEC-08 条目（后端配置收敛，前端零改动）。
  - README 本地运行补 `CASP_DB_PASSWORD` 环境变量与非 prod/日志安全口径。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处置与回归 |
| --- | --- | --- | --- |
| **DV-SEC8-01** | plan 原预期“不注入 `CASP_DB_PASSWORD` 启动失败”；实测应用仍可启动（`Started` 1 次、8101 LISTENING），首个 DB 请求 `/api/activityCategory/list` 返回 `50000 "系统错误"`，日志 `Access denied ... using password: NO` 7 行 | Spring Boot Hikari 默认懒建立连接/初始化失败不阻断 Web 启动；空口令默认已使本地 MySQL 拒绝连接 | 口径调整为“无 env 时 DB 不可用（`Access denied`/50000），不要求进程退出”，已在 T-SEC8-01 记录；不需要代码变更（若后续要求 dev 缺 env 即 fail-fast 可另立评审增加显式校验） |

**边界**：

1. **本机 MySQL 既有弱口令**未在本轮修改数据库账号（超出代码范围）；仓库已无默认值，README 建议开发者改为强口令，生产必须按 F6 发布清单注入强凭据。
2. **非 prod 守卫仅按主机判定**：阻止非 localhost/127.0.0.1/::1 主机；若本机运行恶意/错误的端口或 SSH 隧道转发生产库，仍可绕过主机判断（后续可叠加端口/库名/白名单，本轮未做）。
3. `NoLoggingImpl` 关闭 MyBatis SQL 日志，但应用业务日志/异常栈仍可能包含表名/字段（不含 SQL 参数明文）；生产 `log-impl: ''` 维持。
4. 本机 MySQL root 口令仍为既有值，需由开发者自行轮换；本轮仅保证仓库不再携带默认口令。

---

## 10. 对下一阶段交接

- **已完成**：SEC-01～SEC-08 全部关闭；P0 级已收口并推送；SEC-05～SEC-08 改动未 commit。
- **下一代码项**：漏洞清单 §2 **SEC-09**（手机号落库加密/频控加固，低风险/后续可选）；发布前置 FUNC-01～10 另行推进；BUS 错误码/入参健壮性可按需推进。
- **环境终态**：分支 `feature/p0-baseline` HEAD `de0e5e8`（与 `origin/feature/p0-baseline` 同步）；工作区含 SEC-05/06/07/08 未提交改动；8101 空闲；MySQL 3306 / Redis 6379 存活（Redis `save ""`、DB1/DB2=0）；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1077`（只增）。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-23/SEC-08-dev-config-10-14-16-{plan,task,build}.md` |
| 自动化日志 | `target/sec8-targeted-test.log`、`target/sec8-full-test.log`、`target/sec8-package.log` |
| 启动/负向日志 | `target/sec8-app.log`（带 env）、`target/sec8-noenv-api.log`（无 env API 失败证据）、`target/sec8-noenv.log`（无 env 首次启动日志） |
| 取证归档 | `target/sec8-http/T-SEC8-01-no-default.txt`、`T-SEC8-01-no-default-api.json`、`T-SEC8-02-sql-log-scan.txt`、`T-SEC8-03-api-ok.json`、`T-SEC8-04-config-grep.txt`、`run-summary.txt` |
| 源码/单测/文档 | `src/main/resources/application.yml`、`src/main/java/com/yupi/springbootinit/config/NonProdDataSourceGuard.java`、`src/test/java/com/yupi/springbootinit/config/NonProdDataSourceGuardTest.java`、`README.md` |
