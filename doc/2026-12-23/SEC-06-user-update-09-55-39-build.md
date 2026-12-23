# SEC-06 `/user/update/my` 个人信息字段格式/长度校验 · 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-06 低优先级漏洞加固（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.8 → **v3.9.9**） |
| 主题前缀 | `SEC-06-user-update-09-55-39`（plan / task / build 共用） |
| 完成时间 | 2026-12-23 09-55-39 起 |
| 改动面 | 修改 `UserService.java`、`UserServiceImpl.java`、`UserController.java`；新增 `UserUpdateMyValidationTest`；文档 3 处回写；前端/配置/pom/sql 零改动 |
| 入口基线 | HEAD `de0e5e8` + SEC-05 未提交修复（保留）；本轮新增 SEC-06 改动未 commit |
| 上游 | [SEC-06 plan](./SEC-06-user-update-09-55-39-plan.md) · [SEC-06 task](./SEC-06-user-update-09-55-39-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-06 |

---

## 0. 结论速览（G-SEC6 门禁对照）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-SEC6-1 | 合法全字段 trim 后落库，手机号合法格式通过 | **达成** | `UserUpdateMyValidationTest#testValidUpdateNormalizesAndPersists` + [T-SEC6-01-valid.json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-01-valid.json) |
| G-SEC6-2 | 非法手机号矩阵均 `40000`「手机号格式不正确/不能为空」，库中手机号不变 | **达成** | `testInvalidPhoneRejected`（6 个非法样例）+ [T-SEC6-02-bad-phone.json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-02-bad-phone.json)（`1381234567` → `40000`，库值保持 `13812345678`） |
| G-SEC6-3 | 超长字段（6 字段）均 `40000` 长度提示且不写库；必填空白与 `\r\n\t` 控制字符拒绝 | **达成** | `testOverlongFieldsRejected`（姓名 65/学号 33/学院 65/班级 65/头像 513/简介 513）+ `testBlankAndControlCharsRejected` + [T-SEC6-03-overlong.json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-03-overlong.json)、[T-SEC6-04-control.json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-04-control.json) |
| G-SEC6-4 | 部分更新仅改提供字段；额外 `userRole=admin,userAccount=hacker` 被忽略不提权；匿名 `40100` | **达成** | `testPartialUpdateKeepsOtherFields` + [T-SEC6-05-mass-assignment.json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-05-mass-assignment.json)（role 仍 user、id 不变）、[T-SEC6-06-anon.json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-06-anon.json) |
| G-SEC6-5 | 定向 5/5；全量 0 Fail/0 Err（126=125+1 既有 skip）；package；def jar 冷启动；清理与文档回写 | **达成** | [sec6-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/sec6-targeted-test.log)、[sec6-full-test.log](file:///d:/Code/campus-activity-service-platform/target/sec6-full-test.log)、[sec6-package.log](file:///d:/Code/campus-activity-service-platform/target/sec6-package.log)、[sec6-app.log](file:///d:/Code/campus-activity-service-platform/target/sec6-app.log)（Started 7.938s，ERROR 0）；§6/§7/§8 |

**一句话结论**：`/user/update/my` 已收敛为服务层校验（7 字段长度/手机号正则/控制字符/trim/部分更新），违规统一 `40000` 中文提示且不落库；额外字段无法提权；单测 5/5、HTTP 6/6、全量 126 全绿。

---

## 1. 交付物清单

| 文件 | 变更 |
| --- | --- |
| [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java#L151-L161) | 新增 `boolean updateMyUser(Long userId, UserUpdateMyRequest request)` |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L494-L610) | 新增字段长度常量（64/512/512/32/64/64/20）、`PHONE_PATTERN=^1[3-9]\d{9}$`、`updateMyUser`（校验+trim+仅更新非 null 字段+全 null no-op）、`validateText`/`validatePhone`/`containsControlChar` 辅助 |
| [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L315-L325) | `updateMyUser` 改为取 `loginUser` 后委托 `userService.updateMyUser(loginUser.getId(), request)`，保留 `@OperationLog`；不再在本方法内 `BeanUtils.copyProperties` 直写 |
| [UserUpdateMyValidationTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/UserUpdateMyValidationTest.java) | 新增 5 用例（合法 trim / 非法手机号 / 超长字段 / 空白与控制字符 / 部分更新+no-op），`@AfterEach` 逻辑删除临时用户 |
| [SEC-06 plan](./SEC-06-user-update-09-55-39-plan.md) / [SEC-06 task](./SEC-06-user-update-09-55-39-task.md) / 本文件 | 三件套 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | v3.9.8 → **v3.9.9**（表头、当前阶段、关联文档、§2.2-15、§2.3、§2.4、§7、§10、§11、§12） |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) | v1.8：SEC-06 移入已修复、§2 删除、统计 26→25（低 13→12）、§6 下一项改 SEC-07、§7 附录 |
| [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | v1.5：§5.1 `/user/update/my` 校验口径 + §13 补 SEC-06 项 |

不改：`UserUpdateMyRequest` 字段集合、`ErrorCode`、前端、`pom.xml`、`application*.yml`、`sql/*`、管理员用户接口、其他 Service。

---

## 2. 构建与自动化测试

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 定向测试 | `./mvnw.cmd test -Dtest='UserUpdateMyValidationTest'` | `Tests run: 5, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS` |
| 全量测试 | `./mvnw.cmd test` | `Tests run: 126, Failures: 0, Errors: 0, Skipped: 1`（Skipped 为既有 `CosManagerTest`），`BUILD SUCCESS`；基线 121 + 新增 5 = 126 |
| 打包 | `./mvnw.cmd package -DskipTests` | `BUILD SUCCESS`；jar 134,066,126 B；SHA256 `bf3bcdc600d62239328f1cb8235e678c428011577514f7d6c0b057a756c1c63d` |

未执行 `mvn clean`（保护 `target/` 证据目录）。

---

## 3. 取证环境与夹具

- dev profile，8101；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar --server.port=8101`；`Started MainApplication in 7.938 seconds`，ERROR 0（[sec6-app.log](file:///d:/Code/campus-activity-service-platform/target/sec6-app.log)）。
- 轮前基线：`user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification（未删除）=426（物理 3065）/ operation_log=1037`；Redis DB2=0、DB1=0；8101 空闲。
- HTTP 临时夹具：`/api/user/register` 注册 `sec6u991333` → id 3792，登录 token 仅脚本内存（未打印/未落盘），结束后调用 `/api/user/logout`（code=0）并清 token；脚本与夹具位于 `target/sec6-tmp/`，取证后已删除。

---

## 4. T-SEC6 HTTP 取证结果（6/6 PASS）

原始响应位于 `target/sec6-http/`（6 JSON + [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec6-http/run-summary.txt)）。

| 用例 | 请求（临时用户 3792 token） | 响应/断言 | 证据 |
| --- | --- | --- | --- |
| T-SEC6-01 | 合法全字段（含前后空格；手机号 ` 13812345678 `） | `update code=0`；`/user/get/login` 断言姓名/学号/学院/班级/头像/简介 trim 后一致、手机号 13812345678、`userRole=user` | [json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-01-valid.json) |
| T-SEC6-02 | `userPhone="1381234567"` | `code=40000`「手机号格式不正确」；登录态手机号仍 `13812345678`（未落库） | [json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-02-bad-phone.json) |
| T-SEC6-03 | `userName` 65 字符 / `studentNo` 33 字符 | 均 `code=40000`，提示含「姓名/学号」「长度不能超过」 | [json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-03-overlong.json) |
| T-SEC6-04 | `userName="a\nb"` | `code=40000`「姓名包含非法字符」 | [json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-04-control.json) |
| T-SEC6-05 | 合法姓名 + 额外 `userRole=admin,userAccount=hacker` | `code=0`；登录态 `userRole=user`、id 仍 3792（额外字段被忽略不提权） | [json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-05-mass-assignment.json) |
| T-SEC6-06 | 匿名同请求 | `code=40100` | [json](file:///d:/Code/campus-activity-service-platform/target/sec6-http/T-SEC6-06-anon.json) |

---

## 5. 独立验算

1. **单测直接查库**：`UserUpdateMyValidationTest` 对 `userService.getById(userId)` 断言 trim 后值、非法请求后字段保持原值、部分更新未提供字段不被覆盖、全 null no-op 不改变值；`@AfterEach` 断言 `getById(userId)==null`（逻辑删除生效）。
2. **HTTP 脚本断言**：Python 对 6 组用例校验 `code`、message 关键字、`/user/get/login` 字段值、role 不变、匿名 40100；仅保存更新接口响应/断言对象，不保存完整登录响应与 token；证据扫描 `loginToken`/口令/手机号字面值均 0 命中（摘要仅含 `trimmed_fields_ok` 布尔）。
3. **兼容既有测试**：`OperationLogServiceTest#testRequestParamMasksPasswordAndPhone` 使用 `userName="R7-UT-手机掩码"`、`userPhone="13800001234"` 合法输入，通过新校验且日志仍掩码手机号；全量 126 通过。
4. **SQL 对账**：见 §6；清理后 `sec6%` 未删除用户 0、通知区间残留 0。

---

## 6. 一致性与 SQL 对账

| 时点 | `user`（未删除） | `notification` 物理 / 未删除 | `operation_log` | Redis DB2 / DB1 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 轮前基线 | 4 | 3065 / 426 | 1037 | 0 / 0 | 入口状态（含 SEC-05 未提交代码，DB 未变） |
| 定向测试后 | 4 | 3065 / 426 | 1037 | 0 / 0 | 临时用户逻辑删除，无切面日志 |
| 全量测试后 | 4 | 3211 / 546 | 1046 | 0 / 0 | 新增通知 id 3066–3211（146 物理 / 120 未删除）；日志 +9 只增 |
| HTTP 取证后 | 5（3792） | 3211 / 546 | 1056 | 0 / 0 | 注册/登录/登出 + 7 次 update/my（2 成功 + 4 失败 + 1 匿名）共 +10 审计；logout 已吊销 token |
| 清理后终态 | **4** | 3211 / **426** | 1056（只增，保留） | **0 / 0** | 临时用户 1 行逻辑删除；通知区间 120 行逻辑删除；Redis 0/0 |

其他表终态：`activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0`；`sec6%` 未删除用户 0；8101 无 LISTENING；MySQL 3306 / Redis 6379 存活。

---

## 7. 数据清理记录

| 对象 | 清理前 | 操作 | 影响行数 | 残留扫描 |
| --- | --- | --- | --- | --- |
| HTTP 临时用户 id 3792（`sec6u991333`） | 1 未删除 | `UPDATE user SET deleteTime=NOW() WHERE id IN (3792) AND deleteTime IS NULL` | 1 | `userAccount LIKE 'sec6%' AND deleteTime IS NULL` = **0**；未删除用户=4 |
| 全量测试新增通知 id 3066–3211（createTime 09:57–10:03 窗口） | 未删除 120（物理 146） | `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN 3066 AND 3211 AND deleteTime IS NULL AND createTime BETWEEN '2026-12-23 09:57:00' AND '2026-12-23 10:03:00'` | 120 | 区间 `deleteTime IS NULL` = **0**；未删除通知=426 |
| Redis 临时键 | 0（logout 已清 token/idx） | `DEL casp:wx:sess:idx:3792`（防御性） | 0 | `DBSIZE` DB2=0、DB1=0 |
| 临时脚本/夹具 | `target/sec6-tmp/run_sec6_http.py`、`fixtures.json` | DeleteFile + rmdir | 2 | `target/sec6-tmp` 不存在 |
| jar 进程 | 1（PID 15192，8101） | StopCommand | 1 | `netstat` 8101 无 LISTENING；MySQL/Redis 存活 |

物理行均保留（逻辑删除）；未执行 `DELETE/TRUNCATE`/DDL，未执行 `sql/create_table.sql`；单测临时用户同样逻辑删除；`signup/checkin/credit/feedback` 保持 0。

---

## 8. 合规检索与文档回写

- 未改前端、`pom.xml`、`application*.yml`、`sql/*`、`ErrorCode`、`UserUpdateMyRequest` 字段集合、管理员用户接口。
- 证据无 token/口令/真实手机：`target/sec6-http/` 仅保存 update/my 响应与断言摘要（手机号仅布尔断言，不保存完整登录响应/token）；脚本与夹具已删除。
- 未执行 `git commit`（用户未要求）；工作区含 SEC-05 + SEC-06 未提交改动。
- 文档回写：
  - 漏洞清单 v1.7→**v1.8**：SEC-06 从 §2 移入 §1 已修复，§2 删除；统计未关闭 **26→25**（高 0 / 中 3 / 低 **13→12** / 发布前置 10）；§6 下一代码项改 **SEC-07**；§7 附录补 SEC-06 证据。
  - 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.8→**v3.9.9**：表头、当前阶段、关联文档、§2.2-15、§2.3、§2.4 SEC-06 终态、§7 风险行、§10 看板、§11 第 17 条、§12 变更记录。
  - 《前端开发文档》v1.4→**v1.5**：§5.1 `/user/update/my` 行与 §13 补 SEC-06 字段校验口径（前端零改动）。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处置与回归 |
| --- | --- | --- | --- |
| — | 本轮无实现/口径偏差；定向 5/5、全量 126 全绿 | — | — |

**设计边界（非缺陷）**：

1. **严格空白规则**：字段非 `null` 时 `userName`/`studentNo`/`userPhone` 不允许空串（防误清空身份/联系方式）；`userAvatar`/`userProfile`/`userCollege`/`userClass` 允许显式空串清空；`null` 一律表示不更新。前端当前不调用该端点，如需允许清空姓名/学号/手机号可后续单独调整。
2. **控制字符拒绝**：所有字段在 trim 前拒绝 `<0x20`/`0x7F`（含 `\r\n\t`）；若后续需要多行简介需另行放宽。
3. **管理员接口不在范围**：`/user/add`、`/user/update` 本轮未加校验（仅管理员可用），如需统一校验另立。
4. `userPhone` 仍明文落库（SEC-09 遗留）与输出侧最小化（SEC-01 已关闭）维持现状。

---

## 10. 对下一阶段交接

- **已完成**：SEC-01～SEC-06 全部关闭；P0 级已收口并推送；SEC-05/SEC-06 改动未 commit（保留工作区）。
- **下一代码项**：漏洞清单 §2 **SEC-07**（上传文件头魔数校验）→ **SEC-08**（默认配置口令/日志）→ **SEC-09**（手机号落库/频控）；发布前置 FUNC-01～10 另行推进。
- **环境终态**：分支 `feature/p0-baseline` HEAD `de0e5e8`（与 `origin/feature/p0-baseline` 同步）；工作区含 SEC-05+SEC-06 未提交改动；8101 空闲；MySQL 3306 / Redis 6379 存活（Redis `save ""`、DB1/DB2=0）；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log=1056`（只增）。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-23/SEC-06-user-update-09-55-39-{plan,task,build}.md` |
| 自动化日志 | `target/sec6-targeted-test.log`、`target/sec6-full-test.log`、`target/sec6-package.log` |
| 启动日志 | `target/sec6-app.log` |
| HTTP 取证 | `target/sec6-http/T-SEC6-01-valid.json`、`T-SEC6-02-bad-phone.json`、`T-SEC6-03-overlong.json`、`T-SEC6-04-control.json`、`T-SEC6-05-mass-assignment.json`、`T-SEC6-06-anon.json`、`run-summary.txt` |
| 源码/单测 | `src/main/java/com/yupi/springbootinit/service/UserService.java`、`service/impl/UserServiceImpl.java`、`controller/UserController.java`；`src/test/java/com/yupi/springbootinit/service/UserUpdateMyValidationTest.java` |
