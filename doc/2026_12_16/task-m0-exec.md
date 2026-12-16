# 校园活动服务平台 · M0 基线治理执行任务书（task.md）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | v1.0 |
| 文档定位 | `plan.md` 中 **M0 基线治理**阶段的落地执行说明，是可直接派工的作业指导书 |
| 上游依据 | `plan.md`（第 3 章差距分析、第 7 章 M0 任务）、`agent.md`（第 5 章编写准则）、`sql/create_table.sql`（数据事实） |
| 适用对象 | 项目负责人（PO）、技术负责人（TL）、后端开发（BE）、测试（QA）、数据库管理（DBA） |
| 使用方式 | 按阶段顺序执行；每阶段通过"检查点"后方可进入下一阶段；第 10 章任务清单可直接作为看板任务源 |

**关于"时间节点"**：本文件以**门禁序号 T0–T5** 表达时间节点（顺序 + 前置依赖 + 出口条件），不写日历工期。项目组在排期时把 Tn 映射为具体日期填入项目计划表即可，门禁条件不随日期调整。

---

## 1. M0 基线范围定义

### 1.1 基线目标（全部可验收）

| 编号 | 目标 | 判据 |
| --- | --- | --- |
| B1 | 工程可编译 | `mvn clean compile` 0 error、0 新增 warning |
| B2 | 工程可启动 | 启动无 `Unknown column` / `Table doesn't exist` / Bean 创建失败 |
| B3 | 9 张新表可读写 | 每表 `select ... limit 1` 成功；实体字段与列一一对应 |
| B4 | 登录闭环可用 | `admin / 123456` 可登录，`/user/get/login` 返回正确结构 |
| B5 | 硬编码冲突清零 | 代码中无 `isDelete`、`IdType.ASSIGN_ID`、`DigestUtils.md5`、`unionId`、`mpOpenId`、`post` 域残留 |
| B6 | 后续阶段无阻塞项 | M1–M10 可直接在基线上施工，不再需要改配置/实体结构 |

### 1.2 范围内（In Scope）

| 类别 | 内容 |
| --- | --- |
| 配置 | `application.yml`、`application-test.yml`、`application-prod.yml`、`pom.xml` |
| 通用层 | `common/ErrorCode`、`config/MyBatisPlusConfig`、`config/JsonConfig`、新增 `config/PasswordEncoderConfig` |
| 用户域 | `model/entity/User`、`mapper/UserMapper(.xml)`、`model/dto/user/*`、`model/vo/{User,LoginUser}VO`、`service/UserService(Impl)`、`controller/UserController` |
| 新增结构 | 9 个实体、9 个 Mapper（含 `ActivityMapper` 条件更新方法）、6 个状态枚举、`ActivityConstant` |
| 清理 | `post` / `post_thumb` / `post_favour` / ES 同步 / 微信开放平台登录链路 |
| 数据 | 执行 `sql/create_table.sql`；种子账号密码策略落地 |

### 1.3 范围外（Out of Scope）

| 内容 | 归属 |
| --- | --- |
| 任何业务接口（活动 CRUD、报名、签到、学分、通知、评价、统计） | M1–M9 |
| 表结构变更、加索引、加字段 | 需单独立项 + 增量 DDL 审批 |
| Redis 分布式 session、ES 活动检索、微信生态接入 | P2 可选 |
| 前端、部署脚本、CI 流水线 | 不在本期 |
| `README.md` 改写 | 不做 |

### 1.4 责任主体（RACI）

| 角色 | 代号 | 职责 |
| --- | --- | --- |
| 项目负责人 | **PO** | 范围确认、问题分级裁决、验收签署、排期映射 |
| 技术负责人 | **TL** | 方案把关、代码评审、冲突裁决、门禁放行 |
| 后端开发 | **BE** | 实际整改执行、自测、输出整改记录 |
| 测试 | **QA** | 独立复验、问题单复测、验收用例执行 |
| 数据库管理 | **DBA** | 库备份、脚本执行、数据核对、账号权限 |

> 单人项目时，PO/TL 可由同一人兼任，但**整改与复验不得由同一人执行**（QA 角色至少独立走一遍第 8 章验证）。

### 1.5 涉及文件总览（施工清单）

| 类型 | 数量 | 明细 |
| --- | --- | --- |
| 修改 | 19 | `application.yml`、`application-test.yml`、`application-prod.yml`、`pom.xml`、`config/MyBatisPlusConfig.java`、`config/JsonConfig.java`、`common/ErrorCode.java`、`model/entity/User.java`、`resources/mapper/UserMapper.xml`、`model/dto/user/{UserQueryRequest,UserAddRequest,UserUpdateRequest,UserUpdateMyRequest}.java`、`model/vo/{UserVO,LoginUserVO}.java`、`service/UserService.java`、`service/impl/UserServiceImpl.java`、`controller/UserController.java`、`model/enums/FileUploadBizEnum.java` |
| 新增 | 25 | `config/PasswordEncoderConfig.java`、`constant/ActivityConstant.java`、6 个枚举、8 个实体（`Activity`/`ActivityCategory`/`ActivitySignUp`/`ActivityCheckIn`/`StudentCreditRecord`/`Notification`/`ActivityFeedback`/`OperationLog`）、8 个 Mapper、`resources/mapper/ActivityMapper.xml` |
| 删除 | 35 | 见 WS-05 明细表（34 个 Java/XML + `sql/post_es_mapping.json`） |

> 新增/修改的具体路径以第 7 章各工作包（WS）为准，本表仅用于工作量与影响面预估。

---

## 2. 基线校验规则（R 规则集）

规则是"可机器/可人工验证的判定条件"，第 8 章验证阶段逐条执行。

| 编号 | 规则 | 校验方法 | 判定标准 |
| --- | --- | --- | --- |
| **R01** | 逻辑删除字段统一为 `deleteTime` | 全库检索 `isDelete`；查 `application.yml` 的 `logic-delete-field` | 代码 0 命中；配置值为 `deleteTime` |
| **R02** | 逻辑删除 SQL 语义正确 | 启动后调用一次 `removeById`，看控制台 SQL | 查询出现 `deleteTime IS NULL`；删除出现 `deleteTime = now()`，且**不是** `'now()'` 字符串字面量 |
| **R03** | 主键策略与 DDL 一致 | 检索 `IdType.` | 0 处 `ASSIGN_ID`；全部 `AUTO` |
| **R04** | 实体字段与列一一对应 | 逐表比对 `DESC 表名` 与实体字段名 | 字段名/类型可映射，无多余字段、无遗漏字段 |
| **R05** | 特例表字段正确 | 检查 `Notification`、`OperationLog` | `Notification` 无 `updateTime`；`OperationLog` 无 `deleteTime`、无 `@TableLogic` |
| **R06** | 密码算法为 BCrypt | 检索 `DigestUtils`、`SALT`；看 `userPassword` 值 | 0 处 MD5 加密；库内密文以 `$2a$`/`$2b$` 开头 |
| **R07** | 微信登录残留清零 | 检索 `unionId`、`mpOpenId`、`userLoginByMpOpen`、`wx_open` | 0 命中（`config/WxOpenConfig.java` 本身可保留） |
| **R08** | `post` 域死代码清零 | 检索 `Post`、`post_es`、`PostEsDTO` | `src/main`、`src/test`、`resources/mapper` 均 0 命中（`TemplateController.ftl` 中 `@PostMapping` 不算） |
| **R09** | 日期序列化统一 | 调 `/user/get/login` 看返回 | `createTime` 形如 `2026-03-01 10:00:00`，非时间戳 |
| **R10** | MyBatis-Plus 插件就绪 | 读 `MyBatisPlusConfig` | 含分页插件 + 乐观锁插件；分页插件在拦截器链**最后** |
| **R11** | 枚举齐备且可反查 | 检索 6 个枚举类 | 均含 `getEnumByValue`，返回值覆盖 DDL 注释中全部状态 |
| **R12** | 错误码齐备 | 读 `ErrorCode` | 含 `40310`–`40321`、`50002`，无重复码 |
| **R13** | 文件业务类型扩展 | 读 `FileUploadBizEnum` | 含 `activity_cover`、`activity_feedback`，`getValues()` 包含三者 |
| **R14** | Mapper 与表一一对应 | 比对 `mapper/` 与 9 张表 | 9 个 Mapper 接口；`ActivityMapper` 含 `increaseParticipants`/`decreaseParticipants` |
| **R15** | 种子数据与登录可用 | 执行登录验证 | `admin / 123456` 登录成功；`studentNo`、`userRole` 正确回显 |
| **R16** | profile 配置不误导 | 读 3 个 yml | dev 指向 `casp_db`；test/prod 的 `my_db` 已标注 `todo` 或改为 `casp_db` |
| **R17** | 构建通过 | `mvn clean compile` | exit code 0 |

---

## 3. 问题分级标准

### 3.1 分级定义

| 级别 | 名称 | 判定条件 | 典型示例 |
| --- | --- | --- | --- |
| **P0** | 阻断级 | 导致编译失败、启动失败、登录不可用、数据错误 | `isDelete` 列不存在；删 `unionId` 后 `UserServiceImpl` 不编译；种子 MD5 密码无法登录 |
| **P1** | 严重级 | 功能可用但语义错误，或会污染后续阶段 | 主键 `ASSIGN_ID` 与自增冲突；名额更新用 `updateById`；逻辑删除生成 `'now()'` |
| **P2** | 一般级 | 规范/可维护性问题，不影响运行 | 日期返回时间戳；枚举缺失用魔法数字；错误码用通用 `OPERATION_ERROR` |
| **P3** | 建议级 | 优化项，可延后 | ES 依赖是否移除；`wxmp` 是否保留；常量是否抽 `ActivityConstant` |

### 3.2 分级处置要求

| 级别 | 是否阻断门禁 | 闭环要求 |
| --- | --- | --- |
| P0 | **是** | 必须修复并复验通过，否则不得进入下一阶段 |
| P1 | **是** | 必须修复；若确需延后，须 PO 书面同意并登记到 `plan.md` 风险章 |
| P2 | 否 | M0 结束前修复；允许带入 M1，但须登记 |
| P3 | 否 | 记录到待办池，由 PO 决定是否列入 P2 阶段 |

### 3.3 问题登记规范

- 编号：`M0-ISS-001` 递增。
- 必填：编号 / 发现阶段 / 关联规则（Rxx）/ 级别 / 现象 / 根因 / 整改人 / 复验人 / 状态（OPEN→FIXED→CLOSED）。
- P0/P1 必须写"验证证据"（命令输出片段、SQL 结果、截图路径），不接受"已修复"式描述。

---

## 4. 执行流程总览

### 4.1 流程

```mermaid
flowchart LR
    T0[T0 前期准备] --> G0{G0 环境与备份就绪}
    G0 --> T1[T1 基线识别与梳理]
    T1 --> G1{G1 问题清单与方案确认}
    G1 --> T2[T2 问题排查与整改]
    T2 --> G2{G2 P0/P1 全闭环}
    G2 --> T3[T3 验证与闭环]
    T3 --> G3{G3 验收签署}
    G3 --> T4[T4 固化与常态化]
    T4 --> G4{G4 基线冻结}
```

### 4.2 门禁定义

| 门禁 | 含义 | 通过条件 |
| --- | --- | --- |
| **G0** | 开工许可 | 环境自检通过、DB 已备份、基线资料齐全 |
| **G1** | 整改许可 | 问题清单完成登记与分级，整改方案经 TL 确认 |
| **G2** | 验证许可 | 全部 P0/P1 修复完成，`mvn clean compile` 通过 |
| **G3** | 阶段验收 | 第 8 章验证全项通过，B1–B6 全部达成 |
| **G4** | 基线冻结 | 规则写入 `agent.md`/检查清单，基线 tag 已打 |

---

## 5. 阶段一：前期准备（T0）

**目标**：保证"改错可回滚、环境可复现、依据可追溯"。
**输入**：`plan.md`、`agent.md`、`sql/create_table.sql`、现有代码库。

### 5.1 执行动作

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| T0-01 | 确认 JDK 1.8、Maven、MySQL 8.0 版本可用 | BE | G0 前 | `mvn -v`、`java -version`、`mysql --version` 输出贴入执行记录 |
| T0-02 | 确认数据库连接参数（dev 指 `casp_db`，账号只读+写权限） | BE + DBA | G0 前 | 连接串已核对，`SELECT 1` 成功 |
| T0-03 | **全库备份**：`mysqldump -uroot -p casp_db > casp_db_backup_YYYYMMDD.sql` | DBA | G0 前 | 备份文件存在且大小 > 0；备份路径记入执行记录 |
| T0-04 | 代码基线快照：确认工作区无未提交改动，打基线 tag 或建分支 `feature/m0-baseline` | TL | G0 前 | `git status` 干净；分支/tag 已建 |
| T0-05 | 通读 `plan.md` 第 2–3 章、本文件第 2 章，勾选确认 | BE | G0 前 | 检查人签字（或记录"已确认"） |
| T0-06 | 建立问题登记台账（表格或 Issue 模板） | QA | G0 前 | 台账可写入（含 3.3 节字段） |
| T0-07 | 记录改造前现状：`mvn clean compile` 结果、启动日志首屏 | BE | G0 前 | 两份原始输出存档，作为"改造前对照" |
| T0-08 | 确认 `sql/create_table.sql` 会 `DROP TABLE` 的影响范围，明确"是否允许清空现有数据" | PO | G0 前 | PO 书面结论（允许/需保留哪些数据） |

### 5.2 检查点

| 检查点 | 判定标准 |
| --- | --- |
| **CP0-1** | 备份文件可用：能在临时库 `source` 恢复成功，或文件大小与表数量核对一致 |
| **CP0-2** | 环境版本匹配：JDK 1.8.x、MySQL ≥ 8.0，否则停止并升级环境 |
| **CP0-3** | 改造前基线已存档（编译结果 + 启动日志），后续可对比"是否引入新错误" |
| **CP0-4** | `T0-08` 结论已明确，未确认不得执行建库脚本 |

### 5.3 风险点与应对

| 风险 | 影响 | 应对措施 |
| --- | --- | --- |
| 直接执行建库脚本导致旧数据丢失 | 不可逆数据事故 | T0-03 备份 + T0-08 书面确认，双签后才执行 |
| 数据库账号权限不足导致建表失败 | 阻塞整改 | 提前用 `SHOW GRANTS` 核对 `CREATE/DROP/ALTER/INDEX` 权限 |
| 本地 MySQL 版本为 5.7 | `utf8mb4_unicode_ci`、`datetime ON UPDATE` 行为差异 | 升级到 8.0，或在验收记录中标注兼容性差异 |
| 分支未隔离，整改与其它需求混提 | 回滚困难 | 强制在 `feature/m0-baseline` 分支作业，一次整改一个 WS 提交 |

### 5.4 阶段出口

G0：CP0-1 ~ CP0-4 全部通过。

---

## 6. 阶段二：基线识别与梳理（T1）

**目标**：把 `plan.md` 的差距项落成"文件级、行级"的可执行清单，产出分级问题台账。
**输入**：现有代码、`sql/create_table.sql`、`plan.md` 第 3 章。

### 6.1 执行动作

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| T1-01 | 导出 9 张表结构：`SHOW FULL COLUMNS FROM 表名`，与实体做字段对照 | BE | G1 前 | 《表-实体字段对照表》，逐字段标注"一致/缺失/多余" |
| T1-02 | 执行 R01/R03/R06/R07/R08 的检索，记录命中文件与行号 | BE | G1 前 | 命中清单（文件路径 + 行号 + 代码片段） |
| T1-03 | 清点 `post` 域文件（R08），形成删除清单 | BE | G1 前 | 与 WS-05 明细表核对，数量一致（34 Java/XML + 1 JSON） |
| T1-04 | 检查 `resources/mapper/*.xml` 与实体/表的对应关系 | BE | G1 前 | `UserMapper.xml` 已确认含 `unionId`/`mpOpenId`/`isDelete` 待改；3 个 Post XML 待删 |
| T1-05 | 检查 3 个 yml 的差异（数据源、日志、knife4j） | BE | G1 前 | 《配置差异表》，标出 `my_db`、`log-impl: ''`、redis/ES 注释状态 |
| T1-06 | 建立问题台账，按 P0–P3 分级 | QA + TL | G1 前 | 台账条目 ≥ 12 条，P0/P1 有明确修复人 |
| T1-07 | TL 评审整改方案（尤其 R02、R06 两处有不确定性） | TL | G1 前 | 评审结论：方案确认 / 需调整（记录理由） |

### 6.2 检查点

| 检查点 | 判定标准 |
| --- | --- |
| **CP1-1** | 字段对照表覆盖 9 张表，无"待确认"字段 |
| **CP1-2** | 问题台账中每个 P0 都有"现象 + 根因 + 修复点文件"三要素 |
| **CP1-3** | 删除清单中的每个文件都已确认"仅被清单内文件引用"（无外部依赖） |
| **CP1-4** | TL 对 R02（逻辑删除 SQL 形态）、R06（密码升级策略）给出明确结论 |

### 6.3 风险点与应对

| 风险 | 影响 | 应对措施 |
| --- | --- | --- |
| 删除清单漏项，删后编译报错 | 返工 | 删前用 `grep -r "Post" src` 交叉验证；删后用编译验证 |
| 字段对照漏看 `notification`/`operation_log` 的"缺列" | 运行期 `Unknown column` | CP1-1 强制逐列比对，特例表单独标注 |
| R02 方案假设错误（MP 把 `now()` 包成字符串） | 逻辑删除失效 | 方案中同时准备"注解方式"作为备选，T2 阶段第一时间验证 |

### 6.4 阶段出口

G1：CP1-1 ~ CP1-4 通过，问题台账与整改方案经 TL 确认。

---

## 7. 阶段三：问题排查与整改（T2）

**目标**：按工作包（WS）逐项整改，做到"改一处、编译一次、记录一次"。
**输入**：G1 通过的问题台账与方案。

### 7.1 整改总体顺序与并行约束

```
WS-01 配置 → WS-02 依赖/密码 → (WS-03 User域 ∥ WS-05 删死代码) → WS-04 微信残留清理
   → WS-06 插件 → WS-07 日期 → (WS-08 枚举 ∥ WS-09 错误码 ∥ WS-10 文件类型)
   → WS-11 九实体+Mapper → WS-12 建库与种子 → G2
```

- WS-03 与 WS-05 可并行（文件不重叠）。
- WS-08/09/10 可并行，但必须在 WS-11 之前落地（WS-11 的实体与错误码会引用它们）。
- WS-12 必须最后执行（建库脚本会 DROP 表）。
- **每个 WS 完成即执行 `mvn -q clean compile`**，不允许攒到最后一次编译。

### 7.2 WS-01 配置基线

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `src/main/resources/application.yml`、`application-test.yml`、`application-prod.yml` |
| 依赖 | 无 |
| 关联规则 | R01、R16 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS01-1 | `mybatis-plus.global-config.db-config` 改为：`logic-delete-field: deleteTime`、`logic-delete-value: "now()"`、`logic-not-delete-value: "null"` | BE | T2 首日 | 配置 diff；`map-underscore-to-camel-case: false` 保持不变 |
| WS01-2 | 保留 dev 数据源 `jdbc:mysql://localhost:3306/casp_db`；`test/prod` 的 `my_db` 改为 `casp_db` 或补 `todo` 注释 | BE | T2 首日 | 3 个文件数据源一致或明确标注 |
| WS01-3 | 确认 `spring.session.store-type` 仍注释、`RedisAutoConfiguration` 仍 exclude | BE | T2 首日 | 无改动，记录"已确认" |
| WS01-4 | 确认 ES 配置保持注释状态；`wx`/`cos` 配置不动 | BE | T2 首日 | 记录"已确认" |
| WS01-5 | 明确日期序列化实现位置（`JsonConfig` 或 yml）**二选一**，写入 WS-07 | BE + TL | T2 首日 | 结论记录，禁止两处同时配置 |

**自检**：`grep -n "logic-delete" src/main/resources/application.yml` 输出三行且值正确。

### 7.3 WS-02 依赖与密码安全

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `pom.xml`、新增 `config/PasswordEncoderConfig.java`、`service/impl/UserServiceImpl.java`、`controller/UserController.java` |
| 依赖 | 无 |
| 关联规则 | R06 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS02-1 | `pom.xml` 增加 `org.springframework.security:spring-security-crypto`（不写版本，由 parent 管理） | BE | T2 | `mvn dependency:tree` 能列出该包 |
| WS02-2 | 新增 `config/PasswordEncoderConfig.java`，提供 `BCryptPasswordEncoder` Bean（口令强度 10） | BE | T2 | 启动后 Bean 可注入 |
| WS02-3 | `UserServiceImpl`：删除 `SALT` 常量与 `import DigestUtils`；`userRegister`/`userLogin`/`userLoginByMpOpen` 改用 `passwordEncoder.encode/matches` | BE | T2 | 类内无 `DigestUtils`、无 `SALT` |
| WS02-4 | `UserServiceImpl.userLogin` 增加**旧密文升级**：若库内密文长度 == 32 且为十六进制，则按 `MD5(SALT + 明文)` 校验，通过后立即用 BCrypt 覆盖该用户密码 | BE | T2 | 代码含明确注释"兼容历史 MD5，登录一次即升级" |
| WS02-5 | `UserController#addUser`：删除 `DigestUtils` 与 `import static ...UserServiceImpl.SALT`，默认密码改用 `passwordEncoder.encode("12345678")` | BE | T2 | Controller 内无 `DigestUtils`/`SALT` |

> 注意：`SALT` 常量被删除后，`UserController` 第 32 行的静态导入会编译失败，必须与 WS02-3 同批提交。

**自检**：`grep -rn "DigestUtils\|SALT" src/main/java` → 0 命中。

### 7.4 WS-03 用户域结构对齐

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `model/entity/User.java`、`resources/mapper/UserMapper.xml`、`model/dto/user/UserQueryRequest.java`、`UserAddRequest.java`、`UserUpdateRequest.java`、`UserUpdateMyRequest.java`、`model/vo/UserVO.java`、`model/vo/LoginUserVO.java`、`service/impl/UserServiceImpl.java`（`getQueryWrapper`） |
| 依赖 | WS-01 |
| 关联规则 | R03、R04、R05 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS03-1 | 重写 `User` 实体：`@TableId(type = IdType.AUTO)`；字段为 `id/userAccount/userPassword/userAvatar/userProfile/userRole/studentNo/userName/userCollege/userClass/userPhone/createTime/updateTime/deleteTime`；`deleteTime` 加 `@TableLogic(value = "null", delval = "now()")` | BE | T2 | 字段数 14，与 DDL 完全一致；类注释说明 `userName` 为"姓名" |
| WS03-2 | 删除 `unionId`、`mpOpenId`、`isDelete` 三个字段 | BE | T2 | 类内 0 命中 |
| WS03-3 | 重写 `UserMapper.xml`：`resultMap` 与 `Base_Column_List` 按新字段重建，去掉 `unionId/mpOpenId/isDelete` | BE | T2 | XML 中 0 处旧列；`Base_Column_List` 含 14 列（可排除 `userPassword` 的查询需另写 SQL，本期沿用全列） |
| WS03-4 | `UserQueryRequest`：删 `unionId/mpOpenId`，加 `studentNo/userName/userCollege/userClass/userRole` | BE | T2 | DTO 无旧字段 |
| WS03-5 | `UserServiceImpl#getQueryWrapper`：删 `unionId/mpOpenId` 条件，加 `studentNo` 精确、`userName`/`userCollege` 模糊 | BE | T2 | 无 `getUnionId` 调用 |
| WS03-6 | `UserAddRequest`/`UserUpdateRequest`/`UserUpdateMyRequest`：补 `studentNo/userCollege/userClass/userPhone`；`UserUpdateMyRequest` **不含** `userRole`/`userAccount`/`userPassword` | BE | T2 | 越权字段不在个人更新 DTO 中 |
| WS03-7 | `UserVO`：补 `studentNo/userName/userCollege/userClass/userPhone`，**不含** `userPassword` | BE | T2 | VO 字段与脱敏要求一致 |
| WS03-8 | `LoginUserVO`：补 `studentNo/userName/userCollege/userClass/userRole`，`userRole` 保留（前端按角色渲染菜单） | BE | T2 | 登录返回含角色 |

**自检**：`grep -rn "unionId\|mpOpenId\|isDelete" src/main` → 0 命中。

### 7.5 WS-04 微信登录残留清理（编译阻塞项）

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `service/UserService.java`、`service/impl/UserServiceImpl.java`、`controller/UserController.java` |
| 依赖 | WS-03 |
| 关联规则 | R07 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS04-1 | `UserService` 删除 `userLoginByMpOpen` 声明及 `WxOAuth2UserInfo` import | BE | T2 | 接口无微信方法 |
| WS04-2 | `UserServiceImpl` 删除该方法实现（约 L114–L143） | BE | T2 | 无 `user.setUnionId` 等调用 |
| WS04-3 | `UserController` 删除 `userLoginByWxOpen` 方法（`/login/wx_open`）及 `WxOpenConfig` 注入、相关 import | BE | T2 | 无 `/login/wx_open` 映射 |
| WS04-4 | 保留 `config/WxOpenConfig.java` 与 `wxmp/**`（未引用 User 新字段） | BE | T2 | 这两个文件不报编译错 |

> 若产品坚持保留微信登录，须改为"另建 `user_third_party` 表"，属表结构变更，**不在 M0 范围**，需走变更评审。

**自检**：`grep -rn "userLoginByMpOpen\|wx_open\|unionId" src/main/java` → 0 命中。

### 7.6 WS-05 死代码清除（post 域）

| 项 | 内容 |
| --- | --- |
| 涉及目录 | `controller`、`service`、`service/impl`、`mapper`、`model/{entity,dto,vo}`、`esdao`、`job`、`resources/mapper`、`src/test` |
| 依赖 | 无（可与 WS-03 并行） |
| 关联规则 | R08 |

**删除明细（共 34 个 Java/XML + 1 个 JSON）**

| 分组 | 文件 |
| --- | --- |
| Controller（3） | `PostController`、`PostFavourController`、`PostThumbController` |
| Service 接口（3） | `PostService`、`PostFavourService`、`PostThumbService` |
| Service 实现（3） | `PostServiceImpl`、`PostFavourServiceImpl`、`PostThumbServiceImpl` |
| Mapper（3） | `PostMapper`、`PostFavourMapper`、`PostThumbMapper` |
| Mapper XML（3） | `PostMapper.xml`、`PostFavourMapper.xml`、`PostThumbMapper.xml` |
| Entity（3） | `Post`、`PostFavour`、`PostThumb` |
| DTO（8） | `dto/post/{PostAddRequest,PostEditRequest,PostEsDTO,PostQueryRequest,PostUpdateRequest}`、`dto/postfavour/{PostFavourAddRequest,PostFavourQueryRequest}`、`dto/postthumb/PostThumbAddRequest` |
| VO（1） | `PostVO` |
| ES（1） | `esdao/PostEsDao` |
| Job（2） | `job/once/FullSyncPostToEs`、`job/cycle/IncSyncPostToEs` |
| 测试（4） | `PostFavourServiceTest`、`PostThumbServiceTest`、`PostMapperTest`、`PostFavourMapperTest` |
| 资源（1） | `sql/post_es_mapping.json` |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS05-1 | 删除前执行 `grep -rn "Post\|post" src/main/java`，确认引用仅限清单内文件 | BE | T2 | 检索结果存档 |
| WS05-2 | 按上表删除文件 | BE | T2 | 文件不存在 |
| WS05-3 | 保留 `job/`、`esdao/` 空目录（M3 会复用 `job`）；`@EnableScheduling` 不动 | BE | T2 | `MainApplication` 未改动 |
| WS05-4 | `spring-boot-starter-data-elasticsearch` 依赖**暂保留**；若启动出现 ES 连接报错，再移除依赖并记录 | BE | T2 | 启动日志无 ES 异常（或已按预案处理） |

**自检**：`grep -rn "Post" src` → 仅 `TemplateController.java.ftl` 的 `@PostMapping` 命中（可接受）；`mvn clean compile` 通过。

### 7.7 WS-06 MyBatis-Plus 插件与逻辑删除落地

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `config/MyBatisPlusConfig.java` |
| 依赖 | WS-01 |
| 关联规则 | R02、R10 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS06-1 | 注册 `OptimisticLockerInnerInterceptor` | BE | T2 | Bean 内可见 |
| WS06-2 | 保持 `PaginationInnerInterceptor(DbType.MYSQL)` 且**最后添加**（MP 官方要求分页插件放链尾） | BE | T2 | 代码顺序正确 |
| WS06-3 | 启动后触发一次查询与一次 `removeById`，核对控制台 SQL 形态（R02） | BE | T2 | SQL 片段存档；若为 `'now()'` 则改用 `@TableLogic` 注解值并复查 |

> 说明：`@TableLogic(value="null", delval="now()")` 与 yml 全局配置同时存在时，注解优先。若两处冲突导致生成异常，保留注解、yml 只留 `logic-delete-field`。

### 7.8 WS-07 日期序列化统一

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `config/JsonConfig.java`（或 yml，按 WS01-5 结论） |
| 依赖 | WS-01 |
| 关联规则 | R09 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS07-1 | 在 `SimpleModule` 中注册 `Date` 的序列化器与反序列化器，格式 `yyyy-MM-dd HH:mm:ss`，时区 `GMT+8` | BE | T2 | 代码可读，注释说明"与 DB TIME_ZONE=+08:00 对齐" |
| WS07-2 | 保留原有 `Long`→`String` 序列化（不得覆盖或删除） | BE | T2 | `ToStringSerializer` 仍注册 |
| WS07-3 | 验证：`/user/get/login` 的 `createTime` 为字符串日期，`id` 为字符串 | BE | T2 | 响应片段存档 |

### 7.9 WS-08 枚举基线

| 项 | 内容 |
| --- | --- |
| 涉及文件 | 新增 `model/enums/{ActivityStatusEnum,SignUpStatusEnum,CheckInStatusEnum,CheckInTypeEnum,NotifyTypeEnum,CreditTypeEnum}.java` |
| 依赖 | 无 |
| 关联规则 | R11 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS08-1 | 每个枚举含 `text`、`value`（`Integer` 或 `String` 按字段类型）、私有构造、`getValues()`、`getEnumByValue()` | BE | T2 | 与 `UserRoleEnum` 结构一致 |
| WS08-2 | `ActivityStatusEnum`：0 待审核 / 1 已通过 / 2 进行中 / 3 已结束 / 4 已驳回 / 5 已取消 | BE | T2 | 全覆盖 |
| WS08-3 | `SignUpStatusEnum`：0 待审核 / 1 已报名 / 2 已取消 / 3 已签到 / 4 爽约 / 5 报名驳回 | BE | T2 | 全覆盖 |
| WS08-4 | `CheckInStatusEnum`：1 正常 / 2 迟到 / 3 补签 / 4 无效；`CheckInTypeEnum`：1 扫码 / 2 手动 / 3 定位 / 4 补签 | BE | T2 | 全覆盖 |
| WS08-5 | `NotifyTypeEnum`：system/activity/audit/signUp；`CreditTypeEnum`：second_class/comprehensive/volunteer | BE | T2 | 字符串枚举 |
| WS08-6 | 新增 `constant/ActivityConstant.java`（`MAX_PAGE_SIZE=20`、`ADMIN_MAX_PAGE_SIZE=100`、`SIGN_UP_DEFAULT_STATUS` 等） | BE | T2 | 常量集中，无魔法值 |

### 7.10 WS-09 错误码扩展

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `common/ErrorCode.java` |
| 依赖 | 无 |
| 关联规则 | R12 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS09-1 | 追加 40310–40321 共 12 个业务码，语义严格对齐 `plan.md` 5.4 表 | BE | T2 | 码值不重复、不与既有 40000/40100/40101/40300/40400/50000/50001 冲突 |
| WS09-2 | 追加 `50002 CONCURRENT_ERROR` | BE | T2 | — |

### 7.11 WS-10 文件上传业务类型

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `model/enums/FileUploadBizEnum.java`、`constant/FileConstant.java` |
| 依赖 | 无 |
| 关联规则 | R13 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS10-1 | 新增 `ACTIVITY_COVER("活动封面","activity_cover")`、`ACTIVITY_FEEDBACK("活动评价图片","activity_feedback")` | BE | T2 | `getValues()` 返回 3 项 |
| WS10-2 | 确认 `FileController` 校验逻辑对新增值自动生效（走 `getValues()`，无需改） | BE | T2 | 记录"已确认无硬编码" |

### 7.12 WS-11 九实体 + 九 Mapper 落地

| 项 | 内容 |
| --- | --- |
| 涉及文件 | `model/entity/*.java`、`mapper/*.java`、`resources/mapper/ActivityMapper.xml` |
| 依赖 | WS-01、WS-08、WS-09 |
| 关联规则 | R03、R04、R05、R14 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS11-1 | 新增 8 个实体（`User` 已在 WS-03 完成）：`Activity`、`ActivityCategory`、`ActivitySignUp`、`ActivityCheckIn`、`StudentCreditRecord`、`Notification`、`ActivityFeedback`、`OperationLog` | BE | T2 | 字段名与 DDL 完全一致；`@TableId(type = IdType.AUTO)` |
| WS11-2 | 特例校验：`Notification` 无 `updateTime`；`OperationLog` 无 `deleteTime` 且**不加** `@TableLogic` | BE | T2 | 与 R05 一致 |
| WS11-3 | `Activity.credit` 与 `StudentCreditRecord.credit` 用 `BigDecimal` | BE | T2 | 无 `double/float` |
| WS11-4 | 新增 8 个 Mapper 接口（与 `UserMapper` 合计 9 个），均 `extends BaseMapper<T>`，本阶段不加业务方法 | BE | T2 | 数量与表一一对应 |
| WS11-5 | `ActivityMapper` 增加 `int increaseParticipants(Long activityId)`、`int decreaseParticipants(Long activityId)`，并在 `ActivityMapper.xml` 写条件 UPDATE（见 `agent.md` 5.8） | BE | T2 | SQL 含 `deleteTime IS NULL`、`status = 1`、`currentParticipants &lt; maxParticipants` |
| WS11-6 | 为 `ActivityQueryRequest` 等 DTO 预留包目录（本期可只建空包，不实现接口） | BE | T2 | 目录结构符合 `plan.md` 第 4 章 |

> WS11-5 的方法本期不被调用，但先落地可避免 M4 返工；**不得**在 M0 加任何 Service/Controller 调用它。

**自检**：`ls src/main/java/com/yupi/springbootinit/mapper` 应有 9 个 Mapper（删 Post 后：User、Activity、ActivityCategory、ActivitySignUp、ActivityCheckIn、StudentCreditRecord、Notification、ActivityFeedback、OperationLog）。

### 7.13 WS-12 建库与种子数据

| 项 | 内容 |
| --- | --- |
| 涉及对象 | MySQL `casp_db`、`sql/create_table.sql` |
| 依赖 | WS-01~WS-11 全部完成（脚本会 DROP 表） |
| 关联规则 | R15、R02 |

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| WS12-1 | 再次确认 T0-03 备份存在（脚本含 `DROP TABLE`） | DBA | T2 末 | 备份文件路径记录 |
| WS12-2 | 执行脚本：`mysql -h127.0.0.1 -P3306 -uroot -p casp_db < sql/create_table.sql`（或 Navicat 整文件运行） | DBA | T2 末 | 9 张表存在；`activity_category` 5 行、`user` 2 行、`activity` 2 行 |
| WS12-3 | **密码策略落地（二选一，TL 定稿）**：<br>方案 A（推荐）：保留种子 MD5，依赖 WS02-4 的登录升级；<br>方案 B：用 BCrypt 重新生成 `123456` 密文，`UPDATE user SET userPassword='$2a$...' WHERE userAccount IN ('admin','2023010101')` | BE + DBA | T2 末 | 登录成功；`SELECT userPassword FROM user` 前缀符合所选方案 |
| WS12-4 | 若选方案 B，提供可复用的 `BCryptPasswordEncoder#encode` 临时验证入口（测试类或注释掉的 main），**不留在生产代码路径** | BE | T2 末 | 生成方式有记录，代码无残留调试类 |
| WS12-5 | 核对 5 条分类、2 条示例活动数据完整 | DBA | T2 末 | 数量与脚本注释一致 |

### 7.14 阶段三检查点

| 检查点 | 判定标准 |
| --- | --- |
| **CP2-1** | 每个 WS 完成后均有 `mvn -q clean compile` 成功记录（至少 12 次） |
| **CP2-2** | R01/R03/R06/R07/R08 检索全部 0 命中 |
| **CP2-3** | `mvn clean compile` 整体通过，且**未新增** warning |
| **CP2-4** | 9 个实体、9 个 Mapper 与表一一对应（人工比对 + 启动验证） |
| **CP2-5** | 问题台账中所有 P0/P1 状态为 `FIXED`（待复验） |

### 7.15 阶段三风险点与应对

| 风险 | 影响 | 应对措施 |
| --- | --- | --- |
| 删 `SALT` 后 `UserController` 静态导入未清理 | 编译失败 | WS02-3/WS02-5 同批提交，编译一次验证 |
| 删 `unionId` 后 `UserMapper.xml` 未同步 | 启动即 `Unknown column` | WS03-3 与 WS03-1 同批；启动验证列为 CP2-4 |
| MP 逻辑删除把 `now()` 当字符串 | 删除报 `Incorrect datetime value` | CP2 首项就验证 R02；失败立刻切 `@TableLogic` 注解方案 |
| 建库脚本误连到 test/prod 的 `my_db` | 写错库、数据混乱 | WS12 前核对连接串；执行后 `SELECT DATABASE()` 确认 |
| 种子 MD5 与 BCrypt 不匹配 | 登录失败，误判为代码问题 | WS12-3 明确二选一；登录失败先查 `userPassword` 前缀 |
| 删除 job 后 `@EnableScheduling` 无任务，误以为配置失效 | 无实际影响 | 保留注解，M3 会用；记录说明 |
| ES 依赖存在但无数据源 | 启动告警/连接异常 | 删 `esdao` 后观察启动日志；异常则移除依赖并记录 |
| 一次提交混合多个 WS | 回滚粒度粗 | 约定"一个 WS 一个 commit"，commit message 前缀 `M0-WSxx:` |

### 7.16 阶段出口

G2：CP2-1 ~ CP2-5 全部通过。

---

## 8. 阶段四：验证与闭环（T3）

**目标**：用独立视角（QA）证明基线达标，关闭全部 P0/P1，形成可签署的验收证据。

### 8.1 构建验证

| 编号 | 动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| V-01 | `mvn -q clean compile` | QA | T3 | exit 0；与 T0-07 基线对比无新增错误 |
| V-02 | `mvn clean package -DskipTests` | QA | T3 | 生成 `target/springboot-init-0.0.1-SNAPSHOT.jar` |
| V-03 | `mvn test`（仅保留的 User 相关与 `MainApplicationTests`） | QA | T3 | 无失败；被删测试已同步移除 |

### 8.2 启动验证

| 编号 | 动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| V-04 | `mvn spring-boot:run`（dev profile） | QA | T3 | 启动成功，端口 8101 |
| V-05 | 扫描启动日志关键字：`Unknown column`、`Table`、`BeanCreationException`、`Failed to` | QA | T3 | 0 命中（`Failed to` 中 wx/cos 的占位配置告警可豁免并记录） |
| V-06 | 访问 `http://localhost:8101/api/doc.html` | QA | T3 | 页面可打开，接口分组可见 |
| V-07 | 登录冒烟：`POST /api/user/login` `{"userAccount":"admin","userPassword":"123456"}` | QA | T3 | `code=0`，返回 `LoginUserVO`，`id` 为字符串，`userRole=admin` |
| V-08 | `GET /api/user/get/login`（带 session） | QA | T3 | 返回当前用户；**无 `userPassword` 字段**；`createTime` 为 `yyyy-MM-dd HH:mm:ss` |
| V-09 | 越权冒烟：普通学生 `POST /api/user/list/page/vo` | QA | T3 | 返回 `40101` |

### 8.3 数据一致性验证

| 编号 | 动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| V-10 | 对 9 张表逐表 `SELECT COUNT(*)` | DBA | T3 | 均可执行；种子数量符合 WS12-5 |
| V-11 | 逐表 `SELECT * FROM 表 LIMIT 1` | DBA | T3 | 无 `Unknown column` |
| V-12 | 逻辑删除实测：新增一条测试分类 → 调 `removeById`（或临时接口）→ 查询 | BE + DBA | T3 | `deleteTime` 非空；列表查询不再返回该行；控制台 SQL 符合 R02 |
| V-13 | 主键实测：插入一条分类，`id` 为自增连续值 | DBA | T3 | 不是 19 位雪花 id |
| V-14 | 密码实测：`SELECT userPassword FROM user WHERE userAccount='admin'` | DBA | T3 | 按 WS12-3 所选方案，或登录一次后变 `$2a$` 前缀（方案 A） |

### 8.4 结构与规范复核

| 编号 | 动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| V-15 | 按第 2 章 R01–R17 逐条复核并打勾 | QA | T3 | 复核表全绿，或例外项有 PO 签字 |
| V-16 | 比对 `plan.md` 1.5 节清单：应修改/新增/删除的文件是否全部落实 | TL | T3 | 无遗漏、无多余改动 |
| V-17 | 检查是否引入范围外改动（业务接口、表结构、依赖） | TL | T3 | 0 处越界（越界须回退） |

### 8.5 问题闭环与签署

| 编号 | 动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| V-18 | 逐条复验 P0/P1，状态改为 `CLOSED` 并附证据 | QA | T3 | 台账中 P0/P1 无 `OPEN`/`FIXED` |
| V-19 | P2/P3 处置决策：M0 内修复或带入 M1 | PO | T3 | 决策记录 |
| V-20 | 填写《M0 验收签署单》：B1–B6 逐项结论 + 签字 | PO + TL + QA | T3 | 签署单存档 |

### 8.6 检查点

| 检查点 | 判定标准 |
| --- | --- |
| **CP3-1** | V-01~V-03 全绿，jar 可产出 |
| **CP3-2** | V-04~V-09 全绿，登录与鉴权链可用 |
| **CP3-3** | V-10~V-14 全绿，逻辑删除与自增实测通过 |
| **CP3-4** | V-15~V-17 全绿，无越界改动 |
| **CP3-5** | P0/P1 问题全部 `CLOSED`，签署单完成 |

### 8.7 风险点与应对

| 风险 | 影响 | 应对措施 |
| --- | --- | --- |
| QA 用同一份数据复验，掩盖数据问题 | 假通过 | V-10/V-11 由 DBA 独立执行；V-12 使用新建测试数据并事后清理 |
| dev 日志开启但 prod `log-impl: ''`，SQL 无法核对 | R02 无法验证 | 统一在 dev profile 验证；prod 只验启动与连通性 |
| `mvn test` 因删除测试后残留 import 失败 | 构建阻塞 | V-03 失败时按报错清理残留引用，重新执行 |
| 签署流于形式 | 基线不实 | 签署单必须附"证据附件索引"（命令输出、SQL 结果、页面截图路径） |

### 8.8 阶段出口

G3：CP3-1 ~ CP3-5 通过，验收签署单完成。

---

## 9. 阶段五：固化与常态化（T4）

**目标**：让"基线规则"变成后续每个阶段开工前必过的自动/半自动检查，防止回退。

### 9.1 执行动作

| 编号 | 执行动作 | 责任 | 时间节点 | 输出物标准 |
| --- | --- | --- | --- | --- |
| T4-01 | 将第 2 章 R01–R17 规则追加到 `agent.md` 的"完成自检清单"（不重复正文，仅引用本文件规则号） | TL | G4 前 | `agent.md` 自检项含 `R01–R17` 引用 |
| T4-02 | 形成《基线巡检命令清单》（可直接粘贴执行，见附录 A），纳入每个 M1–M10 阶段的开工步骤 | BE | G4 前 | 清单可用，单次执行无报错 |
| T4-03 | 固化数据结构约定：`@TableId(AUTO)`、`@TableLogic deleteTime`、`BigDecimal` 金额、驼峰列名，写入 `agent.md` 5.3/5.10 | TL | G4 前 | 条款存在 |
| T4-04 | 提交规范：commit 前缀 `M0-WSxx:`，一个 WS 一个提交；分支 `feature/m0-baseline` 合并前 squash | TL | G4 前 | Git 历史可追溯 |
| T4-05 | 打基线 tag（如 `baseline-m0`），作为 M1 起点 | TL | G4 前 | tag 存在且指向合并后提交 |
| T4-06 | 更新项目看板：关闭 M0 卡片，新建 M1–M10 卡片（引用 `plan.md` 阶段章节） | PO | G4 前 | 看板状态正确 |
| T4-07 | 沉淀问题案例：把 T2 中实际踩到的坑补进 `agent.md` 第 10 章陷阱表 | BE | G4 前 | 至少补充实际遇到的新条目（无则不强行编造） |
| T4-08 | 归档证据：备份文件、日志、SQL 结果、签署单统一放 `doc/m0/`（或团队约定位置） | QA | G4 前 | 目录结构清晰，命名含日期 |

### 9.2 检查点

| 检查点 | 判定标准 |
| --- | --- |
| **CP4-1** | 规则已固化到 `agent.md`，且下一位开发者按文档可独立复现巡检 |
| **CP4-2** | 基线 tag 已打，`git describe` 可查 |
| **CP4-3** | 证据归档完整：B1–B6 每项至少 1 份证据 |

### 9.3 风险点与应对

| 风险 | 影响 | 应对措施 |
| --- | --- | --- |
| 规则只写在文档，后续无人执行 | 基线回退 | 巡检清单进"阶段开工步骤"，作为门禁 G0 的一部分 |
| 证据存放分散 | 验收追溯困难 | 统一 `doc/m0/` 目录，命名 `YYYYMMDD-事项-结论` |
| 后续阶段为赶进度绕过规则 | 架构腐蚀 | `agent.md` 第 8 章"禁止事项"已含硬约束；TL 评审时按 R 规则抽查 |

### 9.4 阶段出口

G4：CP4-1 ~ CP4-3 通过，基线冻结，M1 可启动。

---

## 10. 任务清单

> 可直接导入看板。`依赖` 列写前置任务 ID；`门禁` 列表示该任务所属门禁。

### 10.1 阶段一

| ID | 任务 | 责任 | 依赖 | 门禁 | 输出物 |
| --- | --- | --- | --- | --- | --- |
| M0-001 | 环境版本核对（JDK/Maven/MySQL） | BE | — | G0 | 版本输出记录 |
| M0-002 | 确认 DB 连接与账号权限 | BE/DBA | M0-001 | G0 | 连接与 `SHOW GRANTS` 记录 |
| M0-003 | 全库备份 | DBA | M0-002 | G0 | 备份文件 |
| M0-004 | 代码基线快照/分支 | TL | — | G0 | 分支或 tag |
| M0-005 | 建立问题台账 | QA | — | G0 | 台账 |
| M0-006 | 记录改造前编译与启动现状 | BE | M0-004 | G0 | 原始输出存档 |
| M0-007 | 确认建库脚本数据清空授权 | PO | M0-003 | G0 | 书面结论 |

### 10.2 阶段二

| ID | 任务 | 责任 | 依赖 | 门禁 | 输出物 |
| --- | --- | --- | --- | --- | --- |
| M0-008 | 9 张表结构导出与实体字段对照 | BE | M0-001 | G1 | 字段对照表 |
| M0-009 | R01/R03/R06/R07/R08 检索并记录命中 | BE | M0-008 | G1 | 命中清单 |
| M0-010 | `post` 域删除清单核对 | BE | M0-009 | G1 | 34+1 文件清单 |
| M0-011 | 3 个 yml 差异梳理 | BE | — | G1 | 配置差异表 |
| M0-012 | 问题分级与台账登记 | QA/TL | M0-009、M0-011 | G1 | 问题台账（≥12 条） |
| M0-013 | 整改方案评审（R02/R06 定稿） | TL | M0-012 | G1 | 评审结论 |

### 10.3 阶段三

| ID | 任务 | 责任 | 依赖 | 门禁 | 输出物 |
| --- | --- | --- | --- | --- | --- |
| M0-014 | WS-01 配置基线 | BE | M0-013 | G2 | yml diff |
| M0-015 | WS-02 依赖与密码（含 Bean） | BE | M0-014 | G2 | pom + `PasswordEncoderConfig` |
| M0-016 | WS-03 用户域结构对齐 | BE | M0-014 | G2 | Entity/XML/DTO/VO diff |
| M0-017 | WS-04 微信登录残留清理 | BE | M0-016 | G2 | 编译通过 |
| M0-018 | WS-05 死代码清除 | BE | M0-010 | G2 | 删除记录 + 编译通过 |
| M0-019 | WS-06 插件与逻辑删除 | BE | M0-014 | G2 | 配置类 diff + SQL 证据 |
| M0-020 | WS-07 日期序列化 | BE | M0-014 | G2 | `JsonConfig` diff |
| M0-021 | WS-08 枚举基线 | BE | M0-014 | G2 | 6 枚举 + 常量类 |
| M0-022 | WS-09 错误码扩展 | BE | M0-014 | G2 | `ErrorCode` diff |
| M0-023 | WS-10 文件业务类型 | BE | — | G2 | 枚举 diff |
| M0-024 | WS-11 九实体九 Mapper | BE | M0-019、M0-021、M0-022 | G2 | 17 个新文件 |
| M0-025 | WS-12 建库与种子数据 | DBA/BE | M0-015~M0-024 | G2 | 建库结果 + 登录成功 |
| M0-026 | 问题状态更新为 FIXED | BE | M0-025 | G2 | 台账更新 |

### 10.4 阶段四

| ID | 任务 | 责任 | 依赖 | 门禁 | 输出物 |
| --- | --- | --- | --- | --- | --- |
| M0-027 | 构建验证（compile/package/test） | QA | M0-026 | G3 | 命令输出 |
| M0-028 | 启动与日志验证 | QA | M0-027 | G3 | 日志片段 |
| M0-029 | 接口冒烟（登录/取用户/越权） | QA | M0-028 | G3 | 请求响应记录 |
| M0-030 | 数据验证（9 表 + 逻辑删除 + 自增） | DBA | M0-028 | G3 | SQL 结果 |
| M0-031 | R01–R17 规则复核 | QA | M0-029、M0-030 | G3 | 复核表 |
| M0-032 | 越界改动检查 | TL | M0-031 | G3 | 结论 |
| M0-033 | 问题闭环 + 验收签署 | PO/TL/QA | M0-032 | G3 | 签署单 |

### 10.5 阶段五

| ID | 任务 | 责任 | 依赖 | 门禁 | 输出物 |
| --- | --- | --- | --- | --- | --- |
| M0-034 | 规则固化进 `agent.md` | TL | M0-033 | G4 | 文档 diff |
| M0-035 | 巡检命令清单落地 | BE | M0-034 | G4 | 可执行清单 |
| M0-036 | 打基线 tag 与看板更新 | TL/PO | M0-033 | G4 | tag + 看板 |
| M0-037 | 证据归档 | QA | M0-033 | G4 | `doc/m0/` |

---

## 11. 里程碑节点

| 里程碑 | 名称 | 进入条件 | 出口条件（可验证） | 责任人 |
| --- | --- | --- | --- | --- |
| **M0-G0** | 开工就绪 | 文档评审通过 | 环境/备份/分支/台账/授权 5 项齐备 | TL |
| **M0-G1** | 整改就绪 | G0 通过 | 问题台账分级完成、方案经 TL 确认 | TL |
| **M0-G2** | 代码整改完成 | G1 通过 | 全部 WS 完成、`mvn clean compile` 通过、P0/P1 全部 `FIXED` | BE |
| **M0-G3** | 验收通过 | G2 通过 | B1–B6 达成、R01–R17 全绿、签署单完成 | PO |
| **M0-G4** | 基线冻结 | G3 通过 | 规则固化、tag 已打、证据归档 | TL |

---

## 12. 验收标准

### 12.1 功能验收

| 项 | 标准 |
| --- | --- |
| 登录 | `admin/123456` 登录成功，返回 `LoginUserVO`，`userRole=admin` |
| 当前用户 | `/user/get/login` 返回本人信息，无密码字段 |
| 鉴权 | 学生访问管理员接口返回 `40101`；封禁用户登录被拒 |
| 逻辑删除 | 删除后数据不可见，库中 `deleteTime` 非空 |
| 主键 | 新增记录 id 为自增小整数 |
| 分页 | 管理员用户分页返回结构正确（`Page`） |

### 12.2 结构与代码验收

| 项 | 标准 |
| --- | --- |
| 实体 | 9 个实体与 9 张表字段一一对应，`IdType.AUTO`，`deleteTime` 逻辑删除 |
| 特例 | `Notification` 无 `updateTime`；`OperationLog` 无 `deleteTime` |
| Mapper | 9 个 Mapper + 1 个 `ActivityMapper.xml`；条件更新 SQL 含全部必要条件 |
| 枚举 | 6 个状态枚举可反查，值覆盖 DDL 注释 |
| 错误码 | 40310–40321、50002 齐备且不重复 |
| 密码 | 无 MD5 加密代码；密文为 BCrypt 或具备升级路径 |
| 残留 | `isDelete`/`unionId`/`mpOpenId`/`Post` 域 0 命中 |
| 越界 | 无业务接口、无表结构变更、无计划外依赖 |

### 12.3 构建与启动验收

| 项 | 标准 |
| --- | --- |
| 编译 | `mvn clean compile` exit 0，无新增 warning |
| 打包 | 产出可执行 jar |
| 测试 | `mvn test` 无失败 |
| 启动 | 8101 端口启动成功，无 `Unknown column`/`Table doesn't exist`/Bean 创建失败 |
| 文档 | `/api/doc.html` 可访问 |

### 12.4 数据验收

| 项 | 标准 |
| --- | --- |
| 表结构 | 9 张表存在，字符集 `utf8mb4`，引擎 InnoDB |
| 种子 | 1 管理员 + 1 学生；5 分类；2 示例活动 |
| 字段 | 每表 `SELECT * LIMIT 1` 无错 |
| 一致性 | `currentParticipants` 初始为 0，与报名表一致（此时均为 0） |

### 12.5 文档验收

| 项 | 标准 |
| --- | --- |
| 问题台账 | P0/P1 全部 `CLOSED` 且附证据 |
| 验收签署单 | B1–B6 逐项结论 + 三方签字 |
| 证据归档 | 按 `doc/m0/` 命名规范存放 |
| 规则固化 | `agent.md` 含 R01–R17 引用与新增陷阱 |

### 12.6 单条问题闭环判据（Definition of Closed）

一条问题只有同时满足以下条件才可置为 `CLOSED`：

1. 修复代码已提交（commit 关联问题编号）。
2. 该问题对应的 R 规则复核通过（0 命中或判定为预期）。
3. 至少一条运行期证据（SQL 结果 / 接口响应 / 日志片段）。
4. 复验人与整改人不是同一人。
5. 无新增关联问题（若引入，需另开单并说明关联关系）。

---

## 13. 检查点总表

| 检查点 | 所属阶段 | 判定标准 | 责任 |
| --- | --- | --- | --- |
| CP0-1 | 前期准备 | 备份可恢复 | DBA |
| CP0-2 | 前期准备 | 环境版本匹配 | BE |
| CP0-3 | 前期准备 | 改造前基线已存档 | BE |
| CP0-4 | 前期准备 | 数据清空授权明确 | PO |
| CP1-1 | 识别梳理 | 字段对照表完整 | BE |
| CP1-2 | 识别梳理 | P0 三要素齐全 | QA |
| CP1-3 | 识别梳理 | 删除清单无外部依赖 | BE |
| CP1-4 | 识别梳理 | R02/R06 方案定稿 | TL |
| CP2-1 | 整改 | 每 WS 编译通过 | BE |
| CP2-2 | 整改 | 5 项检索 0 命中 | BE |
| CP2-3 | 整改 | 整体编译通过无新增 warning | BE |
| CP2-4 | 整改 | 实体/Mapper 与表一一对应 | BE |
| CP2-5 | 整改 | P0/P1 均 `FIXED` | QA |
| CP3-1 | 验证 | 构建三连通过 | QA |
| CP3-2 | 验证 | 启动与鉴权链可用 | QA |
| CP3-3 | 验证 | 数据与逻辑删除实测通过 | DBA |
| CP3-4 | 验证 | 规则复核与越界检查通过 | TL |
| CP3-5 | 验证 | P0/P1 `CLOSED` + 签署完成 | PO |
| CP4-1 | 固化 | 规则写入 `agent.md` | TL |
| CP4-2 | 固化 | 基线 tag 存在 | TL |
| CP4-3 | 固化 | 证据归档完整 | QA |

---

## 14. 风险登记册

| ID | 风险 | 概率 | 影响 | 等级 | 应对 | 责任人 | 触发信号 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| RISK-01 | 建库脚本 DROP 表导致数据丢失 | 中 | 高 | **P0** | 强制备份 + 书面授权（T0-03/T0-08） | DBA/PO | 执行脚本前未确认备份 |
| RISK-02 | 逻辑删除生成 `'now()'` 导致删除失败 | 中 | 高 | **P0** | 优先用 `@TableLogic` 注解值；CP2 首项验证 | BE | 控制台 SQL 出现引号包裹 |
| RISK-03 | 删除 `SALT`/`unionId` 后编译连锁失败 | 高 | 中 | **P1** | 相关 WS 同批提交、每步编译 | BE | `mvn compile` 报 cannot find symbol |
| RISK-04 | `UserMapper.xml` 未同步导致启动失败 | 中 | 高 | **P0** | WS03-1/WS03-3 同批；V-04/V-05 验证 | BE | 启动日志 `Unknown column` |
| RISK-05 | 种子 MD5 与 BCrypt 不匹配 | 高 | 中 | **P1** | WS12-3 二选一 + 登录冒烟 | BE | 登录返回"用户不存在或密码错误" |
| RISK-06 | 误用 test/prod profile 连错库 | 低 | 高 | **P1** | WS12 前 `SELECT DATABASE()` | BE | 数据写入 `my_db` |
| RISK-07 | 删除清单漏项 | 中 | 中 | **P2** | 删前 grep + 删后编译 | BE | 编译报缺类 |
| RISK-08 | ES 依赖无数据源引发启动异常 | 低 | 中 | **P2** | 先保留依赖观察，异常再移除 | BE | 启动 `Failed to` ES |
| RISK-09 | 日期格式改动影响既有前端/测试断言 | 低 | 中 | **P2** | 在 `plan.md` 前端契约处标注变更 | TL | 前端解析时间失败 |
| RISK-10 | 一次提交混合多 WS，回滚困难 | 中 | 中 | **P2** | 一个 WS 一个 commit | TL | diff 覆盖多个 WS |
| RISK-11 | 证据缺失导致验收争议 | 中 | 低 | **P3** | 8.x 每步留痕 | QA | 签署单无附件索引 |
| RISK-12 | 单人项目缺少独立复验 | 中 | 中 | **P2** | 至少用"改造前存档 vs 改造后结果"做差异对比复验 | PO | 无第二人复验记录 |

---

## 15. 回滚与应急

| 场景 | 处置步骤 |
| --- | --- |
| 建库脚本执行错误 / 数据损坏 | 1) 停止应用；2) 用 T0-03 备份恢复：`mysql -uroot -p casp_db < 备份文件`；3) 核对表数量；4) 记录事故到台账 |
| 代码整改引入不可控问题 | 1) `git reset --hard` 回到 `feature/m0-baseline` 上一个正常提交（或 T0-04 基线）；2) 重跑 `mvn clean compile`；3) 缩小改动范围重做对应 WS |
| 逻辑删除方案失败 | 1) 回退 yml 与实体注解到上一版本；2) 改用 `@TableLogic(value="null", delval="now()")`；3) 重测 R02 |
| 登录不可用且无法快速定位 | 1) 先查 `userPassword` 前缀判断是密码问题还是代码问题；2) 密码问题走 WS12-3 方案 B 重刷；3) 代码问题回退 WS-02 |
| 门禁未过但进度压力大 | 不允许跳过 P0；可先并行开发 M1 的 DTO/VO 骨架（不依赖基线运行），但**合并前必须过 G2** |

---

## 附录 A：命令清单（可直接执行）

```powershell
# 1. 环境核对
java -version
mvn -v

# 2. 编译
mvn -q clean compile

# 3. 打包
mvn clean package -DskipTests

# 4. 启动
mvn spring-boot:run

# 5. 残留检索（全部应 0 命中，@PostMapping 除外）
Select-String -Path (Get-ChildItem -Recurse -Include *.java,*.xml,*.yml src) -Pattern "isDelete"
Select-String -Path (Get-ChildItem -Recurse -Include *.java src) -Pattern "IdType.ASSIGN_ID"
Select-String -Path (Get-ChildItem -Recurse -Include *.java src) -Pattern "DigestUtils|SALT"
Select-String -Path (Get-ChildItem -Recurse -Include *.java,*.xml src) -Pattern "unionId|mpOpenId|userLoginByMpOpen"
Select-String -Path (Get-ChildItem -Recurse -Include *.java,*.xml src) -Pattern "Post(EsDTO|Mapper|Service|Controller|Thumb|Favour|VO)"

# 6. 建库（先确认 DATABASE()，再执行）
mysql -h127.0.0.1 -P3306 -uroot -p -e "SELECT DATABASE();"
mysql -h127.0.0.1 -P3306 -uroot -p casp_db < sql/create_table.sql

# 7. 登录冒烟（PowerShell 保留 session）
$s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
Invoke-RestMethod -Uri http://localhost:8101/api/user/login -Method Post `
  -ContentType 'application/json' -WebSession $s `
  -Body '{"userAccount":"admin","userPassword":"123456"}'
Invoke-RestMethod -Uri http://localhost:8101/api/user/get/login -WebSession $s
```

> 生产 profile 已关闭 SQL 日志（`log-impl: ''`），R02 的 SQL 形态校验**必须在 dev profile** 下完成。

---

## 附录 B：校验 SQL

```sql
-- B1 表清单与行数
SELECT 'user' t, COUNT(*) c FROM `user`
UNION ALL SELECT 'activity_category', COUNT(*) FROM activity_category
UNION ALL SELECT 'activity', COUNT(*) FROM activity
UNION ALL SELECT 'activity_sign_up', COUNT(*) FROM activity_sign_up
UNION ALL SELECT 'activity_check_in', COUNT(*) FROM activity_check_in
UNION ALL SELECT 'student_credit_record', COUNT(*) FROM student_credit_record
UNION ALL SELECT 'notification', COUNT(*) FROM notification
UNION ALL SELECT 'activity_feedback', COUNT(*) FROM activity_feedback
UNION ALL SELECT 'operation_log', COUNT(*) FROM operation_log;

-- B2 字段核对（以 user 为例，其余表替换表名）
SHOW FULL COLUMNS FROM `user`;

-- B3 密码形态
SELECT id, userAccount, LEFT(userPassword, 7) pwd_prefix, LENGTH(userPassword) len FROM `user`;

-- B4 逻辑删除实测后核查
SELECT id, categoryCode, deleteTime FROM activity_category WHERE deleteTime IS NOT NULL;

-- B5 主键自增形态
SELECT id, categoryName FROM activity_category ORDER BY id;

-- B6 唯一键与索引核对
SHOW INDEX FROM activity_sign_up;
```

---

## 附录 C：文件改动明细（施工对照）

### C.1 修改

| 文件 | 改动要点 |
| --- | --- |
| `src/main/resources/application.yml` | 逻辑删除字段与值；确认数据源、ES/Redis 注释状态 |
| `src/main/resources/application-test.yml` | `my_db` → `casp_db`（或标 `todo`） |
| `src/main/resources/application-prod.yml` | 同上；`log-impl` 保持关闭 |
| `pom.xml` | 新增 `spring-security-crypto` |
| `common/ErrorCode.java` | 追加 40310–40321、50002 |
| `config/MyBatisPlusConfig.java` | 乐观锁插件；分页插件置于链尾 |
| `config/JsonConfig.java` | `Date` 序列化/反序列化；保留 `Long`→String |
| `model/entity/User.java` | 重写为 14 字段、`AUTO`、`deleteTime` 逻辑删除 |
| `resources/mapper/UserMapper.xml` | 重建 `resultMap` 与 `Base_Column_List` |
| `model/dto/user/UserQueryRequest.java` | 去微信字段、补学籍字段 |
| `model/dto/user/UserAddRequest.java` | 补学籍字段 |
| `model/dto/user/UserUpdateRequest.java` | 补学籍字段 |
| `model/dto/user/UserUpdateMyRequest.java` | 补学籍字段，禁止角色/账号/密码 |
| `model/vo/UserVO.java` | 补学籍字段，无密码 |
| `model/vo/LoginUserVO.java` | 补学籍与角色字段 |
| `service/UserService.java` | 删除 `userLoginByMpOpen` |
| `service/impl/UserServiceImpl.java` | BCrypt、删 `SALT`、MD5 升级、`getQueryWrapper` 同步、删微信方法 |
| `controller/UserController.java` | BCrypt 默认密码、删 `SALT` 导入、删 `/login/wx_open` |
| `model/enums/FileUploadBizEnum.java` | 增 `activity_cover`、`activity_feedback` |

### C.2 新增

| 文件 | 要点 |
| --- | --- |
| `config/PasswordEncoderConfig.java` | `BCryptPasswordEncoder` Bean |
| `constant/ActivityConstant.java` | 分页上限等常量 |
| `model/enums/ActivityStatusEnum.java` 等 6 个 | `text`/`value`/`getEnumByValue` |
| `model/entity/{Activity,ActivityCategory,ActivitySignUp,ActivityCheckIn,StudentCreditRecord,Notification,ActivityFeedback,OperationLog}.java` | 与 DDL 严格对应 |
| `mapper/{Activity,ActivityCategory,ActivitySignUp,ActivityCheckIn,StudentCreditRecord,Notification,ActivityFeedback,OperationLog}Mapper.java` | `extends BaseMapper<T>` |
| `resources/mapper/ActivityMapper.xml` | `increaseParticipants` / `decreaseParticipants` |

### C.3 删除

见 7.6 节 WS-05 明细表（34 个 Java/XML + `sql/post_es_mapping.json`）。

---

## 附录 D：阶段执行记录模板

```text
【阶段】T2 问题排查与整改
【工作包】WS-04 微信登录残留清理
【整改人】BE-张三    【复验人】QA-李四
【关联问题】M0-ISS-007（P0）
【改动文件】UserService.java / UserServiceImpl.java / UserController.java
【验证命令】mvn -q clean compile → exit 0
【残留检索】grep -rn "userLoginByMpOpen|wx_open|unionId" src/main/java → 0 命中
【证据】附件 S1（编译输出）、S2（检索结果）
【状态】FIXED → 待 QA 复核
【备注】微信登录如需恢复，需另建第三方绑定表，走变更评审（已记入 plan.md 风险章）
```

> 记录缺失或不含"验证命令 + 证据"的整改，一律退回重做，不得计入 G2。
