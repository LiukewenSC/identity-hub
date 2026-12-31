package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.host.crypto.HybridEncryptionService;
import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.crypto.internal.asymmetric.AsymmetricKeyProperties;
import com.cu.identityhub.host.crypto.internal.asymmetric.AsymmetricKeyRing;
import com.cu.identityhub.host.crypto.internal.asymmetric.DefaultAsymmetricEncryptionService;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.rsa.RsaOaepSha256Algorithm;
import com.cu.identityhub.host.crypto.internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm;
import com.cu.identityhub.host.crypto.internal.hybrid.DefaultHybridEncryptionService;
import com.cu.identityhub.host.crypto.internal.hybrid.HybridKeyProperties;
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
 * 统一加密域自动装配：注册默认对称/非对称/混合算法提供者与对应文本加解密服务。
 *
 * <p>仅通过自动配置导入装配，不扫描包；宿主可声明自定义 {@link SymmetricEncryptionService}、
 * {@link AsymmetricEncryptionService} 或 {@link HybridEncryptionService} 完全替换默认服务，
 * 也可额外注册 {@link SymmetricAlgorithmProvider} 或 {@link AsymmetricAlgorithmProvider}
 * 扩展新算法标识。对称与非对称服务、密钥环、信封相互隔离，仅共享 api 契约与纯格式工具；
 * 混合服务作为独立编排层复用非对称密钥环/注册表与对称算法注册表。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
@AutoConfiguration
@EnableConfigurationProperties({SymmetricKeyProperties.class, AsymmetricKeyProperties.class,
        HybridKeyProperties.class})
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
     * 注册共享对称算法注册表：供默认对称服务与混合服务按算法标识分发同一组 provider。
     *
     * @param providers 容器内全部对称算法提供者
     * @return 对称算法注册表
     */
    @Bean
    @ConditionalOnMissingBean(SymmetricAlgorithmRegistry.class)
    public SymmetricAlgorithmRegistry symmetricAlgorithmRegistry(List<SymmetricAlgorithmProvider> providers) {
        return new SymmetricAlgorithmRegistry(providers);
    }

    /**
     * 注册默认对称文本加解密服务：构建对称密钥环并校验 required 密钥。
     *
     * @param properties 对称密钥环配置属性
     * @param registry   共享对称算法注册表
     * @return 对称文本加解密服务
     */
    @Bean
    @ConditionalOnMissingBean(SymmetricEncryptionService.class)
    public SymmetricEncryptionService symmetricEncryptionService(
            SymmetricKeyProperties properties,
            SymmetricAlgorithmRegistry registry) {
        SymmetricKeyRing keyRing = new SymmetricKeyRing(properties, registry);
        return new DefaultSymmetricEncryptionService(keyRing, registry);
    }

    /**
     * 注册 RSA-OAEP-SHA256 非对称算法提供者。
     *
     * @return RSA-OAEP-SHA256 算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(RsaOaepSha256Algorithm.class)
    public RsaOaepSha256Algorithm rsaOaepSha256Algorithm() {
        return new RsaOaepSha256Algorithm();
    }

    /**
     * 注册国密 SM2 非对称算法提供者。
     *
     * @return SM2 算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(Sm2EncryptionAlgorithm.class)
    public Sm2EncryptionAlgorithm sm2EncryptionAlgorithm() {
        return new Sm2EncryptionAlgorithm();
    }

    /**
     * 注册共享非对称算法注册表：供默认非对称服务与混合服务按算法标识分发同一组 provider。
     *
     * @param providers 容器内全部非对称算法提供者
     * @return 非对称算法注册表
     */
    @Bean
    @ConditionalOnMissingBean(AsymmetricAlgorithmRegistry.class)
    public AsymmetricAlgorithmRegistry asymmetricAlgorithmRegistry(
            List<AsymmetricAlgorithmProvider> providers) {
        return new AsymmetricAlgorithmRegistry(providers);
    }

    /**
     * 注册共享非对称密钥环：供默认非对称服务与混合服务共用同一解析缓存与 required 启动校验。
     *
     * @param properties 非对称密钥环配置属性
     * @param registry   共享非对称算法注册表
     * @return 非对称密钥环
     */
    @Bean
    @ConditionalOnMissingBean(AsymmetricKeyRing.class)
    public AsymmetricKeyRing asymmetricKeyRing(AsymmetricKeyProperties properties,
                                              AsymmetricAlgorithmRegistry registry) {
        return new AsymmetricKeyRing(properties, registry);
    }

    /**
     * 注册默认非对称文本加解密服务：复用共享非对称密钥环与算法注册表。
     *
     * @param keyRing  共享非对称密钥环
     * @param registry 共享非对称算法注册表
     * @return 非对称文本加解密服务
     */
    @Bean
    @ConditionalOnMissingBean(AsymmetricEncryptionService.class)
    public AsymmetricEncryptionService asymmetricEncryptionService(
            AsymmetricKeyRing keyRing,
            AsymmetricAlgorithmRegistry registry) {
        return new DefaultAsymmetricEncryptionService(keyRing, registry);
    }

    /**
     * 注册默认混合文本加解密服务：复用共享非对称密钥环/注册表与对称算法注册表，并校验混合配置。
     *
     * @param properties    混合内容算法配置属性
     * @param keyRing       共享非对称密钥环
     * @param asymRegistry  共享非对称算法注册表
     * @param symRegistry   共享对称算法注册表
     * @return 混合文本加解密服务
     */
    @Bean
    @ConditionalOnMissingBean(HybridEncryptionService.class)
    public HybridEncryptionService hybridEncryptionService(
            HybridKeyProperties properties,
            AsymmetricKeyRing keyRing,
            AsymmetricAlgorithmRegistry asymRegistry,
            SymmetricAlgorithmRegistry symRegistry) {
        return new DefaultHybridEncryptionService(properties, keyRing, asymRegistry, symRegistry);
    }
}
