package com.cu.identityhub.admin.settings.dto;

import java.util.List;

/**
 * 按插件分组的签名密钥视图。
 *
 * @param pluginId 插件标识
 * @param pluginDisplayName 插件展示名称
 * @param scope 作用域
 * @param displayName 签名密钥展示名称
 * @param algorithm 签名算法
 * @param publicationPath 公钥或 metadata 发布路径
 * @param keys 密钥列表
 * @author kewen
 * @since 2026-12-10
 */
public record SigningKeyPluginResp(String pluginId,
                                   String pluginDisplayName,
                                   String scope,
                                   String displayName,
                                   String algorithm,
                                   String publicationPath,
                                   List<SigningKeyResp> keys) {
}
