package com.yupi.springbootinit.model.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 活动动态签到码出参（M5 GET /activityCheckIn/code）
 * <p>
 * 无状态时间片 HMAC 码：code 为当前 60 秒时间片的 6 位 hex 码，
 * expireTime 为该码服务端硬失效边界（当前片 + 容忍片数 + 1 个片长，R4 D-3）。
 *
 * @author campus-activity
 */
@Data
public class CheckInCodeVO implements Serializable {

    /**
     * 6 位签到码（小写 hex 字符集 [0-9a-f]）
     */
    private String code;

    /**
     * 码的硬失效时间（前端可用于二维码刷新倒计时；服务端校验容忍 ±1 个时间片）
     */
    private Date expireTime;

    private static final long serialVersionUID = 1L;
}
