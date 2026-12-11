package com.cu.identityhub.host.application.domain;

/**
 * 内部系统应用实例标识：管理端与用户端作为 OIDC 应用实例登录，实例被停用或删除将导致两端无法进入，故受保护且不出现在门户应用列表中。
 *
 * @author kewen
 * @since 2026-12-11
 */
public final class SystemApplicationConstant {

    /** 管理端系统应用实例业务标识，同时也是其 OIDC `client_id`。 */
    public static final String ADMIN = "identity-hub-admin";

    /** 用户端系统应用实例业务标识，同时也是其 OIDC `client_id`。 */
    public static final String PORTAL = "identity-hub-portal";

    /** 内置系统管理员角色 code（种子默认准入行引用的角色，仅作种子语义说明，判定以准入行集合为准）。 */
    public static final String PLATFORM_ADMIN_ROLE_CODE = "platform-admin";

    /** 内置权限系统 code（种子固定，承载 identity-hub 自身管理端授权）。 */
    public static final String BUILTIN_PERMISSION_SYSTEM_CODE = "identity-hub";

    private SystemApplicationConstant() {
    }

    /**
     * 判断给定实例业务标识是否为受保护的系统应用。
     *
     * @param applicationPluginInstanceId 实例业务标识
     * @return 是系统应用时返回 true
     */
    public static boolean isSystem(String applicationPluginInstanceId) {
        return ADMIN.equals(applicationPluginInstanceId) || PORTAL.equals(applicationPluginInstanceId);
    }
}
