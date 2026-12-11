package com.cu.identityhub.admin.pluginconfig;

import java.util.List;

/**
 * 插件私有配置字段的描述。宿主只按类型渲染和校验，不解释协议语义。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record PluginConfigField(
        String key,
        String label,
        String type,
        boolean required,
        boolean secret,
        Object defaultValue,
        String placeholder,
        String help,
        List<PluginConfigOption> options,
        Double min,
        Double max,
        Integer minLength,
        Integer maxLength,
        String pattern,
        String itemPlaceholder,
        PluginConfigCondition visibleWhen) {

    public PluginConfigField {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
