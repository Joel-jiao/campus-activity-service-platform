# R2 分类与活动 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R2（M2 分类字典 + M3 活动与审核） |
| 主题前缀 | `R2-category-and-activity-08-52-31`（plan/task/build 三件套共用，不另取时间戳） |
| 时间 | 2026-12-17 |
| 依据 | [R2-category-and-activity-08-52-31-plan.md](./R2-category-and-activity-08-52-31-plan.md)（已评审，用户批准 D-0～D-5 默认口径） |
| 出口 | **G3**：建活动 0 → 审核 1 → Job 自动 1→2→3；越权 40310；分类引用删除 40321；固定四步全绿 + 残留检索 0 命中 |
| 编码基线 | Spring Boot 2.7.2 / Java 8 / MyBatis-Plus 3.5.2；`map-underscore-to-camel-case: false`（列名即驼峰）；全局 Jackson 已处理 `Date(yyyy-MM-dd HH:mm:ss,GMT+8)` 与 `Long→String` |

> 批准口径锁定：D-0 不执行任何 DDL/不跑 `create_table.sql`；D-1 不改分类唯一键，预查 + `DuplicateKeyException` 友好报错；D-2 活动起止时间必填且 `start<end`、报名窗口填则有序且 `signUpEndTime<=startTime`；D-3 编辑字段级冻结（2/3/5 态锁 7 个受限字段），驳回态 4 编辑后回 0；D-4 公开分页强制 `status=1`；D-5 不改三份 yml，cron 用注解占位默认值。

---

## 0. 实施顺序

```
T1 公共请求模型（IdRequest/AuditRequest）+ 6 DTO + 3 VO
      ↓
T2 NotificationService（最小通知写入，afterCommit 由调用方挂接）
      ↓
T3 分类域：Service/Impl + Controller（5 接口）+ 集成测试
      ↓
T4 ActivityMapper 新增 recountParticipants（接口 + XML，唯一新增 SQL）
      ↓
T5 活动域 Service/Impl：CRUD/三类分页/VO 装配/审核/取消/统计/recount/Job 支撑
      ↓
T6 ActivityController（11 接口）+ ActivityStatusJob
      ↓
T7 mvnw clean compile → mvnw test → mvnw -DskipTests package
      ↓
T8 启 Redis + 启 jar，执行 G3-1～G3-6 / T-C01～T-A12 取证，对账 SQL，清理临时文件
      ↓
T9 写 build.md（证据+偏差）并回写根 plan.md 5 处 + §7 看板
```

---

## 1. 任务清单（可勾选）

### T1 模型层（11 个新文件）

- [x] `common/IdRequest.java`：`Long id`（cancel/recount 提前使用，附录原映射 M4，build 注明）
- [x] `common/AuditRequest.java`：`Long id`、`Boolean approved`、`String remark`
- [x] `model/dto/category/CategoryAddRequest.java`：categoryName/categoryCode/sort/status
- [x] `model/dto/category/CategoryUpdateRequest.java`：id + 新增字段
- [x] `model/dto/category/CategoryQueryRequest.java`：extends PageRequest；categoryName/categoryCode/status
- [x] `model/dto/activity/ActivityAddRequest.java`：plan §5.3 共 12 个业务字段（**无** status/currentParticipants/version/audit*/organizer*）
- [x] `model/dto/activity/ActivityEditRequest.java`：`extends ActivityAddRequest` + `Long id`
- [x] `model/dto/activity/ActivityQueryRequest.java`：extends PageRequest；keyword/categoryId/status/organizerId/startTimeBegin/startTimeEnd
- [x] `model/vo/ActivityCategoryVO.java`：id/categoryName/categoryCode/sort/status/createTime
- [x] `model/vo/ActivityVO.java`：活动展示字段 + categoryName + remainingParticipants(null=不限) + registered
- [x] `model/vo/ActivityStatisticsVO.java`：activityId + effective/pending/approved/checkedIn/canceled/absent/rejected 七个计数

### T2 通知最小服务（2 个新文件）

- [x] `service/NotificationService.java`：`send(...)` 返回 Long；`sendBatch(Collection<Long>,...)` 返回 int（去重、过滤 null/空）
- [x] `service/impl/NotificationServiceImpl.java`：组装 Notification（isRead=0，**不 set updateTime**——该表无此列），`save/saveBatch`

### T3 分类域（3 个主文件 + 1 测试）

- [x] `service/ActivityCategoryService.java`：addCategory / updateCategory / deleteCategory / listCategoryVO / getQueryWrapper / validCategory(id)
- [x] `service/impl/ActivityCategoryServiceImpl.java`
  - 字段校验：name 非空 ≤64；code 非空 1–32 且 `^[A-Za-z0-9_-]+$`；sort 空→0、0–9999；status 空→1、仅 0/1
  - code 唯一：新增预查、修改 `ne(id)` 预查；捕获 `DuplicateKeyException` → 40000 友好提示（D-1）
  - 删除：`activityMapper.selectCount(eq categoryId)` >0 → **40321**；`@Transactional(rollbackFor=Exception.class)`；`removeById` 逻辑删除
  - `listCategoryVO`：仅 status=1，`ORDER BY sort ASC, id ASC`，BeanUtils 拷贝为 VO
  - `getQueryWrapper`：name 模糊、code 精确、status 精确；排序先 `SqlUtils.validSortField` 再命中白名单 `{sort,createTime,id}`，默认 sort↑,id↑
- [x] `controller/ActivityCategoryController.java`：`/activityCategory` 5 接口；分页/add/update/delete 加 `@AuthCheck(ADMIN_ROLE)`；所有分页 `pageSize≤20` 否则 40000
- [x] `src/test/java/com/yupi/springbootinit/service/ActivityCategoryServiceTest.java`：`@SpringBootTest`
  - 唯一 code（`r2ut<时间戳>`）新增成功 → 同 code 再新增断言 `BusinessException` code=40000 → finally `removeById` 逻辑清理
  - `deleteCategory(1L)`（种子被活动 1 引用）断言 code=40321，只读不改动种子

### T4 名额重算 SQL（改 2 个既有文件，R2 唯一 XML 新增语句）

- [x] `mapper/ActivityMapper.java` 新增 `int recountParticipants(@Param("activityId") Long activityId);`（不动 increase/decrease 签名）
- [x] `resources/mapper/ActivityMapper.xml` 新增 `<update id="recountParticipants">`：子查询 `status IN (0,1,3)` 且 `s.deleteTime IS NULL`，外层 `WHERE id=#{activityId} AND deleteTime IS NULL`，`updateTime=NOW()`
- [x] 只读复核：`increaseParticipants` 已含 `(maxParticipants = 0 OR currentParticipants < maxParticipants)`（R2 实测第 18 行），R3 备忘第 1 条**已满足**，build 记录，R2 不调用该 SQL

### T5 活动域服务（2 个新文件）

- [x] `service/ActivityService.java`：addActivity/editActivity/deleteActivity/getActivityVO/三个分页/auditActivity/cancelActivity/getStatistics/recountParticipants/listDueStartIds/listDueFinishIds/casTransfer
- [x] `service/impl/ActivityServiceImpl.java`（`extends ServiceImpl<ActivityMapper, Activity>`，`@Slf4j`，`@Resource` 注入）
  - 注入：ActivityCategoryService、ActivitySignUpMapper、NotificationService、UserService
  - **add**：`validateActivityRequest`（标题 ≤256、desc ≤5000、cover ≤512、location ≤256、credit BigDecimal compareTo [0,99.99]、max≥0、needAudit∈{0,1}、D-2 时间规则）；分类 `validCategory` 且创建时必须 status=1；organizer 取登录人 id/`userName`（空兜底 userAccount）；current=0、version=0；`isAdmin→status=1` 否则 0；DTO 不含任何只读字段
  - **edit**：加载→404；**先归属/管理员鉴权 40310**；再 D-3 状态闸门（{2,3,5} 对 startTime/endTime/signUpStart/signUpEnd/max/categoryId/credit 逐字段 null 安全比较，变更→40311）；业务校验；新 max>0 时不得小于库 current；分类变更才校验新分类启用；白名单 `UpdateWrapper` + `eq(id).eq(version,旧).isNull(deleteTime)` + `version=version+1` + `updateTime=NOW()`；0 行→50002；原 status=4 同语句 `set status=0`
  - **delete**：加载→404；owner/admin→40310；存在 `activity_sign_up.status=0`（MP 自动带 deleteTime）→40311；`removeById`；`@Transactional`
  - **get/vo**：不存在/已删→404；status∈{0,4,5} 对非 owner 非 admin 一律 404（不泄露存在性）；装配 categoryName/remaining（max=0→null）/registered（详情实时 count `status IN (0,1,3)` 且 userId=当前人；匿名 false）；非特权视角抹掉 auditUserId/auditRemark
  - **分页**：公开强制 `eq("status",1)` 忽略入参 status；我的强制 `organizerId=本人`（忽略入参 organizerId）且不强制 status；管理端不强制；keyword 模糊 activityTitle、categoryId、时间范围 ge/le startTime；排序白名单 `{createTime,startTime,endTime,signUpStartTime,currentParticipants,maxParticipants,credit}`，默认 createTime DESC；批量 VO 用 `listByIds` 分类 + Map 映射，**禁止 N+1**；列表 registered 固定 false 占位；pageSize 统一 ≤20
  - **audit**（`@Transactional`）：加载→404；仅 status=0 否则 40311；驳回 remark 必填且 ≤500，通过 remark ≤500；CAS `WHERE id AND status=0` set status(1/4)/auditUserId/`auditTime=NOW()`/auditRemark/`updateTime=NOW()`；0 行→40311；`executeAfterCommit` 发 `audit` 通知给 organizer（try-catch + log）
  - **cancel**（`@Transactional`）：加载→404；owner/admin→40310；仅 status=1 否则 40311；CAS 1→5 + `updateTime=NOW()`；事务内查有效报名人（`status IN (0,1,3)`）去重，afterCommit `sendBatch`（notifyType=`activity`）；admin 代取消另发 organizer 一条
  - **statistics**：加载→404；owner/admin→40310；一次 `selectList(select status)` 内存分组，组装 7 项计数（空表全 0）
  - **recount**：存在→404；调 `baseMapper.recountParticipants(id)` 后重新 getById 返回最新 currentParticipants
  - **Job 支撑**：`listDueStartIds(limit)`：status=1 + startTime 非空 + `startTime<=NOW()`，ORDER BY startTime ASC，LIMIT 上限 200；`listDueFinishIds`：status=2 + endTime 同理；`casTransfer(id,from,to)` 条件更新返回 boolean，0 行属正常不抛

### T6 Controller 与定时任务（2 个新文件）

- [x] `controller/ActivityController.java`：`/activity` 11 接口严格按 plan §4.2 方法/路径/鉴权；Controller 只收参→getLoginUser(PermitNull)→调 Service→ResultUtils
  - admin 接口（`/admin/list/page`、`/audit`、`/recount`）加 `@AuthCheck(ADMIN_ROLE)`
  - `/get/vo` 与 `/list/page/vo` 用 `getLoginUserPermitNull`（公开可选登录）
  - `/add`、`/edit`、`/delete`、`/my/list/page/vo`、`/cancel`、`/statistics` 用 `getLoginUser`
- [x] `job/ActivityStatusJob.java`：`@Component @Slf4j`；`@Scheduled(cron="${casp.activity.status-job-cron:0 * * * * *}")`（注意：Spring `@Scheduled` 为 6 段，周位用 `*` 而非 Quartz 的 `?`，默认每分钟第 0 秒；此为相对 plan 文稿 `0 * * * * ?` 的实现层修正，语义不变）；两段扫描各 LIMIT 200，逐 id try-catch、单条失败 `log.warn` 继续；**Job 方法不加 `@Transactional`**

### T7 固定四步构建（G3-6）

- [x] `$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`（PowerShell）
- [x] `.\mvnw.cmd -q clean compile` → exit 0、0 error
- [x] 确认 MySQL 在线（`MYSQL_PWD=password "/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe" -uroot -h127.0.0.1 -P3306 casp_db -e "SELECT 1"`）
- [x] `.\mvnw.cmd test` → 既有 6 项不回归 + 新增分类测试通过（1 skipped 仍为 CosManagerTest）
- [x] `.\mvnw.cmd -q -DskipTests package` → 产出 `target/springboot-init-0.0.1-SNAPSHOT.jar`

### T8 运行期 G3 取证（证据写入 build）

- [x] 启 Redis：后台 `& "C:\Users\joel\redis\bin\redis-server.exe" --port 6379`；`redis-cli ping`→PONG
- [x] 查 8101 端口/残留 java 进程，避免旧 jar；用新 jar 启动，日志重定向 `target/r2-app.log`，等待约 20s；无 BeanCreation/Unknown column/BindingException；knife4j paths 由 15→31
- [x] T-C01～T-C05：分类公开列表 5 条；r2cat01 新增+重复 40000；删分类 1 →40321；无引用分类增删；学生/匿名越权 40101/40100
- [x] T-A01：注册/登录 r2stu01（必要时 r2stu02），建 R2-G3 活动（start≈当前+75s，end≈+150s）→id；SQL 核 status=0/organizer/current=0（G3-1）
- [x] T-A02：r2stu02 对该活动 edit/delete/cancel/statistics 全 40310（G3-4，鉴权先于状态）
- [x] T-A03/T-A04：admin 驳回缺 remark→40000；带 remark 驳回→status=4 审核三字段落库；学生编辑→回 0（D-3）
- [x] T-A05：admin 审核通过→status=1；notification 出现 audit 记录（G3-2）
- [x] T-A06：轮询观察 Job 1→2（start 到点）、2→3（end 到点），重复轮次无异常（G3-3）
- [x] T-A07/T-A08：recount→0 且 current=0；statistics 七字段全 0；非 owner 40310
- [x] T-A09：公开分页仅 status=1；我的分页可见本人全状态；admin 分页全量
- [x] T-A10：status=2/3 改 startTime/max→40311；仅改 description→0
- [x] T-A11：start≥end、max=-1、credit=100、停用/不存在分类 → 均 40000 中文提示
- [x] T-A12：cancel status=1→5 + 通知；非 owner 40310；重复取消 40311
- [x] §7.3 对账 SQL：名额差异 Empty set；分类引用/deleteTime；通知记录
- [x] §7.4 残留检索 7 项全过；`git status --short` 与文件清单一致
- [x] 清理 `target/r2-*.json`、cookie、日志等临时文件（用删除工具，不入库）；测试活动/分类经接口逻辑清理，不物理删种子 id=1/2 与 5 分类

### T9 文档回写（本轮收尾强制动作）

- [x] 写 `doc/2026-12-17/R2-category-and-activity-08-52-31-build.md`：命令摘要、响应/SQL 证据、T 用例结果表、偏差记录（含 cron 修正、increase SQL 已兼容 0 名额、IdRequest 提前）
- [x] 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) 5 处：表头（版本/阶段/基线）、§2.1–2.2、§2.3、§2.4 技术债（TD-08 仍归 R3、TD-09 定时流转关闭、D-5 维持则 TD-12 注明推迟 R9）、§3 路线图 + §7 看板 R2 行；§9 变更记录
- [x] 不执行 git commit（用户未明确要求）

---

## 2. 回滚点

| 粒度 | 手段 |
| --- | --- |
| 新增文件 | 直接删除 20 个主代码新文件 + 1 测试（清单见 plan §6.1 与本任务 T1–T6） |
| 修改文件 | `ActivityMapper.java`、`ActivityMapper.xml` 仅新增方法/语句，删除新增段即可；根 `plan.md` 回写段按 git 差异还原（当前未提交，可用编辑工具手工还原） |
| 数据库 | R2 仅经接口产生 DML；测试数据用接口逻辑删除；不执行任何 DDL/物理 DELETE；种子 id=1/2 状态若被 Job 推进属正确行为，无需回滚 |
| 进程 | StopCommand 停后台 jar/Redis；或按 8101/6379 端口定位进程，不盲目 kill 无关进程 |

---

## 3. 禁止事项（与 plan §1.3、agent.md 一致）

1. 不改包名/分层（B1）、不改任何表结构与 Entity（B2）、不改 `ErrorCode`（码已齐）。
2. 名额扣减主链路不在 R2 实现/调用；唯一允许的新增 UPDATE 是管理端 `recountParticipants` 对账 SQL（B3 例外已在 plan 说明）。
3. 不引 validation 注解（B5，用 ThrowUtils + 手写校验）；不新增任何依赖（B7）。
4. 不实现 `/activitySignUp/**`、通知查询/已读、签到、学分、评价等 R3+ 接口（防范围蔓延）。
5. 不改 `application*.yml`、`MainApplication`、`CorsConfig`、`UserController/UserService`、pom（D-5）。
6. 不执行 `sql/create_table.sql`（含 DROP TABLE）；不做凭据落盘/绕过备份策略的尝试（D-0/TD-13）。
7. 不主动 git commit；`target/r2-*` 临时文件不入库。
