package com.yupi.springbootinit.model.enums;

import org.apache.commons.lang3.ObjectUtils;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户角色枚举
 * <p>
 * 应用层白名单严格限定四值：user（活动参与）/ host（活动发起人）/ admin（管理员）/ ban（封禁）。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
public enum UserRoleEnum {

    USER("用户", "user"),
    HOST("活动发起人", "host"),
    ADMIN("管理员", "admin"),
    BAN("被封号", "ban");

    private final String text;

    private final String value;

    UserRoleEnum(String text, String value) {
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
    public static UserRoleEnum getEnumByValue(String value) {
        if (ObjectUtils.isEmpty(value)) {
            return null;
        }
        for (UserRoleEnum anEnum : UserRoleEnum.values()) {
            if (anEnum.value.equals(value)) {
                return anEnum;
            }
        }
        return null;
    }

    /**
     * 判断角色值是否在白名单内（严格四值：user/host/admin/ban）
     *
     * @param value 角色值
     * @return 是否合法
     */
    public static boolean isValidValue(String value) {
        return getEnumByValue(value) != null;
    }

    public String getValue() {
        return value;
    }

    public String getText() {
        return text;
    }
}
