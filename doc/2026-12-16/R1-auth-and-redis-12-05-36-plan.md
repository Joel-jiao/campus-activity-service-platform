# R1 认证与用户 + Redis 接入 · 方案（plan）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R1（对应 `plan.md` §4 R1、`plan-backend.md` M1、`plan-wxmini.md` W2） |
| 主题 | `R1-auth-and-redis` |
| 时间戳 | 2026-12-16 12-05-36 |
| 入口条件 | G1 达成（A1–A8）；A9 备份由用户决定暂缓（TD-13） |
| 出口门禁 | **G2**：双通道均可取到当前用户；Redis 中 token key 可见且正常过期；H5 行为与改造前一致 |

---

## 1. 现状核对（实测）

| 项 | 事实 |
| --- | --- |
| Redis 运行环境 | 6379 未监听、无服务、无 `redis-server`、Docker 守护进程未运行 → **本轮先落地本地 Redis** |
| `MainApplication` | 仍 `exclude = {RedisAutoConfiguration.class}`，Redis 自动配置被关闭 |
| `pom.xml` | `spring-boot-starter-data-redis`、`spring-session-data-redis` 已在，无需新增依赖 |
| `application.yml` | `spring.redis` 整段被注释；`spring.session.store-type: redis` 亦被注释 |
| 用户接口 | 已有 12 个：register / login / logout / get/login / add / delete / update / get / get/vo / list/page / list/page/vo / update/my |
| 缺失能力 | 重置密码、封禁/解封、token 通道、`WxSessionCache`、`UserContext` |
| 登录态 | 仅 `request.getSession().setAttribute(USER_LOGIN_STATE, user)`，单机内存 |
| `AuthCheck` | 已校验 `ban` 与 `admin`，改造后自动兼容双通道（不改注解逻辑） |

---

## 2. 方案

### 2.1 Redis 落地（本机 + 配置）

| 项 | 做法 |
| --- | --- |
| 运行环境 | 下载 `Redis-x64-5.0.14.1` 便携版（tporadowski 维护的 Windows 移植版），解压至 `C:\Users\joel\redis`，以 `redis-server.exe --port 6379` 前台进程方式启动（**不注册系统服务**，避免改动机器持久状态） |
| 应用配置 | `application.yml` 新增 `spring.redis`：`database: 2`、`host/port/password` 用 `${REDIS_*:默认值}`、`timeout: 3000ms`、lettuce 连接池 |
| 启动类 | 删除 `RedisAutoConfiguration` 的 exclude |
| Session | **不切** `spring.session.store-type: redis` —— Web 仍用 HttpSession，token 走 Redis（双通道并行，符合 §2.2） |
| 序列化 | 仅用 `StringRedisTemplate` + JSON，禁用 JDK 序列化（`plan-wxmini.md` §5.6） |
| 降级 | Redis 不可连时**启动不失败**（Lettuce 惰性连接），登录接口在写 token 时抛错 → fail-fast 到接口层，不写库兜底 |

### 2.2 双通道鉴权

```text
请求 → LoginTokenInterceptor
         ├─ 读 X-Login-Token → Redis(casp:auth:token:{token}) → userId → UserContext
         ├─ afterCompletion 强制清理 UserContext（防线程复用串号）
         └─ 都取不到 → 放行，由 Service 层抛 40100（不在拦截器里做鉴权判断）

UserServiceImpl#getLoginUser
         ├─ 通道一：UserContext.getUserId() → 查库
         └─ 通道二：session.getAttribute(USER_LOGIN_STATE) → 查库（原逻辑不变）
```

约束：

1. **token 优先于 session**；两通道并存时以 token 为准。
2. 拦截器**只解析不查库**，避免每请求两次查询。
3. Web 登录行为不改：仍然写 session，老前端只带 cookie 依旧可用。
4. `getLoginUser` 增加封禁校验（`ban` 直接 40300），弥补 token 通道绕过 `@AuthCheck` 的缺口。

### 2.3 Key 规范（严格对齐 `plan-wxmini.md` §5.3）

| Key | Value | TTL | 用途 |
| --- | --- | --- | --- |
| `casp:auth:token:{loginToken}` | `userId` | `casp.wx.token-ttl`（默认 604800s） | 鉴权索引 |
| `casp:wx:sess:{loginToken}` | JSON `{userId, openId, unionId, sessionKey, loginTime}` | `casp.wx.session-key-ttl`（默认 7200s） | 小程序会话 + 解密密钥 |

`session_key` 只在 `WxSessionCache.save(...)` 的入参出现，不入 Entity/VO/日志；`WxSession` 类**不实现 `toString()`**。

### 2.4 新增/改动清单

| 类型 | 文件 | 说明 |
| --- | --- | --- |
| 新增 | `cache/LoginTokenManager.java` | 签发/解析/吊销 token，TTL 可配 |
| 新增 | `cache/WxSessionCache.java` | `session_key` 缓存骨架（save/get/remove） |
| 新增 | `model/context/UserContext.java` | ThreadLocal 持有 userId |
| 新增 | `aop/LoginTokenInterceptor.java` | 解析 `X-Login-Token` + 清理上下文 |
| 修改 | `config/CorsConfig.java` | 注册拦截器（已实现 `WebMvcConfigurer`，不新增配置类） |
| 修改 | `MainApplication.java` | 移除 Redis exclude |
| 修改 | `application.yml` | 新增 `spring.redis` 与 `casp.wx.{token-ttl,session-key-ttl,enabled}` |
| 修改 | `service/impl/UserServiceImpl.java` | 登录签发 token；getLoginUser 双通道 + ban 校验；注销吊销 token |
| 修改 | `service/UserService.java` | logout 语义不变，新增 `resetPassword`、`updateUserBan` |
| 修改 | `model/vo/LoginUserVO.java` | 新增 `loginToken` 字段（向后兼容的增量字段） |
| 修改 | `controller/UserController.java` | 新增 `/user/reset/password`、`/user/ban` |
| 新增 | `test/.../cache/LoginTokenManagerTest.java` | create→get→remove→过期语义 |

**不引入新依赖**（Redis starter 已存在）；不加 validation；不改表结构。

### 2.5 接口增量

| 方法 | 路径 | 鉴权 | 请求 | 说明 |
| --- | --- | --- | --- | --- |
| POST | `/user/reset/password` | admin | `{id, userPassword}` | 管理员重置口令，BCrypt 加密；禁止重置为弱口令（≥8 位） |
| POST | `/user/ban` | admin | `{id, banned}` | `banned=true` → `userRole=ban`，`false` → `user`；禁止对 admin 自身操作 |

`/user/login` 响应体新增 `loginToken` 字段（原字段不变）。

---

## 3. 验证方案

| 编号 | 验证项 | 手段 |
| --- | --- | --- |
| V1 | Redis 可用 | `redis-cli ping` → `PONG`；`SELECT 2` 后可见 `casp:auth:token:*` |
| V2 | 启动不阻塞 | Redis 正常时启动成功；`BeanCreationException` 0 |
| V3 | Web 通道不回归 | 仅带 cookie 的登录→`/user/get/login` 成功 |
| V4 | Token 通道 | 登录响应取 `loginToken`，**不带 cookie**、只带 `X-Login-Token` 调 `/user/get/login` 成功 |
| V5 | Token 优先级 | 同时带错误 token 与有效 cookie → 以 token 判定（无效 token 回落 session，不误判） |
| V6 | 登出吊销 | `/user/logout` 后 token key 立即消失，用旧 token 调接口返回 40100 |
| V7 | 管理端 | 学生 token 调 `/user/reset/password` 返回 40101 |
| V8 | session_key 不落地 | 全仓检索 `sessionKey` 仅出现在 `WxSessionCache` 与配置；响应/VO/日志 0 命中 |
| V9 | 测试 | `mvn test` 全绿（新增 `LoginTokenManagerTest` 通过） |

---

## 4. 风险

| 风险 | 应对 |
| --- | --- |
| 本机 Redis 进程随终端退出而停 | 启动时记录进程；文档写明复启命令；不注册系统服务 |
| 移除 exclude 后 Redis 缺失导致启动变慢/报错 | Lettuce 惰性连接，验证 V2 明确要求"Redis 停掉也能启动" |
| token 与 session 并存导致行为歧义 | V5 明确 token 优先、无效 token 回落 session |
| `LoginUserVO` 增加字段影响前端契约 | 纯增量字段；V3 验证原字段不变 |
| `session_key` 误入日志 | V8 三重检索门禁 |
