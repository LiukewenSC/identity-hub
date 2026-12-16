package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OIDC Discovery 客户端：按 issuer 加载并缓存 IdP 元数据，同时校验 issuer 一致性。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcDiscoveryClient {

    /** 支持 OAuth2/OIDC 常见 snake_case 字段并忽略未使用声明。 */
    /** Discovery 失败诊断日志；只记录异常类型，不记录 issuer 或响应内容。 */
    private static final Logger log = LoggerFactory.getLogger(OidcDiscoveryClient.class);

    private static final JsonMapper OBJECT_MAPPER = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /** 用于调用 Discovery 端点的 HTTP 客户端。 */
    private final RestClient restClient;

    /**
     * Discovery 缓存有效期（毫秒）：到期后下一次调用重新拉取，使 IdP 轮换端点在可控窗口内生效；
     * 不设为永久缓存——吊销/换 jwks_uri 的窗口因此不超过本时长。
     */
    static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;

    /** 已加载并验证过的 Discovery 文档缓存，按 issuer 隔离并携带过期时刻。 */
    private final Map<String, CachedDocument> documentsByIssuer = new ConcurrentHashMap<>();

    public OidcDiscoveryClient() {
        this(OidcHttpClients.create());
    }

    OidcDiscoveryClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /**
     * 返回当前 issuer 的 Discovery 文档；缓存未过期时直接返回，过期后重新加载并校验 issuer。
     * 加载失败按频道失败抛出（不回放过期文档，避免用已被吊销的元数据继续认证）。
     *
     * @param config 插件配置（提供 issuer）
     * @return Discovery 文档
     */
    public OidcDiscoveryDocument getDocument(OidcPluginConfig config) {
        String issuer = config.getIssuer();
        CachedDocument cached = documentsByIssuer.get(issuer);
        if (cached != null && System.currentTimeMillis() < cached.expiresAtMillis()) {
            return cached.document();
        }
        OidcDiscoveryDocument loaded = load(issuer);
        documentsByIssuer.put(issuer,
                new CachedDocument(loaded, System.currentTimeMillis() + CACHE_TTL_MILLIS));
        return loaded;
    }

    /** Discovery 缓存条目：文档与过期时刻（epoch 毫秒）。 */
    private record CachedDocument(OidcDiscoveryDocument document, long expiresAtMillis) {
    }

    private OidcDiscoveryDocument load(String issuer) {
        try {
            String url = issuer + "/.well-known/openid-configuration";
            String body = restClient.get()
                    .uri(url)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(String.class);
            if (body == null || body.isBlank()) {
                throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_DISCOVERY_FAILED);
            }
            OidcDiscoveryDocument loaded = OBJECT_MAPPER.readValue(body, OidcDiscoveryDocument.class);
            if (!issuer.equals(loaded.getIssuer())) {
                throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_DISCOVERY_FAILED);
            }
            return loaded;
        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("OIDC discovery failed: exception={}", e.getClass().getSimpleName());
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.OIDC_DISCOVERY_FAILED);
        }
    }
}
