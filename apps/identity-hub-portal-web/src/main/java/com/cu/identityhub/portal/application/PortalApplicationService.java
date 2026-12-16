package com.cu.identityhub.portal.application;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.domain.SystemApplicationConstant;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.host.file.FileErrors;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.portal.application.dto.PortalApplicationResp;
import com.cu.identityhub.portal.file.PluginDefaultIcons;
import com.cu.identityhub.portal.file.ResolvedIconImage;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 门户应用服务：返回当前用户被准入授权的已启用普通应用（排除系统应用自身），
 * 并负责门户启动目标的服务端解析。列表过滤只是展示收敛，准入安全边界在 SSO 签发点；
 * 启动端点在点击时按同一规则复核准入，目标地址只由所属插件决定、永不下发前端。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Service
public class PortalApplicationService {

    /** 诊断日志；启动解析失败只记异常类，不记录任何配置内容。 */
    private static final Logger log = LoggerFactory.getLogger(PortalApplicationService.class);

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
                .map(instance -> {
                    // 同一应用只查一次注册表：展示名与启动判定共用该插件实例。
                    Optional<ApplicationPlugin> plugin = pluginRegistry
                            .findByApplicationPluginId(instance.getApplicationPluginId());
                    return new PortalApplicationResp(
                            instance.getApplicationPluginInstanceId(),
                            instance.getName(),
                            instance.getApplicationPluginId(),
                            plugin.map(ApplicationPlugin::displayName).orElse(null),
                            resolveLaunchTarget(toView(instance), plugin).isPresent());
                })
                .toList();
    }

    /**
     * 解析准入应用的有效图片（单项路径）：自定义图优先，其次所属插件默认图。
     * 只按 ID 查该单个启用实例并做单项准入判定，不再装载当前用户全部准入应用；
     * 实例不存在/已禁用（公开查询只返回启用实例）/为系统应用/未准入四者统一按不存在处理
     * 且不查默认图，避免借图标端点探测应用或绕过准入看图；
     * 准入但两者皆无图片时同样按不存在处理。
     *
     * @param employeeNo 当前登录人工号
     * @param instanceId 应用实例业务标识
     * @return 解析结果（自定义图为元数据引用，默认图携带字节）
     */
    public ResolvedIconImage resolveIcon(String employeeNo, String instanceId) {
        // 先取单个启用实例并排除系统应用，未命中直接统一不存在，不触发准入判定也不查任何图片来源。
        ApplicationPluginInstanceBo instance = instanceQueryService.findEnabledByInstanceId(instanceId)
                .filter(candidate -> !SystemApplicationConstant.isSystem(
                        candidate.getApplicationPluginInstanceId()))
                .orElseThrow(PortalApplicationService::iconNotFound);
        if (!accessDecisionService.canAccess(instanceId, employeeNo)) {
            throw iconNotFound();
        }
        Long iconFileId = instance.getIconFileId();
        if (iconFileId != null) {
            Optional<StoredFileView> metadata = fileStorageService.getMetadata(iconFileId);
            if (metadata.isPresent()) {
                return new ResolvedIconImage(metadata.get(), null);
            }
            // 自定义文件已不可达时不阻断展示，回退插件默认图。
        }
        Optional<ApplicationPlugin> plugin = pluginRegistry
                .findByApplicationPluginId(instance.getApplicationPluginId());
        return plugin.flatMap(p -> PluginDefaultIcons.readDefaultIcon(p, p.defaultIconLocation()))
                .orElseThrow(PortalApplicationService::iconNotFound);
    }

    /**
     * 回调式读取已解析自定义图标的内容：流由文件服务打开并在回调后关闭，调用方不负责关流。
     * 调用方须先经 {@link #resolveIcon(String, String)} 完成准入判定并取到文件 ID；
     * 本方法不再重复判定，保证响应头与响应体来自同一次解析结果。
     *
     * @param fileId   图标文件 ID（来自同一次准入解析的元数据视图）
     * @param consumer 内容消费者
     * @throws IOException 消费者读写失败时抛出
     */
    public void streamIcon(long fileId, FileStreamConsumer consumer) throws IOException {
        fileStorageService.read(fileId, consumer);
    }

    /** 图标不存在错误（未准入、无图标、文件已删三者一致，不泄露存在性）。 */
    private static BusinessException iconNotFound() {
        return new BusinessException(FileErrors.FILE_NOT_FOUND, ErrorCategory.NOT_FOUND, "file: NOT_FOUND");
    }

    /** 当前用户准入的已启用普通应用（仅列表端走全量批量判定；图标端已改单项路径，见 {@link #resolveIcon}）。 */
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

    /**
     * 解析一次门户启动的目标地址：只接受已启用、非系统应用且当前用户准入命中的实例，
     * 其余情况抛归一化业务异常；启动可用性由插件决定，插件不给出目标时返回空。
     * 本方法不读取请求参数，调用方传入的任何目标类参数都不会影响结果（防开放重定向）。
     *
     * @param applicationPluginInstanceId 目标应用实例业务标识
     * @param employeeNo 当前登录人工号（门户会话 sub）
     * @return 插件给出的启动目标；插件不支持门户启动时返回空
     * @throws BusinessException 实例不存在/已停用/为系统应用（APP_NOT_FOUND），或当前用户未命中准入（APP_ACCESS_DENIED）
     */
    public Optional<String> resolveLaunchUrl(String applicationPluginInstanceId, String employeeNo) {
        ApplicationPluginInstanceBo instance = instanceQueryService
                .findEnabledByInstanceId(applicationPluginInstanceId)
                .filter(candidate -> !SystemApplicationConstant.isSystem(
                        candidate.getApplicationPluginInstanceId()))
                .orElseThrow(() -> new BusinessException(
                        ApplicationInstanceErrors.APP_NOT_FOUND, "Application not found"));
        if (!accessDecisionService.canAccess(applicationPluginInstanceId, employeeNo)) {
            throw new BusinessException(
                    ApplicationInstanceErrors.APP_ACCESS_DENIED, "Application access denied");
        }
        return resolveLaunchTarget(toView(instance),
                pluginRegistry.findByApplicationPluginId(instance.getApplicationPluginId()));
    }

    /**
     * 向所属插件解析启动目标：插件未加载、返回空或抛运行时异常时一律视为不支持启动。
     * 单个插件的解析失败不得拖垮列表渲染或其他应用的启动，故此处收敛异常（只记异常类）。
     *
     * @param application 目标应用实例视图
     * @param plugin 已按插件标识解析的插件实例（由调用方查注册表后传入，避免重复查找）
     * @return 插件给出且通过宿主形状校验的启动目标；不可用时返回空
     */
    private Optional<String> resolveLaunchTarget(ApplicationPluginInstanceView application,
                                                  Optional<ApplicationPlugin> plugin) {
        if (plugin == null || plugin.isEmpty()) {
            return Optional.empty();
        }
        try {
            Optional<String> target = plugin.get().portalLaunchUrl(application);
            return target == null ? Optional.empty() : validateLaunchTarget(target.orElse(null));
        } catch (RuntimeException e) {
            log.warn("Portal launch resolution ignored: exception={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /**
     * 校验插件返回的启动目标形状：宿主只做传输层安全把关，不解释任何协议语义。
     * 插件是受信代码、其配置也已由插件自校验，但未来插件若返回危险协议、协议相对地址
     * 或含 CR/LF 的值，将直达响应的 Location 头，故宿主统一拒绝下列不安全形状：
     * 首尾空白裁剪后仍含控制字符/空格/反斜杠、非 http(s) 绝对地址、缺少 host 的绝对地址、
     * 含内嵌凭据（userinfo）的地址，以及以 {@code //} 开头的协议相对地址。
     *
     * @param raw 插件返回的原始目标，可为空
     * @return 校验通过时返回去空白后的原值，否则返回空
     */
    private Optional<String> validateLaunchTarget(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String value = raw.trim();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c <= ' ' || c == 0x7F || c == '\\') {
                return Optional.empty();
            }
        }
        if (value.startsWith("/")) {
            return value.startsWith("//") ? Optional.empty() : Optional.of(value);
        }
        final URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                || uri.getHost() == null || uri.getUserInfo() != null) {
            return Optional.empty();
        }
        return Optional.of(value);
    }

    /**
     * 把库读模型转为插件契约视图：只搬运通用字段，私有配置原文由插件自行解释，门户不解析。
     *
     * @param instance 库读模型
     * @return 插件契约实例视图
     */
    private ApplicationPluginInstanceView toView(ApplicationPluginInstanceBo instance) {
        return new ApplicationPluginInstanceView(
                instance.getApplicationPluginInstanceId(),
                instance.getApplicationPluginInstanceKey(),
                instance.getApplicationPluginId(),
                instance.getName(),
                instance.getApplicationPluginAttributes());
    }
}
