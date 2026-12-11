package com.cu.identityhub.host.authentication.internal.service;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.host.authentication.AuthenticationSourceManagementService;
import com.cu.identityhub.host.authentication.CreateAuthenticationSourceCommand;
import com.cu.identityhub.host.authentication.UpdateAuthenticationSourceCommand;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.error.AuthenticationSourceErrors;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.transaction.annotation.Transactional;

/**
 * 认证源管理服务实现：承载宿主字段校验、唯一性、不可变与用户映射白名单规则；
 * 插件是否已加载及配置 schema 校验由管理端在调用前完成，本类不解释协议语义。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultAuthenticationSourceManagementService implements AuthenticationSourceManagementService {

    /** 实例业务 ID 会进入公开回调路径，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    /** 宿主持有的本地账号映射白名单；工号是稳定对外身份键。 */
    private static final Set<String> USER_FIELD_MAPPINGS = Set.of("employeeNo", "username", "email", "phone");

    /** 认证源实例仓储。 */
    private final AuthenticationPluginInstanceRepository instanceRepository;

    /**
     * 构造管理服务。
     *
     * @param instanceRepository 认证源实例仓储
     */
    public DefaultAuthenticationSourceManagementService(AuthenticationPluginInstanceRepository instanceRepository) {
        this.instanceRepository = instanceRepository;
    }

    @Override
    public List<AuthenticationPluginInstanceBo> listAllIncludingDisabled() {
        return instanceRepository.findAllIncludingDisabled();
    }

    @Override
    public Optional<AuthenticationPluginInstanceBo> findByIdIncludingDisabled(String authenticationPluginInstanceId) {
        return instanceRepository.findByAuthenticationPluginInstanceId(authenticationPluginInstanceId);
    }

    @Override
    @Transactional
    public AuthenticationPluginInstanceBo create(CreateAuthenticationSourceCommand command) {
        String instanceId = requireInstanceId(command.authenticationPluginInstanceId());
        String pluginId = requirePluginId(command.authenticationPluginId());
        String name = requireName(command.name());
        int securityLevel = requireSecurityLevel(command.securityLevel());
        String userFieldMapping = normalizeUserFieldMapping(command.userFieldMapping());

        if (instanceRepository.existsByInstanceId(instanceId)) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_SOURCE_ALREADY_EXISTS,
                    "authenticationPluginInstanceId: ALREADY_EXISTS");
        }

        AuthenticationPluginInstanceBo instance = new AuthenticationPluginInstanceBo();
        instance.setAuthenticationPluginInstanceId(instanceId);
        instance.setAuthenticationPluginId(pluginId);
        instance.setName(name);
        instance.setSecurityLevel(securityLevel);
        instance.setEnabled(command.enabled());
        instance.setDisplayOrder(command.displayOrder());
        instance.setAuthPluginAttributes(command.authPluginAttributes());
        instance.setUserFieldMapping(userFieldMapping);
        instanceRepository.insert(instance);
        return load(instanceId);
    }

    @Override
    @Transactional
    public AuthenticationPluginInstanceBo update(String authenticationPluginInstanceId,
                                                 UpdateAuthenticationSourceCommand command) {
        AuthenticationPluginInstanceBo instance = load(authenticationPluginInstanceId);

        // 身份字段不可变；请求里若带了不同值，直接拒绝而不是静默忽略。
        if (command.requestedAuthenticationPluginInstanceId() != null
                && !command.requestedAuthenticationPluginInstanceId().equals(authenticationPluginInstanceId)) {
            throw fieldError("authenticationPluginInstanceId", "IMMUTABLE");
        }
        if (command.requestedAuthenticationPluginId() != null
                && !command.requestedAuthenticationPluginId().equals(instance.getAuthenticationPluginId())) {
            throw fieldError("authenticationPluginId", "IMMUTABLE");
        }

        // 宿主字段按命令覆盖；未提供的字段保留原值。
        if (command.name() != null) {
            instance.setName(requireName(command.name()));
        }
        if (command.securityLevel() != null) {
            instance.setSecurityLevel(requireSecurityLevel(command.securityLevel()));
        }
        if (command.displayOrder() != null) {
            instance.setDisplayOrder(command.displayOrder());
        }
        if (command.userFieldMapping() != null) {
            instance.setUserFieldMapping(normalizeUserFieldMapping(command.userFieldMapping()));
        }
        if (command.authPluginAttributes() != null) {
            instance.setAuthPluginAttributes(command.authPluginAttributes());
        }

        instanceRepository.update(instance);
        return load(authenticationPluginInstanceId);
    }

    @Override
    @Transactional
    public AuthenticationPluginInstanceBo setEnabled(String authenticationPluginInstanceId, boolean enabled) {
        AuthenticationPluginInstanceBo instance = load(authenticationPluginInstanceId);
        instanceRepository.updateEnabled(instance.getAuthenticationPluginInstanceId(), enabled);
        instance.setEnabled(enabled);
        return instance;
    }

    @Override
    @Transactional
    public void updatePluginAttributes(String authenticationPluginInstanceId, String authPluginAttributes) {
        instanceRepository.updateAuthPluginAttributes(authenticationPluginInstanceId, authPluginAttributes);
    }

    @Override
    @Transactional
    public void delete(String authenticationPluginInstanceId) {
        AuthenticationPluginInstanceBo instance = load(authenticationPluginInstanceId);
        instanceRepository.deleteByInstanceId(instance.getAuthenticationPluginInstanceId());
    }

    /** 按业务标识懒加载；不存在统一映射为 not found 错误。 */
    private AuthenticationPluginInstanceBo load(String instanceId) {
        return instanceRepository.findByAuthenticationPluginInstanceId(instanceId)
                .orElseThrow(() -> new BusinessException(
                        AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND));
    }

    /** 实例业务 ID 会进入公开回调路径，必须是 URL 安全且稳定的。 */
    private String requireInstanceId(String instanceId) {
        if (instanceId == null || !INSTANCE_ID_PATTERN.matcher(instanceId).matches()) {
            throw new BusinessException(AuthenticationSourceErrors.INVALID_AUTHENTICATION_SOURCE_ID,
                    "authenticationPluginInstanceId: INVALID");
        }
        return instanceId;
    }

    /** 插件标识必填（是否已加载由管理端校验）。 */
    private String requirePluginId(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "authenticationPluginId: REQUIRED");
        }
        return pluginId;
    }

    /** 名称必填；这里只做空白校验，长度和展示规则由前端/产品决定。 */
    private String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw fieldError("name", "REQUIRED");
        }
        return name;
    }

    /** 安全等级当前只要求非负，具体业务语义后续再收敛。 */
    private int requireSecurityLevel(int securityLevel) {
        if (securityLevel < 0) {
            throw fieldError("securityLevel", "MUST_BE_NON_NEGATIVE");
        }
        return securityLevel;
    }

    /** 用户映射字段必须落在宿主的本地账号查询白名单内。 */
    private String normalizeUserFieldMapping(String mapping) {
        String normalized = mapping == null || mapping.isBlank() ? "username" : mapping;
        if (!USER_FIELD_MAPPINGS.contains(normalized)) {
            throw fieldError("userFieldMapping", "UNSUPPORTED");
        }
        return normalized;
    }

    /** 字段级错误只携带字段 key 与错误类型，绝不回显提交值。 */
    private BusinessException fieldError(String field, String error) {
        return new BusinessException(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG,
                field + ": " + error);
    }
}
