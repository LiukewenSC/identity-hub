package com.cu.sso.application.core.model;

import java.util.List;

/**
 * 跨站跳转指令（CSRD）：描述登录完成后如何把浏览器送回 SP，
 * 由前端 handleCsrdRedirect 消费；method=GET 拼 query，method=POST 提交隐藏表单。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class CrossSiteRedirectDirective {

    /** 跳转目标地址（SP 的回调地址）。 */
    private String action;

    /** 跳转方法：GET 或 POST。 */
    private String method;

    /** query 参数列表（GET 时使用）。 */
    private List<KeyValue> parameters;

    /** 表单参数列表（POST 时使用）。 */
    private List<KeyValue> postParameters;

    public CrossSiteRedirectDirective() {
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getMethod() {
        return method;
    }

    public void setMethod(String method) {
        this.method = method;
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
