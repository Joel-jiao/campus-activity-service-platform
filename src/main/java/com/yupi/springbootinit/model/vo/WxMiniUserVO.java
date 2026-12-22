package com.yupi.springbootinit.model.vo;

import lombok.Data;

/**
 * 小程序登录用户信息（不含 openid、sessionKey、userPassword、完整手机号）
 *
 * @author campus-activity
 */
@Data
public class WxMiniUserVO {

    /**
     * 用户 id
     */
    private Long id;

    /**
     * 用户昵称
     */
    private String userName;

    /**
     * 用户头像
     */
    private String userAvatar;

    /**
     * 用户角色
     */
    private String userRole;

    /**
     * 学号（未绑定为空）
     */
    private String studentNo;
}
