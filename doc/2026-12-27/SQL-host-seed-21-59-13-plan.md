# 初始化脚本补充 host 初始账号 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | SQL-host-seed-21-59-13 |
| 日期 | 2026-12-27 |
| 依据 | 用户指令：`sql/create_table.sql#L335-340` host 也要添加一个初始账号 |
| 类型 | 初始化脚本种子数据补充（仅仓库文件，不动数据库） |
| 现状 | `sql/create_table.sql` 种子 `user` 仅 2 行：id=1 `admin`（admin）、id=2 `2023010101`（user），`AUTO_INCREMENT=3`；缺少 `host` 角色初始账号。另：核对时发现本机 MySQL 当前无 `casp_db` 库（21:59 只读查询 `SHOW DATABASES` 未列出，最近备份 `target/sql-unify/backup/casp_db-20261227-214500.sql` 962,563 B 仍在） |

---

## 1. 决策

| 编号 | 决策 | 说明 |
| --- | --- | --- |
| D-0 | 写库安全 | 仅修改仓库文件 `sql/create_table.sql`；**不执行**该脚本、不创建/恢复数据库、不执行任何 DDL/DML、不 commit |
| D-1 | host 初始账号 | 在种子 `INSERT INTO user` 追加 id=3：`userAccount='host'`、`userRole='host'`、口令哈希沿用既有 BCrypt（明文 `12345678`）、`userProfile='示例活动发起人'`、`studentNo='T2026001'`、`userName='王老师'`、`userCollege='校团委'`、`userClass='团委办公室'`、`userPhone='13800000001'` |
| D-2 | 自增与注释同步 | `ALTER TABLE user AUTO_INCREMENT` 3→4；种子说明注释更正为 BCrypt（明文 12345678）并列出 3 个初始账号；文件尾部「初始化完成」说明同步为 1 管理员 + 1 示例普通学生 + 1 示例活动发起人(host)、4 个活动分类、2 条示例活动 |
| D-3 | 不改项 | 不改表结构定义、其他表种子数据、脚本头部修订说明与迁移提示；不改 Java/前端代码 |

## 2. 门禁

| 门禁 | 判定标准 |
| --- | --- |
| G-SEED-1 | 种子 `user` 共 3 行，id 1/2/3 唯一，`userRole` 依次 `admin`/`user`/`host`，`AUTO_INCREMENT = 4` |
| G-SEED-2 | 每行值个数与列清单 10 列一致；口令哈希为 BCrypt 60 字符；`userAccount` 无重复；脚本其余部分零改动 |
| G-SEED-3 | 三件套落盘 + 根 `plan.md` 回写；未执行脚本/未写库/未 commit |

## 3. 回滚

`git checkout -- sql/create_table.sql` 前先保留本轮其他改动（仅种子段），或手工删除 id=3 行并将 `AUTO_INCREMENT` 改回 3。
