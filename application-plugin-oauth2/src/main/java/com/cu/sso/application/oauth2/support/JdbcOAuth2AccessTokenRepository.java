package com.cu.sso.application.oauth2.support;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * access token 仓储的 JdbcClient 实现。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class JdbcOAuth2AccessTokenRepository implements OAuth2AccessTokenRepository {

    /** JDBC 客户端。 */
    private final JdbcClient jdbcClient;

    public JdbcOAuth2AccessTokenRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 写入 access token 记录。 */
    @Override
    public void save(OAuth2AccessToken token) {
        jdbcClient.sql("""
                        INSERT INTO application_access_token
                          (token, application_plugin_id, client_id, ud_account_uuid, scope, created_at, expires_at)
                        VALUES
                          (:token, :pluginId, :clientId, :userUuid, :scope, :createdAt, :expiresAt)
                        """)
                .param("token", token.getToken())
                .param("pluginId", token.getApplicationPluginId())
                .param("clientId", token.getClientId())
                .param("userUuid", token.getUdAccountUuid())
                .param("scope", token.getScope())
                .param("createdAt", token.getCreatedAt())
                .param("expiresAt", token.getExpiresAt())
                .update();
    }

    /** 按插件标识查询未过期 token，隔离不同应用插件的令牌。 */
    @Override
    public Optional<OAuth2AccessToken> findValid(String token, String applicationPluginId) {
        long now = Instant.now().getEpochSecond();
        return jdbcClient.sql("""
                        SELECT * FROM application_access_token
                        WHERE token = :token
                          AND application_plugin_id = :pluginId
                          AND expires_at > :now
                        """)
                .param("token", token)
                .param("pluginId", applicationPluginId)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 把 access token 表行映射为插件模型。 */
    private OAuth2AccessToken mapRow(ResultSet rs) throws SQLException {
        OAuth2AccessToken token = new OAuth2AccessToken();
        token.setToken(rs.getString("token"));
        token.setApplicationPluginId(rs.getString("application_plugin_id"));
        token.setClientId(rs.getString("client_id"));
        token.setUdAccountUuid(rs.getString("ud_account_uuid"));
        token.setScope(rs.getString("scope"));
        token.setCreatedAt(rs.getLong("created_at"));
        token.setExpiresAt(rs.getLong("expires_at"));
        return token;
    }
}
