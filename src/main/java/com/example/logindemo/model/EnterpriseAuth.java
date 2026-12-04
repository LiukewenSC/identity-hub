package com.example.logindemo.model;

/**
 * 企业认证源配置：描述一个可用的认证方式及其绑定的插件、交互类型与启用状态。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class EnterpriseAuth {

    /** 认证源 UUID；登录态的认证源白名单存储该值。 */
    private String enterpriseAuthUuid;

    /** 认证源业务标识；begin_auth 按此查找认证源。 */
    private String enterpriseAuthId;

    /** 关联的认证插件 ID，插件注册表按此查找。 */
    private String authId;

    /** 认证源展示名称。 */
    private String name;

    /** 交互类型：INLINE（登录页内联）或 REDIRECT（跳转外部 IdP）。 */
    private AuthType authType;

    /** 认证源安全等级，随认证源列表返回给前端。 */
    private int securityLevel;

    /** 是否启用；禁用的认证源不会出现在列表且不可发起认证。 */
    private boolean enabled;

    /** 展示排序；仓储查询按该字段升序返回启用的认证源。 */
    private int displayOrder;

    public EnterpriseAuth() {
    }

    public String getEnterpriseAuthUuid() {
        return enterpriseAuthUuid;
    }

    public void setEnterpriseAuthUuid(String enterpriseAuthUuid) {
        this.enterpriseAuthUuid = enterpriseAuthUuid;
    }

    public String getEnterpriseAuthId() {
        return enterpriseAuthId;
    }

    public void setEnterpriseAuthId(String enterpriseAuthId) {
        this.enterpriseAuthId = enterpriseAuthId;
    }

    public String getAuthId() {
        return authId;
    }

    public void setAuthId(String authId) {
        this.authId = authId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public AuthType getAuthType() {
        return authType;
    }

    public void setAuthType(AuthType authType) {
        this.authType = authType;
    }

    public int getSecurityLevel() {
        return securityLevel;
    }

    public void setSecurityLevel(int securityLevel) {
        this.securityLevel = securityLevel;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }
}
