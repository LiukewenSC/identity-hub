package com.cu.identityhub.admin.pluginconfig;

/**
 * 插件配置字段的显示条件：当控制字段的当前值等于 {@code equals} 时，字段可见。
 *
 * <p>控制字段必须在该字段之前声明，宿主只做通用比较，不解释字段语义。</p>
 *
 * @param key    控制字段的 key
 * @param equals 控制字段的期望值
 * @author kewen
 * @since 2026-12-09
 */
public record PluginConfigCondition(String key, Object equals) {
}
