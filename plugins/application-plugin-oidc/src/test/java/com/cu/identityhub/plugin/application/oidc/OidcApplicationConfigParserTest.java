package com.cu.identityhub.plugin.application.oidc;

import static org.assertj.core.api.Assertions.assertThat;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/**
 * 验证 OIDC 配置解析对登出回跳登记字段的缺失、空值与合法列表处理。
 *
 * @author kewen
 * @since 2026-12-12
 */
class OidcApplicationConfigParserTest {

    /** 被测解析器。 */
    private final OidcApplicationConfigParser parser =
            new OidcApplicationConfigParser(new OAuth2ApplicationConfigParser(new ObjectMapper()), new ObjectMapper());

    /** 构造带给定 attributes 的应用视图。 */
    private ApplicationPluginInstanceView application(String attributes) {
        return new ApplicationPluginInstanceView("app_oidc", "client1", "oidc", "OIDC App", attributes);
    }

    @Test
    void missingPostLogoutRedirectUrisParsesAsEmpty() {
        OidcApplicationConfig config = parser.parse(application(
                "{\"clientSecret\":\"s\",\"redirectUris\":[\"/cb\"],\"scopes\":[\"openid\"]}"));

        assertThat(config.getPostLogoutRedirectUris()).isEmpty();
        assertThat(config.isPostLogoutRedirectUriRegistered("/bye")).isFalse();
    }

    @Test
    void emptyPostLogoutRedirectUrisParsesAsEmpty() {
        OidcApplicationConfig config = parser.parse(application(
                "{\"clientSecret\":\"s\",\"redirectUris\":[\"/cb\"],"
                        + "\"postLogoutRedirectUris\":[],\"scopes\":[\"openid\"]}"));

        assertThat(config.getPostLogoutRedirectUris()).isEmpty();
    }

    @Test
    void registeredPostLogoutRedirectUrisAreKeptAndBlankFiltered() {
        OidcApplicationConfig config = parser.parse(application(
                "{\"clientSecret\":\"s\",\"redirectUris\":[\"/cb\"],"
                        + "\"postLogoutRedirectUris\":[\"/bye\",\" \",\"/out\"],\"scopes\":[\"openid\"]}"));

        assertThat(config.getPostLogoutRedirectUris()).containsExactly("/bye", "/out");
        assertThat(config.isPostLogoutRedirectUriRegistered("/bye")).isTrue();
        assertThat(config.isPostLogoutRedirectUriRegistered("/evil")).isFalse();
        assertThat(config.isPostLogoutRedirectUriRegistered(null)).isFalse();
    }
}
