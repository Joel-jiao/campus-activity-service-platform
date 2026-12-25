# BUS-03 通知正文校验与非法分类错误码统一 40000 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | BUS-03 低优先级业务缺陷修复（v3.9.16 → v3.9.17） |
| 主题前缀 | `BUS-03-notify-category-10-30-55`（与 plan/build 共用） |
| 时间 | 2026-12-24 |
| 依据 | [BUS-03 plan](./BUS-03-notify-category-10-30-55-plan.md)（用户当轮明确指令修复 BUS-03，D-0～D-5 默认口径） |
| 出口 | G-BUS3-1～5（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 零 DDL/零物理删除/不执行 `create_table.sql`/不 `mvn clean`/不 commit；HTTP 临时用户前缀 `bus03`+时间戳逻辑删除；测试通知按 `createTime >= 2026-12-24` 逻辑清理回 428；保护 admin id=1 与种子数据。D-1 仅管理员群发入口 `sendNotifications` 增加正文校验：`content` 空白 → `40000`「通知内容不能为空」；`content.length() > 1024` → `40000`「通知内容不能超过 1024 个字符」；位置在 title 校验后、notifyType 前；内部 `send/sendBatch` 截断不变；`NotificationSendRequest` 仅更新 Javadoc 注释。D-2 `ActivityCategoryServiceImpl.validCategory` 分类不存在改 `ErrorCode.PARAMS_ERROR(40000)`，提示保持「活动分类不存在」；分类管理端点自身 40400 不动；接口与实现注释同步。D-3 `NotificationServiceTest` 新增 `n10_adminSend_contentValidation`（null/空白/1025 → 40000 零写入；1024 边界成功）；`ActivityCategoryServiceTest` 新增 `testValidCategoryInvalidReturnsParamsError`（不存在/null → 40000；id=1 正常）。D-4 dev jar HTTP `T-BUS03-01..03` + 清理对账 `T-BUS03-04`；`CASP_DB_PASSWORD` 仅进程 env；临时管理员经注册后 SQL `userRole='admin'`（沿用 SEC-04 口径）。D-5 漏洞清单 v1.15（BUS-03 关闭、未关闭 20→19、低 8、下一优先项 BUS-04）、根 plan v3.9.17、前端文档 v1.13、F6 检查单注记；不改 `ErrorCode`/前端/DTO 字段/`pom.xml`/`application*.yml`/`sql/`；不 commit。

---

## 0. 实施顺序

```
T1 NotificationServiceImpl 正文校验 + NotificationSendRequest Javadoc
T2 ActivityCategoryServiceImpl.validCategory 错误码 40400→40000 + 接口注释
 → T3 新增/补充单测（NotificationServiceTest N10、ActivityCategoryServiceTest 新用例）
 → T4 定向测试 → 全量测试 → 打包
 → T5 dev jar 启动 + T-BUS03-01..03 HTTP 取证
 → T6 清理与收尾（bus03 用户/通知/活动、测试通知、Redis、停 jar、DB/端口对账、凭据复扫）
 → T7 写 build / 勾选 task / 回写根 plan、漏洞清单、前端文档、F6 检查单 / 汇报
```

---

## 1. 任务清单（可勾选）

### T1 通知正文校验（D-1）

- [x] `src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java`：`sendNotifications` 在 title 校验后、notifyType 校验前增加 content 校验：`StringUtils.isBlank(content)` → 40000「通知内容不能为空」；`content.length() > CONTENT_MAX_LENGTH` → 40000「通知内容不能超过 1024 个字符」；方法 Javadoc/注释同步
- [x] `src/main/java/com/yupi/springbootinit/model/dto/notification/NotificationSendRequest.java`：仅更新类 Javadoc 服务端口径与 `content` 字段注释（必填非空白、≤1024、超限 40000；字段类型不变）

### T2 非法分类错误码（D-2）

- [x] `src/main/java/com/yupi/springbootinit/service/impl/ActivityCategoryServiceImpl.java`：`validCategory` 中 `category == null` 改为 `ErrorCode.PARAMS_ERROR`，提示「活动分类不存在」
- [x] `src/main/java/com/yupi/springbootinit/service/ActivityCategoryService.java`：`validCategory` 注释由「不存在抛 40400」改为「不存在抛 40000」（仅注释）

### T3 自动化测试（D-3）

- [x] `src/test/java/com/yupi/springbootinit/service/NotificationServiceTest.java` 新增 `n10_adminSend_contentValidation`：content=null / `"   "` / 1025 字符 → 40000 且按唯一标题零写入；1024 字符边界 → `written=1`、落库正文长度 1024（收集 id 供 `@AfterEach` 逻辑删）；类 Javadoc 补 N10
- [x] `src/test/java/com/yupi/springbootinit/service/ActivityCategoryServiceTest.java` 新增 `testValidCategoryInvalidReturnsParamsError`：`validCategory(9999999L)` → 40000「活动分类不存在」；`validCategory(null)` → 40000「请选择活动分类」；`validCategory(1L)` 返回 id=1；类 Javadoc 补第 3 条
- [x] 既有 N1 截断、N8 参数矩阵、分类用例保持通过

### T4 定向/全量测试与打包

- [x] 定向：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; CASP_DB_PASSWORD=<本机 env> ./mvnw.cmd test -Dtest='NotificationServiceTest,ActivityCategoryServiceTest' > target/bus03-targeted-test.log 2>&1`，全绿
- [x] 全量：`./mvnw.cmd test > target/bus03-full-test.log 2>&1`，记录 `Tests run/Failures/Errors/Skipped`，0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）
- [x] 打包：`./mvnw.cmd package -DskipTests > target/bus03-package.log 2>&1`，记录 jar 字节/SHA256

### T5 HTTP 取证（D-4）

- [x] 证据目录 `target/bus03-http/`；`CASP_DB_PASSWORD=<本机 env>` 后台启 dev jar（8101，`target/bus03-app.log`），等待 `Started`
- [x] 注册 `bus03adm<ts>`（SQL `userRole='admin'` 后登录）与 `bus03stu<ts>`（普通用户），token 仅内存
- [x] `T-BUS03-01`：admin `/notification/send` 合法标题 + content `""` / `"   "` / 缺失 / 1025 字符 → 均 `40000`（对应文案），DB 通知对应用户无新增；证据 `T-BUS03-01-content-invalid.txt`
- [x] `T-BUS03-02`：admin 合法发送（接收人 stu，标题+正文）→ `code=0 data=1`；空白标题 `"   "` → `40000`「通知标题不能为空」；DB 核对新增 1 条；证据 `T-BUS03-02-valid-and-title.txt`
- [x] `T-BUS03-03`：stu `POST /activity/add` 完整合法 payload + `categoryId=999999` → `40000`「活动分类不存在」；`categoryId=1` → `code=0`；证据 `T-BUS03-03-category.txt`
- [x] `T-BUS03-04`：stu `/notification/send` → `40101`；匿名 `/notification/send` → `40100`；api-docs 65 键；清理与基线对账；证据 `T-BUS03-04-cleanup.txt`

### T6 清理与收尾

- [x] 停 jar（StopCommand），`netstat` 确认 8101 无 LISTENING
- [x] 逻辑删除临时通知（接收人 stu）、临时活动、临时用户（bus03 前缀）；测试新增活跃通知（`createTime >= 2026-12-24`）逻辑删除回 428；`operation_log` 只增记录；残留扫描 0
- [x] Redis 本轮会话键精确清理；MySQL 3306 / Redis 6379 存活；8101 空闲
- [x] 证据/日志凭据复扫（无口令/token）；删除临时脚本

### T7 文档回写与汇报（D-5）

- [x] 写同前缀 `BUS-03-notify-category-10-30-55-build.md`（§0–§11）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.17（表头/当前阶段/关联文档/§2.1/§2.2/§2.3/§2.4/§7/§10/§11/§12）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.15：BUS-03 移入 §1 已修复、§4 移除、未关闭 20→19（低 8）、表头基线/§6 修复顺序（下一优先项 BUS-04）/§7 附录
- [x] 更新 `doc/2026-12-18/前端开发文档.md` v1.13（OBS-F5-05 已修复注记 + 通知正文必填/≤1024、非法分类 `40000` 口径，前端零改动）、`target/fx-http/F6-release-checklist.md` OBS-F5-05 注记
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
