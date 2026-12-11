package com.cu.identityhub.portal.application;

import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.portal.application.dto.PortalApplicationResp;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 门户应用列表服务：返回当前用户被准入授权的已启用普通应用（排除系统应用自身），
 * 本期只展示不跳转，跳转单点登录在 SAML IdP 发起能力完成后另行接入。
 * 列表过滤只是展示收敛，准入安全边界在 SSO 签发点。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Service
public class PortalApplicationService {

    /** 应用实例公开查询服务。 */
    private final ApplicationInstanceQueryService instanceQueryService;

    /** 应用插件注册表（插件展示名解析）。 */
    private final ApplicationPluginRegistry pluginRegistry;

    /** 应用准入判定服务（按当前用户批量判定）。 */
    private final ApplicationAccessDecisionService accessDecisionService;

    /**
     * 构造门户应用服务。
     *
     * @param instanceQueryService 应用实例公开查询服务
     * @param pluginRegistry 应用插件注册表
     * @param accessDecisionService 应用准入判定服务
     */
    public PortalApplicationService(ApplicationInstanceQueryService instanceQueryService,
                                    ApplicationPluginRegistry pluginRegistry,
                                    ApplicationAccessDecisionService accessDecisionService) {
        this.instanceQueryService = instanceQueryService;
        this.pluginRegistry = pluginRegistry;
        this.accessDecisionService = accessDecisionService;
    }

    /**
     * 列出当前用户被授权的已启用普通应用（名称序由仓储保证稳定）。
     *
     * @param employeeNo 当前登录人工号（门户会话 sub）
     * @return 门户应用列表（仅准入命中的应用）
     */
    public List<PortalApplicationResp> listApplications(String employeeNo) {
        List<ApplicationPluginInstanceBo> ordinary = instanceQueryService.listEnabled().stream()
                .filter(instance -> !SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId()))
                .toList();
        Map<String, Boolean> allowed = accessDecisionService.evaluateAll(
                ordinary.stream().map(ApplicationPluginInstanceBo::getApplicationPluginInstanceId).toList(),
                employeeNo);
        return ordinary.stream()
                .filter(instance -> Boolean.TRUE.equals(
                        allowed.get(instance.getApplicationPluginInstanceId())))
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
