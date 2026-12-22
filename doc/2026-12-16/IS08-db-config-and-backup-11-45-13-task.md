# IS-08 数据库配置修复 + 凭据安全备份 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R0 追加轮 |
| 主题 | `IS08-db-config-and-backup` |
| 时间戳 | 2026-12-16 11-45-13 |
| 依据 | `IS08-db-config-and-backup-11-45-13-plan.md` |
| 出口判据 | V1–V5 全通过 |

---

## 1. 执行顺序

```
T1 改配置 → V1 静态核对 → V2 test profile 实跑 → V3 prod profile 实跑
                                  ↓
T2 生成 my.cnf → T3 mysqldump → T4 校验和 + 表数核对 → T5 删除 my.cnf
                                  ↓
T6 默认 profile 冒烟回归 → T7 产出 build 文档
```

---

## 2. 任务清单

### T1 修复两个 profile 的数据库配置（IS-08）

- [ ] `src/main/resources/application-test.yml`
  - `url: jdbc:mysql://localhost:3306/my_db` → `url: jdbc:mysql://localhost:3306/casp_db`
  - `password: 123456` → `password: password`
- [ ] `src/main/resources/application-prod.yml`
  - 同上两处
- [ ] 顺带核对 `username` 均为 `root`（与实际实例一致），不改其他段落

### V1 静态核对

```powershell
Select-String -Path src\main\resources\application*.yml -Pattern "jdbc:mysql"
# 期望：三处均为 casp_db
Select-String -Path src\main\resources\application*.yml -Pattern "my_db"
# 期望：0 命中
```

- [ ] 三处 `casp_db`；`my_db` 0 命中

### V2 `test` profile 实跑

```powershell
java -jar target\springboot-init-0.0.1-SNAPSHOT.jar --spring.profiles.active=test
```

- [ ] 启动成功（8101）
- [ ] 登录 `admin/123456` 返回 `code=0`（证明真连上 `casp_db`）

### V3 `prod` profile 实跑

```powershell
java -jar target\springboot-init-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

- [ ] 启动成功；登录返回 `code=0`
- [ ] 若因 knife4j basic / ES 段失败 → 记录真实错误，不掩盖

### T2 生成凭据文件（仓库外）

- [ ] `C:\Users\joel\casp-backup\my.cnf`，内容形如：

```ini
[client]
host=127.0.0.1
port=3306
user=root
password=<从 application.yml 读取，不回显>
```

- [ ] 口令通过脚本从 `application.yml` 提取，**不在命令行明文出现**

### T3 执行备份

```powershell
mysqldump.exe --defaults-extra-file=<my.cnf路径> --databases casp_db --result-file=<产物路径>
```

- [ ] `C:\Users\joel\casp-backup\casp_db_20261216_1145.sql` 生成
- [ ] 退出码 0；文件大小 > 0

### T4 产物校验

- [ ] 记录文件大小与 SHA256
- [ ] `SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='casp_db'` = 9
- [ ] 备份文件内 `CREATE TABLE` 出现次数 = 9

### T5 删除凭据文件

- [ ] `my.cnf` 已删除，`Test-Path` 返回 False
- [ ] `git status` 无新增凭据类文件

### T6 默认 profile 回归

- [ ] `java -jar ...`（dev 默认）启动成功、登录 `code=0` —— 确认改动未波及公共配置

### T7 产出 build 文档

- [ ] `IS08-db-config-and-backup-11-45-13-build.md`，含 V1–V5 实测证据、偏差、IS-18 登记
- [ ] 回填 R0 build 文档的 A9 与 IS-08 状态（两处小改）

---

## 3. 禁止事项

1. 不改 `application.yml`（公共配置的库名与凭据已是正确的）
2. 不改 `spring.redis` / `spring.elasticsearch` 段（R1 / R9 归属）
3. 不新增依赖、不改业务代码
4. 不在命令行、日志、文档中写出数据库明口令
5. 备份文件与 `my.cnf` 均不得进入仓库
