# SEC-03 git 历史 `dump.rdb` 会话令牌处置（历史重写 + 远端同步 + Redis 防复发）· 交付报告（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-03 中优先级漏洞修复（根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.3 → **v3.9.4**） |
| 主题前缀 | `SEC-03-git-history-08-59-36`（plan / task / build 共用） |
| 完成时间 | 2026-12-23 08-59-36 起 |
| 入口基线 | `feature/p0-baseline` = 旧 `d438dde`；远端 `origin/feature/p0-baseline` = 旧 `98bf277`（含 `dump.rdb`）；`main` = `24a758b`；GitHub public、0 fork |
| 本轮结果 | 本地历史重写 + 旧对象清除 + `git push --force origin feature/p0-baseline` 成功（远端分支/HEAD → 新 `42a7d54`）；仓库根 `dump.rdb` 删除；Redis 运行期+配置文件关闭 RDB（`save ""`）；SEC-01/SEC-02 未提交工作区完整保留；**残余：GitHub 平台仍按旧 SHA 缓存旧提交/raw `dump.rdb`（API/raw 实测 200），需仓库所有者联系 GitHub Support 清理缓存或临时私有/删除重建** |
| 上游 | [SEC-03 plan](./SEC-03-git-history-08-59-36-plan.md) · [SEC-03 task](./SEC-03-git-history-08-59-36-task.md) · [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) §2 SEC-03 |

---

## 0. 结论速览（G-SEC3 门禁对照）

| 门禁 | 判据 | 结果 | 证据 |
| --- | --- | --- | --- |
| G-SEC3-1 | 本地历史/对象库无 `dump.rdb`：`log --all -- dump.rdb` 空、`rev-list --all --objects` 无、旧 blob/旧提交 `cat-file -e` 失败、`refs/original` 空 | **达成** | [T-SEC3-01-local-history.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-01-local-history.txt) + `T-SEC3-01-filter-branch.txt`、`T-SEC3-01-gc.txt` |
| G-SEC3-2 | 远端 `feature/p0-baseline` 与 HEAD 更新为新 SHA（非旧 `98bf277`）；GitHub API 旧提交不再 200 | **部分达成（远端引用已更新；旧对象平台缓存仍在）** | `git ls-remote origin`：`HEAD` 与 `refs/heads/feature/p0-baseline` 均 `42a7d54…`；push 输出 `+ 98bf277...42a7d54 (forced update)`；**但** GitHub API 旧 commit 仍 200、`raw.githubusercontent.com/.../98bf277…/dump.rdb` 仍 200（477 B）、blob API 200，见 DV-SEC3-02 与 [T-SEC3-02-remote.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-02-remote.txt) |
| G-SEC3-3 | 防复发：仓库根/仓库内无 `dump.rdb`；Redis `CONFIG GET save` 为空 + `redis.windows.conf` 持久化 `save ""`；`PING` PONG、DB1/DB2=0；`.gitignore` 保留；README 补说明 | **达成** | [T-SEC3-03-prevention.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-03-prevention.txt) |
| G-SEC3-4 | 工作区完好：`stash pop` 后无 stash、`git status` 与重写前一致（多 README 改动）、关键文件存在 | **达成** | [T-SEC3-04-worktree.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-04-worktree.txt) |
| G-SEC3-5 | 文档回写与清洁：漏洞清单 v1.3 / 根 plan v3.9.4 / README；DB 只读对账基线不变；证据无 token 字面值；未 commit 工作区改动 | **达成**（文档见 §8/§11；DB 见 §6） | 文档链接与 grep 结果 |

**一句话结论**：本地与远端分支历史中的 `dump.rdb` 引用已清除、旧对象本地已不可恢复、Redis 已关闭 RDB 防止复发；但 GitHub 作为托管平台仍按旧 SHA 提供旧 commit/blob/raw 内容（平台缓存保留），需仓库所有者完成最后的平台侧清理；旧 dump 中 3 个 token 在当前 Redis（DB1/DB2=0）已不存在、无法重放。

---

## 1. 交付物清单

| 对象 | 变更 |
| --- | --- |
| 本地 git 历史 `feature/p0-baseline` | 用 `git filter-branch --index-filter 'git rm --cached --ignore-unmatch dump.rdb' --prune-empty -- --branches` 重写；8 个提交 SHA 变更（初始提交起），`3173ee8`/`24a758b`（main）不变；删除 `refs/original`、清 reflog、`gc --prune=now --aggressive` |
| 远端 `origin/feature/p0-baseline`（含 HEAD） | `git push --force origin feature/p0-baseline` 成功：`98bf277 → 42a7d54`（forced update）；未推送 `main` |
| 仓库根 `dump.rdb` | 已删除（原 477 B、未跟踪/忽略、含 3 token + 3 idx 键） |
| `C:/Users/joel/redis/bin/redis.windows.conf` | `save 900 1` / `save 300 10` / `save 60 10000` → `save ""`（加 SEC-03 注释）；运行期 `CONFIG SET save ""` 同步生效 |
| `README.md` | 「本地运行」补 Redis 防复发说明（工作目录须在仓库外、已关闭 RDB 快照、禁止在仓库根启动） |
| `doc/2026-12-23/SEC-03-git-history-08-59-36-{plan,task,build}.md` | 三件套 |
| `plan.md` / `当前项目漏洞或缺陷.md` | v3.9.4 / v1.3 回写（见 §8） |

不改：Java 源码/测试、前端、`pom.xml`、`application*.yml`、`sql/*`、token 代码与 TTL（D-4）；数据库零写入。

---

## 2. 提交哈希映射（旧 → 新）

| 顺序 | 提交消息 | 旧 SHA | 新 SHA |
| --- | --- | --- | --- |
| 1 | 项目初始上传（含 `dump.rdb`） | `98bf277` | **`3c6272a`**（`3c6272a997c4da20314a6d173782bca5a802ccc2`） |
| 2 | chore: 清理仓库跟踪垃圾文件并更新忽略规则与 README | `4e9985c` | `de4d697` |
| 3 | feat(backend): 落盘后端业务实现与测试基线（R1-R9） | `3f99d43` | `1f3d22c` |
| 4 | feat(frontend): 落盘 uni-app 双端前端实现（F0-F6） | `4f17920` | `cf608d5` |
| 5 | docs: 落盘 F0-F6 阶段三件套、总体方案与前端开发文档 | `129728a` | `b17e054` |
| 6 | fix(backend): 收口上传校验、移除 WxMp 模板模块、CORS 白名单与降序常量 | `59c5b33` | `9b97f7e` |
| 7 | fix(frontend): 下线探针页并统一入口标题 | `c97ada8` | `f67b6d2` |
| 8 | docs: P0 缺陷修复三件套与根 plan v3.9.1 回写 | `d438dde` | **`42a7d54`**（远端 HEAD/分支） |
| 9 | docs: 补充 P0-03 Git 基线已完成记录 | `3173ee8` | `3173ee8`（未变） |
| 10 | chore: 初始化仓库并提交 P0 工程基线（P0-01~P0-18，main） | `24a758b` | `24a758b`（未变） |

> 凡 SEC-03 之前的历史三件套/证据/提交消息引用旧 SHA（如 `98bf277`/`d438dde`），均指重写前的历史标识，不再对应现存提交；新提交以本表新 SHA 为准，SEC-03 之后的文档引用新 SHA。旧 SHA 不可作为“仍存在提交”的证据。

---

## 3. 执行过程与验证

### 3.1 基线（重写前，2026-12-23 08:59–09:00）

- [T-SEC3-00-baseline.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-00-baseline.txt)：旧 `feature/p0-baseline=d438dde`、`origin/feature/p0-baseline=98bf277`、`main=24a758b`；旧 blob `08fd9161edb0b3a1bf580603a70f9c7b9f1f154b`；根 `dump.rdb` 477 B、`token_keys=3 idx_keys=3`；GitHub API 旧 commit = **200**，仓库 `private=false, forks=0, default_branch=feature/p0-baseline, pushed_at=2026-12-22T01:26:05Z`。
- 工作区保护：`git stash push --include-untracked -m "sec-03-wip-before-history-rewrite"` 成功；stash 后 `git status --short` 为空（忽略文件除外），stash 列表 1 条。

### 3.2 本地历史重写与旧对象清除

- `FILTER_BRANCH_SQUELCH_WARNING=1 git filter-branch --index-filter 'git rm --cached --ignore-unmatch dump.rdb' --prune-empty -- --branches` → `Ref 'refs/heads/feature/p0-baseline' was rewritten`，`Ref 'refs/heads/main' is unchanged`（`T-SEC3-01-filter-branch.txt`）。
- `git stash pop` 先恢复工作区（stash 父提交仍指向旧 HEAD；先 pop 再 gc 以避免旧对象经 stash/reflog 残留），提示 dropped stash。
- 清理：删除 `refs/original/refs/heads/feature/p0-baseline`、删除旧 `refs/remotes/origin/feature/p0-baseline`、删除 `refs/stash`（如存在）、`git reflog expire --expire=now --all`、`git gc --prune=now --aggressive`（EXIT=0）。
- 验证（[T-SEC3-01-local-history.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-01-local-history.txt)）：
  - refs 仅 `feature/p0-baseline=42a7d54`、`main=24a758b`；`refs/original` 空；
  - `git log --all --oneline -- dump.rdb` 空；`git rev-list --all --objects | grep dump.rdb` 空；
  - `git cat-file -e 08fd9161…` 非 0（`old_blob_absent=PASS`）；旧提交 `98bf277…`/`d438dde…`/`4e9985c…`/`c97ada8…` 均 `absent=PASS`；
  - 新初始提交 `3c6272a…` 的树中无 `dump.rdb`（`ls-tree -r` 0 命中）。

### 3.3 远端强制更新

- `GIT_TERMINAL_PROMPT=0 git push --force origin feature/p0-baseline` → EXIT=0：`+ 98bf277...42a7d54 feature/p0-baseline -> feature/p0-baseline (forced update)`（[T-SEC3-02-push.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-02-push.txt)）。
- `git ls-remote origin`：`HEAD` 与 `refs/heads/feature/p0-baseline` 均为 `42a7d54f894020a54f3bb6f7e1bfd9d64ee0cc27`；本地 `git branch -vv` 显示 `[origin/feature/p0-baseline]` 同步；`git status -sb` 无 ahead/behind。
- 新提交 API：`GET /repos/.../commits/42a7d54…` → 200，消息 `docs: P0 缺陷修复三件套与根 plan v3.9.1 回写`；新 SHA 下 `raw.../42a7d54…/dump.rdb` → **404**。
- **平台缓存残留意外的实测**（[T-SEC3-02-remote.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-02-remote.txt)）：旧 `98bf277…` 的 commit API 仍 **200**；`raw.githubusercontent.com/.../98bf277…/dump.rdb` 仍 **200（477 B）**；blob API `08fd9161…` 仍 **200**；`github.com/.../commit/98bf277…` 仍 **200**。force push 仅更新 refs，不立即删除平台缓存对象。

---

## 4. 本地残留与本机 Redis 防复发

- 删除仓库根 `dump.rdb`（DeleteFile；原 477 B）；`find . -maxdepth 4 -name dump.rdb -not -path './.git/*'` 0 命中；`git ls-files | grep dump.rdb` 空；`.gitignore` 第 11 行保留 `dump.rdb`。
- Redis：运行期 `CONFIG SET save ""` → OK；`CONFIG GET save` 返回键 `save` + 空值；`PING` → PONG；DB2=0、DB1=0、DB2 `casp:*` 键 0；`CONFIG GET dir` = `C:\Users\joel\redis\bin`（仓库外）。
- 持久化配置：`C:/Users/joel/redis/bin/redis.windows.conf` 第 214–216 行三 save 点已替换为注释 + `save ""`（第 215 行）；`dir ./`、`dbfilename dump.rdb` 保持不变；仓库根与 bin 目录均无 `dump.rdb`。
- README「本地运行」第 36 行补注：Redis 须在仓库目录外启动并已关闭 RDB 快照，禁止在仓库根启动。
- 证据：[T-SEC3-03-prevention.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-03-prevention.txt)。

---

## 5. 工作区恢复核对

- `git stash pop` 成功；`git stash list` 空。
- `git status --short`：6 个已跟踪修改（新增 README.md，其余为 SEC-01/SEC-02 的 `plan.md`、`前端开发文档.md`、4 个后端源码）+ 与原清单一致的未跟踪项（SEC-01/SEC-02/SEC-03 文档、`Knife4jProdGuardConfig.java`、2 个新测试、`当前项目漏洞或缺陷.md`）；`git status -sb` 与 `origin/feature/p0-baseline` 同步。
- 关键文件全部存在（`OK`）：`Knife4jProdGuardConfig.java`、`Knife4jProdGuardConfigTest.java`、`UserControllerSecurityTest.java`、`当前项目漏洞或缺陷.md`、`plan.md`、SEC-01/SEC-02/SEC-03 三件套。
- 证据：[T-SEC3-04-worktree.txt](file:///d:/Code/campus-activity-service-platform/target/sec3-http/T-SEC3-04-worktree.txt)。

---

## 6. 一致性与只读数据对账

| 项 | 终态 | 说明 |
| --- | --- | --- |
| DB（只读查询，无写入） | `user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426` | 与 SEC-02 终态一致；本轮零 SQL 写入 |
| Redis | DB1=0、DB2=0；`PING=PONG`；`save ""`；`dir=C:\Users\joel\redis\bin` | 旧 dump 中 token 对应的键在当前 Redis 不存在（无法重放） |
| 仓库内 `dump.rdb` | 0 个（根目录已删、find 0 命中） | `.gitignore` 保留忽略规则 |
| 8101 | 无 LISTENING | 本轮未启动应用 |
| MySQL/Redis | 3306/6379 存活 | 未停止服务 |
| 工作区 | 未 commit 新增改动（SEC-01/02/03 + 文档）；历史重写仅改变既有 7 个本地提交 SHA，未新增提交 | 遵循“未经明确要求不 commit”（历史重写为 SEC-03 修复必要操作） |

---

## 7. 清理记录

| 对象 | 处理 | 结果 |
| --- | --- | --- |
| 旧 git 对象（含 `dump.rdb` blob 与旧提交） | `refs/original` 删除、`reflog expire --expire=now --all`、`gc --prune=now --aggressive` | 本地 `cat-file -e` 旧 blob/提交均失败；`rev-list --all --objects` 无 `dump.rdb` |
| stash 暂存 | `git stash pop` 后 dropped | `git stash list` 空；工作区文件完整 |
| 仓库根 `dump.rdb` | DeleteFile | 不存在 |
| 本地旧远端跟踪引用 | `git update-ref -d refs/remotes/origin/feature/p0-baseline` 后由 force push 重建 | 指向新 `42a7d54` |
| 证据临时文件 | `target/sec3-old-commit-before.json`、`old-commit-after.json`、`new-commit-after.json` 为 GitHub API 元数据（不含凭据） | 留存于 `target/` 作为证据；已检查无 token 内容 |
| 凭据扫描 | 搜索 `CASP_KNIFE4J_PASSWORD=`、`Authorization: Basic`、`casp:auth:token:` 字面值（仅统计/许可出现于代码/注释） | 本轮证据文件无 token/口令/凭据值；未打印任何 dump 内容 |

---

## 8. 合规检索与文档回写

- 未改任何 Java/前端/yml/pom/sql；未跑 Maven 测试/打包（零代码变化；SEC-02 全量 102 已在上轮验证）。
- 未新增 commit；工作区未提交改动保留（SEC-01/SEC-02/README + 三件套）；历史重写与 force push 为本轮 SEC-03 修复的必要且已获用户指令授权的操作。
- 文档回写：
  - [当前项目漏洞或缺陷.md](file:///d:/Code/campus-activity-service-platform/当前项目漏洞或缺陷.md) v1.3：SEC-03 行更新为“历史重写+force push 已执行；残余 GitHub 平台缓存旧对象待所有者清理；旧 token 已失效”；统计保持未关闭 **29**（高 0 / 中 4 / 低 15 / 发布前置 10）；§6 建议顺序说明 SEC-03 待平台清理、**SEC-04** 为下一代码项；§7 附录补 SEC-03 证据与映射说明；代码基线更新为新 HEAD `42a7d54` + 未提交改动、根 plan v3.9.4。
  - 根 [plan.md](file:///d:/Code/campus-activity-service-platform/plan.md) v3.9.3→**v3.9.4**：表头、当前阶段、关联文档、§2.2-11、§2.3、§2.4 SEC-03 终态、§7 风险表、§8.1 SEC-03 行、§10 看板、§11 第 12 条、§12 变更记录（含旧→新 SHA 映射与“历史文档旧 SHA 属重写前标识”注记）。
  - [README.md](file:///d:/Code/campus-activity-service-platform/README.md) 本地运行补 Redis 防复发说明。
- 证据索引：`target/sec3-http/` 11 文件（`T-SEC3-00-baseline.txt`、`T-SEC3-00-worktree.txt`、`T-SEC3-01-filter-branch.txt`、`T-SEC3-01-gc.txt`、`T-SEC3-01-local-history.txt`、`T-SEC3-02-push.txt`、`T-SEC3-02-remote.txt`、`T-SEC3-03-prevention.txt`、`T-SEC3-04-worktree.txt`、`old-commit-after.json`、`new-commit-after.json`）。

---

## 9. 偏差 DV 与残余风险

| 编号 | 现象/证据 | 根因 | 处置与边界 |
| --- | --- | --- | --- |
| **DV-SEC3-01** | 原 plan 顺序为“清理旧对象后再恢复工作区”，但 `git stash` 的父提交仍指向旧 HEAD，若不先 pop 则旧对象经 stash/reflog 可达，`gc` 无法立即清除 | stash 基于旧提交 | 调整为：filter-branch 后先 `git stash pop`（stash 自动 drop），再删 `refs/original`/旧远端引用/清 reflog/`gc --prune=now --aggressive`；验证旧 blob/旧提交 `cat-file -e` 全部失败；工作区完整（§5） |
| **DV-SEC3-02（残余）** | force push 后 `git ls-remote` 已是新 SHA，但 GitHub API 旧 commit `98bf277…` 仍 200、`raw.githubusercontent.com/.../98bf277…/dump.rdb` 仍 200（477 B）、blob API 200；新 SHA 下 `raw/.../42a7d54…/dump.rdb` 为 404；仓库 `private=false, forks=0` | GitHub 平台会为旧提交/缓存视图保留不可达对象，不随 force push 立即 GC | 已完成的缓解：① 远端分支/HEAD 已切到新历史（新拉取/浏览不会看到旧提交）；② 当前 Redis DB1/DB2=0，旧 dump 中 3 个 token 无对应键、无法重放；③ 本地 `dump.rdb` 已删、本地旧对象已清除、Redis 关闭 RDB。**待仓库所有者（账号方）执行**：联系 [GitHub Support 清除缓存视图与旧对象](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository#fully-removing-the-data-from-github)，或将仓库临时设为 private/删除重建；在平台缓存清除前 SEC-03 在漏洞清单中保持“已处置待平台清理”不关闭 |
| **DV-SEC3-03** | D-4 决定不改 token TTL（604800s）、不做强制全量下线/改密 | token 已因 Redis 清空全部失效；TTL 缩短影响登录体验属产品决策 | 记录为遗留可选加固；未改 `LoginTokenManager`/配置；若后续要求更短会话可另行评审 |

**边界**：本轮不执行 GitHub Support 工单/仓库可见性变更（需账号所有者操作，仓库 API 写操作需用户授权与令牌，不擅自执行）；不重写已提交历史文档中的旧 SHA（以映射说明）；不推送 `main`；不修改数据库数据。

---

## 10. 对下一阶段交接

- **SEC-03 状态**：本地历史、远端分支引用、本地残留、Redis 防复发已完成；**唯一残余为 GitHub 平台旧对象缓存，需账号方处置**（Support 清理缓存 / 临时 private / 删除重建）；旧会话令牌当前不可重放。
- **下一代码项**：漏洞清单 §2 **SEC-04**（用户分页排序白名单，低/中）→ **SEC-05**（登录失败限流）→ **SEC-06**（`/user/update/my` 字段校验）→ **SEC-07**（上传魔数）→ **SEC-08**（默认配置口令/日志）→ **SEC-09**（手机号落库/频控）。
- **环境终态**：本地 `feature/p0-baseline` 新 HEAD `42a7d54` 与 `origin/feature/p0-baseline` 同步（ahead/behind 0）；`main=24a758b` 未变；8101 空闲；MySQL 3306/Redis 6379 存活（Redis `save ""`、DB1/DB2=0）；DB 基线不变；SEC-01/SEC-02 未提交改动与 SEC-03 文档/README 改动保留在工作区；未新增 commit。

---

## 11. 证据产物索引

| 类别 | 路径 |
| --- | --- |
| 三件套 | `doc/2026-12-23/SEC-03-git-history-08-59-36-{plan,task,build}.md` |
| 基线 | `target/sec3-http/T-SEC3-00-baseline.txt`、`T-SEC3-00-worktree.txt` |
| 本地历史重写 | `target/sec3-http/T-SEC3-01-filter-branch.txt`、`T-SEC3-01-gc.txt`、`T-SEC3-01-local-history.txt` |
| 远端同步 | `target/sec3-http/T-SEC3-02-push.txt`、`T-SEC3-02-remote.txt`、`target/sec3-old-commit-before.json`、`target/sec3-http/old-commit-after.json`、`new-commit-after.json`、`T-SEC3-05-delete-attempt.txt`、`T-SEC3-05-archive.txt`、`T-SEC3-05-create.txt`、`T-SEC3-05-push-new.txt`、`T-SEC3-05-default-branch.txt` |
| 防复发/工作区 | `target/sec3-http/T-SEC3-03-prevention.txt`、`T-SEC3-04-worktree.txt` |

---

## 12. 后续处置：重建公开仓库（2026-12-23，用户选择“删除并重建公开仓库”）

- **用户决策**：通过 AskUserQuestion 明确选择“删除并重建公开仓库”。
- **删除尝试**：`DELETE /repos/Joel-jiao/campus-activity-service-platform` → HTTP **403** `Must have admin rights to Repository.`；本机 git 凭据 OAuth scopes = `read:user, repo, user:email, workflow`（无 `delete_repo`），无法 API 删除仓库。
- **等价重建（使用现有 `repo` scope 可执行，公开暴露目标一致）**：
  1. `PATCH repo {"private": true}` → 200（旧仓库立即转为私有，阻断匿名访问）；
  2. `PATCH repo {"name": "campus-activity-service-platform-archive-sec03"}` → 200，旧仓库转私有并更名归档（`Joel-jiao/campus-activity-service-platform-archive-sec03`, private=true）；
  3. `POST /user/repos` 新建公开仓库 `Joel-jiao/campus-activity-service-platform`（**新 id 1507958842**，private=false，description「校园活动服务平台」，auto_init=false）；
  4. `git push -u origin feature/p0-baseline` → 成功，新仓库收到干净历史（HEAD `940332c`，即 P0 交付文档提交）；`PATCH default_branch=feature/p0-baseline` → 200；
  5. 删除前本地备份 bundle：`target/sec3-recreate-backup.bundle`（2.3M，`--all`，已重写历史无 `dump.rdb`）。
- **验证（`target/sec3-http/T-SEC3-05-*`）**：
  - 新仓库 meta：id 1507958842 / private=false / forks=0 / default_branch=feature/p0-baseline / HEAD=940332c，`git ls-remote origin` 同步；
  - 旧 commit API `/commits/98bf277…` → **422**（新仓库无此对象）；旧 `raw.../98bf277…/dump.rdb?cb=…` → **404**；归档私有仓库 raw 未认证 → **404**；新 HEAD `raw.../940332c…/dump.rdb` → **404**；
  - 旧 raw URL 不带防缓存参数时重建后短时间内仍命中 Fastly 缓存返回 200（带 `?cb=` 已 404，缓存过期后应为 404）。
- **残余**：归档私有仓库 `campus-activity-service-platform-archive-sec03` 仍含旧对象但已 private、匿名不可访问；因凭据无 `delete_repo` scope 无法 API 删除，建议账号方在 GitHub 网页 `Settings → Danger Zone` 删除该归档仓库（或补 `delete_repo` 后 API 删除）。旧 dump token 当前 Redis DB1/DB2=0 已失效。
