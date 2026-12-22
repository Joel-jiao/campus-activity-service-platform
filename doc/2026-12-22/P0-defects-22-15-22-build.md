# P0 缺陷修复（上传校验 / WxMp 移除 / CORS 白名单 / 排序常量 / 探针页清理 / 提交整理）· 交付记录（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **P0 缺陷修复补票**（总纲 v3.9 → **v3.9.1**） |
| 主题前缀 | `P0-defects-22-15-22`（plan / task / build 共用） |
| 交付时间 | 2026-12-22 |
| 依据 | [P0 plan](./P0-defects-22-15-22-plan.md)、[P0 task](./P0-defects-22-15-22-task.md)（用户当轮明确指令修复并提交，D-0～D-8 默认口径获授权） |
| 结论 | **G-P0-1～7 全部达成**；后端全量测试 **89（88 执行 + 1 既有 skip）0 Fail/0 Err**；package 成功；jar 冷启动 HTTP 取证通过；前端 type-check 0 error、双端 build EXIT=0；DB/Redis 已回基线，8101 已释放；基线 4 + 修复 3 分组 commit（未 push） |

---

## §0 结论速览（G-P0 门禁对照表）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-P0-1 | 上传三类 biz 大小/后缀/空文件校验；匿名 `40100`、非法参数 `40000`、合法但 COS 未配置 `50000` | ✅ 11 项单测全绿；HTTP 10 用例符合预期；COS resourcepath 为 `/{biz}/2522/{8位随机}.{小写后缀}`，无原文件名 | `target/p0-targeted-test.log`、`target/p0-http/T-C01-upload.txt` |
| G-P0-2 | WxMp 移除：源码/pom/yml 0 残留；api-docs 65 键；`/api/setMenu`、`/api/` 404 | ✅ grep hits=0；paths=**65**；两路径 GET/POST 均 404 | `T-C02-paths.txt`、`T-C02-endpoints.txt`、`T-C02-api-docs.json` |
| G-P0-3 | CORS 白名单：允许来源回显 ACAO + 仅暴露 `Content-Disposition`；预检 200；非白名单 403 无 ACAO；env 覆盖生效 | ✅ `http://localhost:5173` 允许；`https://evil.example.com` 403 无 ACAO；env=`https://h5.example.edu` 时仅该来源允许、localhost 403 | `T-C03-cors.txt`、`T-C03b-cors-env-override.txt` |
| G-P0-4 | `SORT_ORDER_DESC = "descend"` 无前导空格 | ✅ 编译/测试通过，grep `" descend"` 命中 0 | `T-C04-smoke.txt`、[CommonConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/CommonConstant.java#L19) |
| G-P0-5 | 探针页文件/引用 0；登录跳 `pages/activity/index`；标题“校园活动”；主包 10 + 分包 12；type-check 与双端 build 通过 | ✅ 文件已删除；grep 0；H5 `<title>校园活动</title>`；MP `mainPages=10, subPages=12, windowTitle=校园活动, hasProbe=false`；产物无探针页 | `target/p0-type-check.log`、`p0-build-h5.log`、`p0-build-mp.log` |
| G-P0-6 | 提交整理：基线 4 commit + 修复 3 commit；`git status` clean；垃圾文件移出索引并忽略；README 更新 | ✅ 见 §1.3 | `git log --oneline`、`git status --short` |
| G-P0-7 | 回归与清洁：全量测试 0 Fail/0 Err；package 成功；jar 冷启动并停止；DB/Redis 回基线；凭据复扫 0 | ✅ 89=88+1 skip；jar 134,059,286 B；8101 free；DB/Redis 见 §6/§7；复扫 0 | `p0-full-test.log`、`p0-package.log`、`T-C09-cleanup.txt`、`T-C09-redis.txt` |

---

## §1 交付物清单

### 1.1 代码改动（本补票提交）

| 文件 | 动作 | 要点 |
| --- | --- | --- |
| [FileController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/FileController.java) | 修改 | 三类 biz 校验（头像 ≤1MB、封面/评价 ≤5MB；后缀 `jpeg/jpg/png/webp` 小写比较、去 svg；空文件 40000）；文件名 `8位随机.小写后缀`；临时文件固定前缀 `casp-upload-`；`validFile`/`resolveSuffix` 包级可见供单测 |
| [FileControllerValidationTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/controller/FileControllerValidationTest.java) | 新增 | 11 个纯单测方法（不启 Spring） |
| [WxMpController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/WxMpController.java) | 删除 | 模板遗留（含未鉴权 `/api/setMenu`、签名失败无 return） |
| [WxOpenConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxOpenConfig.java) | 删除 | 模板遗留，`xxx` 占位 |
| `src/main/java/com/yupi/springbootinit/wxmp/**`（5 文件） | 删除 | `WxMpConstant`、`WxMpMsgRouter`、`handler/{EventHandler,MessageHandler,SubscribeHandler}` |
| [pom.xml](file:///d:/Code/campus-activity-service-platform/pom.xml) | 修改 | 删除 `wx-java-mp-spring-boot-starter`，保留小程序 starter |
| [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml) | 修改 | 删除 `wx.mp`/`wx.open` 配置块，保留 `wx.miniapp` |
| [additional-spring-configuration-metadata.json](file:///d:/Code/campus-activity-service-platform/src/main/resources/META-INF/additional-spring-configuration-metadata.json) | 修改 | 删除 `wx.open.appId`/`wx.open.appSecret` |
| [CorsConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java) | 修改 | `casp.cors.allowed-origin-patterns` 白名单（默认本机来源；env `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` 覆盖）；清空默认 `*`；暴露头仅 `Content-Disposition` |
| [CommonConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/CommonConstant.java#L16-L19) | 修改 | `SORT_ORDER_DESC = "descend"` |
| [index.vue（探针页）](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/index) | 删除 | 下线探针页（244 行） |
| [pages.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages.json) | 修改 | 移除 `pages/index/index`；全局标题“校园活动” |
| [mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue) | 修改 | 移除探针按钮/`goProbe`；头像后缀白名单去 `svg` |
| [login/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/login/index.vue) | 修改 | 登录成功跳 `/pages/activity/index` |
| [manifest.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/manifest.json) | 修改 | `name="校园活动"`、`description="校园活动服务平台"`（H5 标题来源） |
| [index.html](file:///d:/Code/campus-activity-service-platform/caspUniapp/index.html) | 修改 | `<title>校园活动</title>` |

### 1.2 文档改动

- 新增三件套：`doc/2026-12-22/P0-defects-22-15-22-plan.md` / `-task.md` / `-build.md`（本文件）。
- 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) 回写至 **v3.9.1**：表头（版本/后端基线/前端基线/当前阶段/关联文档）、§2.2 新增第 8 条、§2.3 页面与小程序行、§2.4 新增 P0 终态、§7 新增 CORS/上传风险行并更新 COS/降序行、§8.1 关闭 `SORT_ORDER_DESC` 并新增 TD-P0-01、§10 新增 P0 进度行、§11 新增第 9 条、§12 新增 v3.9.1 变更记录。
- [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md)：§1（主包 10 页）、§3.3（CORS 白名单）、§4.5/§4.6（探针页下线）、§5（排序常量已修复）、§6.3（头像去 svg）、§8（上传校验/文件 URL/域名配置/fail-fast）、§10 排障（跨域/排序）、§13（关闭降序缺陷、新增第 12 条 P0 摘要），历史 F6 证据行加“P0 起已改”注记。
- `target/fx-http/F6-release-checklist.md` 顶部追加 dated “P0 更新（v3.9.1）”注记（不改写 F6 历史正文与历史证据）。

### 1.3 Git 提交（用户明确要求“提交整理”，未 push）

| 顺序 | Commit | 内容 |
| --- | --- | --- |
| 1 | `4e9985c` `chore: 清理仓库跟踪垃圾文件并更新忽略规则与 README` | `git rm --cached` 5 文件（`dump.rdb`、3×`.DS_Store`、`caspUniapp/project.private.config.json`）；`.gitignore` 增三项；README 重写 |
| 2 | `3f99d43` `feat(backend): 落盘后端业务实现与测试基线（R1-R9）` | 基线未提交的后端改动 |
| 3 | `4f17920` `feat(frontend): 落盘 uni-app 双端前端实现（F0-F6）` | 基线未提交的前端实现（含 pages-admin / components / export.ts 等） |
| 4 | `129728a` `docs: 落盘 F0-F6 阶段三件套、总体方案与前端开发文档` | 基线未提交的 `plan.md` + `doc/` |
| 5 | `fix(backend): 收口上传校验、移除 WxMp 模板模块、CORS 白名单与降序常量` | §1.1 后端改动 + 单测 |
| 6 | `fix(frontend): 下线探针页并统一入口标题` | §1.1 前端改动 |
| 7 | `docs: P0 缺陷修复三件套与根 plan v3.9.1 回写` | §1.2 文档 |

- 提交后 `git status --short` 为空；`dump.rdb` 与 `caspUniapp/project.private.config.json` 保留本地不入库；3 个 `.DS_Store` 已移出仓库并删除本地。

---

## §2 构建与自动化测试

| 步骤 | 命令（`JAVA_HOME=C:\Users\joel\.jdks\corretto-1.8.0_514`） | 结果 | 日志 |
| --- | --- | --- | --- |
| 定向单测 | `./mvnw.cmd test -Dtest='FileControllerValidationTest'` | Tests run: **11**, Failures: 0, Errors: 0, Skipped: 0；BUILD SUCCESS | `target/p0-targeted-test.log` |
| 全量测试 | `./mvnw.cmd test`（不 clean） | **Tests run: 89, Failures: 0, Errors: 0, Skipped: 1**；BUILD SUCCESS。Skipped 为既有 `CosManagerTest`（`@Disabled`） | `target/p0-full-test.log` |
| 打包 | `./mvnw.cmd package -DskipTests` | BUILD SUCCESS；jar **134,059,286 B**，SHA256 `4cae58670e182a451c0052efb81792beaabd9f304e73aa63e29d8d166a0f7e77`（移除 mp starter 后体积下降） | `target/p0-package.log` |
| 前端类型检查 | `npm run type-check` | EXIT=0，0 error | `target/p0-type-check.log` |
| 前端构建 | `npm run build:h5` / `npm run build:mp-weixin` | 均 EXIT=0；MP 提示“当前应用未配置 appid”为既有告警（appid 在 `manifest.json` mp-weixin 节点） | `target/p0-build-h5.log`、`p0-build-mp.log` |

计数说明：基线 78（77 执行 + 1 skip）+ 新增 11 = **89（88 执行 + 1 skip）**。

---

## §3 取证环境与夹具

- 环境：dev profile 默认 8101；本机 MySQL 3306、Redis 6379 存活（全程未重启）；取证前 `8101 free`。
- 启动：`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（日志 `target/p0-app.log`）；CORS env 覆盖二次启动：`CASP_CORS_ALLOWED_ORIGIN_PATTERNS=https://h5.example.edu`（日志 `target/p0-app-cors.log`）。两次均用 StopCommand 停止并确认 8101 释放。
- 夹具（`target/p0-tmp/`，收尾已删除）：
  - 注册临时账号 `p0stu1222`（id=2522，随机口令仅存在于临时请求体，不落日志/证据）→ `POST /api/user/login` 取 `loginToken`（仅存临时文件，证据只记录响应体，不打印 token）。
  - 样本：`small.png`（1×1 PNG）、`upper.JPG`、`avatar_big.jpg`（1,048,577 B）、`cover_ok.jpg`、`cover_big.png`（5,242,881 B）、`bad.gif`、`bad.svg`、`empty.png`（0 B）。
- 未配置真实 COS 凭据：通过校验的合法上传预期走到 `cosManager.putObject` 失败返回 `50000`，用于证明校验放行路径与文件名格式。

---

## §4 取证结果（T-Cxx）

### T-C01 上传校验矩阵（`target/p0-http/T-C01-upload.txt`）

| # | 条件 | 响应 | 判定 |
| --- | --- | --- | --- |
| 1 | 匿名 + 非法 biz=`unknown` | `40000 请求参数错误` | ✅ biz 先校验 |
| 2 | 匿名 + 合法头像 png | `40100 未登录` | ✅ 校验通过后鉴权 |
| 3 | 登录 + 合法头像 png | `50000 上传失败` | ✅ 放行至 COS（未配置） |
| 4 | 登录 + 大写后缀 `avatar.JPG` | `50000 上传失败` | ✅ 后缀小写归一 |
| 5 | 登录 + `avatar.svg` | `40000 文件类型错误` | ✅ svg 拒绝 |
| 6 | 登录 + 头像 1,048,577 B | `40000 文件大小不能超过 1M` | ✅ 头像 1MB 上限 |
| 7 | 登录 + 空文件 png | `40000 文件不能为空` | ✅ 空文件拒绝 |
| 8 | 登录 + 合法封面 jpg | `50000 上传失败` | ✅ 封面放行至 COS |
| 9 | 登录 + 封面 5,242,881 B | `40000 文件大小不能超过 5M` | ✅ 媒体 5MB 上限 |
| 10 | 登录 + 评价图 gif | `40000 文件类型错误` | ✅ 后缀白名单 |

日志核对：`target/p0-app.log` 中 `resourcepath` 去重为 4 条——2 条 `/user_avatar/2522/{8位随机}.{png|jpg}` + 2 条 `/activity_cover/2522/{8位随机}.{jpg|png}`，均无原文件名（`small.png`/`cover.jpg` 未出现）。

### T-C02 WxMp 移除与 api-docs（`T-C02-*.txt/json`）

- `GET /api/v2/api-docs`：`paths` 总数 **65**（原 67，移除 `/api/`、`/api/setMenu`）。
- `GET /api/setMenu` → **404**；`GET /api/` → **404**；`POST /api/` → **404**。
- 残留检索（`src/`、`pom.xml`）：`WxMp|WxOpen|wx.mp|wx.open|wx-java-mp|me.chanjar.weixin.mp` → **grep hits=0**。

### T-C03 CORS 白名单（`T-C03-cors.txt`、`T-C03b-cors-env-override.txt`）

| 场景 | 结果 |
| --- | --- |
| GET `Origin: http://localhost:5173` | `200`；`Access-Control-Allow-Origin: http://localhost:5173`；`Access-Control-Expose-Headers: Content-Disposition`；`Access-Control-Allow-Credentials: true` |
| OPTIONS 预检（localhost:5173，req method POST，headers content-type,x-login-token） | `200`；回显 ACAO/ACAM/ACAH |
| GET `Origin: https://evil.example.com` | `403 Invalid CORS request`，**无 ACAO** |
| OPTIONS 预检（evil.example.com） | `403 Invalid CORS request`，无 ACAO |
| env 覆盖 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS=https://h5.example.edu` 后 | `https://h5.example.edu` → 200 + ACAO；`http://localhost:5173` → 403 无 ACAO |

行为说明：Spring 的 `DefaultCorsProcessor` 对非白名单 CORS 请求直接拒绝（403，不进入控制器），浏览器侧表现为跨域被拦截；非浏览器客户端不带 `Origin` 不受影响。

### T-C04 冒烟与常量（`T-C04-smoke.txt`）

- `GET /api/activityCategory/list` → `code=0`；`GET /api/v2/api-docs` → `HTTP 200`。
- `CommonConstant`：`SORT_ORDER_DESC = "descend"`；`grep -c '" descend"'` = **0**。

---

## §5 独立验算

- api-docs 计数用 node 直接解析 JSON `Object.keys(paths).length = 65`，并输出排序路径清单（`T-C02-paths.txt`），未依赖被测代码口径。
- CORS 以 `curl.exe -D -` 原始响应头判定 ACAO/Expose-Headers/预检状态码；env 覆盖通过“重启后原默认来源被拒、新来源放行”双向验证。
- 上传文件名格式从被测进程日志的 COS `resourcepath` 原文核对，与 `8位随机.小写后缀` 正则匹配。
- 前端产物用 node 读取 `dist/build/mp-weixin/app.json` 与 grep `dist/build/h5/index.html` `<title>` 核对，不依赖构建日志单一结论。

---

## §6 一致性与 SQL 对账

| 表（`deleteTime IS NULL`） | 取证前 | 终态 | 说明 |
| --- | --- | --- | --- |
| user | 4 | **4** | 临时账号 `p0stu1222`（id=2522）已逻辑删除 |
| activity | 2 | **2** | 未变 |
| activity_category | 5 | **5** | 未变 |
| activity_sign_up | 0 | **0** | 未变 |
| activity_check_in | 0 | **0** | 未变 |
| student_credit_record | 0 | **0** | 未变 |
| activity_feedback | 0 | **0** | 未变 |
| notification | 426 | **426** | 全量测试新增 120 行已逻辑删除 |
| operation_log | 931 | **942** | 只增（+11：全量测试与注册/登录取证审计，按规范不清理） |

- Redis：DB2 取证前 0 → 登录后 2 → 清理后 **0**；DB1 **0→0**。仅对本轮新建 `casp:*` 键逐键 `DEL`（未打印键名，未 FLUSHDB）。
- 端口：8101 取证后无 LISTENING；MySQL 3306、Redis 6379 存活。

---

## §7 数据清理记录（零 DDL / 零物理删除）

| 对象 | 清理前 SELECT | 清理语句（逻辑删除） | 影响 | 残留扫描 |
| --- | --- | --- | --- | --- |
| 全量测试新增通知（id 2044–2189，时间窗 22:19:15~22:19:40） | 120 | `UPDATE notification SET deleteTime=NOW() WHERE deleteTime IS NULL AND id BETWEEN 2044 AND 2189 AND createTime BETWEEN '2026-12-22 22:19:15' AND '2026-12-22 22:19:40'` | 120 | 0 |
| 临时用户 `p0stu1222`（id=2522） | 1 | `UPDATE user SET deleteTime=NOW() WHERE id=2522 AND userAccount='p0stu1222' AND deleteTime IS NULL` | 1 | 0 |

- 证据：`target/p0-http/T-C09-cleanup.txt`、`T-C09-redis.txt`。
- 未执行 `sql/create_table.sql`，未执行任何 DDL / 物理 DELETE / TRUNCATE；受保护账号与种子活动未触碰。

---

## §8 合规检索与凭据清理

- 源码/配置检索 `WxMp|WxOpen|wx.mp|wx.open|wx-java-mp`：0（业务代码/配置）；历史文档与 `doc/` 中的记录为历史说明，不算残留。
- 前端检索 `/pages/index/index|goProbe|能力探针`：0；构建产物 `dist/` 扫描 0。
- 临时凭据清理：`target/p0-tmp/`（注册/登录请求体、登录响应、token、上传样本共 11 文件）已全部删除，目录已移除。
- 证据复扫：`target/p0-http/` 检索 `"loginToken"`/`"userPassword"`/`"checkPassword"` 明文与 32 位十六进制串 → 0 命中；所有证据/日志/文档未写入随机口令与 token。
- 本次未新建任何凭据文件；未改动 `.env.development`/`.env.production`。

---

## §9 偏差 DV-P0 与风险边界

| 编号 | 现象/证据 | 根因 | 处理/行为 | 回归与边界 |
| --- | --- | --- | --- | --- |
| DV-P0-01 | 首次前端构建后 H5 `dist/build/h5/index.html` 标题仍为 `caspUniapp`（`T-C03` 前构建日志/产物） | uni-app Vite 以 `manifest.json.name` 生成 H5 标题，覆盖 `index.html` 的 `<title>` | 将 `caspUniapp/src/manifest.json` `name` 改“校园活动”、`description` 改“校园活动服务平台”，并显式保留 `index.html` 标题；重跑双端 build | 已复核 H5 `<title>校园活动</title>`、MP `windowTitle=校园活动`；未做真机标题视觉复测（无外部前置，风险低） |
| DV-P0-02 | 原上传实现 `File.createTempFile(filepath, null)` 以带路径前缀创建临时文件（F6 日志显示 Windows 上偶然成功） | 临时文件名复用业务路径前缀，跨平台/非法前缀存在 `IOException` 风险 | 改用固定安全前缀 `casp-upload-` + `.tmp`，业务路径仅用于 COS key；随 D-1 一并修复 | 单测 + HTTP 矩阵通过；真实 COS 正向上传仍未验证（EXT-F6-08 保留） |
| DV-P0-03 | F6 检查单与历史证据中的旧口径：api-docs 67 键、CORS 任意 Origin、头像含 `svg`、URL 拼原文件名、主包 11 页 | 本轮按优先级收口缺陷，部分契约按 D-1～D-5 收紧 | 不改写 F0–F6 历史三件套/历史证据；在根 plan §2.2-8/§12、前端开发文档与 F6 检查单顶部 dated 注记中声明“以 P0 为准” | 后续发布核对使用新口径（65 键/白名单/去 svg/随机文件名/10 页） |
| DV-P0-04 | 提审 plan 预计单测“约 8 方法/全量约 90”，实测新增 11 方法、全量 89（88+1 skip） | 按覆盖矩阵补全用例 | 以实测 89 为准记录于 build/plan §2.4/§10 | — |
| DV-P0-05 | 用户指令顺序为“修复…与提交整理”，实际先完成基线提交整理（4 commit）再改代码（3 commit） | 先固化工作区再修复可使本轮 diff 独立、回滚清晰；提交仍需明确授权 | 基线 4 + 修复 3 = 7 commit，未 push；`.DS_Store` 删除本地（回收站），`dump.rdb`/`project.private.config.json` 保留本地并忽略 | `git status` clean；无历史提交改写 |

**风险边界 / 未验证项（显式声明）**：

- 真实 COS 凭据未注入，未验证上传成功后 URL 可达（EXT-F6-08 仍在）；本轮仅证明服务端校验、鉴权顺序、放行路径与文件名格式。
- 小程序手机号登录/绑定（EXT-F6-03/05）与真机导出打开（EXT-F6-06）等外部前置未变，不在本轮。
- CORS 环境变量覆盖仅用 dev jar 重启实测；生产 profile 未单独起服复测（`@Value` 与 profile 无关，且 dev/prod 共用同一 `CorsConfig`）。
- 新增 **TD-P0-01**：生产必须注入 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`（逗号分隔实际 H5 域名）；未注入时仅本机开发来源可跨域（同源部署不受影响）。
- 历史 F6 检查单正文未改写，实际发布以 F6 检查单顶部 dated 注记 + 根 plan v3.9.1 为准。

---

## §10 对后续的交接

1. **上传新口径**：`user_avatar` ≤1MB；`activity_cover`/`activity_feedback` ≤5MB；仅 `jpeg/jpg/png/webp`（大小写不敏感，**无 svg**）；空文件 40000；返回 URL `${casp.cos.host}/{biz}/{userId}/{8位随机}.{小写后缀}`；前端 mine 头像白名单已同步去 svg。若产品需放宽上限，只需改 `FileController` 常量并同步文档/前端预校验。
2. **生产环境变量**（在原 F6 清单基础上新增）：`CASP_CORS_ALLOWED_ORIGIN_PATTERNS`（如 `https://h5.example.edu`，多个逗号分隔；同源部署可留空，但显式注入更稳）；与 EXT-F6-07 域名核对一并配置。
3. **api-docs 新基线 65 键**：原 `/api/`、`/api/setMenu` 已下线；`wx-java-mp-spring-boot-starter` 已移除，后续代码不要再引入公众号模块；`npm run gen:api` 可按 65 键重新生成类型（当前前端类型未受影响）。
4. **前端页数基线**：主包 10 页 + 分包 12 页 = 22 页；探针页已下线，登录成功跳 `pages/activity/index`；H5 标题由 `manifest.json.name` 决定（当前“校园活动”）。
5. **未关闭事项**：TD-F6-01（prod Knife4j fail-fast）、OBS-F5-03/04/05、TD-19/TD-20、DV-F6-02（测试通知清理）、前端自动化测试缺失、EXT-F6-01～08 外部前置、TD-P0-01。下一步优先做 P1 后端收口，再解外部前置后走 F6 发布复跑。
6. **提交状态**：基线 4 + 修复 3 commit 已在 `feature/p0-baseline` 分支落盘，**未 push**，后续如需推送/合并请另行确认。

---

## §11 证据产物索引

| 类别 | 文件 |
| --- | --- |
| 取证 | `target/p0-http/T-C00-baseline-before.txt`、`T-C01-upload.txt`、`T-C02-api-docs.json`、`T-C02-paths.txt`、`T-C02-endpoints.txt`、`T-C03-cors.txt`、`T-C03b-cors-env-override.txt`、`T-C04-smoke.txt`、`T-C09-cleanup.txt`、`T-C09-redis.txt`（共 10 文件） |
| 日志 | `target/p0-targeted-test.log`、`target/p0-full-test.log`、`target/p0-package.log`、`target/p0-type-check.log`、`target/p0-build-h5.log`、`target/p0-build-mp.log`、`target/p0-app.log`、`target/p0-app-cors.log` |
| 构建产物 | `target/springboot-init-0.0.1-SNAPSHOT.jar`（134,059,286 B / SHA256 `4cae58670e182a451c0052efb81792beaabd9f304e73aa63e29d8d166a0f7e77`）；`caspUniapp/dist/build/h5`、`caspUniapp/dist/build/mp-weixin` |
| 三件套 | [plan](./P0-defects-22-15-22-plan.md) · [task](./P0-defects-22-15-22-task.md) · [build](./P0-defects-22-15-22-build.md) |
