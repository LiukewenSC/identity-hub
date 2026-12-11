package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * 标准 SMTP 验证码邮件发送器：按实例配置创建 JavaMailSender，
 * 支持 465 + SSL 与 587 + STARTTLS，发送失败统一映射为契约错误。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SmtpEmailCodeSender implements EmailCodeSender {

    private final JavaMailSenderFactory senderFactory;

    public SmtpEmailCodeSender() {
        this(SmtpEmailCodeSender::createSender);
    }

    SmtpEmailCodeSender(JavaMailSenderFactory senderFactory) {
        this.senderFactory = senderFactory;
    }

    @Override
    public void send(EmailCodePluginConfig config, EmailCodeMessage message) {
        try {
            JavaMailSenderImpl sender = senderFactory.create(config);
            MimeMessage mimeMessage = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(
                    mimeMessage, false, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(config.getFromAddress(), config.getFromName(),
                    StandardCharsets.UTF_8.name()));
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.body(), false);
            sender.send(mimeMessage);
        } catch (AuthenticationException e) {
            throw e;
        } catch (Exception e) {
            // 不把 SMTP 主机、账号、密码或邮件正文带进异常消息。
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.EMAIL_SEND_FAILED);
        }
    }

    /** 按实例配置创建 JavaMailSender；测试只检查属性，不触发网络发送。 */
    static JavaMailSenderImpl createSender(EmailCodePluginConfig config) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(config.getSmtpHost());
        sender.setPort(config.getSmtpPort());
        sender.setDefaultEncoding(StandardCharsets.UTF_8.name());
        if (config.isSmtpAuthEnabled()) {
            sender.setUsername(config.getSmtpUsername());
            sender.setPassword(config.getSmtpPassword());
        }

        Properties properties = sender.getJavaMailProperties();
        properties.put("mail.transport.protocol", "smtp");
        properties.put("mail.smtp.auth", String.valueOf(config.isSmtpAuthEnabled()));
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
        JavaMailSenderImpl create(EmailCodePluginConfig config);
    }
}
