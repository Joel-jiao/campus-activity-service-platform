# R3 报名与并发名额 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R3**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) §4 R3、§8；权威细则 [plan-backend.md](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md) M4 + §5.2.4 + C1–C4/C8；执行手册 [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) §5.8–§5.13） |
| 主题前缀 | `R3-sign-up-10-21-33`（本轮三件套共用此前缀，后续 task/build 不再更换时间戳） |
| 落盘目录 | [doc/2026-12-17/](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/)（日期目录用连字符；`doc/2026_12_16/` 为历史归档，不再新增） |
| 编写时间 | 2026-12-17 10-21-33（Git Bash `date "+%H-%M-%S"`，环境实测时点 10:18–10:21） |
| 入口条件 | R2 已达成 G3 并完成 build 回写（根 plan 表头 v2.2，业务接口 31 个，`mvn test` 8 项 / 1 skipped）；R2 build §9 交接事项有效；TD-08（名额条件 UPDATE 无调用方）仍开放，由 R3 关闭 |
| 出口门禁 | **G4（B9：不过不进 R4）**：50 线程抢 10 名额恰好成功 10、失败 40 均为 40313；取消后重报复用原记录不新增行；`currentParticipants` 与有效报名数（`status IN (0,1,3)`）全库差额 0 |
| 本轮交付 | **仅本 plan 文档**。按项目规程 plan→task→build 顺序，plan 经评审批准后才编写同前缀 `-task.md` 并进入编码；本轮不改任何代码、不回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)（回写是 R3 build 完成后的强制动作，版本 v2.2→v2.3） |
| 上游交接 | [R2-category-and-activity-08-52-31-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R2-category-and-activity-08-52-31-build.md) §8 偏差 DV-01～DV-12、§9 未验证项与 R3 交接；[R2-category-and-activity-08-52-31-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R2-category-and-activity-08-52-31-plan.md) §9 交接备忘 |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权；如有异议请在审批时直接指出）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | A9 全量备份（TD-13）与本轮写库风险 | R2 build §9.4 记录备份仍未执行；R3 将首次引入并发名额写、报名行插入/复用与取消/审核状态流转，且并发测试会造 50 个测试用户 | **R3 全程不做任何 DDL、不执行 [create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql)（含 9 条 `DROP TABLE`，RK-01）、不做物理 DELETE**；验证数据全部走应用接口/Service 产生，统一 `R3`/`r3` 前缀并逻辑删除清理；并发测试用户账号带毫秒时间戳（`user.uk_userAccount` 为**不含 deleteTime 的单列唯一键**，逻辑删除行仍占账号）。建议 build 写库验证前由用户完成一次 `casp_db` 全量备份；若用户书面确认继续接受无备份风险，则按上述隔离方案执行 |
| **D-1** | 待审核报名是否先占名额（契约内部措辞冲突） | [plan-backend.md:480](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L480) 接口表写审核"通过时才占名额"；但同文档 [第 485 行名额策略](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L485) 明确"`needAudit=1` 报名**先占名额**（status=0），驳回时回补"；C8（[第 322 行](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L322)）与已上线的 [ActivityMapper.xml#recountParticipants](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L32-L45) 均按 `status IN (0,1,3)` 对账；根 [plan.md:235](file:///d:/Code/campus-activity-service-platform/plan.md#L235) R3 也写"驳回回补名额" | **按冲突裁决顺序（总纲 + C8/SQL 口径 + 名额策略段优先于接口表过期措辞）：报名即占名额。** `needAudit=0` 落 `status=1` 后调 `increaseParticipants`；`needAudit=1` 落 `status=0` 后同样调 `increaseParticipants`；审核通过 `0→1` **不再动名额**；驳回 `0→5` 调 `decreaseParticipants` 回补；本人取消 `0/1→2` 调 `decreaseParticipants`。"通过时才占名额"一句在 R3 文档与代码注释中明确标注为**废弃措辞**；该名额策略以注释形式写入 [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java)（plan-backend §5.2.4 明文要求） |
| **D-2** | `/cancel` 的操作主体范围 | M4 接口表（[第 479 行](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L479)）鉴权为"**本人**"；但报名状态图（[第 303 行](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L303)）写"`2` 已取消（本人/组织者）"。M4 六个接口中**不存在**组织者移除报名的端点 | **严格按接口契约：`/activitySignUp/cancel` 仅报名记录本人**（按报名行 `userId` 行级校验，非本人返回 40310）。发起人/管理员对报名的管理动作本轮只提供 `/audit`（通过/驳回）；不自行新增"组织者取消报名"接口，若产品需要请在审批时提出，作为 R3 范围内的契约增补处理（需同步回写 plan-backend） |
| **D-3** | 两个分页与导出的身份强制 | 契约规定 `/my/list/page/vo` 为"我的报名"、`/list/page/vo` 为"发起人/管理员按 activityId 查"、`/export` 同名单权限 | ① `/my` 服务端**强制 `userId=当前登录人`**，DTO 不设 `userId` 字段，请求体携带也忽略；② `/list` 与 `/export` 的 `activityId` **必填**（缺失 40000），加载活动后做发起人/管理员行级校验（非属主且非管理员 → 40310，未登录 → 40100）；③ 本轮不提供"管理员跨活动报名总表"，管理员查名单也必须指定 `activityId` |
| **D-4** | Excel 导出实现方式 | 全仓检索确认无 `ResponseBodyAdvice`/`beforeBodyWrite` 包装（仅 [GlobalExceptionHandler.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java) 的 `@RestControllerAdvice` 异常处理）；EasyExcel 3.1.1 已在 pom，样例见 [EasyExcelTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/utils/EasyExcelTest.java) | `POST /export` 接收 JSON `SignUpQueryRequest`，Controller 取 `HttpServletResponse`，**所有校验（登录/activityId/归属/行数上限）通过后再写响应头与 OutputStream**，用 `EasyExcel.write(response.getOutputStream(), SignUpExcelVO.class).sheet("报名名单").doWrite(rows)` 输出；文件名 `URLEncoder.encode("报名名单-"+activityId+"-"+ts+".xlsx","UTF-8").replace("+","%20")`，`Content-Disposition: attachment; filename*=UTF-8''...`；导出复用名单筛选（含 status/keyword），不强制 status；安全上限 `EXPORT_MAX_ROWS=10000`，超限返回 40000 提示缩小筛选范围（先 count 后查，`LIMIT 10000` 兜底） |
| **D-5** | `SignUpVO` / `SignUpExcelVO` 字段集 | plan-backend 只给了接口名，未给 VO 字段表；报名实体 16 列见 [ActivitySignUp.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivitySignUp.java) 与 DDL [create_table.sql:157-179](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L157-L179) | **SignUpVO** = 实体全字段 + `statusText`（枚举中文）+ 活动冗余展示字段 `activityTitle/activityStatus/activityStartTime/activityEndTime/activityLocation`（批量 `listByIds` 装配，活动被逻辑删时这些字段为 null，报名行仍展示）。**SignUpExcelVO** 10 列：学号、姓名、学院、班级、活动标题、报名时间、状态（中文）、报名留言、审核意见、审核时间（`@ExcelProperty` 固定 index，日期用 EasyExcel `@DateTimeFormat("yyyy-MM-dd HH:mm:ss")`）。不导出 `userId`、审核人 id、逻辑删除标记 |
| **D-6** | 通知触发点、事务与发送方式 | C3 要求"报名写入 + 名额扣减 + 通知写入同一事务"；plan-backend [第 673 行](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L673) 与风险表 [第 787 行](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L787) 允许"同事务 try-catch 或 afterCommit"；R2 已在 [ActivityServiceImpl.java:845-864](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L845-L864) 落地 `registerAfterCommit` 私有范式；[NotificationService](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/NotificationService.java) 与 `NotifyTypeEnum.SIGN_UP` 已就绪 | 报名核心写（报名行 + 名额条件 UPDATE）在 `@Transactional(rollbackFor=Exception.class)` 内；**通知统一在事务 `afterCommit` 触发、逐条 try-catch、失败仅 `log.error`**（采用 R2 既有演进口径，视为 C3 允许的替代方案）。R3 三个触发点：① 报名成功/待审核 → 通知**报名学生本人**（`signUp`，`bizType="activitySignUp"`，`bizId=报名行 id`，文案区分 needAudit）；② 本人取消报名 → 通知**活动发起人**（"学生 X 取消了《活动》的报名"，发起人即操作人本人时也照常落一条，保持事件可追溯）；③ 报名审核通过/驳回 → 通知**报名学生**（驳回带原因）。`registerAfterCommit` 在新 ServiceImpl 内复制同语义的 10 行私有方法（**不重构 R2 已验收类**，收敛为公共工具留待 R9） |
| **D-7** | G4 并发、复用与 Mapper 测试落地方式 | 唯一键要求并发主体为 50 个**不同 userId**，库中仅有 2 个学生账号；Hikari 默认池 10；R2 测试范式为 `@SpringBootTest` + 自建自清数据（[ActivityCategoryServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCategoryServiceTest.java)）；plan-backend [§9.1 测试策略表](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L741) **强制"必须有 `ActivityMapperTest` 验证 C1/C2"** | 新增 **3 个测试类**：① `ActivitySignUpConcurrencyTest`：`CountDownLatch` 发令 + 50 线程调用 Service（绕过 HTTP/Token，直接覆盖核心并发逻辑）；夹具 = admin（id=1）经 `ActivityService.addActivity` 建 `maxParticipants=10/needAudit=0/报名窗宽` 的活动（admin 建活动直接 `status=1`），`userService.userRegister` 造 50 个 `r3cc<时间戳>000..049` 用户（口令 `r3cc12345`，≥8 位）；断言成功恰 10、`BusinessException` code=40313 恰 40、无其他异常，重读活动 `currentParticipants=10`、有效报名行=10、未删行=10、distinct userId=10；第二个方法覆盖 A2（同一用户 报名→取消→重报，id 不变、未删行恒 1、status `1→2→1`、名额 `1→0→1`）。② `ActivitySignUpServiceTest`（约 3 个方法）：审核通过/驳回名额分支、取消与重复/时间窗/状态门禁、我的与活动分页 VO 装配。③ `mapper/ActivityMapperTest`（约 2 个方法，§7.3 详设）：真实 MySQL 验证 `increaseParticipants` 满员返回 0（C1）、`decreaseParticipants` 不为负（C2）、`recountParticipants` 与 `status IN (0,1,3)` 口径一致。全部夹具在 finally 逻辑删除清理（报名行 → 活动 → 用户），账号带时间戳保证可重复执行 |
| **D-8** | 分页上限 | agent §5.11：对外接口 pageSize>20 抛 40000，管理端可放宽 100；R2 DV-12 已把三个活动分页统一收紧到 20 | 两个报名 VO 分页（`/my`、`/list`）统一 **pageSize ≤ 20**，不使用 100 档；导出走独立通道（D-4，上限 10000）；不改动 R2 活动分页既有口径 |
| **D-9** | 活动卡片 `registered` 批量口径 | R2 在 [ActivityServiceImpl.java:412-413](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L412-L413) 固定 `vo.setRegistered(false)` 占位，注释要求 R3 批量填充；详情口径见 [第 300-306 行](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L300-L306) | 批量填充与详情/C8 完全同口径：一次 `userId=viewerId AND activityId IN (本页 id) AND status IN (0,1,3)` 查询得到已报名 activityId 集合回填，**每页仅一条 IN SQL，禁止 N+1**；匿名 viewer（id=null）跳过查询全部 false；取消(2)/驳回(5)/爽约(4) 不算已报名 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标（M4 报名并发核心）

1. **报名域 6 个 HTTP 接口**（严格对齐 [plan-backend.md §5.2.4](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L474-L485)）：报名、取消、报名审核、我的报名分页、活动报名名单分页、Excel 导出；业务接口总数 31 → **37**。
2. **启用名额条件更新**：在报名/取消/审核主链路调用现成 [ActivityMapper.increaseParticipants/decreaseParticipants](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L9-L30)，关闭 TD-08；严禁查-改-写与 `updateById` 覆盖名额（B3、RK-02）。
3. **完整报名状态机**：报名四校验（活动状态、报名时间窗、名额、重复）+ `needAudit` 分支 + 四快照写入 + 事务 + 唯一键兜底；取消 `0/1→2` 回补；审核 `0→1/5`，驳回回补；**取消/驳回/爽约后重报复用原行**（RK-05）。
4. **名单查询与导出**：我的报名（强制本人）、活动名单（发起人/管理员）、EasyExcel 导出；同时补齐 R2 遗留的活动卡片 `registered` 批量填充。
5. **通知闭环（仅写库）**：接入报名成功/待审、取消通知发起人、报名审核结果三个触发点；通知查询/已读/未读数仍属 R6，本轮不做。
6. **G4 证据**：自动化并发测试 + **plan-backend §9.1 强制的 `ActivityMapperTest`（C1/C2 条件更新与 recount 实测）** + 服务状态机测试 + 接口 curl 用例 + 全库对账，全部写入 R3 build 文档。

### 1.2 G4 出口判据（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G4-1 | 50 线程同时报 10 名额活动：成功恰好 10；失败恰好 40 且异常 code 均为 40313；无超卖、无唯一键异常外溢为 50000 | `ActivitySignUpConcurrencyTest` 输出 + surefire 报告 + 活动/报名 SQL 核对（A1） |
| G4-2 | 同一用户 报名→取消→立即重报：接口返回同一 signUpId；`(activityId,userId)` 未删行恒为 1；status 与名额变化正确（A2） | 测试断言 + 分步骤 SQL 快照 |
| G4-3 | 收尾对账：根 plan §5.2 对账 SQL（`currentParticipants <> realCnt`）**Empty set**；全库无同 `(activityId,userId)` 的多条未删报名行 | build 记录对账 SQL 与结果 |
| G4-4 | `needAudit=1` 报名落 status=0 且占名额；审核通过 `0→1` 名额不变；驳回 `0→5` 名额回补且通知落库；本人取消 `0/1→2` 回补；非本人取消 40310；重复有效报名 40314；窗口外 40312；状态非法 40311；名单/导出越权 40310/40100 | curl 用例响应 + SQL + notification 行（A3） |
| G4-5 | 6 个新接口在 knife4j 可见（paths 31→37）；导出为可打开的 xlsx（`PK` 魔数/EasyExcel 回读），列与 D-5 一致；活动分页 `registered` 批量正确且 SQL 日志无 N+1 | 启动日志、`/v2/api-docs`、导出文件、SQL 日志 |
| G4-6 | 固定四步全绿：`mvnw clean compile`、`mvnw test`（基线 **8 个 `@Test` / 1 skipped**；R3 计划新增 3 个测试类共约 7 个方法：并发类 2 + 服务类 3 + Mapper 类 2，全量预期约 **15 项 / 1 skipped**，以 surefire 实测为准）、`mvnw -DskipTests package`、jar 启动验证；§7.5 残留检索符合白名单 | build 文档命令输出摘要与 surefire 报告 |

### 1.3 明确不在 R3 范围（防范围蔓延）

- 签到码/扫码签到/补签/作废/爽约定时任务（**R4/G5**，`/activityCheckIn/**`；`SignUpStatusEnum` 的 3/4 状态本轮只做"识别与重报分支"，不产生 3/4 业务流转）。
- 学分发放与成绩单（R5/G6）；通知查询/已读/未读数与 `/notification/**`（R6/G7）；评价（R6）；审计切面与看板（R7）；小程序（R8）。
- 不新增"组织者移除/代取消报名"端点（D-2）；不做报名候补/排队、名额冻结超时、报名表单自定义字段。
- 不修改任何表结构（B2）、不引入新依赖（B7，EasyExcel 已在 pom）、不引入 validation（B5）、不改包名与分层（B1）。
- 不重构 R2 已验收代码（`ActivityServiceImpl` 仅做 §6.2 列明的两处小改）；不执行 `git commit`（用户未明确要求；§5.3"一工作包一提交"仅在用户下达提交指令后执行）。
- **本轮（Plan 阶段）不编写 task/build、不改代码、不回写根 plan.md。**

---

## 2. 现状核对结论（2026-12-17 实测，事实与设计分离）

### 2.1 仓库 / 文档 / Git

- 分支 `feature/p0-baseline`，HEAD `3173ee8 docs: 补充 P0-03 Git 基线已完成记录`，前一提交 `24a758b`（P0 基线）；R1/R2 代码与三件套、根 plan 改动均未提交，`git status --short` 约 **44** 条 M/??（与 R2 build 交付状态一致，非异常）。
- 观察到 `.git/index.lock` 被系统回收站自动清理的提示；随后 `git status/log/branch` 均正常，无需处理；build 期若再遇 index.lock，先确认无 git 进程再按 R2 经验处理，不盲目删锁。
- R3 目标目录已存在且含 R2 三件套：[R2-...-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R2-category-and-activity-08-52-31-plan.md)、`-task.md`、`-build.md`；本文件为该目录第 4 个文件。
- 工程基线：JDK Corretto 1.8.0_514（`C:\Users\joel\.jdks\corretto-1.8.0_514`，R2 验证路径）、Spring Boot 2.7.2、MyBatis-Plus 3.5.2、MySQL 8.0.46、Redis 本地 6379（database 2）、端口 8101、context-path `/api`。

### 2.2 开发库只读核对（10:18，`SELECT` 实测；连接方式沿用 R2）

```text
activity_sign_up 行数 = 0
未删活动 = 2；未删用户 = 4

user:
 id=1 admin          userRole=admin  studentNo=000000
 id=2 2023010101     userRole=user   studentNo=2023010101
 id=4 r2stu01        userRole=user   studentNo=NULL   （R2 验证账号，口令 r2stu12345）
 id=5 r2stu02        userRole=user   studentNo=NULL   （R2 验证账号，口令 r2stu12345）

activity（deleteTime IS NULL）:
 id=1 status=3(已结束) max=200 current=0 needAudit=0 organizer=1  （R2 DV-05 被 Job 正常终结）
 id=2 status=0(待审核) max=50  current=0 needAudit=1 organizer=1
```

- **当前不存在 `status=1` 的活动**：G4 与接口用例所需的报名中活动全部由 R3 自建（admin 建活动直接 status=1，或学生建后由 admin/属主审核通过），不依赖种子 id=1/2。
- `r2stu01/02` 的 `studentNo/userName/userCollege/userClass` 不完整（R2 经注册接口建号，注册仅收账号口令）；快照字段验证前由学生本人调 `POST /user/update/my`（[UserUpdateMyRequest](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/user/UserUpdateMyRequest.java) 含学号/姓名/学院/班级四字段）补全，或由 admin 调 `POST /user/update`（`@AuthCheck(ADMIN_ROLE)`，[UserUpdateRequest](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/user/UserUpdateRequest.java) 含 id 与同四字段）；并发/服务测试新建用户快照列允许为 NULL，快照断言只用补全资料的专用账号。
- 端口：**6379 LISTENING（PID 30120，Redis 在跑）；8101 空闲**（R2 取证后已停应用）。
- `activity_sign_up` 权威 DDL（[create_table.sql:157-179](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L157-L179)）：**16 列**，`signUpTime NOT NULL DEFAULT CURRENT_TIMESTAMP`、`status NOT NULL DEFAULT 1`、`remark/auditRemark varchar(512)`；唯一键 **`uk_activity_user(activityId,userId,deleteTime)`**；普通索引 `idx_userId`、`idx_status`、`idx_signUpTime`。

### 2.3 可直接复用的资产（不重复造轮子）

| 资产 | 位置 | R3 用法 |
| --- | --- | --- |
| 报名实体 | [ActivitySignUp.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivitySignUp.java) | 16 个字段与 DDL 逐列对齐，`@TableId(AUTO)`、`@TableLogic(value="null", delval="now()")` 已就位，直接作为 Service 实体 |
| 报名 Mapper | [ActivitySignUpMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivitySignUpMapper.java) | 空 `BaseMapper`，无自定义方法；R3 不新增 XML（唯一键/条件更新均在 activity 侧） |
| 名额/对账 SQL | [ActivityMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml) | `increaseParticipants`（[L10-L19](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L10-L19)，含 `status=1` 与 `(max=0 OR current<max)`，DV-04 已确认 0=不限）、`decreaseParticipants`（[L22-L30](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L22-L30)，含 `current>0`）、`recountParticipants`（[L33-L45](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L33-L45)） |
| 错误码 | [ErrorCode.java:22-34](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/ErrorCode.java#L22-L34) | 40310 NOT_OWNER、40311 ACTIVITY_STATUS、40312 SIGN_UP_TIME、40313 FULL、40314 REPEAT、40315 INVALID 已全部存在，**R3 不新增错误码**；并发兜底可用 50002 CONCURRENT |
| 报名状态枚举 | [SignUpStatusEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/SignUpStatusEnum.java) | 0 待审核/1 已报名/2 已取消/3 已签到/4 爽约/5 驳回，含 `getEnumByValue`/`getValues`，用于状态校验与 statusText |
| 常量 | [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) | 已有 `MAX_PAGE_SIZE=20`、`ADMIN_MAX_PAGE_SIZE=100`、`SIGN_UP_DEFAULT_STATUS=1`、`ABSENT_DELAY_MINUTES=30`；R3 追加 D-1/D-8 常量 |
| 通知服务 | [NotificationService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/NotificationService.java)、[NotifyTypeEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/NotifyTypeEnum.java) | `send(userId,title,content,notifyType,bizType,bizId)` 与 `sendBatch(...)`；`NotifyTypeEnum.SIGN_UP="signUp"` 已定义 |
| 公共 DTO | [PageRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/PageRequest.java)、[IdRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/IdRequest.java)、[AuditRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/AuditRequest.java) | `/cancel` 复用 `IdRequest`（DV-03 已提前创建）；`/audit` 直接复用 `AuditRequest(id,approved,remark)`；`SignUpQueryRequest extends PageRequest` |
| 活动服务 | [ActivityService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityService.java) / [ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java) | `getById/listByIds`（IService）、`userService.isAdmin(User)` 行级范式、`registerAfterCommit`（[L845-L864](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L845-L864)）、审核校验范式（approved 非空、驳回 remark 必填、≤500，[L430-L452](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L430-L452)）、活动取消时取有效报名人范式（[L499-L508](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L499-L508)） |
| Controller 范式 | [ActivityController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityController.java) | `@RestController @RequestMapping("/activity")`、`@Slf4j`、`@Resource` 注入、`userService.getLoginUser(request)`、`ResultUtils.success(...)`、管理员方法 `@AuthCheck(mustRole=UserConstant.ADMIN_ROLE)`；**R2 实际未使用 `@Api/@ApiOperation` 注解，knife4j 靠中文 Javadoc 展示**（本轮沿用，不额外引入 swagger 注解依赖）；新 Controller 照此，路径 `/activitySignUp` |
| 鉴权细节 | [LoginTokenInterceptor.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/LoginTokenInterceptor.java) | 登录请求头 `X-Login-Token: <token>`，token 失败回退 session；curl 验证沿用 R2 的 `-H "X-Login-Token: ..."` |
| 导出依赖/样例 | `com.alibaba:easyexcel:3.1.1`（pom 已含）、[EasyExcelTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/utils/EasyExcelTest.java) | 实现时重读 API 写法；导出模型用 `@ExcelProperty`/`@DateTimeFormat` |
| 测试范式 | [ActivityCategoryServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCategoryServiceTest.java) | `@SpringBootTest` + `@Resource` Service + 时间戳唯一数据 + finally 逻辑清理；当前 `mvn test` 基线 8 测试 / 1 skipped（CosManagerTest `@Disabled`） |

### 2.4 静态核对中发现的契约级注意点

1. **名额策略冲突**：见 D-1，默认"报名即占名额"，并在 `ActivityConstant` 留策略注释。
2. **取消主体冲突**：见 D-2，默认仅本人。
3. **根 plan 交接措辞校正**：根 [plan.md:384](file:///d:/Code/campus-activity-service-platform/plan.md#L384) 与 R2 build §9.2 提到复用原行 `UPDATE ... SET deleteTime=NULL`。经核对 DDL 与 `@TableLogic`：**业务取消是 `status=2`，行的 `deleteTime` 始终为 NULL**；主流程"取消后重报"只需对该未删行做 `UPDATE status/signUpTime/快照/remark/审核字段`，**不需要也不应显式 set deleteTime=NULL**。`deleteTime` 参与唯一键仅意味着"逻辑删除行不阻塞同键新行"；只有当目标行曾被管理手段逻辑删除时才涉及清 deleteTime，该情况不在业务主流程。R3 实现与文档按此准确表述，避免误导。
4. **R2 预留的 registered 占位**：见 D-9，本轮改为批量填充；详情接口 [getActivityVO](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L300-L306) 已按 `{0,1,3}` 实时计算，无需改口径。
5. **R2 未覆盖、R3 需补证的分支**（R2 build §9.1）：`NotificationService.sendBatch`（活动取消批量通知报名人）、名额条件 UPDATE 并发（G4）、`ActivityStatisticsVO` 非零计数、删除含 `status=0` 待审报名的活动 → 40311。
6. **无 `status=1` 种子活动**（§2.2），所有报名中活动需自建并走审核/管理员创建通道；这同时让"学生建活动 status=0 → 报名被 40311 拦截"成为可自测的状态门禁用例。

---

## 3. 角色 → 用例 → 数据 → 接口 → 权限 → 验收 覆盖矩阵

### 3.1 学生报名生命周期（登录用户）

| 用例 | 入口 | 读写数据 | 权限/错误码 | 验收 |
| --- | --- | --- | --- | --- |
| 直接报名（needAudit=0） | `POST /activitySignUp/add` | 查 activity；INSERT activity_sign_up(status=1，四快照)；`increaseParticipants`；afterCommit 通知本人 | 登录；活动 status=1、窗口内、未满；否则 40400/40311/40312/40313；重复 40314 | G4-4，T-S02 |
| 待审核报名（needAudit=1） | 同上 | INSERT status=0 + 占名额；通知"等待审核" | 同上 | G4-4，T-S10 |
| 取消本人报名 | `POST /activitySignUp/cancel` | 报名行 `0/1→2`；`decreaseParticipants`；通知发起人 | 登录 + 行级本人（否则 40310）；状态非 0/1 → 40315 | G4-2/G4-4，T-S04/T-S08 |
| 取消后/驳回后重报 | `POST /activitySignUp/add` | 命中旧行（status∈2/4/5）→ **UPDATE 复用同一 id**，按 needAudit 置 0/1，刷新 signUpTime/快照/remark，清空旧审核三字段；再次占名额 | 同新增；status∈0/1/3 时 40314 | G4-2，T-S05/T-S12 |
| 查看我的报名 | `POST /activitySignUp/my/list/page/vo` | 分页查 activity_sign_up（强制 userId）；批量装配活动标题/时间 | 登录；忽略请求体 userId；pageSize≤20 | T-S14 |

### 3.2 发起人/管理员名单、审核与导出

| 用例 | 入口 | 读写数据 | 权限/错误码 | 验收 |
| --- | --- | --- | --- | --- |
| 报名审核 | `POST /activitySignUp/audit` | 报名行 `0→1`（不动名额）或 `0→5`（`decreaseParticipants`）；写 auditUserId/Time/Remark；通知学生 | 登录 + 活动发起人/管理员（否则 40310）；仅 status=0 可审（40315）；驳回 remark 必填 ≤500（40000） | G4-4，T-S10/T-S11/T-S13 |
| 活动报名名单 | `POST /activitySignUp/list/page/vo` | 按 activityId 分页；status/keyword 筛选；批量装配活动与 statusText | activityId 必填（40000）；发起人/管理员（40310/40100）；pageSize≤20 | T-S15 |
| 导出名单 | `POST /activitySignUp/export` | 同筛选查全量（上限 10000）；EasyExcel 流式 xlsx | 同名单；超限 40000；校验先于响应提交 | G4-5，T-S16 |
| 活动卡片报名态 | `GET /activity/list/page/vo`（R2 接口增强） | 每页一条 IN 查报名关系回填 `registered` | 公开；登录视角生效，匿名全 false | G4-5，T-S17 |
| 并发抢名额 | Service 层并发测试（非 HTTP） | 50 事务并发 INSERT + 条件 UPDATE |  affected=0 → 40313，事务回滚 | **G4-1** |
| R2 遗留补证 | `/activity/statistics`、`/activity/delete`、`/activity/cancel` | 非零计数；待审报名阻断删除；取消活动 `sendBatch` 通知 | 沿用 R2 权限 | T-S18 |

---

## 4. 接口契约（本轮新增 6 个，严格对齐 plan-backend §5.2.4）

统一返回 `BaseResponse<T>`；JSON 时间格式 `yyyy-MM-dd HH:mm:ss`；Long 序列化为 String 的全局配置沿用；Controller 只收参/取登录人/调 Service，不写业务分支。

### 4.1 接口总表（前缀 `/activitySignUp`，完整 URL 含 context-path 为 `/api/activitySignUp/...`）

| 方法/路径 | 鉴权 | 请求体 | 返回 | 关键错误码 |
| --- | --- | --- | --- | --- |
| `POST /add` | 登录 | `SignUpAddRequest{activityId, remark}` | `BaseResponse<Long>`（报名行 id；重报时为旧行 id） | 40000/40100/40400/40311/40312/40313/40314 |
| `POST /cancel` | 报名本人 | `IdRequest{id}`（报名记录 id，非 activityId） | `BaseResponse<Boolean>` | 40000/40100/40400/40310/40315/50001 |
| `POST /audit` | 活动发起人/管理员 | `AuditRequest{id, approved, remark}`（id=报名记录 id） | `BaseResponse<Boolean>` | 40000/40100/40400/40310/40315/50001 |
| `POST /my/list/page/vo` | 登录 | `SignUpQueryRequest`（activityId/status/keyword/分页排序，**无 userId**） | `BaseResponse<Page<SignUpVO>>` | 40000/40100 |
| `POST /list/page/vo` | 发起人/管理员 | `SignUpQueryRequest`（**activityId 必填**） | `BaseResponse<Page<SignUpVO>>` | 40000/40100/40310/40400 |
| `POST /export` | 发起人/管理员 | `SignUpQueryRequest`（activityId 必填） | **xlsx 二进制流**（非 BaseResponse） | 校验失败仍返回 BaseResponse JSON；成功为文件流 |

> 鉴权说明：`/audit`、`/list`、`/export` 的"发起人/管理员"是**行级权限**（加载 activity 后比较 `organizerId` 与 `loginUser.id`，管理员用 `userService.isAdmin(User)`），**不使用** `@AuthCheck(mustRole="admin")`，因此普通学生访问他人活动得到 **40310** 而非 40101；未带登录态由 `getLoginUser` 抛 **40100**。本轮不新增任何 `@AuthCheck(mustRole="user")`（agent §5.12）。

### 4.2 逐接口规则

**（1）POST /add**

1. 校验 `activityId != null && > 0`；`remark` trim 后可为 null，长度 ≤ 500（与 `activity_sign_up.remark varchar(512)` 及 R2 审核意见口径一致，应用层保守取 500）。
2. 查活动（MP 自动追加 `deleteTime IS NULL`）：不存在 → 40400；`status != 1` → 40311（文案区分待审核/已结束/已取消）。
3. 报名时间窗（列均可空，NULL 端表示不限制）：`signUpStartTime != null && now < signUpStartTime` → 40312"报名尚未开始"；`signUpEndTime != null && now > signUpEndTime` → 40312"报名已结束"。
4. 查本人报名行：`activityId=? AND userId=?`（**不带 status 条件**，MP 自动过滤逻辑删）：
   - 命中且 `status ∈ {0,1,3}` → 40314（待审核/已报名/已签到统一"请勿重复报名"）；
   - 命中且 `status ∈ {2,4,5}` → 走复用 UPDATE（§5.4），不新增行；
   - 未命中 → INSERT，快照四字段取自当前 `User`（studentNo/userName/userCollege/userClass），`signUpTime=new Date()`。
5. 调 `activityMapper.increaseParticipants(activityId)`；`affected == 0` → 抛 40313，事务回滚（报名行一并回滚，无幽灵行）。
6. 注册 afterCommit 通知（D-6），返回报名行 id。
7. 并发同用户双提交由唯一键 `uk_activity_user` 兜底：捕获 `org.springframework.dao.DuplicateKeyException` → 转 `BusinessException(40314)`（不允许 50000 外溢）。

**（2）POST /cancel**

1. `id` 正整数；登录；按报名 id 查行，不存在 → 40400。
2. `signUp.userId.equals(loginUser.id)` 不成立 → 40310（Long 用 `.equals`）。
3. 仅 `status ∈ {0,1}` 可取消，否则 → 40315（已取消/已签到/爽约/驳回不可重复取消）。
4. 条件更新 `UPDATE activity_sign_up SET status=2, updateTime=NOW() WHERE id=? AND status IN (0,1) AND deleteTime IS NULL`（MP `UpdateWrapper`）；影响行 0 → 40315（并发取消）。
5. `decreaseParticipants(activityId)`；`affected == 0` → 抛 50001"名额回补失败，请联系管理员对账"，事务回滚。
6. afterCommit 通知活动发起人（D-6）；返回 true。**不写 deleteTime、不物理删行。**

**（3）POST /audit**

1. 复用 `AuditRequest`：`id` 正整数、`approved` 非空；驳回（approved=false）时 `remark` 必填且 ≤ 500（通过时 remark 可空，若传则同样限长）。
2. 登录；查报名行（40400）；查其活动（40400）；`isAdmin(loginUser) || activity.organizerId.equals(loginUser.id)` 否则 40310。
3. 报名行 `status` 必须为 0，否则 40315。
4. 条件更新 `WHERE id=? AND status=0`：通过 → `status=1`；驳回 → `status=5` + 写 `auditRemark`；两分支均写 `auditUserId=loginUser.id`、`auditTime=NOW()`。影响行 0 → 40315（并发取消/审核）。
5. **仅驳回分支**调 `decreaseParticipants` 回补名额（affected=0 → 50001 回滚）；通过分支不碰名额（D-1）。
6. afterCommit 通知报名学生审核结果；返回 true。

**（4）POST /my/list/page/vo**

- 登录；`SignUpQueryRequest` 分页校验（current≥1、1≤pageSize≤20）；强制 `eq("userId", loginUser.id)`，请求体任何 userId 不读取。
- 可选 `activityId`（精确）、`status`（枚举合法值，非法 40000）、`keyword`（学号/姓名 OR 模糊）；排序白名单 `{signUpTime,createTime,status,id}`，非法/缺省走 `signUpTime DESC`。
- VO 批量装配活动标题/状态/起止时间/地点（一次 `listByIds`）与 `statusText`。

**（5）POST /list/page/vo**

- 同（4）的查询/排序/装配；但 `activityId` 必填（null/≤0 → 40000），加载活动并做发起人/管理员校验（活动不存在 40400、越权 40310）；**不强制 status**（名单需含已取消/驳回记录供组织者追溯），前端可传 status 筛选。

**（6）POST /export**

- 入参与（5）完全相同（`activityId` 必填 + 同行级权限）；不分页，先 `count` 做 10000 上限校验，再以相同 `QueryWrapper`（`LIMIT 10000` 兜底）取数并装配为 `SignUpExcelVO`。
- 校验全部通过后设置响应头并写出；文件名与编码见 D-4；导出列固定 10 列（D-5）；空结果也导出仅含表头的合法 xlsx（不报错）。

---

## 5. 数据模型与业务规则

### 5.1 表与唯一键（本轮零 DDL）

- 仅使用既有 `activity_sign_up`（[DDL](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L157-L178)）与 `activity` 名额两列；不新增列、索引、表。
- 唯一键 `uk_activity_user(activityId,userId,deleteTime)` 的正确语义：业务取消是状态 `2` 而非逻辑删除，`deleteTime` 仍为 NULL，因此**取消后重报不能 INSERT**（必撞唯一键），必须 UPDATE 原行（RK-05，A2）。
- 逻辑删除只用于测试/纠错清理（`removeById` → `SET deleteTime=now()`）；MP 查询自动带 `deleteTime IS NULL`，本轮不写报名 XML，故无需手写该条件；activity 侧自定义 XML 已显式书写。

### 5.2 新增 DTO/VO/Excel 模型字段（最终以 task 清单为准）

| 模型 | 字段（除注明外均为普通私有字段 + Lombok `@Data` + `Serializable`） |
| --- | --- |
| `model/dto/signup/SignUpAddRequest` | `Long activityId`（必填，手写校验）；`String remark`（可选，≤500）。**不得**出现 userId/status/currentParticipants/快照字段（服务端托管） |
| `model/dto/signup/SignUpQueryRequest extends PageRequest` | `Long activityId`；`Integer status`；`String keyword`（学号/姓名模糊）。**不设 userId**（D-3）。说明：plan-backend 只给出 DTO 名称未列字段，`status/keyword` 与排序白名单为本 plan 提出的最小查询集（审批可否决；若要求严格最小实现，task 可砍 keyword，仅保留 activityId/status + 分页） |
| `model/vo/SignUpVO` | 实体全字段：`id, activityId, userId, studentNo, userName, userCollege, userClass, signUpTime, status, auditUserId, auditTime, auditRemark, remark, createTime, updateTime`；扩展 `String statusText`、`String activityTitle`、`Integer activityStatus`、`Date activityStartTime`、`Date activityEndTime`、`String activityLocation`；`serialVersionUID=1L` |
| `model/vo/SignUpExcelVO` | `@ExcelProperty(index=0..9)`：学号 `studentNo`、姓名 `userName`、学院 `userCollege`、班级 `userClass`、活动标题 `activityTitle`、报名时间 `signUpTime`（`@DateTimeFormat("yyyy-MM-dd HH:mm:ss")`）、状态中文 `statusText`、报名留言 `remark`、审核意见 `auditRemark`、审核时间 `auditTime`（同日期格式）；类上 `@ColumnWidth` 或列注解保证可读 |

### 5.3 报名状态机（R3 相关切片）

```text
                 needAudit=0
  (无记录) ────────────────────> 1 已报名 ──本人取消──> 2 已取消
      │                            │  ▲                    │
      │ needAudit=1                │  │重报(UPDATE 原行)    │重报：按 needAudit
      ▼                            │  └────────────────────┘ 回到 0/1
      0 待审核 ──审核通过──────────┘
      │  ├──审核驳回──> 5 报名驳回 ──重报(UPDATE)──> 0/1
      │  └──本人取消──> 2 已取消   ──重报(UPDATE)──> 0/1
      └──(R4) 签到流转归 R4：按 plan-backend M5 与 §2.4，预期 1 已报名 ──签到──> 3
             （是否允许 0 待审核记录签到由 R4 契约细化，R3 不实现、不预判）
  3 已签到 / 4 爽约：R3 不产生这两个状态的流转；命中 {0,1,3} 一律视为有效报名拒绝重复，
                     命中 {2,4,5} 允许走复用分支（4 为 R4 预置兼容）。
```

- 审核流转仅 `0→1`（通过）与 `0→5`（驳回），均为条件更新天然防并发。
- 取消流转 `0/1→2`；status=3 的记录不允许经 `/cancel` 取消（返回 40315，签到域归 R4）。
- 复用重报时旧审核三字段（`auditUserId/auditTime/auditRemark`）必须显式置 NULL（新一轮报名），`signUpTime` 刷新为当前时间，四个快照按当前 User 重新赋值（快照只在报名/重报写入，绝不随 User 更新反写历史行之外的逻辑，RK-08/C7）。

### 5.4 报名固定写入顺序（agent §5.9，不可调整）

```text
1) 查活动：存在(40400)、status=1(40311)、报名时间窗(40312)
2) 查本人报名行（activityId+userId，不带 status）
   - status ∈ {0,1,3} → 40314
   - status ∈ {2,4,5} → UpdateWrapper 条件复用：
         WHERE id=old.id AND status IN (2,4,5)
         SET status=新状态(needAudit?0:1), signUpTime=NOW(),
             studentNo/userName/userCollege/userClass=最新快照,
             remark=新 remark, auditUserId/auditTime/auditRemark=NULL
   - 不存在 → INSERT（此刻赋四快照与 signUpTime）
3) activityMapper.increaseParticipants(activityId)
   affected=0 → throw SIGN_UP_FULL_ERROR(40313)，整个 @Transactional 回滚
4) 注册 afterCommit 通知（事务提交后发送，失败仅日志）
5) 返回 signUpId（INSERT 取自增 id；复用取旧行 id）
```

- **先落报名行再扣名额**：扣减失败时报名插入/复用随事务回滚，避免"扣了名额没有报名行"的幽灵计数；反过来（先扣后插）会在插入失败时产生幽灵名额。
- 并发同用户双请求的 `DuplicateKeyException` 在 Service 边界捕获转 40314（D-7 测试同时覆盖不同用户并发；同用户并发提交作为可选增强用例）。
- 取消/审核的名额回补同理：先做报名行条件状态更新，再 `decreaseParticipants`，任一步失败整体回滚。

### 5.5 名额一致性（C1/C2/C8，B3）

- 扣减唯一入口 [increaseParticipants](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L10-L19)：单条 UPDATE，WHERE 含 `deleteTime IS NULL AND status=1 AND (maxParticipants=0 OR currentParticipants<maxParticipants)`；affected=0 即"满/状态不符"，统一抛 40313。
- 回补唯一入口 [decreaseParticipants](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L22-L30)：含 `currentParticipants>0` 防负数；返回 0 属于数据异常，抛 50001 并保留事务回滚。
- **禁止**在新代码中对 activity 使用 `updateById`/`saveOrUpdate` 写 `currentParticipants`/`version`；grep 门禁见 §7.5。
- 对账口径固定 `status IN (0,1,3)`（0 待审占名额、1 已报名、3 已签到）；管理员手动兜底继续用 R2 已上线的 `POST /activity/recount`，本轮不改其 SQL。
- 活动被 R2 `/activity/cancel` 取消时**不联动释放名额**（R2 既有行为）；学生事后取消本人报名会经 decrease 正常回补，属预期路径，build 记录该现象但不在 R3 修改 R2 逻辑。

### 5.6 查询、排序、分页与导出

- 两个 VO 分页统一：`current≥1`、`1≤pageSize≤20`（D-8）；`sortField` 先过 `SqlUtils.validSortField`（拒空白/括号/等号）再命中报名域白名单，否则默认 `signUpTime DESC`；`sortOrder` 仅 `asc` 忽略大小写视为升序，其余按降序（沿用 R2 `isAscOrder` 范式）。
- keyword 生成 `(studentNo LIKE ? OR userName LIKE ?)` 的分组 OR，避免与其他 AND 条件错配。
- VO 装配批量 IN：活动 `listByIds(activityIdSet)` 一次、（如需要）用户信息直接用报名行快照不再查 user；禁止在 `stream().map` 内查库。
- 导出与名单共用同一 QueryWrapper 构造方法（不分页版本）；EasyExcel 写出在 Service 提供 `List<SignUpExcelVO>` 数据、Controller 负责响应流，或 Service 接收 `HttpServletResponse`——task 阶段二选一，默认采用前者（Service 不依赖 Servlet API，除既有的 HttpServletRequest 取登录人外保持可测）。

### 5.7 通知触发矩阵（仅写 notification 表，R6 做查询）

| 触发 | 接收人 | notifyType | bizType / bizId | 时机 | 失败处理 |
| --- | --- | --- | --- | --- | --- |
| 报名成功（needAudit=0） | 报名学生 | `signUp` | `activitySignUp` / 报名行 id | afterCommit | try-catch + `log.error`，不影响报名 |
| 报名已提交待审核（needAudit=1） | 报名学生 | `signUp` | 同上 | afterCommit | 同上 |
| 本人取消报名 | 活动发起人（organizerId，可能为操作人自己） | `signUp` | 同上 | afterCommit | 同上 |
| 审核通过 / 驳回 | 报名学生 | `signUp` | 同上 | afterCommit | 同上 |
| （补证）活动取消批量通知 | 有效报名人 | `activity` | `activity` / activityId | R2 已实现，R3 T-S18 用真实报名补测 `sendBatch` | R2 已隔离 |

---

## 6. 改动面与技术方案

### 6.1 新增文件（主代码 7 个 + 测试 3 个）

| # | 文件（绝对路径） | 职责/关键方法 |
| --- | --- | --- |
| 1 | [SignUpAddRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/signup/SignUpAddRequest.java) | 报名请求 DTO：activityId、remark |
| 2 | [SignUpQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/signup/SignUpQueryRequest.java) | 报名查询 DTO：activityId、status、keyword + 继承分页 |
| 3 | [SignUpVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/SignUpVO.java) | 报名展示对象（D-5 全字段 + 活动冗余字段） |
| 4 | [SignUpExcelVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/SignUpExcelVO.java) | EasyExcel 导出行模型（10 列） |
| 5 | [ActivitySignUpService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivitySignUpService.java) | `extends IService<ActivitySignUp>`；定义 addSignUp/cancelSignUp/auditSignUp/listMySignUpVOPage/listActivitySignUpVOPage/listExportRows |
| 6 | [ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) | 核心实现：固定写入顺序、条件状态更新、名额调用、复用分支、QueryWrapper、VO/Excel 装配、afterCommit 通知、私有校验与分页方法 |
| 7 | [ActivitySignUpController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java) | `@RestController @RequestMapping("/activitySignUp")`，6 个 POST 端点（export 操作 HttpServletResponse） |
| 8 | [ActivitySignUpConcurrencyTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivitySignUpConcurrencyTest.java) | G4-1 五十线程抢十名额；G4-2 取消重报复用（A1/A2） |
| 9 | [ActivitySignUpServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivitySignUpServiceTest.java) | 审核/驳回/取消状态机、时间窗/状态门禁、我的分页与 VO 装配（A3 服务层覆盖，约 3 个测试方法） |
| 10 | [ActivityMapperTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/mapper/ActivityMapperTest.java) | **plan-backend §9.1 强制**：真实 MySQL 验证 C1 满员条件 UPDATE 返回 0、C2 回补不为负、recount 口径（约 2 个测试方法，详设 §7.3） |

> 上表路径中尚不存在的文件为**计划新增**，批准后在 task 中按编号创建；包目录 `model/dto/signup/` 为新建子包（与 `dto/activity`、`dto/category` 并列，符合 B1 分层）；测试目录 `src/test/java/com/yupi/springbootinit/mapper/` 为新建。**[ActivitySignUpMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivitySignUpMapper.java) 已在 M0 创建（空 `BaseMapper`），不属于新增文件**，本轮直接注入使用、不新增其 XML；[IdRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/IdRequest.java)、[AuditRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/AuditRequest.java) 同为既有文件直接复用。

### 6.2 修改文件（仅 2 个主代码文件）

1. [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java)
   - 增加名额策略块注释（D-1 裁决：报名即占、0 待审占名额、通过不调整、驳回/取消回补、C8 对账口径）。
   - 追加常量：`List<Integer> EFFECTIVE_SIGN_UP_STATUSES = Arrays.asList(0,1,3)`、`int SIGN_UP_REMARK_MAX_LENGTH = 500`、`int SIGN_UP_EXPORT_MAX_ROWS = 10000`。
2. [ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java)
   - `buildActivityVOList`（[L388-L422](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L388-L422)）：把 `vo.setRegistered(false)` 占位替换为 D-9 的批量 IN 查询 + Set 回填（匿名跳过）。
   - 将类内私有 `EFFECTIVE_SIGNUP_STATUSES`（[L115-L118](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L115-L118)）改为引用 `ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES`（单一事实源；detail/cancel 两处引用同步替换）；**不改动**任何已验收的审核/取消/Job/统计逻辑。改完跑全量测试防回归。

### 6.3 分层与编码约定（对齐 agent.md，task 验收引用）

- Controller 无业务逻辑；校验全部在 Service（`ThrowUtils.throwIf` + 中文消息），不引入 javax validation。
- 写方法 `@Transactional(rollbackFor = Exception.class)`；名额只走 ActivityMapper 两条条件 UPDATE；报名状态更新用带状态条件的 `UpdateWrapper`，不用全实体 `updateById`。
- 时间统一 `java.util.Date`；`@Slf4j`；日志禁止输出密码、完整手机号、token（本轮日志只出现 id/状态/行数）。
- 不新增 pom 依赖、不改 yml、不改启动类/扫描配置、不新增 Mapper XML（除非 task 证明必要并在 build 偏差中说明）。
- 命名/注释风格对齐 R2 新增类（类头中文 Javadoc 注明 M4 与对应 plan 决策号）；接口说明用中文 Javadoc，与 [ActivityController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityController.java) 实际风格一致（不新增 `@Api` 注解）。
- 校验方法按 agent §5.5 精神落在 Service（如 `validSignUpAdd`/`validSignUpQuery`/`validSignUpAudit`，DTO 入参，沿用 R2 私有校验范式）：长度上限不得超过 DDL 列宽（remark 应用层 500 < `varchar(512)`），错误提示纯中文、不带枚举英文名与堆栈。
- `@Transactional` 只加在 Service 的 **public 接口实现方法**上，并发测试必须经注入的代理 Bean 调用，禁止同类自调用（agent §10 陷阱 13：自调用会使事务失效）。
- 变更控制（agent §9）：build 中若发现本 plan 或 M4 契约不可行，先记录"冲突点 + 证据 + 建议方案"并提请用户确认，不静默偏离；执行偏差沿用 R2 方式以 DV-xx 登记到 R3 build §8。

---

## 7. 验证与验收口径

### 7.1 固定四步（根 plan §5.2，build 留摘要；命令沿用 R2 已验证环境）

```powershell
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
.\mvnw.cmd -q clean compile      # 0 error，无新增未使用 import
.\mvnw.cmd test                  # 基线 8 个 @Test/1 skipped；R3 新增约 7 个方法后全量约 15 项/1 skipped（以 surefire 实测为准）
.\mvnw.cmd -q -DskipTests package
# 启动前：Redis 6379 应 LISTENING（当前 PID 30120）；8101 应空闲
& "C:\Users\joel\redis\bin\redis-server.exe" --port 6379   # 若已停则后台启动，redis-cli ping=PONG
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar         # 启动后等待约 20s
```

- 启动成功判据：无 `BeanCreationException`/`BindingException`/`Invalid bound statement`；knife4j `/v2/api-docs` 业务 paths 由 31 增至 **37**（DV-10 口径：不含 `/api/` 根与 `/setMenu` 历史端点），出现 `/activitySignUp/**` 6 键。
- 接口验证沿用 R2 方式：PowerShell `curl.exe` + `-H "X-Login-Token: <token>"`，JSON 请求体用 UTF-8 无 BOM 文件 `--data-binary "@target/r3-xx.json"`，避免引号/中文问题；build 记录登录与 token 获取过程但不回写口令到本文档之外的位置。

### 7.2 接口用例 → 门禁映射（执行顺序由 task 按状态依赖编排）

**夹具准备**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-S00 | 确认 Redis/8101；admin、r2stu01、r2stu02 登录取 token；r2stu01/02 各自调 `POST /user/update/my` 补全资料（R3S01/R3学生甲/计算机学院/软工2301；R3S02/R3学生乙/同院/软工2302；失败时改用 admin `/user/update` 带 id）；注册时间戳账号 `r3stu<ts>` 备用 | 登录 code=0；资料更新 code=0，SQL 快照源字段就绪（id=4/5 四字段非空） |
| T-S01 | r2stu01 建活动 A（needAudit=0，max=2，窗口=now-1h~now+1d，start=now+2d，end=+3d，categoryId=1）、B（needAudit=1，max=10）、C（报名结束=now-1h 的过期窗口）、E（needAudit=1，供删除阻断用）、F（needAudit=0，供活动取消批量通知用）；admin 审核 A/B/C/E/F 全部通过 | 建活动返回 id 且 status=0；审核后 status=1；时间校验通过（R2 DV-09 严格早于） |

**报名/重复/取消/复用/满员**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-S02 | r2stu01 报 A | code=0 返回 SA1；SQL status=1、四快照=R3S01 资料、signUpTime 非空；A.current=1 |
| T-S03 | r2stu01 再次报 A | **40314**；A.current 不变 |
| T-S04 | r2stu01 `/cancel {id:SA1}` | code=0；SQL status=2、**deleteTime IS NULL**；A.current=0 |
| T-S05 | r2stu01 再报 A | code=0 且返回 id **=SA1**；该 `(A,4)` 未删行 count=1；status=1；signUpTime 刷新；A.current=1（G4-2 接口侧证据） |
| T-S06 | r2stu02 报 A（SA2，current=2）→ r3stu 报 A | 前者 code=0；后者 **40313**；A.current=2；无 r3stu 报名行（事务回滚） |
| T-S07 | r2stu02 取消 SA2 → r3stu 再报 A（SA3） | 取消 code=0、current=1；重报 code=0、current=2；notification 出现 `signUp/activitySignUp/SA2` 给发起人 r2stu01 |
| T-S08 | r2stu02 越权取消 SA1 → r2stu01 取消 SA1 → 再次取消 SA1 | 依次 **40310** → code=0（current 2→1）→ **40315** |

**时间窗/状态门**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-S09 | r2stu01 报 C（窗口已过）；报自建待审活动 D（不审核）；报种子 id=1（status=3） | 分别 **40312、40311、40311**；D 为学生自建 status=0，无需造待审报名 |

**报名审核状态机**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-S10 | r2stu02 报 B（SB1）；r2stu01（发起人）`/audit {id:SB1,approved:true}` | 报名后 status=0、B.current=1；审核后 status=1、auditUserId=4、auditTime 非空、**B.current 仍=1**；通知 userId=5 |
| T-S11 | r3stu 报 B（SB2，current=2）；审核驳回不带 remark → 带 remark="R3材料不全" | 缺 remark **40000** 且 status 仍 0；驳回 code=0 → status=5、auditRemark 落库、**B.current=1**；通知 r3stu |
| T-S12 | r3stu 重新报 B → 取消 | 复用 **SB2 同 id**、status=0、current=2；取消后 status=2、current=1（0→2 回补） |
| T-S13 | 对已取消 SB2 审核；审核不存在 id；r2stu02 审核 SB1（非 B 发起人） | **40315；40400；40310** |

**查询/导出/批量 registered**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-S14 | r2stu01 `/my/list/page/vo {pageSize:10}`；请求体加 `"userId":5`；`pageSize=21`；不带 token | 仅返回 userId=4 的报名（含 SA1 等），userId 注入无效；超限 **40000**；匿名 **40100**；记录含 statusText/activityTitle/时间 |
| T-S15 | r2stu01 `/list/page/vo {activityId:A}` 全状态；加 `keyword:"R3S01"`/`status:2`；缺 activityId；r3stu 调该接口；匿名 | 名单含 SA1/SA2/SA3（含已取消）与快照；筛选生效；缺参 **40000**；越权 **40310**；匿名 **40100** |
| T-S16 | r2stu01 `/export {activityId:A}`（及带 status=2 筛选）；r3stu 导出 A | 得到 .xlsx 二进制（响应头含 filename* 与 xlsx Content-Type，文件头 `PK`，EasyExcel/解压可打开，10 列表头与 D-5 一致，行数=筛选计数）；越权返回 JSON **40310** 而非文件 |
| T-S17 | r2stu01 重新报 A（若 T-S08 后有名额，复用 SA1）后查公开 `/activity/list/page/vo`；r2stu02、匿名同查 | A 对 r2stu01 `registered=true`、对 r2stu02=false（SA2 已取消）、匿名全 false；SQL 日志每页仅一条 activity_sign_up IN 查询；B 卡片按实际有效关系显示 |

**R2 遗留补证与收尾**

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-S18a | r2stu01 查 `/activity/statistics?id=A`（owner）；r2stu02 查 A | 各状态计数与 SQL 一致且出现非零 approved/canceled；非 owner **40310** |
| T-S18b | E（needAudit=1 已通过）由 r2stu02 报一条 status=0；r2stu01 `/activity/delete {id:E}` | **40311**（存在待审报名，R2 未实证分支）；随后由 r2stu02 本人 `/cancel`（或 r2stu01 `/audit` 驳回）释放后，r2stu01 再删 E → code=0（逻辑删） |
| T-S18c | F 由 r2stu01、r2stu02 各报一条（有效）；r2stu01 `/activity/cancel {id:F}` | F `1→5`；notification 经 **sendBatch** 给两名报名人各一条（R2 未覆盖分支补证）；报名行与名额保持 R2 既有取消语义 |
| T-S19 | 全部 R3 活动/报名/用户经接口或 Service 逻辑清理；执行 §7.4 对账与残留 SQL | 对账 0 差异；无残留未删 R3-G4 活动/报名；测试用户 deleteTime 非空（物理保留，账号带时间戳不影响复跑） |

### 7.3 并发测试设计（G4，自动化主证据）

- 测试类与夹具见 D-7；并发参数固定：50 线程、`CountDownLatch` 发令、`ExecutorService` 固定 50 线程、`await(120s)` 兜底；不断言时序，只断言数据库真相与异常 code 分布。
- 线程内直接调用 `activitySignUpService.addSignUp(req, user)`（事务边界在 Service 代理上生效；注意必须通过注入的代理 Bean 调用，不能在同类内自调用）。
- Hikari 连接池默认 maximum-pool-size=10 会让获取连接排队，**不影响正确性结论**（50 个业务线程仍全部发起，条件 UPDATE 串行化在 activity 行锁上）；不为本测试修改 yml/池大小。
- 复用测试与状态机测试放 `ActivitySignUpServiceTest`；每个方法独立夹具并在 `finally` 清理，保证可重复执行；若出现非 40313 异常（如死锁/锁等待/50000），测试失败并保留 surefire 输出作为缺陷证据，不得在测试中吞掉后放宽断言。

**`ActivityMapperTest` 详设（plan-backend §9.1 强制，C1/C2 的 SQL 级证据）**

- 类位置 `src/test/java/com/yupi/springbootinit/mapper/ActivityMapperTest.java`，`@SpringBootTest`，注入 `ActivityMapper`、`ActivitySignUpMapper`、`ActivityService`（夹具活动经 Service + admin User 创建以满足全部 NOT NULL/业务校验，被测对象仍是 Mapper 条件 SQL）。
- 用例 M-T1（C1 超卖防护 + 0 名额不限）：建 `maxParticipants=1,needAudit=0,status=1` 活动 → 首次 `increaseParticipants` 返回 1 且 `current=1` → 第二次返回 **0** 且 `current` 仍为 1（不超卖）；另建 `maxParticipants=0` 活动连续 increase 两次均返回 1（0=不限，DV-04 回归），随后用 decrease 复位。
- 用例 M-T2（C2 回补非负 + recount 口径）：`current=0` 时 `decreaseParticipants` 返回 **0** 且不出现负数；increase 一次后 decrease 返回 1 且归零；经 `ActivitySignUpMapper` 插入 status 分别为 0/1/2/3/5 的 5 条报名（同活动不同测试用户或直接构造最小合法实体，注意唯一键含 userId+deleteTime，需 5 个不同 userId），调用 `recountParticipants(activityId)` 后活动 `currentParticipants=3`（仅 0/1/3 计数）；逻辑删除夹具报名与活动清理。
- 测试内直接写 Mapper 仅用于构造/清理夹具与验证 SQL，**不改变"业务代码只能经 Service 调名额方法"的约束**；清理一律 MP `delete`（逻辑删除），不发物理 DELETE/TRUNCATE。

**`ActivitySignUpServiceTest` 用例规划（约 3 个方法，A3 服务层证据）**

1. `auditAndCancelQuotaFlow`：needAudit=1 活动，学生报名 → status=0/current=1；发起人审核通过 → status=1/current 不变；再报第二条并驳回 → status=5/current 回补；本人取消 0/1 → status=2 且回补；重复报名 40314、非本人取消 40310、非法状态取消/审核 40315 各至少断言一次。
2. `signUpGuardsAndReuse`：窗口未开始/已结束 → 40312；活动 status=0/3 → 40311；满员 → 40313；取消后重报返回同一 id 且字段刷新（与并发类的复用方法互为补充，此处侧重状态码与快照）。
3. `myAndActivityPageAndVO`：构造跨两活动、含不同 status 的报名，验证 `/my` 等价查询只返回本人、分页上限、status/keyword 过滤、`SignUpVO.statusText` 与活动冗余字段批量装配正确（无 N+1 可结合 SQL 日志人工核对）。
- 所有测试方法使用独立时间戳前缀夹具并在 `finally` 按"报名 → 活动 → 用户"顺序逻辑删除；断言失败也必须执行清理。

### 7.4 数据对账（build 执行并记录，SQL 可直接在 Git Bash mysql 客户端运行）

```sql
-- 1) 根 plan §5.2 全库名额一致性：期望 Empty set
SELECT a.id, a.currentParticipants AS cur,
       (SELECT COUNT(1) FROM activity_sign_up s
         WHERE s.activityId = a.id AND s.deleteTime IS NULL
           AND s.status IN (0,1,3)) AS realCnt
  FROM activity a
 WHERE a.deleteTime IS NULL
HAVING a.currentParticipants <> realCnt;

-- 2) 同一活动同一用户不得有多条未删报名行（RK-05）：期望 Empty set
SELECT activityId, userId, COUNT(*) AS aliveRows
  FROM activity_sign_up
 WHERE deleteTime IS NULL
 GROUP BY activityId, userId
HAVING COUNT(*) > 1;

-- 3) G4 活动专项（替换 ? 为测试活动 id）：cur=10、realCnt=10、totalAlive=10
SELECT a.id, a.currentParticipants AS cur,
       (SELECT COUNT(1) FROM activity_sign_up s
         WHERE s.activityId=a.id AND s.deleteTime IS NULL AND s.status IN (0,1,3)) AS effectiveCnt,
       (SELECT COUNT(1) FROM activity_sign_up s
         WHERE s.activityId=a.id AND s.deleteTime IS NULL) AS aliveRows
  FROM activity a WHERE a.id = ?;

-- 4) 复用行核对：同一 (activityId,userId) 物理行数（含逻辑删）与最大 id 一致性
SELECT id, activityId, userId, status, signUpTime, deleteTime
  FROM activity_sign_up WHERE activityId = ? AND userId = ? ORDER BY id;

-- 5) 通知触发核对（R3 三类 + sendBatch 补证）
SELECT id, userId, notifyType, bizType, bizId, isRead, createTime
  FROM notification WHERE bizType = 'activitySignUp'
     OR (bizType='activity' AND createTime >= '2026-12-17 00:00:00')
 ORDER BY id DESC LIMIT 50;

-- 6) R3 测试数据残留核对：未删行期望 0（逻辑删除行允许物理保留）
SELECT (SELECT COUNT(1) FROM activity WHERE activityTitle LIKE 'R3-%' AND deleteTime IS NULL) AS r3_acts,
       (SELECT COUNT(1) FROM activity_sign_up s JOIN activity a ON a.id=s.activityId
         WHERE a.activityTitle LIKE 'R3-%' AND s.deleteTime IS NULL) AS r3_signups,
       (SELECT COUNT(1) FROM user WHERE userAccount LIKE 'r3cc%' AND deleteTime IS NULL) AS r3_users;
```

### 7.5 残留与合规检索（G4 收尾）

1. 新增报名代码检索 `setCurrentParticipants`：**0 命中**（仅允许 R2 [ActivityServiceImpl.java:162](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L162) 建活动初始化 0）。
2. 检索 `increaseParticipants|decreaseParticipants`：调用点只出现在 `ActivitySignUpServiceImpl`（测试/XML/接口声明除外）；不存在对 activity 的 `updateById` 写名额。
3. 新增代码检索 `DuplicateKeyException`：add 链路必须有捕获转 40314 的明确分支。
4. 新增 DTO 检索 `currentParticipants|version|auditUserId|organizerId|status`：`SignUpAddRequest` **0 命中**（Query DTO 的 status 为合法筛选字段，逐一说明）。
5. 全仓检索 `isDelete|ASSIGN_ID|DigestUtils|userPassword` 在 R3 新增文件中 0 命中；不出现 `sessionKey/session_key`。
6. `@Transactional(rollbackFor = Exception.class)` 覆盖 add/cancel/audit 三个写方法；`@Scheduled` 不新增（报名无定时任务）。
7. `pom.xml`、`application*.yml`、启动类、`sql/` 目录 **git diff 为空**（本轮零新依赖/零 DDL/零配置变更）。
8. `git status --short` 改动文件与 §6.1/§6.2 清单 + task/build 文档一致，无意外文件（尤其无 `target/r3-*.json`、导出 xlsx、应用日志被跟踪；导出文件放 `target/` 或 build 证据目录并在 build 列出）。
9. 导出接口实测响应在越权/参数错误时返回 JSON 而非损坏文件；成功响应可被 EasyExcel 回读。
10. 测试结束后 §7.4 第 6 项残留为 0；逻辑删除的 r3cc 用户账号带时间戳，不影响复跑。

---

## 8. 风险与对策

| 风险 | 等级 | 对策 |
| --- | --- | --- |
| **RK-01** 误执行 `create_table.sql`（9 条 DROP）毁灭数据；R3 首次产生并发写 | 高 | 全程禁止执行该脚本与物理 DELETE；D-0 备份/风险书面确认；造数只走接口/Service；任何手工 SQL 仅限 `SELECT` 与带主键条件的核对 |
| **RK-02** 名额写成查-改-写导致超卖 | 高 | 只允许两条条件 UPDATE；代码评审 + §7.5 检索；G4 五十线程测试为不可跳过门禁（B9），不过不进 R4 |
| **RK-05** 取消后重报 INSERT 撞唯一键 | 中高 | 固定"查唯一未删行 → UPDATE 复用"；A2/G4-2 断言同 id 与行数；`DuplicateKeyException` 兜底转 40314 |
| 并发下同用户重复提交/事务 rollback-only 处理不当 | 中 | 唯一键兜底；只捕获 `DuplicateKeyException` 转业务异常并随回滚结束；不 catch 后继续写库；并发测试观察无 50000 外溢 |
| 50 线程测试受本机/Hikari/负载影响出现抖动或死锁误报 | 中 | CountDownLatch + 120s 超时；断言基于最终数据库真相与 code 计数；失败保留 surefire 与 SQL 日志；可重复执行且数据自清；若暴露真实死锁则修代码而非放宽断言 |
| 测试用户账号撞 `uk_userAccount`（不含 deleteTime） | 中 | 账号统一 `r3cc<毫秒时间戳>序号`；finally 逻辑删除；复跑换新时间戳 |
| **RK-08** 报名快照被后续 User 更新反写/重报未刷新 | 中 | 快照仅在 add/复用 UPDATE 时写入；不新增 User→sign_up 级联更新；T-S02/T-S05 核对快照值与刷新时间 |
| 导出大结果集 OOM/响应提交后才发现校验失败 | 中 | 先 count 上限 10000、`LIMIT` 兜底；所有鉴权与参数校验在获取 OutputStream 前完成；EasyExcel 逐行写出 |
| 通知 afterCommit 辅助方法与 R2 重复、未来漂移 | 低 | 本轮接受 10 行私有复制（不动 R2 已验收类）；在 build 偏差表登记"R9 收敛为 TransactionUtils/通知门面"；通知失败绝不影响主事务 |
| 范围蔓延（组织者代取消、跨活动总表、报名表单扩展、顺手重构） | 中 | §1.3 负面清单 + D-2/D-3 默认口径；契约缺口先记录并请用户裁决，不自行加端点/字段 |
| 无备份期间（TD-13）并发/清理误操作污染库 | 中 | 前缀隔离 + 只逻辑删除 + 对账；写库验证前再次提示 D-0；不更新/删除 id=1/2 种子与 R2 保留账号（除 T-S00 经 admin 接口补全 r2stu 资料） |
| 8101 端口被旧 jar 占用、旧产物不含新代码 | 中 | 启动前查端口与 java 进程；用新 package 产物；日志输出到 `target/r3-app.log`（或 build 记录的路径），不盲目杀进程 |
| PowerShell/curl JSON 引号与中文乱码 | 低 | 统一 `--data-binary "@target/r3-*.json"`（UTF-8 无 BOM）；以响应体/数据库中文为准，控制台代码页乱码不作为缺陷 |

---

## 9. 对后续阶段的交接备忘（R4 输入，不在本轮实施）

1. **报名状态 3/4 归 R4**：R3 只在重复校验/复用分支识别 `3 已签到`、`4 爽约`；签到成功需把报名行 `1→3`（plan-backend §2.2.6/§M5），继续使用带 `status=1` 条件的 UpdateWrapper；爽约 Job（`endTime+30min`，常量 `ABSENT_DELAY_MINUTES=30` 已在 ActivityConstant）把 `1→4`。
2. **C8 有效口径 `{0,1,3}`** 将被 R5 学分发放引用，但学分仅对 `status=3` 发放；R3 的 `ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES` 可直接复用，勿在 R5 另造集合。
3. **registered 批量填充已落地**，R4 若需在活动卡片展示"签到状态/签到码可用"等，在同一批量装配模式上扩展，避免 N+1。
4. **通知 `signUp` 通道已通**：R4 签到结果、R6 通知查询/已读接口直接读 notification 表；本轮通知 `bizType` 使用 `"activitySignUp"`、`bizId=报名行 id`，R6 做跳转/分组时按此约定解析。
5. **测试账号与数据**：`r2stu01(id=4)/r2stu02(id=5)` 保留且资料已补全（R3 T-S00），R4 可直接复用，口令 `r2stu12345`；`r3cc*` 并发用户与 `R3-*` 活动在 build 收尾时逻辑删除（物理行保留，唯一键含 deleteTime 的报名域不影响，user 域账号带时间戳）。
6. **接口基数**：R3 后业务接口 37 个；R4 新增 `/activityCheckIn/**` 5 个（plan-backend §5.2.5），根 plan 表头技术基线与 §7 看板在 R3 build 回写时更新。
7. **TD-08 在 R3 build 标记完成**；TD-13/A9 备份状态不变（除非用户在审批/执行前完成）；R3 新发现的技术债（如 afterCommit 辅助重复、导出上限硬编码）在 build §2.4 登记并建议归属阶段。
8. **R3 build 完成后硬性回写根 plan.md 5 处 + §9 变更记录（v2.2→v2.3）**：表头（阶段/接口数 37/测试数）、§2.1/§2.2（报名域代码结构与现状）、§2.3（G4 闭环）、§2.4（TD-08 关闭）、§3/§7（R3 看板与 G4 结论）、§9 追加 v2.3 行；未回写视为 R3 未完成。

---

## 10. Plan 自检（需求—数据—接口—权限—验收闭合）

- [x] 覆盖 M4 全部 6 个接口（§4），路径/方法/鉴权/出入参与 [plan-backend.md §5.2.4](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md#L474-L485) 逐行对齐；接口总数 31→37 已注明口径。
- [x] G4 三条量化出口（50/10/40、复用不增行、对账 0 差额）均有自动化测试或 SQL 证据设计（§1.2、§7.3、§7.4），对应 A1/A2/A3。
- [x] 每个用例可追溯到表与读写动作（§3 矩阵），每个写操作有实体/Mapper/常量落点（§5、§6）。
- [x] 权限矩阵闭合：匿名 40100 / 登录 / 本人（cancel，40310）/ 发起人或管理员（audit、名单、导出，40310）/ 管理员专属 R2 接口（40101）边界已区分。
- [x] 事实与设计分离：§2 全部来自 2026-12-17 本次文件/数据库/端口/Git 实测；§5/§6 为待批准设计，未把规划写成既有事实。
- [x] 硬约束 B1–B9 逐条对照：不改包名/表结构/依赖/配置；名额只走条件 UPDATE（B3）；逻辑删除/AUTO/BCrypt 沿用；手写校验不引 validation（B5）；G4 不过不进 R4（B9）。
- [x] 冲突与歧义（D-1 名额措辞、D-2 取消主体、D-3 身份强制、D-4 导出、D-5 VO 字段、D-6 通知事务、根 plan deleteTime 措辞校正）显性化并给出默认方案与偏离路径，不私下改契约。
- [x] R2 build §9 全部交接项均有承接：sendBatch 补证（T-S18c）、并发 G4（§7.3）、非零统计（T-S18a）、待审报名阻断删除（T-S18b）、registered 批量（D-9/T-S17）、通知 signUp 复用（D-6）。
- [x] 风险表覆盖 RK-01/02/05/08 与测试数据、端口、导出、范围蔓延；测试数据前缀隔离与清理/对账 SQL 齐备（§7.4 第 6 项）。
- [x] plan-backend §9.1 测试策略三类证据齐备：强制的 `ActivityMapperTest`（C1/C2/recount，§7.3）、核心 Service JUnit5（并发 + 状态机）、接口 curl 用例（§7.2）；agent §7.2 提交前自检 11 项已映射到 §7.5 检索与 G4 判据（事务覆盖多表写、名额唯一入口、对外分页 ≤20、行级权限覆盖审核/名单/导出、快照只写不回填、出参不含密码手机号、对账一致）。
- [x] 本轮**仅创建本 plan 文档**；未编写 task/build、未改代码、未回写根 plan.md、未提交 Git，符合 Plan Mode 批准前不实施的要求。

---

**请评审本 plan，重点确认 §0 的 D-0～D-9 十个决策点（尤其 D-0 备份/风险接受、D-1 名额先占裁决、D-2 取消仅本人）。批准后我将按同一前缀 `R3-sign-up-10-21-33` 编写 `-task.md`（可勾选任务拆解、执行顺序与回滚点），随后进入编码与 `-build.md` 验证回写；在您批准前不会改动任何代码。**
