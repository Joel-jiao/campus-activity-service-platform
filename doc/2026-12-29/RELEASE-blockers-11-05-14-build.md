# 校园活动服务平台 · 上线阻塞项正式评估

| 项目 | 内容 |
| --- | --- |
| 轮次 | RELEASE-blockers-11-05-14 |
| 日期 | 2026-12-29 |
| 类型 | 只读评估 + 正式评估文档交付（未改业务代码/配置/SQL，未写库，未 commit） |
| 评估对象 | 分支 `feature/p0-baseline`，HEAD `26636e2`，工作区 17 项未提交改动；后端 177 个 Java 源文件 / 12 个 Controller / 68 个业务接口；前端 19 页（主包 8 + `pages-admin` 11） |
| 依据 | [plan](./RELEASE-blockers-11-05-14-plan.md) · [task](./RELEASE-blockers-11-05-14-task.md) · [release-checklist.md](../release/release-checklist.md) · [当前项目漏洞或缺陷.md](../../当前项目漏洞或缺陷.md) · 本轮实跑输出 |
| **评估结论** | **当前不可直接上线（No-Go）**。核心业务、安全修复与前端双端构建已基本就绪；但仍有 7 项 P0 硬阻塞（生产域名占位、发布基线不干净、小程序登录取舍未定、生产凭据与 COS 未注入、数据库发布步骤未执行、初始/演示口令未处置、小程序平台前置未闭环），逐项解除后方可进入发布窗口 |

---

## 1. 评估结论摘要

| 判定维度 | 结论 | 说明 |
| --- | --- | --- |
| 代码功能与安全 | ✅ 基本具备 | SEC-01～SEC-10 安全漏洞全部关闭、BUS-01～BUS-04 业务缺陷全部关闭；68 端点 + 四角色全局权限拦截 + 手机号落库加密 + 签到/名额一致性均有测试与取证 |
| 前端可构建性 | ✅ 当前工作区通过 | 本轮实跑 `type-check`、`build:h5`、`build:mp-weixin` 均 EXIT=0 |
| 自动化测试 | ⚠️ 部分失败 | 后端最后一次记录 254/254 通过（2026-12-27，本地 MySQL/Redis）；前端本轮实跑 **23/33 通过，`auth.spec.ts` 10 项失败** |
| 发布基线 | ❌ 不干净 | 17 项未提交改动；文档/检查单与代码不一致（仍按 20 页含 `wx-login` 描述，实际 19 页且该页已删除） |
| 生产配置与凭据 | ❌ 未就绪 | `.env.production` 仍为占位域名；生产 env / 真实 COS 凭据未注入、上传未正向验证 |
| 数据发布 | ❌ 未执行 | 生产库备份、3 个已评审补丁、手机号加密回填未执行；种子/演示账号默认口令 `12345678` 未处置 |
| 小程序平台侧 | ❌ 未闭环 | appid 归属、合法域名、隐私协议、真机导出打开、模拟器回归未完成 |
| **总判定** | **No-Go** | 解除 §3 的 P0-01～P0-07 并通过 §7 验收门禁后可转 Go |

---

## 2. 已具备的上线基础（核实证据）

| 项 | 证据 |
| --- | --- |
| 后端能力 | 177 个 Java 源文件、12 个 Controller、68 个业务接口；四角色 `user/host/admin/ban` + 全局 `RoleAccessInterceptor` / `RoleAccessPolicyRegistry`（未登记端点 fail-closed）；签到 CAS、爽约同事务回补名额、定时任务 Redis 分布式锁、`/user/get/vo` 视角裁剪与频控、登录失败限流、上传魔数校验、CORS 白名单、手机号 AES-256-GCM 落库加密 |
| 缺陷关闭 | [当前项目漏洞或缺陷.md](../../当前项目漏洞或缺陷.md#L19) 记录未关闭 13 项 = 低 3（ENG-05/06/09）+ 发布前置 10（FUNC-01～10）；高 0 / 中 0，§2 无未关闭安全漏洞、§4 无未关闭业务缺陷 |
| 后端测试基线 | [release-checklist.md](../release/release-checklist.md#L4) 基线：后端全量测试 254（254 执行 + 0 skip）0 Fail/0 Err（2026-12-27 DEFECT-closeout）；本轮未改动后端代码，未重跑（本地 MySQL/Redis 当前未启动） |
| 前端构建 | 本轮实跑：`npm run type-check` EXIT=0；`npm run build:h5` EXIT=0；`npm run build:mp-weixin` EXIT=0 |
| 发布手册 | [release-checklist.md](../release/release-checklist.md) 已受版本管理：基线、17 项环境变量全表、发布顺序、回滚顺序、FUNC-01～10 解除判据、ENG 登记、验收命令 |
| 生产守卫 | `application-prod.yml` 对 DB / COS / Knife4j / 签到码密钥使用无默认值占位；`ProdStartupGuard`、`NonProdDataSourceGuard`、`Knife4jProdGuardConfig`、`CosClientConfig`、`PhoneCryptoManager`、`WxMiniConfig`、`CheckInCodeManager` 在 prod 缺关键配置时启动 fail-fast |

---

## 3. 上线阻塞项清单（P0）

### P0-01 生产前端接口地址仍为占位域名

| 项 | 内容 |
| --- | --- |
| 证据 | [.env.production](file:///d:/Code/campus-activity-service-platform/caspUniapp/.env.production#L1-L3)：`VITE_API_BASE_URL_H5=https://<待定域名>/api`、`VITE_API_BASE_URL_MP=https://<待定域名>/api` |
| 影响 | H5 与小程序均无法构建出可用的生产包；H5 部署后请求全部失败 |
| 解除判据 | 确定正式 HTTPS 域名与 Nginx 反代方案 → 替换 `.env.production` 两行 → 重新构建双端包 → H5 部署态回归通过（对应 FUNC-03） |
| 责任方 | 项目方/运维提供域名与部署环境 |

### P0-02 发布基线不干净：未提交改动 + 前端单测失败 + 文档与代码不一致

| 项 | 内容 |
| --- | --- |
| 证据 | ① `git status --porcelain` 共 17 项：14 个已修改文件（`App.vue`、`pages.json`、`login/index.vue`、`mine/index.vue`、`utils/auth.ts`、`casp-theme.scss`、`plan.md`、8 个 `pages-admin` 页面）、1 个删除（`pages/wx-login/index.vue`）、2 个未跟踪（`components/UserPickerPopup.vue`、`doc/2026-12-29/`）；② 本轮 `npm run test`：3 个测试文件，**23 passed / 10 failed**，全部失败在 [auth.spec.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/tests/unit/auth.spec.ts#L5-L31)（仍引用已删除的 `wxEntry` 与 40330/40331/40337 分支，报错 `Cannot set properties of undefined (setting 'visible')`）；③ [pages.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages.json) 实际 19 页（主包 8 + 分包 11），而 [release-checklist.md](../release/release-checklist.md#L4) 与 [plan.md](../../plan.md) 仍按 20 页（主包 9，含 `pages/wx-login`）描述 |
| 影响 | 无法确定“发布的是哪个版本”；单测红灯不能作为发布门禁；文档口径与实际页面/错误码处理不一致，易误导发布与回归 |
| 解除判据 | ① 明确 P0-03 决策后同步修复 `auth.spec.ts`（删除 wx 分支断言或恢复对应实现），`npm run test` 全绿；② 更新 `plan.md`、`release-checklist.md`（页数、FUNC-01/FUNC-08 口径）；③ 清理死代码（`api/modules/wx.ts`、`stores/user.ts` 的 `needBind` 视决策保留或删除）；④ 全部改动提交并打发布 tag，从干净 commit 构建发布包 |
| 责任方 | 开发 |

### P0-03 小程序登录方案未最终定稿（代码已移除微信登录，文档仍按微信登录描述）

| 项 | 内容 |
| --- | --- |
| 证据 | 工作区已删除 `caspUniapp/src/pages/wx-login/index.vue`，[App.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/App.vue) 移除 `wx.login` 静默登录与 `needBind` 跳转，[utils/auth.ts](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/utils/auth.ts) 移除 40330/40331/40337 分支；[login/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/login/index.vue) 仅保留账号 + 密码登录；后端 `/wx/**` 5 个端点仍保留，`casp.wx.enabled` 默认 `false`（关闭时返回 `40330`）；[release-checklist.md](../release/release-checklist.md#L74) 的 FUNC-01 仍按“放开 `wx-login/index.vue` 入口”描述 |
| 影响 | 小程序端当前只能账号密码登录；若产品仍要求微信一键登录/手机号绑定，则功能缺失；若确认放弃，需同步文档并清理残留代码/端点策略 |
| 解除判据 | 产品侧书面确认：① 保留现状（仅账号密码登录）→ 同步 `plan.md`/检查单/漏洞清单 FUNC-01 口径，前端清理 `api/modules/wx.ts`、`stores/user.ts.needBind`，确认 `CASP_WX_ENABLED=false`；或 ② 恢复微信登录 → 恢复页面与静默登录、按 FUNC-01 完成隐私协议与真机联调 |
| 责任方 | 产品/项目方决策 + 开发落地 |

### P0-04 生产环境变量与真实凭据未注入，COS 上传未正向验证

| 项 | 内容 |
| --- | --- |
| 证据 | [application-prod.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application-prod.yml) 中 `CASP_DB_URL/USERNAME/PASSWORD`、`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`、`CASP_KNIFE4J_USERNAME/PASSWORD`、`CASP_CHECKIN_SECRET` 均无默认值；[release-checklist.md](../release/release-checklist.md#L28-L44) 列出 17 项变量；漏洞清单 FUNC-02 记录真实 COS 凭据未注入、合法上传在校验通过后返回 `50000`；本轮环境无本地 MySQL/Redis/8101 监听，无法做运行态复验 |
| 影响 | 缺任一必需变量将导致 prod 启动 fail-fast 或功能不可用；头像/封面/评价图片在线上无法上传与访问 |
| 解除判据 | ① 按检查单 §2 注入全部生产变量（含 `CASP_PHONE_KEY` Base64 32 字节、`CASP_CORS_ALLOWED_ORIGIN_PATTERNS`、`CASP_COS_HOST`）；② prod 启动成功，日志无 ERROR；③ 注入真实 COS 凭据后 `/file/upload` 三类 biz 正向上传返回可访问 URL（FUNC-02/06/07/10 同步关闭）；④ 凭据不入库/日志/证据 |
| 责任方 | 运维/项目方提供凭据，开发配合验证 |

### P0-05 生产数据库发布步骤未执行

| 项 | 内容 |
| --- | --- |
| 证据 | 发布补丁位于 `sql/`：`patch_20261224_user_phone_encrypt.sql`（`user.userPhone` 扩为 `varchar(128)`）、`patch_20261224_core_align.sql`（CORE 15 列等）、`patch_20261227_activity_status_comment.sql`（仅状态注释），均附对应 `rollback_*.sql`；[release-checklist.md](../release/release-checklist.md#L48-L56) 规定顺序：备份 → 补丁 → 注入密钥 → 部署新包 → `migration-mode=encrypt` 回填 → 校验无明文；仓库无生产执行记录，当前本机 MySQL 未启动、无生产库连接 |
| 影响 | 新包依赖新列（如 `userPhone varchar(128)` 与 CORE 列），未打补丁直接部署会出现 SQL 异常；存量手机号未回填则与新包密文口径不一致 |
| 解除判据 | 在生产按检查单 §3 逐项执行并留证：`mysqldump` 备份到独立目录并校验 `Dump completed` → 按需执行已评审补丁（**禁止执行 `sql/create_table.sql`**）→ 注入 `CASP_PHONE_KEY` → 部署 jar → `--casp.phone-crypto.migration-mode=encrypt` 回填 → 校验 `userPhone` 无 `v1:` 以外明文；回滚按 §4 `decrypt` → 旧包 → 收窄列 |
| 责任方 | 运维/DBA 执行，开发值守 |

### P0-06 初始账号与演示数据弱口令未处置

| 项 | 内容 |
| --- | --- |
| 证据 | [create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L330-L342) 种子账号 `admin` / `2023010101` / `host` 统一 BCrypt 口令 `12345678`；[demo_data_v2.sql](file:///d:/Code/campus-activity-service-platform/sql/demo_data_v2.sql#L13-L31) 演示账号统一口令 `12345678`（脚本注释提示“上线前请修改”） |
| 影响 | 生产若沿用种子/演示账号且不改口令，存在后台被接管风险（`admin` 为系统管理员） |
| 解除判据 | 生产禁止导入 `demo_data.sql` / `demo_data_v2.sql`；保留的必要管理账号上线前强制修改为强口令并记录（不写入仓库/证据）；确认无测试/演示账号残留 |
| 责任方 | 运维/项目方 |

### P0-07 小程序平台前置与真机项未闭环

| 项 | 内容 |
| --- | --- |
| 证据 | [release-checklist.md](../release/release-checklist.md#L70-L83) FUNC-04/05/08/09：`wxb777aa786d0e9363` 归属未确认、request/upload/download 合法域名未登记、隐私协议未发布；真机导出 xlsx 打开（FUNC-05）未验证；模拟器回归未产出证据（FUNC-08，且口径需从 20 页改为 19 页）；`manifest.json` 顶层 `appid` 为空仅产生 DCloud 告警（不影响小程序上传） |
| 影响 | 小程序真机请求被拦截/无法登录或上传；导出文件可能无法打开；无法证明全部页面回归通过 |
| 解除判据 | 账号方确认 appid 归属并登记三类合法域名、发布隐私协议；真机完成登录/报名/签到/上传/导出打开回归；微信开发者工具逐页回归 19 页并留存证据 |
| 责任方 | 账号方/项目方 + 开发 |

---

## 4. 外部前置 FUNC-01～FUNC-10 状态对照

| 编号 | 项 | 文档状态 | 2026-12-29 核对结论 |
| --- | --- | --- | --- |
| FUNC-01 | 小程序手机号登录/绑定 | 发布前置 | **口径已变化**：工作区已删除 `pages/wx-login/index.vue` 并移除前端 wx 登录调用；需按 P0-03 决策重写该项或关闭 |
| FUNC-02 | 真实 COS 凭据与正向上传 | 发布前置 | 未解除；真实凭据未注入、正向未验证 |
| FUNC-03 | 生产域名与 H5/接口地址 | 发布前置 | 未解除；`.env.production` 仍为 `https://<待定域名>/api` |
| FUNC-04 | 小程序 appid 归属与合法域名 | 发布前置 | 未解除；无账号方确认记录 |
| FUNC-05 | 小程序真机导出打开 | 发布前置 | 未解除；仅模拟器调用链验证 |
| FUNC-06 | 生产 CORS 白名单注入 | 发布前置 | 未解除；`CorsConfig` 默认仅 `localhost`/`127.0.0.1`，生产需注入 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` |
| FUNC-07 | 生产 Knife4j 强凭据 | 发布前置 | 未解除；守卫已 fail-fast，部署仍须注入 `CASP_KNIFE4J_USERNAME/PASSWORD` |
| FUNC-08 | 小程序模拟器 20 页回归 | 未完成 | 未完成；页面数应更新为 19（主包 8 + 分包 11） |
| FUNC-09 | `manifest.json` 平台配置确认 | 未完成 | 与 FUNC-04 一并确认；`mp-weixin.appid=wxb777aa786d0e9363` 与产物一致 |
| FUNC-10 | 凭据/密钥零泄漏复扫与生产注入 | 发布前置 | 未解除；生产 env 注入后需二次复扫 |

---

## 5. 生产环境变量与凭据清单

来源：[release-checklist.md](../release/release-checklist.md#L28-L44)。凭据只通过部署环境注入，禁止写入仓库、镜像、日志或证据文件。

| 环境变量 | 必需场景 | 缺失/非法行为 | 当前状态 |
| --- | --- | --- | --- |
| `CASP_DB_URL` | prod 必填 | `ProdStartupGuard` 启动 fail-fast | 未注入 |
| `CASP_DB_USERNAME` | prod 必填 | 同上 | 未注入 |
| `CASP_DB_PASSWORD` | prod 必填（dev/test 亦须注入） | prod fail-fast；dev 连接失败 `50000` | 未注入 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | prod 按实际 | 登录态/限流/分布式锁受影响 | 未注入 |
| `CASP_REDIS_DATABASE` | 可选 | 默认 prod/test `1`、dev `2` | 默认可用 |
| `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` | H5 与 API 不同源时必填 | 默认仅本机来源，跨域 403 | 未注入 |
| `CASP_KNIFE4J_USERNAME` / `CASP_KNIFE4J_PASSWORD` | prod 必填 | `Knife4jProdGuardConfig` 启动 fail-fast | 未注入 |
| `CASP_COS_ACCESS_KEY` / `CASP_COS_SECRET_KEY` / `CASP_COS_REGION` / `CASP_COS_BUCKET` | prod 必填 | `CosClientConfig` 启动 fail-fast | 未注入 |
| `CASP_COS_HOST` | 建议 | 返回 URL 域名可能不可访问 | 未注入 |
| `WX_MINI_APPID` / `WX_MINI_SECRET` | `CASP_WX_ENABLED=true` 时必填 | prod 开启小程序但缺失启动 fail-fast | 视 P0-03 决策 |
| `CASP_WX_ENABLED` | 开启小程序功能时 | 关闭时 `/wx/**` 返回 `40330` | 默认 `false` |
| `CASP_WX_STUB_ENABLED` | 仅测试 | prod 为 `true` 启动 fail-fast | 默认 `false` |
| `CASP_PHONE_KEY` | prod 必填 | `PhoneCryptoManager` 启动 fail-fast | 未注入 |
| `CASP_PHONE_KEY_OLD` | 密钥轮换期可选 | 非法格式启动 fail-fast | 按需 |
| `CASP_CHECKIN_SECRET` | prod 必填 | `CheckInCodeManager` 启动 fail-fast | 未注入 |

---

## 6. 生产发布执行顺序与回滚顺序

### 6.1 发布顺序（严格按序）

1. **备份**：`mysqldump --login-path=<生产只读备份账号> casp_db` 到独立目录，记录大小/SHA256，校验 `Dump completed`。
2. **DDL（仅已评审补丁）**：按需执行 `sql/patch_20261224_user_phone_encrypt.sql`、`sql/patch_20261224_core_align.sql`、`sql/patch_20261227_activity_status_comment.sql`；**禁止执行 `sql/create_table.sql`**。
3. **注入密钥与环境变量**：按 §5 全表注入（含 `CASP_PHONE_KEY`；轮换期加 `CASP_PHONE_KEY_OLD`）。
4. **部署新包**：使用从干净发布 commit 重新构建的 jar（`./mvnw.cmd package -DskipTests`），以 `--spring.profiles.active=prod` 启动。
5. **手机号回填**：以 `--casp.phone-crypto.migration-mode=encrypt` 启动执行一次存量明文回填，完成后改回 `none` 重启；校验无 `userPhone` 非 `v1:` 明文行。
6. **账号口令处置**：确认生产无演示数据，修改全部初始/管理账号口令为强口令（见 P0-06）。
7. **验收**：启动日志无 ERROR、`/api/v2/api-docs` 68 键（Basic 认证）、`/api/activityCategory/list` `code=0`、四角色权限与登录链路冒烟、上传/导出/通知按端回归（见 §7）。

### 6.2 回滚顺序

1. **手机号回滚（如已加密且需回旧包）**：以 `--casp.phone-crypto.migration-mode=decrypt` 回填明文并校验无 `v1:%` 行；
2. **回滚应用**：部署上一版本 jar；
3. **按需收窄列**：执行 `sql/rollback_20261224_user_phone_encrypt.sql`（要求已 decrypt 且无 `v1:%` 行）；
4. **验证**：启动日志、分类接口、登录与核心链路冒烟；记录回滚耗时与校验结果。

---

## 7. 上线前 Go/No-Go 验收门禁

| 门禁 | 判据 | 当前 |
| --- | --- | --- |
| G-1 发布基线 | 全部改动已提交并打发布 tag；`git status` 干净；从该 commit 构建产物 | ❌ |
| G-2 自动化测试 | 后端全量测试 0 Fail/0 Err（254 基线）；前端 `npm run test` 全绿；`type-check` + 双端 build EXIT=0 | ❌（前端 23/33） |
| G-3 生产前端配置 | `.env.production` 为正式 HTTPS 域名；H5 部署态回归通过；小程序包重新构建 | ❌ |
| G-4 生产凭据 | 检查单 §2 全部必需 env 注入；prod 启动成功无 ERROR；api-docs 68 键且 Basic 认证 401/401/200 | ❌ |
| G-5 上传正向 | 注入真实 COS 后头像/封面/评价三类上传返回可访问 URL（FUNC-02） | ❌ |
| G-6 数据库发布 | 备份 → 已评审补丁 → 部署 → `encrypt` 回填 → 无明文校验全部留证 | ❌ |
| G-7 账号安全 | 无演示数据；初始/管理账号口令已改强口令；无测试账号残留 | ❌ |
| G-8 权限与核心链路 | 四角色权限、登录/报名/签到/评价/学分/通知/导出冒烟通过 | 待生产环境复验 |
| G-9 小程序平台 | appid 归属、三类合法域名、隐私协议、真机登录/上传/导出打开、19 页回归证据齐备（或按 P0-03 确认仅账号密码登录并同步文档） | ❌ |
| G-10 安全复扫 | 仓库与发布产物无真实凭据/密钥/手机号泄漏；SEC-03 旧归档私有仓已由账号方删除 | 待复扫 |

---

## 8. 非阻塞技术债与运维建议（P2）

| 项 | 说明 | 建议 |
| --- | --- | --- |
| 登录页调试输出 | [login/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/login/index.vue#L15-L18) 登录后显示 `code` / `message` 文本 | 上线前顺手移除该 `.result` 区块 |
| 死代码 | 删除 `wx-login` 后 `src/api/modules/wx.ts`、`src/api/index.ts` 的 wx 导出、`stores/user.ts` 的 `needBind` 已无调用方 | 随 P0-02/P0-03 一并清理 |
| 运维部署物 | 仓库内无 Nginx/HTTPS、进程守护、监控告警、定时备份脚本；[Dockerfile](file:///d:/Code/campus-activity-service-platform/Dockerfile) 为单阶段 `maven:3.8.1-jdk-8-slim` 直接 `java -jar`（可用但镜像偏大） | 上线前补齐部署手册或运维脚本；后续优化为多阶段构建 |
| 高可用 | 默认单实例；多实例依赖 Redis 分布式锁，Redis 不可用时定时任务 fail-safe 跳过 | 配置 Redis 高可用与告警，明确单实例/多实例部署口径 |
| ENG-05 | `operation_log` 只增不清理 | 另立保留期/归档 DDL 评审专项 |
| ENG-06 | 测试/演示同库同表 | 生产使用独立库，测试库物理分离 |
| ENG-09 | 测试强依赖本机 MySQL/Redis、无 CI | 后续评估独立测试库与 CI 化 |
| SEC-03 残余 | 旧公开仓库已转私有归档 `campus-activity-service-platform-archive-sec03` | 账号方在 GitHub 网页手动删除归档仓 |
| 账号发放流程 | 系统无自助注册页，学生账号依赖管理员在用户管理中创建 | 上线前明确批量建号/导入流程与初始口令下发方式 |

---

## 9. 本轮验证记录

| 验证项 | 命令/方式 | 结果 |
| --- | --- | --- |
| 工作区状态 | `git status --porcelain` / `git diff --stat` | 17 项未提交（14 修改 + 1 删除 + 2 未跟踪）；`wx-login/index.vue` 已删除；`UserPickerPopup.vue` 新增 |
| 提交历史 | `git log --oneline -12` | 当前分支 `feature/p0-baseline`，HEAD `26636e2`（与 `origin/feature/p0-baseline` 同步） |
| 前端单测 | `cd caspUniapp; npm run test` | **EXIT=1**；`format.spec.ts` 12/12、`http.spec.ts` 11/11、`auth.spec.ts` **0/10**（`wxEntry` 未定义） |
| 前端类型检查 | `npm run type-check` | EXIT=0 |
| H5 构建 | `npm run build:h5` | EXIT=0，`DONE Build complete.` |
| 小程序构建 | `npm run build:mp-weixin` | EXIT=0，`DONE Build complete.` |
| 页面数量 | `pages.json` 检索 `"path"` | 19 页（主包 8 + `pages-admin` 11） |
| 生产配置 | 读取 `.env.production`、`application-prod.yml`、`application.yml` | 占位域名；prod 必需 env 无默认值；wx 开关默认 `false` |
| 生产守卫 | 检索 `CheckInCodeManager`、`CorsConfig` 等 | 签到码密钥空白抛 `IllegalStateException`；CORS 默认仅本机来源 |
| 种子/演示口令 | 检索 `sql/create_table.sql`、`sql/demo_data_v2.sql` | 统一明文口令 `12345678`，脚本注释提示上线前修改 |
| 本地服务 | 监听端口 3306/6379/8101 | 均无监听；未连接/写入数据库与 Redis |
| 发布文档 | 读取 `doc/release/release-checklist.md`、`当前项目漏洞或缺陷.md` | 基线 68 接口 / 20 页 / 254 测试；FUNC-01～10 未关闭；与当前 19 页/无 wx-login 存在口径差 |

---

## 10. 本轮改动文件清单与未改动声明

| 文件 | 改动要点 |
| --- | --- |
| [doc/2026-12-29/RELEASE-blockers-11-05-14-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/RELEASE-blockers-11-05-14-plan.md)（新增） | 评估目标、范围、分级口径、文档结构、约束 |
| [doc/2026-12-29/RELEASE-blockers-11-05-14-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/RELEASE-blockers-11-05-14-task.md)（新增） | T0 基线核对 / T1 撰写评估 / T2 回写 plan / T3 收尾校验 |
| [doc/2026-12-29/RELEASE-blockers-11-05-14-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-29/RELEASE-blockers-11-05-14-build.md)（新增） | 本正式评估文档 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.25→**v3.10.26**、前端基线、当前阶段；§2.4 终态、§10 看板、§11 下一步、§12 变更记录 |

**未改动**：后端 Java/测试、前端业务代码与配置、`sql/**`、`pom.xml`、`application*.yml`、`doc/release/release-checklist.md`、`当前项目漏洞或缺陷.md`；未连接/写入数据库与 Redis；未执行任何 SQL/DDL；未 commit/push。

---

## 11. 待决策项（需项目方确认）

| 编号 | 决策项 | 选项 |
| --- | --- | --- |
| D-1 | 小程序登录方式 | A. 确认仅账号密码登录（推荐，改动最小）→ 同步文档并清理 wx 残留；B. 恢复微信登录/绑定 → 按 FUNC-01 补齐隐私协议与真机联调 |
| D-2 | 正式域名与部署方式 | 提供 HTTPS 域名、Nginx/反向代理与 H5 托管方式，用于替换 `.env.production` |
| D-3 | 生产 COS 凭据 | 提供真实 `CASP_COS_*` 与 `CASP_COS_HOST` 并安排上传正向验证 |
| D-4 | 生产数据库与补丁窗口 | 确认生产库状态、备份账号、补丁执行与手机号回填窗口 |
| D-5 | 初始账号口令策略 | 确认生产不导入演示数据，并指定管理员口令修改与账号发放流程 |
| D-6 | 小程序平台配置 | 确认 `wxb777aa786d0e9363` 归属、合法域名、隐私协议与真机回归安排 |
