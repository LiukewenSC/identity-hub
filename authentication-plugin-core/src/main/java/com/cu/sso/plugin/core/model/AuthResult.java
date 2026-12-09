package com.cu.sso.plugin.core.model;

/**
 * 认证插件返回给宿主的成功认证结果。
 * 失败由 {@link com.cu.sso.plugin.core.exception.AuthenticationException} 表达；
 * traceId 与 loginStateId 由宿主在核验轨迹后回填。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class AuthResult {

    /** 认证成功返回的用户名。 */
    private String username;

    /** 认证成功返回的用户数字 ID。 */
    private long userId;

    /** 认证成功返回的对外工号。 */
    private String employeeNo;

    /** 认证成功返回的显示名。 */
    private String displayName;

    /** 协议主体：OIDC 的 sub、SAML 的 NameID；由宿主写入认证轨迹的开放标识列。 */
    private String externalSubject;

    /** 跳转型认证回调关联的 traceId，由宿主回填。 */
    private String traceId;

    /** 跳转型认证回调关联的 loginStateId，由宿主回填。 */
    private String loginStateId;

    private AuthResult() {
    }

    /**
     * 构造认证成功结果。
     *
     * @param username    用户名
     * @param userId      用户数字 ID
     * @param employeeNo  工号
     * @param displayName 显示名
     * @return 认证成功结果
     */
    public static AuthResult success(String username, long userId, String employeeNo, String displayName) {
        AuthResult result = new AuthResult();
        result.username = username;
        result.userId = userId;
        result.employeeNo = employeeNo;
        result.displayName = displayName;
        return result;
    }

    /**
     * 构造跳转型认证成功结果。
     *
     * @param username      用户名
     * @param userId        用户数字 ID
     * @param employeeNo    工号
     * @param displayName   显示名
     * @param traceId       认证轨迹 ID
     * @param loginStateId  登录态 ID
     * @return 认证成功结果
     */
    public static AuthResult success(String username, long userId, String employeeNo, String displayName,
                                     String traceId, String loginStateId) {
        AuthResult result = success(username, userId, employeeNo, displayName);
        result.traceId = traceId;
        result.loginStateId = loginStateId;
        return result;
    }

    public String getUsername() {
        return username;
    }

    public long getUserId() {
        return userId;
    }

    public String getEmployeeNo() {
        return employeeNo;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getExternalSubject() {
        return externalSubject;
    }

    public void setExternalSubject(String externalSubject) {
        this.externalSubject = externalSubject;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
    }
}
