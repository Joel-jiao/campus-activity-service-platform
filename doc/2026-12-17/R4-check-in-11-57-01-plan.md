# R4 签到与门禁 G5 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R4**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) §4 R4（L246-L254）、§8（L383-L396）；权威细则 [plan-backend.md](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md) M5（L647-L657）+ §5.2.5（L487-L495）+ HMAC 选型（L574）+ 5 分钟扫描粒度（L576）；执行手册 [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) §5.1/§5.7/§5.14） |
| 主题前缀 | `R4-check-in-11-57-01`（本轮三件套共用此前缀，后续 task/build 不再更换时间戳） |
| 落盘目录 | [doc/2026-12-17/](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/)（日期目录用连字符；`doc/2026_12_16/` 为历史归档，不再新增） |
| 编写时间 | 2026-12-17 11-57-01（Git Bash `date "+%H-%M-%S"`，环境实测时点 11:39–11:57） |
| 入口条件 | R3 已达成 G4 并完成 build 回写（根 plan 表头 **v2.3.1**，业务接口 **37** 个，全量测试 **15 方法（14 执行 + 1 skipped）**）；A9 全量备份/TD-13 已于 2026-12-17 11:23 闭环（仓库外备份 + 临时库恢复演练 MATCH）；R3 build §9 八条交接有效 |
| 出口门禁 | **G5（B9：不过不进 R5）**：有效码签到通过、过期/篡改码 **40317**、未报名/状态不符 **40315**、重复签到 **40316**；发起人/管理员补签、作废、名单、签到码接口与越权矩阵全部实测；`SignUpAbsentJob` 把 `endTime+30min` 后无有效签到的 `status=1` 报名幂等置 **4**；签到/报名/名额三表对账一致 |
| 本轮交付 | **仅本 plan 文档**。按项目规程 plan→task→build 顺序，plan 经评审批准后才编写同前缀 `-task.md` 并进入编码；本轮不改任何代码、不回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)（回写是 R4 build 完成后的强制动作，版本 v2.3.1→v2.4） |
| 上游交接 | [R3-sign-up-10-21-33-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R3-sign-up-10-21-33-build.md) §9（报名状态 3/4 归 R4、爽约 Job 口径、HMAC 密钥配置化、可复用账号）；[R3-sign-up-10-21-33-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R3-sign-up-10-21-33-plan.md) §9 交接备忘 |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权；如有异议请在审批时直接指出）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试数据隔离 | TD-13 已闭环：备份 `C:\Users\joel\casp-backup\casp_db_20261217_112333.sql`（89,959 B，SHA256 `f64cb3c7…305642`）且恢复演练通过；R4 将新增签到 INSERT/复用 UPDATE、报名 `1↔3` 流转与爽约 Job 批量 `1→4` | **全程零 DDL、不执行 [create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql)（含 9 条 `DROP TABLE`，RK-01）、零物理 DELETE/TRUNCATE**；测试数据统一 `R4`/`r4` 前缀 + 毫秒时间戳，清理走 MP 逻辑删除（`remove` → `SET deleteTime=now()`）或等价手工 `UPDATE ... SET deleteTime=NOW()`；不改动种子活动 id=1/2，账号 id=4/5 仅作为测试行为主体复用（沿用 R3 做法，其产生的 R4 活动/签到按前缀清理） |
| **D-1** | 迟到容忍窗口时长 | M5（[plan-backend.md L651](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L651)）仅写"`checkInTime` 超过开始时间一定窗口后 status=2"，**窗口分钟数文档未定义**；注意它与 HMAC 码的 ±1 时间片（60s）是两个完全不同的窗口 | 新增常量 `ActivityConstant.CHECK_IN_LATE_TOLERANCE_MINUTES = 15`：`now > activity.startTime + 15min` → `check_in.status=2`（迟到），否则 `1`（正常）；`startTime` 为 NULL 时无法计算，按正常 `1` 落库并在 build 记录。该值为教学演示场景的合理默认，审批可直接改为其他分钟数 |
| **D-2** | HMAC 密钥配置化方式与 yml 改动边界 | B4 要求无状态时间片 HMAC、不引 Redis；M5 要求"配置化密钥"；根 plan §8 指示"守 TD-11/12 现状，R4 可先沿用 yml 占位并登记，不擅自改 yml 结构"；R2 已有零 yml 改动先例（[ActivityStatusJob.java L42](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/ActivityStatusJob.java#L42) 的 `@Scheduled(cron="${casp.activity.status-job-cron:0 * * * * *}")`） | **沿用 R2 代码默认占位范式，R4 三份 `application*.yml` 与 `pom.xml` 零 diff**：`CheckInCodeManager` 构造注入 `@Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}")`；Spring Boot 宽松绑定使环境变量 **`CASP_CHECKIN_SECRET`** 可直接覆盖（无需 yml 条目）。片长 60s/容忍 1 片/码长 6 按 B4 固化为 `ActivityConstant` 常量，不做配置项。登记 **TD-17**：开发默认密钥仅限本地，生产密钥注入与 TD-11/TD-12 的环境变量化合并到 R9 处理 |
| **D-3** | HMAC 拼串格式、码字符集与 `expireTime` 语义 | 权威公式（[plan-backend.md L574](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L574)）为 `HMAC-SHA256(secret, activityId + timeSlot)` 取前 6 位；"activityId + timeSlot"未写分隔符，"前 6 位"未写明 hex 还是十进制；`CheckInCodeVO(code, expireTime)` 的过期语义未定义 | ① `timeSlot = floor(epochSecond / 60)`（UTC 绝对时间片，与服务器时区无关）；② 待签名串**严格按公式无分隔符拼接**：`String.valueOf(activityId) + timeSlot`（例：activityId=1、slot=29340123 → 原文 `129340123`），不自行加 `:`；③ HMAC-SHA256 输出**小写 hex**，取前 **6 个字符**（字符集 `[0-9a-f]`），校验时将用户输入 `trim().toLowerCase()` 后用 `MessageDigest.isEqual` 常量时间比较；④ 校验窗口为当前片 **±1**（共 3 片）；⑤ `expireTime` 返回**该码服务端硬失效边界** = `(当前 slot + 1(容忍片数) + 1) × 60s` 的 Date（当前片 N 生成的码在 slot N+2 起点不再被接受），供前端二维码倒计时；前端若按 60s 自行刷新出码也完全兼容。build 用 openssl 独立验算（§7.4 第 7 项），单测固定回归向量 |
| **D-4** | `/manual` 请求中 `type` 字段语义；是否允许爽约后补签 | 契约（[L493](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L493)）入参带 `type`，说明却固定为"补签：`status=3`、`checkInType=4`、报名 1→3"；归档合并稿 [L209](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/校园活动平台后端开发计划.md#L209) 写的是"手动/补签"；契约无 `4(爽约)→3` 纠正端点 | **严格按权威细则与根 plan §4 R4 范围（仅补签）**：`type` 可空（缺省 `4`）；非空时必须是合法 `CheckInTypeEnum` 且本端点**仅接受 `4-补签`**，传 `1/2/3` 或非法值 → 40000；落库固定 `checkInType=4`、`check_in.status=3`。前置报名必须 `status=1`：`status=3` → **40316**，`0/2/4/5` 或无报名 → **40315**。**本轮不做爽约 `4→3` 的管理员纠正**（契约无此状态流；如审批要求，作为 R4 契约增补项，需同步回写 plan-backend/根 plan）。备选 B：允许 `type=2` 走现场手动签到（落 `type=2/status=1`），依据归档稿"手动/补签"，但属于超契约扩展，**默认不做**，请审批时明确是否需要 |
| **D-5** | 作废后重新签到的唯一键复用（关键陷阱） | 表上存在唯一键 `uk_activity_user(activityId,userId,deleteTime)`（已 `SHOW INDEX` 实测 Non_unique=0）；`/invalid` 只把 checkin 行置 `status=4`，**不写 deleteTime，行仍占用唯一键**；学生随后重新扫码若直接 INSERT 必撞键 | 与 R3 报名复用同范式：`/do` 先按 `(activityId,userId)` 查未删 checkin 行——存在且 `status∈{1,2,3}` → 40316；存在但 `status=4`（已作废）→ **按 id 条件 UPDATE 复用同一行**（`WHERE id=? AND status=4`，重置 checkInTime/type/code/location/ip/status/快照/signUpId），不新增行；不存在 → INSERT 并 catch `DuplicateKeyException` 转 40316。`/invalid` 自身用 `WHERE id=? AND status IN (1,2,3)` 条件更新，0 行 → 40315 |
| **D-6** | 爽约 Job 扫描口径、cron 与竞争防护 | M5（[L654](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L654)）：`endTime+30min` 后 `sign_up.status=1` 且无有效签到 → 4；选型表 [L576](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L576) 要求**按 5 分钟粒度**扫描；根 plan §8 指定范式对齐 `ActivityStatusJob`；"有效签到"与作废行的关系需定义 | ① 新增 `job/SignUpAbsentJob`，cron = **`0 */5 * * * *`**（Spring 6 段：秒 分 时 日 月 周，每 5 分钟第 0 秒；配置键 `casp.checkin.absent-job-cron` 带代码默认值，零 yml，同 D-2 范式）；② 候选条件：`s.deleteTime IS NULL AND s.status=1` + `EXISTS(activity a 未删且 a.endTime <= NOW()-30min)`（30 取既有 `ActivityConstant.ABSENT_DELAY_MINUTES`，Java 侧算好 `beforeTime` 传参，避免 `INTERVAL ?` 驱动兼容问题）+ `NOT EXISTS(有效签到 c：c.deleteTime IS NULL AND c.status IN (1,2,3))`；**`status=4` 的作废签到不算有效签到**（作废即未签到）；③ 每批 `LIMIT 200`、先查 id 再逐 id 调 Service 条件更新、单条 try-catch 隔离、Job 方法不加 `@Transactional`；④ 标记 SQL 的 WHERE 内置同一个 `NOT EXISTS` 有效签到子查询（`UPDATE ... WHERE id=? AND status=1 AND NOT EXISTS(...)`），防止"扫描后、标记前"学生恰好签到的竞争；⑤ 爽约 `4` 沿用 R3 已落地的报名复用状态集 `{2,4,5}`（爽约后允许重新报名，复用同一报名行），**该产品口径本轮复核但不改代码**（根 plan §8 第 3 条要求记录）；重报后 `4→1`，若此前有 `status=4` 的作废 checkin 行，再签到按 D-5 复用 |
| **D-7** | 签到名单分页上限、筛选与排序白名单 | 契约仅给 `CheckInQueryRequest` 名称未列字段；RK-10 与 R3 D-8 要求对外分页 ≤20 | `CheckInQueryRequest extends PageRequest`：`activityId` **必填**（缺失/≤0 → 40000），`status`（合法 `CheckInStatusEnum`）、`checkInType`（合法 `CheckInTypeEnum`）、`keyword`（匹配 `studentNo`/`userName` 的 OR 模糊）均可选；`current≥1`、`1≤pageSize≤20`（**不使用 100 档**，与 R3 报名名单一致）；排序白名单 `{checkInTime,createTime,id,status}`，非法/缺省 → `checkInTime DESC`；活动发起人/管理员行级权限（40310/40100），不提供管理员跨活动签到总表 |
| **D-8** | 本轮明确不做的范围（防蔓延） | M5 仅 5 个接口；R6 才做通知；M5 无签到导出；历史合并稿存在已被裁决废弃的端点 | ① **不做签到成功/补签/作废通知**（M5 未要求；通知查询与业务接入统一归 R6/G7，本轮不复制 `registerAfterCommit`）；② **不做签到名单 Excel 导出**（§5.2.5 无此端点，不自行新增）；③ 不做 `/mark/absent` HTTP 端点（历史合并稿 [L211](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/校园活动平台后端开发计划.md#L211) 与权威 M5 冲突，按裁决顺序以 M5 为准，爽约只走 Job）；④ 不做独立"定位签到 type=3"端点、不校验经纬度格式，`/do` 的 `location` 仅作为普通文本（≤250 字）落库；⑤ 不改 `ActivityServiceImpl` 的统计/活动卡片/`registered` 逻辑（签到态展示非本轮契约）；⑥ 不新增错误码（40315/40316/40317 已存在）、不引依赖、不改包名分层 |
| **D-9** | 自动化测试与 HTTP 取证形态 | plan-backend §9 要求核心 Service JUnit5 + 接口 curl 证据；R3 测试范式为 `@SpringBootTest` + 时间戳夹具 + `@AfterEach` 逻辑清理；R3 的 curl 原始 JSON 放 `target/` 被 `mvn clean` 清掉（DV-R3-09） | 新增 **2 个测试类约 11 个方法**：`manager/CheckInCodeManagerTest`（纯单测，构造器注入固定 secret，约 4 方法）+ `service/ActivityCheckInServiceTest`（Spring 集成，约 7 方法，含直接调用 `SignUpAbsentJob.scanAndMarkAbsent()` 与 Mapper 条件 SQL 验证）；全量预期约 **26 方法（25 执行 + 1 skipped）**，以 surefire 实测为准。HTTP 用例编号 **T-C00～T-C18**（§7.2），原始响应**全文摘录进 build.md**；如需留存 curl 原始 JSON，build 阶段按需建 `doc/2026-12-17/r4-evidence/`（非必须，不提前建空目录）。HMAC 码用 openssl 独立验算（不依赖被测代码自证） |
| **D-10** | 补签/作废的操作人审计缺口 | `activity_check_in` 表**无操作人列**（只有学生本人 `userId` 与 `ipAddress`），`/manual`、`/invalid` 的管理员身份在表内无字段可落；本轮禁止 DDL（B2） | 本轮 `/manual`、`/invalid` 仅把**操作者 IP** 写入/保留到 `ipAddress`（`/invalid` 不改原签到 IP 列，避免覆盖学生签到证据；操作日志归属 R7）；登记 **TD-18**：补签/作废缺少操作人/作废原因结构化审计，由 R7 的 `@OperationLog` 切面（埋点覆盖签到写操作）补齐，R9 前不为此做增量 DDL，除非用户另行批准 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标（M5 签到）

1. **签到域 5 个 HTTP 接口**严格对齐 [plan-backend.md §5.2.5](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L487-L495)：`GET /activityCheckIn/code`、`POST /do`、`POST /manual`、`POST /list/page/vo`、`POST /invalid`；业务接口总数 37 → **42**。
2. **无状态签到码组件** `CheckInCodeManager`（`manager` 包，与 [CosManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/CosManager.java) 同包）：时间片 HMAC-SHA256、60s 片、±1 容忍、密钥配置化（D-2/D-3），不访问数据库（agent §5.1 Manager 约束）、不依赖 Redis（B4）。
3. **学生扫码签到主链路**：报名 `status=1` 前置 → 活动进行中（`status=2` **或** `startTime ≤ now ≤ endTime`，满足其一）→ 码校验 → 重复/复用判定 → 迟到判定 → 写 checkin（type=1、IP、location、码审计、快照、signUpId）+ 报名条件 UPDATE `1→3`，同一 `@Transactional(rollbackFor=Exception.class)`。
4. **管理员补签/作废与名单**：`/manual` 固定补签（type=4/status=3，报名 `1→3`）；`/invalid` 条件置 `status=4` 并把报名 `3→1`；`/list/page/vo` 活动签到名单分页 + 批量装配活动冗余字段与两个中文 statusText。
5. **爽约定时任务** `SignUpAbsentJob`：5 分钟粒度、批量 200、逐行隔离、条件更新幂等（D-6），产生报名状态 **4**；R4 同时负责产生报名状态 **3**（R3 只识别不产生）。
6. **G5 证据包**：自动化测试（Manager 向量 + Service 状态机/Job）、curl 用例与响应、openssl 码验算、SQL 对账与残留检索，全部写入 R4 build 文档并回写根 plan。

### 1.2 G5 出口判据（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G5-1 | 有效当前片码扫码成功：checkin 落 1 行（`checkInType=1`、`status=1` 或超 15min 窗口的 `2`、`checkInCode`=提交码、`ipAddress`/`location`/学号姓名快照/`signUpId` 齐全），报名 `1→3`；同码/新码重复扫码 → **40316** 且不新增行 | `ActivityCheckInServiceTest` + T-C04/T-C05/T-C09 的 HTTP 响应与 SQL 快照 |
| G5-2 | 过期片（如 slot-5）、篡改码、跨 activityId 码均 → **40317**；当前片/前一片/后一片码通过；HMAC 实测值与 openssl 独立计算前 6 位一致 | `CheckInCodeManagerTest` + T-C03/T-C06 的 openssl 输出与 curl 响应 |
| G5-3 | 无报名、报名 `status∈{0,2,4,5}` → **40315**；报名 `status=3` 重复签到 → **40316**；活动非进行中（status≠2 且当前时间不在起止区间）→ **40311**；活动不存在 → 40400；参数缺失 → 40000 | Service 测试 + T-C07/T-C08 |
| G5-4 | `/code`、`/manual`、`/list`、`/invalid` 均仅发起人/管理员可用：他人（登录学生）→ **40310**、匿名 → **40100**；`/manual` 落 `type=4/status=3` 且报名 `1→3`；`/invalid` 后 checkin `status=4`、报名 `3→1`，学生重新扫码**复用同一 checkin 行 id**；重复作废 → 40315 | T-C02/T-C10～T-C13 响应 + 分步骤 SQL（含同 id 复用证据，D-5） |
| G5-5 | 爽约 Job：`endTime+30min` 已过、报名 `status=1` 且无有效签到者被置 **4**；持有有效签到（checkin `status∈{1,2,3}`）者不被标记；仅持有作废签到（`status=4`）者按"无有效签到"标记；重复执行幂等（第二次 affected=0、无异常）；cron 为 6 段且默认 5 分钟 | `ActivityCheckInServiceTest` 爽约方法（直调 Job）+ T-C14 的候选 SQL/前后快照 + 启动日志中的 bean/cron 证据 |
| G5-6 | 5 个新接口在 `/v2/api-docs` 可见，业务 paths **37→42**（Springfox 原始键含 `/api` 前缀及 `/api/`、`/api/setMenu` 两个历史端点，原始键数预期 44，扣 2 后为业务数，沿用 DV-R3-05 口径）；固定四步全绿（clean compile / test / package / jar 启动）；§7.4 对账 SQL 全部 Empty set；§7.5 残留检索合规；测试数据逻辑清理后 R4 未删残留为 0 | surefire 报告、api-docs 键清单、命令输出摘要、对账与残留 SQL 结果 |

### 1.3 明确不在 R4 范围（防范围蔓延）

- 学分发放/成绩单/汇总/导出（**R5/G6**，`/studentCredit/**`；R4 产生的报名 `status=3` 是 R5 唯一发放来源）。
- 签到/补签/作废通知、通知查询与已读（**R6/G7**）；评价（R6）；`@OperationLog` 切面与签到操作审计（R7，TD-18）；小程序签到码页面/扫码（R8）。
- 签到名单导出、`/mark/absent` HTTP 端点、定位签到专用端点、爽约 `4→3` 纠正（D-4/D-8）。
- 不改任何表结构（B2）、不新增错误码、不引入新依赖（B7）、不引入 validation（B5）、不碰 Redis 签到码（B4）、不改包名与分层（B1）。
- 不重构 R1–R3 已验收代码；对 [ActivitySignUpService](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivitySignUpService.java) 与其 Impl、[ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) 的修改严格限定在 §6.2 列明的追加方法/常量。
- 不执行 `git commit`（用户未明确要求；§5.3"一工作包一提交"仅在用户下达提交指令后执行）。
- **本轮（Plan 阶段）不编写 task/build、不改代码、不回写根 plan.md。**

---

## 2. 现状核对结论（2026-12-17 实测，事实与设计分离）

### 2.1 仓库 / 文档 / Git / 进程

- 分支 `feature/p0-baseline`，HEAD `3173ee8`（`docs: 补充 P0-03 Git 基线已完成记录`）；`git status --short | wc -l` = **54** 条 M/??（R1–R3 全部成果未提交，与 R3 build 交付状态一致，非异常）。
- 本次 `git` 命令成功执行；期间系统再次提示 `.git/index.lock` 被回收站清理（R3 亦出现），属外部清理钩子的观察事件，Git 命令本身退出码 0；build 期若遇 index.lock 报错，先确认无 git/java 进程再处理，不盲目删锁。
- R4 目标目录 [doc/2026-12-17/](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/) 已含 R2/R3 各三件套；本文件为该目录第 7 个文件。
- 技术基线：JDK Corretto 1.8.0_514（`C:\Users\joel\.jdks\corretto-1.8.0_514`）、Spring Boot 2.7.2、MyBatis-Plus 3.5.2、MySQL 8.0.46、Redis 5.0.14.1（database 2）、端口 8101、context-path `/api`。
- 11:57 端口实测：**3306 LISTENING（PID 8048，mysqld）、6379 LISTENING（PID 30120，用户既有 Redis，勿杀）、8101 空闲**（R3 jar 已停）。

### 2.2 开发库只读核对（11:53–11:57，`SELECT/SHOW` 实测）

**`activity_check_in` 表结构（`DESCRIBE`，15 列，与 [ActivityCheckIn.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivityCheckIn.java) 逐列同名）**：

```text
id bigint PRI auto_increment
activityId bigint NO MUL
userId bigint NO MUL
signUpId bigint YES MUL
studentNo varchar(32) YES
userName varchar(64) YES
checkInTime datetime NO DEFAULT CURRENT_TIMESTAMP
checkInType tinyint NO DEFAULT 1
checkInCode varchar(128) YES
location varchar(256) YES
ipAddress varchar(64) YES
status tinyint NO DEFAULT 1
createTime datetime NO DEFAULT CURRENT_TIMESTAMP
updateTime datetime NO DEFAULT CURRENT_TIMESTAMP on update CURRENT_TIMESTAMP
deleteTime datetime YES
索引：PRIMARY(id)；uk_activity_user NON_UNIQUE=0 (activityId,userId,deleteTime)
行数：activity_check_in 共 0 行（alive_checkin=0）
```

**其余表现状**：

```text
activity_sign_up：物理 49 行（A9 备份口径），deleteTime IS NULL 的未删报名 = 0
activity（未删 2 个，均为历史时间窗，不可直接用于签到）：
  id=1  2026 春季校园科技讲座  status=3(已结束) needAudit=0 current=0/Max=200
        startTime=2026-03-22 14:00 end=2026-03-22 16:00 organizer=1
  id=2  校园环保志愿服务        status=0(待审核) needAudit=1 current=0/Max=50
        startTime=2026-03-27 09:00 end=2026-03-27 12:00 organizer=1
user（未删 4 个）：
  id=1 admin        超级管理员 admin
  id=2 2023010101   张同学     user
  id=4 r2stu01      R3学生甲   user  studentNo=R3S01  计算机学院 软工2301（口令 r2stu12345）
  id=5 r2stu02      R3学生乙   user  studentNo=R3S02  计算机学院 软工2302（口令 r2stu12345）
```

- **不存在可直接签到的"进行中 + 已报名"夹具**：R4 全部活动/报名由测试或 HTTP 自建（admin 经 `ActivityService.addActivity` 建活动直接 `status=1`；`startTime/endTime` 可传当前时间附近或历史窗，R3 已验证活动时间校验仅要求 start<end）。
- id=4/5 的学号/姓名/学院/班级快照在 R3 T-S00 已补全（本次 SQL 复核非空），可直接作为报名→签到快照源。
- 库内无任何 checkin 行，R4 的唯一键复用、作废重签等均从干净状态开始验证；物理 49 行报名均为 R1–R3 逻辑清理残留，不影响 MP 查询与唯一键（唯一键含 deleteTime）。

### 2.3 可直接复用的资产（不重复造轮子）

| 资产 | 位置 | R4 用法 |
| --- | --- | --- |
| 签到实体 | [ActivityCheckIn.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivityCheckIn.java) | 15 字段与 DDL 对齐，`@TableId(AUTO)`、`@TableLogic(value="null", delval="now()")` 已就位，直接作为 Service 实体 |
| 签到 Mapper | [ActivityCheckInMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityCheckInMapper.java) | 空 `BaseMapper`，直接注入；R4 不为它新增 XML（复杂子查询放在报名 Mapper，D-6） |
| 签到枚举 | [CheckInStatusEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/CheckInStatusEnum.java)（1 正常/2 迟到/3 补签/4 无效）、[CheckInTypeEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/CheckInTypeEnum.java)（1 扫码/2 手动/3 定位/4 补签） | 状态落库、入参合法性校验与 VO `statusText/checkInTypeText`，均含 `getEnumByValue/getValues` |
| 报名状态枚举 | [SignUpStatusEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/SignUpStatusEnum.java) | `SIGNED_UP(1)`、`CHECKED_IN(3)`、`ABSENT(4)` 常量用于条件 UPDATE，禁止魔法数字 |
| 错误码 | [ErrorCode.java L22-L34](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/ErrorCode.java#L22-L34) | **40315 SIGN_UP_INVALID、40316 CHECK_IN_REPEAT、40317 CHECK_IN_CODE 均已存在，R4 不新增错误码**；另用 40000/40100/40310/40311/40400/50001 |
| 常量 | [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) | 复用 `MAX_PAGE_SIZE=20`、`ABSENT_DELAY_MINUTES=30`、`EFFECTIVE_SIGN_UP_STATUSES=[0,1,3]`；追加 D-1/D-2/D-3/D-7 常量 |
| 公共 DTO | [IdRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/IdRequest.java)（`Long id`）、[PageRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/PageRequest.java)（current/pageSize/sortField/sortOrder） | `/invalid` 直接复用 `IdRequest`；`CheckInQueryRequest extends PageRequest` |
| 报名服务 | [ActivitySignUpService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivitySignUpService.java) / [ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) | R4 在接口与实现**追加** 4 个状态/扫描方法（§6.2），签到域单向注入报名服务，避免循环依赖；R3 的 QueryWrapper/分页/排序白名单/VO 批量装配/行级权限范式直接对照 |
| 报名 Mapper | [ActivitySignUpMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivitySignUpMapper.java)（空 BaseMapper）+ 新建 `resources/mapper/ActivitySignUpMapper.xml` | 承载 D-6 两条跨表 SQL（候选 id、带 NOT EXISTS 的爽约 CAS）；MP 默认加载 `classpath*:/mapper/**/*.xml`（既有 [ActivityMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml) 已验证，无需配 mapper-locations） |
| 活动服务 | [ActivityService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityService.java) | `getById/listByIds`（IService）、活动快照字段（`activityTitle/startTime/endTime/location/organizerId`）；R4 不修改它 |
| 用户服务 | [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java) | `getLoginUser(request)`、`isAdmin(User)`、`getById`（补签目标用户存在性） |
| IP 工具 | [NetUtils.getIpAddress](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/utils/NetUtils.java#L20) | 在 Controller 取出客户端 IP 后作为方法参数传入 Service（Service 不依赖 HttpServletRequest，保持可测） |
| Job 范式 | [ActivityStatusJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/ActivityStatusJob.java) | `@Component @Slf4j`、6 段 cron 代码默认值占位、BATCH_LIMIT=200、逐 id try-catch、Job 无 `@Transactional`、外层兜底 catch |
| Controller 范式 | [ActivitySignUpController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java) | `@RestController @RequestMapping("/activitySignUp")`、`@Resource`、`getLoginUser`、`ResultUtils.success`、中文 Javadoc（不引 swagger 注解）；新 Controller 路径 `/activityCheckIn` |
| 拦截器 | [CorsConfig.java L37-L41](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java#L37-L41) | `LoginTokenInterceptor` 拦 `/**`，仅放行 doc/api-docs 等；新路径默认在拦截范围内，未登录由 `getLoginUser` 抛 40100，无需改配置 |
| 测试范式 | [ActivitySignUpServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivitySignUpServiceTest.java)、`ActivitySignUpConcurrencyTest`、[ActivityMapperTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/mapper/ActivityMapperTest.java) | `@SpringBootTest`、admin id=1 建夹具、时间戳账号、`@AfterEach` 按 checkin→signup→activity→user 顺序 MP 逻辑清理；当前基线 15 方法/1 skipped |

### 2.4 静态核对中的契约级注意点

1. **端点方法冲突已裁决**：历史合并稿写 `POST /code`、`POST /mark/absent`（[L207-L211](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/校园活动平台后端开发计划.md#L207-L211)）；权威细则 [§5.2.5](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L487-L495) 与 M5 明确为 **`GET /code` 与 `POST /invalid`**。按根 plan §0.1 裁决顺序（总纲 > plan-backend > 归档稿），R4 只实现权威 5 端点，不实现 `/mark/absent`（D-8）。
2. **签到码歧义**（拼串分隔符/字符集/expireTime）见 D-3；**迟到窗口未定义**见 D-1；**manual 的 type 与爽约纠正歧义**见 D-4；**作废行唯一键陷阱**见 D-5；**爽约粒度与有效签到口径**见 D-6。
3. **名额不受签到影响**：`1 已报名 → 3 已签到` 两端都在 `EFFECTIVE_SIGN_UP_STATUSES=[0,1,3]` 内，`currentParticipants` **不变**；R4 不调用 increase/decrease，不写 activity 计数列（根 plan §5.2 对账 SQL 仍须 Empty set）。
4. **活动进行中口径是"OR"不是"AND"**：即使每分钟的 `ActivityStatusJob` 尚未把 `1→2`，只要 `startTime ≤ now ≤ endTime` 即允许签到；反之 `status=2` 但时间字段异常时也放行（以状态为准）。
5. **自定义 XML 必须手写逻辑删除条件**：MP 的 `@TableLogic` 只作用于 MP 生成的 SQL，手写子查询中的 `activity_check_in`/`activity_sign_up`/`activity` 都要显式写 `deleteTime IS NULL`（agent §5.10）。
6. **`map-underscore-to-camel-case: false`**（[application.yml L62](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L62)）：XML 中列名按库实际驼峰列书写（如 `s.activityId`、`c.checkInTime`），别名用 `AS id` 等保证映射到 `Long`。
7. **`@Transactional` 自调用陷阱**（agent 陷阱 13）：签到/补签/作废的事务方法必须是 Service 接口 public 方法，由 Controller 注入的代理 Bean 调用；Job 调 Service 条件方法同样经代理。

---

## 3. 角色 → 用例 → 数据 → 接口 → 权限 → 验收 覆盖矩阵

### 3.1 学生扫码签到生命周期（登录用户）

| 用例 | 入口 | 读写数据 | 权限/错误码 | 验收 |
| --- | --- | --- | --- | --- |
| 扫有效码签到（正常/迟到） | `POST /activityCheckIn/do` | 查 signup（必须 1）→ 查 activity（进行中）→ HMAC 校验 → 查 checkin 旧行 → INSERT 或复用 UPDATE checkin（type=1）→ signup `1→3` | 登录（40100）；40315/40316/40311/40317；参数 40000 | G5-1/G5-3，T-C04/T-C09 |
| 重复签到 | 同上 | signup=3 直接 40316；或存在 `status∈{1,2,3}` checkin 行 40316；不写库 | 40316 | G5-1，T-C05 |
| 作废后重新签到 | 同上 | 命中 `status=4` 旧 checkin 行 → 同 id UPDATE 复用；signup 经 /invalid 已为 1，再次 `1→3` | 同新签到 | G5-4，T-C13 |
| 码过期/篡改/跨活动 | 同上 | HMAC 三片刻窗口均不匹配 → 40317，不写 checkin、不动 signup | 40317 | G5-2，T-C06 |
| 未报名/报名状态不符 | 同上 | signup 不存在或 `status∈{0,2,4,5}` → 40315（status=3 归 40316） | 40315 | G5-3，T-C07 |

### 3.2 发起人/管理员：出码、补签、名单、作废 + 系统 Job

| 用例 | 入口 | 读写数据 | 权限/错误码 | 验收 |
| --- | --- | --- | --- | --- |
| 获取动态签到码（出二维码） | `GET /activityCheckIn/code?activityId=` | 只读 activity 鉴权；`CheckInCodeManager` 计算 code/expireTime，**不写库** | 发起人/管理员（40310）、匿名 40100、缺参 40000、活动 40400 | G5-4，T-C02/T-C03 |
| 管理员补签 | `POST /manual` | 校验目标用户与 signup=1；checkin INSERT/复用为 `type=4/status=3`（含操作者 IP）；signup `1→3` | 发起人/管理员；type 仅 4（40000）；40315/40316/40310/40400 | G5-4，T-C10 |
| 签到名单分页 | `POST /list/page/vo` | 按 activityId 分页查 checkin；status/checkInType/keyword 筛选；批量装配 activity 冗余与双 text | activityId 必填 40000；发起人/管理员 40310；pageSize≤20 | G5-4，T-C11 |
| 作废签到 | `POST /invalid` | checkin `status∈(1,2,3)→4`（条件 UPDATE）；signup `3→1`（条件 UPDATE）；同事务 | 按 checkin.activityId 做行级权限；40400/40310/40315 | G5-4，T-C12 |
| 爽约扫描（系统） | `SignUpAbsentJob`（无 HTTP） | 每 5 分钟查 ≤200 个候选 signup id；逐条带 NOT EXISTS 条件 `1→4` | 无条件更新天然幂等（RK-07） | G5-5，T-C14 + Service 测试 |

---

## 4. 接口契约（本轮新增 5 个，严格对齐 plan-backend §5.2.5）

统一返回 `BaseResponse<T>`；JSON 时间格式 `yyyy-MM-dd HH:mm:ss`；Long 序列化为 String 的全局配置沿用；Controller 只收参/取登录人/取 IP/调 Service，不写业务分支。

### 4.1 接口总表（前缀 `/activityCheckIn`，完整 URL 含 context-path 为 `/api/activityCheckIn/...`）

| 方法/路径 | 鉴权 | 请求 | 返回 | 关键错误码 |
| --- | --- | --- | --- | --- |
| `GET /code` | 活动发起人/管理员 | query：`activityId` | `BaseResponse<CheckInCodeVO{code,expireTime}>` | 40000/40100/40310/40400 |
| `POST /do` | 登录学生 | `CheckInRequest{activityId, code, location}` | `BaseResponse<Boolean>` | 40000/40100/40311/40315/40316/40317 |
| `POST /manual` | 活动发起人/管理员 | `ManualCheckInRequest{activityId, userId, type}` | `BaseResponse<Boolean>` | 40000/40100/40310/40400/40315/40316 |
| `POST /list/page/vo` | 活动发起人/管理员 | `CheckInQueryRequest`（activityId 必填） | `BaseResponse<Page<CheckInVO>>` | 40000/40100/40310/40400 |
| `POST /invalid` | 活动发起人/管理员 | `IdRequest{id}`（**签到记录 id**，非报名/活动 id） | `BaseResponse<Boolean>` | 40000/40100/40310/40400/40315 |

> 鉴权说明：`/code`、`/manual`、`/list`、`/invalid` 的"发起人/管理员"是**行级权限**：加载 activity 后 `userService.isAdmin(loginUser) || activity.organizerId.equals(loginUser.id)`（Long 用 `.equals`），普通学生访问他人活动得 **40310** 而非 40101；未带登录态由 `getLoginUser` 抛 **40100**。不新增 `@AuthCheck(mustRole="user"/"admin")`（agent §5.12）。`/do` 仅要求登录，操作人强制取 `loginUser.id`，DTO 不设 userId。

### 4.2 逐接口规则

**（1）GET /code —— 生成时间片签到码**

1. `activityId != null && activityId > 0`，否则 40000；登录；查活动（MP 自动带 deleteTime IS NULL），不存在 → 40400。
2. 行级权限：管理员或 `activity.organizerId.equals(loginUser.id)`，否则 40310。
3. **不限制活动状态**（允许发起人在开始前打开二维码准备；能否签到由 `/do` 的进行中校验把关）；不写任何表。
4. 返回 `checkInCodeManager.generate(activityId)`：`code` 为当前片 6 位 hex（D-3），`expireTime` 为硬失效边界 Date。

**（2）POST /do —— 学生扫码签到（核心事务）**

1. 登录；校验 `activityId` 正整数、`code` 非空白且 trim 后长度 ≤ 32、`location` 可空且 trim 后 ≤ 250（列宽 varchar(256)）。
2. **报名前置（先于活动/码校验，对齐契约"报名有效性"优先顺序）**：按 `activityId + loginUser.id` 查未删报名行：
   - 不存在 → **40315**"未查询到有效报名记录"；
   - `status=3`（已签到）→ **40316**"请勿重复签到"；
   - `status != 1`（0 待审/2 取消/4 爽约/5 驳回）→ **40315**（提示文案区分报名状态）。
3. 查活动：不存在 → 40400；进行中判定 `activity.status == 2` **或**（`startTime/endTime` 均非空且 `!now.before(startTime) && !now.after(endTime)`）；不满足 → **40311**"活动未在签到时间内"。
4. 码校验：`checkInCodeManager.verify(activityId, code)` 为 false → **40317**（任何写库之前失败，不留幽灵行）。
5. 查 `(activityId,userId)` 未删 checkin 行（D-5）：
   - 命中且 `status ∈ {1,2,3}` → **40316**（与报名状态双重防护，正常数据下报名已是 3，第 2 步即拦截）；
   - 命中且 `status=4` → 走第 6 步复用 UPDATE；
   - 未命中 → 走第 6 步 INSERT。
6. 组装 checkin 实体：`signUpId=signup.id`；`studentNo/userName` **优先取报名行快照**，为空时回退 `loginUser` 的同名字段；`checkInTime=new Date()`；`checkInType=CheckInTypeEnum.QR_CODE(1)`；`checkInCode=code.trim()`（留存本次校验通过的码作审计，列宽 128 足够）；`location` trim 或 null；`ipAddress` 由 Controller 传入。
   - 迟到判定：`activity.startTime != null && now.getTime() > activity.startTime.getTime() + CHECK_IN_LATE_TOLERANCE_MINUTES*60_000L` → `status=2(LATE)`，否则 `status=1(NORMAL)`。
   - 复用分支：`UpdateWrapper.eq("id", old.id).eq("status",4)` 重置上述全部字段与 `status/checkInTime/updateTime`；affected=0 → 40316（并发作废/重签）。
   - 新增分支：`save(checkIn)`；catch `org.springframework.dao.DuplicateKeyException` → 抛 40316（不允许 50000 外溢）。
7. 调 `activitySignUpService.casMarkCheckedIn(signup.getId())`（`UPDATE ... SET status=3 WHERE id=? AND status=1`）；返回 false/0 行 → 抛 **40315**"报名状态已变更，请刷新后重试"，整个事务回滚（第 6 步的 checkin 写入一并回滚）。
8. `@Transactional(rollbackFor = Exception.class)`；成功返回 `Boolean.TRUE`。**不发通知（D-8）、不动名额。**

**（3）POST /manual —— 发起人/管理员补签**

1. 登录；校验 `activityId`、`userId` 为正整数；`type` 按 D-4 校验（可空=4；非空须为合法枚举且等于 4，否则 40000）。
2. 查活动 40400；行级权限 40310；按 `userId` 查目标用户，不存在 → 40400"被补签用户不存在"。
3. 查 `(activityId,userId)` 报名行：不存在或 `status != 1` → `status=3` 给 40316，其余（含 4 爽约）给 **40315**（D-4，不做爽约纠正）。
4. 查 checkin 旧行并按 D-5 处理：`status∈{1,2,3}` → 40316；`status=4` → 同 id 复用 UPDATE；无 → INSERT。落库固定 `checkInType=4(SUPPLEMENT)`、`status=3(SUPPLEMENT)`、`checkInTime=now`、`signUpId`、快照取自报名行（回退目标用户）、`ipAddress=操作者 IP`；`checkInCode` 留 NULL（补签无动态码）；`location` 留 NULL（不伪造地点）。
5. `casMarkCheckedIn(signup.id)` 必须成功，否则 40315 回滚；`@Transactional`；返回 true。

**（4）POST /list/page/vo —— 签到名单分页**

- 登录；`CheckInQueryRequest` 分页校验（current≥1、1≤pageSize≤20）；`activityId` 必填（40000），加载活动并做发起人/管理员校验（40400/40310）。
- 查询 `ActivityCheckIn`（MP 自动 deleteTime IS NULL）：`eq activityId`；`status` 非空时须为合法 `CheckInStatusEnum`（非法 40000）后 eq；`checkInType` 同理；`keyword` 非空时 `and(w -> w.like("studentNo",kw).or().like("userName",kw))` 分组 OR。
- 排序：`sortField` 先过 `SqlUtils.validSortField` 再命中白名单 `{checkInTime,createTime,id,status}`，否则默认 `checkInTime DESC`；`sortOrder` 仅 `asc`（忽略大小写）为升序，其余降序（沿用 R3）。
- VO 装配：分页记录转 `CheckInVO`，填 `statusText`/`checkInTypeText`（枚举中文）；收集 activityId 一次 `activityService.listByIds` 批量装配 `activityTitle/activityStartTime/activityEndTime/activityLocation`（禁止 N+1）；活动被逻辑删时冗余字段为 null，签到行仍展示。

**（5）POST /invalid —— 作废签到并回退报名**

1. 登录；`IdRequest.id` 正整数（签到记录 id）；按 id 查 checkin，不存在 → 40400。
2. 按 `checkin.activityId` 查活动 40400；行级权限 40310。
3. 条件更新 checkin：`UpdateWrapper.eq("id",id).in("status",1,2,3).set("status",4).set("updateTime",new Date())`；affected=0 → **40315**"签到记录不存在或已作废"（重复作废幂等拦截）。**不写 deleteTime、不物理删除。**
4. 若 `checkin.signUpId != null`：查报名行；当前 `status=3` → 调 `casRevertCheckedIn(signUpId)`（`SET status=1 WHERE id=? AND status=3`），affected=0 属并发异常，抛 50001 回滚；报名行不存在或已非 3 → 不强制回退，记录 info 日志（保持"必要时回退"语义，不阻塞作废）。
5. `@Transactional(rollbackFor = Exception.class)`；返回 true。作废后该学生可经 `/do` 重新签到并复用同一 checkin 行（D-5）。

---

## 5. 数据模型与业务规则

### 5.1 表与唯一键（本轮零 DDL）

- 仅使用既有 `activity_check_in`（15 列）与 `activity_sign_up`（状态列）；不新增列、索引、表、XML 之外的 SQL 对象。
- 唯一键 `uk_activity_user(activityId,userId,deleteTime)` 已实测存在：**作废是 `status=4` 而非逻辑删除，deleteTime 仍为 NULL，行持续占键**，故作废后重签必须 UPDATE 复用（D-5）；这与 R3 报名域"`(activityId,userId,deleteTime)` 唯一键 + 状态复用"是同一类陷阱（RK-05 在签到域的复现）。
- 逻辑删除只用于测试/纠错清理（MP `remove` → `SET deleteTime=now()`）；MP 单表查询自动带 `deleteTime IS NULL`，手写 XML 显式书写（§2.4 第 5 条）。

### 5.2 新增 DTO/VO 字段（最终以 task 清单为准）

| 模型 | 字段（普通私有字段 + Lombok `@Data` + `Serializable`；Query DTO 加 `@EqualsAndHashCode(callSuper=true)`） |
| --- | --- |
| `model/dto/checkin/CheckInRequest` | `Long activityId`（必填）；`String code`（必填，≤32）；`String location`（可选，≤250）。**不得**出现 userId/status/checkInType/ipAddress/快照字段（全部服务端托管） |
| `model/dto/checkin/ManualCheckInRequest` | `Long activityId`（必填）；`Long userId`（必填，被补签学生）；`Integer type`（可空，缺省 4；D-4 仅接受 4） |
| `model/dto/checkin/CheckInQueryRequest extends PageRequest` | `Long activityId`（必填）；`Integer status`；`Integer checkInType`；`String keyword`（学号/姓名模糊）。不设 userId（名单按活动查，管理员跨活动总表不做，D-7） |
| `model/vo/CheckInCodeVO` | `String code`；`Date expireTime`；`serialVersionUID=1L` |
| `model/vo/CheckInVO` | checkin 业务字段（不含 deleteTime）：`id, activityId, userId, signUpId, studentNo, userName, checkInTime, checkInType, checkInCode, location, ipAddress, status, createTime, updateTime`；扩展 `String statusText`、`String checkInTypeText`、`String activityTitle`、`Date activityStartTime`、`Date activityEndTime`、`String activityLocation`；`serialVersionUID=1L`。ipAddress 仅活动发起人/管理员名单可见（本接口本就是行级授权名单），不对外公开 |

> 包目录 `model/dto/checkin/` 为新建子包，与 `dto/signup`、`dto/activity` 并列（B1 分层不变）。

### 5.3 签到/报名状态机（R4 切片）

```text
activity_check_in.status:
  (无行) ──/do 码有效且准时──> 1 正常 ──┐
        └─/do 超 15min 窗口──> 2 迟到 ──┤
                                        ├─ 1/2/3 ──/invalid 条件 UPDATE──> 4 无效
        /manual 补签 ─────────> 3 补签 ─┘                                      │
                                        ▲                                      │
                                        └──── /do 重新签到：命中 status=4 行 ──┘
                                             同 id UPDATE 重置为 1/2（复用，不 INSERT）

activity_sign_up.status（R4 负责产生 3 与 4）:
  1 已报名 ──/do 或 /manual 同事务条件 UPDATE──> 3 已签到
  3 已签到 ──/invalid 同事务条件 UPDATE────────> 1 已报名（允许学生重新签到）
  1 已报名 ──SignUpAbsentJob（endTime+30min 且无有效签到）──> 4 爽约
  4 爽约 ──R3 既有重报复用分支（状态集 {2,4,5}）──> 1（复用同一报名行，不改 R3 代码）
```

- 所有流转均为带期望状态条件的 UPDATE（不用全实体 `updateById` 覆盖状态，Long 比较用 `.equals`）。
- `check_in.status=4`（作废）与 `sign_up.status=4`（爽约）是两个不同语义的 4，不可混淆。

### 5.4 `/do` 固定写入顺序（不可调整）

```text
1) 登录与参数校验（activityId/code/location）
2) 查报名行（activityId+userId，MP 自动过滤逻辑删）
   无行 → 40315；status=3 → 40316；status≠1 → 40315
3) 查活动：40400；进行中 OR 口径不满足 → 40311
4) HMAC 校验（当前片±1，常量时间比较）失败 → 40317
5) 查 checkin 未删旧行（activityId+userId）
   status∈{1,2,3} → 40316；status=4 → 记录复用；无行 → 准备 INSERT
6) 写 checkin（INSERT 或 eq id+status=4 的 UPDATE 复用；迟到判定；快照/IP/码/location）
   INSERT 撞唯一键 → DuplicateKeyException 转 40316
7) casMarkCheckedIn(signUpId)：UPDATE signup SET status=3 WHERE id=? AND status=1
   affected=0 → 40315，@Transactional 回滚（第 6 步写入一并回滚，无幽灵签到）
8) 返回 true（不发通知、不动名额）
```

- 先写 checkin 再 CAS 报名：CAS 失败时签到写入随事务回滚；不存在"报名 3 但无签到行"的提交态。
- `/manual` 顺序同构（鉴权前置、无码校验、固定 type=4/status=3）。
- `/invalid` 先作废 checkin 再回退报名，任一步异常整体回滚。

### 5.5 HMAC 签到码详细规格（D-2/D-3，B4）

- 组件：`manager/CheckInCodeManager.java`，`@Component` + `@Slf4j`，构造器注入 `@Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}") String secret`；**不注入任何 Mapper/Service/Redis**。
- 常量（加到 `ActivityConstant`）：`int CHECK_IN_CODE_LENGTH = 6`、`int CHECK_IN_TIME_SLOT_SECONDS = 60`、`int CHECK_IN_TIME_SLOT_TOLERANCE = 1`、`int CHECK_IN_LATE_TOLERANCE_MINUTES = 15`、`int CHECK_IN_CODE_MAX_LENGTH = 32`、`int CHECK_IN_LOCATION_MAX_LENGTH = 250`。
- 算法：

```text
slot(epochSecond)      = floor(epochSecond / 60)
message(activityId, s)  = String.valueOf(activityId) + String.valueOf(s)   // 无分隔符
digest                  = HMAC_SHA256(secret.getBytes(UTF_8), message.getBytes(UTF_8))
code(activityId, s)     = lowercaseHex(digest).substring(0, 6)
generate(activityId)   = code(activityId, currentSlot)
verify(aid, input)     ：input 为 null/空白/长度≠6 → false；
                         presented = input.trim().toLowerCase(ROOT)；
                         for s in [currentSlot-1 .. currentSlot+1]:
                            MessageDigest.isEqual(code(aid,s).getBytes(UTF_8), presented.getBytes(UTF_8))
                         任一相等即 true
expireTime              = new Date((currentSlot + CHECK_IN_TIME_SLOT_TOLERANCE + 1) * 60_000L)
```

- 对外额外提供 `public String codeForSlot(Long activityId, long slot)`（供本类单测与 Service 测试构造过期/未来片码；Javadoc 注明"业务代码只应用 generate/verify"）。
- 密钥仅出现在构造注入与 yml/环境变量；日志**不打印 secret 与完整 HMAC 摘要**（可打印 activityId/slot/校验结果）。
- openssl 独立验算（build 取证；`<slot>` 取 SQL `UNIX_TIMESTAMP()` 整除 60 或 `date +%s` 计算）：

```bash
echo -n "<activityId><slot>" | openssl dgst -sha256 -hmac "casp-dev-checkin-secret-r4-20261217"
# 输出 "(stdin)= <64位hex>"，取前 6 位小写即当前片码；校验容忍 slot-1/slot/slot+1
```

### 5.6 爽约 Job 与候选 SQL（D-6）

- `job/SignUpAbsentJob`：`@Scheduled(cron = "${casp.checkin.absent-job-cron:0 */5 * * * *}")` 的 `scanAndMarkAbsent()`；结构镜像 [ActivityStatusJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/ActivityStatusJob.java)：外层 try-catch 扫候选，循环内逐 id try-catch 调 `activitySignUpService.casMarkAbsent(id)`，成功时 `log.info`（只记 signupId/activityId 维度由 Service 返回或日志补带，不打印敏感信息）。
- `ActivitySignUpService` 新增：
  - `List<Long> listAbsentCandidateIds(int limit)`：Impl 内算 `beforeTime = new Date(System.currentTimeMillis() - ABSENT_DELAY_MINUTES*60_000L)`，调 Mapper XML。
  - `boolean casMarkAbsent(Long signUpId)`：调 Mapper XML 条件 UPDATE，返回 affected==1。
  - `boolean casMarkCheckedIn(Long signUpId)`：MP `UpdateWrapper`（eq id + eq status=1 → set status=3）。
  - `boolean casRevertCheckedIn(Long signUpId)`：MP `UpdateWrapper`（eq id + eq status=3 → set status=1）。
- `ActivitySignUpMapper.xml` 两条语句（namespace 与接口全限定名一致；`#{}` 传参，禁 `${}`）：

```xml
<select id="listAbsentCandidateIds" resultType="java.lang.Long">
    SELECT s.id
      FROM activity_sign_up s
     WHERE s.deleteTime IS NULL
       AND s.status = 1
       AND EXISTS (SELECT 1 FROM activity a
                    WHERE a.id = s.activityId AND a.deleteTime IS NULL
                      AND a.endTime IS NOT NULL AND a.endTime &lt;= #{beforeTime})
       AND NOT EXISTS (SELECT 1 FROM activity_check_in c
                        WHERE c.activityId = s.activityId AND c.userId = s.userId
                          AND c.deleteTime IS NULL AND c.status IN (1,2,3))
     ORDER BY s.id ASC
     LIMIT #{limit}
</select>

<update id="casMarkAbsent">
    UPDATE activity_sign_up s
       SET s.status = 4, s.updateTime = NOW()
     WHERE s.id = #{id}
       AND s.deleteTime IS NULL
       AND s.status = 1
       AND NOT EXISTS (SELECT 1 FROM activity_check_in c
                        WHERE c.activityId = s.activityId AND c.userId = s.userId
                          AND c.deleteTime IS NULL AND c.status IN (1,2,3))
</update>
```

- 幂等与并发：重复执行时候选集不再含 status=4 行；即使扫描与签到并发，UPDATE 内 `NOT EXISTS` 兜底，签到提交后爽约标记 affected=0（Job 仅 warn/info 不计失败）；多实例重复触发同样安全（RK-07，分布式锁仍留 R9 评估）。
- 5 分钟粒度的语义：实际爽约时间 = `endTime+30min` 之后的下一个 cron 触发点（最坏额外延迟约 5 分钟），属预期；build 记录该延迟说明。

### 5.7 查询、排序与 VO 装配

- 分页校验/排序白名单/keyword 分组 OR/批量 IN 装配全部沿用 R3 报名名单成熟写法（实现时重读 [ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) 对照，不发明新风格）。
- checkin 名单固定按活动查询（activityId 必填 + 行级权限），不做全校签到分页；每页仅一条 activity 批量 IN 查询，禁止 `stream().map` 内查库。

---

## 6. 改动面与技术方案

### 6.1 新增文件（主代码 11 个 + 测试 2 个）

| # | 文件（绝对路径） | 职责/关键方法 |
| --- | --- | --- |
| 1 | `src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInRequest.java` | 学生签到 DTO：activityId、code、location |
| 2 | `src/main/java/com/yupi/springbootinit/model/dto/checkin/ManualCheckInRequest.java` | 补签 DTO：activityId、userId、type |
| 3 | `src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInQueryRequest.java` | 名单查询 DTO：activityId、status、checkInType、keyword + 分页 |
| 4 | `src/main/java/com/yupi/springbootinit/model/vo/CheckInCodeVO.java` | 签到码出参：code、expireTime |
| 5 | `src/main/java/com/yupi/springbootinit/model/vo/CheckInVO.java` | 签到名单 VO：14 业务字段 + 2 文案 + 4 活动冗余 |
| 6 | `src/main/java/com/yupi/springbootinit/manager/CheckInCodeManager.java` | HMAC 时间片码：generate/verify/codeForSlot，构造注入 secret（D-2/D-3） |
| 7 | `src/main/java/com/yupi/springbootinit/service/ActivityCheckInService.java` | `extends IService<ActivityCheckIn>`；getCheckInCode/doCheckIn/manualCheckIn/listCheckInVOPage/invalidCheckIn |
| 8 | `src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java` | 核心实现：事务、固定写入顺序、复用 UPDATE、条件 CAS 调用、QueryWrapper、VO 装配、私有校验 |
| 9 | `src/main/java/com/yupi/springbootinit/controller/ActivityCheckInController.java` | `@RestController @RequestMapping("/activityCheckIn")`：1 个 GET + 4 个 POST；IP 经 NetUtils 取后传 Service |
| 10 | `src/main/java/com/yupi/springbootinit/job/SignUpAbsentJob.java` | 爽约扫描 Job（cron 默认 5 分钟，批量 200，逐行隔离） |
| 11 | `src/main/resources/mapper/ActivitySignUpMapper.xml` | D-6 两条 SQL：listAbsentCandidateIds、casMarkAbsent（显式 deleteTime） |
| 12 | `src/test/java/com/yupi/springbootinit/manager/CheckInCodeManagerTest.java` | 纯单测：格式/同片稳定、±1 通过、±2 与篡改/跨活动失败、expireTime 边界（约 4 方法） |
| 13 | `src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java` | Spring 集成：正常/迟到、码与报名门禁、补签/作废/复用、分页 VO、爽约 Job（约 7 方法） |

> 上表为计划新增，批准后在 task 中按编号创建；[ActivityCheckInMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityCheckInMapper.java)、[ActivityCheckIn.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivityCheckIn.java)、两个枚举、[IdRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/IdRequest.java) 均为既有文件直接使用，不计新增。

### 6.2 修改文件（仅 4 个主代码文件，均为追加式最小改动）

1. [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java)
   - 追加 §5.5 的 6 个签到常量（迟到窗口、码长、片长、容忍片、码/地点长度上限）与必要中文 Javadoc；**不改动**既有常量与 R3 名额策略注释。
2. [ActivitySignUpService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivitySignUpService.java)
   - 追加 4 个方法签名与中文 Javadoc：`casMarkCheckedIn`、`casRevertCheckedIn`、`listAbsentCandidateIds`、`casMarkAbsent`（§5.6）；不改动既有 6 个 R3 方法签名。
3. [ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java)
   - 实现上述 4 方法：两个状态 CAS 用 `UpdateWrapper`（对照类内 R3 既有条件更新写法）；两个爽约方法委托 `baseMapper` 新 XML；不改动 R3 已验收的报名/取消/审核/分页/导出/通知逻辑。改完跑全量测试防回归。
4. [ActivitySignUpMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivitySignUpMapper.java)
   - 追加 `listAbsentCandidateIds(@Param("beforeTime") Date, @Param("limit") int)` 与 `casMarkAbsent(@Param("id") Long)` 声明 + Javadoc。

**明确不改**：`pom.xml`、`application*.yml`、启动类、拦截器、`sql/`、`ActivityServiceImpl`、R3 Controller/DTO/VO、前端（本仓库无前端工程）。

### 6.3 分层与编码约定（对齐 agent.md，task 验收引用）

- Controller 无业务逻辑；校验全部在 Service（`ThrowUtils.throwIf` + 中文消息），不引入 javax validation；错误提示不带枚举英文名/堆栈。
- `@Transactional(rollbackFor = Exception.class)` 只加在 `doCheckIn`/`manualCheckIn`/`invalidCheckIn` 三个 public 实现方法；Job 方法与 `casMarkAbsent` 单条 SQL 不加整批事务。
- 状态更新一律带期望值的 `UpdateWrapper`/XML 条件 UPDATE，禁止对 signup/checkin 使用 `updateById` 全字段覆盖状态；禁止 `setCurrentParticipants`。
- 时间统一 `java.util.Date`；`@Slf4j`；日志只出现 id/slot/状态/行数，不打印 secret、完整 HMAC、token、密码。
- 命名/注释对齐 R2/R3 新增类（类头中文 Javadoc 注明 M5 与本 plan 决策号 D-x）；接口用中文 Javadoc，不新增 `@Api/@ApiOperation`。
- 变更控制（agent §9）：build 中若发现本 plan 或 M5 契约不可行，先记录"冲突点 + 证据 + 建议方案"提请用户确认，不静默偏离；执行偏差以 `DV-R4-xx` 登记到 R4 build §8。

---

## 7. 验证与验收口径

### 7.1 固定四步（根 plan §5.2；Git Bash 下用 `./mvnw.cmd`，PowerShell 用 `.\mvnw.cmd`）

```bash
export JAVA_HOME="C:\\Users\\joel\\.jdks\\corretto-1.8.0_514"
./mvnw.cmd -q clean compile      # 0 error，无新增未使用 import
./mvnw.cmd test                  # 基线 15 方法/1 skipped；新增约 11 方法后预期约 26/1 skipped（surefire 实测为准）
./mvnw.cmd -q -DskipTests package
# 启动前：3306(PID 8048)/6379(PID 30120) 应 LISTENING；8101 应空闲
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar   # 后台启动，等待约 20s，日志重定向到 target/r4-app.log
# 验证完成后停止本次启动的 jar（不杀 PID 30120 的 Redis、PID 8048 的 MySQL）
```

- 启动成功判据：无 `BeanCreationException`/`BindingException`/`Invalid bound statement (not found): ...listAbsentCandidateIds/casMarkAbsent`；`/v2/api-docs` 业务 paths 37→**42** 且出现 5 个 `/activityCheckIn/**` 键。
- HTTP 取证沿用 R3：`curl.exe` + `-H "X-Login-Token: <token>"` + `Content-Type: application/json`，JSON 请求体以 UTF-8 无 BOM 文件 `--data-binary "@target/r4-cx.json"` 提交（GET /code 直接带 query）；登录响应与 token 获取过程写入 build，token 不写进任何仓库内持久文件（临时 json 放 target/，随 clean 清除）。

### 7.2 接口用例 → 门禁映射（执行顺序由 task 按状态依赖编排）

**夹具准备（T-C00～T-C01）**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-C00 | admin/r2stu01(id=4)/r2stu02(id=5) `POST /api/user/login`（admin/123456、r2stu01/r2stu12345、r2stu02/r2stu12345）拿 token；SQL 复核 id=4/5 四快照非空（11:57 已确认）；注册时间戳学生 `r4stu<ts>/r4stu12345` 备用 | 登录 code=0 且返回 X-Login-Token 可访问；新用户 id 为小整数 |
| T-C01 | admin 经 `POST /activity/add` 建 R4 活动：**C1** needAudit=0/max=10、报名窗 now-1h~now+1d、start=now-5min、end=now+2h（进行中时间窗）；**C2** start=now+1h、end=now+3h（未开始）；**C3** start=now-20min、end=now+1h（迟到窗口）；**C4** start=now-3h10m、end=now-31min（供爽约）；均 categoryId=1；随后 r2stu01 报 C1（SA1）、r2stu02 报 C1（SA2）；r2stu01 报 C2、r2stu02 报 C3；r2stu01 与 r4stu 各报 C4 | 建活动 code=0 且 admin 建直接 status=1；报名均 code=0、signup status=1（C4 历史报名窗需覆盖 now，建活动时 signUpStart 取 now-1d、signUpEnd 取 now+1d） |

**签到码与扫码主流程（T-C02～T-C09）**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-C02 | admin `GET /activityCheckIn/code?activityId=C1`；r2stu01 同调；无 token 同调；缺 activityId；activityId=99999999 | admin 返回 `code` 为 6 位 `[0-9a-f]`、`expireTime` 晚于当前约 60–120s；学生 **40310**；匿名 **40100**；缺参 **40000**；不存在 **40400** |
| T-C03 | 用 SQL/`date +%s` 取当前 slot，按 §5.5 openssl 计算 C1 当前片码并与 T-C02 响应比对；另算 slot-1/slot+1 码 | 与响应 code 完全一致（独立验算）；相邻片码记录备 T-C06 |
| T-C04 | r2stu01 用 C1 当前码 `POST /do {activityId:C1, code, location:"R4实验室A201"}` | code=0；SQL：checkin 1 行 type=1/status=1（start 仅 -5min，未超 15min）、checkInCode=提交码、ipAddress 非空、studentNo=R3S01/userName=R3学生甲/signUpId=SA1；SA1 status=3；C1 currentParticipants 不变（=2） |
| T-C05 | r2stu01 同码再次 `/do`；用 T-C03 的 slot+1 码再试 | 均 **40316**；checkin 仍 1 行；SA1 仍 3 |
| T-C06 | r2stu02 用 openssl 构造的 **slot-5 过期码** `/do` C1；再用篡改码 `000000`、以及用 C2 的 activityId 计算但提交到 C1 的跨活动码 | 三次均 **40317**；r2stu02 无 checkin 行；SA2 仍 status=1 |
| T-C07 | r4stu（未报 C1）用 C1 有效码 `/do`；再对 C4（已结束）用 C4 有效码 `/do`（r4stu 虽报 C4 但活动不在进行中） | 前者 **40315**；后者 **40311**（进行中校验在码之后、但 C4 码有效，顺序上先过码再卡活动窗口；若构造的 C4 码过期则先得 40317，取证时以"码有效"为前提取当前片） |
| T-C08 | r2stu01 对 C2（已报名但未开始）用 C2 有效码 `/do`；对种子活动 id=1（status=3 且无报名）尝试 | C2 → **40311**；id=1 → **40315**（无报名先拦截） |
| T-C09 | r2stu02 对 C3（start=now-20min）用 C3 当前码 `/do` | code=0；checkin `status=2`（迟到，20>15）、type=1；C3 报名 status=3；SQL 记录判定时间差 |

**补签 / 名单 / 作废 / 复用（T-C10～T-C13）**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-C10 | admin `/manual {activityId:C1, userId:5, type:4}`（r2stu02，SA2 仍 1）；重复同请求；对 r4stu（未报 C1）补签；r2stu01 调 /manual；`type:1` 与 `type:99` 各一次 | 首次 code=0：checkin(C1,5) 落 type=4/status=3、ipAddress=127.0.0.1/本机、signUpId=SA2，SA2→3；重复 **40316**；无报名 **40315**；学生越权 **40310**；type=1/99 → **40000** |
| T-C11 | admin `/list/page/vo {activityId:C1,pageSize:10}`；加 `status:1`、`checkInType:4`、`keyword:"R3S01"`；`pageSize:21`；缺 activityId；r2stu01 调用；匿名 | 名单 total=2（R3学生甲 正常、R3学生乙 补签），记录含 statusText/checkInTypeText/activityTitle/起止时间/location；筛选计数正确（status=1→1、type=4→1、keyword→1）；超限/缺参 **40000**；越权 **40310**；匿名 **40100** |
| T-C12 | admin `/invalid {id:CI1}`（CI1=T-C04 的 checkin id）；再次 `/invalid` 同 id；r2stu01 对 CI1 调 /invalid | 首次 code=0：CI1 status=4（deleteTime 仍 NULL）、SA1 3→1；重复 **40315**；学生 **40310** |
| T-C13 | admin 取 C1 新码 → r2stu01 `/do` 重新签到 | code=0；checkin 行 **id=CI1 不变**（复用 UPDATE）、status=1、type=1、checkInCode 为新码、checkInTime 刷新；`(C1,4)` 未删行 count=1；SA1 1→3（G5-4 关键证据） |

**爽约 Job 与收尾（T-C14～T-C18）**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-C14 | SQL 先跑 §7.4 第 4 项候选 SELECT，记录 C4 的两条 status=1 报名 id；由 `ActivityCheckInServiceTest` 直调 `signUpAbsentJob.scanAndMarkAbsent()`（或在打包 jar 运行期等待一个 5 分钟 cron 触发点并截取 `target/r4-app.log`）；随后 SQL 复查；为 r2stu01 在 C4 的报名补一条"有效签到"负控（Service 测试内构造；HTTP 因 C4 已结束无法 /do），另构造一条仅 status=4 作废签到的正控 | 无有效签到的 C4 报名 → status=4；持有 status∈{1,2,3} 签到者不被标记；仅作废签到(status=4)者被标记；再跑一次 Job 无变化、无异常（幂等）；日志含逐行/批量记录 |
| T-C15 | 全部 R4 活动经 `POST /activity/delete`（admin）逻辑删除；HTTP 注册的 r4stu 与残留行用 §7.4 第 6 项 UPDATE 置 deleteTime；JUnit 数据由 `@AfterEach` 清理 | 清理 SQL 影响行数记录在 build；无物理 DELETE |
| T-C16 | 运行中的 jar 拉 `GET /v2/api-docs`，统计 paths 键；knife4j `/doc.html` 打开签到分组 | 业务接口 37→42，5 个新路径与方法一致（GET /code 仅 GET，其余 4 个 POST）；原始键 44 扣 `/api/`、`/api/setMenu` 两历史键（DV-R3-05 口径） |
| T-C17 | 执行 §7.5 残留/合规检索；`git status --short` 与 §6.1/§6.2 清单核对 | 全部符合；无计划外文件（target/r4-*.json、r4-app.log 不入库） |
| T-C18 | 执行 §7.4 全部对账 SQL 并记录结果；停掉本次启动的 8101 jar | 名额差额 Empty set；无多条未删 checkin；签到/报名状态一致；R4 未删残留 0；8101 释放，3306/6379 仍在 |

### 7.3 自动化测试设计（G5 主证据）

**`CheckInCodeManagerTest`（纯 JUnit5，无 Spring）**

- `new CheckInCodeManager("r4-unit-secret")` 构造固定密钥；用例：① `generate(1L)` 匹配 `^[0-9a-f]{6}$` 且同一 slot 内多次结果稳定；② `verify(1L, codeForSlot(1, slot-1/slot/slot+1))` 均 true，`slot-2`/`slot+2` 为 false；③ 篡改末位、大写输入（应通过，验证 lowerCase）、null/空/长度 5/7 均 false；④ `codeForSlot(2L, slot)` 与活动 1 的码不同（跨活动隔离）；⑤ `generate` 的 `expireTime` 落在 `(slot+2)*60s` 边界（允许秒级误差断言区间）。

**`ActivityCheckInServiceTest`（`@SpringBootTest`，约 7 方法）**

- 夹具：注入 `ActivityCheckInService`、`ActivitySignUpService`、`SignUpAbsentJob`、`ActivityService`、`UserService`、`ActivityCheckInMapper`；每个方法用 `admin`（id=1）经 `activityService.addActivity` 建独立 `R4-<方法>-<ts>` 活动（按需设置 start/end 历史偏移与报名窗），用 `userService.userRegister` 造 `r4t<ts><n>` 学生（口令 `r4t12345`，≥8 位）并取注册返回/按账号查 id；需要报名时调 `activitySignUpService.addSignUp(req, student)`。
- `@AfterEach` 清理顺序：`activityCheckInMapper.delete(new QueryWrapper<ActivityCheckIn>().in("activityId", createdActivityIds))` → `activitySignUpService.remove(new QueryWrapper<ActivitySignUp>().in("activityId", ids))` → `activityService.removeByIds(ids)` → `userService.removeByIds(createdUserIds)`（全部 MP 逻辑删除；断言失败也清理）。
- 方法规划：
  1. `qrCheckInNormalAndLate`：start=now-2min 活动签到 status=1；start=now-20min 活动签到 status=2；断言 checkin 字段/快照/IP 入参落库与 signup=3。
  2. `codeGuards`：slot-5 过期码、篡改码、跨活动码均抛 `BusinessException` code=40317 且无 checkin 写入、signup 仍 1；slot-1 码可成功（±1 容忍）。
  3. `signUpStateGuards`：无报名 40315；取消报名（R3 cancel 或直接条件构造 status=2）后签到 40315；signup=3 重复签到 40316。
  4. `manualInvalidAndReuse`：manual 落 3/4 + signup 1→3；重复 manual 40316；type 非法 40000；非发起人 40310；invalid 落 status=4 + signup 3→1；重复 invalid 40315；再次 doCheckIn 返回 true 且 checkin **同一 id**、行计数恒 1、signup 回 3。
  5. `pageAndVOAssembly`：跨两活动造不同 status/type/keyword 签到，验证 activityId 必填、pageSize 上限 40000、status/type/keyword 过滤、排序默认、VO 双 text 与活动冗余批量装配正确（结合 SQL 日志人工确认无 N+1）、非属主 40310。
  6. `absentJobMarking`：C4 型活动（end=now-31min）+ 3 名学生报名 status=1：A 无签到 → Job 后 4；B 插入有效签到（status=1/2/3 参数化其一）→ 仍 1 且不在 `listAbsentCandidateIds(200)`；C 插入 status=4 作废签到 → 被标记 4；对 A 再调 `casMarkAbsent` 返回 false（幂等）；直接调 `signUpAbsentJob.scanAndMarkAbsent()` 验证整 Job 无异常（调度器若恰好并发触发，条件更新保证最终状态一致，断言以数据库终态为准，不依赖调用次数）。
  7. `inProgressOrRule`：构造 `status=2` 但时间窗为未来的活动（用 Mapper/Service 条件更新状态，模拟 Job 已翻转）→ `/do` 放行；构造 `status=1` 且当前在 start/end 区间 → 放行；`status=1` 且 now<start → 40311。
- 测试内直接使用 Mapper 仅限构造夹具（如有效/作废签到行、活动状态翻转）与验证 SQL；业务写路径仍走 Service；清理只用 MP delete（逻辑删除），不发物理 DELETE/TRUNCATE。

### 7.4 数据对账（build 执行并记录；Git Bash 客户端）

```sql
-- 1) 根 plan §5.2 全库名额一致性：期望 Empty set（签到不动名额，R3 口径回归）
SELECT a.id, a.currentParticipants AS cur,
       (SELECT COUNT(1) FROM activity_sign_up s
         WHERE s.activityId = a.id AND s.deleteTime IS NULL
           AND s.status IN (0,1,3)) AS realCnt
  FROM activity a
 WHERE a.deleteTime IS NULL
HAVING a.currentParticipants <> realCnt;

-- 2) 同一活动同一用户不得有多条未删签到行（D-5）：期望 Empty set
SELECT activityId, userId, COUNT(*) AS aliveRows
  FROM activity_check_in
 WHERE deleteTime IS NULL
 GROUP BY activityId, userId
HAVING COUNT(*) > 1;

-- 3) 有效签到(1/2/3)必须关联 status=3 的报名：期望 Empty set
SELECT c.id AS checkinId, c.status AS checkinStatus, s.id AS signUpId, s.status AS signUpStatus
  FROM activity_check_in c
  LEFT JOIN activity_sign_up s ON s.id = c.signUpId AND s.deleteTime IS NULL
 WHERE c.deleteTime IS NULL AND c.status IN (1,2,3)
   AND (s.id IS NULL OR s.status <> 3);

-- 4) status=3 的报名必须存在有效签到；爽约候选核对（替换 ? 为 C4 id）
SELECT s.id, s.activityId, s.userId, s.status
  FROM activity_sign_up s
 WHERE s.deleteTime IS NULL AND s.status = 3
   AND NOT EXISTS (SELECT 1 FROM activity_check_in c
                    WHERE c.signUpId = s.id AND c.deleteTime IS NULL AND c.status IN (1,2,3));

SELECT s.id AS absentCandidateId
  FROM activity_sign_up s
 WHERE s.deleteTime IS NULL AND s.status = 1
   AND EXISTS (SELECT 1 FROM activity a
                WHERE a.id=s.activityId AND a.deleteTime IS NULL
                  AND a.endTime IS NOT NULL
                  AND a.endTime <= DATE_SUB(NOW(), INTERVAL 30 MINUTE))
   AND NOT EXISTS (SELECT 1 FROM activity_check_in c
                    WHERE c.activityId=s.activityId AND c.userId=s.userId
                      AND c.deleteTime IS NULL AND c.status IN (1,2,3))
 ORDER BY s.id ASC LIMIT 200;

-- 5) 签到/报名状态总览（R4 活动专项，替换 R4 标题模式）
SELECT a.id, a.activityTitle,
       SUM(s.status=1) AS su_signed, SUM(s.status=3) AS su_checked, SUM(s.status=4) AS su_absent,
       SUM(c.status=1) AS ci_normal, SUM(c.status=2) AS ci_late,
       SUM(c.status=3) AS ci_supplement, SUM(c.status=4) AS ci_invalid
  FROM activity a
  LEFT JOIN activity_sign_up s ON s.activityId=a.id AND s.deleteTime IS NULL
  LEFT JOIN activity_check_in c ON c.activityId=a.id AND c.deleteTime IS NULL
 WHERE a.deleteTime IS NULL AND a.activityTitle LIKE 'R4-%'
 GROUP BY a.id, a.activityTitle;

-- 6) R4 残留核对：三个计数均期望 0（逻辑删除行物理保留允许）
SELECT (SELECT COUNT(1) FROM activity WHERE activityTitle LIKE 'R4-%' AND deleteTime IS NULL) AS r4_acts,
       (SELECT COUNT(1) FROM activity_check_in c JOIN activity a ON a.id=c.activityId
         WHERE a.activityTitle LIKE 'R4-%' AND c.deleteTime IS NULL) AS r4_checkins,
       (SELECT COUNT(1) FROM activity_sign_up s JOIN activity a ON a.id=s.activityId
         WHERE a.activityTitle LIKE 'R4-%' AND s.deleteTime IS NULL) AS r4_signups,
       (SELECT COUNT(1) FROM user WHERE userAccount LIKE 'r4%' AND deleteTime IS NULL) AS r4_users;

-- 7) HMAC 独立验算（bash；secret 用 D-2 默认值或实际环境覆盖值）
-- slot=$(( $(date +%s) / 60 )); echo -n "<activityId>${slot}" | openssl dgst -sha256 -hmac "casp-dev-checkin-secret-r4-20261217"
```

清理用 SQL（仅当 HTTP 数据未走接口清理时；**UPDATE 逻辑删除，禁止 DELETE**）：

```sql
UPDATE activity_check_in c JOIN activity a ON a.id = c.activityId
   SET c.deleteTime = NOW() WHERE a.activityTitle LIKE 'R4-%' AND c.deleteTime IS NULL;
UPDATE activity_sign_up s JOIN activity a ON a.id = s.activityId
   SET s.deleteTime = NOW() WHERE a.activityTitle LIKE 'R4-%' AND s.deleteTime IS NULL;
UPDATE activity SET deleteTime = NOW() WHERE activityTitle LIKE 'R4-%' AND deleteTime IS NULL;
UPDATE user SET deleteTime = NOW() WHERE userAccount LIKE 'r4%' AND deleteTime IS NULL;
```

### 7.5 残留与合规检索（G5 收尾）

1. 新增代码检索 `isDelete|ASSIGN_ID|DigestUtils`：R4 新文件 **0 命中**；不出现 `sessionKey/session_key`、不出现 Redis/RedisTemplate 依赖于 `CheckInCodeManager`（B4）。
2. 签到/报名状态写检索 `updateById`：R4 不得用全实体 updateById 写 checkin/signup 状态；状态流转全部可定位到 UpdateWrapper 条件或 XML CAS。
3. `setCurrentParticipants|increaseParticipants|decreaseParticipants` 在 R4 新增代码中 **0 命中**（签到不动名额）。
4. 新增 DTO 检索 `userId`：`CheckInRequest` **0 命中**；`ManualCheckInRequest` 的 userId 为被补签学生（合法）；`CheckInQueryRequest` 不设 userId（D-7）；任何 DTO 不含 status 托管之外的审计/计数字段。
5. `@Transactional(rollbackFor = Exception.class)` 覆盖 do/manual/invalid 三个方法；`SignUpAbsentJob` 无方法级事务；cron 表达式为 6 段（`0 */5 * * * *`）。
6. 密钥合规：secret 只经 `@Value`/环境变量注入；代码与文档中的默认值明确标注"仅开发"；build 不记录真实生产密钥（本轮无生产密钥）。
7. `pom.xml`、`application*.yml`、`sql/`、启动类、拦截器 `git diff` 为空（零依赖/零配置/零 DDL/零扫描变更）；`git status --short` 新增项与 §6.1 一致，修改项与 §6.2 一致。
8. `/v2/api-docs` 新端点 HTTP 方法与契约一致：`/code` 仅 GET（不是 POST），其余 4 个为 POST；`IdRequest` 用于 /invalid（签到 id）。
9. 测试结束后 §7.4 第 6 项残留为 0；逻辑删除的 r4 时间戳账号不影响复跑（`uk_userAccount` 不含 deleteTime，故账号必须带毫秒/时间戳）。
10. 验证完成后停止自建 jar，确认 8101 不再 LISTENING；不得停止 PID 30120/8048 的用户进程。

---

## 8. 风险与对策

| 风险 | 等级 | 对策 |
| --- | --- | --- |
| **RK-01** 误执行 `create_table.sql`（9 条 DROP）；爽约 Job 首次引入批量状态 UPDATE | 高 | TD-13 备份与恢复演练已闭环；本轮零 DDL/零物理 DELETE；Job 只做带 `status=1` 条件的 UPDATE 且先 SELECT 候选（agent §9 批量 UPDATE 先确认范围）；手工 SQL 限 SELECT 与带前缀/主键的逻辑清理 UPDATE |
| **RK-05（签到域）** 作废行仍占 `uk_activity_user`，重签 INSERT 撞唯一键 | 中高 | D-5 固定"查未删行 → status=4 则同 id UPDATE 复用"；T-C13 与 Service 用例断言同 id 与未删行恒 1；`DuplicateKeyException` 兜底转 40316 |
| 并发签到/作废/爽约竞争产生状态覆盖或"报名 3 无签到" | 中高 | checkin 与 signup 均条件 UPDATE；爽约 SQL 内置 NOT EXISTS；`/do` 先 checkin 后 CAS，失败整体回滚；Service 测试覆盖复用与幂等；不使用查-改-写整行覆盖 |
| HMAC 时钟偏移导致正常学生 40317；开发默认密钥被带到生产 | 中 | ±1 时间片容忍（共约 ±60s 时钟偏差）；expireTime 与片口径在 D-3 写清；TD-17 登记生产密钥 R9 环境变量化；openssl 独立向量防实现错误 |
| 爽约 Job 误标记"实际已签到"学生（手写 SQL 漏 deleteTime/状态口径错） | 高 | "有效签到"严格定义为 `deleteTime IS NULL AND status IN (1,2,3)`；候选与 CAS 双处同一 NOT EXISTS；Service 测试 B/C 两个负控（有效签到/作废签到）；上线后首轮先跑候选 SELECT 人工核对再观察 cron（build 记录） |
| 爽约 cron 与测试/运行期调度互相干扰 | 低 | 断言以数据库终态与幂等返回为准，不依赖 Job 调用次数；测试夹具用独立前缀与时间戳；cron 可经 `casp.checkin.absent-job-cron` 覆盖（测试不改 yml，必要时由测试直调方法） |
| 迟到窗口（D-1）与业务预期不符 | 低 | 15 分钟为显式待批决策，常量集中可调；T-C09 用 20 分钟夹具证明判定；审批可改值后再编码 |
| 夹具时间窗校验失败（R3 DV-R3-01 同类） | 中 | 建活动时报名窗覆盖 now（start-1d/end+1d），活动 start/end 按用例精确偏移；若 ActivityService 对历史 startTime 有额外校验，build 以 DV-R4 记录实际约束并用 Mapper 条件更新构造时间窗，不放宽生产校验 |
| 测试账号撞 `uk_userAccount`（不含 deleteTime） | 中 | `r4stu<毫秒时间戳>`/`r4t<ts><n>`；finally 逻辑清理；复跑换新时间戳 |
| 范围蔓延（通知/导出/爽约纠正/定位签到/顺手重构） | 中 | §1.3 负面清单 + D-4/D-8；契约缺口先记录请用户裁决，不自行加端点/字段/XML |
| 8101 被旧 jar 占用或旧产物不含 R4 代码 | 中 | 启动前查端口与 java 进程；用新 package 产物；日志输出 `target/r4-app.log`；验证后停自己启动的 jar，不盲杀进程（尤其 Redis/MySQL） |
| curl JSON 引号/中文乱码、token 泄露 | 低 | UTF-8 无 BOM 文件 + `--data-binary`；以响应体/库内中文为准；token 临时文件放 target/，不写入 doc 仓库文件，build 中脱敏 |
| 补签/作废缺操作人列（TD-18） | 低 | 本轮记录操作者 IP，R7 operation_log 补审计；不为审计擅自 DDL（B2） |

---

## 9. 对后续阶段的交接备忘（R5 输入，不在本轮实施）

1. **报名状态 3 由 R4 产生**：R5 学分批量发放严格按 `activity_sign_up.status=3` 取人（plan-backend M6），R4 的 `/do`、`/manual` 是仅有的两个 `1→3` 入口；作废会 `3→1`，因此 R5 发放时点应在签到/补签稳定后，重复发放仍以学分唯一键 + `DuplicateKeyException` 跳过保证幂等（R5 设计）。
2. **爽约状态 4 已由 Job 持续产生**：R3 复用集 `{2,4,5}` 允许爽约学生重报（复用同一报名行，重报成功 `4→1`）；R5 学分名单天然排除 status=4，无需特殊处理。
3. **可复用资产**：`CheckInCodeManager` 为无状态组件，R8 小程序可直接复用同一 verify 口径（或小程序端只展示 Admin 生成的码）；`CheckInVO` 批量装配模式可被 R7 看板签到统计参考；`ActivitySignUpMapper.xml` 已建立"报名域自定义 SQL"落点，R5 汇总 SQL 可仿照 XML 组织。
4. **通知缺口**：R4 按 D-8 不发任何通知；R6 统一通知入口落地后，签到成功/补签/作废/爽约通知作为业务接入候选（需产品确认触发点与接收人），本轮不预留半成品。
5. **测试账号与数据**：`admin/123456`(id=1)、`r2stu01/r2stu12345`(id=4,R3S01)、`r2stu02/r2stu12345`(id=5,R3S02) 继续保留；R4 的 `r4*` 用户与 `R4-*` 活动在 build 收尾逻辑删除（物理行保留）。
6. **接口基数**：R4 后业务接口 **42** 个（7 个 Controller：User/File/WxMp/Category/Activity/SignUp/CheckIn）；R5 按 §5.2.6 新增 5 个 `/studentCredit/**`（grant、my/page、my/summary、list/page、export），基数 42→47。
7. **新技术债**：TD-17（HMAC 开发默认密钥需 R9 环境变量化，与 TD-11/12 合并）、TD-18（补签/作废缺操作人/原因审计列，R7 operation_log 承接）在 R4 build 回写根 plan §2.4。
8. **R4 build 完成后硬性回写根 plan.md（v2.3.1→v2.4）**：表头（版本/阶段/接口 42/测试实测数/日期）、§2.1 追加 R4 行、§2.2 更新 Controller/Service/Mapper/DTO/VO/Job/枚举盘点、§2.3 追加 G5 闭环段、§2.4 追加 TD-17/TD-18、§3 R4 行与 §4 R4 节标记完成并挂三件套链接、§7 看板 R4 行、§8 改为 R5 启动指引、§9 追加 v2.4 变更行；并勾选本前缀 `-task.md` 全部条目。未回写视为 R4 未完成。

---

## 10. Plan 自检（需求—数据—接口—权限—验收闭合）

- [x] 覆盖 M5 全部 5 个接口（§4），方法/路径/鉴权/出入参与 [plan-backend.md §5.2.5](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L487-L495) 逐行对齐（GET /code、/do、/manual、/list/page/vo、/invalid）；接口总数 37→42 已注明口径。
- [x] G5 三条硬性错误码（40317 过期码、40315 未报名、40316 重复）均有自动化测试 + curl + SQL 证据设计（§1.2、§7.2、§7.3），并补齐 40310/40100/40311/40000/40400 边界。
- [x] 每个用例可追溯到表与读写动作（§3 矩阵），每个写操作有实体/Mapper/常量/XML 落点（§5、§6）。
- [x] 权限矩阵闭合：匿名 40100 / 登录学生（/do）/ 发起人或管理员（code、manual、list、invalid，40310）边界区分；不新增 `@AuthCheck` 登录用法。
- [x] 事实与设计分离：§2 全部来自 2026-12-17 本次文件/数据库/端口/Git 实测（含 11:53–11:57 的 DESCRIBE/SHOW INDEX/SELECT 与 11:57 进程/Git 复核）；§4–§6 为待批准设计，未把规划写成既有事实。
- [x] 硬约束 B1–B9 逐条对照：不改包名/表结构/依赖/yml（D-2）；签到码无状态 HMAC 不引 Redis（B4）；手写校验不引 validation（B5）；逻辑删除/AUTO/BCrypt 沿用；状态条件 UPDATE + 唯一键复用；G5 不过不进 R5（B9）。
- [x] 契约歧义全部显性化并给默认方案：D-1 迟到窗口、D-2 密钥配置、D-3 码格式/expire、D-4 manual type/爽约纠正、D-5 作废复用、D-6 Job 口径/cron、D-7 分页筛选、D-8 范围、D-9 测试取证、D-10 审计缺口；冲突裁决顺序与根 plan 一致（GET /code、/invalid 胜出归档稿）。
- [x] R3 build §9 八条交接均有承接：报名 3/4 产生（§5.3/§5.6）、ABSENT_DELAY_MINUTES 复用、HMAC 配置化（D-2）、账号复用（§2.2/T-C00）、通知不复制（D-8）、接口基数 42（§9.6）、根 plan 回写（§9.8）、复用状态集复核（D-6）。
- [x] 风险表覆盖 RK-01/RK-05/RK-07 与 HMAC、Job 误标、夹具时间窗、账号唯一键、端口、curl、范围蔓延；测试数据前缀隔离、逻辑清理与对账/残留 SQL 齐备（§7.4、§7.5）。
- [x] plan-backend §9 测试策略三类证据齐备：核心 Service JUnit5（含 Job 直调）、纯 Manager 单测（固定向量）、接口 curl 用例（T-C00～T-C18）；agent §7.2 自检项映射到 §7.5。
- [x] 本轮**仅创建本 plan 文档**；未编写 task/build、未改代码、未回写根 plan.md、未提交 Git，符合 Plan 批准前不实施的要求。

---

**请评审本 plan，重点确认 §0 的 D-0～D-10 十一个决策点（尤其 D-1 迟到 15 分钟窗口、D-2 零 yml 改动 + 环境变量密钥与 TD-17、D-3 无分隔符 hex 6 位码、D-4 `/manual` 严格仅补签且不做爽约 4→3 纠正、D-5 作废行同 id 复用、D-6 爽约 5 分钟 cron 与有效签到口径）。批准后我将按同一前缀 `R4-check-in-11-57-01` 编写 `-task.md`（可勾选任务拆解、依赖/门禁/回滚点/验收命令），随后进入编码与 `-build.md` 验证回写；在您批准前不会改动任何代码。**
