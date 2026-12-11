package com.cu.identityhub.host.notification.internal.repository;

import com.cu.identityhub.host.notification.domain.NotificationPluginInstanceBo;
import java.util.List;
import java.util.Optional;

/**
 * 通知源实例仓储：管理面需要包含禁用实例，发送解析只返回启用实例。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface NotificationPluginInstanceRepository {

    /**
     * 管理面：返回全部通知源实例（含禁用），按插件标识和名称稳定排序。
     *
     * @return 全部实例
     */
    List<NotificationPluginInstanceBo> findAllIncludingDisabled();

    /**
     * 管理面：按实例业务标识查询，包含禁用实例。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @return 匹配实例
     */
    Optional<NotificationPluginInstanceBo> findByInstanceIdIncludingDisabled(String notificationPluginInstanceId);

    /**
     * 发送解析：按插件标识查询启用实例；同一插件最多一个。
     *
     * @param notificationPluginId 插件标识
     * @return 启用实例
     */
    Optional<NotificationPluginInstanceBo> findEnabledByPluginId(String notificationPluginId);

    /**
     * 实例业务标识是否已存在。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @return 是否存在
     */
    boolean existsByInstanceId(String notificationPluginInstanceId);

    /**
     * 插入实例；UUID 由服务层生成。
     *
     * @param instance 通知源实例
     */
    void insert(NotificationPluginInstanceBo instance);

    /**
     * 更新名称与插件私有配置；身份字段和启用状态不在此 SQL 中。
     *
     * @param instance 通知源实例
     */
    void update(NotificationPluginInstanceBo instance);

    /**
     * 只更新 enabled 列。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param enabled                      是否启用
     */
    void updateEnabled(String notificationPluginInstanceId, boolean enabled);

    /**
     * 硬删除实例。
     *
     * @param notificationPluginInstanceId 实例业务标识
     */
    void deleteByInstanceId(String notificationPluginInstanceId);
}
