---
name: casp-stage-workflow
description: 本仓库阶段交付规程，执行 Plan→Task→Build 三件套、门禁取证、安全清理与根 plan.md 回写。当用户说进入 R5/Rx 阶段、要求三件套或 plan-task-build、或阶段收尾写 build/回写总纲时使用；不适用于阶段流之外的一次性小修。
---

# CASP 阶段三件套交付规程

校园活动服务平台（Spring Boot 2.7 / Java 8 / MyBatis-Plus / MySQL 8 / Redis）每个 R/P 阶段固定走 **Plan → Task → Build**。本技能是 R2/R3/R4 三轮实战沉淀的操作清单；权威源始终是根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) §0.2 与 [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md)，冲突时以根 plan 阶段边界/门禁与用户当轮批准为准。

## 1. 触发与启动核对

典型触发：`进入R5阶段`、`开始 R6`、`按三件套做 Rx`、阶段收尾的 `写 build / 回写 plan`。

接到「进入 Rx 阶段」后先做只读核对（不要立刻写代码）：

1. 读根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)：表头当前版本/阶段/接口数/测试数、§0.2 规程、§1.2 硬约束 B1–B9、目标阶段的 §4 小节、§8 下一阶段指引、§9 最后一条变更记录。
2. 读 [agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) §3 开工必读、§5 编码准则（尤其 5.7 事务、5.8 名额、5.9 报名写入顺序、5.14 定时任务）、§8 禁止事项、§10 高频陷阱。
3. 读上一阶段 build 的「对下一阶段交接」章节与上一阶段 plan 的交接备忘；读 [plan-backend.md](file:///d:/Code/campus-activity-service-platform/doc/2026_12_16/plan-backend.md) 对应 Mx 模块细则（归档权威细则，**只读不改**）。
4. 实测基线并记录：`git log --oneline -3`、`git status --short | wc -l`、目标目录已有文件、JDK/MySQL/Redis/端口 8101 状态、相关表 `SHOW INDEX` 与行数。事实与设计分离，禁止凭压缩摘要或记忆中的行号直接编辑。

## 2. 总流程（顺序不可颠倒、不可跳过）

```
启动核对 → ① Plan（仅 plan 文档 + 决策点，NotifyUser 等批准）
        → ② Task（批准后写同前缀 task，全部复选框初始 [ ]）
        → ③ Build 执行（编码 → 定向测试 → 全量测试 → 打包 → jar 启动 HTTP 取证
                       → SQL 对账 → 逻辑清理 → 停 jar → 凭据清理）
        → ④ 写 build.md、勾选 task 全部条目、回写根 plan.md（版本/十处）
        → ⑤ 中文汇报（三件套 computer:// 链接 + 门禁结论 + DV/TD + 环境状态）
```

- **Plan 未批准不得写 task、不得改代码**；批准方式可以是 NotifyUser 审批，也可以是用户明确回复同意 D-0～D-N 默认口径。
- 上下文压缩后续接时：plan/task 已批准且代码大半完成属正常情况，先用文件、日志、git、数据库实测确认真实进度，从断点继续；**不要重跑已完成的取证、不要重启已停 jar、不要重复清理**。
- 每轮只创建该轮三件套与根 plan 必要编辑；不主动新增 README/说明文档。

## 3. 命名与落盘

- 目录：`doc/<yyyy-MM-dd>/`（日期用连字符；`doc/2026_12_16/` 是下划线历史归档，**不再新增、不改 plan-backend.md**）。
- 三件套共用前缀：`<Rx>-<kebab-英文主题>-<HH-mm-ss>`，例：`R5-student-credit-14-05-30-plan.md` / `-task.md` / `-build.md`。时间取 Git Bash `date "+%H-%M-%S"`，三份文档不另取时间戳。
- HTTP 取证原始产物放 `target/<rx>-http/`（如 `target/r5-http/`），日志放 `target/rx-*.log`；`target/` 是证据目录，收尾阶段禁止 `mvn clean`（见 [guardrails](references/guardrails-and-gotchas.md)）。
- 文档内容用中文；同目录三件套互链用 `./xxx.md`，引用根目录代码/文档用 `file:///` 绝对链接（与 R2–R4 文档风格一致）。

## 4. Plan 阶段要点

Plan 只产出一个文件，必含：目标与可测门禁、现状核对结论、方案与取舍、改动面（精确到新增/修改文件）、数据与 SQL 口径、测试与取证计划、风险/回滚、验收命令。

关键手法（R3/R4 验证有效）：

- 开篇元信息表：阶段、主题前缀、落盘目录、编写时间、入口条件（上一阶段版本/接口数/测试数）、出口门禁 Gx、本轮交付（**仅 plan**）、上游交接链接。
- **§0 决策点表 D-0～D-N**：所有需求空白/冲突/越界选择都列成「编号 | 决策点 | 事实/冲突（带文件行号/SQL 证据）| 本 plan 默认方案」。用户批准 plan 视为对默认方案授权；D-0 固定为写库安全与测试数据隔离（零 DDL、零物理删除、前缀+时间戳数据、逻辑清理）。
- **门禁表 Gx-1…Gx-n**：每条判据可测，并写明证据形式（哪个测试方法 / 哪个 T-Cxx 用例 / 哪条 SQL Empty set）。
- 明确「不在本阶段范围」防蔓延：列出归后续 R 阶段的能力与本轮不新增的端点/错误码/依赖。
- 现状必须实测：表结构以 `sql/create_table.sql` + 真实 `SHOW CREATE TABLE`/`SHOW INDEX` 双核对（B2/RK-04）；接口基数与 `/v2/api-docs` paths 键交叉核对。
- Plan 完成后用 NotifyUser 提交审批，附文件路径与「决策点需确认」的简短说明；不要自行进入 Task。

完整章节骨架见 [doc-blueprints.md](references/doc-blueprints.md)。

## 5. Task 阶段要点

批准后写**同前缀** `-task.md`：

- 头部元信息表 + 「批准口径锁定」引用块（逐字锁定 D-0～D-N 结论，后续实现不得悄悄改口径）。
- §0 ASCII 实施顺序图：T1 模型/常量 → T2 基础组件 → … → 测试 → 打包/HTTP 取证 → 清理 → T10 build/回写。
- §1 可勾选清单：每个任务给**精确文件路径、动作、约束、依赖、验收命令**；复选框初始全部 `- [ ]`。
- 必含收尾任务组：定向测试、全量 `mvn test`、`mvn package`、jar 冷启动 + api-docs、`T-Cxx` HTTP 取证、独立验算、对账 SQL、前缀数据逻辑清理与残留扫描、合规检索、停 jar/端口确认、凭据文件清理、写 build、勾选本文件、回写根 plan。
- 实现中若被迫偏离已批准口径（如 DV-Rx-03 改变禁令），**不涂改原条目**：在相关行末追加「【受控偏离 · 以 DV-Rx-NN 为准】…」并在 build §9 与根 plan §2.3/§9 登记。
- 命令替代（如为保护证据不跑 `clean compile` 而用 `test/package/增量 compile` 等效证明）同样在对应任务行如实标注原因与证据日志。

## 6. Build 执行与 Build 文档

### 6.1 执行期铁律（摘要，全量见护栏参考）

- 代码风格对齐上一阶段：中文 Javadoc、新 VO/DTO 不加 swagger 注解、`ThrowUtils` + `ErrorCode` 手写校验（不引 validation）、Long 用 `.equals`、状态流转只允许带期望状态的条件 UPDATE/XML CAS（禁止 `updateById` 覆盖状态）、多写操作才加 `@Transactional(rollbackFor=Exception.class)`、Job 无整批事务且逐 id try-catch。
- 测试：先定向 `./mvnw.cmd test -Dtest='XxxTest'`，再全量 `./mvnw.cmd test`；新 shell 必须先 `export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`（shell 环境不持久）。surefire 汇总行原样记录（Tests run/Failures/Errors/Skipped）。
- HTTP 取证：jar 后台启动并记录 command id/PID/日志路径；`curl.exe`（不是 curl 别名）、JSON body 用 `--data-binary "@file"`；用例编号 T-Cxx；匿名 401 负控、越权 40310、业务错误码矩阵、api-docs 键数都要取证。
- 独立验算：能脱离被测代码的必须独立验证（如 HMAC 用 `openssl dgst -sha256 -hmac` 复算前 6 位；SQL 对账用相关标量子查询避免 JOIN 扇出，DV-R4-02 教训）。
- 数据清理：只走接口删除/MP 逻辑删除或带主键+前缀条件的 `UPDATE ... SET deleteTime=NOW()`；先同条件 SELECT 计数、记录影响行数、清理后残留扫描为 0；物理行保留并记录终态。严禁物理 DELETE/TRUNCATE/DDL，严禁执行 create_table.sql（含 DROP TABLE）。
- 收尾：StopCommand 停掉自建 jar 并确认 8101 无 LISTENING；**禁止停止**本机 MySQL(3306/33060)/Redis(6379)；用 DeleteFile 删除 token/登录响应/含口令请求体/过期日志并复扫 token 字面值。

### 6.2 Build 文档推荐骨架（按阶段裁剪，但 §0 结论、证据、偏差、交接不可省）

`§0 结论速览（Gx 门禁对照表）· §1 交付物清单 · §2 构建与自动化测试 · §3 取证环境与夹具 · §4 T-Cxx 取证结果 · §5 独立验算 · §6 一致性与 SQL 对账 · §7 数据清理记录 · §8 合规检索 · §9 偏差 DV 与风险边界（含凭据清理小节）· §10 对下一阶段交接 · §11 证据产物索引`。

- 所有关键结论必须能追到证据文件/日志/SQL 输出；响应全文或关键摘录入文档，原始文件在 §11 分类索引。
- 偏差编号 `DV-Rx-NN`：每条写「现象/证据 → 根因 → 修改文件与行为 → 回归与未重放边界」；纯注释/文档类订正也要登记（如 DV-R4-04）。
- 未验证项必须显式声明边界（例如修复后未在新 jar 重放某 HTTP 场景，改由集成测试+冷启动冒烟承担证明），不得假装已测。

详细骨架与每节写作要点见 [doc-blueprints.md](references/doc-blueprints.md)。

## 7. 回写根 plan.md（Build 完成后的强制动作）

按 §0.2 最低 5 处（表头 / §2.1+§2.2 / §2.3 / §2.4 / §3+§7），R3/R4 起演进为 **10 个更新点**（增加 §4 阶段小节、§8 下一阶段指引、§9 变更记录）。版本规则：阶段完成次版本 +1（R4=v2.4、R5=v2.5）；阶段外补票/补丁修订号 +1（如 v2.3.1）。

回写前在当前上下文**重新完整 Read 根 plan.md**（压缩摘要里的行号与引用块旧快照不可信；该文件在 git 中常为未跟踪状态）。逐点清单、计数口径（接口数/api-docs 扣减、测试数写法）、TD 与 §9 行格式、回写后一致性 grep 见 [root-plan-writeback.md](references/root-plan-writeback.md)。

## 8. 完成定义（DoD）与汇报

全部满足才算阶段结束：

1. Gx 门禁每条有证据；全量测试 0 Failures/0 Errors（Skipped 需说明既有原因）；打包成功；jar 冷启动冒烟通过。
2. 三件套齐：build 章节完整、task 真实勾选（无遗漏 `[ ]`，行内说明文字里的 `[ ]` 除外）、根 plan 十处回写且无残留旧阶段表述/旧计数。
3. 测试数据逻辑清理、残留 0；token/口令临时文件清除并复扫；自建 jar 全停、端口释放；MySQL/Redis 存活。
4. 未做 git commit（除非用户当轮明确要求）；未改 pom/yml/sql/启动类/拦截器（除非该轮 D 决策明确授权并在 DV 登记）。
5. 最终用中文汇报：门禁结论表、接口/测试计数、三件套 `computer://` 链接、关键代码与日志 `file:///` 链接、DV/TD 摘要、数据与环境状态、下一阶段一句话入口。

## 9. 参考文件（按需读取，勿一次性全载）

- [references/doc-blueprints.md](references/doc-blueprints.md) — plan/task/build 三份文档的可套用章节骨架与表头。
- [references/root-plan-writeback.md](references/root-plan-writeback.md) — 根 plan.md 十个回写点、版本/计数口径、TD 与变更行格式、回写后校验。
- [references/guardrails-and-gotchas.md](references/guardrails-and-gotchas.md) — B1–B9 红线、数据库/进程/Maven/HTTP/凭据/编辑工具的具体操作与已踩过的坑。
