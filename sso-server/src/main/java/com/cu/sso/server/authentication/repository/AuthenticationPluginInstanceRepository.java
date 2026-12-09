package com.cu.sso.server.authentication.repository;

import com.cu.sso.server.authentication.domain.AuthenticationPluginInstance;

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
    List<AuthenticationPluginInstance> findAll();

    /** 返回全部认证源（含禁用），按 display_order、name 升序；仅供管理面使用。 */
    List<AuthenticationPluginInstance> findAllIncludingDisabled();

    /** 按认证源业务标识查询；不存在时返回空 Optional。 */
    Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceId(String authenticationPluginInstanceId);

    /** 按认证源 UUID 查询；不存在时返回空 Optional。 */
    Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceUuid(String authenticationPluginInstanceUuid);

    /** 更新认证源实例的插件属性。 */
    void updateAuthPluginAttributes(String authenticationPluginInstanceId, String authPluginAttributes);

    /** 新增认证源实例。 */
    void insert(AuthenticationPluginInstance instance);

    /** 按 UUID 更新认证源实例（业务标识和插件标识由调用方保持不变）。 */
    void update(AuthenticationPluginInstance instance);

    /** 切换认证源的启用状态。 */
    void updateEnabled(String authenticationPluginInstanceId, boolean enabled);

    /** 按业务标识永久删除认证源实例。 */
    void deleteByInstanceId(String authenticationPluginInstanceId);

    /** 业务标识是否已存在。 */
    boolean existsByInstanceId(String authenticationPluginInstanceId);
}
