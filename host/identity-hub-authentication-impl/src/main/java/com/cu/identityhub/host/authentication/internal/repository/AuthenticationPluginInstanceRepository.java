package com.cu.identityhub.host.authentication.internal.repository;

import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;

import java.util.List;
import java.util.Optional;

/**
 * 认证插件实例仓储：authentication_plugin_instance 表查询与写入。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface AuthenticationPluginInstanceRepository {

    /** 返回所有启用的认证源，按 display_order 升序。 */
    List<AuthenticationPluginInstanceBo> findAll();

    /** 返回全部认证源（含禁用），按 display_order、name 升序；仅供管理面使用。 */
    List<AuthenticationPluginInstanceBo> findAllIncludingDisabled();

    /** 按认证源业务标识查询；不存在时返回空 Optional。 */
    Optional<AuthenticationPluginInstanceBo> findByAuthenticationPluginInstanceId(String authenticationPluginInstanceId);

    /** 更新认证源实例的插件属性。 */
    void updateAuthPluginAttributes(String authenticationPluginInstanceId, String authPluginAttributes);

    /** 新增认证源实例。 */
    void insert(AuthenticationPluginInstanceBo instance);

    /** 按业务标识更新认证源实例（业务标识和插件标识由调用方保持不变）。 */
    void update(AuthenticationPluginInstanceBo instance);

    /** 切换认证源的启用状态。 */
    void updateEnabled(String authenticationPluginInstanceId, boolean enabled);

    /** 设置或清除认证源的自定义图标文件引用；iconFileId 为空表示清除。 */
    void updateIconFileId(String authenticationPluginInstanceId, Long iconFileId);

    /** 按业务标识永久删除认证源实例。 */
    void deleteByInstanceId(String authenticationPluginInstanceId);

    /** 业务标识是否已存在。 */
    boolean existsByInstanceId(String authenticationPluginInstanceId);
}
