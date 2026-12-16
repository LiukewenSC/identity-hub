package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * SAML SP 发起单点退出的协议校验与决策：校验 LogoutRequest、认 SP、判会话归属，
 * 生成 LogoutResponse 回跳指令；会话终止与写响应归宿主统一入口。
 *
 * @author kewen
 * @since 2026-12-12
 */
public class SamlLogoutService {

    /** LogoutRequest 解析器。 */
    private final SamlLogoutRequestParser requestParser;

    /** LogoutResponse 构造器。 */
    private final SamlLogoutResponseBuilder responseBuilder;

    /** 应用配置解析器。 */
    private final SamlApplicationConfigParser configParser;

    /** 用户目录（已验签 NameID 确定性复算用）。 */
    private final ApplicationUserDirectory userDirectory;

    /**
     * 构造登出服务。
     *
     * @param requestParser   LogoutRequest 解析器
     * @param responseBuilder LogoutResponse 构造器
     * @param configParser    应用配置解析器
     * @param userDirectory   用户目录
     */
    public SamlLogoutService(SamlLogoutRequestParser requestParser,
                             SamlLogoutResponseBuilder responseBuilder,
                             SamlApplicationConfigParser configParser,
                             ApplicationUserDirectory userDirectory) {
        this.requestParser = requestParser;
        this.responseBuilder = responseBuilder;
        this.configParser = configParser;
        this.userDirectory = userDirectory;
    }

    /**
     * 校验一次 SP 发起的登出请求并给出处置结论。
     *
     * @param registry   宿主应用注册表（按插件标识 + SP entityID 查已启用实例）
     * @param parameters 登出请求参数（SAMLRequest、RelayState）
     * @param session    宿主会话事实视图（当前用户/会话、请求方法、是否已确认）
     * @return 处置结论：立即终止（附 LogoutResponse 回跳指令）或先确认
     * @throws ApplicationPluginException 请求不合法或 Issuer 未对应已启用实例时抛出
     */
    public ParsedLogoutRequest parse(ApplicationRegistry registry,
                                     Map<String, String> parameters,
                                     LogoutSessionView session) {
        // 1. 先解出 Issuer 定位应用实例与配置证书（Issuer 本身不产生信任），再按该配置
        //    完整解析校验请求（双绑定解码、签名分级、时间窗、Destination）；
        //    请求层不合法直接抛契约异常拒绝，宿主不会终止任何会话。
        String issuer = requestParser.resolveIssuer(parameters, session.httpMethod());

        // 2. 认 SP：Issuer 必须对应已启用实例，认不出按拒绝处理且不回退到其他应用。
        ApplicationPluginInstanceView application = registry
                .findByApplicationPluginIdAndKey(SamlApplicationPlugin.PLUGIN_ID, issuer)
                .orElseThrow(() -> new ApplicationPluginException(
                        ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST,
                        "invalid_request",
                        "Invalid SAML LogoutRequest"));
        SamlApplicationConfig config = configParser.parse(application);
        SamlLogoutRequest request = requestParser.parse(parameters, session.httpMethod(),
                SamlRequestContext.currentSloUrl(), config);

        // 3. 判会话归属：SessionIndex 是强绑定依据（它就是断言里下发、只有本会话持有者知道的值），
        //    命中即视为归属一致。NameID 兜底（SessionIndex 缺失时以确定性格式复算比对）仅在请求
        //    已通过配置证书验签时恢复：确定性 NameID（工号、用户名、邮箱）本身是可预测值，
        //    未验签时不能证明请求来自 SP，无论复算是否命中都不得静默终止，一律走下方确认路径。
        boolean hasCurrentSession = session.currentSessionId() != null;
        boolean indexMatches = hasCurrentSession
                && request.getSessionIndex() != null
                && request.getSessionIndex().equals(session.currentSessionId());
        boolean nameIdMatches = !indexMatches
                && hasCurrentSession
                && request.isSignatureVerified()
                && session.currentUserId() != null
                && nameIdMatchesCurrentUser(config, request, session.currentUserId());
        boolean belongsToCurrentSession = indexMatches || nameIdMatches;

        // 4. 出结论：
        //    - SessionIndex 命中、已验签 NameID 兜底命中，或浏览器已无 IdP 会话（登出幂等）：
        //      直接终止并回 Success。
        //    - 有会话但未命中强绑定（含未验签 NameID 复算命中）：先确认；用户确认后终止并回
        //      PartialLogout，表示"当前会话已终止、但请求未经可信校验"，不谎报完全成功。
        if (belongsToCurrentSession || !hasCurrentSession) {
            return new ParsedLogoutRequest(LogoutAction.TERMINATE,
                    responseDirective(config, request, true));
        }
        if (!session.confirmed()) {
            return new ParsedLogoutRequest(LogoutAction.REQUIRE_CONFIRMATION, null);
        }
        return new ParsedLogoutRequest(LogoutAction.TERMINATE,
                responseDirective(config, request, false));
    }

    /**
     * 按确定性格式复算当前用户的 NameID 并与请求所指比对；不可复算（transient/未知格式）视为不一致。
     * 调用方已保证请求验签通过，本方法只回答“所指参与者是否就是当前会话用户”。
     *
     * @param config 应用配置（默认格式与属性来源）
     * @param request 已校验的登出请求
     * @param userId 当前会话用户数字 ID
     * @return 复算值与请求 NameID 一致时返回 true
     */
    private boolean nameIdMatchesCurrentUser(SamlApplicationConfig config, SamlLogoutRequest request, Long userId) {
        if (userDirectory == null || request.getNameIdValue() == null || request.getNameIdValue().isBlank()) {
            return false;
        }
        ApplicationUserView user = userDirectory.findByUserId(userId).orElse(null);
        if (user == null) {
            return false;
        }
        String format = request.getNameIdFormat() != null && !request.getNameIdFormat().isBlank()
                ? request.getNameIdFormat()
                : config.getNameIdFormat();
        // 期望值的算法与断言下发完全一致（见 SamlResponseBuilder 的 NameID 生成）：
        // transient 每次随机生成、无法复算，同理未知格式直接判不一致走确认路径。
        String expected = switch (format) {
            case SamlApplicationConfig.FORMAT_EMAIL_ADDRESS -> user.email();
            case SamlApplicationConfig.FORMAT_PERSISTENT -> user.employeeNo();
            case SamlApplicationConfig.FORMAT_TRANSIENT -> null;
            default -> switch (config.getNameIdAttribute()) {
                case SamlApplicationConfig.ATTRIBUTE_EMAIL -> user.email();
                case SamlApplicationConfig.ATTRIBUTE_EMPLOYEE_NO -> user.employeeNo();
                case SamlApplicationConfig.ATTRIBUTE_DISPLAY_NAME -> user.displayName();
                default -> user.username();
            };
        };
        return expected != null && expected.equals(request.getNameIdValue());
    }

    /** 按请求绑定生成 LogoutResponse 回跳指令，RelayState 存在时原样回带。 */
    private CrossSiteRedirectDirective responseDirective(SamlApplicationConfig config,
                                                         SamlLogoutRequest request, boolean success) {
        // 1. 取 IdP entityID 作为回执 Issuer：取不到请求上下文说明调用形态不对，直接按状态异常拒绝。
        String idpEntityId = SamlRequestContext.currentMetadataUrl();
        if (idpEntityId == null || idpEntityId.isBlank()) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE,
                    "invalid_request",
                    "Invalid SAML LogoutRequest state");
        }

        // 2. 构造回执 XML 并按请求绑定编码：Redirect 走 deflate+base64（GET 参数），POST 走普通 base64（表单字段）。
        String xml = responseBuilder.buildXml(config, idpEntityId, request, success);
        String destination = config.effectiveSloUrl();
        if (request.getBinding() == SamlLogoutRequest.Binding.REDIRECT) {
            List<KeyValue> parameters = new ArrayList<>();
            parameters.add(new KeyValue("SAMLResponse", SamlXmlSupport.deflateAndBase64Encode(xml)));
            addRelayState(parameters, request);
            return new CrossSiteRedirectDirective(destination, "GET", parameters, List.of());
        }
        String encoded = Base64.getEncoder().encodeToString(xml.getBytes(StandardCharsets.UTF_8));
        List<KeyValue> postParameters = new ArrayList<>();
        postParameters.add(new KeyValue("SAMLResponse", encoded));
        addRelayState(postParameters, request);
        return new CrossSiteRedirectDirective(destination, "POST", List.of(), postParameters);
    }

    /** RelayState 非空才回带：与授权响应同一口径，不带空参数。 */
    private void addRelayState(List<KeyValue> parameters, SamlLogoutRequest request) {
        if (request.getRelayState() != null && !request.getRelayState().isEmpty()) {
            parameters.add(new KeyValue("RelayState", request.getRelayState()));
        }
    }
}
