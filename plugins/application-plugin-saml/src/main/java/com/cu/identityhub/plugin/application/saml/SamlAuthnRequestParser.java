package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.opensaml.core.xml.XMLObject;
import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.io.Unmarshaller;
import org.opensaml.core.xml.io.UnmarshallerFactory;
import org.opensaml.saml.common.SAMLVersion;
import org.opensaml.saml.common.xml.SAMLConstants;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.opensaml.saml.saml2.core.NameIDPolicy;
import org.w3c.dom.Element;

/**
 * SAML AuthnRequest 解析与校验：只接受 HTTP-Redirect 绑定、未签名的请求。
 *
 * <p>校验失败只抛契约异常，不把 SAMLRequest 原文、RelayState 或断言内容放入错误消息。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlAuthnRequestParser {

    /** AuthnRequest 允许的时间偏差。 */
    private static final Duration ISSUE_INSTANT_WINDOW = Duration.ofMinutes(5);

    /** RelayState 最大字节数。 */
    private static final int RELAY_STATE_MAX_BYTES = 80;

    /** 当前时钟，便于测试固定时间。 */
    private final Clock clock;

    public SamlAuthnRequestParser() {
        this(Clock.systemUTC());
    }

    public SamlAuthnRequestParser(Clock clock) {
        this.clock = clock;
    }

    /**
     * 从请求参数中解析 SP entityID：SP 发起取 AuthnRequest 的 Issuer，IdP 发起取 sp 参数。
     *
     * @param parameters 授权请求参数
     * @return SP entityID
     * @throws ApplicationPluginException 缺少 SAMLRequest/sp、编码非法或 XML 非法时抛出
     */
    public String resolveIssuer(Map<String, String> parameters) {
        String samlRequest = parameters.get("SAMLRequest");
        if (samlRequest != null && !samlRequest.isBlank()) {
            return issuer(parseRequest(samlRequest));
        }
        String sp = parameters.get("sp");
        if (sp != null && !sp.isBlank()) {
            return sp;
        }
        throw invalidRequest();
    }

    /**
     * 校验并解析本次 SAML 授权上下文。
     *
     * @param application 已解析的应用实例
     * @param config 应用配置
     * @param parameters 授权请求参数
     * @param expectedDestination 当前 identity-hub 的 SSO 地址；无请求上下文时可为 null
     * @return 解析后的授权上下文
     * @throws ApplicationPluginException 参数缺失、协议校验失败或使用不支持的绑定/签名时抛出
     */
    public SamlAuthnRequest parse(ApplicationPluginInstanceView application,
                                  SamlApplicationConfig config,
                                  Map<String, String> parameters,
                                  String expectedDestination) {
        String relayState = parameters.get("RelayState");
        validateRelayState(relayState);

        String samlRequest = parameters.get("SAMLRequest");
        if (samlRequest != null && !samlRequest.isBlank()) {
            // 本版本不实现签名 AuthnRequest；签名存在时明确拒绝，避免静默忽略。
            if (parameters.containsKey("Signature") || parameters.containsKey("SigAlg")) {
                throw unsupportedRequest();
            }
            AuthnRequest request = parseRequest(samlRequest);
            validateRequest(application, config, request, expectedDestination);
            String acsUrl = resolveAcs(config, request);
            return new SamlAuthnRequest(
                    request.getID(),
                    issuer(request),
                    request.getDestination(),
                    acsUrl,
                    request.getProtocolBinding(),
                    relayState,
                    requestedNameIdFormat(request),
                    request.getIssueInstant(),
                    false);
        }

        String sp = parameters.get("sp");
        if (sp == null || sp.isBlank()) {
            throw invalidRequest();
        }
        if (!sp.equals(application.applicationPluginInstanceKey())) {
            throw invalidRequest();
        }
        return new SamlAuthnRequest(
                null,
                sp,
                null,
                config.getAcsUrl(),
                null,
                relayState,
                null,
                null,
                true);
    }

    /** 解码并反序列化 Redirect binding 的 AuthnRequest。 */
    private AuthnRequest parseRequest(String samlRequest) {
        try {
            SamlOpenSamlBootstrap.initialize();
            String xml = SamlXmlSupport.inflateAndBase64Decode(samlRequest);
            Element element = SamlXmlSupport.parseSafely(xml).getDocumentElement();
            UnmarshallerFactory factory = XMLObjectProviderRegistrySupport.getUnmarshallerFactory();
            Unmarshaller unmarshaller = factory.getUnmarshaller(element);
            if (unmarshaller == null) {
                throw invalidRequest();
            }
            XMLObject unmarshalled = unmarshaller.unmarshall(element);
            if (!(unmarshalled instanceof AuthnRequest request)) {
                throw invalidRequest();
            }
            return request;
        } catch (ApplicationPluginException e) {
            throw e;
        } catch (Exception e) {
            throw invalidRequest();
        }
    }

    /** 校验 AuthnRequest 的协议字段。 */
    private void validateRequest(ApplicationPluginInstanceView application,
                                 SamlApplicationConfig config,
                                 AuthnRequest request,
                                 String expectedDestination) {
        if (!SAMLVersion.VERSION_20.equals(request.getVersion())) {
            throw invalidProtocolState();
        }
        if (request.getID() == null || request.getID().isBlank()) {
            throw invalidProtocolState();
        }
        if (request.getIssueInstant() == null
                || Duration.between(request.getIssueInstant(), Instant.now(clock)).abs()
                .compareTo(ISSUE_INSTANT_WINDOW) > 0) {
            throw invalidProtocolState();
        }
        if (!application.applicationPluginInstanceKey().equals(issuer(request))) {
            throw invalidRequest();
        }
        if (request.getDestination() != null && !request.getDestination().isBlank()
                && expectedDestination != null
                && !expectedDestination.equals(request.getDestination())) {
            throw invalidProtocolState();
        }
        String acsUrl = request.getAssertionConsumerServiceURL();
        if (acsUrl != null && !acsUrl.isBlank() && !config.getAcsUrl().equals(acsUrl)) {
            throw invalidRedirect();
        }
        String protocolBinding = request.getProtocolBinding();
        if (protocolBinding != null && !protocolBinding.isBlank()
                && !SAMLConstants.SAML2_POST_BINDING_URI.equals(protocolBinding)) {
            throw unsupportedRequest();
        }
        if (Boolean.TRUE.equals(request.isForceAuthn()) || Boolean.TRUE.equals(request.isPassive())) {
            throw unsupportedRequest();
        }
        String requestedFormat = requestedNameIdFormat(request);
        if (requestedFormat != null && !SamlApplicationConfig.isSupportedNameIdFormat(requestedFormat)) {
            throw unsupportedRequest();
        }
    }

    /** 返回请求的 NameID 格式；未请求时返回 null。 */
    private String requestedNameIdFormat(AuthnRequest request) {
        NameIDPolicy policy = request.getNameIDPolicy();
        if (policy == null || policy.getFormat() == null || policy.getFormat().isBlank()) {
            return null;
        }
        return policy.getFormat();
    }

    /** 返回请求确认的 ACS；请求未携带时使用配置值。 */
    private String resolveAcs(SamlApplicationConfig config, AuthnRequest request) {
        String acsUrl = request.getAssertionConsumerServiceURL();
        return acsUrl == null || acsUrl.isBlank() ? config.getAcsUrl() : acsUrl;
    }

    /** 读取 Issuer；缺失时拒绝。 */
    private String issuer(AuthnRequest request) {
        if (request.getIssuer() == null || request.getIssuer().getValue() == null
                || request.getIssuer().getValue().isBlank()) {
            throw invalidRequest();
        }
        return request.getIssuer().getValue();
    }

    /** 校验 RelayState 长度；SAML 规范建议不超过 80 字节。 */
    private void validateRelayState(String relayState) {
        if (relayState != null && relayState.getBytes(StandardCharsets.UTF_8).length > RELAY_STATE_MAX_BYTES) {
            throw invalidRequest();
        }
    }

    /** 构造请求格式错误。 */
    private ApplicationPluginException invalidRequest() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST,
                "invalid_request",
                "Invalid SAML AuthnRequest");
    }

    /** 构造协议状态错误。 */
    private ApplicationPluginException invalidProtocolState() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                "invalid_request",
                "Invalid SAML AuthnRequest state");
    }

    /** 构造 ACS 错误。 */
    private ApplicationPluginException invalidRedirect() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_REDIRECT_URI,
                "invalid_request",
                "Invalid SAML ACS");
    }

    /** 构造不支持的协议能力错误。 */
    private ApplicationPluginException unsupportedRequest() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.UNSUPPORTED_RESPONSE_TYPE,
                "unsupported_response_type",
                "Unsupported SAML AuthnRequest");
    }
}
