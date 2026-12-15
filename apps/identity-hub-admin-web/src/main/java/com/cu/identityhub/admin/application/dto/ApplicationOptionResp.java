package com.cu.identityhub.admin.application.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 选择器应用选项（最小投影）：仅含实例业务标识、名称与权限系统绑定引用，不含插件配置。
 *
 * @param applicationPluginInstanceId 应用实例业务标识
 * @param name                        实例名称
 * @param systemId                    绑定的权限系统 ID，未绑定时为空
 * @author kewen
 * @since 2026-12-15
 */
public record ApplicationOptionResp(
        String applicationPluginInstanceId,
        String name,
        @JsonLongString Long systemId) {
}
