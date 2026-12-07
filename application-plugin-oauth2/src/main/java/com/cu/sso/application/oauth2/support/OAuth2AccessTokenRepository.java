package com.cu.sso.application.oauth2.support;

import java.util.Optional;

/**
 * access token 仓储：写入与按插件标识查询未过期 token。
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface OAuth2AccessTokenRepository {

    /** 写入 access token。 */
    void save(OAuth2AccessToken token);

    /** 按插件标识查询未过期 token。 */
    Optional<OAuth2AccessToken> findValid(String token, String applicationPluginId);
}
