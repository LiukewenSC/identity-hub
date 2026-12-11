package com.cu.identityhub.plugin.application.core.signing;

/**
 * 插件全局签名密钥描述：插件向宿主声明展示名称、算法和公钥发布位置。
 *
 * @param pluginId 插件标识
 * @param scope 作用域，当前为 global
 * @param displayName 管理面展示名称
 * @param algorithm 签名算法
 * @param publicationPath 公钥或 metadata 发布路径
 * @author kewen
 * @since 2026-12-10
 */
public record SigningKeyPluginDescriptor(String pluginId,
                                         String scope,
                                         String displayName,
                                         String algorithm,
                                         String publicationPath) {

    public SigningKeyPluginDescriptor {
        requireText(pluginId, "pluginId");
        requireText(scope, "scope");
        requireText(displayName, "displayName");
        requireText(algorithm, "algorithm");
        requireText(publicationPath, "publicationPath");
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + ": REQUIRED");
        }
    }
}
