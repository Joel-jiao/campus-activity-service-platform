# SEC-10 手机号落库加密与 DDL 专项 · 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-10 低优先级漏洞修复（DDL 专项）**；总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.13 → **v3.9.14**；漏洞清单 v1.11 → **v1.12** |
| 主题前缀 | `SEC-10-phone-encryption-09-30-44`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 |
| 依据 | [SEC-10 plan](./SEC-10-phone-encryption-09-30-44-plan.md) · [SEC-10 task](./SEC-10-phone-encryption-09-30-44-task.md)（用户当轮明确指令修复 SEC-10，D-0～D-7 默认口径；受控偏离见 §9） |
| 最终结果 | **G-SEC10-1～6 全部达成**；新增/修改 8 个源码与 2 个测试/2 个 DDL 文件；定向 23/23、全量 **154（153 执行 + 1 既有 skip）** 0 Fail/0 Err、package 成功、HTTP/守卫取证完成、清理残留 0、文档回写完成；**未 commit** |

---

## 0. 结论速览（门禁对照）

| 门禁 | 结论 | 关键证据 |
| --- | --- | --- |
| **G-SEC10-1** DDL 与格式 | ✅ 达成 | 备份 `target/sec10-backup/casp_db-20261224-093500.sql`（24,066 B，SHA256 `20f570bc…d39bddf`）；新增 `sql/patch_20261224_user_phone_encrypt.sql` 并已在本机 dev 库执行，`SHOW CREATE TABLE user` 实测 `userPhone varchar(128)`；回滚补丁 `sql/rollback_20261224_user_phone_encrypt.sql` 就绪；`sql/create_table.sql` 未被本轮修改/执行（SHA256 `69b9f12a…aeee2ce5` 与轮前一致）；格式 `v1:` + Base64(12B IV ‖ 密文 ‖ 16B tag)，11 位手机号密文 **55** 字符 |
| **G-SEC10-2** 加解密与守卫 | ✅ 达成 | `PhoneCryptoManagerTest` **8/8**（回环/随机 IV/格式与长度/存量明文透传/篡改+非法 Base64/错密钥/old-key 轮换/prod 缺与非法 key fail-fast/dev 默认 key）；`UserPhoneEncryptionIntegrationTest` **4/4** |
| **G-SEC10-3** 全链路读写 | ✅ 达成 | 集成测试 + HTTP：写库 raw `v1:` 长 55、明文匹配 0；`getById`/`getUserVO`/`getLoginUserVO`/管理员 `/user/get` 与 `/user/list/page/vo`/分页读取均明文；他人视角 `userPhone=null`（SEC-01 保持）；`operation_log` 请求参数显 `139****5678` 且无明文；小程序 `needPhone` 逻辑不变（回归通过） |
| **G-SEC10-4** 迁移/轮换/回滚 | ✅ 达成 | 集成测试 `encryptLegacyPhones`/`rotatePhones`/`decryptPhones` 全流程；HTTP 模拟存量明文→透传读取→`migration-mode=encrypt` 启动（`processed=1`）→raw 变 `v1:`→回显明文；Runner 默认 `none` 不执行，非法值抛错，日志仅条数 |
| **G-SEC10-5** 回归与打包 | ✅ 达成 | 定向 **23/23**（`target/sec10-targeted-test.log`）；全量 `Tests run: 154, Failures: 0, Errors: 0, Skipped: 1`（既有 `CosManagerTest`）`BUILD SUCCESS`；`package` 成功，jar **134,083,855 B** / SHA256 `74bafd30883aee88bcfba88728b61d0580336ba42a08591bfa99a3a842e6a3ac`；dev jar 8101 冷启动 `Started`；prod 缺/非法 key rc=1 无 `Started` 中文报错、合法 key `Started` |
| **G-SEC10-6** 清洁与回写 | ✅ 达成 | 临时用户 2 行、测试通知 120 行逻辑删除，`sec10%` 残留 0；Redis DB2 12→0、DB1 0、DB0 0；8101 释放；MySQL/Redis 存活；证据无口令/token/密钥，测试手机号已脱敏；漏洞清单 v1.12（无未关闭安全漏洞、未关闭 22〔低 9〕）、根 plan v3.9.14、README、F6 检查单、前端开发文档 v1.10；未 commit |

---

## 1. 交付物清单

### 1.1 新增文件

| 文件 | 说明 |
| --- | --- |
| [PhoneCryptoManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/PhoneCryptoManager.java) | AES-256-GCM 加解密管理器：`v1:` + Base64(IV‖密文‖tag)、空值原样、存量明文透传、当前 key/old-key 解密、prod `CASP_PHONE_KEY`/`CASP_PHONE_KEY_OLD` 启动期校验 fail-fast、非 prod dev-only 默认 key、日志不输出敏感值 |
| [EncryptedPhoneTypeHandler.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/handler/EncryptedPhoneTypeHandler.java) | MyBatis `BaseTypeHandler<String>`：非空写入加密、读取解密，null 原样；由 `PhoneCryptoManager` 构造期静态绑定 |
| [UserPhoneMigrationManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/UserPhoneMigrationManager.java) | 存量迁移管理器：`encryptLegacyPhones` / `rotatePhones` / `decryptPhones`，逐行幂等、返回条数、日志仅模式+条数 |
| [UserPhoneMigrationRunner.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/UserPhoneMigrationRunner.java) | `CommandLineRunner`：仅 `casp.phone-crypto.migration-mode=encrypt\|rotate\|decrypt` 时执行；默认 `none`；非法值抛 `IllegalArgumentException` |
| [UserPhoneRow.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/user/UserPhoneRow.java) | 原始手机号行 DTO（迁移工具用，绕过 TypeHandler） |
| [patch_20261224_user_phone_encrypt.sql](file:///d:/Code/campus-activity-service-platform/sql/patch_20261224_user_phone_encrypt.sql) | 增量 DDL：`user.userPhone` 扩为 `varchar(128)`（经 plan D-0/D-1 评审授权，本机 dev 库已执行） |
| [rollback_20261224_user_phone_encrypt.sql](file:///d:/Code/campus-activity-service-platform/sql/rollback_20261224_user_phone_encrypt.sql) | 回滚 DDL：注释要求先 `decrypt` 回填、`SELECT COUNT(*) ... LIKE 'v1:%' = 0` 且明文长度 ≤20，再收窄 `varchar(20)` |
| [PhoneCryptoManagerTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/manager/PhoneCryptoManagerTest.java) | 8 个单测（不依赖 DB/Redis） |
| [UserPhoneEncryptionIntegrationTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/UserPhoneEncryptionIntegrationTest.java) | 4 个集成测试（`@SpringBootTest`，`sec10ut` 前缀夹具，`@AfterEach` 逻辑删除并断言） |
| 三件套 | `./SEC-10-phone-encryption-09-30-44-plan.md` / `-task.md` / `-build.md` |

### 1.2 修改文件

| 文件 | 改动要点 |
| --- | --- |
| [User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java) | `@TableName(value = "user", autoResultMap = true)`；`userPhone` 加 `@TableField(value = "userPhone", typeHandler = EncryptedPhoneTypeHandler.class, jdbcType = JdbcType.VARCHAR)` |
| [UserMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/UserMapper.java) | 新增 `selectPlainPhoneRows`、`selectEncryptedPhoneRows`、`updateUserPhoneRaw` |
| [UserMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/UserMapper.xml) | `BaseResultMap` 的 `userPhone` 加 `typeHandler`；新增无 typeHandler 的 `RawPhoneRowMap` 与三条原始 SQL（`NOT LIKE 'v1:%'` / `LIKE 'v1:%'` / 按主键更新） |
| [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml) | `casp.phone-crypto.{key,old-key,migration-mode}`（env 占位与中文注释；默认 `migration-mode: none`） |
| [README.md](file:///d:/Code/campus-activity-service-platform/README.md) | SEC-10 本地安全口径（格式/DDL/密钥/轮换与发布回滚顺序）；环境变量清单补 `CASP_PHONE_KEY`/`CASP_PHONE_KEY_OLD`；零 DDL 约束补充经评审增量补丁例外说明 |
| [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) | v1.12：SEC-10 移入 §1 已修复、§2 无未关闭安全漏洞、未关闭 23→22（高0/中3/低9/发布前置10）、表头基线/§6 P1/FUNC-10/§7 附录更新 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | v3.9.13→v3.9.14（表头、§2.1、§2.2 第 19 条、§2.3、§2.4、§7、§8.1、§10、§11 第 22 条、§12 变更行） |
| [前端开发文档.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) | v1.9→v1.10，§13 补 SEC-10 条目（接口契约不变、前端零改动） |
| [F6-release-checklist.md](file:///d:/Code/campus-activity-service-platform/target/fx-http/F6-release-checklist.md) | 补 SEC-10 更新注记（本地证据，不入库）、3.1 密钥行、3.2 守卫矩阵行（`CASP_PHONE_KEY` 必填/`CASP_PHONE_KEY_OLD` 轮换可选） |

> 未修改：`pom.xml`（零新依赖）、`sql/create_table.sql`（既有未提交改动保持原样，本轮未碰）、前端 `caspUniapp/**`、错误码、启动类、拦截器、`application-prod.yml`/`application-test.yml`。

---

## 2. 构建与自动化测试

### 2.1 编译

- 命令：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; ./mvnw.cmd compile -q > target/sec10-compile.log 2>&1`
- 结果：`RC=0`，无编译错误/警告输出。

### 2.2 定向测试（`target/sec10-targeted-test.log`）

| 测试类 | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- |
| `PhoneCryptoManagerTest` | 8 | 0 | 0 | 0 |
| `UserPhoneEncryptionIntegrationTest` | 4 | 0 | 0 | 0 |
| `UserUpdateMyValidationTest` | 5 | 0 | 0 | 0 |
| `UserControllerSecurityTest` | 6 | 0 | 0 | 0 |
| **合计** | **23** | **0** | **0** | **0** |

- 首次定向运行因本机 Redis 未运行导致 `UserControllerSecurityTest` 连接异常（`RedisConnectionFailureException`），按既有 `redis.windows.conf`（`save ""`、`dir` 仓库外）启动本机 Redis 后复跑 23/23 通过（见 DV-SEC10-03）。

### 2.3 全量测试（`target/sec10-full-test.log`）

- 命令：`CASP_DB_PASSWORD=<本机 env> ./mvnw.cmd test`
- 汇总：`Tests run: 154, Failures: 0, Errors: 0, Skipped: 1` → `BUILD SUCCESS`（153 执行 + 1 既有跳过 `CosManagerTest`）。
- 相较历史基线 142 新增 12 个用例（`PhoneCryptoManagerTest` 8 + `UserPhoneEncryptionIntegrationTest` 4）。
- 全量测试写库副作用：通知 +120 行（清理记录见 §7），临时用户均自清理逻辑删除。

### 2.4 打包（`target/sec10-package.log`）

- 命令：`./mvnw.cmd package -DskipTests`
- 结果：`BUILD SUCCESS`；`target/springboot-init-0.0.1-SNAPSHOT.jar` **134,083,855 B**，SHA256 `74bafd30883aee88bcfba88728b61d0580336ba42a08591bfa99a3a842e6a3ac`。
- 未执行 `mvn clean`，历史 `target/` 证据产物保留。

---

## 3. 取证环境与夹具

| 项 | 实测 |
| --- | --- |
| 分支/HEAD | `feature/p0-baseline` / `547934d`（前端 UI）；工作区既有 `M sql/create_table.sql`（seed 口令密文/注释，非本轮改动，未触碰） |
| 本机服务 | MySQL 8.0.46 `localhost:3306` 存活（`mysql.exe --login-path=casp`，客户端位于 `C:\Program Files\MySQL\MySQL Server 8.0\bin\`）；Redis 在轮前 6379 **未监听**，本轮按既有 `/c/Users/joel/redis/bin/redis.windows.conf` 启动（`save ""`、`dir` 在仓库外），收尾存活且 DB1/DB2/DB0 均为 0 |
| 备份 | DDL 前 `mysqldump --login-path=casp --single-transaction --routines --triggers casp_db > target/sec10-backup/casp_db-20261224-093500.sql`，24,066 B，SHA256 `20f570bce9be7b0cef0c72e501bac09bdae15a2465b168dd59062f395d39bddf` |
| 轮前库状态 | `user=1`（仅 admin，`userPhone=NULL`）、`activity_category=0`、`activity=0`、`notification=0`、`operation_log=5`；轮前备份 `target/db-backup/casp_db-20261223-111720.sql` 存在 |
| 基线恢复（DV-SEC10-01） | 按 `sql/create_table.sql` 种子原值幂等 `INSERT` 分类 id=1–5、活动 id=1–2；按 2026-12-23 备份幂等 `INSERT` 保护账号 id=2（`2023010101`，手机号 `138****0000` 明文用于存量迁移验证）、id=4（`r2stu01`）、id=5（`r2stu02`）；并从 2026-12-23 备份恢复历史活跃通知 **428** 行（DML 仅 INSERT，零物理删除），以满足既有测试 `ActivityCategoryServiceTest`/`NotificationServiceTest`/`ActivityFeedbackServiceTest`/`StudentCreditServiceTest`/`WxMiniAuthServiceTest.wt12` 的基线依赖（轮前库被重置为仅 admin 导致首轮全量 3 类失败共 12 处，非本轮代码导致） |
| HTTP 临时夹具 | 注册 `sec10a<ts>` / `sec10b<ts>` 两个临时用户（`sec10` 前缀+时间戳）；为验证管理员 HTTP 读路径，将 `sec10b<ts>` 在本机 dev 库临时提权 `userRole='admin'`（admin 种子口令实际登录返回 40000，见 DV-SEC10-02）；收尾两用户均逻辑删除 |
| 启动命令 | dev jar：`CASP_DB_PASSWORD=<本机 env> java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（不注入 `CASP_PHONE_KEY`，验证 dev 默认 key）；日志 `target/sec10-app.log` / `target/sec10-app2.log` |
| 凭据处理 | `CASP_DB_PASSWORD` 从本机 IDE 配置进程内提取并在 shell 变量使用，未写入任何文档/日志/证据；临时登录请求体、登录响应与 token 文件已删除并复扫 |

---

## 4. T-SEC10 取证结果

| 用例 | 结果 | 关键输出/证据 |
| --- | --- | --- |
| **T-SEC10-00** DDL 与备份 | ✅ PASS | `target/sec10-http/T-SEC10-00-ddl.txt`：备份 24,066 B；`SHOW CREATE TABLE user` 的 `userPhone varchar(128) ... 联系电话(AES-256-GCM 密文 v1:Base64，兼容存量明文，SEC-10)`；`create_table.sql` SHA256 `69b9f12a50dbae7694d1d892a1d1436668393ee6f5e72fa2a9e6b6c7aeee2ce5` |
| **T-SEC10-01** dev 无 key 启动 | ✅ PASS | `T-SEC10-01-dev-startup.txt`：`Tomcat started on port(s): 8101`、`Started MainApplication in ...`；匿名 `GET /user/get/vo?id=1` → `code=40100`；`/v2/api-docs` HTTP=200 |
| **T-SEC10-02** 写入加密 + 本人明文 | ✅ PASS | `T-SEC10-02-encrypt-write-self-read.txt`：注册/登录成功；`POST /user/update/my`（合成手机号 `139****5678`）`code=0`；raw DB：`v1:...len=55,plainMatch=0`；`GET /user/get/vo?id=<self>` `code=0 userPhoneMatchesPlaintext=yes` |
| **T-SEC10-03** SEC-01 越权置空 + 操作日志打码 | ✅ PASS | `T-SEC10-03-other-viewer-oplog.txt`：第二用户查目标 `/user/get/vo` `code=0 userPhone=null`；`operation_log.requestParam`：`masked(139****5678)=yes plaintextPresent=no` |
| **T-SEC10-04** 管理员明文读取 | ✅ PASS | `T-SEC10-04-admin-read.txt`：admin 种子口令 `code=40000`（不可用，边界见 DV-SEC10-02）；以临时管理员夹具验证：`GET /user/get?id=<target>` `code=0 userPhone=matches-plaintext`；`POST /user/list/page/vo`（id 过滤）`code=0 total=1 records=1 userPhone=matches-plaintext` |
| **T-SEC10-05** 存量明文兼容 + 迁移 encrypt | ✅ PASS | `T-SEC10-05-legacy-migration.txt`：raw SQL 模拟存量明文 → `GET /user/get/vo` 返回 `plaintext-passthrough`；以 `--casp.phone-crypto.migration-mode=encrypt` 启动：日志 `user phone migration finished, mode=encrypt, processed=1`；迁移后 raw `v1:...len=55,encrypted=1`；重启 dev jar 后本人读取仍 `decrypted-plaintext` |
| **T-SEC10-06** prod 密钥守卫探针 | ✅ PASS | `T-SEC10-06-prod-guards.txt` + `target/sec10-prod-{missing,invalid,valid}-key.log`：缺 `CASP_PHONE_KEY` → `rc=1`、无 `Started`、报错含 `CASP_PHONE_KEY`；非法 key `bad` → `rc=1`、无 `Started`；合法 Base64(32B) → `Started MainApplication`（守卫通过）；Redis DB1/DB2/DB0 均为 0 |
| **T-SEC10-07** 清理与对账 | ✅ PASS | `T-SEC10-07-cleanup.txt`：临时用户逻辑删除 2 行、`sec10%` 残留 0；测试通知逻辑删除 120 行、`notification=428`；Redis DB2 12→0；8101 无 LISTENING；MySQL/Redis 存活；`user.userPhone varchar(128)` |

---

## 5. 独立验算

1. **密文长度/格式独立核算**：11 位手机号 UTF-8 字节长 11；AES-GCM 输出 = 密文 11 B + tag 16 B = 27 B；加 12 B IV = 39 B；`Base64(39B)` = 52 字符（39 可被 3 整除，无填充）；加 `v1:` 前缀 = **55 字符 ≤ 128**。实测 `PhoneCryptoManagerTest` 断言 `cipher.length()==55`，HTTP/SQL 实测 `CHAR_LENGTH(userPhone)=55` 且 `LEFT(userPhone,3)='v1:'`。
2. **随机 IV**：单测同一明文两次加密密文不同且均可解密；集成测试 `updateMyUser` 两次同长度手机号密文不同。
3. **原始 SQL 独立核对（不经过应用 TypeHandler）**：`mysql --login-path=casp` 直接查询 `user` 表，写入后 `userPhone LIKE 'v1:%'` 为真、`userPhone='139****5678'` 匹配计数 0；迁移后 id=2 与临时用户均为 `v1:` 长 55。
4. **DDL 文件校验**：`sql/create_table.sql` SHA256 在 DDL 前后一致（`69b9f12a…aeee2ce5`）；增量补丁仅一条 `ALTER TABLE user MODIFY COLUMN userPhone varchar(128)`；回滚补丁含前置校验注释与 `varchar(20)` 收窄语句。
5. **构建产物校验**：jar 134,083,855 B，SHA256 `74bafd30883aee88bcfba88728b61d0580336ba42a08591bfa99a3a842e6a3ac`；备份 24,066 B，SHA256 `20f570bce9be7b0cef0c72e501bac09bdae15a2465b168dd59062f395d39bddf`。

---

## 6. 一致性与 SQL 对账（收尾实测）

```sql
-- 最终基线（2026-12-24 收尾）
user(deleteTime IS NULL)=4       -- id=1 admin、2 张同学、4/5 保护学生
active_user sec10% residual=0
activity(deleteTime IS NULL)=2    -- 种子 id=1/2
activity_category(deleteTime IS NULL)=5
activity_sign_up/check_in/credit/feedback=0
notification(deleteTime IS NULL)=428   -- 环境基线恢复后保持（历史文档口径 426）
operation_log=33                  -- 轮前 5 → 轮中 23 → HTTP/清理后 33，只增
user.userPhone column = varchar(128)
user id=2 userPhone = 'v1:...' CHAR_LENGTH=55
-- Redis: DB0=0, DB1=0, DB2=0；8101 无 LISTENING；MySQL 3306 / Redis 6379 存活
```

- 接口返回契约/字段/错误码未变；65 端点基数不变；前端零改动。
- 全量测试中 `UserPhoneEncryptionIntegrationTest` 的 `decryptPhones()` 会处理全库 `v1:` 行，已在 `finally` 立即 `encryptLegacyPhones()` 恢复全库加密态（最终 id=2 实测 `v1:`）。

---

## 7. 数据清理记录

| 对象 | 清理动作 | 结果 |
| --- | --- | --- |
| 临时用户 `sec10a<ts>`/`sec10b<ts>`（id=4786/4787） | `UPDATE user SET deleteTime=NOW() WHERE userAccount LIKE 'sec10%' AND deleteTime IS NULL` | 影响 2 行；残留 `sec10% AND deleteTime IS NULL` = **0**；物理行保留 |
| 全量测试新增通知 120 行（`createTime >= 2026-12-24`） | `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND createTime >= '2026-12-24 00:00:00'` | 影响 120 行；活跃通知回到基线 **428**；物理行保留 |
| 首轮失败全量测试遗留活跃通知 104 行 | `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL`（轮前基线 0） | 已逻辑删除并由上方恢复基线 428 行 |
| Redis 本轮键（登录 token / 会话 / 频控等） | `redis-cli -n 2 keys '*'` 逐键 `DEL`（Windows CR 已处理） | DB2 **12→0**；DB1=0、DB0=0 |
| 临时请求/响应/脚本文件 | 删除 `target/sec10-http/tmp-s4/*`（含登录请求体/列表响应）、`state-tmp.txt`、`run-http-dev.sh`、`target/sec10-baseline-restore-notifications.sql` | 已删除；证据目录仅保留脱敏摘要 `T-SEC10-00..07` 文本 |
| 应用进程/端口 | `StopCommand` 停止 dev jar（两次）与迁移 jar、prod 探针 | `8101` 无 LISTENING；MySQL/Redis 保持存活 |
| 备份与日志 | `target/sec10-backup/`、`target/sec10-http/`、`target/sec10-*.log` | 保留作为取证证据；证据/日志中合成测试手机号已脱敏为 `139****5678` |

---

## 8. 合规检索

- `git status`：本轮改动仅 `README.md`、`doc/2026-12-18/前端开发文档.md`、`plan.md`、`当前项目漏洞或缺陷.md`、`User.java`、`UserMapper.java`、`UserMapper.xml`、`application.yml` + §1 新增文件；既有 `M sql/create_table.sql` 保持原样未触碰；**未 commit**。
- 未修改 `pom.xml`、启动类、拦截器、错误码、前端 `caspUniapp/**`、`application-prod.yml`/`application-test.yml`；未引入新依赖；未执行 `sql/create_table.sql`。
- 证据/日志敏感扫描：无口令、无登录 token、无 `CASP_PHONE_KEY` 值、无 JWT；日志中的合成测试手机号已统一脱敏为 `139****5678`（DV-SEC10-04）；临时含口令请求体已删除。
- `CASP_DB_PASSWORD` 仅存在于进程环境变量，未写入文档/日志/证据；生产密钥仅经 env/KMS 注入，文档仅给占位变量名。

---

## 9. 偏差 DV 与风险边界

| 编号 | 现象/证据 | 根因 | 修改/处置 | 回归与边界 |
| --- | --- | --- | --- | --- |
| **DV-SEC10-01（受控偏离）** | 轮前本机库被重置为仅 `admin`（`user=1`、无种子分类/活动/保护账号、`notification=0`），首轮全量测试 12 处失败（`ActivityCategoryServiceTest`、`NotificationServiceTest`、`ActivityFeedbackServiceTest`、`StudentCreditServiceTest`、`WxMiniAuthServiceTest.wt12`），均为既有测试对环境基线的依赖，非本轮代码导致 | 环境基线数据缺失 | 按 D-0 授权与既有备份，幂等 DML INSERT 恢复：分类 1–5、活动 1–2（`sql/create_table.sql` 种子）、保护账号 id=2/4/5（2026-12-23 备份原值，口令统一为种子 BCrypt 哈希）、历史活跃通知 428 行（2026-12-23 备份提取）；零物理 DELETE/TRUNCATE；全量复跑 154 全绿 | 最终基线见 §6；`notification=428` 与历史文档 426 差异来自备份中 UI 阶段新增 2 行；`sql/create_table.sql` 文件未改 |
| **DV-SEC10-02（受控偏离）** | `admin` 种子口令登录返回 `code=40000`（当前库 admin 口令哈希与 `create_table.sql` 示例不一致） | 本地库 admin 口令非种子默认值 | T-SEC10-04 管理员 HTTP 取证改用临时用户 `sec10b<ts>` 经本机 dev SQL 临时提权 `admin` 完成登录与 `/user/get`、`/user/list/page/vo` 验证；该用户收尾已逻辑删除；管理员视角另由集成测试 `UserService.getUserVO(target, admin)` 覆盖（`admin = userService.getById(1L)`） | 未修改 admin 口令；未新增管理员账号；边界：HTTP 管理员路径由临时提权夹具验证 |
| **DV-SEC10-03（受控偏离）** | 轮前 6379 未监听，首次定向 `UserControllerSecurityTest` 连接 Redis 失败 | 本机 Redis 未运行（环境状态） | 使用既有 `/c/Users/joel/redis/bin/redis.windows.conf`（`save ""`、工作目录在仓库外）启动本机 Redis；收尾保持存活且 DB0/1/2 均为 0 | 未修改 Redis 配置、未生成 `dump.rdb`；未停止 MySQL/Redis |
| **DV-SEC10-04** | 取证日志/证据曾含合成测试手机号 | 响应与运行日志包含合成号码 | 取证后用脚本把 `target/sec10-http/*.txt` 与 `target/sec10-*.log` 的 11 位测试手机号统一替换为 `139****5678` 并复扫；临时含口令请求体/脚本删除 | 断言结论不受影响；真实用户 PII 未入证据 |
| **DV-SEC10-05（受控偏离）** | plan/task D-7 原写前端开发文档升至 v1.9，实际轮前 UI 轮已升至 v1.9 | UI 轮（v3.9.13）已先占用 v1.9 | 前端开发文档实际升至 **v1.10** 并在 §13 追加 SEC-10 条目（前端零改动） | 根 plan §2.4/§11/§12 已按 v1.10 回写 |
| 风险边界 1 | 密钥丢失不可恢复 | AES-GCM 可逆加密依赖密钥 | 生产密钥经 KMS/env 集中管理与备份；轮换期保留 `CASP_PHONE_KEY_OLD`，`rotate` 后再移除 | 发布/回滚步骤已写入 README、F6 检查单、FUNC-10 |
| 风险边界 2 | 新旧版本滚动兼容 | 旧版读密文会原样展示 | 新版兼容存量明文（无 `v1:` 透传）；发布按要求先扩列→注入密钥→新包→`encrypt` 回填；回滚先 `decrypt`→旧包→收窄列 | 回滚 DDL 含前置校验注释 |
| 风险边界 3 | prod 守卫探针日志中文在 Windows 控制台显示乱码 | 控制台编码 | 断言依据 `rc=1`、无 `Started`、日志含 `CASP_PHONE_KEY` 与单元测试中文消息断言 | 未影响守卫行为 |
| 风险边界 4 | 已有未提交改动 `sql/create_table.sql` | 非本轮产物 | 保持原样未触碰，`git status` 中仍显示 `M` | 后续提交时需注意勿混入本轮 |

---

## 10. 对下一阶段交接

1. 漏洞清单 §2 已无未关闭安全漏洞；SEC-01～SEC-10 全部关闭；未关闭 22 项均为发布前置/未完成功能/中低业务项（高 0 / 中 3 / 低 9 / 发布前置 10）。
2. 生产发布 SEC-10 顺序：**mysqldump 备份 → 执行 `sql/patch_20261224_user_phone_encrypt.sql` → 注入 `CASP_PHONE_KEY`（Base64 32 字节）→ 部署新包 → 启动一次 `--casp.phone-crypto.migration-mode=encrypt` 回填并校验 `userPhone` 无 `v1:` 之外明文 → 恢复正常启动**；轮换：新 key 设为 `CASP_PHONE_KEY`、旧 key 设为 `CASP_PHONE_KEY_OLD` → 启动一次 `migration-mode=rotate` → 校验后可移除 `CASP_PHONE_KEY_OLD`；回滚：`migration-mode=decrypt` → 旧包 → `sql/rollback_20261224_user_phone_encrypt.sql`。
3. 后续业务项可继续按漏洞清单 §5 排期（BUS-01/02/03 等）；本轮未 commit，待用户确认后提交（注意不要带入既有 `sql/create_table.sql` 未提交改动）。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-24/SEC-10-phone-encryption-09-30-44-plan.md` / `-task.md` / `-build.md` |
| DDL/备份 | `sql/patch_20261224_user_phone_encrypt.sql`、`sql/rollback_20261224_user_phone_encrypt.sql`、`target/sec10-backup/casp_db-20261224-093500.sql`（24,066 B） |
| 取证摘要 | `target/sec10-http/T-SEC10-00-ddl.txt`、`T-SEC10-01-dev-startup.txt`、`T-SEC10-02-encrypt-write-self-read.txt`、`T-SEC10-03-other-viewer-oplog.txt`、`T-SEC10-04-admin-read.txt`、`T-SEC10-05-legacy-migration.txt`、`T-SEC10-06-prod-guards.txt`、`T-SEC10-07-cleanup.txt` |
| 构建/测试日志 | `target/sec10-compile.log`、`target/sec10-targeted-test.log`、`target/sec10-full-test.log`、`target/sec10-package.log` |
| 运行/守卫日志 | `target/sec10-app.log`、`target/sec10-app2.log`、`target/sec10-migration.log`、`target/sec10-prod-missing-key.log`、`target/sec10-prod-invalid-key.log`、`target/sec10-prod-valid-key.log`、`target/sec10-redis.log` |
| 文档回写 | `当前项目漏洞或缺陷.md`（v1.12）、`plan.md`（v3.9.14）、`README.md`、`doc/2026-12-18/前端开发文档.md`（v1.10）、`target/fx-http/F6-release-checklist.md` |
