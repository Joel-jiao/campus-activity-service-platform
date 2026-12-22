package com.yupi.springbootinit.service;

import com.yupi.springbootinit.model.dto.wxmini.WxMiniBindRequest;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniLoginRequest;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniPhoneRequest;
import com.yupi.springbootinit.model.vo.WxMiniBindVO;
import com.yupi.springbootinit.model.vo.WxMiniLoginVO;
import com.yupi.springbootinit.model.vo.WxMiniPhoneVO;
import com.yupi.springbootinit.model.vo.WxMiniSessionVO;

/**
 * 小程序认证服务（R8）
 * <p>
 * 所有方法均先检查灰度开关 casp.wx.enabled（关闭返回 40330）；
 * 除 login 外均要求有效 X-Login-Token（缺失/无效返回 40100）。
 *
 * @author campus-activity
 */
public interface WxMiniAuthService {

    /**
     * 小程序登录（code2Session → 账号归一化/建号 → 签发 token 与 Redis 会话）
     *
     * @param request 登录请求
     * @return 登录结果
     */
    WxMiniLoginVO login(WxMiniLoginRequest request);

    /**
     * 获取脱敏手机号（不落库、不写入 Redis）
     *
     * @param request    手机号请求
     * @param loginToken 登录 token
     * @return 脱敏手机号
     */
    WxMiniPhoneVO getPhone(WxMiniPhoneRequest request, String loginToken);

    /**
     * 绑定学号到当前微信身份（密码校验 + 限流 + 账号归并 + 会话迁移）
     *
     * @param request    绑定请求
     * @param loginToken 登录 token
     * @return 绑定后的目标 userId
     */
    WxMiniBindVO bind(WxMiniBindRequest request, String loginToken);

    /**
     * 校验登录态
     *
     * @param loginToken 登录 token
     * @return 用户 id 与是否需要绑定学号
     */
    WxMiniSessionVO getSession(String loginToken);

    /**
     * 登出（删除 Redis 会话与 token，反向索引）
     *
     * @param loginToken 登录 token
     * @return 是否成功
     */
    boolean logout(String loginToken);
}
