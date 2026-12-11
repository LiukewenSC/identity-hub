package com.cu.identityhub.plugin.authentication.emailcode;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import jakarta.mail.Address;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 SMTP 属性、SSL/STARTTLS 两种模式、发件人解析与发送失败映射，
 * 测试发送器不会建立真实网络连接。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SmtpEmailCodeSenderTest {

    @Test
    void buildsSslSenderProperties() {
        EmailCodePluginConfig config = config("""
                {"smtpHost":"smtp.example.com","smtpPort":465,"smtpSsl":true,
                 "smtpUsername":"noreply@example.com","smtpPassword":"secret",
                 "fromAddress":"noreply@example.com","smtpTimeoutMillis":3000}
                """);

        JavaMailSenderImpl sender = SmtpEmailCodeSender.createSender(config);

        assertThat(sender.getHost()).isEqualTo("smtp.example.com");
        assertThat(sender.getPort()).isEqualTo(465);
        assertThat(sender.getUsername()).isEqualTo("noreply@example.com");
        assertThat(sender.getPassword()).isEqualTo("secret");
        assertThat(sender.getJavaMailProperties())
                .containsEntry("mail.smtp.auth", "true")
                .containsEntry("mail.smtp.ssl.enable", "true")
                .containsEntry("mail.smtp.starttls.enable", "false")
                .containsEntry("mail.smtp.connectiontimeout", "3000");
    }

    @Test
    void buildsStarttlsSenderProperties() {
        EmailCodePluginConfig config = config("""
                {"smtpHost":"localhost","smtpPort":1025,"smtpStarttls":true,
                 "fromAddress":"noreply@example.com"}
                """);

        JavaMailSenderImpl sender = SmtpEmailCodeSender.createSender(config);

        assertThat(sender.getJavaMailProperties())
                .containsEntry("mail.smtp.auth", "false")
                .containsEntry("mail.smtp.ssl.enable", "false")
                .containsEntry("mail.smtp.starttls.enable", "true")
                .containsEntry("mail.smtp.starttls.required", "true");
    }

    @Test
    void sendsUtf8MessageWithConfiguredFromName() throws Exception {
        EmailCodePluginConfig config = config("""
                {"smtpHost":"smtp.example.com","smtpPort":587,"smtpStarttls":true,
                 "fromAddress":"noreply@example.com","fromName":"身份中心"}
                """);
        CapturingMailSender mailSender = new CapturingMailSender();
        SmtpEmailCodeSender sender = new SmtpEmailCodeSender(ignored -> mailSender);

        sender.send(config, new EmailCodeMessage("user@example.com", "登录验证码",
                "Your code is 123456. It expires in 5 minutes."));

        MimeMessage captured = mailSender.captured;
        assertThat(captured).isNotNull();
        assertThat(captured.getSubject()).isEqualTo("登录验证码");
        Address[] recipients = captured.getAllRecipients();
        assertThat(recipients).hasSize(1);
        assertThat(recipients[0].toString()).isEqualTo("user@example.com");
        assertThat(captured.getContent().toString()).contains("123456");
        assertThat(((jakarta.mail.internet.InternetAddress) captured.getFrom()[0]).getPersonal())
                .isEqualTo("身份中心");
    }

    @Test
    void mapsMailFailureToContractError() {
        EmailCodePluginConfig config = config("""
                {"smtpHost":"smtp.example.com","smtpPort":587,"smtpStarttls":true,
                 "fromAddress":"noreply@example.com"}
                """);
        SmtpEmailCodeSender sender = new SmtpEmailCodeSender(ignored -> new FailingMailSender());

        assertThatThrownBy(() -> sender.send(config,
                new EmailCodeMessage("user@example.com", "code", "123456")))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo("EMAIL_SEND_FAILED"));
    }

    @Test
    void logsExceptionTypeAndSmtpCodeWithoutRecipientOrBody() {
        Logger logger = (Logger) LoggerFactory.getLogger(SmtpEmailCodeSender.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            EmailCodePluginConfig config = config("""
                    {"smtpHost":"smtp.example.com","smtpPort":587,"smtpStarttls":true,
                     "smtpUsername":"noreply@example.com","smtpPassword":"secret",
                     "fromAddress":"noreply@example.com"}
                    """);
            SmtpEmailCodeSender sender = new SmtpEmailCodeSender(ignored ->
                    new FailingMailSender(new MailAuthenticationException(
                            new AuthenticationFailedException(
                                    "535 5.7.8 authentication failed for user@example.com"))));

            assertThatThrownBy(() -> sender.send(config,
                    new EmailCodeMessage("user@example.com", "Login code", "123456")))
                    .isInstanceOf(AuthenticationException.class);

            assertThat(appender.list).anySatisfy(event -> {
                String message = event.getFormattedMessage();
                assertThat(message).contains("MailAuthenticationException");
                assertThat(message).contains("535");
                assertThat(message).doesNotContain("user@example.com");
                assertThat(message).doesNotContain("secret");
                assertThat(message).doesNotContain("123456");
            });
        } finally {
            logger.detachAppender(appender);
        }
    }

    private EmailCodePluginConfig config(String json) {
        return EmailCodePluginConfig.fromJson(json);
    }

    private static final class CapturingMailSender extends JavaMailSenderImpl {

        private MimeMessage captured;

        @Override
        public void send(MimeMessage mimeMessage) {
            this.captured = mimeMessage;
        }
    }

    private static final class FailingMailSender extends JavaMailSenderImpl {

        private final RuntimeException failure;

        private FailingMailSender() {
            this(new MailSendException("simulated failure"));
        }

        private FailingMailSender(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public void send(MimeMessage mimeMessage) {
            throw failure;
        }
    }
}
