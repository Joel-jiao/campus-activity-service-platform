
# 校园活动服务平台 · 前端编写与前后端联调总体方案（H5 + 微信小程序双端上线）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | **v3.9.7**（**P0 级全部收口/交付完成**：SEC-03 旧公开仓库已转私有并更名归档 `campus-activity-service-platform-archive-sec03`，新公开仓库重建（id `1507958842`，推送干净历史 HEAD `940332c` + SEC-03 收口文档提交，默认分支 `feature/p0-baseline`），旧 commit API `422`、旧 raw（带 cache-buster）`404`、归档私有仓 raw `404`；v3.9.6 原为 P0 级安全修复交付完成：SEC-01/SEC-02/SEC-04 后端修复与测试已提交 `c13588c`，三件套/总纲/漏洞清单/前端文档/README 随交付提交并推送 `origin/feature/p0-baseline`；SEC-03 历史重写+远端 force push+本地残留清理+Redis 防复发已完成，**残余 GitHub 平台旧对象缓存放待账号方清理**；v3.9.5 原为 SEC-04 用户分页排序白名单加固完成（低）：`SqlUtils.validSortField` 收紧 `^[a-zA-Z0-9_]+$`、`UserServiceImpl` 排序白名单 `{id,userName,studentNo,userRole,createTime,updateTime}` + 非法/非白名单回落 `ORDER BY id ASC` + `isAscOrder`；单测 `SqlUtilsTest` 4/4 + `UserQuerySortTest` 9/9、全量 115=114+1 skip、package 成功、dev jar HTTP 7/7（恶意 `userName\t#`/`id desc`/`userPassword` 回落、`id+descend` 降序、匿名 40100/学生 40101）；前端零改动；v3.9.4 原为 SEC-03 git 历史 `dump.rdb` 会话令牌处置：local `filter-branch` 重写（初始提交起 8 提交新 SHA）+ 旧对象清除 + 远端 `feature/p0-baseline` force push（旧 98bf277 → 新 42a7d54）+ 仓库根 `dump.rdb` 删除 + Redis `save ""` + README 防复发 + SEC-01/SEC-02 工作区保留；**残余：GitHub 平台仍按旧 SHA 缓存旧提交/raw（API/raw 200），待账号方 Support 清理/私有化/重建**，DV-SEC3-01～03；v3.9.3 原为 SEC-02 生产 Knife4j 启动期 fail-fast 修复完成（TD-F6-01 关闭）：在 v3.9.2 基础上新增 `Knife4jProdGuardConfig` prod 启动守卫与 7 项单测、进程级 prod 守卫 6/6 PASS（缺凭据/占位符/缺其一/basic=false fail-fast，有效凭据 401/401/200，dev 冒烟 `code=0`）、全量测试 102=101+1 skip、未 commit；v3.9.2 原为 SEC-01 用户资料越权与 PII 泄露修复完成；在 v3.9.1 基础上将 `/user/get/vo` 收敛为本人/管理员完整脱敏、其他登录用户仅最小公开字段（`studentNo/userCollege/userClass/userPhone/createTime` 为 `null`），新增 `UserService.getUserVO(user, viewer)` 与 `UserControllerSecurityTest` 6 用例、HTTP 8/8、全量测试 95=94+1 skip、遗留加固 SEC-09；v3.9.1 原为 P0 缺陷修复补票：修复上传三类 biz 校验与随机文件名、移除 WxMp 模板模块（api-docs 67→65 键）、CORS 白名单可配置、`SORT_ORDER_DESC` 修正、下线探针页并统一标题、基线+修复分组提交（未 push），并记录 G-P0-1～7、DV-P0、TD-P0-01；v3.9 原为 F6 上线准备完成：在 v3.8 基础上记录后端最小修复 OBS-F5-01/02 与 COS fail-fast/COS_HOST 可配、knife4j 401/401/200 与 prod 守卫矩阵、H5 生产构建部署态模拟/CDP/导出 xlsx 校验、接口级 9.98s/应用级 9.07s 回滚演练、发布前 mysqldump 备份、G-F6-1～7 结论（G-F6-1 条件达成 + EXT-F6-01～06、G-F6-4 外部阻塞 EXT-F6-08）、TD-F6-01、BD-F6-01、DV-F6-01～09、F6 终态与发布硬前置）））））） |
| 更新日期 | 2026-12-22 |
| 本期目标端 | **H5 + 微信小程序双端同时交付**（App 暂不列入本期） |
| 工程路径 | `d:\Code\campus-activity-service-platform` |
| 原总纲备份 | `doc/2026-12-18/plan-root-v2.9.2-backup.md`（118,530 B，457 行，SHA256 `84C456BF75AFFB010A69C636654ADD3486D60BE3C4C614DD1FC6AD42F0B18873`，内容为 R0–R9 十阶段总纲 + 技术债 + 门禁 G10） |
| 后端基线 | JDK 1.8（Corretto 8u514）· Spring Boot 2.7.2 · MyBatis-Plus 3.5.2 · MySQL 8.0.46（3306）· Redis 5.0.14.1（6379；dev db2 / prod db1）· 端口 `8101` · context-path `/api` · 业务接口 **65 个** · knife4j（`knife4j-openapi2-spring-boot-starter`，**Swagger 2.0**）· R9 门禁 **G10 条件通过**（TD-21 真实微信联调已关闭）· api-docs **65 键**（P0 移除 `/api/`、`/api/setMenu` 两个模板遗留键） |
| 前端基线 | `caspUniapp/`：**F0 已重建为 Vite/CLI 工程**（`@dcloudio/* 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、TS strict、`npm` 脚本 `dev:h5`/`dev:mp-weixin`/`build:h5`/`build:mp-weixin`/`type-check`）；**F1 已落地接口层**：`openapi-typescript-codegen@0.32.0`（devDependency）+ `npm run gen:api`（Swagger 2.0 直吃 + int64→string 归一化）、`src/api/generated`（103 models-only）、`src/api/modules/*`（65 端点）+ `src/api/index.ts`；**F2 已落地鉴权层**：`src/stores/user.ts`（轻量 reactive 单例，不引入 Pinia）+ `src/utils/auth.ts`（守卫/40100/40330/40331/40337 分码）+ `src/pages/{login,wx-login,mine}/index.vue`；`src/api/http.ts`（token 注入/解包/40100 + requestBinary）+ `token.ts` + `base-url.ts`（二维 `.env`）+ `utils/notify.ts`（探针页 `src/pages/index/index.vue` 已于 P0 下线）；**F3 已落地学生端核心业务**：`src/hooks/usePagedList.ts` + `src/utils/format.ts` + 7 个业务页（activity/activity-detail/my-signups/checkin/feedback/credit/notification）+ 原生 tabBar 4 项（活动/我的报名/通知/我的，启动页改 `pages/activity/index`）+ mine 页追加学分/评价入口与头像上传（探针入口已于 P0 移除）；**F4 已落地发起人/管理端**：`src/pages-admin/` 分包 12 页（index/dashboard/activity-manage/activity-form/activity-audit/signup-manage/checkin-manage/credit-manage/notification-send/operation-log/user-manage/category-manage）+ `src/components/DateTimePicker.vue` + `src/utils/export.ts`（H5 Blob+a / MP `getFileSystemManager`+`openDocument`）+ mine 管理台入口 + `format.ts` 管理端映射与 `showTip`；`pages.json` 主包 10 页 + 分包 12 页（P0 移除探针页）；`src/manifest.json:53` 的 `mp-weixin.appid` = `wxb777aa786d0e9363`（与 `project.config.json:22`、`unpackage/dist/dev/mp-weixin/project.config.json:22` 三处一致；顶层 `manifest.json:3 appid=""` 为 5+App 字段不适用小程序，归属正确性待账号方确认 EXT-F6-01）；`unpackage/` 历史产物保留不动；**F6 已完成上线准备**（前端零改动；H5 hash 根路径、MP 构建产物 appid/23 页/手机号入口隐藏均静态核验；真实域名/合法域名/隐私协议/真机项为 EXT-F6-01～07） |
| 当前阶段 | **F0 已完成**（2026-12-21；G-F0-1/2/3/5/6 达成，G-F0-4 用户裁决放行真机部分、并入 F6 门禁）；**F1 已完成**（2026-12-21；G-F1-1～5 全部达成）；**F2 已完成**（2026-12-21；G-F2-1/3/4/5 达成、G-F2-2 条件达成〔stub 契约层全绿 + 真实 code 顺延 F6〕）；**F3 已完成**（2026-12-22；G-F3-1～5 全部达成，含双端正向/关键负向/上传 50000/回归）；**F4 已完成**（2026-12-22；G-F4-1/2/4/5/6 达成、G-F4-3 条件达成〔H5 下载+xlsx 解析 + MP 模拟器落盘/openDocument 调用链达标，真机 openDocument 顺延 F6 §6.3〕）；**F5 已完成**（2026-12-22；G-F5-1～6 全部达成：65 端点 PASS 59/BOUNDARY 6/FAIL 0、双端 23 页回归、并发幂等/边界/状态测试、构建与清理全绿；条件边界与后端观察如实登记）；**F6 已完成上线准备**（2026-12-22；G-F6-2/3/5/6/7 达成、**G-F6-1 条件达成**〔本地项全绿 + EXT-F6-01～06 外部前置〕、**G-F6-4 外部阻塞**〔EXT-F6-08 真实 COS 凭据未提供〕；OBS-F5-01/02 最小修复回归通过，COS 启动守卫落地关闭 DV-R9-07；回滚演练 9.98s/9.07s；TD-F6-01 缺口与 BD-F6-01 边界如实登记；外部前置未解除前对应端不得发布）；**P0 缺陷修复补票已完成**（2026-12-22；G-P0-1～7 全部达成：上传三类 biz 校验/去 svg/8 位随机文件名、WxMp 模块与依赖整体移除（api-docs 65 键、`/api/setMenu` 与 `/api/` 404）、CORS 白名单可配置（env `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`）、`SORT_ORDER_DESC="descend"`、探针页下线与标题统一“校园活动”、基线 4 + 修复 3 分组 commit（未 push）；后端全量测试 **89=88+1 skip**，前端 type-check/双端 build EXIT=0；详见 P0 三件套）；**SEC-01 高优先级漏洞修复已完成**（2026-12-22；G-SEC1-1～6 全部达成：`/user/get/vo` 视角收敛与最小字段、`UserControllerSecurityTest` 6 用例 + `target/sec1-http/` 8/8 PASS、全量测试 **95=94+1 skip**、package 成功、jar 冷启动与清理对账通过；未 commit；详见 SEC-01 三件套）；**SEC-02 生产 Knife4j 启动期 fail-fast 修复已完成**（2026-12-23；G-SEC2-1～7 全部达成：新增 `Knife4jProdGuardConfig` 启动守卫与 7 项单测、进程级 prod 守卫矩阵 6/6 PASS、全量测试 **102=101+1 skip**、打包与清理对账通过；TD-F6-01 关闭；未 commit；详见 SEC-02 三件套）；**SEC-03 git 历史 `dump.rdb` 处置已完成（本地/远端引用，残余平台缓存待账号方）**（2026-12-23；本地 `filter-branch` 重写并清除旧对象、`git push --force origin feature/p0-baseline`（旧 98bf277→新 42a7d54）、仓库根 `dump.rdb` 删除、Redis `save ""` 持久化、SEC-01/SEC-02 工作区完好；GitHub API/raw 仍可按旧 SHA 取旧对象（DV-SEC3-02，待账号方清理）；未新增 commit）；**SEC-04 用户分页排序白名单加固已完成**（2026-12-23；G-SEC4-1～5 全部达成：`SqlUtils` 正则白名单 + 用户排序白名单与 `ORDER BY id ASC` 回落、`SqlUtilsTest` 4/4 + `UserQuerySortTest` 9/9、全量 **115=114+1 skip**、HTTP 7/7、清理对账通过；详见 SEC-04 三件套）；**P0 级修复已交付（2026-12-23）**：SEC-01/SEC-02/SEC-04 后端修复与 5 个测试/配置（10 文件）提交 `c13588c`，文档/三件套/漏洞清单/README 随交付文档提交，已推送 `origin/feature/p0-baseline`；SEC-03 平台缓存残余保留登记待账号方处置）；**SEC-03 平台残余已处置 / P0 级全部收口**（2026-12-23；按用户选择重建公开仓库：删除 API 因凭据无 `delete_repo` 返回 403 → 旧仓库转私有并更名归档、原名新建公开仓库 id `1507958842` 并推送 `940332c` + 收口文档提交、设默认分支 `feature/p0-baseline`；旧 commit API 422/旧 raw 带防缓存 404/归档私有仓 raw 404；归档私有仓可由账号方手动删除；详见 SEC-03 build §12） |
| 关联文档 | [前端开发文档](doc/2026-12-18/前端开发文档.md)（接口事实、鉴权、错误码、openapi-typescript-codegen 接入〔§10 已回写〕、F3 页面口径〔§4.6/§1.3/§5 已回写〕、代码生成器规范）· [F0 build](doc/2026-12-18/F0-frontend-scaffold-16-26-41-build.md)（F0 三件套与证据）· [F1 plan/task/build](doc/2026-12-21/F1-api-layer-09-00-43-*)（F1 三件套：生成流水线、门禁证据、偏差 DV-F1-01～03）· [F2 plan/task/build](doc/2026-12-21/F2-auth-login-09-47-04-*)（F2 三件套：store/守卫/登录页、G-F2 门禁、偏差 DV-F2-01～04）· [F3 plan/task/build](doc/2026-12-21/F3-student-core-11-12-55-*)（F3 三件套：tabBar/分页 hook/7 业务页、G-F3 门禁、偏差 DV-F3-01～08）· [F4 plan/task/build](doc/2026-12-22/F4-admin-portal-10-24-05-*)（F4 三件套：pages-admin 12 页分包、导出分端、G-F4 门禁、偏差 DV-F4-01～10）· [F5 plan/task/build](doc/2026-12-22/F5-smoke-regression-11-13-08-*)（F5 三件套：65 端点矩阵、双端 23 页回归、并发幂等/边界、缺陷观察 OBS-F5-01～05、边界 BD-F5-01～06、偏差 DV-F5-01～10）· [F6 plan/task/build](doc/2026-12-22/F6-release-readiness-21-23-57-*)（F6 三件套：上线准备、门禁 G-F6、D-0～D-10 口径、后端最小修复、H5 部署态模拟、回滚演练、上线检查单与发布回滚记录；证据 `target/fx-http/F6-release-checklist.md`、`F6-release-rollback-record.md`）· [R9 build](doc/2026-12-18/R9-delivery-11-24-30-build.md)（发布/回滚手册、65 端点矩阵、取证）· `target/r9-http/`、`target/fx-http/`（R9 / F0–F6 证据，F6 35 文件）· [P0 三件套](doc/2026-12-22/P0-defects-22-15-22-*)（P0 缺陷修复：上传/WxMp 移除/CORS/排序/探针页清理/提交整理，G-P0 门禁、DV-P0、TD-P0-01）· [SEC-01 三件套](doc/2026-12-22/SEC-01-user-pii-22-33-12-*)（SEC-01 用户资料越权/PII 修复：`getUserVO(user, viewer)`、`/user/get/vo` 最小字段、G-SEC1 门禁、DV-SEC1-01、遗留 SEC-09）· [SEC-02 三件套](doc/2026-12-23/SEC-02-knife4j-guard-08-38-57-*)（SEC-02 prod Knife4j 启动期 fail-fast：`Knife4jProdGuardConfig`、TD-F6-01 关闭、G-SEC2 门禁、DV-SEC2-01～05）· [SEC-03 三件套](doc/2026-12-23/SEC-03-git-history-08-59-36-*)（SEC-03 git 历史 `dump.rdb` 处置：历史重写旧→新 SHA 映射、force push、Redis `save ""`、DV-SEC3-01～03 与 GitHub 平台缓存残余）· [SEC-04 三件套](doc/2026-12-23/SEC-04-user-sort-09-07-55-*)（SEC-04 用户分页排序白名单：`SqlUtils` 字符白名单、`UserServiceImpl` 排序白名单与回落、G-SEC4 门禁、DV-SEC4-01） |

---

## 0. 文档定位与使用方式

1. 本文件是**前端双端（H5 + 微信小程序）编写与前后端联调的唯一总纲**：阶段划分、门禁、联调流程、风险与红线均以本文为准。
2. **双端口径原则**（本期核心，贯穿全文）：H5 与微信小程序是两套运行时能力集，凡依赖浏览器独有 API（`fetch`/`XHR`/`document`/`Blob`/`Cookie`/`CORS`/`process`）的方案一律标注「仅 H5」；凡依赖 `wx.*` 能力（`getFileSystemManager`/`openDocument`/`getPhoneNumber`/合法域名白名单/隐私协议）的方案一律标注「仅小程序」；公共层（类型生成、序列化契约、`uni.request` 封装、token store）双端共用，仅在运行时差异处用 uni-app 条件编译（`#ifdef H5` / `#ifdef MP-WEIXIN`）分叉。**H5 通过不等于小程序通过**，验收与发布按端分别判定。
3. **接口事实**（路径、字段、错误码、枚举、鉴权、序列化）以 [前端开发文档](doc/2026-12-18/前端开发文档.md) 与 knife4j 在线文档为准；本文不重复字段级细节。
4. **后端历史**（R0–R9 阶段、技术债 TD-01～TD-21、偏差 DV-R9-01～07、门禁 G10）见备份文件 `doc/2026-12-18/plan-root-v2.9.2-backup.md` 与 R9 三件套。
5. 变更必须回写本文 §12 变更记录；阶段推进需在 §10 进度看板更新状态并留存门禁证据。
6. 本方案遵循项目既有红线（见 §8.4），**不因前端阶段或双端而放宽**。

---

## 1. 目标与范围

### 1.1 目标

1. 交付可上线的 **uni-app（Vue3 + TypeScript）** 前端，**本期同时上线 H5 与微信小程序双端**（App 暂不列入），覆盖 65 个业务端点中前端所需能力，且双端各自达到可发布标准。
2. 建立 **knife4j（Swagger 2.0）→ openapi-typescript-codegen（原生吃 v2，仅采用生成的类型 models）** 的接口类型生成流水线，使前端接口层与后端契约自动同步，杜绝手写字段；生成物**只采用其中的类型声明（models），不使用其内置 services/core 运行时**（详见 §3.1、§3.2）。
3. 完成 **前后端联调与回归**（双端）：登录/鉴权、学生端核心业务、发起人与管理端能力、上传/导出、小程序登录绑定全链路；导出、鉴权通道、合法域名、隐私协议等按端分别验证。
4. 形成可复用的双端联调规范（环境、夹具、证据、缺陷分级、契约变更流程）与**分端上线检查单**。

### 1.2 范围内

- 前端工程化：重建为 **Vite/CLI 工程（`@dcloudio/uni-preset-vite`）**、TS、目录、环境变量、请求层、状态管理、错误处理、双端 build 脚本与 `publicPath` 差异。
- 接口层生成与封装（openapi-typescript-codegen 直接生成 Swagger 2.0 产物 + 仅取类型 models + `uni.request` 统一封装 + 业务 API 模块）。
- 页面与交互（双端）：登录/绑定、活动、分类、报名、签到、评价、学分、通知、看板、审计、用户管理、文件上传、Excel 导出。
- 联调：契约确认、夹具数据、冒烟与回归、缺陷闭环、证据留存，**双端分别取证**。
- 上线准备：**分端门禁** —— 小程序（合法域名、隐私协议、appid/secret、`CASP_WX_ENABLED`）、H5（SPA fallback、CORS 覆盖 H5 域名、`publicPath`/CDN）、共用（knife4j 鉴权、COS 注入）、发布与回滚配合。

### 1.3 范围外（需另立阶段或外部方操作）

- 后端新增/修改接口与表结构（**任何 DDL 必须单独评审**，见 §8.4）；「导出接口改 GET」本期仅登记为技术债，不在前端阶段实施（见 §8.1、§8.2）。
- COS 真实凭据申请与注入、微信公众平台（appid/secret、合法域名、隐私协议）配置 —— 需账号方操作。
- 生产部署与回滚执行：沿用 R9 build §13/§14 手册，由发布流程承接。
- 后端性能优化、TD-19/TD-20（唯一键/并发）专项：保持 OPEN，触发条件见备份总纲。
- **App 端**：本期不交付，仅保证接口层与封装为 App 预留复用空间。

---

## 2. 现状基线（事实，2026-12-18）

### 2.1 后端可用能力

| 项 | 事实 |
| --- | --- |
| 接口规模 | 65 个业务端点（12 个 Controller），另有非业务端点 `/api/v2/api-docs`、`/api/doc.html`、`/api/swagger-resources/**`、`/api/webjars/**`、公众号回调 `WxMpController`（`POST/GET /api/`、`GET /api/setMenu`） |
| 响应体 | 统一 `BaseResponse{code,data,message}`，`code=0` 成功；HTTP 状态通常仍为 200；导出接口成功时直接返回二进制流 |
| 序列化 | `Long/long` → **字符串**；`Date` → `yyyy-MM-dd HH:mm:ss`（GMT+8），**入参同样只接受该格式** |
| 分页 | 请求继承 `PageRequest{current=1,pageSize=10,sortField,sortOrder="ascend"}`；响应为 MyBatis-Plus `Page{records,total,size,current,pages}` |
| 鉴权 | 双通道：`X-Login-Token` 请求头（Redis `casp:auth:token:{token}`，TTL `casp.wx.token-ttl`=604800s）+ HttpSession 兜底（`JSESSIONID` 30 天）；未登录 `40100`、角色不足 `40101`；角色 `user`/`admin`/`ban`。**通道分端：小程序仅走 `X-Login-Token`（不依赖 cookie/session）；H5 可保留 Cookie 兜底（见 §3.3）** |
| 小程序 | 5 端点 `login/session/bind/phone/logout`；开关 `casp.wx.enabled` **默认 false → 40330**；`stub-enabled` 生产启用会拒绝启动；`code` 一次性（重放 `40331`）；绑定 10 分钟内最多失败 5 次、超限锁定 600s；`/wx/**` 不写审计 |
| 上传 | `POST /api/file/upload`，`multipart`：`file` + `biz`（`user_avatar`/`activity_cover`/`activity_feedback`）；头像 ≤1MB、后缀 `jpeg/jpg/svg/png/webp`；返回 `COS_HOST + 路径` |
| 导出 | `POST /api/activitySignUp/export`、`POST /api/studentCredit/export`：POST + JSON body → xlsx 二进制（EasyExcel），失败才返回 JSON。**双端落盘方式不同，见 §3.3** |
| CORS | `allowedOriginPatterns("*")` + `allowCredentials(true)` + 全方法/全头；token 拦截器排除文档路径。**CORS 仅对 H5（浏览器同源策略）生效；微信小程序不受 CORS 约束，靠微信公众平台合法域名白名单（见 §7）** |
| 文档 | dev：`http://localhost:8101/api/doc.html`；JSON：`http://localhost:8101/api/v2/api-docs`（**Swagger 2.0**）；生产 knife4j 开启 basic auth（`CASP_KNIFE4J_USERNAME/PASSWORD`） |

### 2.2 后端边界与缺陷（前端必须知晓）

1. **COS 未打通（真实凭据仍缺）**：凭据已环境变量化（`CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`），未注入真实凭据时上传返回 `code=50000`「上传失败」（非 50001）；F6 已将返回域名改为 `@Value("${casp.cos.host:https://yupi.icu}")`（env `CASP_COS_HOST` 可覆盖，dev 默认不变），`FileConstant.COS_HOST` 常量保留；`/file/upload` 正向上传因无真实凭据未执行 → **EXT-F6-08**（发布硬前置）。
2. **生产缺 COS 环境变量已 fail-fast（F6 D-5 关闭 DV-R9-07）**：`CosClientConfig.cosClient(Environment)` 在 prod profile 下对 4 个 COS env 任一空白抛中文 `IllegalStateException`（不打印值），dev/test 占位启动行为不变；发布清单仍须显式包含 4 个变量。**knife4j 缺口（TD-F6-01）**：prod 缺 `CASP_KNIFE4J_USERNAME/PASSWORD` 仍启动成功，占位符字面值成为有效 Basic 凭据（无认证/空凭据 401），F6 按 D-5 未擅自加守卫 → 发布硬前置必须注入；**已由 SEC-02（v3.9.3）关闭**：`Knife4jProdGuardConfig` 在 prod 启动期校验 `knife4j.basic.enable=true` 且解析后凭据非空、不含 `${`，缺失/占位符/basic 未开即 fail-fast（有效凭据下 401/401/200 保持，仍须按检查单注入强凭据）。
3. **小程序手机号正向未联调**：`/wx/mini/phone`（`getPhoneNumber` 成功路径）未用真实 code 验证；login/session/bind/logout 已用真实凭据联调通过。**且 `getPhoneNumber` 需微信公众平台隐私协议声明作为上线硬前置（见 §6.3、§7）**。
4. **降序常量缺陷**：`CommonConstant.SORT_ORDER_DESC = " descend"`（带前导空格），排序需与后端确认取值。
5. **实体直出端点**（仅 admin）：`/user/get`、`/user/list/page`、`/activity/admin/list/page`、`/activityCategory/list/page`、`/operationLog/list/page` 返回实体（含管理字段），前端优先使用 VO 端点。
6. **评价公开分页**返回 `FeedbackPageVO`（继承 `Page<FeedbackVO>` + `avgScore/totalCount/scoreDistribution`），结构与普通分页不同；Swagger 2.0 常以 `Page«FeedbackVO»` 带书名号的泛型模型名出现，**接口生成阶段必须专门核验其 allOf 平铺后字段是否丢失、模型名是否异常（见 §4 F1 门禁）**。
7. **F5 联调观察与 F6 处置（详见 `target/fx-http/F5-T09-defects.md`、F6 `F6-T08-http.txt`/`F6-T03-wx-stub.txt`）**：① `OBS-F5-01` 已修复——F6 为 `/user/get/vo` 补 `@AuthCheck`（仅登录，匿名 `40100`；学生可查脱敏 VO）、为 `/user/list/page/vo` 补 `@AuthCheck(mustRole = ADMIN_ROLE)`（匿名 `40100`、学生 `40101`、admin `code=0`）；② `OBS-F5-02` 已修复——`/wx/mini/bind` 当前用户已绑定（已绑学号或携带非 wx_ 临时占位账号的 openId）再 bind 另一账号 → `40334 WX_ACCOUNT_BOUND`，不软删原账号/不改绑，首次绑定/幂等/40336/40337 保留（DV-F6-03）；③ `OBS-F5-03` 并发签到 CAS 失败返回 `40315`（顺序重复 `40316`，数据一致）——只记录不修；④ `OBS-F5-04` 评价 `images` 传 JSON 数组触发反序列化异常 `50000`（前端只传 string）——只记录不修；⑤ `OBS-F5-05` 通知空内容 `code=0`、非法分类 `40400`（既有）——只记录不修。
8. **P0 缺陷修复（v3.9.1，2026-12-22）**：① 上传 `FileController` 三类 biz 校验（头像 ≤1MB、封面/评价 ≤5MB；后缀 `jpeg/jpg/png/webp` 小写比较，**移除 svg**；空文件/非法后缀 `40000`）；落盘文件名改 `8位随机.小写后缀`（不再拼原文件名），临时文件固定前缀 `casp-upload-`，消除原文件名参与临时文件/路径的隐患；② 公众号模板模块整体移除（`WxMpController`、`WxOpenConfig`、`wxmp/` 5 文件、`pom.xml` 的 `wx-java-mp-spring-boot-starter`、`application.yml` 的 `wx.mp`/`wx.open`、metadata 的 `wx.open.*`），api-docs **67→65 键**，`/api/setMenu`、`/api/` 返回 404；③ `CorsConfig` 改 `casp.cors.allowed-origin-patterns` 白名单（默认 `http://localhost:*,http://127.0.0.1:*`，env `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` 可覆盖；非白名单来源 403 无 ACAO；仅暴露 `Content-Disposition`）；④ `SORT_ORDER_DESC = "descend"`；⑤ 前端探针页 `pages/index/index` 下线（登录成功跳 `pages/activity/index`），`pages.json` 主包 10 页 + 分包 12 页，全局/页面标题“校园活动”；⑥ 仓库基线 4 commit + 本轮修复 3 commit（未 push）。注：F6 检查单与历史证据中的 67 键/CORS 任意 Origin/头像含 svg/原文件名 URL 口径已被本轮取代。
9. **SEC-01 修复（v3.9.2，2026-12-22）**：`GET /user/get/vo` 由“任意登录用户按 id 返回完整 `UserVO`”收敛为视角化输出——新增 `UserService.getUserVO(User user, User viewer)`：本人或管理员返回完整脱敏字段，其他登录用户仅 `id/userName/userAvatar/userProfile/userRole`（`studentNo/userCollege/userClass/userPhone/createTime` 置 `null`）；控制器 `getUserVOById` 显式校验 `id<=0` `40000`、`getLoginUser` 取调用者、`getById` 不存在 `40400`，不再内部调用带 admin 注解的 `getUserById`；`/user/list/page/vo`（admin-only）与 `getUserVO(User/List)` 语义不变；前端无页面直调该端点、字段结构不变、零改动；手机号落库明文与接口频控登记为遗留加固 `SEC-09`。证据：`UserControllerSecurityTest` 6/6、`target/sec1-http/` 8/8 PASS、全量测试 **95（94 执行 + 1 既有 skip）**。
10. **SEC-02 修复（v3.9.3，2026-12-23）**：新增 `config/Knife4jProdGuardConfig.java`（`@Configuration` 构造器校验 `Environment`，仅 active profiles 含 `prod` 生效）：要求 `knife4j.basic.enable=true`，且解析后的 `knife4j.basic.username`/`knife4j.basic.password` 非空、trim 后不含 `${`（`getPropertySafely` 对严格占位符解析异常按缺失处理），否则抛中文 `IllegalStateException`（不打印值）启动失败；dev/test 完全不变；`application*.yml`/pom/前端零改动。证据：`Knife4jProdGuardConfigTest` 7/7、全量测试 **102（101 执行 + 1 既有 skip）**、进程级 `target/sec2-http/` 6/6 PASS（缺两变量/占位符/缺其一/`basic.enable=false` 均 rc=1 无 Started 8101 空闲；随机有效凭据启动成功且 api-docs 401/401/200、doc.html 401/200；dev 冒烟 `code=0`）。TD-F6-01 关闭；FUNC-07 仍为发布前置（部署须注入强凭据）。
11. **SEC-03 处置（v3.9.4，2026-12-23）**：§ 本地 `git filter-branch` 重写（`dump.rdb` 从初始提交及 7 个后继提交树移除，8 个提交 SHA 变更，`3173ee8`/`main=24a758b` 不变）；删除 `refs/original`、清 reflog、`gc --prune=now --aggressive`（旧 blob `08fd9161…`/旧提交 `98bf277…` 等 `cat-file -e` 全部失败）；② 远端 `git push --force origin feature/p0-baseline` 成功（`98bf277 → 42a7d54`），`ls-remote` HEAD/分支均为 `42a7d54`；③ **残余（DV-SEC3-02）**：GitHub 平台仍按旧 SHA 提供旧 commit/blob/raw（实测 200），需仓库所有者联系 GitHub Support 清缓存或临时私有/删除重建；旧 dump 中 3 token 在当前 Redis（DB1/DB2=0）已失效；④ 仓库根 `dump.rdb` 删除、Redis 运行期+`redis.windows.conf` 持久化 `save ""`、README 防复发说明、`.gitignore` 保留；⑤ 旧→新 SHA 映射见 SEC-03 build §2（历史文档旧 SHA 为 SEC-03 前标识）；SEC-01/SEC-02 未提交工作区经 stash/pop 完整保留；未新增 commit。
12. **SEC-04 修复（v3.9.5，2026-12-23）**：① `SqlUtils.validSortField` 由 `containsAny("=","(",")"," ")` 收紧为 `^[a-zA-Z0-9_]+$` 正则整串匹配（空白/空格/制表符/换行/`#`/`,`/`=`/括号/引号/分号/注释等全部拒绝）；② `UserServiceImpl.getQueryWrapper` 新增 `SORT_FIELD_WHITELIST = {id, userName, studentNo, userRole, createTime, updateTime}`，白名单外/非法 sortField 回落 `orderByAsc("id")`，新增 `isAscOrder` 兼容 `ascend/asc/descend/desc`；③ 新增 `SqlUtilsTest`（4 方法）与 `UserQuerySortTest`（9 方法）断言 SQL 段；定向 13/13、全量 **115（114 执行 + 1 既有 skip）** 0 Fail/0 Err、package 成功（jar 134,061,729 B / SHA256 `c8020061…8c03`）；④ dev jar HTTP `target/sec4-http/` 7/7 PASS（admin 默认/恶意 `userName\t#`/`id desc`/`userPassword` 均 id 升序、`id+descend` 降序、响应无 `userPassword`、匿名 40100、学生 40101）；⑤ 临时用户 3410/3411 与全量测试通知 id 2774–2919 未删除 120 行逻辑删除、残留 0；DB 回基线、Redis DB2 4→0/DB1=0、8101 释放、MySQL/Redis 存活；⑥ DV-SEC4-01（单测断言大小写写法修正）；⑦ 前端/yml/pom/sql 零改动，未 commit。
13. **SEC-03 平台残余处置 / P0 全部收口（v3.9.7，2026-12-23）**：用户选择“删除并重建公开仓库”；`DELETE /repos/...` 因本机凭据 OAuth scopes（`read:user, repo, user:email, workflow`，无 `delete_repo`）返回 403，改用等价重建：① `PATCH private=true` + 更名 `campus-activity-service-platform-archive-sec03`（旧仓转私有归档，匿名不可访问）；② `POST /user/repos` 新建公开仓库 `Joel-jiao/campus-activity-service-platform`（id `1507958842`，private=false，description「校园活动服务平台」，0 fork）；③ `git push -u origin feature/p0-baseline` 推送干净历史（HEAD `940332c`）并 PATCH `default_branch=feature/p0-baseline`；④ 验证：新仓 `ls-remote` 同步、旧 commit API `422`、旧 raw 带 cache-buster `404`、归档私有仓 raw `404`、新头 raw `dump.rdb` `404`；本地备份 bundle `target/sec3-recreate-backup.bundle`（2.3M，无 dump.rdb 历史）；⑤ 残余：归档私有仓库待账号方在 GitHub 网页手动删除（凭据无 `delete_repo`）；旧 raw URL 重建后短时间内可能命中 Fastly 缓存（带 `?cb=` 已 404）。证据 `target/sec3-http/T-SEC3-05-*`，详见 SEC-03 build §12。

### 2.3 前端现状与差距

| 能力 | 现状（2026-12-21 F0 后） | 目标（双端） |
| --- | --- | --- |
| 工程形态 | **Vite/CLI 工程已建成**（手工骨架，`package.json`/`tsconfig.json`/`vite.config.ts`/`src/`；GitHub 不可达未用官方模板，见 F0 build DV-F0-01） | **重建为 Vite/CLI 工程**（`@dcloudio/uni-preset-vite`），承载双端 build、TS、`.env`、构建期接口生成 |
| 依赖管理 | `package.json` + `package-lock.json`（`@dcloudio/* 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、TS 5.4.5、vue-tsc 2.0.29、sass 1.77.8）；脚本 `dev:h5`/`dev:mp-weixin`/`build:h5`/`build:mp-weixin`/`type-check` | npm 依赖 + 双端脚本（`dev:h5`/`build:h5`/`build:mp-weixin`/`gen:api` 等） |
| 语言 | TypeScript（`strict`）+ `@dcloudio/types`（`src/env.d.ts` 含 `*.vue` 模块声明）；`vue-tsc --noEmit` 0 error | TypeScript（`strict`）+ `@dcloudio/types` |
| 请求层 | `src/api/http.ts`（拼 BASE_URL、注入 `X-Login-Token`、`code===0` 解包、40100 清 token、`ApiError`）+ `token.ts`（`casp_login_token`）+ `utils/notify.ts`；`GET /activityCategory/list` 双端运行态 `code=0`；token 注入/40100 双端验证通过 | 统一 `uni.request` 封装（token 注入、`BaseResponse` 解包、错误码处理）——双端共用 |
| 接口类型 | **F1 已落地**：`openapi-typescript-codegen@0.32.0` + `gen:api`（Swagger 2.0 直吃 + int64→string 归一化 139 处）→ `src/api/generated`（103 models-only）；`src/api/modules/*`（65 端点）+ `index.ts`；`types.ts` 仅保留 `BaseResponse<T>`/`ApiError`（`PageResult` 已删）。两次生成 SHA256 一致、运行时关键字 0 命中 | openapi-typescript-codegen 生成（原生吃 Swagger 2.0），**仅取类型 models** 落 `src/api/generated` ✅ 已达成 |
| 鉴权 | **F2 已落地**：`tokenStore` + `40100` 清 token（`http.ts` 不改行为）+ `src/utils/auth.ts` 分码处理（40100/40101/40330/40331/40337）；`src/stores/user.ts` 轻量单例 + `App.vue onLaunch` 恢复；3 个登录/绑定/我的页 + 探针页入口；探针页登录/登出/当前用户保留；双端统一 `X-Login-Token`，零 cookie/session | token store + 40100 处理 + 路由守卫；**小程序仅 token，H5 可选 Cookie 兜底** + 小程序登录/绑定流程 ✅ 已达成（H5 不叠加 Cookie 兜底，与「推荐双端统一 token」一致） |
| 页面 | **F3 已落地学生端**：原生 tabBar 4 项 + 7 业务页 + mine 页追加 + `hooks/usePagedList.ts`/`utils/format.ts`；**F4 已落地管理端**：`pages-admin/` 分包 12 页（工作台/看板/活动管理/活动表单/活动审核/报名/签到/学分/通知群发/审计/用户/分类）+ `components/DateTimePicker.vue` + mine 管理台入口；主包 10 页 + 分包 12 页（P0 下线探针页，登录成功跳 `pages/activity/index`，标题统一“校园活动”） | 学生端（F3 ✅）+ 发起人/管理端页面（F4 ✅），双端共用 |
| 环境配置 | `.env.development` / `.env.production`（`VITE_API_BASE_URL_H5`/`VITE_API_BASE_URL_MP` 二维）；`src/api/base-url.ts` 条件编译静态引用；工程内 `process.env` 0 命中；二维键探针实测两端各取本端键 | `.env`（`VITE_API_BASE_URL` 等）+ **baseURL 按【端 × 环境】二维配置** |
| 二进制下载 | **F4 已落地** `utils/export.ts`：H5 Blob+`a.download`（延迟 revoke）；MP `getFileSystemManager.writeFileSync(USER_DATA_PATH)`+`wx.openDocument({fileType:'xlsx',showMenu:true})`；H5 下载+xlsx 解析已验，MP 模拟器落盘+调用链已验（真机 openDocument 顺延 F6） | **分端**：H5 Blob + a 标签下载；小程序 `getFileSystemManager` + `openDocument` ✅ 已达成（真机项 F6） |
| 小程序 | **F6 已核实**：`manifest.json:53`、`project.config.json:22`、`unpackage/dist/dev/mp-weixin/project.config.json:22` 与 `dist/build/mp-weixin/project.config.json` 三/四处一致 `wxb777aa786d0e9363`（顶层 `manifest.json:3` 空属 5+App 字段）；`build:mp-weixin` EXIT=0（125 文件/225,175 B，主包 11 + pages-admin 12 页；P0 后主包 10 + 分包 12 页）；手机号入口 `wx:if="{{false}}"` 恒不渲染；`.env.production` 仍为 `https://<待定域名>/api` 占位；**EXT-F6-01～06** 待账号方/真机（见 §6.3、`F6-release-checklist.md`） | appid 归属/合法域名/隐私协议/真实凭据/真机项外部前置闭环后发布（本地可证项已全取） |
| H5 部署 | **F6 已决策并验证**：路由保持 **hash**（直达/刷新正常，**无需 SPA fallback**）；`publicPath` 采用**域名根路径 `/`**（产物 `/assets/...`，本地静态服务 4180 根路径 + 生产构建部署态模拟通过）；`localStorage` 持久化 token、不叠加 Cookie、CORS 任意 Origin 回显；**真实生产域名/HTTPS/Nginx 登记 EXT-F6-07** | 发布前替换 `.env.production` 域名并重打包，按 EXT-F6-07 部署校验 |
| 联调与回归 | **F5 已完成（2026-12-22）**：65 端点矩阵 59 PASS/6 BOUNDARY/0 FAIL；H5 35/35、MP 31 项渲染交互 PASS + 对账；并发幂等①-⑥ PASS；导出/上传/images/wx 边界复核；type-check 0 error、双端 build EXIT=0；**F5 零源码改动**。**F6 已完成上线准备（2026-12-22）**：后端 4 文件最小修复 + 测试 78（1 既有 skip）0 Fail/0 Err + 新 jar 打包；wx stub 14 步、H5 CDP 全页 + 导出 xlsx 校验、CORS、knife4j/prod 守卫/备份/回滚（9.98s/9.07s）全取证；G-F6-2/3/5/6/7 达成、G-F6-1 条件达成、G-F6-4 外部阻塞（EXT-F6-08）；数据/环境回基线、未 commit；**SEC-01 修复（v3.9.2）**：`/user/get/vo` 视角收敛与最小字段、全量测试 95（94+1 skip）、HTTP 8/8（前端零改动）；**SEC-02 修复（v3.9.3）**：prod Knife4j 启动期 fail-fast（TD-F6-01 关闭），全量测试 102（101+1 skip）、进程级 6/6（前端零改动）；**SEC-03 处置（v3.9.4）**：git 历史重写/force push/Redis 关 RDB（残余 GitHub 缓存待账号方）；**SEC-04 修复（v3.9.5）**：`SqlUtils` 正则 + 用户排序白名单回落 `id ASC`、全量 115（114+1 skip）、HTTP 7/7（前端零改动） | 全量冒烟（分端）+ 弱网/错误/空态 + 并发幂等 + 缺陷闭环 + 条件边界顺延至 F6 并已闭环/登记 EXT ✅ |

### 2.4 联调环境基线

- 本地后端：`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（dev profile，端口 8101）；MySQL 3306、Redis 6379 均需保持存活（**禁止停止**）。
- 夹具数据约定：前端联调夹具统一使用 `fx`/`FX` 前缀（避免与 R9 历史证据的 `r9`/`R9` 混淆），测试完成后**仅逻辑删除**清理，并复核基线计数。
- 证据留存：联调证据统一放 `target/fx-http/`（与 `target/r9-http/` 分目录），记录请求/响应/账号/端点/时间/**端类型（h5|mp-weixin）**。
- F5 终态（2026-12-22）：`target/fx-http/F5-*` 61 文件；65 端点矩阵 `F5-T03-http-matrix.csv` 含 `h5`/`mp-weixin` 分端列，可作为 F6 复跑基线；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426，operation_log 692→913 只增）；Redis DB2=0；凭据复扫 0；未 commit。
- F6 终态（2026-12-22）：`target/fx-http/F6-*` 35 文件 + `target/f6-*.log` + `target/f6-backup/`（发布前备份 `casp_db-pre-f6-21-30-37.sql` 1,677,632 B / SHA256 `38e9af78…463961`、改前 jar）；候选 jar 136,033,115 B / SHA256 `2131f156…45cdc`；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426，operation_log 913→931 只增；fx6 夹具逻辑删除 4 行 + 测试副作用通知 120 行）；Redis DB2 13 键显式 DEL→0、DB1=0（6379 存活）；MySQL 3306/33060 存活；自建进程/端口清零；凭据复扫 0；未 commit；外部前置 EXT-F6-01～08、TD-F6-01、BD-F6-01 见 `F6-release-checklist.md` 与 F6 build §9。
- P0 终态（2026-12-22）：`target/p0-http/` 10 文件 + `target/p0-app*.log`/`p0-*.log`；候选 jar 134,059,286 B / SHA256 `4cae5867…7e77`（移除 mp 依赖后变小）；后端全量测试 **89（88 执行 + 1 既有 skip）** 0 Fail/0 Err；前端 type-check 0 error、双端 build EXIT=0（主包 10 + 分包 12 页，产物无 `pages/index/index`）；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426；`operation_log` 931→942 只增；全量测试新增通知 120 行 + 临时用户 1 行均逻辑删除）；Redis DB2 2→0、DB1=0；8101 已释放；MySQL/Redis 存活；凭据复扫 0；基线 4 commit + 修复 3 commit（未 push）。
- SEC-01 终态（2026-12-22）：`target/sec1-http/` 9 文件 + `target/sec1-{targeted-test,full-test,package,app}.log`；候选 jar 134,059,488 B / SHA256 `62ce1dd2…b99d`；后端全量测试 **95（94 执行 + 1 既有 skip）** 0 Fail/0 Err（定向 6/6）；HTTP 8/8 PASS（匿名 40100、学生查他人敏感字段全 `null`、本人/管理员完整、列表 admin-only 学生 40101、40400、40000）；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426；`operation_log` 942→957 只增；临时用户 3 行 + 测试副作用通知 120 行逻辑删除，`sec1*`/`sec1ut*` 残留 0）；Redis DB2 6→0、DB1=0；8101 已释放；MySQL/Redis 存活；凭据/token 复扫 0；前端零改动；**未 commit**。
- SEC-02 终态（2026-12-23）：`target/sec2-http/` 7 文件 + `target/sec2-{targeted-test,full-test,package,redis}.log` + `target/sec2-prod-*.log`/`sec2-dev-smoke.log`；候选 jar 134,061,305 B / SHA256 `3df005c1…6509`；后端全量测试 **102（101 执行 + 1 既有 skip）** 0 Fail/0 Err（定向 7/7）；进程级 prod 守卫 6/6 PASS（缺两变量/占位符/缺其一/`basic.enable=false` rc=1 无 Started 8101 空闲；随机有效凭据 Started + api-docs 401/401/200、doc.html 401/200；dev 冒烟 `category/list code=0`）；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426；`operation_log` 957→983 只增；失败运行泄漏 `r8*` 夹具 5 行 + 三次测试通知未删除 360 行逻辑删除，残留 0）；Redis DB2=0、DB1=0（本轮按既有配置重启并运行时解除沙箱写保护 MISCONF，DV-SEC2-05，存活）；8101 已释放；MySQL 存活；凭据/token 复扫 0；前端/yml/pom 零改动；**未 commit**。
- SEC-03 终态（2026-12-23）：本地 `feature/p0-baseline` = **`42a7d54`**（旧 `d438dde` 重写；旧 98bf277/4e9985c/3f99d43/4f17920/129728a/59c5b33/c97ada8/d438dde → 3c6272a/de4d697/1f3d22c/cf608d5/b17e054/9b97f7e/f67b6d2/42a7d54；`3173ee8`/`main=24a758b` 不变），与 `origin/feature/p0-baseline` 同步、无 ahead/behind；远端 force push 成功；旧 blob/旧提交本地 `cat-file -e` 全部失败、`rev-list --all --objects` 无 `dump.rdb`、`refs/original` 空；仓库根 `dump.rdb` 已删（find 0 命中），Redis `save ""`（运行期+`redis.windows.conf`）、DB1/DB2=0、PING PONG、dir=`C:\Users\joel\redis\bin`；证据 `target/sec3-http/`（11 文件）+ `target/sec3-old-commit-before.json`；DB 只读对账基线不变；SEC-01/SEC-02 未提交工作区完整；**残余**：GitHub 平台仍按旧 SHA 提供旧 commit/blob/raw（实测 200），待账号方清理；未新增 commit。
- SEC-04 终态（2026-12-23）：`target/sec4-http/` 8 文件 + `target/sec4-{targeted-test,full-test,package,app}.log`；候选 jar 134,061,729 B / SHA256 `c8020061…8c03`；后端全量测试 **115（114 执行 + 1 既有 skip）** 0 Fail/0 Err（定向 13/13：`SqlUtilsTest` 4 + `UserQuerySortTest` 9）；HTTP 7/7 PASS（admin 默认/`userName\t#`/`id desc`/`userPassword` 排序均 `code=0` 且 id 升序、`id+descend` id 降序、响应无 `userPassword`、匿名 40100、学生 40101）；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426；`operation_log` 983→996 只增；全量通知未删除 120 行 id 2774–2919 + 临时用户 3410/3411 逻辑删除，`sec4*` 残留 0）；Redis DB2 4→0、DB1=0；8101 已释放；MySQL/Redis 存活；凭据/token 复扫 0；前端/yml/pom 零改动；**未 commit**。
- P0 级交付终态（2026-12-23）：后端修复提交 **`c13588c`**（`fix(backend): 修复 SEC-01/SEC-02/SEC-04...`，10 文件 694+/9-：`UserController`/`UserService`/`UserServiceImpl`/`UserVO`/`SqlUtils`、`Knife4jProdGuardConfig` 及 4 个测试类）+ 交付文档提交（三件套、`plan.md` v3.9.6、`当前项目漏洞或缺陷.md` v1.5、前端开发文档 v1.3、README、`doc/2026-12-22/SEC-01-*`、`doc/2026-12-23/SEC-02/03/04-*`）；已推送 `origin/feature/p0-baseline`，本地/远端同步；全量测试 115（114+1 skip）0 Fail/0 Err；DB 基线不变、Redis DB1/DB2=0、8101 空闲、MySQL/Redis 存活；SEC-03 残余（GitHub API/raw 旧 SHA 仍 200）保留在漏洞清单待账号方清理。
- SEC-03 平台残余处置终态（2026-12-23）：旧公开仓库转私有归档 `Joel-jiao/campus-activity-service-platform-archive-sec03`（private=true）；新建公开仓库 `Joel-jiao/campus-activity-service-platform`（id `1507958842`、private=false、0 fork、default_branch `feature/p0-baseline`），推送 HEAD `940332c`（+ 收口文档提交）；验证旧 commit API `422`、旧 raw（`?cb=`）`404`、归档私有仓 raw `404`、新 HEAD raw `dump.rdb` `404`；本地备份 `target/sec3-recreate-backup.bundle`；归档私有仓待账号方网页手动删除；漏洞清单 SEC-03 转入已修复（未关闭 27 = 高0/中3/低14/发布前置10）。

---

## 3. 总体技术方案

### 3.1 技术选型

| 层 | 选型 | 说明 |
| --- | --- | --- |
| 框架 | uni-app + Vue3（`createSSRApp`） | **本期重建为 Vite/CLI 工程**；HBuilderX 内置构建降为可选（理由见下「构建形态」）。 |
| 构建形态 | **CLI 为主：`@dcloudio/uni-preset-vite`（已决策）** | 双端产物、TS strict 链路、`.env` 注入、构建期接口生成均需 Vite/CLI 骨架才能确定跑通；`vite.config` 同时声明 `h5` 与 `mp-weixin` 两端 build 脚本，注意 H5 `publicPath` 与小程序目录差异。 |
| 语言 | TypeScript（`strict`） | 新增 `tsconfig.json`、`@dcloudio/types`。 |
| 接口类型 | `openapi-typescript-codegen` | 后端 knife4j 为 **Swagger 2.0（`/v2/api-docs`）**；openapi-typescript-codegen **原生内置 Swagger v2/v3 双解析器**，可直接吃 `/v2/api-docs`，**无需 swagger2openapi 转换**；产物 `src/api/generated`（禁止手改）。 |
| 生成物形态 | **仅采用生成的类型 models，不使用其内置运行时** | openapi-typescript-codegen 默认同时生成 models + services + core（axios/fetch/xhr 运行时），**小程序端 fetch/XHR 不可执行**；约定业务代码只 `import` 生成的 models 类型，不调用其内置 `ApiClient`/services，运行时统一走自研 `http.ts`。 |
| 传输层 | 自研 `uni.request` 封装（双端共用） | 小程序无 `fetch`/完整 XHR，H5 也走同一封装保证一致性；官方 client / 自定义 client 不采用。 |
| 状态 | Pinia（可选） | 用户态、token、未读数等跨页面状态。 |
| 样式/组件 | uni-ui 或项目自选 | 不引入与小程序不兼容的 Web 组件库。 |
| 环境 | `.env` + `import.meta.env.VITE_*`（编译期静态替换） | dev/test/prod 三套 baseURL，且按【端 × 环境】二维配置（见 §3.3-3a）。**禁用 `process.env`（小程序/App 无 process，真机报 `process is not defined`）；禁用动态键名 `import.meta.env[key]`。** |

### 3.2 分层与目录（建议）

```
caspUniapp/src/            # Vite/CLI 工程（@dcloudio/uni-preset-vite 重建）
├── api/
│   ├── generated/        # openapi-typescript-codegen 产物（只取类型 models，禁止手改；内置 services/core 不使用）
│   ├── http.ts           # uni.request 封装：token 注入、BaseResponse 解包、错误码、40100（双端共用运行时）
│   ├── modules/          # 业务 API 封装（user/activity/signup/checkin/credit/feedback/notification/dashboard/wx/file）
│   └── index.ts
├── stores/               # Pinia：user、token、notification 未读数
├── utils/                # 日期、格式化、错误提示、下载落盘（含 #ifdef 分端导出）
├── pages/                # 学生端页面
├── pages-admin/          # 发起人/管理端页面（可用分包）
├── components/
├── .env.*                # 按【端 × 环境】二维 baseURL
└── vite.config.ts        # 声明 h5 + mp-weixin 双端 build；构建期可挂 gen:api
```

### 3.3 关键约定（前端必须统一；标注分端处按 §0 原则二执行）

1. **ID 一律按 `string` 处理**（后端 `Long` 序列化为字符串），禁止 `Number(id)` 参与比较或存储。——双端一致。
2. **日期**：展示直接用后端字符串；提交必须 `yyyy-MM-dd HH:mm:ss`（不要传 ISO8601/时间戳）。——双端一致。**须确认生成器把日期字段生成为 `string` 而非原生 `Date`**，否则序列化会漂移成 ISO8601 违反本条（纳入 §4 F1 门禁）。
3. **3a baseURL 按【端 × 环境】二维配置**（新增）：用条件编译区分，H5 可用 `http://localhost:8101` 本地直连、线上 `https`；微信小程序必须 `https` 且加入合法域名白名单，**禁止 localhost**。**H5 通过不等于小程序通过**，F0 门禁须真机验证 `.env` 注入，不能只看 H5 编译通过。
4. **成功判定**：以 `code === 0` 为准，不依赖 HTTP 状态码；导出接口需先判 `Content-Type`。
5. **错误处理**：统一用后端 `message` 提示；`40100` → 清 token 并跳登录/重新 `wx.login`；`40101` → 隐藏入口并提示；`50002` → 退避重试；`40331` → 重新取 code。
6. **分页**：统一 `current/pageSize`（默认 1/10），列表组件复用同一分页 hook。
7. **上传**：`uni.uploadFile`，`name: 'file'`、`formData: { biz }`、带 `X-Login-Token`。——双端兼容；小程序需在合法域名配置 `uploadFile` 域名（见 §6.3）。
8. **导出（POST + JSON → xlsx 二进制）——双端分叉最大处，必须条件编译分端实现**：
   - **仅 H5**：`responseType: 'arraybuffer'` 取回后 `new Blob` + `URL.createObjectURL` + `a` 标签 `download` 触发浏览器下载，用户可下载后本地打开。
   - **仅小程序**：无 `Blob`/无 `document`，arraybuffer 只能经 `wx.getFileSystemManager().writeFile` 落盘到本地用户目录，再调 `wx.openDocument` 打开（对 xlsx 的支持依赖真机与基础库版本，**须真机实测**）；分享/转发是另一套 API，不等于「打开」。`uni.downloadFile` 仅支持 GET，当前导出为 POST，**不适用**。
   - 分端伪代码（写入 `utils/export.ts`，用 `#ifdef` 包裹）：

```js
// #ifdef MP-WEIXIN  —— 微信小程序导出（主路径）
const res = await uni.request({ url, method: "POST",
  header: { "X-Login-Token": token },
  data: body, responseType: "arraybuffer" })
if (!/spreadsheet|octet/.test(res.header["Content-Type"]))
  return toast(JSON.parse(utf8Decode(res.data)).message) // 失败返回的是 JSON
const fs = wx.getFileSystemManager()
const path = `${wx.env.USER_DATA_PATH}/report.xlsx`
fs.writeFileSync(path, res.data)
wx.openDocument({ filePath: path, fileType: "xlsx" }) // 真机验证

// #ifdef H5  —— 浏览器导出
const blob = new Blob([res.data],
  { type: "application/vnd.ms-excel" })
const a = document.createElement("a")
a.href = URL.createObjectURL(blob); a.download = "report.xlsx"
a.click(); URL.revokeObjectURL(a.href)
```

9. **token**：统一 `tokenStore`（`uni.setStorageSync`），请求层自动注入 `X-Login-Token`。**通道分端**：小程序链路**只走 `X-Login-Token` 请求头，不依赖 HttpSession/JSESSIONID**（小程序不自动管理 cookie，session 基本失效）；H5 可用 header，也可保留 Cookie 兜底（可 `localStorage` 持久化）。推荐双端统一以 token 为准，避免联调期误判登录态。
10. **生成物纪律**：生成目录不手改，且只 `import` 其中的类型 models；接口变更后重新执行 openapi-typescript-codegen 生成；业务封装只组装参数与复用类型，运行时一律走 `http.ts`（不调用生成物内置 services/core）。

---

## 3.4 H5 与微信小程序能力差异对照表（联调与验收判定基准）

> 凡「处理方式」列标注「分端」的，公共代码须用 `#ifdef` 分叉，禁止用单一实现通吃；标注「共用」的进公共层。

| 能力项 | H5 端 | 微信小程序端 | 处理方式 |
| --- | --- | --- | --- |
| 网络请求 | `uni.request` 可用（也有 fetch/XHR） | 仅 `uni.request`，无 fetch/完整 XHR | 统一 `uni.request`（共用） |
| 生成物运行时(axios/fetch/xhr) | 可运行 | 不可执行 | 只取 codegen 生成的 models 类型、不用内置 services/core（共用） |
| Cookie / Session | 可用 | 不自动管理，基本失效 | 只走 `X-Login-Token`（共用；H5 可叠加 Cookie 兜底） |
| CORS | 受同源策略约束 | 不受约束，靠域名白名单 | 后端配置仅影响 H5（分端） |
| 合法域名白名单 | 无需 | 必须登记 https 三类域名 | 仅小程序门禁（分端） |
| `process.env` | 存在 | 不存在，真机报错 | 禁用，用 `import.meta.env`（共用） |
| `import.meta.env` | 编译期静态替换 | 同左，但禁动态键名 | 编译期常量注入（共用） |
| 二进制下载落盘 | `Blob` + a 标签 download | `getFileSystemManager` + `openDocument` | `arraybuffer` + 条件编译（分端） |
| `uni.downloadFile` | 可用 | 可用但仅支持 GET | 导出为 POST 不适用（技术债） |
| `getPhoneNumber` | 不适用 | 需隐私协议 + 真机 code | 仅小程序门禁（分端） |
| 本地/localhost 直连 | 可 `http://localhost` | 不可，须 https 域名 | baseURL 分端（分端） |
| 路由 history fallback | 需 Nginx/后端配合 | 无此概念 | H5 专项（分端） |

---

## 4. 阶段划分与门禁（F0–F6，双端口径）

| 阶段 | 目标 | 关键任务 | 交付物 | 出口门禁（可验证，分端标注） |
| --- | --- | --- | --- | --- |
| **F0 工程化与联调基线** | 双端可开发、可联调 | 以 **Vite/CLI（`@dcloudio/uni-preset-vite`）重建** `caspUniapp`：`package.json`/`tsconfig`/`@dcloudio/types`；`vite.config` 声明 h5+mp-weixin 双端 build；目录与 `.env`（**baseURL 按端×环境二维**）；`http.ts` + `tokenStore` 骨架；统一错误提示；联调账号与 `fx` 夹具约定；`target/fx-http/` 证据目录（含端类型） | 可编译双端工程、请求层骨架、联调环境说明 | ① **双端均可编译运行**；② 调通 1 个匿名端点（`GET /activityCategory/list` → `code=0`）；③ token 注入与 `40100` 处理可用；④ **`.env` 注入在小程序真机验证生效**（不能只看 H5 编译通过）；⑤ 工程内无 `process.env` 引用 |
| **F1 接口层生成** | 类型与契约自动同步、双端可运行 | **直接用 openapi-typescript-codegen 吃 knife4j Swagger 2.0（`/v2/api-docs`）生成**（该工具原生支持 v2，去掉 swagger2openapi 转换环节，不再写「未知/失败再转」）；生成后验证 `$ref` 引用、`allOf` 平铺、`Long`/`Date` 的 format 标注不丢失；`BaseResponse`/`Page`/**`Page«VO»` 泛型继承**类型对齐；**只采用生成的 models 类型，不调用内置 services/core**；业务 API 模块封装 | `gen:api` 生成脚本（调 openapi-typescript-codegen，`--input` 指向 `/v2/api-docs`）、`src/api/generated`、API 模块 | ① 生成类型覆盖 65 端点；② 抽样 ≥5 端点与 knife4j 字段一致（尤其 `Long`→string、日期为 `string` 非 `Date`、分页结构）；③ **专门核验 `Page<FeedbackVO>` 等 allOf 平铺后字段无丢失、模型名无异常**；④ 生成命令可重复执行且产物不含 axios/fetch 运行时 |
| **F2 鉴权与登录** | 登录与会话全链路（分端） | 账号注册/登录/登出/当前用户；小程序 `wx.login` → `login` → `session` → `bind` → `logout`；**小程序仅 token（禁 cookie/session）**、H5 可选 Cookie 兜底；路由守卫与登录态恢复；`40100`/`40330`/`40331`/`40337` 处理 | 登录/绑定页、用户态 store、守卫 | ① 账号登录正向 + 错误密码负向；② 小程序真实 code 登录 `code=0`、同 code 重放 `40331`、绑定成功后会话 `needBind=false`、登出后旧 token `40100`；③ 开关关闭时 `40330` 提示正确；④ **小程序端确认登录态不依赖 cookie 亦正常** |
| **F3 学生端核心业务** | 学生可用闭环（双端） | 活动列表/详情（`registered` 标记）、报名/取消/我的报名、签到（动态码/扫码）、评价（提交/覆写 + 公开聚合 `FeedbackPageVO`）、学分（我的分页/汇总）、通知（分页/未读/已读/删除）、头像上传 | 学生端页面与交互 | ① 覆盖端点双端正向通过；② 关键负向通过（`40313` 已满、`40314` 重复报名、`40316` 重复签到、`40317` 错码、`40312` 非报名时间）；③ 上传在 COS 未配置时正确提示 `50000`；④ 头像上传双端可用（小程序 `uploadFile` 域名待 §6.3 就绪后复验） |
| **F4 发起人/管理端** | 管理与运营能力（双端） | 活动创建/编辑/审核/取消/统计/重算；报名审核与名单分页 + 导出；签到码、补签、作废；学分发放与导出；通知群发；看板（总览/趋势）；审计日志；用户管理（增删改查/封禁/重置密码） | 管理端页面（可分包） | ① 管理员正向通过；② 非管理员访问返回 `40101` 且入口隐藏；③ **导出分端达标：H5 触发浏览器下载并本地打开 xlsx；小程序 `writeFile` 落盘 + 真机 `openDocument` 成功打开**；④ 审计列表可用 |
| **F5 联调与回归** | 质量收敛（双端） | 全量端点冒烟（复用 R9 65 端点矩阵，分端取证）；小程序真机联调；H5 部署态联调；弱网/错误态/空态；并发与幂等抽测（报名/签到）；缺陷闭环；证据归档 | 冒烟报告（分端）、缺陷清单、证据包 | ① 冒烟清单 pass/fail 明确、无阻塞缺陷；② 回归用例双端全绿；③ 证据齐备（请求/响应/账号/时间/端类型） |
| **F6 上线准备** | **分端可发布** | 见 §6.3 小程序专属门禁 + §6.4 H5 专项 + 共用项（knife4j 鉴权、COS 注入、发布与回滚演练沿用 R9 §13/§14） | 分端上线检查单、发布与回滚记录 | ① **小程序门禁全绿（§6.3）；② H5 门禁全绿（§6.4）；③ 共用项达标**；④ `/file/upload` 正向成功；⑤ 回滚演练达标（接口级 <60s、应用级 ≤300s） |

> 阶段可并行：F1 与 F0 同步推进；F3/F4 可由不同人并行，但**共用 F1 的接口层**；F5 必须在 F3/F4 完成后进行。**双端共用一套代码（条件编译分叉），F6 按端分别验收、分别发布。**
>
> **F0 执行注记（2026-12-21，详见 [F0 build](doc/2026-12-18/F0-frontend-scaffold-16-26-41-build.md)）**：① 脚手架因 GitHub 不可达/官方模板非 npm 包改为手工 Vite/CLI 骨架 + 本机 HBuilderX 依赖矩阵（DV-F0-01/02）；② G-F0-1/2/3/5/6 **达成**，G-F0-4 原为「模拟器达成、真机待补」，**用户 2026-12-21 裁决放行真机部分**，真机 `.env` 验证并入 §6.3 F6 门禁；③ 偏差 DV-F0-01～09（Redis 启动、TS `.vue` 声明、条件编译写法、`process.env` 注释、模拟器自动化方式、凭据内存处理、H5 截图边界等）；④ 未 commit、后端零改动。

> **F1 执行注记（2026-12-21，详见 [F1 build](doc/2026-12-21/F1-api-layer-09-00-43-build.md)）**：① `openapi-typescript-codegen@0.32.0` 直吃 Swagger 2.0（去掉 swagger2openapi 转换），`gen:api` 前置 int64→string 归一化（139 处），产物仅 103 models（无 services/core）；② `src/api/generated` + `src/api/modules/*`（65 端点）+ `index.ts` 落地，`types.ts` 删除手写 `PageResult`；③ G-F1-1～5 **全部达成**（覆盖 65 / 抽样 8 端点 DIFF=0 / `Page«FeedbackVO»` 泛型无丢失 / 两次生成 SHA256 一致 / type-check 0 error + 双端 build + process.env 0 命中）；④ 偏差 DV-F1-01（Redis MISCONF 运行时解除）、DV-F1-02（注册/登录 API 被安全钩子拦截 → 经用户批准 SQL 夹具 + Redis 令牌抽样）、DV-F1-03（int64 改写计数口径差异）；⑤ 后端零改动、DB 基线复核一致、未 commit。

> **F2 执行注记（2026-12-21，详见 [F2 build](doc/2026-12-21/F2-auth-login-09-47-04-build.md)）**：① `src/stores/user.ts`（轻量 reactive 单例，不引入 Pinia）+ `src/utils/auth.ts`（守卫/40100/40330/40331/40337 分码）+ `App.vue onLaunch` 恢复 + 3 页（login/wx-login/mine）+ 探针页入口；② G-F2-1/3/4/5 **达成**（账号登录正向/负向、无 cookie、守卫恢复、type-check 0 error + 双端 build + generated 未改）；**G-F2-2 条件达成**（stub 契约层 8 步全绿 + MP 模拟器页面渲染，真实 code 前端补测顺延 F6，继承 R9 T-DL16）；③ 偏差 DV-F2-01（Redis 后台重启）、DV-F2-02（needBind 依赖 studentNo 的夹具修正）、DV-F2-03（MP 模拟器 stub code 格式 + `<script setup>` 读数限制 → 端到端未走通）、DV-F2-04（app 日志密文脱敏）；④ 后端零改动、DB 基线一致、fx/wx 夹具逻辑删除 + Redis 显式 DEL、未 commit。

> **F3 执行注记（2026-12-22，详见 [F3 build](doc/2026-12-21/F3-student-core-11-12-55-build.md)）**：① 落地 `hooks/usePagedList.ts` + `utils/format.ts` + 7 业务页（活动列表/详情、我的报名、签到、我的评价、学分、通知）+ 原生 tabBar 4 项 + `pages.json`（11 页）+ mine 页追加（学分/评价/探针入口/头像上传）；② G-F3-1～5 **全部达成**：双端正向（活动/报名/签到/评价+聚合/学分/通知/分类）+ 关键负向（40313/40314/40316/40317/40312）+ 上传 COS 未配置 `50000` + 头像上传链路 + type-check 0 error/双端 build EXIT=0/generated 差异 0/F0+F2 回归 PASS；③ 证据双轨：HTTP 契约摘要 + H5 浏览器页面快照 + MP automator 页面快照/截图（`target/fx-http/F3-*` 61 文件）；④ 偏差 DV-F3-01（Redis MISCONF 写保护运行时解除）、DV-F3-02（fx3a 存量 MD5 `yupi` 前缀夹具密文修正）、DV-F3-03（部分报名/签到夹具退化 SQL，D-0 预授权）、DV-F3-04（MP 原生 chooseImage/扫码/瞬时 toast 自动化受限 → 页面快照+HTTP 契约承担证明）、DV-F3-05（H5 登录临时夹具密文）、DV-F3-06（token/日志密文脱敏）、DV-F3-07（generated SHA 证据脚本修正）、DV-F3-08（HEAD 由 3173ee8 变为用户上传提交 98bf277，未由本会话 commit）；⑤ 后端零改动、DB 活跃计数回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、operation_log 452→527 只增、fx 逻辑删除 + Redis 显式 DEL 至 db2 DBSIZE=0、凭据复扫 0、未 commit。

> **F4 执行注记（2026-12-22，详见 [F4 build](doc/2026-12-22/F4-admin-portal-10-24-05-build.md)）**：① 落地 `src/pages-admin/` 分包 12 页（工作台/看板/活动管理/活动表单/活动审核/报名/签到/学分/通知群发/审计/用户/分类）+ `src/components/DateTimePicker.vue` + `src/utils/export.ts`（H5 Blob+a / MP `getFileSystemManager`+`openDocument`）+ mine 管理台入口 + `format.ts` 管理端映射与 `showTip` + `pages.json` 分包；② **G-F4 条件通过**：G-F4-1/2/4/5/6 达成；**G-F4-3 条件达成**（H5 下载 `activity-sign-up-804.xlsx`/`student-credit-*.xlsx` 并校验 PK+可解析；MP 模拟器 `USER_DATA_PATH` 落盘 + `openDocument` 成功/失败回调与 toast 达标；真机 `openDocument` 打开按 D-2 顺延 F6 §6.3）；③ 权限：admin 工作台 8 菜单 vs user 1 菜单，学生直入 admin 页 `requireRole('admin')` toast 40101 并返回；HTTP admin 专属 16 项 `40101`、匿名 `40100`、属主 `40310`；④ 证据：`target/fx-http/F4-*`（H5/MP/HTTP 摘要、2 个 xlsx 校验件、MP 截图、构建日志、清理对账）；⑤ 偏差 DV-F4-01～10（SQL 夹具退化、`showTip`+导出延迟 revoke、`/user/list/page/vo` 与 `/user/get/vo` 缺 `@AuthCheck` 观察、通知空内容后端观察、MP 同文件名 EBUSY/真机 openDocument 边界、H5 30 天 picker 自动化边界、`wx` 类型声明、非法分类 40400 期望差异、运行日志删除、回归路由记录修正）；⑥ 后端零改动、jar 未重打包、generated 差异 0、受保护前端文件零改动、DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、operation_log 527→692 只增、fx4 逻辑删除残留 0、Redis 显式 DEL 26→0、凭据复扫 0、未 commit。

> **F5 执行注记（2026-12-22，详见 [F5 build](doc/2026-12-22/F5-smoke-regression-11-13-08-build.md)）**：① **G-F5-1～6 全部达成**：65 端点矩阵 65 行 = PASS 59 / BOUNDARY 6 / FAIL 0（wx 5 默认 `40330` + stub 契约 12 步，`/file/upload` `50000`）；H5 35/35 PASS、MP 31 项渲染/交互 PASS + S02/S03 对账（30 张 `F5-mp-*.png`）；H5 状态 6/6 PASS + MP 空态/守卫/上下文空态；并发幂等①-⑥全部 PASS（报名并发成功=2/40313=4/currentParticipants=2；取消重报复用同 id；签到并发恰 1 成功、其余 CAS `40315`；补签重复 `40316`；学分重复发放 `success=0/skip=2`；通知去重写入 1 条）；边界复核（H5 两导出 Blob 字节 PK+xlsx 解析、MP 导出 `USER_DATA_PATH` 落盘、评价 `images` 空串/URL/数组/逗号串实测、上传 `50000`/`40100`/`40000`）；type-check EXIT=0、build:h5 EXIT=0（66 文件/433,742 B）、build:mp-weixin EXIT=0（125 文件/225,175 B，分包 12 页）、process.env/cookie/越界 0、generated 差异 0、受保护文件零改动；② **F5 零源码改动**（仅新增三件套与 `target/fx-http/F5-*` 61 文件），前端 P0/P1 阻塞缺陷 0；③ 后端观察 OBS-F5-01～05（`/user/get/vo`、`/user/list/page/vo` 缺 `@AuthCheck` 匿名可读；`/wx/mini/bind` 已绑定会话改绑并软删原账号〔高，F6 前需评审〕；并发签到 CAS `40315`；images 数组 `50000`；通知空内容/非法分类既有）按 D-8 只记录不复改；④ 边界 BD-F5-01～06（MP 真机、H5 部署态、MP 真实弱网、MP 失效 token 注入、H5 Chrome 157 下载落盘 canceled、导出 10000 上限不造数）如实登记顺延 F6；⑤ 偏差 DV-F5-01～10（SQL 夹具退化、bind 探针致夹具 stu1 软删后恢复、并发 CAS 码、images 数组、H5 落盘捕获替代、MP storage 注入限制、证据脱敏手机号/签到码、矩阵行 6/8/43 口径补验、构建产物清理回收站事件、Redis CRLF 修正）；⑥ 数据/环境：DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、operation_log 692→913 只增、fx5 逻辑删除 96 行（checkin 6/signup 15/credit 3/feedback 3/notification 39/activity 13/category 3/user 11）残留 0、Redis 显式 DEL 36→0、凭据复扫 0、端口/进程清零、MySQL/Redis 存活、未 commit。

> **F6 执行注记（2026-12-22，详见 [F6 build](doc/2026-12-22/F6-release-readiness-21-23-57-build.md)）**：① **G-F6 结论**：G-F6-2（H5 hash/localStorage/仅 token 主链/CORS 任意 Origin/根路径部署态/导出 xlsx 解析）达成；G-F6-3（knife4j 401/401/200、prod 守卫矩阵 ①～⑤ fail-fast、`CASP_COS_HOST` 可配、OBS-F5-02/01 最小修复）达成（含 TD-F6-01 缺口登记）；G-F6-5 达成（接口级 9.98s <60s、应用级 9.07s ≤300s、发布前备份 CRC/结构校验）；G-F6-6 达成（后端定向 14/14、全量 78 = 77 执行 + 1 既有 skip、package 成功；前端 type-check/双端 build EXIT=0、静态扫描 0、generated 差异 0、受保护零改动；api-docs 65/67）；G-F6-7 达成（fx6 逻辑删除残留 0、DB 回基线、operation_log 913→931 只增、Redis DB2 13→0、凭据复扫 0、端口/进程清零、MySQL/Redis 存活、未 commit）；**G-F6-1 条件达成**（appid 三处一致 `wxb777aa786d0e9363`、生产模板 https、手机号入口隐藏、prod 守卫/stub 关闭装配、wx stub 契约 14 步〔含已绑定再 bind→40334〕全通过；EXT-F6-01～06 平台/真机/凭据项待账号方）；**G-F6-4 外部阻塞**（无真实 COS 凭据，`/file/upload` 边界 40100/50000/40000 已复核，正向未执行→EXT-F6-08，不冒充）；② **后端最小改动（D-5/D-6，yml/pom 零 diff）**：`CosClientConfig` prod 下 COS 4 变量 fail-fast（关闭 DV-R9-07）；`FileController` `@Value("${casp.cos.host:https://yupi.icu}")`；`WxMiniAuthServiceImpl.bind` 已绑定再 bind 另一账号拒绝 40334（首次绑定/wx_ 占位合并保留，DV-F6-03）；`UserController` `/user/get/vo` 补 `@AuthCheck`、`/user/list/page/vo` 补 admin `@AuthCheck`；`WxMiniAuthServiceTest.wt13`；新 jar 136,033,115 B / SHA256 `2131f156…45cdc`；③ 构建/证据：`target/fx-http/F6-*` 35 文件（含 `F6-release-checklist.md`、`F6-release-rollback-record.md`、H5 导出 xlsx 校验件）；H5 部署态 CDP 42 API 全 200、0 Cookie、console errors=0；④ 偏差 DV-F6-01～09（Redis MISCONF 运行时解除、全量测试 120 条通知副作用逻辑清理、bind 守卫首版过宽细化、根残留清理、导出空数据边界、Redis KEYS/CRLF 修正、appid 事实订正、CDP 首版抢跑重测、UserController 既有 Javadoc diff 保留）；外部 EXT-F6-01～08、缺口 TD-F6-01、边界 BD-F6-01；⑤ 分端上线检查单与发布/回滚记录已交付，外部前置未解除前对应端不得发布。

---

## 5. 前后端联调方案

### 5.1 环境矩阵

| 环境 | H5 Base URL | 小程序 Base URL | 关键配置 | 注意事项 |
| --- | --- | --- | --- | --- |
| dev（本地） | `http://localhost:8101/api` | 不可直连 localhost（真机需 https 域名/内网穿透） | 默认 profile；`casp.wx.enabled=false`（小程序联调需 `CASP_WX_ENABLED=true`）；COS 未注入 | 本地 MySQL/Redis 必须存活；禁止执行 DDL/物理删除 |
| test | `http://<test-host>/api` | `https://<test-host>/api` | `application-test.yml`：DB/COS 全部走环境变量 | 需注入 `CASP_DB_*`、`CASP_COS_*`；小程序须 https 且登记合法域名 |
| prod | `https://<待定域名>/api` | `https://<待定域名>/api` | `application-prod.yml`：DB/Redis/COS/knife4j/wx 全部环境变量 | 域名未定（EXT-F6-07）；knife4j basic auth（缺 env 缺口 TD-F6-01，必须注入）；**禁止 `CASP_WX_STUB_ENABLED=true`**；缺 DB/checkin/COS/wx 凭据启动 fail-fast（F6 已加 COS 守卫并关闭 DV-R9-07）；`CASP_COS_HOST` 可覆盖返回域名；H5 采用 hash + 根路径 `/`、CORS 回显任意 Origin；小程序须登记合法域名（EXT-F6-02） |

### 5.2 联调前置条件（后端侧 + 分端）

1. 服务可访问：`GET /api/activityCategory/list` 返回 `code=0`。
2. 小程序联调：`CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=false`、`WX_MINI_APPID`/`WX_MINI_SECRET` 注入；微信公众平台配置合法域名与**隐私协议**。
3. 上传联调：注入 `CASP_COS_ACCESS_KEY/SECRET_KEY/REGION/BUCKET`，并通过 env `CASP_COS_HOST` 指定真实 COS 访问域名（未注入时默认 `https://yupi.icu`，`FileConstant.COS_HOST` 常量保留）；缺 COS env 在 prod 下已 fail-fast（F6 D-5）。
4. 账号准备：至少 1 个 `admin` 账号 + 若干 `user` 账号（学号/密码可用于小程序绑定）；**禁止修改保留账号 id=1/2/4/5**。
5. 文档可访问：dev 直接打开 `/api/doc.html`；prod 需 basic auth 凭据。
6. **手机号能力上线前置**：`getPhoneNumber` 须在微信公众平台声明隐私协议并在小程序端处理授权弹窗，配合真实 code 补测，未满足前隐藏入口（见 §6.3）。

### 5.3 联调流程（单接口/单页面，双端）

1. **契约确认**：knife4j 核对路径、字段、枚举、权限、错误码。
2. **类型生成**：执行 openapi-typescript-codegen 生成（原生吃 `/v2/api-docs`）→ 仅取类型 models → 业务 API 模块封装（运行时走 `http.ts`）。
3. **页面实现**：按 §3.3 约定实现，**分端差异处用 `#ifdef`**，空态/错误态/加载态齐全。
4. **自测**：本地用真实请求验证正向 + 至少 1 个负向；**导出、上传等分端项双端各验一次**。
5. **联调记录**：在 `target/fx-http/` 留存请求/响应/账号/端点/时间/**端类型**；敏感信息（token、密码、手机号）**不入证据**。
6. **缺陷登记**：按 §5.5 分级；修复后回归并更新记录。
7. **契约变更**：后端改动 → knife4j 更新 → 前端重新执行 openapi-typescript-codegen 生成 → 适配 → 回写《前端开发文档.md》对应章节。

### 5.4 联调节奏与同步

- 每阶段至少一次全量冒烟（脚本化 HTTP 取证，参考 R9 的 Python urllib + curl multipart 方式），**分端结果分别记录**。
- 每日同步：阻塞缺陷、契约变更、夹具数据状态（避免脏数据互相干扰）。
- 阶段出口评审：门禁证据 + 遗留问题清单 + 是否进入下一阶段。

### 5.5 缺陷分级

| 级别 | 定义 | 处理时限 | 示例 |
| --- | --- | --- | --- |
| P0 | 主流程不可用 / 数据错误 / 安全问题 | 立即修复，阻塞发布 | 登录失败、越权访问、导出乱码、ID 精度丢失、**小程序端走了含 fetch 的生成物 / 导出未分端在小程序失败 / 误用 process.env 真机崩溃** |
| P1 | 重要功能异常但有绕行 | 当前阶段内修复 | 分页错乱、错误提示缺失、绑定流程中断、**H5 刷新 404（SPA fallback 缺失）** |
| P2 | 体验/文案/边界 | 排期修复 | 空态文案、加载动画、次要样式 |

### 5.6 证据与清理要求

- 证据目录：`target/fx-http/`（与 `target/r9-http/` 分离）；文件名带阶段、端点标识与**端类型**。
- 夹具清理：联调结束后仅**逻辑删除** `fx`/`FX` 前缀数据，并复核基线（user/activity/category/notification 等活跃计数与 `operation_log` 追加行数）。
- 临时文件：含 token/密码的临时文件用完即删；凭据类文件不得留在仓库内。
- Redis：联调产生的键逐个显式 `DEL`（禁止 `FLUSHDB`），并记录 DBSIZE 前后值。

---

## 6. 质量门禁与验收（DoD）

### 6.1 阶段门禁

见 §4 表「出口门禁」；每阶段必须留存可复核证据（命令输出/响应/截图/报告），未达标不得进入下一阶段。

### 6.2 总体验收（前端双端 + 联调）

- [x] 前端 Vite/CLI 工程**双端均可编译、可打包（`build:h5` + `build:mp-weixin`）**，无 TS 类型错误；工程内无 `process.env` 引用。（F6 复核：type-check/build:h5/build:mp-weixin EXIT=0，process.env 0，`F6-T08-*`）
- [x] openapi-typescript-codegen 生成（原生吃 Swagger 2.0、仅取类型 models）可重复执行，类型覆盖 65 端点且与 knife4j 一致（`Long`→string、日期为 string、`Page«VO»` allOf 平铺无字段丢失）。（F6：generated 104 文件逐文件 SHA 与 F1 差异 0）
- [x] 账号登录、登出、当前用户、token 注入与 `40100` 处理通过；**小程序登录态不依赖 cookie/session 亦正常**。
- [x] 小程序 `wx.login` → `login` → `session` → `bind` → `logout` 全链路通过（含 `40331`/`40337`/`40330` 负向）。（F6：wx stub 契约 14 步含 40334 新语义；R9 TD-21 曾用真实凭据联调；生产真实凭据复测登记 EXT-F6-04）
- [x] 学生端核心业务（活动/报名/签到/评价/学分/通知/上传）**双端**正向 + 关键负向通过。
- [x] 管理端能力（活动管理、审核、名单与导出、签到码/补签/作废、学分发放与导出、通知群发、看板、审计、用户管理）通过，非管理员 `40101` 生效。
- [ ] **导出分端达标：H5 触发浏览器下载并可本地打开 xlsx；小程序落盘并真机 `openDocument` 成功打开**；上传在 COS 就绪后双端正向成功。（H5 已证；MP 真机 `openDocument` 为 **EXT-F6-06**、COS 正向上传为 **EXT-F6-08**，未解除前不勾选）
- [x] 全量冒烟报告（分端）与缺陷清单齐备，无 P0/P1 遗留（F5 达成：65 端点 PASS 59/BOUNDARY 6/FAIL 0；H5/MP 23 页回归；`F5-T09-defects.md`；前端 P0/P1=0，后端观察 OBS-F5-01～05 只记录；F6 已修复 OBS-F5-01/02）。
- [ ] **§6.3 小程序专属门禁全绿 + §6.4 H5 专项门禁全绿 + 共用项（knife4j 鉴权、COS、回滚演练）达标。**（F6：§6.4 本地项全绿〔EXT-F6-07 生产域名/HTTPS/Nginx〕；§6.3 本地项全绿〔EXT-F6-01～06〕；共用项达成含 TD-F6-01 缺口〔**TD-F6-01 已由 SEC-02 v3.9.3 关闭，共用项须注入强 `CASP_KNIFE4J_*` 后复验**〕；外部前置解除后勾选）

### 6.3 小程序端专属门禁（新增，任一缺失即小程序端不可发布，H5 不受影响）

- [ ] `manifest.json` 中 `mp-weixin.appid` 非空且配置正确。（F6 本地：非空且 manifest:53 / project.config.json / unpackage 产物三处一致 `wxb777aa786d0e9363`；**归属正确性 EXT-F6-01** 待账号方确认，未解除不得发布）
- [ ] 微信公众平台已登记 **request / uploadFile / downloadFile 三类合法域名，全部 https**（禁止 localhost）。（F6 本地：`.env.production` 两键 https 非 localhost 占位；**平台登记与域名替换 EXT-F6-02**，未解除不得发布）
- [ ] **隐私协议已发布**（`getPhoneNumber` 取手机号硬前置）。（仓库不可达公众平台 → **EXT-F6-03**，未解除不得发布）
- [x] 后端 `CASP_WX_ENABLED=true` 且 `WX_MINI_APPID`/`WX_MINI_SECRET` 已注入，`CASP_WX_STUB_ENABLED=false`。（F6：prod 守卫矩阵缺 appid/secret 与 stub=true 均 fail-fast、占位 env 全量启动仅日志布尔；生产真实凭据联调 **EXT-F6-04**）
- [x] `getPhoneNumber` 真机补测通过；**未补测前隐藏手机号入口**。（F6：入口 `v-if=false`→产物 `wx:if="{{false}}"` 恒不渲染；真机补测 **EXT-F6-05**）
- [ ] 导出经 `getFileSystemManager` 落盘 + `openDocument` 真机成功打开。（模拟器落盘/调用链见 F4；真机 **EXT-F6-06**）

### 6.4 H5 端专项（新增，H5 无合法域名/隐私协议约束，门禁区别于小程序）

- [x] 路由采用 `history` 或 `hash` 模式；若用 `history`，**后端/Nginx 已配置 SPA fallback**（否则刷新 404）。（F6：采用 **hash**，直达/刷新通过，无需 fallback）
- [x] 登录态在 H5 可 `localStorage` 持久化，并可叠加 Cookie 通道（不影响仅 token 主链路）。（F6：已决策不叠加 Cookie；`casp_login_token` localStorage 持久化 + 刷新保持，42 API 请求 0 Cookie）
- [x] 线上后端 CORS `allowedOriginPatterns` 已覆盖 H5 实际访问域名。（F6：两个不同 https Origin 回显 ACAO/ACAC，预检 200，`F6-T04-cors.txt`）
- [x] 静态资源与 `publicPath` 部署策略明确（CDN / 子路径）。（F6：域名根路径 `/` 部署，生产构建部署态模拟通过；真实域名/HTTPS/Nginx **EXT-F6-07**）
- [x] 导出经 Blob + a 标签下载并可本地打开。（F6：生产构建捕获 Blob→xlsx 落盘，PK/unzip/表头独立解析；非空真实下载沿用 F4）

---

## 7. 风险与缓解

| 风险 | 影响 | 缓解 | 责任 |
| --- | --- | --- | --- |
| knife4j 为 **Swagger 2.0**（hey-api 主线只吃 3.0，无法直连） | 接口层无法直连生成 | **已改用 openapi-typescript-codegen**：原生支持 Swagger v2，直接吃 `/v2/api-docs`、无需转换；生成后校验 `$ref`/`allOf`/`Long`/`Date` format | 前端 |
| openapi-typescript-codegen 默认产物含 services/core（axios/fetch/xhr）运行时 | 小程序端不可执行 | 只采用生成的 models 类型，不调用内置 `ApiClient`/services；运行时统一走 `http.ts`；F1 门禁核验业务代码不引用生成物运行时 | 前端 |
| 小程序无 `fetch`/完整 XHR | 官方 client / 自定义 client 不可用 | 采用「生成类型 + 自研 `uni.request` 封装」，双端共用传输层 | 前端 |
| **导出为 POST 二进制，双端落盘方式不同** | 小程序无 Blob/document、`downloadFile` 仅支持 GET | 条件编译分端：H5 Blob+a；小程序 `getFileSystemManager`+`openDocument`（真机验证）；「导出改 GET」登记为技术债（§8.1） | 前端（+ 后端债） |
| HBuilderX 工程 npm + TS 链路不确定 | 双端构建/TS/env/生成受阻 | **已决策改 Vite/CLI（`@dcloudio/uni-preset-vite`）为主选**，F0 优先跑通双端 build | 前端 |
| `.env` 动态键名 / `process.env` 误用 | 小程序真机 `process is not defined` / 常量注入失效 | 仅用 `import.meta.env` 静态引用，禁用动态键名与 `process.env`；F0 门禁真机验证注入 | 前端 |
| baseURL 未分端 | 小程序 localhost/http 直连失败 | 【端 × 环境】二维配置，条件编译区分；F0 门禁含小程序真机验 | 前端 |
| 鉴权通道误用 cookie | 小程序登录态异常 | 小程序仅 `X-Login-Token`；F2 门禁验证无 cookie 场景 | 前端 |
| `Long`→字符串 / 日期格式漂移 | ID 精度丢失、日期解析失败 | 类型层统一 `string`；封装层统一日期格式化；F1 门禁校验日期为 string；单测/抽样 | 前端 |
| COS 未配置 → 上传 `50000` | 头像/封面/评价图不可用 | 联调期以提示兜底；F6 已验证边界 `40100/50000/40000` 与 `CASP_COS_HOST` 可配；**P0 已补三类 biz 校验与随机文件名（去 svg、临时文件固定前缀）**；**正向上传待 EXT-F6-08**（真实凭据注入后复验 URL 可达） | 后端 + 运维 |
| 生产缺 COS env 不 fail-fast（DV-R9-07）→ **F6 已关闭** | 静默错配 | F6 D-5 新增 `CosClientConfig` prod fail-fast 并实测矩阵；发布清单仍须显式列出 4 变量。**TD-F6-01 已由 SEC-02（v3.9.3）关闭**：`Knife4jProdGuardConfig` prod 启动期校验 `knife4j.basic.enable=true` 且 `CASP_KNIFE4J_USERNAME/PASSWORD` 非空、不含 `${`，缺失/占位符/basic 未开即 fail-fast；有效凭据下 401/401/200 保持；发布仍须按检查单注入强凭据（FUNC-07） | 后端 |
| 小程序开关默认关闭 / 域名与隐私协议未配 / appid 归属未确认 | 小程序端发布阻塞 | F6 已证本地项：appid 三处一致 `wxb777aa786d0e9363`、生产模板 https 非 localhost、手机号入口隐藏、守卫/stub 契约；**EXT-F6-01～06** 待账号方/真机，未解除不得发布 | 后端 + 账号方 |
| 手机号正向未联调 + 隐私协议未声明 | `/wx/mini/phone` 不可用 | 需真实 `getPhoneNumber` code + 隐私协议补测；未补测前隐藏入口 | 前端 + 后端 + 账号方 |
| CORS 表述被误当小程序生效 | 小程序误判域名策略 | CORS 仅 H5 生效；小程序走合法域名白名单（§2.1、§6.3） | 前端 + 后端 |
| CORS 全放行（`*` + credentials） | 任意站点可跨域读响应 | **已修复（P0 D-3，v3.9.1）**：`CorsConfig` 改白名单 `casp.cors.allowed-origin-patterns`（默认本机来源，env `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` 覆盖），仅暴露 `Content-Disposition`；生产注入登记 TD-P0-01 | 后端 + 运维 |
| 上传校验缺失（封面/评价无限制、svg 可传、拼原文件名） | 任意文件上传/路径隐患 | **已修复（P0 D-1，v3.9.1）**：三类 biz 大小/后缀校验（头像 1MB、媒体 5MB、jpeg/jpg/png/webp、去 svg），文件名 `8位随机.小写后缀`，临时文件固定前缀 | 后端 |
| `/user/get/vo` 横向越权返回他人 PII（SEC-01） | 任意登录用户遍历自增 id 获取学号/学院/班级/手机号 | **已修复（v3.9.2）**：`UserService.getUserVO(user, viewer)` 视角裁剪，本人/管理员完整、其他登录用户仅 `id/userName/userAvatar/userProfile/userRole`（敏感字段 `null`）；控制器显式校验 `40000/40400/40100`；手机号落库明文与频控遗留登记 SEC-09 | 后端 |
| H5 `history` 无 SPA fallback | 刷新 404 | 后端/Nginx 配 fallback 或改 `hash`（§6.4） | 前端 + 运维 |
| 降序常量带前导空格 | 排序结果错误 | **已修复（P0 D-4，v3.9.1）**：`SORT_ORDER_DESC = "descend"` | 后端 |
| `Page«VO»` 泛型/继承生成异常 | 评价/分页字段丢失 | F1 门禁专门抽样核验 allOf 平铺与模型名 | 前端 |
| 测试数据污染共享库 | 基线被破坏 | `fx` 前缀夹具 + 仅逻辑删除 + 阶段末基线复核 | 全体 |
| `/wx/mini/bind` 已绑定会话可改绑并软删原账号（OBS-F5-02）→ **F6 已修复** | 账号被越权改绑/软删 | F6 D-6：已绑定用户再 bind 另一账号抛 `40334 WX_ACCOUNT_BOUND`，不软删原账号/不改绑（保留首次绑定/幂等/40336/40337，DV-F6-03）；wx stub 14 步 + 单测 wt13 回归；前端绑定入口仅 `needBind=true` 展示 | 后端 + 前端 |
| 生产 H5 域名/HTTPS/Nginx 未就绪 | H5 发布阻塞 / 刷新或 CORS 异常 | F6 已证 hash 路由无需 fallback、根路径 publicPath、CORS 任意 Origin 回显、导出 Blob 可解析；**EXT-F6-07** 就绪后替换 `.env.production` 域名重打包并复测 | 运维 + 前端 |
| H5 Chrome 157 下载落盘受限 / MP automator storage 注入受限（BD-F5-04/05） | 自动化证据缺口被误读 | 以 Blob 字节捕获 + xlsx 独立解析 + HTTP 导出件 + F4 落盘实证共同覆盖；MP 40100 由 H5/HTTP 覆盖；边界如实登记不冒充 | 前端 |
| git 历史 `dump.rdb` 含会话令牌（SEC-03） | 若仓库曾对外推送/共享，历史 token 可被提取重放；根因 Redis RDB 落仓库目录 | **已处置（v3.9.4）**：本地历史重写+旧对象清除+远端 `feature/p0-baseline` force push（旧 98bf277→新 42a7d54）；根 `dump.rdb` 删除；Redis 关闭 RDB 快照（`save ""`）+ README 防复发；旧 token 当前 Redis DB1/DB2=0 已失效。**平台残余已处置（v3.9.7）**：按用户选择旧仓库转私有并更名归档 `campus-activity-service-platform-archive-sec03`，原名新建公开仓库（id `1507958842`）并推送干净历史 `940332c`；旧 commit API `422`、旧 raw 带 cache-buster `404`、归档私有仓 raw `404`；归档私有仓待账号方网页手动删除 | 仓库所有者 + 后端 |
| 用户分页排序 `sortField` 绕过/任意列排序（SEC-04） | 恶意排序字段可致 SQL 报错或排序子句改写（低，仅 admin 端点） | **已修复（v3.9.5）**：`SqlUtils.validSortField` 收紧 `^[a-zA-Z0-9_]+$`；用户分页白名单 `{id,userName,studentNo,userRole,createTime,updateTime}`，非法/非白名单回落 `ORDER BY id ASC`；`isAscOrder` 兼容 `ascend/asc/descend/desc`；单测 13/13 + HTTP 7/7 + 全量 115 | 后端 |
| 契约变更未同步 | 线上字段错配 | 变更流程（§5.3.7）+ 每次生成纳入 CI/脚本 | 全体 |

---

## 8. 技术债、待决策与红线

### 8.1 承接自后端 / 本期新增技术债（不在前端阶段解决）

| 编号 | 内容 | 状态 |
| --- | --- | --- |
| TD-19 / TD-20 | 唯一键与并发控制（单实例 + 应用层幂等规避） | 保持 OPEN；多实例或新增撤销/删除端点前必须完成 DDL 专项或分布式锁 |
| TD-05 | 待产品决策 | OPEN |
| TD-10 | 保留 ES starter | 已决策保留 |
| DV-R9-07 | 生产缺 COS 环境变量不 fail-fast | **已关闭（F6 D-5）**：`CosClientConfig.cosClient(Environment)` prod profile 对 4 变量 fail-fast（不打印值），dev/test 行为不变；prod 守卫矩阵实测 case5 |
| **DV-FE-01（新增）** | **导出接口为 POST，`uni.downloadFile` 仅支持 GET 不适用**：小程序落盘走 `getFileSystemManager`+`openDocument` 为主路径；「导出接口改 GET」登记为技术债，若实施需另立后端阶段（涉接口语义变更，触发红线评审） | OPEN（前端已用主路径规避） |
| **TD-F6-01（新增）** | prod 缺 `CASP_KNIFE4J_USERNAME/PASSWORD` 时仍启动成功且未解析占位符字面值成为有效 Basic 凭据（无认证/空凭据仍 401） | **已关闭（SEC-02，v3.9.3）**：`Knife4jProdGuardConfig` prod 启动期校验 `knife4j.basic.enable=true` 且解析后 username/password 非空、不含 `${`，缺失/占位符/basic 未开即 fail-fast（不打印值）；有效凭据 401/401/200 保持；发布仍须按检查单注入强凭据（FUNC-07 保留为发布前置） |
| **TD-P0-01（新增）** | 生产 H5 跨域来源需注入 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`（逗号分隔实际 H5 域名）；未注入时默认仅 `http://localhost:*`/`http://127.0.0.1:*` 可跨域 | OPEN（发布硬前置：与 EXT-F6-07 一并核对；CORS 仅影响浏览器跨域，同源部署不受影响） |
| **SEC-09（新增）** | SEC-01 遗留加固（D-4/D-5）：`user.userPhone` 明文落库（输出侧已对非本人/非管理员置 `null`）；`/user/get/vo` 无接口频控 | OPEN（低；落库加密/脱敏需单独评审 DDL 与存量回显方案；频控按产品需要另立） |
| **SEC-03（新增）** | git 历史 `dump.rdb` 会话令牌（公开 GitHub 仓库 `feature/p0-baseline` 曾推送） | **已关闭（v3.9.7）**：历史重写/旧对象清除/force push/根 dump.rdb 删除/Redis `save ""`（v3.9.4）+ 旧仓库转私有归档 + 新公开仓库重建推送 `940332c`（id `1507958842`）；旧 commit API `422`、旧 raw 带 cache-buster `404`、归档私有仓 raw `404`；归档私有仓待账号方手动删除；旧 token 当前 Redis DB1/DB2=0 不可重放；TTL 未改（D-4） |
| — | COS 上传正向未验证、`CASP_COS_HOST` 真实值 | F6 已证边界与 host 可配（env `CASP_COS_HOST` 可覆盖，默认 `https://yupi.icu`）；**正向上传 EXT-F6-08**（发布硬前置） |
| — | `/wx/mini/phone` 正向未联调 + 隐私协议未声明 | F6 已证入口隐藏与 prod 守卫；真实 code/真机补测 **EXT-F6-04/EXT-F6-05** + 隐私协议 **EXT-F6-03** |
| — | `SORT_ORDER_DESC` 前导空格 | **已关闭（P0 D-4，v3.9.1）**：改为 `"descend"` |

### 8.2 前端新增待决策 / 已决策

1. **构建方式：已决策——CLI + Vite（`@dcloudio/uni-preset-vite`）为主，HBuilderX 内置构建为可选。**
2. **导出落盘：已决策——小程序 `getFileSystemManager` + `openDocument` 为主路径，H5 用 Blob + a 标签；「导出改 GET」列为技术债（DV-FE-01）。**
3. 状态管理是否引入 Pinia（页面规模决定）。
4. 是否需要 H5 管理端独立部署（若需要，管理端与小程序共用接口层）。
5. 路由模式 `history` vs `hash`（若选 `history` 需后端/Nginx SPA fallback，见 §6.4）。

### 8.3 阶段内不做（避免范围膨胀）

- 不新增后端接口、不改表结构、不改既有接口语义（「导出改 GET」等如需变更另立阶段并评审）。
- 不在前端阶段处理 TD-19/TD-20、ES、唯一键等后端专项。
- **不交付 App 端**（本期仅 H5 + 微信小程序）。

### 8.4 项目红线（必须遵守）

- **零 DDL**：未经评审不得改表结构；**禁止在共享/生产库执行 `sql/create_table.sql`**。
- **零物理删除**：清理只用逻辑删除（`deleteTime`）；禁止 `DELETE`/`TRUNCATE`。
- **不停服务**：禁止停止本机 MySQL / Redis。
- **不泄露凭据**：密钥、token、密码、手机号不得写入日志、审计、证据或仓库文件。
- **不提交**：未经明确要求不执行 `git commit`。
- **保留账号**：`id=1/2/4/5` 不得修改。
- **审计**：`operation_log` 只追加，不删改。

---

## 9. 风险落地优先级（对照建议书修订清单）

| 级别 | 本文位置 | 修订要点 | 影响端 |
| --- | --- | --- | --- |
| P0 | §4 F1 / §7 / §3.1 | 接口生成改用 openapi-typescript-codegen（原生吃 Swagger 2.0、去掉转换），只取类型 models；门禁增 `$ref`/`allOf`/`Long`/`Date` 校验 | 双端 |
| P0 | §4 F4/F6 / §6.2 / §3.3-8 | 导出验收改分端口径：小程序落盘 + 真机 `openDocument`，H5 浏览器下载 | 双端 |
| P0 | §8.1 DV-FE-01 / §8.2-2 | 落盘主路径确定（`getFileSystemManager`），「导出改 GET」登记技术债 | 小程序 |
| P1 | §3.2 / §3.3-10 | 生成物明确只取类型 models、内置 services/core 不用，运行时走 `http.ts` | 双端 |
| P1 | §3.3-3a / §4 F0 | `.env` 补静态替换/禁动态键名/禁 process/真机验，baseURL 二维配置 | 双端 |
| P1 | §3.3-9 / §4 F2 | 明确小程序仅走 token，禁用 session/cookie | 小程序 |
| P2 | §3.1 / §4 F0 | 构建方式提为主选：CLI（`@dcloudio/uni-preset-vite`） | 双端 |
| P2 | §2.2-6 / §4 F1 门禁 | 补 `Page«VO»` 泛型/继承模型名抽样核验 | 双端 |
| P2 | §2.1 / §7 | CORS 加注「仅 H5 生效；小程序走合法域名白名单」 | 双端 |
| 新增 | §5.2 / §6.2 / §6.3 | 补小程序 `getPhoneNumber` 隐私协议上线门禁 | 小程序 |
| 新增 | §6.3 / §6.4 | 增「小程序端专属门禁」「H5 端专项」小节 | 双端 |

---

## 10. 进度看板

| 阶段 | 状态 | 出口门禁 | 备注（双端） |
| --- | --- | --- | --- |
| F0 工程化与联调基线 | ✅ 已完成（2026-12-21） | 双端可编译 ✅ + 匿名端点 `code=0` ✅ + token/40100 ✅ + `.env` 模拟器验 ✅ + 无 process.env ✅ | 手工 Vite/CLI 骨架；F0 三件套见 `doc/2026-12-18/F0-frontend-scaffold-16-26-41-*`；G-F0-4 真机部分用户裁决放行、并入 F6（§6.3） |
| F1 接口层生成 | ✅ 已完成（2026-12-21） | 65 端点覆盖 ✅ + 抽样 8 端点 DIFF=0 ✅ + `Page«VO»` 泛型无丢失 ✅ + 两次生成 SHA256 一致 ✅ + 无运行时 ✅ + type-check/双端 build ✅ + 无 process.env/越界 uni.request ✅ | openapi-typescript-codegen 直吃 v2 + int64→string 归一化；F1 三件套见 `doc/2026-12-21/F1-api-layer-09-00-43-*`；DV-F1-01～03；后端零改动、未 commit |
| F2 鉴权与登录 | ✅ 已完成（2026-12-21） | 账号登录正/负向 ✅ + 小程序全链路 stub 契约 ✅（真实 code 顺延 F6）+ 无 cookie ✅ + 守卫恢复 ✅ + type-check/双端 build ✅ | store/守卫/3 页落地；F2 三件套见 `doc/2026-12-21/F2-auth-login-09-47-04-*`；DV-F2-01～04；G-F2-2 条件达成（MP 模拟器端到端受限）；后端零改动、未 commit |
| F3 学生端核心业务 | ✅ 已完成（2026-12-22） | 双端正向 ✅ + 关键负向（40313/40314/40316/40317/40312）✅ + 上传 COS 未配置 `50000` ✅ + 头像上传链路 ✅ + 回归（type-check/双端 build/generated/F0+F2）✅ | tabBar 4 项 + 7 业务页 + `usePagedList`；F3 三件套见 `doc/2026-12-21/F3-student-core-11-12-55-*`；DV-F3-01～08；后端零改动、DB 回基线、Redis 0、未 commit |
| F4 发起人/管理端 | ✅ 已完成（2026-12-22） | 管理正向（12 页/双端）✅ + `40101`/`40310`/`40100` 负向 ✅ + **导出分端条件达成**（H5 下载+xlsx 解析 ✅；MP 模拟器落盘+openDocument 调用链 ✅；真机打开顺延 F6）✅ + 审计 ✅ + 构建/回归 ✅ | `pages-admin/` 分包 12 页 + `export.ts` + `DateTimePicker.vue`；F4 三件套见 `doc/2026-12-22/F4-admin-portal-10-24-05-*`；DV-F4-01～10；后端零改动、DB 回基线、Redis 0、凭据复扫 0、未 commit |
| F5 联调与回归 | ✅ 已完成（2026-12-22） | 65 端点矩阵 59 PASS/6 BOUNDARY/0 FAIL ✅ + 双端 23 页回归（H5 35/35、MP 31 项+对账）✅ + 并发幂等①-⑥ ✅ + 边界/images/wx stub ✅ + type-check/双端 build/generated/受保护零改动 ✅ + 清理对账/凭据复扫 0 ✅ | 零源码改动；F5 三件套见 `doc/2026-12-22/F5-smoke-regression-11-13-08-*`；OBS-F5-01～05、BD-F5-01～06、DV-F5-01～10；后端零改动、DB 回基线、operation_log 692→913、Redis 36→0、未 commit；证据 `target/fx-http/F5-*` 61 文件 |
| F6 上线准备 | ✅ 已完成上线准备（2026-12-22；**G-F6-1 条件达成** / **G-F6-4 外部阻塞**） | G-F6-2 H5 全绿 ✅ + G-F6-3 共用项（knife4j 401/401/200、prod 守卫矩阵、OBS-F5-01/02 修复、TD-F6-01 登记）✅ + G-F6-5 回滚 9.98s/9.07s + 备份 ✅ + G-F6-6 后端 78 测试/双端构建/静态 0/generated 0 ✅ + G-F6-7 清理回基线/凭据复扫 0/未 commit ✅ + **G-F6-1 本地项全绿（EXT-F6-01～06 待账号方/真机）** + **G-F6-4 EXT-F6-08（无真实 COS 凭据，正向未执行）** | 后端 4 文件最小改动（COS fail-fast/COS_HOST/bind 40334/@AuthCheck）+ 测试 wt13；新 jar `2131f156…`；F6 三件套见 `doc/2026-12-22/F6-release-readiness-21-23-57-*`；交付 `target/fx-http/F6-release-checklist.md`、`F6-release-rollback-record.md`；DV-F6-01～09、EXT-F6-01～08、TD-F6-01、BD-F6-01；外部前置未解除前对应端不得发布 |
| P0 缺陷修复补票 | ✅ 已完成（2026-12-22） | G-P0-1～7 全部达成 ✅：上传校验矩阵 ✅ + WxMp 移除（api-docs 65 键、`/api/setMenu` 与 `/api/` 404）✅ + CORS 白名单（允许/拒绝/环境变量覆盖实测）✅ + 排序常量 ✅ + 探针页清理与标题统一（主包 10 + 分包 12）✅ + 后端全量 89 测试（88 执行 + 1 既有 skip）/package/jar 冷启动 HTTP 取证 ✅ + 前端 type-check/双端 build ✅ + 基线 4 + 修复 3 commit ✅ | 三件套 `doc/2026-12-22/P0-defects-22-15-22-*`；证据 `target/p0-http/` 10 文件 + `target/p0-*.log`；DV-P0-01～05、TD-P0-01；未 push；api-docs 67→65 键、CORS 白名单、上传校验与文件名口径取代 F6 旧口径（§2.2-8） |
| SEC-01 高优先级漏洞修复 | ✅ 已完成（2026-12-22） | G-SEC1-1～6 全部达成 ✅：学生查他人仅公开字段（敏感全 `null`）✅ + 本人/管理员完整字段 ✅ + 列表 admin-only（学生 40101）✅ + 匿名 40100/40400/40000 ✅ + 单测 6/6、全量 95（94+1 skip）/package/jar 冷启动 HTTP 8/8 ✅ + 数据逻辑清理残留 0/Redis 0/8101 释放 ✅ | 三件套 `doc/2026-12-22/SEC-01-user-pii-22-33-12-*`；证据 `target/sec1-http/` 9 文件 + `target/sec1-*.log`；DV-SEC1-01；遗留 SEC-09（手机号落库明文/频控）；未 commit |
| SEC-02 生产 Knife4j 启动期 fail-fast（TD-F6-01） | ✅ 已完成（2026-12-23） | G-SEC2-1～7 全部达成 ✅：prod 缺凭据/占位符/缺其一/basic=false 均 rc=1 无 Started 8101 空闲 ✅ + 有效凭据启动 401/401/200 ✅ + dev 冒烟 `code=0` ✅ + 单测 7/7、全量 102（101+1 skip）/package ✅ + 数据逻辑清理残留 0/Redis 0/8101 释放 ✅ | 三件套 `doc/2026-12-23/SEC-02-knife4j-guard-08-38-57-*`；证据 `target/sec2-http/` 7 文件（含 run-summary）+ `target/sec2-*.log`；DV-SEC2-01～05；TD-F6-01 关闭；未 commit |
| SEC-03 git 历史 `dump.rdb` 会话令牌处置 | ✅ 已完成（2026-12-23） | G-SEC3-1/3/4/5 达成 ✅ + **平台残余已处置（v3.9.7）**：本地历史无 dump.rdb/旧对象不可访问 ✅ + force push 至 42a7d54 ✅ + 根 dump.rdb 删除/Redis `save ""`/README ✅ + 旧公开仓库转私有归档 `campus-activity-service-platform-archive-sec03` + 新公开仓库重建（id `1507958842`，推送 HEAD `940332c`+收口文档提交，默认分支 feature/p0-baseline）✅；旧 commit API `422`、旧 raw 带 cache-buster `404`、归档私有仓 raw `404`、新头 raw dump.rdb `404` | 三件套 `doc/2026-12-23/SEC-03-git-history-08-59-36-*`；证据 `target/sec3-http/` + `T-SEC3-05-*` + `target/sec3-old-commit-before.json`；旧→新 SHA 映射见 build §2、重建记录见 §12；归档私有仓待账号方网页手动删除；旧 token 已失效 |
| SEC-04 用户分页排序白名单 | ✅ 已完成（2026-12-23） | G-SEC4-1～5 全部达成 ✅：`SqlUtils` 仅 `[A-Za-z0-9_]` ✅ + 用户排序白名单/恶意与非白名单回落 `id ASC` ✅ + HTTP 7/7（默认/`userName\t#`/`id desc`/`userPassword` 均升序、`id+descend` 降序、40100/40101）✅ + 定向 13/13、全量 115（114+1 skip）/package ✅ + 清理残留 0/Redis 0/8101 释放 ✅ | 三件套 `doc/2026-12-23/SEC-04-user-sort-09-07-55-*`；证据 `target/sec4-http/` 8 文件 + `target/sec4-*.log`；DV-SEC4-01；前端/yml/pom 零改动；未 commit |
| P0 级安全修复交付（SEC-01/02/04） | ✅ 已交付（2026-12-23；SEC-03 平台残余另列） | 后端修复+测试提交 `c13588c` ✅ + 交付文档（三件套/总纲/漏洞清单/前端文档/README）提交 ✅ + 推送 `origin/feature/p0-baseline` 同步 ✅ + 全量 115（114+1 skip）0 Fail/0 Err + 打包/HTTP 证据齐备 ✅ | SEC-01（单测 6/6+HTTP 8/8）、SEC-02（单测 7/7+HTTP 6/6）、SEC-04（单测 13/13+HTTP 7/7）；SEC-03 残余 GitHub 平台缓存待账号方（漏洞清单保持未关闭）；详见 `doc/2026-12-22/SEC-01-*`、`doc/2026-12-23/SEC-02/03/04-*` |

---

## 11. 下一步（立即可执行）

1. **F0 已完成（2026-12-21）**：Vite/CLI 工程、请求层、探针页已落地并取证，见 [F0 build](doc/2026-12-18/F0-frontend-scaffold-16-26-41-build.md)；遗留：小程序真机 `.env` 验证（并入 F6 §6.3）、appid 确认（D-7）。
2. **F1 已完成（2026-12-21）**：`openapi-typescript-codegen` 直吃 Swagger 2.0 + int64→string 归一化，`src/api/generated`（103 models-only）+ 65 端点模块封装落地，G-F1-1～5 全达成，见 [F1 build](doc/2026-12-21/F1-api-layer-09-00-43-build.md)；《前端开发文档》§10 已回写为现行口径。
3. **F2 已完成（2026-12-21）**：`src/stores/user.ts` + `src/utils/auth.ts` + 3 页（login/wx-login/mine）+ 探针页入口落地；G-F2-1/3/4/5 达成、G-F2-2 条件达成（stub 契约层全绿，真实 code 前端补测顺延 F6），见 [F2 build](doc/2026-12-21/F2-auth-login-09-47-04-build.md)；《前端开发文档》§4.5 已补前端实现口径。
4. **F3 已完成（2026-12-22）**：`usePagedList` + `format.ts` + 7 业务页 + 原生 tabBar 4 项 + mine 页追加落地；G-F3-1～5 全部达成（双端正向 + 40313/40314/40316/40317/40312 负向 + 上传 50000 + 回归），见 [F3 build](doc/2026-12-21/F3-student-core-11-12-55-build.md)；《前端开发文档》§1.3/§4.6/§5 已回写；遗留：评价 `images` 格式、MP 扫码真机、头像上传 COS 正向（顺延 F6）。
5. **F4 已完成（2026-12-22）**：`src/pages-admin/` 12 页分包 + `utils/export.ts`（分端导出）+ `components/DateTimePicker.vue` + mine 管理台入口落地；G-F4-1/2/4/5/6 达成、G-F4-3 条件达成（H5 下载+xlsx 解析、MP 模拟器落盘+openDocument 调用链；真机打开顺延 F6 §6.3），见 [F4 build](doc/2026-12-22/F4-admin-portal-10-24-05-build.md)；《前端开发文档》§4.7 已回写；遗留：MP 真机 openDocument、`/user/list/page/vo` 与 `/user/get/vo` 缺 `@AuthCheck` 后端观察、通知空内容后端校验观察。
6. **F5 已完成（2026-12-22）**：全量 65 端点 HTTP 冒烟（PASS 59/BOUNDARY 6/FAIL 0，wx stub 契约 12 步）、H5+MP 双端 23 页回归、弱网/错误/空态、报名/签到并发幂等、导出/上传/评价 images/wx 边界复核、构建静态回归与清理对账全部达成；前端 P0/P1=0、F5 零源码改动；后端观察 OBS-F5-01～05、边界 BD-F5-01～06、偏差 DV-F5-01～10 见 [F5 build](doc/2026-12-22/F5-smoke-regression-11-13-08-build.md)；《前端开发文档》§4.8/§13/§14 已回写。
7. **F6 上线准备已完成（2026-12-22）**：本地可证门禁全部取证（H5 专项、共用项、备份与回滚、构建/测试、清理），OBS-F5-01/02 已最小修复回归、COS prod fail-fast 落地关闭 DV-R9-07；交付 `F6-release-checklist.md` 与 `F6-release-rollback-record.md`，见 [F6 build](doc/2026-12-22/F6-release-readiness-21-23-57-build.md)。**下一步＝按发布硬前置解除外部阻塞**：EXT-F6-01～06（appid 归属、三类合法域名、隐私协议、真实凭据真实 code、getPhoneNumber 真机、openDocument 真机）→ 小程序可发；EXT-F6-07（生产域名/HTTPS/Nginx，替换 `.env.production` 重打包）→ H5 可发；EXT-F6-08（真实 COS 凭据 + `/file/upload` 正向可达）→ 上传能力可用；生产注入 knife4j 2 变量（TD-F6-01）与 COS 4 变量等全量 env；不执行未授权 commit。
8. **契约冻结**：以 knife4j 当前文档作为前端阶段契约基线；任何后端改动走 §5.3.7 变更流程 → 重跑 `npm run gen:api` → 回写文档。
9. **P0 缺陷修复补票已完成（2026-12-22）**：上传三类 biz 校验/去 svg/随机文件名、WxMp 模板模块整体移除（api-docs 67→65 键）、CORS 白名单可配置（新增生产 env `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`，TD-P0-01）、`SORT_ORDER_DESC="descend"`、前端探针页下线与标题统一、工作区基线 4 + 修复 3 分组 commit；后端全量 89（88 + 1 skip）0 Fail/0 Err、package 成功、jar 冷启动与 HTTP 取证通过，前端 type-check/双端 build EXIT=0；见 [P0 build](doc/2026-12-22/P0-defects-22-15-22-build.md)。**下一步不变**：按发布硬前置解除 EXT-F6-01～08，生产额外注入 `CASP_CORS_ALLOWED_ORIGIN_PATTERNS`，并注意上传新口径（头像 1MB / 封面与评价 5MB / 仅 jpeg/jpg/png/webp）。
10. **SEC-01 高优先级漏洞修复已完成（2026-12-22）**：按《当前项目漏洞或缺陷.md》建议顺序，`/user/get/vo` 收敛为本人/管理员完整脱敏、其他登录用户仅 `id/userName/userAvatar/userProfile/userRole`（学号/学院/班级/手机/创建时间 `null`）；新增 `UserService.getUserVO(user, viewer)` 与 `UserControllerSecurityTest` 6 用例，全量测试 95（94+1 skip）0 Fail/0 Err、package 成功、jar 冷启动 + `target/sec1-http/` 8/8 PASS；临时用户/测试通知逻辑删除、Redis 清零、8101 释放；漏洞清单 SEC-01 移入已修复、遗留登记 SEC-09；根 plan v3.9.1→**v3.9.2**、前端开发文档 §5.1/§13 同步；见 [SEC-01 build](doc/2026-12-22/SEC-01-user-pii-22-33-12-build.md)。**下一步建议**：SEC-02（prod Knife4j fail-fast，TD-F6-01）。
11. **SEC-02 生产 Knife4j 启动期 fail-fast 已完成（2026-12-23）**：新增 `Knife4jProdGuardConfig`（仅 prod：要求 `knife4j.basic.enable=true` 且 `CASP_KNIFE4J_USERNAME/PASSWORD` 非空、不含 `${` 占位符，否则启动期中文异常 fail-fast、不打印值）；有效凭据下 prod 启动正常且 api-docs 401/401/200、doc.html 401/200 保持；dev/test 与前端零改动。单测 `Knife4jProdGuardConfigTest` 7/7、全量 102（101+1 skip）0 Fail/0 Err、package 成功、进程级 `target/sec2-http/` 6/6 PASS；临时用户/通知逻辑清理、Redis 0/0、8101 释放；漏洞清单 v1.2（SEC-02 关闭，FUNC-07 仍为发布前置）、根 plan v3.9.2→**v3.9.3**、前端开发文档 v1.2；见 [SEC-02 build](doc/2026-12-23/SEC-02-knife4j-guard-08-38-57-build.md)。**下一步建议**：SEC-03（git 历史 `dump.rdb` 会话令牌处置）。
12. **SEC-03 git 历史 `dump.rdb` 处置已完成本地/远端引用清理（2026-12-23；残余平台缓存待账号方）**：`git filter-branch` 从历史移除 `dump.rdb` 并清除本地旧对象（新 HEAD `42a7d54`，映射见 SEC-03 build §2），`git push --force origin feature/p0-baseline` 成功（旧 98bf277→新 42a7d54），仓库根 `dump.rdb` 删除，Redis 运行期+`redis.windows.conf` 关闭 RDB（`save ""`），README 补防复发说明，SEC-01/SEC-02 未提交工作区经 stash/pop 完整保留；DB 只读对账基线不变；证据 `target/sec3-http/` 11 文件。**残余（需账号方）**：公共 GitHub 平台仍按旧 SHA 提供旧 commit/blob/raw（API/raw 实测 200），请按 GitHub 文档联系 Support 清除缓存或临时私有/删除重建；旧 dump 中 3 token 在当前 Redis（DB1/DB2=0）已失效。见 [SEC-03 build](doc/2026-12-23/SEC-03-git-history-08-59-36-build.md)。**下一代码项建议**：SEC-04（用户分页排序白名单）。
13. **SEC-04 用户分页排序白名单已完成（2026-12-23）**：`SqlUtils.validSortField` 收紧为 `^[a-zA-Z0-9_]+$`；`UserServiceImpl` 用户排序白名单 `{id,userName,studentNo,userRole,createTime,updateTime}`，非法/非白名单回落 `ORDER BY id ASC`，`isAscOrder` 兼容 `ascend/asc/descend/desc`；新增 `SqlUtilsTest` 4 + `UserQuerySortTest` 9，定向 13/13、全量 115（114+1 skip）0 Fail/0 Err、package 成功、dev jar HTTP `target/sec4-http/` 7/7 PASS；临时用户 3410/3411 与测试通知 120 行逻辑删除、Redis 0/0、8101 释放；漏洞清单 v1.4（SEC-04 关闭，统计 29→28〔低 15→14〕，下一代码项 **SEC-05**）、根 plan v3.9.4→**v3.9.5**、前端开发文档 v1.3；见 [SEC-04 build](doc/2026-12-23/SEC-04-user-sort-09-07-55-build.md)。**下一步建议**：SEC-05（登录失败限流/锁定）。
14. **P0 级安全修复交付（2026-12-23）**：SEC-01/SEC-02/SEC-04 后端修复与测试已提交 **`c13588c`**（10 文件），三件套、总纲 v3.9.6、漏洞清单 v1.5、前端开发文档 v1.3、README 随交付文档提交并推送 `origin/feature/p0-baseline`（本地/远端同步）；全量测试 115（114+1 skip）0 Fail/0 Err，HTTP 证据 `target/sec1-http/`、`target/sec2-http/`、`target/sec4-http/` 齐备；SEC-03 本地历史/远端引用/根 `dump.rdb`/Redis 防复发已处置，唯一残余为 GitHub 平台仍按旧 SHA 缓存旧对象（待账号方 Support 清理/临时私有/重建），漏洞清单保持 SEC-03 未关闭。
15. **SEC-03 平台残余处置 / P0 全部收口（2026-12-23）**：按用户选择“删除并重建公开仓库”；因凭据无 `delete_repo`（`DELETE` 返回 403），采用等价重建：旧仓库转私有并更名归档 `campus-activity-service-platform-archive-sec03`，原名新建公开仓库 `Joel-jiao/campus-activity-service-platform`（id `1507958842`、private=false、0 fork、默认分支 feature/p0-baseline）并推送干净历史（HEAD `940332c` + 本收口文档提交）；验证旧 commit API `422`、旧 raw（`?cb=`）`404`、归档私有仓 raw `404`、新头 raw `dump.rdb` `404`；归档私有仓可由账号方在 GitHub 网页手动删除；漏洞清单 v1.6（SEC-03 移入已修复、统计 28→27〔中 4→3〕，P0 全部收口）；全量测试 115（114+1 skip）0 Fail/0 Err；见 [SEC-03 build §12](doc/2026-12-23/SEC-03-git-history-08-59-36-build.md)。**下一代码项**：SEC-05（登录失败限流/锁定）。

---

## 附录 A. 页面 ↔ 端点覆盖矩阵（规划，双端共用）

| 页面/模块 | 端点 |
| --- | --- |
| 登录/注册 | `/user/register`、`/user/login`、`/user/logout`、`/user/get/login` |
| 小程序登录与绑定 | `/wx/mini/login`、`/wx/mini/session`、`/wx/mini/bind`、`/wx/mini/phone`（待补测 + 隐私协议）、`/wx/mini/logout` |
| 活动列表/详情 | `/activity/list/page/vo`、`/activity/get/vo`、`/activityCategory/list` |
| 我的活动（发起人） | `/activity/my/list/page/vo`、`/activity/add`、`/activity/edit`、`/activity/delete`、`/activity/cancel`、`/activity/statistics` |
| 报名 | `/activitySignUp/add`、`/activitySignUp/cancel`、`/activitySignUp/my/list/page/vo` |
| 签到 | `/activityCheckIn/code`、`/activityCheckIn/do`、`/activityCheckIn/list/page/vo` |
| 评价 | `/activityFeedback/add`、`/activityFeedback/my/list/page/vo`、`/activityFeedback/list/page/vo`、`/activityFeedback/delete` |
| 学分 | `/studentCredit/my/list/page/vo`、`/studentCredit/my/summary` |
| 通知 | `/notification/list/page/vo`、`/notification/unread/count`、`/notification/read`、`/notification/read/all`、`/notification/delete` |
| 个人中心 | `/user/get/vo`、`/user/update/my`、`/file/upload`（头像） |
| 管理端-活动 | `/activity/admin/list/page`、`/activity/audit`、`/activity/recount`、`/activityCategory/list/page`、`/activityCategory/add|update|delete` |
| 管理端-报名 | `/activitySignUp/audit`、`/activitySignUp/list/page/vo`、`/activitySignUp/export`（分端落盘） |
| 管理端-签到 | `/activityCheckIn/manual`、`/activityCheckIn/invalid` |
| 管理端-学分 | `/studentCredit/grant`、`/studentCredit/list/page/vo`、`/studentCredit/export`（分端落盘） |
| 管理端-通知 | `/notification/send` |
| 管理端-看板/审计/用户 | `/dashboard/overview`、`/dashboard/activity/trend`、`/operationLog/list/page`、`/user/add|delete|update|get|list/page|list/page/vo|reset/password|ban` |

---

## 12. 变更记录

| 版本 | 变更 |
| --- | --- |
| v3.9.7 | **SEC-03 平台残余处置 / P0 级全部收口（2026-12-23）**：① 用户通过 AskUserQuestion 选择“删除并重建公开仓库”；`DELETE /repos/Joel-jiao/campus-activity-service-platform` 因本机凭据 OAuth scopes（`read:user, repo, user:email, workflow`，无 `delete_repo`）返回 **403**；② 等价重建：`PATCH private=true` → `PATCH name=campus-activity-service-platform-archive-sec03`（旧仓私有归档，匿名不可访问）；`POST /user/repos` 新建公开仓库（**id 1507958842**，private=false，description「校园活动服务平台」，0 fork）；`git push -u origin feature/p0-baseline`（HEAD `940332c`）并 `PATCH default_branch=feature/p0-baseline`；③ 验证：新仓 meta id/private/forks/default_branch 正确、`ls-remote` 同步；旧 commit API `/98bf277…` → **422**；旧 raw `dump.rdb?cb=…` → **404**（不带防缓存参数短时命中 Fastly 缓存）；归档私有仓 raw → **404**；新头 raw `dump.rdb` → **404**；④ 本地备份 `target/sec3-recreate-backup.bundle`（2.3M，无 dump.rdb 历史）；⑤ 残余：归档私有仓库 `campus-activity-service-platform-archive-sec03` 待账号方在 GitHub 网页 Settings→Danger Zone 手动删除（凭据无 `delete_repo`）；旧 dump token 当前 Redis DB1/DB2=0 已失效；⑥ **回写**：漏洞清单 v1.6（SEC-03 移入 §1 已修复、§2 删除、统计 **28→27**〔高 0/中 3/低 14/发布前置 10〕、P0 全部收口、§6 P1 下一代码项 SEC-05、§7 附录）；根 plan 表头 v3.9.6→**v3.9.7**、当前阶段、§2.2-13、§2.4、§7、§8.1、§10、§11-15、§12 及 SEC-03 build §12/§11 证据索引；收口文档提交推送新公开仓库（默认分支 feature/p0-baseline）；未改代码/DB/Redis；三件套与证据索引见 [SEC-03 build](doc/2026-12-23/SEC-03-git-history-08-59-36-build.md) §12 |
| v3.9.6 | **P0 级安全修复交付（2026-12-23）**：① 后端修复提交 `c13588c`（`fix(backend): 修复 SEC-01/SEC-02/SEC-04（用户资料脱敏、Knife4j 生产守卫、分页排序白名单）`，10 文件 694+/9-：SEC-01 `UserController`/`UserService`/`UserServiceImpl`/`UserVO`+`UserControllerSecurityTest`；SEC-02 `Knife4jProdGuardConfig`+`Knife4jProdGuardConfigTest`；SEC-04 `SqlUtils`/`UserServiceImpl`+`SqlUtilsTest`/`UserQuerySortTest`）；② 交付文档提交（SEC-01/02/03/04 三件套、根 plan v3.9.6、漏洞清单 v1.5、前端开发文档 v1.3、README、`当前项目漏洞或缺陷.md`）；两提交推送 `origin/feature/p0-baseline` 并同步（远端 HEAD 为交付文档提交）；③ 验证基线：全量测试 **115=114+1 skip** 0 Fail/0 Err、jar 134,061,729 B / SHA256 `c8020061…8c03`、HTTP `sec1 8/8`/`sec2 6/6`/`sec4 7/7`；DB 基线不变（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、Redis DB1/DB2=0、8101 空闲、MySQL/Redis 存活；④ 漏洞清单统计保持 28（高 0/中 4/低 14/发布前置 10）：SEC-03 **仍计未关闭**（本地历史重写/force push/根 dump.rdb 删除/Redis `save ""` 已完成，GitHub 平台 API/raw 旧 SHA 仍 200，需账号方 Support 清缓存或临时私有/删除重建）；⑤ 未改前端业务代码/yml/pom/sql；零 DDL、零物理删除；三件套与证据索引见对应 build；旧→新 SHA 映射见 SEC-03 build §2 |
| v3.9.5 | **SEC-04 用户分页排序白名单与 SQL 排序校验加固（2026-12-23）**：① **`SqlUtils`（D-1）**：`validSortField` 改为 `Pattern ^[a-zA-Z0-9_]+$` 整串匹配（null/blank false；拒绝空白/制表符/换行/`#`/`,`/`=`/括号/引号/分号/注释/点号等）；全部调用方白名单字段均符合字符集；② **用户分页（D-2）**：`UserServiceImpl` 新增 `SORT_FIELD_WHITELIST = {id,userName,studentNo,userRole,createTime,updateTime}`，`getQueryWrapper` 排序段改为 `if (SqlUtils.validSortField(sortField) && SORT_FIELD_WHITELIST.contains(sortField)) orderBy(true, isAscOrder(sortOrder), sortField); else orderByAsc("id");`，新增 `isAscOrder`（`ascend`/`asc` 升序，其余降序）；③ **单测（D-3）**：新增 `SqlUtilsTest`（4 方法：合法/空白/空格控制字符/特殊字符）与 `UserQuerySortTest`（9 方法：白名单升降序、`userName\t#`/`id desc`/`id,userName` 回落 `id ASC` 且不含输入片段、`userPassword/deleteTime/miniOpenId/userAccount/unionId/mpOpenId` 回落、空值回落、`sortOrder=null` 降序口径）；定向 **13/13**、全量 **115=114+1 skip** 0 Fail/0 Err、package 成功（jar 134,061,729 B / SHA256 `c8020061…8c03`）；④ **HTTP（`target/sec4-http/` 8 文件）**：dev jar 8101（Started 6.317s、ERROR 0），临时夹具 `sec4adm988428`（id 3410，SQL 设 admin）/`sec4stu988428`（id 3411），7/7 PASS（默认 `[1,2,4,5,3410,3411]` 升序；`userName\t#`、`id desc`、`userPassword` 均回落同序列且无 `userPassword` 字段；`id+descend` `[3411,3410,5,4,2,1]`；匿名 40100；学生 40101）；⑤ **清理**：临时用户 2 行逻辑删除（`sec4%` 残留 0）、全量通知 id 2774–2919 未删除 120 行逻辑删除（区间残留 0）、Redis DB2 4→0/DB1=0、8101 释放、MySQL/Redis 存活、SQL 基线不变（`operation_log` 983→996 只增）；⑥ **DV-SEC4-01**（首跑测试断言大小写写法错误 → 修正断言，实现无问题）；⑦ **回写**：表头 v3.9.4→**v3.9.5**、当前阶段、关联文档、§2.2-12、§2.3、§2.4、§7、§10、§11、§12 及漏洞清单 v1.4（SEC-04 移入已修复、统计 29→28〔低 15→14〕、下一代码项 SEC-05）、前端开发文档 v1.3（§3.3 分页排序口径、§13-15）；三件套：[plan](doc/2026-12-23/SEC-04-user-sort-09-07-55-plan.md) · [task](doc/2026-12-23/SEC-04-user-sort-09-07-55-task.md) · [build](doc/2026-12-23/SEC-04-user-sort-09-07-55-build.md)；零 DDL、零物理删除、未 commit |
| v3.9.4 | **SEC-03 git 历史 `dump.rdb` 会话令牌处置（2026-12-23）**：① **历史重写（D-1）**：`git filter-branch --index-filter 'git rm --cached --ignore-unmatch dump.rdb' --prune-empty -- --branches` 重写本地 `feature/p0-baseline`，移除初始提交及后续树中的 `dump.rdb`（旧 blob `08fd9161…`），8 个提交 SHA 变更：`98bf277→3c6272a`、`4e9985c→de4d697`、`3f99d43→1f3d22c`、`4f17920→cf608d5`、`129728a→b17e054`、`59c5b33→9b97f7e`、`c97ada8→f67b6d2`、`d438dde→42a7d54`；`3173ee8`/`main=24a758b` 不变；删除 `refs/original`/旧远端跟踪引用/`refs/stash`、`reflog expire --expire=now --all`、`gc --prune=now --aggressive`，旧 blob/旧提交 `cat-file -e` 全部失败、`rev-list --all --objects` 无 dump.rdb；② **远端同步（D-2）**：`git push --force origin feature/p0-baseline` 成功（`+ 98bf277...42a7d54 forced update`），`ls-remote` HEAD/分支均为 `42a7d54`，新 SHA raw `dump.rdb` 为 404；**残余**：GitHub 平台仍按旧 SHA 返回 commit API/blob API/raw `dump.rdb`（均 200，仓库 public、0 fork），需账号方联系 GitHub Support 清缓存或临时私有/删除重建（DV-SEC3-02）；旧 token 当前 Redis DB1/DB2=0 不可重放（D-4 未改 TTL）；③ **防复发（D-3）**：仓库根 `dump.rdb` 删除（find 0 命中）、Redis `CONFIG SET save ""` + `redis.windows.conf` 持久化 `save ""`、`PING` PONG、DB1/DB2=0、`dir=C:\Users\joel\redis\bin`、`.gitignore` 保留、README 补本地 Redis 说明；④ **工作区保护（D-0）**：`git stash push --include-untracked` → filter-branch → 先 `stash pop` 再清旧对象（DV-SEC3-01），SEC-01/SEC-02 未提交改动与关键文件完整、stash 空；⑤ **只读对账**：DB `user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426` 不变，8101 空闲，MySQL/Redis 存活；⑥ **DV-SEC3-01～03**（stash 顺序调整、GitHub 平台缓存残余、TTL 未改）；⑦ 回写：表头/当前阶段/关联文档/§2.2-11/§2.3/§2.4/§7/§8.1/§10/§11/§12 与漏洞清单 v1.3、README；未 commit 工作区改动，未改代码/yml/pom/DB。三件套：[plan](doc/2026-12-23/SEC-03-git-history-08-59-36-plan.md) · [task](doc/2026-12-23/SEC-03-git-history-08-59-36-task.md) · [build](doc/2026-12-23/SEC-03-git-history-08-59-36-build.md)；旧 SHA 为 SEC-03 重写前标识，映射见 build §2 |
| v3.9.3 | **SEC-02 生产 Knife4j 启动期 fail-fast 修复（TD-F6-01 关闭，2026-12-23）**：① **修复（D-1～D-2）**：新增 `config/Knife4jProdGuardConfig.java`（`@Configuration` 构造器注入 `Environment`，仅 active profiles 含 `prod` 生效）：要求 `knife4j.basic.enable=true`，且解析后的 `knife4j.basic.username`/`password` 非空、trim 后不含 `${`（`getPropertySafely` 对严格占位符解析异常按缺失处理），否则抛中文 `IllegalStateException`（「生产环境必须配置 Knife4j 文档认证环境变量 CASP_KNIFE4J_USERNAME/CASP_KNIFE4J_PASSWORD」/「生产环境必须开启 Knife4j 文档认证（knife4j.basic.enable=true）」），不打印凭据值；dev/test 不变；`application*.yml`/pom/前端零改动；② **验证（G-SEC2-1～7）**：新增 `Knife4jProdGuardConfigTest` 7 用例（缺属性/空用户名/占位符/部分占位符/basic 关闭/有效凭据/dev+test 放行），定向 7/7、全量 **102=101+1 skip** 0 Fail/0 Err、`package -DskipTests`（jar 134,061,305 B / SHA256 `3df005c1…6509`）；进程级 prod `/api/v2/api-docs`+`/api/doc.html` 实测缺两变量/占位符字面量/缺 password/`--knife4j.basic.enable=false` 四组 rc=1 无 Started 8101 空闲，随机有效凭据启动成功 401/401/200、doc.html 401/200，dev 冒烟 `category/list code=0`（`target/sec2-http/` 7 文件 + `target/sec2-*.log`）；③ **清理**：本机 Redis 跨日未运行已按既有配置重启（PONG，DB1/DB2=0，cwd 在 bin 避免 dump.rdb 入仓）；首次失败测试泄漏 `r8*` 夹具 5 行（id 2862–2866）逻辑删除残留 0；三次全量通知新增 id 2336–2773（未删除 360）逻辑删除残留 0；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426，`operation_log` 957→983 只增）、8101 无 LISTENING、MySQL/Redis 存活、凭据/token 复扫 0、临时脚本删除；④ **DV-SEC2-01～05**（MockEnvironment 严格占位符 → `getPropertySafely`；Redis 跨日未运行；失败运行泄漏夹具与三次通知清理；占位符 env 在 Knife4j 绑定期 `Circular placeholder` 即 fail-fast，守卫 `${` 检测由单测覆盖）；⑤ 回写：表头 v3.9.2→**v3.9.3**、§2.2-2/-10、§2.3、§2.4、§7、§8.1 TD-F6-01 关闭、§10、§11、§12 及《前端开发文档》v1.2（§4.9/§13-2/§13-14）、`当前项目漏洞或缺陷.md` v1.2（SEC-02 移入已修复、统计 30→29〔中 5→4〕、FUNC-07 仍发布前置、SEC-03 升为 P0 首项）。三件套：[plan](doc/2026-12-23/SEC-02-knife4j-guard-08-38-57-plan.md) · [task](doc/2026-12-23/SEC-02-knife4j-guard-08-38-57-task.md) · [build](doc/2026-12-23/SEC-02-knife4j-guard-08-38-57-build.md)；零 DDL、零物理删除、未 commit |
| v3.9.2 | **SEC-01 用户资料越权与 PII 泄露修复（2026-12-22）**：① **修复（D-1～D-3）**：新增 `UserService.getUserVO(User user, User viewer)`——本人或管理员返回完整脱敏 `UserVO`，其他登录用户仅 `id/userName/userAvatar/userProfile/userRole`（`studentNo/userCollege/userClass/userPhone/createTime` 置 `null`）；`UserController.getUserVOById` 改为显式校验 `id<=0` `40000`、`getLoginUser(request)` 取调用者、`getById` 不存在 `40400`，移除对带 admin 注解 `getUserById` 的内部调用；`/user/list/page/vo`（admin-only）与 `getUserVO(User/List)` 语义不变；`UserVO` 仅补注释；② **验证（G-SEC1-1～6）**：新增 `UserControllerSecurityTest` 6 用例（学生查他人最小字段/查本人完整/管理员完整+列表语义/40400/40000/40100），定向 6/6、全量 **95=94+1 skip** 0 Fail/0 Err、`package -DskipTests`（jar 134,059,488 B / SHA256 `62ce1dd2…b99d`）、dev jar 冷启动 + `target/sec1-http/` 8/8 PASS（`sec1target/sec1view/sec1adm` 夹具，学生查他人敏感字段全 `null`、本人/管理员完整、列表 admin `code=0`/学生 `40101`、匿名 `40100`、40400/40000）；③ **清理**：临时用户 id 2711/2712/2713 逻辑删除、全量测试副作用通知 120 行（id 2190–2335）逻辑删除，DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426，`operation_log` 942→957 只增）、Redis DB2 6→0/DB1=0、8101 释放、凭据/token 复扫 0、前端零改动、未 commit；④ **遗留**：手机号落库明文与接口频控登记 **SEC-09**（D-4/D-5）；**DV-SEC1-01**（测试数口径 89+6=95）；⑤ 回写：表头 v3.9.1→**v3.9.2**、§2.2-9、§2.3、§2.4、§7、§8.1、§10、§11、§12 及《前端开发文档》§5.1/§4.9/§13、`当前项目漏洞或缺陷.md` v1.1（SEC-01 移入已修复、SEC-09 新增）。三件套：[plan](doc/2026-12-22/SEC-01-user-pii-22-33-12-plan.md) · [task](doc/2026-12-22/SEC-01-user-pii-22-33-12-task.md) · [build](doc/2026-12-22/SEC-01-user-pii-22-33-12-build.md)；零 DDL、零物理删除、未执行 `sql/create_table.sql` |
| v3.9.1 | **P0 缺陷修复补票（2026-12-22）**：① **上传校验（D-1）**：`FileController` 三类 biz 均校验（头像 ≤1MB、封面/评价 ≤5MB；后缀 `jpeg/jpg/png/webp` 小写比较，移除 `svg`；空文件/非法后缀 40000；校验在登录前）；落盘名改 `8位随机.小写后缀`、临时文件固定前缀 `casp-upload-`；新增纯单测 `FileControllerValidationTest` 11 方法；前端 mine 头像白名单去 `svg`；② **WxMp 移除（D-2）**：删除 `WxMpController`、`WxOpenConfig`、`wxmp/` 5 文件，`pom.xml` 删 `wx-java-mp-spring-boot-starter`，`application.yml` 删 `wx.mp`/`wx.open`，metadata 删 `wx.open.*`；api-docs **67→65 键**，`/api/setMenu` 与 `/api/` 404；③ **CORS 白名单（D-3）**：`CorsConfig` 读 `casp.cors.allowed-origin-patterns`（默认 `http://localhost:*,http://127.0.0.1:*`；env `CASP_CORS_ALLOWED_ORIGIN_PATTERNS` 覆盖），非白名单来源 403 无 ACAO，暴露头仅 `Content-Disposition`；新增 **TD-P0-01**；④ **排序常量（D-4）**：`SORT_ORDER_DESC="descend"`；⑤ **探针页清理（D-5）**：删除 `pages/index/index` 与引用，登录成功跳 `pages/activity/index`，`manifest.json`/`pages.json`/`index.html` 标题“校园活动”，主包 11→**10 页**（总 23→22 页）；⑥ **提交整理（D-6）**：`.gitignore` + `git rm --cached` 清理 `dump.rdb`/3×`.DS_Store`/`project.private.config.json`，README 重写；基线 4 commit（`4e9985c`/`3f99d43`/`4f17920`/`129728a`）+ 修复 3 commit（`fix(backend)`/`fix(frontend)`/`docs`），未 push；⑦ **验证（G-P0-1～7）**：后端全量 **89=88+1 skip** 0 Fail/0 Err、package（jar 134,059,286 B / SHA256 `4cae5867…7e77`）、dev jar 冷启动 + `target/p0-http/` 10 文件（上传矩阵/65 键/404/CORS 允许与拒绝/env 覆盖/冒烟）；前端 type-check/双端 build EXIT=0（主包 10 + 分包 12，产物无探针页）；DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426，`operation_log` 931→942 只增；测试通知 120 行 + 临时用户 1 行逻辑删除）、Redis DB2 2→0/DB1=0、8101 释放、凭据复扫 0；⑧ **DV-P0-01～05**（详见 P0 build §9）；⑨ 回写：表头 v3.9→**v3.9.1**、§2.2-8、§2.3、§2.4、§7、§8.1、§10、§11、§12 及《前端开发文档》§1/§3.3/§4.5/§4.6/§8/§12/§13。三件套：[plan](doc/2026-12-22/P0-defects-22-15-22-plan.md) · [task](doc/2026-12-22/P0-defects-22-15-22-task.md) · [build](doc/2026-12-22/P0-defects-22-15-22-build.md)；本轮零 DDL、未执行 create_table.sql、零物理 DELETE/TRUNCATE；用户明确要求提交，已分组 commit 未 push |
| v3.9 | **F6 上线准备完成（2026-12-22）**：① **G-F6 门禁**：G-F6-2（H5 hash 直达/刷新、localStorage 仅 token 主链 0 Cookie、CORS 任意 Origin 回显、根路径 `/` 生产构建部署态 CDP 42 API 全 200、导出 Blob→xlsx PK/unzip/10 列表头解析）、G-F6-3（knife4j 401/401/200、prod 守卫矩阵 DB/checkin/stub/wx/COS fail-fast 实测、`CASP_COS_HOST` 可配、OBS-F5-02→40334 与 OBS-F5-01→登录/admin 鉴权修复回归）、G-F6-5（接口级 9.98s <60s、应用级 9.07s ≤300s、备份 1,677,632 B/SHA256/CREATE TABLE=9/Dump completed=1）、G-F6-6（后端定向 14/14、全量 78=77+1 既有 skip、package 成功、新 jar `2131f156…45cdc`；前端 type-check/双端 build EXIT=0、静态扫描 0、generated 差异 0、受保护零改动、api-docs 65/67）、G-F6-7（fx6 逻辑删除 4 行残留 0 + 测试副作用通知 120 行逻辑清理、DB 回基线、operation_log 913→931 只增、Redis DB2 13→0、凭据复扫 0、端口/进程清零、MySQL/Redis 存活、未 commit）**达成**；**G-F6-1 条件达成**（appid 三处一致 `wxb777aa786d0e9363`、生产模板 https、手机号入口隐藏、守卫/stub 契约 14 步；EXT-F6-01～06 外部前置）；**G-F6-4 外部阻塞**（无真实 COS 凭据，上传边界 40100/50000/40000 复核，正向未执行→EXT-F6-08）；② **后端最小改动（D-5/D-6，yml/pom 零 diff）**：`CosClientConfig` prod COS fail-fast（关闭 DV-R9-07）、`FileController` `@Value("${casp.cos.host:https://yupi.icu}")`、`WxMiniAuthServiceImpl.bind` 已绑定再 bind 拒 40334（首次绑定/wx_ 占位合并保留）、`UserController` 补 `@AuthCheck`、`WxMiniAuthServiceTest.wt13`；③ 交付 `target/fx-http/F6-*` 35 文件（含 `F6-release-checklist.md`、`F6-release-rollback-record.md`）；④ **TD-F6-01**（缺 knife4j env 仍启动且占位符字面值可登录，按 D-5 不加守卫、列发布硬前置）、**BD-F6-01**（本轮未重跑 MP 模拟器自动化，以 F4/F5 全量证据+本轮构建静态+stub 契约覆盖）、**DV-F6-01～09**；⑤ 外部前置 EXT-F6-01～08 未解除前对应端不得发布；⑥ 表头/§2.2/§2.3/§2.4/§4（F6 执行注记）/§5.1-5.2/§6.2-6.4/§7/§8.1/§10/§11/《前端开发文档》§4.9/§13/§14 同步。 |
| v3.8 | **F5 联调与回归完成（2026-12-22）**：① **G-F5-1～6 全部达成**：65 端点矩阵 65 行 = PASS 59 / BOUNDARY 6 / FAIL 0（wx 5 端点默认 `40330` + stub 契约 12 步；`/file/upload` `50000`/`40100`/`40000`）；H5 35/35 PASS、MP 31 项渲染/交互 PASS + S02/S03 对账（30 张 `F5-mp-*.png`）；H5 状态 6/6 PASS + MP 空态/守卫/上下文空态；并发幂等①-⑥ PASS（报名并发成功=2/`40313`=4/`currentParticipants=2`；取消重报复用同 id；签到并发恰 1 成功其余 CAS `40315`；补签重复 `40316`；学分重复发放 `success=0/skip=2`；通知去重写入 1 条）；边界复核（H5 两导出 Blob 字节 PK+xlsx 解析、MP 导出 `USER_DATA_PATH` 落盘、评价 `images` 空串/URL/数组/逗号串、上传 `50000`）；② 构建/静态：type-check EXIT=0、build:h5 EXIT=0（66 文件/433,742 B）、build:mp-weixin EXIT=0（125 文件/225,175 B，分包 12 页）、process.env/cookie/越界 0、generated 差异 0、受保护文件零改动；③ **F5 零源码改动**（仅新增三件套与 `target/fx-http/F5-*` 61 文件），前端 P0/P1 阻塞缺陷 0；④ 后端观察 OBS-F5-01～05（`/user/get/vo`、`/user/list/page/vo` 缺 `@AuthCheck` 匿名可读；`/wx/mini/bind` 已绑定会话改绑并软删原账号〔高〕；并发签到 CAS `40315`；images 数组 `50000`；通知空内容/非法分类既有）按 D-8 只记录不复改；⑤ 边界 BD-F5-01～06（MP 真机、H5 部署态、MP 真实弱网、MP 失效 token 注入、H5 Chrome 157 下载落盘 canceled、导出 10000 上限不造数）与偏差 DV-F5-01～10（SQL 夹具退化、bind 探针致夹具 stu1 软删后恢复、并发 CAS 码、images 数组、H5 落盘捕获替代、MP storage 注入限制、证据脱敏手机号/签到码、矩阵行 6/8/43 口径补验、构建产物回收站事件、Redis CRLF 修正）；⑥ 数据/环境：DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、operation_log 692→913 只增、fx5 逻辑删除 96 行残留 0、Redis 显式 DEL 36→0、凭据复扫 0、端口/进程清零、MySQL/Redis 存活、未 commit；⑦ 表头/§2.2/§2.3/§2.4/§4（F5 执行注记）/§6.2/§7/§10/§11/《前端开发文档》§4.8/§13/§14 同步。 |
| v3.7 | **F4 发起人/管理端完成（2026-12-22）**：① 新增分包 `src/pages-admin/` 12 页（index/dashboard/activity-manage/activity-form/activity-audit/signup-manage/checkin-manage/credit-manage/notification-send/operation-log/user-manage/category-manage）+ `components/DateTimePicker.vue` + `utils/export.ts`（H5 Blob+a / MP `getFileSystemManager`+`openDocument`）+ `pages.json` subPackages + mine 管理台入口 + `format.ts` 管理端映射与 `showTip`；② **G-F4 条件通过**：G-F4-1/2/4/5/6 达成，**G-F4-3 条件达成**（H5 导出下载 `activity-sign-up-804.xlsx`/`student-credit-*.xlsx` 并校验 PK+可解析；MP 模拟器 `USER_DATA_PATH` 落盘 + `openDocument` 调用链/回调与 toast 达标；真机 `openDocument` 打开按 D-2 顺延 F6 §6.3）；③ 权限分层：admin 8 菜单 vs user 1 菜单、学生直入 admin 页 toast 40101 返回、HTTP admin 专属 16 项 40101 / 匿名 40100 / 属主 40310；④ 构建/回归：type-check 0 error、build:h5 EXIT=0（66 文件/433,742 B）、build:mp-weixin EXIT=0（125 文件/225,175 B，分包 12 页）、process.env/cookie/越界请求 0、generated 差异 0、受保护文件零改动、F0–F3 双端回归 PASS；⑤ 偏差 DV-F4-01～10（SQL 夹具退化、`showTip`+导出延迟 revoke、`/user/list/page/vo` 与 `/user/get/vo` 缺 `@AuthCheck` 后端观察、通知空内容后端观察、MP 同文件名 EBUSY/真机 openDocument 边界、H5 30 天 picker 自动化边界、`wx` 类型声明、非法分类 40400 期望差异、运行日志删除、回归路由记录修正）；⑥ 后端零改动、jar 未重打包、DB 回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）、operation_log 527→692 只增、fx4 逻辑删除残留 0、Redis 显式 DEL 26→0、凭据复扫 0、未 commit；证据 `target/fx-http/F4-*`；⑦ 表头/§2.3/§4（F4 执行注记）/§10/§11/《前端开发文档》§1.3/§4.7/§9/§13 同步。 |
| v3.6 | **F3 学生端核心业务完成（2026-12-22）**：① 新增 `src/hooks/usePagedList.ts` + `src/utils/format.ts` + 7 业务页（`activity`/`activity-detail`/`my-signups`/`checkin`/`feedback`/`credit`/`notification`）+ 原生 tabBar 4 项 + `pages.json`（首项改活动列表，共 11 页）+ mine 页追加（学分/评价/探针入口/头像上传）；② G-F3-1～5 **全部达成**：双端正向（活动列表/详情+registered、报名/取消/我的报名、签到、评价+聚合、学分+汇总、通知分页/已读/删除/未读数、分类）+ 关键负向（40313/40314/40316/40317/40312）+ 上传 COS 未配置 `50000` + 头像上传链路 + type-check 0 error/双端 build EXIT=0/generated 差异 0/F0+F2 回归 PASS；③ 证据双轨：HTTP 契约摘要 + H5 浏览器页面快照 + MP automator 快照/截图（`target/fx-http/F3-*` 61 文件）；④ 偏差 DV-F3-01～08（Redis MISCONF、fx3a MD5 前缀夹具、SQL 夹具退化、MP 原生交互自动化受限、H5 登录临时密文、token/日志脱敏、generated SHA 证据脚本修正、HEAD 用户上传提交 98bf277）；⑤ 后端零改动、DB 活跃计数回基线、operation_log 452→527 只增、fx 逻辑删除 + Redis 显式 DEL 至 0、凭据复扫 0、未 commit；⑥ 表头/§2.3/§4（F3 执行注记）/§10 看板/§11/《前端开发文档》§1.3/§4.6/§5/§13 同步。 |
| v3.5 | **F2 鉴权与登录完成（2026-12-21）**：① `src/stores/user.ts`（Vue reactive 轻量单例，不引入 Pinia）+ `src/utils/auth.ts`（`requireLogin`/`requireRole`/`handleAuthError`，40100/40101/40330/40331/40337 分码）+ `App.vue onLaunch` 登录态恢复 + 3 页（login/wx-login/mine）+ `pages.json` 注册 + 探针页入口；② 双端统一 `X-Login-Token`，零 cookie/session 读写；手机号入口 `v-if=false` 隐藏（待 F6）；③ 门禁：G-F2-1（账号登录正/负向）、G-F2-3（无 cookie）、G-F2-4（守卫/恢复）、G-F2-5（type-check 0 error + 双端 build EXIT=0 + process.env 0 + generated SHA 与 F1 全等）**达成**；**G-F2-2 条件达成**（stub 契约层 8 步全绿：login/replay 40331/session/bind 40337+成功/needBind=false/logout/40100；MP 模拟器仅页面渲染截图，端到端受 stub code 格式与 `<script setup>` 读数限制未走通；真实 code 前端补测顺延 F6，继承 R9 T-DL16）；④ 偏差 DV-F2-01（Redis 后台进程不持久→重启并记基线修正注记）、DV-F2-02（needBind 依赖 studentNo 的夹具修正）、DV-F2-03（MP 模拟器端到端受限→条件达成）、DV-F2-04（app 日志 MD5/BCrypt 密文脱敏）；⑤ 表头/§2.3（鉴权行）/§4（F2 执行注记）/§10 看板/§11/《前端开发文档》§4.5 同步；⑥ 后端零改动、DB 基线一致（operation_log 449→452 只增）、4 个 fx/wx 夹具逻辑删除 + 19 个 Redis key 显式 DEL、凭据复扫 0、未 commit；证据 `target/fx-http/F2-*`（24 文件）。 |
| v3.4 | **F1 接口层生成完成（2026-12-21）**：① `openapi-typescript-codegen@0.32.0` 作 devDependency，`npm run gen:api` 直吃 Swagger 2.0（`/v2/api-docs`）+ `scripts/gen-api.mjs` 前置 int64→string 归一化（139 处，含 paths.parameters 全树），产物 `src/api/generated`（103 models-only，无 services/core）+ `index.ts`；② `src/api/modules/*`（12 模块 / 65 端点）+ `src/api/index.ts` 落地，`http.ts` 补 `requestBinary`（导出二进制，先判 Content-Type），`types.ts` 删除手写 `PageResult`；③ G-F1-1～5 全达成：65 端点覆盖、抽样 8 端点 OK=133/DIFF=0、`Page«FeedbackVO»` 10/10 + `FeedbackPageVO` 13/13 字段无丢失、两次生成 SHA256 一致（`67C72A13…E073`）、运行时关键字 0 命中、type-check 0 error + 双端 build 成功 + process.env 0 命中；④ 偏差 DV-F1-01（Redis MISCONF 沙箱写保护→运行时 `CONFIG SET stop-writes-on-bgsave-error no`）、DV-F1-02（注册/登录 API 被安全钩子拦截→经用户批准 SQL 夹具 + Redis 令牌抽样）、DV-F1-03（int64 改写计数口径差异）；⑤ 用户裁决放行 G-F0-4 真机部分并入 F6；⑥ 表头/§2.3/§4（F0+F1 执行注记）/§10 看板/§11/前端开发文档 §10 同步；⑦ 后端零改动、DB 基线复核一致、fx 逻辑删除 + Redis 显式 DEL、未 commit；证据 `target/fx-http/F1-*`。 |
| v3.3 | **F0 工程化与联调基线完成（2026-12-21）**：① `caspUniapp/` 手工重建为 Vite/CLI 工程（`@dcloudio/* 3.0.0-alpha-5020720260921001`、`vue 3.4.21`、`vite 5.2.8`、TS strict、`@dcloudio/types`），旧文件迁入 `src/`、删除 `uni.promisify.adaptor.js`、`unpackage/` 保持不动；② 请求层 `src/api/http.ts`/`token.ts`/`base-url.ts`/`types.ts` + `utils/notify.ts` + 探针页 `src/pages/index/index.vue`；③ `.env.development`/`.env.production` 二维 baseURL（`VITE_API_BASE_URL_H5`/`_MP`），条件编译静态引用，工程内 `process.env` 0 命中；④ G-F0-1/2/3/5/6 达成（`vue-tsc` 0 error、双端 build 成功、匿名端点 `code=0`、token 注入与 `40100`、DB/Redis 终态干净），G-F0-4 按 D-6「模拟器达成、真机待补」；⑤ 偏差 DV-F0-01～09（Redis 启动、Node 24 实测、`*.vue` 声明、条件编译写法、注释去字面量、模拟器自动化、凭据内存处理、H5 截图边界、`@dcloudio/types` 3.4.31）；⑥ 表头/§2.3/§4/§10/§11 同步；证据 `target/fx-http/`（31 文件）；未 commit、后端零改动。 |
| v3.2 | **接口类型生成器改为 openapi-typescript-codegen（2026-12-18）**：因后端 knife4j 为 Swagger 2.0，hey-api 主线只吃 OpenAPI 3.0 需先经 swagger2openapi 转换；改用 **openapi-typescript-codegen**（原生内置 Swagger v2/v3 双解析器，直接吃 `/v2/api-docs`），**去掉 swagger2openapi 转换环节**。落地修订：① §1.1/§1.2/§2.3/§3.1/§3.2/§4 F1/§5.3/§6.2/§7/§9/§10/§11 全链路同步；② 生成物纪律由「hey-api types-only（关闭 SDK）」改为「openapi-typescript-codegen 默认同时产出 models+services+core，只采用 models 类型、不调用内置 `ApiClient`/services，运行时统一走 `http.ts`」；③ F1 门禁与风险表相应更新（原「产物无 fetch/axios」改为「业务代码不引用生成物运行时」）；④ §12 保留 v3.1 历史记录不改写。 |
| v3.1 | **双端上线口径修订（2026-12-18）**：按《H5 + 微信小程序双端上线 · 兼容性修改建议书》，将「小程序为主、兼顾 H5」的模糊定位升级为「本期同时交付 H5 与微信小程序、App 暂不列入」的分端确定总纲。落地修订：① §1.1/§1.2/§1.3 目标与范围明确双端；② §3.1 构建方式提为主选 Vite/CLI（`@dcloudio/uni-preset-vite`），接口生成定为「Swagger 2.0 → swagger2openapi → hey-api types-only（关闭运行时 SDK）」（原「兼容未知/失败再转」P0 收敛）；③ §3.2 目录改为 Vite/CLI 工程、generated 明确 types-only；④ §3.3 新增导出分端伪代码（小程序 `getFileSystemManager`+`openDocument` / H5 Blob+a）、baseURL【端×环境】二维配置、`.env` 运行时坑（禁 process/禁动态键名/真机验）、鉴权通道分端（小程序仅 token）；⑤ 新增 §3.4 双端能力差异对照表；⑥ §4 F0–F6 门禁全部分端化（F1 校验 `$ref`/`allOf`/`Page«VO»`、F4/F6 导出分端达标）；⑦ 新增 §6.3 小程序端专属门禁、§6.4 H5 端专项；⑧ §7 风险表补 types-only、导出分端、process/env、cookie、CORS 仅 H5、SPA fallback、`Page«VO»` 泛型等；⑨ §8.1 新增技术债 DV-FE-01（导出改 GET），§8.2 构建方式与落盘方式「已决策」；⑩ 新增 §9 修订优先级对照表；⑪ §0 明确双端口径三原则。 |
| v3.0 | **根 plan 重写为「前端编写与前后端联调总体方案」**（2026-12-18）：原 R0–R9 根总纲 v2.9.2 完整备份至 `doc/2026-12-18/plan-root-v2.9.2-backup.md`（118,530 B / 457 行 / SHA256 `84C456BF…B18873`）；新增 §1 目标与范围、§2 现状基线、§3 技术方案、§4 阶段 F0–F6 与门禁、§5 联调方案、§6 DoD、§7 风险与缓解、§8 技术债与红线、§9 进度看板、§10 下一步、附录 A 页面↔端点矩阵；接口字段级事实统一引用 [前端开发文档](doc/2026-12-18/前端开发文档.md) |
| v2.9.2 及更早 | 见备份 `doc/2026-12-18/plan-root-v2.9.2-backup.md`（R0–R9 十阶段总纲、技术债 TD-01～TD-21、偏差 DV-R9-01～07、门禁 G10 条件通过、TD-21 真实微信联调关闭、T-DL17 COS 凭据环境变量化补丁） |