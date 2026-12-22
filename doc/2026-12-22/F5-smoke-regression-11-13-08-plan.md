# F5 联调与回归 · 门禁 G-F5 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F5**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.7 §4 F5、§5、§6.2；交付规程 `.trae/skills/casp-stage-workflow`；[agent.md](file:///d:/Code/campus-activity-service-platform/agent.md) 仅适用 §8 禁止事项与红线精神） |
| 主题前缀 | `F5-smoke-regression-11-13-08`（plan / task / build 共用，后续不换时间戳） |
| 落盘目录 | `doc/2026-12-22/` |
| 编写时间 | 2026-12-22 11-13-08（Git Bash `date "+%H-%M-%S"`） |
| 入口条件 | F3/F4 已完成（2026-12-22）：F3 G-F3-1～5 全部达成；F4 G-F4-1/2/4/5/6 达成、G-F4-3 条件达成（MP 真机 openDocument 顺延 F6）；实测：HEAD `98bf277`、status 89 行、8101 未监听、MySQL 3306（PID 9140）/ Redis 6379（PID 20964）存活、jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B（2026-12-18 14:04）、Node v24.23.0 / npm 11.21.3；DB 活跃基线 user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；operation_log=692；Redis DB2 DBSIZE=0；`target/fx-http/` 239 文件（F4 88 文件） |
| 出口门禁 | **G-F5-1～G-F5-6**（根 plan §4 F5 三条 + 边界/构建/清理，见 §1.2） |
| 本轮交付 | **仅本 plan 文档**；用户批准后才写同前缀 task 并进入 build；本轮不改代码、不装依赖、不启动服务、不回写根 plan（回写为 build 完成后强制动作，v3.7 → v3.8） |
| 上游交接 | [F4 build §10](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F4-admin-portal-10-24-05-build.md) · [F3 build §10](file:///d:/Code/campus-activity-service-platform/doc/2026-12-21/F3-student-core-11-12-55-build.md) · R9 65 端点矩阵 [T-DL11-endpoint-matrix.csv](file:///d:/Code/campus-activity-service-platform/target/r9-http/T-DL11-endpoint-matrix.csv) · [前端开发文档](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md) |

---

## 0. 提请评审的决策点（批准本 plan 视为对下列默认方案授权）

| 编号 | 决策点 | 事实/冲突（实测，带依据） | 本 plan 默认方案 |
| --- | --- | --- | --- |
| **D-0** | 写库安全与测试数据隔离 | F5 需覆盖全部 65 端点并造数（账号/活动/分类/报名/签到/学分/评价/通知/文件）；当前 DB 活跃基线 user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426，operation_log=692；保留账号 id=1/2/4/5 不得修改（根 plan §8.4） | 零 DDL、零物理 DELETE/TRUNCATE、不执行 `sql/create_table.sql`；夹具统一 `fx5`/`[FX5]` 前缀 + 时间戳；业务造数优先 API，时间窗/状态/账号密文等退化 SQL（先 SELECT 计数 → 带前缀/主键 INSERT/UPDATE → 阶段末逻辑删除，登记 DV-F5）；不触碰 id=1/2/4/5 与种子活动/分类；不停 MySQL/Redis；`operation_log` 只增；证据落 `target/fx-http/`（`F5-` 前缀）；凭据/口令/token/手机号/签到码明文不入证据；不 `git commit` |
| **D-1** | 证据目录、命名与端类型口径 | 根 plan §5.6 要求证据统一 `target/fx-http/`，文件名带阶段/端点/端类型；F4 已用 `F4-*` 88 文件 | F5 证据统一 `target/fx-http/F5-*`；核心交付 `F5-T02-http-matrix.csv`（65 行，列含 no/module/method/path/auth/role/result/code/evidence/end_type/time）+ `F5-T02-http-matrix.txt` 摘要；双端页面证据 `F5-T03-h5-*.txt`、`F5-T04-mp-*.txt`（含快照/截图/端类型）；原始响应只留脱敏摘要 |
| **D-2** | 全量 65 端点冒烟口径 | R9 矩阵 65 行：21 admin、19 登录、11 登录(发起人/admin)、2 登录(发起人)/admin、4 wx token、7 匿名、1 登录 BOUNDARY（上传 COS 未配置 50000）；F2 已验证 wx stub 契约；当前无 COS/无真实 wx 凭据 | **全量执行 65 行**：默认 jar（dev profile，`CASP_WX_ENABLED` 默认 false）覆盖 60 个非 wx 端点 + wx 5 端点 `40330` 负向 + `/file/upload` `50000` 边界；另以 stub 参数启动同一 jar（`CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=true`，复用 F2 `stub|openid||nonce` 格式）覆盖 `/wx/mini/{login,session,bind,phone,logout}` 契约（真实 code 顺延 F6）；矩阵结果仅允许 `PASS`/`BOUNDARY`/`FAIL`，无 P0/P1 阻塞缺陷；证据 `F5-T02-http-matrix.*`、`F5-T02-wx-stub.txt` |
| **D-3** | 双端全量页面冒烟与「真机/部署态」边界 | 前端 23 页（主包 11 + `pages-admin` 12）；当前无微信真机、无 H5 部署域名（`.env.production` 为占位 `https://<待定域名>/api`），F4 真机 openDocument 已顺延 F6 | H5：`dev:h5`（5173）+ headless Chrome CDP 自动化，全 23 页快照 + 关键交互（F0–F4）；MP：`dev:mp-weixin` + 微信开发者工具模拟器 automator，全 23 页快照/截图 + 关键交互；矩阵分端列 `h5`/`mp-weixin` 由「页面交互 + HTTP 契约层」共同证明；**H5 部署态联调（域名/SPA fallback/CORS）与 MP 真机联调按现状记为条件边界，顺延 F6 §6.3/§6.4**，不冒充通过 |
| **D-4** | 弱网/错误态/空态口径 | H5 可用 CDP 断网/拦截；MP 模拟器无法稳定注入弱网；F3/F4 已具备 40100/40101/40310/40000 等错误码页面处理 | H5：CDP 离线/请求失败验证关键列表与表单错误态、空筛选/无数据空态、40100 失效态；MP：失效 token 40100、空列表空态、权限 40101 页面态；MP 真实弱网不伪造，记录为模拟器边界（DV-F5）；证据 `F5-T05-state-*.txt` |
| **D-5** | 并发与幂等抽测 | 根 plan §4 F5 要求并发与幂等抽测（报名/签到）；R9 已有 M4 并发先例；TD-19/TD-20 仍 OPEN，后端不做改动 | 用 `fx5` 夹具账号+活动：① 报名并发：活动 `maxParticipants=2`，N（建议 6）个不同 `fx5` 学生并发 `POST /activitySignUp/add`，期望成功数=2、其余 `40313`，活动 `currentParticipants=2`；② 取消后重报复用原报名记录（同一 id，不新增行）；③ 签到并发：同一报名并发 `POST /activityCheckIn/do`，期望恰 1 次成功、其余 `40316`（动态码由 `/activityCheckIn/code` 获取，证据脱敏）；④ 补签重复 `40316`；⑤ 学分重复发放 `success=0/skip=N`；⑥ 通知 userIds 重复去重后条数正确；不修改后端，如出现并发缺陷按 D-8 记录；证据 `F5-T06-concurrency-*.txt` |
| **D-6** | 评价 `images` 格式确认（F4 遗留） | F3 实现中 `images` 提交空串且图片入口隐藏，格式待确认；F4 交接要求 F5 做契约确认 | 用 HTTP 契约探针 `POST /activityFeedback/add` 分别提交 `images` 为空串、URL 字符串、数组（按后端实际返回记录），并核对 `ActivityFeedback` 生成类型/数据库字段；**只确认契约，不新增图片上传 UI**（如确需图片展示归 F6/F5 后续缺陷）；结果写入 `F5-T08-feedback-images.txt`，异常/差异登记 DV-F5 |
| **D-7** | 导出/上传边界复核 | F4 已验 H5 导出下载+xlsx 解析、MP 模拟器落盘+openDocument 调用链；上传 COS 未配置返回 50000；导出上限 10000 条 | F5 回归复核 H5 两导出（报名/学分）与 MP 导出调用链；`/file/upload` 保持 `50000` 边界（不造 COS 凭据）；**不实际造 10001 条数据**验证导出上限（成本/污染），以接口参数校验/既有边界记录并在缺陷清单标注为边界项；证据 `F5-T08-boundary.txt` |
| **D-8** | 缺陷发现后的处理边界 | F5 目标是无 P0/P1 阻塞缺陷；后端代码/接口语义/DDL 不在前端阶段修改（根 plan §1.3、§8.3） | 发现前端 P0/P1：允许最小修复 + `type-check`/双端 build/定向回归，修复登记 DV-F5；后端缺陷（含已观察的 `/user/list/page/vo`、`/user/get/vo` 缺 `@AuthCheck`、`/notification/send` 空内容 `code=0`、非法分类 `40400`）：**只记录不复改**，写观察项/缺陷清单并标注顺延评审；P2 记录不阻塞；所有缺陷/观察汇总 `F5-T09-defects.md` |
| **D-9** | 构建与受保护文件 | F4 后 `src/api/**`、`generated`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、登录/探针页保持零改动；F5 可能仅修前端页面/工具 | 继续零改动受保护文件、不重跑 `gen:api`、不改 `generated`、不引入新依赖；`npm run type-check`/`build:h5`/`build:mp-weixin` 全 EXIT=0；`process.env`/cookie/越界请求 0；证据 `F5-T10-*` |
| **D-10** | 本轮不做范围（防蔓延） | 根 plan §1.3/§8.3、F4 D-10 | 不改后端源码/配置/jar、不重打包、不执行 mvn clean；不做真实 `getPhoneNumber`/appid/合法域名/隐私协议/COS 凭据注入；不做 H5 生产部署与 SPA fallback（F6）；不引入测试框架/Pinia/UI 库/图表库/eslint；不 `git commit`；Plan 阶段不写 task/build、不改代码 |

---

## 1. 目标、范围与门禁

### 1.1 阶段目标

1. 以 R9 `T-DL11-endpoint-matrix.csv` 的 65 个业务端点为基础，完成**全量 HTTP 冒烟**（含角色/匿名/权限负向与 wx 开关/ stub 边界），输出 PASS/BOUNDARY/FAIL 明确、无 P0/P1 阻塞的矩阵。
2. 完成 **H5 + 微信小程序模拟器双端全量页面冒烟/回归**：覆盖主包 11 页 + `pages-admin` 12 页（共 23 页）及 F0–F4 关键流程，双端分别留证。
3. 完成**弱网/错误态/空态**与**报名/签到并发、幂等**抽测；复核导出分端、上传 `50000`、评价 `images` 格式等边界。
4. 若发现前端 P0/P1 缺陷做最小修复并回归；后端缺陷只记录并登记观察项；无 P0/P1 遗留。
5. 以可复核证据通过 G-F5 门禁，build 后回写根 plan.md（v3.7→v3.8）与前端开发文档 F5 口径。

### 1.2 G-F5 出口判据

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| **G-F5-1** | **全量 65 端点冒烟清单明确**：65/65 端点均有执行结果（PASS 或经批准的 BOUNDARY），无 P0/P1 阻塞缺陷；wx 5 端点含默认 `40330` 负向与 stub 契约；`/file/upload` 记录 `50000` 边界 | `F5-T02-http-matrix.csv`、`F5-T02-http-matrix.txt`、`F5-T02-wx-stub.txt`、`F5-T09-defects.md` |
| **G-F5-2** | **双端回归全绿**：H5 与 MP 模拟器各覆盖 23 页（主包 11 + 管理端 12）与 F0–F4 关键流程，无白屏/阻断/回归；矩阵含 `h5`/`mp-weixin` 分端结果 | `F5-T03-h5-*.txt`、`F5-T04-mp-*.txt`、`F5-T07-regress.txt`、MP 截图 `F5-mp-*.png` |
| **G-F5-3** | **弱网/错误/空态 + 并发幂等**：H5 离线/错误/空态/40100、MP 错误/空态/权限态通过（MP 真弱网标注边界）；报名并发不超过名额、取消重报复用记录、签到并发/重复 `40316`、学分重复发放 skip、通知去重符合预期 | `F5-T05-state-h5.txt`、`F5-T05-state-mp.txt`、`F5-T06-concurrency.txt` |
| **G-F5-4** | **边界契约复核**：H5 导出下载+xlsx 解析、MP 模拟器落盘/openDocument 调用链回归；上传 `50000`；评价 `images` 格式确认（空串/字符串/数组实测）；wx `40330`/stub 契约记录 | `F5-T08-boundary.txt`、`F5-T08-feedback-images.txt`、导出校验文件 |
| **G-F5-5** | **构建与静态回归**：`type-check` 0 error；`build:h5`/`build:mp-weixin` EXIT=0；`process.env`/cookie/越界请求 0；generated SHA 与 F1 一致；受保护文件零改动；F0–F4 页面回归不回退 | `F5-T10-type-check.log`、`F5-T10-build-{h5,mp}.log`、`F5-T10-scan.txt`、`F5-T10-generated-sha.txt`、`F5-T10-protected-diff.txt` |
| **G-F5-6** | **数据与环境清理**：8101/5173/9420/9222 释放；MySQL 3306 / Redis 6379 存活；DB 活跃计数回基线（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426）；operation_log 只增；fx5 残留 0；Redis fx5 键显式 DEL；凭据复扫 0；未 commit | `F5-T11-cleanup.txt`、`F5-T11-reconcile.txt`、`F5-T11-redis.txt`、`F5-T11-cred-scan.txt`、`F5-T11-env-final.txt` |

> 任一判据未达成必须在 build §0 如实标注；MP 真机、H5 部署态按 D-3 记为条件边界，不冒充通过。

### 1.3 明确不在本阶段范围

- 后端任何改动/重打包/重跑 `gen:api`/修改 `src/api/generated/**`；新增后端接口或修复后端权限缺陷。
- COS 真实凭据注入与上传正向；真实微信 `getPhoneNumber`/真实 code/合法域名/隐私协议/appid（F6）。
- H5 生产部署、域名、SPA fallback、publicPath/CDN（F6）；MP 真机自动化（F6）。
- 新依赖（Pinia/UI 库/图表库/测试框架/eslint）；评价图片上传 UI 新功能。
- `git commit`；Plan 阶段写 task/build。

---

## 2. 现状核对结论（2026-12-22 11:13 实测）

| 项 | 实测事实 |
| --- | --- |
| Git | HEAD `98bf277`（项目初始上传）；`git status --short` 89 行；未 commit |
| 工具链 | Node v24.23.0 / npm 11.21.3；`@dcloudio/* 3.0.0-alpha-5020720260921001`、vue 3.4.21、vite 5.2.8、TS 5.4.5 strict、vue-tsc 2.0.29 |
| 进程/端口 | 8101 未监听；MySQL 3306/33060（PID 9140）存活；Redis 6379（PID 20964）存活；5173/9222/9420/12086 未监听 |
| jar | `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B，2026-12-18 14:04，未重打包 |
| 前端规模 | `pages/` 11 页（activity、activity-detail、checkin、credit、feedback、index、login、mine、my-signups、notification、wx-login）+ `pages-admin/` 12 页；`components/DateTimePicker.vue`；`utils/{auth,export,format,notify}.ts` |
| 环境配置 | `.env.development`：H5/MP 均 `http://localhost:8101/api`；`.env.production` 为占位 `https://<待定域名>/api`；`manifest.json` mp-weixin appid 为空；`application.yml` `wx.enabled` 默认 false、`stub-enabled: false` |
| 数据基线 | DB 活跃 user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；operation_log=692；Redis DB2 DBSIZE=0 |
| 证据目录 | `target/fx-http/` 239 文件（F4 88 文件）；`target/r9-http/` 82 文件（含 `T-DL11-endpoint-matrix.csv` 65 行） |
| 文档现状 | 根 plan.md v3.7（F4 完成、F5 待启动）；F4 三件套在 `doc/2026-12-22/`；前端开发文档含 §4.7 管理端口径 |

---

## 3. 技术方案

### 3.1 全量 HTTP 冒烟（D-2）

1. **启动默认 jar**：`JAVA_HOME=corretto-1.8.0_514`，`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（dev profile，8101），不重打包、不启 COS、不改配置；先记录 Redis DB2 DBSIZE。
2. **夹具准备（fx5）**：见 §4；用 API 优先造数（管理员/发起人/学生账号、分类、多状态活动、报名/签到/学分/通知/评价），SQL 仅用于时间窗/状态/初始密文等退化项并登记 DV。
3. **脚本化 HTTP 冒烟**：按 R9 65 行矩阵逐项执行；每项记录：编号/模块/方法/路径/期望权限/实际角色/HTTP 状态/业务 code/message 摘要/结果（PASS/BOUNDARY/FAIL）/证据文件/端类型/时间。覆盖：
   - 正向：admin/发起人/学生/匿名各自可达端点；写接口成功后用查询接口复核；导出验证二进制 PK 与 Content-Disposition；上传验证 `50000`。
   - 负向：匿名 `40100`、越权 admin `40101`、非属主 `40310`、重复报名 `40314`、已满 `40313`、签到错码 `40317`/重复 `40316`/无效 `40315`、评价状态 `40318`、通知越权、分类被引用 `40321`、参数 `40000`、分页上限等。
   - wx：默认 jar 下 5 端点 `40330`；再停默认 jar，以 `CASP_WX_ENABLED=true CASP_WX_STUB_ENABLED=true` 启动同一 jar，执行 `/wx/mini/login`（stub 成功/重放 40331）、`session`、`bind`（40337/成功）、`phone`、`logout` 契约；完成后停 stub jar，恢复默认 jar 如后续双端需要。
4. **矩阵汇总**：65 行全部有结果；`PASS` 需有请求+响应证据；`BOUNDARY` 仅限已批准边界（wx 真实 code、COS 上传、导出 10000 上限等），不得用 BOUNDARY 掩盖未执行。

### 3.2 双端全量页面冒烟（D-3）

- **H5**：`npm run dev:h5`（5173）+ headless Chrome CDP；用 fx5 管理员/发起人/学生/匿名四种身份遍历：
  - 主包 11 页：activity（首页列表/筛选）、activity-detail（报名/取消/评价聚合）、my-signups、checkin、feedback、credit、notification、mine、index（F0 探针）、login、wx-login（H5 提示/降级）；
  - 管理端 12 页：工作台/看板/活动管理/活动表单/活动审核/报名名单/签到管理/学分管理/通知群发/审计日志/用户管理/分类管理；
  - 每页记录：URL、角色、关键文案快照、loading/空态/错误态、关键按钮点击与 toast；导出下载落地校验（可复用 F4 下载方法）。
- **MP 模拟器**：`npm run dev:mp-weixin` + 微信开发者工具 CLI auto + `miniprogram-automator`；同样遍历 23 页，记录页面 path/快照/截图；管理端 12 页与主包关键页截图 `F5-mp-*.png`；导出走 `USER_DATA_PATH` 落盘 + `openDocument` 调用链验证（不宣称真机打开）。
- **分端矩阵**：`F5-T02-http-matrix.csv` 增加 `h5`/`mp-weixin` 两列（`PASS`/`BOUNDARY`/`N/A` + 证据文件）；页面直接触发或 HTTP 契约层共同证明；MP 端受限交互按 F2/F3/F4 口径以快照+HTTP 契约承担证明，登记 DV。

### 3.3 弱网/错误态/空态（D-4）

- H5：CDP `Network.emulateNetworkConditions offline=true` 后刷新关键列表页（活动列表/我的报名/通知/管理端活动/审计）验证错误提示与不白屏；恢复网络后重试；清 token/失效 token 验证 40100 跳登录；空关键字/无数据筛选验证空态。
- MP：清 token/失效 token 验证 40100；空数据/空筛选空态；学生进入 admin 页 40101 拦截；不伪造 MP 弱网。
- 证据：`F5-T05-state-h5.txt`、`F5-T05-state-mp.txt`。

### 3.4 并发与幂等（D-5）

1. 创建 fx5 活动（`maxParticipants=2`，报名窗口开放，needAudit=0），准备 6 个 fx5 学生账号（不足则 SQL 夹具补足，登记 DV）。
2. 并发报名：6 个线程同时 `POST /activitySignUp/add`（同一活动）；统计 code=0 数量与 40313 数量；查询活动 `currentParticipants` 与报名记录总数，期望成功=2、其余 40313、无超卖。
3. 取消后重报：取成功报名之一 `POST /activitySignUp/cancel`，再 `POST /activitySignUp/add`，验证报名记录 id 复用（行数不增加）。
4. 签到并发：对已签到候选（报名 status=1/3 的 fx5 学生）用同一动态码并发 `POST /activityCheckIn/do`，期望 1 次成功、其余 `40316`；重复补签 `40316`。
5. 学分幂等：`POST /studentCredit/grant` 两次，第二次 `success=0/skip=N`；通知去重：`userIds` 重复+无效 id，返回实际写入条数正确。
6. 证据：`F5-T06-concurrency.txt`（记录请求数/成功数/错误码分布/最终计数，不落 token/签到码明文）。

### 3.5 边界契约（D-6/D-7）

- 导出：H5 报名导出与学分导出各下载并校验 PK/xlsx 可解析；MP 模拟器落盘文件名与 openDocument 调用链；记录文件名/字节数/解析摘要。
- 上传：登录用户 multipart `biz=user_avatar` 仍返回 `50000`（COS 未配置）；匿名 `40100`、非法 biz `40000`。
- 评价 `images`：对 fx5 已结束活动提交评价，分别测试 `images=""`、`images="https://example.com/a.png"`、`images=["https://example.com/a.png"]`（数组 JSON 可能触发 40000/反序列化差异），记录实际 code/message/落库值（脱敏）；核对生成类型 `ActivityFeedback` 的 `images` 字段类型。只记录契约，不新增 UI。
- 导出 10000 上限：不造 10001 条；以代码/接口校验说明记录为边界，不阻塞。

### 3.6 缺陷闭环（D-8）

- 汇总缺陷清单 `F5-T09-defects.md`：编号/级别（P0/P1/P2）/现象/证据/根因/处理（前端最小修复或后端观察）/回归结果。
- 前端 P0/P1 修复后必须重跑 `type-check` + 双端 build + 相关页面回归；后端缺陷只记录（含 F4 已知的 `/user/list/page/vo`、`/user/get/vo`、`/notification/send` 空内容、非法分类 `40400`）。
- 无 P0/P1 遗留是 G-F5-1/G-F5-2 放行前提。

---

## 4. 数据、环境与清理方案

### 4.1 fx5 夹具（API 优先）

| 夹具 | 方式 | 用途 |
| --- | --- | --- |
| fx5 账号：admin、发起人、学生甲/乙 + 并发学生若干（fx5s1..fx5s6） | SQL INSERT（fx5 前缀，初始密文 `MD5(yupi+口令)`，口令仅内存/页面输入不入证据）；或 `/user/add` 补足 | 全端点角色矩阵、双端页面、并发/幂等、权限负向 |
| fx5 分类 `fx5_cat_*` | API `/activityCategory/add`（admin） | 分类 CRUD、40321、重复编码 |
| fx5 活动 `[FX5]` 前缀（待审核/已通过/进行中/已结束/已驳回/已取消） | API `/activity/add` + `audit`/`cancel` + SQL 状态/时间窗调整（先 SELECT 计数） | 列表/详情/审核/报名/签到/学分/评价/统计/导出 |
| fx5 报名（status 0/1/3/5、取消 2） | API `add`/`cancel`/`audit` + SQL 退化（登记 DV） | 报名列表/审核/导出/并发/幂等 |
| fx5 签到（正常/补签/作废） | API `code`/`do`/`manual`/`invalid` | 签到页、并发、作废、统计 |
| fx5 学分 | API `grant` | 学分页、重复发放、管理列表/导出 |
| fx5 评价 | API `feedback/add` | 评价页、公开聚合、images 契约 |
| fx5 通知 | API `notification/send` + 自动通知 | 通知页、未读、群发、去重 |
| fx5 文件/上传 | `/file/upload` 负向与 `50000` 边界 | 上传边界，不注入 COS |

- 所有登录取证只记账号 id/账号名/token 存在性与长度；口令/token/手机号/签到码不写入证据。
- SQL 退化项先 SELECT 计数，带 fx5 前缀/主键条件执行，记录影响行数并登记 DV-F5。

### 4.2 环境与启动

- 后端默认 jar：`JAVA_HOME=C:\Users\joel\.jdks\corretto-1.8.0_514`；`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（8101，dev profile）；wx stub 阶段用环境变量 `CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=true`，不改配置文件、不重打包。
- 前端：`caspUniapp/` 下 `npm run dev:h5`（5173）与 `npm run dev:mp-weixin`；H5 自动化 headless Chrome CDP（9222，临时 profile），MP 自动化 `cli.bat auto --project ...dist/dev/mp-weixin --auto-port 9420`（模拟器配置 appid 沿用 F4 方式，临时目录用完删除）。
- 导出下载：H5 用 `Page.setDownloadBehavior` 指定临时下载目录；MP 落盘在模拟器 `USER_DATA_PATH`，记录路径/字节数/回调。
- 构建：`npm run type-check`、`npm run build:h5`、`npm run build:mp-weixin`。

### 4.3 清理与对账

- 顺序：停自建 jar（8101 FREE）→ 停 H5 dev server / headless Chrome / MP automator 与开发工具 → fx5 业务数据逻辑删除（`activity`、`activity_sign_up`、`activity_check_in`、`student_credit_record`、`activity_feedback`、`notification`、`activity_category`、`user`，均带 fx5 前缀/主键条件，先 SELECT 计数 → `UPDATE ... SET deleteTime=NOW()` → 记录影响行数 → 残留扫描 0）→ Redis 显式 DEL fx5 token/签到码/wx 会话键（禁止 FLUSHDB，记录 DBSIZE 前后）→ 删除临时凭据/自动化脚本/浏览器配置 → 凭据复扫。
- 对账：DB 活跃计数回基线（user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426）；`operation_log` 只增（记录入口 692 与终态）；fx5 残留 0；8101/5173/9420/9222 FREE；3306/6379 存活；未 commit。
- 红线：零 DDL、零物理 DELETE/TRUNCATE、不执行 `sql/create_table.sql`、不停 MySQL/Redis、不修改保留账号 id=1/2/4/5 与种子数据、`operation_log` 只增。

---

## 5. 测试与取证计划（T-F5）

证据目录 `target/fx-http/`，文件名 `F5-` 前缀；不引入测试框架。

| 编号 | 场景 | 动作 | 期望 | 证据 |
| --- | --- | --- | --- | --- |
| T-F5-00 | 基线 | node/npm、git HEAD/status、8101/3306/6379/5173/9420、jar、前端页面清单、DB 9 表活跃计数、Redis DB2、fx-http 文件数 | 与 §2 一致 | `F5-T00-baseline.txt` |
| T-F5-01 | 静态核对 | 扫描 `src/**`：process.env 0、cookie 0、越界 `uni.request`/`uploadFile` 0、生成物运行时 0；generated SHA 与 F1 基线比对；受保护文件 diff 为空 | 0 命中 / 差异 0 | `F5-T01-scan.txt`、`F5-T01-generated-sha.txt` |
| T-F5-02 | fx5 夹具 | 创建账号/分类/活动/报名/签到/学分/通知/评价夹具（API 优先，SQL 退化登记 DV） | 夹具 ID/前缀/状态清单可复核 | `F5-T02-fixtures.txt` |
| T-F5-03 | 全量 65 端点 HTTP 冒烟 | 默认 jar 跑 60 非 wx 端点 + wx 40330 + 上传 50000；stub jar 跑 wx 5 端点契约；逐项记录角色/code/message/结果/端类型 | 65/65 有结果；无 P0/P1 阻塞；BOUNDARY 仅批准边界 | `F5-T03-http-matrix.csv`、`F5-T03-http-matrix.txt`、`F5-T03-wx-stub.txt` |
| T-F5-04 | H5 全量页面冒烟 | H5 dev server + CDP 遍历 23 页（主包 11 + 管理端 12），四角色关键交互/快照/导出/错误态 | 23 页无白屏/阻断；关键流程 PASS | `F5-T04-h5-*.txt`、H5 截图（如需） |
| T-F5-05 | MP 模拟器全量页面冒烟 | MP dev + automator 遍历 23 页，记录 path/快照/截图/导出调用链 | 23 页渲染与关键交互 PASS；真机项标注边界 | `F5-T05-mp-*.txt`、`F5-mp-*.png` |
| T-F5-06 | 弱网/错误态/空态 | H5 CDP 离线/失败/空态/40100；MP 失效 token/空态/40101；MP 弱网标注边界 | 错误/空态可见、不白屏、40100 跳登录 | `F5-T06-state-h5.txt`、`F5-T06-state-mp.txt` |
| T-F5-07 | 并发与幂等 | 报名并发（6 抢 2）、取消重报复用、签到并发/重复 40316、补签重复 40316、学分重复 skip、通知去重 | 不超卖、错误码分布正确、无重复行/无多签到 | `F5-T07-concurrency.txt` |
| T-F5-08 | 边界契约 | H5 两导出下载+xlsx 解析；MP 导出落盘/调用链；上传 50000；评价 images 三形态探针；导出 10000 上限记录边界 | 导出/上传/评价契约结果明确，无阻塞 | `F5-T08-boundary.txt`、`F5-T08-feedback-images.txt`、导出校验文件 |
| T-F5-09 | 缺陷闭环 | 汇总 P0/P1/P2 缺陷与后端观察项；前端 P0/P1 最小修复并回归 | 缺陷清单齐备；无 P0/P1 遗留 | `F5-T09-defects.md`、修复回归证据 |
| T-F5-10 | 构建与回归 | type-check、build:h5、build:mp-weixin、静态扫描、generated SHA、受保护文件 diff；F0–F4 关键页面回归 | 全 EXIT=0/0 error；差异 0；无回退 | `F5-T10-type-check.log`、`F5-T10-build-{h5,mp}.log`、`F5-T10-scan.txt`、`F5-T10-generated-sha.txt`、`F5-T10-protected-diff.txt`、`F5-T10-regress.txt` |
| T-F5-11 | 清理对账 | 停服务；fx5 逻辑删除+残留扫描；Redis 显式 DEL；DB 对账；operation_log 对账；凭据复扫；环境终态 | 基线一致、残留 0、凭据 0、服务状态正确 | `F5-T11-{cleanup,reconcile,redis,cred-scan,env-final}.txt` |
| T-F5-12 | 收尾文档 | 写 build.md；勾选 task；回写根 plan.md v3.8；回写前端开发文档 F5 口径；中文汇报 | 三件套齐、复选框无遗漏、根 plan 十处同步 | `F5-smoke-regression-11-13-08-build.md`、根 plan v3.8 |

> 执行中若某端点/页面因环境边界无法实测，按 D-3/D-4/D-7 记录 BOUNDARY + 原因 + 承担证明方式，不伪造结果。

---

## 6. 风险、回滚与偏差管理

| 风险 | 影响 | 缓解 |
| --- | --- | --- |
| 65 端点写操作污染/破坏基线 | DB 基线漂移 | fx5 前缀 + API 优先 + 逻辑删除 + 残留扫描 + 对账；保留账号/种子不触碰 |
| Redis MISCONF（DV-F1-01/F3-01） | 登录/token/签到码失败 | 启动前记录 DBSIZE；遇写保护运行时解除并登记 DV；不停止 Redis |
| 安全钩子拦截含明文口令命令（DV-F1-02/F3） | 夹具登录失败 | 口令不写入命令/证据；用页面登录或 SQL 夹具密文 + 内存令牌；登记 DV |
| wx 默认关闭 | wx 5 端点无法正向 | 默认 jar 记录 `40330` 负向；另起 stub jar（env 参数）跑契约；真实 code 顺延 F6 |
| MP 模拟器原生能力受限（picker/扫码/openDocument/弱网） | 部分交互无法自动化 | 快照+HTTP 契约+页面逻辑证明；如实登记边界，不冒充真机 |
| H5 无部署域名 | 部署态/CORS/SPA fallback 无法验 | dev server + 构建产物验证承担；部署态条件项顺延 F6 §6.4，登记 DV |
| 并发测试受 TD-19/TD-20 单实例幂等限制 | 可能出现并发超卖/重复签到 | 如实记录结果；后端缺陷不改，写入缺陷清单与观察项，由评审决策；前端 P0/P1 才修复 |
| 导出 10000 上限无法造数 | 边界未实测 | 记录为边界项，不阻塞；以现有校验逻辑/文档核对 |
| 评价 images 契约与前端隐藏不一致 | 后续图片功能返工 | 仅确认契约与类型，记录观察，不新增 UI；归 F6/后续 |
| 范围膨胀 | 阶段失焦 | D-10 + §1.3；不改后端/不重打包/不重跑 gen:api/不加依赖/不 commit |

**回滚点**：F5 若修前端 P0/P1，改动可按 `git diff` 还原；新增证据/临时脚本放 `target/fx-http/` 与系统 Temp（收尾删除）；数据仅 fx5 逻辑删除；Redis 仅显式 DEL；jar 停止即可。不 commit。

**偏差通道**：统一编号 `DV-F5-NN`，登记在 build §9（现象/证据 → 根因 → 修改文件与行为 → 回归与未重放边界）。

---

## 7. 验收命令与证据清单

```powershell
# 基线
node -v; npm -v; git log --oneline -3; git status --short | wc -l
netstat -ano | Select-String ":8101|:3306|:6379|:5173|:9420|:9222"
ls target/springboot-init-0.0.1-SNAPSHOT.jar

# 后端（现存 jar，不重打包；不执行 mvn clean）
$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"
java -jar target\springboot-init-0.0.1-SNAPSHOT.jar
# wx stub 阶段（另起）：$env:CASP_WX_ENABLED="true"; $env:CASP_WX_STUB_ENABLED="true"; java -jar ...

# 前端（caspUniapp/）
npm run dev:h5
npm run dev:mp-weixin
npm run type-check; npm run build:h5; npm run build:mp-weixin

# 静态核对（caspUniapp/）
Select-String -Path src\**\*.ts,src\**\*.vue -Pattern 'process.env','uni.request(','uni.uploadFile(','document.cookie'
Get-FileHash src\api\generated\**\*.ts -Algorithm SHA256   # 与 F1 基线一致

# 收尾：停 jar/dev/MP/Chrome → 8101/5173/9420/9222 FREE → fx5 逻辑删除 → Redis 显式 DEL
#       → DB 对账 → 凭据复扫 → 确认 3306/6379 存活、未 commit
```

证据目录：`target/fx-http/`（`F5-` 前缀）；含 HTTP 65 端点矩阵（CSV/TXT）、wx stub 契约、H5/MP 页面快照与截图、弱网/错误态、并发幂等、边界契约、缺陷清单、构建日志、清理对账与凭据复扫；敏感信息不入证据。

---

## 8. 对 F6（上线准备）的交接备忘（plan 预判，build 定稿）

1. **F5 结论**：65 端点全量冒烟结果、双端 23 页回归、弱网/错误/空态、并发幂等、边界契约与缺陷清单；无 P0/P1 遗留（如有则阻塞并先修复）。
2. **条件边界**：MP 真机 `openDocument`/真机联调（F6 §6.3）；H5 部署态/域名/SPA fallback/CORS（F6 §6.4）；COS 上传正向；appid/合法域名/隐私协议/真实 wx code/getPhoneNumber。
3. **后端观察项**：`/user/list/page/vo`、`/user/get/vo` 缺 `@AuthCheck`；`/notification/send` 空内容 `code=0`；非法分类 `40400`；并发/幂等测试结果（TD-19/TD-20 相关）。
4. **可复用资产**：fx5 夹具与清理 SQL 模板、HTTP 65 端点矩阵脚本、H5/MP 自动化脚本范式（临时脚本收尾删除，只留证据摘要）。
5. **环境基线**：F5 清理后 DB 回基线、operation_log 只增（记录入口 692 与终态）、Redis DB2=0、8101 已停、MySQL/Redis 存活、未 commit；F6 沿用 R9 §13/§14 发布回滚手册。
