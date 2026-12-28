# 初始化脚本补充 host 初始账号 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-host-seed-21-59-13 |
| 日期 | 2026-12-27 |
| 依据 | [plan](./SQL-host-seed-21-59-13-plan.md)（D-0～D-3）· [task](./SQL-host-seed-21-59-13-task.md) |
| 入口基线 | `sql/create_table.sql` 种子 `user` 2 行（admin/user），`AUTO_INCREMENT=3`；本机 MySQL 当前无 `casp_db`（只读 `SHOW DATABASES` 确认） |
| 出口结论 | **G-SEED-1～G-SEED-3 全部达成**；种子新增 id=3 `host` 初始账号，`AUTO_INCREMENT=4`；仅改仓库脚本，未执行脚本/未写库/未 commit |

---

## 0. 门禁对照（G-SEED-1～G-SEED-3）

| 门禁 | 结论 | 证据 |
| --- | --- | --- |
| **G-SEED-1** 种子行与角色 | ✅ 达成 | 临时校验脚本输出：`rows: 3`、`ids_unique: True`、`roles: ["'admin'", "'user'", "'host'"]`、`auto_increment: 4` |
| **G-SEED-2** 值数与格式 | ✅ 达成 | `columns: 10`；每行 `row_values=10`；`accounts_unique: True`；口令哈希 `$2a$10$` 前缀且 60 字符；`SEED_CHECK_OK=True` |
| **G-SEED-3** 范围与合规 | ✅ 达成 | `git diff` 本轮仅种子说明/种子 `INSERT`/`AUTO_INCREMENT`/收尾说明；未执行 `sql/create_table.sql`、未创建/恢复数据库、未 DML、未 commit；三件套落盘 + 根 `plan.md` 回写 |

---

## 1. 实际改动文件清单与要点

### 1.1 脚本

| 文件 | 改动要点 |
| --- | --- |
| [sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L327-L343) | ① 种子说明注释更正：口令哈希为 BCrypt（明文 `12345678`，60 字符），并列出 3 个初始账号（`admin` 管理员 / `2023010101` 示例普通学生 / `host` 示例活动发起人）；② 种子 `INSERT INTO user` 新增 id=3：`('host', BCrypt, '示例活动发起人', 'host', 'T2026001', '王老师', '校团委', '团委办公室', '13800000001')`；③ `ALTER TABLE user AUTO_INCREMENT = 3` → `4` |
| [sql/create_table.sql](file:///d:/Code/campus-activity-service-platform/sql/create_table.sql#L369) | 收尾说明同步：`写入 1 管理员 + 1 示例普通学生 + 1 示例活动发起人(host)、4 个活动分类、2 条示例活动`（同时修正原「5 个活动分类」与实际 4 条 `INSERT` 不符） |

未改动：表结构定义、`userRole` 注释、其他表种子数据、头部修订说明、迁移提示、Java/前端代码、`sql/demo_data.sql`。

### 1.2 文档

| 文件 | 改动要点 |
| --- | --- |
| [doc/2026-12-27/SQL-host-seed-21-59-13-plan.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-host-seed-21-59-13-plan.md)（新增） | D-0～D-3、G-SEED-1～3、回滚 |
| [doc/2026-12-27/SQL-host-seed-21-59-13-task.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-host-seed-21-59-13-task.md)（新增） | T0 基线 / T1 脚本修改 / T2 验证 / T3 回写 |
| [doc/2026-12-27/SQL-host-seed-21-59-13-build.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-27/SQL-host-seed-21-59-13-build.md)（新增） | 本文件 |
| [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) | 表头版本 v3.10.9→**v3.10.10**、当前阶段追加；§2.1 新增行；§2.4 追加终态；§10 新增看板行；§12 新增 v3.10.10 记录 |

---

## 2. 验证输出（临时脚本 `%TEMP%\seed_verify.py`）

```
columns: 10 ['id', 'userAccount', 'userPassword', 'userProfile', 'userRole', 'studentNo', 'userName', 'userCollege', 'userClass', 'userPhone']
row_values=10 id=1 account='admin' role='admin' pwd_len=60
row_values=10 id=2 account='2023010101' role='user' pwd_len=60
row_values=10 id=3 account='host' role='host' pwd_len=60
rows: 3 ids_unique: True accounts_unique: True
roles: ["'admin'", "'user'", "'host'"]
auto_increment: 4 expected_next: 4
SEED_CHECK_OK=True
```

---

## 3. 约束、环境观察与边界

- **仅脚本改动**：未执行 `sql/create_table.sql`、未执行任何 DDL/DML、未创建/恢复数据库、未 commit。
- **环境观察**：本轮只读查询本机 MySQL（`mysql --login-path=casp -e "SHOW DATABASES"`）时发现 **`casp_db` 当前不存在**（仅 `information_schema`、`joel_ai_code_mother`、`mysql`、`performance_schema`、`sys`）；本轮未对数据库做任何操作。最近一次全库备份仍在 `target/sql-unify/backup/casp_db-20261227-214500.sql`（962,563 B，SHA256 `E83E96D4…8B1C`）。
- 因 `casp_db` 不存在，本轮无法对脚本执行结果做现库比对；已通过语法结构解析（3 行 × 10 值、角色/哈希/唯一性/自增）验证。
- 临时校验脚本 `%TEMP%\seed_verify.py` 已删除，仓库无多余临时文件。
