# 活动预告分页验证数据（50 条）· 任务书（Task）

- [x] T0 查询基线：activity 共 15 条、活动预告 1 条、当前时间 2026-12-28。
- [x] T1 备份：`mysqldump --login-path=casp --default-character-set=utf8mb4` 备份至 `target/preview50/backup/casp_db-20261228-092100.sql`。
- [x] T2 插入：生成临时 SQL（`%TEMP%\insert_preview50.sql`）执行，写入 50 条 `FX 分页测试·...` 预告活动，`deleteTime IS NULL`，执行后删除临时文件。
- [x] T3 校验：DB 预告 51 条、FX 测试数据 50 条；接口 PREVIEW 第 1/2 页各 10 条且首行不同；H5 实测分页 1/6 → 2/6、首行从「创新创业沙龙 50」变为「创新创业沙龙 40」；dev server 已停止。
- [x] T4 文档与 plan 回写。
