package com.cu.identityhub.kernel.login.api.dto;

/**
 * 认证源列表项：list_first_authns 返回给前端渲染认证方式选择。
 *
 * @param name                            认证源展示名称
 * @param authenticationPluginInstanceId  认证源业务标识
 * @param authenticationPluginId          认证插件 ID
 * @param authType                        交互类型字符串：INLINE 或 REDIRECT
 * @param securityLevel                   认证源安全等级
 * @param enabled                         是否启用
 * @param autoLogin                       是否自动登录；当前列表接口固定返回 false
 * @author kewen
 * @since 2026-09-25
 */
public record AuthInfoResp(
        String name,
        String authenticationPluginInstanceId,
        String authenticationPluginId,
        String authType,
        int securityLevel,
        boolean enabled,
        boolean autoLogin) {
}
