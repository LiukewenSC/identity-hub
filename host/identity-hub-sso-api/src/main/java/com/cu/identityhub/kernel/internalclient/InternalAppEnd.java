package com.cu.identityhub.kernel.internalclient;

import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.core.exception.CommonErrors;

/**
 * 内部应用登录端：管理端与用户端各是一个 OIDC 机密客户端，对应独立的会话 Cookie 与错误码。
 *
 * @author kewen
 * @since 2026-12-11
 */
public enum InternalAppEnd {

    /** 管理端。 */
    ADMIN(SystemApplicationConstant.ADMIN, "ih_admin_session", CommonErrors.ADMIN_SESSION_REQUIRED),

    /** 用户端门户。 */
    PORTAL(SystemApplicationConstant.PORTAL, "ih_portal_session", CommonErrors.PORTAL_SESSION_REQUIRED);

    /** 系统应用实例业务标识（同时为 OIDC client_id）。 */
    private final String instanceId;

    /** 端内会话 Cookie 名。 */
    private final String cookieName;

    /** 会话缺失/失效时的稳定错误定义。 */
    private final ErrorDefinition sessionRequiredError;

    InternalAppEnd(String instanceId, String cookieName, ErrorDefinition sessionRequiredError) {
        this.instanceId = instanceId;
        this.cookieName = cookieName;
        this.sessionRequiredError = sessionRequiredError;
    }

    /**
     * 返回系统应用实例业务标识。
     *
     * @return 实例业务标识
     */
    public String getInstanceId() {
        return instanceId;
    }

    /**
     * 返回会话 Cookie 名。
     *
     * @return Cookie 名
     */
    public String getCookieName() {
        return cookieName;
    }

    /**
     * 返回会话缺失错误定义。
     *
     * @return 错误定义
     */
    public ErrorDefinition getSessionRequiredError() {
        return sessionRequiredError;
    }
}
