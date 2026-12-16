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

    /** JWKS 缓存有效期（毫秒）：到期后下一次调用重新拉取；吊销的旧钥不会无限期被信任。 */
    static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;

    /** 未知 kid 刷新最小间隔（毫秒）：首次未知 kid 立即刷新，后续重复未知 kid 在窗口内不再回源（防伪造 kid 洪泛）。 */
    static final long UNKNOWN_KID_REFRESH_MIN_INTERVAL_MILLIS = 30 * 1000L;

    /** 最近一次加载的 JWKS 缓存条目，按 jwks_uri 隔离。 */
    private final Map<String, CachedJwks> cachedByJwksUri = new ConcurrentHashMap<>();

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
        long now = System.currentTimeMillis();
        CachedJwks entry = cachedByJwksUri.get(jwksUri);
        if (entry == null || now >= entry.expiresAtMillis()) {
            entry = new CachedJwks(load(jwksUri), now + CACHE_TTL_MILLIS, 0L);
            cachedByJwksUri.put(jwksUri, entry);
        }
        JWK key = entry.jwkSet().getKeyByKeyId(keyId);
        if (key == null && now - entry.lastUnknownKidRefreshAtMillis()
                >= UNKNOWN_KID_REFRESH_MIN_INTERVAL_MILLIS) {
            // 首次未知 kid 立即刷新（lastUnknownKidRefreshAtMillis=0），窗口内重复未知 kid 不再回源。
            CachedJwks refreshed = new CachedJwks(load(jwksUri), now + CACHE_TTL_MILLIS, now);
            cachedByJwksUri.put(jwksUri, refreshed);
            entry = refreshed;
            key = entry.jwkSet().getKeyByKeyId(keyId);
        }
        if (!(key instanceof RSAKey rsaKey)) {
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_JWKS_FAILED);
        }
        return rsaKey;
    }

    /** JWKS 缓存条目：密钥集、过期时刻与最近一次未知 kid 刷新时刻（epoch 毫秒，0 表示尚未因未知 kid 刷新）。 */
    private record CachedJwks(JWKSet jwkSet, long expiresAtMillis, long lastUnknownKidRefreshAtMillis) {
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
