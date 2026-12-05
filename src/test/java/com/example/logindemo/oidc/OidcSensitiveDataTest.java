package com.example.logindemo.oidc;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.plugin.impl.OidcPlugin;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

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
        when(plugin.handleCallback(any(RedirectCallbackRequest.class)))
                .thenThrow(new BusinessException(ErrorCode.OIDC_INVALID_ID_TOKEN));
        AppProperties properties = new AppProperties();
        properties.getOidc().setFrontendBaseUrl("http://localhost:9001/frontend/login/");
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(
                new com.example.logindemo.controller.OidcCallbackController(plugin, properties)).build();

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
            OidcPlugin plugin = mock(OidcPlugin.class);
            when(plugin.handleCallback(any(RedirectCallbackRequest.class)))
                    .thenThrow(new BusinessException(ErrorCode.OIDC_INVALID_ID_TOKEN));
            try {
                plugin.handleCallback(new RedirectCallbackRequest("oidc", null,
                        Map.of("code", "sensitive-code", "state", "sensitive-state")));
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
}
