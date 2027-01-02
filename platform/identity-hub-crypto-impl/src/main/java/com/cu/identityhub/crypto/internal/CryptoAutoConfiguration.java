package com.cu.identityhub.crypto.internal;

import com.cu.identityhub.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.crypto.AsymmetricPublicKeyService;
import com.cu.identityhub.crypto.HybridEncryptionService;
import com.cu.identityhub.crypto.SignatureService;
import com.cu.identityhub.crypto.SymmetricEncryptionService;
import com.cu.identityhub.crypto.internal.asymmetric.AsymmetricKeyProperties;
import com.cu.identityhub.crypto.internal.asymmetric.AsymmetricKeyRing;
import com.cu.identityhub.crypto.internal.asymmetric.DefaultAsymmetricEncryptionService;
import com.cu.identityhub.crypto.internal.asymmetric.DefaultAsymmetricPublicKeyService;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.rsa.RsaOaepSha256Algorithm;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm;
import com.cu.identityhub.crypto.internal.hybrid.DefaultHybridEncryptionService;
import com.cu.identityhub.crypto.internal.hybrid.HybridKeyProperties;
import com.cu.identityhub.crypto.internal.signature.DefaultSignatureService;
import com.cu.identityhub.crypto.internal.signature.SignatureKeyProperties;
import com.cu.identityhub.crypto.internal.signature.SignatureKeyRing;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureAlgorithmProvider;
import com.cu.identityhub.crypto.internal.signature.algorithm.SignatureAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.signature.algorithm.rsa.RsaPssSha256SignatureAlgorithm;
import com.cu.identityhub.crypto.internal.signature.algorithm.sm2.Sm2Sm3SignatureAlgorithm;
import com.cu.identityhub.crypto.internal.symmetric.DefaultSymmetricEncryptionService;
import com.cu.identityhub.crypto.internal.symmetric.SymmetricKeyProperties;
import com.cu.identityhub.crypto.internal.symmetric.SymmetricKeyRing;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.aes.Aes128GcmAlgorithm;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.aes.AesGcmAlgorithm;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.chacha.ChaCha20Poly1305Algorithm;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.sm4.Sm4GcmAlgorithm;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 统一加密域自动装配：注册默认对称/非对称/签名/混合算法提供者与对应文本加解密、签名验签服务。
 *
 * <p>仅通过自动配置导入装配，不扫描包；宿主可声明自定义 {@link SymmetricEncryptionService}、
 * {@link AsymmetricEncryptionService}、{@link SignatureService} 或 {@link HybridEncryptionService}
 * 完全替换默认服务，也可额外注册 {@link SymmetricAlgorithmProvider}、
 * {@link AsymmetricAlgorithmProvider} 或 {@link SignatureAlgorithmProvider} 扩展新算法标识。
 * 对称、非对称、签名服务及各自密钥环、信封相互隔离，仅共享 api 契约与纯格式工具；
 * 混合服务作为独立编排层复用非对称密钥环/注册表与对称算法注册表。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
@AutoConfiguration
@EnableConfigurationProperties({SymmetricKeyProperties.class, AsymmetricKeyProperties.class,
        SignatureKeyProperties.class, HybridKeyProperties.class})
public class CryptoAutoConfiguration {

    // 【对称子域】装配顺序为 提供者 → 注册表 → 密钥环+服务：后者需前者先就位，
    // 且对称密钥环在构造时即校验 required 密钥，装配失败应表现为启动失败而非首次加密才报错。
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

    // 【非对称子域】密钥环与注册表单独成 Bean 供混合服务复用，避免混合层再解析一遍密钥材料或另建一套缓存。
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
     * 注册默认非对称公钥导出服务：复用共享非对称密钥环只读导出 active 公钥。
     *
     * @param keyRing 共享非对称密钥环
     * @return 非对称公钥导出服务
     */
    @Bean
    @ConditionalOnMissingBean(AsymmetricPublicKeyService.class)
    public AsymmetricPublicKeyService asymmetricPublicKeyService(AsymmetricKeyRing keyRing) {
        return new DefaultAsymmetricPublicKeyService(keyRing);
    }

    // 【签名子域】独立密钥环与独立注册表：与加解密密钥互不混用，同一密钥对不得既签名又加解密（见统一加密服务文档约束）。
    /**
     * 注册 RSA-PSS-SHA256 签名算法提供者。
     *
     * @return RSA-PSS-SHA256 算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(RsaPssSha256SignatureAlgorithm.class)
    public RsaPssSha256SignatureAlgorithm rsaPssSha256SignatureAlgorithm() {
        return new RsaPssSha256SignatureAlgorithm();
    }

    /**
     * 注册国密 SM2-SM3 签名算法提供者。
     *
     * @return SM2-SM3 算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(Sm2Sm3SignatureAlgorithm.class)
    public Sm2Sm3SignatureAlgorithm sm2Sm3SignatureAlgorithm() {
        return new Sm2Sm3SignatureAlgorithm();
    }

    /**
     * 注册签名算法注册表：按算法标识分发全部签名算法提供者。
     *
     * @param providers 容器内全部签名算法提供者
     * @return 签名算法注册表
     */
    @Bean
    @ConditionalOnMissingBean(SignatureAlgorithmRegistry.class)
    public SignatureAlgorithmRegistry signatureAlgorithmRegistry(List<SignatureAlgorithmProvider> providers) {
        return new SignatureAlgorithmRegistry(providers);
    }

    /**
     * 注册签名密钥环：校验配置结构、required 启动材料与支持纯验签公钥。
     *
     * @param properties 签名密钥配置属性
     * @param registry   签名算法注册表
     * @return 签名密钥环
     */
    @Bean
    @ConditionalOnMissingBean(SignatureKeyRing.class)
    public SignatureKeyRing signatureKeyRing(SignatureKeyProperties properties,
                                             SignatureAlgorithmRegistry registry) {
        return new SignatureKeyRing(properties, registry);
    }

    /**
     * 注册默认非对称文本签名服务：复用独立签名密钥环与签名算法注册表。
     *
     * @param keyRing  签名密钥环
     * @param registry 签名算法注册表
     * @return 非对称文本签名服务
     */
    @Bean
    @ConditionalOnMissingBean(SignatureService.class)
    public SignatureService signatureService(SignatureKeyRing keyRing,
                                            SignatureAlgorithmRegistry registry) {
        return new DefaultSignatureService(keyRing, registry);
    }

    // 【混合子域】只做编排层：不新建密钥环/密钥类型，DEK 封装复用上方共享非对称密钥环，
    // 内容加密复用共享对称注册表，混合配置只保存 keyName→内容算法且不含任何密钥材料。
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
