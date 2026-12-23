# SEC-02 生产 Knife4j 启动期 fail-fast 修复（TD-F6-01）· 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-02 中优先级（发布前置）漏洞修复**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.2 → **v3.9.3**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-02-knife4j-guard-08-38-57`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/`（连字符日期） |
| 编写时间 | 2026-12-23 08-38-57 |
| 入口条件 | SEC-01 修复已完成（根 plan v3.9.2，工作区含 SEC-01 未提交改动）；65 业务端点；后端全量测试 95（94 执行 + 1 既有 skip）；前端零改动 |
| 出口门禁 | **G-SEC2-1～7**（见 §1.2），全部本地可证 |
| 本轮交付 | plan → task → build 三件套 + 新增 prod 启动守卫与单测 + 进程级 prod 守卫矩阵取证 + dev 回归 + 根 plan v3.9.3 / 漏洞清单 / 前端开发文档回写（**不 commit**） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-02 / §3 FUNC-07 · [F6 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F6-release-readiness-21-23-57-build.md) §9 TD-F6-01 · [SEC-01 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/SEC-01-user-pii-22-33-12-build.md) |

---

## 0. 提请评审的决策点（用户已明确指令继续修复 SEC-02，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与隔离 | 全量 `mvn test` 会新增约 120 条通知（既有 DV-F6-02）；prod profile 探针需连接本机 MySQL/Redis | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；守卫单测用 `MockEnvironment` 不触库；prod 探针仅启动/GET 文档接口不写业务表；全量测试新增通知按主键区间 + 时间窗逻辑删除并扫残留；prod 探针使用 `CASP_REDIS_DATABASE=2` 不触碰 DB1；保护账号 id=1/2/4/5 |
| D-1 | 守卫落点 | 现有 prod 守卫分散在 `CosClientConfig`、`WxMiniConfig`、`CheckInCodeManager`；`knife4j.basic.username/password` 在 [application-prod.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-prod.yml#L38-L42) 直接引用 `${CASP_KNIFE4J_USERNAME}`/`${CASP_KNIFE4J_PASSWORD}`；Spring 占位符未解析时保留字面量且启动不失败（F6-T08 case6 实测） | 新增 `config/Knife4jProdGuardConfig.java`（`@Configuration` 构造器校验 `Environment`）；仅 active profiles 含 `prod` 时生效；dev/test 行为完全不变；不改 `application*.yml`、不新增依赖/端点 |
| D-2 | 校验规则与报错 | 漏洞文档建议：prod 启动期校验两变量非空且非占位符，缺失即 fail-fast；上线检查单保持硬前置 | prod 下要求 `knife4j.basic.enable=true`（防止被覆盖为 false 导致文档裸奔）；解析后的 `knife4j.basic.username`/`knife4j.basic.password` 任一为空或 trim 后包含 `${`（未解析占位符字面量）即抛 `IllegalStateException`，中文报错不打印任何值：凭据缺失/占位符 →「生产环境必须配置 Knife4j 文档认证环境变量 CASP_KNIFE4J_USERNAME/CASP_KNIFE4J_PASSWORD」；basic 未开启 →「生产环境必须开启 Knife4j 文档认证（knife4j.basic.enable=true）」；在 `@Configuration` 实例化期失败，早于 Tomcat 监听 |
| D-3 | 验证口径 | 需同时证明“缺失/占位符必失败”“有效凭据可正常启动且 Basic 鉴权 401/401/200”“dev 不受影响” | 新增纯单测 `Knife4jProdGuardConfigTest`（`MockEnvironment`，7 用例）；进程级 prod 探针 4 组（缺两变量 / 占位符字面值 / 缺其一 / `basic.enable=false`）+ 有效凭据正向启动与 knife4j 401/200；dev 默认 jar 冒烟（`/api/activityCategory/list` `code=0`）；凭据用进程级随机值，不落盘/不打印/不入证据 |
| D-4 | 文档回写与状态 | 漏洞清单 SEC-02 = 中（发布前置），FUNC-07 同源（TD-F6-01）；根 plan v3.9.2；《前端开发文档》§13-2 仍记为缺口 | 漏洞清单升 v1.2：SEC-02 移入 §1 已修复并更新统计（未关闭 30→29：中 5→4）；FUNC-07 保留为发布前置（仍须注入强凭据）并更新现状为“缺失即 fail-fast（SEC-02 已修复）”；根 plan v3.9.2→**v3.9.3**（表头/§2.2/§2.3/§2.4/§7/§8.1 TD-F6-01 关闭/§10/§11/§12）；《前端开发文档》§4.9/§13-2 同步注记（版本 v1.2） |
| D-5 | 范围边界 | — | 不改前端、不改 yml/pom/sql、不改其他守卫（ENG-03 统一守卫不纳入本轮）、不 commit；构建用 `test`/`package`（不 `mvn clean`） |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 消除 TD-F6-01：prod 未注入 `CASP_KNIFE4J_USERNAME/PASSWORD` 时不再“启动成功且占位符字面值成为可登录 Basic 凭据”，改为启动期 fail-fast。
2. 防止 prod 覆盖 `knife4j.basic.enable=false` 导致文档无认证暴露。
3. 保持 dev/test 与现有 prod 有效凭据启动行为不变（knife4j 401/401/200）。

### 1.2 G-SEC2 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC2-1 | prod 缺 `CASP_KNIFE4J_USERNAME/PASSWORD`：进程 rc=1、无 `Started MainApplication`、日志命中中文守卫关键字、8101 未监听且结束 FREE | 单测 `testProdMissingResolvedPropertiesFails` + `target/sec2-http/T-SEC2-01-prod-missing.txt` |
| G-SEC2-2 | prod 凭据为未解析占位符字面量（含 `${`）或只有其一：rc=1 命中守卫关键字 | 单测 + `T-SEC2-02-prod-placeholder.txt`、`T-SEC2-03-prod-partial.txt` |
| G-SEC2-3 | prod `knife4j.basic.enable=false`（即使有凭据）：rc=1 命中 basic 守卫关键字 | 单测 `testProdBasicDisabledFails` + `T-SEC2-04-prod-basic-off.txt` |
| G-SEC2-4 | prod 注入有效强凭据：启动成功 `Started`；`/api/v2/api-docs` 无认证 401、错误凭据 401、正确凭据 200；`/api/doc.html` 无认证 401、正确 200 | 单测 `testProdValidCredentialsPass` + `T-SEC2-05-prod-valid.txt` |
| G-SEC2-5 | dev/test 不受影响：单测 7/7；全量测试 0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）；dev 默认 jar 启动成功且 `/api/activityCategory/list` `code=0` | `target/sec2-targeted-test.log`、`sec2-full-test.log`、`T-SEC2-06-dev-smoke.txt` |
| G-SEC2-6 | 门禁回写：漏洞清单 SEC-02 关闭（v1.2）、FUNC-07 更新、根 plan v3.9.3（TD-F6-01 关闭）、前端开发文档同步 | grep 核对 + 文档链接 |
| G-SEC2-7 | 清洁收尾：打包成功；测试新增通知逻辑删除残留 0；DB 回基线；Redis DB1/DB2 0；8101 释放（TIME_WAIT 除外）；MySQL/Redis 存活；凭据/token 扫描 0；临时脚本/日志清理 | `sec2-package.log`、SQL 对账输出、`netstat`/`redis-cli`、grep 扫描 |

### 1.3 不在本轮范围

- 不实施 ENG-03（统一 `ProdStartupGuard` 重构）、SEC-03～SEC-09、BUS/FUNC 其余项。
- 不改 `application-prod.yml` 的 `${...}` 引用方式、不改变上线检查单硬前置（仍须注入两变量与强口令）；不引入 Spring Security 改造。
- 不改前端代码、不重跑前端构建、不 commit。

---

## 2. 现状核对结论（2026-12-23 08:38 实测）

- Git：`feature/p0-baseline`，HEAD `d438dde` + SEC-01 未提交改动（4 后端源码 + 1 测试 + 三件套 + 文档回写）；工作区另有未跟踪 `当前项目漏洞或缺陷.md`。
- [application-prod.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-prod.yml#L38-L42)：`knife4j.basic.enable=true`，`username: ${CASP_KNIFE4J_USERNAME}`、`password: ${CASP_KNIFE4J_PASSWORD}`，无默认值。
- [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L83-L93)：`knife4j.enable=true`、openapi group 配置；默认 profile dev。
- 现有守卫范式：[CosClientConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CosClientConfig.java#L57-L74)（`Environment` + active profiles 含 prod → 抛中文 `IllegalStateException`，不打印值）；[WxMiniConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java#L35-L54)；[CheckInCodeManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/CheckInCodeManager.java#L55-L62)。
- 既有证据：`target/fx-http/F6-T08-prod-guards.txt` case6（缺 knife4j env 启动成功、占位符字面值 Basic 200）→ TD-F6-01；`F6-T05-knife4j.txt`（prod 有凭据时 401/401/200）。
- 测试现状：`src/test` 无 prod 守卫测试；`MainApplicationTests` 仅 `contextLoads`；全量测试 95（94 执行 + 1 既有 skip）。

---

## 3. 技术方案

### 3.1 新增守卫 `Knife4jProdGuardConfig`

```java
@Configuration
public class Knife4jProdGuardConfig {

    public Knife4jProdGuardConfig(Environment environment) {
        validate(environment);
    }

    static void validate(Environment environment) {
        boolean prodProfile = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile));
        if (!prodProfile) {
            return;
        }
        if (!Boolean.parseBoolean(environment.getProperty("knife4j.basic.enable", "false"))) {
            throw new IllegalStateException("生产环境必须开启 Knife4j 文档认证（knife4j.basic.enable=true）");
        }
        String username = environment.getProperty("knife4j.basic.username");
        String password = environment.getProperty("knife4j.basic.password");
        if (isMissingOrPlaceholder(username) || isMissingOrPlaceholder(password)) {
            throw new IllegalStateException(
                    "生产环境必须配置 Knife4j 文档认证环境变量 CASP_KNIFE4J_USERNAME/CASP_KNIFE4J_PASSWORD");
        }
    }

    private static boolean isMissingOrPlaceholder(String value) {
        return StringUtils.isBlank(value) || value.trim().contains("${");
    }
}
```

- 只读解析后的 `knife4j.basic.username/password`（缺失时 Spring 保留 `${...}` 字面量 → 被 `contains("${")` 拦截；同时覆盖空串/null），不打印任何值。
- `@Configuration` 实例化早于 Tomcat 监听，异常直接导致启动失败（rc=1），日志出现中文守卫信息。
- dev/test profile 直接 return，零影响。

### 3.2 单测 `Knife4jProdGuardConfigTest`（`MockEnvironment`，7 用例）

1. `testProdMissingPropertiesFails`：prod + basic=true，未设 username/password → 抛 `IllegalStateException`，消息含 `CASP_KNIFE4J_USERNAME`；
2. `testProdBlankUsernameFails`：prod + username 空串 + 有效 password → 抛异常；
3. `testProdPlaceholderValuesFail`：prod + `"${CASP_KNIFE4J_USERNAME}"` / `"${CASP_KNIFE4J_PASSWORD}"` → 抛异常；
4. `testProdPlaceholderSuffixFails`：prod + password `"abc${X}"` → 抛异常（防部分占位符）；
5. `testProdBasicDisabledFails`：prod + basic=null/false + 有效凭据 → 抛异常且消息含 `knife4j.basic.enable`；
6. `testProdValidCredentialsPass`：prod + basic=true + 强用户名/口令 → `assertDoesNotThrow`；
7. `testDevMissingPropertiesAllowed`：active `dev` + 无 knife4j 配置 → `assertDoesNotThrow`；另可断言 `test` profile 同样放行（合并为同一方法）。

### 3.3 进程级取证（prod profile，临时随机凭据不落盘）

- 环境变量最小集合：`CASP_DB_URL=jdbc:mysql://localhost:3306/casp_db`、`CASP_DB_USERNAME=root`、`CASP_DB_PASSWORD=password`（本地 dev fallback）、`CASP_REDIS_DATABASE=2`、`CASP_CHECKIN_SECRET=<临时随机>`、`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET=<占位非空>`；`CASP_KNIFE4J_*` 按用例增删；`--spring.profiles.active=prod --server.port=8101`。
- 负向用例（01～04）：后台启动进程 → 等待退出（≤30s）→ 记录 rc、是否出现 `Started MainApplication`、日志关键字命中（中文关键字）、8101 是否 LISTENING；每次失败后确认 8101 无 LISTENING。
- 正向用例（05）：注入随机 `CASP_KNIFE4J_USERNAME=knife4j<ts>`、`CASP_KNIFE4J_PASSWORD=<32hex 随机>` → 等待 `Started` → `curl.exe` 检查 `/api/v2/api-docs` 无认证 401、错误 Basic 401、正确 Basic 200、`/api/doc.html` 无认证 401 / 正确 200；记录状态码（不记录口令/token 字面值）→ StopCommand 停进程 → 8101 释放。
- dev 冒烟（06）：不设 prod profile 启动候选 jar → `GET /api/activityCategory/list` 返回 `code=0`（证明守卫未影响 dev 与既有接口）→ 停止。

---

## 4. 改动面

| 文件 | 动作 |
| --- | --- |
| `src/main/java/com/yupi/springbootinit/config/Knife4jProdGuardConfig.java` | 新增 prod 启动守卫（D-1/D-2） |
| `src/test/java/com/yupi/springbootinit/config/Knife4jProdGuardConfigTest.java` | 新增 7 个纯单测（`MockEnvironment`） |
| `doc/2026-12-23/SEC-02-knife4j-guard-08-38-57-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` / `doc/2026-12-18/前端开发文档.md` | 文档回写 |

不改：`application*.yml`、`pom.xml`、`sql/*`、前端源码、其他 controller/service/manager。

---

## 5. 数据与 SQL 口径

- 单测不写任何表；进程级 prod/dev 探针仅启动 + 只读文档/分类接口，不创建用户/业务数据。
- 全量 `mvn test` 通知增量（既有 DV-F6-02）：记录轮前/轮后计数与新增主键区间，清理用 `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN ... AND deleteTime IS NULL AND createTime BETWEEN ...`，先 SELECT 计数，后扫残留为 0。
- `operation_log` 只增不删；Redis 仅 DB2（`CASP_REDIS_DATABASE=2`），结束后 DB2/DB1 均核对为 0；不停止本机 MySQL/Redis。

---

## 6. 测试与取证计划

- 定向：`./mvnw.cmd test -Dtest='Knife4jProdGuardConfigTest'`（`target/sec2-targeted-test.log`），预期 7/7。
- 全量：`./mvnw.cmd test`（`target/sec2-full-test.log`），预期 `Tests run: 102, Failures: 0, Errors: 0, Skipped: 1`（95 + 7）。
- 打包：`./mvnw.cmd package -DskipTests`（`target/sec2-package.log`）。
- 进程取证产物：`target/sec2-http/T-SEC2-01..06*.txt` + `target/sec2-prod-*.log`（不打印/不落盘任何真实凭据；临时随机凭据仅进程 env）。
- 独立验算：脚本解析各负向日志命中关键字 + rc + 是否 Started + 8101 LISTENING 检查；正向用 `curl.exe -o /dev/null -w '%{http_code}'` 仅取状态码；SQL 对账独立执行；grep 核对 `Knife4jProdGuardConfig`/`knife4j.basic` 引用。

---

## 7. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| prod 合法部署 | 已按清单注入 `CASP_KNIFE4J_USERNAME/PASSWORD` 的环境正常启动（正向用例验证 401/401/200）；未注入则拒绝启动，符合发布硬前置 | 删除新增 `Knife4jProdGuardConfig.java` 即回退（单文件、零 yml 依赖） |
| basic 被覆盖为 false | 守卫同时要求 `knife4j.basic.enable=true`，避免文档裸奔 | 如未来需要 prod 关闭文档，另行评审引入“文档关闭豁免”口径 |
| dev/test | profile 非 prod 直接放行，全量测试与 dev 冒烟验证 | — |
| 凭据泄漏 | 守卫报错不打印值；探针使用临时随机值、仅进程 env、不落盘不入文档；命令/日志扫描复验 | 清理 `target/sec2-tmp/` |
| 测试副作用 | 通知新增按既有口径逻辑清理 | — |

---

## 8. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='Knife4jProdGuardConfigTest' > target/sec2-targeted-test.log 2>&1
./mvnw.cmd test > target/sec2-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec2-package.log 2>&1
# prod 守卫负向 4 组 + 正向启动/401/401/200 + dev 冒烟（见 §3.3）→ target/sec2-http/
# SQL 逻辑删除测试通知、核对 DB/Redis/端口、删除 target/sec2-tmp、复扫凭据/token
```

---

## 9. 交接

- 下一阶段：漏洞清单 §2 中 **SEC-03**（git 历史 `dump.rdb` 会话令牌）或 SEC-04～SEC-08 按 P1 顺序。
- 本轮三件套：`./SEC-02-knife4j-guard-08-38-57-plan.md` / `-task.md` / `-build.md`。
