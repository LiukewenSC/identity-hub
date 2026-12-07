package com.cu.sso.server.controller.dto;

/**
 * 前端登录数据响应：只暴露宿主拥有的默认应用信息，不暴露协议侧 client_id。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginDataResponse {

    /** 默认应用实例标识；未配置默认应用时为 null。 */
    private String applicationPluginInstanceId;

    /** 默认应用展示名称；未配置默认应用时为 null。 */
    private String applicationName;

    public LoginDataResponse() {
    }

    public LoginDataResponse(String applicationPluginInstanceId, String applicationName) {
        this.applicationPluginInstanceId = applicationPluginInstanceId;
        this.applicationName = applicationName;
    }

    public String getApplicationPluginInstanceId() {
        return applicationPluginInstanceId;
    }

    public void setApplicationPluginInstanceId(String applicationPluginInstanceId) {
        this.applicationPluginInstanceId = applicationPluginInstanceId;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public void setApplicationName(String applicationName) {
        this.applicationName = applicationName;
    }
}
