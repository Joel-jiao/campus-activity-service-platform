# R1 认证与用户 + Redis 接入 · 任务书（task）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R1 |
| 主题 | `R1-auth-and-redis` |
| 时间戳 | 2026-12-16 12-05-36 |
| 依据 | `R1-auth-and-redis-12-05-36-plan.md` |
| 出口 | G2（V1–V9 全过） |

---

## 1. 执行顺序

```
T1 启 Redis → T2 应用配置 + 启动类 → V1/V2 启动验证
      ↓
T3 缓存层（LoginTokenManager / WxSessionCache / UserContext）
      ↓
T4 拦截器 + 注册
      ↓
T5 Service/Controller 改造（token 签发、双通道、注销、重置密码、封禁）
      ↓
T6 编译 → T7 测试 → T8 打包启动 → V3–V8 实测
```

---

## 2. 任务清单

### T1 本地 Redis 落地

- [ ] 解压 `C:\Users\joel\redis\redis.zip` 到 `C:\Users\joel\redis\bin`
- [ ] 启动 `redis-server.exe --port 6379`（后台进程）
- [ ] `redis-cli.exe ping` → `PONG`
- [ ] 记录复启命令到 build 文档

### T2 应用配置

- [ ] `application.yml` 增加：

```yaml
spring:
  redis:
    database: 2
    host: ${REDIS_HOST:127.0.0.1}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}
    timeout: 3000ms
    lettuce:
      pool:
        max-active: 16
        max-idle: 8
        min-idle: 2
casp:
  wx:
    enabled: false
    token-ttl: 604800
    session-key-ttl: 7200
```

- [ ] `MainApplication` 删除 `exclude = {RedisAutoConfiguration.class}` 与相关 import
- [ ] V2：Redis 正常时启动成功

### T3 缓存与上下文层

- [ ] `cache/LoginTokenManager`
  - `createToken(Long userId)` → UUID(32 hex)，`casp:auth:token:{token}` = userId，TTL=`casp.wx.token-ttl`
  - `getUserId(String token)` → Long（无则 null）
  - `removeToken(String token)`；`refresh(String token)` 续期
- [ ] `cache/WxSessionCache`
  - `save(token, userId, openId, unionId, sessionKey)` → `casp:wx:sess:{token}` JSON，TTL=`casp.wx.session-key-ttl`
  - `get(token)`、`remove(token)`
  - `WxSession` 不实现 `toString()`，不提供 `sessionKey` getter 到 VO
- [ ] `model/context/UserContext`：`set/get/clear`

### T4 拦截器

- [ ] `aop/LoginTokenInterceptor`：`preHandle` 读 `X-Login-Token` → `getUserId` → `UserContext.set`；`afterCompletion` 一律 `clear()`
- [ ] `CorsConfig#addInterceptors` 注册，`addPathPatterns("/**")`，排除文档相关路径

### T5 Service / Controller

- [ ] `LoginUserVO` 增加 `loginToken`
- [ ] `UserServiceImpl#userLogin`：session 写入不变 + 签发 token 填入 VO
- [ ] `UserServiceImpl#getLoginUser`：token（UserContext → 直接解析）优先 → session 兜底；查到用户后**校验 ban** → 40300
- [ ] `UserServiceImpl#userLogout`：删 session + 吊销 header 中的 token
- [ ] `UserService#resetPassword(Long id, String rawPassword)`：≥8 位、BCrypt 覆盖
- [ ] `UserService#updateUserBan(Long id, boolean banned)`：仅 `ban`/`user` 间切换，禁止作用于 admin
- [ ] `UserController` 新增 `/user/reset/password`、`/user/ban`，均 `@AuthCheck(mustRole = ADMIN_ROLE)`
- [ ] 新增 DTO：`ResetPasswordRequest`、`UserBanRequest`

### T6 编译

- [ ] `.\mvnw.cmd -q clean compile` exit 0

### T7 测试

- [ ] 新增 `LoginTokenManagerTest`（`@SpringBootTest`）：create → get 命中 → remove → get 为 null
- [ ] `.\mvnw.cmd test` 全绿（原 4 项 + 新增 1 项）

### T8 运行期实测

- [ ] `package` + 启动（默认 profile）
- [ ] V3 Web 通道：cookie 登录 → `/user/get/login` 成功
- [ ] V4 Token 通道：`curl -H "X-Login-Token: <token>"` 且不带 cookie → 成功
- [ ] V5 token 无效时回落 session，不误判
- [ ] V6 注销后 token key 消失，旧 token → 40100
- [ ] V7 学生 token 调 `/user/reset/password` → 40101
- [ ] V8 检索 `sessionKey` 落点：仅 `WxSessionCache`、yml、plan 文档

---

## 3. 回滚点

| 粒度 | 手段 |
| --- | --- |
| 配置 | `git checkout -- src/main/resources/application.yml src/main/java/.../MainApplication.java` |
| 代码 | 新增文件直接删除；改动文件 `git checkout --` |
| Redis | 停进程即可，应用回到"启动但不提供 token"的降级态 |

---

## 4. 禁止事项

1. 不切 `spring.session.store-type: redis`（Web 仍用 HttpSession）
2. 不引入新依赖
3. 不改表结构、不动业务模块
4. `session_key` 不入 Entity/VO/日志/响应
5. 不在拦截器内查库
6. 不把 Redis 注册为 Windows 服务
