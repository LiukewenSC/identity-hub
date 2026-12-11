package com.cu.identityhub.kernel.saml;

import com.cu.identityhub.plugin.authentication.saml.SamlPlugin;
import com.cu.identityhub.kernel.TestLoginStates;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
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

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @org.junit.jupiter.api.BeforeAll
    static void insertFixtureApplication() {
        TestLoginStates.insertFixtureApplication(
                org.springframework.jdbc.core.simple.JdbcClient.create(SCHEMA.dataSource()));
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SCHEMA::jdbcUrl);
        registry.add("spring.datasource.username", SCHEMA::username);
        registry.add("spring.datasource.password", SCHEMA::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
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
        LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(), request, response);
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        ListAuthResult sources = loginService.listFirstAuthns(context);

        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.authenticationPluginInstanceId()).isEqualTo("saml");
            assertThat(item.authenticationPluginId()).isEqualTo(SamlPlugin.SYSTEM_PLUGIN_SAML);
            assertThat(item.name()).isEqualTo("SAML Login");
            assertThat(item.authType()).isEqualTo("REDIRECT");
            assertThat(item.enabled()).isTrue();
        });

        String serialized = objectMapper.writeValueAsString(sources);
        assertThat(serialized).doesNotContain("idpCertificate", "auth_plugin_attributes", "idpSsoUrl");
    }
}
