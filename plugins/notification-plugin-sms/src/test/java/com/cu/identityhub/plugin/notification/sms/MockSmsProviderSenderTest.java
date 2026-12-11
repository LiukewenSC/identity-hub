package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 mock 短信通道写 outbox、文件内容和写入失败映射。
 *
 * @author kewen
 * @since 2026-12-07
 */
class MockSmsProviderSenderTest {

    @TempDir
    Path tempDir;

    @Test
    void writesOneOutboxFilePerMessage() throws Exception {
        Path outbox = tempDir.resolve("outbox");
        MockSmsProviderSender sender = new MockSmsProviderSender(outbox);

        sender.send(config(), "13800000000", "系统通知正文");
        sender.send(config(), "13900000000", "第二条通知");

        try (Stream<Path> files = Files.list(outbox)) {
            List<Path> outboxFiles = files.toList();
            assertThat(outboxFiles).hasSize(2);
            String content = Files.readString(outboxFiles.get(0));
            assertThat(content).contains("phone=");
            assertThat(content).contains("sentAt=");
            assertThat(content).contains("系统通知正文");
        }
    }

    @Test
    void exposesMockProvider() {
        assertThat(new MockSmsProviderSender(tempDir).provider()).isEqualTo("mock");
    }

    @Test
    void mapsWriteFailureToSendFailed() throws Exception {
        Path notDirectory = Files.createFile(tempDir.resolve("not-a-directory"));
        MockSmsProviderSender sender = new MockSmsProviderSender(notDirectory);

        assertThatThrownBy(() -> sender.send(config(), "13800000000", "body"))
                .isInstanceOf(NotificationPluginException.class)
                .extracting(e -> ((NotificationPluginException) e).getCode())
                .isEqualTo(NotificationPluginErrors.SEND_FAILED.code());
    }

    private SmsNotificationConfig config() {
        return SmsNotificationConfig.fromJson("""
                {"provider":"mock"}
                """);
    }
}
