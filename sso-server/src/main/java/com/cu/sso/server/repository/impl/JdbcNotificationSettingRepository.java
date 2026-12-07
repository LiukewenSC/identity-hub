package com.cu.sso.server.repository.impl;

import com.cu.sso.server.repository.NotificationSettingRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 通知全局设置仓储的 JdbcClient 实现：以键值形式保存默认通知插件标识。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Repository
public class JdbcNotificationSettingRepository implements NotificationSettingRepository {

    /** JDBC 客户端，直接执行 SQL。 */
    private final JdbcClient jdbcClient;

    public JdbcNotificationSettingRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public Optional<String> findDefaultNotificationPluginId() {
        return jdbcClient.sql("""
                        SELECT setting_value FROM notification_setting
                        WHERE setting_key = :key
                        """)
                .param("key", DEFAULT_NOTIFICATION_PLUGIN_ID)
                .query(String.class)
                .optional();
    }

    @Override
    public void saveDefaultNotificationPluginId(String notificationPluginId) {
        jdbcClient.sql("""
                        INSERT INTO notification_setting (setting_key, setting_value)
                        VALUES (:key, :value)
                        ON CONFLICT(setting_key) DO UPDATE SET setting_value = excluded.setting_value
                        """)
                .param("key", DEFAULT_NOTIFICATION_PLUGIN_ID)
                .param("value", notificationPluginId)
                .update();
    }

    @Override
    public void clearDefaultNotificationPluginId() {
        jdbcClient.sql("DELETE FROM notification_setting WHERE setting_key = :key")
                .param("key", DEFAULT_NOTIFICATION_PLUGIN_ID)
                .update();
    }
}
