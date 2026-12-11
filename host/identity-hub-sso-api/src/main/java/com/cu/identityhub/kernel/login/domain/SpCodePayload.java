package com.cu.identityhub.kernel.login.domain;

import com.cu.identityhub.plugin.application.core.model.KeyValue;
import java.util.List;

/**
 * 应用发起 SSO 时的授权上下文载荷：由通用应用授权入口按插件解析结果构造，
 * 以 JSON 持久化到登录态，登录完成时交给应用插件生成回跳指令（CSRD）。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class SpCodePayload {

    /** SP 的回跳地址（redirect_uri），授权码回送目标。 */
    private String spRedirectUrl;

    /** 发起 SSO 的目标应用插件实例 ID，init_login_state 时据此加载应用。 */
    private String applicationPluginInstanceId;

    /** 回跳 HTTP 方法；当前构造时固定为 GET。 */
    private String httpMethod;

    /** 回跳 query 参数列表，包含 state 等；fetch_result 从中提取 state。 */
    private List<KeyValue> parameters;

    /** 回跳表单参数列表；当前构造时固定为空列表。 */
    private List<KeyValue> postParameters;

    public SpCodePayload() {
    }

    public String getSpRedirectUrl() {
        return spRedirectUrl;
    }

    public void setSpRedirectUrl(String spRedirectUrl) {
        this.spRedirectUrl = spRedirectUrl;
    }

    public String getApplicationPluginInstanceId() {
        return applicationPluginInstanceId;
    }

    public void setApplicationPluginInstanceId(String applicationPluginInstanceId) {
        this.applicationPluginInstanceId = applicationPluginInstanceId;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public List<KeyValue> getParameters() {
        return parameters;
    }

    public void setParameters(List<KeyValue> parameters) {
        this.parameters = parameters;
    }

    public List<KeyValue> getPostParameters() {
        return postParameters;
    }

    public void setPostParameters(List<KeyValue> postParameters) {
        this.postParameters = postParameters;
    }
}
