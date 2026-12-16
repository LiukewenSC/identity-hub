package com.cu.identityhub.plugin.application.oauth2;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfig;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ScopeSupport;
import com.cu.identityhub.plugin.application.oauth2.support.SignInUrlLaunchSupport;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * OAuth2 应用插件：校验授权参数、签发一次性授权码并生成 GET 回跳指令。
 * 兼容静态 SP 原有的 /oauth/authorize → /oauth/token → /oidc/userinfo 闭环。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2ApplicationPlugin implements ApplicationPlugin {

    /** 插件标识。 */
    public static final String PLUGIN_ID = "oauth2";

    /** 授权码/token 共享支持。 */
    private final OAuth2ProtocolSupport protocolSupport;

    /** 应用配置解析器。 */
    private final OAuth2ApplicationConfigParser configParser;

    /** JSON 处理器，用于构造插件私有协议数据。 */
    private final ObjectMapper objectMapper;

    public OAuth2ApplicationPlugin(OAuth2ProtocolSupport protocolSupport,
                                   OAuth2ApplicationConfigParser configParser,
                                   ObjectMapper objectMapper) {
        this.protocolSupport = protocolSupport;
        this.configParser = configParser;
        this.objectMapper = objectMapper;
    }

    /** 返回插件标识 oauth2。 */
    @Override
    public String applicationPluginId() {
        return PLUGIN_ID;
    }

    /** 返回登录页/管理面展示名称。 */
    @Override
    public String displayName() {
        return "OAuth2";
    }

    /**
     * 门户启动目标即实例登记的 SP 登录入口：OAuth2 没有 IdP 未请求响应模式，
     * 必须让 SP 用自己的事务参数发起授权，故这里只回登记值、不代拟任何授权参数。
     *
     * @param application 目标 OAuth2 应用实例
     * @return 登记的合法 signInUrl；未登记或非法时返回空
     */
    @Override
    public Optional<String> portalLaunchUrl(ApplicationPluginInstanceView application) {
        return SignInUrlLaunchSupport.resolveLaunchUrl(application, objectMapper);
    }

    /**
     * 校验 OAuth2 授权参数：只允许 response_type=code，client_id 必须匹配应用键，
     * redirect_uri 必须已登记，scope 必须为应用允许清单的子集。
     * 通过后把完整参数交给宿主持久化。
     */
    @Override
    public ParsedAuthorizationRequest parseAuthorizationRequest(
            ApplicationPluginInstanceView application, Map<String, String> parameters) {
        // 1. 读取插件私有配置，不把 clientSecret/回调地址交给宿主解释。
        OAuth2ApplicationConfig config = configParser.parse(application);

        // 2. 只支持授权码模式。
        String responseType = parameters.get("response_type");
        if (!"code".equals(responseType)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE,
                    "unsupported_response_type",
                    "Only response_type=code is supported");
        }

        // 3. client_id 必须与宿主解析出的应用键一致。
        String clientId = parameters.get("client_id");
        if (clientId == null || !clientId.equals(application.applicationPluginInstanceKey())) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST,
                    "invalid_request",
                    "Invalid client_id");
        }

        // 4. 回调地址必须在该应用的登记列表中。
        String redirectUri = parameters.get("redirect_uri");
        if (redirectUri == null || redirectUri.isBlank()) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_REDIRECT_URI,
                    "invalid_request",
                    "redirect_uri is required");
        }
        if (!config.isRedirectUriRegistered(redirectUri)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_REDIRECT_URI,
                    "invalid_request",
                    "redirect_uri is not registered");
        }

        // 5. scope 必须落在应用登记清单内（缺省取默认清单）；越界按 invalid_scope
        //    拒绝且不建登录态，避免 SP 拿到从未登记的授权范围。
        OAuth2ScopeSupport.resolveGrantedScope(parameters.get("scope"), config.getScopes());

        return new ParsedAuthorizationRequest(redirectUri, "GET", toKeyValues(parameters));
    }

    /**
     * 登录完成：签发一次性授权码并生成 GET CSRD。
     * 直接登录没有 SP 回跳地址时回退到内置静态 SP 的 /sp/callback。
     */
    @Override
    public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
        // 1. 读取应用配置，并决定回跳目标；直接登录回退到内置静态 SP。
        ApplicationPluginInstanceView application = session.applicationPluginInstance();
        OAuth2ApplicationConfig config = configParser.parse(application);

        String redirectUri = hasText(session.redirectUri()) ? session.redirectUri() : "/sp/callback";
        String state = session.parameter("state");
        String scope = hasText(session.parameter("scope")) ? session.parameter("scope") : config.scopeString();

        // 2. 签发一次性授权码，授权码记录同时绑定客户端、用户、回跳地址与会话。
        String code = protocolSupport.issueAuthorizationCode(
                PLUGIN_ID,
                application.applicationPluginInstanceKey(),
                session.userId(),
                redirectUri,
                state,
                session.bindSessionId(),
                protocolData(scope));

        // 3. 生成 GET CSRD：把 code 与 state 作为 query 参数送回 SP。
        List<KeyValue> params = new ArrayList<>();
        params.add(new KeyValue("code", code));
        if (state != null) {
            params.add(new KeyValue("state", state));
        }
        return new CrossSiteRedirectDirective(redirectUri, "GET", params, List.of());
    }

    /** 把请求参数 Map 转为保持顺序的键值列表。 */
    private List<KeyValue> toKeyValues(Map<String, String> parameters) {
        List<KeyValue> values = new ArrayList<>();
        parameters.forEach((key, value) -> values.add(new KeyValue(key, value)));
        return values;
    }

    /** 把 OAuth2 私有 scope 写入授权码的 protocol_data。 */
    private String protocolData(String scope) {
        try {
            return objectMapper.writeValueAsString(Map.of("scope", scope == null ? "" : scope));
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to serialize OAuth2 protocol data", e);
        }
    }

    /** 判断字符串是否有实际内容。 */
    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
