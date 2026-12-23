# SEC-06 `/user/update/my` 个人信息字段格式/长度校验 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-06 低优先级漏洞加固**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.8 → **v3.9.9**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-06-user-update-09-55-39`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/` |
| 编写时间 | 2026-12-23 09-55-39 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `de0e5e8` + SEC-05 未提交修复（7 项，工作区保留）；后端全量测试 121（120 执行 + 1 既有 skip）；MySQL/Redis 存活，Redis `save ""`、DB1/DB2=0；8101 空闲 |
| 出口门禁 | **G-SEC6-1～5**（见 §1.2） |
| 本轮交付 | plan → task → build 三件套 + 个人信息更新服务化与字段校验 + 单测 + 定向/全量测试/打包 + HTTP 取证 + 漏洞清单/根 plan/前端开发文档回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-06 · SEC-05 见 [SEC-05 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-23/SEC-05-login-limit-09-32-07-build.md) |

---

## 0. 提请评审的决策点（用户已明确指令修复 SEC-06，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与隔离 | 全量 `mvn test` 固定新增约 120 条通知（既有 DV-F6-02）；单测/HTTP 需临时用户与业务更新 | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；单测用 `userService.userRegister` 临时用户（唯一账号）并在 `finally` `removeById` 逻辑删除；HTTP 夹具前缀 `sec6` + 时间戳、精确 id 逻辑删除并扫残留；测试通知按主键区间 + 时间窗逻辑删除并扫残留；Redis 仅清理临时 token/idx；保护账号 id=1/2/4/5 |
| D-1 | 校验规则（字段 × 上限 × 格式） | 表结构列宽：`userName≤64`、`userAvatar≤512`、`userProfile≤512`、`studentNo≤32`、`userCollege≤64`、`userClass≤64`、`userPhone≤20`；现状 `UserController.updateMyUser` 直接 `BeanUtils.copyProperties` 后 `updateById`，无任何校验，超长触发 DB 截断、非法手机号可写入并被 SEC-01 放大 | 服务层统一校验并 trim：① `userName`（当字段非 null 时）必填非空、≤64；② `studentNo`（非 null 时）必填非空、≤32；③ `userPhone`（非 null 时）必填非空、≤20 且匹配 `^1[3-9]\\d{9}$`；④ `userAvatar`/`userProfile`/`userCollege`/`userClass`（非 null 时）≤512/512/64/64，允许空串清空；⑤ 所有字段先拒绝 ISO 控制字符（`<0x20`/`0x7F`，含 `\r\n\t`）再 trim；⑥ 字段为 `null` 表示不更新（保持 MP `updateById` 忽略 null 语义）；违规统一 `BusinessException(ErrorCode.PARAMS_ERROR, "中文提示")`（如「手机号格式不正确」「姓名长度不能超过64」），不新增错误码 |
| D-2 | 实现落点与安全边界 | 现状逻辑全在 Controller；`UserUpdateMyRequest` 已白名单字段（不含 `userRole/userAccount/userPassword`），但无 mass-assignment 测试；`OperationLogServiceTest` 会调用 `userController.updateMyUser`（用户名 + 合法手机号 `13800001234`）需保持兼容 | 新增 `UserService.updateMyUser(Long userId, UserUpdateMyRequest request)` 并在 `UserServiceImpl` 实现校验 + 仅更新非 null 字段（全字段 null 视为 no-op 返回 true、不写库）；`UserController.updateMyUser` 改为取 `loginUser` 后委托服务；DTO 字段集合不变（额外 JSON 字段被忽略，测试验证 `userRole` 不被提权）；保留 `@OperationLog(USER/UPDATE)` 审计（手机号由既有切面掩码） |
| D-3 | 测试与 HTTP 取证 | 需覆盖合法/非法手机号、超长字段、空白与控制字符、部分更新语义、额外字段不提权 | 新增 `UserUpdateMyValidationTest`（`@SpringBootTest`，临时用户 + `finally` 逻辑删除）：① 合法全字段 trim 后落库；② 手机号非法矩阵（少位/多位/非法前缀/含字母/空白）均 `40000` 且不落库；③ 超长字段矩阵（7 字段）均 `40000`；④ 必填空白 + 控制字符拒绝；⑤ 部分更新仅改提供字段（其余保持）。HTTP：临时用户 `sec6u<ts>` 注册/登录/更新合法字段、非法手机号、超长姓名/学号、控制字符、额外 `userRole=admin` 被忽略（`/user/get/login` 断言 role=user）、匿名 `40100`；仅保存更新接口响应（Boolean/错误信封），不落盘 token/完整登录响应 |
| D-4 | 文档回写与范围 | 前端 `mine` 页当前不调用 `/user/update/my`（仅展示资料/上传头像），DTO 字段与《前端开发文档》§6 一致 | 前端零改动；《前端开发文档》v1.5：§5.1 补 `/user/update/my` 字段校验口径、§13 补 SEC-06 条目；漏洞清单 v1.8：SEC-06 移入已修复、§2 删除、统计 26→25（低 13→12）、§6 下一项 SEC-07、§7 附录；根 plan v3.9.9（表头/当前阶段/关联文档/§2.2-15/§2.3/§2.4/§7/§10/§11/§12）；不 commit（SEC-05 与 SEC-06 改动保留工作区） |
| D-5 | 范围边界 | — | 不改前端/生成物、不改 `UserUpdateMyRequest` 字段、不改管理员 `/user/update` 与 `/user/add`（另立）、不改 `pom.xml`/`sql`/其他 Service；不引入 Bean Validation 依赖；不 `mvn clean`；不 commit |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. `/user/update/my` 在服务端对全部可更新字段做长度/格式/控制字符校验并 trim，杜绝超长字段写库与非法手机号入库。
2. 保持字段可选（null 不更新）与既有合法请求兼容；额外请求字段不能提权（DTO 白名单）。
3. 补齐单测、HTTP 证据与文档回写。

### 1.2 G-SEC6 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC6-1 | 合法更新：全部字段 trim 后落库，手机号合法 `^1[3-9]\d{9}$`，返回 true | `UserUpdateMyValidationTest#testValidUpdateNormalizesAndPersists` + HTTP `T-SEC6-01` |
| G-SEC6-2 | 非法手机号（少位/多位/非 1[3-9] 开头/字母/空白）均 `40000` 中文提示「手机号格式不正确」，DB 不落库 | 单测 `testInvalidPhoneRejected` + HTTP `T-SEC6-02` |
| G-SEC6-3 | 超长字段（姓名/学号/学院/班级/头像/简介）均 `40000` 且不写库；必填字段空白与控制字符均拒绝 | 单测 `testOverlongFieldsRejected`/`testBlankAndControlCharsRejected` + HTTP `T-SEC6-03/04` |
| G-SEC6-4 | 部分更新只修改提供字段；额外 `userRole=admin` 字段被忽略不提权；匿名 `40100` | 单测 `testPartialUpdateKeepsOtherFields` + HTTP `T-SEC6-05/06` |
| G-SEC6-5 | 回归与清洁：定向测试全绿；全量测试 0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）；package 成功；临时用户/通知/Redis 键清理残留 0；DB 回基线；8101 释放；MySQL/Redis 存活；漏洞清单 v1.8、根 plan v3.9.9、前端开发文档 v1.5；未 commit | `target/sec6-*.log`、SQL 对账、`redis-cli`、`netstat`、文档链接 |

### 1.3 不在本轮范围

- 不处理 SEC-07～SEC-09、BUS/FUNC；不改管理员用户新增/更新接口（`/user/add`、`/user/update`）；不改登录限流（SEC-05 已交付但未 commit，保持原样）；不改字段语义/新增 DTO 字段/错误码。
- 不改前端、不 `mvn clean`、不停止 MySQL/Redis、不 commit。

---

## 2. 现状核对结论（2026-12-23 09:55 实测）

- Git：HEAD `de0e5e8`（P0 交付），工作区含 SEC-05 未提交改动（7 项：`LoginAttemptManager.java`、2 个测试、`UserServiceImpl`、`application.yml`、`plan.md`、前端文档、漏洞清单、SEC-05 三件套）；本轮在其上修改。
- [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L306-L327)：`/user/update/my` 仅判空、`getLoginUser`、`BeanUtils.copyProperties`、`setId`、`updateById`；无字段校验。
- [UserUpdateMyRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/user/UserUpdateMyRequest.java)：字段 `userName/userAvatar/userProfile/studentNo/userCollege/userClass/userPhone`（不含 role/account/password）。
- DB 列宽（与 `sql/create_table.sql`/真实库核对）：`userName 64`、`userAvatar 512`、`userProfile 512`、`studentNo 32`、`userCollege 64`、`userClass 64`、`userPhone 20`。
- 既有测试：`OperationLogServiceTest#testRequestParamMasksPasswordAndPhone` 调 `userController.updateMyUser`（`userName="R7-UT-手机掩码"`、`userPhone="13800001234"`）→ 新校验需兼容该合法输入；其余测试无 `update/my` 调用。
- 前端：`caspUniapp/src/pages/mine/index.vue` 仅展示 profile/上传头像/刷新，不调用 `/user/update/my`；`src/api/modules/user.ts` 有 `updateMyUser` 声明未被页面使用；DTO 字段结构不变。
- 环境：MySQL 3306、Redis 6379 存活（`save ""`、DB1/DB2=0）；8101 空闲；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1037`。

---

## 3. 技术方案

### 3.1 校验规则（D-1）

| 字段 | 非 null 时规则 | 违规提示（40000） |
| --- | --- | --- |
| `userName` | 拒绝控制字符；trim 后非空且 ≤64 | 「姓名不能为空」「姓名包含非法字符」「姓名长度不能超过64」 |
| `studentNo` | 拒绝控制字符；trim 后非空且 ≤32 | 「学号不能为空」「学号包含非法字符」「学号长度不能超过32」 |
| `userPhone` | 拒绝控制字符；trim 后非空、≤20 且匹配 `^1[3-9]\d{9}$` | 「手机号不能为空」「手机号格式不正确」 |
| `userAvatar` | 拒绝控制字符；trim 后 ≤512（允许空串清空） | 「头像地址包含非法字符」「头像地址长度不能超过512」 |
| `userProfile` | 拒绝控制字符；trim 后 ≤512（允许空串清空） | 「简介包含非法字符」「简介长度不能超过512」 |
| `userCollege` | 拒绝控制字符；trim 后 ≤64（允许空串清空） | 「学院包含非法字符」「学院长度不能超过64」 |
| `userClass` | 拒绝控制字符；trim 后 ≤64（允许空串清空） | 「班级包含非法字符」「班级长度不能超过64」 |

- 控制字符定义：`char < 0x20 || char == 0x7F`（在 trim 之前检查原串，防止用前后换行逃逸）。
- `null` 表示不更新；全部字段 `null` 直接返回 `true` 不写库。
- 所有校验失败抛 `BusinessException(ErrorCode.PARAMS_ERROR, message)`，不新增错误码。

### 3.2 服务化与控制器（D-2）

- `UserService` 新增：`boolean updateMyUser(Long userId, UserUpdateMyRequest request);`
- `UserServiceImpl` 实现：校验 + 组装仅含非 null 字段的 `User`（id 固定为登录用户 id，不接受请求中的 id）+ `updateById`；`getById(userId)` 不存在 → `40400`；日志不打印手机号明文。
- `UserController.updateMyUser`：判空 → `getLoginUser(request)` → `userService.updateMyUser(loginUser.getId(), request)` → 返回 `BaseResponse<Boolean>`；保留 `@OperationLog`。

### 3.3 测试与 HTTP（D-3）

- 单测 `src/test/java/com/yupi/springbootinit/service/UserUpdateMyValidationTest.java`（`@SpringBootTest`，`userRegister` 临时用户，`finally` 逻辑删除）：
  1. 全字段合法 + 前后空白 trim 落库；
  2. 非法手机号矩阵（`1381234567`、`138123456789`、`23812345678`、`1381234567a`、`  `）均 40000「手机号格式不正确/不能为空」，库中手机号不变；
  3. 超长字段矩阵（姓名 65、学号 33、学院 65、班级 65、头像 513、简介 513）均 40000；
  4. 姓名/学号空白、姓名含 `\n`、简介含 `\t` 均 40000；
  5. 部分更新（先写手机+姓名，再仅更新姓名）其余字段保持；全 `null` 返回 true 不改库。
- HTTP 取证（dev jar 8101，`target/sec6-http/`）：临时用户 `sec6u<ts>` 注册/登录：
  1. `T-SEC6-01-valid.json`：合法全字段（含前后空格）→ `code=0`，`/user/get/login` 断言 trim 后值、role=user；
  2. `T-SEC6-02-bad-phone.json`：`userPhone="1381234567"` → `40000`「手机号格式不正确」，库值不变；
  3. `T-SEC6-03-overlong.json`：`userName` 65 字符 → `40000`「姓名长度不能超过64」；`studentNo` 33 字符 → `40000`「学号长度不能超过32」；
  4. `T-SEC6-04-control.json`：`userName="a\nb"` → `40000`「姓名包含非法字符」；
  5. `T-SEC6-05-mass-assignment.json`：合法字段 + 额外 `"userRole":"admin","userAccount":"hacker"` → `code=0` 且 `/user/get/login` 断言 role 仍 `user`、账号未变；
  6. `T-SEC6-06-anon.json`：匿名 → `40100`。
  - 脚本只保存 `/user/update/my` 响应与断言摘要（不落盘 token/完整登录响应）；清理：token 登出/删除、临时用户逻辑删除、Redis 键清零、停 jar。

---

## 4. 改动面

| 文件 | 动作 |
| --- | --- |
| [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java) | 新增 `updateMyUser(Long, UserUpdateMyRequest)` 接口 |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) | 实现字段校验/trim/部分更新；新增长度常量、手机号正则、控制字符校验辅助 |
| [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java) | `updateMyUser` 委托服务层，保留 `@OperationLog` |
| `src/test/java/com/yupi/springbootinit/service/UserUpdateMyValidationTest.java` | 新增 5 用例 |
| `doc/2026-12-23/SEC-06-user-update-09-55-39-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` / `doc/2026-12-18/前端开发文档.md` | 文档回写 |

不改：`UserUpdateMyRequest` 字段集合、`ErrorCode`、前端、`pom.xml`、`application*.yml`、`sql/*`、管理员用户接口、其他 Service。

---

## 5. 数据与 SQL 口径

- 单测临时用户：`userService.userRegister("sec6ut"+nano, pwd, pwd)` → `finally userService.removeById(id)`（逻辑删除）；不产生 `operation_log`（服务直调无切面）。
- HTTP 临时用户：`sec6u<ts>` 注册（`operation_log` +1）、登录/登出（+2）/更新（+若干，只增）；清理按精确 id `UPDATE user SET deleteTime=NOW()`，扫 `sec6%` 未删除=0。
- 全量测试通知增量：记录轮前/轮后计数与主键区间，按区间 + 时间窗逻辑删除并扫残留 0。
- Redis：仅清理 HTTP 临时 token/idx 键（DB2），DB1 不动；不 `FLUSHDB`、不停止 MySQL/Redis；无 DDL、无物理删除。

---

## 6. 测试与取证计划

- 定向：`./mvnw.cmd test -Dtest='UserUpdateMyValidationTest'`（`target/sec6-targeted-test.log`），预期 5/5。
- 全量：`./mvnw.cmd test`（`target/sec6-full-test.log`），预期 `Tests run: 126, Failures: 0, Errors: 0, Skipped: 1`（121 + 5）。
- 打包：`./mvnw.cmd package -DskipTests`（`target/sec6-package.log`）。
- HTTP：`target/sec6-http/T-SEC6-01..06*.json` + `run-summary.txt`（脚本断言 code/message/trim/role）。
- 独立验算：单测直接查库断言字段值与不变性；HTTP 脚本通过 `/get/login` 断言字段与角色；SQL 对账与残留扫描。

---

## 7. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| 既有测试兼容 | `OperationLogServiceTest` 使用 `userName="R7-UT-手机掩码"`（≤64）、`userPhone="13800001234"`（合法）→ 校验通过 | 全量回归确认；若需放宽规则只改 `UserServiceImpl` 校验常量 |
| 严格空白规则 | 显式传 `userName=""`/`studentNo=""`/`userPhone=""` 会被拒绝（防误清空身份/联系方式）；null 仍表示不更新 | 前端当前不调用该端点；如需允许清空可后续单独调整 |
| 控制字符拒绝 | 头像/简介等字段若包含 `\t`/`\n` 会被拒 | 当前无多行编辑场景；提示明确 |
| 部分更新语义 | 仅更新非 null 字段；显式空串可清空头像/简介/学院/班级 | 与历史 `updateById` 覆盖行为基本一致（历史 null 也忽略） |
| 测试副作用 | 全量通知 + HTTP 临时用户/审计只增 | 按 D-0 逻辑删除并扫残留；不改保护账号 1/2/4/5 |

---

## 8. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='UserUpdateMyValidationTest' > target/sec6-targeted-test.log 2>&1
./mvnw.cmd test > target/sec6-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec6-package.log 2>&1
# dev jar 8101 + HTTP 取证（合法/非法手机号/超长/控制字符/额外字段不提权/匿名）→ target/sec6-http/
# SQL 逻辑清理临时用户/测试通知、Redis 清理 token、停 jar、netstat 8101 释放、文档回写
```

---

## 9. 交接

- 下一代码项：**SEC-07**（上传文件头魔数校验）→ **SEC-08**（默认配置口令/日志）→ **SEC-09**（手机号落库/频控）；发布前置 FUNC-01～10 另行推进。
- 本轮三件套：`./SEC-06-user-update-09-55-39-plan.md` / `-task.md` / `-build.md`。
