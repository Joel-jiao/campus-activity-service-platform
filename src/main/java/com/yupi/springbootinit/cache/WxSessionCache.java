package com.yupi.springbootinit.cache;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.concurrent.TimeUnit;

/**
 * 小程序会话缓存（session_key 的唯一存放位置）
 * <p>
 * Key 规范见 plan-wxmini.md §5.3：casp:wx:sess:{loginToken} → JSON。
 * 序列化只用 JSON（StringRedisTemplate），禁用 JDK 序列化。
 *
 * @author campus-activity-service-platform
 */
@Slf4j
@Component
public class WxSessionCache {

    /**
     * 会话缓存 key 前缀
     */
    private static final String SESSION_KEY_PREFIX = "casp:wx:sess:";

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    /**
     * session_key 缓存有效期（秒），对应 application.yml 的 casp.wx.session-key-ttl
     */
    @Value("${casp.wx.session-key-ttl:7200}")
    private long sessionKeyTtlSeconds;

    /**
     * 写入会话
     *
     * @param loginToken 登录 token
     * @param userId     用户 id
     * @param openId     小程序 openid
     * @param unionId    开放平台 unionId，可为空
     * @param sessionKey 微信会话密钥，仅可在此处流转
     */
    public void save(String loginToken, Long userId, String openId, String unionId, String sessionKey) {
        if (StringUtils.isBlank(loginToken) || userId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "会话缓存参数不完整");
        }
        WxSession session = new WxSession();
        session.setUserId(userId);
        session.setOpenId(openId);
        session.setUnionId(unionId);
        session.setSessionKey(sessionKey);
        session.setLoginTime(System.currentTimeMillis());
        String json;
        try {
            json = objectMapper.writeValueAsString(session);
        } catch (JsonProcessingException e) {
            // 不打印原始内容，避免 sessionKey 进入日志
            log.error("wx session serialize failed, userId = {}", userId);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "会话缓存写入失败");
        }
        stringRedisTemplate.opsForValue().set(SESSION_KEY_PREFIX + loginToken, json,
                sessionKeyTtlSeconds, TimeUnit.SECONDS);
    }

    /**
     * 读取会话
     *
     * @param loginToken 登录 token
     * @return 会话；不存在或解析失败时返回 null
     */
    public WxSession get(String loginToken) {
        if (StringUtils.isBlank(loginToken)) {
            return null;
        }
        String json = stringRedisTemplate.opsForValue().get(SESSION_KEY_PREFIX + loginToken);
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, WxSession.class);
        } catch (JsonProcessingException e) {
            log.warn("wx session deserialize failed, token = {}", loginToken);
            return null;
        }
    }

    /**
     * 绑定归并后迁移会话归属用户（保留 sessionKey 与 loginTime，重置 TTL）
     *
     * @param loginToken 登录 token
     * @param userId     目标用户 id
     * @param openId     当前小程序 openid
     * @param unionId    当前开放平台 unionId，可为空
     */
    public void updateUserId(String loginToken, Long userId, String openId, String unionId) {
        if (StringUtils.isBlank(loginToken) || userId == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "会话迁移参数不完整");
        }
        WxSession session = get(loginToken);
        if (session == null) {
            throw new BusinessException(ErrorCode.WX_SESSION_ERROR, "会话密钥失效，请重新登录");
        }
        session.setUserId(userId);
        session.setOpenId(openId);
        session.setUnionId(unionId);
        String json;
        try {
            json = objectMapper.writeValueAsString(session);
        } catch (JsonProcessingException e) {
            // 不打印原始内容，避免 sessionKey 进入日志
            log.error("wx session serialize failed on rebind, userId = {}", userId);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "会话缓存写入失败");
        }
        stringRedisTemplate.opsForValue().set(SESSION_KEY_PREFIX + loginToken, json,
                sessionKeyTtlSeconds, TimeUnit.SECONDS);
    }

    /**
     * 删除会话（登出、解绑、封禁时立即失效）
     *
     * @param loginToken 登录 token
     */
    public void remove(String loginToken) {
        if (StringUtils.isBlank(loginToken)) {
            return;
        }
        stringRedisTemplate.delete(SESSION_KEY_PREFIX + loginToken);
    }
}
