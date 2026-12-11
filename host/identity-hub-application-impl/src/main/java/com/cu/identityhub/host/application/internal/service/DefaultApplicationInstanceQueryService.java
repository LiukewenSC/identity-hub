package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.internal.repository.ApplicationPluginInstanceRepository;
import java.util.List;
import java.util.Optional;

/**
 * 应用实例公开查询服务实现：只返回启用实例，管理面查询由管理服务承担。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultApplicationInstanceQueryService implements ApplicationInstanceQueryService {

    /** 应用实例仓储。 */
    private final ApplicationPluginInstanceRepository instanceRepository;

    /**
     * 构造查询服务。
     *
     * @param instanceRepository 应用实例仓储
     */
    public DefaultApplicationInstanceQueryService(ApplicationPluginInstanceRepository instanceRepository) {
        this.instanceRepository = instanceRepository;
    }

    @Override
    public Optional<ApplicationPluginInstanceBo> findEnabledByInstanceId(String applicationPluginInstanceId) {
        return instanceRepository.findByApplicationPluginInstanceId(applicationPluginInstanceId);
    }

    @Override
    public Optional<ApplicationPluginInstanceBo> findEnabledByPluginIdAndKey(String applicationPluginId,
                                                                            String applicationPluginInstanceKey) {
        return instanceRepository.findByApplicationPluginIdAndKey(applicationPluginId, applicationPluginInstanceKey);
    }

    @Override
    public List<ApplicationPluginInstanceBo> listEnabled() {
        return instanceRepository.findAllIncludingDisabled().stream()
                .filter(ApplicationPluginInstanceBo::isEnabled)
                .toList();
    }
}
