package com.cu.sso.server.authentication.api;

import com.cu.sso.server.authentication.api.AuthenticateController;

import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.server.authentication.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.authentication.service.AuthenticationCompletionService;
import com.cu.sso.server.authentication.store.AuthTraceStore;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证旧 Mock OIDC 回调接口已不可用。
 *
 * @author kewen
 * @since 2026-12-05
 */
class MockOidcRemovalTest {

    @Test
    void legacyMockCallbackIsNoLongerMapped() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new AuthenticateController(
                mock(PluginRegistry.class), mock(AuthenticationPluginInstanceRepository.class),
                new AuthenticationCompletionService(mock(AuthTraceStore.class)))).build();

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/mock_oidc/mock_oidc_login")
                        .contentType("application/json")
                        .content("{\"username\":\"admin\",\"traceId\":\"trace-1\"}"))
                .andExpect(status().isNotFound());
    }
}
