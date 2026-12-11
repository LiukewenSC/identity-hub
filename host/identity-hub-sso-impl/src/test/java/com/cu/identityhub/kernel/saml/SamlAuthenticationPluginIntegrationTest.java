package com.cu.identityhub.kernel.saml;

import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.saml.SamlPlugin;
import com.cu.identityhub.kernel.login.api.dto.FetchResultResp;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.TestLoginStates;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.plugin.authentication.saml.SamlAuthContext;
import com.cu.identityhub.plugin.authentication.saml.SamlAuthContextStore;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.authentication.service.AuthenticationCompletionService;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;

/**
 * 验证 SAML 插件在宿主中的完整 SP 发起流程：真实签名断言、轨迹回填、
 * finish_first_auth 与 fetch_result。
 */
@SpringBootTest
class SamlAuthenticationPluginIntegrationTest {

    private static final String SAML_PLUGIN_ID = SamlPlugin.SYSTEM_PLUGIN_SAML;
    private static final String IDP_ENTITY_ID = "idp-integration-test";
    private static final String SP_ENTITY_ID = "identity-hub-sp";
    private static final String ACS_URL =
            "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback";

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
    AuthenticationPluginInstanceRepository instanceRepository;
    @Autowired
    AuthTraceStore authTraceStore;
    @Autowired
    AuthenticationCompletionService completionService;
    @Autowired
    SamlPlugin samlPlugin;
    @Autowired
    SamlAuthContextStore samlAuthContextStore;
    @Autowired
    JdbcClient jdbcClient;

    private SamlTestResponseFactory.TestIdentity idp;

    @org.junit.jupiter.api.BeforeEach
    void setUpSamlInstance() throws Exception {
        idp = SamlTestResponseFactory.identity("idp-integration");
        insertSamlInstance(idp);
    }

    @Test
    void completesSamlLoginWithRealSignedResponse() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(), request, response);
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        ListAuthResult sources = loginService.listFirstAuthns(context);
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.authenticationPluginId()).isEqualTo(SAML_PLUGIN_ID);
            assertThat(item.authenticationPluginInstanceId()).isEqualTo("saml");
            assertThat(item.authType()).isEqualTo("REDIRECT");
        });
        context = TestLoginStates.context(loginStateStore, init.getLoginStateId());

        BeginAuthResult begin = loginService.beginFirstAuth(context, "saml", null);
        assertThat(begin.getLocationURL()).contains("SAMLRequest=").contains("RelayState=");
        SamlAuthContext samlContext = samlContext(begin.getLocationURL());
        String relayState = samlContext.getState();
        String requestId = samlContext.getRequestId();

        String samlResponse = SamlTestResponseFactory.signedResponse(
                idp, requestId, IDP_ENTITY_ID, SP_ENTITY_ID, ACS_URL, "admin", "Administrator");
        AuthenticationPluginInstanceBo instance = instanceRepository
                .findByAuthenticationPluginInstanceId("saml").orElseThrow();

        AuthResult result = completionService.completeRedirect(samlPlugin, instance,
                Map.of("RelayState", relayState, "SAMLResponse", samlResponse),
                Map.of("saml_relay_state", relayState)).result();

        assertThat(result.principal().username()).isEqualTo("admin");
        assertThat(result.principal().userId()).isEqualTo(30001L);
        assertThat(result.principal().employeeNo()).isEqualTo("E0001");
        AuthTrace trace = authTraceStore.findById(begin.getTraceId()).orElseThrow().value();
        assertThat(trace.isAuthSuccess()).isTrue();
        assertThat(trace.getUserId()).isEqualTo(30001L);

        loginService.finishFirstAuth(context, begin.getTraceId(), request, response);
        var finished = TestLoginStates.state(loginStateStore, init.getLoginStateId());
        assertThat(finished.getStage()).isEqualTo(LoginStage.LOGIN_COMPLETE);
        assertThat(finished.getBindSessionId()).isNotBlank();

        FetchResultResp fetch = loginService.fetchResult(
                TestLoginStates.context(loginStateStore, init.getLoginStateId()), request, response);
        assertThat(fetch.crossSiteRedirectDirective()).isNotNull();
        assertThat(TestLoginStates.state(loginStateStore, init.getLoginStateId()).getStage())
                .isEqualTo(LoginStage.FINISHED);
    }

    @Test
    void rejectsMissingCookieTamperedSignatureAndReplay() throws Exception {
        AuthenticationPluginInstanceBo instance = instanceRepository
                .findByAuthenticationPluginInstanceId("saml").orElseThrow();

        SamlFlow missingCookie = beginFlow();
        String validForMissingCookie = SamlTestResponseFactory.signedResponse(
                idp, missingCookie.requestId(), IDP_ENTITY_ID, SP_ENTITY_ID, ACS_URL, "admin", "Administrator");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> completionService.completeRedirect(
                        samlPlugin, instance,
                        Map.of("RelayState", missingCookie.relayState(), "SAMLResponse", validForMissingCookie),
                        Map.of()))
                .isInstanceOf(com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException.class);
        assertThat(authTraceStore.findById(missingCookie.traceId()).orElseThrow().value().isAuthSuccess()).isFalse();
        assertThat(TestLoginStates.state(loginStateStore, missingCookie.context().state().getLoginStateId())
                .getStage()).isEqualTo(LoginStage.WAIT_STEP1_AUTHN);

        SamlFlow tamperedFlow = beginFlow();
        String validForTamper = SamlTestResponseFactory.signedResponse(
                idp, tamperedFlow.requestId(), IDP_ENTITY_ID, SP_ENTITY_ID, ACS_URL, "admin", "Administrator");
        String tamperedXml = new String(java.util.Base64.getDecoder().decode(validForTamper),
                java.nio.charset.StandardCharsets.UTF_8).replace(">admin<", ">evil<");
        String tampered = java.util.Base64.getEncoder().encodeToString(
                tamperedXml.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> completionService.completeRedirect(
                        samlPlugin, instance,
                        Map.of("RelayState", tamperedFlow.relayState(), "SAMLResponse", tampered),
                        Map.of("saml_relay_state", tamperedFlow.relayState())))
                .isInstanceOf(com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException.class);
        assertThat(authTraceStore.findById(tamperedFlow.traceId()).orElseThrow().value().isAuthSuccess()).isFalse();

        SamlFlow replayFlow = beginFlow();
        String validForReplay = SamlTestResponseFactory.signedResponse(
                idp, replayFlow.requestId(), IDP_ENTITY_ID, SP_ENTITY_ID, ACS_URL, "admin", "Administrator");
        AuthResult first = completionService.completeRedirect(samlPlugin, instance,
                Map.of("RelayState", replayFlow.relayState(), "SAMLResponse", validForReplay),
                Map.of("saml_relay_state", replayFlow.relayState())).result();
        assertThat(first.principal().username()).isEqualTo("admin");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> completionService.completeRedirect(
                        samlPlugin, instance,
                        Map.of("RelayState", replayFlow.relayState(), "SAMLResponse", validForReplay),
                        Map.of("saml_relay_state", replayFlow.relayState())))
                .isInstanceOf(com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException.class);
        assertThat(TestLoginStates.state(loginStateStore, replayFlow.context().state().getLoginStateId())
                .getStage()).isEqualTo(LoginStage.WAIT_STEP1_AUTHN);
    }

    private SamlFlow beginFlow() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(), request, response);
        LoginStateContext context = TestLoginStates.context(loginStateStore, init.getLoginStateId());
        loginService.listFirstAuthns(context);
        context = TestLoginStates.context(loginStateStore, init.getLoginStateId());
        BeginAuthResult begin = loginService.beginFirstAuth(context, "saml", null);
        SamlAuthContext samlContext = samlContext(begin.getLocationURL());
        String relayState = samlContext.getState();
        String requestId = samlContext.getRequestId();
        return new SamlFlow(context, relayState, requestId, begin.getTraceId());
    }

    private record SamlFlow(LoginStateContext context, String relayState, String requestId, String traceId) {
    }

    private SamlAuthContext samlContext(String locationUrl) {
        String relayState = queryParam(locationUrl, "RelayState");
        return samlAuthContextStore.findByState(relayState).orElseThrow();
    }

    private String queryParam(String url, String name) {
        String query = URI.create(url).getRawQuery();
        for (String pair : query.split("&")) {
            int index = pair.indexOf('=');
            if (index > 0 && pair.substring(0, index).equals(name)) {
                return URLDecoder.decode(pair.substring(index + 1), StandardCharsets.UTF_8);
            }
        }
        throw new IllegalArgumentException("Missing query parameter: " + name);
    }

    private void insertSamlInstance(SamlTestResponseFactory.TestIdentity idp) {
        String attributes = """
                {
                  "idpEntityId":"%s",
                  "idpSsoUrl":"http://localhost:9010/saml/sso",
                  "spEntityId":"%s",
                  "acsUrl":"%s",
                  "idpCertificate":"%s",
                  "nameIdFormat":"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified",
                  "displayNameAttribute":"displayName"
                }
                """.formatted(IDP_ENTITY_ID, SP_ENTITY_ID, ACS_URL, idp.certificateBase64());
        jdbcClient.sql("""
                UPDATE authentication_plugin_instance
                SET authentication_plugin_id = :pluginId,
                    name = 'SAML Login',
                    security_level = 5,
                    enabled = 1,
                    display_order = 3,
                    auth_plugin_attributes = :attributes,
                    user_field_mapping = 'username',
                    update_time = UNIX_TIMESTAMP() * 1000
                WHERE authentication_plugin_instance_id = 'saml'
                """)
                .param("pluginId", SAML_PLUGIN_ID)
                .param("attributes", attributes)
                .update();
    }
}
