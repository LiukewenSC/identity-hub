package com.cu.sso.server.admin.authentication.schema;

import java.util.List;

/**
 * 插件声明的配置 schema。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record PluginConfigSchema(
        int schemaVersion,
        String pluginId,
        String title,
        String description,
        List<PluginConfigField> fields) {

    public PluginConfigSchema {
        fields = fields == null ? List.of() : List.copyOf(fields);
    }
}
