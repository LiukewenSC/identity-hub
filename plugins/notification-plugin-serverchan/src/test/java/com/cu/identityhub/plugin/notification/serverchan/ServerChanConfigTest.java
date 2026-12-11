package com.cu.identityhub.plugin.notification.serverchan;

import com.cu.identityhub.plugin.notification.core.model.NotificationPluginException;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * 验证 ServerChan 配置解析、SendKey 校验、uid 推导和错误不泄露密钥。
 *
 * @author kewen
 * @since 2026-12-09
 */
class ServerChanConfigTest {

    /** 测试用合法 SendKey；token 为固定假值，不代表真实凭据。 */
    private static final String SEND_KEY = "scx-10001-AbCdEfGhIjKlMnOpQrStUvWx";

    @Test
    void parsesConfigAndDerivesEndpointFromSendKey() {
        ServerChanConfig config = ServerChanConfig.fromJson("""
                {"sendKey":"%s","tags":["prod","backup"],"timeoutMillis":8000}
                """.formatted(SEND_KEY));

        assertThat(config.getSendKey()).isEqualTo(SEND_KEY);
        assertThat(config.getUid()).isEqualTo("10001");
        assertThat(config.endpoint()).isEqualTo(
                URI.create("https://10001.max.ft07.com/v1/send"));
        assertThat(config.getTags()).containsExactly("prod", "backup");
        assertThat(config.getTimeoutMillis()).isEqualTo(8000);
    }

    @Test
    void appliesDefaultTimeoutAndEmptyTags() {
        ServerChanConfig config = ServerChanConfig.fromJson("""
                {"sendKey":"%s"}
                """.formatted(SEND_KEY));

        assertThat(config.getTimeoutMillis()).isEqualTo(5000);
        assertThat(config.getTags()).isEmpty();
    }

    @Test
    void rejectsMalformedSendKeys() {
        List<String> invalidKeys = List.of(
                "sct-10001-AbCdEfGhIjKlMnOpQrStUvWx",
                "SCX-10001-AbCdEfGhIjKlMnOpQrStUvWx",
                "scx--AbCdEfGhIjKlMnOpQrStUvWx",
                "scx-10001-AbCdEfGhIjKlMnOpQrStUvW",
                "scx-10001-AbCdEfGhIjKlMnOpQrStUvWx!",
                "scx-10001-AbCd-EfGh-IjKl-MnOpQrStUvWx");

        for (String invalidKey : invalidKeys) {
            NotificationPluginException exception = catchThrowableOfType(
                    () -> ServerChanConfig.fromJson("""
                            {"sendKey":"%s"}
                            """.formatted(invalidKey)),
                    NotificationPluginException.class);

            assertThat(exception).isNotNull();
            assertThat(exception.getCode()).isEqualTo("INVALID_NOTIFICATION_SOURCE_CONFIG");
            assertThat(exception.getMessage() == null ? "" : exception.getMessage())
                    .doesNotContain(invalidKey);
        }
    }

    @Test
    void rejectsTimeoutOutsideAllowedRange() {
        assertInvalidConfig("""
                {"sendKey":"%s","timeoutMillis":999}
                """.formatted(SEND_KEY));
        assertInvalidConfig("""
                {"sendKey":"%s","timeoutMillis":60001}
                """.formatted(SEND_KEY));
        assertInvalidConfig("""
                {"sendKey":"%s","timeoutMillis":"5000"}
                """.formatted(SEND_KEY));
    }

    @Test
    void rejectsMissingSendKeyAndNonObjectPayload() {
        assertInvalidConfig("""
                {"tags":["prod"]}
                """);
        assertInvalidConfig("[]");
        assertInvalidConfig("not-json");
    }

    @Test
    void rejectsBlankTagItems() {
        assertInvalidConfig("""
                {"sendKey":"%s","tags":["prod",""]}
                """.formatted(SEND_KEY));
        assertInvalidConfig("""
                {"sendKey":"%s","tags":"prod|backup"}
                """.formatted(SEND_KEY));
    }

    private void assertInvalidConfig(String json) {
        NotificationPluginException exception = catchThrowableOfType(
                () -> ServerChanConfig.fromJson(json), NotificationPluginException.class);

        assertThat(exception).isNotNull();
        assertThat(exception.getCode()).isEqualTo("INVALID_NOTIFICATION_SOURCE_CONFIG");
        assertThat(exception.getMessage() == null ? "" : exception.getMessage())
                .doesNotContain(SEND_KEY);
    }
}
