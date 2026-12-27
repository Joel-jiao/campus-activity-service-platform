package com.yupi.springbootinit.model.enums;

/**
 * 端点角色访问策略枚举
 * <p>
 * 由全局角色权限中间件按端点白名单（{@code RoleAccessPolicyRegistry}）解析后判定：
 * PUBLIC 匿名可达；BASIC 允许封禁用户（仅登录/退出等基础操作）；
 * LOGIN 允许 user/host/admin；HOST 允许 host/admin；ADMIN 仅允许 admin。
 *
 * @author campus-activity-service-platform
 */
public enum RoleAccessPolicyEnum {

    PUBLIC("公开访问"),
    BASIC("登录基础操作"),
    LOGIN("登录用户"),
    HOST("活动发起人或管理员"),
    ADMIN("管理员");

    private final String text;

    RoleAccessPolicyEnum(String text) {
        this.text = text;
    }

    /**
     * 是否要求已登录（PUBLIC 之外均要求登录）
     *
     * @return 是否要求登录
     */
    public boolean requiresLogin() {
        return this != PUBLIC;
    }

    /**
     * 判断指定角色是否允许访问该策略端点
     *
     * @param role 已登录用户角色（不可为 null）
     * @return 是否允许
     */
    public boolean allows(UserRoleEnum role) {
        if (role == null) {
            return false;
        }
        switch (this) {
            case PUBLIC:
                return true;
            case BASIC:
                // 允许任意已登录角色（含 ban，仅登录/退出等基础操作）
                return true;
            case LOGIN:
                return role == UserRoleEnum.USER || role == UserRoleEnum.HOST || role == UserRoleEnum.ADMIN;
            case HOST:
                return role == UserRoleEnum.HOST || role == UserRoleEnum.ADMIN;
            case ADMIN:
                return role == UserRoleEnum.ADMIN;
            default:
                return false;
        }
    }

    public String getText() {
        return text;
    }
}
