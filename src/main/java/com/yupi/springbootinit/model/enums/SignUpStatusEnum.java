package com.yupi.springbootinit.model.enums;

import org.apache.commons.lang3.ObjectUtils;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 报名状态枚举
 * <p>
 * 与 activity_sign_up.status 列注释一致：0-待审核 1-已报名 2-已取消 3-已签到 4-爽约 5-报名驳回
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
public enum SignUpStatusEnum {

    WAIT_AUDIT("待审核", 0),
    SIGNED_UP("已报名", 1),
    CANCELED("已取消", 2),
    CHECKED_IN("已签到", 3),
    ABSENT("爽约", 4),
    AUDIT_REJECT("报名驳回", 5);

    private final String text;

    private final Integer value;

    SignUpStatusEnum(String text, Integer value) {
        this.text = text;
        this.value = value;
    }

    /**
     * 获取值列表
     *
     * @return
     */
    public static List<Integer> getValues() {
        return Arrays.stream(values()).map(item -> item.value).collect(Collectors.toList());
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value
     * @return
     */
    public static SignUpStatusEnum getEnumByValue(Integer value) {
        if (ObjectUtils.isEmpty(value)) {
            return null;
        }
        for (SignUpStatusEnum anEnum : SignUpStatusEnum.values()) {
            if (anEnum.value.equals(value)) {
                return anEnum;
            }
        }
        return null;
    }

    public Integer getValue() {
        return value;
    }

    public String getText() {
        return text;
    }
}
