package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.core.RedirectAuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.model.AuthResult;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticatedPrincipal;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.RedirectCallbackRequest;
import com.nimbusds.jwt.JWTClaimsSet;
import java.util.Map;
import java.util.Optional;

/**
 * 内置 OIDC 认证插件：按认证源实例配置完成授权码登录、回调校验和本地用户映射。
 * 插件只依赖认证契约模块：协议上下文由自己写入 scoped cache，认证轨迹的核验与回填归宿主。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcPlugin implements RedirectAuthenticationPlugin {

    /** 插件类型 ID。 */
    public static final String SYSTEM_PLUGIN_OIDC = "system_plugin_oidc";

    /** 宿主未交付有效期时的兜底值（秒）。 */
    private static final int FALLBACK_TRACE_TTL_SECONDS = 3600;

    /** 插件私有协议上下文 Store，读写与一次性消费都在本插件内完成。 */
    private final OidcAuthContextStore oidcAuthContextStore;

    /** 用于生成 state、nonce 与 PKCE 上下文的服务。 */
    private final OidcProtocolContextService protocolContextService;

    /** OIDC 授权 URL 构造器。 */
    private final OidcAuthorizationUrlBuilder authorizationUrlBuilder;

    /** OIDC 授权码交换客户端。 */
    private final OidcTokenClient tokenClient;

    /** OIDC ID Token 校验器。 */
    private final OidcIdTokenValidator idTokenValidator;

    /** 协议主体到本地账号的解析服务，由宿主实现契约接口。 */
    private final ExternalIdentityResolver externalIdentityResolver;

    /** 协议上下文有效期，与宿主认证轨迹有效期对齐。 */
    private int traceTtlSeconds = FALLBACK_TRACE_TTL_SECONDS;

    public OidcPlugin(OidcAuthContextStore oidcAuthContextStore,
                      OidcProtocolContextService protocolContextService,
                      OidcAuthorizationUrlBuilder authorizationUrlBuilder,
                      OidcTokenClient tokenClient,
                      OidcIdTokenValidator idTokenValidator,
                      ExternalIdentityResolver externalIdentityResolver) {
        this.oidcAuthContextStore = oidcAuthContextStore;
        this.protocolContextService = protocolContextService;
        this.authorizationUrlBuilder = authorizationUrlBuilder;
        this.tokenClient = tokenClient;
        this.idTokenValidator = idTokenValidator;
        this.externalIdentityResolver = externalIdentityResolver;
    }

    /** 宿主完成初始化后回调：对齐轨迹有效期；协议上下文由 scoped cache 承载。 */
    @Override
    public void initialize(PluginBootstrap bootstrap) {
        this.traceTtlSeconds = bootstrap.traceTtlSeconds() > 0
                ? bootstrap.traceTtlSeconds() : FALLBACK_TRACE_TTL_SECONDS;
    }

    @Override
    public String authenticationPluginId() {
        return SYSTEM_PLUGIN_OIDC;
    }

    @Override
    public String displayName() {
        return "OIDC Login";
    }

    /** 为 trace 创建并持久化 OIDC 上下文，然后使用当前实例配置返回外部授权 URL。 */
    @Override
    public String buildAuthUrl(AuthenticationPluginInstanceView instanceView, String traceId, String redirectUri) {
        OidcPluginConfig config = OidcPluginConfig.fromJson(instanceView.attributes());
        OidcAuthContext context = protocolContextService.createContext(traceId, traceTtlSeconds);
        oidcAuthContextStore.save(context);
        return authorizationUrlBuilder.build(config, context);
    }

    /** 第一阶段：用回调 state 定位认证轨迹；只读，不消费协议上下文。 */
    @Override
    public Optional<String> resolveTraceId(RedirectCallbackRequest request) {
        String state = requireBrowserBoundState(request);
        OidcAuthContext context = findContext(state);
        return Optional.of(context.getTraceId());
    }

    /** 第二阶段：验证授权响应与 ID Token，消费协议上下文并返回认证身份。 */
    @Override
    public AuthResult evaluateCallback(RedirectCallbackRequest request, AuthTraceView trace) {
        Map<String, String> parameters = request.parameters();
        String state = requireBrowserBoundState(request);
        if (parameters.containsKey("error")) {
            throw AuthenticationException.failed(AuthenticationPluginErrors.AUTHENTICATION_FAILED);
        }
        String code = parameters.get("code");
        if (code == null || code.isBlank()) {
            throw invalidState();
        }

        OidcAuthContext context = findContext(state);
        if (!context.getTraceId().equals(trace.traceId())) {
            throw invalidState();
        }

        AuthenticationPluginInstanceView instanceView = request.authenticationPluginInstanceView();
        OidcPluginConfig config = OidcPluginConfig.fromJson(instanceView.attributes());
        OidcTokenResponse tokenResponse = tokenClient.exchangeCode(config, code, context.getCodeVerifier());
        JWTClaimsSet claims = idTokenValidator.validate(config, tokenResponse.getIdToken(), context.getNonce());
        AuthenticatedPrincipal principal = externalIdentityResolver.resolve(instanceView, claims.getSubject())
                .orElseThrow(() -> AuthenticationException.failed(AuthenticationPluginErrors.AUTHENTICATION_FAILED));

        Object nameClaim = claims.getClaim("name");
        String displayName = nameClaim instanceof String name ? name : null;
        if (displayName == null || displayName.isBlank()) {
            displayName = principal.displayName();
        }

        // 一次性消费协议上下文：缓存 getAndDelete 原子完成，不依赖数据库事务回滚。
        if (oidcAuthContextStore.consumeByState(state) != 1) {
            throw invalidState();
        }

        return AuthResult.success(principal.username(), principal.userId(),
                principal.employeeNo(), displayName, claims.getSubject());
    }

    /** OIDC 支持作为第一步认证源。 */
    @Override
    public boolean supportFirstAuth() {
        return true;
    }

    /** 当前不实现 OIDC 作为第二步认证源。 */
    @Override
    public boolean supportSecondAuth() {
        return false;
    }

    @Override
    public String callbackCookieName() {
        return "oidc_state";
    }

    /** 校验回调 state 与浏览器绑定 Cookie 一致；不一致视为协议状态无效。 */
    private String requireBrowserBoundState(RedirectCallbackRequest request) {
        String state = request.parameters().get("state");
        if (state == null || state.isBlank()
                || !state.equals(request.cookies().get(callbackCookieName()))) {
            throw invalidState();
        }
        return state;
    }

    private OidcAuthContext findContext(String state) {
        return oidcAuthContextStore.findByState(state).orElseThrow(this::invalidState);
    }

    private AuthenticationException invalidState() {
        return AuthenticationException.invalidRequest(AuthenticationPluginErrors.OIDC_INVALID_STATE);
    }
}
