# SEC-04 用户分页排序字段白名单与 SQL 排序校验加固 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-04 低优先级漏洞加固**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.4 → **v3.9.5**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-04-user-sort-09-07-55`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/` |
| 编写时间 | 2026-12-23 09-07-55 |
| 入口条件 | 分支 `feature/p0-baseline` 新 HEAD `42a7d54`（SEC-03 历史重写后）；工作区含 SEC-01/SEC-02 未提交修复 + SEC-03 文档/README 改动；后端全量测试 102（101 执行 + 1 既有 skip）；Redis/MySQL 存活，8101 空闲 |
| 出口门禁 | **G-SEC4-1～5**（见 §1.2） |
| 本轮交付 | plan → task → build 三件套 + `SqlUtils.validSortField` 字符白名单 + `UserServiceImpl` 排序字段白名单与默认排序 + 单测 + 定向/全量测试/打包 + HTTP 取证 + 漏洞清单/根 plan/前端开发文档回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-04 · SEC-03 残余见 [SEC-03 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-23/SEC-03-git-history-08-59-36-build.md) §9 |

---

## 0. 提请评审的决策点（用户已明确指令修复 SEC-04，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与隔离 | 全量 `mvn test` 固定新增约 120 条通知（既有 DV-F6-02）；HTTP 取证需 admin/student 临时夹具 | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；单测 `SqlUtilsTest`/`UserQuerySortTest` 不写业务表；HTTP 夹具前缀 `sec4` + 时间戳，注册后仅 SQL 设角色/字段，结束按精确 id `UPDATE user SET deleteTime=NOW()` 逻辑删除并扫残留；全量测试新增通知按主键区间 + 时间窗逻辑删除并扫残留；Redis 仅清理本轮临时 token/索引键；保护账号 id=1/2/4/5 |
| D-1 | `SqlUtils.validSortField` 加固口径 | 现状仅 `StringUtils.containsAny(sortField,"=","(",")"," ")`，放行 `\t`、`\n`、`#`、`,`、`;` 等；各业务 Service 已多用白名单，但工具本身弱 | 改为正则 `^[a-zA-Z0-9_]+$`（null/blank 返回 false）；现有白名单字段均为驼峰/字母数字（`createTime/id/sort/costTime/...`）均合法；不放行点号/空格/引号/注释符；所有既有调用方（Activity/ActivityCategory/ActivitySignUp/ActivityCheckIn/StudioCredit/Feedback/Notification/OperationLog）行为只会更严格，不破坏白名单命中 |
| D-2 | 用户分页排序白名单与默认排序 | [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L366-L393) 直接 `orderBy(SqlUtils.validSortField(sortField), sortOrder.equals(ASC), sortField)`，无白名单；`/user/list/page` 与 `/user/list/page/vo` 均 admin-only；前端 `user-manage` 不传 `sortField`（已 grep），无破坏 | 新增 `UserServiceImpl.SORT_FIELD_WHITELIST = {id, userName, studentNo, userRole, createTime, updateTime}`；`SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)` 才 `orderBy`，否则回落 `orderByAsc("id")`（原无排序时 MySQL 默认通常按主键升序，显式化更稳定）；`sortOrder` 用 `isAscOrder` 兼容 `ascend/asc`（默认升序）与 `descend/desc`（降序），对齐其他 Service；不排序 `userPassword`/`miniOpenId`/`deleteTime` 等未列入字段 |
| D-3 | 验证与 HTTP 取证 | 需证明工具层拒绝恶意字符、Service 层白名单回落、真实 HTTP 响应顺序正确 | 新增纯单测 `SqlUtilsTest`（合法/空白/空格/制表符/换行/`#`/`,`/`=`/括号/引号/分号/注释等）；新增 `UserQuerySortTest`（`@SpringBootTest` 注入 `UserService`，断言 `getQueryWrapper(...).getSqlSegment()`：白名单字段/升降序、非法字符回落 `ORDER BY id ASC`、非白名单合法列 `userPassword`/`deleteTime` 回落）；dev jar 8101 HTTP 取证：临时 admin/student 夹具，`POST /user/list/page/vo` 传默认、恶意 `sortField`（`\t#`、`id desc`、`userPassword`）断言 `code=0` 且记录顺序为 id 升序，合法 `id+descend` 为 id 降序；匿名 `40100`、学生 `40101` |
| D-4 | 文档回写 | 漏洞清单 v1.3 中 SEC-04 为低；根 plan v3.9.4；前端开发文档 v1.2 | 漏洞清单 v1.4：SEC-04 移入 §1 已修复、§2 删除、统计未关闭 29→28（低 15→14；SEC-03 仍保留未关闭）、§6 下一代码项改 SEC-05、§7 附录补 SEC-04；根 plan v3.9.5（表头/当前阶段/关联文档/§2.2-12/§2.3/§2.4/§7/§8.1?/§10/§11/§12）；《前端开发文档》v1.3（§5 分页说明补排序白名单+非法回落，§13 补 SEC-04 项）；SEC-03 残余保持登记 |
| D-5 | 范围边界 | — | 不改前端源码/生成物、不改 yml/pom/sql、不改其他 Service 排序实现（只受益于 SqlUtils 收紧）、不改 SEC-03 平台缓存残余；不 commit；不 `mvn clean` |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. `SqlUtils.validSortField` 只接受 `[a-zA-Z0-9_]+`，从工具层消掉制表符/换行/`#`/`,` 等绕过面。
2. 用户分页查询（`/user/list/page`、`/user/list/page/vo`）排序字段走白名单，非白名单/非法字段回落到 `id ASC`，杜绝任意列排序/异常 SQL。
3. 保持合法排序行为（白名单字段 + `ascend/descend`）与其他 Service 口径一致；补齐单测与 HTTP 证据。

### 1.2 G-SEC4 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC4-1 | `SqlUtils.validSortField` 仅允许 `[A-Za-z0-9_]+`：合法样例 true；null/空/空白/空格/`\t`/`\n`/`#`/`,`/`=`/`(`/`)`/`;`/`'`/`--`/`userName desc` 等均 false | `SqlUtilsTest` 定向全绿 |
| G-SEC4-2 | 用户分页排序白名单：白名单字段（`id/userName/studentNo/userRole/createTime/updateTime`）生成对应 `ORDER BY`（升/降序正确）；非白名单（`userPassword`/`deleteTime`/`miniOpenId`/`userAccount`）与恶意字符（`userName\t#`、`id desc`、`id,userName`）均回落 `ORDER BY id ASC`，SQL 段不含输入片段 | `UserQuerySortTest` 全绿 |
| G-SEC4-3 | HTTP：admin `/user/list/page/vo` 默认/恶意/`userPassword` 排序均 `code=0` 且记录 id 升序；`id+descend` 记录 id 降序；响应无口令字段；匿名 `40100`、学生 `40101` | `target/sec4-http/T-SEC4-*.json` + `run-summary.txt` |
| G-SEC4-4 | 回归：定向测试全绿；全量测试 0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）；package 成功；dev jar 冷启动 HTTP 取证通过 | `target/sec4-targeted-test.log`、`sec4-full-test.log`、`sec4-package.log`、`sec4-app.log` |
| G-SEC4-5 | 清洁与回写：全量测试通知逻辑删除残留 0、DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、临时用户 `sec4*` 残留 0、Redis DB2/DB1=0、8101 释放、MySQL/Redis 存活；漏洞清单 v1.4（SEC-04 关闭、统计 29→28）、根 plan v3.9.5、前端开发文档 v1.3；未 commit | SQL 对账输出、`netstat`、`redis-cli`、文档链接 |

### 1.3 不在本轮范围

- 不处理 **SEC-03 残余**（GitHub 平台旧对象缓存，待账号方 Support/私有/重建）、SEC-05～SEC-09、BUS/FUNC。
- 不改前端页面/生成物、不改控制器签名/端点/错误码、不改其他 Service 的排序白名单集合（仅共享 `SqlUtils` 收紧）。
- 不 commit、不 `mvn clean`、不重启/停止 MySQL 与 Redis。

---

## 2. 现状核对结论（2026-12-23 09:07 实测）

- Git：`feature/p0-baseline` HEAD `42a7d54`（SEC-03 重写后），与 `origin/feature/p0-baseline` 同步；工作区 7 个已跟踪改动（README/plan/前端文档 + SEC-01 4 个后端文件）+ 未跟踪 SEC-01/02/03 三件套、`Knife4jProdGuardConfig*`、`UserControllerSecurityTest`、`当前项目漏洞或缺陷.md`。
- [SqlUtils.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/utils/SqlUtils.java#L19-L24)：仅 `containsAny("=", "(", ")", " ")`，实际允许 `\t`/`\n`/`#`/`,`/`;` 等字符。
- [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L366-L393)：`getQueryWrapper` 排序为 `orderBy(SqlUtils.validSortField(sortField), sortOrder.equals(SORT_ORDER_ASC), sortField)`，无白名单；且 `sortOrder` 非 ASC 默认即 DESC（区分大小写 because equals）。
- 其他 Service 采用白名单：Activity（createTime/startTime/endTime/signUpStartTime/currentParticipants/maxParticipants/credit）、ActivityCategory（sort/createTime/id）、SignUp、CheckIn、Credit、OperationLog；Notification/Feedback 固定 `createTime`；均用 `isAscOrder` 兼容 `ascend/ascend` 小写与 `asc`。
- 调用方：`/user/list/page` 与 `/user/list/page/vo` 均 `@AuthCheck(mustRole=ADMIN)`（[UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L226-L261)）；前端 `user-manage` 调用 `listUserVOByPage` 不传 `sortField`（grep 确认）；`src/test` 无排序相关用户查询测试（仅 NotificationServiceTest 测自身非法 sortField 回落）。
- 运行环境：MySQL 3306、Redis 6379 存活（Redis `save ""`，DB1/DB2=0）；8101 空闲；DB 基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426`，`operation_log` 983。

---

## 3. 技术方案

### 3.1 `SqlUtils.validSortField`（D-1）

```java
private static final Pattern SORT_FIELD_PATTERN = Pattern.compile("^[a-zA-Z0-9_]+$");

public static boolean validSortField(String sortField) {
    if (StringUtils.isBlank(sortField)) {
        return false;
    }
    return SORT_FIELD_PATTERN.matcher(sortField).matches();
}
```

- 只允许字母/数字/下划线；空格、制表符、换行、`#`、`,`、`=`、括号、引号、分号、`-` 等全部拒绝；不放行空串。
- 对所有调用方保持兼容：白名单字段名均符合该字符集；非法 sortField 的调用方已有默认排序或忽略排序分支。

### 3.2 用户分页白名单与默认排序（D-2）

`UserServiceImpl` 新增：

```java
private static final Set<String> SORT_FIELD_WHITELIST = new HashSet<>(Arrays.asList(
        "id", "userName", "studentNo", "userRole", "createTime", "updateTime"));
```

`getQueryWrapper` 排序段改为：

```java
String sortField = userQueryRequest.getSortField();
String sortOrder = userQueryRequest.getSortOrder();
...
// 排序：字符校验 + 字段白名单；非法/非白名单回落 id ASC，保证分页稳定
if (SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)) {
    queryWrapper.orderBy(true, isAscOrder(sortOrder), sortField);
} else {
    queryWrapper.orderByAsc("id");
}
```

新增私有静态方法（对齐其他 Service）：

```java
private static boolean isAscOrder(String sortOrder) {
    return CommonConstant.SORT_ORDER_ASC.equalsIgnoreCase(sortOrder)
            || "asc".equalsIgnoreCase(sortOrder);
}
```

- 默认（无 sortField/非法/非白名单）→ `ORDER BY id ASC`；显式 `sortOrder=descend/desc` → DESC，`ascend/asc/null` → ASC。
- 不改 `UserQueryRequest` 字段（`sortField` 仍为 String，由白名单校验），不新增错误码；不修改其余查询条件。

### 3.3 测试

1. `src/test/java/com/yupi/springbootinit/utils/SqlUtilsTest.java`（纯 JUnit，无 Spring）：
   - 合法：`id`、`userName`、`studentNo`、`createTime`、`user_name`、`a1`；
   - 非法：null、`""`、`"  "`、`"id desc"`、`"id\t"`、`"id\n"`、`"id#"`、`"id,userName"`、`"id=1"`、`"count(*)"`、`"id'"`、`"id;"`、`"id--"`、`"id/**/"`。
2. `src/test/java/com/yupi/springbootinit/service/UserQuerySortTest.java`（`@SpringBootTest`，只构建 QueryWrapper 不访问业务写入）：
   - 白名单 `id` + `descend` → SQL 段含 `ORDER BY id DESC`；
   - 白名单 `userName` + 默认/ascend → `ORDER BY userName ASC`；
   - 白名单 `createTime` + `desc` → `ORDER BY createTime DESC`；
   - 非法 `userName\t#`（旧工具绕过样例）→ `ORDER BY id ASC`，且 SQL 段不含 `userName`/`#`；
   - 空格 `id desc` → 回落 `ORDER BY id ASC`；
   - 逗号 `id,userName` → 回落 `ORDER BY id ASC`；
   - 非白名单合法列 `userPassword`、`deleteTime`、`miniOpenId`、`userAccount` → 回落 `ORDER BY id ASC`；
   - `sortOrder=null` 对白名单字段按降序（`isAscOrder(null)=false`）与 `descend` 一致（若口径选择默认降序；对齐其他 Service）。

### 3.4 HTTP 取证（dev jar，8101）

- 启动候选 dev jar；注册临时夹具：`sec4adm<ts>`（SQL 设 `userRole='admin'`）、`sec4stu<ts>`（普通用户），登录取 token（token 仅内存，不落盘/不打印）。
- 请求 `POST /api/user/list/page/vo`（admin token，`pageSize=10`）：
  1. `T-SEC4-01-default.json`：无 sortField → `code=0`，记录 id 序列为升序；
  2. `T-SEC4-02-tab-hash.json`：`sortField="userName\t#"` → `code=0`，仍为 id 升序（回落）；
  3. `T-SEC4-03-space.json`：`sortField="id desc"` → `code=0`，仍为 id 升序；
  4. `T-SEC4-04-non-whitelist.json`：`sortField="userPassword"` → `code=0`，仍为 id 升序且响应记录无 `userPassword` 字段；
  5. `T-SEC4-05-valid-desc.json`：`sortField="id", sortOrder="descend"` → `code=0`，id 序列为降序；
  6. `T-SEC4-06-anon.json`：匿名 `POST /api/user/list/page/vo` → `40100`；
  7. `T-SEC4-07-student.json`：学生 token 同请求 → `40101`。
- 结果落盘 `target/sec4-http/`，`run-summary.txt` 汇总；结束后清理临时用户（逻辑删除）与 Redis 临时键、停止 jar。

---

## 4. 改动面

| 文件 | 动作 |
| --- | --- |
| [SqlUtils.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/utils/SqlUtils.java) | `validSortField` 改 `^[a-zA-Z0-9_]+$` 正则校验，中文 Javadoc 更新 |
| [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java) | 新增用户排序白名单常量、白名单 + 回落 `id ASC`、`isAscOrder` 辅助；补充 import |
| `src/test/java/com/yupi/springbootinit/utils/SqlUtilsTest.java` | 新增纯单测 |
| `src/test/java/com/yupi/springbootinit/service/UserQuerySortTest.java` | 新增排序白名单单测 |
| `doc/2026-12-23/SEC-04-user-sort-09-07-55-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` / `doc/2026-12-18/前端开发文档.md` | 文档回写 |

不改：前端源码/生成物、`pom.xml`、`application*.yml`、`sql/*`、其他 Service/Controller。

---

## 5. 数据与 SQL 口径

- 单测不写数据库；HTTP 夹具通过 `/api/user/register` 注册（账号 `sec4adm<ts>`、`sec4stu<ts>`，参数时间戳唯一），SQL 补充角色（admin）与展示字段；清理使用精确 id 的 `UPDATE user SET deleteTime=NOW() WHERE id IN (...) AND deleteTime IS NULL`，先 SELECT 计数、后扫 `sec4%` 未删除=0。
- 全量 `mvn test` 通知新增：记录轮前/轮后计数与主键区间，`UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN ... AND deleteTime IS NULL AND createTime BETWEEN ...`，残留 0。
- `operation_log` 只增不删；Redis 仅清理本轮临时登录键（DB2），DB1 不动；不停止 MySQL/Redis；不执行 DDL/物理删除。

---

## 6. 测试与取证计划

- 定向：`./mvnw.cmd test -Dtest='SqlUtilsTest,UserQuerySortTest'`（`target/sec4-targeted-test.log`）。
- 全量：`./mvnw.cmd test`（`target/sec4-full-test.log`），预期 `Tests run: 102+新增`（约 115：原 102 + SqlUtilsTest ~5 + UserQuerySortTest ~7），0 Fail/0 Err，Skipped 仅既有 `CosManagerTest`。
- 打包：`./mvnw.cmd package -DskipTests`（`target/sec4-package.log`）。
- HTTP：脚本/交互调用 `target/sec4-http/T-SEC4-01..07*.json` + `run-summary.txt`（含 id 序列断言，仅打印 code/id/字段存在性，不打印 token）。
- 独立验算：单测直接断言 SQL 段；HTTP 用 Python 脚本校验 records 的 id 单调性与敏感字段不存在；SQL 对账前后计数与残留扫描；`grep` 核对白名单/正则与调用点。

---

## 7. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| 收紧 `SqlUtils` 影响其他 Service | 现有白名单字段均为驼峰命名（仅字母数字），合法；非法字段原有分支已回落/忽略；全量测试 + HTTP 验证 | 若某服务依赖下划线/特殊字符排序字段（grep 确认无），回退仅 `SqlUtils.java` 一个文件 |
| 默认排序变化 | 用户分页无合法 sortField 时由 MySQL 隐式顺序改为显式 `id ASC`；前端不传 sortField，列表默认按 id 升序，与历史表现一致且更确定 | 如需其他默认排序，仅调整 `else` 分支 |
| `sortOrder=null` 降序口径 | 对齐其他 Service `isAscOrder`：仅 `ascend/asc` 为升序，其余（含 null/descend/desc）降序；`PageRequest.sortOrder` 默认 `"ascend"`，实际请求多为默认升序 | 如产品要求 null 默认升序，可在后续调整 |
| 测试副作用 | 全量通知 + HTTP 临时用户 | 按 D-0 逻辑删除并扫残留；不改保护账号 1/2/4/5 |
| SEC-03 残余 | 与本轮无关，GitHub 平台缓存仍待账号方清理 | 保持漏洞清单登记，不在本轮处理 |

---

## 8. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='SqlUtilsTest,UserQuerySortTest' > target/sec4-targeted-test.log 2>&1
./mvnw.cmd test > target/sec4-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec4-package.log 2>&1
# dev jar 8101 启动 + HTTP 取证（admin/student 夹具）→ target/sec4-http/
# SQL 逻辑清理临时用户与新增通知、Redis 清理本轮键、停 jar、netstat 确认 8101 释放、文档回写
```

---

## 9. 交接

- 下一代码项：漏洞清单 §2 **SEC-05**（登录失败限流/锁定）→ **SEC-06**（`/user/update/my` 校验）→ **SEC-07**（上传魔数）→ **SEC-08**（默认配置口令/日志）→ **SEC-09**（手机号落库/频控）。
- 本轮三件套：`./SEC-04-user-sort-09-07-55-plan.md` / `-task.md` / `-build.md`。
