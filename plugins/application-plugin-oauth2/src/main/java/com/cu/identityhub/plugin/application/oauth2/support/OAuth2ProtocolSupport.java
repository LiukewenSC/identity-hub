package com.cu.identityhub.plugin.application.oauth2.support;

import com.cu.identityhub.core.cache.Cache;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * OAuth2 授权码与 access token 的共享协议支持：OAuth2 与 OIDC 插件共用，
 * 短期协议状态写入宿主提供的 scoped cache，不进入业务数据库。
 *
 * <p>授权码与 token 都带绝对 TTL；授权码消费使用缓存原子 {@code getAndDelete}，
 * 不依赖数据库事务。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2ProtocolSupport {

    /** 授权码 Store。 */
    private final OAuth2AuthorizationCodeStore authorizationCodeStore;

    /** access token Store。 */
    private final OAuth2AccessTokenStore accessTokenStore;

    /** 授权码有效期（秒）。 */
    private final int authorizationCodeTtlSeconds;

    /** access token 有效期（秒）。 */
    private final int accessTokenTtlSeconds;

    /**
     * 构造协议支持。
     *
     * @param cache 绑定到 OAuth2 协议支持命名空间的缓存
     * @param authorizationCodeTtlSeconds 授权码有效期（秒）
     * @param accessTokenTtlSeconds access token 有效期（秒）
     */
    public OAuth2ProtocolSupport(Cache cache,
                                 int authorizationCodeTtlSeconds,
                                 int accessTokenTtlSeconds) {
        this.authorizationCodeStore = new CacheOAuth2AuthorizationCodeStore(cache);
        this.accessTokenStore = new CacheOAuth2AccessTokenStore(cache);
        this.authorizationCodeTtlSeconds = authorizationCodeTtlSeconds;
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    /** 签发一次性授权码。 */
    public String issueAuthorizationCode(String applicationPluginId,
                                         String clientId,
                                         long userId,
                                         String redirectUri,
                                         String state,
                                         String sessionId,
                                         String protocolData) {
        String code = "CO_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();
        OAuth2AuthorizationCode record = new OAuth2AuthorizationCode();
        record.setCode(code);
        record.setApplicationPluginId(applicationPluginId);
        record.setClientId(clientId);
        record.setUserId(userId);
        record.setRedirectUri(redirectUri);
        record.setState(state);
        record.setSessionId(sessionId);
        record.setProtocolData(protocolData == null || protocolData.isBlank() ? "{}" : protocolData);
        record.setCreatedAt(now);
        record.setExpiresAt(now + authorizationCodeTtlSeconds);
        authorizationCodeStore.save(record);
        return code;
    }

    /** 只读查询授权码；不存在、过期或不属于该插件返回空。 */
    public Optional<OAuth2AuthorizationCode> findAuthorizationCode(String code, String applicationPluginId) {
        return authorizationCodeStore.find(code, applicationPluginId);
    }

    /** 消费授权码；不存在、过期、已被使用或不属于该插件返回空。 */
    public Optional<OAuth2AuthorizationCode> consumeAuthorizationCode(String code, String applicationPluginId) {
        return authorizationCodeStore.consume(code, applicationPluginId);
    }

    /** 为已消费的授权码签发 access token。 */
    public OAuth2AccessToken issueAccessToken(String applicationPluginId,
                                              String clientId,
                                              long userId,
                                              String scope) {
        String token = "AT_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();
        OAuth2AccessToken record = new OAuth2AccessToken();
        record.setToken(token);
        record.setApplicationPluginId(applicationPluginId);
        record.setClientId(clientId);
        record.setUserId(userId);
        record.setScope(scope);
        record.setCreatedAt(now);
        record.setExpiresAt(now + accessTokenTtlSeconds);
        accessTokenStore.save(record);
        return record;
    }

    /** 查询未过期的 access token。 */
    public Optional<OAuth2AccessToken> findValidAccessToken(String token, String applicationPluginId) {
        return accessTokenStore.findValid(token, applicationPluginId);
    }

    public int getAuthorizationCodeTtlSeconds() {
        return authorizationCodeTtlSeconds;
    }

    public int getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }
}
