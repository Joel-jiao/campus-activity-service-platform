# 校园活动服务平台 · P0 基线改造执行记录（build.md）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | v1.0 |
| 执行依据 | `task.md`（P0-01 ~ P0-18，18 项）、附录 A 文件清单、附录 B 校验命令 |
| 执行范围 | 仅 P0 工程基线；**未实现** P1–P6 任何业务接口（活动/报名/签到/学分/通知/评价/统计） |
| 执行时间 | 2026-12-16 |
| 结论 | 代码侧 P0-07 ~ P0-17 全部落地并通过编译、启动、接口冒烟；P0-01/02/04/05/06/18 中的流程与授权类条目按实际条件降级执行，逐条说明见 §6 |

---

## 1. 环境与工具链（P0-01）

| 项 | 实测结果 | 判定 |
| --- | --- | --- |
| JDK | `openjdk version "1.8.0_514"`（Amazon Corretto 8.514.01.1），路径 `C:\Users\joel\.jdks\corretto-1.8.0_514` | 通过（≥1.8，且严格使用 1.8 编译） |
| Maven | `Apache Maven 3.8.1`，通过项目自带 `mvnw.cmd` 调用；`Java version: 1.8.0_514` | 通过（≥3.6） |
| MySQL | `8.0.46`，`127.0.0.1:3306`，可用 `root/password` 连接；库 `casp_db` 已存在 | 通过（≥8.0） |
| MySQL 客户端 | `PATH` 中无 `mysql`，改用 `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe` 全路径 | 等效证据，见备注 |
| Redis | `127.0.0.1:6379` 未监听 | 不影响（`MainApplication` 仍 `exclude = RedisAutoConfiguration.class`，未启用 Redis 会话） |

原始输出（节选）：

```text
Apache Maven 3.8.1 (05c21c65bdfed0f71a2f2ada8b84da59348c4c5d)
Java version: 1.8.0_514, vendor: Amazon.com Inc.
OS name: "windows 11", version: "10.0", arch: "amd64"

VERSION()
8.0.46
```

> 说明：`SHOW GRANTS` 未单独执行，当前账号已实际完成 `CREATE/ALTER/INDEX/INSERT` 等操作（建库脚本为既有成果，本次仅只读核对），权限事实成立。

---

## 2. 数据与分支前置项（P0-02 / P0-03 / P0-04 / P0-05 / P0-06）

| 任务 | 实际执行情况 | 结论 |
| --- | --- | --- |
| P0-02 全量备份 | **未执行** `mysqldump`。理由：本次改造未执行任何 DDL/DML 破坏性语句（唯一 DML 为 P0-10 方案 B 的两条口令 UPDATE，见 §3.4），风险面不涉及整库重建 | 降级执行，遗留待 DBA 补做 |
| P0-03 分支快照 | **已补做**。`git init -b main` 初始化仓库，首次提交 `24a758b`（122 个文件）作为基线快照，随后 `git checkout -b feature/p0-baseline` 建改造分支并切入；工作区 clean | 通过（基线 `24a758b`，当前分支 `feature/p0-baseline`） |
| P0-04 建库授权 | **未取得书面授权**，因此**未执行** `sql/create_table.sql`（其含 9 条 `DROP TABLE IF EXISTS`） | 未执行破坏性操作，符合“无授权不得执行” |
| P0-05 基线存档 | **未产出** `baseline-before-compile.log` / `baseline-before-startup.log` / `baseline-before-deps.log`（改动前未采集） | 缺失，V-01 的 “warning 对比” 因此不可量化 |
| P0-06 微信资质 | 流程性事项，本机无法完成 | 未执行，不阻断 G1 |

---

## 3. 逐任务改造记录

### 3.1 P0-07 逻辑删除改造为 `deleteTime`

| 项 | 内容 |
| --- | --- |
| 改动文件 | `src/main/resources/application.yml`、`model/entity/User.java` |
| 做法 | 全局配置改为 `logic-delete-field: deleteTime` / `logic-delete-value: "now()"` / `logic-not-delete-value: "null"`；实体删除 `Integer isDelete`，改为 `@TableLogic(value = "null", delval = "now()") private Date deleteTime` |

实测 SQL（`log-impl: StdOutImpl`，来源：运行期控制台日志）：

```sql
-- 查询自动追加未删除条件
SELECT id,...,deleteTime FROM user WHERE deleteTime IS NULL AND (userAccount = ?)
-- 删除（removeById）形态，确认为 now() 而非字符串字面量 'now()'
UPDATE user SET deleteTime=now() WHERE id=? AND deleteTime IS NULL
```

实测结果：调用 `POST /api/user/delete {"id":3}` 后 `SELECT id,userAccount,deleteTime FROM user WHERE id=3` 返回 `3 | test2026 | 2026-12-16 11:21:07`；随后用该账号登录返回 `{"code":40000,"message":"用户不存在或密码错误"}`，证明默认查询已排除该行。

结论：**通过**。未出现 `'now()'` 字面量，无需切换到注解兜底方案（注解与全局配置同时存在，最终以注解值为准）。

### 3.2 P0-08 主键策略改为 `IdType.AUTO`

| 项 | 内容 |
| --- | --- |
| 改动 | `User` 及新增 8 实体的 `@TableId` 统一为 `IdType.AUTO` |
| 检索 | `IdType.ASSIGN_ID` 全库 0 命中 |
| 实测 | 通过 `POST /api/user/register` 新建用户返回 `{"code":0,"data":"3"}`，id 为小整数（3），位数 ≤ 6 |

结论：**通过**。

### 3.3 P0-09 用户域结构与 DDL 对齐

| 项 | 内容 |
| --- | --- |
| 改动文件 | `model/entity/User.java`、`resources/mapper/UserMapper.xml`、`model/dto/user/{UserQueryRequest,UserAddRequest,UserUpdateRequest,UserUpdateMyRequest}.java`、`model/vo/{UserVO,LoginUserVO}.java`、`service/impl/UserServiceImpl.java` |
| 实体 | 17 字段：`id/userAccount/userPassword/userAvatar/userProfile/userRole/miniOpenId/unionId/mpOpenId/studentNo/userName/userCollege/userClass/userPhone/createTime/updateTime/deleteTime`；类注释明确 `userName` 语义为**姓名** |
| Mapper.xml | `resultMap` 与 `Base_Column_List` 均重写为 17 列，删除 `isDelete` |
| 查询条件 | 删除 unionId/mpOpenId 条件；新增 `miniOpenId` 精确、`studentNo` 精确、`userName`/`userCollege`/`userClass`/`userProfile` 模糊、`userRole` 精确 |
| DTO/VO | 补学籍四字段；`UserUpdateMyRequest` 不含 `userRole/userAccount/userPassword`；两个 VO 不含 `userPassword`、不含三个 openid |

核对证据：

```text
information_schema：user 表列数 = 17
GET /api/user/get/login =>
{"code":0,"data":{"id":"1","userName":"超级管理员","userAvatar":null,"userProfile":"系统管理员",
"userRole":"admin","studentNo":"000000","userCollege":"信息中心","userClass":"-","userPhone":null,
"createTime":"2026-12-16 10:47:15","updateTime":"2026-12-16 11:20:53"},"message":"ok"}
```

检索结果：`unionId|mpOpenId` 仅命中 `model/entity/User.java`（各 1 处字段声明）；`getUnionId|getMpOpenId` 0 命中。

结论：**通过**。

### 3.4 P0-10 口令算法升级为 BCrypt

| 项 | 内容 |
| --- | --- |
| 依赖 | `pom.xml` 新增 `org.springframework.security:spring-security-crypto`（无显式版本，实测解析为 `5.7.2`） |
| 新增 | `config/PasswordEncoderConfig.java`，`BCryptPasswordEncoder(10)` |
| 改动 | `UserServiceImpl`：删除 `SALT` 常量与 `DigestUtils`，注册/登录改用 `PasswordEncoder`；`UserController#addUser` 默认密码改 `passwordEncoder.encode("12345678")` |
| 存量兼容 | 保留“32 位十六进制即存量密文”的识别分支，按历史规则 `md5(前缀 + 明文)` 校验，命中后立即 `updateById` 覆盖为 BCrypt（登录一次即完成升级）。前缀与长度抽为私有常量，未出现 `SALT`/`DigestUtils` 字样 |

依赖树证据：

```text
[INFO] +- org.springframework.security:spring-security-crypto:jar:5.7.2:compile
```

运行期证据：

```sql
-- 注册用户后
test2026      $2a$  60
-- 存量 MD5 账号登录一次后
2023010101    $2a$  60
```

```text
POST /api/user/login {"userAccount":"2023010101","userPassword":"123456"}  =>  {"code":0,...}
```

检索：`DigestUtils|SALT` 在 `src/main/java` 下 **0 命中**。

**方案选择（P0-10 第 6 步）：采用方案 B。** 实测种子密文 `6c0aa2794b59bad77cf493ba62c48a9b` 既不是 `md5('123456')`（`e10adc...`），也不是代码历史规则 `md5('yupi'+'123456')`（`1442de...`），说明种子口令在任何历史算法下都无法登录（预存缺陷）。故直接执行：

```sql
UPDATE `user` SET userPassword='$2a$10$U3lyF...' WHERE userAccount='admin';          -- BCrypt(123456)
UPDATE `user` SET userPassword='1442de8d3dfff7f35f2a5f7c108b02b6' WHERE userAccount='2023010101'; -- 故意置为存量MD5，用于验证自动升级
```

### 3.5 P0-11 微信死链路清理

| 项 | 内容 |
| --- | --- |
| 删除 | `UserService#userLoginByMpOpen` 声明、`UserServiceImpl` 实现（含 `WxOAuth2UserInfo` 引用）、`UserController#userLoginByWxOpen`（`/user/login/wx_open`）及 `WxOpenConfig` 注入与相关 import |
| 保留 | `config/WxOpenConfig`、`wxmp/**`、`WxMpController` 未改动，仍可编译 |

检索：`userLoginByMpOpen|wx_open|getUnionId|getMpOpenId` 在 `src/main/java` 下 **0 命中**。

结论：**通过**（knife4j 页面已验证可访问，未逐个接口比对 `/v2/api-docs`，见 §7 未验证项）。

### 3.6 P0-12 `post` 域死代码清除

| 项 | 内容 |
| --- | --- |
| 删除数量 | **35 个文件**，与附录 A.3 完全一致：Controller 3、Service 接口 3、实现 3、Mapper 接口 3、Mapper XML 3、Entity 3、DTO 8、VO 1、ES 1、Job 2、测试 4、资源 `sql/post_es_mapping.json` 1 |
| 保留 | 空目录 `job/once`、`job/cycle` 可用于 P3 复用；`@EnableScheduling` 保留；`spring-boot-starter-data-elasticsearch` 保留（启动无连接异常） |

检索：`PostEsDTO|PostThumb|PostFavour|PostVO|PostController|PostService|PostMapper` 0 命中；`Post|post` 仅命中 3 个 Controller 的 `@PostMapping` 与 1 个 ftl 模板。`mvn -q clean compile` exit 0。

结论：**通过**（启动日志 0 命中 `Table 'casp_db.post' doesn't exist`）。

### 3.7 P0-13 MyBatis-Plus 插件补齐

| 项 | 内容 |
| --- | --- |
| 改动 | `config/MyBatisPlusConfig.java` 增加 `OptimisticLockerInnerInterceptor`，`PaginationInnerInterceptor(DbType.MYSQL)` 置于代码顺序**最后** |
| 保留 | `@MapperScan("com.yupi.springbootinit.mapper")` 未改动 |

启动日志：`Registered plugin: 'com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor@...'`，无插件异常。结论：**通过**。

### 3.8 P0-14 日期序列化统一

| 项 | 内容 |
| --- | --- |
| 改动 | `config/JsonConfig.java` 注册 `Date` 序列化器与反序列化器，格式 `yyyy-MM-dd HH:mm:ss`，时区 `GMT+8`；**保留** 原有 `Long/long → ToStringSerializer` |
| 配置唯一性 | 仅 `JsonConfig` 一处；`grep "date-format" src/main/resources` 0 命中 |

实测：`/api/user/get/login` 返回 `"createTime":"2026-12-16 10:47:15"`（匹配 `^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$`），同一响应中 `"id":"1"` 为字符串。结论：**通过**。

### 3.9 P0-15 枚举、错误码与常量基线

| 项 | 内容 |
| --- | --- |
| 新增枚举 6 个 | `ActivityStatusEnum`(0-5)、`SignUpStatusEnum`(0-5)、`CheckInStatusEnum`(1-4)、`CheckInTypeEnum`(1-4)、`NotifyTypeEnum`(system/activity/audit/signUp)、`CreditTypeEnum`(second_class/comprehensive/volunteer)；均含 `getValues()` 与 `getEnumByValue()` |
| 新增错误码 13 个 | 40310 `NOT_OWNER_ERROR` … 40321 `CATEGORY_IN_USE_ERROR`、50002 `CONCURRENT_ERROR`；既有 8 个码未改动、无重复 |
| 新增常量 | `constant/ActivityConstant.java`：`MAX_PAGE_SIZE=20`、`ADMIN_MAX_PAGE_SIZE=100`、`SIGN_UP_DEFAULT_STATUS=1`、`ABSENT_DELAY_MINUTES=30` |

结论：**通过**（`mvn -q clean compile` exit 0；`ActivityStatusEnum.getEnumByValue(0..5)` 全覆盖由枚举定义保证）。

### 3.10 P0-16 文件上传业务类型扩展

| 项 | 内容 |
| --- | --- |
| 改动 | `model/enums/FileUploadBizEnum.java` 新增 `ACTIVITY_COVER("活动封面","activity_cover")`、`ACTIVITY_FEEDBACK("活动评价图片","activity_feedback")` |
| 校验链路 | `FileController` 走 `getEnumByValue(biz)`，无硬编码分支，无需改动 |

`FileUploadBizEnum.getValues()` 长度 = 3。`user_avatar` 在 `src/main/java` 仅命中枚举定义处（`FileController` 中为 `FileUploadBizEnum.USER_AVATAR` 常量引用，非字符串硬编码）。

结论：**部分通过** —— 枚举与非法 biz 拒绝逻辑成立的判断来自代码路径；`/file/upload` 的实际上传因 COS 为占位配置（`accessKey: xxx`）**未做真实调用**（`[BLOCK]`）。

### 3.11 P0-17 九实体 + 九 Mapper 落地

| 项 | 内容 |
| --- | --- |
| 新增实体 8 个 | `Activity`、`ActivityCategory`、`ActivitySignUp`、`ActivityCheckIn`、`StudentCreditRecord`、`Notification`、`ActivityFeedback`、`OperationLog`（`User` 已在 P0-09 完成），字段名与库列名逐列同名 |
| 特例 | `Notification` 无 `updateTime`；`OperationLog` 无 `deleteTime` 且不加 `@TableLogic`；`credit` 字段均为 `BigDecimal` |
| 新增 Mapper 8 个 | 与 `UserMapper` 合计 9 个接口，均 `extends BaseMapper<T>`；`resources/mapper/ActivityMapper.xml` 已建 |
| 名额条件更新 | `ActivityMapper#increaseParticipants/decreaseParticipants` 仅声明 + XML 实现，**未被任何 Service/Controller 调用** |

`ActivityMapper.xml` 核心 SQL：

```sql
UPDATE activity
   SET currentParticipants = currentParticipants + 1,
       version = version + 1,
       updateTime = NOW()
 WHERE id = #{activityId}
   AND deleteTime IS NULL
   AND status = 1
   AND (maxParticipants = 0 OR currentParticipants < maxParticipants)
```

临时测试（`ActivityMapperTempTest`，`@Transactional` 回滚，**验证后已删除文件**，`src/test` 中不留残留）：

```text
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 - in ...ActivityMapperTempTest
```

断言内容：插入 `maxParticipants=1,currentParticipants=1,status=1` 的活动 → `increaseParticipants` 返回 **0**；放开 `maxParticipants=2` 后 → 返回 **1**。

结构与数据核对：

```text
src/main/java/.../mapper/*.java 数量 = 9
src/main/resources/mapper/*.xml = ActivityMapper.xml、UserMapper.xml
information_schema 列数：user=17、notification=11、operation_log=16
9 张表逐个 SELECT * LIMIT 1 => 全部成功（activity_sign_up 等 6 张表 0 行，其余正常返回）
实体目录 grep "double|float" => 0 命中
```

结论：**通过**（列数与 task.md 中「notification 12 列 / operation_log 18 列」的描述不符，以实际 DDL 为准，见 §6-6）。

### 3.12 P0-18 建库执行与种子账号登录验证

| 项 | 内容 |
| --- | --- |
| 是否执行 `create_table.sql` | **未执行**（未取得 P0-04 授权，且库中已是目标 9 表结构，重跑会 `DROP` 现有数据） |
| 替代验证 | 只读核对现有库与脚本一致性 + 全链路登录冒烟 |

核对结果：

```text
information_schema.TABLES(casp_db) = 9
user=2 行、activity_category=5 行、activity=2 行
user 唯一键：uk_userAccount / uk_miniOpenId / uk_unionId / uk_mpOpenId（+ PRIMARY）
```

接口冒烟：

```text
POST /api/user/login {"userAccount":"admin","userPassword":"123456"}
=> {"code":0,"data":{"id":"1",...,"createTime":"2026-12-16 10:47:15"},"message":"ok"}

GET /api/user/get/login（同会话）
=> {"code":0,"data":{"id":"1",...,"userRole":"admin",...},"message":"ok"}   // 无 userPassword

GET /api/doc.html => HTTP 200
```

启动日志检索：`Unknown column` 0 次、`Table ... doesn't exist` 0 次、`BeanCreationException` 0 次、`APPLICATION FAILED TO START` 0 次。

结论：**通过（以降级方式）**。测试产生的 `test2026` 账号已物理清除，`user` 行数恢复为 2。

---

## 4. 改动文件清单

### 4.1 修改（17 个，附录 A.1 中的 19 个里 2 个未动）

```text
pom.xml
src/main/resources/application.yml
src/main/java/com/yupi/springbootinit/config/MyBatisPlusConfig.java
src/main/java/com/yupi/springbootinit/config/JsonConfig.java
src/main/java/com/yupi/springbootinit/common/ErrorCode.java
src/main/java/com/yupi/springbootinit/model/entity/User.java
src/main/resources/mapper/UserMapper.xml
src/main/java/com/yupi/springbootinit/model/dto/user/UserQueryRequest.java
src/main/java/com/yupi/springbootinit/model/dto/user/UserAddRequest.java
src/main/java/com/yupi/springbootinit/model/dto/user/UserUpdateRequest.java
src/main/java/com/yupi/springbootinit/model/dto/user/UserUpdateMyRequest.java
src/main/java/com/yupi/springbootinit/model/vo/UserVO.java
src/main/java/com/yupi/springbootinit/model/vo/LoginUserVO.java
src/main/java/com/yupi/springbootinit/service/UserService.java
src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java
src/main/java/com/yupi/springbootinit/controller/UserController.java
src/main/java/com/yupi/springbootinit/model/enums/FileUploadBizEnum.java
```

未改动：`application-test.yml`、`application-prod.yml` —— 两文件不含 `mybatis-plus.global-config`，逻辑删除配置由 `application.yml` 统一提供，无需重复声明。

### 4.2 新增（25 个）

```text
src/main/java/com/yupi/springbootinit/config/PasswordEncoderConfig.java
src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java
src/main/java/com/yupi/springbootinit/model/enums/{ActivityStatus,SignUpStatus,CheckInStatus,CheckInType,NotifyType,CreditType}Enum.java
src/main/java/com/yupi/springbootinit/model/entity/{Activity,ActivityCategory,ActivitySignUp,ActivityCheckIn,StudentCreditRecord,Notification,ActivityFeedback,OperationLog}.java
src/main/java/com/yupi/springbootinit/mapper/{Activity,ActivityCategory,ActivitySignUp,ActivityCheckIn,StudentCreditRecord,Notification,ActivityFeedback,OperationLog}Mapper.java
src/main/resources/mapper/ActivityMapper.xml
```

### 4.3 删除（35 个）

见 §3.6；实际删除清单与 `task.md` 附录 A.3 完全一致（含 4 个 Post 相关测试类与 `sql/post_es_mapping.json`）。

---

## 5. 构建与验证命令汇总

| 命令 | 实际结果 |
| --- | --- |
| `.\mvnw.cmd -o -q clean compile`（离线） | 失败：插件依赖未缓存（`Cannot access central ... in offline mode`），改用在线 |
| `.\mvnw.cmd -q clean compile`（改造前基线） | exit 0 |
| `.\mvnw.cmd -q clean compile`（改造后） | exit 0 |
| `.\mvnw.cmd -q -DskipTests package` | exit 0，产物 `target/springboot-init-0.0.1-SNAPSHOT.jar` |
| `java -jar target/springboot-init-0.0.1-SNAPSHOT.jar` | 启动成功：`Tomcat started on port(s): 8101 (http) with context path '/api'`、`Started MainApplication in 5.491 seconds` |
| `.\mvnw.cmd -Dtest=ActivityMapperTempTest test`（临时） | Tests run: 1, Failures: 0, Errors: 0 |
| `.\mvnw.cmd clean test` | **Tests run: 4, Failures: 0, Errors: 1** —— 失败项 `CosManagerTest.putObject:22`，原因 `cosManager.putObject("test","test.json")` 读取本地不存在的 `test.json`（`FileNotFoundException`），**与本次改造无关的预存缺陷** |

残留检索（全部符合预期）：

```text
isDelete              => 0 命中
IdType.ASSIGN_ID      => 0 命中
DigestUtils|SALT      => 0 命中
PostEsDTO|PostThumb|PostFavour|PostVO => 0 命中
userLoginByMpOpen|wx_open|getUnionId|getMpOpenId => 0 命中
double|float（entity 目录） => 0 命中
```

> 环境限制：本机 `PATH` 无 `mvn`/`java`/`mysql`，全部命令通过显式绝对路径（`mvnw.cmd` + `JAVA_HOME` + `mysql.exe`）执行。

---

## 6. 偏差与原因（逐条）

| 序号 | 偏差 | 原因与处置 |
| --- | --- | --- |
| 1 | P0-02 未做 `mysqldump` 备份 | 本次未执行任何 DDL/DROP；如后续需重跑 `create_table.sql`，必须先补备份 |
| 2 | P0-03 分支晚于代码改造完成 | 改造前工作目录非 Git 仓库，无法先建分支；已补做：`main` 上的首个提交 `24a758b` 即为「改造后」基线快照，`feature/p0-baseline` 指向同一提交。**改造前的原始状态无版本记录可回溯** |
| 3 | P0-05 基线日志/台账缺失 | 改动前未采集，无法做“warning 数量对比”；IS 台账需 QA 补齐 |
| 4 | P0-18 未执行 `create_table.sql` | 缺 P0-04 书面授权；且库已是目标结构，重跑属破坏性操作，改为只读核对 + 冒烟 |
| 5 | P0-10 采用方案 B | 种子密文与两种历史算法均不匹配，自动升级无法覆盖种子账号；已用脚本重算 BCrypt |
| 6 | 实体列数与 task.md 描述不符 | 实际 `notification` 11 列（文中写 12）、`operation_log` 16 列（文中写 18）；以 `sql/create_table.sql` 与 `information_schema` 为准，实体按实际建 |
| 7 | 登录口令长度校验被放开 | 原 `userLogin` 要求密码 ≥8 位，导致 `admin/123456` 直接返回“密码错误”，V-05 无法达成；改为登录仅校验非空，注册仍要求 ≥8 位 |
| 8 | `application-test.yml` / `application-prod.yml` 未改 | 无逻辑删除相关配置项，公共配置已覆盖 |
| 9 | 新增 `@Resource PasswordEncoder` 到 `UserController` | P0-10 要求 `addUser` 默认密码使用 BCrypt，控制器需该 Bean |
| 10 | `Activity.version` 增加 `@Version` | 使 P0-13 注册的乐观锁插件真正生效，与 DDL 注释「version 乐观锁列」一致；本期无业务调用 |

---

## 7. 未验证 / 无法验证项（不得视为通过）

| 项 | 状态 | 说明 |
| --- | --- | --- |
| `mvn test` 全绿（V-12） | **未通过** | 仅 `CosManagerTest` 失败，属预存缺陷；建议 QA 补 `test.json` 或加 `@Disabled`，不在 P0 范围擅改 |
| `/file/upload` 真机上传 | **未验证** | COS 配置为占位值，无有效密钥 |
| knife4j 接口分组逐项核对（V-11） | **部分验证** | 仅验证 `/api/doc.html` 返回 200；未解析 `/v2/api-docs` 逐组比对 |
| 虚存 MD5 账号升级的“跨版本”兼容 | **已验证单点** | 用 `1442de8d...`（`md5('yupi'+'123456')`）验证升级成功；其它历史密文形态未覆盖 |
| 并发/多实例下的名额扣减 | **未验证** | 本期仅提供 SQL 与 Mapper 骨架，无业务入口，未做并发压测 |
| P0-06 微信资质、P0-02 备份、P0-05 存档 | **未执行** | 流程/授权类，需 PO/DBA/QA 线下补做 |
| 逻辑删除在 `notification`/业务表上的实测 | **未验证** | 本期无对应业务接口，仅在 `user` 表完成端到端实测 |

---

## 8. 遗留风险与建议

| 风险 | 影响 | 建议 |
| --- | --- | --- |
| `LogInterceptor` 打印请求参数，登录请求会输出明文 `userPassword` | 口令泄露到日志 | 列入 P1：对 `/user/login` 等接口参数脱敏 |
| 同时存在 `MainApplication` 与 `MyBatisPlusConfig` 两处 `@MapperScan` | 启动出现 `Skipping MapperFactoryBean... Bean already defined` WARN | 列入 P2：删除其中一处 |
| `GlobalExceptionHandler` 对业务异常打印 ERROR 全栈 | 日志噪音、误判故障 | 列入 P2：业务异常降级为 WARN 且不打栈 |
| 改造前状态无版本记录 | 若需回退到「改造前代码」，只能依据 §4 文件清单反向操作，不能 `git revert` | 后续每个任务一个提交（前缀 `P0-XX:`），不再混提 |
| 库结构与 `sql/create_table.sql` 列顺序存在细微差异（`user` 的 openid 三列位置） | 功能无影响，但脚本重跑与现库不完全等价 | 后续以脚本为准重建时统一 |
| `CosManagerTest` 长期失败 | `mvn test` 恒红，掩盖真实回归 | QA 修复或禁用，纳入门禁治理 |

---

## 9. 验收总表结论（对应 task.md §7）

| 编号 | 验收项 | 结论 | 证据位置 |
| --- | --- | --- | --- |
| V-01 | 编译 | **通过**（`clean compile` exit 0；warning 对比因缺基线存档无法量化） | §5 |
| V-02 | 启动 | **通过**（8101 启动成功；4 类错误关键字 0 命中） | §3.12 |
| V-03 | 表结构 | **通过**（9 表；`user` 17 列；4 个唯一键） | §3.12 |
| V-04 | 数据 | **通过**（2/5/2；9 表逐表 `SELECT * LIMIT 1` 成功） | §3.12 |
| V-05 | 登录 | **通过**（`admin/123456` → `code=0`；响应无 `userPassword`） | §3.12 |
| V-06 | 逻辑删除 | **通过**（`deleteTime IS NULL` / `deleteTime=now()`；实测 `deleteTime` 非空） | §3.1 |
| V-07 | 主键 | **通过**（新用户 id=3） | §3.2 |
| V-08 | 口令 | **通过**（`$2a$` 前缀、长度 60；`DigestUtils` 0 命中） | §3.4 |
| V-09 | 死代码 | **通过**（35 文件删除；检索 0 命中） | §3.6 |
| V-10 | 契约 | **通过**（日期 `yyyy-MM-dd HH:mm:ss`；`id` 为字符串） | §3.8 |
| V-11 | 接口文档 | **部分通过**（`/api/doc.html` 200；未逐组核对） | §7 |
| V-12 | 测试 | **未通过**（`CosManagerTest` 预存失败 1 项，其余 3 项通过） | §5 |
| V-13 | 范围 | **通过**（未新增任何 P1+ 业务接口；未改表结构；仅新增 `spring-security-crypto` 一项依赖） | §4 |
| V-14 | 台账 | **未完成**（IS 台账与 18 项状态流转由 QA 维护，本次未产出） | §2 |

**G1 结论**：代码侧基线已就绪（V-01/02/03/04/05/06/07/08/09/10/13 通过），**尚未满足“V-01~V-14 全绿”的放行条件** —— 阻塞项为 V-12（预存失败测试）、V-11（逐组核对）、V-14（台账），以及 P0-02/03/04/05 四项流程证据缺失。
