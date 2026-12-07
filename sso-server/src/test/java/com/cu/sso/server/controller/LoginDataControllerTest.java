package com.cu.sso.server.controller;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationInstanceView;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证登录页客户端信息来自默认应用，而不是硬编码 demo_app。
 */
class LoginDataControllerTest {

    @Test
    void returnsDefaultApplicationKey() throws Exception {
        ApplicationRegistry registry = mock(ApplicationRegistry.class);
        when(registry.findDefault()).thenReturn(Optional.of(
                new ApplicationInstanceView("app", "Demo", "oauth2", "demo_app", "{}")));
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new LoginDataController(registry))
                .build();

        mockMvc.perform(get("/api/public/bff/v1.2/frontend/login_data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clientId").value("demo_app"));
    }

    @Test
    void returnsNullWhenDefaultApplicationMissing() throws Exception {
        ApplicationRegistry registry = mock(ApplicationRegistry.class);
        when(registry.findDefault()).thenReturn(Optional.empty());
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new LoginDataController(registry))
                .build();

        mockMvc.perform(get("/api/public/bff/v1.2/frontend/login_data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clientId").doesNotExist());
    }
}
