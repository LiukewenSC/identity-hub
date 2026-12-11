package com.cu.identityhub.admin.notification.dto;

import com.cu.identityhub.plugin.notification.core.model.NotificationCategory;

/**
 * 通知源测试发送请求。
 *
 * @param category  通知类别；插件只支持一种能力时可为空，双能力插件必填
 * @param recipient 收件人；用户通知必填，系统通知仅在插件要求时填写
 * @param title     标题；系统通知必填，短信等无标题渠道可忽略
 * @param content   正文
 * @author kewen
 * @since 2026-12-07
 */
public record TestNotificationReq(
        NotificationCategory category,
        String recipient,
        String title,
        String content) {
}
