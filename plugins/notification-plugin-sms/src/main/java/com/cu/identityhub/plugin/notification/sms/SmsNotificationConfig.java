package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 短信通知插件从通知源实例 attributes 中解析出的 provider 与区域配置。
 * v1 只支持 mock provider 和 CN 区域，解析失败只抛出契约异常。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SmsNotificationConfig {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String PROVIDER_MOCK = "mock";

    private static final String REGION_CN = "CN";

    private final String provider;
    private final String phoneRegion;

    private SmsNotificationConfig(String provider, String phoneRegion) {
        this.provider = provider;
        this.phoneRegion = phoneRegion;
    }

    /**
     * 解析并校验短信通知实例配置。
     *
     * @param json 实例 attributes 中的 JSON 配置
     * @return 校验后的不可变配置
     * @throws NotificationPluginException 配置缺失、provider 或区域未支持时抛出
     */
    public static SmsNotificationConfig fromJson(String json) {
        try {
            JsonNode node = OBJECT_MAPPER.readTree(json);
            if (node == null || !node.isObject()) {
                throw invalidConfig();
            }

            String provider = requiredText(node, "provider");
            if (!PROVIDER_MOCK.equals(provider)) {
                throw invalidConfig();
            }
            String phoneRegion = optionalText(node, "phoneRegion", REGION_CN);
            if (!REGION_CN.equals(phoneRegion)) {
                throw invalidConfig();
            }

            return new SmsNotificationConfig(provider, phoneRegion);
        } catch (NotificationPluginException e) {
            throw e;
        } catch (Exception e) {
            throw invalidConfig();
        }
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw invalidConfig();
        }
        return value.asString().trim();
    }

    private static String optionalText(JsonNode node, String field, String defaultValue) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return defaultValue;
        }
        if (!value.isString()) {
            throw invalidConfig();
        }
        String text = value.asString().trim();
        return text.isEmpty() ? defaultValue : text;
    }

    private static NotificationPluginException invalidConfig() {
        return NotificationPluginException.invalidConfig(NotificationPluginErrors.INVALID_CONFIG);
    }

    public String getProvider() {
        return provider;
    }

    public String getPhoneRegion() {
        return phoneRegion;
    }
}
