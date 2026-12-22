package com.yupi.springbootinit.model.dto.wxmini;

import lombok.Getter;
import lombok.Setter;

/**
 * 小程序绑定学号请求
 * <p>
 * 不实现 toString()，避免密码进入日志。
 *
 * @author campus-activity
 */
@Getter
@Setter
public class WxMiniBindRequest {

    /**
     * 学号（同时按 userAccount/studentNo 匹配既有普通用户）
     */
    private String studentNo;

    /**
     * 既有账号登录密码
     */
    private String password;
}
