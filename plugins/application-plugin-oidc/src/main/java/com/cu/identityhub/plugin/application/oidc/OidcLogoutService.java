package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.KeyValue;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import com.nimbusds.jwt.JWTClaimsSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OIDC RP 发起登出的协议校验与决策：验 hint、认客户端、核登记回跳、判会话归属，
 * 最终只返回处置结论（立即终止 / 先确认 + 可选回跳指令），会话终止与写响应归宿主统一入口。
 *
 * @author kewen
 * @since 2026-12-12
 */
public class OidcLogoutService {

    /** 登出决策诊断日志；只记录客户端标识与结论，不记录 hint、state 或回跳地址值。 */
    private static final Logger log = LoggerFactory.getLogger(OidcLogoutService.class);

    /** id_token 签名与验签服务。 */
    private final OidcSigningKeyManager keyManager;

    /** OIDC 应用配置解析器（读登出回跳登记）。 */
    private final OidcApplicationConfigParser configParser;

    /** 用户目录（按数字 ID 换算工号即 sub 比对归属）。 */
    private final ApplicationUserDirectory userDirectory;

    /**
     * 构造登出校验服务。
     *
     * @param keyManager    id_token 签名与验签服务
     * @param configParser  OIDC 应用配置解析器
     * @param userDirectory 用户目录
     */
    public OidcLogoutService(OidcSigningKeyManager keyManager,
                             OidcApplicationConfigParser configParser,
                             ApplicationUserDirectory userDirectory) {
        this.keyManager = keyManager;
        this.configParser = configParser;
        this.userDirectory = userDirectory;
    }

    /**
     * 校验一次登出请求并给出处置结论。
     *
     * @param registry   宿主应用注册表（按插件标识 + 客户端标识查已启用实例）
     * @param parameters 登出请求参数（id_token_hint/client_id/post_logout_redirect_uri/state）
     * @param session    宿主会话事实视图（当前用户/会话、issuer、是否已确认）
     * @return 处置结论：静默终止（可附登记回跳指令）或先确认
     */
    public ParsedLogoutRequest parse(ApplicationRegistry registry,
                                     Map<String, String> parameters,
                                     LogoutSessionView session) {
        // 1. 取参数并把空白归一化为缺失：RP 可省略任意可选参数，空串按未携带处理。
        String idTokenHint = blankToNull(parameters.get("id_token_hint"));
        String clientIdParam = blankToNull(parameters.get("client_id"));
        String postLogoutRedirectUri = blankToNull(parameters.get("post_logout_redirect_uri"));
        String state = blankToNull(parameters.get("state"));

        // 2. 验 hint：验签通过只是第一步，还必须核对签发方与受众。
        //    过期不在此拒绝：标准允许过期 hint 在会话仍在时认人，归属在第 5 步结合当前会话判定。
        //    client_id 与 aud 不一致时整体按无效 hint 处理，其声明不再被使用。
        Optional<JWTClaimsSet> verified = idTokenHint == null
                ? Optional.empty()
                : keyManager.verifyIdToken(idTokenHint);
        String hintClientId = null;
        String hintSubject = null;
        boolean hintValid = false;
        if (verified.isPresent()) {
            JWTClaimsSet claims = verified.get();
            List<String> audiences = claims.getAudience() == null ? List.of() : claims.getAudience();
            boolean issuerMatches = trimTrailingSlash(session.issuer())
                    .equals(trimTrailingSlash(claims.getIssuer()));
            boolean clientMatches = clientIdParam == null
                    || (audiences.size() == 1 && clientIdParam.equals(audiences.get(0)));
            if (issuerMatches && audiences.size() == 1 && claims.getSubject() != null
                    && !claims.getSubject().isBlank() && clientMatches) {
                hintValid = true;
                hintClientId = audiences.get(0);
                hintSubject = claims.getSubject();
            }
        }

        // 3. 定客户端：优先用已验签 hint 的 aud，hint 缺失/无效时才用请求声明的 client_id。
        //    认不出已启用实例（配置为 null）时回跳登记无从校验，后续一律不回跳。
        String candidateClientId = hintValid ? hintClientId : clientIdParam;
        ApplicationPluginInstanceView application = candidateClientId == null
                ? null
                : registry.findByApplicationPluginIdAndKey(OidcApplicationPlugin.PLUGIN_ID, candidateClientId)
                        .orElse(null);
        OidcApplicationConfig config = application == null ? null : configParser.parse(application);

        // 4. 登记回跳校验：只认精确登记值。未登记（包括该实例根本没配登记）的地址绝不放行，
        //    否则登出端点会变成开放重定向，攻击者可借 OP 域名把用户送去钓鱼页。
        boolean redirectRegistered = postLogoutRedirectUri != null
                && config != null
                && config.isPostLogoutRedirectUriRegistered(postLogoutRedirectUri);

        // 5. 会话归属：把视图中的用户数字 ID 换算成工号（本系统 sub 的取值）再与 hint 比对。
        //    无当前会话时谈不上归属冲突（登出本就幂等），按第 6 步静默路径直接回跳。
        boolean hasCurrentSession = session.currentSessionId() != null;
        String currentSubject = session.currentUserId() == null
                ? null
                : userDirectory.findByUserId(session.currentUserId())
                        .map(user -> user.employeeNo())
                        .orElse(null);
        boolean subjectMatches = hintValid && hasCurrentSession && hintSubject != null
                && hintSubject.equals(currentSubject);

        // 6. 出结论：
        //    - 已确认（用户刚在 OP 确认页点过）：直接终止；回跳只在第 4 步登记通过时附带。
        //    - 未确认且 hint 有效、归属一致（或无当前会话）且回跳合法/未要求回跳：静默终止。
        //    - 其余（无 hint、hint 无效、归属不一致、回跳未登记）：先确认，规范的强制要求，
        //      防止任何人凭一个裸链接让浏览器替受害者登出（登出 CSRF）。
        ParsedLogoutRequest conclusion;
        if (session.confirmed()) {
            conclusion = new ParsedLogoutRequest(LogoutAction.TERMINATE,
                    redirectRegistered ? redirectDirective(postLogoutRedirectUri, state) : null);
        } else if (hintValid && (subjectMatches || !hasCurrentSession)
                && (postLogoutRedirectUri == null || redirectRegistered)) {
            conclusion = new ParsedLogoutRequest(LogoutAction.TERMINATE,
                    redirectRegistered ? redirectDirective(postLogoutRedirectUri, state) : null);
        } else {
            conclusion = new ParsedLogoutRequest(LogoutAction.REQUIRE_CONFIRMATION, null);
        }
        log.info("OIDC logout decision: clientId={}, hintValid={}, confirmed={}, action={}",
                candidateClientId, hintValid, session.confirmed(), conclusion.action());
        return conclusion;
    }

    /** 生成终止后回跳指令：目标为已登记地址，state 有值才回带（无值不拼空参数）。 */
    private CrossSiteRedirectDirective redirectDirective(String redirectUri, String state) {
        List<KeyValue> parameters = new ArrayList<>();
        if (state != null) {
            parameters.add(new KeyValue("state", state));
        }
        return new CrossSiteRedirectDirective(redirectUri, "GET", parameters, List.of());
    }

    /** 空白归一化为 null，便于各参数统一按"未携带"分支处理。 */
    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /** issuer 去尾斜杠后比较：token 签发端与校验端推导形态可能差一个尾斜杠。 */
    private String trimTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
