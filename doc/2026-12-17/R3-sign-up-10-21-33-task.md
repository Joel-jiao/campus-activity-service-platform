# R3 报名与并发名额 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R3（M4 活动报名 + G4 并发名额门禁 + R2 交接补证） |
| 主题前缀 | `R3-sign-up-10-21-33`（plan/task/build 三件套共用，不另取时间戳） |
| 时间 | 2026-12-17 |
| 依据 | [R3-sign-up-10-21-33-plan.md](./R3-sign-up-10-21-33-plan.md)（已评审，用户批准 D-0～D-9 默认口径） |
| 出口 | **G4（B9 不过不进 R4）**：50 线程抢 10 名额恰成功 10 / 40 个 40313；取消重报复用同一行 id；全库 `currentParticipants` 与 `SUM(status IN (0,1,3))` 差额 0；固定四步全绿 + 残留检索通过 |
| 编码基线 | Spring Boot 2.7.2 / Java 8 / MyBatis-Plus 3.5.2；`map-underscore-to-camel-case: false`（列名即驼峰）；乐观锁拦截器已启用（activity.version，自定义名额 SQL 自增 version）；全局 Jackson 处理 Date 与 Long→String；EasyExcel 3.1.1 |

> 批准口径锁定：D-0 零 DDL/不跑 create_table.sql/无物理 DELETE，测试数据前缀隔离 + 逻辑删除；D-1 **报名即占名额**（0 待审也占，通过不调名额，驳回/取消 decrease 回补）；D-2 `/cancel` 严格仅本人，不新增组织者取消端点；D-3 `/my` 强制本人、`/list` 与 `/export` 的 activityId 必填 + 发起人/管理员行级校验；D-4 校验全过后再写导出流，上限 10000；D-5 SignUpVO 15 业务字段 + statusText + 5 活动冗余字段，Excel 固定 10 列；D-6 afterCommit 通知三触发点；D-7 三测试类（含 plan-backend §9.1 强制 `ActivityMapperTest`）；D-8 两个分页 pageSize≤20；D-9 registered 每页一条 IN 批量填充。

---

## 0. 实施顺序

```
T1 模型层：2 DTO（新建 signup 子包）+ 2 VO
      ↓
T2 常量与 R2 改动面：ActivityConstant 追加 3 常量 + 策略注释；ActivityServiceImpl registered 批量 + 常量收口
      ↓
T3 报名域：ActivitySignUpService 接口 + Impl（固定写入顺序/状态机/复用/名额/通知/查询装配/导出数据）
      ↓
T4 ActivitySignUpController（6 个 POST，export 流式 xlsx）
      ↓
T5 测试三件套：ConcurrencyTest（50/10 + 复用）、ServiceTest（状态机/门禁/分页）、ActivityMapperTest（C1/C2/recount）
      ↓
T6 mvnw clean compile → mvnw test（基线 8 项 + 新增约 7 方法 ≈ 15 项 / 1 skipped）→ package
      ↓
T7 启 Redis + 启 jar，T-S00～T-S19 curl 取证，§7.4 六组对账 SQL，§7.5 十项残留检索
      ↓
T8 写 build.md（证据 + DV 偏差），回写根 plan.md v2.2→v2.3 五处 + §9 变更记录
```

---

## 1. 任务清单（可勾选）

### T1 模型层（4 个新文件）

- [x] `model/dto/signup/SignUpAddRequest.java`：`Long activityId`、`String remark`（≤500）；**无** userId/status/快照/名额字段
- [x] `model/dto/signup/SignUpQueryRequest.java`：`extends PageRequest`；`Long activityId`、`Integer status`、`String keyword`（学号/姓名 OR 模糊）；**不设 userId**
- [x] `model/vo/SignUpVO.java`：实体 15 个业务字段（不含 deleteTime）+ `statusText` + `activityTitle/activityStatus/activityStartTime/activityEndTime/activityLocation`；`serialVersionUID=1L`
- [x] `model/vo/SignUpExcelVO.java`：`@ExcelProperty(index=0..9)` 十列（学号/姓名/学院/班级/活动标题/报名时间/状态中文/留言/审核意见/审核时间），两个日期字段加 `@DateTimeFormat("yyyy-MM-dd HH:mm:ss")`，类/列 `@ColumnWidth`

### T2 常量与 R2 类小改（2 个修改文件）

- [x] `constant/ActivityConstant.java`：追加名额策略块注释（D-1 裁决 + "通过时才占名额"为废弃措辞）；`List<Integer> EFFECTIVE_SIGN_UP_STATUSES = Arrays.asList(0,1,3)`、`int SIGN_UP_REMARK_MAX_LENGTH=500`、`int SIGN_UP_EXPORT_MAX_ROWS=10000`
- [x] `service/impl/ActivityServiceImpl.java`：
  - 删除私有 `EFFECTIVE_SIGNUP_STATUSES`（原 L115-118），detail（原 L303）与 cancel（原 L503）两处引用改为 `ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES`，新增 import
  - `buildActivityVOList`（原 L388-422）：收集本页 activityId 集合；viewerId 非空时**一条** `activitySignUpMapper.selectList(select activityId, eq userId, in activityId, in status 有效集)` 得已报名集合；`vo.setRegistered(set.contains(id))` 替换原 `false` 占位；匿名 viewer 跳过查询全 false
  - 不改动审核/取消/Job/统计等已验收逻辑；改完编译 + 全量测试防回归

### T3 报名域服务（2 个新文件）

- [x] `service/ActivitySignUpService.java`（`extends IService<ActivitySignUp>`）：
  `Long addSignUp(SignUpAddRequest, User)`、`Boolean cancelSignUp(Long, User)`、`Boolean auditSignUp(AuditRequest, User)`、`Page<SignUpVO> listMySignUpVOPage(SignUpQueryRequest, User)`、`Page<SignUpVO> listActivitySignUpVOPage(SignUpQueryRequest, User)`、`List<SignUpExcelVO> listExportRows(SignUpQueryRequest, User)`
- [x] `service/impl/ActivitySignUpServiceImpl.java`（`extends ServiceImpl<ActivitySignUpMapper, ActivitySignUp>`，`@Slf4j`；注入 `ActivityMapper`、`NotificationService`、`UserService`）
  - **addSignUp**（`@Transactional(rollbackFor=Exception.class)`）：登录 → activityId/remark 校验 → 查活动（40400）→ status=1（40311）→ 报名窗（40312，NULL 端不限）→ 查本人报名行（不带 status，`LIMIT 1`）：命中 `{0,1,3}` → 40314；命中 `{2,4,5}` → 条件 UpdateWrapper（`eq id + in status(2,4,5)`，SET 新状态/signUpTime/四快照/remark/审核三字段置 NULL/updateTime），0 行→40314；不存在 → INSERT（四快照取 User、signUpTime=now、status 按 needAudit 0/1），`catch DuplicateKeyException` 转 BusinessException(40314) → `activityMapper.increaseParticipants` 返回 0 → 40313（整体回滚）→ registerAfterCommit 通知本人（文案区分待审/成功）→ 返回报名 id（复用为旧 id）
  - **cancelSignUp**（`@Transactional`）：id/登录 → 报名行 40400 → `userId.equals` 行级本人（40310，Long 用 equals）→ 仅 `{0,1}` 可取消（40315）→ CAS `eq id + in status(0,1)` SET status=2/updateTime，0 行→40315 → `decreaseParticipants` 返回 0→50001 回滚 → afterCommit 通知活动发起人（即本人也落一条，D-6）
  - **auditSignUp**（`@Transactional`）：复用 `AuditRequest`；id/approved 非空、驳回 remark 必填且 ≤500（40000）→ 报名行 40400 → 活动 40400 → `isAdmin(user)||organizerId.equals`（40310，**不用** @AuthCheck admin）→ 仅 status=0（40315）→ CAS `eq id+eq status=0`：通过 SET status=1；驳回 SET status=5+auditRemark；均写 auditUserId/`auditTime=NOW()`/updateTime；0 行→40315；**仅驳回** decrease，0→50001 回滚；afterCommit 通知报名学生（驳回带原因）
  - **分页**：`validateSignUpPage`（current≥1、1≤pageSize≤20）；status 非空须命中 `SignUpStatusEnum` 否则 40000；`buildSignUpQueryWrapper`：activityId/status 精确、keyword 分组 `(studentNo like OR userName like)`、排序过 `SqlUtils.validSortField` + 白名单 `{signUpTime,createTime,status,id}` 否则 `signUpTime DESC`，sortOrder 沿用 `isAscOrder` 口径
  - **/my**：强制 `eq("userId", loginUser.getId())`（DTO 无 userId，不读请求体）
  - **/list**：activityId 必填（40000）→ 活动存在 + owner/admin 行级校验；不强制 status
  - **listExportRows**：同 /list 权限与筛选；先 `count`，>10000 → 40000；再 `qw.last("LIMIT 10000")` 取数；装配为 SignUpExcelVO（空结果返回空 List，导出仅表头）
  - **buildSignUpVOList**：活动 id 集合一次 `activityMapper.selectBatchIds` 建 Map，禁止 N+1；BeanUtils 拷贝 15 字段；statusText 取枚举中文；活动五冗余字段从 Map 填（activityStartTime←activity.startTime、activityEndTime←activity.endTime）
  - 复制 R2 同语义私有 `registerAfterCommit(Runnable)`（约 20 行，不重构 R2 类，偏差登记 R9 收敛）

### T4 Controller（1 个新文件）

- [x] `controller/ActivitySignUpController.java`：`@RestController @RequestMapping("/activitySignUp") @Slf4j`，`@Resource` 注入 Service/UserService；中文 Javadoc，**不加 @Api 注解**（对齐 ActivityController 实际风格）
  - `POST /add` → `getLoginUser` → `BaseResponse<Long>`
  - `POST /cancel` → 手工校验 IdRequest.id 正整数（40000）→ getLoginUser → `BaseResponse<Boolean>`
  - `POST /audit` → getLoginUser → Service 校验 AuditRequest → `BaseResponse<Boolean>`
  - `POST /my/list/page/vo` → getLoginUser → `BaseResponse<Page<SignUpVO>>`
  - `POST /list/page/vo` → getLoginUser → `BaseResponse<Page<SignUpVO>>`
  - `POST /export` → getLoginUser（校验失败在写流前抛 JSON）→ `listExportRows` → 设置 `Content-Type`（xlsx）、`Content-Disposition: attachment; filename*=UTF-8''<URLEncoder 文件名，+→%20>` → `EasyExcel.write(out, SignUpExcelVO.class).sheet("报名名单").doWrite(rows)`；方法可 `throws IOException`

### T5 测试三件套（3 个新文件，全部 @SpringBootTest + finally 逻辑清理）

- [x] `src/test/java/com/yupi/springbootinit/service/ActivitySignUpConcurrencyTest.java`
  - `fiftyThreadsCompeteForTenSlots`：admin(id=1) 经 `ActivityService.addActivity` 建 max=10/needAudit=0/宽报名窗活动；`userService.userRegister` 造 50 个 `r3cc<ts>000..049`（口令 `r3cc12345`）并加载 User；`CountDownLatch(1,50)` + 固定 50 线程池 + `await(120s)`；断言成功恰 10、BusinessException code=40313 恰 40、无其他异常；重读 activity.current=10；有效报名=10、未删行=10、distinct userId=10；finally 报名→活动→用户逻辑删除
  - `cancelAndReuseSameRow`：独立活动 + 1 用户；报名得 id → status=1/current=1；取消 →2/current=0；再报返回 id 与首次相同、未删行恒 1、status=1/current=1；finally 清理
- [x] `src/test/java/com/yupi/springbootinit/service/ActivitySignUpServiceTest.java`（约 3 方法）
  - `auditAndCancelQuotaFlow`：needAudit=1 活动；A 报→0/current=1；admin 通过→1/current 不变/auditUserId=1；A 重复报→40314；B 报→0/current=2；B 越权取消 A 的报名→40310；admin 驳回 B 缺 remark→40000，带 remark→5/current=1；B 重报复用同 id→0/current=2；B 取消→2/current=1；A 取消→2/current=0；再取消 A→40315
  - `signUpGuardsAndReuse`：过期窗→40312、未来窗→40312；学生自建待审活动→40311；种子 id=1（status=3）→40311（只读不改动）；max=1 活动第二人→40313；取消后重报同 id
  - `myAndActivityPageAndVO`：报名后 /my 等价查询命中且 statusText/活动冗余字段正确；pageSize=21→40000；/list 命中、非 owner 学生→40310、admin 通过；补全学生 studentNo/userName 后 keyword 命中、无关 keyword=0；finally 清理
- [x] `src/test/java/com/yupi/springbootinit/mapper/ActivityMapperTest.java`（plan-backend §9.1 强制，约 2 方法）
  - `increaseCapAndUnlimited`：max=1 活动 increase 首次 1/current=1、二次 0/current 仍 1（C1）；max=0 活动连续 increase 两次均 1（0=不限回归），decrease 复位
  - `decreaseNonNegativeAndRecount`：current=0 时 decrease 返回 0 且不为负（C2）；increase→decrease 归零；插 status=0/1/2/3/5 五条报名（5 个不同 userId），`recountParticipants` 后 current=3（仅 0/1/3）；finally 逻辑清理

### T6 固定四步构建（G4-6）

- [x] PowerShell `$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`
- [x] `.\mvnw.cmd -q clean compile` → exit 0、0 error、无新增未使用 import
- [x] MySQL 在线只读确认（`MYSQL_PWD=password "/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe" -uroot -h127.0.0.1 -P3306 casp_db -e "SELECT 1"`）
- [x] `.\mvnw.cmd test` → 基线 8 @Test/1 skipped 不回归 + 新增约 7 方法全绿（以 surefire 实测数为准，build 记录）
- [x] `.\mvnw.cmd -q -DskipTests package` → `target/springboot-init-0.0.1-SNAPSHOT.jar`

### T7 运行期取证（证据写入 build）

- [x] Redis 6379 LISTENING（必要时 `C:\Users\joel\redis\bin\redis-server.exe --port 6379` 后台启动）；8101 空闲、无旧 jar；新 jar 启动日志重定向 `target/r3-app.log`，等约 20s，无 BeanCreation/Binding/Invalid bound statement；`/v2/api-docs` paths 31→37 且含 `/activitySignUp/**` 6 键
- [x] T-S00：admin/r2stu01/r2stu02 登录取 token；r2stu01/02 调 `POST /user/update/my` 补全四快照（失败用 admin `/user/update`）；注册 `r3stu<ts>` 备用
- [x] T-S01：r2stu01 建 A(max=2,needAudit=0)、B(max=10,needAudit=1)、C(过期窗)、E(删除阻断)、F(取消通知)；admin 审核全通过
- [x] T-S02～T-S08：报名快照、40314、取消 status=2/deleteTime NULL、重报同 SA1、满员 40313、取消后名额与通知、越权取消 40310/重复取消 40315
- [x] T-S09：过期窗 40312、待审活动 40311、种子 id=1 40311
- [x] T-S10～T-S13：审核通过名额不变/通知、驳回缺 remark 40000 + 驳回回补、重报复用 SB2、非法审核 40315/40400/越权 40310
- [x] T-S14～T-S17：我的强制本人/分页 20 上限/匿名 40100；名单筛选/必填/越权；导出 xlsx（PK 魔数、10 列、越权返回 JSON 40310）；registered 批量正确性与每页一条 IN
- [x] T-S18a/b/c：statistics 非零计数与 40310；待审报名阻断删除 E→40311，释放后删除成功；F 取消 sendBatch 两报名人通知
- [x] T-S19：R3 活动/报名/用户逻辑清理；执行 plan §7.4 六组对账 SQL（名额一致性 Empty set、重复行 Empty set、G4 专项、复用行、通知、残留为 0）
- [x] §7.5 十项残留/合规检索全过；`git status --short` 与 §6 文件清单一致；清理 `target/r3-*.json`、xlsx、临时 cookie（用删除工具，不入库；r3-app.log 保留至 build 摘证后删除）

### T8 文档回写（收尾强制动作）

- [x] 写 `doc/2026-12-17/R3-sign-up-10-21-33-build.md`：命令摘要、surefire 计数、T-S 用例结果表、对账 SQL 结果、导出验证、通知证据、DV-xx 偏差（若有）、R4 交接更新
- [x] 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)（v2.2→v2.3）：表头（阶段/接口 37/测试数）、§2.1-2.2 报名域结构与现状、§2.3 G4 闭环、§2.4 TD-08 关闭、§3 路线图 + §7 看板 R3 行/G4 结论、§9 追加 v2.3 变更记录
- [x] 不执行 git commit（用户未明确要求）

---

## 2. 回滚点

| 粒度 | 手段 |
| --- | --- |
| 新增文件 | 删除 7 个主代码新文件（4 模型 + Service/Impl + Controller）与 3 个测试类；空目录 `model/dto/signup/`、测试 `mapper/` 一并删除 |
| 修改文件 | `ActivityConstant.java` 删除新增常量/注释块；`ActivityServiceImpl.java` 还原 registered 占位与私有状态集合（当前均未提交，可用 Edit 精确还原文段）；根 plan.md 按 git 差异/手工还原 |
| 数据库 | R3 零 DDL，仅经接口/Service/测试产生 DML；全部测试数据逻辑删除（deleteTime=now），无物理 DELETE；不动 id=1/2 活动与 id=1/2/4/5 用户的核心字段（T-S00 仅补全 id=4/5 资料，属计划内更新） |
| 进程 | StopCommand 停后台 jar/Redis；或按 8101/6379 端口定位 PID，不盲目 kill 无关进程 |

---

## 3. 禁止事项（与 plan §1.3、agent.md 一致）

1. 不改包名/分层（B1）、不改任何表结构与 Entity（B2）、不新增错误码（40310-40315/50002 已齐）。
2. 名额只允许调 `ActivityMapper.increaseParticipants/decreaseParticipants` 两条条件 UPDATE；严禁查-改-写 `updateById` 覆盖 currentParticipants/version（B3/RK-02）。
3. 不引 validation 注解（B5，ThrowUtils 手写校验）；不新增依赖（B7，EasyExcel 已在 pom）；不改 pom/yml/启动类。
4. 不实现签到/爽约流转（R4）、学分（R5）、通知查询（R6）、组织者代取消、跨活动报名总表、报名表单自定义字段（D-2/D-3 负面清单）。
5. 不执行 `sql/create_table.sql`（含 9 条 DROP）；不做物理 DELETE/TRUNCATE；测试清理只用 MP 逻辑删除（D-0/RK-01）。
6. `@Transactional` 只加在 public 代理方法；并发测试必须经注入 Bean 调用，禁止同类自调用（agent 陷阱 13）；不得 catch 异常后继续写库或吞掉并发断言。
7. 不主动 git commit；`target/r3-*` 临时文件与导出 xlsx 不入库；不回写根 plan.md 之外的历史归档目录 `doc/2026_12_16/`。
