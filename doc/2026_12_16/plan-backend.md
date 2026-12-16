# 校园活动服务平台 · 后端开发实施计划（plan.md）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | v1.0 |
| 适用工程 | `d:\Code\campus-activity-service-platform` |
| 输入依据 | `sql/create_table.sql`（9 张表 DDL）、`README.md`（模板说明）、`src/main`（现有代码） |
| 目标 | 在**不改动数据库结构、不推翻现有分层架构**的前提下，把「帖子社区模板」演进为「校园活动服务平台」后端 |
| 约束 | Spring Boot 2.7.2 + JDK 1.8；包名保持 `com.yupi.springbootinit`；沿用模板的 Controller/Service/Mapper/VO/DTO 分层与统一响应、全局异常、AOP 鉴权机制 |

---

## 1. 现状盘点

### 1.1 技术栈（以 `pom.xml` 为准）

| 能力 | 选型 | 版本 | 当前状态 |
| --- | --- | --- | --- |
| 基础框架 | Spring Boot | 2.7.2 | 已启用 |
| Web | spring-boot-starter-web | 继承 | 已启用 |
| AOP | spring-boot-starter-aop | 继承 | 已启用（`LogInterceptor`、`AuthInterceptor`） |
| ORM | MyBatis-Plus | 3.5.2 | 已启用（仅注册了分页插件） |
| 数据库 | MySQL 8.0 + mysql-connector-java | 继承 | 已配置 `casp_db` |
| 定时任务 | `@EnableScheduling` | 继承 | 已启用（仅用于 ES 同步，需改造用途） |
| 接口文档 | knife4j-openapi2 | 4.4.0 | 已启用，扫描 `controller` 包 |
| 工具库 | Hutool / commons-lang3 / Lombok | 5.8.8 / 继承 / 继承 | 已启用 |
| 对象存储 | 腾讯云 COS | 5.6.89 | 已启用（`CosManager`、`FileController`） |
| Excel | EasyExcel | 3.1.1 | 依赖就绪，无业务导出 |
| Redis / Spring Session | spring-session-data-redis | 继承 | **未启用**（`MainApplication` 中 `exclude = RedisAutoConfiguration`，session 为内存态） |
| Elasticsearch | spring-boot-starter-data-elasticsearch | 继承 | **待移除**（服务对象 `post` 表已不存在） |
| 微信公众号 | wx-java-mp-spring-boot-starter | 4.4.0 | 保留但不参与主流程 |
| 参数校验 | 无 `spring-boot-starter-validation` | — | **手写校验**（`if` + `ThrowUtils`），本计划沿用 |

### 1.2 现有分层与目录

```
src/main/java/com/yupi/springbootinit
├── MainApplication.java          # 启动类（exclude RedisAutoConfiguration）
├── annotation/AuthCheck.java     # 角色校验注解
├── aop/AuthInterceptor.java      # 角色校验切面
├── aop/LogInterceptor.java       # controller.*.* 请求日志切面
├── common/                       # BaseResponse / ErrorCode / ResultUtils / PageRequest / DeleteRequest
├── config/                       # CorsConfig / JsonConfig / MyBatisPlusConfig / CosClientConfig / WxOpenConfig
├── constant/                     # CommonConstant / FileConstant / UserConstant
├── controller/                   # User / Post / PostFavour / PostThumb / File / WxMp
├── esdao/  job/                  # 帖子 ES 同步（须移除）
├── exception/                    # BusinessException / GlobalExceptionHandler / ThrowUtils
├── generate/CodeGenerator.java   # FreeMarker 代码生成器
├── manager/CosManager.java       # COS 上传封装
├── mapper/                       # MP Mapper 接口
├── model/{dto,entity,enums,vo}
├── service/{,impl}
├── utils/                        # NetUtils / SpringContextUtils / SqlUtils
└── wxmp/                         # 公众号消息路由（保留）
```

约定要点（必须延续）：
- Controller 只做「参数空判断 → DTO 转 Entity → 调 Service → 包 `ResultUtils.success`」，不写业务判断。
- 业务校验落在 `Service#validXxx(entity, add)`；异常统一 `throw new BusinessException(ErrorCode.X, "提示")` 或 `ThrowUtils.throwIf`。
- 查询条件统一由 `Service#getQueryWrapper(QueryRequest)` 拼装，`SqlUtils.validSortField` 过滤排序字段。
- 列表统一双接口：`/list/page`（返回 Entity，仅管理员）+ `/list/page/vo`（返回 VO，对外）。
- 分页对外接口一律 `ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR)`。
- `JsonConfig` 已把 `Long`/`long` 序列化为字符串（防前端精度丢失），新增接口必须继续返回 `Long` 型 id。
- `map-underscore-to-camel-case: false` 已关闭，因此**数据库列名必须与 Java 字段同名驼峰**（当前 DDL 已符合）。

### 1.3 现有资产处置清单

| 资产 | 处置 | 说明 |
| --- | --- | --- |
| `common/*`、`exception/*`、`annotation/AuthCheck`、`aop/*`、`utils/*`、`config/CorsConfig`、`config/JsonConfig` | **保留** | 通用能力，无需改动 |
| `controller/UserController`、`service/UserService(Impl)`、`model/dto/user/*`、`model/vo/*` | **改造** | 字段与 `user` 表对齐、密码算法换 BCrypt、登录态与角色逻辑沿用 |
| `model/entity/User` | **重写** | 删除 `unionId`/`mpOpenId`/`isDelete`，补 `studentNo`/`userCollege`/`userClass`/`userPhone`/`deleteTime`，`IdType.ASSIGN_ID` → `AUTO` |
| `config/MyBatisPlusConfig` | **扩展** | 逻辑删除全局配置 + 乐观锁插件 + 自定义 SQL 支持 |
| `config/JsonConfig` | **扩展** | 补 `Date` 序列化格式（`yyyy-MM-dd HH:mm:ss`）与 `LocalDateTime` 支持 |
| `manager/CosManager`、`controller/FileController`、`model/enums/FileUploadBizEnum` | **保留并扩展** | 新增 `activity_cover`、`activity_feedback` 业务类型 |
| `service/Post*`、`controller/Post*`、`mapper/Post*`、`model/*/post*`、`esdao/`、`job/`、`model/dto/post/PostEsDTO` | **删除** | 对应 `post`/`post_thumb`/`post_favour` 表已从库中移除，保留即为死代码 |
| `src/test/**/Post*Test.java` | **删除** | 依赖已删除的实体 |
| `wxmp/*`、`config/WxOpenConfig` | **保留，不接入主流程** | 招聘/登录扩展预留；若最终不做微信生态，可在 M9 统一摘除 |
| `generate/CodeGenerator` + `resources/templates/*.ftl` | **保留** | 作为新模块代码骨架来源（需按本计划 3.4 节调整模板中的 `userId` 假设） |
| `README.md` | **保留** | 不随本计划改写 |

---

## 2. 数据库设计梳理

### 2.1 表清单总览

| # | 表名 | 中文名 | 主键 | 逻辑删除 | 唯一键 | 核心用途 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | `user` | 用户 | `id` BIGINT AI | `deleteTime` | `uk_userAccount(userAccount)` | 学生/管理员账号、身份资料 |
| 2 | `activity_category` | 活动分类字典 | `id` | `deleteTime` | `uk_categoryCode(categoryCode)` | 讲座/文艺/体育/志愿/竞赛 |
| 3 | `activity` | 活动 | `id` | `deleteTime` | 无 | 活动主体 + 审核 + 名额 + 状态机 |
| 4 | `activity_sign_up` | 报名 | `id` | `deleteTime` | `uk_activity_user(activityId,userId,deleteTime)` | 报名与报名审核 |
| 5 | `activity_check_in` | 签到 | `id` | `deleteTime` | `uk_activity_user(activityId,userId,deleteTime)` | 签到、补签、爽约判定依据 |
| 6 | `student_credit_record` | 学分/综测记录 | `id` | `deleteTime` | `uk_user_activity_credit(userId,activityId,creditType,deleteTime)` | 第二课堂成绩单 |
| 7 | `notification` | 站内通知 | `id` | `deleteTime` | 无 | 审核/改期/取消/报名结果提醒 |
| 8 | `activity_feedback` | 活动评价 | `id` | `deleteTime` | `uk_activity_user_feedback(activityId,userId,deleteTime)` | 评分、感想、照片 |
| 9 | `operation_log` | 操作日志 | `id` | **无**（仅追加） | 无 | 审计与排障 |

全局约定：`createTime`/`updateTime` 由数据库默认值与 `ON UPDATE` 自动维护；`deleteTime IS NULL` 表示有效记录；**不建物理外键**，关联关系由应用层与索引保证。

### 2.2 逐表字段与业务约束

#### 2.2.1 `user` 用户

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id` | bigint | N | AI | 主键，关联其他表 `userId` |
| `userAccount` | varchar(64) | N | — | 登录账号（学号/工号），**全局唯一** |
| `userPassword` | varchar(100) | N | — | BCrypt 密文（约 60 字符），禁止 MD5 新写入 |
| `userAvatar` | varchar(512) | Y | NULL | 头像 URL（COS） |
| `userProfile` | varchar(512) | Y | NULL | 简介 |
| `userRole` | varchar(16) | N | `user` | 仅 `user`/`admin`/`ban`，应用层白名单校验 |
| `studentNo` | varchar(32) | Y | NULL | 学号（原 `userId` 更名）。仅建普通索引，**唯一性由业务层在有效记录内保证** |
| `userName` | varchar(64) | Y | NULL | **姓名**（模板原语义为昵称，须纠正） |
| `userCollege` | varchar(64) | Y | NULL | 学院 |
| `userClass` | varchar(64) | Y | NULL | 班级 |
| `userPhone` | varchar(20) | Y | NULL | 联系电话 |
| `createTime`/`updateTime` | datetime | N | 自动 | 审计字段 |
| `deleteTime` | datetime | Y | NULL | 逻辑删除时间 |

> 与模板的关键差异：模板 `User` 还含 `unionId`、`mpOpenId`、`isDelete`，这些列在新库中**不存在**，直接沿用会在每次查询报 `Unknown column`。

#### 2.2.2 `activity_category` 分类字典

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id` | bigint | N | AI | 分类 id，被 `activity.categoryId` 引用 |
| `categoryName` | varchar(64) | N | — | 展示名（讲座/文艺/体育/志愿服务/竞赛） |
| `categoryCode` | varchar(32) | N | — | 英文编码，**唯一**，供程序判断 |
| `sort` | int | N | 0 | 升序展示 |
| `status` | tinyint | N | 1 | 1 启用 / 0 停用；停用后不可被新活动选用，历史活动不受影响 |
| 审计+逻辑删除 | — | — | — | 同全局约定 |

#### 2.2.3 `activity` 活动

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id` | bigint | N | AI | — |
| `activityTitle` | varchar(256) | N | — | 标题，创建必填 |
| `activityDesc` | text | Y | — | 富文本/纯文本详情 |
| `categoryId` | bigint | Y | NULL | → `activity_category.id`；写入前须校验分类存在且 `status=1` |
| `coverImage` | varchar(512) | Y | NULL | 封面 URL |
| `location` | varchar(256) | Y | NULL | 地点 |
| `organizerId` | bigint | Y | NULL | → `user.id`，**行级权限判定依据** |
| `organizerName` | varchar(64) | Y | NULL | 姓名快照（不回填） |
| `maxParticipants` | int | N | 0 | 人数上限，**0 = 不限** |
| `currentParticipants` | int | N | 0 | 当前有效报名数，仅由「报名/取消」的条件更新维护，禁止业务代码直接 `set` |
| `version` | int | N | 0 | 乐观锁版本，名额扣减时 `version = version + 1` |
| `signUpStartTime`/`signUpEndTime` | datetime | Y | NULL | 报名窗口；NULL 视为不限制 |
| `startTime`/`endTime` | datetime | Y | NULL | 活动时间；`endTime` 是爽约判定与评价开放的基准 |
| `credit` | decimal(5,2) | Y | 0.00 | 本活动可获学分，发放时写入 `student_credit_record.credit` |
| `needAudit` | tinyint | N | 0 | 0 直接报名 / 1 需组织者审核 |
| `status` | tinyint | N | 0 | 0 待审核 / 1 已通过 / 2 进行中 / 3 已结束 / 4 已驳回 / 5 已取消 |
| `auditUserId`/`auditTime`/`auditRemark` | bigint/datetime/varchar(512) | Y | NULL | 审核留痕，驳回时 `auditRemark` 必填 |
| 审计+逻辑删除 | — | — | — | 同全局约定 |

索引：`idx_organizerId`、`idx_categoryId`、`idx_status`、`idx_startTime`、`idx_cat_status_start(categoryId,status,startTime)`。对外列表查询应尽量落在 `idx_cat_status_start` 上（分类 + 状态 + 时间范围）。

业务约束：
1. `maxParticipants > 0` 时，`currentParticipants ≤ maxParticipants` 必须由原子 SQL 保证。
2. `signUpStartTime < signUpEndTime`、`startTime < endTime`（若均非空）。
3. `status` 只能按状态机流转（见 2.4）。
4. 报名/签到产生的数据不得因活动逻辑删除而级联删除，仅停止对外展示。

#### 2.2.4 `activity_sign_up` 报名

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id` | bigint | N | AI | — |
| `activityId` | bigint | N | — | → `activity.id` |
| `userId` | bigint | N | — | → `user.id` |
| `studentNo`/`userName`/`userCollege`/`userClass` | varchar | Y | NULL | **报名时刻快照**，`user` 资料变更**不得回填** |
| `signUpTime` | datetime | N | now | 报名/重新报名时间 |
| `status` | tinyint | N | 1 | 0 待审核 / 1 已通过 / 2 已取消 / 3 已签到 / 4 未签到(爽约) / 5 报名驳回 |
| `auditUserId`/`auditTime`/`auditRemark` | — | Y | NULL | 报名审核留痕 |
| `remark` | varchar(512) | Y | NULL | 报名留言 |
| 审计+逻辑删除 | — | — | — | 同全局约定 |

关键约束（**决定实现方式，务必遵守**）：
- 唯一键包含 `deleteTime`，而 `deleteTime` 在"取消报名"时**仍为 NULL**。因此「取消后重新报名」若直接 `INSERT` 必然撞唯一键。**正确做法：按 `(activityId, userId)` 查有效记录，存在则 `UPDATE` 刷新 `status/signUpTime/快照`，不存在才 `INSERT`。逻辑删除只用于"数据纠错"，不作为业务取消手段。**
- 并发下同一用户重复提交由唯一键兜底，捕获 `DuplicateKeyException` 转 `重复报名` 业务异常。

#### 2.2.5 `activity_check_in` 签到

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id` | bigint | N | AI | — |
| `activityId`/`userId` | bigint | N | — | 唯一键 `(activityId,userId,deleteTime)`，同活动同人仅一条有效签到 |
| `signUpId` | bigint | Y | NULL | → `activity_sign_up.id`，签到成功时回写或关联 |
| `studentNo`/`userName` | varchar | Y | NULL | 签到快照 |
| `checkInTime` | datetime | N | now | 签到时间 |
| `checkInType` | tinyint | N | 1 | 1 扫码 / 2 手动 / 3 定位 / 4 管理员补签 |
| `checkInCode` | varchar(128) | Y | NULL | 本次校验使用的签到码（审计用） |
| `location` | varchar(256) | Y | NULL | 地点/经纬度 |
| `ipAddress` | varchar(64) | Y | NULL | 客户端 IP（`NetUtils` 可取） |
| `status` | tinyint | N | 1 | 1 正常 / 2 迟到 / 3 补签 / 4 无效 |
| 审计+逻辑删除 | — | — | — | 同全局约定 |

业务约束：签到前必须存在 `activity_sign_up.status = 1`（或已签到）的记录；签到成功后同步把报名记录置为 `status = 3`。

#### 2.2.6 `student_credit_record` 学分记录

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id` | bigint | N | AI | — |
| `userId`/`activityId` | bigint | N | — | 关联用户与来源活动 |
| `studentNo`/`userName` | varchar | Y | NULL | 快照 |
| `credit` | decimal(5,2) | N | 0.00 | 本次获得分值 |
| `creditType` | varchar(32) | N | `second_class` | `second_class`/`comprehensive`/`volunteer` |
| `acquireTime` | datetime | N | now | 获得时间 |
| `remark` | varchar(512) | Y | NULL | 发放备注 |
| 审计+逻辑删除 | — | — | — | 同全局约定 |

业务约束：唯一键 `(userId, activityId, creditType, deleteTime)` ⇒ **同一活动同一类型只发一次**；批量发放必须逐条 `INSERT` 并捕获 `DuplicateKeyException`（或 `INSERT IGNORE` 等价语义），保证幂等且不中断整批。

#### 2.2.7 `notification` 通知

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id`/`userId` | bigint | N | — | 接收人 |
| `title` | varchar(256) | N | — | 标题，创建必填 |
| `content` | varchar(1024) | Y | NULL | 正文 |
| `notifyType` | varchar(32) | N | `system` | `system`/`activity`/`audit`/`signUp` |
| `bizType`/`bizId` | varchar(32)/bigint | Y | NULL | 业务回链（activity/signUp/checkin） |
| `isRead` | tinyint | N | 0 | 0 未读 / 1 已读 |
| `readTime` | datetime | Y | NULL | 阅读时间 |
| `createTime`/`deleteTime` | datetime | — | — | 无 `updateTime`，实体不要声明该字段 |

索引 `idx_user_read(userId,isRead)` 支撑未读角标；`idx_createTime` 支撑倒序分页。

#### 2.2.8 `activity_feedback` 评价

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id`/`activityId`/`userId` | bigint | N | — | 主体 |
| `studentNo`/`userName` | varchar | Y | NULL | 快照 |
| `score` | tinyint | Y | NULL | 1–5 星，越界拒绝 |
| `content` | varchar(1024) | Y | NULL | 感想 |
| `images` | varchar(1024) | Y | NULL | 多图 URL 逗号分隔（≤ 1KB，落库前校验总长） |
| 审计+逻辑删除 | — | — | — | 同全局约定 |

业务约束：仅活动已结束（`status=3` 或 `endTime < now`）且本人报名有效时可提交；重复提交走 `UPDATE` 覆写（唯一键同 2.2.4 的坑）。

#### 2.2.9 `operation_log` 操作日志

| 字段 | 类型 | 空 | 默认 | 约束/说明 |
| --- | --- | --- | --- | --- |
| `id` | bigint | N | AI | — |
| `userId`/`userName` | bigint/varchar | Y | NULL | 操作人；匿名可为空 |
| `operationType` | varchar(32) | N | — | CREATE/UPDATE/DELETE/LOGIN/LOGOUT/EXPORT/AUDIT |
| `module` | varchar(64) | Y | NULL | user/activity/signup/checkin/credit/feedback |
| `targetId` | varchar(100) | Y | NULL | 操作对象 id（字符串，兼容非 bigint 主键） |
| `description` | varchar(512) | Y | NULL | 描述 |
| `requestMethod`/`requestUrl` | varchar | Y | NULL | HTTP 元信息 |
| `requestParam` | text | Y | — | 参数，**必须脱敏**（密码、token 不落库） |
| `ipAddress` | varchar(64) | Y | NULL | — |
| `status` | tinyint | N | 1 | 1 成功 / 0 失败 |
| `errorMsg` | varchar(1024) | Y | NULL | 异常摘要（截断） |
| `costTime` | bigint | Y | 0 | 毫秒 |
| `operationTime`/`createTime` | datetime | N | now | 只追加，不更新不删除 |

### 2.3 实体关系

```mermaid
erDiagram
    user ||--o{ activity : "organizerId 发起"
    user ||--o{ activity : "auditUserId 审核"
    activity_category ||--o{ activity : "categoryId"
    activity ||--o{ activity_sign_up : "activityId"
    user ||--o{ activity_sign_up : "userId"
    activity_sign_up ||--o| activity_check_in : "signUpId"
    activity ||--o{ activity_check_in : "activityId"
    activity ||--o{ student_credit_record : "activityId"
    user ||--o{ student_credit_record : "userId"
    activity ||--o{ activity_feedback : "activityId"
    user ||--o{ activity_feedback : "userId"
    user ||--o{ notification : "userId"
    user ||--o{ operation_log : "userId"
```

关键链路：`活动(1) → 报名(N) → 签到(0..1) → 学分(0..N, 按类型)`，评价挂在"活动 + 用户"上，不强制依赖签到。

### 2.4 状态机

**活动 `activity.status`**

```
0 待审核 ──审核通过──> 1 已通过 ──到达 startTime──> 2 进行中 ──到达 endTime──> 3 已结束
   │                      │                              │
   └──审核驳回──> 4 已驳回  └────── 发起人取消 ──────────┴──> 5 已取消
```
- 仅 `0` 可被审核；仅 `1` 可被取消；`2/3` 不可取消（如需终止，另行定义"提前结束"扩展，不在本期）。
- 仅 `1`（且报名窗口有效）允许报名。
- `admin` 自建活动可直接落 `1`（跳过审核），非管理员一律从 `0` 起始。

**报名 `activity_sign_up.status`**

```
0 待审核 ─组织者通过─> 1 已报名 ─签到─> 3 已签到
   │                    │
   ├─组织者驳回─> 5      └─活动结束未签到─> 4 爽约
   └────────────────> 2 已取消（本人/组织者）
```
- `needAudit=0` 的活动创建即 `1`；`needAudit=1` 为 `0`。
- `0`/`1` 允许本人取消 → `2`；取消需回补名额。
- `4` 爽约由定时任务在 `endTime` 后批量置位，`3` 与 `4` 互斥。

**签到 `activity_check_in.status`**：1 正常 / 2 迟到（`checkInTime > startTime + 容忍窗口`）/ 3 补签 / 4 无效（管理端作废）。

### 2.5 数据一致性与并发要求（实现红线）

| 编号 | 场景 | 要求 |
| --- | --- | --- |
| C1 | 抢名额 | 必须用单条条件更新扣减，禁止"先 select 再 set"：<br>`UPDATE activity SET currentParticipants=currentParticipants+1, version=version+1, updateTime=NOW() WHERE id=? AND deleteTime IS NULL AND status=1 AND (maxParticipants=0 OR currentParticipants<maxParticipants)`；影响行数 0 ⇒ 名额已满/状态非法 |
| C2 | 取消报名 | `currentParticipants > 0` 才允许 `-1`，防止扣成负数 |
| C3 | 报名落库 | `sign_up` 写入 + 名额扣减 + 通知写入必须在同一个 `@Transactional(rollbackFor = Exception.class)` 内 |
| C4 | 重复报名 | 唯一键兜底 + `DuplicateKeyException` 转业务异常；**取消后重报走 UPDATE** |
| C5 | 学分幂等 | 唯一键 `(userId, activityId, creditType, deleteTime)`；批量发放逐条容错 |
| C6 | 逻辑删除 | 全局配置 `deleteTime`（`now()`/`null`），业务层不得手工拼 `isDelete` |
| C7 | 快照字段 | `sign_up`/`check_in`/`credit`/`feedback` 的快照列只在写入时赋值，任何 `User` 更新都不许反写 |
| C8 | 计数校验 | `currentParticipants` 应可被 `COUNT(sign_up WHERE status IN (0,1,3) AND deleteTime IS NULL)` 对账，提供管理端"重算"接口兜底 |
| C9 | 签到码 | 采用无状态时间片 HMAC（见 M4），允许多实例部署，不依赖 Redis |
| C10 | 日志不删 | `operation_log` 不参与逻辑删除，不提供删除接口 |

---

## 3. 模板与数据库的差距分析（P0 必改项）

| 编号 | 冲突点 | 现状 | 目标方案 | 影响文件 |
| --- | --- | --- | --- | --- |
| G1 | 逻辑删除字段 | `User/Post` 用 `@TableLogic Integer isDelete`；`application.yml` 全局 `logic-delete-field: isDelete`、值 `1/0` | 实体改 `Date deleteTime` + `@TableLogic(value = "null", delval = "now()")`（注解值原样拼入 SQL，最稳妥）；yml 同步改 `logic-delete-field: deleteTime`、`logic-delete-value: "now()"`、`logic-not-delete-value: "null"`。目标 SQL：查询条件 `deleteTime IS NULL`，删除为 `SET deleteTime = now()`。项目已开 `log-impl: StdOutImpl`，**实施后必须对照控制台 SQL 验证这两种语句确实生成**，若被包成字符串字面量（`'now()'`）则改用注解方式 | `application.yml`、全部实体 |
| G2 | 主键策略 | `@TableId(type = IdType.ASSIGN_ID)`（雪花） | 全部改 `IdType.AUTO`，与 `AUTO_INCREMENT` 一致；否则插入的雪花 id 会让 `AUTO_INCREMENT` 追赶巨大值 | 全部实体 |
| G3 | User 字段 | 含 `unionId`/`mpOpenId`，缺 `studentNo`/`userCollege`/`userClass`/`userPhone` | 按 2.2.1 重写实体；`UserVO`/`LoginUserVO`/`UserQueryRequest` 同步调整 | `model/entity/User`、`vo/*`、`dto/user/*` |
| G4 | 密码算法 | `DigestUtils.md5DigestAsHex(SALT + pwd)`；`UserServiceImpl.SALT`；库里种子是 MD5 | 引入 `spring-security-crypto`，用 `BCryptPasswordEncoder`；实现"登录时识别 32 位 MD5 旧密文 → 校验通过后自动升级为 BCrypt" | `pom.xml`、`UserServiceImpl`、`UserController`（add 默认密码处） |
| G5 | 死代码表 | `Post/PostThumb/PostFavour` 全链路 + ES + 定时同步 | 整体删除（`post` 表已不存在，任何调用都会 500） | 见 1.3 清单 |
| G6 | 日期序列化 | `JsonConfig` 只处理 Long；`Date` 默认序列化为时间戳 | 追加 `SimpleModule` 的 `Date` 序列化器/反序列化器（`yyyy-MM-dd HH:mm:ss`，`GMT+8`），或统一在 yml 配 `spring.jackson`。二选一，避免重复配置 | `config/JsonConfig` 或 `application.yml` |
| G7 | 乐观锁插件 | 未注册 `OptimisticLockerInnerInterceptor` | 注册插件（为 `@Version` 预留）；**名额扣减仍以 C1 的条件更新为准**，不依赖 `updateById` | `config/MyBatisPlusConfig` |
| G8 | 枚举缺失 | 无活动/报名/签到状态枚举，代码里会散落魔法数字 | 新增 `ActivityStatusEnum`、`SignUpStatusEnum`、`CheckInStatusEnum`、`CheckInTypeEnum`、`NotifyTypeEnum`、`CreditTypeEnum`，并提供 `getEnumByValue`（沿用 `UserRoleEnum` 写法） | `model/enums` |
| G9 | 错误码不足 | 仅 8 个通用码 | 扩展业务错误码（见 5.4），全部落在 4xxxx/5xxxx 段 | `common/ErrorCode` |
| G10 | 文件业务类型 | 仅 `user_avatar` | 新增 `activity_cover`、`activity_feedback`，同步 `FileConstant` 路径规则 | `model/enums/FileUploadBizEnum` |
| G11 | 代码生成模板 | `TemplateController.ftl` 假设实体有 `userId` 字段、`oldXxx.getUserId()` | 使用生成器时必须手工改：`activity` 用 `organizerId`，`sign_up`/`feedback` 用 `userId` | `resources/templates/*.ftl`（使用时注意，不强制改） |
| G12 | 逻辑删除与唯一键 | 无 | 见 2.2.4：取消/重报走 UPDATE；逻辑删除仅用于纠错 | 报名/签到/评价/学分 Service |

---

## 4. 目标工程结构

包名保持 `com.yupi.springbootinit`（原因：`@MapperScan`、knife4j `api-rule-resources`、`LogInterceptor` 切点、`@SpringBootApplication` 扫描基包均已绑定该包，改名会产生大面积无收益风险）。

```
src/main/java/com/yupi/springbootinit
├── annotation/
│   ├── AuthCheck.java                     # 已有：角色校验
│   └── OperationLog.java                  # 新增：操作日志埋点（module/type）
├── aop/
│   ├── AuthInterceptor.java               # 已有
│   ├── LogInterceptor.java                # 已有
│   └── OperationLogAspect.java            # 新增：落 operation_log
├── common/
│   ├── BaseResponse / ResultUtils / PageRequest / DeleteRequest   # 已有
│   ├── ErrorCode.java                     # 扩展业务码
│   ├── AuditRequest.java                  # 新增：通用审核入参（id/approved/remark）
│   └── IdRequest.java                     # 新增：通用 id 入参（签到码、通知已读等）
├── config/
│   ├── MyBatisPlusConfig.java             # 加分页+乐观锁
│   ├── JsonConfig.java                    # 加日期格式
│   ├── CorsConfig / CosClientConfig / WxOpenConfig   # 保持
│   └── CheckInCodeProperties.java         # 新增：签到码密钥/时间片配置
├── constant/
│   ├── UserConstant / CommonConstant / FileConstant   # 保持
│   └── ActivityConstant.java              # 新增：分页上限、签到容忍分钟等
├── controller/
│   ├── UserController.java                # 改造
│   ├── ActivityCategoryController.java    # 新增
│   ├── ActivityController.java            # 新增
│   ├── ActivitySignUpController.java      # 新增
│   ├── ActivityCheckInController.java     # 新增
│   ├── StudentCreditController.java       # 新增
│   ├── NotificationController.java        # 新增
│   ├── ActivityFeedbackController.java    # 新增
│   ├── OperationLogController.java        # 新增
│   ├── DashboardController.java           # 新增（统计）
│   └── FileController.java                # 保持
├── exception/                             # 保持
├── job/
│   ├── ActivityStatusJob.java             # 新增：状态流转 1→2→3
│   ├── SignUpAbsentJob.java               # 新增：爽约标记
│   └── NotificationReadCleanJob.java      # 可选：历史通知归档
├── manager/
│   ├── CosManager.java                    # 保持
│   └── CheckInCodeManager.java            # 新增：时间片 HMAC 签到码
├── mapper/
│   ├── UserMapper.java ...                # 每表一个
│   └── ActivityMapper.java                # 含 increase/decreaseParticipants 条件更新
├── model/
│   ├── dto/{user,category,activity,signup,checkin,credit,notification,feedback}/
│   ├── entity/                            # 9 个实体（无 operation_log 之外的冗余）
│   ├── enums/                             # 6+ 状态枚举
│   └── vo/                                # 各模块 VO
├── service/{,impl}/                       # 每表一个 Service
└── utils/                                 # NetUtils / SqlUtils / SpringContextUtils（保持）
```

新增 Mapper 自定义 SQL 一律写在 `src/main/resources/mapper/XxxMapper.xml`（与现有 `PostMapper.xml` 同风格），禁止在注解里拼长 SQL。

---

## 5. 模块划分与接口设计

### 5.1 模块地图与依赖顺序

| 模块 | 依赖 | 说明 |
| --- | --- | --- |
| M0 基线治理 | 无 | 配置/实体/枚举/错误码对齐，清死代码 |
| M1 用户与认证 | M0 | 登录注册、资料、管理端用户管理 |
| M2 分类字典 | M0 | 活动的前置字典 |
| M3 活动与审核 | M1、M2 | 活动 CRUD、审核、状态流转 |
| M4 报名 | M3 | 名额并发、报名审核 |
| M5 签到 | M4 | 签到码、补签、爽约 |
| M6 学分 | M5 | 签到驱动发放、成绩单 |
| M7 通知 | M1、M3 | 审核/报名/改期/取消提醒 |
| M8 评价 | M4、M5 | 活动结束后评价 |
| M9 日志与统计 | 全部 | 审计、看板、Excel 导出 |
| M10 验收与交付 | 全部 | 集成测试、文档、并发验证 |

### 5.2 接口清单

> 统一前缀 `/api`（`server.servlet.context-path`）。鉴权列：`公开` = 无需登录；`登录` = `userService.getLoginUser`；`本人` = 资源所有者；`发起人` = `organizerId == loginUser.id`；`管理员` = `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`。所有响应均为 `BaseResponse<T>`。

**5.2.1 用户与认证 `/user`**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| POST | `/user/register` | 公开 | `UserRegisterRequest`（账号/密码/确认密码，可扩学号姓名） | `Long` | 默认 `user` 角色 |
| POST | `/user/login` | 公开 | `UserLoginRequest` | `LoginUserVO` | 写入 session，支持 MD5 旧密文自动升级 |
| POST | `/user/logout` | 登录 | — | `Boolean` | 清除 session |
| GET | `/user/get/login` | 登录 | — | `LoginUserVO` | 前端启动必调 |
| POST | `/user/update/my` | 登录 | `UserUpdateMyRequest` | `Boolean` | 禁止改 `userRole`/`studentNo` |
| POST | `/user/add` | 管理员 | `UserAddRequest` | `Long` | 默认密码 BCrypt 存储 |
| POST | `/user/update` | 管理员 | `UserUpdateRequest` | `Boolean` | 可改角色 |
| POST | `/user/delete` | 管理员 | `DeleteRequest` | `Boolean` | 逻辑删除 |
| GET | `/user/get/vo` | 管理员 | `id` | `UserVO` | — |
| POST | `/user/list/page/vo` | 管理员 | `UserQueryRequest` | `Page<UserVO>` | 支持姓名/学号/学院/角色筛选 |
| POST | `/user/reset/password` | 管理员 | `id` | `Boolean` | 重置为默认密码 |
| POST | `/user/ban` | 管理员 | `id` | `Boolean` | `userRole` → `ban` |

**5.2.2 分类字典 `/activityCategory`**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| GET | `/activityCategory/list` | 公开 | — | `List<ActivityCategoryVO>` | 仅 `status=1`，按 `sort` 升序 |
| POST | `/activityCategory/list/page` | 管理员 | `CategoryQueryRequest` | `Page<ActivityCategory>` | 含停用项 |
| POST | `/activityCategory/add` | 管理员 | `CategoryAddRequest` | `Long` | `categoryCode` 唯一 |
| POST | `/activityCategory/update` | 管理员 | `CategoryUpdateRequest` | `Boolean` | — |
| POST | `/activityCategory/delete` | 管理员 | `DeleteRequest` | `Boolean` | 有活动引用时拒绝 |

**5.2.3 活动 `/activity`**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| POST | `/activity/add` | 登录 | `ActivityAddRequest` | `Long` | 写 `organizerId/Name`；admin 直接 `status=1`，否则 `0` |
| POST | `/activity/edit` | 本人/管理员 | `ActivityEditRequest` | `Boolean` | `2/3/5` 状态禁止改时间与名额 |
| POST | `/activity/delete` | 本人/管理员 | `DeleteRequest` | `Boolean` | 有待审报名时拒绝 |
| GET | `/activity/get/vo` | 公开 | `id` | `ActivityVO` | 含分类名、组织者名、是否已报名、剩余名额 |
| POST | `/activity/list/page/vo` | 公开 | `ActivityQueryRequest` | `Page<ActivityVO>` | 默认仅 `status=1`，支持分类/关键字/时间范围 |
| POST | `/activity/my/list/page/vo` | 登录 | `ActivityQueryRequest` | `Page<ActivityVO>` | 我发起的 |
| POST | `/activity/admin/list/page` | 管理员 | `ActivityQueryRequest` | `Page<Activity>` | 全状态 |
| POST | `/activity/audit` | 管理员 | `AuditRequest(id, approved, remark)` | `Boolean` | `0 → 1/4`，写审核三字段 |
| POST | `/activity/cancel` | 本人/管理员 | `IdRequest` | `Boolean` | `1 → 5`，批量通知已报名用户 |
| GET | `/activity/statistics` | 本人/管理员 | `id` | `ActivityStatisticsVO` | 报名/签到/取消/爽约人数 |
| POST | `/activity/recount` | 管理员 | `IdRequest` | `Integer` | 按 C8 重算 `currentParticipants` 兜底 |

**5.2.4 报名 `/activitySignUp`**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| POST | `/activitySignUp/add` | 登录 | `SignUpAddRequest(activityId, remark)` | `Long` | C1–C4：状态/时间窗/名额/重复/快照 |
| POST | `/activitySignUp/cancel` | 本人 | `IdRequest` | `Boolean` | `0/1 → 2`，回补名额 |
| POST | `/activitySignUp/audit` | 发起人/管理员 | `AuditRequest` | `Boolean` | `0 → 1/5`；通过时才占名额（见下） |
| POST | `/activitySignUp/my/list/page/vo` | 登录 | `SignUpQueryRequest` | `Page<SignUpVO>` | 我的报名 |
| POST | `/activitySignUp/list/page/vo` | 发起人/管理员 | `SignUpQueryRequest` | `Page<SignUpVO>` | 按 `activityId` 查 |
| POST | `/activitySignUp/export` | 发起人/管理员 | `SignUpQueryRequest` | Excel 流 | EasyExcel 导出名单 |

> 名额策略：`needAudit=0` 报名即扣；`needAudit=1` 报名**先占名额**（`status=0`），驳回时回补。这样能保证"待审核人数不超上限"，也避免审核期被抢空。此策略需在 `ActivityConstant` 中显式注释。

**5.2.5 签到 `/activityCheckIn`**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| GET | `/activityCheckIn/code` | 发起人/管理员 | `activityId` | `CheckInCodeVO(code, expireTime)` | 时间片 HMAC 生成，前端出二维码 |
| POST | `/activityCheckIn/do` | 登录 | `CheckInRequest(activityId, code, location)` | `Boolean` | 校验报名有效、活动进行中、码有效、未重复 |
| POST | `/activityCheckIn/manual` | 发起人/管理员 | `ManualCheckInRequest(activityId, userId, type)` | `Boolean` | 补签，`status=3`，`checkInType=4` |
| POST | `/activityCheckIn/list/page/vo` | 发起人/管理员 | `CheckInQueryRequest` | `Page<CheckInVO>` | 签到名单 |
| POST | `/activityCheckIn/invalid` | 发起人/管理员 | `IdRequest` | `Boolean` | 置 `status=4`，必要时回退报名状态 |

**5.2.6 学分 `/studentCredit`**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| POST | `/studentCredit/grant` | 发起人/管理员 | `CreditGrantRequest(activityId, creditType, remark, overrideCredit?)` | `CreditGrantResultVO(成功数, 跳过数)` | 仅对 `sign_up.status=3` 发放，幂等 |
| POST | `/studentCredit/my/list/page/vo` | 登录 | `CreditQueryRequest` | `Page<CreditVO>` | 第二课堂成绩单 |
| GET | `/studentCredit/my/summary` | 登录 | — | `CreditSummaryVO` | 按 `creditType` 汇总 |
| POST | `/studentCredit/list/page/vo` | 管理员 | `CreditQueryRequest` | `Page<CreditVO>` | 全校查询 |
| POST | `/studentCredit/export` | 管理员 | `CreditQueryRequest` | Excel 流 | — |

**5.2.7 通知 `/notification`**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| POST | `/notification/list/page/vo` | 登录 | `NotificationQueryRequest` | `Page<NotificationVO>` | 仅本人，`createTime` 倒序 |
| GET | `/notification/unread/count` | 登录 | — | `Long` | 角标 |
| POST | `/notification/read` | 登录 | `IdRequest` | `Boolean` | 校验归属，写 `readTime` |
| POST | `/notification/read/all` | 登录 | — | `Integer` | 全部已读 |
| POST | `/notification/delete` | 登录 | `DeleteRequest` | `Boolean` | 逻辑删除 |
| POST | `/notification/send` | 管理员 | `NotificationSendRequest` | `Integer` | 群发（按用户 id 列表） |

**5.2.8 评价 `/activityFeedback`**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| POST | `/activityFeedback/add` | 登录 | `FeedbackAddRequest(activityId, score, content, images)` | `Long` | 已结束 + 本人报名有效；重复则覆写 |
| POST | `/activityFeedback/my/list/page/vo` | 登录 | `FeedbackQueryRequest` | `Page<FeedbackVO>` | 我提交的 |
| POST | `/activityFeedback/list/page/vo` | 公开 | `FeedbackQueryRequest(activityId)` | `Page<FeedbackVO>` | 活动评价 + 平均分 |
| POST | `/activityFeedback/delete` | 本人/管理员 | `DeleteRequest` | `Boolean` | 逻辑删除 |

**5.2.9 日志与统计**

| 方法 | 路径 | 鉴权 | 入参 | 出参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| POST | `/operationLog/list/page` | 管理员 | `OperationLogQueryRequest` | `Page<OperationLog>` | 按模块/类型/时间筛选 |
| GET | `/dashboard/overview` | 管理员 | — | `DashboardOverviewVO` | 用户数/活动数/报名数/学分总量 |
| GET | `/dashboard/activity/trend` | 管理员 | `days` | `List<TrendVO>` | 近 N 天新建/报名趋势 |
| POST | `/file/upload` | 登录 | `MultipartFile + biz` | `String` | 复用现有 COS 上传 |

### 5.3 通用约定

- 分页入参统一继承 `PageRequest`（`current`/`pageSize`/`sortField`/`sortOrder`），对外接口 `pageSize ≤ 20`。
- 排序字段必须经 `SqlUtils.validSortField` 校验，否则不拼 `ORDER BY`。
- 出参 id 一律 `Long`（`JsonConfig` 已转字符串）；不得输出 `userPassword`。
- 时间统一 `yyyy-MM-dd HH:mm:ss`。

### 5.4 错误码扩展（在现有 `ErrorCode` 中追加）

| 码 | 枚举名 | 含义 |
| --- | --- | --- |
| 40310 | `NOT_OWNER_ERROR` | 不是资源所有者（非发起人） |
| 40311 | `ACTIVITY_STATUS_ERROR` | 活动当前状态不允许该操作 |
| 40312 | `SIGN_UP_TIME_ERROR` | 报名未开始或已截止 |
| 40313 | `SIGN_UP_FULL_ERROR` | 名额已满 |
| 40314 | `SIGN_UP_REPEAT_ERROR` | 请勿重复报名 |
| 40315 | `SIGN_UP_INVALID_ERROR` | 未报名或报名未通过 |
| 40316 | `CHECK_IN_REPEAT_ERROR` | 请勿重复签到 |
| 40317 | `CHECK_IN_CODE_ERROR` | 签到码无效或已过期 |
| 40318 | `FEEDBACK_CLOSED_ERROR` | 活动未结束，暂不可评价 |
| 40319 | `FEEDBACK_REPEAT_ERROR` | 请勿重复评价 |
| 40320 | `CREDIT_GRANTED_ERROR` | 学分已发放 |
| 40321 | `CATEGORY_IN_USE_ERROR` | 分类已被活动引用，不可删除 |
| 50002 | `CONCURRENT_ERROR` | 操作冲突，请重试 |

---

## 6. 技术选型说明

| 决策点 | 选择 | 理由 |
| --- | --- | --- |
| 包名 | 保持 `com.yupi.springbootinit` | 与 `@MapperScan`、knife4j 扫描、AOP 切点、启动类扫描一致，改名零收益高风险 |
| 数据访问 | MyBatis-Plus `ServiceImpl` + `QueryWrapper`，复杂 SQL 进 XML | 沿用模板；条件更新必须走 XML 自定义 SQL，避免误用 `updateById` 全字段覆盖 |
| 主键 | 数据库自增 + `IdType.AUTO` | 与 DDL 一致；小体量单库无分表诉求 |
| 逻辑删除 | `deleteTime` + 全局 datetime 逻辑删除 | 与 DDL 一致，且唯一键含 `deleteTime` 支持重复删除 |
| 并发控制 | 条件 UPDATE（C1）+ 唯一键兜底 | 比分布式锁轻，单条 SQL 原子，天然多实例安全 |
| 密码 | BCrypt（`spring-security-crypto`）+ 旧 MD5 平滑升级 | DDL 注释明确 BCrypt；只引 crypto 模块，不启用 Spring Security 过滤器链 |
| 登录态 | 默认 `HttpSession`（内存） | 模板已 exclude Redis。单机部署足够；多实例时再启 Redis（M9 可选） |
| 签到码 | HMAC-SHA256(secret, activityId + timeSlot) 取前 6 位，时间片 60s，容忍 ±1 片 | 无状态、多实例可用、不依赖 Redis，满足"扫码签到"演示与教学场景 |
| 参数校验 | 手写 `validXxx` + `ThrowUtils` | 与模板一致，不新增 validation 依赖，避免两套校验风格并存 |
| 定时任务 | `@Scheduled`（`@EnableScheduling` 已开） | 状态流转与爽约判定按 5 分钟粒度扫描，量小无需调度中心 |
| 通知投递 | 与业务同事务落库 | 保证"报名成功即有通知"；不引入 MQ |
| Excel | EasyExcel 导出报名/学分名单 | 依赖已在 pom 中 |
| ES / 微信 | 本期移出主流程（代码删除或保留不接入） | 无对应索引与业务诉求，留着会误导后续开发 |

---

## 7. 分阶段开发任务

> 每个阶段按「前置 → 任务 → 验收」组织。**上一阶段验收不通过不得进入下一阶段**（依赖关系见 8.1）。任务前的 `[ ]` 为实施勾选项。

### M0 基线治理（阻塞项，最先做）

**目标**：让工程"能跑通、能查到 9 张新表"，消除模板与新库的全部结构冲突。

- [ ] G1/G2：`application.yml` 逻辑删除配置改为 `deleteTime`；`User` 等实体 `@TableId(type = IdType.AUTO)` + `deleteTime`（`@TableLogic`）
- [ ] G3：重写 `User`、`UserVO`、`LoginUserVO`、`UserQueryRequest`、`UserAddRequest`、`UserUpdateRequest`、`UserUpdateMyRequest`（去 `unionId`/`mpOpenId`，补 `studentNo`/`userCollege`/`userClass`/`userPhone`）
- [ ] G4：pom 追加 `spring-security-crypto`；`UserServiceImpl` 换 `BCryptPasswordEncoder`；`UserController#add` 默认密码同步；实现 MD5→BCrypt 登录升级
- [ ] G5：删除 `post/thumb/favour` 全链路、`esdao`、`job/cycle|once`、`post_es_mapping` 相关代码与测试
- [ ] G6：`JsonConfig` 或 yml 统一日期格式
- [ ] G7：`MyBatisPlusConfig` 注册乐观锁插件
- [ ] G8：新增 6 个状态枚举（含 `getEnumByValue`）
- [ ] G9：扩展 `ErrorCode`
- [ ] G10：`FileUploadBizEnum` 增 `activity_cover`、`activity_feedback`
- [ ] 新增 9 个实体与 9 个 Mapper（`ActivityMapper` 预留条件更新方法）
- [ ] 执行 `sql/create_table.sql`，启动应用，knife4j 可打开

**验收**：`mvn clean compile` 通过；启动无报错；`/api/doc.html` 可访问；登录 `admin/123456` 成功（或按升级策略成功）；`user` 表查询不再出现未知列错误。

### M1 用户与认证

- [ ] 用户注册/登录/注销/获取当前用户（session 链路）
- [ ] 个人资料更新（白名单字段）
- [ ] 管理端：新增/改/删/查、分页、重置密码、封禁
- [ ] `getQueryWrapper` 支持 `studentNo`/`userName`/`userCollege`/`userRole`
- [ ] `UserServiceImpl` 单测：注册重复、密码错误、封禁登录、MD5 升级

**验收**：注册→登录→取当前用户→改资料 全链路通；非管理员调用管理端接口返回 40101；`ban` 用户登录被拒。

### M2 分类字典

- [ ] 实体/Mapper/Service/Controller + 5 个接口
- [ ] `categoryCode` 唯一校验、`sort` 排序
- [ ] 删除前校验是否被 `activity` 引用

**验收**：种子 5 条分类可查；重复 code 报错；被引用分类删除返回 40321。

### M3 活动与审核

- [ ] 活动 CRUD（`organizerId` 取登录人，`organizerName` 取快照）
- [ ] 创建时校验：标题必填长度、`categoryId` 有效且启用、时间区间合法、`maxParticipants ≥ 0`、`credit ∈ [0, 99.99]`
- [ ] 审核接口（`0 → 1/4`，写 `auditUserId/auditTime/auditRemark`，驳回理由必填）
- [ ] 取消接口（`1 → 5`）+ 批量通知（依赖 M7 的 `NotificationService`，可先留接口）
- [ ] 列表：公开列表强制 `status=1`；`getQueryWrapper` 落地 `idx_cat_status_start`
- [ ] `@Scheduled` 状态流转：`1` 且 `startTime ≤ now` → `2`；`2` 且 `endTime ≤ now` → `3`
- [ ] `statistics` 统计与 `recount` 兜底

**验收**：学生建活动为 `0`；admin 审核通过变 `1`；到点自动变 `2`/`3`；非发起人编辑返回 40310。

### M4 报名（并发核心）

- [ ] `ActivityMapper` 增 `increaseParticipants` / `decreaseParticipants` 条件更新（见 C1/C2）
- [ ] 报名接口：状态校验、时间窗校验、`needAudit` 分支、快照写入、事务、唯一键兜底
- [ ] 取消接口：状态置 2 + 名额回补 + 通知
- [ ] 报名审核：`0 → 1/5`，驳回回补名额
- [ ] 我的报名 / 活动报名名单 / 导出
- [ ] 并发测试：50 线程抢 10 个名额，成功数必须 = 10，`currentParticipants` 必须 = 10
- [ ] 取消后重新报名复用原记录（不新增行）

**验收**：C1–C4、C8 全部通过；并发测试无超卖、无唯一键异常外溢。

### M5 签到

- [ ] `CheckInCodeManager`：时间片 HMAC（时间片 60s，容忍 1 片），配置化密钥
- [ ] 生成签到码接口（仅发起人/管理员）
- [ ] 扫码签到：报名有效性、活动进行中（`status=2` 或 `startTime ≤ now ≤ endTime`）、码校验、重复签到、`status` 迟到判定、报名记录置 3、IP/地点
- [ ] 手动补签（`checkInType=4`、`status=3`）
- [ ] 作废签到（`status=4`）
- [ ] `SignUpAbsentJob`：`endTime + 30min` 后，`sign_up.status=1` 且无有效签到 → `4`
- [ ] 签到名单分页

**验收**：过期码返回 40317；未报名签到返回 40315；重复签到返回 40316；定时任务能把未签到置 4。

### M6 学分

- [ ] 批量发放：按 `activityId` 取 `status=3` 的报名，逐条写入，`DuplicateKeyException` 计入"跳过"
- [ ] `creditType` 取值校验；`credit` 优先用请求覆盖值，否则取 `activity.credit`
- [ ] 我的成绩单（分页）+ 汇总（按类型 `SUM`）
- [ ] 管理端查询 + Excel 导出

**验收**：同一活动重复发放，第二次"成功 0 / 跳过 N"；汇总金额与明细一致；未签到学生不在发放名单。

### M7 通知

- [ ] `NotificationService.send(userId, title, content, notifyType, bizType, bizId)` 统一入口
- [ ] 未读数、分页、单条已读、全部已读、删除
- [ ] 业务接入：活动审核结果、报名审核结果、活动取消/改期、报名成功
- [ ] 发送失败不得影响主事务（同事务内 try-catch + 日志，或 `afterCommit` 回调）

**验收**：报名成功后接收人未读数 +1；已读后 -1；越权读他人通知返回 40310。

### M8 评价

- [ ] 提交：活动已结束 + 报名有效；`score ∈ [1,5]`；`images` 总长 ≤ 1024；重复走 UPDATE
- [ ] 活动评价列表（公开）+ 平均分
- [ ] 我的评价列表、删除（本人/管理员）

**验收**：未结束活动评价返回 40318；重复提交只保留一条且内容被覆写；平均分与实际一致。

### M9 日志、统计与收尾

- [ ] `@OperationLog` 注解 + `OperationLogAspect`（记录 module/type/targetId/参数脱敏/耗时/IP/异常）
- [ ] 关键写接口埋点：活动 CUD/审核、报名、签到、学分发放、用户管理
- [ ] 日志分页查询（管理员）
- [ ] 看板接口（overview/trend）
- [ ] 确认 `operation_log` 无删除接口、无逻辑删除字段
- [ ] 清理：无用 import、残留 Post 引用、`wxmp` 是否保留的最终决策

**验收**：任一写操作后能在 `operation_log` 查到记录且参数中无明文密码；趋势数据与 `activity.createTime` 分布一致。

### M10 验收与交付

- [ ] 全量接口冒烟（knife4j 或 Postman 集合）
- [ ] 并发/幂等/状态机专项回归
- [ ] `mvn clean package -DskipTests` 与 `mvn test` 通过
- [ ] 输出接口清单与调用示例（可直接由 `doc.html` 导出）

**验收**：见第 9 章 DoD 全部满足。

---

## 8. 开发优先级与实施顺序

### 8.1 依赖与顺序

```
M0 ─→ M1 ─→ M2 ─→ M3 ─→ M4 ─→ M5 ─→ M6
                │      │      │
                └──────┴──────┴──→ M7（通知，可并行开发接口，M3 起接入）
                                 └→ M8（评价，依赖 M4/M5）
                                       └→ M9（日志/统计，依赖全部）
                                             └→ M10（验收）
```

> M7 的 `NotificationService` 可在 M3 前先落地（只依赖 M1），这样 M3/M4/M5 可直接调用，避免后期返工。

### 8.2 优先级矩阵

| 优先级 | 模块 | 判定依据 |
| --- | --- | --- |
| P0（必须） | M0、M1、M2、M3、M4 | 不做则系统无法启动或主流程断裂 |
| P0（必须） | M5、M6 | 校园活动的核心价值闭环（报名→签到→学分） |
| P1（应有） | M7、M9 | 体验与可追溯性，缺失不阻断主流程 |
| P1（应有） | M8 | 活动质量反馈 |
| P2（可选） | Redis 分布式 session、ES 活动检索、微信登录、COS 直传优化 | 部署形态/规模驱动，本期不做 |

---

## 9. 测试与验收标准

### 9.1 分层测试策略

| 层次 | 范围 | 工具 | 要求 |
| --- | --- | --- | --- |
| 单元测试 | `Service#validXxx`、状态机、签到码算法、`getQueryWrapper` | JUnit5 | 新增核心 Service 至少 1 个测试类；状态机分支全覆盖 |
| Mapper 测试 | 条件更新、唯一键、逻辑删除 SQL | `@SpringBootTest` + 真实 MySQL | 必须有 `ActivityMapperTest` 验证 C1/C2 |
| 接口测试 | 全量 REST 接口 | knife4j / Postman | 每模块正向 1 例 + 越权 1 例 + 参数异常 1 例 |
| 并发测试 | 抢名额、重复报名、重复签到、重复发放 | 多线程 + `CountDownLatch` | 断言最终数据一致性，不只看异常 |
| 数据对账 | `currentParticipants` 与 `COUNT(sign_up)` | SQL 脚本 | 每个阶段收尾执行一次 |

### 9.2 关键验收用例

| 编号 | 用例 | 预期 |
| --- | --- | --- |
| A1 | 50 线程同时报名 10 人上限活动 | 成功 10，失败 40 且均为 40313；`currentParticipants=10`；无重复行 |
| A2 | 取消报名后立即重新报名 | 复用原记录（行数不变），`status` 回到 1/0，名额正确 |
| A3 | `needAudit=1` 报名后组织者驳回 | 名额回补，通知生成，`status=5` |
| A4 | 非发起人编辑他人活动 | 40310 |
| A5 | 普通用户访问 `/activity/admin/list/page` | 40101 |
| A6 | 活动结束后未签到 | 定时任务将 `status` 置 4，不计学分 |
| A7 | 同一活动重复发放学分 | 第二次全部跳过，`student_credit_record` 行数不变 |
| A8 | 过期签到码 | 40317 |
| A9 | 未报名用户签到 | 40315 |
| A10 | 活动未结束时评价 | 40318 |
| A11 | 管理员删除被活动引用的分类 | 40321 |
| A12 | 逻辑删除后同名再次创建 | 不因唯一键冲突失败（`deleteTime` 参与唯一键） |
| A13 | 登录后 `get/login` 返回体 | 不含 `userPassword`，`id` 为字符串 |

### 9.3 任务完成定义（DoD）

一个模块只有同时满足以下条件才算"完成"：

1. 接口可被 knife4j 调通，返回 `BaseResponse` 结构正确。
2. 参数异常、越权、状态非法三类错误均返回明确 `ErrorCode` 与中文提示。
3. Controller 无业务逻辑，Service 有 `validXxx` 校验，DTO/Entity/VO 职责清晰。
4. 写操作有 `@Transactional(rollbackFor = Exception.class)`；名额/学分/通知的一致性满足第 2.5 节。
5. 新增代码通过 `mvn clean compile`，无未使用 import、无 TODO 遗留（除非显式标注后续阶段）。
6. 关键分支有测试或已在接口测试用例中覆盖。
7. 执行一次数据对账 SQL，结果一致。

---

## 10. 风险与对策

| 风险 | 影响 | 对策 |
| --- | --- | --- |
| 沿用模板实体导致 `Unknown column 'isDelete'` | 全站 500 | M0 一次性对齐实体与 DDL，启动后先跑一遍所有表的 `select * limit 1` |
| 用 `updateById` 更新活动导致名额被覆盖为旧值 | 超卖/少卖 | 名额只走 `increase/decreaseParticipants`；`edit` 接口禁止传 `currentParticipants`（DTO 不设该字段） |
| 取消报名后 `INSERT` 撞唯一键 | 无法重报 | 按 2.2.4 走 UPDATE；单测覆盖 A2 |
| 逻辑删除配置写成 `isDelete` 默认值 | 删除变物理/查询带错条件 | yml 与实体同时改，M0 验收项单列 |
| 签到码依赖 Redis 但 Redis 未启用 | 签到不可用 | 采用无状态 HMAC 方案 |
| 通知发送异常导致报名回滚 | 主流程被动失败 | 通知写入 try-catch 包裹并记录日志，或 `afterCommit` |
| 定时任务多实例重复执行 | 状态重复流转/重复通知 | 状态流转用条件更新（`WHERE status=1 AND startTime<=now`），天然幂等 |
| 快照字段被误回填 | 历史记录失真 | `UserService` 更新逻辑禁止触碰其他表；评审时专项检查 |
| 分页无上限被爬 | 性能问题 | 统一 `pageSize ≤ 20`；管理端可放宽到 100 并记录日志 |
| 包名/模板假设残留（`getUserId()`） | 生成代码编译失败 | 使用 `CodeGenerator` 后必须按 3.11（G11）人工修正 |

---

## 11. 里程碑

> 以"阶段出口条件"作为节点判据而非日历工期：每个里程碑只有在前置里程碑验收通过后才开始。

| 里程碑 | 内容 | 进入条件 | 出口条件（可验证） |
| --- | --- | --- | --- |
| **P0 / M0** | 工程基线可用 | 交付本计划 | 工程可启动、9 表可读写、旧表死代码清零 |
| **P1 / M1–M2** | 账号与字典 | M0 通过 | 登录闭环 + 分类可维护 |
| **P2 / M3** | 活动与审核 | P1 通过 | 活动全生命周期（待审→通过→进行→结束）可跑通 |
| **P3 / M4** | 报名闭环 | P2 通过 | 并发抢名额无超卖（A1/A2 通过） |
| **P4 / M5–M6** | 签到与学分 | P3 通过 | 报名→签到→发放学分→成绩单串联 |
| **P5 / M7–M8** | 通知与评价 | P4 通过 | 关键节点自动通知；活动结束可评价 |
| **P6 / M9–M10** | 审计、统计与交付 | P5 通过 | 9.3 DoD 全项满足，接口文档可用 |

---

## 附录 A：阶段与文件映射（便于施工时定位）

| 阶段 | 主要新增/改动文件 |
| --- | --- |
| M0 | `application.yml`、`pom.xml`、`config/MyBatisPlusConfig.java`、`config/JsonConfig.java`、`model/entity/*.java`、`model/enums/*.java`、`common/ErrorCode.java`、`mapper/*.java`；删除 `controller/Post*.java`、`service/Post*.java`、`mapper/Post*.java`、`model/*/post*`、`esdao/`、`job/` |
| M1 | `controller/UserController.java`、`service/UserService(.Impl)`、`model/dto/user/*`、`model/vo/{User,LoginUser}VO.java` |
| M2 | `controller/ActivityCategoryController.java`、`service/{,impl}/ActivityCategoryService*`、`model/dto/category/*` |
| M3 | `controller/ActivityController.java`、`service/{,impl}/ActivityService*`、`mapper/ActivityMapper.java(.xml)`、`job/ActivityStatusJob.java`、`common/AuditRequest.java` |
| M4 | `controller/ActivitySignUpController.java`、`service/{,impl}/ActivitySignUpService*`、`mapper/ActivitySignUpMapper.java`、`common/IdRequest.java` |
| M5 | `controller/ActivityCheckInController.java`、`service/{,impl}/ActivityCheckInService*`、`manager/CheckInCodeManager.java`、`config/CheckInCodeProperties.java`、`job/SignUpAbsentJob.java` |
| M6 | `controller/StudentCreditController.java`、`service/{,impl}/StudentCreditRecordService*`、Excel 导出模型 |
| M7 | `controller/NotificationController.java`、`service/{,impl}/NotificationService*` |
| M8 | `controller/ActivityFeedbackController.java`、`service/{,impl}/ActivityFeedbackService*` |
| M9 | `annotation/OperationLog.java`、`aop/OperationLogAspect.java`、`controller/{OperationLog,Dashboard}Controller.java` |
