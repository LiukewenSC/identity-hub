package com.cu.identityhub.host.crypto.internal.signature.algorithm;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.common.CryptoTokenFormat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 签名算法提供者注册表：按算法标识分发签名/验签实现，重复或非法标识在启动期拒绝，
 * 未注册标识一律失败关闭，不尝试回退其它实现。
 *
 * <p>只承载非对称签名算法；对称/非对称/混合加解密与 KEM 使用各自独立注册表，不复用本注册表。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class SignatureAlgorithmRegistry {

    /** 算法标识到提供者的不可变映射。 */
    private final Map<String, SignatureAlgorithmProvider> providers;

    /**
     * 校验并注册全部签名算法提供者。
     *
     * @param providerList 容器内的签名算法提供者列表
     * @throws CryptoException 列表为空、标识非法或重复时抛出
     */
    public SignatureAlgorithmRegistry(List<SignatureAlgorithmProvider> providerList) {
        if (providerList == null || providerList.isEmpty()) {
            throw new CryptoException(CryptoErrors.CONFIG_INVALID,
                    "no signature algorithm provider is configured");
        }
        Map<String, SignatureAlgorithmProvider> registered = new LinkedHashMap<>();
        for (SignatureAlgorithmProvider provider : providerList) {
            if (provider == null || !CryptoTokenFormat.isValidToken(provider.algorithmId())) {
                throw new CryptoException(CryptoErrors.CONFIG_INVALID,
                        "invalid signature algorithm provider");
            }
            if (registered.putIfAbsent(provider.algorithmId(), provider) != null) {
                throw new CryptoException(CryptoErrors.CONFIG_INVALID,
                        "duplicate signature algorithm provider");
            }
        }
        this.providers = Map.copyOf(registered);
    }

    /**
     * 按算法标识查找提供者。
     *
     * @param algorithmId 算法标识
     * @return 对应算法提供者
     * @throws CryptoException 标识为空或未注册时抛出
     */
    public SignatureAlgorithmProvider require(String algorithmId) {
        SignatureAlgorithmProvider provider = algorithmId == null ? null : providers.get(algorithmId);
        if (provider == null) {
            throw new CryptoException(CryptoErrors.ALGORITHM_UNSUPPORTED, "algorithm is not registered");
        }
        return provider;
    }
}
