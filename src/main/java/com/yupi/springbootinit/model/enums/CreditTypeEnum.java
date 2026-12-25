package com.yupi.springbootinit.model.enums;

import org.apache.commons.lang3.ObjectUtils;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 分值/活动属性类型枚举（CORE 专项 D-2 统一口径）
 * <p>
 * 与 student_credit_record.creditType、activity.activityAttr 同源：
 * A/B/C/D 为 ABCD 类综测分（权重 35/30/20/15），STUDY_HOURS 为学时（不计入综测加权总分）。
 * 旧三值 second_class / comprehensive / volunteer 已废弃，统一拒绝（40000）。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
public enum CreditTypeEnum {

    A("A类思想品德素质", "A"),
    B("B类科学文化素质", "B"),
    C("C类身体心理素质", "C"),
    D("D类就业创业能力", "D"),
    STUDY_HOURS("学时", "STUDY_HOURS");

    private final String text;

    private final String value;

    CreditTypeEnum(String text, String value) {
        this.text = text;
        this.value = value;
    }

    /**
     * 获取值列表
     *
     * @return
     */
    public static List<String> getValues() {
        return Arrays.stream(values()).map(item -> item.value).collect(Collectors.toList());
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value
     * @return
     */
    public static CreditTypeEnum getEnumByValue(String value) {
        if (ObjectUtils.isEmpty(value)) {
            return null;
        }
        for (CreditTypeEnum anEnum : CreditTypeEnum.values()) {
            if (anEnum.value.equals(value)) {
                return anEnum;
            }
        }
        return null;
    }

    /**
     * 是否为 ABCD 类综测分（学时返回 false）
     */
    public boolean isScoreType() {
        return this != STUDY_HOURS;
    }

    public String getValue() {
        return value;
    }

    public String getText() {
        return text;
    }
}
