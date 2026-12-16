package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opensaml.saml.saml2.core.Response;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 SAML 应用插件的应用解析、授权请求解析与两种发起模式的回跳。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlApplicationPluginTest {

    private static final String ACS = "http://localhost:8080/acs";
    private static final String BASE_URL = "http://localhost:9001";

    @TempDir
    Path tempDir;

    private ApplicationPluginInstanceView application;
    private SamlApplicationPlugin plugin;

    @BeforeEach
    void setUp() {
        application = SamlTestSupport.application(
                "sp-test", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED);
        SamlSigningKeyManager keyManager = new SamlSigningKeyManager(
                SamlTestSupport.stateService(), new ObjectMapper());
        SamlApplicationConfigParser configParser = new SamlApplicationConfigParser(new ObjectMapper());
        plugin = new SamlApplicationPlugin(
                configParser,
                new SamlAuthnRequestParser(),
                new SamlResponseBuilder(keyManager),
                SamlTestSupport.userDirectory(),
                new SamlLogoutService(
                        new SamlLogoutRequestParser(),
                        new SamlLogoutResponseBuilder(keyManager),
                        configParser,
                        SamlTestSupport.userDirectory()));
        SamlTestSupport.setRequestContext(BASE_URL);
    }

    @AfterEach
    void tearDown() {
        SamlTestSupport.clearRequestContext();
    }

    @Test
    void resolvesApplicationBySpEntityId() {
        Optional<ApplicationPluginInstanceView> resolved =
                plugin.resolveApplication(SamlTestSupport.registry(application),
                        Map.of("sp", "sp-test"));

        assertThat(resolved).containsSame(application);
    }

    @Test
    void portalLaunchUrlPointsToIdpInitiatedEntryWithEncodedEntityId() {
        ApplicationPluginInstanceView uriSp = SamlTestSupport.application(
                "https://sp.example.com/metadata?x=1&y=2", ACS, SamlApplicationConfig.FORMAT_UNSPECIFIED);

        assertThat(plugin.portalLaunchUrl(uriSp)).isPresent()
                .get()
                .isEqualTo("/application/saml/authorize?sp="
                        + "https%3A%2F%2Fsp.example.com%2Fmetadata%3Fx%3D1%26y%3D2");
        assertThat(plugin.portalLaunchUrl(application)).isPresent()
                .get()
                .isEqualTo("/application/saml/authorize?sp=sp-test");
        assertThat(plugin.portalLaunchUrl(null)).isEmpty();
    }

    @Test
    void parsesSpInitiatedRequest() {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(
                application, requestParameters("state-1", null));

        assertThat(request.redirectUri()).isEqualTo(ACS);
        assertThat(request.httpMethod()).isEqualTo("POST");
        assertThat(parameter(request, "saml.requestId")).isEqualTo("_request-1");
        assertThat(parameter(request, "saml.acsUrl")).isEqualTo(ACS);
        assertThat(parameter(request, "saml.relayState")).isEqualTo("state-1");
        assertThat(parameter(request, "saml.idpInitiated")).isEqualTo("false");
    }

    @Test
    void parsesIdpInitiatedRequest() {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(
                application, Map.of("sp", "sp-test", "RelayState", "state-2"));

        assertThat(request.redirectUri()).isEqualTo(ACS);
        assertThat(request.httpMethod()).isEqualTo("POST");
        assertThat(parameter(request, "saml.idpInitiated")).isEqualTo("true");
        assertThat(parameter(request, "saml.relayState")).isEqualTo("state-2");
    }

    @Test
    void finishesSpInitiatedAuthorizationWithPostDirective() throws Exception {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(
                application, requestParameters("state-1", null));
        CrossSiteRedirectDirective directive = plugin.finishAuthorization(session(request, false));

        assertThat(directive.action()).isEqualTo(ACS);
        assertThat(directive.method()).isEqualTo("POST");
        String samlResponse = postParameter(directive, "SAMLResponse");
        assertThat(samlResponse).isNotBlank();
        assertThat(postParameter(directive, "RelayState")).isEqualTo("state-1");

        Response response = SamlTestSupport.parseResponse(samlResponse);
        assertThat(response.getInResponseTo()).isEqualTo("_request-1");
        assertThat(response.getDestination()).isEqualTo(ACS);
    }

    @Test
    void finishesIdpInitiatedAuthorizationWithoutInResponseTo() {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(
                application, Map.of("sp", "sp-test"));
        CrossSiteRedirectDirective directive = plugin.finishAuthorization(session(request, true));

        Response response = SamlTestSupport.parseResponse(postParameter(directive, "SAMLResponse"));
        assertThat(response.getInResponseTo()).isNull();
        assertThat(response.getDestination()).isEqualTo(ACS);
    }

    @Test
    void rejectsSpInitiatedSessionWithoutRequestId() {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(
                application, requestParameters(null, null));
        List<KeyValue> parameters = request.parameters().stream()
                .filter(parameter -> !"saml.requestId".equals(parameter.key()))
                .toList();
        ApplicationSessionView session = new ApplicationSessionView(
                application,
                "LS_1",
                1L,
                "E0001",
                "session-1",
                new ParsedAuthorizationRequest(request.redirectUri(), request.httpMethod(), parameters));

        assertThatThrownBy(() -> plugin.finishAuthorization(session))
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> assertThat(((ApplicationPluginException) exception).getErrorCode())
                        .isEqualTo(ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE));
    }

    @Test
    void rejectsAcsMismatchAtFinish() {
        ParsedAuthorizationRequest request = plugin.parseAuthorizationRequest(
                application, requestParameters(null, null));
        ApplicationSessionView session = new ApplicationSessionView(
                application,
                "LS_1",
                1L,
                "E0001",
                "session-1",
                new ParsedAuthorizationRequest("http://evil.example.com/acs", "POST", request.parameters()));

        assertThatThrownBy(() -> plugin.finishAuthorization(session))
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> assertThat(((ApplicationPluginException) exception).getErrorCode())
                        .isEqualTo(ApplicationPluginErrorCode.INVALID_REDIRECT_URI));
    }

    @Test
    void rejectsUnknownUserAtFinish() {
        ApplicationUserDirectory emptyDirectory = uuid -> Optional.empty();
        SamlSigningKeyManager keyManager = new SamlSigningKeyManager(
                SamlTestSupport.stateService(), new ObjectMapper());
        SamlApplicationConfigParser emptyConfigParser = new SamlApplicationConfigParser(new ObjectMapper());
        SamlApplicationPlugin emptyUserPlugin = new SamlApplicationPlugin(
                emptyConfigParser,
                new SamlAuthnRequestParser(),
                new SamlResponseBuilder(keyManager),
                emptyDirectory,
                new SamlLogoutService(
                        new SamlLogoutRequestParser(),
                        new SamlLogoutResponseBuilder(keyManager),
                        emptyConfigParser,
                        SamlTestSupport.userDirectory()));
        ParsedAuthorizationRequest request = emptyUserPlugin.parseAuthorizationRequest(
                application, requestParameters(null, null));

        assertThatThrownBy(() -> emptyUserPlugin.finishAuthorization(session(request, false)))
                .isInstanceOf(ApplicationPluginException.class)
                .satisfies(exception -> assertThat(((ApplicationPluginException) exception).getErrorCode())
                        .isEqualTo(ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE));
    }

    private Map<String, String> requestParameters(String relayState, String nameIdFormat) {
        SamlTestSupport.RequestSpec spec = new SamlTestSupport.RequestSpec();
        spec.destination = BASE_URL + "/application/saml/authorize";
        spec.acsUrl = ACS;
        spec.nameIdFormat = nameIdFormat;
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("SAMLRequest", SamlTestSupport.encodedAuthnRequest(spec));
        if (relayState != null) {
            parameters.put("RelayState", relayState);
        }
        return parameters;
    }

    private ApplicationSessionView session(ParsedAuthorizationRequest request, boolean idpInitiated) {
        List<KeyValue> parameters = new ArrayList<>(request.parameters());
        if (idpInitiated) {
            parameters.removeIf(parameter -> "saml.requestId".equals(parameter.key()));
        }
        return new ApplicationSessionView(
                application,
                "LS_1",
                1L,
                "E0001",
                "session-1",
                new ParsedAuthorizationRequest(request.redirectUri(), request.httpMethod(), parameters));
    }

    private String parameter(ParsedAuthorizationRequest request, String key) {
        return request.parameters().stream()
                .filter(parameter -> key.equals(parameter.key()))
                .map(KeyValue::value)
                .findFirst()
                .orElse(null);
    }

    private String postParameter(CrossSiteRedirectDirective directive, String key) {
        return directive.postParameters().stream()
                .filter(parameter -> key.equals(parameter.key()))
                .map(KeyValue::value)
                .findFirst()
                .orElse(null);
    }
}
