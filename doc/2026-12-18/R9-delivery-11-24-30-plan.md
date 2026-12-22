# R9 交付与上线阶段计划（M10 / G10）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R9 交付与上线**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) §4 R9、§8；权威细则 [plan-backend.md](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md) M10、§9.3 DoD；执行手册 [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) §5–§10） |
| 门禁 | **G10**（B9：DoD 全项满足、接口清单可用、回滚演练 ≤5 分钟；未通过不得宣告交付） |
| 主题前缀 | `R9-delivery-11-24-30`（task/build 共用同一前缀，不另取时间戳） |
| 落盘目录 | `doc/2026-12-18/`（连字符日期；`doc/2026_12_16/` 为历史归档，只读不改） |
| 编写时间 | 2026-12-18 11-24-30（Git Bash `date "+%H-%M-%S"` 实测） |
| 入口条件 | 根 plan **v2.8**（R8 已完成、G9 达成）；业务接口 **65**（`/v2/api-docs` 原始 **67** 键扣 `/api/`、`/api/setMenu`）；全量测试 **77 个（76 执行 + 1 既有 skip：`CosManagerTest`）**；7 类活跃业务数据基线：`user` **4**（id=1/2/4/5，三 openid 列 NULL）、`activity` 2、`activity_category` 5、`activity_sign_up`/`activity_check_in`/`student_credit_record`/`activity_feedback` 均 0；`notification` alive=**426**；`operation_log` **112 行**（R7 92 完整 + R8 20 追加，只追加）；Redis database 2 **0 key**；8101 FREE；MySQL 3306/33060 存活、便携 Redis PID 27000（6379）存活 |
| 出口门禁 | **G10**：M10 全量接口冒烟（65 业务接口）、并发/幂等/状态机专项回归、`mvn clean package` 与 `mvn test` 通过、接口清单与调用示例、环境配置清单、发布/回滚步骤、回滚演练（接口级 <1 分钟 / 应用级 ≤5 分钟）、DoD 全项与签署单（外部依赖 TD-21 见 D-2 分支口径） |
| 本轮交付 | **仅本 plan 文档**。批准后才写同前缀 `-task.md` 并进入构建；本轮不改代码、不改配置、不写库、不执行 `mvn clean`、不启动 jar、不回写根 plan（build 完成后回写 **v2.8 → v2.9** 十处） |
| 上游交接 | [R8 build §10](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R8-wxmini-10-48-19-build.md) · [根 plan §8 R9 启动指引](file:///d:/Code/campus-activity-service-platform/plan.md) · [根 plan §2.4 TD 清单](file:///d:/Code/campus-activity-service-platform/plan.md) |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实 / 冲突（2026-12-18 11:23–11:24 只读实测） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全、备份先于写库、`mvn clean` 证据保护与数据隔离（固定项） | R8 教训 **DV-R8-03**（备份晚于 T6 测试）；根 plan §8 第 1 条要求备份先于任何写库/测试/HTTP；根 plan §4 R9 要求 `mvn clean package`，但当前 `target/` 下有 `r5/r6/r7/r8-backup` 与 `r5/r6/r7/r8-http` 历史证据，`mvn clean` 会整目录删除 `target/`；实测 `target/r6-backup/`、`target/r7-backup/`、`target/r8-backup/`、`target/r8-http/`（81 文件）存在，`target/r5-backup/` 亦存在 | ① **Build 第一动作即备份**：`mysqldump --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db > target/r9-backup/casp_db-pre-r9-<HH-mm-ss>.sql`，记录字节数 + SHA256，**先于任何测试/HTTP/配置生效写库**；② **零 DDL**、不执行 `sql/create_table.sql`、**零物理 DELETE/TRUNCATE**；③ 在 `mvn clean package` **前**把 `target/r5-backup`、`r6-backup`、`r7-backup`、`r8-backup`、`r9-backup`、`r5-http`–`r8-http` 以及既有 `target/r*.log` 复制到仓库根临时保护目录 `.r9-preserve/`（位于 `target` 外），`mvn clean package` 后原样恢复回 `target/` 并逐项校验 SHA256 与文件数不变，完成后删除 `.r9-preserve/`；④ R9 夹具统一 `r9`/`R9`/`r9admin_`/`r9stu_`/`r9openid_`/`r9union_` 前缀 + 时间戳/nano，清理只走带主键 + 前缀条件的 `UPDATE ... SET deleteTime=NOW()`（或测试内 MP `removeById`）逻辑删除；⑤ 保留账号 id=1/2/4/5 **不删不改密不 ban**；历史 `notification` 426 行（`id/isRead/readTime` diff 为空）、R2–R8 已逻辑删除物理行（含 R8 用户 72 行、R8 测试通知 240 行）**不复活、不复用、不修改**；`operation_log` **只追加不删除不修改**（R7 92 + R8 20 = 112 行完整性单独校验，R9 新增行登记终态）；⑥ 允许 SQL 仅更新 R9 自有夹具 activity 的时间窗字段（用于状态机/签到/评价窗口，不触碰保留活动/种子数据），记录 id 与前后值；⑦ 不改冻结文件：`sql/create_table.sql`、`MainApplication`、`LogInterceptor`、`AuthInterceptor`、`LoginTokenInterceptor`、`OperationLogAspect`、`GlobalExceptionHandler`、`MyBatisPlusConfig`、`WxMpController`、`WxOpenConfig`、`CorsConfig`；不 `git commit`（除非用户明确要求）。 |
| **D-1** | 配置与凭据环境变量化（关闭 TD-11/TD-12/TD-16/TD-17） | 实测：`application.yml` L23-27 数据源 `url/username=root/password=password` 明文；L70-94 `wx.mp/open` 占位 `xxx`、`wx.miniapp` 已是 `${WX_MINI_APPID:}`/`${WX_MINI_SECRET:}`；L103-108 `knife4j`；`application-prod.yml` L4-37 明文 `username: root`/`password: password`、`spring.redis.password: 123456`、ES `password: 123456`、`knife4j.basic username: root/password: 123456`，且 `spring.redis.database: 1`；`application-test.yml` L4-26 同样明文重复声明 datasource/redis/ES；`CheckInCodeManager.java` L54-57 `@Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}")` 开发默认密钥，无空值保护；环境变量 `CASP_DB_*`/`REDIS_PASSWORD`/`CASP_CHECKIN_SECRET` 当前均未设置 | **仅授权以下配置/代码改动**（不新增依赖、不新增业务接口/错误码）：① `application.yml`：dev 保留本地可用默认值，数据源改为 `${CASP_DB_URL:jdbc:mysql://localhost:3306/casp_db}`、`${CASP_DB_USERNAME:root}`、`${CASP_DB_PASSWORD:password}`，Redis 维持 `${REDIS_HOST}/${REDIS_PORT}/${REDIS_PASSWORD}`，不改变现有 profile/database/context；② `application-prod.yml`：数据源改为无默认 `${CASP_DB_URL}`/`${CASP_DB_USERNAME}`/`${CASP_DB_PASSWORD}`，Redis 改为 `${REDIS_HOST:localhost}`、`${REDIS_PORT:6379}`、`${CASP_REDIS_DATABASE:1}`、`${REDIS_PASSWORD:}`，ES 凭据改为 `${CASP_ES_USERNAME:}`/`${CASP_ES_PASSWORD:}`，`knife4j.basic.username/password` 改为 `${CASP_KNIFE4J_USERNAME}`/`${CASP_KNIFE4J_PASSWORD}`，新增 `casp.checkin.secret: ${CASP_CHECKIN_SECRET:}`（空值由 ④ fail-fast 拦截），**保持 `spring.redis.database` 原有效果不静默切库**；③ `application-test.yml` 同样改为环境变量占位（与 prod 使用同一组变量名，消除明文口令漂移，TD-11/TD-12/TD-16 纳入关闭）；④ `CheckInCodeManager.java` 构造器增加空/纯空白密钥校验：`StringUtils.isBlank(secret)` 时抛 `IllegalStateException`（不打印密钥值，throw message 不含 secret），dev 因 `casp.checkin.secret` 未配置仍命中 `@Value` 默认值不受影响，prod 未注入 `CASP_CHECKIN_SECRET` 时启动 fail-fast（TD-17 关闭）；⑤ 不改 `pom.xml`、不改 `sql/`、不改任何冻结文件；⑥ 构建期验证：全量测试 77/0/0/1、默认 dev 启动成功、`--spring.profiles.active=prod` 配齐环境变量可启动、缺 `CASP_CHECKIN_SECRET`/缺 DB 变量按预期 fail-fast（命令证据记录 build §9/§11，不泄露任何真实凭据）。 |
| **D-2** | TD-21 真实微信联调分支、桩关闭验证与防误开检查 | 实测环境变量 `WX_MINI_APPID=UNSET`、`WX_MINI_SECRET=UNSET`、`CASP_WX_ENABLED=UNSET`、`CASP_WX_STUB_ENABLED=UNSET`，本机无真机/微信开发者工具联调条件；`application.yml` L117-130 `casp.wx.enabled: false`、`stub-enabled: false`；R8 build §10 明确 TD-21 为 R9 上线检查项；根 plan §8 第 5 条要求“保持 stub=false、真实 appid/secret、真实 code2Session/手机号联调并复核 G9” | **防误开检查（必做，代码）**：`WxMiniConfig.java` 注入 `WxMiniProperties` + `Environment`，① 若 active profile 含 `prod` 且 `casp.wx.stub-enabled=true` → 启动抛 `IllegalStateException`（拒绝生产启用测试桩）；② 若 active profile 含 `prod` 且 `casp.wx.enabled=true` 但 `wx.miniapp.appid` 或 `secret` 为空 → 启动抛 `IllegalStateException`（fail-closed，避免线上灰度开启却无凭据）；日志仅打 `appIdConfigured` 布尔，不打印 secret。**验证途径（两条分支）**：**分支 A（若用户在 Build 阶段提供真实 `WX_MINI_APPID`/`WX_MINI_SECRET` 且具备真机/微信开发者工具）**：按真实微信联调步骤验证 code2Session 登录、手机号获取、errcode 行为与 G9 复核，通过后关闭 TD-21；**分支 B（默认：无真实凭据/真机）**：不伪造联调，执行可做的上线前检查——默认 jar（不设 `CASP_WX_ENABLED`）5 端点全 40330；仅设 `CASP_WX_ENABLED=true` 且不设 `CASP_WX_STUB_ENABLED` 时，用伪造 code 调 `/wx/mini/login` 必返回 **40331**（证明未进入桩模式、真实 SDK 通道 fail-closed）；prod profile + stub=true 启动失败证据；扫描 env/日志/配置确认无 stub 开启；输出“真实微信上线联调 SOP + 核对表”，**TD-21 保持 open 作为外部发布阻塞项**，在 G10 签署单中显式列为外部依赖未闭环，**不宣告 G10 无条件全绿**（待用户提供凭据完成分支 A 再关闭）。 |
| **D-3** | R9 交付文档形态与签署单落点 | 根 plan §4 R9/§8 要求接口清单与调用示例、环境配置清单、发布与回滚步骤、回滚演练、签署单；本仓库阶段规程要求每轮只新增三件套文档、不新增 README/额外说明文档；M10 原文“可直接由 doc.html 导出” | **不新增三件套之外的 md 文档**；全部交付物写入同前缀 `build.md` 的专章（计划 §0–§17 骨架）：`§12 接口清单与调用示例`（65 行业务接口表 + 公共鉴权/BaseResponse/Long 序列化约定 + 典型调用链示例）、`§13 环境配置清单`（环境变量表：变量名/用途/开发默认/生产必填/示例占位，不含真实凭据）、`§14 发布与回滚步骤`、`§15 回滚演练记录`、`§16 DoD 自检与交付签署单`；原始机器可读 api-docs 存档 `target/r9-http/api-docs-r9.json`，接口矩阵/冒烟断言明细存 `target/r9-http/`；不修改 `doc/2026_12_16/` 归档。 |
| **D-4** | 全量接口冒烟范围、夹具与外部占位接口处理 | 65 业务接口按 Controller 分布实测：`User` 14、`ActivityCategory` 5、`Activity` 11、`ActivitySignUp` 6、`ActivityCheckIn` 5、`StudentCredit` 5、`ActivityFeedback` 4、`Notification` 6、`OperationLog` 1、`Dashboard` 2、`WxMiniAuth` 5、`File` 1 = **65**（`/v2/api-docs` 67 键仅多 `/api/`、`/api/setMenu` 两非业务键）；保留 admin 帐号明文口令不可用（R8 DV-R8-07），须用 SQL 插入 R9 临时管理员夹具 `r9admin_*`（BCrypt 已知测试口令，role=admin）及学生夹具 `r9stu_*`；`/file/upload` 正向依赖真实腾讯 COS 凭据（`application.yml` `cos.client.*` 仍 `xxx` 占位，`CosManagerTest` 既有 `@Disabled`），本机无 COS 凭据；`WxMiniAuth` 需 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true` 启动 | 一次性完成 **65/65 业务端点冒烟矩阵**（每端点至少 1 条请求并记录 HTTP 状态、业务 code、关键响应字段与是否 PASS）；按域拆 `T-DL01`～`T-DL10`（详见 §5.2），覆盖正向主链 + 40100/40101/40310/40000/业务错误码负控；**夹具**：管理员/学生/绑定目标/分类/活动/报名/签到/学分/评价/通知全部 `R9-`/`r9` 前缀 + 时间戳，登记 id 清单；允许通过 SQL 为 R9 自有 activity 调整活动时间窗/状态相关时间字段以跑通状态机与签到/评价（仅限 R9 夹具 id，前后值记录）；**边界**：`/file/upload` 完成未登录 40100、非法 biz 40000、合法 multipart 请求（无 COS 凭据预计返回系统错误 50001 上传失败）三类取证，**不伪造上传成功**，在 build §9 与签署单列为外部依赖（COS 未配置）并给出上线前替换 COS 凭据后的验证命令；`/wx/mini/*` 以 D-2 分支 B 的 stub 模式完成正向联调，真实微信正向边界同 D-2；**副作用**：HTTP 调用带 `@OperationLog` 端点会 append-only 追加 `operation_log` 行，全部登记终态 112+N，不清理；业务触发的 R9 通知按 R9 夹具 user/activity 标记逻辑删除，恢复 notification 426 基线；`/wx/**` 仍不产生审计行。 |
| **D-5** | 回滚演练口径与旧版本制品保留 | 根 plan §4 R9：回滚演练“接口级 < 1 分钟 / 应用级 ≤ 5 分钟”；当前 `target/springboot-init-0.0.1-SNAPSHOT.jar` 为 R8 构建产物（11:16，136,030,416 B），`mvn clean` 会删除它；本阶段无 DDL、无新增业务接口，R9 代码改动仅 `CheckInCodeManager`/`WxMiniConfig` + 配置 yml | 在 `mvn clean package` **前**复制 R8 jar 到 `target/r9-backup/springboot-init-r8.jar`（并入 D-0 的 `.r9-preserve` 保护，校验 SHA256），作为“上一已知可用版本”；**接口级回滚演练**：在 R9 jar 启动状态下模拟 `/wx/**` 故障，停进程 → 以 `CASP_WX_ENABLED=false`（默认）重启同 R9 jar（或按实际告警选择关闭 `/wx` 开关的等价验证）→ 5 个 `/wx/mini/*` 均返回 40330、Web 关键接口正常，记录总耗时需 **< 60s**；**应用级回滚演练**：停 R9 jar → 启动 `springboot-init-r8.jar`（不改库、不清理数据）→ 验证 Started、`/v2/api-docs` 67 键、关键接口可用，记录总耗时需 **≤ 300s** → 再停旧 jar、启动 R9 jar 恢复最终态；**数据库回滚**：R9 零 DDL、仅逻辑删除夹具，备份 `casp_db-pre-r9-*.sql` 与前序备份做 SHA/文件头/表清单校验并写入回滚手册（不执行全库恢复演练，避免覆盖当前库；声明此边界）。 |
| **D-6** | TD-10 / TD-19 / TD-20 / TD-05 处置 | `pom.xml` L54-58 存在 `spring-boot-starter-data-elasticsearch`，主代码无 ES Repository/引用（R0 已删 ES 映射）；TD-19/TD-20 为可空 `deleteTime` 唯一键与秒级 `deleteTime` 撞键的结构性缺陷；TD-05 登录口令长度仍“仅校验非空”待产品决策 | ① **TD-10**：决策 **保留 starter 不删**（当前无运行时故障、无业务引用；R9 以交付稳定为先，删除依赖会引入构建/传递依赖回归风险），在交付风险清单标明“post-release 优化项”，不改为新增依赖；② **TD-19/TD-20**：输出结构化评估（方案对比：删除标记列/生成列唯一索引/删除行复活/分布式锁/应用层幂等现状），**零 DDL、不改表结构、不修复**，明确残留风险与生产规避措施（单实例/应用层锁/禁止绕过应用写入），保持 open 并在签署单列为“已接受风险”；③ **TD-05** 维持待产品决策；④ 不新增 403xx 错误码、不引入 validation/Redis 签到等任何依赖。 |
| **D-7** | 不做范围、`mvn clean` 授权与根 plan 回写 | 根 plan §8 第 4/5/8 条；R8 D-10；阶段规程 SOP | **不做**：新增业务接口/第 66 个端点、业务语义改造、DDL/索引（B2）、前端/小程序页面、微信真实支付/订阅消息、TD-19/20 结构性修复、`git commit`、修改 `doc/2026_12_16/` 归档、违反 B6 `session_key` 约束、删除/清理 `operation_log`。**允许**：R9 按根 plan §4 R9 执行 `mvn clean package -DskipTests`（仅 R9 授权，且必须先执行 D-0 的 `.r9-preserve` 保护与 SHA 复核）；D-1/D-2 授权的 5 个文件改动（`application.yml`、`application-prod.yml`、`application-test.yml`、`CheckInCodeManager.java`、`WxMiniConfig.java`）；D-0 的备份/夹具逻辑清理。**文档**：批准后写同前缀 task（全部 `[ ]`）；build 完成后 task 全勾选、build 含 §0–§17（G10 对照、交付物、构建测试、T-DL 取证、独立验算、Q 对账、清理、合规、DV、TD 决策、接口清单/环境配置/发布回滚/回滚演练/DoD 签署单、R10/上线交接、证据索引）、根 plan 回写 **v2.9** 十处；不新增其他说明文档。 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标（M10 验收与交付）

1. **全量接口冒烟**：对 65 个业务接口逐条完成 HTTP 冒烟（含正向主链与鉴权/参数/状态负控），用矩阵文件记录每端点覆盖情况，确保 65/65 有据可查；覆盖 `/v2/api-docs` 67 键（65 业务 + `/api/`、`/api/setMenu` 非业务）且接口数不增不减。
2. **专项回归**：跑全量 `mvn test`（77/0/0/1）作为并发/幂等/状态机专项回归主证据，并以 HTTP 补证关键链路（名额 50/10、重复发放跳过、评价覆写单活跃行、爽约/状态流转 Job、小程序同 openid/同 code 并发、登出即删 key）。
3. **构建可交付**：在 **保护历史证据与备份前提下** 执行 `mvn clean package -DskipTests` 成功、`mvn test` 通过、jar 冷启动成功；输出发布与回滚步骤。
4. **交付文档**：在 build.md 内产出可直接使用的《接口清单与调用示例》（65 行 + 公共约定 + 示例）、《环境配置清单》、《发布与回滚手册》、《回滚演练记录》、《DoD 签署单》。
5. **回滚演练**：实测接口级回滚 < 1 分钟（`/wx/**` 灰度关闭重启至 40330 恢复）、应用级回滚 ≤ 5 分钟（回退 R8 jar 并验证后恢复 R9 jar），记录命令、时间点、耗时与证据文件。
6. **配置安全与技术债**：按 D-1 完成 TD-11/TD-12/TD-16/TD-17 环境变量化 + 空密钥 fail-fast；按 D-2 完成 TD-21 防误开检查与分支验证/阻塞登记；按 D-6 完成 TD-10 决策与 TD-19/TD-20 评估；保留 TD-05 待决策。

### 1.2 门禁 G10（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G10-1 全量接口冒烟** | 65 个业务端点全部有 HTTP 冒烟记录：65/65 端点矩阵 PASS（允许 D-4 声明的外部占位边界项单列）；关键正向链路（登录→分类→活动→报名→签到→学分→评价→通知→审计/看板→小程序）字段/错误码符合既有契约；`/v2/api-docs` 仍 67 键；无新增/缺失端点 | `T-DL01`～`T-DL10` 响应/矩阵 `T-DL11-endpoint-matrix.txt`、`api-docs-r9.json` 键 diff（67-2=65） |
| **G10-2 专项回归** | 全量 `mvn test` 0 Failures/0 Errors、77（76 执行 + 1 既有 skip）通过；并发/幂等/状态机用例（R3 50/10、R5 并发发放、R6 评价单活跃行、R8 小程序并发、Job 状态流转）均绿；HTTP 补证：50 并发抢 10 名额恰 10 成功/40×40313、重复 credit `{total,0,total}`、评价重复同 id 覆写、同 code 重放 40331、同 openid 20 并发单活跃行、logout 三 key 清零 | `target/r9-full-test.log` surefire 汇总、`T-DL12-concurrency/*`、`T-DL02`–`T-DL10` 摘要 |
| **G10-3 构建与启动** | `mvn clean package -DskipTests` BUILD SUCCESS（日志+jar 字节数/时间）；`mvn test` 通过；jar 冷启动 `Started MainApplication`、无 `Unknown column`/Bean 冲突；`.r9-preserve` 恢复后历史 backup/evidence 文件数与 SHA 不变 | `target/r9-package.log`、`target/r9-full-test.log`、`target/r9-app*.log`、`T-DL00-preserve-sha.txt` |
| **G10-4 交付文档** | build.md 含 §12 接口清单与调用示例（65 端点全部列出、方法/路径/鉴权/入参/出参/主要错误码 + 公共约定 + 关键调用示例）、§13 环境配置清单、§14 发布/回滚手册、§15 回滚演练记录、§16 DoD 签署单 | build.md 对应章节与 `target/r9-http/` 证据链接 |
| **G10-5 回滚演练** | 接口级回滚实测** < 60 秒**（/wx/** 关闭后 5 端点 40330、Web 正常）；应用级回滚实测 **≤ 300 秒**（R8 jar 拉起成功、api-docs 67、关键接口正常，后恢复 R9 jar）；记录起止时间戳与耗时 | `T-DL13-rollback-interface.txt`、`T-DL13-rollback-app.txt`、`T-DL13-rollback-*.log` |
| **G10-6 配置安全与技术债** | TD-11/TD-12/TD-16/TD-17：三份 yml 无明文口令硬编码（扫描 0 明文命中，允许 dev fallback 变量占位）；prod 缺 `CASP_CHECKIN_SECRET` 启动 fail-fast；prod 缺 DB 环境变量 fail-fast；默认 dev/tests 正常；TD-21 防误开 guard（prod+stub=true fail-fast）实测；TD-21 按 D-2 分支 A/B 如实结论（默认 B 保持 open 登记为外部阻塞）；TD-10 决策、TD-19/20 评估写入 build §9 | `T-DL14-config-security.txt`、`T-DL14-prod-guard-*.log`、`T-DL14-td-status.txt`、build §9 |
| **G10-7 数据、清理、环境与凭据** | R9 各表活跃残留 0（Q4/Q5）；保留账号 4 活跃且未改密；notification 426 与 R8 基线逐行 diff 为空（含 R9 测试/冒烟通知副作用清理后）；`operation_log` R7 92 + R8 20 = 前 112 行完整未改，R9 仅追加 N 行并登记；Redis db2 `DBSIZE=0`；R9 相关工作区临时 token/cookie/口令文件已删除复扫 0；8101 FREE；MySQL/Redis 存活；未 `git commit`、未改冻结文件 | `T-DL15-Q.txt`、`T-DL15-cleanup.txt`、`T-DL15-credential-scan.txt`、`T-DL15-compliance.txt`、`T-DL15-env.txt` |
| **G10-8 三件套与回写** | task 全部 `[x]`（0 `[ ]`）；build 完整；根 plan **v2.9** 十处回写且无旧阶段/旧计数残留 | 文件检查与 Grep 自检输出 |
| **G10-9（外部）真实微信** | 若提供真实 `WX_MINI_APPID`/`WX_MINI_SECRET` 与真机：真实 code2Session/手机号联调通过、G9 复核、TD-21 关闭；否则按 D-2 分支 B 记录 TD-21 open 为外部发布阻塞，**G10 签署单不得写“无条件全绿”** | `T-DL14`/build §16 签署单声明 |

### 1.3 明确不在本阶段范围（防蔓延）

- 不新增/删除业务接口，不新增第 66 个 `/wx/**` 端点，不新增错误码；不改 R1–R8 业务状态机、权限、响应字段语义；不引入任何新依赖（B7 白名单不变；除 D-1/D-2 授权的 `CheckInCodeManager`/`WxMiniConfig` 外不改业务代码）。
- 不做 TD-19/TD-20 结构性修复（仅评估），不执行任何 DDL/索引/`create_table.sql`、不物理删除数据；不修改 `operation_log` 既有 112 行。
- 不做真实微信支付/订阅消息、小程序前端、公众号流程改造；不实现 COS 真实凭据上传（仅记录外部占位边界与验证命令）。
- 不做 `git commit`（除非用户明确要求）；不删除历史备份/证据；不修改 `doc/2026_12_16/` 归档；不新增三件套之外的说明文档（交付物落 build 专章）。

---

## 2. 现状核对结论（2026-12-18 11:23–11:24 只读实测）

### 2.1 仓库 / 进程 / 环境

- `git log --oneline -3`：`3173ee8 docs: 补充 P0-03 Git 基线已完成记录`、`24a758b chore: 初始化仓库并提交 P0 工程基线（P0-01~P0-18）`；当前分支 `feature/p0-baseline`；`git status --short` 共 **129** 条（R1–R8 累计未提交改动，本阶段不 commit）。
- 时间/Git Bash：`date` 实测 `2026-12-18 11-24-30`；`doc/2026-12-18/` 现有 R7/R8 三件套与 `Enter R6 Stage.md`，本次仅新增本 plan。
- JDK：`/c/Users/joel/.jdks/corretto-1.8.0_514/bin/java.exe` → `openjdk version "1.8.0_514"`；Maven 通过 `./mvnw.cmd`。
- 端口/进程：`netstat -ano` 显示 **8101 无 LISTENING（FREE）**；MySQL `0.0.0.0:3306` / `[::]:3306` LISTENING（PID 8016）、Redis `0.0.0.0:6379` LISTENING（PID 27000）；Redis db2 `DBSIZE=0`；禁止停止 MySQL/Redis。
- 环境变量只读检查：`WX_MINI_APPID=UNSET`、`WX_MINI_SECRET=UNSET`、`CASP_WX_ENABLED=UNSET`、`CASP_WX_STUB_ENABLED=UNSET`、`CASP_CHECKIN_SECRET=UNSET`。
- 历史制品：`target/r6-backup/casp_db-pre-r6-210233.sql`（409,885 B）、`target/r7-backup/casp_db-pre-r7-09-55-28.sql`（794,144 B）、`target/r8-backup/casp_db-pre-r8-11-07-37.sql`（1,052,633 B）存在；`target/r8-http/` 81 个文件；`target/surefire-reports/` 17 个报告文件；`target/springboot-init-0.0.1-SNAPSHOT.jar` 为 R8 构建 jar（11:16）——以上在 `mvn clean` 前须保护（D-0/D-5）。

### 2.2 库表与数据实测（`casp_db`，`mysql --login-path=casp` 只读）

- 版本：`8.0.46`。
- 活跃行数：`user=4`、`activity=2`、`activity_category=5`、`activity_sign_up=0`、`activity_check_in=0`、`student_credit_record=0`、`activity_feedback=0`、`notification=426`、`operation_log=112`。
- 保留账号：id=1（admin）、id=2（2023010101）、id=4（r2stu01）、id=5（r2stu02）；R8 交接确认三 openid 列 NULL、未改密；R9 不触碰。
- 约束/DDL：9 表、`user` 6 索引（`uk_userAccount`/`uk_miniOpenId`/`uk_unionId`/`uk_mpOpenId`/`idx_studentNo`/PRIMARY）、`activity_sign_up`/`student_credit_record`/`activity_feedback` 含可空 `deleteTime` 唯一键（TD-19/TD-20 既有事实）；本轮零 DDL。
- `operation_log`：无 `deleteTime`/`updateTime`，只追加；R7 92（id 1–92）+ R8 20（id 93–112）=112 行。
- 数据保护：R2–R8 业务夹具均已逻辑删除且物理保留，不复活/复用；R9 清理只逻辑删除本轮新增夹具。

### 2.3 既有代码/配置盘点（与 R9 改动面相关）

| 对象 | 现状（实测） | R9 处置 |
| --- | --- | --- |
| 业务端点 | 13 Controller，**65** 业务接口；`/v2/api-docs` `target/r8-http/T-WX00-api-docs-after.json` 实测 **67** keys（`/api/` 与 `/api/setMenu` 非业务） | 不新增端点；build §12 全量清单 + T-DL01–10 逐个冒烟 |
| 测试 | 16 个测试类，`target/surefire-reports/` 17 份；R8 全量 **77（76 执行 + 1 skip `CosManagerTest`）** | 不要求新增测试类；全量重跑作为 G10-2 主证据；测试副作用按 D-0 清理 |
| `application.yml` | L23-27 明文数据源 `root/password`；L28-39 Redis 已 env 占位；L70-94 `wx.miniapp` 已 env 占位；L115-130 `casp.wx.*` 默认关闭 + `stub-enabled:false` | D-1：仅数据源密码/URL/用户名改 env 占位（保留 dev 默认值），其余尽量不动 |
| `application-prod.yml` | L4-37 明文 DB/Redis/ES/knife4j 口令；`spring.redis.database: 1`；`mybatis-plus.log-impl: ''`；knife4j basic enabled | D-1：凭据全部 env 占位 + 新增 `casp.checkin.secret: ${CASP_CHECKIN_SECRET:}`；保留 database/log/knife4j enable 语义 |
| `application-test.yml` | L4-26 重复声明 datasource/redis/ES 明文 | D-1：同组 env 占位，消除明文漂移 |
| `CheckInCodeManager.java` | L54-57 构造器 `@Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}")`，无空值校验 | D-1：blank fail-fast（消息不含密钥） |
| `WxMiniConfig.java` | L23-42 `@Bean WxMaService` 只读 appid/secret，日志只打 `appIdConfigured` 布尔 | D-2：加 prod+stub fail-fast 与 prod+enabled+空白凭据 fail-fast（不打印 secret） |
| `WxMiniManager.java` / `WxMiniAuthServiceImpl.java` | R8 落地，stub 开关 `casp.wx.stub-enabled` 默认 false；`/wx/**` 无 `@OperationLog` | 不改；T-DL09 验证 stub 关闭时 40331、stub 开启正向 5 端点、关灰度 40330 |
| `FileController.java` / `CosManager.java` | `/file/upload` 校验 biz/文件大小后缀/登录后调 `cosManager.putObject`；COS 配置仍 `xxx` 占位，`CosManagerTest` 既有 `@Disabled` | 不改；T-DL10 仅负控 + 合法请求边界取证（无 COS 凭据不伪造成功） |
| `pom.xml` | 含 `spring-boot-starter-data-elasticsearch`（L54-58）、`wx-java-mp`、`wx-java-miniapp:4.4.0`、`spring-security-crypto`；无 validation | D-6：保留不删；不改 `pom.xml` |
| 定时任务 | `ActivityStatusJob`（每分钟 1→2→3）、`SignUpAbsentJob`（每 5 分钟 1→4） | 不改；回归由既有测试 + HTTP 夹具时间窗验证 |
| 既有文档 | 根 plan v2.8（R8 完成、G9）；R8 build §10 交接 5 条；`plan-backend.md` M10 L696-703 / DoD L764-775 | 接收；`plan-backend.md` 只读不改 |

### 2.4 上游交接逐条接收 / 裁决

- R8 build §10 第 1 条基线（65 接口/77 测试/4 活跃 user/426 notification/112 operation_log/Redis 0/8101 FREE/MySQL·Redis 存活）—— **实测全部一致，接收**。
- 第 2 条配置安全（`casp.wx.enabled` 灰度、`stub-enabled=false`、`WX_MINI_APPID/SECRET` 环境注入、日志不打印 secret）—— **接收**并增加 D-2 启动期 guard（TD-21 防误开）。
- 第 3 条数据注意（R8 逻辑删除物理行 72、240 条测试通知物理行、备份保留、不执行 create_table.sql）—— **接收**并写入 D-0 保护清单。
- 第 4 条待办（TD-21、TD-19/20、TD-11/12/16/17、Redis 生产安全、全量测试副作用清理）—— **接收**：TD-11/12/16/17 由 D-1 关闭；TD-21 由 D-2 分支；TD-19/20 由 D-6 评估留开放；TD-10/TD-05 由 D-6；测试副作用由 D-0/D-4 清理。
- 第 5 条入口（新三件套、先全量备份后动配置/数据）—— **接收**，本 plan 为第 1 步；D-0 明确备份先于任何写库/测试/配置生效验证。

---

## 3. 技术方案与交付方案

### 3.1 改动面（仅 D-0/D-1/D-2 授权）

| 类型 | 文件 | 改动要点 | 约束 |
| --- | --- | --- | --- |
| 修改配置 | `src/main/resources/application.yml` | datasource `url/username/password` 改为 `${CASP_DB_URL:jdbc:mysql://localhost:3306/casp_db}` / `${CASP_DB_USERNAME:root}` / `${CASP_DB_PASSWORD:password}`；其余既有配置不变 | 保留 dev 本地可启动默认；不改端口/context/`spring.profiles.active: dev`/`session.store-type`/`map-underscore-to-camel-case:false`/`casp.wx.*` 默认值 |
| 修改配置 | `src/main/resources/application-prod.yml` | DB 无默认 env 占位；Redis `${REDIS_HOST:localhost}`/`${REDIS_PORT:6379}`/`${CASP_REDIS_DATABASE:1}`/`${REDIS_PASSWORD:}`；ES `${CASP_ES_USERNAME:}`/`${CASP_ES_PASSWORD:}`；knife4j `${CASP_KNIFE4J_USERNAME}`/`${CASP_KNIFE4J_PASSWORD}`；新增 `casp.checkin.secret: ${CASP_CHECKIN_SECRET:}`；保留 `mybatis-plus.log-impl: ''`/`knife4j.basic.enable: true`/`spring.redis.database` 语义 | 不打印/不落盘真实凭据；不执行 prod 真实写入（仅启动校验） |
| 修改配置 | `src/main/resources/application-test.yml` | datasource/redis/ES 改同一组 env 占位（与 prod 变量名一致），无明文口令 | 不改 profile 语义、不改端口 |
| 修改代码 | `src/main/java/com/yupi/springbootinit/manager/CheckInCodeManager.java` | 构造器接收 secret 后 `StringUtils.isBlank(secret)` 抛 `IllegalStateException("签到码密钥未配置")`（消息不含值）；dev `@Value` 默认值仍生效；其余 HMAC 逻辑/常量/方法签名不变 | 中文错误消息；不打印 secret；不改 `ActivityConstant`/接口 |
| 修改代码 | `src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java` | `@Bean` 方法增加 `WxMiniProperties` + `Environment` 参数；若 active profile 含 `prod` 且 `stubEnabled=true` → 抛 `IllegalStateException("生产环境禁止启用微信测试桩")`；若 active profile 含 `prod` 且 `enabled=true` 且 appid/secret 任一空白 → 抛 `IllegalStateException("生产环境开启小程序功能必须配置 appid/secret")`；日志继续只打 `appIdConfigured` 布尔；`WxMaService` 装配逻辑不变 | 不打印 secret/appid 全值；不改变 `WxMiniProperties` 默认值；不改 `WxMiniManager`/Controller |
| 交付文档 | `doc/2026-12-18/R9-delivery-11-24-30-build.md` | 本阶段唯一新增文档；含 §0–§17（含接口清单/环境配置/发布回滚/回滚演练/DoD 签署单/交接/证据索引） | 不新增其他 md；不修改归档 |
| 根总纲 | `plan.md` | Build 完成后回写 v2.8→v2.9 十处 | 不提前改 |
| 不修改 | `pom.xml`、`sql/create_table.sql`、冻结文件清单、所有既有业务 Controller/Service/Mapper/Entity/DTO/VO/Enum/Job/Test | — | 发现必须改动时停下记录 DV 并请示 |

### 3.2 接口清单与调用示例交付（build §12 口径）

- 从 `target/r9-http/api-docs-r9.json` 提取 67 键，去掉 `/api/`、`/api/setMenu` 得 65 业务接口；按 12 个业务 Controller 分组列全：列 = 序号 | 方法 | 完整路径（含 `/api` 上下文） | 鉴权（公开 / 登录 token / admin `@AuthCheck` / 发起人·admin 行级） | 请求 DTO/Query/Path | 响应 data | 主要错误码。
- 公共约定：`BaseResponse{code,data,message}`；成功 `code=0`；Long→字符串；日期 `yyyy-MM-dd HH:mm:ss`；登录头 `X-Login-Token` 与 Web session 双通道；分页上限（对外 ≤20、管理端 ≤100）；错误码分组（40000/40100/40101/40300/40310–40323/40330–40337/40400/50000/50001/50002）。
- 典型调用示例（不含真实口令/token）：① 用户注册/登录/取当前用户；② 管理员建分类—建活动—审核—发布—报名—签到（取码→do）—学分发放—结束评价—通知；③ 管理端看板/日志查询；④ 小程序 stub 模式 login→session→phone→bind→logout 与生产 env 说明；每例给 `curl.exe` 命令模板（占位符 `<TOKEN>`、`<BASE_URL>`）与关键响应字段。
- 65 端点逐一在 T-DL01–T-DL10 冒烟矩阵中对应编号，以便交叉定位。

### 3.3 环境配置清单（build §13 口径）

- 运行环境：JDK 8（Corretto 8u514）、MySQL 8.0.46、Redis 5.0.14.1、端口 8101、context `/api`、profile（dev/test/prod）。
- 环境变量表（变量名 | 用途 | 开发/测试默认 | 生产必填 | 备注）：`CASP_DB_URL`、`CASP_DB_USERNAME`、`CASP_DB_PASSWORD`、`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`、`CASP_REDIS_DATABASE`、`CASP_ES_USERNAME`、`CASP_ES_PASSWORD`、`CASP_KNIFE4J_USERNAME`、`CASP_KNIFE4J_PASSWORD`、`CASP_CHECKIN_SECRET`、`WX_MINI_APPID`、`WX_MINI_SECRET`、`CASP_WX_ENABLED`、`CASP_WX_STUB_ENABLED`（生产必须 false/不设置）。
- 生产清单检查项：真实微信凭据 + 真机联调（TD-21）、COS 凭据替换（边界项）、Redis 密码与内网绑定（TD-16）、knife4j 生产口令、`CASP_CHECKIN_SECRET` 高熵值、禁止 `CASP_WX_STUB_ENABLED=true`、`operation_log` 只追加。
- 启动命令模板（占位符，无真实凭据）与本地默认启动命令。

### 3.4 发布与回滚手册（build §14 口径）

- 发布步骤：① 备份 `mysqldump --login-path=casp ... > target/r9-backup/...`（记录 SHA）；② 确认环境变量清单/生产凭据就绪、`CASP_WX_STUB_ENABLED` 未设置；③ 停旧进程（确认 8101 FREE）；④ 启动新 jar（`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod` 或环境变量）；⑤ 健康检查：`Started MainApplication`、`/v2/api-docs` 67 键、`/api/user/get/login`/关键公开接口、`/wx/mini/*` 按灰度开关预期（40330 或 40100/40331）；⑥ 观测 `operation_log` 只追加、Redis key/TTL；⑦ 异常时按回滚步骤处理。
- 回滚步骤：接口级（<1min）：关闭 `/wx/**` 灰度开关 `CASP_WX_ENABLED=false`（默认）重启，5 端点 40330、Web 正常；应用级（≤5min）：停新 jar → 启动保留的 R8 jar `target/r9-backup/springboot-init-r8.jar` → 验证 Started/api-docs 67/关键接口 → 如需恢复新版本再切回；数据回滚：R9 零 DDL、无物理删除，不需要库结构回滚；如需恢复数据，按备份文件 `casp_db-pre-r9-*.sql` 恢复（仅在明确数据损坏且获批准时执行，演练不实际恢复）。
- 职责/触发条件/验证命令/回滚后检查表。

### 3.5 回滚演练方案（build §15 口径）

- 接口级：记录 `date +%s`，停 R9 jar，以默认 env（`CASP_WX_ENABLED=false`）重启 R9 jar，轮询 `Started` + 请求 5 个 `/wx/mini/*` 全 40330 + `/api/activityCategory/list` code=0，记录结束 `date +%s`，耗时 < 60s；日志 `target/r9-rollback-interface.log`。
- 应用级：记录起止时间，停 R9 jar → 启动 `target/r9-backup/springboot-init-r8.jar`（默认 dev env，不写库）→ 等待 Started → 抓 `/v2/api-docs` 键数 67 → `/api/activityCategory/list` code=0 → 记录耗时 ≤300s → 停 R8 jar → 启动 R9 jar 恢复最终态；日志 `target/r9-rollback-app.log`/`target/r9-app-final.log`。
- 备份有效性校验：`target/r9-backup/casp_db-pre-r9-*.sql` 记录字节数/SHA256/`Dump completed`/9 表 `CREATE TABLE` 数、grep 关键表头；与前序 R8 备份并存不删。
- 演练结论与未执行边界（不做全库恢复以免覆盖当前数据；生产正式回滚按 §14 输入源库备份）。

### 3.6 TD-19/TD-20 评估口径（build §9）

- TD-19（可空 `deleteTime` 唯一键对 NULL 不去重）：对比方案 A 生成列唯一索引（需 DDL + MySQL 8 生成列）、方案 B 增加非空删除标记列（DDL）、方案 C 应用层活动行锁/分布式锁+幂等（现状，单实例有效）、方案 D 删除行复活（UPDATE 复用）；结论：生产当前单实例 + 应用层幂等可接受，长期建议方案 A/B 需 DDL 专项；R9 零 DDL 不改，登记风险接受与触发条件（多实例部署/新写入入口）。
- TD-20（秒级 `deleteTime` 同键重建撞键）：评估毫秒时间戳列/删除行复活/唯一键加后缀/业务禁止同秒重建；现状无学分撤销端点、测试跨秒规避；生产规避：避免同业务键同秒删除重建，长期随 TD-19 一起做 DDL 方案；保持 open。

### 3.7 TD-21 分支执行口径（build §9/§16）

- 分支 A（需用户提供真实 `WX_MINI_APPID`/`WX_MINI_SECRET` + 真机/微信开发者工具）：真实 code2Session/手机号联调，成功后关 TD-21。
- 分支 B（默认）：执行 D-2 防误开 guard 证据、stub 关闭下 `/wx/mini/login` 返回 40331（不进入桩）、关灰度 40330、配置/日志扫描无 stub 开启；输出 SOP；TD-21 保持 open 并列入外部发布阻塞项与签署单“条件通过/未关闭项”。
- 不伪造真实微信成功响应；stub 仅用于 `/wx/mini` 正向冒烟并显式标注启动参数。

---

## 4. 数据、一致性与清理方案

### 4.1 写库清单（零 DDL）

| 表 | R9 操作 | 说明 |
| --- | --- | --- |
| `user` | INSERT/UPDATE（测试 + HTTP 夹具 + 业务注册/改资料/改密/ban） | 仅 `r9`/`R9` 前缀临时账号（含 `r9admin_` 临时管理员、`r9stu_` 学生、`wx_` 占位），保留账号不触碰 |
| `activity_category`/`activity`/`activity_sign_up`/`activity_check_in`/`student_credit_record`/`activity_feedback` | INSERT/UPDATE（冒烟夹具与业务流程） | 仅 R9 夹具行；活动时间窗可用 SQL 调整（R9 自有 id，记录前后值） |
| `notification` | INSERT（业务触发 + `/notification/send` 群发） | 仅 R9 夹具用户接收；清理时按 R9 夹具 user/activity 关联精确 id 逻辑删除；另外全量测试会产生 ~120 条通知副作用（DV-R8-06），跑完全量后按 id>1202 + createTime 条件逻辑删除恢复 426 |
| `operation_log` | 只追加（`@OperationLog` 端点 HTTP/测试调用触发） | 不删不改；R7 92 + R8 20 =112 行完整性校验（如 diff id≤112 无变化）；R9 追加 N 行登记终态；`/wx/**` 0 行 |
| Redis db2 | 会话/token/code/bind 临时 key | 收尾按已知 key 精确 `DEL`（不用 FLUSHDB），`DBSIZE=0` |

### 4.2 对账 SQL 口径

| 编号 | 对账项 | 判据 |
| --- | --- | --- |
| **Q1** | 保留账号与基线 | 活跃 `user`=4 且 id=1/2/4/5 未改密/角色不变/三 openid 列 NULL；`activity`=2、`activity_category`=5、`activity_sign_up`=0、`activity_check_in`=0、`student_credit_record`=0、`activity_feedback`=0（活跃） |
| **Q2** | notification 基线 | alive=426；导出 `id/isRead/readTime` 与 R8 `target/r8-http/T-WX10-notification-current.tsv` 规范化比较 diff 为空；R9 通知残留=0 |
| **Q3** | operation_log 完整性 | 总行数=112+N；id 1–112 的 `id/module/operationType/status/userId/createTime` 与开工快照一致（或校验和一致）；`/wx/%` 行=0；R9 新增行按 id>112 列出并登记 N |
| **Q4** | R9 夹具残留 | 按表扫描 `r9`/`R9` 前缀或记录 id 清单活跃行=0（`user`、`category`、`activity`、`signup`、`checkin`、`credit`、`feedback`、`notification`）；物理行保留并记录新增物理行数 |
| **Q5** | 名额与唯一性 | 现有/新建 R9 活动 `currentParticipants` 与有效报名 `COUNT(status IN (0,1,3))` 差额 Empty（fixture 活动清理前对账；清理后活跃 activity=2 亦对账）；`miniOpenId/unionId/userAccount` 重复组 Empty；`activity_sign_up` 重复有效组 Empty（如适用） |
| **Q6** | Redis / 环境 / 凭据 | Redis db2 `DBSIZE=0`；8101 FREE；MySQL/Redis 存活；`target/r9-http/` 原始含 token/cookie/口令文件已删并复扫 0；工作区无新增剩余临时凭据 |
| **Q7** | DDL/冻结/备份保护 | 9 表结构与索引与基线与 R8 一致（`SHOW CREATE TABLE`/`SHOW INDEX` 比对）；`sql/create_table.sql` 未改（mtime/SHA）；冻结文件 mtime/SHA 不变；`.r9-preserve` 恢复后历史备份文件大小/SHA 与 start 一致；无 `.r9-preserve` 残留 |

### 4.3 清理方案与执行序

1. 备份先完成（D-0）；记录基线快照（Q1–Q3 的前值、`user`/`activity`/`notification`/`operation_log` 活跃或总行数、Redis keys、文件 SHA、表结构）。
2. 全量测试后：清理测试生成的 notification 副作用（`deleteTime IS NULL AND id>1202 AND createTime>='<R9 start>'`，先 SELECT 计数），恢复 426；登记 operation_log 新增行数（不删）。
3. HTTP 冒烟后：按 R9 夹具 id 清单（`target/r9-http/T-DL15-fixture-ids.txt`）逐表逻辑删除，顺序：notification（R9 用户/活动关联）→ activity_feedback → student_credit_record → activity_check_in → activity_sign_up → activity → activity_category → user（含 `r9admin_`/`r9stu_`/`wx_` 占位）；每条 UPDATE 带主键集 + 前缀/业务条件 + `deleteTime IS NULL`，记录 affected；清理后 Q4 残留=0；不物理删除；R8/历史物理行不改。
4. Redis：按记录的 token/userId/code/bind key 逐 key `DEL`（`SCAN 0 MATCH '*' COUNT 1000` 去 CRLF 枚举核验，DV-R8-05 沿用），最终 `DBSIZE=0`。
5. 停自建 jar，确认 8101 FREE；MySQL/Redis 存活；清理 token/cookie/口令临时文件并复扫。
6. 校验 Q1–Q7 全 PASS；对任何偏差登记 DV-R9-NN 并在根 plan §2.3/§9 记录。

---

## 5. 测试与 HTTP 取证计划

### 5.1 自动化测试与构建

- 无新增测试类（D-6/D-7）；全量 `mvn test` 预期 **77 Tests run, 0 Failures, 0 Errors, 1 Skipped**（`CosManagerTest` 既有 skip）；日志 `target/r9-full-test.log`。
- 构建顺序（D-0/D-7）：备份 → 生成 `.r9-preserve`（含 R8 jar、历史 backup/evidence）→ `./mvnw.cmd clean package -DskipTests`（`target/r9-package.log`，记录 jar 字节/时间）→ `./mvnw.cmd test`（全量）→ 恢复 `.r9-preserve` 到 `target/` 并校验 SHA/文件数 → 冷启动 R9 jar。
- 若 D-1/D-2 改动导致测试或启动失败，按 DV-R9 记录并修复/重跑；不静默改口径。

### 5.2 HTTP 取证矩阵（`target/r9-http/`，T-DL00～T-DL15）

| 编号 | 场景 | 步骤与关键断言 | 证据 |
| --- | --- | --- | --- |
| **T-DL00** | 备份、证据保护、clean 构建、冷启动与 api-docs | 首步 mysqldump 到 `target/r9-backup/casp_db-pre-r9-<HH-mm-ss>.sql`（字节/SHA/表头/Dump completed）；复制历史 backup/evidence/R8 jar 到 `.r9-preserve` 并记 SHA；执行 `mvn clean package -DskipTests`；恢复 `.r9-preserve` 并复核 SHA/文件数；启动 R9 jar（dev 默认 + 另起参数化场景记录），确认 Started、无 Unknown column/Bean 冲突；抓 `/v2/api-docs` 存 `api-docs-r9.json` 确认 67 键（业务 65）；记录 Redis db2 0、env UNSET 快照 | `T-DL00-backup.txt`、`T-DL00-preserve-sha.txt`、`T-DL00-api-docs-keydiff.txt`、`api-docs-r9.json`、`r9-package.log`、`r9-app.log` |
| **T-DL01** | 用户域 14 接口冒烟 | 临时 `r9admin_*` 管理员（SQL 插入 BCrypt）+ `r9stu_*` 学生夹具；`/user/register`、`/user/login`（返回 loginToken）、`/user/get/login`（token+cookie）、`/user/get`、`/user/get/vo`、`/user/list/page`、`/user/list/page/vo`、`/user/add`、`/user/update`、`/user/update/my`、`/user/reset/password`（夹具）、`/user/ban`（夹具，测 ban=true/false）、`/user/delete`（删除 r9 夹具）逐条正向；匿名 40100、非 admin 40101/40310、参数 40000 负控 | `T-DL01-user-*.json`、`T-DL01-summary.txt` |
| **T-DL02** | 分类 5 + 活动 11 接口冒烟 | `/activityCategory/list`、`list/page`、`add`、`update`、`delete`（r9 分类；被引用删除 40321 负控）；创建多个 r9 活动覆盖 `/activity/add`、`edit`、`audit`（admin 通过/驳回）、`cancel`、`delete`、`get/vo`、`list/page/vo`（公开仅 status=1）、`my/list/page/vo`、`admin/list/page`、`recount`、`statistics`；越权 40310/40101、状态非法/参数 40000 | `T-DL02-category-activity-*.json`、`T-DL02-summary.txt` |
| **T-DL03** | 报名 6 接口冒烟 + xlsx | 对已通过活动 `/activitySignUp/add`（普通报名 + needAudit 报名）、`my/list/page/vo`、`list/page/vo`（发起人/admin；越权 40310）、`audit`（驳回/通过）、`cancel`、`export`（HTTP 200 + xlsx `PK` 魔数 + 10 列/中文文件名）；重复报名 40314、名额满 40313 负控 | `T-DL03-signup-*.json`、`T-DL03-export.xlsx`、`T-DL03-summary.txt` |
| **T-DL04** | 签到 5 接口冒烟 + HMAC | 夹具活动时间窗调整至签到/已结束窗口；`GET /activityCheckIn/code`（发起人/admin）、`POST /do`（有效码成功）、`/manual`（手工补签含 reason）、`/invalid`（作废含 reason）、`POST /list/page/vo`；错码/过期 40317、未报名 40315、重复 40316、越权 40310、非签到时间 40311；用 openssl 独立复算时间片 HMAC 前 6 位与 `/code` 一致；Job 状态流转证据由全量测试 + 记录 | `T-DL04-checkin-*.json`、`T-DL04-hmac.txt`、`T-DL04-summary.txt` |
| **T-DL05** | 学分 5 接口冒烟 | `/studentCredit/grant`（已签到者发放；重复发放 `{total:N,success:0,skip:N}`）、`my/list/page/vo`、`my/summary`（三类型固定顺序补零）、`list/page/vo`（admin）、`export`（xlsx 7 列）；越权 40101/40310、参数 40000 | `T-DL05-credit-*.json`、`T-DL05-export.xlsx`、`T-DL05-summary.txt` |
| **T-DL06** | 评价 4 接口冒烟 | 活动结束夹具 `/activityFeedback/add`（重复提交覆写同一 id）、`my/list/page/vo`、`list/page/vo`（匿名公开 avg/total/分布）、`delete`（本人/admin/越权 40310/重复 40400）；未结束 40318、无资格 40315 | `T-DL06-feedback-*.json`、`T-DL06-summary.txt` |
| **T-DL07** | 通知 6 接口冒烟 | `/notification/list/page/vo`、`unread/count`、`read`、`read/all`、`delete`（本人）、`send`（admin 群发给 R9 夹具；非 admin 40101）；未读数增减/幂等/越权 40310/40400；通知写入与基线 426 保护 | `T-DL07-notification-*.json`、`T-DL07-summary.txt` |
| **T-DL08** | 审计/看板 3 接口冒烟 | `POST /operationLog/list/page`（admin；匿名 40100/学生 40101；筛选/分页/非法参数 40000）；`GET /dashboard/overview`、`GET /dashboard/activity/trend?days=`（7/1/30/非法 40000）与独立标量/分组 SQL 对照；记录 R9 审计新增 N 行与 `/wx/**` 0 行 | `T-DL08-*.json`、`T-DL08-dashboard-sql.txt`、`T-DL08-oplog-delta.txt` |
| **T-DL09** | 小程序 5 接口冒烟（stub）+ 开关/桩关闭 | 以 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true` 启动：`/wx/mini/login`（首建/复登）、`/session`、`/phone`（脱敏）、`/bind`（R9 绑定目标学生，占位归并）、`/logout`（三 key 删除、旧 token 40100）、重复绑定 40336、错密/限流 40337；另以默认 jar/仅 `CASP_WX_ENABLED=true`（stub 未开）验证：关闭时 5 端点 40330、stub 关闭时伪造 code 登录返回 40331（D-2 分支 B）；响应/日志无 sessionKey/明文手机号 | `T-DL09-wx-*.json`、`T-DL09-switch-stub-off.txt`、`T-DL09-redis.txt` |
| **T-DL10** | 文件上传 1 接口 + 边界 | `POST /file/upload`：未登录 40100、非法 biz 40000、合法 multipart（无 COS 凭据预期 50001 上传失败，记录响应为外部 COS 占位边界）；若环境提供可用 COS 凭据，补充正向上传成功证据并更新状态 | `T-DL10-file-*.json`、`T-DL10-summary.txt` |
| **T-DL11** | 65 端点覆盖矩阵汇总 | 将 T-DL01–10 逐端点结果汇总：`total=65 / hit=65 / pass=65 / boundary=1（file/upload 正向 COS）/ fail=0`（按实际填表），列出 api-docs 67 键与 65 业务键一一映射；PASS/失败逐条可追溯 | `T-DL11-endpoint-matrix.txt`、`T-DL11-endpoint-matrix.csv` |
| **T-DL12** | 并发/幂等/状态机 HTTP 补证 | 50 线程抢 10 名额恰 10 成功/40×40313（R9 夹具活动，清理后对账）；重复 grant 全部 skip；评价重复同 id 覆写；同 code 重放 40331、同 openid 20 并发单活跃行；logout 三 key 清零；状态流转 Job 由全量测试 + 夹具时间窗触发记录；全部结果摘要落盘 | `T-DL12-concurrency-summary.txt`、`T-DL12-*.json` |
| **T-DL13** | 回滚演练（D-5） | 接口级：停 R9 jar → 默认关闭重启 → 5 `/wx/mini/*` 全 40330 + Web 正常；应用级：停 R9 jar → 启动 `springboot-init-r8.jar` → Started + api-docs 67 + 关键接口正常 → 恢复 R9 jar；记录时间戳/耗时需分别 <60s、≤300s；备份文件有效性核验 | `T-DL13-rollback-interface.txt`、`T-DL13-rollback-app.txt`、`r9-rollback-*.log` |
| **T-DL14** | 配置安全与 TD 验证 | 扫描三份 yml 无明文口令（仅允许 dev fallback 变量占位/`xxx` 占位）、`git diff` 仅授权 5 文件；prod profile + stub=true 启动失败；prod profile + enabled=true 且 appid/secret 空启动失败；prod 缺 `CASP_CHECKIN_SECRET` 启动失败；dev 默认与 `mvn test` 正常；TD-21 分支 B 证据；输出 TD-10/19/20/11/12/16/17/21 状态表 | `T-DL14-config-security.txt`、`T-DL14-prod-guard-*.log`、`T-DL14-td-status.txt` |
| **T-DL15** | 对账 Q1–Q7、清理、合规、停机与凭据 | 执行 Q1–Q7 全部 SQL/Redis/文件检查；按 §4.3 清理 R9 夹具（先 SELECT 计数→UPDATE affected→残留 0）；清 notification 测试副作用恢复 426；Redis 精确 DEL 至 0；停 jar 确认 8101 FREE、MySQL/Redis 存活；删除 token/cookie/登录响应/含口令请求体临时文件并复扫 token 字面值/测试口令 0；冻结/变更文件 mtime/SHA 与表结构校验；`git status --short` 记录 | `T-DL15-Q.txt`、`T-DL15-cleanup.txt`、`T-DL15-credential-scan.txt`、`T-DL15-compliance.txt`、`T-DL15-env.txt`、`T-DL15-frozen-sha.txt`、`T-DL15-fixture-summary.txt` |

- HTTP 工具：Git Bash 下用 `curl.exe`；JSON body 用文件 `--data-binary "@..."`；token/password 只在 shell 变量/临时文件流转，不写入 build 文档；收尾 DeleteFile 清理临时敏感文件并复扫。
- 启动环境：默认 dev 与参数化场景分别记录 PID/日志；stub 仅 T-DL09 使用并记录启动参数；生产 default 验证 `stub-enabled=false`/`enabled=false`；不停止 MySQL/Redis。

### 5.3 独立验算

- 接口数：Python 读取 `api-docs-r9.json` 键集，与 R8 `T-WX00-api-docs-after.json` 比对 `new=[]`、`gone=[]`、业务键 65；矩阵文件 65 行与清单一致。
- 看板/汇总：独立 SQL 标量/`GROUP BY`（`deleteTime IS NULL`、相关标量子查询/无 JOIN 扇出）对照 T-DL08 响应。
- 签到码：`openssl dgst -sha256 -hmac "<casp-dev-secret>"` 复算时间片前 6 位（与代码独立；不打印生产密钥）。
- 数据：Q1–Q7 mysql/redis-cli 独立查询；notification 逐行 diff；operation_log 前 112 行快照 diff；备份 SHA256；`mvn clean` 前后 `.r9-preserve` 与恢复文件 SHA 比对。
- 回滚耗时：`date +%s` 前后毫秒/秒记录，不靠估算。

---

## 6. 风险、回滚与偏差管理

| 风险 | 影响 | 应对 / 预案 |
| --- | --- | --- |
| `mvn clean` 删除 `target/` 内历史备份/证据/旧 jar | 丢失 R5–R8 备份与证据，回滚无旧版本 | D-0/D-5：clean 前复制到 `.r9-preserve`（target 外）并 SHA 校验；clean 后恢复并复核；尚未执行前不动 clean |
| 备份在测试/HTTP 写库之后 | 回滚基线污染（DV-R8-03） | D-0：第一步备份；备份文件生成后才能跑任何会写库的命令（配置编译不写库但统一后置更稳妥） |
| 全量测试通知副作用（~120 条）+ HTTP 冒烟新增通知/审计 | 基线 426 被破坏 / operation_log 被误删 | D-0/D-4：测试后按 id>1202 + createTime 逻辑清理恢复 426；HTTP 通知按 R9 用户/活动精确逻辑清理；operation_log 只追加不删，登记 112+N |
| 临时管理员夹具创建/清理触碰保留账号 | 保留账号被改密/删除 | D-0/D-4：保留账号 id=1/2/4/5 不用于写操作；SQL 插入 `r9admin_*`（BCrypt 已知测试口令）仅用于管理端冒烟；清理只按 R9 id/前缀，Q1 校验保留账号不变 |
| 配置环境变量化导致 prod 启动失败 | 生产无法启动 / 无法验证 | D-1：dev 保留本地默认；prod 无默认仅强制环境变量；构建期分别验证"配齐可启动"与"缺变量 fail-fast"；不实际连接生产库；文档清单明确变量 |
| `CheckInCodeManager` 空值 guard 影响既有测试 | 全量测试失败 | dev 未配置 `casp.checkin.secret` 时 `@Value` 默认值仍生效；tests 使用 dev profile；若失败按 DV 记录并调整（不删 guard） |
| `WxMiniConfig` prod guard 影响 dev 启动 | 启动回归 | 仅 prod profile + stub/enabled 条件触发；dev/test profile 不触发；启动验证含 dev 默认与 prod 场景 |
| 真实微信/COS 外部依赖造成 G10 盲区 | 不能无条件宣告全绿 | D-2 分支 B 如实登记 TD-21 open 为外部阻塞；D-4 将 `/file/upload` 正向列外部 COS 占位边界；签署单明确“条件通过/未关闭外部项”，不伪造成功 |
| TD-19/TD-20 遗留 | 多实例/同秒重建风险 | D-6：输出评估、保持 open、列入已接受风险；生产规避说明；零 DDL |
| 回滚演练中旧 jar 启动占用 8101/残留进程 | 环境不一致 | 每次启动记录 PID/command id，StopCommand 停止并 `netstat` 确认 8101 FREE；最终恢复 R9 或停进程（收尾按规程停自建 jar，8101 FREE） |
| 凭据/临时文件残留（token、cookie、测试口令、日志） | 凭据泄露 | 临时文件放在 `target/r9-http/` 并在 T-DL15 清理；`DeleteFile` 删除并复扫 token 字面值/口令 0；build 只写脱敏摘要与占位符 |

- **回滚**：R9 仅改 5 文件（3 yml + 2 Java）与逻辑删除 R9 夹具；代码级回滚恢复 5 文件旧内容并重启 R8 jar（已保留 `target/r9-backup/springboot-init-r8.jar`）；数据级回滚按 `casp_db-pre-r9-*.sql`；Redis 清理 R9 临时 key；备份/历史数据始终保留。
- **偏差通道**：实现期任何 D-0～D-7 口径变化记 **DV-R9-NN**（现象/证据 → 根因 → 文件与行为 → 回归与未重放边界），登记 build §9 与根 plan §2.3/§9；task 对应行追加「【受控偏离 · 以 DV-R9-NN 为准】…」，不涂改原条目；不新增未批准依赖/接口/错误码/DDL。

---

## 7. 验收命令与证据清单

### 7.1 关键命令（Git Bash，新 Shell 先 export）

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
# 1) 备份（第一动作）
"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe" --login-path=casp \
  --single-transaction --routines --triggers --events --no-tablespaces --hex-blob \
  --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db \
  > target/r9-backup/casp_db-pre-r9-<HH-mm-ss>.sql
# 2) 保护 target 历史证据/旧 jar -> .r9-preserve
# 3) clean 构建 / 全量测试（仅 R9 授权，先保护后执行）
./mvnw.cmd clean package -DskipTests   # target/r9-package.log
./mvnw.cmd test                         # target/r9-full-test.log
# 4) 恢复 .r9-preserve -> target 并校验 SHA
# 5) 启动 jar / HTTP 取证 / 回滚演练（记录 PID/日志/PID）
"/c/Users/joel/.jdks/corretto-1.8.0_514/bin/java.exe" -jar target/springboot-init-0.0.1-SNAPSHOT.jar
# 6) Q1–Q7 / 清理 / 合规 / 停 jar
```

- MySQL 客户端：`"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe" --login-path=casp --default-character-set=utf8mb4 casp_db -t -e "..."`（`--login-path` 必须为首参）；Redis CLI：`"/c/Users/joel/redis/bin/redis-cli.exe" -p 6379 -n 2 ...`（`--scan` 为空时用 `SCAN 0 MATCH '*' COUNT 1000` 去 CRLF，DV-R8-05）；HTTP 用 `curl.exe`。
- 预期：`mvn test` → `Tests run: 77, Failures: 0, Errors: 0, Skipped: 1`；api-docs 67 键/业务 65；Q1–Q7 PASS；残留 0；回滚耗时阈值见 G10-5。

### 7.2 证据产物清单（`target/r9-http/` 与日志）

- 日志：`target/r9-backup/casp_db-pre-r9-*.sql`、`target/r9-full-test.log`、`target/r9-package.log`、`target/r9-app*.log`、`target/r9-rollback-*.log`、`target/r9-compile.log`（如需）。
- 证据文件：`T-DL00`～`T-DL15` 全套（见 §5.2 表）；原始 api-docs `api-docs-r9.json`；端点矩阵 `T-DL11-endpoint-matrix.txt/csv`；脱敏后的响应摘要/API/SQL/Redis/耗时记录；原始含 token/cookie/口令临时文件按 T-DL15 删除并复扫 0。
- 交付文档：同前缀 `-task.md`（批准后）、`-build.md`（含 §12–§16 交付专章）。

---

## 8. 对下一阶段 / 上线交接备忘（plan 预判，build 定稿）

- 本阶段完成后无 R10 代码阶段；下一步为上线执行（按 build §14 发布手册，需用户提供/确认生产凭据、COS、微信真实 appid/secret 与真机联调，关闭 TD-21）。
- 保留现状：65 业务接口/67 api-docs 不变；全量 77 测试（76+1skip）；活跃 user=4（id=1/2/4/5 未动）；notification 426（与 R8 基线 diff 空）；`operation_log` 只追加（终态 112+N，登记）；Redis db2 0；8101 FREE；MySQL/Redis 存活；R9 逻辑删除物理行保留不复用（TD-20）；备份 `target/r9-backup/casp_db-pre-r9-*.sql` 与 R8 jar 留存。
- 技术债终态（预期）：TD-11/12/16/17 关闭（D-1）；TD-21 按 D-2 分支（默认 open 外部阻塞 + 防误开 guard 已落地）；TD-10 已决策保留；TD-19/20 评估保持 open/已接受风险；TD-05 待产品决策。
- 交接关键点：接口清单与调用示例见 build §12；环境变量/生产配置见 §13；发布/回滚手册见 §14；回滚演练实测见 §15；DoD 自检与签署单见 §16。
