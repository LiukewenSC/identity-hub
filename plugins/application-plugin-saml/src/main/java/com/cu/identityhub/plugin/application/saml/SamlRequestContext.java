package com.cu.identityhub.plugin.application.saml;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * 当前 HTTP 请求的 SAML 端点地址解析：metadata 与 SSO 地址都从请求 base URL 派生，
 * 保证与外部 SP 配置的 issuer/endpoint 精确匹配。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SamlRequestContext {

    /** IdP metadata 路径。 */
    public static final String METADATA_PATH = "/application/saml/metadata";

    /** SAML 授权入口路径。 */
    public static final String AUTHORIZE_PATH = "/application/saml/authorize";

    /** SAML 登出入口路径（宿主统一入口的 SAML 实例，与授权入口同族）。 */
    public static final String LOGOUT_PATH = "/application/saml/logout";

    private SamlRequestContext() {
    }

    /**
     * 返回当前请求的 base URL；没有 HTTP 请求上下文时返回 null。
     *
     * @return 例如 {@code http://localhost:9001}，或 null
     */
    public static String currentBaseUrl() {
        try {
            return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        } catch (IllegalStateException e) {
            return null;
        }
    }

    /**
     * 返回当前请求下的 IdP metadata 地址。
     *
     * @return metadata URL；没有请求上下文时返回 null
     */
    public static String currentMetadataUrl() {
        String baseUrl = currentBaseUrl();
        return baseUrl == null ? null : baseUrl + METADATA_PATH;
    }

    /**
     * 返回当前请求下的 SAML SSO 地址。
     *
     * @return SSO URL；没有请求上下文时返回 null
     */
    public static String currentSsoUrl() {
        String baseUrl = currentBaseUrl();
        return baseUrl == null ? null : baseUrl + AUTHORIZE_PATH;
    }

    /**
     * 返回当前请求下的 SAML 单点登出地址；没有请求上下文时返回 null。
     *
     * @return SSO 登出地址，例如 {@code http://localhost:9001/application/saml/logout}，或 null
     */
    public static String currentSloUrl() {
        String baseUrl = currentBaseUrl();
        return baseUrl == null ? null : baseUrl + LOGOUT_PATH;
    }
}
