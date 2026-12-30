package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.crypto.internal.symmetric.DefaultSymmetricEncryptionService;
import com.cu.identityhub.host.crypto.internal.symmetric.SymmetricKeyProperties;
import com.cu.identityhub.host.crypto.internal.symmetric.SymmetricKeyRing;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes.Aes128GcmAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.aes.AesGcmAlgorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.chacha.ChaCha20Poly1305Algorithm;
import com.cu.identityhub.host.crypto.internal.symmetric.algorithm.sm4.Sm4GcmAlgorithm;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 统一加密域自动装配：注册默认对称算法提供者与对称文本加解密服务。
 *
 * <p>仅通过自动配置导入装配，不扫描包；宿主可声明自定义 {@link SymmetricEncryptionService}
 * 完全替换默认服务，也可额外注册 {@link SymmetricAlgorithmProvider} 扩展对称算法标识。
 * 非对称能力后续在独立契约与 {@code internal.asymmetric} 包中扩展，不复用本类注册的对称 Bean。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
@AutoConfiguration
@EnableConfigurationProperties(SymmetricKeyProperties.class)
public class CryptoAutoConfiguration {

    /**
     * 注册默认 AES-256-GCM 算法提供者。
     *
     * @return 默认对称算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(AesGcmAlgorithm.class)
    public AesGcmAlgorithm aesGcmAlgorithm() {
        return new AesGcmAlgorithm();
    }

    /**
     * 注册 AES-128-GCM 算法提供者。
     *
     * @return AES-128-GCM 算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(Aes128GcmAlgorithm.class)
    public Aes128GcmAlgorithm aes128GcmAlgorithm() {
        return new Aes128GcmAlgorithm();
    }

    /**
     * 注册国密 SM4-GCM 算法提供者。
     *
     * @return SM4-GCM 算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(Sm4GcmAlgorithm.class)
    public Sm4GcmAlgorithm sm4GcmAlgorithm() {
        return new Sm4GcmAlgorithm();
    }

    /**
     * 注册 ChaCha20-Poly1305 算法提供者。
     *
     * @return ChaCha20-Poly1305 算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(ChaCha20Poly1305Algorithm.class)
    public ChaCha20Poly1305Algorithm chaCha20Poly1305Algorithm() {
        return new ChaCha20Poly1305Algorithm();
    }

    /**
     * 注册默认对称文本加解密服务：构建对称算法注册表与对称密钥环并校验 required 密钥。
     *
     * @param properties 对称密钥环配置属性
     * @param providers  容器内全部对称算法提供者
     * @return 对称文本加解密服务
     */
    @Bean
    @ConditionalOnMissingBean(SymmetricEncryptionService.class)
    public SymmetricEncryptionService symmetricEncryptionService(
            SymmetricKeyProperties properties,
            List<SymmetricAlgorithmProvider> providers) {
        SymmetricAlgorithmRegistry registry = new SymmetricAlgorithmRegistry(providers);
        SymmetricKeyRing keyRing = new SymmetricKeyRing(properties, registry);
        return new DefaultSymmetricEncryptionService(keyRing, registry);
    }
}
