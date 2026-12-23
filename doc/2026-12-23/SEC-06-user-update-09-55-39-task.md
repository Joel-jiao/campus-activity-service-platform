# SEC-06 `/user/update/my` 个人信息字段格式/长度校验 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-06 低优先级漏洞加固（v3.9.8 → v3.9.9） |
| 主题前缀 | `SEC-06-user-update-09-55-39`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [SEC-06 plan](./SEC-06-user-update-09-55-39-plan.md)（用户当轮明确指令修复 SEC-06，D-0～D-5 默认口径） |
| 出口 | G-SEC6-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除，单测临时用户逻辑删除，HTTP 夹具 `sec6` 前缀+时间戳逻辑清理扫残留，通知区间+时间窗清理扫残留；D-1 服务层校验：`userName` 非 null 必填≤64、`studentNo` 非 null 必填≤32、`userPhone` 非 null 必填≤20 且 `^1[3-9]\d{9}$`、`userAvatar/userProfile/userCollege/userClass` 非 null 时 ≤512/512/64/64（允许空串清空）；所有字段 trim 前拒绝 ISO 控制字符（`<0x20`/`0x7F`）；null=不更新；违规抛 `PARAMS_ERROR(40000)` 中文提示，不新增错误码；D-2 新增 `UserService.updateMyUser(Long, UserUpdateMyRequest)` 并实现于 `UserServiceImpl`，控制器委托；DTO 不变、不接受 id/role/account/password；D-3 单测 5 用例 + HTTP 6 用例（合法 trim/非法手机号/超长/控制字符/额外 userRole 不提权/匿名 40100）；D-4 文档回写漏洞清单 v1.8（SEC-06 关闭、统计 26→25〔低 13→12〕、下一项 SEC-07）、根 plan v3.9.9、前端开发文档 v1.5；前端零改动；不 commit。

---

## 0. 实施顺序

T1 `UserService`/`UserServiceImpl` 增加校验与更新方法 → T2 `UserController.updateMyUser` 委托服务层 → T3 新增 `UserUpdateMyValidationTest` 5 用例 → T4 定向/全量测试与打包 → T5 dev jar 启动 + HTTP 取证 6 用例 → T6 数据逻辑清理/Redis/停 jar/凭据复扫 → T7 写 build/勾选 task/回写根 plan 与漏洞清单与前端开发文档

---

## 1. 任务清单（可勾选）

### T1 服务层校验与更新

- [x] `src/main/java/com/yupi/springbootinit/service/UserService.java`：新增 `boolean updateMyUser(Long userId, UserUpdateMyRequest request);` + 中文 Javadoc
- [x] `src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java`：新增长度常量（64/512/512/32/64/64/20）、`PHONE_PATTERN=^1[3-9]\\d{9}$`、控制字符/文本/手机号校验辅助；实现 `updateMyUser`（`userId` 非法 40000、request null 40000、字段校验并 trim、仅更新非 null 字段、全 null no-op 返回 true、用户不存在 40400、`updateById` 失败 50001）
- [x] 保留 SEC-05 登录限流代码不变

### T2 控制器委托

- [x] `src/main/java/com/yupi/springbootinit/controller/UserController.java`：`updateMyUser` 判空→`getLoginUser`→`userService.updateMyUser(loginUser.getId(), request)`→返回；保留 `@OperationLog`；移除不再使用的局部 BeanUtils 逻辑（保留其他方法所需 import）

### T3 新增单测

- [x] 新增 `src/test/java/com/yupi/springbootinit/service/UserUpdateMyValidationTest.java`（`@SpringBootTest`，`userRegister` 临时用户 + `finally` `removeById`）：合法全字段 trim 落库；非法手机号矩阵 40000 且库不变；超长字段矩阵 40000；必填空白与控制字符 40000；部分更新保持其余字段 + 全 null no-op

### T4 自动化验证与打包

- [x] 定向：`./mvnw.cmd test -Dtest='UserUpdateMyValidationTest' > target/sec6-targeted-test.log 2>&1`，预期 5/5
- [x] 全量：`./mvnw.cmd test > target/sec6-full-test.log 2>&1`，0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`），预期 126
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec6-package.log 2>&1`，记录 jar 字节/SHA256

### T5 HTTP 取证（dev jar，8101）

- [x] 启动 dev jar（`target/sec6-app.log`），等待 Started，确认 8101 LISTENING
- [x] 注册临时用户 `sec6u<ts>`，登录 token 仅内存（不打印/不落盘）
- [x] `T-SEC6-01-valid.json`：合法全字段（含前后空格）→ `code=0`；`/user/get/login` 断言 trim 后值与 `userRole=user`
- [x] `T-SEC6-02-bad-phone.json`：`userPhone="1381234567"` → `40000`「手机号格式不正确」，库值不变
- [x] `T-SEC6-03-overlong.json`：`userName` 65 字符 / `studentNo` 33 字符 → 均 `40000` 长度提示
- [x] `T-SEC6-04-control.json`：`userName="a\nb"` → `40000`「姓名包含非法字符」
- [x] `T-SEC6-05-mass-assignment.json`：合法字段 + 额外 `userRole=admin,userAccount=hacker` → `code=0` 且登录态 role 仍 `user`、账号未变
- [x] `T-SEC6-06-anon.json`：匿名 → `40100`
- [x] `run-summary.txt` 汇总（不保存 token/完整登录响应）

### T6 清理与收尾

- [x] SQL 逻辑清理临时用户（精确 id `UPDATE user SET deleteTime=NOW()`，`sec6%` 残留 0）
- [x] 全量测试新增通知按主键区间 + 时间窗逻辑删除（先 SELECT 计数→UPDATE→残留 0），记录 `notification` 前后与 `operation_log` 只增
- [x] Redis：清理临时 token/idx 键，确认 DB2/DB1=0；MySQL/Redis 存活
- [x] StopCommand 停 jar；`netstat` 确认 8101 无 LISTENING
- [x] 删除 `target/sec6-tmp/` 临时脚本/夹具，复扫证据无 token/口令字面值

### T7 文档回写与汇报

- [x] 写同前缀 `SEC-06-user-update-09-55-39-build.md`（§0–§11、证据索引、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.9（表头/当前阶段/关联文档/§2.2-15/§2.3/§2.4/§7/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.8：SEC-06 移入已修复、§2 删除、统计 26→25（低 13→12）、§6 下一项 SEC-07、§7 附录
- [x] 更新 `doc/2026-12-18/前端开发文档.md` 至 v1.5：§5.1 `/user/update/my` 校验口径、§13 补 SEC-06 项
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
