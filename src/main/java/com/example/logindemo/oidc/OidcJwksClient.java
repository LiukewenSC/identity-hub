package com.example.logindemo.oidc;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * OIDC JWKS 客户端：按 kid 缓存公钥并在未知 kid 出现时刷新密钥集。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class OidcJwksClient {

    /** 用于解析 JWKS URI 的 Discovery 客户端。 */
    private final OidcDiscoveryClient discoveryClient;

    /** 用于下载 JWKS 的 HTTP 客户端。 */
    private final RestClient restClient;

    /** 最近一次加载的 JWKS。 */
    private volatile JWKSet cached;

    @Autowired
    public OidcJwksClient(OidcDiscoveryClient discoveryClient) {
        this(discoveryClient, RestClient.create());
    }

    OidcJwksClient(OidcDiscoveryClient discoveryClient, RestClient restClient) {
        this.discoveryClient = discoveryClient;
        this.restClient = restClient;
    }

    /** 返回 kid 对应的 RSA 公钥，缓存未命中时刷新一次 JWKS。 */
    public RSAKey getRsaKey(String keyId) {
        JWK key = current().getKeyByKeyId(keyId);
        if (key == null) {
            cached = load();
            key = cached.getKeyByKeyId(keyId);
        }
        if (!(key instanceof RSAKey rsaKey)) {
            throw new BusinessException(ErrorCode.OIDC_JWKS_FAILED);
        }
        return rsaKey;
    }

    /** 返回当前缓存的 JWKS，尚未加载时执行一次刷新。 */
    private JWKSet current() {
        JWKSet current = cached;
        return current != null ? current : refresh();
    }

    /** 重新加载并替换缓存的 JWKS。 */
    private JWKSet refresh() {
        cached = load();
        return cached;
    }

    /** 从 Discovery 返回的 jwks_uri 下载并解析 JWKS。 */
    private JWKSet load() {
        String jwksUri = discoveryClient.getDocument().getJwksUri();
        String body = restClient.get()
                .uri(jwksUri)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(String.class);
        if (body == null || body.isBlank()) {
            throw new BusinessException(ErrorCode.OIDC_JWKS_FAILED);
        }
        try {
            return JWKSet.parse(body);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OIDC_JWKS_FAILED);
        }
    }
}
