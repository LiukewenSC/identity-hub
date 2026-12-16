package com.cu.identityhub.admin.authentication.dto;

import com.cu.identityhub.core.json.JsonLongString;
import java.util.Map;

/**
 * 管理面认证源详情：非密钥字段值 + 密钥字段配置状态，不包含原始 attributes。
 *
 * @param iconFileId 自定义图标文件 ID（雪花字符串），未设置时为空；为空时展示插件默认图
 * @author kewen
 * @since 2026-12-07
 */
public record AuthenticationSourceDetailResp(
        String authenticationPluginInstanceId,
        String authenticationPluginId,
        String name,
        String pluginDisplayName,
        String authType,
        boolean pluginAvailable,
        boolean enabled,
        int securityLevel,
        int displayOrder,
        String userFieldMapping,
        @JsonLongString Long iconFileId,
        Map<String, Object> configValues,
        Map<String, Boolean> secretStates) {
}
