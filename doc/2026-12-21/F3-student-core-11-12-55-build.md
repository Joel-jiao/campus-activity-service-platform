# F3 学生端核心业务 · 门禁 G-F3 · 构建报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F3**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.6 §4 F3） |
| 主题前缀 | `F3-student-core-11-12-55`（plan / task / build 共用） |
| 依据 | [plan](./F3-student-core-11-12-55-plan.md) · [task](./F3-student-core-11-12-55-task.md)（D-0～D-8 批准口径） |
| 完成日期 | 2026-12-22 |
| 出口门禁 | **G-F3-1～G-F3-5 全部达成** |
| 前端基线 | uni-app + Vue3（Vite/CLI）· TS strict · vue 3.4.21 · vite 5.2.8 · 11 页 + 原生 tabBar 4 项 + `usePagedList` |
| 后端基线 | 零改动；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B（2026-12-18 14:04）未重打包 |
| 环境终态 | 8101 FREE；3306/6379 LISTENING；Redis db2 DBSIZE=0；DB 活跃计数回基线；未 commit |

---

## 0. 结论速览（G-F3 门禁）

| 编号 | 判据 | 结论 | 关键证据 |
| --- | --- | --- | --- |
| **G-F3-1** | 覆盖端点双端正向通过（活动列表/详情+registered、报名/取消/我的报名、签到、评价+聚合、学分+汇总、通知分页/已读/删除/未读数、分类列表） | ✅ PASS | `F3-T02-activity-{h5,mp}.txt`、`F3-T03-signup-pos-{h5,mp}.txt`、`F3-T04-checkin-pos-{h5,mp}.txt`、`F3-T05-feedback-{h5,mp}.txt`、`F3-T06-credit-{h5,mp}.txt`、`F3-T07-notification-{h5,mp}.txt`（HTTP 契约摘要 + H5 浏览器页面快照 + MP automator 页面快照/截图） |
| **G-F3-2** | 关键负向：40313 已满 / 40314 重复 / 40316 重复签到 / 40317 错码 / 40312 非报名时间，message 正确、页面态不损坏 | ✅ PASS | `F3-T03-signup-neg-{h5,mp}.txt`、`F3-T04-checkin-neg-{h5,mp}.txt`（另附 40315/40100 对照） |
| **G-F3-3** | 上传在 COS 未配置时正确提示 50000（mine 页头像上传，双端） | ✅ PASS | `F3-T08-upload-h5.txt`（POST /file/upload → `{"code":50000,"message":"上传失败"}` + 前端预校验源码 + mine 页快照）、`F3-T08-upload-mp.txt`（MP mine 快照/截图 + 同链路） |
| **G-F3-4** | 头像上传双端链路：`uni.chooseImage` → 预校验 → `uploadFile(path,'user_avatar')`（name=file + biz + X-Login-Token）；uploadFile 仅在 `modules/file.ts` | ✅ PASS | `F3-T08-upload-{h5,mp}.txt`、`F3-T09-scan.txt`（uni.uploadFile 仅 1 处 `src/api/modules/file.ts`）；COS 正向留 F6 |
| **G-F3-5** | 回归：type-check 0 error；双端 build 成功；process.env 0；generated 未改；F0 探针 5 按钮 + F2 登录/登出/守卫不回退；无越界请求 | ✅ PASS | `F3-T09-type-check.log`（EXIT=0）、`F3-T09-build-{h5,mp}.log`（EXIT=0）、`F3-T09-scan.txt`、`F3-T09-generated-sha.txt`（差异 0）、`F3-T09-regress.txt` |

---

## 1. 交付物

### 1.1 新增文件（9）

| 文件 | 说明 |
| --- | --- |
| `caspUniapp/src/hooks/usePagedList.ts` | 统一分页 hook（D-2）：`list/total/loading/finished/query/refresh/loadMore/reload`；`loading` 期间忽略触发；失败向上抛错保留已加载数据 |
| `caspUniapp/src/utils/format.ts` | 活动/报名状态文案与徽标色映射、`sleep`、`withConcurrentRetry`（50002 单次 800ms 退避重试） |
| `caspUniapp/src/pages/activity/index.vue` | 【tab1·启动页】活动列表：分类/关键词/状态筛选、`registered` 标记、下拉刷新/触底加载/空态 |
| `caspUniapp/src/pages/activity-detail/index.vue` | 活动详情：全字段、报名五态、取消报名（先查本人报名记录 id）、去签到、评价区（公开聚合五档分布 + 提交/覆写弹层，图片入口隐藏） |
| `caspUniapp/src/pages/my-signups/index.vue` | 【tab2】我的报名：分页 + `statusText` 徽标 + 去签到（status=1）/取消报名（0/1） |
| `caspUniapp/src/pages/checkin/index.vue` | 签到页：6 位码手输（双端）+ `#ifdef MP-WEIXIN` 扫码回填（不自动提交） |
| `caspUniapp/src/pages/feedback/index.vue` | 我的评价：分页 + 去覆写 + 删除（showModal 确认） |
| `caspUniapp/src/pages/credit/index.vue` | 我的学分：汇总卡（totalCredit/totalCount/typeList）+ 明细分页（`creditTypeText`） |
| `caspUniapp/src/pages/notification/index.vue` | 【tab3】通知：分页 + 未读标记 + 单条已读 + 全部已读（条数 toast）+ 删除 + onShow 未读角标同步 |

### 1.2 修改文件（2）

| 文件 | 说明 |
| --- | --- |
| `caspUniapp/src/pages.json` | 首项改为 `pages/activity/index`；注册 7 个新页（保留 index/login/wx-login/mine 共 11 页）；新增原生 `tabBar` 4 项（活动/我的报名/通知/我的）；列表页 `enablePullDownRefresh` |
| `caspUniapp/src/pages/mine/index.vue` | 追加「我的学分」「我的评价」「能力探针页」入口、头像上传（`uni.chooseImage` → 预校验 ≤1MB + 后缀白名单 → `uploadFile(path,'user_avatar')` → 成功刷新 store / 失败 `errorToast`）；F0 探针能力不回退 |

### 1.3 未改动资产（受保护）

- `src/api/generated/**`（104 文件 / 43,628 B）：逐文件 SHA256 与 F1 基线差异 0，未重跑 `gen:api`。
- `src/api/http.ts`/`token.ts`/`base-url.ts`/`types.ts`、`src/api/modules/*`、`src/stores/user.ts`、`src/utils/auth.ts`/`notify.ts`、`src/App.vue`、login/wx-login/index 探针页：`git diff` 为空，零改动。
- 后端源码/配置/jar：零改动、未重打包；数据库零 DDL；无物理删除。

---

## 2. 构建与取证

### 2.1 构建回归（2026-12-22 复跑）

| 命令 | 结果 | 证据 |
| --- | --- | --- |
| `npm run type-check` | EXIT=0（0 error） | `F3-T09-type-check.log` |
| `npm run build:h5` | EXIT=0；`dist/build/h5` 35 文件 / 319,176 B | `F3-T09-build-h5.log` |
| `npm run build:mp-weixin` | EXIT=0；`dist/build/mp-weixin` 70 文件 / 125,040 B；11 页 + tabBar 4 项 | `F3-T09-build-mp.log` |

### 2.2 运行态取证方式

- **H5**：`npm run dev:h5`（vite dev server `http://localhost:5173`）+ 浏览器自动化，登录 fx3a 后逐页采集可见文本快照（列表筛选/registered、详情全字段与评价聚合、我的报名、签到、我的评价、学分、通知、个人中心、探针页）。
- **MP**：`npm run dev:mp-weixin` + 微信开发者工具模拟器 automator，逐页采集页面快照（`F3-mp-automator.txt`）与截图（`F3-T0*-mp-*.png`）。
- **HTTP 契约**：双端共用 `http.ts` 与 `modules/*`，以真实后端逐端点取证（请求/响应摘要，含正/负向与权限）；H5/MP 页面快照与 HTTP 摘要共同构成 `*-{h5,mp}.txt`。
- 双端差异证据：MP 签到页快照含「扫码填入」按钮，H5 快照无（`#ifdef MP-WEIXIN` 生效）。

---

## 3. 取证环境与夹具

| 项 | 事实 |
| --- | --- |
| 后端 | dev profile，jar 136,032,159 B（2026-12-18 14:04），端口 8101；未注入 COS 凭据（上传期望 50000） |
| 数据库/缓存 | MySQL 3306（PID 9140）、Redis 6379（PID 20964）；Redis 启动时记录 db2 基线；证据期出现 MISCONF 已按 DV-F3-01 解除 |
| 工具链 | Node v24.23.0 / npm 11.21.3 |
| fx 账号（逻辑删除已清理） | fx3o 2077（`fx3ostu12211`，发起人）、fx3a 2078（`fx3astu12212`）、fx3b 2079（`fx3bstu12213`） |
| fx 活动（`[FX3]` 前缀） | 796 B-signup-not-start（报名未开始→40312）、797 C-full-max1（max=1 满员→40313）、798 D-ended-feedback（已结束→评价正向）、799 A-active-open（进行中/签到正向）、800 E-upcoming-open（报名开放/未开始）、801 F-checkin-open（报名→取消→再报名→签到正向与 40316/40314） |
| fx 报名/签到/评价/学分 | signup 1868(799/2078,3)、1869(798/2078,3)、1870(797/2078,1)、1872(800/2078,1)、1874(801/2078,3)、1875(801/2079,1)；checkin 199/200；feedback 255（798, score=5, 覆写后）；credit 351（799, second_class 0.50） |
| fx 通知 | 1822–1834（13 条活跃；含 `[FX3] system/activity notice` 与自动报名/签到/学分/爽约通知）；1835 测试删除；合计 F3 新增 14 行 |
| 造数方式 | 活动走 API `/activity/add`（fx 发起人/管理员 token）；通知走 API `/notification/send`；学分走 API `/studentCredit/grant`；fx 账号与部分报名/签到状态按 F2/DV-F1-02 范式走 SQL 夹具（见 DV-F3-03） |
| 签到码 | 造数用 fx 发起人 token 调 `GET /activityCheckIn/code`（学生端页面不提供该入口） |
| 清理 | 全部 fx 数据逻辑删除 + Redis 显式 DEL；活跃计数回基线（§6.2） |

---

## 4. T-F3-00～T-F3-10 结果

| 任务 | 结果 | 说明 / 证据 |
| --- | --- | --- |
| T-F3-00 基线 | ✅ | `F3-T00-baseline.txt`：node/npm、HEAD、端口、jar、src 清单、DB 9 表计数、Redis DBSIZE |
| T-F3-01 静态核对 | ✅ | `F3-T01-scan.txt`（process.env 0 / cookie 0 / uni.request 仅 http.ts / uni.uploadFile 仅 file.ts）；`F3-T01-generated-sha.txt`（104 文件差异 0） |
| T-F3-02 活动列表/详情 | ✅ | `F3-T02-activity-{h5,mp}.txt` + `F3-T02-mp-activity-{list,detail}.png`：筛选、分页、registered 与夹具一致，详情全字段与评价聚合正确 |
| T-F3-03 报名正/负向 | ✅ | `F3-T03-signup-pos-{h5,mp}.txt`、`F3-T03-signup-neg-{h5,mp}.txt`、`F3-T03-mp-my-signups.png`：报名→registered 翻转→我的报名可见→取消→再报名；40314/40313/40312 message 正确 |
| T-F3-04 签到正/负向 | ✅ | `F3-T04-checkin-pos-{h5,mp}.txt`、`F3-T04-checkin-neg-{h5,mp}.txt`、`F3-T04-mp-checkin.png`：正确码签到→status=3；40316/40317/40315/40100；MP 扫码按钮渲染，H5 无 |
| T-F3-05 评价 | ✅ | `F3-T05-feedback-{h5,mp}.txt`、`F3-T05-mp-feedback.png`：40318 未结束；798 提交→覆写返回同 id→聚合 avgScore=5/totalCount=1/五档 5星1→删除→恢复；我的评价可见 |
| T-F3-06 学分 | ✅ | `F3-T06-credit-{h5,mp}.txt`、`F3-T06-mp-credit.png`：summary（0.50/1/typeList）与 1 条明细一致 |
| T-F3-07 通知 | ✅ | `F3-T07-notification-{h5,mp}.txt`、`F3-T07-mp-notification.png`：列表/未读标记/单条已读/全部已读/删除/未读角标 |
| T-F3-08 上传 | ✅ | `F3-T08-upload-{h5,mp}.txt`、`F3-T08-mp-mine.png`：50000「上传失败」、40100 匿名、预校验（≤1MB、jpeg/jpg/png/webp/svg）源码核对 |
| T-F3-09 守卫/回归 | ✅ | `F3-T09-regress.txt`、`F3-T09-scan.txt`、`F3-T09-generated-sha.txt`、`F3-T09-{type-check,build-h5,build-mp}.log`：探针 5 按钮、登录/登出、未登录报名跳登录、40100 清态跳登录、type-check/build EXIT=0 |
| T-F3-10 清理对账 | ✅ | `F3-T10-cleanup.txt`、`F3-T10-reconcile.txt`、`F3-T10-env-final.txt`、`F3-T10-cred-scan.txt`：8101 FREE、活跃计数回基线、Redis 0、凭据 0 命中 |

---

## 5. 独立验算

| 验算项 | 方法 | 结果 |
| --- | --- | --- |
| generated 未改 | 按 `F1-T06-artifacts-sha.txt` 逐文件（相对路径+字节数+SHA256）比对当前 `src/api/generated` | 104/104 一致，差异 0，总字节 43,628 |
| 静态扫描 | Python 遍历 `src/**` 144 文件正则扫描 | process.env 0；document.cookie/JSESSIONID 0；uni.request 仅 `http.ts` 2 处；uni.uploadFile 仅 `modules/file.ts` 1 处；生成物运行时关键字 0 |
| 凭据复扫 | 扫描 `target/fx-http/F3-*`（58 文件）+ `caspUniapp/**`（排除 node_modules/dist/unpackage，159 文件） | 夹具 token/口令明文/MD5/BCrypt/JSON 字段 0 命中 |
| 活跃计数 | MySQL 8 表 `deleteTime IS NULL` | user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426 |
| operation_log | `COUNT(*)` | 入口 452 → 终态 527（+75，只增） |
| 构建 | 3 条 npm 脚本 | 均 EXIT=0；产物 35 文件/319,176 B 与 70 文件/125,040 B |
| 受保护资产 | `git diff --stat` 对 `src/api/**`、`stores/user.ts`、`utils/auth.ts`、`notify.ts`、`App.vue`、login/wx-login/index 页 | 空（零改动） |

---

## 6. 覆盖 / 守卫 / 状态对账

### 6.1 端点覆盖（F3 范围）

- 活动：`GET /activityCategory/list`、`POST /activity/list/page/vo`、`GET /activity/get/vo`
- 报名：`POST /activitySignUp/add`、`POST /activitySignUp/cancel`、`POST /activitySignUp/my/list/page/vo`
- 签到：`POST /activityCheckIn/do`（`/code` 仅造数侧调用，页面不暴露）
- 评价：`POST /activityFeedback/add`、`POST /activityFeedback/my/list/page/vo`、`POST /activityFeedback/list/page/vo`、`POST /activityFeedback/delete`
- 学分：`POST /studentCredit/my/list/page/vo`、`GET /studentCredit/my/summary`
- 通知：`POST /notification/list/page/vo`、`GET /notification/unread/count`、`POST /notification/read`、`POST /notification/read/all`、`POST /notification/delete`
- 文件：`POST /file/upload`（头像，COS 未配置 → 50000）
- 个人：`GET /user/get/login`、`POST /user/logout`（F2 复用）

### 6.2 守卫与状态

| 项 | 结果 |
| --- | --- |
| 页面守卫 | 业务页/我的报名/签到/评价/学分/通知/mine `requireLogin()`；活动列表与详情匿名可看，报名/签到/评价操作前 `requireLogin()` |
| 未登录点报名 | 详情 800 点击「立即报名」→ reLaunch 登录页 PASS |
| 40100 | 服务端失效 token 后访问通知页 → 清 token + reLaunch 登录 PASS |
| 50002 | `withConcurrentRetry` 800ms 重试一次后仍失败才提示（D-5） |
| 业务错误码 | 40312/40313/40314/40316/40317/40318/40315 页面 catch → errorToast(后端 message) + 局部刷新；不新增全局拦截 |
| F0/F2 回归 | 探针 5 按钮 + 分类 code=0 + 清 token + 登录/登出 PASS |
| 数据对账 | 8 表活跃计数回基线；operation_log 只增（452→527）；fx 残留 0 |

---

## 7. 清理记录

- 停 jar（PID 35288）→ 8101 FREE；停 H5 dev server（PID 30908）→ 5173 FREE；MySQL 3306 / Redis 6379 保持存活。
- MySQL 逻辑删除（UPDATE deleteTime=NOW()，零物理删除）：signup 6、checkin 2、feedback 1、credit 1、notification 13（id 1822–1835 中活跃行）、activity 6（796–801）、user 3（2077–2079）。
- Redis 显式 DEL：T11 40100 回归删 6 个 `casp:auth:token:*`；清理删 2 个 `casp:wx:sess:idx:*`；db2 DBSIZE 6→2→0；db1 DBSIZE=0；未 FLUSHDB。
- 凭据：`F3-T05-tokens.txt` 改写为长度占位；app 日志中 BCrypt/MD5 密文与登录请求 `userPassword` 脱敏为 `<REDACTED-*>`；复扫 0 命中。
- 未 commit：本会话未执行 `git commit`（HEAD 为用户 2026-12-22 09:23 上传提交 `98bf277`，工作区保留本会话新增证据/文档改动）。

---

## 8. 合规检索

| 项 | 结果 |
| --- | --- |
| `process.env` | `src/**` 0 命中 |
| `document.cookie` / `JSESSIONID` | 0 命中 |
| `uni.request(` | 仅 `src/api/http.ts`（2 处） |
| `uni.uploadFile(` | 仅 `src/api/modules/file.ts`（1 处） |
| 生成物运行时（axios/fetch/XHR/ApiClient/core/services） | 0 命中 |
| 生成物纪律 | 仅 `import type` 引用；`generated` 未改 |
| DDL / 物理删除 | 零 DDL、零 DELETE/TRUNCATE；仅逻辑删除 |
| 保留账号/种子数据 | id=1/2/4/5 与活动 1/2、分类 5 未触碰 |
| `operation_log` | 只增（452→527） |
| 凭据入证据 | 复扫 0 命中（token 仅记长度，日志密文/请求口令已脱敏） |

---

## 9. 偏差（DV-F3-NN）与未达成边界

| 编号 | 现象/证据 | 根因 | 处理 | 影响 |
| --- | --- | --- | --- | --- |
| **DV-F3-01** | H5 登录 fx3a 时返回 `50000 系统错误`；Redis `MISCONF ... stop-writes-on-bgsave-error` | 本机 Redis 后台持久化失败触发写保护（与 DV-F1-01 同因） | 运行时执行 `CONFIG SET stop-writes-on-bgsave-error no` 解除；登录恢复；未停 Redis | 低；不影响门禁 |
| **DV-F3-02** | fx3a 首次夹具 MD5 密文登录返回 40000 | 后端存量 MD5 规则为 `md5("yupi" + 明文)`（`UserServiceImpl.LEGACY_PASSWORD_PREFIX`） | 按前缀规则重设夹具 MD5 密文后登录成功并自动升级 BCrypt；口令明文未入证据 | 低；夹具修正 |
| **DV-F3-03** | 部分夹具走 SQL（fx 账号 INSERT、signup 1868/1869 初始状态与签到状态、checkin 199/200） | 时间窗/审核/安全钩子约束下 API 造数不便（D-0 预授权退化通道） | 先 SELECT 计数后 INSERT/UPDATE 带 fx 前缀；阶段末统一逻辑删除；活动/通知/学分仍走 API | 低；已对账回基线 |
| **DV-F3-04** | MP 模拟器无法自动操作原生 `chooseImage` 文件选择、扫码与瞬时 toast；H5 浏览器自动化亦难捕获瞬时 toast | 模拟器/浏览器自动化能力限制（与 F2 DV-F2-03、F0 DV-F0-08 同口径） | 以「H5 页面快照 + MP automator 快照/截图 + HTTP 契约层正负向 message」共同承担证明；扫码真机验证顺延 F6 §6.3 | 中；页面交互自动化未全覆盖，业务码 message 已由契约层证明 |
| **DV-F3-05** | H5 页面登录需为 fx3a 设置临时 MD5 夹具密文 | 夹具账号原密文明文仅前序会话内存持有 | 重设临时 MD5 密文（登录自动升级 BCrypt）；明文仅浏览器输入、未写证据；fx 用户已逻辑删除 | 低；夹具操作 |
| **DV-F3-06** | app 日志出现 BCrypt/MD5 密文与登录请求 `userPassword`；`F3-T05-tokens.txt` 曾含 token 字面值 | MyBatis SQL 参数日志与造数证据记录方式 | 日志脱敏为 `<REDACTED-*>`；token 证据改为 `<REDACTED len=32>`；复扫 0 命中 | 低；证据脱敏 |
| **DV-F3-07** | `F3-T01-generated-sha.txt` 首次生成基线解析为 0 文件却结论一致 | 证据脚本解析 F1 基线失败 | 重写逐文件（路径+字节+SHA256）比对脚本，差异 0；同步生成 `F3-T09-generated-sha.txt` | 低；证据修正 |
| **DV-F3-08** | HEAD 与 F3-T00 记录不同（3173ee8 → 98bf277） | 用户于 2026-12-22 09:23 上传初始提交，包含 F3 前端代码与 plan/task | 本会话未执行 commit；build 如实记录当前 HEAD | 低；不影响代码范围 |

**未达成/顺延边界（不阻塞 G-F3）**

1. 评价图片 `images` 格式未与后端确认 → 入口 `v-if="false"` 隐藏、提交空串（D-4）；待 F4/契约确认后接入。
2. 头像上传 COS 正向未验证（50000 为门禁态）；F6 注入 COS 凭据后复验正向并替换 `COS_HOST`。
3. MP 扫码真机验证、小程序真机 `.env`、真实 wx code/手机号、appid 三处不一致 → F6（§6.3）。
4. 导出分端落盘 `utils/export.ts` 未做（F4）；`requestBinary` 已就绪。
5. H5 自动化截图仅留存工具临时图，证据以文本快照为准（DV-F0-08 同口径）。

---

## 10. 对 F4（发起人/管理端）交接

1. **可复用**：`usePagedList`（所有列表页分页状态机）、活动列表/详情页（发起人/管理员视角可挂入口）、`utils/format.ts`（状态映射/`withConcurrentRetry`）、`modules/*` 中管理端函数（`auditActivity`/`getCheckInCode`/`grantCredit`/`sendNotifications`/`exportSignUp`/`exportCredit` 已封装）。
2. **导出分端（F4 首务）**：按根 plan §3.3-8 在 `src/utils/export.ts` 用 `#ifdef H5`（Blob+a download）/`#ifdef MP-WEIXIN`（`getFileSystemManager`+`openDocument`）实现；先判 `Content-Type`（`requestBinary` 已就绪）；登记 DV-FE-01。
3. **权限入口**：管理页 `onLoad` 调 `requireRole('admin')`（F2 已备）；发起人端点按 `organizerId === store.profile.id` 或 admin 判定入口；非管理员隐藏并提示 40101。
4. **F3 遗留待办**：`images` 格式确认与评价图片接入；MP 扫码真机验证（F6）；头像上传 COS 正向复验（F6）；appid 三处不一致（D-7）；H5 自动化 toast 捕获能力（F5 可优化）。
5. **夹具范式**：fx 前缀账号/活动/报名/签到/评价/通知/学分造数与清理 SQL 模板见 `F3-T05-*`、`F3-T10-cleanup.txt`；fx 发起人 token 调 `/activityCheckIn/code` 取动态码。

---

## 11. 证据索引（`target/fx-http/`，F3- 前缀 61 文件）

| 类别 | 文件 |
| --- | --- |
| 基线/扫描 | `F3-T00-baseline.txt`、`F3-T01-scan.txt`、`F3-T01-generated-sha.txt`、`F3-T09-scan.txt`、`F3-T09-generated-sha.txt`、`F3-T09-regress.txt` |
| 活动 | `F3-T02-activity-{h5,mp}.txt`、`F3-T02-mp-activity-{list,detail}.png` |
| 报名 | `F3-T03-signup-pos-{h5,mp}.txt`、`F3-T03-signup-neg-{h5,mp}.txt`、`F3-T03-mp-my-signups.png` |
| 签到 | `F3-T04-checkin-pos-{h5,mp}.txt`、`F3-T04-checkin-neg-{h5,mp}.txt`、`F3-T04-mp-checkin.png` |
| 评价 | `F3-T05-feedback-{h5,mp}.txt`、`F3-T05-mp-feedback.png` |
| 学分 | `F3-T06-credit-{h5,mp}.txt`、`F3-T06-mp-credit.png` |
| 通知 | `F3-T07-notification-{h5,mp}.txt`、`F3-T07-mp-notification.png` |
| 上传 | `F3-T08-upload-{h5,mp}.txt`、`F3-T08-mp-mine.png` |
| 夹具 | `F3-T05-fx-accounts.txt`、`F3-T05-activities-add*.txt`、`F3-T06-activity-add-801.txt`、`F3-T05-signup-sql-fixture.txt`、`F3-T05-signup-contract-neg.txt`、`F3-T05-notification-fixture.txt`、`F3-T05-checkin-code.txt`、`F3-T06-credit-grant.txt`、`F3-T05-tokens.txt`（脱敏） |
| 运行日志 | `F3-T05-app.log`、`F3-runtime-app.log`（脱敏）、`F3-redis-server.log`、`F3-h5-dev*.log`、`F3-mp-*.log`、`F3-mp-automator.txt` |
| 构建/回归 | `F3-T09-type-check.log`、`F3-T09-build-{h5,mp}.log` |
| 清理/对账 | `F3-T10-cleanup.txt`、`F3-T10-reconcile.txt`、`F3-T10-env-final.txt`、`F3-T10-cred-scan.txt` |
