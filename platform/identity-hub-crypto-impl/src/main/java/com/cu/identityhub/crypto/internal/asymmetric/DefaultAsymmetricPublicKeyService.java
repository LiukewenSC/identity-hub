package com.cu.identityhub.crypto.internal.asymmetric;

import com.cu.identityhub.crypto.ActivePublicKey;
import com.cu.identityhub.crypto.AsymmetricPublicKeyService;

/**
 * 默认非对称公钥导出服务：直接复用非对称密钥环解析 active 版本公钥，
 * 只返回公钥与元数据，不接触或输出私钥材料。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DefaultAsymmetricPublicKeyService implements AsymmetricPublicKeyService {

    /** 非对称密钥环。 */
    private final AsymmetricKeyRing keyRing;

    /**
     * 创建非对称公钥导出服务。
     *
     * @param keyRing 非对称密钥环
     */
    public DefaultAsymmetricPublicKeyService(AsymmetricKeyRing keyRing) {
        this.keyRing = keyRing;
    }

    @Override
    public ActivePublicKey activePublicKey(String keyName) {
        return keyRing.activePublicKey(keyName);
    }
}
