package com.cu.identityhub.host.crypto.internal.asymmetric.algorithm;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.common.CryptoTokenFormat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 非对称算法提供者注册表：按算法标识分发公钥块加解密实现，重复或非法标识在启动期拒绝，
 * 未注册标识一律失败关闭，不尝试回退其它实现。
 *
 * <p>只承载非对称公钥块加解密算法；对称认证加密、签名与 KEM 使用独立契约与注册表，
 * 不复用本注册表。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class AsymmetricAlgorithmRegistry {

    /** 算法标识到提供者的不可变映射。 */
    private final Map<String, AsymmetricAlgorithmProvider> providers;

    /**
     * 校验并注册全部非对称算法提供者。
     *
     * @param providerList 容器内的非对称算法提供者列表
     * @throws CryptoException 列表为空、标识非法或重复时抛出
     */
    public AsymmetricAlgorithmRegistry(List<AsymmetricAlgorithmProvider> providerList) {
        if (providerList == null || providerList.isEmpty()) {
            throw new CryptoException(CryptoErrors.CONFIG_INVALID,
                    "no asymmetric crypto algorithm provider is configured");
        }
        Map<String, AsymmetricAlgorithmProvider> registered = new LinkedHashMap<>();
        for (AsymmetricAlgorithmProvider provider : providerList) {
            if (provider == null || !CryptoTokenFormat.isValidToken(provider.algorithmId())) {
                throw new CryptoException(CryptoErrors.CONFIG_INVALID,
                        "invalid asymmetric crypto algorithm provider");
            }
            if (registered.putIfAbsent(provider.algorithmId(), provider) != null) {
                throw new CryptoException(CryptoErrors.CONFIG_INVALID,
                        "duplicate asymmetric crypto algorithm provider");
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
    public AsymmetricAlgorithmProvider require(String algorithmId) {
        AsymmetricAlgorithmProvider provider = algorithmId == null ? null : providers.get(algorithmId);
        if (provider == null) {
            throw new CryptoException(CryptoErrors.ALGORITHM_UNSUPPORTED, "algorithm is not registered");
        }
        return provider;
    }
}
