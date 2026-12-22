# R0 基线收尾与门禁闭环 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R0（对应 `plan.md` §4 R0、`plan-backend.md` M0 残余） |
| 主题 | `R0-baseline-closeout` |
| 时间戳 | 2026-12-16 11-31-23 |
| 前置 | P0 代码侧已完成（`doc/2026_12_16/build.md`），门禁 G1 尚有 4 项未闭环 |
| 出口门禁 | **G1 全绿**：编译 0 错、`mvn test` 全绿、启动 0 未知列/表且无 WARN 噪音、接口文档与代码一致、台账齐备 |
| 本轮不碰 | 业务模块代码、Redis 启用、表结构、`application-test.yml` / `application-prod.yml` |

---

## 1. 目标

把 `build.md` 里"代码侧已就绪、门禁未放行"的差额补齐，让 G1 从"10/14 通过"变成"14/14 通过"，为 R1 认证改造提供干净起点。

具体三件事：

1. **门禁转绿**：`mvn test` 由 4 用例 1 失败转为 4/4 通过（V-12）。
2. **噪音与泄密清理**：消除启动重复 Bean WARN、消除业务异常 ERROR 全栈、消除登录口令明文落日志。
3. **证据补齐**：knife4j 逐组核对（V-11）、IS 台账与 P0 十八项状态流转（V-14）、全量备份与授权（P0-02/04）。

---

## 2. 现状核对结论（已实测，非推断）

| 事实 | 证据来源 |
| --- | --- |
| `@MapperScan` 同时存在于 `MainApplication:18` 与 `MyBatisPlusConfig:17` | 代码读取 |
| `LogInterceptor:44` 直接 `StringUtils.join(args)` 输出全部参数，登录接口会打印明文口令 | 代码读取 |
| `GlobalExceptionHandler:22` 对 `BusinessException` 使用 `log.error(msg, e)`（带全栈） | 代码读取 |
| `CosManagerTest:22` 调用 `cosManager.putObject("test","test.json")`，无断言、无测试资源、依赖真实 COS | 代码读取 |
| 测试共 4 个类：`MainApplicationTests`、`UserServiceTest`、`EasyExcelTest`、`CosManagerTest`，均 `@SpringBootTest`（依赖真实 MySQL） | 目录扫描 |
| 无 `Knife4jConfig`，分组为默认分组；Controller 仅 `User` / `File` / `WxMp` 三个 | 目录扫描 |
| 仓库无 `IS` 台账文件；P0 十八项状态散落在 `build.md` 正文 | 目录扫描 |
| Git：`main` 有 `24a758b`、`3173ee8`，当前分支 `feature/p0-baseline`，工作区有 `doc` 变更未提交 | `git status` |

> 结论：R0 的 7 项任务全部有明确落点，无需再做探查。

---

## 3. 方案与取舍

### R0-1 修复 `CosManagerTest`（V-12）

| 方案 | 做法 | 取舍 |
| --- | --- | --- |
| A | 补 `src/test/resources/test.json` 让测试跑通 | 仍需真实 COS 与有效密钥，当前 `accessKey: xxx` 必失败，治标不治本 |
| B | 改为 Mockito 单测，mock `COSClient` 断言入参 | 覆盖有意义，但需引入 mockito-inline 或改造 `CosManager` 构造，改动面大于收益 |
| **C（采纳）** | `@Disabled("COS 为占位配置，无有效密钥；待 R9 接入真机环境后补集成测试")` | 一行改动、意图可追溯、不再拖红门禁；不删除测试类，保留未来接回的位置 |

**已确认（2026-12-16）：采纳 C。** 同时确认 `EasyExcelTest` 依赖的 `classpath:test_excel.xlsx` 是否存在（若缺失则同样 `@Disabled` 并登记，属同类预存缺陷）。

### R0-2 `LogInterceptor` 参数脱敏（TD-01）

在 `LogInterceptor` 内新增私有方法 `maskSensitive(String)`，对以下 key 的值做掩码（同时覆盖 `key=value` 与 `"key":"value"` 两种形态）：

```
userPassword | checkPassword | password | oldPassword | newPassword | sessionKey | session_key | accessKey | secretKey
```

- 掩码规则：`长度 ≤ 2` 输出 `***`，否则保留首尾各 1 字符；**不输出原文任何片段**。
- 只在打印前处理，不改变业务参数（`point.getArgs()` 只读）。
- **不做**：不抽公共工具类。R7 的 `OperationLogAspect` 需要同样能力时再提取，避免为一次性用途提前抽象。

### R0-3 去重 `@MapperScan`（TD-02）

删除 `MyBatisPlusConfig` 上的 `@MapperScan` 与其 import，保留 `MainApplication` 的一处。

理由：`MainApplication` 上的扫描是模板原始声明且与启动类同源，配置类职责应收敛为"仅注册拦截器链"。改完需确认 9 个 Mapper 仍被注册（启动日志 + 一次 `selectOne` 冒烟）。

### R0-4 `GlobalExceptionHandler` 日志分级（TD-03）

| 异常 | 改前 | 改后 |
| --- | --- | --- |
| `BusinessException` | `log.error(msg, e)` 全栈 | `log.warn("业务异常 code={}, message={}", code, msg)`，**不打栈** |
| `RuntimeException` | `log.error(msg, e)` | 保持不变（真故障需栈） |

边界：`BusinessException` 属预期内业务拒绝（如 40101 未登录），打 ERROR 会让监控把正常拒绝误判为故障。

### R0-5 knife4j 逐组核对（V-11）

手段：启动应用后拉取 `GET http://127.0.0.1:8101/api/v2/api-docs`，将 `paths` 与三个 Controller 的 `@RequestMapping/@PostMapping` 逐条对齐，产出对照表写入 build 文档。

预期清单（代码事实）：

```
/api/user/register, /api/user/login, /api/user/logout, /api/user/get/login,
/api/user/add, /api/user/update, /api/user/delete, /api/user/get, /api/user/get/vo,
/api/user/list/page, /api/user/list/page/vo, /api/user/update/my,
/api/file/upload, /api/wx/mp/check  （前缀以实际 @RequestMapping 为准）
```

**不做**：不新增 `Knife4jConfig` 分组。当前仅 3 个 Controller，默认分组已够用；分组改造留到 R2 业务 Controller 达到 6 个以上时再评估。

### R0-6 台账补齐（V-14）

不新增独立台账文件（避免文件泛滥），在 build 文档内新增两个附录：

- **附录 A：IS 台账**（IS-01…IS-14，字段：编号/级别/问题/影响/处置阶段/当前状态/证据）
- **附录 B：P0 十八项状态流转**（P0-01…P0-18，字段：任务/结论/证据位置/遗留）

状态取值固定四种：`已完成` / `降级完成` / `未执行` / `待补`。

### R0-7 流程补票（P0-02 / P0-04）

| 项 | 做法 | 说明 |
| --- | --- | --- |
| 全量备份（P0-02） | 执行 `mysqldump casp_db` 到**仓库外**目录，记录命令与文件大小/校验和 | 备份文件不入 Git |
| 建库授权（P0-04） | 在 build 文档记录结论：本期**不再执行** `create_table.sql`，仅维护脚本与库一致性 | 书面化即闭环，无需真跑 DROP |

---

## 4. 改动面预估

| 类型 | 文件 | 动作 |
| --- | --- | --- |
| 修改 | `src/test/java/.../manager/CosManagerTest.java` | 加 `@Disabled` |
| 修改（视 `test_excel.xlsx` 情况） | `src/test/java/.../utils/EasyExcelTest.java` | 加 `@Disabled` |
| 修改 | `src/main/java/.../aop/LogInterceptor.java` | 新增脱敏私有方法并在打印处调用 |
| 修改 | `src/main/java/.../exception/GlobalExceptionHandler.java` | 业务异常降级为 WARN |
| 修改 | `src/main/java/.../config/MyBatisPlusConfig.java` | 删除 `@MapperScan` 与 import |
| 新增 | `doc/2026-12-16/R0-baseline-closeout-11-31-23-task.md` | 任务书 |
| 新增 | `doc/2026-12-16/R0-baseline-closeout-11-31-23-build.md` | 执行记录（含 IS 台账与 P0 状态附录） |

净改动 4 个 Java 文件，均为小改；**无新增生产类**，符合"不为一次性用途造抽象"。

---

## 5. 风险与回滚

| 风险 | 概率 | 影响 | 应对 |
| --- | --- | --- | --- |
| `mvn test` 依赖真实 MySQL，若库不可连则整体失败 | 中 | 门禁无法转绿 | 执行前先 `SELECT 1` 探活；库名必须是 `casp_db` 而非 `my_db` |
| 删除配置类 `@MapperScan` 后 Mapper 未注册 | 低 | 启动失败 | 改完立即启动 + 调用一次用户查询接口 |
| 掩码正则误伤正常日志字段 | 低 | 排障信息缺失 | 只掩码值不删字段；改后人工核对一条登录日志 |
| `@Disabled` 被理解为"降低质量" | 低 | 评审争议 | 在 build 文档写明原因与回收条件（R9 接入真机后启用） |

回滚：4 个 Java 文件均为独立小改，按文件 `git checkout --` 即可；本轮不涉及数据变更，无数据回滚需求。

---

## 6. 验收口径（G1 全绿判定）

| 编号 | 判定项 | 通过标准 |
| --- | --- | --- |
| A1 | 编译 | `.\mvnw.cmd -q clean compile` exit 0 |
| A2 | 测试 | `.\mvnw.cmd test` 全绿（跳过项需显式 `@Disabled` 且有原因） |
| A3 | 打包 | `.\mvnw.cmd -q -DskipTests package` exit 0 |
| A4 | 启动 | 8101 端口起得来；日志 0 命中 `Unknown column`、`Table ... doesn't exist`、`Bean already defined`、`APPLICATION FAILED TO START` |
| A5 | 接口文档 | `/api/doc.html` 200 且 `/api/v2/api-docs` 的 paths 与代码逐条一致 |
| A6 | 脱敏 | 登录一次后检索启动日志，`123456` / 明文口令 0 命中 |
| A7 | 异常分级 | 触发一次 40101 业务异常，日志为 WARN 且无堆栈 |
| A8 | 台账 | build 文档附录 A/B 齐备，18 项无"未知"状态 |
| A9 | 备份 | `mysqldump` 产物存在且记录校验和 |

任一不通过，G1 不放行，R1 不启动。

---

## 7. 下一步

方案确认后产出同前缀 `-task.md`，把上述 7 项拆成带依赖与校验命令的可勾选任务；执行完成后产出 `-build.md` 并附实测证据。
