package com.cu.sso.server.portal.application;

import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.server.application.domain.SystemApplicationIds;
import com.cu.sso.server.application.repository.ApplicationPluginInstanceRepository;
import com.cu.sso.server.portal.application.dto.PortalApplicationResp;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 门户应用列表服务：返回全部已启用普通应用（排除管理端与用户端系统应用自身），
 * 本期只展示不跳转，跳转单点登录在 SAML IdP 发起能力完成后另行接入。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Service
public class PortalApplicationService {

    /** 应用实例仓储。 */
    private final ApplicationPluginInstanceRepository instanceRepository;

    /** 应用插件注册表（插件展示名解析）。 */
    private final ApplicationPluginRegistry pluginRegistry;

    /**
     * 构造门户应用服务。
     *
     * @param instanceRepository 应用实例仓储
     * @param pluginRegistry 应用插件注册表
     */
    public PortalApplicationService(ApplicationPluginInstanceRepository instanceRepository,
                                    ApplicationPluginRegistry pluginRegistry) {
        this.instanceRepository = instanceRepository;
        this.pluginRegistry = pluginRegistry;
    }

    /**
     * 列出租户内已启用的普通应用（名称序由仓储保证稳定）。
     *
     * @return 门户应用列表
     */
    public List<PortalApplicationResp> listApplications() {
        return instanceRepository.findAllIncludingDisabled().stream()
                .filter(instance -> instance.isEnabled())
                .filter(instance -> !SystemApplicationIds.isSystem(instance.getApplicationPluginInstanceId()))
                .map(instance -> new PortalApplicationResp(
                        instance.getApplicationPluginInstanceId(),
                        instance.getName(),
                        instance.getApplicationPluginId(),
                        pluginRegistry.findByApplicationPluginId(instance.getApplicationPluginId())
                                .map(plugin -> plugin.displayName())
                                .orElse(null)))
                .toList();
    }
}
