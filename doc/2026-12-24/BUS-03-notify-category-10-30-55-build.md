# BUS-03 通知正文校验与非法分类错误码统一 40000 · 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | BUS-03 低优先级业务缺陷修复（总纲 v3.9.16 → **v3.9.17**；漏洞清单 v1.14 → v1.15） |
| 主题前缀 | `BUS-03-notify-category-10-30-55`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 10-30-55 |
| 分支基线 | `feature/p0-baseline` HEAD `547934d`；SEC-10/BUS-01/BUS-02 未提交改动保持原样；本轮未 commit |
| 关联 | [plan](./BUS-03-notify-category-10-30-55-plan.md) · [task](./BUS-03-notify-category-10-30-55-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) |

---

## 0. 结论速览（门禁对照）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-BUS3-1** 代码收敛 | ✅ 达成。`sendNotifications` 增加 `content` 非空白 / ≤1024 校验（`40000`「通知内容不能为空」/「通知内容不能超过 1024 个字符」，零写入）；内部 `send/sendBatch` 截断不变；`NotificationSendRequest` 仅 Javadoc 更新。`validCategory` 分类不存在改 `40000`「活动分类不存在」；接口注释同步；分类管理端点自身 `40400` 不动；无新增错误码、DTO 字段不变 | [NotificationServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java#L225-L232)、[ActivityCategoryServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCategoryServiceImpl.java#L188-L194) |
| **G-BUS3-2** 单测 | ✅ 达成。`NotificationServiceTest` 新增 `n10_adminSend_contentValidation`（null/空白/1025 → `40000` 零写入；1024 边界成功 1 条、正文长度 1024）；`ActivityCategoryServiceTest` 新增 `testValidCategoryInvalidReturnsParamsError`（不存在/null → `40000`；id=1 正常）；定向 **13/13**（通知 10 + 分类 3） | `target/bus03-targeted-test.log` |
| **G-BUS3-3** 回归与打包 | ✅ 达成。全量 `Tests run: 166, Failures: 0, Errors: 0, Skipped: 1`（165 执行 + 既有 `CosManagerTest` 1 skip）；`package -DskipTests` BUILD SUCCESS；jar 134,084,398 B / SHA256 `149e8b51…413b0` | `target/bus03-full-test.log`、`target/bus03-package.log` |
| **G-BUS3-4** HTTP 取证 | ✅ 达成。dev jar `Started MainApplication in 6.014 seconds`；`T-BUS03-01` 空/空白/缺失正文 → `40000`「通知内容不能为空」、1025 字符 → `40000`「通知内容不能超过 1024 个字符」、DB 目标用户通知 0；`T-BUS03-02` 合法发送 `code=0 data=1`、空白标题 `40000`、DB 新增 1 条；`T-BUS03-03` `categoryId=999999` → `40000`「活动分类不存在」、`categoryId=1` → `code=0 data=327`；`T-BUS03-04` 学生 `40101`、匿名 `40100`、api-docs 65 键 | `target/bus03-http/`、`target/bus03-app.log` |
| **G-BUS3-5** 清洁与回写 | ✅ 达成。bus03 夹具（通知 1/活动 1/用户 2）逻辑删除残留 `0/0/0`；全量测试新增活跃通知 125 行逻辑删除回 `428`；DB 活跃回基线 `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=428`，`operation_log` 96→139 只增；Redis DB2=0；8101 无 LISTENING（仅 TIME_WAIT）；MySQL/Redis 存活；证据/日志复扫无口令/token；文档回写完成；未 commit | `target/bus03-http/T-BUS03-04-cleanup.txt`、`netstat`、凭据复扫 |

---

## 1. 交付物清单

### 1.1 修改文件（本轮 4 个）

| 文件 | 改动要点 |
| --- | --- |
| [NotificationServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java) | `sendNotifications` 在 title 校验后增加：`StringUtils.isBlank(content)` → 40000「通知内容不能为空」；`content.length() > CONTENT_MAX_LENGTH(1024)` → 40000「通知内容不能超过 1024 个字符」；`sendBatch` 传 `content` 局部变量；内部 `send/sendBatch` 截断逻辑未动 |
| [NotificationSendRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/notification/NotificationSendRequest.java) | 仅 Javadoc/字段注释：content 必填非空白且 ≤1024，空白/超长 `/send` 返回 40000；服务端口径条目顺延；字段与类型不变 |
| [ActivityCategoryServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCategoryServiceImpl.java) | `validCategory`：`category == null` 由 `NOT_FOUND_ERROR(40400)` 改为 `PARAMS_ERROR(40000)`，提示保持「活动分类不存在」；注释说明 BUS-03 口径 |
| [ActivityCategoryService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityCategoryService.java) | `validCategory` 注释「不存在抛 40400」→「不存在抛 40000 活动分类不存在（BUS-03）」 |

### 1.2 修改测试文件（本轮 2 个，各新增 1 用例）

| 文件 | 说明 |
| --- | --- |
| [NotificationServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/NotificationServiceTest.java) | 新增 `n10_adminSend_contentValidation`；类 Javadoc 九→十用例（N1–N10） |
| [ActivityCategoryServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCategoryServiceTest.java) | 新增 `testValidCategoryInvalidReturnsParamsError`；类 Javadoc 两条→三条 |

### 1.3 文档产物

- 本三件套：[plan](./BUS-03-notify-category-10-30-55-plan.md) · [task](./BUS-03-notify-category-10-30-55-task.md) · [build](./BUS-03-notify-category-10-30-55-build.md)。
- 回写：根 `plan.md` v3.9.17；`当前项目漏洞或缺陷.md` v1.15；`doc/2026-12-18/前端开发文档.md` v1.13；`target/fx-http/F6-release-checklist.md` OBS-F5-05 注记（本地产物）。

---

## 2. 构建与自动化测试

### 2.1 定向测试（`target/bus03-targeted-test.log`）

| 测试类 | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- |
| `NotificationServiceTest` | 10 | 0 | 0 | 0 |
| `ActivityCategoryServiceTest` | 3 | 0 | 0 | 0 |
| **合计** | **13** | **0** | **0** | **0** |

### 2.2 全量测试（`target/bus03-full-test.log`）

- 命令：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; export CASP_DB_PASSWORD='<本机 env>'; ./mvnw.cmd test`
- 汇总：`Tests run: 166, Failures: 0, Errors: 0, Skipped: 1` → `BUILD SUCCESS`（165 执行 + 1 既有 skip `CosManagerTest`）；较上轮 164 新增 2 个用例。
- 写库副作用：通知新增活跃 125 行（见 §7 已逻辑删除）；`operation_log` 只增。

### 2.3 打包（`target/bus03-package.log`）

- 命令：`./mvnw.cmd package -DskipTests` → `BUILD SUCCESS`。
- `target/springboot-init-0.0.1-SNAPSHOT.jar` **134,084,398 B**，SHA256 `149e8b511c59cd05727bff856cb9e3c8c21cd0f3408227b594b6b2a7065413b0`。
- 未执行 `mvn clean`，历史 `target/` 证据保留。

---

## 3. 取证环境与夹具

| 项 | 实测 |
| --- | --- |
| 分支/HEAD | `feature/p0-baseline` / `547934d`；工作区含 SEC-10/BUS-01/BUS-02 未提交改动（未触碰） |
| 本机服务 | MySQL 8.0.46 `localhost:3306` LISTENING（PID 8492）；Redis `127.0.0.1:6379` LISTENING；8101 轮前空闲 / 轮后仅 TIME_WAIT |
| 轮前/轮后基线 | `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=428`；`operation_log=96` → **139**（只增 +43）；Redis DB2 0→0 |
| HTTP 夹具 | `bus03adm1798079700`（id=5424，注册后 SQL `userRole='admin'` 并重新登录，沿用 SEC-04 口径）、`bus03stu1798079700`（id=5425，普通用户）；临时活动 `bus03-cat-1798079700`（id=327，合法分类回归） |
| 启动命令 | `CASP_DB_PASSWORD=<本机 env> java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（dev profile）；日志 `target/bus03-app.log`（`Tomcat started on port(s): 8101`、`Started MainApplication in 6.014 seconds`） |
| 凭据处理 | `CASP_DB_PASSWORD` 仅 shell 进程 env；HTTP 脚本在系统 Temp，取证不输出口令/loginToken，收尾已删除 |

---

## 4. T-BUS03 取证结果

| 用例 | 结果 | 关键输出/证据 |
| --- | --- | --- |
| **T-BUS03-01** 通知正文非法矩阵 | ✅ PASS | `T-BUS03-01-content-invalid.txt`：admin `POST /notification/send` → content `""` / `"   "` / 缺失 → 均 `{"code":40000,"message":"通知内容不能为空"}`；1025 字符 → `{"code":40000,"message":"通知内容不能超过 1024 个字符"}`；目标学生 DB 通知数 0（零写入） |
| **T-BUS03-02** 合法发送 + 空白标题 | ✅ PASS | `T-BUS03-02-valid-and-title.txt`：合法 title+content → `{"code":0,"message":"ok","data":1}`；空白标题 → `{"code":40000,"message":"通知标题不能为空"}`；DB 目标学生通知恰 1 条 |
| **T-BUS03-03** 非法分类 / 合法分类回归 | ✅ PASS | `T-BUS03-03-category.txt`：普通用户完整合法 payload + `categoryId=999999` → `{"code":40000,"message":"活动分类不存在"}`（修复前 `40400`），非法请求未落活动行；`categoryId=1` → `{"code":0,"message":"ok","data":"327"}`（活动 327） |
| **T-BUS03-04** 负控、api-docs 与清理对账 | ✅ PASS | `T-BUS03-04-cleanup.txt`：普通用户 `/notification/send` → `40101`；匿名 → `40100`；api-docs 65 键；夹具清理前 `notification/activity/user=1/1/2` → 清理后 `0/0/0`；通知活跃 428→428；Redis 残留键 1（登出兜底）精确 DEL、DB2=0；基线 `4/2/5/0/0/0/0/428/139`；bus03 残留 `0/0/0`；断言全 true |

---

## 5. 独立验算

- 服务层单测断言「零写入」按唯一标题 `selectCount == 0` 校验，并在 1024 边界用例中反向验证落库正文长度恰为 1024（证明边界口径准确而非一刀切拒绝）。
- 分类错误码由 `validCategory(9999999L)` 直接断言 `40000` + 文案，HTTP 再以完整合法活动 payload（先通过字段/时间窗校验，确保命中 `validCategory` 分支）复测 `40000`，并用 `categoryId=1` 的 `code=0` 对照组排除「所有提交都被拒」的可能。
- 清理以 SQL 前后计数（`1/1/2 → 0/0/0`、残留 `0/0/0`、基线 `4/2/5/0/0/0/0/428`）独立核对。

---

## 6. 一致性与 SQL 对账

| 项 | 轮前 | 轮后 | 结论 |
| --- | --- | --- | --- |
| user（活跃） / activity / category | 4 / 2 / 5 | 4 / 2 / 5 | 回基线 |
| signup / checkin / credit / feedback（活跃） | 0 / 0 / 0 / 0 | 0 / 0 / 0 / 0 | 回基线 |
| notification（活跃） | 428 | 428 | 回基线（测试新增 125 行逻辑删除） |
| operation_log | 96 | 139 | 只增 +43 |
| Redis DB2 | 0 | 0 | 通过 |
| 8101 | 空闲 | 无 LISTENING（仅 TIME_WAIT） | 通过 |
| MySQL 3306 / Redis 6379 | 存活 | 存活 | 通过 |

---

## 7. 数据清理记录

- 零 DDL、零物理 `DELETE/TRUNCATE`、未执行 `sql/create_table.sql`。
- HTTP 夹具（`T-BUS03-04`）：logout 后按 `notification(userId=stu) → activity(id+标题前缀) → user(id+账号前缀)` 顺序逻辑删除（影响 1/1/2 行），残留 `0/0/0`。
- 首轮脚本遗留：活动 id=326（`bus03-cat-1798079678`，首轮脚本 Long 字符串解析失误未纳入自动清理，见 DV-BUS3-01）按 `id=326 AND activityTitle LIKE 'bus03-%'` 逻辑删除 1 行；其后修正脚本重跑产生新证据（活动 id=327 已自动清理）。
- 测试副作用：定向 + 全量新增活跃通知 125 行（`notification` 553 → 428）→ `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND createTime >= '2026-12-24 00:00:00'`（影响 125 行），活跃回 428（重跑轮 428→428）。
- Redis：登出后残留 1 个本轮登录会话键，按精确 `DEL` 清除，`DB2=0`；未使用 `FLUSHDB`。
- 临时脚本 `bus03_http.py`（系统 Temp，仓库外）已删除；自建 jar（PID 39732）已停止，8101 无 LISTENING。

---

## 8. 合规检索

- 证据/日志复扫：`grep -a -r -E "bus03test12345|loginToken|password" target/bus03-http target/bus03-app.log target/bus03-targeted-test.log` → **0 命中**。
- 代码范围：修改 `NotificationServiceImpl.java`、`NotificationSendRequest.java`（仅注释）、`ActivityCategoryServiceImpl.java`、`ActivityCategoryService.java`（仅注释）与两个测试类；未改 `ErrorCode`、前端、`pom.xml`、`application*.yml`、`sql/`、受保护文件；SEC-10/BUS-01/BUS-02 未提交改动保持原样。
- 未做 `git commit`。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 处理/行为 | 回归与边界 |
| --- | --- | --- | --- | --- |
| **DV-BUS3-01** | HTTP 脚本首轮 `POST /activity/add` 返回 `data:"326"`（Long 序列化为字符串），脚本按 int 判定 `act_id=None`，导致合法分类回归活动 326 未纳入自动清理；当时证据 `T-BUS03-03/04` 出现 `validCategoryOk=false`、基线 activity=3、残留 activity=1 | 脚本解析 Long 字符串失误（非后端缺陷；响应格式既有约定） | 按 `id=326 + 标题前缀 bus03` 逻辑删除遗留活动 1 行；修正脚本 `int(raw)` 解析后重跑生成最终证据（活动 id=327），断言全 true、清理后基线回 `4/2/5/0/0/0/0/428`、残留 0 | 最终证据文件为修正脚本产物；遗留 326 已逻辑删除物理行保留 |
| **DV-BUS3-02** | 全量测试向活跃共享库新增通知 125 行 | 既有测试副作用（ENG-01），通知相关用例正常写入 | 收尾按 `createTime >= 2026-12-24` 逻辑删除 125 行回 428；未改测试规避（属 ENG-01） | 清理后活跃计数回基线；ENG-01 仍开放 |

**风险边界**：
- `POST /notification/send` 的 `content` 由「可选（超长截断）」收紧为「必填非空白且 ≤1024（40000 拒绝）」；内部 `send/sendBatch`（审核/报名/签到/学分等业务通知）仍保持原截断语义与空内容容忍（如历史业务文案可能为空），不受影响。若存在外部脚本调用 `/send` 且未传正文，将收到 40000「通知内容不能为空」。
- 非法活动分类错误码由 `40400` 变为 `40000`：前端 toast 后端 message 不变；依赖旧 `40400` 的调用方需按参数错误处理。分类更新/删除端点自身不存在仍为 `40400`。

---

## 10. 对下一阶段交接

1. **BUS-03 已关闭**：`POST /notification/send` 正文必填非空白且 ≤1024（超限/空白 `40000`，零写入）；活动提交非法分类 `40000`「活动分类不存在」；内部 `send/sendBatch` 截断不变；前端零改动。
2. 下一待处理项：**BUS-04**（多实例约束 TD-19/TD-20：定时 Job 无分布式锁、唯一键 `(activityId,userId,deleteTime)` 取消重报/重复历史清理陷阱——需架构/部署口径决策，建议发布前明确单实例或引入分布式锁方案）。
3. 业务通知生成统一走 `send/sendBatch/sendAfterCommit`，不受 `/send` 正文必填收紧影响；新增管理员群发入口复用 `sendNotifications` 即自动继承正文校验。
4. 全量 `mvn test` 仍会写入测试通知（ENG-01 未关闭），收尾按 `createTime >= 2026-12-24` 逻辑清理回 428。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 定向测试日志 | `target/bus03-targeted-test.log`（13/13） |
| 全量测试日志 | `target/bus03-full-test.log`（166 = 165 + 1 skip） |
| 打包日志 | `target/bus03-package.log`（jar 134,084,398 B / SHA256 `149e8b51…413b0`） |
| 应用日志 | `target/bus03-app.log`（Started MainApplication in 6.014 s） |
| HTTP 证据 | `target/bus03-http/T-BUS03-01-content-invalid.txt`、`T-BUS03-02-valid-and-title.txt`、`T-BUS03-03-category.txt`、`T-BUS03-04-cleanup.txt` |
| 历史对照 | `target/fx-http/F5-T09-defects.md` OBS-F5-05、`doc/2026-12-22/F4-admin-portal-10-24-05-build.md` DV-F4-08 |
| 文档 | 本三件套 + 根 `plan.md` v3.9.17 + `当前项目漏洞或缺陷.md` v1.15 + `doc/2026-12-18/前端开发文档.md` v1.13 + `target/fx-http/F6-release-checklist.md` |
