# 活动预告分页验证数据（50 条）· 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DATA-preview50-09-25-27 |
| 日期 | 2026-12-28 |
| 结论 | 已备份并追加 50 条活动预告测试数据；活动预告共 51 条（6 页）；接口与 H5 翻页实测通过；未改代码、未 DDL、未物理删除、未 commit |

## 1. 数据写入

- 备份：`target/preview50/backup/casp_db-20261228-092100.sql`（`mysqldump` 成功，`Dump completed`）
- 插入：`activity` 新增 50 行（标题前缀 `FX 分页测试·`，`notes='分页测试数据，可逻辑删除'`，`status=1`，`deleteTime IS NULL`）
- 字段分布：`categoryId` 1~4 各 12/13 条；`activityAttr` A/B/C/D/STUDY_HOURS 各 10 条；`organizerId` 3（王老师/校团委）与 10（李强/校学生会）各 25 条；`signUpStartTime` 2027-04-02～2027-05-21；`maxParticipants` 含 1 条 0 人及 20/30/40/50/60
- 临时 SQL 文件已删除

## 2. 验证

| 验证项 | 结果 |
| --- | --- |
| DB 统计 | activity 总计 65（逻辑删除 2）、有效 63；活动预告 `status=1 AND signUpStartTime > NOW()` = **51**；`FX 分页测试%` = **50** |
| 接口分页 | `POST /activity/list/page/vo`（`signUpState=PREVIEW, pageSize=10`）：page1 total=51、10 条、首行「FX 分页测试·创新创业沙龙 50」；page2 total=51、10 条、首行「FX 分页测试·创新创业沙龙 40」 |
| H5 实测（CDP 无头 Chrome） | 登录后活动页：`共 51 条`、`1/6`、10 行；点击「下一页」后 `2/6`、10 行、首行变为「FX 分页测试·创新创业沙龙 40」；`上一页` 在第 1 页为禁用态 |

## 3. 后续清理（逻辑删除）

```sql
UPDATE `casp_db`.`activity`
SET `deleteTime` = NOW(), `updateTime` = NOW()
WHERE `activityTitle` LIKE 'FX 分页测试%' AND `deleteTime` IS NULL;
```
