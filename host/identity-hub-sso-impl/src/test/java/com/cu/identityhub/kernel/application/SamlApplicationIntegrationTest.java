package com.cu.identityhub.kernel.application;

import com.cu.identityhub.kernel.application.service.ApplicationAuthorizationService;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.saml.SamlSigningKeyManager;
import com.cu.identityhub.plugin.application.saml.SamlOpenSamlBootstrap;
import com.cu.identityhub.plugin.application.saml.SamlXmlSupport;
import com.cu.identityhub.kernel.login.api.dto.FetchResultResp;
import com.cu.identityhub.kernel.TestAuthTraces;
import com.cu.identityhub.kernel.TestLoginStates;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import jakarta.servlet.http.Cookie;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.AfterEach;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Unmarshaller;
import org.opensaml.saml.common.SAMLVersion;
import org.opensaml.saml.common.xml.SAMLConstants;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.opensaml.saml.saml2.core.Issuer;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.core.impl.AuthnRequestBuilder;
import org.opensaml.saml.saml2.core.impl.IssuerBuilder;
import org.opensaml.saml.security.impl.SAMLSignatureProfileValidator;
import org.opensaml.security.x509.BasicX509Credential;
import org.opensaml.xmlsec.signature.support.SignatureValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.w3c.dom.Element;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SAML 应用插件全链路集成测试：授权入口 → 登录态 → 登录完成 → SAMLResponse 签名校验。
 *
 * @author kewen
 * @since 2026-12-07
 */
@SpringBootTest
class SamlApplicationIntegrationTest {

    private static final String SP_ENTITY_ID = "identity-hub-saml-sp";
    private static final String ACS = "http://localhost:8080/login/saml2/sso/identity-hub-saml";
    private static final String IDP_BASE_URL = "http://localhost:9001";

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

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

    /** 演示 SAML 应用种子已删除，本测试自建夹具行完成全链路闭环。 */
    @BeforeAll
    static void insertApplicationFixture() {
        JdbcClient jdbcClient = JdbcClient.create(SCHEMA.dataSource());
        jdbcClient.sql("""
                        INSERT IGNORE INTO application_plugin_instance
                          (id, application_plugin_instance_id, application_plugin_id,
                           application_plugin_instance_key, name, enabled,
                           application_plugin_attributes, create_time, update_time)
                        VALUES (10005, 'identity-hub-saml-demo', 'saml', :key, 'Identity Hub SAML Sample', 1,
                                :attributes, 1700000000000, 1700000000000)
                        """)
                .param("key", SP_ENTITY_ID)
                .param("attributes", "{\"acsUrl\":\"http://localhost:8080/login/saml2/sso/identity-hub-saml\","
                        + "\"nameIdFormat\":\"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified\","
                        + "\"nameIdAttribute\":\"username\"}")
                .update();
        // 准入失败关闭：为夹具应用显式授权种子管理员（E0001），否则签发前被拒。
        jdbcClient.sql("""
                        INSERT IGNORE INTO application_access_grant
                          (id, application_plugin_instance_id, subject, create_time, update_time)
                        VALUES (10014, 'identity-hub-saml-demo', 'USER:E0001', 1700000000000, 1700000000000)
                        """)
                .update();
    }

    @Autowired
    ApplicationAuthorizationService authorizationService;
    @Autowired
    LoginService loginService;
    @Autowired
    LoginStateStore loginStateStore;
    @Autowired
    AuthTraceStore authTraceStore;
    @Autowired
    SamlSigningKeyManager keyManager;
    @Autowired
    ApplicationPluginStateService stateService;

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void completesSpInitiatedSamlFlow() throws Exception {
        String requestId = "_saml_request_1";
        MockHttpServletRequest authorizeRequest = new MockHttpServletRequest(
                "GET", "/application/saml/authorize");
        authorizeRequest.setServerName("localhost");
        authorizeRequest.setServerPort(9001);
        authorizeRequest.addParameter("SAMLRequest", encodedAuthnRequest(requestId));
        authorizeRequest.addParameter("RelayState", "relay-1");
        MockHttpServletResponse authorizeResponse = new MockHttpServletResponse();

        withRequestContext(authorizeRequest,
                () -> authorizationService.authorize("saml", authorizeRequest, authorizeResponse));

        String loginStateId = loginStateId(authorizeResponse);
        Cookie bindingCookie = cookie(authorizeResponse, "idaas_login_flow");
        assertThat(bindingCookie).isNotNull();
        LoginStateContext context = TestLoginStates.context(loginStateStore, loginStateId);

        completePasswordLogin(context, bindingCookie);
        FetchResultResp fetch = fetchResult(loginStateId);

        assertThat(fetch.crossSiteRedirectDirective().action()).isEqualTo(ACS);
        assertThat(fetch.crossSiteRedirectDirective().method()).isEqualTo("POST");
        String samlResponse = postParameter(fetch, "SAMLResponse");
        assertThat(postParameter(fetch, "RelayState")).isEqualTo("relay-1");

        Response response = parseResponse(samlResponse);
        assertThat(response.getDestination()).isEqualTo(ACS);
        assertThat(response.getInResponseTo()).isEqualTo(requestId);
        Assertion assertion = response.getAssertions().get(0);
        assertThat(assertion.getSubject().getNameID().getValue()).isEqualTo("admin");
        assertThat(assertion.getConditions().getAudienceRestrictions().get(0)
                .getAudiences().get(0).getURI()).isEqualTo(SP_ENTITY_ID);
        verifySignature(assertion);
    }

    @Test
    void completesIdpInitiatedSamlFlow() throws Exception {
        MockHttpServletRequest authorizeRequest = new MockHttpServletRequest(
                "GET", "/application/saml/authorize");
        authorizeRequest.setServerName("localhost");
        authorizeRequest.setServerPort(9001);
        authorizeRequest.addParameter("sp", SP_ENTITY_ID);
        MockHttpServletResponse authorizeResponse = new MockHttpServletResponse();

        withRequestContext(authorizeRequest,
                () -> authorizationService.authorize("saml", authorizeRequest, authorizeResponse));

        String loginStateId = loginStateId(authorizeResponse);
        Cookie bindingCookie = cookie(authorizeResponse, "idaas_login_flow");
        assertThat(bindingCookie).isNotNull();
        LoginStateContext context = TestLoginStates.context(loginStateStore, loginStateId);

        completePasswordLogin(context, bindingCookie);
        FetchResultResp fetch = fetchResult(loginStateId);

        Response response = parseResponse(postParameter(fetch, "SAMLResponse"));
        assertThat(response.getDestination()).isEqualTo(ACS);
        assertThat(response.getInResponseTo()).isNull();
        Assertion assertion = response.getAssertions().get(0);
        assertThat(assertion.getSubject().getNameID().getValue()).isEqualTo("admin");
        verifySignature(assertion);
    }

    @Test
    void persistsSigningKeyInPluginStateAndReusesItAcrossInstances() {
        assertThat(stateService.get("saml", "global", "saml-idp-signing")).isPresent();

        SamlSigningKeyManager restarted = new SamlSigningKeyManager(stateService, new ObjectMapper());

        assertThat(restarted.certificateBase64()).isEqualTo(keyManager.certificateBase64());
    }

    private void completePasswordLogin(LoginStateContext context, Cookie bindingCookie) {
        loginService.listFirstAuthns(context);
        LoginStateContext refreshed = TestLoginStates.context(
                loginStateStore, context.state().getLoginStateId());
        BeginAuthResult begin = loginService.beginFirstAuth(refreshed, "password", null);
        TestAuthTraces.markAuthenticated(
                authTraceStore, begin.getTraceId(), "admin", 30001L, "Administrator", null);

        MockHttpServletRequest loginRequest = new MockHttpServletRequest(
                "GET", "/api/open/v2.0/public/login/finish_first_auth");
        loginRequest.setCookies(bindingCookie);
        loginService.finishFirstAuth(refreshed, begin.getTraceId(), loginRequest,
                new MockHttpServletResponse());
    }

    private FetchResultResp fetchResult(String loginStateId) throws Exception {
        LoginStateContext context = TestLoginStates.context(loginStateStore, loginStateId);
        assertThat(context.state().getStage()).isEqualTo(LoginStage.LOGIN_COMPLETE);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/fetch_result");
        request.setServerName("localhost");
        request.setServerPort(9001);
        return withRequestContext(request, () -> loginService.fetchResult(
                context, request, new MockHttpServletResponse()));
    }

    private String encodedAuthnRequest(String requestId) {
        SamlOpenSamlBootstrap.initialize();
        AuthnRequest request = new AuthnRequestBuilder().buildObject();
        request.setID(requestId);
        request.setIssueInstant(Instant.now());
        request.setVersion(SAMLVersion.VERSION_20);
        request.setDestination(IDP_BASE_URL + "/application/saml/authorize");
        request.setAssertionConsumerServiceURL(ACS);
        request.setProtocolBinding(SAMLConstants.SAML2_POST_BINDING_URI);
        Issuer issuer = new IssuerBuilder().buildObject();
        issuer.setValue(SP_ENTITY_ID);
        request.setIssuer(issuer);
        return SamlXmlSupport.deflateAndBase64Encode(SamlXmlSupport.marshallToString(request));
    }

    private Response parseResponse(String samlResponse) {
        Element element = SamlXmlSupport.parseSafely(
                SamlXmlSupport.base64Decode(samlResponse)).getDocumentElement();
        try {
            Unmarshaller unmarshaller = XMLObjectProviderRegistrySupport.getUnmarshallerFactory()
                    .getUnmarshaller(element);
            return (Response) unmarshaller.unmarshall(element);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void verifySignature(Assertion assertion) throws Exception {
        new SAMLSignatureProfileValidator().validate(assertion.getSignature());
        SignatureValidator.validate(assertion.getSignature(),
                new BasicX509Credential(keyManager.key().certificate()));
    }

    private String loginStateId(MockHttpServletResponse response) {
        String redirect = response.getRedirectedUrl();
        assertThat(redirect).contains("/frontend/login/#/login?loginStateId=LS_");
        return redirect.substring(redirect.indexOf("loginStateId=") + "loginStateId=".length());
    }

    private Cookie cookie(MockHttpServletResponse response, String name) {
        for (Cookie cookie : response.getCookies()) {
            if (name.equals(cookie.getName())) {
                return cookie;
            }
        }
        return null;
    }

    private String postParameter(FetchResultResp fetch, String key) {
        return fetch.crossSiteRedirectDirective().postParameters().stream()
                .filter(parameter -> key.equals(parameter.key()))
                .map(parameter -> parameter.value())
                .findFirst()
                .orElse(null);
    }

    private <T> T withRequestContext(MockHttpServletRequest request, ThrowingSupplier<T> action)
            throws Exception {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            return action.get();
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    private void withRequestContext(MockHttpServletRequest request, ThrowingRunnable action)
            throws Exception {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            action.run();
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    /** 允许测试动作抛出受检异常。 */
    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    /** 允许测试动作抛出受检异常。 */
    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
