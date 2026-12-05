package com.example.logindemo.oidc;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * OIDC Discovery 客户端：加载并缓存 IdP 元数据，同时校验 issuer 一致性。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class OidcDiscoveryClient {

    /** 支持 OAuth2/OIDC 常见 snake_case 字段并忽略未使用声明。 */
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    /** 本地 OIDC 配置。 */
    private final AppProperties.Oidc properties;

    /** 用于调用 Discovery 端点的 HTTP 客户端。 */
    private final RestClient restClient;

    /** 已加载并验证过的 Discovery 文档。 */
    private volatile OidcDiscoveryDocument document;

    @Autowired
    public OidcDiscoveryClient(AppProperties appProperties) {
        this(appProperties.getOidc(), RestClient.create());
    }

    OidcDiscoveryClient(AppProperties.Oidc properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    /** 返回缓存的 Discovery 文档，首次调用时从 IdP 根路径加载并校验 issuer。 */
    public OidcDiscoveryDocument getDocument() {
        OidcDiscoveryDocument current = document;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (document == null) {
                String url = properties.getIssuer() + "/.well-known/openid-configuration";
                String body = restClient.get()
                        .uri(url)
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(String.class);
                if (body == null || body.isBlank()) {
                    throw new BusinessException(ErrorCode.OIDC_DISCOVERY_FAILED);
                }
                OidcDiscoveryDocument loaded = parse(body);
                if (!properties.getIssuer().equals(loaded.getIssuer())) {
                    throw new BusinessException(ErrorCode.OIDC_DISCOVERY_FAILED);
                }
                document = loaded;
            }
            return document;
        }
    }

    /** 解析 Discovery JSON，格式错误统一转换为业务异常。 */
    private OidcDiscoveryDocument parse(String body) {
        try {
            return OBJECT_MAPPER.readValue(body, OidcDiscoveryDocument.class);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OIDC_DISCOVERY_FAILED);
        }
    }
}
