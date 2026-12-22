# R6 通知与评价 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R6 通知与评价（M7 通知 + M8 评价，出口门禁 G7；B9：G7 不过不进 R7）**。依据：根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) §4「R6 通知与评价」L285-L293、§8 启动指引 L404-L415；权威归档细则 [plan-backend.md](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md) §5.2.7（L507-L516）、§5.2.8（L518-L525）、M7（L671-L675）/M8（L677-L683）、A10（L759）；编码规程 [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) §3/§5.7/§5.12/§8/§10 |
| 主题前缀 | `R6-notification-feedback-20-38-52`（plan/task/build 三件套共用，task/build 不另取时间戳；时间取自 2026-12-17 20:38:52 Git Bash `date`） |
| 落盘目录 | [doc/2026-12-17/](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/)（连字符日期；`doc/2026_12_16/` 为下划线历史归档，只读不改、不新增） |
| 编写时间 | 2026-12-17 20:38:52 |
| 入口条件 | 根 plan **v2.5**（R5 已达成 G6，2026-12-17）；业务接口基数 **47**（R5 后，`/v3/api-docs` 原始 49 键扣 `/api/`、`/api/setMenu` 两非业务键）；全量测试 **36 个 = 35 执行 + 1 skipped**（唯一 skip 为既有 `CosManagerTest`，R5 新增 `StudentCreditServiceTest` 10 用例）；R5 build §10 七条交接 + 根 plan §8 八条启动指引均已读并在 §2.4 逐条接收；开工前备份待做（D-0） |
| 出口门禁 | **G7**（根 plan §4 L293）：关键节点必发通知且未读数增减正确；未结束评价返回 **40318**；重复提交只留一条且内容被覆写。展开为可测判据 **G7-1～G7-7**（见 §1.2），含接口数 47→**57（+10）**、全量测试 0 Failures/0 Errors、Q1–Q9 对账、前缀数据残留 0、凭据清理与根 plan v2.6 回写 |
| 本轮交付 | **仅本 plan 文档**。按规程 plan 未经用户批准不得写 task、不得改代码、不回写根 plan（build 完成后才回写 v2.6）；批准方式为 NotifyUser 审批或用户明确回复同意 D-0～D-14 默认口径 |
| 上游交接 | [R5 plan](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R5-student-credit-16-59-53-plan.md) §8、[R5 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R5-student-credit-16-59-53-build.md) §10（L372-L380）；根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) §8（L404-L415） |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

> 每条均给出事实/冲突证据与可执行默认口径；用户可在审批时逐条改写。编号 D-0 为固定写库安全条。

| 编号 | 决策点 | 事实 / 冲突（带文件行号或实测证据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全、备份与测试数据隔离 | R6 将对 `notification`（实测 **426 行且全部存活**）新增大量业务/取证通知，并首次向 `activity_feedback`（实测 **0 行**）写入；另会修改签到/学分/活动/爽约既有写链路的**副作用**。R5 开工前备份为 `target/r5-backup/casp_db-pre-r5-180627.sql`（206,390 B，SHA256 `0159f3f3…0f3276`）。TD-19/20（可空 `deleteTime` 入唯一键、秒级删除标记撞键）仍未关闭 | **零 DDL**：不改 `sql/create_table.sql`、不执行它（含 DROP TABLE）、不改任何现表索引/列；**零物理 DELETE/TRUNCATE**。开工先 `mysqldump --login-path=casp` 全量备份到 `target/r6-backup/casp_db-pre-r6-<HHmmss>.sql` 并记录字节数 + SHA256。测试/取证夹具一律 `R6`/`r6` + 时间戳前缀（活动标题 `R6-<TS>-…`、群发通知标题 `R6N-<TS>-…`、评价内容带 `R6-<TS>` 标记）；清理只走接口删除/MP 逻辑删除或带**主键集合 + 前缀条件**的 `UPDATE … SET deleteTime=NOW()`。受保护：`user` id=1/4/5 账号不删不改密；R2–R5 历史物理行（含 R5 活动 256/257、报名 656–658、签到 91/92、学分 121/122 等已删行与 notification 现存 426 行）**不触碰、不复活、不复用 256/257 做同键序列**（TD-20） |
| **D-1** | 通知"统一入口"的收敛方式与既有 6 个调用点是否重构 | 统一落库入口 [NotificationService.send](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/NotificationService.java#L29) 与 `sendBatch`（L42）已存在，[NotificationServiceImpl](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java#L43-L78) 已具备 null 过滤/去重/标题 256、正文 1024 截断/类型回落 system；全仓 `notificationService.send/sendBatch` 共 **6 个调用点**（报名成功/取消通知组织者/报名审核 3 处在 [ActivitySignUpServiceImpl](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java)；活动审核结果/活动取消报名人/取消组织者 3 处在 [ActivityServiceImpl](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L538-L558)），且各调用点已用私有 `registerAfterCommit` + 独立 try-catch 旁路范式 | 落库仍只允许经 `send/sendBatch`（唯一写入口，禁止业务类直接 `new Notification()` + `save`）。在 `NotificationService(Impl)` **追加**两个统一旁路方法 `sendAfterCommit(...)` / `sendBatchAfterCommit(...)`：事务同步活跃时注册 `afterCommit()` 回调提交后发送，无活跃事务时立即发送；回调与无事务分支内部统一 try-catch + `log.error` 吞异常（通知失败绝不影响主事务/主流程）。**既有 6 个调用点默认不重构**（R2/R3 已验收，零行为变更优先；它们已是统一入口的调用方，仅 afterCommit 样板重复）。R6 新增的 6 类触发点（D-2）一律走新旁路方法。备选 B（审批要求时）：把两处私有 `registerAfterCommit` 也替换为新方法，属受控重构，须全量回归并记 DV |
| **D-2** | R6 新增业务触发点的**固定范围**（防半成品/防蔓延） | 根 plan §8.3 要求把候选接入点在 R6 plan 固定；归档 M7 四类为：活动审核结果、报名审核结果、活动取消/改期、报名成功。现状：前三类与报名成功**已接入**（即上述 6 调用点），仅**活动改期未接入**；R4 签到成功/补签/作废/爽约、R5 学分发放均**未接入**通知（R5 build §10 第 2 条确认 grant 不写通知） | 本轮**新增 6 个触发点**，全部 afterCommit 旁路：① **活动改期**（`ActivityServiceImpl.editActivity` 更新成功且 `startTime/endTime` 任一变化时，接收人=该活动 `status IN (0,1,3)` 有效报名人，复刻 [cancelActivity L513-L558](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L513-L558) 的事务内快照 userId + 提交后 `sendBatchAfterCommit`，文案含旧→新时间）；② **签到成功**（`doCheckIn`，正常/迟到都算，接收=签到学生）；③ **补签成功**（`manualCheckIn`，接收=被补签学生）；④ **签到作废**（`invalidCheckIn`，接收=被作废签到的学生）；⑤ **爽约标记**（[casMarkAbsent L595-L615](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L595-L615) CAS + 名额回补均成功、`return true` 前注册，接收=该报名行学生；Job 类零改动，通知失败不影响 Job 下轮幂等）；⑥ **学分发放成功**（`grantCredit` 事务内收集本轮 `success` 明细的 userId，提交后 `sendBatchAfterCommit`，仅发给**新发放成功**者，skip/重复者不发）。**明确不做**：评价提交通知（无回复/审核流，无接收人，不预留半成品）、短信/邮件/WebSocket/站内实时推送、通知偏好/免打扰、通知管理端全站分页与全站删除、通知已读回执。`notifyType` 枚举**追加** `CHECK_IN("签到通知","checkIn")`、`CREDIT("学分通知","credit")` 两个值（列 `notifyType varchar(32)` 无 CHECK 约束，零 DDL；既有 system/activity/audit/signUp 不动；**不新增 feedback 类型**）。新增触发点 `bizType` 统一 `"activity"`、`bizId=activityId`（接收人点击直达活动；既有调用的 bizType/bizId 保持原样不动） |
| **D-3** | 通知 6 端点契约细节（含群发"成功/跳过"口径） | 归档 §5.2.7（L509-L516）给定方法/路径/入参/出参；根 plan §8.3 要求群发对不存在/已删用户的计数口径在 plan 明确。`notification` 表**无 updateTime 列**（[Notification.java L16](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/Notification.java#L16) 明确警示）；逻辑删除字段 `deleteTime` 存在 | 严格实现归档 6 端点（契约表见 §1.1-A）。要点：① 分页 DTO `NotificationQueryRequest extends PageRequest` 仅含可选 `notifyType`/`isRead`，**刻意不设 userId**，Service 强制 `userId=当前登录人`；固定 `createTime DESC, id DESC`，`sortField` 仅白名单 `createTime`（经 `SqlUtils.validSortField`，非法不拼 ORDER BY，对齐 R3/R5 wrapper 范式），pageSize ≤ 20。② `unread/count` 为 GET 无参，返回 `Long`（MP `selectCount`，序列化为字符串由全局 Jackson 处理，HTTP 用 `int(str(v))` 归一）。③ `read` 用 `IdRequest`：先查存在（含逻辑删过滤，无→40400）再判归属（非本人→**40310**，顺序同 R3 `loadAndCheckActivityOwner` 的 40400→40310）；已是 `isRead=1` 直接返回 `true` 且**保留首次 readTime 不刷新**（幂等）；未读才条件 `UPDATE … SET isRead=1,readTime=NOW() WHERE id=? AND userId=? AND isRead=0`。④ `read/all` 无 `@RequestBody`（避免零字节 body 走消息转换，R1 空 body 50000 行为本轮不改），条件 UPDATE 本人全部未读，返回 affected `Integer`。⑤ `delete` 用 **`DeleteRequest`**（归档指定，与 read 的 IdRequest 区分，二者 JSON 同构但类型不同），存在→归属（本人，否则 40310）→`removeById` 逻辑删除；重复删除/已删经 `getById` 返回 null → 40400。⑥ `send` 加 `@AuthCheck(mustRole="admin")`，`NotificationSendRequest{userIds:List<Long>, title, content, notifyType, bizType, bizId}`：`userIds` 非空、元素非 null/正数、去重后数量 **≤ 200**（新常量 `NOTIFICATION_SEND_MAX_USERS`，超限/空/title 空白→40000）；`notifyType` 非空时必须命中 `NotifyTypeEnum`（含新两值）否则 40000，空回落 system；**接收人有效性**：去重 id 经 `userService.listByIds`（`@TableLogic` 自动过滤已删）得到有效集合，仅对有效且存活用户 `sendBatch`，响应 `Integer` = **实际写入条数（成功数）**；不存在/已删 id 不插入、不报错（计入 skipped，build 用独立 SQL 验算"无效 id 0 落库、有效 id 各 1 行"并记录 `请求N=成功S+跳过K`） |
| **D-4** | 评价资格状态集裁决（核心产品口径） | 归档 §2.2.8（[L243](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L243)）："仅活动已结束（`status=3` 或 `endTime < now`）且**本人报名有效**时可提交"，但未枚举状态集；ER 注释与 M8 验收明确评价**不强制依赖签到**。代码库有两套状态口径：名额/对账 `EFFECTIVE_SIGN_UP_STATUSES = status IN (0,1,3)`（含待审核 0，见 [ActivityMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml) recount 注释 L36-L38）；签到域要求 `status=1`、学分域要求 `status=3`。状态枚举 0 待审核/1 已报名/2 已取消/3 已签到/4 爽约/5 驳回（[SignUpStatusEnum L19-L24](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/SignUpStatusEnum.java#L19-L24)） | 评价资格**默认 `status IN (1,3)`**（审核通过的已报名 + 已签到）：**排除 0 待审核**（报名尚未被组织者确认，不属于"有效报名"完成态；其占名额只是库存一致性口径，不等于参与资格）、**排除 2 已取消 / 4 爽约 / 5 驳回**（均为退出或负向状态）。不强制 `status=3`（遵守归档"不强制依赖签到"，已报名未签到但活动已结束者仍可评价）。备选 B：沿用名额口径 `IN (0,1,3)`，若审批认为待审核也应可评则改此一条，Task 锁定。**时间门槛**采用归档 OR 口径：`activity.status=3 OR activity.endTime <= now`（边界相等视为已结束，与 R4 爽约 Job 的 `endTime` 时间轴同源；不附加 30 分钟宽限，宽限只属于爽约扫描）。**校验顺序**：活动存在且未删（否则 40400）→ 时间/状态门槛（不满足→**40318**，保证 A10 对未结束活动稳定返回 40318，即使该用户无报名）→ 报名资格（无报名或状态不在 (1,3)→**40315** `SIGN_UP_INVALID_ERROR`"未报名或报名未通过"，复用既有码，不新增错误码）。资格查询取该用户该活动**未删除**报名行（唯一活跃行；若历史多行则取 id 最大的活跃行并在 build 记录，正常唯一键保证至多一条活跃） |
| **D-5** | "重复覆写 vs 40319"契约张力裁决 | 归档 §5.2.8/M8（[L522](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L522)、[L683](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L683)）要求"重复则覆写/重复提交只保留一条且内容被覆写"；而 `ErrorCode` 已定义 `40319 FEEDBACK_REPEAT_ERROR`（"请勿重复评价"）。`activity_feedback` 有唯一键 `uk_activity_user_feedback(activityId,userId,deleteTime)`（实测 `SHOW INDEX`），但 `deleteTime` 为 NULL 时不去重（TD-19，R5 D-2 已用临时表探针证实同类语义） | **沿用 R5 D-1 对 40320 的处理范式：40319 本轮"只定义不抛出"**。`addFeedback` 语义为 **upsert 覆写**，在单个 `@Transactional(rollbackFor=Exception.class)` 内：① 复用 R5 已有的 [ActivityMapper.selectIdForUpdate](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityMapper.java#L45-L55) 对 activity 主键行 `FOR UPDATE`（同一活动的并发评价串行化，不同活动不阻塞；该查询返回 id/organizerId/credit 三列，仅用其加锁）；② 锁内按 `activityId+userId+deleteTime IS NULL` 查现存评价；③ 存在→按主键条件 UPDATE 覆写 `score/content/images/studentNo/userName`（快照也刷新为本次提交时口径）+ `updateTime=NOW()`，**保留行 id 与 createTime**；不存在→INSERT；④ 兜底 catch `DuplicateKeyException`（跨实例/绕过行锁的极端并发）后**重查并转为覆写一次**，仍失败抛 `50002 CONCURRENT_ERROR`（既有码），**不向用户抛 40319**。因此正常重复提交响应 `code=0` 且返回**同一评价 id**；G7"重复只留一条且覆写"由测试用例 5/6 + Q4 验证。40319 的启用（如未来产品改为"评价后不可修改"）登记为后续可选，不在本轮 |
| **D-6** | 评价字段校验、图片规范化与快照来源 | 表 `score tinyint NULL`、`content varchar(1024)`、`images varchar(1024)`（多 URL 逗号分隔，[create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql) L225-L241 区段）；归档要求 images"落库前校验总长 ≤1024（拒绝而非静默截断）"。评价表自带 `studentNo/userName` 快照列 | 全部手写校验（不引 validation，守 B 约束）：`activityId` 非空正数；`score` 非 null 整数且 **1≤score≤5**（null/0/6/小数反序列化失败→40000，小数场景由 Jackson 或显式整数校验覆盖）；`content` trim 后按字符长度 **≤1024**（空串归一 null，超长→40000，**不截断**）；`images` 为英文逗号分隔字符串：按 `,` split → 逐项 trim → 过滤空白项 → 以英文逗号重新 join 规范化，规范化后总长度 **≤1024**（含逗号；超长→40000），空列表归一 null；不校验 URL 可达性/域名（避免引入 COS/网络依赖），单条 URL 长度不单独设限（总长已约束）。快照 `studentNo/userName`：**优先取资格报名行** `ActivitySignUp.studentNo/userName`（R3 报名时已从 user 快照），任一为空再按 `userId` 批量/单行查 `user` 兜底（对齐 R5 D-10 链路）；评价 VO 另装配 `activityTitle`（批量 IN，防 N+1） |
| **D-7** | 公开评价列表的平均分载体与评分分布 | 归档公开端点出参写 `Page<FeedbackVO>` 但说明"活动评价 + 平均分"（[L524](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L524)），标准 MP `Page` 无平均分字段；根 plan §8.5 建议套用 R5"固定顺序 + 无记录补零"到平均分/评分分布 | 新增 **`FeedbackPageVO extends Page<FeedbackVO>`**（MP Page 子类，JSON 平铺保留 records/total/current/size/pages），追加 `BigDecimal avgScore`（`ROUND(AVG(score),2)`，无评价为 `0.00`）、`Long totalCount`（=有效评价数，与 Page.total 同源）、`List<FeedbackScoreDistVO> scoreDistribution`（固定 **5→1 五档**，每项 `{score:Integer,count:Long}`，无记录档补 0，对齐 R5 `CreditTypeSummaryVO` 范式）。统计由**新建 XML** [ActivityFeedbackMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper) 两条只读 SQL 承担：`selectScoreStat(activityId)`（一条聚合返回 avgScore/totalCount，显式 `deleteTime IS NULL`）与 `selectScoreDistribution(activityId)`（`GROUP BY score`），Service 内存补零；**不做 JOIN**（DV-R4-02 防扇出）。备选 B（审批要求最小化）：砍掉 `scoreDistribution` 与 `FeedbackScoreDistVO`，仅保留 `avgScore/totalCount`，少 1 个新文件；默认保留分布（根 plan §8.5 明确推荐且 R7 看板可复用） |
| **D-8** | 评价删除权限、删除后重评与 TD-20 节奏 | 归档 §5.2.8 指定删除"本人/管理员"；唯一键含可空 deleteTime，R5 DV-R5-02 实测同秒"删除→重建→再删除"会撞秒级唯一键（TD-20） | `POST /activityFeedback/delete` 用 `DeleteRequest`：评价存在（否则 40400）→ `loginUser.id.equals(fb.userId) || userService.isAdmin(loginUser)`，不满足→**40310** → `removeById` 逻辑删除。删除后该活动公开列表/平均分/分布实时排除该行（聚合只算 `deleteTime IS NULL`）；允许本人**重新评价**（走 INSERT 新活跃行，旧行 deleteTime 非空）。集成测试若演练"评价→删除→重评→再删除"，相邻两次逻辑删除之间 `Thread.sleep(1100L)` 跨秒（沿用 R5 DV-R5-02 适配，**产品代码不加任何 sleep/后缀**）。删除不联动通知（通知无评价类型，D-2） |
| **D-9** | 自动化测试形态与新增用例规模 | R5 测试类为 `@SpringBootTest` 真实提交（类上无 `@Transactional`，保证 FOR UPDATE 跨连接互斥）+ `@AfterEach` 依赖顺序清理；R6 新增 afterCommit 触发点若测试类加事务，afterCommit 不触发 | 新增 **2 个集成测试类**（不加类级 `@Transactional`，沿用 R5 真实提交 + `@AfterEach` 清理）：`NotificationServiceTest`（预计 9 用例 N1–N9）、`ActivityFeedbackServiceTest`（预计 10 用例 F1–F10），合计 **+19 方法（估算，最终以 surefire 为准，不硬凑数字）**，全量预期 36→**约 55（54 执行 + 1 既有 skip）**。afterCommit 触发点的服务层验证在真实提交下进行；通知旁路失败隔离用"非法接收人/关闭同步"等不抛异常断言覆盖。HTTP 取证（§5.2）承担鉴权矩阵、匿名公开端点、api-docs 键数与端到端业务通知落库；不新增纯 Mockito 单测（项目现有测试均为集成/工具型，保持一致） |
| **D-10** | 零配置/零依赖与允许修改面（防蔓延硬边界） | 根 plan §8.8 与 DoD 要求不改 pom/yml/sql/启动类/拦截器；R6 无需新依赖（MP/commons-lang3/hutool/EasyExcel 均在）；新端点落在既有 `/**` 拦截链（[CorsConfig](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java) 注册 `LoginTokenInterceptor` 仅解析不拦截，`AuthInterceptor` 为 `@AuthCheck` AOP） | **禁改**：`pom.xml`、`application*.yml`、`sql/**`、`MainApplication` 启动类、拦截器/全局异常处理（零 diff，build 合规检索举证）。**允许修改 9 个既有文件**（均为追加方法/字段/调用，不改既有方法签名与状态机 SQL）：`NotificationService` + `NotificationServiceImpl`（+2 旁路方法）、`NotifyTypeEnum`（+2 枚举值）、`ActivityConstant`（+R6 常量段）、`ActivityFeedbackMapper.java`（+3 统计方法）、`ActivityServiceImpl`（仅 `editActivity` 内追加改期检测与通知注册）、`ActivityCheckInServiceImpl`（3 个写方法追加 afterCommit 通知 + 注入 NotificationService）、`ActivitySignUpServiceImpl`（`casMarkAbsent` 追加 1 处通知，已注入）、`StudentCreditServiceImpl`（`grantCredit` 收集 success ids + 通知 + 注入）。**新增 15 个文件**：主代码 13（2 Controller、2 Service+Impl 中的评价域 Service/Impl、4 DTO、3 VO（含 FeedbackPageVO/ScoreDistVO）、1 XML、+通知 VO；精确清单见 §1.1/§3）+ 测试 2。若实现中必须越界改禁改文件，立即停并走 DV + 提请用户批准 |
| **D-11** | 接口计数 47→57 与 api-docs 扣减口径 | 归档 6+4=10 个新端点；R5 经验：`/v3/api-docs` 原始 paths 键含 `/api/`（context-path 残留）与 `/api/setMenu` 两个非业务键，原始 49 扣 2 = 47 | 目标业务接口 **57**（47+10）。开工后 jar 冷启动重新归档 `target/r6-http/api-docs-before.json` 复核**开工真实基数**（若与 47 不符先查因并在 plan 增补说明，不将错就错）；收尾归档 `api-docs-after.json`，按 R5 同一扣减口径（剔除 context-path 自描述键与 `setMenu` 等非业务键，build 给出键清单 diff：新增恰好 10 个 R6 路径键、无既有键消失/路径漂移）。若 knife4j/springdoc 版本导致键形态变化，以"Controller `@PostMapping/@GetMapping` 注解数 + api-docs paths"双核对并在 build §5 独立说明 |
| **D-12** | 环境、备份与 Redis 便携实例 | 20:29 实测：MySQL **PID 8016** 监听 3306/33060、Redis **PID 5256** 监听 6379、**8101 无 LISTENING**；JDK `C:\Users\joel\.jdks\corretto-1.8.0_514` 在册；R5 便携 Redis 数据目录为 `target/r5-redis-data`（根 plan §8.7） | 直接使用存活的 MySQL/Redis，**禁止停止** MySQL(3306/33060)/Redis(6379)；若取证前 Redis 不在（机器重启场景），按 R5 方式启动 `C:\Users\joel\redis\bin\redis-server.exe` 并定向 `target/r6-redis-data`（新目录，不删 r5 目录），后台命令 id/PID 记入 build。每新 Shell 先 `export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`，用 `./mvnw.cmd`，**不跑 `mvn clean`**（保护 target/r6-http 证据）；MySQL 客户端用 `"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe" --login-path=casp --default-character-set=utf8mb4 casp_db -t -e "..."`，`--login-path` 必须为首参。备份先于任何写库动作，落 `target/r6-backup/`（不入库、不提交） |
| **D-13** | 取证产物、凭据与 git | R3–R5 规程：HTTP 原始产物放 `target/r6-http/`，日志 `target/r6-*.log`；token/登录响应/含口令请求体收尾用 DeleteFile 清除并复扫；全程不 git commit | curl 一律 `curl.exe`（不用别名），JSON body 用 `--data-binary "@file"`；用例编号 **T-CNxx（通知）/ T-CFxx（评价）**；匿名 40100 负控、普通用户访问 admin 群发 40101、越权 40310、业务错误矩阵全部留原始响应。证据目录 `target/r6-http/`、日志 `target/r6-{retest,full-test,package,jar}.log`；收尾停自建 jar 并确认 8101 释放，MySQL/Redis 保持运行；删除含 token/口令临时文件后 Grep 复扫 token 字面值 0 命中。**不做 git commit**（直至用户明确要求），不执行 `mvn clean` |
| **D-14** | 阶段文档与根 plan 回写版本 | 根 plan 当前 v2.5；规程要求 build 后按 W1–W10 回写并在 §9 追加 **v2.6** 变更行 | 批准后产出同前缀 `-task.md`（复选框初始全 `[ ]`）；Build 完成产出 `-build.md`（§0–§11，DV 编号 `DV-R6-NN`），勾选 task 全部条目，并按 [root-plan-writeback.md](file:///d:/Code/campus-activity-service-platform/.trae/skills/casp-stage-workflow/references/root-plan-writeback.md) **重新完整 Read 根 plan** 后回写十处（表头 v2.6/§2.1/§2.2/§2.3/§2.4/§3/§4 R6 小节/§7 看板/§8 改为 R7 指引/§9 变更行），回写后做一致性 grep；最终中文汇报含三件套 `computer://` 链接、门禁表、计数、DV/TD、环境状态 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标与接口契约（47 → 57，+10）

#### A. 通知域 `/notification`（M7，6 端点，对齐归档 §5.2.7）

| # | 方法/完整路径（含 `/api` context-path） | 鉴权 | 请求体/参数 | 响应 `data` | 关键错误码 |
| --- | --- | --- | --- | --- | --- |
| 1 | `POST /api/notification/list/page/vo` | 登录 | `NotificationQueryRequest{current,pageSize,sortField,sortOrder,notifyType?,isRead?}` | `Page<NotificationVO>`（强制本人，createTime↓,id↓） | 40000 分页/类型非法；40100 匿名 |
| 2 | `GET /api/notification/unread/count` | 登录 | 无 | `Long` 未读数 | 40100 |
| 3 | `POST /api/notification/read` | 登录 | `IdRequest{id}` | `Boolean true` | 40000 id 非法；40100；40310 非本人；40400 不存在 |
| 4 | `POST /api/notification/read/all` | 登录 | 无 body（Controller 不声明 @RequestBody） | `Integer` 本次已读条数 | 40100 |
| 5 | `POST /api/notification/delete` | 登录 | `DeleteRequest{id}` | `Boolean true` | 40000；40100；40310 非本人；40400 |
| 6 | `POST /api/notification/send` | **admin**（`@AuthCheck`） | `NotificationSendRequest{userIds,title,content?,notifyType?,bizType?,bizId?}` | `Integer` 实际写入成功数 | 40000 空列表/超 200/空标题/非法类型；40100；**40101** 普通用户 |

`NotificationVO` 字段：`id,userId,title,content,notifyType,notifyTypeText,bizType,bizId,isRead,readTime,createTime`（`notifyTypeText` 由 `NotifyTypeEnum.getText()` 装配，未知值回落原值；Long  id 经全局 Jackson 序列化为字符串）。

#### B. 评价域 `/activityFeedback`（M8，4 端点，对齐归档 §5.2.8）

| # | 方法/完整路径 | 鉴权 | 请求体 | 响应 `data` | 关键错误码 |
| --- | --- | --- | --- | --- | --- |
| 7 | `POST /api/activityFeedback/add` | 登录 | `FeedbackAddRequest{activityId,score,content?,images?}` | `Long` 评价 id（覆写时为原 id） | 40000 校验；40100；**40318** 活动未结束；**40315** 无有效报名；40400 活动不存在；50002 并发兜底 |
| 8 | `POST /api/activityFeedback/my/list/page/vo` | 登录 | `FeedbackQueryRequest{current,pageSize,sortField,sortOrder,activityId?}` | `Page<FeedbackVO>`（强制本人） | 40000；40100 |
| 9 | `POST /api/activityFeedback/list/page/vo` | **公开**（Controller 不调 getLoginUser，匿名可访问） | `FeedbackQueryRequest{activityId(必填),current,pageSize,…}` | **`FeedbackPageVO extends Page<FeedbackVO>`**：分页记录 + `avgScore/totalCount/scoreDistribution` | 40000 缺 activityId/分页非法 |
| 10 | `POST /api/activityFeedback/delete` | 登录 + 本人或 admin | `DeleteRequest{id}` | `Boolean true` | 40000；40100；40310 他人评价且非 admin；40400 |

`FeedbackVO` 字段：`id,activityId,userId,studentNo,userName,score,content,images,imageList(List<String>),activityTitle,createTime,updateTime`（`imageList` 由 `images` 按逗号拆分，空为 `Collections.emptyList()`；`activityTitle` 批量 IN 装配，活动已删/缺失时为 null，不抛错）。

#### C. 内部能力（无新端点）

- `NotificationService` 追加 `sendAfterCommit` / `sendBatchAfterCommit`（D-1）；`NotifyTypeEnum` +`checkIn`/`credit`（D-2）。
- 6 类业务通知接入（D-2 矩阵），全部旁路 afterCommit，不改任何既有状态机 SQL/名额逻辑。
- `ActivityFeedbackMapper` + XML：`selectScoreStat` / `selectScoreDistribution`（D-7），另复用 MP `BaseMapper` 与 `selectIdForUpdate`。

### 1.2 G7 出口判据（全部可测，build 逐条留证）

| 编号 | 判据 | 证据形式（测试方法 / T-Cxx / SQL） |
| --- | --- | --- |
| **G7-1** | 通知 6 端点功能正确：本人分页强制隔离且倒序；未读数随发送/已读/删除正确增减；单读写 readTime 且重复读幂等；全部已读返回数=未读 affected 且清零；删除后列表/未读排除；群发成功数=有效接收人数、无效 id 0 落库 | `NotificationServiceTest` N1–N8；T-CN01–T-CN11；Q1–Q3、Q8；api-docs 新增 6 键 |
| **G7-2** | 关键业务节点必发通知且旁路可靠：活动改期、签到成功、补签、作废、爽约、学分发放成功 6 类触发后通知表有且仅有正确接收人/类型/bizId 的记录；通知异常不回滚主事务（主表状态/名额/学分照常提交） | N9 + T-CN11 端到端链路；Q7；代码审查 afterCommit/try-catch；爽约/学分既有全量测试保持绿 |
| **G7-3** | 评价门槛：未结束活动（endTime 未来且 status≠3）提交稳定返回 **40318**（A10）；资格矩阵无报名/0/2/4/5 → 40315、1/3 放行；score 越界、content/images 超长、缺 activityId、公开列表缺 activityId → 40000 | `ActivityFeedbackServiceTest` F2–F4；T-CF01/02/05/00；错误码响应原文 |
| **G7-4** | 重复提交只留一条且内容被覆写：同 userId+activityId 两次 add 返回**同一 id**、有效行=1、score/content/images/快照被覆写、createTime 保留/updateTime 刷新；2 线程并发双提交后有效行仍=1；40319 全程不出现 | F5/F6；T-CF04；Q4 `HAVING COUNT(*)>1` Empty；DuplicateKey 兜底代码审查 |
| **G7-5** | 公开评价列表可匿名访问、必须带 activityId；分页/排序白名单/pageSize≤20；`avgScore`（ROUND 2 位）与五档分布和独立 SQL 逐值一致、无评价补零；我的列表强制本人；删除本人/admin 放行、他人 40310；删除后平均分下降且可跨秒重评 | F7–F10；T-CF00/06/07/08；Q5/Q6 标量聚合比对 |
| **G7-6** | 工程门禁：全量 `mvn test` **0 Failures / 0 Errors**（Skipped 仅既有 CosManagerTest 并说明）；`mvn package -DskipTests` 成功；jar 冷启动 Started + `/v3/api-docs` 业务键 **57**（新增恰好 10）；Q1–Q9 对账通过；前缀夹具逻辑清理后残留 0、物理行保留；合规检索禁改文件零 diff；token/口令文件清除复扫 0；自建 jar 停止、8101 释放、MySQL/Redis 存活 | surefire 汇总行、target/r6-package.log、api-docs-after.json、Q 系列输出、清理影响行数、git status/diff 检索、netstat |
| **G7-7** | 文档与回写：同前缀 plan/task/build 三件套齐，task 无遗漏 `[ ]`；build §0–§11 完整、DV-R6-NN 如实；根 plan 回写 **v2.6** 十处且无旧计数/旧阶段残留；中文汇报含全部链接与门禁结论 | 三文件 + 根 plan grep 自检（57/约 55/v2.6/R6 完成） |

### 1.3 明确不在本阶段范围（防蔓延）

1. **R7 审计统计**：`@OperationLog`/切面、`/operationLog/list/page`、`/dashboard/*` 概览趋势一律不做；签到补签/作废"操作人+原因"审计仍归 TD-18/R7。
2. **R8 小程序**：微信登录、`/wx/**`、session_key 等不触碰；`casp.wx.enabled` 保持 false。
3. **通知高级能力**：WebSocket/SSE/邮件/短信、已读回执给发送方、通知模板表/模板渲染、通知偏好、管理端通知全站查询/删除、通知点击已读联动业务跳转页（仅给 bizType/bizId 数据，不做前端）。
4. **评价高级能力**：评价回复/追评/点赞/举报/审核、图片文件上传本身（复用既有 `/file/upload`，本轮 images 只接收 URL 字符串）、敏感词、评分维度细分、评价导出、评价编辑独立端点（add 即覆写）。
5. **结构治理**：零 DDL，不调整 `uk_activity_user_feedback`、不处理 TD-19/20 的结构性方案（归 R9）；不启用 40319（D-5）、不新增错误码（复用 40000/40100/40101/40310/40315/40318/40400/50002）。
6. **既有代码重构**：不重构 R2–R5 已验收的 6 个通知调用点（D-1 备选 B 除外且须另行批准）；不改全局异常处理对空 body 的 50000 行为；不改 pom/yml/sql/启动类/拦截器。
7. 不 `git commit`、不 `mvn clean`、不物理删除任何行、不停止 MySQL/Redis。

---

## 2. 现状核对结论（2026-12-17 20:29–20:40 实测，事实与设计分离）

### 2.1 仓库 / Git / 文档 / 进程 / 环境

- 工作区 `d:\Code\campus-activity-service-platform`，Git Bash on Windows。`git log --oneline -3`：`3173ee8 docs: 补充 P0-03 Git 基线已完成记录`、`24a758b chore: 初始化仓库并提交 P0 工程基线（P0-01~P0-18）`（仅 2 提交，与 R5 收尾一致）。`git status --short | wc -l` = **78**（20:29；含 R1–R5 累计未提交 M/?? 与历史 ` D build.md` 根模板删除态——该删除态 R4 前就存在，**不恢复、不提交**；R6 plan 落盘后该计数 +1 为未跟踪文档，属预期）。
- [doc/2026-12-17/](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/) 实测有 **12 个 `R*` 文件**＝R2/R3/R4/R5 各三件套；**无任何 R6 文件**（20:38 `ls | grep ^R6` → NO_R6_YET）。
- 端口（20:29 `netstat`）：**3306、33060 LISTENING PID 8016（MySQL 8.0.46）**、**6379 LISTENING PID 5256（R5 便携 Redis 5.0.14.1，数据目录 `target/r5-redis-data`）**、**8101 无 LISTENING**（R5 jar 已停，无残留）。
- JDK：`C:\Users\joel\.jdks\corretto-1.8.0_514`（另有 corretto-21/temurin-24/25 在册但本项目固定 Java 8）；新 shell 必须显式 `export JAVA_HOME`（环境不持久，R3/R4 踩过）。构建用 `./mvnw.cmd`；MySQL CLI 绝对路径 + `--login-path=casp`（加密登录路径已由 A9/TD-13 建立，可用）。
- 应用配置：[application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml) L53-L55 `port: 8101` + `context-path: /api`；L100-L109 knife4j enable + 扫描 `com.yupi.springbootinit.controller`；`casp.wx.enabled=false`（L112-L114）、token-ttl 604800（L116）。`map-underscore-to-camel-case: false`、全局逻辑删除字段 `deleteTime` + `logic-delete-value: "now()"`（R5 plan §2.2 已核对，本轮沿用，**列名一律驼峰**）。

### 2.2 库表与数据实测（SHOW INDEX / COUNT / 种子行）

**`notification`（现存 426 行，全部未逻辑删除）**——真实 `SHOW CREATE TABLE`/`SHOW INDEX` 与 [create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql) 及 [Notification.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/Notification.java) 三方一致：

| 项 | 实测 |
| --- | --- |
| 行数 | `COUNT(*)=426`；`SUM(deleteTime IS NULL)=426`（无逻辑删除行；R6 为首个清理通知的阶段，**只按本轮 id/前缀圈定，不按 userId=4/5 删全量**） |
| 索引 | `PRIMARY(id)`；`KEY idx_user_read(userId,isRead)`（注释"按用户拉取未读消息"）；`KEY idx_createTime(createTime)`。**无唯一键** |
| 特殊列 | **无 `updateTime` 列**（实体 L16 警示）；有 `createTime`、`readTime`、`deleteTime`；`isRead` 默认 0；`notifyType` 为 varchar(32) 无 CHECK/外键 |

**`activity_feedback`（实测 0 行，R6 首次写入）**：

| 项 | 实测 |
| --- | --- |
| 行数 | `COUNT(*)=0`；`SUM(deleteTime IS NULL)` 为 NULL（空集，批处理无输出，取证用 `SELECT COUNT(*)` 包子查询） |
| 索引 | `PRIMARY(id)`；**UNIQUE `uk_activity_user_feedback(activityId,userId,deleteTime)`**（注释"同一活动同一用户仅一条有效评价"，NULL deleteTime 不去重＝TD-19）；`KEY idx_activityId(activityId)`；`KEY idx_userId(userId)` |
| 列 | 与 [ActivityFeedback.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivityFeedback.java) 一一对应：`id,activityId,userId,studentNo,userName,score(tinyint),content varchar(1024),images varchar(1024),createTime,updateTime,deleteTime`（含 updateTime，与 notification 不同） |

**种子账号/活动实测（20:31）**：`user` id=1 `admin/超级管理员/admin/alive=1`（studentNo `000000`）、id=4 `r2stu01/R3学生甲/user/alive`（学号 R3S01）、id=5 `r2stu02/R3学生乙/user/alive`（R3S02）。活动表标题列名是 **`activityTitle` 不是 `title`**（本轮核对时 `SELECT title` 实测报 `ERROR 1054 Unknown column 'title'`，再次印证驼峰列名；Task/Build 所有手写 SQL 必须用真实驼峰列名）。R5 夹具活动 id=256/257 等均已逻辑删除物理保留（根 plan §8.6），本轮新建 `R6-<TS>-` 活动，不复用。

### 2.3 既有代码盘点（可复用资产与精确落点）

**通知域（P0 骨架 + R2 最小写入，无 Controller/DTO/VO）**：

- [Notification.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/Notification.java)：实体齐备（含 `@TableLogic deleteTime`、`@TableId(AUTO)`），**不改**。
- [NotificationService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/NotificationService.java) / [NotificationServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java)：`send` 返回 Long（L43-L55，userId/title 校验 + save + 失败抛 50000）、`sendBatch` 返回 int（L57-L78，空集合→0、null 过滤 + distinct + saveBatch）；私有 `buildNotification`（L83-L94，默认 isRead=0、notifyType 空回落 system）与 `truncate`（L99-L104，256/1024 截断）；类已有 `@Slf4j`。R6 追加查询/已读/删除/群发编排与两个 afterCommit 旁路方法。
- [NotificationMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/NotificationMapper.java)：仅 `extends BaseMapper`，**无需 XML**（单表 Wrapper/UpdateWrapper 足够）。
- [NotifyTypeEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/NotifyTypeEnum.java)：现有 `SYSTEM/ACTIVITY/AUDIT/SIGN_UP` 四值 + `getValues()/getEnumByValue()`，R6 追加 CHECK_IN/CREDIT。
- 6 个既有调用点（Grep `notificationService\.(send|sendBatch)` 实测）：[ActivitySignUpServiceImpl](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) 报名成功（约 L210）、取消通知组织者（约 L258）、报名审核结果（约 L340）；[ActivityServiceImpl](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java) 活动审核结果（约 L492）、活动取消报名人 `sendBatch`（[L542](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L542)）、取消组织者单条（[L551](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L551)）。

**评价域（仅实体 + 空 Mapper，无 Service/Controller/DTO/VO/XML）**：

- [ActivityFeedback.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivityFeedback.java)：实体齐备不改；[ActivityFeedbackMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityFeedbackMapper.java) 仅 `extends BaseMapper<ActivityFeedback>`，R6 追加 2–3 个统计方法并**新建第五个 XML** `src/main/resources/mapper/ActivityFeedbackMapper.xml`。

**直接对齐的 R3–R5 范式（编码时逐个 Read 对照，不凭记忆行号）**：

- Controller 薄封装 + `@AuthCheck` + `HttpServletRequest` 取登录用户：[StudentCreditController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/StudentCreditController.java)（最新，含 admin 端点、分页、导出响应头）；行级权限在 Service 用 `userService.isAdmin(loginUser)`（[UserService.java L71](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java#L71)）与 `loginUser.getId().equals(...)`。
- 分页 wrapper/批量 IN 装配/分页上限：R3 `ActivitySignUpServiceImpl#doPage/buildSignUpVOList/buildSignUpQueryWrapper/validatePageRequest`；R5 `StudentCreditServiceImpl`（固定枚举顺序补零汇总、`selectIdForUpdate` 行锁 + 锁内判重 + catch DuplicateKey 三层幂等，[grantCredit L105-L239](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/StudentCreditServiceImpl.java#L105)）。
- afterCommit 旁路范本：[ActivityServiceImpl#cancelActivity L513-L558](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L513-L558)（事务内 `selectList` 快照 `userId`（`.select("userId")` + `EFFECTIVE_SIGN_UP_STATUSES`）→ `registerAfterCommit(() -> { try{sendBatch}catch{log.error} … })`，多接收人/发起人通知相互隔离）；同类私有 `registerAfterCommit` 在 ActivitySignUpServiceImpl 亦有一份。
- 待接入写方法签名（均已确认存在与事务边界）：`ActivityCheckInServiceImpl#doCheckIn(CheckInRequest,User,String ip)`（L125-L127 `@Transactional`）、`#manualCheckIn(ManualCheckInRequest,User,String)`（L192-L194）、`#invalidCheckIn(IdRequest,User)`（L312-L314）；`ActivitySignUpServiceImpl#casMarkAbsent(Long)`（[L595-L615](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L595-L615)，`@Transactional`，CAS 1 行 + decrease 名额 1 行后 return true）；`StudentCreditServiceImpl#grantCredit(CreditGrantRequest,User)`（L105-L107）；`ActivityServiceImpl#editActivity(ActivityEditRequest,User)`（L179 起；`ActivityEditRequest extends ActivityAddRequest`，含 startTime/endTime/activityTitle/location 等整表单字段）。
- 活动行锁可直接复用 [ActivityMapper.selectIdForUpdate](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityMapper.java#L45-L55)（R5 已建 XML，`FOR UPDATE`，仅填充 id/organizerId/credit）。
- 通用模型：[PageRequest](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/PageRequest.java)（current/pageSize/sortField/sortOrder）、[IdRequest](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/IdRequest.java)、[DeleteRequest](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/DeleteRequest.java)（id）、[ErrorCode](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/ErrorCode.java)（**40318 `FEEDBACK_CLOSED_ERROR`、40319 `FEEDBACK_REPEAT_ERROR` 均已存在**；40000/40100/40101/40310/40315/40400/50002 齐备）。
- 常量：[ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) 已有 `MAX_PAGE_SIZE=20`、`ADMIN_MAX_PAGE_SIZE=100`、`EFFECTIVE_SIGN_UP_STATUSES`（=0,1,3）、R4/R5 分段；R6 追加 `// ==== R6 通知与评价（M7/M8/G7） ====` 段。
- 鉴权链：[LoginTokenInterceptor](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/LoginTokenInterceptor.java) 注册于 `/**` 仅解析 token 写 UserContext 不拦截；`@AuthCheck` 由 AuthInterceptor AOP 处理 admin 角色（不满足→40101）；新 `/notification/**`、`/activityFeedback/**` 路径自动覆盖，**无需改拦截器/配置**。
- 测试范本：[StudentCreditServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/StudentCreditServiceTest.java)（`@SpringBootTest(properties="casp.checkin.absent-job-cron=0 0 3 1 1 *")`、真实夹具经 Service 创建、条件 UPDATE 构造状态、`@AfterEach` 按 学分→报名→活动→用户 顺序 MP 逻辑删除）；R4 `ActivityCheckInServiceTest` 为时间窗/SQL 构造范本。
- 现有测试类 11 个（`src/test/...` 下 MainApplicationTests + cache/manager×3 + mapper×1 + service×5（Category/CheckIn/SignUpConcurrency/SignUp/StudentCredit/User）+ utils），R6 新增 2 个 service 测试类。

### 2.4 上游交接逐条接收裁决

**根 plan §8 八条**：① 新时间戳三件套 + 开工备份 → **接收**（时间戳 20-38-52，D-0/D-12）；② 47→57 与 6+4 端点契约 → **接收并细化**（§1.1 两表，群发计数 D-3、公开平均分载体 D-7）；③ 统一入口 + afterCommit 事务边界 + 群发口径 → **接收**（D-1/D-3，新增 2 个统一旁路方法，既有 6 点不重构）；④ 评价资格与 40319 张力裁决 → **接收并定稿**（资格 `IN (1,3)` D-4、40319 只定义不抛出 + 行锁覆写 D-5）；⑤ 可复用资产/避雷（固定补零、三层幂等、显式 deleteTime XML、防 JOIN 扇出、分页≤20、Long→String、空 body 50000 不改）→ **全部接收**（D-5/D-7、§3/§4）；⑥ 账号 id=1/4/5 与勿复用 256/257、新前缀 r6/R6、零 DDL/零物理删除 → **接收**（D-0）；⑦ 环境 PID 8016/5256、禁停 MySQL/Redis、新 shell JAVA_HOME、mysql 全路径 --login-path → **接收**（D-12，20:29 已复核存活）；⑧ TD-17/18/19/20 与 G7 不过不进 R7、零 DDL/零物理删除/不 clean/不 commit、build 后 W1–W10 回写 v2.6 → **接收**（D-10/D-14，TD-19/20 对评价唯一键的同类风险已在 D-5/D-8 给应用层规避，结构治理仍归 R9）。

**R5 build §10 七条**：接口基数先重新归档复核（D-11）；R5 未接通知、学分通知放 afterCommit（D-2⑥）；汇总补零/行锁幂等可复用（D-5/D-7）；id=4/5 可用、勿复用 256/257 与 TD-20 跨秒（D-0/D-8）；TD 排期 R9（D-10）；环境与 Redis 重启注意（D-12）；合规红线与 40320/40319 登记制度（D-5：40319 同 40320"只定义不抛出"）。**全部接收，无冲突**。

---

## 3. 技术方案（按子域）

### 3.1 通知域设计

**数据访问**：不建 XML。`NotificationQueryRequest` → `QueryWrapper<Notification>`：`eq("userId", loginUser.getId())`（强制）、可选 `eq("notifyType", …)`（先经枚举校验）、可选 `eq("isRead", …)`（仅 0/1）、`orderByDesc("createTime").orderByDesc("id")`（或白名单 sortField 经 `SqlUtils.validSortField` 后使用，默认双倒序）；MP 逻辑删除自动追加 `deleteTime IS NULL`。未读数 `selectCount` 同 wrapper（userId + isRead=0）。

**已读/删除条件更新**：一律 `UpdateWrapper`/`removeById`，禁止 `updateById` 全字段覆盖（对齐 agent §5.7）。单读先 selectById 做 40400/40310 判定，再条件 update；全部已读一条 `UpdateWrapper.eq(userId).eq(isRead,0).set(isRead,1).set("readTime", new Date())`（不用 `setSql("readTime=NOW()")` 也可，统一优先 `set` 参数化；时间以应用服务器为准，与 R4 时间窗口径一致），返回 `mapper.update(null, uw)` 影响行数。

**群发**：`userIds` 去重后 `userService.listByIds(distinctIds)` 取存活用户 id 集合 → 与请求集合求交；空交集返回 0（不报错，标题等基础校验仍先做）；`sendBatch(effectiveIds, …)` 落库（内部再 distinct），响应成功数。跳过数仅在 build 取证用 SQL/集合差独立验算并写入文档，不扩展响应 DTO（守归档 `Integer` 契约，不新增出参字段）。

**统一旁路方法（D-1）**：

```java
// NotificationService 追加（中文 Javadoc 写明：旁路副作用、失败吞异常、不改变主事务）
void sendAfterCommit(Long userId, String title, String content, String notifyType, String bizType, Long bizId);
void sendBatchAfterCommit(Collection<Long> userIds, String title, String content, String notifyType, String bizType, Long bizId);
```

实现要点：`if (TransactionSynchronizationManager.isSynchronizationActive()) { registerSynchronization(new TransactionSynchronization(){ @Override public void afterCommit(){ safeSend(...) } }); } else { safeSend(...); }`；`safeSend`/`safeSendBatch` 内部 try-catch(Throwable 级 Exception) 记 `log.error("通知旁路发送失败 userId={}, bizType={}, bizId={}", …, e)`，**不向外抛**。注意 afterCommit 回调执行时事务已提交，回调内 `send` 以自动提交单条写入；回调中不得依赖事务内会话/未提交状态，故所有文案所需数据（title、activityTitle、时间字符串、接收人 id 集合）必须在**注册前**于事务内取为 final 快照（对齐 cancelActivity L536-L537/L514-L522）。

### 3.2 六类业务通知接入矩阵（D-2，全部追加式修改）

| 触发点 | 文件/方法（追加位置） | 接收人 | notifyType / bizType / bizId | 文案要点（注册前拼好 final 字符串） |
| --- | --- | --- | --- | --- |
| 活动改期 | `ActivityServiceImpl#editActivity`：更新前保留旧 `startTime/endTime`，更新成功（updateById/条件 update 返回 true）后比较任一变化才注册；无变化不发 | 事务内查 `activitySignUpMapper.selectList(select userId, activityId=?, status IN EFFECTIVE_SIGN_UP_STATUSES)`（复刻 L514-L522；若该类尚未注入 signupMapper 则用既有注入的 signupService 只读方法，Task 编码时按实际依赖定，禁止循环依赖） | `activity` / `activity` / activityId | 标题`活动时间变更通知`；正文含《活动名》、旧 `yyyy-MM-dd HH:mm`→新时间、地点 |
| 签到成功 | `ActivityCheckInServiceImpl#doCheckIn`：CAS/插入成功、方法 return 前 | 签到学生本人（loginUser.id 或 signup.userId，二者一致） | `checkIn` / `activity` / activityId | `签到成功通知`：《活动名》、签到时间；迟到可在文案标注（以 doCheckIn 内已判定的迟到布尔为准，不重算） |
| 补签成功 | `manualCheckIn` 成功分支 return 前 | 被补签报名行的 userId（管理员操作时**不是**操作管理员） | `checkIn` / `activity` / activityId | `补签成功通知`：《活动名》、补签时间 |
| 签到作废 | `invalidCheckIn` 状态 CAS 成功后 | 被作废签到记录对应的 signup.userId（经 checkIn→signup 关联取，禁止发给操作人） | `checkIn` / `activity` / activityId | `签到作废通知`：《活动名》、作废后签到状态回退为已报名 |
| 爽约标记 | `ActivitySignUpServiceImpl#casMarkAbsent`：`decreased==1` 校验通过后 `return true` 前注册（[L612-L614](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java#L612-L614)） | `signUp.getUserId()`（方法 L601 已加载整行，含 activityId/userId） | `checkIn` / `activity` / `signUp.getActivityId()` | `爽约标记通知`：《活动名》（标题需查 activity 名：事务内 `activityMapper.selectById` 取 `activityTitle` 快照，查不到用"活动#id"兜底）、爽约状态与名额已释放的事实表述；仅通知，不改变 DV-R4-03 回补逻辑 |
| 学分发放 | `StudentCreditServiceImpl#grantCredit`：循环内收集**新插入成功**的 userId（skip/重复不收集），方法返回前注册 `sendBatchAfterCommit(distinctSuccessUserIds, …)` | success 明细学生集合（去重） | `credit` / `activity` / request.activityId | `学分发放通知`：《活动名》、本次成功人数/总学分（取返回 VO 的 success/totalCredit 等同源值，注册前生成）；全 skip（success=0）时**不注册/不发送** |

约束：每个接入点只在**主操作确认成功后**注册（CAS rows=1、save/update 成功、学分 success 非空）；注册动作本身在事务内、发送在 afterCommit；不新增 `@Transactional` 到 Job；不修改任何既有 SQL/Wrapper 的状态条件。

### 3.3 评价域设计

**Service 接口** `ActivityFeedbackService extends IService<ActivityFeedback>`，方法：

- `Long addFeedback(FeedbackAddRequest req, User loginUser)`；
- `Page<FeedbackVO> listMyFeedbackVOPage(FeedbackQueryRequest req, User loginUser)`；
- `FeedbackPageVO listFeedbackVOPage(FeedbackQueryRequest req)`（公开，无登录参数）；
- `Boolean deleteFeedback(DeleteRequest req, User loginUser)`；
- 内部 `validFeedbackAddRequest` / `validateFeedbackQueryRequest` / `buildFeedbackVOPage` / `loadEligibleSignUp(activityId,userId)` 等私有校验装配（对齐项目 validXxx 风格）。

**addFeedback 流程（D-4/D-5/D-6）**：

1. 基础校验：loginUser/id 非空（否则 40100）；activityId 正数、score 1–5、content/images 长度与规范化（非法 40000，ThrowUtils + 中文消息）。
2. `activity = activityService.getById(activityId)`（或 activityMapper.selectById）；null → 40400"活动不存在或已删除"。
3. 时间门槛：`boolean ended = ActivityStatusEnum.FINISHED.getValue().equals(activity.getStatus()) || (activity.getEndTime()!=null && !activity.getEndTime().after(now))`；不满足 → 40318（消息用 ErrorCode 既存中文或 ThrowUtils 第三参覆盖为"活动未结束，暂不可评价"）。
4. 资格：查 `ActivitySignUp` 活跃行 `eq(activityId).eq(userId)`（MP 自动 deleteTime IS NULL，按 id desc 取首行）；`signup==null || !FEEDBACK_ELIGIBLE_STATUSES.contains(signup.getStatus())`（新常量 `List<Integer> FEEDBACK_ELIGIBLE_SIGN_UP_STATUSES = immutableList(1,3)`）→ 40315"未报名或报名未通过，暂不可评价"。
5. `activityMapper.selectIdForUpdate(activityId)` 加行锁（返回 null 理论上与步骤 2 矛盾，null 时抛 50002 重试提示，不继续写）。
6. 快照：studentNo/userName 优先 signup 行，空白则 `userService.getById(userId)` 兜底（仍 null 允许落 null，列可空）。
7. 锁内查现存反馈 `activityFeedbackMapper.selectOne(eq activityId,eq userId)`（MP 过滤删除；多于 1 条属 TD-19 异常态，取 id 最大并 log.error，不新增清理）；存在→构造 `UpdateWrapper` 按 id 覆写 score/content/images/studentNo/userName + `setSql("updateTime=NOW()")`（或 set updateTime new Date()），`rows==1` 后返回该 id；不存在→`new ActivityFeedback()` insert（createTime/updateTime 由 MP 自动填充或 DB 默认——以 R3–R5 实体实际填充范式为准；若项目无 MetaObjectHandler 则依赖 DB DEFAULT CURRENT_TIMESTAMP），返回新 id。
8. insert 捕获 `org.springframework.dao.DuplicateKeyException`：重查活跃行→走步骤 7 覆写；覆写也失败/仍无行→抛 `ErrorCode.CONCURRENT_ERROR`（50002，"操作冲突，请重试"）。**不抛 40319**。
9. 方法标注 `@Transactional(rollbackFor = Exception.class)`（行锁与覆写/插入需原子；本方法单评价写 + 锁，符合多写/锁事务要求）。

**查询与装配**：

- 我的：wrapper 强制 userId；可选 activityId；默认 createTime↓/id↓；分页 ≤20；`buildFeedbackVOList`：收集 activityIds 一次 `activityService.listByIds` 建 map（活动被逻辑删时 map 缺失→activityTitle=null），逐行 copy 属性 + `images→imageList` 拆分。
- 公开：`feedbackQuery.getActivityId()` 必填（null/≤0 → 40000"活动 id 不能为空"，**公开端点禁止全表分页**）；wrapper 仅 activityId；分页/排序同上；查 Page 后装配 VO；再调 `selectScoreStat(activityId)`（无行返回 `{avgScore:0.00,totalCount:0}`，XML 用 `IFNULL(ROUND(AVG(score),2),0)` 与 `COUNT(*)` 保证恒一行）与 `selectScoreDistribution`（返回有评分的档），Service 以 `[5,4,3,2,1]` 固定顺序补零构造 `FeedbackScoreDistVO` 列表；`FeedbackPageVO` 复制 MP Page 的 records/total/current/size/pages（建议 `new FeedbackPageVO(current,size)` 后 setRecords/setTotal，或 BeanUtil.copyProperties 后再 set 扩展字段；Task 编码对照 MP 3.5.2 Page API 选编译通过的最简方式）。
- 删除：D-8 权限顺序 40400→40310→removeById。

**XML（`src/main/resources/mapper/ActivityFeedbackMapper.xml`，namespace 对应 Mapper）**：

```xml
<!-- 统计恒返回一行：无评价时 avgScore=0.00,totalCount=0；显式 deleteTime IS NULL；只用 #{} -->
<select id="selectScoreStat" resultType="com.yupi.springbootinit.model.vo.FeedbackScoreStatVO">
  SELECT IFNULL(ROUND(AVG(score), 2), 0) AS avgScore,
         COUNT(*) AS totalCount
  FROM activity_feedback
  WHERE activityId = #{activityId} AND deleteTime IS NULL
</select>

<select id="selectScoreDistribution" resultType="com.yupi.springbootinit.model.vo.FeedbackScoreDistVO">
  SELECT score AS score, COUNT(*) AS count
  FROM activity_feedback
  WHERE activityId = #{activityId} AND deleteTime IS NULL
  GROUP BY score
</select>
```

> 是否新增内部 `FeedbackScoreStatVO`（avgScore/totalCount 两字段）作为 Mapper 返回载体，Task 阶段二选一：新建该 VO（+1 文件，最清晰）或复用 `FeedbackPageVO` 承接（不优雅）。**默认新增 `FeedbackScoreStatVO`**，则主代码新增文件数由 13 调整为 **14**（总新增 16 含 2 测试）；最终以 build §1 实际清单为准并回写计数，plan 阶段如实标注此可变项。XML 中 `count` 列映射到 `Long count`（避免与 SQL 关键字歧义，别名可用 `cnt` 并在 VO 用 `cnt`/或保持 count + 驼峰映射关闭下显式 resultMap；Task 以编译+真实 SQL 验证为准，优先 `COUNT(*) AS cnt` + `FeedbackScoreDistVO{score,count}` 用 `@Results` 或别名 `count` 实测映射——`map-underscore-to-camel-case:false` 不影响同名下划线单词 `count`）。

### 3.4 事务、并发与一致性边界

- 通知：注册在主事务内、发送在 afterCommit（D-1/D-2）；无事务上下文的调用（如未来 Job 外手动触发）走立即发送 + 内部吞异常。通知表无跨表一致性要求，允许旁路最终一致；不做"本地消息表"（超范围）。
- 评价：activity 行锁串行同活动评价 + 锁内查改 + DuplicateKey 兜底（D-5）；评价与名额/签到/学分**无写联动**（评价不改变任何活动/报名状态、不占名额、不发学分），故无需名额 SQL。
- 删除均为逻辑删除，唯一键行为受 TD-19/20 约束（D-8 跨秒测试），本轮零 DDL 不做结构修复。

### 3.5 错误码矩阵（本轮实际可能抛出）

| 场景 | code | 枚举/来源 |
| --- | --- | --- |
| 未登录访问 6 个登录端点 + add/my/delete（共 9 个需登录端点；公开 list 除外） | 40100 | NOT_LOGIN_ERROR |
| 普通用户调 `/notification/send` | 40101 | NO_AUTH_ERROR（@AuthCheck） |
| 通知 read/delete 他人通知；删除他人评价且非 admin | 40310 | NOT_OWNER_ERROR |
| 评价时无报名/状态 0,2,4,5 | 40315 | SIGN_UP_INVALID_ERROR |
| 未结束活动提交评价 | 40318 | FEEDBACK_CLOSED_ERROR |
| 通知/评价/活动不存在或已逻辑删 | 40400 | NOT_FOUND_ERROR |
| 参数校验（id/score/长度/分页/空群发/超 200/非法 notifyType/公开列表缺 activityId） | 40000 | PARAMS_ERROR |
| 并发覆写兜底彻底失败 | 50002 | CONCURRENT_ERROR |
| 通知写入 save 失败（极少） | 50000 | OPERATION_ERROR（既有 send 行为） |
| 零字节 body 打在带 @RequestBody 端点（R1 既有全局行为，本轮不改） | 50000 | GlobalExceptionHandler |
| **40319** | — | **只定义不抛出（D-5）**，build 合规检索确认无 `throw new BusinessException(FEEDBACK_REPEAT_ERROR` |

---

## 4. 数据、一致性与清理方案

### 4.1 写表清单（零 DDL）

- `notification`：6 端点的读/条件 update（isRead/readTime/deleteTime）/insert（send、sendBatch）；6 类业务旁路 insert。全部经 MP/`#{}`，不手写物理删除。
- `activity_feedback`：insert/覆写 update/逻辑 delete/只读聚合。
- 既有表的**旁路读 + 既有写**：editActivity/doCheckIn/manualCheckIn/invalidCheckIn/casMarkAbsent/grantCredit 的原有写库行为完全不变，仅在成功后追加通知；不新增对 activity/activity_sign_up/activity_check_in/student_credit_record 的写 SQL。
- 备份：`target/r6-backup/casp_db-pre-r6-<HHmmss>.sql`（`mysqldump --login-path=casp --single-transaction --routines --events --default-character-set=utf8mb4 casp_db`，记录大小/SHA256）。

### 4.2 对账 Q1–Q9（显式 `deleteTime IS NULL`；避免 JOIN 扇出，用标量子查询/分批 IN）

```sql
-- Q1 某学生未读数与接口 /notification/unread/count 一致（:uid 用 id=4 夹具）
SELECT COUNT(*) AS unread_cnt FROM notification
WHERE userId = 4 AND isRead = 0 AND deleteTime IS NULL;

-- Q2 单读后状态：目标通知 isRead=1 且 readTime 非空（:nid）
SELECT id,isRead,readTime FROM notification WHERE id = :nid;

-- Q3 群发：按 R6 标题前缀统计落库数（应=响应成功数；无效 id 不在内）
SELECT COUNT(*) AS sent_cnt, COUNT(DISTINCT userId) AS distinct_users
FROM notification WHERE title LIKE 'R6N-<TS>-%' AND deleteTime IS NULL;
-- 无效用户 id（如 999999xxx）落库数必须 0：
SELECT COUNT(*) AS invalid_rows FROM notification WHERE userId = :fakeUid AND title LIKE 'R6N-<TS>-%';

-- Q4 评价同一活动+用户无多条活跃（G7-4，必须 Empty）
SELECT activityId,userId,COUNT(*) AS c FROM activity_feedback
WHERE deleteTime IS NULL GROUP BY activityId,userId HAVING COUNT(*) > 1;

-- Q5 平均分/总数独立验算（:aid 为 R6 活动），与 FeedbackPageVO.avgScore/totalCount 逐值一致
SELECT ROUND(AVG(score),2) AS avg_score, COUNT(*) AS cnt,
       SUM(score=5) s5, SUM(score=4) s4, SUM(score=3) s3, SUM(score=2) s2, SUM(score=1) s1
FROM activity_feedback WHERE activityId = :aid AND deleteTime IS NULL;

-- Q6 评分分布 GROUP BY 直查（与 scoreDistribution 非零档一致，补零档由应用补）
SELECT score, COUNT(*) AS cnt FROM activity_feedback
WHERE activityId = :aid AND deleteTime IS NULL GROUP BY score ORDER BY score DESC;

-- Q7 业务触发通知核对：按 R6 活动 id 集合统计各 notifyType 条数（改期/签到/补签/作废/爽约/学分）
SELECT notifyType, bizType, COUNT(*) AS c FROM notification
WHERE bizType='activity' AND bizId IN (:r6ActivityIds) AND deleteTime IS NULL
GROUP BY notifyType,bizType ORDER BY notifyType;
-- 爽约通知接收人必须是报名学生而非操作人（:signUpId）
SELECT n.userId AS notif_user, s.userId AS signup_user, n.notifyType, n.title
FROM notification n JOIN activity_sign_up s ON n.bizId = s.activityId
WHERE n.notifyType='checkIn' AND n.title LIKE '%爽约%' AND s.id = :signUpId AND n.deleteTime IS NULL;
-- 注：Q7 这条 JOIN 仅用于只读取证且经 signup 主键限定，不用于生产代码；生产装配仍禁 JOIN 扇出。

-- Q8 清理后残留扫描（期望均为 0；用 COUNT 包子查询保证有输出）
SELECT
 (SELECT COUNT(*) FROM notification WHERE (title LIKE 'R6N-<TS>-%' OR content LIKE '%R6-<TS>%') AND deleteTime IS NULL) AS notif_left,
 (SELECT COUNT(*) FROM activity_feedback WHERE content LIKE '%R6-<TS>%' AND deleteTime IS NULL) AS fb_left,
 (SELECT COUNT(*) FROM activity WHERE activityTitle LIKE 'R6-<TS>-%' AND deleteTime IS NULL) AS act_left,
 (SELECT COUNT(*) FROM activity_sign_up WHERE id IN (:r6SignUpIds) AND deleteTime IS NULL) AS signup_left;

-- Q9 既有数据未被误伤：R6 开工基线 426 条 notification 中不属于本轮 id 集合的行仍存活
SELECT COUNT(*) AS preexisting_alive FROM notification
WHERE id NOT IN (:r6NotifIds) AND deleteTime IS NULL;  -- 期望 >=426（本轮新增另计），且开工前 426 个 id 全部仍 alive
```

> 所有 `:xxx`/`<TS>` 在 Build 时替换为当轮实测值；批处理空结果用 `SELECT COUNT(*)` 包裹留证（R5 经验）。

### 4.3 清理方案（顺序与通道）

1. **先 SELECT 计数**记录每类待清理 id 集合：通知 `id` 集合（标题 `R6N-<TS>-%` 群发 + 本轮业务通知按 `bizId IN (R6 活动 ids)` 与创建时间/接收人圈定，**只删本轮产生的 id**，绝不可按 userId=4/5 全删）、评价 `id` 集合（本轮活动 ids 或 content 前缀）、学分/签到/报名/活动沿用 R5 顺序（若 HTTP/集成夹具经 Service 产生）。
2. **清理顺序**（依赖逆序）：notification → activity_feedback → student_credit_record → activity_check_in → activity_sign_up → activity → 临时 user（本轮默认不新建用户；若 N8 需要"已删用户"用例，可临时建 1 个 R6 用户并在最后清理）。
3. **通道**：优先调对应 DELETE 接口（T-CN09/T-CF08 本身取证）与测试 `@AfterEach` 的 MP 逻辑删除；无法经接口覆盖的夹具行用 `UPDATE 表 SET deleteTime=NOW() WHERE id IN (...) AND deleteTime IS NULL`（**主键 + 前缀双条件**，先 SELECT 同条件计数、记录 affected rows）。严禁无 WHERE/仅时间范围的大更新。
4. 清理后跑 Q8/Q9 与各表残留扫描（期望 0；Q9 证明历史 426 行未误伤）；物理行全部保留，build §7 记录每表 affected 与终态。

---

## 5. 测试与 HTTP 取证计划

### 5.1 新增集成测试（D-9，约 +19，以 surefire 为准）

**`NotificationServiceTest`（预计 N1–N9）**

- N1 send/sendBatch：落库默认值（isRead=0、type 回落 system）、null 过滤/distinct/返回数、超长标题截断不报错（既有行为回归）。
- N2 旁路方法：无活跃事务时 `sendAfterCommit` 立即落库；`sendBatchAfterCommit` 空集合安全；构造会导致 send 抛错的参数（如 null userId 经 safe 包装）时**旁路方法不向外抛**（验证失败隔离）。
- N3 我的分页：强制本人（插入他人通知不可见）、notifyType/isRead 过滤、createTime/id 倒序、notifyTypeText 装配、pageSize>20 被收敛/拒绝口径与既有 validatePageRequest 一致。
- N4 未读数：发送 +1（批量按人数）、单读后 -1、全部已读后 0、删除未读后 -1。
- N5 单读：成功写 isRead/readTime；重复读返回 true 且 readTime 不变；不存在 id→40400；他人通知→40310 且 readTime 不变。
- N6 全部已读：仅影响本人未读（造他人未读不变）、返回数=前置未读数、二次调用返回 0。
- N7 删除：本人逻辑删后分页/未读均排除、getById null；他人→40310；重复删→40400。
- N8 群发口径：admin Service 层直接调 `notificationController`/service 群发编排（或 HTTP 覆盖 40101，测试覆盖 service 计数）：3 个有效 id + 1 个不存在 id + 1 个重复 → 成功数=3（去重后有效）、无效 0 落库；空 userIds/title 空白/超 200/非法 notifyType → 40000。
- N9 业务触发旁路（真实提交）：选 `manualCheckIn`（或 doCheckIn）与 `grantCredit` 两条链路端到端跑通，断言通知表出现对应 `checkIn`/`credit` 记录且接收人正确；其余改期/作废/爽约由 HTTP 取证 T-CN11 与既有测试回归承担（避免单测类过重；此边界在 build §9.3 声明）。

**`ActivityFeedbackServiceTest`（预计 F1–F10）**

- F1 成功提交（status=1 与 status=3 各一活动）：落库字段与快照（studentNo/userName 来自报名行）、返回 id。
- F2 时间门槛：endTime 未来且 status≠3 → 40318（A10）；`status=3` 即使 endTime 未来也放行（OR 第二分支）；endTime 已过 + status=0/1 放行（以 endTime 为准）。
- F3 资格矩阵：无报名、signup status=0/2/4/5 → 40315；1/3 放行。
- F4 参数：activityId null/0、score null/0/6、content 1025 字符、images 规范化后 1025 → 40000；images 空白项/trim/逗号 join 规范化成功；content/images 恰好 1024 成功（边界值）。
- F5 覆写：同用户同活动二次 add 返回**相同 id**；score/content/images/快照被覆写、createTime 不变、updateTime 变化（跨秒或断言 ≤/≥，必要时 sleep 1100ms 保证 updateTime 可分辨）；有效行计数仍 1。
- F6 并发：2 线程 CountDownLatch 同时 add 不同内容到同一活动，结束后有效行=1、无异常逸出（DuplicateKey 兜底/行锁）、最终内容为两者之一且与 id 对应。
- F7 我的分页：强制本人、可选 activityId、倒序、activityTitle 批量装配正确、他人评价不可见。
- F8 公开分页 + 统计：必须 activityId（service/controller 层 40000）；插入已知评分集（如 5/5/4/3）后 avgScore=4.25（ROUND 2）、totalCount=4、分布 5→2/4→1/3→1/2→0/1→0 补零，与 Mapper 直查/Q5 一致；无评价活动 avgScore=0.00 五档全 0；分页 pageSize 上限与排序白名单。
- F9 删除：本人删除成功、admin 删除他人成功、第三人（id=5 vs id=4 夹具）→40310、不存在→40400；删除后公开统计排除（avg/total 变化）；跨秒后可重新 add（D-8/TD-20）。
- F10 imageList 拆分与 VO 装配：`" http://a/1.png , http://a/2.png "` → images 规范化为无空格逗号串、imageList 两项；activityTitle 缺失（活动逻辑删）时 VO 不报错。

> 夹具策略：测试内通过 `activityService.addActivity`（admin）创建 `R6-<类名>-<nanoTime>` 活动，经 `activitySignUpService.addSignUp` 报名后用条件 `UpdateWrapper`/SQL 构造 status 与活动 endTime/status（参照 R4/R5）；`@AfterEach` 按 通知→评价→学分→签到→报名→活动→临时用户 顺序清理；测试类 `@SpringBootTest` 不挂类级事务。

### 5.2 HTTP 取证用例（curl.exe，原始文件入 `target/r6-http/`）

- **前置 T-CN00**：jar 冷启动 → `GET /v3/api-docs` 归档 before/after；登录 admin/id=4/id=5 存 token 响应（**收尾删除**）；建 `R6-<TS>-` 活动并构造报名/时间窗夹具。
- **通知 T-CN01～T-CN11**：
  - CN01 六端点匿名负控（list/unread/read/readAll/delete/send）→ 40100（send 同时覆盖未登录）；
  - CN02 学生 POST list 正常分页（空/有数据）、类型与已读过滤、非法 pageSize/sortField 行为；
  - CN03 admin `send`：userIds=[4,5,4,999999xxx]、标题 `R6N-<TS>-群发` → code=0、data=2（去重有效；具体有效数以当轮存活集合为准并记录 skipped）；非 admin（id=4）调 send → **40101**；空 userIds/空 title/超 200/非法 notifyType → 40000 矩阵；
  - CN04 id=4 `unread/count` 记录前后值；CN05 list 看到群发通知与 notifyTypeText；
  - CN06 `read` 单条 → code=0 true、Q2；重复 read 幂等（readTime 不变）；read 他人通知（id=5 的 nid 用 id=4 token）→ **40310**；read 不存在 id → 40400；
  - CN07 `read/all` → data=未读数、再调 data=0、unread=0；
  - CN08 `delete` 他人通知 → 40310；本人 delete → true，再 delete → 40400，list/unread 排除；
  - CN09 删除接口的本人正常路径与残留 SQL（与清理合并取证）；
  - CN10 通知分页排序/Long id 字符串/无 userPassword 泄漏检查（响应全文 Grep `password` 应只出现在登录请求文件，不出现在通知/评价响应）；
  - CN11 端到端业务通知：按 T-CF 同一活动链路依次触发 报名成功（既有）→ 报名审核（既有）→ **活动改期**（edit 改 endTime）→ 签到/补签/作废/爽约（按夹具条件选做可稳定构造的子集；爽约走直接调 Job/Service 或等待扫描不现实，HTTP 层可调用既有测试已覆盖的内部构造 + 仅验证通知查询；若 HTTP 无法在合理时间构造爽约，则以 N9 集成测试 + 代码审查承担，build §9.3 声明边界）→ 学分 grant，每步后 `GET /notification/list/page/vo` 或 SQL Q7 取证接收人/类型正确。
- **评价 T-CF00～T-CF09**：
  - CF00 **匿名** `POST /activityFeedback/list/page/vo` 带 activityId → code=0 可访问；不带 activityId → 40000；
  - CF01 未结束活动 add（id=4）→ **40318**（A10，响应原文）；
  - CF02 资格矩阵：无报名用户（可用 id=5 对未报名活动，或临时第三用户）→40315；status=0/2/4/5 夹具 → 40315；
  - CF03 合法 add（已结束 + status=1/3）→ code=0、data=评价 id（字符串）；SQL 核对落库字段/快照；
  - CF04 同账号再次 add 不同分数/内容 → code=0、**同一 id**、Q4 仅 1 行、内容已覆写；
  - CF05 校验矩阵：score=0/6/null、content 1025、images 超长 → 40000；
  - CF06 `my/list/page/vo` 仅本人、分页/activityId 过滤、activityTitle/imageList 装配；
  - CF07 公开 list：records + avgScore + distribution 与 Q5/Q6 手工 SQL 逐值比对（独立验算）；
  - CF08 delete：id=5 删 id=4 评价 →40310；id=4 本人删 →true；admin 删他人 →true（用第二条夹具评价）；删除后平均分变化；
  - CF09 清理后 Q8 残留 0、Q9 历史通知 426 行存活。

### 5.3 独立验算（不依赖被测代码）

- 平均分/分布：mysql CLI 跑 Q5/Q6，手工 `ROUND(SUM(score)/COUNT(*),2)` 与响应 JSON 数值比对（注意 Long/BigDecimal 序列化形态，用 `python -c` 或 `jq`/grep 归一，Windows 无 jq 时用 python3 或手工）。
- 群发计数：请求 body 中有效/无效/重复 id 集合与 Q3 SQL 计数三方核对。
- 未读数增减：每步前后 `SELECT COUNT(*) … isRead=0` 与接口 data 比对（Long 序列化为字符串，断言用 `int(str(v))`）。
- 并发覆写：测试线程结果集 + Q4 `HAVING COUNT(*)>1` 双证据。
- api-docs：`python -c` 解析 paths 键（或 findstr 计数），与 Controller 注解数交叉核对 57。

---

## 6. 风险、回滚与偏差管理

| 风险（映射总纲 RK） | 缓解 |
| --- | --- |
| 通知旁路异常拖垮主事务（RK-06 一致性） | afterCommit + 统一 safe 吞异常（D-1）；注册前快照 final 数据；N2 失败隔离用例；既有 6 调用点不重构降低回归面 |
| 评价并发产生重复活跃行（TD-19 NULL 唯一键不去重） | activity 行锁 + 锁内查改 + DuplicateKey 转覆写（D-5）；F6 并发 + Q4 |
| 误判评价资格引发越权评价（RK-03） | 40400→40318→40315 固定顺序、`IN (1,3)` 明确口径（D-4）；F2/F3 + HTTP 矩阵 |
| 公开端点泄漏/被全表拖取 | 公开 list 强制 activityId、分页≤20、不输出 userPassword（FeedbackVO 仅快照学号姓名）；CF00/CN10 检索 |
| 修改 4 个既有 Service 引入回归 | 仅追加通知注册、不改既有 SQL/状态机；全量 `mvn test`（含 R3 并发/R4 签到/R5 学分 35 执行用例）兜底；定向先跑 CheckIn/SignUp/Credit 三个测试类 |
| 清理误删历史 426 条通知/账号 | 主键+前缀双条件、先 SELECT 计数、Q9 存活核对、禁按 userId 全删（D-0/§4.3） |
| 环境/证据丢失 | 不开 clean；target/r6-http 与日志保留；备份 target/r6-backup；Redis/MySQL 不停 |
| 回滚 | 代码未提交：按 build §1 文件清单手工移除新增文件 + 反向编辑 9 个修改文件（**禁止 `git checkout/restore` 整文件**，因 R1–R5 成果同样未提交会被一并清除）；数据应急：逻辑删除行可按 id `UPDATE … SET deleteTime=NULL` 恢复（仅应急，需用户批准）；备份可做库级恢复演练但本轮不主动做（A9 已建立演练范式） |

**偏差通道**：实现期任何被迫偏离本 plan 的改动编号 `DV-R6-NN`（现象/证据→根因→修改文件与行为→回归与未重放边界），不涂改 task 原条目（行末追加【受控偏离 · 以 DV-R6-NN 为准】），build §9 与根 plan §2.3/§9 登记。纯文档/注释订正同样编号（参照 DV-R5-01/02、DV-R4-04）。

---

## 7. 验收命令与证据清单

```bash
# 0) 环境（每个新 shell）
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
java -version    # 期望 1.8.0_514

# 1) 开工备份（先于写库；时间戳取当时）
mkdir -p target/r6-backup
"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe" --login-path=casp \
  --default-character-set=utf8mb4 --single-transaction --routines --events casp_db \
  > target/r6-backup/casp_db-pre-r6-<HHmmss>.sql
stat -c '%s %n' target/r6-backup/casp_db-pre-r6-*.sql
sha256sum target/r6-backup/casp_db-pre-r6-*.sql | tee target/r6-backup/SHA256.txt

# 2) 定向测试（编码期，按新增/受影响类）
./mvnw.cmd test -Dtest='NotificationServiceTest,ActivityFeedbackServiceTest' 2>&1 | tee target/r6-retest.log
./mvnw.cmd test -Dtest='ActivityCheckInServiceTest,ActivitySignUpServiceTest,ActivitySignUpConcurrencyTest,StudentCreditServiceTest' 2>&1 | tee -a target/r6-retest.log

# 3) 全量测试（G7-6：0 Failures/0 Errors；Skipped 仅 CosManagerTest）
./mvnw.cmd test 2>&1 | tee target/r6-full-test.log

# 4) 打包（不 clean；增量 package）
./mvnw.cmd package -DskipTests 2>&1 | tee target/r6-package.log
ls -l target/springboot-init-0.0.1-SNAPSHOT.jar

# 5) 冷启动 jar（后台，记录 command id/PID/日志；取证后 StopCommand）
./mvnw.cmd spring-boot:run 或 java -jar target/springboot-init-0.0.1-SNAPSHOT.jar > target/r6-jar.log 2>&1 &
# 等待 "Started MainApplication"；curl.exe -s http://localhost:8101/api/v3/api-docs -o target/r6-http/api-docs-after.json

# 6) 取证后收尾：停 jar → netstat 确认 8101 无 LISTENING；MySQL/Redis 保持
netstat -ano | grep ':8101' | grep LISTENING || echo "8101 FREE"
```

证据目录：`target/r6-http/`（api-docs before/after、T-CN/T-CF 请求体与响应、登录 token 文件【收尾删除】、Q 系列 SQL 输出）、`target/r6-{retest,full-test,package,jar}.log`、`target/r6-backup/`。

**完成定义（DoD）**：G7-1～G7-7 全有证据；三件套齐且 task 全勾选；根 plan v2.6 十处回写 + 一致性 grep；数据残留 0、历史 426 通知与 id=1/4/5 未误伤；凭据文件清除复扫 0；jar 停、8101 释放、MySQL/Redis 存活；无 git commit、无 mvn clean、无 DDL/物理删除。

---

## 8. 对 R7 的交接备忘（plan 预判，build §10 定稿）

1. R7 可直接复用本轮通知/评价的 DTO/VO/分页/装配范式；`operation_log` 埋点应覆盖本轮 10 个新端点与 6 个通知触发点（尤其 admin `/notification/send`、评价 add/delete），并补齐 TD-18 的补签/作废操作人+原因（届时以 `@OperationLog` 切面统一记录，本轮不改签到表）。
2. 通知表无 updateTime、评价表带 updateTime 的差异继续保留；R7 看板统计若涉及评价均分可直接复用 `selectScoreStat`，但看板 trend 不得与本阶段 OLTP 查询混用大 JOIN。
3. 40319 若在 R7/R9 产品侧改为"评价不可修改"，需另立变更（当前为覆写语义）；TD-19/20 的结构性唯一键方案归 R9，本轮应用层行锁/覆写/跨秒测试的结论可作为 R9 输入。
4. 业务通知的 `notifyType=checkIn/credit` 与 `bizType=activity` 口径为本轮新约定，R7 审计/后续小程序消息中心按此读取；若 R8 需要订阅消息/微信模板，另在 R8 plan 映射。
5. 保留账号 id=1/4/5 继续可用；R6 夹具（活动/通知/评价 id 集合与前缀时间戳）在 build §10 移交，R7 开工备份后按新前缀隔离。
