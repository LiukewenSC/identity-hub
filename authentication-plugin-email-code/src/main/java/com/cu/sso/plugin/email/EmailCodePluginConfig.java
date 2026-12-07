package com.cu.sso.plugin.email;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 邮箱验证码插件从认证源实例 attributes 中解析出的 SMTP 与验证码配置。
 * 解析失败只抛出契约异常，不回显配置内容。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class EmailCodePluginConfig {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String INVALID_CONFIG = "INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG";

    private static final int DEFAULT_CODE_LENGTH = 6;
    private static final int DEFAULT_CODE_TTL_SECONDS = 300;
    private static final int DEFAULT_RESEND_INTERVAL_SECONDS = 60;
    private static final int DEFAULT_MAX_ATTEMPTS = 5;
    private static final int DEFAULT_SMTP_TIMEOUT_MILLIS = 5000;

    private final String smtpHost;
    private final int smtpPort;
    private final boolean smtpSsl;
    private final boolean smtpStarttls;
    private final String smtpUsername;
    private final String smtpPassword;
    private final int smtpTimeoutMillis;
    private final String fromAddress;
    private final String fromName;
    private final String subject;
    private final int codeLength;
    private final int codeTtlSeconds;
    private final int resendIntervalSeconds;
    private final int maxAttempts;

    private EmailCodePluginConfig(String smtpHost, int smtpPort, boolean smtpSsl,
                                  boolean smtpStarttls, String smtpUsername, String smtpPassword,
                                  int smtpTimeoutMillis, String fromAddress, String fromName,
                                  String subject, int codeLength, int codeTtlSeconds,
                                  int resendIntervalSeconds, int maxAttempts) {
        this.smtpHost = smtpHost;
        this.smtpPort = smtpPort;
        this.smtpSsl = smtpSsl;
        this.smtpStarttls = smtpStarttls;
        this.smtpUsername = smtpUsername;
        this.smtpPassword = smtpPassword;
        this.smtpTimeoutMillis = smtpTimeoutMillis;
        this.fromAddress = fromAddress;
        this.fromName = fromName;
        this.subject = subject;
        this.codeLength = codeLength;
        this.codeTtlSeconds = codeTtlSeconds;
        this.resendIntervalSeconds = resendIntervalSeconds;
        this.maxAttempts = maxAttempts;
    }

    /**
     * 解析并校验认证源实例配置。
     *
     * @param json 实例 attributes 中的 JSON 配置
     * @return 校验后的不可变配置
     * @throws AuthenticationPluginException 配置缺失、格式非法或加密参数冲突时抛出
     */
    public static EmailCodePluginConfig fromJson(String json) {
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
            String fromName = optionalText(node, "fromName", "Identity Hub");
            String subject = optionalText(node, "subject", "Identity Hub login code");
            int codeLength = optionalInt(node, "codeLength", DEFAULT_CODE_LENGTH, 4, 10);
            int codeTtlSeconds = optionalInt(node, "codeTtlSeconds", DEFAULT_CODE_TTL_SECONDS, 30, 3600);
            int resendIntervalSeconds = optionalInt(node, "resendIntervalSeconds",
                    DEFAULT_RESEND_INTERVAL_SECONDS, 0, 3600);
            int maxAttempts = optionalInt(node, "maxAttempts", DEFAULT_MAX_ATTEMPTS, 1, 10);
            int smtpTimeoutMillis = optionalInt(node, "smtpTimeoutMillis",
                    DEFAULT_SMTP_TIMEOUT_MILLIS, 1000, 60000);

            return new EmailCodePluginConfig(smtpHost, smtpPort, smtpSsl, smtpStarttls,
                    smtpUsername, smtpPassword, smtpTimeoutMillis, fromAddress, fromName,
                    subject, codeLength, codeTtlSeconds, resendIntervalSeconds, maxAttempts);
        } catch (AuthenticationPluginException e) {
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
        return checkedInt(value.asInt(), min, max);
    }

    private static int optionalInt(JsonNode node, String field, int defaultValue, int min, int max) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return defaultValue;
        }
        if (!value.isNumber()) {
            throw invalidConfig();
        }
        return checkedInt(value.asInt(), min, max);
    }

    private static int checkedInt(int value, int min, int max) {
        if (value < min || value > max) {
            throw invalidConfig();
        }
        return value;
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

    private static AuthenticationPluginException invalidConfig() {
        return new AuthenticationPluginException(
                PluginErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG, INVALID_CONFIG);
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

    public boolean isSmtpAuthEnabled() {
        return !smtpUsername.isBlank();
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

    public String getSubject() {
        return subject;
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

    public int getMaxAttempts() {
        return maxAttempts;
    }
}
