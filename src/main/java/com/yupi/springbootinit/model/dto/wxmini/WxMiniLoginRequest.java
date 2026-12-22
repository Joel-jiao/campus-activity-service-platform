package com.yupi.springbootinit.model.dto.wxmini;

import lombok.Getter;
import lombok.Setter;

/**
 * 小程序登录请求
 * <p>
 * 不实现 toString()，避免临时 code 进入请求日志。
 *
 * @author campus-activity
 */
@Getter
@Setter
public class WxMiniLoginRequest {

    /**
     * wx.login 获取的临时登录凭证 code（非空，长度不超过 128）
     */
    private String code;
}
