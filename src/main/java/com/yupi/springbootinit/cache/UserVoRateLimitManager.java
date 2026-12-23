package com.yupi.springbootinit.cache;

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
 * 用户详情接口频控管理器（SEC-09）
 * <p>
 * `/user/get/vo` 按「账号 + IP」双维度做 Redis 固定窗口计数：窗口内首次请求设置 TTL，
 * 任一维度计数超过阈值即拒绝（40300 请求过于频繁，请稍后再试）。
 * 日志仅输出维度与阈值，不打印账号/IP 明文。
 *
 * @author campus-activity-service-platform
 */
@Component
@Slf4j
public class UserVoRateLimitManager {

    /**
     * 账号维度计数键前缀
     */
    public static final String ACCOUNT_KEY_PREFIX = "casp:ratelimit:user-vo:account:";

    /**
     * IP 维度计数键前缀
     */
    public static final String IP_KEY_PREFIX = "casp:ratelimit:user-vo:ip:";

    /**
     * IP 键最大长度
     */
    private static final int MAX_IP_KEY_LENGTH = 64;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 计数窗口（秒）
     */
    @Value("${casp.rate-limit.user-vo.window-seconds:60}")
    private long windowSeconds;

    /**
     * 账号维度窗口内最大请求次数
     */
    @Value("${casp.rate-limit.user-vo.account-max:60}")
    private int accountMax;

    /**
     * IP 维度窗口内最大请求次数
     */
    @Value("${casp.rate-limit.user-vo.ip-max:120}")
    private int ipMax;

    /**
     * 校验并累计一次 `/user/get/vo` 请求；任一维度超过阈值抛出 40300
     *
     * @param userId 当前登录用户 id
     * @param ip     客户端 IP（可为空，空时跳过 IP 维度）
     */
    public void checkAndAcquire(long userId, String ip) {
        if (userId > 0) {
            checkDimension(ACCOUNT_KEY_PREFIX + userId, accountMax, "account");
        }
        String normalizedIp = StringUtils.left(StringUtils.trimToEmpty(ip), MAX_IP_KEY_LENGTH);
        if (StringUtils.isNotBlank(normalizedIp)) {
            checkDimension(IP_KEY_PREFIX + normalizedIp, ipMax, "ip");
        }
    }

    /**
     * 单维度固定窗口计数：首次请求设置窗口 TTL；计数超过阈值即拒绝
     *
     * @param key       计数键
     * @param max       窗口内最大次数
     * @param dimension 维度标记（仅用于日志）
     */
    private void checkDimension(String key, int max, String dimension) {
        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count == null) {
            return;
        }
        if (count == 1L) {
            stringRedisTemplate.expire(key, windowSeconds, TimeUnit.SECONDS);
        }
        if (count > max) {
            log.warn("user vo query rate limited, dimension={}, max={}, windowSeconds={}",
                    dimension, max, windowSeconds);
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "请求过于频繁，请稍后再试");
        }
    }
}
