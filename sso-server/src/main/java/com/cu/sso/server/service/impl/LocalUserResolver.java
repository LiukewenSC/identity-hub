package com.cu.sso.server.service.impl;

import com.cu.sso.plugin.core.host.UserDirectory;
import com.cu.sso.plugin.core.model.AuthSource;
import com.cu.sso.plugin.core.model.AuthenticatedPrincipal;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.EnterpriseAuth;
import com.cu.sso.server.model.UdAccount;
import com.cu.sso.server.repository.EnterpriseAuthRepository;
import com.cu.sso.server.repository.UdAccountRepository;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * 本地用户解析服务：把 OIDC sub 或 SAML NameID 按实例配置映射到本地账号字段。
 * 作为宿主侧 UserDirectory 契约的实现，映射字段属于宿主内部知识，不下发给插件。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class LocalUserResolver implements UserDirectory {

    /** 本地账号仓储。 */
    private final UdAccountRepository udAccountRepository;

    /** 认证源实例仓储，用于取该实例配置的本地映射字段。 */
    private final EnterpriseAuthRepository enterpriseAuthRepository;

    public LocalUserResolver(UdAccountRepository udAccountRepository,
                             EnterpriseAuthRepository enterpriseAuthRepository) {
        this.udAccountRepository = udAccountRepository;
        this.enterpriseAuthRepository = enterpriseAuthRepository;
    }

    /** 按实例配置的映射字段解析本地账号，只返回插件可见的身份引用。 */
    @Override
    public Optional<AuthenticatedPrincipal> resolve(AuthSource authSource, String externalSubject) {
        EnterpriseAuth auth = enterpriseAuthRepository
                .findByEnterpriseAuthId(authSource.getEnterpriseAuthId())
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_SOURCE_NOT_FOUND));
        UdAccount account = resolve(externalSubject, auth.getUserFieldMapping());
        return Optional.of(new AuthenticatedPrincipal(
                account.getUuid(), account.getUsername(), account.getDisplayName()));
    }

    /** 按白名单字段解析本地账号；非法配置或未命中账号时拒绝认证。 */
    public UdAccount resolve(String sub, String userFieldMapping) {
        if (sub == null || sub.isBlank() || userFieldMapping == null) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_FAILED);
        }
        Optional<UdAccount> account = switch (userFieldMapping) {
            case "username" -> udAccountRepository.findByUsername(sub);
            case "uuid", "id" -> udAccountRepository.findByUuid(sub);
            case "email" -> udAccountRepository.findByEmail(sub);
            case "phone" -> udAccountRepository.findByPhone(sub);
            default -> throw new BusinessException(ErrorCode.INVALID_AUTH_SOURCE_CONFIG);
        };
        return account.orElseThrow(() -> new BusinessException(ErrorCode.AUTHENTICATION_FAILED));
    }
}
