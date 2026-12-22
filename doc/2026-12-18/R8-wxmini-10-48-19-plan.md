# R8 小程序接入阶段计划（plan-wxmini W3–W5 / G9）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **R8 小程序接入**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) §4 R8、§8；权威细则 [plan-wxmini.md](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-wxmini.md) §4–§7；执行手册 [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) §5、§8、§10） |
| 门禁 | **G9**（B9：不过不进 R9） |
| 主题前缀 | `R8-wxmini-10-48-19`（task/build 共用同一前缀，不另取时间戳） |
| 落盘目录 | `doc/2026-12-18/`（连字符日期；`doc/2026_12_16/` 为历史归档，只读不改） |
| 编写时间 | 2026-12-18 10-48-19 |
| 入口条件 | 根 plan **v2.7**（R7 已完成、G8 达成）；业务接口 **60**（`/v2/api-docs` 原始 **62** 键扣 `/api/`、`/api/setMenu`）；全量测试 **64 个（63 执行 + 1 既有 skip：`CosManagerTest`）**；活跃 `user` **4**（id=1/2/4/5）、`activity` 2、`activity_category` 5、`notification` alive=426、`operation_log` 保留 **92 行**、其余业务表有效行 0；Redis database 2 基线 **0 个 key**；8101 FREE；MySQL PID 8016（3306/33060）、便携 Redis PID 27000（6379）存活 |
| 出口门禁 | **G9**：首次建号、二次不重复（含并发）、绑定学号成功且重复绑定 40336、登出即删 key；`session_key` 零落库/零日志/零出接口；灰度开关可关闭全部 `/wx/**`；Web 60 接口不回归 |
| 本轮交付 | **仅本 plan 文档**。批准后才写同前缀 `-task.md` 并进入编码；本轮不改代码、不写库、不启动 jar、不回写根 plan（build 完成后回写 **v2.7 → v2.8** 十处） |
| 上游交接 | [R7 build §10 R8 交接](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R7-audit-and-statistics-09-48-54-build.md) · [根 plan §8 R8 启动指引](file:///d:/Code/campus-activity-service-platform/plan.md) §2.3/§2.4 TD 清单 |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实 / 冲突（实测证据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试数据隔离（固定项） | 根 plan §1.2 B1–B9；R6/R7 教训 TD-19/TD-20、DV-R6-05；实测活跃 `user`=4、`notification` alive=426、`operation_log`=92、Redis db2 key=0 | **零 DDL**（`user.miniOpenId/unionId/mpOpenId` 三列与 `uk_miniOpenId/uk_unionId/uk_mpOpenId` 已在库中，实测 `Null=YES/DEFAULT NULL/varchar(64)`，不执行 `create_table.sql`）；**零物理 DELETE/TRUNCATE**；R8 夹具统一 `R8-`/`r8`/`r8openid`/`r8union` 前缀 + 时间戳/nano；清理走带主键+前缀条件的 `UPDATE ... SET deleteTime=NOW()` 逻辑删除（测试内可按 id 走 MP 逻辑删除），**不使用带 `@OperationLog` 的管理员 `/user/delete` 接口**；保留账号 id=1/2/4/5 不改密不删；历史 `notification` 426 行、R7 `operation_log` 92 行、R6/R7 已逻辑删除物理行及活动 410–412、256/257 **不复活、不复用、不修改**；R7 `operation_log` 92 行只读不删除不修改（既有带审计注解的 Web 回归端点如被 HTTP 调用按 append-only 追加 N 行并登记终态 92+N，`/wx/**` 不埋点）；Build 开工先做 `mysqldump --login-path=casp ... --databases casp_db` 到 `target/r8-backup/casp_db-pre-r8-<HH-mm-ss>.sql`（记录字节数 + SHA256），备份先于任何写库。 |
| **D-1** | 依赖与配置改动边界 | `pom.xml` 现无 `wx-java-miniapp`（本地 `~/.m2` 仅有 `wx-java-mp-spring-boot-starter:4.4.0`，实测 Maven Central 该依赖 POM 可达 HTTP 200）；B7 白名单已列 `wx-java-miniapp-spring-boot-starter:4.4.0`；`application.yml` 现有 `casp.wx.enabled: false`、`token-ttl: 604800`、`session-key-ttl: 7200`，无 `wx.miniapp` | **仅授权以下配置改动**：① `pom.xml` 仅新增 `com.github.binarywang:wx-java-miniapp-spring-boot-starter:4.4.0`（与既有 wx-java-mp 同版）；② `application.yml` 在 `wx:` 下新增 `miniapp.appid: ${WX_MINI_APPID:}`、`miniapp.secret: ${WX_MINI_SECRET:}`（环境变量占位，**禁止明文硬编码**），在 `casp.wx:` 追加 `login-code-ttl: 300`、`bind-max-fail: 5`、`bind-lock-ttl: 600`、`stub-enabled: false`，既有 `enabled: false` 保持默认关闭；③ 新增 `config/WxMiniConfig`（用上述占位装配 `WxMaService`，避免依赖 starter 自动装配的空配置不确定性）与 `config/WxMiniProperties`（绑定 `casp.wx.*`）。不修改 `MainApplication`、`LogInterceptor`、`AuthInterceptor`、`LoginTokenInterceptor`、`GlobalExceptionHandler`、`MyBatisPlusConfig`、`sql/create_table.sql`。 |
| **D-2** | 新增接口与接口基数 | `plan-wxmini.md` §4.4：5 个 `/wx/mini/*` 接口；根 plan §8：R8 新增 endpoint 须逐条固定路径/鉴权/DTO/VO/错误码 | `WxMiniAuthController`（`@RequestMapping("/wx/mini")`）新增 **5 个**：`POST /wx/mini/login`（公开，受开关控制，入参 `WxMiniLoginRequest{code}`，出参 `WxMiniLoginVO`）、`POST /wx/mini/phone`（需 `X-Login-Token`，入参 `WxMiniPhoneRequest{code}`，出参 `WxMiniPhoneVO{phone}` 脱敏）、`POST /wx/mini/bind`（需 token，入参 `WxMiniBindRequest{studentNo,password}`，出参 `WxMiniBindVO{userId}`）、`GET /wx/mini/session`（需 token，出参 `WxMiniSessionVO{userId,needBind}`）、`POST /wx/mini/logout`（需 token，出参 `Boolean true`）。业务接口 **60 → 65**；`/v2/api-docs` 原始 **62 → 预计 67**，只允许多 `/api/wx/mini/login`、`/phone`、`/bind`、`/session`、`/logout` 5 键（以实测为准）。 |
| **D-3** | 错误码矩阵与口径冲突裁决 | `common/ErrorCode.java` 现无 40330–40337；plan-wxmini §5.7 定义 8 个微信码；§4.8 写密码错误为 `PARAMS_ERROR`+限流，而 §5.7 定义 `40337 BIND_FAILED`（含限流提示）；根 G9 要求重复绑定 **40336** | 在 `ErrorCode` 追加 **40330 `WX_DISABLED`、40331 `WX_CODE_INVALID`、40332 `WX_OPENID_MISSING`、40333 `WX_SESSION_ERROR`、40334 `WX_ACCOUNT_BOUND`、40335 `ACCOUNT_CANCELLED`、40336 `STUDENT_NO_BOUND`、40337 `BIND_FAILED`**。裁决矩阵：灰度关闭 → 所有 `/wx/**` 返回 **40330**；缺参/格式非法（code/studentNo/password 为空、code>128 字符）→ **40000**；登录 code 无效/已使用（防重放命中或微信侧失败）→ **40331**；`code2Session` 返回 openid 为空 → **40332**；sessionKey 为空或缓存类接口无法使用会话密钥 → **40333**；当前微信身份已绑定其他账号（unionId/openid 冲突）→ **40334**；命中已逻辑删除账号 → **40335**；绑定时目标学号已绑定其他微信 → **40336**；绑定学号/密码错误、超过限流次数、目标账号不唯一/非 `user` 角色 → **40337**（**取代 §4.8 的 PARAMS_ERROR 口径**，避免枚举学号）；被封禁账号登录/访问 → 既有 **40300 `FORBIDDEN_ERROR`**；未带/无效/已登出 token → **40100 `NOT_LOGIN_ERROR`**；手机号 code 无效/微信侧失败 → **40331**。 |
| **D-4** | 登录编排、账号匹配与并发 | `UserServiceImpl.getLoginUser` 已支持 token 优先/session 兜底（[UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) L190-L274）；`User` 实体与 `UserMapper.xml` 已含三列（[User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java) L56-L69、[UserMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/UserMapper.xml) L16-L36）；MP 全局逻辑删除自动追加 `deleteTime IS NULL`；唯一键为单列 openid（实测 `SHOW INDEX` 6 个索引） | ① 开关/参数/长度校验 → ② 防重放 `casp:wx:code:{code}`（`setIfAbsent` value `"1"`，TTL `login-code-ttl=300s`，命中则 **40331**）→ ③ 调用 `WxMiniManager.code2Session`（外部调用在 DB 事务外，失败/空白 openid/空白 sessionKey 分别按 D-3 抛出，**不落库**）→ ④ DB 事务（`TransactionTemplate` 或独立事务方法，每个重试轮次新事务）匹配优先级 **`unionId` → `miniOpenId` → 新建**；匹配查询先查有效行，再查**含已删除行**（`UserMapper` 新增自定义查询，显式列、`#{}`、无 JOIN）以识别注销账号 **40335**；有效行若 `userRole=ban` → 40300；命中后仅对空列补写 `miniOpenId`/`unionId`（条件更新/部分更新，不整行覆盖，`DuplicateKeyException` 视为并发重查）；未命中则新建：`userAccount` 优先 `wx_` + openid 后 8 位，冲突退化为 `wx_` + 随机 10 位（最多 3 次），`userPassword` 为**随机 UUID 的 BCrypt 密文**（非空、非固定值），`userRole=user`，`studentNo/userName` 为 NULL，`miniOpenId` 必填；⑤ 并发同一 openid 20 次：单列唯一键兜底，捕获 `DuplicateKeyException` 后**在新事务**重查有效行并继续登录（最多 3 次，仍失败抛 50002），20 次均返回有效 token、活跃用户仅 1 行；⑥ DB 成功后签发 `loginToken`：`LoginTokenManager.createToken(userId)`（写 `casp:auth:token:{token}` + `casp:wx:sess:idx:{userId}`）再 `WxSessionCache.save(token, userId, openId, unionId, sessionKey)`（写 `casp:wx:sess:{token}`，TTL 7200）；⑦ 返回 `WxMiniLoginVO`：`loginToken/userId/needBind/needPhone/userInfo`，`needBind = studentNo 为空`、`needPhone = userPhone 为空`，`userInfo` 仅 `id/userName/userAvatar/userRole/studentNo`，**绝不含 openid/sessionKey/userPassword**。 |
| **D-5** | 绑定学号、账号归并与限流 | plan-wxmini §4.4/§4.7/§4.8、§5.3 `casp:wx:bind:{userId}`；R1 已有 BCrypt + 存量 MD5 登录升级逻辑（`UserServiceImpl.matchesPassword` 私有）；`user.studentNo` 仅普通索引 `idx_studentNo`（若唯一性由业务层保证） | ① 需有效 token（缺失/无效 40100）、开关开启（否则 40330）；② 先检限流 `GET casp:wx:bind:{userId}`，失败计数 **≥ 5** 直接 **40337**（即使本次密码正确，TTL `bind-lock-ttl=600s`）；③ 在有效 `userRole=user` 账号中按 `userAccount = studentNo OR studentNo = studentNo` 查找，候选必须恰 1 个，否则计一次失败并 **40337**；④ 校验密码复用抽出的 `UserService.matchesLoginPassword(user, rawPassword)`（保持 BCrypt + 存量 MD5 自动升级，Web 登录同步改调此方法、行为不变）；失败则 `INCR casp:wx:bind:{userId}`（首次设 600s TTL）并 **40337**；成功删除限流 key；⑤ 冲突判定：目标 `miniOpenId` 非空且不等于当前 openid → **40336**；目标 `unionId` 与当前 unionId 均非空且不同 → **40334**；目标即当前用户且已绑定同 openid → 幂等返回当前 `userId`；⑥ 合并（同一 `@Transactional(rollbackFor = Exception.class)`）：把当前临时微信占位账号的 `miniOpenId/unionId` 置 NULL 并逻辑删除（`deleteTime=NOW()`），把目标账号 `miniOpenId` 写为当前 openid、目标 `unionId` 为空时补写当前 unionId（仅列更新；`DuplicateKeyException` 回滚并转 40336/40334）；目标账号原有报名/学分数据仍归属目标 userId（占位账号历史业务数据迁移**不在本阶段**，仅作边界声明）；⑦ 事务提交后更新 Redis：`casp:auth:token:{token}` 值改为目标 userId；`casp:wx:sess:{token}` 的 JSON 中 `userId` 更新为目标 id（保留 `openId/unionId/sessionKey/loginTime`，TTL 7200）；`idx` 从旧 userId 迁到新 userId（指向同一 token）；⑧ 返回 `{userId: 目标 id}`（Long→JSON 字符串）。限流 key 只存失败次数，不存学号/密码。 |
| **D-6** | 手机号、会话与登出语义 | plan-wxmini §4.4、§5.4：新版手机号验证用 `code` 换取、不依赖 session_key；`/session` 校验 token；`/logout` 删除 Redis 会话；`UserServiceImpl.getLoginUser` token 通道 | ① `/phone`：需有效 token（40100）、开关开启；`code` 非空≤128 否则 40000；调用 `WxMiniManager.getPhoneNumber(code)`（微信失败 → **40331**）；返回值**脱敏**为 `前3位****后4位`（长度<7 兜底 `***`）放入 `WxMiniPhoneVO{phone}`；**不写 user 表、不写 Redis、不打印明文手机号**；② `/session`：仅接受 `X-Login-Token` 通道（不接受 session 兜底），token 缺失/Redis 无值/用户不存在/已逻辑删除 → **40100**，封禁 → 40300；返回 `{userId, needBind}`；③ `/logout`：需有效 token（无效/重复登出 → **40100**；已封禁用户允许登出清理并返回 `true`），删除 `casp:wx:sess:{token}`、`casp:auth:token:{token}`、若 `casp:wx:sess:idx:{userId}` 等于该 token 则一并删除；清理 `UserContext`；返回 `true`；登出后旧 token 调用 `/session` 与任一业务接口均 40100；④ 所有 `/wx/**` 均先校验开关 `casp.wx.enabled`（关闭 40330），即使携带 token 也不放行。 |
| **D-7** | Redis key 布局与 TD-14/TD-15 落地 | 现有 `WxSessionCache` 只读写 `casp:wx:sess:{token}`（[WxSessionCache.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/WxSessionCache.java) L54-L108）；`LoginTokenManager` 只读写 `casp:auth:token:{token}`（[LoginTokenManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/cache/LoginTokenManager.java) L47-L103）；实测 `grep isAdmin(` 主代码无 `isAdmin(request)` 调用方（仅模板文件）；`resetPassword`/`updateUserBan` 当前不吊销 token；Redis db2 基线 0 key | 统一布局：`casp:wx:sess:{token}`（JSON 5 字段 `userId/openId/unionId/sessionKey/loginTime`，TTL 7200）；`casp:auth:token:{token}`（userId，TTL 604800）；`casp:wx:code:{code}`（`"1"`，TTL 300）；`casp:wx:bind:{userId}`（失败次数，TTL 600）；`casp:wx:sess:idx:{userId}`（最新 loginToken，**TTL 取 token-ttl 604800**——对 plan-wxmini §5.3 表 7200s 的裁决：索引用于有效期内踢线，必须与 token 同寿命；单用户只记录最后一次登录 token，多端仅最新可被反查，作为已知限制登记）。`LoginTokenManager` 增强：`createToken` 写入 auth + idx；`removeToken` 删除 auth 并在 idx 值等于该 token 时删 idx；新增 `revokeByUserId(Long userId)` 读取 idx、删除 auth+idx 并返回被吊销 token。`WxSessionCache` 增强：新增 `updateUserId(token, userId, openId, unionId)` 用于绑定归并后的会话迁移。`UserServiceImpl`：`userLogout` 同步清理 `casp:wx:sess:{token}`；`resetPassword` 成功后与 `updateUserBan(userId,true)` 后调用 `revokeByUserId` 并删除对应 sess（**TD-14 关闭**）；`isAdmin(HttpServletRequest)` 改为 `return isAdmin(getLoginUserPermitNull(request))`（token/session 双通道兼容，**TD-15 关闭**）。不修改 `LoginTokenInterceptor`（解析/清理语义不变）。 |
| **D-8** | `wx-java-miniapp` 配置与无真实凭据的验证通道 | 本地无微信 appid/secret 与真机；G9 要求首建/二登/绑定/登出 HTTP 取证；Maven Central 依赖可达 | 生产路径：`WxMiniConfig` 装配 `WxMaService`（`WxMaDefaultConfigImpl` + `wx.miniapp.appid/secret` 环境变量占位），`WxMiniManager` 调 SDK `code2Session` / `getPhoneNumber`，统一捕获 `WxErrorException`/运行时异常转业务码，**禁止打印 code/sessionKey/secret/完整手机号**。验证通道：新增 `casp.wx.stub-enabled`（默认 **false**，仅由 `@Value`/配置开启）。为 true 时 `WxMiniManager` 进入确定性桩：登录 code 格式 `stub|<openid>|<unionId 可空>|<nonce>`（openid 必填≤64；sessionKey 默认由随机 UUID 生成、不从 code 推导；仅当 `nonce` 为 `empty-session-key` 时返回空 sessionKey 用于 40333 负向用例），手机号 code 格式 `stub-phone|<11位手机号>|<nonce>`；不符合格式的 code → **40331**。桩模式仅用于自动化测试与 HTTP 取证（启动参数 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true`），生产必须保持 false；新增技术债 **TD-21**（R9 上线检查项：确认 `CASP_WX_STUB_ENABLED` 未设置、配置真实 appid/secret 并做真机 code2Session 联调）。**验证边界声明**：本阶段无法调用真实微信服务端，真实网络链路与资质仅以代码路径审查 + 桩模式端到端行为证明，真机联调归 R9。 |
| **D-9** | 自动化测试、取证与数据策略 | 现有测试风格为 `@SpringBootTest` 真实 MySQL/Redis；全量 64（63 执行 + 1 skip）；`operation_log` 只追加不可删；Redis db2 基线 0 key | 新增 `WxMiniAuthServiceTest`（`@SpringBootTest(properties={"casp.wx.enabled=true","casp.wx.stub-enabled=true"})`）预计 **12–14** 个方法，覆盖首建/二登/并发/重放/注销/封禁/绑定/40336/限流/手机号/登出/TD-14 踢线/开关；现有 `LoginTokenManagerTest` 追加 idx/revoke 断言（+1）。全量预计 **76–78 个（75–77 执行 + 1 既有 skip）**，以 surefire 实测为准。测试夹具全部 `r8`/`R8` 前缀 + `nanoTime`，`@AfterEach` 定向逻辑删除用户并清理本次 Redis key（按已知 token/userId/code 精确 DEL，不 `FLUSHDB`、不触碰保留账号）；**测试用例不调用 `@OperationLog` 端点以外的审计**；HTTP 取证落 `target/r8-http/`，用例编号 **T-WX00～T-WX10**；Build 开工先备份到 `target/r8-backup/`，收尾 R8 活跃残留 0、Redis db2 恢复 0 key、凭据临时文件删除复扫 0。 |
| **D-10** | 不做范围、文档与回写 | 根 plan §4 R8/§8；`.trae/skills/casp-stage-workflow`；R7 plan 已确立的十处回写口径 | **不做**：小程序前端页面、微信支付/订阅消息/分享、公众号主流程改造、DDL/索引（B2）、validation 依赖（B5）、Redis 依赖签到（B4）、既有 60 接口业务语义改动、`/wx/**` 的 `@OperationLog` 埋点（延续 R7 D-3 明确排除；R7 `operation_log` **92 行**只读不删，R8 仅可能因既有审计端点被 HTTP 回归调用 append-only 追加 N 行并登记）、TD-19/TD-20 结构性治理（仍归 R9）、`mvn clean`（保护 `target/` 证据）、`git commit`。**文档**：批准后写同前缀 task（全部 `[ ]`）；build 完成后 task 全勾选、build 含 §0–§11（含 DV/TD/交接/证据索引）、根 plan 回写 **v2.8** 十处（表头/§2.1/§2.2/§2.3/§2.4/§3/§4/§7/§8/§9）；不改 `doc/2026_12_16/` 归档。 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标（M wxmini / G9）

1. 引入 `wx-java-miniapp-spring-boot-starter:4.4.0`（B7 白名单），落地 `WxMiniConfig` / `WxMiniProperties` / `WxMiniManager` / `WxMiniAuthService` / `WxMiniAuthController` 五层，新增 5 个 `/wx/mini/*` 接口。
2. 小程序静默登录：`wx.login` code 换身份、防重放、`unionId → miniOpenId → 新建` 归一化建号（`miniOpenId` 应用层必填），首次建号、二次同 openid 不重复、并发同 openid 仅 1 活跃行。
3. 会话与安全：`session_key` 仅进 `casp:wx:sess:{token}`（TTL 7200），绝不入库/入日志/出接口；`loginToken` 走 `casp:auth:token:{token}`（TTL 604800）；灰度开关 `casp.wx.enabled` 关闭时全部 `/wx/**` 返回 40330。
4. 绑定学号与治理：`/bind` 校验学号+密码（复用 BCrypt/存量 MD5 升级）、失败限流 5 次/10 分钟、重复绑定 40336、绑定后身份归并到既有学生账号并迁移 token 指向；`/phone` 返回脱敏手机号；`/logout` 删除 Redis 会话并立即使旧 token 失效。
5. 落地 TD-14（`userId → token` 反向索引 + 改密/封禁踢线）与 TD-15（`isAdmin(HttpServletRequest)` 支持 token 通道）；新增 TD-21（R9 上线检查桩模式关闭）。
6. 不破坏既有 Web 双通道认证与 60 个业务接口、64 个既有测试；产出可追溯的测试/HTTP/Redis/SQL/清理证据。

### 1.2 门禁 G9（全部可测，build 留证）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G9-1 首次建号** | 新 openid 调 `POST /wx/mini/login` → HTTP 200/code=0，返回 `loginToken`（32 位 hex）、`userId`、`needBind=true`、`needPhone=true`、`userInfo`；库中新增 1 条有效 `user`：`miniOpenId=openid`、`unionId` 按微信返回写入（无则 NULL）、`userAccount LIKE 'wx_%'`、`userRole='user'`、`userPassword` 为 BCrypt 且非空（非明文）、`studentNo/userName=NULL`；`session_key` 不在响应/日志/库 | `WxMiniAuthServiceTest` 首建用例；T-WX02 响应/SQL；T-WX04 三重扫描 |
| **G9-2 二次不重复与并发** | 同一 openid 第二次登录 `userId` 不变、有效用户行数增量 0、返回新 token，旧 token 仍可用至登出/覆盖策略；同一 openid 20 线程并发登录后 `user` 表活跃行仅 1 行、20 次均成功且 token 可 `/session`；`unionId` 命中优先（模拟已有 unionId 行 + 空 miniOpenId 时补写）；`SELECT miniOpenId,COUNT(*) ... HAVING >1` 与 `unionId` 同查 Empty | `WxMiniAuthServiceTest` 二登/并发/归并用例；T-WX02、T-WX03；Q1 SQL |
| **G9-3 绑定与重复绑定** | 微信新用户携带 `studentNo + password` 调 `/bind` → 200/code=0 返回目标学生 `userId`；目标 `user` 行 `miniOpenId=当前 openid`、`unionId` 为空时补写；原临时 `wx_` 占位行 openid 置 NULL 且逻辑删除（物理行保留）；Redis `casp:auth:token:{token}` 值=目标 userId、`casp:wx:sess:{token}.userId`=目标、idx 迁至目标；此后 `/session` 返回目标 id，原学生数据经 token 可见；第二个微信绑定同一学号 → **40336**；密码错误/限流第 6 次 → **40337**；缺 token 40100 | `WxMiniAuthServiceTest` 绑定/40336/限流用例；T-WX05、T-WX06；Q4/Q5 SQL |
| **G9-4 登出即删 key** | `POST /wx/mini/logout` → 200/code=0 `true`；`casp:wx:sess:{token}`、`casp:auth:token:{token}`、`casp:wx:sess:idx:{userId}` 均不存在；旧 token 调用 `/wx/mini/session` 与 `/user/get/login` 均 **40100**；重复 logout → 40100 | `WxMiniAuthServiceTest` 登出用例；T-WX08 + redis-cli 前后 key 列表；Q6 |
| **G9-5 错误码与开关矩阵** | 5 个端点逐一覆盖：开关 false → 所有 `/wx/**` **40330**；缺/空参、code>128 → **40000**；无效/重复使用 code → **40331**；空 openid → **40332**；空 sessionKey → **40333**；unionId/openid 冲突 → **40334**；已逻辑删除账号登录 → **40335**；学号已绑定其他微信 → **40336**；绑定失败/限流/目标非 user → **40337**；封禁 → **40300**；无/错 token → **40100**；`GlobalExceptionHandler` 不改、所有错误为 `BaseResponse` 业务码 | `WxMiniAuthServiceTest` 负向用例；T-WX01、T-WX03、T-WX06、T-WX07、T-WX08 |
| **G9-6 `session_key` 与敏感数据隔离（B6）** | 库：`information_schema.COLUMNS` 含 session 的列=0、含 session 的表=0、`user` 表无 session 列；日志/响应全文扫描 `sessionKey` 字面值 0 命中（stub 生成的随机 sessionKey 值在返回体/日志/app 日志均不出现）；Redis `casp:wx:sess:{token}` JSON 恰 5 字段、TTL≈7200；`casp:auth:token:{token}` TTL≈604800；`/phone` 响应为脱敏手机号且库 `user.userPhone` 未被改写；无明文口令/secret 入库入日志 | `WxMiniAuthServiceTest` 断言；T-WX04 响应/日志/Redis/SQL 扫描（证据中 sessionKey 值掩码）；Q2 |
| **G9-7 Web 回归与 TD-14/TD-15** | 既有 60 接口路径/语义不变；`/user/login` 返回 `loginUserVO.loginToken`、session 通道可用、`/user/get/login` 通过 token 与 cookie 均可用；既有 57+7 测试全通过；管理员 `resetPassword`/封禁后目标用户旧 token 立即失效（40100，TD-14）；`isAdmin(HttpServletRequest)` 在 token 场景返回正确（TD-15）；`operation_log` 开工 92 行完整未修改/删除，`/wx/**` 不产生日志，R8 HTTP Web 回归（`/user/login`、`/user/logout`）若追加 N 行则单独登记终态 92+N | 全量 surefire；T-WX09/T-WX09-oplog-delta.txt；Q4；静态 grep |
| **G9-8 工程、对账、清理与三件套** | 全量 `mvn test` 0 Failures/0 Errors（预计 76–78 = 75–77 执行 + 1 既有 skip）；`mvn package -DskipTests` 成功；jar 冷启动 Started、无 Unknown column/bean 冲突；`/v2/api-docs` 原始 62 → **67**、业务 60 → **65** 仅多 5 键；Q1–Q6 全 PASS；R8 业务夹具活跃残留 0；保留账号 4 个活跃用户、notification 426、R7 operation_log 92 行完整未改（R8 追加 N 行登记）；Redis db2 key 恢复 0；关闭自建 jar 后 8101 FREE、MySQL/Redis 存活；冻结/改动文件范围与 D-1/D-10 一致；凭据临时文件清理复扫 0；task 全勾选、build 完整、根 plan 回写 **v2.8** 十处 | surefire、package、启动日志、api-docs diff、T-WX10、Q 输出、合规检索、根 plan v2.8 自检 |

### 1.3 明确不在本阶段范围（防蔓延）

- 小程序前端页面、uni-app/微信开发者工具页面（`caspUniapp/` 不修改）；微信支付、订阅消息、分享裂变；公众号主流程（`WxMpController`、`wxmp/*`、`WxOpenConfig` 保留不动）。
- 不新增第 6 个 `/wx/**` 接口；不新增 40330–40337 之外的错误码；不引入 validation、Redis 签到等任何新依赖（除 B7 白名单 miniapp starter）；不新增 `config/RedisConfig`（R1 已接入 `StringRedisTemplate`/ObjectMapper）。
- 不修改 60 个既有业务接口的请求/响应/错误码/状态机；不修改 `sql/create_table.sql`、任何 DDL/索引；不物理删除任何行；不 `mvn clean`；不 `git commit`。
- 不对 `/wx/**` 加 `@OperationLog`（延续 R7 D-3；R7 `operation_log` 92 行只读不删，既有审计端点如被 HTTP 回归调用产生的追加行按 append-only 登记）；不做 TD-19/TD-20 结构性治理（R9）；不做真机微信联调（R9，TD-21）。
- Plan 阶段不写 task、build，不改代码；`doc/2026_12_16/` 归档不改。

---

## 2. 现状核对结论（2026-12-18 开工前只读实测）

### 2.1 仓库 / 进程 / 环境

- `git log --oneline -3`：`3173ee8 docs: 补充 P0-03 Git 基线已完成记录`、`24a758b chore: 初始化仓库并提交 P0 工程基线（P0-01~P0-18）`；当前分支 `feature/p0-baseline`，`git status --short` 共 **111** 条（历史阶段改动均未提交，本阶段不 commit）。
- `doc/2026-12-18/` 现有 R7 三件套与 `Enter R6 Stage.md`；本次仅新增 plan，R7 文档不修改。
- JDK `C:\Users\joel\.jdks\corretto-1.8.0_514` 存在；端口 **8101 无 LISTENING**；MySQL PID **8016**（3306/33060）、便携 Redis PID **27000**（6379）存活；Redis database 2 `casp:*` key 数实测 **0**；Maven Central `wx-java-miniapp-spring-boot-starter-4.4.0.pom` 实测 HTTP **200**。
- 现有日志/证据 `target/r7-http/`、`target/r7-backup/casp_db-pre-r7-09-55-28.sql` 保留；`target/` 不清理。

### 2.2 库表与数据实测（`casp_db`）

- `SHOW INDEX FROM user` 共 **6** 个索引：`PRIMARY(id)`、`uk_userAccount`、`uk_miniOpenId`、`uk_unionId`、`uk_mpOpenId`（均 `Non_unique=0`）、`idx_studentNo`（普通）；`uk_*OpenId/unionId` 列 `Null=YES`、默认 NULL。
- `SHOW FULL COLUMNS FROM user`：`miniOpenId/unionId/mpOpenId` 均 `varchar(64) utf8mb4_unicode_ci DEFAULT NULL`；`SHOW CREATE TABLE user` 实测三列位于 `userPhone` 之后（与 `sql/create_table.sql` 位于 `userRole` 之后的列顺序不同，属既有 TD-07/RK-04 漂移，本阶段零 DDL、不回填、不调整）。
- 行数基线：`user` 总物理 **1263**、活跃 **4**（admin id=1、2023010101 id=2、r2stu01 id=4、r2stu02 id=5，三 openid 列均 NULL）；`activity` 活跃 2；`activity_category` 活跃 5；`activity_sign_up / activity_check_in / student_credit_record / activity_feedback` 活跃均 0；`notification` alive=**426**；`operation_log` 物理 **92** 行（无 deleteTime/updateTime，只追加保护）。
- R8 不触碰 R6/R7 已删除物理行与历史活动 id 410/411/412、256/257（TD-20 秒级 `deleteTime` 撞键风险）。

### 2.3 既有代码盘点（可复用 / 待补缺口）

| 对象 | 现状（实测） | R8 缺口 / 处置 |
| --- | --- | --- |
| `common/ErrorCode.java` | 仅 0/40000/40100/40101/40400/40300/50000/50001/40310–40321/50002；**无 40330–40337** | 追加 8 个微信错误码（D-3） |
| `model/entity/User.java` | 17 列齐全，含 `miniOpenId/unionId/mpOpenId`，`IdType.AUTO`，`@TableLogic deleteTime`（L56-L69、L109-L110） | 不改实体 |
| `resources/mapper/UserMapper.xml` / `UserMapper.java` | resultMap 与 Base_Column_List 已含三 openid 列；Mapper 无自定义方法 | 追加 2 个含已删除行的身份查询（D-4） |
| `model/vo/UserVO.java` / `LoginUserVO.java` | 已不暴露三 openid/口令；`LoginUserVO` 含 `loginToken`（仅登录返回） | 不改；新增 `WxMiniUserVO` 等独立 VO |
| `cache/WxSessionCache.java` / `WxSession.java` | 已实现 `save/get/remove`：`casp:wx:sess:{token}` JSON 5 字段、TTL `casp.wx.session-key-ttl:7200`；`WxSession` 不实现 `toString` | 增补 `updateUserId`（绑定归并）；真正在 R8 启用 |
| `cache/LoginTokenManager.java` | `createToken` 只写 `casp:auth:token:{token}`（TTL 604800）；`getUserId/refresh/removeToken`；无 idx、无按用户吊销 | 增补 idx 维护与 `revokeByUserId`（TD-14，D-7） |
| `aop/LoginTokenInterceptor.java` + `config/CorsConfig.java` | 拦截器解析 `X-Login-Token` → `UserContext`，Redis 异常降级不阻断，`afterCompletion` 强制清理；已注册到 `/**`（排除文档） | 不修改；R8 token 通道沿用 |
| `service/impl/UserServiceImpl.java` | 双通道 `getLoginUser/getLoginUserPermitNull`：token（`UserContext`→Redis→`getById`→`checkLoginable` 封禁检查）优先，session 兜底；`userLogin` 写 session + 签发 token；`matchesPassword` 私有（BCrypt + 存量 MD5 升级）；`userLogout` 删 session 属性 + token；`resetPassword/updateUserBan` 未吊销 token；`isAdmin(HttpServletRequest)` 只读 session（L283-L288） | 抽出 `UserService.matchesLoginPassword`；登录改调；`userLogout` 增删 sess；`resetPassword`/封禁增踢线（TD-14）；`isAdmin(request)` 改双通道（TD-15） |
| `controller/UserController.java` | 14 个接口；`/user/login` 返回 `LoginUserVO`（含 `loginToken`）；写方法均带 `@OperationLog` | 不改 |
| `controller/WxMpController.java` / `config/WxOpenConfig.java` | 公众号 `/` 与 `/setMenu`（保留）；无任何 `/wx/mini/**` | 新增 `WxMiniAuthController`；公众号保留不动 |
| `aop/OperationLogAspect.java` | 已含 `sessionKey/session_key/token/loginToken/password` 掩码规则；不序列化响应体；`/wx/**` 在 R7 D-3 中明确不埋点 | R8 维持 `/wx/**` 不埋点（D-10），不改切面 |
| `pom.xml` / `application.yml` | 有 `wx-java-mp-spring-boot-starter:4.4.0`、`spring-security-crypto`、`spring-boot-starter-data-redis`、`hutool-all`、`easyexcel`；`casp.wx.enabled:false`、`token-ttl:604800`、`session-key-ttl:7200`；redis database 2；`session.store-type:none`；`map-underscore-to-camel-case:false`；context `/api`、端口 8101 | 按 D-1 仅新增 miniapp starter 与配置占位/新属性 |
| 测试现状 | 16 个测试类，全量 **64（63 执行 + 1 skip `CosManagerTest`）**；测试风格 `@SpringBootTest` 真实 MySQL/Redis，`@AfterEach` 定向逻辑清理 | 新增 `WxMiniAuthServiceTest`；扩展 `LoginTokenManagerTest`；预计全量 76–78 |

### 2.4 上游交接逐条接收 / 裁决

- R7 build §10：接口基线 60、DB 基线、环境（8101 FREE/MySQL 8016/Redis 27000）、`@OperationLog` 33 端点、TD-14/15 在 R8 前评估、TD-19/20 与 TD-11/12/16/17 留 R9 —— **全部接收**；TD-14/15 按 D-7 在 R8 落地并计划在 build 关闭；TD-19/20 不动，继续挂 R9。
- R7 D-3/D-10：`/wx/**` 不埋点、`operation_log` 只追加保留 92 行 —— **接收**，R8 明确继续不埋点；R7 92 行不修改不删除，仅既有审计端点被 HTTP Web 回归调用时按只追加登记新增行数 N。
- R6/R7 数据保护：保留账号 id=1/2/4/5、notification 426 基线、R6/R7 物理行与活动 id 不复用 —— **接收**并写入 D-0 与清理脚本约束。
- `plan-wxmini.md` §5.3 idx TTL 7200s 与 token TTL 604800s 不一致、§4.8 密码错误 `PARAMS_ERROR` 与 §5.7 `40337` 不一致、验证环境无真实微信凭据 —— 分别由 D-7/D-3/D-8 裁决并记录，不静默处理。
- `plan-wxmini.md` §4.6 提到删除 `/user/login/wx_open`：经查当前代码已不存在该端点（`UserServiceImpl`/`UserController` 无该方法；`WxOpenConfig` 仅保留配置类），本阶段不额外删除/不触碰，记录为已满足的兼容前提。

---

## 3. 技术方案（按子域）

### 3.1 接口契约

所有响应为既有 `BaseResponse<T>`；DTO/VO 不加 Swagger 注解；Long 沿用全局字符串序列化（`JsonConfig`）；日期格式不变。

| # | 方法 & 路径（context `/api`） | 鉴权 | 请求 DTO | 响应 data | 主要错误码 |
| --: | --- | --- | --- | --- | --- |
| 1 | `POST /wx/mini/login` | 公开 + 开关 | `WxMiniLoginRequest{ String code }` | `WxMiniLoginVO{ String loginToken; Long userId; Boolean needBind; Boolean needPhone; WxMiniUserVO userInfo }` | 40330 / 40000 / 40331 / 40332 / 40333 / 40335 / 40300 / 50002 |
| 2 | `POST /wx/mini/phone` | 需 `X-Login-Token` + 开关 | `WxMiniPhoneRequest{ String code }` | `WxMiniPhoneVO{ String phone }`（脱敏） | 40330 / 40000 / 40100 / 40300 / 40331 |
| 3 | `POST /wx/mini/bind` | 需 token + 开关 | `WxMiniBindRequest{ String studentNo; String password }` | `WxMiniBindVO{ Long userId }` | 40330 / 40000 / 40100 / 40300 / 40337 / 40336 / 40334 |
| 4 | `GET /wx/mini/session` | 需 token + 开关 | — | `WxMiniSessionVO{ Long userId; Boolean needBind }` | 40330 / 40100 / 40300 |
| 5 | `POST /wx/mini/logout` | 需 token + 开关 | — | `Boolean(true)` | 40330 / 40100 / 40300 |

- `WxMiniUserVO` 字段仅 `id/userName/userAvatar/userRole/studentNo`（中文 Javadoc 说明不含 openid/sessionKey/userPassword/用户完整手机号）。
- Controller 只做 `request == null` 判空并读取 `@RequestHeader(value = LoginTokenInterceptor.LOGIN_TOKEN_HEADER, required = false)`，业务分支/校验/事务全部在 Service；对象转换集中 Service。
- `/wx/mini/logout` 无请求体；`/wx/mini/session` 为 GET；其余 POST JSON（`@RequestBody`）。
- 既有 `/user/login`、`/user/logout`、`/user/get/login` 行为保持：`userLogin` 仍写 session + 返回含 `loginToken` 的 `LoginUserVO`；不新增/删除已有端点。

### 3.2 类与文件设计

新增主代码 15 个：

| 文件 | 职责与要点 |
| --- | --- |
| `config/WxMiniConfig.java` | `@Configuration`；`@Bean WxMaService`：`WxMaDefaultConfigImpl` 设置 `@Value("${wx.miniapp.appid:}")` / `@Value("${wx.miniapp.secret:}")`，用 `WxMaServiceImpl` 装配；appid/secret 为空不抛启动异常（仅真实调用时失败转 40331）；日志不打印 secret |
| `config/WxMiniProperties.java` | `@ConfigurationProperties(prefix="casp.wx")` + `@Component`（或 `@EnableConfigurationProperties`）：`enabled`（默认 false）、`sessionKeyTtl`(7200)、`tokenTtl`(604800)、`loginCodeTtl`(300)、`bindMaxFail`(5)、`bindLockTtl`(600)、`stubEnabled`(false)，均带中文 Javadoc |
| `manager/WxMiniManager.java` | `code2Session(String code)` 返回 `WxMiniSession`；`getPhoneNumber(String code)` 返回手机号；根据 `properties.isStubEnabled()` 分支：stub 解析 `stub|openid|unionId|nonce` / `stub-phone|phone|nonce`（openid 为空返回空串由 Service 抛 40332；sessionKey 用 `UUID.randomUUID()` 去掉 `-` 生成，不从 code 推导）；生产调用 `wxMaService.getUserService().getSessionInfo(code)` / `getPhoneNoInfo(code)`；异常统一转 `BusinessException(WX_CODE_INVALID)`（不打印 code/sessionKey/手机号） |
| `manager/WxMiniSession.java` | 内部数据载体 `openId`、`unionId`、`sessionKey`，**刻意不实现 `toString()`**（对齐 `WxSession` 防泄漏约定），仅 Manager→Service 局部流转 |
| `service/WxMiniAuthService.java` | 接口：`WxMiniLoginVO login(WxMiniLoginRequest request)`、`WxMiniPhoneVO getPhone(WxMiniPhoneRequest request, String loginToken)`、`WxMiniBindVO bind(WxMiniBindRequest request, String loginToken)`、`WxMiniSessionVO getSession(String loginToken)`、`boolean logout(String loginToken)` |
| `service/impl/WxMiniAuthServiceImpl.java` | 编排（详见 §3.3–§3.6）：开关校验、防重放、登录匹配/建号/并发重试、绑定归并/限流、手机号脱敏、会话/登出；注入 `WxMiniProperties`、`WxMiniManager`、`UserService`、`LoginTokenManager`、`WxSessionCache`、`StringRedisTemplate`、`TransactionTemplate`；不在方法上持有外部 HTTP 长事务 |
| `controller/WxMiniAuthController.java` | `@RestController`、`@RequestMapping("/wx/mini")`、`@Slf4j`；5 个方法分别调用 Service 并 `ResultUtils.success`；不对 `/wx/**` 加 `@OperationLog` |
| `model/dto/wxmini/WxMiniLoginRequest.java` | `String code`，中文 Javadoc（≤128、非空） |
| `model/dto/wxmini/WxMiniPhoneRequest.java` | `String code`，中文 Javadoc |
| `model/dto/wxmini/WxMiniBindRequest.java` | `String studentNo`、`String password`，中文 Javadoc；不打印/不记录密码 |
| `model/vo/WxMiniLoginVO.java` | `loginToken`、`userId`、`needBind`、`needPhone`、`userInfo`（`WxMiniUserVO`） |
| `model/vo/WxMiniUserVO.java` | `id`、`userName`、`userAvatar`、`userRole`、`studentNo`；明确不暴露 openid/口令/完整手机号 |
| `model/vo/WxMiniSessionVO.java` | `userId`、`needBind` |
| `model/vo/WxMiniBindVO.java` | `userId` |
| `model/vo/WxMiniPhoneVO.java` | `phone`（脱敏后的字符串） |

新增测试 1 个（预计 12–14 方法）：`src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java`。

修改既有文件 10 个（含 1 测试）：

| 文件 | 改动限定 |
| --- | --- |
| `pom.xml` | 仅新增 `wx-java-miniapp-spring-boot-starter:4.4.0` 依赖块 |
| `src/main/resources/application.yml` | 仅按 D-1 增加 `wx.miniapp.appid/secret` 占位与 `casp.wx.login-code-ttl/bind-max-fail/bind-lock-ttl/stub-enabled`；既有值不变 |
| `common/ErrorCode.java` | 追加 40330–40337 共 8 个枚举常量与中文 message |
| `cache/LoginTokenManager.java` | `createToken` 增加写 `casp:wx:sess:idx:{userId}`（TTL=tokenTtl）；`removeToken` 同步清理 idx（值匹配时）；新增 `revokeByUserId(Long userId)`；保持 `@Value` TTL 注入不变 |
| `cache/WxSessionCache.java` | 新增 `updateUserId(String loginToken, Long userId, String openId, String unionId)`：读原 sess、保留 `sessionKey/loginTime`、更新 userId/openId/unionId 并重置 TTL=sessionKeyTtl；`save/get/remove` 语义不变 |
| `service/UserService.java` | 新增 `boolean matchesLoginPassword(User user, String rawPassword)`（Javadoc 说明 BCrypt + 存量 MD5 升级） |
| `service/impl/UserServiceImpl.java` | `userLogin` 改调 `matchesLoginPassword`（原私有方法收敛为 public 实现）；`userLogout` 追加 `wxSessionCache.remove(token)`；`resetPassword` 成功后、`updateUserBan(userId, true)` 成功后调用 `loginTokenManager.revokeByUserId(userId)` 并删除被吊销 token 的 sess；`isAdmin(HttpServletRequest)` 改为 `isAdmin(getLoginUserPermitNull(request))`；注入 `WxSessionCache` |
| `mapper/UserMapper.java` | 新增 `User selectByMiniOpenIdIncludingDeleted(String miniOpenId)`、`User selectByUnionIdIncludingDeleted(String unionId)`（`@Param`） |
| `resources/mapper/UserMapper.xml` | 新增 2 个 `<select>`：`SELECT <include refid="Base_Column_List"/> FROM user WHERE miniOpenId = #{miniOpenId} LIMIT 1`（unionId 同理）；显式列、`#{}`、无 JOIN；**故意不写 `deleteTime IS NULL`**（用于识别注销账号 40335，Javadoc/XML 注释说明唯一例外） |
| `src/test/java/com/yupi/springbootinit/cache/LoginTokenManagerTest.java` | 追加 idx 写入/清理/`revokeByUserId` 断言（+1 方法） |

### 3.3 登录主链路（`WxMiniAuthServiceImpl.login`）

1. `ThrowUtils.throwIf(!properties.isEnabled(), ErrorCode.WX_DISABLED)`。
2. `request == null || StringUtils.isBlank(request.getCode()) || code.length() > 128` → `PARAMS_ERROR`（40000）；`code = code.trim()`? 微信 code 不做 trim 以外修改；trim 后空 → 40000。
3. 防重放：`Boolean first = stringRedisTemplate.opsForValue().setIfAbsent("casp:wx:code:" + code, "1", properties.getLoginCodeTtl(), TimeUnit.SECONDS)`；`if (!Boolean.TRUE.equals(first)) throw WX_CODE_INVALID`（并发同 code 仅 1 个通过）。
4. `WxMiniSession wx = wxMiniManager.code2Session(code)`（外部调用，**不在 DB 事务内**）；`openId` 空白 → 40332；`sessionKey` 空白 → 40333；`unionId` 空白归一为 null。
5. 账号解析（事务内、每轮新事务）：
   - 若 unionId 非空：先查有效用户（`userService.getOne` / QueryWrapper eq unionId + 默认逻辑删除自动过滤）；未命中查含已删除（Mapper 自定义）→ 命中已删除抛 40335；
   - 若未命中且 openId 非空：查有效 `miniOpenId`；未命中查含已删除 → 命中已删除 40335；
   - 命中有效用户：`ban` → 40300；按需补写空列（`miniOpenId` 为空则 set openId，`unionId` 为空且 wx.unionId 非空则 set unionId；使用 `LambdaUpdateWrapper` 仅更新非空变化列，不覆盖其他字段/不改密码）；若补写撞唯一键则转入并发重查逻辑；
   - 未命中：构造新 `User`：`userAccount` 生成（见 D-4）、`userPassword=passwordEncoder.encode(UUID.randomUUID().toString().replace("-",""))`（注入 `PasswordEncoder`）、`userRole="user"`、`miniOpenId=openId`、`unionId=wx.unionId`；`save(user)`；`userAccount` 撞唯一键时重试随机账号最多 3 次；`miniOpenId/unionId` 撞唯一键时回滚并进入并发重查；
   - 并发重查最多 3 轮：捕获 `DuplicateKeyException` 后在新事务按 `unionId → miniOpenId` 重查有效行（若命中已删除 40335）；仍失败抛 `CONCURRENT_ERROR`（50002）。
6. 签发会话（DB 成功之后）：`String token = loginTokenManager.createToken(user.getId()); wxSessionCache.save(token, user.getId(), openId, wx.getUnionId(), wx.getSessionKey());`（`sessionKey` 仅作为方法参数传递，不进入 VO/日志）。
7. 组装 `WxMiniLoginVO`：`needBind = StringUtils.isBlank(user.getStudentNo())`、`needPhone = StringUtils.isBlank(user.getUserPhone())`、`userInfo` 用 `WxMiniUserVO`（不拷贝 openid/password/phone）；`userId` 为 Long（Jackson 输出字符串）。
8. 日志：仅允许 `log.info("wx mini login success, userId={}", ...)`；**禁止**打印 code/sessionKey/unionId/openid 全值（如需排障可打 openid 前 6 位或仅 userId）。

### 3.4 绑定学号（`WxMiniAuthServiceImpl.bind`）

1. 开关校验（40330）→ 参数校验：`request != null`、`studentNo`/`password` 非空、`studentNo.length()<=32`（列宽）、`password.length()<=128` 否则 40000。
2. 解析 token 对应用户（D-6 helper）：token 空白/Redis 无值/用户不存在/已删除 → 40100；用户 `ban` → 40300。
3. 限流：`String failKey = "casp:wx:bind:" + currentUser.getId();` 读取当前值，若 `>= bindMaxFail`（默认 5）→ 40337「尝试次数过多，请稍后再试」；不泄露剩余次数细节可省略。
4. 查目标：`QueryWrapper<User>` 条件 `deleteTime IS NULL`（MP 自动）AND `userRole='user'` AND `(userAccount = studentNo OR studentNo = studentNo)`；`list()` 数量必须为 1，否则 `recordBindFailure(failKey)` 并 40337。
5. 密码校验：`userService.matchesLoginPassword(target, password)`；false → `recordBindFailure(failKey)` 并 40337；`recordBindFailure`: `INCR failKey`，首次（返回 1）设置 `expire(bindLockTtl)`；成功则 `delete(failKey)`。
6. 冲突检查（见 D-5）：`target.id == current.id` 且 `openId.equals(target.miniOpenId)` → 幂等返回 `target.id`；目标 `miniOpenId` 非空且不等于 openId → 40336；目标 `unionId` 非空且与当前 unionId 不同 → 40334。
7. 事务合并（`@Transactional(rollbackFor = Exception.class)` 独立方法/TransactionTemplate）：取 Redis `casp:wx:sess:{token}` 的 openId/unionId（当前登录必须有 sess，否则 40333）；若 `current.id != target.id`：`UPDATE user SET miniOpenId=NULL, unionId=NULL, deleteTime=NOW(), updateTime=NOW() WHERE id=currentId AND miniOpenId=openId`（带条件防并发，0 行视为并发冲突 50002/40336）；`UPDATE user SET miniOpenId=openId, unionId=COALESCE(unionId, currentUnionId), updateTime=NOW() WHERE id=targetId AND deleteTime IS NULL AND (miniOpenId IS NULL OR miniOpenId=openId)`；捕获 `DuplicateKeyException` → 40336（若错误信息涉及 unionId 则 40334，实现可按约束名判断并记录 DV 若无法区分则统一 40336）；若 `current.id == target.id` 且目标 openId 为空：仅补写目标 miniOpenId/unionId。**禁止 `updateById` 全字段覆盖**（避免覆盖目标密码等）。
8. 提交后 Redis 迁移：`loginTokenManager.rebind(token, currentUserId, targetUserId)`（原子性按顺序：auth 值更新为目标 id、旧 idx 若=token 删除、新 idx=token、auth 与 idx TTL 重置为 tokenTtl）；`wxSessionCache.updateUserId(token, targetUserId, openId, currentUnionId)`；返回 `{userId: targetId}`。
9. 日志仅记录 currentUserId/targetUserId，不打印 password/studentNo 全值（可用掩码/脱敏或只记 id）。

### 3.5 手机号 / 会话 / 登出

- `getPhone(req, token)`：开关 40330 → 参数 `code` 非空≤128 否则 40000 → token 用户解析（40100/40300）→ `wxMiniManager.getPhoneNumber(code)`（失败 40331）→ 空白结果视为 40331 → 脱敏（`length >= 7`: 前 3 + `****` + 后 4；否则 `***`）→ `WxMiniPhoneVO`。不落库、不入 Redis、不打印原值。
- `getSession(token)`：开关 40330 → token 用户解析（40100/40300）→ `WxMiniSessionVO{userId, needBind}`（needBind 同登录口径）。
- `logout(token)`：开关 40330 → token 为空或 `loginTokenManager.getUserId(token) == null` → **40100**；已封禁用户允许登出清理会话并返回 `true`（不因 ban 阻断本地态清理）；依次 `wxSessionCache.remove(token)`、`loginTokenManager.removeToken(token)`（内部清 idx 若匹配）、`UserContext.clear()`，返回 true。重复登出 token 已不存在 → 40100。

### 3.6 Redis key 与 token 管理（TD-14）

| Key | Value | TTL | 写入方 | 说明 |
| --- | --- | --- | --- | --- |
| `casp:wx:sess:{loginToken}` | JSON `{userId,openId,unionId,sessionKey,loginTime}` | `session-key-ttl` 7200 | `WxSessionCache.save` / `updateUserId` | 仅存 5 字段；不存手机号/学号/密码/完整用户 |
| `casp:auth:token:{loginToken}` | `String.valueOf(userId)` | `token-ttl` 604800 | `LoginTokenManager.createToken` / `rebind` | 鉴权索引；登出/改密/封禁删除 |
| `casp:wx:code:{code}` | `"1"` | `login-code-ttl` 300 | `WxMiniAuthServiceImpl.login` | 防重放；无敏感数据 |
| `casp:wx:bind:{userId}` | 失败次数整数 | `bind-lock-ttl` 600 | `bind` 失败/成功 | 不含学号/密码 |
| `casp:wx:sess:idx:{userId}` | `loginToken` | `token-ttl` 604800（D-7 裁决） | `LoginTokenManager.createToken` / `rebind` / `removeToken` | 反查最新 token 用于踢线；单用户仅保留最新 token |

- `LoginTokenManager.revokeByUserId(userId)`：`get idx` → 非空则 `delete auth token`、`delete idx` 并返回被吊销 token；若 idx 缺失则返回 null（不报错）。
- `UserServiceImpl.resetPassword(userId, rawPassword)`：更新口令成功后调用 `revokeByUserId`，返回 token 非空则 `wxSessionCache.remove(token)`；不改变既有重置校验/返回值。
- `UserServiceImpl.updateUserBan(userId, banned)`：目标非 admin 校验不变；`banned=true` 更新成功后踢线；`banned=false` 不踢线。
- `UserServiceImpl.userLogout(request)`：保持未登录 40100 行为；令牌存在时 `loginTokenManager.removeToken(token)`（清 auth+idx）并 `wxSessionCache.remove(token)`；session 属性清除、`UserContext.clear()` 保持。
- `LoginTokenInterceptor` 不改：R1 行为（解析 + 清理 + Redis 异常降级）继承；滑动续期不是 G9 判据，本轮不新增（记录为不做范围/如需 R9 再评估）。

---

## 4. 数据、一致性与清理方案

### 4.1 写库清单（零 DDL）

| 表 | 操作 | 触发 | 说明 |
| --- | --- | --- | --- |
| `user` | INSERT | 小程序首次登录（无匹配） | 列仅 `userAccount/userPassword/userAvatar/userProfile/userRole/miniOpenId/unionId/mpOpenId/studentNo/userName/userCollege/userClass/userPhone` 中必要字段；审计列由 DB 默认值；`IdType.AUTO` |
| `user` | 条件 UPDATE（部分列） | 登录补写空 openid/unionId；绑定归并 | `miniOpenId`/`unionId`/`deleteTime`/`updateTime` 指定列；不整行覆盖、不改口令/角色（绑定不改目标密码，临时账号 PIN 随机） |
| 其他 8 张表 | **零写入**（`operation_log` 仅既有审计端点追加） | — | R8 不写活动/报名/签到/学分/评价/通知；`/wx/**` 不写 `operation_log`；既有带审计注解的端点被 HTTP 回归调用时只追加 N 行并登记（R7 92 行不修改不删除） |

### 4.2 对账 SQL 口径（Q1–Q6）

| 编号 | 对账项 | 可直接执行口径与判据 |
| --- | --- | --- |
| **Q1** | openid/unionId 唯一性 | `SELECT miniOpenId, COUNT(*) c FROM user WHERE miniOpenId IS NOT NULL GROUP BY miniOpenId HAVING c > 1;` 与 `unionId` 同查，均 Empty set；`userAccount` 同查 Empty；全表活跃 `wx_%` 用户中重复 openid=0 |
| **Q2** | `session_key` 零落库 | `SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND COLUMN_NAME LIKE '%session%';` = 0；`SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME LIKE '%session%';` = 0；`SHOW FULL COLUMNS FROM user` 无 sessionKey/session_key；`grep -R "session_key\|sessionKey" src/main/java` 仅允许 `WxSession/WxSessionCache/WxMiniSession/WxMiniManager/注释/脱敏键名`，无 Entity/DTO/VO/日志输出 |
| **Q3** | 数据库结构不变 | `SHOW CREATE TABLE user` / `SHOW INDEX FROM user` 与开工基线一致（6 索引、3 个可空 openid 唯一键、列类型 varchar64）；`SHOW COLUMNS` 9 表数量不变；无 DDL 执行记录 |
| **Q4** | 基线数据未受损 | 有效 `user` = 4（id=1/2/4/5 的 `deleteTime IS NULL`、口令哈希未变、三 openid 列仍 NULL）；`notification` alive=426 且 426 行 `id/isRead/readTime` diff 为空；R7 `operation_log` 92 行完整且未修改/删除，R8 追加行数 N 单独登记（`/wx/**` 0 行），终态=92+N；`activity`=2；`activity_category`=5；`signup/checkin/credit/feedback` alive=0；R6/R7 物理行数量不变 |
| **Q5** | R8 清理残留 | 清理后 `SELECT COUNT(*) FROM user WHERE deleteTime IS NULL AND (userAccount LIKE 'wx\\_%' OR userAccount LIKE 'r8%' OR miniOpenId LIKE 'r8%' OR unionId LIKE 'r8%' OR studentNo LIKE 'r8%');` = 0；按记录的 R8 夹具 id 清单查活跃=0；物理行保留（`deleteTime` 非空，记录总数）；保护账号/基线不变 |
| **Q6** | Redis 终态与凭据 | 收尾 `redis-cli.exe -n 2 --scan --pattern 'casp:*'` = 0 key（基线 0）；R8 产生的 auth/sess/idx/bind/code key 无残留；`target/r8-http/` 中 token/code/手机号全值临时文件用 `DeleteFile` 删除并复扫字面值 0；应用日志/操作日志无 sessionKey/明文密码/token 泄漏；8101 FREE、MySQL/Redis 存活 |

### 4.3 测试数据隔离与清理

- 自动化测试：所有 R8 用户使用 `r8ut`/`wx_` 前缀 + `nanoTime` 唯一；openid 使用 `r8openid_<nano>`、unionId `r8union_<nano>`；测试内 `@AfterEach` 按 id 调用 `userService.removeById` 并 `redisTemplate.delete` 已知 token/code/bind/idx key；不物理删除；重复运行不撞 `uk_miniOpenId`（新 nano），也不复用已删除 openid（期望 40335 用例除外）。
- HTTP 取证：所有夹具统一 `R8-HTTP-`/`r8http...` 前缀 + 运行时间戳；记录用户 id 到 `target/r8-http/T-WX10-fixture-ids.txt`；清理统一使用带主键+前缀条件的 `UPDATE user SET deleteTime=NOW() WHERE id IN (..) AND (userAccount LIKE 'r8%' OR userAccount LIKE 'wx\\_%')`（不走带 `@OperationLog` 的管理员 `/user/delete`，避免追加审计行）；执行前同条件 `SELECT COUNT(*)`、执行后记录 affected、残留扫描 Q5=0；物理行保留。
- 绑定目标学生夹具使用新建 R8 普通 `user`（带 `studentNo`/密码），**不使用保留账号 id=1/2/4/5**；测试结束后逻辑删除夹具。
- Redis 清理仅按已知 token/userId/code 精确 `DEL`，不 `FLUSHDB`、不扫描删除未知 key；基线 0 key 使得 Q6 零残留可判定。
- `operation_log`：`/wx/**` 不埋点；HTTP 夹具清理不使用带审计注解的 `/user/delete`，统一 SQL 逻辑删除；R8 自动化测试直接调 Service（不触发 Controller 审计切面）避免新增审计行。既有带审计注解的 Web 回归端点（`/user/login`、`/user/logout`）若经 HTTP 调用，按 append-only 追加 N 行，R7 92 行不修改不删除，终态 **92+N** 登记到 `T-WX09-oplog-delta.txt`。
- `notification` / 保留账号 / R6、R7 物理行：不做任何写入/清理；Q4 校验 426 行 `id/isRead/readTime` diff 为空、活跃 user=4。

### 4.4 清理执行序（build T-WX10）

1. 记录清理前基线：`operation_log` count=92（或 +N）；R8 user ids list；Redis keys list（预期 R8 keys only）。
2. R8 夹具逻辑删除 SQL（带 id IN + 前缀 + `deleteTime IS NULL` 条件，先 SELECT 计数）→ affected 记录；清理后 Q5=0。
3. Redis 精确删除 R8 已知 key + 等待/删除 code/bind keys；`--scan --pattern 'casp:*'` = 0。
4. 验证保留基线 Q4（user 4、notification 426 diff、operation_log R7 92 行未变、activity/category 等）；`operation_log` 新增行（如有）单独计数不作清理。
5. 停自建 jar，确认 8101 FREE；确认 MySQL 8016/Redis 27000 存活。

### 4.5 独立验算

- SQL：Q1–Q6 全部使用 mysql 客户端独立查询，不复用 Service 结果；openid/unionId 重复用 GROUP BY；notification 基线用 `id/isRead/readTime` 校验（沿用 R6/R7 数据）。
- Redis：`redis-cli.exe -n 2 --scan --pattern 'casp:*'` + `TTL`/`TYPE`/`GET` 检查（证据文件对 sessionKey 值打码，仅记录字段名/存在性）；独立核对 sess JSON 仅 5 字段、TTL 区间、auth value=userId、idx=token、code/bind 存在与消失。
- 安全检索：代码 `grep -R "sessionKey\|session_key"` 人工分类；响应/日志/DB 扫描 sessionKey 随机值 0 命中（临时变量脚本不把明文写进证据文件）；`SHOW FULL COLUMNS` 核对。
- 接口文档：抓 `/v2/api-docs` 原始键 diff，确认只新增 5 个 `/api/wx/mini/*` 键，既有键不消失（用 python/grep 统计）。

---

## 5. 测试与 HTTP 取证计划

### 5.1 新增自动化测试（预计 12–14 用例）

`WxMiniAuthServiceTest`（`@SpringBootTest(properties = {"casp.wx.enabled=true", "casp.wx.stub-enabled=true"})`，真实 MySQL/Redis）：

| 用例 | 断言要点 |
| --- | --- |
| W-T1 首次登录建号 | stub code `stub|r8openid_<n>||n1` → 返回 token(32hex)/userId/needBind=true/needPhone=true/userInfo 不含 openid/password；DB 新增 user：`miniOpenId`、`wx_` 账号、`userRole=user`、BCrypt 密文非空、`studentNo/userName=NULL`；Redis sess/auth/idx 存在且 TTL 区间正确；`sessionKey` 不在响应/日志 |
| W-T2 二次登录不重复 | 同 openid 不同 nonce 再次登录 → 同 userId、活跃用户增量 0、新 token≠旧 token；两次 token 均可 `/session`；`unionId` 为空(NULL) |
| W-T3 并发同一 openid | 20 线程不同 nonce 同 openid 并发 login → 全部成功、userId 相同、活跃行仅 1、SQL duplicate_groups=0；ObjectMapper 序列化 VO 不含 `sessionKey/openid` 字段名 |
| W-T4 code 重放与非法 code | 同 code 第二次 → 40331；格式非法 code → 40331；空/超长 code → 40000；code key 存在后 40331；被使用一次后不落库 |
| W-T5 开关与边界 | 临时设置 `WxMiniProperties.enabled=false`（finally 恢复）→ 5 个端点均 40330；空 openid 桩 `stub|||n` → 40332；stub `stub|r8openid_<n>||empty-session-key` 返回空 sessionKey → 40333；目标 ban → 40300；已逻辑删除 openid 重登 → 40335 |
| W-T6 unionId 归并 | 预置 R8 用户（miniOpenId NULL，unionId=`r8union_<n>`）→ 登录返回 `unionId` → 命中并补写 miniOpenId，不新建行；已有 miniOpenId 空 unionId 用户 → 补写 unionId |
| W-T7 绑定成功与归并 | 新建 R8 学生账号（带 studentNo + BCrypt 密码）；wx 新登录拿到 token；调 bind(studentNo,password) → 返回目标 userId；目标 miniOpenId=openid、unionId 补写；占位用户 openid 清空+`deleteTime` 非空；Redis auth=目标 id、sess.userId=目标、idx 迁目标；`/session` 返回目标 id；目标原数据不变 |
| W-T8 重复绑定 40336 与冲突 | 第二个 wx 新登录后 bind 同一 studentNo → 40336；密码错误 → 40337 且失败计数+1；连续 5 次错误后第 6 次即使正确密码 → 40337（限流）；成功绑定后限流 key 删除；无/错 token → 40100 |
| W-T9 手机号端点 | 桩 `stub-phone|13800001234|n` → 返回 `138****1234`；响应/日志不含明文；DB userPhone 未改；无效格式/错误 code → 40331；空 code 40000；无 token 40100 |
| W-T10 会话与登出 | `/session` 有效 token 返回 userId/needBind；无/错/已登出 token → 40100；logout 返回 true；sess/auth/idx 三 key 消失；旧 token `/session` 40100；重复 logout 40100；业务 `userService.getLoginUser` 旧 token → 40100 |
| W-T11 TD-14 踢线与 TD-15 | 创建 R8 token/idx；调用 `userService.resetPassword` 后旧 token `getUserId`=null 且 sess 已删；创建 token 后 `updateUserBan(userId,true)` → 旧 token 失效；`isAdmin(request)` 用 token admin 返回 true、token 学生 false（MockHttpServletRequest + UserContext 清理） |
| W-T12 基线与清理 | 断言 R8 未触碰 `notification` 426 / 保留账号 / `operation_log`（测试内不访问带审计 Controller）；finally 清理所有 R8 用户逻辑删除与 Redis keys；断言活跃 R8 残留=0 |

- 扩展 `LoginTokenManagerTest`：`createToken` 写 idx、`removeToken` 删 idx（值匹配）、`revokeByUserId` 返回并清除（+1 方法）。
- 测试运行：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"` → 定向 `./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,LoginTokenManagerTest'` → 全量 `./mvnw.cmd test`；不 `mvn clean`；日志 `target/r8-retest.log`、`target/r8-full-test.log`。
- 注意：测试中 `UserServiceImpl` 的 ban/reset 测试对象为 R8 临时用户，不触碰保留账号；所有 MockHttpServletRequest 的 `UserContext`/`RequestContextHolder` 在 finally 清理（沿用 R7 测试范式）。

### 5.2 HTTP 取证计划（`target/r8-http/`，T-WX00～T-WX10）

| 编号 | 场景 | 步骤与关键断言 | 证据文件 |
| --- | --- | --- | --- |
| **T-WX00** | 备份、冷启动、api-docs 基线 | 先 `mysqldump --login-path=casp ... > target/r8-backup/casp_db-pre-r8-<HH-mm-ss>.sql` 记录 B/SHA256；`./mvnw.cmd package -DskipTests`；后台启动 jar（记录 PID/日志 `target/r8-app.log`）；`CASP_WX_ENABLED` 默认 false 时抓 api-docs（原始 62 键）并确认 `/api/wx/mini/*` 5 键已注册；再以 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true` 重启（或另起端口同 8101 前停旧）抓 api-docs 原始 **67** 键/业务 65，diff 仅 +5；记录 Redis db2 0 key | `T-WX00-api-docs-before/after.json`、`T-WX00-summary.txt`、备份文件 |
| **T-WX01** | 灰度开关与参数校验 | 默认关闭 jar（或环境未启用）：5 端点逐一请求 → 全部 **40330**；启用后：login 空/超长 code → **40000**；bind 空字段 → 40000；phone 空 code → 40000；无 token 调 phone/bind/session/logout → **40100**；错误 token → 40100 | `T-WX01-disabled-*.json`、`T-WX01-params.json` |
| **T-WX02** | 首次登录与二次不重复 | stub code `stub|r8openid_<ts>||n1` → 200/code=0，字段与类型（userId 字符串、loginToken 32 位）；SQL 查新增 user 行各列；二次登录（不同 nonce 同 openid）→ 同 userId、user 行数不变、新 token；响应体不含 `sessionKey/session_key/openid` 字段与值；`needBind=true/needPhone=true` | `T-WX02-login1.json`、`T-WX02-login2.json`、`T-WX02-sql.txt` |
| **T-WX03** | 并发与防重放 | 同一 code 连续两次 → 第 2 次 **40331**；并发 10 个相同 code 请求 → 恰 1 个成功其余 40331；20 个不同 nonce 相同 openid 并发 login → 全部成功同 userId、活跃行 1、Q1 无重复；响应无 sessionKey | `T-WX03-replay-*.json`、`T-WX03-concurrent.txt` |
| **T-WX04** | Redis 会话与 B6 三重验证 | 取 token 查 Redis db2：`casp:wx:sess:{token}` 存在、TTL≈7200、JSON 字段集合恰 5 个（sessionKey 值在证据中掩码，仅输出布尔存在）；`casp:auth:token:{token}` 值=userId、TTL≈604800；`casp:wx:sess:idx:{userId}`=token；DB 无 session 列/表（Q2）；响应/日志/operation_log 搜 sessionKey 随机值 0 命中 | `T-WX04-redis.txt`、`T-WX04-b6-scan.txt` |
| **T-WX05** | 绑定学号成功与归并 | 管理员创建/准备 R8 学生账号（`R8-HTTP-Stu`，带 studentNo+已知口令）；新 wx 登录 → token；`POST /wx/mini/bind`（studentNo+password）→ code=0 `{userId=学生id}`；SQL 目标 miniOpenId/unionId 写入、占位行 openid 置 NULL + deleteTime 非空；Redis auth/sess/idx 指向目标 id；`GET /wx/mini/session` 返回目标 id、needBind=false；用 token 调 `GET /user/get/login` 返回目标用户（原学生数据可见） | `T-WX05-bind.json`、`T-WX05-sql.txt`、`T-WX05-redis.txt`、`T-WX05-session.json` |
| **T-WX06** | 绑定负向与限流 | 第二 wx 登录绑定同一学号 → **40336**；密码错误 ×5 → 40337（计数 1..5），第 6 次正确密码 → 40337；记录 Redis `casp:wx:bind:{userId}` 值与 TTL；成功绑定后 counter 清零；缺/错 token 40100；绑定被 ban 目标/非 user 角色 → 40337 | `T-WX06-bind-errors.json`、`T-WX06-rate-limit.txt` |
| **T-WX07** | 手机号端点 | 绑定/登录后用 token 调 `/wx/mini/phone` code `stub-phone|13800001234|n` → code=0、`phone=138****1234`；响应无 openid/sessionKey/明文手机号；DB 目标 `userPhone` 未变；错 code → 40331；无 token 40100；空 code 40000 | `T-WX07-phone-*.json`、SQL 摘录 |
| **T-WX08** | 会话与登出即删 key | `GET /wx/mini/session` 有效 → userId；`POST /wx/mini/logout` → true；redis-cli 检查 sess/auth/idx 均不存在；旧 token 调 `/wx/mini/session` 与 `/user/get/login` → **40100**；重复 logout → 40100 | `T-WX08-logout.json`、`T-WX08-redis-after.txt`、`T-WX08-oldtoken.json` |
| **T-WX09** | Web 回归与 TD-14 | `POST /user/login`（admin id=1）→ 200、返回 `loginToken`；`GET /user/get/login` 带 token/cookie 均 200；`POST /user/logout` → true；记录本次 HTTP 产生 `operation_log` 追加行数 N（R7 92 行完整未改）；重置口令/封禁踢线用自动化 W-T11 证明（如 HTTP 重放则单独记录新增审计行，不清理）；确认既有接口路径/响应字段无变化 | `T-WX09-web-*.json`、`T-WX09-oplog-delta.txt` |
| **T-WX10** | Q1–Q6、清理、合规、停机与凭据 | 执行 Q1–Q6 SQL/Redis 检查；R8 夹具用户按主键+前缀条件 `UPDATE user SET deleteTime=NOW()` 逻辑删除（先 SELECT 计数→affected→Q5 残留 0）；Redis 按已知 key 精确 DEL → `casp:*` scan 0；冻结/改动文件哈希与 diff（pom/yml/ErrorCode/User等仅授权范围）；`git status --short`；静态检索（注解/事务/密钥/session_key 三重检索/无 validation）；停自建 jar，netstat 确认 8101 FREE、MySQL/Redis 存活；删除 token/登录响应/含 code+sessionKey 临时文件并复扫 0 | `T-WX10-cleanup.txt`、`T-WX10-Q1-Q6.txt`、`T-WX10-compliance.txt`、`T-WX10-frozen-sha.txt`、`T-WX10-env.txt` |

- 所有 HTTP 请求用 `curl.exe`（Git Bash 下不用别名），JSON body 以文件 `--data-binary "@target/r8-http/..."` 发送；token 只在 shell 变量或临时文件流转，**不写入 build 文档**，收尾删除并复扫。
- stub 仅用于取证；jar 启动参数记录到 build §3，但生产默认 `casp.wx.enabled=false`、`stub-enabled=false`。
- api-docs 原始键数口径：`keys(/paths)` 全部键计数，扣除非业务键 `/api/` 与 `/api/setMenu`，R8 后 **67−2=65**；只允许 5 个新键出现，既有 57/60 个路径键不得减少。

---

## 6. 风险、回滚与偏差管理

| 风险 | 影响 | 应对 / 预案 |
| --- | --- | --- |
| 首次下载 `wx-java-miniapp` 依赖失败/版本冲突 | 无法编译或启动 Bean 冲突 | 实测 Maven Central 可达（200）；与 wx-java-mp 同版本 4.4.0；`WxMiniConfig` 自建 `WxMaService` 并利用 starter `@ConditionalOnMissingBean` 兼容；若 starter 自动配置空配置启动异常，则调整 `application.yml` 的 `wx.miniapp` 占位/排除自动配置（记 DV-R8 并在 build 登记），不静默改范围 |
| 桩模式被误开启到生产 | 任何人都可伪造登录 | 默认 `stub-enabled=false`；仅启动环境显式设置；新增 **TD-21** 归 R9 上线检查；build 记录 jar 实跑参数与默认配置 |
| 真实微信 API 未经真机验证 | 线上 code2Session/phone 方法签名或 errcode 行为差异 | 本阶段验证边界声明（D-8）：真实链路以代码审查 + 桩模式行为证明，真机联调归 R9；`WxMiniManager` 异常兜底统一转 40331，不把底层的 secret/sessionKey 写入日志/响应 |
| 并发登录重查在 RR 事务中看不到新行 | 20 并发登录部分失败或重复建号 | 每轮建号/重查使用新事务（`TransactionTemplate` 或独立 `@Transactional` Bean 方法），捕获 `DuplicateKeyException` 后新事务重查；W-T3 + T-WX03 验证 |
| `session_key` 泄漏到响应/日志/库 | B6 红线失败 | `WxMiniSession/WxSession` 不实现 `toString`；VO 不含该字段；Controller 不接收/不返回；日志只打 userId；T-WX04/Q2 三重扫描；OperationLog 不埋点 `/wx/**` |
| 绑定归并破坏保留账号/数据 | 基线受损 | 目标仅 `userRole=user` 且非保留 id 的 R8 夹具；冲突检查 + 条件 UPDATE + 事务回滚；Q4/Q5 复核保留账号/基线 |
| 清理误删历史/追加审计行 | 数据回退/门禁失败 | 清理只按 R8 记录的 id 清单 + 前缀条件逻辑删除；不调用带 `@OperationLog` 的 `/user/delete` 清理；`operation_log` 只追加不删除（R7 92 行完整），R8 HTTP 追加行数登记 N |
| 绑定密码错误/限流 key 残留 | Redis 终态非 0 | 每个测试/取证用例记录 userId，收尾精确 DEL `casp:wx:bind:*`/`code`/`sess`/`auth`/`idx`；Q6 scan=0 |
| TD-15 `isAdmin(request)` 改动影响既有调用 | 行为回归 | 实测主代码仅调用 `isAdmin(User)`，`isAdmin(HttpServletRequest)` 无主代码调用方（仅模板）；改动只影响 token 场景正确性；全量测试回归 + W-T11 |
| 无法访问真实网络导致 jar 启动拉依赖慢 | 构建超时 | 依赖已确认可下载；先在 Build 阶段 `mvn dependency:resolve`/package，再冷启动；不 `mvn clean` 保留证据 |

- **回滚**：本阶段无表结构变更；若需回滚，删除新增 15 主代码 + 1 测试文件，恢复 10 个修改文件（pom/yml/ErrorCode/cache/User* /测试）并重启旧 jar；数据库仅逻辑删除 R8 夹具（物理行保留、不回滚删除），Redis 删除 R8 测试 key；R7 92 条 operation_log 与基线数据始终保留。
- **偏差通道**：实现期任何 D-0～D-10 口径变化记为 **DV-R8-NN**（现象/证据 → 根因 → 文件与行为 → 回归与未重放边界），build §9 与根 plan §2.3/§9 登记；task 原文不涂改，在对应行末追加「【受控偏离 · 以 DV-R8-NN 为准】…」；不再新增未批准依赖/接口/错误码。

---

## 7. 验收命令与证据清单

### 7.1 关键命令（Git Bash）

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
# 开工备份（先于任何写库；记录 B/SHA256）
"/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe" --login-path=casp --single-transaction \
  --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF \
  --default-character-set=utf8mb4 --databases casp_db \
  > target/r8-backup/casp_db-pre-r8-<HH-mm-ss>.sql

# 定向与全量测试（不跑 mvn clean）
./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,LoginTokenManagerTest' > target/r8-retest.log 2>&1
./mvnw.cmd test > target/r8-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/r8-package.log 2>&1
# 冷启动（HTTP 取证时）：
CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true java -jar target/springboot-init-0.0.1-SNAPSHOT.jar > target/r8-app.log 2>&1 &
# 默认关闭开关验证：
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar > target/r8-app-disabled.log 2>&1 &

MYSQL="/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe"
"$MYSQL" --login-path=casp --default-character-set=utf8mb4 casp_db -t -e "SHOW INDEX FROM user;"
"/c/Users/joel/redis/bin/redis-cli.exe" -n 2 --scan --pattern 'casp:*'
curl.exe -s http://127.0.0.1:8101/api/v2/api-docs -o target/r8-http/T-WX00-api-docs-after.json
```

### 7.2 静态检索（全部应为 0 命中或仅允许清单）

```bash
grep -R "session_key\|sessionKey" src/main/java/com/yupi/springbootinit   # 仅 WxSession/WxSessionCache/WxMiniSession/WxMiniManager/注释/脱敏键名
grep -R "@OperationLog" src/main/java/com/yupi/springbootinit/controller/WxMiniAuthController.java  # 期望 0
grep -R "validation\|spring-boot-starter-validation" pom.xml              # 期望 0
grep -R "isDelete\|IdType.ASSIGN_ID\|DigestUtils" src/main/java           # 按既有收敛（无新增）
git diff --name-only -- src/main/resources/sql sql/create_table.sql src/main/java/com/yupi/springbootinit/MainApplication.java \
  src/main/java/com/yupi/springbootinit/aop/LoginTokenInterceptor.java src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java
# 期望空（D-1 授权范围外文件零改动）
```

### 7.3 本轮与后续交付物

- **本轮（Plan）**：仅本文档 [R8-wxmini-10-48-19-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R8-wxmini-10-48-19-plan.md)；不写 task、不改任何代码/配置、不写库、不启动 jar。
- **批准后（Task）**：同前缀 `R8-wxmini-10-48-19-task.md`，锁定 D-0～D-10，任务按 T1–T10 编排（配置/错误码/缓存基础 → Manager/Service/Controller → 用户域复用改造 → 测试 → 打包/HTTP 取证/对账/清理/停 jar → build/勾选/回写）。
- **完成后（Build）**：同前缀 `R8-wxmini-10-48-19-build.md`（§0–§11：含 G9 对照、DV/TD、T-WX00～T-WX10、Q1–Q6、证据索引、R9 交接），task 全部勾选，根 plan 回写 **v2.8**（表头、§2.1、§2.2、§2.3、§2.4、§3、§4 R8、§7、§8、§9 十处）。

### 7.4 审批提示

请确认本 plan 的 **D-0～D-10** 默认口径，重点关注：

1. **D-1**：仅授权 `pom.xml` 新增 miniapp starter 4.4.0、`application.yml` 新增 `wx.miniapp` 环境变量占位与 `casp.wx` 4 个新配置项；其余基础设施文件零改动。
2. **D-3**：实现 40330–40337 全部 8 个错误码；绑定密码错误/限流统一使用 **40337**（覆盖 plan-wxmini §4.8 的 PARAMS_ERROR 表述）。
3. **D-5**：绑定成功时把当前 `wx_` 占位账号的 openid/unionId 迁到目标学生账号并逻辑删除占位账号（业务数据迁移不在 R8）。
4. **D-7**：`casp:wx:sess:idx:{userId}` TTL 取 token-ttl **604800**（修正 plan-wxmini §5.3 的 7200s），并落地 TD-14/TD-15。
5. **D-8**：新增 `casp.wx.stub-enabled` 默认 false 的桩通道用于无真实 appid/secret 的测试与 HTTP 取证；真机联调与生产关闭检查归 R9（新增 **TD-21**）。
6. **D-9/D-10**：`/wx/**` 不埋点；`operation_log` R7 92 行只读不删，HTTP Web 回归若调用带审计注解的 `/user/login`、`/user/logout` 产生的追加行单独登记（不清理）。

确认后我将按同前缀编写 task 并进入 R8 实现与取证；如对以上口径有调整，请指出编号，我会先更新 plan 再继续。
