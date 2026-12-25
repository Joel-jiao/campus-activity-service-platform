# SEC-10 手机号落库加密与 DDL 专项 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-10 低优先级漏洞修复（DDL 专项）**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.13 → **v3.9.14**；漏洞清单 v1.11 → v1.12；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-10-phone-encryption-09-30-44`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-24/` |
| 编写时间 | 2026-12-24 09-30-44 |
| 入口条件 | 分支 `feature/p0-baseline` HEAD `547934d`；工作区仅 1 处既有未提交改动 `sql/create_table.sql`（非本轮，保持不动）；8101 空闲；MySQL 存活、库内现状为最小基线（`user=1` 仅 admin，`activity_category=0`、`activity=0`、`notification=0`、`operation_log=5`）；本机备份 `target/db-backup/casp_db-20261223-111720.sql`（3,072,460 B）存在 |
| 出口门禁 | **G-SEC10-1～6**（见 §1.2） |
| 本轮交付 | **仅本 plan**。批准后写同前缀 task 并进入编码：增量 DDL 补丁 + `PhoneCryptoManager`（AES-256-GCM）+ `EncryptedPhoneTypeHandler` 透明加解密 + `UserPhoneMigrationManager/Runner` 回填/轮换/回滚 + 单测/集成测试 + HTTP/启动守卫取证 + 清理 + 漏洞清单/根 plan/README/前端文档回写（不 commit） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 **SEC-10** · [SEC-09 build §9](file:///d:/Code/campus-activity-service-platform/doc/2026-12-23/SEC-09-user-vo-ratelimit-10-29-12-build.md) |

---

## 0. 提请评审的决策点（用户当轮明确指令修复 SEC-10，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | DDL 执行、备份与写库安全 | ① 事实：`SHOW CREATE TABLE user` 确认 `userPhone varchar(20)`，SEC-10 本身即 DDL 专项，不扩列无法存可逆密文；② 工作区 `sql/create_table.sql` 有既有未提交改动（seed 口令密文与注释，非本轮），本轮不动该文件；③ 本机库当前为最小基线（仅 admin；无种子分类/活动），既有测试 `ActivityCategoryServiceTest.testDeleteReferencedCategoryRejected` 依赖种子分类 id=1 被引用；④ 轮前已有 `target/db-backup/casp_db-20261223-111720.sql` | ① 执行 DDL 前先 `mysqldump --login-path=casp casp_db` 备份到 `target/sec10-backup/`；② 本轮唯一 DDL：在本机 **dev** 库执行新增增量补丁 `sql/patch_20261224_user_phone_encrypt.sql`（`ALTER TABLE user MODIFY COLUMN userPhone varchar(128) ...`）；不执行 `sql/create_table.sql`（含 DROP TABLE），不改 `sql/create_table.sql`，不碰生产/共享库；③ 零物理 `DELETE/TRUNCATE`；HTTP 临时用户前缀 `sec10` + 时间戳，收尾 `UPDATE user SET deleteTime=NOW()` 逻辑删除并扫残留 0；测试通知按主键区间+时间窗逻辑删除；Redis 仅精确 DEL 本轮键；保护 admin id=1；④ 为让既有测试可跑，先按 `sql/create_table.sql` 种子原值幂等 INSERT 分类 1–5、活动 1–2（DML，不删数据，先 SELECT 确认缺失再插），build 记录前后计数 |
| D-1 | 列宽、密文格式与回滚 DDL | 11 位手机号 AES-256-GCM：12B IV + 11B 密文 + 16B tag = 39B，Base64 52 字符，加 `v1:` 前缀 = **55 字符**，`varchar(20)` 不可行；`create_table.sql` 只读 | ① 列宽 `varchar(128)`（保留 utf8mb4/utf8mb4_unicode_ci，DEFAULT NULL，中文注释说明已加密）；② 密文格式 `v1:` + Base64(IV ‖ ciphertext ‖ tag)，每次写入生成新的 12 字节随机 IV，128-bit tag；③ `null`/空白不加密原样保留；不带 `v1:` 前缀的存量明文解密时原样返回（兼容迁移与回滚）；新写入一律加密；④ 提供回滚 DDL `sql/rollback_20261224_user_phone_encrypt.sql`（先解密回填后再执行 `MODIFY userPhone varchar(20)`）；⑤ 同步提供应用层回滚迁移模式 `decrypt` |
| D-2 | 算法、密钥配置与生产 fail-fast | 项目仅有 BCrypt/HMAC，无现成对称加密组件；JDK 8 内置 `AES/GCM/NoPadding`，无需新依赖；`Knife4jProdGuardConfig`/`NonProdDataSourceGuard` 已有 prod fail-fast 范式 | ① 新增 `manager/PhoneCryptoManager`（`@Component`，JDK JCE，不引入新依赖）；② `application.yml` 新增 `casp.phone-crypto.key: ${CASP_PHONE_KEY:}`、`casp.phone-crypto.old-key: ${CASP_PHONE_KEY_OLD:}`、`casp.phone-crypto.migration-mode: none`（可配）；③ **prod** 启动期校验：`key` 非空、非 `${` 占位符、Base64 解码后严格 32 字节，否则中文 `IllegalStateException` fail-fast（不打印密钥值）；`old-key` 可选，非空时同样校验 32 字节；④ 非 prod：`key` 为空/占位符时回落固定 dev-only 默认密钥常量（源码注释明确仅限本地开发，生产由 prod 守卫拒绝无密钥启动）；显式传入非法密钥仍 fail-fast；⑤ 解密依次尝试当前 key、再尝试 `old-key`（轮换期兼容）；新加密只用当前 key；日志与异常不打印密钥、密文、明文手机号 |
| D-3 | 透明加解密接入层 | 全部落库/读取路径：`UserController#addUser/updateUser` → `userService.save/updateById`；`UserServiceImpl#updateMyUser` → `updateById`；读取 `getById/page/selectOne` 及 `UserMapper.xml` 两个自定义 select；无 `userPhone` 查询条件/筛选项；`operation_log` 已由切面按手机号字段打码 | ① 新增 `handler/EncryptedPhoneTypeHandler extends BaseTypeHandler<String>`（写入非空值加密、读取非空值解密；空值/null 跳过；未解密到有效明文时按密文错误处理）；由 `PhoneCryptoManager` 构造期静态绑定实例给 Handler（避免 MyBatis 默认实例化无法注入 Spring Bean）；② `User`：`@TableName(value="user", autoResultMap=true)`，`userPhone` 加 `@TableField(value="userPhone", typeHandler=EncryptedPhoneTypeHandler.class, jdbcType=JdbcType.VARCHAR)`；`UserMapper.xml` 的 `BaseResultMap` 中 `userPhone` 加 `typeHandler`；③ 服务/VO/Controller 语义与返回字段不变（授权查看者仍拿到明文手机号，SEC-01 视角裁剪不变），前端零改动；`WxMiniAuthServiceImpl.needPhone` 基于解密后非空判断自然兼容；④ 密文损坏/密钥不匹配/Base64 非法：记录不含密文与明文的错误日志，抛 `BusinessException(SYSTEM_ERROR, "手机号数据解密失败")`，不降级返回密文 |
| D-4 | 存量回填、密钥轮换与回滚工具 | 种子/历史数据可能存在明文手机号（`create_table.sql` 种子 user id=2 有 `13800000000`；当前库无该行）；漏洞清单要求「存量手机号回填加密与回滚脚本」「密钥轮换纳入发布检查单」 | ① `UserMapper` 增加绕过 TypeHandler 的原始 SQL（XML 无 typeHandler 的 `RawPhoneRowMap`）：`selectPlainPhoneRows`（非空且非 `v1:`）、`selectEncryptedPhoneRows`（`v1:%`）、`updateUserPhoneRaw(id, userPhone)`；新增 `model/dto/user/UserPhoneRow`（id、userPhone）；② 新增 `manager/UserPhoneMigrationManager`：`encryptLegacyPhones()`（存量明文→当前密钥密文）、`rotatePhones()`（`v1:` 记录解密后按当前密钥重加密）、`decryptPhones()`（回滚：`v1:` → 明文），逐行幂等更新并返回处理条数，日志仅打印条数不打印手机号；③ 新增 `job/UserPhoneMigrationRunner implements CommandLineRunner`，仅当 `casp.phone-crypto.migration-mode` 为 `encrypt\|rotate\|decrypt` 时执行（默认 `none` 不执行；非法值启动报错防误操作）；④ 发布/回滚步骤与轮换流程写入 README、漏洞清单 FUNC-10 与 F6 检查单 |
| D-5 | 自动化测试策略 | 既有全量基线 142（141 执行 + 1 skip `CosManagerTest`）；当前库缺种子分类/活动，先按 D-0 恢复种子再跑全量；新测试需自建夹具并逻辑清理 | ① `manager/PhoneCryptoManagerTest`（纯单测/JUnit5，不依赖 Spring 容器，可用 `MockEnvironment` 测 prod 守卫）：加密→解密回环；两次加密密文不同（随机 IV）；格式 `v1:` 且 11 位手机号密文长度 ≤128；明文存量透传；篡改密文/错误密钥/非法 Base64 报错且消息含「手机号数据解密失败」；`old-key` 轮换解密；prod 缺 key/占位符/短 key/非法 Base64 fail-fast、合法 key 通过；dev 无 key 使用 dev 默认；② `service/UserPhoneEncryptionIntegrationTest`（`@SpringBootTest`）：`save` 带手机号 → 原始 SQL 查询为 `v1:` 密文且不等于明文；`getById`/`getUserVO`/`getLoginUserVO` 返回明文；`updateMyUser` 再写入为新密文（密文变化）且读取明文；非本人非管理员 `getUserVO(user, viewer)` 手机号为 null；管理员分页/实体读取返回明文；`UserPhoneMigrationManager` 对原生明文行执行 `encryptLegacyPhones`（raw 变 `v1:`）→ `rotatePhones`（密文变化且可明文读）→ `decryptPhones`（raw 回明文）→ 复原加密；夹具 `sec10` 前缀，`@AfterEach`/`finally` 逻辑删除并断言清理；③ 既有 `UserUpdateMyValidationTest`（手机号明文断言）、`UserControllerSecurityTest`、`UserOperationLog` 等保持通过；全量预期 142 + 新增（约 12～14，以实测为准，写法「X 执行 + 1 skip」） |
| D-6 | HTTP 与启动守卫取证 | 需要真实验证：写库密文、接口回显明文、SEC-01 越权置空、操作日志打码、存量明文兼容、迁移命令、prod 缺密钥 fail-fast；dev jar 启动仅需 `CASP_DB_PASSWORD` 环境变量（dev 默认密钥生效） | ① 打包后 dev jar 8101 启动（`CASP_DB_PASSWORD` 仅进程环境注入，日志 `target/sec10-app.log`）；② 注册临时用户 `sec10<tstamp>` 并登录取 token（口令/token 仅 shell 变量，不入证据）→ `POST /api/user/update/my` 写入合成手机号 `13912345678`；③ 原始 SQL 验证：`userPhone LIKE 'v1:%'`、`CHAR_LENGTH=55`、`userPhone='13912345678'` 计数 0；④ `GET /api/user/get/vo?id=<self>` 返回明文手机号；另一临时账号查该用户手机号为 null（SEC-01 保持）；admin 登录（种子口令按 `create_table.sql`，若不可登录则以集成测试覆盖管理员读取并在 build 记边界）调用 `/api/user/list/page/vo` 与 `/api/user/get` 验证解密明文；⑤ `operation_log` 最新 `requestParam` 中手机号为 `139****5678`（无明文）；⑥ 模拟存量明文（临时用户行 raw SQL 改回 `13912345678`）→ 以 `--casp.phone-crypto.migration-mode=encrypt` 启动一次（记录处理条数日志）→ raw DB 变 `v1:` → 接口回显仍明文；⑦ prod 启动守卫探针：`--spring.profiles.active=prod` 注入必要环境变量但缺 `CASP_PHONE_KEY` → rc≠0、无 `Started`、中文报错；非法 key（如 `bad`）→ 同上；合法随机 32 字节 Base64 key → 守卫通过（若后续守卫也满足则 Started 后立即停止）；证据 `target/sec10-http/T-SEC10-01..07*`、日志 `target/sec10-*.log` |
| D-7 | 文档回写与范围 | 漏洞清单 v1.11（§2 唯一项 SEC-10）；根 plan v3.9.13（UI 优化）；README 已含环境变量说明；前端无接口契约变化 | ① 漏洞清单 v1.12：SEC-10 移入 §1 已修复；§2 标注「无未关闭安全漏洞（SEC-01～SEC-10 均已关闭）」；未关闭总数 23→**22**（高 0 / 中 3 / 低 **9** / 发布前置 10）；表头基线与 §7 附录更新；FUNC-10 与发布检查内容补充 `CASP_PHONE_KEY`/`CASP_PHONE_KEY_OLD` 注入、轮换与回滚步骤；② 根 `plan.md` v3.9.14（按回写手册十处）；③ `README.md` 补 `CASP_PHONE_KEY` 环境变量与轮换/回滚说明；④ `target/fx-http/F6-release-checklist.md` 补手机号加密密钥检查项（本地产物不入库）；⑤ `doc/2026-12-18/前端开发文档.md` v1.9 §13 补 SEC-10 条目（后端零前端改动）；⑥ 不修改 `sql/create_table.sql`、不执行它；不 commit |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 在单独 DDL 评审口径下将 `user.userPhone` 扩至 `varchar(128)`，并落地 AES-256-GCM 可逆加密落库（密文 `v1:` 前缀格式），消除手机号明文落库。
2. 通过 MyBatis TypeHandler 实现落库/读取透明加解密，覆盖登录、`/user/get/vo`、管理员查询/分页、`/user/update/my`、小程序 `needPhone` 判断等全部路径；授权语义与 SEC-01 视角裁剪不变，前端零改动。
3. 提供生产密钥注入 fail-fast 守卫、旧密钥兼容轮换、存量明文回填加密与解密回滚工具，并完成测试、HTTP/启动取证、清理与文档回写。

### 1.2 G-SEC10 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC10-1 | 增量 DDL 已备份并落地：`sql/patch_20261224_user_phone_encrypt.sql` / `sql/rollback_20261224_user_phone_encrypt.sql` 存在；dev 库 `SHOW CREATE TABLE user` 的 `userPhone` 为 `varchar(128)`；`target/sec10-backup/` 备份非空；`create_table.sql` 未被本轮修改 | 备份文件、`SHOW CREATE TABLE` 证据、`git diff` |
| G-SEC10-2 | 加解密与格式：`v1:` + Base64(12B IV+密文+16B tag)；同明文两次加密密文不同；11 位手机号密文长度 55≤128；存量明文透传；篡改/错密钥/非法 Base64 抛错；`old-key` 可解旧密文；prod 缺/非法 key fail-fast、合法 key 通过、dev 默认 key 可用 | `target/sec10-targeted-test.log` |
| G-SEC10-3 | 全链路读写：`save`/`updateById`/`updateMyUser` 落库为密文（raw SQL 非明文）；`getById`/`getUserVO`/`getLoginUserVO`/管理员 `list/page` 与 `list/page/vo`/`get` 读取为明文；非本人非管理员手机号为 null；`operation_log` 打码；小程序 `needPhone` 语义不变 | 集成测试 + `target/sec10-http/T-SEC10-*` |
| G-SEC10-4 | 迁移与轮换：`encryptLegacyPhones` 将 raw 明文转 `v1:`；`rotatePhones` 重加密后仍可解；`decryptPhones` 回滚为明文；Runner 仅显式配置 `migration-mode` 执行且日志仅条数 | 集成测试 + HTTP 迁移取证 `T-SEC10-06` |
| G-SEC10-5 | 回归与打包：全量 `mvn test` 0 Failures/0 Errors（Skipped 仅既有 `CosManagerTest`）；`package` BUILD SUCCESS；dev jar 冷启动 `Started`；HTTP 取证明文回显/密文落库/越权置空/操作日志打码/管理员解密 | `target/sec10-full-test.log`、`sec10-package.log`、`sec10-app.log`、`target/sec10-http/` |
| G-SEC10-6 | 清洁与回写：临时用户逻辑删除残留 0；通知/日志对账（`operation_log` 只增）；Redis 本轮键清理、8101 释放、MySQL/Redis 存活、备份保留；证据无口令/token/密钥；漏洞清单 v1.12、根 plan v3.9.14、README、F6 检查单、前端开发文档 v1.9 更新；未 commit | SQL 对账、`netstat`、凭据复扫、文档链接 |

### 1.3 不在本轮范围

- 不把手机号用于登录/检索/唯一键（系统无此逻辑）；不改前端、`pom.xml`、`ErrorCode`、其他 Controller/Service、拦截器/启动类；不改 `sql/create_table.sql` 且不执行它；不改 `application-prod.yml`/`application-test.yml`；不引入 KMS SDK（密钥通过环境变量注入，KMS 纳入发布检查单说明）；不 `mvn clean`；不 commit。

---

## 2. 现状核对结论（2026-12-24 09:27～09:30 实测）

- Git：分支 `feature/p0-baseline`，HEAD `547934d`（前端页面美化）；`git status` 1 项：`M sql/create_table.sql`（既有未提交，内容为 seed 口令密文/注释，非本轮改动，保持不动）。
- 文档：`plan.md` 当前 **v3.9.13**（UI 优化完成）；漏洞清单 **v1.11**（§2 仅 SEC-10）；`doc/2026-12-24/` 尚不存在。
- 运行环境：JDK `C:\Users\joel\.jdks\corretto-1.8.0_514`；MySQL 8.0.46 `localhost:3306` 存活（`mysql --login-path=casp` 可用，`mysql.exe` 未在 PATH，需用全路径 `/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe`）；8101 空闲；`redis-cli` 不在 PATH（Redis 6379 存活，收尾通过端口/应用验证）。
- 库表实测：`SHOW CREATE TABLE user` —— `userPhone varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '联系电话'`；其余 16 列与 `User.java` 17 字段一致。当前行数：`user=1`（仅 `id=1 admin`，`userPhone=NULL`）、`activity_category=0`、`activity=0`、`activity_sign_up=0`、`activity_check_in=0`、`student_credit_record=0`、`activity_feedback=0`、`notification=0`、`operation_log=5`。本机最新 dump：`target/db-backup/casp_db-20261223-111720.sql`（含种子分类 1–5、活动 1–2、用户 id=1/2）。
- 既有代码盘点：
  - [User.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/entity/User.java#L91-L94)：`userPhone` 普通 String 字段；`@TableName(value="user")`（无 `autoResultMap`）。
  - [UserMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/UserMapper.xml#L9-L56)：`BaseResultMap` 显式 17 列（`userPhone` 无 typeHandler），两个 `*IncludingDeleted` 自定义查询。
  - [UserServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/UserServiceImpl.java#L494-L539)：`updateMyUser` 校验手机号后 `updateById`；[L360-L404]：`getLoginUserVO`/`getUserVO` 用 `BeanUtils.copyProperties`；[L380-L396]：`getUserVO(user, viewer)` SEC-01 视角裁剪。
  - [UserController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/UserController.java#L135-L274)：admin `addUser`/`updateUser` 直接 `BeanUtils.copyProperties` + `save`/`updateById`；`getUserById` 返回 `User`；`listUserByPage` 返回 `Page<User>`；`listUserVOByPage` 返回 `Page<UserVO>`。
  - [WxMiniAuthServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java#L409)：`needPhone = StringUtils.isBlank(user.getUserPhone())`；`maskPhone` 仅用于微信返回的打码号码。
  - [OperationLogAspect.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/aop/OperationLogAspect.java#L113-L125)：已有 `PHONE_FIELD_PATTERN`/`PHONE_IN_TEXT_PATTERN` 打码；[OperationLogServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/OperationLogServiceTest.java#L223-L231) 已断言 `138****1234`。
  - 既有配置范式：[Knife4jProdGuardConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/Knife4jProdGuardConfig.java)（prod 守卫 + 单测）、[CheckInCodeManager.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/manager/CheckInCodeManager.java)（`@Value` 默认值 + 环境变量覆盖）。
- 测试依赖：`ActivityCategoryServiceTest.testDeleteReferencedCategoryRejected` 依赖种子分类 id=1 被活动引用，当前库缺失（见 D-0 种子恢复）；其余用户/活动/报名/签到/学分/评价/通知/看板测试自建夹具；全量基线（历史）142（141+1 skip）。

---

## 3. 技术方案

### 3.1 加密组件 `manager/PhoneCryptoManager`

- 算法：`AES/GCM/NoPadding`，密钥 32 字节（AES-256），IV 12 字节随机（`SecureRandom`），tag 128 bit；输出 `v1:` + `Base64.getEncoder().encodeToString(item：IV‖ciphertext‖tag)`。
- 配置：`casp.phone-crypto.key`（env `CASP_PHONE_KEY`）、`casp.phone-crypto.old-key`（env `CASP_PHONE_KEY_OLD`）、`casp.phone-crypto.migration-mode`（默认 `none`），由 `application.yml` 承载并在 `application.yml` 注释说明 prod 必须注入。
- 构造/启动校验（`validateConfig` 包级可见便于单测）：
  - 解析当前 profile 是否含 `prod`。
  - prod：`key` 为空/含 `${`/Base64 解码非 32 字节 → 抛 `IllegalStateException("生产环境必须配置手机号加密密钥环境变量 CASP_PHONE_KEY（Base64 32 字节）")`（不打印值）；`old-key` 非空且非法同样抛 `IllegalStateException("手机号旧加密密钥 CASP_PHONE_KEY_OLD 格式非法（Base64 32 字节）")`。
  - 非 prod：`key` 为空/含 `${` → 使用 dev-only 固定 32 字节默认密钥（常量 Base64，注释注明仅本地开发）；若非空则必须合法 32 字节否则抛 `IllegalStateException("手机号加密密钥格式非法（Base64 32 字节）")`；`old-key` 非空时同样校验。
  - 构造期调用 `EncryptedPhoneTypeHandler.setCryptoManager(this)` 完成静态绑定。
- `encrypt(String plain)`：null/空/空白原样返回（由调用方/Handler 控制不写空密文）；否则生成新 IV 并加密，返回 `v1:...`。加密异常（算法/密钥异常）日志不打印密钥/明文，抛 `BusinessException(SYSTEM_ERROR, "手机号数据加密失败")`。
- `decrypt(String stored)`：null/空返回原样；不以 `v1:` 开头 → 视为存量明文原样返回；以 `v1:` 开头 → Base64 解码、校验长度 ≥28（12 IV + 16 tag），先当前密钥后 `old-key` 尝试 GCM 解密；成功返回明文；全部失败记录 `log.error("user phone decrypt failed")`（不带密文/明文）并抛 `BusinessException(SYSTEM_ERROR, "手机号数据解密失败")`。
- 常量 `PREFIX = "v1:"`、`isEncrypted(String)` 供迁移工具判断。

### 3.2 透明加解密 `handler/EncryptedPhoneTypeHandler`

- `public class EncryptedPhoneTypeHandler extends BaseTypeHandler<String>`，`private static volatile PhoneCryptoManager cryptoManager` + `public static void setCryptoManager(...)`；未绑定时抛 `IllegalStateException("手机号加解密组件未初始化")`。
- `setNonNullParameter`：`ps.setString(i, requireManager().encrypt(parameter))`；为 null 时由 `BaseTypeHandler` 配合 `jdbcType` 走 `setNull`（实体与 XML 显式声明 `jdbcType=VARCHAR`）。
- `getNullableResult(ResultSet, String/int)`、`getNullableResult(CallableStatement, int)`：读取 `rs.getString`/`cs.getString`，null 返回 null，否则 `decrypt`。

### 3.3 实体与 XML

- `User.java`：`@TableName(value = "user", autoResultMap = true)`；`userPhone`：
  ```java
  @TableField(value = "userPhone", typeHandler = EncryptedPhoneTypeHandler.class, jdbcType = JdbcType.VARCHAR)
  private String userPhone;
  ```
- `UserMapper.xml`：`BaseResultMap` 的 `userPhone` 行追加 `typeHandler="com.yupi.springbootinit.handler.EncryptedPhoneTypeHandler"`；新增 `RawPhoneRowMap`（无 typeHandler）+ 三个原始 SQL 语句（见 D-4）。
- `UserMapper.java` 新增 `List<UserPhoneRow> selectPlainPhoneRows()`、`List<UserPhoneRow> selectEncryptedPhoneRows()`、`int updateUserPhoneRaw(@Param("id") Long id, @Param("userPhone") String userPhone)`；新增 `model/dto/user/UserPhoneRow`（`Long id; String userPhone;`）。

### 3.4 迁移/轮换/回滚工具

- `manager/UserPhoneMigrationManager`（`@Component`，注入 `UserMapper`、`PhoneCryptoManager`）：
  - `int encryptLegacyPhones()`：`selectPlainPhoneRows` → `encrypt(raw)` → `updateUserPhoneRaw`；返回更新条数；`log.info("user phone migration finished, mode=encrypt, processed={}", count)`。
  - `int rotatePhones()`：`selectEncryptedPhoneRows` → `decrypt(raw)`（自动兼容 old-key）→ `encrypt(plain)` → `updateUserPhoneRaw`；日志 `mode=rotate, processed={}`。
  - `int decryptPhones()`：`selectEncryptedPhoneRows` → `decrypt(raw)` → `updateUserPhoneRaw`；日志 `mode=decrypt, processed={}`。
  - 逐行更新、幂等可重跑；无整批事务；不打印手机号/密文/密钥；不触碰逻辑删除行过滤（全表处理，避免已删行残留明文）。
- `job/UserPhoneMigrationRunner implements CommandLineRunner`：`@Value("${casp.phone-crypto.migration-mode:none}")`；`none` 直接返回；`encrypt|rotate|decrypt` 调用对应方法；其他值抛 `IllegalArgumentException("未知的手机号迁移模式: ...")`（只打印模式名，不打印敏感值）。
- DDL 文件：
  - `sql/patch_20261224_user_phone_encrypt.sql`：
    ```sql
    -- SEC-10 手机号落库加密：扩列以容纳 AES-256-GCM 密文（v1: + Base64，11 位手机号约 55 字符）
    -- 执行前必须先 mysqldump 备份；不可重复执行（重复执行 MODIFY 幂等）
    ALTER TABLE `user`
      MODIFY COLUMN `userPhone` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL
      COMMENT '联系电话(AES-256-GCM 密文 v1:Base64，兼容存量明文，SEC-10)';
    ```
  - `sql/rollback_20261224_user_phone_encrypt.sql`：注释要求先执行 `--casp.phone-crypto.migration-mode=decrypt` 回填明文并确认无 `v1:` 密文，再 `MODIFY userPhone varchar(20) ... COMMENT '联系电话'`；附验证 SQL 注释。

### 3.5 配置与守卫

- `application.yml` `casp:` 下新增：
  ```yaml
  # 手机号落库加密（SEC-10：AES-256-GCM；生产必须通过环境变量 CASP_PHONE_KEY 注入 Base64(32字节) 密钥）
  phone-crypto:
    key: ${CASP_PHONE_KEY:}
    # 轮换期用于解密旧密文的密钥（可选；新写入始终使用 key）
    old-key: ${CASP_PHONE_KEY_OLD:}
    # 存量迁移/轮换/回滚模式：none（默认）/ encrypt / rotate / decrypt
    migration-mode: none
  ```
- 不新增 `ErrorCode`、不改 `application-prod.yml`/`application-test.yml`。

---

## 4. 数据、一致性与清理方案

- 备份：`mysqldump.exe --login-path=casp --single-transaction --routines --triggers casp_db > target/sec10-backup/casp_db-20261224-<time>.sql`（口令不落盘，使用 login-path）。
- DDL：`mysql.exe --login-path=casp casp_db < sql/patch_20261224_user_phone_encrypt.sql`；验证 `SHOW CREATE TABLE user` 的 `userPhone varchar(128)`。
- 种子恢复（D-0）：`SELECT COUNT(*) FROM activity_category WHERE id IN (1,2,3,4,5)` 为 0 时，按 `sql/create_table.sql` 原值幂等 INSERT 5 条分类与 2 条活动（`id=1/2` 固定），不改用户表；记录前后计数；不删任何行。
- 本轮写表：`user`（临时用户 INSERT、手机号密文 UPDATE、`deleteTime` 逻辑删除）、`operation_log`（只增）、`notification`（全量测试增量，按区间+时间窗逻辑删除）、无其他业务表写入。
- 对账 SQL（清理后）：`SELECT COUNT(*) FROM user WHERE deleteTime IS NULL` 回基线（1）；`SELECT COUNT(*) FROM user WHERE userAccount LIKE 'sec10%' AND deleteTime IS NULL` = 0；`notification` 回 0；`userPhone LIKE 'v1:%'` 仅本轮加密临时行（清理后无未删临时行）；`operation_log` 只增；`SHOW CREATE TABLE user` 列为 `varchar(128)`。
- 清理：临时用户 `UPDATE user SET deleteTime=NOW() WHERE id IN (...) AND deleteTime IS NULL`（先 SELECT 计数、后残留 0）；测试通知 `UPDATE notification SET deleteTime=NOW() WHERE id BETWEEN ... AND ... AND createTime >= '...' AND deleteTime IS NULL`；Redis 精确 DEL 本轮 token/会话索引键；停 jar 确认 8101 无 LISTENING；备份与证据保留；不 `mvn clean`。

---

## 5. 测试与 HTTP 取证计划

- 新增测试：
  - `src/test/java/com/yupi/springbootinit/manager/PhoneCryptoManagerTest.java`（约 9 用例：回环与格式、随机 IV、长度≤128、存量明文透传、篡改报错、错误密钥报错、非法 Base64 报错、old-key 解密、prod 守卫矩阵与 dev 默认）。
  - `src/test/java/com/yupi/springbootinit/service/UserPhoneEncryptionIntegrationTest.java`（约 4 用例：落库密文/读取明文、更新重加密、SEC-01 视角与管理员读取、迁移 encrypt/rotate/decrypt）。
- 定向测试：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='PhoneCryptoManagerTest,UserPhoneEncryptionIntegrationTest,UserUpdateMyValidationTest,UserControllerSecurityTest'`（`target/sec10-targeted-test.log`）。
- 全量：`CASP_DB_PASSWORD=<本机> ./mvnw.cmd test > target/sec10-full-test.log 2>&1`（预期 0 Fail/0 Err，1 既有 skip，总数实测）。
- 打包：`./mvnw.cmd package -DskipTests > target/sec10-package.log 2>&1`。
- HTTP/守卫取证（`target/sec10-http/`）：
  - `T-SEC10-01`：dev jar 启动（无 `CASP_PHONE_KEY`，dev 默认 key）`Started` + 匿名/基线冒烟。
  - `T-SEC10-02`：临时用户注册/登录 → `/user/update/my` 写 `13912345678` → 原始 SQL 密文（`v1:`、长度 55、明文匹配 0）→ `/user/get/vo` 本人明文。
  - `T-SEC10-03`：第二临时用户查目标 `/user/get/vo` 手机号 null（SEC-01）；`operation_log` 请求参数打码 `139****5678`。
  - `T-SEC10-04`：管理员 `list/page/vo` 与 `/user/get` 返回解密明文（admin 种子口令若不可用则以集成测试为准并在 build 记录边界）。
  - `T-SEC10-05`：模拟存量明文 → 迁移模式 `encrypt` 启动记录处理条数 → raw DB 变 `v1:` → 接口回显明文。
  - `T-SEC10-06`：prod 守卫探针：缺 `CASP_PHONE_KEY` / 非法 key → rc≠0、无 Started、中文报错；合法 key → 通过守卫。
  - `T-SEC10-07`：清理与对账（临时用户逻辑删除、通知、Redis、端口、DB 基线）。
- 独立验算：用 `openssl`/Python 独立计算 AES-256-GCM 密文解码长度与格式（或校验 `v1:` Base64 解码为 39 字节、前缀 12B IV/16B tag）；SQL 验证 raw 列无明文；`git diff` 确认 `create_table.sql` 未动。

---

## 6. 风险与回滚

| 项 | 说明 | 回滚 |
| --- | --- | --- |
| DDL 不可逆（类型收窄） | 扩列 `varchar(20)→varchar(128)` 对存量数据安全；回滚 `varchar(128)→varchar(20)` 前必须确保数据已解密为明文，否则截断/报错 | 执行前 mysqldump 备份；回滚前先跑 `migration-mode=decrypt` 并验证无 `v1:%` 行，再执行 `rollback_20261224_user_phone_encrypt.sql` 或恢复备份 |
| 密钥丢失 | AES-GCM 无法解密丢失密钥的数据 | 生产密钥由 KMS/环境变量集中管理并纳入发布检查单；轮换期保留 `CASP_PHONE_KEY_OLD` 直至 `rotate` 完成并校验无旧密钥密文 |
| 新旧版本滚动兼容 | 新代码可读存量明文（无 `v1:` 透传），旧代码读密文会原样展示密文 | 发布顺序：备份→扩列→注入密钥→部署新包→迁移 `encrypt`→验证→清理旧版；回滚顺序：`decrypt`→部署旧包→按需收窄列 |
| 类型处理器影响既有查询 | TypeHandler 在 resultMap 生效，null 参数需 jdbcType；自定义 XML 需同步加 typeHandler/原始 SQL 隔离 | 保留 `UserMapper.xml` 原始映射用于迁移；全量测试含所有用户/活动/小程序用例回归；异常时回退到服务层显式加解密方案 |
| 测试污染与通知副作用 | 全量测试写通知/操作日志；当前库缺种子分类/活动 | 按 D-0 先恢复种子；通知按区间+时间窗逻辑删除；`operation_log` 只增；临时用户逻辑删除并复扫 |
| 迁移 runner 误触发 | 生产若误设 `migration-mode` 可能重写数据 | 默认 `none`；仅显式配置才执行；非法值 fail-fast；`rotate`/`decrypt` 均有幂等与日志条数可审计 |

---

## 7. 验收命令

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
MYSQL="/c/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe"
MYSQLDUMP="/c/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe"
# 1) 备份 → 执行增量 DDL → 校验列宽
"$MYSQLDUMP" --login-path=casp --single-transaction --routines --triggers casp_db > target/sec10-backup/casp_db-20261224-<time>.sql
"$MYSQL" --login-path=casp casp_db < sql/patch_20261224_user_phone_encrypt.sql
"$MYSQL" --login-path=casp casp_db -e "SHOW CREATE TABLE user\G"
# 2) 定向 → 全量 → 打包
CASP_DB_PASSWORD=<本机> ./mvnw.cmd test -Dtest='PhoneCryptoManagerTest,UserPhoneEncryptionIntegrationTest,UserUpdateMyValidationTest,UserControllerSecurityTest' > target/sec10-targeted-test.log 2>&1
CASP_DB_PASSWORD=<本机> ./mvnw.cmd test > target/sec10-full-test.log 2>&1
./mvnw.cmd package -DskipTests > target/sec10-package.log 2>&1
# 3) dev jar 启动 → T-SEC10-01..05；prod 守卫探针 → T-SEC10-06；清理对账 → T-SEC10-07
```

---

## 8. 交接（plan 预判）

- 下一项：漏洞清单 §2 无未关闭安全漏洞；发布前置仍为 FUNC-01～10（含生产注入 `CASP_PHONE_KEY`/`CASP_PHONE_KEY_OLD` 与备份/回填顺序）。
- 三件套：`./SEC-10-phone-encryption-09-30-44-plan.md` / `-task.md` / `-build.md`。
- 未 commit；工作区既有 `sql/create_table.sql` 改动保持原样。
