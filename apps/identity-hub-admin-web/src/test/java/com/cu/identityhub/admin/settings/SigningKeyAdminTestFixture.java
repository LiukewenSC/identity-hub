package com.cu.identityhub.admin.settings;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.signing.ApplicationPluginSigningKeyManager;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyDescriptor;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyException;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyPluginDescriptor;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyStatus;
import com.cu.identityhub.admin.settings.dto.SigningKeyPluginResp;
import java.util.List;
import java.util.Optional;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 签名密钥管理测试夹具：用内存假实现替代 OIDC/SAML 插件，避免依赖真实密钥材料。
 *
 * @author kewen
 * @since 2026-12-10
 */
final class SigningKeyAdminTestFixture {

    private SigningKeyAdminTestFixture() {
    }

    static final class FakeKeyManager implements ApplicationPluginSigningKeyManager {

        private final SigningKeyPluginDescriptor pluginDescriptor = new SigningKeyPluginDescriptor(
                "oidc", "global", "OIDC id_token 签名", "RS256", "/application/oidc/jwks");

        private SigningKeyException failure;

        void failWith(SigningKeyException failure) {
            this.failure = failure;
        }

        @Override
        public String pluginId() {
            return "oidc";
        }

        @Override
        public SigningKeyPluginDescriptor pluginDescriptor() {
            return pluginDescriptor;
        }

        @Override
        public List<SigningKeyDescriptor> listKeys() {
            return List.of(
                    descriptor("active", SigningKeyStatus.ACTIVE, null),
                    descriptor("next", SigningKeyStatus.NEXT, null));
        }

        @Override
        public SigningKeyDescriptor rotate() {
            failIfNeeded();
            return descriptor("rotated", SigningKeyStatus.NEXT, null);
        }

        @Override
        public SigningKeyDescriptor activate(String keyId) {
            failIfNeeded();
            return descriptor(keyId, SigningKeyStatus.ACTIVE, null);
        }

        @Override
        public SigningKeyDescriptor disable(String keyId) {
            failIfNeeded();
            return descriptor(keyId, SigningKeyStatus.DISABLED, "MANUAL");
        }

        @Override
        public SigningKeyDescriptor destroy(String keyId) {
            failIfNeeded();
            return descriptor(keyId, SigningKeyStatus.DESTROYED, "MANUAL");
        }

        @Override
        public SigningKeyDescriptor emergencyRotate(String reason) {
            failIfNeeded();
            return descriptor("emergency", SigningKeyStatus.ACTIVE, reason);
        }

        private void failIfNeeded() {
            if (failure != null) {
                throw failure;
            }
        }

        private SigningKeyDescriptor descriptor(String keyId, SigningKeyStatus status, String reason) {
            return new SigningKeyDescriptor("oidc", keyId, status,
                    "RS256", "2026-12-01T00:00:00Z",
                    status == SigningKeyStatus.ACTIVE ? "2026-12-01T00:00:00Z" : null,
                    status == SigningKeyStatus.RETIRED ? "2026-12-09T00:00:00Z" : null,
                    status == SigningKeyStatus.DISABLED ? "2026-12-09T00:00:00Z" : null,
                    reason, null, "public-" + keyId, "JWK", "/application/oidc/jwks");
        }
    }

    static ApplicationPluginRegistry registry() {
        ApplicationPlugin plugin = mock(ApplicationPlugin.class);
        when(plugin.applicationPluginId()).thenReturn("oidc");
        when(plugin.displayName()).thenReturn("OpenID Connect");
        return new ApplicationPluginRegistry() {
            @Override
            public Optional<ApplicationPlugin> findByApplicationPluginId(String pluginId) {
                return "oidc".equals(pluginId) ? Optional.of(plugin) : Optional.empty();
            }

            @Override
            public List<ApplicationPlugin> getAllPlugins() {
                return List.of(plugin);
            }

            @Override
            public void register(ApplicationPlugin ignored) {
            }
        };
    }

    static SigningKeyAdminService service(FakeKeyManager manager) {
        return new SigningKeyAdminService(List.of(manager), registry());
    }

    static MockMvc mvc(SigningKeyAdminService service) {
        return MockMvcBuilders.standaloneSetup(new SigningKeyAdminController(service))
                .setControllerAdvice(new com.cu.identityhub.kernel.web.error.GlobalExceptionHandler())
                .build();
    }

    static SigningKeyPluginResp firstPlugin(List<SigningKeyPluginResp> views) {
        return views.get(0);
    }
}
