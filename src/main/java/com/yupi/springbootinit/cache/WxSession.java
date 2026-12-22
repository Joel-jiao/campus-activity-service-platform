package com.yupi.springbootinit.cache;

import lombok.Getter;
import lombok.Setter;

/**
 * 小程序登录会话（仅用于 Redis 缓存，禁止进入 Entity / VO / 日志）
 * <p>
 * 刻意不实现 toString()：避免 sessionKey 被日志框架或调试输出意外打印。
 *
 * @author campus-activity-service-platform
 */
@Getter
@Setter
public class WxSession {

    /**
     * 用户 id
     */
    private Long userId;

    /**
     * 小程序 openid
     */
    private String openId;

    /**
     * 开放平台 unionId（可为空）
     */
    private String unionId;

    /**
     * 会话密钥：仅允许存放在 Redis，严禁入库、入日志、出接口
     */
    private String sessionKey;

    /**
     * 写入时间戳（毫秒）
     */
    private Long loginTime;
}
