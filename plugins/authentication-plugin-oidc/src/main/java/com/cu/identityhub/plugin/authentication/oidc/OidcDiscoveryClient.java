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

    /** 已加载并验证过的 Discovery 文档，按 issuer 隔离。 */
    private final Map<String, OidcDiscoveryDocument> documentsByIssuer = new ConcurrentHashMap<>();

    public OidcDiscoveryClient() {
        this(OidcHttpClients.create());
    }

    OidcDiscoveryClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /** 返回当前 issuer 的 Discovery 文档，首次调用时从 IdP 根路径加载并校验 issuer。 */
    public OidcDiscoveryDocument getDocument(OidcPluginConfig config) {
        return documentsByIssuer.computeIfAbsent(config.getIssuer(), this::load);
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
