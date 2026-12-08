package com.cu.sso.server.saml;

import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.saml.SamlPlugin;
import com.cu.sso.server.controller.dto.FetchResultResponse;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.LoginStage;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.server.repository.AuthTraceRepository;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.repository.LoginStateRepository;
import com.cu.sso.server.service.BeginAuthResult;
import com.cu.sso.server.service.ListAuthResult;
import com.cu.sso.server.service.LoginInitResult;
import com.cu.sso.server.service.LoginService;
import com.cu.sso.server.service.impl.AuthenticationCompletionService;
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

/**
 * 验证 SAML 插件在宿主中的完整 SP 发起流程：真实签名断言、轨迹回填、
 * finish_first_auth 与 fetch_result。
 */
@SpringBootTest
class SamlAuthenticationPluginIntegrationTest {

    private static final String SAML_PLUGIN_ID = "system_plugin_saml";
    private static final String IDP_ENTITY_ID = "idp-integration-test";
    private static final String SP_ENTITY_ID = "identity-hub-sp";
    private static final String ACS_URL =
            "http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        Path database = Files.createTempFile("saml-integration", ".db");
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + database.toAbsolutePath());
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @Autowired
    LoginService loginService;
    @Autowired
    LoginStateRepository loginStateRepository;
    @Autowired
    AuthenticationPluginInstanceRepository instanceRepository;
    @Autowired
    AuthTraceRepository authTraceRepository;
    @Autowired
    AuthenticationCompletionService completionService;
    @Autowired
    SamlPlugin samlPlugin;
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
        LoginInitResult init = loginService.initLoginState(null, request, response);
        LoginState loginState = loginStateRepository.findById(init.getLoginStateId()).orElseThrow();

        ListAuthResult sources = loginService.listFirstAuthns(loginState);
        assertThat(sources.getItems()).anySatisfy(item -> {
            assertThat(item.getAuthenticationPluginId()).isEqualTo(SAML_PLUGIN_ID);
            assertThat(item.getAuthenticationPluginInstanceId()).isEqualTo("saml");
            assertThat(item.getAuthType()).isEqualTo("REDIRECT");
        });

        BeginAuthResult begin = loginService.beginFirstAuth(loginState, "saml", null);
        assertThat(begin.getLocationURL()).contains("SAMLRequest=").contains("RelayState=");
        String relayState = jdbcClient.sql("""
                SELECT state FROM saml_auth_context WHERE trace_id = :traceId
                """).param("traceId", begin.getTraceId()).query(String.class).single();
        String requestId = jdbcClient.sql("""
                SELECT request_id FROM saml_auth_context WHERE trace_id = :traceId
                """).param("traceId", begin.getTraceId()).query(String.class).single();

        String samlResponse = SamlTestResponseFactory.signedResponse(
                idp, requestId, IDP_ENTITY_ID, SP_ENTITY_ID, ACS_URL, "admin", "Administrator");
        AuthenticationPluginInstance instance = instanceRepository
                .findByAuthenticationPluginInstanceId("saml").orElseThrow();

        AuthResult result = completionService.completeRedirect(samlPlugin, instance,
                Map.of("RelayState", relayState, "SAMLResponse", samlResponse),
                Map.of("saml_relay_state", relayState));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getUsername()).isEqualTo("admin");
        assertThat(result.getUserId()).isEqualTo(1L);
        assertThat(result.getEmployeeNo()).isEqualTo("E0001");
        AuthTrace trace = authTraceRepository.findById(begin.getTraceId()).orElseThrow();
        assertThat(trace.isAuthSuccess()).isTrue();
        assertThat(trace.getUserId()).isEqualTo(1L);

        loginService.finishFirstAuth(loginState, begin.getTraceId(), request, response);
        LoginState finished = loginStateRepository.findById(init.getLoginStateId()).orElseThrow();
        assertThat(finished.getStage()).isEqualTo(LoginStage.LOGIN_COMPLETE);
        assertThat(finished.getBindSessionId()).isNotBlank();

        FetchResultResponse fetch = loginService.fetchResult(finished, request, response);
        assertThat(fetch.getCrossSiteRedirectDirective()).isNotNull();
        assertThat(loginStateRepository.findById(init.getLoginStateId()).orElseThrow().getStage())
                .isEqualTo(LoginStage.FINISHED);
    }

    @Test
    void rejectsMissingCookieTamperedSignatureAndReplay() throws Exception {
        AuthenticationPluginInstance instance = instanceRepository
                .findByAuthenticationPluginInstanceId("saml").orElseThrow();

        SamlFlow missingCookie = beginFlow();
        String validForMissingCookie = SamlTestResponseFactory.signedResponse(
                idp, missingCookie.requestId(), IDP_ENTITY_ID, SP_ENTITY_ID, ACS_URL, "admin", "Administrator");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> completionService.completeRedirect(
                        samlPlugin, instance,
                        Map.of("RelayState", missingCookie.relayState(), "SAMLResponse", validForMissingCookie),
                        Map.of()))
                .isInstanceOf(com.cu.sso.plugin.core.model.AuthenticationPluginException.class);
        assertThat(authTraceRepository.findById(missingCookie.traceId()).orElseThrow().isAuthSuccess()).isFalse();
        assertThat(loginStateRepository.findById(missingCookie.loginState().getLoginStateId())
                .orElseThrow().getStage()).isEqualTo(LoginStage.WAIT_STEP1_AUTHN);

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
                .isInstanceOf(com.cu.sso.plugin.core.model.AuthenticationPluginException.class);
        assertThat(authTraceRepository.findById(tamperedFlow.traceId()).orElseThrow().isAuthSuccess()).isFalse();

        SamlFlow replayFlow = beginFlow();
        String validForReplay = SamlTestResponseFactory.signedResponse(
                idp, replayFlow.requestId(), IDP_ENTITY_ID, SP_ENTITY_ID, ACS_URL, "admin", "Administrator");
        AuthResult first = completionService.completeRedirect(samlPlugin, instance,
                Map.of("RelayState", replayFlow.relayState(), "SAMLResponse", validForReplay),
                Map.of("saml_relay_state", replayFlow.relayState()));
        assertThat(first.isSuccess()).isTrue();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> completionService.completeRedirect(
                        samlPlugin, instance,
                        Map.of("RelayState", replayFlow.relayState(), "SAMLResponse", validForReplay),
                        Map.of("saml_relay_state", replayFlow.relayState())))
                .isInstanceOf(com.cu.sso.plugin.core.model.AuthenticationPluginException.class);
        assertThat(loginStateRepository.findById(replayFlow.loginState().getLoginStateId())
                .orElseThrow().getStage()).isEqualTo(LoginStage.WAIT_STEP1_AUTHN);
    }

    private SamlFlow beginFlow() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginInitResult init = loginService.initLoginState(null, request, response);
        LoginState loginState = loginStateRepository.findById(init.getLoginStateId()).orElseThrow();
        loginService.listFirstAuthns(loginState);
        BeginAuthResult begin = loginService.beginFirstAuth(loginState, "saml", null);
        String relayState = jdbcClient.sql("""
                SELECT state FROM saml_auth_context WHERE trace_id = :traceId
                """).param("traceId", begin.getTraceId()).query(String.class).single();
        String requestId = jdbcClient.sql("""
                SELECT request_id FROM saml_auth_context WHERE trace_id = :traceId
                """).param("traceId", begin.getTraceId()).query(String.class).single();
        return new SamlFlow(loginState, relayState, requestId, begin.getTraceId());
    }

    private record SamlFlow(LoginState loginState, String relayState, String requestId, String traceId) {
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
                INSERT OR REPLACE INTO authentication_plugin_instance
                    (authentication_plugin_instance_uuid, authentication_plugin_instance_id,
                     authentication_plugin_id, name, security_level, enabled, display_order,
                     auth_plugin_attributes, user_field_mapping)
                VALUES ('auth_uuid_saml', 'saml', :pluginId, 'SAML Login', 5, 1, 3,
                        :attributes, 'username')
                """)
                .param("pluginId", SAML_PLUGIN_ID)
                .param("attributes", attributes)
                .update();
    }
}
