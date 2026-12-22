# P0 缺陷修复（上传校验 / WxMp 移除 / CORS 白名单 / 排序常量 / 探针页清理 / 提交整理）· 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | P0 缺陷修复补票（v3.9 → v3.9.1） |
| 主题前缀 | `P0-defects-22-15-22`（与 plan/build 共用） |
| 时间 | 2026-12-22 |
| 依据 | [P0 plan](./P0-defects-22-15-22-plan.md)（用户当轮明确指令修复，D-0～D-8 默认口径） |
| 出口 | G-P0-1～7（见 plan §1.2） |
| 编码基线 | Spring Boot 2.7.2 / Java 8 / MP 3.5.2；手写校验 `ThrowUtils`+`ErrorCode`；零 DDL/零物理删除；不 `mvn clean` |

> 批准口径锁定：D-1 上传三类 biz 均校验（头像 1MB，封面/评价 5MB，后缀 jpeg/jpg/png/webp 小写比较、去 svg、文件名 `8位随机.小写后缀`）；D-2 整体移除 WxMp 模块/依赖/配置（api-docs 65 键）；D-3 CORS 白名单 `casp.cors.allowed-origin-patterns`（默认 `http://localhost:*,http://127.0.0.1:*`，env `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`，暴露头仅 `Content-Disposition`）；D-4 `SORT_ORDER_DESC="descend"`；D-5 删除探针页、登录跳活动页、标题“校园活动”；D-6 本轮修复分 `fix(backend)`/`fix(frontend)`/`docs` 三 commit，不 push；D-7 定向+全量测试、打包、jar 冷启动 HTTP 取证、前端 type-check 与双端 build；D-8 根 plan 回写 v3.9.1 与前端开发文档同步。

---

## 0. 实施顺序

基线整理（已完成 4 commit）→ T1 上传校验 + 单测 → T2 WxMp 移除 → T3 CORS → T4 排序常量 → T5 前端探针页清理 → T6 后端测试/打包/冷启动取证 → T7 前端 type-check/双端 build/产物核对 → T8 数据清理/停 jar/凭据复扫 → T9 写 build/勾选 task/回写 plan → T10 分组 commit

---

## 1. 任务清单（可勾选）

### T0 基线提交整理（已完成）

- [x] `.gitignore` 增加 `dump.rdb`、`.DS_Store`、`caspUniapp/project.private.config.json`
- [x] `git rm --cached` 移除 5 个垃圾跟踪文件（`dump.rdb`、3 个 `.DS_Store`、`project.private.config.json`），`.DS_Store` 删除本地、其余保留本地
- [x] README.md 改为本项目说明
- [x] 基线 4 commit：`chore: 清理仓库跟踪垃圾文件并更新忽略规则与 README` → `feat(backend): 落盘后端业务实现与测试基线（R1-R9）` → `feat(frontend): 落盘 uni-app 双端前端实现（F0-F6）` → `docs: 落盘 F0-F6 阶段三件套、总体方案与前端开发文档`
- [x] `git status --short` 为空

### T1 上传校验（后端）

- [x] `src/main/java/com/yupi/springbootinit/controller/FileController.java`：新增 `MAX_AVATAR_BYTES=1MB`、`MAX_MEDIA_BYTES=5MB`、允许后缀白名单 `jpeg/jpg/png/webp`；`validFile` 改为包级可见，空文件/大小超限/后缀非法（小写比较、去 svg）均抛 `BusinessException(ErrorCode.PARAMS_ERROR, 中文消息)`；`uploadFile` 先校验 `multipartFile` 空后调用 `validFile`；文件路径改为 `/{biz}/{userId}/{8位随机}.{小写后缀}`，不再拼原文件名
- [x] 新增 `src/test/java/com/yupi/springbootinit/controller/FileControllerValidationTest.java`（纯 JUnit + `MockMultipartFile`，约 8 方法）：头像合法/超限/大写后缀通过/svg 拒绝/空文件；封面合法/超限/非法后缀；评价合法/超限
- [x] `caspUniapp/src/pages/mine/index.vue`：`AVATAR_EXTS` 移除 `svg`，注释对齐

### T2 WxMp 移除

- [x] 删除 `src/main/java/com/yupi/springbootinit/controller/WxMpController.java`
- [x] 删除 `src/main/java/com/yupi/springbootinit/config/WxOpenConfig.java`
- [x] 删除 `src/main/java/com/yupi/springbootinit/wxmp/` 全部 5 文件（`WxMpConstant.java`、`WxMpMsgRouter.java`、`handler/EventHandler.java`、`handler/MessageHandler.java`、`handler/SubscribeHandler.java`）
- [x] `pom.xml` 删除 `wx-java-mp-spring-boot-starter` 依赖及注释，保留 `wx-java-miniapp-spring-boot-starter`
- [x] `src/main/resources/application.yml` 删除 `wx.mp`、`wx.open` 配置块，保留 `wx.miniapp`
- [x] `src/main/resources/META-INF/additional-spring-configuration-metadata.json` 删除 `wx.open.appId`/`wx.open.appSecret`
- [x] grep 校验 `WxMp|WxOpen|wx\.mp|wx\.open|wx-java-mp|me\.chanjar\.weixin\.mp` 在 `src/`、`pom.xml` 0 命中

### T3 CORS 白名单

- [x] `src/main/java/com/yupi/springbootinit/config/CorsConfig.java`：注入 `@Value("${casp.cors.allowed-origin-patterns:http://localhost:*,http://127.0.0.1:*}")`；拆分 trim 去空；`allowedOrigins(new String[0])` + `allowedOriginPatterns(patterns)` + `allowCredentials(true)` + `allowedMethods(GET/POST/PUT/DELETE/OPTIONS)` + `allowedHeaders("*")` + `exposedHeaders("Content-Disposition")`；中文 Javadoc 说明 env `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`

### T4 排序常量

- [x] `src/main/java/com/yupi/springbootinit/constant/CommonConstant.java`：`SORT_ORDER_DESC = "descend"`

### T5 前端探针页清理

- [x] 删除 `caspUniapp/src/pages/index/index.vue`（及空目录）
- [x] `caspUniapp/src/pages.json`：删除 `pages/index/index` 条目；`globalStyle.navigationBarTitleText` 改“校园活动”
- [x] `caspUniapp/src/pages/mine/index.vue`：删除探针按钮、`goProbe` 与注释
- [x] `caspUniapp/src/pages/login/index.vue`：登录成功跳转 `/pages/activity/index`
- [x] `caspUniapp/index.html`：`<title>校园活动</title>`
- [x] grep `/pages/index/index` 0 命中

### T6 后端验证与 HTTP 取证

- [x] 定向：`export JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514" && ./mvnw.cmd test -Dtest='FileControllerValidationTest'`（日志 `target/p0-targeted-test.log`）
- [x] 全量：`./mvnw.cmd test`（日志 `target/p0-full-test.log`；记录 Tests run/Failures/Errors/Skipped）
- [x] 打包：`./mvnw.cmd package -DskipTests`（日志 `target/p0-package.log`；记录 jar 字节/SHA256）
- [x] 后台启动 dev jar（8101，日志 `target/p0-app.log`），等待 Started
- [x] `T-C01-upload.txt`：匿名非法 biz→40000；匿名合法头像→40100；注册 `p0stu1222` 登录后用 token 测：合法头像→50000、svg→40000、>1MB 头像→40000、>5MB 封面→40000、合法小图封面→50000、评价非法后缀→40000、空文件→40000
- [x] `T-C02-api-docs.json` + `T-C02-endpoints.txt`：paths=65；`/api/setMenu` 与 `/api/` 404；`/api/activityCategory/list` code=0
- [x] `T-C03-cors.txt`：允许 Origin 回显 ACAO + Expose-Headers=`Content-Disposition`；非白名单 Origin 无 ACAO；OPTIONS 预检允许/拒绝
- [x] 独立验算：api-docs 路径键去重计数=65；常量 grep 无前导空格

### T7 前端验证

- [x] `npm run type-check`（`target/p0-type-check.log`，0 error）
- [x] `npm run build:h5` / `npm run build:mp-weixin`（`target/p0-build-h5.log`、`target/p0-build-mp.log`，EXIT=0）
- [x] 产物核对：无 `pages/index/index` 产物；页面数 10 主包 + 12 分包；标题“校园活动”

### T8 清理与收尾

- [x] DB 对账：user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426；`operation_log` 只增；全量测试新增通知按时间窗/主键逻辑删除（先 SELECT 计数→UPDATE→残留 0）；临时用户 `p0stu1222` 逻辑删除（影响行数 1）
- [x] Redis 对账：DB2/DB1 回基线 0（仅 DEL 本轮新建键）
- [x] StopCommand 停 jar；`netstat` 确认 8101 无 LISTENING；MySQL 3306 / Redis 6379 存活
- [x] 删除临时凭据/token/临时上传样本文件并复扫 0
- [x] 写同前缀 build.md（含 §0–§11、DV-P0、TD-P0-01、证据索引）
- [x] 勾选本文件全部复选框
- [x] 回写根 plan.md 至 v3.9.1（表头/§2.2/§2.3/§2.4/§7/§8.1/§10/§11/§12）与《前端开发文档》（§1/§8/§13）
- [x] 分三组 commit：`fix(backend)`、`fix(frontend)`、`docs`；`git status` clean；不 push
- [x] 中文汇报（三件套链接 + 门禁结论 + commit 列表 + 数据/环境状态）
