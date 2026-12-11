package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 邮件通知插件从通知源实例 attributes 中解析出的 SMTP 配置。
 * 解析失败只抛出契约异常，不回显配置内容。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class EmailNotificationConfig {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final int DEFAULT_SMTP_TIMEOUT_MILLIS = 5000;

    private static final String DEFAULT_FROM_NAME = "Identity Hub";

    private final String smtpHost;
    private final int smtpPort;
    private final boolean smtpSsl;
    private final boolean smtpStarttls;
    private final String smtpUsername;
    private final String smtpPassword;
    private final int smtpTimeoutMillis;
    private final String fromAddress;
    private final String fromName;

    private EmailNotificationConfig(String smtpHost, int smtpPort, boolean smtpSsl,
                                    boolean smtpStarttls, String smtpUsername, String smtpPassword,
                                    int smtpTimeoutMillis, String fromAddress, String fromName) {
        this.smtpHost = smtpHost;
        this.smtpPort = smtpPort;
        this.smtpSsl = smtpSsl;
        this.smtpStarttls = smtpStarttls;
        this.smtpUsername = smtpUsername;
        this.smtpPassword = smtpPassword;
        this.smtpTimeoutMillis = smtpTimeoutMillis;
        this.fromAddress = fromAddress;
        this.fromName = fromName;
    }

    /**
     * 解析并校验邮件通知实例配置。
     *
     * @param json 实例 attributes 中的 JSON 配置
     * @return 校验后的不可变配置
     * @throws NotificationPluginException 配置缺失、格式非法或加密参数冲突时抛出
     */
    public static EmailNotificationConfig fromJson(String json) {
        try {
            JsonNode node = OBJECT_MAPPER.readTree(json);
            if (node == null || !node.isObject()) {
                throw invalidConfig();
            }

            String smtpHost = requiredText(node, "smtpHost");
            int smtpPort = requiredInt(node, "smtpPort", 1, 65535);
            boolean smtpSsl = optionalBoolean(node, "smtpSsl", false);
            // 465 通常使用 SSL；未显式配置 STARTTLS 时按 SSL 开关取反，避免同时开启两种加密。
            boolean smtpStarttls = optionalBoolean(node, "smtpStarttls", !smtpSsl);
            if (smtpSsl && smtpStarttls) {
                throw invalidConfig();
            }

            String smtpUsername = optionalText(node, "smtpUsername", "");
            String smtpPassword = optionalText(node, "smtpPassword", "");
            if (smtpUsername.isBlank() != smtpPassword.isBlank()) {
                throw invalidConfig();
            }

            String fromAddress = requiredText(node, "fromAddress");
            if (!EmailAddressValidator.isValid(fromAddress)) {
                throw invalidConfig();
            }
            String fromName = optionalText(node, "fromName", DEFAULT_FROM_NAME);
            int smtpTimeoutMillis = optionalInt(node, "smtpTimeoutMillis",
                    DEFAULT_SMTP_TIMEOUT_MILLIS, 1000, 60000);

            return new EmailNotificationConfig(smtpHost, smtpPort, smtpSsl, smtpStarttls,
                    smtpUsername, smtpPassword, smtpTimeoutMillis, fromAddress, fromName);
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

    private static int requiredInt(JsonNode node, String field, int min, int max) {
        JsonNode value = node.get(field);
        if (value == null || !value.isNumber()) {
            throw invalidConfig();
        }
        int parsed = value.asInt();
        if (parsed < min || parsed > max) {
            throw invalidConfig();
        }
        return parsed;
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

    private static boolean optionalBoolean(JsonNode node, String field, boolean defaultValue) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return defaultValue;
        }
        if (!value.isBoolean()) {
            throw invalidConfig();
        }
        return value.asBoolean();
    }

    private static NotificationPluginException invalidConfig() {
        return NotificationPluginException.invalidConfig(NotificationPluginErrors.INVALID_CONFIG);
    }

    public String getSmtpHost() {
        return smtpHost;
    }

    public int getSmtpPort() {
        return smtpPort;
    }

    public boolean isSmtpSsl() {
        return smtpSsl;
    }

    public boolean isSmtpStarttls() {
        return smtpStarttls;
    }

    public String getSmtpUsername() {
        return smtpUsername;
    }

    public String getSmtpPassword() {
        return smtpPassword;
    }

    public int getSmtpTimeoutMillis() {
        return smtpTimeoutMillis;
    }

    public String getFromAddress() {
        return fromAddress;
    }

    public String getFromName() {
        return fromName;
    }
}
