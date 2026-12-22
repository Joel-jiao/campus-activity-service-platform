package com.yupi.springbootinit.manager;

import com.yupi.springbootinit.model.vo.CheckInCodeVO;
import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link CheckInCodeManager} 纯单元测试（不启动 Spring）。
 * <p>
 * 固定密钥构造，覆盖 R4 G5-2：码格式、同片稳定、±1 片容忍、±2 片拒绝、
 * 大小写/长度/空值防护与跨活动隔离。
 *
 * @author campus-activity
 */
class CheckInCodeManagerTest {

    private final CheckInCodeManager manager = new CheckInCodeManager("r4-unit-secret");

    private static final Pattern CODE_PATTERN = Pattern.compile("^[0-9a-f]{6}$");

    private long currentSlot() {
        return System.currentTimeMillis() / 1000L / 60L;
    }

    @Test
    void codeFormatAndStableWithinSlot() {
        long slot = currentSlot();
        String code = manager.codeForSlot(1L, slot);
        assertTrue(CODE_PATTERN.matcher(code).matches(), "签到码必须是 6 位小写 hex");
        assertEquals(code, manager.codeForSlot(1L, slot), "同一活动同一时间片码必须稳定");

        CheckInCodeVO codeVO = manager.generate(1L);
        assertTrue(CODE_PATTERN.matcher(codeVO.getCode()).matches());
        assertNotNull(codeVO.getExpireTime());
        long expectedExpire = (slot + 2L) * 60_000L;
        assertTrue(Math.abs(codeVO.getExpireTime().getTime() - expectedExpire) < 2000L,
                "expireTime 应对齐 (slot + tolerance + 1) * 60s 边界");
    }

    @Test
    void adjacentSlotsAcceptedAndFarSlotsRejected() {
        long slot = currentSlot();
        // 当前片与前后各一片均应接受（±1 容忍）
        assertTrue(manager.verify(1L, manager.codeForSlot(1L, slot - 1)));
        assertTrue(manager.verify(1L, manager.codeForSlot(1L, slot)));
        assertTrue(manager.verify(1L, manager.codeForSlot(1L, slot + 1)));
        // 超出容忍窗口的过期/未来片拒绝
        assertFalse(manager.verify(1L, manager.codeForSlot(1L, slot - 2)));
        assertFalse(manager.verify(1L, manager.codeForSlot(1L, slot + 2)));
        assertFalse(manager.verify(1L, manager.codeForSlot(1L, slot - 5)));
    }

    @Test
    void tamperedCaseAndLengthGuards() {
        long slot = currentSlot();
        String code = manager.codeForSlot(1L, slot);

        // 大写输入应被归一化接受
        assertTrue(manager.verify(1L, code.toUpperCase()));

        // 篡改最后一位后必须失败（6 位空间内恰好撞相邻片的概率可忽略）
        char last = code.charAt(code.length() - 1);
        char replacement = last == '0' ? '1' : '0';
        String tampered = code.substring(0, code.length() - 1) + replacement;
        assertFalse(manager.verify(1L, tampered));

        // 空值/空白/长度不符
        assertFalse(manager.verify(1L, null));
        assertFalse(manager.verify(1L, ""));
        assertFalse(manager.verify(1L, "   "));
        assertFalse(manager.verify(1L, code.substring(0, 5)));
        assertFalse(manager.verify(1L, code + "0"));

        // 非法 activityId
        assertFalse(manager.verify(null, code));
        assertFalse(manager.verify(0L, code));
        assertFalse(manager.verify(-1L, code));
    }

    @Test
    void activityIsolation() {
        long slot = currentSlot();
        String codeOfActivityOne = manager.codeForSlot(1L, slot);
        String codeOfActivityTwo = manager.codeForSlot(2L, slot);
        assertNotEquals(codeOfActivityOne, codeOfActivityTwo, "不同活动的码必须不同");
        assertFalse(manager.verify(2L, codeOfActivityOne), "活动 1 的码不能用于活动 2");
        assertTrue(manager.verify(1L, codeOfActivityOne));
    }
}
