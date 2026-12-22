# Enter R6 Stage

> **Workspace:** d:\Code\campus-activity-service-platform

---

**User**

进入R6 阶段

**Assistant**

用户要求进入 R6 阶段。根据项目记忆，有一个固化的项目技能 `casp-stage-workflow`，描述是"本仓库阶段交付规程，执行 Plan→Task→Build 三件套、门禁取证、安全清理与根 plan.md 回写。当用户说进入 R5/Rx 阶段、要求三件套或 plan-task-build、或阶段收尾写 build/回写总纲时使用"。

用户说"进入R6 阶段"，这直接匹配该技能的触发条件（进入 Rx 阶段）。我应该立即调用 Skill 工具加载 casp-stage-workflow 技能。

根据系统提示，我必须先检查可用技能，如果有直接匹配的，先加载它。这里 casp-stage-workflow 完全匹配。

让我先调用这个技能。

我将按固化的 casp-stage-workflow 规程进入 R6 阶段。首先执行**启动只读核对**（不写代码、不写文档），先核实 R5 的真实完成状态与 R6 的阶段边界。

让我并行读取根 plan.md、列出 doc 目录、检查 git 状态。

R5 三件套已落盘（`R5-student-credit-16-59-53`），说明 R5 已完成。根 plan.md 超过 64KB，我先定位其结构与 R6 相关章节。

根 plan.md 430 行。让我完整读取关键章节：
- 1-110 行（表头、§0、§1、§2.1）
- 110-205 行（§2.2-§3）
- 205-330 行（§4 各阶段，重点 R6 在 285-295）
- 386-430 行（§7 看板、§8 下一步、§9 变更记录）

我分两到三次读完整个文件（430 行其实可以分块读，64KB 限制是整个文件，我用 offset/limit）。让我读 1-200 和 200-430。

继续读 205-430 行，重点是 R6 小节（285-295）、§5、§7 看板、§8 下一步、§9 变更记录。

根 plan 已读完，§8 给出了详尽的 R6 交接（8 条）。接下来按规程读 agent.md、R5 三件套交接章节与 plan-backend 权威细则，同时实测环境基线。

环境符合交接：MySQL 8016 / Redis 5256 存活，8101 空闲，JDK8 在册。现在读取权威细则与编码规范关键章节。

已获取 M7/M8 权威细则。现在读 agent.md 的关键编码准则（5.7 事务、5.8 名额、5.9 报名写入顺序、5.12 鉴权、5.14 定时任务、§8 禁止、§10 陷阱），以及 notification 表的真实 DDL（sql/create_table.sql）和现有 NotificationService 实现、NotifyTypeEnum、ErrorCode 中 40318/40319 定义。

还要读 R5 build §10 交接与 R5 plan §8。让我先 grep 定位 R5 文档章节。

并行批次：
1. Read agent.md 204-335（5.6-5.14）
2. Read agent.md 397-446（§8-§10）
3. Grep create_table.sql 中 notification / activity_feedback DDL
4. Glob 找 NotificationService 相关 Java 文件与 Feedback 相关文件
5. Grep R5 build 中 "## 10" 或 "对下一阶段交接"
6. Grep R5 plan 中 "## 8"

表结构已确认。继续盘点现有通知/评价代码资产、错误码、枚举与通用请求类。

现状清晰：
- Notification 实体、NotificationService（send + sendBatch）+ Impl 已存在（R2 最小实现），无 Controller/DTO/VO。
- ActivityFeedback 实体 + Mapper 存在，无 Service/Controller/DTO/VO。
- common 下有 DeleteRequest、IdRequest、PageRequest。

继续：
1. 读 ErrorCode（确认 40318/40319/40310/40100/40101 等已定义）
2. 读 NotifyTypeEnum
3. 读 DeleteRequest / IdRequest / PageRequest 字段
4. 查现有 notificationService.send 的调用点（R2/R3/R4/R5 接入情况）
5. 读 R5 plan §8 与 R5 build §10 交接章节
6. 数据库实测 SHOW CREATE TABLE / SHOW INDEX / 行数
7. 读一个最近的 Controller 样例（StudentCreditController）了解风格，以及 StudentCreditServiceImpl 的分页/VO 装配范式（plan 阶段先粗读，task/build 再细读）

让我并行执行。

错误码 40318/40319 均已就位，通知已有 6 个调用点。现在实测数据库真实结构/行数，并定位 R5 三件套的交接章节。

数据库实测结果：
- notification：426 行全部"存活"（deleteTime IS NULL 计数 426；注意历史 R2 说 notification 留 6 行，R3 有通知取证，现在 426 行——等等，notif_total=426, notif_alive=426，意味着没有任何逻辑删除行。这有点奇怪，R5 清理不动 notification（R5 不产生通知）。R3 T-S 通知取证后是否清理通知？根 plan §2.1 R3 行说"T-S00～T-S19 接口/SQL/xlsx/通知取证全过，测试数据全部逻辑删除"——可能通知没被清理或部分通知是真实业务通知。426 这个数字较大，可能是 R3/R4 大量测试触发的通知（比如报名/审核流程每个用例都发通知），且清理时通知表不在五步清理范围内或通过接口删了。无所谓——关键是 R6 通知取证会新增 r6 前缀数据并清理。但注意：notification 表没有业务前缀字段（title/content 可以带 r6 前缀标记），清理按 title LIKE 'R6%' 或 bizId 范围 + 主键条件。需要在 plan 中设计可识别的夹具标记（标题加前缀如「R6取证-...」），清理 SELECT 同条件计数后 UPDATE deleteTime=NOW()。

等等，notif_alive=426 与根 plan 历史数据"notification 85"（A9 备份时 336 物理行含 notification 85）相比增长到 426，说明 R3/R4/R5 后通知大量增加且都没删。这是测试残留？R3 build 说测试数据全部逻辑删除，但通知可能作为旁路数据没纳入清理。我需要在 R6 plan 中把"存量通知不触碰"写明，R6 自己的通知用可识别前缀，只清理自己新增的。

- activity_feedback：0 行（全新表）。
- 索引与 DDL 与 create_table.sql 一致：notification 无唯一键、idx_user_read(userId,isRead)、idx_createTime；feedback 有 uk_activity_user_feedback(activityId,userId,deleteTime) + idx_activityId + idx_userId。
- user id=1/4/5 均存活。
- activity 表没有 title 列！报错 Unknown column 'title'。活动表的标题列名可能是 activityName 或 name。让我确认 activity 表列名（R2 活动实体）。这提醒我所有 SQL 列名必须以真实表为准。根 plan 里对账 SQL 用的是 a.currentParticipants，activity 标题列在 R5 里是 activityTitle（VO 装配），实际列可能是 activityName。需要查 Activity 实体。

接下来读：
1. R5 build §10 R6 交接（372-384 行）
2. R5 plan §8（439-456 行）
3. Activity 实体列名（grep activity 表 DDL 或读 Activity.java）
4. ActivitySignUpServiceImpl 的 afterCommit 通知写法（190-270）
5. R5 plan §0 决策点（16-41），学习 D 决策写法并了解 R5 遗留口径
6. 技能参考文档 doc-blueprints.md（plan 骨架）与 root-plan-writeback.md（回写清单）——写 plan 前应读 blueprint。

还要看 NotificationQueryRequest 是否存在（Glob 显示 model/dto 下有哪些 notification 目录？之前 git status 截断了。Glob *Notification* 只匹配到 service/entity/mapper，说明 dto/notification 与 controller 都不存在。确认一下 dto 目录结构和 controller 目录。

让我并行执行。

R5 plan 的 D 决策风格与深度已掌握。R5 build §10 交接 7 条已读。

注意一个重要事实：R5 plan §8 预判建议学分通知 notifyType=credit，但 NotifyTypeEnum 只有 system/activity/audit/signUp 四值，根 plan §2.2 也提到"R6 统一通知入口时复核是否需补 credit/feedback 类型"。这是 R6 的一个决策点（是否扩展 NotifyTypeEnum，例如新增 checkIn/credit/feedback 类型）。需要谨慎：notification.notifyType 是 varchar(32)，DDL 注释只列 4 类但无 CHECK 约束，加枚举值是代码侧改动零 DDL。

现在继续：
1. 读 activity 表 DDL（117 行起约 35 行）确认列名（标题列）。
2. 读 ActivitySignUpServiceImpl 的通知调用与 afterCommit 写法（180-270, 320-350）。
3. 读技能参考 doc-blueprints.md 与 root-plan-writeback.md（写 plan 前必读骨架）。
4. 看 controller 目录列表、dto 目录列表，确认现有 DTO/VO 命名。
5. 看 PageRequest、IdRequest 字段（IdRequest 已知存在，读一下）。
6. 看 StudentCreditController（最新控制器范式，作为 R6 Controller 模板）——可在 Task/Build 阶段细读，plan 阶段略读即可。
7. 检查 application.yml 中 context-path 与端口（已知 8101/api）。
8. 检查测试目录结构。

还要确认 R6 是否要接入 R4 签到通知（候选接入点）。根 plan §8 第 3 条："另把 R4 签到成功/补签/作废/爽约、R5 学分发放结果列为候选接入点（触发时机、接收人、文案在 R6 plan 固定，不预留半成品）"。这需要在 plan 中明确决策：接哪些、文案、接收人。

关键设计决策点梳理（R6 plan 需要 D-0～D-N）：

D-0：写库安全/备份/隔离（标准）。开工前 mysqldump 备份到 target/r6-backup/。

D-1：通知统一入口的收敛策略。现有 send/sendBatch 已被 6 处调用。R6 是否重构这些调用点？根 plan 说"收敛为唯一通知入口"。现有 send 就是唯一写入入口（6 处都调 notificationService.send/sendBatch）。R6 新增查询/已读/删除/群发端点。决策：保持 send/sendBatch 签名不变（R2-R5 已验收调用方零行为变更），R6 不做破坏性重构；可选增强（如校验接收人存在性？）。管理员 /send 群发是否复用 sendBatch？需要对不存在/已删用户计数口径裁决：sendBatch 当前不校验用户存在性（直接 INSERT，userId 无外键约束——检查 DDL 是否有 FK，从 SHOW CREATE 看没有 CONSTRAINT，应该无外键）。根 plan §8 第 3 条明确要求"管理员 /send 群发对不存在/已删用户的成功与跳过计数口径需在 plan 明确并在 build 取证"。方案：NotificationSendRequest{userIds, title, content, notifyType?, bizType?, bizId?}；Service 对 userIds 去重、批量查 user 有效 id 集合，存在且未删的才插入，返回成功数；不存在/已删计入 skipped 还是只返回 Integer 成功数？归档契约返回 Integer（成功数）。可以响应只给 successCount，另在 build 用 SQL 验证不存在用户无通知；或者响应扩展为结果 VO？归档明确 Integer。为守契约，返回 Integer 成功写入数，无效 userId 被过滤（不插入），plan 写清口径。但要不要抛错？我倾向：整体不抛错（部分成功语义），返回有效接收人数；空列表/全无效返回 0；title 空白 40000；userIds 空 40000；上限（如 ≤200 或 100？）需定。参考 RK-10 分页无上限；群发也要有上限防止超大 IN/批插。建议单次 userIds ≤ 200（与 Job BATCH_LIMIT 同量级），超过 40000。这个写进 D。

D-2：通知端点契约细节：
- POST /notification/list/page/vo：登录，NotificationQueryRequest extends PageRequest，字段：notifyType（可选枚举校验）、isRead（可选 0/1）；强制 userId=登录人；createTime DESC, id DESC（注意 notification 有 id）。VO：NotificationVO 全字段（id/userId/title/content/notifyType/notifyTypeText?/bizType/bizId/isRead/readTime/createTime）+ notifyTypeText 枚举中文。
- GET /notification/unread/count：返回 Long（MP count）。
- POST /notification/read：IdRequest（id）；查通知，不存在/已删 40400；userId 不匹配 40310；已读幂等（已读再调返回 true 不刷新 readTime？还是保持原 readTime）。方案：若 isRead=1 直接返回 true（幂等，保留首次 readTime）；未读才 CAS/UpdateWrapper set isRead=1, readTime=NOW()。用条件 update 更稳：UPDATE ... SET isRead=1,readTime=NOW() WHERE id=? AND userId=? AND isRead=0 AND deleteTime IS NULL；affected=0 时区分：不存在/越权/已读。先 select 做归属与存在校验（抛 40400/40310），再条件更新；已读幂等返回 true。
- POST /notification/read/all：无 body？归档写"—"。登录即可；条件 UPDATE userId=? AND isRead=0 SET isRead=1, readTime=NOW()，返回 affected 行数 Integer。注意 MP update + 逻辑删除自动加 deleteTime IS NULL。用 UpdateWrapper 或 LambdaUpdateWrapper。
- POST /notification/delete：归档写 DeleteRequest（{id}），根 plan §8 写"本人逻辑删除"。用 DeleteRequest（既有 common 类），归属校验 40310、不存在 40400，removeById。注意：根 plan §8 第 2 条写 `POST /notification/delete`（本人逻辑删除）没指定 IdRequest 还是 DeleteRequest；归档 §5.2.7 明确 DeleteRequest。DeleteRequest 与 IdRequest 字段都是 id（重复的两个类）。R4 签到用的什么？CheckIn 有 IdRequest。评价 delete 归档也是 DeleteRequest。决策：两个 delete 端点统一用 common.DeleteRequest（归档契约），read 用 common.IdRequest（归档契约）。虽然两个类同构，但遵循归档。
- POST /notification/send：admin，NotificationSendRequest，返回 Integer。

D-3：通知类型枚举是否扩展（credit/checkIn/feedback）。根 plan §2.2："R6 统一通知入口时复核是否需补 credit/feedback 类型"；R5 plan §8 建议 credit。接入点决策（D-4 或合并）：
必做四类（plan-backend M7）：活动审核结果（已有 ActivityServiceImpl:492）、报名审核结果（已有 SignUp:340）、活动取消/改期（取消已有 542/551；"改期"——活动编辑是否通知？需查 ActivityController/Service update 端点是否存在改期。R2 有活动编辑。需要确认编辑端点现状，决定是否补"改期通知"）、报名成功（已有 SignUp:210）。
候选：R4 签到成功/补签/作废/爽约、R5 学分发放。
决策建议：R6 把通知接入"补齐"到以下事件（全部 afterCommit + try-catch 旁路，或者沿用现有调用方式——需要看现有 6 处是否已 afterCommit/try-catch）：
- 保持现有 6 个调用点不重写（避免回归 R2-R5 已验收行为），只核查其失败隔离是否合规（若已有 try-catch/afterCommit 则不动；若发现裸调用在事务内，按最小改动加保护——这可能构成受控修改，需要在 plan 列出文件修改）。
- 新增接入：签到成功（/do 正常+迟到）、补签成功（/manual）、签到作废（/invalid）、爽约 Job 标记（Job 逐 id，在 CAS 成功后发通知给学生）、学分发放（grant 事务 afterCommit 按 success 明细发给每个获得学分的 userId）。
- 活动改期：若活动编辑接口允许修改 startTime/endTime，在检测到时间变化时 afterCommit 通知有效报名人（status IN (0,1,3)? 或全部非取消/驳回？需要定接收人范围）。这个可能扩大改动面（ActivityServiceImpl 更新逻辑）。根 plan §8 第 3 条把"活动取消/改期"列为业务接入四类之一，而取消已接入，改期未接入。需要在 R6 做。

但要小心范围蔓延与回归。每个新增接入都是对 R3/R4/R5 已验收 Service 的修改，需要回归原有用例（agent.md §9：已交付模块被后续阶段要求改动时，最小改动且回归该模块原验收用例）。全量 mvn test 会覆盖。

让我先看现有调用点的事务保护写法，再决定。

D-5：评价资格口径（最关键契约张力）：
- 时间条件：活动已结束。归档 2.2.8："仅活动已结束（status=3 或 endTime < now）"；根 plan §8：与 R4 爽约同一时间口径 `activity.endTime <= now`。注意活动 status 由 Job 每分钟流转 2→3，存在 endTime 已过但 Job 尚未翻转的窗口。方案：以 `endTime <= now` 为主判据（不依赖 Job 时效），与 G7"活动结束可评价"一致；活动必须存在且未删（40400）。是否还要求 status=3？归档说"status=3 或 endTime < now"（OR），即满足其一。用 endTime <= now 即可覆盖（status=3 的活动 endTime 通常已过；但测试夹具可能构造 status=3 而 endTime 未过？R5 活动 256/257 已删。R6 自建夹具可以构造 endTime 过去）。决策：`activity.getEndTime() != null && !activity.getEndTime().after(now)`（即 endTime <= now，含等于边界）；否则抛 40318。不额外要求 status=3（OR 口径更宽，且避免 Job 延迟窗口误拒）。
- 报名资格："本人报名有效"。代码库名额/对账口径 status IN (0,1,3)；根 plan 要求裁决是否排除 0、是否要求 3（已签到）、爽约 4/取消 5/驳回 2 能否评价。plan-backend §2.2.8 与 M8 验收："本人报名有效"；ER 关系注释 L282："评价挂在活动+用户上，不强制依赖签到"。这是关键：**不强制签到**。报名有效通常指 status IN (0,1,3)（占名额状态集）。但语义上"待审核 0"算不算有效报名？学生报了名但还没被审核通过，活动结束时仍待审——允许评价似乎过宽（他可能根本没参加）。但归档明确"不强制依赖签到"，意味着不要求 status=3。中间选择：status IN (1,3)（审核通过/已签到），排除 0 待审核、2 驳回/取消？等等，状态枚举要确认：SignUpStatusEnum 0=待审核? 让我回忆根 plan：R3 "needAudit=1 落 status=0 也占"、审核 `0→1/5`、取消 `status=2`、签到 `1→3`、爽约 `1→4`、驳回是 5 还是 2？根 plan §2.3 DV-R4-03 提到"可复用状态集 {2,4,5}"，R3 提到"取消严格仅本人 D-2；取消：status=2"、"报名审核 0→1/5，驳回回补名额"——所以 5=驳回？而 R3 复用集 {2,4,5} = 取消/爽约/驳回。让我读 SignUpStatusEnum 确认每个值。

从根 plan G5："未报名或 status≠1 给 40315（status=4 爽约不做 4→3）"；报名状态：0 待审核、1 报名通过（待签到）、2 已取消、3 已签到、4 爽约、5 驳回。

"有效报名"在名额口径是 status IN (0,1,3)（0 待审也占名额）。但评价资格我倾向 D 决策建议：**status IN (1,3)**（审核通过及已签到），即报名获得通过且未取消/驳回/爽约；排除 0（待审核未确认参与）、2（本人取消）、4（爽约）、5（被驳回）。但这与归档字面"本人报名有效"及名额口径 (0,1,3) 有张力——需要在 plan 中作为显式决策点给出事实与建议，让用户批准。

另一种更贴归档的选择：status IN (0,1,3)，与"有效报名"代码库既有口径完全一致（ActivityMapper.recountParticipants 同款），实现上可复用同一状态集常量。但允许待审核评价在业务上略怪。不过教学项目/归档权威优先，且根 plan §8 明确提示"代码库名额/对账口径为 status IN (0,1,3)，但评价资格是否排除待审核 0、是否要求已签到 3，以及爽约 4/取消 5/驳回 2 能否评价，须在 R6 plan 明确并与 plan-backend「本人报名有效」对齐"。

我需要看 plan-backend 更上游是否有评价资格的明确描述（比如 A10 用例、M8 前置依赖 M4/M5、业务规则章节 §2.5 一致性红线）。让我 grep "评价" 在 plan-backend 的所有上下文，特别是 2.5 节和 A10。

还有一个思路：M8 依赖 M4、M5（依赖链 M8 评价依赖 M4/M5），但 ER 注释说"不强制依赖签到"。依赖 M5 可能只是阶段顺序。

让我 grep 查 plan-backend 中"有效报名"和 40318 周边、A10 用例描述，以及 §2.5。

D-6：重复评价覆写 vs 40319（根 plan 已给建议：沿用 R5 D-1 范式，UPDATE 覆写保留行 id，40319 仅 catch DuplicateKeyException 兜底转译或只定义不抛）。注意唯一键含可空 deleteTime，活跃行 NULL 不去重（TD-19 同构），所以并发下两个 INSERT 都可能成功 → 产生两条活跃评价！覆写流程设计：
- add 方法事务内：① 查活动（存在）；② 校验 endTime；③ 查本人有效报名（状态集）；④ 按 (activityId,userId,deleteTime IS NULL) 查现有评价（MP getOne）；⑤ 存在→UPDATE 覆写 score/content/images/快照?/updateTime（MP updateById 会自动? updateTime 有 ON UPDATE CURRENT_TIMESTAMP，实体 updateTime 不手动 set 也行；但项目无 MetaObjectHandler，updateById 默认不更新 null 值，且 updateTime 由 DB ON UPDATE 自动刷新）；不存在→INSERT，catch DuplicateKeyException 兜底：并发插入撞非空 deleteTime 唯一键的可能性低（活跃 NULL 不撞），但仍 catch 后转为"重查→覆写"或抛 40319。
- 并发双提交（两线程同时评价）：因 NULL 不去重，可能产生 2 条活跃行。是否需要像 R5 那样加活动行锁？评价是低频用户行为，但 G7 要求"重复提交只留一条"。HTTP 取证会测串行重复覆写（同 id 保留），并发是否要测？根 plan G7 只说"活动结束可评价且可覆写"、"重复提交只留一条"。为稳妥，可在 add 事务内对 activity 行 `SELECT id FROM activity WHERE id=? FOR UPDATE`（复用 R5 selectIdForUpdate？它返回 id/organizerId/credit，可直接复用该 Mapper 方法！），同活动评价串行化，锁内查现存评价→覆写/新增，彻底避免并发重复活跃行。这与 R5 D-2 同范式且零新增 SQL（复用 selectIdForUpdate）。但要注意：锁活动行与学分发放、报名等锁顺序——评价事务只锁 activity 一行 + 写 feedback，不会与其他流程形成死锁环（其他流程如报名锁 activity 用条件 UPDATE 也是行锁；顺序都是先 activity 后子表，一致）。好方案。
- 40319 处置：正常重复走覆写不抛；DuplicateKeyException 兜底时，在锁内理论上不会发生（FOR UPDATE 串行），但若发生（绕过应用/锁失效），catch 后重查并执行覆写 UPDATE 仍可自洽；或抛 40319。建议：catch DuplicateKeyException → 重查活跃行 → 覆写（最终一致一条）；若仍无行则抛 OPERATION_ERROR/40319。这样 40319 保持"只定义不抛出"（与 40320 同范式），在 plan 登记 D 裁决。不过根 plan §8 原文："40319 仅在并发插入兜底（catch DuplicateKeyException 后转译）等确需阻止重复的分支使用，或继续「只定义不抛出」，最终以 R6 plan 裁决 + build 实测为准"。我选择：覆写为主 + 活动行锁串行 + DuplicateKey 兜底转重查覆写；40319 只定义不抛出。在 build 用并发测试或 HTTP 双发验证只留一条（可以新增 Service 测试用例并发评价，类似 R5 用例 6；但评价并发测试可能复杂，可用两个线程 CountDownLatch 调 addFeedback）。

D-7：评价查询契约：
- POST /activityFeedback/my/list/page/vo：登录，FeedbackQueryRequest extends PageRequest：activityId 可选、score? 不必；强制 userId=本人；createTime DESC/id DESC。VO 含 activityTitle（批量 IN 装配）、score/content/images/imagesList?/createTime/updateTime。是否返回 images 字符串还是 List<String>？归档 FeedbackAddRequest images 是多 URL 逗号分隔字符串。VO 可同时给 images（原始串）与 imageList（拆分）便于前端；但"不做多余"——可只给 images 字符串 + 拆好的 List 是合理 VO 装配。参考既有 VO 风格，倾向给 `List<String> imageList` 派生字段（@TableField(exist=false) 不适用 VO，VO 是独立类）。我会在 FeedbackVO 放 images（String）+ imageList（List<String>）。
- POST /activityFeedback/list/page/vo：**公开**（不调用 getLoginUser！agent 5.12），FeedbackQueryRequest 必须带 activityId（归档"必须按 activityId 过滤"），缺失→40000；只返回该活动有效评价；分页 pageSize ≤20；排序白名单 createTime/score/id，默认 createTime DESC,id DESC。出参"含平均分"：分页响应 Page<FeedbackVO> 本身不带平均分。方案：返回包装对象 FeedbackPageVO { Page<FeedbackVO> page; Double avgScore; Integer totalCount; Integer score5Count...? } 或在 Page 对象里塞？归档写 `Page<FeedbackVO>` 出参且"活动评价 + 平均分"。根 plan §8："出参含平均分（建议一条聚合 SQL 或批量 IN 装配）"，R5 可复用"固定枚举顺序+补零"到评分分布。设计决策：新增 `FeedbackStatisticsVO`（avgScore BigDecimal(2,1)?、totalCount、scoreDistribution List<ScoreCountVO> 固定 5..1 补零）与 `FeedbackPageVO { Page<FeedbackVO> page; FeedbackStatisticsVO statistics }`？但归档契约是 Page<FeedbackVO>。若改返回结构会偏离归档。替代：Controller 返回 `BaseResponse<FeedbackPageVO>` 其中 FeedbackPageVO 含 list/total/current/pageSize + avgScore。其实可以让 FeedbackVO 分页响应仍为 Page，而平均分通过同端点响应包装。需要在 D 点裁决并说明对归档 `Page<FeedbackVO>` 的细化（归档是表格简注，根 plan §8 明确允许 plan 定 VO 形态）。

  我倾向：`POST /list/page/vo` 返回 `FeedbackPageVO`：
  ```
  class FeedbackPageVO {
     Page<FeedbackVO> feedbackPage; // 或直接 list + 分页字段
     BigDecimal avgScore;           // 两位小数，无评价为 null 或 0?
     Integer totalCount;             // 评价总数（=page.total）
     List<FeedbackScoreDistVO> scoreDistribution; // 固定 5→1 五项 {score,count} 补零
  }
  ```
  但前端可能期望标准 Page 结构。为最大兼容同时满足"出参含平均分"，可以让 FeedbackPageVO extends Page<FeedbackVO> 并增加 avgScore/scoreDistribution 字段！MP Page 不是为继承设计的但可以继承（Page<T> 有 setRecords 等，Lombok? Page 类字段私有，继承后序列化包含父类 getter）。R 项目里有没有先例？R5 CreditSummaryVO 是独立的。更干净的方案：组合而非继承：FeedbackPageVO { List<FeedbackVO> list; long total; long current; long pageSize; BigDecimal avgScore; List<...> distribution; }，前端取值路径变化。

  再想想归档表格的"出参 Page<FeedbackVO>"是粗粒度契约，根 plan（更高优先级："本文的阶段边界与门禁 > 专项文档"）§8 第 2 条复述"POST /activityFeedback/list/page/vo（公开，按 activityId 过滤，出参含平均分）"。所以必须含平均分，形态由 plan 定。我选择**继承 Page**：`FeedbackPageVO extends Page<FeedbackVO>`，追加 `avgScore`（BigDecimal，两位四舍五入；无评价时返回 0.00 还是 null？建议无评价 avgScore=null 更语义化，或 0。R5 summary 补零范式倾向补 0：avgScore=0.00、distribution 五项全 0、totalCount=0）与 `scoreDistribution`（固定 5,4,3,2,1 顺序补零）。Controller 返回 `BaseResponse<FeedbackPageVO>`，构造时 BeanUtils.copyProperties(page, feedbackPageVO)？Page 复制麻烦。更简单：`FeedbackPageVO result = new FeedbackPageVO(current,size); result.setRecords(voList); result.setTotal(page.getTotal());` Page 有构造器 Page(long current, long size)。这样 JSON 同时有 records/total/current/size/pages 与 avgScore/distribution，标准分页字段齐全。好。

  平均分聚合 SQL：在 ActivityFeedbackMapper.xml 新增 `selectScoreStatistics(activityId)`：`SELECT IFNULL(ROUND(AVG(score),2),0) AS avgScore, COUNT(*) AS totalCount, SUM(score=5) ...` 或分布用 `SELECT score, COUNT(*) AS count FROM activity_feedback WHERE activityId=? AND deleteTime IS NULL GROUP BY score`，Service 补零 5..1。两条查询（avg 一条、group 一条）或一条。独立对账用自己的 SQL。注意 score 可空（DDL Y NULL），但 R6 add 强制 score 必填 1-5，历史 0 行无脏数据；AVG 自动忽略 NULL。

- POST /activityFeedback/delete：DeleteRequest{id}；查评价 40400；本人或 admin 放行，否则 40310；removeById 逻辑删除。删除后唯一键释放？deleteTime 置 NOW()，同用户可重新评价→INSERT 新行（唯一键含新 deleteTime；活跃行 NULL）。注意 TD-20 同秒"删除→重建→再删除"撞键——R6 HTTP 取证若做"删除→重新提交覆写→再删除"序列需跨秒（DV-R5-02 教训），plan 预先写明测试夹具节奏（sleep 1100ms 或避免同秒两代删除）。

D-8：评价字段校验：
- activityId 必填非 null（40000）；score 必填、Integer、1..5（拒绝 0/6/null/小数——JSON 小数反序列化 Integer 可能 40000/50000，由全局异常处理；测试用整数）；content trimToNull 后 ≤1024；images：接收 String（逗号分隔）还是 List<String>？归档 FeedbackAddRequest(activityId, score, content, images) 且表 images varchar(1024) 逗号分隔、"图片总长 ≤1024"。根 plan："content 与 images（多 URL 逗号分隔）落库前校验拼接总长 ≤1024（拒绝而非静默截断）"。
  决策：FeedbackAddRequest.images 为 `List<String>` 还是 String？归档括号写 images 未给类型，表是逗号分隔 String。R 项目 FileController 上传返回 URL 字符串。前端多图通常传数组或逗号串。为贴合"多 URL 逗号分隔"与"拼接总长"，用 String images（原始逗号分隔串），Service 校验：trim；按逗号 split、过滤空白项、每项 trim；校验每项长度/URL 形态？（可简单校验非空与总长；是否校验 http 前缀？建议宽松：每项 ≤512 且整体规范化后拼接长度 ≤1024，拒绝超长 40000；规范化用英文逗号重新 join，去空项。）同时校验 content 长度 ≤1024。注意"图片总长 ≤1024"指 images 列；content 列也 varchar(1024) 同样校验。
  快照：studentNo/userName 从登录用户取（User 实体有 studentNo? R3 报名快照从 user 取学号。需确认 User 字段名——R5 D-10 说"报名行快照 ActivitySignUp 同名列，R3 报名时已从 user 快照"。评价可直接从 signup 行取快照（资格校验时已查到有效报名行），优先 signup.studentNo/userName，空则用 loginUser 兜底。loginUser 是 User 对象，含什么字段需读 User.java 确认（userAccount, userName, studentNo?）。

D-9：通知业务接入补齐的范围与文案（前面分析）。需要在 plan 固定：
  既有 6 调用点保持（核查旁路保护）。新增：
  a) 活动改期通知：ActivityServiceImpl 的 update/edit 方法中，若 startTime/endTime/location? 变化，afterCommit 给该活动"有效报名人"发 activity 类型通知。需先读 ActivityServiceImpl 更新方法与 ActivityEditRequest 字段、现有编辑端点（/activity/update? /edit?）。
  b) 签到结果：ActivityCheckInServiceImpl 的 do/manual/invalid 成功后 afterCommit 给报名学生发 signUp? 或新 checkIn 类型通知；作废通知可能发给学生（签到被作废）。
  c) 爽约 Job：casMarkAbsent 成功翻转后给该 userId 发通知（signUp 类型或新 checkIn 类型，文案"您报名的活动 X 被标记爽约"）。Job 无事务、逐 id try-catch；通知失败仅 log，不影响 Job。
  d) 学分发放：grant 事务 afterCommit 按 success 记录给每个新获学分用户发 credit 类型通知（仅 success 新发放，skip 不发）。R5 D-9 移交建议如此。
  类型枚举扩展决策：NotifyTypeEnum 增 `CHECK_IN("签到结果","checkIn")`、`CREDIT("学分通知","credit")`、`FEEDBACK("评价通知","feedback")`？feedback 通知是否有触发点？R6 没有"评价被回复/审核"流程，评价提交后不发通知（没有组织者回复功能）。所以不需要 feedback 类型。checkIn/credit 有真实触发点。归档 notifyType 注释只有 4 类且无 checkIn/credit，但列是 varchar(32) 无约束，枚举是代码侧词汇表。根 plan §2.2 明确"R6 统一通知入口时复核是否需补 credit/feedback 类型"。
  决策建议：新增 `CHECK_IN("签到通知","checkIn")` 与 `CREDIT("学分通知","credit")` 两个枚举值（零 DDL，varchar 容纳）；不新增 feedback（无触发点，避免预留半成品）。admin 群发 NotificationSendRequest.notifyType 可选，非空必须命中 NotifyTypeEnum 全量值（含新两类），空默认 system。
  但注意：既有通知查询的 notifyType 筛选也接受新值。
  
  事务边界手法：优先 `TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){ afterCommit(){...} })`。但现有代码可能已有 afterCommit 工具范式（R3 D-6 afterCommit 通知）。需要读 ActivitySignUpServiceImpl 看它怎么写的（200-220）。如果既有是"事务方法内 try-catch 直接 send"，则保持；新增点统一用 afterCommit 工具？为一致性，最好复用既有范式。让我读代码。

D-10：测试策略：
  - 新增 ActivityFeedbackServiceTest（@SpringBootTest，预计 N 用例：资格/时间窗/score 校验/覆写保 id/并发只一条/分页强制本人/公开必须 activityId/删除归属/平均分聚合）。
  - 通知部分逻辑较薄（CRUD + 已读），是否新增 NotificationServiceTest？R 阶段惯例每域一个测试类。建议新增 NotificationServiceTest（预计 6-8 用例：send/sendBatch 过滤去重、未读计数、read 归属/幂等、readAll 计数、delete 归属、admin 群发无效用户过滤）。
  - 全量基线 36，预计 +? （以 surefire 实测为准，不写死）。
  - HTTP 取证 T-CNxx（notification）与 T-CFxx（feedback）？或统一 T-R6xx。R5 用 T-CR，R4 用 T-C。建议 T-N00～T-Nxx（通知）+ T-F00～T-Fxx（评价）+ Q 对账 + C 清理。前缀目录 target/r6-http/。
  - 备份 target/r6-backup/casp_db-pre-r6-<ts>.sql。

D-11：api-docs 基数 47→57（+10：通知 6 + 评价 4），原始键 49→59（扣 2 非业务键口径不变；若新增 Controller 后 /v3/api-docs 键 = 59 左右，以实测为准）。

D-12：环境与进程：Redis PID 5256 存活（已实测）、MySQL 8016 存活、8101 FREE。jar 取证时启动自建 jar，收尾停。不跑 mvn clean；备份先行。

D-13：零变更面/不做范围：
  - 不改 pom/yml/sql/启动类/拦截器/全局异常；不引依赖；零 DDL。
  - 允许新增文件：NotificationController、NotificationService 已有（修改接口+impl 增加查询/已读/删除/群发方法？或新建 NotificationBizService？不，直接扩展现有 NotificationService + Impl）、dto/notification 下 2 个 DTO（NotificationQueryRequest、NotificationSendRequest）、vo/NotificationVO；ActivityFeedbackController、ActivityFeedbackService+Impl、dto/feedback 下 2 个（FeedbackAddRequest、FeedbackQueryRequest）、vo 下 FeedbackVO、FeedbackPageVO、FeedbackScoreDistVO（或内部结构）、mapper ActivityFeedbackMapper 已有（加 XML 方法？可能新建 ActivityFeedbackMapper.xml）。
  - 修改文件：NotifyTypeEnum（+2 值）、ActivityConstant（R6 常量：群发上限、评价相关长度?）、ActivityFeedbackMapper.java（+统计方法）、新建 ActivityFeedbackMapper.xml；业务接入修改 ActivityCheckInServiceImpl、SignUpAbsentJob、StudentCreditServiceImpl、ActivityServiceImpl（改期通知）——这些是既有文件修改，需谨慎列出。等等，D-9 新增接入涉及 4 个既有文件修改 + ActivitySignUp? 现有报名点已存在不动。
  - 不做：通知 WebSocket/SMS/邮件/已读回执实时推送、通知偏好设置、通知分页管理端全站查询/通知删除管理端、评价回复/审核/点赞/图片上传本身（复用既有 /file/upload）、评价编辑独立端点（add 即覆写）、R7 审计、前端。
  - 不 git commit。

D-14：清理与隔离：
  - 通知夹具：title 统一前缀 `R6N-<TS>-`（如「R6N-1797xxxx-…」），content 也带标记；但业务接入产生的通知（报名/签到/学分触发）标题是固定中文文案不带 R6 前缀！这些旁路通知如何识别清理？通过 bizId IN (R6 活动 id 集合) 或 userId IN (R6 夹具用户 id) 识别。R6 取证优先复用 id=4/5 作为报名/评价人——那接入通知会发给 id=4/5，清理时不能按 userId=4/5 全删（会删掉他们的历史通知？现有 426 行里可能有 id=4/5 的通知）。方案：R6 业务活动全部新建 R6-<TS> 前缀活动，业务通知的 bizId=R6 活动 id（bizType=activity/signUp? 现有通知 bizId 传的是什么？需读调用点：报名通知 bizId 可能是 signUpId 或 activityId）。清理按 `(bizType,bizId)` 对应 R6 活动/报名/签到/学分 id 集合 + 管理员群发通知按 title LIKE 'R6N-%'。需要在 Task 取证时记录所有 R6 产生的通知 id（接口响应/查询列表），清理优先按主键 id 集合 `UPDATE notification SET deleteTime=NOW() WHERE id IN (...)`——这是最精确的！HTTP 取证过程中所有新建通知 id 都可从发送响应（send 返回 id；但旁路 afterCommit 通知不返回给主响应）或列表接口（按标题/类型/时间查）收集。build 清理前先用 SELECT 按 title LIKE 'R6%' OR bizId IN (R6 业务 id 集合) 圈定并记录 id 清单，再按 id 主键 IN 逻辑删除。不物理删。
  - 评价夹具：activity_feedback 当前 0 行，全部为 R6 新增，按 activityId IN (R6 活动 ids) 清理（或主键 ids）。
  - 业务主数据清理顺序沿用 R5：通知→评价→学分→签到→报名→活动→（若建 R6 用户则用户，但优先不建用户，复用 4/5 + admin）。注意：R6 若用 id=4/5 报名 R6 活动，会产生报名/签到/学分行，这些在 R6 也要清理（R6 阶段测试通知/评价需要完整业务链路：建活动→报名→审核→（签到/学分可选）→结束→评价）。所以 R6 清理范围实际覆盖 R6 活动的全链路数据。复用 R5 的清理顺序与经验。
  - 保护 id=1/4/5 账号不删；不碰活动 256/257（已删物理行）。

D-15：回写版本 v2.5→v2.6，G7 门禁。

还需要确认的事实：
1. SignUpStatusEnum 各值语义（读枚举）。
2. ActivitySignUpServiceImpl 通知调用点上下文（事务/afterCommit 写法），200-220、250-265、330-350。
3. ActivityServiceImpl 480-560（审核/取消通知写法）+ 更新活动方法（改期切入点）。
4. ActivityCheckInServiceImpl 的 do/manual/invalid 方法位置与事务。
5. StudentCreditServiceImpl grant 事务结构（afterCommit 切入点）。
6. User 实体字段（studentNo?）。
7. Activity 实体标题列名与字段（activityName? title?）。
8. R5 plan §2.2 库表实测（90-135）可快速读，了解列名事实（signup/checkin/activity 列），减少自己查库次数。
9. doc-blueprints.md 骨架（写 plan 必须遵循）。
10. root-plan-writeback.md（回写时用，plan 阶段可先略读）。
11. 现有 Controller 范式 StudentCreditController（plan 改文件清单精确性）。
12. 测试目录与现有测试风格（StudentCreditServiceTest 结构）。
13. application.yml 确认 context-path、api-docs 路径（/v3/api-docs 还是 /v2？根 plan 说 /v3/api-docs 原始 49 键，R0 提过 /v2/api-docs。以现有文档为准，Build 实测）。

先并行读一批关键文件。优先级最高：枚举、通知调用范式、Activity 实体列、User 字段、blueprint 骨架。

让我批量调用。

非常好。我掌握了：
- 报名状态枚举 0/1/2/3/4/5 确切语义。
- 既有通知范式：`registerAfterCommit(Runnable)` 私有方法 + try-catch。我需要看这个方法的定义（在 ActivitySignUpServiceImpl 中），R6 其他 Service 可能需要同款工具——也许已有公共工具类？grep registerAfterCommit 定义。
- plan 骨架要求。

还需确认：
1. `registerAfterCommit` 的实现位置（是否每个 Service 各有一份私有方法，还是有工具类）。
2. Activity 实体字段（activityTitle、endTime、status、organizerId 等）。
3. User 实体字段（studentNo、userName、userAccount、userRole）。
4. ActivityCheckInServiceImpl 的三个写方法结构（接入通知的切入点）。
5. SignUpAbsentJob 结构（爽约通知切入点）。
6. StudentCreditServiceImpl grant 结构（学分通知 afterCommit 切入点，特别是 success 明细如何拿到——GrantResultVO 只有计数，需要在事务内收集成功 userId+creditType+credit 列表，afterCommit 发送）。
7. ActivityServiceImpl 的 update 方法（改期检测切入点）与取消通知 480-560。
8. StudentCreditController 风格（薄控制器、权限注解、路径）。
9. 现有 dto 目录结构、vo 目录列表。
10. root-plan-writeback.md（回写点，plan 阶段了解即可，build 前再细读）。
11. R5 plan §2.2-2.3 的库表实测与代码盘点（90-157），可复用事实（如 signup 列、checkin 列、测试夹具时间窗构造方式）。
12. 测试目录现有测试类列表。

为控制上下文，我挑关键的读。先并行：
- Grep registerAfterCommit 定义与使用
- Read Activity.java 实体
- Read User.java 实体（字段部分）
- LS dto 与 vo 目录、controller 目录、test 目录

确认：
- `registerAfterCommit` 在 ActivitySignUpServiceImpl L533 与 ActivityServiceImpl L859 各有一份私有副本（相同模式）。R6 在 CheckIn/Credit 服务接入通知时需要同款——可以复制该私有方法到对应 Impl（项目现状是每类一份，不引入新工具类以最小改动；或在 R6 抽公共工具？抽工具会改动两个既有类，超出必要。沿用复制私有范式，与既有风格一致）。
- Activity 实体字段确认：activityTitle、endTime、startTime、status、organizerId、location 等。
- DTO/VO 目录：无 notification/feedback 子包，需新建 `dto/notification/`、`dto/feedback/` 与对应 VO 顶层类（现有 VO 都在 vo/ 平铺）。

还需读取：
1. User 实体字段（确认 studentNo、userName、userAccount、userCollege、userClass）。
2. ActivityCheckInServiceImpl 的方法结构（doCheckIn/manual/invalid 方法签名、事务、返回 VO）。
3. SignUpAbsentJob 结构。
4. StudentCreditServiceImpl grant 结构（事务、success 计数位置）。
5. ActivityServiceImpl 更新活动方法（edit/update）与 480-560 通知段。
6. StudentCreditController（控制器范式：路径、@AuthCheck、resource）。
7. ActivityFeedbackMapper.java 与 NotificationMapper.java 现状（P0 骨架）。
8. root-plan-writeback.md（回写十处）。
9. R5 plan §2.2-2.3（库表实测与可复用资产，90-170 行）。
10. 测试目录清单 + 一个测试样例结构（StudentCreditServiceTest 头部与夹具方式），便于 Task 设计。
11. application.yml（api-docs 路径/context path 已知大概；确认 knife4j）。
12. PageRequest 字段、IdRequest。

我分两批并行读。第一批：User、CheckInServiceImpl（grep 方法签名先）、Job、CreditServiceImpl（grep 结构）、ActivityFeedbackMapper、NotificationMapper。

为节省上下文，用 Grep 提取方法签名而不是整文件。但 plan 需要精确改动落点，读关键片段是值得的。

让我并行：
- Read User.java（实体，估计 150 行内）
- Read SignUpAbsentJob.java（应该不长）
- Read ActivityFeedbackMapper.java + NotificationMapper.java（两个小文件，分两个 Read）
- Grep ActivityCheckInServiceImpl 方法签名与事务行
- Grep StudentCreditServiceImpl 方法签名与 grant 关键行
- Grep ActivityServiceImpl 方法签名（update/edit）

User 实体有 studentNo/userName/userCollege/userClass/userPhone。Job 结构清楚。两个 Mapper 都是空 BaseMapper。

接下来需要：
1. ActivityCheckInServiceImpl 方法结构（grep 方法签名 + 事务位置 + 返回）。
2. StudentCreditServiceImpl grant 结构（看 success 明细收集可行性）。
3. ActivityServiceImpl 编辑方法（改期）与 480-560 通知。
4. StudentCreditController 范式（完整读，作为新 Controller 模板；它应该 150 行左右）。
5. root-plan-writeback.md（回写清单）。
6. R5 plan §2.2-2.3 库表/资产（90-170）。
7. 测试目录清单 + StudentCreditServiceTest 结构（前 80 行了解夹具）。
8. PageRequest/IdRequest 快速读。

并行批次（4 个调用上限没有硬性，但合理分批）：

批次 A：
- Grep ActivityCheckInServiceImpl 公共方法签名与 @Transactional
- Grep StudentCreditServiceImpl 方法签名
- Grep ActivityServiceImpl public 方法签名（找 update/edit）
- Read StudentCreditController（全文）

批次 B：
- Read root-plan-writeback.md
- Read R5 plan 90-170
- Read PageRequest + IdRequest

先做批次 A。

Controller 范式清楚。现在读：
1. ActivityCheckInServiceImpl 的 do/manual/invalid 关键片段（125-250, 312-400），确认事务内写库顺序与可插入通知的位置、能拿到的 userId/activityId/title。
2. StudentCreditServiceImpl grant 全文（105-237），确认 success 明细收集。
3. ActivityServiceImpl editActivity（179-248）与 cancelActivity/auditActivity 通知段（444-560）。
4. root-plan-writeback.md。
5. R5 plan §2.2-2.3（90-170）。
6. PageRequest、IdRequest。

这些读完成后，事实基本足够写 plan。测试目录结构与 StudentCreditServiceTest 头部可在 Task 阶段再细看（plan 只需估算用例数与形态），但为了 task 写得精确，plan 阶段也可先扫一眼测试目录。

让我并行读 4 个。

回写手册已掌握。StudentCreditServiceImpl grant 的 success 明细收集点清楚（在循环中可以收集 List<Long> successUserIds，afterCommit 发通知）。

还需要：
1. ActivityServiceImpl editActivity（179-248）——改期通知切入点，看它现在更新哪些字段、是否有旧时间对比。
2. ActivityServiceImpl 444-560（audit/cancel 通知范式，确认 afterCommit 用法）。
3. ActivityCheckInServiceImpl invalidCheckIn（312-380）——作废通知切入点。
4. R5 plan §2.2-2.3（90-170）快速获取库表列名事实（signup/checkin 列、测试夹具时间窗）。
5. 测试目录列表 + 一个测试类结构（了解集成测试夹具风格，便于 task 写测试任务）。
6. PageRequest/IdRequest（快速）。
7. application.yml 中 api-docs 路径与 context-path（已知 8101/api；api-docs 是 /v3/api-docs，R5 用的）。
8. 确认 /v3/api-docs 当前不可得（jar 未运行），plan 中 T0/Task 冷启动复核。

另外注意一个问题：通知查询端点 POST /notification/list/page/vo 等会经过 LoginTokenInterceptor 还是 AuthInterceptor？需要确认拦截器配置（哪些路径需要登录）。R5 Controller 用 userService.getLoginUser(request) 显式取登录用户；拦截器可能只拦截 /** 做日志或 token 解析。让我看 WebMvc 配置/拦截器注册，确认新路径默认行为（是否所有 / 都被 LoginTokenInterceptor 处理并注入 UserContext）。根 plan 提到 LoginTokenInterceptor.java 是新增未跟踪文件。快速读一下它和注册处。

其实 R3-R5 所有新端点都按同一范式工作，R6 照抄 Controller 范式即可，拦截器注册可能是 addPathPatterns("/**")，无需改配置（D-13 零 yml/拦截器 diff）。但我要确认 /activityFeedback/list/page/vo 公开访问不会被拦截器挡 40100。R2 的公开活动列表 /activity/list/page/vo 是公开的（根 plan：公开列表强制 status=1），说明拦截器对公开端点放行（getLoginUserPermitNull 或路径排除）。需要确认拦截器白名单机制，避免 R6 公开评价列表误返回 40100。

让我读 LoginTokenInterceptor 和 WebMvcConfig（或 CorsConfig 同目录 config）。

并行批次：
1. Read ActivityServiceImpl 179-260（edit）
2. Read ActivityServiceImpl 444-570（audit/cancel + afterCommit 片段 855-880）
3. Read ActivityCheckInServiceImpl 312-400（invalid）
4. Read LoginTokenInterceptor + grep addInterceptors 注册

然后再一批：
5. Read R5 plan 88-170
6. LS test 目录 + Read PageRequest + IdRequest
7. Read StudentCreditServiceTest 前 100 行（测试风格）

开始。

关键事实补齐：
- 拦截器只解析 token 不鉴权，`/**` 全放行；鉴权在 Controller/Service 的 `getLoginUser`/`@AuthCheck`。所以公开评价列表只要不调 getLoginUser 即可匿名访问，无需改拦截器配置。注意 excludePathPatterns 只排除了 /v2/api-docs（但 R5 用 /v3/api-docs？可能 knife4j 版本同时有 v2 端点。Build 时实测，两个都试）。
- editActivity：白名单 UpdateWrapper，含 startTime/endTime；没有改期通知。R6 可在 update 成功后检测 startTime/endTime 变化并 afterCommit 通知有效报名人。注意：editActivity 方法上没看到 @Transactional 注解？L178 之前应该有。Grep 输出显示 179 行 public Boolean editActivity，我读的 179 开始，注解在 177-178。让我假设它有 @Transactional（需要确认，因为 afterCommit 注册需要活跃事务；若无事务，registerAfterCommit 的既有私有实现通常会在无事务时直接执行或不执行——看 L859-870 的实现）。需要读 ActivityServiceImpl 的 registerAfterCommit 完整实现（859-880）确认无事务时的行为。

- cancelActivity 的接收人口径：`EFFECTIVE_SIGN_UP_STATUSES` 常量（在 ActivityConstant 中）。根 plan 提到名额口径 status IN (0,1,3)。这个常量应该就是它。评价资格可以复用该常量或另定义。需要读 ActivityConstant 看有哪些常量（EFFECTIVE_SIGN_UP_STATUSES、CANCELABLE? 等），R6 可能新增 FEEDBACK_ELIGIBLE_STATUSES 或复用。

- invalidCheckIn 还没读（312-400）。

还需要：
1. ActivityConstant 全文（常量清单，R6 追加位置）。
2. ActivityServiceImpl registerAfterCommit 实现 855-880。
3. ActivityCheckInServiceImpl invalidCheckIn 312-380。
4. R5 plan §2.2-2.3（88-170）库表与资产实测（特别是 activity_sign_up / activity_check_in 列、测试夹具构造、时间窗 UPDATE 手法）。
5. 测试目录与 StudentCreditServiceTest 结构。
6. PageRequest、IdRequest。
7. 看一下 R4 build 的 HTTP 取证如何构造已结束活动（R6 评价需要 endTime <= now 的活动 + 有效报名；可以直接 SQL UPDATE 夹具活动时间窗，参考 R4 夹具时间偏移手法）。

先并行读 1、2、3、6（小文件），然后读 R5 plan 88-170 与测试。

核心实现落点已清楚。最后核对爽约事务方法、编辑 DTO 字段、评价资格归档原文、测试目录与 api-docs 路径。

注意：casMarkAbsent 方法上一行（596 或更早）应该有 @Transactional 注解（grep -A18 从 597 开始，没显示注解；根 plan §2.3 DV-R4-03 明确说"修复为 ActivitySignUpServiceImpl.casMarkAbsent 在 CAS 成功的单条本地事务（@Transactional(rollbackFor=Exception.class)）内追加 decreaseParticipants"，所以注解在 595-596 行）。我稍后在 Task 细化时再确认。通知可加在 return true 前注册 afterCommit（需要该类已有 registerAfterCommit 私有方法——有，L533）。

ActivityEditRequest 的 grep 没匹配到——可能字段类型格式不同（比如 `private Date startTime;` 应该匹配 `(startTime|...)`。我的正则是 `private .* (startTime|endTime|location|activityTitle)`，ripgrep 默认正则 `(a|b)` 没问题。No matches 说明 ActivityEditRequest 可能字段名不同或用了 @Data 继承？让我直接读这个文件（应该不大）。

还需确认：
1. ActivityEditRequest 字段（读全文）。
2. R5 plan §2.2 库表实测（88-135）快速浏览，拿到 activity_sign_up/checkin 列事实与夹具手法。
3. application.yml 的 springdoc/knife4j 路径（grep api-docs）。
4. Controller 目录 LS（确认 8 个）。
5. StudentCreditServiceTest 头部（1-80）了解测试夹具与事务模式。

然后就可以取时间戳、写 plan 了。

其实信息已相当充分，剩余这些是为了 task 精确度与 plan 现状章节。让我并行做最后一批。

信息已经非常充分。我还需要确认几个小点：
1. api-docs 实际路径（application.yml L100 knife4j；根 plan 提到 /v3/api-docs 原始 49 键、扣 2 个非业务键=47）。拦截器排除 /v2/api-docs。让我快速看一下 knife4j/springdoc 配置段（95-110 行）。
2. ActivitySignUpService 接口里 casMarkAbsent 声明（确认事务注解在 impl）。
3. R5 plan §0 决策点 D 表完整样式（我看了 D-1~D-10 的标题在 16-90 之间部分被清除，实际我读到了 16-90 的内容吗？第一批读 R5 plan offset 16 limit 75，结果被 CLEARED，我现在看不到了。不过从后续引用中我已经知道 D-1（覆写范式）、D-2（可空唯一键）、D-9（通知不接入）、D-10（学号快照）、D-12（Redis 未运行）等。足够模仿格式。
4. NotificationController 是否真的不存在——Glob 已证实。
5. 确认 FeedbackAddRequest 等不存在——dto 目录列表结果被清除了。让我重新 Glob 一下 dto 下的子目录。
6. 根 plan §8 的 8 条具体内容——读过但被清除。我需要重新 Read 根 plan 的 §8 部分（约 386-415 行）以及表头（1-30）和 §4 R6 小节（285-300），因为写 plan 必须逐字引用入口条件和门禁。系统提示也说历史结果可能被清除，编辑前要重新读。虽然现在不是编辑根 plan（回写是 Build 后的事），但写 R6 plan 时我需要引用这些内容。让我重新精准读取这些段落。

让我重新读：
- plan.md L1-60（表头、§0.2）
- plan.md L270-330（R5/R6 §4 小节）
- plan.md L386-430（§8、§9）
- application.yml L95-115
- Glob dto/notification、dto/feedback
- Grep casMarkAbsent 在接口文件

另外还要读 R5 build §0 结论速览（开头 60 行）拿到出口计数（测试 36、接口 47 等），以及 R5 plan §1 目标门禁（在 41-90 行附近，被清除了）。R5 build 开头最可靠。

还要看 R5 task 文件结构作为 task 骨架参考（写 task 时再读也行，技能参考 doc-blueprints 已读但内容被清除了……我需要在写 plan 前再读一次 doc-blueprints.md，因为输出被 CLEARED。没关系，Write plan 时我需要它。让我重新读参考文件，这次读完立即开始写，避免被清除）。

实际上工具结果"CLEARED"意味着我在当前上下文看不到内容了。为了写好 plan，关键模板内容需要在写之前重新加载。我会：
1. 先补读根 plan 关键段（§8/R6 小节/表头）、R5 build 开头、blueprints 参考。
2. 然后取时间戳、写 R6 plan。

先并行读取这些。

根 plan §8 完整 8 条已重新读到，非常详尽。现在我掌握了所有关键事实。还需要：
1. doc-blueprints.md 模板骨架（之前读的被清除）——写 plan 前重新读。
2. R5 build §0 结论速览（确认测试计数、HTTP 断言格式）——可以快速读前 60 行。
3. 确认 dto 目录下 notification/feedback 不存在、controller 目录列表。
4. 看一下 R5 plan 的决策点表格式（前 90 行我读过 16-90 但被清除；我可以读 doc-blueprints 里的模板）。
5. 看一下 ActivityAddRequest 的字段（编辑/改期检测用）与 ActivityServiceImpl 的 registerAfterCommit 实现、auditActivity/cancelActivity 现有通知文案（这些在 Build 时细读即可，plan 阶段知道落点行号区间即可）。
6. 确认 api-docs 路径——application.yml 里 knife4j L100，springdoc 可能在别处。R5 用的是 /v3/api-docs（根 plan §8.2 明确说"/v3/api-docs 为准"），拦截器排除的是 /v2/api-docs（可能历史遗留，springdoc 同时暴露）。Build 时冷启动实测即可，plan 里写两个候选。

其实信息已经足够写一份高质量 plan。让我再补充几个直接影响 D 决策的关键代码事实：
- ActivityCheckInServiceImpl 的 doCheckIn/manualCheckIn 方法签名与事务（之前读了 125-255 被清除）。我需要知道方法名以便在改动面精确列出。Grep 结果也被清除了。让我重新 Grep 方法签名（精简输出）。
- StudentCreditServiceImpl grantCredit 的方法签名和 success 收集位置（grep 被清除）。重新 grep。
- ActivitySignUpServiceImpl casMarkAbsent 的事务注解。
- ActivityServiceImpl registerAfterCommit 位置（已知 L859 附近）。
- 看一下 NotificationSendRequest 是否存在（Glob dto 全部）。

然后取时间戳，开始写 plan。

让我并行做这些最后的核对，同时读 blueprints 模板。

确认：
- dto 下无 notification/feedback 子包，需新建 4 个 DTO（NotificationSendRequest、NotificationQueryRequest、FeedbackAddRequest、FeedbackQueryRequest）。
- CheckIn 三个写方法：doCheckIn L126、manualCheckIn L193、invalidCheckIn L313，均有 @Transactional。
- StudentCreditServiceImpl.grantCredit L107 @Transactional，当前无 notificationService 注入（grep 无命中）。

还需快速确认几个写 plan 的精确事实：
1. ActivitySignUpServiceImpl 中通知调用点的具体方法名（addSignUp L~180、auditSignUp、cancelSignUp）——已在前面看到调用行 210/258/340。
2. casMarkAbsent 的 @Transactional 与位置（L596 附近）。
3. NotificationService 接口当前方法签名（send + sendBatch？）——之前读过但被清除。从根 plan §8 知道 `send(Long userId, String title, String content, String notifyType, String bizType, Long bizId)` 返回 Long。sendBatch 是否存在？R2 NotificationServiceImpl 有 send + sendBatch（Grep 调用点显示 notificationService.send 和 sendBatch 都有调用）。让我重新读 NotificationService 接口（小文件）。
4. plan-backend §5.2.7/5.2.8 契约原文（L505-590 读过但被清除）——根 plan §8.2 已经逐字吸收了关键契约（6+4 端点、DTO 字段、返回类型），足够。但我想确认通知端点路径细节（/notification/list/page/vo 等）和评价端点，根 plan 已给出。
5. 看 R5 build §0 开头拿最终结论格式与计数（可选，task/build 阶段再参考）。
6. 确认 api-docs 抓取路径：application.yml knife4j 配置 + springdoc。快速读 application.yml 95-110。
7. ActivityConstant 现有分段（R5 段）——读过被清除，Task 编码时再看；plan 里写"末尾追加 R6 段"。

另外关于评价资格的核心 D 决策，我还需要查 plan-backend 中 A10 验收用例原文与"有效报名"定义。之前 Grep A10 的结果被清除了。让我重新 grep plan-backend.md 的评价相关段落（§5.2.8 在约 L520-545，A10 用例在验收章节）。

还有一个关键问题：通知 6 端点中 `POST /notification/read` 用 IdRequest（根 plan 已明确），delete 用什么？根 plan §8.2 说"POST /notification/delete（本人逻辑删除）"没写请求体；plan-backend §5.2.7 表格里应该写了 DeleteRequest。评价 delete 根 plan 明确"本人/管理员"。让我重读 plan-backend 505-560 行拿到精确契约。

让我并行：
1. Read plan-backend.md L500-560（§5.2.7 + §5.2.8 接口表）
2. Read plan-backend.md grep "A10" 上下文（用 Grep -C 8）
3. Read NotificationService.java
4. Read application.yml L95-115

然后取时间戳开始写 plan。

契约已核对到归档原文。最后并行读取 R6 直接相关的小文件，确保 plan 改动面与决策点精确到字段/方法签名。

启动核对的事实链已完整。更新任务进度，取本轮统一时间戳，然后编写 R6 plan。

前缀定为 `R6-notification-feedback-20-38-52`。写 plan 前再核实三个接入点的真实代码形态（爽约事务方法、通知实现、取消通知的报名人查询范式），确保决策可执行。

最后补读 R5 build 的「对下一阶段交接」原文（规程要求），随后落盘 plan。

R5 build §10 在 L372-383。读这 12 行。

核对全部完成，事实链闭合。现在落盘 R6 plan（仅 plan，写完提交审批，不进入 task/编码）。

R6 plan 已落盘。按规程现在提交审批，**在您批准前不会写 task 或改任何代码**。

Plan 已获批准（同意全部默认口径）。进入 **Task 阶段**：先重读 task 骨架规范与 R5 task 实战范例，确保任务书格式与粒度对齐。

骨架已明确。让我快速看一下 R5 task.md 的实际结构（头部和任务粒度），然后写 R6 task.md。R5 task 可能很长，我读前 120 行左右看格式即可。

Task 骨架与 R5 粒度已明确。写任务书前，重新精确读取编码必需的小文件（历史结果已清理，确保字段/枚举/配置口径无误）。

继续 R6 阶段。当前断点：plan 已获批准，需要写同前缀 task.md。先重读已批准的 plan 与 R5 task 范本以确保粒度与口径一致。

Plan 文件较大，分段读取；同时读 R5 task 范本对齐格式。

继续读 R6 plan 剩余章节（测试取证、Q1–Q9、风险、验收命令）与 R5 task 尾部格式。

已完整掌握批准的 plan 与 R5 task 格式。写 task 前快速核对当前代码目录实况，确保文件清单与路径精确。

目录实况与 plan 一致（8 Controller、4 XML、无 notification/feedback DTO 目录）。再批量重读通知/评价核心小文件，锁定 task 字段级规格。

核心实体与服务签名已锁定。再核对 Controller 范本、PageRequest、ErrorCode 常量名、knife4j 版本（决定 api-docs 路径），然后落笔 task。

关键发现：依赖是 `knife4j-openapi2-spring-boot-starter:4.4.0`（OpenAPI2 体系），与 R5 实测 `/v2/api-docs` 吻合，而 plan §7 写的是 `/v3/api-docs`。task 中需把「探明真实端点、before/after 同端点」写成显式步骤并登记可能的 DV。先确认 R5 归档证据与常量/通用请求类。

查看 R5 归档的 api-docs JSON 头部，确认 spec 版本与路径键形态，作为 T8 端点选择的实证。

The JSON is likely a single line (minified), so Read with limit lines doesn't help. Let me use Grep to find the spec marker, or use Shell with head -c. The guidance says avoid head/cat but for a minified single-line JSON, Grep output content would truncate lines >2000 chars. Let me use a quick python or node via Shell? Simplest: use Grep with pattern `"openapi":"[^"]*"|"swagger":"[^"]*"` output content. Ripgrep prints the matching line but truncates long lines at 2000 chars... The match is at the start presumably. Let me instead use Shell `head -c 300` — dedicated Read tool can't handle single long line. This is a justified use. Or python to load and count keys — even better, gives the exact count. Let me run a small python to inspect.

Actually, I can use Grep with `-o`? The Grep tool doesn't expose -o. It returns matching lines truncated. Let me just use Shell with python. Is python available? Summary mentions python3 usage. Let me try python.

实证确认：应用产出 **Swagger 2.0**，真实端点是 `/v2/api-docs`（49 原始键），plan §7 的 `/v3/api-docs` 属命令勘误，task 将以 v2 为准并登记 DV。再核对两个状态枚举符号后即开始写 task。

Let me read ActivityStatusEnum and SignUpStatusEnum to lock the exact enum constants and values.

所有符号与契约已锁定。写 task 前最后定位禁改文件的精确路径（启动类/全局异常/鉴权切面/yml），供 T0 哈希快照与 T9 合规比对使用。

路径全部确认。现在编写 R6 task.md（全复选框初始 `[ ]`，锁定 D-0～D-14 与精确文件/命令/证据）。

Now write the task file. Let me compose the full markdown. I'll be comprehensive.

文件主体已写入，但 T10.1 末尾被截断。读取文件尾部确认精确结尾，然后补全剩余章节（T10 余项、§2 回滚点、§3 禁止事项）。

文件确实在 T10.1 处截断。用 Edit 补全 T10 余项与文末回滚/禁止章节。

task.md 已完整落盘。先自检复选框初始状态（必须全部未勾选）与条目规模，然后进入 T0 开工复核。

task 共 105 个复选框，唯一 `[x]` 命中是 T10.2 说明文字里的示例（非已勾选项），初始状态正确。task 阶段完成，进入 Build-T0。

R6 半成品核查通过：仅 6 个既有实体/Mapper/Service 骨架，无 Controller/DTO/VO/XML/测试。执行 T0.1/T0.2 环境与端口基线并建目录。

环境基线与 plan 完全一致：JDK 1.8.0_514、HEAD `3173ee8`、MySQL PID 8016、Redis PID 5256、8101 空闲、无残留 java 进程。（回收站提示是 git status 刷新索引时自行清理临时 lock 被钩子观测，非删除操作，命令退出 0。）

并行做两件事：核对 git 计数口径（摘要的 78 是 plan 前值，需确认两份 R6 文档状态），以及 T0.3 数据库基线只读核对。

T0.3 全部符合：casp_db、notification 426/426、feedback 0、索引（含 uk 三元唯一键）、账号 1/4/5、R5 夹具 256/257 均与摘要一致。git 计数之谜已澄清：`doc/2026-12-17/` 整个目录被折叠为 1 条未跟踪项，故目录内新增 plan/task 不改变 78 总数（回收站提示仍是 git 自身 index.lock 刷新噪声）。

执行 T0.4 基线快照与 T0.5 全量备份（并行）。

T0.4/T0.5 完成：426 个 id 与 TSV 快照、10 个冻结文件 SHA256、api-docs before（Swagger2/49 键）均落盘；全量备份 `casp_db-pre-r6-210233.sql`（409,885 字节，SHA256 `56cea0d1…`，dump.err 空，含 notification/activity_feedback 建表）。

并行完成 T0.6 Redis 探活与备份表完整性核对，同时开始 T1.1 重读模型范本（压缩后需取最新原文）。

T0 全部完成（Redis PONG、9 张表与备份一致）。更新进度进入 T1–T4，并集中重读实体/枚举/常量/通用请求/VO 范本的最新原文，确保字段类型与编辑锚点精确。

范本与实体字段全部锁定。开始 T1：一次性创建 9 个模型新文件（4 DTO + 5 VO）。

T1 九个模型文件创建完成。进入 T2：先改枚举常量与 ActivityConstant（不同文件可并行），同时重读 Mapper、XML 范本与 NotificationService 实现最新原文。

T2 继续：更新枚举类注释、扩展 ActivityFeedbackMapper（+2 统计方法）、创建第 5 个 XML。

T2 完成。进入 T3 通知域。先重读 SqlUtils、UserService、Controller 范本、BaseResponse/ResultUtils、UserConstant，锁定精确导入与返回写法。

范本锁定。编辑 NotificationService 与实现前，重新读取这两个待改文件及 ErrorCode/PageRequest 的最新原文（之前结果已清空）。

T3 编码前确认三件事：UserServiceImpl 是否反向依赖 NotificationService（循环依赖风险）、分页上限常量的确切名称、R5 分页校验范式。

无循环依赖风险，分页常量用 `ActivityConstant.MAX_PAGE_SIZE`，排序白名单范式确认。查一下 `CommonConstant.SORT_ORDER_ASC` 字面值以正确判断升序，然后落 T3 接口与实现。

Interesting: `CommonConstant.SORT_ORDER_ASC = "ascend"` and `SORT_ORDER_DESC = " descend"` (with leading space — a template quirk). R5's `isAscOrder` wasn't found by that exact signature; let me search how it determines asc. Let me grep "isAsc" or "getSortOrder" in StudentCreditServiceImpl.

Actually, the frontend in this project (yupi template) typically sends sortOrder as "ascend"/"descend" (Ant Design Table). Let me check the helper used in R5. Grep for "SortOrder" in that file.

`isAscOrder` is likely a static import or inherited. Let me find its definition across the codebase.

排序口径确认（`asc`/`ascend`）。现在扩展 NotificationService 接口（导入 + 8 方法）。

接口扩展完成。写实现前确认 NotifyTypeEnum 的 getter 形态（getText）与 User 实体 id 类型。

枚举 getter 与 User.id 确认。先运行 T2.6 增量编译验证模型/常量/Mapper 层，同时并行重读 T4 评价域所需实体与 Mapper 最新原文。

唯一编译错误正是接口新增 8 方法而实现尚未补齐（预期中的 T3.3），T1/T2 的模型/Mapper 签名无错。现在写完整 NotificationServiceImpl（保留既有 send/sendBatch，追加全部新方法）。

补上 Impl 遗漏的 `java.util.Collection` 导入，并创建 NotificationController。

T3 通知域三件套完成。进入 T4 评价域前，重读 Activity 实体、feedback 表 DDL（时间戳默认值）、报名 Service 接口与 R5 学分实现的行锁/插入范式。

关键确认：feedback 表 createTime/updateTime 均有 DB 默认值（且全项目无 MetaObjectHandler/setCreateTime），插入时留空即可；Activity 字段与报名 Service 接口符合预期。细读 R5 学分实现前 260 行作为行锁/判重/分页装配的直接范本。

R5 模板清晰。再读其分页执行/VO 装配/快照工具段（270–383），确保 Feedback 分页转换与批量装配写法一致。

R5 装配/分页范式已掌握（用 ActivityMapper 即可同时承担 selectById/批量/行锁，无需额外 ActivityService）。现在创建评价 Service 接口与 Controller。

现在写评价 ServiceImpl（行锁 + 锁内判重 + 覆写 + UK 兜底，严格按 F2–F8 口径）。

T1–T4 代码完成。先编译一次，早发现签名/导入问题，再进入 T5 接入。

编译通过（EXIT=0，回收站提示是增量编译替换 class 的正常事件）。T1–T4 完成，进入 T5 六类通知接入。先精读四个待改文件的相关区域。

签到实现已读完，三个插入点清晰。动手前先重读 task.md 的 T5/T6 段落，锁定通知标题、测试命名与取证口径，避免偏离契约。

部分长行被折叠，直接 Read task.md 的 T5/T6/T8 完整区段。

契约明确。现在精读另外三个待改文件的注入区与目标方法。先定位 ActivityServiceImpl 的相关位置。

ActivityServiceImpl already has NotificationService, ActivitySignUpMapper injected, and a registerAfterCommit helper. Let me read editActivity (L179 through maybe L330) and the cancelActivity notification block L503-560, plus the registerAfterCommit helper L855-880.

Important finding: `editActivity` at L179 does **NOT** have `@Transactional` annotation (line 178 likely `@Override`). Let me check lines 176-179. The method starts at 179 with `public Boolean editActivity`, and line 178 probably `@Override`. There's no `@Transactional` visible at 177-179 (the read started at 179). Let me verify by reading a few lines before. Actually the read offset started at 179 so I didn't see annotations. Let me note to check. Per T5.1⑤: if no transaction, sendBatchAfterCommit runs immediately — acceptable.

Now I need to:
- Capture oldStart/oldEnd before update (from oldActivity at L185).
- After successful update (rows != 0, after L242), compare with request.getStartTime()/getEndTime(). Note the update sets startTime/endTime from request directly. Compare old vs new using Date compareTo/getTime to avoid Timestamp/Date equals trap.
- If changed, query effective signups status IN (0,1,3) → userIds, dedupe, and call notificationService.sendBatchAfterCommit(...).

Let me look at cancelActivity L503-560 for the exact snapshot/notify paradigm and registerAfterCommit helper L855-880.

I see the existing paradigm. Note cancelActivity uses `registerAfterCommit` + `notificationService.sendBatch` (the OLD direct method, not the new safe one). For R6, T5.1 explicitly says use `notificationService.sendBatchAfterCommit(...)`. My new method internally registers afterCommit safely (or immediately sends). Since editActivity has no @Transactional, calling sendBatchAfterCommit will immediately execute (no active tx synchronization) — that's the accepted behavior per T5.1⑤.

Wait, but I should double check whether editActivity has @Transactional. Let me read lines 174-179.

Also need the registerAfterCommit helper at L859 and imports (SimpleDateFormat maybe not imported). Let me check the imports and helper. Let me read L840-880 and L1-60 imports.

editActivity 确有 `@Transactional`，afterCommit 语义自然生效。查看文件导入区，确认 Date/SimpleDateFormat/NotifyTypeEnum 等可用性。

所有依赖与导入齐备（`SimpleDateFormat` 我用全限定名避免动 import 区）。确认 ActivityEditRequest 时间字段类型后实施 T5.1。

No matches? Maybe ActivityEditRequest extends ActivityAddRequest. Let me read the file.

Extends ActivityAddRequest. Let me check the time field types in ActivityAddRequest.

时间字段同为 `java.util.Date`。接入前先核对 NotificationService 三个新旁路方法与群发方法的精确签名，避免四个文件接线错误。

签名确认。开始 T5.1 改期通知接线（ActivityServiceImpl，三处追加式编辑）。

T5.1 完成。接着 T5.2 签到三触发点，改 ActivityCheckInServiceImpl（导入、注入、三处成功分支通知 + Javadoc 追加 R6 说明）。

T5.2 三处完成。现在 T5.3：读 ActivitySignUpServiceImpl 的 casMarkAbsent 与依赖区。

ActivitySignUpServiceImpl already has activityMapper, notificationService, NotifyTypeEnum imported, and registerAfterCommit helper. Let me read casMarkAbsent fully L590-650.

Now add the absent notification after decreased==1 check (L613) and before `return true` (L614). Use signUp.getActivityId(), signUp.getUserId(), activityMapper.selectById for title with fallback. Use sendAfterCommit (the new safe method). The class has its own registerAfterCommit but the task explicitly says call `notificationService.sendAfterCommit(...)`. My NotificationServiceImpl.sendAfterCommit internally handles afterCommit. Since casMarkAbsent is @Transactional, synchronization active → registers. Good.

Need StringUtils — check imports. The file likely imports org.apache.commons.lang3.StringUtils (used elsewhere). Let me just use a ternary with plain null/blank check via `act != null && act.getActivityTitle() != null && !act.getActivityTitle().trim().isEmpty()` to avoid import uncertainty. But StringUtils almost certainly imported. Let me check quickly via grep — actually I'll use the same pattern as task which uses StringUtils.isNotBlank. Let me verify import exists.

StringUtils imported. Now edit casMarkAbsent. Insert notification block between L613 and L614.

T5.3 完成。现在 T5.4：读 StudentCreditServiceImpl 的注入区与 grantCredit 完整循环。

grantCredit 结构清楚。确认 CreditTypeEnum 的文本 getter，再实施 T5.4。

getText() 可用。实施 T5.4 学分通知接线（StudentCreditServiceImpl，导入/注入/收集成功 id/返回前群发/Javadoc）。

六个触发点全部接好。T5.5 全量主代码编译（非 -q，留完整日志）。

BUILD SUCCESS。执行 T5.6 接入自查：六触发点 Grep、统一入口检查、git 改动面核对。

六触发点与统一入口均符合（`new Notification(` 仅存在于 NotificationServiceImpl 统一出口）。现在核对改动面。由于 R1–R5 亦未提交，需对照 T0 的 git 快照来精确界定 R6 本轮改动，先看备份内容与当前状态。

T0 只存了计数未存文件清单。R1–R5 全部未提交，`git diff` 对 HEAD 是累计差异；我按「R6 清单 25 文件 + 冻结哈希 + R6 标记」来精确界定本轮改动面，并留存 T5.6 证据。先落 git 证据并复校冻结哈希。

冻结文件全部 OK，14 个新主文件齐全；git 状态行 78→92 恰为 +14（测试 2 文件待建）。查看完整 status 清单确认改动面归类。

改动面核对清晰且符合预期：

- 六触发点均在成功分支调用旁路方法；`new Notification(` 仅存在于统一出口 NotificationServiceImpl。
- R6 编辑的 9 个既有文件 = 3 个脚手架跟踪文件（ActivityConstant、ActivityFeedbackMapper、NotifyTypeEnum）+ 6 个 R1–R5 新增未跟踪文件（NotificationService/Impl、四个 ServiceImpl），与计划完全一致。
- 状态行 78→92 恰为 +14（14 个新主文件），冻结 10 文件 sha256 全 OK；待 T6 两个测试文件后应为 94。

进入 T6 测试层。先完整读三个范本测试类。

R5 范本信息很完整（真实库集成、无类事务、cron 覆盖、夹具/清理/并发范式）。再看签到测试中 manualCheckIn 的构造与清理，供 N9 端到端用例参考。

Let me read the ActivityCheckInServiceTest setup/cleanup (L54-115) and the manual checkin helper region (L500-520), plus a representative manual test (L200-250) to understand fixture requirements (signup status=1 for manual).

I have enough patterns. Let me also check the `createTimedActivity` and `signUp` helpers in ActivityCheckInServiceTest to replicate a valid activity for manual checkin (activity must exist; manual requires signup status=1; time window not checked for manual — only doCheckIn checks in-progress). Let me read the helper region near the bottom (createTimedActivity, signUp, registerStudent).

Let me find createTimedActivity and signUp and registerStudent helpers — they may be between L400-495. Let me read L420-495.

范本齐全。写测试前核对错误码枚举名、Notification 实体/Mapper 与已实现的 NotificationServiceImpl 细节，确保测试断言与实际代码逐字对齐。

关键纠正：**40310 是 NOT_OWNER_ERROR，NO_AUTH_ERROR 是 40101**。我在 FeedbackServiceImpl 删除越权处误用了 NO_AUTH_ERROR，必须改为 NOT_OWNER_ERROR。先读 NotificationServiceImpl 对齐其 40310 用法与全部实现细节。

NotificationServiceImpl 正确使用 NOT_OWNER_ERROR。先修正 FeedbackServiceImpl 删除越权错误码，再批量读取测试所需的模型类。

再批量读取两个测试类要用到的 DTO/VO 与通用 Id/Delete 请求，确保方法名精确。

所有模型签名已确认。写 N 测试前有一个关键安全点必须先查清：`readAllNotifications` 会更新该用户**全部**未读（无 id 边界），而 T9 要求 426 条历史通知的已读状态零变化。必须先确认保留账号 4/5 的基线未读数，以决定 N4/N6 用保留账号还是全新临时用户。

mysql 不在新 shell 的 PATH。定位 mysql.exe（T0 曾成功使用，需找到绝对路径或登录配置）。

Found mysql at `/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe` and `.mylogin.cnf` exists. Let me set MYSQL var and query. The `--login-path=casp` should work since .mylogin.cnf is in %APPDATA%\MySQL\.mylogin.cnf (which is where mysql_config_editor puts it on Windows). Note HOME in git bash maps to /c/Users/joel presumably, but Windows mysql reads %APPDATA%\MySQL\.mylogin.cnf. It worked at T0 per summary. Use full exe path.

关键发现：**user4 有 30 条、user5 有 9 条基线未读**。因此 `readAll` 绝不能在 4/5 上执行（会污染 T9 必读状态 diff）。N4/N6/N7 改用全新临时用户做状态变更，4/5 仅用于只读/插入后按前缀清理。这是由实测基线触发的受控偏离，将登记 DV。

重新通读 NotificationServiceImpl（之前的读取已被清理），确保测试逐字对齐。

Notification 实现已完全掌握。先把 Feedback 两个分页方法的 pageSize 改为严格校验抛 40000（当前是静默回落，与 F7/T-CF06 契约不符）。

现在重读 StudentCreditServiceTest 全文，精确复用夹具、清理与断言范式。

范本完全掌握。再快速核对 Notification 实体/VO 与 Id/Delete 请求的字段，随后开始写两个测试类。

核对补签请求 DTO 与 ActivityCheckInService 接口签名，确保 N9 端到端用例构造正确。

补签/学分接线与全部模型已确认。写测试前重新精确读取 task.md 的 T6 用例清单（F1–F10/N1–N9 的验收点），保证测试方法与批准口径一一对应。

再读 T6 用例定义主体（约 185–222 行）。

契约与实测冲突点已厘清：N4/N6/N7 的 `readAll`/越权状态变更若用 user4/5，会改写其 30/9 条基线未读，破坏 T9.3 的 426 行 readTime 零差异。按最高优先级红线，这些用例改用零基线全新临时用户（这也正是 T6.8「避免基线干扰」的唯一精确实现），N3/N8 仍保留对 id=4/5 的插入/读取覆盖。该偏离将登记 DV。

现在写 NotificationServiceTest（N1–N9）。

测试类已落盘，但其中若干 DTO/枚举/服务签名是按记忆写的，必须先核对再编译。并行重读 R5 范本与关键契约文件。

范本确认了大部分签名。我的 N 测试还依赖若干通知域精确签名，必须逐一核对接口、DTO、VO 与实体，避免编译错误。

Now write the Feedback test file. Let me carefully construct it.

两个测试类已落盘。写完 F 类后我需要核对几个新模型的确切字段（FeedbackPageVO 的 stat/distribution 访问器、实体字段、signup/credit/checkin 表的 deleteTime 列），避免编译期/运行期偏差。

关键发现：`FeedbackPageVO` 的聚合字段是**平铺**（avgScore/totalCount/scoreDistribution），没有 `getStat()` 嵌套对象——我的 F8/F9 断言写错了，需要修正。先核对 Service 接口签名、PageRequest 字段类型和两张清理表的 deleteTime 列。

核对完毕：四张表都有 `deleteTime`，`listFeedbackVOPage` 返回具体类型 `FeedbackPageVO`（聚合字段平铺，无 `getStat()`）。现在修正 F 测试中的几处错误，并优化 F3（每个无效状态用独立新用户，避免同活动多报名行）与 F4 的 1025 构造。

Now F3 rewrite.

Now F7 user5 signup simplification and pages assertion.

现在修 F8/F9 的聚合访问器（平铺字段，非 `getStat()`）。

F 测试修正完成。编译前先完整复查已落盘的 N 测试类（上轮压缩前写的，尚未编译）。

N 测试整体完整。首次运行前，我要核实三个最高风险点的真实实现：NotificationServiceImpl 的 null 登录防御/校验矩阵/截断/readAll 返回值、MP 自动填充是否覆盖显式 createTime（N3 排序依赖）、manualCheckIn 是否校验签到时间窗（N9）。

NotificationServiceImpl 与 N 测试契约完全对齐（null 登录显式 40100、校验顺序、截断、幂等 readTime、返回 int 均符合）。接着核实自动填充处理器是否覆盖显式 createTime（N3 排序依赖），以及 manualCheckIn 的时间窗校验（N9 风险点）。

两个关键风险解除：项目**没有 MetaObjectHandler**（显式 createTime 会保留，N3 排序成立）；`manualCheckIn` **不校验签到时间窗**（N9 未来活动可用）。再快速核实 admin 越权放行、SqlUtils 对非法排序字段判定、Notification 实体字段。

实现与 N 测试契约一致。再核实 F 测试依赖的三个细节：`ActivityStatusEnum` 的开放状态常量名、FeedbackVO 字段、activity_feedback 表时间列默认值。

发现一个编译错误：`ActivityStatusEnum` 没有 `OPEN` 常量（实际是 WAIT_AUDIT/AUDIT_PASS/PROCESSING/FINISHED/...）。F 测试中 3 处 `OPEN` 需改为 `AUDIT_PASS`（=1，已通过且非已结束，配合未来 endTime 即「未结束」语义）。同时确认学分发放候选包含 status=3。

Let me look at how StudentCreditServiceImpl selects eligible signups.

学分候选严格取 status=3，N9 补签后恰好满足。静态核对完成，现在跑 test-compile 抓两个测试类与主代码（含 T5 后 3 处编辑）的编译错误。

测试编译有 2 个错误，在 F 测试 380/397 行（lambda 内 String 无法转 boolean）。读取出错位置。

找到根因：运算符优先级问题——`PREFIX + "F7-u5".equals(...)` 被解析为 `PREFIX + ("F7-u5".equals(...))`，lambda 返回了 String。需要给字符串拼接加括号。

再扫一遍 F 测试里所有 `-> PREFIX +` 形式，确认没有同类优先级陷阱，然后重新编译。

Good, no more. Re-run test-compile.

编译全绿（主 139 + 测试 14 源文件）。现在定向运行 N1–N9 + F1–F10 共 19 个用例。

重大进展：**NotificationServiceTest 9/9 全部通过**。F 类 10 个用例全部在同一个点 `addSignUp` 抛 BusinessException。需要读 surefire 报告拿真实错误码与消息。

根因明确：`addSignUp` 要求活动处于「报名中状态」，而我的夹具在创建报名**之前**就把活动强制改成了 status=3（已结束）。正确顺序应是「先在默认可报名状态下建报名，再强制活动结束/改时间」。先确认 addSignUp 的状态条件与 addActivity 默认状态。

Confirmed:
- `addActivity` with needAudit=0 → status=AUDIT_PASS(1). 
- `isActivityOpenForSignUp(activity)` — need to see its definition to know whether it checks status AND time window. The error message is status error; let me check the method quickly. It probably returns status==1 (and maybe signup window separately checked below). N9 worked with default status 1.

So the fix is fixture ordering. Let me check `isActivityOpenForSignUp` to be precise.

规则确认：报名要求 activity.status 恰为 1，而 `addActivity(needAudit=0)` 默认正是 1。问题纯粹是夹具顺序。我需要把 F1/F2/F3/F7/F8 改为「先建报名（status=1 期间）→ 再推进活动状态」，并统一修正 helper。先重读相关区段当前文本。

现在按正确顺序重构 F1/F2/F3。

Now F3 restructure.

现在修公共 helper（先报名后结束）、F7（user5 需在结束前报名）和 F8（先建 4 个报名再结束）。

Now F8 restructure. Let me read the current F8 region exactly (around lines 435-470 after shifts).

F8 has an unused `user4` variable too (line 445) — actually it's unused in F8 (the 4 users are fresh). That's just a warning, not compile error. I'll remove it while restructuring.

Replace lines 445-471 region: remove early force finish; split signup creation and feedback insertion with finish in between.

F1/F2/F3/F7/F8 与 helper 的夹具顺序全部修正。先单独重跑 F 类快速迭代（N 已 9/9 绿，最终再合并跑一次留证）。

从 10 个错误收敛到 **2 个失败**（F6 并发、F7 分页隔离），其余 8 个通过。读具体断言。

两个失败性质不同：

1. **F7** 大概率是断言里的活动标题前缀写错（用了计划文档的 `R6-UT-F-`，实际常量是 `R6F-UT-`）。
2. **F6 是真实并发缺陷**：两个事务都插入了活跃评价（返回 2 个 id）。这正是 TD-19 预警的场景——MySQL 唯一索引中 `deleteTime=NULL` 不去重，而行锁内的普通 SELECT 在 RR 隔离级别下可能沿用旧 read-view 看不到对方已提交的新行。

先读 F7 当前断言行与 FeedbackServiceImpl 的锁内查询，精确定位。

F7 确认是标题前缀断言写错。F6 需要看锁内判重查询的具体写法。读 FeedbackServiceImpl 锁内段。

F6 根因在代码层面确认：锁内判重用的是普通一致性读（line 160），而该事务早先的普通 SELECT 已建立 RR read-view，导致拿到活动行锁后仍看不到并发事务刚提交的评价行；加上 `deleteTime=NULL` 在唯一索引中不去重，于是插入第二条活跃行。修复方式是把锁内判重改为 **FOR UPDATE 当前读**（与类 Javadoc 宣称的「SELECT ... FOR UPDATE 锁内判重」设计一致）。先看 `selectIdForUpdate` 的既有实现风格。

`selectIdForUpdate` 是 XML 实现的既有模式。为不突破已批准的 Mapper 方法数（+2），我在 Service 内用 `.last("LIMIT 1 FOR UPDATE")` 把锁内判重改为当前读（最小修复，文件数/方法数不变），并同步修正 F7 标题断言。

重跑 F 类验证两处修复（含主代码重编译）。

F7 已绿，F6 仍失败。读最新断言详情。

F6 仍返回两个不同 id，说明仅改锁内当前读还不够，串行化本身可能未生效。我需要运行时/配置证据，不再猜测。先核查三处：`selectIdForUpdate` 的 XML 是否真有 FOR UPDATE、FeedbackServiceImpl 的事务注解、以及并发测试的实际交错。

**找到 F6 真正根因**：[ActivityFeedbackServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityFeedbackServiceImpl.java#L98-L99) 的 `addFeedback` 方法**漏了 `@Transactional` 注解**（只有 `@Override`，类上也没有）。没有事务，`selectIdForUpdate` 的行锁在语句自动提交后立即释放，两个线程的「查-插」完全交错。我加的锁内当前读是必要的第二道修复，但必须再补回事务边界。先核实 XML 的 FOR UPDATE 与同类服务的注解写法。

证据齐了：XML 的行锁真实有效；FeedbackServiceImpl **全类零 `@Transactional`**，而 R5 的 grantCredit 有标准注解。补上事务边界（与批准规格「事务内 FOR UPDATE」一致）。

事务边界已补。重跑整个 F 类验证 F6 且确认事务未影响其他用例。

F 类 **10/10 全绿**。至此 N=9、F=10 单类均通过。先更新进度，再读 task.md 的 T6/T7 精确要求与日志命名，然后跑 N+F 合并留证与既有测试回归。

T6/T7 口径已确认。现在按 T7.1 跑 N+F 合并最终留证（滚动到 `r6-retest-2.log`，保留首轮红日志），要求 19/0/0。

**T7.1 通过：19/0/0**。接着 T7.2 受影响链路回归（4 个既有测试类），验证 T5 通知旁路未破坏 R3–R5 行为。

**T7.2 回归通过：22/0/0**（CheckIn 7、SignUpConcurrency 2、SignUp 3、Credit 10）。现在 T7.3 全量测试（预期约 55、1 skip）。

**T7.3 全量测试完美命中预期：55/0/0，Skipped 1（CosManagerTest 既有 skip）**，14 个测试类全绿。现在 T7.4 打包并核查 jar 内容。

**T7 全部完成**：全量 55/0/0/1skip；jar 134,122,751 字节（21:59），含两个 Controller、两个 ServiceImpl 与 `ActivityFeedbackMapper.xml`。进入 T8 运行期取证。先做 T8.0 前置复查，并从 R5 取证产物核实真实登录口令与鉴权头名（不臆造）。

环境就绪（Redis PONG、MySQL 8016、Redis 5256、8101 空闲），鉴权头确认为 `X-Login-Token`。R5 目录无 login 命名文件，列出 r5-http 全部产物并在 R5 build 中核实账号口令。

口令以 R4/R5 实证为准：**admin/123456（id1）、r2stu01/r2stu12345（id4）**（摘要中的 000000/R3S01 候选有误，核实避免臆造）。读 R5 的 vars.env 与执行脚本确认 stu02 口令、baseURL、登录响应提取方式。

三个账号全部实证确认。jar 后台启动中（command id `oednqouxzs`）。等待启动就绪并确认 8101 监听。

Jar 冷启动成功：**PID 18576、8101、context `/api`、启动 12.38s**，无 Bean/绑定/循环依赖错误。T8.0 完成。现在 T8.1 抓 api-docs（v2 主证据 + v3 探测）并做 before/after 路径 diff。

v2 文档 87937 字节，v3 如预期 404（勘误佐证已留存）。现在用 Python 做路径 diff 与方法核对。

api-docs 核心结论完美：**49→59，新增恰为批准的 10 个路径、零消失，方法正确（unread/count=GET，其余 POST）**。业务口径我算出 48→58，与计划 47→57 差 1，说明还有一个非 `/api/` 框架键需识别。核对非业务键以精确对账。

只有 `/api/setMenu` 一个非业务路径键，49−1=48，与根 plan 的「47 业务」差 1。读 R5 的 api-docs 计数取证，沿用项目既有对账口径，避免自创算法。

找到口径差异：R5 认定的两个非业务键是 **`/api/`（根）和 `/api/setMenu`**，我先前的过滤把 `/api/` 误计为业务。按项目权威口径重算并更新取证文件。

**T8.1 对账闭环：业务接口 47→57（raw 49→59，扣 `/api/`+`/api/setMenu`），10 个新路径与批准清单完全一致、零消失、方法正确。**

进入 T8.2 夹具与 CN/CF 取证。先创建三个登录请求体（R5 实证口令），随后写分阶段取证脚本。

先实测三个账号登录，确认响应中 `data.loginToken` 路径与 token 形态，再批量建夹具。

三账号登录全部 code=0、id=1/4/5、token 32 位。保存 token，并从 api-docs 提取注册/活动/报名端点的真实路径与方法，避免臆造。

Paths confirmed. Now let me check the register request schema and activity add request schema from api-docs definitions to ensure exact field names over HTTP (especially register checkPassword, and ActivityAddRequest field names which I already used in tests successfully so those are right). Let me check UserRegisterRequest fields quickly via the definitions, and also verify the signup add request field.

Actually the integration tests already proved ActivityAddRequest/SignUpAddRequest fields. For register, the service signature is userRegister(account,pwd,checkPwd); the controller likely binds UserRegisterRequest with userAccount/userPassword/checkPassword. Let me confirm by grep UserController.

注册契约确认（`userAccount/userPassword/checkPassword`）。在编写大批量 HTTP 取证脚本前，我重新精读 task.md 的 T8/T9 用例清单（之前的读取已被清理），确保 T-CN/T-CF 命名与断言逐条对齐、不漏项。

T8/T9 清单已完整重新确认。关键冲突已识别：**T-CN07 原文要求用 stu01 全部已读，但会改写 id=4 的 30 条历史未读、违反 T9.3 的 426 行 diff 为空**——按既定受控偏离，CN07 改用全新临时用户（收尾在该行追加 DV 标注）。

CN11 需要精确的签到/改期请求字段，先读相关 Controller 与 DTO。

`/invalid` 用签到记录 `id`；`/do` 需动态码且要求活动进行中。读 CheckInRequest 与 doCheckIn 窗口/校验，并查 R4 HTTP 取证里可复用的签到码构造方式。

No shell scripts in target with those patterns (R4 evidence may have been cleaned or in different form). Let me search target for any r4 checkin HTTP artifacts (directory listing) and understand getCheckInCode: admin calls GET /activityCheckIn/code?activityId=A → returns CheckInCodeVO with code. So as admin I can fetch the current code, then use stu01 token to POST /do with that code. The code is time-sliced HMAC; fetch-then-use immediately should work.

But /do requires "活动进行中" (activity in progress). Let me read doCheckIn's exact window/status validation to know how to set R6-A times/status. The R5 helper created start=now+48h (future). For /do I need startTime<=now<=endTime and likely status=2 (PROCESSING) or status in (1,2)? Let me read doCheckIn validation.

`/do` 要求活动进行中（status=2 或时间窗覆盖 now）。计划用 CN11② 的同一次 admin 改期把 R6-A 调成「start 略过去、end 未来」，既触发改期通知又满足签到窗口。先确认 editActivity 是否允许开始时间在过去。

editActivity: oldStatus=1 (AUDIT_PASS) is NOT in EDIT_LOCKED_STATUSES (which are 2/3/5 presumably), so edit allowed. `validateActivityFields` may validate time ordering but likely only start<end and signup window ordering, not future. Let me check validateActivityFields for future-time constraints quickly. R3 activity add likely requires times in future; edit validation shared? It calls validateActivityFields(activityEditRequest) — same validator as add. If that requires startTime after now, my past-start edit fails with 40000. Let me check.

校验器不要求时间在未来，只要求 start<end 且 signupEnd≤start，因此 CN11 改期可同时平移报名窗口。确认 HTTP 层 Date 的反序列化格式（Jackson date-format 或既有 body 范本）。

There's an R5 add request body example. Let me read T-CR04-add-A.req.json to copy exact date format and all fields.

HTTP 日期格式确认为 `yyyy-MM-dd HH:mm:ss`。写夹具脚本前先验证 mysql `--login-path` 可用与库名（T0 用过）。

mysql 通道可用。注意 **notification alive 已从 T0 的 426 增至 687**——正是 T7 全量/回归跑 R4/R5 既有测试时 T5 通知旁路产生的残留（摘要 §4.4 已预警），T9 将用「基线 id 差集」兜底清理回 426。先看 R5 的 jpath.py 用法以便复用。

jpath.py 可复用。现在编写 T8.2 夹具脚本（注册 4 个临时用户、建 R6-A/R6-OPEN/R6-END 三活动、报名、SQL 将 R6-END 置为已结束、落全部快照与 vars.env）。

运行夹具脚本。

夹具创建成功：TS=220734；活动 A=410/OPEN=411/END=412；临时用户 950–953；报名 968–975。核对快照确认报名初始状态与 END 结束态。

报名初始全为 status=1，END=412 已置结束态，快照完整。现在编写并运行 CN01–CN10 取证脚本（含 CN07 临时用户偏离、CN03 矩阵、CN06 幂等 readTime 比对、CN10 泄漏扫描）。

运行 CN01–CN10 取证。

CN01–CN04、CN06–CN09 全部符合预期（21 项断言全 PASS）。CN05 脚本因我误用 `pageSize=50`（上限 20）导致 data=null 崩溃，CN10 形状扫描也因此无样本。先核查失败响应与 CN02 各过滤响应、CN06 两次 readTime 原文。

Confirmed:
- CN05 pageSize50 → 40000 "分页大小需在 1~20 之间" (good extra evidence; the CN02-badsize 21 already covers). I'll preserve this as an extra boundary artifact.
- CN06 readTime identical `2026-12-17 22:09:43` after second read → idempotent confirmed with full timestamp.
- NID5=828 still isRead=0 readTime NULL after stu01 attempted read → 40310 correct.

Now check CN02 variant responses code quickly and then write the fix script. Let me check codes via a quick shell loop rather than reading each.

CN02 各过滤均 code=0（type=activity total=2），CN06 两次 readTime 完全一致、828 仍未读，证据有效。现写补正脚本：保留 pageSize=50 的 40000 边界、重发一条 CN05 取证消息给 stu01（原 827 已在同批脚本被 CN08 逻辑删）、修正 CN08 list、校验 CN02 记录归属/过滤、重跑 CN10 扫描。

Wait — the script references `$NID5` in section 3b but vars.env only has NID4/NID5 appended by the first script (yes it appended both NID4 and NID5). And CN05_NID appended during this run. Good. Source vars.env at top reads NID4/NID5 since first script completed and appended. Let me run.

CN01–CN10 全部取证完成且全绿：CN05 七项字段检查 PASS、Long 统一字符串形态（20/0）、CN02 记录级过滤/排序全对、CN08 删除后不可见、泄漏扫描 0。

进入 **T-CN11 端到端**。先精确读 Edit 请求体、CheckInCodeVO、签到/补签/作废/学分 DTO，避免字段名臆造。

CheckInCodeVO field is `code`. CheckInRequest `{activityId, code, location}`. Now read ActivityEditRequest and the manual/invalid DTOs and credit grant request. Let me find them.

ActivityEditRequest extends ActivityAddRequest + id. The add body I have already matches. I just add id and change times.

Need manual/invalid DTO exact names. Let me grep the checkin controller for the request types and endpoints, and read CreditGrantRequest. Also find IdRequest.

CreditGrantRequest confirmed: `{activityId, creditType, remark?, overrideCredit?}`.

Now read ManualCheckInRequest and the code endpoint param name (activityId) and IdRequest field. Let me read ManualCheckInRequest and check the /code controller signature lines 55-70.

Let me quickly confirm ManualCheckInRequest fields and IdRequest field.

ManualCheckInRequest `{activityId, userId, type?}`. IdRequest location unknown — find it.

IdRequest at common. I know from summary it's `{id}`. Quick confirm field type.

全部 DTO 契约确认。编写 CN11 端到端脚本：改期（同时构造签到时间窗）→ 取码 → stu01 扫码签到 → admin 补签 stu02 → 作废 stu02 签到 → 发放学分，并在每步落 HTTP/SQL 证据，最后跑 Q7 与 CN11 新增通知全量转储。

运行前先核实 `student_credit_record` 与 `activity_check_in` 真实列名，避免证据 SQL 报错。

学分列名是 `credit`（非 creditValue），修正脚本两处。

运行 CN11 端到端取证。

CN11 端到端 6 个 HTTP 动作全部 PASS，Q7 聚合与状态流转完全吻合（signup 968=3/969=1；check_in 118 正常态、119 作废态4；credit 176 仅 user4；通知 832–837 六类触发齐全；Q7 activity=4/checkIn=3/credit=1）。控制台中文是 Git Bash 渲染乱码，需确认落盘 SQL 文件编码。

落盘 SQL 均为正确 UTF-8，乱码仅是终端捕获渲染。**CN 域全部完成**。进入 **T-CF00～CF09 评价域**。先精确读评价 Controller、请求 DTO、聚合 VO 与 addFeedback 校验顺序。

Delete uses `DeleteRequest` (not IdRequest) — common.DeleteRequest likely `{id}` too. Good. Let me read FeedbackAddRequest, FeedbackQueryRequest, FeedbackPageVO, FeedbackVO, DeleteRequest, and the service impl addFeedback + listFeedbackVOPage to know exact validation and response shape (especially score type Integer vs BigDecimal, images field, and how public list combines Page + stats).

All DTOs clear. Now let me read the ActivityFeedbackServiceImpl addFeedback and list methods to nail:
- exact validation order and error conditions (esp. score null/type, content length measurement after trim?, images length after normalization)
- eligibility (ended OR status3; signup status 1/3)
- snapshot fields
- list my ordering and VO fields (activityTitle, imageList, createTime/updateTime)
- public stats computation

Let me read the impl.

评价服务逻辑与校验顺序完全明确。读 Mapper XML（Q5/Q6 口径）与 FeedbackVO 字段，确保独立验算与响应断言一致。

评价域契约、聚合 SQL、VO 全部明确。CF00 要求公开列表匿名可达，先确认登录拦截器白名单确实放行 `/activityFeedback/list/page/vo`，避免运行时才发现被拦。

The grep didn't show the interceptor whitelist. Let me check the WebMvc config / LoginTokenInterceptor registration for path patterns and whitelist. Find where addInterceptors is.

拦截器只解析不强制，公开评价端点匿名可达。CF 脚本涉及精确评分集合，先查当前 `activity_feedback` 是否已有 T6 测试残留（T0 基线为 0），以便 CF06 断言基于事实。

发现关键事实：表里有 **4 行 F6 缺陷复现期失败运行的残留评价**（id 2/3→activity271、23/24→286，均 user4、同内容重复），最终修复后的成功运行已自清。这会影响 CF06 总数与 Q4 全局口径。先重读 task.md 的 T8/T9 原文，严格按批准的 Q4/Q8/Q9 作用域执行，不凭摘要。

task 原文明确 **Q4 是全局** `GROUP BY activityId,userId HAVING COUNT(*)>1` 必须 Empty set，且 T9.2 第 2 项预先授权「F 测试数据先查残留再决定手工补清理」。现存 4 行正是 **F6 修复前失败运行遗留的重复活跃行**（id 2/3/23/24，`R6F-UT-...-F6-concur`），会破坏全局 Q4 与 CF06 干净度。先读冻结的 GlobalExceptionHandler 预判类型不匹配响应，再写「先取证后逻辑清理」的卫生步骤。

GlobalExceptionHandler 仅处理 BusinessException/RuntimeException；`HttpMessageNotReadableException` 会落入 RuntimeException → 预期 code=50000/HTTP200（冻结既有行为，实测登记 DV）。

先执行独立的「F6 残留取证→逻辑清理→Q4 预检」卫生步骤（只 UPDATE deleteTime，物理保留，T9 统一对账）。

Run hygiene.

**重要发现（TD-19 新侧面）**：批量逻辑删 4 行残留时触发唯一键冲突 `Duplicate entry '271-4-2026-12-17 22:19:20' for key uk_activity_user_feedback`——唯一键含 `deleteTime`，同一语句把同组两条重复活跃行置成**相同** deleteTime 反而相撞（NULL 之间不去重，但两个相同非空时间去重）。UPDATE 原子回滚，4 行未变。生产 `deleteFeedback` 按单 id 删除不受影响；清理这批历史重复组需逐行、错秒删除。先固化冲突证据，再逐行间隔删除。

Error: {"code":4008,"message":"Your requests have exceeded the quota."}

---

**User**

Continue

**Assistant**

继续 R6 T8 评价域取证。先运行刚写好的 F6 残留错秒清理脚本。

F6 残留 4 行已错秒逻辑删除（Q4 预检 Empty）。注意系统时间已跨天到 **2026-12-18 08:37**（会话压缩间隔较久），需先确认后台 jar 仍存活、8101 仍监听、token 仍有效，再继续 CF 取证。同时复核评价「已结束」判定口径。

环境在会话间隔发生变化：**jar（8101）与 Redis（6379）均已停止**，MySQL 8016 仍在。磁盘证据与 DB 夹具都在。先排查残留 java 进程、jar 日志结尾与 Redis 启动方式，然后按纪律重启 Redis + jar 并重新登录。

Wait for redis then PONG, and start jar. Let me ping with retries.

等待 jar 启动并轮询日志。

Jar 重启成功（**新 PID 4008**，8.62s，无异常；新后台 command id `hsrfdooxqc`，Redis `gslmpgyaxd`）。Redis 重启后旧 token 失效，用已留存的登录 body 重新登录全部 7 个账号并复核夹具状态。

全部 7 账号重登成功、新 token 有效；夹具完整：411 仍报名中（CF01）、412 已结束（CF02–CF08 专用）、968=3 其余报名=1、feedback 表 alive=0。410 已被定时任务推进到 status=2（结束时间也已过，CN11 证据此前已落盘，不受影响）。

重读评价请求 DTO/Controller/Service 关键段，确保 CF 脚本断言与校验注解精确。

Controller 无 `@Valid`，校验全在 Service 手工抛出。完整读 ServiceImpl 与 FeedbackQueryRequest、FeedbackVO，确认校验顺序与 my-list 字段。

Service 逻辑完全确认。关键安全点：`score=2.5` 在 Jackson 默认 `ACCEPT_FLOAT_AS_INT` 下可能被截断为 2 而**写入**，故类型不匹配探针必须用无资格用户/不存在活动，避免污染 CF07 评分集。再读 Mapper XML 与 VO/DTO 字段以对齐 Q5/Q6 和断言。

全部契约与边界明确。编写 CF00–CF06 取证脚本（含报名状态矩阵、CF03/04 同 id 覆写与时间戳比对、CF05 安全的类型探针、CF06 双行分页）。

运行 CF00–CF06 取证脚本。

17 项断言全过，但有 3 个待核查点：CF00 avgScore 形态断言、CF04 时间比对脚本读到 GBK 编码的中文列、CF06 分页组合断言误报 FAIL。逐一检查原始证据文件。

三点核查清楚，均非产品缺陷：

1. CF00 实际 `"avgScore":0.00` 正确，是我的 Python 断言把 `str(0.0)` 漏配；
2. CF05 类型探针得到关键 DV 证据：**2.5 被 Jackson 截断为 2 → 40315（未写入）**；`"x"` → HTTP 200 业务 **50000**（冻结的全局处理器兜底）；
3. CF06 实际完美：`pages="2"`、p1=104/p2=103 不相交；失败仅因全局 Jackson 把 long 型分页字段也序列化为**字符串**，断言用了 int 比较。

另外发现 mysql 客户端重定向输出为 GBK（HTTP JSON 均为 UTF-8 正常）。先诊断证据文件编码范围，并用 ASCII SQL 补 CF04 时间比对、重算两处验证文件。

Error: {"code":4008,"message":"Your requests have exceeded the quota."}

---

