package com.cu.identityhub.plugin.authentication.core.model;

import java.util.Objects;

/**
 * 认证插件返回给宿主的成功认证结果：只承载插件的答案（本地账号引用与协议主体），
 * 不携带 traceId/loginStateId 等宿主上下文（由宿主自行持有并传递）。
 * 失败由 {@link com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException} 表达。
 *
 * @param principal       认证成功的本地账号引用
 * @param externalSubject 协议主体：OIDC 的 sub、SAML 的 NameID、验证码的目标地址；由宿主写入认证轨迹的开放标识列，可空
 * @author kewen
 * @since 2026-09-25
 */
public record AuthResult(AuthenticatedPrincipal principal, String externalSubject) {

    public AuthResult {
        Objects.requireNonNull(principal, "principal is required");
    }

    /**
     * 构造认证成功结果。
     *
     * @param principal       本地账号引用
     * @param externalSubject 协议主体，可空
     * @return 认证成功结果
     */
    public static AuthResult success(AuthenticatedPrincipal principal, String externalSubject) {
        return new AuthResult(principal, externalSubject);
    }

    /**
     * 构造认证成功结果（无协议主体）。
     *
     * @param principal 本地账号引用
     * @return 认证成功结果
     */
    public static AuthResult success(AuthenticatedPrincipal principal) {
        return new AuthResult(principal, null);
    }

    /**
     * 构造认证成功结果。
     *
     * @param username    用户名
     * @param userId      用户数字 ID
     * @param employeeNo  工号
     * @param displayName 显示名
     * @return 认证成功结果
     */
    public static AuthResult success(String username, long userId, String employeeNo, String displayName) {
        return new AuthResult(new AuthenticatedPrincipal(userId, employeeNo, username, displayName), null);
    }

    /**
     * 构造带协议主体的认证成功结果。
     *
     * @param username        用户名
     * @param userId          用户数字 ID
     * @param employeeNo      工号
     * @param displayName     显示名
     * @param externalSubject 协议主体
     * @return 认证成功结果
     */
    public static AuthResult success(String username, long userId, String employeeNo, String displayName,
                                     String externalSubject) {
        return new AuthResult(new AuthenticatedPrincipal(userId, employeeNo, username, displayName),
                externalSubject);
    }
}
