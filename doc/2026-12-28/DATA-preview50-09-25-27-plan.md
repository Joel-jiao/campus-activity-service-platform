# 活动预告分页验证数据（50 条）· 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | DATA-preview50-09-25-27 |
| 日期 | 2026-12-28 |
| 依据 | 用户要求：新增 50 个预告活动看看分页效果 |
| 范围 | 仅向当前本地库 `casp_db.activity` 追加 50 条「活动预告」测试数据；不改代码、不改表结构、不物理删除 |
| 判定条件 | 活动预告 = `deleteTime IS NULL AND status = 1 AND signUpStartTime > NOW()`；原库仅 1 条预告，追加后 51 条 → 每页 10 条共 6 页 |

## 决策与安全约束

| 编号 | 决策 |
| --- | --- |
| D-0 | 写库前先 `mysqldump` 备份到仓库外独立目录 `target/preview50/backup/casp_db-20261228-092100.sql` |
| D-1 | 50 条数据标题统一 `FX 分页测试·...` 前缀，`notes='分页测试数据，可逻辑删除'`，`deleteTime IS NULL`；后续清理仅用 `UPDATE activity SET deleteTime = NOW() WHERE activityTitle LIKE 'FX 分页测试%'` 逻辑删除 |
| D-2 | 字段真实可筛选：`status=1`、`signUpStartTime` 为 2027-04-02～2027-05-21（未来）、`signUpEndTime` 晚 10 天、`schoolYear=2026-2027`、`semester=第二学期`、`categoryId` 1~4 轮转、`activityAttr` A/B/C/D/STUDY_HOURS 轮转、`organizerId` 3/10 交替、`maxParticipants` 含 0 与 20~60 |
| D-3 | 不执行 DDL、不物理删除；执行后删除临时 SQL 文件；不 commit |

## 门禁

| 门禁 | 标准 |
| --- | --- |
| G-D1 | 备份文件存在且非空、含 `Dump completed` |
| G-D2 | 新增 50 条，活动预告总数 51（原 1 + 新 50） |
| G-D3 | 接口 `/activity/list/page/vo`（`signUpState=PREVIEW`）第 1/2 页均返回 10 条且首行不同；H5 实测分页 1/6 → 2/6、首行变化 |
