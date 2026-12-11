package com.cu.identityhub.plugin.notification.core.model;

/**
 * 通知类别：按收件人的来源区分用户通知与系统通知。
 *
 * @author kewen
 * @since 2026-12-08
 */
public enum NotificationCategory {

    /** 收件人由业务调用方提供。 */
    USER,

    /** 收件人由管理员的系统通知默认设置提供；固定目的地渠道可以不需要收件人。 */
    SYSTEM
}
