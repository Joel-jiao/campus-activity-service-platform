package com.yupi.springbootinit.manager;

import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.constant.ActivityConstant;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.vo.CheckInCodeVO;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.Locale;

/**
 * 活动动态签到码管理器（M5 / B4 / R4 D-2、D-3）
 * <p>
 * 无状态时间片 HMAC-SHA256 签到码：
 * <pre>
 *   slot    = floor(epochSecond / 60)
 *   message = activityId + slot            （严格无分隔符拼接，对齐 plan-backend §5.2.5 公式）
 *   code    = lowercaseHex(HMAC_SHA256(secret, message)).substring(0, 6)
 * </pre>
 * 校验接受当前时间片 ±{@link ActivityConstant#CHECK_IN_TIME_SLOT_TOLERANCE} 个相邻片，
 * 以容忍客户端/服务器时钟偏差；不依赖 Redis、不访问数据库（agent.md §5.1 Manager 约束）。
 * <p>
 * 密钥经配置 {@code casp.checkin.secret} 注入，默认值仅用于本地开发；
 * 生产通过环境变量 {@code CASP_CHECKIN_SECRET} 覆盖（R4 TD-17，R9 与 TD-11/12 一并收敛）。
 *
 * @author campus-activity
 */
@Component
@Slf4j
public class CheckInCodeManager {

    /**
     * HMAC 算法名（JDK 内置）
     */
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    /**
     * 小写 hex 字符表
     */
    private static final char[] HEX_CHARS = "0123456789abcdef".toCharArray();

    /**
     * HMAC 密钥（仅构造注入，不提供 getter，避免写入日志/响应）
     */
    private final String secret;

    public CheckInCodeManager(
            @Value("${casp.checkin.secret:casp-dev-checkin-secret-r4-20261217}") String secret) {
        if (StringUtils.isBlank(secret)) {
            // 不打印密钥值，仅 fail-fast 提示（R9 D-1 TD-17）
            throw new IllegalStateException("签到码密钥未配置");
        }
        this.secret = secret;
    }

    /**
     * 生成指定活动当前时间片的签到码与硬失效时间。
     *
     * @param activityId 活动 id
     * @return code（6 位小写 hex）与 expireTime（当前片 + 容忍片数 + 1 个片长的边界）
     */
    public CheckInCodeVO generate(Long activityId) {
        long slot = currentSlot();
        CheckInCodeVO codeVO = new CheckInCodeVO();
        codeVO.setCode(codeForSlot(activityId, slot));
        // 当前片 N 生成的码在 slot N + tolerance + 1 起点不再被接受（tolerance=1 时为 (N+2)*60s）
        codeVO.setExpireTime(new Date((slot + ActivityConstant.CHECK_IN_TIME_SLOT_TOLERANCE + 1)
                * ActivityConstant.CHECK_IN_TIME_SLOT_SECONDS * 1000L));
        return codeVO;
    }

    /**
     * 校验学生提交的签到码：当前片及前后相邻片任一匹配即通过；常量时间比较。
     *
     * @param activityId 活动 id
     * @param inputCode  学生提交的原始码（允许大小写与首尾空白）
     * @return true 有效；false 为空、长度不符或三片均不匹配
     */
    public boolean verify(Long activityId, String inputCode) {
        if (activityId == null || activityId <= 0 || inputCode == null) {
            return false;
        }
        String presented = inputCode.trim().toLowerCase(Locale.ROOT);
        if (presented.length() != ActivityConstant.CHECK_IN_CODE_LENGTH) {
            return false;
        }
        long slot = currentSlot();
        for (int offset = -ActivityConstant.CHECK_IN_TIME_SLOT_TOLERANCE;
             offset <= ActivityConstant.CHECK_IN_TIME_SLOT_TOLERANCE; offset++) {
            String expected = codeForSlot(activityId, slot + offset);
            if (MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    presented.getBytes(StandardCharsets.UTF_8))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 计算指定活动、指定时间片的签到码。
     * <p>
     * 业务代码应使用 {@link #generate(Long)} 与 {@link #verify(Long, String)}；
     * 本方法 public 仅为固定回归向量与测试构造过期/未来片码提供入口。
     *
     * @param activityId 活动 id
     * @param slot       绝对时间片（floor(epochSecond/60)）
     * @return 6 位小写 hex 码
     */
    public String codeForSlot(Long activityId, long slot) {
        // 严格按权威公式拼接：activityId + timeSlot，无分隔符（R4 D-3）
        String message = String.valueOf(activityId) + slot;
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return encodeHex(digest).substring(0, ActivityConstant.CHECK_IN_CODE_LENGTH);
        } catch (Exception e) {
            // HmacSHA256 为 JDK 内置算法且密钥字节始终可用，正常不会进入；不打印 secret 与摘要
            log.error("签到码 HMAC 计算失败 activityId={}, slot={}", activityId, slot, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "签到码生成失败");
        }
    }

    /**
     * 当前绝对时间片（UTC epoch 秒整除片长，与服务器时区无关）。
     */
    private long currentSlot() {
        return System.currentTimeMillis() / 1000L / ActivityConstant.CHECK_IN_TIME_SLOT_SECONDS;
    }

    /**
     * 字节数组转小写 hex 字符串（JDK 原生实现，不引入额外依赖）。
     */
    private String encodeHex(byte[] bytes) {
        char[] chars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xFF;
            chars[i * 2] = HEX_CHARS[value >>> 4];
            chars[i * 2 + 1] = HEX_CHARS[value & 0x0F];
        }
        return new String(chars);
    }
}
