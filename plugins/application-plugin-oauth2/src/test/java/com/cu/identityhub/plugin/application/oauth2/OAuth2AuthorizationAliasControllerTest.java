package com.cu.identityhub.plugin.application.oauth2;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证旧 /oauth/authorize 兼容跳转保留 query。
 */
class OAuth2AuthorizationAliasControllerTest {

    @Test
    void forwardsToGenericAuthorizeWithQuery() throws Exception {
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new OAuth2AuthorizationAliasController())
                .build();

        mockMvc.perform(get("/oauth/authorize?client_id=demo_app&response_type=code"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/application/oauth2/authorize?client_id=demo_app&response_type=code"));
    }
}
