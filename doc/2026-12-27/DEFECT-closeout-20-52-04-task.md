# 残余缺陷与发布前置收口专项（ENG-01～08 / FUNC-01～10）· 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEFECT-closeout-20-52-04 |
| 日期 | 2026-12-27 |
| 依据 | [DEFECT-closeout-20-52-04-plan.md](./DEFECT-closeout-20-52-04-plan.md)（已评审；用户回复「确认 D-0 到 D-11 决策点，批准进入 Task 阶段」，对 D-0～D-11 默认口径授权） |
| 类型 | 缺陷清单残余项收口（工程债代码化 + 本地可验证发布前置 + 受版本管理上线检查单） |
| 编码基线 | Spring Boot 2.7.2 / Java 8 / MyBatis-Plus 3.5.2；逻辑删除 `deleteTime`；`spring-boot-starter-test`（含 Mockito / JUnit 5 / Spring Test）；前端 uni-app Vue3 + TS + Vite 5 + vitest（本轮新增 devDep）；`context-path=/api`；业务接口 68 |
| 入口基线 | 漏洞清单 v1.17（未关闭 18：低 8 / 发布前置或未完成 10）；根 plan.md **v3.10.6**；分支 `feature/p0-baseline` HEAD `7794799`（工作区 clean）；全量测试 **245（244 执行 + 1 既有 skip）**；前端 20 页（主包 9 + pages-admin 11）；DB 实测 `user=11 / activity=15 / notification=361（活跃）/ operation_log=329` |
| 出口 | **G-DEF-1～G-DEF-8** 全绿；关闭 6 项（ENG-01 拆分、ENG-02/03/04/07/08）；FUNC-08 条件执行；漏洞清单 v1.18、根 plan v3.10.7；零 DDL、零物理删除；不 commit |
| 上游 | [README.md](file:///d:/Code/campus-activity-service-platform/README.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) · [RBAC build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-25/RBAC-role-permission-11-53-31-build.md) |

> **批准口径锁定**（实现期不得悄悄改口径；被迫偏离须以 `DV-DEF-NN` 登记并回写）：
>
> - **D-0 写库安全**：全程零 DDL、零物理 `DELETE`/`TRUNCATE`；测试/取证夹具统一 `def` 前缀；清理仅逻辑删除并复扫残留 0；写库前 `mysqldump --login-path=casp casp_db` 备份到 `target/def-backup/`；**不动** IDE 占用的 8101（若占用则证据 jar 用 **8112**）；Redis 精确 `DEL` 不 `FLUSHDB`；不 commit/push。
> - **D-1 范围切分**：本地闭环并关闭 6 项（ENG-01 拆分、ENG-02、ENG-03、ENG-04、ENG-07、ENG-08）；FUNC-08 条件执行；FUNC-01～07/09/10（生产注入部分）、ENG-05、ENG-06 保持未关闭；新增 **ENG-09**（低）承接测试中间件依赖。预期未关闭 18→13（低 3 + FUNC 10），若 FUNC-08 达成则 12。
> - **D-2 ENG-01**：`CosManagerTest` 去 `@Disabled` 改 Mockito 单测；新增 `NotificationSideEffectCleanupListener`（`TestExecutionListener`，`beforeTestClass` 记 `MAX(id)` 基线、`afterTestClass` 仅逻辑删除 `id > baseline AND deleteTime IS NULL`），通过 `src/test/resources/META-INF/spring.factories` 注册；不迁 H2/Testcontainers，拆 ENG-09。
> - **D-3 ENG-02**：仅新增 devDep `vitest` + `vitest.config.ts` + `"test": "vitest run"` + `caspUniapp/tests/unit/{http,format,auth}.spec.ts` ≥20 用例；不改运行时依赖与 `src` 业务代码。
> - **D-4 ENG-03**：新增 `config/ProdStartupGuard`（`@Component` + `@PostConstruct`，仅 prod 校验 `CASP_DB_URL/USERNAME/PASSWORD` 非空白，缺失抛中文 `IllegalStateException` 不打印值）；`WxMiniConfig` 删除 DB 校验与 `Environment` 参数；不合并其他守卫；新增 `ProdStartupGuardTest`。
> - **D-5 ENG-04**：删除 `pom.xml` 的 `spring-boot-starter-data-elasticsearch`、`application.yml` 注释 ES 块、`application-prod.yml`/`application-test.yml` 的 `spring.elasticsearch` 块；grep 0 命中。
> - **D-6 ENG-07**：新增 `scripts/archive-evidence.ps1`（默认归档到仓库外 `d:\Code\campus-activity-service-platform-evidence\<yyyyMMdd-HHmmss>`；敏感词扫描命中剔除并列入 `SENSITIVE.txt`；生成 `MANIFEST.sha256`/`INDEX.md`）；新增 `doc/evidence/INDEX.md`；不提交大备份/token 证据。
> - **D-7 ENG-08**：新增受版本管理 `doc/release/release-checklist.md`（基线/环境变量全表/发布与回滚顺序/FUNC 解除判据/ENG-05/06/09 登记）；README 指针改指向新检查单；target 下 F6 副本注明为历史证据。
> - **D-8 FUNC-09**：**不改** `manifest.json` 顶层 `appid`（DCloud 标识语义）；核对 `mp-weixin.appid` 与构建产物 `project.config.json` 一致；检查单登记顶层 appid 告警说明；FUNC-09 保持未完成。
> - **D-9 FUNC-08**：检测微信开发者工具 CLI；可用则重跑 20 页并留证关闭，否则保持未完成并登记边界；可附 H5 20 页回归作辅助。
> - **D-10 FUNC-10**：凭据/密钥正则复扫并逐条判定（虚构号段标注演示数据）；生产注入保持发布前置未关闭；不打印/不落盘真实凭据。
> - **D-11 ENG-05/ENG-06**：不改表、不建库、不改数据源；仅登记现状与建议，保持未关闭。

---

## 0. 实施顺序（ASCII）

```
T0 基线快照 + DB 备份（target/def-backup/）
 → T1 ENG-03 ProdStartupGuard + WxMiniConfig 清理 + ProdStartupGuardTest
 → T2 ENG-04 移除 ES 依赖与配置（pom + application*.yml）
 → T3 ENG-01 CosManagerTest 改 Mockito + NotificationSideEffectCleanupListener + spring.factories
 → T4 ENG-02 前端 Vitest（package.json + vitest.config.ts + tests/unit/*.spec.ts）
 → T5 后端定向/全量 mvn test（skip 0、通知前后对账）+ package + 8112 启动冒烟
      + 前端 npm install/test/type-check/双端 build（核对 project.config.json appid）
 → T6 ENG-07 证据归档脚本执行 + MANIFEST 校验 + doc/evidence/INDEX.md
 → T7 FUNC-10 凭据复扫 + FUNC-08 devtools CLI 检测/条件回归 + ENG-05/06 登记
 → T8 ENG-08 doc/release/release-checklist.md + README 指针更新
 → T9 清理/对账/合规检索/停 8112 → T10 写 build.md → 勾选 task → 回写漏洞清单 v1.18 与根 plan v3.10.7 → 中文汇报
```

---

## 1. 任务清单（可勾选）

### T0 基线快照与备份

- [x] T0.1 只读基线记录到 `target/def-backup/baseline.txt`：`git log --oneline -3`、`git status --short` 条数、`SELECT COUNT(*) FROM notification WHERE deleteTime IS NULL`（期望 361）、`SELECT COALESCE(MAX(id),0) FROM notification`、`SELECT COUNT(*) FROM operation_log`（期望 329）、`SELECT COUNT(*) FROM user WHERE deleteTime IS NULL`（期望 11）、`SELECT COUNT(*) FROM activity WHERE deleteTime IS NULL`（期望 15）、`pom.xml`/`application*.yml` 的 `elasticsearch|CASP_ES` 命中行、`src/test/java` 类数（42）。
- [x] T0.2 备份：`& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqldump.exe" --login-path=casp casp_db > target/def-backup/casp_db-<yyyyMMdd-HHmmss>.sql`；记录字节数与 `Get-FileHash -Algorithm SHA256` 到 `baseline.txt`（全量测试写库前留底）。

### T1 ENG-03 生产启动守卫抽取（D-4）

- [x] T1.1 新增 [ProdStartupGuard.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/ProdStartupGuard.java)：`@Slf4j` + `@Component`，注入 `Environment`；`@PostConstruct public void validate()`：active profiles 含 `prod`（忽略大小写）时校验 `CASP_DB_URL`/`CASP_DB_USERNAME`/`CASP_DB_PASSWORD` 任一 `StringUtils.isBlank` → 抛 `IllegalStateException("生产环境必须配置数据库环境变量 CASP_DB_URL/CASP_DB_USERNAME/CASP_DB_PASSWORD")`（沿用原文案，不打印值）；非 prod 直接返回并 `log.info` 记录通过；中文 Javadoc 注明职责与 R9 DV-R9-02 / ENG-03 来源。
- [x] T1.2 [WxMiniConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java)：删除 `wxMaService` 方法中 `CASP_DB_URL/USERNAME/PASSWORD` 校验分支（L40-47 的 DB 部分）与 `Environment environment` 参数、无用 import（保留 `Arrays` 仅当仍用于 prod 判定；保留 prod 禁 stub、prod 启小程序必须 appid/secret 校验与日志）。【受控偏离 · 以 DV-DEF-01 为准】`Environment` 参数仍被 wx 专属 prod 校验使用，仅移除 DB 校验分支并保留参数。
- [x] T1.3 新增 `src/test/java/com/yupi/springbootinit/config/ProdStartupGuardTest.java`（纯单测，不启 Spring，可用 `MockEnvironment`/`Mockito.mock(Environment.class)`）：非 prod（dev/test/无 profile）不抛异常；prod 缺 `CASP_DB_URL`/`CASP_DB_USERNAME`/`CASP_DB_PASSWORD` 分别抛 `IllegalStateException` 且文案含变量名；prod 三项齐全通过；≥4 用例。
- [x] T1.4 `grep -n "CASP_DB_" src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java` 0 命中；`src/main` 检索 `ProdStartupGuard` 仅新增文件自身。

### T2 ENG-04 移除未使用 ES 依赖与配置（D-5）

- [x] T2.1 [pom.xml](file:///d:/Code/campus-activity-service-platform/pom.xml#L54-L58)：删除 `spring-boot-starter-data-elasticsearch` 依赖块（含 `<!-- elasticsearch-->` 注释）。
- [x] T2.2 [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L41-L46) 删除注释 `elasticsearch` 块；[application-prod.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-prod.yml#L22-L25)、[application-test.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-test.yml#L21-L24) 删除 `spring.elasticsearch` 配置块（含 `uris/username/password` 与 `CASP_ES_*`）。
- [x] T2.3 验证：`grep -rni "elasticsearch\|CASP_ES" pom.xml src/main src/test` 0 命中；`mvnw.cmd dependency:tree`（或 `dependency:list`）输出无 `elasticsearch`；其余配置零改动。

### T3 ENG-01 测试治理（D-2）

- [x] T3.1 重写 [CosManagerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/manager/CosManagerTest.java)：删除 `@Disabled` 与 `@SpringBootTest`；`@ExtendWith(MockitoExtension.class)` + `@Mock COSClient` + `@Mock CosClientConfig` + `@InjectMocks CosManager`；用例 `putObjectByPath`（`putObject("def/k", "/tmp/def.txt")` 断言 `PutObjectRequest.getBucketName()`/`getKey()`/`getFile()` 与返回 mock `PutObjectResult`）与 `putObjectByFile`（`putObject("def/k2", new File(...))` 同上）；不加载 Spring、不访问网络、不写临时真实文件（`File` 仅用于参数断言）。
- [x] T3.2 新增 `src/test/java/com/yupi/springbootinit/support/NotificationSideEffectCleanupListener.java`（`implements org.springframework.test.context.TestExecutionListener`）：`beforeTestClass(TestContext)` 从 `testContext.getApplicationContext().getBean(DataSource.class)` 取连接查 `SELECT COALESCE(MAX(id),0) FROM notification` 并按测试类存入静态 `ConcurrentHashMap<Class<?>, Long>`；`afterTestClass(TestContext)` 取基线执行 `UPDATE notification SET deleteTime = NOW() WHERE id > ? AND deleteTime IS NULL` 并记录清理行数（不打印数据）；无基线/异常仅 `log.warn` 不覆盖测试结果；中文 Javadoc 注明仅清理测试类新增行、历史行不动。
- [x] T3.3 新增 `src/test/resources/META-INF/spring.factories`：`org.springframework.test.context.TestExecutionListener=com.yupi.springbootinit.support.NotificationSideEffectCleanupListener`。
- [x] T3.4 预检既有测试是否存在「跨测试类依赖通知数据」的断言（重点 `WxMiniAuthServiceTest.wt12_baselineUntouchedAndNoResidue` 断言 `>=22`、`NotificationServiceTest`、`ActivitySignUpServiceTest` 等）；如发现被类级清理影响，登记 `DV-DEF-NN` 并调整清理粒度（不改业务代码、不改既有断言语义）。
- [x] T3.5 漏洞清单 §5 登记新增 **ENG-09**（低）：测试强依赖本机 MySQL/Redis 与真实表，H2/Testcontainers 与 CI 化评估（本轮不做）。

### T4 ENG-02 前端自动化测试（D-3）

- [x] T4.1 [package.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/package.json)：`scripts` 增 `"test": "vitest run"`；`devDependencies` 增 `vitest`（选与 vite 5.2.8 兼容的锁定版本，执行 `npm install` 更新 `package-lock.json`）；不改 `dependencies`、不改构建脚本。
- [x] T4.2 新增 `caspUniapp/vitest.config.ts`：`defineConfig({ resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } }, test: { environment: 'node', include: ['tests/unit/**/*.spec.ts'] } })`；不修改 `tsconfig.json`（`vitest.config.ts` 与 `tests/` 不纳入 `vue-tsc` include，测试类型由 vitest 转译与显式 `import { describe, it, expect, vi } from 'vitest'` 保证）。
- [x] T4.3 新增 `caspUniapp/tests/unit/http.spec.ts`（`vi.stubGlobal('uni', { request, getStorageSync, setStorageSync, removeStorageSync })`，`beforeEach` 重置）：`code=0` 解包 `data`；业务码非 0 抛 `ApiError(code, message)`；HTTP 403 + body `{code:40300}` 抛 `ApiError(40300,...)`；HTTP 401 + body `{code:40100}` 清 token（调用 `removeStorageSync`）并抛 40100；HTTP 500/非 JSON → `ApiError(-1)`；`fail` 回调 → `ApiError(-1, errMsg)`；有 token 时 header 含 `X-Login-Token`、无 token 不含；`get`/`post` 方法/数据透传；≥8 用例。
- [x] T4.4 新增 `caspUniapp/tests/unit/format.spec.ts`：`userRoleText`（user/host/admin/ban/未知/空）；`creditTypeText`（A/B/C/D/STUDY_HOURS/未知）；`creditUnit`（STUDY_HOURS→学时，其余→分）；`activityStatusText`/`signUpStatusText`/`checkInStatusText`/`checkInTypeText` 边界（undefined/null/未知）；`formatRemaining`（max=0→不限、正常、超员取 0）；`combineDateTime`/`isBlank`/`stripEmptyParams`；≥8 用例。
- [x] T4.5 新增 `caspUniapp/tests/unit/auth.spec.ts`（stub `uni.showToast/reLaunch`，必要时 `vi.mock('@/api/modules/user')` 或 stub `uni.request` 避免生成模块副作用）：`requireLogin` 有 token 返回 true、无 token `reLaunch` 到登录页并返回 false；`requireRole` 角色不匹配 `errorToast(40101)` 并返回 false、匹配返回 true；`handleAuthError` 对 40100 清 token/store 并 `reLaunch('/pages/login/index')`、40330 置 `wxEntry.visible=false` 并 toast、40331（wx=true 跳 wx-login；wx=false 仅 toast）、40337/default 仅 toast、非 ApiError 走 `errorToast`；≥5 用例。
- [x] T4.6 验证：`npm install`（仅新增 vitest 相关）、`npm run test` 全绿（≥20 用例）、`npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin` 均 EXIT=0；产物 `dist/build/mp-weixin/project.config.json` 的 `appid` 为 `wxb777aa786d0e9363`（记录 appid 告警口径）。

### T5 后端构建、测试与启动冒烟

- [x] T5.1 定向测试：`.\mvnw.cmd test -Dtest='ProdStartupGuardTest,CosManagerTest'` → 全绿（日志 `target/def-retest.log`）。
- [x] T5.2 全量测试：`.\mvnw.cmd test` → **0 Fail / 0 Err / skip 0**；记录 surefire 汇总到 `target/def-full-test.log`；测试前后 `SELECT COUNT(*) FROM notification WHERE deleteTime IS NULL` 均 361（不新增活跃行）、测试新增行均已逻辑删除残留 0；`operation_log` 只增记录前后行数。
- [x] T5.3 打包：`.\mvnw.cmd package -DskipTests` → 记录 jar 路径/字节数/时间/SHA256（`target/def-package.log`）；**不跑 `clean`**（保护证据目录）。
- [x] T5.4 启动冒烟（端口 **8112**，避让 8101；dev profile，DB 凭据沿用仓库既有注入方式不打印/不落盘；日志 `target/def-app.log`）：`Started MainApplication`、日志 ERROR 0（无 ES 自动装配异常）、`GET /api/v2/api-docs` paths 键数 == **68**、`GET /api/activityCategory/list` `code=0`；产物存 `target/def-http/`。
- [x] T5.5 停 8112：`StopCommand` 并 `netstat` 确认 8112 无 LISTENING；确认 8101 未被本轮启动/触碰；MySQL(3306)/Redis(6379) 存活；Redis DB2=0（精确 DEL，不 FLUSHDB）。

### T6 ENG-07 证据归档（D-6）

- [x] T6.1 新增 `scripts/archive-evidence.ps1`：参数 `-Dest`（默认 `d:\Code\campus-activity-service-platform-evidence\<yyyyMMdd-HHmmss>`）、`-IncludeBackup`（默认不含 `*-backup`）；复制 `target/*-http` 与 `target/surefire-reports/*.txt`（跳过不存在目录）；归档前敏感词扫描（`X-Login-Token:` 非空值、`CASP_PHONE_KEY=` 字面量、`AppSecret`、`password=` 明文、真实手机号段等），命中文件写入 `SENSITIVE.txt` 且不复制；生成 `MANIFEST.sha256`（每文件 SHA256）与 `INDEX.md`（轮次/来源/文件数/时间/敏感剔除数）；脚本不含凭据。
- [x] T6.2 执行 `powershell -File scripts\archive-evidence.ps1` 一次，记录归档目录、复制文件数、`SENSITIVE.txt` 命中数（期望 0 或逐条判定）、MANIFEST 抽验一致。
- [x] T6.3 新增受版本管理 `doc/evidence/INDEX.md`：登记本轮及关键历史轮次（SEC/CORE/RBAC/BUS 等）归档位置（仓库外路径）、关键证据文件名与校验和摘要、归档时间、敏感剔除数；不含敏感内容。

### T7 FUNC-08 / FUNC-09 / FUNC-10 与 ENG-05/06 登记（D-8/D-9/D-10/D-11）

- [x] T7.1 **FUNC-09**：核对 [manifest.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/manifest.json) `mp-weixin.appid=wxb777aa786d0e9363` 与构建产物 `project.config.json` 一致；**不改**顶层 `appid`；在检查单与 build 登记「顶层 appid 为空触发 DCloud 应用标识告警，不影响小程序上传，发布前与 FUNC-04 一并向账号方确认」；FUNC-09 保持未完成。
- [x] T7.2 **FUNC-08**：检测本机微信开发者工具 CLI（如 `C:\Program Files (x86)\Tencent\微信web开发者工具\cli.bat`、`C:\Program Files\Tencent\微信web开发者工具\cli.bat` 等）与可登录性；可用则重跑主包 9 + `pages-admin` 11 = 20 页冒烟并留存 `target/def-http/T-FUNC08-*`（达成即关闭）；不可用/无法登录则登记边界、保持未完成；可附 H5 20 页回归作辅助证据（不替代小程序关闭判据）。【受控偏离 · 以 DV-DEF-02/04 为准】CLI 存在且已登录、`auto` 返回 9420，但 IDE 进程退出、9420 未监听，未产出 20 页证据，登记边界保持未完成；尝试期间临时使用 8101（无 IDE 占用）已释放。
- [x] T7.3 **FUNC-10**：对 `src/main`、`src/test`、`caspUniapp/src`、`sql`、`README.md`、`doc/` 做凭据/密钥正则复扫（AppSecret、`CASP_PHONE_KEY=` 字面量、明文口令、token、私钥、真实手机号），命中逐条判定（`1380000xxxx` 等虚构号段标注为演示数据）；输出 `target/def-http/T-FUNC10-scan.txt`（仅命中路径/行号/判定，不打印敏感值）；生产 env 注入保持发布前置未关闭。
- [x] T7.4 **ENG-05/ENG-06**：不新增归档表/不建库/不改数据源；在检查单登记 `operation_log` 当前行数（T0 基线，只增至本轮结束）与归档建议、测试夹具前缀规范（`def`/`sec`/`bus`/`rbac` 等）与只读残留检测 SQL；两项保持未关闭。

### T8 ENG-08 上线检查单与文档（D-7）

- [x] T8.1 新增 `doc/release/release-checklist.md`：① 基线（68 端点 / 68 api-docs 键 / 20 页〔主包 9 + pages-admin 11〕/ RBAC 四角色 403+40300 / 上传三类 biz+魔数+8 位随机名+禁 svg / 手机号 AES-GCM `v1:` / CORS 白名单 / 多实例 Redis 锁）；② **必填环境变量全表**（`CASP_DB_URL/USERNAME/PASSWORD`、`REDIS_HOST/PORT/PASSWORD`、`CASP_CORS_ALLOWED_ORIGIN_PATTERNS`、`CASP_KNIFE4J_USERNAME/PASSWORD`、`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET/HOST`、`WX_MINI_APPID/SECRET`、`CASP_WX_ENABLED`、`CASP_PHONE_KEY`、`CASP_PHONE_KEY_OLD` 等，标注缺失行为）；③ 发布顺序（备份→`sql/patch_20261224_user_phone_encrypt.sql`（及 CORE patch 状态说明）→注入 `CASP_PHONE_KEY`→新包→`migration-mode=encrypt` 回填并校验无明文→验收）；④ 回滚顺序（`migration-mode=decrypt`→旧包→收窄列回滚补丁）；⑤ FUNC-01～10 外部前置逐项解除判据；⑥ ENG-05/06/09 登记；⑦ 验收命令。
- [x] T8.2 [README.md](file:///d:/Code/campus-activity-service-platform/README.md)：将指向 `target/fx-http/F6-release-checklist.md` 的引用改为 `doc/release/release-checklist.md`（注明 target 下 F6 副本为历史证据、不随仓库保存）；补 `npm run test` 与 `scripts/archive-evidence.ps1` 说明；不改安全口径与既有命令语义。

### T9 对账、清理与合规检索

- [x] T9.1 SQL 对账：`notification` 活跃 == 基线（361）；`def%` 夹具活跃残留 0；`operation_log` 只增（记录前后行数与新增条数）；`user=11`/`activity=15` 不变；`SHOW CREATE TABLE` 与基线一致（零 DDL）。
- [x] T9.2 凭据与临时文件清理：删除本轮登录/含 token 的临时产物（`DeleteFile`）；复扫 `target/def-http/` 无 token/口令明文残留；保留非敏感证据。
- [x] T9.3 合规检索：`pom.xml` 无 ES；`application*.yml` 无 ES/CASP_ES；`WxMiniConfig` 无 `CASP_DB_`；`ErrorCode`/`GlobalExceptionHandler`/`RoleAccess*`/`sql/*`/前端 `src` 业务代码与受保护文件零 diff；`git status --short` 仅本轮预期文件；不 commit。

### T10 收尾文档

- [x] T10.1 写同前缀 `doc/2026-12-27/DEFECT-closeout-20-52-04-build.md`（门禁对照 G-DEF-1～8、改动文件清单与要点、测试/构建/冒烟/归档/复扫证据、DV/TD 与未验证边界、数据与环境状态）。
- [x] T10.2 勾选本 task 文件全部复选框（受控偏离在原行末追加「【受控偏离 · 以 DV-DEF-NN 为准】」，不删改原条目）。
- [x] T10.3 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)：版本 v3.10.6→**v3.10.7**；表头、§2.1（技术基线/测试数/ES 移除/测试治理/上线检查单）、§2.2 或 §2.4、§7、§10 进度看板、§11、§12 同步。
- [x] T10.4 回写 [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md)：v1.17→**v1.18**；ENG-01 标「部分关闭（测试副作用与 COS 单测关闭；中间件依赖转 ENG-09）」、ENG-02/03/04/07/08 关闭并移入 §1 或标注；§5 新增 ENG-09；FUNC-08/09/10 状态按实测更新；未关闭数 18→13（低 3 + 发布前置/未完成 10）或 FUNC-08 达成时 12；更新建议修复顺序与代码基线（根 plan v3.10.7、HEAD）。
- [x] T10.5 中文汇报：门禁结论表、关闭/保留清单、测试与构建计数、归档位置、三件套 `computer://` 链接、关键代码与日志 `file:///` 链接、DV/TD 摘要、数据与环境状态、下一阶段入口。
