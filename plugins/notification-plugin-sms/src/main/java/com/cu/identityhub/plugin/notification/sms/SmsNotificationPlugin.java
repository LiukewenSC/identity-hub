package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.UserNotificationPlugin;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginInstanceView;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 短信通知插件：解析实例 provider 配置、规范化手机号，并按 provider 选择发送策略。
 *
 * <p>插件只实现用户通知能力，收件人由调用方提供。插件只负责传输，
 * 不生成验证码、不创建挑战、不做重发冷却或每日限额。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SmsNotificationPlugin implements UserNotificationPlugin {

    private static final String PLUGIN_ID = "system_notify_sms";

    private final Map<String, SmsProviderSender> sendersByProvider;

    private final PhoneNumberNormalizer phoneNumberNormalizer;

    /**
     * 构造短信通知插件。
     *
     * @param senders              可用的 provider 发送策略
     * @param phoneNumberNormalizer 手机号规范化器
     */
    public SmsNotificationPlugin(List<SmsProviderSender> senders,
                                 PhoneNumberNormalizer phoneNumberNormalizer) {
        Map<String, SmsProviderSender> indexed = new LinkedHashMap<>();
        senders.forEach(sender -> indexed.put(sender.provider(), sender));
        this.sendersByProvider = Map.copyOf(indexed);
        this.phoneNumberNormalizer = phoneNumberNormalizer;
    }

    @Override
    public String notificationPluginId() {
        return PLUGIN_ID;
    }

    @Override
    public String displayName() {
        return "SMS";
    }

    @Override
    public void send(NotificationPluginInstanceView instance, UserNotificationMessage message) {
        SmsNotificationConfig config = SmsNotificationConfig.fromJson(instance.attributes());
        SmsProviderSender sender = sendersByProvider.get(config.getProvider());
        if (sender == null) {
            throw NotificationPluginException.invalidConfig(NotificationPluginErrors.INVALID_CONFIG);
        }

        String phone = phoneNumberNormalizer.normalize(message.recipient(), config.getPhoneRegion());
        sender.send(config, phone, message.content() == null ? "" : message.content());
    }
}
