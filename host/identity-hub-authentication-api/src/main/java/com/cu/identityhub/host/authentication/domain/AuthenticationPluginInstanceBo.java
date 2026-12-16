package com.cu.identityhub.host.authentication.domain;

/**
 * 认证插件实例配置：描述某个租户下的一个认证插件实例及其绑定的插件。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class AuthenticationPluginInstanceBo {

    /** 雪花主键，仅内部关联使用。 */
    private Long id;

    /** 认证源业务标识；begin_auth 按此查找认证源。 */
    private String authenticationPluginInstanceId;

    /** 关联的认证插件 ID，插件注册表按此查找。 */
    private String authenticationPluginId;

    /** 认证源展示名称。 */
    private String name;

    /** 认证源安全等级，随认证源列表返回给前端。 */
    private int securityLevel;

    /** 是否启用；禁用的认证源不会出现在列表且不可发起认证。 */
    private boolean enabled;

    /** 展示排序；仓储查询按该字段升序返回启用的认证源。 */
    private int displayOrder;

    /** 插件私有配置 JSON，由具体认证插件解释。 */
    private String authPluginAttributes;

    /** 协议主体映射的本地账号字段：username、uuid/id、email 或 phone。 */
    private String userFieldMapping;

    /** 自定义图标文件 ID，可为空；为空时展示所属插件的默认图。 */
    private Long iconFileId;

    public AuthenticationPluginInstanceBo() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getAuthenticationPluginInstanceId() {
        return authenticationPluginInstanceId;
    }

    public void setAuthenticationPluginInstanceId(String authenticationPluginInstanceId) {
        this.authenticationPluginInstanceId = authenticationPluginInstanceId;
    }

    public String getAuthenticationPluginId() {
        return authenticationPluginId;
    }

    public void setAuthenticationPluginId(String authenticationPluginId) {
        this.authenticationPluginId = authenticationPluginId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    public String getAuthPluginAttributes() {
        return authPluginAttributes;
    }

    public void setAuthPluginAttributes(String authPluginAttributes) {
        this.authPluginAttributes = authPluginAttributes;
    }

    public String getUserFieldMapping() {
        return userFieldMapping;
    }

    public void setUserFieldMapping(String userFieldMapping) {
        this.userFieldMapping = userFieldMapping;
    }

    public Long getIconFileId() {
        return iconFileId;
    }

    public void setIconFileId(Long iconFileId) {
        this.iconFileId = iconFileId;
    }
}
