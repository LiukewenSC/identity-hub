package com.cu.identityhub.host.dictionary.internal;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionService;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.dictionary.DictionaryValueStrategy;
import com.cu.identityhub.host.dictionary.TextCipher;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryPersistenceConfiguration;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;

/**
 * 数据字典自动装配：注册默认加解密、默认值存储策略、定义服务与值服务。
 *
 * <p>宿主声明自定义 {@link TextCipher} 或 {@link DictionaryValueStrategy} Bean 即可替换/接管对应行为；
 * 默认加解密实现委托宿主统一加密服务的 {@code dictionary} 逻辑密钥，密钥缺失或非法时按失败关闭处理。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
@AutoConfiguration(afterName = {
        "org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration",
        "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration",
        "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration",
        "com.cu.identityhub.host.crypto.internal.CryptoAutoConfiguration"
})
@ConditionalOnClass({JdbcClient.class, BaseMapper.class})
@Import(DictionaryPersistenceConfiguration.class)
public class DictionaryAutoConfiguration {

    /**
     * 默认文本加解密实现：委托统一加密服务并固定使用逻辑密钥 {@code dictionary}。
     *
     * @param encryptionService 宿主统一加密服务
     * @return 文本加解密实现
     */
    @Bean
    @ConditionalOnMissingBean(TextCipher.class)
    public TextCipher textCipher(SymmetricEncryptionService encryptionService) {
        return new CryptoTextCipher(encryptionService);
    }

    /**
     * 默认字典值存储策略：读写 dict_value，支持 USER/DEPT/ROLE。
     *
     * @param repository 数据字典仓储
     * @return 默认值存储策略
     */
    @Bean
    @ConditionalOnMissingBean(DefaultDictionaryValueStrategy.class)
    public DefaultDictionaryValueStrategy defaultDictionaryValueStrategy(DictionaryRepository repository) {
        return new DefaultDictionaryValueStrategy(repository);
    }

    /**
     * 数据字典值服务：分发默认与自定义策略并统一执行规则、默认值兜底与加解密。
     *
     * @param repository      数据字典仓储
     * @param defaultStrategy 默认值存储策略
     * @param strategies      容器内全部值存储策略
     * @param textCipher      文本加解密实现
     * @return 数据字典值服务
     */
    @Bean
    @ConditionalOnMissingBean(DictionaryValueService.class)
    public DictionaryValueService dictionaryValueService(DictionaryRepository repository,
                                                         DefaultDictionaryValueStrategy defaultStrategy,
                                                         List<DictionaryValueStrategy> strategies,
                                                         TextCipher textCipher) {
        return new DefaultDictionaryValueService(repository, defaultStrategy, strategies, textCipher);
    }

    /**
     * 数据字典定义服务。
     *
     * @param repository   数据字典仓储
     * @param valueService 数据字典值服务
     * @param textCipher   文本加解密实现
     * @return 数据字典定义服务
     */
    @Bean
    @ConditionalOnMissingBean(DictionaryDefinitionService.class)
    public DictionaryDefinitionService dictionaryDefinitionService(DictionaryRepository repository,
                                                                   DictionaryValueService valueService,
                                                                   TextCipher textCipher) {
        return new DefaultDictionaryDefinitionService(repository, valueService, textCipher);
    }
}
