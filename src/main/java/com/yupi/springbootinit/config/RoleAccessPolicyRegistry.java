package com.yupi.springbootinit.config;

import com.yupi.springbootinit.model.enums.RoleAccessPolicyEnum;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 端点角色权限白名单注册表（fail-closed）
 * <p>
 * 集中登记全部业务端点的访问策略，键格式为 {@code "METHOD /path"}（path 为 context-path 之后的
 * servletPath，例如 {@code "POST /user/login"}）。未登记路径 {@link #resolve} 返回 null，
 * 由全局角色权限中间件按 403 拒绝。
 *
 * @author campus-activity-service-platform
 */
@Component
public class RoleAccessPolicyRegistry {

    private static final Map<String, RoleAccessPolicyEnum> POLICIES;

    static {
        Map<String, RoleAccessPolicyEnum> map = new LinkedHashMap<>();
        // region 用户（14）
        map.put("POST /user/register", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /user/login", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /user/logout", RoleAccessPolicyEnum.BASIC);
        map.put("GET /user/get/login", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /user/add", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /user/delete", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /user/update", RoleAccessPolicyEnum.ADMIN);
        map.put("GET /user/get", RoleAccessPolicyEnum.ADMIN);
        map.put("GET /user/get/vo", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /user/list/page", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /user/list/page/vo", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /user/reset/password", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /user/ban", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /user/update/my", RoleAccessPolicyEnum.LOGIN);
        // endregion

        // region 活动（12，含上下架）
        map.put("POST /activity/add", RoleAccessPolicyEnum.HOST);
        map.put("POST /activity/edit", RoleAccessPolicyEnum.HOST);
        map.put("POST /activity/delete", RoleAccessPolicyEnum.HOST);
        map.put("GET /activity/get/vo", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /activity/list/page/vo", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /activity/my/list/page/vo", RoleAccessPolicyEnum.HOST);
        map.put("POST /activity/admin/list/page", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /activity/audit", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /activity/cancel", RoleAccessPolicyEnum.HOST);
        map.put("GET /activity/statistics", RoleAccessPolicyEnum.HOST);
        map.put("POST /activity/recount", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /activity/shelf", RoleAccessPolicyEnum.HOST);
        // endregion

        // region 活动分类（5）
        map.put("GET /activityCategory/list", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /activityCategory/list/page", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /activityCategory/add", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /activityCategory/update", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /activityCategory/delete", RoleAccessPolicyEnum.ADMIN);
        // endregion

        // region 报名（6）
        map.put("POST /activitySignUp/add", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /activitySignUp/cancel", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /activitySignUp/audit", RoleAccessPolicyEnum.HOST);
        map.put("POST /activitySignUp/my/list/page/vo", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /activitySignUp/list/page/vo", RoleAccessPolicyEnum.HOST);
        map.put("POST /activitySignUp/export", RoleAccessPolicyEnum.HOST);
        // endregion

        // region 签到（5）
        map.put("GET /activityCheckIn/code", RoleAccessPolicyEnum.HOST);
        map.put("POST /activityCheckIn/do", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /activityCheckIn/manual", RoleAccessPolicyEnum.HOST);
        map.put("POST /activityCheckIn/list/page/vo", RoleAccessPolicyEnum.HOST);
        map.put("POST /activityCheckIn/invalid", RoleAccessPolicyEnum.HOST);
        // endregion

        // region 评价（4）
        map.put("POST /activityFeedback/add", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /activityFeedback/my/list/page/vo", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /activityFeedback/list/page/vo", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /activityFeedback/delete", RoleAccessPolicyEnum.LOGIN);
        // endregion

        // region 学分（7）
        map.put("POST /studentCredit/grant", RoleAccessPolicyEnum.HOST);
        map.put("POST /studentCredit/my/list/page/vo", RoleAccessPolicyEnum.LOGIN);
        map.put("GET /studentCredit/my/summary", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /studentCredit/my/comprehensive/page/vo", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /studentCredit/my/activityScore/page/vo", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /studentCredit/list/page/vo", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /studentCredit/export", RoleAccessPolicyEnum.ADMIN);
        // endregion

        // region 通知（6）
        map.put("POST /notification/list/page/vo", RoleAccessPolicyEnum.LOGIN);
        map.put("GET /notification/unread/count", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /notification/read", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /notification/read/all", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /notification/delete", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /notification/send", RoleAccessPolicyEnum.ADMIN);
        // endregion

        // region 看板/日志/文件/小程序（9）
        map.put("GET /dashboard/overview", RoleAccessPolicyEnum.ADMIN);
        map.put("GET /dashboard/activity/trend", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /operationLog/list/page", RoleAccessPolicyEnum.ADMIN);
        map.put("POST /file/upload", RoleAccessPolicyEnum.LOGIN);
        map.put("POST /wx/mini/login", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /wx/mini/phone", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /wx/mini/bind", RoleAccessPolicyEnum.PUBLIC);
        map.put("GET /wx/mini/session", RoleAccessPolicyEnum.PUBLIC);
        map.put("POST /wx/mini/logout", RoleAccessPolicyEnum.BASIC);
        // endregion

        POLICIES = Collections.unmodifiableMap(map);
    }

    /**
     * 解析端点访问策略
     *
     * @param method HTTP 方法（如 POST/GET）
     * @param path   请求路径（context-path 之后的 servletPath，如 /user/login）
     * @return 访问策略；未登记返回 null（fail-closed）
     */
    public RoleAccessPolicyEnum resolve(String method, String path) {
        if (method == null || path == null) {
            return null;
        }
        String key = method.toUpperCase(Locale.ROOT) + " " + normalizePath(path);
        return POLICIES.get(key);
    }

    /**
     * 获取全部已登记端点键集合（不可变）
     *
     * @return 端点键集合
     */
    public Set<String> allKeys() {
        return POLICIES.keySet();
    }

    /**
     * 路径归一化：去尾部斜杠（根路径除外）
     */
    private static String normalizePath(String path) {
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }
}
