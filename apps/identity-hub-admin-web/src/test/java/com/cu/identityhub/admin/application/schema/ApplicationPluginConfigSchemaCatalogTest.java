package com.cu.identityhub.admin.application.schema;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.DefaultApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.admin.pluginconfig.PluginConfigSchemaStatus;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证应用插件 schema 目录按插件 ClassLoader 加载 OAuth2/OIDC/SAML schema，
 * 并把缺失或非法 schema 标记为不可用而不抛异常。
 */
class ApplicationPluginConfigSchemaCatalogTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void loadsBuiltInOAuth2OidcAndSamlSchemas() {
        ApplicationPluginConfigSchemaCatalog catalog = new ApplicationPluginConfigSchemaCatalog(
                new DefaultApplicationPluginRegistry(List.of(
                        new TestApplicationPlugin("oauth2", "META-INF/application-plugin/oauth2/schema.json"),
                        new TestApplicationPlugin("oidc", "META-INF/application-plugin/oidc/schema.json"),
                        new TestApplicationPlugin("saml", "META-INF/application-plugin/saml/schema.json"))),
                objectMapper);

        assertThat(catalog.find("oauth2").status()).isEqualTo(PluginConfigSchemaStatus.OK);
        assertThat(catalog.find("oauth2").schema().fields())
                .extracting(field -> field.key())
                .contains("clientSecret", "redirectUris", "scopes");
        assertThat(catalog.find("oidc").status()).isEqualTo(PluginConfigSchemaStatus.OK);
        assertThat(catalog.find("oidc").schema().fields())
                .extracting(field -> field.key())
                .contains("clientSecret", "redirectUris", "postLogoutRedirectUris", "scopes");
        assertThat(catalog.find("saml").status()).isEqualTo(PluginConfigSchemaStatus.OK);
        assertThat(catalog.find("saml").schema().fields())
                .extracting(field -> field.key())
                .contains("acsUrl", "nameIdFormat", "nameIdAttribute", "signResponse", "sloUrl", "audience");
    }

    @Test
    void marksMissingAndInvalidSchemasWithoutThrowing() {
        ApplicationPluginConfigSchemaCatalog catalog = new ApplicationPluginConfigSchemaCatalog(
                new DefaultApplicationPluginRegistry(List.of(
                        new TestApplicationPlugin("missing", "schemas/missing.json"),
                        new TestApplicationPlugin("invalid", "schemas/invalid-schema.json"),
                        new TestApplicationPlugin("blank", ""))),
                objectMapper);

        assertThat(catalog.find("missing").status()).isEqualTo(PluginConfigSchemaStatus.MISSING);
        assertThat(catalog.find("invalid").status()).isEqualTo(PluginConfigSchemaStatus.INVALID);
        assertThat(catalog.find("blank").status()).isEqualTo(PluginConfigSchemaStatus.MISSING);
        assertThat(catalog.find("unknown").status()).isEqualTo(PluginConfigSchemaStatus.MISSING);
    }

    /** 只用于 schema 加载测试的轻量应用插件。 */
    private static final class TestApplicationPlugin implements ApplicationPlugin {

        private final String pluginId;
        private final String schemaLocation;

        private TestApplicationPlugin(String pluginId, String schemaLocation) {
            this.pluginId = pluginId;
            this.schemaLocation = schemaLocation;
        }

        @Override
        public String applicationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return pluginId;
        }

        @Override
        public String configSchemaLocation() {
            return schemaLocation;
        }

        @Override
        public ParsedAuthorizationRequest parseAuthorizationRequest(
                ApplicationPluginInstanceView application, Map<String, String> parameters) {
            throw new UnsupportedOperationException();
        }

        @Override
        public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
            throw new UnsupportedOperationException();
        }
    }
}
