package com.cu.identityhub.portal.application;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.host.file.FileErrors;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.portal.application.dto.PortalApplicationResp;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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

    /** 文件存储服务（应用图标取流）。 */
    private final FileStorageService fileStorageService;

    /**
     * 构造门户应用服务。
     *
     * @param instanceQueryService 应用实例公开查询服务
     * @param pluginRegistry 应用插件注册表
     * @param accessDecisionService 应用准入判定服务
     * @param fileStorageService 文件存储服务
     */
    public PortalApplicationService(ApplicationInstanceQueryService instanceQueryService,
                                    ApplicationPluginRegistry pluginRegistry,
                                    ApplicationAccessDecisionService accessDecisionService,
                                    FileStorageService fileStorageService) {
        this.instanceQueryService = instanceQueryService;
        this.pluginRegistry = pluginRegistry;
        this.accessDecisionService = accessDecisionService;
        this.fileStorageService = fileStorageService;
    }

    /**
     * 列出当前用户被授权的已启用普通应用（名称序由仓储保证稳定）。
     *
     * @param employeeNo 当前登录人工号（门户会话 sub）
     * @return 门户应用列表（仅准入命中的应用）
     */
    public List<PortalApplicationResp> listApplications(String employeeNo) {
        return allowedInstances(employeeNo).stream()
                .map(instance -> new PortalApplicationResp(
                        instance.getApplicationPluginInstanceId(),
                        instance.getName(),
                        instance.getApplicationPluginId(),
                        pluginRegistry.findByApplicationPluginId(instance.getApplicationPluginId())
                                .map(plugin -> plugin.displayName())
                                .orElse(null),
                        instance.getIconFileId()))
                .toList();
    }

    /**
     * 查询准入应用图标的元数据；应用不在准入列表或未配置图标时统一按不存在处理，
     * 避免借图标端点探测应用是否存在。
     *
     * @param employeeNo 当前登录人工号
     * @param instanceId 应用实例业务标识
     * @return 图标文件视图
     */
    public StoredFileView iconMetadata(String employeeNo, String instanceId) {
        return fileStorageService.getMetadata(requireIconFileId(employeeNo, instanceId))
                .orElseThrow(PortalApplicationService::iconNotFound);
    }

    /**
     * 回调式读取已解析图标的内容：流由文件服务打开并在回调后关闭，调用方不负责关流。
     * 调用方须先经 {@link #iconMetadata(String, String)} 完成准入判定并取到文件 ID；
     * 本方法不再重复判定，保证响应头与响应体来自同一次解析结果。
     *
     * @param fileId   图标文件 ID（来自同一次准入解析的元数据视图）
     * @param consumer 内容消费者
     * @throws IOException 消费者读写失败时抛出
     */
    public void streamIcon(long fileId, FileStreamConsumer consumer) throws IOException {
        fileStorageService.read(fileId, consumer);
    }

    /** 取准入应用的图标文件 ID；未准入或未配置图标时按不存在报错。 */
    private long requireIconFileId(String employeeNo, String instanceId) {
        Optional<ApplicationPluginInstanceBo> instance = allowedInstances(employeeNo).stream()
                .filter(candidate -> candidate.getApplicationPluginInstanceId().equals(instanceId))
                .findFirst();
        if (instance.isEmpty() || instance.get().getIconFileId() == null) {
            throw iconNotFound();
        }
        return instance.get().getIconFileId();
    }

    /** 图标不存在错误（未准入、无图标、文件已删三者一致，不泄露存在性）。 */
    private static BusinessException iconNotFound() {
        return new BusinessException(FileErrors.FILE_NOT_FOUND, ErrorCategory.NOT_FOUND, "file: NOT_FOUND");
    }

    /** 当前用户准入的已启用普通应用（列表与图标端点共用同一判定来源）。 */
    private List<ApplicationPluginInstanceBo> allowedInstances(String employeeNo) {
        List<ApplicationPluginInstanceBo> ordinary = instanceQueryService.listEnabled().stream()
                .filter(instance -> !SystemApplicationConstant.isSystem(instance.getApplicationPluginInstanceId()))
                .toList();
        Map<String, Boolean> allowed = accessDecisionService.evaluateAll(
                ordinary.stream().map(ApplicationPluginInstanceBo::getApplicationPluginInstanceId).toList(),
                employeeNo);
        return ordinary.stream()
                .filter(instance -> Boolean.TRUE.equals(
                        allowed.get(instance.getApplicationPluginInstanceId())))
                .toList();
    }
}
