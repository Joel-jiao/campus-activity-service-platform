# P0 缺陷修复（上传校验 / WxMp 移除 / CORS 白名单 / 排序常量 / 探针页清理 / 提交整理）· 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **P0 缺陷修复补票**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9 → **v3.9.1**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `P0-defects-22-15-22`（plan / task / build 共用，不换时间戳） |
| 落盘目录 | `doc/2026-12-22/`（连字符日期） |
| 编写时间 | 2026-12-22 22-15-22 |
| 入口条件 | F6 上线准备完成（v3.9）；65 业务端点（api-docs 67 键 = 65 + `/api/`、`/api/setMenu` 两个模板遗留键）；后端全量测试 78（77 执行 + 1 既有 skip）；前端 `type-check` 0 error；本轮启动前工作区 86 个受跟踪改动 + 110 个未跟踪文件已分组提交（`4e9985c`/`3f99d43`/`4f17920`/`129728a`），工作区 clean |
| 出口门禁 | **G-P0-1～7**（见 §1.2），全部本地可证，不涉及外部前置 |
| 本轮交付 | plan → task → build 三件套 + 代码修复 + 验证取证 + 根 plan 回写 + 分组 git commit（不 push） |
| 上游交接 | [F6 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F6-release-readiness-21-23-57-build.md) §10 · [F6 上线检查单](file:///d:/Code/campus-activity-service-platform/target/fx-http/F6-release-checklist.md) · 上一轮缺陷清单（会话内） |

---

## 0. 提请评审的决策点（本轮用户已明确指令修复，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 写库安全与测试数据隔离 | 全量 `mvn test` 会产生约 120 条通知副作用（DV-F6-02）；本轮 HTTP 取证需登录态 | 零 DDL、不执行 `sql/create_table.sql`；零物理 `DELETE/TRUNCATE`；测试/取证数据用 `p0`/`P0` 前缀 + 精确 id/时间窗；清理仅 `UPDATE ... SET deleteTime=NOW()` 并先 SELECT 计数、后扫残留；保护账号 id=1/2/4/5 与种子活动 id=1/2 |
| D-1 | 上传校验口径 | [FileController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/FileController.java) 仅对 `user_avatar` 校验大小/后缀；`activity_cover`/`activity_feedback` 无校验；后缀区分大小写且允许 `svg`；`filename` 直接拼接 `originalFilename` | 三类 biz 均校验：`user_avatar` ≤1MB，`activity_cover`/`activity_feedback` ≤5MB；后缀统一 `jpeg/jpg/png/webp`（小写比较，**移除 `svg`**）；空文件/空文件名/非法后缀 → `40000`；落盘文件名改为 `8位随机.小写后缀`（不再拼原文件名）；前端 `mine` 头像白名单同步去掉 `svg`；同步《前端开发文档》§8 |
| D-2 | WxMp 处理方式 | 公众号模块为鱼皮模板遗留：`WxMpController` 签名校验失败无 `return`、`GET /api/setMenu` 无鉴权、`wx.mp`/`wx.open` 为 `xxx` 占位；平台业务未使用 | **整体移除**：删除 `WxMpController`、`config/WxOpenConfig`、`wxmp/`（5 文件）；`pom.xml` 移除 `wx-java-mp-spring-boot-starter`；`application.yml` 移除 `wx.mp`/`wx.open`；`additional-spring-configuration-metadata.json` 移除 `wx.open.*`；api-docs 由 67 键降为 **65 键**（业务端点），`/api/setMenu`、`GET/POST /api/` 下线 |
| D-3 | CORS 口径 | [CorsConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java) `allowedOriginPatterns("*")` + `allowCredentials(true)` + `exposedHeaders("*")` | 改为可配置白名单：`@Value("${casp.cors.allowed-origin-patterns:http://localhost:*,http://127.0.0.1:*}")`，环境变量 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` 覆盖（逗号分隔）；清空默认 `*`，仅按白名单回显；保留 `allowCredentials(true)`；`exposedHeaders` 收敛为 `Content-Disposition`；生产需注入实际 H5 域名并登记为发布前置/TD-P0-01 |
| D-4 | 排序常量 | [CommonConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/CommonConstant.java#L19) `SORT_ORDER_DESC = " descend"`（前导空格）；调用方仅比较 ASC 暂未触发 | 改为 `"descend"`；不改调用方逻辑；测试与 grep 证明无前导空格 |
| D-5 | 探针页清理 | 探针页仍在主包（`pages.json` 注册 + mine 入口），且 [login/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/login/index.vue#L53) 登录成功后仍 `reLaunch` 到探针页；页标题/全局标题仍为 `uni-app` | 删除 `caspUniapp/src/pages/index/index.vue` 及 `pages.json` 条目；移除 mine 探针按钮与 `goProbe`；登录成功跳转改 `/pages/activity/index`；`pages.json` 全局标题与 `index.html` `<title>` 改为“校园活动”；主包页面 11→10（页面总数 23→22）；同步《前端开发文档》与根 plan |
| D-6 | 提交整理 | 基线工作区已分组提交为 4 个 commit；被跟踪垃圾文件 `dump.rdb`、3 个 `.DS_Store`、`caspUniapp/project.private.config.json` 已 `git rm --cached` 并写入 `.gitignore`（本地文件保留）；README 已改为本项目说明 | 本轮修复同样分组提交：`fix(backend)` / `fix(frontend)` / `docs`；**不 push**；不提交 `target/`（证据目录） |
| D-7 | 验证范围 | 后端测试依赖本机 MySQL/Redis（均存活）；`mvn clean` 会清空 `target/` 证据（禁止） | 新增纯单元测试 `FileControllerValidationTest`；定向 + 全量 `./mvnw.cmd test`（不 clean）；`package -DskipTests`；dev jar 冷启动 + `curl.exe` HTTP 取证（上传校验矩阵 / CORS 白名单 / `/api/setMenu` 下线 / api-docs 65 键）；前端 `type-check` + 双端 build + 产物核对；测试产生的通知按 D-0 逻辑清理，Redis 仅清理本轮新建键 |
| D-8 | 文档回写 | 规则：阶段外补票修订号 +1 | 根 plan `v3.9 → v3.9.1`：表头、§2.2、§2.3、§2.4、§7、§8.1、§10、§11、§12；《前端开发文档》§1、§8、§13；不改写 F0–F6 历史三件套与历史证据（F6 检查单中 CORS/上传/api-docs 旧口径在根 plan 变更记录与新 build 中注明已被本轮取代） |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 收口上传接口的服务端校验与文件名安全（三类 biz、大小/后缀/空文件、去原文件名、去 svg）。
2. 移除未使用且含未鉴权端点的公众号模板模块与依赖/配置。
3. CORS 从全放行改为可配置白名单，暴露头收敛。
4. 修正降序常量。
5. 清理前端探针页残留、修正登录跳转与页面标题。
6. 完成工作区提交整理，后续修复独立提交。

### 1.2 G-P0 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-P0-1 | 上传校验：三类 biz 的大小/后缀规则生效；空文件/非法 biz/非法后缀 → `40000`；合法头像/封面通过校验后因 COS 未配置 → `50000`；匿名合法请求 → `40100`（校验在登录前，非法参数先返回 `40000`） | `FileControllerValidationTest` 全绿 + `target/p0-http/T-C01-upload.txt` |
| G-P0-2 | WxMp 移除：源码/yml/pom 无 `WxMp`/`WxOpen`/`wx-java-mp` 残留（仅历史文档除外）；api-docs paths=**65**；`/api/setMenu`、`/api/` 返回 404 | grep 0 命中 + `target/p0-http/T-C02-api-docs.json`、`T-C02-endpoints.txt` |
| G-P0-3 | CORS：允许来源（`http://localhost:5173`）回显 ACAO、预检 200；非白名单来源（`https://evil.example.com`）无 ACAO；`Access-Control-Expose-Headers` 仅 `Content-Disposition`；环境变量覆盖生效（重启一次或单测证明） | `target/p0-http/T-C03-cors.txt` |
| G-P0-4 | 排序常量：`SORT_ORDER_DESC = "descend"` 无前导空格 | grep + 编译/单测 |
| G-P0-5 | 探针页清理：`pages/index/index` 文件与引用 0；登录成功跳 `pages/activity/index`；标题统一“校园活动”；`pages.json` 主包 10 页 + 分包 12 页；`type-check` 0 error、`build:h5`/`build:mp-weixin` EXIT=0 且产物无 `pages/index/index` | `target/p0-type-check.log`、`p0-build-h5.log`、`p0-build-mp.log`、产物扫描 |
| G-P0-6 | 提交整理：基线 4 个 commit + 本轮 3 个 commit；`git status` clean；被跟踪垃圾文件已移出索引且 `.gitignore` 覆盖；README 已更新 | `git log --oneline`、`git status --short` |
| G-P0-7 | 回归与清洁：后端全量测试 0 Fail/0 Err（Skipped 仅既有 `CosManagerTest`）；package 成功；jar 冷启动冒烟通过并已停止；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、`operation_log` 只增、Redis 回基线、临时凭据文件清除复扫 0 | `target/p0-full-test.log`、`p0-package.log`、`p0-http/*`、SQL 对账输出 |

### 1.3 不在本轮范围

- 不处理 P1/P2 项：TD-F6-01 守卫、OBS-F5-03/04/05、TD-19/TD-20、测试通知清理代码、前端自动化测试建设、外部前置 EXT-F6-01～08。
- 不新增/修改表结构、不引入新依赖/校验框架、不改业务接口契约（除上传文件名格式与 WxMp 模板端点移除）。
- 不 push、不改写历史提交。

---

## 2. 现状核对结论（2026-12-22 22:14 实测）

- Git：`feature/p0-baseline`；基线整理后 HEAD=`129728a`，工作区 clean；提交历史 `4e9985c`（chore 清理）→ `3f99d43`（backend）→ `4f17920`（frontend）→ `129728a`（docs）。
- 后端：8081/8101 无服务；MySQL 3306 / Redis 6379 存活；基线 `user=4, activity=2, notification=426, operation_log=931`（`mysql --login-path=casp casp_db`）。
- 前端：`npm run type-check` 实测 0 error。
- 受影响代码实测位置：
  - [FileController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/FileController.java#L59-L115)：校验仅 `USER_AVATAR`；`filename = uuid + "-" + originalFilename`；`FileUploadBizEnum` 三值 `user_avatar/activity_cover/activity_feedback`。
  - [WxMpController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/WxMpController.java#L49-L54)（无 return）、[WxOpenConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxOpenConfig.java)、`wxmp/` 5 文件、[pom.xml](file:///d:/Code/campus-activity-service-platform/pom.xml#L59-L65) 的 `wx-java-mp-spring-boot-starter`、[application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L70-L90) 的 `wx.mp`/`wx.open`。
  - [CorsConfig.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/CorsConfig.java#L25-L35)：`allowedOriginPatterns("*")` + `allowCredentials(true)` + `exposedHeaders("*")`。
  - [CommonConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/CommonConstant.java#L19)：`" descend"`。
  - 前端探针：[pages.json](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages.json#L49-L53)、[mine/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/mine/index.vue#L16)、[login/index.vue](file:///d:/Code/campus-activity-service-platform/caspUniapp/src/pages/login/index.vue#L53)。
- 既有证据基线：`target/fx-http/F6-T08-api-docs.json`（67 键）、`F6-T08-mvn-test.log`（78 测试）。

---

## 3. 技术方案

### 3.1 上传校验（D-1）

- `FileController`：
  - 新增常量：`MAX_AVATAR_BYTES = 1MB`、`MAX_MEDIA_BYTES = 5MB`、允许后缀集合 `jpeg/jpg/png/webp`（小写）。
  - `validFile(MultipartFile, FileUploadBizEnum)`（包级可见以便单测）：空文件 → `40000 "文件不能为空"`；按 biz 选择上限（`USER_AVATAR` 1MB，其余 5MB）→ 超限 `40000`；取 `FileUtil.getSuffix(originalFilename)` 小写并校验白名单 → 非法 `40000 "文件类型错误"`。
  - 文件路径：`"/" + biz + "/" + userId + "/" + RandomStringUtils.randomAlphanumeric(8) + "." + suffixLower`，不再拼接原文件名。
- 前端 `mine/index.vue`：`AVATAR_EXTS` 去掉 `svg`，注释同步。
- 单测 `src/test/java/com/yupi/springbootinit/controller/FileControllerValidationTest.java`（纯 JUnit，不启 Spring）：用 `MockMultipartFile` 覆盖头像合法/超限/大写后缀/svg 拒绝/空文件，封面与评价超限/非法后缀/合法后缀，各断言异常码 `40000` 或无异常。
- 文档：《前端开发文档》§8 校验与 URL 格式改为 `.../{biz}/{userId}/{8位随机}.{小写后缀}`。

### 3.2 WxMp 移除（D-2）

- 删除：`controller/WxMpController.java`、`config/WxOpenConfig.java`、`wxmp/WxMpConstant.java`、`wxmp/WxMpMsgRouter.java`、`wxmp/handler/{EventHandler,MessageHandler,SubscribeHandler}.java`。
- `pom.xml`：删除 `wx-java-mp-spring-boot-starter` 依赖块与注释；保留 `wx-java-miniapp-spring-boot-starter`。
- `application.yml`：删除 `wx.mp` 与 `wx.open` 配置块，保留 `wx.miniapp`；不改动其他配置。
- `additional-spring-configuration-metadata.json`：删除 `wx.open.appId`/`wx.open.appSecret` 两项。
- 校验：`grep -rn "WxMp\|WxOpen\|wx\.mp\|wx\.open\|wx-java-mp\|me\.chanjar\.weixin\.mp" src pom.xml` 0 命中（排除历史文档）；api-docs paths=65。

### 3.3 CORS 白名单（D-3）

- `CorsConfig` 新增 `@Value("${casp.cors.allowed-origin-patterns:http://localhost:*,http://127.0.0.1:*}") String allowedOriginPatterns;`
- `addCorsMappings`：按逗号拆分/trim/去空得 patterns；`registry.addMapping("/**").allowCredentials(true).allowedOrigins(new String[0]).allowedOriginPatterns(patterns).allowedMethods("GET","POST","PUT","DELETE","OPTIONS").allowedHeaders("*").exposedHeaders("Content-Disposition")`。
- 环境变量 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` 覆盖（relaxed 绑定）；生产 H5 域名注入登记为发布前置与 **TD-P0-01**；未配置时仅本机开发来源允许跨域。
- 拦截器注册逻辑保持不变。

### 3.4 排序常量（D-4）

- `CommonConstant.SORT_ORDER_DESC = "descend"`。不改调用方。

### 3.5 探针页清理（D-5）

- 删除 `caspUniapp/src/pages/index/index.vue`（及空目录）。
- `pages.json`：删除 `pages/index/index` 条目；`globalStyle.navigationBarTitleText` 改“校园活动”。
- `mine/index.vue`：删除探针按钮、`goProbe` 与注释；`AVATAR_EXTS` 去 `svg`。
- `login/index.vue`：登录成功 `uni.reLaunch({ url: '/pages/activity/index' })`。
- `caspUniapp/index.html`：`<title>校园活动</title>`。
- 文档与 plan：主包 11→10 页、总页 23→22，去除探针描述。

### 3.6 提交整理（D-6）

- 已完成：`.gitignore` 增 `dump.rdb`/`.DS_Store`/`caspUniapp/project.private.config.json`；`git rm --cached` 5 个垃圾文件；`.DS_Store` 删除本地，`dump.rdb`/`project.private.config.json` 保留本地；README 重写；基线 4 commit。
- 本轮：`fix(backend)`（上传/WxMp/CORS/排序 + 单测）→ `fix(frontend)`（探针清理/标题/头像后缀）→ `docs`（三件套 + 根 plan + 前端开发文档回写）。不 push。

---

## 4. 数据、一致性与清理方案

- 零 DDL、零物理删除。
- 后端全量测试副作用：测试通知（预期新增约 120 条）在测试后按 `SELECT ... WHERE deleteTime IS NULL AND createTime BETWEEN <测试起止> AND ...` 确认范围后，用带时间窗与主键/通知条件的 `UPDATE notification SET deleteTime = NOW() WHERE ...` 逻辑删除，记录影响行数，残留扫描 0；`operation_log` 只增不清理。
- HTTP 取证夹具：通过 `/user/register` 注册 `p0stu1222` 临时用户（口令随机临时、不落盘），登录取证后删除临时凭据文件；收尾 `UPDATE user SET deleteTime=NOW() WHERE id=? AND userAccount='p0stu1222' AND deleteTime IS NULL`，记录影响行数；如产生通知/其他表行按同口径清理。
- Redis：对比取证前后 `DBSIZE`（DB2/DB1 基线 0）；仅对本轮新建的 `casp:*` 键逐键 `DEL`（禁止 FLUSHDB）。
- 受保护账号/种子数据不动。

---

## 5. 测试与 HTTP 取证计划

- 新增单测：`FileControllerValidationTest`（约 8 方法）。
- 后端：定向 `./mvnw.cmd test -Dtest='FileControllerValidationTest'`；全量 `./mvnw.cmd test`（90 左右，以实测为准）；`./mvnw.cmd package -DskipTests`（不 clean）。
- jar 冷启动（dev profile，8101），日志 `target/p0-app.log`；证据目录 `target/p0-http/`：
  - `T-C01-upload.txt`：匿名非法 biz → 40000；匿名合法头像 → 40100（校验在前）；登录 `p0stu1222` 后：合法 jpg 头像 → 50000（COS 未配置，校验通过）；svg 头像 → 40000；>1MB 头像 → 40000；>5MB 封面 → 40000；合法小图封面 → 50000；评价非法后缀 → 40000；空文件 → 40000。
  - `T-C02-api-docs.json` + `T-C02-endpoints.txt`：paths 计数 65；`/api/setMenu`、`/api/` 404。
  - `T-C03-cors.txt`：允许 Origin 的实际请求回显 ACAO 与 `Access-Control-Expose-Headers: Content-Disposition`；非白名单 Origin 无 ACAO；OPTIONS 预检允许/拒绝。
  - `T-C04-smoke.txt`：`/api/activityCategory/list` code=0；`/api/v2/api-docs` 可访问（dev）。
- 前端：`npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin`，日志 `target/p0-front-*.log`；产物扫描无 `pages/index/index` 且标题正确。
- 独立验算：api-docs 用 `grep -o '"/api/' | sort -u | wc -l` 或 node 解析；CORS 用响应头原文；常量用 grep。

---

## 6. 风险、回滚与偏差管理

- 风险：移除 `wx-java-mp-spring-boot-starter` 后需确认无自动配置类引用残留（编译 + 冷启动验证）；CORS 默认仅本机来源，非本机 H5 联调需设置 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`（文档说明）；上传移除 svg（前端同步）。
- 回滚：本轮为独立 commit，可按 commit 逆序 revert；无 DDL/无数据破坏。
- 偏差编号 `DV-P0-NN` 登记于 build §9（如：历史 F6 证据/检查单中的旧 api-docs 67 键、CORS 任意 Origin、上传后缀口径由本轮取代；如全量测试期间出现其他副作用或命令偏离，如实登记）。

---

## 7. 验收命令与证据清单

```bash
export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
./mvnw.cmd test -Dtest='FileControllerValidationTest'      # 定向
./mvnw.cmd test                                            # 全量（不 clean）
./mvnw.cmd package -DskipTests
java -jar target/springboot-init-0.0.1-SNAPSHOT.jar        # 后台，dev，8101
curl.exe ... (T-C01~T-C04) > target/p0-http/...
cd caspUniapp && npm run type-check && npm run build:h5 && npm run build:mp-weixin
```

- 证据目录：`target/p0-http/`；日志 `target/p0-*.log`。
- 收尾：StopCommand 停 jar、`netstat` 确认 8101 释放、MySQL/Redis 存活、DB/Redis 回基线、临时凭据删除复扫、写 build、勾选 task、回写根 plan v3.9.1、提交 3 个 commit。

---

## 8. 对后续的交接备忘

- 上传新口径（5MB 媒体上限 / 去 svg / uuid.后缀文件名）需在部署与运营说明中同步；若产品需要更大封面/评价图，调整 `FileController` 常量即可。
- 生产新增环境变量 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`（逗号分隔实际 H5 域名列表），与 EXT-F6-07 一并核对；未配置时仅本机来源可跨域。
- 业务端点 65 个不变；api-docs 67→65 键已是新基线（旧 F6 证据中的 67 键口径作废）。
- 前端主包 10 页 + 分包 12 页 = 22 页。
