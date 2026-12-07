package com.cu.sso.application.oauth2.support;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * OAuth2 授权码与 access token 的共享协议支持：OAuth2 与 OIDC 插件共用，
 * 通过宿主 DataSource 访问插件私有表。
 *
 * <p>这些表由插件在启动时自建；宿主 schema.sql 不包含它们。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class OAuth2ProtocolSupport {

    /** 授权码仓储。 */
    private final OAuth2AuthorizationCodeRepository authorizationCodeRepository;

    /** access token 仓储。 */
    private final OAuth2AccessTokenRepository accessTokenRepository;

    /** 授权码有效期（秒）。 */
    private final int authorizationCodeTtlSeconds;

    /** access token 有效期（秒）。 */
    private final int accessTokenTtlSeconds;

    public OAuth2ProtocolSupport(DataSource dataSource,
                                 int authorizationCodeTtlSeconds,
                                 int accessTokenTtlSeconds) {
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        this.authorizationCodeRepository = new JdbcOAuth2AuthorizationCodeRepository(jdbcClient);
        this.accessTokenRepository = new JdbcOAuth2AccessTokenRepository(jdbcClient);
        this.authorizationCodeTtlSeconds = authorizationCodeTtlSeconds;
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
        initialize(jdbcClient);
    }

    /** 签发一次性授权码。 */
    public String issueAuthorizationCode(String applicationPluginId,
                                         String clientId,
                                         String userUuid,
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
        record.setUdAccountUuid(userUuid);
        record.setRedirectUri(redirectUri);
        record.setState(state);
        record.setSessionId(sessionId);
        record.setProtocolData(protocolData == null || protocolData.isBlank() ? "{}" : protocolData);
        record.setCreatedAt(now);
        record.setExpiresAt(now + authorizationCodeTtlSeconds);
        authorizationCodeRepository.save(record);
        return code;
    }

    /** 消费授权码；不存在、过期或已被使用返回空。 */
    public Optional<OAuth2AuthorizationCode> consumeAuthorizationCode(String code) {
        return authorizationCodeRepository.consume(code);
    }

    /** 为已消费的授权码签发 access token。 */
    public OAuth2AccessToken issueAccessToken(String applicationPluginId,
                                              String clientId,
                                              String userUuid,
                                              String scope) {
        String token = "AT_" + UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();
        OAuth2AccessToken record = new OAuth2AccessToken();
        record.setToken(token);
        record.setApplicationPluginId(applicationPluginId);
        record.setClientId(clientId);
        record.setUdAccountUuid(userUuid);
        record.setScope(scope);
        record.setCreatedAt(now);
        record.setExpiresAt(now + accessTokenTtlSeconds);
        accessTokenRepository.save(record);
        return record;
    }

    /** 查询未过期的 access token。 */
    public Optional<OAuth2AccessToken> findValidAccessToken(String token, String applicationPluginId) {
        return accessTokenRepository.findValid(token, applicationPluginId);
    }

    public int getAuthorizationCodeTtlSeconds() {
        return authorizationCodeTtlSeconds;
    }

    public int getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }

    /** 建插件私有表；表不依赖宿主表，避免建表顺序耦合。 */
    private void initialize(JdbcClient jdbcClient) {
        jdbcClient.sql("""
                CREATE TABLE IF NOT EXISTS application_authorization_code (
                  code TEXT PRIMARY KEY,
                  application_plugin_id TEXT NOT NULL,
                  client_id TEXT NOT NULL,
                  ud_account_uuid TEXT NOT NULL,
                  redirect_uri TEXT NOT NULL,
                  state TEXT,
                  session_id TEXT,
                  protocol_data TEXT NOT NULL DEFAULT '{}',
                  created_at INTEGER NOT NULL,
                  expires_at INTEGER NOT NULL
                )
                """).update();
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_application_authorization_code_expires_at
                  ON application_authorization_code(expires_at)
                """).update();
        jdbcClient.sql("""
                CREATE TABLE IF NOT EXISTS application_access_token (
                  token TEXT PRIMARY KEY,
                  application_plugin_id TEXT NOT NULL,
                  client_id TEXT NOT NULL,
                  ud_account_uuid TEXT NOT NULL,
                  scope TEXT,
                  created_at INTEGER NOT NULL,
                  expires_at INTEGER NOT NULL
                )
                """).update();
        jdbcClient.sql("""
                CREATE INDEX IF NOT EXISTS idx_application_access_token_expires_at
                  ON application_access_token(expires_at)
                """).update();
    }
}
