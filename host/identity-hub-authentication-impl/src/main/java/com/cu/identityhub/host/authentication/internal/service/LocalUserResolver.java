package com.cu.identityhub.host.authentication.internal.service;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticatedPrincipal;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.host.authentication.internal.repository.AuthenticationPluginInstanceRepository;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import java.util.Optional;
import com.cu.identityhub.host.authentication.error.AuthenticationSourceErrors;

/**
 * 外部主体解析服务：把 OIDC sub 或 SAML NameID 按实例配置映射到本地账号字段。
 * 映射字段属于宿主内部知识，不下发给插件；本地账号查询统一委托 user-directory。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class LocalUserResolver implements ExternalIdentityResolver {

    /** 用户身份目录，负责本地账号查询。 */
    private final UserDirectory userDirectory;

    /** 认证源实例仓储，用于取该实例配置的本地映射字段。 */
    private final AuthenticationPluginInstanceRepository instanceRepository;

    public LocalUserResolver(UserDirectory userDirectory,
                             AuthenticationPluginInstanceRepository instanceRepository) {
        this.userDirectory = userDirectory;
        this.instanceRepository = instanceRepository;
    }

    /** 按实例配置的映射字段解析本地账号，只返回插件可见的身份引用。 */
    @Override
    public Optional<AuthenticatedPrincipal> resolve(AuthenticationPluginInstanceView instanceView, String externalSubject) {
        AuthenticationPluginInstanceBo auth = instanceRepository
                .findByAuthenticationPluginInstanceId(instanceView.authenticationPluginInstanceId())
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND));
        return find(externalSubject, auth.getUserFieldMapping())
                .map(account -> new AuthenticatedPrincipal(
                        account.getId(), account.getEmployeeNo(), account.getUsername(), account.getDisplayName()));
    }

    /**
     * 按白名单字段解析本地账号；非法配置拒绝认证，未命中返回空。
     *
     * @throws BusinessException 用户字段映射不在白名单时抛出
     */
    public Optional<UserView> find(String sub, String userFieldMapping) {
        if (sub == null || sub.isBlank() || userFieldMapping == null) {
            return Optional.empty();
        }
        return switch (userFieldMapping) {
            case "employeeNo" -> userDirectory.findByEmployeeNo(sub);
            case "username" -> userDirectory.findByUsername(sub);
            case "email" -> userDirectory.findByEmail(sub);
            case "phone" -> userDirectory.findByPhone(sub);
            default -> throw new BusinessException(AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);
        };
    }

    /** 按白名单字段解析本地账号；未命中或非法配置时拒绝认证。 */
    public UserView resolve(String sub, String userFieldMapping) {
        return find(sub, userFieldMapping)
                .orElseThrow(() -> new BusinessException(AuthenticationPluginErrors.AUTHENTICATION_FAILED));
    }
}
