package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthType;
import com.cu.identityhub.plugin.authentication.core.model.SendVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.model.VerifyVerificationCodeRequest;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证注册表是纯 Java 实现：不依赖 Spring 容器即可索引与动态注册插件。
 *
 * @author kewen
 * @since 2026-12-06
 */
class DefaultPluginRegistryTest {

    @Test
    void indexesPluginsByIdWithoutSpring() {
        StubPlugin password = new StubPlugin("system_plugin_password", AuthType.INLINE);
        StubPlugin oidc = new StubPlugin("system_plugin_oidc", AuthType.REDIRECT);
        PluginRegistry registry = new DefaultPluginRegistry(List.of(password, oidc));

        assertEquals(Optional.of(password), registry.findByAuthenticationPluginId("system_plugin_password"));
        assertEquals(Optional.of(oidc), registry.findByAuthenticationPluginId("system_plugin_oidc"));
        assertEquals(2, registry.getAllPlugins().size());
    }

    @Test
    void indexesVerificationCodePluginsAsInline() {
        VerificationCodeStubPlugin email = new VerificationCodeStubPlugin("system_plugin_email_code");
        PluginRegistry registry = new DefaultPluginRegistry(List.of(email));

        AuthenticationPlugin found = registry.findByAuthenticationPluginId("system_plugin_email_code").orElseThrow();

        assertSame(email, found);
        assertEquals(AuthType.INLINE, found.authType());
    }

    @Test
    void defaultIconLocationFollowsPluginIdConvention() {
        AuthenticationPlugin plugin = new StubPlugin("system_plugin_oidc", AuthType.REDIRECT);

        assertEquals(
                "META-INF/authentication-plugin/system_plugin_oidc/default-icon.png",
                plugin.defaultIconLocation());
    }

    @Test
    void defaultIconLocationCanBeOverridden() {
        AuthenticationPlugin plugin = new AuthenticationPlugin() {
            @Override
            public String authenticationPluginId() {
                return "custom_plugin";
            }

            @Override
            public String displayName() {
                return "Custom";
            }

            @Override
            public AuthType authType() {
                return AuthType.INLINE;
            }

            @Override
            public String buildAuthUrl(
                    AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
                return "/custom/" + traceId;
            }

            @Override
            public String defaultIconLocation() {
                return "icons/custom.png";
            }
        };

        assertEquals("icons/custom.png", plugin.defaultIconLocation());
    }

    @Test
    void dynamicRegistrationOverridesSamePluginId() {
        PluginRegistry registry = new DefaultPluginRegistry(
                List.of(new StubPlugin("system_plugin_oidc", AuthType.REDIRECT)));
        StubPlugin replacement = new StubPlugin("system_plugin_oidc", AuthType.REDIRECT);

        registry.register(replacement);

        assertEquals(1, registry.getAllPlugins().size());
        assertSame(replacement, registry.findByAuthenticationPluginId("system_plugin_oidc").orElseThrow());
    }

    /** 最小验证码插件实现，用于验证默认 INLINE 类型与注册行为。 */
    private static final class VerificationCodeStubPlugin implements VerificationCodeAuthenticationPlugin {

        private final String pluginId;

        private VerificationCodeStubPlugin(String pluginId) {
            this.pluginId = pluginId;
        }

        @Override
        public String authenticationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return pluginId;
        }

        @Override
        public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
            return "/verification-code/" + traceId;
        }

        @Override
        public int sendCode(SendVerificationCodeRequest request, AuthTraceView trace) {
            return 60;
        }

        @Override
        public AuthResult verifyCode(VerifyVerificationCodeRequest request, AuthTraceView trace) {
            return AuthResult.success("admin", 1L, "E0001", "Administrator");
        }
    }

    /** 最小插件实现，用于验证注册行为本身。 */
    private static final class StubPlugin implements AuthenticationPlugin {

        private final String pluginId;
        private final AuthType authType;

        private StubPlugin(String pluginId, AuthType authType) {
            this.pluginId = pluginId;
            this.authType = authType;
        }

        @Override
        public String authenticationPluginId() {
            return pluginId;
        }

        @Override
        public String displayName() {
            return pluginId;
        }

        @Override
        public AuthType authType() {
            return authType;
        }

        @Override
        public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
            return "/stub/" + traceId;
        }
    }
}
