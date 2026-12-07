package com.cu.sso.server.repository.impl;

import com.cu.sso.server.model.NotificationPluginInstance;
import com.cu.sso.server.repository.NotificationPluginInstanceRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * 通知源仓储的 JdbcClient 实现：查询 notification_plugin_instance 表；
 * findEnabledByPluginId 只返回 enabled=1 的记录。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Repository
public class JdbcNotificationPluginInstanceRepository implements NotificationPluginInstanceRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcNotificationPluginInstanceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<NotificationPluginInstance> findAllIncludingDisabled() {
        return jdbcClient.sql("""
                        SELECT * FROM notification_plugin_instance
                        ORDER BY notification_plugin_id, name, notification_plugin_instance_id
                        """)
                .query((rs, rowNum) -> mapRow(rs))
                .list();
    }

    @Override
    public Optional<NotificationPluginInstance> findByInstanceIdIncludingDisabled(
            String notificationPluginInstanceId) {
        return jdbcClient.sql("""
                        SELECT * FROM notification_plugin_instance
                        WHERE notification_plugin_instance_id = :id
                        """)
                .param("id", notificationPluginInstanceId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public Optional<NotificationPluginInstance> findEnabledByPluginId(String notificationPluginId) {
        // 部分唯一索引保证同一插件最多一个启用实例，这里直接 optional 即可。
        return jdbcClient.sql("""
                        SELECT * FROM notification_plugin_instance
                        WHERE notification_plugin_id = :pluginId AND enabled = 1
                        """)
                .param("pluginId", notificationPluginId)
                .query((rs, rowNum) -> mapRow(rs))
                .optional();
    }

    @Override
    public boolean existsByInstanceId(String notificationPluginInstanceId) {
        return jdbcClient.sql("""
                        SELECT COUNT(*) FROM notification_plugin_instance
                        WHERE notification_plugin_instance_id = :id
                        """)
                .param("id", notificationPluginInstanceId)
                .query(Integer.class)
                .single() > 0;
    }

    @Override
    public void insert(NotificationPluginInstance instance) {
        jdbcClient.sql("""
                        INSERT INTO notification_plugin_instance
                          (notification_plugin_instance_uuid, notification_plugin_instance_id,
                           notification_plugin_id, name, enabled, notification_plugin_attributes)
                        VALUES
                          (:uuid, :instanceId, :pluginId, :name, :enabled, :attributes)
                        """)
                .param("uuid", instance.getNotificationPluginInstanceUuid())
                .param("instanceId", instance.getNotificationPluginInstanceId())
                .param("pluginId", instance.getNotificationPluginId())
                .param("name", instance.getName())
                .param("enabled", instance.isEnabled() ? 1 : 0)
                .param("attributes", instance.getNotificationPluginAttributes())
                .update();
    }

    @Override
    public void update(NotificationPluginInstance instance) {
        // 身份字段和启用状态不在此 SQL 中，避免编辑接口误改。
        jdbcClient.sql("""
                        UPDATE notification_plugin_instance
                        SET name = :name,
                            notification_plugin_attributes = :attributes
                        WHERE notification_plugin_instance_uuid = :uuid
                        """)
                .param("name", instance.getName())
                .param("attributes", instance.getNotificationPluginAttributes())
                .param("uuid", instance.getNotificationPluginInstanceUuid())
                .update();
    }

    @Override
    public void updateEnabled(String notificationPluginInstanceId, boolean enabled) {
        jdbcClient.sql("""
                        UPDATE notification_plugin_instance
                        SET enabled = :enabled
                        WHERE notification_plugin_instance_id = :id
                        """)
                .param("enabled", enabled ? 1 : 0)
                .param("id", notificationPluginInstanceId)
                .update();
    }

    @Override
    public void deleteByInstanceId(String notificationPluginInstanceId) {
        jdbcClient.sql("""
                        DELETE FROM notification_plugin_instance
                        WHERE notification_plugin_instance_id = :id
                        """)
                .param("id", notificationPluginInstanceId)
                .update();
    }

    /** 把 notification_plugin_instance 行映射为实体。 */
    private NotificationPluginInstance mapRow(ResultSet rs) throws SQLException {
        NotificationPluginInstance instance = new NotificationPluginInstance();
        instance.setNotificationPluginInstanceUuid(rs.getString("notification_plugin_instance_uuid"));
        instance.setNotificationPluginInstanceId(rs.getString("notification_plugin_instance_id"));
        instance.setNotificationPluginId(rs.getString("notification_plugin_id"));
        instance.setName(rs.getString("name"));
        instance.setEnabled(rs.getInt("enabled") == 1);
        instance.setNotificationPluginAttributes(rs.getString("notification_plugin_attributes"));
        return instance;
    }
}
