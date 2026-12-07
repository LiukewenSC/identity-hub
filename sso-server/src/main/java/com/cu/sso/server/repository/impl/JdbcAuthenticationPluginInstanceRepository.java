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

    /** 仅返回启用的认证源，按 display_order 升序。 */
    @Override
    public List<AuthenticationPluginInstance> findAll() {
        return jdbcClient.sql("SELECT * FROM authentication_plugin_instance WHERE enabled = 1 ORDER BY display_order")
                .query((rs, rowNum) -> mapRow(rs))
                .list();
    }

    /** 管理面使用：返回全部认证源（含禁用）。 */
    @Override
    public List<AuthenticationPluginInstance> findAllIncludingDisabled() {
        return jdbcClient.sql("SELECT * FROM authentication_plugin_instance ORDER BY display_order, name")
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

    /** 新增认证源实例；UUID、业务 ID、插件 ID 由服务层生成/校验后传入。 */
    @Override
    public void insert(AuthenticationPluginInstance instance) {
        jdbcClient.sql("""
                        INSERT INTO authentication_plugin_instance
                          (authentication_plugin_instance_uuid, authentication_plugin_instance_id, authentication_plugin_id,
                           name, security_level, enabled, display_order, auth_plugin_attributes, user_field_mapping)
                        VALUES
                          (:uuid, :instanceId, :pluginId, :name, :securityLevel, :enabled, :displayOrder, :attributes, :mapping)
                        """)
                .param("uuid", instance.getAuthenticationPluginInstanceUuid())
                .param("instanceId", instance.getAuthenticationPluginInstanceId())
                .param("pluginId", instance.getAuthenticationPluginId())
                .param("name", instance.getName())
                .param("securityLevel", instance.getSecurityLevel())
                .param("enabled", instance.isEnabled() ? 1 : 0)
                .param("displayOrder", instance.getDisplayOrder())
                .param("attributes", instance.getAuthPluginAttributes())
                .param("mapping", instance.getUserFieldMapping())
                .update();
    }

    /** 按 UUID 更新可变字段；业务 ID 与插件 ID 不在此 SQL 中，确保身份字段不可变。 */
    @Override
    public void update(AuthenticationPluginInstance instance) {
        jdbcClient.sql("""
                        UPDATE authentication_plugin_instance
                        SET name = :name,
                            security_level = :securityLevel,
                            enabled = :enabled,
                            display_order = :displayOrder,
                            auth_plugin_attributes = :attributes,
                            user_field_mapping = :mapping
                        WHERE authentication_plugin_instance_uuid = :uuid
                        """)
                .param("name", instance.getName())
                .param("securityLevel", instance.getSecurityLevel())
                .param("enabled", instance.isEnabled() ? 1 : 0)
                .param("displayOrder", instance.getDisplayOrder())
                .param("attributes", instance.getAuthPluginAttributes())
                .param("mapping", instance.getUserFieldMapping())
                .param("uuid", instance.getAuthenticationPluginInstanceUuid())
                .update();
    }

    /** 只更新 enabled 列，避免启停操作误改配置。 */
    @Override
    public void updateEnabled(String authenticationPluginInstanceId, boolean enabled) {
        jdbcClient.sql("UPDATE authentication_plugin_instance SET enabled = :enabled WHERE authentication_plugin_instance_id = :id")
                .param("enabled", enabled ? 1 : 0)
                .param("id", authenticationPluginInstanceId)
                .update();
    }

    /** 硬删除；历史轨迹保留字符串引用，不依赖外键级联。 */
    @Override
    public void deleteByInstanceId(String authenticationPluginInstanceId) {
        jdbcClient.sql("DELETE FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = :id")
                .param("id", authenticationPluginInstanceId)
                .update();
    }

    /** 业务 ID 唯一性检查；创建前由服务层调用。 */
    @Override
    public boolean existsByInstanceId(String authenticationPluginInstanceId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM authentication_plugin_instance WHERE authentication_plugin_instance_id = :id")
                .param("id", authenticationPluginInstanceId)
                .query(Integer.class)
                .single() > 0;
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
