# R4 签到与门禁 G5 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R4（M5 签到 + G5 门禁 + 爽约 Job） |
| 主题前缀 | `R4-check-in-11-57-01`（plan/task/build 三件套共用，不另取时间戳） |
| 时间 | 2026-12-17 |
| 依据 | [R4-check-in-11-57-01-plan.md](./R4-check-in-11-57-01-plan.md)（已评审，用户批准 D-0～D-10 默认口径） |
| 出口 | **G5（B9 不过不进 R5）**：有效码签到通过、过期/篡改/跨活动码 **40317**、未报名/状态不符 **40315**、重复 **40316**；补签/作废/名单/出码行级权限 40310/40100；作废后重签复用同一 checkin 行 id；爽约 Job 幂等置 4 且不误伤有效签到；业务接口 37→42；固定四步全绿 + 对账 Empty set + 残留为 0 |
| 编码基线 | Spring Boot 2.7.2 / Java 8 / MyBatis-Plus 3.5.2；`map-underscore-to-camel-case: false`（列名即驼峰）；逻辑删除 `deleteTime`（`@TableLogic(value="null", delval="now()")`）；主键 `IdType.AUTO`；全局 Jackson 处理 Date 与 Long→String；无 validation 依赖、无 Redis 签到码 |

> 批准口径锁定：D-0 零 DDL/不跑 create_table.sql/无物理 DELETE，R4/r4 前缀 + 时间戳数据逻辑清理；D-1 迟到窗口 **15 分钟**；D-2 **yml/pom 零 diff**，secret 走 `@Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}")` + 环境变量 `CASP_CHECKIN_SECRET` 覆盖，登记 TD-17；D-3 码 = `HMAC-SHA256(secret, activityId+slot 无分隔符)` 小写 hex 前 6 位，60s 片、±1 容忍、`expireTime=(slot+2)*60s`；D-4 `/manual` 严格仅补签（type 缺省/仅接受 4，落 type=4/status=3），不做爽约 4→3 纠正；D-5 作废行不删、重签按同 id 条件 UPDATE 复用；D-6 Job `0 */5 * * * *`、endTime+30min、有效签到 status IN(1,2,3)，候选/标记双 NOT EXISTS；D-7 分页 pageSize≤20、activityId 必填 + 行级权限、排序白名单；D-8 不做通知/导出/`/mark/absent`/定位端点/statistics 改造；D-9 2 测试类约 11 方法 + T-C00～T-C18 HTTP 取证；D-10 操作人审计缺口登记 TD-18，本轮仅落操作者 IP。

---

## 0. 实施顺序

```
T1 模型层：3 DTO（新建 dto/checkin 子包）+ 2 VO
      ↓
T2 常量 + HMAC 组件：ActivityConstant 追加 6 常量；CheckInCodeManager；CheckInCodeManagerTest
      ↓
T3 报名域扩展：ActivitySignUpMapper(+XML 两条 SQL) + Service/Impl 追加 4 个 CAS/扫描方法
      ↓
T4 签到域：ActivityCheckInService + Impl（/code 出参、/do、/manual、/invalid、分页 VO）
      ↓
T5 ActivityCheckInController（1 GET + 4 POST，IP 在 Controller 取用）
      ↓
T6 SignUpAbsentJob（5 分钟 cron、批量 200、逐 id 隔离）
      ↓
T7 ActivityCheckInServiceTest（约 7 方法：正常/迟到、码/报名门禁、补签作废复用、分页、爽约、OR 口径）
      ↓
T8 mvnw clean compile → mvnw test（基线 15 方法/1 skipped + 新增约 11 ≈ 26/1）→ package
      ↓
T9 启 jar，T-C00～T-C18 curl 取证、openssl 验算、§7.4 对账 SQL、§7.5 残留检索、逻辑清理、停 jar
      ↓
T10 写 build.md（证据 + DV-R4 偏差 + G5 结论），勾选本文件全部 [x]，回写根 plan.md v2.3.1→v2.4 五处 + §9
```

---

## 1. 任务清单（可勾选）

### T1 模型层（5 个新文件）

- [x] `model/dto/checkin/CheckInRequest.java`：`@Data` + `Serializable` + `serialVersionUID=1L`；`Long activityId`、`String code`、`String location`；类头中文 Javadoc（M5 学生签到入参，D-3/D-8）；**无** userId/status/checkInType/ipAddress/快照字段
- [x] `model/dto/checkin/ManualCheckInRequest.java`：`Long activityId`、`Long userId`、`Integer type`（可空，缺省 4，仅接受 4，D-4）；中文 Javadoc
- [x] `model/dto/checkin/CheckInQueryRequest.java`：`@EqualsAndHashCode(callSuper = true)` + `extends PageRequest`；`Long activityId`、`Integer status`、`Integer checkInType`、`String keyword`；**不设 userId**（D-7）
- [x] `model/vo/CheckInCodeVO.java`：`@Data` + `Serializable`；`String code`、`Date expireTime`（`java.util.Date`）；`serialVersionUID=1L`
- [x] `model/vo/CheckInVO.java`：`@Data` + `Serializable`；14 业务字段（id, activityId, userId, signUpId, studentNo, userName, checkInTime, checkInType, checkInCode, location, ipAddress, status, createTime, updateTime；**不含 deleteTime**）+ `String statusText`、`String checkInTypeText`、`String activityTitle`、`Date activityStartTime`、`Date activityEndTime`、`String activityLocation`；`serialVersionUID=1L`；Date 字段沿用全局 Jackson 格式，不加 swagger 注解

### T2 常量 + HMAC 组件 + 纯单测（1 修改 + 2 新文件）

- [x] `constant/ActivityConstant.java` 追加（不改动既有常量）：
  `int CHECK_IN_LATE_TOLERANCE_MINUTES = 15`（D-1，中文注释说明与 HMAC ±1 片的区别）、`int CHECK_IN_CODE_LENGTH = 6`、`int CHECK_IN_TIME_SLOT_SECONDS = 60`、`int CHECK_IN_TIME_SLOT_TOLERANCE = 1`、`int CHECK_IN_CODE_MAX_LENGTH = 32`、`int CHECK_IN_LOCATION_MAX_LENGTH = 250`
- [x] `manager/CheckInCodeManager.java`：`@Component @Slf4j`；构造器注入 `@Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}") String secret`（D-2，默认值标注仅开发）；**不注入任何 Mapper/Service/Redis**
  - `public CheckInCodeVO generate(Long activityId)`：当前 slot 出码 + expireTime=`new Date((slot + 1 + 1) * 60_000L)`（D-3）
  - `public boolean verify(Long activityId, String inputCode)`：null/空白/长度≠`CHECK_IN_CODE_LENGTH` 直接 false；`trim().toLowerCase(Locale.ROOT)`；slot∈[cur-1,cur+1] 逐片 `MessageDigest.isEqual(codeForSlot(...).getBytes(UTF_8), presented.getBytes(UTF_8))`
  - `public String codeForSlot(Long activityId, long slot)`：`message = String.valueOf(activityId) + slot`（**无分隔符**）；`Mac.getInstance("HmacSHA256")` + `SecretKeySpec(secret.getBytes(UTF_8), "HmacSHA256")`；小写 hex 编码（可用 `String.format("%02x", b)` 或手写 char 数组，禁止引 commons-codec 新依赖——Spring 自带或 JDK 实现）；`substring(0,6)`
  - 日志只记 activityId/slot/校验布尔，不打印 secret/完整摘要；Mac 异常包成 `BusinessException(ErrorCode.SYSTEM_ERROR)` 或 IllegalStateException（密钥算法为 JDK 内置，理论不发生）
- [x] `src/test/java/com/yupi/springbootinit/manager/CheckInCodeManagerTest.java`（纯 JUnit5，**不**加 `@SpringBootTest`）：
  - 构造 `new CheckInCodeManager("r4-unit-secret")`
  - `codeFormatAndStableWithinSlot`：`generate(1L).getCode()` 匹配 `^[0-9a-f]{6}$`；同 slot 两次 `codeForSlot(1, slot)` 相等；expireTime 落在 `(slot+2)*60000` 边界（±1000ms）
  - `adjacentSlotsAcceptedAndFarSlotsRejected`：cur-1/cur/cur+1 的码 `verify` true；cur-2/cur+2 false
  - `tamperedCaseAndLengthGuards`：末位翻转 false；大写码 true；null/`""`/`"   "`/长度 5/7 false
  - `activityIsolation`：`codeForSlot(1, slot)` ≠ `codeForSlot(2, slot)`，且活动 2 的码对活动 1 verify false

### T3 报名域扩展（2 修改 Java + 1 新 XML，均为追加式）

- [x] `mapper/ActivitySignUpMapper.java` 追加：
  `List<Long> listAbsentCandidateIds(@Param("beforeTime") Date beforeTime, @Param("limit") int limit)`；
  `int casMarkAbsent(@Param("id") Long id)`；中文 Javadoc（D-6，显式 deleteTime、NOT EXISTS 有效签到）
- [x] 新建 `src/main/resources/mapper/ActivitySignUpMapper.xml`：`<?xml version="1.0" encoding="UTF-8"?>`、`<!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN" "http://mybatis.org/dtd/mybatis-3-mapper.dtd">`、namespace=`com.yupi.springbootinit.mapper.ActivitySignUpMapper`；两条 SQL 严格按 plan §5.6（`&lt;=` 转义、`#{beforeTime}`/`#{id}`/`#{limit}`、列名用库内驼峰 `s.activityId` 等、resultType=`java.lang.Long`；UPDATE 用别名 `activity_sign_up s` 单表更新）
- [x] `service/ActivitySignUpService.java` 追加 4 签名（中文 Javadoc）：
  `boolean casMarkCheckedIn(Long signUpId)`、`boolean casRevertCheckedIn(Long signUpId)`、`List<Long> listAbsentCandidateIds(int limit)`、`boolean casMarkAbsent(Long signUpId)`
- [x] `service/impl/ActivitySignUpServiceImpl.java` 追加实现（不改 R3 既有方法体）：
  - `casMarkCheckedIn`：`new UpdateWrapper<ActivitySignUp>().eq("id",id).eq("status", SignUpStatusEnum.SIGNED_UP.getValue()).set("status", SignUpStatusEnum.CHECKED_IN.getValue()).set("updateTime", new Date())` → `this.update(uw)`（或 `baseMapper.update(null, uw)`，与类内既有 CAS 风格一致）
  - `casRevertCheckedIn`：同构 `eq status=CHECKED_IN(3)` → set `SIGNED_UP(1)`
  - `listAbsentCandidateIds`：`beforeTime = new Date(System.currentTimeMillis() - ActivityConstant.ABSENT_DELAY_MINUTES*60_000L)`；`limit` 钳制 1..500（调用方 Job 传 200）；`baseMapper.listAbsentCandidateIds(beforeTime, limit)`
  - `casMarkAbsent`：`baseMapper.casMarkAbsent(id) == 1`  **【实现以 DV-R4-03 为准，受控偏离本项与禁令 #3/#6】** CAS 成功（返回 1 行）后，在**同一单条本地事务**（方法加 `@Transactional(rollbackFor=Exception.class)`）内追加一次 `activityMapper.decreaseParticipants(activityId)`；CAS 0 行/返回 false 时不动名额（幂等），名额回补 0 行则抛 `OPERATION_ERROR` 回滚 CAS、待 Job 下轮重试。详见 build §8.3/§9.1 与根 plan §2.3 的 DV-R4-03 裁决
  - 改完先 `./mvnw.cmd -q clean compile` 验证 XML 绑定与编译

### T4 签到域服务（2 个新文件）

- [x] `service/ActivityCheckInService.java`：`extends IService<ActivityCheckIn>`；
  `CheckInCodeVO getCheckInCode(Long activityId, User loginUser)`；
  `Boolean doCheckIn(CheckInRequest request, User loginUser, String ipAddress)`；
  `Boolean manualCheckIn(ManualCheckInRequest request, User loginUser, String ipAddress)`；
  `Page<CheckInVO> listCheckInVOPage(CheckInQueryRequest request, User loginUser)`；
  `Boolean invalidCheckIn(IdRequest request, User loginUser)`
- [x] `service/impl/ActivityCheckInServiceImpl.java`（`extends ServiceImpl<ActivityCheckInMapper, ActivityCheckIn>`，`@Slf4j`；`@Resource` 注入 `ActivityService`、`ActivitySignUpService`、`UserService`、`CheckInCodeManager`）：
  - 私有 `requireActivity(Long activityId)`：非空正整数 else 40000；`activityService.getById` null → 40400
  - 私有 `requireOrganizerOrAdmin(Activity, User)`：`userService.isAdmin(user) || activity.getOrganizerId()!=null && activity.getOrganizerId().equals(user.getId())`，否则 40310（Long `.equals`）
  - 私有 `findSignUp(Long activityId, Long userId)`：`activitySignUpService.getOne(new QueryWrapper<ActivitySignUp>().eq("activityId",..).eq("userId",..).last("LIMIT 1"))`（MP 自动带 deleteTime IS NULL）
  - 私有 `findAliveCheckIn(Long activityId, Long userId)`：同构查 `ActivityCheckIn`
  - 私有 `applyCheckInRow(...)`：封装 INSERT / status=4 行复用 UPDATE 两分支（D-5）；复用 `UpdateWrapper.eq("id",old.getId()).eq("status",4)` set 全部业务字段 + updateTime，返回 boolean；新增 `save` 并 catch `DuplicateKeyException` → 40316
  - **getCheckInCode**：requireActivity → 行级权限 → `checkInCodeManager.generate(activityId)`（不校验活动状态、不写库）
  - **doCheckIn**（`@Transactional(rollbackFor=Exception.class)`）：严格按 plan §5.4 八步；参数校验（activityId 正、code 非空白 ≤32、location trim 后 ≤250 超长 40000）；报名 40315/40316 分支；活动进行中 OR 判定失败 40311；verify 失败 40317；旧 checkin `{1,2,3}`→40316、`4`→复用；迟到判定用 `CHECK_IN_LATE_TOLERANCE_MINUTES`；快照优先 signup.studentNo/userName 回退 loginUser；type=1、checkInCode=trim 码、ipAddress；`casMarkCheckedIn` false → 40315 触发回滚；返回 true
  - **manualCheckIn**（`@Transactional`）：activityId/userId 正整数；type 校验（null→4；非空 `CheckInTypeEnum.getEnumByValue` null→40000；`!Integer.valueOf(4).equals(type)`→40000，D-4）；requireActivity + 权限；`userService.getById(userId)` null→40400；报名不存在/status≠1：status=3→40316 否则 40315；旧 checkin 同 D-5；落 type=4/status=3/checkInTime=now/signUpId/快照（signup 优先、目标 User 回退）/ipAddress，code/location 为 null；`casMarkCheckedIn` 必须成功；true
  - **invalidCheckIn**（`@Transactional`）：id 正整数；`getById` checkin null→40400；按 checkin.activityId requireActivity + 权限；条件 `UpdateWrapper.eq("id",id).in("status",1,2,3).set("status",4).set("updateTime",new Date())` → `this.update(uw)` false/0 行 → 40315；signUpId 非空时查 signup，status=3 调 `casRevertCheckedIn`，false → 抛 50001 回滚；signup 不存在/非 3 仅 `log.info` 不阻塞；true（不覆盖 ipAddress、不写 deleteTime）
  - **listCheckInVOPage**：current/pageSize 校验（current≥1、1≤pageSize≤`ActivityConstant.MAX_PAGE_SIZE`=20，否则 40000）；activityId 必填正整数 40000；requireActivity + 权限；`status` 非空须命中 `CheckInStatusEnum` 否则 40000；`checkInType` 非空须命中 `CheckInTypeEnum` 否则 40000；构造 `QueryWrapper<ActivityCheckIn>`：eq activityId、可选 eq status/checkInType、keyword 非空 `and(w -> w.like("studentNo",kw).or().like("userName",kw))`；排序：sortField 过 `SqlUtils.validSortField` 且 ∈ 白名单 `{checkInTime,createTime,id,status}` 用之，否则 `checkInTime`；`"asc".equalsIgnoreCase(sortOrder)` 决定 asc/desc；`page(new Page<>(current,pageSize), qw)`
  - **VO 装配**：`convertToVO`（BeanUtils.copyProperties 或逐字段 set，对照 R3 SignUpVO 风格）填 `CheckInStatusEnum.getEnumByValue(status).getText()` 与 `CheckInTypeEnum...getText()`（注意枚举 getter 实际名，写前 Read 确认）；收集 activityId 集合（单活动场景也走批量方法保持范式），`activityService.listByIds` 建 Map 填 4 个活动冗余字段；返回 `Page<CheckInVO>`（保留 total/current/size/pages，records 替换为 VO）；禁止 N+1

### T5 Controller（1 个新文件）

- [x] `controller/ActivityCheckInController.java`：`@RestController @RequestMapping("/activityCheckIn") @Slf4j`；`@Resource` 注入 `ActivityCheckInService`、`UserService`；中文 Javadoc，不加 swagger 注解（对齐 R3 Controller）
  - `@GetMapping("/code")`：参数 `@RequestParam("activityId") Long activityId`（required=true，缺失由 Spring 抛 MissingServletRequestParameterException → 全局处理；另在 Service 做正数校验）；`getLoginUser`；`ResultUtils.success(service.getCheckInCode(activityId, loginUser))`
  - `@PostMapping("/do")`：`@RequestBody CheckInRequest`；`getLoginUser`；`NetUtils.getIpAddress(request)`（方法加 `HttpServletRequest request` 形参）；返回 `BaseResponse<Boolean>`
  - `@PostMapping("/manual")`：`@RequestBody ManualCheckInRequest`；同上传操作者 IP
  - `@PostMapping("/list/page/vo")`：`@RequestBody CheckInQueryRequest`；`BaseResponse<Page<CheckInVO>>`
  - `@PostMapping("/invalid")`：`@RequestBody IdRequest`；`BaseResponse<Boolean>`
  - 控制器不写业务分支/不直接调 Mapper；成功统一 `ResultUtils.success(true/vo)`

### T6 爽约 Job（1 个新文件）

- [x] `job/SignUpAbsentJob.java`：`@Component @Slf4j`；`@Resource ActivitySignUpService`；常量 `int BATCH_LIMIT = 200`
  - `@Scheduled(cron = "${casp.checkin.absent-job-cron:0 */5 * * * *}")` 注解的 `public void scanAndMarkAbsent()`
  - 结构镜像 `ActivityStatusJob`：外层 try-catch（异常 `log.error("爽约扫描任务异常", e)`，不抛出避免调度器中断）；`List<Long> ids = activitySignUpService.listAbsentCandidateIds(BATCH_LIMIT)`；空列表 debug/info 返回；for 每个 id 独立 try-catch：`boolean ok = activitySignUpService.casMarkAbsent(id)`，ok 时 `log.info("爽约标记成功 signUpId={}", id)`，false 时 info 跳过（竞争/已处理）；单条异常 `log.error("爽约标记失败 signUpId={}", id, e)` 后继续
  - Job 方法**不加** `@Transactional`；不注入 CheckInService（经报名 Mapper XML 的 NOT EXISTS 访问签到表）

### T7 集成测试（1 个新文件）

- [x] `src/test/java/com/yupi/springbootinit/service/ActivityCheckInServiceTest.java`（`@SpringBootTest`，约 7 个 `@Test`）
  - 注入：`ActivityCheckInService`、`ActivitySignUpService`、`SignUpAbsentJob`、`ActivityService`、`UserService`、`ActivityCheckInMapper`
  - 夹具 helper：`createActivity(tag, startOffsetMin, endOffsetMin, needAudit)`（admin id=1 调 `activityService.addActivity`，DTO 字段对照 R3 测试实际用法；报名窗固定 now-1d~now+1d 保证覆盖）；`registerStudent(tag)` → `r4t<ts><n>` / `r4t12345`，返回 User；`signUp(aid, user)` 构造 `SignUpAddRequest` 调 `addSignUp`；`doCheckIn(aid,user,slotOrCurrent)` 用 `CheckInCodeManager`（注入）生成当前码并调 service，IP 传 `"127.0.0.1"`
  - 集合 `createdActivityIds`、`createdUserIds`；`@AfterEach` 按序清理：`activityCheckInMapper.delete(new QueryWrapper<ActivityCheckIn>().in("activityId", ids))` → `activitySignUpService.remove(new QueryWrapper<ActivitySignUp>().in("activityId", ids))` → `activityService.removeByIds(ids)` → `userService.removeByIds(userIds)`；空集合跳过
  - 用例（与 plan §7.3 一一对应）：
    1. `qrCheckInNormalAndLate`：-2min 开始 → checkin status=1/type=1/快照/ip/signUpId 正确、signup=3；-20min 开始 → status=2
    2. `codeGuards`：slot-5 码/篡改码/跨活动码 → `BusinessException` 且 `getCode()==40317`，无 checkin、signup 仍 1；slot-1 码成功（±1 容忍）
    3. `signUpStateGuards`：无报名 40315；构造 signup status=2（UpdateWrapper 条件更新夹具）后 do → 40315；signup=3 重复 do → 40316
    4. `manualInvalidAndReuse`：manual(type=4) 落 3/4 + signup 1→3；重复 40316；type=1 与 99 → 40000；非属主学生调 manual/invalid/list/code → 40310；invalid 后 checkin=4、signup=1；重复 invalid 40315；再 do 成功且 **checkin id 与首次相同**、`selectCount` 未删行=1、signup=3
    5. `pageAndVOAssembly`：多活动多状态/类型/关键字数据；activityId 缺失 40000；pageSize=21 → 40000；status/checkInType/keyword 过滤计数；默认按 checkInTime DESC；VO 的 statusText/checkInTypeText/activityTitle/起止/location 非空正确；非属主 40310
    6. `absentJobMarking`：end=now-31min 活动 + 学生 A/B/C 报名 status=1；B 插有效 checkin（status=1）、C 插 status=4 checkin（直接 mapper.insert 夹具）；`listAbsentCandidateIds(200)` 含 A、C 不含 B；`scanAndMarkAbsent()` 后 A=4、C=4、B=1；对 A `casMarkAbsent` 返回 false（幂等）；再跑 Job 无异常
    7. `inProgressOrRule`：status=2 但时间窗在未来（UpdateWrapper 翻转活动状态夹具）→ do 放行；status=1 且当前在窗口 → 放行；status=1 且 now<start → 40311
  - 断言用 JUnit5 `Assertions` + Spring 测试既有风格；异常断言用 `assertThrows(BusinessException.class, ...)` 后 `assertEquals(ErrorCode.CHECK_IN_CODE_ERROR.getCode(), e.getCode())`（枚举名写前 Read ErrorCode 确认）；测试内不发物理 DELETE

### T8 固定四步构建（G5-6 前段）

- [x] `export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`（Git Bash）
- [x] `./mvnw.cmd -q clean compile` → exit 0、0 error；检查无新增未使用 import、无 XML 解析错误  **【执行说明 / 命令替代】** 为保留 `target/r4-http/` 取证文件与各轮日志，收尾**未运行 `clean`**（clean 会清空 target 证据目录）；主代码与测试源码的编译、XML 绑定已由 `mvn test`（26 方法全绿，日志 `target/r4-full-test-dv03.log`）、`mvn package`（12:54 成功出 jar，`target/r4-package-dv03.log`）及收尾增量 `mvn compile`（`target/r4-compile-dv04.log`）等效证明为 0 错误
- [x] `./mvnw.cmd test` → 基线 **15 方法/1 skipped** 不回归 + 新增（Manager 4 + Service 约 7 = 约 11）全绿；若有用例失败，修复后重跑并在 build 记录轮次；surefire 汇总数摘录进 build
- [x] `./mvnw.cmd -q -DskipTests package` → `target/springboot-init-0.0.1-SNAPSHOT.jar` 时间戳为本次构建

### T9 运行期取证与收尾（证据全文进 build）

- [x] 启动前确认 3306(PID 8048)/6379(PID 30120) LISTENING、8101 空闲；后台启动 jar，stdout/stderr → `target/r4-app.log`；等待约 20–30s；日志无 `BeanCreationException`/`BindingException`/`Invalid bound statement`，记录启动完成行与 SignUpAbsentJob bean 注册（cron 不打印属正常，以 api-docs/行为为准）
- [x] T-C00：admin/r2stu01(id=4)/r2stu02(id=5) 登录取 token（脱敏记录）；注册 `r4stu<毫秒>` 备用（记录 id/账号）
- [x] T-C01：admin 建 C1/C2/C3/C4 四个 `R4-HTTP-*` 活动（时间偏移按 plan §7.2；若活动时间校验拦截历史 startTime，记录 DV-R4 并用管理员更新/SQL 条件调整，不修改生产校验）；完成 6 条报名（C1:4/5、C2:4、C3:5、C4:4/r4stu）并 SQL 记录 SA id 与 status=1
- [x] T-C02/T-C03：GET /code 全矩阵（admin 成功 6 位码+expireTime、学生 40310、匿名 40100、缺参 40000、不存在 40400）；`date +%s`/60 取 slot + openssl 验算当前片一致，记录完整命令与 hex
- [x] T-C04/T-C05：r2stu01 正常签到（SQL 全字段快照）；重复 + slot+1 码重复均 40316，行计数不变
- [x] T-C06：slot-5 过期码、`000000` 篡改码、跨活动码三次 40317；r2stu02 无新增 checkin
- [x] T-C07/T-C08：r4stu 未报 C1 →40315；C4 结束活动 →40311；C2 未开始 →40311；种子 id=1 →40315
- [x] T-C09：r2stu02 在 C3（-20min）签到 → status=2 迟到，SQL 记录
- [x] T-C10：/manual 首次成功（type=4/status=3、SA2→3、IP）、重复 40316、无报名 40315、学生越权 40310、type=1/99 →40000
- [x] T-C11：/list 分页 total=2 + 三筛选 + keyword + 各错误/越权/匿名矩阵；摘录 VO JSON（含 statusText/checkInTypeText/activityTitle）
- [x] T-C12/T-C13：/invalid 成功（CI1 status=4、SA1 3→1、deleteTime NULL）、重复 40315、越权 40310；重新签到同 id 复用、未删行=1、SA1 回 3（分步 SQL 截图/表格）
- [x] T-C14：候选 SELECT 记录 C4 报名；等待/触发 Job（优先用测试已证明；HTTP 运行期可等待一个 5 分钟 cron 点并截取日志，若时间不允许则在 build 明确"Job 行为由 ServiceTest 直调证明 + 运行期仅验证 bean 装配"，作为取证说明而非缺项）；SQL 前后状态表
- [x] T-C15：HTTP 数据清理（活动 /delete；r4stu 与残留按 plan §7.4-6 UPDATE 逻辑删除），记录影响行数；不使用物理 DELETE
- [x] T-C16：`curl http://127.0.0.1:8101/api/v2/api-docs` → `target/r4-api-docs.json`，统计 paths：原始键预期 44（含 `/api/`、`/api/setMenu`），业务 42；逐一核对 5 个 `/api/activityCheckIn/**` 键与 HTTP 方法（GET /code、4×POST）
- [x] T-C17：执行 plan §7.5 十项检索（isDelete/ASSIGN_ID/DigestUtils、Redis in Manager、updateById 状态写、名额方法 0 命中、DTO userId 约束、事务/cron、secret、git diff 边界、api-docs 方法、残留 0）；`git status --short` 与 §6 文件清单核对
- [x] T-C18：执行 plan §7.4 六组对账 SQL 并记录（名额一致性 Empty set、重复未删 checkin Empty、有效签到↔报名 3 一致、报名 3 必有有效签到、R4 状态总览、R4 残留全 0）；停掉 8101 jar（StopCommand 或按 PID），确认 8101 释放、3306/6379 仍 LISTENING；删除 target/r4-c*.json 等含 token 临时文件（r4-app.log 摘证后删除，r4-api-docs.json 可保留至 build 摘证后删除）

### T10 文档回写（收尾强制动作）

- [x] 写 `doc/2026-12-17/R4-check-in-11-57-01-build.md`：实际文件清单（新增/修改，含行数）、关键实现要点、四步命令与 surefire 汇总、T-C00～T-C18 结果表与关键 HTTP 响应/SQL/openssl 原文摘录、api-docs 计数、六组对账结果、§7.5 检索结果、**DV-R4-01～xx 偏差**（无偏差也明确写"无"）、未验证项与原因、R5 交接更新、§10 产出物（三件套链接）
- [x] 勾选本 task 文件全部条目（将 `[ ]` 改 `[x]`，含 T1–T10 所有子项；以实际完成情况为准，未完成项不得勾选并在 build 说明）
- [x] 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) **v2.3.1→v2.4**（先 Read 定位最新行号再 Edit）：
  1. 表头：版本 v2.4、当前阶段 R4 完成/G5 通过、业务接口 37→42、测试数按 surefire 实测、更新日期 2026-12-17
  2. §2.1 追加 R4 行；§2.2 更新 Controller（6→7）、Service（5→6）、Mapper XML（2→3）、DTO/VO（+3/+2）、Job（1→2）、常量/枚举盘点
  3. §2.3 追加 G5 闭环证据段；§2.4 追加 TD-17（HMAC 开发密钥环境变量化，R9）、TD-18（补签/作废操作人审计，R7）
  4. §3 路线图 R4 行、§4 R4 节标记完成并挂三件套相对链接、§7 看板 R4 行/G5 结论
  5. §8 下一步改为 R5 启动指引（接口基数 42→47、status=3 学分来源、R4 交接 8 条）；§9 追加 v2.4 变更记录行（日期/阶段/接口/测试/三件套链接/主要偏差）
- [x] 最终汇报：中文摘要 + 三件套 `computer://` 链接 + G5 结论；**不执行 git commit**

---

## 2. 回滚点

| 粒度 | 手段 |
| --- | --- |
| 新增文件 | 删除 11 个主代码新文件（3 DTO + 2 VO + Manager + Service/Impl + Controller + Job + 1 XML）与 2 个测试类；空目录 `model/dto/checkin/` 一并删除 |
| 修改文件 | `ActivityConstant.java` 删除追加的 6 常量；`ActivitySignUpService.java`/`ActivitySignUpServiceImpl.java`/`ActivitySignUpMapper.java` 删除追加的 4+2 方法声明/实现；这些文件 R1–R3 内容均未提交但可凭本 task 与 R3 task 清单精确 Edit 还原文段；根 plan.md 按 v2.3.1 原文手工还原（编辑前可 `git diff plan.md` 留底） |
| 数据库 | R4 零 DDL，仅经接口/Service/Job/测试产生 DML（checkin 插入/复用更新/作废更新、signup 1↔3 与 Job 1→4）；全部 R4 测试数据逻辑删除（`deleteTime=NOW()`），无物理 DELETE；不改动 id=1/2 活动与 id=1/2/4/5 用户核心字段（HTTP 登录不产生资料变更；若 T-C00 复用 R3 账号仅登录） |
| 进程 | StopCommand 停后台 jar；或按 8101 端口定位本次 java PID 停止；**禁止**停止 PID 30120 Redis 与 PID 8048 MySQL（用户既有进程） |
| 配置 | 本轮 yml/pom 零改动，无需回滚配置；若构建期临时设置环境变量仅存在于单次 Shell 调用，不持久化 |

---

## 3. 禁止事项（与 plan §1.3、agent.md 一致）

1. 不改包名/分层（B1）、不改任何表结构与 Entity（B2）、不新增错误码（40315/40316/40317 已存在）、不新增依赖（B7）、不引 validation（B5）。
2. `CheckInCodeManager` 不依赖 Redis/Mapper/Service（B4 无状态 HMAC）；密钥不打印日志、不写入除代码默认占位与 build 说明外的持久文件；yml/pom 零 diff（D-2）。
3. 签到不动 `currentParticipants`、不调 increase/decrease；状态流转一律带期望状态的条件 UPDATE/XML CAS，禁止 `updateById` 全字段覆盖 signup/checkin 状态；Long 比较用 `.equals`。 **【DV-R4-03 唯一受控例外】** 名额写仅出现在**报名域** `casMarkAbsent` 的 CAS 成功分支（同事务 `decreaseParticipants` 一次，爽约 `1→4` 释放名额）；签到 `/do`、`/manual`、`/invalid` 与 Controller/Job 仍保持 0 次名额写，见 build §8.3。
4. 不实现通知（R6）、学分（R5）、签到导出、`/mark/absent` HTTP 端点、定位签到专用端点、爽约 4→3 纠正、跨活动签到总表、statistics/活动卡片改造（D-4/D-8）。
5. 不执行 `sql/create_table.sql`（含 9 条 DROP）；不做物理 DELETE/TRUNCATE；测试清理只用 MP 逻辑删除或等价 `UPDATE SET deleteTime=NOW()`（D-0/RK-01）。
6. `@Transactional(rollbackFor=Exception.class)` 只加在 do/manual/invalid 三个 public 代理方法；Job 方法与 `casMarkAbsent` 不加整批事务；测试经注入 Bean 调用，禁止同类自调用（agent 陷阱 13）。 **【DV-R4-03 受控偏离】** `casMarkAbsent` 实际额外加了只包裹「单条 CAS + 一次名额回补」的 `@Transactional(rollbackFor=Exception.class)`（非整批事务）；`SignUpAbsentJob` 类与 `scanAndMarkAbsent()` 仍无 `@Transactional`、逐 id try-catch，见 build §8.3/§9.1。
7. 手写 XML 中所有业务表显式 `deleteTime IS NULL`（MP 逻辑删除不作用于手写 SQL）；列名按库内驼峰书写（map-underscore=false）；`#{}` 传参，禁 `${}` 拼接用户输入。
8. 不主动 git commit；`target/r4-*` 临时文件与含 token 的 json 不入库；不向历史归档目录 `doc/2026_12_16/` 写文件；本轮文档只落在 `doc/2026-12-17/`。
9. build 中发现 plan/契约不可行或需偏离 D-1～D-10 时，先在 build 记录 `DV-R4-xx`（冲突点+证据+处置），重大偏离暂停并提请用户确认，不静默改口径。
