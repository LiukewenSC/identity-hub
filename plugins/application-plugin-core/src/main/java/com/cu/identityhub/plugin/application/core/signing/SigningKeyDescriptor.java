package com.cu.identityhub.plugin.application.core.signing;

/**
 * 签名密钥管理视图：只包含公钥/证书和元数据，不含私钥材料。
 *
 * @param pluginId 插件标识
 * @param keyId 密钥标识
 * @param status 当前状态
 * @param algorithm 签名算法
 * @param createdAt 创建时间
 * @param activatedAt 激活时间
 * @param retiredAt 退役时间
 * @param disabledAt 停用时间
 * @param reason 停用或紧急轮转原因
 * @param notAfter 证书到期时间
 * @param publicMaterial 公钥或证书
 * @param publicMaterialFormat 公钥材料格式
 * @param publicationPath 发布路径
 * @author kewen
 * @since 2026-12-10
 */
public record SigningKeyDescriptor(String pluginId,
                                   String keyId,
                                   SigningKeyStatus status,
                                   String algorithm,
                                   String createdAt,
                                   String activatedAt,
                                   String retiredAt,
                                   String disabledAt,
                                   String reason,
                                   String notAfter,
                                   String publicMaterial,
                                   String publicMaterialFormat,
                                   String publicationPath) {

    /**
     * 从插件描述与密钥条目构造管理视图。
     *
     * @param plugin 插件签名密钥描述
     * @param key 密钥条目
     * @return 管理视图
     */
    public static SigningKeyDescriptor from(SigningKeyPluginDescriptor plugin, SigningKeyEntry key) {
        return new SigningKeyDescriptor(
                plugin.pluginId(),
                key.keyId(),
                key.status(),
                plugin.algorithm(),
                key.createdAt(),
                key.activatedAt(),
                key.retiredAt(),
                key.disabledAt(),
                key.reason(),
                key.notAfter(),
                key.material().publicMaterial(),
                key.material().format(),
                plugin.publicationPath());
    }
}
