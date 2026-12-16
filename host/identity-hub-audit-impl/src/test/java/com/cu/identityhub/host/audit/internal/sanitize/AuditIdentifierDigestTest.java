package com.cu.identityhub.host.audit.internal.sanitize;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证审计标识摘要的已知向量、空值口径与掩码规则。
 *
 * @author kewen
 * @since 2026-12-16
 */
class AuditIdentifierDigestTest {

    @Test
    void digestMatchesKnownSha256Vector() {
        // "abc" 的 SHA-256 已知向量，用于钉住摘要算法与小写十六进制编码不漂移。
        assertThat(AuditIdentifierDigest.digest("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
                .hasSize(64)
                .matches("[0-9a-f]{64}")
                .isNotEqualTo("abc");
    }

    @Test
    void digestPreservesNullAndBlankHandling() {
        assertThat(AuditIdentifierDigest.digest(null)).isNull();
        assertThat(AuditIdentifierDigest.digest("   ")).isEmpty();
        assertThat(AuditIdentifierDigest.digest("  abc  "))
                .isEqualTo(AuditIdentifierDigest.digest("abc"));
    }

    @Test
    void maskKeepsFirstEightAndLastFourForLongValues() {
        String stored = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        assertThat(AuditIdentifierDigest.mask(stored)).isEqualTo("01234567…cdef");
        assertThat(AuditIdentifierDigest.mask(null)).isNull();
    }

    @Test
    void maskFullyMasksShortValues() {
        assertThat(AuditIdentifierDigest.mask("LS_short")).isEqualTo("***");
        assertThat(AuditIdentifierDigest.mask("123456789012")).isEqualTo("***");
        // 恰好 13 字符时前后片段不重叠，按前 8 + … + 后 4 输出。
        assertThat(AuditIdentifierDigest.mask("1234567890123")).isEqualTo("12345678…0123");
    }

    @Test
    void maskIsIdempotent() {
        String masked = AuditIdentifierDigest.mask("0123456789abcdef0123456789abcdef");
        assertThat(AuditIdentifierDigest.mask(masked)).isEqualTo(masked);
        assertThat(AuditIdentifierDigest.mask("***")).isEqualTo("***");
    }
}
