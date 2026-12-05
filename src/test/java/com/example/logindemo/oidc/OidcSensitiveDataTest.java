package com.example.logindemo.oidc;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.plugin.PluginRegistry;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.plugin.impl.OidcPlugin;
import com.example.logindemo.controller.RedirectCallbackController;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.EnterpriseAuthRepository;
import com.example.logindemo.repository.OidcAuthContextRepository;
import com.example.logindemo.service.impl.LocalUserResolver;
import com.example.logindemo.service.impl.OidcProtocolContextService;
import com.example.logindemo.service.impl.OidcTraceService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 OIDC 失败响应与日志不泄露协议敏感材料。
 *
 * @author kewen
 * @since 2026-12-05
 */
class OidcSensitiveDataTest {

    @Test
    void callbackFailureDoesNotLeakProtocolMaterials() throws Exception {
        OidcPlugin plugin = mock(OidcPlugin.class);
        when(plugin.callbackCookieName()).thenReturn("oidc_state");
        when(plugin.handleCallback(any(RedirectCallbackRequest.class)))
                .thenThrow(new BusinessException(ErrorCode.OIDC_INVALID_ID_TOKEN));
        EnterpriseAuthRepository enterpriseAuthRepository = mock(EnterpriseAuthRepository.class);
        PluginRegistry pluginRegistry = mock(PluginRegistry.class);
        EnterpriseAuth auth = enterpriseAuth();
        when(enterpriseAuthRepository.findByEnterpriseAuthId("oidc")).thenReturn(Optional.of(auth));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_oidc")).thenReturn(Optional.of(plugin));
        AppProperties properties = new AppProperties();
        properties.setFrontendBaseUrl("http://localhost:9001/frontend/login/");
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new RedirectCallbackController(enterpriseAuthRepository, pluginRegistry, properties)).build();

        String location = mockMvc.perform(get("/api/bff/v2.0/public/authenticate/oidc/callback")
                        .cookie(new Cookie("oidc_state", "sensitive-state"))
                        .param("code", "sensitive-code")
                        .param("state", "sensitive-state"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getHeader("Location");

        assertThat(location).contains("error=OIDC_INVALID_ID_TOKEN")
                .doesNotContain("sensitive-code", "sensitive-state", "id-token", "client-secret");
    }

    @Test
    void pluginFailureDoesNotWriteSensitiveValuesToLogs() {
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        try {
            AppProperties properties = new AppProperties();
            OidcPlugin plugin = new OidcPlugin(properties, mock(AuthTraceRepository.class),
                    mock(OidcAuthContextRepository.class), mock(OidcProtocolContextService.class),
                    mock(OidcAuthorizationUrlBuilder.class), mock(OidcTokenClient.class),
                    mock(OidcIdTokenValidator.class), mock(LocalUserResolver.class), mock(OidcTraceService.class));
            try {
                plugin.handleCallback(new RedirectCallbackRequest(enterpriseAuth(), null,
                        Map.of("code", "sensitive-code", "state", "sensitive-state"),
                        Map.of("oidc_state", "sensitive-state")));
            } catch (BusinessException ignored) {
                // 预期失败，仅检查日志不泄露协议材料。
            }
            String logs = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .reduce("\n", (left, right) -> left + right);
            assertThat(logs).doesNotContain(
                    "sensitive-code", "sensitive-state", "id-token", "client-secret", "code-verifier");
        } finally {
            root.detachAppender(appender);
            appender.stop();
        }
    }

    private static EnterpriseAuth enterpriseAuth() {
        EnterpriseAuth auth = new EnterpriseAuth();
        auth.setEnterpriseAuthUuid("auth_uuid_oidc");
        auth.setEnterpriseAuthId("oidc");
        auth.setAuthenticationPluginId("system_plugin_oidc");
        auth.setName("OIDC Login");
        auth.setSecurityLevel(5);
        auth.setEnabled(true);
        auth.setDisplayOrder(2);
        auth.setUserFieldMapping("username");
        auth.setAuthPluginAttributes("""
                {
                  "issuer":"http://localhost:9010",
                  "clientId":"login-plugins-demo",
                  "clientSecret":"sensitive-client-secret",
                  "redirectUri":"http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback"
                }
                """);
        return auth;
    }
}
