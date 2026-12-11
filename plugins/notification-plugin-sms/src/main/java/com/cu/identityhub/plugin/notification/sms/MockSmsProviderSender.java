package com.cu.identityhub.plugin.notification.sms;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginErrors;
import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.UUID;

/**
 * 本地开发用 mock 短信通道：把通知内容写入 {@code data/notification-sms-outbox/}
 * 下的一次性文件，不发起真实短信网络请求。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class MockSmsProviderSender implements SmsProviderSender {

    /** 默认 outbox 目录，相对于运行工作目录（仓库根）。 */
    public static final Path DEFAULT_OUTBOX_DIR = Path.of("data", "notification-sms-outbox");

    private static final String PROVIDER = "mock";

    /** 本地 outbox 写入失败诊断日志；不记录手机号或消息正文。 */
    private static final Logger log = LoggerFactory.getLogger(MockSmsProviderSender.class);

    private final Path outboxDir;

    public MockSmsProviderSender() {
        this(DEFAULT_OUTBOX_DIR);
    }

    MockSmsProviderSender(Path outboxDir) {
        this.outboxDir = outboxDir;
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public void send(SmsNotificationConfig config, String phone, String content) {
        try {
            Files.createDirectories(outboxDir);
            String fileName = Instant.now().toEpochMilli() + "-" + UUID.randomUUID() + ".txt";
            String body = "phone=" + phone + "\n"
                    + "sentAt=" + Instant.now() + "\n\n"
                    + content + "\n";
            Files.writeString(outboxDir.resolve(fileName), body, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            log.warn("Mock SMS notification write failed: exception={}",
                    e.getClass().getSimpleName());
            throw NotificationPluginException.sendFailed(NotificationPluginErrors.SEND_FAILED);
        }
    }

    Path outboxDir() {
        return outboxDir;
    }
}
