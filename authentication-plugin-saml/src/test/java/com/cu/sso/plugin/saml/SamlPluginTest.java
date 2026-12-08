package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.host.ExternalIdentityResolver;
import com.cu.sso.plugin.core.host.PluginBootstrap;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthenticatedPrincipal;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Response;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SamlPluginTest {

    private static SamlTestSupport.TestIdentity idp;
    private static SamlTestSupport.TestIdentity idpB;

    private final SamlAuthContextRepository contextRepository = mock(SamlAuthContextRepository.class);
    private final SamlProtocolContextService contextService = mock(SamlProtocolContextService.class);
    private final SamlAuthnRequestBuilder requestBuilder = mock(SamlAuthnRequestBuilder.class);
    private final SamlResponseParser responseParser = mock(SamlResponseParser.class);
    private final SamlSignatureValidator signatureValidator = mock(SamlSignatureValidator.class);
    private final SamlResponseValidator responseValidator = mock(SamlResponseValidator.class);
    private final SamlIdentityExtractor identityExtractor = mock(SamlIdentityExtractor.class);
    private final ExternalIdentityResolver externalIdentityResolver = mock(ExternalIdentityResolver.class);
    private AuthenticationPluginInstanceView source;
    private SamlPlugin plugin;

    @BeforeAll
    static void setUpIdentity() throws Exception {
        idp = SamlTestSupport.identity("idp-plugin-test");
        idpB = SamlTestSupport.identity("idp-plugin-test-b");
    }

    @BeforeEach
    void setUp() {
        source = source("saml-instance");
        plugin = new SamlPlugin(contextRepository, contextService, requestBuilder, responseParser,
                signatureValidator, responseValidator, identityExtractor, externalIdentityResolver);
        plugin.initialize(new PluginBootstrap(null, 3600, Map.of()));
    }

    @Test
    void buildAuthUrlSavesContextAndUsesCurrentInstanceConfig() {
        SamlAuthContext context = context("trace-1", "relay-1");
        when(contextService.createContext("trace-1", 3600)).thenReturn(context);
        when(requestBuilder.build(any(SamlPluginConfig.class), eq(context))).thenReturn("http://idp/sso");

        assertThat(plugin.buildAuthUrl(source, "trace-1", null)).isEqualTo("http://idp/sso");
        verify(contextRepository).save(context);
    }

    @Test
    void resolveTraceIdIsReadOnlyAndRequiresBrowserCookie() {
        when(contextRepository.findByState("relay-1")).thenReturn(Optional.of(context("trace-1", "relay-1")));

        assertThat(plugin.resolveTraceId(request(Map.of(
                "RelayState", "relay-1", "SAMLResponse", "response"),
                Map.of("saml_relay_state", "relay-1")))).contains("trace-1");
        verify(contextRepository, never()).consumeByState(any());
    }

    @Test
    void resolveTraceIdRejectsMissingOrMismatchedCookie() {
        assertThatThrownBy(() -> plugin.resolveTraceId(request(
                Map.of("RelayState", "relay-1"), Map.of())))
                .isInstanceOf(AuthenticationPluginException.class);
        assertThatThrownBy(() -> plugin.resolveTraceId(request(
                Map.of("RelayState", "relay-1"), Map.of("saml_relay_state", "other"))))
                .isInstanceOf(AuthenticationPluginException.class);
        verify(contextRepository, never()).findByState(any());
    }

    @Test
    void resolveTraceIdRejectsExpiredContext() {
        when(contextRepository.findByState("relay-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> plugin.resolveTraceId(request(
                Map.of("RelayState", "relay-1"), Map.of("saml_relay_state", "relay-1"))))
                .isInstanceOf(AuthenticationPluginException.class);
    }

    @Test
    void evaluateCallbackReturnsIdentityAndConsumesContext() {
        SamlAuthContext context = context("trace-1", "relay-1");
        Response response = mock(Response.class);
        Assertion assertion = mock(Assertion.class);
        when(contextRepository.findByState("relay-1")).thenReturn(Optional.of(context));
        when(responseParser.parse("response")).thenReturn(response);
        when(responseValidator.validate(eq(response), any(SamlPluginConfig.class), eq("_request-1")))
                .thenReturn(assertion);
        when(identityExtractor.extractNameId(assertion)).thenReturn("admin");
        when(identityExtractor.extractAttribute(assertion, "displayName")).thenReturn(null);
        when(identityExtractor.resolveLocalUser(source, "admin", externalIdentityResolver))
                .thenReturn(new AuthenticatedPrincipal(1L, "E0001", "admin", "Administrator"));
        when(contextRepository.consumeByState("relay-1")).thenReturn(1);

        AuthResult result = plugin.evaluateCallback(request(Map.of(
                "RelayState", "relay-1", "SAMLResponse", "response"),
                Map.of("saml_relay_state", "relay-1")), traceView("trace-1"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getUsername()).isEqualTo("admin");
        assertThat(result.getUserId()).isEqualTo(1L);
        assertThat(result.getEmployeeNo()).isEqualTo("E0001");
        assertThat(result.getDisplayName()).isEqualTo("Administrator");
        assertThat(result.getExternalSubject()).isEqualTo("admin");
        verify(signatureValidator).validate(eq(response), any(SamlPluginConfig.class));
        verify(contextRepository).consumeByState("relay-1");
    }

    @Test
    void evaluateCallbackUsesSamlDisplayNameAttribute() {
        SamlAuthContext context = context("trace-1", "relay-1");
        Response response = mock(Response.class);
        Assertion assertion = mock(Assertion.class);
        when(contextRepository.findByState("relay-1")).thenReturn(Optional.of(context));
        when(responseParser.parse("response")).thenReturn(response);
        when(responseValidator.validate(eq(response), any(SamlPluginConfig.class), eq("_request-1")))
                .thenReturn(assertion);
        when(identityExtractor.extractNameId(assertion)).thenReturn("admin");
        when(identityExtractor.extractAttribute(assertion, "displayName")).thenReturn("SAML Admin");
        when(identityExtractor.resolveLocalUser(source, "admin", externalIdentityResolver))
                .thenReturn(new AuthenticatedPrincipal(1L, "E0001", "admin", "Administrator"));
        when(contextRepository.consumeByState("relay-1")).thenReturn(1);

        AuthResult result = plugin.evaluateCallback(request(Map.of(
                "RelayState", "relay-1", "SAMLResponse", "response"),
                Map.of("saml_relay_state", "relay-1")), traceView("trace-1"));

        assertThat(result.getDisplayName()).isEqualTo("SAML Admin");
    }

    @Test
    void evaluateCallbackRejectsReplayWhenContextAlreadyConsumed() {
        SamlAuthContext context = context("trace-1", "relay-1");
        Response response = mock(Response.class);
        Assertion assertion = mock(Assertion.class);
        when(contextRepository.findByState("relay-1")).thenReturn(Optional.of(context));
        when(responseParser.parse("response")).thenReturn(response);
        when(responseValidator.validate(eq(response), any(SamlPluginConfig.class), eq("_request-1")))
                .thenReturn(assertion);
        when(identityExtractor.extractNameId(assertion)).thenReturn("admin");
        when(identityExtractor.extractAttribute(assertion, "displayName")).thenReturn(null);
        when(identityExtractor.resolveLocalUser(source, "admin", externalIdentityResolver))
                .thenReturn(new AuthenticatedPrincipal(1L, "E0001", "admin", "Administrator"));
        when(contextRepository.consumeByState("relay-1")).thenReturn(0);

        assertThatThrownBy(() -> plugin.evaluateCallback(request(Map.of(
                "RelayState", "relay-1", "SAMLResponse", "response"),
                Map.of("saml_relay_state", "relay-1")), traceView("trace-1")))
                .isInstanceOf(AuthenticationPluginException.class);
    }

    @Test
    void evaluateCallbackRejectsContextOfAnotherTraceBeforeParsing() {
        when(contextRepository.findByState("relay-1")).thenReturn(Optional.of(context("trace-2", "relay-1")));

        assertThatThrownBy(() -> plugin.evaluateCallback(request(Map.of(
                "RelayState", "relay-1", "SAMLResponse", "response"),
                Map.of("saml_relay_state", "relay-1")), traceView("trace-1")))
                .isInstanceOf(AuthenticationPluginException.class);
        verify(responseParser, never()).parse(any());
    }

    @Test
    void evaluateCallbackRejectsMissingResponseBeforeParsing() {
        when(contextRepository.findByState("relay-1")).thenReturn(Optional.of(context("trace-1", "relay-1")));

        assertThatThrownBy(() -> plugin.evaluateCallback(request(Map.of(
                "RelayState", "relay-1"), Map.of("saml_relay_state", "relay-1")), traceView("trace-1")))
                .isInstanceOf(AuthenticationPluginException.class);
        verify(responseParser, never()).parse(any());
    }

    @Test
    void buildAuthUrlUsesEachInstanceConfigIndependently() {
        SamlAuthContext contextA = context("trace-a", "relay-a");
        SamlAuthContext contextB = context("trace-b", "relay-b");
        when(contextService.createContext("trace-a", 3600)).thenReturn(contextA);
        when(contextService.createContext("trace-b", 3600)).thenReturn(contextB);
        org.mockito.ArgumentCaptor<SamlPluginConfig> captor =
                org.mockito.ArgumentCaptor.forClass(SamlPluginConfig.class);
        when(requestBuilder.build(captor.capture(), any())).thenReturn("url-a", "url-b");

        AuthenticationPluginInstanceView sourceA = source("saml-a", "http://idp-a/sso", "sp-a",
                idp.certificateBase64());
        AuthenticationPluginInstanceView sourceB = source("saml-b", "http://idp-b/sso", "sp-b",
                idpB.certificateBase64());

        assertThat(plugin.buildAuthUrl(sourceA, "trace-a", null)).isEqualTo("url-a");
        assertThat(plugin.buildAuthUrl(sourceB, "trace-b", null)).isEqualTo("url-b");

        assertThat(captor.getAllValues()).hasSize(2);
        assertThat(captor.getAllValues().get(0).getIdpSsoUrl()).isEqualTo("http://idp-a/sso");
        assertThat(captor.getAllValues().get(0).getSpEntityId()).isEqualTo("sp-a");
        assertThat(captor.getAllValues().get(1).getIdpSsoUrl()).isEqualTo("http://idp-b/sso");
        assertThat(captor.getAllValues().get(1).getSpEntityId()).isEqualTo("sp-b");
        assertThat(captor.getAllValues().get(0).getIdpCertificate())
                .isNotEqualTo(captor.getAllValues().get(1).getIdpCertificate());
    }

    @Test
    void evaluateCallbackWorksEndToEndWithRealProtocolComponents() {        InMemoryRepository repository = new InMemoryRepository();
        SamlAuthContext context = context("trace-1", "relay-1");
        repository.save(context);
        when(externalIdentityResolver.resolve(any(AuthenticationPluginInstanceView.class), eq("admin")))
                .thenReturn(Optional.of(new AuthenticatedPrincipal(1L, "E0001", "admin", "Administrator")));
        SamlPlugin realPlugin = new SamlPlugin(repository, new SamlProtocolContextService(),
                new SamlAuthnRequestBuilder(), new SamlResponseParser(), new SamlSignatureValidator(),
                new SamlResponseValidator(), new SamlIdentityExtractor(), externalIdentityResolver);
        realPlugin.initialize(new PluginBootstrap(null, 3600, Map.of()));

        SamlTestSupport.ResponseOptions options = new SamlTestSupport.ResponseOptions(idp);
        options.requestId = context.getRequestId();
        String encoded = SamlTestSupport.buildResponse(options);

        AuthResult result = realPlugin.evaluateCallback(request(Map.of(
                "RelayState", "relay-1", "SAMLResponse", encoded),
                Map.of("saml_relay_state", "relay-1")), traceView("trace-1"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getUsername()).isEqualTo("admin");
        assertThat(result.getDisplayName()).isEqualTo("Administrator");
        assertThat(repository.findByState("relay-1")).isEmpty();

        assertThatThrownBy(() -> realPlugin.evaluateCallback(request(Map.of(
                "RelayState", "relay-1", "SAMLResponse", encoded),
                Map.of("saml_relay_state", "relay-1")), traceView("trace-1")))
                .isInstanceOf(AuthenticationPluginException.class);
    }

    private RedirectCallbackRequest request(Map<String, String> parameters, Map<String, String> cookies) {
        return new RedirectCallbackRequest(source, parameters, cookies);
    }

    private SamlAuthContext context(String traceId, String relayState) {
        SamlAuthContext context = new SamlAuthContext();
        context.setTraceId(traceId);
        context.setState(relayState);
        context.setRequestId("_request-1");
        context.setCreatedAt(0);
        context.setExpiresAt(Long.MAX_VALUE);
        return context;
    }

    private AuthTraceView traceView(String traceId) {
        return new AuthTraceView(traceId, "login-1", "saml-instance", "auth_uuid_saml",
                null, 0L, Long.MAX_VALUE);
    }

    private AuthenticationPluginInstanceView source(String instanceId) {
        return source(instanceId, "http://localhost:9010/saml/sso", "sp-test", idp.certificateBase64());
    }

    private AuthenticationPluginInstanceView source(String instanceId, String idpSsoUrl,
                                                    String spEntityId, String certificateBase64) {
        return new AuthenticationPluginInstanceView(instanceId, "system_plugin_saml", "SAML Login", """
                {
                  "idpEntityId":"idp-test",
                  "idpSsoUrl":"%s",
                  "spEntityId":"%s",
                  "acsUrl":"http://localhost:9001/api/bff/v2.0/public/authenticate/saml/callback",
                  "idpCertificate":"%s"
                }
                """.formatted(idpSsoUrl, spEntityId, certificateBase64));
    }

    private static final class InMemoryRepository implements SamlAuthContextRepository {

        private final java.util.Map<String, SamlAuthContext> contexts = new java.util.concurrent.ConcurrentHashMap<>();

        @Override
        public void initializeSchema() {
        }

        @Override
        public void save(SamlAuthContext context) {
            contexts.put(context.getState(), context);
        }

        @Override
        public Optional<SamlAuthContext> findByState(String state) {
            return Optional.ofNullable(contexts.get(state));
        }

        @Override
        public int consumeByState(String state) {
            return contexts.remove(state) == null ? 0 : 1;
        }

        @Override
        public void deleteByTraceId(String traceId) {
            contexts.values().removeIf(context -> context.getTraceId().equals(traceId));
        }
    }
}
