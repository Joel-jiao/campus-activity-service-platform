# F5 联调与回归 · 门禁 G-F5 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F5**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.7 §4 F5、§5、§6.2；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `F5-smoke-regression-11-13-08`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-22/` |
| 编写时间 | 2026-12-22 |
| 依据 | [F5 plan](./F5-smoke-regression-11-13-08-plan.md)（用户已批准 D-0～D-10 默认口径） |
| 出口门禁 | **G-F5-1～G-F5-6**（见 plan §1.2） |
| 前端基线 | uni-app + Vue3（Vite/CLI）· TS strict · 主包 11 页 + `pages-admin` 12 页（共 23 页）· `utils/export.ts` · `components/DateTimePicker.vue` |
| 后端基线 | 零改动；jar `target/springboot-init-0.0.1-SNAPSHOT.jar` 136,032,159 B（2026-12-18 14:04）未重打包；端口 8101；MySQL 3306 / Redis 6379 存活；DB 活跃基线 user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426；operation_log=692；Redis DB2 DBSIZE=0 |

> **批准口径锁定（D-0～D-10）**：
> - **D-0**：零 DDL、零物理 DELETE/TRUNCATE、不执行 `sql/create_table.sql`；fx5/[FX5] 前缀 + 时间戳夹具；业务造数优先 API，时间窗/状态/账号密文等退化 SQL 先 SELECT 计数 → 带前缀/主键 INSERT/UPDATE → 阶段末逻辑删除并登记 DV-F5；不触碰保留账号 id=1/2/4/5 与种子活动/分类；不停 MySQL/Redis；`operation_log` 只增；证据落 `target/fx-http/F5-*`；凭据/口令/token/手机号/签到码明文不入证据；不 `git commit`。
> - **D-1**：证据统一 `target/fx-http/F5-*`；核心交付 `F5-T03-http-matrix.csv`（65 行，列含 no/module/method/path/auth/role/result/code/evidence/end_type/time）+ `F5-T03-http-matrix.txt` 摘要；双端页面证据 `F5-T04-h5-*.txt`、`F5-T05-mp-*.txt`（含快照/截图/端类型）；原始响应只留脱敏摘要。
> - **D-2**：全量执行 R9 65 行端点：默认 jar（dev profile，wx 默认 false）覆盖 60 个非 wx 端点 + wx 5 端点 `40330` 负向 + `/file/upload` `50000` 边界；另以 `CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=true` 启动同一 jar（复用 F2 `stub|openid||nonce` 格式）覆盖 `/wx/mini/{login,session,bind,phone,logout}` 契约（真实 code 顺延 F6）；矩阵结果仅 `PASS`/`BOUNDARY`/`FAIL`，无 P0/P1 阻塞缺陷；证据 `F5-T03-http-matrix.*`、`F5-T03-wx-stub.txt`。
> - **D-3**：H5 `dev:h5`（5173）+ headless Chrome CDP 自动化遍历 23 页（主包 11 + 管理端 12）四角色快照/交互；MP `dev:mp-weixin` + 微信开发者工具模拟器 automator（9420）遍历 23 页快照/截图/关键交互；矩阵分端列 `h5`/`mp-weixin` 由「页面交互 + HTTP 契约层」共同证明；**H5 部署态联调（域名/SPA fallback/CORS）与 MP 真机联调记为条件边界顺延 F6 §6.3/§6.4**，不冒充通过。
> - **D-4**：H5 用 CDP 离线/拦截验证关键列表与表单错误态、空筛选/无数据空态、40100 失效态；MP 验证失效 token 40100、空列表空态、权限 40101 页面态；MP 真实弱网不伪造，记录模拟器边界（DV-F5）；证据 `F5-T06-state-*.txt`。
> - **D-5**：并发/幂等抽测：① 报名并发 6 个 fx5 学生抢 `maxParticipants=2` → 成功=2、其余 `40313`、`currentParticipants=2`；② 取消后重报复用原报名记录（同一 id 不新增行）；③ 签到并发同一报名同一动态码 → 恰 1 次成功其余 `40316`；④ 补签重复 `40316`；⑤ 学分重复发放 `success=0/skip=N`；⑥ 通知 userIds 重复去重后条数正确；不改后端，缺陷按 D-8 记录；证据 `F5-T07-concurrency.txt`。
> - **D-6**：评价 `images` 契约探针：`POST /activityFeedback/add` 分别提交 `images=""`、URL 字符串、数组（JSON），记录实际 code/message/落库值与生成类型 `ActivityFeedback.images` 字段类型；**只确认契约，不新增图片上传 UI**；结果 `F5-T08-feedback-images.txt`，差异登记 DV-F5。
> - **D-7**：回归复核 H5 两导出（报名/学分）下载+xlsx 解析、MP 导出调用链；`/file/upload` 保持 `50000` 边界（不造 COS 凭据）；**不实际造 10001 条数据**验证导出上限，以接口参数校验/既有边界记录并在缺陷清单标注边界项；证据 `F5-T08-boundary.txt`。
> - **D-8**：前端 P0/P1 允许最小修复 + `type-check`/双端 build/定向回归并登记 DV-F5；后端缺陷（含已观察的 `/user/list/page/vo`、`/user/get/vo` 缺 `@AuthCheck`、`/notification/send` 空内容 `code=0`、非法分类 `40400`）**只记录不复改**，汇总 `F5-T09-defects.md`；P2 记录不阻塞。
> - **D-9**：继续零改动受保护文件（`src/api/**`、`generated`、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、login/wx-login/index 页）、不重跑 `gen:api`、不改 `generated`、不引入新依赖；`type-check`/`build:h5`/`build:mp-weixin` 全 EXIT=0；`process.env`/cookie/越界请求 0；证据 `F5-T10-*`。
> - **D-10**：不改后端源码/配置/jar、不重打包、不执行 `mvn clean`；不做真实 `getPhoneNumber`/appid/合法域名/隐私协议/COS 凭据注入；不做 H5 生产部署与 SPA fallback（F6）；不引入测试框架/Pinia/UI 库/图表库/eslint；不 `git commit`。

---

## 0. 实施顺序

```
T1 基线/静态核对（T-F5-00/01）
 → T2 启动默认 jar + fx5 夹具（T-F5-02）
 → T3 全量 65 端点 HTTP 冒烟（默认 jar：60 非 wx + wx 40330 + 上传 50000）
 → T4 wx stub jar 契约（5 端点，stub|openid||nonce）
 → T5 并发与幂等 + 边界契约 + 评价 images 探针（T-F5-07/08）
 → T6 前端 dev 启动（H5 5173 + MP 9420）+ 双端 23 页全量冒烟（T-F5-04/05）
 → T7 弱网/错误态/空态（T-F5-06）
 → T8 缺陷闭环（T-F5-09；前端 P0/P1 最小修复 + 回归）
 → T9 构建与静态回归（type-check / build h5+mp / scan / SHA / protected / F0-F4 regress）
 → T10 清理对账（停服务 / fx5 逻辑删除 / Redis DEL / 凭据复扫 / env-final）
 → T11 收尾（build.md / 勾选 task / 回写根 plan v3.8 / 回写前端开发文档 F5 / 中文汇报）
```

---

## 1. 任务清单（可勾选）

### T1 基线与静态核对

- [x] T-F5-00：记录基线到 `target/fx-http/F5-T00-baseline.txt`：`node -v`、`npm -v`、`git log --oneline -3`、`git status --short | wc -l`、8101/3306/6379/5173/9420/9222 端口、jar 大小/时间、`caspUniapp/src/pages` 11 页 + `pages-admin` 12 页清单、DB 9 表活跃计数（user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426/operation_log=692）、Redis DB2 DBSIZE=0、`target/fx-http` 文件数、`.env.development`/`manifest.json`/`application.yml` wx 开关现状。
- [x] T-F5-01：静态核对到 `target/fx-http/F5-T01-scan.txt` 与 `F5-T01-generated-sha.txt`：`src/**` 无 `process.env`、无 `document.cookie`/`JSESSIONID`；`uni.request(` 仅 `src/api/http.ts`；`uni.uploadFile(` 仅 `src/api/modules/file.ts`；生成物运行时关键字 0；`src/api/generated` 逐文件 SHA256 与 F1 基线 `F1-T06-artifacts-sha.txt` 一致（差异 0）；受保护文件 `git diff --stat` 为空。

### T2 启动后端与 fx5 夹具

- [x] 启动默认 jar：`JAVA_HOME=C:\Users\joel\.jdks\corretto-1.8.0_514`，`java -jar target/springboot-init-0.0.1-SNAPSHOT.jar`（dev profile，8101，不重打包、不执行 mvn clean、不改配置）；记录启动日志（运行期日志含敏感信息，收尾删除，不纳入证据）；`/v2/api-docs` 可访问；记录 Redis DB2 DBSIZE 前置值。
- [x] T-F5-02：准备 fx5 夹具并记录 `target/fx-http/F5-T02-fixtures.txt`：
  - 账号：`fx5adm*`（admin）、`fx5org*`（发起人）、`fx5stu1..fx5stu6`（学生，并发/角色用）——SQL INSERT（fx5 前缀，初始密文 `MD5(yupi+口令)`，口令不入证据）或 `/user/add` 补足，不触碰 id=1/2/4/5；
  - 分类 `fx5_cat_*`（API add，admin）；
  - 活动 `[FX5]` 前缀多状态：待审核 0 / 已通过 1 / 进行中 2 / 已结束 3 / 已驳回 4 / 已取消 5（API add + audit/cancel + SQL 状态/时间窗退化，先 SELECT 计数）；
  - 报名（status 0/1/2/3/5 覆盖，API add/cancel/audit + SQL 退化）、签到（正常/补签/作废）、学分（grant）、评价（add）、通知（send + 自动通知）；
  - 所有 SQL 退化项登记 DV-F5；记录夹具 ID/前缀/状态清单。
- [x] 验证 fx5 账号可登录获取 token（口令不写入命令/证据；记录账号 id/账号名/token 存在性与长度）。

### T3 全量 65 端点 HTTP 冒烟（默认 jar）

- [x] 按 R9 `target/r9-http/T-DL11-endpoint-matrix.csv` 65 行逐项执行，覆盖：
  - 正向：admin/发起人/学生/匿名各自可达端点；写接口成功后查询复核；导出验证二进制 PK 与 `Content-Disposition`；上传验证 `50000`；
  - 负向：匿名 `40100`、越权 admin `40101`、非属主 `40310`、重复报名 `40314`、已满 `40313`、签到错码 `40317`/重复 `40316`/无效 `40315`、评价状态 `40318`、通知越权、分类被引用 `40321`、参数 `40000`、分页上限等；
  - wx 5 端点默认 jar 下记录 `40330` 负向；`/file/upload` 记录 `50000` 边界。
- [x] 产出 `target/fx-http/F5-T03-http-matrix.csv`（65 行，列含 no/module/method/path/auth/role/result/code/evidence/end_type/time + `h5`/`mp-weixin` 分端列）与 `F5-T03-http-matrix.txt` 摘要；65/65 均有结果，仅允许 `PASS`/`BOUNDARY`/`FAIL`，无 P0/P1 阻塞；原始响应只留脱敏摘要（不落 token/口令/手机号/签到码）。

### T4 wx stub jar 契约

- [x] 停默认 jar；以 `CASP_WX_ENABLED=true`、`CASP_WX_STUB_ENABLED=true` 启动同一 jar（不改配置、不重打包），执行 `/wx/mini/login`（stub `stub|openid||nonce` 成功/重放 `40331`）、`session`、`bind`（`40337`/成功）、`phone`、`logout` 契约；记录 `target/fx-http/F5-T03-wx-stub.txt`；完成后停 stub jar，按需恢复默认 jar。
- [x] 真实 wx code/getPhoneNumber 按 D-2 记为边界顺延 F6，不冒充通过。

### T5 并发幂等与边界契约

- [x] T-F5-07 并发与幂等（`target/fx-http/F5-T07-concurrency.txt`）：
  - ① 报名并发：fx5 活动 `maxParticipants=2`，6 个 fx5 学生并发 `POST /activitySignUp/add` → 成功=2、其余 `40313`、活动 `currentParticipants=2`、无超卖；
  - ② 取消后重报：`cancel` 后 `add` 验证复用原报名记录 id（行数不增）；
  - ③ 签到并发：同一报名同一动态码并发 `POST /activityCheckIn/do` → 恰 1 次成功、其余 `40316`（动态码脱敏）；
  - ④ 补签重复 `40316`；
  - ⑤ 学分重复发放：`POST /studentCredit/grant` 两次，第二次 `success=0/skip=N`；
  - ⑥ 通知 `userIds` 重复+无效 id 去重后写入条数正确。
- [x] T-F5-08 边界契约：
  - H5 报名/学分两导出下载并校验 PK 魔数 + xlsx 可解析（记录文件名/字节数/解析摘要）；
  - MP 模拟器导出 `USER_DATA_PATH` 落盘 + `openDocument` 调用链回归；
  - `/file/upload`：登录 multipart `biz=user_avatar` → `50000`；匿名 `40100`；非法 biz `40000`；
  - 评价 `images` 三形态探针（`""` / URL 字符串 / 数组）→ `target/fx-http/F5-T08-feedback-images.txt`，核对 `ActivityFeedback.images` 生成类型与落库值，不新增 UI；
  - 导出 10000 上限不造数，记录为边界项；
  - 汇总 `target/fx-http/F5-T08-boundary.txt`。

### T6 双端全量页面冒烟

- [x] 启动 H5 dev server（`caspUniapp` 下 `npm run dev:h5`，5173）与 headless Chrome CDP（9222，临时 profile）；启动 MP dev（`npm run dev:mp-weixin`）+ 微信开发者工具模拟器 automator（9420，临时工作目录用完删除）。
- [x] T-F5-04 H5 全量 23 页冒烟（`target/fx-http/F5-T04-h5-*.txt`）：
  - 主包 11 页：activity（首页列表/筛选）、activity-detail（报名/取消/评价聚合）、my-signups、checkin、feedback、credit、notification、mine、index（F0 探针）、login、wx-login（H5 提示/降级）；
  - 管理端 12 页：工作台/看板/活动管理/活动表单/活动审核/报名名单/签到管理/学分管理/通知群发/审计日志/用户管理/分类管理；
  - 四身份（匿名/学生/发起人/admin）关键页面快照、loading/空态/错误态、关键按钮点击与 toast；导出下载落地校验。
- [x] T-F5-05 MP 模拟器全量 23 页冒烟（`target/fx-http/F5-T05-mp-*.txt`、截图 `F5-mp-*.png`）：页面 path/快照/截图/关键交互；导出 `USER_DATA_PATH` 落盘 + `openDocument` 调用链；真机项标注边界。
- [x] 双端矩阵写入 `F5-T03-http-matrix.csv` 的 `h5`/`mp-weixin` 列（`PASS`/`BOUNDARY`/`N/A` + 证据文件），并产出 `F5-T07-regress.txt` 汇总分端结果。

### T7 弱网/错误态/空态

- [x] T-F5-06 H5（`target/fx-http/F5-T06-state-h5.txt`）：CDP 离线/请求失败验证关键列表与表单错误提示且不白屏，恢复后重试；清/失效 token 验证 40100 跳登录；空关键字/无数据筛选空态。
- [x] T-F5-06 MP（`target/fx-http/F5-T06-state-mp.txt`）：失效 token 40100、空数据/空筛选空态、学生进 admin 页 40101 拦截；MP 真实弱网不伪造，记录模拟器边界（DV-F5）。

### T8 缺陷闭环

- [x] T-F5-09：汇总 `target/fx-http/F5-T09-defects.md`（编号/级别 P0/P1/P2/现象/证据/根因/处理/回归）：前端 P0/P1 做最小修复并登记 DV-F5，重跑 `type-check` + 双端 build + 定向回归；后端缺陷（含已观察的 `/user/list/page/vo`、`/user/get/vo`、`/notification/send` 空内容、非法分类 `40400`）只记录不复改；无 P0/P1 遗留。

### T9 构建与静态回归

- [x] `cd caspUniapp && npm run type-check` → EXIT=0，0 error（`target/fx-http/F5-T10-type-check.log`）。
- [x] `npm run build:h5` → EXIT=0（`target/fx-http/F5-T10-build-h5.log`），记录产物文件数/字节数。
- [x] `npm run build:mp-weixin` → EXIT=0（`target/fx-http/F5-T10-build-mp.log`），确认 `pages-admin` 12 页进入产物。
- [x] 静态扫描到 `F5-T10-scan.txt`：`process.env` 0；`document.cookie`/`JSESSIONID` 0；`uni.request(` 仅 `http.ts`；`uni.uploadFile(` 仅 `file.ts`；生成物运行时 0；受保护文件 `git diff --stat` 为空（`F5-T10-protected-diff.txt`）。
- [x] generated SHA256 与 F1 基线一致（`F5-T10-generated-sha.txt`，差异 0）。
- [x] F0–F4 关键页面回归不回退（`F5-T10-regress.txt`）。

### T10 清理与对账

- [x] 停自建 jar（确认 8101 FREE）、H5 dev server（5173）、headless Chrome（9222）、MP automator/开发工具（9420/12086）；确认 MySQL 3306 / Redis 6379 存活。
- [x] fx5 数据逻辑删除（`F5-T11-cleanup.txt`）：按 `activity_sign_up` → `activity_check_in` → `student_credit_record` → `activity_feedback` → `notification` → `activity` → `activity_category` → `user` 顺序，先 SELECT 计数 → 带 fx5 前缀/主键条件 `UPDATE ... SET deleteTime=NOW()` → 记录影响行数 → 残留扫描 0；零 DDL、零物理 DELETE/TRUNCATE。
- [x] Redis 显式 DEL fx5 token/签到码/wx 会话键（禁止 FLUSHDB），记录 DBSIZE 前后值（`F5-T11-redis.txt`）。
- [x] DB 对账到 `F5-T11-reconcile.txt`：活跃计数回基线 user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426；`operation_log` 只增（记录入口 692 与终态）；保留账号 id=1/2/4/5 与种子数据未触碰。
- [x] 凭据复扫到 `F5-T11-cred-scan.txt`：扫描 `target/fx-http/F5-*` 与 `caspUniapp/**`（排除 node_modules/dist/unpackage）中口令/token/BCrypt 前缀/手机号/签到码明文 0 命中；删除含凭据临时文件/运行期日志；`F5-T11-env-final.txt` 记录端口/进程/git 终态（未 commit）。

### T11 收尾文档

- [x] 写同前缀 `F5-smoke-regression-11-13-08-build.md`（§0 门禁结论表、§1 交付物、§2 构建与测试、§3 取证环境与夹具、§4 T-F5 结果、§5 独立验算、§6 一致性与对账、§7 清理记录、§8 合规检索、§9 偏差 DV-F5 与边界、§10 对 F6 交接、§11 证据索引）。
- [x] 勾选本文件全部复选框（受控偏离在原行追加标注，不删改原条目）。
- [x] 回写根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) 至 **v3.8**（表头 / §2.1+§2.2 / §2.3 / §2.4 / §3+§7 / §4 F5 / §8 下一阶段 / §9 变更记录）。
- [x] 回写《前端开发文档》F5 口径（联调与回归结论、条件边界、后端观察项）。
- [x] 中文汇报：三件套 `computer://` 链接 + 门禁结论 + 关键 DV/遗留 + 环境终态 + F6 一句话入口。
