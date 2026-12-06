package com.cu.sso.server.repository;

import com.cu.sso.server.model.AuthenticationPluginInstance;

import java.util.List;
import java.util.Optional;

/**
 * 认证插件实例仓储：authentication_plugin_instance 表查询。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface AuthenticationPluginInstanceRepository {

    /** 返回所有启用的认证源，按 display_order 升序。 */
    List<AuthenticationPluginInstance> findAll();

    /** 按认证源业务标识查询；不存在返回空 Optional。 */
    Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceId(String authenticationPluginInstanceId);

    /** 按认证源 UUID 查询；不存在返回空 Optional。 */
    Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceUuid(String authenticationPluginInstanceUuid);

    /** 更新认证源实例的插件属性。 */
    void updateAuthPluginAttributes(String authenticationPluginInstanceId, String authPluginAttributes);
}
