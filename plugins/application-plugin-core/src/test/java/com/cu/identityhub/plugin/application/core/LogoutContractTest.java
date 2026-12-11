package com.cu.identityhub.plugin.application.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 登出契约模型与 SPI 默认行为测试。
 *
 * @author kewen
 * @since 2026-12-12
 */
class LogoutContractTest {

    @Test
    void sessionViewNormalizesHttpMethod() {
        assertEquals("GET", new LogoutSessionView(null, null, "http://localhost:9001", null, false).httpMethod());
        assertEquals("GET", new LogoutSessionView(null, null, "http://localhost:9001", " ", false).httpMethod());
        assertEquals("POST", new LogoutSessionView(7L, "SS_1", "http://localhost:9001", "post", true).httpMethod());
    }

    @Test
    void parsedLogoutRequestRequiresActionAndAllowsNoRedirect() {
        assertThrows(NullPointerException.class, () -> new ParsedLogoutRequest(null, null));

        ParsedLogoutRequest parsed = new ParsedLogoutRequest(LogoutAction.TERMINATE, null);
        assertEquals(LogoutAction.TERMINATE, parsed.action());
        assertNull(parsed.redirectAfterLogout());
    }

    @Test
    void parsedLogoutRequestCarriesRedirectDirective() {
        CrossSiteRedirectDirective directive = new CrossSiteRedirectDirective(
                "/", "GET", List.of(new KeyValue("state", "s1")), List.of());

        ParsedLogoutRequest parsed = new ParsedLogoutRequest(LogoutAction.TERMINATE, directive);

        assertEquals(directive, parsed.redirectAfterLogout());
    }

    @Test
    void defaultParseLogoutRequestReportsUnsupported() {
        ApplicationPlugin plugin = new ApplicationPlugin() {
            @Override
            public String applicationPluginId() {
                return "oauth2";
            }

            @Override
            public String displayName() {
                return "OAuth2";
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
        };

        ApplicationPluginException exception = assertThrows(ApplicationPluginException.class,
                () -> plugin.parseLogoutRequest(
                        registryReturningEmpty(),
                        Map.of(),
                        new LogoutSessionView(null, null, "http://localhost:9001", "GET", false)));

        assertEquals(ApplicationPluginErrorCode.UNSUPPORTED_LOGOUT, exception.getErrorCode());
        assertEquals("unsupported_logout", exception.getWireCode());
        assertTrue(exception.getMessage().contains("not supported"));
    }

    /** 返回恒为空的注册表替身：默认实现不应触达注册表，此替身仅满足签名。 */
    private ApplicationRegistry registryReturningEmpty() {
        return new ApplicationRegistry() {
            @Override
            public java.util.Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String id) {
                return java.util.Optional.empty();
            }

            @Override
            public java.util.Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(
                    String pluginId, String key) {
                return java.util.Optional.empty();
            }
        };
    }
}
