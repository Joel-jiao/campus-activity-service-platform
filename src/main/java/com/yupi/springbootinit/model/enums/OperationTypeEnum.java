package com.yupi.springbootinit.model.enums;

import org.apache.commons.lang3.StringUtils;

/**
 * 操作日志类型枚举（R7 M9 / G8）
 * <p>
 * 与 plan-backend M9 约定一致：CREATE / UPDATE / DELETE / LOGIN / LOGOUT / EXPORT / AUDIT。
 * 查询接口按名称严格匹配，非法值返回 40000。
 *
 * @author campus-activity
 */
public enum OperationTypeEnum {

    /**
     * 新增/创建
     */
    CREATE,

    /**
     * 更新/状态变更
     */
    UPDATE,

    /**
     * 删除/作废
     */
    DELETE,

    /**
     * 登录
     */
    LOGIN,

    /**
     * 注销
     */
    LOGOUT,

    /**
     * 导出
     */
    EXPORT,

    /**
     * 审核/补签等管理动作
     */
    AUDIT;

    /**
     * 按名称严格解析（忽略首尾空白，区分大小写）
     *
     * @param value 类型字符串
     * @return 对应枚举；空或非法返回 null
     */
    public static OperationTypeEnum fromValue(String value) {
        String trimmed = StringUtils.trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        for (OperationTypeEnum item : values()) {
            if (item.name().equals(trimmed)) {
                return item;
            }
        }
        return null;
    }
}
