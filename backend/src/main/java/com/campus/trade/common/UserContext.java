package com.campus.trade.common;

/**
 * 当前登录用户上下文（由 AuthInterceptor 写入，请求结束清理）
 */
public class UserContext {

    private static final ThreadLocal<Long> UID = new ThreadLocal<>();
    private static final ThreadLocal<Integer> ROLE = new ThreadLocal<>();

    public static void set(Long userId, Integer role) {
        UID.set(userId);
        ROLE.set(role);
    }

    public static Long uid() {
        return UID.get();
    }

    public static Integer role() {
        return ROLE.get();
    }

    /** 必须登录，否则抛 401 */
    public static Long requireUid() {
        Long id = UID.get();
        if (id == null) {
            throw new BizException(40101, "请先登录");
        }
        return id;
    }

    public static void requireAdmin() {
        Integer r = ROLE.get();
        if (r == null || r != 9) {
            throw BizException.forbidden("需要管理员权限");
        }
    }

    public static void clear() {
        UID.remove();
        ROLE.remove();
    }
}
