package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.ApplicationPluginInstance;
import com.cu.sso.server.repository.ApplicationPluginInstanceRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 应用插件实例仓储的 JdbcClient 实现：管理查询包含禁用实例，
 * 公开授权查询只返回 enabled = 1 的记录。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Repository
public class JdbcApplicationPluginInstanceRepository implements ApplicationPluginInstanceRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcApplicationPluginInstanceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 管理面：返回全部实例（含禁用），按名称和实例标识稳定排序。 */
    @Override
    public List<ApplicationPluginInstance> findAllIncludingDisabled() {
        return jdbcClient.sql("""
                        SELECT * FROM application_plugin_instance
                        ORDER BY name ASC, application_plugin_instance_id ASC
                        """)
                .query((rs, rowNum) -> mapRow(rs))
                .list();
    }

    /** 管理面：按实例业务标识查询，包含禁用实例。 */
    @Override
    public Optional<ApplicationPluginInstance> findByApplicationPluginInstanceIdIncludingDisabled(
            String applicationPluginInstanceId) {
        return jdbcClient.sql("""
                        SELECT * FROM application_plugin_instance
                        WHERE application_plugin_instance_id = :instanceId
                        """)
                .param("instanceId", applicationPluginInstanceId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 公开授权：按实例业务标识查询启用实例。 */
    @Override
    public Optional<ApplicationPluginInstance> findByApplicationPluginInstanceId(String applicationPluginInstanceId) {
        return jdbcClient.sql("""
                        SELECT * FROM application_plugin_instance
                        WHERE application_plugin_instance_id = :instanceId AND enabled = 1
                        """)
                .param("instanceId", applicationPluginInstanceId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 公开授权：按插件标识与实例键查询启用实例。 */
    @Override
    public Optional<ApplicationPluginInstance> findByApplicationPluginIdAndKey(String applicationPluginId,
                                                                               String applicationPluginInstanceKey) {
        return jdbcClient.sql("""
                        SELECT * FROM application_plugin_instance
                        WHERE application_plugin_id = :pluginId
                          AND application_plugin_instance_key = :instanceKey
                          AND enabled = 1
                        """)
                .param("pluginId", applicationPluginId)
                .param("instanceKey", applicationPluginInstanceKey)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 公开授权：返回启用中的默认应用。 */
    @Override
    public Optional<ApplicationPluginInstance> findDefault() {
        return jdbcClient.sql("""
                        SELECT * FROM application_plugin_instance
                        WHERE is_default = 1 AND enabled = 1
                        ORDER BY name ASC, application_plugin_instance_id ASC
                        LIMIT 1
                        """)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    /** 实例业务标识是否已存在。 */
    @Override
    public boolean existsByApplicationPluginInstanceId(String applicationPluginInstanceId) {
        return jdbcClient.sql("""
                        SELECT COUNT(*) FROM application_plugin_instance
                        WHERE application_plugin_instance_id = :instanceId
                        """)
                .param("instanceId", applicationPluginInstanceId)
                .query(Integer.class)
                .single() > 0;
    }

    /** 同一插件下实例键是否已存在。 */
    @Override
    public boolean existsByApplicationPluginIdAndKey(String applicationPluginId,
                                                     String applicationPluginInstanceKey) {
        return jdbcClient.sql("""
                        SELECT COUNT(*) FROM application_plugin_instance
                        WHERE application_plugin_id = :pluginId
                          AND application_plugin_instance_key = :instanceKey
                        """)
                .param("pluginId", applicationPluginId)
                .param("instanceKey", applicationPluginInstanceKey)
                .query(Integer.class)
                .single() > 0;
    }

    /** 插入实例；UUID 由服务层生成。 */
    @Override
    public void insert(ApplicationPluginInstance instance) {
        jdbcClient.sql("""
                        INSERT INTO application_plugin_instance
                          (application_plugin_instance_uuid, application_plugin_instance_id,
                           application_plugin_id, application_plugin_instance_key, name,
                           enabled, is_default, application_plugin_attributes)
                        VALUES
                          (:uuid, :instanceId, :pluginId, :instanceKey, :name,
                           :enabled, :isDefault, :attributes)
                        """)
                .param("uuid", instance.getApplicationPluginInstanceUuid())
                .param("instanceId", instance.getApplicationPluginInstanceId())
                .param("pluginId", instance.getApplicationPluginId())
                .param("instanceKey", instance.getApplicationPluginInstanceKey())
                .param("name", instance.getName())
                .param("enabled", instance.isEnabled() ? 1 : 0)
                .param("isDefault", instance.isDefault() ? 1 : 0)
                .param("attributes", instance.getApplicationPluginAttributes())
                .update();
    }

    /** 更新名称与插件私有配置；身份字段和实例键不可变。 */
    @Override
    public void update(ApplicationPluginInstance instance) {
        jdbcClient.sql("""
                        UPDATE application_plugin_instance
                        SET name = :name,
                            application_plugin_attributes = :attributes
                        WHERE application_plugin_instance_uuid = :uuid
                        """)
                .param("name", instance.getName())
                .param("attributes", instance.getApplicationPluginAttributes())
                .param("uuid", instance.getApplicationPluginInstanceUuid())
                .update();
    }

    /** 只更新 enabled 列。 */
    @Override
    public void updateEnabled(String applicationPluginInstanceId, boolean enabled) {
        jdbcClient.sql("""
                        UPDATE application_plugin_instance
                        SET enabled = :enabled
                        WHERE application_plugin_instance_id = :instanceId
                        """)
                .param("enabled", enabled ? 1 : 0)
                .param("instanceId", applicationPluginInstanceId)
                .update();
    }

    /** 清除当前默认标记。 */
    @Override
    public void clearDefault() {
        jdbcClient.sql("UPDATE application_plugin_instance SET is_default = 0 WHERE is_default = 1").update();
    }

    /** 设置或清除指定实例的默认标记。 */
    @Override
    public void updateDefault(String applicationPluginInstanceId, boolean defaultApplication) {
        jdbcClient.sql("""
                        UPDATE application_plugin_instance
                        SET is_default = :isDefault
                        WHERE application_plugin_instance_id = :instanceId
                        """)
                .param("isDefault", defaultApplication ? 1 : 0)
                .param("instanceId", applicationPluginInstanceId)
                .update();
    }

    /** 硬删除实例。 */
    @Override
    public void deleteByInstanceId(String applicationPluginInstanceId) {
        jdbcClient.sql("""
                        DELETE FROM application_plugin_instance
                        WHERE application_plugin_instance_id = :instanceId
                        """)
                .param("instanceId", applicationPluginInstanceId)
                .update();
    }

    /** 把 application_plugin_instance 行映射为实体。 */
    private ApplicationPluginInstance mapRow(ResultSet rs) throws SQLException {
        ApplicationPluginInstance instance = new ApplicationPluginInstance();
        instance.setApplicationPluginInstanceUuid(rs.getString("application_plugin_instance_uuid"));
        instance.setApplicationPluginInstanceId(rs.getString("application_plugin_instance_id"));
        instance.setApplicationPluginId(rs.getString("application_plugin_id"));
        instance.setApplicationPluginInstanceKey(rs.getString("application_plugin_instance_key"));
        instance.setName(rs.getString("name"));
        instance.setEnabled(rs.getInt("enabled") == 1);
        instance.setDefault(rs.getInt("is_default") == 1);
        instance.setApplicationPluginAttributes(rs.getString("application_plugin_attributes"));
        return instance;
    }
}
