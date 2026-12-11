package com.cu.identityhub.plugin.application.core.signing;

/**
 * 签名密钥材料：私钥材料只由所属插件解释，公钥材料用于管理面展示。
 *
 * @param privateMaterial 插件私有私钥材料；DESTROYED 状态为 null
 * @param publicMaterial 公钥或证书，用于管理面展示
 * @param format 公钥材料格式，例如 JWK 或 PEM
 * @author kewen
 * @since 2026-12-10
 */
public record SigningKeyMaterial(String privateMaterial, String publicMaterial, String format) {

    public SigningKeyMaterial {
        if (publicMaterial == null || publicMaterial.isBlank()) {
            throw new IllegalArgumentException("publicMaterial: REQUIRED");
        }
        if (format == null || format.isBlank()) {
            throw new IllegalArgumentException("format: REQUIRED");
        }
    }

    /**
     * 是否仍保留私钥材料。
     *
     * @return 私钥材料非空时返回 true
     */
    public boolean hasPrivateMaterial() {
        return privateMaterial != null && !privateMaterial.isBlank();
    }

    /**
     * 返回移除私钥材料、保留公钥材料的副本。
     *
     * @return 仅含公钥的材料
     */
    public SigningKeyMaterial withoutPrivateMaterial() {
        return new SigningKeyMaterial(null, publicMaterial, format);
    }
}
