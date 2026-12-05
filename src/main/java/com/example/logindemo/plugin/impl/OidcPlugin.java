package com.example.logindemo.plugin.impl;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.AuthTrace;
import com.example.logindemo.model.AuthType;
import com.example.logindemo.model.OidcAuthContext;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.oidc.OidcAuthorizationUrlBuilder;
import com.example.logindemo.oidc.OidcIdTokenValidator;
import com.example.logindemo.oidc.OidcTokenClient;
import com.example.logindemo.oidc.OidcTokenResponse;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.RedirectAuthenticationPlugin;
import com.example.logindemo.plugin.RedirectCallbackRequest;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.OidcAuthContextRepository;
import com.example.logindemo.service.impl.ExternalIdentityResolver;
import com.example.logindemo.service.impl.OidcProtocolContextService;
import com.example.logindemo.service.impl.OidcTraceService;
import com.nimbusds.jwt.JWTClaimsSet;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 真实 OIDC 认证源插件：构造授权 URL、验证回调并回填认证轨迹。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Component
public class OidcPlugin implements RedirectAuthenticationPlugin {

    /** 登录 Demo 配置。 */
    private final AppProperties appProperties;

    /** 认证轨迹仓储。 */
    private final AuthTraceRepository authTraceRepository;

    /** OIDC 协议上下文仓储。 */
    private final OidcAuthContextRepository oidcAuthContextRepository;

    /** 用于生成 state、nonce 与 PKCE 上下文的服务。 */
    private final OidcProtocolContextService protocolContextService;

    /** OIDC 授权 URL 构造器。 */
    private final OidcAuthorizationUrlBuilder authorizationUrlBuilder;

    /** OIDC 授权码交换客户端。 */
    private final OidcTokenClient tokenClient;

    /** OIDC ID Token 校验器。 */
    private final OidcIdTokenValidator idTokenValidator;

    /** 外部身份到本地账号的解析服务。 */
    private final ExternalIdentityResolver identityResolver;

    /** 认证轨迹与协议上下文的事务性回填服务。 */
    private final OidcTraceService traceService;

    public OidcPlugin(AppProperties appProperties,
                      AuthTraceRepository authTraceRepository,
                      OidcAuthContextRepository oidcAuthContextRepository,
                      OidcProtocolContextService protocolContextService,
                      OidcAuthorizationUrlBuilder authorizationUrlBuilder,
                      OidcTokenClient tokenClient,
                      OidcIdTokenValidator idTokenValidator,
                      ExternalIdentityResolver identityResolver,
                      OidcTraceService traceService) {
        this.appProperties = appProperties;
        this.authTraceRepository = authTraceRepository;
        this.oidcAuthContextRepository = oidcAuthContextRepository;
        this.protocolContextService = protocolContextService;
        this.authorizationUrlBuilder = authorizationUrlBuilder;
        this.tokenClient = tokenClient;
        this.idTokenValidator = idTokenValidator;
        this.identityResolver = identityResolver;
        this.traceService = traceService;
    }

    /** 返回配置的 OIDC 插件 ID。 */
    @Override
    public String authId() {
        return appProperties.getOidc().getAuthId();
    }

    /** 返回登录页展示名称。 */
    @Override
    public String displayName() {
        return "OIDC Login";
    }

    /** OIDC 属于跳转到外部 IdP 的认证方式。 */
    @Override
    public AuthType authType() {
        return AuthType.REDIRECT;
    }

    /** 为 trace 创建并持久化 OIDC 上下文，然后返回外部授权 URL。 */
    @Override
    public String buildAuthUrl(String traceId, String enterpriseAuthId, String redirectUri) {
        AppProperties.Oidc properties = appProperties.getOidc();
        if (!properties.getEnterpriseAuthId().equals(enterpriseAuthId)) {
            throw new BusinessException(ErrorCode.AUTH_SOURCE_NOT_FOUND);
        }
        OidcAuthContext context = protocolContextService.createContext(
                traceId, appProperties.getTraceTtlSeconds());
        oidcAuthContextRepository.save(context);
        return authorizationUrlBuilder.build(context);
    }

    /** 验证 OIDC 回调、解析本地身份并事务性回填 trace。 */
    @Override
    public AuthResult handleCallback(RedirectCallbackRequest request) {
        Map<String, String> parameters = request.getParameters();
        if (parameters.containsKey("error")) {
            return AuthResult.failure(ErrorCode.AUTHENTICATION_FAILED.getCode(),
                    "OIDC authorization was not completed");
        }
        String state = parameters.get("state");
        String code = parameters.get("code");
        if (state == null || state.isBlank() || code == null || code.isBlank()) {
            throw new BusinessException(ErrorCode.OIDC_INVALID_STATE);
        }

        OidcAuthContext context = oidcAuthContextRepository.findByState(state)
                .orElseThrow(() -> new BusinessException(ErrorCode.OIDC_INVALID_STATE));
        AuthTrace trace = authTraceRepository.findById(context.getTraceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.OIDC_INVALID_STATE));
        AppProperties.Oidc properties = appProperties.getOidc();
        if (!properties.getAuthId().equals(trace.getAuthId())
                || !request.getEnterpriseAuthId().equals(trace.getEnterpriseAuthId())) {
            throw new BusinessException(ErrorCode.OIDC_INVALID_STATE);
        }

        OidcTokenResponse tokenResponse = tokenClient.exchangeCode(code, context.getCodeVerifier());
        JWTClaimsSet claims = idTokenValidator.validate(tokenResponse.getIdToken(), context.getNonce());
        UdAccount account = identityResolver.resolve(
                properties.getAuthId(), properties.getIssuer(), claims.getSubject());
        Object nameClaim = claims.getClaim("name");
        String displayName = nameClaim instanceof String name ? name : null;
        if (displayName == null || displayName.isBlank()) {
            displayName = account.getDisplayName();
        }

        traceService.markAuthenticated(context, trace, account, claims.getSubject(), displayName);
        return AuthResult.success(account.getUsername(), account.getUuid(), displayName,
                trace.getTraceId(), trace.getLoginStateId());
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
}
