package com.cu.identityhub.plugin.authentication.oidc;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证插件认证失败时不把协议材料写进应用日志。
 *
 * @author kewen
 * @since 2026-12-06
 */
class OidcPluginSensitiveDataTest {

    @Test
    void pluginFailureDoesNotWriteSensitiveValuesToLogs() {
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        try {
            OidcAuthContextStore contextStore = mock(OidcAuthContextStore.class);
            when(contextStore.findByState("sensitive-state")).thenReturn(java.util.Optional.empty());
            OidcPlugin plugin = new OidcPlugin(contextStore,
                    mock(OidcProtocolContextService.class), mock(OidcAuthorizationUrlBuilder.class),
                    mock(OidcTokenClient.class), mock(OidcIdTokenValidator.class),
                    mock(ExternalIdentityResolver.class));
            plugin.initialize(new PluginBootstrap(null, 3600, Map.of()));

            try {
                plugin.evaluateCallback(new RedirectCallbackRequest(instanceView(),
                        Map.of("code", "sensitive-code", "state", "sensitive-state"),
                        Map.of("oidc_state", "sensitive-state")), traceView());
            } catch (AuthenticationException ignored) {
                // 预期失败，仅检查日志不泄露协议材料。
            }

            String logs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("\n", (left, right) -> left + right);
            assertThat(logs).doesNotContain(
                    "sensitive-code", "sensitive-state", "id-token", "client-secret", "code-verifier");
            assertThat(plugin.authenticationPluginId()).isEqualTo(OidcPlugin.SYSTEM_PLUGIN_OIDC);
        } finally {
            root.detachAppender(appender);
            appender.stop();
        }
    }

    private AuthTraceView traceView() {
        return new AuthTraceView("trace-1", "login-1", "oidc",
                null, 0L, 4102444800L);
    }

    private AuthenticationPluginInstanceView instanceView() {
        return new AuthenticationPluginInstanceView("oidc", OidcPlugin.SYSTEM_PLUGIN_OIDC, "OIDC Login",
                "{\"issuer\":\"http://localhost:9010\",\"clientId\":\"login-plugins-demo\","
                        + "\"clientSecret\":\"sensitive-client-secret\","
                        + "\"redirectUri\":\"http://localhost:9001/callback\"}");
    }
}
