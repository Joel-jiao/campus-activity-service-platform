# F6 上线准备与门禁 G-F6 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F6**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.8 §4 F6、§6.2、§6.3、§6.4、§7、§8、§10、§11；交付规程 `.trae/skills/casp-stage-workflow`；[R9 build §13/§14](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R9-delivery-11-24-30-build.md) 发布与回滚手册） |
| 主题前缀 | `F6-release-readiness-21-23-57`（plan / task / build 共用，后续不换时间戳） |
| 落盘目录 | `doc/2026-12-22/`（连字符日期；`doc/2026_12_16/` 为历史归档，不再新增） |
| 编写时间 | 2026-12-22 21-23-57（Git Bash `date "+%H-%M-%S"`） |
| 入口条件 | F5 已完成（根 plan v3.8；G-F5-1～6 全部达成；65 端点矩阵 PASS 59/BOUNDARY 6/FAIL 0；F5 零源码改动）。实测：HEAD `98bf277`、`git status --short` 90 行；8101/5173/9420/9222/9223/9224 未监听；MySQL 3306/33060（PID 9140）存活；**Redis 6379 未监听（`redis-cli ping` 连接失败）**；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B（2026-12-18 14:04）；回滚备份 `target/r9-backup/springboot-init-r8.jar` 136,030,416 B；DB 活跃基线 user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426，`operation_log=913`；Node v24.23.0 / npm 11.21.3；`target/fx-http/` 300 文件（F5 61 文件） |
| 出口门禁 | **G-F6-1～G-F6-7**（根 plan §4 F6 五条 + §6.3/§6.4 分端门禁 + 构建/清理，见 §1.2） |
| 本轮交付 | **仅本 plan 文档**；用户批准 D-0～D-9 默认口径后才写同前缀 task 并进入 build；本轮不改代码、不启动服务、不写库、不装依赖、不回写根 plan（回写为 build 完成后强制动作：根 plan v3.8 → v3.9、《前端开发文档》§4.9/§13/§14） |
| 上游交接 | [F5 build §10](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F5-smoke-regression-11-13-08-build.md) · [F5 plan §8](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F5-smoke-regression-11-13-08-plan.md) · [F4 build §10](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F4-admin-portal-10-24-05-build.md) · [前端开发文档 §13/§14](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) · [R9 build §13/§14/§15](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/R9-delivery-11-24-30-build.md) |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实/冲突（当轮实测，带依据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全、发布前备份与测试数据隔离 | 根 plan §8.4 红线；项目约束要求交付/上线阶段执行前必须先 `mysqldump` 备份到独立目录；当前 DB 活跃基线 user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426、`operation_log=913`；保留账号 id=1/2/4/5 不得修改 | **首步** `mysqldump --login-path=casp` 备份到独立目录 `target/f6-backup/casp_db-pre-f6-<HH-mm-ss>.sql`，记录字节数/SHA256/`CREATE TABLE`=9/`Dump completed`=1，**所有写库操作必须在备份完成并校验后执行**；零 DDL、不执行 `sql/create_table.sql`、零物理 `DELETE/TRUNCATE`；夹具统一 `fx6`/`[FX6]` 前缀 + 时间戳，业务造数优先 API，账号初始密文等退化 SQL 先 SELECT 计数→带前缀/主键条件执行→阶段末逻辑删除（登记 DV-F6）；清理只走带 `deleteTime IS NULL` + 前缀/主键条件的 `UPDATE ... SET deleteTime=NOW()`，先计数→影响行数→残留扫描 0，物理行保留；保留账号/种子数据零触碰；`operation_log` 只增；不停 MySQL/Redis；Redis 键逐个显式 `DEL`（禁止 `FLUSHDB`）；凭据/token/口令/手机号/签到码/授权码明文不入证据/日志；不 `git commit` |
| **D-1** | 阶段名称口径（用户输入「P6」） | 根 plan 阶段序列为 **F0–F6**，F6 为当前唯一未启动阶段（§10 看板「F6 上线准备｜待启动」L417；§11 第 7 条 L429）；全仓检索 `P6` 0 命中 | 本轮按 **F6 上线准备**执行；若用户「P6」另有所指，请在批准本 plan 时指出 |
| **D-2** | 证据目录、交付物与命名口径 | 根 plan §5.6 要求证据统一 `target/fx-http/`；F4/F5 证据均为 `target/fx-http/F4-*`（88）/`F5-*`（61）；F6 交付物为「分端上线检查单、发布与回滚记录」（根 plan §4 F6 L213） | 三件套 `doc/2026-12-22/F6-release-readiness-21-23-57-{plan,task,build}.md`；证据统一 `target/fx-http/F6-*`；新增交付物 `F6-release-checklist.md`（分端上线检查单）与 `F6-release-rollback-record.md`（发布与回滚记录）；编号：任务内 T-F6-xx、偏差 `DV-F6-NN`、外部前置 `EXT-F6-NN`、环境边界 `BD-F6-NN`；证据只留脱敏摘要/关键响应，含 token/口令/手机号/签到码/授权码的临时文件收尾删除并复扫 |
| **D-3** | 小程序专属门禁（§6.3）本地可证项与外部前置边界 | ① `caspUniapp/src/manifest.json:53` `mp-weixin.appid = wxb777aa786d0e9363`（非空），`project.config.json:22` 与 `unpackage/dist/dev/mp-weixin/project.config.json:22` 同值，三处一致（顶层 `manifest.json:3` `appid=""` 为 5+App 字段，不适用于小程序）；② `.env.production:2-3` 仍是占位 `https://<待定域名>/api`；③ 手机号入口已隐藏（`src/pages/wx-login/index.vue:26` `v-if="false"`）；④ 仓库无法访问微信公众平台（合法域名/隐私协议）、无真机、无真实 `WX_MINI_SECRET`；R9 曾用真实凭据完成真实 code 登录（TD-21 关闭），但真实值不在仓库；⑤ 根 plan §6.3 L301-308 六项含平台/真机项 | **分两层判定，不冒充**：本地可证项全部取证——appid 非空且三处一致（**归属正确性**待账号方确认，列 EXT-F6-01）、生产配置模板为 https 且非 localhost、手机号入口隐藏（源码+构建产物静态核验）、prod 守卫（`CASP_WX_ENABLED=true` 缺 appid/secret fail-fast、`CASP_WX_STUB_ENABLED=true` fail-fast、stub=false 正常装配且日志仅布尔）、wx stub 契约回归（含 D-6 新 bind 语义）；平台/真机项登记 **EXT-F6-01～06**（appid 归属、request/uploadFile/downloadFile 三类 https 合法域名登记、隐私协议发布、真实凭据注入后真实 code 联调、getPhoneNumber 真机、导出 `openDocument` 真机），写入上线检查单，**G-F6-1 记为「本地项达成 + 外部前置待账号方/真机」**；若 build 期用户提供真机/平台证明/外部凭据，则按实测结果升级状态 |
| **D-4** | H5 端专项（§6.4）与部署态模拟口径 | ① 路由为 **hash**：F5 证据 `target/fx-http/F5-T04-h5-smoke.txt` href 形如 `/?_t=...#/pages/activity/index`，`manifest.json` 无 `h5.router` history 配置；② token 存 `uni.setStorageSync`（`src/api/token.ts:10`），H5 运行时即 `localStorage`；③ CORS `allowedOriginPatterns("*")` + `allowCredentials(true)`（`CorsConfig.java:28-30`）；④ H5 构建产物引用 `/assets/...`（`caspUniapp/dist/build/h5/index.html`），即根路径 publicPath `/`；⑤ `.env.production` 生产域名为占位；⑥ F4 已验 H5 下载落盘 `activity-sign-up-804.xlsx`（3,977 B、PK、xlsx 可解析，`F4-T06-export-h5.txt`），F5 本机 Chrome 157 对 blob 下载落盘 canceled（BD-F5-05，以 Blob 字节捕获 + xlsx 解析覆盖） | ① 路由保持 hash，**无需 SPA fallback**（检查单注明：若未来切 history 须配 Nginx `try_files`/后端 fallback）；② 以**生产构建 + 本地部署态模拟**验证：`npm run build:h5`（用临时 `caspUniapp/.env.production.local` 覆盖为本机 API，文件不提交、收尾删除）+ 本地静态服务（Node 内置 http，根路径托管 `dist/build/h5`，临时脚本放系统 Temp/`target` 外，收尾删除）→ 浏览器 hash 直达/刷新、登录态写入 `localStorage` 后刷新保持（只看存在性与长度，不落 token 字面值）；③ 不叠加 Cookie 通道（沿用 F2 双端统一 token 口径；验证仅 token 主链路正常、`document.cookie`/`JSESSIONID` 不参与）；④ CORS 以 `Origin: https://campus.example.edu` 的 `OPTIONS` 预检与带 Origin 实际请求本机取证（`Access-Control-Allow-Origin` 回显 + `Allow-Credentials: true`）；⑤ 静态资源采用**域名根路径 `/` 部署**（不做 CDN/子路径；检查单注明若需子路径/CDN 须改 publicPath/base 并回归）；⑥ 导出用生产构建捕获 `export.ts` 产出的 Blob 字节+文件名并做独立 xlsx 解析，叠加 F4 真实下载落盘证据；真实生产域名/HTTPS/证书/Nginx 部署登记 **EXT-F6-07**（账号方/运维），写入检查单 |
| **D-5** | 共用项：knife4j 鉴权、COS 注入与 `/file/upload` 正向（**是否授权最小后端配置改动**） | ① `application-prod.yml:31-36` COS 4 个 env 无默认，`:38-42` knife4j basic username/password 走 env，`:45-47` checkin secret；② `WxMiniConfig.java:40-54` 仅对 prod 的 DB 三变量、stub、wx appid/secret 做启动期 fail-fast，**COS 与 knife4j 无启动校验**（DV-R9-07 遗留、前端开发文档 §13.2）；③ `CosClientConfig.java:45` 直接 `new COSClient`，无校验；④ `FileController.java:73` 返回 `FileConstant.COS_HOST + filepath`，`FileConstant.java:15` 硬编码占位 `https://yupi.icu`；⑤ 当前无真实 COS 凭据，`/file/upload` 仅 `50000` 边界（F5 行 65） | 默认 **方案 A（授权最小后端改动，yml/pom 零 diff）**：(a) `CosClientConfig` 在 `prod` profile 下对 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET` 做非空 fail-fast（对齐 `WxMiniConfig` 守卫，抛中文异常且不打印值；dev 占位启动行为不变）；(b) COS 访问域名环境变量化：`FileController` 用 `@Value("${casp.cos.host:https://yupi.icu}")`（env `CASP_COS_HOST` 覆盖；dev 默认值保持原行为），返回值改为 `<host> + filepath`；(c) knife4j：以临时 env 启动 prod profile 验证 basic auth（无凭据 401/中文错凭据 401/正确凭据 200 或文档可访问），并**实测**缺失 `CASP_KNIFE4J_USERNAME/PASSWORD` 时的真实行为——若静默启动/空口令可用，登记为需评审缺口（EXT/TD）不在本轮擅自加守卫；(d) `/file/upload` 正向：**若 build 期用户提供真实 COS 凭据（仓库外临时文件注入进程 env，不打印、不落盘、收尾删除并复扫）** 则注入后执行 `biz=user_avatar` 正向上传，校验返回 `CASP_COS_HOST` URL 与可达性（`curl -I`/下载 200）；若未提供，G-F6-4 记为**外部凭据阻塞边界 EXT-F6-08**（不冒充通过），上线检查单列为发布硬前置。**若不同意改后端，请批准时选方案 B**（不改后端，仅检查单列 COS env/`CASP_COS_HOST` 替换与正向验收前置） |
| **D-6** | 后端高危观察项最小修复授权（OBS-F5-02 / OBS-F5-01）与低危处置 | ① **OBS-F5-02（高，安全/数据丢失）**：`WxMiniAuthServiceImpl.java:152-231 bind()` 中，已绑定用户（原学生账号）携同一 openid 再 bind 另一学号时，`mergeBind`（`:416-445`，尤其 `:419-431`）把当前用户（原绑定账号）置 `deleteTime` 软删并把 openid 改绑目标；F5 实测 `code=0`，预期拒绝 `40334 WX_ACCOUNT_BOUND`；F5 build §10 要求 F6 前评审修复；② **OBS-F5-01（高，安全）**：`UserController.java:211-216 /get/vo`、`:243-258 /list/page/vo` 缺 `@AuthCheck`，F5 实测匿名/学生 `code=0`；`AuthInterceptor.java:40-50` 表明空 `mustRole` 的 `@AuthCheck` 仍强制登录（`getLoginUser`→40100）；前端开发文档 §5.1 口径 `/user/get/vo` 为「登录」、`/user/list/page/vo` 为管理端用户列表（与 `/user/list/page:225-227` 同为 admin）；前端无页面直调 `/user/get/vo`，用户管理页走 `/user/list/page/vo`（admin）；③ OBS-F5-03/04/05 为低危语义/错误码观察（并发签到 CAS `40315`、images 数组 `50000`、通知空内容 `code=0`/非法分类 `40400`），前端均已规避 | 默认 **最小修复 OBS-F5-02 + OBS-F5-01**：(a) bind 在解析 currentUser 后增加「已绑定即拒绝」门禁——当前用户已绑定（`miniOpenId` 非空且与当前微信会话 openId 一致，或已有学生身份）且目标 `targetUserId != currentUserId` 时抛 `BusinessException(ErrorCode.WX_ACCOUNT_BOUND)`（40334），**不得软删原账号/改绑**；保留首次绑定（微信临时用户 `miniOpenId` 为空）、同微信同账号幂等返回、`40336/40337`、失败次数限流与事务提交流程不变；补单测覆盖「已绑定再 bind 另一学号被拒 + 原账号未软删 + openid 未变」，并回归 wx stub 契约（原步骤 11 由 `code=0` 变为 `40334`）；(b) `/user/get/vo` 补 `@AuthCheck`（仅登录），`/user/list/page/vo` 补 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`；HTTP 负向取证：匿名两接口均 `40100`、学生调 `/user/list/page/vo` `40101`、学生调 `/user/get/vo` 正向（登录即可）、admin `code=0`；(c) OBS-F5-03/04/05 只在检查单与 build 记录，不改；**若不同意改后端，请批准时指出**（则高危项保持 OPEN 并在检查单标注发布阻断建议）。后端改动需重跑定向/全量测试与 `package`（见 D-7） |
| **D-7** | 构建、自动化测试与发布候选回归口径 | 前端 F5 基线：type-check EXIT=0、build:h5 66 文件/433,742 B、build:mp-weixin 125 文件/225,175 B；后端 R9 全量测试 77 个（76 执行 + 1 既有 skip `CosManagerTest` 原因）；jar 不可被 `mvn clean` 清掉证据（护栏教训）；受保护前端文件清单（`src/api/**`、generated、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录/探针页） | 若 D-5/D-6 获准改后端：先 `export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"`；**打包前**把现 jar 复制到 `target/f6-backup/springboot-init-pre-f6.jar` 并记 SHA256；定向 `./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,UserServiceTest'` → 全量 `./mvnw.cmd test`（记录 surefire `Tests run/Failures/Errors/Skipped`，预期 77 + 新增）→ `./mvnw.cmd package -DskipTests`（**不执行 `mvn clean`**；若被迫误触发则登记 DV 并从备份恢复 target 证据）；新 jar 记录字节数/SHA256/时间。若未改后端：沿用现 jar（136,032,159 B，2026-12-18 14:04）为发布候选，不重打包。前端：`npm run type-check`/`build:h5`/`build:mp-weixin` 全 EXIT=0；`process.env`/cookie/越界请求扫描 0；generated 逐文件 SHA256 与 F1 基线一致；受保护文件 `git diff --stat` 为空；不引入新依赖/测试框架。HTTP 回归：`/api/v2/api-docs` 业务键 65（共 67）；匿名 `40100`/越权 `40101`/公开接口 `code=0`；wx stub 契约（含新 bind 拒绝）；`/file/upload`（正向或 `50000` 边界）；H5 部署态模拟关键页 + 导出 Blob 捕获；MP 模拟器关键页回归（登录/活动/管理端工作台/导出调用链） |
| **D-8** | 发布与回滚演练口径 | 根 plan §4 F6 要求回滚演练达标（接口级 <60s、应用级 ≤300s）；R9 build §14/§15 已有发布/回滚步骤与演练先例（接口级 9.08s、应用级 8.29s）；本机保留 `target/r9-backup/springboot-init-r8.jar`；备份命令同 R9 §14.1 | 沿用 R9 §14 步骤并在本机演练：**接口级回滚**：启动发布候选 jar → 记录 Started → 停进程 → 以 `CASP_WX_ENABLED=false` 重启候选 jar → `Started` + `GET /api/activityCategory/list` `code=0` + 5 个 `/wx/mini/*` 全 `40330` + api-docs 67 键；计时自停旧进程至健康检查通过，阈值 **<60s**；**应用级回滚**：停候选 jar → 启动 `target/r9-backup/springboot-init-r8.jar` → `Started` + api-docs 67 键 + category `code=0` → 停进程确认 8101 FREE，阈值 **≤300s**；**prod 配置守卫本地验证**：以临时进程 env 启动 prod profile（本地 DB/Redis + 临时 knife4j/checkin/COS/wx 占位值，不落盘、不写证据），成功起停一次，再分别缺失 DB/DB变量、`CASP_CHECKIN_SECRET`、`CASP_WX_STUB_ENABLED=true`、wx enabled 缺凭据、COS 四变量（若 D-5(a) 获准）验证 fail-fast，knife4j 实测结果如实记录；**不做全库恢复演练**（沿用 R9 边界）、不做物理回滚；产出 `F6-release-rollback-record.md` 与 `F6-release-checklist.md` |
| **D-9** | 环境、工作区残留与收尾口径 | ① Redis 6379 当前未监听（`redis-cli ping` 失败），F5 终态 Redis DB2=0；本机 Redis 位于 `/c/Users/joel/redis/bin/`；② 仓库根存在未跟踪 0 字节误建文件 `c[x]`（12-22 11:23）与空目录 `9222/`、`9223/`、`9224/`（F5 自动化残留）；③ 根 `dump.rdb` 为已跟踪基线文件（不动）；④ 8101/5173/9420/9222 等端口当前无监听 | build 启动阶段以 `/c/Users/joel/redis/bin/redis-server.exe`（`cwd=/c/Users/joel/redis`，避免在仓库根生成 RDB）后台启动并记录 command id；启动后记录 DB2/DB1 基线（F5 终态 DB2=0）；若遇 MISCONF 按既有 DV 口径运行时处理；**不停止** MySQL/Redis，收尾保持 3306/6379 存活；清理 `c[x]` 与 3 个空目录并登记 DV-F6（不触碰已跟踪 `dump.rdb`、源码、`unpackage/`、`doc/`）；临时 `.env.production.local`、静态服务脚本/日志、token/口令/凭据文件收尾删除并复扫；自建 jar/静态服务/浏览器/模拟器进程全部停止，8101/静态服务端口释放 |
| **D-10** | 不做范围（防蔓延） | 根 plan §1.3、§8.3；外部方操作（COS 真实凭据申请、微信公众平台配置、域名/证书/生产部署）在本阶段无账号权限/设备 | 不做真实生产部署/域名申请/HTTPS 证书/服务器/Docker 镜像发布；不配置/不伪造微信公众平台合法域名与隐私协议、不做真机测试与真实 `getPhoneNumber`（无设备/账号方操作，登记 EXT）；不改表结构、不执行 DDL/`sql/create_table.sql`、不做物理删除；不改 `pom.xml`/`application*.yml`/`sql/`/`doc/2026_12_16/`；不引入新依赖/Pinia/UI 库/测试框架；不重跑 `gen:api`、不改 `src/api/generated/**` 与受保护前端文件；不新增接口/错误码/页面；只做 D-5/D-6 批准范围内的最小后端改动；不 `git commit`；Plan 阶段不写 task/build、不改代码、不启动服务、不写库 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标

1. 按根 plan §6.3 完成**小程序端专属上线门禁**核对：本地可证项全部取证，平台/真机项形成明确外部前置清单（不冒充）。
2. 按根 plan §6.4 完成 **H5 专项上线门禁**：hash 路由、token 持久化、CORS 覆盖、publicPath/部署策略、导出分端验证，并以生产构建 + 本地部署态模拟取证。
3. 完成**共用项**：knife4j basic auth 行为取证、COS 配置环境变量化与 prod fail-fast（若 D-5 批准）、发布前备份、高危后端观察项最小修复（若 D-6 批准）与回归。
4. 完成**回滚演练**（接口级 <60s、应用级 ≤300s）与 prod 配置守卫验证，产出**分端上线检查单**与**发布与回滚记录**。
5. 若 build 期提供真实 COS 凭据则完成 `/file/upload` 正向闭环；否则如实登记为外部凭据阻塞边界与上线硬前置。
6. 以可复核证据通过 G-F6 门禁，build 后回写根 plan v3.8→v3.9 与《前端开发文档》§4.9/§13/§14。

### 1.2 G-F6 出口判据

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G-F6-1** | **小程序专属门禁（§6.3）**：appid 非空且配置一致、生产模板 https、手机号入口隐藏、prod 守卫与 stub=false 装配、wx stub 契约回归通过；平台/真机项（appid 归属、三类合法域名、隐私协议、真实凭据真实 code、getPhoneNumber、openDocument 真机）全部登记 EXT-F6-01～06 且不冒充 | `F6-T03-mp-gate.txt`、`F6-T03-wx-stub.txt`、`F6-T08-prod-guards.txt`、`F6-release-checklist.md`、构建产物静态核验 |
| **G-F6-2** | **H5 专项门禁（§6.4）**：hash 路由直达/刷新通过；token 在 H5 `localStorage` 持久化且仅 token 主链路可用；CORS 预检/实际请求覆盖任意 Origin；publicPath `/` 部署策略明确并完成生产构建部署态模拟；导出 Blob+a 产出 xlsx 可解析（叠加 F4 落盘证据）；生产域名/HTTPS/Nginx 登记 EXT-F6-07 | `F6-T04-h5-gate.txt`、`F6-T04-h5-export.txt`、`F6-T04-h5-export.xlsx`、`F6-T04-cors.txt`、静态/构建日志 |
| **G-F6-3** | **共用项**：knife4j basic auth 401/200 实测；prod 守卫（DB/checkin/stub/wx creds[/COS]）fail-fast 实测；COS_HOST 可配（若 D-5 批准）；OBS-F5-02/OBS-F5-01 最小修复并回归（若 D-6 批准），低危 OBS-F5-03/04/05 记录不改；分端上线检查单与发布/回滚手册齐备 | `F6-T05-knife4j.txt`、`F6-T08-prod-guards.txt`、`F6-T02-backend-fix.txt`、`F6-release-checklist.md`、`F6-T08-backend-test.log` |
| **G-F6-4** | **`/file/upload` 正向成功**：若 build 期提供真实 COS 凭据（仓库外临时注入）→ 正向上传返回可访问 URL 并验证可达；否则登记外部凭据阻塞边界 EXT-F6-08，不冒充通过 | `F6-T06-upload.txt`（或 `EXT-F6-08` 边界记录与检查单硬前置） |
| **G-F6-5** | **回滚演练达标**：接口级回滚 <60s、应用级回滚 ≤300s 均实测通过并记录耗时；发布前 mysqldump 备份有效（字节/SHA256/CREATE TABLE=9/Dump completed） | `F6-T07-backup.txt`、`F6-T07-rollback.txt`、`F6-release-rollback-record.md` |
| **G-F6-6** | **构建与自动化测试回归**：前端 type-check/build 双端 EXIT=0、静态扫描 0、generated 差异 0、受保护文件零改动；后端（若改动）定向+全量 `mvn test` 0 Failures/0 Errors（Skipped 说明既有原因）+ package 成功；api-docs 业务键 65/共 67；HTTP 回归（权限负向/stub 契约/公开接口）通过 | `F6-T08-type-check.log`、`F6-T08-build-{h5,mp}.log`、`F6-T08-mvn-test.log`、`F6-T08-package.log`、`F6-T08-http.txt`、`F6-T08-scan.txt`、`F6-T08-generated-sha.txt`、`F6-T08-protected-diff.txt` |
| **G-F6-7** | **数据与环境清理**：fx6 逻辑删除残留 0、DB 活跃计数回基线、`operation_log` 只增、Redis 显式 DEL 至基线、凭据复扫 0、自建进程/端口全部释放、MySQL 3306/Redis 6379 存活、未 commit | `F6-T09-cleanup.txt`、`F6-T09-reconcile.txt`、`F6-T09-redis.txt`、`F6-T09-cred-scan.txt`、`F6-T09-env-final.txt` |

> 任一判据未达成或为外部前置，必须在 build §0 与 §9 如实标注，不得写「达成」；外部前置只允许出现在已列明的 EXT-F6 清单中。

### 1.3 明确不在本阶段范围

- 真实生产部署/服务器/域名申请/HTTPS 证书/Nginx/CI/CD 流水线、Docker 镜像发布。
- 微信公众平台合法域名登记、隐私协议发布、appid 归属确认、真机联调（`openDocument` 真机、真实 `getPhoneNumber`）、真实 `WX_MINI_SECRET` 获取。
- COS 真实凭据申请与账号方控制台操作（build 期用户临时注入的除外）。
- 表结构/DDL、新接口/新错误码/新页面、新依赖/测试框架、`gen:api` 重跑、受保护前端文件改动。
- OBS-F5-03/04/05 低危语义修复；全库恢复演练；物理回滚；`git commit`。
- Plan 阶段写 task/build、改代码、启动服务、写库。

---

## 2. 现状核对结论（2026-12-22 21:19～21:24 实测）

### 2.1 仓库 / 文档 / Git / 进程 / 工具链

| 项 | 实测事实 |
| --- | --- |
| Git | HEAD `98bf277`（项目初始上传）；`git status --short` 90 行；未 commit；根目录未跟踪残留 `c[x]`（0 B）；空目录 `9222/`、`9223/`、`9224/`；根 `dump.rdb` 为已跟踪文件 |
| 文档 | 根 plan.md v3.8（77,855 B 左右、469 行；F5 已完成、F6 待启动）；`doc/2026-12-22/` 含 F4/F5 三件套 6 文件；《前端开发文档》含 §4.8/§13/§14；`doc/2026-12-18/R9-delivery-11-24-30-build.md` 含 §13 环境配置清单、§14 发布与回滚步骤、§15 回滚演练记录 |
| 后端进程/端口 | 8101 未监听；MySQL 3306/33060（PID 9140）存活；**Redis 6379 未监听**（`/c/Users/joel/redis/bin/redis-cli.exe ping` 连接失败，DB2 当前不可查，F5 终态 0） |
| 工具链 | Node v24.23.0 / npm 11.21.3；`java` 不在 PATH，Corretto 位于 `C:\Users\joel\.jdks\corretto-1.8.0_514`；MySQL 客户端 `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe`（`--login-path=casp` 可用）；Redis 位于 `C:\Users\joel\redis\bin\` |
| 发布制品/备份 | 当前 jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B（2026-12-18 14:04）；`target/r9-backup/`：`springboot-init-r8.jar` 136,030,416 B、`casp_db-pre-r9-11-32-51.sql` 1,166,863 B、`dump-pre-r9.err` 0 B |
| 证据目录 | `target/fx-http/` 300 文件（F5 `F5-*` 61 文件）；`target/r9-http/` 82 文件（含 `T-DL11-endpoint-matrix.csv` 65 行、`T-DL13-rollback-*`、`T-DL14-*`） |
| 前端规模 | 主包 11 页 + `pages-admin/` 12 页；`components/DateTimePicker.vue`；`utils/{auth,export,format,notify}.ts`；`scripts/{gen-api,verify-coverage,verify-models,verify-sample}.mjs` |
| 部署相关文件 | 仓库仅 `Dockerfile`（后端，Maven 构建 + `--spring.profiles.active=prod`）；无 Nginx 配置/CI 配置/发布脚本/前端部署配置 |

### 2.2 库表与数据实测

| 项 | 实测事实 |
| --- | --- |
| 活跃计数（`deleteTime IS NULL`） | user=4 / activity=2 / activity_category=5 / activity_sign_up=0 / activity_check_in=0 / student_credit_record=0 / activity_feedback=0 / notification=426；`operation_log=913`（与 F5 终态一致） |
| user 索引（`SHOW INDEX`） | PRIMARY(id)、uk_userAccount(userAccount)、uk_miniOpenId(miniOpenId)、uk_unionId(unionId)、uk_mpOpenId(mpOpenId)、idx_studentNo(studentNo)；零 DDL 口径下不触碰 |
| 云数据库备份 | 进入阶段后首步执行新备份到 `target/f6-backup/`（D-0），不复用 R9 备份作为发布前备份 |
| 数据漂移核对 | 活跃计数与 F5 交接完全一致；无 fx5 残留；operation_log 无异常增量 |

### 2.3 既有代码盘点（F6 相关，路径 + 行号）

| 领域 | 事实 |
| --- | --- |
| 小程序前端配置 | `caspUniapp/src/manifest.json:53` `mp-weixin.appid = wxb777aa786d0e9363`（非空，`setting.urlCheck=false`）；顶层 `:3` `appid=""` 为 5+App 字段；`project.config.json:22` appid `wxb777aa786d0e9363`；`unpackage/dist/dev/mp-weixin/project.config.json:22` 同值；`manifest.json` 无 `h5`/`mp-weixin.setting.urlCheck=true` 配置 |
| 前端环境与请求 | `.env.development:2-3` H5/MP 均 `http://localhost:8101/api`；`.env.production:2-3` 占位 `https://<待定域名>/api`；`src/api/base-url.ts` 条件编译静态引用两键；`src/api/token.ts:1,10` token 存 `casp_login_token`（`uni.setStorageSync`）；`src/api/http.ts` 统一注入 `X-Login-Token`；`.gitignore` 忽略 `.env*.local` |
| 前端导出/手机号 | `src/utils/export.ts:58-77` H5 `Blob + createObjectURL + a.download`（延迟 1500ms revoke）；`:80-95` MP `getFileSystemManager.writeFileSync(USER_DATA_PATH)` + `wx.openDocument`；`src/pages/wx-login/index.vue:26` 手机号入口 `v-if="false"`；`src/pages/wx-login/index.vue:132` 注释口径一致 |
| H5 路由/build | F5 实测 URL `/?_t=...#/pages/...`（hash）；`caspUniapp/vite.config.ts` 仅 `defineConfig({ plugins: [uni()] })`；`dist/build/h5/index.html` 资源引用 `/assets/...`（根路径）；`package.json` 脚本 `dev:h5`/`dev:mp-weixin`/`build:h5`/`build:mp-weixin`/`type-check`/`gen:api` |
| CORS | `CorsConfig.java:24-30` `allowedOriginPatterns("*")` + `allowCredentials(true)` + 全方法/全头；`:41` 排除文档路径 |
| 权限 AOP | `AuthCheck.java` `mustRole() default ""`；`AuthInterceptor.java:40-50` 先 `getLoginUser`（未登录 40100），空 `mustRole` 放行、否则按角色校验；`UserConstant.java:21,26` `DEFAULT_ROLE=user`、`ADMIN_ROLE=admin` |
| 用户接口现状 | `UserController.java:193-195 /user/get` admin；`:211-216 /user/get/vo` **无 @AuthCheck**；`:225-227 /user/list/page` admin；`:243-258 /user/list/page/vo` **无 @AuthCheck**；前端仅定义模块（`src/api/modules/user.ts:44-57`），无页面直调 `get/vo`；用户管理页走 `/user/list/page/vo`（admin） |
| 小程序绑定现状 | `WxMiniAuthServiceImpl.java:152-231 bind()`：校验开关/参数/目标唯一/口令/限流/会话后，`:203-206` 同账号同 openid 幂等；`:207-209` 目标已绑其他微信→40336；`:210-213` unionId 冲突→40334；`mergeBind`（`:416-445`）当 `currentUserId != targetUserId` 时把 current 用户置 `deleteTime` 并清 miniOpenId/unionId（`:419-431`），再把 openid 写入 target（`:432-444`）——已绑定用户再 bind 其他学号会被软删并改绑（OBS-F5-02 根因） |
| 小程序配置守卫 | `WxMiniConfig.java:40-54`：prod 缺 `CASP_DB_URL/USERNAME/PASSWORD` throw；prod `stub-enabled=true` throw；prod `wx.enabled=true` 且 appid/secret 空 throw；日志仅 `appIdConfigured` 布尔 |
| COS/上传现状 | `application-prod.yml:31-36` COS 4 个 env 无默认、`:38-42` knife4j basic env、`:45-47` checkin secret；`application.yml:91-99` dev wx miniapp env 默认空、cos dev 默认 `xxx`；`CosClientConfig.java:22-49` `@ConfigurationProperties("cos.client")` + `@Bean COSClient` 无 prod 校验；`FileConstant.java:15` `COS_HOST = "https://yupi.icu"`；`FileController.java:53-93` 校验 biz/文件（头像 ≤1M、后缀 jpeg/jpg/svg/png/webp）→ 登录用户 → `CosManager.putObject` → 返回 `COS_HOST + filepath`（`:73`），异常统一 `50000 上传失败` |
| 后端测试现状 | 16 个测试类（`src/test/java/**`）；R9 全量 77 个（76 执行 + 1 skip）；`WxMiniAuthServiceTest` 含 wt1–wt12（`:117-583`，wt7 bind 成功合并、wt8 bind 冲突/限流）；`CosManagerTest` 为既有 skip |
| 既有观察项 | OBS-F5-01～05（`F5-T09-defects.md` §2）；OBS-F5-02 在 F5 stub 契约步骤 11 复现并致夹具 stu1 软删（已恢复，DV-F5-02） |

### 2.4 上游交接逐条接收/裁决

| 来源条目 | 内容 | F6 裁决 |
| --- | --- | --- |
| F5 build §10.1 | F6 入口：§6.3 + §6.4 + 共用项（knife4j 鉴权、COS 注入、发布/回滚沿用 R9 §13/§14） | 接收：本 plan §1.1/§3；外部项按 D-3/D-4/D-5 登记 EXT |
| F5 build §10.2 | 优先评审 OBS-F5-02（bind 改绑软删）、OBS-F5-01（缺 @AuthCheck）；OBS-F5-03/04/05 错误码一致性 | 接收：D-6 默认批准最小后端修复（OBS-F5-02 + OBS-F5-01）；低危只记录 |
| F5 build §10.3 | F6 必测项：MP 真机项、H5 生产域名/SPA fallback/CORS/publicPath、COS 注入后上传正向、合法域名与隐私协议、发布与回滚演练 | 接收：本地可证项在 F6 取证，外部项 EXT-F6-01～08；回滚演练 D-8 |
| F5 build §10.4 | 回归资产：`F5-T03-http-matrix.csv`、`F5-T04/T05` 页面清单、`F5-T07-concurrency.txt` | 接收：作为发布候选回归核对基线；F6 不重跑全量 65 端点矩阵，改为关键回归（D-7） |
| F5 build §10.5 | 环境：DB 回基线、operation_log=913、Redis DB2=0、无残留进程、未 commit | 接收：观察到 Redis 6379 当前未启动，按 D-9 启动并记录新基线 |
| F5 build §10.6 | 文档：根 plan v3.8、《前端开发文档》§4.8/§13/§14 已回写 | 接收：build 回写 v3.9 与 §4.9/§13/§14 |
| F5 plan §8.2 | 条件边界：MP 真机、H5 部署态、COS 正向、appid/合法域名/隐私协议/真实 wx code/getPhoneNumber | 接收：EXT-F6-01～08 清单化 |
| R9 build §13/§14 | 生产环境变量清单、启动模板、发布 6 步、回滚（接口级/应用级/数据回滚）、回滚后检查表 | 接收：F6 发布/回滚记录沿用该手册；prod 守卫验证按 D-8 |
| 根 plan §2.3/前端开发文档 §13 | 称「manifest 的 mp-weixin.appid 仍为空」 | **事实订正**：实测 `manifest.json:53` 等三处均为 `wxb777aa786d0e9363`；build 回写时订正根 plan §2.3 与前端开发文档 §13（登记 DV-F6） |

---

## 3. 技术方案

### 3.1 小程序端上线门禁（§6.3，D-3）

| §6.3 门禁项 | 本地可证手段 | 外部前置（登记） |
| --- | --- | --- |
| `manifest.json` 中 `mp-weixin.appid` 非空且配置正确 | 静态核验 `manifest.json:53`、`project.config.json:22`、`unpackage/.../project.config.json:22` 三处一致且非空；build:mp-weixin 产物 `dist/build/mp-weixin/project.config.json` appid 一致 | appid 归属/与账号方一致（**EXT-F6-01**，需账号方确认；不在本轮修改 appid） |
| 微信公众平台 request/uploadFile/downloadFile 三类合法域名全 https、禁 localhost | 检查 `.env.production` 两键均为 `https://` 且非 localhost/127.0.0.1；检查单列出需登记的 API 域名（与 H5 `EXT-F6-07` 同域） | 平台后台登记与生效（**EXT-F6-02**）；域名未定（当前占位） |
| 隐私协议已发布（`getPhoneNumber` 硬前置） | 检查单列硬前置；静态核验手机号入口保持隐藏（`v-if="false"`）及构建产物无手机号按钮渲染 | 平台发布隐私协议（**EXT-F6-03**） |
| 后端 `CASP_WX_ENABLED=true` + `WX_MINI_APPID/SECRET` 注入，`CASP_WX_STUB_ENABLED=false` | prod-profile 守卫实测：缺 appid/secret fail-fast、`CASP_WX_STUB_ENABLED=true` fail-fast；以占位 appid/secret + enabled=true 启动一次（日志 `appIdConfigured=true`，立即停）；默认候选 jar `CASP_WX_ENABLED=false` 下 5 端点 40330； stub 契约回归（另起 stub 参数 jar） | 真实 secret 注入与真实 code 联调（**EXT-F6-04**；R9 TD-21 曾实联，真实值不落仓库） |
| `getPhoneNumber` 真机补测通过；未补测前隐藏手机号入口 | 入口隐藏已满足「未补测前隐藏」分支并留证；构建产物核验 | 真机补测（**EXT-F6-05**，需隐私协议 + 真实账号 + 真机） |
| 导出 `getFileSystemManager` 落盘 + `openDocument` 真机成功打开 | 复用 F4/F5 MP 模拟器落盘 + `openDocument` 调用链证据，F6 若跑 MP 模拟器关键页回归再确认导出调用链不回归 | 真机打开（**EXT-F6-06**） |

> G-F6-1 结论写法：**条件达成（本地项全绿；EXT-F6-01～06 待账号方/真机）**；若 build 期用户提供真机/平台截图/真实凭据，则按实测「达成/部分达成」如实更新，不预先承诺。

### 3.2 H5 端专项（§6.4，D-4）

| §6.4 门禁项 | 验证方案 | 证据 |
| --- | --- | --- |
| 路由 history/hash；history 需 SPA fallback | 实测为 hash（`/#/pages/...`）；保持 hash，不加 fallback；检查单写明切 history 的前置 | `F6-T04-h5-gate.txt`（URL 形如 `http://127.0.0.1:<port>/#/pages/...`，刷新后仍可加载） |
| 登录态 `localStorage` 持久化，可叠加 Cookie 通道（不影响仅 token 主链路） | 生产构建部署态模拟：经页面登录/或既有 token 写入 `localStorage` → 刷新后 `uni.getStorageSync` 还原当前用户（页面不跳登录）；检查 `localStorage` 含 `casp_login_token` 键且长度合理（**不写值**）；不启用 Cookie 叠加，HTTP 不带 Cookie 仍正常 | `F6-T04-h5-gate.txt` |
| CORS `allowedOriginPatterns` 覆盖 H5 实际域名 | 本地候选 jar：`OPTIONS /api/user/login` + `Origin: https://campus.example.edu` + `Access-Control-Request-Method: POST` → 期望 `Access-Control-Allow-Origin` 回显该 Origin + `Allow-Credentials: true`；带同一 Origin 的 `GET /api/activityCategory/list` 复核；另换一个任意 https 域名复核通配覆盖 | `F6-T04-cors.txt` |
| 静态资源与 `publicPath` 部署策略明确（CDN/子路径） | 构建产物资源以 `/assets/` 根路径引用 → 策略定为域名根路径 `/` 静态托管（检查单记录 Nginx root 示例与刷新策略）；若需子路径/CDN 须改配置并回归（本轮不做） | `F6-T04-h5-gate.txt`、`F6-T08-build-h5.log`、`F6-release-checklist.md` |
| 导出经 Blob + a 标签下载并可本地打开 | 生产构建部署态模拟管理员登录 → 报名名单导出 → 锚点钩子捕获 `export.ts` 产出 Blob 字节、文件名与 MIME，落盘到 `target/fx-http/F6-T04-h5-export.xlsx`，用 `unzip -l`/解析 `xl/sharedStrings.xml` 独立验证表头与数据；叠加 F4 `F4-T06-export-h5.txt` 真实下载落盘证据；若本机 Chrome 仍 cancelled 则按 BD-F5-05 记录不冒充 | `F6-T04-h5-export.txt`、`F6-T04-h5-export.xlsx` |

部署态模拟细节：
- 临时 `caspUniapp/.env.production.local`（已被 `.gitignore` 忽略，收尾删除）：`VITE_API_BASE_URL_H5=http://localhost:8101/api`、`VITE_API_BASE_URL_MP=http://localhost:8101/api`；
- `npm run build:h5` 产出 `dist/build/h5`；本地 Node 静态服务脚本（放系统 Temp，仅托管静态文件，不代理 API）监听临时端口（如 4180），后端 CORS 跨端口即真实跨域场景；
- headless Chrome（临时 profile 放 Temp，不用仓库根目录）通过 CDP 访问 `http://localhost:4180/#/pages/...`，完成上述用例；浏览器缓存/下载目录放 Temp，收尾删除；
- 不提交 `.env.production.local`，不复用 F5 的 9222/9223/9224 空目录。

### 3.3 共用项与后端最小改动（D-5 / D-6，若获批准）

**A. COS 配置环境变量化与 prod fail-fast（D-5 a/b）**

1. `src/main/java/com/yupi/springbootinit/config/CosClientConfig.java`：`@Bean cosClient(...)` 增加 `Environment` 参数（对齐 `WxMiniConfig` 范式），当 active profile 含 `prod` 且 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET` 任一为空时抛 `IllegalStateException("生产环境必须配置 COS 环境变量 CASP_COS_ACCESS_KEY/CASP_COS_SECRET_KEY/CASP_COS_REGION/CASP_COS_BUCKET")`；不打印任何值；dev/test 行为不变（占位值仍可启动）。
   - 注意 bean 创建顺序：`CosManager` 注入 `COSClient`；`CosClientConfig` 同时是 `@ConfigurationProperties` Bean——用 `@Value` 或 `Environment.getProperty` 读取原始 env 判断（不能依赖自身绑定字段，因绑定前就会进 `@Bean` 方法）。
2. `src/main/java/com/yupi/springbootinit/controller/FileController.java`：增加字段 `@Value("${casp.cos.host:https://yupi.icu}") private String cosHost;`（Spring `SystemEnvironmentPropertySource` 使 env `CASP_COS_HOST` 覆盖 `casp.cos.host`），`:73` 返回值改为 `ResultUtils.success(cosHost + filepath)`；`FileConstant.COS_HOST` 常量保留原值不动（避免游离引用改动）。
   - yml 零 diff、pom 零 diff；不新增配置键到 yml；checklist 写明上线注入 `CASP_COS_HOST=https://<bucket-域名>`（或 COS 默认域名）。
3. knife4j：不新增守卫（在本轮仅实测）；prod 启动 env 组合（仅进程环境变量，临时值，不落盘）：
   - `CASP_DB_URL=jdbc:mysql://localhost:3306/casp_db`、`CASP_DB_USERNAME=root`、`CASP_DB_PASSWORD=<本地 dev fallback 占位口令>`、`CASP_REDIS_DATABASE=2`、`CASP_REDIS_DATABASE` 按本地（Redis 默认 db2 在 application.yml；prod 默认 1，若用本地避免污染用户 db1 则显式设 `CASP_REDIS_DATABASE=2` 并记录说明）、`CASP_CHECKIN_SECRET=<临时高熵占位值>`、`CASP_KNIFE4J_USERNAME=<临时值>`、`CASP_KNIFE4J_PASSWORD=<临时值>`、`CASP_COS_*=xxx`、`WX_MINI_APPID=<临时值>`、`WX_MINI_SECRET=<临时值>`、`CASP_WX_ENABLED=true`。
   - 验证：启动成功（记录 Started）；`/api/doc.html` 与 `/api/v2/api-docs` 无 Authorization → 401；错误 Basic → 401；正确 Basic → 200/可访问（不输出凭据）；停进程。
   - 守卫矩阵（逐项移除/改值，进程 env 方式）：缺 DB 三变量 → rc≠0 + 中文报错且无 `Started`；缺 `CASP_CHECKIN_SECRET` → fail-fast（`CheckInCodeManager:58` 既有）；`CASP_WX_STUB_ENABLED=true` → fail-fast；`CASP_WX_ENABLED=true` 缺 appid/secret → fail-fast；缺 COS 四变量 →（若 D-5(a)）fail-fast；**缺 `CASP_KNIFE4J_USERNAME/PASSWORD` 实测行为**（预期可能静默启动或启动失败，以实测为准，登记结果/缺口）。
4. 修复后 dev 模式回归：`/activityCategory/list` code=0、`/wx/mini/*` 40330、`/file/upload` 未配置凭据仍 `50000`（异常路径）、匿名 40100。

**B. 高危观察项最小修复（D-6 a/b）**

1. `WxMiniAuthServiceImpl.bind`：
   - 在 `resolveTokenUser(loginToken)` 之后取得 `currentUser`（当前已持有字段可读 `miniOpenId`/`studentNo`）；
   - 在目标账号解析与密码校验通过后（或在 `openId` 获取后、`mergeBind` 前）增加判定：若 `currentUserId` 不等于 `targetUserId` 且当前用户已完成绑定（`StringUtils.isNotBlank(currentUser.getMiniOpenId())` 且与 `openId` 相等；或 `StringUtils.isNotBlank(currentUser.getStudentNo())`），抛 `BusinessException(ErrorCode.WX_ACCOUNT_BOUND)`（40334）；
   - 保留行为：同账号同微信幂等返回（`:203-206`）；目标已绑其他微信 `40336`；unionId 冲突 `40334`；微信临时用户（`miniOpenId` 空、`studentNo` 空）首次绑定走 `mergeBind`；失败计数/锁定逻辑不变；不放宽任何校验；不放宽 `mergeBind` 软删逻辑（仅正常未绑定临时用户合并时使用）；
   - 判定顺序注意：先做「当前用户已绑定」拒绝（在读取 target 前即可做，用 session openId 需先取 `WxSession`；若 session 为空仍抛 `40333` 保持原顺序语义——建议在 session 获取后、`mergeBind` 前判定；具体顺序在 task 中锁定，避免改变 `40336/40337` 的既有触发路径；测试覆盖：已绑定用户 bind 未绑定学号→40334 且原账号 `deleteTime IS NULL`、`miniOpenId` 未变、目标账号 `miniOpenId IS NULL`）。
2. `UserController`：
   - `getUserVOById`（`:211`）加 `@AuthCheck`（空 `mustRole` → 仅需登录；`AuthInterceptor` 先 `getLoginUser`）；
   - `listUserVOByPage`（`:243`）加 `@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)`；
   - 确认无前端页面依赖学生调用 `list/page/vo`（用户管理页 admin 守卫）；管理端用户管理回归。
3. 测试：
   - `WxMiniAuthServiceTest` 新增用例（如 wt13：已绑定再 bind 另一学号 → 40334 + 原账号活跃/openid 不变 + 目标未改），既有 wt1–wt12 全量回归（注意 wt8/清理逻辑与唯一键约束）；
   - `UserServiceTest` 或新增测试覆盖/或通过 HTTP 负控覆盖两接口权限（匿名 40100、学生 list/page/vo 40101、登录用户 get/vo code=0、admin list/page/vo code=0）；具体测试落点在 task 中锁定；
   - 全量 `mvn test` 记录计数（77 + 新增），Skipped 说明既有原因（`CosManagerTest`）。

**C. 低危观察项**：OBS-F5-03/04/05 不改，写入检查单「已知行为」与 build §9。

### 3.4 发布与回滚演练（D-8）

1. **发布前备份**（D-0，build 首步）：`mysqldump --login-path=casp --single-transaction --routines --triggers --events --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 --databases casp_db > target/f6-backup/casp_db-pre-f6-<HH-mm-ss>.sql`；记录字节数、SHA256、`grep -c "CREATE TABLE"`=9、`Dump completed`=1；`target/f6-backup/` 独立于 `target/fx-http/` 证据。
2. **候选 jar 启动/健康**：dev profile 默认启动（候选 jar），日志 `target/f6-app.log`，记录 PID/启动耗时；`GET /api/activityCategory/list` code=0、5 个 `/wx/mini/*` 40330、`/api/v2/api-docs` 业务键 65/共 67。
3. **接口级回滚**：记录停旧开始时间 → StopCommand 停候选 jar → 确认 8101 FREE → 以未设/`false` `CASP_WX_ENABLED` 启动候选 jar → 轮询至 `Started` + 健康检查通过（category code=0、5 wx 40330、api-docs 67 键）→ 计算耗时（<60s）→ 停进程。证据 `F6-T07-rollback.txt`、日志 `target/f6-rollback-interface.log`。
4. **应用级回滚**：停候选 jar → 启动 `target/r9-backup/springboot-init-r8.jar` → `Started` + api-docs 67 键 + category code=0 → 计算耗时（≤300s）→ 停进程确认 8101 FREE。证据同上 + `target/f6-rollback-app.log`。
5. **prod 配置守卫**：按 §3.3-A.3 执行，日志 `target/f6-prod-guard-*.log`，汇总 `F6-T08-prod-guards.txt`（不落任何真实/临时凭据值）。
6. **记录产物**：`F6-release-rollback-record.md`（演练时间/动作/结果/耗时/阈值/证据链接 + 发布步骤检查清单，沿用 R9 §14）；`F6-release-checklist.md`（小程序/H5/共用/外部前置 EXT-F6-01～08/回滚后检查表/已知行为 OBS-F5-03～05）。
7. **边界**：不做全库恢复演练；不做物理回滚；演练期间不造新业务夹具（避免 Job 干扰对账），演练后对账 DB 活跃计数无漂移（`operation_log` 仅健康检查/登录产生增量属预期）。

### 3.5 分端上线检查单与发布/回滚记录（交付物内容）

- `F6-release-checklist.md`：① 小程序端（§6.3 六项 → 状态/证据/外部前置负责人）；② H5 端（§6.4 五项 → 状态/证据/部署配置示例：根路径静态托管、hash 路由、CORS 现为通配建议生产收敛到实际域名、`.env.production` 域名替换与重新构建）；③ 共用项（生产 env 全表：DB/Redis/ES/knife4j/checkin/COS/WX，缺失 fail-fast 矩阵，`CASP_WX_STUB_ENABLED` 禁止，`CASP_COS_HOST`，日志脱敏）；④ 外部前置 EXT-F6-01～08 清单与阻塞判定；⑤ 已知行为 OBS-F5-03/04/05；⑥ 回滚后检查表；⑦ 签署栏（留空）。
- `F6-release-rollback-record.md`：备份信息（时间/字节/SHA256/CREATE TABLE/Dump completed）、接口级/应用级演练时间与耗时、阈值判定、日志/证据索引、未重放边界。

---

## 4. 数据、一致性与清理方案

### 4.1 备份与零 DDL 声明

- 备份在**任何写库前**完成并校验；零 DDL；不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；不触碰保留账号 id=1/2/4/5 与种子活动/分类；`operation_log` 只增。
- 进入阶段 Redis 启动后记录 DB2（与临时使用的 DB1 如有）基线；不执行 `FLUSHDB`。

### 4.2 fx6 夹具（最小集）

| 夹具 | 方式 | 用途 |
| --- | --- | --- |
| `fx6adm1222`（admin）、`fx6stu1222`（user） | SQL INSERT（`fx6` 前缀；初始密文 `MD5(yupi+口令)`，口令仅内存/页面输入，不落证据、不落命令行文件；沿用 DV-F5-01 口径登记 DV-F6）或 API `/user/add`（若 admin token 可得）；先 SELECT 计数→INSERT→记录影响行数 | HTTP 权限回归（admin/student/匿名）、H5 部署态模拟 admin 登录与导出、`/file/upload` 正向（若凭据具备） |
| wx stub 用户（`fx6openid...`） | stub jar `/wx/mini/login` 创建；bind 目标复用 `fx6stu1222` | wx stub 契约回归、OBS-F5-02 修复回归（已绑定再 bind 另一学号→40334） |
- 登录/token：只记账号 id/账号名/token 存在性与长度；口令/token/手机号/签到码/授权码/密文不入证据；token 临时文件收尾删除并复扫。
- 如无需新业务数据（活动/报名/签到/学分/评价/通知），不造；H5 部署态模拟导出需要至少 1 条报名数据——则按 F5 最小夹具（1 条 fx6 报名 + 1 个 fx6 活动）优先 API 造数，收尾逻辑删除并登记 DV-F6（若造数需 SQL 退化，记录 SELECT 计数与影响行数）。

### 4.3 对账口径（logical deleteTime IS NULL）

- **Q1 活跃基线**（期望 user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）：

```sql
SELECT 'user' k, COUNT(*) c FROM user WHERE deleteTime IS NULL
UNION ALL SELECT 'activity', COUNT(*) FROM activity WHERE deleteTime IS NULL
UNION ALL SELECT 'category', COUNT(*) FROM activity_category WHERE deleteTime IS NULL
UNION ALL SELECT 'signup', COUNT(*) FROM activity_sign_up WHERE deleteTime IS NULL
UNION ALL SELECT 'checkin', COUNT(*) FROM activity_check_in WHERE deleteTime IS NULL
UNION ALL SELECT 'credit', COUNT(*) FROM student_credit_record WHERE deleteTime IS NULL
UNION ALL SELECT 'feedback', COUNT(*) FROM activity_feedback WHERE deleteTime IS NULL
UNION ALL SELECT 'notification', COUNT(*) FROM notification WHERE deleteTime IS NULL
UNION ALL SELECT 'operation_log', COUNT(*) FROM operation_log;
```

- **Q2 fx6 残留扫描**（期望全 0；覆盖 user 的 userAccount/miniOpenId/unionId/studentNo 前缀、activity 标题/地点前缀、category 编码前缀、signup/checkin/credit/feedback/notification 关联活动或用户为 fx6 行；使用相关标量子查询避免 JOIN 扇出）：

```sql
SELECT 'user' t, COUNT(*) c FROM user WHERE deleteTime IS NULL
  AND (userAccount LIKE 'fx6%' OR miniOpenId LIKE 'fx6%' OR unionId LIKE 'fx6%' OR studentNo LIKE 'fx6%')
UNION ALL SELECT 'activity', COUNT(*) FROM activity WHERE deleteTime IS NULL AND (title LIKE '[FX6]%' OR location LIKE '[FX6]%')
UNION ALL SELECT 'category', COUNT(*) FROM activity_category WHERE deleteTime IS NULL AND categoryCode LIKE 'fx6%'
UNION ALL SELECT 'signup', COUNT(*) FROM activity_sign_up WHERE deleteTime IS NULL AND (activityId IN (SELECT id FROM activity WHERE title LIKE '[FX6]%') OR userId IN (SELECT id FROM user WHERE userAccount LIKE 'fx6%'))
UNION ALL SELECT 'checkin', COUNT(*) FROM activity_check_in WHERE deleteTime IS NULL AND (activityId IN (SELECT id FROM activity WHERE title LIKE '[FX6]%') OR userId IN (SELECT id FROM user WHERE userAccount LIKE 'fx6%'))
UNION ALL SELECT 'credit', COUNT(*) FROM student_credit_record WHERE deleteTime IS NULL AND (activityId IN (SELECT id FROM activity WHERE title LIKE '[FX6]%') OR userId IN (SELECT id FROM user WHERE userAccount LIKE 'fx6%'))
UNION ALL SELECT 'feedback', COUNT(*) FROM activity_feedback WHERE deleteTime IS NULL AND (activityId IN (SELECT id FROM activity WHERE title LIKE '[FX6]%') OR userId IN (SELECT id FROM user WHERE userAccount LIKE 'fx6%'))
UNION ALL SELECT 'notification', COUNT(*) FROM notification WHERE deleteTime IS NULL AND (title LIKE '[FX6]%' OR userId IN (SELECT id FROM user WHERE userAccount LIKE 'fx6%'));
```

- **Q3 保留账号**：`SELECT id,userAccount,userRole,deleteTime FROM user WHERE id IN (1,2,4,5);`（4 行、`deleteTime IS NULL`、账号未变）。
- **Q4 种子数据**：`SELECT id,status,deleteTime FROM activity WHERE id IN (1,2) AND deleteTime IS NULL;`（2 行）；`SELECT COUNT(*) FROM activity_category WHERE deleteTime IS NULL;`（5）。
- **Q5 operation_log 增量**：入口 913 → 终态记录（只增，无删改；差值说明来源：健康检查登录/token/操作）。
- **Q6 bind 修复完整性**：`SELECT COUNT(*) FROM user WHERE deleteTime IS NULL AND studentNo IS NOT NULL AND deleteTime IS NULL;` 及对 fx6 用户终态逐行 SELECT 记录（清理前验证原绑定账号未被误软删）。

### 4.4 清理方案与残留扫描

- 顺序：停自建候选/回滚/prod 守卫 jar（8101 FREE）→ 清理临时 H5 静态服务/浏览器/模拟器进程 → fx6 业务数据按依赖逆序逻辑删除（notification → feedback → credit → checkin → signup → activity → category → user 中 fx6 行；每条带 `deleteTime IS NULL` + 前缀/主键条件，先同条件 `SELECT COUNT(*)` 记录，再 `UPDATE ... SET deleteTime=NOW()` 记录 `ROW_COUNT()`）→ 残留扫描 Q2 全 0（物理行保留）→ Redis 逐个显式 `DEL` fx6 的 token/wx sess/bind 键并记录前后 DBSIZE → 删除临时凭据/`.env.production.local`/静态服务脚本/日志/Chrome profile → 凭据复扫。
- Redis 基线：F5 终态 DB2=0；本轮启动后先记录 DBSIZE/键类型（避免误删非 fx6 键；只删本轮产生或明确属于 fx6/测试登录的键，保留既有业务键；若 DBSIZE 非 0 需先列出键前缀并记录，不无脑清空）。
- 收尾确认：8101 及临时静态服务端口无 LISTENING；MySQL 3306/33060 与 Redis 6379 存活；未 commit。

---

## 5. 测试与 HTTP 取证计划（T-F6）

证据统一 `target/fx-http/F6-*`；不引入测试框架；临时脚本/凭据文件不入仓库、收尾删除。

| 编号 | 场景 | 动作 | 期望 | 证据 |
| --- | --- | --- | --- | --- |
| T-F6-00 | 基线快照 | node/npm、git HEAD/status、端口、jar/备份、DB 9 表计数、Redis 状态、前端文件/配置清单、目录文件数 | 与 §2 一致（如 Redis 已启动则记录启动命令 id 与 DBSIZE） | `F6-T00-baseline.txt` |
| T-F6-01 | 发布前备份（首步，任何写库前） | mysqldump（--login-path=casp）→ `target/f6-backup/casp_db-pre-f6-<HH-mm-ss>.sql`；校验字节/SHA256/CREATE TABLE=9/Dump completed | 备份有效 | `F6-T07-backup.txt` |
| T-F6-02 | 后端最小改动（若 D-5/D-6 批准） | CosClientConfig prod COS fail-fast；FileController `casp.cos.host`/`CASP_COS_HOST`；bind 已绑定拒绝 40334；UserController `@AuthCheck` 两处；补/改单测 | 代码符合 §3.3；定向测试全绿 | `F6-T02-backend-fix.txt`、`F6-T02-diff.txt` |
| T-F6-03 | 小程序门禁（D-3） | 静态核验 appid 三处一致、`.env.production` https 非 localhost、手机号 `v-if=false` 与构建产物；prod 守卫（enabled 缺凭据/stub=true 等）；默认 jar 5 wx 40330；stub jar 契约回归（含 bind 已绑定→40334、原账号未软删）；登记 EXT-F6-01～06 | 本地项全绿；外部项登记不冒充 | `F6-T03-mp-gate.txt`、`F6-T03-wx-stub.txt`、`F6-T03-mp-build-scan.txt` |
| T-F6-03b | wx stub 夹具 | stub jar 造 `fx6openid*` 用户与 `fx6stu1222`；跑契约：login/重放 40331/session/bind 错密 40337/bind 成功/needBind=false/已绑定再 bind 另一学号→**40334**（原账号活跃、openid 未变）/40336/logout/40100/phone 40331 | 契约符合预期；OBS-F5-02 修复生效 | `F6-T03-wx-stub.txt` |
| T-F6-04 | H5 专项（D-4） | 临时 `.env.production.local` → `build:h5`；本地静态服务根路径托管；Chrome CDP：hash 直达/刷新、登录态 localStorage 持久化、无 cookie 依赖、关键页渲染、导出 Blob 捕获+xlsx 解析；CORS 预检/实际请求（两个 Origin） | 23 页关键页/流程不回退；导出可解析；CORS 通配回显；localStorage 持久化 | `F6-T04-h5-gate.txt`、`F6-T04-h5-export.txt`、`F6-T04-h5-export.xlsx`、`F6-T04-cors.txt` |
| T-F6-05 | 共用项：knife4j 与 prod 配置守卫（D-8） | prod-profile 临时 env 启动成功 → knife4j 401/401/200 → 停；逐项缺失/改值验证 fail-fast 矩阵；dev 回归 | 守卫矩阵符合预期；knife4j 实测如实记录 | `F6-T05-knife4j.txt`、`F6-T08-prod-guards.txt`、日志 `target/f6-prod-*.log`、`target/f6-guard-*.log` |
| T-F6-06 | `/file/upload` 正向（D-5 d） | 若 build 期用户提供真实 COS 凭据（仓库外临时文件→进程 env）：启动后 `POST /api/file/upload`（`biz=user_avatar`，png/jpg 小图）→ 返回 URL（`CASP_COS_HOST + /user_avatar/<id>/...`）→ `curl -I`/下载验证可达（不落真实 secret）；并复核匿名 40100、非法 biz 40000；若未提供：记录 EXT-F6-08 阻塞边界与检查单硬前置 | 提供凭据→正向成功；未提供→如实登记外部阻塞 | `F6-T06-upload.txt`、上传件校验摘要 |
| T-F6-07 | 回滚演练（D-8） | 接口级回滚（停候选→重启→健康检查→耗时）；应用级回滚（停候选→启 r8 jar→健康检查→耗时→停）；8101 FREE 确认 | 接口级 <60s；应用级 ≤300s | `F6-T07-rollback.txt`、`target/f6-rollback-*.log` |
| T-F6-08 | 构建与自动化测试回归 | 后端（若改动）：定向 → 全量 `mvn test` → `package -DskipTests`（不 clean），记录 surefire 汇总、jar 字节/SHA256/时间；前端：type-check、build:h5、build:mp-weixin、静态扫描、generated SHA、受保护文件 diff；HTTP：api-docs 67 键、权限负向（匿名 40100/学生 40101/admin 正向、`get/vo` 登录正向`/list/page/vo` admin）、公开接口 code=0、上传、wx stub；MP 模拟器关键页（登录/活动/管理端工作台/导出调用链） | 全 EXIT=0/0 error；测试 0 Fail/0 Error（Skipped 既有说明）；api-docs 业务 65/共 67；静态/差异符合预期 | `F6-T08-{mvn-test,package,type-check,build-h5,build-mp,http,scan,generated-sha,protected-diff}.log/txt`、`F6-T08-mp-regress.txt`、`F6-T08-mp-*.png`（如需） |
| T-F6-09 | 数据清理与对账 | 停全部自建进程；fx6 逻辑删除（SELECT→UPDATE→ROW_COUNT）；残留 Q2=0；Redis 逐键 DEL；Q1/Q3/Q4/Q5/Q6 对账 | DB 回基线、fx6 残留 0、operation_log 只增、Redis 回基线 | `F6-T09-cleanup.txt`、`F6-T09-reconcile.txt`、`F6-T09-redis.txt`、`F6-T09-env-final.txt` |
| T-F6-10 | 凭据与工作区清理 | 删除 `.env.production.local`、token/口令/凭据文件、临时静态服务脚本/Chrome profile/日志、`c[x]` 与空目录 `9222/9223/9224`；复扫 `target/` 及工作区凭据字面值（token/口令/secret/手机号/签到码）；确认 3306/6379 存活、未 commit | 残留 0；工作区仅预期变更；未 commit | `F6-T09-cred-scan.txt`、`F6-T09-env-final.txt` |
| T-F6-11 | 交付物与文档 | 写 `F6-release-checklist.md`、`F6-release-rollback-record.md`、`F6-release-readiness-21-23-57-build.md`；勾选 task；回写根 plan v3.9（表头/§2.3/§2.4/§4 F6 执行注记/§6.2/§6.3/§6.4/§7/§8.1/§10/§11/§12）；回写《前端开发文档》§4.9/§13/§14；中文汇报 | 三件套齐、复选框无遗漏、根 plan 一致 | 三件套 + 根 plan v3.9 + 前端开发文档 |

独立验算要求：
- xlsx：`unzip -l`/读取 `xl/sharedStrings.xml`、`xl/worksheets/sheet1.xml` 校验表头与 fx6 数据，不信页面自证；
- CORS：直接看响应头 `Access-Control-Allow-Origin`/`Allow-Credentials`，不发 Cookie；
- 权限：匿名/学生/admin 三种身份实测响应 `code`；
- 守卫：直接看进程退出码与日志中文报错关键字（无 `Started MainApplication`）；
- 回滚耗时：由脚本记录停旧时刻与健康检查通过时刻的 epoch 差值（`elapsed_seconds`），不凭心算；
- 备份：`grep -c "CREATE TABLE"`、`tail` 检查 `Dump completed`、`sha256sum`；
- jar：`sha256sum` 与 `stat` 字节数；
- DB：对账 SQL 以实测输出为准，残留扫描期望 Empty set/全 0。

---

## 6. 风险、回滚与偏差管理

| 风险 | 影响 | 缓解 |
| --- | --- | --- |
| Redis 当前未启动（MISCONF / 脏 RDB） | 登录/token/wx stub 失败或加载旧数据 | D-9：从 `/c/Users/joel/redis` 启动，先记录 DBSIZE/键前缀；遇 MISCONF 按既有 DV 运行时处理；不停止 MySQL/Redis |
| 无真实 COS 凭据/域名/真机/平台权限 | G-F6-1/G-F6-4 无法全绿 | D-3/D-5：本地可证项全取证 + EXT-F6-01～08 明确登记，不冒充；检查单列发布硬前置 |
| 改后端引入回归（bind/COS/权限） | 既有 77 测试或契约回退 | D-7：最小改动限定行；先定向再全量；wx stub 契约与权限负向回归；不 clean 保护证据；dev/prod 双守卫回归 |
| `@AuthCheck` 加在 `list/page/vo` 影响学生页面 | 管理端用户管理/工作台异常 | 实测前端仅 admin 用户管理页调用；H5/MP 回归确认；如发现学生依赖则按 DV 评估（预期无） |
| knife4j 缺 env 行为不 fail-fast | 生产文档弱口令/未保护 | 实测并登记；若为静默空口令可用，列入 EXT/TD 并在检查单标注发布阻断建议；是否加守卫另请批准（本轮不擅自加） |
| `.env.production.local`/临时凭据残留 | 凭据泄漏/构建污染 | 仅 build 期间存在，收尾 DeleteFile 删除并复扫；`.gitignore` 已忽略但仍确保删除 |
| 本机 Chrome 157 blob 下载 canceled（BD-F5-05） | 「本地打开」无法自动化 | 生产能力以 Blob 字节+xlsx 独立解析 + F4 真实下载落盘证据共同覆盖，如实记录边界 |
| 回滚演练启动 jar 触发定时 Job 改数据 | 对账漂移/夹具干扰 | 回滚演练在夹具清理后执行或只读健康检查；对账在演练后复核 active 计数；operation_log 只增 |
| 开关/守卫临时 env 泄漏到证据 | 凭据/占位值入档 | env 仅进程级命令行设置（不写 .env/脚本文件），日志只记录 rc/中文报错/布尔；证据不抄命令中的值 |
| 范围膨胀 | 阶段失焦/后端大改 | D-10 + §1.3：只做最小修复与门禁取证，OBS-F5-03/04/05 不改，不部署不平台配置 |
| 根 plan/前端文档事实漂移（appid 空） | 交接误读 | §2.4 已记录实测订正，build 回写根 plan §2.3 与前端文档 §13，登记 DV-F6 |

**回滚点**：代码改动（D-5/D-6）集中在 4 个文件（`CosClientConfig.java`、`FileController.java`、`WxMiniAuthServiceImpl.java`、`UserController.java`）+ 测试文件，可按 `git diff` 逐文件还原；jar 由打包前备份 `target/f6-backup/springboot-init-pre-f6.jar` 恢复；数据仅 fx6 逻辑删除；Redis 仅逐键 DEL；临时文件收尾删除；不 commit。

**偏差通道**：统一编号 `DV-F6-NN`（现象/证据 → 根因 → 修改文件与行为 → 回归与未重放边界），登记在 build §9；外部前置 `EXT-F6-NN`，环境边界 `BD-F6-NN`，均写入 `F6-release-checklist.md`、build §0/§9 与根 plan 回写。

---

## 7. 验收命令与证据清单

```bash
# 0) 基线（只读）
cd /d/Code/campus-activity-service-platform
node -v; npm -v; git log --oneline -3; git status --short | wc -l
netstat -ano | grep -E ":8101 |:3306 |:6379 |:5173 |:9420 |:9222 "
ls -la target/springboot-init-0.0.1-SNAPSHOT.jar target/r9-backup/

# 1) 发布前备份（首步，写库前；凭据走 login-path，不落盘）
mkdir -p target/f6-backup
mysqldump --login-path=casp --single-transaction --routines --triggers --events \
  --no-tablespaces --hex-blob --set-gtid-purged=OFF --default-character-set=utf8mb4 \
  --databases casp_db > target/f6-backup/casp_db-pre-f6-<HH-mm-ss>.sql
ls -l target/f6-backup; sha256sum target/f6-backup/casp_db-pre-f6-*.sql
grep -c "CREATE TABLE" target/f6-backup/casp_db-pre-f6-*.sql; tail -3 target/f6-backup/casp_db-pre-f6-*.sql

# 2) 启动本地 Redis（后台；cwd 指向 redis 目录；不停止 MySQL/Redis）
/c/Users/joel/redis/bin/redis-server.exe   # 在 /c/Users/joel/redis 目录后台启动，记录 command id
/c/Users/joel/redis/bin/redis-cli.exe -n 2 DBSIZE

# 3) 后端改动（若 D-5/D-6 批准；不执行 mvn clean）
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
cp target/springboot-init-0.0.1-SNAPSHOT.jar target/f6-backup/springboot-init-pre-f6.jar
./mvnw.cmd test -Dtest='WxMiniAuthServiceTest,UserServiceTest' > target/f6-retest.log 2>&1; echo "EXIT=$?"
./mvnw.cmd test > target/f6-full-test.log 2>&1; echo "EXIT=$?"      # 记录 surefire Tests run/Failures/Errors/Skipped
./mvnw.cmd package -DskipTests > target/f6-package.log 2>&1; echo "EXIT=$?"
sha256sum target/springboot-init-0.0.1-SNAPSHOT.jar; stat -c '%s %y' target/springboot-init-0.0.1-SNAPSHOT.jar

# 4) 启动候选 jar（dev 默认；后台，记录 command id/日志 target/f6-app.log）
"/c/Users/joel/.jdks/corretto-1.8.0_514/bin/java.exe" -jar target/springboot-init-0.0.1-SNAPSHOT.jar
curl.exe -s http://localhost:8101/api/activityCategory/list
curl.exe -s http://localhost:8101/api/v2/api-docs -o target/fx-http/F6-T08-api-docs.json   # 业务键 65/共 67
# wx stub 阶段另起：CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true（仅非生产）

# 5) 前端（caspUniapp/；部署态模拟用临时 .env.production.local，收尾删除）
cd caspUniapp && npm run type-check | tee ../target/fx-http/F6-T08-type-check.log
npm run build:h5 | tee ../target/fx-http/F6-T08-build-h5.log
npm run build:mp-weixin | tee ../target/fx-http/F6-T08-build-mp.log
# 临时 local 覆盖后重新 build:h5 + 本地静态服务（临时脚本放 Temp）+ Chrome CDP 取 F6-T04-*

# 6) 收尾：停全部自建进程（8101/静态服务 FREE，MySQL/Redis 存活）
#    → fx6 逻辑删除（SELECT 计数 → UPDATE deleteTime=NOW() → ROW_COUNT）→ 残留 Q2=0
#    → Redis 逐键 DEL（禁 FLUSHDB）→ DB 对账 Q1/Q3/Q4/Q5/Q6
#    → 删除 .env.production.local/临时脚本/凭据文件/c[x]/空目录 → 凭据复扫 → 未 commit
```

证据清单（`target/fx-http/F6-*` 与 `target/f6-backup/`、`target/f6-*.log`）：基线/静态、备份、后端 diff/测试/打包、小程序门禁与 stub 契约、H5 部署态与导出/CORS、knife4j/守卫、上传、回滚、清理对账/凭据复扫、上线检查单与发布回滚记录。敏感信息一律不入证据。

---

## 8. 对后续发布上线阶段的交接备忘（plan 预判，build 定稿）

1. **上线硬前置（EXT-F6-01～08）**：appid 归属确认、微信公众平台 request/uploadFile/downloadFile https 合法域名登记、隐私协议发布、真实 `WX_MINI_APPID/SECRET` 注入与真实 code 联调、`getPhoneNumber` 真机补测（未测前保持入口隐藏）、MP 真机 `openDocument`、生产域名/HTTPS/Nginx/`.env.production` 替换与重新构建、COS 真实凭据注入与 `/file/upload` 正向复验。
2. **发布执行**：沿用 R9 §14 步骤与 `F6-release-checklist.md`；发布前必须重新 `mysqldump` 备份（本轮备份仅证明流程）；禁止设置 `CASP_WX_STUB_ENABLED=true`；生产 env 全表缺失 fail-fast 行为按实测清单执行。
3. **生产配置注意**：CORS 当前为 `allowedOriginPatterns("*")` + `allowCredentials(true)`，上线检查单建议生产收敛到实际 H5 域名（如需修改为另立后端评审）；`CASP_COS_HOST`（若 D-5 批准）与 COS 4 变量必须注入；knife4j 凭据缺省行为按实测结论执行；`CASP_CHECKIN_SECRET` 高熵独立。
4. **已知行为/未改观察项**：OBS-F5-03（并发签到 CAS 40315）、OBS-F5-04（images 数组 50000）、OBS-F5-05（通知空内容/非法分类）；TD-19/TD-20 单实例规避；TD-05 待产品决策；DV-FE-01 导出 POST 改 GET 未实施。
5. **回归资产**：`F5-T03-http-matrix.csv`、`F5-T04/T05` 页面清单、`F5-T07-concurrency.txt`、F6 的 `F6-release-checklist.md`、`F6-T04-*`、`F6-T08-*`、`F6-T09-*`。
6. **环境基线**：DB 活跃 user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426、operation_log 终态仅增、Redis DB2 回基线、8101 已停、MySQL 3306/Redis 6379 存活、未 commit。
