package com.cu.sso.plugin.oidc;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * OIDC 插件从认证源实例 attributes 中解析出的客户端配置。
 *
 * @author kewen
 * @since 2026-12-05
 */
public final class OidcPluginConfig {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final List<String> DEFAULT_SCOPES = List.of("openid", "profile", "email");

    private final String issuer;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final List<String> scopes;

    private OidcPluginConfig(String issuer, String clientId, String clientSecret,
                             String redirectUri, List<String> scopes) {
        this.issuer = issuer;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.scopes = List.copyOf(scopes);
    }

    /**
     * 解析并校验认证源实例配置。
     *
     * @param json 实例 attributes 中的 JSON 配置
     * @return 校验后的不可变配置
     * @throws AuthenticationPluginException 必填字段缺失或格式非法时抛出
     */
    public static OidcPluginConfig fromJson(String json) {
        try {
            JsonNode node = OBJECT_MAPPER.readTree(json);
            String issuer = requiredText(node, "issuer");
            String clientId = requiredText(node, "clientId");
            String clientSecret = requiredText(node, "clientSecret");
            String redirectUri = requiredText(node, "redirectUri");
            List<String> scopes = parseScopes(node.get("scopes"));
            return new OidcPluginConfig(issuer, clientId, clientSecret, redirectUri, scopes);
        } catch (AuthenticationPluginException e) {
            throw e;
        } catch (Exception e) {
            throw new AuthenticationPluginException(PluginErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, "INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG");
        }
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw new AuthenticationPluginException(PluginErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, "INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG");
        }
        return value.asString();
    }

    private static List<String> parseScopes(JsonNode node) {
        if (node == null || node.isNull() || node.isEmpty()) {
            return DEFAULT_SCOPES;
        }
        if (!node.isArray()) {
            throw new AuthenticationPluginException(PluginErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, "INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG");
        }
        List<String> scopes = new ArrayList<>();
        node.forEach(value -> {
            if (!value.isString() || value.asString().isBlank()) {
                throw new AuthenticationPluginException(PluginErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, "INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG");
            }
            scopes.add(value.asString());
        });
        return scopes.isEmpty() ? DEFAULT_SCOPES : scopes;
    }

    public String getIssuer() {
        return issuer;
    }

    public String getClientId() {
        return clientId;
    }

    public String getClientSecret() {
        return clientSecret;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public List<String> getScopes() {
        return scopes;
    }
}
