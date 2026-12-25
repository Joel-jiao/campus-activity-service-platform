# DEMO 数据重置与演示内容脚本（Build）

> Plan：[DEMO-data-reset-10-04-49-plan.md](./DEMO-data-reset-10-04-49-plan.md) · Task：[DEMO-data-reset-10-04-49-task.md](./DEMO-data-reset-10-04-49-task.md)
> 执行时间：2026-12-25 10:05～10:09（Asia/Shanghai）· 执行环境：本机 dev MySQL 8.0.46 `casp_db`（`--login-path=casp`）、Redis 5.0.14.1 DB2、8101 既有 IDE 运行实例（PID 28792，未重启/未终止）

## 1. 改动文件清单

| 类型 | 路径 | 说明 |
| --- | --- | --- |
| 新增 | [sql/demo_data.sql](../../sql/demo_data.sql) | 演示内容脚本（纯 INSERT，40,759 B，SHA256 `65B57A72…3AC84E`），9 表 142 行 |
| 新增 | `doc/2026-12-25/DEMO-data-reset-10-04-49-plan.md` / `-task.md` / `-build.md` | 本轮三件套 |
| 回写 | [plan.md](../../plan.md) | 表头版本 v3.10.0→**v3.10.1**、§2.4 追加 DEMO 终态、§10 看板新增 DEMO 行、§11 新增第 28 条、§12 变更记录新增 v3.10.1 |
| 回写 | [当前项目漏洞或缺陷.md](../../当前项目漏洞或缺陷.md) | 文档版本 v1.16→**v1.17**、表头「代码基线」「当前数据基线」更新为演示基线 |
| 证据 | `target/demo-backup/casp_db-20261225-100527.sql` | 清空前全库备份，1,422,744 B，SHA256 `D839F316…BD4E5A46` |
| 证据 | `target/demo-http/T-DEMO-01-before.txt` | 清空前物理/活跃行数与备份校验 |
| 证据 | `target/demo-http/T-DEMO-02-reset.txt` | 首次 TRUNCATE 后 9 表全 0 |
| 证据 | `target/demo-http/T-DEMO-03-verify.txt` | 首次导入后 SQL 对账（17 组） |
| 证据 | `target/demo-http/T-DEMO-04-smoke.txt` | 8101 实例 API 冒烟（16 项） |
| 证据 | `target/demo-http/T-DEMO-05-final.txt` | 最终纯净基线重置与全量对账 |

未改动：业务 Java 代码、前端、`pom.xml`、`application*.yml`、`sql/create_table.sql`、`sql/bus04_unique_key_cleanup.sql` 等既有文件；未执行 DDL（无 `DROP`/`ALTER`/`CREATE`）；未 commit。

## 2. 清空与备份

- 清空前（`T-DEMO-01-before.txt`）：`user 1530/活跃 4`、`activity_category 38/9`、`activity 758/2`、`activity_sign_up 848/0`、`activity_check_in 134/0`、`student_credit_record 325/0`、`notification 1773/428`、`activity_feedback 146/0`、`operation_log 304`；Redis DB2=2（瞬态键，扫描时已消失）。
- 备份：`mysqldump --login-path=casp --default-character-set=utf8mb4 --single-transaction --routines --triggers --databases casp_db --result-file=target\demo-backup\casp_db-20261225-100527.sql`，rc=0，1,422,744 B，SHA256 `D839F31620909470023AE9D53F09A9CA0C8A84C086EB1B5602909E34BD4E5A46`。
- 清空：`SET FOREIGN_KEY_CHECKS=0; TRUNCATE TABLE` 9 表（顺序：check_in / sign_up / feedback / credit / notification / operation_log / activity / category / user）→ rc=0；9 表均 0 行（`T-DEMO-02-reset.txt`）。
- 授权说明：本轮按用户显式指令「清空所有表记录」执行物理清空，替代既往阶段流程「零物理删除」红线；备份已前置且校验可恢复。

## 3. 演示内容脚本概要

- 文件：`sql/demo_data.sql`，`SET NAMES utf8mb4; SET TIME_ZONE='+08:00'; USE casp_db;` + 9 组 INSERT（无 DDL/DELETE/TRUNCATE），固定主键，头部注明前置、账号、口径与虚构数据声明。
- 规模（142 行）：`user 10` / `activity_category 4` / `activity 13` / `activity_sign_up 34` / `activity_check_in 18` / `student_credit_record 16` / `activity_feedback 10` / `notification 22` / `operation_log 15`。
- 账号（统一 BCrypt 口令 `12345678`，沿用 `sql/create_table.sql` 种子哈希）：
  - 管理员：`admin`（超级管理员 / admin）
  - 学生：`2023010101` 张明、`2023010102` 李雪、`2023010103` 王浩、`2023010104` 刘洋、`2023010105` 陈静、`2023010106` 周涛、`2023020101` 林晓
  - 发起人：`T2026001` 王芳（校团委）、`T2026002` 李强（体育学院）
  - 手机号为虚构号段 `13800000001/101-107/201/202`，按 SEC-10 存量明文透传格式写入。
- 分类：CORE 四大类（社会实践活动/社团活动/素质教育活动/劳动教育活动，均启用）。
- 活动状态分布（以 2026-12-25 为基线）：已结束 6（status=3，2025-2026 第二学期 ×1 + 2026-2027 第一学期 ×5）、进行中 1（status=2，2026-12-20～12-31）、已通过 3（status=1：OPEN×2〔id 7/12〕+ PREVIEW×1〔id 8〕）、待审核 1（status=0，id 9）、已驳回 1（status=4，id 10）、已取消 1（status=5，id 11）；`needAudit=1` 2 条（id 4/7）。
- 属性覆盖：A/B/C/D/STUDY_HOURS 全 5 值；学年学期覆盖 2025-2026 第二学期、2026-2027 第一学期、2026-2027 第二学期。
- 报名状态分布：0（待审核）1 / 1（已通过）3 / 2（已取消）5 / 3（已签到）18 / 4（爽约）6 / 5（已驳回）1；每活动 `currentParticipants` = 有效报名数（status IN 0,1,3）。
- 签到 18 条与报名 status=3 一一对应（`signUpId` 关联），覆盖扫码/手动/定位/补签与正常/迟到/补签；学分 16 条仅发放给已签到学生（A 5/B 3/C 3/D 3/STUDY_HOURS 2），类型/额度/学年学期与活动一致；评价 10 条仅由已签到学生提交；通知 22 条（6 类型，未读 10 / 已读 12）；操作日志 15 条（不含口令明文）。
- 综测演示：张明 `2026-2027 第一学期` A=2.00/B=3.00/C=2.50/D=2.00 → 总评 **2.40**；`2025-2026 第二学期` A=2.00 → **0.70**。

## 4. 验证结果

### 4.1 API 冒烟（`T-DEMO-04-smoke.txt`，8101 既有实例）

| # | 校验项 | 结果 |
| --- | --- | --- |
| 1 | 管理员 `admin` 登录（12345678） | `code=0`，id=1，role=admin，返回 `loginToken` |
| 2 | `GET /api/activityCategory/list` | `code=0`，4 条（四大类） |
| 3 | `POST /api/activity/list/page/vo` 默认 | `code=0`，total=3（ids 12,8,7） |
| 4 | 公开列表 `2026-2027 + 第一学期` | `code=0`，total=2（ids 12,7） |
| 5 | 公开列表 `signUpState=PREVIEW` | `code=0`，total=1（id 8 社团招新嘉年华） |
| 6 | 公开列表 `signUpState=OPEN` | `code=0`，total=2（ids 12,7） |
| 7 | `GET /api/activity/get/vo?id=2` | `code=0`，B 类科学文化素质/校团委/2026-2027 第一学期/current=3/max=120/remaining=117/applyTime 正常 |
| 8 | 学生 `2023010101` 登录 | `code=0`，id=2 张明，role=user |
| 9 | `GET /api/studentCredit/my/summary` | `code=0`，totalCredit=15.50，totalCount=6，A=4.00(2)/B=3.00(1)/C=2.50(1)/D=2.00(1)/STUDY_HOURS=4.00(1) |
| 10 | `POST /api/studentCredit/my/comprehensive/page/vo` | `code=0`，2 行：2026-2027 第一学期 **2.40**、2025-2026 第二学期 **0.70** |
| 11 | `POST /api/studentCredit/my/activityScore/page/vo` | `code=0`，5 行（活动 1/2/3/4/13） |
| 12 | `GET /api/notification/unread/count` | `code=0`，unread=3 |
| 13 | `POST /api/activity/my/list/page/vo`（学生） | `code=0`，total=0（该学生非发起人，符合预期） |
| 14 | `POST /api/user/list/page/vo`（admin） | `code=0`，total=10 |
| 15/16 | 管理员/学生 logout | `code=0`，data=true |

冒烟后 Redis DB2 残留 0（token 已通过 logout 释放 + 复核）；冒烟额外写入的登录/登出操作日志已由 T6 最终重置清除。

### 4.2 最终洁净基线（`T-DEMO-05-final.txt`，2026-12-25 10:09:00）

- 再次 TRUNCATE 9 表（zero_check=0）→ 重新导入 `sql/demo_data.sql`（rc=0）→ 行数 `10/4/13/34/18/16/10/22/15` 与预期一致；逻辑删除残留全 0；AUTO_INCREMENT 均为 max+1（user 11 / category 5 / activity 14 / signup 35 / checkin 19 / credit 17 / feedback 11 / notification 23 / log 16）。
- 名额对账：13 个活动 `currentParticipants` 全部等于有效报名数（差异 0 行）。
- 签到对账：5 项异常计数全 0（status=3 无签到 0、签到对应报名非 3 为 0、活动/用户错配 0、孤儿签到 0、签到总数-已签到报名数 0）。
- 学分对账：3 项异常计数全 0；已发放活动（1/2/3/4/5/13）已签到数与学分记录数分别 3/3、3/3、3/3、3/3、2/2、2/2 一致。
- 评价对账：3 项异常 0；孤儿关联 9 项全 0；活动时间窗与 Job 兼容性 8 项全 0（`status 1 已到开始时间` 0、`status 2 已过结束` 0、`status 3 结束在未来` 0、爽约 Job 候选 0、`ActivityStatusJob` 两段候选 0、`SignUpAbsentJob` 候选 0）。
- 通知未读：合计 10（张明 3/李雪 2/王浩 1/刘洋 0/陈静 1/周涛 1/王芳 1/李强 0/林晓 1），与脚本设定一致。
- Redis DB2 键数 0；脚本 SHA256 `65B57A7259CBB49AE4D754853C394DECE27F0DEDB53CE5C551F66F48363AC84E`。

## 5. 偏差与处理

| 编号 | 现象 | 处理 |
| --- | --- | --- |
| DV-DEMO-01 | 首版冒烟脚本未取到 token（字段名应为 `data.loginToken` 而非 `data.token`），且 PowerShell 5 无 BOM 脚本中文变 ANSI 导致筛选 `第一学期` total=0、响应中文乱码 | 改为 UTF-8 BOM 脚本 + `Invoke-WebRequest` 手工 UTF-8 解码 + `data.loginToken`，复跑 16 项全通过；仅影响脚本，不影响库数据 |
| DV-DEMO-02 | 冒烟登录在 `operation_log` 新增 4 条、Redis 产生临时 token | 冒烟账号全部 logout；随后 T6 再次 TRUNCATE + 重新导入，最终基线 `operation_log=15`、Redis DB2=0 |
| DV-DEMO-03 | 首次最终证据中 `information_schema.TABLES.AUTO_INCREMENT` 显示旧缓存值（402/31/…） | MySQL 8 统计缓存所致；加 `SET SESSION information_schema_stats_expiry=0` 重新生成 `T-DEMO-05-final.txt`，实测自增均为 max+1 |
| DV-DEMO-04 | 首次 `T-DEMO-03-verify.txt` 中未读通知说明文案预期行写错（标注张明2/李雪3 等） | 已更正 SQL 标签（实际张明3/李雪2…合计 10），并在最终 `T-DEMO-05-final.txt` 输出正确口径；库数据未变 |
| DV-DEMO-05 | 8101 为 IDE 既有运行实例，未由本轮启动/重启；其定时任务持续运行 | 演示时间窗与 Job 严格兼容，最终对账 Job 候选全 0；未终止用户进程 |

## 6. 回滚方式

```powershell
& 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe' --login-path=casp --default-character-set=utf8mb4 casp_db -e "source d:/Code/campus-activity-service-platform/target/demo-backup/casp_db-20261225-100527.sql"
```

（备份为 `--databases casp_db` 全量转储，含 9 表结构与清空前 5,914 行物理数据；恢复后建议复核活跃行数 `user=4/activity=2/category=9/notification=428/operation_log=304`。）
