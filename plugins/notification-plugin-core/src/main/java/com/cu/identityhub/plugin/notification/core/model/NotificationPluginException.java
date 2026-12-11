package com.cu.identityhub.plugin.notification.core.model;

import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.exception.IdentityHubException;

/**
 * 通知插件契约异常：统一承载配置非法、收件人非法与发送失败。
 * 失败分类由工厂方法决定，插件只提供稳定错误定义。
 *
 * <p>异常消息不得包含收件人明文、消息正文、SMTP 主机、用户名、密码、
 * 短信 provider 密钥或提供方原始响应。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class NotificationPluginException extends IdentityHubException {

    private NotificationPluginException(ErrorDefinition definition, ErrorCategory category, String detail) {
        super(definition, category, detail);
    }

    /**
     * 构造配置非法异常（400）。
     *
     * @param definition 稳定错误定义
     * @return 配置非法异常
     */
    public static NotificationPluginException invalidConfig(ErrorDefinition definition) {
        return new NotificationPluginException(definition, ErrorCategory.BUSINESS, null);
    }

    /**
     * 构造收件人非法异常（400）。
     *
     * @param definition 稳定错误定义
     * @return 收件人非法异常
     */
    public static NotificationPluginException invalidRecipient(ErrorDefinition definition) {
        return new NotificationPluginException(definition, ErrorCategory.BUSINESS, null);
    }

    /**
     * 构造发送失败异常（500）。
     *
     * @param definition 稳定错误定义
     * @return 发送失败异常
     */
    public static NotificationPluginException sendFailed(ErrorDefinition definition) {
        return new NotificationPluginException(definition, ErrorCategory.SYSTEM, null);
    }

    /**
     * 构造发送失败异常（500），附带仅供日志的诊断细节。
     *
     * @param definition 稳定错误定义
     * @param detail     仅供日志的诊断细节
     * @return 发送失败异常
     */
    public static NotificationPluginException sendFailed(ErrorDefinition definition, String detail) {
        return new NotificationPluginException(definition, ErrorCategory.SYSTEM, detail);
    }
}
