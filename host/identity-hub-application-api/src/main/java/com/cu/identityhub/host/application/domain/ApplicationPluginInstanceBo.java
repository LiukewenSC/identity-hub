package com.cu.identityhub.host.application.domain;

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

    /**
     * 是否要求第二步认证；登录策略属于宿主而非应用插件私有配置，故置于宿主字段区，
     * 插件的 attributes 不得携带该语义。默认关闭，存量实例不要求第二步。
     */
    private boolean requireSecondAuth;

    /** 插件私有配置 JSON，由具体应用插件解释。 */
    private String applicationPluginAttributes;

    /** 绑定的权限系统 ID；为空表示没有业务权限系统。 */
    private Long systemId;

    /** 应用图标文件 ID（宿主字段）；为空表示未配置图标。 */
    private Long iconFileId;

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

    public boolean isRequireSecondAuth() {
        return requireSecondAuth;
    }

    public void setRequireSecondAuth(boolean requireSecondAuth) {
        this.requireSecondAuth = requireSecondAuth;
    }

    public String getApplicationPluginAttributes() {
        return applicationPluginAttributes;
    }

    public void setApplicationPluginAttributes(String applicationPluginAttributes) {
        this.applicationPluginAttributes = applicationPluginAttributes;
    }

    public Long getIconFileId() {
        return iconFileId;
    }

    public void setIconFileId(Long iconFileId) {
        this.iconFileId = iconFileId;
    }

    public Long getSystemId() {
        return systemId;
    }

    public void setSystemId(Long systemId) {
        this.systemId = systemId;
    }
}
