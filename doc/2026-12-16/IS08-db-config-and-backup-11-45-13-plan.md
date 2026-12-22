# IS-08 数据库配置修复 + 凭据安全备份 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R0 追加轮（闭环 R0 遗留两项：A9 备份、IS-08 配置） |
| 主题 | `IS08-db-config-and-backup` |
| 时间戳 | 2026-12-16 11-45-13 |
| 触发 | 用户指令：先修复 IS-08 的数据库配置问题，再改用 `--defaults-extra-file` 方式执行备份 |
| 出口判据 | ① 两个 profile 均指向 `casp_db` 且能真实连库跑通登录；② `casp_db` 全量备份产物存在且校验和可核；③ 仓库内不出现新增明文凭据 |

---

## 1. 现状核对（实测）

| 项 | 事实 |
| --- | --- |
| `application.yml`（公共） | `url: jdbc:mysql://localhost:3306/casp_db`，`username: root`，`password: password` |
| `application-test.yml` | `url: jdbc:mysql://localhost:3306/my_db`，`password: 123456` |
| `application-prod.yml` | `url: jdbc:mysql://localhost:3306/my_db`，`password: 123456`，`log-impl: ''`，knife4j basic 开启 |
| 实际可连实例 | `127.0.0.1:3306`，库 `casp_db`，账号 `root / password`（R0 已完成登录冒烟） |
| 结论 | test/prod 两个 profile **双重错误**：库名错（`my_db` 不存在）+ 口令错（`123456` ≠ `password`），任一都导致以该 profile 启动即失败 |

> 由此修正 R0 build 文档对 IS-08 的描述：不只"库名指向 my_db"，而是"以 test/prod profile 启动必然失败"。修复必须同时对齐库名与口令，否则只改库名仍连不上。

---

## 2. 方案

### 2.1 IS-08 修复范围

| 文件 | 改动 | 理由 |
| --- | --- | --- |
| `application-test.yml` | `url` → `jdbc:mysql://localhost:3306/casp_db`；`username/password` → `root/password` | 与公共配置及实库一致，本地测试 profile 可真实运行 |
| `application-prod.yml` | `url` → `jdbc:mysql://localhost:3306/casp_db`；`username/password` → `root/password` | 同上；当前无独立生产库，保持"可运行"优先 |

**不做**（避免扩大范围）：

- 不改 `spring.redis` / `spring.elasticsearch` 段 —— Redis 启用属 R1，ES 决策属 R9；
- 不改 `knife4j.basic`、`log-impl` 等与环境无关的差异；
- 不引入 Spring Cloud Config / 配置中心。

**登记为遗留**（不静默处理）：

- IS-18：`application-prod.yml` 的数据库口令为明文硬编码。生产上线前必须外部化（环境变量或 `--spring.datasource.password` 注入），归 R9；本轮仅保证"不再指向错误库"。

### 2.2 备份方案（`--defaults-extra-file`）

不把口令写进命令行，改为：

1. 在**仓库外**目录 `C:\Users\joel\casp-backup\` 生成 `my.cnf`（`[client]` 段，含 user/password/host/port）；
2. 口令由脚本从 `application.yml` 读取后写入，**不在命令行与对话中回显明文**；
3. `mysqldump --defaults-extra-file=my.cnf --databases casp_db --result-file=...`；
4. 记录产物大小与 SHA256；
5. **用后立即删除 `my.cnf`**（凭据不长期驻留磁盘）。

产物落位：`C:\Users\joel\casp-backup\casp_db_20261216_1145.sql`，不入 Git（位于仓库外）。

---

## 3. 验证方案（关键：不能只改不验）

| 编号 | 验证项 | 手段 |
| --- | --- | --- |
| V1 | 静态一致性 | 三个 yml 的 `datasource.url` 均含 `casp_db`；`my_db` 全仓 0 命中 |
| V2 | `test` profile 可运行 | `java -jar ... --spring.profiles.active=test` 启动成功 + 登录返回 `code=0` |
| V3 | `prod` profile 可运行 | 同上，`--spring.profiles.active=prod` |
| V4 | 备份可核 | 文件存在、大小 > 0、SHA256 记录；`CREATE TABLE` 语句数 = 9 |
| V5 | 凭据不落仓 | `git status` 无新增凭据文件；`my.cnf` 已删除 |

> V2/V3 必须真起进程：本次错误的本质是"配置指向不存在的库/错误口令"，只有真实连库才能证伪。

---

## 4. 风险与回滚

| 风险 | 应对 |
| --- | --- |
| 改 yml 后 dev 默认启动受影响 | 只改 test/prod 两文件，`application.yml` 不动；V2/V3 通过后再跑一次默认 profile 冒烟 |
| prod profile 启动时 knife4j basic/ES 段引发额外失败 | 失败即视为本轮未通过，回退 prod 改动并在 build 文档说明（不掩盖） |
| `my.cnf` 残留口令 | 备份完成后立即删除并核验文件不存在 |
| 备份文件误入 Git | 落位在仓库外，`git status` 复核 |

回滚：两文件 `git checkout --` 即可；备份为新增文件，无需回滚。

---

## 5. 产出

- `doc/2026-12-16/IS08-db-config-and-backup-11-45-13-plan.md`（本文）
- `doc/2026-12-16/IS08-db-config-and-backup-11-45-13-task.md`
- `doc/2026-12-16/IS08-db-config-and-backup-11-45-13-build.md`
