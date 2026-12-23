# SEC-04 用户分页排序字段白名单与 SQL 排序校验加固 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-04 低优先级漏洞加固（v3.9.4 → v3.9.5） |
| 主题前缀 | `SEC-04-user-sort-09-07-55`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [SEC-04 plan](./SEC-04-user-sort-09-07-55-plan.md)（用户当轮明确指令修复 SEC-04，D-0～D-5 默认口径） |
| 出口 | G-SEC4-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除，单测不写库，HTTP 夹具前缀 `sec4` + 时间戳、精确 id 逻辑清理并扫残留，测试通知按区间+时间窗逻辑清理；D-1 `SqlUtils.validSortField` 改 `^[a-zA-Z0-9_]+$`；D-2 `UserServiceImpl` 排序白名单 `{id,userName,studentNo,userRole,createTime,updateTime}`，白名单外/非法回落 `orderByAsc("id")`，`isAscOrder` 兼容 `ascend/asc/descend/desc`；D-3 新增 `SqlUtilsTest` + `UserQuerySortTest` + dev jar HTTP 7 用例；D-4 文档回写根 plan v3.9.5、漏洞清单 v1.4（SEC-04 关闭、统计 29→28、低 15→14、下一项 SEC-05）、前端开发文档 v1.3；D-5 不改前端/yml/pom/sql/其他 Service、不 commit。

---

## 0. 实施顺序

T1 `SqlUtils` 字符白名单 → T2 `UserServiceImpl` 排序白名单与默认排序 → T3 新增 2 个测试类 → T4 定向/全量测试与打包 → T5 dev jar 启动 + HTTP 取证（admin/student 夹具）→ T6 数据逻辑清理/Redis/停 jar/凭据复扫 → T7 写 build/勾选 task/回写根 plan 与漏洞清单与前端开发文档

---

## 1. 任务清单（可勾选）

### T1 `SqlUtils` 加固

- [x] `src/main/java/com/yupi/springbootinit/utils/SqlUtils.java`：新增 `Pattern.compile("^[a-zA-Z0-9_]+$")`，`validSortField` 对 null/blank 返回 false，否则 `matcher.matches()`；更新中文 Javadoc
- [x] grep 确认全仓库调用方（Service 排序分支）白名单字段均符合字符集，无需改动

### T2 `UserServiceImpl` 排序白名单与默认排序

- [x] `src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java`：新增 `SORT_FIELD_WHITELIST = {id, userName, studentNo, userRole, createTime, updateTime}`（`HashSet` + `Arrays` import）
- [x] `getQueryWrapper` 排序段改为 `if (SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)) orderBy(true, isAscOrder(sortOrder), sortField); else orderByAsc("id");`
- [x] 新增私有静态 `isAscOrder(String sortOrder)`（`ascend`/`asc` 忽略大小写为升序，其余降序），中文注释

### T3 新增单测

- [x] 新增 `src/test/java/com/yupi/springbootinit/utils/SqlUtilsTest.java`（纯 JUnit）：合法 `id/userName/studentNo/createTime/user_name/a1`；非法 null/空/空白/空格/`\t`/`\n`/`#`/`,`/`=`/括号/引号/分号/`--`/`/**/`/`id desc` 等
- [x] 新增 `src/test/java/com/yupi/springbootinit/service/UserQuerySortTest.java`（`@SpringBootTest`，注入 `UserService`，仅调用 `getQueryWrapper`）：白名单字段升降序 SQL 段断言；非法 `userName\t#` / `id desc` / `id,userName` 回落 `ORDER BY id ASC` 且不含输入片段；非白名单合法列 `userPassword/deleteTime/miniOpenId/userAccount` 回落；`sortOrder=null` 对白名单字段按降序

### T4 自动化验证与打包

- [x] 定向：`./mvnw.cmd test -Dtest='SqlUtilsTest,UserQuerySortTest' > target/sec4-targeted-test.log 2>&1`，记录 Tests run/Failures/Errors/Skipped
- [x] 全量：`./mvnw.cmd test > target/sec4-full-test.log 2>&1`，0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec4-package.log 2>&1`，记录 jar 字节/SHA256

### T5 HTTP 取证（dev jar，8101）

- [x] 启动 dev jar（日志 `target/sec4-app.log`），等待 Started，确认 8101 LISTENING
- [x] 注册临时用户 `sec4adm<ts>`（SQL `userRole='admin'`+展示字段）与 `sec4stu<ts>`，登录取 token（仅内存，不落盘/不打印）
- [x] `T-SEC4-01-default.json`：admin `POST /api/user/list/page/vo` 无 sortField → `code=0`，records id 升序
- [x] `T-SEC4-02-tab-hash.json`：`sortField="userName\t#"` → `code=0`，id 升序回落
- [x] `T-SEC4-03-space.json`：`sortField="id desc"` → `code=0`，id 升序回落
- [x] `T-SEC4-04-non-whitelist.json`：`sortField="userPassword"` → `code=0`，id 升序回落且 records 无 `userPassword`
- [x] `T-SEC4-05-valid-desc.json`：`sortField="id", sortOrder="descend"` → `code=0`，id 降序
- [x] `T-SEC4-06-anon.json`：匿名同请求 → `40100`；`T-SEC4-07-student.json`：学生 token → `40101`
- [x] `run-summary.txt`：7 用例结果汇总（脚本断言 id 单调性与敏感字段，不打印 token）

### T6 清理与收尾

- [x] SQL 逻辑清理临时用户（先 SELECT 计数→`UPDATE user SET deleteTime=NOW() WHERE id IN (...) AND deleteTime IS NULL`→`sec4%` 未删除残留 0）
- [x] 全量测试新增通知按主键区间 + 时间窗逻辑删除（先 SELECT 计数→UPDATE→残留 0），记录 `notification` 前后与 `operation_log` 只增
- [x] Redis：仅清本轮临时登录键（DB2），确认 DB2/DB1=0；MySQL/Redis 存活
- [x] StopCommand 停 jar；`netstat` 确认 8101 无 LISTENING
- [x] 删除临时脚本/含 token 文件，复扫 token/口令字面值 0 命中

### T7 文档回写与汇报

- [x] 写同前缀 `SEC-04-user-sort-09-07-55-build.md`（§0–§11、证据索引、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.5（表头/当前阶段/关联文档/§2.2-12/§2.3/§2.4/§7/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.4：SEC-04 移入已修复、§2 删除、统计 29→28（低 15→14）、§6 下一项 SEC-05、§7 附录；SEC-03 残余保留
- [x] 更新 `doc/2026-12-18/前端开发文档.md` 至 v1.3：§5 分页排序说明 + §13 补 SEC-04 项
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
