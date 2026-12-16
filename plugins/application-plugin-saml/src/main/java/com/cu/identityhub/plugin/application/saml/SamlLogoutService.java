package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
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

    /**
     * 构造登出服务。
     *
     * @param requestParser   LogoutRequest 解析器
     * @param responseBuilder LogoutResponse 构造器
     * @param configParser    应用配置解析器
     */
    public SamlLogoutService(SamlLogoutRequestParser requestParser,
                             SamlLogoutResponseBuilder responseBuilder,
                             SamlApplicationConfigParser configParser) {
        this.requestParser = requestParser;
        this.responseBuilder = responseBuilder;
        this.configParser = configParser;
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
        // 1. 解析并校验请求本身（双绑定解码、时间窗、Destination）。
        //    请求层不合法直接抛契约异常拒绝，宿主不会终止任何会话。
        SamlLogoutRequest request = requestParser.parse(parameters, session.httpMethod(),
                SamlRequestContext.currentSloUrl());

        // 2. 认 SP：Issuer 必须对应已启用实例，认不出按拒绝处理且不回退到其他应用。
        ApplicationPluginInstanceView application = registry
                .findByApplicationPluginIdAndKey(SamlApplicationPlugin.PLUGIN_ID, request.getIssuer())
                .orElseThrow(() -> new ApplicationPluginException(
                        ApplicationPluginErrorCode.INVALID_AUTHORIZATION_REQUEST,
                        "invalid_request",
                        "Invalid SAML LogoutRequest"));
        SamlApplicationConfig config = configParser.parse(application);

        // 3. 判会话归属：SessionIndex 是强绑定依据（它就是断言里下发、只有本会话持有者知道的值），
        //    命中即视为归属一致。NameID 兜底（SessionIndex 缺失时以确定性格式复算比对）只能在请求
        //    已通过签名校验时适用：本期解析器拒绝一切签名形态、受理的请求均为未签名，而确定性
        //    NameID（工号、用户名、邮箱）是可预测值、不能证明请求来自 SP，未签名时无论 NameID 是否
        //    命中都不得静默终止，一律走下方确认路径；签名校验落地后由后续变更恢复该兜底。
        boolean hasCurrentSession = session.currentSessionId() != null;
        boolean indexMatches = hasCurrentSession
                && request.getSessionIndex() != null
                && request.getSessionIndex().equals(session.currentSessionId());
        boolean belongsToCurrentSession = indexMatches;

        // 4. 出结论：
        //    - SessionIndex 命中归属一致，或浏览器已无 IdP 会话（登出幂等）：直接终止并回 Success。
        //    - 有会话但未命中强绑定（含未签名 NameID 复算命中）：先确认；用户确认后终止并回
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
