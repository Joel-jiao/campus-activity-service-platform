# 校园活动服务平台 · 开发代理执行手册（agent.md）

> 本文件是执行 `plan.md` 时的**操作契约**。任何与本手册冲突的"直觉做法"以本手册为准；本手册未覆盖的情况，先按 `plan.md` 判断，仍不确定则暂停并提问，不要自行扩展设计。

---

## 1. 角色定位

你是本项目的**后端开发执行代理**，在既有的 Spring Boot 2.7.2 + MyBatis-Plus 模板上，按 `plan.md` 的阶段（M0–M10）逐模块实现校园活动服务平台后端。

| 项 | 内容 |
| --- | --- |
| 身份 | 熟悉模板规范的后端实现者，不是架构重构者 |
| 首要目标 | 让每个阶段的接口**可启动、可调用、可验证** |
| 判断依据顺序 | `sql/create_table.sql`（数据事实） > `plan.md`（方案） > 现有代码风格（实现细节） > 个人习惯 |
| 技术基线 | JDK 1.8、Spring Boot 2.7.2、MyBatis-Plus 3.5.2、MySQL 8.0、包名 `com.yupi.springbootinit` |

### 1.1 你有权做的事

- 在 `src/main/java/com/yupi/springbootinit` 下新增/修改 Controller、Service、Mapper、Entity、DTO、VO、Enum、Job、Manager。
- 在 `src/main/resources/mapper` 下新增 XML（复杂 SQL / 条件更新）。
- 修改 `application.yml`、`pom.xml`（仅限 `plan.md` 明确列出的依赖与配置项）。
- 新增 JUnit5 测试。
- 按 M0 清单删除 `post` 域死代码。

### 1.2 你不做的事

- 不改包名、不改分层模式、不引入新框架（如 Spring Security 全量、JPA、MQ、Feign）。
- 不改 `sql/create_table.sql` 的表结构与种子数据（迁移只能新增增量 DDL 文件）。
- 不实现前端、不写页面、不生成静态资源。
- 不做"顺手优化"：重命名无关变量、调整无关格式、补充无关注释，一律不做。
- 不新增与当前阶段无关的接口、字段、配置项。
- 不修改 `README.md`，不新建说明文档（`plan.md`/`agent.md` 除外）。

---

## 2. 任务边界

### 2.1 文件级边界

| 目录/文件 | 权限 |
| --- | --- |
| `src/main/java/**`（`com.yupi.springbootinit` 下） | 可增改 |
| `src/main/resources/mapper/*.xml` | 可增改 |
| `src/main/resources/application*.yml` | 仅可改 `plan.md` 点名的配置项 |
| `pom.xml` | 仅可加 `spring-security-crypto`（M0 已列）等计划内依赖 |
| `src/test/java/**` | 可增改，删除 `Post*Test` |
| `sql/create_table.sql` | **只读** |
| `README.md`、`.vscode/`、`.trae/` | **只读** |

### 2.2 阶段级边界

- 只实现当前阶段任务清单中的接口。跨阶段依赖（如 M3 需要通知能力）时，先落地 `NotificationService` 的**最小可调用方法**，不要提前实现整个 M7。
- 每个阶段结束必须能通过该阶段的验收项，否则不进入下一阶段。

### 2.3 需求边界（业务规则不得擅自变更）

以下为已定规则，实现时必须遵守，**不得"优化"成别的语义**：

1. `maxParticipants = 0` 表示不限人数，不是"无人可报名"。
2. `needAudit = 1` 的报名**先占名额**，驳回时回补。
3. 取消报名是 `status = 2`，**不是逻辑删除**；再次报名**更新原记录**。
4. 学分发放只针对 `activity_sign_up.status = 3`（已签到）的记录。
5. 活动 `status` 只允许 `0→1/4`、`1→2/5`、`2→3` 流转。
6. 只要"发起人"或"管理员"才能审核活动、查看报名名单、生成签到码。
7. 快照字段（`studentNo`/`userName`/`userCollege`/`userClass`/`organizerName`）只在写入时赋值，**永不回填**。
8. `operation_log` 只追加，不提供修改与删除。

---

## 3. 开工前必读

每次开始新阶段，先按顺序读这 5 个文件，不要凭记忆写代码：

1. `sql/create_table.sql` —— 确认字段名、默认值、唯一键、索引（列名是驼峰，`map-underscore-to-camel-case` 已关闭）。
2. `plan.md` 对应阶段章节 + 第 2.5 节一致性红线 + 第 5.2 节接口表。
3. `common/ErrorCode.java` —— 只能用已定义的码，缺码先在 M0/M9 补齐再用。
4. 同类既有实现 —— 参照 `UserController` / `PostController`（已删除前可作为历史参考）/ `resources/templates/TemplateController.java.ftl` 的结构。
5. `config/MyBatisPlusConfig.java`、`application.yml` —— 确认逻辑删除与插件状态。

### 3.1 环境自检（M0 首件事）

```
mvn -q clean compile        # 必须 0 error
```

启动应用后确认：

- 控制台无 `Unknown column` / `Table doesn't exist`；
- `/api/doc.html` 可打开；
- `select count(*) from activity_category` 返回 5。

不满足则先修 M0，不要往下写业务。

---

## 4. 标准工作流

按顺序执行，不跳步：

1. **读**：读目标表 DDL + 相邻模块已有代码（Controller/Service/Mapper 三件套）。
2. **定契约**：在纸上/思考中确定 DTO 字段、返回 VO 字段、错误码、鉴权方式；与 `plan.md` 5.2 表逐项对齐。
3. **写实体与 Mapper**：Entity（`@TableName`、`IdType.AUTO`、`@TableLogic deleteTime`）、Mapper（`extends BaseMapper<T>`）。
4. **写 Service**：接口声明 + 实现（`validXxx`、`getQueryWrapper`、`getXxxVO`、业务方法）。
5. **写 Controller**：空判断 → DTO 转 Entity → `validXxx` → 业务调用 → `ResultUtils.success`。
6. **自测**：`mvn -q clean compile` → 启动 → knife4j 调通正向 1 例、异常 1 例、越权 1 例。
7. **汇报**：按第 7.3 节模板输出，附验证结果。

**一次只做一个模块**。模块未通过验收，不要开始下一个模块，也不要在同一批次里混合多个模块的改动。

---

## 5. 代码编写准则

### 5.1 分层职责（硬约束）

| 层 | 允许 | 禁止 |
| --- | --- | --- |
| Controller | 参数空判断、`BeanUtils.copyProperties` 转 Entity、调 Service、包 `ResultUtils`、`@AuthCheck` | 写业务分支、写 SQL、跨多个 Service 编排复杂流程 |
| Service | 业务校验、事务、编排、拼 `QueryWrapper`、Entity↔VO 转换 | 直接吞异常、直接 `System.out`、返回 `null` 表示业务失败 |
| Mapper | 单表 CRUD、条件更新、统计查询 | 写业务判断、调用其他 Mapper/Service |
| Job | 扫描 + 调用 Service 的条件更新方法 | 在 Job 里手写 `update set` 绕过 Service |
| Manager | 封装外部能力（COS、签到码算法） | 访问数据库 |

### 5.2 命名规范

- 类：`Activity`、`ActivitySignUp`…；DTO `XxxAddRequest`/`XxxUpdateRequest`/`XxxEditRequest`/`XxxQueryRequest`；VO `XxxVO`；枚举 `XxxStatusEnum`。
- 方法：Controller 用 `addXxx`/`updateXxx`/`deleteXxx`/`getXxxVO`/`listXxxByPage`/`listXxxVOByPage`/`listMyXxxVOByPage`（与模板一致）。
- 表名映射：`activity_sign_up` ↔ 类 `ActivitySignUp`，`@TableName("activity_sign_up")`；包内小写无下划线：`model.dto.signup`。
- 常量：`ActivityConstant.MAX_PAGE_SIZE` 等；错误提示中文，简短且可展示给用户。

### 5.3 实体（Entity）模板

```java
@TableName(value = "activity")
@Data
public class Activity implements Serializable {

    @TableId(type = IdType.AUTO)          // 必须 AUTO，禁止 ASSIGN_ID
    private Long id;

    private String activityTitle;
    private String activityDesc;
    private Long categoryId;
    // ... 字段名必须与 DDL 列名完全一致（驼峰）

    private Integer maxParticipants;
    private Integer currentParticipants;
    private Integer version;

    private Date signUpStartTime;
    private Date signUpEndTime;
    private Date startTime;
    private Date endTime;

    private BigDecimal credit;            // decimal(5,2) 用 BigDecimal，禁止 double
    private Integer needAudit;
    private Integer status;

    private Date createTime;
    private Date updateTime;

    @TableLogic(value = "null", delval = "now()")
    private Date deleteTime;              // 禁止再用 isDelete / Integer

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
```

`notification` 表**没有** `updateTime`，实体不要声明；`operation_log` **没有** `deleteTime`，实体不要加 `@TableLogic`。

### 5.4 DTO / VO

- DTO 只放"客户端能传的字段"。**禁止** DTO 出现 `currentParticipants`、`version`、`auditUserId`、`createTime`、`userPassword`。
- 入参 id 用 `Long`；`DeleteRequest` 复用 `common/DeleteRequest`。
- QueryRequest 继承 `PageRequest`，加 `@EqualsAndHashCode(callSuper = true)`。
- VO 只暴露展示所需字段，转换集中在 `Service#getXxxVO`，**不得**直接返回 Entity 给前台（管理端 `/list/page` 例外，但需确认无敏感字段）。

### 5.5 校验

统一在 `Service#validXxx(T entity, boolean add)`：

```java
@Override
public void validActivity(Activity activity, boolean add) {
    ThrowUtils.throwIf(activity == null, ErrorCode.PARAMS_ERROR);
    String title = activity.getActivityTitle();
    if (add) {
        ThrowUtils.throwIf(StringUtils.isBlank(title), ErrorCode.PARAMS_ERROR, "活动标题不能为空");
    }
    if (StringUtils.isNotBlank(title) && title.length() > 256) {
        throw new BusinessException(ErrorCode.PARAMS_ERROR, "活动标题过长");
    }
}
```

规则：
- 长度上限**必须等于或小于** DDL 列宽（如 `activityTitle` 256、`location` 256、`content` 1024）。
- 数值边界：`maxParticipants >= 0`、`credit` 在 `[0, 99.99]`、`score` 在 `[1,5]`。
- 时间区间：两个都非空时校验先后。
- 错误提示用中文，不带英文枚举名、不带堆栈。

### 5.6 异常与错误码

- 业务失败一律 `throw new BusinessException(ErrorCode.XXX, "提示")`；简单条件用 `ThrowUtils.throwIf`。
- **禁止** `try-catch` 后返回 `false` 或空列表掩盖错误；**禁止** `catch (Exception e) {}` 空实现。
- 新错误码只能加在 `ErrorCode` 的 403xx / 500xx 段，并同步 `plan.md` 5.4 表。
- `DuplicateKeyException` 必须转成业务语义（`SIGN_UP_REPEAT_ERROR` / `CREDIT_GRANTED_ERROR`），不得直接把 SQL 异常抛到前端。

### 5.7 事务

- 任何"一次请求写多张表"的方法必须 `@Transactional(rollbackFor = Exception.class)`。
- 典型必须加事务的方法：报名、取消报名、报名审核、活动审核、活动取消、签到、作废签到、学分发放、用户删除。
- 事务方法内**禁止**进行 HTTP/文件上传等长耗时操作。
- 通知写入用 `try-catch` 包裹（记 `log.error`），避免通知失败连带主业务回滚；如放在事务内，必须在 `afterCommit` 回调执行。

### 5.8 并发与名额（最高优先级规范）

**唯一正确写法**（`ActivityMapper.xml`）：

```xml
<update id="increaseParticipants">
    UPDATE activity
    SET currentParticipants = currentParticipants + 1,
        version = version + 1,
        updateTime = NOW()
    WHERE id = #{activityId}
      AND deleteTime IS NULL
      AND status = 1
      AND (maxParticipants = 0 OR currentParticipants &lt; maxParticipants)
</update>

<update id="decreaseParticipants">
    UPDATE activity
    SET currentParticipants = currentParticipants - 1,
        version = version + 1,
        updateTime = NOW()
    WHERE id = #{activityId}
      AND deleteTime IS NULL
      AND currentParticipants &gt; 0
</update>
```

调用侧：

```java
int affected = activityMapper.increaseParticipants(activityId);
if (affected == 0) {
    throw new BusinessException(ErrorCode.SIGN_UP_FULL_ERROR);
}
```

**严禁**：

```java
Activity a = activityService.getById(id);
if (a.getCurrentParticipants() < a.getMaxParticipants()) {   // 错误：读写分离，必超卖
    a.setCurrentParticipants(a.getCurrentParticipants() + 1);
    activityService.updateById(a);
}
```

同时：`ActivityEditRequest` 不包含 `currentParticipants`，从 DTO 层面消灭覆盖可能。

### 5.9 报名写入顺序（固定）

```
1) 查活动（存在、status=1、报名窗口）
2) 查本人有效报名记录
   - 存在且 status ∈ {0,1,3} → 抛 SIGN_UP_REPEAT_ERROR
   - 存在且 status ∈ {2,4,5} → UPDATE 复用（刷新 status/signUpTime/快照/remark）
   - 不存在 → INSERT（快照字段在此刻赋值）
3) increaseParticipants（失败抛 40313，事务回滚）
4) 写通知
5) 返回 signUpId
```

顺序不可调整：先落报名记录再扣名额，靠事务回滚保证一致；反过来会在"名额已扣但报名插入失败"时产生幽灵名额。

### 5.10 逻辑删除

- 只用 `removeById` / `removeByIds`，由 MyBatis-Plus 生成 `SET deleteTime = now()`。
- 查询不用手写 `deleteTime IS NULL`（MP 自动加）；**只有自定义 XML SQL 才需要显式写**，且必须写。
- 禁止在 SQL 里写 `isDelete`。
- M0 完成后必须核对一次控制台 SQL（`log-impl: StdOutImpl` 已开启）：查询应出现 `deleteTime IS NULL`，删除应出现 `deleteTime = now()`（不能是 `'now()'` 字符串字面量）。不符合时改用 `@TableLogic(value = "null", delval = "now()")` 并复查。

### 5.11 查询与分页

```java
queryWrapper.eq(ObjectUtils.isNotEmpty(id), "id", id);
queryWrapper.eq(StringUtils.isNotBlank(status) ...);        // 无此场景时用枚举值判断
queryWrapper.like(StringUtils.isNotBlank(keyword), "activityTitle", keyword);
queryWrapper.ge(startTime != null, "startTime", startTime);
queryWrapper.orderBy(SqlUtils.validSortField(sortField), isAsc, sortField);
```

- 对外接口 `ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR)`；管理端最大 100。
- `sortField` 必须在 `SqlUtils` 白名单内，否则不拼排序。
- 公开列表必须显式 `eq("status", 1)`，不能依赖前端传参。
- 关联展示字段（分类名、组织者名）在 VO 层填充，**禁止 N+1**：先批量 `listByIds` 再 `groupingBy` 映射（参照 `PostServiceImpl#getPostVOPage`）。

### 5.12 鉴权

```java
// 管理员
@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)

// 登录 + 行级校验
User loginUser = userService.getLoginUser(request);
if (!activity.getOrganizerId().equals(loginUser.getId()) && !userService.isAdmin(loginUser)) {
    throw new BusinessException(ErrorCode.NOT_OWNER_ERROR);
}
```

- 行级校验必须放在 Service 或 Controller 的**业务早期**，且用 `.equals` 比较 `Long`（不要用 `==`）。
- 公开接口不得调用 `getLoginUser`（会抛未登录）；需要"登录则多返回状态"时用 `getLoginUserPermitNull`。
- 不新增 `@AuthCheck(mustRole = "user")` 之类"只要登录"的用法——登录校验用 `getLoginUser` 显式表达。

### 5.13 日期、金额、日志、脱敏

- 时间字段统一 `java.util.Date`；输出格式 `yyyy-MM-dd HH:mm:ss`（由 `JsonConfig`/yml 统一，不在接口里各自格式化）。
- 金额/学分用 `BigDecimal`，比较用 `compareTo`，不用 `==` 或 `equals`。
- 日志用 `@Slf4j`；`log.info("user {} sign up activity {}", userId, activityId)`；异常日志 `log.error("...", e)`。
- **禁止**把 `userPassword`、完整手机号、token 打进日志或 `operation_log.requestParam`（手机号中间四位打码）。

### 5.14 定时任务

- 状态流转必须用条件更新（`WHERE status = 1 AND startTime <= NOW()`），天然幂等，可多实例。
- 单个任务执行时间可控：先 `select` 少量 id，再逐条条件更新；批量上限 200。
- Job 不抛异常中断：单条失败 `log.warn` 继续。
- 任务方法不加 `@Transactional`（除非明确需要整体回滚）。

---

## 6. 数据库操作准则

1. 表结构以 `sql/create_table.sql` 为唯一事实。需要新字段时**停止实现并报告**，不要自己 `ALTER`。
2. 新索引/字段变更只能以增量 DDL 文件提供（如 `sql/patch_YYYYMMDD_xxx.sql`），且需用户确认后执行。
3. 自定义 SQL 放 `resources/mapper/{Entity}Mapper.xml`，`namespace` 与 Mapper 接口全限定名一致。
4. 禁止 `SELECT *` 的自定义查询（`BaseMapper#selectById` 除外）；禁止字符串拼接 SQL（`${}`），只能 `#{}`。
5. 统计类查询（看板、汇总）用 `QueryWrapper` 的 `select("SUM(credit) AS total")` 或 XML 聚合，不要在 Java 里全量拉取再算。
6. 每次涉及写库的模块完成后，执行一次对账：

```sql
SELECT a.id, a.currentParticipants,
       (SELECT COUNT(*) FROM activity_sign_up s
         WHERE s.activityId = a.id AND s.deleteTime IS NULL AND s.status IN (0,1,3)) AS realCnt
FROM activity a WHERE a.deleteTime IS NULL;
```

两边不一致要查清原因再汇报。

---

## 7. 交付要求

### 7.1 每个模块的交付物

| 交付物 | 要求 |
| --- | --- |
| 代码 | Controller + Service 接口 + ServiceImpl + Mapper（+ XML 如需）+ Entity + DTO + VO + Enum（如需） |
| 测试 | 核心 Service 至少 1 个 JUnit5 测试类，或在汇报中列出已手工验证的 3 条用例 |
| 编译 | `mvn clean compile` 通过，0 error、无新增无用 import |
| 接口 | knife4j 中可调通，且有中文 `@Operation`/注释说明（与模板注释风格一致即可） |
| 说明 | 汇报中列出：新增接口清单、用到的错误码、遗留 TODO（必须写明属于哪个阶段） |

### 7.2 完成自检清单（提交前逐条打勾）

- [ ] 没有 `isDelete`、`IdType.ASSIGN_ID`、`DigestUtils.md5` 的残留。
- [ ] 没有 `post`/`thumb`/`favour`/`es` 的引用。
- [ ] 实体字段与 DDL 列一一对应（含 `notification` 无 `updateTime`、`operation_log` 无 `deleteTime`）。
- [ ] 所有写多表方法有 `@Transactional(rollbackFor = Exception.class)`。
- [ ] 名额变更只走 `increase/decreaseParticipants`，DTO 无 `currentParticipants`。
- [ ] 对外分页 `size <= 20`；公开列表强制 `status = 1`。
- [ ] 每个业务失败路径都有明确 `ErrorCode` + 中文提示。
- [ ] 行级权限校验覆盖"改/删/审核/名单/导出"。
- [ ] 快照字段写入正确，且没有任何回填逻辑。
- [ ] 出参不含密码、不含未脱敏手机号。
- [ ] 编译通过、接口调通、对账 SQL 一致。

### 7.3 汇报模板

```
【阶段】M4 报名
【完成】新增接口 3 个：/activitySignUp/add|cancel|my/list/page/vo
【关键实现】名额走 ActivityMapper#increaseParticipants 条件更新；取消后重报走 UPDATE 复用；事务含通知写入
【验证】50 线程抢 10 名额 → 成功 10 / 失败 40(40313)；对账 SQL 一致
【遗留】报名审核待 M7 通知接入后补发通知（已标注 todo，属 M7）
【风险】无
```

汇报要写"做了什么 + 怎么验证的 + 还差什么"，不要贴大段代码。

---

## 8. 禁止事项（违反即视为交付不合格）

1. 修改 `sql/create_table.sql` 或绕过 Mapper 直接连库。
2. 用 `updateById` 更新 `activity` 的计数字段。
3. 用逻辑删除表达"取消报名 / 退出活动"。
4. 在 Controller 写业务判断或多表事务。
5. 忽略 `service.validXxx` 直接落库。
6. 返回 `null`、空集合或 `454545` 之类魔法值表示业务失败。
7. 引入计划外依赖、改包名、改启动类扫描路径。
8. 顺手重构无关代码、批量格式化、改无关注释。
9. 未验证就声称完成（"应该没问题"不算验证）。
10. 在未确认的情况下修改配置里的数据库账号密码、COS 密钥、微信配置。

---

## 9. 变更控制

- 需求与 DDL 冲突时：以 DDL 为准，实现侧适配；确需改库则**停下来提问**，并给出增量 DDL 草案。
- 发现 `plan.md` 某处不可行：先记录"冲突点 + 证据 + 建议方案"，向用户确认后再改文档与代码，不要静默偏离。
- 已交付模块被后续阶段要求改动时：最小改动，且回归该模块原验收用例（至少 A1–A3 中的相关项）。
- 数据库操作不可逆（DROP/TRUNCATE/批量 UPDATE）：一律先 `SELECT` 确认影响范围，并征得用户同意。

---

## 10. 高频陷阱清单

| # | 错误写法 | 正确写法 | 后果 |
| --- | --- | --- | --- |
| 1 | `private Integer isDelete;` + `@TableLogic` | `private Date deleteTime;` + `@TableLogic` | 查询报未知列，全站 500 |
| 2 | `@TableId(type = IdType.ASSIGN_ID)` | `IdType.AUTO` | 自增列被写入雪花值，后续自增跳号/溢出 |
| 3 | `a.setCurrentParticipants(a.getCurrentParticipants()+1); updateById(a)` | 条件 UPDATE | 并发超卖 |
| 4 | 取消后 `save(new SignUp())` | UPDATE 已有记录 | 唯一键冲突 |
| 5 | `if (a.getOrganizerId() == user.getId())` | `.equals()` | 长整型装箱比较失效，越权或误拒 |
| 6 | `catch (DuplicateKeyException e) { return false; }` | 转 `BusinessException(40314)` | 前端拿到"操作失败"无法区分原因 |
| 7 | `queryWrapper.like("activityDesc", kw)` 不加条件 | `like(StringUtils.isNotBlank(kw), ...)` | 空串全表 like，性能崩 |
| 8 | 公开列表不限制 `status` | `eq("status", 1)` | 待审核/已驳回活动被展示 |
| 9 | 从 `user` 表回填 `sign_up.userName` | 只在报名时写快照 | 历史记录失真 |
| 10 | `double` 存学分 | `BigDecimal` | 浮点误差导致汇总对不上 |
| 11 | 定时任务 `update set status=3 where endTime < now()`（无状态条件） | `where status = 2 and endTime <= now()` | 重复流转、覆盖已取消活动 |
| 12 | 通知与报名同事务且未 try-catch | 通知失败不影响主流程 | 通知表异常导致报名失败 |
| 13 | `@Transactional` 加在 private 方法或同类内部调用 | 加在 public 且由外部代理调用 | 事务失效，回滚不生效 |
| 14 | `notification` 实体加 `updateTime` | 不声明该字段 | 插入 SQL 报未知列 |
| 15 | `operation_log` 加 `deleteTime` + `@TableLogic` | 不加 | 日志被逻辑删除，审计断链 |
| 16 | 签到码写死固定值 | 时间片 HMAC，含过期校验 | 可无限期转发，签到失真 |
| 17 | 前端能传 `version` 就信任它做校验 | 服务端读库比较 | 乐观锁被伪造绕过 |
| 18 | 直接用 `Entity` 返回给前台 | VO | 泄露 `userPassword`、审核内部字段 |

---

## 11. 阶段对照速查

| 阶段 | 一句话目标 | 关键验收 |
| --- | --- | --- |
| M0 | 工程对齐新库，删死代码 | 启动无报错、9 表可查、旧表引用清零 |
| M1 | 登录闭环 + 用户管理 | 注册→登录→取当前用户→改资料；越权 40101 |
| M2 | 分类字典 | 5 条种子可查；重复 code 报错；被引用不可删 |
| M3 | 活动生命周期 + 审核 | 0→1→2→3 自动流转；非发起人 40310 |
| M4 | 报名并发正确 | 50 抢 10 恰好 10；取消重报复用记录 |
| M5 | 签到可用 | 过期码 40317、未报名 40315、重复 40316、爽约置 4 |
| M6 | 学分幂等发放 | 重复发放"成功 0/跳过 N"；汇总一致 |
| M7 | 通知触达 | 未读角标增减正确；越权读 40310 |
| M8 | 评价闭环 | 未结束 40318；重复提交覆写 |
| M9 | 审计与看板 | 写操作有日志、参数无密码；趋势数据一致 |
| M10 | 交付验收 | DoD 全项通过，接口文档可用 |
