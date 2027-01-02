package com.cu.identityhub.admin.settings;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.signing.ApplicationPluginSigningKeyManager;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyDescriptor;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyError;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyException;
import com.cu.identityhub.plugin.application.core.signing.SigningKeyPluginDescriptor;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.admin.settings.dto.SigningKeyPluginResp;
import com.cu.identityhub.admin.settings.dto.SigningKeyResp;
import com.cu.identityhub.core.exception.BusinessException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 签名密钥管理服务：聚合应用插件暴露的全局签名密钥，并转发生命周期操作。
 *
 * <p>宿主不解析 JWK 或 X.509，只把插件返回的公钥/证书和元数据交给管理端；
 * 所有响应和审计日志都不包含私钥材料。</p>
 *
 * @author kewen
 * @since 2026-12-10
 */
@Service
public class SigningKeyAdminService {

    /** 审计日志。 */
    private static final Logger log = LoggerFactory.getLogger(SigningKeyAdminService.class);

    /** 应用插件注册表，用于展示插件名称。 */
    private final ApplicationPluginRegistry pluginRegistry;

    /** 按插件标识索引的签名密钥管理实现。 */
    private final Map<String, ApplicationPluginSigningKeyManager> keyManagers;

    /**
     * 构造签名密钥管理服务。
     *
     * @param keyManagers 插件提供的签名密钥管理实现
     * @param pluginRegistry 应用插件注册表
     * @throws IllegalStateException 同一插件注册了多个密钥管理实现时抛出
     */
    public SigningKeyAdminService(List<ApplicationPluginSigningKeyManager> keyManagers,
                                  ApplicationPluginRegistry pluginRegistry) {
        this.pluginRegistry = pluginRegistry;
        Map<String, ApplicationPluginSigningKeyManager> indexed = new LinkedHashMap<>();
        for (ApplicationPluginSigningKeyManager manager : keyManagers) {
            // 同插件两个管理器属装配错误：静默取一会让管理面轮转的密钥与实际签名密钥不一致，故启动期即失败。
            ApplicationPluginSigningKeyManager previous = indexed.putIfAbsent(manager.pluginId(), manager);
            if (previous != null) {
                throw new IllegalStateException("Duplicate signing key manager for plugin: " + manager.pluginId());
            }
        }
        this.keyManagers = Map.copyOf(indexed);
    }

    /**
     * 返回所有已加载插件的全局签名密钥。
     *
     * @return 按插件分组的密钥视图
     * @throws BusinessException 插件密钥集损坏时抛出
     */
    public List<SigningKeyPluginResp> listKeys() {
        // 1. 准备返回结构：页面按“插件 → 密钥”分组渲染，一个插件对应一把全局签名密钥。
        List<SigningKeyPluginResp> views = new ArrayList<>();
        // 2. 按插件展示名排序，保证页面每次刷新顺序稳定，避免管理员看到列表跳动。
        for (ApplicationPluginSigningKeyManager manager : sortedManagers()) {
            try {
                // 3. 每个插件只暴露一个全局签名密钥描述，宿主不再维护 purpose 维度。
                SigningKeyPluginDescriptor plugin = manager.pluginDescriptor();
                // 4. 插件负责把 key set 转成 descriptor；宿主只做 DTO 映射，不解析 JWK/X.509。
                List<SigningKeyResp> keys = manager.listKeys().stream()
                        // 5. 转成管理面 DTO：只保留公钥/证书和元数据，私钥字段不会进入视图。
                        .map(SigningKeyResp::from)
                        .toList();
                // 6. 组合插件描述、插件展示名和密钥列表，形成页面可直接消费的结构。
                views.add(new SigningKeyPluginResp(
                        plugin.pluginId(),
                        pluginDisplayName(plugin.pluginId()),
                        plugin.scope(),
                        plugin.displayName(),
                        plugin.algorithm(),
                        plugin.publicationPath(),
                        keys));
            } catch (SigningKeyException e) {
                // 7. 任一插件状态损坏时整体失败：不能只展示一半密钥，否则管理员可能误判当前签名密钥。
                throw map(e);
            }
        }
        return views;
    }

    /**
     * 生成一把 NEXT 密钥。
     *
     * @param pluginId 插件标识
     * @return 新密钥视图
     * @throws BusinessException 插件或状态不允许时抛出
     */
    public SigningKeyResp rotate(String pluginId) {
        return execute("ROTATE", pluginId, null, null, false,
                ApplicationPluginSigningKeyManager::rotate);
    }

    /**
     * 激活 NEXT 密钥。
     *
     * @param pluginId 插件标识
     * @param keyId 密钥标识
     * @return 激活后的密钥视图
     * @throws BusinessException 插件、密钥或状态不允许时抛出
     */
    public SigningKeyResp activate(String pluginId, String keyId) {
        return execute("ACTIVATE", pluginId, keyId, null, false,
                manager -> manager.activate(keyId));
    }

    /**
     * 停用 NEXT 或 RETIRED 密钥。
     *
     * @param pluginId 插件标识
     * @param keyId 密钥标识
     * @return 停用后的密钥视图
     * @throws BusinessException 插件、密钥或状态不允许时抛出
     */
    public SigningKeyResp disable(String pluginId, String keyId) {
        return execute("DISABLE", pluginId, keyId, null, false,
                manager -> manager.disable(keyId));
    }

    /**
     * 销毁 DISABLED 密钥并删除私钥材料。
     *
     * @param pluginId 插件标识
     * @param keyId 密钥标识
     * @return 销毁后的密钥视图
     * @throws BusinessException 插件、密钥或状态不允许时抛出
     */
    public SigningKeyResp destroy(String pluginId, String keyId) {
        return execute("DESTROY", pluginId, keyId, null, false,
                manager -> manager.destroy(keyId));
    }

    /**
     * 紧急轮转：使用 NEXT 或生成新密钥，立即激活并停用旧 ACTIVE。
     *
     * @param pluginId 插件标识
     * @param reason 紧急原因
     * @return 新 ACTIVE 密钥视图
     * @throws BusinessException 原因缺失或状态不允许时抛出
     */
    public SigningKeyResp emergencyRotate(String pluginId, String reason) {
        // 原因必填：这是审计和泄露事件定级的最小信息，缺少原因不能执行不可逆的旧密钥停用。
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(SigningKeyErrors.REASON_REQUIRED, ErrorCategory.VALIDATION,
                    "reason: REQUIRED");
        }
        return execute("EMERGENCY_ROTATE", pluginId, null, reason, true,
                manager -> manager.emergencyRotate(reason));
    }

    private SigningKeyResp execute(String action,
                                   String pluginId,
                                   String keyId,
                                   String reason,
                                   boolean emergency,
                                   Function<ApplicationPluginSigningKeyManager, SigningKeyDescriptor> operation) {
        // 1. 先按 pluginId 找到插件密钥管理器；找不到说明插件未加载或未实现密钥管理契约。
        ApplicationPluginSigningKeyManager manager = manager(pluginId);
        try {
            // 2. 调用插件执行真正的状态变更；宿主不碰私钥材料，也不解释 JWK/X.509。
            SigningKeyDescriptor descriptor = operation.apply(manager);
            // 3. 成功后记录审计，并把插件 descriptor 映射为管理面 DTO。
            audit(action, pluginId, descriptor.keyId(), "SUCCESS", reason, emergency);
            return SigningKeyResp.from(descriptor);
        } catch (BusinessException e) {
            // 4. 业务错误记录稳定错误码，便于审计定位。
            audit(action, pluginId, keyId, "FAILED", e.getCode(), false);
            throw e;
        } catch (SigningKeyException e) {
            // 5. 插件契约错误映射为宿主稳定错误码；日志只记错误码，不记密钥材料。
            audit(action, pluginId, keyId, "FAILED", e.getError().code(), false);
            throw map(e);
        } catch (RuntimeException e) {
            // 6. 未预期异常不吞掉，交给全局异常处理；审计先记录 INTERNAL_ERROR。
            audit(action, pluginId, keyId, "FAILED", "INTERNAL_ERROR", false);
            throw e;
        }
    }

    private ApplicationPluginSigningKeyManager manager(String pluginId) {
        ApplicationPluginSigningKeyManager manager = keyManagers.get(pluginId);
        if (manager == null) {
            // 插件未加载时返回 404，而不是 500；管理页面据此显示“插件不可用”。
            throw new BusinessException(SigningKeyErrors.PLUGIN_NOT_FOUND, ErrorCategory.NOT_FOUND,
                    "pluginId: " + pluginId);
        }
        return manager;
    }

    private List<ApplicationPluginSigningKeyManager> sortedManagers() {
        return keyManagers.values().stream()
                .sorted(Comparator.comparing(manager -> pluginDisplayName(manager.pluginId())))
                .toList();
    }

    private String pluginDisplayName(String pluginId) {
        return pluginRegistry.findByApplicationPluginId(pluginId)
                .map(ApplicationPlugin::displayName)
                .orElse(pluginId);
    }

    private BusinessException map(SigningKeyException exception) {
        // 把插件契约错误映射为宿主稳定错误码；错误类别决定 HTTP 状态和日志级别。
        SigningKeyError error = exception.getError();
        return switch (error) {
            case NOT_FOUND -> new BusinessException(SigningKeyErrors.NOT_FOUND,
                    ErrorCategory.NOT_FOUND, exception.getMessage());
            case STATE_CONFLICT -> new BusinessException(SigningKeyErrors.STATE_CONFLICT,
                    ErrorCategory.BUSINESS, exception.getMessage());
            case OPERATION_NOT_ALLOWED -> new BusinessException(SigningKeyErrors.OPERATION_NOT_ALLOWED,
                    ErrorCategory.BUSINESS, exception.getMessage());
            // INVALID_STATE 归为系统故障：对外只返回通用文案，避免泄露 key set 内部结构。
            case INVALID_STATE -> new BusinessException(SigningKeyErrors.INVALID_STATE,
                    ErrorCategory.SYSTEM, "Signing key state is invalid");
        };
    }

    private void audit(String action,
                       String pluginId,
                       String keyId,
                       String result,
                       String detail,
                       boolean emergency) {
        // 紧急操作和失败按 WARN 记录，便于安全审计和告警；常规成功操作按 INFO 记录。
        // detail 只放原因或错误码，绝不写私钥、JWK 参数或证书私钥。
        if (emergency || "FAILED".equals(result)) {
            log.warn("signing-key action={} pluginId={} keyId={} result={} detail={}",
                    action, pluginId, keyId, result, detail);
            return;
        }
        log.info("signing-key action={} pluginId={} keyId={} result={} detail={}",
                action, pluginId, keyId, result, detail);
    }
}
