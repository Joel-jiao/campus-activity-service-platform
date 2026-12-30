# 微信登录绑定失败锁定逻辑修复 · 方案（Plan）

| 项目 | 内容 |
| --- | --- |
| 轮次 | wx-bind-lock-09-24-20 |
| 日期 | 2026-12-30 |
| 用户反馈 | 微信登录绑定时，密码多次错误锁定账户逻辑错误：应为「同一账户密码错误 5 次 → 锁定 5 分钟」，当前表现为永久锁定 |
| 目标 | 绑定失败限流改为「按学号账户计数、5 次触发、锁定 300 秒且到期自动解锁」，并给出可核验证据 |
| 约束 | 不改表结构、不写库、不新增依赖；沿用现有 `WxMiniProperties` 配置范式与 Redis 键风格 |

---

## 1. 现状事实（代码核对）

| 项 | 事实（路径/行号） |
| --- | --- |
| 计数键 | `casp:wx:bind:{currentUserId}`（[WxMiniAuthServiceImpl.java](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java#L164)） |
| 阈值判定 | 读到计数 ≥ `bindMaxFail`（5）即抛 `BIND_FAILED`（[同文件 L165-L174](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java#L165-L174)） |
| 计数写入 | `INCR`，仅首次（返回值 1）设置 `expire(bindLockTtl=600s)`（[同文件 L422-L427](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/service/impl/WxMiniAuthServiceImpl.java#L422-L427)） |
| 配置 | `casp.wx.bind-max-fail: 5`、`casp.wx.bind-lock-ttl: 600`（[application.yml L101-L104](file:///d:/Code/campus-activity-service-platform/src/main/resources/application.yml#L101-L104)；[WxMiniProperties.java L41-L48](file:///d:/Code/campus-activity-service-platform/src/main/java/com/yupi/springbootinit/config/WxMiniProperties.java#L41-L48)） |

## 2. 问题归因

1. **没有独立锁键**：锁定状态等价于「计数键存在且 ≥5」，锁定窗口从**第一次失败**起算 600s，且锁定期内请求不刷新、不提示剩余时间，用户主观感受为「一直锁定 / 永久锁定」。
2. **计数维度错误**：计数键按微信临时账号 `userId` 计数，而非用户输入的学号账户；换一个微信或临时账号重建即可绕过，「同一账户密码错误 5 次」的语义没有落地。
3. **无自动解锁语义**：锁定期内即使密码正确也直接 40337，且成功路径只删计数键；缺少可验证的锁键 TTL。
4. **解析容错副作用**：`catch (NumberFormatException)` 把非法计数当未锁定，计数与锁定语义混在一个键上，不易维护。

## 3. 目标行为（用户口径）

| 场景 | 期望 |
| --- | --- |
| 同一学号账户连续密码错误 1~4 次 | 返回 40337「学号或密码错误」，计数累加 |
| 第 5 次密码错误 | 写入锁定键，TTL=**300 秒**，返回 40337「密码错误次数过多，请 5 分钟后再试」 |
| 锁定期内再次尝试（含正确密码） | 40337，提示剩余分钟数，不刷新锁定时长 |
| 锁定到期 | 键自动过期，重新拥有 5 次尝试机会（自动解锁，无人工干预） |
| 绑定成功 | 清空该账户失败计数与锁定键 |
| 不同微信尝试同一学号 | 共享同一账户计数（防换号绕过） |

## 4. 技术方案

1. 计数与锁定拆成两个键，均以**规范化学号**（trim + 小写 + 截断 64）为维度：
   - `casp:wx:bind:fail:{account}`：失败计数，TTL=`bind-lock-ttl`（首次失败设置）；
   - `casp:wx:bind:lock:{account}`：锁定标识，值 `1`，TTL=`bind-lock-ttl`。
2. `bind-lock-ttl` 语义改为「单次锁定/计数窗口秒数」，默认 **300**（5 分钟）；`bind-max-fail` 保持 5。
3. `bind()` 入口先查锁键 → 命中即 40337（带剩余分钟）；失败路径 `recordBindFailure(account)`；成功路径 `clearBindFailures(account)`。
4. 达到阈值时写锁键（TTL=300s）并删除计数键，实现「5 次 → 锁 5 分钟 → 自动解锁」的确定性状态机。
5. 测试同步：`WxMiniAuthServiceTest.wt8` 改为断言新键、锁键 TTL≤300>0、计数键清空、锁定期间正确密码仍 40337、缩短锁键 TTL 到期后正确密码绑定成功（证明非永久锁定）。

## 5. 影响面

- 主代码：`WxMiniAuthServiceImpl`、`WxMiniProperties`、`application.yml`（仅 `casp.wx.bind-*` 注释与默认值）。
- 测试：`WxMiniAuthServiceTest`。
- 不变：接口路径/响应结构/错误码集合（仍 40337）、数据库、前端绑定页、登录（`casp.login.*`）限流逻辑。

## 6. 风险与回滚

- 风险：按学号计数可被用于「恶意锁他人绑定」（5 分钟内无法绑定）→ 影响面仅限绑定动作且 5 分钟自动解除，可接受；相较「换微信绕过」更安全。
- 风险：锁键 TTL 依赖 Redis → 与现状一致（项目已强依赖 Redis 登录态）；Redis 故障时绑定接口整体不可用，与既有行为一致。
- 回滚：`git revert` 本轮改动即可恢复原 600s、userId 维度计数；无表结构变更、无数据迁移。
