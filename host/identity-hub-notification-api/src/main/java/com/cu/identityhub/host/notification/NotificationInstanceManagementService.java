package com.cu.identityhub.host.notification;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.notification.domain.NotificationPluginInstanceBo;
import java.util.List;
import java.util.Optional;

/**
 * 通知源实例管理能力：创建（始终禁用落库）、修改、单启用切换与删除。
 * 插件是否已加载及配置 schema 校验由管理端在调用前完成。
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface NotificationInstanceManagementService {

    /** 返回全部实例（含禁用）。 */
    List<NotificationPluginInstanceBo> listAllIncludingDisabled();

    /** 按实例业务标识查询（含禁用），不存在时返回空。 */
    Optional<NotificationPluginInstanceBo> findByIdIncludingDisabled(String notificationPluginInstanceId);

    /** 按插件标识查询启用实例；同一插件至多一个。 */
    Optional<NotificationPluginInstanceBo> findEnabledByPluginId(String notificationPluginId);

    /**
     * 创建通知源并回读落库结果。
     *
     * @param command 创建命令（attributes 已由管理端完成 schema 校验）
     * @return 落库后的实例
     * @throws BusinessException 字段非法或实例已存在时抛出
     */
    NotificationPluginInstanceBo create(CreateNotificationInstanceCommand command);

    /**
     * 修改通知源的名称与插件配置；身份字段不可变由本服务校验。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param command                        修改命令，null 字段表示不变更
     * @return 修改后的实例
     * @throws BusinessException 实例不存在或身份字段被变更时抛出
     */
    NotificationPluginInstanceBo update(String notificationPluginInstanceId,
                                        UpdateNotificationInstanceCommand command);

    /**
     * 启用或禁用通知源；启用时同插件已有其他启用实例则拒绝。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @param enabled                        目标启用状态
     * @return 切换后的实例
     * @throws BusinessException 实例不存在或同插件已有启用实例时抛出
     */
    NotificationPluginInstanceBo setEnabled(String notificationPluginInstanceId, boolean enabled);

    /**
     * 删除通知源。
     *
     * @param notificationPluginInstanceId 实例业务标识
     * @throws BusinessException 实例不存在时抛出
     */
    void delete(String notificationPluginInstanceId);
}
