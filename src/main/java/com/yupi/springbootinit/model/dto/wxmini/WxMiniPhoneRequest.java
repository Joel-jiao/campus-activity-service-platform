package com.yupi.springbootinit.model.dto.wxmini;

import lombok.Getter;
import lombok.Setter;

/**
 * 小程序手机号获取请求
 * <p>
 * 不实现 toString()，避免 code 进入日志。
 *
 * @author campus-activity
 */
@Getter
@Setter
public class WxMiniPhoneRequest {

    /**
     * 手机号快速验证 code（非空，长度不超过 128）
     */
    private String code;
}
