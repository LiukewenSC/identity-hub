package com.cu.sso.plugin.core.model;

/**
 * 验证码型内联认证的请求对象：发送阶段只携带目标地址，
 * 校验阶段额外携带用户提交的验证码。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class VerificationCodeRequest {

    /** 当前认证插件实例及其插件配置。 */
    private final AuthenticationPluginInstanceView authenticationPluginInstanceView;

    /** 验证码目标地址，例如邮箱；由具体渠道解释。 */
    private final String destination;

    /** 用户提交的验证码；发送阶段为 null。 */
    private final String code;

    public VerificationCodeRequest(AuthenticationPluginInstanceView authenticationPluginInstanceView,
                                   String destination, String code) {
        this.authenticationPluginInstanceView = authenticationPluginInstanceView;
        this.destination = destination;
        this.code = code;
    }

    public AuthenticationPluginInstanceView getAuthenticationPluginInstanceView() {
        return authenticationPluginInstanceView;
    }

    public String getDestination() {
        return destination;
    }

    public String getCode() {
        return code;
    }
}
