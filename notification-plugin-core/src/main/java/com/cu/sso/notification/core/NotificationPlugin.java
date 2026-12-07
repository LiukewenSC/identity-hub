package com.cu.sso.notification.core;

import com.cu.sso.notification.core.host.NotificationPluginBootstrap;
import com.cu.sso.notification.core.model.NotificationMessage;
import com.cu.sso.notification.core.model.NotificationPluginInstanceView;

/**
 * 通知插件核心 SPI：所有通知渠道（邮件、短信、未来的站内信等）都实现该接口。
 * 宿主只通过该 SPI 与通知插件交互，不解释渠道私有配置和收件人语义。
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
     * 使用指定通知源实例发送消息。
     * 插件必须自行解析实例 attributes、校验收件人格式并把渠道异常映射为契约错误。
     *
     * @param instance 通知源实例只读视图
     * @param message  待发送消息
     */
    void send(NotificationPluginInstanceView instance, NotificationMessage message);

    /**
     * 宿主完成基础装配后回调，供插件准备私有状态结构或读取宿主参数。
     * 默认不做任何事，无私有状态的通知插件无需覆盖。
     *
     * @param bootstrap 宿主引导上下文
     */
    default void initialize(NotificationPluginBootstrap bootstrap) {
    }
}
