# 校园活动服务平台 · P0 最高优先级任务文档（task.md）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | v1.0 |
| 优先级范围 | 仅收录 **P0（最高优先级 / 阻断级）** 任务，共 18 项 |
| 上游依据 | `plan.md`（§2 问题清单 IS-01~IS-04、§4.2–4.3 阶段路线、§8 验收指标） |
| 配套文档 | `plan-backend.md`（业务模块细则）、`plan-wxmini.md`（小程序专项）、`agent.md`（编码规范）、`task-m0-exec.md`（M0 五阶段执行指导，含检查点与风险表） |
| 目标 | 交付一个**可启动、可读写新库、无历史技术债**的工程基线，使 P1–P6 阶段无阻塞开工 |

---

## 1. 文档说明

### 1.1 字段规范

| 字段 | 填写规则 |
| --- | --- |
| 任务ID | `P0-XX`，两位递增，一经分配不复用 |
| 优先级 | 全部为 `P0`；附表内以「紧急度」区分处置先后（`紧急` / `高`） |
| 负责人 | 使用角色代号：**PO**（项目负责人）、**TL**（技术负责人）、**BE**（后端开发）、**QA**（测试）、**DBA**（数据库管理） |
| 预计工时 | 采用**工作量档位**：`S` ≤3 个文件且单点改动；`M` 4–8 个文件或跨 2–3 层；`L` >8 个文件或含并发/外部依赖。档位转人日由 PO 按团队系数换算，不在本文写死工期 |
| 截止时间 | 采用**门禁节点**：`T0`（准备窗）、`T1`（整改窗），并注明"不晚于 G0/G1 放行前"。日历日期由 PO 映射，门禁判据不随排期放宽 |
| 任务描述 | 必须包含执行步骤与范围边界，不写"优化一下""处理相关问题"这类模糊表述 |
| 验收标准 | 必须可由命令、SQL、接口响应或检索结果直接判定，禁止"运行正常"式结论 |
| 依赖项 | 前置任务 ID；无依赖写 `—`。存在**外部阻塞**时在备注中标 `[BLOCK]` |

### 1.2 优先级定义（本文唯一口径）

| 级别 | 判定 | 处置要求 |
| --- | --- | --- |
| **P0** | 导致编译失败、启动失败、登录不可用、数据错误，或阻断后续全部阶段 | 必须完成并复验后，才可进入下一阶段；不允许延期、不允许"带病通过" |
| P1 | 功能可用但语义错误，或污染后续阶段 | 当前阶段内修复 |
| P2 | 规范/可维护性问题 | 本阶段末或下一阶段初修复 |
| P3 | 优化建议 | 待办池 |

> 本文只列 P0。P1/P2/P3 任务见 `plan-backend.md` §7 与 `plan.md` §2.3 问题清单。

---

## 2. P0 判定依据与业务影响

### 2.1 为什么这些任务是 P0

当前工程处于「**库新码旧**」的结构性错位状态，具体表现为四类阻断：

| 编号 | 阻断点 | 若不做，后果 | 受影响功能 |
| --- | --- | --- | --- |
| IS-01 | `User` 实体字段与 `user` 表不一致（实体有 `isDelete`/`unionId`，缺 `studentNo`/`deleteTime` 等） | 每次查询都报 `Unknown column`，**全站 500** | 登录、用户、活动、报名、签到、学分——全部 |
| IS-02 | 主键策略 `ASSIGN_ID`（雪花）与库 `AUTO_INCREMENT` 冲突 | 自增列被写入 19 位雪花值，后续自增跳号甚至溢出 | 全表写入 |
| IS-03 | `post` 域 34 个文件 + ES + 同步 Job 仍存活，但三张表已删除 | 任何调用报未知表；新成员误以为业务是"帖子社区" | 编译期无感、运行期爆炸 |
| IS-04 | 口令为 `MD5(SALT+pwd)`，库与安全规范要求 BCrypt | 安全合规不达标；小程序/Web 登录口径混乱 | 账号体系 |

### 2.2 业务影响量化

| 维度 | 影响 |
| --- | --- |
| 用户可见 | 应用启动后任何页面请求 500，产品完全不可用 |
| 数据安全 | 明文等价 MD5 口令；后续无法平滑迁移到 BCrypt 而不影响存量账号 |
| 交付进度 | P1–P6 共 47 个工作包全部依赖本基线；基线不通 = 全部返工 |
| 上线风险 | 小程序上线前必须完成基线，否则微信登录写库即失败 |

### 2.3 紧急程度

**全部 P0 任务必须在 G1 门禁放行前 100% 完成并复验。** 处置顺序按第 4 章依赖图执行，其中 `P0-07 / P0-08 / P0-09 / P0-12` 为四条并行主干，任一未完成则 G1 不予放行。

---

## 3. 任务总览

| 任务ID | 优先级 | 紧急度 | 任务名称 | 负责人 | 预计工时 | 截止时间 | 依赖项 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| P0-01 | P0 | 紧急 | 环境版本核对 | BE | S | T0 / G0 前 | — |
| P0-02 | P0 | 紧急 | 数据库全量备份与可恢复验证 | DBA | S | T0 / G0 前 | P0-01 |
| P0-03 | P0 | 紧急 | 代码分支与基线快照 | TL | S | T0 / G0 前 | — |
| P0-04 | P0 | 紧急 | 建库脚本执行授权确认 | PO | S | T0 / G0 前 | P0-02 |
| P0-05 | P0 | 紧急 | 问题台账与改造前基线存档 | QA | S | T0 / G0 前 | P0-03 |
| P0-06 | P0 | 高 | 长周期外部依赖申请启动 | PO | S | T0 / G0 前 | — |
| P0-07 | P0 | 紧急 | 逻辑删除改造为 `deleteTime` | BE | M | T1 / G1 前 | P0-05 |
| P0-08 | P0 | 紧急 | 主键策略改为 `IdType.AUTO` | BE | S | T1 / G1 前 | P0-07 |
| P0-09 | P0 | 紧急 | 用户域结构与 DDL 对齐 | BE | L | T1 / G1 前 | P0-07 |
| P0-10 | P0 | 紧急 | 口令算法升级为 BCrypt | BE | M | T1 / G1 前 | P0-09 |
| P0-11 | P0 | 高 | 微信死链路清理 | BE | S | T1 / G1 前 | P0-09 |
| P0-12 | P0 | 紧急 | `post` 域死代码清除 | BE | L | T1 / G1 前 | P0-05 |
| P0-13 | P0 | 高 | MyBatis-Plus 插件补齐 | BE | S | T1 / G1 前 | P0-07 |
| P0-14 | P0 | 高 | 日期序列化统一 | BE | S | T1 / G1 前 | — |
| P0-15 | P0 | 高 | 枚举、错误码与常量基线 | BE | M | T1 / G1 前 | — |
| P0-16 | P0 | 高 | 文件上传业务类型扩展 | BE | S | T1 / G1 前 | — |
| P0-17 | P0 | 紧急 | 九实体 + 九 Mapper 落地 | BE | L | T1 / G1 前 | P0-08、P0-13、P0-15 |
| P0-18 | P0 | 紧急 | 建库执行与种子账号登录验证 | DBA | M | T1 / G1 前 | P0-04、P0-10、P0-17 |

**统计**：18 项，其中 `S` 档 10 项、`M` 档 5 项、`L` 档 3 项；并行主干 4 条。

---

## 4. 依赖关系与关键路径

```mermaid
flowchart TD
    A[P0-01 环境核对] --> B[P0-02 数据备份]
    B --> D[P0-04 执行授权]
    C[P0-03 分支快照] --> E[P0-05 台账与存档]
    F[P0-06 外部申请]:::ext

    E --> G[P0-07 逻辑删除]
    G --> H[P0-08 主键 AUTO]
    G --> I[P0-09 用户域对齐]
    I --> J[P0-10 BCrypt]
    I --> K[P0-11 微信死链路]
    E --> L[P0-12 删 Post 域]

    G --> M[P0-13 插件]
    N[P0-14 日期]:::solo
    O[P0-15 枚举错误码]
    P[P0-16 文件类型]:::solo

    H --> Q[P0-17 九实体九 Mapper]
    M --> Q
    O --> Q

    D --> R[P0-18 建库与登录]
    J --> R
    Q --> R

    classDef ext fill:#fff4e6,stroke:#d97706
    classDef solo fill:#eef6ff,stroke:#2563eb
```

**关键路径**：`P0-01 → P0-02 → P0-04 → P0-18`、`P0-03 → P0-05 → P0-07 → P0-09 → P0-17 → P0-18`。
**可并行**：`P0-12`、`P0-14`、`P0-15`、`P0-16` 与主干无文件重叠，可同时开工。
**禁止并行**：`P0-07` 与 `P0-17`（后者依赖逻辑删除配置）；`P0-09` 与 `P0-11`（同一批文件，需顺序提交）。

---

## 5. 任务明细

### P0-01 环境版本核对

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-01 |
| 优先级 | P0（紧急） |
| 负责人 | BE |
| 预计工时 | S |
| 截止时间 | T0，G0 放行前 |
| 依赖项 | — |

**任务描述**

核对本地/开发环境的编译与数据库工具链版本，确认满足项目基线要求。

1. `java -version` 确认 JDK `1.8.x`（项目配置 `java.version=1.8`，不可用 11/17 直接编译）。
2. `mvn -v` 确认 Maven 3.6+ 且内置 JDK 指向 1.8。
3. `mysql --version` 确认 MySQL 8.0+（DDL 使用 `utf8mb4_unicode_ci`、`CURRENT_TIMESTAMP ON UPDATE`、`ALGORITHM=INPLACE`）。
4. 确认 MySQL 账号具备 `CREATE / DROP / ALTER / INDEX / INSERT` 权限（`SHOW GRANTS`）。
5. 将四条命令的原始输出粘贴进执行记录。

**范围边界**：只做版本与权限核对，不修改任何环境变量、不升级本地 JDK。

**验收标准**

- [ ] 存在一份执行记录，含 `java -version`、`mvn -v`、`mysql --version`、`SHOW GRANTS` 四段原始输出。
- [ ] JDK 版本号以 `1.8` 开头；MySQL 主版本号 ≥ 8。
- [ ] `SHOW GRANTS` 输出包含 `CREATE`、`DROP`、`ALTER`、`INDEX` 四项权限。
- [ ] 任一不满足时，记录中明确写"已阻塞，需升级环境"，不得继续后续任务。

**备注**：若本机无 `mysql` 客户端（当前 `PATH` 中未找到），改用 Navicat 执行 `SELECT VERSION()` 并截图，视为等效证据。

---

### P0-02 数据库全量备份与可恢复验证

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-02 |
| 优先级 | P0（紧急） |
| 负责人 | DBA |
| 预计工时 | S |
| 截止时间 | T0，G0 放行前 |
| 依赖项 | P0-01 |

**任务描述**

对 `casp_db` 做逻辑备份并**实际验证可恢复**，因为后续 `P0-18` 执行的建库脚本包含 `DROP TABLE IF EXISTS`，误执行不可逆。

1. 执行 `mysqldump -h127.0.0.1 -P3306 -uroot -p --single-transaction --routines --triggers casp_db > casp_db_backup_YYYYMMDD.sql`。
2. 校验备份文件大小 > 0 且含 `CREATE TABLE` 语句（`Select-String "CREATE TABLE" 备份文件` 计数 = 9）。
3. 在临时库 `casp_db_verify` 中 `source` 该备份，执行 `SHOW TABLES` 核对表数量。
4. 记录备份文件绝对路径、大小、校验时间。

**范围边界**：只备份与验证，不清理、不改动生产库数据。

**验收标准**

- [ ] 备份文件存在，大小 > 0，`CREATE TABLE` 出现次数 = 9。
- [ ] 临时库 `casp_db_verify` 恢复后 `SHOW TABLES` 返回 9 张表。
- [ ] 恢复后随机抽 1 张表 `SELECT COUNT(*)` 与源库一致。
- [ ] 备份路径、文件大小、验证时间写入执行记录。
- [ ] 验证完成后删除临时库 `casp_db_verify`，避免污染。

**备注**：`[BLOCK]` 若数据库为空库（新部署），仍需保留"空库备份"记录，并在记录中注明"当前无业务数据，风险等级降低"。

---

### P0-03 代码分支与基线快照

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-03 |
| 优先级 | P0（紧急） |
| 负责人 | TL |
| 预计工时 | S |
| 截止时间 | T0，G0 放行前 |
| 依赖项 | — |

**任务描述**

建立隔离的改造分支与可回退点，保证整改可追溯、可回滚。

1. 确认工作区无未提交改动：`git status` 输出 `nothing to commit, working tree clean`。
2. 从当前主干创建改造分支 `feature/p0-baseline`。
3. 记录改造前提交哈希（`git rev-parse HEAD`）并写入执行记录。
4. 约定提交规范：一个任务一个提交，message 前缀 `P0-XX:`（如 `P0-07: 逻辑删除改为 deleteTime`）。

**范围边界**：只建分支与记录，不做任何代码改动。

**验收标准**

- [ ] `git status` 干净（或已明确列出待提交项并处理完毕）。
- [ ] 分支 `feature/p0-baseline` 存在且基于记录中的基线哈希。
- [ ] 基线哈希与提交时间写入执行记录。
- [ ] 团队已知悉提交规范（commit message 前缀规则）。

**备注**：若仓库无 Git，则改为"复制源码目录为 `src_backup_YYYYMMDD/`"并记录路径，回滚时整体替换。

---

### P0-04 建库脚本执行授权确认

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-04 |
| 优先级 | P0（紧急） |
| 负责人 | PO |
| 预计工时 | S |
| 截止时间 | T0，G0 放行前 |
| 依赖项 | P0-02 |

**任务描述**

`sql/create_table.sql` 对所有表执行 `DROP TABLE IF EXISTS`，属于破坏性操作。执行前必须由 PO 书面确认影响范围。

1. 列出脚本会影响的 9 张表，并标注每张表现有数据量（来自 P0-02 的 `COUNT(*)`）。
2. 明确结论：`允许清空全部数据` 或 `需保留特定表数据`（后者须列出表名与迁移方式）。
3. 记录确认人与确认时间，附在 P0-02 备份记录之后。

**范围边界**：只做授权与结论记录，不执行脚本（执行归 P0-18）。

**验收标准**

- [ ] 执行记录中存在 PO 的明确结论（二选一，不接受"看情况"）。
- [ ] 结论中列出 9 张表名及各自当前数据量。
- [ ] 若为"需保留"，额外给出迁移方案与责任人。
- [ ] 结论时间早于 P0-18 的实际执行时间。

**备注**：无此授权，P0-18 一律不得执行。这是本批次唯一不可逆的操作。

---

### P0-05 问题台账与改造前基线存档

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-05 |
| 优先级 | P0（紧急） |
| 负责人 | QA |
| 预计工时 | S |
| 截止时间 | T0，G0 放行前 |
| 依赖项 | P0-03 |

**任务描述**

建立可跟踪的问题台账，并留存"改造前"的编译与启动现状，用于证明改造没有引入新错误。

1. 按 `plan.md` §2.3 建立台账，至少录入 IS-01~IS-14（14 条），字段：编号/级别/现象/根因/整改人/复验人/状态。
2. 在基线分支执行 `mvn -q clean compile`，保存完整输出（含失败项，预期当前可能通过）。
3. 启动应用一次，保存启动日志首屏 200 行与错误关键字检索结果。
4. 保存"改造前"的 `mvn dependency:tree` 输出。

**范围边界**：只记录，不修复任何问题。

**验收标准**

- [ ] 台账条目 ≥ 14 条，IS-01~IS-04 标记为 P0 且有明确整改人。
- [ ] 存在文件 `baseline-before-compile.log`（改造前编译输出）。
- [ ] 存在文件 `baseline-before-startup.log`（改造前启动日志）。
- [ ] 存在文件 `baseline-before-deps.log`（改造前依赖树）。
- [ ] 三份存档的时间戳早于 P0-07 的首次提交。

**备注**：这三份存档是最终"未引入新错误"结论的唯一对比依据，缺失则 G1 无法签署。

---

### P0-06 长周期外部依赖申请启动

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-06 |
| 优先级 | P0（高） |
| 负责人 | PO |
| 预计工时 | S |
| 截止时间 | T0，G0 放行前（启动即可，落地时间另计） |
| 依赖项 | — |

**任务描述**

小程序相关资质审批周期长，若等到 P6 才启动将直接卡住上线，故在 T0 即发起申请。

1. 提交微信小程序主体认证（企业/组织主体）。
2. 提交"手机号快速验证"组件权限申请（个人主体不可用，需提前确认主体类型）。
3. 绑定微信开放平台账号（`unionId` 依赖此绑定，不解绑则无法多端归并）。
4. 提交域名备案与 HTTPS 证书申请。
5. 准备小程序隐私协议文本（用户信息收集与用途说明）。
6. 记录每项的提交时间、受理编号、预计完成时间。

**范围边界**：只发起申请与登记，不涉及代码。

**验收标准**

- [ ] 4 项申请（小程序认证、手机号权限、开放平台绑定、域名备案）均已提交，有受理编号或截图。
- [ ] 执行记录中列出每项的"提交时间 + 当前状态 + 预计完成"。
- [ ] 若某项目确定不可用（如主体不满足手机号权限），已给出替代方案（退化为"学号 + 密码绑定"）。

**备注**：`[BLOCK]` 此项直接影响 P6，不影响 G0/G1 放行，但必须在 T0 启动。若某项被拒，立即同步 PO 调整 P6 范围。

---

### P0-07 逻辑删除改造为 `deleteTime`

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-07 |
| 优先级 | P0（紧急） |
| 负责人 | BE |
| 预计工时 | M |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | P0-05 |

**任务描述**

库中逻辑删除字段为 `deleteTime`（datetime，NULL 表示未删），代码仍使用 `isDelete`（Integer 1/0），必须统一。

1. `application.yml` 的 `mybatis-plus.global-config.db-config` 改为：
   ```yaml
   logic-delete-field: deleteTime
   logic-delete-value: "now()"
   logic-not-delete-value: "null"
   ```
   保持 `map-underscore-to-camel-case: false` 不变。
2. 所有实体删除 `Integer isDelete`，改为 `@TableLogic(value = "null", delval = "now()") private Date deleteTime;`。
3. 全库检索并清理 `isDelete` 残留（含 `UserMapper.xml` 的 `resultMap`、`userMapper.xml` 的 `Base_Column_List`）。
4. 启动后调用一次删除，核对控制台 SQL 形态。

**范围边界**：只改逻辑删除机制，不改任何业务字段、不动 `createTable.sql`。

**验收标准**

- [ ] `grep -rn "isDelete" src/main` 返回 0 命中（`application.yml` 亦无该值）。
- [ ] 控制台 SQL 中查询条件出现 `deleteTime IS NULL`，删除语句出现 `deleteTime = now()`（**不得**为 `'now()'` 字符串字面量）。
- [ ] 若出现 `'now()'`，改用 `@TableLogic(value="null", delval="now()")` 注解值并在记录中注明已切换。
- [ ] 实测：新增一条 `activity_category` → 调 `removeById` → 库中 `deleteTime` 非空，且默认查询不再返回该行。
- [ ] `mvn -q clean compile` exit 0。

**备注**：MyBatis-Plus 对 `logic-delete-value` 的拼接方式在不同版本存在差异，必须以实际生成的 SQL 为准（项目已开 `log-impl: StdOutImpl`，可直接观察）。这是本批次最容易"改完看似成功、运行才发现失败"的一项。

---

### P0-08 主键策略改为 `IdType.AUTO`

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-08 |
| 优先级 | P0（紧急） |
| 负责人 | BE |
| 预计工时 | S |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | P0-07 |

**任务描述**

库中主键为 `AUTO_INCREMENT`，实体使用 `IdType.ASSIGN_ID`（雪花），会出现"自增列被写入 19 位雪花值"的隐性故障。

1. 检索并替换所有 `@TableId(type = IdType.ASSIGN_ID)` 为 `@TableId(type = IdType.AUTO)`。
2. 确认无 `IdType.NONE` / 未标注 `@TableId` 的实体。

**范围边界**：只改主键策略，不改字段、不改表。

**验收标准**

- [ ] `grep -rn "IdType.ASSIGN_ID" src/main` 返回 0 命中。
- [ ] 所有实体的 `@TableId` 均为 `IdType.AUTO`。
- [ ] 实测：插入一条 `activity_category`，返回 id 为连续小整数（如 6、7），位数 ≤ 6。
- [ ] `mvn -q clean compile` exit 0。

**备注**：若历史数据中已存在雪花 id，需在 P0-18 建库时清空（新建库无此问题），并在记录中确认。

---

### P0-09 用户域结构与 DDL 对齐

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-09 |
| 优先级 | P0（紧急） |
| 负责人 | BE |
| 预计工时 | L |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | P0-07 |

**任务描述**

重写用户域模型，使其与 `user` 表 17 列严格一致，并补齐后续业务所需字段。

1. 重写 `model/entity/User`：`id`、`userAccount`、`userPassword`、`userAvatar`、`userProfile`、`userRole`、`miniOpenId`、`unionId`、`mpOpenId`、`studentNo`、`userName`、`userCollege`、`userClass`、`userPhone`、`createTime`、`updateTime`、`deleteTime`（共 17 个字段）。
2. 确认 `userName` 语义为**姓名**（模板原为昵称），在类注释中写明。
3. 重写 `resources/mapper/UserMapper.xml` 的 `resultMap` 与 `Base_Column_List`，与上述 17 列一致。
4. `UserQueryRequest`：删除 `unionId`、`mpOpenId`；新增 `studentNo`、`userName`、`userCollege`、`userClass`、`userRole`、`miniOpenId`（管理端排障用）。
5. `UserServiceImpl#getQueryWrapper` 同步：删除旧字段条件，新增 `studentNo` 精确、`userName`/`userCollege` 模糊、`userRole` 精确。
6. `UserAddRequest` / `UserUpdateRequest` / `UserUpdateMyRequest` 补 `studentNo`、`userCollege`、`userClass`、`userPhone`；`UserUpdateMyRequest` **不得**包含 `userRole`、`userAccount`、`userPassword`。
7. `UserVO` / `LoginUserVO` 补学籍字段与 `userRole`，**不得**包含 `userPassword`，**不暴露**三个 openid。

**范围边界**：只对齐用户域结构与查询条件；不实现小程序登录（P6）、不改密码算法（P0-10）。

**验收标准**

- [ ] `SHOW FULL COLUMNS FROM user` 返回 17 列，与实体字段名逐列一致（含大小写）。
- [ ] `grep -rn "userPassword" src/main/java/com/yupi/springbootinit/model/vo` 返回 0 命中。
- [ ] `grep -rn "unionId\|mpOpenId" src/main/java` 仅命中 `model/entity/User.java`（各 1 处字段声明）。
- [ ] `grep -rn "getUnionId\|getMpOpenId" src/main/java` 返回 0 命中。
- [ ] `UserMapper.xml` 中 `resultMap` 与 `Base_Column_List` 均含 17 个字段，无 `isDelete`。
- [ ] `/user/get/login` 返回体含 `studentNo`/`userName`/`userCollege`/`userClass`/`userRole`，且无 `userPassword`。
- [ ] `mvn -q clean compile` exit 0。

**备注**：`UserMapper.xml` 极易被漏改——它不参与编译，只会在运行期报 `Unknown column`。改完必须启动验证（G1 门禁项）。

---

### P0-10 口令算法升级为 BCrypt

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-10 |
| 优先级 | P0（紧急） |
| 负责人 | BE |
| 预计工时 | M |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | P0-09 |

**任务描述**

库注释明确要求 BCrypt（`userPassword varchar(100)`），代码仍为 `MD5(SALT + pwd)`，需替换并兼容存量密文。

1. `pom.xml` 新增 `org.springframework.security:spring-security-crypto`（不写版本，由 parent 管理）。
2. 新增 `config/PasswordEncoderConfig`，提供 `BCryptPasswordEncoder` Bean（strength 10）。
3. `UserServiceImpl`：删除 `SALT` 常量与 `import DigestUtils`；注册/登录改用 `encode` / `matches`。
4. 登录增加**存量兼容升级**：若库中密文长度为 32 且为十六进制，则按 `MD5(SALT + 明文)` 校验，通过后立即用 BCrypt 覆盖该用户密码，并在代码注释中说明"登录一次即完成升级"。
5. `UserController#addUser`：删除 `import static ...UserServiceImpl.SALT` 与 `DigestUtils`，默认密码改用 `passwordEncoder.encode("12345678")`。
6. 决策并记录种子账号策略（二选一）：
   - 方案 A：保留脚本内 MD5 种子，依赖第 4 步自动升级；
   - 方案 B：用 BCrypt 重算 `123456` 密文，`UPDATE user SET userPassword='$2a$...' WHERE userAccount IN ('admin','2023010101')`。

**范围边界**：只改口令算法与默认密码生成；不引入 Spring Security 过滤器链、不改登录态机制。

**验收标准**

- [ ] `grep -rn "DigestUtils\|SALT" src/main/java` 返回 0 命中（含 `UserController` 的静态导入）。
- [ ] `mvn dependency:tree` 中可见 `spring-security-crypto`。
- [ ] 新建用户后 `SELECT LEFT(userPassword,4)` 返回 `$2a$` 或 `$2b$`。
- [ ] 存量 MD5 账号登录成功后，`LENGTH(userPassword)` 由 32 变为 60。
- [ ] `admin / 123456` 登录返回 `code=0`。
- [ ] `mvn -q clean compile` exit 0。

**备注**：`SALT` 被 `UserController` 静态导入（第 32 行），删常量而不改 Controller 会直接编译失败——两者必须同批提交。

---

### P0-11 微信死链路清理

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-11 |
| 优先级 | P0（高） |
| 负责人 | BE |
| 预计工时 | S |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | P0-09 |

**任务描述**

`/login/wx_open` 与 `userLoginByMpOpen` 依赖已被移除的字段语义，属于死链路；且 `getLoginUser` 改造前必须清理干净。

1. `UserService` 删除 `userLoginByMpOpen` 声明及 `WxOAuth2UserInfo` import。
2. `UserServiceImpl` 删除该方法实现（约 L114–L143）。
3. `UserController` 删除 `userLoginByWxOpen`（`/user/login/wx_open`）、`WxOpenConfig` 注入及相关 import。
4. 保留 `config/WxOpenConfig`、`wxmp/**`（不引用 User 新字段，可编译）。

**范围边界**：只删死链路，不实现小程序登录（归 P6），不改公众号消息能力。

**验收标准**

- [ ] `grep -rn "userLoginByMpOpen\|wx_open" src/main/java` 返回 0 命中。
- [ ] knife4j 接口列表中不再出现 `/user/login/wx_open`。
- [ ] `config/WxOpenConfig`、`wxmp/**` 仍可编译且未被删除。
- [ ] `mvn -q clean compile` exit 0。

**备注**：若产品要求保留微信网页登录，必须另建第三方绑定表，属表结构变更，不在 P0 范围，需走变更评审。

---

### P0-12 `post` 域死代码清除

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-12 |
| 优先级 | P0（紧急） |
| 负责人 | BE |
| 预计工时 | L |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | P0-05 |

**任务描述**

`post` / `post_thumb` / `post_favour` 三张表已从库中删除，但对应代码仍在，任何调用都会报未知表。

1. 删除前执行 `grep -rn "Post" src`，确认引用仅限待删清单内文件。
2. 按清单删除 34 个 Java/XML + 1 个 JSON，明细见附录 C。
3. 保留空目录 `job/`（P3 会复用）、`MainApplication` 的 `@EnableScheduling` 不动。
4. ES 依赖 `spring-boot-starter-data-elasticsearch` 暂保留；若启动出现连接异常再移除并记录。

**范围边界**：只删 post 域与 ES 同步能力；不动 `FileController`/`CosManager`/`WxMpController`/用户域。

**验收标准**

- [ ] 附录 C 所列 35 个文件全部不存在。
- [ ] `grep -rn "PostEsDTO\|PostController\|PostService\|PostMapper\|PostThumb\|PostFavour\|PostVO" src` 返回 0 命中（`@PostMapping` 不计）。
- [ ] `mvn -q clean compile` exit 0，且 `src/test` 无残留引用。
- [ ] 启动日志无 `Table 'casp_db.post' doesn't exist`。
- [ ] `job/` 目录存在（可为空），`@EnableScheduling` 仍在启动类上。

**备注**：删除会连带 4 个 Post 相关测试类，删后 `mvn test` 需仍能通过（剩余测试不得引用已删实体）。

---

### P0-13 MyBatis-Plus 插件补齐

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-13 |
| 优先级 | P0（高） |
| 负责人 | BE |
| 预计工时 | S |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | P0-07 |

**任务描述**

当前仅注册分页插件，缺少乐观锁插件；且分页插件必须位于拦截器链末尾。

1. 在 `config/MyBatisPlusConfig#mybatisPlusInterceptor` 中增加 `OptimisticLockerInnerInterceptor`。
2. 确认 `PaginationInnerInterceptor(DbType.MYSQL)` 为**最后**添加的插件。
3. 保留 `@MapperScan("com.yupi.springbootinit.mapper")` 不变。

**范围边界**：只加插件配置；本期不依赖 `@Version` 做名额扣减（名额走条件 UPDATE，见 P0-17）。

**验收标准**

- [ ] `MyBatisPlusConfig` 中可见 2 个 `InnerInterceptor`，且分页插件在代码顺序上位于最后。
- [ ] 应用启动无插件相关异常。
- [ ] 分页接口（`/user/list/page/vo`，管理员）返回结构与改造前一致。

**备注**：插件顺序写反会导致分页 count 语句异常，属"配置正确但时序错误"的隐性坑。

---

### P0-14 日期序列化统一

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-14 |
| 优先级 | P0（高） |
| 负责人 | BE |
| 预计工时 | S |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | — |

**任务描述**

`JsonConfig` 目前只处理 `Long` → String，`Date` 默认序列化为时间戳，前端解析存在歧义。

1. 在 `SimpleModule` 中注册 `Date` 序列化器与反序列化器，格式 `yyyy-MM-dd HH:mm:ss`，时区 `GMT+8`（与 DB `TIME_ZONE=+08:00` 对齐）。
2. **保留**原有 `Long`/`long` → `ToStringSerializer`，不得覆盖或移除。
3. 实现位置二选一（`JsonConfig` 或 `application.yml` 的 `spring.jackson`），**禁止两处同时配置**。

**范围边界**：只统一 `java.util.Date` 的输入输出格式；不引入 `LocalDateTime` 改造。

**验收标准**

- [ ] `/user/get/login` 返回的 `createTime` 匹配正则 `^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$`。
- [ ] 同一响应中 `id` 为字符串（验证 `Long`→String 未被破坏）。
- [ ] `POST /user/update/my` 传入 `yyyy-MM-dd HH:mm:ss` 格式可正常反序列化（若该 DTO 含日期字段）。
- [ ] 配置只存在于一处（`grep -rn "date-format" src/main/resources` 与 `JsonConfig` 不同时命中）。

**备注**：该项影响前端契约，变更需在交付说明中标注"时间字段格式已统一"。

---

### P0-15 枚举、错误码与常量基线

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-15 |
| 优先级 | P0（高） |
| 负责人 | BE |
| 预计工时 | M |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | — |

**任务描述**

后续所有模块都会引用状态枚举与业务错误码，必须先行落地，避免魔法数字与通用错误码泛滥。

1. 新增 6 个枚举（结构对齐 `UserRoleEnum`，含 `getValues()`、`getEnumByValue()`）：
   - `ActivityStatusEnum`：0 待审核 / 1 已通过 / 2 进行中 / 3 已结束 / 4 已驳回 / 5 已取消
   - `SignUpStatusEnum`：0 待审核 / 1 已报名 / 2 已取消 / 3 已签到 / 4 爽约 / 5 报名驳回
   - `CheckInStatusEnum`：1 正常 / 2 迟到 / 3 补签 / 4 无效
   - `CheckInTypeEnum`：1 扫码 / 2 手动 / 3 定位 / 4 补签
   - `NotifyTypeEnum`：system / activity / audit / signUp
   - `CreditTypeEnum`：second_class / comprehensive / volunteer
2. `common/ErrorCode` 追加业务码：40310 `NOT_OWNER_ERROR`、40311 `ACTIVITY_STATUS_ERROR`、40312 `SIGN_UP_TIME_ERROR`、40313 `SIGN_UP_FULL_ERROR`、40314 `SIGN_UP_REPEAT_ERROR`、40315 `SIGN_UP_INVALID_ERROR`、40316 `CHECK_IN_REPEAT_ERROR`、40317 `CHECK_IN_CODE_ERROR`、40318 `FEEDBACK_CLOSED_ERROR`、40319 `FEEDBACK_REPEAT_ERROR`、40320 `CREDIT_GRANTED_ERROR`、40321 `CATEGORY_IN_USE_ERROR`、50002 `CONCURRENT_ERROR`。
3. 新增 `constant/ActivityConstant`：`MAX_PAGE_SIZE=20`、`ADMIN_MAX_PAGE_SIZE=100`、`SIGN_UP_DEFAULT_STATUS`、`ABSENT_DELAY_MINUTES=30`。

**范围边界**：只新增枚举/错误码/常量，不写业务逻辑、不修改既有 8 个错误码。

**验收标准**

- [ ] 6 个枚举文件存在，每个均有 `getEnumByValue`，且取值覆盖 DDL 注释中的全部状态值。
- [ ] `ActivityStatusEnum.getEnumByValue(0..5)` 全部非 null。
- [ ] `ErrorCode` 中 40310–40321、50002 全部存在，且 `code` 无重复（可用临时单测断言 `values().length == 去重后数量`）。
- [ ] 既有码 `SUCCESS/PARAMS_ERROR/NOT_LOGIN_ERROR/NO_AUTH_ERROR/NOT_FOUND_ERROR/FORBIDDEN_ERROR/SYSTEM_ERROR/OPERATION_ERROR` 未被修改。
- [ ] `mvn -q clean compile` exit 0。

**备注**：错误码语义必须与 `plan-backend.md` §5.4 表逐条一致，避免后续接口各写各的。

---

### P0-16 文件上传业务类型扩展

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-16 |
| 优先级 | P0（高） |
| 负责人 | BE |
| 预计工时 | S |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | — |

**任务描述**

现有上传仅支持 `user_avatar`，活动封面与评价图片无处上传。

1. `FileUploadBizEnum` 新增 `ACTIVITY_COVER("活动封面", "activity_cover")`、`ACTIVITY_FEEDBACK("活动评价图片", "activity_feedback")`。
2. 确认 `FileController` 通过 `getValues()` 校验，无需硬编码改动。

**范围边界**：只扩枚举与路径规则；不改 COS 客户端配置、不实现前端上传。

**验收标准**

- [ ] `FileUploadBizEnum.getValues()` 返回长度 3，包含 `user_avatar`、`activity_cover`、`activity_feedback`。
- [ ] `grep -n "user_avatar" src/main/java` 仅命中枚举定义处（无硬编码判断）。
- [ ] 调用 `/file/upload` 传 `biz=activity_cover` 返回 URL，传非法 `biz` 返回参数错误。

**备注**：`[BLOCK]` COS 配置为占位值（`accessKey: xxx`）时上传会失败，此时以"枚举校验通过 + 非法 biz 被拒"作为验收，并在备注中说明 COS 未配置。

---

### P0-17 九实体 + 九 Mapper 落地

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-17 |
| 优先级 | P0（紧急） |
| 负责人 | BE |
| 预计工时 | L |
| 截止时间 | T1，G1 放行前 |
| 依赖项 | P0-08、P0-13、P0-15 |

**任务描述**

按 9 张表落地实体与 Mapper，并预置名额条件更新 SQL，使 P3 报名模块可直接开发。

1. 新增 8 个实体（`User` 已在 P0-09 完成）：`Activity`、`ActivityCategory`、`ActivitySignUp`、`ActivityCheckIn`、`StudentCreditRecord`、`Notification`、`ActivityFeedback`、`OperationLog`。
2. 字段名与 DDL 列名**完全一致**（驼峰，`map-underscore-to-camel-case: false`）。
3. 特例处理：`Notification` **无** `updateTime`；`OperationLog` **无** `deleteTime` 且**不加** `@TableLogic`。
4. `credit` 类字段用 `BigDecimal`，禁止 `double`/`float`。
5. 新增 8 个 Mapper 接口（与 `UserMapper` 合计 9 个），均 `extends BaseMapper<T>`。
6. `ActivityMapper` 增加 `int increaseParticipants(Long activityId)`、`int decreaseParticipants(Long activityId)`，在 `resources/mapper/ActivityMapper.xml` 实现条件更新：
   ```sql
   UPDATE activity
      SET currentParticipants = currentParticipants + 1, version = version + 1, updateTime = NOW()
    WHERE id = #{activityId} AND deleteTime IS NULL AND status = 1
      AND (maxParticipants = 0 OR currentParticipants < maxParticipants)
   ```
7. **本期不写任何 Service/Controller 调用**上述两个方法（避免提前引入业务代码）。

**范围边界**：只落实体与 Mapper 骨架；不写业务接口、不写 QueryWrapper、不加 DTO。

**验收标准**

- [ ] `mapper/` 下恰好 9 个接口；`resources/mapper/` 下 `ActivityMapper.xml` 存在。
- [ ] 逐表 `SELECT * FROM 表 LIMIT 1` 成功，无 `Unknown column`。
- [ ] `Notification` 实体字段数 = DDL 列数（12 列），且无 `updateTime`。
- [ ] `OperationLog` 实体字段数 = DDL 列数（18 列），且无 `deleteTime`/`@TableLogic`。
- [ ] `grep -rn "double\|float" src/main/java/com/yupi/springbootinit/model/entity` 返回 0 命中。
- [ ] `increaseParticipants` 在 `currentParticipants = maxParticipants` 时返回 0（可用临时测试验证后移除）。
- [ ] `mvn -q clean compile` exit 0；启动无报错。

**备注**：实体字段一旦漏列，后续所有 `selectById` 都会静默返回 null 字段（不报错），务必逐表比对 `SHOW FULL COLUMNS`。

---

### P0-18 建库执行与种子账号登录验证

| 字段 | 内容 |
| --- | --- |
| 任务ID | P0-18 |
| 优先级 | P0（紧急） |
| 负责人 | DBA |
| 预计工时 | M |
| 截止时间 | T1，G1 放行前（最后一项） |
| 依赖项 | P0-04、P0-10、P0-17 |

**任务描述**

执行建库脚本，并完成端到端登录验证，作为 G1 放行的最终证据。

1. 复核 P0-02 备份存在、P0-04 授权明确。
2. 执行前确认目标库：`SELECT DATABASE();` 必须为 `casp_db`。
3. 执行 `sql/create_table.sql`（Navicat 整文件运行或 CLI）。
4. 核对 9 张表与种子数据：`user` 2 行、`activity_category` 5 行、`activity` 2 行。
5. 按 P0-10 选定方案处理种子口令；启动应用，验证 `admin / 123456` 登录。
6. 逐表 `SELECT * LIMIT 1` 冒烟；记录结果。

**范围边界**：只执行建库与冒烟；不做业务数据准备、不改脚本内容。

**验收标准**

- [ ] `SHOW TABLES` 返回 9 张表，字符集 `utf8mb4`，引擎 InnoDB。
- [ ] `SELECT COUNT(*) FROM user` = 2；`activity_category` = 5；`activity` = 2。
- [ ] `SHOW INDEX FROM user` 含 `uk_userAccount`、`uk_miniOpenId`、`uk_unionId`、`uk_mpOpenId` 四个唯一键。
- [ ] `POST /api/user/login {"userAccount":"admin","userPassword":"123456"}` 返回 `code=0`。
- [ ] `GET /api/user/get/login` 返回当前用户，`id` 为字符串，无 `userPassword`。
- [ ] 9 张表逐表 `SELECT * LIMIT 1` 全部成功。
- [ ] `/api/doc.html` 可打开。
- [ ] 启动日志中 0 命中 `Unknown column`、`Table doesn't exist`、`BeanCreationException`。

**备注**：脚本含 `DROP TABLE IF EXISTS`，重复执行会清空数据；如需重跑，必须先重新走 P0-02 备份与 P0-04 授权。

---

## 6. 阻塞条件与升级路径

| 阻塞类型 | 具体条件 | 影响 | 升级路径 |
| --- | --- | --- | --- |
| 环境阻塞 | JDK ≠ 1.8 或 MySQL < 8.0（P0-01 未过） | 全部 P0 无法开工 | BE → TL → PO 申请环境升级 |
| 授权阻塞 | P0-04 未取得书面授权 | P0-18 禁止执行，G1 无法达成 | PO 24 小时内给出结论 |
| 数据阻塞 | P0-02 备份不可恢复 | 禁止执行建库脚本 | DBA 重新备份并验证 |
| 依赖阻塞 | P0-09 未完成 → P0-10/P0-11 无法开工 | 用户域卡死 | TL 调整人力，优先保 P0-09 |
| 方案阻塞 | P0-07 逻辑删除 SQL 形态不符预期 | 删除功能失效 | 立即切 `@TableLogic` 注解方案，无需升级 |
| 外部阻塞 | P0-06 任一项被拒（如手机号权限） | P6 需调整范围 | PO 在 P6 启动前给出替代方案 |
| 复验阻塞 | 整改人与复验人为同一人 | 验收不成立 | QA 独立复验，或 PO 指定第三人 |

**升级时效**：阻塞项出现后当日报 TL；超一个门禁周期未解，报 PO 决策（调整范围或延期），不得静默等待。

---

## 7. 验收总表（G1 放行判据）

| 编号 | 验收项 | 量化标准 | 责任 |
| --- | --- | --- | --- |
| V-01 | 编译 | `mvn -q clean compile` exit 0，且未新增 warning（对比 P0-05 存档） | BE |
| V-02 | 启动 | 8101 端口启动成功；日志无 `Unknown column`/`Table doesn't exist`/`BeanCreationException` | QA |
| V-03 | 表结构 | 9 表存在；`user` 17 列；`user` 4 个唯一键 | DBA |
| V-04 | 数据 | 种子 2/5/2 行；逐表 `SELECT * LIMIT 1` 成功 | DBA |
| V-05 | 登录 | `admin/123456` 返回 `code=0`；响应无 `userPassword` | QA |
| V-06 | 逻辑删除 | 控制台 SQL 为 `deleteTime IS NULL` / `deleteTime = now()`；实测 `deleteTime` 非空 | BE |
| V-07 | 主键 | 新增记录 id 为连续小整数（≤6 位） | BE |
| V-08 | 口令 | 密文前缀 `$2a$`/`$2b$`；`grep DigestUtils` 0 命中 | BE |
| V-09 | 死代码 | `Post` 域 35 个文件不存在；检索 0 命中 | BE |
| V-10 | 契约 | 日期格式 `yyyy-MM-dd HH:mm:ss`；`id` 为字符串 | QA |
| V-11 | 接口文档 | `/api/doc.html` 可访问，接口分组正常 | QA |
| V-12 | 测试 | `mvn test` 无失败 | QA |
| V-13 | 范围 | 无 P1 及以后阶段的业务接口、无表结构变更、无计划外依赖 | TL |
| V-14 | 台账 | 18 项 P0 全部 `CLOSED`，P0/P1 无 `OPEN`/`FIXED` | QA |

**G1 放行条件**：V-01 ~ V-14 **全部通过**，缺一不放行。

---

## 8. 执行与跟踪规则

| 规则 | 内容 |
| --- | --- |
| 提交粒度 | 一个任务一个提交，message 前缀 `P0-XX:`，禁止多任务混提 |
| 自检节奏 | 每个任务完成后立即 `mvn -q clean compile`，禁止攒批 |
| 状态流转 | `TODO → DOING → FIXED → VERIFIED → CLOSED`；`FIXED` 由整改人置，`CLOSED` 只能由 QA/TL 置 |
| 证据要求 | 每个 `CLOSED` 必须附：命令输出 / SQL 结果 / 接口响应 / 检索结果 之一，缺证据退回 |
| 每日同步 | 每日更新看板：完成项、阻塞项、次日计划；阻塞项必须点名升级对象 |
| 变更控制 | 发现任务描述与代码现状冲突，先记录"冲突点 + 证据 + 建议"，报 TL 裁决后再改 |
| 禁止行为 | 跳过 P0 直接开发业务接口；未备份执行建库；用 `updateById` 改计数字段；把 `session_key` 写入库或日志 |

---

## 附录 A：文件改动清单

### A.1 修改（19 个）

`application.yml`、`application-test.yml`、`application-prod.yml`、`pom.xml`、`config/MyBatisPlusConfig.java`、`config/JsonConfig.java`、`common/ErrorCode.java`、`model/entity/User.java`、`resources/mapper/UserMapper.xml`、`model/dto/user/{UserQueryRequest,UserAddRequest,UserUpdateRequest,UserUpdateMyRequest}.java`、`model/vo/{UserVO,LoginUserVO}.java`、`service/UserService.java`、`service/impl/UserServiceImpl.java`、`controller/UserController.java`、`model/enums/FileUploadBizEnum.java`

### A.2 新增（25 个）

`config/PasswordEncoderConfig.java`、`constant/ActivityConstant.java`、6 个状态枚举、8 个实体、8 个 Mapper、`resources/mapper/ActivityMapper.xml`

### A.3 删除（35 个）

| 分组 | 数量 | 文件 |
| --- | --- | --- |
| Controller | 3 | `PostController`、`PostFavourController`、`PostThumbController` |
| Service 接口 | 3 | `PostService`、`PostFavourService`、`PostThumbService` |
| Service 实现 | 3 | `PostServiceImpl`、`PostFavourServiceImpl`、`PostThumbServiceImpl` |
| Mapper 接口 | 3 | `PostMapper`、`PostFavourMapper`、`PostThumbMapper` |
| Mapper XML | 3 | `PostMapper.xml`、`PostFavourMapper.xml`、`PostThumbMapper.xml` |
| Entity | 3 | `Post`、`PostFavour`、`PostThumb` |
| DTO | 8 | `dto/post/{PostAddRequest,PostEditRequest,PostEsDTO,PostQueryRequest,PostUpdateRequest}`、`dto/postfavour/{PostFavourAddRequest,PostFavourQueryRequest}`、`dto/postthumb/PostThumbAddRequest` |
| VO | 1 | `PostVO` |
| ES | 1 | `esdao/PostEsDao` |
| Job | 2 | `job/once/FullSyncPostToEs`、`job/cycle/IncSyncPostToEs` |
| 测试 | 4 | `PostFavourServiceTest`、`PostThumbServiceTest`、`PostMapperTest`、`PostFavourMapperTest` |
| 资源 | 1 | `sql/post_es_mapping.json` |

---

## 附录 B：校验命令与 SQL

```powershell
# 残留检索（全部应为 0 命中，@PostMapping 除外）
Select-String -Path (Get-ChildItem -Recurse -Include *.java,*.xml src) -Pattern "isDelete"
Select-String -Path (Get-ChildItem -Recurse -Include *.java src) -Pattern "IdType.ASSIGN_ID"
Select-String -Path (Get-ChildItem -Recurse -Include *.java src) -Pattern "DigestUtils|SALT"
Select-String -Path (Get-ChildItem -Recurse -Include *.java,*.xml src) -Pattern "PostEsDTO|PostThumb|PostFavour|PostVO"
Select-String -Path (Get-ChildItem -Recurse -Include *.java src) -Pattern "userLoginByMpOpen|wx_open|getUnionId|getMpOpenId"

# 构建
mvn -q clean compile
mvn clean package -DskipTests

# 登录冒烟
$s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
Invoke-RestMethod -Uri http://localhost:8101/api/user/login -Method Post `
  -ContentType 'application/json' -WebSession $s `
  -Body '{"userAccount":"admin","userPassword":"123456"}'
Invoke-RestMethod -Uri http://localhost:8101/api/user/get/login -WebSession $s
```

```sql
-- 表与列
SHOW TABLES;
SHOW FULL COLUMNS FROM `user`;
SHOW INDEX FROM `user`;

-- 种子数据
SELECT 'user' t, COUNT(*) c FROM `user`
UNION ALL SELECT 'activity_category', COUNT(*) FROM activity_category
UNION ALL SELECT 'activity', COUNT(*) FROM activity;

-- 逻辑删除实测
SELECT id, categoryCode, deleteTime FROM activity_category WHERE deleteTime IS NOT NULL;

-- 口令形态
SELECT id, userAccount, LEFT(userPassword,4) prefix, LENGTH(userPassword) len FROM `user`;
```

---

## 附录 C：任务与验收项映射

| 任务 | 对应验收项（第 7 章） |
| --- | --- |
| P0-01 / P0-02 / P0-03 / P0-04 / P0-05 | V-13（范围）、G0 准备项 |
| P0-06 | 无（不阻断 G1，阻断 P6） |
| P0-07 | V-06 |
| P0-08 | V-07 |
| P0-09 | V-03、V-05、V-10 |
| P0-10 | V-05、V-08 |
| P0-11 | V-01、V-11 |
| P0-12 | V-01、V-09、V-12 |
| P0-13 | V-02 |
| P0-14 | V-10 |
| P0-15 | V-01 |
| P0-16 | V-11 |
| P0-17 | V-02、V-03、V-04 |
| P0-18 | V-03、V-04、V-05、V-11、V-14 |

**说明**：V-01（编译）与 V-02（启动）为全局项，任一任务引入编译或启动错误，均判定该任务未完成。
