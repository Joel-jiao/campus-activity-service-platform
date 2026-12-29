# 校园活动服务平台（campus-activity-service-platform）

面向高校的活动发布、报名、签到、评价、学分与通知一体化平台，包含 Spring Boot 后端与 uni-app（H5 + 微信小程序）前端。

## 技术栈

- 后端：JDK 1.8 · Spring Boot 2.7.2 · MyBatis-Plus 3.5.2 · MySQL 8 · Redis 5 · Knife4j（Swagger 2.0）· EasyExcel · 腾讯云 COS
- 前端：uni-app（Vue 3 + TypeScript + Vite），H5 与微信小程序双端共用代码

## 目录结构

```
src/                     后端源码（controller / service / mapper / model / job / aop / config）
src/test/                后端测试
src/main/resources/      配置（application*.yml）与 Mapper XML
sql/create_table.sql     表结构归档（禁止在共享/生产库直接执行）
caspUniapp/              前端 uni-app 工程（src/pages 学生端、src/pages-admin 发起人/管理端分包）
doc/                     阶段三件套（plan / task / build）与开发文档
plan.md                  项目总体方案与进度看板
target/                  构建产物与阶段取证（本地目录，不入库）
```

## 本地运行

后端（dev 默认端口 `8101`，context-path `/api`，依赖本机 MySQL 3306 与 Redis 6379）：

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
export CASP_DB_PASSWORD='<本机 MySQL 口令>'   # SEC-08：仓库不提供口令默认值；本地 dev/test 必须显式注入，建议使用强口令
./mvnw.cmd test
./mvnw.cmd package -DskipTests
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar
```

> SEC-08 本地安全口径：`application.yml` 不再包含数据库口令默认值（`CASP_DB_PASSWORD` 空默认）；未注入时应用虽可启动（Hikari 懒连接），但数据库请求会因 `Access denied` 返回 `50000`。本地 dev/test 等非 prod 配置仅允许连接本机数据库（`localhost`/`127.0.0.1`/`::1`，由 `NonProdDataSourceGuard` 启动期校验），禁止误连生产库；SQL 明文日志默认关闭（`NoLoggingImpl`），调试时请本地临时覆盖，禁止提交 SQL 日志配置。环境变量值不要写入仓库、日志或证据文件。

> SEC-10 手机号落库加密：`user.userPhone` 落库为 AES-256-GCM 密文（格式 `v1:` + Base64(12B IV ‖ 密文 ‖ 16B tag)，11 位手机号密文 55 字符），列宽经单独 DDL 评审扩为 `varchar(128)`（增量补丁 `sql/patch_20261224_user_phone_encrypt.sql`，回滚 `sql/rollback_20261224_user_phone_encrypt.sql`；执行前必须先 mysqldump 备份，禁止执行 `sql/create_table.sql`）。生产必须注入 `CASP_PHONE_KEY`（Base64 编码 32 字节密钥，缺省/占位符/非法格式启动期 fail-fast）；密钥轮换期额外注入 `CASP_PHONE_KEY_OLD` 用于解密旧密文，新写入始终使用当前 `key`。存量明文回填/轮换/回滚通过启动参数 `--casp.phone-crypto.migration-mode=encrypt|rotate|decrypt`（默认 `none` 不执行）完成；发布顺序：备份 → 执行扩列补丁 → 注入密钥 → 部署新包 → `encrypt` 回填 → 校验无明文；回滚顺序：`decrypt` 回填明文 → 部署旧包 → 按需执行收窄列回滚补丁。本地 dev 未注入时回落仅限本地开发的默认密钥，生产由守卫拒绝无密钥启动；密钥、密文与手机号不写入日志/证据。

生产环境凭据均通过环境变量注入（数据库、Redis、COS、签到码密钥、Knife4j、微信小程序、手机号加密密钥 `CASP_PHONE_KEY`/`CASP_PHONE_KEY_OLD` 等），缺失时启动 fail-fast，详见 `doc/release/release-checklist.md` 与 `plan.md`（`target/fx-http/F6-release-checklist.md` 为历史证据副本，位于被忽略的 `target/` 目录）。

> 本地 Redis 只在仓库目录之外启动（例如工作目录 `C:\Users\joel\redis\bin`），并关闭 RDB 快照（`save ""`）；禁止在仓库根目录启动 Redis，避免 `dump.rdb` 落入版本库（SEC-03）。

前端（`caspUniapp/`）：

```bash
npm install
npm run dev:h5          # H5 开发
npm run dev:mp-weixin   # 微信小程序开发（需微信开发者工具）
npm run type-check
npm run test            # Vitest 单元测试（tests/unit）
npm run gen:api         # 由后端 /api/v2/api-docs 重新生成接口类型
```

生产构建（P0-01：构建时注入接口地址，仓库不保存正式域名；缺少注入会 fail-fast，示例见 `caspUniapp/.env.production.example`）：

```powershell
$env:VITE_API_BASE_URL_H5 = "https://<正式域名>/api"
$env:VITE_API_BASE_URL_MP = "https://<正式域名>/api"
npm run build:h5
npm run build:mp-weixin
```

> 小程序登录：微信登录（`wx.login` → `/wx/mini/login`）后必须绑定系统内已有学号账号（`/wx/mini/bind`，学号 + 密码）才能进入系统；未绑定用户由 `App.vue` 与 `requireLogin` 双重拦截跳转 `pages/wx-login/index`。需部署侧注入 `CASP_WX_ENABLED=true` 与 `WX_MINI_APPID`/`WX_MINI_SECRET`（缺省 `false` 时 `/wx/**` 返回 `40330`，小程序回退账号密码登录）。

## 多实例部署与定时任务（BUS-04）

- **默认单实例部署**：`ActivityStatusJob`（活动状态流转，每分钟）与 `SignUpAbsentJob`（爽约流转并回补名额，每 5 分钟）随应用启动；单实例下无需额外配置。
- **多实例部署**：
  - 定时任务通过 Redis 分布式锁互斥：`casp:job:lock:activity-status`（TTL 120s）与 `casp:job:lock:signup-absent`（TTL 280s），使用 `SET NX EX` 抢锁、Lua 比对持有者 token 后释放；未抢到锁的实例跳过本轮。
  - Redis 不可用或抢锁异常时任务 **fail-safe 跳过本轮并记录 error 日志**（优先避免多实例重复执行），需为 Redis 配置高可用与告警；业务侧条件 UPDATE / CAS 幂等仍是核心一致性兜底。
  - 登录 token、登录失败限流、`/user/get/vo` 频控、微信会话缓存均存放在 Redis，应用无本地内存态，会话/鉴权可直接多实例部署。
- **报名唯一键 `(activityId,userId,deleteTime)` 运维规则（TD-20）**：
  - 取消后重报必须走业务接口 `POST /api/activitySignUp/add`（应用复用原行、不写 `deleteTime`），禁止手工 INSERT 新行或改 `deleteTime` 伪造重报。
  - 重复历史行/异常活跃重复的清理仅使用受控脚本 [sql/bus04_unique_key_cleanup.sql](sql/bus04_unique_key_cleanup.sql)：只读预览 + 逐行错秒的单条 UPDATE 建议；执行前必须先 `mysqldump` 备份到独立目录；禁止整文件执行、禁止批量统一赋相同 `deleteTime`、禁止 DDL 与物理删除。
  - 唯一键定义本身的 DDL 优化（生成列/条件唯一索引）需另走 DDL 评审专项，不在该脚本范围。

## 文档

- 总体方案与进度看板：[plan.md](plan.md)
- 前端开发文档（接口事实、鉴权、生成器、页面口径）：[doc/2026-12-18/前端开发文档.md](doc/2026-12-18/前端开发文档.md)
- 阶段交付记录：`doc/<yyyy-MM-dd>/`（命名 `<阶段>-<主题>-<HH-mm-ss>-{plan,task,build}.md`）
- 上线检查单（受版本管理、当前唯一有效）：[doc/release/release-checklist.md](doc/release/release-checklist.md)；历史 F6 检查单与发布回滚记录位于 `target/fx-http/`（本地证据，不入库）
- 证据归档索引：[doc/evidence/INDEX.md](doc/evidence/INDEX.md)；归档脚本 `scripts/archive-evidence.ps1`（默认输出到仓库外 `d:\Code\campus-activity-service-platform-evidence\<yyyyMMdd-HHmmss>`，敏感命中文件剔除并登记，不提交 Git）

## 项目约束

- 零 DDL：表结构默认以 `sql/create_table.sql` 与真实库为准，禁止在共享/生产库执行建表脚本；SEC-10 的 `sql/patch_20261224_user_phone_encrypt.sql` 为经单独评审的增量扩列补丁（含回滚脚本与备份前置），其余改动仍需另立评审。
- 零物理删除：数据清理只走逻辑删除（`deleteTime`）。
- 凭据不入库：密钥、token、口令只通过环境变量注入，不写入仓库、日志或证据文件。
