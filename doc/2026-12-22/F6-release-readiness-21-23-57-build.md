# F6 上线准备与门禁 G-F6 · 构建/取证记录（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F6 上线准备**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.8 → v3.9；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `F6-release-readiness-21-23-57`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-22/` |
| 编写时间 | 2026-12-22 |
| 上游 | [F6 plan](./F6-release-readiness-21-23-57-plan.md)（用户批准 D-0～D-10）· [F6 task](./F6-release-readiness-21-23-57-task.md) · [F5 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F5-smoke-regression-11-13-08-build.md) · [R9 build §13/§14](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R9-delivery-11-24-30-build.md) |
| 后端产物 | 候选 jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,033,115 B / SHA256 `2131f156…45cdc`；改动 4 源文件 + 1 测试文件（D-5/D-6） |
| 前端产物 | H5 `dist/build/h5` 66 文件 / 433,742 B；MP `dist/build/mp-weixin` 125 文件 / 225,175 B；前端源码零改动 |
| 证据/交付 | `target/fx-http/F6-*` 35 文件（含 `F6-release-checklist.md`、`F6-release-rollback-record.md`）+ `target/f6-*.log`；备份 `target/f6-backup/` |

---

## §0 结论速览（G-F6 门禁对照表）

| 编号 | 判据摘要 | 结论 | 关键证据 |
| --- | --- | --- | --- |
| **G-F6-1** | 小程序专属门禁（§6.3）：本地可证项全取 + 平台/真机/真实凭据项登记 EXT-F6-01～06 | **条件达成**（本地项全部通过；EXT-F6-01～06 为账号方/真机外部前置，未满足前小程序端禁发，不冒充） | `F6-T03-mp-gate.txt`、`F6-T03-mp-build-scan.txt`、`F6-T03-wx-stub.txt`、`F6-T08-prod-guards.txt`、`F6-release-checklist.md`、`target/f6-app.log`、`target/f6-app-stub.log` |
| **G-F6-2** | H5 专项门禁（§6.4）：hash 直达/刷新、localStorage 持久化仅 token 主链、CORS 覆盖任意 Origin、publicPath `/` 生产构建部署态模拟、导出 Blob→xlsx 解析 | **达成**（本地项全绿；生产域名/HTTPS/Nginx 登记 EXT-F6-07 外部前置） | `F6-T04-h5-gate.txt`、`F6-T04-h5-export.txt`、`F6-T04-h5-export.xlsx`、`F6-T04-cors.txt`、`F6-T08-build-h5-prod.log`、`F6-T08-build-h5.log` |
| **G-F6-3** | 共用项：knife4j basic 401/401/200、prod 守卫 fail-fast（DB/checkin/stub/wx/COS）、`CASP_COS_HOST` 可配、OBS-F5-02/01 最小修复并回归、检查单与发布回滚记录 | **达成**（含 TD-F6-01 缺口如实登记：缺 knife4j env 仍启动且占位符字面值可登录，按 D-5 未加守卫、检查单列硬前置） | `F6-T05-knife4j.txt`、`F6-T08-prod-guards.txt`、`F6-T02-backend-fix.txt`、`F6-T08-http.txt`、`F6-T03-wx-stub.txt`、`F6-release-checklist.md`、`F6-release-rollback-record.md` |
| **G-F6-4** | `/file/upload` 正向成功（需真实 COS 凭据）否则登记 EXT-F6-08 不冒充 | **外部阻塞**（build 期未提供真实 COS 凭据；边界项 40100/50000/40000 已复核；**EXT-F6-08** 列入发布硬前置） | `F6-T06-upload.txt`、`F6-release-checklist.md` §3.3/§4 |
| **G-F6-5** | 回滚演练：接口级 <60s、应用级 ≤300s 实测；发布前 mysqldump 备份有效 | **达成**（9.98s / 9.07s；备份 1,677,632 B、SHA256 可查、CREATE TABLE=9、Dump completed=1） | `F6-T07-backup.txt`、`F6-T07-rollback.txt`、`F6-release-rollback-record.md`、`target/f6-rollback-{interface,app}.log` |
| **G-F6-6** | 构建与测试：前端 type-check/双端 build EXIT=0、静态扫描 0、generated 差异 0、受保护零改动；后端定向 14/14、全量 78（77 执行 + 1 既有 skip）0 Fail/0 Err、package 成功；api-docs 65/67；HTTP 回归 | **达成** | `F6-T08-type-check.log`、`F6-T08-build-{h5,mp}.log`、`F6-T08-mvn-test.log`、`F6-T08-package.log`、`F6-T08-http.txt`、`F6-T08-scan.txt`、`F6-T08-generated-sha.txt`、`F6-T08-protected-diff.txt`、`F6-T08-api-docs.json` |
| **G-F6-7** | 数据与清理：fx6 逻辑删除残留 0、DB 回基线、`operation_log` 只增、Redis 显式 DEL 至基线、凭据复扫 0、自建进程/端口释放、MySQL/Redis 存活、未 commit | **达成**（含 DV-F6-01/02/04/06 处理；BP 边界 BD-F6-01 如实登记） | `F6-T09-cleanup.txt`、`F6-T09-reconcile.txt`、`F6-T09-redis.txt`、`F6-T09-cred-scan.txt`、`F6-T09-env-final.txt` |

> 外部/条件项口径：G-F6-1 为「本地项达成 + 外部前置待账号方/真机」；G-F6-4 为「外部凭据阻塞（EXT-F6-08）」；其余本地可证门禁全部达成。详细外部清单见 `F6-release-checklist.md` §4。

---

## §1 交付物清单

| 类别 | 产物 | 路径 |
| --- | --- | --- |
| 三件套 | plan / task / build | [plan](./F6-release-readiness-21-23-57-plan.md) · [task](./F6-release-readiness-21-23-57-task.md) · 本文件 |
| 分端上线检查单 | 小程序 §6.3 / H5 §6.4 / 共用项 / EXT / 回滚检查 / 签署栏 | `target/fx-http/F6-release-checklist.md` |
| 发布与回滚记录 | 备份校验、接口级/应用级演练、发布步骤、回滚检查、未重放边界 | `target/fx-http/F6-release-rollback-record.md` |
| 后端源码改动 | `CosClientConfig.java`、`FileController.java`、`WxMiniAuthServiceImpl.java`、`UserController.java`、`WxMiniAuthServiceTest.java` | `src/main/java/com/yupi/springbootinit/**`、`src/test/java/.../WxMiniAuthServiceTest.java` |
| 证据包 | `target/fx-http/F6-*` 35 文件 + 运行日志 `target/f6-*.log` | `target/fx-http/` |
| 发布/回滚备份 | 发布前 DB 备份 + 改前 jar | `target/f6-backup/casp_db-pre-f6-21-30-37.sql`、`target/f6-backup/springboot-init-pre-f6.jar` |
| 根 plan 回写 | v3.8 → **v3.9**（表头/§2.2/§2.3/§2.4/§4/§6.2-6.4/§7/§8.1/§10/§11/§12） | [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) |
| 前端开发文档回写 | §4.9（F6 上线口径）/§13（边界与待办）/§14（证据索引） | [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) |

---

## §2 构建与自动化测试

### 2.1 后端改动（D-5 / D-6，yml/pom 零 diff）

| 文件 | 改动 | 说明 |
| --- | --- | --- |
| [CosClientConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CosClientConfig.java) | `cosClient(Environment environment)` 在 prod profile 下校验 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET` 任一空白抛中文 `IllegalStateException`（不打印值） | 关闭 DV-R9-07；dev/test 占位启动行为不变 |
| [FileController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/FileController.java) | 新增 `@Value("${casp.cos.host:https://yupi.icu}") cosHost`，成功后返回 `cosHost + filepath` | `FileConstant.COS_HOST` 常量保留不动；env `CASP_COS_HOST` 覆盖 |
| [WxMiniAuthServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java) | `bind()` 幂等返回后、目标绑定校验前：`!currentUserId.equals(targetUserId)` 且（`studentNo` 非空 **或** `miniOpenId` 非空且非 wx_ 临时占位账号）→ `BusinessException(WX_ACCOUNT_BOUND=40334)` | 修复 OBS-F5-02；保留首次绑定/幂等/40336/40337/限流/Redis 迁移/mergeBind（见 DV-F6-03） |
| [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java) | `/user/get/vo` 补 `@AuthCheck`（仅登录）；`/user/list/page/vo` 补 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)` | 修复 OBS-F5-01；不改方法体/响应 |
| [WxMiniAuthServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java) | 新增 `wt13_boundUserRejectsRebind` | 绑定 A 后携 B 学号+口令 bind → 40334；A 活跃/openid 未变、B 活跃无 openid、占位软删、token/session 仍指 A |

- `git diff --stat` 限定 5 文件见 `F6-T02-diff.txt`（UserController diff 含进入 F6 前既有 Javadoc 未提交差异，F6 仅增 2 行注解，DV-F6-09）。
- 打包前保护：现 jar 复制到 `target/f6-backup/springboot-init-pre-f6.jar`（136,032,159 B，SHA256 `4ef92dbd…0b98`）。

### 2.2 后端测试与打包

| 步骤 | 命令 | 结果 |
| --- | --- | --- |
| 定向 | `./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,UserServiceTest'` | **Tests run: 14, Failures: 0, Errors: 0, Skipped: 0**；BUILD SUCCESS（`target/f6-retest.log`） |
| 全量 | `./mvnw.cmd test` | **Tests run: 78, Failures: 0, Errors: 0, Skipped: 1**（既有 `CosManagerTest` @Disabled，需真实 COS 凭据）；BUILD SUCCESS（`target/f6-full-test.log`；汇总 `F6-T08-mvn-test.log`） |
| 打包 | `./mvnw.cmd package -DskipTests`（**未执行 mvn clean**） | BUILD SUCCESS；新 jar 136,033,115 B / SHA256 `2131f156275e0dff0949ee3115ffb24e8c6d80302f4f6bfdfcfc6c9d73b45cdc`（`F6-T08-package.log`、`F6-T02-backend-fix.txt`） |

> 首次定向测试 wt7/wt8 失败（新守卫对占位账号 `miniOpenId` 判定过宽）→ 按 D-6「保留首次绑定」口径细化为排除 `wx_` 未绑学号临时账号，复跑 14/14 通过，见 DV-F6-03。

### 2.3 前端构建与静态核对

| 步骤 | 命令/范围 | 结果 |
| --- | --- | --- |
| type-check | `npm run type-check` | EXIT=0（`F6-T08-type-check.log`） |
| MP 构建 | `npm run build:mp-weixin` | EXIT=0，125 文件 / 225,175 B（`F6-T08-build-mp.log`） |
| H5 正式构建 | 删除 `.env.production.local` 后 `npm run build:h5` | EXIT=0，66 文件 / 433,742 B（`F6-T08-build-h5.log`） |
| H5 部署态模拟构建 | 临时 `.env.production.local` → localhost:8101/api 后 `npm run build:h5` | EXIT=0，66 文件 / 433,740 B（`F6-T08-build-h5-prod.log`） |
| 扫描 | `process.env` / `document.cookie`·`JSESSIONID` / 越界 `uni.request`·`uni.uploadFile` / 生成物运行时关键字 | **全 0**（`uni.request` 仅 `src/api/http.ts`、`uni.uploadFile` 仅 `src/api/modules/file.ts`）（`F6-T08-scan.txt`） |
| generated SHA | `src/api/generated` 104 文件逐文件 SHA256 vs F1 基线 | **差异 0**（`F6-T08-generated-sha.txt`） |
| 受保护文件 | `src/api/**`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、`pages/login`、`pages/wx-login`、`pages/index` | `git diff --stat` 为空（`F6-T08-protected-diff.txt`） |
| MP 产物静态 | dist appid / 分包 23 页 / 手机号入口 / baseURL | appid 一致 `wxb777aa786d0e9363`；主包 11 + 分包 12 页 wxml 齐全；`wx:if="{{false}}"` 恒不渲染；baseURL 为 `.env.production` https 占位（`F6-T03-mp-build-scan.txt`） |

---

## §3 取证环境与夹具

- 工具链：JDK 8 Corretto 8u514（`JAVA_HOME=C:\Users\joel\.jdks\corretto-1.8.0_514`）· Node v24.23.0 / npm 11.21.3 · MySQL 8.0.46（`--login-path=casp`）· Redis 5（6379，D-9 启动，command id `zbkjkeegvf`，DB2 基线 0）· Chrome headless CDP 9222（临时 profile 在系统 Temp，收尾删除）。
- 候选 jar 启动（dev 默认，wx 关闭）：日志 `target/f6-app.log`，PID 32760，Started 6.237s；stub 启动 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true`：`target/f6-app-stub.log`，PID 32804，Started 6.5s；prod 启动 `target/f6-prod-guard-full.log`，PID 2876，Started 6.202s。
- fx6 夹具（备份校验后 SQL INSERT，初始密文 `MD5(yupi+口令)`，口令随机且仅临时文件/内存，未入证据）：
  - `fx6adm1222`（id=2343，admin，studentNo=fx6adm）、`fx6stu1222`（id=2344，user，studentNo=fx6stu）、`fx6stu2`（id=2345，user，studentNo=fx6stu2）；wx stub 创建占位账号 id=2346（mergeBind 逻辑删除）、id=2347（`wx_nid1222b`，绑定 40336 失败保持活跃）。
  - 记录：`F6-T03-fixtures.txt`。admin/student token 仅存临时文件（已删），证据只记 id/token 长度 32。

---

## §4 T-F6 取证结果

| 任务 | 结果 | 证据 |
| --- | --- | --- |
| T-F6-00 基线 | HEAD `98bf277`、status 90 行、FX 关键端口仅 3306/33060 存活、jar/备份/DB 9 表计数/F5 61 文件/appid 事实/根残留（`c[x]`、`9222/9223/9224`） | `F6-T00-baseline.txt` |
| T-F6-01 备份 | 备份 1,677,632 B，SHA256 `38e9af78…463961`，CREATE TABLE=9，Dump completed=1，exit=0；**首步完成** | `F6-T07-backup.txt` |
| T-F6-02 默认 jar 冒烟 | category `code=0`、5 个 `/wx/mini/*` 全 `40330`、api-docs paths=67 | `F6-T03-wx-stub.txt` 前置段、`F6-T08-api-docs.json` |
| T-F6-03 wx stub 契约 | 14 步全 PASS：login needBind=true / 同 code 重放 40331 / session / bind 错密 40337 / bind fx6stu1222 成功 / session needBind=false / 同 openid 复登 needBind=false / **已绑定会话再 bind fx6stu2 → 40334** / openid002 bind 已绑学号 40336 / phone stub 合法 code=0（脱敏 138****1234）+ 非法 code 40331 / logout code=0 / 旧 token 40100；DB 核对：2344 活跃 openid=fx6openid1222a、2345 无 openid、2347 活跃 | `F6-T03-wx-stub.txt` |
| T-F6-04 小程序门禁 | 三处 appid 一致、`.env.production` https 占位、手机号入口 `v-if=false`→产物 `wx:if="{{false}}"`、EXT-F6-01～06 登记；构建产物核验 | `F6-T03-mp-gate.txt`、`F6-T03-mp-build-scan.txt` |
| T-F6-05 knife4j / prod | prod 启动成功；knife4j 401/401/200；守卫矩阵 ①～⑤ rc=1 fail-fast 命中中文关键字，⑥ 启动成功但占位符字面值可登录 → TD-F6-01；每次失败 8101 FREE | `F6-T05-knife4j.txt`、`F6-T08-prod-guards.txt`、`target/f6-guard-{1..6}.log` |
| T-F6-06 H5 / 导出 / CORS | 见 §4.1；CORS 任意 Origin 回显、预检 200 | `F6-T04-h5-gate.txt`、`F6-T04-h5-export.txt`、`F6-T04-cors.txt` |
| T-F6-07 回滚 | 接口级 9.98s <60s；应用级 9.07s ≤300s；8101 FREE | `F6-T07-rollback.txt`、`F6-release-rollback-record.md` |
| T-F6-08 构建回归 | 见 §2.2/§2.3；HTTP 回归见下表 | `F6-T08-*` |
| T-F6-09/10 清理 | 见 §6/§7 | `F6-T09-*` |
| T-F6-11 交付 | checklist / rollback record / build / task 勾选 / 根 plan v3.9 / 前端开发文档 §4.9/§13/§14 | 本文件及下表 |

### 4.1 H5 部署态模拟（生产构建 + 静态根路径 4180 + headless Chrome CDP）

- hash 直达 `/#/pages/activity/index`、`/pages/login/index` 与刷新均加载（`/?f6=n#/pages/...` 全量装载每路由隔离）。
- 页面输入 fx6stu1222 登录成功 → localStorage 含 `casp_login_token`（长度 32），刷新后保持、`mine` 含 fx6stu 未跳登录；`document.cookie` 为空。
- 关键页全部 `loaded=true`、`toast=""`：学生 activity/activity-detail?id=1（含“2026 春季校园科技讲座”）/my-signups/notification/credit/mine；管理 admin 工作台/数据看板/活动管理/用户管理/报名管理/学分管理。用户管理页渲染 `[FX6]学生`，`/user/list/page/vo` 响应 `code=0 total=8`。
- 网络：42 次 API 请求全部 HTTP 200、携带 X-Login-Token 38 次、Cookie 0 次、OPTIONS 预检 3 次、console/exception errors=0。
- 导出：报名管理（activityId=1，0 条报名）点击「导出名单」→ Blob 捕获 3,727 B、MIME xlsx、锚点 download 文件名；落盘 `F6-T04-h5-export.xlsx`，`PK` 魔数 + `unzip -l` 9 条目 + sharedStrings 0 + sheet1 表头 10 列（学号/姓名/学院/班级/活动标题/报名时间/状态/报名留言/审核意见/审核时间）。非空真实下载沿用 `F4-T06-export-h5.txt`。

### 4.2 HTTP 权限与冒烟回归（dev 候选 jar）

- api-docs：67 键（业务 65 + 2 非业务）。
- 匿名：`/user/get/vo` `40100`、`/user/list/page/vo` `40100`、`/user/get/login` `40100`、`/activityCategory/list` `code=0`。
- 学生 fx6stu（2344）：`/user/get/vo?id=2343` `code=0`（登录即可、脱敏无口令）；`/user/list/page/vo` `40101`。
- 管理员 fx6adm（2343）：`/user/list/page/vo` `code=0`（total=8）；`/user/get/vo?id=2344` `code=0`。
- 5 个 `/wx/mini/*` 默认 `40330`；业务冒烟活动列表（空态 0 条，种子活动非公开展示状态）/详情 id=1/我的报名 `code=0`。
- `/file/upload`：匿名 `40100`、合法 png `50000`、非法 biz `40000`、超 1M `40000`、非法后缀 `40000`（`F6-T06-upload.txt`）。

---

## §5 独立验算

| 项 | 独立方法 | 结果 |
| --- | --- | --- |
| 备份完整性 | 字节数 + `sha256sum` + `grep -c "CREATE TABLE"` + `Dump completed` | 1,677,632 B / `38e9af78…463961` / 9 / 1 |
| wx stub 契约 | 全流程 HTTP 断言（14 步 expect vs actual）+ DB 状态 SELECT 核对 + token 长度 | failures=0；DB 字段与预期一致 |
| H5 导出 xlsx | 捕获 Blob 字节落盘 → `unzip -l`、`sharedStrings.xml`、`sheet1.xml`（不依赖被测 `export.ts` 解析） | PK + 9 条目 + 10 列表头 + 0 数据行（空态边界） |
| CORS | `curl -i` 原始响应头逐项核对 ACAO/ACAC/ACAM/ACAH（两个不同 Origin） | 回显匹配、预检 200 |
| 生成物一致性 | 104 文件逐文件 SHA256 对比 F1 基线，而非仅聚合值 | diffs=0 |
| 守卫矩阵 | 独立进程 `env -i` 逐项缺失启动，记录 rc、Started、异常类与中文关键字（GBK 解码核对） | ①～⑤ rc=1 无 Started；⑥ started=true 并登记 TD |
| 回滚计时 | 脚本内 `date +%s.%N` 从停旧时刻至健康检查通过（Started+code=0+5×40330+paths=67） | 9.98s / 9.07s |
| 数据对账 | 相关标量子查询 + 基线逐表比对 + 逻辑删除影响行数 | 全量回基线，残留 0 |
| 凭据复扫 | 工作区全量 `grep -rlF -f`（口令/token 字面值）+ F6 证据手机号正则扫描 | 0 / 0 |

---

## §6 一致性与 SQL 对账

- 写库前备份：`F6-T07-backup.txt`（唯一业务 SQL 写库：fx6 账号 INSERT + 清理 UPDATE；另全量 `mvn test` 既有测试副作用与演练产生的通知按 DV-F6-02 逻辑清理）。
- fx6 清理（§7）：`user` 逻辑删除影响行数 4（id 2343/2344/2345/2347），物理行保留；其余 fx6 相关表活跃 0，无需 UPDATE；`notification` 120 条测试副作用逻辑删除。
- 终态对账（`F6-T09-reconcile.txt`）：**user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426**；Q3 保留账号 4 行活跃且未绑定；Q4 种子活动 2 / 分类 5；Q5 `operation_log` 913 → 931（+18 只增）；Q6 fx6 用户全 DELETED。
- 残留扫描 Q2 全 0；Redis DB2 13 键逐键 DEL→0、DB1 0。

---

## §7 数据清理记录

| 项 | 操作 | 结果 |
| --- | --- | --- |
| 自建进程 | 停 dev 候选 jar / stub jar / prod 守卫进程 / 回滚 jar / 本地静态服务 / Chrome | 8101、4180、9222 等全 FREE；`java.exe`/`chrome.exe` 残留 0 |
| 外部服务 | MySQL 3306/33060（PID 9140）、Redis 6379（PID 31880） | 存活未停止 |
| fx6 夹具 | `UPDATE user SET deleteTime=NOW() WHERE deleteTime IS NULL AND (userAccount LIKE 'fx6%' OR miniOpenId LIKE 'fx6%' OR studentNo LIKE 'fx6%')` | 影响 4 行；残留 0 |
| 通知副作用 | `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND id BETWEEN 1898 AND 2043 AND createTime BETWEEN …`（DV-F6-02） | 影响 120 行；活跃 546→426 |
| Redis | `KEYS '*'` 枚举 → 逐键显式 `DEL`（禁 FLUSHDB）；13 键 | DB2 0、DB1 0 |
| 临时文件 | `target/f6-tmp/`（口令/token/脚本/请求体）、Temp 静态脚本、Chrome 临时 profile、`.env.production.local`、`target/f6-backup/dump.err` | 已删 |
| 根残留 | `c[x]`（0 B）、空目录 `9222/`、`9223/`、`9224/` | 已清理（DV-F6-04） |

---

## §8 合规检索

- **零 DDL**：未执行 `sql/create_table.sql`、未改表结构（备份 `CREATE TABLE`=9 且终态无结构变化）。
- **零物理删除**：本轮无 `DELETE`/`TRUNCATE`（清理全部 `UPDATE ... SET deleteTime=NOW()`）；测试用例既有逻辑删除沿用。
- **凭据边界**：口令/token/secret/手机号明文未入证据/日志/仓库；证据手机号仅 `138****1234`；`F6` 相关证据明文手机号模式命中 0、口令与 token 字面值命中 0（`F6-T09-cred-scan.txt`）。
- **受保护文件**：前端受保护文件零改动；`pom.xml`、`application*.yml`、`sql/`、`doc/2026_12_16/` 零 diff；`src/api/generated/**` 未动。
- **未 commit**：HEAD `98bf277` 未变化。
- **审计**：`operation_log` 只增（913→931）。

---

## §9 偏差 DV-F6、外部前置 EXT-F6、边界 BD-F6 与凭据清理

### 9.1 偏差（DV-F6）

| 编号 | 现象/证据 | 根因 | 修改/处理 | 回归与未重放边界 |
| --- | --- | --- | --- | --- |
| **DV-F6-01** | Redis 启动后首个登录请求 50000，日志 `MISCONF Redis is configured to save RDB snapshots…` | D-9 从 `/c/Users/joel/redis` 启动的 Redis 在沙箱下 RDB 保存失败触发写保护 | 运行时 `CONFIG SET stop-writes-on-bgsave-error no`（不停止 Redis、不改配置/不删 dump.rdb）；对齐 DV-F1-01/DV-F3-01 | 后续登录/stub/H5 全通过 |
| **DV-F6-02** | 全量 `mvn test` 后活跃 notification 426→546（+120，ids 1898–2043，21:35:06–21:35:18，测试夹具通知） | 既有测试（SignUp/CheckIn/Credit 等）造数产生通知但未在 @AfterEach 清理，R9 已按同口径清理 | 同条件 SELECT=120 → `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND id BETWEEN 1898 AND 2043 AND createTime BETWEEN '2026-12-22 21:35:00' AND '2026-12-22 21:35:30'`（影响 120，`notification` 无 `updateTime` 列，首轮误带该列失败无副作用）；物理行保留 | 通知活跃恢复 426；未改测试代码（不在 D-6 范围） |
| **DV-F6-03** | 首轮定向测试 wt7/wt8 失败：`WX_ACCOUNT_BOUND` 在首次绑定被误触发 | D-6/任务字面条件「`miniOpenId` 非空」对微信登录自动创建的占位账号（`wx_*`、miniOpenId=openId）同样成立，阻断首次绑定 mergeBind | 实现细化为：已绑学号，或 `miniOpenId` 非空且非 `wx_*` 未绑学号临时账号 → 40334（新增 `isWxTempAccount`）；保持 D-6「保留首次绑定」意图 | 定向 14/14、全量 78（1 skip）、wx stub 14 步（首次绑定成功 + 再绑 40334）全通过；未改 mergeBind |
| **DV-F6-04** | 根目录未跟踪 `c[x]`（0 B）与空目录 `9222/9223/9224` | 历史阶段遗留 | 收尾删除，不触碰已跟踪文件 | 根残留检查为空 |
| **DV-F6-05** | H5 导出 xlsx 数据行 0（activityId=1 无报名） | 优先零业务夹具，不造活动/报名数据 | 验证空数据导出结构（PK/9 条目/10 列表头）；叠加 F4 真实非空下载证据 `F4-T06-export-h5.txt` | 本机 headless 未做真实落盘断言（沿用 BD-F5-05），以 Blob 字节捕获+unzip 覆盖 |
| **DV-F6-06** | Redis `--scan` 返回 0；首轮 DEL 未命中 | Redis 5 Windows 构建 `--scan` 不可用；redis-cli 输出 CRLF 使键名带 `\r` | 改用 `KEYS '*'` 枚举 + `tr -d '\r'` 去回车后逐键显式 `DEL`（13→0），证据键名脱敏 | 复扫 DB2 DBSIZE=0；未用 FLUSHDB |
| **DV-F6-07** | 根 plan 旧表述：`manifest.json` appid 为空/三处不一致 | 旧基线已过时（F4 后已填 `wxb777aa786d0e9363`） | F6 回写订正：三处一致；顶层 `manifest.json:3 "appid":""` 为 5+App 字段不适用小程序 | 证据 `F6-T00-baseline.txt`、`F6-T03-mp-gate.txt` |
| **DV-F6-08** | 首版 CDP 脚本连续 hash 导航出现瞬时 toast「请求失败」 | 页面快速切换导致上一页请求被中断（非产品缺陷） | 改为每路由独立完整装载（`/?f6=n#/...`）复测 | 全页 `toast=""`、console errors=0、API 42/42 HTTP 200 |
| **DV-F6-09** | `git diff --stat` UserController 78 行变更 | 进入 F6 前工作区已有未提交 Javadoc 改动 | 仅追加 2 行 `@AuthCheck`，不回退/不修改既有差异 | 行为回归见 `F6-T08-http.txt` |

### 9.2 外部前置（EXT-F6，不冒充通过）

- **EXT-F6-01** appid 归属确认；**EXT-F6-02** 三类 https 合法域名登记；**EXT-F6-03** 隐私协议发布；**EXT-F6-04** 真实凭据真实 code 联调；**EXT-F6-05** getPhoneNumber 真机；**EXT-F6-06** openDocument 真机；**EXT-F6-07** 生产域名/HTTPS/Nginx 部署；**EXT-F6-08** 真实 COS 凭据 + `/file/upload` 正向可达。详见 `F6-release-checklist.md` §4。
- **TD-F6-01**（新登记缺口）：prod 缺 `CASP_KNIFE4J_USERNAME/PASSWORD` 启动成功，且未解析占位符字面值成为有效 Basic 凭据（无认证/空凭据仍 401）。按 D-5 不擅自加守卫，已列检查单硬前置。

### 9.3 边界（BD-F6）

- **BD-F6-01**：本轮未重跑 MP 模拟器 23 页自动化（F6 小程序源码零改动）；由 type-check/build:mp-weixin/产物静态核验 + wx stub 契约 + H5 同源逻辑 CDP + F4/F5 模拟器全量证据覆盖（`F6-T08-mp-regress.txt`）。建议发布前按 F5 脚本做候选包真机/模拟器冒烟。
- 全库恢复演练与物理回滚不做（D-8）；真实生产部署不做（D-10）。

### 9.4 凭据清理小节

- 已删：`target/f6-tmp/`（随机口令、admin/student token、登录响应、stub 脚本、上传样本）、Temp 静态服务脚本与 Chrome 临时 profile、`.env.production.local`、`target/f6-backup/dump.err`、根 `c[x]` 与空目录 9222/9223/9224。
- 复扫：工作区（排除 `.git`/`node_modules`）口令/token 字面值命中 **0**；`target/fx-http/F6-*` 明文 11 位手机号命中 **0**；证据仅保留 id/token 长度/脱敏手机号。
- 保留（必要发布资产，非明文凭据）：`target/f6-backup/casp_db-pre-f6-21-30-37.sql`（发布前备份，含密码密文）、`springboot-init-pre-f6.jar`、`target/fx-http/F6-*`、运行日志（无凭据值）。

---

## §10 对后续发布上线阶段的交接

1. **可发布判定**：本地门禁 G-F6-2/3/5/6/7 达成；G-F6-1 条件达成（小程序待 EXT-F6-01～06）；G-F6-4 外部阻塞（EXT-F6-08）。正式发布前须逐项解除 `F6-release-checklist.md` §4 外部前置并重打包（替换 `.env.production` 占位域名 + 注入生产 env）。
2. **发布硬前置**：生产 env 全量注入（含 COS 4 变量 fail-fast 新守卫、knife4j 2 变量、checkin secret、WX 凭据、`CASP_WX_STUB_ENABLED` 不得为 true、可选 `CASP_COS_HOST`）；`mysqldump` 备份校验；替换前端域名并重跑 `type-check`/双端 build。
3. **OBS 处置**：OBS-F5-01（`/user/get/vo` 仅登录、`/user/list/page/vo` admin）与 OBS-F5-02（已绑定再 bind 另一账号拒绝 40334，不软删原账号）已修复并回归；OBS-F5-03/04/05 按 D-6 只记录不修，前端已规避。
4. **回滚**：接口级 <60s（`CASP_WX_ENABLED=false` 重启，实测 9.98s）；应用级 ≤300s（回退 r8 jar，实测 9.07s）；手动步骤见 `F6-release-rollback-record.md`。
5. **后续补丁建议**：TD-F6-01（prod 启动校验 knife4j 凭据非空）；测试通知清理（避免全量测试污染共享库）；`CASP_COS_HOST` 在上传真实成功后复验 URL；`SORT_ORDER_DESC` 与 TD-19/TD-20 维持原登记。
6. **数据/环境终态**：DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426，operation_log=931 只增）；Redis DB2=0/DB1=0，6379 存活；MySQL 3306/33060 存活；自建进程/端口清零；未 commit。

---

## §11 证据产物索引

| 分类 | 文件 |
| --- | --- |
| 基线/备份 | `target/fx-http/F6-T00-baseline.txt`、`F6-T07-backup.txt`、`target/f6-backup/casp_db-pre-f6-21-30-37.sql`、`springboot-init-pre-f6.jar` |
| 后端改动/构建 | `F6-T02-backend-fix.txt`、`F6-T02-diff.txt`、`F6-T08-mvn-test.log`、`F6-T08-package.log`、`target/f6-retest.log`、`target/f6-full-test.log`、`target/f6-package.log` |
| 夹具/契约 | `F6-T03-fixtures.txt`、`F6-T03-wx-stub.txt`、`F6-T03-mp-gate.txt`、`F6-T03-mp-build-scan.txt` |
| H5 专项 | `F6-T04-h5-gate.txt`、`F6-T04-h5-export.txt`、`F6-T04-h5-export.xlsx`、`F6-T04-cors.txt`、`F6-T08-build-h5-prod.log`、`F6-T08-build-h5.log` |
| 共用项/守卫 | `F6-T05-knife4j.txt`、`F6-T08-prod-guards.txt`、`F6-T06-upload.txt`、`target/f6-prod-guard-full.log`、`target/f6-guard-{1..6}.log` |
| 回滚 | `F6-T07-rollback.txt`、`target/f6-rollback-interface.log`、`target/f6-rollback-app.log`、`F6-release-rollback-record.md` |
| 回归/静态 | `F6-T08-api-docs.json`、`F6-T08-http.txt`、`F6-T08-type-check.log`、`F6-T08-build-mp.log`、`F6-T08-scan.txt`、`F6-T08-generated-sha.txt`、`F6-T08-protected-diff.txt`、`F6-T08-mp-regress.txt` |
| 清理/对账 | `F6-T09-cleanup.txt`、`F6-T09-reconcile.txt`、`F6-T09-redis.txt`、`F6-T09-cred-scan.txt`、`F6-T09-env-final.txt` |
| 上线交付 | `F6-release-checklist.md`、`F6-release-rollback-record.md` |
| 运行日志 | `target/f6-app.log`、`target/f6-app-stub.log`、`target/f6-app-dev2.log`、`target/f6-prod-guard-full.log`、`target/f6-guard-*.log`、`target/f6-rollback-*.log` |
