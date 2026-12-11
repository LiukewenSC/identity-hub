package com.cu.identityhub.plugin.application.oauth2.support;

import java.util.Optional;

/**
 * 授权码 Store：写入、只读查询与一次性消费。
 *
 * <p>授权码按应用插件隔离，查询和消费都必须携带签发时的插件标识。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public interface OAuth2AuthorizationCodeStore {

    /** 写入授权码。 */
    void save(OAuth2AuthorizationCode code);

    /** 只读查询未过期的授权码；不消费，用于兑换前的绑定校验。 */
    Optional<OAuth2AuthorizationCode> find(String code, String applicationPluginId);

    /** 原子消费未过期的授权码；不存在、已过期或已被消费返回空。 */
    Optional<OAuth2AuthorizationCode> consume(String code, String applicationPluginId);
}
