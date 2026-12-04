package com.example.logindemo.repository.impl;

import com.example.logindemo.model.OAuthApplication;
import com.example.logindemo.repository.OAuthApplicationRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * OAuth2 应用仓储的 JdbcClient 实现：查询 oauth_application 表。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class JdbcOAuthApplicationRepository implements OAuthApplicationRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcOAuthApplicationRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<OAuthApplication> findByClientId(String clientId) {
        return jdbcClient.sql("SELECT * FROM oauth_application WHERE client_id = :clientId")
                .param("clientId", clientId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public Optional<OAuthApplication> findByApplicationId(String applicationId) {
        return jdbcClient.sql("SELECT * FROM oauth_application WHERE application_id = :applicationId")
                .param("applicationId", applicationId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 把 oauth_application 行映射为实体。 */
    private OAuthApplication mapRow(ResultSet rs) throws SQLException {
        OAuthApplication app = new OAuthApplication();
        app.setApplicationId(rs.getString("application_id"));
        app.setApplicationName(rs.getString("application_name"));
        app.setClientId(rs.getString("client_id"));
        app.setClientSecret(rs.getString("client_secret"));
        app.setRedirectUri(rs.getString("redirect_uri"));
        app.setCreatedAt(rs.getLong("created_at"));
        return app;
    }
}
