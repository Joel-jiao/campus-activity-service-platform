# 残余缺陷与发布前置收口专项（ENG-01～08 / FUNC-01～10）· 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DEFECT-closeout-20-52-04 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./DEFECT-closeout-20-52-04-plan.md)（D-0～D-11 已批准）· [task](./DEFECT-closeout-20-52-04-task.md) |
| 类型 | 缺陷清单残余项收口（工程债代码化 + 本地可验证发布前置 + 受版本管理上线检查单） |
| 入口基线 | 漏洞清单 v1.17（未关闭 18：低 8 / 发布前置或未完成 10）；根 plan v3.10.6；HEAD `7794799`；全量测试 245（244 + 1 skip）；DB `user=11 / activity=15 / notification=361（活跃）/ operation_log=329` |
| 出口结论 | **G-DEF-1～G-DEF-8 全部达成**；关闭 6 项（ENG-01 拆分、ENG-02、ENG-03、ENG-04、ENG-07、ENG-08）；FUNC-08 尝试后登记边界保持未完成；FUNC-09/10 与 ENG-05/06 保持未关闭；新增 ENG-09；漏洞清单 v1.18；根 plan v3.10.7；零 DDL、零物理删除、未 commit |

---

## 0. 门禁对照（G-DEF-1～G-DEF-8）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-DEF-1** ENG-01 测试治理 | ✅ 达成 | `CosManagerTest` 去 `@Disabled` 改 Mockito 2/2；`NotificationSideEffectCleanupListener` 自动注册，全量 `mvn test` 后 `notification` 活跃 **361→361**、新增行 0 活跃（`MAX(id)` 441→643，202 行由监听器逻辑删除）；全量 **254（254 执行 + 0 skip）** 0 Fail/0 Err（`target/def-full-test.log`、`target/def-retest.log`） |
| **G-DEF-2** ENG-02 前端测试 | ✅ 达成 | `vitest@1.6.1` devDep + `vitest.config.ts` + `"test": "vitest run"`；3 个 spec **33 用例全绿**（format 12 / http 11 / auth 10）；`type-check`、`build:h5`、`build:mp-weixin` 均 EXIT=0（`target/def-fe-*.log`） |
| **G-DEF-3** ENG-03 启动守卫 | ✅ 达成 | 新增 `ProdStartupGuard` 8/8 单测；`WxMiniConfig` 无 `CASP_DB_` 引用（grep 0）；`WxMiniAuthServiceTest` 等既有用例全量回归通过 |
| **G-DEF-4** ENG-04 ES 依赖移除 | ✅ 达成 | `pom.xml`/`application*.yml` 无 `elasticsearch\|CASP_ES`（grep 0）；`dependency:tree` 无 elasticsearch（`target/def-dep-tree.log`）；全量测试与 `package` 成功；jar **93,623,892 B**（较上轮 134,122,634 B 减少约 40MB）；8112 启动 `Started MainApplication in 5.292 seconds`、ERROR 0、api-docs **68 键**、分类接口 `code=0`（`target/def-app.log`、`target/def-http/T-DEF-01-smoke.txt`） |
| **G-DEF-5** ENG-07 证据归档 | ✅ 达成 | `scripts/archive-evidence.ps1` 执行成功；最终归档 `d:\Code\campus-activity-service-platform-evidence\20261227-211655`（复制 5121 文件、敏感剔除 16、`MANIFEST.sha256` SHA256 `B5AE68F2…CEB498`、行数 5121 与文件数一致）；`doc/evidence/INDEX.md` 落盘 |
| **G-DEF-6** ENG-08 检查单口径 | ✅ 达成 | 新增受版本管理 `doc/release/release-checklist.md`（基线 68 端点/68 键/20 页/RBAC 四角色/环境变量全表 17 项/发布与回滚顺序/FUNC-01～10 解除判据/ENG-05/06/09 登记）；README 指针改指向新检查单并注明 target 副本为历史证据 |
| **G-DEF-7** FUNC 本地项 | ✅ 达成（边界如实登记） | FUNC-09：`mp-weixin.appid` 与产物 `project.config.json` 均为 `wxb777aa786d0e9363`，顶层 appid 未改，告警口径登记检查单（保持未完成）；FUNC-08：CLI 存在且 `islogin={"login":true}`，`dev:mp-weixin` 构建成功、后端 8101 启动成功、`cli auto --auto-port 9420` 返回 `autoPort=9420`，但随后 9420 未监听/IDE 进程退出，未产出 20 页证据，登记边界保持未完成（`target/def-http/T-FUNC08-mp-boundary.txt`）；FUNC-10：复扫 52 命中均为测试虚构号段与历史文档占位/旧默认说明，0 真实凭据泄漏（`target/def-http/T-FUNC10-scan.txt`） |
| **G-DEF-8** 文档回写与环境 | ✅ 达成 | 漏洞清单 v1.17→**v1.18**；根 plan v3.10.6→**v3.10.7**；三件套落盘；零 DDL/零物理删除；`notification` 活跃 361 不变、`operation_log` 329→387 只增（+56 测试 +2 FUNC-08 登录尝试含 1 次失败审计）、`user=11`/`activity=15` 不变、`def` 夹具残留 0；Redis DB2=0；8101/8112/9420/12086 均无监听；MySQL 3306/Redis 6379 存活 |

---

## 1. 实际改动文件清单与要点

### 1.1 后端主代码

| 文件 | 改动要点 |
| --- | --- |
| `src/main/java/com/yupi/springbootinit/config/ProdStartupGuard.java`（新增） | `@Component` + `@PostConstruct`；仅 prod 校验 `CASP_DB_URL/USERNAME/PASSWORD` 非空白，缺失抛中文 `IllegalStateException`（不打印值）；`validate(Environment)` 包级可见便于纯单测 |
| `src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java`（修改） | 移除 `CASP_DB_*` 生产校验分支（迁至 `ProdStartupGuard`）；保留 prod 禁 stub、prod 启小程序必须 appid/secret 校验与日志 |
| `pom.xml`（修改） | 删除 `spring-boot-starter-data-elasticsearch` 依赖（ENG-04） |
| `src/main/resources/application.yml`（修改） | 删除注释 ES 配置块 |
| `src/main/resources/application-prod.yml` / `application-test.yml`（修改） | 删除 `spring.elasticsearch`（`CASP_ES_*`）配置块 |

### 1.2 后端测试

| 文件 | 改动要点 |
| --- | --- |
| `src/test/java/com/yupi/springbootinit/config/ProdStartupGuardTest.java`（新增） | 8 用例：dev/test/无 profile 跳过；prod 全缺/缺 URL/缺用户名/缺密码抛异常；prod 齐全通过 |
| `src/test/java/com/yupi/springbootinit/manager/CosManagerTest.java`（修改） | 去 `@Disabled`/`@SpringBootTest`，改 `MockitoExtension` + `@Mock COSClient/CosClientConfig` + `@InjectMocks CosManager`，2 用例断言 bucket/key/File 透传与返回值 |
| `src/test/java/com/yupi/springbootinit/support/NotificationSideEffectCleanupListener.java`（新增） | 实现 `TestExecutionListener`：`beforeTestClass` 记录 `notification` 最大 id 基线；`afterTestClass` 仅对 `id > baseline AND deleteTime IS NULL` 行逻辑删除并记录清理行数；异常仅 warn 不覆盖断言 |
| `src/test/resources/META-INF/spring.factories`（新增） | 注册上述 `TestExecutionListener` |

### 1.3 前端

| 文件 | 改动要点 |
| --- | --- |
| `caspUniapp/package.json`（修改） | 新增 `"test": "vitest run"`；devDependencies 增 `"vitest": "1.6.1"`（锁定）；运行时依赖与构建脚本不变 |
| `caspUniapp/package-lock.json`（修改） | 同步 vitest 依赖树 |
| `caspUniapp/vitest.config.ts`（新增） | `@`→`src` alias、`environment: 'node'`、`include: ['tests/unit/**/*.spec.ts']` |
| `caspUniapp/tests/unit/http.spec.ts`（新增） | 11 用例：code=0 解包、业务码抛错、HTTP 403/401 业务信封、40100 清 token、HTTP 500/非信封 `-1`、fail 回调、token 头注入、get/post 透传、message 兜底 |
| `caspUniapp/tests/unit/format.spec.ts`（新增） | 12 用例：`userRoleText` 四角色（含 host）、学分 5 值/单位、状态与签到文案、操作类型、`formatRemaining`/`combineDateTime`/`isBlank`/`stripEmptyParams` |
| `caspUniapp/tests/unit/auth.spec.ts`（新增） | 10 用例：`requireLogin`、`requireRole`（40101 提示/匹配/未登录）、`handleAuthError`（40100 清态跳转、40330 隐藏入口、40331 分 wx 参数、40337/default、非 ApiError） |

### 1.4 脚本与文档

| 文件 | 改动要点 |
| --- | --- |
| `scripts/archive-evidence.ps1`（新增） | 归档 `target/*-http`、`surefire-reports/*.txt`、`target/*.log` 到仓库外默认目录；敏感词扫描命中剔除并写 `SENSITIVE.txt`；生成 `MANIFEST.sha256` 与 `INDEX.md`；`-IncludeBackup` 可选 |
| `doc/evidence/INDEX.md`（新增） | 受版本管理索引：归档记录（首次 20261227-211128 / 最终 20261227-211655）、覆盖范围、敏感剔除说明、校验命令、边界 |
| `doc/release/release-checklist.md`（新增） | 受版本管理唯一有效上线检查单：当前基线、环境变量全表（含缺失行为）、发布顺序、回滚顺序、FUNC-01～10 解除判据、ENG-05/06/09 登记、验收命令 |
| `README.md`（修改） | 检查单指针改指 `doc/release/release-checklist.md`（注明 target F6 副本为历史证据）；补 `npm run test`；文档区补检查单与证据归档索引/脚本说明 |

**未改**：`ErrorCode`、`GlobalExceptionHandler`、`RoleAccess*`、`sql/*`、`caspUniapp/src` 业务代码与受保护文件、`caspUniapp/src/manifest.json`；未执行任何 DDL/物理删除；未 commit。

---

## 2. 验证与取证明细

### 2.1 基线备份（T0）

- 备份：`target/def-backup/casp_db-20261227-210414.sql`，708,162 B，SHA256 `EFEF4DB54B872FB5174E5B1688DCEA0E936C4B054F6D61AE29270B6ABB630360`（`dump_exit=0`）。
- 基线快照 `target/def-backup/baseline.txt`：`notification_active=361`、`notification_max_id=441`、`operation_log=329`、`user_active=11`、`activity_active=15`、测试类 42、ES 配置命中 14 行。

### 2.2 后端测试与构建

- 定向：`ProdStartupGuardTest` 8/8 + `CosManagerTest` 2/2 = **10/10**（`target/def-retest.log`）。
- 全量：`Tests run: 254, Failures: 0, Errors: 0, Skipped: 0`，BUILD SUCCESS（`target/def-full-test.log`）。
  - 相对入口 245（244+1 skip）：+8 `ProdStartupGuardTest`、+2 `CosManagerTest`、原 skip 1 恢复执行。
  - 通知对账：测试前活跃 361 / max 441；测试后活跃 **361** / max **643**（新增 202 行全部逻辑删除，活跃新增 0）。
- 打包：`mvnw.cmd package -DskipTests` BUILD SUCCESS；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` **93,623,892 B**，SHA256 `BF01FFE36C532B0A8D75908ABFE8F1EED1EBFD3240C4A995754BB71924CBE886`（`target/def-package.log`）。
- 依赖树：`target/def-dep-tree.log` 中 `elasticsearch` 命中 0。

### 2.3 启动冒烟（端口 8112）

- dev profile、8112；`Tomcat started on port(s): 8112`、`Started MainApplication in 5.292 seconds`、ERROR 0（`target/def-app.log`）。
- `GET /api/v2/api-docs` paths **68 键**（`target/def-http/api-docs.json`、`api-docs-keys.txt`）；`GET /api/activityCategory/list` HTTP 200 `code=0` 4 个启用分类。
- 停 8112 后 `netstat` 确认无监听；8101/9420/12086 均无监听；MySQL/Redis 存活。

### 2.4 前端测试与构建

- `npm install` 新增 vitest 相关 57 包（仅 devDependencies）。
- `npm run test`：3 files / **33 tests passed**（format 12、http 11、auth 10）。
- `npm run type-check` EXIT=0；`npm run build:h5` EXIT=0；`npm run build:mp-weixin` EXIT=0（`target/def-fe-typecheck.log`、`def-fe-h5.log`、`def-fe-mp.log`）。
- 构建告警：`当前应用未配置 appid`（DCloud 顶层标识，见 D-8）；产物 `dist/build/mp-weixin/project.config.json` 的 `appid` = `wxb777aa786d0e9363`，与 `manifest.json` `mp-weixin.appid` 一致。

### 2.5 证据归档（ENG-07）

- 首次归档 `20261227-211128`（5117 文件 / 敏感 15）；最终归档 `20261227-211655`（**5121 文件 / 敏感 16**，`MANIFEST.sha256` 行数 5121，SHA256 `B5AE68F27A32988C39F5701D222AAB7B992F6DED5DB21B54EEC827D428CEB498`）。
- 归档剔除文件（`SENSITIVE.txt`）：历史环境变量基线/守卫探针（`db_password`/`phone_key`）、历史含非演示号段手机号的证据/日志（`real_phone`）及本轮 `T-FUNC10-scan.txt`（因列出测试虚构号段被保守剔除，原文件保留在本地 `target/def-http/`）。

### 2.6 FUNC-08 / FUNC-09 / FUNC-10

- FUNC-08：CLI `C:\Program Files (x86)\Tencent\微信web开发者工具\cli.bat` 存在；沙箱外 `islogin` → `{"login":true}`；`npm run dev:mp-weixin` DONE（ready in 9428ms）；临时起后端 8101（`Started in 5.888s`）；`cli auto --project dist/dev/mp-weixin --auto-port 9420` 输出 `autoPort=9420`，随后 IDE 进程退出、9420 无监听，`miniprogram-automator` 无法连接；未产出 20 页证据，保持未完成并登记边界。尝试期间产生的临时目录 `target/def-work` 已删除，Redis 登录 token 与测试残留 `casp:wx:sess:idx:1` 已精确 DEL（DB2=0）。
- FUNC-09：见 §2.4；`manifest.json` 未修改；顶层 appid 告警口径写入检查单，保持未完成。
- FUNC-10：本地复扫 52 命中，分类：`app_secret=0`、`private_key=0`、`token_header_value=0`、`phone_key_literal=4`（本轮 plan/task 文档变量名规则描述）、`db_password_literal=8`（历史 SEC-02/SEC-08 文档旧默认示例/占位描述）、`real_phone=40`（测试夹具与历史文档虚构测试号）；无真实凭据/密钥/真实手机号泄漏；生产注入保持发布前置未关闭（`target/def-http/T-FUNC10-scan.txt`）。

---

## 3. 偏差与观察（DV-DEF）

| 编号 | 类型 | 内容与处置 |
| --- | --- | --- |
| **DV-DEF-01** | 受控偏离 | task T1.2 原写「删除 `WxMiniConfig` 的 `Environment` 参数」；实际 `Environment` 仍被 wx 专属 prod 校验（禁 stub、开启小程序必须 appid/secret）使用，故仅移除 DB 校验分支并保留 `Environment` 参数，避免破坏既有 prod wx 守卫。行为等价且无回归。 |
| **DV-DEF-02** | 环境观察 | 本机无 IDE 占用 8101；FUNC-08 尝试期间临时以自建 jar 使用 8101 提供 dev baseURL，结束后已停止释放；8112 冒烟未受影响。 |
| **DV-DEF-03** | 数据观察 | 全量测试新增 `operation_log` 56 行（329→385）；FUNC-08 登录尝试产生 2 行（1 次参数错误失败审计 + 1 次成功登录，385→387）；日志表只增不删。 |
| **DV-DEF-04** | 边界 | FUNC-08 模拟器自动化端口未能保持监听，未产出 20 页回归证据；按 D-9 保持未完成并登记，不伪造通过。 |
| **DV-DEF-05** | 环境观察 | 全量测试在 Redis DB2 留下 `casp:wx:sess:idx:1`（TTL 约 7 天）与 FUNC-08 登录 token，均已精确 DEL 清理至 DB2=0。 |

---

## 4. 未验证边界与保留项

- **保持未关闭**：FUNC-01～07、FUNC-09、FUNC-10（生产注入部分）、ENG-05（`operation_log` 归档需 DDL 评审）、ENG-06（测试/演示库物理分离）、新增 **ENG-09**（测试强依赖本机 MySQL/Redis，H2/Testcontainers 与 CI 化评估）。
- **未验证**：微信开发者工具模拟器 20 页回归（FUNC-08）；生产环境真实凭据/域名/真机（FUNC-01～07/10）；`operation_log` 归档方案；测试中间件隔离。
- **未 commit**：按 D-0 不执行 `git commit`/`push`。

---

## 5. 数据与环境终态

| 项 | 终态 |
| --- | --- |
| `notification` | 活跃 **361**（与基线一致）；总行 643（测试新增 202 行已逻辑删除）；无活跃新增 |
| `operation_log` | **387**（基线 329，+58 只增，未物理删除） |
| `user` / `activity` | 活跃 11 / 15（与基线一致）；`def` 前缀夹具残留 0 |
| DDL | 零 DDL（本轮未执行任何 `ALTER/CREATE/DROP/TRUNCATE/DELETE`） |
| Redis | DB2 键数 0（精确 DEL） |
| 端口/进程 | 8101、8112、9420、12086 均无监听；8112/8101 jar 与 `dev:mp-weixin` watch 已停止 |
| 中间件 | MySQL 3306 存活、Redis 6379 存活 |
| 证据归档 | 仓库外 `d:\Code\campus-activity-service-platform-evidence\20261227-211655`（5121 文件，MANIFEST 校验一致） |

---

## 6. 文档回写

- [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md)：v1.17→**v1.18**（ENG-01 拆分关闭 + ENG-02/03/04/07/08 关闭；§5 新增 ENG-09；FUNC-08 边界、FUNC-09/10 状态更新；未关闭 18→**13**〔低 3：ENG-05/06/09；发布前置或未完成 10〕）。
- [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)：v3.10.6→**v3.10.7**（表头、§2.1 技术基线/测试数/ES 移除/测试治理/检查单、§2.2/§2.4、§7、§10、§11、§12）。
- [README.md](file:///d:/Code/campus-activity-service-platform/README.md)：检查单指针、前端测试命令、证据归档说明。
- [release-checklist.md](file:///d:/Code/campus-activity-service-platform/doc/release/release-checklist.md)：新增受版本管理上线检查单。
- [INDEX.md](file:///d:/Code/campus-activity-service-platform/doc/evidence/INDEX.md)：证据归档索引。
- 本轮三件套：`doc/2026-12-27/DEFECT-closeout-20-52-04-plan.md` / `-task.md` / `-build.md`。

---

## 7. 证据索引

| 证据 | 路径 |
| --- | --- |
| 基线快照与备份 | `target/def-backup/baseline.txt`、`target/def-backup/casp_db-20261227-210414.sql` |
| 定向测试日志 | `target/def-retest.log` |
| 全量测试日志 | `target/def-full-test.log` |
| 打包日志与依赖树 | `target/def-package.log`、`target/def-dep-tree.log` |
| 8112 冒烟日志与响应 | `target/def-app.log`、`target/def-http/T-DEF-01-smoke.txt`、`target/def-http/api-docs.json`、`api-docs-keys.txt` |
| 前端测试与构建日志 | `target/def-fe-typecheck.log`、`target/def-fe-h5.log`、`target/def-fe-mp.log` |
| 归档记录 | `target/def-http/T-DEF-02-archive.txt`、`doc/evidence/INDEX.md`、仓库外 `20261227-211655/MANIFEST.sha256` |
| FUNC-08 边界 | `target/def-http/T-FUNC08-mp-boundary.txt`、`target/def-devtools-auto.log`、`target/def-mp-dev.log`、`target/def-app-8101.log` |
| FUNC-10 复扫 | `target/def-http/T-FUNC10-scan.txt` |
| 上线检查单 | `doc/release/release-checklist.md` |

---

## 8. 交接与下一阶段入口

1. 下一优先：外部前置 **FUNC-01～07/09/10**（账号方凭据、域名、隐私协议、合法域名、真机、生产 env 注入）与 **FUNC-08**（在可保持模拟器自动化端口的会话中重跑 20 页）。
2. 工程债专项：**ENG-05**（`operation_log` 保留期/归档表 DDL 评审）、**ENG-06**（独立测试库与只读账号）、**ENG-09**（H2/Testcontainers 评估）。
3. 提交前复核：`git status --short` 仅本轮预期文件（见 §1）；确认不将 `target/` 与仓库外归档提交 Git。
