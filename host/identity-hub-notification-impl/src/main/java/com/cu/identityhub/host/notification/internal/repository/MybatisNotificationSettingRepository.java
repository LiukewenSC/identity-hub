package com.cu.identityhub.host.notification.internal.repository;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cu.identityhub.host.notification.internal.entity.NotificationSettingEntity;
import com.cu.identityhub.host.notification.internal.repository.mybatis.mapper.NotificationSettingMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

/**
 * 通知全局设置仓储的 MyBatis-Plus 实现：以键值形式保存用户默认插件、
 * 系统默认插件和系统收件人，写入使用 MySQL upsert 保留原子语义。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Repository
public class MybatisNotificationSettingRepository implements NotificationSettingRepository {

    /** 通知设置 Mapper。 */
    private final NotificationSettingMapper mapper;

    /** 宿主共享雪花主键生成器（由共享 SnowflakeIdGenerator 派生，与多实例 worker/datacenter 配置一致）。 */
    private final IdentifierGenerator identifierGenerator;

    public MybatisNotificationSettingRepository(NotificationSettingMapper mapper,
                                                IdentifierGenerator identifierGenerator) {
        this.mapper = mapper;
        this.identifierGenerator = identifierGenerator;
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
        return Optional.ofNullable(mapper.selectOne(Wrappers.<NotificationSettingEntity>lambdaQuery()
                        .eq(NotificationSettingEntity::getSettingKey, key)))
                .map(NotificationSettingEntity::getSettingValue);
    }

    private void saveValue(String key, String value) {
        long now = Instant.now().toEpochMilli();
        NotificationSettingEntity entity = new NotificationSettingEntity();
        entity.setId(identifierGenerator.nextId(entity).longValue());
        entity.setSettingKey(key);
        entity.setSettingValue(value);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        mapper.upsert(entity);
    }

    private void deleteValue(String key) {
        mapper.delete(Wrappers.<NotificationSettingEntity>lambdaQuery()
                .eq(NotificationSettingEntity::getSettingKey, key));
    }
}
