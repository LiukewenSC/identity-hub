package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 算法提供者注册表：按算法标识分发加解密实现，重复或非法标识在启动期拒绝，
 * 未注册标识一律失败关闭，不尝试回退其它实现。
 *
 * @author kewen
 * @since 2026-12-30
 */
final class CryptoAlgorithmRegistry {

    /** 算法标识到提供者的不可变映射。 */
    private final Map<String, CryptoAlgorithmProvider> providers;

    /**
     * 校验并注册全部算法提供者。
     *
     * @param providerList 容器内的算法提供者列表
     * @throws CryptoException 列表为空、标识非法或重复时抛出
     */
    CryptoAlgorithmRegistry(List<CryptoAlgorithmProvider> providerList) {
        if (providerList == null || providerList.isEmpty()) {
            throw new CryptoException(CryptoErrors.CONFIG_INVALID, "no crypto algorithm provider is configured");
        }
        Map<String, CryptoAlgorithmProvider> registered = new LinkedHashMap<>();
        for (CryptoAlgorithmProvider provider : providerList) {
            if (provider == null || !EnvelopeCodec.isValidToken(provider.algorithmId())) {
                throw new CryptoException(CryptoErrors.CONFIG_INVALID, "invalid crypto algorithm provider");
            }
            if (registered.putIfAbsent(provider.algorithmId(), provider) != null) {
                throw new CryptoException(CryptoErrors.CONFIG_INVALID, "duplicate crypto algorithm provider");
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
    CryptoAlgorithmProvider require(String algorithmId) {
        CryptoAlgorithmProvider provider = algorithmId == null ? null : providers.get(algorithmId);
        if (provider == null) {
            throw new CryptoException(CryptoErrors.ALGORITHM_UNSUPPORTED, "algorithm is not registered");
        }
        return provider;
    }
}
