package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

/**
 * id_token 客户端验签器：经 discovery 文档取得 JWKS 后验签，并逐项校验 iss/aud/exp/nonce。
 *
 * <p>供宿主内核的内部应用回环登录调用（模块边界上的装配例外）：内核只持有本契约而不直接
 * 使用 Nimbus 类型；拉取 discovery/JWKS 的 HTTP 调用与 RS256 验签全部收敛在本插件内。
 * 失败统一抛插件契约异常，对外错误码（wire code）为归一化原因码，消息不含令牌等协议材料，
 * 调用方据此译为自身的业务错误并可按原因码记录诊断日志（不记录令牌原文）。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
public class OidcIdTokenVerifier {

    /** 验签诊断日志；只记录异常类型，不记录令牌、JWKS 内容或期望值。 */
    private static final Logger log = LoggerFactory.getLogger(OidcIdTokenVerifier.class);

    /** JSON 处理器（解析 discovery 文档）。 */
    private final ObjectMapper objectMapper;

    /** HTTP 客户端（拉取 discovery 与 JWKS 端点）。 */
    private final HttpClient httpClient;

    /**
     * 构造验签器，使用默认 HTTP 客户端（连接超时 5 秒）。
     *
     * @param objectMapper JSON 处理器
     */
    public OidcIdTokenVerifier(ObjectMapper objectMapper) {
        this(objectMapper, HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build());
    }

    /**
     * 构造验签器并注入 HTTP 客户端（测试可用）。
     *
     * @param objectMapper JSON 处理器
     * @param httpClient   HTTP 客户端
     */
    OidcIdTokenVerifier(ObjectMapper objectMapper, HttpClient httpClient) {
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    /**
     * 验签并校验一个 id_token。
     *
     * <p>discovery 地址由期望 issuer 派生（{@code <issuer>/.well-known/openid-configuration}），
     * 与 issuer 基址同源；期望值的比较在签名校验之后进行，未验签的声明一律不可信。</p>
     *
     * @param idToken         原始 id_token（紧凑序列化形态）
     * @param expectedIssuer  期望的签发者（issuer 基址，容忍尾斜杠差异）
     * @param expectedAudience 期望的受众（通常为客户端标识）
     * @param expectedNonce   发起授权时生成的随机数，须与声明 nonce 一致
     * @return 已验签声明视图（含 {@code sub}）
     * @throws ApplicationPluginException 令牌格式、签名、discovery 拉取或任一声明校验失败时抛出
     */
    public VerifiedIdTokenView verify(String idToken, String expectedIssuer,
                                      String expectedAudience, String expectedNonce) {
        if (isBlank(idToken) || isBlank(expectedIssuer) || isBlank(expectedAudience) || isBlank(expectedNonce)) {
            throw failure("id_token_malformed");
        }
        SignedJWT jwt;
        try {
            jwt = SignedJWT.parse(idToken);
        } catch (Exception e) {
            log.debug("id_token parse failed: exception={}", e.getClass().getSimpleName());
            throw failure("id_token_malformed");
        }
        String kid = jwt.getHeader().getKeyID();
        if (isBlank(kid) || !JWSAlgorithm.RS256.equals(jwt.getHeader().getAlgorithm())) {
            throw failure("id_token_malformed");
        }

        JWKSet jwkSet;
        try {
            jwkSet = fetchJwks(expectedIssuer);
        } catch (ApplicationPluginException e) {
            throw e;
        } catch (Exception e) {
            log.warn("id_token discovery fetch failed: exception={}", e.getClass().getSimpleName());
            throw failure("id_token_discovery_failed");
        }
        JWK jwk = jwkSet.getKeyByKeyId(kid);
        if (!(jwk instanceof RSAKey rsaKey)) {
            throw failure("id_token_key_unavailable");
        }

        // 签名校验在声明校验之前：未验签的声明一律不可信。
        boolean signatureValid;
        try {
            signatureValid = jwt.verify(new RSASSAVerifier(rsaKey.toRSAPublicKey()));
        } catch (Exception e) {
            log.debug("id_token signature verification errored: exception={}", e.getClass().getSimpleName());
            throw failure("id_token_signature_invalid");
        }
        if (!signatureValid) {
            throw failure("id_token_signature_invalid");
        }

        JWTClaimsSet claims;
        try {
            claims = jwt.getJWTClaimsSet();
        } catch (Exception e) {
            log.debug("id_token claims set unavailable: exception={}", e.getClass().getSimpleName());
            throw failure("id_token_malformed");
        }
        if (!expectedIssuer.equals(trimTrailingSlash(claims.getIssuer()))) {
            throw failure("id_token_issuer_invalid");
        }
        if (claims.getAudience() == null || !claims.getAudience().contains(expectedAudience)) {
            throw failure("id_token_audience_invalid");
        }
        Date expiresAt = claims.getExpirationTime();
        if (expiresAt == null || expiresAt.toInstant().isBefore(Instant.now())) {
            throw failure("id_token_expired");
        }
        String nonceClaim;
        try {
            nonceClaim = claims.getStringClaim("nonce");
        } catch (Exception e) {
            log.debug("id_token nonce claim unavailable: exception={}", e.getClass().getSimpleName());
            throw failure("id_token_nonce_invalid");
        }
        // 期望 nonce 为空按不匹配处理（避免 NPE 逃逸契约）；比较用常量时间避免时序侧信道。
        boolean nonceMatches = expectedNonce != null && nonceClaim != null
                && MessageDigest.isEqual(expectedNonce.getBytes(StandardCharsets.UTF_8),
                        nonceClaim.getBytes(StandardCharsets.UTF_8));
        if (!nonceMatches) {
            throw failure("id_token_nonce_invalid");
        }
        String subject = claims.getSubject();
        if (isBlank(subject)) {
            throw failure("id_token_malformed");
        }
        Map<String, Object> claimValues;
        try {
            claimValues = claims.getClaims();
        } catch (Exception e) {
            log.debug("id_token claims unavailable: exception={}", e.getClass().getSimpleName());
            throw failure("id_token_malformed");
        }
        return new VerifiedIdTokenView(subject, claimValues);
    }

    /** 经 discovery 文档取得 jwks_uri 后拉取 JWKS；任一端点非 200 或文档缺字段按拉取失败上抛。 */
    private JWKSet fetchJwks(String issuer) throws Exception {
        String normalizedIssuer = trimTrailingSlash(issuer);
        String discoveryBody = fetch(normalizedIssuer + "/.well-known/openid-configuration");
        String jwksUri = objectMapper.readTree(discoveryBody).path("jwks_uri").asString(null);
        if (isBlank(jwksUri)) {
            throw failure("id_token_discovery_failed");
        }
        return JWKSet.parse(fetch(jwksUri));
    }

    /** GET 拉取一个 JSON 端点并返回响应体；非 200 按拉取失败处理。 */
    private String fetch(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response = httpClient.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw failure("id_token_discovery_failed");
        }
        return response.body();
    }

    /** 构造归一化验签失败（消息不含任何协议材料，原因只体现在 wire code）。 */
    private ApplicationPluginException failure(String wireCode) {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_PROTOCOL_STATE, wireCode, "Invalid id_token");
    }

    /** issuer 去尾斜杠后与基址同形态比较。 */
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

    /** 空白判定。 */
    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
