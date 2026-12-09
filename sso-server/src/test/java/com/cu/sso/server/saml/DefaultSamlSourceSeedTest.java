package com.cu.sso.server.saml;

import com.cu.sso.server.TestLoginStates;
import com.cu.sso.server.login.domain.LoginStateContext;
import com.cu.sso.server.login.service.ListAuthResult;
import com.cu.sso.server.login.store.LoginStateStore;
import com.cu.sso.server.login.service.LoginInitResult;
import com.cu.sso.server.login.service.LoginService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证全新数据库的默认 SAML 种子会出现在公开认证源列表，且不泄露插件配置。
 */
@SpringBootTest
class DefaultSamlSourceSeedTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        Path database = Files.createTempFile("default-saml-seed", ".db");
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + database.toAbsolutePath());
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @Autowired
    LoginService loginService;
    @Autowired
    LoginStateStore loginStateStore;
    @Autowired
    ObjectMapper objectMapper;

    @Test
    void freshDatabaseListsDefaultSamlSourceWithoutAttributes() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(null, request, response);
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        ListAuthResult sources = loginService.listFirstAuthns(context);

        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.getAuthenticationPluginInstanceId()).isEqualTo("saml");
            assertThat(item.getAuthenticationPluginId()).isEqualTo("system_plugin_saml");
            assertThat(item.getName()).isEqualTo("SAML Login");
            assertThat(item.getAuthType()).isEqualTo("REDIRECT");
            assertThat(item.isEnabled()).isTrue();
        });

        String serialized = objectMapper.writeValueAsString(sources);
        assertThat(serialized).doesNotContain("idpCertificate", "auth_plugin_attributes", "idpSsoUrl");
    }
}
