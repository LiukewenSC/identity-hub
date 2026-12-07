package com.cu.sso.server.admin.authentication.schema;

/**
 * 单个插件的 schema 加载结果：状态、解析后的 schema 或错误说明。
 *
 * @author kewen
 * @since 2026-12-07
 */
public record PluginConfigSchemaDescriptor(
        PluginConfigSchemaStatus status,
        PluginConfigSchema schema,
        String error) {

    public boolean isAvailable() {
        return status == PluginConfigSchemaStatus.OK && schema != null;
    }
}
