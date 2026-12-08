package com.cu.sso.server.repository.impl;

import com.cu.sso.server.repository.NotificationSettingRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 通知全局设置仓储的 JdbcClient 实现：以键值形式保存用户默认插件、系统默认插件和系统收件人。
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
    public Optional<String> findDefaultUserNotificationPluginId() {
        return findValue(DEFAULT_USER_NOTIFICATION_PLUGIN_ID);
    }

    @Override
    public void saveDefaultUserNotificationPluginId(String notificationPluginId) {
        saveValue(DEFAULT_USER_NOTIFICATION_PLUGIN_ID, notificationPluginId);
    }

    @Override
    public void clearDefaultUserNotificationPluginId() {
        deleteValue(DEFAULT_USER_NOTIFICATION_PLUGIN_ID);
    }

    @Override
    public Optional<String> findDefaultSystemNotificationPluginId() {
        return findValue(DEFAULT_SYSTEM_NOTIFICATION_PLUGIN_ID);
    }

    @Override
    public void saveDefaultSystemNotificationPluginId(String notificationPluginId) {
        saveValue(DEFAULT_SYSTEM_NOTIFICATION_PLUGIN_ID, notificationPluginId);
    }

    @Override
    public Optional<String> findDefaultSystemNotificationRecipient() {
        return findValue(DEFAULT_SYSTEM_NOTIFICATION_RECIPIENT);
    }

    @Override
    public void saveDefaultSystemNotificationRecipient(String recipient) {
        saveValue(DEFAULT_SYSTEM_NOTIFICATION_RECIPIENT, recipient);
    }

    @Override
    public void clearDefaultSystemNotificationRecipient() {
        deleteValue(DEFAULT_SYSTEM_NOTIFICATION_RECIPIENT);
    }

    @Override
    public void clearSystemNotificationDefault() {
        // 系统默认插件和收件人是一组设置；清空默认源时必须同时移除，避免留下无消费方的陈旧收件人。
        deleteValue(DEFAULT_SYSTEM_NOTIFICATION_PLUGIN_ID);
        deleteValue(DEFAULT_SYSTEM_NOTIFICATION_RECIPIENT);
    }

    private Optional<String> findValue(String key) {
        return jdbcClient.sql("""
                        SELECT setting_value FROM notification_setting
                        WHERE setting_key = :key
                        """)
                .param("key", key)
                .query(String.class)
                .optional();
    }

    private void saveValue(String key, String value) {
        jdbcClient.sql("""
                        INSERT INTO notification_setting (setting_key, setting_value)
                        VALUES (:key, :value)
                        ON CONFLICT(setting_key) DO UPDATE SET setting_value = excluded.setting_value
                        """)
                .param("key", key)
                .param("value", value)
                .update();
    }

    private void deleteValue(String key) {
        jdbcClient.sql("DELETE FROM notification_setting WHERE setting_key = :key")
                .param("key", key)
                .update();
    }
}
