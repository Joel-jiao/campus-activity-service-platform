# 用户角色权限体系（user/host/admin/ban）与全局角色校验中间件（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | RBAC-role-permission-11-53-31 |
| 日期 | 2026-12-25 |
| 类型 | 后端阶段外补票（角色权限体系 + 角色变更审计日志 + 单测）+ 前端最小兼容（见 D-9） |
| 入口基线 | 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) **v3.10.5**；业务接口 **67**；后端全量测试 **208（207 执行 + 1 既有 skip）**（v3.10.0 CORE 记录，本轮前未再改后端）；DB `casp_db` 用户 11 行（`admin` 1 / `user` 10）；分支 `feature/p0-baseline`（工作区 131 项未提交，本轮不触碰提交） |
| 出口门禁 | **G-RBAC-1～G-RBAC-8**（§2） |
| 本轮交付 | **仅本 plan**（不写 task、不改代码）；用户批准 D-0～D-10 后进入 Task |
| 上游文档 | [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md)（§5.12 鉴权、§8 禁止事项）· [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md)（鉴权/错误码/用户管理）· [CORE build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-24/CORE-align-12-03-40-build.md)（后端最新基线） |

---

## 0. 决策点表（D-0～D-10）

> 用户批准本 plan 视为对「默认方案」全部授权；Task/Build 阶段不得静默改口径，如需变更以 `DV-RBAC-NN` 登记并回写。

| 编号 | 决策点 | 现状事实 / 冲突（证据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | **写库安全与测试数据隔离（固定）** | 历史红线：零 DDL、零物理删除/TRUNCATE、测试夹具前缀 + 时间戳、清理仅逻辑删除、不执行 `sql/create_table.sql`、不 `git commit` | 全程零 DDL、零物理 `DELETE`/`TRUNCATE`；测试/取证夹具统一 `rbac` 前缀，清理走逻辑删除并复扫残留 0；取证前用 `mysqldump --login-path=casp` 备份到 `target/rbac-backup/`；**不动** IDE 占用的 8101（实测为 IDE 启动的 `MainApplication`，PID 51868），取证 jar 改用 **8111**；不 commit |
| D-1 | **无权限响应的传输形态** | 需求原文「无对应权限的请求直接拦截并返回 **403 Forbidden**」；现状 [GlobalExceptionHandler.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java#L21-L26) 所有 `BusinessException` 一律 **HTTP 200** + `BaseResponse{code,message}`；前端 [http.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/api/http.ts#L37-L51) 对 `statusCode !== 200` 直接抛 `ApiError(-1, 网络或响应异常)` | 角色不足/封禁/非法角色：**HTTP 403** + JSON `{"code":40300,"message":"无权限访问该接口","data":null}`（`ErrorCode.FORBIDDEN_ERROR`，已有码，不新增错误码）；前端 `http.ts` 最小兼容：HTTP 403/401 且响应体含数字 `code` 时仍按业务码解析（40300 抛 `ApiError(40300, message)` 正常 toast）。备选：HTTP 200 + `code=40300`（不改前端，但字面上不满足 403 Forbidden）；或沿用 `40101`（与「403 Forbidden」字面不符） |
| D-2 | **未登录（匿名）口径** | 现状匿名访问受保护端点由 `getLoginUser` 抛 `NOT_LOGIN_ERROR(40100)`（HTTP 200），前端 [http.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/api/http.ts#L47-L49) 见 40100 清 token 并跳登录页 | **保持 HTTP 200 + `code=40100`**（不改登录跳转链路）；仅「已登录但角色不匹配 / ban / 库中角色非法」走 HTTP 403 + 40300；ban 用户登录仍由 [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L162-L165) 拒绝（40300「该用户已被封，禁止登录」，HTTP 200） |
| D-3 | **全局中间件选型与 `@AuthCheck` 收口** | 现状两段鉴权：`LoginTokenInterceptor`（解析 token 写 `UserContext`，不查库）+ `@AuthCheck` AOP（[AuthInterceptor.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/AuthInterceptor.java#L41-L70)，仅「admin/非 admin」一档）；全仓 `@AuthCheck` 共 **22 处**（21 个 admin 端点 + `/user/get/vo` 空角色 1 处）；需求要求「统一封装为全局中间件、白名单校验、避免各接口重复」 | 新增 Spring MVC **`HandlerInterceptor`（`RoleAccessInterceptor`）**，注册在 [CorsConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java#L51-L57) 中 `LoginTokenInterceptor` 之后；新增集中式**端点白名单注册表** `RoleAccessPolicyRegistry`（`"METHOD /path" → PUBLIC/BASIC/LOGIN/HOST/ADMIN`，共 68 条，含新增 `/activity/shelf`），未登记路径 **fail-closed → 403**；**删除** `annotation/AuthCheck.java` 与 `aop/AuthInterceptor.java`（21 个 admin 端点全部迁入白名单）。备选：保留 `@AuthCheck` 与新中间件双轨（两套实现，不推荐） |
| D-4 | **`userRole` 写路径白名单校验口径** | [UserRoleEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/UserRoleEnum.java#L17-L19) 仅 `user/admin/ban`（无 `host`）；`/user/add`（[UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L135-L149)）与 `/user/update`（[L176-L189](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L176-L189)）直接 `BeanUtils.copyProperties` 拷贝 `userRole`，无任何白名单；DB 实测 `userRole varchar(16) NOT NULL DEFAULT 'user' COMMENT '角色：user/host/admin/ban(应用层白名单校验)'`（库注释已含 host），而仓库 [sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L72) 仍写 `user/admin/ban` | 枚举新增 `HOST("活动发起人","host")`，合法值严格四值；写入点统一校验：`/user/add` 中 `userRole=null` → 默认 `user`，非 null 非法（空串、`"ADMIN"`、`"guest"` 等）→ `40000`；`/user/update` 中 `userRole=null` → 不修改，非 null 走角色变更校验；`userRegister`/微信注册显式写 `user`；DB **零 DDL**（`varchar(16)` 可容纳 `host`），仅同步 `sql/create_table.sql` 注释文本（不执行） |
| D-5 | **角色调整入口与护栏** | 现状无专用角色接口：`/user/update` 可改 `userRole`（无日志）；`/user/ban`（[UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L302-L311) → [updateUserBan](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L466-L492)）直接置 `ban`/`user`（无日志）；`updateUserBan(Long,boolean)` 2 参签名被 [WxMiniAuthServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java#L526) 调用 | **不新增角色端点**（接口基数只 +1 来自 `/activity/shelf`）；Service 统一方法 `updateUserRole(targetUserId, targetRole, operator)`，由 `/user/update`（带 `userRole`）与 `/user/ban` 调用；护栏：① 非法角色 40000；② 操作人不能改自己的角色（40000）；③ 不能修改 `id=1` 超级管理员角色（40000，保证系统始终有 admin）；④ 管理员不可被封禁（沿用现状）；⑤ 解封固定回落 `user`（沿用现状）；⑥ 条件更新 `UPDATE user SET userRole=? WHERE id=? AND userRole=? AND deleteTime IS NULL`，`rows=0 → 50002` 并发冲突；⑦ 目标为 `ban` 时吊销 token/小程序会话（沿用 TD-14）；⑧ 每请求回库读角色，调整即时生效；保留 `updateUserBan(Long,boolean)` 重载委托 `operator=null`（兼容既有测试） |
| D-6 | **角色变更日志载体与字段口径** | 需求要记录「操作人、操作时间、原角色、目标角色」；现状 `operation_log` 表（[sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L303-L325)，**只追加、无 deleteTime**）已有 `userId/userName/operationTime/description/requestParam/targetId/module/operationType`；`OperationTypeEnum` 七值被查询接口严格校验 | 复用 `operation_log`（**零 DDL**）；每次**成功**角色变更写 1 行：`module=user`、`operationType=UPDATE`、`targetId=目标 userId`、`description="角色变更：原角色=user，目标角色=host"`、`requestParam={"targetUserId":8,"targetAccount":"T2026001","oldRole":"user","newRole":"host"}`、`userId/userName=操作人`、`operationTime` 取 DB `CURRENT_TIMESTAMP`；与角色 CAS **同一事务**，日志写失败整体回滚（保证「有变更必有日志」）；校验失败/越权尝试不写；无变化（旧=新）no-op 不写。备选：新增 `operationType=ROLE_CHANGE`（需扩枚举、查询校验与前端筛选项，本轮不做） |
| D-7 | **「上下架」实现口径** | 现状无上架/下架字段与端点：`activity.status` 仅 0~5（[ActivityStatusEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/ActivityStatusEnum.java#L17-L24)），已有 `/activity/cancel`（1→5）、`/activity/delete`；全仓检索 `上架/下架/shelf/online` 0 命中 | **新增 `POST /activity/shelf`**（HOST 策略 + Service `checkOwnerOrAdmin`）：`onShelf=false` 下架 `1→5`（CAS，事务后通知有效报名人，文案与取消一致口径）；`onShelf=true` 上架 `5→0` 重新进入待审核（仅 admin 审核 `0→1` 后才公开可见，满足「审核通过后才可正式上线展示」）；非法状态 `40311`；接口 **67→68**、api-docs **68 键**；不改表，仅同步 `status=5` 注释文本为「已取消/已下架」。备选：不新增端点（`cancel` 即下架、无自助上架，不满足需求「上下架操作」） |
| D-8 | **存量发起人数据** | 只读 SQL：用户 11 行（admin 1 / user 10）；活动 `organizerId` 分布：id=1(admin) 1 条、id=2(张明 `2023010101`, user) 1 条、id=8(`T2026001`, user) 9 条、id=9(`T2026002`, user) 4 条 | build 阶段由管理员 token 调用 `/user/update` 将 **id=8、id=9 置为 `host`**（走接口、产生 2 条角色变更日志，不直改库）；`2023010101` 保持 `user`（学生演示账号）；其余账号不迁移；如不迁移则演示发起人无法管理自己活动（可随时再由管理员授权） |
| D-9 | **前端是否同步最小适配** | 需求 6 条均落在后端，但：① HTTP 403 会命中 [http.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/api/http.ts#L39-L41) 的网络错误分支（丢失业务提示）；② [user-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/user-manage/index.vue#L157-L158) 角色列表仅 `user/admin/ban`（UI 无法指派 host）；③ [mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue#L45-L60) 菜单仅二分 admin/其他；④ [format.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/utils/format.ts#L79-L90) `userRoleText` 无 `host` | **前端最小适配 4 文件**：`src/api/http.ts`（403/401 解析 JSON body）、`src/utils/format.ts`（`host → 活动发起人`）、`pages-admin/user-manage/index.vue`（筛选与表单角色选项补 `host`）、`pages/mine/index.vue`（admin→8 项；host→「我发起的活动」；user→无管理菜单，仅保留 我的学分/我的评价/登出）；`utils/auth.ts` 不改（40300 走 default toast）；**不做** shelf/审核按钮 UI、**不重生成** `api/generated`、**不动**受保护文件（`stores/user.ts`/`utils/notify.ts`/`App.vue`/登录页）。验证：`type-check` + 双端 build + H5 冒烟。备选：仅后端（前端 403 显示网络异常、UI 无法指派 host）。另：H5 实测依赖 8101 运行新代码，若 IDE 实例未重启则以构建+静态+后端 HTTP 取证承担，build 登记边界 |
| D-10 | **Service 层是否重复角色校验** | 需求 6 要求「避免各业务接口重复实现校验逻辑」；既有 2 处测试以 `user` 角色直调 `activityService.addActivity`（[ActivityCoreFieldsServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCoreFieldsServiceTest.java#L294-L318)、[ActivitySignUpServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivitySignUpServiceTest.java#L396-L413)） | **角色白名单只在入口中间件判定**；Service 仅保留资源级/属主校验（`40310`）与状态校验（`40311`），不重复角色判断 → 既有 208 测试不需改造；新增权限用例通过 MockMvc 走真实中间件链路。备选：Service 再加角色兜底（重复实现且需改上述 2 个既有测试夹具为 host，不推荐） |

---

## 1. 目标

1. `user` 表 `userRole` 在应用层严格限定为 `user / host / admin / ban` 四值，所有写入路径白名单校验（需求 1）。
2. 全局角色权限中间件统一拦截全部业务请求；角色不足/封禁/非法角色一律 **HTTP 403 Forbidden**（需求 2、6）。
3. 四角色权限边界落地：user 仅活动参与；host 发布并仅管理自己的活动（编辑/删除/上下架，不可审核、不可管理他人）；admin 全权限并承担活动审核；ban 拦截全部业务仅允许登录/退出基础（需求 3）。
4. 所有成功角色调整写 `operation_log`，记录**操作人、操作时间、原角色、目标角色**（需求 4）。
5. 新增单元测试覆盖各角色权限边界与越权拒绝（需求 5），既有 208 测试全绿。

---

## 2. 可测门禁（G-RBAC）

| 门禁 | 判据（可测） | 证据形式 |
| --- | --- | --- |
| **G-RBAC-1** 角色枚举与写路径白名单 | `UserRoleEnum` 仅四值且含 `HOST`；`/user/add`、`/user/update`、`/user/ban` 对非法角色（`guest`/空串/`ADMIN`/非法值）返回 `40000` 且库值不变、无日志新增；`add` 空角色默认 `user` | `UserRoleChangeServiceTest` T-RBAC-U01～U05；SQL 复核 |
| **G-RBAC-2** 端点白名单全覆盖 | 注册表键集合 == `RequestMappingHandlerMapping` 扫描到的业务端点集合，恰好 **68**（67 既有 + `/activity/shelf`），无遗漏无多余；api-docs **68 键** | `RoleAccessRegistryCoverageTest` T-RBAC-C01/C02；`curl /v2/api-docs` 键数 |
| **G-RBAC-3** 全局中间件拦截矩阵 | 匿名受保护端点 → HTTP 200 + `code=40100`；user/host 越级或非法角色或 ban 访问业务端点 → **HTTP 403 + `code=40300`**；ban 仅放行 `/user/logout`（及登录端点被服务层拒）；PUBLIC 匿名可达；`OPTIONS` 放行；未登记路径 fail-closed 403 | `RoleAccessInterceptorTest` T-RBAC-M01～M10；`target/rbac-http/` 原始响应 |
| **G-RBAC-4** 四角色权限边界 | ① **user**：`/activity/add|edit|delete|cancel|shelf`、`/activity/audit`、`/activitySignUp/audit`、`/activityCheckIn/code|manual`、`/studentCredit/grant`、21 个 ADMIN 端点、`/activity/my/list/page/vo` → 403；报名/取消/签到/评价/通知/我的学分 → `code=0`；② **host**：`/activity/add` 成功且 `status=0`、审核前公开列表/详情不可见；仅本人活动可编辑/删除/上下架/统计/报名审核/签到管理/学分发放，他人 host → `40310`；`/activity/audit`、全部 ADMIN 端点 → 403；admin 审核 `0→1` 后公开可见；③ **admin**：全端点可达（冒烟子集）、可管理所有用户/活动、可审核；④ **ban**：业务端点全 403，登录被拒（40300），logout 放行 | `ActivityRolePermissionTest` T-RBAC-A01～A14；`RoleAccessInterceptorTest` T-RBAC-M05/M06/M07；HTTP T-RBAC-02/03/05 |
| **G-RBAC-5** 角色变更日志 | 每次成功变更（user↔host↔admin↔ban；含 `/user/update` 与 `/user/ban`）新增 1 行 `operation_log`：`userId/userName`=操作人、`operationTime` 非空、`description` 含「原角色=…，目标角色=…」、`targetId`=目标用户、`requestParam` 含 `oldRole/newRole`；非法/越权/无变化 0 行；日志写失败角色变更回滚 | `UserRoleChangeServiceTest` T-RBAC-L01～L06；HTTP T-RBAC-04；SQL 对账 |
| **G-RBAC-6** 回归与构建 | 全量 `mvn test` 0 Fail / 0 Err（1 既有 skip），原 208 + 新增全部通过；`mvn package` 成功；jar 冷启动 8111 `Started`、ERROR 0 | surefire 汇总行、`target/rbac-app.log` |
| **G-RBAC-7** 数据与环境 | 零 DDL（`SHOW CREATE TABLE user` 前后一致）；T2026001/T2026002 经接口置 host（2 条日志）；测试夹具 `rbac` 残留 0（逻辑删除）；`operation_log` 只增记录新增条数（角色变更日志保留，不物理删）；Redis DB2=0；8111 已停；MySQL/Redis 存活 | `T-RBAC-06-cleanup.txt`、SQL 对账输出 |
| **G-RBAC-8** 文档与回写 | `sql/create_table.sql` 注释同步（未执行）；根 `plan.md` 回写（表头 v3.10.5→**v3.10.6**、后端基线 68 端点/测试数、§2.1 鉴权行、§2.3、§2.4、§10、§11、§12）；`前端开发文档` 鉴权/错误码/角色段同步（D-9）；build 三件套落盘 | build 文档 §10/§11 索引；回写 grep 校验 |

---

## 3. 现状核对结论（实测，2026-12-25 11:5x）

| 项 | 事实与证据 |
| --- | --- |
| 角色枚举/常量 | [UserRoleEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/UserRoleEnum.java#L17-L19)：`USER("user") / ADMIN("admin") / BAN("ban")`；[UserConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/UserConstant.java#L21-L31)：`DEFAULT_ROLE="user" / ADMIN_ROLE / BAN_ROLE`；[User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java#L54-L57) `userRole` 无校验 |
| DB 实测 | `mysql --login-path=casp casp_db`：`user.userRole varchar(16) NOT NULL DEFAULT 'user' COMMENT '角色：user/host/admin/ban(应用层白名单校验)'`（**库注释已含 host**）；活跃用户 11：`admin`=1（id=1）、`user`=10；`activity` 活跃 15 条（status 0:1 / 1:4 / 2:1 / 3:6 / 4:2 / 5:1）；`operation_log` 49 行 |
| 鉴权链路 | `LoginTokenInterceptor`（[L35-L47](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/LoginTokenInterceptor.java#L35-L47)）解析 token 写 `UserContext`，不查库不阻断；[CorsConfig.addInterceptors](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java#L51-L57) 注册并排除文档路径；[AuthInterceptor](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/AuthInterceptor.java#L41-L70) `@AuthCheck` AOP 仅 admin 一档；`@AuthCheck` 22 处（21 admin 端点 + `/user/get/vo` 空角色）；`getLoginUser` 双通道（token 优先 session 兜底）+ `checkLoginable` ban→40300（[UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L236-L320)） |
| 响应/前端耦合 | [GlobalExceptionHandler.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java#L21-L47)：`BusinessException` → HTTP 200 + body；[BaseResponse.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/BaseResponse.java#L15-L36)；[ErrorCode.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/ErrorCode.java#L12-L22)：`40100/40101/40300/40310`；前端 [http.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/api/http.ts#L37-L51) 非 200 即 `-1` |
| 资源级鉴权现状 | 属主/管理员判定散落 Service：`ActivityServiceImpl.checkOwnerOrAdmin`（[L1075-L1079](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L1075-L1079)）、`ActivitySignUpServiceImpl` L309-311/L528-530、`ActivityCheckInServiceImpl` L455-457、`StudentCreditServiceImpl` L181-184、`ActivityFeedbackServiceImpl` L317-320、`NotificationServiceImpl` L168/L205 → 统一 `40310`（保留不动） |
| 活动发布/审核 | `/activity/add` 仅取登录人无角色限制（[ActivityController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityController.java#L59-L65)）；`addActivity` 管理员→`status=1`、其他→`status=0`（[ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L225-L229)）；`/activity/audit` `@AuthCheck(ADMIN)`（L163-170）；**无上下架字段/端点** |
| 用户写路径/日志 | `/user/add` L135-149、`/user/update` L176-189 直接 `BeanUtils.copyProperties(userRole)` 无校验；`/user/ban` L302-311 → `updateUserBan` L466-492 无日志；`operation_log` 只追加无 deleteTime；`OperationTypeEnum` 七值；`OperationLogQueryRequest` 严格校验 operationType |
| 接口基数核对 | 12 个 Controller：`/user` 14、`/activity` 11、`/activityCategory` 5、`/activitySignUp` 6、`/activityCheckIn` 5、`/activityFeedback` 4、`/studentCredit` 7、`/notification` 6、`/dashboard` 2、`/operationLog` 1、`/file` 1、`/wx/mini` 5 = **67** |
| 既有测试影响面 | 2 处直调 `addActivity(user 角色)`（见 D-10）；[WxMiniAuthServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java#L526) 调用 `updateUserBan(userId,true)` 2 参（保留重载）；`OperationLogServiceTest` 直调 `UserController` 方法（不经中间件，不受影响） |
| 环境实测 | JDK Corretto 1.8.0_514；MySQL 8.0.46（3306）存活、Redis（6379）存活；**8101 被 IDE 启动的 `MainApplication`（PID 51868）占用**（非本轮启动，不处置）；当前 shell 未注入 `CASP_DB_PASSWORD`（DB 访问可走 `--login-path=casp`；build 启动 jar 时沿用仓库既有注入方式，凭据不落盘/不打印） |

---

## 4. 方案设计

### 4.1 角色模型与白名单（需求 1）

- `model/enums/UserRoleEnum`：新增 `HOST("活动发起人", "host")`；新增 `public static boolean isValidValue(String value)`（内部复用 `getEnumByValue(value) != null`）。
- `constant/UserConstant`：新增 `String HOST_ROLE = "host"`；`DEFAULT_ROLE` 保持 `"user"`。
- 写入点统一校验：
  - `UserController.addUser`：`userRole == null` → `user`；非 null 非法 → `40000「非法角色，仅支持 user/host/admin/ban」`，零写入；
  - `UserController.updateUser` → 委托 `UserService.adminUpdateUser(request, loginUser)`：非 null `userRole` 走 `updateUserRole`（白名单 + 护栏 + 日志）；
  - `UserController.banUser` → `updateUserBan(id, banned, loginUser)` 内部走 `updateUserRole`；
  - `userRegister`、`WxMiniAuthServiceImpl` 创建用户显式写 `user`（[WxMiniAuthServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java#L347) 已是）；
  - Javadoc/注释同步：`User`、`UserVO`、`LoginUserVO`、`UserAddRequest`、`UserUpdateRequest`、`UserBanRequest`、`UserConstant` 的角色范围改为 `user/host/admin/ban`。

### 4.2 全局角色权限中间件（需求 2、6）

**新增类**

| 文件 | 职责 |
| --- | --- |
| `model/enums/RoleAccessPolicyEnum.java` | `PUBLIC`（匿名可达）/ `BASIC`（允许 ban，仅登录退出基础）/ `LOGIN`（user/host/admin）/ `HOST`（host/admin）/ `ADMIN`（admin）；方法 `allows(UserRoleEnum role)`、`requiresLogin()` |
| `config/RoleAccessPolicyRegistry.java` | 集中白名单：`Map<String, RoleAccessPolicyEnum>`，键 `"METHOD /path"`，共 **68** 条（§4.3 全表）；`resolve(method, path)`、`allKeys()`；未登记返回 null（fail-closed） |
| `aop/RoleAccessInterceptor.java` | `HandlerInterceptor.preHandle` 统一判定；写 403/40100 响应体；`handler instanceof HandlerMethod` 才校验；`OPTIONS` 放行 |

**执行判定流程（伪码）**

```text
preHandle(request, response, handler):
  if method == OPTIONS → return true
  if !(handler instanceof HandlerMethod) → return true          // 静态资源/文档等
  path = request.getServletPath() (context-path /api 之外的部分)
  policy = registry.resolve(method, path)
  if policy == null → writeJson(403, 40300, "无权限访问该接口"); return false   // fail-closed
  if policy == PUBLIC → return true                              // 不查库，匿名可达
  user = userService.getAuthUserPermitNull(request)              // 只解析登录态，不做 ban 校验；Redis 故障抛 50000
  if user == null → writeJson(200, 40100, "未登录"); return false
  roleEnum = UserRoleEnum.getEnumByValue(user.getUserRole())
  if roleEnum == null → writeJson(403, 40300, "无权限访问该接口"); return false  // 库中非法角色
  if roleEnum == BAN:
      if policy == BASIC → return true
      writeJson(403, 40300, "账号已被封禁，禁止访问"); return false
  if policy == BASIC → return true
  if !policy.allows(roleEnum) → writeJson(403, 40300, "无权限访问该接口"); return false
  return true
```

- 注册顺序（[CorsConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java#L51-L57)）：`loginTokenInterceptor` `.order(1)` → `roleAccessInterceptor` `.order(2)`，同样排除 `/doc.html`、`/v2/api-docs`、`/swagger-resources/**`、`/webjars/**`。
- `UserService` 新增 `User getAuthUserPermitNull(HttpServletRequest request)`：token 通道（优先 `UserContext`，否则读 `X-Login-Token` 经 `LoginTokenManager`，Redis 异常抛 `SYSTEM_ERROR`「登录服务暂不可用」与现状一致）→ `getById`；session 通道用 `request.getSession(false)`（不创建新会话）取 `USER_LOGIN_STATE.id` → `getById`；**不调用 `checkLoginable`、不抛 40100**（角色判定交给中间件）。既有 `getLoginUser`/`getLoginUserPermitNull` 行为不变（控制器继续使用）。
- 响应写出：`response.setStatus(403)` + `Content-Type: application/json;charset=UTF-8` + `new ObjectMapper().writeValue` 序列化 `BaseResponse`；40100 分支 HTTP 200。
- 删除 `annotation/AuthCheck.java`、`aop/AuthInterceptor.java`；所有控制器去掉 `@AuthCheck` 注解与无用 import；`ErrorCode.NO_AUTH_ERROR(40101)` 常量保留（对外兼容，不再由后端产生）。
- 每请求角色实时回库读取：角色调整/封禁后既有 token 立即按新角色判定；置 ban 同时吊销 token（TD-14 沿用）。

### 4.3 端点权限白名单全表（68 = 67 既有 + 1 新增）

> 策略缩写：`PUB`=PUBLIC、`BAS`=BASIC、`LOG`=LOGIN、`HOST`、`ADM`=ADMIN。行内「Service 校验」为保留的属主/管理员资源级判定（40310）。

| # | Method | Path | 策略 | 说明 / Service 校验 |
| --- | --- | --- | --- | --- |
| 1 | POST | `/user/register` | PUB | 注册（默认角色 user） |
| 2 | POST | `/user/login` | PUB | ban 登录由 Service 拒绝（40300） |
| 3 | POST | `/user/logout` | BAS | 允许 ban/匿名（匿名由 Service 抛 40100） |
| 4 | GET | `/user/get/login` | LOG | 当前登录人 |
| 5 | POST | `/user/add` | ADM | 角色白名单校验（D-4） |
| 6 | POST | `/user/delete` | ADM | |
| 7 | POST | `/user/update` | ADM | 含角色变更日志（D-5/D-6） |
| 8 | GET | `/user/get` | ADM | |
| 9 | GET | `/user/get/vo` | LOG | 视角裁剪 + 频控（不变） |
| 10 | POST | `/user/list/page` | ADM | |
| 11 | POST | `/user/list/page/vo` | ADM | |
| 12 | POST | `/user/reset/password` | ADM | |
| 13 | POST | `/user/ban` | ADM | 角色变更日志（D-5/D-6） |
| 14 | POST | `/user/update/my` | LOG | 本人资料 |
| 15 | POST | `/activity/add` | HOST | host→status=0 待审核；admin→status=1（现状） |
| 16 | POST | `/activity/edit` | HOST | Service checkOwnerOrAdmin（40310） |
| 17 | POST | `/activity/delete` | HOST | Service checkOwnerOrAdmin |
| 18 | GET | `/activity/get/vo` | PUB | 可选登录；非公开态对无权者 40400 |
| 19 | POST | `/activity/list/page/vo` | PUB | 强制 status=1 |
| 20 | POST | `/activity/my/list/page/vo` | HOST | 强制 organizerId=本人 |
| 21 | POST | `/activity/admin/list/page` | ADM | 原 @AuthCheck |
| 22 | POST | `/activity/audit` | ADM | 仅 admin；host 调用 403 |
| 23 | POST | `/activity/cancel` | HOST | Service checkOwnerOrAdmin |
| 24 | GET | `/activity/statistics` | HOST | Service checkOwnerOrAdmin |
| 25 | POST | `/activity/recount` | ADM | 原 @AuthCheck |
| 26 | POST | `/activity/shelf` | HOST | **新增**（D-7）；Service checkOwnerOrAdmin |
| 27 | GET | `/activityCategory/list` | PUB | 启用分类 |
| 28 | POST | `/activityCategory/list/page` | ADM | |
| 29 | POST | `/activityCategory/add` | ADM | |
| 30 | POST | `/activityCategory/update` | ADM | |
| 31 | POST | `/activityCategory/delete` | ADM | |
| 32 | POST | `/activitySignUp/add` | LOG | 活动报名（user 参与） |
| 33 | POST | `/activitySignUp/cancel` | LOG | 仅报名本人（Service 40310） |
| 34 | POST | `/activitySignUp/audit` | HOST | 报名审核；Service 属主/管理员（40310） |
| 35 | POST | `/activitySignUp/my/list/page/vo` | LOG | 强制本人 |
| 36 | POST | `/activitySignUp/list/page/vo` | HOST | 活动名单；Service 属主/管理员 |
| 37 | POST | `/activitySignUp/export` | HOST | 导出名单；Service 属主/管理员 |
| 38 | GET | `/activityCheckIn/code` | HOST | 签到码；Service 属主/管理员 |
| 39 | POST | `/activityCheckIn/do` | LOG | 学生签到 |
| 40 | POST | `/activityCheckIn/manual` | HOST | 补签；Service 属主/管理员 |
| 41 | POST | `/activityCheckIn/list/page/vo` | HOST | 签到记录；Service 属主/管理员 |
| 42 | POST | `/activityCheckIn/invalid` | HOST | 作废签到；Service 属主/管理员 |
| 43 | POST | `/activityFeedback/add` | LOG | 评价（资格 Service 校验） |
| 44 | POST | `/activityFeedback/my/list/page/vo` | LOG | 强制本人 |
| 45 | POST | `/activityFeedback/list/page/vo` | PUB | 公开评价 |
| 46 | POST | `/activityFeedback/delete` | LOG | 本人或管理员（Service 40310） |
| 47 | POST | `/studentCredit/grant` | HOST | 发学分；Service 属主/管理员（40310） |
| 48 | POST | `/studentCredit/my/list/page/vo` | LOG | 强制本人 |
| 49 | GET | `/studentCredit/my/summary` | LOG | 本人汇总 |
| 50 | POST | `/studentCredit/my/comprehensive/page/vo` | LOG | 本人综测 |
| 51 | POST | `/studentCredit/my/activityScore/page/vo` | LOG | 本人活动分数 |
| 52 | POST | `/studentCredit/list/page/vo` | ADM | 原 @AuthCheck |
| 53 | POST | `/studentCredit/export` | ADM | 原 @AuthCheck |
| 54 | POST | `/notification/list/page/vo` | LOG | 强制本人 |
| 55 | GET | `/notification/unread/count` | LOG | 本人 |
| 56 | POST | `/notification/read` | LOG | 本人（40310） |
| 57 | POST | `/notification/read/all` | LOG | 本人 |
| 58 | POST | `/notification/delete` | LOG | 本人（40310） |
| 59 | POST | `/notification/send` | ADM | 原 @AuthCheck |
| 60 | GET | `/dashboard/overview` | ADM | 原 @AuthCheck |
| 61 | GET | `/dashboard/activity/trend` | ADM | 原 @AuthCheck |
| 62 | POST | `/operationLog/list/page` | ADM | 原 @AuthCheck |
| 63 | POST | `/file/upload` | LOG | 登录用户上传头像/封面/评价图 |
| 64 | POST | `/wx/mini/login` | PUB | 小程序静默登录（内部 ban 拒绝） |
| 65 | POST | `/wx/mini/phone` | PUB | 内部解析 token |
| 66 | POST | `/wx/mini/bind` | PUB | 内部解析 token |
| 67 | GET | `/wx/mini/session` | PUB | 内部解析 token（ban 拒绝） |
| 68 | POST | `/wx/mini/logout` | BAS | 退出 |

统计：PUB 10 + BAS 2 + LOG 20 + HOST 15（含新增 #26）+ ADM 21 = **68**。

### 4.4 活动生命周期与上下架（D-7）

- 现状已满足「审核通过后才展示」：`host`（原普通用户）发布 → `status=0` 待审核（公开列表/详情不可见，[ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L394-L407)）→ admin `/activity/audit` `0→1` 或 `0→4`；`admin` 发布 → 直接 `status=1`（保留现状，D-7 备注）。
- 新增 `model/dto/activity/ActivityShelfRequest.java`：`Long id`、`Boolean onShelf`。
- `ActivityService` / `ActivityServiceImpl` 新增 `@Transactional(rollbackFor = Exception.class) Boolean shelfActivity(ActivityShelfRequest req, User operator)`：
  1. 参数校验：`id>0`、`onShelf != null`，否则 40000；
  2. 活动存在 40400；`checkOwnerOrAdmin`（40310）；
  3. `onShelf=false`（下架）：仅 `status=1` 可下架，否 `40311`；CAS `eq id / eq status=1 / isNull deleteTime` → `status=5, updateTime=NOW()`；`rows=0 → 40311「活动状态已变化，请刷新后重试」`；事务提交后向有效报名人发「活动取消通知」类通知（与 `cancelActivity` 同一口径，失败仅记日志）；
  4. `onShelf=true`（上架）：仅 `status=5` 可上架，否 `40311`；CAS `eq status=5` → `status=0`（进入待审核）；不清空历史 `auditUserId/auditTime/auditRemark`（保留痕迹，同驳回重提口径）；须 admin 审核 `0→1` 后才公开可见；
  5. `ActivityController.shelf`：`POST /activity/shelf`，`@OperationLog(module="activity", operationType="UPDATE", description="活动上下架（下架 1→5 / 上架 5→0 待审核）")`。
- 注释文本同步（不执行 DDL）：`ActivityStatusEnum.CANCELED` 文案「已取消/已下架」；`sql/create_table.sql` 第 135 行注释同步；`Activity` 实体注释如有同步。

### 4.5 角色变更与操作日志（需求 4）

**`UserService` 新增/调整方法**

| 方法 | 说明 |
| --- | --- |
| `boolean updateUserRole(Long targetUserId, String targetRole, User operator)` | 唯一角色写入入口（§4.5 流程） |
| `boolean adminUpdateUser(UserUpdateRequest request, User operator)` | `/user/update` 落点：`@Transactional`；非角色字段按非 null 更新（沿用 `updateById` 语义，不整体 copy `userRole`）；带 `userRole` 且与现状不同 → 调 `updateUserRole` |
| `boolean updateUserBan(Long userId, boolean banned, User operator)` | `/user/ban` 落点：护栏（id=1 不可封、管理员不可封）→ `updateUserRole(..., BAN/USER, operator)`；置 ban 吊销 token（沿用） |
| `boolean updateUserBan(Long userId, boolean banned)` | 保留 2 参重载（`operator=null`，兼容既有测试） |

**`updateUserRole` 流程（`@Transactional(rollbackFor = Exception.class)`）**

1. 参数校验：`targetUserId` 非法 40000；`targetRole` 经 `UserRoleEnum.isValidValue` → 非法 `40000「非法角色，仅支持 user/host/admin/ban」`；
2. 目标用户存在（`getById`）否 `40400`；
3. 护栏：`operator != null && operator.getId().equals(targetUserId)` → `40000「不能修改自己的角色」`；`targetUserId == 1L` → `40000「不能修改超级管理员角色」`；
4. 原角色 == 目标角色 → 返回 `true`（no-op，不写日志）；
5. CAS：`UpdateWrapper<User>.eq("id", targetUserId).eq("userRole", oldRole).isNull("deleteTime").set("userRole", targetRole).setSql("updateTime = NOW()")`，`rows==0` → `50002「角色已被并发修改，请刷新后重试」`；
6. 写 `operation_log`（**同一事务**，失败抛异常回滚）：

| 列 | 值 |
| --- | --- |
| `userId` / `userName` | 操作人 id / `defaultIfBlank(userAccount, userName)`（`operator=null` 时为 null） |
| `operationType` / `module` | `UPDATE` / `user` |
| `targetId` | 目标用户 id 字符串 |
| `description` | `角色变更：原角色=<oldRole>，目标角色=<newRole>`（≤512；含目标账号可读性：`角色变更：<targetAccount> 原角色=<oldRole>，目标角色=<newRole>`） |
| `requestParam` | `{"targetUserId":8,"targetAccount":"T2026001","oldRole":"user","newRole":"host"}`（无敏感字段） |
| `requestMethod` / `requestUrl` / `ipAddress` | 取 `RequestContextHolder` 当前请求（非 Web 上下文为 null）/ `NetUtils.getIpAddress` |
| `status` / `errorMsg` / `costTime` | `1` / `null` / `0` |
| `operationTime` / `createTime` | DB `CURRENT_TIMESTAMP` 默认值（实体不显式赋值，读回断言非空） |

7. 目标角色为 `ban` → 吊销 token 与该 token 的 wx session（沿用 `revokeByUserId`）。

**控制器接线**

- `/user/add`：`userRole` null→`user`；非法 40000；成功保存（`admin` 创建其他角色不再额外写角色日志——属「创建」而非「角色调整」；`@OperationLog` 已有创建日志）。
- `/user/update`：去 `BeanUtils.copyProperties(..., userRole)`；改调 `userService.adminUpdateUser(userUpdateRequest, loginUser)`（`loginUser = userService.getLoginUser(request)`）。
- `/user/ban`：`userService.updateUserBan(id, banned, getLoginUser(request))`（方法签名增加 `HttpServletRequest`）。

### 4.6 前端最小适配（D-9，默认执行）

| 文件 | 改动 |
| --- | --- |
| [api/http.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/api/http.ts#L37-L51) | `success` 分支：`(statusCode === 200 || statusCode === 401 || statusCode === 403) && body && typeof body.code === 'number'` 时按业务码处理；其余维持 `-1` 网络异常 |
| [utils/format.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/utils/format.ts#L79-L90) | `userRoleText` 增 `case 'host': return '活动发起人'` |
| [pages-admin/user-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/user-manage/index.vue#L126-L127) | 筛选 `roleLabels/ROLE_VALUES` 与表单 `formRoleLabels/formRoleValues` 增 `host`（「活动发起人」）；样式徽标 class 可沿用现有（非必需，不改样式体系） |
| [pages/mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue#L37-L60) | `isHost` computed；`menus`：admin→`ADMIN_MENUS`；host→`HOST_MENUS`（「我发起的活动」）；user→`[]`（菜单区为空，仅保留 我的学分/我的评价/登出） |

不做：`utils/auth.ts` 逻辑（40300 走 default toast）、`stores/user.ts`、`utils/notify.ts`、`App.vue`、登录页、`api/generated`（不重生成）、shelf/审核按钮 UI。

---

## 5. 改动面清单（精确到文件）

**新增（后端）**
- `src/main/java/com/yupi/springbootinit/model/enums/RoleAccessPolicyEnum.java`
- `src/main/java/com/yupi/springbootinit/config/RoleAccessPolicyRegistry.java`（68 条白名单）
- `src/main/java/com/yupi/springbootinit/aop/RoleAccessInterceptor.java`
- `src/main/java/com/yupi/springbootinit/model/dto/activity/ActivityShelfRequest.java`

**修改（后端）**
- `model/enums/UserRoleEnum.java`（+HOST、isValidValue）
- `constant/UserConstant.java`（+HOST_ROLE）
- `model/entity/User.java`、`model/vo/UserVO.java`、`model/vo/LoginUserVO.java`、`model/dto/user/UserAddRequest.java`、`model/dto/user/UserUpdateRequest.java`、`model/dto/user/UserBanRequest.java`（角色范围 Javadoc）
- `service/UserService.java`、`service/impl/UserServiceImpl.java`（getAuthUserPermitNull、updateUserRole、adminUpdateUser、updateUserBan 重载、userRegister 显式 user、isAdmin 不变）
- `controller/UserController.java`（/add 校验、/update 委托、/ban 传操作人、去 @AuthCheck）
- `service/ActivityService.java`、`service/impl/ActivityServiceImpl.java`（shelfActivity）
- `controller/ActivityController.java`（+/shelf、去 @AuthCheck）
- `controller/ActivityCategoryController.java`、`controller/ActivitySignUpController.java`、`controller/ActivityCheckInController.java`、`controller/ActivityFeedbackController.java`、`controller/StudentCreditController.java`、`controller/NotificationController.java`、`controller/DashboardController.java`、`controller/OperationLogController.java`（仅移除 `@AuthCheck` 及 import，按 §4.3 由白名单接管）
- `config/CorsConfig.java`（注册 `RoleAccessInterceptor`，order 2）
- `model/enums/ActivityStatusEnum.java`（CANCELED 文案「已取消/已下架」；注释同步）
- `sql/create_table.sql`（仅注释文本：`userRole` L72 改 `user/host/admin/ban`、`activity.status` L135 的 5 文案；**不执行**）

**删除（后端）**
- `src/main/java/com/yupi/springbootinit/annotation/AuthCheck.java`
- `src/main/java/com/yupi/springbootinit/aop/AuthInterceptor.java`

**新增（测试）**
- `src/test/java/com/yupi/springbootinit/config/RoleAccessRegistryCoverageTest.java`（C01/C02：全覆盖 68、无遗漏）
- `src/test/java/com/yupi/springbootinit/aop/RoleAccessInterceptorTest.java`（M01～M10：策略矩阵 + 403/40100 响应体 + OPTIONS/非 HandlerMethod）
- `src/test/java/com/yupi/springbootinit/service/UserRoleChangeServiceTest.java`（U01～U05 白名单/护栏；L01～L06 角色变更日志）
- `src/test/java/com/yupi/springbootinit/controller/ActivityRolePermissionTest.java`（A01～A14：MockMvc 走中间件，四角色业务边界 + shelf 状态机 + 审核可见性 + 属主 40310）

**修改（前端，D-9）**
- `caspUniapp/src/api/http.ts`、`caspUniapp/src/utils/format.ts`、`caspUniapp/src/pages-admin/user-manage/index.vue`、`caspUniapp/src/pages/mine/index.vue`

**文档（Build 阶段）**
- 根 `plan.md`（10 处回写，版本 v3.10.5→**v3.10.6**；后端基线 67→68、测试数更新）
- `doc/2026-12-18/前端开发文档.md`（鉴权/错误码/角色/用户管理/活动端点段：host、403/40300、`/activity/shelf`、`/user/add|update` 角色校验）
- 本轮三件套：`RBAC-role-permission-11-53-31-plan.md / -task.md / -build.md`

**不改**：`pom.xml`、`application*.yml`、`MainApplication.java`、`ErrorCode.java`（复用 40300/40310/40100）、`GlobalExceptionHandler.java`、`LoginTokenInterceptor.java`、`OperationLogAspect.java`、`OperationTypeEnum.java`、`api/generated`、受保护前端文件。

---

## 6. 数据与 SQL 口径

- **零 DDL**：`user.userRole varchar(16) NOT NULL DEFAULT 'user'` 已容纳 `host`；`activity.status` 沿用 0~5（5=已取消/已下架，仅注释文本同步）。不执行 `sql/create_table.sql`、不执行任何 `ALTER/TRUNCATE/DELETE`。
- **存量数据迁移（D-8）**：仅经 `POST /api/user/update`（admin token）将 id=8、id=9 置 `host`；两次调用各产生 1 条 `operation_log`。
- **只读对账 SQL（build 取证用）**：
  - 角色分布：`SELECT userRole, COUNT(*) FROM user WHERE deleteTime IS NULL GROUP BY userRole;`
  - 角色变更日志：`SELECT id,userId,userName,operationType,module,targetId,description,requestParam,operationTime,status FROM operation_log WHERE module='user' AND description LIKE '角色变更：%' ORDER BY id DESC LIMIT 20;`
  - 夹具残留：`SELECT COUNT(*) FROM user WHERE userAccount LIKE 'rbac%' AND deleteTime IS NULL;`、`SELECT COUNT(*) FROM activity WHERE activityTitle LIKE 'RBAC-%' AND deleteTime IS NULL;` → 均须 0
  - 活动状态流转核对：按 fixture id 查 `status` 与 `deleteTime`
- **操作日志表只追加**：测试与取证产生的角色变更日志**不物理删除**（无 deleteTime 列），build 记录前后行数与新增条数。

---

## 7. 测试与取证计划

### 7.1 新增自动化测试矩阵（前缀夹具 `rbac`，@AfterEach 逻辑删除用户/活动）

| 用例 | 覆盖 |
| --- | --- |
| T-RBAC-C01/C02 | `RequestMappingHandlerMapping` 业务端点集合 == 注册表键集合（68），无未登记/无多余；每条策略非空 |
| T-RBAC-M01～M10 | PUBLIC 匿名放行；受保护匿名 → HTTP 200 body 40100；库中非法角色（`guest`）→ 403/40300；ban→LOGIN/HOST/ADMIN 均 403、ban→BAS（logout）放行；user→HOST 403、user→ADMIN 403；host→HOST 放行、host→ADMIN 403；admin→ADMIN 放行；user→LOGIN 放行；OPTIONS 放行；未登记路径 403（fail-closed） |
| T-RBAC-U01～U05 | `/user/add` 合法四值（含 host）成功、非法值（`guest`/空串/`ADMIN`）40000 且零写入、null→`user`；`/user/update` 非法 40000 不改库；`updateUserRole` 非法 40000 |
| T-RBAC-L01～L06 | user→host 成功且 `operation_log` 1 行（操作人/时间/原角色/目标角色/ requestParam/ targetId）；无变化 no-op 0 行；改自己 40000 0 行；改 id=1 40000 0 行；`/user/ban` 封禁→`ban` 写日志、解封→`user` 写日志（含操作人）；日志写入异常时角色变更回滚（通过事务用例或日志服务失败断言） |
| T-RBAC-A01～A14 | MockMvc + 会话登录：user `/activity/add` → HTTP 403/40300；host `/activity/add` → `code=0` 且 `status=0`、公开列表不可见、详情 40400；admin 审核 `0→1` 后公开可见；host `/activity/audit` → 403；admin `/activity/audit` → `0→1`；host 编辑/删除本人活动成功；另一 host 编辑/删除/取消/统计/shelf → `40310`；user `/activity/edit|delete|cancel|shelf` → 403；shelf 下架 `1→5`、上架 `5→0`、非法状态 `40311`；user 报名成功、`/activitySignUp/audit` → 403、host 审核本人报名活动通过（进入业务层）；host `/user/list/page/vo` → 403、admin → 0；host `/studentCredit/grant`、`/activityCheckIn/code|manual` 进入业务层（非 403），user 调用 → 403 |

> 既有 208 测试预期**不改动**；如出现联动失败优先查是否符合 D-10（Service 未加角色校验则不应失败）。

### 7.2 Build 执行顺序（Task 阶段细化）

1. 备份：`mysqldump --login-path=casp casp_db` → `target/rbac-backup/casp_db-<yyyyMMdd-HHmmss>.sql`（记录大小/SHA256）。
2. 编码：枚举/常量/DTO → 注册表/中间件/UserService 扩展 → 控制器接线（去 @AuthCheck、+/shelf）→ 删除旧 AOP → 前端 4 文件 → 注释文本同步。
3. 定向测试：`./mvnw.cmd test -Dtest='RoleAccessRegistryCoverageTest,RoleAccessInterceptorTest,UserRoleChangeServiceTest,ActivityRolePermissionTest'`；再全量 `./mvnw.cmd test`（记录 surefire 汇总）；`./mvnw.cmd package -DskipTests`。
4. 前端：`npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin`；H5 实测视 8101 实例是否加载新代码决定（见 D-9 边界）。
5. HTTP 取证（**端口 8111**，避让 IDE 8101；日志 `target/rbac-app.log`；原始产物 `target/rbac-http/`）：
   - T-RBAC-01 匿名矩阵 + api-docs **68 键**；
   - T-RBAC-02 user 越权矩阵（403 列表 + 正常参与 200/0）；
   - T-RBAC-03 host 全链路（发布→待审不可见→admin 审核→公开可见→下架→不可见→上架→待审→再审核；他人 host 40310；host audit 403）；
   - T-RBAC-04 角色调整（`/user/update` 置 host + SQL 日志核对；非法角色 40000 零日志）；
   - T-RBAC-05 封禁（`/user/ban` + 日志 + 旧 token 失效 + 登录被拒）；
   - T-RBAC-06 存量迁移（D-8 两账号置 host）+ 清理与残留扫描 + 停 8111、确认端口释放、MySQL/Redis 存活、Redis DB2=0。
6. 独立验算/对账：SQL 复核日志 4 要素、fixture 状态流转、残留扫描 0。
7. 清理：fixture 用户/活动逻辑删除（`removeById`，不物理删）；`operation_log` 只增记录前后行数；临时 token/登录响应文件用 `DeleteFile` 删除并复扫。
8. 文档：写 build（含 DV/TD/证据索引/交接）→ 勾选 task → 回写根 plan（10 处）与前端开发文档 → 中文汇报。

### 7.3 未验证边界声明（预计）

- ban 角色在 HTTP 层难以获得有效 token（`/user/ban` 即吊销、登录被拒），ban 中间件分支由 `RoleAccessInterceptorTest` 集成用例承担，HTTP 仅取证「封禁接口 + 日志 + 旧 token 40100 + 登录被拒」。
- 8101 为 IDE 实例，H5 若无法加载新后端则以 type-check/双端 build + 后端 8111 取证承担，build 如实登记。

---

## 8. 风险与回滚

| 风险 | 缓解 |
| --- | --- |
| 删除 `@AuthCheck` 后漏保护某 admin 端点 | 注册表覆盖单测（T-RBAC-C01）强制 68/68 且 fail-closed；M 系列矩阵覆盖五策略 |
| 前端对 HTTP 403 处理不当导致提示丢失 | `http.ts` 最小兼容（D-1/D-9）；未兼容场景回退备选 D-1 |
| 角色调整误操作（降级唯一 admin / 自锁） | `id=1` 保护 + 禁止改自己 + 管理员不可封 + CAS + 事务回滚 |
| 角色变更日志漏记 | 同一事务写入，失败回滚；L 系列用例断言行数与四要素 |
| 上下架与既有 cancel/edit 状态语义冲突 | shelf 仅允许 1→5 与 5→0 两条 CAS；公开列表仍强制 status=1；A 系列 + HTTP T-RBAC-03 验证 |
| `/user/update` 改造破坏既有更新行为 | 非角色字段更新语义保持（非 null 更新、`updateById`）；仅剥离 `userRole` 改走统一方法；操作日志 / 用户测试回归 |
| IDE 8101 实例与证据冲突 | 证据 jar 用 8111，全程不动 PID 51868 |
| 回滚 | 代码：`git checkout -- <本轮修改文件>` + 删除本轮新增文件 + `git show HEAD:...` 恢复被删的 `AuthCheck.java`/`AuthInterceptor.java`；数据：角色仅 2 个存量账号迁移（可由 admin 接口改回 user），测试夹具逻辑删除后无害；DB 零 DDL 无需回滚 |

---

## 9. 不在本轮范围

- 细粒度权限模型（按接口/资源位 RBAC 表、动态权限配置、菜单权限表）。
- 管理员多角色/角色继承、host 多组织归属、活动主办方组织账号体系。
- 前端 shelf/审核/角色调整专用页面与 UI 重构、`api/generated` 重生成。
- 新增错误码（沿用 40000/40100/40300/40310/40311/40400/50002）；新增 `operationType` 枚举值。
- 数据库 DDL/索引/字段变更（含为 `operation_log` 增加原/目标角色独立列）、物理数据清理。
- 微信小程序端角色界面适配与真机联调。

---

## 10. 验收命令（速查）

```powershell
# 后端定向 + 全量（新 shell 先设置 JAVA_HOME）
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
.\mvnw.cmd test -Dtest='RoleAccessRegistryCoverageTest,RoleAccessInterceptorTest,UserRoleChangeServiceTest,ActivityRolePermissionTest'
.\mvnw.cmd test
.\mvnw.cmd package -DskipTests

# 前端（D-9）
cd caspUniapp; npm run type-check; npm run build:h5; npm run build:mp-weixin

# 只读核对
& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" --login-path=casp casp_db -e "SELECT userRole,COUNT(*) FROM user WHERE deleteTime IS NULL GROUP BY userRole;"
```
