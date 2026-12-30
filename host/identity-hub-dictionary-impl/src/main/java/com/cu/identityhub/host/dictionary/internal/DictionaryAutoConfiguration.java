package com.cu.identityhub.host.dictionary.internal;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.host.dictionary.DictionaryDefinitionService;
import com.cu.identityhub.host.dictionary.DictionaryMaskStrategy;
import com.cu.identityhub.host.dictionary.DictionaryTypeStrategy;
import com.cu.identityhub.host.dictionary.DictionaryValueService;
import com.cu.identityhub.host.dictionary.DictionaryValueStrategy;
import com.cu.identityhub.host.dictionary.TextCipher;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryPersistenceConfiguration;
import com.cu.identityhub.host.dictionary.internal.repository.DictionaryRepository;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryTypeResolver;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.CustomMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.EmailMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.IdCardMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.NameMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.mask.PhoneMaskStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.type.DepartmentDictionaryTypeStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.type.RoleDictionaryTypeStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.type.UserDictionaryTypeStrategy;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;

/**
 * 数据字典自动装配：注册默认加解密、默认值存储策略、内置脱敏规则策略、类型策略、解析组件与两个字典服务。
 *
 * <p>宿主声明自定义 {@link TextCipher} 或 {@link DictionaryValueStrategy} Bean 即可替换/接管对应行为；
 * 声明自定义 {@link DictionaryMaskStrategy} 或 {@link DictionaryTypeStrategy} Bean 可按优先级扩展脱敏规则或
 * 类型专属展示规则。默认加解密实现委托宿主统一加密服务的 {@code dictionary} 逻辑密钥，密钥缺失或非法时按失败关闭处理。</p>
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
     * PHONE 脱敏规则策略。
     *
     * @return PHONE 规则策略
     */
    @Bean
    public DictionaryMaskStrategy phoneMaskStrategy() {
        return new PhoneMaskStrategy();
    }

    /**
     * EMAIL 脱敏规则策略。
     *
     * @return EMAIL 规则策略
     */
    @Bean
    public DictionaryMaskStrategy emailMaskStrategy() {
        return new EmailMaskStrategy();
    }

    /**
     * NAME 脱敏规则策略。
     *
     * @return NAME 规则策略
     */
    @Bean
    public DictionaryMaskStrategy nameMaskStrategy() {
        return new NameMaskStrategy();
    }

    /**
     * ID_CARD 脱敏规则策略。
     *
     * @return ID_CARD 规则策略
     */
    @Bean
    public DictionaryMaskStrategy idCardMaskStrategy() {
        return new IdCardMaskStrategy();
    }

    /**
     * CUSTOM 脱敏规则策略。
     *
     * @return CUSTOM 规则策略
     */
    @Bean
    public DictionaryMaskStrategy customMaskStrategy() {
        return new CustomMaskStrategy();
    }

    /**
     * 展示脱敏规则解析组件：收集容器内所有规则策略。
     *
     * @param strategies 规则策略列表
     * @return 规则解析组件
     */
    @Bean
    @ConditionalOnMissingBean(DictionaryMaskResolver.class)
    public DictionaryMaskResolver dictionaryMaskResolver(List<DictionaryMaskStrategy> strategies) {
        return new DictionaryMaskResolver(strategies);
    }

    /**
     * USER 字典类型策略：仅 TEXT/NUMBER 允许展示加密。
     *
     * @param maskResolver 脱敏规则解析组件
     * @return USER 类型策略
     */
    @Bean
    public DictionaryTypeStrategy userDictionaryTypeStrategy(DictionaryMaskResolver maskResolver) {
        return new UserDictionaryTypeStrategy(maskResolver);
    }

    /**
     * DEPT 字典类型策略：不支持展示加密。
     *
     * @param maskResolver 脱敏规则解析组件
     * @return DEPT 类型策略
     */
    @Bean
    public DictionaryTypeStrategy departmentDictionaryTypeStrategy(DictionaryMaskResolver maskResolver) {
        return new DepartmentDictionaryTypeStrategy(maskResolver);
    }

    /**
     * ROLE 字典类型策略：不支持展示加密。
     *
     * @param maskResolver 脱敏规则解析组件
     * @return ROLE 类型策略
     */
    @Bean
    public DictionaryTypeStrategy roleDictionaryTypeStrategy(DictionaryMaskResolver maskResolver) {
        return new RoleDictionaryTypeStrategy(maskResolver);
    }

    /**
     * 字典类型展示策略解析组件：收集自定义与内置类型策略并提供兜底策略。
     *
     * @param strategies   类型策略列表
     * @param maskResolver 脱敏规则解析组件
     * @return 类型策略解析组件
     */
    @Bean
    @ConditionalOnMissingBean(DictionaryTypeResolver.class)
    public DictionaryTypeResolver dictionaryTypeResolver(List<DictionaryTypeStrategy> strategies,
                                                        DictionaryMaskResolver maskResolver) {
        return new DictionaryTypeResolver(strategies, maskResolver);
    }

    /**
     * 数据字典值服务：分发默认与自定义存储策略并统一执行规则、默认值兜底、加解密与展示脱敏。
     *
     * @param repository      数据字典仓储
     * @param defaultStrategy 默认值存储策略
     * @param strategies      容器内全部值存储策略
     * @param textCipher      文本加解密实现
     * @param typeResolver    字典类型展示策略解析组件
     * @return 数据字典值服务
     */
    @Bean
    @ConditionalOnMissingBean(DictionaryValueService.class)
    public DictionaryValueService dictionaryValueService(DictionaryRepository repository,
                                                         DefaultDictionaryValueStrategy defaultStrategy,
                                                         List<DictionaryValueStrategy> strategies,
                                                         TextCipher textCipher,
                                                         DictionaryTypeResolver typeResolver) {
        return new DefaultDictionaryValueService(repository, defaultStrategy, strategies, textCipher, typeResolver);
    }

    /**
     * 数据字典定义服务。
     *
     * @param repository   数据字典仓储
     * @param valueService 数据字典值服务
     * @param textCipher   文本加解密实现
     * @param typeResolver 字典类型展示策略解析组件
     * @return 数据字典定义服务
     */
    @Bean
    @ConditionalOnMissingBean(DictionaryDefinitionService.class)
    public DictionaryDefinitionService dictionaryDefinitionService(DictionaryRepository repository,
                                                                   DictionaryValueService valueService,
                                                                   TextCipher textCipher,
                                                                   DictionaryTypeResolver typeResolver) {
        return new DefaultDictionaryDefinitionService(repository, valueService, textCipher, typeResolver);
    }
}
