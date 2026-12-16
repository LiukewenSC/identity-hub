package com.cu.identityhub.kernel.application.store;

/**
 * 登出确认令牌的服务端绑定值：只保存会话标识摘要与登出参数摘要，
 * 不保存原始会话 ID 或参数明文，令牌本身也只以 SHA-256 摘要作缓存键。
 *
 * @author kewen
 * @since 2026-12-16
 */
public class LogoutConfirmationBinding {

    /** 当前登录会话标识的 SHA-256 摘要（Base64url），无会话时绑空串摘要。 */
    private String sessionIdHash;

    /** 本次登出参数（去除宿主私有参数后）的 SHA-256 十六进制摘要。 */
    private String parametersHash;

    /** 无参构造，供缓存序列化反序列化使用。 */
    public LogoutConfirmationBinding() {
    }

    /**
     * 构造绑定值。
     *
     * @param sessionIdHash  会话标识摘要
     * @param parametersHash 登出参数摘要
     */
    public LogoutConfirmationBinding(String sessionIdHash, String parametersHash) {
        this.sessionIdHash = sessionIdHash;
        this.parametersHash = parametersHash;
    }

    public String getSessionIdHash() {
        return sessionIdHash;
    }

    public void setSessionIdHash(String sessionIdHash) {
        this.sessionIdHash = sessionIdHash;
    }

    public String getParametersHash() {
        return parametersHash;
    }

    public void setParametersHash(String parametersHash) {
        this.parametersHash = parametersHash;
    }
}
