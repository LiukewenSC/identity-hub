package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.host.ExternalIdentityResolver;
import com.cu.sso.plugin.core.host.PluginBootstrap;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthenticatedPrincipal;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Response;

import java.util.Optional;

/**
 * SAML 2.0 认证源插件：SP 发起、回调两阶段校验、NameID 本地映射。
 * 认证轨迹的核验与回填由宿主独占；插件只维护 RelayState/AuthnRequest 上下文。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlPlugin implements RedirectAuthenticationPlugin {

    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;
    private static final String PLUGIN_ID = "system_plugin_saml";
    private static final String CALLBACK_COOKIE_NAME = "saml_relay_state";

    private final SamlAuthContextRepository contextRepository;
    private final SamlProtocolContextService contextService;
    private final SamlAuthnRequestBuilder requestBuilder;
    private final SamlResponseParser responseParser;
    private final SamlSignatureValidator signatureValidator;
    private final SamlResponseValidator responseValidator;
    private final SamlIdentityExtractor identityExtractor;
    private final ExternalIdentityResolver externalIdentityResolver;

    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public SamlPlugin(SamlAuthContextRepository contextRepository,
                      SamlProtocolContextService contextService,
                      SamlAuthnRequestBuilder requestBuilder,
                      SamlResponseParser responseParser,
                      SamlSignatureValidator signatureValidator,
                      SamlResponseValidator responseValidator,
                      SamlIdentityExtractor identityExtractor,
                      ExternalIdentityResolver externalIdentityResolver) {
        this.contextRepository = contextRepository;
        this.contextService = contextService;
        this.requestBuilder = requestBuilder;
        this.responseParser = responseParser;
        this.signatureValidator = signatureValidator;
        this.responseValidator = responseValidator;
        this.identityExtractor = identityExtractor;
        this.externalIdentityResolver = externalIdentityResolver;
    }

    @Override
    public void initialize(PluginBootstrap bootstrap) {
        SamlOpenSamlBootstrap.initialize();
        if (bootstrap != null && bootstrap.traceTtlSeconds() > 0) {
            this.traceTtlSeconds = bootstrap.traceTtlSeconds();
        }
        contextRepository.initializeSchema();
    }

    @Override
    public String authenticationPluginId() {
        return PLUGIN_ID;
    }

    @Override
    public String displayName() {
        return "SAML Login";
    }

    @Override
    public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
        SamlPluginConfig config = SamlPluginConfig.fromJson(instanceView.getAttributes());
        SamlAuthContext context = contextService.createContext(traceId, traceTtlSeconds);
        contextRepository.save(context);
        return requestBuilder.build(config, context);
    }

    @Override
    public Optional<String> resolveTraceId(RedirectCallbackRequest request) {
        String relayState = requireBrowserBoundRelayState(request);
        return Optional.of(findContext(relayState).getTraceId());
    }

    @Override
    public AuthResult evaluateCallback(RedirectCallbackRequest request, AuthTraceView trace) {
        String relayState = requireBrowserBoundRelayState(request);
        SamlAuthContext context = findContext(relayState);
        if (!context.getTraceId().equals(trace.getTraceId())) {
            throw invalidState();
        }

        AuthenticationPluginInstanceView instanceView = request.getAuthenticationPluginInstanceView();
        SamlPluginConfig config = SamlPluginConfig.fromJson(instanceView.getAttributes());
        String samlResponse = request.getParameters().get("SAMLResponse");
        if (samlResponse == null || samlResponse.isBlank()) {
            throw invalidResponse();
        }

        Response response = responseParser.parse(samlResponse);
        signatureValidator.validate(response, config);
        Assertion assertion = responseValidator.validate(response, config, context.getRequestId());

        String nameId = identityExtractor.extractNameId(assertion);
        AuthenticatedPrincipal principal = identityExtractor.resolveLocalUser(
                instanceView, nameId, externalIdentityResolver);
        String displayName = identityExtractor.extractAttribute(assertion, config.getDisplayNameAttribute());
        if (displayName == null || displayName.isBlank()) {
            displayName = principal.getDisplayName();
        }

        // 上下文一次性消费：与宿主轨迹回填同处宿主事务，失败一并回滚。
        if (contextRepository.consumeByState(relayState) != 1) {
            throw invalidState();
        }

        AuthResult result = AuthResult.success(principal.getUsername(), principal.getUserId(),
                principal.getEmployeeNo(), displayName);
        result.setExternalSubject(nameId);
        return result;
    }

    @Override
    public boolean supportFirstAuth() {
        return true;
    }

    @Override
    public boolean supportSecondAuth() {
        return false;
    }

    @Override
    public String callbackCookieName() {
        return CALLBACK_COOKIE_NAME;
    }

    private String requireBrowserBoundRelayState(RedirectCallbackRequest request) {
        String relayState = request.getParameters().get("RelayState");
        if (relayState == null || relayState.isBlank()
                || !relayState.equals(request.getCookies().get(CALLBACK_COOKIE_NAME))) {
            throw invalidState();
        }
        return relayState;
    }

    private SamlAuthContext findContext(String relayState) {
        return contextRepository.findByState(relayState).orElseThrow(this::invalidState);
    }

    private AuthenticationPluginException invalidState() {
        return new AuthenticationPluginException(PluginErrorCode.INVALID_PROTOCOL_STATE);
    }

    private AuthenticationPluginException invalidResponse() {
        return new AuthenticationPluginException(PluginErrorCode.AUTHENTICATION_FAILED, "SAML_INVALID_RESPONSE");
    }
}
