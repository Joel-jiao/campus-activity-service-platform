# 用户角色权限体系（user/host/admin/ban）与全局角色校验中间件 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | RBAC-role-permission-11-53-31 |
| 日期 | 2026-12-27（三件套前缀沿用 2026-12-25 轮次启动时间） |
| 依据 | [plan](./RBAC-role-permission-11-53-31-plan.md)（D-0～D-10 已批准）· [task](./RBAC-role-permission-11-53-31-task.md) |
| 入口基线 | 根 plan.md v3.10.5；业务接口 **67**；全量测试 **208（207 执行 + 1 既有 skip）**；DB 活跃用户 11（admin 1 / user 10）、`operation_log` 49、`notification` 22（DEMO 重置基线） |
| 出口结果 | 业务接口 **67→68**（+`POST /activity/shelf`）；api-docs **68 键**；全量测试 **245（244 执行 + 1 既有 skip）** 0 Fail/0 Err；定向 37/37；前端 `type-check`/双端 build EXIT=0；**G-RBAC-1～8 全部达成**（环境观察与受控偏离见 §9） |
| 约束 | 零 DDL、零物理 `DELETE`/`TRUNCATE`、未执行 `sql/create_table.sql`、未 `git commit`；夹具 `rbac` 前缀全部逻辑删除，活跃残留 0 |

---

## §0 结论速览（G-RBAC 门禁对照表）

| 门禁 | 结论 | 证据摘要 |
| --- | --- | --- |
| **G-RBAC-1** 角色枚举与写路径白名单 | ✅ 达成 | `UserRoleEnum` 四值 `USER/HOST/ADMIN/BAN` + `isValidValue`；`/user/add` null→`user`、非法→`40000`「非法角色，仅支持 user/host/admin/ban」零写入；`/user/update` 非法 `guest`/空串/`ADMIN` → `40000` 库值不变、角色日志不增；`UserRoleChangeServiceTest` U01～U05 通过；HTTP T-RBAC-04 原始响应见 `T-RBAC-04-role-change.txt` |
| **G-RBAC-2** 端点白名单全覆盖 | ✅ 达成 | `RoleAccessRegistryCoverageTest` C01/C02：`RequestMappingHandlerMapping` 业务端点 == 注册表键 == **68**（无遗漏/无多余，未登记 fail-closed）；独立交叉核对 api-docs 68 端点 == 注册表 68 键（`T-RBAC-verify-coverage.txt` identical=True，含 `/api/activity/shelf`） |
| **G-RBAC-3** 全局中间件拦截矩阵 | ✅ 达成 | `RoleAccessInterceptorTest` M01～M10（PUBLIC 匿名放行、匿名 200/40100、非法角色 403/40300、ban 仅 BASIC、user/host/admin 越级与放行、OPTIONS 放行、未登记 fail-closed）；HTTP T-RBAC-01 匿名矩阵（受保护 3 项均 200/40100、PUBLIC 3 项可达、OPTIONS 200） |
| **G-RBAC-4** 四角色权限边界 | ✅ 达成 | `ActivityRolePermissionTest` A01～A14（MockMvc 走真实中间件链路）；HTTP T-RBAC-02（user 越权 13 项全 403/40300，正常链路 6 项 code=0）、T-RBAC-03（host 发布→待审不可见→审核公开→下架 5→上架 0 待审→再审核；另一 host 5 项 40310；host 审核/用户管理/看板 403）、T-RBAC-05（ban 旧 token 40100、登录 40300、解封回落 user 可登录） |
| **G-RBAC-5** 角色变更日志 | ✅ 达成 | `UserRoleChangeServiceTest` L01～L06（四要素齐全、no-op 0 行、改自己 40000 0 行、改 id=1 40000 0 行、ban/unban 各 1 行、外层事务回滚角色与日志同回滚）；HTTP T-RBAC-04/05 日志行见 `T-RBAC-04-role-change.txt`/`T-RBAC-05-ban.txt`（操作人 id=1 admin、operationTime、description「角色变更：… 原角色=…，目标角色=…」、requestParam oldRole/newRole、targetId） |
| **G-RBAC-6** 回归与构建 | ✅ 达成 | 定向 37/37（`target/rbac-retest.log`）；全量 `Tests run: 245, Failures: 0, Errors: 0, Skipped: 1`（`target/rbac-full-test.log`）；`package -DskipTests` 成功 jar 134,122,634 B；jar 8111 冷启动 `Started MainApplication in 7.9 seconds`、ERROR 0（`target/rbac-app.log`） |
| **G-RBAC-7** 数据与环境 | ✅ 达成 | 零 DDL（`SHOW CREATE TABLE user` 仅 `AUTO_INCREMENT` 12→827，列/索引/注释零差异）；id=8/9 经接口置 host + 2 条角色变更日志；夹具 `rbac` 活跃残留 0（用户/活动/报名/通知）；`operation_log` 49→329 只增（角色变更日志 22 行，全部保留未物理删）；Redis DB2=0；8111 已释放、8101 未占用、MySQL 3306/Redis 6379 存活 |
| **G-RBAC-8** 文档与回写 | ✅ 达成 | `sql/create_table.sql` 仅注释同步（未执行）；根 `plan.md` v3.10.5→**v3.10.6**（表头/§2.1/§2.2/§2.3/§2.4/§4/§8.1/§10/§11/§12）；`doc/2026-12-18/前端开发文档.md` 鉴权/错误码/角色/端点/用户管理段回写；三件套落盘 |

---

## §1 交付物清单

### 1.1 新增主代码（7 文件）

| 文件 | 说明 |
| --- | --- |
| [RoleAccessPolicyEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/RoleAccessPolicyEnum.java) | 五档策略 PUBLIC/BASIC/LOGIN/HOST/ADMIN + `allows(role)`/`requiresLogin()` |
| [RoleAccessPolicyRegistry.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/RoleAccessPolicyRegistry.java) | 集中白名单 68 条 `"METHOD /path"`（LinkedHashMap 不可变），`resolve` 未登记返回 null（fail-closed），`allKeys()` |
| [RoleAccessInterceptor.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/RoleAccessInterceptor.java) | 全局角色权限中间件 `HandlerInterceptor`：OPTIONS/非 HandlerMethod 放行 → 未登记 403 → PUBLIC 放行 → 仅解析登录态（`getAuthUserPermitNull`）→ 匿名 200/40100 → 非法角色/ban/越级 403/40300；`resolvePath` 兼容 servletPath 为空（MockMvc/容器） |
| [ActivityShelfRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/activity/ActivityShelfRequest.java) | 上下架请求 `id` + `onShelf` |
| [RoleAccessRegistryCoverageTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/config/RoleAccessRegistryCoverageTest.java) | C01/C02 端点覆盖与 fail-closed |
| [RoleAccessInterceptorTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/aop/RoleAccessInterceptorTest.java) | M01～M10 中间件策略矩阵 |
| [UserRoleChangeServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/UserRoleChangeServiceTest.java) | U01～U05 + L01～L06 白名单与审计日志 |
| [ActivityRolePermissionTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/controller/ActivityRolePermissionTest.java) | A01～A14 MockMvc 真实中间件四角色边界 |

### 1.2 修改主代码（22 文件）

- **模型/枚举/常量**：[UserRoleEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/UserRoleEnum.java)（+`HOST("活动发起人","host")`、`isValidValue`）、[UserConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/UserConstant.java)（+`HOST_ROLE`）、[ActivityStatusEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/ActivityStatusEnum.java)（5 文案「已取消/已下架」）、[User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java)/[Activity.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/Activity.java)/[UserVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/UserVO.java)/[LoginUserVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/LoginUserVO.java)/[UserAddRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/user/UserAddRequest.java)/[UserUpdateRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/user/UserUpdateRequest.java)/[UserBanRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/user/UserBanRequest.java)（Javadoc 同步）。
- **配置/鉴权**：[CorsConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java)（`loginTokenInterceptor.order(1)` + `roleAccessInterceptor.order(2)`）；**删除** `annotation/AuthCheck.java`、`aop/AuthInterceptor.java`。
- **用户域**：[UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java)、[UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java)（`getAuthUserPermitNull`、`updateUserRole` CAS+护栏+同事务日志+ban 吊销 token、`adminUpdateUser`、`updateUserBan` 3 参 + 2 参兼容重载、注册显式 `user`）、[UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java)（`/add` 白名单、`/update` 委托、`/ban` 传操作人、移除全部 `@AuthCheck`）。
- **活动域**：[ActivityService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityService.java)、[ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java)（`shelfActivity`：下架 1→5 CAS + 事务后通知有效报名人；上架 5→0 待审核；非法状态 40311）、[ActivityController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityController.java)（新增 `POST /activity/shelf` + `@OperationLog`，移除 `@AuthCheck`）。
- **其余控制器去 `@AuthCheck`**：[ActivityCategoryController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityCategoryController.java)、[DashboardController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/DashboardController.java)、[NotificationController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/NotificationController.java)、[OperationLogController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/OperationLogController.java)、[StudentCreditController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/StudentCreditController.java)。
- **注释同步（无行为变化）**：[ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java)、[StudentCreditServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/StudentCreditServiceImpl.java)、[NotificationServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java)、[NotificationService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/NotificationService.java)。
- **SQL 注释（未执行）**：[sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql)（`userRole` 注释改 user/host/admin/ban；`status` 5 文案「已取消/已下架」）。
- **既有测试受控订正**：[WxMiniAuthServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java#L565)（通知基线断言 `>=426`→`>=22`，DV-RBAC-01）。

### 1.3 前端最小适配（D-9，4 文件）

| 文件 | 改动 |
| --- | --- |
| [http.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/api/http.ts) | `success` 接受 HTTP 200/401/403 且 body 含数字 `code` 时按业务码解析（40300 抛 `ApiError(40300, message)` 正常 toast；40100 保持清 token 跳登录） |
| [format.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/utils/format.ts) | `userRoleText` 增 `host → 活动发起人` |
| [user-manage/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages-admin/user-manage/index.vue) | 筛选与新增/编辑表单角色选项补 `host`（活动发起人） |
| [mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue) | `isHost` computed；菜单 admin→8 项、host→「我发起的活动」、user→空（保留 我的学分/我的评价/登出） |

未改：`utils/auth.ts`、`stores/user.ts`、`utils/notify.ts`、`App.vue`、登录页、`api/generated`、`api/modules`。

---

## §2 构建与自动化测试

### 2.1 定向测试（`target/rbac-retest.log`）

```
[INFO] Tests run: 37, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

- `RoleAccessRegistryCoverageTest` 2（C01/C02）
- `RoleAccessInterceptorTest` 10（M01～M10）
- `UserRoleChangeServiceTest` 11（U01～U05 + L01～L06）
- `ActivityRolePermissionTest` 14（A01～A14）

### 2.2 全量测试（`target/rbac-full-test.log`）

```
[WARNING] Tests run: 245, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
```

- 基线 208（207 执行 + 1 既有 skip，`CosManagerTest` 既有 skip 原因不变）+ 新增 37 = **245（244 执行 + 1 skip）**。
- 首次全量运行出现 1 个既有失败 `WxMiniAuthServiceTest.wt12_baselineUntouchedAndNoResidue`（通知基线硬编码 `>=426`，与 DEMO 重置后基线 22 不符），按 DV-RBAC-01 最小订正后全绿（见 §9）。

### 2.3 打包

- 命令：`.\mvnw.cmd package -DskipTests`（未执行 `clean`，保护 `target/` 证据）→ BUILD SUCCESS（`target/rbac-package.log`）。
- 产物：`target/springboot-init-0.0.1-SNAPSHOT.jar`，**134,122,634 B**，2026-12-27 19:42:27，SHA256 `A1F9DDEC266C379B25ECE3F8A6E24DE0770712BCB51D11246F0CBF231AD4D2FD`。

### 2.4 前端验证

| 命令 | 结果 | 日志 |
| --- | --- | --- |
| `npm run type-check` | EXIT=0（首轮 TS 窄化报错已修正为 `acceptedStatus` 布尔别名，见 §9 DV-RBAC-03） | `target/rbac-fe-typecheck.log` |
| `npm run build:h5` | EXIT=0 | `target/rbac-fe-build-h5.log` |
| `npm run build:mp-weixin` | EXIT=0 | `target/rbac-fe-build-mp.log` |

---

## §3 取证环境与夹具

- 备份：`mysqldump --login-path=casp casp_db` → `target/rbac-backup/casp_db-20261227-191923.sql`（66,300 B，SHA256 `72100D17575CC6B83BF2F90BCCE6C59E6FFB23887AED24BABFA32767A64E2EA7`）；基线快照 `target/rbac-backup/baseline.txt`、`show-create-user.txt`。
- 运行环境：JDK Corretto 1.8.0_514；MySQL 8.0.46（3306）；Redis 5.0.14.1（6379，DB2）；dev jar 端口 **8111**（`--server.port=8111`），DB 口令经本机既有 IDE 运行配置环境变量注入（未打印/未落盘）。
- 启动日志：`target/rbac-app.log`：`Tomcat started on port(s): 8111 (http) with context path '/api'`、`Started MainApplication in 7.9 seconds`，ERROR 0 行。
- 夹具：`rbac_host1_194607`（id=823）、`rbac_host2_194607`（id=824）、`rbac_role_194635`（id=825）、`rbac_ban_194635`（id=826）；活动 id=396/397（标题 `RBAC-HTTP-*`）；全部经接口/逻辑删除清理（§7）。

---

## §4 T-RBAC 取证结果

| 用例 | 内容 | 结果 | 原始产物（`target/rbac-http/`） |
| --- | --- | --- | --- |
| **T-RBAC-01** | api-docs 68 键（含 `/api/activity/shelf`）；匿名受保护 3 项 → HTTP 200 + 40100；PUBLIC 公开列表/分类 → code=0；OPTIONS → 200 | ✅ | `api-docs.json`、`api-docs-keys.txt`、`T-RBAC-01-anon.txt` 及 5 个响应 json |
| **T-RBAC-02** | 学生 `2023010101`：13 个越权端点全 **HTTP 403 + 40300**；公开列表/详情/通知/我的报名/我的评价/我的学分汇总 → code=0 | ✅ | `T-RBAC-02-user.txt` + 19 个响应 json |
| **T-RBAC-03** | 夹具 host1/host2 经 admin `/user/update` 授权；host1 发布 → status=0、公开详情 40400、公开列表不可见；admin 审核 → 公开可见；下架 1→5（公开 40400）→ 再下架 40311；上架 5→0（公开 40400）→ 再上架 40311 → 再审核 1；host1 编辑本人成功；host2 编辑/删除/取消/统计/上下架 → **40310**；host1 审核/用户列表/看板 → 403/40300；host1 删除本人活动 B 成功 | ✅ | `T-RBAC-03-host.txt` |
| **T-RBAC-04** | admin `/user/update` user→host 成功；角色日志 0→1；重复同角色 no-op 日志不增；非法 `guest`/空串/`ADMIN` → 40000 库值不变日志不增；admin 改自己 id=1 → 40000「不能修改自己的角色」库值不变 | ✅ | `T-RBAC-04-role-change.txt`（含日志行 310：操作人 1/admin、operationTime 2026-12-27 19:46:36、description「角色变更：rbac_role_194635 原角色=user，目标角色=host」、requestParam `{"targetUserId":825,"targetAccount":"rbac_role_194635","oldRole":"user","newRole":"host"}`） |
| **T-RBAC-05** | 夹具用户登录 → 封禁成功（role=ban、日志 +1）→ 旧 token 请求 `/user/get/login`、`/activitySignUp/add` 均 40100（token 已吊销）→ 登录被拒 40300「该用户已被封，禁止登录」→ 解封 role=user、日志 +1 → 可重新登录 | ✅ | `T-RBAC-05-ban.txt`（日志行 319 ban、322 unban，四要素齐全） |
| **T-RBAC-06** | D-8：id=8 `T2026001`、id=9 `T2026002` 经 admin `/user/update` 置 host（日志 326/328，各含原角色=user 目标角色=host）；夹具清理与对账（§6/§7） | ✅ | `T-RBAC-06-cleanup.txt`、`req-migrate-8.json`/`req-migrate-9.json` |

---

## §5 独立验算

1. **端点覆盖独立交叉核对**（不依赖被测 Java 代码）：解析 `api-docs.json` paths 的 method+path（剥离 `/api`）得到 68 个端点，与源码 `RoleAccessPolicyRegistry` 的 `map.put` 键做集合比较 → 两边各 68、`onlyInApiDocs`/`onlyInRegistry` 均空、`identical=True`（`T-RBAC-verify-coverage.txt`）。
2. **api-docs 键数**：68 键，含 `/api/activity/shelf`（67 既有 + 1 新增，无扣减项）。
3. **角色变更日志四要素 SQL 复核**（`operation_log` 过滤 `module='user' AND operationType='UPDATE' AND description LIKE '角色变更：%'`）：T-RBAC-04 1 行、T-RBAC-05 2 行、D-8 2 行，字段 `userId/userName/operationTime/description/requestParam/targetId` 均齐全（`T-RBAC-04-role-change.txt`、`T-RBAC-05-ban.txt`、`T-RBAC-06-cleanup.txt`）。
4. **零 DDL 复核**：`SHOW CREATE TABLE user` 与 T0 快照逐字符比较，仅 `AUTO_INCREMENT=12→827`（测试/取证插入导致自增前进），列定义/索引/注释零差异（`show-create-user-after.txt`）。
5. **全量测试回归**：既有 208 用例全部保留通过（含 1 既有 skip），新增 37 用例覆盖 G-RBAC-1～5。

---

## §6 一致性与 SQL 对账

`T-RBAC-06-cleanup.txt` 实测输出：

```
active user roles: admin 1 | host 2 | user 8
rbac active users=0
rbac active activities=0
rbac active signups=0
rbac active notifications=0
role change logs total=22
operation_log total=329
fixture activity final states: 396 deleted=1 | 397 deleted=1
fixture user final states: 823/824/825/826 deleted=1
```

- 角色分布：admin 1（id=1）、host 2（id=8 `T2026001`、id=9 `T2026002`，D-8 迁移）、user 8；`2023010101` 保持 `user`（D-8 口径）。
- `operation_log` 49 → 329（只增，不物理删）；其中「角色变更：」日志 22 行（单元测试 + HTTP 取证 + D-8 迁移，全部保留）。
- `notification` 活跃 22 → 361：增长来自全量测试中既有测试类向种子用户发送的通知副作用（非 `rbac` 夹具；`rbac` 夹具通知已逻辑删除、活跃残留 0），本轮未清理非夹具数据。
- 夹具终态：用户 823/824/825/826、活动 396/397 均保留物理行且 `deleteTime` 非空（逻辑删除），活跃残留 0。

---

## §7 数据清理记录

| 动作 | 方式 | 结果 |
| --- | --- | --- |
| 夹具用户 823/824/825/826 | admin 调 `POST /user/delete`（逻辑删除） | 4/4 `code=0`，活跃残留 0 |
| 夹具活动 396 | host1 调 `POST /activity/delete`（逻辑删除） | `code=0`，活跃残留 0 |
| 夹具活动 397 | host1 在 T-RBAC-03 调 `POST /activity/delete` | `code=0`，活跃残留 0 |
| 夹具通知（userId 823/824/825/826） | 带主键 + 条件 `UPDATE notification SET deleteTime=NOW()` | affected=2，活跃残留 0 |
| 首轮失败脚本残留用户 821/822 | 带主键 + 前缀条件逻辑删除（§9 DV-RBAC-02） | affected=2，活跃残留 0 |
| Redis DB2 | 停 jar 后 `flushdb`（DB2 仅 token/会话临时键） | 19 → 0 |
| 临时脚本/登录临时文件 | 删除 `%TEMP%\rbac-t*.ps1`、登录请求/响应临时文件 | 残留 0 |
| 凭据复扫 | 扫描 `target/rbac-*`：`12345678` 0 命中；`loginToken` 仅命中 `api-docs.json`（Swagger 字段名）与测试类名 `loginTokenManagerTest`，非凭据值 | 通过 |

---

## §8 合规检索

- `git status --short`：仅本轮预期文件（新增 4 主代码 + 4 测试类 + 1 task 文档；修改 22 主代码 + 1 既有测试 + 4 前端 + `sql/create_table.sql` 注释；删除 `AuthCheck.java`/`AuthInterceptor.java`）。
- 受保护文件零 diff：`pom.xml`、`application*.yml`、`MainApplication.java`、`ErrorCode.java`、`GlobalExceptionHandler.java`、`LoginTokenInterceptor.java`、`OperationLogAspect.java`、`OperationTypeEnum.java`、`caspUniapp/src/utils/auth.ts`、`stores/user.ts`、`utils/notify.ts`、`App.vue`、`api/generated/**`。
- `src/main/java` 中 `AuthCheck`/`AuthInterceptor` 代码引用 0 处；仅 `LoginTokenInterceptor.java:17` 历史注释提及（该文件按 plan §5 明确不改，DV-RBAC-04）。
- 未执行 `sql/create_table.sql`、无 DDL、无物理 `DELETE`/`TRUNCATE`、未 `git commit`。
- 端口/进程：8111 已停止并释放；8101 无监听（未被触碰）；MySQL 3306、Redis 6379 存活；Redis DB2=0。

---

## §9 偏差 DV 与风险边界

| 编号 | 现象/证据 → 根因 → 修改 → 回归/边界 |
| --- | --- |
| **DV-RBAC-01** | 全量测试首轮 `WxMiniAuthServiceTest.wt12_baselineUntouchedAndNoResidue` 失败（`notifBefore >= 426` 不成立）→ 根因：v3.10.1 DEMO 重置将 `notification` 基线从 428 改为 22，该断言硬编码旧基线且后端自 CORE 后未重跑全量 → 修改：断言改为 `>= 22` 并注释说明（仅 1 行既有测试订正，偏离 D-10「既有 208 测试不改」）→ 回归：全量 245 用例 0 Fail/0 Err（244 执行 + 1 既有 skip） |
| **DV-RBAC-02** | T-RBAC-03 首轮内联脚本因 PowerShell 自动变量 `$args` 冲突导致响应解析失败（请求实际已发送，遗留夹具用户 821/822）→ 根因：脚本问题，非产品代码 → 修改：脚本改用 `$cargs` + 临时响应文件；821/822 已带主键+前缀条件逻辑删除（affected=2）；重跑 T-RBAC-03 全部通过 |
| **DV-RBAC-03** | 前端 `type-check` 首轮报 `http.ts` 窄化错误（`body.code` 可能 undefined）→ 根因：将状态判断抽为布尔变量后 TS 无法对 `body.code` 窄化 → 修改：`acceptedStatus` 保留内联 `!body \|\| typeof body.code !== 'number'` 判断 → 回归：`type-check` EXIT=0、双端 build EXIT=0 |
| **DV-RBAC-04** | `LoginTokenInterceptor.java:17` 注释仍提及 `@AuthCheck` → 根因：plan §5 明确不改该文件，注释为历史描述 → 不修改，运行时零引用；已在 §8 说明 |
| **DV-RBAC-05（环境观察）** | ① plan 记录 8101 被 IDE `MainApplication`（PID 51868）占用；本轮实测 8101 无监听（IDE 实例已停），取证仍按 D-0 使用 8111；② 本轮开始时本机 Redis 6379 未运行，按仓库既有方式以 `C:\Users\joel\redis\bin\redis.windows.conf` 后台启动后完成测试/取证，结束时保持存活、DB2=0；③ 未执行 H5 浏览器实测（无运行新代码的 8101 实例），由 `type-check` + 双端构建 + 静态检查 + 后端 HTTP 取证承担（D-9 允许边界） |
| **TD-RBAC-01（技术债）** | `/user/update` 携带 `userRole` 时，`@OperationLog` 切面会写 1 条通用「管理员更新用户」日志，Service 再写 1 条「角色变更：…」专用日志（同一 `operation_log` 表，共 2 行）→ 影响：审计表存在通用+专用两条记录；可通过 `description LIKE '角色变更：%'` 或 `module='user'` 区分；后续如需去重可另立阶段评审 |

---

## §10 对下一阶段交接

1. 角色体系已统一：`UserRoleEnum` 四值 `user/host/admin/ban`，角色写入口唯一为 `UserService.updateUserRole`（`/user/update` 带角色、`/user/ban` 均委托），新增角色调整请复用该入口以保持 CAS + 日志 + token 吊销一致。
2. 端点权限由 `RoleAccessPolicyRegistry` 集中管理：**新增任何 `@RequestMapping` 端点必须同步登记白名单**，否则中间件 fail-closed 403，且 `RoleAccessRegistryCoverageTest.C01` 会失败（会暴露遗漏）。
3. 无权限响应契约：角色不足/封禁/非法角色 → **HTTP 403 + `{code:40300}`**；匿名 → HTTP 200 + `40100`；`ErrorCode.NO_AUTH_ERROR(40101)` 仅保留常量不再由后端产生，前端 `http.ts` 已兼容 403/401 业务信封。
4. 活动上下架：`POST /activity/shelf`（HOST 策略 + Service `checkOwnerOrAdmin`），下架 1→5（提交后通知有效报名人）、上架 5→0 待审核（保留历史审核痕迹，需 admin 审核 0→1 后公开）；非法状态 `40311`。
5. 存量数据：id=8/9 已为 `host`；`2023010101` 等学生仍为 `user`；后续如需新增发起人，由 admin 调 `/user/update` 授权（自动写角色变更日志）。
6. 待办边界：H5 端管理页尚未提供上下架/审核按钮 UI（D-9 明确本轮不做）；`sql/create_table.sql` 注释已同步但**未执行**，新环境建库请以该文件为准（`userRole` 注释含 host）。
7. 发布/部署无新增环境变量、无新增依赖、无 DDL；继续遵守零物理删除与「禁止停止 MySQL/Redis」。

---

## §11 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 备份与基线 | `target/rbac-backup/casp_db-20261227-191923.sql`、`baseline.txt`、`show-create-user.txt` |
| 后端测试日志 | `target/rbac-retest.log`（37/37）、`target/rbac-full-test.log`（245 = 244 + 1 skip）、`target/rbac-package.log` |
| 前端构建日志 | `target/rbac-fe-typecheck.log`、`target/rbac-fe-build-h5.log`、`target/rbac-fe-build-mp.log` |
| jar 启动日志 | `target/rbac-app.log` |
| HTTP 取证 | `target/rbac-http/`（`api-docs.json`、`api-docs-keys.txt`、`T-RBAC-01-anon.txt`、`T-RBAC-02-user.txt`、`T-RBAC-03-host.txt`、`T-RBAC-04-role-change.txt`、`T-RBAC-05-ban.txt`、`T-RBAC-06-cleanup.txt`、`T-RBAC-verify-coverage.txt`、`show-create-user-after.txt`、`fixtures.txt` 及请求/响应 json） |
| 三件套 | [plan](./RBAC-role-permission-11-53-31-plan.md) · [task](./RBAC-role-permission-11-53-31-task.md) · [build](./RBAC-role-permission-11-53-31-build.md) |
