# SEC-08 默认开发配置弱口令与 SQL 明文日志收敛（+ 非 prod 禁止接生产库守卫）· 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-08 低优先级漏洞加固**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.10 → **v3.9.11**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-08-dev-config-10-14-16`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/` |
| 编写时间 | 2026-12-23 10-14-16 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `de0e5e8` + SEC-05/06/07 未提交修复；后端全量测试 132（131 执行 + 1 既有 skip）；MySQL/Redis 存活（Redis `save ""`、DB1/DB2=0）；8101 空闲 |
| 出口门禁 | **G-SEC8-1～5**（见 §1.2） |
| 本轮交付 | plan → task → build 三件套 + 默认配置收敛 + 非 prod 数据源守卫 + 单测 + 定向/全量测试/打包 + 启动/日志/HTTP 取证 + 漏洞清单/根 plan/前端开发文档/README 回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-08 · SEC-07 见 [SEC-07 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-23/SEC-07-upload-magic-10-06-29-build.md) |

---

## 0. 提请评审的决策点（用户已明确指令修复 SEC-08，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库与取证安全 | 全量 `mvn test` 固定新增 ~120 条通知（DV-F6-02）；本轮改动会要求 dev/test 进程显式提供 `CASP_DB_PASSWORD`；证据不得写入真实口令 | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；测试通知按主键区间+时间窗逻辑删除并扫残留；本轮无业务写入/临时用户（HTTP 仅用既有账号 `activityCategory/list` 或只读端点，不新增用户）；启动/测试命令使用环境变量 `CASP_DB_PASSWORD` 且不把值写入仓库/日志/证据；保护账号 1/2/4/5 |
| D-1 | 默认弱口令与 SQL 日志（`application.yml`） | 现状 25–27 行：`${CASP_DB_URL:jdbc:mysql://localhost:3306/casp_db}`、`${CASP_DB_USERNAME:root}`、**`${CASP_DB_PASSWORD:password}`**；63 行 `log-impl: org.apache.ibatis.logging.stdout.StdOutImpl`（dev/test 打印 SQL 与参数）；`application-prod.yml` 已 `log-impl: ''` 且无 DB 默认值 | ① `password: ${CASP_DB_PASSWORD:}`（无默认值，本地 dev/test 必须显式 `export CASP_DB_PASSWORD`；允许空值仅用于无口令本机实例，不写入弱口令默认）；② `mybatis-plus.configuration.log-impl: org.apache.ibatis.logging.nologging.NoLoggingImpl`（默认关闭 SQL 明文日志；本地调试需显式临时覆盖，不提交 SQL 日志配置）；③ `application-prod.yml` 不改（仅 prod 凭据 fail-fast 保持）；中文注释说明；README 本地运行补环境变量说明与“禁止仓库内写口令默认值/禁止非 prod 接生产库” |
| D-2 | 明确禁止非 prod 配置接入生产库 | 漏洞建议“明确禁止非 prod 配置接入生产库”；现状仅 prod 缺 env fail-fast，dev/test 仍可通过 `CASP_DB_URL` 指向远端库而无拦截 | 新增 `config/NonProdDataSourceGuard`（`@Component`，构造注入 `Environment` 与 `@Value("${spring.datasource.url:}")`；`@PostConstruct` 校验）：若 active profiles 含 `prod` → 放行；非 prod 时解析 JDBC URL 主机（支持 `jdbc:mysql://host:port/db?params`、大小写、IPv6 `[::1]`），仅允许 `localhost`/`127.0.0.1`/`::1`/`[::1]`，否则抛中文 `IllegalStateException`「非 prod 配置仅允许连接本机数据库（SEC-08）：请使用 prod profile 或本机数据库」；仅记录主机名不打印 URL/口令；静态 `extractHost/isLoopbackHost` 包级可见便于纯单测；不改变 prod 行为、dev/test 本机 localhost 正常启动 |
| D-3 | 测试与验证 | 单测用 `MockEnvironment` 可覆盖 profile/host 矩阵；全量测试需环境变量（本轮在本机 `CASP_DB_PASSWORD=password` 运行，值不入库） | 新增 `NonProdDataSourceGuardTest`（纯 JUnit，6 用例：dev+localhost 通过、dev+127.0.0.1 通过、dev+IPv6 `[::1]` 通过、dev+远端 10.0.0.5 拒绝中文提示、test+远端拒绝、prod+远端放行；含 URL 带 query/大小写解析断言）；既有测试不改（本机 env 注入）；定向 6/6、全量预期 **138=137+1 skip**；package；HTTP/启动取证（见 D-4） |
| D-4 | 启动 / SQL 日志 / HTTP 取证 | 本机 MySQL 3306 root 现有口令为既有弱口令（测试/本地跑通用），不修改数据库账号（超出本轮）；prod 未启；无 COS 凭据 | ① 不注入 `CASP_DB_PASSWORD` 启 dev jar 8101：Hikari 连接失败 → 启动失败（非 0 退出/未 Started），证明仓库无弱口令默认（证据截取失败摘要，不含秘密）；② `CASP_DB_PASSWORD=<本机>` 启 dev jar 8101：Started，`GET /api/activityCategory/list` → `code=0`；③ 扫描启动与请求日志：`Preparing:`/`Parameters:`/`==>  Preparing`/`<==    Columns` 计数 0（SQL 明文日志已关闭）；④ 证据落 `target/sec8-http/T-SEC8-01..03` + `run-summary.txt`，不落口令值；结束后停 jar、确认 8101 释放、Redis 0/0、DB 基线 |
| D-5 | 文档回写与范围 | 漏洞清单 v1.9（SEC-08 低）、根 plan v3.9.10、前端文档 v1.6、README 本地运行说明 | 漏洞清单 v1.10：SEC-08 移入已修复、§2 删除、统计 24→23（低 11→10）、§6 下一代码项 SEC-09、§7 附录；根 plan v3.9.11（表头/当前阶段/关联文档/§2.2-17/§2.3/§2.4/§7/§10/§11/§12）；前端开发文档 v1.7（§13 补 SEC-08 条目，前端零改动）；README 本地运行补 `CASP_DB_PASSWORD` 环境变量与禁止弱口令默认/非 prod 接生产库说明；不 commit（SEC-05～08 改动保留工作区） |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 仓库默认配置不再包含任何弱口令默认值；SQL 明文日志默认关闭。
2. 非 prod 配置无法连接非本机数据库（明确禁止误接生产库）。
3. 保持本地 dev/test（本机 MySQL/Redis）与 prod 既有行为；补齐单测、启动/日志/HTTP 证据与文档。

### 1.2 G-SEC8 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC8-1 | `application.yml` 无 `password` 字面弱口令默认（`CASP_DB_PASSWORD:` 为空默认）、`log-impl` 为 `NoLoggingImpl` 且仓库无 `StdOutImpl`；prod 配置保持 | `git diff`/`grep` 证据 + 配置摘录 |
| G-SEC8-2 | 非 prod 数据源守卫：dev/test 仅允许 localhost/127.0.0.1/::1（含 URL query/IPv6/大小写），远端拒绝中文 `IllegalStateException`；prod 放行 | `NonProdDataSourceGuardTest` 6/6 |
| G-SEC8-3 | 不注入 `CASP_DB_PASSWORD` 启动失败（无弱口令默认）；注入本机口令可启动且 `GET /api/activityCategory/list` `code=0`；请求日志无 SQL 明文关键字 | `target/sec8-http/T-SEC8-01-no-default.txt`、`T-SEC8-02-sql-log-scan.txt`、`T-SEC8-03-api-ok.json`、`run-summary.txt` |
| G-SEC8-4 | 回归：定向 6/6；全量 0 Fail/0 Err（138=137+1 既有 skip）；package 成功；dev jar 冷启动；prod 既有守卫测试仍通过 | `target/sec8-*.log` |
| G-SEC8-5 | 清洁与回写：测试通知逻辑删除残留 0；DB 回基线；Redis DB2/DB1=0；8101 释放；MySQL/Redis 存活；无口令字面写入证据/仓库；漏洞清单 v1.10、根 plan v3.9.11、前端开发文档 v1.7、README；未 commit | SQL 对账、`redis-cli`、`netstat`、凭据复扫、文档链接 |

### 1.3 不在本轮范围

- 不修改 MySQL 数据库账号/口令（本机仍为既有口令，仅仓库不再提供默认值；README 建议开发者自设强口令）；不改 prod 生产凭据注入方式；不改 `application-test.yml`/`application-prod.yml`；不改前端/`pom.xml`/`sql/*`/其他 Controller/Service；不引入新依赖；不 `mvn clean`；不 commit。

---

## 2. 现状核对结论（2026-12-23 10:14 实测）

- Git：HEAD `de0e5e8`，工作区含 SEC-05/06/07 未提交改动；本轮在其上修改。
- [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L21-L27)：`url: ${CASP_DB_URL:jdbc:mysql://localhost:3306/casp_db}`、`username: ${CASP_DB_USERNAME:root}`、`password: ${CASP_DB_PASSWORD:password}`（弱口令默认）；63 行 `log-impl: org.apache.ibatis.logging.stdout.StdOutImpl`。
- [application-prod.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-prod.yml#L10-L13)：DB `url/username/password` 均为无默认 `${...}`（prod 缺失 fail-fast）；29 行 `log-impl: ''`；COS/签到码/knife4j 守卫已有（SEC-02/F6）。
- [application-test.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-test.yml#L10-L12)：DB 凭据同样为无默认 `${...}`；仅 test profile 使用。
- README 本地运行仅写 `./mvnw.cmd test`/`package`/`java -jar`，未说明需注入 `CASP_DB_PASSWORD`；本机 MySQL（127.0.0.1:3306）root 现有口令可正常连接（测试用环境变量注入，不写入仓库）。
- 现状无数据源 profile/主机守卫组件；无 `NonProdDataSourceGuard*` 文件/测试。
- 环境：MySQL 3306、Redis 6379 存活（`save ""`、DB1/DB2=0）；8101 空闲；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1068`。

---

## 3. 技术方案

### 3.1 `application.yml` 收敛（D-1）

```yaml
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: ${CASP_DB_URL:jdbc:mysql://localhost:3306/casp_db}
    username: ${CASP_DB_USERNAME:root}
    # SEC-08：禁止在仓库写口令默认值；本地 dev/test 需通过环境变量 CASP_DB_PASSWORD 注入
    password: ${CASP_DB_PASSWORD:}
...
mybatis-plus:
  configuration:
    map-underscore-to-camel-case: false
    # SEC-08：默认关闭 SQL 明文日志（原 StdOutImpl 会打印 SQL 与参数）；调试时本地临时覆盖，禁止提交
    log-impl: org.apache.ibatis.logging.nologging.NoLoggingImpl
```

- `application-prod.yml`（`log-impl: ''`、无默认凭据）保持不动；`application-test.yml` 保持不动。
- README 本地运行改：显式 `export CASP_DB_PASSWORD='<本机 MySQL 口令>'`（示例不含真实值），并说明：仓库无口令默认值、建议本机使用强口令；非 prod 仅允许连接本机数据库；SQL 明文日志默认关闭。

### 3.2 非 prod 数据源守卫（D-2）

`src/main/java/com/yupi/springbootinit/config/NonProdDataSourceGuard.java`：

```java
@Component
@Slf4j
public class NonProdDataSourceGuard {
    private static final Set<String> LOOPBACK_HOSTS = new HashSet<>(Arrays.asList(
            "localhost", "127.0.0.1", "::1", "[::1]"));

    private final Environment environment;
    private final String datasourceUrl;

    public NonProdDataSourceGuard(Environment environment,
            @Value("${spring.datasource.url:}") String datasourceUrl) { ... }

    @PostConstruct
    public void validate() {
        if (environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        String host = extractHost(datasourceUrl);
        if (!isLoopbackHost(host)) {
            log.error("non-prod profile refuses non-local datasource host");
            throw new IllegalStateException("非 prod 配置仅允许连接本机数据库（SEC-08）：请使用 prod profile 或本机数据库");
        }
        log.info("non-prod datasource guard passed, host={}", host);
    }

    static String extractHost(String jdbcUrl) { ... } // 支持 jdbc:mysql://host:port/db?params、大小写、IPv6 []
    static boolean isLoopbackHost(String host) { ... }
}
```

- 仅解析主机，不输出 URL/口令；解析失败/空 URL 视为非本机（拒绝，启动即失败）；即使 `CASP_DB_URL` 指向远端 IP/域名，dev/test 也无法启动。
- prod profile 直接放行（prod 已有缺 env fail-fast 与真实部署清单）。

### 3.3 单测（D-3）

`src/test/java/com/yupi/springbootinit/config/NonProdDataSourceGuardTest.java`（纯 JUnit，无 Spring 上下文、无 DB/Redis）：

1. `dev_localhost_allowed`：`MockEnvironment` active=dev + `jdbc:mysql://localhost:3306/casp_db?useSSL=false` → `assertDoesNotThrow`；
2. `dev_127_0_0_1_allowed`：`jdbc:mysql://127.0.0.1:3306/casp_db` → 通过；
3. `dev_ipv6_loopback_allowed`：`jdbc:mysql://[::1]:3306/casp_db` → 通过；
4. `dev_remote_host_rejected`：`jdbc:mysql://10.0.0.5:3306/casp_db` → `IllegalStateException` 消息含「仅允许连接本机数据库」与「SEC-08」；
5. `test_remote_host_rejected`：active=test + `jdbc:mysql://db.example.com:3306/casp_db` → 拒绝；
6. `prod_remote_host_allowed`：active=prod + `jdbc:mysql://10.0.0.5:3306/casp_db` → 通过；同时断言 `extractHost` 对 URL 参数/大小写（`jdbc:mysql://LOCALHOST:3306/casp_db` → `localhost`）解析正确。

### 3.4 启动 / 日志 / HTTP 取证（D-4）

1. **无默认口令验证**：临时 dev 启动（8101，不设 `CASP_DB_PASSWORD`，`server.port=8101`）→ 预期 Hikari 连接失败启动异常退出（非 0，无 `Started MainApplication`）；保存截取后的失败摘要（含 Access denied/连接失败与「密码默认值已移除」口径）到 `target/sec8-http/T-SEC8-01-no-default.txt`，确认 8101 空闲。
2. **带环境变量启动**：`CASP_DB_PASSWORD=<本机 RAM 环境>` 启动 dev jar 8101 → `Started`；`GET /api/activityCategory/list` → `code=0`（保存 `T-SEC8-03-api-ok.json`）。
3. **SQL 日志扫描**：`grep -c` 扫 `target/sec8-app.log` 中 `Preparing:`/`Parameters:`/`==>  Preparing`/`<==    Columns`/`select ... from` 等关键字均为 0 → `T-SEC8-02-sql-log-scan.txt`；`run-summary.txt` 汇总（不写口令环境变量值）。
4. 停止 jar、确认 8101 释放；本轮无临时用户/Redis token；全量测试通知按区间清理；最终 DB 基线与 Redis 0/0 对账。

---

## 4. 改动面

| 文件 | 动作 |
| --- | --- |
| [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml) | `CASP_DB_PASSWORD:password` → `${CASP_DB_PASSWORD:}`；`log-impl` `StdOutImpl` → `NoLoggingImpl`；中文注释 |
| `src/main/java/com/yupi/springbootinit/config/NonProdDataSourceGuard.java` | 新增非 prod 数据源主机守卫 |
| `src/test/java/com/yupi/springbootinit/config/NonProdDataSourceGuardTest.java` | 新增 6 纯单测用例 |
| [README.md](file:///d:/Code/campus-activity-service-platform/README.md) | 本地运行补 `CASP_DB_PASSWORD` 注入、无默认口令、本机数据库限制、SQL 日志默认关闭说明 |
| `doc/2026-12-23/SEC-08-dev-config-10-14-16-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` / `doc/2026-12-18/前端开发文档.md` | 文档回写 |

不改：`application-prod.yml`/`application-test.yml`、前端、`pom.xml`、`sql/*`、其他 Controller/Service、数据库账号口令。

---

## 5. 数据与 SQL 口径

- 本轮无 DDL/无业务写入；HTTP 仅调用只读 `GET /api/activityCategory/list`，无需登录/临时用户/Redis token。
- 全量 `mvn test` 通知增量：记录轮前/轮后计数与主键区间，按区间 + 时间窗逻辑删除并扫残留 0；`operation_log` 只增（本轮无用户/登录操作）。
- 命令中环境变量 `CASP_DB_PASSWORD` 仅存在于进程环境，不写入文件/日志/证据；应用日志只打印主机名（守卫通过日志）。
- 清理后用只读 SQL 对账：DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`；Redis DB2/DB1=0；8101 空闲；MySQL/Redis 存活。

---

## 6. 测试与取证计划

- 定向：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='NonProdDataSourceGuardTest'`（`target/sec8-targeted-test.log`），预期 6/6（纯单测不依赖 DB，但 Maven 编译/Spring 无关）。
- 全量：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test`（`target/sec8-full-test.log`），预期 `Tests run: 138, Failures: 0, Errors: 0, Skipped: 1`（132+6）。
- 打包：`./mvnw.cmd package -DskipTests`（`target/sec8-package.log`）。
- 启动/日志/HTTP：见 §3.4 与 `target/sec8-http/`。
- 独立验算：配置 grep（无 `:password` 默认、无 `StdOutImpl`）；单测矩阵；启动失败摘要 vs 带 env 成功；日志 SQL 关键字 0；API `code=0`；SQL 对账。

---

## 7. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| 本地开发需显式环境变量 | 移除默认口令后，未设置 `CASP_DB_PASSWORD` 时 dev/test 启动/测试连接失败（预期安全行为） | README 已写明 `export CASP_DB_PASSWORD=...`；本机 root 现有弱口令仅本地保留，建议开发者改强口令；prod 行为不变 |
| 非 prod 守卫过严 | dev/test 指向非 localhost 的共享测试库会被拒绝启动 | 明确策略“非 prod 仅本机”；若未来需远程测试库，可另立评审增加白名单配置（本轮不做） |
| `NoLoggingImpl` 影响调试 | 默认无 SQL 日志，排障需临时本地覆盖（不提交） | 配置项可随时本地覆盖；不影响业务功能/性能（反而减少日志开销） |
| 无默认口令验证的启动日志 | Hikari 失败日志可能包含连接 URL（不含密码值） | 证据仅截取失败摘要，不包含环境变量值/密码；保存前复扫 `password`/env 值 |
| 测试副作用 | 全量通知 +0 业务写入，仅通知/日志只增 | 按 D-0 逻辑删除通知区间并扫残留；不改保护账号 1/2/4/5 |

---

## 8. 验收命令

```bash
# 1) 身份：本机 MySQL 口令仅以环境变量注入，不落盘
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
# export CASP_DB_PASSWORD=...   # 仅当前 shell 进程
./mvnw.cmd test -Dtest='NonProdDataSourceGuardTest' > target/sec8-targeted-test.log 2>&1
./mvnw.cmd test > target/sec8-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec8-package.log 2>&1
# 2) 无 CASP_DB_PASSWORD 启动 dev jar → 预期启动失败（T-SEC8-01）
# 3) 带 CASP_DB_PASSWORD 启动 dev jar 8101 → Started + GET /api/activityCategory/list code=0 + 日志 SQL 关键字扫描=0
# 4) 停 jar、SQL 通知区间逻辑清理、Redis/DB/netstat 对账、文档回写
```

---

## 9. 交接

- 下一代码项：**SEC-09**（手机号落库/频控加固，低风险/后续可选）；发布前置 FUNC-01～10 另行推进。
- 本轮三件套：`./SEC-08-dev-config-10-14-16-plan.md` / `-task.md` / `-build.md`。
