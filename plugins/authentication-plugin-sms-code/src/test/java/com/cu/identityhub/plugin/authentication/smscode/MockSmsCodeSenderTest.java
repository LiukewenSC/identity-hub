package com.cu.identityhub.plugin.authentication.smscode;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 mock 通道写入一次性文件、目录创建、失败映射，以及不把验证码写进日志。
 *
 * @author kewen
 * @since 2026-12-07
 */
class MockSmsCodeSenderTest {

    @TempDir
    Path tempDir;

    @Test
    void writesCodeToOutboxFile() throws Exception {
        Path outbox = tempDir.resolve("outbox");
        MockSmsCodeSender sender = new MockSmsCodeSender(outbox);

        sender.send(config(), new SmsCodeMessage("13900000003", "123456", 1300L,
                "trace-1", "Your login verification code is 123456."));

        List<Path> files;
        try (var stream = Files.list(outbox)) {
            files = stream.toList();
        }
        assertThat(files).hasSize(1);
        String content = Files.readString(files.get(0));
        assertThat(content)
                .contains("phone=13900000003")
                .contains("code=123456")
                .contains("expiresAt=1300")
                .contains("traceId=trace-1")
                .contains("Your login verification code is 123456.");
    }

    @Test
    void mapsWriteFailureToContractError() throws Exception {
        Path notADirectory = Files.createFile(tempDir.resolve("not-a-directory"));
        MockSmsCodeSender sender = new MockSmsCodeSender(notADirectory);

        assertThatThrownBy(() -> sender.send(config(), new SmsCodeMessage(
                "13900000003", "123456", 1300L, "trace-1", "body")))
                .isInstanceOf(AuthenticationException.class)
                .satisfies(error -> assertThat(((AuthenticationException) error).getCode())
                        .isEqualTo("SMS_SEND_FAILED"));
    }

    @Test
    void doesNotLogVerificationCode() {
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        try {
            new MockSmsCodeSender(tempDir.resolve("outbox")).send(config(),
                    new SmsCodeMessage("13900000003", "123456", 1300L, "trace-1", "body"));
        } finally {
            root.detachAppender(appender);
        }

        assertThat(appender.list)
                .noneMatch(event -> event.getFormattedMessage().contains("123456"));
    }

    private SmsCodePluginConfig config() {
        return SmsCodePluginConfig.fromJson("""
                {"provider":"mock"}
                """);
    }
}
