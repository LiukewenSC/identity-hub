package com.cu.identityhub.host.notification.service;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;

import java.util.Optional;

/**
 * 通知源实例解析：按通知插件标识返回当前启用的唯一实例视图。
 *
 * <p>只返回启用实例；同一插件最多一个启用实例由数据库约束和仓储查询保证。</p>
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface NotificationInstanceResolver {

    /**
     * 按通知插件标识解析当前启用实例。
     *
     * @param notificationPluginId 通知插件标识
     * @return 启用实例视图；没有启用实例时返回空 Optional
     */
    Optional<NotificationPluginInstanceView> findEnabled(String notificationPluginId);
}
