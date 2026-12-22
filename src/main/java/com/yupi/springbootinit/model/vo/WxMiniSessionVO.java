package com.yupi.springbootinit.model.vo;

import lombok.Data;

/**
 * 小程序登录态校验响应
 *
 * @author campus-activity
 */
@Data
public class WxMiniSessionVO {

    /**
     * 用户 id
     */
    private Long userId;

    /**
     * 是否需要绑定学号
     */
    private Boolean needBind;
}
