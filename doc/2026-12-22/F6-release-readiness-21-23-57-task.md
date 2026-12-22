# F6 上线准备 · 门禁 G-F6 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F6**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.8 §4 F6、§6.2、§6.3、§6.4、§7、§8、§10、§11；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `F6-release-readiness-21-23-57`（plan / task / build 共用，后续不换时间戳） |
| 落盘目录 | `doc/2026-12-22/` |
| 编写时间 | 2026-12-22 |
| 依据 | [F6 plan](./F6-release-readiness-21-23-57-plan.md)（用户已批准 D-0～D-10 默认口径） |
| 出口门禁 | **G-F6-1～G-F6-7**（见 plan §1.2） |
| 后端基线 | JDK 8 Corretto 8u514（`C:\Users\joel\.jdks\corretto-1.8.0_514`）· Spring Boot 2.7.2 · MP 3.5.2 · MySQL 8.0.46（3306，`--login-path=casp`）· Redis 5（6379，`C:\Users\joel\redis\bin`，**入口时未监听，T2 启动**）；jar 136,032,159 B（2026-12-18 14:04）；DB 活跃 user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426、operation_log=913 |
| 前端基线 | uni-app Vue3（Vite/CLI）· TS strict · 主包 11 页 + `pages-admin` 12 页 · `utils/export.ts` · `components/DateTimePicker.vue`；`.env.production` 为占位域名；`manifest.json:53` mp-weixin.appid = `wxb777aa786d0e9363`（三处一致） |
| 交付物 | 三件套 + `target/fx-http/F6-*` 证据 + `F6-release-checklist.md` + `F6-release-rollback-record.md`；build 后回写根 plan v3.9 与《前端开发文档》§4.9/§13/§14 |

> **批准口径锁定（D-0～D-10，后续实现不得悄悄改口径）**
> - **D-0**：首步 `mysqldump --login-path=casp` 备份到 `target/f6-backup/casp_db-pre-f6-<HH-mm-ss>.sql` 并校验（字节/SHA256/CREATE TABLE=9/Dump completed=1），**所有写库在备份完成后**；零 DDL、不执行 `sql/create_table.sql`、零物理 DELETE/TRUNCATE；夹具 `fx6`/`[FX6]` 前缀 + 时间戳，业务造数优先 API，账号初始密文等退化 SQL 先 SELECT 计数→带前缀/主键条件执行→阶段末逻辑删除并登记 DV-F6；清理只用带 `deleteTime IS NULL` + 前缀/主键条件的 `UPDATE ... SET deleteTime=NOW()`（先计数→影响行数→残留 0，物理行保留）；保留账号 id=1/2/4/5、种子活动/分类零触碰；`operation_log` 只增；不停 MySQL/Redis；Redis 逐键 `DEL`（禁 `FLUSHDB`）；凭据/token/口令/手机号/签到码/授权码明文不入证据/日志；不 `git commit`。
> - **D-1**：「P6」按根 plan 阶段序列解释为 **F6 上线准备**（全仓无 P6 定义）。
> - **D-2**：三件套 `doc/2026-12-22/F6-release-readiness-21-23-57-{plan,task,build}.md`；证据统一 `target/fx-http/F6-*`；交付物 `F6-release-checklist.md`（分端上线检查单）与 `F6-release-rollback-record.md`（发布与回滚记录）；编号 T-F6-xx / DV-F6-NN / EXT-F6-NN / BD-F6-NN。
> - **D-3**：小程序门禁分层判定——本地可证项（appid 三处一致、生产模板 https 非 localhost、手机号入口 `v-if=false` 隐藏、prod 守卫与 stub=false 装配、wx stub 契约回归）全部取证；平台/真机项登记 **EXT-F6-01～06**（appid 归属、三类 https 合法域名、隐私协议、真实凭据真实 code、getPhoneNumber 真机、openDocument 真机），不冒充；有外部证明/设备/凭据则按实测升级。
> - **D-4**：H5 路由保持 **hash**（无需 SPA fallback）；生产构建 + `.env.production.local` 临时本机覆盖（不提交、收尾删除）+ 本地静态服务根路径托管 + 浏览器 CDP 验证 hash 直达/刷新、token `localStorage` 持久化、不叠加 Cookie、CORS 预检/实际请求（任意 Origin 回显）、导出 Blob 捕获 + xlsx 独立解析（叠加 F4 落盘证据）；publicPath 采用域名根路径 `/`；生产域名/HTTPS/Nginx 登记 **EXT-F6-07**。
> - **D-5**：授权最小后端改动（yml/pom 零 diff）：`CosClientConfig` prod profile 下对 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET` 非空 fail-fast（不打印值，dev 行为不变）；`FileController` 用 `@Value("${casp.cos.host:https://yupi.icu}")`（env `CASP_COS_HOST` 覆盖）替换 `FileConstant.COS_HOST` 返回值，`FileConstant` 常量保留不动；knife4j 仅实测 basic auth 401/401/200 与缺 env 行为（若静默可用登记缺口，不擅自加守卫）；`/file/upload` 正向仅在用户提供仓库外临时真实 COS 凭据时执行，否则登记外部阻塞 **EXT-F6-08** 不冒充。
> - **D-6**：授权最小后端修复：`WxMiniAuthServiceImpl.bind` 在幂等返回之后、目标绑定冲突校验之前，若 `targetUserId != currentUserId` 且当前用户已绑定（`miniOpenId` 非空或 `studentNo` 非空）→ 抛 `WX_ACCOUNT_BOUND`(40334)，不软删原账号/不改绑（保留首次绑定、幂等、40336/40337、限流、事务与 Redis 迁移流程）；`UserController.getUserVOById` 补 `@AuthCheck`（仅登录）、`listUserVOByPage` 补 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`；补单测 + HTTP 负向/正向回归；OBS-F5-03/04/05 只记录不改。
> - **D-7**：后端若改动——打包前复制现 jar 到 `target/f6-backup/springboot-init-pre-f6.jar`；定向 `./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,UserServiceTest'` → 全量 `./mvnw.cmd test`（记录 surefire 汇总，Skipped 说明既有原因）→ `./mvnw.cmd package -DskipTests`（**不执行 `mvn clean`**）；新 jar 记字节/SHA256/时间。前端 `type-check`/`build:h5`/`build:mp-weixin` 全 EXIT=0；`process.env`/cookie/越界请求 0；generated SHA 与 F1 一致；受保护文件零改动；不引新依赖/测试框架；HTTP 回归 api-docs 业务 65/共 67、权限负向、stub 契约、上传、公开接口；H5 部署态模拟 + MP 模拟器关键页回归。
> - **D-8**：本机回滚演练——接口级（停候选 jar → 以 `CASP_WX_ENABLED=false` 重启 → Started + category `code=0` + 5 wx 40330 + api-docs 67 键）<60s；应用级（停候选 jar → 启 `target/r9-backup/springboot-init-r8.jar` → Started + api-docs 67 键 + category `code=0` → 停，8101 FREE）≤300s；prod-profile 临时进程 env 验证启动成功与守卫 fail-fast 矩阵（DB/checkin/stub/wx creds/COS[若 D-5]/knife4j 实测）；不做全库恢复演练、不做物理回滚；产出 `F6-release-rollback-record.md`。
> - **D-9**：build 启动阶段以 `/c/Users/joel/redis/bin/redis-server.exe`（`cwd=/c/Users/joel/redis`）后台启动 Redis 并记录 command id；启动后记录 DB2/DB1 DBSIZE 基线；遇 MISCONF 按既有 DV 运行时处理；**不停止** MySQL/Redis；清理根目录未跟踪 `c[x]`（0 B）与空目录 `9222/`、`9223/`、`9224/` 并登记 DV-F6，不触碰已跟踪 `dump.rdb`/源码；临时 `.env.production.local`、静态服务脚本/日志、token/口令/凭据文件收尾删除并复扫；自建进程/端口全部释放。
> - **D-10**：不做真实生产部署/域名/证书/Nginx/Docker 发布；不配置/不伪造微信公众平台与真机；不改表结构/DDL/`sql/`/`doc/2026_12_16/`/`pom.xml`/`application*.yml`；不重跑 `gen:api`、不改 `src/api/generated/**` 与受保护前端文件；不新增接口/错误码/页面；不做 OBS-F5-03/04/05 修复；不 `git commit`；Plan 阶段不写 task/build、不改代码。

---

## 0. 实施顺序

```
T1 基线快照 + Redis 启动 + 发布前备份（首步，写库前）
 → T2 后端最小改动（D-5/D-6 四文件 + 单测）+ 定向/全量测试 + 打包（不 clean）
 → T3 候选 jar 启动 + fx6 账号夹具 + wx stub 契约回归（含 bind 40334）
 → T4 小程序门禁本地核验（静态/构建产物/prod 守卫/默认 jar 40330）
 → T5 共用项：knife4j 鉴权 + prod 配置守卫矩阵 + CORS 取证
 → T6 H5 部署态模拟（临时 .env.production.local + build:h5 + 本地静态服务 + CDP：hash/localStorage/导出）
 → T7 /file/upload 正向（提供真实 COS 凭据）或 EXT-F6-08 外部阻塞登记
 → T8 回滚演练（接口级 <60s / 应用级 ≤300s）+ 发布与回滚记录
 → T9 前端回归与构建静态核对（type-check / build:h5+mp / scan / SHA / 受保护 diff / MP 模拟器关键页）
 → T10 清理对账（停全部自建进程 / fx6 逻辑删除 / 残留 0 / Redis DEL / 凭据复扫 / env-final）
 → T11 收尾交付（release-checklist + release-rollback-record + build.md + 勾选 task + 回写根 plan v3.9 + 前端开发文档 §4.9/§13/§14 + 中文汇报）
```

---

## 1. 任务清单（可勾选）

### T1 基线快照、Redis 启动与发布前备份（首步，任何写库前）

- [x] T-F6-00：记录基线到 `target/fx-http/F6-T00-baseline.txt`：`node -v`、`npm -v`、`git log --oneline -3`、`git status --short | wc -l`、`netstat -ano` 关键端口（8101/3306/33060/6379/5173/9420/9222/9223/9224）、`target/springboot-init-0.0.1-SNAPSHOT.jar` 与 `target/r9-backup/springboot-init-r8.jar` 字节/时间、DB 9 表活跃计数（`mysql --login-path=casp`）、`operation_log=913`、`target/fx-http` 300 文件（F5 61）、前端页面清单、`.env.*`/`manifest.json`（mp-weixin.appid 第 53 行）/`project.config.json`（第 22 行）现状、根目录 `c[x]` 与 `9222/9223/9224` 残留记录。

- [x] T-F6-01（**写库前首步**）：发布前备份到 `target/f6-backup/casp_db-pre-f6-<HH-mm-ss>.sql`：
  `mkdir -p target/f6-backup && mysqldump --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db > target/f6-backup/casp_db-pre-f6-<HH-mm-ss>.sql`
  记录字节数、SHA256、`grep -c "CREATE TABLE"`=9、`Dump completed`=1 到 `target/fx-http/F6-T07-backup.txt`；校验通过前不执行任何 INSERT/UPDATE（含 wx stub 创建用户）。

- [x] 启动本地 Redis（D-9）：在 `/c/Users/joel/redis` 工作目录后台启动 `/c/Users/joel/redis/bin/redis-server.exe`（记录 command id/PID，避免在仓库根生成 RDB）；`redis-cli.exe ping` 为 `PONG`；启动后记录 DB2（与 DB1 如涉及）`DBSIZE` 及键前缀分布到 `F6-T00-baseline.txt`（如遇 MISCONF 按既有 DV 运行时解除并登记 DV-F6）；**不停止** MySQL（3306）/Redis（6379）。

### T2 后端最小改动、测试与打包（D-5 / D-6）

- [x] `src/main/java/com/yupi/springbootinit/config/CosClientConfig.java`：`@Bean public COSClient cosClient(Environment environment)` 增加 `Environment` 参数；当 active profile 含 `prod` 且 `environment.getProperty("CASP_COS_ACCESS_KEY"/"CASP_COS_SECRET_KEY"/"CASP_COS_REGION"/"CASP_COS_BUCKET")` 任一为空白 → 抛 `IllegalStateException("生产环境必须配置 COS 环境变量 CASP_COS_ACCESS_KEY/CASP_COS_SECRET_KEY/CASP_COS_REGION/CASP_COS_BUCKET")`；不打印任何值；dev/test 启动行为不变（占位 `xxx` 仍可启动）；补中文 Javadoc（注明 F6 D-5、关闭 DV-R9-07）；不改 `application*.yml`。

- [x] `src/main/java/com/yupi/springbootinit/controller/FileController.java`：新增 `@Value("${casp.cos.host:https://yupi.icu}") private String cosHost;`（中文注释：env `CASP_COS_HOST` 覆盖，dev 默认 `https://yupi.icu`）；上传成功返回改为 `ResultUtils.success(cosHost + filepath)`；`FileConstant.COS_HOST` 常量保持原样不动；其余校验/异常/临时文件清理逻辑不改。

- [x] `src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java` `bind()`：在 `:203-206` 幂等返回之后、`:207-209` 目标已绑其他微信校验之前插入：
  若 `!currentUserId.equals(targetUserId)` 且（`StringUtils.isNotBlank(currentUser.getMiniOpenId())` 或 `StringUtils.isNotBlank(currentUser.getStudentNo())`）→ `throw new BusinessException(ErrorCode.WX_ACCOUNT_BOUND);`（40334）； 【受控偏离 · 以 DV-F6-03 为准】D-6 字面条件对微信登录自动创建的 wx_ 占位账号（miniOpenId=openId）同样成立会阻断首次绑定；实现细化为已绑学号或携带 openId 的非 wx_ 未绑学号临时账号才拒 40334，定向 14/14、全量 78（1 既有 skip）、stub 14 步全通过
  保持既有顺序与行为：开关/参数/当前用户解析/限流/目标唯一/口令校验/会话 openId/幂等返回/`40336`/`40334 unionId`/`mergeBind`/Redis 迁移不变；不修改 `mergeBind` 软删逻辑；补中文 Javadoc/注释说明 OBS-F5-02 修复语义。

- [x] `src/main/java/com/yupi/springbootinit/controller/UserController.java`：`getUserVOById`（`:211`）补 `@AuthCheck`（仅要求登录）；`listUserVOByPage`（`:243`）补 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`；不改方法体/响应结构；确认用户管理页（admin）调用兼容。

- [x] `src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java` 新增用例（如 `wt13_boundUserRejectsRebind`）：沿用既有 `createUserFixture`/`login`/`track`/`cleanup` 机制——创建两个未绑定学生夹具 A/B → wx 登录绑定 A 成功 → 再用 B 学号+密码调用 `bind` → 断言抛出 `ErrorCode.WX_ACCOUNT_BOUND`(40334)；断言 A `deleteTime IS NULL` 且 `miniOpenId` 仍为原 openid、B `miniOpenId IS NULL` 且活跃、token/session 仍指向 A；不引入物理删除/DDL；既有 wt1–wt12 不改语义。

- [x] 打包前保护：复制现 jar 到 `target/f6-backup/springboot-init-pre-f6.jar` 并记 SHA256 到 `F6-T02-backend-fix.txt`。

- [x] 定向测试：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514" && ./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,UserServiceTest' > target/f6-retest.log 2>&1; echo "EXIT=$?"` → 全绿（记录 surefire 汇总）。

- [x] 全量测试：`./mvnw.cmd test > target/f6-full-test.log 2>&1; echo "EXIT=$?"` → 0 Failures/0 Errors，记录 `Tests run/Failures/Errors/Skipped`（预期 77 + 新增；Skipped 说明既有 `CosManagerTest` 原因）；产出 `target/fx-http/F6-T08-mvn-test.log`（提取汇总行与分类计数）。

- [x] 打包：`./mvnw.cmd package -DskipTests > target/f6-package.log 2>&1; echo "EXIT=$?"`（**不执行 `mvn clean`**，保护 `target/fx-http`、`target/r9-http`、`target/r9-backup`、`target/f6-backup` 证据）→ 记录新 jar 字节/SHA256/时间与 `BUILD SUCCESS` 到 `F6-T02-backend-fix.txt` 与 `target/fx-http/F6-T08-package.log`。

- [x] 产出 `target/fx-http/F6-T02-backend-fix.txt`（改动文件行级 diff 摘要、行为说明、备份 jar/新 jar SHA256/字节、测试与打包结果）与 `target/fx-http/F6-T02-diff.txt`（`git diff --stat` 限定四文件 + 测试文件；不提交）。

### T3 候选 jar 启动、fx6 夹具与 wx stub 契约回归

- [x] 启动候选 jar（dev profile，`target/springboot-init-0.0.1-SNAPSHOT.jar`，后台，日志 `target/f6-app.log`，记录 command id/PID）：等待 `Started MainApplication`；核对 `GET /api/activityCategory/list` `code=0`、5 个 `/wx/mini/*` 返回 `40330`、`GET /api/v2/api-docs` 业务键 65 / 共 67（原始 JSON 存 `target/fx-http/F6-T08-api-docs.json`）。

- [x] 创建最小 fx6 账号夹具（备份校验通过后）：SQL `SELECT COUNT(*)` 前置 → INSERT `fx6adm1222`（admin）、`fx6stu1222`（user，含 studentNo）初始密文 `MD5(yupi+口令)`（口令仅内存/页面输入，不写命令/证据/脚本文件）；记录账号 id/账号名/影响行数到 `F6-T03-fixtures.txt` 与 `F6-T09-cleanup.txt` 前置计数；不触碰 id=1/2/4/5。

- [x] 取得 admin/student token（经登录接口，口令不入证据；只记账号 id、token 存在性与长度，临时 token 文件/响应收尾删除）；同 `fx6stu1222` 供后续 H5 导出、权限回归、上传使用。

- [x] 停默认 jar，以 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true` 启动同一候选 jar 跑 wx stub 契约（复用 F2/F5 `stub|openid||nonce` 格式），记录 `target/fx-http/F6-T03-wx-stub.txt`：
  login 新 openid → `needBind=true`；同 code 重放 `40331`；session；bind 错密 `40337`；bind `fx6stu1222` 成功；session `needBind=false`；同 openid 复登 `needBind=false`；**已绑定会话再 bind 另一学号（可采用不存在/其他未绑定学号，正确口令→需另一个 fx6 学生夹具或断言 40334 先于目标校验）→ `40334 WX_ACCOUNT_BOUND`，原绑定账号活跃、`miniOpenId` 未变**；openid002 bind 已绑学号 `40336`；phone stub `40331`；logout code=0；旧 token session `40100`；不误删任何账号（如创建 `fx6stu2` 作为第二目标则一并登记清理）。（实测补充：合法 stub-phone code → code=0 脱敏 138****1234；非法 code → 40331；两者均已取证）

- [x] 回归完成后停 stub jar，按需重新以默认 dev 参数启动候选 jar 供 T5/T6/T9 使用（记录 command id）；所有创建的用户/token 记录进清理清单。

### T4 小程序专属门禁本地核验（D-3，T-F6-03）

- [x] 产出 `target/fx-http/F6-T03-mp-gate.txt`：
  - appid：`manifest.json:53`、`project.config.json:22`、`unpackage/dist/dev/mp-weixin/project.config.json:22` 三处均为非空且同值 `wxb777aa786d0e9363`（顶层 `manifest.json:3` 说明为 5+App 字段）；登记 **EXT-F6-01**（归属正确性待账号方确认，不自行改 appid）；
  - 生产模板：`.env.production:2-3` 两键均 `https://` 且非 localhost/127.0.0.1（记录占位域名待替换 → **EXT-F6-02** 合法域名登记、**EXT-F6-07** 域名/HTTPS）；
  - 隐私协议：登记 **EXT-F6-03**；手机号入口隐藏：`src/pages/wx-login/index.vue:26` `v-if="false"` + `build:mp-weixin` 产物中手机号入口不渲染的静态核验（写入 `F6-T03-mp-build-scan.txt`）；
  - 验证后清理 `dist/build` 中临时产物判断以 F5 口径为准（构建产物可保留于 gitignored `dist/`，不改源码）；
  - 登记 **EXT-F6-04**（真实 appid/secret 注入与真实 code）、**EXT-F6-05**（getPhoneNumber 真机补测）、**EXT-F6-06**（真机 openDocument）；引用 F4/F5 模拟器落盘/openDocument 调用链证据。
- [x] 若用户在本轮提供真实 COS 凭据/真机或平台证明：按实测在对应条目升级记录（凭据仅进程 env 或仓库外临时文件，不落证据）；否则保持 EXT 登记，不冒充通过。

### T5 共用项：knife4j 鉴权、prod 守卫矩阵与 CORS 取证（D-5 / D-8）

- [x] 停默认 jar；以 prod profile + 临时进程环境变量启动候选 jar（仅命令进程 env，不写入任何文件/证据；值使用临时占位符）：`CASP_DB_URL=jdbc:mysql://localhost:3306/casp_db`、`CASP_DB_USERNAME=root`、`CASP_DB_PASSWORD=<本地 dev fallback 占位口令>`、`CASP_REDIS_DATABASE=2`（避免触碰用户 DB1，并在证据说明）、`CASP_CHECKIN_SECRET=<临时高熵占位>`、`CASP_KNIFE4J_USERNAME=<临时占位>`、`CASP_KNIFE4J_PASSWORD=<临时占位>`、`CASP_COS_ACCESS_KEY=<占位>`、`CASP_COS_SECRET_KEY=<占位>`、`CASP_COS_REGION=<占位>`、`CASP_COS_BUCKET=<占位>`、`WX_MINI_APPID=<占位>`、`WX_MINI_SECRET=<占位>`、`CASP_WX_ENABLED=true`；等待 `Started MainApplication`（记录日志 `target/f6-prod-guard-full.log`，仅保存 rc/Started 行，不含 env 值）。
- [x] knife4j 鉴权取证 `target/fx-http/F6-T05-knife4j.txt`：无 Authorization 访问 `/api/doc.html` 与 `/api/v2/api-docs` → 401；错误 Basic → 401；正确 Basic → 200/可访问（不输出口令）；停 prod 进程并确认 8101 FREE。
- [x] prod 守卫矩阵 `target/fx-http/F6-T08-prod-guards.txt`（逐项缺失/改值启动，日志 `target/f6-guard-*.log`，记录退出码/中文报错关键字/无 `Started`）：① 缺 `CASP_DB_URL`（或三变量任一）→ rc≠0 + `生产环境必须配置数据库环境变量`；② 缺 `CASP_CHECKIN_SECRET` → fail-fast（既有）；③ `CASP_WX_STUB_ENABLED=true` → fail-fast；④ `CASP_WX_ENABLED=true` 缺 appid/secret → fail-fast；⑤ 缺 COS 四变量任一 → fail-fast（D-5 新守卫，中文报错含 `COS`）；⑥ 缺 `CASP_KNIFE4J_USERNAME/PASSWORD` → **实测记录行为**（启动成功/失败/401 行为如实登记，若静默可用则写入 `EXT`/TD 与检查单缺口，不擅自加守卫）；每次失败后确认 8101 FAST-FREE。
- [x] dev 回归：以 dev profile 启动候选 jar，核对 `/api/activityCategory/list` `code=0`、`/wx/mini/*` 40330、匿名访问 `/api/user/get/vo` 与 `/api/user/list/page/vo` 均 `40100`（OBS-F5-01 修复）；记录到 `F6-T08-http.txt` 或 `F6-T05-knife4j.txt`。
- [x] CORS 取证 `target/fx-http/F6-T04-cors.txt`（dev 候选 jar 8101）：
  - `OPTIONS /api/user/login` + `Origin: https://campus.example.edu` + `Access-Control-Request-Method: POST` + `Access-Control-Request-Headers: content-type,x-login-token` → 记录状态与 `Access-Control-Allow-Origin`/`Access-Control-Allow-Credentials`/`Access-Control-Allow-Methods`；
  - 带同 Origin 的 `GET /api/activityCategory/list` → `code=0` 且 ACAO 回显；
  - 换另一 https Origin（如 `https://h5.example.org`）复核通配覆盖。

### T6 H5 端专项与部署态模拟（D-4，T-F6-04）

- [x] 生成临时 `caspUniapp/.env.production.local`（已被 `.gitignore` 的 `.env*.local` 忽略，收尾删除）：`VITE_API_BASE_URL_H5=http://localhost:8101/api`、`VITE_API_BASE_URL_MP=http://localhost:8101/api`；执行 `cd caspUniapp && npm run build:h5 > ../target/fx-http/F6-T08-build-h5-prod.log 2>&1; echo "EXIT=$?"` → EXIT=0；记录产物文件数/字节（`dist/build/h5`）。
- [x] 启动本地静态服务（临时 Node http 脚本放系统 Temp，仅托管 `caspUniapp/dist/build/h5` 根路径 `/`，不代理 API，监听临时端口如 4180，后台记录 command id）；`curl.exe` 验证根路径返回 `index.html`、`/assets/*` 可访问。
- [x] headless Chrome（临时 profile 放 Temp）CDP 访问 `http://localhost:4180/#/pages/...`，产出 `target/fx-http/F6-T04-h5-gate.txt`：
  - hash 路由：直达 `/#/pages/activity/index` 与 `/#/pages/login/index` 可加载；刷新后仍能加载（hash 不需 fallback，记录 URL 与刷新结果）；
  - 登录态：经页面登录或写入既有 token（fx6 账号/口令仅内存输入，不写文件）后 `localStorage` 存在 `casp_login_token` 键（只记键存在与长度，不写值）→ 刷新页面仍保持登录（进入活动/我的页面不跳登录）；不启用 Cookie 叠加，确认请求主链仅 `X-Login-Token`（记录请求未依赖 `document.cookie`/`JSESSIONID`）；
  - 关键页渲染：活动列表/详情、我的报名、通知、我的、登录、管理端工作台（admin 登录，fx6adm）/活动管理/用户管理（验证 `/user/list/page/vo` admin 正向）等关键页无白屏/报错；
- [x] 导出取证 `target/fx-http/F6-T04-h5-export.txt`：admin 登录部署态页面 → 报名/学分导出入口点击（如无 fx6 报名数据则先按 D-0 用 API 造最小 fx6 活动+报名夹具并记录，或复用其他可达导出入口；优先零业务夹具：若导出空数据也可产出 xlsx 则验证文件结构，需在证据说明数据为空）→ 锚点/Blob 钩子捕获 `export.ts` 产出字节、文件名、MIME，落盘 `target/fx-http/F6-T04-h5-export.xlsx`（PK 魔数），用 `unzip -l` + 解析 `xl/sharedStrings.xml`/`xl/worksheets/sheet1.xml` 独立验证；叠加 F4 `F4-T06-export-h5.txt` 真实下载证据；若本机 Chrome 仍 canceled 则按 BD-F5-05 说明，不冒充。

### T7 `/file/upload` 正向或外部阻塞登记（D-5 d，T-F6-06）

- [x] 若用户提供真实 COS 凭据（仓库外临时文件注入进程 env，不打印、不落盘）：停 dev jar → 以进程 env（`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET` + `CASP_COS_HOST` 如提供）启动候选 jar → 用 fx6stu token 执行 `POST /api/file/upload`（multipart：`file` 小 png/jpg ≤1M、`biz=user_avatar`）→ 记录返回 `code`、URL 结构（脱敏只留 host/path 模式）、`curl.exe -I`/下载验证可达（200，字节/类型）；复核匿名 `40100`、非法 biz `40000`、超 1M/非法后缀 `40000`（如适用）；证据 `target/fx-http/F6-T06-upload.txt`；随后删除临时凭据文件并复扫。
- [x] 若未提供真实 COS 凭据：以 dev 候选 jar 复核 `POST /api/file/upload`（合法文件）仍返回 `50000`、匿名 `40100`、非法 biz `40000`，记录 `target/fx-http/F6-T06-upload.txt` 并明确标注 **EXT-F6-08（外部凭据阻塞：COS 凭据未注入，`/file/upload` 正向未执行，不冒充通过）**，同步写入 `F6-release-checklist.md` 上线硬前置。

### T8 回滚演练与发布/回滚记录（D-8，T-F6-07）

- [x] 接口级回滚 `target/fx-http/F6-T07-rollback.txt`（日志 `target/f6-rollback-interface.log`）：记录停旧开始 epoch/时间 → 停 dev 候选 jar（8101 FREE）→ 以 `CASP_WX_ENABLED=false` 启动候选 jar → 轮询 `Started` + `GET /api/activityCategory/list` `code=0` + 5 个 `/wx/mini/*` 全 `40330` + api-docs 67 键 → 记录通过时刻与 `elapsed_seconds`（阈值 <60s）→ 停进程。
- [x] 应用级回滚 `F6-T07-rollback.txt`（日志 `target/f6-rollback-app.log`）：停候选 jar → 启动 `target/r9-backup/springboot-init-r8.jar` → `Started` + api-docs 业务 65/共 67 + category `code=0` → 记录 `elapsed_seconds`（阈值 ≤300s）→ 停进程确认 8101 无 LISTENING。
- [x] 产出 `target/fx-http/F6-release-rollback-record.md`：演练时间/动作/结果/耗时/阈值/证据链接、发布前备份信息（引用 `F6-T07-backup.txt`）、发布步骤检查清单（沿用 R9 §14：冻结备份→env 检查→停旧→启新→健康检查→观察收尾）、回滚后检查表、未重放边界（不做全库恢复演练）。
- [x] 演练后核对 DB 活跃计数无漂移（`SELECT` 快照写入 `F6-T09-reconcile.txt` 预备；`operation_log` 若有增量如实记录）。

### T9 前端回归与构建静态核对（D-7，T-F6-08）

- [x] 恢复候选 jar 为 dev 默认启动（8101）；执行权限/接口回归 `target/fx-http/F6-T08-http.txt`：
  - api-docs 键数 65 业务/共 67（`F6-T08-api-docs.json`）；
  - 匿名：`GET /api/user/get/vo`、`POST /api/user/list/page/vo` 均 `40100`；`GET /api/user/get/login` `40100`；`GET /api/activityCategory/list` `code=0`；
  - 学生（fx6stu）：`GET /api/user/get/vo?id=<fx6adm id>` 仍 `code=0`（登录即可，脱敏无口令）或 `list/page/vo` → `40101`；admin（fx6adm）：`POST /api/user/list/page/vo` `code=0`、`GET /api/user/get/vo?id=` `code=0`；
  - 5 个 `/wx/mini/*` 默认 `40330`；`/file/upload` 按 T7 口径；上传匿名 `40100` 等；
  - 关键业务冒烟：活动列表/详情 `code=0`、学生我的报名 `code=0` 等（不重跑全量 65 端点）。
- [x] 前端静态与构建：`cd caspUniapp` → `npm run type-check > ../target/fx-http/F6-T08-type-check.log 2>&1; echo "EXIT=$?"`（0 error）；`npm run build:mp-weixin > ../target/fx-http/F6-T08-build-mp.log 2>&1; echo "EXIT=$?"`（EXIT=0，记录文件数/字节）；`build:h5` 以 `.env.production`（无 local 覆盖，恢复正式占位状态后）重跑并记录 `F6-T08-build-h5.log`（EXIT=0，66 文件量级核对）；`process.env`/`document.cookie`/`JSESSIONID`/越界 `uni.request`/`uni.uploadFile` 扫描 0 → `F6-T08-scan.txt`；`src/api/generated` 逐文件 SHA256 对比 F1 基线（差异 0）→ `F6-T08-generated-sha.txt`；受保护文件（`src/api/**`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、`pages/login`、`pages/wx-login`、`pages/index`）`git diff --stat` 为空 → `F6-T08-protected-diff.txt`。
- [x] MP 模拟器关键页回归（如环境可用；复用 F4/F5 临时方式，automator 依赖放 Temp 不进入工程依赖）：登录页/活动列表/管理端工作台/导出调用链（`openDocument` 调用记录，不宣称真机）→ `target/fx-http/F6-T08-mp-regress.txt`（如需截图 `F6-T08-mp-*.png`）；如模拟器环境不可用则如实登记 BD-F6 边界，不冒充。
- [x] 小程序构建产物静态核验：`dist/build/mp-weixin` 中 `project.config.json` appid 与 manifest 一致、分包 12 页存在、手机号入口未渲染 → 写入 `F6-T03-mp-build-scan.txt`。

### T10 清理、对账与凭据复扫（D-0 / D-9，T-F6-09/10）

- [x] 停止全部自建进程：候选 jar / stub jar / prod 守卫进程 / 回滚 jar / 本地静态服务 / 浏览器 / 模拟器；确认 8101 与临时静态端口无 LISTENING；MySQL 3306/33060 与 Redis 6379 存活。
- [x] fx6 逻辑删除（先同条件 SELECT 计数 → 带 `deleteTime IS NULL` + fx6 前缀/主键条件 → `UPDATE ... SET deleteTime=NOW()` → 记录影响行数）：按依赖逆序 notification → feedback → credit → checkin → signup → activity → category → user（`fx6%` 账号与 `miniOpenId LIKE 'fx6%'` 用户）；记录每表计数/影响行数到 `target/fx-http/F6-T09-cleanup.txt`；物理行保留；零 DDL/零物理删除。
- [x] 残留扫描 Q2（相关标量子查询防扇出）全 0；对账 Q1（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、Q3 保留账号 4 行活跃、Q4 种子活动 2/分类 5、Q5 operation_log 只增（入口 913 → 终态记录）、Q6 fx6 用户终态 → `target/fx-http/F6-T09-reconcile.txt`。
- [x] Redis 清理 `target/fx-http/F6-T09-redis.txt`：列出本轮 fx6/测试相关键（`casp:auth:token:*`、`casp:wx:sess:*`、`casp:wx:bind:*` 等，仅删本轮产生或明确测试登录键，保留既有非测试键），逐键显式 `DEL`（禁 `FLUSHDB`），记录 DBSIZE 前后与删除键数。
- [x] 凭据与工作区清理 `target/fx-http/F6-T09-cred-scan.txt`、`F6-T09-env-final.txt`：DeleteFile 删除 `.env.production.local`、临时 token/口令/登录响应/凭据文件、临时静态服务脚本、Chrome profile、临时日志；删除未跟踪 `c[x]` 与空目录 `9222/`、`9223/`、`9224/`（登记 DV-F6）；复扫 `target/` 与工作区 token/口令/secret/手机号/签到码字面值残留 0；确认 `git status --short` 仅预期变更（源码改动四文件 + 测试 + doc）；未 commit。

### T11 交付物、收尾文档与根 plan 回写（T-F6-11）

- [x] 写 `target/fx-http/F6-release-checklist.md`（分端上线检查单）：小程序端 §6.3 六项（本地项状态/证据 + EXT-F6-01～06 外部前置）、H5 端 §6.4 五项（hash/localStorage/无 Cookie/CORS/publicPath 根路径/导出 + EXT-F6-07）、共用项（生产 env 全表、缺失 fail-fast 矩阵含 COS/knife4j 实测、`CASP_COS_HOST`、禁止 stub、日志脱敏）、EXT-F6-01～08 清单与阻塞判定、OBS-F5-03/04/05 已知行为、回滚后检查表、签署栏（留空）。
- [x] 写 `doc/2026-12-22/F6-release-readiness-21-23-57-build.md`（§0 门禁对照表 G-F6-1～7 含条件/外部阻塞标注、§1 交付物清单、§2 构建与自动化测试、§3 环境与夹具、§4 T-F6 取证结果、§5 独立验算、§6 对账、§7 清理记录、§8 合规检索、§9 DV-F6/EXT-F6/BD-F6 与凭据清理、§10 后续发布交接、§11 证据索引）。
- [x] 勾选本 task 文件全部条目（受控偏离在原行追加标注，不删改原条目；行内说明文字中的 `[ ]` 除外）；自检无遗漏未完成复选框。
- [x] 回写根 `plan.md` v3.8→**v3.9**（编辑前重新完整 Read）：表头（版本/前端基线/当前阶段 F6 完成+下一步）、§2.2（OBS-F5-01/02 状态订正）、§2.3（前端现状行、appid 事实订正、MP 真机/导出/生产域名状态）、§2.4（F6 终态/外部前置）、§4 F6 执行注记、§6.2/§6.3/§6.4 复选框状态（本地项勾选、外部项不勾并标注 EXT）、§7 风险表（OBS-F5-02/01 处置、DV-R9-07 COS fail-fast 关闭、EXT 前置）、§8.1（DV-R9-07 状态、COS 正向/域名/隐私协议外部项）、§10 进度看板 F6 行、§11 下一步、§12 新增 v3.9 变更行。
- [x] 回写《前端开发文档》§4.9（F6 上线准备口径）、§13（已知边界与待办：OBS-F5-01/02 已修复、COS fail-fast 已加、appid/域名/隐私协议/真机 EXT、knife4j 实测结论）、§14（证据索引）。
- [x] 中文汇报：门禁结论表（含条件/外部阻塞）、接口/测试计数、三件套与交付物 `computer://` 链接、关键代码与日志 `file:///` 链接、DV/EXT/BD 摘要、数据与环境终态、未 commit 声明。
