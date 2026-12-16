package com.cu.identityhub.plugin.application.core;

import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 应用插件注册表与契约模型的纯 Java 测试。
 */
class DefaultApplicationPluginRegistryTest {

    @Test
    void indexesPluginsByApplicationPluginId() {
        ApplicationPlugin oauth2 = plugin("oauth2");
        ApplicationPlugin oidc = plugin("oidc");
        DefaultApplicationPluginRegistry registry = new DefaultApplicationPluginRegistry(List.of(oauth2, oidc));

        assertSame(oauth2, registry.findByApplicationPluginId("oauth2").orElseThrow());
        assertSame(oidc, registry.findByApplicationPluginId("oidc").orElseThrow());
        assertEquals(2, registry.getAllPlugins().size());
    }

    @Test
    void defaultIconLocationFollowsPluginIdConvention() {
        assertEquals(
                "META-INF/application-plugin/oidc/default-icon.png",
                plugin("oidc").defaultIconLocation());
    }

    @Test
    void defaultIconLocationCanBeOverridden() {
        ApplicationPlugin custom = new ApplicationPlugin() {
            @Override
            public String applicationPluginId() {
                return "custom";
            }

            @Override
            public String displayName() {
                return "Custom";
            }

            @Override
            public ParsedAuthorizationRequest parseAuthorizationRequest(
                    ApplicationPluginInstanceView application, Map<String, String> parameters) {
                return new ParsedAuthorizationRequest("/callback", "GET", List.of());
            }

            @Override
            public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
                return new CrossSiteRedirectDirective(null, null, List.of(), List.of());
            }

            @Override
            public String defaultIconLocation() {
                return "icons/custom.png";
            }
        };

        assertEquals("icons/custom.png", custom.defaultIconLocation());
    }

    @Test
    void returnsEmptyForUnknownOrBlankPluginId() {
        DefaultApplicationPluginRegistry registry = new DefaultApplicationPluginRegistry(List.of(plugin("oauth2")));

        assertTrue(registry.findByApplicationPluginId("saml").isEmpty());
        assertTrue(registry.findByApplicationPluginId(null).isEmpty());
        assertTrue(registry.findByApplicationPluginId(" ").isEmpty());
    }

    @Test
    void laterRegistrationOverridesSamePluginId() {
        ApplicationPlugin first = plugin("oauth2");
        ApplicationPlugin second = plugin("oauth2");
        DefaultApplicationPluginRegistry registry = new DefaultApplicationPluginRegistry(List.of(first));

        registry.register(second);

        assertSame(second, registry.findByApplicationPluginId("oauth2").orElseThrow());
        assertEquals(1, registry.getAllPlugins().size());
    }

    private ApplicationPlugin plugin(String pluginId) {
        return new ApplicationPlugin() {
            @Override
            public String applicationPluginId() {
                return pluginId;
            }

            @Override
            public String displayName() {
                return pluginId;
            }

            @Override
            public ParsedAuthorizationRequest parseAuthorizationRequest(
                    ApplicationPluginInstanceView application, Map<String, String> parameters) {
                return new ParsedAuthorizationRequest("/callback", "GET", List.of());
            }

            @Override
            public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
                return new CrossSiteRedirectDirective(null, null, List.of(), List.of());
            }

            @Override
            public Optional<ApplicationPluginInstanceView> resolveApplication(
                    com.cu.identityhub.plugin.application.core.host.ApplicationRegistry registry,
                    Map<String, String> parameters) {
                return Optional.empty();
            }
        };
    }
}
