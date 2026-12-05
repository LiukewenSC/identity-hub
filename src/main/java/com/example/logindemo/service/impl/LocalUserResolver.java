package com.example.logindemo.service.impl;

import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.UdAccountRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 本地用户解析服务：把 OIDC sub 或 SAML NameID 按实例配置映射到本地账号字段。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class LocalUserResolver {

    /** 本地账号仓储。 */
    private final UdAccountRepository udAccountRepository;

    public LocalUserResolver(UdAccountRepository udAccountRepository) {
        this.udAccountRepository = udAccountRepository;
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
