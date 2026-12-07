package com.cu.sso.application.oauth2.support;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 授权码仓储的 JdbcClient 实现：调用方事务内先 SELECT 再 DELETE，
 * 保证同一授权码只有一个请求能成功消费。当前由 OAuth2TokenEndpointService
 * 的事务边界覆盖；仓储自身不是 Spring Bean，不能依赖方法级事务注解。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class JdbcOAuth2AuthorizationCodeRepository implements OAuth2AuthorizationCodeRepository {

    /** JDBC 客户端。 */
    private final JdbcClient jdbcClient;

    public JdbcOAuth2AuthorizationCodeRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 写入授权码记录，供 token 端点一次性消费。 */
    @Override
    public void save(OAuth2AuthorizationCode code) {
        jdbcClient.sql("""
                        INSERT INTO application_authorization_code
                          (code, application_plugin_id, client_id, ud_account_uuid, redirect_uri,
                           state, session_id, protocol_data, created_at, expires_at)
                        VALUES
                          (:code, :pluginId, :clientId, :userUuid, :redirectUri,
                           :state, :sessionId, :protocolData, :createdAt, :expiresAt)
                        """)
                .param("code", code.getCode())
                .param("pluginId", code.getApplicationPluginId())
                .param("clientId", code.getClientId())
                .param("userUuid", code.getUdAccountUuid())
                .param("redirectUri", code.getRedirectUri())
                .param("state", code.getState())
                .param("sessionId", code.getSessionId())
                .param("protocolData", code.getProtocolData())
                .param("createdAt", code.getCreatedAt())
                .param("expiresAt", code.getExpiresAt())
                .update();
    }

    /** 查询未过期授权码并立即删除；调用方事务保证原子性。 */
    @Override
    public Optional<OAuth2AuthorizationCode> consume(String code) {
        long now = Instant.now().getEpochSecond();
        Optional<OAuth2AuthorizationCode> result = jdbcClient.sql("""
                        SELECT * FROM application_authorization_code
                        WHERE code = :code AND expires_at > :now
                        """)
                .param("code", code)
                .param("now", now)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();

        if (result.isPresent()) {
            jdbcClient.sql("DELETE FROM application_authorization_code WHERE code = :code")
                    .param("code", code)
                    .update();
        }
        return result;
    }

    /** 把授权码表行映射为插件模型。 */
    private OAuth2AuthorizationCode mapRow(ResultSet rs) throws SQLException {
        OAuth2AuthorizationCode code = new OAuth2AuthorizationCode();
        code.setCode(rs.getString("code"));
        code.setApplicationPluginId(rs.getString("application_plugin_id"));
        code.setClientId(rs.getString("client_id"));
        code.setUdAccountUuid(rs.getString("ud_account_uuid"));
        code.setRedirectUri(rs.getString("redirect_uri"));
        code.setState(rs.getString("state"));
        code.setSessionId(rs.getString("session_id"));
        code.setProtocolData(rs.getString("protocol_data"));
        code.setCreatedAt(rs.getLong("created_at"));
        code.setExpiresAt(rs.getLong("expires_at"));
        return code;
    }
}
