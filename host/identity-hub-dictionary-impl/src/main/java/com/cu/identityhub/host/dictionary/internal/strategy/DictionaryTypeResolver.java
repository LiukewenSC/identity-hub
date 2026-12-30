package com.cu.identityhub.host.dictionary.internal.strategy;

import com.cu.identityhub.host.dictionary.DictionaryDefinitionView;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryTypeStrategy;
import com.cu.identityhub.host.dictionary.internal.strategy.type.DefaultDictionaryTypeStrategy;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 字典类型展示策略解析组件：按优先级匹配类型策略，未注册专属策略的类型使用兜底策略失败关闭展示加密。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DictionaryTypeResolver {

    /** 按优先级排序的类型策略，高优先级在前。 */
    private final List<DictionaryTypeStrategy> strategies;

    /** 未注册类型的兜底策略。 */
    private final DictionaryTypeStrategy defaultStrategy;

    /**
     * 创建类型策略解析组件。
     *
     * @param strategies   容器内类型策略
     * @param maskResolver 脱敏规则解析组件
     */
    public DictionaryTypeResolver(List<DictionaryTypeStrategy> strategies, DictionaryMaskResolver maskResolver) {
        List<DictionaryTypeStrategy> collected = new ArrayList<>();
        if (strategies != null) {
            for (DictionaryTypeStrategy strategy : strategies) {
                if (strategy != null) {
                    collected.add(strategy);
                }
            }
        }
        AnnotationAwareOrderComparator.sort(collected);
        this.strategies = Collections.unmodifiableList(collected);
        this.defaultStrategy = new DefaultDictionaryTypeStrategy(maskResolver);
    }

    /**
     * 解析字典类型对应策略；类型为空或未注册时返回兜底策略。
     *
     * @param type 字典类型
     * @return 类型策略
     */
    public DictionaryTypeStrategy resolve(String type) {
        if (type != null) {
            for (DictionaryTypeStrategy strategy : strategies) {
                if (type.equals(strategy.type())) {
                    return strategy;
                }
            }
        }
        return defaultStrategy;
    }

    /**
     * 校验并规范化展示加密配置。
     *
     * @param type             字典类型
     * @param valueType        值类型
     * @param displayEncrypted 是否开启展示加密
     * @param maskConfig       原始规则配置
     * @return 规范化后的配置；未开启返回 null
     */
    public DictionaryMaskConfig normalizeDisplayConfig(String type, String valueType,
                                                       boolean displayEncrypted,
                                                       DictionaryMaskConfig maskConfig) {
        return resolve(type).normalizeDisplayConfig(valueType, displayEncrypted, maskConfig);
    }

    /**
     * 将生效明文按定义所属类型策略转换为展示值。
     *
     * @param definition 字典定义
     * @param plainValue 生效明文
     * @return 展示值（脱敏后或原样）
     */
    public String maskForDisplay(DictionaryDefinitionView definition, String plainValue) {
        return resolve(definition == null ? null : definition.type()).maskForDisplay(definition, plainValue);
    }

    /**
     * 修改回写时是否对该定义启用脱敏回写保护。
     *
     * @param definition 字典定义
     * @return 启用返回 true
     */
    public boolean protectMaskedEcho(DictionaryDefinitionView definition) {
        return resolve(definition == null ? null : definition.type()).protectMaskedEcho(definition);
    }
}
