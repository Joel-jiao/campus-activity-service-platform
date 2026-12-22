package com.yupi.springbootinit.manager;

import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.binarywang.wx.miniapp.bean.WxMaJscode2SessionResult;
import cn.binarywang.wx.miniapp.bean.WxMaPhoneNumberInfo;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.config.WxMiniProperties;
import com.yupi.springbootinit.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import me.chanjar.weixin.common.error.WxErrorException;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.UUID;

/**
 * 微信小程序开放能力封装（code2Session / 手机号快速验证）
 * <p>
 * 支持测试桩模式（casp.wx.stub-enabled，默认 false）：仅用于自动化测试与 HTTP 取证，
 * 生产必须保持 false（R9 检查项 TD-21）。
 * 禁止在日志中打印 code、sessionKey、secret、完整手机号。
 *
 * @author campus-activity
 */
@Slf4j
@Component
public class WxMiniManager {

    @Resource
    private WxMaService wxMaService;

    @Resource
    private WxMiniProperties wxMiniProperties;

    /**
     * 登录凭证 code 换取 openid/sessionKey/unionId
     *
     * @param code wx.login code
     * @return 会话结果（openId/sessionKey 可能为空，由调用方校验）
     */
    public WxMiniSession code2Session(String code) {
        if (wxMiniProperties.isStubEnabled()) {
            return stubCode2Session(code);
        }
        try {
            WxMaJscode2SessionResult result = wxMaService.getUserService().getSessionInfo(code);
            WxMiniSession session = new WxMiniSession();
            if (result != null) {
                session.setOpenId(result.getOpenid());
                session.setUnionId(StringUtils.trimToNull(result.getUnionid()));
                session.setSessionKey(result.getSessionKey());
            }
            return session;
        } catch (WxErrorException e) {
            log.warn("wx mini code2Session failed, errCode = {}", e.getError() == null ? null : e.getError().getErrorCode());
            throw new BusinessException(ErrorCode.WX_CODE_INVALID);
        } catch (RuntimeException e) {
            log.warn("wx mini code2Session runtime failed, type = {}", e.getClass().getSimpleName());
            throw new BusinessException(ErrorCode.WX_CODE_INVALID);
        }
    }

    /**
     * 手机号快速验证 code 换取手机号
     *
     * @param code 手机号 code
     * @return 完整手机号
     */
    public String getPhoneNumber(String code) {
        if (wxMiniProperties.isStubEnabled()) {
            return stubGetPhoneNumber(code);
        }
        try {
            WxMaPhoneNumberInfo phoneInfo = wxMaService.getUserService().getNewPhoneNoInfo(code);
            if (phoneInfo == null) {
                return null;
            }
            return StringUtils.defaultIfBlank(phoneInfo.getPurePhoneNumber(), phoneInfo.getPhoneNumber());
        } catch (WxErrorException e) {
            log.warn("wx mini getPhoneNumber failed, errCode = {}", e.getError() == null ? null : e.getError().getErrorCode());
            throw new BusinessException(ErrorCode.WX_CODE_INVALID);
        } catch (RuntimeException e) {
            log.warn("wx mini getPhoneNumber runtime failed, type = {}", e.getClass().getSimpleName());
            throw new BusinessException(ErrorCode.WX_CODE_INVALID);
        }
    }

    /**
     * 测试桩：code 格式 stub|openid|unionId(可空)|nonce
     */
    private WxMiniSession stubCode2Session(String code) {
        String[] parts = code == null ? new String[0] : code.split("\\|", -1);
        if (parts.length != 4 || !"stub".equals(parts[0])) {
            throw new BusinessException(ErrorCode.WX_CODE_INVALID);
        }
        WxMiniSession session = new WxMiniSession();
        session.setOpenId(parts[1]);
        session.setUnionId(StringUtils.trimToNull(parts[2]));
        if ("empty-session-key".equals(parts[3])) {
            session.setSessionKey("");
        } else {
            session.setSessionKey(UUID.randomUUID().toString().replace("-", ""));
        }
        return session;
    }

    /**
     * 测试桩：code 格式 stub-phone|手机号|nonce
     */
    private String stubGetPhoneNumber(String code) {
        String[] parts = code == null ? new String[0] : code.split("\\|", -1);
        if (parts.length != 3 || !"stub-phone".equals(parts[0])) {
            throw new BusinessException(ErrorCode.WX_CODE_INVALID);
        }
        return parts[1];
    }
}
