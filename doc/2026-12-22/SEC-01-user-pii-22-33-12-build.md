# SEC-01 用户资料越权与 PII 泄露修复（`/user/get/vo` 视角收敛与最小字段）· 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-01 高优先级漏洞修复（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.1 → **v3.9.2**） |
| 主题前缀 | `SEC-01-user-pii-22-33-12`（plan / task / build 共用） |
| 完成时间 | 2026-12-22 22-33-12 起 |
| 基线 | `feature/p0-baseline`，入口 HEAD `d438dde`；未 commit（用户本轮未要求提交） |
| 改动面 | 后端 4 个文件修改 + 1 个测试类新增；文档 4 处回写；前端零改动 |
| 上游 | [SEC-01 plan](./SEC-01-user-pii-22-33-12-plan.md) · [SEC-01 task](./SEC-01-user-pii-22-33-12-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-01 |

---

## 0. 结论速览（G-SEC1 门禁对照）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-SEC1-1 | 学生 A 查他人仅公开字段，敏感字段全 `null` | **达成** | `UserControllerSecurityTest#testStudentViewsOtherOnlyPublicFields`（T-SEC1-01）+ [T-SEC1-02-student-other.json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-02-student-other.json) |
| G-SEC1-2 | 学生 A 查本人返回完整脱敏字段 | **达成** | `testStudentViewsSelfWithFullFields`（T-SEC1-02）+ [T-SEC1-03-student-self.json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-03-student-self.json) |
| G-SEC1-3 | 管理员查他人完整；列表 admin 完整、学生 `40101`；`getUserVO(List)` 语义不变 | **达成** | `testAdminViewsOtherWithFullFields`（T-SEC1-03）+ [T-SEC1-04-admin-other.json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-04-admin-other.json)、[T-SEC1-05-list-vo-admin.json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-05-list-vo-admin.json)、[T-SEC1-05-list-vo-student.json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-05-list-vo-student.json) |
| G-SEC1-4 | 匿名 `40100`；不存在 `40400`；`id<=0` `40000` | **达成** | `testAnonymousRejected` / `testNotFoundTargetRejected` / `testInvalidIdRejected` + [T-SEC1-01-anonymous.json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-01-anonymous.json)、[T-SEC1-06-notfound.json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-06-notfound.json)、[T-SEC1-07-badid.json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-07-badid.json) |
| G-SEC1-5 | 全量测试 0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）；打包成功；jar 冷启动通过 | **达成** | [sec1-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/sec1-targeted-test.log)（6/6）、[sec1-full-test.log](file:///d:/Code/campus-activity-service-platform/target/sec1-full-test.log)（Tests run: 95, Failures: 0, Errors: 0, Skipped: 1）、[sec1-package.log](file:///d:/Code/campus-activity-service-platform/target/sec1-package.log)、[sec1-app.log](file:///d:/Code/campus-activity-service-platform/target/sec1-app.log)（Started 6.019s，ERROR 0） |
| G-SEC1-6 | 数据逻辑清理残留 0；Redis 清理；jar 已停；根 plan v3.9.2 与漏洞清单/前端文档回写 | **达成** | §6/§7 对账输出、8101 无 LISTENING、DB2/DB1=0/0、文档回写 |

**一句话结论**：`/user/get/vo` 已收敛为“本人/管理员完整脱敏、其他登录用户仅 `id/userName/userAvatar/userProfile/userRole`”，学生查他人响应中学号/学院/班级/手机/创建时间均为 `null`，水平越权 PII 泄露关闭；手机号落库加密与接口频控按 D-4/D-5 登记为遗留加固项。

---

## 1. 交付物清单

| 文件 | 变更 |
| --- | --- |
| [UserService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/UserService.java#L106-L115) | 新增 `UserVO getUserVO(User user, User viewer)` |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L339-L355) | 实现视角化裁剪：非本人且非管理员置空 `studentNo/userCollege/userClass/userPhone/createTime`；原 `getUserVO(User)`/`getUserVO(List)` 保持不变 |
| [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L204-L223) | `getUserVOById` 改为显式校验 `id>0`、`getLoginUser(request)` 取调用者、`getById(id)` 取目标（不存在 `40400`）、调用 `getUserVO(user, loginUser)`；移除对 `getUserById` 的内部调用 |
| [UserVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/UserVO.java#L8-L15) | 仅补充类注释（行为不变） |
| [UserControllerSecurityTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/controller/UserControllerSecurityTest.java) | 新增 6 个用例（T-SEC1-01～06），夹具 `sec1ut` 前缀 + `@AfterEach` 逻辑删除断言 |
| [SEC-01 plan](./SEC-01-user-pii-22-33-12-plan.md) / [SEC-01 task](./SEC-01-user-pii-22-33-12-task.md) / 本文件 | 三件套 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | v3.9.1 → v3.9.2 回写 |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) | SEC-01 关闭并更新统计/遗留项 |
| [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | `GET /user/get/vo` 鉴权与字段口径更新 |

---

## 2. 构建与自动化测试

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 定向测试 | `./mvnw.cmd test -Dtest='UserControllerSecurityTest'` | `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 17.917 s`，`BUILD SUCCESS` |
| 全量测试 | `./mvnw.cmd test` | `Tests run: 95, Failures: 0, Errors: 0, Skipped: 1`（Skipped 为既有 `CosManagerTest`），`BUILD SUCCESS`；基线 89 + 新增 6 = 95 |
| 打包 | `./mvnw.cmd package -DskipTests` | `BUILD SUCCESS`；`target/springboot-init-0.0.1-SNAPSHOT.jar` 134,059,488 B；SHA256 `62ce1dd2140d5d789150bc225383287d7ed60b40a80ac13b05242f3b77cdb99d` |

未执行 `mvn clean`（保护 `target/` 证据目录）。

---

## 3. 取证环境与夹具

- 环境：dev profile，端口 8101，context-path `/api`；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar --server.port=8101`；`Tomcat started on port(s): 8101`、`Started MainApplication in 6.019 seconds`（[sec1-app.log](file:///d:/Code/campus-activity-service-platform/target/sec1-app.log)，ERROR 行数 0）。
- 轮前基线：MySQL `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification（未删除）=426（物理 2189）/ operation_log=942`；Redis DB2=0、DB1=0；8101 空闲。
- HTTP 临时夹具（`/api/user/register` 注册，SQL 补充学号/学院/班级/手机；管理员夹具 SQL 设 `userRole='admin'`）：
  - `sec1target<后缀>` → id 2711（目标用户，手机 `13900001111`）
  - `sec1view<后缀>` → id 2712（学生调用者，手机 `13900002222`）
  - `sec1adm<后缀>` → id 2713（管理员调用者，手机 `13900003333`）
- 口令与 token 仅存在于内存与临时脚本运行期；未写入任何证据文档；临时脚本与夹具映射文件已删除。

---

## 4. T-SEC1 HTTP 取证结果（8/8 PASS）

原始响应位于 `target/sec1-http/`，汇总见 [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec1-http/run-summary.txt)。

| 用例 | 请求 | 响应 `code` | 关键断言 | 证据 |
| --- | --- | --- | --- | --- |
| T-SEC1-01 | 匿名 `GET /api/user/get/vo?id=2711` | `40100` | 未登录拒绝 | [json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-01-anonymous.json) |
| T-SEC1-02 | 学生 2712 `GET /api/user/get/vo?id=2711` | `0` | `id=2711`、`userName/userAvatar/userProfile/userRole` 有值；`studentNo/userCollege/userClass/userPhone/createTime` 均为 `null` | [json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-02-student-other.json) |
| T-SEC1-03 | 学生 2712 `GET /api/user/get/vo?id=2712` | `0` | 本人完整字段：学号/学院/班级/手机/创建时间非空且与夹具一致 | [json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-03-student-self.json) |
| T-SEC1-04 | 管理员 2713 `GET /api/user/get/vo?id=2711` | `0` | 管理员完整字段：学号/学院/班级/手机/创建时间非空 | [json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-04-admin-other.json) |
| T-SEC1-05a | 管理员 `POST /api/user/list/page/vo` | `0` | 列表含 id 2711 且 `userPhone=13900001111`、`studentNo=SEC1T<后缀>`（列表语义未变） | [json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-05-list-vo-admin.json) |
| T-SEC1-05b | 学生 `POST /api/user/list/page/vo` | `40101` | 管理端列表仍拒绝学生 | [json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-05-list-vo-student.json) |
| T-SEC1-06 | 学生 `GET /api/user/get/vo?id=999999999` | `40400` | 目标不存在 | [json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-06-notfound.json) |
| T-SEC1-07 | 学生 `GET /api/user/get/vo?id=0` | `40000` | 非法 id | [json](file:///d:/Code/campus-activity-service-platform/target/sec1-http/T-SEC1-07-badid.json) |

T-SEC1-02 响应关键片段：

```json
{
  "code": 0,
  "data": {
    "id": "2711",
    "userName": "SEC1TargetUser",
    "userAvatar": "https://example.com/target.png",
    "userProfile": "SEC1 target profile",
    "userRole": "user",
    "studentNo": null,
    "userCollege": null,
    "userClass": null,
    "userPhone": null,
    "createTime": null
  },
  "message": "ok"
}
```

---

## 5. 独立验算

1. **字段断言脚本**：Python 取证脚本对 T-SEC1-02/03/04/05 逐字段比对夹具值（公开非空、敏感全 `null`；本人/管理员敏感值与库一致），输出 `SUMMARY total=8 passed=8 failed=0`（见 `run-summary.txt`），非人工目测。
2. **单测独立覆盖**：`UserControllerSecurityTest` 直接在 Spring 上下文调用控制器代理（经 `@AuthCheck` 切面）+ 真实 MySQL 夹具，覆盖同一组行为；`assertNull(userService.getById(userId))` 断言逻辑删除生效。
3. **调用点核对**：`grep getUserVO(` 结果——主代码仅 `UserController:216`（改后为 `getUserVO(user, loginUser)`）与 `UserController:258`（admin-only 列表，`getUserVO(List)`）；`.ftl` 模板不参与编译；前端无页面调用。
4. **SQL 对账**：清理前后计数见 §6/§7，最终未删除计数回到基线 `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426`。

---

## 6. 一致性与 SQL 对账

| 时点 | `user`（未删除） | `notification`（未删除） | `operation_log` | Redis DB2 / DB1 |
| --- | --- | --- | --- | --- |
| 轮前基线 | 4 | 426（物理 2189） | 942 | 0 / 0 |
| 定向测试后 | 4（`sec1ut` 残留 0） | 426（物理 2189） | 942 | 0 / 0 |
| 全量测试后 | 4 | 546（物理 2335；新增 id 2190–2335 共 146，其中 120 未删除） | 951（+9，只增） | 0 / 0 |
| HTTP 取证后 | 7（临时 2711/2712/2713） | 546 | 957（+6 注册/登录审计，只增） | 6 / 0（3 token + 3 idx） |
| 清理后终态 | **4**（`sec1%` 残留 0） | **426**（区间残留 0） | 957（只增，保留） | **0 / 0** |

- `notification` 新增行时间窗：`2026-12-22 22:37:31` ～ `2026-12-22 22:38:04`，主键区间 `2190–2335`（既有 DV-F6-02 测试副作用）。
- `operation_log` 只追加不删除（R7 D-8），本轮全量测试 + HTTP 注册/登录共增 15 行，保留。

---

## 7. 数据清理记录

| 对象 | 清理前 | 操作 | 影响行数 | 残留扫描 |
| --- | --- | --- | --- | --- |
| 测试夹具用户 `sec1ut*` | 6 个用例夹具（`@AfterEach`） | `UserService.removeById`（`deleteTime=NOW()`） | 每次用例即清 | `userAccount LIKE 'sec1ut%' AND deleteTime IS NULL` = **0** |
| HTTP 临时用户 id 2711/2712/2713 | 3 | `UPDATE user SET deleteTime=NOW() WHERE id IN (2711,2712,2713) AND deleteTime IS NULL` | 3 | `userAccount LIKE 'sec1%' AND deleteTime IS NULL` = **0**；未删除用户=4 |
| 全量测试新增通知 id 2190–2335 | 未删除 120（物理 146） | `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN 2190 AND 2335 AND deleteTime IS NULL AND createTime BETWEEN '2026-12-22 22:37:30' AND '2026-12-22 22:38:10'` | 120 | 区间 `deleteTime IS NULL` = **0**；未删除通知=426 |
| Redis DB2 本轮登录键 | 6（`casp:auth:token:*` 3 + `casp:wx:sess:idx:2711/2712/2713` 3） | 按前缀/精确键 `DEL`（未打印 token 值） | 6 | `DBSIZE` DB2=0、DB1=0 |
| 临时脚本/夹具文件 | `target/sec1-tmp/run_sec1_http.py`、`fixtures.json` | DeleteFile + 删除空目录 | 2 | 目录不存在 |
| jar 进程 | 1（PID 20524，8101） | StopCommand | 1 | `netstat` 8101 无 LISTENING（仅 TIME_WAIT）；MySQL 3306 / Redis 6379 存活 |

物理行均保留（逻辑删除），未执行任何 `DELETE`/`TRUNCATE`/DDL，未执行 `sql/create_table.sql`。

---

## 8. 合规检索

- 未新增/修改依赖（`pom.xml` 未改）、未改 `application*.yml`、`sql/*`、启动类、拦截器。
- 未改前端代码，未重跑 `gen:api`（`UserVO` 字段集合不变，仅运行期值为 `null`）。
- 未新增端点/错误码；`/user/get/vo` 路由与 `@AuthCheck` 注解保持。
- 敏感信息扫描：`target/sec1-http/`、`target/sec1-app.log`、`target/sec1-targeted-test.log` 无 `casp:auth:token`/`loginToken`/`X-Login-Token` 命中；全量测试日志中的 32 位十六进制仅为既有测试数据的哈希串（已脱敏核对），非登录 token。
- 未执行 `git commit`（用户未要求）；工作区改动仅为 4 个后端源码 + 1 个测试 + 三件套 + 3 份文档回写。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处置 |
| --- | --- | --- | --- |
| **DV-SEC1-01** | plan §6.1 预期全量测试为 94；实测 `Tests run: 95, Failures: 0, Errors: 0, Skipped: 1` | 笔误：基线 89（含 1 skip）+ 新增 6 = 95（94 执行 + 1 skip），非 94 | 以实测 95 为准并在根 plan §2.4 回写；行为无偏差 |

**未纳入本轮的遗留边界（已在漏洞清单登记）**：

1. **手机号落库加密/打码（D-4）**：`user.userPhone` 仍明文存储；零 DDL 红线与存量数据回显需求下本轮不做迁移，输出侧已对非本人/非管理员置 `null`。列为后续加固项（编码 `SEC-09`）。
2. **接口频控（D-5）**：`/user/get/vo` 未加 Redis 频控；PII 泄露已消除，频控作为可选加固（并入 SEC-09 或另立）。
3. **F6 历史证据口径**：F6 build 记录学生 `GET /user/get/vo?id=` 返回 `code=0`；本轮保持 `code=0` 但敏感字段已为 `null`，历史文档不重写，以本 build 与根 plan 变更记录为准。
4. **实体直出端点**：`/user/get`（admin-only）仍返回含 `userPassword` 的实体，本轮不动（既有范围外）；前端禁用该端点。

---

## 10. 对下一阶段交接

- **已完成**：SEC-01（高）关闭；`/user/get/vo` 水平越权 PII 泄露已消除，测试与 HTTP 双证据齐备。
- **下一优先级建议**：漏洞清单 §2 中 **SEC-02（生产 Knife4j 启动期 fail-fast，TD-F6-01）**；其后 SEC-03（git 历史 `dump.rdb`）、SEC-04（用户分页排序白名单）、SEC-05（登录失败限流）、SEC-06（`/user/update/my` 字段校验）、SEC-07（上传魔数）、SEC-08（默认配置口令/日志）。
- **环境终态**：分支 `feature/p0-baseline`（未提交改动待后续决定）；8101 空闲；MySQL 3306 / Redis 6379 存活；DB 回到基线（`operation_log` 957 为只增结果）；Redis DB1/DB2 均 0；根 plan v3.9.2。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-22/SEC-01-user-pii-22-33-12-{plan,task,build}.md` |
| 自动化日志 | `target/sec1-targeted-test.log`、`target/sec1-full-test.log`、`target/sec1-package.log` |
| 启动日志 | `target/sec1-app.log` |
| HTTP 取证 | `target/sec1-http/T-SEC1-01-anonymous.json`、`T-SEC1-02-student-other.json`、`T-SEC1-03-student-self.json`、`T-SEC1-04-admin-other.json`、`T-SEC1-05-list-vo-admin.json`、`T-SEC1-05-list-vo-student.json`、`T-SEC1-06-notfound.json`、`T-SEC1-07-badid.json`、`run-summary.txt` |
| 单测源码 | `src/test/java/com/yupi/springbootinit/controller/UserControllerSecurityTest.java` |
