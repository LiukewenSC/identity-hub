package com.cu.identityhub.host.application.internal.repository;

import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import java.util.Collection;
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

    /**
     * 批量按实例业务标识查询，包含禁用实例（一次 {@code IN} 查询）。
     * 空集合直接短路返回空列表、不查库；不存在的标识不出现在结果中。
     *
     * @param applicationPluginInstanceIds 实例业务标识集合，可为空
     * @return 命中的实例列表（含禁用），顺序不保证，调用方按业务标识分组使用
     */
    List<ApplicationPluginInstanceBo> findByApplicationPluginInstanceIdsIncludingDisabled(
            Collection<String> applicationPluginInstanceIds);

    /** 公开授权：按实例业务标识查询启用实例。 */
    Optional<ApplicationPluginInstanceBo> findByApplicationPluginInstanceId(String applicationPluginInstanceId);

    /** 公开授权：按插件标识与实例键查询启用实例。 */
    Optional<ApplicationPluginInstanceBo> findByApplicationPluginIdAndKey(String applicationPluginId,
                                                                        String applicationPluginInstanceKey);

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

    /** 更新或清除图标文件引用。 */
    void updateIconFileId(String applicationPluginInstanceId, Long iconFileId);

    /** 硬删除实例。 */
    void deleteByInstanceId(String applicationPluginInstanceId);

    /** 锁定实例行（FOR UPDATE），供准入删行守卫串行化「至少一行」计数；须在事务内作为首条读执行。 */
    void lockInstanceRow(String applicationPluginInstanceId);
}
