package com.yupi.springbootinit.model.enums;

import org.apache.commons.lang3.ObjectUtils;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 活动状态枚举
 * <p>
 * 与 activity.status 列注释一致：0-待审核 1-已通过 2-进行中 3-已结束 4-已驳回 5-已取消/已下架
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
public enum ActivityStatusEnum {

    WAIT_AUDIT("待审核", 0),
    AUDIT_PASS("已通过", 1),
    PROCESSING("进行中", 2),
    FINISHED("已结束", 3),
    AUDIT_REJECT("已驳回", 4),
    CANCELED("已取消/已下架", 5);

    private final String text;

    private final Integer value;

    ActivityStatusEnum(String text, Integer value) {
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
    public static ActivityStatusEnum getEnumByValue(Integer value) {
        if (ObjectUtils.isEmpty(value)) {
            return null;
        }
        for (ActivityStatusEnum anEnum : ActivityStatusEnum.values()) {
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
