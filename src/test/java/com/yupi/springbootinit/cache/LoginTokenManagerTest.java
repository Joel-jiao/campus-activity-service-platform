package com.yupi.springbootinit.cache;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;

/**
 * 登录 token 管理测试（依赖本地 Redis）
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest
class LoginTokenManagerTest {

    @Resource
    private LoginTokenManager loginTokenManager;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void createGetAndRemoveToken() {
        String token = loginTokenManager.createToken(1L);
        Assertions.assertNotNull(token);
        Assertions.assertEquals(32, token.length());
        Assertions.assertEquals(Long.valueOf(1L), loginTokenManager.getUserId(token));

        loginTokenManager.removeToken(token);
        Assertions.assertNull(loginTokenManager.getUserId(token));
    }

    @Test
    void blankTokenReturnsNull() {
        Assertions.assertNull(loginTokenManager.getUserId(null));
        Assertions.assertNull(loginTokenManager.getUserId("  "));
    }

    @Test
    void idxMaintainedAndRevokeByUserId() {
        String idxKey = "casp:wx:sess:idx:1";
        String token1 = loginTokenManager.createToken(1L);
        try {
            Assertions.assertEquals(token1, stringRedisTemplate.opsForValue().get(idxKey));
            loginTokenManager.removeToken(token1);
            Assertions.assertNull(loginTokenManager.getUserId(token1));
            Assertions.assertNull(stringRedisTemplate.opsForValue().get(idxKey));

            String token2 = loginTokenManager.createToken(1L);
            Assertions.assertEquals(token2, stringRedisTemplate.opsForValue().get(idxKey));
            String revoked = loginTokenManager.revokeByUserId(1L);
            Assertions.assertEquals(token2, revoked);
            Assertions.assertNull(loginTokenManager.getUserId(token2));
            Assertions.assertNull(stringRedisTemplate.opsForValue().get(idxKey));
        } finally {
            stringRedisTemplate.delete(idxKey);
            if (token1 != null) {
                stringRedisTemplate.delete("casp:auth:token:" + token1);
            }
        }
    }
}
