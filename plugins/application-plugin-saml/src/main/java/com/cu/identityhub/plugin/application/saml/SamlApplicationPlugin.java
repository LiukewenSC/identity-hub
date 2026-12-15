package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * SAML 应用插件：identity-hub 作为 IdP，校验 SP 的 Redirect AuthnRequest，
 * 登录完成后以 POST 下发签名 SAMLResponse，并支持 IdP 直接发起；
 * 同时校验 SP 发起的 LogoutRequest 并生成 LogoutResponse 处置结论（会话终止归宿主）。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlApplicationPlugin implements ApplicationPlugin {

    /** 插件标识。 */
    public static final String PLUGIN_ID = "saml";

    /** 应用配置解析器。 */
    private final SamlApplicationConfigParser configParser;

    /** AuthnRequest 解析器。 */
    private final SamlAuthnRequestParser authnRequestParser;

    /** SAMLResponse 构造器。 */
    private final SamlResponseBuilder responseBuilder;

    /** 用户声明目录。 */
    private final ApplicationUserDirectory userDirectory;

    /** SP 发起单点退出的校验与决策服务。 */
    private final SamlLogoutService logoutService;

    public SamlApplicationPlugin(SamlApplicationConfigParser configParser,
                                 SamlAuthnRequestParser authnRequestParser,
                                 SamlResponseBuilder responseBuilder,
                                 ApplicationUserDirectory userDirectory,
                                 SamlLogoutService logoutService) {
        this.configParser = configParser;
        this.authnRequestParser = authnRequestParser;
        this.responseBuilder = responseBuilder;
        this.userDirectory = userDirectory;
        this.logoutService = logoutService;
    }

    /** 返回插件标识 saml。 */
    @Override
    public String applicationPluginId() {
        return PLUGIN_ID;
    }

    /** 返回管理面展示名称。 */
    @Override
    public String displayName() {
        return "SAML";
    }

    /**
     * 按 SP entityID 或 IdP 发起的 sp 参数解析应用；宿主只做插件标识与实例键的等值查找。
     *
     * @param registry 宿主应用注册表
     * @param parameters 授权请求参数
     * @return 已启用的应用实例
     */
    @Override
    public Optional<ApplicationPluginInstanceView> resolveApplication(
            ApplicationRegistry registry, Map<String, String> parameters) {
        String issuer = authnRequestParser.resolveIssuer(parameters);
        return registry.findByApplicationPluginIdAndKey(PLUGIN_ID, issuer);
    }

    /**
     * 门户启动目标即本插件的 IdP 发起入口：以实例键（SP entityID）为 sp 参数拼装同源相对地址。
     * entityID 常为完整 URI，必须先编码再拼 query，否则其中的特殊字符会改变参数结构；
     * 本插件不读私有配置，因此不存在启动配置非法情形，实例键缺失时返回空。
     *
     * @param application 目标 SAML 应用实例
     * @return 形如 {@code /application/saml/authorize?sp=<encoded entityID>} 的相对地址；实例键为空时返回空
     */
    @Override
    public Optional<String> portalLaunchUrl(ApplicationPluginInstanceView application) {
        if (application == null) {
            return Optional.empty();
        }
        String entityId = application.applicationPluginInstanceKey();
        if (!hasText(entityId)) {
            return Optional.empty();
        }
        return Optional.of(SamlRequestContext.AUTHORIZE_PATH + "?sp="
                + URLEncoder.encode(entityId, StandardCharsets.UTF_8));
    }

    /**
     * 解析并校验 SAML 授权请求，保存登录完成时需要的 requestId、ACS、RelayState 等材料。
     *
     * @param application 目标应用
     * @param parameters 授权请求参数
     * @return 宿主可持久化的授权上下文
     */
    @Override
    public ParsedAuthorizationRequest parseAuthorizationRequest(
            ApplicationPluginInstanceView application, Map<String, String> parameters) {
        SamlApplicationConfig config = configParser.parse(application);
        SamlAuthnRequest request = authnRequestParser.parse(
                application, config, parameters, SamlRequestContext.currentSsoUrl());

        List<KeyValue> values = new ArrayList<>();
        if (hasText(request.getRequestId())) {
            values.add(new KeyValue("saml.requestId", request.getRequestId()));
        }
        values.add(new KeyValue("saml.acsUrl", request.getAcsUrl()));
        if (request.getRelayState() != null) {
            values.add(new KeyValue("saml.relayState", request.getRelayState()));
        }
        values.add(new KeyValue("saml.idpInitiated", Boolean.toString(request.isIdpInitiated())));
        if (hasText(request.getRequestedNameIdFormat())) {
            values.add(new KeyValue("saml.requestedNameIdFormat", request.getRequestedNameIdFormat()));
        }
        return new ParsedAuthorizationRequest(request.getAcsUrl(), "POST", values);
    }

    /**
     * 登录完成：生成签名 SAMLResponse，并以 POST 表单回送 SP ACS。
     *
     * <p>IdP 发起时忽略 requestId，生成 unsolicited Response；SP 发起时必须有 requestId。</p>
     *
     * @param session 登录完成时的应用会话视图
     * @return POST 回跳指令
     * @throws ApplicationPluginException 应用配置、ACS、用户或 IdP 地址不可用时抛出
     */
    @Override
    public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
        ApplicationPluginInstanceView application = session.applicationPluginInstance();
        SamlApplicationConfig config = configParser.parse(application);

        String acsUrl = session.redirectUri();
        if (!hasText(acsUrl)) {
            throw invalidState();
        }
        if (!config.getAcsUrl().equals(acsUrl)) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_REDIRECT_URI,
                    "invalid_request",
                    "Invalid SAML ACS");
        }

        ApplicationUserView user = userDirectory.findByUserId(session.userId())
                .orElseThrow(SamlApplicationPlugin::invalidState);

        boolean idpInitiated = Boolean.parseBoolean(session.parameter("saml.idpInitiated"));
        String requestId = idpInitiated ? null : session.parameter("saml.requestId");
        if (!idpInitiated && !hasText(requestId)) {
            throw invalidState();
        }

        String idpEntityId = SamlRequestContext.currentMetadataUrl();
        if (!hasText(idpEntityId)) {
            throw invalidState();
        }

        String samlResponse = responseBuilder.build(
                config,
                application.applicationPluginInstanceKey(),
                user,
                idpEntityId,
                acsUrl,
                requestId,
                session.parameter("saml.requestedNameIdFormat"),
                session.bindSessionId());

        List<KeyValue> postParameters = new ArrayList<>();
        postParameters.add(new KeyValue("SAMLResponse", samlResponse));
        String relayState = session.parameter("saml.relayState");
        if (relayState != null && !relayState.isEmpty()) {
            postParameters.add(new KeyValue("RelayState", relayState));
        }

        CrossSiteRedirectDirective directive =
                new CrossSiteRedirectDirective(acsUrl, "POST", List.of(), postParameters);
        return directive;
    }

    /** 委托登出服务校验 SP 发起的 LogoutRequest 并给出处置结论（终止会话与写出回执归宿主）。 */
    @Override
    public ParsedLogoutRequest parseLogoutRequest(ApplicationRegistry registry,
                                                    Map<String, String> parameters,
                                                    LogoutSessionView session) {
        return logoutService.parse(registry, parameters, session);
    }

    /** 构造不泄露协议材料的会话状态错误。 */
    private static ApplicationPluginException invalidState() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                "invalid_request",
                "Invalid SAML protocol state");
    }

    /** 判断字符串是否有内容。 */
    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
