package com.yupi.springbootinit.utils;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * SQL 工具排序字段校验单测（SEC-04）
 * <p>
 * 仅允许字母/数字/下划线；空白、空白字符、注释符、逗号、引号、括号、分号等均拒绝。
 *
 * @author campus-activity-service-platform
 */
class SqlUtilsTest {

    /**
     * 合法排序字段：字母/数字/下划线
     */
    @Test
    void testValidSortFieldsAllowed() {
        String[] allowed = {"id", "userName", "studentNo", "createTime", "user_name", "a1", "U2"};
        for (String field : allowed) {
            Assertions.assertTrue(SqlUtils.validSortField(field), "应允许排序字段：" + field);
        }
    }

    /**
     * 空值与空白拒绝
     */
    @Test
    void testBlankSortFieldsRejected() {
        Assertions.assertFalse(SqlUtils.validSortField(null), "null 应拒绝");
        Assertions.assertFalse(SqlUtils.validSortField(""), "空串应拒绝");
        Assertions.assertFalse(SqlUtils.validSortField("   "), "空白串应拒绝");
        Assertions.assertFalse(SqlUtils.validSortField("\t"), "制表符应拒绝");
        Assertions.assertFalse(SqlUtils.validSortField("\n"), "换行应拒绝");
    }

    /**
     * 空格与 SQL 关键字拼接拒绝
     */
    @Test
    void testWhitespaceAndKeywordRejected() {
        Assertions.assertFalse(SqlUtils.validSortField("id desc"), "空格拼接应拒绝");
        Assertions.assertFalse(SqlUtils.validSortField("userName\t#"), "制表符+井号应拒绝");
        Assertions.assertFalse(SqlUtils.validSortField("id\n#"), "换行+井号应拒绝");
        Assertions.assertFalse(SqlUtils.validSortField(" id"), "前导空格应拒绝");
        Assertions.assertFalse(SqlUtils.validSortField("id "), "尾随空格应拒绝");
    }

    /**
     * 注释符/逗号/等号/括号/引号/分号等特殊字符拒绝
     */
    @Test
    void testSpecialCharactersRejected() {
        String[] illegal = {
                "id#", "id,userName", "id=1", "count(*)", "id'", "id;", "id--",
                "id/**/", "id`", "id\"", "id\\", "id.desc", "id:1", "id+1", "id%"
        };
        for (String field : illegal) {
            Assertions.assertFalse(SqlUtils.validSortField(field), "应拒绝排序字段：" + field);
        }
    }
}
