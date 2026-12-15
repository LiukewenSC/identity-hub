package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.plugin.application.oauth2.support.SignInUrlLaunchSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * OIDC 应用插件：校验 OIDC 授权请求，签发绑定 nonce/scope 的一次性授权码，
 * 并在登录完成时生成 GET 回跳指令；同时校验 RP 发起登出请求并给出处置结论。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcApplicationPlugin implements ApplicationPlugin {

    /** 插件标识。 */
    public static final String PLUGIN_ID = "oidc";

    /** 授权码/token 共享支持。 */
    private final OAuth2ProtocolSupport protocolSupport;

    /** OIDC 授权请求解析器。 */
    private final OidcAuthorizationRequestParser authorizationRequestParser;

    /** OIDC 应用配置解析器。 */
    private final OidcApplicationConfigParser configParser;

    /** JSON 处理器，用于写入 nonce/scope 协议数据。 */
    private final ObjectMapper objectMapper;

    /** RP 发起登出的协议校验与决策服务。 */
    private final OidcLogoutService logoutService;

    public OidcApplicationPlugin(OAuth2ProtocolSupport protocolSupport,
                                 OidcAuthorizationRequestParser authorizationRequestParser,
                                 OidcApplicationConfigParser configParser,
                                 ObjectMapper objectMapper,
                                 OidcLogoutService logoutService) {
        this.protocolSupport = protocolSupport;
        this.authorizationRequestParser = authorizationRequestParser;
        this.configParser = configParser;
        this.objectMapper = objectMapper;
        this.logoutService = logoutService;
    }

    /** 返回插件标识 oidc。 */
    @Override
    public String applicationPluginId() {
        return PLUGIN_ID;
    }

    /** 返回登录页/管理面展示名称。 */
    @Override
    public String displayName() {
        return "OIDC";
    }

    /**
     * 门户启动目标即实例登记的 SP 登录入口：OIDC 授权码流的 state/nonce 交易归 SP 所有，
     * 门户代拟授权请求会与 SP 既有的交易校验冲突，故这里只回登记值，由 SP 发起标准流程、
     * OP 复用已有登录会话快速签发。
     *
     * @param application 目标 OIDC 应用实例
     * @return 登记的合法 signInUrl；未登记或非法时返回空
     */
    @Override
    public Optional<String> portalLaunchUrl(ApplicationPluginInstanceView application) {
        return SignInUrlLaunchSupport.resolveLaunchUrl(application, objectMapper);
    }

    /** 交给 OIDC 专用解析器校验 response_type、openid scope、nonce 与回调地址。 */
    @Override
    public ParsedAuthorizationRequest parseAuthorizationRequest(
            ApplicationPluginInstanceView application, Map<String, String> parameters) {
        return authorizationRequestParser.parse(application, parameters);
    }

    /**
     * 登录完成：把 nonce/scope 与授权码一起写入 scoped cache，再生成 GET CSRD 把 code/state 送回 SP。
     * nonce 必须在 token 端点原样写入 id_token，因此不能在这一步丢弃。
     */
    @Override
    public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
        // 1. 读取应用配置并校验 OIDC 必需上下文。
        ApplicationPluginInstanceView application = session.applicationPluginInstance();
        OidcApplicationConfig config = configParser.parse(application);

        String redirectUri = session.redirectUri();
        if (redirectUri == null || redirectUri.isBlank()) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                    "invalid_request",
                    "OIDC redirect_uri is missing");
        }

        String nonce = session.parameter("nonce");
        if (nonce == null || nonce.isBlank()) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                    "invalid_request",
                    "OIDC nonce is missing");
        }

        String state = session.parameter("state");
        String scope = session.parameter("scope");
        if (scope == null || scope.isBlank()) {
            scope = String.join(" ", config.getScopes());
        }

        // 2. 签发授权码，protocol_data 中保存 nonce/scope 供 token 端点使用。
        String code = protocolSupport.issueAuthorizationCode(
                PLUGIN_ID,
                application.applicationPluginInstanceKey(),
                session.userId(),
                redirectUri,
                state,
                session.bindSessionId(),
                protocolData(nonce, scope));

        // 3. 生成 GET CSRD：code 与 state 回到 SP 的登记回调地址。
        List<KeyValue> parameters = new ArrayList<>();
        parameters.add(new KeyValue("code", code));
        if (state != null) {
            parameters.add(new KeyValue("state", state));
        }
        return new CrossSiteRedirectDirective(redirectUri, "GET", parameters, List.of());
    }

    /** 委托登出服务校验 RP 发起的登出请求并给出处置结论（会话终止与写响应归宿主）。 */
    @Override
    public ParsedLogoutRequest parseLogoutRequest(ApplicationRegistry registry,
                                                    Map<String, String> parameters,
                                                    LogoutSessionView session) {
        return logoutService.parse(registry, parameters, session);
    }

    /** 序列化 nonce/scope 插件私有协议数据。 */
    private String protocolData(String nonce, String scope) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "nonce", nonce,
                    "scope", scope == null ? "" : scope));
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to serialize OIDC protocol data", e);
        }
    }
}
