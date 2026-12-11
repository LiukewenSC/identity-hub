package com.cu.identityhub.plugin.notification.email;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import com.cu.identityhub.plugin.notification.core.model.UserNotificationMessage;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 标准 SMTP 邮件通知发送器：按实例配置创建 JavaMailSender，
 * 支持 465 + SSL 与 587 + STARTTLS，发送失败统一映射为契约错误。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SmtpEmailNotificationSender implements EmailNotificationSender {

    /** SMTP 响应码只从异常文本头部提取，避免把响应正文带进日志。 */
    private static final Pattern SMTP_RESPONSE_CODE = Pattern.compile("^\\s*(\\d{3})(?:[ -]|$)");

    /** 发送失败诊断日志；只记录异常类型和 SMTP 响应码。 */
    private static final Logger log = LoggerFactory.getLogger(SmtpEmailNotificationSender.class);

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
            // 只记录异常类型与 SMTP 响应码；主机、账号、密码、收件人、正文和原始响应都不进日志。
            log.warn("SMTP notification send failed: exception={}, smtpCode={}",
                    e.getClass().getSimpleName(), smtpResponseCode(e));
            throw NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED);
        }
    }

    /** 在异常链和 Spring MailSendException 的嵌套失败中提取 SMTP 3 位响应码。 */
    private static String smtpResponseCode(Throwable throwable) {
        return smtpResponseCode(throwable, 0);
    }

    private static String smtpResponseCode(Throwable throwable, int depth) {
        if (throwable == null || depth > 8) {
            return "-";
        }
        String code = leadingSmtpResponseCode(throwable.getMessage());
        if (code != null) {
            return code;
        }
        if (throwable instanceof MailSendException mailSendException) {
            for (Exception nested : mailSendException.getMessageExceptions()) {
                String nestedCode = smtpResponseCode(nested, depth + 1);
                if (!"-".equals(nestedCode)) {
                    return nestedCode;
                }
            }
        }
        return smtpResponseCode(throwable.getCause(), depth + 1);
    }

    private static String leadingSmtpResponseCode(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        Matcher matcher = SMTP_RESPONSE_CODE.matcher(message);
        return matcher.find() ? matcher.group(1) : null;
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
