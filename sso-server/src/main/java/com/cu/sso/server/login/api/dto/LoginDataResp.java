package com.cu.sso.server.login.api.dto;

/**
 * 前端登录数据响应：只暴露默认应用信息，不暴露 client_id。
 *
 * @param applicationPluginInstanceId 默认应用实例标识，未配置应用时为 null
 * @param applicationName             默认应用展示名称，未配置应用时为 null
 * @author kewen
 * @since 2026-09-25
 */
public record LoginDataResp(String applicationPluginInstanceId, String applicationName) {
}
