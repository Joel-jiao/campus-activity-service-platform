# R2 分类与活动 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R2**（总纲 `plan.md` §4 R2；权威细则 `doc/2026_12_16/plan-backend.md` M2 + M3；执行手册 `agent.md`） |
| 主题前缀 | `R2-category-and-activity-08-52-31`（本轮三件套共用此前缀，后续 task/build 不再更换时间戳） |
| 落盘目录 | `doc/2026-12-17/`（日期目录用连字符；`doc/2026_12_16/` 为历史归档，不再新增） |
| 编写时间 | 2026-12-17 08-52-31（PowerShell `Get-Date`） |
| 入口条件 | R1 已达成 G2（双通道鉴权 + Redis token/session_key）；R2 为 R3 报名的强制前置（B9、依赖链 R2→R3） |
| 出口门禁 | **G3**：学生建活动为 `0` 待审 → admin 审核通过为 `1` → 到点定时流转 `1→2→3`；非发起人编辑/删除返回 `40310`；分类被引用删除返回 `40321` |
| 本轮交付 | **仅本 plan 文档**。按项目规程 plan→task→build 顺序，plan 经评审批准后才编写同前缀 task 并进入编码；本轮不改任何代码、不回写根 `plan.md`（回写是 build 完成后的强制动作） |
| 上游裁决 | 会话最初要求"进入 R3 写 R3 plan"，实测 R2 未实施，经用户决策（2026-12-17）**先补 R2 plan**；R3 plan 待 R2 过 G3 后另行编写 |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权；如有异议请在审批时直接指出）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | A9 全量备份（TD-13） | 备份命令此前两次被凭据安全策略拦截，用户已决定暂缓；R2 默认**不执行任何 DDL**（B2），仅经接口产生 DML | 维持暂缓，R2 不跑 `create_table.sql`（含 `DROP TABLE`，RK-01）；若 D-1 选择增量 DDL，则必须先由用户手动完成备份或明确书面接受无备份风险 |
| **D-1** | 分类编码能否在逻辑删除后复用 | 实测 `activity_category.uk_categoryCode` 为**单列唯一键 `(categoryCode)`，不含 `deleteTime`**（`SHOW INDEX` 已证实）；分类删除后同 code 物理行仍在，重新新增会触发 `DuplicateKeyException`。这与 A12"逻辑删除后同名重建不冲突（deleteTime 参与唯一键）"的字面预期不一致——A12 的复合唯一键设计实际对应报名域 `(activityId,userId,deleteTime)` | **遵守 B2 不改表**：分类编码全局（含已删除行）不可复用；Service 预查有效行重复（40000），并捕获 `DuplicateKeyException` 转友好业务错误（非 50000）。若产品要求"删除后编码可复用"，需用户批准独立增量 DDL：`DROP INDEX uk_categoryCode + ADD UNIQUE (categoryCode, deleteTime)`，且前置 A9 备份；该 DDL 不纳入本轮默认范围 |
| **D-2** | 活动起止时间是否必填 | DDL 中 `startTime/endTime/signUpStartTime/signUpEndTime` 均可空；但状态流转 Job 的 `1→2` 依赖 `startTime<=NOW()`、`2→3` 依赖 `endTime<=NOW()`，NULL 不满足比较会导致活动滞留；G3"到点自动流转"也需要确定时间 | `startTime`、`endTime` 创建/编辑时**必填**且 `startTime < endTime`；报名时间窗可空，若填写则必须 `signUpStartTime < signUpEndTime`，且当 `signUpEndTime` 与 `startTime` 均存在时要求 `signUpEndTime <= startTime`。如认为报名窗口不应被强制对齐活动开始，审批时指出，可放宽为仅校验窗口自身顺序 |
| **D-3** | 编辑状态闸门与驳回重提 | 接口契约原文：`/activity/edit` 在"`2/3/5` 状态禁止改时间与名额"（仅锁定受限字段，未禁止改描述等）；契约未定义驳回态 `4` 编辑后的走向 | **忠于契约的字段级冻结**：先做归属校验（保证 A4 任何状态下非 owner 均得 `40310`），再做状态校验；当状态 ∈ {2,3,5} 且请求变更了受限字段集合 `{startTime,endTime,signUpStartTime,signUpEndTime,maxParticipants,categoryId,credit}` 任一项时返回 `40311`，其余非履约字段（标题/描述/封面/地点）仍可保存。状态 `4`（驳回）编辑保存后 **`4→0` 重新进入待审**，历史审核三字段保留至下次审核覆写（保留留痕，不物理清空）；状态 `0` 保持 `0`；状态 `1` 保持 `1`（编辑不触发重审）。若希望更简单的"`2/3/5` 一律整单禁编"，审批时可改为全冻结口径 |
| **D-4** | 公开列表状态口径 | 总纲 §4 与 `agent.md` §5.11 均硬性要求公开列表"强制 `status=1`"；但状态机存在 `2 进行中 / 3 已结束`，严格执行后活动到点即从公开分页消失（仍可经"我的活动/管理端/详情直链"访问）。这与常见"进行中仍在列表"的直觉不同 | **默认严格按总纲/契约实现**：`/activity/list/page/vo` 服务端强制 `status=1`，忽略请求体中的 status。若要改为 `status IN (1,2,3)` 或 `(1,2)`，需用户批准偏离，并在 build 时同步回写 `plan.md` §4 与 `plan-backend.md` §5.2.3/`agent.md` 相关表述（冲突裁决：总纲边界 > 专项细节） |
| **D-5** | TD-12 配置收敛时机 | 根 `plan.md` §2.4 原标记 TD-12（test/prod 重复数据源配置收敛）归属 R2；实测无 `application-dev.yml`，dev 即主 `application.yml`（含本地库/Redis），test/prod 为独立覆盖文件 | 建议 **R2 功能包不动三份 yml**（避免在大阶段引入启动回归），TD-12 与 TD-11（prod 明文凭据）合并到 R9 随环境变量化一起做；若要求 R2 内完成，则作为 G3 通过后的独立收尾工作包，单独跑三 profile 登录回归 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标（M2 + M3）

1. **分类字典（M2，5 个 HTTP 接口）**：公开启用列表、管理端分页/新增/修改/删除；`categoryCode` 唯一、`sort` 升序；被未删除活动引用时删除返回 `40321 CATEGORY_IN_USE_ERROR`。
2. **活动域（M3，11 个 HTTP 接口）**：活动 CRUD、三类列表分流（公开/我的/管理端）、管理员审核（`0→1/4`）、取消（`1→5`）、活动统计、名额重算兜底。
3. **状态机落地**：审核状态机（含驳回理由必填、审核三字段留痕）与定时时间状态机（`1→2`、`2→3`，条件更新、天然幂等）。
4. **通知最小服务**：落 `NotificationService`（单条/批量写入，`afterCommit` + try-catch），仅接入"审核结果、活动取消"两个 R2 触发点；**不做**通知查询/已读/未读数等 M7/R6 接口。
5. **为 R3 铺路但不抢跑**：保持 `ActivityMapper.increase/decreaseParticipants` 现状不在 R2 调用（TD-08 归 R3 关闭）；不实现任何 `/activitySignUp/**` 接口。

### 1.2 G3 出口判据（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G3-1 | 学生（非管理员）调 `/activity/add` 创建活动，落库 `status=0`、`organizerId=登录人`、`organizerName=用户姓名快照`、`currentParticipants=0` | 接口响应 id + `SELECT` 行 |
| G3-2 | admin 调 `/activity/audit` 通过 → `status=1` 且 `auditUserId/auditTime/auditRemark` 落库；驳回缺 `remark` → 40000；驳回成功 → `status=4` | 两组接口用例 + SQL |
| G3-3 | 构造 `startTime` 在约 70–130 秒后的活动并审核通过，观察 `@Scheduled` Job 自动 `1→2`；`endTime` 到点后自动 `2→3`；重复扫描不产生副作用 | 应用日志流转记录 + 前后 `SELECT status` |
| G3-4 | 非发起人（另一学生）调 `/activity/edit`、`/activity/delete`、`/activity/cancel`、`/activity/statistics` 均返回 `40310 NOT_OWNER_ERROR`；学生调 admin 接口（audit、分类写、admin 分页、recount）返回 `40101`；未登录返回 `40100` | curl 用例响应码 |
| G3-5 | 删除被活动引用的分类 → `40321`；删除无引用分类成功（逻辑删除，列表不可见） | 接口 + `deleteTime` 核对 |
| G3-6 | 固定四步全绿：`mvnw clean compile`、`mvnw test`、`mvnw -DskipTests package`、jar 启动 + knife4j 新接口可见；§7.4 残留检索 0 命中 | build 文档记录命令输出摘要 |

### 1.3 明确不在 R2 范围（防范围蔓延）

- 报名/取消报名/报名审核/名额并发扣减/报名名单导出（**R3 / G4**，`/activitySignUp/**`）。
- 签到码 HMAC、补签、爽约（R4/G5）；学分发放与成绩单（R5/G6）；通知查询与评价（R6/G7）；审计切面与看板（R7/G8）；小程序与 `wx-java-miniapp`（R8/G9）。
- 不修改任何表结构（B2）、不引入新依赖（B7）、不引入 validation（B5）、不改包名与分层（B1）。
- 不执行 `git commit`（用户未明确要求；§5.3 的"一工作包一提交"仅在用户下达提交指令后执行）。

---

## 2. 现状核对结论（2026-12-17 实测，事实与设计分离）

### 2.1 仓库 / 文档 / Git

| 项 | 实测事实 |
| --- | --- |
| 代码阶段 | 停在 **R1**：`controller` 仅 `UserController`（14 接口）、`FileController`、`WxMpController`；`service` 仅 `UserService`；活动/分类/通知仅有 P0 预置的实体与空 Mapper（`ActivityMapper`、`ActivityCategoryMapper`、`NotificationMapper`），**无** Activity/Category/Notification 的 Service、Controller、DTO、VO |
| 文档 | `doc/2026-12-16/` 存 R0、IS08、R1 三件套；`doc/2026-12-17/` 本轮新建；根 `plan.md` 为 v2.1，§7 看板 R2/R3 均"待产出" |
| Git | 分支 `feature/p0-baseline`，HEAD `3173ee8`（另有 `24a758b`）；工作区为 R0/IS08/R1 未提交改动；`main` 无领先 R2 内容；无 stash、无其他 R2 分支 |
| 启动类 | `MainApplication` 已具备 `@MapperScan("com.yupi.springbootinit.mapper")`、`@EnableScheduling`（定时任务可直接生效）、`@EnableAspectJAutoProxy(proxyTargetClass=true, exposeProxy=true)` |
| 配置 | `application.yml`：端口 `8101`、context-path `/api`；`map-underscore-to-camel-case: false`（**DDL 与实体均使用驼峰列名/属性名，靠同名映射**）；全局逻辑删除 `deleteTime` + `now()`/`null`；Redis `database: 2`、`${REDIS_*}` 占位；`spring.session.store-type: none`（R1 修复，不可删）；`casp.wx.enabled=false` |
| 依赖 | `pom.xml` 已含 web/aop/validation 相关痕迹但**业务代码不使用 validation 注解**（B5）、MyBatis-Plus、MySQL、Redis、Lettuce、EasyExcel 3.1.1（R3 导出才使用）、spring-security-crypto、knife4j；R2 **无需新增依赖** |

### 2.2 开发库只读核对（RK-04，MySQL 8.0.46 / `127.0.0.1:3306` / `casp_db`）

`SHOW TABLES` 共 9 张表：`user`、`activity_category`、`activity`、`activity_sign_up`、`activity_check_in`、`student_credit_record`、`notification`、`activity_feedback`、`operation_log`。

**`activity_category`（5 行种子，全部 alive=1）**

| id | categoryName | categoryCode | sort | status |
| --- | --- | --- | --- | --- |
| 1 | 讲座 | lecture | 1 | 1 |
| 2 | 文艺 | art | 2 | 1 |
| 3 | 体育 | sports | 3 | 1 |
| 4 | 志愿服务 | volunteer | 4 | 1 |
| 5 | 竞赛 | competition | 5 | 1 |

索引：`PRIMARY(id)`、`uk_categoryCode(categoryCode)` **单列唯一（不含 deleteTime，见 D-1）**。

**`activity`（2 行）**

| id | 标题 | categoryId | organizerId/Name | max/current | status | version | needAudit | startTime | endTime |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 2026 春季校园科技讲座 | 1 | 1 / 超级管理员 | 200 / 0 | **1 已通过** | 0 | 0 | 2026-03-22 14:00 | 2026-03-22 16:00 |
| 2 | 校园环保志愿服务 | 4 | 1 / 超级管理员 | 50 / 0 | **0 待审核** | 0 | 1 | 2026-03-27 09:00 | 2026-03-27 12:00 |

> 注意：相对系统日期 2026-12-17，id=1 的活动时间**早已过期**。Job 上线后第一次扫描会在同一轮连续执行两段条件更新，将其 `1→2→3`（正确行为，非缺陷）；G3 的"观察中间态 2"必须用新建的未来时间活动。id=2 为 `0` 状态，不被 Job 扫描。

`activity_sign_up` 当前 **0 行**：R2 的"待审报名阻止删除活动""取消活动批量通知""统计人数"在现库无真实样本，相关分支以代码审查 + 只读 count +（经用户同意后的）可选造数验证，端到端报名样本在 R3 闭合。

### 2.3 可直接复用的资产（不重复造轮子）

| 资产 | 位置 | R2 用法 |
| --- | --- | --- |
| 实体（与表逐列对齐，含 `@TableLogic deleteTime`、`Activity.version` 的 `@Version`） | `model/entity/Activity.java`、`ActivityCategory.java`、`Notification.java` | 直接使用，**不改实体**（若 T1 实查发现列漂移，按 §8 RK-04 走变更，不擅自加字段） |
| 空 Mapper | `mapper/ActivityMapper.java`、`ActivityCategoryMapper.java`、`NotificationMapper.java`（均继承 `BaseMapper`） | 分类/通知直接用 MP；活动仅新增一个 `recountParticipants` 自定义方法 |
| 名额条件更新 SQL（已存在，**R2 不调用**） | `resources/mapper/ActivityMapper.xml` 的 `increaseParticipants` / `decreaseParticipants` | R3 启用；R2 仅复核其对 `maxParticipants=0`（不限名额，DDL 默认 0）的兼容性，疑点记入 §9-R3 备忘 |
| 错误码（R0 已预置齐全） | `common/ErrorCode.java`：`40310 NOT_OWNER_ERROR`、`40311 ACTIVITY_STATUS_ERROR`、`40321 CATEGORY_IN_USE_ERROR`、`50002 CONCURRENT_ERROR`、`40000/40100/40101/40400/50000` | **R2 无需新增错误码**；若编码中发现必须新增，先停下在 task/build 记录并同步 `plan-backend.md` §5.4 |
| 活动状态枚举 | `model/enums/ActivityStatusEnum.java`：`WAIT_AUDIT(0)/AUDIT_PASS(1)/PROCESSING(2)/FINISHED(3)/AUDIT_REJECT(4)/CANCELED(5)`，含 `getEnumByValue/getValues` | 状态判断一律用枚举，禁止魔法数字 |
| 鉴权 | `UserService#getLoginUser(HttpServletRequest)`（R1 双通道，失效抛 40100）、`getLoginUserPermitNull`、`isAdmin(User)`；`@AuthCheck(mustRole=UserConstant.ADMIN_ROLE)` 切面 | 行级归属校验用 `isAdmin(loginUser)`；**不调用** `isAdmin(request)` 重载（TD-15：该重载只读 session，token 通道会误判） |
| 公共模型 | `common/BaseResponse`、`ResultUtils`、`ThrowUtils`、`BusinessException`、`common/PageRequest`（current/pageSize/sortField/sortOrder）、`common/DeleteRequest{id}` | 所有分页 DTO 继承 `PageRequest`；所有校验用 `ThrowUtils.throwIf`，不引 validation |
| 登录上下文 | `model/context/UserContext`（R1） | Service 仍以 `getLoginUser(request)` 为权威入口；`UserContext` 仅作通道实现细节，Controller 不直接依赖 |
| 代码风格样板 | `controller/UserController.java`、`service/impl/UserServiceImpl.java`、`model/dto/user/*` | 注解、Knife4j `@ApiOperation`、Javadoc 中文注释、`@Resource` 注入、`ResultUtils.success` 完全对齐 |

### 2.4 静态一致性核对中发现的契约级注意点

1. `map-underscore-to-camel-case: false` + 驼峰列名：Wrapper/XML 中列名必须写数据库真实驼峰列名（如 `activityTitle`、`startTime`、`auditUserId`），**不能**写下划线。
2. `Notification` 实体**没有 `updateTime` 字段**（该表无此列），写入时不要 set。
3. `Activity` 同时有逻辑删除与 `@Version` 乐观锁；编辑走显式白名单 `UpdateWrapper`（见 §6.3），避免 `updateById` 把 `currentParticipants/version/status/audit*` 一并覆盖（B3 同源风险）。
4. `PageRequest` 自带分页与排序字段，但 `SqlUtils.validSortField` 仅做非法字符黑名单；R2 仍需在 Service 维护**可排序字段白名单**（见 §5.5）。
5. 全局逻辑删除对 MP 的 `selectCount/update/remove` 自动追加 `deleteTime IS NULL`；自定义 XML 必须手写该条件（`recountParticipants` 会显式带上）。

---

## 3. 角色 → 用例 → 数据 → 接口 → 权限 → 验收 覆盖矩阵

> 角色：匿名 / 学生（`user`，含活动发起人）/ 管理员（`admin`）。所有接口响应 `BaseResponse<T>`，id 由 `JsonConfig` 序列化为字符串。

### 3.1 分类字典（M2）

| UC | 角色 | 用例 | 读/写表 | 接口 | 权限/失败码 | 验收 |
| --- | --- | --- | --- | --- | --- | --- |
| C-01 | 匿名 | 查看启用分类下拉 | 读 `activity_category`（status=1，deleteTime IS NULL，sort↑,id↑） | `GET /activityCategory/list` | 公开 | 返回 5 条种子，顺序 1..5；停用/删除项不出现 |
| C-02 | 管理员 | 分类分页（含停用） | 读 | `POST /activityCategory/list/page` | `@AuthCheck admin`；学生→40101，匿名→40100 | 支持名称/code/status 筛选与排序 |
| C-03 | 管理员 | 新增分类 | 写 `activity_category` | `POST /activityCategory/add` | admin；code 空/超长/非法字符→40000；有效行重复→40000；唯一索引兜底→友好错误（D-1） | 返回新 id；默认 status=1、sort=0 |
| C-04 | 管理员 | 修改分类 | 写 | `POST /activityCategory/update` | admin；id 不存在→40400；code 改成他人 code→40000 | 改名/排序/停用成功；不允许经此接口改 deleteTime |
| C-05 | 管理员 | 删除分类 | 写 deleteTime；读 `activity` 引用计数 | `POST /activityCategory/delete` | admin；被**未删除**活动引用→**40321**；无引用→逻辑删除 | A11/G3-5；删除后 `/list` 不可见、`/list/page`（MP 自动过滤逻辑删除）也不可见 |

> 说明：分类"停用"（update 设 status=0）**不**做引用拦截——`plan-backend.md` §2.2.2 明确停用只影响新活动可选性、历史活动保留；`40321` 仅用于**删除**引用拦截（`ErrorCode` 文案中"停用或删除"为枚举通用描述，以专项规则为准）。

### 3.2 活动与审核（M3）

| UC | 角色 | 用例 | 读/写表 | 接口 | 权限/关键失败码 | 验收 |
| --- | --- | --- | --- | --- | --- | --- |
| A-01 | 登录用户 | 创建活动 | 写 `activity`；读 `activity_category`、`user` | `POST /activity/add` | 登录（ban→40300 由 `getLoginUser` 拦截）；分类无效/停用→40000；时间/名额/学分非法→40000 | 学生 status=0；admin status=1；organizer 快照正确；current=0；G3-1 |
| A-02 | 发起人/管理员 | 编辑活动 | 读+写 `activity` | `POST /activity/edit` | 非 owner 且非 admin→**40310**（先鉴权）；状态受限字段冻结→**40311**；并发版本冲突→50002 | G3-4；D-3 字段级闸门；驳回编辑后回 0 |
| A-03 | 发起人/管理员 | 删除活动 | 写 deleteTime；读 `activity_sign_up` 待审数 | `POST /activity/delete` | 非 owner/admin→40310；存在 `status=0` 待审报名→40311（契约：有待审报名拒绝）；不存在→40400 | 逻辑删除；不级联删报名/签到（§2.2.3 约束 4） |
| A-04 | 匿名（可选登录） | 活动详情 | 读 `activity`、category、`activity_sign_up`（registered 占位） | `GET /activity/get/vo?id=` | 不存在/已删→40400；`status∈{0,4,5}` 仅 owner/admin 可见，其余→40400（不泄露存在性）；`1/2/3` 公开可见 | 含 categoryName、remainingParticipants、registered、审核字段按视角裁剪 |
| A-05 | 匿名 | 公开活动分页 | 读 `activity`+category | `POST /activity/list/page/vo` | 强制 status=1（D-4）；pageSize≤20；排序白名单 | 不返回待审/驳回/取消/已结束（默认口径）；支持 categoryId/keyword/时间范围 |
| A-06 | 登录用户 | 我发起的活动 | 读 | `POST /activity/my/list/page/vo` | 强制 `organizerId=当前用户`；status 可筛选（含 0/4/5） | 学生只能看到自己的；入参 organizerId 被服务端覆盖，防越权 |
| A-07 | 管理员 | 全量活动分页 | 读 | `POST /activity/admin/list/page` | `@AuthCheck admin`；学生→40101 | 全状态、可按 organizerId/status/category 筛选；返回 `Page<Activity>` 实体（无密码等敏感字段，可接受） |
| A-08 | 管理员 | 审核活动 | 写 `activity` 状态+审核三字段；写 `notification` | `POST /activity/audit` | admin；id 不存在→40400；非 status=0→40311（仅待审可审）；approved=false 且 remark 空白→40000；remark≤500 | `0→1` 或 `0→4`；G3-2；审核通知 afterCommit 落库 |
| A-09 | 发起人/管理员 | 取消活动 | 写 `activity 1→5`；读有效报名人；写 `notification` | `POST /activity/cancel` | 非 owner/admin→40310；仅 status=1 可取消，否则→40311 | 条件更新 0 行→40311；给有效报名人批量通知；admin 代取消时另通知 organizer |
| A-10 | 发起人/管理员 | 活动实时统计 | 读 `activity_sign_up` 分组计数 | `GET /activity/statistics?id=` | 非 owner/admin→40310；活动不存在→40400 | 返回待审/报名有效/已签到/已取消/爽约计数（R2 无报名数据时全 0，结构先行） |
| A-11 | 管理员 | 名额重算兜底 | 读+写 `activity.currentParticipants`（单条关联 UPDATE） | `POST /activity/recount` | admin；活动不存在→40400 | 按 C8 口径 `status IN (0,1,3)` 重算并返回新值；幂等；R2 空表返回 0 |
| A-12 | 系统定时 | 时间状态流转 | 读+写 `activity` | 无 HTTP（`ActivityStatusJob`） | 系统内部；单条失败 try-catch 不中断整轮 | `1+startTime<=NOW()→2`；`2+endTime<=NOW()→3`；G3-3 幂等 |
| A-13 | 内部服务 | 通知最小写入 | 写 `notification` | 无 HTTP（`NotificationService`） | 仅 Service 层调用 | 审核/取消触发；通知失败仅 log，不回滚主事务（afterCommit） |

---

## 4. 接口契约（本轮共 16 个 HTTP 接口，严格对齐 `plan-backend.md` §5.2.2/§5.2.3）

### 4.1 分类 `/activityCategory`（5）

| # | 方法 | 路径 | 鉴权 | 请求模型 | 响应 |
| --- | --- | --- | --- | --- | --- |
| 1 | GET | `/activityCategory/list` | 公开 | 无 | `BaseResponse<List<ActivityCategoryVO>>` |
| 2 | POST | `/activityCategory/list/page` | 管理员 | `CategoryQueryRequest extends PageRequest`（categoryName?、categoryCode?、status?） | `BaseResponse<Page<ActivityCategory>>` |
| 3 | POST | `/activityCategory/add` | 管理员 | `CategoryAddRequest`（categoryName、categoryCode、sort?、status?） | `BaseResponse<Long>` |
| 4 | POST | `/activityCategory/update` | 管理员 | `CategoryUpdateRequest`（id + 上述字段） | `BaseResponse<Boolean>` |
| 5 | POST | `/activityCategory/delete` | 管理员 | `DeleteRequest{id}` | `BaseResponse<Boolean>` |

### 4.2 活动 `/activity`（11）

| # | 方法 | 路径 | 鉴权 | 请求模型 | 响应 |
| --- | --- | --- | --- | --- | --- |
| 6 | POST | `/activity/add` | 登录 | `ActivityAddRequest`（见 §5.3） | `BaseResponse<Long>` |
| 7 | POST | `/activity/edit` | 本人/管理员 | `ActivityEditRequest`（id + Add 字段） | `BaseResponse<Boolean>` |
| 8 | POST | `/activity/delete` | 本人/管理员 | `DeleteRequest{id}` | `BaseResponse<Boolean>` |
| 9 | GET | `/activity/get/vo` | 公开（可选登录） | `id`（query） | `BaseResponse<ActivityVO>` |
| 10 | POST | `/activity/list/page/vo` | 公开 | `ActivityQueryRequest extends PageRequest` | `BaseResponse<Page<ActivityVO>>` |
| 11 | POST | `/activity/my/list/page/vo` | 登录 | `ActivityQueryRequest`（organizerId 服务端强制） | `BaseResponse<Page<ActivityVO>>` |
| 12 | POST | `/activity/admin/list/page` | 管理员 | `ActivityQueryRequest` | `BaseResponse<Page<Activity>>` |
| 13 | POST | `/activity/audit` | 管理员 | `AuditRequest{id, approved, remark}` | `BaseResponse<Boolean>` |
| 14 | POST | `/activity/cancel` | 本人/管理员 | `IdRequest{id}` | `BaseResponse<Boolean>` |
| 15 | GET | `/activity/statistics` | 本人/管理员 | `id`（query） | `BaseResponse<ActivityStatisticsVO>` |
| 16 | POST | `/activity/recount` | 管理员 | `IdRequest{id}` | `BaseResponse<Integer>` |

> 路径与方法名不得擅改（knife4j 分组、后续小程序与 Vue 端均按此契约对接）。如 task 阶段发现契约与 DDL/现有代码冲突，按 `agent.md` §9 先记录冲突与建议，经用户确认后再改，并回写相关文档。

### 4.3 内部通知服务（非 HTTP，R6 再补 Controller）

```text
NotificationService extends IService<Notification>
  Long send(Long userId, String title, String content,
            String notifyType, String bizType, Long bizId)
  int  sendBatch(Collection<Long> userIds, String title, String content,
                 String notifyType, String bizType, Long bizId)   // 去重、过滤 null
```

- `notifyType` 取值对齐 `notification.notifyType` 注释：`audit`（审核结果）、`activity`（活动动态/取消）；优先复用 `model/enums/NotifyTypeEnum`（task 先读枚举确认常量名；若其结构与字符串值不匹配，用 DDL 注释允许的字面量，不强行改造枚举）。
- 调用点在主事务 **`afterCommit`** 回调中执行，整体 try-catch + `log.error`，通知失败不影响审核/取消结果（`agent.md` §5.7）。

---

## 5. 数据模型与业务规则

> 字段名以 `sql/create_table.sql` 与实体为准（B2 不改表）。本节只列 R2 必须落地的校验与口径，类型/长度在编码时逐字段对照 DDL。

### 5.1 分类 `activity_category`

| 字段 | 规则 |
| --- | --- |
| `categoryName` | 必填，去首尾空格后非空，长度 ≤ DDL 列长（64） |
| `categoryCode` | 必填，长度 1–32，正则 `^[A-Za-z0-9_-]+$`；有效行唯一；新增/修改均做预查（修改时 `ne(id)`），唯一索引异常兜底转业务错误（D-1） |
| `sort` | 可空，空→0；取值 0–9999；公开列表 `ORDER BY sort ASC, id ASC` |
| `status` | 可空，空→1；仅允许 `0/1` |
| 删除 | 仅逻辑删除；引用检查 `activityMapper.selectCount(eq categoryId)`（MP 自动过滤活动 deleteTime）>0 即 40321 |

### 5.2 活动 `activity` 关键字段与创建规则

| 字段 | 创建时规则 |
| --- | --- |
| `activityTitle` | 必填，trim 后非空，长度 ≤256 |
| `activityDesc` | 可空；应用层保护长度 ≤5000（text 列上限内的保守值） |
| `categoryId` | **必填**，分类必须存在且 `status=1`（创建时）；编辑时若未改分类则允许保留原分类（即使其后来被停用），若改为新分类则新分类须启用 |
| `coverImage` / `location` | 可空，长度分别 ≤512 / ≤256（以 DDL 为准） |
| `maxParticipants` | 可空，空→`0`；必须 `≥0`；语义 **0=不限名额**（DDL 默认 0，R3 名额 SQL 需兼容，见 §9） |
| `currentParticipants` | **请求 DTO 中不存在该字段**；创建时服务端显式置 `0`；编辑白名单不含此列（仅 recount 与 R3 名额 SQL 可改） |
| `credit` | 可空，空→`BigDecimal.ZERO`；用 `BigDecimal.compareTo` 校验 `0 ≤ credit ≤ 99.99`（decimal(5,2)） |
| `needAudit` | 可空，空→`0`；仅允许 `0/1` |
| 四个时间 | 按 D-2：`startTime/endTime` 必填且 `startTime<endTime`；报名窗口可空，填则顺序合法且 `signUpEndTime<=startTime`（默认口径，待 D-2 确认） |
| `organizerId` / `organizerName` | **不从请求取**；分别取 `loginUser.getId()` 与 `loginUser.getUserName()`（姓名为空时兜底 `userAccount`），创建时写快照；后续用户改名不回写活动（RK-08） |
| `status` | **不从请求取**；`userService.isAdmin(loginUser)` 为真→`1`，否则→`0`（契约 §5.2.3）；审核/Job/取消走专用条件更新 |
| `version` / `auditUserId` / `auditTime` / `auditRemark` / `deleteTime` | 请求 DTO 均不含；由服务端/数据库维护 |

### 5.3 请求模型字段（新增 DTO/VO 清单）

| 模型 | 字段（仅列业务字段；均 `implements Serializable`，Lombok `@Data`） |
| --- | --- |
| `dto/category/CategoryAddRequest` | categoryName、categoryCode、sort、status |
| `dto/category/CategoryUpdateRequest` | id（必填）+ Add 全部字段 |
| `dto/category/CategoryQueryRequest extends PageRequest` | categoryName（模糊）、categoryCode、status |
| `dto/activity/ActivityAddRequest` | activityTitle、activityDesc、categoryId、coverImage、location、maxParticipants、signUpStartTime、signUpEndTime、startTime、endTime、credit、needAudit |
| `dto/activity/ActivityEditRequest` | id（必填）+ Add 全部字段（**不含** status/currentParticipants/version/audit*/organizer*） |
| `dto/activity/ActivityQueryRequest extends PageRequest` | keyword（模糊匹配 activityTitle）、categoryId、status、organizerId、startTimeBegin、startTimeEnd（按 `startTime` 过滤） |
| `common/AuditRequest` | id（Long，必填）、approved（Boolean，必填）、remark（String，驳回必填，≤500） |
| `common/IdRequest` | id（Long，必填）。注：附录 A 将其映射在 M4，因 M3 的 cancel/recount 已引用，提前至 R2 创建并在 build 注明 |
| `vo/ActivityCategoryVO` | id、categoryName、categoryCode、sort、status、createTime |
| `vo/ActivityVO` | 活动全部展示字段 + `categoryName`、`remainingParticipants`（Integer，**null 表示不限**；否则 max-current，下限 0）、`registered`（Boolean，R2 详情实时查 `activity_sign_up` 有效记录；分页批量场景固定 false 占位，R3 再统一填充） |
| `vo/ActivityStatisticsVO` | activityId、effectiveCount（status∈{0,1,3}，与 C8 对账口径一致）、pendingCount(0)、approvedCount(1)、checkedInCount(3)、canceledCount(2)、absentCount(4)、rejectedCount(5) |

> DTO 严格遵守 `agent.md` §5.4：禁止把 Entity 的 `status/currentParticipants/version/auditUserId/organizerId` 等只读/服务端字段放进 Add/Edit 请求。

### 5.4 状态机与条件更新

**审核（A-08）**

```text
auditActivity(activityId, approved, remark, admin):
  加载活动(含逻辑删除过滤) → 不存在 40400
  仅 status == 0 可审，否则 40311
  approved=false → remark 非空且 ≤500，否则 40000
  条件 UPDATE activity
     SET status = #{newStatus}, auditUserId=#{adminId},
         auditTime=NOW(), auditRemark=#{remark}
     WHERE id=#{id} AND status=0 AND deleteTime IS NULL
  影响行数=0 → 40311（并发已被其他管理员处理）
  事务 afterCommit → notificationService.send(organizerId, 审核标题/结果原因, "audit", "activity", id)
```

**取消（A-09）**：先加载 + owner/admin 鉴权（40310）→ 仅 `status=1`（40311）→ 条件更新 `WHERE id AND status=1 AND deleteTime IS NULL` 置 `5`（建议同时写 `auditRemark` 或专用取消原因列？**不改表**：取消原因本期不新增字段，`/cancel` 仅收 `IdRequest`，不保存原因）→ afterCommit 查有效报名人（R2 为 0 行）批量发 `activity` 通知；若操作人是 admin 且 ≠ organizer，另给 organizer 发一条。

**编辑（A-02，白名单条件更新）**

```text
1. 加载活动 → 40400
2. 鉴权：loginUser.id == organizerId OR isAdmin(loginUser)，否则 40310   // 先于状态判断，保证 A4
3. 状态闸门（D-3）：status ∈ {2,3,5} 时，逐字段比较受限集合是否变更，变更则 40311
4. 业务校验（§5.2，含 maxParticipants >= 库 currentParticipants，防止下调到已占人数之下）
5. 条件 UPDATE：仅 SET 白名单可编辑列 + version=version+1, updateTime=NOW()
   WHERE id=#{id} AND version=#{loadedVersion} AND deleteTime IS NULL
   影响 0 行 → 50002 CONCURRENT_ERROR（编辑期间被并发修改，请刷新）
6. 若原 status=4 → 同事务再置 status=0（重新待审；与步骤 5 合并为同一条 UPDATE 的条件 SET 或紧随的条件更新）
```

- 不使用 `updateById(实体)` 全字段覆盖（防止把加载后的 `currentParticipants` 旧值写回，在 R3 后造成名额丢失更新）。
- MP 对 UpdateWrapper 是否自动追加 `deleteTime IS NULL` 以 build 期 SQL 日志为准；若未追加则在 wrapper 显式 `.isNull(Activity::getDeleteTime)` 双保险。

**定时流转（A-12，`job/ActivityStatusJob`）**

```text
@Component @Slf4j
@Scheduled(cron = "${casp.activity.status-job-cron:0 * * * * ?}")  // 默认每分钟第 0 秒
scanAndTransfer():
  // 段一：1 → 2
  ids = SELECT id FROM activity
        WHERE status=1 AND startTime IS NOT NULL AND startTime <= NOW()
          AND deleteTime IS NULL
        ORDER BY startTime ASC LIMIT 200
  for id: try { activityService.casTransfer(id, 1, 2) } catch(Exception e){ log.warn(id, e) ; continue }
  // 段二：2 → 3
  ids = ... status=2 AND endTime <= NOW() ... LIMIT 200
  for id: casTransfer(id, 2, 3)   // UPDATE ... SET status=? WHERE id=? AND status=? AND deleteTime IS NULL
```

- Job 只做调度与日志，业务/ SQL 在 Service；**Job 方法不加 `@Transactional`**（每条独立事务，单条失败不回滚整批，`agent.md` §5.14）。
- 幂等：`WHERE status=期望值` 保证重复执行/多实例扫描时只有一次生效，0 行属正常，不报错（RK-07）。
- 配置项 `casp.activity.status-job-cron` 为新增可选项，写入 `application.yml` 的 `casp` 节点并给默认值；不新增其他配置。
- 不引入 ShedLock/Quartz（单实例阶段；多实例分布式锁待 R9/TD 项评估，本期在风险表登记）。

### 5.5 查询、排序与分页

- 三个活动分页与分类分页统一用 `QueryWrapper`（或 `LambdaQueryWrapper`），逻辑删除由 MP 处理。
- **公开分页**：`eq("status", 1)` 强制；`categoryId` 非空时 eq；`keyword` 非空时 `like("activityTitle", kw)`（注意 MP `like` 自动转义 `%/_`）；`startTimeBegin/End` 对 `startTime` 做 `ge/le`。
- **我的分页**：在公开条件基础上**覆盖式** `eq("organizerId", loginUser.getId())`，且**不**强制 status（允许看 0/4/5）；请求体中的 organizerId 一律忽略。
- **管理分页**：不强制 status；允许 status/organizerId/categoryId/keyword/时间范围。
- 排序白名单（Service 内 Map/Set 维护，前端字段名即属性名，因列名同名）：
  - 活动：`createTime`（默认，降序）、`startTime`、`endTime`、`signUpStartTime`、`currentParticipants`、`maxParticipants`、`credit`；
  - 分类：`sort`（默认升序）、`createTime`、`id`。
  - 先过 `SqlUtils.validSortField` 字符校验，再命中白名单才 `orderBy`；`sortOrder=ascend/asc` 升序，其余按降序（兼容现有前端 `ascend/descend` 约定，task 中对照 `UserServiceImpl` 现有写法保持一致）。
- 分页：`current` 空→1、`pageSize` 空→10；**所有分页 `pageSize ≤ 20`**（严格执行 `plan-backend.md` §5.3；管理端也不放宽，导出走独立接口），超限抛 40000。

### 5.6 统计与名额重算（C8 口径）

- 统计：用 `ActivitySignUpMapper`（R2 仅注入做只读 `selectList/selectCount` 或一条 `GROUP BY status` 的 `selectMaps`）按 `activityId + deleteTime IS NULL` 分组计数，组装 `ActivityStatisticsVO`；该 Mapper 是 P0 已存在的空 Mapper，R2 不新增其 XML。
- `recountParticipants` 在 `ActivityMapper` + `ActivityMapper.xml` 新增唯一一条自定义 SQL（R2 新增的唯一 XML 语句）：

```sql
UPDATE activity
SET currentParticipants = (
        SELECT COUNT(1) FROM activity_sign_up s
        WHERE s.activityId = activity.id
          AND s.deleteTime IS NULL
          AND s.status IN (0, 1, 3)   -- 待审先占名额 + 已通过 + 已签到（C8）
    ),
    updateTime = NOW()
WHERE id = #{activityId} AND deleteTime IS NULL
```

- 这是管理端**对账兜底**，不属于报名主链路的"查-改-写"，不违反 B3（B3 约束的是报名扣减必须单条条件 UPDATE，禁止先 select 再 update 覆盖）。执行后 Service 重新 `getById` 返回最新 `currentParticipants`。

---

## 6. 改动面与技术方案

### 6.1 新增文件（主代码 21 个 + 测试 1 个 + 文档 1 套）

| # | 路径（`src/main/java/com/yupi/springbootinit/` 下） | 职责 |
| --- | --- | --- |
| 1 | `controller/ActivityCategoryController.java` | 分类 5 接口，`@RequestMapping("/activityCategory")`，`@Tag`/`@Api` 对齐 UserController 风格 |
| 2 | `controller/ActivityController.java` | 活动 11 接口，`@RequestMapping("/activity")` |
| 3 | `service/ActivityCategoryService.java` | `extends IService<ActivityCategory>`：addCategory/updateCategory/validCategory/deleteCategory/listCategoryVO/getCategoryQueryWrapper |
| 4 | `service/impl/ActivityCategoryServiceImpl.java` | 上述实现 + code 唯一/引用校验 |
| 5 | `service/ActivityService.java` | `extends IService<Activity>`：addActivity/editActivity/deleteActivity/getActivityVO/listActivityVO/auditActivity/cancelActivity/getStatistics/recount/listDueIds/casTransfer |
| 6 | `service/impl/ActivityServiceImpl.java` | R2 最大类；注入 ActivityMapper、ActivityCategoryService/Mapper、ActivitySignUpMapper、NotificationService、UserService |
| 7 | `service/NotificationService.java` | `extends IService<Notification>`：send/sendBatch |
| 8 | `service/impl/NotificationServiceImpl.java` | 校验 + 组装（isRead=0，不 set updateTime）+ save/saveBatch |
| 9 | `job/ActivityStatusJob.java` | 定时扫描与逐条调用，`@Scheduled` |
| 10 | `common/AuditRequest.java` | 审核请求（M3/M4 共用，提前建） |
| 11 | `common/IdRequest.java` | 单 id 请求（cancel/recount；附录原映射 M4，提前） |
| 12–14 | `model/dto/category/Category{Add,Update,Query}Request.java` | 分类 DTO |
| 15–17 | `model/dto/activity/Activity{Add,Edit,Query}Request.java` | 活动 DTO |
| 18 | `model/vo/ActivityCategoryVO.java` | 分类展示 |
| 19 | `model/vo/ActivityVO.java` | 活动详情/列表 |
| 20 | `model/vo/ActivityStatisticsVO.java` | 统计 |
| 21 | `src/test/java/com/yupi/springbootinit/service/ActivityCategoryServiceTest.java` | 建议新增：code 重复、引用删除两个用例（`@SpringBootTest`，参考现有 `UserServiceTest` 风格；若集成测试依赖 Redis/数据污染，则降级为 build 期接口用例并在 build 说明） |
| 22 | `doc/2026-12-17/R2-category-and-activity-08-52-31-{plan,task,build}.md` | 三件套（plan 已建；task/build 待后续步骤） |

> 上表编号 1–21 为主代码文件（含测试为 21 个代码文件 + 文档）。实际数量以 task 拆解为准，允许在不改变契约的前提下合并小型 VO（但 DTO/VO 分层不得合并到 Entity）。

### 6.2 修改文件（仅 2 个主代码文件 + build 后的根 plan.md）

| 文件 | 修改内容 | 不做什么 |
| --- | --- | --- |
| `mapper/ActivityMapper.java` | 新增 `int recountParticipants(@Param("activityId") Long activityId);` | 不动既有 `increase/decreaseParticipants` 签名与 SQL |
| `src/main/resources/mapper/ActivityMapper.xml` | 新增 `recountParticipants` 的 `<update>`（§5.6，显式 `deleteTime IS NULL`） | 不改名额两条 SQL；不新增长 SQL 到注解 |
| 根 `plan.md` | **仅 build 完成后**按规程回写 5 处：表头版本/阶段/基线；§2.1–2.2 现状与结构；§2.3 未闭环项；§2.4 技术债（TD-08/TD-09 状态）；§3 路线图 + §7 看板 R2 行；§9 变更记录 | plan 阶段不提前回写；不改 `plan-backend.md`，除非 D-4 类偏离经用户批准 |

**明确不修改**：任何 Entity、`ErrorCode`（码已齐）、`pom.xml`、`application*.yml`（D-5 默认）、`MainApplication`（`@EnableScheduling` 已存在）、`CorsConfig`（R1 已注册 token 拦截器，默认覆盖 `/**`，新路径自动生效）、`UserController/UserService`。

### 6.3 分层与编码约定（对齐 `agent.md` 强制规则）

1. Controller 只做：收参 → `userService.getLoginUser(request)`（需要时）→ 调 Service → `ResultUtils.success`；不写业务分支与 SQL。
2. 业务校验全部在 Service，用 `ThrowUtils.throwIf(condition, ErrorCode.XXX, "中文信息")`；错误码优先复用 §2.3 清单。
3. 注入统一 `@Resource`（`javax.annotation.Resource`，与现有代码一致）；日志用 Lombok `@Slf4j`。
4. 当前用户：Controller 从 `userService.getLoginUser(request)` 取得后以参数传给 Service（避免 Service 直接耦合 `HttpServletRequest`，与 `UserServiceImpl` 现有风格一致）。
5. 事务：`auditActivity`、`cancelActivity`、活动删除（含 count+delete）、分类删除（count+delete）标 `@Transactional(rollbackFor = Exception.class)`；通知通过 `TransactionSynchronizationManager.registerSynchronization(...afterCommit())` 或在事务提交后调用的等价结构触发，通知内部异常吞掉并 `log.error`。
6. 时间：入参 `Date` 由现有 Jackson 全局格式 `yyyy-MM-dd HH:mm:ss` 解析；审核/流转写库用数据库 `NOW()`（XML/`apply`）或 `new Date()`（Wrapper set），同一方法内不混用时钟口径；build 记录 DB 与应用时区一致（`SELECT NOW()` 核对，列入 T1）。
7. 所有新增类/公共方法写中文 Javadoc/注释；复杂 SQL 在 XML 写中文注释说明口径（如 C8 的 `status IN (0,1,3)`）。
8. 不提交 `target/` 下临时 JSON/cookie/日志；测试请求体文件统一放 `target/r2-*.json`，build 收尾用删除工具清理。

---

## 7. 验证与验收口径

### 7.1 固定四步（根 `plan.md` §5.2，全部在 build 留摘要）

```powershell
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
.\mvnw.cmd -q clean compile      # 编译 0 error
.\mvnw.cmd test                  # 既有测试不回归（R1 基线 6 项，其中 1 skipped 为 CosManagerTest）
.\mvnw.cmd -q -DskipTests package
# 启动：先启 Redis（登录写 token 依赖）
& "C:\Users\joel\redis\bin\redis-server.exe" --port 6379   # run_in_background
# 启动 jar 后 Start-Sleep 20，再做接口验证
```

- 启动前确认 8101 未被残留 java 进程占用；若有上轮后台应用，先 StopCommand/按端口定位，不盲目杀进程。
- Redis 当前可能已停止（R1 末进程 exit 1073807364），R2 接口登录前必须重启并 `redis-cli ping` 得 `PONG`。
- 启动成功判据：日志无 `BeanCreationException`/`Unknown column`/`BindingException`；knife4j 文档 paths 由 R1 的 15 增至 **31**（新增 16），tags 新增 `activity-category-controller`、`activity-controller`（具体 tag 名以注解为准）。

### 7.2 接口用例 → 门禁映射（PowerShell `curl.exe`，JSON 走 `--data-binary "@target/r2-xx.json"`）

| 用例 | 操作 | 预期 |
| --- | --- | --- |
| T-C01 | 匿名 `GET /activityCategory/list` | code=0，5 条按 sort |
| T-C02 | admin 新增 code=`r2cat01` → 再用同 code 新增 | 首次 code=0；二次 code=40000（或唯一索引友好错误），非 50000；D-1 口径 |
| T-C03 | admin 删除 id=1（被活动引用） | **code=40321**（A11） |
| T-C04 | admin 新增一个无引用分类再删除 → 再查 list | 删除 code=0、deleteTime 非空、list 不含 |
| T-C05 | 学生 token 调 `/activityCategory/add`、`/activity/audit`、`/activity/admin/list/page`、`/activity/recount` | **code=40101**（A5）；不带 token → 40100 |
| T-A01 | 学生注册/登录（若库中无第二学生，用 `/user/register` 创建 `r2stu01`，口令 ≥8 位，仅本地库）→ `/activity/add` 合法活动（startTime=当前+约 75s，endTime=+约 150s） | code=0 返回 id；SQL 核对 status=0、organizerId=学生、current=0 |
| T-A02 | 另一学生 `r2stu02` 对该 id 调 edit/delete/cancel/statistics | 全部 **40310**（A4/G3-4），且顺序上先于状态判断 |
| T-A03 | 学生本人对 status=0 活动尝试 audit（越权已在 T-C05 覆盖）；admin 驳回缺 remark | 40101；缺 remark → 40000 |
| T-A04 | admin 驳回一个活动（带 remark）→ SQL status=4、审核三字段；学生编辑该活动（改标题/时间）→ status 回 0 | 全链路符合 D-3 |
| T-A05 | admin 审核通过 T-A01 活动 → status=1；`notification` 出现 audit 记录（`bizId=活动id`） | G3-2 + 通知落库 |
| T-A06 | 等待 Job（≤120s，cron 每分钟）轮询 `SELECT status` 与应用日志 | 观察到 1→2，endTime 后 2→3（G3-3）；重复轮次无异常 |
| T-A07 | admin `POST /activity/recount {id}` | code=0，data=0（sign_up 空表）；SQL currentParticipants=0 |
| T-A08 | `GET /activity/statistics?id=`（owner/admin） | 结构含各计数字段，全 0；非 owner 40310 |
| T-A09 | 公开分页：构造 status=0/4/5/2/3 各一（可复用 T-A04 与流转后活动） | `/list/page/vo` 仅返回 status=1（D-4 默认）；`/my/...` 能看到自己全部状态；admin 分页全量 |
| T-A10 | 编辑冻结：对 status=2/3 活动改 startTime 或 maxParticipants → 40311；仅改 description → code=0（D-3 甲口径） | 字段级闸门 |
| T-A11 | 时间/名额/学分校验：start≥end、maxParticipants=-1、credit=100、categoryId 停用/不存在 | 均 40000 且中文信息明确 |
| T-A12 | `/activity/cancel` 对 status=1 活动 | 1→5；通知写入；非 owner 40310；对已取消活动再取消→40311 |

> 所有测试数据统一 `R2`/`r2` 前缀（标题 `R2-G3-...`、code `r2cat...`、账号 `r2stu...`），build 末尾通过删除接口做逻辑清理（活动/分类），不做物理 DELETE、不执行 `create_table.sql`。

### 7.3 数据对账（根 `plan.md` §5.2 SQL，build 执行并记录）

```sql
-- 名额一致性（R2 无报名，预期 0 差异）
SELECT a.id, a.currentParticipants AS cur,
       COALESCE(SUM(CASE WHEN s.status IN (0,1,3) THEN 1 ELSE 0 END),0) AS realCnt
FROM activity a LEFT JOIN activity_sign_up s
  ON s.activityId = a.id AND s.deleteTime IS NULL
WHERE a.deleteTime IS NULL
GROUP BY a.id, a.currentParticipants
HAVING a.currentParticipants <> realCnt;
-- 期望：Empty set

-- 分类引用与逻辑删除核对
SELECT c.id, c.categoryCode, c.deleteTime,
       (SELECT COUNT(1) FROM activity a WHERE a.categoryId=c.id AND a.deleteTime IS NULL) AS used
FROM activity_category c ORDER BY c.id;

-- 通知触发核对
SELECT id,user_id,notifyType,bizType,bizId,isRead,createTime
FROM notification WHERE bizType='activity' ORDER BY id DESC LIMIT 20;
```

### 7.4 残留与合规检索（G3 收尾，全部 0 命中或符合白名单）

1. 新增 DTO 中检索 `currentParticipants|version|auditUserId|organizerId|status`：Add/Edit DTO **0 命中**（Query/Audit 等除外，逐一说明）。
2. 新增主代码中检索 `setCurrentParticipants`：仅允许出现在 `ActivityServiceImpl.addActivity`（置 0）；recount 走 XML。
3. 新增代码检索 `isDelete|ASSIGN_ID|DigestUtils|userPassword`：0 命中（B8；密码相关仅复用现有 UserService）。
4. 全仓检索 `sessionKey|session_key` 不得出现在 R2 新增文件（B6）。
5. `@Scheduled` 仅出现在 `job/ActivityStatusJob`；`@Transactional` 不出现在 Job 类。
6. 不新增 `pom.xml` 依赖；不新增 yml 明文凭据（新增 cron 配置只能有非敏感默认值）。
7. `git status --short` 改动文件清单与 §6.1/§6.2 一致，无意外文件（尤其无 `target/r2-*.json`、cookie、日志被跟踪）。

---

## 8. 风险与对策

| 风险 | 等级 | 对策 |
| --- | --- | --- |
| **RK-01** 误执行 `sql/create_table.sql`（含 `DROP TABLE IF EXISTS` 9 张表）造成数据毁灭 | 高 | R2 全程禁止执行该脚本；只通过接口与 SELECT/单条 UPDATE 验证；任何造数用显式 `INSERT`/`UPDATE ... WHERE id=` 且先 SELECT 确认；D-1 增量 DDL 必须用户批准 + A9 备份 |
| **RK-04** 实体与库结构漂移（历史上 user 表列顺序/字段有过差异，TD-07） | 中 | T1 对 `activity`、`activity_category`、`notification`、`activity_sign_up` 逐表 `SELECT * LIMIT 1` 与实体比对，并执行 `SELECT NOW()` 核对时区；发现漂移先记录、提方案，不擅自改实体/表 |
| **RK-07** 定时任务多实例重复执行 / 重复流转 | 中 | 状态条件更新天然幂等；单批 LIMIT 200；单条异常隔离；多实例分布式锁列入 R9 评估，本期不引入中间件 |
| 种子活动 id=1 启动即被 Job 终结，导致误判"Job 有 bug" | 低 | §2.2 已记录；G3 中间态用新建未来时间活动验证；build 附 id=1 流转前后状态作为 Job 真实生效的旁证 |
| 编辑用全实体 `updateById` 覆盖并发名额（R3 后成真实丢数） | 高（R3 视角） | R2 即采用白名单 UpdateWrapper + version 条件（§5.4），并在代码注释说明原因；build 用残留检索防回退 |
| `maxParticipants=0`（不限名额）与 R3 既有 `increaseParticipants` SQL 可能不兼容 | 中（R3） | R2 不改该 SQL；task 期只读复核其 WHERE 条件，若为 `currentParticipants < maxParticipants` 则 0 名额永远无法报名，记入 R3 plan 作为首发修复项（支持 `maxParticipants=0` 语义），并在本 plan §9 交接 |
| 通知与主事务一致性（通知失败拖垮审核 / 主事务回滚但通知已发） | 中 | afterCommit + 独立 try-catch；R2 不做消息表/重试（M7/R6 再评估）；通知表写入失败仅日志 |
| 时间边界/时区不一致（JVM 与 MySQL `NOW()`） | 中 | T1 核对 `SELECT NOW()` 与 PowerShell `Get-Date`；统一 `yyyy-MM-dd HH:mm:ss`；G3 活动时间留足 75s 余量避开 cron 整点与秒级误差 |
| 本机 Redis 已停止导致登录/Token 接口 50000（R1 行为：不降级放行） | 中 | 验证前后台启动 redis-server 并 PING；若 Redis 无法启动，接口用例无法走 token，需先修复环境，不得为此改回 session-only |
| 8101 端口被旧应用占用、旧 jar 不含新代码 | 中 | 启动前查端口与 java 进程；用 `mvnw package` 新产物启动；build 记录启动命令与日志路径（`target/r2-app.log`） |
| PowerShell/curl 传 JSON 引号被破坏、中文乱码 | 低 | 一律 `--data-binary "@target/r2-*.json"`（UTF-8 无 BOM）；响应 JSON 中文以数据库/响应体为准，控制台日志乱码不影响结论（R0 已记录） |
| 测试数据污染或误删种子 | 中 | `R2/r2` 前缀隔离；只删自己创建的逻辑行；删除/更新 SQL 必须带主键与 `deleteTime IS NULL` 条件；不物理删除种子 id=1/2 与 5 个分类 |
| 范围蔓延（提前实现报名/通知查询/顺手重构配置） | 中 | §1.3 负面清单 + task 评审；TD-12 默认推迟（D-5）；发现契约缺口先记录并请示，不自行扩范围 |
| A9 无备份期间发生误操作（TD-13） | 中 | 严格执行 RK-01；所有写操作经应用接口（带鉴权与逻辑删除），不做库内批量 DML；如用户要求 D-1 DDL 则先解决备份 |

---

## 9. 对后续阶段的交接备忘（R3 输入，不在本轮实施）

1. **名额 SQL 兼容 `0=不限`**：R3 开工先读 `ActivityMapper.xml#increaseParticipants`，确认其条件是否允许 `maxParticipants=0`；若不允许，R3 首个工作包按 B3 单条条件 UPDATE 修订（例如 `(maxParticipants = 0 OR currentParticipants < maxParticipants)`），并保持减少名额的条件更新。
2. **报名唯一键与"取消后重报"**：`activity_sign_up` 唯一键为 `(activityId,userId,deleteTime)`；取消报名后重报必须**复用原记录 UPDATE `deleteTime=NULL` 与状态**，禁止直接 INSERT（项目记忆中的已确认陷阱）。
3. **R2 已预置的报名域只读用法**：`ActivityServiceImpl` 的统计/删除检查会注入 `ActivitySignUpMapper`；R3 在此 Mapper/Service 上扩展，不另起重复的数据访问层。
4. **`ActivityVO.registered` 与分页批量填充**：R2 仅详情实时计算；R3 报名列表/活动分页需要批量填充当前用户报名状态，避免 N+1。
5. **通知触发点扩展**：R2 的 `NotificationService.send/sendBatch` 与 `notifyType` 字面量（audit/activity）可直接复用于 R3 的 `signUp` 类型与报名审核通知；R6 再做 `/notification/**` 六个接口与已读/未读数。
6. **状态口径沿用**：C8 有效报名 `status IN (0,1,3)`（待审占名额、通过、已签到）将作为 R3 名额对账与 R5 学分发放的共同口径，若 R3 调整"待审是否占名额"策略（契约 §5.2.4 已定"先占"），需同步 recount SQL 与本 plan。
7. **R3 plan 启动前置**：R2 build 完成、根 `plan.md` 回写、G3 证据齐备后，取新时间戳编写 `doc/2026-12-17/R3-sign-up-<HH-mm-ss>-plan.md`（或次日目录），仍走 plan→task→build。

---

## 10. Plan 自检（对应经验：需求—数据—接口—权限—验收闭合）

- [x] 覆盖 M2 全部 5 个、M3 全部 11 个接口（§4），与 `plan-backend.md` §5.2.2/§5.2.3 路径/方法/鉴权/出入参逐行对齐。
- [x] 每个用例可追溯到表与读写动作（§3 矩阵），每个写操作有实体/Mapper 落点（§6）。
- [x] 权限矩阵闭合：匿名 / 登录 / 本人(owner) / 管理员 四档，明确 40100/40101/40310/40311/40321 使用场景。
- [x] G3 四条门禁 + 固定四步 + 残留检索均有可观察证据（§1.2、§7）。
- [x] 事实与设计分离：§2 全部来自本次文件/数据库/Git 实测；§5/§6 为待批准设计，未把规划写成既有事实。
- [x] 硬约束 B1–B9 逐条对照：不改包名/表结构；名额主 SQL 不在 R2 改；不引 validation/新依赖；逻辑删除/AUTO/BCrypt 沿用；不跳过门禁。
- [x] 冲突与歧义（D-1～D-5、A12 适用范围、公开列表口径、编辑冻结粒度、IdRequest 提前）显性化并给出默认方案与偏离路径，不私下改契约。
- [x] 本轮**仅创建本 plan 文档**；未编写 task/build、未改代码、未回写根 plan.md、未提交 Git，符合 plan-mode 批准前不实施的要求。

---

**请评审本 plan，重点确认 §0 的 D-0～D-5 六个决策点。批准后我将按同一前缀 `R2-category-and-activity-08-52-31` 编写 `-task.md`（可勾选任务拆解），随后进入编码与 `-build.md` 验证回写。**
