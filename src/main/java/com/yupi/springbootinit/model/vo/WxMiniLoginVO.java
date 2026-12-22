package com.yupi.springbootinit.model.vo;

import lombok.Data;

/**
 * 小程序登录响应
 *
 * @author campus-activity
 */
@Data
public class WxMiniLoginVO {

    /**
     * 登录 token（X-Login-Token 请求头）
     */
    private String loginToken;

    /**
     * 用户 id
     */
    private Long userId;

    /**
     * 是否需要绑定学号
     */
    private Boolean needBind;

    /**
     * 是否需要补充手机号
     */
    private Boolean needPhone;

    /**
     * 用户信息（脱敏字段）
     */
    private WxMiniUserVO userInfo;
}
