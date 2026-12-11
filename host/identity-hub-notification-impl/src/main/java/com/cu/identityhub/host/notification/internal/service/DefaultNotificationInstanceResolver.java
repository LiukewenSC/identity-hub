package com.cu.identityhub.host.notification.internal.service;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.host.notification.domain.NotificationPluginInstanceBo;
import com.cu.identityhub.host.notification.service.NotificationInstanceResolver;
import com.cu.identityhub.host.notification.internal.repository.NotificationPluginInstanceRepository;

import java.util.Optional;

/**
 * 默认通知源实例解析实现：从通知源仓储读取启用实例并转换为插件侧视图。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class DefaultNotificationInstanceResolver implements NotificationInstanceResolver {

    private final NotificationPluginInstanceRepository repository;

    /**
     * 构造解析器。
     *
     * @param repository 通知源实例仓储
     */
    public DefaultNotificationInstanceResolver(NotificationPluginInstanceRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<NotificationPluginInstanceView> findEnabled(String notificationPluginId) {
        return repository.findEnabledByPluginId(notificationPluginId).map(this::toView);
    }

    /** 宿主实体到插件侧只读视图的转换：不暴露启用标记、审计字段或宿主专用字段。 */
    private NotificationPluginInstanceView toView(NotificationPluginInstanceBo instance) {
        return new NotificationPluginInstanceView(
                instance.getNotificationPluginInstanceId(),
                instance.getNotificationPluginId(),
                instance.getName(),
                instance.getNotificationPluginAttributes());
    }
}
