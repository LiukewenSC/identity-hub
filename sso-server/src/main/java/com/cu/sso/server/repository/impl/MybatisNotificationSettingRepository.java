package com.cu.sso.server.repository.impl;

import com.cu.sso.server.repository.NotificationSettingRepository;
import com.cu.sso.server.repository.mybatis.entity.NotificationSettingEntity;
import com.cu.sso.server.repository.mybatis.mapper.NotificationSettingMapper;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 通知全局设置仓储的 MyBatis-Plus 实现：以键值形式保存用户默认插件、
 * 系统默认插件和系统收件人，写入保留 SQLite upsert 的原子语义。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Repository
public class MybatisNotificationSettingRepository implements NotificationSettingRepository {

    /** 通知设置 Mapper。 */
    private final NotificationSettingMapper mapper;

    /**
     * 创建通知设置仓储实现。
     *
     * @param mapper 通知设置 Mapper
     */
    public MybatisNotificationSettingRepository(NotificationSettingMapper mapper) {
        this.mapper = mapper;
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
        return Optional.ofNullable(mapper.selectById(key))
                .map(NotificationSettingEntity::getSettingValue);
    }

    private void saveValue(String key, String value) {
        NotificationSettingEntity entity = new NotificationSettingEntity();
        entity.setSettingKey(key);
        entity.setSettingValue(value);
        mapper.upsert(entity);
    }

    private void deleteValue(String key) {
        mapper.deleteById(key);
    }
}
