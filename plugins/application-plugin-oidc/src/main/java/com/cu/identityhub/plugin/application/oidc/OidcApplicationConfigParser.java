package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;

/**
 * OIDC 应用配置解析器：复用 OAuth2 的 attributes 解析，
 * 保证 clientSecret、redirectUris 与 scopes 的语义一致。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcApplicationConfigParser {

    /** OAuth2 配置解析器。 */
    private final OAuth2ApplicationConfigParser oauth2ConfigParser;

    public OidcApplicationConfigParser(OAuth2ApplicationConfigParser oauth2ConfigParser) {
        this.oauth2ConfigParser = oauth2ConfigParser;
    }

    /** 解析 OIDC 应用配置，复用 OAuth2 的 clientSecret/redirectUris/scopes 语义。 */
    public OidcApplicationConfig parse(ApplicationPluginInstanceView application) {
        return new OidcApplicationConfig(oauth2ConfigParser.parse(application));
    }
}
