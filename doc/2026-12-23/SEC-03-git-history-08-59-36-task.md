# SEC-03 git 历史 `dump.rdb` 会话令牌处置（历史重写 + 远端同步 + Redis 防复发）· 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | SEC-03 中优先级漏洞修复（v3.9.3 → v3.9.4） |
| 主题前缀 | `SEC-03-git-history-08-59-36`（与 plan/build 共用） |
| 时间 | 2026-12-23 |
| 依据 | [SEC-03 plan](./SEC-03-git-history-08-59-36-plan.md)（用户当轮明确指令按建议修复 SEC-03，D-0～D-5 默认口径） |
| 出口 | G-SEC3-1～5（见 plan §1.2） |
| 环境约束 | 零 DDL、零数据库写入、不停 MySQL/Redis、不 `mvn clean`；保留全部 SEC-01/SEC-02 未提交工作；不 commit 新增工作区改动；不保留含旧 blob 的备份 |

> 批准口径锁定：D-0 `git stash --include-untracked` 保护工作区并记录旧 SHA，重写后 `stash pop` 核对；D-1 用 `git filter-branch --index-filter 'git rm --cached --ignore-unmatch dump.rdb' --prune-empty -- --branches` 重写本地分支，删 `refs/original`/清 reflog/删旧远端跟踪引用/`gc --prune=now --aggressive`；D-2 对公开远端 `origin/feature/p0-baseline`（仅此分支，98bf277 泄露）`git push --force` 并 ls-remote + GitHub API 验证（不推 main）；D-3 删除仓库根 `dump.rdb`、`redis-cli CONFIG SET save ""` + 持久化 `redis.windows.conf` 为 `save ""`（外部写失败则记录边界）+ README 补防复发说明；D-4 不改 token TTL，记录旧 token 已失效；D-5 回写根 plan v3.9.4、漏洞清单 v1.3（SEC-03 关闭、统计 29→28）、README，build 记录旧→新 SHA 映射；零 Java 改动、不重跑 Maven/前端构建。

---

## 0. 实施顺序

T1 记录基线并 stash 工作区 → T2 filter-branch 重写历史与本地对象清除 → T3 force push 远端并验证远端/API → T4 删除本地残留 dump.rdb + Redis 关闭 RDB + README 说明 → T5 stash pop 恢复并核对工作区 → T6 只读对账与取证落盘 → T7 写 build/勾选 task/回写根 plan 与漏洞清单/README 核对

---

## 1. 任务清单（可勾选）

### T1 基线取证与工作区保护

- [x] `target/sec3-http/T-SEC3-00-baseline.txt`：记录重写前 `git log --format='%H %ad %s' --date=iso -12`、`git rev-parse` 各 ref（feature/p0-baseline/d438dde、main/24a758b、3173ee8、origin/98bf277）、`git ls-remote origin`、GitHub API 旧提交状态码 200、根 `dump.rdb` 大小与 keys 计数（不打印 token）
- [x] `git stash push --include-untracked -m "sec-03-wip-before-history-rewrite"`；确认工作区干净（仅忽略文件）与 stash 列表 1 条
- [x] 记录重写前工作区文件清单到证据（供 pop 后比对）

### T2 本地历史重写与对象清除

- [x] `FILTER_BRANCH_SQUELCH_WARNING=1 git filter-branch --index-filter 'git rm --cached --ignore-unmatch dump.rdb' --prune-empty -- --branches`
- [x] 确认新历史：`git log --format='%h %s' --all -12`（提交顺序/消息完整）、新初始提交树 `git ls-tree -r <new> -- dump.rdb` 为空、`git log --all --oneline -- dump.rdb` 为空
- [x] 删除 `refs/original/*`；删除 `refs/remotes/origin/feature/p0-baseline` 旧跟踪引用；`git reflog expire --expire=now --all`；`git gc --prune=now --aggressive`
- [x] 验证旧对象不可访问：`git cat-file -e 08fd9161edb0b3a1bf580603a70f9c7b9f1f154b` 与 `git cat-file -e 98bf277fd40f46de6a5758c7cea084c41619d531` 均非 0；`git rev-list --all --objects | grep -i dump.rdb` 空；`git for-each-ref refs/original` 空
- [x] 记录旧→新 SHA 映射（8 个受影响提交；`main`/`3173ee8` 是否保持原哈希如实记录）到 `T-SEC3-01-local-history.txt`

### T3 远端强制更新与验证

- [x] `GIT_TERMINAL_PROMPT=0 git push --force origin feature/p0-baseline`（记录输出摘要，不含凭据）
- [x] `git ls-remote origin`：`HEAD` 与 `refs/heads/feature/p0-baseline` 均为新 SHA（非 98bf277）；`git branch -vv` 显示同步
- [x] GitHub API 复查旧 commit `98bf277…` 状态码（期望非 200；若缓存 200 如实记录）；仓库 `forks=0`、default_branch=`feature/p0-baseline` 复核【实测旧 commit/raw 仍 200（平台缓存残余，DV-SEC3-02），新 SHA raw 404；已在漏洞清单保持 SEC-03 未关闭并交账号方清理】
- [x] 落盘 `T-SEC3-02-remote.txt`

### T4 本地残留与防复发

- [x] DeleteFile 删除仓库根 `dump.rdb`；确认 `find . -maxdepth 3 -name dump.rdb -not -path './.git/*'` 无结果、`git ls-files | grep dump.rdb` 无
- [x] `redis-cli CONFIG SET save ""`；验证 `CONFIG GET save` 为空、`PING` PONG、DB2/DB1 `DBSIZE`=0、DB2 无 `casp:*` 键
- [x] 尝试将 `/c/Users/joel/redis/bin/redis.windows.conf` 的 `save 900 1`/`save 300 10`/`save 60 10000` 替换为 `save ""`（持久化）；若外部路径写入受限则如实记录边界
- [x] 确认 `.gitignore` 保留 `dump.rdb`；README「本地运行」补 Redis 工作目录须在仓库外且 RDB 快照已关闭说明
- [x] 落盘 `T-SEC3-03-prevention.txt`

### T5 工作区恢复

- [x] `git stash pop`；确认 `git stash list` 为空
- [x] `git status --short` 与重写前清单一致（仅多 SEC-03 三件套/README 修改）；关键文件存在：`Knife4jProdGuardConfig.java`、`Knife4jProdGuardConfigTest.java`、`UserControllerSecurityTest.java`、`当前项目漏洞或缺陷.md`、`plan.md`、SEC-01/SEC-02 三件套
- [x] 落盘 `T-SEC3-04-worktree.txt`

### T6 只读对账与清洁确认

- [x] SQL 只读对账：user=4 / activity=2 / category=5 / signup=0 / checkin=0 / credit=0 / feedback=0 / notification=426（无写入）
- [x] 环境：MySQL 3306、Redis 6379 存活；8101 无 LISTENING；无自建临时进程
- [x] 扫描 `target/sec3-http/` 与 git 输出证据无 token 字面值（仅计数/SHA/状态码）

### T7 文档回写与汇报

- [x] 写同前缀 `SEC-03-git-history-08-59-36-build.md`（§0–§11、旧→新 SHA 映射、GitHub API 前后、防复发证据、DV 如有）
- [x] 勾选本文件全部复选框
- [x] 回写根 `plan.md` 至 v3.9.4（表头/§2.2/§2.3/§2.4/§7/§8.1/§10/§11/§12 与关联文档；注明旧 SHA 为 SEC-03 前历史标识）
- [x] 更新 `当前项目漏洞或缺陷.md` 至 v1.3：SEC-03 移入已修复、统计 29→28（中 4→3）、§6 顺序（SEC-04 为下一项）、§7 附录
- [x] README Redis 防复发说明核对
- [x] 中文汇报（三件套 `computer://` 链接 + 门禁结论 + 远端新 SHA + 环境/数据状态）；不 commit 新增工作区改动
