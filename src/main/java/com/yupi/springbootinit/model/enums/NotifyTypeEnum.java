package com.yupi.springbootinit.model.enums;

import org.apache.commons.lang3.ObjectUtils;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 站内通知类型枚举
 * <p>
 * 与 notification.notifyType 列注释一致：system / activity / audit / signUp / checkIn / credit
 * （R6/M7 追加 checkIn 签到通知、credit 学分通知，既有四值保持不变）
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
public enum NotifyTypeEnum {

    SYSTEM("系统", "system"),
    ACTIVITY("活动动态", "activity"),
    AUDIT("审核结果", "audit"),
    SIGN_UP("报名结果", "signUp"),
    CHECK_IN("签到通知", "checkIn"),
    CREDIT("学分通知", "credit");

    private final String text;

    private final String value;

    NotifyTypeEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    /**
     * 获取值列表
     *
     * @return 全部枚举值
     */
    public static List<String> getValues() {
        return Arrays.stream(values()).map(item -> item.value).collect(Collectors.toList());
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value 枚举值
     * @return 对应枚举，未匹配时返回 null
     */
    public static NotifyTypeEnum getEnumByValue(String value) {
        if (ObjectUtils.isEmpty(value)) {
            return null;
        }
        for (NotifyTypeEnum anEnum : NotifyTypeEnum.values()) {
            if (anEnum.value.equals(value)) {
                return anEnum;
            }
        }
        return null;
    }

    public String getValue() {
        return value;
    }

    public String getText() {
        return text;
    }
}
