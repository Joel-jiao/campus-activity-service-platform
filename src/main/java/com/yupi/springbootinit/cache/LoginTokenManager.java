package com.yupi.springbootinit.cache;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 登录 token 管理（双通道鉴权中的 token 通道）
 * <p>
 * Key 规范见 plan-wxmini.md §5.3：casp:auth:token:{loginToken} → userId。
 * 与 session_key 缓存（{@link WxSessionCache}）分离：鉴权能力与解密能力隔离，TTL 也不相同。
 *
 * @author campus-activity-service-platform
 */
@Slf4j
@Component
public class LoginTokenManager {

    /**
     * 鉴权索引 key 前缀
     */
    private static final String TOKEN_KEY_PREFIX = "casp:auth:token:";

    /**
     * userId → 最新 loginToken 反向索引前缀（TD-14：改密/封禁踢线）
     */
    private static final String IDX_KEY_PREFIX = "casp:wx:sess:idx:";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * token 有效期（秒），对应 application.yml 的 casp.wx.token-ttl
     */
    @Value("${casp.wx.token-ttl:604800}")
    private long tokenTtlSeconds;

    /**
     * 签发 token
     *
     * @param userId 用户 id
     * @return 32 位十六进制 token
     */
    public String createToken(Long userId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户 id 为空，无法签发 token");
        }
        String token = UUID.randomUUID().toString().replace("-", "");
        stringRedisTemplate.opsForValue().set(buildKey(token), String.valueOf(userId),
                tokenTtlSeconds, TimeUnit.SECONDS);
        // 反向索引只保留该用户最新 token，用于改密/封禁时踢线（TD-14）
        stringRedisTemplate.opsForValue().set(buildIdxKey(userId), token,
                tokenTtlSeconds, TimeUnit.SECONDS);
        return token;
    }

    /**
     * 解析 token 对应的用户 id
     *
     * @param token 登录 token
     * @return 用户 id；token 为空、不存在或值非法时返回 null
     */
    public Long getUserId(String token) {
        if (StringUtils.isBlank(token)) {
            return null;
        }
        String value = stringRedisTemplate.opsForValue().get(buildKey(token));
        if (StringUtils.isBlank(value)) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            log.warn("login token value is not a valid userId, token = {}", token);
            return null;
        }
    }

    /**
     * 续期（滑动过期）
     *
     * @param token 登录 token
     * @return 是否续期成功
     */
    public boolean refresh(String token) {
        if (StringUtils.isBlank(token)) {
            return false;
        }
        Boolean result = stringRedisTemplate.expire(buildKey(token), tokenTtlSeconds, TimeUnit.SECONDS);
        return Boolean.TRUE.equals(result);
    }

    /**
     * 吊销 token（登出、封禁、改密后调用），并清理指向该 token 的反向索引
     *
     * @param token 登录 token
     */
    public void removeToken(String token) {
        if (StringUtils.isBlank(token)) {
            return;
        }
        String value = stringRedisTemplate.opsForValue().get(buildKey(token));
        stringRedisTemplate.delete(buildKey(token));
        if (StringUtils.isNotBlank(value)) {
            try {
                deleteIdxIfMatches(Long.valueOf(value), token);
            } catch (NumberFormatException e) {
                log.warn("login token value is not a valid userId when removeToken");
            }
        }
    }

    /**
     * 按用户吊销其最新签发的 token（改密/封禁踢线，TD-14）
     *
     * @param userId 用户 id
     * @return 被吊销的 token；无索引时返回 null
     */
    public String revokeByUserId(Long userId) {
        if (userId == null) {
            return null;
        }
        String idxKey = buildIdxKey(userId);
        String token = stringRedisTemplate.opsForValue().get(idxKey);
        stringRedisTemplate.delete(idxKey);
        if (StringUtils.isBlank(token)) {
            return null;
        }
        stringRedisTemplate.delete(buildKey(token));
        return token;
    }

    /**
     * 绑定归并后把 token 归属从旧用户迁移到目标用户（auth 值、idx、TTL 同步更新）
     *
     * @param token     登录 token
     * @param oldUserId 旧用户 id（可为 null）
     * @param newUserId 目标用户 id
     */
    public void rebind(String token, Long oldUserId, Long newUserId) {
        if (StringUtils.isBlank(token) || newUserId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "会话迁移参数不完整");
        }
        stringRedisTemplate.opsForValue().set(buildKey(token), String.valueOf(newUserId),
                tokenTtlSeconds, TimeUnit.SECONDS);
        if (oldUserId != null && !oldUserId.equals(newUserId)) {
            deleteIdxIfMatches(oldUserId, token);
        }
        stringRedisTemplate.opsForValue().set(buildIdxKey(newUserId), token,
                tokenTtlSeconds, TimeUnit.SECONDS);
    }

    private void deleteIdxIfMatches(Long userId, String token) {
        if (userId == null || StringUtils.isBlank(token)) {
            return;
        }
        String idxKey = buildIdxKey(userId);
        String indexedToken = stringRedisTemplate.opsForValue().get(idxKey);
        if (token.equals(indexedToken)) {
            stringRedisTemplate.delete(idxKey);
        }
    }

    private String buildKey(String token) {
        return TOKEN_KEY_PREFIX + token;
    }

    private String buildIdxKey(Long userId) {
        return IDX_KEY_PREFIX + userId;
    }
}
