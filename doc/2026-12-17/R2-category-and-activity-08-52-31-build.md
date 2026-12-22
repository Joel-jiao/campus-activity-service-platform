# R2 分类与活动 · 执行记录（build）

| 项 | 内容 |
| --- | --- |
| 三件套前缀 | `R2-category-and-activity-08-52-31`（同目录 `-plan.md` / `-task.md` / 本文） |
| 执行时间 | 2026-12-17 09:25–09:45（GMT+8） |
| 环境 | JDK `corretto-1.8.0_514`（`JAVA_HOME` 显式指定）· Maven Wrapper 3.10.1 插件 · MySQL 8.0.46 `127.0.0.1:3306/casp_db` · Redis 便携版 `127.0.0.1:6379` database 2 · 应用端口 8101（context-path `/api`） |
| 执行方式 | PowerShell 包裹 `.\mvnw.cmd`（单引号防 Git Bash 展开）；Git Bash 执行 `curl`/`mysql`，请求体一律 UTF-8 文件 + `--data-binary @file` |
| 总结论 | **G3-1 ～ G3-6 全部达成，R2 门禁通过**；16 个新接口实测符合 plan §4 契约；未执行 `git commit` |

---

## 1. 门禁判定总览

| 门禁 | 判据（plan §1.2） | 结论 | 关键证据 |
| --- | --- | --- | --- |
| G3-1 | 学生建活动落 `status=0`、organizer 为登录人、`current=0` | **PASS** | 活动 id=5：`status=0, organizerId=4, organizerName=r2stu01, currentParticipants=0, version=0`（§5.1） |
| G3-2 | 审核通过 0→1 与审核三字段；驳回缺 remark→40000；驳回成功 0→4 | **PASS** | 40000 中文提示；驳回后 SQL `status=4/auditUserId=1/auditRemark/auditTime`；编辑回 0；通过后 `status=1`；notification id=1/2（§5.2） |
| G3-3 | Job 自动 1→2、2→3，重复扫描无副作用 | **PASS** | 日志 `09:33:00.009 1 -> 2 activityId=5`、`09:35:00.017 2 -> 3 activityId=5`；种子 id=1 在 `09:28:00` 被连续推进为旁证（§5.3） |
| G3-4 | 非 owner 四接口 40310；学生调 admin 接口 40101；匿名 40100 | **PASS** | edit/delete/cancel/statistics 均 `code=40310`；4 个 admin 接口 `40101`；2 个匿名接口 `40100`（§4 用例表） |
| G3-5 | 引用中分类删除→40321；无引用分类增删闭环（逻辑删除） | **PASS** | 删分类 id=1 → `40321 该分类下存在活动，无法删除`；r2cat02(id=8) 新增→删除→公开列表不可见；`deleteTime` 落库（§4/§6） |
| G3-6 | 固定四步全绿 + knife4j 新接口可见 + §7.4 残留 0 命中 | **PASS** | compile 0 error、`Tests run: 8, Failures: 0, Errors: 0, Skipped: 1`、jar 134,000,484 字节、7.633s 启动 0 ERROR、`/v2/api-docs` 31 个业务路径含本轮 16 个、两个新 tag（§2/§7） |

---

## 2. 固定四步构建（G3-6）

### 2.1 `mvnw clean compile` —— 首次 1 错，修复后通过

命令（Git Bash 内调 PowerShell）：

```bash
powershell.exe -NoProfile -Command '$env:JAVA_HOME="C:\Users\joel\.jdks\corretto-1.8.0_514"; .\mvnw.cmd -q clean compile 2>&1 | Select-Object -Last 80'
```

首次失败（仅 1 个编译错误）：

```
ActivityServiceImpl.java:[409,32] lambda 表达式引用的本地变量必须是最终变量或实际上的最终变量
```

根因：VO 批量装配中 `categoryNameMap` 先以 `Collections.emptyMap()` 初始化、再按分类 id 集合二次赋值，随后在 `records.forEach(vo -> ... categoryNameMap.get(...))` lambda 中被捕获，不满足 effectively final。

修复（无契约变化）：改为 `loadedCategoryNameMap` 承接二次赋值，再声明 `final Map<Long,String> categoryNameMap = loadedCategoryNameMap;` 供 lambda 捕获。重跑 **exit 0、0 error**。

### 2.2 `mvnw test` —— 8 项全绿，1 项按 R0 决定跳过

```
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 1.149 s - ActivityCategoryServiceTest
...
[INFO] Results:
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 1
[INFO] BUILD SUCCESS
[INFO] Total time:  41.744 s
```

- 既有基线 6 项（R1）无回归；跳过的 1 项仍为 `CosManagerTest`（R0 已 `@Disabled`，TD-04）。
- 新增 `ActivityCategoryServiceTest` 2 个用例：
  - `testAddDuplicateCodeThenCleanup`：插入 `r2ut<毫秒时间戳>` 分类（实测 id=6）→ 同 code 再新增断言 `BusinessException code=40000` → `finally removeById` 逻辑清理（SQL 实证 `UPDATE activity_category SET deleteTime=now() WHERE id=?`）。
  - `testDeleteReferencedCategoryRejected`：对种子分类 id=1 调 `deleteCategory(1L)`，断言 `code=40321`（只读，不产生数据变更）。

### 2.3 `mvnw -q -DskipTests package`

```
BUILD SUCCESS；target/springboot-init-0.0.1-SNAPSHOT.jar
Length = 134,000,484 字节；LastWriteTime = 2026-12-17 09:25:59
```

### 2.4 启动与接口文档

```bash
"C:/Users/joel/.jdks/corretto-1.8.0_514/bin/java.exe" -jar target/springboot-init-0.0.1-SNAPSHOT.jar
```

- `Tomcat started on port(s): 8101 (http) with context path '/api'`；`Started MainApplication in 7.633 seconds`。
- 全日志 `grep -c ERROR = 0`；无 `BeanCreationException` / `BindingException` / `Unknown column` / `APPLICATION FAILED TO START`。
- Springfox 文档端点为 **`/v2/api-docs`**（非 v3）：原始 `paths` 键 **33** 个，其中 `/api/` 与 `/api/setMenu` 为历史/根端点，**业务路径 31 个 = R1 基线 15 + 本轮 16**；本轮 16 个路径全部在册：
  - `/activityCategory/{list,list/page,add,update,delete}`（5）
  - `/activity/{add,edit,delete,cancel,statistics,get/vo,list/page/vo,my/list/page/vo,admin/list/page,audit,recount}`（11）
- 新 tags：`activity-category-controller`、`activity-controller`（另有 `file-controller`、`user-controller`、`wx-mp-controller`）。

---

## 3. 实际改动清单

### 3.1 新增主代码 20 个 + 测试 1 个（磁盘实测）

| 层 | 文件（`src/main/java/com/yupi/springbootinit/` 下） |
| --- | --- |
| 公共请求（2） | [IdRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/IdRequest.java)、[AuditRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/common/AuditRequest.java) |
| 分类 DTO（3） | `model/dto/category/`：[CategoryAddRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/category/CategoryAddRequest.java)、[CategoryUpdateRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/category/CategoryUpdateRequest.java)、[CategoryQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/category/CategoryQueryRequest.java) |
| 活动 DTO（3） | `model/dto/activity/`：[ActivityAddRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/activity/ActivityAddRequest.java)、[ActivityEditRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/activity/ActivityEditRequest.java)、[ActivityQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/activity/ActivityQueryRequest.java) |
| VO（3） | [ActivityCategoryVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/ActivityCategoryVO.java)、[ActivityVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/ActivityVO.java)、[ActivityStatisticsVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/ActivityStatisticsVO.java) |
| Service 接口（3） | [ActivityCategoryService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityCategoryService.java)、[ActivityService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityService.java)、[NotificationService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/NotificationService.java) |
| Service 实现（3） | [ActivityCategoryServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCategoryServiceImpl.java)、[ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java)、[NotificationServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java) |
| Controller（2） | [ActivityCategoryController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityCategoryController.java)、[ActivityController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityController.java) |
| 定时任务（1） | [ActivityStatusJob.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/ActivityStatusJob.java) |
| 测试（1） | [ActivityCategoryServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityCategoryServiceTest.java) |

> 计数说明：plan §6.1 标题写"主代码 21 个"系计数笔误——其表内 #1–#20 即上述 20 个主文件，#21 为测试文件；磁盘 Glob 实测与本清单一致。

### 3.2 修改文件（2 个主代码，合计 +27 行）

| 文件 | 改动 |
| --- | --- |
| [ActivityMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityMapper.java) | 新增 `int recountParticipants(@Param("activityId") Long activityId);`（+12 行，含注释）；`increase/decreaseParticipants` 签名未动 |
| [ActivityMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L32-L45) | 新增 `<update id="recountParticipants">`（+15 行）：子查询 `s.deleteTime IS NULL AND s.status IN (0,1,3)`，外层 `WHERE id=#{activityId} AND deleteTime IS NULL`，`updateTime=NOW()`；既有两条 SQL 未改 |

### 3.3 明确未改动（git 实测）

- `pom.xml` **不在** `git status` 修改列表：R2 零新依赖（B7）。
- 任何 Entity、`ErrorCode.java`、`MainApplication`、`CorsConfig`、`UserController/UserService` 均未改。
- `application*.yml` 虽在 `git status` 为 M，但 `git diff` 核实全部为 **R0/R1 既有改动**（`spring.session.store-type: none`、Redis database 2 连接、`casp.wx.*`），**R2 对 yml 零编辑**；Job cron 通过占位符 `${casp.activity.status-job-cron:0 * * * * *}` 取默认值（D-5 维持 TD-12 推迟 R9）。

---

## 4. 接口用例结果总表

执行账号：`admin/123456`（id=1，role=admin）、`r2stu01/r2stu12345`（注册 id=4）、`r2stu02/r2stu12345`（注册 id=5）。登录均经 `POST /user/login` 取响应体 `data.loginToken`（32 位），后续请求带 `X-Login-Token` 头。

### 4.1 分类用例（T-C01 ～ T-C05）

| 用例 | 请求 | 实测响应/结果 | 判定 |
| --- | --- | --- | --- |
| T-C01 | 匿名 `GET /activityCategory/list` | `code=0`，返回 5 条种子（id=1..5，sort 1..5，status=1），字段含 `createTime` | PASS |
| 覆盖 | admin `POST /activityCategory/list/page` `{current:1,pageSize:20}` | `code=0`，`total=5`，records 含 `deleteTime` 等实体字段 | PASS |
| T-C02a | admin add `r2cat01`（R2分类01，sort=21） | `{"code":0,"data":"7"}` | PASS |
| T-C02b | 同 code 再次 add | `{"code":40000,"message":"分类编码已存在"}`（预查拦截，非 50000；D-1） | PASS |
| 覆盖 | admin update id=7 改名「R2分类01改」 | `code=0,data=true`；分页查询名称与 `updateTime` 已更新，code/sort/status 不变 | PASS |
| T-C03 | admin delete `{id:1}`（被 2 个种子活动引用） | `{"code":40321,"message":"该分类下存在活动，无法删除"}` | PASS |
| T-C04a | admin add `r2cat02`（id=8）→ delete `{id:8}` | 均 `code=0`；公开 list 不再含该 code；SQL `deleteTime=2026-12-17 09:29:55` | PASS |
| T-C05a | 学生 `POST /activityCategory/add` | `40101 无权限`（`@AuthCheck` AOP） | PASS |
| T-C05b | 学生 `POST /activity/audit` | `40101 无权限` | PASS |
| T-C05c | 学生 `POST /activity/admin/list/page` | `40101 无权限` | PASS |
| T-C05d | 学生 `POST /activity/recount` | `40101 无权限` | PASS |
| T-C05e | 匿名 `POST /activityCategory/add` | `40100 未登录` | PASS |
| T-C05f | 匿名 `GET /activity/statistics?id=1` | `40100 未登录` | PASS |
| C-03 补充 | code=`bad code!`（空格/感叹号） | `40000 分类编码仅支持字母、数字、下划线与中划线` | PASS |
| C-03 补充 | categoryName=`"  "` | `40000 分类名称不能为空` | PASS |

### 4.2 活动用例（T-A01 ～ T-A12）

| 用例 | 场景 | 实测结果 | 判定 |
| --- | --- | --- | --- |
| T-A01 | stu01 创建主线活动（max=0 不限名额，start≈+80s） | `code=0,data="5"`；SQL 见 §5.1（G3-1） | PASS |
| T-A02a | stu02 编辑活动 5 | `40310 无权操作他人发起的活动`（鉴权先于状态/校验） | PASS |
| T-A02b | stu02 删除活动 5 | `40310` | PASS |
| T-A02c | stu02 取消活动 5 | `40310` | PASS |
| T-A02d | stu02 查询活动 5 统计 | `40310` | PASS |
| T-A03 | admin 驳回但不传 remark | `40000 驳回活动必须填写审核意见` | PASS |
| T-A04 | admin 带 remark 驳回 → stu01 编辑 | 驳回 `code=0`（status=4、审核三字段落库）；编辑 `code=0` 后 status 回 0、version 0→1、驳回意见保留（§5.2） | PASS |
| T-A05 | admin 审核通过 | `code=0`，status=1，auditTime 刷新，auditRemark 清空；notification 2 条（G3-2） | PASS |
| T-A06 | Job 自动流转 | id=5 于 09:33:00 1→2、09:35:00 2→3；轮询 SQL 状态序列 1→2→3（G3-3） | PASS |
| T-A07 | admin recount 活动 5 | `{"code":0,"data":0}`；SQL `currentParticipants=0`（XML 绑定有效） | PASS |
| T-A08a | owner 统计 | `code=0`，`activityId=5` + effective/pending/approved/checkedIn/canceled/absent/rejected 七计数全 0 | PASS |
| T-A08b | 非 owner 统计 | `40310`；admin 统计 `code=0` | PASS |
| T-A09a | 匿名公开分页（取消前） | total=2，仅 id=8/9 且 `status=1` | PASS |
| T-A09b | 公开分页 `keyword=R2-G3`（取消前） | total=2（id=8/9），0/3/4 态活动均不出现（D-4） | PASS |
| T-A09c | 我的分页 stu01 无过滤 | total=5：id=8(1)、9(1)、7(0)、6(4)、5(3)，本人全状态可见 | PASS |
| T-A09d | 我的分页 `status=0` | total=1，仅草稿 id=7（入参 status 生效） | PASS |
| T-A09e | admin 全量分页 | total=7：R2 五行 + 种子 id=1/2 | PASS |
| T-A09f | admin `organizerId=4` 过滤 | total=5 | PASS |
| T-A09g | 取消后公开 `keyword=R2-G3` | **total=0**（0/3/4/5 全部不公开，D-4 严格口径） | PASS |
| T-A09h | admin `status=5` 过滤 | total=2（id=8/9） | PASS |
| T-A10a | status=2 进行中改起止时间 | `40311 ...关键信息不可修改`；SQL 时间与 version=1 未变 | PASS |
| T-A10b | status=3 已结束改 maxParticipants 0→10 | `40311` | PASS |
| T-A10c | status=3 仅改 activityDesc（受限字段与库一致） | `code=0`；SQL status 仍 3、version=2、描述更新、时间/名额未变（D-3 甲口径） | PASS |
| T-A11a | startTime≥endTime | `40000 活动开始时间必须早于活动结束时间` | PASS |
| T-A11b | maxParticipants=-1 | `40000 人数上限不能为负数（0 表示不限名额）` | PASS |
| T-A11c | credit=100 | `40000 学分不能超过 99.99` | PASS |
| T-A11d | categoryId=99999999 | `40400 活动分类不存在`（与简表"均 40000"的文案级差异见 §8 DV-07） | PASS（差异登记） |
| T-A11e | 选用已停用分类（r2catdis id=9，admin 置 status=0） | `40000 所选分类已停用，不能发布活动` | PASS |
| T-A12a | stu02 取消候选 A（id=8） | `40310` | PASS |
| T-A12b | admin 取消 A | `code=0`，1→5；notification id=6「活动已被管理员取消」发给 organizer=4 | PASS |
| T-A12c | stu01 本人取消 B（id=9） | `code=0`，1→5（无报名人，不触发批量通知） | PASS |
| T-A12d | 重复取消 B | `40311 仅已审核通过（报名中）的活动可以取消` | PASS |
| 分页补充 | `pageSize=21` / `current=0` | `40000 分页大小需在 1~20 之间` / `40000 当前页号非法` | PASS |
| 可见性补充 | 待审态活动 5 的匿名/他人详情 | `40400 活动不存在或未公开`（不泄露存在性）；owner 可见且 `remainingParticipants=null` | PASS |

---

## 5. G3 关键证据（原始响应/SQL/时间线）

### 5.1 G3-1 创建落库（2026-12-17 09:31:08）

请求体（动态时间由 PowerShell `Get-Date` 计算，UTF-8 文件）：

```json
{"activityTitle":"R2-G3-主线活动","categoryId":2,"location":"R2-G3 测试地点",
 "maxParticipants":0,"signUpStartTime":"2026-12-17 09:31:11","signUpEndTime":"2026-12-17 09:32:27",
 "startTime":"2026-12-17 09:32:27","endTime":"2026-12-17 09:34:27","credit":1.50,"needAudit":1}
```

接口：`{"code":0,"data":"5","message":"ok"}`。SQL：

```
id: 5  activityTitle: R2-G3-主线活动  categoryId: 2  status: 0
organizerId: 4  organizerName: r2stu01
currentParticipants: 0  maxParticipants: 0  version: 0
needAudit: 1  credit: 1.50
```

> `userName` 为 null 时按实现兜底为 `userAccount=r2stu01`，符合 plan「姓名快照，空则账号」。

### 5.2 G3-2 审核闭环与通知

```
09:31:09  POST /activity/audit {id:5, approved:false, remark:"R2-G3 驳回意见：请补充活动细节"}
          -> {"code":0,"data":true}
SQL: status=4  auditUserId=1  auditRemark=R2-G3 驳回意见：请补充活动细节  auditTime=2026-12-17 09:31:09

09:31:10  POST /activity/edit（改标题/地点/学分/四个时间）-> code=0
SQL: status=0  version=1  activityTitle=R2-G3-主线活动-改  credit=2.00
     auditUserId=1  auditRemark 保留  auditTime=09:31:09（历史痕迹不物理清空）

09:31:11  POST /activity/audit {id:5, approved:true} -> code=0
SQL: status=1  auditUserId=1  auditRemark=NULL  auditTime=2026-12-17 09:31:11  version=1
```

`notification` 表（`notifyType=audit, bizType=activity, bizId=5`）：

```
id=1  userId=4  title=活动审核未通过通知  isRead=0  createTime=09:31:09
id=2  userId=4  title=活动审核通过通知    isRead=0  createTime=09:31:11
```

通知在事务 `afterCommit` 写入；全程应用日志无 `afterCommit` 异常、无 ERROR。

### 5.3 G3-3 定时流转时间线

应用日志（重定向文件中文因控制台代码页显示乱码，ASCII 部分与 SQL 时间戳双向可证；乱码仅是 Windows 重定向代码页的显示损耗，库内/JSON 中文正常）：

```
09:28:00.037  ActivityStatusJob : 活动状态定时流转 1(审核通过) -> 2(进行中)，activityId=1
09:28:00.045  ActivityStatusJob : 活动状态定时流转 2(进行中)   -> 3(已结束)，activityId=1
09:33:00.009  ActivityStatusJob : ... 1 -> 2 ... activityId=5
09:35:00.017  ActivityStatusJob : ... 2 -> 3 ... activityId=5
```

轮询 SQL（每 3s）：`09:33:24` 首见 id=5 `status=2`（同轮插入 T-A10a 冻结用例），`09:35:01` 见 `status=3` 后退出。流转后：

```
id=1  status=3  updateTime=2026-12-17 09:28:00   （种子活动，start=2026-03-22 已过期，首扫连续推进）
id=5  status=3  startTime=09:32:25 endTime=09:34:26
```

Job 为条件 UPDATE（`WHERE id=? AND status=?`），重复扫描 0 行属正常，无异常堆栈；Job 类无 `@Transactional`，逐 id try-catch 隔离。

### 5.4 G3-4 越权矩阵

见 §4.2 T-A02/T-A08/T-A12a 与 §4.1 T-C05：行级归属错误码 `40310`（先鉴权后状态，故对任意状态活动的越权编辑均稳定返回 40310 而非 40311）；角色级 `@AuthCheck` 失败为 `40101`；未登录经 `getLoginUser` 抛 `40100`。三类错误码与 HTTP 200 包装的 `BaseResponse` 结构均符合 R0/R1 约定。

### 5.5 G3-5 分类引用保护与逻辑删除

- 删 id=1（`activity_category` 被活动 1 引用）：`40321`，SQL 复核 id=1 `deleteTime=NULL`（未被删）。
- r2cat02（id=8）新增→删除：接口 `data=true`，SQL `deleteTime=2026-12-17 09:29:55`，公开 `/list` 即时不可见（查询自动带 `deleteTime IS NULL`）。
- 唯一键 D-1 实测：r2cat01（id=7）删除后物理行仍在且 `uk_categoryCode` 为单列唯一，同 code 不可再建——与批准的 D-1 默认方案一致。

### 5.6 G3-6 构建与文档

见 §2：31 个业务路径、两个新 tag 均在 `/v2/api-docs` 可见；§7 残留检索全部达标。

---

## 6. plan §7.3 数据对账（收尾时点）

### 6.1 名额一致性（C8 口径 `status IN (0,1,3)`）

```sql
SELECT COUNT(*) AS mismatch_count FROM (
  SELECT a.id, a.currentParticipants,
         COALESCE(SUM(CASE WHEN s.status IN (0,1,3) THEN 1 ELSE 0 END),0) AS realCnt
    FROM activity a
    LEFT JOIN activity_sign_up s
      ON s.activityId = a.id AND s.deleteTime IS NULL
   WHERE a.deleteTime IS NULL
   GROUP BY a.id, a.currentParticipants
   HAVING a.currentParticipants <> realCnt
) t;
-- 结果：mismatch_count = 0
```

`activity_sign_up` 全表 `COUNT(*) = 0`（R2 无报名接口，符合范围）；全部活动 `currentParticipants=0`，差异为空。

### 6.2 分类引用 / 逻辑删除（清理前快照）

```
id  categoryCode  status  deleteTime           used(未删活动引用数)
1   lecture       1       NULL                 1
2   art           1       NULL                 3
3   sports        1       NULL                 1
4   volunteer     1       NULL                 2
5   competition   1       NULL                 0
6   r2ut1797...   1       2026-12-17 09:25:34  0   （集成测试逻辑删除残留，D-1 物理保留）
7   r2cat01       1       NULL（09:37 才删）   0
8   r2cat02       1       2026-12-17 09:29:55  0
9   r2catdis      0       NULL（09:37 才删）   0
```

### 6.3 通知全量（6 行，全部经接口产生）

```
id=1 userId=4 notifyType=audit    title=活动审核未通过通知  bizId=5
id=2 userId=4 notifyType=audit    title=活动审核通过通知    bizId=5
id=3 userId=4 notifyType=audit    title=活动审核未通过通知  bizId=6（驳回样例）
id=4 userId=4 notifyType=audit    title=活动审核通过通知    bizId=8
id=5 userId=4 notifyType=audit    title=活动审核通过通知    bizId=9
id=6 userId=4 notifyType=activity title=活动已被管理员取消  bizId=8
```

### 6.4 清理结果（全部走应用接口，无物理删除）

- 活动 id=5/6/7/8/9 由 owner stu01 调 `/activity/delete`，均 `code=0`；SQL 五行 `deleteTime=2026-12-17 09:37:04`。种子 id=1/2 `deleteTime=NULL` 保持。
- 分类 id=7（r2cat01）、id=9（r2catdis）由 admin 删除，`deleteTime=2026-12-17 09:37:04/05`；公开 `/activityCategory/list` 恢复为恰好 5 条种子；stu01 `/activity/my/list/page/vo` `total=0`。
- 未执行任何 `DROP`/`DELETE`/`TRUNCATE`，未运行 `sql/create_table.sql`（RK-01/D-0）。

---

## 7. plan §7.4 残留与合规检索

| # | 检查项 | 方法 | 结果 |
| --- | --- | --- | --- |
| 1 | 不引入 validation（B5） | 全 `src/main/java` 检索 `javax.validation`、`jakarta.validation`、`@NotNull/@NotBlank/@NotEmpty/@Valid/@Size/@Min/@Max` | **0 命中**；校验全部为 `ThrowUtils.throwIf` 手写 |
| 2a | 活动 Add/Edit DTO 不含服务端字段 | 检索 `currentParticipants|version|auditUserId|organizerId|status` 于 `model/dto/activity/` | 仅注释行出现这些词；`ActivityAddRequest` 为 12 个业务字段，`ActivityEditRequest` 仅增加 `Long id`，**无任何服务端字段** |
| 2b | 分类 DTO 的 `status` 说明 | 同上于 `model/dto/category/` | `CategoryAddRequest/UpdateRequest/QueryRequest` 的 `status` 是**分类字典自身的管理字段**（管理端可写、新增默认 1、公开 list 强制 1），非活动生命周期字段，符合 §5.1 |
| 2c | Query DTO 的 status/organizerId | `ActivityQueryRequest` | 仅作查询条件；公开分页在 Service 强制 `status=1` 忽略入参，我的分页强制 `organizerId=本人` 覆盖入参 |
| 3 | 名额写入入口 | 检索 `setCurrentParticipants` | 仅 [ActivityServiceImpl.java:162](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java#L162) 新增活动时初始化 0；编辑/审核均不写该列；无 `updateById` 调用（检索命中均为"禁止 updateById"注释） |
| 4 | 其它禁用项 | 检索 `isDelete`、`ASSIGN_ID`、`DigestUtils`、`sessionKey/session_key`（R2 新文件范围） | R2 新代码 **0 命中**；`sessionKey` 命中仅存在于 R0/R1 既有微信缓存/拦截器文件，R2 未触碰（B6） |
| 5 | 事务边界 | 检索 `@Transactional` / `@Scheduled` | `@Scheduled` 仅 [ActivityStatusJob.java:51](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/job/ActivityStatusJob.java#L51) 一处；Job 类无 `@Transactional`；7 个 `@Transactional(rollbackFor=Exception.class)` 均在 ServiceImpl（Activity 6：add/edit/delete/audit/cancel/recount 路径；Category 1：delete） |
| 6 | 依赖与配置零增量 | `git status --short` + `git diff --name-only` | `pom.xml` 未改；`application*.yml` 的 M 状态全部来自 R0/R1 diff（已逐行核实），R2 未改；无新增 import 之外的第三方包 |
| 7 | 临时文件/IS08 不入库 | `git status --short`、`git status | grep target/` | `target/` 被忽略，无任何 target 文件进入 Git 状态；无新增 IS08 临时产物（`doc/2026-12-16/IS08-...-build.md` 为 R1 阶段归档文档）；`target/r2-*` 验证脚本/JSON/cookie/日志在 build 收尾用删除工具清理 |

---

## 8. 偏差与实现说明（相对 plan/task 文稿）

| 编号 | 偏差/说明 | 处置 |
| --- | --- | --- |
| DV-01 | **Job cron 为 Spring 6 段**：实现为 `0 * * * * *`（秒 分 时 日 月 周，周位 `*`），plan 文稿按 Quartz 写的 `0 * * * * ?` 中 `?` 不被 Spring `@Scheduled` 支持 | task T6 已预先记录为"实现层修正，语义不变"；默认每分钟第 0 秒触发，实测与预期一致；cron 已抽占位符 `casp.activity.status-job-cron` 但**未改 yml**（默认值兜底，遵守 D-5） |
| DV-02 | `ActivityEditRequest` 采用 `extends ActivityAddRequest` 后仅声明 `Long id`（类上 `@EqualsAndHashCode(callSuper = true)`），未按 task 早期备选"独立复制 12 字段" | JSON 契约（字段名/校验/出入参）与 plan §4.2 完全一致，减少重复代码；编译与全部编辑用例通过 |
| DV-03 | `common/IdRequest.java` 提前至 R2（cancel/recount 共用；plan 附录原将其映射在 M4） | plan §6.1 #11 已授权；R3 报名域单 id 接口可直接复用 |
| DV-04 | `increaseParticipants` **已内置 0 名额兼容**：[ActivityMapper.xml:18](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityMapper.xml#L18) 为 `AND (maxParticipants = 0 OR currentParticipants < maxParticipants)`，且第 17 行带 `AND status = 1` | plan §9 交接备忘第 1 条的担心在 R2 只读复核中消除，**R3 无需修订名额 SQL**；R2 按范围不调用该语句，TD-08 仍归 R3 关闭 |
| DV-05 | 种子活动 id=1（startTime=2026-03-22 早已过期、status=1）在应用启动后首个调度点 `09:28:00` 被 Job 连续推进 `1→2→3`，其 `status` 与 `updateTime` 被改变 | 属 Job 正确行为，且恰好作为 G3-3 的额外旁证；未回滚该种子行（回滚反而是伪造数据）。R3 报名测试如需 status=1 活动，应使用 R3 自建活动（R2 测试活动已全部逻辑删除） |
| DV-06 | 测试总数由 R1 的 6 项变为 **8 项**（新增 2 个分类集成测试方法），跳过数仍为 1（CosManagerTest） | 与 task T7 预期一致；Surefire 报告在 `target/surefire-reports/` |
| DV-07 | T-A11 简表将"分类不存在"与其它非法入参一并写为 40000；实现经 `validCategory` 统一抛 **40400「活动分类不存在」**（与 plan §3.1 C-04"分类 id 不存在→40400"及全局"关联实体不存在"语义一致）；**停用**分类仍为 40000 | 判定为验收简表与详细契约之间的文案级不一致，以详细契约与既有错误码体系为准，**不改码**；后续阶段 plan 的用例简表需与错误码详表交叉校对 |
| DV-08 | 首次 `clean compile` 出现 1 个 lambda 捕获编译错误（§2.1），修复后通过 | 已记录根因与修复；最终构建 0 error，无遗留 |
| DV-09 | 阶段四首个草稿样本因测试数据自身令 `signUpStartTime = signUpEndTime`（相等）被服务端以 `40000 报名开始时间必须早于报名结束时间` 拒绝；修正为严格早于（+86400s / +87600s）后创建成功（id=7） | 属测试夹具问题而非代码缺陷；反向验证了报名窗口顺序校验真实生效（D-2） |
| DV-10 | `/v2/api-docs` 原始 path 键为 33 个而非文稿口径的 31：差额为 `/api/` 根端点与 `/api/setMenu` 历史端点；本轮 16 个新路径 + R1 既有 15 个业务路径 = 31 个业务路径，与 plan"15→31"一致 | 计数口径说明，无功能差异 |
| DV-11 | 集成测试 `testAddDuplicateCodeThenCleanup` 的分类行（id=6，code=`r2ut<ts>`）经 `removeById` 逻辑删除后物理保留；受 D-1 单列唯一键限制，code 不可复用 | code 带毫秒时间戳保证可重复执行；与 D-1 已批准行为一致 |
| DV-12 | 三个活动分页（含 admin）统一 `pageSize ≤ 20`（`validatePageRequest` 常量 `PAGE_SIZE_MAX=20`），比根 plan 风险表 RK-10"管理端 ≤100"更严格 | 与 R2 plan/task 明确口径一致；若 R7 运营看板需要大页导出，再在该阶段评估放宽并回写 RK-10，R3 报名名单导出走独立导出通道不受此限 |

---

## 9. 未验证项与 R3 交接

1. **报名域零数据导致的未覆盖分支**（plan §1.3 已划定归 R3）：`NotificationService.sendBatch` 批量发送（活动取消通知报名人）、`ActivitySignUpMapper` 的报名计数/名额条件 UPDATE 并发（G4）、`ActivityStatisticsVO` 非零计数、删除活动时"存在 status=0 待审报名→40311"分支，本轮仅有静态代码审查与结构验证，无真实数据端到端实证；R3 报名链路闭合。
2. **R3 首包注意**（plan §9 继续有效）：
   - `activity_sign_up` 唯一键为 `(activityId,userId,deleteTime)`，取消后重报必须**复用原行** `UPDATE ... SET deleteTime=NULL, status=...`，禁止直接 INSERT（RK-05）；
   - 名额扣减直接启用现成 `ActivityMapper.increaseParticipants/decreaseParticipants`，条件已含 `status=1` 与 `max=0 不限`（DV-04），仍只允许单条条件 UPDATE（B3）；
   - `ActivityVO.registered` 目前仅详情实时计算，R3 列表需批量填充防 N+1；
   - 通知直接复用 `NotificationService.send/sendBatch` 与 `notifyType=signUp`。
3. **环境遗留**：验证用学生账号 `r2stu01(id=4)/r2stu02(id=5)` 保留在库中（R3 可直接复用，密码均为 `r2stu12345`，BCrypt 存储）；Redis 仍在后台运行（R3 登录/并发测试继续使用）；应用进程在取证完成后停止并清理日志。
4. **TD-13/A9 备份仍未执行**：R2 全程无 DDL、无物理删除、无批量 DML，风险可控；R3 将引入报名并发写与取消/重报，建议 R3 开工前由用户完成一次 `casp_db` 全量备份或书面确认继续接受风险（D-0）。

---

## 10. 产出物

- 方案：[R2-category-and-activity-08-52-31-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R2-category-and-activity-08-52-31-plan.md)
- 任务：[R2-category-and-activity-08-52-31-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-17/R2-category-and-activity-08-52-31-task.md)
- 执行记录：本文
- 代码：20 个新增主文件 + 1 个新增测试 + 2 个修改文件（§3）
- 根总纲：build 完成后已按 §0.2 回写 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)（表头、§2.1/2.2、§2.3、§2.4、§3、§7、§9）
