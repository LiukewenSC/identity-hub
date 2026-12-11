package com.cu.identityhub.kernel.internalclient;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.oidc.OidcApplicationConfig;
import com.cu.identityhub.plugin.application.oidc.OidcApplicationConfigParser;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 内部应用登录客户端：管理端与用户端作为机密客户端，经本机 OIDC 端点回环换码并验签 `id_token`，
 * 校验通过后才建立端内会话。不直调 token 服务 Bean，保证客户端认证与协议校验与外部 SP 一致。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Service
public class DefaultInternalAppLoginClient implements InternalAppLoginClient {

    /** 回环登录诊断日志；只记录异常类型，不记录授权码、令牌或客户端密钥。 */
    private static final Logger log = LoggerFactory.getLogger(DefaultInternalAppLoginClient.class);

    /** 系统应用实例仓储（读客户端凭据与回调登记）。 */
    private final ApplicationInstanceQueryService instanceQueryService;

    /** OIDC 应用配置解析器（复用插件对 attributes 的解释）。 */
    private final OidcApplicationConfigParser configParser;

    /** 内部应用登录配置（回环 issuer 基址）。 */
    private final InternalAppProperties properties;

    /** 端内会话存储。 */
    private final InternalAppSessionStore sessionStore;

    /** 本地用户目录（按工号补数字用户 ID）。 */
    private final UserDirectory userDirectory;

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    /** 应用配置（会话 TTL）。 */
    private final AppProperties appProperties;

    /** HTTP 客户端（回环调用 token/discovery/JWKS 端点）。 */
    private final HttpClient httpClient;

    /**
     * 构造登录客户端。
     *
     * @param instanceQueryService 系统应用实例仓储
     * @param configParser OIDC 应用配置解析器
     * @param properties 内部应用登录配置
     * @param sessionStore 端内会话存储
     * @param userDirectory 本地用户目录
     * @param objectMapper JSON 处理器
     * @param appProperties 应用配置
     */
    public DefaultInternalAppLoginClient(ApplicationInstanceQueryService instanceQueryService,
                                  OidcApplicationConfigParser configParser,
                                  InternalAppProperties properties,
                                  InternalAppSessionStore sessionStore,
                                  UserDirectory userDirectory,
                                  ObjectMapper objectMapper,
                                  AppProperties appProperties) {
        this.instanceQueryService = instanceQueryService;
        this.configParser = configParser;
        this.properties = properties;
        this.sessionStore = sessionStore;
        this.userDirectory = userDirectory;
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    /**
     * 以授权码换取令牌并验签后建立端内会话。
     *
     * @param end 登录端
     * @param code 授权码
     * @param redirectUri 发起授权时使用的回调地址（须为登记值）
     * @param nonce 发起授权时生成的随机数，须与 `id_token` 的 nonce 一致
     * @param state 回调携带的 state
     * @param expectedState 发起时保存的 state，须与回调一致
     * @return 换码结果（不含令牌材料）
     * @throws BusinessException 参数缺失或回调地址未登记时抛出
     * @throws AuthenticationException 换码或 `id_token` 校验失败时抛出
     */
    public ExchangeResult exchange(InternalAppEnd end, String code, String redirectUri,
                                   String nonce, String state, String expectedState) {
        if (code == null || code.isBlank() || redirectUri == null || redirectUri.isBlank()
                || nonce == null || nonce.isBlank()) {
            throw new BusinessException(CommonErrors.BAD_REQUEST, "exchange: REQUIRED_PARAMS_MISSING");
        }
        // state 绑定发起浏览器：回调值必须与发起时保存值一致，不一致按登录失败处理且不换码。
        if (expectedState == null || !expectedState.equals(state)) {
            throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
        }

        ResolvedClient resolved = loadConfig(end);
        if (!resolved.config().isRedirectUriRegistered(redirectUri)) {
            throw new BusinessException(CommonErrors.BAD_REQUEST, "redirectUri: NOT_REGISTERED");
        }

        String idToken = exchangeToken(resolved, code, redirectUri);
        SignedJWT jwt = verifyIdToken(resolved, idToken, nonce);

        String sub = claim(jwt, "sub");
        String employeeNo = claim(jwt, "employee_no");
        if (employeeNo == null || employeeNo.isBlank()) {
            employeeNo = sub;
        }
        String name = claim(jwt, "name");
        String email = claim(jwt, "email");

        long now = Instant.now().getEpochSecond();
        InternalAppSession session = new InternalAppSession();
        session.setSessionId("IAS_" + UUID.randomUUID().toString().replace("-", ""));
        session.setEnd(end.name());
        session.setUserId(userDirectory.findByEmployeeNo(employeeNo)
                .map(user -> user.getId()).orElse(null));
        session.setSub(sub);
        session.setName(name == null || name.isBlank() ? sub : name);
        session.setEmail(email);
        // 暂存 id_token 仅供登出时拼 hint：它只证明身份、不能调接口，且只留在服务端会话缓存里，
        // 不随 ExchangeResult 返回前端，也不得写日志；登出撤销会话时随记录一并消失。
        session.setIdTokenHint(idToken);
        session.setCreatedAt(now);
        session.setExpiresAt(now + appProperties.getSessionTtlSeconds());
        sessionStore.save(session);
        return new ExchangeResult(session.getSessionId(), sub, session.getName());
    }

    /**
     * 按端与会话 ID 查询端内会话。
     *
     * @param end 登录端
     * @param sessionId 会话 ID
     * @return 会话；不存在或已过期时返回空
     */
    public Optional<InternalAppSession> validateSession(InternalAppEnd end, String sessionId) {
        return sessionStore.find(end, sessionId);
    }

    /**
     * 撤销端内会话（登出只影响本端）。
     *
     * @param end 登录端
     * @param sessionId 会话 ID
     */
    public void revoke(InternalAppEnd end, String sessionId) {
        sessionStore.delete(end, sessionId);
    }

    /**
     * 构造该端登出后浏览器整页跳转的 OP 登出地址（标准 RP 发起登出形态）。
     * 必须在撤销端内会话之前调用：撤销后会话记录（含暂存 hint）即不存在。
     *
     * @param end       登录端
     * @param sessionId 会话 ID（登出请求携带的端内会话 Cookie 值）
     * @return OP 登出地址；会话不存在/已过期时返回空（调用方回退本地跳转即可）
     */
    public Optional<String> logoutRedirectUrl(InternalAppEnd end, String sessionId) {
        // 1. 先取会话：没有它就没有 hint 可用，返回空让调用方走本地兜底。
        Optional<InternalAppSession> found = sessionStore.find(end, sessionId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        InternalAppSession session = found.get();

        // 2. 解析该系统应用客户端配置：client_id 与登出回跳登记都以实例配置为准，不硬编码。
        ResolvedClient resolved = loadConfig(end);
        StringBuilder url = new StringBuilder(properties.normalizedIssuerBaseUrl())
                .append("/application/oidc/logout?");
        boolean first = true;

        // 3. hint 有才拼（存量会话为空时省略，OP 统一走确认路径）；client_id 恒定拼上，
        //    使无 hint 时 OP 仍能凭它识别客户端并校验回跳登记。URL 只在服务端构造、不写日志。
        if (session.getIdTokenHint() != null && !session.getIdTokenHint().isBlank()) {
            url.append("id_token_hint=").append(encode(session.getIdTokenHint()));
            first = false;
        }
        if (!first) {
            url.append('&');
        }
        url.append("client_id=").append(encode(resolved.clientId()));

        // 4. 登出回跳只取实例登记的第一项（种子登记根路径 "/"）；
        //    未登记时省略该参数，OP 将停在已登出页而不是猜测跳转目标。
        String postLogoutRedirectUri = resolved.config().getPostLogoutRedirectUris().stream()
                .findFirst().orElse(null);
        if (postLogoutRedirectUri != null && !postLogoutRedirectUri.isBlank()) {
            url.append("&post_logout_redirect_uri=").append(encode(postLogoutRedirectUri));
        }

        // 5. 附随机 state 保持协议完整形态（当前根路径落地页不消费）；hint 可能已过期，
        //    OP 按标准接受过期 hint 认会话归属，过期与否不影响这里的拼接。
        url.append("&state=").append(UUID.randomUUID().toString().replace("-", ""));
        return Optional.of(url.toString());
    }

    /** 已解析的系统应用客户端配置：client_id 为实例键，配置由 OIDC 插件解析 attributes 得到。 */
    private record ResolvedClient(String clientId, OidcApplicationConfig config) {
    }

    /** 读取系统应用配置：实例不存在或未启用按登录失败处理，不回退其他应用。 */
    private ResolvedClient loadConfig(InternalAppEnd end) {
        ApplicationPluginInstanceBo instance = instanceQueryService
                .findEnabledByInstanceId(end.getInstanceId())
                .orElseThrow(() -> new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED));
        ApplicationPluginInstanceView view = new ApplicationPluginInstanceView(
                instance.getApplicationPluginInstanceId(),
                instance.getApplicationPluginInstanceKey(),
                instance.getApplicationPluginId(),
                instance.getName(),
                instance.getApplicationPluginAttributes());
        return new ResolvedClient(instance.getApplicationPluginInstanceKey(), configParser.parse(view));
    }

    /** 回环调用 token 端点：表单参数 + 基本认证，响应体不回显。 */
    private String exchangeToken(ResolvedClient resolved, String code, String redirectUri) {
        String credentials = resolved.clientId() + ":" + resolved.config().getClientSecret();
        String basic = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        String body = "grant_type=authorization_code"
                + "&code=" + encode(code)
                + "&redirect_uri=" + encode(redirectUri);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(properties.normalizedIssuerBaseUrl() + "/application/oidc/token"))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
            }
            JsonNode json = objectMapper.readTree(response.body());
            String idToken = json.path("id_token").asString(null);
            if (idToken == null || idToken.isBlank()) {
                throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
            }
            return idToken;
        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Internal app token exchange failed: exception={}",
                    e.getClass().getSimpleName());
            throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
        }
    }

    /** 经 discovery 取得 JWKS 并验签，再逐项校验 iss/aud/exp/nonce。 */
    private SignedJWT verifyIdToken(ResolvedClient resolved, String idToken, String nonce) {
        try {
            SignedJWT jwt = SignedJWT.parse(idToken);
            String kid = jwt.getHeader().getKeyID();
            if (kid == null || !JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm())) {
                throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
            }
            JWK jwk = fetchJwks().getKeyByKeyId(kid);
            if (!(jwk instanceof RSAKey rsaKey)) {
                throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
            }
            // 签名校验在声明校验之前：未验签的声明一律不可信。
            if (!jwt.verify(new RSASSAVerifier(rsaKey.toRSAPublicKey()))) {
                throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
            }
            var claims = jwt.getJWTClaimsSet();
            String issuer = properties.normalizedIssuerBaseUrl();
            Date expiresAt = claims.getExpirationTime();
            if (!issuer.equals(trimTrailingSlash(claims.getIssuer()))
                    || claims.getAudience() == null
                    || !claims.getAudience().contains(resolved.clientId())
                    || expiresAt == null
                    || expiresAt.toInstant().isBefore(Instant.now())
                    || !nonce.equals(claims.getStringClaim("nonce"))) {
                throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
            }
            return jwt;
        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Internal app id_token verification failed: exception={}",
                    e.getClass().getSimpleName());
            throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
        }
    }

    /** 经 discovery 文档取得 jwks_uri 后拉取 JWKS。 */
    private JWKSet fetchJwks() throws Exception {
        String issuer = properties.normalizedIssuerBaseUrl();
        HttpRequest discoveryRequest = HttpRequest.newBuilder()
                .uri(URI.create(issuer + "/.well-known/openid-configuration"))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> discovery = httpClient.send(discoveryRequest,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (discovery.statusCode() != 200) {
            throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
        }
        String jwksUri = objectMapper.readTree(discovery.body()).path("jwks_uri").asString(null);
        if (jwksUri == null || jwksUri.isBlank()) {
            throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
        }
        HttpRequest jwksRequest = HttpRequest.newBuilder()
                .uri(URI.create(jwksUri))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> jwksResponse = httpClient.send(jwksRequest,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (jwksResponse.statusCode() != 200) {
            throw new AuthenticationException(CommonErrors.OIDC_LOGIN_FAILED);
        }
        return JWKSet.parse(jwksResponse.body());
    }

    /** 读取字符串声明，缺失时返回 null。 */
    private String claim(SignedJWT jwt, String name) {
        try {
            return jwt.getJWTClaimsSet().getStringClaim(name);
        } catch (Exception e) {
            log.debug("Internal app id_token claim is unavailable: claim={}, exception={}",
                    name, e.getClass().getSimpleName());
            return null;
        }
    }

    /** issuer 去尾斜杠后与配置基址同形态比较。 */
    private String trimTrailingSlash(String value) {
        if (value == null) {
            return null;
        }
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    /** 表单值编码。 */
    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
