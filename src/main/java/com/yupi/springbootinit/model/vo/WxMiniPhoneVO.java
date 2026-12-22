package com.yupi.springbootinit.model.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 小程序手机号响应（脱敏）
 *
 * @author campus-activity
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WxMiniPhoneVO {

    /**
     * 脱敏手机号（前3后4，如 138****1234）
     */
    private String phone;
}
