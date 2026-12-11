package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginErrorCode;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginException;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * OIDC 应用配置解析器：在复用 OAuth2 的 attributes 解析（clientSecret、redirectUris、scopes）之外，
 * 额外解析 OIDC 独有的登出回跳登记（postLogoutRedirectUris），OAuth2 共享配置不掺入登出概念。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OidcApplicationConfigParser {

    /** OAuth2 配置解析器。 */
    private final OAuth2ApplicationConfigParser oauth2ConfigParser;

    /** JSON 处理器，用于读取本层独有字段。 */
    private final ObjectMapper objectMapper;

    public OidcApplicationConfigParser(OAuth2ApplicationConfigParser oauth2ConfigParser,
                                       ObjectMapper objectMapper) {
        this.oauth2ConfigParser = oauth2ConfigParser;
        this.objectMapper = objectMapper;
    }

    /**
     * 解析 OIDC 应用配置，复用 OAuth2 的 clientSecret/redirectUris/scopes 语义并补登出回跳登记。
     *
     * @throws ApplicationPluginException 配置缺失、非法或登出回跳登记无法解析时抛出
     */
    public OidcApplicationConfig parse(ApplicationPluginInstanceView application) {
        // 1. 先复用 OAuth2 解析完成客户端凭据与授权回调登记（本层不重复其校验口径）。
        var oauth2Config = oauth2ConfigParser.parse(application);

        // 2. 再读 OIDC 独有字段：缺失或非数组按空登记处理（意味着该实例不允许登出回跳），
        //    数组内只保留非空字符串；解析失败按配置错误拒绝且不回显 attributes 内容。
        List<String> postLogoutRedirectUris;
        try {
            JsonNode root = objectMapper.readTree(application.attributes());
            postLogoutRedirectUris = strings(root == null ? null : root.get("postLogoutRedirectUris"));
        } catch (JacksonException e) {
            throw new ApplicationPluginException(
                    ApplicationPluginErrorCode.INVALID_APPLICATION_CONFIG,
                    "invalid_client",
                    "Invalid application configuration");
        }
        return new OidcApplicationConfig(oauth2Config, postLogoutRedirectUris);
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
