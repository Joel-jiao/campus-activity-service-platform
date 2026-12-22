# R0 基线收尾与门禁闭环 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R0 |
| 主题 | `R0-baseline-closeout` |
| 时间戳 | 2026-12-16 11-31-23 |
| 依据 | `R0-baseline-closeout-11-31-23-plan.md`（已确认，CosManagerTest 采纳方案 C） |
| 出口门禁 | G1 全绿（A1–A9，见 plan §6） |
| 执行原则 | 一个任务一个提交；每步即时校验，不攒到最后 |

---

## 1. 执行顺序与依赖

```
T1 代码改造（T1.1 → T1.2 → T1.3 → T1.4，四文件互不影响，顺序不重要）
        ↓
T2 编译 → T3 测试 → T4 打包        （任一失败即停，不进入 T5）
        ↓
T5 启动 → T6 接口文档核对 → T7 脱敏与异常实测
        ↓
T8 备份 → T9 产出 build 文档与台账
```

---

## 2. 任务清单

### T1 代码改造（4 个文件）

- [ ] **T1.1 `CosManagerTest` 显式禁用**（R0-1 / V-12）
  - 文件：`src/test/java/com/yupi/springbootinit/manager/CosManagerTest.java`
  - 动作：类上加 `@Disabled("COS 为占位配置（accessKey 为 xxx），无有效密钥；待 R9 接入真机环境后恢复为集成测试")`
  - 验收：`mvn test` 报告中该项为 `Skipped` 而非 `Failure`

- [ ] **T1.2 `LogInterceptor` 参数脱敏**（R0-2 / TD-01）
  - 文件：`src/main/java/com/yupi/springbootinit/aop/LogInterceptor.java`
  - 动作：新增私有方法 `maskSensitive(String raw)`，在拼接 `reqParam` 后调用；覆盖两种形态：
    - `userPassword=xxx` / `userPassword=xxx,`（对象 `toString` 形态）
    - `"userPassword":"xxx"`（JSON 形态）
  - 敏感键：`userPassword` `checkPassword` `password` `oldPassword` `newPassword` `sessionKey` `session_key` `accessKey` `secretKey`
  - 掩码规则：值长度 ≤ 2 输出 `***`，否则 `首字符 + *** + 末字符`；保留键名与结构
  - 约束：不抽公共工具类（R7 需要时再提取）；不改 `point.getArgs()`

- [ ] **T1.3 去重 `@MapperScan`**（R0-3 / TD-02）
  - 文件：`src/main/java/com/yupi/springbootinit/config/MyBatisPlusConfig.java`
  - 动作：删除类上 `@MapperScan("com.yupi.springbootinit.mapper")` 及 `org.mybatis.spring.annotation.MapperScan` import；保留 `MainApplication` 一处
  - 验收：启动日志不再出现 `Skipping MapperFactoryBean ... Bean already defined`

- [ ] **T1.4 `GlobalExceptionHandler` 日志分级**（R0-4 / TD-03）
  - 文件：`src/main/java/com/yupi/springbootinit/exception/GlobalExceptionHandler.java`
  - 动作：`BusinessException` 分支改为 `log.warn("业务异常 code={}, message={}", e.getCode(), e.getMessage())`（不打栈）；`RuntimeException` 分支保持 `log.error` 打栈
  - 验收：触发 40101 时日志为 WARN 且无 `at com.yupi...` 堆栈行

### T2 编译

```powershell
.\mvnw.cmd -q clean compile
```

- [ ] exit 0，无新增 warning

### T3 测试（V-12 转绿）

```powershell
.\mvnw.cmd test
```

- [ ] 结果 `Failures: 0, Errors: 0`；`CosManagerTest` 计入 Skipped
- [ ] 前置：MySQL 可连（`SELECT 1` 探活），库名为 `casp_db`
- 备注：`EasyExcelTest` 依赖 `classpath:test_excel.xlsx`，该文件位于 `src/main/resources/test_excel.xlsx`（已确认存在），无需禁用

### T4 打包

```powershell
.\mvnw.cmd -q -DskipTests package
```

- [ ] 产物 `target/springboot-init-0.0.1-SNAPSHOT.jar` 生成

### T5 启动

```powershell
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar
```

- [ ] `Tomcat started on port(s): 8101`、`Started MainApplication`
- [ ] 日志 0 命中：`Unknown column`、`Table 'casp_db.`、`Bean already defined`、`APPLICATION FAILED TO START`

### T6 接口文档逐组核对（V-11）

- [ ] `GET http://127.0.0.1:8101/api/doc.html` 返回 200
- [ ] `GET http://127.0.0.1:8101/api/v2/api-docs` 取 `paths`，与代码逐条对齐（预期 16 条）

| 分组 | 预期路径 |
| --- | --- |
| user | `/user/register` `/user/login` `/user/logout` `/user/get/login` `/user/add` `/user/delete` `/user/update` `/user/get` `/user/get/vo` `/user/list/page` `/user/list/page/vo` `/user/update/my` |
| file | `/file/upload` |
| 微信回调 | `/` `/setMenu`（`WxMpController`，`@RequestMapping("/")`） |

> 差异项需在 build 文档逐条说明原因，不得简单记为"符合预期"。

### T7 脱敏与异常分级实测

- [ ] 调一次 `POST /api/user/login {"userAccount":"admin","userPassword":"123456"}`，日志中该参数值为掩码，检索 `123456` 在 `request start` 行 0 命中
- [ ] 未登录调 `GET /api/user/get/login`（或越权接口）触发 40101，日志为 WARN 且无堆栈
- [ ] 业务功能回归：`admin/123456` 仍能登录成功（脱敏不得影响入参）

### T8 全量备份（P0-02 补票）

```powershell
& "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqldump.exe" -h127.0.0.1 -uroot -ppassword --databases casp_db --result-file="<仓库外目录>\casp_db_20261216.sql"
```

- [ ] 备份文件生成于**仓库外**，记录文件大小与 SHA256
- [ ] 备份文件不加入 Git

### T9 产出 build 文档与台账

- [ ] `R0-baseline-closeout-11-31-23-build.md`，含：改动清单、关键代码要点、A1–A9 实测证据、偏差与未验证项
- [ ] 附录 A：IS 台账（IS-01…IS-14）
- [ ] 附录 B：P0 十八项状态流转（P0-01…P0-18）
- [ ] 附录 C：接口文档核对表

---

## 3. 回滚点

| 回滚粒度 | 手段 | 触发条件 |
| --- | --- | --- |
| 单文件 | `git checkout -- <file>` | 某文件改动导致编译/启动失败 |
| 整轮 | `git checkout -- src/` | 编译链式失败且 10 分钟内定位不到 |
| 数据 | 无需回滚（本轮无 DDL/DML 业务写入） | — |

---

## 4. 本轮禁止事项

1. 不启用 Redis（`MainApplication` 的 `exclude` 保持不动，归 R1）
2. 不改表结构、不执行 `sql/create_table.sql`
3. 不新增业务 Controller / Service / DTO
4. 不改 `application-test.yml` / `application-prod.yml`
5. 不新增依赖
6. 不删除 `CosManagerTest` / `EasyExcelTest` 类（只允许 `@Disabled`）
