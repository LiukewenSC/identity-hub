package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * 标准 SMTP 邮件通知发送器：按实例配置创建 JavaMailSender，
 * 支持 465 + SSL 与 587 + STARTTLS，发送失败统一映射为契约错误。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SmtpEmailNotificationSender implements EmailNotificationSender {

    private final JavaMailSenderFactory senderFactory;

    public SmtpEmailNotificationSender() {
        this(SmtpEmailNotificationSender::createSender);
    }

    SmtpEmailNotificationSender(JavaMailSenderFactory senderFactory) {
        this.senderFactory = senderFactory;
    }

    @Override
    public void send(EmailNotificationConfig config, UserNotificationMessage message) {
        try {
            JavaMailSenderImpl sender = senderFactory.create(config);
            MimeMessage mimeMessage = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage, false, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(config.getFromAddress(), config.getFromName(),
                    StandardCharsets.UTF_8.name()));
            helper.setTo(message.recipient());
            helper.setSubject(message.title() == null ? "" : message.title());
            helper.setText(message.content(), false);
            sender.send(mimeMessage);
        } catch (NotificationPluginException e) {
            throw e;
        } catch (Exception e) {
            // 不把 SMTP 主机、账号、密码、收件人或邮件正文带进异常消息。
            throw NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED);
        }
    }

    /** 按实例配置创建 JavaMailSender；测试只检查属性，不触发网络发送。 */
    static JavaMailSenderImpl createSender(EmailNotificationConfig config) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(config.getSmtpHost());
        sender.setPort(config.getSmtpPort());
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());
        boolean auth = !config.getSmtpUsername().isBlank();
        if (auth) {
            sender.setUsername(config.getSmtpUsername());
            sender.setPassword(config.getSmtpPassword());
        }

        Properties properties = sender.getJavaMailProperties();
        properties.put("mail.transport.protocol", "smtp");
        properties.put("mail.smtp.auth", String.valueOf(auth));
        properties.put("mail.smtp.starttls.enable", String.valueOf(config.isSmtpStarttls()));
        if (config.isSmtpStarttls()) {
            properties.put("mail.smtp.starttls.required", "true");
        }
        properties.put("mail.smtp.ssl.enable", String.valueOf(config.isSmtpSsl()));
        if (config.isSmtpSsl()) {
            properties.put("mail.smtp.ssl.checkserveridentity", "true");
        }
        properties.put("mail.smtp.connectiontimeout", String.valueOf(config.getSmtpTimeoutMillis()));
        properties.put("mail.smtp.timeout", String.valueOf(config.getSmtpTimeoutMillis()));
        properties.put("mail.smtp.writetimeout", String.valueOf(config.getSmtpTimeoutMillis()));
        return sender;
    }

    /** JavaMailSender 工厂，单测用它替换真实网络发送。 */
    @FunctionalInterface
    interface JavaMailSenderFactory {
        JavaMailSenderImpl create(EmailNotificationConfig config);
    }
}
