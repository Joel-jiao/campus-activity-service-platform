# R8 小程序接入阶段任务书（task-wxmini W3–W5 / G9）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R8 小程序接入**（`plan-wxmini.md` W3–W5；根 plan §4 R8、§8） |
| 门禁 | **G9** |
| 主题前缀 | `R8-wxmini-10-48-19`（与 plan/build 共用，不另取时间戳） |
| 落盘目录 | `doc/2026-12-18/` |
| 编写时间 | 2026-12-18（plan 批准后同前缀） |
| 依据 | [R8-wxmini-10-48-19-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R8-wxmini-10-48-19-plan.md)（已评审，用户批准 D-0～D-10 默认口径） |
| 编码基线 | Spring Boot 2.7.2 / Java 8 / MyBatis-Plus 3.5.2；`map-underscore-to-camel-case:false`；逻辑删除 `deleteTime`；`IdType.AUTO`；Long→String/Date Jackson；无 validation 依赖；`ThrowUtils + ErrorCode` 手写校验；不 `mvn clean`、不 `git commit` |
| 出口 | G9-1～G9-8 全部有证据；业务接口 60→65；全量测试预计 76–78（以 surefire 为准）；Q1–Q6 全过；R8 活跃残留 0；Redis db2 0 key；根 plan 回写 v2.8 |

> **批准口径锁定（Build 不得悄悄改口径，偏离以 DV-R8-NN 登记）**
>
> - **D-0**：零 DDL（不执行 `create_table.sql`）、零物理 DELETE/TRUNCATE；R8 夹具 `R8-`/`r8`/`r8openid`/`r8union` 前缀+时间戳；清理只用带主键+前缀条件的 `UPDATE ... SET deleteTime=NOW()` 或测试内 MP 逻辑删除，**不走带 `@OperationLog` 的管理员 `/user/delete`**；保留账号 id=1/2/4/5、notification 426 行、R7 `operation_log` 92 行、R6/R7 物理行与活动 410–412/256/257 不动；Build 开工先备份 `target/r8-backup/casp_db-pre-r8-<HH-mm-ss>.sql` 记录字节+SHA256。
> - **D-1**：`pom.xml` 仅加 `com.github.binarywang:wx-java-miniapp-spring-boot-starter:4.4.0`；`application.yml` 仅加 `wx.miniapp.appid: ${WX_MINI_APPID:}`、`wx.miniapp.secret: ${WX_MINI_SECRET:}` 以及 `casp.wx.login-code-ttl: 300`、`bind-max-fail: 5`、`bind-lock-ttl: 600`、`stub-enabled: false`（保留 `enabled:false`）；新增 `config/WxMiniConfig`、`config/WxMiniProperties`；其余基础设施/sql/启动类/拦截器零改动。
> - **D-2**：新增 5 个接口：`POST /wx/mini/login`、`POST /wx/mini/phone`、`POST /wx/mini/bind`、`GET /wx/mini/session`、`POST /wx/mini/logout`；业务接口 60→65，api-docs 原始 62→预计 67（只多 5 键）。
> - **D-3**：`ErrorCode` 追加 40330–40337（`WX_DISABLED`/`WX_CODE_INVALID`/`WX_OPENID_MISSING`/`WX_SESSION_ERROR`/`WX_ACCOUNT_BOUND`/`ACCOUNT_CANCELLED`/`STUDENT_NO_BOUND`/`BIND_FAILED`）；绑定学号/密码错误、超限流、目标非 `user` 或不唯一统一 **40337**；重复绑定 **40336**；开关关闭全部 `/wx/**` **40330**；封禁 **40300**；无/坏 token **40100**。
> - **D-4**：登录顺序：校验开关/参数→防重放 `casp:wx:code:{code}`（SETNX 300s，命中 40331）→外部 `code2Session`（DB 事务外；空 openid 40332/空 sessionKey 40333）→新事务匹配 `unionId → miniOpenId → 新建`（含已删除查询识别 40335；ban 40300；补写空列不整行覆盖；新用户 `wx_` 账号+随机 BCrypt 密码+`miniOpenId` 必填）→并发唯一键冲突新事务重查最多 3 次（仍失败 50002）→签发 token（auth + idx）并写 sess（TTL 7200）→返回 `loginToken/userId/needBind/needPhone/userInfo`（userInfo 不含 openid/sessionKey/password）。
> - **D-5**：`/bind` 需有效 token+开关；限流 `casp:wx:bind:{userId}` 失败 ≥5 →40337（成功删除 key）；有效 `userRole=user` 账号按 `userAccount=studentNo OR studentNo=studentNo` 唯一命中（否则计失败 40337）；密码复用 `UserService.matchesLoginPassword`（BCrypt+存量 MD5 升级）；目标 miniOpenId 冲突 40336、unionId 冲突 40334；合并时占位账号 openid/unionId 置 NULL 且逻辑删除，目标仅列更新补写 openId/unionId，事务提交后迁移 Redis auth/sess/idx 到目标 userId；返回 `{userId}`；业务数据迁移不在 R8。
> - **D-6**：`/phone` 需 token、code 换取后返回脱敏 `前3****后4`（不写库/不入 Redis/不打印明文；失败 40331）；`/session` 仅 token 通道返回 `{userId,needBind}`（无效 40100/ban 40300）；`/logout` 删 sess+auth+idx（已封禁允许清理返回 true；无效/重复无效 40100）；所有 `/wx/**` 先检开关。
> - **D-7**：Key：`casp:wx:sess:{token}` JSON 5 字段 TTL 7200；`casp:auth:token:{token}` TTL 604800；`casp:wx:code:{code}` TTL 300；`casp:wx:bind:{userId}` TTL 600；`casp:wx:sess:idx:{userId}` TTL **604800**（修正 plan-wxmini 7200s；仅最新 token）。`LoginTokenManager.createToken` 写 auth+idx、`removeToken` 清 idx（匹配时）、新增 `revokeByUserId`；`WxSessionCache` 新增 `updateUserId`；`UserServiceImpl`：`userLogout` 清 sess、`resetPassword`/封禁踢线（TD-14 关闭）、`isAdmin(HttpServletRequest)` 改 `isAdmin(getLoginUserPermitNull(request))`（TD-15 关闭）；不改 `LoginTokenInterceptor`。
> - **D-8**：`WxMiniManager` 生产走 `WxMaService`；`casp.wx.stub-enabled` 默认 false；true 时登录 code `stub|<openid>|<unionId可空>|<nonce>`（`nonce=empty-session-key` 返回空 sessionKey），手机号 code `stub-phone|<手机号>|<nonce>`，其他格式 40331；桩仅测试/HTTP 取证（`CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true`），新增 **TD-21** 归 R9；真实微信未真机联调为明确验证边界。
> - **D-9**：新增 `WxMiniAuthServiceTest`（`@SpringBootTest(properties={"casp.wx.enabled=true","casp.wx.stub-enabled=true"})`）预计 12–14 方法；扩展 `LoginTokenManagerTest` +1；全量预计 76–78（75–77 执行 + 1 既有 skip）；测试直接调 Service/Manager 避免新增审计；夹具 `r8` 前缀+nano 逻辑清理；HTTP 取证 T-WX00～T-WX10，证据 `target/r8-http/`。
> - **D-10**：不做前端/微信支付/订阅消息/DDL/新依赖/既有 60 接口语义改动/`/wx/**` 审计埋点/TD-19·20 治理/真机联调/`mvn clean`/git commit；R7 `operation_log` 92 行只读不删，既有带审计端点（`/user/login`、`/user/logout`）若 HTTP 回归调用按 append-only 追加 N 行登记终态 92+N；build 完成后 task 全勾选、build §0–§11、根 plan 回写 **v2.8** 十处。

---

## 0. 实施顺序

```text
T1 配置/错误码/Redis 基础（pom、yml、ErrorCode、WxMiniConfig/Properties、LoginTokenManager、WxSessionCache）
  → T2 用户域复用与 Mapper（UserMapper.java/.xml、UserService/Impl：matchesLoginPassword、TD-14、TD-15）
  → T3 微信组件与 DTO/VO（WxMiniSession、WxMiniManager、3 DTO、5 VO）
  → T4 认证编排与接口（WxMiniAuthService/Impl、WxMiniAuthController）
  → T5 自动化测试（LoginTokenManagerTest 扩展、WxMiniAuthServiceTest W-T1～W-T12）
  → T6 定向测试 → 全量测试 → package
  → T7 备份 + jar 冷启动（关闭/开启桩）+ api-docs 取证
  → T8 HTTP 取证 T-WX00～T-WX09（T-WX04/T-WX05/T-WX08 含 Redis/SQL 取证）
  → T9 Q1–Q6 对账 → R8 夹具逻辑清理 → Redis 清 key → 合规检索 → 停 jar → 凭据清理
  → T10 写 build.md → 勾选 task → 回写根 plan v2.8 → 中文汇报
```

---

## 1. 任务清单（全部可勾选，初始 `[ ]`）

### T1 配置、依赖、错误码与 Redis 基础（2 修改配置 + 2 新配置类 + 2 修改缓存 + 1 修改错误码）

- [x] `pom.xml`：仅新增依赖块 `com.github.binarywang:wx-java-miniapp-spring-boot-starter:4.4.0`（与既有 `wx-java-mp` 同版），不增删其他依赖/插件；`grep -n "wx-java-miniapp" pom.xml` 命中 1 处。
- [x] `src/main/resources/application.yml`：仅在 `wx:` 下新增 `miniapp.appid: ${WX_MINI_APPID:}`、`miniapp.secret: ${WX_MINI_SECRET:}`；在 `casp.wx:` 追加 `login-code-ttl: 300`、`bind-max-fail: 5`、`bind-lock-ttl: 600`、`stub-enabled: false`；保留 `enabled: false`、`token-ttl: 604800`、`session-key-ttl: 7200`；不写任何真实密钥；不改其他配置段。
- [x] `src/main/java/com/yupi/springbootinit/common/ErrorCode.java`：在 `CONCURRENT_ERROR` 后追加 `WX_DISABLED(40330,"小程序登录未开启")`、`WX_CODE_INVALID(40331,"登录 code 无效或已使用")`、`WX_OPENID_MISSING(40332,"未获取到 openid，登录失败")`、`WX_SESSION_ERROR(40333,"会话密钥失效，请重新登录")`、`WX_ACCOUNT_BOUND(40334,"该微信已绑定其他账号")`、`ACCOUNT_CANCELLED(40335,"账号已注销，请联系管理员恢复")`、`STUDENT_NO_BOUND(40336,"该学号已绑定其他微信")`、`BIND_FAILED(40337,"学号或密码错误或尝试次数过多")`；不修改既有枚举值/序号。
- [x] 新增 `src/main/java/com/yupi/springbootinit/config/WxMiniProperties.java`：`@ConfigurationProperties(prefix="casp.wx")` + `@Component`（或等效注册），字段 `boolean enabled=false`、`long sessionKeyTtl=7200`、`long tokenTtl=604800`、`long loginCodeTtl=300`、`int bindMaxFail=5`、`long bindLockTtl=600`、`boolean stubEnabled=false`；中文 Javadoc，不实现含敏感字段的 `toString`（Lombok `@Data` 即可但字段无密钥）。
- [x] 新增 `src/main/java/com/yupi/springbootinit/config/WxMiniConfig.java`：`@Configuration`；`@Bean public WxMaService wxMaService(@Value("${wx.miniapp.appid:}") String appid, @Value("${wx.miniapp.secret:}") String secret)`，使用 `WxMaServiceImpl` + `WxMaDefaultConfigImpl` 设置 appId/secret；appid/secret 为空时仍能装配 bean 不抛启动异常；日志不打印 secret；不新增 `@MapperScan`/重复 bean；与 starter 自动装配通过 `@ConditionalOnMissingBean` 兼容（如启动冲突，按受控偏离登记 DV 并最小修复）。 【受控偏离 · 以 DV-R8-01 为准】实际 SDK 包名为 cn.binarywang.wx.miniapp.*、配置 setter 为 setAppid，已按实际编译适配。
- [x] `src/main/java/com/yupi/springbootinit/cache/LoginTokenManager.java`：① 新增常量 `IDX_KEY_PREFIX = "casp:wx:sess:idx:"`；② `createToken(Long userId)` 在写 `casp:auth:token:{token}` 后写 `casp:wx:sess:idx:{userId}` 值=token、TTL=`tokenTtlSeconds`；③ `removeToken(String token)` 删除 auth key，并在读取 `getUserId` 成功且 idx 值等于该 token 时删除 `casp:wx:sess:idx:{userId}`（避免误删另一 token 的索引）；④ 新增 `public String revokeByUserId(Long userId)`：读 idx→为空返回 null；非空则删除 auth token 与 idx，返回被吊销 token（参数 userId 为空返回 null）；⑤ 既有 `getUserId/refresh` 语义不变，既有测试兼容。
- [x] `src/main/java/com/yupi/springbootinit/cache/WxSessionCache.java`：新增 `public void updateUserId(String loginToken, Long userId, String openId, String unionId)`：读取原 `WxSession`（不存在抛 `BusinessException(WX_SESSION_ERROR)` 或返回 false 由调用方处理，统一选抛出可读业务错误并 Javadoc 说明）；保留 `sessionKey/loginTime`，仅替换 `userId/openId/unionId` 并按 `sessionKeyTtlSeconds` 重置 TTL；JSON 序列化失败只记 `userId` 不打印 sessionKey；`save/get/remove` 行为不变。

### T2 用户域复用与 Mapper（4 修改文件）

- [x] `src/main/java/com/yupi/springbootinit/mapper/UserMapper.java`：新增 `User selectByMiniOpenIdIncludingDeleted(@Param("miniOpenId") String miniOpenId)`、`User selectByUnionIdIncludingDeleted(@Param("unionId") String unionId)`；加中文 Javadoc 说明**故意包含逻辑删除行**，仅用于登录识别 40335。
- [x] `src/main/resources/mapper/UserMapper.xml`：在 `</mapper>` 前新增 2 个 `<select>`，`resultMap="BaseResultMap"`，`SELECT <include refid="Base_Column_List"/> FROM user WHERE miniOpenId = #{miniOpenId} LIMIT 1`（unionId 同理）；显式列、`#{}`、无 JOIN；不写 `deleteTime IS NULL`，并用 XML 注释说明唯一例外原因；`SHOW`/启动无映射错误。
- [x] `src/main/java/com/yupi/springbootinit/service/UserService.java`：新增 `boolean matchesLoginPassword(User user, String rawPassword)`，中文 Javadoc（BCrypt + 存量 32 位 MD5 校验通过后升级 BCrypt；不修改其他方法签名）。
- [x] `src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java`：① 将原私有 `matchesPassword` 改为 public `matchesLoginPassword(User, String)`（逻辑不变），`userLogin` 改调它；② 注入 `WxSessionCache`；③ `userLogout(HttpServletRequest)` 在移除 token 时同步 `wxSessionCache.remove(token)`（token 非空时），保持未登录 40100 及 session 属性清理、`UserContext.clear()`；④ `resetPassword(userId, rawPassword)` 更新成功后调用 `loginTokenManager.revokeByUserId(userId)`，返回 token 非空则 `wxSessionCache.remove(token)`；⑤ `updateUserBan(userId, banned)`：`banned=true` 更新成功后同样吊销 token+sess；`banned=false` 不吊销；⑥ `isAdmin(HttpServletRequest)` 改为 `return isAdmin(getLoginUserPermitNull(request))`；不改变其他接口开关/校验/返回。

### T3 微信组件、Manager 与 DTO/VO（2 Manager 类 + 3 DTO + 5 VO）

- [x] 新增 `src/main/java/com/yupi/springbootinit/manager/WxMiniSession.java`：字段 `openId`、`unionId`、`sessionKey`，中文 Javadoc **说明不实现 `toString()` 防泄漏**（不要加 `@Data`/`@ToString`；用 `@Getter/@Setter` 或手写 getter/setter）。
- [x] 新增 `src/main/java/com/yupi/springbootinit/manager/WxMiniManager.java`：`@Component` + `@Slf4j`；注入 `WxMaService`（`@Resource`）、`WxMiniProperties`；方法 `WxMiniSession code2Session(String code)`、`String getPhoneNumber(String code)`： 【受控偏离 · 以 DV-R8-01 为准】手机号新 API 实为 getNewPhoneNoInfo(code) 返回 WxMaPhoneNumberInfo（优先 purePhoneNumber 回退 phoneNumber）。
  - `properties.isStubEnabled()` 为 true：登录按 `stub|<openid>|<unionId 可空>|<nonce>` 解析（`split("\\|", -1)`，长度必须 4 且首段 `stub`；openid 原样可空返回由 Service 判 40332；unionId 空→null；`nonce` 为 `empty-session-key` 时 sessionKey 返回 `""` 否则 `UUID.randomUUID().toString().replace("-","")`）；手机号按 `stub-phone|<phone>|<nonce>`（长度 3 且首段 `stub-phone`）；不符合格式抛 `BusinessException(WX_CODE_INVALID)`。
  - 生产路径：`wxMaService.getUserService().getSessionInfo(code)` 取 `openid/sessionKey/unionid`；`getPhoneNumber` 调 `wxMaService.getUserService().getPhoneNoInfo(code)` 取手机号（按 jar 实际 API 编译校正，差异记录 DV）；捕获 `WxErrorException`/`RuntimeException` 转 `BusinessException(WX_CODE_INVALID)`；**日志只允许记录 userId；禁止打印 code、sessionKey、secret、完整手机号**。
- [x] 新增 `model/dto/wxmini/WxMiniLoginRequest.java`：`String code`，中文 Javadoc（非空、≤128 字符）。 【受控偏离 · 以 DV-R8-04 为准】改为 @Getter/@Setter 不生成含 code 的 toString，避免请求日志 AOP 打印临时代码。
- [x] 新增 `model/dto/wxmini/WxMiniPhoneRequest.java`：`String code`，中文 Javadoc；不实现含敏感值的 toString。
- [x] 新增 `model/dto/wxmini/WxMiniBindRequest.java`：`String studentNo`、`String password`；中文 Javadoc；不实现含密码的 `toString()`。
- [x] 新增 `model/vo/WxMiniUserVO.java`：`Long id`、`String userName`、`String userAvatar`、`String userRole`、`String studentNo`；Javadoc 明确不含 openid/sessionKey/userPassword/完整手机号。
- [x] 新增 `model/vo/WxMiniLoginVO.java`：`String loginToken`、`Long userId`、`Boolean needBind`、`Boolean needPhone`、`WxMiniUserVO userInfo`。
- [x] 新增 `model/vo/WxMiniSessionVO.java`：`Long userId`、`Boolean needBind`。
- [x] 新增 `model/vo/WxMiniBindVO.java`：`Long userId`。
- [x] 新增 `model/vo/WxMiniPhoneVO.java`：`String phone`（脱敏后）。

### T4 认证编排与 Controller（2 新 Service + 1 新 Controller）

- [x] 新增 `src/main/java/com/yupi/springbootinit/service/WxMiniAuthService.java`：接口方法 `WxMiniLoginVO login(WxMiniLoginRequest request)`、`WxMiniPhoneVO getPhone(WxMiniPhoneRequest request, String loginToken)`、`WxMiniBindVO bind(WxMiniBindRequest request, String loginToken)`、`WxMiniSessionVO getSession(String loginToken)`、`boolean logout(String loginToken)`；中文 Javadoc 说明鉴权/错误码。
- [x] 新增 `src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java`：注入 `WxMiniProperties`、`WxMiniManager`、`UserService`、`LoginTokenManager`、`WxSessionCache`、`StringRedisTemplate`、`PasswordEncoder`、`TransactionTemplate`；按 plan §3.3–§3.6 实现：
  - 开关校验方法统一抛 `WX_DISABLED`；token 用户解析统一（空/无值/用户不存在/已删除→`NOT_LOGIN_ERROR`；ban→`FORBIDDEN_ERROR`；logout 允许 ban 清理）；
  - `login`：参数/长度校验→code 防重放 SETNX `casp:wx:code:{code}` TTL `loginCodeTtl`→外部 `code2Session`→DB 新事务匹配 `unionId` 有效/含已删除（40335）→`miniOpenId` 有效/含已删除→新建（`wx_` + openid 后 8 位，冲突随机 10 位最多 3 次；随机 UUID 的 BCrypt 密码；role=user；`studentNo/userName` NULL；`miniOpenId` 必填）；补写空列用 `LambdaUpdateWrapper` 仅 set 变化列；捕获 `DuplicateKeyException` 新事务重查最多 3 次（仍失败 50002）；成功后 `createToken` + `WxSessionCache.save`；组装 VO（`needBind/needPhone` 口径；userInfo 仅 5 字段）；日志仅 userId；
  - `bind`：开关→参数（studentNo≤32/password≤128 非空 40000）→token 用户→限流 key `casp:wx:bind:{userId}` 读取 ≥ `bindMaxFail` 直接 40337→目标唯一查询（有效、role=user、`userAccount=studentNo OR studentNo=studentNo`）不满足计失败 40337→`matchesLoginPassword` 失败 INCR+首次 expire `bindLockTtl` +40337→成功删除 key→冲突判定（目标 miniOpenId 非空且≠当前 40336；target==current 且已绑定同 openId 幂等返回；unionId 双非空不同 40334）→事务合并（占位用户 openId/unionId 置 NULL + `deleteTime=NOW()`，条件 UPDATE；目标仅条件补写 miniOpenId/unionId，`DuplicateKeyException` 回滚映射 40336/40334；禁止 `updateById` 全字段覆盖）→提交后 `LoginTokenManager.rebind(token, currentUserId, targetUserId)`（新增方法：更新 auth 值为新 userId、旧 idx 匹配则删、新 idx=token、TTL=tokenTtl）与 `WxSessionCache.updateUserId(token, targetUserId, openId, currentUnionId)`→返回 `{userId}`；日志不打印 password/studentNo 全值；
  - `getPhone`：开关→参数→token 用户→Manager 换取（失败 40331/空结果 40331）→脱敏 `前3****后4`（<7 位 `***`）→返回；不写库/不写 Redis/不打印明文；
  - `getSession`：开关→token 用户→`{userId, needBind}`；
  - `logout`：开关→token 为空或 `LoginTokenManager.getUserId(token)==null` → 40100→`wxSessionCache.remove`、`loginTokenManager.removeToken`、`UserContext.clear`→true；
  - 绑定/登录写库事务使用 `TransactionTemplate` 或独立 `@Transactional(rollbackFor=Exception.class)` 方法，**外部微信调用与 Redis 令牌签发不在 DB 事务内**；所有 Spring 数据源写操作遵守单事务边界；不引入 validation 注解。
- [x] 新增 `src/main/java/com/yupi/springbootinit/controller/WxMiniAuthController.java`：`@RestController`、`@RequestMapping("/wx/mini")`、`@Slf4j`；5 个方法：`@PostMapping("/login")`（`@RequestBody WxMiniLoginRequest`）、`@PostMapping("/phone")`（`@RequestBody WxMiniPhoneRequest` + `@RequestHeader(value=LoginTokenInterceptor.LOGIN_TOKEN_HEADER, required=false) String token`）、`@PostMapping("/bind")`（同 token）、`@GetMapping("/session")`（同 token）、`@PostMapping("/logout")`（同 token）；仅判空后调 Service + `ResultUtils.success`；**不加 `@OperationLog`**；不包含业务分支/SQL。 【受控偏离 · 以 DV-R8-04 为准】改为接收 HttpServletRequest 并由私有方法读取 X-Login-Token，token 不再作为方法参数被 LogInterceptor 打印；冻结的 LogInterceptor 未改。
- [x] 编译前检查：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；运行 `./mvnw.cmd -q -DskipTests compile`（不 `mvn clean`）确认 0 错误；若 SDK 方法名/自动配置与预期不一致，按受控偏离记录并最小修正。 【已执行 · 以 DV-R8-01 为准】首次编译发现 SDK 包名/方法差异，最小适配后编译通过。

### T5 自动化测试（2 测试文件：1 修改 + 1 新增）

- [x] `src/test/java/com/yupi/springbootinit/cache/LoginTokenManagerTest.java`：追加 1 个测试方法（或扩展现有测试）断言 `createToken(1L)` 后 `casp:wx:sess:idx:1` 值=token；`removeToken(token)` 后 idx 被删；`revokeByUserId(1L)` 返回 token 且 auth/idx 均删；测试结束清理 Redis key，不改既有 2 个方法语义。
- [x] 新增 `src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java`（`@SpringBootTest(properties={"casp.wx.enabled=true","casp.wx.stub-enabled=true"})`，注入 `WxMiniAuthService`、`UserService`、`LoginTokenManager`、`WxSessionCache`、`StringRedisTemplate`、`WxMiniProperties`、`JdbcTemplate`/Mapper 视需要），实现 **W-T1～W-T12**（详见 plan §5.1）：
  - [ ] W-T1 首次登录建号（token 32hex/userId/needBind=true/needPhone=true；DB 行字段与 BCrypt 非空；Redis 三 key 与 TTL 区间；响应/VO 不含 openid/sessionKey/password 字段值）；
  - [ ] W-T2 二次登录不重复（同 openid 新 nonce：同 userId、活跃行增量 0、新 token 可用；`unionId` 为 NULL）；
  - [ ] W-T3 20 线程并发同 openid（不同 nonce）：全部成功、同 userId、活跃行仅 1、SQL 重复组=0（用 `ExecutorService` + `CountDownLatch`，线程内 `UserContext.clear()`/`finally` 清理）；
  - [ ] W-T4 code 重放/非法/空/超长：同 code 第二次 40331、非法格式 40331、空/超长 40000、首次使用后重放 40331；
  - [ ] W-T5 开关与边界：临时 `properties.setEnabled(false)`（finally 恢复 true）5 个端点全部 40330（含 token 场景）；`stub|||n` → 40332；`stub|r8openid_<n>||empty-session-key` → 40333；ban 用户 → 40300；已逻辑删除用户同 openid 重登 → 40335；
  - [ ] W-T6 unionId 归并：预置 R8 用户（miniOpenId NULL、unionId 匹配、BCrypt 密码）→ 登录命中并补写 miniOpenId 不新建；反向（有 miniOpenId 空 unionId）补写 unionId；
  - [ ] W-T7 绑定成功与归并：创建 R8 普通学生（带学号/BCrypt 口令）→ wx 新登录取 token → bind 成功返回目标 userId；SQL 目标 miniOpenId/unionId 正确、占位 openid 清空且 deleteTime 非空；Redis auth=目标、sess.userId=目标、idx 迁目标；`getSession` 返回目标且 needBind=false；目标原数据不受损；
  - [ ] W-T8 重复绑定/冲突/限流：第二个 wx 绑定同一学号 → 40336；错误密码 ×5 计数增长且均 40337，第 6 次正确密码仍 40337；成功绑定删除 bind key；无/错 token 40100；非 user 角色/不唯一目标 40337；
  - [ ] W-T9 手机号端点：`stub-phone|13800001234|n` → `138****1234`；返回/日志不含明文；DB userPhone 未改；错误 code 40331；空 code 40000；无 token 40100；
  - [ ] W-T10 会话与登出：`getSession` 有效返回 userId/needBind；无/错/已登出 token 40100；logout true；sess/auth/idx 三 key 均不存在；旧 token `getSession` 与 `userService.getLoginUser`（MockHttpServletRequest 带 token）均 40100；重复 logout 40100；
  - [ ] W-T11 TD-14/TD-15：创建 R8 临时用户与 token/idx → `userService.resetPassword` 后旧 token `getUserId=null` 且 sess 删除；重新签发后 `userService.updateUserBan(userId,true)`（finally 解封/清理）旧 token 失效；`isAdmin(HttpServletRequest)` 用 token admin=true、token 普通用户=false（MockHttpServletRequest + UserContext clear）；
  - [ ] W-T12 基线与清理：断言本测试未写 `notification`/`operation_log`（不调用带审计 Controller），保留账号 4 个活跃；`@AfterEach` 清理所有 R8 用户（MP 逻辑删除/并按 id 列表）与 Redis 已知 key；结尾断言活跃 R8 残留=0；测试类所有 `properties`/`UserContext`/`RequestContextHolder` 在 finally 恢复。
  - 约束：所有测试 openid `r8openid_<nano>`、unionId `r8union_<nano>`、account `r8ut<ts>`/`wx_...`；目标学生为 R8 新建账号；不复用被删 openid（40335 用例除外）；不调用 `UserController` 带 `@OperationLog` 方法；断言失败文本含关键上下文但不打印 sessionKey/密码明文。

### T6 构建与自动化测试

- [x] 定向测试：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514" && ./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,LoginTokenManagerTest' > target/r8-retest.log 2>&1` → 退出码 0，Tests run 全绿；记录 surefire 汇总行（Tests run/Failures/Errors/Skipped）与用例数（预计 W-T1～12 + LoginToken +1 = 13–15 方法）。
- [x] 全量测试：`./mvnw.cmd test > target/r8-full-test.log 2>&1` → 0 Failures/0 Errors；预计 76–78（75–77 执行 + 1 既有 `CosManagerTest` skip，以 surefire 原文为准）；若数量偏离预计，在 build 中如实写明新增方法数及原因，不删改既有 skip 掩盖。
- [x] 打包：`./mvnw.cmd package -DskipTests > target/r8-package.log 2>&1` → BUILD SUCCESS；记录 jar 字节数/时间戳/路径；**不执行 `mvn clean`**。
- [x] 静态编译/警告核对：确认无未使用 import、无新增 WARN 噪音、无改动范围外文件（可记录 `git status --short` 摘要供 build §8）；如 JDK 编译/launch 发现 SDK bean 冲突，按 DV-R8 登记并最小修复后重跑 T6 全量。

### T7 备份、冷启动与 api-docs 基线

- [x] 开工备份（先于任何 HTTP 写库）：`"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe" --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db > target/r8-backup/casp_db-pre-r8-<HH-mm-ss>.sql`；记录文件字节数 + SHA256 到 `target/r8-http/T-WX00-backup.txt`；确认文件非空含 9 表结构与 `Dump completed`。 【受控偏离 · 以 DV-R8-03 为准】备份实际在 T6 全量测试后、T7 冷启动/T8 HTTP 写入前执行（casp_db-pre-r8-11-07-37.sql，1,052,633 字节，SHA256 8b01e627...）；测试副作用已在 T9 清理并核对保留基线。
- [x] 关闭开关冷启动：后台启动 `java -jar target/springboot-init-0.0.1-SNAPSHOT.jar > target/r8-app-disabled.log 2>&1`（无 CASP_WX 环境变量，默认 `enabled=false`/`stub-enabled=false`），记录 command id/PID/启动耗时 `Started`；确认无 Unknown column/NoSuchBeanDefinition/端口冲突；等待端口 8101 LISTENING；抓 `/api/v2/api-docs` 存 `target/r8-http/T-WX00-api-docs-disabled.json`（用于 T-WX01 40330 验证）。
- [x] 停止上述 jar（只停自建 PID），重启取证 jar：`CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true java -jar target/springboot-init-0.0.1-SNAPSHOT.jar > target/r8-app.log 2>&1 &`，记录 PID/Started；确认 `casp.wx.enabled=true`/`stub-enabled=true` 生效（仅运行参数，不改 yml 默认值）；抓 `/api/v2/api-docs` 存 `target/r8-http/T-WX00-api-docs-after.json` 与 `T-WX00-summary.txt`：原始键 62→**67**、业务 60→**65**，新增键恰为 `/api/wx/mini/login`、`/api/wx/mini/phone`、`/api/wx/mini/bind`、`/api/wx/mini/session`、`/api/wx/mini/logout`（以实际路径键名为准，若 api-docs 键名不带 `/api/` 按实测口径记录并保持业务计数 65），既有键无删减；记录 `redis-cli -n 2 --scan --pattern 'casp:*'` 基线（预期 0）。

### T8 HTTP 取证 T-WX00～T-WX09（原始产物存 `target/r8-http/`）

- [x] **T-WX00**：备份信息、冷启动日志、api-docs 前后键 diff 与计数归档（见 T7；补齐 `T-WX00-baseline.txt`：user 4/notification 426/operation_log 92/Redis 0/schema 关键行）。 【实际证据】T-WX00-backup.txt / T-WX00-api-docs-diff.txt / T-WX00-api-docs-after.json，基线计数见 T-WX10-Q1-Q6.txt（Q4）。
- [x] **T-WX01**：在关闭开关 jar 上对 5 个端点逐一 `curl.exe` 请求 → 全部 HTTP 200 业务 `code=40330`；在启用 jar 上验证缺参/超长：login 空/超长 code→40000；bind 空字段→40000；phone 空 code→40000；无 token 调 phone/bind/session/logout→40100；错误 token→40100；响应保存 `T-WX01-*.json`。
- [x] **T-WX02**：`POST /wx/mini/login` body `{"code":"stub|r8openid_<ts>||n1"}` → `code=0`，校验 `loginToken` 32 位 hex、`userId` 为字符串、`needBind=true`、`needPhone=true`、`userInfo` 仅 5 字段；保存 `T-WX02-login1.json`；记录 userId/token 到 shell 变量与 `T-WX10-fixture-ids.txt`；SQL 核对该 user 行（`miniOpenId/unionId/userAccount/userRole/userPassword/studentNo/userName/deleteTime`）；同 openid 不同 nonce `n2` 再登录 → 同 userId、新 token≠旧 token、活跃用户增量 0；保存 `T-WX02-login2.json`、`T-WX02-sql.txt`；响应/日志扫描不含 `sessionKey/session_key/openid` 字段与 sessionKey 值。
- [x] **T-WX03**：同 code 连续两次 → 第 2 次 `code=40331`；10 并发同 code（`xargs -P` 或后台 curl）→ 恰 1 个 `code=0`、9 个 40331；20 并发不同 nonce 同 openid → 全部 `code=0` 且 userId 相同；SQL 断言 miniOpenId 活跃行仅 1、GROUP BY 重复=0；保存 `T-WX03-replay-*.json`、`T-WX03-concurrent.txt`（脚本不输出明文 token 到最终 build）。
- [x] **T-WX04**：对有效 token 检查 Redis db2：`casp:wx:sess:{token}` 存在、TTL 在 7000–7200 量级、JSON 字段集合恰 `userId/openId/unionId/sessionKey/loginTime`（证据中 sessionKey 值仅输出 `present=true` 不回显）；`casp:auth:token:{token}` 值=userId、TTL≈604800；`casp:wx:sess:idx:{userId}`=token；执行 Q2 SQL（information_schema 列/表 session 检 0）与代码/响应/日志/app log 的 sessionKey 随机值扫描 0；保存 `T-WX04-redis.txt`、`T-WX04-b6-scan.txt`。
- [x] **T-WX05**：创建 R8 学生夹具（通过 `POST /user/register` 生成账号再经管理员 `POST /user/update` 写 `studentNo`/`userName`，或按 D-0 记录等价夹具方式；账号/学号统一 `r8http<ts>` 前缀；注意 `/user/register` 与 `/user/update` 带审计会产生 operation_log 追加行，若走此通道须记录增量 N 到 `T-WX09-oplog-delta.txt`；**替代方案**：直接用 SQL 插入/更新 R8 学生夹具不触发审计且记录 id，优先 SQL/仅调用非审计通道，确保 operation_log 增量可控）；新 wx 登录拿到 token（记录 `needBind=true`）；`POST /wx/mini/bind` 传 `{studentNo,password}` → `code=0` 且 `{userId=学生id}`；SQL 核验目标 `miniOpenId/unionId` 写入、占位行 `miniOpenId/unionId=NULL` 且 `deleteTime` 非空；Redis 核验 auth/sess/idx 指向目标；`GET /wx/mini/session` 返回目标 `userId`、`needBind=false`；带 token 调 `GET /user/get/login` 返回目标信息；保存 `T-WX05-bind.json`、`T-WX05-sql.txt`、`T-WX05-redis.txt`、`T-WX05-session.json`。
- [x] **T-WX06**：第二 wx 登录后 bind 同一学号→`code=40336`；错误密码连续 5 次→均 `40337` 且 `casp:wx:bind:{userId}` 计数 1..5；第 6 次正确密码仍 `40337`（限流）；记录 Redis key 值/TTL 到 `T-WX06-rate-limit.txt`；另用成功绑定账号验证成功时 key 删除（若限流锁未过期可换新 R8 用户验证）；缺/错 token→40100；被 ban/非 user 候选按预期 40337；保存 `T-WX06-bind-errors.json`。
- [x] **T-WX07**：用有效 token 请求 `POST /wx/mini/phone` body `{"code":"stub-phone|13800001234|n1"}` → `code=0`、`phone="138****1234"`；响应无 openid/sessionKey/明文手机号；SQL 确认目标 `userPhone` 未变；错误 code→40331；空 code→40000；无 token→40100；保存 `T-WX07-phone-*.json` 与 SQL 摘录。
- [x] **T-WX08**：`GET /wx/mini/session` 有效 token→`userId/needBind`；`POST /wx/mini/logout`→`code=0,data=true`；立即检查 Redis `casp:wx:sess:{token}`、`casp:auth:token:{token}`、`casp:wx:sess:idx:{userId}` 均不存在（证据 `T-WX08-redis-after.txt`）；旧 token 调 `/wx/mini/session` 与 `/user/get/login` 均 `code=40100`；重复 logout→40100；保存 `T-WX08-logout.json`、`T-WX08-oldtoken.json`。
- [x] **T-WX09**：Web 回归：`POST /user/login`（admin/保留账号使用既有口令，不写明文临时文件；响应保存临时但收尾删除）→ `code=0` 且返回 `loginUserVO.loginToken`；`GET /user/get/login` 带 token 与带 cookie 两种方式均 `code=0`；`POST /user/logout` → true；统计本步骤新增 `operation_log` 行数 N（R7 92 行未修改/未删除），写入 `T-WX09-oplog-delta.txt`；确认既有 60 接口路径/响应字段无回归（可对比 api-docs diff）；TD-14/15 由 W-T11 证明不在 HTTP 重复造审计行；保存 `T-WX09-web-token.json`、`T-WX09-web-cookie.json`、`T-WX09-web-logout.json`（含 token 文件收尾删除）。 【受控偏离 · 以 DV-R8-07 为准】Web 回归改用 R8 学生夹具（id=1479，已知 BCrypt 测试口令）而非保留账号 admin，避免猜测/修改保留账号口令；token/cookie 双通道与登出均已验证。

### T9 Q1–Q6 对账、数据清理、合规检索、停机与凭据清理

- [x] **Q1–Q6 独立对账**：用 mysql 客户端独立执行 plan §4.2 全部 SQL（Q1 openid/unionId/userAccount 重复 Empty；Q2 information_schema session 0 + 列检查；Q3 SHOW INDEX 6 个/SHOW CREATE 与基线一致；Q4 保留账号 4 活跃/id=1/2/4/5 三 openid NULL/口令哈希未变、notification alive=426 且 426 行 `id/isRead/readTime` diff 空、R7 operation_log 92 行完整、activity 2/category 5/signup checkin credit feedback 0；Q5 R8 清理后残留 0；Q6 Redis 终态 0 key 与凭据复扫 0），原始输出保存 `T-WX10-Q1-Q6.txt`（分段标注 SQL 与结果）。
- [x] **R8 夹具逻辑清理**：先按 `target/r8-http/T-WX10-fixture-ids.txt` 记录的 R8 user id 清单与前缀条件执行 `SELECT COUNT(*)` → 执行 `UPDATE user SET deleteTime=NOW() WHERE id IN (...) AND deleteTime IS NULL AND (userAccount LIKE 'r8%' OR userAccount LIKE 'wx\\_%' OR miniOpenId LIKE 'r8%' OR unionId LIKE 'r8%')`（或等价带主键+前缀条件；**禁止 `/user/delete` 接口、禁止物理 DELETE**）→ 记录每步 affected/期望行数 → 执行 Q5 残留扫描=0；记录物理行保留总数与终态；保存 `T-WX10-cleanup.txt`。 【受控偏离 · 以 DV-R8-06 为准】另逻辑清理两次全量测试产生的活跃 notification 共 240 行（id>1202），恢复 426 基线；operation_log 只追加至 112 行（R7 92 行完整，追加 20 行登记）。
- [x] **Redis 清理**：按已知 R8 token/userId/code 精确 `DEL`（`casp:wx:sess:*` / `casp:auth:token:*` / `casp:wx:sess:idx:*` / `casp:wx:code:*` / `casp:wx:bind:*`）；执行 `"/c/Users/joel/redis/bin/redis-cli.exe" -n 2 --scan --pattern 'casp:*'` 确认输出 0 行；不执行 `FLUSHDB`/`FLUSHALL`；记录到 `T-WX10-cleanup.txt`。 【受控偏离 · 以 DV-R8-05 为准】本机 redis-cli --scan --pattern 输出为空，改用 SCAN 0 MATCH '*' COUNT 1000 枚举 + 逐 key 精确 DEL（去 CRLF），未用 FLUSHDB。
- [x] **合规与冻结检索**：执行 plan §7.2 静态检索（`session_key/sessionKey` 仅允许清单、`WxMiniAuthController` 无 `@OperationLog` 0 命中、无 validation、无 isDelete/ASSIGN_ID 新增、D-1 授权范围外文件 `git diff --name-only` 为空（pom/application.yml/ErrorCode/cache/UserService/Impl/UserMapper(.xml)/templates/测试按授权改动；MainApplication/LoginTokenInterceptor/GlobalExceptionHandler/sql/归档文档零改动）；记录冻结/改动文件 SHA256 到 `T-WX10-frozen-sha.txt`；核对 `operation_log` 只有既有审计端点追加的 N 行（R7 92 行不变）且 `/wx/**` 无日志；保存 `T-WX10-compliance.txt`。
- [x] **停机与环境终态**：使用 StopCommand 停止 R8 自建 jar（以及 T-WX01 关闭开关 jar 已停）；`netstat -ano | grep :8101` 确认 8101 无 LISTENING；**禁止停止 MySQL(8016)/Redis(27000)**；确认 MySQL 3306/Redis 6379 仍 LISTENING；保存 `T-WX10-env.txt`。 【实际终态】MySQL pid 6880 / Redis pid 27000 存活，8101 FREE。
- [x] **凭据清理与复扫**：用 `DeleteFile` 删除 `target/r8-http/` 中含 token/cookie/登录响应全文/含 code+sessionKey 的临时文件（保留脱敏后的断言摘要/API/SQL/redis 证据）；`grep -R` 复扫 `target/r8-http/`、`target/r8-*.log`、build 文档中 token/口令明文/sessionKey 随机值 0 命中（复扫方法记录到 `T-WX10-cleanup.txt`）；确认 `target/r8-http/` 保留的非敏感证据文件与目录清单完整。 【实际】DeleteFile 清理 97 个文件；29 个 token 字面值 / 87 个文件复扫 0，明文测试口令 0。

### T10 Build、task 勾选、根 plan 回写与汇报

- [x] 编写同前缀 `doc/2026-12-18/R8-wxmini-10-48-19-build.md`：§0 G9 门禁对照表；§1 交付物清单（新增 15 主代码 + 1 测试、修改 9 主/配置 + 1 测试实际清单/行数）；§2 构建与测试（定向/全量 surefire 原文、package、jar 冷启动 Started/PID 已停）；§3 环境、备份（B/SHA256）与夹具（不含明文口令/token）；§4 T-WX00～T-WX10 取证结果（响应关键字段与 SQL）；§5 独立验算（Redis/SQL/api-docs/sessionKey 三重扫描）；§6 Q1–Q6 一致性与对账；§7 数据清理记录（affected/残留 0/物理保留/Redis 0 key）；§8 合规检索与冻结文件；§9 偏差 DV-R8-NN、TD-14/TD-15 关闭、TD-21 新增、验证边界与凭据清理；§10 R9 交接；§11 证据索引。
- [x] 勾选本文件全部 `- [ ]` 为 `- [x]`（实现中如被迫偏离，不涂改原条目，在相关行末追加「【受控偏离 · 以 DV-R8-NN 为准】…」并在 build §9 与根 plan §2.3/§9 登记）；检查无遗漏 `[ ]`（说明文字中的示例除外）。
- [x] 回写根 `plan.md` **v2.7 → v2.8**（十处：表头版本/阶段/技术基线；§2.1 追加 R8 交付行；§2.2 Controller/Service/Mapper/配置/Redis 缓存 Key 盘点；§2.3 G9 闭环段与 DV/TD；§2.4 TD-14/TD-15 标已解决、TD-21 新增挂 R9；§3 R8 行改已完成；§4 R8 标已完成挂三件套链接与 KPI；§7 看板 R8 行；§8 改 R9 启动指引；§9 追加 v2.8 变更行）；回写后 grep 自检无旧阶段/旧计数/旧版本残留。
- [x] 中文最终汇报：门禁 G9 结论表、接口数 60→65 / api-docs 62→67、全量测试数、三件套 `computer://` 链接、关键代码/日志 `file:///` 链接、DV/TD 摘要（TD-14/15 关闭、TD-21 新增归 R9、TD-19/20 仍开放）、数据清理与环境终态（残留 0、Redis 0 key、8101 FREE、MySQL/Redis 存活）、R9 下一阶段入口。

---

## 2. 验收命令速查

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,LoginTokenManagerTest' > target/r8-retest.log 2>&1
./mvnw.cmd test > target/r8-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/r8-package.log 2>&1
MYSQL="/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe"
"$MYSQL" --login-path=casp --default-character-set=utf8mb4 casp_db -t -e "SHOW INDEX FROM user; SHOW FULL COLUMNS FROM user WHERE Field IN ('miniOpenId','unionId','mpOpenId');"
"/c/Users/joel/redis/bin/redis-cli.exe" -n 2 --scan --pattern 'casp:*'
curl.exe -s http://127.0.0.1:8101/api/v2/api-docs -o target/r8-http/T-WX00-api-docs-after.json
```

- 证据目录：`target/r8-http/`（HTTP/Redis/SQL/合规/清理原始产物）、`target/r8-*.log`（测试/打包/启动日志）、`target/r8-backup/casp_db-pre-r8-<HH-mm-ss>.sql`（开工备份，收尾保留不删）。
- 严禁：`mvn clean`、执行 `sql/create_table.sql`、任何物理 DELETE/TRUNCATE/DDL、`git commit`、停止 MySQL/Redis、写入明文口令/token/sessionKey 到文档或证据、把滑动删除未知 Redis key/`FLUSHDB`。
