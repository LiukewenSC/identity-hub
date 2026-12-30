package com.cu.identityhub.host.crypto.internal;

import com.cu.identityhub.host.crypto.EncryptionService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 统一加密域自动装配：注册默认 AES-256-GCM 算法提供者与文本加解密服务。
 *
 * <p>仅通过自动配置导入装配，不扫描包；宿主可声明自定义 {@link EncryptionService}
 * 完全替换默认服务，也可额外注册 {@link CryptoAlgorithmProvider} 扩展算法标识。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
@AutoConfiguration
@EnableConfigurationProperties(CryptoKeyProperties.class)
public class CryptoAutoConfiguration {

    /**
     * 注册默认 AES-256-GCM 算法提供者。
     *
     * @return 默认算法提供者
     */
    @Bean
    @ConditionalOnMissingBean(AesGcmAlgorithm.class)
    public CryptoAlgorithmProvider aesGcmAlgorithm() {
        return new AesGcmAlgorithm();
    }

    /**
     * 注册默认文本加解密服务：构建算法注册表与密钥环并校验 required 密钥。
     *
     * @param properties 密钥环配置属性
     * @param providers  容器内全部算法提供者
     * @return 文本加解密服务
     */
    @Bean
    @ConditionalOnMissingBean(EncryptionService.class)
    public EncryptionService encryptionService(CryptoKeyProperties properties,
                                               List<CryptoAlgorithmProvider> providers) {
        CryptoAlgorithmRegistry registry = new CryptoAlgorithmRegistry(providers);
        CryptoKeyRing keyRing = new CryptoKeyRing(properties, registry);
        return new DefaultEncryptionService(keyRing, registry);
    }
}
