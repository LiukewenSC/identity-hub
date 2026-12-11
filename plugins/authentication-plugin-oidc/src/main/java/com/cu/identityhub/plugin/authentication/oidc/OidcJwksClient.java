package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.nimbusds.jose.jwk.JWK;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OIDC JWKS 客户端：按 jwks_uri 缓存公钥并在未知 kid 出现时刷新密钥集。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcJwksClient {

    /** JWKS 加载失败诊断日志；只记录异常类型，不记录 jwks_uri 或密钥内容。 */
    private static final Logger log = LoggerFactory.getLogger(OidcJwksClient.class);

    /** 用于解析 JWKS URI 的 Discovery 客户端。 */
    private final OidcDiscoveryClient discoveryClient;

    /** 用于下载 JWKS 的 HTTP 客户端。 */
    private final RestClient restClient;

    /** 最近一次加载的 JWKS，按 jwks_uri 隔离。 */
    private final Map<String, JWKSet> cachedByJwksUri = new ConcurrentHashMap<>();

    public OidcJwksClient(OidcDiscoveryClient discoveryClient) {
        this(discoveryClient, OidcHttpClients.create());
    }

    OidcJwksClient(OidcDiscoveryClient discoveryClient, RestClient restClient) {
        this.discoveryClient = discoveryClient;
        this.restClient = restClient;
    }

    /**
     * 返回 kid 对应的 RSA 公钥，缓存未命中时刷新该 jwks_uri 的密钥集。
     *
     * @throws AuthenticationException 密钥集不可用或不存在匹配的 RSA 公钥时抛出
     */
    public RSAKey getRsaKey(OidcPluginConfig config, String keyId) {
        String jwksUri = discoveryClient.getDocument(config).getJwksUri();
        JWKSet current = cachedByJwksUri.computeIfAbsent(jwksUri, this::load);
        JWK key = current.getKeyByKeyId(keyId);
        if (key == null) {
            JWKSet refreshed = load(jwksUri);
            cachedByJwksUri.put(jwksUri, refreshed);
            key = refreshed.getKeyByKeyId(keyId);
        }
        if (!(key instanceof RSAKey rsaKey)) {
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_JWKS_FAILED);
        }
        return rsaKey;
    }

    /** 从 Discovery 返回的 jwks_uri 下载并解析 JWKS。 */
    private JWKSet load(String jwksUri) {
        try {
            String body = restClient.get()
                    .uri(jwksUri)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
            if (body == null || body.isBlank()) {
                throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_JWKS_FAILED);
            }
            return JWKSet.parse(body);
        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("OIDC JWKS load failed: exception={}", e.getClass().getSimpleName());
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_JWKS_FAILED);
        }
    }
}
