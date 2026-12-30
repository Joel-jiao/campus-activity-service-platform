# 微信登录绑定失败锁定逻辑修复 · 任务书（Task）

| 项目 | 内容 |
| --- | --- |
| 轮次 | wx-bind-lock-09-24-20 |
| 日期 | 2026-12-30 |
| 依据 | [plan](./wx-bind-lock-09-24-20-plan.md) |

---

## T0 基线确认

- [x] 记录 HEAD 与工作区状态（`git log -1`、`git status --short`）
- [x] 确认本地 MySQL 3306 / Redis 6379 可用（集成测试依赖）

## T1 配置与常量

- [x] `WxMiniProperties.bindLockTtl` 默认值 600 → **300**，注释改为「绑定密码错误锁定时间（秒，到期自动解锁）」
- [x] `application.yml` `casp.wx.bind-lock-ttl` 600 → **300**，`bind-max-fail` 注释明确「同一学号账户 5 次」
- [x] `WxMiniAuthServiceImpl` 新增常量 `BIND_FAIL_KEY_PREFIX=casp:wx:bind:fail:`、`BIND_LOCK_KEY_PREFIX=casp:wx:bind:lock:`

## T2 服务逻辑改造（WxMiniAuthServiceImpl）

- [x] 删除旧 `casp:wx:bind:{userId}` 读取 + `Integer.parseInt` 判定块
- [x] 新增 `accountKey = normalizeAccount(studentNo)`（trim + 小写 + 截断 64）
- [x] 新增 `isBindLocked(accountKey)`：命中锁键 → 40337「密码错误次数过多，请 N 分钟后再试」（N 取锁键剩余 TTL 向上取整，最小 1）
- [x] 改造 `recordBindFailure(accountKey)`：`INCR` 计数键（首次设 TTL=bindLockTtl）→ 达到 `bindMaxFail` 时写锁键（TTL=bindLockTtl）并删除计数键
- [x] 新增 `clearBindFailures(accountKey)`：绑定成功时删除计数键与锁键
- [x] 保持错误码不变：密码错误/账号不存在仍 40337

## T3 测试更新（WxMiniAuthServiceTest）

- [x] `@AfterEach` 清理改为按学号账户删除 `casp:wx:bind:fail:{account}` / `casp:wx:bind:lock:{account}`
- [x] `wt8_bindConflictAndRateLimit`：断言计数键 1..4、第 5 次后计数键清空 + 锁键存在且 `0 < TTL <= 300`
- [x] 断言锁定期内正确密码仍 40337（提示文案含「次数过多」）
- [x] 断言「非永久锁定」：将锁键 TTL 改为 1 秒，等待到期后同一学号正确密码绑定成功、`needBind=false`
- [x] 断言不同微信尝试同一学号共享计数（第 5 次由另一个微信请求触发也锁定）

## T4 验证

- [x] `.\mvnw.cmd -Dtest=WxMiniAuthServiceTest test` 全绿
- [x] `.\mvnw.cmd -Dtest=WxMiniAuthServiceTest,LoginAttemptManagerTest,UserLoginRateLimitTest test` 回归（登录限流未受影响）
- [x] 编译/打包无告警级错误（`mvnw.cmd -DskipTests compile`）

## T5 文档与回写

- [x] 新增 `doc/2026-12-30/wx-bind-lock-09-24-20-build.md`（改动文件清单、改动要点、验证结果）
- [x] 回写根 `plan.md`：表头版本、§2.1 小程序行、§2.4 技术债、§10 进度看板、§12 变更记录
