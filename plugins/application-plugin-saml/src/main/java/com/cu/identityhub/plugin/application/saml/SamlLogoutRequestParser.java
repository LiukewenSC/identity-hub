package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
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
import org.opensaml.saml.saml2.core.LogoutRequest;
import org.opensaml.saml.saml2.core.NameID;
import org.opensaml.saml.saml2.core.SessionIndex;
import org.w3c.dom.Element;

/**
 * SAML LogoutRequest 解析与校验：接受 HTTP-Redirect 与 HTTP-POST 两种绑定，签名按应用配置
 * 证书分级处理（有签名必验、无证书带签名拒绝、无签名按未验签进入归属判定）。
 *
 * <p>校验失败只抛契约异常，不把 SAMLRequest 原文、RelayState 或请求内容放入错误消息。</p>
 *
 * @author kewen
 * @since 2026-12-12
 */
public class SamlLogoutRequestParser {

    /** LogoutRequest 允许的时间偏差。 */
    private static final Duration ISSUE_INSTANT_WINDOW = Duration.ofMinutes(5);

    /** RelayState 最大字节数（与授权请求同一口径）。 */
    private static final int RELAY_STATE_MAX_BYTES = 80;

    /** 当前时钟，便于测试固定时间。 */
    private final Clock clock;

    public SamlLogoutRequestParser() {
        this(Clock.systemUTC());
    }

    public SamlLogoutRequestParser(Clock clock) {
        this.clock = clock;
    }

    /**
     * 从登出参数中解析 Issuer（SP entityID），仅用于定位应用实例与配置证书；
     * 该值在签名验过之前不产生信任，完整校验在 {@link #parse} 中按配置完成。
     *
     * @param parameters 登出请求参数（SAMLRequest、RelayState）
     * @param httpMethod HTTP 方法（GET 对应 Redirect 绑定，POST 对应 POST 绑定）
     * @return SP entityID
     * @throws ApplicationPluginException 请求缺失、绑定不支持或 XML 非法时抛出
     */
    public String resolveIssuer(Map<String, String> parameters, String httpMethod) {
        String samlRequest = parameters.get("SAMLRequest");
        if (samlRequest == null || samlRequest.isBlank()) {
            throw invalidRequest();
        }
        LogoutRequest request = parseRequest(samlRequest, resolveBinding(httpMethod));
        return issuer(request);
    }

    /**
     * 解码并校验 SP 发起的 LogoutRequest。
     *
     * @param parameters          登出请求参数（SAMLRequest、RelayState、可选签名参数）
     * @param httpMethod          HTTP 方法（GET 对应 Redirect 绑定，POST 对应 POST 绑定）
     * @param expectedDestination 当前 identity-hub 的 SAML 登出地址；无请求上下文时可为 null
     * @param config              应用配置（取 SP 签名证书做信任分级）；为空按未配置证书处理
     * @return 校验通过的登出请求上下文（携带内部已验签标记）
     * @throws ApplicationPluginException 参数缺失、协议校验失败、验签失败或无证书带签名时抛出
     */
    public SamlLogoutRequest parse(Map<String, String> parameters, String httpMethod,
                                   String expectedDestination, SamlApplicationConfig config) {
        // 1. RelayState 先行校验长度，再取请求原文；缺失即拒绝，不进入解码。
        String relayState = parameters.get("RelayState");
        validateRelayState(relayState);
        String samlRequest = parameters.get("SAMLRequest");
        if (samlRequest == null || samlRequest.isBlank()) {
            throw invalidRequest();
        }

        // 2. 按请求方法选绑定解码（GET=deflate+base64、POST=普通 base64），
        //    解码结果统一走安全 XML 解析（禁用 DOCTYPE 与外部实体），再反序列化为 LogoutRequest。
        SamlLogoutRequest.Binding binding = resolveBinding(httpMethod);
        LogoutRequest request = parseRequest(samlRequest, binding);

        // 3. 签名分级先于协议字段校验：验签未过时请求内容不可信，直接拒绝且不终止任何会话。
        boolean signatureVerified = verifySignature(parameters, config, request);

        // 4. 协议字段校验；时间窗同时约束 IssueInstant（防陈旧重放）与 NotOnOrAfter（请求自身过期）。
        validateRequest(request, expectedDestination);

        // 5. 提取参与者标识：NameID 与 SessionIndex 至少有一个存在，
        //    两者皆无的请求无法定位要终止的参与者，直接拒绝。
        NameID nameId = request.getNameID();
        String sessionIndex = request.getSessionIndexes() == null || request.getSessionIndexes().isEmpty()
                ? null
                : request.getSessionIndexes().stream()
                        .map(SessionIndex::getValue)
                        .filter(value -> value != null && !value.isBlank())
                        .findFirst()
                        .orElse(null);
        if ((nameId == null || nameId.getValue() == null || nameId.getValue().isBlank()) && sessionIndex == null) {
            throw invalidProtocolState();
        }
        return new SamlLogoutRequest(
                request.getID(),
                issuer(request),
                request.getDestination(),
                relayState,
                nameId == null ? null : nameId.getValue(),
                nameId == null ? null : nameId.getFormat(),
                sessionIndex,
                request.getNotOnOrAfter(),
                binding,
                signatureVerified);
    }

    /**
     * 按配置证书对请求签名分级：验过返回 true，未签名返回 false；
     * 无证书带签名拒绝（维持既有不支持口径），验签失败按请求格式错误拒绝。
     */
    private boolean verifySignature(Map<String, String> parameters,
                                    SamlApplicationConfig config,
                                    LogoutRequest request) {
        SamlRequestSignatureVerifier.Outcome outcome = SamlRequestSignatureVerifier.evaluate(
                parameters,
                config == null ? null : config.getSpSigningCertificate(),
                request.getSignature());
        return switch (outcome) {
            case VERIFIED -> true;
            case UNVERIFIED -> false;
            case SIGNED_WITHOUT_CERTIFICATE -> throw unsupportedRequest();
            case VERIFY_FAILED -> throw invalidRequest();
        };
    }

    /** 按 HTTP 方法映射绑定；其它方法（如 PUT）一律不支持。 */
    private SamlLogoutRequest.Binding resolveBinding(String httpMethod) {
        if ("GET".equalsIgnoreCase(httpMethod)) {
            return SamlLogoutRequest.Binding.REDIRECT;
        }
        if ("POST".equalsIgnoreCase(httpMethod)) {
            return SamlLogoutRequest.Binding.POST;
        }
        throw unsupportedRequest();
    }

    /** 按绑定解码并反序列化 LogoutRequest。 */
    private LogoutRequest parseRequest(String samlRequest, SamlLogoutRequest.Binding binding) {
        try {
            SamlOpenSamlBootstrap.initialize();
            // Redirect 绑定是 deflate 后再 base64；POST 绑定是原始 XML 直接 base64，两条路共用安全解析。
            String xml = binding == SamlLogoutRequest.Binding.REDIRECT
                    ? SamlXmlSupport.inflateAndBase64Decode(samlRequest)
                    : SamlXmlSupport.base64Decode(samlRequest);
            Element element = SamlXmlSupport.parseSafely(xml).getDocumentElement();
            UnmarshallerFactory factory = XMLObjectProviderRegistrySupport.getUnmarshallerFactory();
            Unmarshaller unmarshaller = factory.getUnmarshaller(element);
            if (unmarshaller == null) {
                throw invalidRequest();
            }
            XMLObject unmarshalled = unmarshaller.unmarshall(element);
            if (!(unmarshalled instanceof LogoutRequest request)) {
                throw invalidRequest();
            }
            return request;
        } catch (ApplicationPluginException e) {
            throw e;
        } catch (Exception e) {
            throw invalidRequest();
        }
    }

    /** 校验 LogoutRequest 的协议字段。 */
    private void validateRequest(LogoutRequest request, String expectedDestination) {
        if (!SAMLVersion.VERSION_20.equals(request.getVersion())) {
            throw invalidProtocolState();
        }
        if (request.getID() == null || request.getID().isBlank()) {
            throw invalidProtocolState();
        }
        Instant now = Instant.now(clock);
        // IssueInstant 必须在允许窗口内（双向偏差），防陈旧请求被重放强制登出。
        if (request.getIssueInstant() == null
                || Duration.between(request.getIssueInstant(), now).abs().compareTo(ISSUE_INSTANT_WINDOW) > 0) {
            throw invalidProtocolState();
        }
        // NotOnOrAfter 是请求自带的失效时刻，过期请求直接拒绝（已登出的幂等场景靠无会话状态承接，不靠过期请求）。
        if (request.getNotOnOrAfter() != null && !request.getNotOnOrAfter().isAfter(now)) {
            throw invalidProtocolState();
        }
        if (request.getDestination() != null && !request.getDestination().isBlank()
                && expectedDestination != null
                && !expectedDestination.equals(request.getDestination())) {
            throw invalidProtocolState();
        }
    }

    /** 读取 Issuer；缺失时拒绝。 */
    private String issuer(LogoutRequest request) {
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
                "Invalid SAML LogoutRequest");
    }

    /** 构造协议状态错误。 */
    private ApplicationPluginException invalidProtocolState() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                "invalid_request",
                "Invalid SAML LogoutRequest state");
    }

    /** 构造不支持的协议能力错误。 */
    private ApplicationPluginException unsupportedRequest() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.UNSUPPORTED_LOGOUT,
                "unsupported_logout",
                "Unsupported SAML LogoutRequest");
    }
}
