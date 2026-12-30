package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.springbootinit.aop.LoginTokenInterceptor;
import com.yupi.springbootinit.cache.LoginTokenManager;
import com.yupi.springbootinit.cache.WxSession;
import com.yupi.springbootinit.cache.WxSessionCache;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.config.WxMiniProperties;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.context.UserContext;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniBindRequest;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniLoginRequest;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniPhoneRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.vo.WxMiniBindVO;
import com.yupi.springbootinit.model.vo.WxMiniLoginVO;
import com.yupi.springbootinit.model.vo.WxMiniPhoneVO;
import com.yupi.springbootinit.model.vo.WxMiniSessionVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 小程序认证服务集成测试（真实 MySQL/Redis + 桩模式）
 * <p>
 * 所有夹具使用 r8 前缀 + nanoTime 保证唯一；不调用带 @OperationLog 的 Controller。
 *
 * @author campus-activity
 */
@SpringBootTest(properties = {"casp.wx.enabled=true", "casp.wx.stub-enabled=true"})
class WxMiniAuthServiceTest {

    @Resource
    private WxMiniAuthService wxMiniAuthService;

    @Resource
    private UserService userService;

    @Resource
    private LoginTokenManager loginTokenManager;

    @Resource
    private WxSessionCache wxSessionCache;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private WxMiniProperties wxMiniProperties;

    @Resource
    private PasswordEncoder passwordEncoder;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private ObjectMapper objectMapper;

    private final Set<Long> dbUserIds = new HashSet<>();

    private final Set<Long> redisUserIds = new HashSet<>();

    private final Set<String> tokens = new HashSet<>();

    private final Set<String> codeKeys = new HashSet<>();

    /**
     * 绑定失败限流键片段（按学号账户维度）
     */
    private final Set<String> bindAccountKeys = new HashSet<>();

    @AfterEach
    void cleanup() {
        UserContext.clear();
        wxMiniProperties.setEnabled(true);
        for (String token : tokens) {
            stringRedisTemplate.delete("casp:auth:token:" + token);
            stringRedisTemplate.delete("casp:wx:sess:" + token);
        }
        for (Long userId : redisUserIds) {
            stringRedisTemplate.delete("casp:wx:sess:idx:" + userId);
        }
        for (String accountKey : bindAccountKeys) {
            stringRedisTemplate.delete("casp:wx:bind:fail:" + accountKey);
            stringRedisTemplate.delete("casp:wx:bind:lock:" + accountKey);
        }
        for (String codeKey : codeKeys) {
            stringRedisTemplate.delete(codeKey);
        }
        for (Long userId : dbUserIds) {
            try {
                userService.removeById(userId);
            } catch (Exception ignored) {
                // 已逻辑删除或已清理
            }
        }
        tokens.clear();
        codeKeys.clear();
        bindAccountKeys.clear();
        dbUserIds.clear();
        redisUserIds.clear();
    }

    @Test
    void wt1_firstLoginCreatesUser() throws Exception {
        String openId = uid("r8openid");
        WxMiniLoginVO vo = login(openId, null);
        Assertions.assertNotNull(vo);
        Assertions.assertNotNull(vo.getLoginToken());
        Assertions.assertEquals(32, vo.getLoginToken().length());
        Assertions.assertNotNull(vo.getUserId());
        Assertions.assertTrue(vo.getNeedBind());
        Assertions.assertTrue(vo.getNeedPhone());
        Assertions.assertNotNull(vo.getUserInfo());
        Assertions.assertEquals(vo.getUserId(), vo.getUserInfo().getId());
        Assertions.assertEquals("user", vo.getUserInfo().getUserRole());
        Assertions.assertNull(vo.getUserInfo().getStudentNo());

        String json = objectMapper.writeValueAsString(vo);
        Assertions.assertFalse(json.contains("sessionKey"));
        Assertions.assertFalse(json.contains("session_key"));
        Assertions.assertFalse(json.contains("openId"));
        Assertions.assertFalse(json.contains("miniOpenId"));
        Assertions.assertFalse(json.contains("userPassword"));

        User dbUser = userService.getById(vo.getUserId());
        Assertions.assertNotNull(dbUser);
        Assertions.assertEquals(openId, dbUser.getMiniOpenId());
        Assertions.assertNull(dbUser.getUnionId());
        Assertions.assertTrue(dbUser.getUserAccount().startsWith("wx_"));
        Assertions.assertEquals("user", dbUser.getUserRole());
        Assertions.assertNotNull(dbUser.getUserPassword());
        Assertions.assertTrue(dbUser.getUserPassword().startsWith("$2"));
        Assertions.assertNotEquals("", dbUser.getUserPassword());
        Assertions.assertNull(dbUser.getStudentNo());
        Assertions.assertNull(dbUser.getUserName());

        WxSession session = wxSessionCache.get(vo.getLoginToken());
        Assertions.assertNotNull(session);
        Assertions.assertEquals(vo.getUserId(), session.getUserId());
        Assertions.assertEquals(openId, session.getOpenId());
        Assertions.assertNotNull(session.getSessionKey());
        Assertions.assertFalse(session.getSessionKey().isEmpty());
        Assertions.assertFalse(json.contains(session.getSessionKey()));

        String sessJson = stringRedisTemplate.opsForValue().get("casp:wx:sess:" + vo.getLoginToken());
        JsonNode node = objectMapper.readTree(sessJson);
        Assertions.assertEquals(5, node.size());
        Assertions.assertTrue(node.has("userId"));
        Assertions.assertTrue(node.has("openId"));
        Assertions.assertTrue(node.has("unionId"));
        Assertions.assertTrue(node.has("sessionKey"));
        Assertions.assertTrue(node.has("loginTime"));
        Long sessTtl = stringRedisTemplate.getExpire("casp:wx:sess:" + vo.getLoginToken(), TimeUnit.SECONDS);
        Assertions.assertTrue(sessTtl != null && sessTtl > 7000 && sessTtl <= 7200);
        Long authTtl = stringRedisTemplate.getExpire("casp:auth:token:" + vo.getLoginToken(), TimeUnit.SECONDS);
        Assertions.assertTrue(authTtl != null && authTtl > 604000 && authTtl <= 604800);
        Assertions.assertEquals(String.valueOf(vo.getUserId()),
                stringRedisTemplate.opsForValue().get("casp:auth:token:" + vo.getLoginToken()));
        Assertions.assertEquals(vo.getLoginToken(),
                stringRedisTemplate.opsForValue().get("casp:wx:sess:idx:" + vo.getUserId()));
    }

    @Test
    void wt2_secondLoginDoesNotDuplicate() {
        String openId = uid("r8openid");
        WxMiniLoginVO first = login(openId, null);
        Integer activeBefore = countActiveByOpenId(openId);
        Assertions.assertEquals(1, activeBefore);
        WxMiniLoginVO second = login(openId, null);
        Assertions.assertEquals(first.getUserId(), second.getUserId());
        Assertions.assertNotEquals(first.getLoginToken(), second.getLoginToken());
        Assertions.assertEquals(1, countActiveByOpenId(openId));
        Assertions.assertNotNull(wxMiniAuthService.getSession(first.getLoginToken()));
        Assertions.assertNotNull(wxMiniAuthService.getSession(second.getLoginToken()));
        Assertions.assertNull(userService.getById(first.getUserId()).getUnionId());
    }

    @Test
    void wt3_concurrentLoginSameOpenIdSingleRow() throws Exception {
        String openId = uid("r8openid");
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<WxMiniLoginVO>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await(10, TimeUnit.SECONDS);
                    String code = "stub|" + openId + "||t" + idx + "-" + System.nanoTime();
                    synchronized (codeKeys) {
                        codeKeys.add("casp:wx:code:" + code);
                    }
                    WxMiniLoginRequest req = new WxMiniLoginRequest();
                    req.setCode(code);
                    return wxMiniAuthService.login(req);
                }));
            }
            Assertions.assertTrue(ready.await(10, TimeUnit.SECONDS));
            go.countDown();
            Set<Long> ids = new HashSet<>();
            for (Future<WxMiniLoginVO> future : futures) {
                WxMiniLoginVO vo = future.get(30, TimeUnit.SECONDS);
                Assertions.assertNotNull(vo);
                ids.add(vo.getUserId());
                synchronized (tokens) {
                    tokens.add(vo.getLoginToken());
                }
                synchronized (redisUserIds) {
                    redisUserIds.add(vo.getUserId());
                }
            }
            Assertions.assertEquals(1, ids.size());
            Long userId = ids.iterator().next();
            synchronized (dbUserIds) {
                dbUserIds.add(userId);
            }
            Assertions.assertEquals(1, countActiveByOpenId(openId));
            Integer dupGroups = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM (SELECT miniOpenId FROM user WHERE miniOpenId = ? GROUP BY miniOpenId HAVING COUNT(*) > 1) t",
                    Integer.class, openId);
            Assertions.assertEquals(0, dupGroups);
            Assertions.assertNotNull(wxMiniAuthService.getSession(voToken(userId)));
        } finally {
            pool.shutdownNow();
        }
    }

    private String voToken(Long userId) {
        // 取该用户最新 idx 对应的 token（并发用例断言任一 token 可用）
        return stringRedisTemplate.opsForValue().get("casp:wx:sess:idx:" + userId);
    }

    @Test
    void wt4_codeReplayAndInvalid() {
        String openId = uid("r8openid");
        String code = "stub|" + openId + "||replay";
        codeKeys.add("casp:wx:code:" + code);
        WxMiniLoginRequest req = new WxMiniLoginRequest();
        req.setCode(code);
        WxMiniLoginVO vo = wxMiniAuthService.login(req);
        track(vo);
        assertBiz(() -> wxMiniAuthService.login(req), ErrorCode.WX_CODE_INVALID);

        WxMiniLoginRequest invalid = new WxMiniLoginRequest();
        invalid.setCode("not-a-stub-code");
        codeKeys.add("casp:wx:code:not-a-stub-code");
        assertBiz(() -> wxMiniAuthService.login(invalid), ErrorCode.WX_CODE_INVALID);

        WxMiniLoginRequest empty = new WxMiniLoginRequest();
        empty.setCode("");
        assertBiz(() -> wxMiniAuthService.login(empty), ErrorCode.PARAMS_ERROR);

        WxMiniLoginRequest tooLong = new WxMiniLoginRequest();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 129; i++) {
            sb.append('a');
        }
        tooLong.setCode(sb.toString());
        assertBiz(() -> wxMiniAuthService.login(tooLong), ErrorCode.PARAMS_ERROR);
    }

    @Test
    void wt5_switchAndBoundaries() {
        String openId = uid("r8openid");
        WxMiniLoginVO vo = login(openId, null);
        WxMiniLoginRequest req = new WxMiniLoginRequest();
        req.setCode("stub|" + uid("r8openid") + "||sw");
        WxMiniPhoneRequest phone = new WxMiniPhoneRequest();
        phone.setCode("stub-phone|13800001234|n");
        WxMiniBindRequest bind = new WxMiniBindRequest();
        bind.setStudentNo("r8none");
        bind.setPassword("12345678");
        try {
            wxMiniProperties.setEnabled(false);
            assertBiz(() -> wxMiniAuthService.login(req), ErrorCode.WX_DISABLED);
            assertBiz(() -> wxMiniAuthService.getPhone(phone, vo.getLoginToken()), ErrorCode.WX_DISABLED);
            assertBiz(() -> wxMiniAuthService.bind(bind, vo.getLoginToken()), ErrorCode.WX_DISABLED);
            assertBiz(() -> wxMiniAuthService.getSession(vo.getLoginToken()), ErrorCode.WX_DISABLED);
            assertBiz(() -> wxMiniAuthService.logout(vo.getLoginToken()), ErrorCode.WX_DISABLED);
        } finally {
            wxMiniProperties.setEnabled(true);
        }

        // 空 openid → 40332
        WxMiniLoginRequest noOpenId = new WxMiniLoginRequest();
        String codeNoOpenId = "stub|||" + System.nanoTime();
        codeKeys.add("casp:wx:code:" + codeNoOpenId);
        noOpenId.setCode(codeNoOpenId);
        assertBiz(() -> wxMiniAuthService.login(noOpenId), ErrorCode.WX_OPENID_MISSING);

        // 空 sessionKey → 40333
        WxMiniLoginRequest noSessionKey = new WxMiniLoginRequest();
        String codeNoSess = "stub|" + uid("r8openid") + "||empty-session-key";
        codeKeys.add("casp:wx:code:" + codeNoSess);
        noSessionKey.setCode(codeNoSess);
        assertBiz(() -> wxMiniAuthService.login(noSessionKey), ErrorCode.WX_SESSION_ERROR);

        // 已逻辑删除账号 → 40335
        User deletedUser = userService.getById(vo.getUserId());
        wxMiniAuthService.logout(vo.getLoginToken());
        userService.removeById(deletedUser.getId());
        WxMiniLoginRequest deletedReq = new WxMiniLoginRequest();
        String deletedCode = "stub|" + openId + "||" + System.nanoTime();
        codeKeys.add("casp:wx:code:" + deletedCode);
        deletedReq.setCode(deletedCode);
        assertBiz(() -> wxMiniAuthService.login(deletedReq), ErrorCode.ACCOUNT_CANCELLED);

        // 封禁账号 → 40300
        User banUser = userService.getById(login(uid("r8openid"), null).getUserId());
        userService.update(new LambdaUpdateWrapper<User>()
                .eq(User::getId, banUser.getId())
                .set(User::getUserRole, "ban"));
        WxMiniLoginRequest banReq = new WxMiniLoginRequest();
        String banCode = "stub|" + banUser.getMiniOpenId() + "||" + System.nanoTime();
        codeKeys.add("casp:wx:code:" + banCode);
        banReq.setCode(banCode);
        assertBiz(() -> wxMiniAuthService.login(banReq), ErrorCode.FORBIDDEN_ERROR);
    }

    @Test
    void wt6_unionIdMatchAndFill() {
        // 场景 1：已有 unionId 行（miniOpenId 为空）→ 命中并补写 openid
        String unionId = uid("r8union");
        String openId1 = uid("r8openid");
        User byUnion = createUserFixture("r8ut" + System.nanoTime(), null, unionId, null, "user");
        WxMiniLoginVO vo1 = login(openId1, unionId);
        Assertions.assertEquals(byUnion.getId(), vo1.getUserId());
        Assertions.assertEquals(openId1, jdbcTemplate.queryForObject(
                "SELECT miniOpenId FROM user WHERE id = ?", String.class, byUnion.getId()));

        // 场景 2：已有 miniOpenId 行（unionId 为空）→ 命中并补写 unionId
        String openId2 = uid("r8openid");
        String unionId2 = uid("r8union");
        User byOpenId = createUserFixture("r8ut" + System.nanoTime(), openId2, null, null, "user");
        WxMiniLoginVO vo2 = login(openId2, unionId2);
        Assertions.assertEquals(byOpenId.getId(), vo2.getUserId());
        Assertions.assertEquals(unionId2, jdbcTemplate.queryForObject(
                "SELECT unionId FROM user WHERE id = ?", String.class, byOpenId.getId()));
    }

    @Test
    void wt7_bindSuccessAndMerge() {
        String account = "r8st" + System.nanoTime();
        String studentNo = "r8no" + System.nanoTime();
        String rawPwd = "R8Pass12345";
        User student = createUserFixture(account, null, null, studentNo, "user");
        User originalStudent = userService.getById(student.getId());
        String openId = uid("r8openid");
        String unionId = uid("r8union");
        WxMiniLoginVO loginVO = login(openId, unionId);
        Long placeholderId = loginVO.getUserId();
        String token = loginVO.getLoginToken();
        Assertions.assertTrue(loginVO.getNeedBind());

        WxMiniBindRequest req = new WxMiniBindRequest();
        req.setStudentNo(studentNo);
        req.setPassword(rawPwd);
        WxMiniBindVO bindVO = wxMiniAuthService.bind(req, token);
        Assertions.assertEquals(student.getId(), bindVO.getUserId());

        // 占位账号：openid/unionId 置空且逻辑删除
        Assertions.assertNull(queryStr("SELECT miniOpenId FROM user WHERE id = ?", placeholderId));
        Assertions.assertNull(queryStr("SELECT unionId FROM user WHERE id = ?", placeholderId));
        Assertions.assertNotNull(queryDate("SELECT deleteTime FROM user WHERE id = ?", placeholderId));
        // 目标账号：写入 openid/unionId，其他字段不变
        User targetAfter = userService.getById(student.getId());
        Assertions.assertEquals(openId, targetAfter.getMiniOpenId());
        Assertions.assertEquals(unionId, targetAfter.getUnionId());
        Assertions.assertEquals(originalStudent.getUserPassword(), targetAfter.getUserPassword());
        Assertions.assertEquals(studentNo, targetAfter.getStudentNo());

        // Redis 迁移
        Assertions.assertEquals(String.valueOf(student.getId()),
                stringRedisTemplate.opsForValue().get("casp:auth:token:" + token));
        WxSession session = wxSessionCache.get(token);
        Assertions.assertNotNull(session);
        Assertions.assertEquals(student.getId(), session.getUserId());
        Assertions.assertEquals(openId, session.getOpenId());
        Assertions.assertEquals(unionId, session.getUnionId());
        Assertions.assertEquals(token,
                stringRedisTemplate.opsForValue().get("casp:wx:sess:idx:" + student.getId()));
        Assertions.assertNull(stringRedisTemplate.opsForValue().get("casp:wx:sess:idx:" + placeholderId));

        WxMiniSessionVO sessionVO = wxMiniAuthService.getSession(token);
        Assertions.assertEquals(student.getId(), sessionVO.getUserId());
        Assertions.assertFalse(sessionVO.getNeedBind());
    }

    @Test
    void wt8_bindConflictAndRateLimit() throws Exception {
        String account1 = "r8st" + System.nanoTime();
        String studentNo1 = "r8no" + System.nanoTime();
        String rawPwd1 = "R8Pass12345";
        createUserFixture(account1, null, null, studentNo1, "user");
        trackBindAccount(studentNo1);
        String openId1 = uid("r8openid");
        WxMiniLoginVO login1 = login(openId1, null);
        String token1 = login1.getLoginToken();

        // 先失败 2 次，再成功绑定：成功应清空失败计数
        WxMiniBindRequest wrong = new WxMiniBindRequest();
        wrong.setStudentNo(studentNo1);
        wrong.setPassword("WrongPass123");
        assertBiz(() -> wxMiniAuthService.bind(wrong, token1), ErrorCode.BIND_FAILED);
        assertBiz(() -> wxMiniAuthService.bind(wrong, token1), ErrorCode.BIND_FAILED);
        Assertions.assertEquals("2", bindFailValue(studentNo1));
        Assertions.assertNull(bindLockTtl(studentNo1), "未达阈值不应写入锁定键");

        WxMiniBindRequest right1 = new WxMiniBindRequest();
        right1.setStudentNo(studentNo1);
        right1.setPassword(rawPwd1);
        wxMiniAuthService.bind(right1, token1);
        Assertions.assertNull(bindFailValue(studentNo1));
        Assertions.assertNull(bindLockTtl(studentNo1));

        // 第二个微信绑定同一学号 → 40336
        WxMiniLoginVO login2 = login(uid("r8openid"), null);
        WxMiniBindRequest dup = new WxMiniBindRequest();
        dup.setStudentNo(studentNo1);
        dup.setPassword(rawPwd1);
        assertBiz(() -> wxMiniAuthService.bind(dup, login2.getLoginToken()), ErrorCode.STUDENT_NO_BOUND);

        // 同一学号账户连续错 5 次 → 写入带 TTL 的锁定键（5 分钟），第 6 次即使密码正确也被拒
        String account2 = "r8st2" + System.nanoTime();
        String studentNo2 = "r8no2" + System.nanoTime();
        User student2 = createUserFixture(account2, null, null, studentNo2, "user");
        trackBindAccount(studentNo2);
        WxMiniLoginVO login3 = login(uid("r8openid"), null);
        WxMiniBindRequest wrong3 = new WxMiniBindRequest();
        wrong3.setStudentNo(studentNo2);
        wrong3.setPassword("WrongPass123");
        for (int i = 1; i <= 4; i++) {
            final int expect = i;
            assertBiz(() -> wxMiniAuthService.bind(wrong3, login3.getLoginToken()), ErrorCode.BIND_FAILED);
            Assertions.assertEquals(String.valueOf(expect), bindFailValue(studentNo2));
            Assertions.assertNull(bindLockTtl(studentNo2));
        }
        assertBiz(() -> wxMiniAuthService.bind(wrong3, login3.getLoginToken()), ErrorCode.BIND_FAILED);
        Assertions.assertNull(bindFailValue(studentNo2), "触发锁定后失败计数键应被清理");
        Long lockTtl = bindLockTtl(studentNo2);
        Assertions.assertNotNull(lockTtl);
        Assertions.assertTrue(lockTtl > 0L && lockTtl <= 300L, "锁定时间应不超过 5 分钟，实际=" + lockTtl);

        // 锁定维度是学号账户：换一个微信尝试同一账户同样被拦（不可换号绕过）
        WxMiniLoginVO login4 = login(uid("r8openid"), null);
        WxMiniBindRequest right2 = new WxMiniBindRequest();
        right2.setStudentNo(studentNo2);
        right2.setPassword(rawPwd1);
        assertBiz(() -> wxMiniAuthService.bind(right2, login4.getLoginToken()), ErrorCode.BIND_FAILED);

        // 锁键到期即自动解锁（非永久锁定）：缩短 TTL 模拟 5 分钟到期后用正确密码绑定成功
        stringRedisTemplate.expire(bindLockKey(studentNo2), 1L, TimeUnit.SECONDS);
        Thread.sleep(1200L);
        WxMiniBindVO bindVO = wxMiniAuthService.bind(right2, login3.getLoginToken());
        Assertions.assertEquals(student2.getId(), bindVO.getUserId());
        Assertions.assertFalse(wxMiniAuthService.getSession(login3.getLoginToken()).getNeedBind());

        // 缺 token → 40100
        assertBiz(() -> wxMiniAuthService.bind(right1, null), ErrorCode.NOT_LOGIN_ERROR);

        // 非 user 角色目标 → 40337
        String adminNo = "r8ad" + System.nanoTime();
        createUserFixture("r8ad" + System.nanoTime(), null, null, adminNo, "admin");
        trackBindAccount(adminNo);
        WxMiniLoginVO login5 = login(uid("r8openid"), null);
        WxMiniBindRequest adminReq = new WxMiniBindRequest();
        adminReq.setStudentNo(adminNo);
        adminReq.setPassword("R8Pass12345");
        assertBiz(() -> wxMiniAuthService.bind(adminReq, login5.getLoginToken()), ErrorCode.BIND_FAILED);
    }

    @Test
    void wt9_phoneMasked() {
        String openId = uid("r8openid");
        WxMiniLoginVO loginVO = login(openId, null);
        String token = loginVO.getLoginToken();
        WxMiniPhoneRequest req = new WxMiniPhoneRequest();
        req.setCode("stub-phone|13800001234|" + System.nanoTime());
        WxMiniPhoneVO phoneVO = wxMiniAuthService.getPhone(req, token);
        Assertions.assertEquals("138****1234", phoneVO.getPhone());
        Assertions.assertNull(queryStr("SELECT userPhone FROM user WHERE id = ?", loginVO.getUserId()));

        WxMiniPhoneRequest invalid = new WxMiniPhoneRequest();
        invalid.setCode("bad-phone-code");
        assertBiz(() -> wxMiniAuthService.getPhone(invalid, token), ErrorCode.WX_CODE_INVALID);
        WxMiniPhoneRequest empty = new WxMiniPhoneRequest();
        empty.setCode(" ");
        assertBiz(() -> wxMiniAuthService.getPhone(empty, token), ErrorCode.PARAMS_ERROR);
        assertBiz(() -> wxMiniAuthService.getPhone(req, null), ErrorCode.NOT_LOGIN_ERROR);
    }

    @Test
    void wt10_sessionAndLogout() {
        String openId = uid("r8openid");
        WxMiniLoginVO loginVO = login(openId, null);
        String token = loginVO.getLoginToken();
        Long userId = loginVO.getUserId();
        WxMiniSessionVO sessionVO = wxMiniAuthService.getSession(token);
        Assertions.assertEquals(userId, sessionVO.getUserId());
        Assertions.assertTrue(sessionVO.getNeedBind());
        assertBiz(() -> wxMiniAuthService.getSession(null), ErrorCode.NOT_LOGIN_ERROR);
        assertBiz(() -> wxMiniAuthService.getSession("not-exist-token"), ErrorCode.NOT_LOGIN_ERROR);

        Assertions.assertTrue(wxMiniAuthService.logout(token));
        Assertions.assertNull(stringRedisTemplate.opsForValue().get("casp:wx:sess:" + token));
        Assertions.assertNull(stringRedisTemplate.opsForValue().get("casp:auth:token:" + token));
        Assertions.assertNull(stringRedisTemplate.opsForValue().get("casp:wx:sess:idx:" + userId));
        assertBiz(() -> wxMiniAuthService.getSession(token), ErrorCode.NOT_LOGIN_ERROR);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(LoginTokenInterceptor.LOGIN_TOKEN_HEADER, token);
        UserContext.clear();
        assertBiz(() -> userService.getLoginUser(request), ErrorCode.NOT_LOGIN_ERROR);
        assertBiz(() -> wxMiniAuthService.logout(token), ErrorCode.NOT_LOGIN_ERROR);
    }

    @Test
    void wt11_td14KickAndTd15IsAdmin() {
        // TD-14：改密踢线
        WxMiniLoginVO loginVO = login(uid("r8openid"), null);
        Long userId = loginVO.getUserId();
        String token1 = loginVO.getLoginToken();
        userService.resetPassword(userId, "R8NewPass123");
        Assertions.assertNull(loginTokenManager.getUserId(token1));
        Assertions.assertNull(stringRedisTemplate.opsForValue().get("casp:wx:sess:" + token1));

        // TD-14：封禁踢线
        WxMiniLoginVO loginVO2 = login(uid("r8openid"), null);
        Long userId2 = loginVO2.getUserId();
        String token2 = loginVO2.getLoginToken();
        userService.updateUserBan(userId2, true);
        Assertions.assertNull(loginTokenManager.getUserId(token2));
        Assertions.assertNull(stringRedisTemplate.opsForValue().get("casp:wx:sess:" + token2));

        // TD-15：isAdmin 支持 token 通道
        String adminToken = loginTokenManager.createToken(1L);
        tokens.add(adminToken);
        redisUserIds.add(1L);
        String studentToken = login(uid("r8openid"), null).getLoginToken();
        try {
            MockHttpServletRequest adminReq = new MockHttpServletRequest();
            adminReq.addHeader(LoginTokenInterceptor.LOGIN_TOKEN_HEADER, adminToken);
            UserContext.clear();
            Assertions.assertTrue(userService.isAdmin(adminReq));

            MockHttpServletRequest studentReq = new MockHttpServletRequest();
            studentReq.addHeader(LoginTokenInterceptor.LOGIN_TOKEN_HEADER, studentToken);
            UserContext.clear();
            Assertions.assertFalse(userService.isAdmin(studentReq));
        } finally {
            UserContext.clear();
        }
    }

    @Test
    void wt12_baselineUntouchedAndNoResidue() {
        Integer opLogBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM operation_log", Integer.class);
        Integer notifBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE deleteTime IS NULL", Integer.class);
        Integer protectedActive = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user WHERE deleteTime IS NULL AND id IN (1,2,4,5)", Integer.class);
        Assertions.assertEquals(4, protectedActive);
        // 保护账号不得被 R8 夹具绑定（真实真机联调写入的 openid 属合法数据，不在断言范围）
        Assertions.assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user WHERE id IN (1,2,4,5) AND (miniOpenId LIKE 'r8%' OR unionId LIKE 'r8%' OR miniOpenId LIKE 'wx\\_%')",
                Integer.class));
        // 不调用任何审计端点，operation_log / notification 不应变化
        Assertions.assertEquals(opLogBefore, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM operation_log", Integer.class));
        Assertions.assertEquals(notifBefore, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE deleteTime IS NULL", Integer.class));
        // DEMO 数据重置（plan v3.10.1）后 notification 种子基线为 22 条，原 426 阈值随重置失效（DV-RBAC-01）
        Assertions.assertTrue(notifBefore != null && notifBefore >= 22);
        // 每个用例 AfterEach 已清理，当前不应存在活跃 R8 用户（本用例自身不建号）
        Integer r8Active = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user WHERE deleteTime IS NULL AND (userAccount LIKE 'r8%' OR userAccount LIKE 'wx\\_%' OR miniOpenId LIKE 'r8%' OR unionId LIKE 'r8%')",
                Integer.class);
        Assertions.assertEquals(0, r8Active);
    }

    @Test
    void wt13_boundUserRejectsRebind() {
        // F6 D-6（OBS-F5-02）：已绑定用户再 bind 另一学号必须被拒 40334，原账号不被软删/改绑
        String accountA = "r8stA" + System.nanoTime();
        String studentNoA = "r8noA" + System.nanoTime();
        String accountB = "r8stB" + System.nanoTime();
        String studentNoB = "r8noB" + System.nanoTime();
        String rawPwd = "R8Pass12345";
        User studentA = createUserFixture(accountA, null, null, studentNoA, "user");
        User studentB = createUserFixture(accountB, null, null, studentNoB, "user");

        String openId = uid("r8openid");
        WxMiniLoginVO loginVO = login(openId, null);
        Long placeholderId = loginVO.getUserId();
        String token = loginVO.getLoginToken();

        WxMiniBindRequest bindA = new WxMiniBindRequest();
        bindA.setStudentNo(studentNoA);
        bindA.setPassword(rawPwd);
        WxMiniBindVO bindVO = wxMiniAuthService.bind(bindA, token);
        Assertions.assertEquals(studentA.getId(), bindVO.getUserId());

        // 已绑定会话再绑定 B：拒绝 40334
        WxMiniBindRequest bindB = new WxMiniBindRequest();
        bindB.setStudentNo(studentNoB);
        bindB.setPassword(rawPwd);
        assertBiz(() -> wxMiniAuthService.bind(bindB, token), ErrorCode.WX_ACCOUNT_BOUND);

        // 原绑定账号 A：活跃且 openid 未变
        Assertions.assertNull(queryDate("SELECT deleteTime FROM user WHERE id = ?", studentA.getId()));
        Assertions.assertEquals(openId, queryStr("SELECT miniOpenId FROM user WHERE id = ?", studentA.getId()));
        // 目标账号 B：活跃且未写入 openid
        Assertions.assertNull(queryDate("SELECT deleteTime FROM user WHERE id = ?", studentB.getId()));
        Assertions.assertNull(queryStr("SELECT miniOpenId FROM user WHERE id = ?", studentB.getId()));
        // 占位账号仍保持合并后的逻辑删除状态
        Assertions.assertNotNull(queryDate("SELECT deleteTime FROM user WHERE id = ?", placeholderId));
        // token/session 仍指向 A
        Assertions.assertEquals(String.valueOf(studentA.getId()),
                stringRedisTemplate.opsForValue().get("casp:auth:token:" + token));
        WxSession session = wxSessionCache.get(token);
        Assertions.assertNotNull(session);
        Assertions.assertEquals(studentA.getId(), session.getUserId());
        Assertions.assertEquals(openId, session.getOpenId());
    }

    // ---------------- helpers ----------------

    private WxMiniLoginVO login(String openId, String unionId) {
        String code = "stub|" + openId + "|" + (unionId == null ? "" : unionId) + "|" + System.nanoTime();
        codeKeys.add("casp:wx:code:" + code);
        WxMiniLoginRequest req = new WxMiniLoginRequest();
        req.setCode(code);
        WxMiniLoginVO vo = wxMiniAuthService.login(req);
        track(vo);
        return vo;
    }

    private void track(WxMiniLoginVO vo) {
        if (vo == null) {
            return;
        }
        if (vo.getUserId() != null) {
            dbUserIds.add(vo.getUserId());
            redisUserIds.add(vo.getUserId());
        }
        if (vo.getLoginToken() != null) {
            tokens.add(vo.getLoginToken());
        }
    }

    private User createUserFixture(String account, String miniOpenId, String unionId, String studentNo, String role) {
        User user = new User();
        user.setUserAccount(account);
        user.setUserPassword(passwordEncoder.encode("R8Pass12345"));
        user.setUserRole(role);
        user.setMiniOpenId(miniOpenId);
        user.setUnionId(unionId);
        user.setStudentNo(studentNo);
        Assertions.assertTrue(userService.save(user));
        dbUserIds.add(user.getId());
        redisUserIds.add(user.getId());
        return user;
    }

    private Integer countActiveByOpenId(String openId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM user WHERE deleteTime IS NULL AND miniOpenId = ?", Integer.class, openId);
    }

    private String queryStr(String sql, Object... args) {
        List<String> list = jdbcTemplate.query(sql, (rs, rowNum) -> rs.getString(1), args);
        return list.isEmpty() ? null : list.get(0);
    }

    private java.util.Date queryDate(String sql, Object... args) {
        List<Timestamp> list = jdbcTemplate.query(sql, (rs, rowNum) -> rs.getTimestamp(1), args);
        if (list.isEmpty() || list.get(0) == null) {
            return null;
        }
        return new java.util.Date(list.get(0).getTime());
    }

    private String uid(String prefix) {
        return prefix + "_" + System.nanoTime();
    }

    private void assertBiz(Runnable action, ErrorCode expected) {
        BusinessException ex = Assertions.assertThrows(BusinessException.class, action::run);
        Assertions.assertEquals(expected.getCode(), ex.getCode(), ex.getMessage());
    }

    /**
     * 登记学号账户，便于收尾清理绑定限流键（按学号账户维度）
     */
    private void trackBindAccount(String studentNo) {
        bindAccountKeys.add(studentNo.trim().toLowerCase(Locale.ROOT));
    }

    private String bindFailValue(String studentNo) {
        return stringRedisTemplate.opsForValue().get("casp:wx:bind:fail:" + studentNo.trim().toLowerCase(Locale.ROOT));
    }

    private Long bindLockTtl(String studentNo) {
        String key = bindLockKey(studentNo);
        if (!Boolean.TRUE.equals(stringRedisTemplate.hasKey(key))) {
            return null;
        }
        return stringRedisTemplate.getExpire(key, TimeUnit.SECONDS);
    }

    private String bindLockKey(String studentNo) {
        return "casp:wx:bind:lock:" + studentNo.trim().toLowerCase(Locale.ROOT);
    }
}
