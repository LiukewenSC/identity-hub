package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 解析 OAuth2/OIDC 应用的 application_plugin_attributes。
 * 解析失败只返回协议中立的配置错误，不回显 attributes 内容。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2ApplicationConfigParser {

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    public OAuth2ApplicationConfigParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** 解析应用私有配置。 */
    public OAuth2ApplicationConfig parse(ApplicationPluginInstanceView application) {
        try {
            JsonNode root = objectMapper.readTree(application.attributes());
            if (root == null || !root.isObject()) {
                throw invalidConfig();
            }
            String clientSecret = text(root, "clientSecret");
            if (clientSecret == null || clientSecret.isBlank()) {
                throw invalidConfig();
            }
            // signInUrl 只如实带入配置模型：缺失/非字符串按未登记处理，
            // 其语法合法性留给启动解析判定，不得让可选的门户字段影响本次整体配置口径。
            return new OAuth2ApplicationConfig(
                    clientSecret,
                    strings(root.get("redirectUris")),
                    strings(root.get("scopes")),
                    text(root, SignInUrlLaunchSupport.SIGN_IN_URL_FIELD));
        } catch (JacksonException e) {
            throw invalidConfig();
        }
    }

    /** 构造不回显 attributes 内容的配置错误。 */
    private ApplicationPluginException invalidConfig() {
        return new ApplicationPluginException(
                ApplicationPluginErrorCode.INVALID_APPLICATION_CONFIG,
                "invalid_client",
                "Invalid application configuration");
    }

    /** 读取字符串字段；缺失或类型不符返回 null。 */
    private String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node != null && node.isString() ? node.asString() : null;
    }

    /** 读取字符串数组字段，过滤空值。 */
    private List<String> strings(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (item.isString() && !item.asString().isBlank()) {
                values.add(item.asString());
            }
        }
        return List.copyOf(values);
    }
}
