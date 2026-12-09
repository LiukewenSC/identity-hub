package com.cu.sso.server.application;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.server.model.ApplicationPluginInstance;
import com.cu.sso.server.repository.ApplicationPluginInstanceRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * 通用应用插件实例注册表的仓储适配器：只查询已启用的实例，
 * 并把宿主实体映射为插件侧只读视图；本类不直接访问数据库。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Repository
public class RepositoryApplicationRegistry implements ApplicationRegistry {

    /** 应用插件实例仓储。 */
    private final ApplicationPluginInstanceRepository instanceRepository;

    /**
     * 创建应用插件实例注册表适配器。
     *
     * @param instanceRepository 应用插件实例仓储
     */
    public RepositoryApplicationRegistry(ApplicationPluginInstanceRepository instanceRepository) {
        this.instanceRepository = instanceRepository;
    }

    /** 按实例业务标识查询启用应用。 */
    @Override
    public Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String applicationPluginInstanceId) {
        if (applicationPluginInstanceId == null || applicationPluginInstanceId.isBlank()) {
            return Optional.empty();
        }
        return instanceRepository.findByApplicationPluginInstanceId(applicationPluginInstanceId)
                .map(this::toView);
    }

    /** 按插件标识 + 实例键查询启用应用，避免不同插件复用同一 client_id 时串用。 */
    @Override
    public Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(String applicationPluginId,
                                                                                   String applicationPluginInstanceKey) {
        if (applicationPluginId == null || applicationPluginId.isBlank()
                || applicationPluginInstanceKey == null || applicationPluginInstanceKey.isBlank()) {
            return Optional.empty();
        }
        return instanceRepository.findByApplicationPluginIdAndKey(applicationPluginId, applicationPluginInstanceKey)
                .map(this::toView);
    }

    /** 返回唯一默认应用；多个默认值时按名称和实例标识取最早的一条。 */
    @Override
    public Optional<ApplicationPluginInstanceView> findDefault() {
        return instanceRepository.findDefault().map(this::toView);
    }

    /** 把宿主实体映射为插件侧只读视图。 */
    private ApplicationPluginInstanceView toView(ApplicationPluginInstance instance) {
        return new ApplicationPluginInstanceView(
                instance.getApplicationPluginInstanceId(),
                instance.getApplicationPluginInstanceKey(),
                instance.getApplicationPluginId(),
                instance.getName(),
                instance.getApplicationPluginAttributes());
    }
}
