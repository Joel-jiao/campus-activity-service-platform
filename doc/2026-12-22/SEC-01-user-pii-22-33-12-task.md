# SEC-01 用户资料越权与 PII 泄露修复（`/user/get/vo` 视角收敛与最小字段）· 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-01 高优先级漏洞修复（v3.9.1 → v3.9.2） |
| 主题前缀 | `SEC-01-user-pii-22-33-12`（与 plan/build 共用） |
| 时间 | 2026-12-22 |
| 依据 | [SEC-01 plan](./SEC-01-user-pii-22-33-12-plan.md)（用户当轮明确指令“按文档中的建议顺序，开始修复 SEC-01”，D-0～D-6 默认口径） |
| 出口 | G-SEC1-1～6（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8 / MP 3.5.2；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除，夹具前缀 `sec1ut`/`sec1` + 时间戳，`removeById`/`UPDATE deleteTime` 逻辑清理并扫残留；D-1 非本人非管理员仅返回 `id/userName/userAvatar/userProfile/userRole`，其余敏感字段置 `null`；D-2 本人或管理员返回完整脱敏 `UserVO`，`getUserVO(User/List)` 语义不变；D-3 采用最小字段而非 40310 拒绝，F6 `code=0` 行为保持；D-4 不改手机号落库形态（遗留加固）；D-5 不新增频控；D-6 定向+全量测试、打包、jar 冷启动 HTTP 取证、文档回写 v3.9.2，前端零改动不重跑 build，不 commit。

---

## 0. 实施顺序

T1 服务层视角化 → T2 控制器收敛与注释 → T3 新增安全单测 → T4 定向/全量测试与打包 → T5 dev jar 冷启动 HTTP 取证 → T6 数据逻辑清理/Redis 清理/停 jar/凭据复扫 → T7 写 build/勾选 task/回写根 plan 与漏洞清单与前端开发文档

---

## 1. 任务清单（可勾选）

### T1 服务层视角化

- [x] `src/main/java/com/yupi/springbootinit/service/UserService.java`：新增 `UserVO getUserVO(User user, User viewer)` 并写中文 Javadoc（管理员或本人完整脱敏字段；其他登录用户仅最小公开字段）
- [x] `src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java`：实现 `getUserVO(User user, User viewer)`，非本人且非管理员时将 `studentNo/userCollege/userClass/userPhone/createTime` 置 `null`；保留原 `getUserVO(User)`/`getUserVO(List<User>)` 语义不变

### T2 控制器收敛与注释

- [x] `src/main/java/com/yupi/springbootinit/controller/UserController.java`：`getUserVOById` 改为 `id<=0` 抛 `40000`、`userService.getLoginUser(request)` 取调用者、`userService.getById(id)` 取目标（不存在 `40400`）、调用 `userService.getUserVO(user, loginUser)`；移除对 `getUserById` 的内部调用
- [x] `src/main/java/com/yupi/springbootinit/model/vo/UserVO.java`：仅补充类注释说明非本人/非管理员视角敏感字段为 `null`

### T3 新增安全单测

- [x] 新增 `src/test/java/com/yupi/springbootinit/controller/UserControllerSecurityTest.java`（`@SpringBootTest`，对齐 `OperationLogServiceTest` 的 `UserContext` + `MockHttpServletRequest` + `RequestContextHolder` 模式，`@AfterEach` 清理上下文）
- [x] T-SEC1-01 学生查他人：公开字段有值、敏感字段全 `null`
- [x] T-SEC1-02 学生查本人：完整字段与夹具一致
- [x] T-SEC1-03 管理员查他人：完整字段；`getUserVO(List)` 仍完整
- [x] T-SEC1-04 目标不存在 → `40400`；T-SEC1-05 `id<=0` → `40000`；T-SEC1-06 未登录 → `40100`
- [x] 夹具 `sec1ut` 前缀 + `System.nanoTime()`，`finally` 中 `userService.removeById` 逻辑删除并断言 `getById == null`

### T4 自动化验证与打包

- [x] 定向：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514" && ./mvnw.cmd test -Dtest='UserControllerSecurityTest' > target/sec1-targeted-test.log 2>&1`，记录 Tests run/Failures/Errors/Skipped
- [x] 全量：`./mvnw.cmd test > target/sec1-full-test.log 2>&1`，0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec1-package.log 2>&1`，记录 jar 字节/SHA256

### T5 HTTP 取证（dev jar，8101）

- [x] 后台启动 dev jar（日志 `target/sec1-app.log`），等待 Started，确认 8101 LISTENING
- [x] 注册两个学生夹具（`sec1view*`、`sec1target*`，含学号/学院/班级/手机）与一个管理员夹具（`sec1adm*`，SQL 设 `userRole='admin'`），分别 `/user/login` 取 token（token 仅保存在取证进程内存，不落盘/不打印/不入文档）
- [x] `T-SEC1-01-anonymous.json`：匿名 `GET /api/user/get/vo?id=<target>` → `40100`
- [x] `T-SEC1-02-student-other.json`：学生查 target → `code=0`，公开字段有值，敏感字段 `null`
- [x] `T-SEC1-03-student-self.json`：学生查自己 → 完整字段
- [x] `T-SEC1-04-admin-other.json`：管理员查 target → 完整字段
- [x] `T-SEC1-05-list-vo-admin.json` / `T-SEC1-05-list-vo-student.json`：admin `code=0` 含手机/学号；学生 `40101`
- [x] `T-SEC1-06-notfound.json`：`id=999999999` → `40400`；`T-SEC1-07-badid.json`：`id=0` → `40000`
- [x] 独立验算：用脚本核对字段断言（公开非空/敏感为 null），不依赖肉眼

### T6 清理与收尾

- [x] SQL 对账与逻辑清理：临时用户 `sec1*` 精确 id `UPDATE user SET deleteTime=NOW()`（先 SELECT 计数，记录影响行数，残留扫描 0）；临时管理员角色夹具一并逻辑删除
- [x] 全量测试新增通知按主键区间 + 时间窗逻辑删除（先 SELECT 计数→UPDATE→残留 0），记录 `notification` 前后计数；`operation_log` 只增
- [x] Redis：仅 DEL 本轮临时用户/登录新建的 `casp:auth:token:*` 与 `casp:wx:sess:idx:{userId}` 键（DB2），DB1 不动、打印 DB2 剩余键说明回基线
- [x] `StopCommand` 停 jar；`netstat` 确认 8101 无 LISTENING；MySQL 3306 / Redis 6379 存活
- [x] 删除临时 token/登录响应/含口令请求体文件，复扫 token 字面值 0 命中

### T7 文档回写与汇报

- [x] 写同前缀 `SEC-01-user-pii-22-33-12-build.md`（§0–§11、证据索引、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.2（表头、§2.2、§2.3、§2.4、§7、§8.1、§10、§11、§12 与关联文档）
- [x] 更新 `当前项目漏洞或缺陷.md`：SEC-01 移入已修复表、更新顶部统计与 §2、登记遗留加固项
- [x] 更新 `doc/2026-12-18/前端开发文档.md` `GET /user/get/vo` 鉴权/字段口径与后端观察注记
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
