package com.cu.identityhub.plugin.application.saml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opensaml.saml.saml2.core.LogoutResponse;
import org.opensaml.saml.saml2.core.StatusCode;
import tools.jackson.databind.ObjectMapper;

/**
 * 验证 SAML SP 发起登出的请求校验、会话归属判定与 LogoutResponse 状态码。
 *
 * @author kewen
 * @since 2026-12-12
 */
class SamlLogoutServiceTest {

    /** 测试 ACS。 */
    private static final String ACS = "http://localhost:8080/acs";

    /** 被测登出服务。 */
    private SamlLogoutService logoutService;

    /** 应用实例（无 sloUrl，回落 ACS）。 */
    private ApplicationPluginInstanceView application;

    /** 应用注册表替身。 */
    private ApplicationRegistry registry;

    @BeforeEach
    void setUp() {
        SamlSigningKeyManager keyManager = new SamlSigningKeyManager(
                SamlTestSupport.stateService(), new ObjectMapper());
        SamlApplicationConfigParser configParser = new SamlApplicationConfigParser(new ObjectMapper());
        logoutService = new SamlLogoutService(
                new SamlLogoutRequestParser(),
                new SamlLogoutResponseBuilder(keyManager),
                configParser,
                SamlTestSupport.userDirectory());
        application = SamlTestSupport.application(
                "sp-test", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED);
        registry = SamlTestSupport.registry(application);
        SamlTestSupport.setRequestContext("http://localhost:9001");
    }

    @AfterEach
    void tearDown() {
        SamlTestSupport.clearRequestContext();
    }

    /** 当前会话视图：用户 1 / 会话 SS_1（与夹具用户一致）。 */
    private LogoutSessionView view(String method, boolean confirmed) {
        return new LogoutSessionView(1L, "SS_1", "http://localhost:9001/application/saml/metadata", method, confirmed);
    }

    /** 从指令的 query/post 参数中取第一个同名值。 */
    private String directiveParam(CrossSiteRedirectDirective directive, String key) {
        for (KeyValue parameter : directive.parameters()) {
            if (key.equals(parameter.key())) {
                return parameter.value();
            }
        }
        for (KeyValue parameter : directive.postParameters()) {
            if (key.equals(parameter.key())) {
                return parameter.value();
            }
        }
        return null;
    }

    @Test
    void redirectBindingWithSessionIndexHitTerminatesWithSuccess() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();

        ParsedLogoutRequest result = logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec), "RelayState", "state-1"),
                view("GET", false));

        assertThat(result.action()).isEqualTo(LogoutAction.TERMINATE);
        CrossSiteRedirectDirective directive = result.redirectAfterLogout();
        assertThat(directive).isNotNull();
        assertThat(directive.method()).isEqualTo("GET");
        assertThat(directive.action()).isEqualTo(ACS);
        assertThat(directiveParam(directive, "RelayState")).isEqualTo("state-1");
        LogoutResponse response = SamlTestSupport.parseLogoutResponse(
                directiveParam(directive, "SAMLResponse"), true);
        assertThat(response.getStatus().getStatusCode().getValue()).isEqualTo(StatusCode.SUCCESS);
        assertThat(response.getInResponseTo()).isEqualTo("_logout-1");
        assertThat(response.getDestination()).isEqualTo(ACS);
    }

    @Test
    void postBindingWithSessionIndexHitTerminatesWithSuccess() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.redirectBinding = false;

        ParsedLogoutRequest result = logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)),
                view("POST", false));

        assertThat(result.action()).isEqualTo(LogoutAction.TERMINATE);
        CrossSiteRedirectDirective directive = result.redirectAfterLogout();
        assertThat(directive.method()).isEqualTo("POST");
        LogoutResponse response = SamlTestSupport.parseLogoutResponse(
                directiveParam(directive, "SAMLResponse"), false);
        assertThat(response.getStatus().getStatusCode().getValue()).isEqualTo(StatusCode.SUCCESS);
    }

    @Test
    void unsignedNameIdMatchWithoutSessionIndexRequiresConfirmationThenPartialLogout() {
        // 未签名请求以确定性 NameID（夹具默认 admin 即当前用户名）复算命中、但无 SessionIndex 强绑定时，
        // 不得静默终止：先确认，确认后终止并回 PartialLogout。
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.sessionIndex = null;
        Map<String, String> parameters = Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec));

        ParsedLogoutRequest beforeConfirm = logoutService.parse(registry, parameters, view("GET", false));
        assertThat(beforeConfirm.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
        assertThat(beforeConfirm.redirectAfterLogout()).isNull();

        ParsedLogoutRequest afterConfirm = logoutService.parse(registry, parameters, view("GET", true));
        assertThat(afterConfirm.action()).isEqualTo(LogoutAction.TERMINATE);
        LogoutResponse response = SamlTestSupport.parseLogoutResponse(
                directiveParam(afterConfirm.redirectAfterLogout(), "SAMLResponse"), true);
        assertThat(response.getStatus().getStatusCode().getValue())
                .isEqualTo("urn:oasis:names:tc:SAML:2.0:status:PartialLogout");
    }

    @Test
    void transientNameIdWithoutSessionIndexRequiresConfirmation() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.sessionIndex = null;
        spec.nameId = "random-transient-value";
        spec.nameIdFormat = SamlApplicationConfig.FORMAT_TRANSIENT;

        ParsedLogoutRequest result = logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)),
                view("GET", false));

        assertThat(result.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
        assertThat(result.redirectAfterLogout()).isNull();
    }

    @Test
    void mismatchedParticipantRequiresConfirmationThenPartialLogout() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.sessionIndex = "SS_OTHER";
        spec.nameId = "someone-else";
        Map<String, String> parameters = Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec));

        ParsedLogoutRequest beforeConfirm = logoutService.parse(registry, parameters, view("GET", false));
        assertThat(beforeConfirm.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
        assertThat(beforeConfirm.redirectAfterLogout()).isNull();

        ParsedLogoutRequest afterConfirm = logoutService.parse(registry, parameters, view("GET", true));
        assertThat(afterConfirm.action()).isEqualTo(LogoutAction.TERMINATE);
        LogoutResponse response = SamlTestSupport.parseLogoutResponse(
                directiveParam(afterConfirm.redirectAfterLogout(), "SAMLResponse"), true);
        assertThat(response.getStatus().getStatusCode().getValue())
                .isEqualTo("urn:oasis:names:tc:SAML:2.0:status:PartialLogout");
    }

    @Test
    void noCurrentSessionLogoutIsIdempotentSuccess() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        LogoutSessionView noSession = new LogoutSessionView(
                null, null, "http://localhost:9001/application/saml/metadata", "GET", false);

        ParsedLogoutRequest result = logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)), noSession);

        assertThat(result.action()).isEqualTo(LogoutAction.TERMINATE);
        LogoutResponse response = SamlTestSupport.parseLogoutResponse(
                directiveParam(result.redirectAfterLogout(), "SAMLResponse"), true);
        assertThat(response.getStatus().getStatusCode().getValue()).isEqualTo(StatusCode.SUCCESS);
    }

    @Test
    void sloUrlConfiguredIsUsedAsResponseDestination() {
        ApplicationPluginInstanceView withSlo = new ApplicationPluginInstanceView(
                "saml-app", "sp-test", "saml", "SAML App",
                "{\"acsUrl\":\"" + ACS + "\",\"nameIdFormat\":\"urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified\","
                        + "\"nameIdAttribute\":\"username\",\"sloUrl\":\"http://localhost:8080/logout/saml2/slo\"}");
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();

        ParsedLogoutRequest result = logoutService.parse(SamlTestSupport.registry(withSlo),
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)),
                view("GET", false));

        assertThat(result.redirectAfterLogout().action()).isEqualTo("http://localhost:8080/logout/saml2/slo");
        LogoutResponse response = SamlTestSupport.parseLogoutResponse(
                directiveParam(result.redirectAfterLogout(), "SAMLResponse"), true);
        assertThat(response.getDestination()).isEqualTo("http://localhost:8080/logout/saml2/slo");
    }

    @Test
    void destinationMismatchIsRejected() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.destination = "http://localhost:9001/application/saml/authorize";

        assertThatThrownBy(() -> logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)), view("GET", false)))
                .isInstanceOf(ApplicationPluginException.class);
    }

    @Test
    void expiredNotOnOrAfterIsRejected() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.notOnOrAfter = Instant.now().minusSeconds(3600);

        assertThatThrownBy(() -> logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)), view("GET", false)))
                .isInstanceOf(ApplicationPluginException.class);
    }

    @Test
    void signedQueryParametersAreRejected() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();

        assertThatThrownBy(() -> logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec),
                        "SigAlg", "http://www.w3.org/2001/04/xmldsig-more#rsa-sha256",
                        "Signature", "sig-value"),
                view("GET", false)))
                .isInstanceOf(ApplicationPluginException.class);
    }

    @Test
    void unknownIssuerIsRejected() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.issuer = "unknown-sp";

        assertThatThrownBy(() -> logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)), view("GET", false)))
                .isInstanceOf(ApplicationPluginException.class);
    }

    @Test
    void verifiedRedirectNameIdFallbackTerminatesSilently() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        ApplicationPluginInstanceView certApplication = SamlTestSupport.application(
                "sp-test", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED, spKey.certificate());
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.sessionIndex = null;
        Map<String, String> parameters = SamlTestSupport.signedRedirectParameters(
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec), "RelayState", "state-1"),
                spKey.privateKey());

        ParsedLogoutRequest result = logoutService.parse(
                SamlTestSupport.registry(certApplication), parameters, view("GET", false));

        assertThat(result.action()).isEqualTo(LogoutAction.TERMINATE);
        LogoutResponse response = SamlTestSupport.parseLogoutResponse(
                directiveParam(result.redirectAfterLogout(), "SAMLResponse"), true);
        assertThat(response.getStatus().getStatusCode().getValue()).isEqualTo(StatusCode.SUCCESS);
    }

    @Test
    void unsignedWithConfiguredCertificateStillRequiresConfirmation() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        ApplicationPluginInstanceView certApplication = SamlTestSupport.application(
                "sp-test", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED, spKey.certificate());
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.sessionIndex = null;

        ParsedLogoutRequest result = logoutService.parse(SamlTestSupport.registry(certApplication),
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)), view("GET", false));

        assertThat(result.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
        assertThat(result.redirectAfterLogout()).isNull();
    }

    @Test
    void redirectTamperedSignatureWithConfiguredCertificateIsRejected() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        ApplicationPluginInstanceView certApplication = SamlTestSupport.application(
                "sp-test", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED, spKey.certificate());
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        Map<String, String> parameters = SamlTestSupport.signedRedirectParameters(
                Map.of("SAMLRequest", SamlTestSupport.encodedLogoutRequest(spec)),
                spKey.privateKey());
        String signature = parameters.get("Signature");
        parameters.put("Signature", (signature.charAt(0) == 'A' ? 'B' : 'A') + signature.substring(1));

        assertThatThrownBy(() -> logoutService.parse(
                SamlTestSupport.registry(certApplication), parameters, view("GET", false)))
                .isInstanceOf(ApplicationPluginException.class);
    }

    @Test
    void postXmlSignedWithConfiguredCertificateTerminatesWithSuccess() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        ApplicationPluginInstanceView certApplication = SamlTestSupport.application(
                "sp-test", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED, spKey.certificate());
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.redirectBinding = false;

        ParsedLogoutRequest result = logoutService.parse(SamlTestSupport.registry(certApplication),
                Map.of("SAMLRequest", SamlTestSupport.encodedSignedLogoutRequest(spec, spKey)),
                view("POST", false));

        assertThat(result.action()).isEqualTo(LogoutAction.TERMINATE);
        LogoutResponse response = SamlTestSupport.parseLogoutResponse(
                directiveParam(result.redirectAfterLogout(), "SAMLResponse"), false);
        assertThat(response.getStatus().getStatusCode().getValue()).isEqualTo(StatusCode.SUCCESS);
    }

    @Test
    void postXmlTamperedAfterSigningIsRejected() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        ApplicationPluginInstanceView certApplication = SamlTestSupport.application(
                "sp-test", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED, spKey.certificate());
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.redirectBinding = false;
        String xml = SamlXmlSupport.base64Decode(SamlTestSupport.encodedSignedLogoutRequest(spec, spKey));
        assertThat(xml).contains(">admin<");
        String tampered = Base64.getEncoder().encodeToString(
                xml.replace(">admin<", ">admiN<").getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> logoutService.parse(SamlTestSupport.registry(certApplication),
                Map.of("SAMLRequest", tampered), view("POST", false)))
                .isInstanceOf(ApplicationPluginException.class);
    }

    @Test
    void postXmlSignedWithoutCertificateIsRejected() {
        SamlSigningKeyManager.SamlIdpKey spKey = SamlTestSupport.spSigningKey();
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.redirectBinding = false;

        assertThatThrownBy(() -> logoutService.parse(registry,
                Map.of("SAMLRequest", SamlTestSupport.encodedSignedLogoutRequest(spec, spKey)),
                view("POST", false)))
                .isInstanceOf(ApplicationPluginException.class);
    }

    @Test
    void invalidRequestDoesNotEchoProtocolMaterials() {
        SamlTestSupport.LogoutRequestSpec spec = new SamlTestSupport.LogoutRequestSpec();
        spec.destination = "http://localhost:9001/application/saml/authorize";
        String encoded = SamlTestSupport.encodedLogoutRequest(spec);

        assertThatThrownBy(() -> logoutService.parse(registry,
                Map.of("SAMLRequest", encoded, "RelayState", "secret-relay"), view("GET", false)))
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> {
                    assertThat(exception.getMessage()).doesNotContain(encoded);
                    assertThat(exception.getMessage()).doesNotContain("secret-relay");
                });
    }
}
