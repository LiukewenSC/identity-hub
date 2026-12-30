package com.cu.identityhub.host.dictionary.internal.repository;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.cu.identityhub.host.dictionary.internal.DictionaryMaskConfigCodec;
import com.cu.identityhub.host.dictionary.internal.DictionaryOptionCodec;
import com.cu.identityhub.host.dictionary.internal.mapper.DictDefineMapper;
import com.cu.identityhub.host.dictionary.internal.mapper.DictValueMapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * 数据字典持久化装配：Mapper 扫描、选项编解码与仓储实现集中在本包。
 *
 * @author kewen
 * @since 2026-12-30
 */
@Configuration(proxyBeanMethods = false)
@MapperScan("com.cu.identityhub.host.dictionary.internal.mapper")
public class DictionaryPersistenceConfiguration {

    /**
     * 创建 LIST 选项 JSON 编解码器。
     *
     * @param objectMapper 宿主共享 JSON 处理器
     * @return 选项编解码器
     */
    @Bean
    public DictionaryOptionCodec dictionaryOptionCodec(ObjectMapper objectMapper) {
        return new DictionaryOptionCodec(objectMapper);
    }

    /**
     * 创建展示脱敏规则 JSON 编解码器。
     *
     * @param objectMapper 宿主共享 JSON 处理器
     * @return 规则配置编解码器
     */
    @Bean
    public DictionaryMaskConfigCodec dictionaryMaskConfigCodec(ObjectMapper objectMapper) {
        return new DictionaryMaskConfigCodec(objectMapper);
    }

    /**
     * 创建数据字典仓储。
     *
     * @param defineMapper        定义 Mapper
     * @param valueMapper         值 Mapper
     * @param optionCodec         选项编解码器
     * @param maskConfigCodec     展示脱敏规则编解码器
     * @param identifierGenerator 宿主共享雪花主键生成器
     * @return 数据字典仓储
     */
    @Bean
    public DictionaryRepository dictionaryRepository(DictDefineMapper defineMapper,
                                                     DictValueMapper valueMapper,
                                                     DictionaryOptionCodec optionCodec,
                                                     DictionaryMaskConfigCodec maskConfigCodec,
                                                     IdentifierGenerator identifierGenerator) {
        return new MybatisDictionaryRepository(defineMapper, valueMapper, optionCodec,
                maskConfigCodec, identifierGenerator);
    }
}
