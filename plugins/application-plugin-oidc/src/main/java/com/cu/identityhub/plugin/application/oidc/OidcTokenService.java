package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2EndpointException;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ScopeSupport;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2TokenEndpointService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * OIDC token 服务：复用 OAuth2 的客户端认证与授权码消费，
 * 读取协议数据中的 nonce 并签发 RS256 id_token。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcTokenService {

    /** 协议数据解析失败诊断日志；只记录异常类型，不记录 nonce 或授权码。 */
    private static final Logger log = LoggerFactory.getLogger(OidcTokenService.class);

    /** OAuth2 token 共享服务。 */
    private final OAuth2TokenEndpointService tokenEndpointService;

    /** 授权码/token 私有状态支持。 */
    private final OAuth2ProtocolSupport protocolSupport;

    /** id_token 签名服务。 */
    private final OidcSigningKeyManager keyManager;

    /** 用户目录，用于补充 preferred_username。 */
    private final ApplicationUserDirectory applicationUserDirectory;

    /** JSON 处理器，用于读取 protocol_data。 */
    private final ObjectMapper objectMapper;

    /** id_token 有效期（秒）。 */
    private final long idTokenTtlSeconds;

    public OidcTokenService(OAuth2TokenEndpointService tokenEndpointService,
                            OAuth2ProtocolSupport protocolSupport,
                            OidcSigningKeyManager keyManager,
                            ApplicationUserDirectory applicationUserDirectory,
                            ObjectMapper objectMapper,
                            long idTokenTtlSeconds) {
        this.tokenEndpointService = tokenEndpointService;
        this.protocolSupport = protocolSupport;
        this.keyManager = keyManager;
        this.applicationUserDirectory = applicationUserDirectory;
        this.objectMapper = objectMapper;
        this.idTokenTtlSeconds = idTokenTtlSeconds;
    }

    /** 兑换授权码并返回 access token 与 id_token。 */
    public TokenResult exchange(String applicationPluginId,
                                Map<String, String> parameters,
                                String authorizationHeader,
                                String issuer) {
        // 1. 复用 OAuth2 服务完成客户端认证、授权码消费与 access token 签发。
        OAuth2TokenEndpointService.TokenExchangeResult result = tokenEndpointService.exchange(
                applicationPluginId, parameters, authorizationHeader);

        // 2. 从授权码协议数据中取回授权请求携带的 nonce 与已授予 scope；
        //    scope 缺失/解析失败回退到 access token 记录的 scope
        //    （换码处已按配置默认清单回退），标准声明不受过滤影响。
        String nonce = nonce(result.authorizationCode().getProtocolData());
        String grantedScope = OAuth2ScopeSupport.scopeFromProtocolData(
                objectMapper, result.authorizationCode().getProtocolData(),
                result.accessToken().getScope());
        String clientId = result.accessToken().getClientId();
        long userId = result.accessToken().getUserId();

        // 3. sub 必须使用工号，因此签发前必须能查到本地用户和部门编码。
        ApplicationUserView user = applicationUserDirectory.findByUserId(userId)
                .orElseThrow(() -> new OAuth2EndpointException("invalid_grant", "User not found", 400));
        Map<String, Object> extraClaims = new LinkedHashMap<>();
        extraClaims.put("preferred_username", user.username());
        extraClaims.put("name", user.displayName());
        extraClaims.put("employee_no", user.employeeNo());
        extraClaims.put("dept_code", user.primaryDeptCode());
        extraClaims.put("dept_codes", user.deptCodes());
        extraClaims.put("email", user.email());
        extraClaims.put("phone_number", user.phone());
        // 附加声明与 userinfo 共用同一 scope→声明映射，未授予即不写入 id_token。
        extraClaims.entrySet().removeIf(entry ->
                !OAuth2ScopeSupport.isClaimGranted(grantedScope, entry.getKey()));

        // 4. 用 RS256 签发 id_token，iss/aud/sub/nonce 必须与 SP 请求一致。
        String idToken = keyManager.signIdToken(
                issuer, user.employeeNo(), clientId, nonce, idTokenTtlSeconds, extraClaims);

        return new TokenResult(
                result.accessToken().getToken(),
                protocolSupport.getAccessTokenTtlSeconds(),
                idToken,
                grantedScope);
    }

    /** 读取授权码协议数据中的 nonce；缺失或格式非法按 invalid_grant 拒绝。 */
    private String nonce(String protocolData) {
        try {
            JsonNode root = objectMapper.readTree(protocolData);
            JsonNode nonce = root.get("nonce");
            if (nonce == null || !nonce.isString() || nonce.asString().isBlank()) {
                throw new OAuth2EndpointException("invalid_grant", "Missing OIDC nonce", 400);
            }
            return nonce.asString();
        } catch (JacksonException e) {
            log.warn("OIDC protocol data parse failed: exception={}", e.getClass().getSimpleName());
            throw new OAuth2EndpointException("invalid_grant", "Invalid OIDC protocol data", 400);
        }
    }

    /** token 响应所需字段。 */
    public record TokenResult(String accessToken, long expiresIn, String idToken, String scope) {
    }
}
