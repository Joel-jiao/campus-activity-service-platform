# SEC-04 用户分页排序字段白名单与 SQL 排序校验加固 · 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-04 低优先级漏洞加固（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.4 → **v3.9.5**） |
| 主题前缀 | `SEC-04-user-sort-09-07-55`（plan / task / build 共用） |
| 完成时间 | 2026-12-23 09-07-55 起 |
| 基线 | 分支 `feature/p0-baseline`，HEAD `42a7d54`（SEC-03 重写后），工作区含 SEC-01/SEC-02 未提交修复；本轮未 commit |
| 改动面 | `SqlUtils.java`、`UserServiceImpl.java` 修改 + 新增 2 个测试类；文档 3 处回写；前端/yml/pom/sql 零改动 |
| 上游 | [SEC-04 plan](./SEC-04-user-sort-09-07-55-plan.md) · [SEC-04 task](./SEC-04-user-sort-09-07-55-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-04 |

---

## 0. 结论速览（G-SEC4 门禁对照）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-SEC4-1 | `SqlUtils.validSortField` 仅允许 `[A-Za-z0-9_]+`，空白/空格/`\t`/`\n`/`#`/`,`/`=`/括号/引号/分号/注释等全部拒绝 | **达成** | `SqlUtilsTest` 4/4（覆盖 24 个非法样例 + 7 个合法样例） |
| G-SEC4-2 | 用户排序白名单生效；白名单字段升降序正确；非法字符/非白名单列回落 `ORDER BY id ASC`，SQL 不含输入片段 | **达成** | `UserQuerySortTest` 9/9（含旧绕过样例 `userName\t#`、`id desc`、`id,userName`、`userPassword/deleteTime/miniOpenId/userAccount` 等） |
| G-SEC4-3 | HTTP：admin 默认/恶意/`userPassword` 排序均 `code=0` 且 id 升序；`id+descend` 为 id 降序；响应无 `userPassword`；匿名 `40100`、学生 `40101` | **达成** | `target/sec4-http/` 8 文件（7 用例 + [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec4-http/run-summary.txt)）：7/7 PASS |
| G-SEC4-4 | 回归：定向 13/13；全量 0 Fail/0 Err（115=114+1 既有 skip）；package 成功；dev jar 冷启动 HTTP 通过 | **达成** | [sec4-targeted-test.log](file:///d:/Code/campus-activity-service-platform/target/sec4-targeted-test.log)、[sec4-full-test.log](file:///d:/Code/campus-activity-service-platform/target/sec4-full-test.log)、[sec4-package.log](file:///d:/Code/campus-activity-service-platform/target/sec4-package.log)、[sec4-app.log](file:///d:/Code/campus-activity-service-platform/target/sec4-app.log)（Started 6.317s，ERROR 0） |
| G-SEC4-5 | 清洁与回写：临时用户/测试通知逻辑删除残留 0；DB 回基线；Redis 0/0；8101 释放；MySQL/Redis 存活；漏洞清单 v1.4、根 plan v3.9.5、前端开发文档 v1.3；未 commit | **达成** | §6/§7 对账、文档回写见 §8 |

**一句话结论**：`SqlUtils.validSortField` 收紧为 `^[a-zA-Z0-9_]+$`，用户分页查询排序字段走 `{id,userName,studentNo,userRole,createTime,updateTime}` 白名单，非法/非白名单一律回落 `ORDER BY id ASC`；单测 13 项与 HTTP 7 用例双证据通过，全量测试 115 全绿。

---

## 1. 交付物清单

| 文件 | 变更 |
| --- | --- |
| [SqlUtils.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/utils/SqlUtils.java) | 新增 `SORT_FIELD_PATTERN = ^[a-zA-Z0-9_]+$`；`validSortField` 对空白返回 false，否则正则整串匹配；中文 Javadoc 更新 |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L398-L405) | 新增 `SORT_FIELD_WHITELIST = {id,userName,studentNo,userRole,createTime,updateTime}`；`getQueryWrapper` 排序段改为白名单 + 回落 `orderByAsc("id")`；新增 `isAscOrder(String)` 辅助（`ascend`/`asc` 忽略大小写为升序，其余降序） |
| [SqlUtilsTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/utils/SqlUtilsTest.java) | 新增纯单测 4 方法（合法/空白/空格拼接/特殊字符） |
| [UserQuerySortTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/UserQuerySortTest.java) | 新增 9 方法（白名单升降序、恶意字符回落、非白名单字段回落、空值回落、`sortOrder=null` 降序口径） |
| [SEC-04 plan](./SEC-04-user-sort-09-07-55-plan.md) / [SEC-04 task](./SEC-04-user-sort-09-07-55-task.md) / 本文件 | 三件套 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | v3.9.4 → **v3.9.5**（表头、当前阶段、关联文档、§2.2-12、§2.3、§2.4、§7、§10、§11、§12） |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) | v1.4：SEC-04 移入已修复、§2 删除、统计 29→28（低 15→14）、§6 下一项改 SEC-05、§7 附录；SEC-03 残余保留 |
| [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | v1.3：§5 分页排序补白名单/回落说明，§13 补 SEC-04 项 |

不改：前端源码/生成物、`pom.xml`、`application*.yml`、`sql/*`、其他 Service/Controller。

---

## 2. 构建与自动化测试

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 定向测试 | `./mvnw.cmd test -Dtest='SqlUtilsTest,UserQuerySortTest'` | `Tests run: 13, Failures: 0, Errors: 0, Skipped: 0`（SqlUtilsTest 4 + UserQuerySortTest 9），`BUILD SUCCESS` |
| 全量测试 | `./mvnw.cmd test` | `Tests run: 115, Failures: 0, Errors: 0, Skipped: 1`（Skipped 为既有 `CosManagerTest`），`BUILD SUCCESS`；基线 102 + 新增 13 = 115 |
| 打包 | `./mvnw.cmd package -DskipTests` | `BUILD SUCCESS`；jar 134,061,729 B；SHA256 `c8020061d287dff13d908f007f22917079e6f3a2cf0f79916cbafd60efc88c03` |

未执行 `mvn clean`（保护 `target/` 证据目录）。

---

## 3. 取证环境与夹具

- dev profile，端口 8101；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar --server.port=8101`；`Started MainApplication in 6.317 seconds`，日志 ERROR 行数 0（[sec4-app.log](file:///d:/Code/campus-activity-service-platform/target/sec4-app.log)）。
- 轮前基线：MySQL `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification（未删除）=426（物理 2773）/ operation_log=983`；Redis DB2=0、DB1=0；8101 空闲。
- HTTP 临时夹具：`/api/user/register` 注册 `sec4adm988428` → id 3410（SQL 设 `userRole='admin'`、`userName='SEC4Admin'`、`studentNo='SEC4A988428'`）；`sec4stu988428` → id 3411（普通用户）；分别登录获取 token（仅 Python 进程内存，不落盘/不打印/不入证据）。脚本与夹具映射位于 `target/sec4-tmp/`，取证后已删除。

---

## 4. T-SEC4 HTTP 取证结果（7/7 PASS）

原始响应位于 `target/sec4-http/`，汇总见 [run-summary.txt](file:///d:/Code/campus-activity-service-platform/target/sec4-http/run-summary.txt)。

| 用例 | 请求（admin token） | 响应 `code` | id 序列 / 断言 | 证据 |
| --- | --- | --- | --- | --- |
| T-SEC4-01 | `POST /api/user/list/page/vo` 无 sortField | `0` | `[1, 2, 4, 5, 3410, 3411]` 升序 | [json](file:///d:/Code/campus-activity-service-platform/target/sec4-http/T-SEC4-01-default.json) |
| T-SEC4-02 | `sortField="userName\t#"`，`sortOrder="descend"` | `0` | 同默认序列（回落 `id ASC`） | [json](file:///d:/Code/campus-activity-service-platform/target/sec4-http/T-SEC4-02-tab-hash.json) |
| T-SEC4-03 | `sortField="id desc"`，`sortOrder="descend"` | `0` | 同默认序列（回落 `id ASC`） | [json](file:///d:/Code/campus-activity-service-platform/target/sec4-http/T-SEC4-03-space.json) |
| T-SEC4-04 | `sortField="userPassword"`，`sortOrder="descend"` | `0` | 同默认序列；所有记录无 `userPassword` 字段 | [json](file:///d:/Code/campus-activity-service-platform/target/sec4-http/T-SEC4-04-non-whitelist.json) |
| T-SEC4-05 | `sortField="id"`，`sortOrder="descend"` | `0` | `[3411, 3410, 5, 4, 2, 1]` 降序 | [json](file:///d:/Code/campus-activity-service-platform/target/sec4-http/T-SEC4-05-valid-desc.json) |
| T-SEC4-06 | 匿名同请求 | `40100` | 未登录拒绝 | [json](file:///d:/Code/campus-activity-service-platform/target/sec4-http/T-SEC4-06-anon.json) |
| T-SEC4-07 | 学生 3411 token 同请求 | `40101` | 非管理员拒绝 | [json](file:///d:/Code/campus-activity-service-platform/target/sec4-http/T-SEC4-07-student.json) |

---

## 5. 独立验算

1. **单测直接断言 SQL 段**：`UserQuerySortTest` 调用 `userService.getQueryWrapper(request).getSqlSegment()`，对白名单字段断言 `ORDER BY <field> ASC/DESC`；对恶意输入与非白名单列断言 `ORDER BY id ASC` 且 SQL 不含输入片段（`#`、`id desc`、`userPassword` 等）。
2. **`SqlUtilsTest` 边界枚举**：合法 7 项、空白 5 项、空格/控制字符 5 项、特殊字符 15 项，均为独立断言。
3. **HTTP 脚本断言**：Python 对每份响应提取 records 的 id 序列做单调性比较（升序/降序）与字段存在性检查（`userPassword` 不存在），仅输出 code/id/断言结果；没有打印或落盘 token。
4. **调用方影响核对**：`grep validSortField` 确认全部调用方白名单字段（`createTime/id/sort/costTime/signUpTime/...` 等）均为字母数字，符合新字符集；全量 115 用例回归通过。
5. **SQL 对账**：见 §6，清理前后计数与残留扫描独立执行。

---

## 6. 一致性与 SQL 对账

| 时点 | `user`（未删除） | `notification` 物理 / 未删除 | `operation_log` | Redis DB2 / DB1 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 轮前基线 | 4 | 2773 / 426 | 983 | 0 / 0 | 入口状态 |
| 定向测试后 | 4 | 2773 / 426 | 983 | 0 / 0 | 单测不写业务表 |
| 全量测试后 | 4 | 2919 / 546 | 992 | 0 / 0 | 新增通知 id 2774–2919（146 物理 / 120 未删除）；实物日志 +9 只增 |
| HTTP 取证后 | 6（3410/3411） | 2919 / 546 | 996 | 4 / 0 | +2 注册/+2 登录审计；Redis 2 token + 2 idx |
| 清理后终态 | **4** | 2919 / **426** | 996（只增，保留） | **0 / 0** | 临时用户 2 行逻辑删除；通知区间未删除 120 行逻辑删除，残留 0 |

其他表终态：`activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0`；`sec4%` 未删除用户 0；8101 无 LISTENING；MySQL 3306 / Redis 6379 存活。

---

## 7. 数据清理记录

| 对象 | 清理前 | 操作 | 影响行数 | 残留扫描 |
| --- | --- | --- | --- | --- |
| HTTP 临时用户 id 3410/3411（`sec4adm*`/`sec4stu*`） | 2 未删除 | `UPDATE user SET deleteTime=NOW() WHERE id IN (3410,3411) AND deleteTime IS NULL` | 2 | `userAccount LIKE 'sec4%' AND deleteTime IS NULL` = **0**；未删除用户=4 |
| 全量测试新增通知 id 2774–2919（createTime 2026-12-23 09:10–09:14 窗口） | 未删除 120（物理 146） | `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN 2774 AND 2919 AND deleteTime IS NULL AND createTime BETWEEN '2026-12-23 09:10:00' AND '2026-12-23 09:14:30'` | 120 | 区间 `deleteTime IS NULL` = **0**；未删除通知=426 |
| Redis DB2 本轮登录键 | 4（`casp:auth:token:*` 2 + `casp:wx:sess:idx:3410/3411` 2） | 按前缀/精确键 `DEL`（不打印 token 值） | 4 | `DBSIZE` DB2=0、DB1=0 |
| 临时脚本/夹具文件 | `target/sec4-tmp/run_sec4_http.py`、`fixtures.json` | DeleteFile + rmdir | 2 | `target/sec4-tmp` 不存在 |
| jar 进程 | 1（PID 38308，8101） | StopCommand | 1 | `netstat` 8101 无 LISTENING；MySQL/Redis 存活 |

物理行均保留（逻辑删除）；未执行 `DELETE/TRUNCATE`/DDL，未执行 `sql/create_table.sql`；测试/探针未创建其他业务数据（`signup/checkin/credit/feedback` 保持 0）。

---

## 8. 合规检索与文档回写

- 未改前端、`pom.xml`、`application*.yml`、`sql/*`；未新增端点/错误码/依赖；未改其他 Service 排序白名单集合。
- 未执行 `git commit`（用户未要求）；工作区改动仅为本次 `SqlUtils.java`/`UserServiceImpl.java`/2 个测试 + SEC-01/SEC-02 既有未提交改动 + 文档/三件套。
- 证据无 token/口令字面值：`target/sec4-http/` 仅响应 JSON（无 `loginToken`/`userPassword` 字段值）与汇总；临时 token 未落盘。
- 文档回写：
  - 漏洞清单 v1.3→**v1.4**：SEC-04 从 §2 移入 §1 已修复（含 `SqlUtils` 正则 + 用户白名单 + `ORDER BY id ASC` 回落 + 单测 13/HTTP 7/全量 115 证据），§2 删除 SEC-04 行；统计未关闭 **29→28**（高 0 / 中 4 / 低 **15→14** / 发布前置 10；SEC-03 仍保留未关闭待平台清理）；§6 下一代码项改 **SEC-05**；§7 附录补 SEC-04 取证。
  - 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.4→**v3.9.5**：表头、当前阶段、关联文档（SEC-04 三件套）、§2.2-12、§2.3、§2.4 SEC-04 终态、§7 风险行、§10 看板、§11 第 13 条、§12 变更记录。
  - 《前端开发文档》v1.2→**v1.3**：§5 分页请求说明补排序白名单/非法回落，§13 补 SEC-04 修复条目。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处置与回归 |
| --- | --- | --- | --- |
| **DV-SEC4-01** | 定向首跑 `UserQuerySortTest` 5 个回落用例失败（实际 SQL 已正确输出 `ORDER BY id ASC`） | 测试断言对 `sql.toUpperCase()` 后仍匹配混合大小写 `"ORDER BY id ASC"`，属断言写法错误，非实现问题 | 修正断言为直接匹配实际输出大小写；移除无用 `Locale` 导入；定向 13/13、全量 115 全绿 |
| — | 全量测试通知/临时用户副作用 | 既有 DV-F6-02；HTTP 需 admin/student 夹具 | 通知 id 2774–2919 未删除 120 行、临时用户 3410/3411 逻辑删除，残留 0；物理行保留 |

**遗留与边界**：

1. **SEC-03 残余**：GitHub 平台旧 commit/blob/raw 缓存仍待账号方清理（见 [SEC-03 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-23/SEC-03-git-history-08-59-36-build.md) §9），本轮未处理，漏洞清单保持未关闭。
2. **token TTL** 未改（D-4/SEC-03 遗留）。
3. 本轮仅收紧排序字段工具与用户分页白名单；其他 Service 的排序白名单保持不变（仅共享 `SqlUtils` 收紧）。

---

## 10. 对下一阶段交接

- **已完成**：SEC-01、SEC-02、SEC-04 关闭；SEC-03 本地/远端引用已清理、残余平台缓存待账号方。
- **下一代码项**：漏洞清单 §2 **SEC-05**（账号登录失败次数限制/验证码/锁定）→ **SEC-06**（`/user/update/my` 字段校验）→ **SEC-07**（上传文件头魔数）→ **SEC-08**（默认配置口令/日志）→ **SEC-09**（手机号落库/频控）。
- **环境终态**：分支 `feature/p0-baseline` HEAD `42a7d54`（与远同步）；8101 空闲；MySQL 3306 / Redis 6379 存活（Redis `save ""`，DB1/DB2=0）；DB 基线不变；SEC-01/SEC-02/SEC-04 及文档改动保留在工作区未提交；未新增 commit。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-23/SEC-04-user-sort-09-07-55-{plan,task,build}.md` |
| 自动化日志 | `target/sec4-targeted-test.log`、`target/sec4-full-test.log`、`target/sec4-package.log` |
| 启动日志 | `target/sec4-app.log` |
| HTTP 取证 | `target/sec4-http/T-SEC4-01-default.json`、`T-SEC4-02-tab-hash.json`、`T-SEC4-03-space.json`、`T-SEC4-04-non-whitelist.json`、`T-SEC4-05-valid-desc.json`、`T-SEC4-06-anon.json`、`T-SEC4-07-student.json`、`run-summary.txt` |
| 源码/单测 | `src/main/java/com/yupi/springbootinit/utils/SqlUtils.java`、`UserServiceImpl.java`；`src/test/java/com/yupi/springbootinit/utils/SqlUtilsTest.java`、`.../service/UserQuerySortTest.java` |
