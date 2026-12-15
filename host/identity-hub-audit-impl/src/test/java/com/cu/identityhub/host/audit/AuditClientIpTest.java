package com.cu.identityhub.host.audit;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证客户端 IP 纯函数的转发头与回退口径。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AuditClientIpTest {

    @Test
    void prefersFirstForwardedSegment() {
        assertThat(AuditClientIp.resolve("203.0.113.7, 10.0.0.2, 10.0.0.3", "192.0.2.1"))
                .isEqualTo("203.0.113.7");
    }

    @Test
    void skipsEmptyAndUnknownForwardedSegments() {
        assertThat(AuditClientIp.resolve(", 203.0.113.7", "192.0.2.1")).isEqualTo("203.0.113.7");
        assertThat(AuditClientIp.resolve("unknown, 203.0.113.8", "192.0.2.1")).isEqualTo("203.0.113.8");
        assertThat(AuditClientIp.resolve("unknown", "192.0.2.1")).isEqualTo("192.0.2.1");
        assertThat(AuditClientIp.resolve(", ,", "192.0.2.1")).isEqualTo("192.0.2.1");
    }

    @Test
    void fallsBackToRemoteAddrWhenForwardedMissingOrBlank() {
        assertThat(AuditClientIp.resolve(null, "192.0.2.1")).isEqualTo("192.0.2.1");
        assertThat(AuditClientIp.resolve("  ", "192.0.2.1")).isEqualTo("192.0.2.1");
    }

    @Test
    void returnsNullWhenBothMissing() {
        assertThat(AuditClientIp.resolve(null, null)).isNull();
    }
}
