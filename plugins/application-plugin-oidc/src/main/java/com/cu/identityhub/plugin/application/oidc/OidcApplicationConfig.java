package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfig;
import java.util.List;

/**
 * OIDC 应用配置：在 OAuth2 客户端配置之上增加 OIDC 必需能力。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class OidcApplicationConfig {

    /** 复用的 OAuth2 客户端配置。 */
    private final OAuth2ApplicationConfig oauth2Config;

    /** 已登记的登出后回跳地址；RP-initiated 登出只允许跳到此处登记的值（防开放重定向）。 */
    private final List<String> postLogoutRedirectUris;

    public OidcApplicationConfig(OAuth2ApplicationConfig oauth2Config, List<String> postLogoutRedirectUris) {
        this.oauth2Config = oauth2Config;
        this.postLogoutRedirectUris = postLogoutRedirectUris == null ? List.of() : List.copyOf(postLogoutRedirectUris);
    }

    /** 返回客户端密钥。 */
    public String getClientSecret() {
        return oauth2Config.getClientSecret();
    }

    /** 返回已登记的回调地址。 */
    public List<String> getRedirectUris() {
        return oauth2Config.getRedirectUris();
    }

    /** 返回允许的 scope。 */
    public List<String> getScopes() {
        return oauth2Config.getScopes();
    }

    /** 返回登记的 SP 登录入口 URL；未登记时返回 null（与共享 OAuth2 配置同一登记值）。 */
    public String getSignInUrl() {
        return oauth2Config.getSignInUrl();
    }

    /** 判断回调地址是否已登记。 */
    public boolean isRedirectUriRegistered(String redirectUri) {
        return oauth2Config.isRedirectUriRegistered(redirectUri);
    }

    /** 返回已登记的登出后回跳地址。 */
    public List<String> getPostLogoutRedirectUris() {
        return postLogoutRedirectUris;
    }

    /** 判断登出回跳地址是否已登记（精确匹配，与授权回调登记同一口径）。 */
    public boolean isPostLogoutRedirectUriRegistered(String redirectUri) {
        return redirectUri != null && postLogoutRedirectUris.contains(redirectUri);
    }

    /** 判断 scope 字符串是否包含 openid。 */
    public static boolean containsOpenId(String scope) {
        if (scope == null) {
            return false;
        }
        for (String value : scope.split("\\s+")) {
            if ("openid".equals(value)) {
                return true;
            }
        }
        return false;
    }
}
