package com.yupi.springbootinit.utils;

import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * SQL 工具
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
public class SqlUtils {

    /**
     * 排序字段合法字符集：仅允许字母、数字、下划线（SEC-04 收紧，拒绝空白/制表符/换行/注释符/逗号等）
     */
    private static final Pattern SORT_FIELD_PATTERN = Pattern.compile("^[a-zA-Z0-9_]+$");

    /**
     * 校验排序字段是否合法（防止 SQL 注入）
     *
     * @param sortField 排序字段
     * @return 是否合法
     */
    public static boolean validSortField(String sortField) {
        if (StringUtils.isBlank(sortField)) {
            return false;
        }
        return SORT_FIELD_PATTERN.matcher(sortField).matches();
    }
}
