package com.yupi.springbootinit.controller;

import com.yupi.springbootinit.aop.LoginTokenInterceptor;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniBindRequest;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniLoginRequest;
import com.yupi.springbootinit.model.dto.wxmini.WxMiniPhoneRequest;
import com.yupi.springbootinit.model.vo.WxMiniBindVO;
import com.yupi.springbootinit.model.vo.WxMiniLoginVO;
import com.yupi.springbootinit.model.vo.WxMiniPhoneVO;
import com.yupi.springbootinit.model.vo.WxMiniSessionVO;
import com.yupi.springbootinit.service.WxMiniAuthService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

/**
 * 小程序认证接口（R8）
 * <p>
 * 按 R7 D-3 / R8 D-10 约定，/wx/** 不埋 @OperationLog，避免审计日志记录登录凭证会话。
 *
 * @author campus-activity
 */
@Slf4j
@RestController
@RequestMapping("/wx/mini")
public class WxMiniAuthController {

    @Resource
    private WxMiniAuthService wxMiniAuthService;

    /**
     * 小程序静默登录
     *
     * @param request 登录请求
     * @return 登录结果
     */
    @PostMapping("/login")
    public BaseResponse<WxMiniLoginVO> login(@RequestBody(required = false) WxMiniLoginRequest request) {
        return ResultUtils.success(wxMiniAuthService.login(request));
    }

    /**
     * 获取脱敏手机号
     *
     * @param request    手机号请求
     * @param loginToken 登录 token
     * @return 脱敏手机号
     */
    @PostMapping("/phone")
    public BaseResponse<WxMiniPhoneVO> phone(@RequestBody(required = false) WxMiniPhoneRequest request,
                                             HttpServletRequest httpServletRequest) {
        return ResultUtils.success(wxMiniAuthService.getPhone(request, getLoginToken(httpServletRequest)));
    }

    /**
     * 绑定学号
     *
     * @param request    绑定请求
     * @param loginToken 登录 token
     * @return 绑定后的目标用户 id
     */
    @PostMapping("/bind")
    public BaseResponse<WxMiniBindVO> bind(@RequestBody(required = false) WxMiniBindRequest request,
                                           HttpServletRequest httpServletRequest) {
        return ResultUtils.success(wxMiniAuthService.bind(request, getLoginToken(httpServletRequest)));
    }

    /**
     * 校验登录态
     *
     * @param loginToken 登录 token
     * @return 登录态信息
     */
    @GetMapping("/session")
    public BaseResponse<WxMiniSessionVO> session(HttpServletRequest httpServletRequest) {
        return ResultUtils.success(wxMiniAuthService.getSession(getLoginToken(httpServletRequest)));
    }

    /**
     * 登出
     *
     * @param loginToken 登录 token
     * @return 是否成功
     */
    @PostMapping("/logout")
    public BaseResponse<Boolean> logout(HttpServletRequest httpServletRequest) {
        return ResultUtils.success(wxMiniAuthService.logout(getLoginToken(httpServletRequest)));
    }

    /**
     * 从请求头读取 X-Login-Token（不在方法参数中暴露 token 字面值，避免请求日志 AOP 打印）
     */
    private String getLoginToken(HttpServletRequest httpServletRequest) {
        if (httpServletRequest == null) {
            return null;
        }
        return httpServletRequest.getHeader(LoginTokenInterceptor.LOGIN_TOKEN_HEADER);
    }
}
