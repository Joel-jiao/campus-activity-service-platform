# R6 通知与评价阶段 · Build 执行报告

| 项目 | 内容 |
| --- | --- |
| 阶段 | R6 通知与评价（M7 站内通知 6 端点 + M8 活动评价 4 端点） |
| 三件套前缀 | `R6-notification-feedback-20-38-52` |
| 执行日期 | 2026-12-17 ～ 2026-12-18 |
| 执行依据 | [R6 plan](./R6-notification-feedback-20-38-52-plan.md)（已批准）、[R6 task](./R6-notification-feedback-20-38-52-task.md) |
| 当前状态 | **R6 已完成（G7 达成，2026-12-18）**：代码、构建、HTTP 取证、Q1–Q9 对账与逻辑清理全部闭环；53 条历史通知经用户批准后已执行精确 id 恢复，Q9 PASS；task 已全勾选，根 plan 已回写 v2.6 |
| 代码规模 | **16 个新增文件 + 9 个修改文件**；新增文件合计 **2613 行**（主代码/XML 1172 行 + 测试 1441 行） |
| 测试 | 新增 `NotificationServiceTest` 9 个 + `ActivityFeedbackServiceTest` 10 个；最终全量 **Tests run: 55, Failures: 0, Errors: 0, Skipped: 1**（54 执行 + 1 既有 `CosManagerTest` skip） |
| 接口 | `/v2/api-docs` 原始 paths **49→59**，扣 `/api/`、`/api/setMenu` 后业务接口 **47→57（+10）**，新增键精确匹配、移除键 0 |
| 打包/启动 | 最终 `mvn package -DskipTests` BUILD SUCCESS；jar **134,122,751 B**；最终冷启动 `Started MainApplication in 8.621 seconds`，PID 4008，取证后已停止 |
| 数据安全 | 开工备份 **409,885 B**；零 DDL、零物理 DELETE/TRUNCATE；R6 七类有效残留均 0、物理行全保留；53 条历史通知已按批准脚本精确恢复 deleteTime=NULL，基线 alive=426、总 alive=426、426 行 id/isRead/readTime diff 为空 |
| 合规 | 10 个冻结文件 SHA256 全部 OK；40319 仅定义不抛出；30 个 token/登录/注册/含口令临时文件已清除，复扫 0；未执行 `mvn clean`、未做 git commit |

> 证据均位于 [target/r6-http/](file:///d:/Code/campus-activity-service-platform/target/r6-http/) 与 [target/](file:///d:/Code/campus-activity-service-platform/target/)。本文不记录有效 token 或明文口令。中间失败日志和脚本误报保留用于审计，最终结论只引用修复后的回归与最终响应。

---

## 0. 出口门禁 G7-1～G7-7 对照

| 门禁 | 实测证据 | 当前结论 |
| --- | --- | --- |
| **G7-1 通知 6 端点** | N1–N8 覆盖落库、本人隔离、过滤/倒序、未读增减、单读幂等、全读、删除、群发；T-CN01～CN08 最终断言通过；Q1 未读 API=SQL，Q2 首次 readTime 保留，Q3 无效接收人 0 落库；api-docs 新增 6 个通知键 | **PASS** |
| **G7-2 六类业务通知与旁路** | N2 验证无事务即时发送和异常吞掉，N9 验证真实提交后的补签/学分通知；T-CN11 与 Q7 证实活动改期、签到、补签、作废、爽约、学分 6 类均落库；爽约通知 id=838 接收人 user5；所有新调用点走 afterCommit 安全旁路 | **PASS** |
| **G7-3 评价门槛与校验** | F2/F3/F4 + T-CF00/01/02/05：未结束稳定 40318；无报名及 status=0/2/4/5 均 40315，1/3 放行；缺 activityId、score null/0/6、content/images 1025 均 40000；公开列表缺 activityId 为 40000 | **PASS** |
| **G7-4 重复覆写与并发** | F5/F6 + T-CF03/04：评价 id=103 重复提交仍返回 103，score 5→3、内容/图片覆写、createTime 不变、updateTime 刷新；2 线程并发后活跃行=1；Q4 duplicate_groups=0；40319 无可执行抛出点 | **PASS** |
| **G7-5 公开统计、我的列表与删除** | F7–F10 + T-CF00/06/07/08：匿名公开列表可访；评分 3/5/5/4 时 avg=4.25、total=4、五档分布 5:2/4:1/3:1/2:0/1:0；删除后实时变为 4/5、avg=4.50、total=2；本人/admin 可删，他人 40310，重复删 40400 | **PASS** |
| **G7-6 工程、对账与清理** | 55 测试 0 失败 0 错误、package 成功、冷启动成功、57 接口、Q1–Q9 通过、R6 残留 0、冻结文件 OK、凭据复扫 0、8101 FREE、MySQL/Redis 存活均已证实；Q9 经用户批准执行精确 53 id 恢复后基线 alive=426、总 alive=426、426 行 id/isRead/readTime diff 为空，本轮新增 609 物理行保留且 alive=0 | **PASS** |
| **G7-7 三件套与根 plan** | plan/task/build 三件套齐备，task 全部条目已勾选，根 plan.md 已按 W1–W10 回写至 v2.6，最终汇报已输出 | **PASS** |

G7-1～G7-7 全部达成，R6 正式闭环，允许进入 R7。

---

## 1. 交付物清单（16 新增 + 9 修改）

### 1.1 新增文件（16 个）

| # | 文件 | 行数 | 职责 |
| --- | --- | --: | --- |
| 1 | [NotificationQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/notification/NotificationQueryRequest.java) | 36 | 通知本人分页 DTO，可选 notifyType/isRead，无 userId |
| 2 | [NotificationSendRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/notification/NotificationSendRequest.java) | 53 | 管理端群发请求：userIds/title/content/type/biz 字段 |
| 3 | [FeedbackAddRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/feedback/FeedbackAddRequest.java) | 44 | 评价新增/覆写请求：activityId、score、content、images |
| 4 | [FeedbackQueryRequest.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/dto/feedback/FeedbackQueryRequest.java) | 30 | 评价分页 DTO，仅追加 activityId |
| 5 | [NotificationVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/NotificationVO.java) | 76 | 通知 11 字段与 notifyTypeText |
| 6 | [FeedbackVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/FeedbackVO.java) | 83 | 评价展示、imageList、activityTitle 与时间字段 |
| 7 | [FeedbackPageVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/FeedbackPageVO.java) | 59 | 公开分页载体，附 avgScore/totalCount/五档分布 |
| 8 | [FeedbackScoreDistVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/FeedbackScoreDistVO.java) | 30 | 单档 score/count 分布行 |
| 9 | [FeedbackScoreStatVO.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/vo/FeedbackScoreStatVO.java) | 31 | XML 聚合承载 avgScore/totalCount |
| 10 | [ActivityFeedbackService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/ActivityFeedbackService.java) | 57 | 评价 add/myPage/publicPage/delete 四方法 |
| 11 | [ActivityFeedbackServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityFeedbackServiceImpl.java) | 404 | 资格、事务行锁、upsert、统计补零、快照与删除鉴权 |
| 12 | [NotificationController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/NotificationController.java) | 134 | `/notification` 6 个端点 |
| 13 | [ActivityFeedbackController.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/controller/ActivityFeedbackController.java) | 102 | `/activityFeedback` 4 个端点，公开列表不取登录人 |
| 14 | [ActivityFeedbackMapper.xml](file:///d:/Code/campus-activity-service-platform/src/main/resources/mapper/ActivityFeedbackMapper.xml) | 33 | 均分/总数与评分分布 SQL，无 JOIN、显式活跃条件 |
| 15 | [NotificationServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/NotificationServiceTest.java) | 716 | N1–N9 共 9 个真实 Spring 集成测试 |
| 16 | [ActivityFeedbackServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityFeedbackServiceTest.java) | 725 | F1–F10 共 10 个真实 Spring 集成测试 |

### 1.2 修改文件（9 个）

| # | 文件 | R6 变更 |
| --- | --- | --- |
| 1 | [NotificationService.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/NotificationService.java) | 追加 6 端点服务契约及 `sendAfterCommit`/`sendBatchAfterCommit` |
| 2 | [NotificationServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/NotificationServiceImpl.java) | 本人分页、未读、幂等单读、全读、逻辑删除、有效人群发与 afterCommit 安全旁路 |
| 3 | [NotifyTypeEnum.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/model/enums/NotifyTypeEnum.java) | 追加 `CHECK_IN("签到通知","checkIn")`、`CREDIT("学分通知","credit")` |
| 4 | [ActivityConstant.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/constant/ActivityConstant.java) | 追加群发上限 200 与评价资格状态集 `Arrays.asList(1,3)` |
| 5 | [ActivityFeedbackMapper.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/mapper/ActivityFeedbackMapper.java) | 追加 `selectScoreStat`、`selectScoreDistribution` 两个方法 |
| 6 | [ActivityServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityServiceImpl.java) | 活动改期成功且时间变化时快照有效报名人并 afterCommit 群发 |
| 7 | [ActivityCheckInServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivityCheckInServiceImpl.java) | 签到、补签、作废三触发点；接收人均为被操作学生 |
| 8 | [ActivitySignUpServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/ActivitySignUpServiceImpl.java) | 爽约 CAS 与名额回补成功后向报名学生发通知 |
| 9 | [StudentCreditServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/StudentCreditServiceImpl.java) | 只收集本轮新发放成功 userId，提交后群发学分通知 |

### 1.3 新增接口（10 个）

| 方法 | 路径（context-path `/api`） | 权限/语义 |
| --- | --- | --- |
| POST | `/notification/list/page/vo` | 登录，强制本人，createTime/id 倒序 |
| GET | `/notification/unread/count` | 登录，返回本人未读 Long |
| POST | `/notification/read` | 登录，40400→40310，保留首次 readTime |
| POST | `/notification/read/all` | 登录，无请求体，返回 affected |
| POST | `/notification/delete` | 登录，本人逻辑删除，重复删 40400 |
| POST | `/notification/send` | admin，去重/存活过滤，返回实际写入数 |
| POST | `/activityFeedback/add` | 登录，结束后有资格者新增或覆写 |
| POST | `/activityFeedback/my/list/page/vo` | 登录，强制本人 |
| POST | `/activityFeedback/list/page/vo` | 匿名公开，activityId 必填，含统计 |
| POST | `/activityFeedback/delete` | 本人或 admin 逻辑删除 |

---

## 2. 构建、自动化测试与打包

### 2.1 工具链与最终命令

所有 Maven Shell 使用 `JAVA_HOME=C:\Users\joel\.jdks\corretto-1.8.0_514`，项目 wrapper 为 `./mvnw.cmd`。最终证据链为：

```bash
./mvnw.cmd test -Dtest='NotificationServiceTest,ActivityFeedbackServiceTest'
./mvnw.cmd test -Dtest='ActivityCheckInServiceTest,ActivitySignUpServiceTest,ActivitySignUpConcurrencyTest,StudentCreditServiceTest'
./mvnw.cmd test
./mvnw.cmd package -DskipTests
```

| 项 | 最终实测 |
| --- | --- |
| 数据层/通知/评价/全主代码编译 | T2/T4/T5 编译日志与后续全量测试共同证明编译通过；[r6-compile-t5.log](file:///d:/Code/campus-activity-service-platform/target/r6-compile-t5.log) 为 BUILD SUCCESS |
| 新增两类定向 | [r6-cleanup-fix-test.log](file:///d:/Code/campus-activity-service-platform/target/r6-cleanup-fix-test.log)：Notification 9/9 + Feedback 10/10，合计 **19/19**，BUILD SUCCESS |
| 受影响既有链路回归 | [r6-regression.log](file:///d:/Code/campus-activity-service-platform/target/r6-regression.log)：签到 7 + 报名 3 + 报名并发 2 + 学分 10，合计 **22/22**，BUILD SUCCESS |
| 最终全量 | [r6-full-test-final.log](file:///d:/Code/campus-activity-service-platform/target/r6-full-test-final.log)：`Tests run: 55, Failures: 0, Errors: 0, Skipped: 1`，49.162 s，BUILD SUCCESS |
| 最终打包 | [r6-package-final.log](file:///d:/Code/campus-activity-service-platform/target/r6-package-final.log)：BUILD SUCCESS，9.431 s |
| 制品 | [springboot-init-0.0.1-SNAPSHOT.jar](file:///d:/Code/campus-activity-service-platform/target/springboot-init-0.0.1-SNAPSHOT.jar)，134,122,751 B，stat mtime 2026-12-17 21:59:23 +0800 |
| jar 内容复核 | jar 内 `ActivityFeedbackServiceImpl.class` 与最终 `target/classes` SHA256 同为 `79aa3397…322a3`；`ActivityFeedbackMapper.xml` 同为 `1a9223b0…8528ca` |
| 最终冷启动 | [r6-jar.log](file:///d:/Code/campus-activity-service-platform/target/r6-jar.log)：PID 4008，Tomcat 8101/context `/api`，`Started MainApplication in 8.621 seconds (JVM running for 9.194)` |

过程日志 `r6-retest.log`、`r6-retest-f.log`、`r6-retest-f2.log` 保留 F6 并发修复前失败现场；最终修复后的 F6 定向、19/19、22/22 与全量 55 均通过。全程未运行 `mvn clean`，避免删除取证目录。

### 2.2 最终 55 个测试分布（14 个测试类）

| 测试类 | Tests | Failures | Errors | Skipped |
| --- | --: | --: | --: | --: |
| `cache.LoginTokenManagerTest` | 2 | 0 | 0 | 0 |
| `MainApplicationTests` | 1 | 0 | 0 | 0 |
| `manager.CheckInCodeManagerTest` | 4 | 0 | 0 | 0 |
| `manager.CosManagerTest` | 1 | 0 | 0 | **1** |
| `mapper.ActivityMapperTest` | 2 | 0 | 0 | 0 |
| `service.ActivityCategoryServiceTest` | 2 | 0 | 0 | 0 |
| `service.ActivityCheckInServiceTest` | 7 | 0 | 0 | 0 |
| **`service.ActivityFeedbackServiceTest`（R6）** | **10** | 0 | 0 | 0 |
| `service.ActivitySignUpConcurrencyTest` | 2 | 0 | 0 | 0 |
| `service.ActivitySignUpServiceTest` | 3 | 0 | 0 | 0 |
| **`service.NotificationServiceTest`（R6）** | **9** | 0 | 0 | 0 |
| `service.StudentCreditServiceTest` | 10 | 0 | 0 | 0 |
| `service.UserServiceTest` | 1 | 0 | 0 | 0 |
| `utils.EasyExcelTest` | 1 | 0 | 0 | 0 |
| **合计** | **55** | **0** | **0** | **1** |

新增 19 个方法为 N1 `n1_sendAndBatch_persistDedupDefaultTypeAndTruncate`、N2 `n2_afterCommit_immediateSendAndSafeSwallow`、N3 `n3_myPage_forcedSelf_filterOrderAndText`、N4 `n4_unreadCount_deltaAndDualSource`、N5 `n5_read_idempotentNotFoundAndOwner`、N6 `n6_readAll_onlySelfAndReturnAffected`、N7 `n7_delete_ownerLogicalDeleteAndGuards`、N8 `n8_adminSend_dedupAliveFilterAndParamMatrix`、N9 `n9_businessTriggers_manualCheckInAndCreditNotifications`；F1 `f1_eligibleSignupsCanFeedbackWithSnapshot`、F2 `f2_finishConditionOrAnd40318Precedence`、F3 `f3_signUpEligibilityMatrix`、F4 `f4_paramBoundariesAndImageNormalize`、F5 `f5_duplicateFeedbackOverwritesSameId`、F6 `f6_concurrentFeedbackSingleRow`、F7 `f7_myFeedbackPageAndIsolation`、F8 `f8_publicStatAndDistribution`、F9 `f9_deleteAuthAndRecreate`、F10 `f10_deletedActivityFeedbackVoSafe`。

唯一 skip 仍为既有 `CosManagerTest` 的环境 assumption/@Disabled 类既有跳过，与 R6 无关。

---

## 3. 取证环境、夹具与备份

### 3.1 环境

| 组件 | 实测 |
| --- | --- |
| JDK / Maven | Amazon Corretto 1.8.0_514 / 项目 Maven Wrapper |
| MySQL | 8.0.46，`casp_db`，3306/33060，最终 PID **8016**，保持运行 |
| Redis | 5.0.14.1，6379，最终 PID **27000**，保持运行；R6 使用 `target/r6-redis-data` |
| 应用 | 最终 jar PID 4008 已停止，8101 无 LISTENING；context-path `/api` |
| MySQL 客户端 | 全路径调用 + `--login-path=casp`，不在命令行/文档暴露口令 |

最终端口证据：[T-ENV-final-ports.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-ENV-final-ports.txt)。

### 3.2 主要夹具（均为 R6 前缀，收尾仅逻辑删除）

- 活动 id **410/411/412**：分别用于业务通知/已结束评价、未结束 40318、资格与参数边界。
- 临时用户 id **950/951/952/953**：分别用于全读隔离、资格负控、评价评分集合；均已逻辑删除，保护账号 id=1/4/5 不删不改密。
- 通知：CN 读删取证 id=827/828/831 等；CN11 六类新触发通知 id=832～838，其中 838 为爽约通知、user5。
- 评价：CF03/04 覆写 id=103；CF06 第二行 id=104；CF07 最终评分集合为 3/5/5/4。
- 清理只按本轮 id 集合、R6 前缀与活跃状态执行，不复用 R5 活动 256/257。

### 3.3 开工备份

- 文件：[casp_db-pre-r6-210233.sql](file:///d:/Code/campus-activity-service-platform/target/r6-backup/casp_db-pre-r6-210233.sql)
- 大小：**409,885 B**；mtime：2026-12-17 21:02:33 +0800。
- SHA256：`56cea0d1d029df7c91334a6767fb920ba819447e10ae4a9ccdc3363da2fe345f`。
- 备份先于集成测试与 HTTP 写库；历史行恢复另有精确 id 脚本，不以整库回滚覆盖后续数据。

---

## 4. HTTP 取证结果

### 4.1 通知 T-CN00～T-CN11

| 用例 | 最终结果 | 关键证据 |
| --- | --- | --- |
| **CN00** | 最终 jar api-docs 与活动/报名/临时用户夹具就绪 | [T-CN00-apidocs-count.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN00-apidocs-count.txt) |
| **CN01** | 6 端点匿名均为业务码 **40100** | [T-CN-assertions.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN-assertions.txt) |
| **CN02** | 本人分页、type/isRead 过滤、createTime 倒序正确；pageSize=21 为 40000 | [T-CN02-verify.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN02-verify.txt) |
| **CN03** | admin 群发有效用户 4/5 返回 2；学生 40101；空/缺失接收人、空白标题、坏类型、超过 200 均 40000 | `T-CN03-*.json`、T-CN-assertions |
| **CN04** | 当时未读 API=95、独立 SQL=95；后续新增通知后的 Q1 同样相等 | [T-CN04-q1.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN04-q1.txt)、Q1 |
| **CN05** | 专用通知 id=831 的 11 字段、activity/活动动态、bizId=410、未读与字符串 Long 全部通过 | [T-CN05-extract.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN05-extract.txt)；脚本补正见 DV-R6-06 |
| **CN06** | 单读成功；两次 readTime 均为 `2026-12-17 22:09:43`；非本人 40310、不存在/已删 40400 | [T-CN06-idempotent-summary.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN06-idempotent-summary.txt) |
| **CN07** | 改用临时用户 950：全读前 2、返回 affected=2、再次返回 0、最终未读 0 | [T-CN07-DEVIATION.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN07-DEVIATION.txt)、DV-R6-03 |
| **CN08/09** | 他人删除 40310；本人删除 true；重复删 40400；id=827 物理行仍在且 deleteTime 非空 | `T-CN08-*.json`、[T-CN09-deleted-row.sql.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN09-deleted-row.sql.txt) |
| **CN10** | 20 个通知 id 全为 JSON 字符串；88 份业务响应敏感字段扫描 0 发现 | [T-CN10-leak-scan.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN10-leak-scan.txt) |
| **CN11** | 改期、签到、补签、作废、学分接口均 code=0；爽约由既有 Job 实际触发；6 类通知全部落库 | [T-CN11-assertions.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN11-assertions.txt)、[T-Q7.out.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q7.out.txt) |

### 4.2 评价 T-CF00～T-CF09

| 用例 | 最终结果 | 关键证据 |
| --- | --- | --- |
| **CF00** | 匿名公开列表 code=0；无评价 avg=0.00/total=0/五档补零；缺 activityId=40000；登录访问同样可用 | [T-CF00-verify-corrected.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF00-verify-corrected.txt) |
| **CF01** | 未结束活动即使报名合法也稳定 **40318** | `T-CF01-40318.json` |
| **CF02** | 无报名与 status=0/2/4/5 全部 **40315** | `T-CF02-*.json`、[T-CF-assertions.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF-assertions.txt) |
| **CF03/04** | 新增 id=103；重复提交同 id，score 5→3、内容/图片覆写，createTime 保留、updateTime 刷新，Q4 无重复 | [T-CF04-time-check.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF04-time-check.txt) |
| **CF05** | 缺 activityId、score null/缺失/0/6、content/images 1025 均 **40000**；非整数 JSON 的既有 Jackson 边界另记 DV-R6-08 | `T-CF05-*.json`、[T-CF05-types.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF05-types.txt) |
| **CF06** | 我的列表仅 user4、activityId 过滤有效、pageSize=1 两页为 104/103 且不相交、pageSize=21 为 40000 | [T-CF06-verify-corrected.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF06-verify-corrected.txt) |
| **CF07** | 独立评分 3/5/5/4，匿名响应 avg=4.25、total=4、分布与 SQL 全等，Q4=0 | [T-CF07-verify.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF07-verify.txt)、[T-CF07-q5q6.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF07-q5q6.txt) |
| **CF08** | 最终他人 40310、本人删除 0、admin 跨用户删除 0、重复删 40400；删除后公开统计实时重算；删后跨秒重评成功 | [T-CF08-verify.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF08-verify.txt) |
| **CF09** | 清理前响应清单、Q8/Q9 快照已留档；发现测试阶段遗留的 53 条基线逻辑删，HTTP 期间该 id 集合未扩大 | [T-CF09-precheck.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF09-precheck.txt)、[T-CF09-baseline-deleted.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF09-baseline-deleted.txt) |

`T-CF07-09-assertions.txt` 保留一次断点续跑时旧 id 已删导致的 40400 中间 FAIL；随后按 CF08 刷新后的活跃评价重跑，最终他人删除 40310 与其余断言全部通过。原始记录未覆盖，详见 DV-R6-06。

---

## 5. 独立验算与关键口径

### 5.1 api-docs：49→59 原始键，47→57 业务接口

R5 before 归档与 R6 最终 jar after 均按 Swagger 2.0 `/v2/api-docs` 解析。after 原始 paths=59，扣除 `/api/`、`/api/setMenu` 两个非业务键后为 **57**；新增恰好 10 个预期键，removed=NONE。`/api/v3/api-docs` 实测 HTTP **404**，与 `knife4j-openapi2-spring-boot-starter:4.4.0` 依赖一致。

证据：[api-docs-diff.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/api-docs-diff.txt)、[api-docs-after.json](file:///d:/Code/campus-activity-service-platform/target/r6-http/api-docs-after.json)、[v3 probe](file:///d:/Code/campus-activity-service-platform/target/r6-http/api-docs-v3-probe.code.txt)。

### 5.2 通知计数、已读与群发

- Q1 以 `int(str(v))` 归一 Jackson Long 字符串后与 SQL 未读 COUNT 相等。
- Q2 首次单读写 `isRead=1/readTime`，再次读取不刷新首次 readTime；同伴通知仍未读。
- CN03 请求含有效 id 4、5、重复 4 与一个不存在 id，响应成功数 2；Q3 独立 SQL 为 physical_sent=2、distinct_users=2、invalid_rows=0。Q3 输出中的 alive=1 是 CN08 已逻辑删除其中一份后的状态，不与“实际写入 2”矛盾。

### 5.3 评价统计

CF07 独立 SQL/脚本得到 scores=`[3,5,5,4]`、`ROUND(AVG,2)=4.25`、total=4，五档分布 `{5:2,4:1,3:1,2:0,1:0}`；公开响应逐值相等。本人删除一条 3 分并清除其他夹具后，Q5/Q6 最终余 4/5，avg=**4.50**、total=2、分布 `{5:1,4:1,3:0,2:0,1:0}`，与公开响应一致。

### 5.4 并发覆写最终语义

`addFeedback` 在 `@Transactional(rollbackFor=Exception.class)` 内先取活动 `FOR UPDATE` 行锁，再以 `LIMIT 1 FOR UPDATE` 当前读查询活跃评价。当前读是为避免 RR 普通快照读看不到另一事务刚提交的新行；第二请求因此在锁内进入 UPDATE 覆写而不是再 INSERT。保留 id/createTime，刷新 score/content/images/studentNo/userName/updateTime。`DuplicateKeyException` 仍作最后兜底并转一次覆写，仍失败才抛 50002；40319 不抛出。

---

## 6. Q1～Q9 独立对账

| 对账 | 独立问题与结果 | 状态 |
| --- | --- | --- |
| **Q1** | 学生未读数 API 与 `notification userId/isRead/deleteTime` SQL 相等 | **PASS** |
| **Q2** | 单读行 isRead=1、readTime 非空且幂等；peer 通知未读 | **PASS** |
| **Q3** | 群发物理写入 2、有效接收人 2、无效 id 0 行 | **PASS** |
| **Q4** | 活跃评价 `GROUP BY activityId,userId HAVING COUNT(*)>1` 包装计数为 0 | **PASS** |
| **Q5** | 标量聚合 avg=4.50、total=2、五档计数与公开响应一致 | **PASS** |
| **Q6** | `GROUP BY score` 为 5:1、4:1，与公开五档补零一致 | **PASS** |
| **Q7** | 活动改期/签到/补签/作废/爽约/学分六标题全命中；爽约通知 838 的 notification.userId=signup.userId=5 | **PASS** |
| **Q8** | 新通知、评价、学分、签到、报名、活动、临时用户七类活跃残留全 0 | **PASS** |
| **Q9** | 经用户批准执行精确 53 id 恢复脚本后：基线 426 中 alive=426、deleted=0，新增 alive=0，总 alive=426；恢复前 53→恢复后剩余 0；426 行 id/isRead/readTime 恢复前后 diff 为空且与 R6 开工基线 tsv 一致 | **PASS** |

Q1～Q7 汇总：[T-Q1-Q7-verify.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q1-Q7-verify.txt)；Q8：[T-Q8.out.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q8.out.txt)；Q9 恢复前：[T-Q9-before-recovery.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-before-recovery.txt)；Q9 执行输出：[T-Q9.out.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9.out.txt)；Q9 复核：[T-Q9-verify.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-verify.txt)。

Q9 恢复脚本：[sql-Q9-recovery-pending.sql](file:///d:/Code/campus-activity-service-platform/target/r6-http/sql-Q9-recovery-pending.sql)。脚本只含精确 53 个 id 的 `UPDATE notification SET deleteTime=NULL WHERE ... AND deleteTime IS NOT NULL`，并先查 53、后查剩余 0、baseline alive=426、总 alive=426；不修改 isRead/readTime 或其他字段。2026-12-18 用户明确批准后执行：执行前实测基线 alive=373/deleted=53/新增 alive=0；脚本输出 expected_53_before=53、expected_0_remaining=0、expected_426_baseline_alive=426、expected_426_total_alive=426；恢复后基线 alive=426/deleted=0、总 alive=426、总物理行 1035、非基线物理行 609 且 alive=0。按 426 基线 id 过滤的 `id,isRead,readTime` 快照恢复前后 diff 为空（[T-Q9-426-diff.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-426-diff.txt)），与 R6 开工基线 `notification-readcheck-before-r6.tsv` 比对亦为空（[T-Q9-426-diff-vs-pre-r6.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-426-diff-vs-pre-r6.txt)）。证据：[T-Q9-pre-recovery-state.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-pre-recovery-state.txt)、[T-Q9-426-before-recovery.tsv](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-426-before-recovery.tsv)、[T-Q9-426-after-recovery.tsv](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-426-after-recovery.tsv)。

---

## 7. 数据清理与历史完整性

### 7.1 R6 七步逻辑清理

| 顺序 | 数据域 | 逻辑清理 affected | 活跃残留 | 物理保留 |
| --- | --- | --: | --: | --: |
| 1 | notification（本轮新 id） | 478 | 0 | 478 |
| 2 | activity_feedback | 3 | 0 | 3 |
| 3 | student_credit_record | 1 | 0 | 1 |
| 4 | activity_check_in | 2 | 0 | 2 |
| 5 | activity_sign_up | 8 | 0 | 8 |
| 6 | activity | 3 | 0 | 3 |
| 7 | 临时 user | 4 | 0 | 4 |

证据：[T-CLEANUP-summary.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CLEANUP-summary.txt)、[T-CLEANUP-physical.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CLEANUP-physical.txt)、Q8。无 DELETE/TRUNCATE，物理行数与逻辑清理数逐类相等。

### 7.2 53 条历史通知事故与当前边界

测试 `@AfterEach` 最初用新建活动 id 作为通知 `bizId` 清理，却未同时限定 `bizType`；数值活动 id 与历史 `activitySignUp` 通知的 bizId 重叠，导致 **53 条历史通知被误逻辑删除**。这不是 HTTP 清理脚本造成：CF09 在 HTTP 清理前已发现同一 53 行，后续修复定向测试、最终全量测试前后 id 集合均稳定为相同 53 个，未继续扩大。

修复是在两个新测试类的通知清理条件上增加 `.eq("bizType","activity")`。证据：[NotificationServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/NotificationServiceTest.java#L133-L142)、[ActivityFeedbackServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/ActivityFeedbackServiceTest.java#L90-L96)、[r6-cleanup-fix-test.log](file:///d:/Code/campus-activity-service-platform/target/r6-cleanup-fix-test.log)。修复后的 19/19 与最终全量 55 均通过。

受影响 id 原文保留于 [T-CLEANUP-FIX-deleted-ids-before.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CLEANUP-FIX-deleted-ids-before.txt)。2026-12-18 用户批准恢复后，已执行精确 53 id 脚本仅将对应 53 行 `deleteTime` 恢复为 `NULL`；恢复后基线 426 全部存活、总 alive=426，其余字段与 609 条本轮新增物理行均未变化（见 §6 Q9 证据），Q9 结论为 PASS。

---

## 8. 合规、停机与凭据

### 8.1 冻结文件与禁用模式

[T-COMPLIANCE-frozen.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-COMPLIANCE-frozen.txt) 显示 `pom.xml`、3 个 application yml、`sql/create_table.sql`、MainApplication、CorsConfig、LoginTokenInterceptor、AuthInterceptor、GlobalExceptionHandler 共 **10 个文件全部 SHA256 OK**。

- R6 新代码未引入 validation 依赖、物理 DELETE/TRUNCATE、`IdType.ASSIGN_ID`、MD5/SALT、字段 `@Autowired` 或业务类直接 `new Notification()+save`。
- XML 使用真实驼峰列名、显式 `deleteTime IS NULL`、`#{}` 参数化且无 JOIN。
- [T-COMPLIANCE-40319.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-COMPLIANCE-40319.txt) 仅发现 ErrorCode 定义与注释/测试说明，主代码无 `throw FEEDBACK_REPEAT_ERROR`。
- 根目录 `build.md` 的 D 状态是 P0 归档重组遗留，不是 R6 删除；本阶段 build 落在本三件套目录。

### 8.2 停机与环境

最终应用 PID 4008 已停止，8101 无 LISTENING；MySQL PID 8016（3306/33060）与 Redis PID 27000（6379）保持监听。未停止任何本机数据库/缓存服务。

### 8.3 凭据清理

[credential-cleanup.txt](file:///d:/Code/campus-activity-service-platform/target/r6-backup/credential-cleanup.txt) 记录删除 **30 个** token、登录、注册或含口令请求/响应文件；`known_token_literal_hit_files=0`、`json_secret_value_hit_files=0`，清理后 r6-http 暂存 327 个非敏感证据文件。本文仅引用脱敏响应与业务 JSON，不保留有效登录态。

Git 历史仍只有 `24a758b`、`3173ee8` 两个既有提交，本阶段未执行 commit。

---

## 9. 受控偏差、验证边界、技术债与 R7 交接

### 9.1 DV-R6-01：api-docs 命令由 v3 勘误为 v2（文档/命令）

plan 部分命令沿用 `/v3/api-docs`，实际依赖与 R5 归档均为 Swagger 2.0。最终只以 `/v2/api-docs` 取数，v3 留存 404 证据；before=49、after=59、业务 47→57。无产品代码变化。

### 9.2 DV-R6-02：Mapper 方法数“+3→+2”笔误（纯文档）

`ActivityFeedbackMapper` 实际只新增 `selectScoreStat` 与 `selectScoreDistribution` 两个方法，plan 中“+3”为计数笔误。实现、task 与本文均按 2 个核对，无行为变化。

### 9.3 DV-R6-03：CN07 与相关 N 测试改用临时用户（保护历史基线）

原任务建议用保留账号 user4/5 做全读/未读测试，但 user4 有历史未读通知，read/all 会改写基线 isRead/readTime，破坏 Q9。CN07 改用本轮临时用户 950，相关 N3～N9 也按测试自建用户/差值隔离；保留账号只作必要业务夹具，不删除、不改密。最终临时用户均已逻辑删除。

### 9.4 DV-R6-04：F6 并发双活跃行修复（产品代码，已回归）

初版虽有活动行锁，但评价查现存行使用普通一致性读；RR 下第二事务可能沿用自己的 read-view，看不到第一事务新提交评价，从而出现双活跃行。最终为 `addFeedback` 保持完整事务，并把锁内评价查询与 DuplicateKey 重查改为 `LIMIT 1 FOR UPDATE` 当前读。F6、19/19、既有 22/22 和最终全量 55 全通过；最终 jar 与 class 哈希一致。验证范围为单 JVM 双线程 + 单 MySQL 实例，未宣称多实例压测。

### 9.5 DV-R6-05：测试清理误删 53 条历史通知（事故、修复与恢复审批）

根因、影响、修复见 §7.2。测试清理现同时限定 `bizType="activity"` 与本轮 bizId，防止数值 id 跨业务碰撞。53 个 id 在修复定向与最终全量前后均未扩大；2026-12-18 用户明确批准后已执行精确 53 id 恢复脚本（仅还原 deleteTime=NULL），生成 T-Q9.out 与基线过滤 diff：基线 alive=426、总 alive=426、426 行 id/isRead/readTime diff 为空、本轮新增物理行保留且 alive=0。

### 9.6 DV-R6-06：CN05/CF08 取证脚本断点与夹具补正（仅脚本）

CN05 首跑误用 pageSize=50，且引用了 CN08 后续会删除的旧通知；改用 pageSize=20 与专用通知 831 完成字段取证，原 40000 响应保留。CF08 断点续跑首次引用已删旧 id 得 40400，随后先刷新一条活跃评价再执行完整权限矩阵，最终全部通过。均未改产品代码，原始中间记录未覆盖。

### 9.7 DV-R6-07：CF00/CF04/CF06 三处断言校正（仅脚本）

CF00 将 avgScore 改为 Decimal 数值比较；CF04 对混合编码 MySQL 输出使用 UTF-8/GB18030 解码；CF06 将 Long 字符串 total/pages/id 归一后比较。校正只读取既有响应，不重放 HTTP、不改产品代码，校正后全部通过。证据：[T-CF-assertion-corrections.txt](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF-assertion-corrections.txt)。

### 9.8 DV-R6-08：CF05 非整数 score 的 Jackson 边界（已记录，未扩 scope）

HTTP 探针 `score=2.5` 被既有 Jackson Integer 反序列化截断为 2，随后因该探针用户无资格得到 40315；`score="x"` 无法反序列化，落入既有全局异常处理得到 50000。Service 类型边界（Integer 非空、1～5）由 F4 与常规 HTTP 40000 矩阵验证。本轮不改 pom、全局 Jackson 或 GlobalExceptionHandler；若产品要求所有小数/字符串统一 40000，应另立变更并补全局反序列化测试。

### 9.9 DV-R6-09：Q9 校验和必须按 426 个基线 id 过滤（文档/命令）

task 原命令对整个 notification 表生成 after 清单，会把本轮新增且已逻辑删除的物理行也纳入，和只含 426 行的 before 清单产生非业务差异。最终 after 以 `id IN (1…426)` 过滤，再比较 id/isRead/readTime，恢复前后及与开工基线比对均无差异；同时单独证明本轮新增 609 物理行保留、活跃残留 0（T-Q9-verify.txt）。该过滤只修正对账范围，不掩盖 53 行恢复。

### 9.10 技术债与残余边界

- **TD-19** 仍开放：可空 deleteTime 入唯一键不能给活跃行提供数据库级去重；R6 以活动行锁 + 当前读 + DuplicateKey 兜底降低风险，结构性方案归 R9。
- **TD-20** 仍开放：秒级 deleteTime 的快速删建删撞键风险不变；测试沿用跨秒 1100 ms，产品代码未加 sleep/后缀。
- 爽约 HTTP 没有伪造单独管理端端点；证据来自既有 Job 真实执行、Q7 落库行和既有 R4 幂等回归。
- 并发证据为单 JVM/单数据库，不是多实例认证；F6 已覆盖本次实际缺陷。

### 9.11 R7 交接

1. R7 权威范围为 plan-backend M9 的 `@OperationLog` 切面、日志查询与看板，不应误改为前端联调阶段；R6 的 10 个新端点和 6 类触发点纳入审计埋点，尤其 admin 群发与评价 add/delete。
2. TD-18 的补签/作废“操作人+原因”由 R7 operation_log 承接，零 DDL 边界仍需在新 plan 复核。
3. 可复用 `FeedbackPageVO` 手工分页装配、统计固定 5→1 补零、批量 IN 防 N+1、活动行锁当前读与 afterCommit 旁路；看板 SQL 不得引入 JOIN 扇出。
4. 40319 继续“只定义不抛出”，评价 add 即 upsert；通知类型新增 checkIn/credit，bizType 统一 activity、bizId=activityId。
5. R7 开工重新备份、使用新前缀，不复用 R6 已删除物理行；保留 id=1/4/5，守零 DDL/零物理删除/不 clean/不 commit，G8 不过不进 R8。

---

## 10. 三件套与证据索引

### 10.1 文档

- [R6 plan](./R6-notification-feedback-20-38-52-plan.md)
- [R6 task](./R6-notification-feedback-20-38-52-task.md)
- [R6 build](./R6-notification-feedback-20-38-52-build.md)
- [根 plan.md](file:///d:/Code/campus-activity-service-platform/plan.md)（Q9 完成后回写 v2.6）

### 10.2 构建与运行

- [最终全量测试](file:///d:/Code/campus-activity-service-platform/target/r6-full-test-final.log)
- [最终定向 19/19](file:///d:/Code/campus-activity-service-platform/target/r6-cleanup-fix-test.log)
- [既有链路 22/22](file:///d:/Code/campus-activity-service-platform/target/r6-regression.log)
- [最终 package](file:///d:/Code/campus-activity-service-platform/target/r6-package-final.log)
- [jar 冷启动与 HTTP 日志](file:///d:/Code/campus-activity-service-platform/target/r6-jar.log)
- [开工备份](file:///d:/Code/campus-activity-service-platform/target/r6-backup/casp_db-pre-r6-210233.sql)

### 10.3 HTTP/SQL 与收尾

- [HTTP/SQL 总目录](file:///d:/Code/campus-activity-service-platform/target/r6-http/)
- [通知断言](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CN-assertions.txt) / [评价断言](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF-assertions.txt) / [CF07～09 最终与中间记录](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CF07-09-assertions.txt)
- [Q1～Q7 汇总](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q1-Q7-verify.txt) / [Q8](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q8.out.txt) / [Q9 恢复前](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-before-recovery.txt) / [Q9 执行输出](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9.out.txt) / [Q9 复核](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-verify.txt) / [Q9 前后 diff](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-Q9-426-diff.txt)
- [api-docs diff](file:///d:/Code/campus-activity-service-platform/target/r6-http/api-docs-diff.txt)
- [清理汇总](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CLEANUP-summary.txt) / [物理保留](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-CLEANUP-physical.txt)
- [冻结哈希](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-COMPLIANCE-frozen.txt) / [40319 检索](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-COMPLIANCE-40319.txt)
- [最终端口](file:///d:/Code/campus-activity-service-platform/target/r6-http/T-ENV-final-ports.txt) / [凭据清理](file:///d:/Code/campus-activity-service-platform/target/r6-backup/credential-cleanup.txt)

---

## 11. 当前结论

R6 的通知 6 端点、评价 4 端点、6 类新业务通知、评价覆写/并发与公开统计均已实现并通过最终测试和 HTTP/SQL 取证；业务接口达到 **57**，全量测试达到 **55（54 执行 +1 既有 skip）**，最终 package 与 jar 冷启动成功。R6 数据有效残留为 0，物理行全保留，冻结文件、凭据清理、停机与 MySQL/Redis 环境均符合要求。

**阶段已正式闭环（G7 达成，2026-12-18）**：53 条历史通知经用户明确批准后执行精确 53 id 恢复脚本，Q9 复核 baseline alive=426、总 alive=426、426 行 id/isRead/readTime diff 为空；本轮新增 609 条通知物理行保留且 active=0。task 已全部勾选，根 plan 已回写 v2.6，允许进入 R7。

本轮未执行 DDL、物理 DELETE/TRUNCATE、`mvn clean` 或 git commit。
