package com.cu.sso.server.application.domain;

/**
 * 应用插件实例：描述某个应用插件下的一个应用实例及其协议侧标识。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class ApplicationPluginInstanceBo {

    /** 雪花主键，仅内部关联使用。 */
    private Long id;

    /** 应用实例业务标识；管理端与登录态使用，创建后不可变。 */
    private String applicationPluginInstanceId;

    /** 关联的应用插件 ID。 */
    private String applicationPluginId;

    /** 协议侧实例键：OAuth2/OIDC 为 client_id，SAML 为 entityID。 */
    private String applicationPluginInstanceKey;

    /** 应用实例展示名称。 */
    private String name;

    /** 是否启用；禁用的实例不参与公开授权解析。 */
    private boolean enabled;

    /** 是否为默认应用；最多一个实例可为默认。 */
    private boolean defaultApplication;

    /** 插件私有配置 JSON，由具体应用插件解释。 */
    private String applicationPluginAttributes;

    /** 绑定的权限系统 ID；为空表示没有业务权限系统。 */
    private Long systemId;

    public ApplicationPluginInstanceBo() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getApplicationPluginInstanceId() {
        return applicationPluginInstanceId;
    }

    public void setApplicationPluginInstanceId(String applicationPluginInstanceId) {
        this.applicationPluginInstanceId = applicationPluginInstanceId;
    }

    public String getApplicationPluginId() {
        return applicationPluginId;
    }

    public void setApplicationPluginId(String applicationPluginId) {
        this.applicationPluginId = applicationPluginId;
    }

    public String getApplicationPluginInstanceKey() {
        return applicationPluginInstanceKey;
    }

    public void setApplicationPluginInstanceKey(String applicationPluginInstanceKey) {
        this.applicationPluginInstanceKey = applicationPluginInstanceKey;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isDefault() {
        return defaultApplication;
    }

    public void setDefault(boolean defaultApplication) {
        this.defaultApplication = defaultApplication;
    }

    public String getApplicationPluginAttributes() {
        return applicationPluginAttributes;
    }

    public void setApplicationPluginAttributes(String applicationPluginAttributes) {
        this.applicationPluginAttributes = applicationPluginAttributes;
    }

    public Long getSystemId() {
        return systemId;
    }

    public void setSystemId(Long systemId) {
        this.systemId = systemId;
    }
}
