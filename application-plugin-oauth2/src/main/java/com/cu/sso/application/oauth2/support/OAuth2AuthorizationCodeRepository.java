package com.cu.sso.application.oauth2.support;

import java.util.Optional;

/**
 * 授权码仓储：写入与一次性消费。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface OAuth2AuthorizationCodeRepository {

    /** 写入授权码。 */
    void save(OAuth2AuthorizationCode code);

    /** 在事务内消费未过期的授权码；不存在或已过期返回空。 */
    Optional<OAuth2AuthorizationCode> consume(String code);
}
