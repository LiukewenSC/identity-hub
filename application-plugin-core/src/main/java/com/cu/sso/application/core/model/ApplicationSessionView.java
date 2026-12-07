package com.cu.sso.application.core.model;

import java.util.List;

/**
 * 登录完成时交给应用插件的只读会话视图：包含应用插件实例、登录用户、
 * 宿主登录会话标识、回跳地址与完整授权参数。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationSessionView {

    /** 本次登录所属应用插件实例。 */
    private final ApplicationPluginInstanceView applicationPluginInstance;

    /** 宿主登录态标识。 */
    private final String loginStateId;

    /** 登录用户 UUID。 */
    private final String udAccountUuid;

    /** 宿主登录会话标识。 */
    private final String bindSessionId;

    /** SP 回跳地址。 */
    private final String redirectUri;

    /** 回跳 HTTP 方法。 */
    private final String httpMethod;

    /** 发起授权时保存的完整参数。 */
    private final List<KeyValue> parameters;

    public ApplicationSessionView(ApplicationPluginInstanceView applicationPluginInstance,
                                  String loginStateId,
                                  String udAccountUuid,
                                  String bindSessionId,
                                  String redirectUri,
                                  String httpMethod,
                                  List<KeyValue> parameters) {
        this.applicationPluginInstance = applicationPluginInstance;
        this.loginStateId = loginStateId;
        this.udAccountUuid = udAccountUuid;
        this.bindSessionId = bindSessionId;
        this.redirectUri = redirectUri;
        this.httpMethod = httpMethod;
        this.parameters = parameters == null ? List.of() : List.copyOf(parameters);
    }

    /** 返回本次登录所属应用插件实例。 */
    public ApplicationPluginInstanceView getApplicationPluginInstance() {
        return applicationPluginInstance;
    }

    /** 返回宿主登录态标识。 */
    public String getLoginStateId() {
        return loginStateId;
    }

    /** 返回登录用户 UUID。 */
    public String getUdAccountUuid() {
        return udAccountUuid;
    }

    /** 返回宿主登录会话标识。 */
    public String getBindSessionId() {
        return bindSessionId;
    }

    /** 返回 SP 回跳地址。 */
    public String getRedirectUri() {
        return redirectUri;
    }

    /** 返回回跳 HTTP 方法。 */
    public String getHttpMethod() {
        return httpMethod;
    }

    /** 返回发起授权时保存的完整参数。 */
    public List<KeyValue> getParameters() {
        return parameters;
    }

    /** 返回指定参数名的第一个值；不存在时返回 null。 */
    public String parameter(String key) {
        for (KeyValue parameter : parameters) {
            if (key.equals(parameter.getKey())) {
                return parameter.getValue();
            }
        }
        return null;
    }
}
