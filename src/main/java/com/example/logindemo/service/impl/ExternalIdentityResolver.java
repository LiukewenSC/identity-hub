package com.example.logindemo.service.impl;

import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.ExternalIdentity;
import com.example.logindemo.model.UdAccount;
import com.example.logindemo.repository.ExternalIdentityRepository;
import com.example.logindemo.repository.UdAccountRepository;
import org.springframework.stereotype.Service;

/**
 * 外部身份解析服务：通过显式绑定把 issuer 与 sub 映射到本地账号。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class ExternalIdentityResolver {

    /** 外部身份绑定仓储。 */
    private final ExternalIdentityRepository externalIdentityRepository;

    /** 本地账号仓储。 */
    private final UdAccountRepository udAccountRepository;

    public ExternalIdentityResolver(ExternalIdentityRepository externalIdentityRepository,
                                    UdAccountRepository udAccountRepository) {
        this.externalIdentityRepository = externalIdentityRepository;
        this.udAccountRepository = udAccountRepository;
    }

    /** 解析唯一绑定并返回本地账号，未绑定或账号不存在时拒绝。 */
    public UdAccount resolve(String authId, String issuer, String sub) {
        ExternalIdentity identity = externalIdentityRepository
                .findByAuthIdAndIssuerAndSub(authId, issuer, sub)
                .orElseThrow(() -> new BusinessException(ErrorCode.EXTERNAL_IDENTITY_NOT_BOUND));
        return udAccountRepository.findByUuid(identity.getUserUuid())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }
}
