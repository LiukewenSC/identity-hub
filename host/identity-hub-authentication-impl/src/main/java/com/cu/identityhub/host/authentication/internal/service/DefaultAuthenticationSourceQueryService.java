package com.cu.identityhub.host.authentication.internal.service;

import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import java.util.List;
import java.util.Optional;

/**
 * 认证源公开查询服务实现：启用列表与按标识解析均委托仓储。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultAuthenticationSourceQueryService implements AuthenticationSourceQueryService {

    /** 认证源实例仓储。 */
    private final AuthenticationPluginInstanceRepository instanceRepository;

    /**
     * 构造查询服务。
     *
     * @param instanceRepository 认证源实例仓储
     */
    public DefaultAuthenticationSourceQueryService(AuthenticationPluginInstanceRepository instanceRepository) {
        this.instanceRepository = instanceRepository;
    }

    @Override
    public List<AuthenticationPluginInstanceBo> listEnabled() {
        return instanceRepository.findAll();
    }

    @Override
    public Optional<AuthenticationPluginInstanceBo> findByIdIncludingDisabled(String authenticationPluginInstanceId) {
        return instanceRepository.findByAuthenticationPluginInstanceId(authenticationPluginInstanceId);
    }
}
