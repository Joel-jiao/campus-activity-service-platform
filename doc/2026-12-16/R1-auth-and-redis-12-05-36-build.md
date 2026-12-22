# R1 认证与用户 + Redis 接入 · 执行记录（build）

| 项目 | 内容 |
| --- | --- |
| 阶段 | R1 |
| 主题 | `R1-auth-and-redis` |
| 时间戳 | 2026-12-16 12-05-36 |
| 依据 | `R1-auth-and-redis-12-05-36-plan.md` / `-task.md` |
| 环境 | JDK 1.8.0_514 · Maven 3.8.1 · MySQL 8.0.46 `casp_db` · **本地 Redis 5.0.14.1（6379，database 2）** |
| 代码改动 | 新增 8 个类、修改 7 个文件，无新增依赖 |
| 执行结论 | **G2 达成**：双通道鉴权可用、Redis token 可见且 TTL 生效、Web 行为与改造前一致；过程中发现并修正一处隐式配置被接管的高危问题 |

---

## 1. 门禁判定

| 编号 | 验证项 | 结论 | 证据 |
| --- | --- | --- | --- |
| V1 | Redis 可用 | **通过** | `PING=PONG`；`SELECT 2` 可见 `casp:auth:token:*` |
| V2 | 启动成功 | **通过** | `Started MainApplication in 11.989 seconds`，无 `APPLICATION FAILED` |
| V3 | Web 通道不回归 | **通过** | 仅带 cookie 调 `/user/get/login` → `code=0` |
| V4 | Token 通道 | **通过** | 仅带 `X-Login-Token`、**不带 cookie** → `code=0` |
| V5 | token 优先级与容错 | **通过** | 无效 token + 有效 cookie → 回落 session、`code=0` |
| V6 | 登出吊销 | **通过** | 登出后 Redis key 消失，旧 token → `{"code":40100}` |
| V7 | 越权拦截 | **通过** | 学生 token 调 `/user/reset/password` → `{"code":40101}` |
| V8 | `session_key` 不落地 | **通过** | 全仓 13 处命中均为 `WxSession`/`WxSessionCache`/脱敏键名/注释，无 VO、无响应、无日志输出 |
| V9 | 测试 | **通过** | `Tests run: 6, Failures: 0, Errors: 0, Skipped: 1`，`BUILD SUCCESS` |
| V10 | Redis 故障降级（追加） | **通过** | Redis 停机后：cookie 请求 `code=0`；token 请求返回结构化 `{"code":50000,"message":"登录服务暂不可用，请稍后重试"}` |

---

## 2. 改动清单

### 2.1 新增（8 个）

```text
src/main/java/.../cache/LoginTokenManager.java        签发/解析/续期/吊销 token
src/main/java/.../cache/WxSession.java                会话缓存 POJO（刻意不实现 toString）
src/main/java/.../cache/WxSessionCache.java           session_key 唯一存放位置
src/main/java/.../model/context/UserContext.java      ThreadLocal 用户上下文
src/main/java/.../aop/LoginTokenInterceptor.java      解析 X-Login-Token + 清理上下文
src/main/java/.../model/dto/user/ResetPasswordRequest.java
src/main/java/.../model/dto/user/UserBanRequest.java
src/test/java/.../cache/LoginTokenManagerTest.java    2 个用例
```

### 2.2 修改（7 个）

| 文件 | 改动 |
| --- | --- |
| `application.yml` | 新增 `spring.redis`（database 2 / 连接池 / `${REDIS_*}`）、`casp.wx.{enabled,token-ttl,session-key-ttl}`；**显式设置 `spring.session.store-type: none`** |
| `MainApplication.java` | 删除 `exclude = {RedisAutoConfiguration.class}` 及 import |
| `config/CorsConfig.java` | 实现 `addInterceptors`，注册 token 解析拦截器（排除文档路径） |
| `model/vo/LoginUserVO.java` | 新增 `loginToken` 字段（纯增量） |
| `service/UserService.java` | 新增 `resetPassword`、`updateUserBan` |
| `service/impl/UserServiceImpl.java` | 登录签发 token、双通道 `getLoginUser`、封禁校验、登出双通道失效、两个管理方法 |
| `controller/UserController.java` | 新增 `/user/reset/password`、`/user/ban`（均 `@AuthCheck(ADMIN)`） |

---

## 3. 关键实现

### 3.1 双通道取用户（token 优先，session 兜底）

```java
@Override
public User getLoginUser(HttpServletRequest request) {
    User currentUser = resolveTokenUser(request);
    if (currentUser == null) {
        currentUser = resolveSessionUser(request);
    }
    if (currentUser == null) {
        throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
    }
    return currentUser;
}
```

`resolveTokenUser` 先读 `UserContext`（拦截器已解析，避免重复访问 Redis），未命中再按 header 解析；Redis 异常时抛出结构化错误而不是放行：

```java
} catch (Exception e) {
    // Redis 不可用：token 通道快速失败并返回结构化错误，不降级为"放行"（避免鉴权被绕过）
    log.error("login token channel unavailable: {}", e.getMessage());
    throw new BusinessException(ErrorCode.SYSTEM_ERROR, "登录服务暂不可用，请稍后重试");
}
```

`checkLoginable` 在两条通道取用户后统一校验 `ban` —— 因为 token 通道不经过 `@AuthCheck`，缺少这一步封禁用户可绕过注解接口。

### 3.2 拦截器只解析不鉴权

```java
public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    try {
        String token = request.getHeader(LOGIN_TOKEN_HEADER);
        Long userId = loginTokenManager.getUserId(token);
        if (userId != null) {
            UserContext.set(userId);
        }
    } catch (Exception e) {
        // Redis 不可用时不阻断请求：降级为仅 session 通道
        log.warn("login token resolve failed, fallback to session channel: {}", e.getMessage());
    }
    return true;
}

public void afterCompletion(...) {
    UserContext.clear();   // 必须清理，防线程复用串号
}
```

### 3.3 Key 规范落地

| Key | Value | TTL 实测 |
| --- | --- | --- |
| `casp:auth:token:{token}` | `userId` | `TTL = 604799`（配置 604800） |
| `casp:wx:sess:{token}` | JSON | 配置 7200，R8 启用 |

写死前缀为私有常量，未新增全局常量类（两处前缀各归各自 Manager）。

---

## 4. 关键发现：隐式 Redis 会话存储（已修正）

### 4.1 现象

移除 `RedisAutoConfiguration` 排除项后，停掉 Redis，仅带 cookie 的普通请求返回 **Tomcat 500 HTML 页面**：

```text
Exception Processing ErrorPage[errorCode=0, location=/error]
org.springframework.dao.QueryTimeoutException: Redis command timed out;
nested exception is io.lettuce.core.RedisCommandTimeoutException: Command timed out after 3 second(s)
```

### 4.2 根因

`spring-session-data-redis` 在 classpath 上，且 `spring.session.store-type` 被注释 → Spring Boot **自动选中 Redis 作为 HttpSession 存储**。于是：

- `request.getSession()` 的每次读写都走 Redis；
- Redis 故障 = 全站 Web 请求 500，与"Redis 只承载 token 与 session_key"的设计直接冲突；
- 原计划的"不切分布式 session"在配置层被隐式推翻，属于**沉默的行为变更**。

### 4.3 修正

```yaml
spring:
  session:
    # 显式关闭 Redis 会话存储：spring-session-data-redis 在 classpath 上时 Boot 会自动选中 Redis 存储，
    # 那会让 Web 登录态强依赖 Redis（Redis 故障即全站 500）。Redis 只承载 loginToken 与 session_key。
    store-type: none
```

修正后实测：

```text
redis-cli -n 2 keys "spring:session*"   => 空
redis-cli -n 2 keys "casp:*"            => casp:auth:token:050b2eb1...
```

Redis 停机后 cookie 请求仍 `code=0`，token 请求返回结构化 50000（见 V10）。

> 该问题若未发现，会在上线后表现为"Redis 抖动 → 全站不可用"，属高危；已列入质量门禁检查项。

---

## 5. 运行期证据

### 登录返回 token

```json
{"code":0,"data":{"id":"1","userName":"超级管理员","userRole":"admin",...,"loginToken":"80e5bb51863644b79e9c4cee30320ab2"},"message":"ok"}
```

`loginToken` 为 32 位十六进制（UUID 去横线）。

### 三通道对照

| 场景 | 请求 | 结果 |
| --- | --- | --- |
| V3 | `-b cookie` 无 header | `code=0` |
| V4 | 无 cookie，`-H "X-Login-Token: <token>"` | `code=0` |
| V5 | 有效 cookie + 无效 token | `code=0`（回落 session） |
| V6 | 登出后再用旧 token | `{"code":40100,"message":"未登录"}` |
| V7 | 学生 token → `/user/reset/password` | `{"code":40101,"message":"无权限"}` |

### 测试

```text
Tests run: 2, ... - in com.yupi.springbootinit.cache.LoginTokenManagerTest
Tests run: 6, Failures: 0, Errors: 0, Skipped: 1
BUILD SUCCESS
```

---

## 6. 偏差与未验证项

| 序号 | 项 | 说明 |
| --- | --- | --- |
| 1 | 备份 A9 仍未做 | 沿用上一轮结论（TD-13），本轮不涉及数据变更 |
| 2 | 改密不踢旧 token | 未维护 `userId → token` 反向索引，`resetPassword` 后已签发 token 仍有效至过期。plan-wxmini §5.3 的 `casp:wx:sess:idx:{userId}` 属可选键，R8 落地时一并实现（TD-14） |
| 3 | `isAdmin(HttpServletRequest)` 仍只读 session | 当前无调用方（`@AuthCheck` 走 `getLoginUser`），token 用户不受影响；若后续使用需同步改造（TD-15） |
| 4 | Redis 未注册为 Windows 服务 | 按 plan 刻意不注册；进程随终端关闭而停。复启命令：`& "C:\Users\joel\redis\bin\redis-server.exe" --port 6379` |
| 5 | `/user/ban` 未做"封禁即踢线" | 依赖 `checkLoginable` 在下一次请求拦截，Redis 中 token 不会立即删除 |
| 6 | `prod` profile 未验证 | 本轮只验证默认 `dev` profile；`prod` 的 Redis 配置继承公共段，理论一致但未实跑 |
| 7 | 并发下 token 签发性能 | 未压测；单次登录多一次 Redis 写 |

---

## 7. 遗留登记（追加）

| 编号 | 级别 | 问题 | 归属 |
| --- | --- | --- | --- |
| TD-14 | P2 | 缺 `userId → token` 索引，改密/封禁无法立即踢线 | R8 |
| TD-15 | P2 | `isAdmin(HttpServletRequest)` 仅支持 session 通道 | 有调用方时修复 |
| TD-16 | P1 | 生产环境必须为 Redis 设密码并限制内网可达（当前本地无密码） | R9 上线检查项 |

---

## 8. 产出物

| 类型 | 路径 |
| --- | --- |
| Plan | `doc/2026-12-16/R1-auth-and-redis-12-05-36-plan.md` |
| Task | `doc/2026-12-16/R1-auth-and-redis-12-05-36-task.md` |
| Build（本文） | `doc/2026-12-16/R1-auth-and-redis-12-05-36-build.md` |
| 运行期日志 | `target/r1-app*.log`（临时产物，不入库） |
