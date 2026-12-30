package com.yupi.springbootinit.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 小程序接入配置（对应 application.yml 的 casp.wx.*）
 * <p>
 * enabled 为灰度开关：false 时全部 /wx/** 拒绝（40330）；stubEnabled 仅用于自动化测试与 HTTP 取证，
 * 生产必须保持 false（R9 检查项 TD-21）。
 *
 * @author campus-activity
 */
@Data
@Component
@ConfigurationProperties(prefix = "casp.wx")
public class WxMiniProperties {

    /**
     * 小程序登录灰度开关
     */
    private boolean enabled = false;

    /**
     * session_key 缓存有效期（秒）
     */
    private long sessionKeyTtl = 7200L;

    /**
     * loginToken 有效期（秒）
     */
    private long tokenTtl = 604800L;

    /**
     * 登录 code 防重放窗口（秒）
     */
    private long loginCodeTtl = 300L;

    /**
     * 绑定学号密码错误最大次数
     */
    private int bindMaxFail = 5;

    /**
     * 绑定密码错误锁定时间（秒），同时作为失败计数窗口；到期自动解锁
     */
    private long bindLockTtl = 300L;

    /**
     * 桩模式（仅测试/取证使用，生产禁止开启）
     */
    private boolean stubEnabled = false;
}
