# 校园活动服务平台 · 上线检查单（唯一有效版本，ENG-08）

> 本文件受版本管理，取代历史 `target/fx-http/F6-release-checklist.md`（该副本位于被 `.gitignore` 忽略的 `target/` 下，仅作历史证据，不随仓库保存）。
> 基线：根 `plan.md` v3.10.27（2026-12-29）；业务接口 **68**；api-docs **68 键**；前端 **20 页**（主包 9 含 `pages/wx-login` + `pages-admin` 11）；后端全量测试 **254（254 执行 + 0 skip）**；前端单测 **34/34**。

---

## 1. 当前基线（发布核对口径）

| 项 | 口径 |
| --- | --- |
| 鉴权与角色 | 双通道 `X-Login-Token`（Redis `casp:auth:token:{token}`）+ HttpSession 兜底；四角色 `user/host/admin/ban`；全局中间件 `RoleAccessInterceptor` + `RoleAccessPolicyRegistry` 68 条白名单（未登记 fail-closed）；角色不足/封禁/非法角色 **HTTP 403 + `code=40300`**，匿名 **HTTP 200 + `code=40100`**；角色变更同事务写 `operation_log`（操作人/时间/原角色/目标角色） |
| 小程序登录 | 小程序静默 `wx.login` → `POST /wx/mini/login`；`needBind=true` 时必须经 `pages/wx-login` 绑定系统内已有学号账号（`POST /wx/mini/bind`，学号+密码）才能进入系统（`App.vue` + `requireLogin` 双重拦截）；手机号授权入口保持关闭；开关 `CASP_WX_ENABLED` 默认 `false`（关闭时 `/wx/**` 返回 `40330`，小程序回退账号密码登录） |
| 活动生命周期 | host 发布 → `status=0` 待审核（公开不可见）→ admin 审核 `0→1` 公开；`POST /activity/shelf` 下架 `1→5`（通知报名人）/ 上架 `5→0` 待审核；非法状态 `40311`；属主越权 `40310` |
| 上传 | `POST /file/upload`：三类 biz（头像 ≤1MB、封面/评价 ≤5MB）；仅 `jpeg/jpg/png/webp`（禁 svg）；文件头魔数校验；文件名 `8位随机.小写后缀`；返回 `CASP_COS_HOST + 路径` |
| 手机号落库加密 | `user.userPhone varchar(128)` 存 AES-256-GCM 密文（`v1:` + Base64(12B IV ‖ 密文 ‖ 16B tag)）；接口按授权视角回显明文或 `null`；`CASP_PHONE_KEY` 生产必填（Base64 32 字节），轮换期 `CASP_PHONE_KEY_OLD` |
| 签到与一致性 | 6 位动态签到码（无状态时间片 HMAC，仅活动发起人/管理员可查）；并发/重复签到统一 `40316`，其他状态变更 `40315`；爽约 Job 同事务释放名额；名额单条条件更新 CAS；定时 Job Redis 分布式锁（`casp:job:lock:activity-status` 120s / `casp:job:lock:signup-absent` 280s，多实例互斥，Redis 异常 fail-safe 跳过） |
| 请求体与校验 | `HttpMessageNotReadableException` 全局映射 `40000`「请求参数格式错误」；通知群发正文必填非空白 ≤1024；非法活动分类 `40000`；`/user/get/vo` 视角裁剪 + 账号 60 次/IP 120 次每 60 秒频控；登录失败账号 5 次/IP 20 次锁定 10 分钟 |
| CORS | 白名单 `casp.cors.allowed-origin-patterns`（默认仅 `http://localhost:*`、`http://127.0.0.1:*`），仅暴露 `Content-Disposition`；禁止通配符 `*` + 凭证模式 |
| 日志与脱敏 | SQL 明文日志默认关闭（`NoLoggingImpl`）；操作日志手机号打码；凭据/密钥/token/手机号不写入日志与证据 |
| 数据与运维 | 零 DDL（除已单独评审的 `sql/patch_20261224_user_phone_encrypt.sql`、`sql/patch_20261224_core_align.sql` 及对应回滚脚本）；零物理删除（仅 `deleteTime` 逻辑删除）；唯一键运维见 `sql/bus04_unique_key_cleanup.sql` |

---

## 2. 必填环境变量全表

> 凭据只通过部署环境注入，禁止写入仓库、镜像、日志或证据文件。缺失行为以代码实测为准。

| 环境变量 | 必需场景 | 默认值 | 缺失/非法行为 | 说明 |
| --- | --- | --- | --- | --- |
| `CASP_DB_URL` | prod 必填 | dev: `jdbc:mysql://localhost:3306/casp_db` | prod 缺失启动 fail-fast（`ProdStartupGuard`）；非 prod 仅允许本机主机（`NonProdDataSourceGuard`） | MySQL JDBC URL |
| `CASP_DB_USERNAME` | prod 必填 | dev: `root` | 同上 fail-fast | 数据库账号 |
| `CASP_DB_PASSWORD` | prod 必填（dev/test 亦须注入） | 无默认（空） | prod 缺失 fail-fast；dev 缺失连接失败 `Access denied`（`50000`） | 数据库口令 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | prod 按实际 | `localhost` / `6379` / 空 | 连接失败影响登录态/限流/分布式锁（Job fail-safe 跳过） | Redis 5+ |
| `CASP_REDIS_DATABASE` | 可选 | prod/test: `1`；dev: `2` | — | 业务缓存分库 |
| `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` | H5 与 API 不同源时必填 | `http://localhost:*,http://127.0.0.1:*` | 未注入时非本机来源浏览器请求被 403 | 逗号分隔多个来源；同源部署可留空 |
| `CASP_KNIFE4J_USERNAME` / `CASP_KNIFE4J_PASSWORD` | prod 必填（`knife4j.basic.enable=true`） | 无 | 缺失/占位符/未开 basic 启动 fail-fast（`Knife4jProdGuardConfig`） | 接口文档 Basic 认证强凭据 |
| `CASP_COS_ACCESS_KEY` / `CASP_COS_SECRET_KEY` / `CASP_COS_REGION` / `CASP_COS_BUCKET` | prod 必填 | dev 占位 `xxx` | prod 缺失启动 fail-fast（`CosClientConfig`）；dev 合法上传返回 `50000` | 腾讯云 COS |
| `CASP_COS_HOST` | 建议 | dev `https://yupi.icu` | 未注入时返回 URL 域名可能不可访问 | 上传返回 URL 前缀域名 |
| `WX_MINI_APPID` / `WX_MINI_SECRET` | `CASP_WX_ENABLED=true` 时必填 | 空 | prod 开启小程序但缺失启动 fail-fast（`WxMiniConfig`） | 小程序 appid `wxb777aa786d0e9363`（归属待 FUNC-04 确认） |
| `CASP_WX_ENABLED` | 开启小程序功能时 | `false` | 关闭时 `/wx/**` 返回 `40330` | 小程序灰度开关 |
| `CASP_WX_STUB_ENABLED` | 仅测试/取证 | `false` | prod 为 `true` 启动 fail-fast（`WxMiniConfig`） | 生产必须 `false` |
| `CASP_PHONE_KEY` | prod 必填 | dev 本地开发默认密钥 | prod 缺失/占位符/非法 Base64/非 32 字节启动 fail-fast（`PhoneCryptoManager`） | Base64 编码 32 字节 AES-256-GCM 密钥 |
| `CASP_PHONE_KEY_OLD` | 密钥轮换期可选 | 空 | 非法格式启动 fail-fast | 仅用于解密旧密文；新写入始终用 `CASP_PHONE_KEY` |
| `CASP_CHECKIN_SECRET` | prod 必填 | dev 本地开发默认值 | prod 为空启动 fail-fast（`CheckInCodeManager`） | 签到码 HMAC 高熵密钥 |
| `VITE_API_BASE_URL_H5` / `VITE_API_BASE_URL_MP` | 生产前端构建必填（构建时注入） | 空（`.env.production` 不保存正式域名） | `caspUniapp/scripts/build.mjs` 缺失/占位/非 URL 即非 0 退出（fail-fast） | 前端构建时注入接口地址；示例见 `caspUniapp/.env.production.example` |

---

## 3. 发布顺序（按序执行）

1. **备份**：`mysqldump --login-path=<生产只读备份账号> casp_db` 到独立目录并记录大小/SHA256；校验 `Dump completed`。
2. **DDL（仅已评审补丁）**：按需执行 `sql/patch_20261224_user_phone_encrypt.sql`（`user.userPhone` 扩为 `varchar(128)`）；CORE 字段补丁 `sql/patch_20261224_core_align.sql` 按其记录状态执行；**禁止执行 `sql/create_table.sql`**。
3. **注入密钥与环境变量**：按 §2 全表注入（含 `CASP_PHONE_KEY`；轮换期加 `CASP_PHONE_KEY_OLD`；启用小程序时注入 `CASP_WX_ENABLED=true` 与 `WX_MINI_APPID`/`WX_MINI_SECRET`）。
4. **部署新包**：后端发布本次构建产物（`mvnw.cmd package -DskipTests` 生成的 jar）；前端按构建时注入重新构建双端包并部署（PowerShell）：
   ```powershell
   $env:VITE_API_BASE_URL_H5 = "https://<正式域名>/api"; npm run build:h5
   $env:VITE_API_BASE_URL_MP = "https://<正式域名>/api"; npm run build:mp-weixin
   ```
5. **手机号回填**：以 `--casp.phone-crypto.migration-mode=encrypt` 启动执行一次存量明文回填，日志仅记录处理条数；完成后改回默认 `none` 重启；校验无 `userPhone` 非 `v1:` 明文行。
6. **账号口令处置（P0-06）**：生产禁止导入 `sql/demo_data.sql` / `sql/demo_data_v2.sql`；保留的管理/初始账号必须在上线前改为强口令（`sql/create_table.sql` 种子 `admin`/`2023010101`/`host` 默认口令为 `12345678`，禁止沿用）；核验 `SELECT userAccount,userRole FROM user WHERE deleteTime IS NULL` 无演示/测试账号残留。
7. **验收**：启动日志无 ERROR、`/api/v2/api-docs` 键数 68（需 Basic 认证）、`/api/activityCategory/list` `code=0`、四角色权限与登录链路冒烟、小程序微信登录与绑定学号链路、上传/导出/通知按端回归。

---

## 4. 回滚顺序

1. **手机号回滚（如已加密且需回旧包）**：以 `--casp.phone-crypto.migration-mode=decrypt` 回填明文并校验无 `v1:%` 行；
2. **回滚应用**：部署上一版本 jar；
3. **按需收窄列**：执行 `sql/rollback_20261224_user_phone_encrypt.sql`（要求已 decrypt 且无 `v1:%` 行）；
4. **验证**：启动日志、分类接口、登录与核心链路冒烟；记录回滚耗时与校验结果。

---

## 5. 外部前置解除判据（FUNC-01～10）

> 以下项不是代码漏洞，未满足前对应端不得发布；状态与 `当前项目漏洞或缺陷.md` §3 同步。

| 编号 | 项 | 解除判据 |
| --- | --- | --- |
| **FUNC-01** | 小程序微信登录与学号绑定 | 发布隐私协议；确认真实 appid/secret；部署侧注入 `CASP_WX_ENABLED=true` 与 `WX_MINI_APPID`/`WX_MINI_SECRET`；真机联调微信登录（`wx.login` → `/wx/mini/login`）与绑定系统已有学号账号（`/wx/mini/bind`）通过；未绑定用户被强制停留在 `pages/wx-login/index` 绑定页（手机号授权入口保持关闭，非必需） |
| **FUNC-02** | 真实 COS 凭据与正向上传 | 注入 `CASP_COS_*` 与 `CASP_COS_HOST`；合法上传返回 URL 且可访问；头像/封面/评价图三类回归通过 |
| **FUNC-03** | 生产域名与 H5/接口地址 | 确定正式 HTTPS 域名与 Nginx 反代；构建时注入 `VITE_API_BASE_URL_H5` / `VITE_API_BASE_URL_MP` 重新构建双端包（仓库 `.env.production` 不保存正式域名）；H5 部署态回归通过 |
| **FUNC-04** | 小程序 appid 归属与合法域名 | 账号方确认 `wxb777aa786d0e9363` 归属；微信公众平台登记 request/upload/download 合法域名；真机请求不被拦截 |
| **FUNC-05** | 小程序真机导出打开 | 真机回归导出 xlsx 后 `openDocument` 可正常打开 |
| **FUNC-06** | 生产 CORS 白名单注入 | 按实际 H5 域名注入 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`；浏览器跨域请求正常（同源可留空） |
| **FUNC-07** | 生产 Knife4j 强凭据 | 注入强 `CASP_KNIFE4J_USERNAME/PASSWORD`；prod 启动成功且 api-docs 401/401/200 |
| **FUNC-08** | 小程序模拟器 20 页回归 | 主包 9（含 `pages/wx-login`）+ `pages-admin` 11 = 20 页在微信开发者工具模拟器逐页冒烟并留存证据（2026-12-29 恢复 `wx-login` 页面后产物核对主包 9 + 分包 11；模拟器逐页回归仍未产出证据，保持未完成） |
| **FUNC-09** | `manifest.json` 平台配置确认 | 核对 `mp-weixin.appid=wxb777aa786d0e9363` 与构建产物 `project.config.json` 一致；顶层 `appid` 为 DCloud 应用标识，空值告警不影响小程序上传，发布前与 FUNC-04 一并向账号方确认 |
| **FUNC-10** | 凭据/密钥零泄漏复扫与生产注入 | 仓库复扫无真实凭据/密钥/手机号泄漏（2026-12-27 本地复扫：52 命中均为测试虚构号段与历史文档占位/旧默认说明）；生产环境按 §2 注入并二次复扫 |

---

## 6. 工程债登记（保持未关闭）

| 编号 | 项 | 现状与建议 |
| --- | --- | --- |
| **ENG-05** | `operation_log` 只增不清理 | 无 `deleteTime`、只追加；当前活跃行数见 `target/def-backup/baseline.txt`（2026-12-27 基线 329，全量测试后只增）；建议保留期 + 归档表/冷表方案另立 DDL 评审专项，禁止物理删除与未评审 DDL |
| **ENG-06** | 测试/演示同库同表 | 夹具前缀规范：`def`/`sec`/`bus`/`rbac`/`r8` 等；清理仅逻辑删除并复扫残留 0；只读残留检测示例：`SELECT COUNT(*) FROM user WHERE userAccount LIKE 'def%' AND deleteTime IS NULL;`；建议后续独立测试库与只读账号 |
| **ENG-09** | 测试中间件强依赖 | 测试仍直连本机 MySQL/Redis；H2/Testcontainers 与 CI 化需单独评估（MySQL `FOR UPDATE`/CAS/唯一键与 Redis Lua 不可移植） |

---

## 7. 验收命令（速查）

```powershell
# 后端
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
$env:CASP_DB_PASSWORD="<本机口令>"   # 不写入仓库/日志
.\mvnw.cmd test
.\mvnw.cmd package -DskipTests

# 前端
cd caspUniapp
npm run test
npm run type-check
$env:VITE_API_BASE_URL_H5="https://<正式域名>/api"
$env:VITE_API_BASE_URL_MP="https://<正式域名>/api"
npm run build:h5
npm run build:mp-weixin

# 证据归档（仓库外）
powershell -ExecutionPolicy Bypass -File scripts\archive-evidence.ps1

# 只读对账
mysql --login-path=<账号> casp_db -e "SELECT COUNT(*) FROM notification WHERE deleteTime IS NULL; SELECT COUNT(*) FROM operation_log;"
```
