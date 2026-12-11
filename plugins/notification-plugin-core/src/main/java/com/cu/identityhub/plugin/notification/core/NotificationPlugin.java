package com.cu.identityhub.plugin.notification.core;

import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;

/**
 * 通知插件公共元数据契约：所有通知渠道都必须实现该接口。
 *
 * <p>插件按自身能力额外实现 {@link UserNotificationPlugin}、{@link SystemNotificationPlugin}
 * 或同时实现两者；宿主通过能力接口判断插件可参与的通知类别，不解释渠道私有配置和收件人语义。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface NotificationPlugin {

    /** 插件类型 ID，例如 system_notify_email。 */
    String notificationPluginId();

    /** 界面展示名称。 */
    String displayName();

    /**
     * 插件配置 schema 的资源位置；默认按插件标识约定，插件可覆盖。
     * 返回空或资源不存在时，管理面将该插件的配置描述标记为不可用。
     *
     * @return schema 资源位置
     */
    default String configSchemaLocation() {
        return "META-INF/notification-plugin/" + notificationPluginId() + "/schema.json";
    }

    /**
     * 宿主完成基础装配后回调，供插件准备私有状态结构或读取宿主参数。
     * 默认不做任何事，无私有状态的通知插件无需覆盖。
     *
     * @param bootstrap 宿主引导上下文
     */
    default void initialize(NotificationPluginBootstrap bootstrap) {
    }
}
