package com.cu.identityhub.host.dictionary;

/**
 * 字典类型策略 SPI：按字典类型分离是否允许展示加密、展示配置校验、读取展示转换与回写保护开关。
 *
 * <p>策略只依赖字典域视图与值对象，不感知持久化实体、数据库或加解密实现；宿主可声明自定义
 * 策略 Bean 扩展类型专属规则，未注册专属策略的类型使用兜底策略并拒绝展示加密。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface DictionaryTypeStrategy {

    /**
     * 支持的字典类型。
     *
     * @return 字典类型
     */
    String type();

    /**
     * 指定值类型是否允许开启展示加密。
     *
     * @param valueType 值类型
     * @return 允许返回 true
     */
    boolean supportsDisplayEncryption(String valueType);

    /**
     * 校验并规范化该类型的展示加密配置。
     *
     * @param valueType        值类型
     * @param displayEncrypted 是否开启展示加密
     * @param maskConfig       原始脱敏规则配置
     * @return 规范化后的规则配置；未开启返回 null
     */
    DictionaryMaskConfig normalizeDisplayConfig(String valueType, boolean displayEncrypted,
                                                 DictionaryMaskConfig maskConfig);

    /**
     * 读取时把生效明文转换为对外返回值。
     *
     * @param definition 字典定义
     * @param plainValue 生效明文（已保存值存储解密后或默认值）
     * @return 脱敏后或原样的返回值
     */
    String maskForDisplay(DictionaryDefinitionView definition, String plainValue);

    /**
     * 修改回写时是否对该定义启用脱敏回写保护。
     *
     * @param definition 字典定义
     * @return 启用返回 true
     */
    boolean protectMaskedEcho(DictionaryDefinitionView definition);
}
