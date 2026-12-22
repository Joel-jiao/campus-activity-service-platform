# R5 学生学分与门禁 G6 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R5 学分（M6 模块 + G6 门禁）**。总纲 [plan.md](../../plan.md) §4「R5 学分」（L265-L271）、§8「下一步」（L392-L403）；权威契约 [plan-backend.md](../2026_12_16/plan-backend.md) §5.2.6（L497-L505）、M6 任务（L659-L666）、错误码 §5.4（40320，L557）；执行手册 [agent.md](../../agent.md) §5/§6/§8/§10 |
| 主题前缀 | `R5-student-credit-16-59-53`（三件套共用，后续 task/build 不另取时间戳） |
| 落盘目录 | [doc/2026-12-17/](./)（连字符日期目录；[doc/2026_12_16/](../2026_12_16/) 为下划线历史归档，**只读不改、不再新增**） |
| 编写时间 | 2026-12-17 16:59:53（Git Bash `date` 实测） |
| 入口条件 | 根 plan **v2.4**（R4 于 2026-12-17 达成 G5）；业务接口 **42** 个（`/v2/api-docs` 原始 44 paths 键扣 `/api`、`/api/setMenu` 两个历史键，沿用 DV-R3-05 口径）；全量测试 **26** 方法（25 执行 + 1 skipped：`CosManagerTest` 既有跳过）；Git HEAD `3173ee8`（工作区 66 条变更均为 R1–R4 累计未提交与根模板 ` D build.md` 历史状态，非 R5 新增） |
| 出口门禁 | **G6：重复发放「成功 0 / 跳过 N」；汇总与明细一致**（总纲 L271）。展开为下文 §1.2 的 G6-1～G6-10 可测判据；**G6 不过不进 R6（B9）** |
| 本轮交付 | **仅本 plan 文档**。按 [plan.md](../../plan.md) §0.2 规程，Plan 评审批准后才写同前缀 `-task.md` 并进入编码；本轮不改代码、不写 task/build、不回写根 plan（回写是 build 完成后的强制动作，v2.4→**v2.5**） |
| 上游交接 | [R4 build §10 对 R5 交接](./R4-check-in-11-57-01-build.md)（L396-L408）、[R4 plan §9 交接备忘](./R4-check-in-11-57-01-plan.md)、根 plan §8 八条启动指引（本方案 §2.4 逐条接收） |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

> 评审方式：可直接在本文档批注，或在对话中按编号回复「D-x 选 B / 修改为 …」。未提出异议的条目按「本 plan 默认方案」执行；实现期若被迫偏离，走 `DV-R5-NN` 受控偏离通道（不涂改已批准口径）。

| 编号 | 决策点 | 事实/冲突（均为 2026-12-17 当日实测/原文核对） | 本 plan 默认方案（批准即授权） |
| --- | --- | --- | --- |
| **D-0** | 写库安全、测试隔离与开工备份 | 本阶段将对 `student_credit_record` 批量 INSERT（当前 **0 行**），并产生 R5 测试活动/报名/签到/用户数据。红线：零 DDL、不执行 [create_table.sql](../../sql/create_table.sql)（含 9 条 DROP TABLE，RK-01）、零物理 DELETE/TRUNCATE；测试数据用 `R5`/`r5` 前缀+时间戳；清理只走 MP 逻辑删除或带主键+前缀条件的 `UPDATE ... SET deleteTime=NOW()`；保护 id=1 admin、id=4 `r2stu01`（学号 R3S01）、id=5 `r2stu02`（R3S02）与种子活动 id=1/2 | 同 R2–R4 安全口径。Task T0 先做一次例行备份：`mysqldump --login-path=casp casp_db` 落 `target/r5-backup/casp_db-pre-r5-<ts>.sql`（mysqldump 全路径 `/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe`；该目录在工作区内、不进 git，收尾**不跑 clean** 故保留）。备份失败不阻塞编码，但 HTTP 写库取证前必须补齐或由用户确认豁免。清理顺序固定为 学分→签到→报名→活动→R5 用户，每步先 SELECT 计数、记录影响行数、清理后残留扫描为 0 |
| **D-1** | 重复发放的产品语义与错误码 40320 去留 | 归档 [plan-backend.md](../../doc/2026_12_16/plan-backend.md) L501 与总纲 L267 要求批量接口幂等、重复时「成功 0/跳过 N」；但 [ErrorCode.java](../../src/main/java/com/yupi/springbootinit/common/ErrorCode.java) L32 已预定义 `CREDIT_GRANTED_ERROR(40320,"该活动学分已发放，请勿重复发放")`（归档 §5.4 L557 同文）。若批量接口对重复整体抛 40320，则与 G6 明文判据冲突 | **`/grant` 永远返回 HTTP 200 + `CreditGrantResultVO(totalCount,successCount,skipCount)`**：候选 N 人全部已有有效学分时返回 `{totalCount:N, successCount:0, skipCount:N}`，不抛 40320；部分新增部分重复时成功/跳过分别计数。**40320 在 R5 不抛出**（保留给未来可能的「单条发放/整单不可重复」端点），在 build 与根 plan §2.3 登记该裁决，避免后续误接 |
| **D-2** | 唯一键对活跃行不去重——并发幂等机制（**本阶段最关键实测发现**） | 真实库 `SHOW INDEX FROM student_credit_record`：唯一键 `uk_user_activity_credit(userId, activityId, creditType, deleteTime)`，`deleteTime` 列可空。当日 16:52 用同构临时表实测：连续 INSERT 两行 `(1,10,'second_class',NULL)` **均成功**（`COUNT(*)=2`）；而两行非空相同 `deleteTime` 才撞 `ERROR 1062`。结论：**MySQL 唯一索引允许多个 NULL，deleteTime=NULL 的活跃记录不受该唯一键去重保护**；`DuplicateKeyException` 只可能在极端的非空 deleteTime 同值碰撞时出现，不能作为并发重复发放的主防线。总纲 §8.3「唯一键 + DuplicateKeyException 计入跳过」的表述对活跃行不充分 | 三层幂等：① `/grant` 事务内首条语句对活动行加悲观行锁——[ActivityMapper.java](../../src/main/java/com/yupi/springbootinit/mapper/ActivityMapper.java) 与 [ActivityMapper.xml](../../src/main/resources/mapper/ActivityMapper.xml) **追加** `selectIdForUpdate`（显式列 `SELECT id, organizerId, credit FROM activity WHERE id = #{id} AND deleteTime IS NULL FOR UPDATE`，守 agent.md §6.4 自定义 SQL 禁 `SELECT *`；返回 `Activity` 仅填充 id/organizerId/credit 三列——主键定位的当前读即对该行加 X 锁，organizerId 用于权限、credit 用于默认学分值），同一活动的并发发放串行化，不同活动不互斥；② 锁内一次性查出本活动+类型的有效学分 `userId` 集合，内存判重，已存在计入 skip；③ 逐条 INSERT 仍 `try/catch DuplicateKeyException` 兜底计入 skip（防御非空 deleteTime 碰撞/未来隔离级别变化）。新增集成测试 `concurrent_doubleGrant_serialized`（2 线程 CountDownLatch 同发同活动同类型，断言有效学分恰 N 行、两返回 success 之和=N、skip 之和=N、无异常）。**登记 TD-19（草案）**：可空 deleteTime 唯一键对活跃行无库级去重（signup/checkin 同构键同性质，R3/R4 靠应用状态机+复用行保证），R5 靠活动行锁覆盖单实例；多实例部署（R9）需评估增量 DDL（如生成列 `activeFlag` + 唯一索引）或分布式锁，本阶段守零 DDL 不处理 |
| **D-3** | 发放人群与候选计数口径 | 总纲 L267/L398 严格要求仅 `activity_sign_up.status=3`（已签到）；R4 后 `1→3` 入口只有 `/activityCheckIn/do`、`/manual`，`/invalid` 会 `3→1` 回退；`status=4` 爽约不占名额、不进名单（DV-R4-03）。真实库当日有效报名 `status=3` 计数为 **0**（R4 夹具已清理）。理论上同 user 对同活动存在多条报名行的可能（历史复用逻辑保证通常唯一，但应用层不依赖该假设） | 候选集 = `activity_sign_up` 中 `activityId=? AND status=3 AND deleteTime IS NULL`（MP 逻辑删除自动追加），按 `userId` 用 LinkedHashMap **去重**（同一人多条 3 行只发一次，防学分唯一业务键重复）；`totalCount` = 去重后候选人数；`totalCount = successCount + skipCount` 作为响应自洽断言与测试断言。不额外校验活动状态（已结束活动正是学分发放主场景，活动 status=3 不拦截；活动不存在/已删除才 40400） |
| **D-4** | 学分取值、精度与 0 值 | 归档 L501 入参 `CreditGrantRequest(activityId, creditType, remark, overrideCredit?)`；总纲 L268「credit 优先请求覆盖值，否则取 `activity.credit`」。表结构 `credit decimal(5,2) NOT NULL DEFAULT 0.00`；种子活动 id=1 credit=2.00、id=2 credit=1.50 | ① `overrideCredit` 为 null → 用活动 `credit`；非 null → 用覆盖值（同事务内已锁活动行，取值稳定）；② 校验：非空时必须 `>= 0` 且 `<= 99.99`、小数位 ≤2（`BigDecimal.scale()`，拒绝 `2.345`，**不做静默四舍五入**，错误消息明确「学分最多两位小数」），最终统一 `setScale(2, RoundingMode.HALF_UP)` 落库；③ **允许 0.00**（与 DDL 默认一致，如志愿时长为 0 的记录仍可作为成绩单行）；④ 不做「覆盖值与活动值差异过大」二次确认（批量管理操作，留痕靠 remark 与 R7 审计 TD-18） |
| **D-5** | 五个端点的权限矩阵与越权错误码 | 归档 L501-L505：grant=发起人/管理员；我的分页/汇总=登录；管理端分页/导出=管理员。实测 [AuthInterceptor.java](../../src/main/java/com/yupi/springbootinit/aop/AuthInterceptor.java) L55/L65：`@AuthCheck(mustRole="admin")` 失败抛 `NO_AUTH_ERROR`=**40101**；未登录经 `userService.getLoginUser` 抛 **40100**；行级越权沿用报名域 `loadAndCheckActivityOwner` 范式抛 `NOT_OWNER_ERROR`=**40310**（[ActivitySignUpServiceImpl.java](../../src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) L473-L483） | 严格区分三类码：**匿名→40100**；登录学生访问 `@AuthCheck(admin)` 的 `/list/page/vo`、`/export`→**40101**；登录学生对他人活动调 `/grant`→**40310**（grant 不加 `@AuthCheck`，在 Service 内做发起人/管理员行级判定，与签到/报名域一致，保证发起人可授权）。`/my/*` 强制使用登录人 id，请求体夹带 `userId` 一律忽略（防水平越权）。`/list/page/vo`、`/export` 控制器加 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)` |
| **D-6** | 查询模型、分页上限、排序与 VO 装配 | 归档仅给 `CreditQueryRequest` 名称未给字段。参考最新 DTO [CheckInQueryRequest.java](../../src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInQueryRequest.java)（extends PageRequest、字段级中文 Javadoc）与 [SignUpQueryRequest.java](../../src/main/java/com/yupi/springbootinit/model/dto/signup/SignUpQueryRequest.java)；分页基类 [PageRequest.java](../../src/main/java/com/yupi/springbootinit/common/PageRequest.java)（current=1/pageSize=10/sortField/sortOrder=asc）；[ActivityConstant.java](../../src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) L17 `MAX_PAGE_SIZE=20`、L22 `ADMIN_MAX_PAGE_SIZE=100` | `CreditQueryRequest extends PageRequest` 字段：`Long userId`（**仅管理端 `/list` 生效**；`/my` 忽略并覆盖为登录人）、`Long activityId`（可选精确）、`String creditType`（可选，非空必须命中 [CreditTypeEnum](../../src/main/java/com/yupi/springbootinit/model/enums/CreditTypeEnum.java)，否则 40000）、`String keyword`（可选，`studentNo`/`userName` 分组 OR 模糊）、`Date acquireTimeStart/acquireTimeEnd`（可选获得时间闭区间，start>end 报 40000）。**所有分页端点 pageSize 统一 1~20**（不向管理端开放 100：成绩单数据敏感且 R3/R4 名单均用 20，`ADMIN_MAX_PAGE_SIZE` 本阶段不引用）。排序白名单 `acquireTime,createTime,credit,id`，默认 `acquireTime DESC, id DESC`；非法 sortField 回落默认（沿用 `SqlUtils.validSortField` + 白名单双保险）。`CreditVO` 字段：记录全业务列 + `creditTypeText`（枚举中文）+ `activityTitle`（批量 IN 活动装配，**禁止 N+1**，仿 `buildSignUpVOList` L415-L444）；活动被逻辑删除时标题为 null（与 R3 报名 VO 同行为，不跨 deleteTime 查标题） |
| **D-7** | 汇总契约 `CreditSummaryVO` 形态 | 归档 L503「按 creditType 汇总」。表 `credit decimal(5,2)` 混合三种语义：second_class/comprehensive 是学分、volunteer 实际存志愿时长小时数（枚举 Javadoc L21 已注明），跨类型直接求「总学分」语义不纯 | 新增**独立** VO 类（不用静态内部类，规避 MyBatis `resultType` 对 `$` 内部类的实例化风险）：`CreditSummaryVO { BigDecimal totalCredit; Integer totalCount; List<CreditTypeSummaryVO> typeList; }`，`CreditTypeSummaryVO { String creditType; String creditTypeText; BigDecimal totalCredit; Integer count; }`。`typeList` **固定按枚举顺序返回 3 项**（无记录补 0，前端可直接渲染）；`totalCredit` = 三项 `totalCredit` 数值合计，字段 Javadoc 明确「混合单位数值合计，志愿时长为小时口径，前端应以 typeList 分项展示为主」；`totalCount` = 三项 count 之和。汇总 SQL 放**新建** [StudentCreditRecordMapper.xml](../../src/main/resources/mapper/StudentCreditRecordMapper.xml)：`SELECT creditType, IFNULL(SUM(credit),0) AS totalCredit, COUNT(*) AS count FROM student_credit_record WHERE userId=#{userId} AND deleteTime IS NULL GROUP BY creditType`（别名全 camelCase，因 `map-underscore-to-camel-case:false`）；Service 负责补零与合计，另用 `selectCount` 交叉校验 totalCount |
| **D-8** | 导出契约（列、上限、文件名、错误前置） | 归档 L505 仅写「Excel 流」。直接复用 R3 已验收范式：控制器 [ActivitySignUpController.java](../../src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java) L132-L150（先 `listExportRows` 完成全部校验再设响应头、`URLEncoder` 文件名 + `filename*=UTF-8''`）、Service L377-L398（先 count 拦截 10000、再 `last("LIMIT 10000")` 兜底、VO→ExcelVO `BeanUtils.copyProperties`）。EasyExcel 3.1.1 已在 pom（R3 引入），**零依赖变更** | 新增 `CreditExcelVO`（`@ExcelProperty` + `@ColumnWidth`，样式对齐 `SignUpExcelVO`，Task 期先 Read 对照）7 列：**学号、姓名、活动标题、学分、类型（中文 text）、获得时间（yyyy-MM-dd HH:mm:ss）、备注**。导出条件与 `/list/page/vo` 完全一致（管理端，含 userId/activityId/creditType/keyword/时间区间），不分页但受 **`CREDIT_EXPORT_MAX_ROWS=10000`** 上限保护（在 [ActivityConstant.java](../../src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) R5 段新增常量，与 `SIGN_UP_EXPORT_MAX_ROWS` 同值不同域）。sheet 名「学分记录」；下载文件名 `学分记录-<yyyyMMddHHmmss>.xlsx`，ASCII fallback `student-credit-<ts>.xlsx`。所有校验（含 @AuthCheck）通过后才写响应流，失败由全局异常处理返回 JSON（R3 已验证） |
| **D-9** | 是否接入学分发放通知 | 根 plan §8.6（L401）：学分发放结果通知与签到类通知一并作为 **R6** `NotificationService` 统一入口候选接入点，「R5 不预留半成品」；[NotificationService.java](../../src/main/java/com/yupi/springbootinit/service/NotificationService.java) 已有 R2 最小 `send/sendBatch` 落库能力，但查询/已读在 R6 | **R5 `/grant` 不调用 NotificationService、不写 notification 表、不新增通知类型常量**；在 build §10 向 R6 交接：建议触发点为 grant 事务提交后按 success 明细发送（标题如「学分发放通知」，bizType=`studentCredit`、bizId 取活动 id 或批次），失败不影响发放主事务（afterCommit/try-catch 范式归 R6 统一设计） |
| **D-10** | 快照列、时间列与备注写入细节 | 表含 `studentNo/userName` 快照列（实体 L39/L44）；全项目无 `MetaObjectHandler`、无 `setCreateTime` 调用（当日 Grep 0 命中），createTime/updateTime 依赖 DDL `DEFAULT CURRENT_TIMESTAMP`/`ON UPDATE`；`acquireTime` 为 NOT NULL 业务列；`remark varchar(512)` | ① `studentNo/userName` **优先取报名行快照**（`ActivitySignUp` 同名列，R3 报名时已从 user 快照），若为空再用候选 userId 批量 IN 查 user 兜底（一次查询，不逐条）；② `acquireTime` 显式 `new Date()`（发放时刻，与 DB 默认同时区，但保证 Java 侧可断言）；③ `remark` 先 `StringUtils.trimToNull`，空串归 null，非空长度 ≤512 否则 40000；④ `createTime/updateTime/deleteTime` 不手动 set，交 DB 与 `@TableLogic`；⑤ 插入实体不设 id（IdType.AUTO 回填） |
| **D-11** | 自动化测试与 HTTP 取证形态 | R4 测试范式：`@SpringBootTest` 真实库集成测试 + `CheckInCodeManagerTest` 纯单测；本阶段无新算法类（枚举既有、汇总为 SQL），故不强制纯单测。全量基线 26 方法 | 新增 **1 个测试类** `StudentCreditServiceTest`（`src/test/java/com/yupi/springbootinit/service/`），预计 **10 个用例**（清单见 §5.1），覆盖发放/幂等/覆盖值/权限/并发/我的分页/汇总/管理端过滤/导出映射/逻辑删除后重发。不构造 10001 行测导出上限（与 R3 同构逻辑已被 R3 验证），改为常量断言 + 代码审查，并在 build 如实标注该分支未在 R5 自动化重放。HTTP 取证用例编号 **T-CR00～T-CR18**（CR=credit，区别于 R4 的 T-Cxx），原始文件落 `target/r5-http/`。全量总数预期 36 方法（35 执行 +1 skipped），**最终以 surefire 实测为准**，plan 不写死 |
| **D-12** | 环境前置：Redis 当前未运行、MySQL CLI 不在 PATH | 当日 16:56 实测：`redis-server.exe` 进程不存在、6379 无 LISTENING；而登录签发依赖 [LoginTokenManager.java](../../src/main/java/com/yupi/springbootinit/cache/LoginTokenManager.java) L47-L55 写 `StringRedisTemplate`，[UserServiceImpl.java](../../src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) L229-L230 注释明确「Redis 不可用：token 通道快速失败…不降级放行」。`mysql` 命令不在 Git Bash PATH（`mysql: command not found`），但登录路径 `casp` 可用 | ① 编码与 `mvn test` 集成测试不依赖外部 Redis（测试若启上下文连接 Redis 的行为以实测为准；R3/R4 集成测试在相同栈下可跑，若上下文因 Redis 失败再按实测处理并登记）；② **HTTP 取证启动 jar 前必须有 Redis**：Task T9 先复查 6379，若仍未运行，优先请用户启动其本机 Redis；经用户同意后也可由 Agent 用本机 `redis-server` 后台启动（只负责启动，**收尾不停止**——按用户本机服务对待，与 MySQL 同）；③ 所有 mysql/mysqldump 用全路径或在命令内 `export PATH="$PATH:/c/Program Files/MySQL/MySQL Server 8.0/bin"`；④ 端口 8101 取证前必须 FREE（17:46 复核仍 FREE），自建 jar 收尾 StopCommand 停掉，MySQL(3306/33060；编写时 16:56 为 PID 8048、审批前 17:46 复核为 PID 8016，期间服务重启过，PID 以取证时实测为准、一律禁杀) 与 Redis(6379) 一律禁杀 |
| **D-13** | 零变更面（不做范围） | B1-B9 与根 plan §8 多次强调防蔓延 | R5 **不修改** pom.xml、`application*.yml`、[create_table.sql](../../sql/create_table.sql)、启动类、全局异常、拦截器注册（CorsConfig）、User/Activity/签到/报名既有行为；允许的既有文件修改仅 4 处追加：`ActivityConstant`（R5 常量段）、`ActivityMapper.java` + `ActivityMapper.xml`（FOR UPDATE 一个方法）、`StudentCreditRecordMapper.java`（追加汇总方法，P0 骨架填充）。**不新增**错误码（40320 已存在但不抛）、不引新依赖、不新增定时任务/Job、不做学分编辑/作废/申诉/单条删除端点、不做前端页面、不做 R7 多维看板、不做 R6 通知、不做学分审批流；不 git commit |
| **D-14** | 清理顺序、保留账号与取证时点 | 根 plan L402 与 R4 build §7：R4 数据已全部逻辑删除、账号 1/4/5 保留；学分表当前 0 行。学分清理依赖 R5 活动 id 集合（学分表无 R5 前缀标题列，只能按 activityId IN 精确范围） | ① 所有 R5 活动由 admin 经 `/activity/add` 创建并记录 id 到 `target/r5-http/T-CR04-activity-ids.txt`（或 SQL 按 `activityTitle LIKE 'R5-%<ts>%'` 反查 id 集合，双保险）；② 清理 SQL 全部带 `activityId IN (R5 ids)` 或主键/前缀条件：先 `student_credit_record`（预期 4 行：A 活动 2 人 × 2 类型；以实际用例为准），再 `activity_check_in`、`activity_sign_up`、`activity`（标题前缀），最后 R5 用户 `r5stu01`（按 id，**绝不按用户名前缀误删 id=4/5**，删除前列出 id/studentNo 二次核对）；③ 清理后逐表残留扫描（R5 有效行=0），物理行保留并记录 deleteTime 终态；④ 查询/导出/汇总取证必须在清理前完成 |
| **D-15** | 阶段收尾与版本回写 | 根 plan §0.2 法定回写 + 本技能 [root-plan-writeback.md](../../.trae/skills/casp-stage-workflow/references/root-plan-writeback.md) W1-W10 | Build 完成后根 plan v2.4→**v2.5**：表头（42→47 接口、26→实测测试数）、§2.1 交付行、§2.2 盘点（新增 Controller/Service/Impl/DTO×2/VO×5/XML×1、修改 4 文件）、§2.3 G6 闭环段 + D-1/D-2 裁决引用块、§2.4 新增 **TD-19**（唯一键 NULL/多实例）、§3 R5 行完成、§4 改写为已完成、§7 看板挂三件套、§8 重写为 R6 启动指引（通知+评价：47→? 接口以归档 §5.2.7/§5.2.8 复核）、§9 追加 v2.5 变更行；回写后一致性 Grep 旧计数/旧状态 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标（M6 学生学分）

1. **新增 5 个 HTTP 接口**，业务接口总数 42→**47**（api-docs 原始键预期 44→49，仍扣 2 个历史键；以冷启动实测为准）：

| # | 方法/路径 | 鉴权 | 入参 | 出参 |
| --- | --- | --- | --- | --- |
| 1 | `POST /studentCredit/grant` | 发起人/管理员（Service 行级，40310） | `CreditGrantRequest` | `BaseResponse<CreditGrantResultVO>` |
| 2 | `POST /studentCredit/my/list/page/vo` | 登录（强制本人） | `CreditQueryRequest` | `BaseResponse<Page<CreditVO>>` |
| 3 | `GET /studentCredit/my/summary` | 登录 | 无（GET） | `BaseResponse<CreditSummaryVO>` |
| 4 | `POST /studentCredit/list/page/vo` | 管理员（`@AuthCheck`，40101） | `CreditQueryRequest` | `BaseResponse<Page<CreditVO>>` |
| 5 | `POST /studentCredit/export` | 管理员（`@AuthCheck`，40101） | `CreditQueryRequest` | xlsx 流（失败回 JSON） |

2. **一个领域 Service**：`StudentCreditService` + `StudentCreditServiceImpl`（extends MP `ServiceImpl<StudentCreditRecordMapper, StudentCreditRecord>`），承载发放事务、两类分页、汇总、导出取数；Controller 只做参数接收、登录解析、导出流（薄控制器，对齐 R3/R4）。
3. **幂等发放主链路**：活动行锁 → 严格 `status=3` 候选（按 userId 去重）→ 内存判重 + `DuplicateKeyException` 兜底 → 快照落库（学号/姓名/学分/类型/获得时间/备注）→ 成功/跳过计数。
4. **成绩单读模型**：本人分页（强制 userId）、按类型汇总（固定三项补零）、管理员全校分页（多维过滤）、EasyExcel 导出（上限 10000、错误前置）。
5. **G6 证据包**：10 个集成测试用例、T-CR00～T-CR18 HTTP 取证、SQL 独立对账（汇总=明细、候选=成功+跳过、残留=0）、并发幂等证据、清理与凭据记录。

### 1.2 G6 出口判据（全部可测，build §0 逐条对照）

| 编号 | 可测判据 | 证据形式 |
| --- | --- | --- |
| G6-1 | 仅 `status=3` 获得学分：同活动构造 3/3/1 三条报名，grant 后恰 2 条学分；`status=1/2/4/5/0` 均不发放 | `StudentCreditServiceTest#grant_onlyCheckedInUsers...` + T-CR04/05/08 + 对账 SQL |
| G6-2 | 正常发放字段正确：学分取活动值（2.00）、type/快照/acquireTime/remark 落库，deleteTime NULL，id 回填 | 集成测试断言 + T-CR05 响应与整行字段 SELECT 摘录 |
| G6-3 | 覆盖值与校验：overrideCredit=3.50 生效；非法 type/负/超 99.99/三位小数/超长 remark/空 activityId/不存在活动分别得 40000/40400 | 集成测试 + T-CR03 响应矩阵 |
| G6-4 | **重复发放幂等（G6 核心）**：第二次同参 grant 返回 `{totalCount:N,successCount:0,skipCount:N}`，有效学分行数与 id 集合不变；不同 creditType 互不影响（同活动 second_class 与 comprehensive 各发 N） | T-CR06/07 + `grant_repeat_idempotent` 测试 + SQL 计数 |
| G6-5 | **并发双发放不产生重复活跃行**：2 线程同时 grant，有效行恰 N，两响应 success 之和=N、skip 之和=N，无 500/死锁残留 | `concurrent_doubleGrant_serialized` surefire 报告 + 测试日志 |
| G6-6 | 我的成绩单：强制本人（夹带他人 userId 无效）、creditType/keyword/分页/时间区间过滤生效、pageSize=21 与非法 type 返回 40000、VO 含 activityTitle/creditTypeText | `myPage_*` 用例 + T-CR10/11 |
| G6-7 | **汇总与明细一致（G6 核心）**：`/my/summary` 三项 total/count 与 SQL `GROUP BY` 逐值相等；无记录类型补 0；totalCount=明细分页 total | `summary_*` 用例 + T-CR12/13/17 + 独立 SQL |
| G6-8 | 权限矩阵：匿名 5 端点全 40100；学生 `/list`、`/export` 得 40101；学生 grant 他人活动得 40310；发起人本人 grant 与管理员全通 | T-CR01/02/14 + 集成测试权限用例 |
| G6-9 | 管理端分页与导出：过滤条件全部命中；导出 xlsx 可打开、7 列表头与行数（数据行=筛选数）正确、Content-Disposition 含 .xlsx；超 10000 分支有常量与代码审查证据 | T-CR15/16 + `exportRows_*` 测试 + 导出文件解压/共享字符串校验 |
| G6-10 | 工程与收尾：全量 `mvn test` 0 Failures/0 Errors（skipped 仅既有 1 个并说明）；`mvn package` 成功；jar 冷启动 Started 且 api-docs 业务键=47；对账全 Empty/计数相等；R5 数据逻辑清理残留 0；token/口令文件清除复扫 0；自建 jar 停止、8101 FREE、MySQL/Redis 存活；根 plan 回写 v2.5；未 commit | surefire/打包/启动日志、T-CR00/17/18、build §2/§6/§7/§9、根 plan §9 |

### 1.3 明确不在本阶段范围（防蔓延）

1. 学分记录的编辑、作废、删除、申诉、复核/审批流（归档无对应端点；未来如需要另立阶段，作废审计归 R7 `operation_log`）。
2. 学分发放/签到/补签/作废/爽约的**通知**与通知查询（R6/M7，D-9）；评价模块（R6 后半）。
3. 前端/小程序页面（本仓库为后端工程；R8 小程序仅复用后端接口，不在本轮）。
4. 定时任务：学分发放是管理端同步批量动作，无 Job、无 cron。
5. 管理端多维统计看板（学院/班级/时间趋势/活动排行）归 R7；`CreditSummaryVO` 仅服务学生本人成绩单。
6. 增量 DDL、唯一键改造、分布式锁（D-2 登记 TD-19，R9 多实例时评估）。
7. 对 R1–R4 已验收接口行为的任何修改（4 个追加型文件除外，见 D-13）；不新增错误码、不引依赖、不改配置。
8. 不执行 git add/commit/push（用户当轮明确要求除外）；Plan 阶段不写 task/build、不回写根 plan。

---

## 2. 现状核对结论（2026-12-17 当日实测）

### 2.1 仓库 / Git / 进程 / 环境

- 工作区根 `d:\Code\campus-activity-service-platform`；Git Bash（Windows）。`git log --oneline -3`：`3173ee8 docs: 补充 P0-03 Git 基线已完成记录`、`24a758b chore: 初始化仓库并提交 P0 工程基线…`（仅 2 个提交，与 R4 收尾一致）。`git status --short | wc -l` = **66**：R1–R4 累计未提交的 M/?? 文件 + 历史 ` D build.md`（根目录模板删除状态，R4 前就存在，**不恢复、不提交**）；R5 尚未产生任何改动（`.trae/` 技能目录为上一轮新增未跟踪）。
- `doc/2026-12-17/` 已有 R2/R3/R4 三件套（R4 build 44324B 为最新收尾文档）；无任何 `R5*` 文件（16:53 实测）。
- 端口：**8101 FREE**（无自建 jar 残留，与 R4 收尾 StopCommand 一致；17:46 复核仍无 LISTENING）；MySQL **3306/33060 LISTENING**（16:56 实测 PID 8048，**17:46 复核为 PID 8016**，期间 MySQL 服务重启过，端口/登录路径/数据均正常，PID 漂移不影响方案）；**Redis 6379 未监听、redis-server 进程不存在**（16:56 与 17:46 两次实测一致，D-12，HTTP 取证前置）。
- JDK：`C:\Users\joel\.jdks\corretto-1.8.0_514`（Java 8）；新 Shell 必须 `export JAVA_HOME=...`（环境不持久，R4 踩过 JAVA_HOME 缺失）。Maven Wrapper `./mvnw.cmd`；MySQL CLI 不在 PATH，用 `/c/Program Files/MySQL/MySQL Server 8.0/bin/` 全路径，`--login-path=casp` 凭据可用（16:50 实测查询成功）。

### 2.2 库表与数据实测

**`student_credit_record`（学分表，当前 0 行）**，结构以真实库 `SHOW CREATE TABLE`/`SHOW INDEX` + [create_table.sql](../../sql/create_table.sql) L213-L231 双核对一致：

> **列名风格（17:46 `SHOW CREATE TABLE` 复核订正）**：真实库与 [create_table.sql](../../sql/create_table.sql) L214-L231 完全一致，**全部列名为驼峰**（非下划线）；下表以真实 DDL 为准。

| 列（驼峰，与 DDL/实体属性同名） | 类型/约束 | 说明 |
| --- | --- | --- |
| id | bigint AUTO_INCREMENT PK（**非 UNSIGNED**） | 记录 id（IdType.AUTO） |
| userId | bigint NOT NULL | 学生 id（唯一键首列，注释「同一活动同一类型对学生只发放一次，防重复计分」） |
| studentNo | varchar(32) **DEFAULT NULL（可空）** | 学号快照（D-10：优先取报名行，缺失再批量查 user 兜底） |
| userName | varchar(64) **DEFAULT NULL（可空）** | 姓名快照（同上学号兜底链路） |
| activityId | bigint NOT NULL | 来源活动 id |
| credit | decimal(5,2) NOT NULL DEFAULT 0.00 | 本次学分/时长 |
| creditType | varchar(32) NOT NULL DEFAULT 'second_class' | second_class/comprehensive/volunteer |
| acquireTime | datetime NOT NULL DEFAULT CURRENT_TIMESTAMP | 获得时间 |
| remark | varchar(512) DEFAULT NULL | 发放备注 |
| createTime / updateTime | datetime NOT NULL DEFAULT CURRENT_TIMESTAMP / ON UPDATE CURRENT_TIMESTAMP | 自动维护 |
| deleteTime | datetime DEFAULT NULL | 逻辑删除（`@TableLogic(value="null", delval="now()")`） |

索引（`SHOW INDEX` 实测 Column_name 同为驼峰）：`PRIMARY(id)`、**UNIQUE `uk_user_activity_credit(userId, activityId, creditType, deleteTime)`**、`idx_userId(userId)`、`idx_activityId(activityId)`。

> **列名映射口径（17:46 复核定稿，覆盖本文件早先草稿的「下划线列名」误记）**：[agent.md](../../agent.md) §3 开工必读明确「列名是驼峰，`map-underscore-to-camel-case` 已关闭」；[application.yml](../../src/main/resources/application.yml) L60-L69 实测 `map-underscore-to-camel-case: false`、全局逻辑删除字段 `deleteTime` + `logic-delete-value: "now()"`。因真实列名与 [StudentCreditRecord.java](../../src/main/java/com/yupi/springbootinit/model/entity/StudentCreditRecord.java) 的驼峰属性**同名**，MP 内置 CRUD 与自定义 XML 都直接使用驼峰列名，**不存在下划线↔驼峰转换**；R4 [ActivitySignUpMapper.xml](../../src/main/resources/mapper/ActivitySignUpMapper.xml) 中 `s.activityId`、`c.userId`、`s.deleteTime` 即生产验证范本。§3.4 汇总 XML 保留 `AS creditType / AS totalCredit` 显式别名是为 resultType 映射清晰，并非下划线转换所需。**Task/Build 执行 SQL 时严禁把驼峰列名「翻译」成下划线**——17:46 已实测 `SELECT ... user_id ...` 在真实库报 `ERROR 1054 (42S22): Unknown column`。

**唯一键 NULL 语义探针（D-2 关键证据，2026-12-17 16:52）**：

```sql
CREATE TEMPORARY TABLE t_null_uk (a BIGINT NOT NULL, b BIGINT NOT NULL,
  c VARCHAR(32) NOT NULL, d DATETIME NULL,
  UNIQUE KEY uk (a,b,c,d));
INSERT INTO t_null_uk VALUES (1,10,'second_class',NULL),(1,10,'second_class',NULL);
SELECT 'active-dup-rows' AS probe, COUNT(*) AS cnt FROM t_null_uk;  -- 结果 cnt=2
INSERT INTO t_null_uk VALUES (1,10,'second_class',NOW());
INSERT INTO t_null_uk VALUES (1,10,'second_class',NOW());           -- ERROR 1062 Duplicate entry
```

**其他表实测（17:46 复核）**：`user` id=1（studentNo `000000`、userName `超级管理员`、userRole `admin`、alive=1）、id=4（`R3S01`/`R3学生甲`/`user`/alive）、id=5（`R3S02`/`R3学生乙`/`user`/alive）；未删除活动恰 2 行：id=1（**`2026 春季校园科技讲座`**，credit=2.00，status=3，organizerId=1）、id=2（**`校园环保志愿服务`**，credit=1.50，status=0，organizerId=1）；`activity` 物理行共 134（R2/R3/R4 测试活动均逻辑删除保留物理行，草稿早先所写「文化嘉年华/志愿服务季」名称有误，以此处 `SELECT` 实测为准）；`activity_sign_up` 未删且 `status=3` 计数 **0**；`student_credit_record` 有效行与 R5 残留均为 **0**。

### 2.3 既有代码盘点（可复用资产与改动落点）

**P0 已存在的学分域骨架（仅 3 个文件，无 Service/Controller/DTO/VO/XML）**：

- 实体 [StudentCreditRecord.java](../../src/main/java/com/yupi/springbootinit/model/entity/StudentCreditRecord.java)：字段与表一一对应，`@TableLogic(value="null", delval="now()")`、`@TableId(IdType.AUTO)`，**无需修改**。
- 枚举 [CreditTypeEnum.java](../../src/main/java/com/yupi/springbootinit/model/enums/CreditTypeEnum.java)：`SECOND_CLASS("第二课堂","second_class")`、`COMPREHENSIVE("综测","comprehensive")`、`VOLUNTEER("志愿时长","volunteer")`，含 `getValues()/getEnumByValue()/getText()`，**直接引用，不修改**（Grep 确认当前无任何业务代码引用它，R5 为首次接入）。
- Mapper [StudentCreditRecordMapper.java](../../src/main/java/com/yupi/springbootinit/mapper/StudentCreditRecordMapper.java)：仅 `extends BaseMapper`，R5 追加汇总方法。

**直接对齐的 R3/R4 范式（Task 编码时逐个 Read 对照，不凭记忆）**：

- 控制器薄封装 + 导出流：[ActivitySignUpController.java](../../src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java) L104-L150（我的/管理分页、`exportSignUp` 响应头与 EasyExcel 写法）；[ActivityCheckInController.java](../../src/main/java/com/yupi/springbootinit/controller/ActivityCheckInController.java)（发起人/管理员端点组织、`@AuthCheck` 与 Service 行级校验的分工）。
- 分页/条件/装配/权限/导出：[ActivitySignUpServiceImpl.java](../../src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) `listExportRows` L377-L398（count+LIMIT 双保险）、`doPage` L403-L410、`buildSignUpVOList` L415-L444（批量 IN 防 N+1）、`buildSignUpQueryWrapper` L449-L468（精确/OR 模糊/排序白名单/默认排序）、`loadAndCheckActivityOwner` L473-L483（40400→40310 顺序）、`validatePageRequest` L488-L494（1~20）。
- 最新 DTO 风格：[CheckInQueryRequest.java](../../src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInQueryRequest.java)（Javadoc 说明刻意不设 userId 的理由——学分管理端相反，**需要** userId）；[SignUpQueryRequest.java](../../src/main/java/com/yupi/springbootinit/model/dto/signup/SignUpQueryRequest.java)。
- 实体快照与状态：[ActivitySignUp.java](../../src/main/java/com/yupi/springbootinit/model/entity/ActivitySignUp.java)（含 userId/studentNo/userName/activityId/status 等）；[SignUpStatusEnum.java](../../src/main/java/com/yupi/springbootinit/model/enums/SignUpStatusEnum.java) L17-L24（3=CHECKED_IN 已签到、4=ABSENT 爽约）。
- 错误码：[ErrorCode.java](../../src/main/java/com/yupi/springbootinit/common/ErrorCode.java)（40000/40100/40101/40310/40400/50001/50002；40320 已预定义，D-1 决定不抛）。
- 鉴权：[AuthInterceptor.java](../../src/main/java/com/yupi/springbootinit/aop/AuthInterceptor.java) `@Around` 处理 `@AuthCheck`（admin 不满足→40101）；[CorsConfig.java](../../src/main/java/com/yupi/springbootinit/config/CorsConfig.java) L36-L42 注册 `LoginTokenInterceptor` 于 `/**`（仅解析 token 写 UserContext，不拦截；api-docs 等排除）——**R5 无需改拦截器**，新路径 `/studentCredit/**` 自动被覆盖。
- 常量：[ActivityConstant.java](../../src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) 已有 `MAX_PAGE_SIZE=20`、`ADMIN_MAX_PAGE_SIZE=100`、`SIGN_UP_EXPORT_MAX_ROWS=10000` 与 `// ==== R4 签到 ====` 分段；R5 在其后追加 `// ==== R5 学分（M6/G6） ====` 段。
- XML 落点：已有 [ActivitySignUpMapper.xml](../../src/main/resources/mapper/ActivitySignUpMapper.xml)（自定义 SQL 显式 `deleteTime IS NULL`、camelCase 别名的范本）、[ActivityMapper.xml](../../src/main/resources/mapper/ActivityMapper.xml)、UserMapper.xml；R5 **新建** `StudentCreditRecordMapper.xml`（第四个 XML），并在 ActivityMapper.xml 追加 `selectIdForUpdate`。
- 通知：[NotificationService.java](../../src/main/java/com/yupi/springbootinit/service/NotificationService.java) R2 最小能力已存在但 R5 不接入（D-9）。
- 测试范本：[ActivityCheckInServiceTest.java](../../src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java)（`@SpringBootTest` + `@Resource` 注入 + 真实活动/用户夹具 + `@AfterEach` 按依赖顺序逻辑清理 + 状态/时间窗 SQL 构造）。
- 依赖：EasyExcel 3.1.1（pom.xml，R3 引入）、commons-lang3、hutool、MP 3.5.2 均在；无新增依赖。

### 2.4 上游交接（根 plan §8 八条 / R4 build §10）接收裁决

1. **新时间戳三件套**：已取 `16-59-53`，本文件即第一件；批准后 task/build 共用前缀。备份建议纳入 D-0。✅ 接收
2. **42→47 五接口**：路径/入参/出参严格按归档 §5.2.6（§1.1 表），权限矩阵按 D-5 细化（含 40101 与 40310 区分）。✅ 接收并细化
3. **status=3 取人与幂等**：严格接收；**但对「唯一键+DuplicateKeyException 即可幂等」做实测修正**（D-2：NULL 不去重→活动行锁+内存判重+异常兜底三层；TD-19），这是本 plan 与根 plan §8.3 字面表述的唯一实质性技术偏差，提请评审重点确认。⚠️ 裁决项
4. **爽约/名额口径（DV-R4-03 后）**：接收——status=4 不进名单、不占名额；R5 不写 activity 表名额字段（发放学分与名额无关）；有效报名口径 `status IN (0,1,3)` 仅用于名额对账参考，**学分候选只取 3**（D-3）。✅
5. **可复用资产**：CreditTypeEnum 首次接入；VO 批量 IN 装配、XML 显式 deleteTime、避免 JOIN 扇出（DV-R4-02：本阶段汇总用单表 GROUP BY，装配用分批 IN，不做 signup×credit JOIN）。✅
6. **通知缺口**：R5 不发通知，交接 R6（D-9）。✅
7. **账号与数据**：1/4/5 保留；`r5`/`R5` 前缀+时间戳；零物理删除；清理顺序与二次核对（D-14）。✅
8. **TD-17/TD-18 与回写**：接收；新增 TD-19（D-2）；build 后回写 v2.5 十处，G6 不过不进 R6（D-15）。✅

---

## 3. 技术方案

### 3.1 总体分层与新增/修改文件清单

```
controller/StudentCreditController.java                 【新增】5 端点薄控制器
service/StudentCreditService.java                       【新增】接口（5 业务方法）
service/impl/StudentCreditServiceImpl.java              【新增】事务/装配/查询/导出取数
model/dto/credit/CreditGrantRequest.java                【新增】发放入参（4 字段）
model/dto/credit/CreditQueryRequest.java                【新增】查询入参（extends PageRequest，6 字段）
model/vo/CreditVO.java                                  【新增】成绩单行 VO（含 text/activityTitle）
model/vo/CreditGrantResultVO.java                       【新增】{totalCount,successCount,skipCount}
model/vo/CreditSummaryVO.java                           【新增】汇总头（合计+typeList）
model/vo/CreditTypeSummaryVO.java                       【新增】分类型汇总行
model/vo/CreditExcelVO.java                             【新增】EasyExcel 7 列
resources/mapper/StudentCreditRecordMapper.xml          【新增】selectTypeSummary
mapper/StudentCreditRecordMapper.java                   【修改】追加 selectTypeSummary 方法
mapper/ActivityMapper.java                              【修改】追加 selectIdForUpdate
resources/mapper/ActivityMapper.xml                     【修改】追加 FOR UPDATE select
constant/ActivityConstant.java                          【修改】R5 段：CREDIT_EXPORT_MAX_ROWS=10000
src/test/.../service/StudentCreditServiceTest.java      【新增】约 10 用例
```

合计 **新增 12 个文件 + 修改 3 个既有文件**（不含三件套文档；若 Task 期发现需要微调，受控偏离走 DV-R5）。包结构对齐既有：DTO 放 `model/dto/credit/`（与 `dto/signup`、`dto/checkin` 同级小写模块名），VO 放 `model/vo/` 平铺（与 SignUpVO/CheckInVO 一致）。

### 3.2 接口契约细则

#### 3.2.1 `POST /studentCredit/grant`（发起人/管理员）

请求体 `CreditGrantRequest`：

| 字段 | 类型 | 必填 | 校验 |
| --- | --- | --- | --- |
| activityId | Long | 是 | 非 null、>0；活动须存在且未删除（40400）；行锁加载 |
| creditType | String | 是 | 非 blank，`CreditTypeEnum.getEnumByValue` 命中，否则 40000「学分类型非法，可选值 second_class/comprehensive/volunteer」 |
| remark | String | 否 | trim 后 ≤512；空串按 null |
| overrideCredit | BigDecimal | 否 | null 取 activity.credit；非 null 时 0≤x≤99.99 且 scale≤2，否则 40000 |

响应 `BaseResponse<CreditGrantResultVO>`：`{ code:0, data:{ totalCount, successCount, skipCount }, message:"ok" }`。任何业务校验失败走全局异常 JSON（HTTP 200 包装码，与全项目一致）。

**处理流程（`@Transactional(rollbackFor = Exception.class)`，本方法多写+行锁必须事务）**：

```
1. 校验 loginUser（null/id null → 40100）
2. 基础参数校验（activityId/creditType/remark/overrideCredit）
3. Activity locked = activityMapper.selectIdForUpdate(activityId)   // SELECT id, organizerId, credit ... FOR UPDATE（显式列，禁 SELECT *）
   locked == null → 40400「活动不存在或已删除」
4. 权限：userService.isAdmin(loginUser) || loginUser.id.equals(locked.organizerId)
   不满足 → 40310「无权为该活动发放学分」
5. 候选：activitySignUpService.list(QueryWrapper eq activityId, eq status=3)
   → LinkedHashMap<userId, ActivitySignUp> 去重（totalCount=size）
6. 已有：creditMapper.selectList(eq activityId, eq creditType) → Set<userId> existing
7. user 快照兜底：候选中 studentNo/userName 缺失的 userId 集合 → userMapper.selectBatchIds 一次 IN → Map
8. 遍历候选：
   if existing.contains(userId) → skipCount++
   else build StudentCreditRecord（快照优先报名行→user 兜底；credit 按 D-4；acquireTime=now）
        try { creditMapper.insert(record); successCount++ }
        catch (DuplicateKeyException e) { skipCount++; log.info 业务 id 与活动/类型（不打印敏感信息）}
9. return {totalCount, successCount, skipCount}   // 断言 total=success+skip
```

事务与异常语义说明：MySQL 下单条 INSERT 撞 1062 仅该语句回滚，不中止整个事务；Spring 不会因方法内 catch 而标记 rollback-only（异常未逃出事务代理）。该语义由 G6-5 并发测试与 G6-4 重复发放测试共同锁定；若实测发现 catch 后连接/事务异常（如某些驱动把事务标记 abort），立即停止并按 DV-R5 上报，备选方案为「锁内预查 + 去掉 catch 依赖」或每学生独立事务（REQUIRES_NEW 需拆 Bean，不轻用）。

#### 3.2.2 `POST /studentCredit/my/list/page/vo`（登录）

- 入参 `CreditQueryRequest`（可空 body 字段全部默认；`@RequestBody(required = false)` 对齐 R3 风格，Task 期确认 R3 是否 required=false——[ActivitySignUpController.java](../../src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java) L105 为 `@RequestBody SignUpQueryRequest` 默认必填，空 JSON `{}` 可用，R5 保持一致用必填，前端始终传 `{}`）。
- Service：`getLoginUser` → 强制 `query.setUserId(loginUser.getId())`（**在任何 wrapper 构造之前覆盖**）→ `validateCreditQuery`（分页 1~20、creditType 枚举、时间区间）→ `page` + `buildCreditVOList` 批量装配 → `Page<CreditVO>`。

#### 3.2.3 `GET /studentCredit/my/summary`（登录）

- 无入参；从 `X-Login-Token`/UserContext 解析登录人（GET 无 body）。
- `creditMapper.selectTypeSummary(userId)` → 按枚举顺序 merge 补零三项；`totalCredit` 用 `BigDecimal` 累加（初始 `BigDecimal.ZERO`，避免 null）；`totalCount` 优先用三项 count 求和，并用一次 `selectCount(eq userId)` 交叉校验（不一致记 warn 日志，正常应相等；该交叉校验仅测试/日志，不额外暴露字段）。

#### 3.2.4 `POST /studentCredit/list/page/vo`（管理员）

- 控制器方法加 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`；方法体内仍 `getLoginUser`（@AuthCheck 切面已先解析一次，保持与既有管理员端点相同写法）。
- 不覆盖 userId：请求传 userId 则精确过滤，不传则全校；其余校验/装配与我的分页共用私有方法（`buildCreditQueryWrapper`、`doCreditPage`、`buildCreditVOList`）。

#### 3.2.5 `POST /studentCredit/export`（管理员）

- `@AuthCheck(admin)`；控制器签名 `void export(@RequestBody CreditQueryRequest, HttpServletRequest, HttpServletResponse) throws IOException`，完全对齐 L132-L150。
- Service `listExportRows(query, loginUser)`：与管理端分页**相同的校验与 wrapper**（含管理员角色由注解保证；Service 内不重复角色判定，但保留 loginUser 非空校验）→ `count` 超 `CREDIT_EXPORT_MAX_ROWS` 抛 40000「导出结果超过 10000 条，请缩小筛选范围后重试」→ `last("LIMIT 10000")` → list → 批量装配 VO → `BeanUtils.copyProperties` 到 `CreditExcelVO`（acquireTime 在 ExcelVO 用 `@DateTimeFormat("yyyy-MM-dd HH:mm:ss")` 或 EasyExcel `@ColumnWidth`+`@ExcelProperty` converter；Task 期对照 SignUpExcelVO 的日期注解写法）。
- 响应头：`Content-Type application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`、`Content-Disposition attachment; filename="student-credit-<ts>.xlsx"; filename*=UTF-8''<URL编码中文名>`；sheet 名「学分记录」。

### 3.3 查询 Wrapper 与 VO 装配规格

`buildCreditQueryWrapper(CreditQueryRequest q)`：

- 精确：`eq(q.getUserId()!=null, "userId", q.getUserId())`、`eq(activityId, "activityId", ...)`、`eq(creditType, "creditType", ...)`（列名为 MP 实体映射后的真实列；Task 期以 `@TableField`/全局命名策略实测为准，R3 wrapper 用属性名风格 `"studentNo"`，沿用属性名）。
- 时间：`ge(q.getAcquireTimeStart()!=null, "acquireTime", start)`、`le(...,"acquireTime",end)`。
- 关键字：`StringUtils.trimToNull(keyword)` 非空时 `and(w -> w.like("studentNo", k).or().like("userName", k))`（与 R3 同构，注意 OR 分组，避免污染其他 AND 条件）。
- 排序：`SqlUtils.validSortField(sortField) && CREDIT_SORT_WHITELIST.contains(sortField)`（白名单 `acquireTime,createTime,credit,id`）→ `orderBy(true, isAsc(sortOrder), sortField)`；否则 `orderByDesc("acquireTime").orderByDesc("id")`（双字段保证分页稳定）。
- 分页：`new Page<>(current, pageSize)`，pageSize 强制 ≤20（D-6）。

`buildCreditVOList(List<StudentCreditRecord>)`：空集合返回 `emptyList()`；收集 activityId 非空集合 → `activityMapper.selectBatchIds` 一次 IN 建 Map（含已逻辑删除活动会被 MP 过滤，缺失则 activityTitle=null，D-6）；逐条 `BeanUtils.copyProperties(record, vo)` + `setCreditTypeText(CreditTypeEnum...getText())` + 活动标题；**禁止 stream 内查库**。

### 3.4 汇总 XML 规格（新建 StudentCreditRecordMapper.xml）

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
        "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
<mapper namespace="com.yupi.springbootinit.mapper.StudentCreditRecordMapper">
    <!-- 学生本人按学分类型汇总；显式 deleteTime IS NULL；别名 camelCase 对齐 CreditTypeSummaryVO -->
    <select id="selectTypeSummary" resultType="com.yupi.springbootinit.model.vo.CreditTypeSummaryVO">
        SELECT creditType AS creditType,
               IFNULL(SUM(credit), 0) AS totalCredit,
               COUNT(*) AS count
        FROM student_credit_record
        WHERE userId = #{userId}
          AND deleteTime IS NULL
        GROUP BY creditType
    </select>
</mapper>
```

Mapper 接口方法：`List<CreditTypeSummaryVO> selectTypeSummary(@Param("userId") Long userId);`。XML 扫描路径沿用既有配置（既有 3 个 XML 在 `src/main/resources/mapper/` 已被扫描，Task 期 Grep `mapper-locations` 复核）。

### 3.5 并发与事务设计（D-2 落地）

- 唯一的并发写入口是 `/grant`（无其他学分写端点），故活动行锁覆盖全部写并发：`SELECT ... FOR UPDATE` 走活动主键，锁持有到 grant 事务 commit；同活动同类型/不同类型的发放都串行（同活动不同类型也串行，简单正确，发放是低频管理操作）。
- 锁内预查有效学分集合使正常重复路径不依赖异常；`DuplicateKeyException` catch 仅兜底。
- 不使用 Redis 分布式锁（守依赖/配置零变更，且 R5 只有单实例）；TD-19 记录多实例缺口。
- 集成测试并发用例直接调 Service（同 Spring 上下文两线程 + `CountDownLatch`），注意：测试线程内没有 HTTP 上下文，`loginUser` 由测试显式传入 admin 实体（对齐 R4 测试直接调 service 传 User 的方式）；事务由 Service 代理生效，两线程获得不同事务/不同 JDBC 连接，FOR UPDATE 真实互斥。测试后断言并清理。

---

## 4. 数据、一致性与清理方案

### 4.1 本阶段写表清单与零 DDL 声明

| 表 | 写操作 | 通道 |
| --- | --- | --- |
| `student_credit_record` | INSERT（发放）；清理时逻辑 UPDATE deleteTime | MP insert；清理 SQL/MP remove |
| `activity` | 测试夹具 INSERT（R5 活动）；清理逻辑删除；**`selectIdForUpdate` 为锁读，不改数据** | `/activity/add`、SQL |
| `activity_sign_up` | 夹具：报名 INSERT、`/manual` 触发 `1→3` CAS；清理逻辑删除 | R3/R4 既有接口/SQL |
| `activity_check_in` | 夹具：`/manual` 补签 INSERT；清理逻辑删除 | R4 接口 |
| `user` | 夹具：r5stu01 注册；清理逻辑删除（按 id） | `/user/register`、SQL |

**不执行** `sql/create_table.sql`；不做任何 ALTER/CREATE TABLE；不物理 DELETE/TRUNCATE。

### 4.2 对账 SQL（T-CR17，落 `target/r5-http/sql-*.sql`，全部显式 `deleteTime IS NULL`）

- **Q1 候选=发放**：`SELECT COUNT(*) FROM activity_sign_up WHERE activityId = ? AND status = 3 AND deleteTime IS NULL;`（列名驼峰，17:46 已 `SHOW COLUMNS` 核对）对比 grant 响应 `totalCount` 与 credit 表有效行数（首次发放后=successCount）。
- **Q2 重复幂等**：`SELECT userId, creditType, COUNT(*) AS c FROM student_credit_record WHERE activityId = ? AND deleteTime IS NULL GROUP BY userId, creditType HAVING c > 1;` → **Empty set**（G6-4/G6-5 库级证据；注意这是应用层保证，D-2）。
- **Q3 汇总=明细**：`SELECT creditType, IFNULL(SUM(credit),0) AS totalCredit, COUNT(*) AS cnt FROM student_credit_record WHERE userId = ? AND deleteTime IS NULL GROUP BY creditType;` 与 `/my/summary` 的 typeList 逐值比对；`SELECT COUNT(*) FROM student_credit_record WHERE userId = ? AND deleteTime IS NULL` 对比 `totalCount` 与分页 total。
- **Q4 发放范围**：`SELECT COUNT(*) FROM student_credit_record c WHERE c.activityId = ? AND c.deleteTime IS NULL AND c.userId NOT IN (SELECT s.userId FROM activity_sign_up s WHERE s.activityId = ? AND s.status = 3 AND s.deleteTime IS NULL);` → **0**（无资格外发放；子查询为同库不同表的标量 IN 子查询，无 DV-R4-02 的一对多 JOIN 扇出问题；若优化器/版本限制则改分批 IN 程序比对）。
- **Q5 清理残留**：对五张表分别按 R5 活动 id 集合 / R5 用户 id 查有效行，期望 0；`SELECT id,deleteTime FROM ... ` 确认物理行仍在、deleteTime 已置时间戳。
- **Q6 名额不受影响（参考）**：R5 不写名额；活动 `currentParticipants` 发放前后不变（T-CR08 前后各查一次），有效报名 `status IN (0,1,3)` 计数与名额口径仍满足 R4 对账。

### 4.3 测试数据隔离与清理（D-0/D-14）

- 用户：保留账号 1/4/5 直接作为调用主体（4/5 作为学生领学分，其 R5 学分记录挂在 R5 活动下，随活动 id 集合清理，**账号本身保留**）；额外学生 `r5stu01` / 学号 `R5S01-<ts 后6位>` / 口令 `r5stu12345`（沿用 R3/R4 口令策略）经注册接口创建，记录其真实 id 到夹具文件，收尾按 id 逻辑删除。
- 活动：标题统一前缀 `R5-学分A-<ts>`、`R5-学分B-<ts>`（活动标题列长度允许，Task 期核对 varchar 长度，必要时缩短为 `R5-CA-<ts>`），admin 创建；时间字段按合法区间填写，学分显式传 2.00（A）/0.00（B，空候选活动）。
- 清理顺序与通道：
  1. `UPDATE student_credit_record SET deleteTime = NOW() WHERE activityId IN (<R5 ids>) AND deleteTime IS NULL;`（先同条件 SELECT 预期行与影响行数；列名均为驼峰，17:46 已核对）
  2. checkin：按 `activityId IN (...)` 逻辑删除（`activity_check_in.activityId` 同为驼峰；或调 R4 既有删除通道；以 SQL 为准时同条件 UPDATE）
  3. signup：按 `activityId IN (...)` 同法逻辑删除（`activity_sign_up.activityId` 驼峰）
  4. activity：`UPDATE activity SET deleteTime = NOW() WHERE id IN (...) AND activityTitle LIKE 'R5-%' AND deleteTime IS NULL;`（`activityTitle` 为真实驼峰列名，双条件防误删）
  5. user：`UPDATE user SET deleteTime = NOW() WHERE id = <r5stu01 id> AND studentNo LIKE 'R5S01-%';`（执行前 `SELECT id, studentNo, userName, userRole` 与夹具文件核对；**禁止**不带 id 的前缀 UPDATE 碰 4/5）
- 每步记录「先 SELECT 计数 / 影响行数 / 清理后残留」写入 build §7；不使用物理删除；回收站提示属沙箱钩子正常事件。

---

## 5. 测试与 HTTP 取证计划

### 5.1 自动化测试 `StudentCreditServiceTest`（预计 10 用例，Task 可按实现微调并在 task 注明）

> 范式对齐 [ActivityCheckInServiceTest.java](../../src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java)：`@SpringBootTest`、`@Resource` 注入 Service/Mapper、admin/学生 User 实体直接构造或查库、`@AfterEach` 按 学分→签到→报名→活动→用户 逻辑清理（测试内用 MP `remove(Wrapper)` 即逻辑删除），夹具 id 用集合收集。

1. `grant_onlyCheckedInUsers_successAndFields`：建活动 A（credit 2.00）+ 3 报名（直接构造 status=3/3/1，或走报名+manual 链路；优先直接插入 signup 夹具并显式 set status=3 以稳定构造）→ grant second_class → 断言 total=2/success=2/skip=0；两条记录 credit=2.00、type、studentNo/userName 非空、acquireTime 非空、deleteTime null。
2. `grant_repeat_idempotent_zeroSuccessAllSkip`：同参第二次 → `{2,0,2}`；有效行 id 集合与行数不变；再发第三次仍 `{2,0,2}`。
3. `grant_differentType_independentAndOverrideCredit`：同活动 grant comprehensive + overrideCredit=3.50 → 2 条 3.50；second_class 行不受影响；再发 comprehensive → `{2,0,2}`。
4. `grant_invalidParams_throw40000Or40400`：参数化/分组断言：creditType 非法→40000；overrideCredit `-1`/`100.00`/`2.345`→40000；remark 513 字符→40000；activityId null/0→40000；不存在活动 id（如 99999999）→40400。
5. `grant_permission_ownerAndAdminAllowed_otherStudent40310`：id=4 学生对 organizerId=1 的活动 grant → BusinessException 40310；admin(1) 通过；再建一个 organizer=4 的活动（若构造成本高，可用 admin 活动 + 断言 40310 后由 admin 完成，发起人正向路径在 HTTP T-CR02 用例补：需要时把活动 organizerId 夹具 UPDATE 为 4 并在清理时随活动删除）。
6. `concurrent_doubleGrant_serialized_noDuplicate`：CountDownLatch + 固定 2 线程池，两线程同时对同一 A 活动 second_class 调 grant（每线程传独立 admin User 实例或同一实例均可，无 ThreadLocal 依赖时）；await 后断言：有效学分按 (userId,activity,type) 无重复、总行数=候选 N；两 result 的 success 之和=N、skip 之和=N（允许一个 `{N,N,0}` 一个 `{N,0,N}` 或中间分布，取决于行锁获得顺序）；异常集合为空。
7. `myPage_forcedSelf_filtersAndPageValidation`：以 id=4 调 my 分页，请求体塞 `userId=5` 与分页条件 → records 全部 userId=4；creditType 过滤只返回该类型；`pageSize=1` 分页 total 正确；`pageSize=21`→40000；非法 creditType→40000；keyword=R3S01 命中。
8. `summary_groupByType_zeroFillAndTotalMatch`：为 id=4 构造/发放三类型（可在多个 R5 活动上发），调 summary → typeList 恰 3 项且顺序为枚举顺序；数值与 mapper 直查一致；删除某类型数据（逻辑删除夹具）后该类型补 0；totalCount=page total。
9. `adminList_filtersAndExportRows_mapping`：admin 管理端分页覆盖 userId/activityId/creditType/keyword/时间区间过滤；`listExportRows` 返回行数与 wrapper count 一致、7 字段映射正确（creditTypeText/activityTitle/格式化日期来源）；断言 `ActivityConstant.CREDIT_EXPORT_MAX_ROWS == 10000`。
10. `grant_afterLogicalDelete_canReGrant`：首次 grant 成功后，用 creditMapper 按活动逻辑删除全部学分（模拟清理），再次 grant → 成功插入新有效行（验证 D-2 的 NULL 语义下清理后重发不撞键、不与历史删除行冲突），有效行数恢复为 N；该用例数据由 @AfterEach 再次清理。

> 若用例 6 因测试事务/连接配置导致 FOR UPDATE 不互斥（例如测试类被统一事务回滚包装），需在 Task 期确认测试没有 `@Transactional` 类级回滚（R4 测试为真实提交+手工清理，预期无此问题）；如发现，按实测调整并在 build 记录。

### 5.2 HTTP 取证 T-CR00～T-CR18（`target/r5-http/`）

> 命令纪律：`curl.exe`（非别名）；JSON body 用 `--data-binary "@target/r5-http/xxx.json"`；每个请求/响应/关键 SQL 落文件，文件名以用例号开头；token 存 `token-admin.txt`/`token-stu01.txt` 等，收尾删除。启动 jar 前先 `mvn package -DskipTests`（或全量 test 后的包），后台 `java -jar target/springboot-init-0.0.1-SNAPSHOT.jar > target/r5-app.log 2>&1` 记录 command id。

| 用例 | 场景与关键断言 |
| --- | --- |
| T-CR00 | 冷启动：日志 `Started MainApplication`、端口 8101；抓 `http://localhost:8101/api/v2/api-docs` 存 `T-CR00-api-docs.json`；python/grep 数 paths 键：原始预期 **49**、扣 `/api`+`/api/setMenu`=业务 **47**；确认 5 个 `/studentCredit/*` path 与方法存在 |
| T-CR01 | 匿名负控：无 token 依次请求 5 端点（GET summary 与 4 个 POST 空 JSON），均 `code=40100` |
| T-CR02 | 学生越权 grant：r2stu01 登录后对 admin 的 R5-A 活动 grant → `code=40310`；（可选）organizer=4 的活动由 r2stu01 grant 成功，覆盖发起人正向 |
| T-CR03 | grant 参数矩阵：空 body、缺 activityId、activityId=0、activityId=99999999、缺/非法 creditType、overrideCredit=-1/100/2.345、remark 513 字符 → 对应 40000/40400，响应消息留证 |
| T-CR04 | 夹具链路：admin 登录（`/user/login`，body 文件含口令，收尾删）→ `/activity/add` 建 R5-A（credit 2.00、needAudit=0、合法时间）与 R5-B（credit 0.00）；r2stu01/r2stu02 登录各自报名 A；admin `/activityCheckIn/manual`（body `{activityId,userId,checkInType?}`，以 R4 实际契约为准）把两人置 status=3；注册 r5stu01 并报名 A 不签到；SQL 快照 status 分布（3/3/1）存证；活动 id 落 `T-CR04-ids.txt` |
| T-CR05 | admin grant A `second_class` 无 override → `{totalCount:2,successCount:2,skipCount:0}`；SQL `SELECT id,userId,studentNo,userName,activityId,credit,creditType,acquireTime,remark,createTime,deleteTime FROM student_credit_record WHERE activityId = ?`（驼峰列名）摘录入 build |
| T-CR06 | 同参再 grant 两次：首次重复 `{2,0,2}`；SQL 有效行仍 2 且 id 不变（保存前后 id 列表 diff 证据） |
| T-CR07 | grant A `comprehensive` + `overrideCredit:3.50` + remark `R5-CR07覆盖` → `{2,2,0}`；SQL 核 3.50 与 remark；再发 → `{2,0,2}`；second_class 2.00 行不变 |
| T-CR08 | 资格外无发放：r5stu01（status=1）无学分（Q4=0）；活动 currentParticipants 发放前后不变（名额未被触碰）；signup 状态未被 grant 修改（仍 3/3/1） |
| T-CR09 | 空候选：grant B（无报名）→ `{totalCount:0,successCount:0,skipCount:0}`、code=0（不报错、不产生行） |
| T-CR10 | r2stu01 `POST /my/list/page/vo` body `{}` → total=2（second_class+comprehensive），records 含 activityTitle=`R5-学分A-...`、creditTypeText 中文、acquireTime；body 夹带 `"userId":5` 结果不变（水平越权防护） |
| T-CR11 | 我的过滤/分页：`creditType=second_class`→1 条；`pageSize=1,current=1`→1 条且 total=2；`pageSize=21`→40000；`creditType=bad`→40000；`keyword=R3S01` 命中 2 条；时间区间包/不包 acquireTime 各一 |
| T-CR12 | r2stu01 `GET /my/summary`：totalCount=2、totalCredit=5.50、typeList=[第二课堂 2.00/1，综测 3.50/1，志愿时长 0/0]；完整响应存证 |
| T-CR13 | r2stu02 summary 同构 5.50/2；r5stu01 summary：totalCount=0、totalCredit=0、三项全 0（补零结构完整） |
| T-CR14 | 学生管理端越权：r2stu01 `POST /list/page/vo` 与 `/export` → `code=40101`（@AuthCheck 切面，在写流之前） |
| T-CR15 | admin 全校分页：`{}` total≥4（A 的 4 条：2 人×2 类型；B 0 条）；分别带 userId=4（2）、activityId=A+creditType=comprehensive（2）、keyword=R3S01（2）、acquireTimeStart/End 窗口（命中/空）、sortField=credit&sortOrder=asc（首行分值最低）；每个响应摘 total/首行 id |
| T-CR16 | admin 导出：`POST /export` body 与 T-CR15 comprehensive 过滤相同 → `-o T-CR16-export.xlsx -D T-CR16-headers.txt`；校验状态 200、Content-Type、Content-Disposition 含 `.xlsx` 与 UTF-8 文件名；用 `python -c "import openpyxl..."`（若可用）或 `unzip -p T-CR16-export.xlsx xl/sharedStrings.xml` 核对表头 7 列（学号/姓名/活动标题/学分/类型/获得时间/备注）与数据行（2 行综测 3.50）；不可用工具时记录替代校验（文件大小/魔数 `PK`/EasyExcel 写出成功日志） |
| T-CR17 | 独立验算：执行 §4.2 Q1–Q4 与 Q6，输出存 `T-CR17-reconcile.txt`；SQL GROUP BY 与 T-CR12/13 响应逐值比对表写入 build §5/§6；并发结论引用 surefire 用例 6（HTTP 层不重复造并发） |
| T-CR18 | 清理与终验（对应 R4 T-C15/T-C17/T-C18）：按 §4.3 顺序执行清理 SQL 并记录影响行数；Q5 残留=0；合规检索（pom/yml/sql/启动类/拦截器在 R5 会话内零修改——以文件 mtime + R4 build §8 基线比对，因 git 中这些文件本就 M）；StopCommand 停 jar、`netstat` 8101 FREE、MySQL/Redis 存活；DeleteFile 删除 token-*.txt、登录/注册响应与含口令请求 JSON、被摘证替代的旧日志；Grep 复扫 `"loginToken"\s*:\s*"[A-Za-z0-9]{8,}` 0 命中（api-docs 中属性名正常）；统计 `target/r5-http/` 保留文件数（实测填写，不预设） |

### 5.3 构建与测试命令（Task T8）

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
# 定向
./mvnw.cmd test -Dtest='StudentCreditServiceTest' > target/r5-retest.log 2>&1; echo "RETEST_EXIT=$?" >> target/r5-retest.log
# 全量
./mvnw.cmd test > target/r5-full-test.log 2>&1; echo "FULL_EXIT=$?" >> target/r5-full-test.log
# 打包（取证 jar；收尾不跑 clean）
./mvnw.cmd package -DskipTests > target/r5-package.log 2>&1; echo "PKG_EXIT=$?" >> target/r5-package.log
# 若收尾仅改注释，增量编译等效证明（不 clean）
./mvnw.cmd compile -DskipTests > target/r5-compile.log 2>&1; echo "COMPILE_EXIT=$?" >> target/r5-compile.log
```

surefire 汇总行（Tests run/Failures/Errors/Skipped）原样摘入 build §2；若全量总数不是预期 36，以实测为准并在 build/根 plan 写明差异原因（如参数化用例计数、既有 skipped 变化）。

---

## 6. 风险、回滚与偏差管理

### 6.1 风险登记与缓解

| 风险 | 等级 | 缓解 / 应急 |
| --- | --- | --- |
| 唯一键对 NULL 活跃行不去重，并发重复发放（D-2 实测） | 高 | 活动行锁 + 锁内判重 + 异常兜底 + 并发集成测试；TD-19 跟踪多实例 DDL/分布式锁 |
| Redis 未运行导致 jar 登录失败（D-12） | 中 | 取证前复查 6379；请用户启动或经同意后台启动本机 redis-server；集成测试阶段先实测上下文是否依赖 |
| 误执行 create_table.sql / 物理删除（RK-01） | 高 | 本 plan 与 task 显式禁令；SQL 文件评审；清理只走逻辑删除且带范围；备份 target/r5-backup |
| 清理误删保留账号 4/5 | 高 | r5stu01 按 id+学号双条件；删除前列表核对；账号 1/4/5 不进任何 DELETE/UPDATE 名单（其 R5 学分随活动 id 集合清理） |
| 混合单位汇总语义被误读（D-7） | 低 | VO Javadoc 与 build 说明；前端分项渲染建议写入 R6/R8 交接 |
| 导出大结果内存/超时 | 中 | 10000 上限 count 拦截 + LIMIT 兜底 + 错误前置（R3 已验证）；本阶段不做异步导出 |
| `@Transactional` 内 catch DuplicateKey 的事务语义 | 中 | G6-4/G6-5 实测锁定；若事务被标记 abort，停用 catch 方案，改行锁+预查单一机制并走 DV-R5 |
| 自定义 XML 列名/别名映射（map-underscore 关闭） | 中 | 全部显式 camelCase 别名；Task 先复核 mybatis-plus 配置与既有 XML；集成测试即验证 |
| 时间窗/状态夹具不稳定 | 低 | 直接构造 signup.status=3 为主、HTTP `/manual` 链路为辅；夹具时间用 `System.currentTimeMillis()` 动态计算，不改全局时间 |
| 沙箱/Shell 偶发 index.lock 回收站事件 | 低 | 退出码 0 即忽略；真报 index.lock 先查 git/java 进程，不盲目删锁（R3/R4 经验） |

### 6.2 回滚点

- **代码**：R5 全部改动未 commit；如需整体回退，经用户确认后按 §3.1 清单删除 12 个新增文件、还原 3 个修改文件（可用 `git diff -- <file>` 核对后 `git checkout -- <file>`，但该命令属破坏性，**必须用户明确授权**；默认保留现场）。
- **数据**：测试数据均为逻辑删除（物理行保留）；若清理后发现误删，可用 `UPDATE ... SET deleteTime=NULL WHERE id IN (...)` 按主键恢复（仅限当轮夹具 id 清单）；`target/r5-backup/` 备份为最终兜底。
- **接口**：新端点不影响既有路径；即使保留代码，不调用即无行为变化（无 Job/无启动副作用）。

### 6.3 偏差通道

实现期任何与本 plan/已批准 D 口径不一致处：不涂改 task 原条目，在行内追加「【受控偏离 · 以 DV-R5-NN 为准】」，并在 build §9 写「现象/证据→根因→修改文件与行为→回归与未重放边界」，根 plan §2.3/§9 同步登记；纯注释/文档订正也给 DV 编号（对齐 DV-R4-04）。

---

## 7. 验收命令与证据清单（Plan 级，Task 展开为复选框）

1. 定向测试 `StudentCreditServiceTest` 全绿（日志 `target/r5-retest.log`）。
2. 全量 `./mvnw.cmd test`：0 Failures/0 Errors，Skipped 仅既有 `CosManagerTest`（以实测为准）。
3. `./mvnw.cmd package -DskipTests`：`target/springboot-init-0.0.1-SNAPSHOT.jar` 生成，记录字节数/时间。
4. jar 后台冷启动：`Started`、8101 监听、api-docs 业务 paths=47、5 个新端点在档（T-CR00）。
5. T-CR01～T-CR18 原始证据落 `target/r5-http/`（请求/响应/headers/xlsx/SQL/openssl 类独立验算若有）；日志 `target/r5-app.log`、`target/r5-*.log` 保留。
6. 对账 Q1–Q6 输出归档；残留扫描 0；备份文件存在。
7. 收尾：停 jar、端口释放确认；凭据文件删除+token 复扫；合规检索（pom/yml/sql/启动类/拦截器零 R5 修改）。
8. 文档：同前缀 task 全勾选、build §0–§11 完整、根 plan 回写 v2.5（W1–W10）、一致性 Grep 通过。

---

## 8. 对 R6 的交接备忘（plan 预判，build §10 定稿）

1. **通知接入点**：grant 事务提交后按 success 明细（userId+activityId+creditType+credit）发送「学分发放通知」，建议 `notifyType=credit`（若 R6 通知类型枚举需扩展，归 R6 D 决策）、`bizType=studentCredit`、`bizId=activityId`；afterCommit + try-catch，通知失败不回滚学分。
2. **评价模块**：R6 还含活动评价（归档 §5.2.8，40318/40319 错误码已备），与通知同阶段；接口数增量以归档与 R6 plan 实测为准（R5 后基数 47）。
3. **看板数据源**：`student_credit_record` 单表汇总 SQL 与 `CreditTypeSummaryVO` 可被 R7 管理看板复用；`CreditVO` 批量装配模式可推广到学院/班级维度（需 join user 快照外的学院列，注意 DV-R4-02 扇出教训，用标量子查询/分批 IN）。
4. **TD-19**：可空 deleteTime 唯一键不去重的全仓同类键（signup/checkin/credit）在多实例 R9 的统一治理建议（生成列唯一索引或分布式锁）。
5. **数据现状**：R5 后学分表保留 R5 物理行（deleteTime 已置）；有效学分仅可能来自真实保留账号在 R5 活动上的测试残留——清理后应为 0 有效行；账号 1/4/5 与活动 1/2 保留。
6. **环境**：Redis 为本机手动/用户启动状态（build 记录实际来源与 PID 口径，不写死 PID）；R6 通知若依赖异步线程/消息，评估是否需要引入队列（默认不引，沿用 Spring 事件/线程池轻量方案，由 R6 plan 决策）。

---

## 9. Plan 自检与评审请求

- 本文件为 R5 阶段**唯一**本轮产出；未修改任何代码/其他文档，未执行 git 写操作，未启动 jar（仅执行只读 SELECT/SHOW 与临时表探针，临时表会话结束自动销毁）。
- 请评审重点：**D-1**（重复发放不抛 40320 而返回计数）、**D-2**（唯一键 NULL 实测缺陷与活动行锁方案 + TD-19）、**D-5**（40100/40101/40310 三类权限码）、**D-6/D-7**（分页 20 上限、汇总混合单位与独立 VO）、**D-12**（Redis 未运行的取证前置处理）。
- 批准方式：回复「批准，按 D-0～D-15 默认方案编写 task」或按编号给出修改意见。**收到明确批准前不会创建 task.md 或开始编码。**

### 9.1 审批前续接复核与勘误补记（2026-12-17 17:46–17:55，新会话按技能 §1 启动核对）

本文件为当日 **16:59:53 上下文压缩前落盘的 plan 初稿**；续接时实测确认断点为：本 plan 已存在但**未获批准**（无同前缀 `-task.md`/`-build.md`，`src` 下无任何 `StudentCreditService*`/`StudentCreditController`/`dto/credit`/`Credit*VO` 新增文件，`target/r5*` 不存在，R5 代码零改动），故不重走调研、不另取时间戳，仅做独立事实复核后勘误提交。

**复核维持不变的部分**：Git HEAD 仍为 `3173ee8`、`git status --short` 仍为 66 条；保留账号 id=1/4/5 均 alive（`超级管理员/admin`、`R3学生甲/user`、`R3学生乙/user`）；`student_credit_record` 0 行、有效 `status=3` 报名 0；8101 FREE；归档契约 §5.2.6 五端点、ErrorCode 40320 已存在、`CreditTypeEnum` 三值、实体/Mapper P0 骨架均与初稿一致；**D-0～D-15 的技术方案、G6-1～G6-10 门禁、T-CR00～T-CR18 取证计划全部维持有效**；D-2 的 NULL 唯一键探针使用无关通用列名，结论（多个 NULL 不冲突）不受列名订正影响。

**本次文档勘误（仅事实层订正，无方案/范围变更）**：

1. **列名系统性误记（最重要）**：初稿 §2.2 表、§4.2 Q1–Q4、§4.3 清理 SQL、T-CR05 摘录把全库列名误写为下划线（`user_id`/`activity_id`/`credit_type`/`acquire_time`/`student_no`/`user_name`/`delete_time`/`activity_title`）。经 `SHOW CREATE TABLE student_credit_record`、`SHOW INDEX`、`SHOW COLUMNS`（activity_sign_up/activity/user）、[create_table.sql](../../sql/create_table.sql) L157-L231 与 [application.yml](../../src/main/resources/application.yml) L60-L69 交叉确认：**真实库与 DDL 均为驼峰列名**（`userId`/`activityId`/`creditType`/`acquireTime`/`studentNo`/`userName`/`deleteTime`/`activityTitle`/`userRole`），`map-underscore-to-camel-case: false`，R4 [ActivitySignUpMapper.xml](../../src/main/resources/mapper/ActivitySignUpMapper.xml) 自定义 SQL 已以驼峰列名生产验证；17:46 实跑下划线 SQL 复现 `ERROR 1054 Unknown column`。相关书面 SQL 已全部改为驼峰，Task/Build 直接沿用。
2. **可空性/类型订正**：`studentNo`、`userName` 真实为 `varchar(...) DEFAULT NULL`（初稿表误标 NOT NULL；与 D-10「报名快照优先 + user 批量兜底」的兜底设计正好相符）；`id` 为 `bigint AUTO_INCREMENT`（**非** `bigint UNSIGNED`）；`creditType` 带 `DEFAULT 'second_class'`。
3. **种子活动名称订正**：有效活动仅 id=1「2026 春季校园科技讲座」（credit 2.00/status=3/organizer=1）与 id=2「校园环保志愿服务」（1.50/status=0/organizer=1）；初稿所写「文化嘉年华/志愿服务季」名称有误，已改正（credit/status/id 均不变，不影响 D-4 与 T-CR 夹具设计——R5 活动仍由 admin 新建 `R5-*`，不依赖种子活动名称）。
4. **`SELECT *` 合规订正**：D-2 与 §3.2.1 的行锁查询由 `SELECT *` 改为显式 `SELECT id, organizerId, credit ... FOR UPDATE`，符合 [agent.md](../../agent.md) §6.4「自定义 SQL 禁止 SELECT *」；锁行语义不变（主键当前读加 X 锁），返回 `Activity` 仅填充三列。
5. **环境动态事实刷新**：MySQL 3306/33060 编写时 PID 8048、17:46 复核为 **PID 8016**（服务期间重启，登录路径 `casp` 与数据完好；D-12 禁杀口径不变）；**Redis 6379 17:46 仍无 LISTENING、无 redis-server 进程**——HTTP 取证（T-CR00 登录）前必须先解决：默认请用户启动本机 Redis；若用户在审批/执行中同意，也可由 Agent 后台启动本机 `redis-server`（按用户本机服务对待，收尾不停止，与 MySQL 同）。`mvn test` 集成测试是否需要 Redis 以 T1/T8 实测为准（R3/R4 同栈可跑）。
6. 补记时点未启动 jar、未改代码、未做 git 写操作；本 plan 仍是本轮唯一产出物，批准前不创建 task。
