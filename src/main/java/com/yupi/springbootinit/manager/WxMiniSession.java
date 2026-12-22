package com.yupi.springbootinit.manager;

import lombok.Getter;
import lombok.Setter;

/**
 * 小程序 code2Session 结果（内部载体）
 * <p>
 * 刻意不实现 toString()，避免 sessionKey 进入日志。
 *
 * @author campus-activity
 */
@Getter
@Setter
public class WxMiniSession {

    /**
     * 小程序 openid
     */
    private String openId;

    /**
     * 开放平台 unionId，可为空
     */
    private String unionId;

    /**
     * 会话密钥，仅允许写入 Redis 会话缓存
     */
    private String sessionKey;
}
