package com.cu.sso.server.application.repository;

import com.cu.sso.server.application.domain.ApplicationPluginInstanceBo;
import java.util.List;
import java.util.Optional;

/**
 * 应用插件实例仓储：管理面需要包含禁用实例，公开授权解析只返回启用实例。
 * @author kewen
 * @since 2026-12-07
 */
public interface ApplicationPluginInstanceRepository {

    /** 管理面：返回全部实例（含禁用），按名称和实例标识稳定排序。 */
    List<ApplicationPluginInstanceBo> findAllIncludingDisabled();

    /** 管理面：按实例业务标识查询，包含禁用实例。 */
    Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceIdIncludingDisabled(String applicationPluginInstanceId);

    /** 公开授权：按实例业务标识查询启用实例。 */
    Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceId(String applicationPluginInstanceId);

    /** 公开授权：按插件标识与实例键查询启用实例。 */
    Optional<ApplicationPluginInstanceBo> findByApplicationPluginIdAndKey(String applicationPluginId,
                                                                        String applicationPluginInstanceKey);

    /** 公开授权：返回启用中的默认应用。 */
    Optional<ApplicationPluginInstanceBo> findDefault();

    /** 实例业务标识是否已存在。 */
    boolean existsByApplicationPluginInstanceId(String applicationPluginInstanceId);

    /** 同一插件下实例键是否已存在。 */
    boolean existsByApplicationPluginIdAndKey(String applicationPluginId, String applicationPluginInstanceKey);

    /** 统计绑定到指定权限系统的应用实例数量。 */
    long countBySystemId(long systemId);

    /** 插入实例；UUID 由服务层生成。 */
    void insert(ApplicationPluginInstanceBo instance);

    /** 更新名称与插件私有配置；身份字段和实例键不在此 SQL 中。 */
    void update(ApplicationPluginInstanceBo instance);

    /** 只更新 enabled 列。 */
    void updateEnabled(String applicationPluginInstanceId, boolean enabled);

    /** 更新或清除权限系统绑定。 */
    void updateSystemId(String applicationPluginInstanceId, Long systemId);

    /** 清除当前默认标记。 */
    void clearDefault();

    /** 设置或清除指定实例的默认标记。 */
    void updateDefault(String applicationPluginInstanceId, boolean defaultApplication);

    /** 硬删除实例。 */
    void deleteByInstanceId(String applicationPluginInstanceId);
}
