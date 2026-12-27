# 残余缺陷与发布前置收口专项（ENG-01～08 / FUNC-01～10）（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEFECT-closeout-20-52-04 |
| 日期 | 2026-12-27 |
| 类型 | 缺陷清单残余项收口（工程债代码化 + 本地可验证发布前置 + 外部阻塞项发布执行清单） |
| 入口基线 | 漏洞清单 [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) **v1.17**（未关闭 18 项：低 8〔ENG-01～08〕/ 发布前置或未完成 10〔FUNC-01～10〕；高 0 / 中 0 / 业务缺陷 0）；根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) **v3.10.6**；分支 `feature/p0-baseline` HEAD `7794799`（工作区 clean）；业务接口 **68**、api-docs **68 键**；全量测试 **245（244 执行 + 1 既有 skip）**；前端页面 **20**（主包 9 + `pages-admin` 11）；DB 实测 `user=11 / activity=15 / notification=361（活跃）/ operation_log=329` |
| 出口门禁 | **G-DEF-1～G-DEF-8**（§2） |
| 本轮交付 | **仅本 plan**（不写 task、不改代码、不写库）；用户批准 D-0～D-11 后进入 Task |
| 上游文档 | [RBAC build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-25/RBAC-role-permission-11-53-31-build.md)（后端最新基线）· [README.md](file:///d:/Code/campus-activity-service-platform/README.md)（环境变量与多实例说明）· [F6-release-checklist.md](file:///d:/Code/campus-activity-service-platform/target/fx-http/F6-release-checklist.md)（历史检查单，位于被忽略的 `target/`） |

---

## 0. 决策点表（D-0～D-11）

> 用户批准本 plan 视为对「默认方案」全部授权；Task/Build 阶段不得静默改口径，如需变更以 `DV-DEF-NN` 登记并回写。

| 编号 | 决策点 | 现状事实 / 冲突（证据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | **写库安全与取证隔离（固定）** | 历史红线：零 DDL、零物理 `DELETE`/`TRUNCATE`、测试夹具前缀 + 时间戳、清理仅逻辑删除、不执行 `sql/create_table.sql`、不 commit；本机 MySQL/Redis 为活跃演示库 | 全程零 DDL、零物理删除；测试/取证夹具统一 `def` 前缀；清理走逻辑删除并复扫残留 0；如写库前 `mysqldump --login-path=casp casp_db` 备份到 `target/def-backup/`；**不动** IDE 占用的 8101（若占用则证据 jar 用 **8112**）；Redis 精确 `DEL` 不 `FLUSHDB`；不 commit/push |
| D-1 | **范围切分与 18 项处置口径** | 漏洞清单 v1.17 未关闭 18 项：高 0 / 中 0 / 低 8（ENG-01～08）/ 发布前置或未完成 10（FUNC-01～10）；其中 FUNC-01～07、FUNC-10 生产注入依赖账号方凭据/域名/真机，本机不可闭环 | 分三档处置：**① 本地闭环并关闭（6 项）**：ENG-01（拆分，见 D-2）、ENG-02、ENG-03、ENG-04、ENG-07、ENG-08；**② 条件执行（1 项）**：FUNC-08（本机有微信开发者工具 CLI 则重跑 20 页并关闭，否则保持未完成登记边界）；**③ 外部阻塞/需评审（保持未关闭）**：FUNC-01～07、FUNC-09、FUNC-10（生产注入部分）、ENG-05、ENG-06；另新增 **ENG-09**（低）承接 ENG-01 拆出的「测试强依赖本机 MySQL/Redis」。预期本轮后未关闭 18→**13**（低 3：ENG-05/06/09；FUNC 10），若 FUNC-08 达成则 12（低 3 + FUNC 9） |
| D-2 | **ENG-01 处置：测试副作用、COS 单测与测试隔离拆分** | [CosManagerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/manager/CosManagerTest.java#L15-L25) 整类 `@Disabled`（全量 1 skip）；全量 `mvn test` 每次向活跃 `notification` 多写约 120 行需人工逻辑清理；42 个测试类均为 `@SpringBootTest` 直连本机 MySQL/Redis，`src/test/resources` 不存在、无 `@ActiveProfiles`；`operation_log` 只增 | **① COS 单测**：去 `@Disabled`，改为纯 Mockito 单元测试（mock `COSClient`/`CosClientConfig`，验证 `putObject` 的 bucket/key/File 透传与返回值；不启 Spring、不联网），全量 skip 1→0；**② 通知副作用自动清理**：新增 `support/NotificationSideEffectCleanupListener implements TestExecutionListener`，在 `src/test/resources/META-INF/spring.factories` 注册，`beforeTestClass` 记录 `notification` 当前 `MAX(id)`，`afterTestClass` 仅对 `id > baseline AND deleteTime IS NULL` 行执行逻辑删除（`deleteTime = NOW()`），不触碰历史 361 行、不掩盖断言失败；**③ 不迁 H2/Testcontainers**（MySQL 专有 `FOR UPDATE`/CAS/唯一键、Redis Lua 不可移植，本机无容器运行时），拆出 **ENG-09（低）** 登记保留 |
| D-3 | **ENG-02 前端自动化测试** | [package.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/package.json#L6-L13) 仅 6 个脚本、无 test/vitest/jest；前端零自动化测试；证据仅在 `target/` | 仅新增 **devDependencies** `vitest`（与 vite 5 兼容版本，锁定）+ `vitest.config.ts`（alias `@`→`src`，environment `node`，include `tests/unit/**/*.spec.ts`）+ `"test": "vitest run"`；新增 `caspUniapp/tests/unit/` 用例：`http.spec.ts`（`code=0` 解包、业务码抛 `ApiError`、HTTP 403/401 且 body 含数字 `code` 按业务码解析、`40100` 清 token、非 JSON/网络错误 `-1`、`X-Login-Token` 注入，mock `uni`）、`format.spec.ts`（`userRoleText` 四角色含 `host`、学分类型 5 值、状态/空值文案）、`auth.spec.ts`（分码处理 40100/40101/40330/40331/40337），**≥20 用例**；不改运行时依赖、不改业务源码、不重生成 `api/generated` |
| D-4 | **ENG-03 生产启动守卫抽取** | [WxMiniConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java#L40-L47) 在 `wxMaService` Bean 创建中混入 `CASP_DB_URL/USERNAME/PASSWORD` 的 prod fail-fast 校验，配置职责错位 | 新增 `config/ProdStartupGuard.java`（`@Component`，`@PostConstruct`，仅 active profiles 含 `prod` 生效）：校验 `CASP_DB_URL`/`CASP_DB_USERNAME`/`CASP_DB_PASSWORD` 非空白，缺失抛中文 `IllegalStateException`（沿用原文案，不打印值）；`WxMiniConfig` 删除该 DB 校验与无用 `Environment` 依赖（保留 prod 禁 stub、prod 启小程序必须 appid/secret 的 wx 专属校验）；**不合并** `CosClientConfig`/`Knife4jProdGuardConfig`/`PhoneCryptoManager`/`NonProdDataSourceGuard`（避免破坏已验证守卫与既有单测）；新增 `ProdStartupGuardTest`（非 prod 跳过、prod 缺任一变量抛异常、prod 齐全通过） |
| D-5 | **ENG-04 移除未使用 ES 依赖与配置** | [pom.xml](file:///d:/Code/campus-activity-service-platform/pom.xml#L54-L58) 保留 `spring-boot-starter-data-elasticsearch`；`src/main/java` 无 ES 引用；`application.yml` L41-46 有注释 ES 块；`application-prod.yml` L22-25、`application-test.yml` L21-24 含 `spring.elasticsearch` 与 `CASP_ES_*` | 删除 pom 中 ES starter；删除 `application.yml` 注释 ES 块与 prod/test 的 `spring.elasticsearch` 配置块；验收 `grep -i "elasticsearch\|CASP_ES" src pom.xml` 0 命中、`mvn dependency:tree` 无 ES、全量测试与打包通过、启动冒烟 api-docs 68 键 |
| D-6 | **ENG-07 证据归档（仓库外归档 + 受版本管理索引）** | `.gitignore` 忽略 `target/`；`target/` 下 40+ 证据/备份目录（`bus01~04-http`、`sec1~10-http`、`core-http`、`rbac-http`、`*-backup` 等）；`mvn clean` 会清空；无归档机制 | 新增 `scripts/archive-evidence.ps1`：默认归档到**仓库外** `d:\Code\campus-activity-service-platform-evidence\<yyyyMMdd-HHmmss>\`（可 `-Dest` 覆盖），复制 `target/*-http`、`target/surefire-reports` 文本汇总、可选 `-IncludeBackup`；归档前做敏感词扫描（token/口令/`CASP_` 值等），命中文件列入 `SENSITIVE.txt` 并**不复制**；生成 `MANIFEST.sha256` 与 `INDEX.md`；新增受版本管理索引 `doc/evidence/INDEX.md` 登记各轮归档位置与关键证据；**不把大备份 SQL/token 证据提交 Git**；本轮执行一次归档并校验 |
| D-7 | **ENG-08 文档口径统一与受版本管理上线检查单** | 唯一上线检查单在 [target/fx-http/F6-release-checklist.md](file:///d:/Code/campus-activity-service-platform/target/fx-http/F6-release-checklist.md)（16,998 B，被忽略，`mvn clean` 即丢）；README L37 指向该 target 路径；F6 检查单正文仍含旧口径（67 键/CORS `*`/主包 11 页）；漏洞清单头部仍写根 plan v3.10.1（实际 v3.10.6） | 新增受版本管理 **`doc/release/release-checklist.md`** 作为当前唯一有效上线检查单：基线（68 端点 / 68 api-docs 键 / 20 页 / RBAC 四角色 / 上传魔数 + 8 位随机名 / 手机号 AES-GCM / CORS 白名单 / 多实例 Redis 锁）、**必填环境变量全表**、发布顺序（备份→DDL patch→注入 `CASP_PHONE_KEY`→新包→`migration-mode=encrypt` 回填→验收）、回滚顺序（`decrypt`→旧包→收窄列）、FUNC-01～07/10 外部前置逐项解除判据；README 指针改指向 `doc/release/release-checklist.md`，注明 target 下 F6 副本为历史证据；漏洞清单 v1.18 同步口径 |
| D-8 | **FUNC-09 manifest 平台配置核对** | [manifest.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/manifest.json#L3) 顶层 `appid=""`、[L53](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/manifest.json#L53) `mp-weixin.appid="wxb777aa786d0e9363"`；构建告警「当前应用未配置 appid」 | **不把微信 appid 填入顶层 `appid`**（顶层是 DCloud 应用标识，语义不同，避免误配）；build 核对 `mp-weixin.appid` 与构建产物 `project.config.json` 一致、无小程序 appid 缺失；在 `doc/release/release-checklist.md` 登记「顶层 appid 告警属 DCloud 标识、不影响小程序上传，发布前与 FUNC-04 一并向账号方确认」；**FUNC-09 保持未完成**（待账号方确认），不伪造关闭 |
| D-9 | **FUNC-08 小程序模拟器回归（条件执行）** | 仅复用 F4/F5 页面级证据；主包 9 + `pages-admin` 11 = 20 页；本机是否存在微信开发者工具 CLI 未检测 | Build 先检测微信开发者工具 CLI（常见路径 `C:\Program Files (x86)\Tencent\微信web开发者工具\cli.bat` 等）与可用性：**可用**则重跑 20 页冒烟并留存 `target/def-http/T-FUNC08-*` 证据，达成即关闭；**不可用/无法登录**则保持未完成并登记边界；可补 H5 20 页回归作辅助证据（不替代小程序关闭判据） |
| D-10 | **FUNC-10 本地凭据复扫** | 代码与证据当前无真实口令/token/密钥/手机号明文；生产 env 注入属上线执行项；README 已列环境变量但无受版本管理检查单 | 对 `src/main`、`src/test`、`caspUniapp/src`、`sql`、`README.md`、`doc/` 做凭据/密钥正则复扫（AppSecret、`CASP_PHONE_KEY=` 字面量、明文口令、token、私钥、真实手机号），命中逐条判定（虚构号段 `1380000xxxx` 等标注为演示数据）；结果写入 build 与 `doc/release/release-checklist.md`；**生产 env 注入仍为发布前置，FUNC-10 保持未关闭**；不打印/不落盘任何真实凭据 |
| D-11 | **ENG-05 / ENG-06 处置** | `operation_log` 只增无 `deleteTime`（当前 329 行），归档/冷表需 DDL；测试/演示同库同表（`user=11`），物理分离需新建库与数据源切换 | **本轮不改表、不建库、不改数据源**：ENG-05 在 `doc/release/release-checklist.md` 登记现状与建议（保留期 + 归档表/冷表另立 DDL 评审专项）；ENG-06 登记夹具前缀规范（`def`/`sec`/`bus`/`rbac` 等）与只读残留检测 SQL；两项**保持未关闭**，不执行任何 DDL/数据迁移 |

---

## 1. 目标

1. 本地可闭环的 6 项工程债（ENG-01、ENG-02、ENG-03、ENG-04、ENG-07、ENG-08）本轮关闭；FUNC-08 按条件执行；其余外部阻塞/需评审项如实保留并给出解除判据。
2. 全量后端测试不再产生活跃通知副作用、无 `@Disabled` skip；前端具备可重复执行的 `npm run test`；构建/启动/回归不退化。
3. 交付**受版本管理的唯一有效上线检查单**（含必填环境变量全表、发布/回滚顺序、FUNC-01～07/10 解除判据），替换指向被忽略 `target/` 的旧口径。
4. 交付证据归档脚本与受版本管理索引，`mvn clean` 不再造成证据断链。
5. 文档回写：漏洞清单 v1.17→**v1.18**、根 plan v3.10.6→**v3.10.7**、README、本轮三件套落盘。

---

## 2. 可测门禁（G-DEF）

| 门禁 | 判据（可测） | 证据形式 |
| --- | --- | --- |
| **G-DEF-1** ENG-01 测试治理 | `CosManagerTest` 去掉 `@Disabled` 并改 Mockito 通过，全量 surefire skip **0**；`mvn test` 前后 `SELECT COUNT(*) FROM notification WHERE deleteTime IS NULL` 均为 361（不新增活跃行），测试新增行均已逻辑删除残留 0；全量 0 Fail / 0 Err | surefire 汇总、测试前后 SQL 对账输出 |
| **G-DEF-2** ENG-02 前端测试 | `caspUniapp/package.json` 含 `test` 脚本与 `vitest` devDep；`tests/unit/` 用例 ≥20 且 `npm run test` EXIT=0；`npm run type-check`、`build:h5`、`build:mp-weixin` 均 EXIT=0 | 测试输出、构建输出摘要 |
| **G-DEF-3** ENG-03 启动守卫 | `ProdStartupGuardTest` 全部通过（非 prod 跳过 / prod 缺任一 DB 变量抛 `IllegalStateException` / prod 齐全通过）；`WxMiniConfig` 无 `CASP_DB_` 引用；既有 `WxMiniAuthServiceTest` 等回归通过 | 定向测试输出、grep 计数 |
| **G-DEF-4** ENG-04 ES 依赖移除 | `grep -i "elasticsearch\|CASP_ES"` 对 `pom.xml`、`src/main`、`src/test` 命中 0；`mvn dependency:tree` 无 elasticsearch；全量测试与 `package` 通过；dev 启动 `Started`、ERROR 0、api-docs 68 键、分类接口 `code=0` | grep 输出、dependency:tree 摘要、启动日志与 HTTP 响应 |
| **G-DEF-5** ENG-07 证据归档 | `scripts/archive-evidence.ps1` 执行成功；归档目录 `MANIFEST.sha256` 校验一致；`doc/evidence/INDEX.md` 落盘并指向归档位置；敏感命中文件均列入 `SENSITIVE.txt` 未复制，未处理命中 0 | 归档目录清单、MANIFEST 校验输出、索引文件 |
| **G-DEF-6** ENG-08 检查单口径 | `doc/release/release-checklist.md` 落盘且含：68 端点 / 68 键 / 20 页 / RBAC 四角色 / 环境变量全表 / 发布顺序 / 回滚顺序 / FUNC-01～07、10 解除判据 / ENG-05/06 登记；README 指向新检查单（不再把 target 路径当唯一有效口径）；旧口径（67 键、CORS `*`、主包 11 页）仅以历史说明出现 | 文件内容核对、grep |
| **G-DEF-7** FUNC 本地项 | FUNC-09：`mp-weixin.appid` 与构建产物 `project.config.json` 一致、顶层 appid 不改；FUNC-08：产出模拟器 20 页证据或登记边界；FUNC-10：凭据复扫 0 泄漏（命中逐条判定并记录） | 构建产物、`target/def-http/T-FUNC08-*` 或边界登记、复扫输出 |
| **G-DEF-8** 文档回写与环境 | 漏洞清单 v1.18（ENG-01 拆分 + 新增 ENG-09 + 关闭 6 项 + 未关闭数 18→13 或 12）；根 plan v3.10.7（表头/§2.1/§2.2/§2.4/§7/§10/§11/§12）；三件套落盘；零 DDL、零物理删除；`operation_log` 只增（记录前后行数）；Redis DB2=0；8112 已停；MySQL/Redis 存活 | 文档回写 grep、SQL 对账、清理输出 |

---

## 3. 现状核对结论（实测，2026-12-27 20:5x）

| 项 | 事实与证据 |
| --- | --- |
| 漏洞清单 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) v1.17：未关闭 18（低 8：ENG-01～08；发布前置/未完成 10：FUNC-01～10）；§2 安全无未关闭、§4 业务无未关闭；头部代码基线仍写根 plan v3.10.1（已滞后于 v3.10.6） |
| Git | 分支 `feature/p0-baseline`，HEAD `7794799`（`feat(rbac): 实现 user/host/admin/ban 角色权限体系与全局角色校验中间件`），工作区 clean |
| 后端测试 | `src/test/java` 42 个测试类；`CosManagerTest` `@Disabled`（全量 1 skip）；全部 `@SpringBootTest` 直连本机 MySQL/Redis，无 `src/test/resources`、无 `@ActiveProfiles`；`pom.xml` 测试依赖仅 `spring-boot-starter-test`（含 mockito） |
| DB 实测（只读） | `user=11`（活跃）、`activity=15`（活跃）、`notification=361`（活跃）、`operation_log=329`；`operation_log` 无 `deleteTime`（只追加） |
| 前端 | [package.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/package.json) 无 test 脚本/无 vitest；`pages.json` 主包 9 页 + `pages-admin` 11 页 = **20** 页；[manifest.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/manifest.json) 顶层 `appid` 空、`mp-weixin.appid=wxb777aa786d0e9363`；[.env.production](file:///d:/Code/campus-activity-service-platform/caspUniapp/.env.production) 仍为占位域名；[wx-login/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/wx-login/index.vue#L26) 手机号入口 `v-if="false"` |
| 后端配置 | `pom.xml` L54-58 含 ES starter；`application.yml` L41-46 注释 ES 块；`application-prod.yml` L22-25、`application-test.yml` L21-24 含 `spring.elasticsearch`/`CASP_ES_*`；`src/main/java` 无 ES 引用；`WxMiniConfig` L40-47 混入 DB env fail-fast |
| 证据与检查单 | `target/` 下 40+ 证据/备份目录（`bus01~04-http`、`sec1~10-http`、`core-http`、`rbac-http`、`*-backup`、`fx-http` 等）；`.gitignore` L5/L68 忽略 `target/`；唯一检查单 `target/fx-http/F6-release-checklist.md`（16,998 B）未受版本管理，README L37 指向该路径 |
| 环境 | 本机 MySQL 8.0.46/Redis 存活，只读可用 `mysql --login-path=casp casp_db`；JDK Corretto 1.8.0_514；微信开发者工具 CLI 是否存在待 build 检测 |

---

## 4. 方案设计

### 4.1 测试治理（ENG-01，D-2）

- **`CosManagerTest` 重写**：使用 `@ExtendWith(MockitoExtension.class)`，`@Mock COSClient`、`@Mock CosClientConfig`、`@InjectMocks CosManager`；用例 1：`putObject("k", "/tmp/a.txt")` 断言 `putObjectRequest.getBucketName()=mockBucket`、key、file 并返回 mock `PutObjectResult`；用例 2：`putObject("k", new File(...))` 同上；不加载 Spring、不访问 COS。
- **`NotificationSideEffectCleanupListener`**（新增，测试源）：实现 `org.springframework.test.context.TestExecutionListener`：
  - `beforeTestClass(TestContext)`：从 `testContext.getApplicationContext().getBean(DataSource.class)` 取连接，记录 `SELECT COALESCE(MAX(id),0) FROM notification` 存入静态 `Map<Class<?>, Long>`；
  - `afterTestClass(TestContext)`：取基线，执行 `UPDATE notification SET deleteTime = NOW() WHERE id > ? AND deleteTime IS NULL`，记录清理行数日志（不打印数据内容）；异常仅记 warn 不覆盖测试结果；
  - 仅作用于 Spring 测试（纯单测不触发），仅在类级别清理（保留类内用例间状态），只删本轮该类新增行，历史 361 行不动。
- **注册**：`src/test/resources/META-INF/spring.factories`：
  `org.springframework.test.context.TestExecutionListener=com.yupi.springbootinit.support.NotificationSideEffectCleanupListener`
- **拆分登记**：漏洞清单新增 **ENG-09（低）**：测试对 MySQL/Redis 的强依赖与 CI 化评估（H2/Testcontainers），本轮不做。

### 4.2 前端自动化测试（ENG-02，D-3）

- `caspUniapp/package.json`：`devDependencies` 增 `"vitest": "<与 vite5 兼容的锁定版本>"`；`scripts` 增 `"test": "vitest run"`；`package-lock.json` 同步。
- `caspUniapp/vitest.config.ts`：`resolve.alias { '@': path.resolve(__dirname, 'src') }`、`test.environment='node'`、`test.include=['tests/unit/**/*.spec.ts']`。
- `caspUniapp/tests/unit/`：
  - `http.spec.ts`：以 `vi.stubGlobal('uni', {...})` mock `request/getStorageSync/removeStorageSync`；覆盖 `code=0` 解包、业务码抛 `ApiError`、HTTP 403/401 且 body 含数字 `code` 按业务码解析、`40100` 清 token、非 JSON/网络错误 → `ApiError(-1)`、`X-Login-Token` 注入；
  - `format.spec.ts`：`userRoleText` 四角色（含 `host`→活动发起人）、学分类型 5 值、状态/空值 `-`；
  - `auth.spec.ts`：40100/40101/40330/40331/40337 分码处理；
  - 用例总数 ≥20，全绿；不改 `src` 业务代码与受保护文件。

### 4.3 生产启动守卫抽取（ENG-03，D-4）

- 新增 `src/main/java/com/yupi/springbootinit/config/ProdStartupGuard.java`：

```java
@Component
public class ProdStartupGuard {
    // @PostConstruct：仅 active profiles 含 prod 生效
    // CASP_DB_URL / CASP_DB_USERNAME / CASP_DB_PASSWORD 任一空白 → 抛中文 IllegalStateException（不打印值）
}
```

- `WxMiniConfig.wxMaService` 删除 DB 环境变量校验分支与 `Environment` 参数；保留 prod 禁 stub、prod 启小程序必须 appid/secret 校验。
- 新增 `src/test/java/com/yupi/springbootinit/config/ProdStartupGuardTest.java`（纯单测，用 `MockEnvironment`/`MockitoEnvironment` 或构造可测方法）：非 prod 跳过、prod 缺 URL/USERNAME/PASSWORD 分别抛异常、prod 齐全通过，≥4 用例。

### 4.4 移除 ES 依赖与配置（ENG-04，D-5）

- `pom.xml` 删除 `spring-boot-starter-data-elasticsearch`（L54-58）；
- `application.yml` 删除 L41-46 注释 ES 块；`application-prod.yml`、`application-test.yml` 删除 `spring.elasticsearch` 块；
- 不改其他配置；验收见 G-DEF-4。

### 4.5 证据归档（ENG-07，D-6）

- `scripts/archive-evidence.ps1`：
  - 参数 `-Dest`（默认 `d:\Code\campus-activity-service-platform-evidence\<yyyyMMdd-HHmmss>`）、`-IncludeBackup`（默认不含 `*-backup` 大 SQL）；
  - 复制 `target/*-http`、`target/surefire-reports/*.txt`（或汇总），跳过不存在目录；
  - 归档前敏感词扫描（如 `X-Login-Token:` 后跟非空值、`CASP_PHONE_KEY=` 字面量、`AppSecret`、`password=` 明文、真实手机号段等）；命中文件记录到 `SENSITIVE.txt` 且不复制；
  - 生成 `MANIFEST.sha256`（每文件 SHA256）与 `INDEX.md`（轮次/来源/文件数/时间/敏感剔除数）。
- 新增 `doc/evidence/INDEX.md`（受版本管理）：按轮次记录归档目录路径、关键证据文件名与校验和摘要、生成时间；不含敏感内容。
- 本轮执行一次归档并核对 MANIFEST。

### 4.6 受版本管理上线检查单（ENG-08 + FUNC 外部项，D-7）

新增 `doc/release/release-checklist.md`，章节：
1. **基线**：68 业务端点 / api-docs 68 键 / 20 页（主包 9 + pages-admin 11）/ RBAC 四角色（403+40300）/ 上传（三类 biz、魔数、8 位随机名、禁 svg）/ 手机号 AES-GCM（`v1:`）/ CORS 白名单 / 多实例 Redis 锁；
2. **必填环境变量全表**：`CASP_DB_URL/USERNAME/PASSWORD`、`REDIS_HOST/PORT/PASSWORD`、`CASP_CORS_ALLOWED_ORIGIN_PATTERNS`、`CASP_KNIFE4J_USERNAME/PASSWORD`、`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET/HOST`、`WX_MINI_APPID/SECRET`、`CASP_WX_ENABLED`、`CASP_PHONE_KEY`、`CASP_PHONE_KEY_OLD`（轮换期）等，标注缺失行为（fail-fast/拒绝启动/降级）；
3. **发布顺序**：备份 → `sql/patch_20261224_user_phone_encrypt.sql`（及 CORE patch 状态说明）→ 注入 `CASP_PHONE_KEY` → 新包 → `migration-mode=encrypt` 回填并校验无明文 → 验收；
4. **回滚顺序**：`migration-mode=decrypt` → 旧包 → 收窄列回滚补丁；
5. **外部前置解除判据**：FUNC-01（隐私协议 + 真机联调 + 放开入口）、FUNC-02（真实 COS 变量 + 正向上传）、FUNC-03（正式域名 + HTTPS + 重新构建）、FUNC-04（appid 归属 + 合法域名登记）、FUNC-05（真机导出打开）、FUNC-06（注入 CORS 白名单）、FUNC-07（注入 Knife4j 强凭据）、FUNC-08（20 页模拟器回归）、FUNC-09（manifest 平台配置确认）、FUNC-10（凭据零泄漏复扫 + 生产 env 注入）；
6. **登记**：ENG-05（`operation_log` 当前 329 行，保留期/归档表另立 DDL 评审）、ENG-06（夹具前缀规范与只读残留检测 SQL）、ENG-09（测试中间件依赖）；
7. **验收命令**：后端全量、前端 test/type-check/双端 build、启动冒烟、SQL 对账。
- `README.md` 更新：L37 等 target 检查单引用改为 `doc/release/release-checklist.md`，注明 `target/fx-http/F6-release-checklist.md` 为历史证据；补 `scripts/archive-evidence.ps1` 与前端 `npm run test` 说明。

### 4.7 FUNC-08 / FUNC-09 / FUNC-10 执行口径（D-8/D-9/D-10）

- FUNC-09：不改 `manifest.json` 顶层 `appid`；核对 `mp-weixin.appid` 与构建产物一致；在检查单登记 DCloud 顶层 appid 告警说明，状态保持未完成。
- FUNC-08：build 检测微信开发者工具 CLI；可用则重跑 20 页并留证关闭，否则登记边界保持未完成；可附 H5 20 页回归作辅助。
- FUNC-10：凭据复扫输出写入 build；生产 env 注入保持发布前置未关闭。

### 4.8 ENG-05 / ENG-06 登记（D-11）

- 不新增归档表/不建新库/不改数据源；检查单与 build 登记现状与建议；两项保持未关闭。

---

## 5. 改动面清单（精确到文件）

**新增（后端）**
- `src/main/java/com/yupi/springbootinit/config/ProdStartupGuard.java`
- `src/test/java/com/yupi/springbootinit/config/ProdStartupGuardTest.java`
- `src/test/java/com/yupi/springbootinit/support/NotificationSideEffectCleanupListener.java`
- `src/test/resources/META-INF/spring.factories`

**修改（后端）**
- `src/test/java/com/yupi/springbootinit/manager/CosManagerTest.java`（去 `@Disabled`，改 Mockito 单测）
- `src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java`（移除 DB env 校验与 `Environment` 参数）
- `pom.xml`（移除 ES starter）
- `src/main/resources/application.yml`、`application-prod.yml`、`application-test.yml`（移除 ES 配置块）

**新增（前端）**
- `caspUniapp/vitest.config.ts`
- `caspUniapp/tests/unit/http.spec.ts`、`format.spec.ts`、`auth.spec.ts`

**修改（前端）**
- `caspUniapp/package.json`（`test` 脚本 + `vitest` devDep）、`caspUniapp/package-lock.json`

**新增（脚本/文档）**
- `scripts/archive-evidence.ps1`
- `doc/evidence/INDEX.md`
- `doc/release/release-checklist.md`

**修改（文档）**
- `README.md`（检查单指针、测试命令、证据归档说明）
- `当前项目漏洞或缺陷.md`（build 阶段回写 v1.18：ENG-01 拆分/新增 ENG-09/关闭 6 项/未关闭数与建议顺序）
- `plan.md`（build 阶段回写 v3.10.7）
- 本轮三件套：`doc/2026-12-27/DEFECT-closeout-20-52-04-plan.md / -task.md / -build.md`

**不改**：`ErrorCode`、`GlobalExceptionHandler`、`RoleAccess*`、`sql/*`（含 `create_table.sql`）、前端 `src` 业务代码与受保护文件（`api/**`、`generated`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录/探针页）、`application.yml` 业务配置、`caspUniapp/src/manifest.json`（D-8）。

---

## 6. 数据与 SQL 口径

- **零 DDL、零物理删除**：不执行 `sql/create_table.sql`、不执行任何 `ALTER/TRUNCATE/DELETE`。
- **测试夹具**：统一 `def` 前缀（如需要），清理仅逻辑删除并复扫残留 0。
- **通知副作用清理**：仅 `UPDATE notification SET deleteTime = NOW() WHERE id > <class baseline> AND deleteTime IS NULL`；历史活跃 361 行不动。
- **`operation_log` 只增**：记录本轮前后行数（当前 329）与新增条数，不物理删。
- **只读对账 SQL**：

```sql
SELECT COUNT(*) FROM notification WHERE deleteTime IS NULL;
SELECT COALESCE(MAX(id),0) FROM notification;
SELECT COUNT(*) FROM user WHERE userAccount LIKE 'def%' AND deleteTime IS NULL;
SELECT COUNT(*) FROM operation_log;
```

- **备份**：若本轮需要写库前取证，`mysqldump --login-path=casp casp_db` → `target/def-backup/casp_db-<yyyyMMdd-HHmmss>.sql`（记录大小/SHA256）；归档到仓库外，不提交 Git。

---

## 7. 测试与取证计划

### 7.1 新增自动化测试矩阵

| 用例 | 覆盖 |
| --- | --- |
| `ProdStartupGuardTest` ≥4 | 非 prod 跳过；prod 缺 `CASP_DB_URL`/`USERNAME`/`PASSWORD` 抛 `IllegalStateException`；prod 齐全通过 |
| `CosManagerTest` 2 | 字符串路径与 `File` 两种 `putObject` 的 bucket/key/File 透传与返回值（Mockito，无 Spring/网络） |
| 既有全量 245 + 新增 | 0 Fail / 0 Err，skip 0；测试前后 `notification` 活跃 361→361 |
| Vitest ≥20 | `http.ts`（解包/业务码/403/401/40100 清 token/网络异常/token 注入）、`format.ts`（角色含 host/学分 5 值/状态）、`auth.ts`（分码） |

### 7.2 Build 执行顺序（Task 阶段细化）

1. 基线采集：只读 SQL 记录 `notification` 361 / `operation_log` 329 / 夹具残留 0；如需写库前 `mysqldump` 备份到 `target/def-backup/`。
2. 后端编码：ENG-03（`ProdStartupGuard` + `WxMiniConfig`）→ ENG-04（pom/yml 去 ES）→ ENG-01（`CosManagerTest` 重写 + `NotificationSideEffectCleanupListener` + `spring.factories`）。
3. 后端验证：定向 `mvnw.cmd test -Dtest='ProdStartupGuardTest,CosManagerTest'` → 全量 `mvnw.cmd test`（记录 surefire 汇总、skip=0、通知前后对账）→ `mvnw.cmd package -DskipTests` → dev 启动冒烟（端口 8112，日志 `target/def-app.log`：`Started`、ERROR 0、api-docs 68 键、`/activityCategory/list` `code=0`）→ 停 8112。
4. 前端：加 `vitest` devDep 与用例 → `npm install` → `npm run test` → `npm run type-check` → `npm run build:h5` → `npm run build:mp-weixin`（核对产物 `project.config.json` appid 与 `mp-weixin.appid` 一致、记录 appid 告警口径）。
5. FUNC-10 凭据复扫；FUNC-08 检测微信开发者工具 CLI，可用则重跑 20 页留证（`target/def-http/T-FUNC08-*`），不可用则登记边界。
6. 证据归档：`powershell -File scripts/archive-evidence.ps1` → 校验 MANIFEST → 写 `doc/evidence/INDEX.md`。
7. 清理与对账：测试新增通知/夹具逻辑删除残留 0；Redis DB2=0（精确 DEL）；8112 释放；MySQL/Redis 存活；`operation_log` 前后行数只增。
8. 文档：`doc/release/release-checklist.md`、README、漏洞清单 v1.18、根 plan v3.10.7、build 三件套。

### 7.3 未验证边界声明（预计）

- FUNC-01～07 依赖账号方凭据/域名/真机，本轮不可关闭；FUNC-09 待账号方确认；FUNC-10 生产注入属上线执行项。
- FUNC-08 取决于本机微信开发者工具可用性，不可用则保持未完成。
- ENG-05/ENG-06 需 DDL/环境隔离评审，保持未关闭；ENG-09（测试中间件依赖）保留。
- 全量测试仍依赖本机 MySQL/Redis（本轮不迁移）。

---

## 8. 风险与回滚

| 风险 | 缓解 |
| --- | --- |
| 全局 `TestExecutionListener` 误删历史通知 | 仅 `id > class baseline AND deleteTime IS NULL` 条件更新；类级清理保留类内状态；测试前后对账 361；异常只记 warn 不覆盖断言 |
| 清理扩展影响既有测试断言（类间依赖通知） | 先全量回归；若某类断言跨类依赖通知，登记 `DV-DEF-NN` 并调整清理粒度（不改业务代码） |
| 移除 ES 依赖影响启动/装配 | grep 0 引用 + 全量测试 + 启动冒烟 api-docs 68 键 |
| `ProdStartupGuard` 迁移改变 prod 启动行为 | 校验项与文案与 `WxMiniConfig` 原逻辑等价；单测覆盖 prod/非 prod；dev 不受影响 |
| 新增 vitest devDep 影响构建 | 仅 devDependencies，锁定版本；锁文件同步；type-check/双端 build 复验 |
| 归档脚本复制敏感证据 | 归档前敏感词扫描，命中文件剔除并列入 `SENSITIVE.txt`；归档目录在仓库外、不提交 |
| FUNC-08 无法执行被误判关闭 | 仅在产出 20 页证据时关闭；否则保持未完成并登记边界 |
| 回滚 | 代码 `git checkout -- <修改文件>` + 删除本轮新增文件；依赖 `git checkout -- pom.xml caspUniapp/package.json caspUniapp/package-lock.json`；DB 零 DDL 无需回滚；测试逻辑删除行无需恢复 |

---

## 9. 不在本轮范围

- 外部前置实际操作（COS 凭据、微信 appid/隐私协议/合法域名、生产域名、生产环境变量注入、真机联调与真机导出）。
- `operation_log` 归档表/冷表 DDL、测试库与演示库物理分离（ENG-05/ENG-06）。
- H2/Testcontainers 测试隔离迁移（ENG-09）。
- 新增业务功能/接口/错误码、前端页面功能改动、`api/generated` 重生成、受保护前端文件修改。
- `git commit` / `push`（除非用户明确要求）。

---

## 10. 验收命令（速查）

```powershell
# 后端定向 + 全量（新 shell 先设置 JAVA_HOME）
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
.\mvnw.cmd test -Dtest='ProdStartupGuardTest,CosManagerTest'
.\mvnw.cmd test
.\mvnw.cmd package -DskipTests

# 前端
cd caspUniapp; npm run test; npm run type-check; npm run build:h5; npm run build:mp-weixin

# 证据归档
powershell -File scripts\archive-evidence.ps1

# 只读对账
& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" --login-path=casp casp_db -e "SELECT COUNT(*) FROM notification WHERE deleteTime IS NULL; SELECT COUNT(*) FROM operation_log;"
```
