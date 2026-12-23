# SEC-03 git 历史 `dump.rdb` 会话令牌处置（历史重写 + 远端同步 + Redis 防复发）· 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | **SEC-03 中优先级漏洞修复**（总纲 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.3 → **v3.9.4**；交付规程 `.trae/skills/casp-stage-workflow`） |
| 主题前缀 | `SEC-03-git-history-08-59-36`（plan / task / build 共用） |
| 落盘目录 | `doc/2026-12-23/` |
| 编写时间 | 2026-12-23 08-59-36 |
| 入口条件 | SEC-01（v3.9.2）、SEC-02（v3.9.3）已完成；工作区含 SEC-01/SEC-02 未提交改动（4 后端源码 + 2 新配置/测试 + 文档/三件套）；远端 `origin/feature/p0-baseline = 98bf277`（含 `dump.rdb` 的初始提交）；GitHub 仓库为 **public**、0 fork、默认分支 `feature/p0-baseline` |
| 出口门禁 | **G-SEC3-1～5**（见 §1.2） |
| 本轮交付 | plan → task → build 三件套 + 本地/远端历史重写（`dump.rdb` 彻底移除）+ 本地残留清理 + Redis 关闭 RDB 快照防复发 + README/漏洞清单/根 plan 回写（**不 commit 新增工作区改动**） |
| 上游交接 | [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-03 · [P0 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/P0-defects-22-15-22-build.md) §9 DV-P0-05 · [F6 build](file:///d:/Code/campus-activity-service-platform/doc/2026-12-22/F6-release-readiness-21-23-57-build.md) |

---

## 0. 提请评审的决策点（用户已明确指令“按建议继续修复 SEC-03”，以下为默认口径）

| 编号 | 决策点 | 事实/冲突 | 本 plan 默认方案 |
| --- | --- | --- | --- |
| D-0 | 工作区与数据安全 | 当前工作区有 SEC-01/SEC-02 未提交改动（含未跟踪文档/新 Java 文件），`git filter-branch` 要求工作树干净；本轮不涉及 DB/DDL | 先 `git stash push --include-untracked` 暂存全部未提交/未跟踪工作区改动（`target/`、`dump.rdb` 等忽略文件不受影响）；记录重写前全部 SHA；历史重写后 `git stash pop` 恢复并核对文件完整；零 DDL、无 DB 写入、不动 MySQL/账号数据；不保留任何包含旧 blob 的备份分支/包 |
| D-1 | 历史重写手段 | 远端/本地 history 中 `dump.rdb` blob `08fd9161…f154b` 出现在提交 `98bf277`（添加）与 `4e9985c`（移出索引/删除），后续 7 个本地提交（`4e9985c`～`d438dde`）均包含该 blob；`git-filter-repo`/`bfg` 未安装，`git filter-branch` 可用（git 2.55） | 使用内置 `git filter-branch --index-filter 'git rm --cached --ignore-unmatch dump.rdb' --prune-empty -- --branches` 重写本地所有分支（`feature/p0-baseline` 及无 `dump.rdb` 的祖先 `main`/`3173ee8` 期望不变）；删除 `refs/original`、清空 reflog、删除旧远端跟踪引用、`git gc --prune=now --aggressive` 彻底清除旧提交与 blob；记录旧→新 SHA 映射写入 build |
| D-2 | 远端同步（force push） | 远端 `origin` = 公开 GitHub 仓库 `https://github.com/Joel-jiao/campus-activity-service-platform.git`；`ls-remote` 仅有 `refs/heads/feature/p0-baseline = 98bf277`（HEAD 指向它），API 实测旧提交 `200` 可访问、0 fork、public；SEC-03 建议①明确“若仓库已推送：清理历史并强制更新远端” | **强制更新远端 `feature/p0-baseline`**（`git push --force origin feature/p0-baseline`，非 main/master）；推送后核对 `git ls-remote origin`（HEAD 与 branch 均为新 SHA、无旧 SHA），并用 GitHub API 复查旧 commit（期望 404/422；若 GitHub 短时缓存仍 200 则如实登记并说明等待/联系 GitHub Support 清缓存）；不推送本地 `main`；不保留旧远端跟踪引用 |
| D-3 | 本地残留与防复发 | 仓库根仍有未跟踪且被 `.gitignore` 忽略的 `dump.rdb`（477 B，含 `casp:auth:token:*` 3 个 + `casp:wx:sess:idx:*` 3 个，时间 2026-12-21）；本机 Redis 现从 `C:/Users/joel/redis/bin` 运行（不在仓库内），但 `redis.windows.conf` 仍启用 `save 900 1 / 300 10 / 60 10000`（三个 save 点），若从仓库目录启动仍会写回根目录 | ① DeleteFile 删除仓库根 `dump.rdb`；② 运行期 `redis-cli CONFIG SET save ""` 关闭 RDB 快照，并修改 `C:/Users/joel/redis/bin/redis.windows.conf` 将三个 `save` 行替换为 `save ""`（持久化配置；若沙箱拒绝写该外部路径则记录边界并保留运行期设置+README 指引）；③ 保持 `.gitignore` 的 `dump.rdb`；④ README「本地运行」补一句 Redis 启动目录须在仓库外且本机 Redis 已关闭 RDB 快照，避免复发 |
| D-4 | 令牌有效性与 TTL | 当前 Redis DB1/DB2=0，旧 `dump.rdb` 中的 token 已不在 Redis（无法重放）；仓库根 `dump.rdb` 删除后本地不再有可恢复载体；历史重写后远端不再有 blob；TTL 默认 7 天影响登录体验，属产品决策 | 不修改 token 代码/TTL（保持 604800s）；在 build 与漏洞清单注明“旧令牌已失效（Redis 无对应键）+ 历史与本地载体均已清除”；保留“缩短 TTL”作为后续可选加固（不新增编号，或并入 SEC-03 关闭说明） |
| D-5 | 文档回写与验证边界 | 重写后 `98bf277`/`4e9985c`/`3f99d43`/`4f17920`/`129728a`/`59c5b33`/`c97ada8`/`d438dde` 历史 SHA 均变更；历史三件套/证据仍引用旧 SHA；本轮无代码改动，不需要 mvn 测试/打包 | 根 plan v3.9.3→**v3.9.4**（表头、§2.2-11、§2.3、§2.4、§7、§8.1、§10、§11、§12）；漏洞清单 v1.3（SEC-03 移入已修复、未关闭 29→28〔中 4→3〕、§6 顺序、§7 附录）；README 补 Redis 防复发说明；build 记录旧→新提交映射并注明历史文档旧 SHA 属重写前标识；不重跑 Maven/前端构建（零代码变化），只做 git/API/Redis/文件系统验证；不 commit 未提交工作区改动（历史重写保留原提交消息与新 SHA） |

---

## 1. 目标、范围与门禁

### 1.1 目标

1. 从本地 git 历史与远端 GitHub 仓库彻底移除 `dump.rdb`（含 Redis 会话键明文的 blob），使旧提交不可再被检出/访问。
2. 清除仓库根残留的 `dump.rdb` 文件与本地 git 对象库中的旧对象。
3. 防止再次发生：本机 Redis 关闭 RDB 快照（运行期 + 配置文件），README 说明 Redis 工作目录不得在仓库内。
4. 完整保留 SEC-01/SEC-02 未提交工作区改动，并回写总纲/漏洞清单/证据。

### 1.2 G-SEC3 出口判据（全部可测）

| 编号 | 判据 | 证据形式 |
| --- | --- | --- |
| G-SEC3-1 | 本地历史无 `dump.rdb`：`git log --all --name-only -- dump.rdb` 空；`git rev-list --all --objects \| grep dump.rdb` 空；旧 blob `08fd9161…` 与旧提交 `98bf277…`/`d438dde…` 经 `git cat-file -e` 均失败；`refs/original` 无残留 | `target/sec3-http/T-SEC3-01-local-history.txt` |
| G-SEC3-2 | 远端已更新：`git ls-remote origin` 的 `HEAD` 与 `refs/heads/feature/p0-baseline` 均为新 SHA（非 `98bf277…`）；GitHub API 查旧提交不再返回 200（404/422；若缓存延迟如实记录）；本地 `git status -sb` 与远端同步、无 ahead/behind | `T-SEC3-02-remote.txt`（含 ls-remote、API 状态码、push 输出摘要） |
| G-SEC3-3 | 防复发：仓库根 `dump.rdb` 不存在、仓库内无 `dump.rdb` 文件（`find` 0 命中）；Redis `CONFIG GET save` 为空（`save ""`）且 `redis.windows.conf` 持久化为 `save ""`（或记录外部写边界）；Redis PING PONG、DB1/DB2=0、MySQL 3306 存活；`.gitignore` 保留 `dump.rdb`；README 已补说明 | `T-SEC3-03-prevention.txt` + `redis-cli` 输出 + 文件检查 |
| G-SEC3-4 | 工作区完好：`git stash pop` 后 `git status --short` 与重写前一致（SEC-01/SEC-02 改动 + SEC-03 三件套/文档），关键文件（`Knife4jProdGuardConfig.java`、`UserControllerSecurityTest.java`、`Knife4jProdGuardConfigTest.java`、`当前项目漏洞或缺陷.md`、`plan.md`）存在且内容完整；无 stash 残留 | `git status`、`git stash list` 空、文件清单 |
| G-SEC3-5 | 文档回写与清洁：漏洞清单 v1.3（SEC-03 关闭、统计 29→28）、根 plan v3.9.4（旧→新 SHA 映射注记）、README 更新；`target/` 证据 3 文件 + 日志；未 commit 工作区改动；DB 基线不变（user=4/notification=426 等）；无 token/凭据文件残留 | grep 核对 + SQL 对账 + 文件扫描 |

### 1.3 不在本轮范围

- 不改业务代码/测试/配置（本轮零 Java 改动、不重跑 Maven 测试/打包、不改前端）。
- 不推送本地 `main`；不处理 SEC-04～SEC-09/BUS/FUNC；不改 token TTL（D-4）。
- 不重建 GitHub 仓库（除非 force push 失败才另行请示）；不重写 `doc/` 中历史三件套里的旧 SHA（以 build 映射说明）。

---

## 2. 现状核对结论（2026-12-23 08:59 实测）

- 本地分支：`feature/p0-baseline` = `d438dde`（ahead 7 of `origin/feature/p0-baseline`），`main` = `24a758b`；远端 `origin/feature/p0-baseline` = `98bf277`（`origin/HEAD` 指向它），远端仅此一个分支（无 main、无 tags）。
- 历史：`git log --all --oneline -- dump.rdb` = `98bf277 项目初始上传`（添加）、`4e9985c chore: 清理...`（移出索引）；`dump.rdb` blob = `08fd9161edb0b3a1bf580603a70f9c7b9f1f154b`；`strings` 统计含 `casp:auth:token:*` 3 个、`casp:wx:sess:idx:*` 3 个（未打印值）。
- 远端：`git ls-remote origin` = `98bf277… HEAD` + `refs/heads/feature/p0-baseline`；GitHub API `GET /repos/.../commits/98bf277…` = **200**，仓库 `private=false`、`forks_count=0`、`default_branch=feature/p0-baseline`、`pushed_at=2026-12-22T01:26:05Z`。
- 本地残留：仓库根 `dump.rdb` 存在（477 B、2026-12-21 11:37、`strings` 3 token + 3 idx）；`.gitignore` 第 11 行 `dump.rdb`；`git ls-files | grep dump.rdb` 为空。
- Redis：运行进程 6379 存活，`CONFIG GET dir` = `C:\Users\joel\redis\bin`（仓库外），`CONFIG GET save` = `900 1 300 10 60 10000`，`redis.windows.conf` 第 214–216 行三个 save 点、`dir ./`、`appendonly no`；DB1/DB2=0。
- 工作区：8 个已跟踪修改文件（SEC-01 4 源码 + plan.md + 前端开发文档 + ...）与若干未跟踪文件（SEC-01/SEC-02 三件套、新 Java 文件、`当前项目漏洞或缺陷.md`）；`git stash list` 为空。

---

## 3. 技术方案

### 3.1 重写前准备（D-0）

1. 记录基线到 `target/sec3-http/T-SEC3-00-baseline.txt`：`git log --format='%H %ad %s' --date=iso -12`、`git rev-parse` 各 ref、`git ls-remote origin`、旧 blob/提交存在性。
2. `git stash push --include-untracked -m "sec-03-wip-before-history-rewrite"`；确认 `git status --short` 为空（忽略文件除外）、`git stash list` 含 1 条。

### 3.2 本地历史重写（D-1）

```bash
FILTER_BRANCH_SQUELCH_WARNING=1 git filter-branch \
  --index-filter 'git rm --cached --ignore-unmatch dump.rdb' \
  --prune-empty -- --branches
```

随后：

```bash
# 删除 filter-branch 备份引用 + 清 reflog + 删除旧远端跟踪引用
git for-each-ref --format='%(refname)' refs/original | while read r; do git update-ref -d "$r"; done
git update-ref -d refs/remotes/origin/feature/p0-baseline 2>/dev/null || true
git reflog expire --expire=now --all
git gc --prune=now --aggressive
```

验证：`git log --all --oneline -- dump.rdb` 空；`git rev-list --all --objects | grep -i dump.rdb` 空；`git cat-file -e 08fd9161edb0b3a1bf580603a70f9c7b9f1f154b` 与 `git cat-file -e 98bf277fd40f46de6a5758c7cea084c41619d531` 非 0；`git log --oneline -12` 确认新 SHA 与新提交树（`git ls-tree -r <new-initial>` 无 dump.rdb）；记录旧→新 SHA 映射。

### 3.3 远端强制更新（D-2）

```bash
GIT_TERMINAL_PROMPT=0 git push --force origin feature/p0-baseline
git ls-remote origin
curl -s -o /dev/null -w "%{http_code}" \
  https://api.github.com/repos/Joel-jiao/campus-activity-service-platform/commits/98bf277fd40f46de6a5758c7cea084c41619d531
```

- 若 push 需要认证且凭据管理器可用则直接完成；若认证失败或在沙箱网络被拦截，则如实登记阻塞并保留已重写本地历史，给出用户手动 push 命令（不伪造成功）。
- 推送后核对远端 HEAD/branch 均为新 `docs: P0 缺陷修复三件套与根 plan v3.9.1 回写` 对应 SHA；API 旧提交应非 200（若 GitHub 短时缓存返回 200，记录并建议等待/联系 GitHub Support 清理）；不把本地 `main` 推上远端。

### 3.4 本地残留与 Redis 防复发（D-3）

1. DeleteFile 删除仓库根 `dump.rdb`。
2. `redis-cli CONFIG SET save ""`（运行期立即生效），并尝试把 `/c/Users/joel/redis/bin/redis.windows.conf` 的 `save 900 1` / `save 300 10` / `save 60 10000` 三行替换为 `save ""`（保留 `dir ./` 不动；若外部路径写入被沙箱拒绝，记录边界并只在 README 说明 + 运行期已关闭）。
3. 验证 `CONFIG GET save` 为空、`PING` PONG、DB1/DB2=0、Redis 端无 `casp:` 键、仓库根与 bin 目录无新增 rdb（bin 目录原本无 dump.rdb）。
4. README「本地运行」补一句：Redis 启动工作目录必须在仓库之外（例如 `C:\Users\joel\redis\bin`），并已关闭 RDB 快照（`save ""`），禁止在仓库根启动 Redis。

### 3.5 恢复工作区与收尾（D-0/D-5）

- `git stash pop`；核对 `git status --short` 与重写前一致（仅多 SEC-03 文档/README 改动）；`git stash list` 为空。
- DB 只读对账（不改数据）：确认 user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426；Redis DB1/DB2=0；8101 无 LISTENING；MySQL/Redis 存活。
- 回写根 plan v3.9.4、漏洞清单 v1.3、README；写 build（含旧→新 SHA 映射、GitHub API 前后状态、防复发证据、DV 如有）。
- 不 commit 任何工作区改动（保留历史重写后的既有提交：原 7 个本地提交变为新 SHA 但未新增提交）。

---

## 4. 改动面

| 对象 | 动作 |
| --- | --- |
| 本地 git 历史（`feature/p0-baseline` 及祖先链） | `dump.rdb` blob 从 `98bf277` 及所有后续提交树中移除；提交 SHA 全部变更（`main`/`3173ee8` 若无变化保持不变） |
| 远端 `origin/feature/p0-baseline`（含 HEAD） | force push 至新历史 |
| 仓库根 `dump.rdb` | 删除（未跟踪/忽略文件） |
| `C:/Users/joel/redis/bin/redis.windows.conf` | `save` 改为 `save ""`（外部本机配置；若不可写则记录） |
| `README.md` | 本地运行补 Redis 工作目录/RDB 说明 |
| `doc/2026-12-23/SEC-03-git-history-08-59-36-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` | v3.9.4 / v1.3 回写 |

不改：任何 Java/前端源码、`application*.yml`、`pom.xml`、`sql/*`、数据库数据、token TTL（D-4）。

---

## 5. 数据与 SQL 口径

- 本轮零写入：不执行任何 INSERT/UPDATE/DELETE/DDL；仅只读 SQL 对账（DB 基线不变，作为收尾确认）。
- Redis：仅 `CONFIG SET save ""`、`PING`、`DBSIZE`、`KEYS`（脱敏统计）等不写业务键操作；不执行 `FLUSHDB`、不停止 MySQL/Redis。
- Git 对象清理：`git gc --prune=now --aggressive` 仅清理不可达旧对象；不保留旧 blob 的 bundle/备份分支；`target/` 证据中不记录任何 token 值（仅计数与 SHA/状态码）。

---

## 6. 验证与取证计划

- `target/sec3-http/T-SEC3-00-baseline.txt`：重写前 refs、log、ls-remote、API 200、根 dump.rdb 统计。
- `target/sec3-http/T-SEC3-01-local-history.txt`：重写后新旧 SHA 列表、`git log --all -- dump.rdb` 空、`rev-list --objects | grep dump.rdb` 空、旧 blob/commit `cat-file -e` 失败、refs/original 空。
- `target/sec3-http/T-SEC3-02-remote.txt`：force push 输出（脱敏，无凭据）、`git ls-remote`、GitHub API 旧提交状态码（before/after）、`git status -sb`。
- `target/sec3-http/T-SEC3-03-prevention.txt`：根 dump.rdb 删除确认、`find` 无 dump.rdb、Redis `CONFIG GET save/dir`、`PING`、DB1/DB2、配置文件 save 行、`.gitignore`、README 片段。
- `target/sec3-http/T-SEC3-04-worktree.txt`：stash pop 结果、`git status --short`、关键文件存在性、`git stash list` 空。
- 只读 SQL 对账结果并入 `T-SEC3-03` 或单独输出。
- 独立验算：旧 blob 内容不可检出（`git cat-file -e` 非 0）、GitHub API 旧 SHA 非 200、`rg -l CASP_KNIFE4J` 无异常、日志/token 字面值扫描 0。

---

## 7. 风险与回滚

| 项 | 说明 | 处置/回滚 |
| --- | --- | --- |
| 历史重写不可逆 | 旧提交被移除后无法恢复（正因如此才清除泄漏）；如重写过程出错 | 步骤前记录旧 SHA 与完整 refs；filter-branch 执行后先验证新历史完整（提交数=10、消息顺序、工作区 stash 可恢复）再删除 refs/original 与 gc；若 filter-branch 失败保留 refs/original 可 `git reset --hard refs/original/refs/heads/feature/p0-baseline` 回退（仅在确认失败时） |
| 远端 force push | 公开仓库唯一的远端分支被替换；若有其他克隆会 diverge | 仓库 0 fork、仅一个远端分支且默认分支即该分支；推送仅 `feature/p0-baseline`（不碰 main）；推送后立即 ls-remote + API 验证；如推送被拒/认证失败，保留本地新历史并如实报告阻塞，给出手动命令 |
| GitHub 缓存 | force push 后旧 commit 可能被 GitHub 短时缓存/引用（events、codeload） | API 复查非 200 为达标；若仍可访问，记录风险并建议等待或联系 GitHub Support 清除缓存/GC；同时确认 0 fork 无副本 |
| 工作区丢失/冲突 | stash 含 SEC-01/SEC-02 未提交改动与未跟踪文档 | 重写前记录文件清单；pop 后逐项核对关键文件与 `git status`；若 pop 冲突保留 stash 并手工恢复；禁止 `git clean` |
| Redis 写入/配置 | 当前运行实例由沙箱启动，先前曾被 `stop-writes-on-bgsave-error` 影响；修改 `redis.windows.conf` 可能无写权限 | 运行期 `CONFIG SET save ""` 一定生效；配置文件写入若被拒记录为外部边界（G-SEC3-3 接受运行期+README 证据）；不停止 MySQL/Redis |
| 历史文档旧 SHA | F0–F6/P0 三件套与旧证据引用旧提交哈希 | 不重写历史文档；在 SEC-03 build 与根 plan §2.2-11 注明“旧 SHA 为 SEC-03 重写前标识，映射见 build”；新根 plan/漏洞清单统一使用新 SHA 或映射说明 |

---

## 8. 验收命令

```bash
# 基线/准备
git log --format='%H %ad %s' --date=iso -12 > target/sec3-http/T-SEC3-00-baseline.txt
git ls-remote origin >> target/sec3-http/T-SEC3-00-baseline.txt
git stash push --include-untracked -m "sec-03-wip-before-history-rewrite"
# 重写
FILTER_BRANCH_SQUELCH_WARNING=1 git filter-branch --index-filter 'git rm --cached --ignore-unmatch dump.rdb' --prune-empty -- --branches
git for-each-ref --format='%(refname)' refs/original | while read r; do git update-ref -d "$r"; done
git update-ref -d refs/remotes/origin/feature/p0-baseline 2>/dev/null || true
git reflog expire --expire=now --all && git gc --prune=now --aggressive
# 远端
GIT_TERMINAL_PROMPT=0 git push --force origin feature/p0-baseline
git ls-remote origin
curl -s -o /dev/null -w "%{http_code}\n" https://api.github.com/repos/Joel-jiao/campus-activity-service-platform/commits/98bf277fd40f46de6a5758c7cea084c41619d531
# 本地防复发
redis-cli CONFIG SET save ""
redis-cli CONFIG GET save && redis-cli ping && redis-cli -n 2 DBSIZE && redis-cli -n 1 DBSIZE
# 恢复工作区
git stash pop && git status --short && git stash list
```

---

## 9. 交接

- 下一阶段：漏洞清单 §2 中 **SEC-04**（用户分页排序白名单）→ **SEC-05**（登录失败限流）→ **SEC-06**（`/user/update/my` 校验）→ **SEC-07**（上传魔数）→ **SEC-08**（默认配置口令/日志）→ **SEC-09**（手机号落库/频控）。
- 本轮三件套：`./SEC-03-git-history-08-59-36-plan.md` / `-task.md` / `-build.md`。
