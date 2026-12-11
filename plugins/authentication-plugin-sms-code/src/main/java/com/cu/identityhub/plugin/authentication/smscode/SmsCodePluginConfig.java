package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 短信验证码插件从认证源实例 attributes 中解析出的发送通道与验证码配置。
 * 解析失败只抛出契约异常，不回显配置内容。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SmsCodePluginConfig {

    /**
     * 短信发送方式：独立 mock 通道或复用短信通知渠道。
     */
    public enum DeliveryMode {
        /** 使用认证源实例自己的 mock 发送通道。 */
        OWN,
        /** 复用短信通知渠道当前启用实例。 */
        NOTIFICATION
    }

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String DELIVERY_MODE_OWN = "own";

    private static final String PROVIDER_MOCK = "mock";
    private static final String REGION_CN = "CN";

    private static final int DEFAULT_CODE_LENGTH = 6;
    private static final int DEFAULT_CODE_TTL_SECONDS = 300;
    private static final int DEFAULT_RESEND_INTERVAL_SECONDS = 60;
    private static final int DEFAULT_PHONE_RESEND_INTERVAL_SECONDS = 60;
    private static final int DEFAULT_MAX_PER_PHONE_PER_DAY = 5;
    private static final int DEFAULT_DAILY_SEND_LIMIT = 50;
    private static final int DEFAULT_MAX_ATTEMPTS = 5;
    private static final String DEFAULT_MESSAGE_TEMPLATE =
            "Your login verification code is {code}. It expires in {minutes} minutes.";

    private final DeliveryMode deliveryMode;
    private final String provider;
    private final String phoneRegion;
    private final int codeLength;
    private final int codeTtlSeconds;
    private final int resendIntervalSeconds;
    private final int phoneResendIntervalSeconds;
    private final int maxPerPhonePerDay;
    private final int dailySendLimit;
    private final int maxAttempts;
    private final String messageTemplate;

    private SmsCodePluginConfig(DeliveryMode deliveryMode, String provider, String phoneRegion,
                                int codeLength, int codeTtlSeconds, int resendIntervalSeconds,
                                int phoneResendIntervalSeconds, int maxPerPhonePerDay,
                                int dailySendLimit, int maxAttempts, String messageTemplate) {
        this.deliveryMode = deliveryMode;
        this.provider = provider;
        this.phoneRegion = phoneRegion;
        this.codeLength = codeLength;
        this.codeTtlSeconds = codeTtlSeconds;
        this.resendIntervalSeconds = resendIntervalSeconds;
        this.phoneResendIntervalSeconds = phoneResendIntervalSeconds;
        this.maxPerPhonePerDay = maxPerPhonePerDay;
        this.dailySendLimit = dailySendLimit;
        this.maxAttempts = maxAttempts;
        this.messageTemplate = messageTemplate;
    }

    /**
     * 从实例 attributes JSON 解析配置。
     *
     * @param json 实例私有配置 JSON
     * @return 解析后的配置
     * @throws AuthenticationException 配置缺失、格式非法或模板缺少 {code} 时抛出
     */
    public static SmsCodePluginConfig fromJson(String json) {
        try {
            JsonNode node = OBJECT_MAPPER.readTree(json);
            if (node == null || !node.isObject()) {
                throw invalidConfig();
            }

            DeliveryMode deliveryMode = parseDeliveryMode(node);
            String provider = "";
            if (deliveryMode == DeliveryMode.OWN) {
                provider = requiredText(node, "provider");
                if (!PROVIDER_MOCK.equals(provider)) {
                    throw invalidConfig();
                }
            }
            String phoneRegion = optionalText(node, "phoneRegion", REGION_CN);
            if (!REGION_CN.equals(phoneRegion)) {
                throw invalidConfig();
            }

            int codeLength = optionalInt(node, "codeLength", DEFAULT_CODE_LENGTH, 4, 10);
            int codeTtlSeconds = optionalInt(node, "codeTtlSeconds",
                    DEFAULT_CODE_TTL_SECONDS, 30, 3600);
            int resendIntervalSeconds = optionalInt(node, "resendIntervalSeconds",
                    DEFAULT_RESEND_INTERVAL_SECONDS, 0, 3600);
            int phoneResendIntervalSeconds = optionalInt(node, "phoneResendIntervalSeconds",
                    DEFAULT_PHONE_RESEND_INTERVAL_SECONDS, 0, 3600);
            int maxPerPhonePerDay = optionalInt(node, "maxPerPhonePerDay",
                    DEFAULT_MAX_PER_PHONE_PER_DAY, 1, 100);
            int dailySendLimit = optionalInt(node, "dailySendLimit",
                    DEFAULT_DAILY_SEND_LIMIT, 1, 1000);
            int maxAttempts = optionalInt(node, "maxAttempts", DEFAULT_MAX_ATTEMPTS, 1, 10);
            String messageTemplate = optionalText(node, "messageTemplate", DEFAULT_MESSAGE_TEMPLATE);
            // 消息模板必须包含验证码占位符，否则短信无法完成认证。
            if (!messageTemplate.contains("{code}")) {
                throw invalidConfig();
            }

            return new SmsCodePluginConfig(deliveryMode, provider, phoneRegion, codeLength,
                    codeTtlSeconds, resendIntervalSeconds, phoneResendIntervalSeconds,
                    maxPerPhonePerDay, dailySendLimit, maxAttempts, messageTemplate);
        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            throw invalidConfig();
        }
    }

    /** 按模板渲染短信正文，替换验证码与有效期分钟数。 */
    public String renderMessage(String code) {
        long minutes = Math.max(1, codeTtlSeconds / 60);
        return messageTemplate
                .replace("{code}", code)
                .replace("{minutes}", Long.toString(minutes));
    }

    private static DeliveryMode parseDeliveryMode(JsonNode node) {
        String value = optionalText(node, "deliveryMode", DELIVERY_MODE_OWN);
        return switch (value) {
            case "own" -> DeliveryMode.OWN;
            case "notification" -> DeliveryMode.NOTIFICATION;
            default -> throw invalidConfig();
        };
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

    private static int optionalInt(JsonNode node, String field, int defaultValue, int min, int max) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return defaultValue;
        }
        if (!value.isNumber()) {
            throw invalidConfig();
        }
        int parsed = value.asInt();
        if (parsed < min || parsed > max) {
            throw invalidConfig();
        }
        return parsed;
    }

    private static AuthenticationException invalidConfig() {
        return AuthenticationException.config(
                AuthenticationPluginErrors.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG);
    }

    public DeliveryMode getDeliveryMode() {
        return deliveryMode;
    }

    /**
     * 是否复用短信通知渠道。
     *
     * @return notification 模式返回 true
     */
    public boolean isNotificationMode() {
        return deliveryMode == DeliveryMode.NOTIFICATION;
    }

    public String getProvider() {
        return provider;
    }

    public String getPhoneRegion() {
        return phoneRegion;
    }

    public int getCodeLength() {
        return codeLength;
    }

    public int getCodeTtlSeconds() {
        return codeTtlSeconds;
    }

    public int getResendIntervalSeconds() {
        return resendIntervalSeconds;
    }

    public int getPhoneResendIntervalSeconds() {
        return phoneResendIntervalSeconds;
    }

    public int getMaxPerPhonePerDay() {
        return maxPerPhonePerDay;
    }

    public int getDailySendLimit() {
        return dailySendLimit;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public String getMessageTemplate() {
        return messageTemplate;
    }
}
