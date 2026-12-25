# SEC-10 手机号落库加密与 DDL 专项 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-10 低优先级漏洞修复（DDL 专项；v3.9.13 → v3.9.14） |
| 主题前缀 | `SEC-10-phone-encryption-09-30-44`（与 plan/build 共用） |
| 时间 | 2026-12-24 |
| 依据 | [SEC-10 plan](./SEC-10-phone-encryption-09-30-44-plan.md)（用户当轮明确指令修复 SEC-10，D-0～D-7 默认口径） |
| 出口 | G-SEC10-1～6（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8；中文 Javadoc；除授权 DDL 外零 DDL/零物理删除；不 `mvn clean`；不 commit |

> 批准口径锁定：D-0 先 mysqldump 备份到 `target/sec10-backup/`，仅在本机 dev 库执行 `sql/patch_20261224_user_phone_encrypt.sql`（`userPhone varchar(128)`）；不执行/不修改 `sql/create_table.sql`；零物理 DELETE/TRUNCATE；临时用户前缀 `sec10`+时间戳逻辑删除；测试通知区间+时间窗逻辑删除；保护 admin id=1；按种子原值幂等恢复分类 1–5/活动 1–2 以支撑既有测试。D-1 密文 `v1:` + Base64(12B IV ‖ ciphertext ‖ tag)，AES-256-GCM；存量明文透传；`varchar(128)`；提供回滚 DDL。D-2 `manager/PhoneCryptoManager` + `application.yml` `casp.phone-crypto.{key,old-key,migration-mode}`；prod 缺/非法 key fail-fast，dev 无 key 用 dev 默认 key；old-key 仅解密轮换。D-3 `handler/EncryptedPhoneTypeHandler` + `User`（autoResultMap + `@TableField(typeHandler,jdbcType=VARCHAR)`）+ `UserMapper.xml` resultMap typeHandler；授权语义与 SEC-01 不变；解密失败 `BusinessException(SYSTEM_ERROR, "手机号数据解密失败")`；前端零改动。D-4 `UserPhoneMigrationManager`（encrypt/rotate/decrypt）+ `UserPhoneMigrationRunner`（`migration-mode` 默认 none）+ 原始 SQL 映射。D-5 新增 `PhoneCryptoManagerTest` 与 `UserPhoneEncryptionIntegrationTest`，全量 0 Fail/0 Err（1 既有 skip）。D-6 dev jar 8101 HTTP 取证 T-SEC10-01..06 + prod 守卫探针 + 清理对账。D-7 漏洞清单 v1.12（SEC-10 关闭，未关闭 22/低 9）、根 plan v3.9.14、README、F6 检查单、前端开发文档 v1.9；不 commit。

---

## 0. 实施顺序

```
T1 备份 + 增量 DDL 落地 + 种子恢复
 → T2 PhoneCryptoManager + application.yml + EncryptedPhoneTypeHandler
 → T3 User 实体 / UserMapper.java+XML / UserPhoneRow
 → T4 UserPhoneMigrationManager + UserPhoneMigrationRunner
 → T5 新增单测 + 集成测试
 → T6 定向测试 → 全量测试 → 打包
 → T7 dev jar 启动 + T-SEC10-01..05 HTTP 取证 + T-SEC10-06 prod 守卫探针
 → T8 清理与收尾（临时用户/通知逻辑删除、Redis、停 jar、DB/端口对账、凭据复扫）
 → T9 写 build / 勾选 task / 回写根 plan、漏洞清单、README、F6 检查单、前端文档 / 汇报
```

---

## 1. 任务清单（可勾选）

### T1 备份、增量 DDL 与种子恢复（D-0/D-1）

- [x] 创建 `target/sec10-backup/`，执行 `mysqldump.exe --login-path=casp --single-transaction --routines --triggers casp_db > target/sec10-backup/casp_db-20261224-<time>.sql`，确认文件非空
- [x] 新增 `sql/patch_20261224_user_phone_encrypt.sql`：`ALTER TABLE user MODIFY COLUMN userPhone varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '联系电话(AES-256-GCM 密文 v1:Base64，兼容存量明文，SEC-10)'`
- [x] 新增 `sql/rollback_20261224_user_phone_encrypt.sql`：注释要求先 `migration-mode=decrypt` 且无 `v1:%` 行，再 `MODIFY userPhone varchar(20) ... COMMENT '联系电话'`，附验证 SQL 注释
- [x] 在本机 dev 库执行补丁；`SHOW CREATE TABLE user\G` 确认 `userPhone varchar(128)`；保存证据 `target/sec10-http/T-SEC10-00-ddl.txt`
- [x] `sql/create_table.sql` 保持既有未提交改动原样、不执行、不修改
- [x] 按 `sql/create_table.sql` 原值幂等 INSERT 分类 1–5、活动 1–2（先 SELECT 计数，仅缺失时插入），记录前后计数；不改用户表【受控偏离 · 以 DV-SEC10-01 为准】轮前库仅 admin，除分类/活动外还按种子/备份幂等 INSERT 保护账号 id=2/4/5 与历史活跃通知 428 行（DML 仅 INSERT，零物理删除）以支撑既有全量测试

### T2 加密组件、配置与 TypeHandler（D-2/D-3）

- [x] 新增 `src/main/java/com/yupi/springbootinit/manager/PhoneCryptoManager.java`：`@Component`；常量 `PREFIX="v1:"`、`IV_LENGTH=12`、`TAG_BITS=128`、`ALGORITHM="AES/GCM/NoPadding"`；构造注入 `Environment` + `@Value("${casp.phone-crypto.key:}")` + `@Value("${casp.phone-crypto.old-key:}")`；构造期 `EncryptedPhoneTypeHandler.setCryptoManager(this)`
- [x] `PhoneCryptoManager` 实现 `validateConfig`（包级可见）：prod 校验 key 非空/非 `${`/Base64 32 字节、old-key 可选但非空须合法；非 prod 空或占位符回落 dev-only 默认 32 字节密钥常量，非空非法仍 fail-fast；异常消息中文、不打印密钥值
- [x] `PhoneCryptoManager` 实现 `encrypt(String)`（空/null 原样返回；随机 IV；输出 `v1:`+Base64(IV‖密文‖tag)）、`decrypt(String)`（空/null 原样；无 `v1:` 透传；当前 key 失败再试 old-key；全部失败日志不含敏感值并抛 `BusinessException(ErrorCode.SYSTEM_ERROR, "手机号数据解密失败")`）、`isEncrypted(String)`
- [x] 新增 `src/main/java/com/yupi/springbootinit/handler/EncryptedPhoneTypeHandler.java`：继承 `BaseTypeHandler<String>`，静态绑定 `PhoneCryptoManager`；`setNonNullParameter` 加密写入；三个 `getNullableResult` 读取解密（null 返回 null）；未绑定抛中文 `IllegalStateException`
- [x] `src/main/resources/application.yml` `casp:` 下新增 `phone-crypto.{key,old-key,migration-mode}`（env 占位与中文注释）

### T3 实体与 Mapper 改造（D-3/D-4）

- [x] `src/main/java/com/yupi/springbootinit/model/entity/User.java`：`@TableName(value = "user", autoResultMap = true)`；`userPhone` 增加 `@TableField(value = "userPhone", typeHandler = EncryptedPhoneTypeHandler.class, jdbcType = JdbcType.VARCHAR)`
- [x] 新增 `src/main/java/com/yupi/springbootinit/model/dto/user/UserPhoneRow.java`（`Long id; String userPhone;`，`@Data`）
- [x] `src/main/java/com/yupi/springbootinit/mapper/UserMapper.java` 新增 `selectPlainPhoneRows`、`selectEncryptedPhoneRows`、`updateUserPhoneRaw(id, userPhone)`
- [x] `src/main/resources/mapper/UserMapper.xml`：`BaseResultMap` 的 `userPhone` 加 `typeHandler="com.yupi.springbootinit.handler.EncryptedPhoneTypeHandler"`；新增无 typeHandler 的 `RawPhoneRowMap` 与三条原始 SQL（`NOT LIKE 'v1:%'`、`LIKE 'v1:%'`、`UPDATE user SET userPhone = #{userPhone} WHERE id = #{id}`）

### T4 迁移/轮换/回滚工具（D-4）

- [x] 新增 `src/main/java/com/yupi/springbootinit/manager/UserPhoneMigrationManager.java`：`encryptLegacyPhones()`、`rotatePhones()`、`decryptPhones()`，逐行更新、返回条数、日志仅打印模式与条数
- [x] 新增 `src/main/java/com/yupi/springbootinit/job/UserPhoneMigrationRunner.java`：`CommandLineRunner`，读取 `casp.phone-crypto.migration-mode`，`none` 返回，`encrypt|rotate|decrypt` 调用；非法值抛异常（消息仅含模式名）

### T5 自动化测试（D-5）

- [x] 新增 `src/test/java/com/yupi/springbootinit/manager/PhoneCryptoManagerTest.java`：覆盖加解密回环、随机 IV、`v1:` 格式与长度 ≤128、存量明文透传、篡改密文/错误密钥/非法 Base64 报错、old-key 解密、prod 守卫（缺 key/占位符/非法 key/合法 key）、dev 默认 key
- [x] 新增 `src/test/java/com/yupi/springbootinit/service/UserPhoneEncryptionIntegrationTest.java`：`save` 落库密文（原始 SQL 查询）且不等于明文；`getById`/`getUserVO`/`getLoginUserVO` 明文；`updateMyUser` 更新后密文变化且读取明文；非本人非管理员手机号 null；管理员读取明文；`encryptLegacyPhones`/`rotatePhones`/`decryptPhones` 验证；`sec10` 夹具逻辑清理并断言
- [x] 既有 `UserUpdateMyValidationTest`、`UserControllerSecurityTest`、`OperationLogServiceTest` 不需修改且通过

### T6 定向/全量测试与打包

- [x] 定向：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='PhoneCryptoManagerTest,UserPhoneEncryptionIntegrationTest,UserUpdateMyValidationTest,UserControllerSecurityTest' > target/sec10-targeted-test.log 2>&1`，全绿
- [x] 全量：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test > target/sec10-full-test.log 2>&1`，记录 `Tests run/Failures/Errors/Skipped`，0 Fail/0 Err，Skipped 仅既有 `CosManagerTest`
- [x] 打包：`./mvnw.cmd package -DskipTests > target/sec10-package.log 2>&1`，记录 jar 字节/SHA256

### T7 HTTP 与启动守卫取证（D-6）

- [x] `CASP_DB_PASSWORD=<本机>` 后台启动 dev jar（8101，`target/sec10-app.log`），等待 Started，确认 8101 LISTENING；证据目录 `target/sec10-http/`
- [x] `T-SEC10-01`：dev 无 `CASP_PHONE_KEY` 启动成功（dev 默认 key）+ 基础冒烟（匿名 `40100`）
- [x] `T-SEC10-02`：注册临时用户 `sec10<tstamp>` + 登录（口令/token 仅 shell 变量）→ `POST /api/user/update/my` 写 `13912345678` → raw SQL 显示 `userPhone LIKE 'v1:%'`、长度 55、明文匹配 0 → `GET /api/user/get/vo?id=<self>` 返回明文
- [x] `T-SEC10-03`：第二临时账号查目标 `/api/user/get/vo?id=<target>` 手机号 null；`operation_log` 最新 `requestParam` 含 `139****5678` 且无明文 `13912345678`
- [x] `T-SEC10-04`：管理员 `POST /api/user/list/page/vo` 与 `GET /api/user/get?id=<target>` 返回解密明文（若 admin 种子口令无法登录，以集成测试为准并在 build 记录边界）【受控偏离 · 以 DV-SEC10-02 为准】admin 种子口令登录 40000，改用临时用户 B 经本机 dev SQL 临时提权 admin 完成管理员 HTTP 取证，随清理逻辑删除；集成测试另行覆盖 id=1 管理员视角
- [x] `T-SEC10-05`：模拟存量明文（raw SQL 将临时用户 `userPhone` 改为 `13912345678`）→ 以 `--casp.phone-crypto.migration-mode=encrypt` 启动一次记录 `processed` 日志 → raw DB 变 `v1:` → 接口回显仍明文（如与 T-SEC10-02 合并执行，记录前后 SQL）
- [x] `T-SEC10-06`：prod 守卫探针：`--spring.profiles.active=prod` 注入必要环境变量但缺 `CASP_PHONE_KEY` → rc≠0、无 Started、中文报错；非法 key → 同上；合法随机 32 字节 Base64 key → 守卫通过（若启动则立即停止）；日志 `target/sec10-prod-*.log`

### T8 清理与收尾

- [x] 停 jar（StopCommand），`netstat` 确认 8101 无 LISTENING
- [x] 临时用户 `sec10%` 逻辑删除（先 SELECT 计数、`UPDATE user SET deleteTime=NOW()`、复扫未删除残留 0）；测试通知按主键区间+时间窗逻辑删除并扫残留回基线
- [x] Redis 本轮 token/会话键精确清理（通过应用/已知键前缀），确认无残留；MySQL/Redis 存活
- [x] 保存清理对账 SQL 到 `target/sec10-http/T-SEC10-07-cleanup.txt`；DB 基线（`user=1`、分类 5/活动 2、`notification=0`、`operation_log` 只增）
- [x] 凭据复扫：证据/日志不含口令、token、`CASP_PHONE_KEY`；删除临时 token/含口令请求文件；备份 `target/sec10-backup/` 保留

### T9 文档回写与汇报（D-7）

- [x] 写同前缀 `SEC-10-phone-encryption-09-30-44-build.md`（§0–§11，含门禁对照、DDL/测试/HTTP/守卫取证、迁移与轮换步骤、偏差、证据索引）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.14（按回写手册十处）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.12：SEC-10 移入 §1 已修复、§2 标注无未关闭安全漏洞、未关闭总数 22（低 9）、表头基线/§7 附录/FUNC-10 补 `CASP_PHONE_KEY` 与轮换回滚
- [x] 更新 `README.md`（`CASP_PHONE_KEY`/`CASP_PHONE_KEY_OLD`、生产注入与轮换/回滚说明）、`target/fx-http/F6-release-checklist.md`（手机号密钥检查项）、`doc/2026-12-18/前端开发文档.md`（§13 SEC-10 条目，前端零改动）【受控偏离 · 以 DV-SEC10-05 为准】前端开发文档实际由 v1.9 升至 v1.10（UI 轮已占用 v1.9）
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 数据/环境状态）；不 commit
