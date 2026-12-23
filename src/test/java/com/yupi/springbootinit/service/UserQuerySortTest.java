package com.yupi.springbootinit.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.yupi.springbootinit.model.dto.user.UserQueryRequest;
import com.yupi.springbootinit.model.entity.User;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;

/**
 * 用户分页排序白名单单测（SEC-04）
 * <p>
 * 仅构建 QueryWrapper 并断言 SQL 段，不执行数据库写入。
 * 白名单字段按指定方向排序；非法字符/非白名单字段回落 ORDER BY id ASC。
 *
 * @author campus-activity-service-platform
 */
@SpringBootTest
class UserQuerySortTest {

    @Resource
    private UserService userService;

    /**
     * 白名单字段 desc 方向：ORDER BY id DESC
     */
    @Test
    void testWhitelistIdDescend() {
        UserQueryRequest request = new UserQueryRequest();
        request.setSortField("id");
        request.setSortOrder("descend");
        String sql = buildSortSql(request);
        Assertions.assertTrue(sql.contains("ORDER BY id DESC"), "应生成 id 降序，实际=" + sql);
    }

    /**
     * 白名单字段默认升序：ORDER BY userName ASC
     */
    @Test
    void testWhitelistDefaultAscend() {
        UserQueryRequest request = new UserQueryRequest();
        request.setSortField("userName");
        String sql = buildSortSql(request);
        Assertions.assertTrue(sql.contains("ORDER BY userName ASC"), "应生成 userName 升序，实际=" + sql);
    }

    /**
     * 白名单字段 + desc 别名：ORDER BY createTime DESC
     */
    @Test
    void testWhitelistAliasDesc() {
        UserQueryRequest request = new UserQueryRequest();
        request.setSortField("createTime");
        request.setSortOrder("desc");
        String sql = buildSortSql(request);
        Assertions.assertTrue(sql.contains("ORDER BY createTime DESC"), "应生成 createTime 降序，实际=" + sql);
    }

    /**
     * 旧工具绕过样例：制表符+井号 → 回落 id 升序，SQL 不含恶意片段
     */
    @Test
    void testTabAndHashFallbackToIdAsc() {
        UserQueryRequest request = new UserQueryRequest();
        request.setSortField("userName\t#");
        request.setSortOrder("descend");
        String sql = buildSortSql(request);
        Assertions.assertTrue(sql.contains("ORDER BY id ASC"), "应回落 id 升序，实际=" + sql);
        Assertions.assertFalse(sql.contains("#"), "SQL 不应含井号，实际=" + sql);
    }

    /**
     * 空格拼接 ORDER BY 注入尝试 → 回落 id 升序
     */
    @Test
    void testSpaceInjectionFallbackToIdAsc() {
        UserQueryRequest request = new UserQueryRequest();
        request.setSortField("id desc");
        String sql = buildSortSql(request);
        Assertions.assertTrue(sql.contains("ORDER BY id ASC"), "应回落 id 升序，实际=" + sql);
        Assertions.assertFalse(sql.toLowerCase().contains("id desc"), "SQL 不应含注入片段，实际=" + sql);
    }

    /**
     * 逗号拼接多列 → 回落 id 升序
     */
    @Test
    void testCommaFallbackToIdAsc() {
        UserQueryRequest request = new UserQueryRequest();
        request.setSortField("id,userName");
        String sql = buildSortSql(request);
        Assertions.assertTrue(sql.contains("ORDER BY id ASC"), "应回落 id 升序，实际=" + sql);
    }

    /**
     * 合法标识符但不在白名单：userPassword / deleteTime / miniOpenId / userAccount → 回落 id 升序
     */
    @Test
    void testNonWhitelistFieldsFallbackToIdAsc() {
        String[] fields = {"userPassword", "deleteTime", "miniOpenId", "userAccount", "unionId", "mpOpenId"};
        for (String field : fields) {
            UserQueryRequest request = new UserQueryRequest();
            request.setSortField(field);
            request.setSortOrder("descend");
            String sql = buildSortSql(request);
            Assertions.assertTrue(sql.contains("ORDER BY id ASC"),
                    "非白名单字段应回落 id 升序：" + field + "，实际=" + sql);
            Assertions.assertFalse(sql.contains(field), "SQL 不应含非白名单字段：" + field + "，实际=" + sql);
        }
    }

    /**
     * 空 sortField / null sortOrder：回落 id 升序
     */
    @Test
    void testBlankSortFieldFallbackToIdAsc() {
        UserQueryRequest request = new UserQueryRequest();
        request.setSortField("");
        request.setSortOrder(null);
        String sql = buildSortSql(request);
        Assertions.assertTrue(sql.contains("ORDER BY id ASC"), "应回落 id 升序，实际=" + sql);
    }

    /**
     * 白名单字段 + sortOrder=null：对齐其他 Service，仅显式 ascend/asc 为升序，其余按降序
     */
    @Test
    void testNullSortOrderTreatedAsDescForWhitelist() {
        UserQueryRequest request = new UserQueryRequest();
        request.setSortField("createTime");
        request.setSortOrder(null);
        String sql = buildSortSql(request);
        Assertions.assertTrue(sql.contains("ORDER BY createTime DESC"), "sortOrder=null 应按降序，实际=" + sql);
    }

    /**
     * 构建排序 SQL 片段（MyBatis-Plus 输出形如 ORDER BY id ASC）
     *
     * @param request 查询请求
     * @return SQL 片段
     */
    private String buildSortSql(UserQueryRequest request) {
        QueryWrapper<User> wrapper = userService.getQueryWrapper(request);
        String segment = wrapper.getSqlSegment();
        Assertions.assertNotNull(segment, "QueryWrapper 应生成 SQL 段");
        return segment;
    }
}
