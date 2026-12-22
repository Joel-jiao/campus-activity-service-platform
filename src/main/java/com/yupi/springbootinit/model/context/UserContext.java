package com.yupi.springbootinit.model.context;

/**
 * 当前请求的用户上下文（线程维度）
 * <p>
 * 由 {@link com.yupi.springbootinit.aop.LoginTokenInterceptor} 在请求进入时写入、
 * 在 afterCompletion 中强制清理，避免线程复用导致串号。
 *
 * @author campus-activity-service-platform
 */
public class UserContext {

    private static final ThreadLocal<Long> USER_ID_HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(Long userId) {
        USER_ID_HOLDER.set(userId);
    }

    /**
     * @return 当前请求的用户 id；token 通道未命中时返回 null
     */
    public static Long getUserId() {
        return USER_ID_HOLDER.get();
    }

    /**
     * 必须调用：请求结束后清理，防止线程池复用造成身份串号
     */
    public static void clear() {
        USER_ID_HOLDER.remove();
    }
}
