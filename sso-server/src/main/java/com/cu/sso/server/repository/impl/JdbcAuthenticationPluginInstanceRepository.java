package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * 认证源仓储的 JdbcClient 实现：查询 authentication_plugin_instance 表；
 * findAll 只返回 enabled=1 的记录，并按 display_order 升序。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class JdbcAuthenticationPluginInstanceRepository implements AuthenticationPluginInstanceRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcAuthenticationPluginInstanceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 仅返回停用过滤后的认证源，按 display_order 升序。 */
    @Override
    public List<AuthenticationPluginInstance> findAll() {
        return jdbcClient.sql("SELECT * FROM authentication_plugin_instance WHERE enabled = 1 ORDER BY display_order")
                .query((rs, rowNum) -> mapRow(rs))
                .list();
    }

    @Override
    public Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceId(String authenticationPluginInstanceId) {
        return jdbcClient.sql("SELECT * FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = :id")
                .param("id", authenticationPluginInstanceId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public Optional<AuthenticationPluginInstance> findByAuthenticationPluginInstanceUuid(String authenticationPluginInstanceUuid) {
        return jdbcClient.sql("SELECT * FROM authentication_plugin_instance WHERE authentication_plugin_instance_uuid = :uuid")
                .param("uuid", authenticationPluginInstanceUuid)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public void updateAuthPluginAttributes(String authenticationPluginInstanceId, String authPluginAttributes) {
        jdbcClient.sql("UPDATE authentication_plugin_instance SET auth_plugin_attributes = :attributes WHERE authentication_plugin_instance_id = :id")
                .param("attributes", authPluginAttributes)
                .param("id", authenticationPluginInstanceId)
                .update();
    }

    /** 把 authentication_plugin_instance 行映射为实体。 */
    private AuthenticationPluginInstance mapRow(ResultSet rs) throws SQLException {
        AuthenticationPluginInstance auth = new AuthenticationPluginInstance();
        auth.setAuthenticationPluginInstanceUuid(rs.getString("authentication_plugin_instance_uuid"));
        auth.setAuthenticationPluginInstanceId(rs.getString("authentication_plugin_instance_id"));
        auth.setAuthenticationPluginId(rs.getString("authentication_plugin_id"));
        auth.setName(rs.getString("name"));
        auth.setSecurityLevel(rs.getInt("security_level"));
        auth.setEnabled(rs.getInt("enabled") == 1);
        auth.setDisplayOrder(rs.getInt("display_order"));
        auth.setAuthPluginAttributes(rs.getString("auth_plugin_attributes"));
        auth.setUserFieldMapping(rs.getString("user_field_mapping"));
        return auth;
    }
}
