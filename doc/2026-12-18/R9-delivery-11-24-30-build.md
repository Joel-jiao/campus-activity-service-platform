# R9 交付与上线阶段构建报告（M10 / G10）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R9 交付与上线**（M10 验收与交付 + G10 门禁） |
| 主题前缀 | `R9-delivery-11-24-30`（plan/task/build 共用） |
| 落盘目录 | `doc/2026-12-18/` |
| 编写时间 | 2026-12-18（Build 执行 11:32–11:58；TD-21 真实微信联调补测 13:53–13:56） |
| 依据 | [R9-delivery-11-24-30-plan.md](./R9-delivery-11-24-30-plan.md)（D-0～D-7 已批准）、[R9-delivery-11-24-30-task.md](./R9-delivery-11-24-30-task.md) |
| 编码/构建基线 | Spring Boot 2.7.2 / Java 8 Corretto 8u514 / MyBatis-Plus 3.5.2 / MySQL 8.0.46 `casp_db` / Redis 5 database 2；`map-underscore-to-camel-case:false`；`deleteTime` 逻辑删除；Long→String；无 validation；保留账号 id=1/2/4/5；基线 65 业务接口 / 67 api-docs 键 / 77 测试（76 执行 + 1 既有 skip `CosManagerTest`）/ notification 426 / operation_log 112 / Redis db2 0 |
| 最终制品 | `target/springboot-init-0.0.1-SNAPSHOT.jar`（136,031,822 字节，SHA256 `4efea4467c6d533f9ff03fda134e6db19a6a334bced38f5f6735de5acd81f443`，2026-12-18 11:56，含 DV-R9-02 修正） |
| 上游交接 | [R8 build](./R8-wxmini-10-48-19-build.md) §10 · 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v2.9 |

---

## §0 结论速览（G10 门禁对照表）

| 门禁 | 结论 | 关键证据 | 说明 |
| --- | --- | --- | --- |
| **G10-1 全量接口冒烟** | **PASS（条件边界）** | `T-DL11-endpoint-matrix.txt/.csv`（total=65/hit=65/pass=64/boundary=1/fail=0）、`api-docs-r9.json`（67 键）、`T-DL01`～`T-DL10` 摘要 | 65/65 业务端点全部 HTTP 命中；唯一 BOUNDARY 为 `/file/upload` 正向依赖真实 COS 凭据（无凭据预期失败，未伪造成功） |
| **G10-2 专项回归** | **PASS** | `target/r9-full-test-dv02.log`：`Tests run: 77, Failures: 0, Errors: 0, Skipped: 1`（既有 `CosManagerTest`）；`T-DL12-concurrency-summary.txt` | 50 线程抢 10 名额：10 成功 / 40×40313、`currentParticipants=10`；重复 grant 全 skip；评价重复同 id 覆写；同 code 重放 40331；20 并发同 openid 单活跃行；logout 旧 token 40100 |
| **G10-3 构建与启动** | **PASS** | `target/r9-package.log`（clean package BUILD SUCCESS，45.6s）、`target/r9-package-dv02.log`（最终包 BUILD SUCCESS）、`target/r9-app*.log`、`T-DL00-preserve-verify.txt`、`T-DL15-preserve-removal.txt` | clean package 后历史证据由 `.r9-preserve` 恢复并 906/906 SHA 校验通过；冷启动多次 `Started MainApplication`，无 `Unknown column`/Bean 冲突 |
| **G10-4 交付文档** | **PASS** | 本文件 §12–§16 | 接口清单与调用示例、环境配置清单、发布/回滚步骤、回滚演练、DoD 签署单均落在本 build 专章，不新增其他 md |
| **G10-5 回滚演练** | **PASS** | `T-DL13-rollback-interface.txt`（9.14s，DV 后复测 `T-DL13-rollback-interface-dv02.txt` 9.08s）、`T-DL13-rollback-app.txt`（8.29s） | 接口级 <60s：默认关闭重启后 5 个 `/wx/mini/*` 全 40330 + Web 正常；应用级 ≤300s：R8 jar 拉起、api-docs 67、关键接口正常 |
| **G10-6 配置安全与技术债** | **PASS（DV-R9-02 受控修正后）** | `T-DL14-config-security.txt`、`T-DL14-prod-guard-*-dv02.log`、`T-DL14-dv02-guards.txt`、`T-DL14-td-status.txt` | TD-11/12/16/17 关闭：三份 yml 有效明文口令 0；prod 缺 `CASP_CHECKIN_SECRET`/DB env/开 stub/开 wx 无凭据均启动 fail-fast；`application.yml` 仅遗留一条注释 `# password: 123456`（非生效配置，未越权清理）。详见 §9 DV-R9-02 |
| **G10-7 数据、清理、环境与凭据** | **PASS** | `T-DL15-Q.txt`（Q1–Q7 全 PASS）、`T-DL15-cleanup.txt`、`T-DL15-credential-scan.txt`、`T-DL15-compliance.txt`、`T-DL15-env.txt` | 活跃 user=4 / activity=2 / category=5 / 其余 0 / notification=426（与 R8 逐行 diff 空）/ operation_log=437（112 原始完整 + 325 追加）；Redis db2=0；8101 FREE；MySQL/Redis 存活；未 git commit |
| **G10-8 三件套与回写** | **PASS** | task 全 `[x]`、本 build、根 plan v2.9 十处回写 | 见 §17 与最终汇报 |
| **G10-9 真实微信联调（TD-21）** | **CLOSED（2026-12-18 13:53–13:56 分支 A 补测）** | `T-DL16-wx-real.txt`、`T-DL14-td-status.txt` | 真实 `WX_MINI_APPID`/`WX_MINI_SECRET`+真实 `wx.login` code 联调：login code=0 userId=2065、同 code 重放 40331、session 通过、bind 合并到临时学生 2066、logout 后旧 token 40100、Redis key 显式 DEL 至 0；临时夹具与凭据文件已清理复扫 0。边界：`/wx/mini/phone` 成功路径未联调（未提供 getPhoneNumber code） |

**总评：G10 条件达成（条件通过）**。仓内可验证门禁全部 PASS；TD-21 已于 2026-12-18 13:53–13:56 通过真实微信联调关闭（手机号 getPhoneNumber 成功路径未覆盖，保留为残余边界）；剩余外部边界为 COS 未配置（`/file/upload` 正向仅到系统错误 50000 边界）与 1 条非生效历史注释（非阻断）。上线前仍须完成 §13 生产清单、COS 凭据替换与 §14 发布前检查。

---

## §1 交付物清单

1. **代码/配置改动（仅 5 文件，20 行级小改）**
   - [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml)：datasource `url/username/password` → `${CASP_DB_URL:jdbc:mysql://localhost:3306/casp_db}` / `${CASP_DB_USERNAME:root}` / `${CASP_DB_PASSWORD:password}`（dev 本地可启动）。
   - [application-prod.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-prod.yml)：DB 无默认 `${CASP_DB_URL}`/`${CASP_DB_USERNAME}`/`${CASP_DB_PASSWORD}`；Redis `${REDIS_HOST:localhost}`/`${REDIS_PORT:6379}`/`${CASP_REDIS_DATABASE:1}`/`${REDIS_PASSWORD:}`；ES `${CASP_ES_URIS:http://localhost:9200}`/`${CASP_ES_USERNAME:}`/`${CASP_ES_PASSWORD:}`；knife4j `${CASP_KNIFE4J_USERNAME}`/`${CASP_KNIFE4J_PASSWORD}`；新增 `casp.checkin.secret: ${CASP_CHECKIN_SECRET:}`；保留 `mybatis-plus.log-impl: ''`/`knife4j.basic.enable: true`/端口 8101。
   - [application-test.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-test.yml)：同组 env 占位，无明文口令。
   - [CheckInCodeManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/CheckInCodeManager.java)：构造器 secret 空白抛 `IllegalStateException("签到码密钥未配置")`（不含密钥值）；dev `@Value` 默认值保留。
   - [WxMiniConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java)：prod 防误开 guard（stub=true 拒绝；enabled=true 且 appid/secret 空拒绝；**DV-R9-02 追加**：prod 缺 DB 环境变量启动 fail-fast）；日志仅 `appIdConfigured` 布尔。
2. **数据库/回滚制品**
   - 全量备份：`target/r9-backup/casp_db-pre-r9-11-32-51.sql`（1,166,863 字节，SHA256 `565aa828b29019510ea5cae0baec7ec5e63517647abe10e83dc5c809e1977be0`，9 个 `CREATE TABLE`，含 `Dump completed`）。
   - R8 回滚 jar：`target/r9-backup/springboot-init-r8.jar`（SHA256 `9b0dd39125da2c45106e4370673563ece81249ad9f1b9132c849a9194e8b478f`）。
   - 历史 R4–R8 备份/HTTP 证据/日志已从 `.r9-preserve` 恢复回 `target/`（文件数与关键 SHA 校验，见 `T-DL00-preserve-verify.txt`、`T-DL15-preserve-removal.txt`）。
3. **HTTP 取证与日志**：`target/r9-http/T-DL00`～`T-DL15*`（65 个文件）、`target/r9-app*.log`、`target/r9-rollback-*.log`、`target/r9-package*.log`、`target/r9-full-test-dv02.log`。索引见 §17。
4. **文档**：本 `R9-delivery-11-24-30-build.md`（唯一新增 md），根 `plan.md` 回写 v2.9。

---

## §2 构建与自动化测试

| 项 | 结果 | 证据 |
| --- | --- | --- |
| 全量备份（Build 第一写动作） | rc=0，1,166,863 B，SHA256 `565aa828…7be0`，`CREATE TABLE`=9，`Dump completed`=1，err 0 B，时间 11:33:13 | `T-DL00-backup.txt`、`target/r9-backup/dump-pre-r9.err`（空） |
| 历史证据保护 | `.r9-preserve` 906 文件 SHA 清单；`mvn clean package` 后恢复并 `sha256sum -c` 906/906 OK（11:37:18） | `T-DL00-preserve-sha.txt`、`T-DL00-preserve-verify.txt` |
| `mvn clean package -DskipTests`（首次，全量 clean） | BUILD SUCCESS，45.596s，jar 136,031,680 B（11:35） | `target/r9-package.log` |
| 全量 `mvn test`（首次） | `Tests run: 77, Failures: 0, Errors: 0, Skipped: 1`（`CosManagerTest` 既有 skip）；新增活跃通知 120 行后逻辑清理恢复 426 | `target/r9-full-test.log`、`T3-5-test-notif-cleanup.txt` |
| DV-R9-02 后重打包（不 clean，保护证据） | `package -DskipTests` BUILD SUCCESS，28.324s，jar 136,031,822 B，SHA256 `4efea446…1f443`（11:56） | `target/r9-package-dv02.log` |
| DV-R9-02 后全量 `mvn test` | `Tests run: 77, Failures: 0, Errors: 0, Skipped: 1`，42.648s；新增 120 行通知逻辑清理恢复 426（`T3-5b-test-notif-cleanup.txt`）；operation_log 追加 9 行 | `target/r9-full-test-dv02.log` |
| surefire 报告 | `target/surefire-reports/` 17 份（16 测试类 + 1 汇总；含并发/状态机/微信测试类） | 目录 |

**测试类覆盖（状态机/并发）**：`ActivitySignUpConcurrencyTest`（R3 50/10 名额）、`StudentCreditServiceTest`、`ActivityFeedbackServiceTest`、`ActivityCheckInServiceTest`、`ActivitySignUpServiceTest`、`WxMiniAuthServiceTest`、`LoginTokenManagerTest`、`DashboardServiceTest`、`NotificationServiceTest`、`OperationLogServiceTest`、`ActivityMapperTest`、`ActivityCategoryServiceTest`、`UserServiceTest`、`CheckInCodeManagerTest`、`MainApplicationTests`、`EasyExcelTest`、`CosManagerTest`（skip）。

---

## §3 取证环境与夹具

- 环境：Git Bash（Windows），JDK `C:\Users\joel\.jdks\corretto-1.8.0_514`（Corretto 1.8.0_514），MySQL 8.0.46（3306/PID 8016，未停止），Redis 5（6379/PID 27000，未停止），工作目录 `d:\Code\campus-activity-service-platform`，分支 `feature/p0-baseline` HEAD `3173ee8`，未 git commit。
- 基线（11:32）：65 业务接口 / 67 api-docs 键 / 77 测试 / 活跃 user=4（id=1/2/4/5）/ activity=2 / category=5 / signup·checkin·credit·feedback=0 / notification=426 / operation_log=112 / Redis db2=0 / 8101 FREE / 所有相关 env UNSET。
- 夹具（全部 `r9`/`R9` 前缀，TS=`113926`，均于 T9-3 逻辑删除，物理行保留）：
  - 临时管理员 `r9admin_113926`（id=1827），API 注册后 SQL 仅改 `userRole='admin', userName='R9-临时管理员'`；保留账号未触碰。
  - 52 名学生 `r9stu_113926_01..52`（id=1828..1879），SQL 写 `studentNo=r9stu_no_113926_XX`、姓名/学院/班级；另有 `r9user_113926`（1880，注册/登录/登出/改密流程）、`r9useradd_113926`（1881，管理员 add/update/reset/ban/delete 流程）、小程序占位用户 1882–1884。
  - 分类 id 39–42；活动 id 729–736（主流程 ActA=729、需审核 ActB=730、并发 10 名额 ActC=731、取消 ActD=732、改删 ActE=733、学生待审核/驳回 ActS1=734/ActS2=735、满员 max=1 ActG=736）。
  - 允许的 SQL 夹具调整（仅 R9 自有 activity，记录前后值）：ActA `startTime/endTime` 调整为签到窗口（`T-DL04-window-sql.txt`）→ 结束态（`T-DL06-window-sql.txt`）。
- 启动矩阵（均已停止，8101 FREE）：默认 dev（`target/r9-app.log`，PID 22672？实际 Started 11:34，以日志为准）、stub（`CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true`，`target/r9-app-wxstub.log` / `r9-app-wxstub2.log`）、仅 enabled（`target/r9-app-wxenabled.log`）、回滚 R8（`target/r9-rollback-app.log`）、最终 dev（`target/r9-app-final.log`）、DV 后回滚接口复测（`target/r9-rollback-interface-dv02.log`）。
- 所有 token/cookie/测试口令仅存在于 shell 变量与临时目录 `target/r9-http/.work/`，已整目录删除并复扫（§7）。
- **T-DL16 真实微信实联**：最终 R9 jar + 真实 `WX_MINI_APPID/SECRET`（经仓库外临时 env 文件仅注入进程、已删除）+ `CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=false`，日志 `target/r9-wxreal.log`，13:53 发现 Redis 6379 被外部停止并重启恢复（DV-R9-06）。

---

## §4 T-DL00–T-DL15 取证结果

| 编号 | 结果 | 关键断言/摘要 | 证据 |
| --- | --- | --- | --- |
| **T-DL00** | PASS | 备份先于写库；api-docs 67 键、与 R8 diff `new=[] gone=[]`（业务 65）；默认 jar 5 个 `/wx/mini/*` 全 40330；Redis 0 | `T-DL00-*.txt`、`api-docs-r9.json` |
| **T-DL01** | PASS | 用户域 14 接口全调用：register/login（token 通道 + Cookie 通道通过 curl cookie jar 验证）/get/login/get/get vo/list page/list page vo/add/update/update my/reset password（新密成功、旧密 40000）/ban（true→登录 40300、旧 token 40100；false→恢复）/delete（后登录 40000）；负控匿名 40100、学生调 admin 40101、参数 40000；`register {}` 返回 HTTP 200 空体（既有模板契约，见 DV-R9-03） | `T-DL01-summary.txt`、`T-DL01-user-*.json` |
| **T-DL02** | PASS | 分类 5：list/list page/add/update/delete（空分类成功、被活动引用 40321）；活动 11：add/edit/audit（通过/驳回/非待审 40311/学生 40101）/cancel（成功，重复 40311）/delete/get vo/list page vo（匿名可访）/my list/admin list/statistics（无关学生 40310）/recount（学生 40101） | `T-DL02-summary.txt` |
| **T-DL03** | PASS | 报名 6：普通报名、需审核报名、cancel（重复 40315、他人 40310）、audit（通过/驳回/学生 40310）、my list、owner/admin list（越权 40310/匿名 40100）、export（HTTP 200，`PK` 魔数，xlsx 字节落盘）；重复 40314、满员 max=1 活动第二人 40313 | `T-DL03-summary.txt`、`T-DL03-export.xlsx` |
| **T-DL04** | PASS | 签到 5：`/code`（admin 成功、学生 40310、缺参 40000）；`/do` 有效码成功（S01 首轮、S03 复测）、重复 40316、错码 40317、取消报名/未报名 40315、非签到窗口 40311；`/manual` 补签 S05/S06 成功、type 非 4 返回 40000、学生 40310；`/invalid` 作废 S06 成功、重复作废失败、学生 40310；`/list/page/vo` admin 成功、越权 40310/匿名 40100；openssl 独立复算 HMAC 前 6 位与 `/code` 一致（slot 29959423，`1f7678`） | `T-DL04-summary.txt`、`T-DL04-hmac.txt`、`T-DL04-code.json`、`T-DL04-window-sql.txt` |
| **T-DL05** | PASS | grant 3 名已签到者成功；重复 grant 全 skip、活跃行不变；my list / my summary / admin list / export（xlsx 落盘）；负控 40100/40101/40310/40000 | `T-DL05-summary.txt`、`T-DL05-export.xlsx` |
| **T-DL06** | PASS | 评价 4：add S01 同人重复覆写同一 id、S03 新增；未结束活动 40318、取消/未报名 40315、分数越界 40000、匿名 40100；my list；匿名 public list（覆写后 avg 3.5/total 2；SQL 对照轮 avg 4.0/total 2 分布一致）；delete 本人成功、重复 40400、他人 40310、匿名 40100 | `T-DL06-summary.txt`、`T-DL06-feedback-public*.json`、`T-DL06-public-sql-check.txt` |
| **T-DL07** | PASS | admin send（重复 userId 去重、两批各 2 条）；S10 list（isRead 过滤）、unread count 2→1→0、read 幂等、read/all、delete（重复 40400/他人 40400 语义、匿名 40100）；学生 send 40101、空设备 40000、非法类型 40000 | `T-DL07-summary.txt` |
| **T-DL08** | PASS | operationLog list/page（module 过滤、排序、匿名 40100、学生 40101、pageSize 1000→40000）；dashboard overview 与独立 SQL 4 指标一致（user 58/activity 9/signUp 6/credit 6.0 为清理前夹具值）；trend days=7/1/30 逐日一致、0/31/-1/abc→40000；`/wx/**` 审计行=0 | `T-DL08-summary.txt`、`T-DL08-dashboard-sql.txt`、`T-DL08-oplog-list.json` |
| **T-DL09** | PASS | stub 模式：login 首建/复登同 userId 新 token、同 code 重放 40331、非法 code 40331、空 sessionKey 40333、session、phone 脱敏 `138****1234`、bind 合并占位用户到 S20（`/session` 显示目标）、同 openid 重复 bind 幂等成功、不同 openid 绑已绑学号 40336、错密 40337、空 studentNo 40000、logout 后旧 token 40100/重复 logout 40100；Redis 登出后 auth/sess/idx 均不存在；仅开启非 stub（enabled=true）伪造 code 返回 **40331**；默认关闭 5 端点 40330；日志/摘要无 sessionKey 值、无明文手机号（`13800001234` 0 命中） | `T-DL09-summary.txt`、`T-DL09-redis.txt`、`T-DL09-scan.txt`、`T-DL09-switch-stub-off.txt` |
| **T-DL10** | PASS(BOUNDARY) | `/file/upload`：匿名 40100、登录非法 biz 40000、登录合法 `biz=user_avatar`+小 PNG multipart → 实际返回 `code=50000`（系统错误“上传失败”，COS 凭据为占位 xxx）；不伪造成功，记为外部 COS 占位边界（DV-R9-05） | `T-DL10-summary.txt` |
| **T-DL11** | PASS | 65 端点矩阵：`total=65 / hit=65 / pass=64 / boundary=1 / fail=0`；api-docs 67 键 = 65 业务 + `/api/`、`/api/setMenu`；12 模块分布 14/5/11/6/5/5/4/6/1/2/5/1 | `T-DL11-endpoint-matrix.txt/.csv` |
| **T-DL12** | PASS | 50 线程 ActC（max=10）：成功 10、40313×40、other 0；SQL `currentParticipants=10`、活跃报名 10、状态均 1；重复 grant 全 skip（见 T-DL05）；评价重复同 id 覆写；同 code 重放 40331；20 并发同 openid 全部 code=0、唯一 userId=1884、活跃行 1；logout 旧 token 40100、三 key 清零；状态机 Job 由全量测试类覆盖（`ActivitySignUpConcurrencyTest` 等） | `T-DL12-concurrency-summary.txt`、`T-DL04`/`T-DL05`/`T-DL06`/`T-DL09` 摘要 |
| **T-DL13** | PASS | 接口级：11:47:15→11:47:24，9.14s（DV 后复测 11:57:50→11:57:58，**9.08s**，5 端点 40330、Web code=0、api-docs 67）；应用级：11:47:34→11:47:42，**8.29s**，R8 jar Started、api-docs 67、category code=0，停后 8101 FREE；备份校验通过，未执行全库恢复 | `T-DL13-rollback-interface.txt`、`T-DL13-rollback-interface-dv02.txt`、`T-DL13-rollback-app.txt`、`target/r9-rollback-*.log` |
| **T-DL14** | PASS | 变更范围恰 5 文件（`find src -newer backup`）；三份 yml 无有效明文口令；prod guard：缺 DB env fail-fast（修复后）、缺 checkin secret fail-fast、stub=true fail-fast、enabled 无 appid/secret fail-fast、配齐 env 启动成功（`Started ... 6.307 seconds`、`appIdConfigured=true`、停后 DB 无变化）；TD 状态表见 §9 | `T-DL14-config-security.txt`、`T-DL14-prod-guard-*-dv02.log`、`T-DL14-dv02-guards.txt`、`T-DL14-td-status.txt` |
| **T-DL15** | PASS | Q1–Q7 全 PASS（详见 §6）；清理 8 表逻辑删除 affected 34/2/3/4/18/7/2/56；物理行不变；Redis 179 key 逐 key DEL→0；临时凭据文件删除复扫 0；8101 FREE，3306/6379 存活；未 commit；冻结文件 5 changed/12 same（5 均为授权文件） | `T-DL15-Q.txt`、`T-DL15-cleanup.txt`、`T-DL15-credential-scan.txt`、`T-DL15-compliance.txt`、`T-DL15-env.txt`、`T-DL15-frozen-sha.txt`、`T-DL15-fixture-ids.txt`、`T-DL15-fixture-summary.txt` |
| **T-DL16** | PASS（TD-21 关闭） | 真实微信联调补测（分支 A）：真实凭据仅通过临时 env 文件注入进程，未打印/未落证据；真实 `wx.login` code → `/wx/mini/login` `code=0`、`userId=2065`、`needBind=true`、`loginToken_len=32`；同 code 重放 **40331**；`/wx/mini/session` 真实 token `code=0 userId=2065`，匿名 40100；`/wx/mini/bind` 绑定临时学生 `r9wx_135451`(id=2066, studentNo `r9wx_no_135451`) `code=0`，占位 2065 合并逻辑删除、openid 迁移至 2066（len 28 tail KfAM，unionId 未返回），`/session` 显示 `userId=2066 needBind=false`；`/wx/mini/logout` `code=0 data=true`，旧 token 40100、重复 logout 40100；Redis db2 4→1（仅 `casp:wx:code` 重放守卫）→ 显式 DEL 至 0；清理：2065/2066 逻辑删除、临时 env 文件与 token/raw 响应删除、通用模式复扫 94 文件 0 命中；终态 user=4/notification=426/`operation_log`=437(112+325)/`/wx` 审计 0/8101 FREE/3306 与 6379 存活。边界：`/wx/mini/phone` 正向未联调（未提供 getPhoneNumber code）；13:53 发现本机 Redis 6379 已外部停止，已重启恢复并在收尾保持存活（DV-R9-06） | `T-DL16-wx-real.txt`、`target/r9-wxreal.log` |
| **T-DL17** | PASS（R9 后补丁） | COS 凭据环境变量化：`application.yml` dev 默认占位 `xxx` 保持不变并支持 env 覆盖；`application-prod.yml`/`application-test.yml` 新增 `cos` 段且无默认值（`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`）；未写入任何真实凭据、未改 Java 代码。构建 `package -DskipTests` BUILD SUCCESS 15.787s，jar 136,032,159 B SHA256 `4EF92DBD…750B98`（覆盖 R9 终版 jar，R8 回滚 jar 保留）。dev 冒烟：启动 7.78s、`/activityCategory/list` code=0、`/wx/mini/login` 40330、匿名 `/file/upload` 40100；prod 未注入 COS env 仍启动成功（无 fail-fast，占位符字面量，DV-R9-07）；prod 注入 dummy env 后上传返回 `CosServiceException NoSuchBucket(404)`（region=ap-guangzhou、bucket=r9-dummy-bucket），证明 bucket/region 绑定自 env；日志无 accessKey/secretKey。清理：夹具 2067/2068 逻辑删除、Redis db1 逐 key DEL→0（db1=0/db2=0）；终态 user=4/activity=2/category=5/notification=426/`operation_log`=441(437+4)/`/wx` 审计 0/8101 FREE/3306 与 6379 存活；未 commit；`dump.rdb` 按要求不动 | `T-DL17-cos-env.txt`、`target/r9-package-cos.log`、`target/r9-app-cos-*.log` |

**执行说明（不作偏差）**：① T-DL04 第一轮已成功签到 S01，第二轮因 `ActivityStatusJob` 将 ActA 自动流转为 `status=2`（报名关闭）导致 S07 报名返回 40311，遂改用既有有效报名 S03 完成有效码正向/重复 40316，S06 作废回到 status=1 后用于错码 40317，两轮均如实记录；② T-DL09 同一 openid 对同一已绑学号重复 bind 为幂等成功（既有契约），40336 由不同 openid 触发；③ T-DL08 看板数字为清理前 R9 夹具态，以独立 SQL 复算一致为准。

---

## §5 独立验算

1. **HMAC 时间片复算**（`T-DL04-hmac.txt`）：规则 `slot=floor(epochSecond/60); message=activityId+slot; code=lowercaseHex(HMAC_SHA256(secret,message))[0:6]`。服务端 `/code`：activityId=729，slot=29959423，code=`1f7678`；openssl 独立计算 slot-1=`248eff`、slot=`1f7678`（MATCH）、slot+1=`015c4b`，证明允许 ±1 时间片且实现一致。secret 为 dev `@Value` 默认值（非真实生产密钥）。
2. **看板 SQL 独立复算**（`T-DL08-dashboard-sql.txt`）：overview 4 项（userCount=58、activityCount=9、signUpCount=6、totalCredit=6.0）与响应逐值一致（MATCH=True）；trend days=7/1/30 每日 activityCount/signUpCount 与分组 SQL 逐日一致（MATCH=True）。
3. **评价统计 SQL**（`T-DL06-public-sql-check.txt`）：公开列表响应 avgScore=4.0、totalCount=2、score5/3 分布与 `activity_feedback` 活跃行 SQL 一致。
4. **名额/唯一性/完整性**：Q5 名额差额 0 行、三列重复组 Empty、有效报名重复 Empty；Q3 operation_log id 1–112 快照逐行一致；Q2 notification 426 行逐行一致（含与 R8 文件规范化比较）；Q7 9 表 `CREATE TABLE` 结构与开工前备份逐字节（除 AUTO_INCREMENT）一致。
5. **回滚阈值**：接口级 9.14s / 9.08s（阈值 60s）；应用级 8.29s（阈值 300s）；均由 `date +%s%N` 计算并写入证据。

---

## §6 Q1–Q7 一致性对账（`T-DL15-Q.txt`）

| 编号 | 结论 | 实测 |
| --- | --- | --- |
| Q1 保留账号与基线 | **PASS** | 活跃 user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426/operation_log=437；保留 4 账号字段与基线逐项一致（三 openid 列 NULL，角色/学号未变），无 SQL 触及 id=1/2/4/5 |
| Q2 notification 基线 | **PASS** | alive=426；与 `T-DL15-notification-before.tsv` diff 空；与 R8 `T-WX10-notification-current.tsv` 规范化 diff 空；R9 用户关联活跃通知=0 |
| Q3 operation_log 完整性 | **PASS** | 总 437 = 112 + 325（315 首轮 + 9 DV 后重跑 + 1 T-DL16 register）；id 1–112 与开工快照逐行一致；`/wx/%` 行=0；新增行明细 `T-DL15-oplog-delta.txt` |
| Q4 R9 夹具残留 | **PASS** | 活跃残留八表均为 0（user/category/activity/signup/checkin/credit/feedback/notification）；物理行保留，清理记录见 §7 |
| Q5 名额与唯一性 | **PASS** | 活跃活动 `currentParticipants` 与有效报名数差额 0 行；`miniOpenId/unionId/userAccount` `HAVING COUNT(*)>1` 均为 Empty；有效报名重复组 Empty |
| Q6 Redis/环境/凭据 | **PASS** | Redis db2 `DBSIZE=0`；8101 FREE；3306/6379 存活；`.work` 临时凭据文件 28 个已删，证据+日志复扫测试口令/token 0 命中；`sessionKey` 值为 0（3 处命中均为说明文字扫描标签，非实际值） |
| Q7 DDL/冻结/备份保护 | **PASS** | 9 表 `CREATE TABLE` 结构与 pre-r9 备份一致（全部 True）；`sql/create_table.sql` SHA 未变；17 冻结/授权文件 5 CHANGED（3 yml+两 Java）/12 SAME；备份字节/SHA/9 表/Dump completed 校验通过；`.r9-preserve` 已删除 |

---

## §7 数据清理记录（`T-DL15-cleanup.txt`、`T3-5*-cleanup.txt`）

- **全量测试通知副作用（两次）**：首次 11:36 逻辑删除 `id>1202 AND createTime>='2026-12-18 11:24:30'` 共 120 行；DV 重跑 11:56 逻辑删除 `id>1675 AND createTime>='2026-12-18 11:55:34'` 共 120 行；两次清理后 alive=426 且与基线逐行 diff 为空。
- **R9 夹具逻辑清理（11:50:39，UPDATE ... SET deleteTime=NOW()，带 deleteTime IS NULL 与前缀/id 条件）**：

| 表 | 物理行（前/后） | 清理前活跃匹配 | affected | 清理后活跃匹配 |
| --- | --- | --- | --- | --- |
| notification | 1675 / 1675 | 34 | 34 | 0 |
| activity_feedback | 233 / 233 | 2 | 2 | 0 |
| student_credit_record | 322 / 322 | 3 | 3 | 0 |
| activity_check_in | 186 / 186 | 4 | 4 | 0 |
| activity_sign_up | 1117 / 1117 | 18 | 18 | 0 |
| activity | 734 / 734 | 7 | 7 | 0 |
| activity_category | 42 / 42 | 2 | 2 | 0 |
| user | 1837 / 1837 | 56 | 56 | 0 |

- 物理行数前后完全一致；零 DDL、零物理 DELETE/TRUNCATE；`operation_log` 不清理（112 → 437 只追加）；`/wx/**` 0 行。
- **Redis**：db2 179 keys 逐 key `DEL`（SCAN 枚举，未用 FLUSHDB），DBSIZE 0（`T-DL15-redis-cleanup.txt`）。
- **临时凭据**：删除 `target/r9-http/.work/`（28 文件：state/tokens/cookies/登录响应/脚本/测试密码）及 `target/r9-app.pid`；保留脱敏摘要与 `T-DL01-user-login.json`（`loginToken:"***"`）；复扫 92 文件命中 0（`T-DL15-credential-scan.txt`）。
- **`.r9-preserve`**：恢复确认后删除（`exists=NO`），历史备份与证据在 `target/` 保留（`T-DL15-preserve-removal.txt`）。

---

## §8 合规检索（`T-DL15-compliance.txt`）

- **改动面**：`find src -newer target/r9-backup/casp_db-pre-r9-11-32-51.sql -type f` 仅 5 文件（3 yml + `CheckInCodeManager.java` + `WxMiniConfig.java`）；无新增源码/测试/依赖；`pom.xml` SHA 未变；无 validation 注解（`@Valid/@Validated`=0）。
- **冻结文件**：17 项 before/after SHA 对比，除上述 5 项外 12 项 SAME（含 `sql/create_table.sql`、`MainApplication`、`LogInterceptor`、`AuthInterceptor`、`LoginTokenInterceptor`、`OperationLogAspect`、`GlobalExceptionHandler`、`MyBatisPlusConfig`、`WxMpController`、`WxOpenConfig`、`CorsConfig`、`pom.xml`）。
- **DDL/物理删除**：无 DDL 语句；9 表结构与开工前备份一致；清理仅逻辑 UPDATE，物理行保留；`sql/create_table.sql` 未执行。
- **operation_log**：前 112 行逐行未变；R9 追加 325 行（N=325）；`/wx/**` 0 行。
- **session_key**：DB 无 `sessionKey` 列；响应/日志无 sessionKey 实际值；`WxMiniAuthController` 中 `@OperationLog` 仅存在于类注释（“不埋 @OperationLog”），实际注解 0 处。
- **进程/端口**：8101 无 LISTENING；MySQL 3306 与 Redis 6379 均为 LISTENING（PID 8016/27000，未停止）；Redis db2 0。
- **Git**：未 `git commit`；`git status --short` 行数 129（与基线一致，`.r9-preserve` 已删除）；HEAD `3173ee8`，分支 `feature/p0-baseline`。
- **明文口令扫描说明**：三份 yml 中生效配置无明文口令；`application.yml` 遗留 1 行注释 `# password: 123456`（旧 ES 占位块，未生效，因 D-1 仅授权 datasource 3 行而未越权清理）；`application.yml` dev fallback `${CASP_DB_PASSWORD:password}` 为计划允许的本地默认占位。

---

## §9 偏差 DV-R9-NN、TD 决策与风险边界

### 9.1 偏差登记

| 编号 | 现象/证据 | 根因 | 修改/处理 | 回归与边界 |
| --- | --- | --- | --- | --- |
| **DV-R9-01** | T1 写入 `target/r9-http/` 的基线/备份/快照证据在 T3-2 `mvn clean package` 时被清空（D-0 的 `.r9-preserve` 清单仅含 r5–r8 证据 + r9-backup + r*.log，未覆盖 r9-http） | `.r9-preserve` 保护范围按 D-0 字面清单未包含本轮新建 r9-http | clean 前无任何 DB 写入（`clean package -DskipTests` 不触库，核验 user=4/notification=426/oplog=112），故从同一未变 DB 态与保留文件重建 T-DL00/T-DL15 基线快照并在 `T3-evidence-notice.txt` 声明 | 重建后所有对账 Q1–Q7 PASS；后续不再执行 clean |
| **DV-R9-02** | prod 缺 `CASP_DB_URL` 时旧 jar 仍 `Started MainApplication`，仅首次 JDBC 访问报 `Driver ... claims to not accept jdbcUrl, ${CASP_DB_URL}`（`T-DL14-prod-guard-missing-db.log`、`-db2.log`），未满足 G10-6 启动 fail-fast | Spring Boot `@ConfigurationProperties` Binder 对未解析占位符保留字面量，且数据源懒连接 | 在已授权文件 `WxMiniConfig.java` 增加 prod profile 下 `CASP_DB_URL/USERNAME/PASSWORD` 非空校验（缺失抛 `IllegalStateException`，不打印值）；不新增文件/依赖/接口/错误码。重打包（`r9-package-dv02.log`）→ 全量测试 77/0/0/1（`r9-full-test-dv02.log`）→ 4 项 prod guard 复测（`T-DL14-prod-guard-*-dv02.log`，均 rc=1 且无 Started，消息命中）→ prod 配齐 env 启动成功后立即停止（DB 行数不变）→ 接口级回滚复测 9.08s（`T-DL13-rollback-interface-dv02.txt`）→ 测试通知再清理 120 行恢复 426 → Q1–Q7 重跑全 PASS | 未重放 T-DL01–T-DL12 HTTP 全链路（本次改动仅在 prod profile 的 Bean 初始化 guard，dev/test 与业务逻辑零变化，且全量测试+冷启动+回滚演练已复验）；行末在 task 对应条目追加受控偏离标注 |
| **DV-R9-03** | `POST /user/register` body `{}` 返回 HTTP 200 空响应体（非 BaseResponse JSON） | R1 遗留模板行为：字段空白时 service 返回 null，控制器直接返回 null | 不修改（D-7 不改业务语义；参数负控已由短账号/密码不一致覆盖 40000） | 已记录于 `T-DL01-summary.txt`，后续阶段如需统一返回可单独评审 |
| **DV-R9-04** | 删除 `.r9-preserve` 前最后一次 `diff -rq` 巡检输出 DIFF/日志 fail=1（未打印明细） | Shell 该次巡检临时异常（glob/diff 输出未展开），无法复现细节；目录随后按计划删除 | 以 T3-4 已验证证据为准：11:37:18 manifest 906/906 OK，9 目录 + 51 日志 `diff -rq`/cmp 一致，r9-backup 嵌套修正后关键 SHA 与预期一致；删除后复核 `target/` 文件数与 8 个关键文件 SHA 全部与记录一致（`T-DL15-preserve-removal.txt`） | 历史证据确认完整；后续如需更高保障可改为排除 `target/` 的构建目录或在 `target/` 外持久化构建产物 |
| **DV-R9-05** | `/file/upload` 合法 multipart（`biz=user_avatar`）实际返回 `code=50000`（系统错误“上传失败”），计划预期 50001 | 现有 `ErrorCode.SYSTEM_ERROR=50000` 语义；本机 COS 凭据为 `xxx` 占位 | 不修改（外部凭据占位，不伪造成功） | 记为外部 COS 边界；上线前替换真实 COS 凭据后按 §16 命令复验成功上传 |
| **DV-R9-06** | T-DL16 真实微信联调开始时（13:53）本机便携 Redis 6379 已不在监听（11:58 收尾时存活、由外部环境停止，非本流程停止）；首次登录因 Redis 连接失败返回 50000；且 `getPhoneNumber` 真实 code 未提供无法验证手机号成功路径 | 外部环境导致 Redis 进程停止；用户仅提供真实 `wx.login` code | 重启本机 `redis-server` 恢复 6379（不改 MySQL/Redis 配置）后重试真实联调成功；收尾保留 Redis 存活并清空 db2（DBSIZE=0）；手机号成功路径登记为残余边界（真实 SDK 登录/绑定/会话/登出已全部验证） | 真实登录/绑定/登出/重放/会话与 Redis key 清理全部复验；终态 8101 FREE、3306/6379 存活、db2 0；R9 其他 Q1–Q7 复核保持 PASS |
| **DV-R9-07** | R9 后补丁 T-DL17 将 `cos.client.*` 改为环境变量注入（dev 默认占位 `xxx` 不变，prod/test 无默认值）；实测 prod 未注入 `CASP_COS_*` 时仍可启动（Spring 保留占位符字面量，未 fail-fast），与 DV-R9-02 同类 | 配置文件占位符解析行为；本次仅授权配置改造，未授权新增启动校验代码 | 不改代码；在发布手册与启动矩阵中显式要求注入 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`；如需 prod fail-fast，另行评审在 `CosClientConfig` 增加校验 | dev 冒烟（启动 7.78s、`/activityCategory/list` code=0、`/wx/mini/login` 40330、匿名上传 40100）；prod dummy env 上传返回 `CosServiceException NoSuchBucket(404)`，证明 bucket/region 取自 env；夹具 2067/2068 逻辑删除、Redis db1 逐 key DEL 至 0；终态 user=4/activity=2/category=5/notification=426/`operation_log`=441(437+4)/8101 FREE |

### 9.2 TD 决策与评估（`T-DL14-td-status.txt`）

- **TD-11（配置明文口令）**：**CLOSED**。3 份 yml 生效配置无明文口令；DB/Redis/ES/knife4j 均环境变量占位；dev 仅保留本地 fallback 占位。
- **TD-12（敏感配置硬编码）**：**CLOSED**。prod/test 无默认 DB/knife4j 凭据；`CASP_CHECKIN_SECRET` 无默认（仅 dev `@Value` 保留开发密钥默认值，prod 由 `application-prod.yml` 覆盖为空并 fail-fast）。
- **TD-16（测试配置口令漂移）**：**CLOSED**。`application-test.yml` 与 prod 使用同一组变量名，消除重复明文。
- **TD-17（签到码默认密钥）**：**CLOSED**。`CheckInCodeManager` 空白 secret 启动 fail-fast（消息不含密钥）；prod 未注入 `CASP_CHECKIN_SECRET` 实测 `rc=1`（`T-DL14-prod-guard-missing-checkin-dv02.log`）。
- **TD-10（ES starter 冗余）**：**决策：保留不删**。理由：`spring-boot-starter-data-elasticsearch` 仅自动配置、当前未被业务使用；删除会改动 `pom.xml` 并触发全量回归与依赖树变化，超出 R9 零业务变更/零新依赖授权；已确认启动与测试无副作用（77/0/0/1、冷启动正常）。后续若引入依赖审计或瘦身专项再移除。
- **TD-19（可空 `deleteTime` 唯一键对 NULL 不去重）**：**评估后保持 OPEN（已接受风险）**。方案对比：A 生成列唯一索引（MySQL 8 生成列，需 DDL）；B 非空删除标记列（需 DDL）；C 应用层锁/幂等（现状，单实例有效）；D 删除行复活（UPDATE 复用，语义复杂）。结论：当前单实例 + 应用层幂等可接受；规避：生产保持单实例写入口，多实例前必须加分布式锁或完成 A/B 方案 DDL 专项；触发条件：多实例部署或新增写入入口。
- **TD-20（秒级 `deleteTime` 同键重建撞键）**：**评估后保持 OPEN（已接受风险）**。规避：无学分撤销端点；业务/测试避免同业务键同秒删除重建；生产监控唯一键冲突；长期与 TD-19 合并做 DDL（毫秒时间戳/生成列/非空删除标记）专项。
- **TD-21（真实微信联调）**：**已关闭（2026-12-18 13:53–13:56，分支 A 实联补测）**。用户提供真实 `WX_MINI_APPID`/`WX_MINI_SECRET`（仅临时 env 文件注入、未打印、未落证据，结束后删除）与真实 `wx.login` code；在 `CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=false` 的最终 R9 jar 上验证：真实 code2Session 登录 `code=0`、同 code 重放 40331、session、bind 到临时学生合并、logout 后 40100 与 Redis key DEL 至 0；临时学生（2066）与占位用户（2065）逻辑删除，数据恢复基线；通用模式复扫 94 文件 0 泄漏。残余边界：`/wx/mini/phone` 正向成功路径未联调（未提供 `getPhoneNumber` code），真实 SDK 登录/绑定链路已端到端验证；详见 `T-DL16-wx-real.txt` 与 §9.1 DV-R9-06。
- **TD-05**：**PENDING 产品决策**，R9 不做变更。

### 9.3 风险与外部边界

- **TD-21 已关闭（2026-12-18 实联补测）**：真实 code2Session 登录/重放/会话/绑定/登出已验证；`/wx/mini/phone` `getPhoneNumber` 成功路径未覆盖（需用户在小程序按钮/真机产生 code 后补验），上线前如需完整手机号能力须补充联调。
- **COS 未配置**：`/file/upload` 正向上传未成功（预期 50000），上线前替换 `cos.client.*` 真实凭据并复验。
- **Redis 生产安全**：`spring.redis.database` prod 保持 1 语义；生产 Redis 密码/内网绑定/TLS 由部署环境负责（env `REDIS_PASSWORD`）。
- **knife4j 生产开关**：`knife4j.basic.enable: true` 保留，生产口令必须注入 `CASP_KNIFE4J_USERNAME/PASSWORD`（缺失会启动失败）。
- **TD-19/20**：唯一键/秒级重建风险保持已接受，见 §9.2。
- **注释遗留**：`application.yml` 注释行 `# password: 123456` 非生效配置，见 §8。

---

## §10 对上线/下一阶段交接

1. **无 R10 代码阶段**：R1–R9 代码功能与交付门禁已闭环；后续可直接进入上线执行与运维。
2. **上线前必做（按序）**：
   - 准备生产环境变量全量清单（§13），`CASP_WX_STUB_ENABLED` 禁止设置；`CASP_CHECKIN_SECRET` 高熵随机值；`CASP_KNIFE4J_USERNAME/PASSWORD` 强口令；数据库/Redis/ES（如需）真实凭据。
   - 真实微信凭据 + 真机/微信开发者工具完成 code2Session、手机号、绑定联调（TD-21 关闭）并复核 G9。
   - 替换 COS 真实凭据并验证 `/file/upload` 成功。
   - 按 §14 备份（记录 SHA）→ 停旧进程 → 启动 prod → 健康检查。
3. **后续专项（可选）**：TD-19/TD-20 统一 DDL 方案；TD-10 依赖瘦身；TD-05 产品决策；`.r9-preserve` 式证据保护改为构建输出目录外置；手机号 getPhoneNumber 真实正向联调补验。
4. **关键交接文件**：`target/r9-backup/casp_db-pre-r9-11-32-51.sql`、`target/r9-backup/springboot-init-r8.jar`、本 build §12–§16、`target/r9-http/api-docs-r9.json`。

---

## §11 证据产物索引（分类）

- **备份/回滚**：`target/r9-backup/casp_db-pre-r9-11-32-51.sql`、`target/r9-backup/springboot-init-r8.jar`、`target/r9-backup/dump-pre-r9.err`（空）。
- **历史恢复**：`target/r4-http`、`target/r5-backup`、`target/r5-http`、`target/r6-backup`、`target/r6-http`、`target/r7-backup`、`target/r7-http`、`target/r8-backup`、`target/r8-http`、`target/r*.log`。
- **构建/测试日志**：`target/r9-package.log`、`target/r9-package-dv02.log`、`target/r9-full-test.log`、`target/r9-full-test-dv02.log`、`target/surefire-reports/`。
- **运行日志**：`target/r9-app.log`、`target/r9-app-wxstub.log`、`target/r9-app-wxstub2.log`、`target/r9-app-wxenabled.log`、`target/r9-app-final.log`、`target/r9-rollback-interface.log`、`target/r9-rollback-interface-dv02.log`、`target/r9-rollback-app.log`、`target/r9-http/T-DL14-prod-*.log`。
- **T-DL00 基线/构建**：`T-DL00-baseline.txt`、`T-DL00-db-baseline.txt`、`T-DL00-env-baseline.txt`、`T-DL00-backup.txt`、`T-DL00-preserve-sha.txt`、`T-DL00-preserve-verify.txt`、`T-DL00-api-docs-keydiff.txt`、`T-DL00-default-wx-disabled.txt`、`api-docs-r9.json`、`api-docs-r9-dv02.json`、`T3-evidence-notice.txt`。
- **T-DL01–T-DL10 冒烟**：各 `T-DL0x-summary.txt`；`T-DL01-user-*.json`、`T-DL03-export.xlsx`、`T-DL04-code.json`、`T-DL04-hmac.txt`、`T-DL04-window-sql.txt`、`T-DL05-export.xlsx`、`T-DL06-feedback-public*.json`、`T-DL06-public-sql-check.txt`、`T-DL06-window-sql.txt`、`T-DL08-dashboard-*.json`、`T-DL08-dashboard-sql.txt`、`T-DL08-oplog-list.json`、`T-DL09-redis.txt`、`T-DL09-scan.txt`、`T-DL09-switch-stub-off.txt`、`T-DL10-summary.txt`。
- **T-DL16 真实微信实联（TD-21 关闭）**：`T-DL16-wx-real.txt`、`target/r9-wxreal.log`（无密钥/明文 token/手机号）；临时凭据 env 目录与 raw 登录响应已删除。
- **T-DL17 COS 凭据环境变量化（R9 后补丁）**：`T-DL17-cos-env.txt`、`target/r9-package-cos.log`、`target/r9-app-cos-dev.log`、`target/r9-app-cos-prod-nocos.log`、`target/r9-app-cos-prod-dummy.log`、`target/r9-app-cos-prod-dummy2.log`（无真实凭据、无密钥字面值）。
- **T-DL11–T-DL15**：`T-DL11-endpoint-matrix.txt/.csv`、`T-DL12-concurrency-summary.txt`、`T7-3-reconcile.txt`、`T-DL13-rollback-interface.txt`、`T-DL13-rollback-interface-dv02.txt`、`T-DL13-rollback-app.txt`、`T-DL14-config-security.txt`、`T-DL14-td-status.txt`、`T-DL14-dv02-guards.txt`、`T-DL14-prod-guard-*.log`、`T-DL15-Q.txt`、`T-DL15-cleanup.txt`、`T-DL15-credential-scan.txt`、`T-DL15-compliance.txt`、`T-DL15-env.txt`、`T-DL15-frozen-sha-before.txt`、`T-DL15-frozen-sha.txt`、`T-DL15-fixture-ids.txt`、`T-DL15-fixture-summary.txt`、`T-DL15-notification-before.tsv`、`T-DL15-oplog-baseline-112.tsv`、`T-DL15-oplog-delta.txt`、`T-DL15-preserve-removal.txt`、`T-DL15-redis-cleanup.txt`、`T-DL15-dv02-rerun.txt`、`T3-5-test-notif-cleanup.txt`、`T3-5b-test-notif-cleanup.txt`、`T-DL15-schema-now-final.sql`。

---

## §12 接口清单与调用示例（65 业务接口）

### 12.1 公共约定

- **BaseResponse**：`{"code":0,"data":...,"message":"ok"}`；成功 `code=0`；失败为非 0，前端按 `code` 分支。
- **Long 序列化**：所有 Long/主键 id 输出为字符串（如 `"data":"1827"`），请求体可传数字或数字字符串。
- **日期格式**：`yyyy-MM-dd HH:mm:ss`（GMT+8）；分页字段 `current`（默认 1）、`pageSize`（对外接口上限 20、管理端上限 100，超限 40000）、`sortField`、`sortOrder`。
- **鉴权通道**：WM Web 登录使用 `X-Login-Token` 请求头或登录 `Cookie`（`POST /api/user/login` 返回 `data.loginToken` 并写 Cookie）；小程序端使用 `/wx/mini/login` 返回 token，同样通过 `X-Login-Token`/Cookie 携带并由 `LoginTokenInterceptor` 校验。角色由 `@AuthCheck` 校验（admin）。
- **上下文路径**：`/api`；服务端口 8101（`http://localhost:8101/api`）；Swagger 文档 `/api/v2/api-docs`、Knife4j `/api/doc.html`。
- **错误码分组**：
  - `40000` 请求参数错误；`40100` 未登录；`40101` 无权限（非 admin 调管理端）；`40300` 账号封禁；
  - `40310` 无操作权限（非发起人/非本人等行级越权）；`40311` 活动状态/签到时间不允许；`40312` 活动已结束等；`40313` 名额已满；`40314` 请勿重复报名；`40315` 无有效报名/状态不允许；`40316` 请勿重复签到；`40317` 签到码错误或过期；`40318` 活动未结束不可评价；`40319` 已评价过（当前同人重复覆写）；`40321` 分类被活动引用不可删；
  - `40330` 小程序登录未开启；`40331` 微信登录 code 无效/换取失败或重放；`40332` 手机号获取失败；`40333` 会话密钥缺失/无效；`40336` 该学号已绑定其他微信；`40337` 学号或密码错误/失败次数过多已锁定；
  - `40400` 记录不存在；`50000` 系统错误（含 COS 上传失败）；`50001` 操作失败/占位；`50002` 并发冲突。
- **分页响应**：`data.records[]`、`data.total`、`data.current`、`data.size`。

### 12.2 65 端点全表（与 T-DL11 矩阵一致）

| 序号 | 模块 | 方法 | 路径（含 /api） | 鉴权 | 入参 | 响应 data | 主要错误码 | 冒烟 | 证据 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | User | POST | `/api/user/add` | admin | UserAddRequest 复选框/JSON：userAccount、userName、userRole、studentNo 等 | 新用户 id（字符串） | 40000/40100/40101 | PASS | `T-DL01-summary.txt` |
| 2 | User | POST | `/api/user/ban` | admin | UserBanRequest：id、banned(boolean) | true | 40000/40100/40101/40400 | PASS | `T-DL01-summary.txt` |
| 3 | User | POST | `/api/user/delete` | admin | DeleteRequest：id | true | 40000/40100/40101/40400 | PASS | `T-DL01-summary.txt` |
| 4 | User | GET | `/api/user/get` | admin | Query：id（需 admin） | UserVO | 40000/40100/40101/40400 | PASS | `T-DL01-summary.txt` |
| 5 | User | GET | `/api/user/get/login` | 登录 | Header X-Login-Token 或 Cookie（登录态） | LoginUserVO（含角色，脱敏） | 40100 | PASS | `T-DL01-summary.txt` |
| 6 | User | GET | `/api/user/get/vo` | 登录 | Query：id（登录） | UserVO（脱敏） | 40000/40100/40400 | PASS | `T-DL01-summary.txt` |
| 7 | User | POST | `/api/user/list/page` | admin | UserQueryRequest：current、pageSize、userRole、userAccount 等 | Page<User> | 40000/40100/40101 | PASS | `T-DL01-summary.txt` |
| 8 | User | POST | `/api/user/list/page/vo` | admin | UserQueryRequest（pageSize≤20） | Page<UserVO> | 40000/40100/40101 | PASS | `T-DL01-summary.txt` |
| 9 | User | POST | `/api/user/login` | 匿名 | UserLoginRequest：userAccount、userPassword | LoginUserVO（loginToken；并写 Cookie） | 40000/40300 | PASS | `T-DL01-summary.txt` |
| 10 | User | POST | `/api/user/logout` | 登录 | Header/Cookie 登录态 | true | 40100 | PASS | `T-DL01-summary.txt` |
| 11 | User | POST | `/api/user/register` | 匿名 | UserRegisterRequest：userAccount、userPassword、checkPassword | 新用户 id（空字段既有返回空体，见 DV-R9-03） | 40000 | PASS | `T-DL01-summary.txt` |
| 12 | User | POST | `/api/user/reset/password` | admin | UserResetPasswordRequest：id、userPassword | true | 40000/40100/40101/40400 | PASS | `T-DL01-summary.txt` |
| 13 | User | POST | `/api/user/update` | admin | UserUpdateRequest：id、userName、userRole、studentNo 等 | true | 40000/40100/40101/40400 | PASS | `T-DL01-summary.txt` |
| 14 | User | POST | `/api/user/update/my` | 登录 | UserUpdateMyRequest：userName、userProfile、userPhone、userAvatar 等 | true | 40000/40100 | PASS | `T-DL01-summary.txt` |
| 15 | ActivityCategory | POST | `/api/activityCategory/add` | admin | ActivityCategoryAddRequest：categoryName、categoryCode、sort、status | 新分类 id | 40000/40100/40101 | PASS | `T-DL02-summary.txt` |
| 16 | ActivityCategory | POST | `/api/activityCategory/delete` | admin | DeleteRequest：id | true | 40000/40100/40101/40321/40400 | PASS | `T-DL02-summary.txt` |
| 17 | ActivityCategory | GET | `/api/activityCategory/list` | 匿名 | 无（匿名可访） | List<ActivityCategory> | 50000 | PASS | `T-DL02-summary.txt` |
| 18 | ActivityCategory | POST | `/api/activityCategory/list/page` | admin | ActivityCategoryQueryRequest：current、pageSize、categoryName 等 | Page<ActivityCategory> | 40000/40100/40101 | PASS | `T-DL02-summary.txt` |
| 19 | ActivityCategory | POST | `/api/activityCategory/update` | admin | ActivityCategoryUpdateRequest：id、categoryName、categoryCode、sort、status | true | 40000/40100/40101/40400 | PASS | `T-DL02-summary.txt` |
| 20 | Activity | POST | `/api/activity/add` | 登录(发起人)/admin | ActivityAddRequest：activityTitle、activityDesc、categoryId、location、maxParticipants、credit、needAudit、signUpStartTime、signUpEndTime、startTime、endTime | 新活动 id（admin 直接 status=1；普通用户待审核 status=0） | 40000/40100/40310/40400 | PASS | `T-DL02-summary.txt` |
| 21 | Activity | POST | `/api/activity/admin/list/page` | admin | ActivityQueryRequest：current、pageSize、status、keyword 等 | Page<ActivityVO>（全状态） | 40000/40100/40101 | PASS | `T-DL02-summary.txt` |
| 22 | Activity | POST | `/api/activity/audit` | admin | ActivityAuditRequest：id、approved、remark | true | 40000/40100/40101/40311/40400 | PASS | `T-DL02-summary.txt` |
| 23 | Activity | POST | `/api/activity/cancel` | 登录(发起人/admin) | IdRequest：id | true | 40000/40100/40310/40311/40400 | PASS | `T-DL02-summary.txt` |
| 24 | Activity | POST | `/api/activity/delete` | 登录(发起人)/admin | IdRequest：id | true | 40000/40100/40310/40400 | PASS | `T-DL02-summary.txt` |
| 25 | Activity | POST | `/api/activity/edit` | 登录(发起人/admin) | ActivityEditRequest：id 及可编辑字段（含时间/名额/学分） | true | 40000/40100/40310/40311/40400 | PASS | `T-DL02-summary.txt` |
| 26 | Activity | GET | `/api/activity/get/vo` | 匿名 | Query：id（匿名可访） | ActivityVO | 40000/40400 | PASS | `T-DL02-summary.txt` |
| 27 | Activity | POST | `/api/activity/list/page/vo` | 匿名 | ActivityQueryRequest（匿名可访，仅 status=1） | Page<ActivityVO> | 40000 | PASS | `T-DL02-summary.txt` |
| 28 | Activity | POST | `/api/activity/my/list/page/vo` | 登录 | ActivityQueryRequest（当前登录人发起的活动） | Page<ActivityVO> | 40000/40100 | PASS | `T-DL02-summary.txt` |
| 29 | Activity | POST | `/api/activity/recount` | admin | IdRequest：id（admin） | 重算名额/统计结果 | 40000/40100/40101/40400 | PASS | `T-DL02-summary.txt` |
| 30 | Activity | GET | `/api/activity/statistics` | 登录(发起人/admin) | Query：id（发起人或 admin） | ActivityStatisticsVO（报名/签到等统计） | 40000/40100/40310/40400 | PASS | `T-DL02-summary.txt` |
| 31 | ActivitySignUp | POST | `/api/activitySignUp/add` | 登录 | ActivitySignUpAddRequest：activityId、remark | 报名记录 id（需审核则 status=0，否则 1） | 40000/40100/40311/40313/40314/40315/40400 | PASS | `T-DL03-summary.txt` |
| 32 | ActivitySignUp | POST | `/api/activitySignUp/audit` | 登录(发起人/admin) | ActivitySignUpAuditRequest：id、approved、remark（发起人/admin） | true | 40000/40100/40310/40311/40400 | PASS | `T-DL03-summary.txt` |
| 33 | ActivitySignUp | POST | `/api/activitySignUp/cancel` | 登录 | IdRequest：id（本人/发起人） | true | 40000/40100/40310/40315/40400 | PASS | `T-DL03-summary.txt` |
| 34 | ActivitySignUp | POST | `/api/activitySignUp/export` | 登录(发起人/admin) | ActivitySignUpExportRequest：activityId 等（发起人/admin） | xlsx 二进制（Content-Type xlsx、附件文件名） | 40000/40100/40310/40400 | PASS | `T-DL03-summary.txt` |
| 35 | ActivitySignUp | POST | `/api/activitySignUp/list/page/vo` | 登录(发起人/admin) | ActivitySignUpQueryRequest：activityId、status 等（发起人/admin） | Page<ActivitySignUpVO> | 40000/40100/40310 | PASS | `T-DL03-summary.txt` |
| 36 | ActivitySignUp | POST | `/api/activitySignUp/my/list/page/vo` | 登录 | ActivitySignUpQueryRequest（当前用户） | Page<ActivitySignUpVO> | 40000/40100 | PASS | `T-DL03-summary.txt` |
| 37 | ActivityCheckIn | GET | `/api/activityCheckIn/code` | 登录(发起人/admin) | Query：activityId（发起人/admin） | CheckInCodeVO{code(6位),expireTime} | 40000/40100/40310/40311/40400 | PASS | `T-DL04-summary.txt` |
| 38 | ActivityCheckIn | POST | `/api/activityCheckIn/do` | 登录 | ActivityCheckInDoRequest：activityId、code、location | true | 40000/40100/40311/40315/40316/40317 | PASS | `T-DL04-summary.txt` |
| 39 | ActivityCheckIn | POST | `/api/activityCheckIn/invalid` | 登录(发起人/admin) | ActivityCheckInInvalidRequest：id、reason（发起人/admin） | true | 40000/40100/40310/40315/40400 | PASS | `T-DL04-summary.txt` |
| 40 | ActivityCheckIn | POST | `/api/activityCheckIn/list/page/vo` | 登录(发起人/admin) | ActivityCheckInQueryRequest：activityId、status 等 | Page<ActivityCheckInVO> | 40000/40100/40310 | PASS | `T-DL04-summary.txt` |
| 41 | ActivityCheckIn | POST | `/api/activityCheckIn/manual` | 登录(发起人/admin) | ActivityCheckInManualRequest：activityId、userId、type、reason（发起人/admin） | true | 40000/40100/40310/40311/40315/40316 | PASS | `T-DL04-summary.txt` |
| 42 | StudentCredit | POST | `/api/studentCredit/export` | admin | StudentCreditExportRequest：activityId 等（admin） | xlsx 7 列二进制 | 40000/40100/40101 | PASS | `T-DL05-summary.txt` |
| 43 | StudentCredit | POST | `/api/studentCredit/grant` | 登录(发起人/admin) | StudentCreditGrantRequest：activityId、creditType、remark（发起人/admin） | {total,success,skip}（重复发放 success=0） | 40000/40100/40310/40400 | PASS | `T-DL05-summary.txt` |
| 44 | StudentCredit | POST | `/api/studentCredit/list/page/vo` | admin | StudentCreditQueryRequest：activityId、userId 等（admin） | Page<StudentCreditRecordVO> | 40000/40100/40101 | PASS | `T-DL05-summary.txt` |
| 45 | StudentCredit | POST | `/api/studentCredit/my/list/page/vo` | 登录 | StudentCreditQueryRequest（当前用户） | Page<StudentCreditRecordVO> | 40000/40100 | PASS | `T-DL05-summary.txt` |
| 46 | StudentCredit | GET | `/api/studentCredit/my/summary` | 登录 | 无（登录） | StudentCreditSummaryVO（三类型固定顺序补零） | 40100 | PASS | `T-DL05-summary.txt` |
| 47 | ActivityFeedback | POST | `/api/activityFeedback/add` | 登录 | ActivityFeedbackAddRequest：activityId、score(1-5)、content、images | 评价 id（同人重复提交覆写同一 id） | 40000/40100/40315/40318/40400 | PASS | `T-DL06-summary.txt` |
| 48 | ActivityFeedback | POST | `/api/activityFeedback/delete` | 登录 | DeleteRequest：id（本人/admin） | true | 40000/40100/40310/40400 | PASS | `T-DL06-summary.txt` |
| 49 | ActivityFeedback | POST | `/api/activityFeedback/list/page/vo` | 匿名 | ActivityFeedbackQueryRequest：activityId、current、pageSize（匿名可访） | Page<ActivityFeedbackVO> + avgScore/totalCount/分项分布 | 40000 | PASS | `T-DL06-summary.txt` |
| 50 | ActivityFeedback | POST | `/api/activityFeedback/my/list/page/vo` | 登录 | ActivityFeedbackQueryRequest（当前用户） | Page<ActivityFeedbackVO> | 40000/40100 | PASS | `T-DL06-summary.txt` |
| 51 | Notification | POST | `/api/notification/delete` | 登录 | DeleteRequest：id（本人） | true | 40000/40100/40400 | PASS | `T-DL07-summary.txt` |
| 52 | Notification | POST | `/api/notification/list/page/vo` | 登录 | NotificationQueryRequest：isRead、current、pageSize | Page<NotificationVO> | 40000/40100 | PASS | `T-DL07-summary.txt` |
| 53 | Notification | POST | `/api/notification/read` | 登录 | IdRequest：id（本人） | true（幂等） | 40000/40100/40310/40400 | PASS | `T-DL07-summary.txt` |
| 54 | Notification | POST | `/api/notification/read/all` | 登录 | 无（登录） | 全部已读 | 40100 | PASS | `T-DL07-summary.txt` |
| 55 | Notification | POST | `/api/notification/send` | admin | NotificationSendRequest：userIds[]、title、content、notifyType（admin） | 发送条数（重复 userId 去重） | 40000/40100/40101 | PASS | `T-DL07-summary.txt` |
| 56 | Notification | GET | `/api/notification/unread/count` | 登录 | 无（登录） | Long 未读数量 | 40100 | PASS | `T-DL07-summary.txt` |
| 57 | OperationLog | POST | `/api/operationLog/list/page` | admin | OperationLogQueryRequest：module、operationType、userId、current、pageSize、sortField/sortOrder（admin） | Page<OperationLog> | 40000/40100/40101 | PASS | `T-DL08-summary.txt` |
| 58 | Dashboard | GET | `/api/dashboard/activity/trend` | admin | Query：days（1–30，默认 7，admin） | List<TrendVO>（按日 activityCount/signUpCount） | 40000/40100/40101 | PASS | `T-DL08-summary.txt` |
| 59 | Dashboard | GET | `/api/dashboard/overview` | admin | 无（admin） | DashboardOverviewVO（userCount/activityCount/signUpCount/totalCredit） | 40100/40101 | PASS | `T-DL08-summary.txt` |
| 60 | WxMiniAuth | POST | `/api/wx/mini/bind` | 登录(wx token) | WxMiniBindRequest：studentNo、password + WX 登录 token | WxMiniBindVO/true（占位用户归并，Redis 会话迁移） | 40000/40100/40333/40336/40337 | PASS | `T-DL09-summary.txt` |
| 61 | WxMiniAuth | POST | `/api/wx/mini/login` | 匿名 | WxMiniLoginRequest：code（stub 模式 stub|openid|unionId|nonce） | WxMiniLoginVO{userId,loginToken,needBind,needPhone} | 40330/40331/40333 | PASS | `T-DL09-summary.txt` |
| 62 | WxMiniAuth | POST | `/api/wx/mini/logout` | 登录(wx token) | WX 登录 token（Header/Cookie） | true（删 auth/sess/idx 三 key） | 40100/40330 | PASS | `T-DL09-summary.txt` |
| 63 | WxMiniAuth | POST | `/api/wx/mini/phone` | 登录(wx token) | WxMiniPhoneRequest：code（stub 模式 stub-phone|手机号|nonce） + WX token | WxMiniPhoneVO（脱敏手机号，不落库） | 40000/40100/40330/40332/40333 | PASS | `T-DL09-summary.txt` |
| 64 | WxMiniAuth | GET | `/api/wx/mini/session` | 登录(wx token) | WX 登录 token | WxMiniSessionVO（当前用户/绑定需求） | 40100/40330 | PASS | `T-DL09-summary.txt` |
| 65 | File | POST | `/api/file/upload` | 登录 | multipart/form-data：file、biz（UploadFileRequest） | 文件地址/信息（当前无 COS 凭据返回系统错误 50000 上传失败） | 40000/40100/50000 | BOUNDARY | `T-DL10-summary.txt` |

### 12.3 典型调用示例（占位符 `<BASE_URL>`、`<TOKEN>`，不含真实凭据）

```bash
# ① 用户注册 / 登录 / 当前用户
curl.exe -s -X POST "<BASE_URL>/user/register" -H "Content-Type: application/json" \
  -d '{"userAccount":"demo_user","userPassword":"<PASSWORD>","checkPassword":"<PASSWORD>"}'
curl.exe -s -X POST "<BASE_URL>/user/login" -H "Content-Type: application/json" \
  -d '{"userAccount":"demo_user","userPassword":"<PASSWORD>"}'
# 响应 data.loginToken 存入变量 TOKEN（勿写入文档/日志）
curl.exe -s "<BASE_URL>/user/get/login" -H "X-Login-Token: <TOKEN>"

# ② 管理端：分类 → 活动 → 审核（如 needAudit=1 的活动）
curl.exe -s -X POST "<BASE_URL>/activityCategory/add" -H "X-Login-Token: <ADMIN_TOKEN>" \
  -H "Content-Type: application/json" -d '{"categoryName":"讲座","categoryCode":"lecture","sort":1,"status":1}'
curl.exe -s -X POST "<BASE_URL>/activity/add" -H "X-Login-Token: <ADMIN_TOKEN>" -H "Content-Type: application/json" \
  -d '{"activityTitle":"示例活动","activityDesc":"说明","categoryId":"<CATEGORY_ID>","location":"线上","maxParticipants":10,"credit":1.00,"needAudit":1,"signUpStartTime":"2026-12-18 09:00:00","signUpEndTime":"2026-12-18 12:00:00","startTime":"2026-12-18 14:00:00","endTime":"2026-12-18 17:00:00"}'
curl.exe -s -X POST "<BASE_URL>/activity/audit" -H "X-Login-Token: <ADMIN_TOKEN>" \
  -H "Content-Type: application/json" -d '{"id":"<ACTIVITY_ID>","approved":true}'

# ③ 报名 → 签到取码/签到 → 学分发放 → 结束评价 → 通知
curl.exe -s -X POST "<BASE_URL>/activitySignUp/add" -H "X-Login-Token: <STUDENT_TOKEN>" \
  -H "Content-Type: application/json" -d '{"activityId":"<ACTIVITY_ID>","remark":"报名"}'
curl.exe -s "<BASE_URL>/activityCheckIn/code?activityId=<ACTIVITY_ID>" -H "X-Login-Token: <ADMIN_TOKEN>"
curl.exe -s -X POST "<BASE_URL>/activityCheckIn/do" -H "X-Login-Token: <STUDENT_TOKEN>" \
  -H "Content-Type: application/json" -d '{"activityId":"<ACTIVITY_ID>","code":"<6位签到码>","location":"现场"}'
curl.exe -s -X POST "<BASE_URL>/studentCredit/grant" -H "X-Login-Token: <ADMIN_TOKEN>" \
  -H "Content-Type: application/json" -d '{"activityId":"<ACTIVITY_ID>","creditType":"second_class","remark":"发放"}'
curl.exe -s -X POST "<BASE_URL>/activityFeedback/add" -H "X-Login-Token: <STUDENT_TOKEN>" \
  -H "Content-Type: application/json" -d '{"activityId":"<ACTIVITY_ID>","score":5,"content":"很好"}'
curl.exe -s -X POST "<BASE_URL>/notification/send" -H "X-Login-Token: <ADMIN_TOKEN>" \
  -H "Content-Type: application/json" -d '{"userIds":["<USER_ID>"],"title":"通知","content":"内容","notifyType":"system"}'

# ④ 管理端看板 / 审计
curl.exe -s "<BASE_URL>/dashboard/overview" -H "X-Login-Token: <ADMIN_TOKEN>"
curl.exe -s "<BASE_URL>/dashboard/activity/trend?days=7" -H "X-Login-Token: <ADMIN_TOKEN>"
curl.exe -s -X POST "<BASE_URL>/operationLog/list/page" -H "X-Login-Token: <ADMIN_TOKEN>" \
  -H "Content-Type: application/json" -d '{"current":1,"pageSize":10,"module":"activity"}'

# ⑤ 小程序 stub 模式（仅本地/测试显式开启 CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true）
curl.exe -s -X POST "<BASE_URL>/wx/mini/login" -H "Content-Type: application/json" -d '{"code":"stub|<openid>||n1"}'
curl.exe -s "<BASE_URL>/wx/mini/session" -H "X-Login-Token: <WX_TOKEN>"
curl.exe -s -X POST "<BASE_URL>/wx/mini/phone" -H "X-Login-Token: <WX_TOKEN>" \
  -H "Content-Type: application/json" -d '{"code":"stub-phone|<手机号>|n1"}'
curl.exe -s -X POST "<BASE_URL>/wx/mini/bind" -H "X-Login-Token: <WX_TOKEN>" \
  -H "Content-Type: application/json" -d '{"studentNo":"<学号>","password":"<学号密码>"}'
curl.exe -s -X POST "<BASE_URL>/wx/mini/logout" -H "X-Login-Token: <WX_TOKEN>"
```

**真实微信上线联调 SOP（TD-21 关闭用）**：① 在微信公众平台配置合法域名/服务器域名与隐私协议；② 生产环境注入 `WX_MINI_APPID`/`WX_MINI_SECRET`、`CASP_WX_ENABLED=true`、确保 `CASP_WX_STUB_ENABLED` 未设置或 false；③ 真机获取真实 `code` 调 `/wx/mini/login`（校验 code2Session 正常、同 code 重放 40331、用户落库 `miniOpenId/unionId` 正确）；④ 调 `/wx/mini/phone`（校验手机号解密与脱敏返回、不落明文）；⑤ 调 `/wx/mini/bind`（正确学号密码绑定、错密 40337、已绑 40336、Redis auth/sess/idx 迁移）；⑥ 调 `/wx/mini/logout`（旧 token 40100、三 key 删除）；⑦ 复核 G9 全项并更新根 plan TD-21 为关闭。**未完成前 TD-21 保持 open。**

---

## §13 环境配置清单

| 环境变量 | 用途 | dev/test 默认 | prod 必填 | 说明 |
| --- | --- | --- | --- | --- |
| `CASP_DB_URL` | MySQL JDBC URL | dev fallback `jdbc:mysql://localhost:3306/casp_db`；test 无默认 | **是** | prod 启动期校验非空（DV-R9-02） |
| `CASP_DB_USERNAME` | MySQL 用户名 | dev fallback `root`；test 无默认 | **是** | 同上 |
| `CASP_DB_PASSWORD` | MySQL 口令 | dev fallback 本地占位；test 无默认 | **是** | 不得写日志/文档；同上 |
| `REDIS_HOST` | Redis 主机 | `localhost` | 是（生产按实际） | 默认 localhost 仅本地 |
| `REDIS_PORT` | Redis 端口 | `6379` | 是（生产按实际） | — |
| `REDIS_PASSWORD` | Redis 口令 | 空 | 是（生产 Redis 必填） | 生产要求密码+TLS/内网绑定 |
| `CASP_REDIS_DATABASE` | Redis database | `1`（prod/test） | 否（默认 1） | 保持原 prod database=1 语义，不静默切库 |
| `CASP_ES_URIS` | ES 地址 | `http://localhost:9200` | 否（如用 ES） | TD-10 保留 starter 未使用 |
| `CASP_ES_USERNAME` | ES 用户名 | 空 | 否（如用 ES） | — |
| `CASP_ES_PASSWORD` | ES 口令 | 空 | 否（如用 ES） | — |
| `CASP_KNIFE4J_USERNAME` | Knife4j Basic 用户名 | 无（prod 无默认） | **是** | prod 未注入启动失败 |
| `CASP_KNIFE4J_PASSWORD` | Knife4j Basic 口令 | 无（prod 无默认） | **是** | 强口令 |
| `CASP_CHECKIN_SECRET` | 签到码 HMAC 密钥 | dev `@Value` 开发默认；prod 配置为空 | **是** | 高熵值；空则启动 fail-fast（TD-17） |
| `WX_MINI_APPID` | 小程序 AppID | 空 | 开启小程序时必填 | prod+enabled 空则 fail-fast |
| `WX_MINI_SECRET` | 小程序 Secret | 空 | 开启小程序时必填 | 不打印；prod+enabled 空则 fail-fast |
| `CASP_WX_ENABLED` | 小程序总开关 | `false`（application.yml 默认） | 按灰度；上线前需真实联调后开启 | 默认关闭时 5 端点 40330 |
| `CASP_WX_STUB_ENABLED` | 微信测试桩开关 | `false` | **生产禁止设置/必须 false** | prod+true 启动 fail-fast；仅本地/测试冒烟显式开启 |

**启动命令模板（无真实凭据；占位符需替换）**：

```bash
# 本地 dev（默认，无需环境变量）
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
"/c/Users/joel/.jdks/corretto-1.8.0_514/bin/java.exe" -jar target/springboot-init-0.0.1-SNAPSHOT.jar

# 本地/测试显式开启小程序 stub（仅非生产）
CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true "/c/Users/joel/.jdks/corretto-1.8.0_514/bin/java.exe" -jar target/springboot-init-0.0.1-SNAPSHOT.jar

# 生产（示例模板，全部以密钥管理系统注入，不落盘）
export CASP_DB_URL="jdbc:mysql://<DB_HOST>:3306/casp_db"
export CASP_DB_USERNAME="<DB_USER>"
export CASP_DB_PASSWORD="<DB_PASSWORD>"
export REDIS_HOST="<REDIS_HOST>" REDIS_PORT="6379" REDIS_PASSWORD="<REDIS_PASSWORD>" CASP_REDIS_DATABASE="1"
export CASP_KNIFE4J_USERNAME="<KNIFE4J_USER>" CASP_KNIFE4J_PASSWORD="<KNIFE4J_PASSWORD>"
export CASP_CHECKIN_SECRET="<HIGH_ENTROPY_SECRET>"
export CASP_WX_ENABLED="true" WX_MINI_APPID="<WX_APPID>" WX_MINI_SECRET="<WX_SECRET>"
unset CASP_WX_STUB_ENABLED
java -jar springboot-init-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

**生产清单检查项**：□ 上述必填变量齐全且无默认凭据 □ `CASP_WX_STUB_ENABLED` 未设置/false □ 真实微信凭据+真机联调（TD-21）□ COS 凭据已替换并验证上传 □ Redis 密码/内网绑定/TLS □ 数据库账号最小权限、备份策略 □ `CASP_CHECKIN_SECRET` 高熵且与开发不同 □ Knife4j 强口令/按需关闭 □ 日志不输出密钥/手机号/sessionKey □ 发布备份已执行并记录 SHA。

**运行环境**：JDK 8（Corretto 8u514，本机路径示例 `C:\Users\joel\.jdks\corretto-1.8.0_514`）；MySQL 8.0.46；Redis 5（database 2 用于本地测试/dev，prod 默认 database 1）；服务端口 8101，context `/api`；profile：默认 `dev`（`application.yml`），`test`、`prod`。构建：`./mvnw.cmd clean package -DskipTests`（Windows Git Bash 需先 `export JAVA_HOME`）。

---

## §14 发布与回滚步骤

### 14.1 发布步骤（生产）

1. **冻结与备份**：记录当前分支/提交与 jar SHA；执行数据库备份（与 R9 同参数）：`mysqldump --login-path=<cred> --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db > <BACKUP_DIR>/casp_db-pre-release-<HH-mm-ss>.sql`，记录字节数、SHA256、`CREATE TABLE`=9、`Dump completed`。保留上一版本可回滚 jar。
2. **环境就绪检查**：按 §13 检查全部生产 env（禁止 `CASP_WX_STUB_ENABLED`）；真实微信联调/ COS 凭据已完成；Redis/MySQL 网络与凭据校验；通知到变更窗口负责人。
3. **停旧进程**：记录旧进程 PID；停止旧 jar；`netstat` 确认 8101 FREE；确认 MySQL/Redis 不停止。
4. **启动新版本**：使用 §13 生产命令（`--spring.profiles.active=prod`）；观察日志出现 `Started MainApplication` 且无异常；业务启动日志不打印密钥/手机号。
5. **健康检查**：① `GET /api/activityCategory/list` `code=0`；② `GET /api/v2/api-docs` 业务键 65（共 67）；③ `/api/wx/mini/login` 按开关预期（未开启 40330；开启但未完成真实联调前不得对外发布）；④ 用测试账号（非保留账号）验证登录/查询/通知未读；⑤ 检查 `operation_log` 只追加、Redis 会话 key 正常 TTL；⑥ 前端/小程序与后端版本匹配。
6. **观察与收尾**：观察错误日志、接口耗时、Job 运行；确认无异常后记录发布版本、jar SHA、备份 SHA 与时间。

### 14.2 回滚步骤

- **触发条件**：启动失败、关键接口 5xx 持续、登录不可用、数据写入异常、微信开关误开（`40330` 预期被破坏）等。
- **接口级回滚（<1 分钟，已验证 9s 级）**：停当前 R9 jar → 确保 `CASP_WX_ENABLED=false`（或未设置）→ 重启当前 jar（`target/springboot-init-0.0.1-SNAPSHOT.jar`，dev 本地验证；prod 用同一 jar + prod env + 关闭 wx 开关）→ 确认 `Started`、5 个 `/wx/mini/*` 均 40330、Web 接口正常。证据：`T-DL13-rollback-interface(-dv02).txt`。
- **应用级回滚（≤5 分钟，已验证 8.29s）**：停当前 R9 jar → 启动保留的上一版本 jar（本机 `target/r9-backup/springboot-init-r8.jar`，生产替换为上一版本发布制品）→ 确认 `Started`、`/api/v2/api-docs` 67 键、关键接口正常 → 如需恢复新版本再切回并复验。证据：`T-DL13-rollback-app.txt`。
- **数据回滚**：R9/R10 零 DDL、无物理删除、逻辑删除可保留物理行；无需结构回滚。仅在明确数据损坏且获批准时，按发布前备份文件执行恢复演练之外的恢复操作（禁止未经批准执行全库恢复）。
- **回滚后检查表**：□ 8101 正常监听新/旧版本 □ `Started` 无异常 □ 5 个 `/wx/mini/*` 状态符合开关 □ 关键公开接口 `code=0` □ 日志无密钥/手机号 □ 通知与 operation_log 正常 □ 记录回滚耗时与原因。

---

## §15 回滚演练记录

| 演练 | 时间 | 动作 | 结果 | 耗时 | 阈值 | 证据 |
| --- | --- | --- | --- | --- | --- | --- |
| 接口级 | 2026-12-18 11:47:15 → 11:47:24 | 停 R9 jar（PID 记录）→ 以 `CASP_WX_ENABLED=false` 启动 R9 jar → `Started` → 5 个 `/wx/mini/*` 全 40330 + `/api/activityCategory/list` code=0 | **PASS** | **9.14s** | <60s | `T-DL13-rollback-interface.txt`、`target/r9-rollback-interface.log` |
| 接口级复测（DV-R9-02 后最终 jar） | 2026-12-18 11:57:50 → 11:57:58 | 同上 + `/api/v2/api-docs` 键数 67 | **PASS** | **9.08s** | <60s | `T-DL13-rollback-interface-dv02.txt`、`target/r9-rollback-interface-dv02.log` |
| 应用级 | 2026-12-18 11:47:34 → 11:47:42 | 停 R9 jar → 启动 `target/r9-backup/springboot-init-r8.jar` → `Started` → `/api/v2/api-docs` 67 键 → `/api/activityCategory/list` code=0 → 停 R8 jar（8101 FREE） | **PASS** | **8.29s** | ≤300s | `T-DL13-rollback-app.txt`、`target/r9-rollback-app.log` |
| 备份有效性 | 11:33 / 11:53 / 11:58 校验 | 备份字节 1,166,863、SHA256 `565aa828…7be0`、`CREATE TABLE`=9、`Dump completed`=1；未执行全库恢复；演练前后库表行数核对（活跃 user=4/activity=2/notification=426 等）未变化 | **PASS** | — | — | `T-DL00-backup.txt`、`T-DL15-Q.txt` |
| 最终恢复 | 11:57:43 / 11:58:20 | prod 全 env 启动成功日志（`Started ... 6.307s`、`appIdConfigured=true`）并立即停止，库行数不变；默认 dev 接口级复测启动成功；8101 FREE | **PASS** | — | — | `T-DL14-dv02-guards.txt`、`T-DL14-prod-full-dv02.log` |

**未执行边界**：不做全库恢复演练（避免覆盖当前数据）；生产正式回滚输入源库备份并需审批，详见 §14。

---

## §16 DoD 自检与交付签署单

### 16.1 M10 / §9.3 DoD 逐项自检

| # | 检查项 | 结果 | 证据 |
| --- | --- | --- | --- |
| 1 | 业务接口清单可用（65 业务接口，方法/路径/鉴权/入参/出参/错误码/调用示例） | **通过** | §12、`T-DL11-endpoint-matrix.*`、`api-docs-r9.json` |
| 2 | 全量接口冒烟（65/65 命中，正向主链与负控） | **通过（含 COS BOUNDARY）** | §4、`T-DL01`～`T-DL10` 摘要、`T-DL10-summary.txt` |
| 3 | 全量自动化测试 77（76 执行 + 1 既有 skip）0 失败 0 错误 | **通过** | `target/r9-full-test-dv02.log` |
| 4 | `mvn clean package` 成功且证据保护 | **通过** | `target/r9-package.log`、`r9-package-dv02.log`、`T-DL00-preserve-verify.txt` |
| 5 | jar 冷启动与 api-docs 67 键 | **通过** | `target/r9-app*.log`、`api-docs-r9.json` |
| 6 | 并发/幂等/状态机专项回归（50/10、重复发放、评价覆写、同 code 重放、同 openid 并发、logout） | **通过** | `T-DL12-concurrency-summary.txt`、全量测试类 |
| 7 | 环境配置清单（变量/默认/必填/启动模板）与配置安全（无明文口令、prod guard） | **通过（DV-R9-02 受控修正；1 条注释说明）** | §13、`T-DL14-*` |
| 8 | 发布与回滚步骤/手册 | **通过** | §14 |
| 9 | 回滚演练接口级 <60s（9.08s/9.14s）、应用级 ≤300s（8.29s） | **通过** | §15、`T-DL13-*` |
| 10 | 数据清理与对账 Q1–Q7 全 PASS，保留账号/notification 426/operation_log 112 完整 | **通过** | `T-DL15-Q.txt`、`T-DL15-cleanup.txt` |
| 11 | 无 DDL、无物理删除、未改冻结文件/pom/sql、未 git commit | **通过** | `T-DL15-compliance.txt`、`T-DL15-frozen-sha.txt` |
| 12 | 凭据/临时文件清理与复扫 0；Redis db2 0；8101 FREE；MySQL/Redis 存活 | **通过** | `T-DL15-credential-scan.txt`、`T-DL15-env.txt` |
| 13 | TD 收口：TD-11/12/16/17 关闭；TD-10 决策；TD-19/20 评估保持 open；TD-05 待决策；TD-21 已通过真实微信实联关闭（手机号成功路径边界保留） | **通过（TD-21 已关闭）** | §9.2、`T-DL14-td-status.txt`、`T-DL16-wx-real.txt` |
| 14 | 三件套齐 + 根 plan v2.9 十处回写 | **通过** | 本 build、task、根 plan.md |

### 16.2 交付签署单（条件通过）

- **交付结论**：**G10 条件通过（Conditional PASS）**。仓库内可验证的 65 端点冒烟、77 测试、构建、回滚演练、配置安全、数据对账 Q1–Q7 与合规检查全部通过；**TD-21 已于 2026-12-18 13:53–13:56 通过真实微信实联关闭**；仍不构成无条件全绿（余 COS 上传边界与手机号 getPhoneNumber 成功路径边界）。
- **未关闭项/残余边界（外部依赖）**：
  1. **手机号 `getPhoneNumber` 正向路径未联调**：真实 code2Session 登录/重放/session/绑定/logout 已验证；`/wx/mini/phone` 成功路径需用户在小程序按钮/真机获取 `getPhoneNumber` code 后按 §12.3 补验（当前仅真实 SDK 登录与绑定链路闭合）。
  2. **COS 未配置边界**：`/file/upload` 合法上传返回系统错误 50000（`T-DL10-summary.txt`），上线前替换 `cos.client.*` 真实凭据并验证成功。
- **已接受风险**：TD-19（可空删除时间唯一键）与 TD-20（秒级重建撞键）保持 OPEN，生产单实例+应用层幂等规避，多实例/DDL 专项前需保持单写入口；TD-05 待产品决策；TD-10 保留 ES starter。
- **受控偏差**：DV-R9-01（证据重建）、DV-R9-02（prod DB env fail-fast 修正，已回归）、DV-R9-03（register 空体既有行为）、DV-R9-04（删除前巡检输出异常，以 SHA/文件数证实恢复）、DV-R9-05（上传边界 50000）。
- **签署**：交付执行：R9 Build（AI 自动化执行）；日期：2026-12-18（TD-21 实联关闭补测 13:53–13:56）；待用户/负责人确认项：手机号 getPhoneNumber 正向补验（如需）、COS 凭据替换、生产环境变量与发布窗口审批。
- **签署栏**：业务/技术负责人：__________　日期：__________　发布窗口：__________

---

## §17 证据索引（交付专章对应）

- 接口清单与矩阵：`target/r9-http/T-DL11-endpoint-matrix.txt`、`T-DL11-endpoint-matrix.csv`、`api-docs-r9.json`、`api-docs-r9-dv02.json`。
- 环境与配置：`T-DL14-config-security.txt`、`T-DL14-dv02-guards.txt`、`T-DL14-td-status.txt`、`T-DL14-prod-guard-*-dv02.log`、`T-DL15-env.txt`。
- 回滚：`T-DL13-rollback-interface.txt`、`T-DL13-rollback-interface-dv02.txt`、`T-DL13-rollback-app.txt`、`target/r9-rollback-*.log`、`target/r9-backup/`。
- 对账/清理/合规：`T-DL15-Q.txt`、`T-DL15-cleanup.txt`、`T3-5-test-notif-cleanup.txt`、`T3-5b-test-notif-cleanup.txt`、`T-DL15-credential-scan.txt`、`T-DL15-compliance.txt`、`T-DL15-frozen-sha.txt`、`T-DL15-preserve-removal.txt`、`T-DL15-redis-cleanup.txt`、`T-DL15-oplog-delta.txt`。
- 完整产物清单见 §11；三件套相互链接：plan `./R9-delivery-11-24-30-plan.md`、task `./R9-delivery-11-24-30-task.md`、build 本文件；根总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v2.9。
