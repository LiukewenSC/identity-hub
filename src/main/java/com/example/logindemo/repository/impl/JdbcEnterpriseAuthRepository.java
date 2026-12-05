package com.example.logindemo.repository.impl;

import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.repository.EnterpriseAuthRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * 认证源仓储的 JdbcClient 实现：查询 enterprise_auth 表；
 * findAll 只返回 enabled=1 的记录，并按 display_order 升序。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Repository
public class JdbcEnterpriseAuthRepository implements EnterpriseAuthRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcEnterpriseAuthRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 仅返回停用过滤后的认证源，按 display_order 升序。 */
    @Override
    public List<EnterpriseAuth> findAll() {
        return jdbcClient.sql("SELECT * FROM enterprise_auth WHERE enabled = 1 ORDER BY display_order")
                .query((rs, rowNum) -> mapRow(rs))
                .list();
    }

    @Override
    public Optional<EnterpriseAuth> findByEnterpriseAuthId(String enterpriseAuthId) {
        return jdbcClient.sql("SELECT * FROM enterprise_auth WHERE enterprise_auth_id = :id")
                .param("id", enterpriseAuthId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public Optional<EnterpriseAuth> findByEnterpriseAuthUuid(String enterpriseAuthUuid) {
        return jdbcClient.sql("SELECT * FROM enterprise_auth WHERE enterprise_auth_uuid = :uuid")
                .param("uuid", enterpriseAuthUuid)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public void updateAuthPluginAttributes(String enterpriseAuthId, String authPluginAttributes) {
        jdbcClient.sql("UPDATE enterprise_auth SET auth_plugin_attributes = :attributes WHERE enterprise_auth_id = :id")
                .param("attributes", authPluginAttributes)
                .param("id", enterpriseAuthId)
                .update();
    }

    /** 把 enterprise_auth 行映射为实体。 */
    private EnterpriseAuth mapRow(ResultSet rs) throws SQLException {
        EnterpriseAuth auth = new EnterpriseAuth();
        auth.setEnterpriseAuthUuid(rs.getString("enterprise_auth_uuid"));
        auth.setEnterpriseAuthId(rs.getString("enterprise_auth_id"));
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
