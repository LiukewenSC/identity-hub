package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.plugin.authentication.core.RedirectAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticatedPrincipal;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;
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

    /** 插件类型 ID。 */
    public static final String SYSTEM_PLUGIN_SAML = "system_plugin_saml";

    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;
    private static final String CALLBACK_COOKIE_NAME = "saml_relay_state";

    private final SamlAuthContextStore contextStore;
    private final SamlProtocolContextService contextService;
    private final SamlAuthnRequestBuilder requestBuilder;
    private final SamlResponseParser responseParser;
    private final SamlSignatureValidator signatureValidator;
    private final SamlResponseValidator responseValidator;
    private final SamlIdentityExtractor identityExtractor;
    private final ExternalIdentityResolver externalIdentityResolver;

    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public SamlPlugin(SamlAuthContextStore contextStore,
                      SamlProtocolContextService contextService,
                      SamlAuthnRequestBuilder requestBuilder,
                      SamlResponseParser responseParser,
                      SamlSignatureValidator signatureValidator,
                      SamlResponseValidator responseValidator,
                      SamlIdentityExtractor identityExtractor,
                      ExternalIdentityResolver externalIdentityResolver) {
        this.contextStore = contextStore;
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
    }

    @Override
    public String authenticationPluginId() {
        return SYSTEM_PLUGIN_SAML;
    }

    @Override
    public String displayName() {
        return "SAML Login";
    }

    @Override
    public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
        SamlPluginConfig config = SamlPluginConfig.fromJson(instanceView.attributes());
        SamlAuthContext context = contextService.createContext(traceId, traceTtlSeconds);
        contextStore.save(context);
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
        if (!context.getTraceId().equals(trace.traceId())) {
            throw invalidState();
        }

        AuthenticationPluginInstanceView instanceView = request.authenticationPluginInstanceView();
        SamlPluginConfig config = SamlPluginConfig.fromJson(instanceView.attributes());
        String samlResponse = request.parameters().get("SAMLResponse");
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
            displayName = principal.displayName();
        }

        // 上下文一次性消费：缓存 getAndDelete 原子完成，不依赖数据库事务回滚。
        if (contextStore.consumeByState(relayState) != 1) {
            throw invalidState();
        }

        return AuthResult.success(principal.username(), principal.userId(),
                principal.employeeNo(), displayName, nameId);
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
        String relayState = request.parameters().get("RelayState");
        if (relayState == null || relayState.isBlank()
                || !relayState.equals(request.cookies().get(CALLBACK_COOKIE_NAME))) {
            throw invalidState();
        }
        return relayState;
    }

    private SamlAuthContext findContext(String relayState) {
        return contextStore.findByState(relayState).orElseThrow(this::invalidState);
    }

    private AuthenticationException invalidState() {
        return AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_PROTOCOL_STATE);
    }

    private AuthenticationException invalidResponse() {
        return AuthenticationException.failed(SamlPluginErrors.SAML_INVALID_RESPONSE);
    }
}
