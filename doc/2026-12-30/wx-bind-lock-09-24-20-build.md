# 微信登录绑定失败锁定逻辑修复 · 交付记录（Build）

| 项目 | 内容 |
| --- | --- |
| 轮次 | wx-bind-lock-09-24-20 |
| 日期 | 2026-12-30 |
| 依据 | [plan](./wx-bind-lock-09-24-20-plan.md) · [task](./wx-bind-lock-09-24-20-task.md) |
| 结论 | 绑定失败限流改为「同一学号账户 5 次密码错误 → 锁定 300 秒 → 到期自动解锁」；`WxMiniAuthServiceTest` 13/13 通过，登录限流回归 6/6 通过 |

---

## 1. 改动文件清单

| # | 文件 | 类型 | 要点 |
| --: | --- | --- | --- |
| 1 | [WxMiniProperties.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxMiniProperties.java#L45-L48) | 修改 | `bindLockTtl` 默认 600 → **300**；注释明确「同时作为失败计数窗口、到期自动解锁」 |
| 2 | [application.yml](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L101-L104) | 修改 | `casp.wx.bind-lock-ttl: 600 → 300`；`bind-max-fail` 与 `bind-lock-ttl` 注释改为「同一学号账户」「到期自动解锁」 |
| 3 | [WxMiniAuthServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java#L156-L193) | 修改 | 锁定状态改为按**学号账户**维度判定；删除 `parseInt` 计数判定；新增锁键判定/剩余分钟提示/失败计数/成功清理/账户键规范化 5 个私有方法 |
| 4 | [WxMiniAuthServiceTest.java](file:///d:/Code/campus-activity-service-platform/src/test/java/com/yupi/springbootinit/service/WxMiniAuthServiceTest.java#L415-L496) | 修改 | `wt8` 重写为锁键 TTL、计数清空、换微信不可绕过、到期自动解锁四段断言；`@AfterEach` 改为按学号清理新键；`wt12` 基线断言适配真机联调产生的合法 openid |
| 5 | [前端开发文档.md](file:///d:/Code/campus-activity-service-platform/doc/2026-12-18/前端开发文档.md#L218) | 修改 | 绑定失败限制口径同步为「5 次 / 300 秒 / 自动解锁 / 新 Redis 键」 |

## 2. 改动要点

1. **键维度改为学号账户**：
   - 旧：`casp:wx:bind:{currentUserId}`（微信临时账号维度，换微信可绕过）
   - 新：`casp:wx:bind:fail:{学号}`（失败计数）+ `casp:wx:bind:lock:{学号}`（锁定标识，值 `1`）
   - 学号键做 `trim + 小写 + 截断 64` 规范化，避免大小写/空白变体绕过。
2. **明确的「5 次 → 锁 5 分钟 → 自动解锁」状态机**：
   - 每次失败 `INCR` 计数键（首次失败设 TTL=`bind-lock-ttl`）；
   - 计数达到 `bind-max-fail=5` 时写入锁键（TTL=`bind-lock-ttl=300s`）并删除计数键；
   - 锁键由 Redis 自然过期，**不存在永久锁定**；锁定期内再次请求直接 40337，且不刷新锁定时长；
   - 锁定期提示语带剩余分钟：「密码错误次数过多，请 N 分钟后再试」（由锁键 TTL 向上取整，最小 1 分钟）。
3. **成功清零**：密码校验通过即 `clearBindFailures`（删除计数键与锁键），随后才做会话/合并校验，错误码集合不变（仍 40337）。
4. **删除旧解析容错**：不再用 `Integer.parseInt` + `catch NumberFormatException` 混判「计数 + 锁定」，避免非法键值被当作未锁定。

## 3. 验证结果

| # | 命令/动作 | 结果 |
| --: | --- | --- |
| V1 | `.\mvnw.cmd -o -DskipTests compile` | **BUILD SUCCESS**（177 源文件编译通过，仅有既有 `ResultUtils` unchecked 提示） |
| V2 | `.\mvnw.cmd -o -Dtest=WxMiniAuthServiceTest test` | **Tests run: 13, Failures: 0, Errors: 0**（含 `wt8_bindConflictAndRateLimit`） |
| V3 | `.\mvnw.cmd -o "-Dtest=LoginAttemptManagerTest,UserLoginRateLimitTest" test` | **Tests run: 6, Failures: 0, Errors: 0**（账号/IP 登录限流未回归） |

`wt8` 覆盖点（与 plan §3 一一对应）：

1. 失败 1~4 次：计数键值 `1..4`、锁键不存在；
2. 第 5 次：计数键被清理、锁键存在且 `0 < TTL ≤ 300`；
3. 锁定期间：**换另一个微信**用正确密码绑定同一学号 → 仍 40337（按账户锁定，不可换号绕过）；
4. 锁键 TTL 缩短为 1 秒并等待到期 → 同一学号正确密码绑定成功、`needBind=false`（证明非永久锁定）；
5. 绑定成功后计数键/锁键均不存在；缺 token 仍 40100；非 `user` 角色目标仍 40337。

## 4. 环境处理与残留

| 项 | 处理 |
| --- | --- |
| 本地 Redis | 测试前 6379 未运行（`Connection refused`），在仓库外以 `D:\dev-env\redis\redis-server.exe --port 6379 --appendonly no --dir C:\Users\joel\redis\data` 启动，数据目录不在仓库内；本轮结束保持运行供后续联调 |
| 本地 DB 凭据 | 从 IDE 运行配置（`.idea/workspace.xml`）读取 `CASP_DB_PASSWORD` 注入进程环境变量，**未打印、未写入任何文件** |
| 测试夹具残留 | 首轮「Redis 未运行」的失败运行导致 `@AfterEach` 在 Redis 删除阶段异常、DB 清理被跳过，遗留 10 行活跃 `r8*` 夹具（id 12~21）；已按项目规则**仅逻辑删除**：`UPDATE user SET deleteTime=NOW() WHERE deleteTime IS NULL AND id IN (12..21)`，影响 10 行，清理后活跃 `r8*`/`wx_*` = 0；零物理删除、零 DDL |
| `wt12` 基线断言 | 用户 2026-12-30 09:18:39 真机绑定把 `miniOpenId` 写入种子账号 id=2（合法数据），旧断言「id 1/2/4/5 openid 全为空」失效；改为「保护账号不得被 R8 夹具绑定（`miniOpenId/unionId` 不得带 `r8`/`wx_` 前缀）」，保留「测试不得污染基线账号」的原意 |

## 5. 约束与边界

- 未改表结构、未执行 DDL、无物理删除；除上述 10 行夹具逻辑删除外无其他写库。
- 未新增依赖、未改接口路径/响应结构/错误码集合；前端绑定页零改动。
- 未提交（`git commit` 未执行），工作区含本轮 5 个文件改动 + 既有未提交的 `.gitignore`。
- 历史阶段文档（R8 三件套等）保持原样不改，仅同步根 `plan.md` 与前端开发文档的现行口径。
