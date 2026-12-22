# R9 交付与上线阶段任务书（M10 / G10）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R9 交付与上线**（M10 验收与交付 + G10 门禁） |
| 主题前缀 | `R9-delivery-11-24-30`（与 plan/build 共用，不另取时间戳） |
| 落盘目录 | `doc/2026-12-18/`（连字符日期；`doc/2026_12_16/` 只读不改） |
| 编写时间 | 2026-12-18 |
| 依据 | [R9-delivery-11-24-30-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R9-delivery-11-24-30-plan.md)（已批准 D-0～D-7 默认口径） |
| 出口 | **G10**：65/65 业务接口冒烟、全量 77 测试 0 失败、`mvn clean package` 成功且证据保护、接口清单/环境清单/发布回滚手册/回滚演练（接口级 <60s、应用级 ≤300s）/DoD 签署单；TD-11/12/16/17 关闭、TD-21 防误开 guard + 分支 B 登记（外部阻塞）、TD-10 决策、TD-19/20 评估、TD-05 待决策 |
| 编码/构建基线 | Spring Boot 2.7.2 / Java 8 Corretto 8u514 / MyBatis-Plus 3.5.2 / MySQL 8.0.46 `casp_db` / Redis 5 database 2（PID 27000）；`map-underscore-to-camel-case:false`；`deleteTime` 逻辑删除；`IdType.AUTO`；Long→String；无 validation；保留账号 id=1/2/4/5；基线 65 业务接口 / 67 api-docs 键 / 77 测试（76 执行 + 1 既有 skip `CosManagerTest`）/ notification 426 / operation_log 112（只追加）/ Redis db2 0 |

> **批准口径锁定（D-0～D-7 摘要，施工不得悄悄改口径）**
>
> - **D-0**：Build 第一动作 `mysqldump --login-path=casp ... --databases casp_db` 到 `target/r9-backup/casp_db-pre-r9-<HH-mm-ss>.sql`（记录字节/SHA256），备份先于任何测试/HTTP/写库；零 DDL、不执行 `create_table.sql`、零物理 DELETE/TRUNCATE；`mvn clean` 前把 `target/r5-backup`、`r6-backup`、`r7-backup`、`r8-backup`、`r9-backup`、`r5-http`–`r8-http` 及既有 `target/r*.log` 复制到仓库根 `.r9-preserve/`，clean 后恢复并 SHA/文件数校验再删 `.r9-preserve/`；R9 夹具前缀 `r9`/`R9`/`r9admin_`/`r9stu_`/`r9openid_`/`r9union_` + 时间戳/nano；清理仅带主键 + 前缀条件 `UPDATE ... SET deleteTime=NOW()` 或 MP 逻辑删除；保留账号 id=1/2/4/5、notification 426、R2–R8 逻辑删除物理行、`operation_log` 112 行只追加不删不改；不改冻结文件；不 `git commit`。
> - **D-1**：仅授权修改 `application.yml`、`application-prod.yml`、`application-test.yml`（凭据 env 占位，dev 保留本地默认；prod/test 无明文口令；prod 保留 `spring.redis.database:1` 语义并新增 `casp.checkin.secret: ${CASP_CHECKIN_SECRET:}`）、`CheckInCodeManager.java`（secret 空白 fail-fast，不打印值）、以及 D-2 的 `WxMiniConfig.java`；不改 `pom.xml`。验证 prod 配齐 env 可启动、缺 `CASP_DB_*`/`CASP_CHECKIN_SECRET` 等 fail-fast（不写任何真实凭据到文件/证据）。
> - **D-2**：`WxMiniConfig` 加 guard：prod profile + `casp.wx.stub-enabled=true` → 启动失败；prod profile + `enabled=true` 且 appid/secret 空白 → 启动失败；日志不打印 secret。**默认分支 B**（环境无 `WX_MINI_APPID`/`WX_MINI_SECRET`/真机）：默认 jar 5 端点 40330；仅 `CASP_WX_ENABLED=true`（stub 未开）伪造 code 登录返回 40331 证明未入桩；输出真实微信联调 SOP 与核对表；**TD-21 保持 open 作为外部发布阻塞项，G10 签署单不得写无条件全绿**。若用户提供真实凭据+真机则执行分支 A 并关闭 TD-21。
> - **D-3**：不新增三件套之外 md；交付物全部写入同前缀 `build.md` 专章：§12 接口清单与调用示例（65 行 + 公共约定 + 示例）、§13 环境配置清单、§14 发布与回滚步骤、§15 回滚演练记录、§16 DoD 自检与交付签署单；原始 api-docs 存 `target/r9-http/api-docs-r9.json`。
> - **D-4**：65 业务接口全量冒烟（`User` 14 + `ActivityCategory` 5 + `Activity` 11 + `ActivitySignUp` 6 + `ActivityCheckIn` 5 + `StudentCredit` 5 + `ActivityFeedback` 4 + `Notification` 6 + `OperationLog` 1 + `Dashboard` 2 + `WxMiniAuth` 5 + `File` 1 = 65）；临时管理员/学生夹具用 API 注册 + SQL 设置 `userRole='admin'`/`studentNo`（保留账号不触碰）；允许 SQL 调整 R9 自有 activity 时间窗并记录前后值；`/file/upload` 完成 40100 / 40000 / 合法 multipart 边界（无 COS 凭据预期 50001，不伪造成功）；`/wx/mini/*` 正向用 stub；HTTP 审计追加行只追加登记 112+N；通知副作用清理恢复 426。
> - **D-5**：clean 前复制 R8 jar 到 `target/r9-backup/springboot-init-r8.jar`；接口级回滚 = 停 R9 jar → 默认关闭（`CASP_WX_ENABLED=false`）重启 → 5 `/wx/mini/*` 均 40330 + Web 正常，实测 <60s；应用级回滚 = 停 R9 jar → 启动 R8 jar → Started + api-docs 67 + 关键接口正常，实测 ≤300s → 停 R8 jar 恢复 R9 jar；数据库回滚仅校验备份（SHA/9 表 CREATE TABLE/Dump completed），不做全库恢复演练。
> - **D-6**：TD-10 保留 ES starter 不删并形成决策记录；TD-19/TD-20 输出评估（方案对比 + 生产规避 + 触发条件），零 DDL 不改、保持 open/已接受风险；TD-05 待产品决策；不新增依赖/错误码。
> - **D-7**：不新增业务接口/不改业务语义/不 DDL/不删 operation_log/不 `git commit`；允许按 D-0 保护后执行 `mvn clean package -DskipTests`；改动仅 D-1/D-2 授权的 5 文件；build 完成后 task 全勾选、根 plan 回写 **v2.9** 十处、中文汇报。

---

## 0. 实施顺序

```
T1 备份 + 保护 target 证据/旧 jar（.r9-preserve）
  → T2 配置安全改造（3 yml + CheckInCodeManager + WxMiniConfig）
  → T3 clean package + 全量 mvn test + 恢复 .r9-preserve + 测试通知副作用清理
  → T4 冷启动 R9 jar + api-docs 67 + 默认关闭/stub 专项启动验证（T-DL09 开关）
  → T5 创建 R9 夹具（临时 admin/学生/分类/活动，SQL 辅助）
  → T6 全量接口冒烟 T-DL01～T-DL10（65 端点）
  → T7 T-DL11 端点矩阵 + T-DL12 并发/幂等/状态机补证
  → T8 回滚演练 T-DL13（接口级 <60s / 应用级 ≤300s）
  → T9 配置安全/TD 验证 T-DL14 + 清理/对账/凭据/合规/停机 T-DL15
  → T10 写 build.md（含 §12–§16 交付专章）
  → T11 勾选 task、回写根 plan v2.9（十处）、自检、中文汇报
```

---

## 1. 任务清单（可勾选）

### T1 备份与证据保护（先于任何写库/测试/HTTP）

- [x] **T1-1 基线快照**：记录 `date`、`git log --oneline -3`、`git status --short | wc -l`（预期 129）、`netstat` 端口（8101 FREE、3306/6379 LISTENING）、Redis db2 `DBSIZE`（预期 0）、活跃表行数（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426/operation_log=112）、`user`/各表 `SHOW INDEX` 与 `SHOW CREATE TABLE` 摘要、关键文件 mtime/SHA（`sql/create_table.sql`、`MainApplication`、`LogInterceptor`、`AuthInterceptor`、`LoginTokenInterceptor`、`OperationLogAspect`、`GlobalExceptionHandler`、`MyBatisPlusConfig`、`WxMpController`、`WxOpenConfig`、`CorsConfig`、`pom.xml`、三份 yml、`CheckInCodeManager`、`WxMiniConfig`）→ `target/r9-http/T-DL00-baseline.txt`、`T-DL15-frozen-sha-before.txt`。
- [x] **T1-2 全量备份（Build 第一写动作）**：`mkdir -p target/r9-backup`；执行 `"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe" --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db > target/r9-backup/casp_db-pre-r9-<HH-mm-ss>.sql`；记录 rc、字节数、SHA256、`grep -c "CREATE TABLE"`=9、`Dump completed` 标记 → `target/r9-http/T-DL00-backup.txt`；**不得先跑任何测试/HTTP/写库**。
- [x] **T1-3 保存 R8 jar 作为回滚制品**：复制 `target/springboot-init-0.0.1-SNAPSHOT.jar`（R8 构建 jar，校验存在与时间/字节）到 `target/r9-backup/springboot-init-r8.jar`，记录 SHA256 → `T-DL00-preserve-sha.txt`。
- [x] **T1-4 保护 target 历史证据**：创建仓库根 `.r9-preserve/`，复制 `target/r5-backup`（若存在）、`target/r6-backup`、`target/r7-backup`、`target/r8-backup`、`target/r9-backup`、`target/r5-http`、`target/r6-http`、`target/r7-http`、`target/r8-http` 及 `target/r*.log` 到 `.r9-preserve/`（保持目录名）；逐项记录文件数/关键文件 SHA256 → `T-DL00-preserve-sha.txt`。确认 `.r9-preserve/` 在 `target/` 外，不会被 `mvn clean` 删除。
- [x] **T1-5 保存基线通知/审计快照**：复制 `target/r8-http/T-WX10-notification-current.tsv` 与 `T-WX10-oplog-new-rows.txt` 等供 R9 对比（若已随 target/r8-http 复制到 `.r9-preserve/r8-http` 即可）；导出 `operation_log` id≤112 快照到 `target/r9-http/T-DL15-oplog-baseline-112.tsv`；导出 notification `id,isRead,readTime` 到 `target/r9-http/T-DL15-notification-before.tsv`（426 行）。

### T2 配置安全改造与防误开 guard（仅 5 文件）

- [x] **T2-1 `application.yml`**：仅将 `spring.datasource.url/username/password` 改为 `${CASP_DB_URL:jdbc:mysql://localhost:3306/casp_db}`、`${CASP_DB_USERNAME:root}`、`${CASP_DB_PASSWORD:password}`；不改端口 8101/context `/api`/profiles dev/redis/`wx.miniapp`/`casp.wx.*`/其他配置；保持 dev 默认可启动。
- [x] **T2-2 `application-prod.yml`**：移除明文 DB/Redis/ES/knife4j 口令，改为：`url: ${CASP_DB_URL}`、`username: ${CASP_DB_USERNAME}`、`password: ${CASP_DB_PASSWORD}`；`redis.database: ${CASP_REDIS_DATABASE:1}`、`host: ${REDIS_HOST:localhost}`、`port: ${REDIS_PORT:6379}`、`password: ${REDIS_PASSWORD:}`；`elasticsearch.uris: ${CASP_ES_URIS:http://localhost:9200}`、`username: ${CASP_ES_USERNAME:}`、`password: ${CASP_ES_PASSWORD:}`；`knife4j.basic.username: ${CASP_KNIFE4J_USERNAME}`、`password: ${CASP_KNIFE4J_PASSWORD}`；新增 `casp.checkin.secret: ${CASP_CHECKIN_SECRET:}`；保留 `mybatis-plus.log-impl: ''`、`knife4j.basic.enable: true`、server.port 8101。
- [x] **T2-3 `application-test.yml`**：将重复明文 datasource/redis/ES 改同一组 env 占位（DB 无默认 `${CASP_DB_URL}`/`${CASP_DB_USERNAME}`/`${CASP_DB_PASSWORD}`；Redis `${REDIS_HOST:localhost}`/`${REDIS_PORT:6379}`/`${CASP_REDIS_DATABASE:1}`/`${REDIS_PASSWORD:}`；ES `${CASP_ES_URIS:http://localhost:9200}`/`${CASP_ES_USERNAME:}`/`${CASP_ES_PASSWORD:}`）；无明文口令。
- [x] **T2-4 `CheckInCodeManager.java`**：构造器保留 `@Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}")`，增加 `if (StringUtils.isBlank(secret)) throw new IllegalStateException("签到码密钥未配置");`（若未导入 `org.apache.commons.lang3.StringUtils` 则补 import；消息不含密钥值）；不改 HMAC 算法/常量/公开方法；Javadoc 可注明 prod 需 `CASP_CHECKIN_SECRET`。
- [x] **T2-5 `WxMiniConfig.java`**：`@Bean wxMaService` 方法增加 `WxMiniProperties wxMiniProperties, Environment environment` 参数；检测 active profiles（`environment.getActiveProfiles()` 任一 `prod` 忽略大小写）：`prod && stubEnabled` → 抛 `IllegalStateException("生产环境禁止启用微信测试桩")`；`prod && enabled && (blank(appid) || blank(secret))` → 抛 `IllegalStateException("生产环境开启小程序功能必须配置 appid/secret")`；其余装配逻辑不变，日志继续仅打 `appIdConfigured` 布尔，不打印 secret/appid 全值。
- [x] **T2-6 改动范围核对**：`git diff -- <5 文件>` 核对仅上述改动；确认 `pom.xml` 与冻结文件未变（`git status --short` 及 mtime/SHA 对比）；无新增业务文件/测试类。

### T3 clean 构建、全量测试与测试副作用清理

- [x] **T3-1 执行 clean 前复核**：确认 `.r9-preserve/` 完整含 `r9-backup`（含本阶段 SQL 备份与 R8 jar）及历史备份/证据；记录 `.r9-preserve` 文件数与 SHA；确认 8101 FREE。
- [x] **T3-2 `mvn clean package -DskipTests`**：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；执行 `./mvnw.cmd clean package -DskipTests > target/r9-package.log 2>&1`；预期 BUILD SUCCESS；记录 jar 字节数/时间；确认 `target/` 内旧 evidence 被清（符合预期，由 T3-4 恢复）。 【受控偏离 · 以 DV-R9-01 为准】clean 后 T1 写入 target/r9-http 的基线证据被清空，因 clean 前未写库已重建；【DV-R9-02】修正 guard 后追加增量 `package -DskipTests`（target/r9-package-dv02.log，最终 jar）以保护历史证据，未二次 clean
- [x] **T3-3 全量 `mvn test`**：执行 `./mvnw.cmd test > target/r9-full-test.log 2>&1`；核对 surefire 汇总 `Tests run: 77, Failures: 0, Errors: 0, Skipped: 1`（唯一 skip 为既有 `CosManagerTest`）；若失败先定位修复（只允许授权范围内），按 DV 记录并重跑；记录测试生成的 notification（新增活跃 id>1202）与 operation_log 追加行数。
- [x] **T3-4 恢复 `.r9-preserve` 并校验**：将 `.r9-preserve/` 内容复制回 `target/`（`r5-backup`、`r6-backup`、`r7-backup`、`r8-backup`、`r9-backup`、`r5-http`–`r8-http`、`r*.log`）；复核关键文件（R9 备份 SQL、R8 jar、R8 备份 SQL、R7/R6 备份 SQL）SHA256 与文件数不变 → `T-DL00-preserve-sha.txt`；**暂不删除** `.r9-preserve/`（收尾确认恢复后删除并记录）。 【受控偏离 · 以 DV-R9-04 为准】删除前最后一次 diff 巡检输出异常，恢复完整性以 T3-4 的 906/906 SHA 清单与关键文件 SHA/文件数复核为准
- [x] **T3-5 测试通知副作用清理**：先 `SELECT COUNT(*)` 统计 `notification WHERE deleteTime IS NULL AND id>1202 AND createTime>='2026-12-18 11:24:30'`（或本轮实测起始时间；仅清理本次全量测试生成行，保留 426 基线）；执行带 id/条件逻辑删除（`UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND id>1202 AND createTime>='<R9 start>'`，不用物理 DELETE）；记录 affected；验证 `notification` alive=426 且与 `T-DL15-notification-before.tsv` 逐行 diff 为空；`operation_log` 新增行登记（不删，最终 N 随全部阶段累加）。

### T4 冷启动与 api-docs

- [x] **T4-1 启动 R9 jar（dev 默认）**：以 `"/c/Users/joel/.jdks/corretto-1.8.0_514/bin/java.exe" -jar target/springboot-init-0.0.1-SNAPSHOT.jar > target/r9-app.log 2>&1 &`（后台，记录 PID/command id）；等待 `Started MainApplication`；确认无 `Unknown column`/Bean 冲突；记录 Started 耗时/PID。
- [x] **T4-2 api-docs 抓取与核对**：`curl.exe -s http://127.0.0.1:8101/api/v2/api-docs -o target/r9-http/api-docs-r9.json`；Python 统计 keys=**67**、业务键=65、与 R8 `T-WX00-api-docs-after.json` diff `new=[] gone=[]` → `T-DL00-api-docs-keydiff.txt`；确认 Redis db2 `DBSIZE=0`；默认配置下 `/wx/mini/*` 5 端点全 40330（可并入 T-DL09 记录）。
- [x] **T4-3 停止默认 jar**（若后续需切换启动参数则停掉并确认 8101 FREE；T5 夹具创建阶段可用默认 dev jar，T6 小程序冒烟前切 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true`；每次切换记录 PID/日志）。

### T5 R9 夹具与数据准备

- [x] **T5-1 记录夹具策略与起始 id**：记录各表当前最大 id 与活跃行数（user/activity_category/activity/activity_sign_up/activity_check_in/student_credit_record/activity_feedback/notification/operation_log），生成 `target/r9-http/T-DL15-fixture-ids.txt` 初始内容；声明所有 R9 夹具 id 在后续步骤逐项追加。
- [x] **T5-2 临时管理员夹具**：通过 `POST /api/user/register` 注册 `r9admin_<ts>`（测试口令，不复用/不改保留账号），随后 SQL `UPDATE user SET userRole='admin', userName='R9-临时管理员' WHERE id=<id> AND userAccount='r9admin_<ts>'`（记录前后值、受影响 1 行）；用该账号 `POST /api/user/login` 获取 token（只存 shell/临时文件，不写文档），验证 `/api/user/get/login` 返回 role=admin；记录 userId 到 fixture ids。
- [x] **T5-3 临时学生/绑定目标/参与学生夹具**：注册 `r9stu_<ts>1..N`（测试口令），SQL 设置 `studentNo='r9stu_no_<ts>_1..N'`、`userName='R9-学生N'`（记录 id/前后值）；至少 1 个用于绑定目标（带 `studentNo`、已知口令），其余用于报名/签到/学分/评价/通知/限流等；所有口令仅测试用临时值，收尾清理证据。
- [x] **T5-4 分类/活动夹具**：通过管理端接口（临时 admin）创建 R9 分类 `R9-分类-<ts>`（code `r9cat<ts>`）与多活动夹具（R9 标题前缀）：至少覆盖已通过/进行中/已结束/待审核/驳回/取消/删除场景（按业务接口能力合法流转），记录 activity ids/category id 到 fixture ids；时间窗可通过 SQL 调整 R9 自有 activity 的 `startTime/endTime/signUpStartTime/signUpEndTime`（记录更新前后值；不影响保留活动 2 条/种子分类 5 条）。
- [x] **T5-5 夹具基线确认**：确认未触碰保留账号 id=1/2/4/5、notification 426、operation_log 既有 112 行完整；确认 R9 夹具前缀/id 清单完整。

### T6 全量接口冒烟（T-DL01～T-DL10，65 端点）

- [x] **T6-1 T-DL01 用户域 14 接口**：按顺序调用 `/user/register`（新 R9 用户）、`/user/login`（返回 loginToken）、`/user/get/login`（token 与 cookie 两种方式）、`/user/get`、`/user/get/vo`、`/user/list/page`（admin）、`/user/list/page/vo`（admin）、`/user/add`（admin 建 r9 用户）、`/user/update`（admin 改 r9 用户资料/角色限定为 user）、`/user/update/my`（r9 用户改自己昵称/头像等）、`/user/reset/password`（admin 重置 r9 用户口令，随后用新口令登录验证）、`/user/ban`（admin 对 r9 夹具 ban true 再 ban false；被 ban 登录/访问 40300）、`/user/delete`（admin 逻辑删除 r9 夹具，再用该账号登录失败）；记录每条响应摘要与业务 code → `T-DL01-user-*.json`、`T-DL01-summary.txt`；负控：匿名 40100、普通用户调 admin 接口 40101、参数空 40000。 【DV-R9-03】`register {}` 既有返回 HTTP 200 空体，未改业务语义
- [x] **T6-2 T-DL02 分类 5 + 活动 11 接口**：`/activityCategory/list`、`/activityCategory/list/page`（admin）、`/activityCategory/add`、`/activityCategory/update`、`/activityCategory/delete`（删除 R9 新建空分类成功；删除被活动引用的 R9 分类 → 40321 负控）；`/activity/add`（多条 r9 活动）、`/activity/edit`、`/activity/audit`（admin 通过/驳回）、`/activity/cancel`、`/activity/delete`（删除独立 R9 活动）、`/activity/get/vo`、`/activity/list/page/vo`（公开只显示 status=1；负控未登录可访问）、`/activity/my/list/page/vo`、`/activity/admin/list/page`（admin）、`/activity/recount`（admin/发起人）、`/activity/statistics`；每条记录摘要/关键字段 → `T-DL02-*.json`、`T-DL02-summary.txt`；负控：越权 40310/40101、参数/状态非法 40000/业务码。
- [x] **T6-3 T-DL03 报名 6 接口**：对已通过活动 `/activitySignUp/add`（普通报名 + 需审核报名场景）、`/activitySignUp/my/list/page/vo`、`/activitySignUp/list/page/vo`（发起人/admin，越权学生 40310）、`/activitySignUp/audit`（admin 通过/驳回）、`/activitySignUp/cancel`、`/activitySignUp/export`（HTTP 200、`PK` 魔数、`Content-Type` xlsx/中文文件名；保存 `T-DL03-export.xlsx` 并校验）；负控：重复报名 40314、名额满 40313（如需夹具）、匿名 40100、越权 40310 → `T-DL03-summary.txt`。
- [x] **T6-4 T-DL04 签到 5 接口 + HMAC**：准备可签到窗口的 R9 已通过活动 + 已签到报名（SQL 活动时间窗夹具记录）；调用 `GET /activityCheckIn/code`（发起人/admin；普通学生 40310）、`POST /activityCheckIn/do`（有效码成功）、`POST /activityCheckIn/manual`（补签含 reason）、`POST /activityCheckIn/invalid`（作废含 reason）、`POST /activityCheckIn/list/page/vo`；负控：错误/过期码 40317、未报名 40315、重复签到 40316、越权 40310、非签到时间 40311；使用 openssl 按时间片 HMAC 规则独立复算 `/code` 前 6 位（记录命令与比对结果）→ `T-DL04-summary.txt`、`T-DL04-hmac.txt`；状态机/爽约 Job 由全量测试证明并在摘要标注（若需 HTTP 触发则等待 Job 周期并记录）。
- [x] **T6-5 T-DL05 学分 5 接口**：对已有已签到（signup status=3）的 R9 活动调用 `/studentCredit/grant`（首次发放成功/重复发放返回 `{total:N,success:0,skip:N}` 且活跃行不变）、`/studentCredit/my/list/page/vo`（学生本人）、`/studentCredit/my/summary`（三类型固定顺序补零）、`/studentCredit/list/page/vo`（admin）、`/studentCredit/export`（xlsx 7 列 `T-DL05-export.xlsx`）；负控 40100/40101/40310/40000 → `T-DL05-summary.txt`+响应文件。
- [x] **T6-6 T-DL06 评价 4 接口**：对已结束 R9 活动 `/activityFeedback/add`（同人重复提交覆写同一 id）、`/activityFeedback/my/list/page/vo`、`/activityFeedback/list/page/vo`（匿名可访，avgScore/totalCount/分布与独立 SQL 对照留证）、`/activityFeedback/delete`（本人/admin/越权 40310/重复删除 40400）；负控未结束 40318、无资格 40315 → `T-DL06-summary.txt`+响应文件。
- [x] **T6-7 T-DL07 通知 6 接口**：R9 学生 token 调 `/notification/list/page/vo`、`/notification/unread/count`、`/notification/read`、`/notification/read/all`、`/notification/delete`；admin 调 `/notification/send` 群发给 R9 夹具用户（非 admin 40101）；校验未读数增减/幂等/越权 40310/40400、发送去重/边界 → `T-DL07-summary.txt`+响应文件；记录 R9 生成通知 id 清单用于清理。
- [x] **T6-8 T-DL08 审计与看板 3 接口**：admin `POST /operationLog/list/page`（筛选/分页/排序/非法参数 40000；匿名 40100/学生 40101）；`GET /dashboard/overview`、`GET /dashboard/activity/trend?days=7|1|30|0|31|-1|abc`（admin；非法 40000）；独立 SQL 复算 overview/trend 与响应逐值/逐日一致 → `T-DL08-summary.txt`、`T-DL08-dashboard-sql.txt`；记录 `operation_log` 当前总数与新增行数、`/wx/%` 行=0 → `T-DL08-oplog-delta.txt`。
- [x] **T6-9 T-DL09 小程序 5 接口（stub）+ 开关/桩关闭**：停默认 jar；以 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true` 启动 R9 jar（记录 PID/日志 `target/r9-app-wxstub.log`）；用 `stub|<r9openid_ts>||n1` 调 `/wx/mini/login`（首建/复登同 userId 新 token）、`GET /wx/mini/session`、`POST /wx/mini/phone`（`stub-phone|13800001234|n` → `138****1234`，不写库）、`POST /wx/mini/bind`（使用 T5-3 绑定目标 studentNo+口令，验证占位归并/Redis auth·sess·idx 迁移/`/session` 返回目标）、`POST /wx/mini/logout`（sess/auth/idx 三 key 不存在、旧 token 40100、重复 logout 40100）；负控：重复绑定 40336、错密/限流 40337、无 token 40100、参数 40000；再验证默认 jar（不设 `CASP_WX_ENABLED`）5 端点全 40330、仅 `CASP_WX_ENABLED=true`（不设 stub）用伪造 code 调 login 返回 **40331**（证明未入桩），并扫描响应/日志无 sessionKey/明文手机号 → `T-DL09-*.json`、`T-DL09-switch-stub-off.txt`、`T-DL09-redis.txt`。
- [x] **T6-10 T-DL10 文件上传 1 接口与边界**：`POST /file/upload`：未登录 → 40100；登录但非法 `biz` → 40000；登录 + 合法 `biz=user_avatar` + 小 png/jpg multipart → 记录实际响应（无 COS 凭据预期 50001 上传失败，记为外部 COS 占位边界，不伪造成功）→ `T-DL10-file-*.json`、`T-DL10-summary.txt`；若环境提供可用 COS 凭据则补充成功上传证据并更新状态。 【受控偏离 · 以 DV-R9-05 为准】合法 multipart 实际返回系统错误 code=50000（非 50001），记为外部 COS 占位边界，未伪造成功

### T7 端点矩阵与并发/幂等/状态机补证

- [x] **T7-1 T-DL11 65 端点矩阵汇总**：将 T6-1～T6-10 实际调用记录汇总为 65 行（方法+路径+鉴权+结果 code/HTTP+证据文件+PASS/BOUNDARY），核对每端点至少命中 1 次；统计 `total=65 / hit=65 / pass=64 / boundary=1(file/upload COS) / fail=0`（按实际），生成 `target/r9-http/T-DL11-endpoint-matrix.txt`、`.csv`；核对 api-docs 67 键与 65 业务键映射无遗漏/多余。
- [x] **T7-2 T-DL12 并发与幂等 HTTP 补证**：在 R9 夹具上执行：① 50 线程抢 10 名额活动 → 恰 10 成功、40 个 40313、`currentParticipants=10`、结果文件；② 重复 `/studentCredit/grant` → 全 skip、活跃学分行不变；③ 评价重复提交 → 同一 id 覆写、活跃行 1；④ 小程序同 code 重放 40331、20 并发同 openid 活跃行 1；⑤ logout 三 key 清零/旧 token 40100；保存摘要 `T-DL12-concurrency-summary.txt`（含线程数/成功/失败码分布/独立 SQL 核对）；状态机（Job 流转/爽约）由全量测试对应测试类覆盖并在摘要中列明测试类名与日志行。
- [x] **T7-3 名额/汇总对账中间核验**：对 R9 夹具活动执行名额差额 SQL（`currentParticipants` vs 有效报名 `status IN (0,1,3)`）与学分汇总 SQL，记录结果并确认与 HTTP 摘要一致（清理前）。

### T8 回滚演练（T-DL13）

- [x] **T8-1 接口级回滚演练**：记录起止 `date +%s.%N`；停当前 R9 jar（记录 PID）→ 以默认 `CASP_WX_ENABLED=false` 启动 R9 jar（日志 `target/r9-rollback-interface.log`）→ 等待 Started → 验证 5 个 `/wx/mini/*` 均 **40330**、`/api/activityCategory/list` code=0 → 停止/或继续；计算耗时需 **<60s**；证据 `T-DL13-rollback-interface.txt`（包含命令/时间戳/耗时/响应摘要/日志路径）。
- [x] **T8-2 应用级回滚演练**：记录起始时间；停 R9 jar → 启动 `target/r9-backup/springboot-init-r8.jar`（dev 默认，日志 `target/r9-rollback-app.log`；若 R8 jar 的 `application.yml` 无 D-1 env 但 dev 默认仍可用）→ 等待 Started → 请求 `/api/v2/api-docs` 键数 **67** → `/api/activityCategory/list` code=0 → 记录耗时需 **≤300s**；停 R8 jar（确认 8101 FREE）→ 重启 R9 jar（按最终验收所需默认或 stub 参数，记录日志 `target/r9-app-final.log`）确认 Started；证据 `T-DL13-rollback-app.txt`。
- [x] **T8-3 备份有效性核验**：校验 `target/r9-backup/casp_db-pre-r9-*.sql`（字节/SHA256/`CREATE TABLE` 9/Dump completed）并记录；不执行全库恢复；确认演练未改库（对比活动/用户/notification 行数与 operation_log 仅追加）。

### T9 配置安全验证、对账、清理、合规与停机（T-DL14/T-DL15）

- [x] **T9-1 T-DL14 配置安全与 prod guard 验证**：① 扫描三份 yml 无明文口令（检查 `password: password`/`password: 123456`/`root` 等；允许 `application.yml` dev fallback 占位 `:password` 与 `xxx` 占位）；`git diff --stat` 仅 5 文件；② 停 R9 jar 前/后以 `--spring.profiles.active=prod` 启动测试（记录日志）：缺 `CASP_DB_URL` → fail-fast；配齐 DB/Redis/knife4j/checkin env 但 `CASP_WX_STUB_ENABLED=true` → fail-fast（"生产环境禁止启用微信测试桩"）；配齐 env、`CASP_WX_ENABLED=true` 且 `WX_MINI_APPID`/`WX_MINI_SECRET` 空 → fail-fast（"必须配置 appid/secret"）；配齐全部 env（含 dummy appid/secret、checkin secret）→ 启动成功（尽快停止，避免 Job 写库；前后核对既有 activity/notification），停止确认 8101 FREE；③ 缺 `CASP_CHECKIN_SECRET` 的 prod 启动 → fail-fast（不打印 secret）；④ 默认 dev 启动（T8-2 恢复后）仍成功；写入 `T-DL14-config-security.txt`、`T-DL14-prod-guard-*.log`；⑤ 生成 TD 状态表 `T-DL14-td-status.txt`（TD-11/12/16/17 关闭证据、TD-21 分支 B 结论与 open 外部阻塞、TD-10 决策、TD-19/20 评估结论、TD-05 待决策）。 【受控偏离 · 以 DV-R9-02 为准】prod 缺 CASP_DB_URL 初始非 fail-fast，已在授权文件 WxMiniConfig.java 增加 prod DB env 启动校验并重打包/全量测试/复测全部 guard
- [x] **T9-2 执行 Q1–Q7 对账**：按 plan §4.2 逐条执行 SQL/Redis/文件校验并保存 `T-DL15-Q.txt`（Q1 保留账号/基线行数；Q2 notification 426 逐行 diff；Q3 operation_log 112 行快照 diff + 新增 N；Q4 清理后 R9 残留 0；Q5 名额与唯一性；Q6 Redis 0/端口凭据；Q7 表结构/冻结/备份 SHA）；任何不符先停查原因，不掩盖。
- [x] **T9-3 清理 R9 夹具**：按 `T-DL15-fixture-ids.txt` 与 `r9`/`R9` 前缀执行逻辑删除（每条先 SELECT 计数、再带主键/前缀条件 `UPDATE ... SET deleteTime=NOW()`、记录 affected）：顺序 notification（R9 生成行及业务触发通知）→ activity_feedback → student_credit_record → activity_check_in → activity_sign_up → activity → activity_category → user（含 `wx_` 占位、r9admin/r9stu）；清理后残留扫描 Q4=0；物理行保留记录新增物理行数；**操作 `operation_log` 不清理**，记录终态 112+N；此步骤若涉及 T6 HTTP 生成的临时 token temp files 在 T9-4 清理。
- [x] **T9-4 凭据与临时文件清理**：删除 `target/r9-http/` 中原始含 token/cookie/登录响应全文/含口令请求体/测试密码的临时文件（用 DeleteFile 或安全删除并记录；保留脱敏摘要/断言/矩阵/SQL/Redis 摘要/日志）；复扫保留证据与 `target/r9-*.log` 对收集的 token 字面值与测试口令 0 命中 → `T-DL15-credential-scan.txt`；复扫 `session_key`/`sessionKey` 无新增泄漏；删除 `.r9-preserve/` 前确认恢复完成，删除后记录；确认没有遗留自建 jar/后台进程。 【受控偏离 · 以 DV-R9-04 为准】.r9-preserve 删除前 diff 输出异常，已按 SHA 清单与文件数确认恢复后删除
- [x] **T9-5 停机与合规**：停止所有自建 jar（含 prod guard 测试与回滚演练进程），`netstat` 确认 8101 FREE；确认 MySQL 3306/6379 Redis 存活且 Redis db2 `DBSIZE=0`；执行合规检索：冻结文件 mtime/SHA 未变、`git diff --name-only` 仅 5 授权文件（+ 已存在未提交历史改动）、无 DDL/物理删除、`operation_log` 112 行完整、`session_key` 无入库/日志/响应、`/wx/**` 无 `@OperationLog`、无 validation/新依赖；写 `T-DL15-compliance.txt`、`T-DL15-frozen-sha.txt`、`T-DL15-env.txt`、`T-DL15-cleanup.txt`、`T-DL15-fixture-summary.txt`；`git status --short` 记录。

### T10 Build 文档（同前缀 build.md）

- [x] **T10-1 写 `doc/2026-12-18/R9-delivery-11-24-30-build.md`**：按 plan §0–§17 骨架完成：§0 G10 对照表（G10-1～G10-9，含 TD-21 外部阻塞声明，不得无条件全绿）；§1 交付物清单（5 修改文件、备份/证据、build 专章）；§2 构建与测试（clean package 结果、jar 字节/时间、全量 77/0/0/1 原文、证据保护 SHA）；§3 取证环境/夹具；§4 T-DL00–T-DL15 结果表与关键响应摘要；§5 独立验算；§6 Q1–Q7；§7 清理记录；§8 合规检索；§9 DV-R9-NN（如有）、TD 决策与评估（TD-10/11/12/16/17/19/20/21/05）；§10 对上线/下一阶段交接；§11 证据产物索引；**§12 接口清单与调用示例（65 业务接口全表 + 公共约定 + 典型调用示例，占位符不含真实凭据）**；**§13 环境配置清单（变量表/默认/生产必填/启动命令模板）**；**§14 发布与回滚步骤（步骤/检查表/回滚步骤）**；**§15 回滚演练记录（接口级/应用级实测耗时与证据）**；**§16 DoD 自检与交付签署单（§5.1/M10/§9.3 逐项 + 外部阻塞 TD-21 + 已接受风险 TD-19/20 + COS 占位边界 + 签署结论）**；§17 证据索引。
- [x] **T10-2 文档自检**：核对 build 中所有数字与 `target/r9-http/` 文件一致、链接有效（`computer://`/`file:///` 绝对路径）、无明文口令/token/真实凭据；确认不新增其他 md 文件；D-0～D-7 与实际一致或登记 DV-R9-NN。

### T11 Task 勾选、根 plan v2.9 回写与中文汇报

- [x] **T11-1 勾选 task**：将本文件所有 `- [x]` 改为 `- [x]`（完成后逐项勾选；如实际存在受控偏离，在原条目行末追加「【受控偏离 · 以 DV-R9-NN 为准】…」不涂改原条目）；检查 0 个未勾选。
- [x] **T11-2 回写根 `plan.md` v2.8 → v2.9 十处**（重新 Read 当前根 plan 后编辑）：表头（版本/日期/当前阶段/技术基线：65 接口、67 api-docs、77 测试、MySQL/Redis 现状、备份/清理/TD 终态）；§2 快照标题改 R9 完成后；§2.1 追加 R9 交付行（改 5 文件、冒烟 65/65、77 测试、回滚演练耗时、Q1–Q7、清理、DV/TD）；§2.2 更新配置/环境/测试/微信 guard/缓存现状与缺口；§2.3 追加 G10 闭环/条件结论（明示 TD-21 外部阻塞/COS 占位边界，若适用）；§2.4 更新 TD-10/11/12/16/17 关闭/决策、TD-19/20 评估保持 open、TD-21 分支 B open、TD-05 待决策；§3 R9 行改已完成/条件达成；§4 R9 小节改已完成并挂三件套链接与 KPI；§7 看板 R9 行（G10 条件达成/外部阻塞）；§8 改为上线执行/后续入口（无 R10 代码阶段：上线前凭据/微信真机/COS 准备、生产发布按 build §14、TD 收口、后续 DDL 专项）；§9 追加 v2.9 变更记录行；回写后 Grep 自检无旧版本/旧计数/旧“R9 未开始”表述。
- [x] **T11-3 中文最终汇报**：给出门禁 G10 结论表（含外部阻塞项）、接口 65/测试 77、三件套 `computer://` 链接、关键代码/日志 `file:///` 链接、DV/TD 摘要、数据与环境终态、后续上线入口；不隐藏 TD-21 未关闭/COS 占位边界。

---

## 2. 验收命令与证据路径速查

- Java：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；启动 jar：`"/c/Users/joel/.jdks/corretto-1.8.0_514/bin/java.exe" -jar target/springboot-init-0.0.1-SNAPSHOT.jar`。
- MySQL：`"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe" --login-path=casp --default-character-set=utf8mb4 casp_db -t -e "..."`；备份：`mysqldump.exe --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db`。
- Redis：`"/c/Users/joel/redis/bin/redis-cli.exe" -p 6379 -n 2 DBSIZE`（逐 key 清理前用 `SCAN 0 MATCH '*' COUNT 1000` 去 CRLF；不用 FLUSHDB）。
- HTTP：Git Bash 用 `curl.exe`；JSON body 用 `--data-binary "@target/r9-http/..."`；token 不入文档/不入证据明文文件；收尾 DeleteFile 清理并复扫。
- 证据：`target/r9-backup/`、`target/r9-http/T-DL*.txt|json|csv|xlsx`、`target/r9-*.log`；历史证据恢复回 `target/` 后不变。

## 3. 回滚点与偏差登记

- 代码回滚点：仅 5 文件改动；备份原内容/`git diff` 可恢复；R8 jar 存 `target/r9-backup/springboot-init-r8.jar`。
- 数据回滚点：`target/r9-backup/casp_db-pre-r9-*.sql`（全量 9 表）+ R6/R7/R8 备份保留；零 DDL、R9 仅逻辑删除夹具（物理行保留）；不做物理删除。
- 偏差通道：任何 D-0～D-7 变化记 **DV-R9-NN**，写入 build §9 与根 plan §2.3/§9，task 行末追加标注不涂改；禁止新增未批准接口/错误码/依赖/DDL/真实凭据落盘。
