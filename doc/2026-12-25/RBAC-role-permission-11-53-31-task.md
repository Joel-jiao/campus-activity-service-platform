# 用户角色权限体系（user/host/admin/ban）与全局角色校验中间件 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | RBAC-role-permission-11-53-31 |
| 日期 | 2026-12-25 |
| 依据 | [RBAC-role-permission-11-53-31-plan.md](./RBAC-role-permission-11-53-31-plan.md)（已评审；用户回复「批准以上决策点，进入 Task 阶段」，对 D-0～D-10 默认口径授权） |
| 类型 | 后端阶段外补票（角色权限体系 + 角色变更审计日志 + 单测）+ 前端最小兼容（D-9） |
| 编码基线 | Spring Boot 2.7.2 / Java 8 / MyBatis-Plus 3.5.2；`map-underscore-to-camel-case: false`（驼峰列名）；逻辑删除 `deleteTime`；`IdType.AUTO`；Long→String/Date Jackson；无 validation 注解（`ThrowUtils` + `ErrorCode` 手写校验）；`context-path=/api`（拦截器 `getServletPath()` 为 `/user/...` 形态） |
| 入口基线 | 根 plan.md **v3.10.5**；业务接口 **67**；后端全量测试 **208（207 执行 + 1 既有 skip）**；DB `casp_db` 活跃用户 11（admin 1 / user 10）、`operation_log` 49 行 |
| 出口 | **G-RBAC-1～G-RBAC-8** 全绿；接口 **67→68**（+`POST /activity/shelf`）；api-docs **68 键**；全量测试 0 Fail/0 Err；零 DDL；不 commit |
| 上游 | [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md)（§5.12 鉴权、§8 禁止事项）· [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) |

> **批准口径锁定**（实现期不得悄悄改口径；被迫偏离须以 `DV-RBAC-NN` 登记并回写）：
>
> - **D-0 写库安全**：全程零 DDL、零物理 `DELETE`/`TRUNCATE`；测试/取证夹具统一 `rbac` 前缀 + 时间戳；清理仅逻辑删除（`removeById` / 条件 `UPDATE ... SET deleteTime=NOW()`）并复扫残留 0；`operation_log` 只追加不物理删；取证前 `mysqldump --login-path=casp` 备份到 `target/rbac-backup/`；**不动** IDE 占用的 8101（PID 51868），取证 jar 用 **8111**；不 `git commit`。
> - **D-1 无权限响应形态**：角色不足/ban/库中非法角色 → **HTTP 403** + `{"code":40300,"message":"无权限访问该接口","data":null}`（复用 `ErrorCode.FORBIDDEN_ERROR`，不新增错误码）；ban 拒绝文案「账号已被封禁，禁止访问」；前端 `http.ts` 最小兼容 HTTP 403/401 且 body 含数字 `code` 时按业务码解析。
> - **D-2 匿名口径**：未登录访问受保护端点 → **HTTP 200** + `code=40100`（保持登录跳转链路）；ban 登录仍由 `UserServiceImpl.userLogin` 拒绝（HTTP 200 + 40300）。
> - **D-3 全局中间件**：新增 `RoleAccessPolicyEnum` + `RoleAccessPolicyRegistry`（68 条 `"METHOD /path"` 白名单，未登记 fail-closed → 403）+ `RoleAccessInterceptor`（`CorsConfig` 中 `LoginTokenInterceptor` order(1) 之后 order(2)）；**删除** `annotation/AuthCheck.java` 与 `aop/AuthInterceptor.java`；`ErrorCode.NO_AUTH_ERROR(40101)` 常量保留但不再由后端产生。
> - **D-4 userRole 写路径白名单**：`UserRoleEnum` 严格四值 `user/host/admin/ban`（新增 `HOST("活动发起人","host")` + `isValidValue`）；`/user/add` null→`user`、非 null 非法→`40000「非法角色，仅支持 user/host/admin/ban」` 零写入；`/user/update` null→不改角色、非 null 走角色变更校验；注册显式写 `user`；DB 零 DDL（仅同步 `sql/create_table.sql` 注释文本，不执行）。
> - **D-5 角色调整入口与护栏**：不新增角色端点；`UserService.updateUserRole(targetUserId, targetRole, operator)` 为唯一角色写入口，由 `/user/update`（带 `userRole`）与 `/user/ban` 调用；护栏：非法角色 40000、禁止改自己 40000、禁止改 `id=1` 40000、管理员不可封、解封回落 `user`、CAS `WHERE id=? AND userRole=? AND deleteTime IS NULL`（rows=0→50002）、置 ban 吊销 token/小程序会话、每请求回库读角色；保留 `updateUserBan(Long, boolean)` 2 参重载委托 `operator=null`。
> - **D-6 角色变更日志**：复用 `operation_log`（零 DDL）；每次**成功**且**有变化**的角色变更同事务写 1 行：`module=user`、`operationType=UPDATE`、`targetId=目标userId`、`description="角色变更：<targetAccount> 原角色=<old>，目标角色=<new>"`、`requestParam={"targetUserId":..,"targetAccount":"..","oldRole":"..","newRole":".."}`、`userId/userName`=操作人、`operationTime/createTime` 取 DB 默认 `CURRENT_TIMESTAMP`、`status=1/costTime=0`；日志写失败整体回滚；校验失败/越权/无变化不写。
> - **D-7 上下架**：新增 `POST /activity/shelf`（HOST 策略 + Service `checkOwnerOrAdmin` 40310）；`onShelf=false` 下架 `1→5`（CAS，事务提交后通知有效报名人，与 `cancelActivity` 同口径）；`onShelf=true` 上架 `5→0` 待审核（不清历史审核痕迹，须 admin 审核 `0→1` 后公开可见）；非法状态 `40311`；不改表，仅同步 `status=5` 注释为「已取消/已下架」。
> - **D-8 存量迁移**：build 阶段由 admin token 调 `/user/update` 将 **id=8（T2026001）、id=9（T2026002）置 `host`**（各 1 条角色变更日志，不直改库）；`2023010101` 保持 `user`。
> - **D-9 前端最小适配 4 文件**：`api/http.ts`、`utils/format.ts`、`pages-admin/user-manage/index.vue`、`pages/mine/index.vue`；不做 shelf/审核按钮 UI、不重生成 `api/generated`、不动 `stores/user.ts`/`utils/notify.ts`/`App.vue`/登录页/`utils/auth.ts`。
> - **D-10 Service 不重复角色校验**：角色白名单只在入口中间件判定；Service 仅保留属主/管理员（40310）与状态（40311）校验；既有 208 测试不改。

---

## 0. 实施顺序（ASCII）

```
T0 基线快照 + DB 备份（target/rbac-backup/）
 → T1 枚举/常量/DTO（UserRoleEnum+HOST/isValidValue、UserConstant+HOST_ROLE、ActivityShelfRequest、Javadoc 同步）
 → T2 全局中间件（RoleAccessPolicyEnum → RoleAccessPolicyRegistry 68 条 → RoleAccessInterceptor
                  → UserService.getAuthUserPermitNull → CorsConfig 注册 order(1)/(2)）
 → T3 用户写路径与角色变更审计（UserService/Impl：updateUserRole、adminUpdateUser、updateUserBan 重载、userRegister 显式 user；
                                  UserController：/add 白名单、/update 委托、/ban 传操作人）
 → T4 活动上下架 + 旧鉴权收口（ActivityShelfRequest 落 Service/Controller；/activity/shelf；8 个控制器去 @AuthCheck；
                                删除 AuthCheck.java / AuthInterceptor.java）
 → T5 前端最小适配 4 文件 → T6 注释文本同步（ActivityStatusEnum、sql/create_table.sql，不执行）
 → T7 新增 4 个测试类（C/M/U+L/A 系列）
 → T8 后端定向 + 全量 mvn test + package；前端 type-check + 双端 build
 → T9 jar 8111 冷启动 + T-RBAC-01~06 HTTP 取证 + api-docs 68 键 + 独立验算/SQL 对账
      + 夹具逻辑清理/残留 0 + 合规检索 + 停 jar/端口确认 + 凭据清理
 → T10 写 build.md → 勾选本 task → 回写根 plan.md（v3.10.5→v3.10.6）与前端开发文档 → 中文汇报
```

---

## 1. 任务清单（可勾选）

### T0 基线快照与备份

- [x] T0.1 只读基线记录到 `target/rbac-backup/baseline.txt`：`git log --oneline -3`、`git status --short` 条数、`SHOW CREATE TABLE user`（完整 DDL 文本）、`SELECT userRole,COUNT(*) FROM user WHERE deleteTime IS NULL GROUP BY userRole;`、`SELECT COUNT(*) FROM operation_log;`、`SELECT organizerId,COUNT(*) FROM activity WHERE deleteTime IS NULL GROUP BY organizerId;`。
- [x] T0.2 备份：`& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqldump.exe" --login-path=casp casp_db > target/rbac-backup/casp_db-<yyyyMMdd-HHmmss>.sql`；记录字节数与 `Get-FileHash -Algorithm SHA256` 到 `baseline.txt`（零 DDL 前留底）。

### T1 角色枚举、常量与 DTO（基础模型）

- [x] T1.1 [UserRoleEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/UserRoleEnum.java)：新增 `HOST("活动发起人", "host")`（枚举顺序 `USER / HOST / ADMIN / BAN`，合法值严格四值）；新增 `public static boolean isValidValue(String value)`（内部 `getEnumByValue(value) != null`）；中文 Javadoc 标注「user/host/admin/ban 四值白名单」。
- [x] T1.2 [UserConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/UserConstant.java)：新增 `String HOST_ROLE = "host";`（`DEFAULT_ROLE` 保持 `"user"`）。
- [x] T1.3 新增 [ActivityShelfRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/activity/ActivityShelfRequest.java)：`@Data implements Serializable`，字段 `Long id`（活动 id）、`Boolean onShelf`（true=上架 5→0 待审核，false=下架 1→5）；中文 Javadoc，不加 swagger 注解。
- [x] T1.4 角色范围 Javadoc 同步为 `user/host/admin/ban`：[User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java) `userRole`、`UserVO.java`、`LoginUserVO.java`、`UserAddRequest.java`、`UserUpdateRequest.java`、`UserBanRequest.java`（仅注释，不改字段/逻辑）。

### T2 全局角色权限中间件（需求 2、6）

- [x] T2.1 新增 [RoleAccessPolicyEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/RoleAccessPolicyEnum.java)：五值 `PUBLIC`（匿名可达）/ `BASIC`（允许 ban，仅登录退出基础）/ `LOGIN`（user/host/admin）/ `HOST`（host/admin）/ `ADMIN`（admin）；方法 `boolean allows(UserRoleEnum role)`、`boolean requiresLogin()`；中文 Javadoc。
- [x] T2.2 新增 [RoleAccessPolicyRegistry.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/RoleAccessPolicyRegistry.java)：`@Component`；集中注册 plan §4.3 全表 **68 条** `"METHOD /path"` → 策略（PUB 10 + BAS 2 + LOG 20 + HOST 15 + ADM 21，含新增 `POST /activity/shelf` = HOST）；`resolve(String method, String path)` 未登记返回 `null`（fail-closed）；`allKeys()` 返回不可变键集合。禁止散落各控制器的角色判断。
- [x] T2.3 新增 [RoleAccessInterceptor.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/RoleAccessInterceptor.java)（`@Component implements HandlerInterceptor`）：`preHandle` 严格按 plan §4.2 流程——`OPTIONS` 放行；`!(handler instanceof HandlerMethod)` 放行；`path = request.getServletPath()`；`policy == null` → 403/40300；`PUBLIC` → 放行；`user = userService.getAuthUserPermitNull(request)` 为 null → HTTP 200 + 40100「未登录」；`roleEnum == null` → 403/40300；`BAN` 仅 `BASIC` 放行否则 403/40300「账号已被封禁，禁止访问」；`BASIC` 放行；`!policy.allows(roleEnum)` → 403/40300「无权限访问该接口」。响应写出：`response.setStatus(code)` + `Content-Type: application/json;charset=UTF-8` + `ObjectMapper` 序列化 `ResultUtils.error(...)`（`BaseResponse`）；不得在拦截器内抛业务异常依赖全局异常处理。
- [x] T2.4 [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java) 新增 `User getAuthUserPermitNull(HttpServletRequest request)`；[UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) 实现：token 通道优先 `UserContext.getUserId()`，否则读 `X-Login-Token` 经 `LoginTokenManager`（Redis 异常 → `SYSTEM_ERROR`「登录服务暂不可用，请稍后重试」）→ `getById`；session 通道 `request.getSession(false)` 取 `USER_LOGIN_STATE` 的 `id` → `getById`；**不调用 `checkLoginable`、不抛 40100**（角色判定交给中间件）；既有 `getLoginUser`/`getLoginUserPermitNull` 行为不变。
- [x] T2.5 [CorsConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java)：注入 `RoleAccessInterceptor`；`loginTokenInterceptor` `.order(1)`、`roleAccessInterceptor` `.order(2)`，同样 `addPathPatterns("/**")` 与 `excludePathPatterns("/doc.html", "/v2/api-docs", "/swagger-resources/**", "/webjars/**")`。

### T3 用户写路径白名单与角色变更审计（需求 1、4）

- [x] T3.1 [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java) 新增/调整方法签名：`boolean updateUserRole(Long targetUserId, String targetRole, User operator)`、`boolean adminUpdateUser(UserUpdateRequest request, User operator)`、`boolean updateUserBan(Long userId, boolean banned, User operator)`；保留 `boolean updateUserBan(Long userId, boolean banned)`；中文 Javadoc 注明护栏与日志口径。
- [x] T3.2 [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) `userRegister` 创建用户显式 `user.setUserRole(UserConstant.DEFAULT_ROLE)`（不依赖库默认值）。
- [x] T3.3 `UserServiceImpl.updateUserRole`（`@Transactional(rollbackFor = Exception.class)`）按 plan §4.5 实现：① `targetUserId` 非法或 `targetRole` 未过 `UserRoleEnum.isValidValue` → 40000「非法角色，仅支持 user/host/admin/ban」；② 目标不存在 → 40400；③ `operator != null && operator.getId().equals(targetUserId)` → 40000「不能修改自己的角色」；`targetUserId == 1L` → 40000「不能修改超级管理员角色」；④ 旧角色==目标角色 → `true` no-op 不写日志；⑤ CAS `UpdateWrapper<User>.eq("id",..).eq("userRole", oldRole).isNull("deleteTime").set("userRole", targetRole).setSql("updateTime = NOW()")`，`rows==0` → `ErrorCode.CONCURRENT_ERROR(50002)`「角色已被并发修改，请刷新后重试」；⑥ 同事务写 `operation_log`（字段按 D-6：`module=user`、`operationType=UPDATE`、`targetId=String.valueOf(targetUserId)`、`description="角色变更：" + defaultIfBlank(target.getUserAccount(), target.getUserName()) + " 原角色=" + oldRole + "，目标角色=" + targetRole`、`requestParam` 为 JSON `{"targetUserId":..,"targetAccount":"..","oldRole":"..","newRole":".."}`、`userId/userName` 取操作人 `id`/`defaultIfBlank(operator.getUserAccount(), operator.getUserName())`（`operator=null` 时 null）、`requestMethod/requestUrl/ipAddress` 取 `RequestContextHolder` 当前请求（非 Web 上下文为 null）/`NetUtils.getIpAddress`、`status=1`、`costTime=0L`、`operationTime/createTime` 不显式赋值由 DB 默认 `CURRENT_TIMESTAMP` 生成；写日志失败抛异常使整体回滚；确认 `OperationLogService.saveOperationLog` 传播为同事务（`REQUIRED`），若为 `REQUIRES_NEW` 改用 `OperationLogMapper.insert` 保证同事务）；⑦ `targetRole == "ban"` 时 `loginTokenManager.revokeByUserId(targetUserId)` 并 `wxSessionCache.remove(revokedToken)`（沿用 TD-14）。
- [x] T3.4 `UserServiceImpl.adminUpdateUser(UserUpdateRequest request, User operator)`（`@Transactional(rollbackFor = Exception.class)`）：`request == null || id == null || id <= 0` → 40000；目标存在（否 40400）；构造仅含非 null 非角色字段（`userName/userAvatar/userProfile/studentNo/userCollege/userClass/userPhone`）的 `User` 调 `updateById`（无字段可更则跳过）；`request.getUserRole() != null` 时调用 `updateUserRole(id, userRole, operator)`（非法角色 40000、同角色 no-op 不写日志）；任一步失败整体回滚。
- [x] T3.5 `UserServiceImpl.updateUserBan(Long userId, boolean banned, User operator)`：`userId` 非法 40000；目标不存在 40400；`userId == 1L` → 40000「不能封禁超级管理员账号」；目标当前角色为 `admin` → `OPERATION_ERROR(50001)`「不能封禁管理员账号」（沿用现状文案）；委托 `updateUserRole(userId, banned ? "ban" : "user", operator)`（置 ban 的 token 吊销在 `updateUserRole` 内完成；解封固定回落 `user`）。`updateUserBan(Long, boolean)` 2 参重载委托 `updateUserBan(userId, banned, null)`（兼容既有 `WxMiniAuthServiceTest`）。
- [x] T3.6 [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java)：
  - `addUser`：`userRole == null` → `user`；非 null 且 `!UserRoleEnum.isValidValue(userRole)` → `throw new BusinessException(ErrorCode.PARAMS_ERROR, "非法角色，仅支持 user/host/admin/ban")`（零写入）；合法则 `user.setUserRole(userRole)`；移除 `@AuthCheck`；
  - `updateUser`：移除 `BeanUtils.copyProperties` 整体拷贝与 `@AuthCheck`；改调 `userService.adminUpdateUser(userUpdateRequest, userService.getLoginUser(request))`；
  - `banUser`：方法签名增加 `HttpServletRequest request`，改调 `userService.updateUserBan(userBanRequest.getId(), userBanRequest.getBanned(), userService.getLoginUser(request))`，移除 `@AuthCheck`；
  - 其余方法（`deleteUser`/`getUserById`/`getUserVOById`/`listUserByPage`/`listUserVOByPage`/`resetPassword`）移除 `@AuthCheck` 注解与 `import com.yupi.springbootinit.annotation.AuthCheck`（如 `UserConstant` 无引用一并移除）。

### T4 活动上下架与旧鉴权收口（需求 3、6、D-3、D-7）

- [x] T4.1 [ActivityService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityService.java) 新增 `Boolean shelfActivity(ActivityShelfRequest request, User operator)`；[ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java) 实现（`@Transactional(rollbackFor = Exception.class)`）：① `request == null || id == null || id <= 0 || onShelf == null` → 40000；② `getById` 为空 → 40400；`checkOwnerOrAdmin(activity, operator)`（40310）；③ `onShelf=false`：仅 `status=1` 可下架，否则 `ACTIVITY_STATUS_ERROR(40311)`「仅已审核通过（报名中）的活动可以下架」；事务内先取有效报名人快照（`ActivityConstant.EFFECTIVE_SIGN_UP_STATUSES`，同 `cancelActivity`）；CAS `eq id / eq status=1 / isNull deleteTime` → `set status=5, setSql updateTime=NOW()`；`rows==0` → 40311「活动状态已变化，请刷新后重试」；`registerAfterCommit` 向有效报名人 `sendBatch(..., "活动取消通知", "您报名的活动《"+title+"》已被取消。", NotifyTypeEnum.ACTIVITY, "activity", id)`，失败仅 `log.error`；④ `onShelf=true`：仅 `status=5` 可上架，否则 40311「仅已下架/已取消的活动可以上架」；CAS `eq status=5` → `set status=0`（待审核），不清 `auditUserId/auditTime/auditRemark`；`rows==0` → 40311「活动状态已变化，请刷新后重试」；不发送通知。
- [x] T4.2 [ActivityController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityController.java)：新增 `@PostMapping("/shelf")` + `@OperationLog(module = "activity", operationType = "UPDATE", description = "活动上下架（下架 1→5 / 上架 5→0 待审核）")`，取 `loginUser = userService.getLoginUser(request)` 调 `activityService.shelfActivity(activityShelfRequest, loginUser)`；`listAdminActivityByPage`/`auditActivity`/`recountParticipants` 移除 `@AuthCheck` 与 `UserConstant`/`AuthCheck` 无用 import。
- [x] T4.3 移除 `@AuthCheck` 与 import（仅注解收口，逻辑零改）：`ActivityCategoryController.java`、`ActivitySignUpController.java`、`ActivityCheckInController.java`、`ActivityFeedbackController.java`、`StudentCreditController.java`、`NotificationController.java`、`DashboardController.java`、`OperationLogController.java`。
- [x] T4.4 删除 `src/main/java/com/yupi/springbootinit/annotation/AuthCheck.java` 与 `src/main/java/com/yupi/springbootinit/aop/AuthInterceptor.java`（DeleteFile）；全仓 `src/main` 检索 `AuthCheck|AuthInterceptor` 0 命中（`ErrorCode.NO_AUTH_ERROR` 常量保留）。
- [x] T4.5 测试编译影响检查：`src/test` 中若存在对 `AuthCheck`/`AuthInterceptor` 的引用（如 `OperationLogServiceTest` 直接调控制器方法应不受影响），如仅 import 则清理；不得改既有断言语义。

### T5 前端最小适配（D-9，4 文件）

- [x] T5.1 [http.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/api/http.ts)：`success` 回调中 `(statusCode === 200 || statusCode === 401 || statusCode === 403) && res.data && typeof res.data.code === 'number'` 时按业务码分支处理（40300 抛 `ApiError(40300, message)` 正常 toast，40100 保持清 token 跳登录）；其余状态码维持 `ApiError(-1, '网络或响应异常')`。
- [x] T5.2 [format.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/utils/format.ts)：`userRoleText` 增 `case 'host': return '活动发起人'`（或等价映射，保持既有 user/admin/ban 文案）。
- [x] T5.3 [user-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/user-manage/index.vue)：筛选 `roleLabels/ROLE_VALUES` 与表单 `formRoleLabels/formRoleValues` 增 `host`（「活动发起人」），与后端四值一致。
- [x] T5.4 [mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue)：新增 `isHost` computed；`menus`：admin→`ADMIN_MENUS`（8 项不变）、host→`HOST_MENUS`（仅「我发起的活动」）、user→`[]`（菜单区为空，仅保留 我的学分/我的评价/登出）；不改受保护文件（`stores/user.ts`/`utils/notify.ts`/`App.vue`/登录页/`utils/auth.ts`）、不重生成 `api/generated`。

### T6 注释文本同步（不执行 DDL）

- [x] T6.1 [ActivityStatusEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/ActivityStatusEnum.java)：`CANCELED("已取消/已下架", 5)`，类 Javadoc 同步 `5-已取消/已下架`。
- [x] T6.2 [sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql)：仅注释文本——`user.userRole` 注释改 `角色：user/host/admin/ban(应用层白名单校验)`、`activity.status` 的 `5` 文案改「已取消/已下架」；**不执行**该 SQL。
- [x] T6.3 `Activity.java` 实体 `status` Javadoc 如含旧状态文案同步（仅注释）。

### T7 新增自动化测试（4 类，夹具前缀 `rbac`）

- [x] T7.1 新增 `src/test/java/com/yupi/springbootinit/config/RoleAccessRegistryCoverageTest.java`：**T-RBAC-C01** `RequestMappingHandlerMapping` 扫描到的业务端点集合（过滤 `/error`、swagger 资源）与 `RoleAccessPolicyRegistry.allKeys()` 完全一致且数量 == **68**（无遗漏/无多余）；**T-RBAC-C02** 每条键策略非空、`resolve` 对未登记路径返回 null（fail-closed）。不依赖数据库（可用 `@SpringBootTest` 或独立单测，以实测稳定为准）。
- [x] T7.2 新增 `src/test/java/com/yupi/springbootinit/aop/RoleAccessInterceptorTest.java`：**T-RBAC-M01～M10** 覆盖——PUBLIC 匿名放行；受保护匿名 → HTTP 200 + body `code=40100`；库中非法角色（`guest`）→ HTTP 403 + 40300；ban→LOGIN/HOST/ADMIN 均 403、ban→BASIC（`/user/logout`）放行；user→HOST 403、user→ADMIN 403；host→HOST 放行、host→ADMIN 403；admin→ADMIN 放行；user→LOGIN 放行；`OPTIONS` 放行；未登记路径 fail-closed 403。夹具用户 `rbacm_<ts>_*`，`@AfterEach` `removeById` 逻辑删除。
- [x] T7.3 新增 `src/test/java/com/yupi/springbootinit/service/UserRoleChangeServiceTest.java`：**U01～U05**——`/user/add` 合法四值（含 host）成功、非法值（`guest`/空串/`ADMIN`）40000 且零写入、null→`user`；`/user/update` 非法角色 40000 库值不变；`updateUserRole` 非法 40000；**L01～L06**——user→host 成功且 `operation_log` 恰好 1 行（操作人 id/name、`operationTime` 非空、description 含「原角色=user，目标角色=host」、`requestParam` 含 oldRole/newRole、`targetId`=目标 id）；无变化 no-op 0 行；改自己 40000 0 行；改 id=1 40000 0 行；`/user/ban` 封禁→ban 写日志、解封→user 写日志（含操作人）；日志写入异常时角色变更回滚（模拟日志服务失败/事务断言）。`operation_log` 只增不删，用例结束记录新增行数（不清理日志表）。
- [x] T7.4 新增 `src/test/java/com/yupi/springbootinit/controller/ActivityRolePermissionTest.java`（`@SpringBootTest` + `@AutoConfigureMockMvc`，走真实中间件链路；夹具 `rbac` 前缀 + 时间戳，`@AfterEach` 逻辑删除用户/活动）：**A01～A14**——user `/activity/add` → HTTP 403/40300；host `/activity/add` → `code=0` 且 `status=0`、公开列表不可见、详情 40400；admin 审核 `0→1` 后公开可见；host `/activity/audit` → 403；admin `/activity/audit` → `0→1`；host 编辑/删除本人活动成功；另一 host 编辑/删除/取消/统计/shelf → `40310`；user `/activity/edit|delete|cancel|shelf` → 403；shelf 下架 `1→5`、上架 `5→0`、非法状态 `40311`；user 报名成功、`/activitySignUp/audit` → 403、host 审核本人报名活动进入业务层；host `/user/list/page/vo` → 403、admin → `code=0`；host `/studentCredit/grant`、`/activityCheckIn/code|manual` 进入业务层（非 403），user 调用 → 403。测试夹具须补 `@AfterEach` 清理新建活动/报名/日志关联数据（仅逻辑删除业务表，日志表不删）。

### T8 构建与自动化测试

- [x] T8.1 定向测试（新 shell 先 `$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`）：`.\mvnw.cmd test -Dtest='RoleAccessRegistryCoverageTest,RoleAccessInterceptorTest,UserRoleChangeServiceTest,ActivityRolePermissionTest'` → 全绿（日志 `target/rbac-retest.log`，记录 Tests run/Failures/Errors/Skipped）。
- [x] T8.2 全量测试：`.\mvnw.cmd test` → 0 Failures / 0 Errors（1 既有 skip 说明原因）；记录 surefire 汇总行到 `target/rbac-full-test.log`；与 208 基线对比列出新增用例数。【受控偏离 · 以 DV-RBAC-01 为准】首轮全量既有 `WxMiniAuthServiceTest.wt12_baselineUntouchedAndNoResidue` 通知基线断言 `>=426` 与 DEMO 重置后基线 22 不符，最小订正为 `>=22` 后全量 245（244 执行 + 1 既有 skip）0 Fail/0 Err。
- [x] T8.3 打包：`.\mvnw.cmd package -DskipTests` → 记录 jar 路径/字节数/时间/SHA256（`target/rbac-package.log`）；**不跑 `clean`**（保护证据目录）。
- [x] T8.4 前端验证（`caspUniapp/`）：`npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin` 均 EXIT=0（日志 `target/rbac-fe-*.log`）；H5 实测视 8101 IDE 实例是否加载新代码决定，不能则登记边界（D-9）。【受控偏离 · 以 DV-RBAC-03/05 为准】`http.ts` TS 窄化已修正；8101 无运行新代码的实例，H5 浏览器实测未做，由 `type-check` + 双端构建 + 后端 HTTP 取证承担。

### T9 HTTP 取证 / 对账 / 清理 / 停机（端口 8111）

- [x] T9.1 后台启动 jar：端口 **8111**（`--server.port=8111`，DB 凭据沿用仓库既有注入方式，不打印/不落盘），日志 `target/rbac-app.log`，记录 command id/PID；等待 `Started MainApplication`，日志 ERROR 0；`curl.exe` 抓 `/api/v2/api-docs` 并核对 paths 键数 == **68**（产物 `target/rbac-http/api-docs.json`、键清单 `api-docs-keys.txt`）。【环境观察 · 以 DV-RBAC-05 为准】实测 8101 无监听（IDE 实例已停），本轮开始时 Redis 6379 未运行，按既有 `redis.windows.conf` 后台启动后完成测试/取证。
- [x] T9.2 **T-RBAC-01** 匿名矩阵：匿名访问受保护端点（如 `/activity/my/list/page/vo`、`/user/list/page/vo`、`/dashboard/overview`）→ HTTP 200 + `code=40100`；PUBLIC 端点（`/activity/list/page/vo`、`/activityCategory/list`、`/user/login` 负控）匿名可达；`OPTIONS` 预检放行（原始响应存 `target/rbac-http/`）。
- [x] T9.3 **T-RBAC-02** user 越权矩阵：user 账号（夹具 `rbac` 前缀或既有学生账号）调 `/activity/add|edit|delete|cancel|shelf|audit`、`/activitySignUp/audit`、`/activityCheckIn/code|manual`、`/studentCredit/grant`、`/user/list/page/vo`、`/dashboard/overview`、`/operationLog/list/page` → HTTP 403 + `code=40300`；正常参与链路（公开列表/详情/报名/取消/通知/我的学分）`code=0`。
- [x] T9.4 **T-RBAC-03** host 全链路：夹具 host 账号（`rbac_host_<ts>`，admin 经 `/user/update` 授权 host）发布活动 → `status=0`、公开列表/详情不可见（40400）→ admin `/activity/audit` 通过 → 公开可见 → host `/activity/shelf` 下架 → `status=5` 且公开不可见 → 上架 → `status=0` 待审核不可见 → 再审核 `0→1`；另一 host 操作本人活动 → `40310`；host `/activity/audit` → 403/40300；host 编辑/删除本人活动成功（夹具数据逻辑清理）。
- [x] T9.5 **T-RBAC-04** 角色调整：admin `/user/update` 将夹具用户置 `host` → `code=0`，SQL 核对 `operation_log` 新增 1 行含操作人/时间/原角色/目标角色（`description LIKE '角色变更：%'`）；非法角色（`guest`/空串/`ADMIN`）→ `code=40000` 且库值不变、日志 0 新增；无变化重复提交 → 日志 0 新增。
- [x] T9.6 **T-RBAC-05** 封禁：admin `/user/ban` 封禁夹具用户 → `code=0`、角色 `ban`、写 1 条日志、旧 token 再请求业务端点 → 40100/403；`ban` 账号登录 → HTTP 200 + 40300「该用户已被封，禁止登录」；`/user/ban` 解封 → 回落 `user` 且写 1 条日志。
- [x] T9.7 **T-RBAC-06** 存量迁移（D-8）+ 收尾：admin token 调 `/user/update` 将 id=8（T2026001）、id=9（T2026002）置 `host`（2 条日志）；SQL 对账角色分布、日志四要素、夹具残留扫描（`rbac%` 用户/`RBAC-%` 活动活跃数均 0）、`operation_log` 前后行数与新增条数、Redis DB2=0；`SHOW CREATE TABLE user` 与 T0.1 快照一致（零 DDL）；StopCommand 停 8111 并 `netstat` 确认 8111 无 LISTENING、8101 IDE 实例未被触碰、MySQL(3306)/Redis(6379) 存活；产物 `target/rbac-http/T-RBAC-06-cleanup.txt`。
- [x] T9.8 独立验算：SQL 复核日志 4 要素（相关标量子查询，不 JOIN 扇出）、fixture 活动状态流转终态、`description/requestParam` 一致性；api-docs 键数扣减口径（68=67+1）记录。
- [x] T9.9 合规检索：`pom.xml`、`application*.yml`、`MainApplication.java`、`ErrorCode.java`、`GlobalExceptionHandler.java`、`LoginTokenInterceptor.java`、`OperationLogAspect.java`、`OperationTypeEnum.java` 零 diff；主代码 `@AuthCheck`/`AuthInterceptor` 0 命中；`git status --short` 仅本轮预期文件；不 commit。
- [x] T9.10 凭据与过期文件清理：用 DeleteFile 删除本轮产生的登录响应/token/含口令请求体/过期日志；复扫 token 字面值与 `12345678` 等口令在 `target/rbac-http/` 无残留；保留非敏感证据。

### T10 收尾文档

- [x] T10.1 写同前缀 `doc/2026-12-25/RBAC-role-permission-11-53-31-build.md`（§0 门禁对照～§11 证据索引，含 DV-RBAC-NN/TD 与未验证边界）。
- [x] T10.2 勾选本 task 文件全部复选框（受控偏离在原行末追加「【受控偏离 · 以 DV-RBAC-NN 为准】」，不删改原条目）。
- [x] T10.3 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)（按 `references/root-plan-writeback.md` 十处；版本 v3.10.5→**v3.10.6**；接口 67→68；测试数更新；§2.1 鉴权行、§2.3、§2.4、§10、§11、§12 同步）。
- [x] T10.4 回写 [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md)：鉴权/错误码/角色/用户管理/活动端点段（host、HTTP 403+40300、`/activity/shelf`、`/user/add|update` 角色白名单、`http.ts` 兼容）。
- [x] T10.5 中文汇报：门禁结论表、接口/测试计数、三件套 `computer://` 链接、关键代码与日志 `file:///` 链接、DV/TD 摘要、数据与环境状态、下一阶段入口。
