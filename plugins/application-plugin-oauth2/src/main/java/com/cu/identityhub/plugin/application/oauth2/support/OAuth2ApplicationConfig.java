package com.cu.identityhub.plugin.application.oauth2.support;

import java.util.List;

/**
 * OAuth2/OIDC 应用的插件私有配置视图。配置来自
 * application_plugin_attributes，宿主不解析这些字段。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class OAuth2ApplicationConfig {

    /** 客户端密钥。 */
    private final String clientSecret;

    /** 已登记的回调地址。 */
    private final List<String> redirectUris;

    /** 允许的 scope。 */
    private final List<String> scopes;

    public OAuth2ApplicationConfig(String clientSecret, List<String> redirectUris, List<String> scopes) {
        this.clientSecret = clientSecret;
        this.redirectUris = redirectUris == null ? List.of() : List.copyOf(redirectUris);
        this.scopes = scopes == null ? List.of() : List.copyOf(scopes);
    }

    /** 返回客户端密钥。 */
    public String getClientSecret() {
        return clientSecret;
    }

    /** 返回已登记的回调地址。 */
    public List<String> getRedirectUris() {
        return redirectUris;
    }

    /** 返回允许的 scope。 */
    public List<String> getScopes() {
        return scopes;
    }

    /** 回调地址是否已登记；当前按精确字符串匹配。 */
    public boolean isRedirectUriRegistered(String redirectUri) {
        return redirectUri != null && redirectUris.contains(redirectUri);
    }

    /** 返回空格分隔的 scope 字符串。 */
    public String scopeString() {
        return String.join(" ", scopes);
    }
}
