package com.cu.identityhub.host.dictionary;

/**
 * 展示脱敏规则策略 SPI：按规则类型校验配置并把原始字符串转换为脱敏字符串。
 *
 * <p>策略只处理字符串与配置，不感知字典存储、默认值或加解密实现；宿主声明自定义策略 Bean
 * 即可扩展规则类型，未注册规则类型在定义校验与读取展示时失败关闭。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface DictionaryMaskStrategy {

    /**
     * 支持的规则类型，大写约定。
     *
     * @return 规则类型
     */
    String type();

    /**
     * 校验并规范化规则配置；调用方已保证类型非空且匹配本策略。
     *
     * @param config 规则配置
     * @return 规范化后的规则配置
     */
    DictionaryMaskConfig normalize(DictionaryMaskConfig config);

    /**
     * 把原始明文转换为脱敏字符串。
     *
     * @param config 已规范化的规则配置
     * @param value  原始明文
     * @return 脱敏字符串；入参为 null 时返回 null
     */
    String mask(DictionaryMaskConfig config, String value);
}
