# R5 学生学分与门禁 G6 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R5（M6 学生学分 + G6 门禁；无 Job、无新依赖、无 DDL） |
| 主题前缀 | `R5-student-credit-16-59-53`（plan/task/build 三件套共用，不另取时间戳） |
| 时间 | 2026-12-17 |
| 依据 | [R5-student-credit-16-59-53-plan.md](./R5-student-credit-16-59-53-plan.md)（已评审，用户经审批批准 D-0～D-15 默认口径；审批中无修改意见） |
| 出口 | **G6（B9 不过不进 R6）**：仅 `sign_up.status=3` 者获学分；重复发放返回「成功 0 / 跳过 N」且有效行/id 集合不变；2 线程并发双发放无重复活跃行；`/my/summary` 与 SQL GROUP BY 逐值一致且固定三类型补零；权限码 40100/40101/40310/40000/40400 矩阵正确；导出 7 列 xlsx；业务接口 42→**47**；全量测试 0 Failures/0 Errors；对账 Q1–Q6 通过；R5 数据逻辑清理残留 0；根 plan 回写 v2.5 |
| 编码基线 | Spring Boot 2.7.2 / Java 8（Corretto 8u514）/ MyBatis-Plus 3.5.2 / MySQL 8.0.46；`map-underscore-to-camel-case: false`（**真实列名即驼峰**，严禁写下划线列名）；逻辑删除 `deleteTime`（`@TableLogic(value="null", delval="now()")`）；主键 `IdType.AUTO`；全局 Jackson 处理 Date 与 Long→String；无 validation 依赖（手写 valid + ThrowUtils）；EasyExcel 3.1.1 已在 pom |

> **批准口径锁定（D-0～D-15 逐字压缩，实现不得悄悄改口径；被迫偏离走 DV-R5-NN 并在原行追加标注）**
>
> - **D-0 安全/备份/隔离**：零 DDL、不执行 `sql/create_table.sql`（含 9 条 DROP）、零物理 DELETE/TRUNCATE；T0 先 `mysqldump --login-path=casp` 全量备份到 `target/r5-backup/casp_db-pre-r5-<ts>.sql`（mysqldump 全路径 `/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe`；备份失败不阻塞编码，但 HTTP 写库取证前必须补齐或由用户确认豁免）；测试数据用 `R5`/`r5`/`R5S01-` 前缀+时间戳；清理固定顺序 **学分→签到→报名→活动→R5 用户**，每步先同条件 SELECT 计数、记录影响行数、清理后残留扫描 0；保护 id=1 admin、id=4 `r2stu01`（R3S01）、id=5 `r2stu02`（R3S02）与种子活动 id=1/2，账号 1/4/5 不进任何 DELETE/UPDATE 名单（其 R5 学分随活动 id 集合清理）。
> - **D-1 40320 裁决**：`POST /grant` 永远 HTTP 200 + `CreditGrantResultVO(totalCount,successCount,skipCount)`；全部重复时 `{N,0,N}`，**R5 不抛 40320**（错误码保留给未来单条端点），build 与根 plan §2.3 登记。
> - **D-2 三层幂等（本阶段最关键）**：实测唯一键 `uk_user_activity_credit(userId,activityId,creditType,deleteTime)` 因 deleteTime 可空、MySQL 多 NULL 不冲突，对活跃行无库级去重。故 ① grant 事务首条 `ActivityMapper.selectIdForUpdate`（显式列 `SELECT id, organizerId, credit FROM activity WHERE id=#{id} AND deleteTime IS NULL FOR UPDATE`，禁 `SELECT *`）锁活动行；② 锁内查本活动+类型有效学分 userId 集合，内存判重计入 skip；③ 逐条 insert `try/catch DuplicateKeyException` 兜底计入 skip。新增并发集成测试；登记 **TD-19**（可空 deleteTime 唯一键/多实例，R9 评估生成列唯一索引或分布式锁，本轮零 DDL）。
> - **D-3 候选口径**：候选 = `activity_sign_up` 中 `activityId=? AND status=3 AND deleteTime IS NULL`，按 userId 用 LinkedHashMap 去重；`totalCount=去重后人数`，断言 `totalCount=successCount+skipCount`；不校验活动 status（已结束活动是发放主场景）；活动不存在/已删除才 40400。
> - **D-4 学分取值**：`overrideCredit==null` 取锁内 `activity.credit`；非 null 必须 `0≤x≤99.99` 且 `BigDecimal.scale()≤2`（拒绝 2.345，不静默四舍五入，错误消息「学分最多两位小数」），落库统一 `setScale(2,RoundingMode.HALF_UP)`；允许 0.00；不做差异二次确认。
> - **D-5 权限三码**：匿名→**40100**；登录学生访问 `@AuthCheck(admin)` 的 `/list/page/vo`、`/export`→**40101**；学生对他人活动调 `/grant`（Service 内行级判定，grant **不**加 `@AuthCheck`）→**40310**；发起人本人与 admin 放行；`/my/*` 强制覆盖为登录人 id，请求体夹带 userId 一律忽略。
> - **D-6 查询模型**：`CreditQueryRequest extends PageRequest`，字段 `userId`（仅管理端生效）/`activityId`/`creditType`/`keyword`/`acquireTimeStart`/`acquireTimeEnd`；所有分页端点 pageSize 统一 **1~20**（不引用 ADMIN_MAX_PAGE_SIZE=100）；creditType 非空必须命中枚举否则 40000；时间 start>end →40000；keyword 对 `studentNo`/`userName` 分组 OR 模糊；排序白名单 `acquireTime,createTime,credit,id`，默认 `acquireTime DESC, id DESC`，非法字段回落默认；`CreditVO` = 记录全业务列 + `creditTypeText` + `activityTitle`（批量 IN 装配，禁止 N+1；活动被逻辑删除时 title=null）。
> - **D-7 汇总契约**：独立类 `CreditSummaryVO{BigDecimal totalCredit; Integer totalCount; List<CreditTypeSummaryVO> typeList}` 与 `CreditTypeSummaryVO{String creditType; String creditTypeText; BigDecimal totalCredit; Integer count}`（不用静态内部类）；`typeList` 固定按枚举顺序返回 3 项、无记录补 0；`totalCredit` 为三项数值合计（Javadoc 注明 volunteer 为小时口径、混合单位仅作合计参考，前端以分项为主）；XML `selectTypeSummary` 单表 GROUP BY（显式 `deleteTime IS NULL`、camelCase 别名）；Service 补零合计并用 `selectCount` 交叉校验 totalCount（不一致 warn）。
> - **D-8 导出**：`CreditExcelVO` 7 列（学号、姓名、活动标题、学分、类型中文、获得时间 yyyy-MM-dd HH:mm:ss、备注），样式对齐 `SignUpExcelVO`；条件与管理端分页一致；先 count 拦截 `CREDIT_EXPORT_MAX_ROWS=10000`（新增常量）再 `last("LIMIT 10000")`；sheet 名「学分记录」；文件名 `学分记录-<yyyyMMddHHmmss>.xlsx` + ASCII fallback `student-credit-<ts>.xlsx`，RFC5987 `filename*=UTF-8''`；所有校验（含 @AuthCheck）通过后才写响应流。
> - **D-9 不做通知**：grant 不调用 NotificationService、不写 notification、不新增通知常量；在 build §10 向 R6 交接 afterCommit 通知建议。
> - **D-10 快照/时间/备注**：`studentNo/userName` 优先取报名行快照，缺失 userId 集合一次 `userMapper.selectBatchIds` 兜底；`acquireTime` 显式 `new Date()`；remark `trimToNull`，空串归 null，非空长度 ≤512 否则 40000；createTime/updateTime/deleteTime 不手动 set；插入不设 id。
> - **D-11 测试/取证形态**：新增 **1 个** `StudentCreditServiceTest`（`@SpringBootTest` 真实库，约 10 用例），全量预期 26→约 **36** 方法（35 执行 +1 skipped `CosManagerTest`），以 surefire 实测为准；不构造 10001 行导出上限（常量断言+代码审查，build 注明未自动化重放）；HTTP 用例 **T-CR00～T-CR18**，原始产物落 `target/r5-http/`。
> - **D-12 环境**：新 Shell 必须 `export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；mysql/mysqldump 用全路径或 `export PATH="$PATH:/c/Program Files/MySQL/MySQL Server 8.0/bin"`；HTTP 取证前必须有 Redis（批准本 plan 即授权默认处置：先复查 6379，若仍无监听，Agent 优先尝试定位并后台启动本机 `redis-server`，**只启动不停止**（按用户本机服务对待，与 MySQL 同）；若找不到可执行文件或启动失败，暂停并请用户启动）；8101 取证前必须 FREE，自建 jar 收尾 StopCommand；MySQL(3306/33060，PID 以实测为准，禁杀) 与 Redis(6379，禁杀) 一律不停。
> - **D-13 零变更面**：不改 pom.xml / `application*.yml` / create_table.sql / 启动类 / 全局异常 / 拦截器注册 / 既有 User/Activity/签到/报名行为；允许的既有文件修改恰 **4 个**（`ActivityConstant.java` 追加 R5 段、`ActivityMapper.java`+`ActivityMapper.xml` 追加 `selectIdForUpdate`、`StudentCreditRecordMapper.java` 追加汇总方法）；不新增错误码（40320 已存在但不抛）、不引依赖、不新增 Job、不做学分编辑/作废/申诉/删除端点、不做前端、不做 R7 看板、不做 R6 通知、不做审批流、不 git commit。
> - **D-14 数据隔离/清理时点**：R5 活动由 admin 经 `/activity/add` 创建，id 记录到 `target/r5-http/T-CR04-activity-ids.txt`，并以 `activityTitle LIKE 'R5-%<ts>%'` 反查双保险；清理 SQL 全部带 `activityId IN (R5 ids)` 或主键+前缀条件；user 清理仅 `r5stu01` 按 id + `studentNo LIKE 'R5S01-%'` 双条件，**禁止**不带 id 的前缀 UPDATE 碰 4/5；查询/导出/汇总/对账取证必须在清理前完成。
> - **D-15 收尾回写**：build 完成后根 plan v2.4→**v2.5** 按技能 W1–W10 回写（表头、§2.1、§2.2、§2.3 含 D-1/D-2 裁决引用块、§2.4 新增 TD-19、§3、§4、§7、§8 重写为 R6 指引、§9 变更行），回写后 Grep 旧计数/旧状态一致性。
>
> **计数勘误锁定**：plan §3.1 末行「修改 3 个既有文件」为笔误，其上方清单与 D-13/D-15 均为 **修改 4 个**（StudentCreditRecordMapper.java、ActivityMapper.java、ActivityMapper.xml、ActivityConstant.java）；task/build/根 plan 一律按「新增 12 + 修改 4」计数，该笔误在 build 登记为文档型 **DV-R5-01**（纯计数订正，无方案/行为变更），不改动已批准 plan 原文。

---

## 0. 实施顺序

```
T0 启动复核与开工备份：端口/进程/库只读实测 → target/r5-http + target/r5-backup 目录 → mysqldump 全量备份
      ↓
T1 模型层（7 新文件）：dto/credit 2 个 + vo 5 个（含 CreditExcelVO）
      ↓
T2 数据层（1 新 XML + 修改 4 文件）：ActivityConstant R5 段 → ActivityMapper.selectIdForUpdate(java+xml)
      → StudentCreditRecordMapper.selectTypeSummary(java + 新建 XML)
      ↓
T3 领域层（2 新文件）：StudentCreditService 接口 + StudentCreditServiceImpl
      （grant 行锁/判重/兜底事务、my/admin 分页、summary 补零、export 取数、wrapper/装配/校验）
      ↓
T4 接入层（1 新文件）：StudentCreditController 5 端点（@AuthCheck admin 两端点 + 导出流）
      ↓
T5 测试层（1 新文件）：StudentCreditServiceTest 10 用例（含 CountDownLatch 并发双发放）
      ↓
T6 定向测试：mvnw test -Dtest=StudentCreditServiceTest 全绿（target/r5-retest.log）→ 修复轮次留痕
      ↓
T7 全量测试 + 打包：mvnw test（基线 26 → 实测）→ mvnw package -DskipTests 出 jar
      ↓
T8 运行期取证：jar 冷启动 + T-CR00～T-CR18（api-docs 47 键/权限矩阵/夹具/发放幂等/并发引用/
      汇总比对/导出 xlsx/Q1–Q6 对账），原始证据落 target/r5-http
      ↓
T9 安全收尾：按 D-14 顺序逻辑清理 + 残留 0 扫描 → 合规检索 → StopCommand 停 jar/8101 FREE
      → 删除 token/含口令临时文件并复扫 → 确认 MySQL/Redis 存活
      ↓
T10 文档闭环：写 build.md（§0–§11，DV-R5 登记）→ 勾选本文件全部 [x] → 根 plan 回写 v2.5（W1–W10）
      → 中文汇报（三件套 computer:// 链接 + G6 结论 + 计数 + DV/TD + 环境状态）
```

---

## 1. 任务清单（可勾选）

### T0 启动复核、环境前置与开工备份（先做，不写代码）

- [x] T0.1 新 Shell 导出 `JAVA_HOME` 并记录 `java -version`（Corretto 1.8.0_514）；`git log --oneline -3` 与 `git status --short | wc -l` 复核仍为 HEAD `3173ee8`、R5 代码零改动（`find src -iname '*credit*'` 仅实体/枚举/Mapper 骨架 3 文件）；若发现已有 R5 半成品，按技能「上下文续接」先实测断点，不重复劳动、不重启已停 jar
- [x] T0.2 只读实测并记录：`netstat -ano | grep -E '8101|6379|3306' | grep LISTENING`（8101 应 FREE；3306/33060 LISTENING 且记录 PID；6379 状态如实记录）；`tasklist | grep -i redis`（注意排除 `GameInputRedistService` 误匹配）；无 `.git/index.lock` 残留（若有先查 git/java 进程，不盲目删锁）
- [x] T0.3 用全路径 MySQL 客户端 + `--login-path=casp` 只读核对：`SELECT DATABASE()`（应为 casp_db，防 RK-01）、`SHOW CREATE TABLE student_credit_record\G`、`SHOW INDEX FROM student_credit_record`（唯一键 4 列驼峰）、学分表 COUNT=0、有效 `status=3` 报名 COUNT=0、保留账号 id=1/4/5 与活动 id=1/2 存在且 alive/未删；SQL 中**列名一律驼峰**
- [x] T0.4 创建证据目录 `target/r5-http/`（含 `sql/` 子目录可选）与 `target/r5-backup/`（target 不进 git，收尾不跑 `clean`）
- [x] T0.5 开工备份：`"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe" --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db > target/r5-backup/casp_db-pre-r5-<HHMMSS>.sql 2> target/r5-backup/dump.err`；校验文件非空、尾部含 `Dump completed`、记录字节数与 SHA256；失败则记录错误，**HTTP 写库取证（T8/T-CR04）前必须补齐备份或取得用户豁免**（D-0）
- [x] T0.6 Redis 前置预案确认：若 T0.2 显示 6379 已 LISTENING 则记录来源 PID 即可；若无，按 D-12 先 `which redis-server` / 检查常见安装路径与 Windows 服务，尝试后台启动并 `redis-cli ping` 得 PONG；找不到或启动失败则用 AskUserQuestion 请用户启动本机 Redis，未就绪前可先推进 T1–T7（集成测试是否依赖 Redis 以 T6 实测为准并记录），但 T8 jar 登录取证必须等 Redis 就绪

### T1 模型层（7 个新文件；字段级规格，写前 Read 对齐范本）

- [x] T1.1 先 Read 范本对齐风格：[CheckInQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/checkin/CheckInQueryRequest.java)、[SignUpQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/signup/SignUpQueryRequest.java)、[PageRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/PageRequest.java)、[SignUpVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/SignUpVO.java)、[SignUpExcelVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/SignUpExcelVO.java)、[CheckInVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/CheckInVO.java)；全部新类中文 Javadoc、`@Data`、`Serializable` + `serialVersionUID=1L`，**不加 swagger 注解**（D-13/技能风格）
- [x] T1.2 新建 `model/dto/credit/CreditGrantRequest.java`：`Long activityId`、`String creditType`、`String remark`、`BigDecimal overrideCredit`；每字段中文 Javadoc（含校验口径：必填/枚举/长度 512/0–99.99 两位小数）；不含 userId（发放对象由 status=3 候选决定）
- [x] T1.3 新建 `model/dto/credit/CreditQueryRequest.java`：`@EqualsAndHashCode(callSuper = true)` + `extends PageRequest`；字段 `Long userId`（Javadoc 注明仅管理端 `/list` 生效，`/my` 强制覆盖）、`Long activityId`、`String creditType`、`String keyword`、`Date acquireTimeStart`、`Date acquireTimeEnd`（`java.util.Date`，日期区间闭区间）
- [x] T1.4 新建 `model/vo/CreditGrantResultVO.java`：`Integer totalCount`、`Integer successCount`、`Integer skipCount`；类 Javadoc 注明 `total=success+skip` 自洽口径与 D-1（重复不抛 40320）
- [x] T1.5 新建 `model/vo/CreditTypeSummaryVO.java`：`String creditType`、`String creditTypeText`、`BigDecimal totalCredit`、`Integer count`；该类同时作为 XML `resultType`，必须有无参构造（`@Data` 隐式），字段名与 XML camelCase 别名逐字一致
- [x] T1.6 新建 `model/vo/CreditSummaryVO.java`：`BigDecimal totalCredit`、`Integer totalCount`、`List<CreditTypeSummaryVO> typeList`；类 Javadoc 注明混合单位合计语义（D-7，volunteer 为小时口径，前端以 typeList 分项为主）
- [x] T1.7 新建 `model/vo/CreditVO.java`：与 `StudentCreditRecord` 业务列对应（id/userId/studentNo/userName/activityId/credit/creditType/acquireTime/remark/createTime/updateTime；**不含 deleteTime**）+ `String creditTypeText` + `String activityTitle`；Long id 依赖全局 Jackson 转 String，不在字段加注解
- [x] T1.8 新建 `model/vo/CreditExcelVO.java`：EasyExcel `@ExcelProperty` 7 列，顺序与列名严格为 **学号、姓名、活动标题、学分、类型、获得时间、备注**；`studentNo/userName/activityTitle` 为 String，`credit` 为 BigDecimal（或按 SignUpExcelVO 同款类型），`creditTypeText` String，`acquireTime` 用与 `SignUpExcelVO` 一致的日期注解/格式（Task 期 Read 确认是 `@DateTimeFormat` 还是 EasyExcel converter，保持同款，格式 `yyyy-MM-dd HH:mm:ss`），`remark` String；`@ColumnWidth` 对齐范本；无 swagger 注解

### T2 常量与数据层（1 新 XML + 修改 4 文件，全部追加式）

- [x] T2.1 Read [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) 确认既有 `MAX_PAGE_SIZE=20`/`SIGN_UP_EXPORT_MAX_ROWS=10000` 与 R4 分段位置；在文件末尾 R4 段之后追加 `// ==== R5 学生学分（M6/G6） ====` 分段与 `int CREDIT_EXPORT_MAX_ROWS = 10000;`（中文 Javadoc：学分导出单次上限，与报名导出同值不同域）；**不改动任何既有常量**
- [x] T2.2 Read [ActivityMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityMapper.java) 与 [ActivityMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml) 确认既有方法风格（`increaseParticipants` 等）；在 Mapper 接口追加 `Activity selectIdForUpdate(@Param("id") Long id);`，中文 Javadoc 注明「主键当前读 + X 行锁，仅 grant 事务内调用，返回仅填充 id/organizerId/credit」
- [x] T2.3 在 `ActivityMapper.xml` 追加同名 `<select id="selectIdForUpdate" resultType="com.yupi.springbootinit.model.entity.Activity">`：**显式列** `SELECT id, organizerId, credit FROM activity WHERE id = #{id} AND deleteTime IS NULL FOR UPDATE`（列名驼峰；禁 `SELECT *`，守 agent.md §6.4；`deleteTime IS NULL` 手写 SQL 必须显式）；确认 XML 中 `&`/`<` 转义风格，本条无特殊字符
- [x] T2.4 修改 [StudentCreditRecordMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/StudentCreditRecordMapper.java)：追加 `List<CreditTypeSummaryVO> selectTypeSummary(@Param("userId") Long userId);`（import `org.apache.ibatis.annotations.Param`、`java.util.List`、`CreditTypeSummaryVO`），中文 Javadoc
- [x] T2.5 新建 `src/main/resources/mapper/StudentCreditRecordMapper.xml`：标准 DOCTYPE，namespace 与接口全限定名一致；实现 plan §3.4 的 `selectTypeSummary`（`SELECT creditType AS creditType, IFNULL(SUM(credit),0) AS totalCredit, COUNT(*) AS count FROM student_credit_record WHERE userId=#{userId} AND deleteTime IS NULL GROUP BY creditType`）；确认 `application.yml` 的 `mapper-locations` 覆盖 `classpath*:mapper/*.xml`（Read 复核并记录实际配置键值），若不覆盖须停下报 DV，不得擅自改 yml（D-13）
- [x] T2.6 编译验证数据层绑定：`export JAVA_HOME=... && ./mvnw.cmd -q compile -DskipTests`（日志可重定向 `target/r5-compile-t2.log`）；0 错误、无「Invalid bound statement」；此步不跑 clean（保留 target 证据）

### T3 领域服务层（2 个新文件，核心）

- [x] T3.1 编码前 Read 关键范本与依赖：[ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java)（重点 `listExportRows` L377-L398、`doPage` L403-L410、`buildSignUpVOList` L415-L444、`buildSignUpQueryWrapper` L449-L468、`loadAndCheckActivityOwner` L473-L483、`validatePageRequest` L488-L494；行号以当前文件实测为准）、[ActivitySignUpController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java) L104-L150、[ActivitySignUp.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/ActivitySignUp.java)、[UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java)（确认 `isAdmin(User)` 签名）、[ErrorCode.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/ErrorCode.java)、`ThrowUtils`、`SqlUtils`、`ResultUtils`
- [x] T3.2 新建 `service/StudentCreditService.java`：`extends IService<StudentCreditRecord>`；5 个业务方法签名（中文 Javadoc，参数含 loginUser）：
  1. `CreditGrantResultVO grantCredit(CreditGrantRequest request, User loginUser)`
  2. `Page<CreditVO> listMyCreditVOPage(CreditQueryRequest request, User loginUser)`
  3. `CreditSummaryVO getMySummary(User loginUser)`
  4. `Page<CreditVO> listAdminCreditVOPage(CreditQueryRequest request, User loginUser)`
  5. `List<CreditVO> listExportRows(CreditQueryRequest request, User loginUser)`（导出取数；Controller 负责 copy 到 ExcelVO 与写流，或按 R3 实际分层对齐——以 R3 `listExportRows` 返回 VO 列表、Controller 用 BeanUtils 转换的既有写法为准）
- [x] T3.3 新建 `service/impl/StudentCreditServiceImpl.java`：`@Service @Slf4j`，`extends ServiceImpl<StudentCreditRecordMapper, StudentCreditRecord>`；`@Resource` 注入 `StudentCreditRecordMapper`（baseMapper 亦可）、`ActivityMapper`、`ActivitySignUpService`（或 `ActivitySignUpMapper`，按 R4 测试/调用便利与既有注入风格选择；优先 Service 避免绕过分页逻辑）、`UserMapper`/`UserService`（仅批量兜底与 isAdmin）、`ActivityService`（如需 getById；行锁走 ActivityMapper）
- [x] T3.4 实现私有校验/装配件（对齐 R3 同名范式，禁止复制后留 R3 特定错误文案）：
  - `validateCreditQuery(CreditQueryRequest q)`：current/pageSize 非空兜底（PageRequest 默认 1/10），`current<1` 或 `pageSize<1` 或 `pageSize>20` → `PARAMS_ERROR`(40000)；creditType 非 blank 时 `CreditTypeEnum.getEnumByValue` null → 40000「学分类型非法，可选值 second_class/comprehensive/volunteer」；acquireTimeStart/End 均非空且 start.after(end) → 40000「获得时间区间不合法」
  - `buildCreditQueryWrapper(CreditQueryRequest q)`：严格按 plan §3.3（eq userId/activityId/creditType 条件式；时间 ge/le；keyword 经 `StringUtils.trimToNull` 后 `and(w -> w.like("studentNo",k).or().like("userName",k))` 分组；排序 `SqlUtils.validSortField` + 白名单 `acquireTime/createTime/credit/id`，`"asc".equalsIgnoreCase(sortOrder)` 决定方向，否则默认 `orderByDesc("acquireTime").orderByDesc("id")` 双字段稳定排序）；列名/属性名按 R3 wrapper 实测风格（MP 实体属性名，如 `"userId"`）
  - `buildCreditVOList(List<StudentCreditRecord> records)`：空集合返回 `Collections.emptyList()`；收集非空 activityId 去重 → `activityMapper.selectBatchIds(ids)`（或 activityService.listByIds）一次 IN 建 `Map<Long,Activity>`；逐条 `BeanUtils.copyProperties` 到 `CreditVO`，`creditTypeText = CreditTypeEnum.getEnumByValue(r.getCreditType())` 非空时取 `getText()`（脏数据兜底 null 并 warn，不抛 500），`activityTitle` 取 Map 中活动标题、缺失为 null；**禁止 for 内查库**
  - `doCreditPage(CreditQueryRequest q)`：`Page<StudentCreditRecord> page = new Page<>(current,pageSize)`；`this.page(page, wrapper)`；转 `Page<CreditVO>`（`new Page<>(page.getCurrent(),page.getSize(),page.getTotal())` + `setRecords(buildCreditVOList(...))`），保留 pages
- [x] T3.5 实现 **grantCredit**（`@Transactional(rollbackFor = Exception.class)`，plan §3.2.1 九步，严格按序）：
  1. loginUser 或 id null → `NOT_LOGIN_ERROR`(40100)（正常由拦截器保证，防御性校验）
  2. 基础校验：request 非空；activityId 非 null 且 `>0` 否则 40000；creditType `StringUtils.trimToNull` 后枚举命中（用 trim 后的标准 value 落库）；remark `trimToNull`，长度 >512 → 40000「备注最长 512 字」；overrideCredit 非 null 时 `signum()<0` 或 `compareTo(99.99)>0` 或 `scale()>2` → 40000（scale 判定注意 `BigDecimal` 构造与 `stripTrailingZeros` 边界：`new BigDecimal("2.00").scale()` 为 2、`2.345` 为 3；`0` 与 `0.00` 合法；用 `precision() - scale()` 或直接 scale 规则并在测试覆盖 `100.00` 超限、`-1` 负、`2.345` 三位）
  3. `Activity locked = activityMapper.selectIdForUpdate(activityId)`；null → `NOT_FOUND_ERROR`(40400)「活动不存在或已删除」
  4. 权限：`userService.isAdmin(loginUser) || loginUser.getId().equals(locked.getOrganizerId())`（Long `.equals`，禁止 `==`）；不满足 → `NO_AUTH_ERROR`? **否**——行级越权用 `NOT_OWNER_ERROR`(40310)「无权为该活动发放学分」（D-5，与报名/签到域一致）
  5. 候选查询：`activitySignUpService.list(new QueryWrapper<ActivitySignUp>().eq("activityId",activityId).eq("status", SignUpStatusEnum.CHECKED_IN.getValue()))`（枚举值确认是 Integer 3；MP 自动追加 deleteTime IS NULL）；用 `LinkedHashMap<Long,ActivitySignUp>` 按 userId 去重（保持插入顺序），`totalCount=map.size()`
  6. 已有集合：`this.list(new QueryWrapper<StudentCreditRecord>().select("userId").eq("activityId",activityId).eq("creditType",creditType))` 收集有效记录 userId 到 `Set<Long> existingUserIds`（MP 逻辑删除自动过滤；只 select userId 减传输）
  7. 快照兜底：候选中 `studentNo`/`userName` 任一空白的 userId 去重集合，非空时 `userMapper.selectBatchIds(missingIds)` 一次建 Map（注入 `UserMapper`；只取需要字段亦可 `select(...）`，但遵循项目既有写法）
  8. 遍历 `map.values()`：`existingUserIds.contains(signUp.getUserId())` → skipCount++；否则 new `StudentCreditRecord()` 并 set：userId、activityId、creditType（标准 value）、credit（override 非空则 `overrideCredit.setScale(2,HALF_UP)`，否则 `locked.getCredit()`（活动列 NOT NULL DEFAULT 0.00，若极端为 null 用 `BigDecimal.ZERO` 兜底）并 `setScale(2,HALF_UP)`）、studentNo/userName（优先 signUp 快照 `StringUtils.trimToNull`，缺失再取 user Map 的 studentNo/userName，仍缺失允许 null——列可空）、acquireTime=`new Date()`、remark；`try { this.save(record); successCount++; } catch (DuplicateKeyException e) { skipCount++; log.info("学分唯一键兜底跳过 activityId={}, userId={}, type={}", activityId, uid, creditType); }`（日志禁打印 token/口令；注意 plan §3.2.1 事务语义说明，若实测 catch 后事务被标记 rollback-only/连接 abort，停止并按 DV-R5 上报，切换为行锁+预查单一机制）
  9. 构造并返回 `CreditGrantResultVO(totalCount,successCount,skipCount)`；断言式防御：若 `totalCount != successCount+skipCount` 记 error（理论不可达，不主动抛以免污染事务；以测试锁定自洽）
- [x] T3.6 实现 **listMyCreditVOPage**：`loginUser` 非空（40100）；**在构造 wrapper 前** `request.setUserId(loginUser.getId())`（强制覆盖，忽略夹带，D-5/D-6）；`validateCreditQuery`；`return doCreditPage(request)`
- [x] T3.7 实现 **getMySummary**：loginUser 非空；`List<CreditTypeSummaryVO> rows = baseMapper.selectTypeSummary(loginUser.getId())`；以 `CreditTypeEnum.values()` 顺序建 `LinkedHashMap<String,CreditTypeSummaryVO>` 预置三项零值（`totalCredit=BigDecimal.ZERO`、`count=0`、creditType/creditTypeText 填好），再用 rows 按 creditType merge（匹配到则替换/累加；GROUP BY 每类型至多一行）；`totalCredit` 从 `BigDecimal.ZERO` 累加三项 `getTotalCredit()`（null 安全），`totalCount` 为三项 count 求和；交叉校验 `long dbCount = this.count(new QueryWrapper<StudentCreditRecord>().eq("userId",uid))`，与 totalCount 不等时 `log.warn`（不改变返回）；返回 `CreditSummaryVO`
- [x] T3.8 实现 **listAdminCreditVOPage**：loginUser 非空（注解已保 admin，方法内保留防御）；`validateCreditQuery`（**不覆盖** userId）；`return doCreditPage(request)`
- [x] T3.9 实现 **listExportRows**：与 admin 分页同校验 `validateCreditQuery`；用同一 `buildCreditQueryWrapper`；先 `long cnt = this.count(wrapper)`（注意 wrapper 复用问题：MP QueryWrapper 用于 count 后再用于 list 一般可复用，若实测 SQL 片段/参数冲突则重建两个等价 wrapper 或先 count 再 new 一个；以测试为准）；`cnt > ActivityConstant.CREDIT_EXPORT_MAX_ROWS` → 40000「导出结果超过 10000 条，请缩小筛选范围后重试」；`wrapper.last("LIMIT " + ActivityConstant.CREDIT_EXPORT_MAX_ROWS)`（常量 int 拼接无注入面；禁止拼接用户输入）；`list = this.list(wrapper)`；`return buildCreditVOList(list)`
- [x] T3.10 自查：类/方法中文 Javadoc 完整；无未使用 import；Long 比较全部 `.equals`；无 `updateById` 覆盖状态（本域无状态字段）；多写方法仅 grant 一个且有 `@Transactional(rollbackFor=Exception.class)`；无 `@Transactional` 加在私有方法/Controller；不调用 NotificationService（D-9）；不注入 Redis

### T4 控制层（1 个新文件，薄控制器）

- [x] T4.1 Read [ActivitySignUpController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivitySignUpController.java) 全文（类注解、`getLoginUser` 私有封装或 `userService.getLoginUser(request)` 用法、导出 response 头设置、URLEncoder 写法、`@AuthCheck` import 与 `UserConstant.ADMIN_ROLE`）与 [ActivityCheckInController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityCheckInController.java) 的鉴权分工；新建 `controller/StudentCreditController.java`：`@RestController` + `@RequestMapping("/studentCredit")` + `@Slf4j`；`@Resource StudentCreditService`、`UserService`（若控制器需要 getLoginUser）
- [x] T4.2 `POST /grant`：`@RequestBody CreditGrantRequest request`（默认 required=true，空 body 由全局/校验处理为 40000；与 R3 一致）；取登录用户（`userService.getLoginUser(httpServletRequest)` 或控制器既有私有方法）；`ResultUtils.success(studentCreditService.grantCredit(request, loginUser))`；**不加** `@AuthCheck`（行级在 Service，D-5）
- [x] T4.3 `POST /my/list/page/vo`：`@RequestBody CreditQueryRequest`；登录解析；返回 `BaseResponse<Page<CreditVO>>`
- [x] T4.4 `GET /my/summary`：无入参；从 request/token 解析登录人；返回 `BaseResponse<CreditSummaryVO>`
- [x] T4.5 `POST /list/page/vo`：方法加 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`；`@RequestBody CreditQueryRequest`；登录解析；`BaseResponse<Page<CreditVO>>`
- [x] T4.6 `POST /export`：`@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`；签名 `public void exportCredit(@RequestBody CreditQueryRequest request, HttpServletRequest httpRequest, HttpServletResponse response) throws IOException`；先取 loginUser 并调 `studentCreditService.listExportRows(request, loginUser)` 完成全部校验取数（**任何异常在设置响应头/写流之前抛出**，由全局异常返回 JSON，对齐 R3）；再设置 `ContentType=application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`、`CharacterEncoding=utf-8`、`Content-Disposition`（ASCII fallback `student-credit-<yyyyMMddHHmmss>.xlsx`；中文文件名 `URLEncoder.encode("学分记录-"+ts+".xlsx","UTF-8").replaceAll("\\+","%20")` 并给 `filename*=UTF-8''...`）；`EasyExcel.write(response.getOutputStream(), CreditExcelVO.class).sheet("学分记录").doWrite(excelRows)`，其中 excelRows = VO 列表逐个 `new CreditExcelVO()` + `BeanUtils.copyProperties(vo, row)`（acquireTime 若 copy 类型不一致则按范本手动格式化/转换）；flush
- [x] T4.7 控制器自查：无业务分支/不直接调 Mapper；不吞 IOException；5 个端点路径与 plan §1.1 表逐字一致；无 swagger 注解；编译通过

### T5 集成测试（1 个新文件，约 10 用例）

- [x] T5.1 Read 测试范本 [ActivityCheckInServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java) 全文与 R3 并发测试（`src/test/java/...` 下报名并发类，Grep `CountDownLatch` 定位）；新建 `src/test/java/com/yupi/springbootinit/service/StudentCreditServiceTest.java`：`@SpringBootTest`；`@Resource` 注入 `StudentCreditService`、`StudentCreditRecordMapper`、`ActivityMapper`、`ActivityService`、`ActivitySignUpService`、`UserService`、`UserMapper`（按实际需要）；**类上不加 `@Transactional`**（真实提交 + `@AfterEach` 手工逻辑清理，保证 FOR UPDATE 跨连接互斥，plan §5.1 注）
- [x] T5.2 夹具基建：`createdActivityIds`（线程安全集合如 `Collections.synchronizedList(new ArrayList<>())` 或 CopyOnWriteArrayList）、`createdUserIds`；helper：
  - `createR5Activity(tag, credit)`：优先直接用 `ActivityMapper.insert` 构造最小合法 `Activity`（显式 set 必需列：activityTitle=`R5-<tag>-<ts>-<n>`、organizerId=1、credit、status=3（已结束，允许发放）、startTime/endTime 按当前时间动态偏移（start=now-2d、end=now-1h，避开任何时间窗校验——直接 insert 绕过 Service 校验但列要全，参考 R4 测试夹具实际写法）、activityCategoryId 用种子分类 id（Read 测试范本确认非空约束列）、contactName/contactPhone 等 NOT NULL 列按 DDL/范本补齐；若直接 insert 列不全，则改走 `activityService.addActivity` + `ActivityAddRequest` 合法夹具）；id 回填后加入清理集合
  - `insertSignUp(activityId, userId, status)`：直接 `new ActivitySignUp()` set 必需业务列（activityId/userId/studentNo/userName/status=3 等、报名时间、deleteTime 留空）后 `activitySignUpService.save`（或 mapper.insert）；用于稳定构造 3/3/1 与多状态夹具；id 不单独收集（随活动 in 清理）
  - `createR5Student(tag)`：经 `userService.userRegister` 或测试既有的注册 helper 创建 `r5t<ts><n>` / 学号 `R5S01-<ts6><n>` / 口令 `r5stu12345`，收集 id；若注册接口受验证码/配置影响，按 R3/R4 测试既有方式构造 User 并 BCrypt 加密（不引入新写法）
  - `cleanup()` `@AfterEach`：空集合跳过；严格顺序 `studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>().in("activityId", activityIds))` → `activityCheckInMapper`/`activitySignUpService.remove(in activityId)`（注入对应 Mapper/Service）→ `activityService.removeByIds(activityIds)`（MP 逻辑删除）→ `userService.removeByIds(createdUserIds)`；每步不物理删除；并发用例产生的数据同样被覆盖
- [x] T5.3 用例 1 `grant_onlyCheckedInUsers_successAndFields`：活动 A（credit 2.00）+ 报名 3 条 status=3/3/1（userId 用 id=4、id=5 与一个 R5 学生或直接用 4/5 两个 + 第三条 status=1 用 r5 学生；注意 4/5 账号保留不删，其学分随活动清理）；admin(1) grant second_class → 断言 total=2/success=2/skip=0；`creditMapper.selectList(eq activityId,eq creditType)` 恰 2 行，字段断言 credit  comparesEqual 2.00、type、studentNo/userName 非空（来自 signup 快照）、acquireTime 非空且与 now 差 <60s、deleteTime null、id 非空
- [x] T5.4 用例 2 `grant_repeat_idempotent_zeroSuccessAllSkip`：同参再调两次；第一次重复 `{2,0,2}`、第二次 `{2,0,2}`；记录首次有效行 id 集合，重复后查询 id 集合与行数完全不变
- [x] T5.5 用例 3 `grant_differentType_independentAndOverrideCredit`：grant comprehensive + overrideCredit=3.50 + remark=`R5-UT-覆盖` → `{2,2,0}`，两行 credit=3.50、remark 正确；second_class 2.00 两行不受影响；再发 comprehensive → `{2,0,2}`
- [x] T5.6 用例 4 `grant_invalidParams_throw40000Or40400`：用 `assertThrows(BusinessException.class,...)` + `getCode()` 断言——creditType=null/`"bad"` → 40000；overrideCredit=`new BigDecimal("-1")`/`new BigDecimal("100.00")`/`new BigDecimal("2.345")` → 40000；remark 513 字符（`String.join`/repeat，Java 8 无 `String.repeat`，用 char[] 或循环 StringBuilder）→ 40000；activityId=null/0 → 40000；activityId=99999999（确认不存在且已删也无此 id；若撞物理 id 换更大值）→ 40400；每组失败后断言学分表行数未增加（事务回滚/校验先于写）
- [x] T5.7 用例 5 `grant_permission_ownerAndAdminAllowed_otherStudent40310`：加载 id=4 的 User（`userService.getById(4)`，断言非空）对 organizerId=1 的活动 grant → BusinessException code=40310；admin(1) 对同活动 grant 成功（若与用例 1 数据冲突，用独立活动）；发起人正向：新建活动 organizerId=4（直接 insert 或 UpdateWrapper 改夹具活动 organizer，随活动清理）→ id=4 学生 grant 成功；id=5 对 organizer=4 活动 → 40310
- [x] T5.8 用例 6 `concurrent_doubleGrant_serialized_noDuplicate`（G6-5 核心）：独立活动 + 2 名 status=3 候选（id=4/5 或 R5 学生）；`ExecutorService pool = Executors.newFixedThreadPool(2)` + `CountDownLatch start=new CountDownLatch(1)` + `done=new CountDownLatch(2)` + 线程安全结果/异常集合；两线程在 start.await 后**同时**调 `studentCreditService.grantCredit(req, adminUser)`（传入同一个 admin User 实体即可，Service 不依赖 ThreadLocal；若实测依赖登录上下文则在子线程内 `UserContext.setLoginUser(admin)` 并 finally `UserContext.remove()`——先 Read `UserContext` 与 getLoginUser 链路确认，plan §3.5 预期直接传实体）；`done.await(30,s)`、`pool.shutdown()`；断言异常集合为空；两 result 的 success 之和=2、skip 之和=2、totalCount 均=2；库内该活动+类型有效行恰 2（按 userId 无重复）；输出两结果到测试日志（surefire 可查）；若 FOR UPDATE 未互斥（出现 4 行或 success 和≠2），判失败并按 DV-R5 排查（类级事务/连接池/表引擎）
- [x] T5.9 用例 7 `myPage_forcedSelf_filtersAndPageValidation`：以 id=4 为 loginUser 调 `listMyCreditVOPage`，请求体 setUserId(5) 夹带 → records 全部 userId=4；creditType=second_class 过滤仅该类型；`setCurrent(1);setPageSize(1)` 分页 total 与 records 大小正确；pageSize=21 → 40000；creditType=`bad` → 40000；keyword=`R3S01` 命中 id=4 快照行；返回 VO 的 creditTypeText/activityTitle 非空（活动未删）
- [x] T5.10 用例 8 `summary_groupByType_zeroFillAndTotalMatch`：为 id=4 在至少两个 R5 活动上构造/发放三类型（second_class/comprehensive/volunteer 各 ≥1，可直接 grant 或 mapper.insert 夹具）；调 `getMySummary(user4)` → typeList 恰 3 项且顺序为枚举声明顺序、creditTypeText 为中文；逐值与 `baseMapper.selectTypeSummary(4L)` 及手工 `QueryWrapper` count/sum 比对；对某类型行 MP 逻辑删除后再调 → 该类型补 0 且仍为 3 项；totalCount == `listMyCreditVOPage(pageSize=20)` 的 total
- [x] T5.11 用例 9 `adminList_filtersAndExportRows_mapping`：admin 调 `listAdminCreditVOPage` 覆盖 userId/activityId/creditType/keyword/时间区间（start/end 包住 acquireTime 命中、区间不包为空）；`sortField=credit&sortOrder=asc` 首行 credit 最低；`listExportRows(query, admin)` 行数与 wrapper count 一致、7 个导出源字段映射可从 CreditVO 取得（creditTypeText/activityTitle/acquireTime）；断言 `ActivityConstant.CREDIT_EXPORT_MAX_ROWS == 10000`
- [x] T5.12 用例 10 `grant_afterLogicalDelete_canReGrant`：独立活动 + 候选 N；首次 grant 成功；用 `studentCreditRecordMapper.delete(new QueryWrapper<StudentCreditRecord>().eq("activityId",aid))` 逻辑删除全部学分（MP 置 deleteTime）；再次同参 grant → 成功 N 行（有效行恢复 N、新 id 不同于被删行；验证 NULL 活跃唯一键语义下清理后重发不撞键）；`@AfterEach` 会再次按活动清理。**【受控偏离 · 以 DV-R5-02 为准】** 首轮定向测试（`target/r5-retest.log`，10 用例 8 过 1 失败 1 错误）暴露：本用例首次逻辑删除第一代行后重发第二代，`@AfterEach` 在**同一秒**对第二代行执行 `SET deleteTime=now()`，与第一代删除行在唯一键 `uk_user_activity_credit(userId,activityId,creditType,deleteTime)` 上形成完全相同键值，抛 `DuplicateKeyException: Duplicate entry '351-143-second_class-2026-12-17 18:20:21'`（deleteTime 为秒级 datetime、`delval=now()`）；清理语句整体回滚致活动 143 等 2 条有效学分残留，并连锁使用例 4 的「全表 count=0」断言失败（expected 0 but was 2）。修复（仅测试侧，不改任何已批准口径与断言）：① 用例 10 首次删除断言后增加 `Thread.sleep(1100L)` 使两次逻辑删除的 `now()` 跨秒，仍走 `studentCreditRecordMapper.delete` 的 MP 逻辑删除，`@AfterEach` 顺序与清理方式不变；② 用例 4 的全局 `selectCount(null)=0` 改为「全部非法调用前后计数相等」，消除对执行顺序/库全局为空的隐式依赖；③ 首轮残留（仅 activityId=143、user 351/352、signup 345/346、credit id16/17）已按 D-14 纯逻辑 UPDATE 清理，脚本与输出存 `target/r5-http/sql/T5-residue-cleanup.sql`、`target/r5-http/T5-residue-cleanup.out.txt`（affected credit/signup/activity/user=2/2/1/2，五项残留扫描 0）。第二轮 `target/r5-retest-2.log`：`Tests run: 10, Failures: 0, Errors: 0`（34.224s，RETEST2_EXIT=0），跑完库内有效 R5 行全 0、物理学分行 48 均带 deleteTime。根因与生产边界（R5 无学分撤销/删除端点，HTTP 取证不做「删后重发」，T9 每业务键仅一代删除行）登记 **TD-20**（秒级 deleteTime 入唯一键，未来撤销-快速重发-再撤销或多实例时钟场景需治理），完整「现象/证据→根因→改动→回归/未重放边界」见 build §9。
- [x] T5.13 测试自检：无物理 DELETE、无 `@Disabled`（除非既有 CosManagerTest 模式且说明）、无依赖外部 Redis 的硬编码（若 Spring 上下文启动即连 Redis 失败，记录实测并按 D-12 启动 Redis 后重跑，登记 DV）；异常断言用 BusinessException + ErrorCode code；测试数据全部走收集集合清理

### T6 定向测试（先绿一个类）

- [x] T6.1 `export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；`./mvnw.cmd test -Dtest='StudentCreditServiceTest' > target/r5-retest.log 2>&1; echo "RETEST_EXIT=$?" >> target/r5-retest.log`；要求退出码 0、`Tests run: 10, Failures: 0, Errors: 0`（若用例数微调，以实际 @Test 数为准并在 build 说明）
- [x] T6.2 失败修复循环：读 `target/r5-retest.log` 与 `target/surefire-reports/*StudentCreditServiceTest.txt` 定位（编译错误/SQL 绑定/断言/事务/Redis 连接）；修复后重跑同一命令（日志可滚动为 r5-retest-2.log 等并在 build 记录轮次）；**不得删除断言/skip 用例造绿**；若被迫改变已批准口径，按 DV-R5 流程先在 task 对应行末追加「【受控偏离 · 以 DV-R5-NN 为准】…」再改

### T7 全量测试与打包（G6-10 前段）

- [x] T7.1 全量：`./mvnw.cmd test > target/r5-full-test.log 2>&1; echo "FULL_EXIT=$?" >> target/r5-full-test.log`；原样记录 surefire 汇总行（预期约 `Tests run: 36, Failures: 0, Errors: 0, Skipped: 1`，以实测为准；Skipped 仅允许既有 `CosManagerTest`，若新增 skip 必须说明）；确认 R2–R4 既有用例（含并发报名、签到、HMAC）无回归
- [x] T7.2 打包：`./mvnw.cmd package -DskipTests > target/r5-package.log 2>&1; echo "PKG_EXIT=$?" >> target/r5-package.log`；记录 `target/springboot-init-0.0.1-SNAPSHOT.jar` 字节数与修改时间（应为本次构建；若 package 因测试已跑过可复用，但必须重新出 jar 含 R5 类）
- [x] T7.3 若收尾仅改动注释/文档外代码，用 `./mvnw.cmd compile -DskipTests > target/r5-compile.log 2>&1` 增量等效证明（**不跑 clean**，保护 target/r5-http 与备份）；如执行了 `clean`（原则禁止），必须在 build 说明并重新完成 T8 全部取证。**【执行说明 · T7.3 增量编译条件未触发】** 最终产品代码已由 `./mvnw.cmd package -DskipTests`（[r5-package.log](file:///d:/Code/campus-activity-service-platform/target/r5-package.log) `BUILD SUCCESS`，jar mtime `2026-12-17 18:33:05`）完成全量编译，T8 全部 HTTP 取证均运行于该最终 jar；打包之后仅编辑 Markdown 文档，零 Java/XML/yml/properties 变更（T-CR18b 受保护文件 mtime 与 R5 文件清单佐证），故无需再跑增量 compile；另有 [r5-compile-main.log](file:///d:/Code/campus-activity-service-platform/target/r5-compile-main.log)（`2026-12-17 18:14:21`，Compiling 126 source files，`BUILD SUCCESS`，49.346 s）作为 T2.6 数据层绑定的独立编译证据；全程未执行 `clean`，`target/r5-http/`、备份与日志均保留

### T8 运行期 HTTP 取证与 SQL 对账（T-CR00～T-CR18，证据落 target/r5-http/）

> 纪律：用 `curl.exe`（Git Bash 中避免 curl 别名）；JSON body 一律写文件后 `--data-binary "@target/r5-http/xxx.json"`；每个请求/响应/关键 SQL 输出落文件，文件名以用例号开头；token 存 `token-admin.txt`/`token-stu01.txt`/`token-stu02.txt`（收尾删除）；含口令的登录/注册请求 JSON 同样收尾删除；启动 jar 用后台命令并记录 command id/PID/日志路径。

- [x] T8.0 启动前置：复查 Redis PONG、3306 LISTENING、8101 FREE；后台 `java -jar target/springboot-init-0.0.1-SNAPSHOT.jar > target/r5-app.log 2>&1`（run_in_background 记录 command id）；轮询日志至 `Started MainApplication`（或 Tomcat 8101），记录启动耗时与 PID；检查无 `BeanCreationException`/`BindingException`/`Invalid bound statement`/端口占用；失败则 StopCommand 并读日志修复（重新 package）
- [x] T-CR00 冷启动与 api-docs：`curl.exe -s http://localhost:8101/api/v2/api-docs -o target/r5-http/T-CR00-api-docs.json`；用 python/grep 统计 `paths` 原始键数（预期 49），扣 `/api` 与 `/api/setMenu` 两个历史键 = 业务 **47**；核对 5 个 `/studentCredit/*` path 与方法（POST grant、POST my/list/page/vo、GET my/summary、POST list/page/vo、POST export）均在档；结果写入 `T-CR00-apidocs-count.txt`（原始键清单可保留 JSON）
- [x] T-CR01 匿名负控：无 `X-Login-Token` 依次请求 5 端点（GET summary；4 个 POST 用最小 `{}` body 文件），每个响应保存 `T-CR01-anon-*.json`，断言 JSON `code=40100`（注意 export 匿名时应在写流前被拦截返回 JSON 而非 xlsx）
- [x] T-CR02 学生越权 grant：`r2stu01/r2stu12345`（id=4）登录取 token；对 T-CR04 创建的 admin 活动 R5-A 调 grant → `code=40310`；若构造了 organizer=4 的活动，r2stu01 grant 成功作为发起人正向证据（可选，集成测试已覆盖则 HTTP 可只留 40310）；响应存 `T-CR02-*.json`
- [x] T-CR03 grant 参数矩阵：admin token；逐组 body 文件与响应文件 `T-CR03-*.json`：空 body/`{}`、缺 activityId、activityId=0、activityId=99999999、缺 creditType、creditType=`bad`、overrideCredit=-1、overrideCredit=100.00、overrideCredit=2.345、remark 513 字符；断言对应 40000 或 40400，记录各 message；每组后 SQL 确认无脏行（可合并到 T-CR17）
- [x] T-CR04 夹具链路（先于 T-CR05）：admin 登录（请求体 `T-CR04-login-admin.json` 含口令，收尾删；响应另存后提取 token 到 `token-admin.txt`）；`/activity/add` 创建 **R5-A**（标题 `R5-学分A-<ts>`，credit 2.00，needAudit=0，合法报名/活动时间窗——若 add 校验时间，按 R3/R4 取证实际合法偏移填写并记录）与 **R5-B**（`R5-学分B-<ts>`，credit 0.00，空候选）；响应活动 id 写入 `T-CR04-activity-ids.txt` 并同步 `SELECT id,activityTitle,credit,status,organizerId FROM activity WHERE activityTitle LIKE 'R5-%<ts>%'` 存 `T-CR04-activities.sql.txt`；r2stu01(id=4)/r2stu02(id=5) 登录后各自 `/activitySignUp/add` 报名 A（记录 signup id）；admin 调 `/activityCheckIn/manual`（以 R4 实际契约字段为准：`{activityId,userId}` 或带 checkInType/type）把 4/5 置为 status=3；经 `/user/register` 创建 `r5stu01`/学号 `R5S01-<ts6>`/口令 `r5stu12345`（请求体收尾删），登录报名 A 但**不签到**（status=1）；SQL 快照 A 的报名 `userId,status` 分布恰 3/3/1，存 `T-CR04-signup-status.txt`；同时记录 A 的 `currentParticipants` 初值供 T-CR08 比对
- [x] T-CR05 正常发放：admin grant A `{"activityId":<A>,"creditType":"second_class"}` → 响应 `{totalCount:2,successCount:2,skipCount:0}` 存 `T-CR05-grant-first.json`；执行 plan §4.2 Q1 与整行 SELECT（id,userId,studentNo,userName,activityId,credit,creditType,acquireTime,remark,createTime,deleteTime，驼峰列名）输出 `T-CR05-rows.sql.txt`，摘录两行入 build
- [x] T-CR06 重复幂等：同参再 grant 两次 → 第一次 `{2,0,2}`、第二次 `{2,0,2}`（`T-CR06-grant-repeat1/2.json`）；发放前后 `SELECT id,...` 的有效行 id 列表保存并 diff（`T-CR06-id-diff.txt`），断言 id 集合与行数不变
- [x] T-CR07 不同类型+覆盖值：grant A `comprehensive` + `overrideCredit:3.50` + remark `R5-CR07覆盖` → `{2,2,0}`（`T-CR07-grant-comp.json`）；SQL 核两行 credit=3.50、remark 中文正确；再发同参 → `{2,0,2}`；查询 second_class 两行仍 2.00 未受影响（`T-CR07-rows.sql.txt`）
- [x] T-CR08 资格外/名额不变：SQL 查 r5stu01(status=1) 无学分（Q4 结果 0，`T-CR08-outside.sql.txt`）；发放后再查 A `currentParticipants` 与 T-CR04 初值相等（grant 不写名额）；signup 状态仍为 3/3/1 未被 grant 修改（`T-CR08-signup-unchanged.txt`）
- [x] T-CR09 空候选：admin grant B `second_class` → `code=0` 且 `{totalCount:0,successCount:0,skipCount:0}`，学分表无 B 活动行（`T-CR09-empty.json` + SQL）
- [x] T-CR10 我的成绩单：r2stu01 token；`POST /my/list/page/vo` body `{}` → total=2（second_class+comprehensive），records 含 activityTitle=`R5-学分A-...`、creditTypeText 中文、acquireTime（`T-CR10-my-page.json`）；body 改为夹带 `"userId":5` 与分页 → 结果 userId 仍全为 4（水平越权防护证据 `T-CR10-my-forced.json`）
- [x] T-CR11 我的过滤/分页/校验：creditType=second_class → 1 条；pageSize=1&current=1 → 1 条且 total=2；pageSize=21 → code=40000；creditType=bad → 40000；keyword=R3S01 → 命中 2 条；acquireTimeStart/End 窗口包住与不包各一次（`T-CR11-*.json`）
- [x] T-CR12 汇总 r2stu01：`GET /my/summary` → totalCount=2、totalCredit=5.50、typeList 顺序与值为 第二课堂 second_class 2.00/count1、综测 comprehensive 3.50/count1、志愿时长 volunteer 0/count0；完整响应存 `T-CR12-summary-stu01.json`
- [x] T-CR13 汇总对照：r2stu02 `GET /my/summary` 同构 5.50/2（`T-CR13-summary-stu02.json`）；r5stu01（若已完成注册登录）summary totalCount=0/totalCredit=0 且三项补零结构完整（`T-CR13-summary-r5stu.json`）
- [x] T-CR14 学生管理端越权：r2stu01 token 调 `POST /list/page/vo`（`{}`）与 `POST /export`（`{}`）→ 均 `code=40101`（`T-CR14-admin-*.json`；export 必须是 JSON 错误而非 xlsx）
- [x] T-CR15 admin 全校分页矩阵：admin token；`{}` total≥4（A 的 4 行=2 人×2 类型，B 0）；分别带 userId=4（2 行）、activityId=A + creditType=comprehensive（2 行）、keyword=R3S01（2 行）、acquireTimeStart/End 命中窗口与空窗口、sortField=credit&sortOrder=asc（首行分值最低）；每个响应存 `T-CR15-*.json` 并摘 total/首行 id 到取证表
- [x] T-CR16 admin 导出：`POST /export` body 与 T-CR15 comprehensive 过滤相同，`curl.exe -s -D target/r5-http/T-CR16-headers.txt -o target/r5-http/T-CR16-export.xlsx --data-binary "@..." -H "X-Login-Token: ..." http://localhost:8101/api/studentCredit/export`；校验 HTTP 200、headers 含 `Content-Type: application/vnd.openxmlformats...sheet` 与 `Content-Disposition` 含 `.xlsx` 和 UTF-8 文件名；文件魔数 `PK`、大小记录；`unzip -p T-CR16-export.xlsx xl/sharedStrings.xml`（或 python openpyxl）核对表头 7 列中文与数据行=2（综测 3.50）；命令与输出存 `T-CR16-verify.txt`；工具不可用时记录替代校验（EasyExcel 写出成功日志 + 文件大小/魔数）并在 build 如实说明
- [x] T-CR17 独立验算与对账：执行 plan §4.2 **Q1**（候选 status=3 计数=grant total/success）、**Q2**（`GROUP BY userId,creditType HAVING c>1` → Empty set）、**Q3**（r2stu01/r2stu02 的 GROUP BY 汇总与 T-CR12/13 逐值比对；COUNT 与分页 total 相等）、**Q4**（资格外发放计数=0）、**Q6**（名额前后不变、signup 状态未改）；SQL 与输出统一存 `target/r5-http/T-CR17-reconcile.txt`（可拆 `sql-Q1.sql`…`sql-Q6.sql` + 结果文件）；并发结论引用 T5.8 surefire 报告（HTTP 不重复造并发）；所有手写 SQL 显式 `deleteTime IS NULL`、驼峰列名
- [x] T-CR18a 数据清理（必须在 T-CR00～17 全部取证后）：按 D-14 与 plan §4.3 五步，每步先同条件 SELECT 计数落盘、执行 UPDATE/接口删除并记录 affected rows、再残留扫描：
  1. `UPDATE student_credit_record SET deleteTime=NOW() WHERE activityId IN (<R5 ids>) AND deleteTime IS NULL;`（预期 4 行：A 的 2 人×2 类型；以实际用例为准，含集成测试不写入 HTTP 库之外的额外数据——注意集成测试与 HTTP 共用同一 casp_db，T5 测试数据由 @AfterEach 自清，若有残留先在 T0/清理前核查并按前缀/活动 id 一并纳入）
  2. `activity_check_in` 按 `activityId IN (...)` 逻辑删除（或 R4 接口通道）
  3. `activity_sign_up` 按 `activityId IN (...)` 逻辑删除
  4. `UPDATE activity SET deleteTime=NOW() WHERE id IN (...) AND activityTitle LIKE 'R5-%' AND deleteTime IS NULL;`（双条件）
  5. `UPDATE user SET deleteTime=NOW() WHERE id=<r5stu01 id> AND studentNo LIKE 'R5S01-%';`（执行前 SELECT id,studentNo,userName,userRole 与 `T-CR04-ids.txt` 二次核对；**绝不**对 id=4/5 执行）
  - 清理后 Q5 五表残留扫描（R5 有效行=0），并 SELECT id,deleteTime 确认物理行保留、deleteTime 已置时间戳；全部输出入 `T-CR18-cleanup.txt`
- [x] T-CR18b 合规检索：`git status --short` 与新增/修改文件清单比对（R5 新增 12 + 修改 4；注意 target/ 与 .trae/ 未跟踪不属代码变更）；Grep 核查本轮**零修改** pom.xml、`application*.yml`、`sql/create_table.sql`、`MainApplication.java`、`CorsConfig.java`、`GlobalExceptionHandler.java`（以文件 mtime + `git diff --name-only` 交叉证明；这些文件在 R1–R4 本就处于 M 状态，需用 diff 内容或 mtime 证明 R5 会话未再改）；检索新代码无 `isDelete`/`IdType.ASSIGN_ID`/`DigestUtils|SALT`/`getUnionId|getMpOpenId`/`session_key` 出入库/`@Autowired` 字段注入（沿用 `@Resource` 风格，非强制但对齐）；确认 40320 在 R5 主代码 0 抛出点（仅 ErrorCode 定义存在）
- [x] T-CR18c 停机与环境：用 StopCommand 停止 T8.0 后台 jar（记录 command id），`netstat -ano | grep 8101 | grep LISTENING` 应无输出（若有残留 java PID，核对是本次 jar 后按 PID 停，禁止误杀其他进程）；确认 3306 与 6379 仍 LISTENING（MySQL/Redis 保持运行）
- [x] T-CR18d 凭据清理：用 DeleteFile 删除 `target/r5-http/token-*.txt`、`T-CR04-login-admin.json`、注册请求体等含口令文件、含 token 的其他临时请求/响应（若响应文件内含 loginToken 且已摘录进 build，删除原文件或脱敏；api-docs 不含真实 token 可保留）；删除后用 Grep 在 `target/r5-http/` 与 `target/r5-app.log` 复扫 token 字面值模式 `"loginToken"\s*:\s*"[A-Za-z0-9]{8,}` 与已知 token 前缀，要求 0 命中（api-docs 属性名定义不算值命中）；记录删除文件清单与保留证据文件数

### T9 Build 文档与根 plan 回写（强制收尾）

- [x] T9.1 编写 [R5-student-credit-16-59-53-build.md](./R5-student-credit-16-59-53-build.md)（骨架按技能 doc-blueprints §3，§0–§11 不缺节）：§0 G6-1～G6-10 门禁对照表（每条给测试方法/T-CR/SQL 证据链接，未达不得写达成）；§1 交付物（12 新增 + 4 修改，含行数/职责）；§2 构建与测试（JAVA_HOME、三条命令、surefire 原文汇总、jar 字节/时间、冷启动）；§3 取证环境与夹具（不写明文口令/token）；§4 T-CR00～T-CR18 结果表 + 关键 JSON/SQL 摘录；§5 独立验算（Q3 GROUP BY 比对、并发计数引用、api-docs 扣减口径）；§6 Q1–Q6 对账全文与结果；§7 清理记录（分步影响行数/残留 0/物理保留）；§8 合规检索；§9 DV-R5 偏差（至少含 **DV-R5-01** plan §3.1「3→4」计数笔误的文档订正；实现中任何偏离逐条按「现象/证据→根因→修改文件与行为→回归与未重放边界」登记；无代码偏差也要明确写无）+ 残留风险（TD-19、导出 10001 分支未自动化重放、Redis 实际来源）+ §9.4 凭据清理清单；§10 对 R6 交接（通知 afterCommit 建议、评价模块、47 接口基数、TD-19、保留账号与数据现状、汇总 VO 复用）；§11 证据产物索引（target/r5-http 文件分类、日志、surefire 报告；注明哪些含敏感信息已删）
- [x] T9.2 勾选本 task 文件全部复选框：将实际完成项 `- [ ]` 改 `- [x]`（含 T0–T9 所有子项）；未完成/未重放项不得勾选并在 build §9.3 显式声明边界；受控偏离在原行末保留追加标注（不删改原条目文字）
- [x] T9.3 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) **v2.4→v2.5**：回写前在当前上下文**重新完整 Read 根 plan.md**（不依赖压缩摘要行号），按技能 [root-plan-writeback.md](file:///d:/Code/campus-activity-service-platform/.trae/skills/casp-stage-workflow/references/root-plan-writeback.md) W1–W10 执行：① 表头（版本 v2.5、当前阶段 R5 完成/G6 达成、业务接口 42→47、测试 26→实测数、日期 2026-12-17、技术基线 Redis 实际状态）；② §2.1 追加 R5 交付行（12+4 文件、5 接口、G6 证据、清理结果、DV/TD）；③ §2.2 盘点更新（Controller 7→8、Service 6→7+Impl、Mapper XML 3→4、DTO +2、VO +5、CreditTypeEnum 首次引用、无新 Job、常量/行锁 SQL）；④ §2.3 追加 G6 闭环段 + D-1（40320 不抛）/D-2（NULL 唯一键 + 活动行锁三层幂等）裁决引用块；⑤ §2.4 新增 **TD-19**（可空 deleteTime 唯一键活跃行不去重 + 多实例缺口，R9）；⑥ §3 路线图 R5 行标记完成；⑦ §4 R5 小节改写为已完成并挂三件套相对链接；⑧ §7 看板 R5 行 plan/task/build 链接 + G6 结论；⑨ §8 重写为 **R6 启动指引**（通知 §5.2.7 六端点 + 评价 §5.2.8 四端点，47→? 接口数开工前以归档与 api-docs 复核；通知统一入口/未读数/已读/删除、评价 40318/40319 与重复覆写；R5 通知缺口交接；TD-17/18/19）；⑩ §9 追加 v2.5 变更记录行（格式对齐 v2.4 行：版本、计数、文件、门禁、DV/TD、三件套链接、零 DDL/零物理删除/未 commit）
- [x] T9.4 回写后一致性自检：Grep 根 plan.md 不得残留「R5 | … | 未开始」「R5 … 待产出」「接口 **42 个**（R4 后）」作为当前态（历史变更记录 §9 中的 42 属于历史叙述可保留）；核对 47/测试数/文件名前缀在表头、§2.1、§7、§9 一致；Markdown 链接相对路径可点
- [x] T9.5 最终中文汇报：G6-1～G6-10 结论表、接口/测试计数、三件套 `computer://` 链接（plan/task/build）、关键代码与日志 `file:///` 链接、DV-R5/TD-19 摘要、数据与环境状态（清理 0 残留、jar 已停、8101 FREE、MySQL/Redis 存活、备份位置）、R6 一句话入口；明确**未执行 git commit**（汇报与本勾选同批完成，见会话最终中文汇报）

---

## 2. 回滚点

| 粒度 | 手段 |
| --- | --- |
| 新增文件 | 删除 12 个 R5 新文件：`StudentCreditController`、`StudentCreditService`、`StudentCreditServiceImpl`、`dto/credit/CreditGrantRequest`、`dto/credit/CreditQueryRequest`、`CreditVO`、`CreditGrantResultVO`、`CreditSummaryVO`、`CreditTypeSummaryVO`、`CreditExcelVO`、`mapper/StudentCreditRecordMapper.xml`、`src/test/.../StudentCreditServiceTest`；空目录 `model/dto/credit/` 一并删除 |
| 修改文件 | 4 个追加式修改按本 task T2/T3 精确移除追加段：`ActivityConstant.java`（R5 常量段）、`ActivityMapper.java`/`ActivityMapper.xml`（selectIdForUpdate）、`StudentCreditRecordMapper.java`（selectTypeSummary）；这些文件 R1–R4 内容均未提交但可凭 R4 task 与本 task 清单精确 Edit 还原；根 plan.md 编辑前可 `git diff -- plan.md > target/r5-backup/plan-before-v25.patch` 留底（可选） |
| 数据库 | R5 零 DDL；仅向 `student_credit_record` INSERT 与测试夹具 DML（activity/signup/checkin/user）；全部 R5 数据按 D-14 逻辑删除（物理行保留、deleteTime 置值）；若清理后发现误删，仅限当轮夹具 id 清单用 `UPDATE ... SET deleteTime=NULL WHERE id IN (...)` 恢复；`target/r5-backup/casp_db-pre-r5-<ts>.sql` 为最终兜底（恢复需用户书面授权，不得自行执行覆盖） |
| 进程 | StopCommand 停 T8.0 自建 jar；或按 8101 端口定位本次 java PID 停止；**禁止**停止 MySQL(3306/33060) 与 Redis(6379) 用户既有/本机服务 |
| 配置 | 本轮 pom/yml/sql/启动类/拦截器零改动，无配置回滚；临时环境变量仅存在于单次 Shell 调用不持久化；若 Agent 启动了本机 redis-server，按 D-12 不停止（与 MySQL 同视为本机服务），但需在 build §3/§9 记录其来源/PID/启动命令 |

---

## 3. 禁止事项（与 plan §1.3、D-13、agent.md 一致）

1. 不改包名/分层（B1）、不改任何表结构与实体（B2，StudentCreditRecord.java 零修改）、不新增错误码（40320 已存在但 R5 不抛，D-1）、不引新依赖（B7，EasyExcel 3.1.1 已在）、不引 validation（B5，沿用 validXxx + ThrowUtils）。
2. 不执行 `sql/create_table.sql`（含 9 条 DROP TABLE，RK-01）；不做物理 DELETE/TRUNCATE；测试与清理只用 MP 逻辑删除或带主键+前缀+`deleteTime IS NULL` 条件的 `UPDATE ... SET deleteTime=NOW()`（D-0）；执行任何 SQL 前 `SELECT DATABASE()` 确认 casp_db。
3. 手写 XML/ SQL 列名一律使用库内**驼峰**（`userId/activityId/creditType/acquireTime/studentNo/userName/deleteTime/activityTitle`），`map-underscore-to-camel-case:false`，严禁写下划线列名（17:46 已实测 1054）；手写 SQL 显式 `deleteTime IS NULL`（MP 逻辑删除不作用于手写 SQL）；只用 `#{}` 传参，禁 `${}` 拼接用户输入（`last("LIMIT 10000")` 的 int 常量除外）；自定义 SQL 禁 `SELECT *`（显式列）。
4. 并发幂等只允许 D-2 三层方案（活动行锁 `FOR UPDATE` + 锁内判重 + DuplicateKey 兜底）；禁止把「唯一键 + catch」当作活跃行唯一防线（NULL 不去重）；禁止查-改-写全字段覆盖；grant 是唯一学分写入口，不做学分编辑/作废/删除/审批/申诉端点。
5. 权限三码不得混用：匿名 40100、学生越权管理端注解 40101、学生行级越权 grant 40310；`/my/**` 必须强制覆盖 userId 防水平越权；不得在 grant 加 `@AuthCheck(admin)`（发起人必须可用）。
6. 分页 pageSize 一律 ≤20（含管理端，不引用 100 上限）；导出必须先 count 拦截 10000 再写响应流，错误返回 JSON；排序必须过 `SqlUtils.validSortField` + 白名单。
7. 不接入通知/不写 notification 表/不新增 notifyType（D-9 归 R6）；不新增 Job/cron；不做前端页面；不做 R7 多维看板；不修改 R1–R4 已验收接口行为（4 个追加型文件除外，D-13）。
8. `@Transactional(rollbackFor=Exception.class)` 只加在 grantCredit 等多写 public 代理方法（本阶段仅 grant 有写事务；查询/装配不加）；禁止同类自调用导致代理失效；测试类不加类级 `@Transactional`（保证行锁跨连接真实互斥与真实提交）。
9. 日志/文档/响应中不得出现明文口令、有效 token、session_key；含凭据临时文件收尾用 DeleteFile 删除并 Grep 复扫 0；mysqldump 用 `--login-path=casp`，禁止把口令拼进命令行或写入仓库文件。
10. 不主动 `git add/commit/push`（用户当轮明确要求除外）；不向历史归档目录 `doc/2026_12_16/` 新增/修改文件（plan-backend.md 只读）；本轮三件套只落在 `doc/2026-12-17/`，共用前缀 `R5-student-credit-16-59-53`。
11. 实现期发现 plan/契约不可行、或必须偏离 D-0～D-15 与本 task 口径时：**不涂改已勾选/已写原条目**，在对应行末追加「【受控偏离 · 以 DV-R5-NN 为准】…」，在 build §9 写全现象/证据/根因/改动/回归/未重放边界，并同步根 plan §2.3/§9；重大偏离（零 DDL、权限、幂等、清理范围、凭据）先暂停提请用户确认，不静默改口径。
12. 收尾禁止 `mvn clean`（会清空 `target/r5-http/`、备份与日志证据）；确需 clean 须经用户同意并重新完成全部取证；不得停止本机 MySQL/Redis 进程。
