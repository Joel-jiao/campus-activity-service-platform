# F4 发起人/管理端 · 门禁 G-F4 · 实施记录（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **F4**（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.6 §4 F4、§3.3-8、§3.4、§6.2、附录 A） |
| 主题前缀 | `F4-admin-portal-10-24-05` |
| 落盘目录 | `doc/2026-12-22/` |
| 完成日期 | 2026-12-22 |
| 依据 | [F4 plan](./F4-admin-portal-10-24-05-plan.md)（D-0～D-10 已批准）· [F4 task](./F4-admin-portal-10-24-05-task.md) |
| 结论 | **G-F4 条件通过**：G-F4-1/2/4/5/6 **达成**；G-F4-3 **条件达成**（H5 下载+xlsx 解析达标；MP 模拟器 `writeFileSync` 落盘 + `openDocument` 调用链/回调达标；真机 `openDocument` 打开按 D-2 顺延 F6 §6.3，不冒充真机通过） |
| 环境终态 | 8101/5173/9222/9420/12086 已释放；MySQL 3306（PID 9140）/ Redis 6379（PID 20964）存活；Redis DB2 DBSIZE=0；HEAD `98bf277` 未 commit；jar 未重打包（136,032,159 B，2026-12-18 14:04） |

---

## 0. 门禁结论表（G-F4-1～6）

| 编号 | 判据 | 结论 | 关键证据 |
| --- | --- | --- | --- |
| **G-F4-1** | 管理员/发起人正向通过（管理端全量能力，H5 + MP 模拟器各跑通一轮） | **达成** | `F4-T04-activity-{h5,mp,http}.txt`、`F4-T05-category-{h5,mp,http}.txt`、`F4-T06-signup-{h5,mp,http}.txt`、`F4-T07-checkin-{h5,mp}.txt`、`F4-T08-credit-{h5,mp,http}.txt`、`F4-T09-notify-{h5,mp,http}.txt`、`F4-T10-{dashboard,audit}-{h5,mp}.txt`、`F4-T11-user-{h5,mp,http}.txt`、`F4-mp-*.png` |
| **G-F4-2** | 非管理员 `40101` 且入口隐藏；属主端点 `40310`；匿名 `40100` | **达成** | `F4-T03-perm-http.txt`（admin 专属 16 项 40101、匿名 40100、属主 40310 对照）、`F4-T03-perm-h5.txt`、`F4-T03-perm-mp.txt`（admin 工作台 8 菜单 vs user 1 菜单；user 直入 admin 页被 `requireRole('admin')` 拦截并 toast「无权限」返回工作台） |
| **G-F4-3** | 导出分端达标：H5 下载并可解析 xlsx；MP `writeFile` 落盘 + `openDocument` 调用链；真机项按 D-2 条件并入 F6 | **条件达成** | H5：`F4-T06-export-h5.txt`（`activity-sign-up-804.xlsx` 3,977 B、PK 魔数、9 entries、表头/学号姓名可解析）、`F4-T08-export-h5.txt`（`student-credit-20261222104617.xlsx` 3,862 B、PK、9 entries）；MP：`F4-T06-export-mp.txt`/`F4-T09-mp-export.txt`（`USER_DATA_PATH` 落盘 `activity-sign-up-804.xlsx`、`student-credit-*.xlsx` 存在；mock 验证 `openDocument({fileType:'xlsx',showMenu:true})` 成功/失败回调与 toast）；**真机 `openDocument` 打开未执行，顺延 F6 §6.3**（DV-F4-05） |
| **G-F4-4** | 审计列表可用：多条件筛选/分页/展开详情；`pageSize>100`/`start>end` 40000；学生 40101 | **达成** | `F4-T10-dashboard-audit-http.txt`（overview 4 字段、trend 7/30 与 0/31/abc 40000、审计 module 筛选、pageSize=101 40000、start>end 40000、学生 40101）、`F4-T10-audit-{h5,mp}.txt` |
| **G-F4-5** | type-check 0 error；双端 build EXIT=0；静态扫描/生成物未改；F0–F3 回归不回退 | **达成** | `F4-T12-type-check.log`（EXIT=0）、`F4-T12-build-h5.log`（66 文件 / 433,742 B）、`F4-T12-build-mp.log`（125 文件 / 225,175 B，分包 12 页）、`F4-T12-scan.txt`（process.env 0 / cookie 0 / 越界请求 0 / 生成物运行时 0）、`F4-T12-generated-sha.txt`（104 文件 / 43,628 B / 差异 0）、`F4-T12-regress-{h5,mp}.txt` |
| **G-F4-6** | 数据与环境清理：8101 FREE、MySQL/Redis 存活、DB 回基线、fx4 残留 0、Redis 显式 DEL、凭据复扫 0、未 commit | **达成** | `F4-T13-cleanup.txt`、`F4-T13-reconcile.txt`、`F4-T13-redis-cleanup.txt`、`F4-T13-cred-scan.txt`（0 命中）、`F4-T13-env-final.txt` |

> 未达成项：无（G-F4-3 的 MP 真机项按用户批准的 D-2 条件口径顺延 F6，已在结论与 DV-F4-05 如实标注）。

---

## 1. 交付物清单

### 1.1 新增前端文件

| 文件 | 说明 |
| --- | --- |
| `caspUniapp/src/utils/export.ts` | 分端导出落盘：`resolveExportFileName`（解析 `Content-Disposition` ASCII `filename`、清洗 `/\:*?"<>|` 与空白）+ `saveExportFile`（`#ifdef H5` Blob + `URL.createObjectURL` + `a.download` + 延迟 1500ms revoke；`#ifdef MP-WEIXIN` `wx.getFileSystemManager().writeFileSync(USER_DATA_PATH/...)` + `wx.openDocument({filePath,fileType:'xlsx',showMenu:true,success,fail})` Promise） |
| `caspUniapp/src/components/DateTimePicker.vue` | date + time picker 组合，输出 `yyyy-MM-dd HH:mm:ss`（补 `:00` 秒），支持空值与清除、禁用态 |
| `caspUniapp/src/pages-admin/index/index.vue` | 工作台：`requireLogin()`；admin 8 菜单、普通用户仅「我发起的活动」；返回个人中心 |
| `caspUniapp/src/pages-admin/dashboard/index.vue` | 看板：overview 4 卡 + 7/14/30 天纯 view 双系列柱状条 |
| `caspUniapp/src/pages-admin/activity-manage/index.vue` | 活动管理：admin 实体分页 / 发起人 VO 分页、筛选、统计卡、取消/删除/重算/审核入口/关联入口 |
| `caspUniapp/src/pages-admin/activity-form/index.vue` | 活动新增/编辑：字段校验、DateTimePicker、status∈{2,3,5} 锁定 7 受限字段、status=4 重审提示 |
| `caspUniapp/src/pages-admin/activity-audit/index.vue` | 活动审核：待审核/已驳回/全部切换、通过、驳回 remark 必填≤500 |
| `caspUniapp/src/pages-admin/signup-manage/index.vue` | 报名名单：activityId 必填空态、分页筛选、通过/驳回、分端导出 |
| `caspUniapp/src/pages-admin/checkin-manage/index.vue` | 签到管理：动态码展示/刷新（证据脱敏）、补签 type=4、记录分页、作废 |
| `caspUniapp/src/pages-admin/credit-manage/index.vue` | 学分管理：发放区（query 预填可编辑）+ 管理记录/导出区（仅 admin 渲染） |
| `caspUniapp/src/pages-admin/notification-send/index.vue` | 通知群发：接收人分隔去重校验 1~200、标题/内容/类型、提交前确认、实际条数 toast |
| `caspUniapp/src/pages-admin/operation-log/index.vue` | 审计日志：多条件筛选 + 分页 + 行展开详情（默认不传排序） |
| `caspUniapp/src/pages-admin/user-manage/index.vue` | 用户管理：仅 VO 端点、新增/编辑/封禁解封/重置口令/删除、保留账号 id=1/2/4/5 禁用写操作、admin 禁封禁 |
| `caspUniapp/src/pages-admin/category-manage/index.vue` | 分类管理：分页/新增/编辑/删除，40321/编码重复 40000 toast |

### 1.2 修改文件

| 文件 | 变更 |
| --- | --- |
| `caspUniapp/src/pages.json` | 追加 `subPackages: [{ root: "pages-admin", pages: [12 页] }]`；主包 11 页与 tabBar 4 项不变 |
| `caspUniapp/src/pages/mine/index.vue` | 追加「管理工作台/发起人工作台」入口（登录可见，跳 `/pages-admin/index/index`），既有逻辑不动 |
| `caspUniapp/src/utils/format.ts` | 仅追加：`userRoleText`/`notifyTypeText`/`creditTypeText`/`operationTypeText`/`checkInStatusText`/`checkInTypeText`/`formatRemaining`/`signUpStatusText`/`isBlank`/`combineDateTime`/`showTip`/`stripEmptyParams` |
| `caspUniapp/src/env.d.ts` | 追加最小 `declare const wx`（仅 MP 导出分支，DV-F4-07） |

> 受保护文件零改动：`src/api/**`（含 `generated/`、`http.ts`、`token.ts`、`base-url.ts`、`modules/*`）、`stores/user.ts`、`utils/auth.ts`、`utils/notify.ts`、`App.vue`、`pages/login/index.vue`、`pages/wx-login/index.vue`、`pages/index/index.vue`（`git diff --stat` 为空）。

### 1.3 文档与证据

- 三件套：`doc/2026-12-22/F4-admin-portal-10-24-05-{plan,task,build}.md`
- 证据：`target/fx-http/F4-*`（含 H5/MP/HTTP 摘要、2 个 xlsx 下载校验件、MP 截图 27 张、构建日志、清理对账 5 件）
- 回写：根 `plan.md` v3.6→v3.7；`doc/2026-12-18/前端开发文档.md` 新增 §4.7 管理端口径

---

## 2. 构建与测试

| 检查 | 命令/方式 | 结果 | 日志 |
| --- | --- | --- | --- |
| TS 类型检查 | `npm run type-check`（vue-tsc --noEmit） | EXIT=0，0 error | `F4-T12-type-check.log`（新增工具阶段另有 `F4-T02-type-check.log`） |
| H5 构建 | `npm run build:h5` | EXIT=0，`dist/build/h5` 66 文件 / 433,742 B | `F4-T12-build-h5.log` |
| MP 构建 | `npm run build:mp-weixin` | EXIT=0，`dist/build/mp-weixin` 125 文件 / 225,175 B，`pages-admin` 12 页进入产物 | `F4-T12-build-mp.log` |
| 静态扫描 | `src/**` 扫描 | `process.env` 0；`document.cookie`/JSESSION 常量 0；`uni.request(` 仅 `api/http.ts` 2 处；`uni.uploadFile(` 仅 `modules/file.ts` 1 处；生成物运行时关键字 0；页面/模块仅 `import type` 生成模型 | `F4-T12-scan.txt` |
| 生成物校验 | 与 F1 `F1-T06-artifacts-sha.txt` 逐文件比对 | 104 文件 / 43,628 B / 差异 0（聚合 SHA256 `67C72A13…E073`） | `F4-T12-generated-sha.txt` |
| F0–F3 回归 | H5 + MP 自动化快照 | F0 探针页 5 按钮、F2 登录/登出/守卫、F3 tabBar 4 项 + 7 业务页（活动列表/详情/我的报名/签到/评价/学分/通知）均正常渲染无回归 | `F4-T12-regress-{h5,mp}.txt`、`F4-T12-regress.txt` |

> 回归过程中发现路由记录笔误（`pages/index/index` 为 F0 探针页，`pages/activity/index` 为 F3 首页），已在 `F4-T12-regress.txt` 追加 `[T12-fix2]` 复验记录，未改任何受保护页面。

---

## 3. 取证环境与夹具

### 3.1 环境

- 后端：现存 jar `target/springboot-init-0.0.1-SNAPSHOT.jar`（136,032,159 B，2026-12-18 14:04）默认 profile 启动，端口 8101；**未重打包、未执行 mvn clean**。
- 前端：`caspUniapp` 下 `npm run dev:h5`（H5 dev server 5173，headless Chrome CDP 9222 自动化）与 `npm run dev:mp-weixin`（微信开发者工具模拟器，automator 9420）。
- 数据：MySQL 8.0.46 3306（`mysql --login-path=casp --default-character-set=utf8mb4 casp_db`）；Redis 6379 DB2（`redis-cli -n 2`）。
- 凭据：fx4 夹具账号口令仅内存/页面输入；临时凭据文件位于系统 Temp，T10 已删除；证据仅记录账号 id/账号名/token 存在性与长度，签到码脱敏为 `<CODE>`。

### 3.2 fx4 夹具（`F4-T02-fixtures.txt`）

| 类型 | 夹具 |
| --- | --- |
| 账号 | id=2084 `fx4adm1222`（admin）、2085 `fx4org1222`（user/发起人）、2086 `fx4stu1222`、2087 `fx4stu2222`；API 新增目标 2088 `fx4u1222`；临时删除目标 2089 `fx4uhttp1222`；调试 2083 已逻辑删除。SQL INSERT 初始密文 `MD5(yupi+口令)`，登录后自动升级 BCrypt（口令明文不入证据） |
| 分类 | id=47 `FX4测试分类` / `fx4_cat_1222` / sort=99 / status=1（API add）；临时 48/49 已逻辑删除 |
| 活动 | id=802–817 `[FX4]` 前缀，覆盖待审核 0 / 已通过 1 / 进行中 2 / 已结束 3 / 已驳回 4 / 已取消 5；其中 809–811、816 等为 UI/HTTP 流程临时活动（已逻辑删除） |
| 报名 | id=1877（804/stu1，补签后 status=3）、1878（804/stu2）、1879/1880（805/stu1、stu2，status=0 待审核）；UI 流程另产生并清理若干 |
| 签到 | 804/stu1、804/stu2（补签 status=3、作废后 status=4） |
| 学分 | id=352（804/stu1，second_class 0.5） |
| 通知 | 群发/报名/审核/补签/学分自动通知，接收人均为 fx4 账号 |
| SQL 退化 | 活动状态/时间窗夹具（806 进行中、807 已结束）、账号初始密文、部分报名状态调整；均先 SELECT 计数、带 fx4/主键条件、阶段末逻辑删除（DV-F4-01） |

---

## 4. T-F4 执行结果

| 编号 | 执行结果 | 关键记录 |
| --- | --- | --- |
| T-F4-00 | **PASS** | 基线 `F4-T00-baseline.txt`：HEAD `98bf277`、status 82 行、8101 未监听、MySQL/Redis 存活、jar 136,032,159 B、src 144 文件、DB 活跃 user=4/activity=2/category=5/signup=0/checkin=0/credit=0/feedback=0/notification=426/operation_log=527、Redis DBSIZE 0、fx-http 152 文件 |
| T-F4-01 | **PASS** | `F4-T01-scan.txt`、`F4-T01-generated-sha.txt`（差异 0） |
| T-F4-02 | **PASS** | 夹具见 §3.2；`F4-T02-type-check.log` 0 error |
| T-F4-03 | **PASS** | H5：admin 8 菜单 / user 1 菜单、user 直入 dashboard/user-manage/operation-log/notification-send/category-manage/activity-audit 均 toast「无权限」并回工作台；MP 同样 8/1 菜单与拦截；HTTP：admin 专属 16 项学生 token 全部 `40101`，匿名 `40100`，属主端点学生 `40310`；`/user/list/page/vo` 缺 `@AuthCheck` 实测记录见 DV-F4-03 |
| T-F4-04 | **PASS** | 活动 add/edit/cancel/delete/audit/recount/statistics/my list/admin list 全通过；40311（重复取消、进行中编辑受限字段、待审报名删除）、40000（空标题/时间关系/学分超限/报名窗口）、40310 均符合；H5 表单校验（showTip 文案）、锁定、审核通过/驳回、MP 截图 6 张；非法 categoryId 返回 `40400`（后端行为，见 DV-F4-08） |
| T-F4-05 | **PASS** | 分类列表/筛选/新增/编辑/删除通过；重复编码 `40000`、被引用删除 `40321`、学生 `40101`；H5/MP 弹窗与刷新正常 |
| T-F4-06 | **PASS** | 名单分页/状态筛选、审核通过/驳回、remark 超 500 `40000`、非待审 `40315`、非属主 `40310`；H5 导出下载 `activity-sign-up-804.xlsx`（3,977 B，PK，9 entries，表头/学号姓名可解析）；MP `USER_DATA_PATH` 落盘 + `openDocument` 调用链（成功/失败回调） |
| T-F4-07 | **PASS** | 动态码获取（长度 6，过期时间显示，证据脱敏）、补签成功/重复 `40316`/type 非 4 `40000`、记录分页筛选、作废成功/重复 `40315`、缺活动 `40400`、缺 activityId 空态；H5/MP 均覆盖 |
| T-F4-08 | **PASS** | 发放成功（1 条）、重复发放 skip、非法类型 `40000`、三位小数 `40000`、不存在活动 `40400`、非属主 `40310`；管理列表筛选；学生列表/导出 `40101`；H5 学分导出 `student-credit-20261222104617.xlsx`（3,862 B，PK，9 entries）；MP 落盘 `student-credit-*.xlsx` |
| T-F4-09 | **PASS** | 去重+无效 userId 跳过返回 1；空接收人/非法类型/201 人/空标题 `40000`；学生 `40101`；空内容后端 `code=0` 观察项（前端必填/长度预校验拦截，DV-F4-04）；H5/MP 页面校验与 toast 正常 |
| T-F4-10 | **PASS** | overview 4 字段、trend 7/30 与 0/31/abc `40000`；审计 module 筛选、pageSize 101 `40000`、start>end `40000`、学生 `40101`；H5/MP 筛选、分页、展开详情正常；H5 30 天 picker 未实际点击（HTTP days=30 已覆盖，DV-F4-06） |
| T-F4-11 | **PASS** | 仅 VO 端点（字段无 `userPassword`）；新增/编辑/封禁/解封/重置口令（<8 位 `40000`）/删除/分页（pageSize 21 `40000`）；保留账号按钮禁用；学生实体端点/写操作全部 `40101`；H5/MP 流程正常 |
| T-F4-12 | **PASS** | 见 §2；H5+MP 回归见 `F4-T12-regress-{h5,mp}.txt` |
| T-F4-13 | **PASS** | 见 §6、§7 |

---

## 5. 独立验算

| 项 | 复核命令/依据 | 结果 |
| --- | --- | --- |
| 构建产物 | `ls target/fx-http/F4-T12-build-*.log` + 日志 | H5 66 文件/433,742 B；MP 125 文件/225,175 B；`dist/build/mp-weixin/pages-admin` 12 页 |
| 类型检查 | `tail F4-T12-type-check.log` | `vue-tsc --noEmit` EXIT=0，无 error |
| 生成物未改 | 逐文件 SHA256 对比 F1 清单 | 104/104 一致，差异 0，总字节 43,628 |
| 受保护文件 | `git diff --stat -- src/api src/stores/user.ts src/utils/auth.ts src/utils/notify.ts src/App.vue src/pages/{login,wx-login,index}` | 输出为空（EXIT=0） |
| 数据库终态 | MySQL `SELECT COUNT(*) ... WHERE deleteTime IS NULL` | user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；operation_log 527→692（只增） |
| 保留账号/种子 | `id IN (1,2,4,5)` 与种子活动/分类查询 | id=1 admin、id=2/4/5 user，deleteTime 均 NULL；种子活动 id=1/2、种子分类 id=1–5 未触碰 |
| Redis | `redis-cli -n 2 DBSIZE` | 清理前 26（22 token + 4 wx session）→ 逐键 DEL 26 → 0 |
| 凭据复扫 | 扫描 `target/fx-http/F4-*` + `caspUniapp/**`（排除 node_modules/dist/unpackage） | 口令/token/BCrypt 前缀/loginToken 字段/手机号正则/session 常量命中均 0（PASS） |
| 环境终态 | 端口 + 进程 + git | 8101/5173/9222/9420/12086 全部释放；3306/6379 存活；HEAD `98bf277`；未 commit；temp 凭据文件已删除 |

---

## 6. 一致性与对账

- **夹具残留**：fx4 活跃残留扫描 8 张表均为 0（`F4-T13-cleanup.txt`）；物理行保留（用户 9、活动 16、分类 3），仅逻辑删除。
- **DB 对账**：与 F3 终态基线一致（`F4-T13-reconcile.txt`）；`operation_log` 入口 527 → 终态 692，符合「只增」红线（DV-F4-01 夹具与全流程 API 调用产生）。
- **Redis 对账**：DB2 清理前 DBSIZE=26，全部为 fx4 会话/令牌键；逐键显式 `DEL` 26 个，禁止 `FLUSHDB`；清理后 DBSIZE=0。
- **证据与实现一致**：H5 下载文件名与 `Content-Disposition` ASCII `filename` 一致（`activity-sign-up-804.xlsx`、`student-credit-20261222104617.xlsx`）；MP 落盘文件名一致；导出 xlsx 已校验 PK 魔数与可解析内容。
- **文档一致**：plan D-0～D-10 与 task 条目全部落地；受保护文件零改动；未重跑 `gen:api`；未引入任何新依赖。

---

## 7. 清理记录

1. **服务停止**：停止 jar（8101）、H5 dev server（5173）、headless Chrome（9222）、MP automator/开发工具 CLI（9420/12086）；`netstat` 复核 5 个端口均无 LISTENING；MySQL 3306 与 Redis 6379 保持存活。
2. **fx4 逻辑删除**（`F4-T13-cleanup.txt`）：按 `activity_sign_up`(4)→`activity_check_in`(2)→`student_credit_record`(1)→`activity_feedback`(0)→`notification`(22)→`activity`(12)→`activity_category`(1)→`user`(6) 顺序，先 SELECT 计数，再带 fx4 前缀/主键条件 `UPDATE ... SET deleteTime=NOW()`；残留扫描全 0；**零 DDL、零物理 DELETE/TRUNCATE、未执行 `sql/create_table.sql`**。
3. **Redis 清理**（`F4-T13-redis-cleanup.txt`）：DB2 26 键逐键 `DEL`，DBSIZE 26→0；键名未写入证据。
4. **凭据与临时文件**：删除系统 Temp 下 `fx4_*`（凭据/令牌/夹具清单）、`f4_*`（自动化脚本/日志）、`f4mpwork`/`f4chrome`/`f4downloads` 目录；`F4-app.log` 因含运行期 BCrypt 密文/手机号日志已删除（DV-F4-09）；复扫 0 命中（`F4-T13-cred-scan.txt`）。
5. **未提交**：`git log --oneline -1` 仍为 `98bf277 项目初始上传`；`git status` 仅工作区改动，无 commit。

---

## 8. 合规检索

| 红线 | 核对结果 |
| --- | --- |
| 零 DDL | 未执行任何 DDL；未执行 `sql/create_table.sql`；仅 SELECT / UPDATE deleteTime |
| 零物理删除 | 未执行 DELETE/TRUNCATE；所有 fx4 数据逻辑删除，物理行保留 |
| 不停服务 | MySQL 3306 / Redis 6379 全程存活（PID 9140 / 20964 终态仍在） |
| 不泄露凭据 | 证据无口令/token/手机号/签到码明文；临时凭据文件已删；复扫 0；`F4-app.log` 已删 |
| 不提交 | 未执行 `git commit` |
| 保留账号 | id=1/2/4/5 未修改（对账文件记录其账号/角色/deleteTime=NULL）；前端对保留账号禁用写操作 |
| 审计只增 | `operation_log` 527→692，仅追加 |
| 范围控制 | 后端零改动、jar 未重打包、未重跑 gen:api、generated 未改、无新依赖、未改受保护前端文件 |

---

## 9. 偏差（DV-F4）与边界观察

| 编号 | 现象/证据 | 根因与处理 | 回归/边界 |
| --- | --- | --- | --- |
| **DV-F4-01** | 部分夹具无法纯 API 构造（活动进行中/已结束状态、账号初始密文、部分报名状态） | 按 D-0 预授权退化为 SQL 夹具：先 SELECT 计数 → 带 fx4/主键条件 INSERT/UPDATE → 阶段末逻辑删除并记录影响行数；未触碰保留账号/种子数据 | 清理对账通过；物理行保留 |
| **DV-F4-02** | 前端校验错误曾显示「请求失败」；H5 导出偶发下载取消；`notify.ts` 受保护不可改 | 在 `format.ts` 新增 `showTip(message)` 供 pages-admin 校验使用；`export.ts` 的 H5 `revokeObjectURL` 延迟 1500ms；`notify.ts` 保持零改动 | type-check/build/回归通过；受保护文件 diff 为空；证据 `F4-T12-regress.txt` 已更正 |
| **DV-F4-03** | `/user/list/page/vo` 与 `/user/get/vo` 后端缺 `@AuthCheck`（学生 token 实测可读 VO，不返回口令字段） | 后端现状不在 F4 修复；前端用户管理页 `requireRole('admin')` 守卫 + 仅用 VO 端点 + 禁用实体端点；G-F4-2 的 40101 证据改用受保护端点（dashboard/operationLog/user/list/page/user/add/notification/send 等） | 登记后端观察项；后端安全加固另立评审 |
| **DV-F4-04** | `/notification/send` 空 `content` 后端返回 `code=0`（写入 1 条） | 前端 `notification-send` 已做内容必填/≤1024 预校验并拦截（H5 实测 201 人/257 标题/1025 内容拦截）；后端校验缺失仅记录 | 后续可另立后端评审补校验 |
| **DV-F4-05** | MP 模拟器同文件名重复导出出现 `writeFileSync:fail EBUSY`（上一份文件仍被 openDocument 占用）；真机 `openDocument` 未执行 | 导出写失败按 `showTip` 明确报错（不静默）；使用不同活动文件名验证落盘 + mock 验证 openDocument 成功/失败回调与 toast；真机打开按 D-2 并入 F6 §6.3 | G-F4-3 条件达成；真机项不冒充通过 |
| **DV-F4-06** | H5 看板 30 天切换因 uni picker-view 自定义控件自动化受限未实际点击 | 页面已提供 7/14/30 选项；HTTP `days=30` 与 `days=7` 返回正确、`0/31/abc` 返回 40000；H5/MP 看板默认渲染与切换 7/14 已验证 | 30 天 UI 点击作为自动化边界记录，不阻塞 |
| **DV-F4-07** | `vue-tsc` 缺 `wx` 全局类型 | `src/env.d.ts` 追加最小 `declare const wx`，仅用于 `#ifdef MP-WEIXIN` 导出分支；H5 构建不受影响 | type-check 0 error；双端 build EXIT=0 |
| **DV-F4-08** | T04 非法 `categoryId=999999` 后端返回 `40400 活动分类不存在`，plan 期望 `40000` | 后端既有行为，前端 toast 后端 message 正常；不修改后端，记录期望差异 | 不影响页面功能与门禁 |
| **DV-F4-09** | 后端运行日志 `F4-app.log` 含运行期 BCrypt 密文与手机号日志 | 按不泄露凭据红线删除该日志，不纳入证据；凭据复扫 0 命中 | 证据目录仅保留脱敏摘要 |
| **DV-F4-10** | T12 回归脚本曾将 `pages/index/index` 误记为 F3 首页 | 复验确认为 F0 探针页，F3 首页为 `pages/activity/index`，已在 `F4-T12-regress.txt` 追加 `[T12-fix2]` 修正记录 | 页面代码未改动，回归结论不变 |

**遗留边界（非 F4 缺陷，顺延 F5/F6）**：MP 真机 `openDocument` 打开（F6 §6.3）；COS 上传正向/封面与评价图（F6）；appid/合法域名/隐私协议/真实 wx code/getPhoneNumber（F6）；`/user/list/page/vo` 与 `/user/get/vo` 后端权限缺陷（另立后端评审）；`/notification/send` 空内容后端校验（另立评审）；评价 `images` 格式（F5/契约确认）；DV-FE-01 导出 POST（保持 OPEN）。

---

## 10. 对 F5（联调与回归）交接

1. **可直接复用的资产**：`src/pages-admin/` 12 页分包、`src/components/DateTimePicker.vue`、`src/utils/export.ts`（H5/MP 条件编译）、`src/utils/format.ts` 管理端映射与 `showTip`；`pages.json` 分包配置与 mine 管理台入口；F1 的 65 端点模块封装未改。
2. **权限口径**：admin 专属页 `requireRole('admin')` + 工作台菜单隐藏；属主端点由后端 `40310` 兜底；匿名 `40100`；`/user/list/page/vo`、`/user/get/vo` 缺 `@AuthCheck` 为后端观察项，不作为 40101 证据；用户管理只用 VO 端点。
3. **导出口径**：H5 Blob+a 下载并校验 xlsx 已通过；MP `writeFileSync` 落盘 + `openDocument` 调用链/回调已通过（模拟器+mock）；真机 `openDocument` 打开并入 F6 §6.3；DV-FE-01（导出 POST）保持 OPEN。
4. **F5 重点建议**：按 R9 65 端点矩阵做分端全量冒烟（管理端 12 页 + 学生端 7 页）、弱网/错误态/空态、报名与签到并发/幂等抽测、导出大列表（10000 上限）、审计筛选组合；沿用 `fx5` 前缀夹具与「API 造数优先 + SQL 退化 + 逻辑删除 + Redis 显式 DEL + 凭据复扫」范式。
5. **已知边界**：MP 真机导出打开、COS 正向、appid/合法域名/隐私协议、真实 wx code/getPhoneNumber、评价 images 格式、H5 30 天 picker 自动化与 toast 捕获能力可在 F5/F6 继续收敛。
6. **环境注意**：F4 终态 8101 已停、MySQL/Redis 存活、Redis DB2=0、DB 活跃计数回基线、operation_log 692（只增）、HEAD `98bf277` 未 commit；F5 启动 jar 时沿用现存 jar，不重打包、不执行 DDL/物理删除。

---

## 11. 证据索引（`target/fx-http/`）

| 类别 | 文件 |
| --- | --- |
| 基线/静态 | `F4-T00-baseline.txt`、`F4-T01-scan.txt`、`F4-T01-generated-sha.txt`、`F4-T02-type-check.log`、`F4-T02-fixtures.txt` |
| 权限 | `F4-T03-perm-http.txt`、`F4-T03-perm-h5.txt`、`F4-T03-perm-mp.txt` |
| 活动 | `F4-T04-activity-http.txt`、`F4-T04-activity-h5.txt`、`F4-T04-activity-mp.txt` |
| 分类 | `F4-T05-category-http.txt`、`F4-T05-category-h5.txt`、`F4-T05-category-mp.txt`、`F4-T05-signup-checkin-h5.txt`、`F4-T05-export-activity-sign-up-804.xlsx` |
| 报名/签到 | `F4-T06-signup-http.txt`、`F4-T06-signup-h5.txt`、`F4-T06-signup-mp.txt`、`F4-T06-export-h5.txt`、`F4-T06-export-mp.txt`、`F4-T07-checkin-h5.txt`、`F4-T07-checkin-mp.txt` |
| 学分/通知 | `F4-T08-credit-http.txt`、`F4-T08-credit-h5.txt`、`F4-T08-credit-mp.txt`、`F4-T08-export-h5.txt`、`F4-T08-export-mp.txt`、`F4-T06-export-student-credit-20261222104617.xlsx`、`F4-T09-notify-http.txt`、`F4-T09-notify-h5.txt`、`F4-T09-notify-mp.txt`、`F4-T09-mp-export.txt`、`F4-T09-mp-snapshots.txt` |
| 看板/审计/用户/分类综合 | `F4-T10-dashboard-audit-http.txt`、`F4-T10-dashboard-{h5,mp}.txt`、`F4-T10-audit-{h5,mp}.txt`、`F4-T11-user-http.txt`、`F4-T11-user-{h5,mp}.txt`、`F4-T07-dashboard-log-user-category-h5.txt` |
| 构建/回归 | `F4-T12-type-check.log`、`F4-T12-build-h5.log`、`F4-T12-build-mp.log`、`F4-T12-scan.txt`、`F4-T12-generated-sha.txt`、`F4-T12-regress.txt`、`F4-T12-regress-h5.txt`、`F4-T12-regress-mp.txt` |
| MP 截图 | `F4-mp-*.png`（工作台/看板/活动/表单/审核/报名/签到/学分/通知/审计/用户/分类/导出/回归） |
| 清理/对账 | `F4-T13-cleanup.txt`、`F4-T13-reconcile.txt`、`F4-T13-redis-cleanup.txt`、`F4-T13-cred-scan.txt`、`F4-T13-env-final.txt` |
