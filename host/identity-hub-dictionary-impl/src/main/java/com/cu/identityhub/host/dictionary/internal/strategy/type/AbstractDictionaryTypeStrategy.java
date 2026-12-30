package com.cu.identityhub.host.dictionary.internal.strategy.type;

import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryTypeStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.DictionaryMaskResolver;

/**
 * 字典类型策略公共实现：展示加密定义读取时按规则脱敏，回写保护跟随展示加密开关。
 *
 * @author kewen
 * @since 2026-12-31
 */
public abstract class AbstractDictionaryTypeStrategy implements DictionaryTypeStrategy {

    /** 脱敏规则解析组件。 */
    private final DictionaryMaskResolver maskResolver;

    /**
     * 创建类型策略。
     *
     * @param maskResolver 脱敏规则解析组件
     */
    protected AbstractDictionaryTypeStrategy(DictionaryMaskResolver maskResolver) {
        this.maskResolver = maskResolver;
    }

    /**
     * 返回脱敏规则解析组件。
     *
     * @return 脱敏规则解析组件
     */
    protected DictionaryMaskResolver maskResolver() {
        return maskResolver;
    }

    /**
     * 通用读取展示转换：未开启展示加密直接返回明文；开启时解析并校验规则配置后委托解析组件脱敏，
     * 配置缺失或脱敏不可用直接报错，失败关闭不回退明文。
     *
     * @param definition 字典定义
     * @param plainValue 生效明文
     * @return 脱敏后或原样的返回值
     */
    @Override
    public String maskForDisplay(DictionaryDefinitionView definition, String plainValue) {
        if (definition == null || !Boolean.TRUE.equals(definition.displayEncrypted())) {
            return plainValue;
        }
        if (maskResolver == null || definition.maskConfig() == null) {
            throw maskFailed();
        }
        return maskResolver.mask(definition.maskConfig(), plainValue);
    }

    /**
     * 默认回写保护跟随展示加密开关。
     *
     * @param definition 字典定义
     * @return 开启展示加密返回 true
     */
    @Override
    public boolean protectMaskedEcho(DictionaryDefinitionView definition) {
        return definition != null && Boolean.TRUE.equals(definition.displayEncrypted());
    }

    /**
     * 构造展示加密配置错误。
     *
     * @param field 出错字段
     * @param code  错误分类
     * @return 展示配置业务异常
     */
    protected static DictionaryException displayInvalid(String field, String code) {
        return new DictionaryException(DictionaryErrors.DISPLAY_CONFIG_INVALID, field, field + ": " + code);
    }

    /**
     * 构造脱敏失败错误。
     *
     * @return 脱敏失败业务异常
     */
    protected static DictionaryException maskFailed() {
        return new DictionaryException(DictionaryErrors.MASK_FAILED, "maskConfig", "mask operation failed");
    }
}
