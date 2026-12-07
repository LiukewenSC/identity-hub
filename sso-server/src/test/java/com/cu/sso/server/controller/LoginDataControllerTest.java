package com.cu.sso.server.controller;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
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
 * 验证登录页只读取默认应用的宿主信息，不再暴露协议侧 clientId。
 */
class LoginDataControllerTest {

    @Test
    void returnsDefaultApplicationNameWithoutClientId() throws Exception {
        ApplicationRegistry registry = mock(ApplicationRegistry.class);
        when(registry.findDefault()).thenReturn(Optional.of(
                new ApplicationPluginInstanceView("app", "demo_app", "oauth2", "Demo", "{}")));
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new LoginDataController(registry))
                .build();

        mockMvc.perform(get("/api/public/bff/v1.2/frontend/login_data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applicationPluginInstanceId").value("app"))
                .andExpect(jsonPath("$.data.applicationName").value("Demo"))
                .andExpect(jsonPath("$.data.clientId").doesNotExist());
    }

    @Test
    void returnsEmptyWhenDefaultApplicationMissing() throws Exception {
        ApplicationRegistry registry = mock(ApplicationRegistry.class);
        when(registry.findDefault()).thenReturn(Optional.empty());
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new LoginDataController(registry))
                .build();

        mockMvc.perform(get("/api/public/bff/v1.2/frontend/login_data"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applicationName").doesNotExist())
                .andExpect(jsonPath("$.data.clientId").doesNotExist());
    }
}
