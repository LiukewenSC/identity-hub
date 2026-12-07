package com.cu.sso.application.core.model;

import java.util.List;

/**
 * 登录完成时交给应用插件的只读会话视图：包含应用实例、登录用户、
 * 宿主登录会话标识、回跳地址与完整授权参数。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class ApplicationSessionView {

    /** 本次登录所属应用。 */
    private final ApplicationInstanceView application;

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

    public ApplicationSessionView(ApplicationInstanceView application,
                                  String loginStateId,
                                  String udAccountUuid,
                                  String bindSessionId,
                                  String redirectUri,
                                  String httpMethod,
                                  List<KeyValue> parameters) {
        this.application = application;
        this.loginStateId = loginStateId;
        this.udAccountUuid = udAccountUuid;
        this.bindSessionId = bindSessionId;
        this.redirectUri = redirectUri;
        this.httpMethod = httpMethod;
        this.parameters = parameters == null ? List.of() : List.copyOf(parameters);
    }

    public ApplicationInstanceView getApplication() {
        return application;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public String getUdAccountUuid() {
        return udAccountUuid;
    }

    public String getBindSessionId() {
        return bindSessionId;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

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
