# 初始化脚本补充 host 初始账号 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-host-seed-21-59-13 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./SQL-host-seed-21-59-13-plan.md)（D-0～D-3） |
| 出口 | G-SEED-1～G-SEED-3 全部达成；host 初始账号已写入脚本种子；未执行脚本、未写库、未 commit |

---

## T0 基线

- [x] T0.1 记录 `git log --oneline -1`、`git status --short`。
- [x] T0.2 读取 `sql/create_table.sql` L327-340（种子说明 + `user` 种子 + `AUTO_INCREMENT`）与 L365-366 收尾说明。
- [x] T0.3 只读观测数据库：本机 MySQL `SHOW DATABASES` 当前无 `casp_db`（本轮不触碰数据库）。

## T1 脚本修改

- [x] T1.1 种子 `INSERT INTO user` 追加 id=3 `host` 初始账号（`host` / BCrypt 12345678 / host / T2026001 王老师 / 校团委 / 团委办公室 / 13800000001 / 示例活动发起人）。
- [x] T1.2 `ALTER TABLE user AUTO_INCREMENT` 3→4。
- [x] T1.3 种子说明注释更正为 BCrypt 12345678 并列出 3 个初始账号。
- [x] T1.4 收尾说明更新为 3 个初始账号 + 4 个活动分类 + 2 条示例活动。
- [x] T1.5 不改表结构、其他种子、头部说明与迁移提示、Java/前端代码。

## T2 验证

- [x] T2.1 解析种子 `INSERT`：3 行、每行 10 值、id 1/2/3 唯一、角色 admin/user/host、哈希 60 字符、账号无重复。
- [x] T2.2 复核 `AUTO_INCREMENT = 4` 与收尾说明文本。
- [x] T2.3 `git diff` 确认改动仅限种子段与收尾说明；未执行脚本、未写库、未 commit。

## T3 文档与回写

- [x] T3.1 落盘三件套（plan/task/build）。
- [x] T3.2 回写根 `plan.md`：表头版本/当前阶段、§2.1、§2.4、§10、§12。
- [x] T3.3 清理临时校验脚本，确认仓库无多余临时文件。
