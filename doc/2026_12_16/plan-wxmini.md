# 微信小程序登录 · 技术实现方案（plan.md）

| 项目 | 内容 |
| --- | --- |
| 文档版本 | v1.0 |
| 变更类型 | 数据库表结构变更 + 登录认证链路改造（上线级） |
| 影响数据库 | `casp_db`.`user` |
| 影响服务 | 用户认证、账号管理、缓存（Redis）、接口鉴权 |
| 关联文档 | 后端总体开发计划已归档至 `plan-backend.md`；执行规范见 `agent.md`；M0 施工细节见 `task.md` |
| 上线形态 | 微信小程序 + 既有 Web 双端登录并存 |

> **前置依赖（阻断项）**：本方案建立在 `task.md` 的 M0 基线之上。当前代码仍使用模板的 `isDelete`、`IdType.ASSIGN_ID`、MD5 口令，而库结构已是 `deleteTime` + 自增主键。**M0 未完成前，任何微信登录的写库操作都会失败**（未知列 / 主键策略冲突）。上线排期必须把 M0 置于本方案之前。

---

## 1. 背景与目标

### 1.1 背景

平台即将开启微信小程序，需要解决三件事：

1. **小程序用户没有学号账号**，不能沿用现有"账号 + 密码"注册登录。
2. **同一自然人在多端出现**（小程序 / 公众号 / 未来 App），需要用 `unionId` 归并，避免重复建号。
3. **`session_key` 是会话密钥**，一旦落库即形成长期可解密的数据资产风险，必须只在缓存中存在。

### 1.2 目标

| 编号 | 目标 | 度量 |
| --- | --- | --- |
| G1 | 小程序可完成"静默登录 → 绑定学号 → 正常使用"全流程 | 端到端联调通过 |
| G2 | 非微信用户（存量 Web 账号）不受任何影响 | 三列 NULL，无唯一键冲突 |
| G3 | `session_key` 零落库、零进日志、零出接口 | 代码检索 + 库表检索 + 抓包三重验证 |
| G4 | 同一 openid 并发登录不产生重复账号 | 唯一索引兜底，重复注册数 = 0 |
| G5 | 支持多实例部署与灰度开关 | Redis 共享会话；开关可一键关闭小程序入口 |

### 1.3 非目标

- 不做微信支付、订阅消息、分享裂变。
- 不改动活动/报名/签到等业务逻辑。
- 不迁移到 OAuth2/JWT 体系（本期采用 Redis Token，见第 5 章）。
- 不做小程序前端页面（仅约定接口契约）。

---

## 2. 字段变更说明

### 2.1 变更内容（已在 `sql/create_table.sql` 落地）

```sql
-- user 表新增三列（位于 userRole 之后）
`miniOpenId` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '小程序openid；小程序注册用户必填(应用层校验)，非微信用户为NULL',
`unionId`    varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开放平台全局唯一id；绑定开放平台后返回，非必填',
`mpOpenId`   varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '公众号openid；仅服务号场景使用，非必填',

-- 唯一索引（单列）
UNIQUE KEY `uk_miniOpenId` (`miniOpenId`),
UNIQUE KEY `uk_unionId`    (`unionId`),
UNIQUE KEY `uk_mpOpenId`   (`mpOpenId`),
```

### 2.2 字段语义与写入时机

| 字段 | 类型 | 可空 | 唯一 | 语义 | 写入时机 | 数据来源 |
| --- | --- | --- | --- | --- | --- | --- |
| `miniOpenId` | varchar(64) | 是 | 是 | 小程序内唯一用户标识 | 小程序首次登录即写入；后续不变 | `code2Session` 返回的 `openid` |
| `unionId` | varchar(64) | 是 | 是 | 开放平台全局标识，跨小程序/公众号/App 一致 | 微信返回时写入；未绑定开放平台则为 NULL，后续可补写 | `code2Session` 返回的 `unionid`（可能不返回） |
| `mpOpenId` | varchar(64) | 是 | 是 | 公众号 openid，仅服务号场景 | 公众号网页授权/消息事件时写入 | 公众号 OAuth2 返回的 `openid` |

### 2.3 三个字段的关系

```
自然人（一个真实学生）
 ├── miniOpenId   小程序身份（必填于小程序链路）
 ├── mpOpenId     公众号身份（有服务号才存在）
 └── unionId      开放平台身份（绑定开放平台后才有，跨端归并的唯一可靠依据）
```

归并优先级：`unionId > miniOpenId > 手机号(二次校验) > 新建`。详见 5.4。

### 2.4 关于"必填"的口径澄清（重要）

需求同时要求「`miniOpenId` 必填」与「NULL 不参与唯一冲突」。二者在库层面不可同时成立，故按如下口径落地：

| 层面 | 规则 | 理由 |
| --- | --- | --- |
| 数据库 | 列 **允许 NULL**，默认 NULL | MySQL/InnoDB 唯一索引对 NULL 不做唯一性校验，多行 NULL 可共存；若设 `NOT NULL DEFAULT ''`，存量 Web 用户与种子账号会全部写 `''`，直接撞唯一键，建表即失败 |
| 应用层 | **小程序登录链路强制非空**：`wxMiniLogin` 拿到 openid 为空则抛 `WX_OPENID_MISSING`，不落库 | 保证"小程序注册用户必有 miniOpenId"这一业务事实 |
| 其它入口 | Web 注册 / 管理员新增用户：`miniOpenId` 保持 NULL | 非微信用户合法存在 |

> 该口径必须写进接口文档与代码注释，避免后续开发误判为"库里允许空，所以业务也允许空"。

### 2.5 对代码模型的影响

| 对象 | 变更 |
| --- | --- |
| `model/entity/User` | 新增 `miniOpenId`；保留 `unionId`、`mpOpenId`（模板原有，与本次库结构一致） |
| `UserVO` / `LoginUserVO` | **不暴露**三个 openid 字段（属内部标识，前端无用途） |
| `UserQueryRequest` | 增加 `miniOpenId` 精确查询（仅管理端排障可用） |
| `UserMapper.xml` | `resultMap` 与 `Base_Column_List` 同步补三列；`select` 不得返回 `session_key`（本就不存在该列） |

### 2.6 明确不做的事

- **不新增 `session_key` 列、不新增任何存放密钥的表**。库中刻意不存在该字段，任何"临时存一下方便调试"的诉求一律拒绝。
- 不新增 `wx_user` 关联表（三列已足够表达单人多端身份；若未来接入 App，再评估拆表）。

---

## 3. 索引设计规范

### 3.1 设计原则

| 编号 | 规范 | 说明 |
| --- | --- | --- |
| I1 | 外部身份标识一律建**单列唯一索引** | `uk_miniOpenId`/`uk_unionId`/`uk_mpOpenId`，防止重复建号 |
| I2 | 可空唯一列依赖 InnoDB 的 NULL 语义，**禁止 `DEFAULT ''`** | InnoDB 唯一索引中 NULL 互不相等，多行 NULL 合法；`''` 是真实值，会互相冲突 |
| I3 | 命名规范：唯一键 `uk_<字段>`，普通索引 `idx_<字段>` | 与既有 `uk_userAccount`、`idx_studentNo` 保持一致 |
| I4 | 不使用前缀索引 | openid 查询均为全值等值匹配，前缀索引无法用于等值命中且易冲突 |
| I5 | 索引列长度受控 | utf8mb4 下 `varchar(64)` = 256 字节，远低于 InnoDB 单列 3072 字节上限，无需前缀截断 |
| I6 | 索引变更必须走增量 DDL + 变更单 | 禁止直接改 `create_table.sql` 后在生产重跑（脚本含 `DROP TABLE`） |
| I7 | 唯一键冲突必须在应用层转成业务错误码 | `DuplicateKeyException` → `WX_ACCOUNT_BOUND`（见 5.7），不得把 SQL 异常透出给小程序 |

### 3.2 与逻辑删除的取舍（需产品确认一次）

当前 `user` 表使用 `deleteTime` 逻辑删除，而三个唯一索引是**单列**的。含义如下：

| 场景 | 单列唯一（本方案） | 复合唯一 `(openId, deleteTime)`（备选） |
| --- | --- | --- |
| 账号被逻辑删除后，同一微信号再次登录 | 命中旧行（`deleteTime` 非空）→ **拒绝登录，提示账号已注销** | 允许新建一行，旧行保留 |
| openid 被他人"抢注"的风险 | 无（原主注销后仍占位） | 有（需额外风控） |
| 数据可追溯性 | 好（一个微信只有一行历史） | 一般（多行需按 deleteTime 取最新） |

**本方案选择单列唯一**，理由是"微信号与账号的一对一关系比账号回收更重要"。配套规定：

- 小程序登录命中已注销账号时，返回 `ACCOUNT_CANCELLED`，并引导走"账号恢复"流程（管理端将 `deleteTime` 置 NULL）。
- 若产品明确要求"注销后允许重新注册"，则索引改为 `(miniOpenId, deleteTime)`，且必须同时调整登录查询逻辑（按 `deleteTime IS NULL` 取有效行），二者必须同批发布，不可只改其一。

### 3.3 索引容量与写入成本

| 指标 | 估算 | 说明 |
| --- | --- | --- |
| `user` 表索引数量 | 4 个唯一键 + 1 个普通索引 | `uk_userAccount`、三个 openid 唯一键、`idx_studentNo` |
| 单条索引增量 | ≈ 70~90 字节/行 | 3 个 `varchar(64)` + 主键指针 |
| 写入放大 | 可忽略 | 用户表写频率低（注册/资料更新） |
| 1 万用户占用 | < 1 MB | 无需分表 |

### 3.4 上线前的索引就绪检查

```sql
-- 必须看到 3 个 UNIQUE 索引，且 Non_unique = 0
SHOW INDEX FROM `user` WHERE Key_name IN ('uk_miniOpenId','uk_unionId','uk_mpOpenId');
-- 列定义必须为 DEFAULT NULL（不是 NOT NULL、不是 DEFAULT ''）
SHOW FULL COLUMNS FROM `user` LIKE '%OpenId';
```

---

## 4. 微信登录流程改造

### 4.1 现状

| 项 | 现状 | 问题 |
| --- | --- | --- |
| 登录方式 | `POST /user/login` 账号 + 密码，写 `HttpSession` | 小程序无账号密码 |
| 会话载体 | `HttpSession`（内存，`RedisAutoConfiguration` 被 exclude） | 多实例不共享；小程序 cookie 管理繁琐 |
| 缓存 | 未启用 Redis | `session_key` 无处安放 |
| 微信相关 | `wx-java-mp`（公众号）+ `WxOpenConfig`（开放平台） | 缺小程序能力；`/login/wx_open` 依赖已被移除的 `unionId` 字段，属死链路 |

### 4.2 目标架构

```
小程序                  后端                                  基础设施
  │  wx.login → code     │
  ├─────────────────────>│ POST /wx/mini/login
  │                      │  ① 校验开关/参数
  │                      │  ② code2Session(appid,secret,code)
  │                      │     ← openid / session_key / unionid
  │                      │  ③ 按 unionId → openid 匹配用户
  │                      │     未命中 → 创建（miniOpenId 必填校验）
  │                      │  ④ 生成 loginToken(UUID)
  │                      │  ⑤ session_key + identity 写 Redis(TTL)
  │  ← loginToken        │  ⑥ 返回 token（绝不返回 session_key）
  │                      │
  │  后续请求 header      │
  │  X-Login-Token       │
  ├─────────────────────>│ LoginTokenInterceptor → Redis 取 userId
  │                      │   → UserContext / getLoginUser 双通道
```

### 4.3 新增/改造清单

| 层 | 对象 | 动作 |
| --- | --- | --- |
| 依赖 | `pom.xml` | 新增 `wx-java-miniapp-spring-boot-starter:4.4.0`（与既有 wx-java-mp 同版本线） |
| 配置 | `application*.yml` | 删除 `RedisAutoConfiguration` 排除；新增 `spring.redis`、`wx.miniapp.*`、`casp.wx.*` 自定义项 |
| 配置类 | `config/WxMiniConfig` | 装配 `WxMaService`（appid/secret 从环境变量注入） |
| 配置类 | `config/RedisConfig` | `StringRedisTemplate` + JSON 序列化；不注册 JDK 序列化器 |
| 配置类 | `config/WxMiniProperties` | `enabled` 开关、`sessionKeyTtl`、`tokenTtl`、`loginCodeTtl` |
| Manager | `manager/WxMiniManager` | 封装 `code2Session`、`getPhoneNumber`；统一解析 errcode |
| Cache | `cache/WxSessionCache` | `session_key` / 身份的 Redis 读写；唯一写入口 |
| Service | `service/WxMiniAuthService`（+Impl） | 登录编排、账号匹配、绑定、注销 |
| Controller | `controller/WxMiniAuthController` | 5 个接口（见 4.4） |
| AOP/拦截 | `aop/LoginTokenInterceptor` + `config/WebMvcConfig` | 解析 `X-Login-Token`，写入 `UserContext` |
| 上下文 | `utils/UserContext`（ThreadLocal） | 供业务层取当前用户 |
| 改造 | `service/impl/UserServiceImpl#getLoginUser` | 双通道：先 token → Redis；再回退 session |
| 改造 | `service/UserService` | 删除 `userLoginByMpOpen` 与 `controller` 的 `/login/wx_open` |
| 枚举/错误码 | `common/ErrorCode` | 新增微信相关错误码（见 5.7） |

### 4.4 接口设计

> 统一前缀 `/api`，统一返回 `BaseResponse<T>`。除标注外均无需登录。

| 方法 | 路径 | 鉴权 | 请求 | 响应（data） | 说明 |
| --- | --- | --- | --- | --- | --- |
| POST | `/wx/mini/login` | 公开（开关校验） | `{ "code": "081xxx" }` | `{ loginToken, userId, needBind, needPhone, userInfo }` | 静默登录；`needBind=true` 表示未绑定学号 |
| POST | `/wx/mini/phone` | 需 `loginToken`（未绑定也允许） | `{ "code": "手机号快速验证 code" }` | `{ phone }`（脱敏返回可选） | 新版"手机号快速验证"组件：直接传 code 换取，**不依赖 session_key 解密** |
| POST | `/wx/mini/bind` | 需 `loginToken` | `{ studentNo, password }` | `{ userId }` | 学号 + 密码绑定既有账号并归并身份 |
| GET | `/wx/mini/session` | 需 `loginToken` | — | `{ userId, needBind }` | 小程序启动时校验 token 是否有效 |
| POST | `/wx/mini/logout` | 需 `loginToken` | — | `true` | 删除 Redis 会话 |

**登录响应示例**

```json
{
  "code": 0,
  "data": {
    "loginToken": "9f2c1d7a4e8b4f3a9c0e",
    "userId": "2",
    "needBind": false,
    "needPhone": true,
    "userInfo": { "id": "2", "userName": "张同学", "userRole": "user" }
  },
  "message": "ok"
}
```

> `userId` 为字符串（`JsonConfig` 已把 `Long` 序列化为 String），前端不得按数字处理。

### 4.5 登录编排（伪代码）

```java
@Transactional(rollbackFor = Exception.class)
public WxLoginVO login(String code, HttpServletRequest request) {
    ThrowUtils.throwIf(!wxMiniProperties.isEnabled(), ErrorCode.WX_DISABLED);
    ThrowUtils.throwIf(StringUtils.isBlank(code), ErrorCode.PARAMS_ERROR);

    // 1. 换取微信身份（外部调用，失败直接抛，不落库）
    WxMaJscode2SessionResult session = wxMiniManager.code2Session(code);
    String openId  = session.getOpenid();
    String unionId = session.getUnionid();
    String sessionKey = session.getSessionKey();
    ThrowUtils.throwIf(StringUtils.isBlank(openId), ErrorCode.WX_OPENID_MISSING);
    ThrowUtils.throwIf(StringUtils.isBlank(sessionKey), ErrorCode.WX_SESSION_ERROR);

    // 2. 账号匹配：unionId → miniOpenId → 新建
    User user = matchUser(unionId, openId);
    if (user == null) {
        user = createWxUser(openId, unionId);   // miniOpenId 此处必填校验
    } else {
        checkLoginable(user);                   // ban / 注销 拦截
        fillUnionIdIfAbsent(user, unionId);     // unionId 后到则补写
        fillMiniOpenIdIfAbsent(user, openId);
    }

    // 3. 签发 token + 写缓存（session_key 仅入 Redis）
    String token = UUID.randomUUID().toString().replace("-", "");
    wxSessionCache.save(token, user.getId(), openId, unionId, sessionKey);

    return buildVO(token, user);
}
```

关键约束：

- **`session_key` 在方法内以局部变量流转，只交给 `WxSessionCache`**，不进入任何 Entity、DTO、VO、日志。
- `code2Session` 是外部 HTTP 调用，必须在事务开启前完成或拆出事务，避免长事务占用连接。
- 创建用户时若唯一键冲突（并发），捕获 `DuplicateKeyException` 后**重新查询一次**并继续走登录，不向前端报错。

### 4.6 认证链路改造（双通道）

```java
// UserServiceImpl#getLoginUser
public User getLoginUser(HttpServletRequest request) {
    // 通道一：小程序 token（Redis）
    Long tokenUserId = UserContext.getUserId();       // 由拦截器解析 X-Login-Token 写入
    if (tokenUserId == null) {
        tokenUserId = loginTokenResolver.resolve(request);
    }
    if (tokenUserId != null) {
        User user = getById(tokenUserId);
        ThrowUtils.throwIf(user == null, ErrorCode.NOT_LOGIN_ERROR);
        return user;
    }
    // 通道二：原有 Web session（保持不变）
    Object obj = request.getSession().getAttribute(USER_LOGIN_STATE);
    ...
}
```

约束：

1. **不能改动 Web 登录的行为**：老前端只带 cookie，必须继续可用。
2. 两个通道同时存在时，**token 优先**。
3. 拦截器只做"解析 + 放行/拒绝"，不查库（取 userId 后由 Service 查），避免每个请求两次查询。
4. `@AuthCheck` 依赖 `getLoginUser`，改造后自动兼容两种登录态，无需改注解逻辑。

### 4.7 账号匹配规则（决定是否重复建号）

| 优先级 | 条件 | 处理 |
| --- | --- | --- |
| 1 | `unionId` 命中既有用户 | 直接登录；若该用户 `miniOpenId` 为空则补写 |
| 2 | `miniOpenId` 命中既有用户 | 直接登录；若返回了 `unionId` 且该列为空则补写 |
| 3 | 以上都未命中，但请求带手机号且与某 `userPhone` 唯一匹配 | 进入"绑定确认"（不自动合并，需用户输入学号密码二次确认） |
| 4 | 均未命中 | 新建用户：`userAccount` 生成规则见下 |

`userAccount` 生成规则（`NOT NULL` 且唯一）：
- 优先 `wx_` + openid 后 8 位（可读、稳定、便于排障）；
- 冲突时退化为 `wx_` + 随机 10 位并重试 3 次；
- 新建用户 `userPassword` 写入**随机 BCrypt 密文**（禁止空密码、禁止固定值），确保账号不能被密码登录"捡漏"。
- `userRole` 固定 `user`；`studentNo`/`userName` 等保持 NULL，待绑定/完善资料时补。

### 4.8 已删除/封禁账号

| 情形 | 处理 | 错误码 |
| --- | --- | --- |
| `userRole = 'ban'` | 拒绝登录 | `FORBIDDEN_ERROR` |
| `deleteTime` 非空（已注销） | 拒绝登录，提示联系管理员恢复 | `ACCOUNT_CANCELLED` |
| 绑定时学号已被其他 `miniOpenId` 占用 | 拒绝，提示"该学号已绑定其他微信" | `STUDENT_NO_BOUND` |
| 绑定时密码错误 | 拒绝，计数限流 | `PARAMS_ERROR` + 限流 |

---

## 5. 缓存存储策略

### 5.1 为什么必须用 Redis

| 诉求 | 内存 Map | Redis |
| --- | --- | --- |
| 多实例共享会话 | 不支持 | 支持 |
| 过期自动清理 | 需自写清理线程 | 原生 TTL |
| 重启不丢登录态 | 丢失 | 保留 |
| `session_key` 集中管控（便于审计/一键失效） | 分散 | 集中 |

结论：`session_key` **必须**入 Redis；内存方案不接受（会随实例重启丢失，且多实例解密失败）。

### 5.2 Redis 接入改造

```yaml
spring:
  redis:
    database: 2                # 与业务缓存分库，避免误删
    host: ${REDIS_HOST:127.0.0.1}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}
    timeout: 3000ms
    lettuce:
      pool: { max-active: 16, max-idle: 8, min-idle: 2 }

casp:
  wx:
    enabled: true              # 灰度开关：false 时所有 /wx/** 直接拒绝
    session-key-ttl: 7200      # session_key 缓存秒数
    token-ttl: 604800          # loginToken 有效期 7 天（滑动续期）
    login-code-ttl: 300        # code 防重放窗口
```

`MainApplication` 必须移除：

```java
@SpringBootApplication(exclude = {RedisAutoConfiguration.class})   // 删除 exclude
```

> 移除 exclude 后，若 Redis 不可用，应用启动不会失败，但微信登录会抛异常——这符合"fail-fast 到接口层"的预期，不能退化成"写库兜底"。

### 5.3 Key 规范

统一前缀 `casp:`，冒号分层，**禁止裸 key**。

| Key | 类型 | Value | TTL | 用途 |
| --- | --- | --- | --- | --- |
| `casp:wx:sess:{loginToken}` | String(JSON) | `{userId, openId, unionId, sessionKey, loginTime}` | 7200s | 登录会话 + 解密密钥 |
| `casp:auth:token:{loginToken}` | String | `userId` | 604800s | 鉴权索引（与 sess 分离，登出时同时删） |
| `casp:wx:code:{code}` | String | `1` | 300s | code 防重放（同一 code 只能用一次） |
| `casp:wx:bind:{userId}` | String | 失败次数 | 600s | 绑定密码错误限流 |
| `casp:wx:sess:idx:{userId}` | String | `loginToken` | 7200s | 反查并踢下线（可选） |

**为什么不把 token 与 session_key 放同一个 key**：
- `session_key` 生命周期短（2h，随微信侧失效），`loginToken` 生命周期长（7 天）；
- 解绑/踢人时只需删 sess，不影响用户继续浏览公开页面；
- 风险隔离：解密能力与鉴权能力分离，泄露面更小。

### 5.4 session_key 生命周期与刷新

| 事项 | 策略 |
| --- | --- |
| 首次获取 | `code2Session` 返回后立即写入，TTL 7200s（保守值，微信侧实际有效期不固定且可能提前失效） |
| 刷新 | 小程序每次冷启动调 `/wx/mini/login` 重新换取；`/wx/mini/session` 返回有效则复用 |
| 失效处理 | 解密类接口若发现 sess 不存在，返回 `WX_SESSION_ERROR`，前端重新 `wx.login` 后重试一次 |
| 主动失效 | 用户登出、解绑、封禁时立即 `DEL` |
| 过期清理 | 依赖 Redis TTL，不写清理 Job |

> **新版手机号获取不需要 session_key**：使用 `button open-type="getPhoneNumber"` 拿到的 `code`，服务端调 `phonenumber.getPhoneNumber` 直接换手机号，无需 `encryptedData + iv` 解密。本方案优先用新接口；`session_key` 缓存保留用于兼容旧版解密与未来敏感数据解密能力。

### 5.5 存储内容最小化

写入 Redis 的 JSON 仅允许这些字段：

```
userId / openId / unionId / sessionKey / loginTime
```

**禁止**写入：手机号明文、身份证、学号、密码、完整用户对象。
理由：缓存是"低信任存储"，越少敏感数据越好；需要用户资料时按 userId 回查数据库。

### 5.6 安全要求

| 要求 | 落地 |
| --- | --- |
| 密钥不入日志 | `WxSession` 类不实现 `toString()`；日志只打 `userId`/`openId` 前 6 位 |
| 密钥不出接口 | 所有 VO 不含 `sessionKey`；返回体评审列入发布检查项 |
| 密钥不入库 | 库中无该列；任何新增列 PR 需说明用途（评审清单项） |
| Redis 访问控制 | 生产必须设密码 + 仅内网/安全组可达；建议 `rename-command` 禁用 `FLUSHALL` |
| 传输安全 | 全站 HTTPS；token 走 header 而非 URL（防 Referer/日志泄漏） |
| 序列化安全 | 只用 JSON（`StringRedisTemplate`），禁用 JDK 序列化（防反序列化漏洞） |
| Token 强度 | UUID（32 位十六进制）+ 服务端校验，不自造可预测 token |
| 会话固定防护 | 每次登录生成新 token，不复用旧 token |

### 5.7 错误码（追加至 `common/ErrorCode`）

| 码 | 枚举名 | 含义 |
| --- | --- | --- |
| 40330 | `WX_DISABLED` | 小程序登录未开启 |
| 40331 | `WX_CODE_INVALID` | 登录 code 无效或已使用 |
| 40332 | `WX_OPENID_MISSING` | 未获取到 openid，登录失败 |
| 40333 | `WX_SESSION_ERROR` | 会话密钥失效，请重新登录 |
| 40334 | `WX_ACCOUNT_BOUND` | 该微信已绑定其他账号 |
| 40335 | `ACCOUNT_CANCELLED` | 账号已注销，请联系管理员恢复 |
| 40336 | `STUDENT_NO_BOUND` | 该学号已绑定其他微信 |
| 40337 | `BIND_FAILED` | 学号或密码错误（含限流提示） |

### 5.8 容量与性能

| 指标 | 估算 | 结论 |
| --- | --- | --- |
| 单会话内存 | ≈ 350~500 B（JSON） | 可忽略 |
| 1 万在线 | ≈ 5 MB | 单实例 redis 绰绰有余 |
| 登录 QPS | 峰值按 50 估 | 单次登录 1 次外部调用 + 2 次 Redis 写，无压力 |
| 鉴权开销 | 每请求 1 次 `GET` | 建议加本地 Caffeine 二级缓存（可选，P1） |

---

## 6. 兼容性处理方案

### 6.1 数据兼容

| 场景 | 风险 | 方案 |
| --- | --- | --- |
| 存量 Web 用户无 openid | 唯一索引冲突 | 三列 NULL，InnoDB 下不参与唯一校验，天然兼容（已用 2 行种子数据验证） |
| 存量数据已存在重复 openid | 建索引失败 | 上线前执行去重 SQL（保留最新一行，其余置 NULL），见附录 B |
| `userAccount` NOT NULL | 小程序新用户无账号 | 按 4.7 规则生成 `wx_xxxxxxxx` |
| 旧 MD5 口令 | 绑定校验失败 | 沿用 M0 的"登录时识别 32 位 MD5 → 校验通过后升级 BCrypt"策略 |
| 逻辑删除账号占用 openid | 无法重复注册 | 按 3.2 决策：拒绝登录 + 管理端恢复；如需允许重注册，改复合唯一（需同批改逻辑） |

### 6.2 接口兼容

| 变更 | 影响 | 处理 |
| --- | --- | --- |
| 删除 `/user/login/wx_open` | 若有调用方会 404 | 上线前确认无调用（当前为死链路，依赖已移除的 `unionId` 语义） |
| 新增 `/wx/mini/**` | 无 | 纯新增，开关控制 |
| `getLoginUser` 双通道 | 老前端无感 | token 缺失时走原 session 分支 |
| `UserVO` 不返回 openid | 无 | 前端本就不需要 |
| `Long`→String | 已存在 | 小程序侧按字符串处理 id |

### 6.3 配置兼容

| 项 | 说明 |
| --- | --- |
| `appId`/`secret` | 通过环境变量注入（`WX_MINI_APPID`/`WX_MINI_SECRET`），**禁止硬编码进仓库**；`application.yml` 只留占位 |
| 多环境 | dev 用测试号；prod 用正式号，配置分离 |
| 开关 | `casp.wx.enabled=false` 可一键关闭小程序入口，用于故障止血 |
| Redis 缺失 | 启动不失败；`/wx/**` 返回 `WX_SESSION_ERROR`；Web 登录不受影响 |

### 6.4 灰度与回滚

1. **灰度**：先对内部测试账号开放（`casp.wx.enabled=true` + 小程序体验版），观察 3 天登录成功率 ≥ 99%、无重复建号。
2. **回滚**：关闭开关即回滚接口层；数据库三列保留（可空，不影响旧代码）；
3. **不可回滚项声明**：已写入的 `miniOpenId`/`unionId` 数据保留即可，不回填、不清空。

### 6.5 与既有架构的冲突排查（已确认）

| 潜在冲突 | 结论 |
| --- | --- |
| `JsonConfig` 把 `Long` 转 String | 不影响，token 为字符串 |
| `map-underscore-to-camel-case: false` | 新列名驼峰，实体字段同名，无映射问题 |
| `AuthInterceptor` 依赖 session | 改造后走 `getLoginUser`，自动兼容 |
| Redis 与 session 混用 | 分库（`database: 2`），key 前缀隔离 |
| ES / 公众号残留 | 与本次无关，不引入 |

---

## 7. 上线验证步骤

### 7.1 阶段一：上线前静态检查（发布阻断项）

| 编号 | 检查项 | 方法 | 通过标准 |
| --- | --- | --- | --- |
| V-01 | M0 基线完成 | `mvn clean compile` + 启动 | 无 `Unknown column` |
| V-02 | 依赖就绪 | `mvn dependency:tree` | 含 `wx-java-miniapp`、`spring-boot-starter-data-redis` |
| V-03 | 无密钥硬编码 | 检索 `appId`/`secret` | 仅环境变量占位 |
| V-04 | `session_key` 零落库 | 检索 `sessionKey` 出现在 Entity/DTO/VO | 仅 `WxSessionCache`/`WxMiniManager` 内部 |
| V-05 | 日志脱敏 | 检索 `log.*session` | 无 sessionKey 打印 |
| V-06 | 排除项已移除 | 查 `MainApplication` | 无 `RedisAutoConfiguration` 排除 |

### 7.2 阶段二：数据库变更验证

| 编号 | 步骤 | 预期 |
| --- | --- | --- |
| D-01 | 备份：`mysqldump casp_db > backup.sql` | 文件非空 |
| D-02 | 执行增量 DDL（附录 A）或全量脚本 | 无报错 |
| D-03 | `SHOW FULL COLUMNS FROM user LIKE '%OpenId'` | 3 列，`Null=YES`，类型 varchar(64) |
| D-04 | `SHOW INDEX` 核对 | 3 个 UNIQUE，`Non_unique=0` |
| D-05 | **NULL 语义实测**：插入两条 `miniOpenId=NULL` 的用户 | 两条均成功（证明非微信用户不冲突） |
| D-06 | **唯一性实测**：插入两条相同 `miniOpenId` | 第二条报 `1062 Duplicate entry` |
| D-07 | 种子账号回归 | `admin`、`2023010101` 三列为 NULL，登录正常 |

```sql
-- D-05 示例（执行后清理）
INSERT INTO `user`(userAccount,userPassword,userRole,miniOpenId) VALUES ('t_null_1','x','user',NULL);
INSERT INTO `user`(userAccount,userPassword,userRole,miniOpenId) VALUES ('t_null_2','x','user',NULL);
-- D-06 示例：以下语句应失败
INSERT INTO `user`(userAccount,userPassword,userRole,miniOpenId) VALUES ('t_dup_1','x','user','oTEST_DUP');
INSERT INTO `user`(userAccount,userPassword,userRole,miniOpenId) VALUES ('t_dup_2','x','user','oTEST_DUP');
```

### 7.3 阶段三：接口功能验证

| 编号 | 用例 | 预期 |
| --- | --- | --- |
| F-01 | 首次 `wx.login` 登录 | 200，返回 `loginToken`，库中新增一行且 `miniOpenId` 非空 |
| F-02 | 同一微信再次登录 | 不新增用户行，`userId` 不变，返回新 token |
| F-03 | `code` 重复使用 | `WX_CODE_INVALID` |
| F-04 | 伪造/过期 `code` | `WX_SESSION_ERROR` 或 `WX_CODE_INVALID`，不落库 |
| F-05 | 未绑定用户访问业务接口 | 按策略拒绝，提示先绑定 |
| F-06 | 学号 + 密码绑定 | 绑定成功，`studentNo` 回填，原报名/学分数据可见 |
| F-07 | 同一学号被第二个微信绑定 | `STUDENT_NO_BOUND` |
| F-08 | 封禁用户登录 | `FORBIDDEN_ERROR` |
| F-09 | 注销用户登录 | `ACCOUNT_CANCELLED` |
| F-10 | 登出后携带旧 token 访问 | `NOT_LOGIN_ERROR` |
| F-11 | H5 账号密码登录 | 行为与改造前完全一致 |
| F-12 | 管理员接口越权（小程序学生） | `NO_AUTH_ERROR` |

**并发用例**（必须有）：

| 编号 | 用例 | 预期 |
| --- | --- | --- |
| F-13 | 同一 openid 并发 20 次登录 | `user` 表只增 1 行，20 次均返回有效 token |
| F-14 | 同一 code 并发 10 次 | 仅 1 次成功，其余 `WX_CODE_INVALID` |

### 7.4 阶段四：缓存与安全验证

| 编号 | 用例 | 预期 |
| --- | --- | --- |
| C-01 | `GET casp:wx:sess:{token}` | 存在，含 5 个字段 |
| C-02 | `TTL casp:wx:sess:{token}` | 接近 7200 且随访问递减 |
| C-03 | 登出后 key | 已删除 |
| C-04 | Redis 全库检索 `session_key` 之外的敏感数据 | 无手机号/学号明文 |
| C-05 | 数据库全表检索 `session` | `user` 表无相关列；`SHOW TABLES` 无 `wx_session` 之类表 |
| C-06 | 抓包 `/wx/mini/login` 响应 | 无 `sessionKey`、无 `openid` 明文 |
| C-07 | 应用日志检索 | 无 sessionKey |
| C-08 | Redis 宕机演练 | 微信登录失败并给出可读提示；H5 登录正常 |

### 7.5 阶段五：发布与观测

| 步骤 | 内容 |
| --- | --- |
| 1 | 低峰期发布，先执行 DDL（可空列 + 唯一索引，无锁风险；大表在线加索引建议 `ALGORITHM=INPLACE, LOCK=NONE`） |
| 2 | 发布应用（含 Redis 配置、开关默认 `false`） |
| 3 | 打开开关做内部验证（体验版小程序） |
| 4 | 观察指标 30 分钟：登录成功率、`code2Session` 失败率、唯一键冲突数、Redis 命中率、接口 P99 |
| 5 | 全量放开 |
| 6 | 保留旧版本镜像，异常时 5 分钟内可回滚 |

**告警阈值建议**：

| 指标 | 阈值 |
| --- | --- |
| 小程序登录失败率 | 5 分钟 > 5% |
| `code2Session` 调用失败 | 连续 3 次 |
| 唯一键冲突（`WX_ACCOUNT_BOUND`） | 5 分钟 > 10 次（可能是建号逻辑异常） |
| Redis 连接异常 | 任意一次 |
| 接口 P99 | `/wx/mini/login` > 800ms |

### 7.6 验收签署清单

- [ ] 数据库三列三索引就绪，NULL 语义与唯一性双向实测通过
- [ ] 小程序端完成"登录 → 绑定 → 业务访问 → 登出"闭环
- [ ] H5 登录回归通过，无行为变化
- [ ] `session_key` 三重验证（库/日志/响应）全部无命中
- [ ] 并发登录不重复建号
- [ ] 灰度期指标达标，回滚演练成功一次
- [ ] 配置密钥全部走环境变量，仓库无明文

---

## 8. 风险与应对

| 编号 | 风险 | 等级 | 应对 |
| --- | --- | --- | --- |
| R1 | `appSecret` 泄漏 | 高 | 环境变量注入 + 定期轮换 + 仓库密钥扫描 |
| R2 | `session_key` 落入日志/库 | 高 | 红线规则 + 发布检查项 V-04/V-05 + Code Review 必查 |
| R3 | 同一微信重复建号 | 高 | 唯一索引 + 归并优先级 + 并发重试 |
| R4 | `unionId` 未返回导致跨端分裂 | 中 | 绑定开放平台；未返回时以 miniOpenId 为准，后续补写 |
| R5 | 存量数据重复 openid 致索引创建失败 | 中 | 上线前去重 SQL + 预演 |
| R6 | Redis 单点故障 | 中 | 生产用哨兵/集群；开关可降级关闭小程序入口 |
| R7 | 手机号快速验证需企业主体资质 | 中 | 提前确认资质；未通过则退化为"学号绑定"路径 |
| R8 | 小程序审核不通过（类目/隐私协议） | 中 | 提前准备隐私协议与用户信息用途说明 |
| R9 | 与 M0 基线并行导致冲突 | 高 | 严格串行：M0 验收通过后再开小程序分支 |
| R10 | token 有效期过长被滥用 | 中 | 7 天 + 滑动续期 + 登出即删 + 异常登录告警 |
| R11 | 绑定接口被暴力尝试 | 中 | 按 userId/openid 限流（5 次/10 分钟）+ 失败锁定 |

---

## 9. 实施任务与优先级

| 阶段 | 任务 | 验收 |
| --- | --- | --- |
| W0 前置 | 完成 M0 基线（`deleteTime`、`AUTO`、BCrypt） | 见 `task.md` G3 |
| W1 数据层 | 实体补 `miniOpenId`；`UserMapper.xml` 同步；错误码追加 | 编译通过，查询三列正确 |
| W2 缓存接入 | 移除 Redis 排除、`RedisConfig`、`WxSessionCache`、key 规范落地 | C-01~C-05 通过 |
| W3 登录主链路 | `WxMiniManager`、`/wx/mini/login`、`/wx/mini/session`、token 拦截器、`getLoginUser` 双通道 | F-01~F-04、F-10、F-13 通过 |
| W4 绑定与治理 | `/wx/mini/bind`、`/wx/mini/phone`、`/wx/mini/logout`、限流、注销/封禁拦截 | F-05~F-09、F-14 通过 |
| W5 上线 | DDL 执行、灰度、监控告警、回滚演练 | 7.6 清单全绿 |

优先级：**W0、W1 为 P0（阻塞）**；W2、W3 为 P0（主流程）；W4 为 P1；W5 为 P0（上线必需）。

---

## 附录 A：老库增量 DDL

```sql
-- 0) 执行前确认列不存在
SELECT COUNT(*) FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user'
   AND COLUMN_NAME IN ('miniOpenId','unionId','mpOpenId');

-- 1) 加列（可空，兼容存量）
ALTER TABLE `user`
  ADD COLUMN `miniOpenId` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL
      COMMENT '小程序openid；小程序注册用户必填(应用层校验)，非微信用户为NULL' AFTER `userRole`,
  ADD COLUMN `unionId` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL
      COMMENT '开放平台全局唯一id；绑定开放平台后返回，非必填' AFTER `miniOpenId`,
  ADD COLUMN `mpOpenId` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL
      COMMENT '公众号openid；仅服务号场景使用，非必填' AFTER `unionId`;

-- 2) 去重（必须在建唯一索引之前；保留 id 最大的一行，其余置 NULL）
UPDATE `user` u
  JOIN (
    SELECT `miniOpenId`, MAX(`id`) AS keepId
      FROM `user` WHERE `miniOpenId` IS NOT NULL
     GROUP BY `miniOpenId` HAVING COUNT(*) > 1
  ) d ON u.`miniOpenId` = d.`miniOpenId` AND u.`id` <> d.keepId
   SET u.`miniOpenId` = NULL;

-- 3) 建唯一索引（在线 DDL）
ALTER TABLE `user`
  ADD UNIQUE KEY `uk_miniOpenId` (`miniOpenId`),
  ADD UNIQUE KEY `uk_unionId` (`unionId`),
  ADD UNIQUE KEY `uk_mpOpenId` (`mpOpenId`),
  ALGORITHM=INPLACE, LOCK=NONE;
```

## 附录 B：验证 SQL 汇总

```sql
-- 列与索引
SHOW FULL COLUMNS FROM `user` LIKE '%OpenId';
SHOW INDEX FROM `user` WHERE Key_name IN ('uk_miniOpenId','uk_unionId','uk_mpOpenId');

-- 证明 NULL 不参与唯一性（应返回 2 行）
SELECT COUNT(*) AS null_openid_rows FROM `user` WHERE `miniOpenId` IS NULL;

-- 确认无 session_key 列（应返回 0）
SELECT COUNT(*) FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME LIKE '%session%';

-- 确认无敏感缓存表
SELECT TABLE_NAME FROM information_schema.TABLES
 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME LIKE '%session%';

-- 重复 openid 巡检（应为空）
SELECT `miniOpenId`, COUNT(*) c FROM `user`
 WHERE `miniOpenId` IS NOT NULL GROUP BY `miniOpenId` HAVING c > 1;
```

## 附录 C：配置项清单

| 配置 | 值 | 说明 |
| --- | --- | --- |
| `wx.miniapp.appid` | `${WX_MINI_APPID}` | 小程序 AppID，环境变量注入 |
| `wx.miniapp.secret` | `${WX_MINI_SECRET}` | 小程序密钥，环境变量注入 |
| `spring.redis.host/port/password` | 环境变量 | 生产必须设密码 |
| `spring.redis.database` | 2 | 与业务缓存隔离 |
| `casp.wx.enabled` | true/false | 灰度与止血开关 |
| `casp.wx.session-key-ttl` | 7200 | `session_key` 缓存秒数 |
| `casp.wx.token-ttl` | 604800 | 登录 token 有效期 |
| `casp.wx.login-code-ttl` | 300 | code 防重放窗口 |

## 附录 D：代码骨架要点

```java
// 1) session_key 的唯一出口（禁止其他类直接读写该 key）
@Component
public class WxSessionCache {
    private static final String SESS_KEY = "casp:wx:sess:%s";
    private final StringRedisTemplate redis;

    public void save(String token, Long userId, String openId, String unionId, String sessionKey) {
        WxSession s = new WxSession(userId, openId, unionId, sessionKey, System.currentTimeMillis());
        String key = String.format(SESS_KEY, token);
        redis.opsForValue().set(key, JSONUtil.toJsonStr(s), Duration.ofSeconds(props.getSessionKeyTtl()));
        redis.opsForValue().set("casp:auth:token:" + token, String.valueOf(userId),
                Duration.ofSeconds(props.getTokenTtl()));
    }
    public WxSession get(String token) { /* ... */ }
    public void remove(String token) { /* 同时删 sess 与 auth */ }
}
```

```java
// 2) token 拦截器：只解析，不查库
public class LoginTokenInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) {
        String token = req.getHeader("X-Login-Token");
        if (StringUtils.isNotBlank(token)) {
            String userId = redis.opsForValue().get("casp:auth:token:" + token);
            if (StringUtils.isNotBlank(userId)) {
                UserContext.set(Long.valueOf(userId));
                redis.expire("casp:wx:sess:" + token, Duration.ofSeconds(props.getTokenTtl())); // 滑动续期
            }
        }
        return true;   // 是否登录由 @AuthCheck / getLoginUser 决定
    }
    @Override
    public void afterCompletion(...) { UserContext.clear(); }   // 必须清理，防线程复用污染
}
```

> `UserContext` 必须在 `afterCompletion` 中清理，否则线程池复用会导致"串号"——这是本方案最容易踩、后果最严重的一个坑。
