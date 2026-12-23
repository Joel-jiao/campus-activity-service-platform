# SEC-01 用户资料越权与 PII 泄露修复（`/user/get/vo` 视角收敛与最小字段）· 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-01 高优先级漏洞修复**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.1 → **v3.9.2**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-01-user-pii-22-33-12`（plan / task / build 共用，不换时间戳） |
| 落盘目录 | `doc/2026-12-22/`（连字符日期） |
| 编写时间 | 2026-12-22 22-33-12 |
| 入口条件 | P0 缺陷修复补票完成（v3.9.1，HEAD `d438dde`）；65 业务端点；后端全量测试 89（88 执行 + 1 既有 skip）；前端 `type-check` 0 error；工作区仅 1 个未跟踪文件（`当前项目漏洞或缺陷.md` v1.0） |
| 出口门禁 | **G-SEC1-1～6**（见 §1.2），全部本地可证 |
| 本轮交付 | plan → task → build 三件套 + 后端修复与单测 + HTTP 取证 + 根 plan 回写 + 漏洞清单与《前端开发文档》状态回写（**不 commit**，用户本轮未要求提交） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-01 · [P0 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/P0-defects-22-15-22-build.md) §10 |

---

## 0. 提请评审的决策点（用户已明确指令“按文档中的建议顺序，开始修复 SEC-01”，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与测试数据隔离 | 单测与 HTTP 取证需要临时用户/夹具；全量 `mvn test` 会新增通知（既有 DV-F6-02） | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；测试夹具账号前缀 `sec1ut`（单测）、`sec1`（HTTP 取证）并带时间戳；清理仅走 `UserService.removeById`（`@TableLogic`）或 `UPDATE user SET deleteTime=NOW() WHERE id IN (...)`，先 SELECT 计数→UPDATE→残留扫描为 0；物理行保留并记录终态；保护账号 id=1/2/4/5 |
| D-1 | 非本人/非管理员响应口径 | 漏洞文档 §2 SEC-01 建议 ①“非本人/非管理员仅返回 `id/userName/userAvatar/userProfile/userRole`（或打码）” | 保持 `UserVO` 结构与端点不变；非本人且非管理员调用时，仅保留 `id/userName/userAvatar/userProfile/userRole`，`studentNo/userCollege/userClass/userPhone/createTime` 一律置 `null`（不做部分打码，避免残余信息拼接）；前端无页面直调该端点（仅 `src/api/modules/user.ts:44-46` 模块声明），页面不受影响 |
| D-2 | 本人/管理员口径 | 管理员用户管理页使用 `/user/list/page/vo` 展示手机/学号等；本人查看自己应与 `/user/get/login` 一致；`getUserVO(List)` 仅被 admin-only 的 `/user/list/page/vo` 调用 | 新增 `UserService.getUserVO(User user, User viewer)`：`viewer` 为管理员或 `viewer.id == user.id` 时返回完整脱敏 `UserVO`（仍不含 `userPassword`/openid）；`getUserVO(User)` 与 `getUserVO(List)` 语义保持不变（完整脱敏视图，供管理员列表/内部使用） |
| D-3 | 是否收敛为 40310 拒绝 | 漏洞文档建议 ② 为“收敛为本人或管理员，或改为按需最小字段接口”；F6 证据已记录学生 `GET /user/get/vo?id=` 返回 `code=0` | 采用 D-1 最小字段方案而非拒绝访问：消除 PII 横向泄露，同时保留公开资料（姓名/头像/简介）能力，不改变 F6 已登记的 `code=0` 行为；漏洞文档与根 plan 登记 PII 已不可见 |
| D-4 | 手机号落库加密/打码 | 漏洞文档建议 ③“手机号落库加密/打码（可能超本轮，至少输出脱敏）”；零 DDL 红线 + 存量 4 条明文 + 管理端/本人需回显原值 + BCrypt 类不可逆哈希无法回显 | 本轮只做输出侧最小化（D-1）；不改表结构、不迁移存量、不改 `userPhone` 写入逻辑；落库加密/数据脱敏治理登记为遗留加固项（见 §7 与漏洞清单），不阻塞 SEC-01 关闭 |
| D-5 | 接口频控 | 漏洞文档建议 ④“视产品需要增加接口频控” | 本轮不新增 Redis 频控（水平越权与 PII 泄露已由 D-1 消除，且新增频控需产品阈值与独立测试）；登记为后续可选加固，不纳入门禁 |
| D-6 | 验证与文档回写 | 后端测试依赖本机 MySQL/Redis；不 `mvn clean`；不改前端 | 定向 `UserControllerSecurityTest` → 全量 `./mvnw.cmd test` → `package -DskipTests` → dev jar 8101 冷启动 `curl.exe` 取证（匿名/学生查他人/学生查本人/管理员查他人/列表 admin-only/404/40000）；前端零改动，不重跑 build；根 plan 修订号 +1 至 v3.9.2，更新漏洞清单 SEC-01 状态与《前端开发文档》接口鉴权口径 |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 消除 `/user/get/vo` 对任意登录用户按自增 `id` 返回他人未脱敏 PII（`userPhone`、`studentNo`、`userCollege`、`userClass`）的横向越权。
2. 将 `/user/get/vo` 的完整字段可见性收敛为“本人或管理员”，其他登录用户仅得最小公开字段。
3. 停止在控制器内直调带 `@AuthCheck(mustRole=ADMIN)` 的 `getUserById` 形成“内部调用绕过鉴权”的隐性依赖，改为显式解析当前登录用户与目标用户。
4. 补充自动化测试与 HTTP 取证，回写漏洞清单与总纲。

### 1.2 G-SEC1 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC1-1 | 学生 A 查他人：`code=0`，返回 `id/userName/userAvatar/userProfile/userRole`，`studentNo/userCollege/userClass/userPhone/createTime` 全为 `null` | `UserControllerSecurityTest` 用例 T-SEC1-01 + `target/sec1-http/T-SEC1-02-student-other.json` |
| G-SEC1-2 | 学生 A 查本人：返回完整脱敏字段（含学号/学院/班级/手机），与库值一致 | T-SEC1-02 + `T-SEC1-03-student-self.json` |
| G-SEC1-3 | 管理员查他人返回完整脱敏字段；`/user/list/page/vo` 管理员 `code=0` 且含手机/学号，学生 `40101`；`getUserVO(List)` 语义不变 | T-SEC1-03 + `T-SEC1-04-admin-other.json`、`T-SEC1-05-list-vo*.json` |
| G-SEC1-4 | 匿名 `40100`；目标不存在 `40400`；`id<=0` `40000` | T-SEC1-04/05 + `T-SEC1-01-anonymous.json`、`T-SEC1-06-notfound.json`、`T-SEC1-07-badid.json` |
| G-SEC1-5 | 全量测试 0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）；打包成功；jar 冷启动冒烟通过 | `target/sec1-targeted-test.log`、`sec1-full-test.log`、`sec1-package.log`、`sec1-app.log` |
| G-SEC1-6 | 测试/取证临时用户全部逻辑删除且残留 0；Redis 本轮新建键清理；jar 已停且 8101 释放；MySQL/Redis 存活；根 plan v3.9.2、漏洞清单、前端开发文档已回写 | SQL 对账输出、`netstat`、`redis-cli`、grep 说明 |

### 1.3 不在本轮范围

- 不处理 SEC-02～SEC-08、BUS、FUNC 项；不改 `userPhone` 落库形态（D-4）；不新增接口频控（D-5）。
- 不改其他 VO（`SignUpVO`/`CheckInVO`/`CreditVO`/`FeedbackVO` 等管理/属主端点）；不改 `/user/get`（admin-only 实体端点）、`/user/list/page`、`/user/update/my`（SEC-06 另立）。
- 不改前端代码、不重跑 `gen:api`（OpenAPI 字段结构不变）；不新增依赖/错误码/端点；不 commit。

---

## 2. 现状核对结论（2026-12-22 22:33 实测）

- Git：`feature/p0-baseline`，HEAD=`d438dde`（根 plan v3.9.1，工作区 clean，仅未跟踪 `当前项目漏洞或缺陷.md`）。
- 数据基线：`user=4`（id=1 admin / 2 student 2023010101 手机 `13800000000` / 4 r2stu01 / 5 r2stu02）、`activity=2`、`category=5`、`signup/checkin/credit/feedback=0`、`notification=2189`、`operation_log=942`；8101 空闲；MySQL 3306 / Redis 6379 存活。
- 受影响代码实测：
  - [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L193-L217)：`/user/get` 为 `@AuthCheck(mustRole=ADMIN)`；`/user/get/vo` 仅 `@AuthCheck`（登录），方法内直调 `getUserById(id, request)`——同类内部调用不经过 AOP 代理，`@AuthCheck(mustRole=ADMIN)` 未生效，随后 `userService.getUserVO(user)` 返回完整 `UserVO`。
  - [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L329-L345)：`getUserVO(User)` 仅 `BeanUtils.copyProperties`，无脱敏/裁剪；`getUserVO(List)` 逐项复用。
  - [UserVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/UserVO.java#L17-L69)：含 `studentNo/userCollege/userClass/userPhone/createTime`，不含口令与 openid。
  - [AuthInterceptor.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/AuthInterceptor.java#L40-L70)：`@AuthCheck` 通过 `getLoginUser(request)`（token 走 `UserContext`，session 兜底）判登录与角色。
- 调用点核对：`getUserVO(User)` 仅 `UserController:216`（`/user/get/vo`）与 `getUserVO(List)` 仅 `UserController:258`（`/user/list/page/vo`，admin-only）实际调用；`src/main/resources/templates/*.ftl` 为代码生成模板不参与编译运行；`src/test` 无调用；前端 `caspUniapp/src` 仅 `src/api/modules/user.ts:44-46` 定义 `getUserVOById`，无任何页面调用；`pages/mine` 使用登录态 store 中的本人资料。
- 既有证据口径：F6 build §4 记录学生 `GET /user/get/vo?id=<admin>` 返回 `code=0`；本轮改动后仍 `code=0`，但敏感字段不再返回（文档需注明新口径）。

---

## 3. 技术方案

### 3.1 服务层视角化（D-1/D-2）

- [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java)：新增
  `UserVO getUserVO(User user, User viewer);`
  中文 Javadoc 说明：管理员或本人返回完整脱敏字段；其他登录用户仅返回最小公开字段。
- [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java)：
  ```java
  @Override
  public UserVO getUserVO(User user, User viewer) {
      if (user == null) {
          return null;
      }
      UserVO userVO = this.getUserVO(user);
      boolean isSelf = viewer != null && viewer.getId() != null && viewer.getId().equals(user.getId());
      if (!isSelf && !isAdmin(viewer)) {
          // 非本人且非管理员：仅保留公开字段，裁剪学号/学院/班级/手机号/创建时间
          userVO.setStudentNo(null);
          userVO.setUserCollege(null);
          userVO.setUserClass(null);
          userVO.setUserPhone(null);
          userVO.setCreateTime(null);
      }
      return userVO;
  }
  ```
- 保留 `getUserVO(User)`、`getUserVO(List<User>)` 原样（完整脱敏视图），`/user/list/page/vo` 行为不变。

### 3.2 控制器收敛（D-1/D-2/D-3）

- [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L204-L217) `getUserVOById`：
  ```java
  @GetMapping("/get/vo")
  @AuthCheck
  public BaseResponse<UserVO> getUserVOById(long id, HttpServletRequest request) {
      if (id <= 0) {
          throw new BusinessException(ErrorCode.PARAMS_ERROR);
      }
      User loginUser = userService.getLoginUser(request);
      User user = userService.getById(id);
      ThrowUtils.throwIf(user == null, ErrorCode.NOT_FOUND_ERROR);
      return ResultUtils.success(userService.getUserVO(user, loginUser));
  }
  ```
  - 不再内部调用带 admin 注解的 `getUserById`；匿名由 `@AuthCheck` + `getLoginUser` 兜底 `40100`；目标不存在 `40400`；`id<=0` `40000`。
  - `/user/get/vo` 注解仍为 `@AuthCheck`（仅登录），响应 `UserVO` 结构不变。
- [UserVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/UserVO.java#L8-L15) 类注释补充：非本人/非管理员视角下敏感字段为 `null`（仅公开字段有值）。

### 3.3 测试（新增）

- 新增 `src/test/java/com/yupi/springbootinit/controller/UserControllerSecurityTest.java`（`@SpringBootTest`，风格对齐 `OperationLogServiceTest`：`UserContext.set(viewerId)` + `MockHttpServletRequest` + `RequestContextHolder` 绑定，`@AfterEach` 清理）：
  - `T-SEC1-01` 学生查他人：公开字段有值，敏感字段全 `null`；
  - `T-SEC1-02` 学生查本人：完整字段；
  - `T-SEC1-03` 管理员查他人：完整字段；同时断言 `getUserVO(List)` 仍为完整字段；
  - `T-SEC1-04` 目标不存在 → `40400`；
  - `T-SEC1-05` `id<=0` → `40000`；
  - `T-SEC1-06` 未登录（无 `UserContext`/session）→ `40100`（`@AuthCheck` 切面拦截）。
  - 夹具：`userService.save` 创建 `sec1ut` 前缀的查看者/目标用户（含学号/学院/班级/手机），`finally` 中 `userService.removeById(id)` 逻辑删除并断言 `getById(id) == null`；管理员复用种子 id=1。

### 3.4 文档回写（D-6）

- 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)：版本 v3.9.1 → **v3.9.2**；表头、§2.2（`/user/get/vo` 口径）、§2.3（DV 登记）、§2.4（测试数更新）、§7、§8.1、§10、§11、§12 与关联文档加 SEC-01 三件套。
- [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md)：SEC-01 移入 §1 已修复表并更新顶部统计（未关闭 30 → 29：高 1→0、低 14→15 若新增落库加固项，或按实际口径）；§2 删除 SEC-01 行；说明手机号落库加密/频控为遗留加固项。
- [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md#L320)：`GET /user/get/vo` 鉴权/字段口径更新为“登录；本人或管理员返回完整脱敏字段，其他登录用户仅公开字段（敏感字段 null）”。

---

## 4. 改动面

| 文件 | 动作 |
| --- | --- |
| [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java) | 新增 `getUserVO(User, User)` 重载 |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) | 实现视角化裁剪逻辑，保留原两个方法语义 |
| [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java) | `getUserVOById` 改显式取登录用户/目标用户 + 调用 `getUserVO(user, loginUser)` |
| [UserVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/UserVO.java) | 仅补充类注释（行为不变） |
| `src/test/java/com/yupi/springbootinit/controller/UserControllerSecurityTest.java` | 新增 6 个用例（T-SEC1-01～06） |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) / [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) / [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | 文档回写 |
| `doc/2026-12-22/SEC-01-user-pii-22-33-12-{plan,task,build}.md` | 三件套 |

不改：`.ftl` 模板、前端源码、`pom.xml`、`application*.yml`、`sql/*`、控制器签名/路由、其他 Service/VO。

---

## 5. 数据与 SQL 口径

- 零 DDL、零物理删除。单测临时用户通过 `UserService.removeById` 逻辑删除（`deleteTime=NOW()`），前缀 `sec1ut` + `System.nanoTime()` 保证 `uk_userAccount` 唯一。
- HTTP 取证临时用户通过 `/user/register` 注册（前缀 `sec1` + 时间戳），清理用精确 id 的 `UPDATE user SET deleteTime = NOW() WHERE id IN (...)`；管理员夹具通过 `UPDATE user SET userRole='admin' WHERE id=<临时管理员id>` 设置角色，随后同样逻辑删除。
- 清理前后对账：`SELECT COUNT(*) FROM user WHERE deleteTime IS NULL` 回 `4`；`SELECT COUNT(*) FROM user WHERE userAccount LIKE 'sec1%' AND deleteTime IS NULL` 为 `0`；临时账号物理行保留并记录终态。
- 全量 `mvn test` 会产生通知增量（既有 DV-F6-02）：记录轮前/轮后 `notification` 计数与新增 id 区间，按“主键区间 + 时间窗”逻辑删除新增行，残留为 0；`operation_log` 只增不改。
- Redis：dev 使用 DB2；仅清理本轮临时登录产生的 `casp:auth:token:{token}` 与 `casp:wx:sess:idx:{userId}`（通过记录临时用户 id/临时 token 文件删除，不打印 token 字面值）；DB1 不动。

---

## 6. 测试与 HTTP 取证计划

### 6.1 自动化

- 定向：`./mvnw.cmd test -Dtest='UserControllerSecurityTest'`（日志 `target/sec1-targeted-test.log`）。
- 全量：`./mvnw.cmd test`（日志 `target/sec1-full-test.log`），预期 `Tests run: 94, Failures: 0, Errors: 0, Skipped: 1`（89 + 6 新增 - 1 既有 skip 口径按实测记录）。
- 打包：`./mvnw.cmd package -DskipTests`（日志 `target/sec1-package.log`）。

### 6.2 HTTP 取证（dev jar，8101，`target/sec1-http/`）

| 用例 | 请求 | 期望 |
| --- | --- | --- |
| T-SEC1-01 | 匿名 `GET /api/user/get/vo?id=<target>` | `code=40100` |
| T-SEC1-02 | 学生 viewer token `GET /api/user/get/vo?id=<target>` | `code=0`；`userName/userAvatar/userProfile/userRole` 有值；`studentNo/userCollege/userClass/userPhone/createTime` 为 `null` |
| T-SEC1-03 | 学生 viewer token `GET /api/user/get/vo?id=<self>` | `code=0`；含学号/学院/班级/手机原值 |
| T-SEC1-04 | 管理员 token `GET /api/user/get/vo?id=<target>` | `code=0`；含学号/学院/班级/手机原值 |
| T-SEC1-05 | 管理员 token `POST /api/user/list/page/vo`；学生 token 同请求 | admin `code=0` 且记录含手机/学号；学生 `40101` |
| T-SEC1-06 | `GET /api/user/get/vo?id=999999999`（学生 token） | `code=40400` |
| T-SEC1-07 | `GET /api/user/get/vo?id=0`（学生 token） | `code=40000` |

### 6.3 独立验算

- 响应字段用 `python -c`/`node` 或 `jq` 风格脚本核对“公开字段非空 + 敏感字段为 null”，不依赖肉眼看大段 JSON。
- SQL 对账前后计数与残留扫描独立执行。
- grep 核对 `getUserVO(` 调用点与 `getUserById(` 无新增内部调用。

---

## 7. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| 调用方兼容 | 前端无页面调用 `/user/get/vo`；仅 API 模块声明，返回结构不变（敏感字段 null） | 若出现兼容问题，恢复 `UserController.getUserVOById` 单方法调用旧实现（`git diff` 可逆，仅 3 个后端文件） |
| F6 证据口径 | F6 build 记录学生查他人 `code=0`；本轮保持 `code=0` 但字段裁剪，历史证据不重写，在新 build 与漏洞清单说明“敏感字段已不可见” | 文档注明 |
| 遗留加固（不阻塞） | 手机号在 `user` 表明文存储（D-4）；`/user/get/vo` 无频控（D-5）；`/user/get` 实体端点含口令哈希（admin-only，既有） | 登记漏洞清单遗留项，另行立项 |
| 测试数据 | 逻辑删除物理行保留（`sec1ut*`/`sec1*`），不影响未删除查询；`uk_userAccount` 用时间戳避重 | 残留扫描为 0 即达标 |

---

## 8. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='UserControllerSecurityTest' > target/sec1-targeted-test.log 2>&1
./mvnw.cmd test > target/sec1-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec1-package.log 2>&1
# dev jar 启动（8101）后执行 curl.exe 用例并落盘 target/sec1-http/
# 清理：SQL 逻辑删除临时用户/新增通知，DEL 本轮 Redis 键，StopCommand 停 jar，netstat 确认 8101 释放
```

---

## 9. 交接

- 下一阶段：SEC-02（生产 Knife4j 启动期 fail-fast，TD-F6-01）或按漏洞清单中优先级继续。
- 本轮三件套：`./SEC-01-user-pii-22-33-12-plan.md` / `-task.md` / `-build.md`。
