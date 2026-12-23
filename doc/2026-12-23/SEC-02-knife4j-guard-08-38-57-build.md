# SEC-02 生产 Knife4j 启动期 fail-fast 修复（TD-F6-01）· 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-02 中优先级（发布前置）漏洞修复（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.2 → **v3.9.3**） |
| 主题前缀 | `SEC-02-knife4j-guard-08-38-57`（plan / task / build 共用） |
| 完成时间 | 2026-12-23 08-38-57 起 |
| 基线 | `feature/p0-baseline`，入口 HEAD `d438dde` + SEC-01 未提交改动；本轮未 commit |
| 改动面 | 新增 1 个守卫配置 + 1 个纯单测；文档 3 处回写；前端/yml/pom/sql 零改动 |
| 上游 | [SEC-02 plan](./SEC-02-knife4j-guard-08-38-57-plan.md) · [SEC-02 task](./SEC-02-knife4j-guard-08-38-57-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-02 / §3 FUNC-07 |

---

## 0. 结论速览（G-SEC2 门禁对照）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-SEC2-1 | prod 缺 `CASP_KNIFE4J_USERNAME/PASSWORD`：rc=1、无 Started、命中守卫关键字、8101 空闲 | **达成** | `Knife4jProdGuardConfigTest#testProdMissingPropertiesFails` + [T-SEC2-01-prod-missing.txt](file:///d:/Code/campus-activity-service-platform/target/sec2-http/T-SEC2-01-prod-missing.txt)（日志 `target/sec2-prod-missing.log`） |
| G-SEC2-2 | prod 凭据为占位符字面量 / 仅配其一：rc=1、无 Started、8101 空闲 | **达成** | 单测 `testProdPlaceholderValuesFail`/`testProdPartialPlaceholderFails`/`testProdBlankUsernameFails` + [T-SEC2-02-prod-placeholder.txt](file:///d:/Code/campus-activity-service-platform/target/sec2-http/T-SEC2-02-prod-placeholder.txt)、[T-SEC2-03-prod-partial.txt](file:///d:/Code/campus-activity-service-platform/target/sec2-http/T-SEC2-03-prod-partial.txt) |
| G-SEC2-3 | prod `knife4j.basic.enable=false`（即使有凭据）rc=1 命中 basic 守卫 | **达成** | `testProdBasicDisabledFails` + [T-SEC2-04-prod-basic-off.txt](file:///d:/Code/campus-activity-service-platform/target/sec2-http/T-SEC2-04-prod-basic-off.txt)（日志命中 `knife4j.basic.enable`） |
| G-SEC2-4 | prod 有效强凭据启动成功；api-docs 无认证 401 / 错误 401 / 正确 200；doc.html 无认证 401 / 正确 200 | **达成** | `testProdValidCredentialsPass` + [T-SEC2-05-prod-valid.txt](file:///d:/Code/campus-activity-service-platform/target/sec2-http/T-SEC2-05-prod-valid.txt)（日志 `target/sec2-prod-valid.log`） |
| G-SEC2-5 | dev/test 不受影响：定向 7/7、全量 102（101 执行 + 1 既有 skip）0 Fail/0 Err、package 成功、dev 冒烟 `code=0` | **达成** | [sec2-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/sec2-targeted-test.log)、[sec2-full-test.log](file:///d:/Code/campus-activity-service-platform/target/sec2-full-test.log)、[sec2-package.log](file:///d:/Code/campus-activity-service-platform/target/sec2-package.log)、[T-SEC2-06-dev-smoke.txt](file:///d:/Code/campus-activity-service-platform/target/sec2-http/T-SEC2-06-dev-smoke.txt) |
| G-SEC2-6 | 漏洞清单 SEC-02 关闭（v1.2）、FUNC-07 现状更新、根 plan v3.9.3（TD-F6-01 关闭）、前端开发文档同步 | **达成** | 文档回写见 §8 |
| G-SEC2-7 | 数据逻辑清理残留 0；DB 回基线；Redis 0/0；8101 释放；MySQL/Redis 存活；凭据扫描 0；临时脚本清理 | **达成** | §6/§7 对账输出、`T-SEC2-*` 汇总 [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec2-http/run-summary.txt) |

**一句话结论**：TD-F6-01 已关闭——prod profile 下缺失或占位符化的 Knife4j Basic 凭据不再“静默启动并接受占位符字面值登录”，改为启动期 fail-fast（守卫或框架绑定期即失败）；有效凭据下 401/401/200 行为保持，dev 默认环境零影响。

---

## 1. 交付物清单

| 文件 | 变更 |
| --- | --- |
| [Knife4jProdGuardConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/Knife4jProdGuardConfig.java) | 新增 `@Configuration` 构造器守卫：仅 prod 生效；要求 `knife4j.basic.enable=true`；解析后的 `knife4j.basic.username/password` 为空或 trim 后含 `${` 即抛中文 `IllegalStateException`（不打印值）；`getPropertySafely` 对严格占位符解析异常按缺失处理 |
| [Knife4jProdGuardConfigTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/config/Knife4jProdGuardConfigTest.java) | 新增 7 个纯单测（`MockEnvironment`，不启动 Spring 容器/不触库） |
| [SEC-02 plan](./SEC-02-knife4j-guard-08-38-57-plan.md) / [SEC-02 task](./SEC-02-knife4j-guard-08-38-57-task.md) / 本文件 | 三件套 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | v3.9.2 → **v3.9.3**（表头、§2.2-10、§2.3、§2.4、§7、§8.1 TD-F6-01 关闭、§10、§11、§12） |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) | v1.2：SEC-02 移入已修复、统计更新（未关闭 30→29：中 5→4）、FUNC-07 更新现状（仍为发布前置） |
| [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | v1.2：§4.9 共用项与 §13-2 TD-F6-01 注记同步 |

不改：`application*.yml`、`pom.xml`、`sql/*`、前端源码、其他 `controller/service/manager`。

---

## 2. 构建与自动化测试

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 定向测试 | `./mvnw.cmd test -Dtest='Knife4jProdGuardConfigTest'` | `Tests run: 7, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.203 s`，`BUILD SUCCESS` |
| 全量测试 | `./mvnw.cmd test` | `Tests run: 102, Failures: 0, Errors: 0, Skipped: 1`（Skipped 为既有 `CosManagerTest`），`BUILD SUCCESS`；基线 95 + 新增 7 = 102 |
| 打包 | `./mvnw.cmd package -DskipTests` | `BUILD SUCCESS`；jar 134,061,305 B；SHA256 `3df005c1c59e4a40fc0c13b652b2a94f6d030e203b030df8630c496c56456509` |

未执行 `mvn clean`（保护 `target/` 证据目录）。

---

## 3. 取证环境与凭据处理

- 环境：Windows + Git Bash；MySQL 3306 存活；**会话开始时本机 Redis 6379 未运行**（见 DV-SEC2-02），已按既有配置从 `/c/Users/joel/redis/bin` 启动（工作目录为 bin，`dump.rdb` 不落入仓库）；沙箱内 Redis 后台保存 `C:\Users\joel\redis\bin\dump.rdb` 遇 Permission denied 触发 MISCONF 写保护（见 DV-SEC2-05），按既有轮次口径运行时 `CONFIG SET stop-writes-on-bgsave-error no` 解除；验证 `PING` PONG、DB2 `SET/DEL` 正常、DB1/DB2=0；取证结束保持存活。
- prod 探针 env（进程级、不落盘）：`CASP_DB_URL=jdbc:mysql://localhost:3306/casp_db`、`CASP_DB_USERNAME=root`、`CASP_DB_PASSWORD=password`（本地 dev fallback）、`CASP_REDIS_DATABASE=2`、`CASP_CHECKIN_SECRET=<临时测试值>`、`CASP_COS_*=sec2-dummy-*`、`CASP_WX_ENABLED=false`；`CASP_KNIFE4J_*` 按用例增删/改写。
- 正向用例凭据：每次运行 `secrets.token_hex` 生成随机用户名/32 位十六进制强口令，仅存在于 Python 进程 env；不打印、不落盘、不写入证据；守卫/框架报错日志亦不输出凭据值。
- 探针脚本与临时文件位于 `target/sec2-tmp/`，取证后已删除。

---

## 4. T-SEC2 进程级取证结果（6/6 PASS）

原始记录位于 `target/sec2-http/`（6 份用例文本 + [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec2-http/run-summary.txt)），进程日志 `target/sec2-prod-*.log`、`target/sec2-dev-smoke.log`。

| 用例 | 场景 | 结果 | 关键细节 |
| --- | --- | --- | --- |
| T-SEC2-01 | prod 缺 `CASP_KNIFE4J_USERNAME/PASSWORD` | PASS | rc=1，无 `Started MainApplication`，`knife4jProdGuardConfig` 抛中文 `IllegalStateException`（含 `CASP_KNIFE4J_USERNAME/CASP_KNIFE4J_PASSWORD`），8101 未监听 |
| T-SEC2-02 | prod 两凭据均为 `${...}` 占位符字面量 | PASS | rc=1，无 Started，8101 未监听；Knife4j 属性绑定阶段因 `Circular placeholder reference 'CASP_KNIFE4J_PASSWORD'` 即失败（早于守卫实例化，同样 fail-fast）；守卫层 `${` 检测由单测覆盖 |
| T-SEC2-03 | prod 仅配 username、缺 password | PASS | rc=1，无 Started，`knife4jProdGuardConfig` 中文异常，8101 未监听 |
| T-SEC2-04 | prod 传 `--knife4j.basic.enable=false` + 有效凭据 | PASS | rc=1，无 Started，守卫抛「生产环境必须开启 Knife4j 文档认证（knife4j.basic.enable=true）」，日志命中 `knife4j.basic.enable` |
| T-SEC2-05 | prod 注入随机强凭据 | PASS | `Started MainApplication`；`/api/v2/api-docs` 无认证 401 / 错误凭据 401 / 正确凭据 200；`/api/doc.html` 无认证 401 / 正确凭据 200；结束已停进程，8101 无 LISTENING |
| T-SEC2-06 | dev 默认 profile 冒烟 | PASS | `Started`；`GET /api/activityCategory/list` HTTP 200 `code=0`；结束已停进程，8101 空闲 |

---

## 5. 独立验算

1. **单测独立于容器**：`Knife4jProdGuardConfigTest` 用 `MockEnvironment` 直接调用包级 `validate(Environment)`，覆盖 7 种输入（缺属性/空用户名/双占位符/部分占位符/basic 关闭/有效凭据/dev+test 放行），不依赖 Spring 上下文。
2. **进程级独立验证**：Python 探针通过子进程 rc、日志字节级关键字（`Started MainApplication` 与守卫/框架错误关键字）、端口可连接性三重判定，负向用例每条均校验 8101 空闲；正向用例以 `curl`/`http.client` 只记录 HTTP 状态码（不记录请求头/口令）。
3. **grep 核对**：`Knife4jProdGuardConfig` 引用唯一且 `knife4j.basic` 仅在 prod yml 与守卫中出现；`application*.yml`/`pom.xml`/`sql/*`/`caspUniapp/src` 无改动（`git status` 仅新增 2 个 Java 文件与文档/证据）。
4. **全量回归**：102 用例 0 Fail/0 Err，dev 上下文（`@SpringBootTest` 默认 profile）全部通过，证明守卫未影响 dev/test。

---

## 6. 一致性与 SQL 对账

| 时点 | `user`（未删除） | `notification` 物理 / 未删除 | `operation_log` | Redis DB2 / DB1 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 轮前基线 | 4 | 2335 / 426 | 957 | 0 / 0 | 入口状态 |
| 首次全量测试（Redis 未运行） | 9（泄漏 r8* 5） | 2481 / 546 | 965 | 0 / 0 | 16 errors，测试中断导致夹具未清理（DV-SEC2-02/03） |
| 逻辑清理泄漏夹具 + 第二次全量 | 4 | 2627 / 666 | 974 | 0 / 0 | 清理 2862–2866 后，因测试产物影响 wt12 仍 1 failure |
| 第三次全量测试 | 4 | 2773 / 786 | 983 | 0 / 0 | `Tests run: 102, Failures: 0, Errors: 0, Skipped: 1` |
| 清理测试通知终态 | **4** | 2773 / **426** | 983（只增，保留） | **0 / 0** | ids 2336–2773 未删除 360 行全部逻辑删除，区间残留 0 |

其他业务表终态：`activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0`；`sec2%`/`r8%` 未删除用户 0；8101 无 LISTENING；MySQL 3306 / Redis 6379 存活。

---

## 7. 数据清理记录

| 对象 | 清理前 | 操作 | 影响行数 | 残留扫描 |
| --- | --- | --- | --- | --- |
| 首次失败测试泄漏夹具用户 `r8st*`/`r8ut*`（id 2862–2866） | 5 行未删除 | `UPDATE user SET deleteTime=NOW() WHERE id IN (2862,2863,2864,2865,2866) AND deleteTime IS NULL` | 5 | `userAccount LIKE 'r8%' AND deleteTime IS NULL` = **0**；未删除用户=4 |
| 三次全量测试新增通知（id 2336–2773，createTime 2026-12-23 08:44:50～08:49:26） | 未删除 360（物理 438） | `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN 2336 AND 2773 AND deleteTime IS NULL` | 360 | 区间残留 **0**；未删除通知=426 |
| 临时探针脚本 `target/sec2-tmp/run_sec2_probes.py` 与空目录 | 1 文件 | DeleteFile + rmdir | 1 | `target/sec2-tmp` 不存在 |
| 探针 Java 进程 | 6 次启动 | 脚本 `terminate` + 等待退出 | 6 | 每次结束 `port_listening_after=false`；全局 `netstat` 8101 无 LISTENING |
| 临时实验日志 `target/sec2-prod-placeholder2.log` | 1 | 删除 | 1 | 不存在 |

物理行均保留（逻辑删除）；未执行任何 `DELETE`/`TRUNCATE`/DDL，未执行 `sql/create_table.sql`；测试/探针未创建任何业务数据（`signup/checkin/credit/feedback` 保持 0）。

---

## 8. 合规检索与文档回写

- 未改 `pom.xml`、`application*.yml`、`sql/*`、启动类、拦截器、前端源码；未新增端点/错误码/依赖。
- 凭据扫描：`target/sec2-http/*`、`target/sec2-prod-*.log`、`target/sec2-dev-smoke.log`、`target/sec2-redis.log` 中无 `Authorization: Basic`、无 `CASP_KNIFE4J_PASSWORD=<值>`、无 `loginToken`/`casp:auth:token` 命中；唯一含 `Value: "${CASP_KNIFE4J_PASSWORD}"` 的是占位符字面量（非密钥）。
- 未执行 `git commit`（用户未要求）；工作区改动仅新增守卫/单测 + SEC-01 既有未提交改动 + 文档与三件套。
- 文档回写：漏洞清单 v1.2（SEC-02 移入 §1 已修复、§2 删除 SEC-02、统计未关闭 30→29〔高 0/中 4/低 15/发布前置 10〕、FUNC-07 现状改为“缺失即 fail-fast（SEC-02 已修复）；仍须注入强凭据”、§6 建议顺序 P0 标 SEC-02 已关闭、§7 附录补 SEC-02 证据）；根 plan v3.9.3（表头、§2.2-10、§2.3、§2.4 SEC-02 终态、§7 风险行、§8.1 TD-F6-01 标记已关闭并新增 SEC-02 说明、§10 看板、§11 第 11 条、§12 变更记录）；《前端开发文档》v1.2（§4.9、§13-2）。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处置与回归 |
| --- | --- | --- | --- |
| **DV-SEC2-01** | 定向首跑 2 个占位符用例报 `IllegalArgumentException: Could not resolve placeholder` 而非 `IllegalStateException` | `MockEnvironment` 默认严格解析嵌套占位符；真实 Spring Boot 运行期保留字面量（如 F6 观察）与严格抛异常两种行为都可能出现 | 守卫增加 `getPropertySafely` 捕获 `IllegalArgumentException` 按缺失处理；单测 `prodEnv()` 设置 `setIgnoreUnresolvableNestedPlaceholders(true)` 模拟 Boot 行为；定向 7/7、全量 102 全绿 |
| **DV-SEC2-02** | 会话开始时 6379 无监听，首次全量测试 16 errors（`RedisConnectionException`） | 跨日环境重启后本机 Redis 未运行（非代码变更） | 以既有 `redis.windows.conf` 重启 Redis（cwd=`/c/Users/joel/redis/bin`，避免 `dump.rdb` 落入仓库），`PING` PONG、DB1/DB2=0；重跑全量通过；未停止 MySQL/Redis |
| **DV-SEC2-03** | 首次失败运行遗留 5 个未删除测试用户（id 2862–2866），导致第二次全量 `WxMiniAuthServiceTest.wt12_baselineUntouchedAndNoResidue` 失败；三次全量共新增通知 438 行（未删除 360） | 测试中断时 `@AfterEach` 清理未执行；测试通知副作用为既有 DV-F6-02 | 先按精确 id 逻辑删除 5 个泄漏用户并断言残留 0，再重跑全量 102 全绿；通知 ids 2336–2773 未删除 360 行按区间逻辑删除并复扫 0；物理行保留 |
| **DV-SEC2-04** | T-SEC2-02 用 `${...}` 自引用占位符作 env 时，失败发生在 Knife4j 属性绑定阶段（`Circular placeholder reference`），早于守卫实例化，日志不含守卫中文报错 | Spring Binder 在守卫前解析 `knife4j.basic.*` 且检测循环占位符 | 行为仍满足 fail-fast（rc=1、无 Started、8101 空闲）；证据如实记录为“框架绑定期 fail-fast”，守卫层 `${` 检测由单测覆盖，不冒充为守卫报错 |
| **DV-SEC2-05** | Redis 启动后写入/`PING` 返回 MISCONF（日志 `Failed opening the RDB file dump.rdb (in server root dir C:\Users\joel\redis\bin) ... Permission denied`） | 沙箱进程对 `C:\Users\joel\redis\bin` 无写权限，Redis 默认 `stop-writes-on-bgsave-error yes` 拒绝写命令（环境限制，非代码问题） | 按 F1/F3/F5/F6 既有口径运行时 `CONFIG SET stop-writes-on-bgsave-error no`；验证 `PING` PONG、DB2 `SET`/`DEL` 成功且 DBSIZE 回 0、DB1=0；未停止 MySQL/Redis |

**遗留与边界**：

1. **发布前置不变（FUNC-07）**：守卫只保证“缺/错凭据不启动”，生产仍必须注入强 `CASP_KNIFE4J_USERNAME/PASSWORD`（上线检查单硬前置保留）。
2. **ENG-03 未做**：DB/COS/微信/checkin/Knife4j 守卫仍分散在各配置类，统一 `ProdStartupGuard` 重构不在本轮范围。
3. **文档 Docket**：未改变 `application-prod.yml` 的 `${...}` 引用方式与 knife4j 依赖版本；未做 prod 关闭文档的分支（当前策略为认证 + fail-fast）。

---

## 10. 对下一阶段交接

- **已完成**：SEC-02（中/发布前置，TD-F6-01）关闭；SEC-01 已在上轮关闭；高优先级漏洞为 0。
- **下一优先级建议**：漏洞清单 §2 **SEC-03**（git 历史 `dump.rdb` 会话键；若仓库已推送需评估重写历史），其后 **SEC-04**（用户分页排序白名单）、**SEC-05**（登录失败限流）、**SEC-06**（`/user/update/my` 字段校验）、**SEC-07**（上传魔数）、**SEC-08**（默认配置口令/日志）、**SEC-09**（手机号落库/频控）。
- **环境终态**：分支 `feature/p0-baseline`（SEC-01/SEC-02 均未提交）；8101 空闲；MySQL 3306 存活；Redis 6379 存活（本轮重新启动，DB1/DB2=0）；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=983`（只增）；根 plan v3.9.3。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-23/SEC-02-knife4j-guard-08-38-57-{plan,task,build}.md` |
| 自动化日志 | `target/sec2-targeted-test.log`、`target/sec2-full-test.log`、`target/sec2-package.log` |
| 进程日志 | `target/sec2-prod-missing.log`、`sec2-prod-placeholder.log`、`sec2-prod-partial.log`、`sec2-prod-basic-off.log`、`sec2-prod-valid.log`、`sec2-dev-smoke.log`、`sec2-redis.log` |
| 取证文本 | `target/sec2-http/T-SEC2-01-prod-missing.txt`、`T-SEC2-02-prod-placeholder.txt`、`T-SEC2-03-prod-partial.txt`、`T-SEC2-04-prod-basic-off.txt`、`T-SEC2-05-prod-valid.txt`、`T-SEC2-06-dev-smoke.txt`、`run-summary.txt` |
| 源码/单测 | `src/main/java/com/yupi/springbootinit/config/Knife4jProdGuardConfig.java`、`src/test/java/com/yupi/springbootinit/config/Knife4jProdGuardConfigTest.java` |
