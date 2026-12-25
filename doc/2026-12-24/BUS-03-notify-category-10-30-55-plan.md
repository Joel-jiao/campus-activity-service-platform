# BUS-03 通知正文校验与非法分类错误码统一 40000 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **BUS-03 低优先级业务缺陷修复**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.16 → **v3.9.17**；漏洞清单 v1.14 → v1.15；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `BUS-03-notify-category-10-30-55`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 10-30-55 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `547934d`；工作区含 SEC-10/BUS-01/BUS-02 未提交改动（保持不动）；8101 空闲；MySQL 3306 / Redis 6379 存活；库活跃基线 `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`，`operation_log=96` |
| 出口门禁 | **G-BUS3-1～5**（见 §1.2） |
| 本轮交付 | **仅本 plan**。批准后写同前缀 task 并进入编码：`NotificationServiceImpl.sendNotifications` 正文非空/长度校验 + `ActivityCategoryServiceImpl.validCategory` 错误码 40400→40000 + 对应测试 + 定向/全量测试 + 打包 + HTTP 取证 + 清理 + 漏洞清单/根 plan/前端文档/F6 检查单回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §4 **BUS-03**（原 OBS-F5-05）· [F5-T09-defects.md](file:///d:/Code/campus-activity-service-platform/target/fx-http/F5-T09-defects.md) · [F4 build DV-F4-08](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F4-admin-portal-10-24-05-build.md) |

---

## 0. 提请评审的决策点（用户当轮明确指令修复 BUS-03，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与测试数据隔离 | 纯 Java 校验逻辑修复，无 DDL；测试仍写 `notification/operation_log`，HTTP 需临时管理员/普通用户与临时通知；历史 `target/` 证据不可清理 | ① 零 DDL、零物理 `DELETE/TRUNCATE`、不执行 `sql/create_table.sql`、不 `mvn clean`；② 测试夹具沿用既有 `r6n` 前缀/`@AfterEach` MP 逻辑删除；HTTP 临时用户前缀 `bus03`+时间戳，收尾按主键/前缀条件 `UPDATE ... SET deleteTime=NOW()` 逻辑删除并扫残留 0；③ 测试新增活跃通知按 `createTime >= 2026-12-24 00:00:00` 收尾逻辑删除回 428；④ 保护 admin id=1、保护账号 2/4/5、种子分类 1–5、种子活动 1–2；不 commit |
| D-1 | 通知正文校验口径 | 现状 [NotificationServiceImpl.sendNotifications](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java#L212-L242)：`title` 已校验非空白（40000），`content` 无任何校验，空内容直接落库返回 `code=0`（OBS-F5-05）；`buildNotification` 对 title/content 按列长截断（256/1024），内部 `send/sendBatch` 有 N1 截断回归用例 | 仅在管理员群发入口 `sendNotifications`（`POST /notification/send`）增加正文校验：`StringUtils.isBlank(content)` → `40000 "通知内容不能为空"`；`content.length() > CONTENT_MAX_LENGTH(1024)` → `40000 "通知内容不能超过 1024 个字符"`；校验位置在 title 校验之后、notifyType 校验之前。内部 `send/sendBatch` 的截断行为保持不变（N1 回归）；标题超长仍按既有 DTO 契约截断（仅空白标题 40000）；同步更新 `NotificationSendRequest` Javadoc 注释（字段类型/接口不变） |
| D-2 | 非法活动分类错误码 | 现状 [ActivityCategoryServiceImpl.validCategory](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCategoryServiceImpl.java#L188-L193)：`id==null/<=0` → `40000 "请选择活动分类"`，分类不存在 → `40400 "活动分类不存在"`；`addActivity`/`editActivity` 提交非法 `categoryId` 返回 `40400`（F4 DV-F4-08 期望 `40000`） | `validCategory` 中分类不存在改为 `ErrorCode.PARAMS_ERROR(40000)`，提示保持 `"活动分类不存在"`（前端 toast 文案不变）；`validCategory` Javadoc 与接口注释同步为 `40000`。分类管理端点（更新/删除分类时分类本身不存在）的 `40400` 语义不变，不动 |
| D-3 | 自动化测试策略 | 既有全量基线 164（163 执行 + 1 既有 `CosManagerTest` skip）；`NotificationServiceTest` 已有 N1–N9，`ActivityCategoryServiceTest` 2 用例；`sendNotifications` 既有用例仅断言错误码 40000/40100，新增 content 校验不破坏其断言（valid 用例已带 content） | ① `NotificationServiceTest` 新增 `n10_adminSend_contentValidation`：`content=null` / `"   "` / 1025 字符 → `40000` 且零写入（按唯一标题计数 0）；1024 字符边界 → `written=1` 且落库正文长度 1024（收集 id 由 `@AfterEach` 逻辑删）；类 Javadoc 列表补 N10；② `ActivityCategoryServiceTest` 新增 `testValidCategoryInvalidReturnsParamsError`：`validCategory(9999999L)` → `40000` message「活动分类不存在」、`validCategory(null)` → `40000`「请选择活动分类」、`validCategory(1L)` 正常返回种子分类；③ 既有 N1 截断回归、N8 参数矩阵、分类用例全部保持通过 |
| D-4 | HTTP 取证计划 | `/notification/send` 需管理员 token，admin 种子口令不可登录（SEC-10 DV-SEC10-02）；非法分类需完整活动提交体（`validateActivityFields` 先于 `validCategory`） | 打包后 `CASP_DB_PASSWORD=<本机 env>` 启 dev jar（8101，`target/bus03-app.log`）：注册 `bus03adm<ts>`（SQL `userRole='admin'` 后登录）与 `bus03stu<ts>`（普通用户）：① `T-BUS03-01` admin `/notification/send` 合法标题 + 空正文 `""` / 空白 `"   "` / 缺失 content / 1025 字符 → 均 `40000`（空正文文案「通知内容不能为空」，超长文案「通知内容不能超过 1024 个字符」），DB 通知无新增；② `T-BUS03-02` admin 合法发送（标题+正文，接收人 `bus03stu`）→ `code=0 data=1`，空白标题 `"   "` → `40000`「通知标题不能为空」，DB 新增 1 条；③ `T-BUS03-03` 普通用户 `POST /activity/add`（完整合法时间窗 + `categoryId=999999`）→ `40000`「活动分类不存在」（修复前 `40400`）；同 payload `categoryId=1` → `code=0`（合法分类回归，活动收尾逻辑删）；④ `T-BUS03-04` 普通用户 `/notification/send` → `40101`、匿名 → `40100`、api-docs 65 键、清理与基线对账；`target/bus03-http/`（token/口令不落盘） |
| D-5 | 文档回写与范围 | 漏洞清单 v1.14 §4 BUS-03（低，原 OBS-F5-05）；根 plan v3.9.16；前端开发文档 v1.12（OBS-F5-05 观察、错误处理/校验约定、分类错误码）；F6 检查单 OBS-F5-05；前端表单已做通知非空校验、分类错误 toast 后端 message，前端零改动 | ① 漏洞清单 v1.15：BUS-03 移入 §1 已修复并从 §4 移除；未关闭 20 → **19**（高 0 / 中 1 / 低 **8** / 发布前置 10），表头基线、§6 修复顺序（下一优先项 BUS-04）、§7 附录同步；② 根 `plan.md` v3.9.17（表头/当前阶段/关联文档/§2.1/§2.2/§2.3/§2.4/§7/§10/§11/§12）；③ `doc/2026-12-18/前端开发文档.md` v1.12 → v1.13（OBS-F5-05 已修复注记 + 通知正文必填/最长 1024、非法分类 `40000` 口径，前端零改动）；④ `target/fx-http/F6-release-checklist.md` OBS-F5-05 标注已修复；⑤ 不改 `ErrorCode`/前端/`pom.xml`/`application*.yml`/`sql/`、不改 DTO 字段、不新增端点、不 commit、不处理 BUS-04 |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. `POST /api/notification/send`：正文 `content` 为空/全空白/超过 1024 字符时返回 `40000` 并零写入，不再落入 `code=0`。
2. `POST /api/activity/add`、`/activity/update` 提交不存在/非法 `categoryId` 时返回 `40000 "活动分类不存在"`（原 `40400`）。
3. 补齐服务层单测与 HTTP 取证，完成测试、打包、数据清理与文档回写；前端零改动。

### 1.2 G-BUS3 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-BUS3-1 | 代码收敛：`sendNotifications` 增加 `content` 非空白与 ≤1024 校验（40000，零写入）；`validCategory` 分类不存在改 `40000`；内部 `send/sendBatch` 截断不变；无新增错误码、DTO 字段不变 | 代码 diff |
| G-BUS3-2 | 单测：`NotificationServiceTest` 新增 N10（null/空白/1025 → 40000 零写入；1024 边界成功）；`ActivityCategoryServiceTest` 新增非法分类 40000 + null 40000 + 合法 id=1 正常 | `target/bus03-targeted-test.log` |
| G-BUS3-3 | 回归与打包：全量 `mvn test` 0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）；`package -DskipTests` BUILD SUCCESS；通知/分类既有用例全绿 | `target/bus03-full-test.log`、`target/bus03-package.log` |
| G-BUS3-4 | HTTP 取证：`T-BUS03-01` 空/空白/缺失/超长正文 `40000` 零写入；`T-BUS03-02` 合法发送 `0/1` + 空标题 `40000`；`T-BUS03-03` 非法分类 `40000` + 合法分类 `code=0`；`T-BUS03-04` 学生 `40101`/匿名 `40100`/api-docs 65 键/清理对账 | `target/bus03-http/` |
| G-BUS3-5 | 清洁与回写：`bus03` 临时数据与测试通知逻辑删除残留 0、DB 回基线、Redis 本轮键清理、8101 释放、MySQL/Redis 存活、证据无口令/token；漏洞清单 v1.15、根 plan v3.9.17、前端文档 v1.13、F6 检查单注记；未 commit | SQL 对账、`netstat`、凭据复扫、文档链接 |

### 1.3 不在本轮范围

- 不处理 BUS-04（多实例约束/TD-19/TD-20）；不改前端/`ErrorCode`/DTO 字段/`FeedbackAddRequest`/`pom.xml`/`application*.yml`/`sql/`；不改内部 `send/sendBatch` 截断行为；不改分类管理端点自身 40400 语义；不执行 `sql/create_table.sql`；不 `mvn clean`；不 commit。

---

## 2. 现状核对结论（2026-12-24 10:29～10:30 实测）

- Git：分支 `feature/p0-baseline`，HEAD `547934d`；工作区含 SEC-10/BUS-01/BUS-02 未提交改动，本轮保持不动。
- 代码现状：
  - `NotificationServiceImpl.sendNotifications` L212-242：登录 → 请求非空 → userIds 非空/逐元素正数 → 去重 ≤200 → `title` 非空白（L225-226）→ `notifyType` 枚举 → 存活用户过滤 → `sendBatch`；`content` 全程未校验。`CONTENT_MAX_LENGTH=1024`（L63）；`buildNotification` L294-295 按列长截断。
  - `NotificationController.sendNotifications` L131-138：`@PostMapping("/send")` + `@AuthCheck(mustRole=ADMIN_ROLE)` + `@OperationLog`。
  - `ActivityCategoryServiceImpl.validCategory` L188-193：`id==null || id<=0` → 40000「请选择活动分类」；`category == null` → `NOT_FOUND_ERROR(40400)`「活动分类不存在」；接口 `ActivityCategoryService.validCategory` L59-65 注释「不存在抛 40400」。
  - 调用方：`ActivityServiceImpl.addActivity` L146、`editActivity` L213 调用 `validCategory`；分类更新/删除自身不存在（L108/L140）仍 40400。
- 文档：`plan.md` v3.9.16；漏洞清单 v1.14 §4 BUS-03（低，原 OBS-F5-05）；前端开发文档 v1.12（L287/L848 OBS-F5-05 记录不修）；F6 检查单 OBS-F5-05。
- 运行环境：JDK `C:\Users\joel\.jdks\corretto-1.8.0_514`；MySQL 8.0.46 存活；Redis 6379 存活；8101 空闲；库活跃基线 `user=4/activity=2/category=5/signup=0/checkin=0/notification=428`，`operation_log=96`。

---

## 3. 技术方案

### 3.1 `NotificationServiceImpl.sendNotifications` 正文校验

```java
ThrowUtils.throwIf(StringUtils.isBlank(sendRequest.getTitle()),
        ErrorCode.PARAMS_ERROR, "通知标题不能为空");
String content = sendRequest.getContent();
ThrowUtils.throwIf(StringUtils.isBlank(content),
        ErrorCode.PARAMS_ERROR, "通知内容不能为空");
ThrowUtils.throwIf(content.length() > CONTENT_MAX_LENGTH,
        ErrorCode.PARAMS_ERROR, "通知内容不能超过 " + CONTENT_MAX_LENGTH + " 个字符");
```

- 校验失败在查询存活用户与写入之前抛出，保证零写入。
- `NotificationSendRequest` Javadoc：服务端口径补充「content 必填非空白且 ≤1024，超限返回 40000」；`content` 字段注释同步；字段类型/名称不变。
- 内部 `send/sendBatch` 仍截断，N1 用例不变。

### 3.2 `ActivityCategoryServiceImpl.validCategory` 错误码

```java
ThrowUtils.throwIf(category == null, ErrorCode.PARAMS_ERROR, "活动分类不存在");
```

- 仅改 `validCategory`（提交活动时的参数字段校验）；分类管理端点自身 `40400` 不动；接口/Javadoc 注释同步。

### 3.3 测试

1. `NotificationServiceTest` 新增 `n10_adminSend_contentValidation`（详见 D-3）。
2. `ActivityCategoryServiceTest` 新增 `testValidCategoryInvalidReturnsParamsError`（详见 D-3）。

### 3.4 HTTP 取证（`target/bus03-http/`）

- `T-BUS03-01-content-invalid.txt`、`T-BUS03-02-valid-and-title.txt`、`T-BUS03-03-category.txt`、`T-BUS03-04-cleanup.txt`。

---

## 4. 数据、一致性与清理方案

- HTTP 写入：2 个临时用户（`bus03adm`/`bus03stu`+时间戳）、1 条合法通知（接收人 stu）、1 个合法分类回归活动（`categoryId=1`）；收尾按顺序逻辑删除 notification → activity → user；`operation_log` 只增。
- 测试副作用：全量测试新增活跃通知按 `createTime >= 2026-12-24 00:00:00` 逻辑删除回 428；`NotificationServiceTest` 自身 `@AfterEach` 清理本轮通知前缀行。
- Redis：临时管理员/学生登出 + 精确 `DEL` 残留会话键；脚本删除。

---

## 5. 风险与回滚

| 风险 | 应对 |
| --- | --- |
| 现有依赖空 content 的 `/send` 调用方 | 仅管理员群发入口加校验；前端表单本身必填正文；内部通知走 `send/sendBatch` 不受影响 |
| 现有测试 `baseSendReq` 未设 content | 既有用例均断言 40000/40100，错误码不变仍通过；valid 用例已显式 setContent |
| 回滚 | 纯逻辑改动，还原两处 Java 修改并删除新增测试方法/文件即可 |

---

## 6. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
export CASP_DB_PASSWORD='<本机 env>'

./mvnw.cmd test -Dtest='NotificationServiceTest,ActivityCategoryServiceTest' > target/bus03-targeted-test.log 2>&1
./mvnw.cmd test > target/bus03-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/bus03-package.log 2>&1
# dev jar 启动（8101）→ T-BUS03-01..03 → 清理对账 T-BUS03-04 → 停 jar
```

---

## 7. 交接（plan 预判）

- 下一待处理项：**BUS-04**（多实例约束/TD-19/TD-20 唯一键陷阱），P1 业务缺陷全部收敛。
- 本轮无接口字段/路径变更、无新增错误码、无配置/依赖变化，前端零改动；错误码变化：非法活动分类 `40400 → 40000`；通知正文由可选变为必填（非空白，≤1024）。
