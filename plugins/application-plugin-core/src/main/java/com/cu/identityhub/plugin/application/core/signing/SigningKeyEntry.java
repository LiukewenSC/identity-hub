package com.cu.identityhub.plugin.application.core.signing;

/**
 * 密钥集中的单把签名密钥：状态、生命周期时间、密钥材料和公开证书。
 *
 * @param keyId 稳定密钥标识，URL 安全
 * @param status 当前状态
 * @param createdAt 创建时间，ISO-8601 字符串
 * @param activatedAt 激活时间；未激活时为 null
 * @param retiredAt 退役时间；未退役时为 null
 * @param disabledAt 停用时间；未停用时为 null
 * @param reason 停用或紧急轮转原因
 * @param notAfter 证书到期时间；没有证书时为 null
 * @param material 私钥与公钥材料
 * @author kewen
 * @since 2026-12-10
 */
public record SigningKeyEntry(String keyId,
                              SigningKeyStatus status,
                              String createdAt,
                              String activatedAt,
                              String retiredAt,
                              String disabledAt,
                              String reason,
                              String notAfter,
                              SigningKeyMaterial material) {

    public SigningKeyEntry {
        if (keyId == null || keyId.isBlank()) {
            throw new IllegalArgumentException("keyId: REQUIRED");
        }
        if (status == null) {
            throw new IllegalArgumentException("status: REQUIRED");
        }
        if (material == null) {
            throw new IllegalArgumentException("material: REQUIRED");
        }
    }

    /**
     * 是否仍保留私钥材料。
     *
     * @return 私钥材料非空时返回 true
     */
    public boolean hasPrivateMaterial() {
        return material.hasPrivateMaterial();
    }
}
