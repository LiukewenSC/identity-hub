package com.example.logindemo.repository;

import com.example.logindemo.model.ExternalIdentity;

import java.util.Optional;

/**
 * 外部身份绑定仓储。
 *
 * @author kewen
 * @since 2026-12-05
 */
public interface ExternalIdentityRepository {

    /** 保存一条外部主体到本地账号的显式绑定。 */
    void save(ExternalIdentity identity);

    /** 按认证源、issuer 与外部主体标识查询唯一绑定。 */
    Optional<ExternalIdentity> findByAuthIdAndIssuerAndSub(String authId, String issuer, String sub);
}
