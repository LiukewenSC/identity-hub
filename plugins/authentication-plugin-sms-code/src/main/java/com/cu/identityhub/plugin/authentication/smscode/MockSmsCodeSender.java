package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/**
 * 本地开发用 mock 短信通道：把验证码明文写入 {@code data/sms-outbox/} 下的一次性文件。
 * 不打印验证码，不把验证码放进响应；真实部署必须显式选择真实 provider。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class MockSmsCodeSender implements SmsCodeSender {

    /** 默认 outbox 目录，相对于运行工作目录（仓库根）。 */
    public static final Path DEFAULT_OUTBOX_DIR = Path.of("data", "sms-outbox");

    private final Path outboxDir;

    public MockSmsCodeSender() {
        this(DEFAULT_OUTBOX_DIR);
    }

    MockSmsCodeSender(Path outboxDir) {
        this.outboxDir = outboxDir;
    }

    @Override
    public void send(SmsCodePluginConfig config, SmsCodeMessage message) {
        try {
            Files.createDirectories(outboxDir);
            String safeTraceId = message.traceId() == null
                    ? "unknown"
                    : message.traceId().replaceAll("[^A-Za-z0-9_-]", "_");
            String fileName = Instant.now().toEpochMilli() + "-" + safeTraceId + ".txt";
            String content = "phone=" + message.phone() + "\n"
                    + "code=" + message.code() + "\n"
                    + "expiresAt=" + message.expiresAt() + "\n"
                    + "traceId=" + message.traceId() + "\n\n"
                    + message.body() + "\n";
            Files.writeString(outboxDir.resolve(fileName), content, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw AuthenticationException.channelFailure(AuthenticationPluginErrors.SMS_SEND_FAILED);
        }
    }

    Path outboxDir() {
        return outboxDir;
    }
}
