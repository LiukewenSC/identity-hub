package com.example.logindemo.repository;

import com.example.logindemo.model.OAuthCode;

import java.util.Optional;

/**
 * OAuth 授权码仓储：oauth_code 表的写入与一次性消费。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface OAuthCodeRepository {

    /** 保存新授权码。 */
    void save(OAuthCode code);

    /**
     * 原子消费授权码：事务内先 SELECT 再 DELETE；有效且未过期时返回授权码数据，否则返回空。
     */
    Optional<OAuthCode> consumeCode(String code);
}
