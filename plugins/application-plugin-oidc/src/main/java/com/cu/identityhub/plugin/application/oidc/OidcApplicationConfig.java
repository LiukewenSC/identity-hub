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

    public OidcApplicationConfig(OAuth2ApplicationConfig oauth2Config) {
        this.oauth2Config = oauth2Config;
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

    /** 判断回调地址是否已登记。 */
    public boolean isRedirectUriRegistered(String redirectUri) {
        return oauth2Config.isRedirectUriRegistered(redirectUri);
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
