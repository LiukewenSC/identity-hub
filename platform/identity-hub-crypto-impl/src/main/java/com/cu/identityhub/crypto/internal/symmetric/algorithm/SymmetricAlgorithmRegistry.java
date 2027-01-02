package com.cu.identityhub.crypto.internal.symmetric.algorithm;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.common.CryptoTokenFormat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 对称算法提供者注册表：按算法标识分发加解密实现，重复或非法标识在启动期拒绝，
 * 未注册标识一律失败关闭，不尝试回退其它实现。
 *
 * <p>只承载对称认证加密（AEAD）算法；非对称签名、非对称加解密与 KEM 等后续能力
 * 使用独立契约与独立包，不复用本注册表。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class SymmetricAlgorithmRegistry {

    /** 算法标识到提供者的不可变映射。 */
    private final Map<String, SymmetricAlgorithmProvider> providers;

    /**
     * 校验并注册全部对称算法提供者。
     *
     * @param providerList 容器内的算法提供者列表
     * @throws CryptoException 列表为空、标识非法或重复时抛出
     */
    public SymmetricAlgorithmRegistry(List<SymmetricAlgorithmProvider> providerList) {
        if (providerList == null || providerList.isEmpty()) {
            throw new CryptoException(CryptoErrors.CONFIG_INVALID,
                    "no crypto algorithm provider is configured");
        }
        Map<String, SymmetricAlgorithmProvider> registered = new LinkedHashMap<>();
        for (SymmetricAlgorithmProvider provider : providerList) {
            if (provider == null || !CryptoTokenFormat.isValidToken(provider.algorithmId())) {
                throw new CryptoException(CryptoErrors.CONFIG_INVALID, "invalid crypto algorithm provider");
            }
            // 重复标识在启动期直接失败而非后注册者覆盖：双 Bean 误配应尽早暴露，
            // 静默覆盖会让同一算法标识在不同环境指向不同实现、密文互不可解难排查。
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
    public SymmetricAlgorithmProvider require(String algorithmId) {
        // 未注册即失败关闭且不回退默认算法：信封声明的算法解不了就是解不了，
        // 回退会让跨算法密文被错误尝试、错误定位完全偏离真实原因。
        SymmetricAlgorithmProvider provider = algorithmId == null ? null : providers.get(algorithmId);
        if (provider == null) {
            throw new CryptoException(CryptoErrors.ALGORITHM_UNSUPPORTED, "algorithm is not registered");
        }
        return provider;
    }
}
