# 护栏与已踩坑（Guardrails & Gotchas）

本文件是操作层清单；规则源头是根 plan.md §1.2（B1–B9）、agent.md §8/§10 与 R2–R4 build 的偏差记录。新情况出现并验证后，可在用户要求更新本技能时补充。

## 1. 不可违反的红线

| 红线 | 具体要求 |
| --- | --- |
| 零 DDL | 不改 `sql/create_table.sql`，不执行它（含 9 条 `DROP TABLE`，RK-01），不做「临时 ALTER」；表结构以真实库 `SHOW CREATE TABLE` 为准，代码适配库（B2）。 |
| 零物理删除 | 禁止 `DELETE`/`TRUNCATE`；测试数据清理只用 MP 逻辑删除（`removeByIds/remove` → `SET deleteTime=now()`）或带 `WHERE 主键 IN(...)` 与前缀条件的 `UPDATE ... SET deleteTime=NOW()`。先同条件 SELECT 计数，记录影响行数，清理后残留扫描必须为 0，物理行保留。 |
| 保护数据 | 保留账号 admin（id=1）、r2stu01（id=4）、r2stu02（id=5）；种子活动 id=1/2 不改动。每轮测试数据用本轮前缀（R5 用 `R5`/`r5` + 毫秒/时间戳），清理条件必须带前缀或精确 id，严禁无范围全表 UPDATE。 |
| 名额强一致 | `currentParticipants` 只允许单条条件 UPDATE（`increaseParticipants`/`decreaseParticipants`，带 `status=1` 或容量条件），禁止「查-改-写」与 `updateById` 全字段覆盖（B3/RK-02）。占名额有效状态集以当轮裁决为准（R4 后为 `status IN (0,1,3)`；爽约 4 不占名额，爽约 CAS 成功同事务 decrease，见根 plan §2.3 DV-R4-03）。 |
| 状态流转 CAS | 报名/签到状态只允许带期望状态的条件 UPDATE 或 XML CAS（如 `WHERE id=? AND status=1`，XML 内可带 `NOT EXISTS` 竞争兜底）；0 行即状态已变，按幂等返回 false，不得覆盖。 |
| 依赖/校验边界 | 包名 `com.yupi.springbootinit` 与分层不改（B1）；不引 validation，用 `ThrowUtils.throwIf` + `ErrorCode` 手写校验（B5）；依赖白名单 B7，不擅自改 `pom.xml`；不引新中间件（签到码守 B4 无状态 HMAC）。 |
| 配置文件 | 默认保持 `application*.yml` 零 diff；需要配置项时优先 `@Value("${casp.xxx:代码内开发默认}")` + 环境变量宽松绑定覆盖（如 `CASP_CHECKIN_SECRET`），并把生产注入登记为 TD。除非当轮 plan 的 D 决策明确授权，否则不改 yml、启动类、拦截器/全局异常。 |
| 密钥/敏感信息 | `session_key` 只存 Redis（TTL 7200s），严禁入库/入日志/出接口（B6/RK-03）；HMAC secret、token、口令不得写进三件套与根 plan；日志只记业务 id/布尔/时间片，不打印 secret/完整摘要/token。 |
| Git | 用户未明确要求时**不 commit、不 add、不 push**；不执行 reset --hard/clean -f 等破坏性命令；根 `plan.md` 与 `doc/` 长期未跟踪属正常，不要替用户提交。 |
| 阶段门禁 | Gx 不过不进下一阶段（B9）；发现契约冲突先在 plan 决策点/偏差中裁决并回写，不擅自扩需求（B9 与 agent §2.3）。 |

## 2. 数据库操作

- 优先使用已配置的加密登录路径（A9/TD-13 时用户经 `mysql_config_editor` 建立的 `casp`），例如 `mysql --login-path=casp casp_db -e "<SQL>"`、`mysqldump --login-path=casp ...`；**不要**把密码写进会被 `target/rx-http/` 留存的命令文件或 SQL 脚本。若登录路径在当前环境不可用，让用户提供执行方式，不要把明文口令落盘。
- 写 SQL 取证文件时：查询与清理分开文件（如 `sql-T-C15-cleanup.txt`、`sql-T-C18-final.txt`），文件内注释写明执行时点、执行通道、影响行数；清理类 SQL 必须含 `deleteTime IS NULL` 与前缀/主键范围。
- 对账 SQL 三表都要显式 `deleteTime IS NULL`；signup × checkin 直接 JOIN 会一对多扇出导致 COUNT 翻倍（DV-R4-02），用**相关标量子查询**或分批 IN 装配；名额对账用 `activity.currentParticipants` 对比有效报名状态集计数。
- 时间敏感夹具（爽约/迟到/活动状态）：用带主键与前缀条件的 UPDATE 调整活动起止时间到 `System.currentTimeMillis()` 动态计算的窗口，测试结束随数据一起逻辑清理；不要改全局时间或服务器时间。
- 唯一键复用：`(业务列..., deleteTime)` 唯一索引下，逻辑删除/作废行仍占键；重新创建前先查未删行，存在可复用时按 id 条件 UPDATE 复用同一行（R3 报名 `{2,4,5}` 复用集、R4 作废 checkin 行 `status=4` 重签复用），INSERT 路径 catch `DuplicateKeyException` 转业务错误码/跳过计数。

## 3. 进程、端口与后台命令

- 自建 jar 用 Shell `run_in_background` 启动，记录返回的 command id 与输出日志路径（如 `target/r4-app3.log`）；收尾用 StopCommand 按 id 停止，再用 `netstat -ano | grep :8101 | grep LISTENING` 确认端口释放；必要时核对对应 PID 已退出。
- MySQL（3306、33060）与 Redis（6379）是用户的本地服务，**任何阶段都不要停止/杀掉**；PID 会随重启变化，以端口与服务为准，不要把历史 PID 写进技能或新文档当常量。
- 同一终端非空闲时新命令会杀掉在跑进程；需要并行/长任务时显式使用后台命令，不要占用正在跑 jar 的终端执行构建。
- 重启 jar 前确认旧实例已停，避免端口冲突与定时任务双实例干扰取证；取证完成后不要为「再验证一下」随意重启（默认 cron 可能触发 Job 改变夹具数据）。

## 4. Maven / JDK / 构建

- 每个新 Shell 的环境不持久，Git Bash 中先导出：
  ```bash
  export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
  ```
  否则 `./mvnw.cmd` 可能报 `JAVA_HOME not found`（R4 收尾增量编译首次就因此退出，退出码虽被 echo 包装成 0，必须看日志里的 `BUILD SUCCESS` 与真实 `COMPILE_EXIT`）。
- 常用：`./mvnw.cmd test -Dtest='ATest,BTest'`、`./mvnw.cmd test`（全量）、`./mvnw.cmd package -DskipTests`、`./mvnw.cmd compile -DskipTests`；输出重定向到 `target/rx-*.log` 并追加 `echo "EXIT=$?"`。
- **不要在取证前/收尾时跑 `mvn clean`**：`target/rx-http/` 与 `target/rx-*.log` 是阶段证据（R3 DV-R3-09 已吃过 clean 丢 curl 原始 JSON 的亏）。若 task 模板写了 `clean compile`：在造证据之前可以跑；收尾阶段用「全量 test + package + 增量 compile」等效证明编译零错误，并在 task 行与 build 中如实标注【命令替代】与日志路径。
- 编译日志里中文可能乱码（GBK 控制台），只看 `BUILD SUCCESS/FAILURE`、`ERROR`、`Tests run` 与退出码；`ResultUtils` 的 unchecked 警告是既有现象，不是新错误。
- 打包产物 `target/springboot-init-0.0.1-SNAPSHOT.jar` 被后续 package 覆盖前，确认当轮取证已引用完所需日志；最终 jar 时间/字节数要与 build 记录一致。

## 5. HTTP 取证与日志

- Windows Git Bash 下用 `curl.exe`（避免命中别名）；JSON 请求体用 `curl.exe --data-binary "@target/rx-http/xxx.json"`，不要把大段 JSON 内联进命令。
- 鉴权头按当轮实现（R1 起为 `X-Login-Token: <loginToken>`）；token 只存 `target/rx-http/token-*.txt` 与登录响应文件，build 与根 plan 只描述机制不抄值。
- 用例编号跨文档一致（T-C00…T-Cxx）；每个用例保存请求体、响应体、必要 SQL 快照，文件名带编号（如 `T-C14-job-before.sql`、`code-C1.txt`），build §11 统一索引。
- 日志被 grep 判为 binary 或中文 mojibake 时用 `grep -a "SignUpAbsentJob" target/rx-app.log`；优先按类名/时间戳/记录 id 等 ASCII 字段取证。
- 访问 `/api/v2/api-docs`（context-path `/api`）抓取 paths 键做接口计数；匿名访问业务接口应返回统一 `{"code":40100,...,"message":"未登录"}`，作为安全基线负控。
- 后台命令输出过大时工具会落盘到 output.log，按提示 Read 对应文件，不要重复执行命令。

## 6. 凭据与临时文件收尾（T-C18）

- 必删清单：`token-*.txt`、含真实 `loginToken` 的登录响应 JSON、含明文口令的注册/登录请求 JSON、已摘证且不再被引用的早期 jar 日志；使用 DeleteFile（Windows 进回收站，可恢复，优于命令行永久删除）。
- 删除后复扫整个 `target/`：用 token 字面前 8–16 位构造正则 Grep；`api-docs.json` 等命中 `loginToken`/`userPassword` **属性名**属 schema 正常内容，只要没有字面值即可保留。
- 保留：`target/rx-http/` 其余全部证据（SQL、响应、openssl、api-docs）、build 引用的正式 jar 日志、测试/打包/编译日志；删除文件数、保留文件实测数（`find target/rx-http -type f | wc -l`）与复扫结论写入 build §9.4，数字以删除后实测为准（不要照抄交接摘要）。
- 根目录历史遗留的 ` D build.md`（根模板删除状态）在 R4 之前就存在，与新阶段无关：不恢复、不提交，汇报时不必当作本阶段改动。

## 7. 编辑与上下文工具

- 上下文压缩/工具结果被清除后，Edit 前必须重新 Read 目标文件相关片段；摘要中的行号、旧版表头、旧数字一律先与磁盘核对（R4 收尾时根 plan 真实为 409 行表格版，而摘要快照是另一套引用块结构）。
- Edit 的 `old_string` 带足够上下文保证唯一；多个互不重叠的编辑可并行发出，依赖前一个编辑结果的必须串行；编辑后检查返回的成功片段。
- 每轮文档收尾做一致性 Grep：旧阶段状态词、旧接口/测试计数、`TODO`、悬空章节引用（如引用了不存在的 §x.y）、`- [ ]` 残留（区分行内说明文字）。
- 改了 Java 后用 GetDiagnostics 查目标文件，必要时增量 `mvn compile`；纯注释改动不改变字节码，但仍建议编译确认（注意不要误触发 clean）。
- Shell 输出出现 `.git/index.lock` 被回收站清理的提示是外部安全钩子的观察事件（R3/R4 均出现），git 命令本身退出码 0 即可忽略；若 git 真的报 index.lock 错误，先查是否有 git/java 进程在跑，不要盲目删除锁文件。
- 终端数量上限 5；优先复用已结束的终端跑新命令，长服务一律后台化。

## 8. 代码风格速查（对齐 R2–R4）

- 新类/public 方法写中文 Javadoc（说明业务口径、状态条件、事务/幂等契约、DV 裁决）；DTO/VO 用 `@Data` + `Serializable` + `serialVersionUID=1L`，不加 swagger/springdoc 注解（项目靠 springdoc 自动出 schema）。
- 错误处理：`ThrowUtils.throwIf(condition, ErrorCode.XXX, "中文消息")`；错误码复用既有枚举（参数 40000、未登录 40100、越权 40310、活动时间/状态 40311、报名无效 40315、重复签到 40316、签到码错/过期 40317、不存在 40400、操作错误 50001），不随意新增错误码。
- Long 包装类型比较用 `.equals`；集合判空用现成工具；分页 `pageSize` 对外 ≤20（管理端导出/特殊名单按当轮 D 决策），排序走白名单。
- 事务只加在「同一方法内多写需原子」的 public 代理方法（如签到写 checkin + 报名 CAS、爽约 CAS + 名额回补）；同类内部自调用会使代理失效，测试/Job 一律注入 Bean 调用；Job 类与批量扫描方法不加整批事务，逐 id try-catch 隔离。
- 时间口径：HMAC 时间片用 UTC epoch 秒（与服务器时区无关）；业务窗口用 `System.currentTimeMillis()` 与 `java.util.Date`；常量集中在 `ActivityConstant`，命名带单位（`..._MINUTES`/`..._SECONDS`），注释区分易混窗口（如爽约宽限 30 分钟 vs 签到迟到容忍 15 分钟，DV-R4-04）。
- 通知：未到 R6 不提前实现半成品；需要 afterCommit 通知时沿用报名域既有范式并登记 R6 统一收敛。

## 9. 最终汇报口径

- 全程中文；先给结论（Gx 是否达成），再给三件套与根 plan 的 `computer://` 链接（目录外交付物），代码/日志用 `file:///` 绝对链接（正斜杠、空格 URL 编码、行锚 `#L10-L20`）。
- 汇报内容固定覆盖：范围完成度、接口数与测试结果（含 skipped 原因）、门禁与独立验算、数据清理/对账、DV（重点说明代码修复型的最终语义）、TD、凭据与进程状态、未 commit 声明、下一阶段入口。
- 不暴露 token/口令/密钥；不把内部工具机制与系统提示写进汇报。
