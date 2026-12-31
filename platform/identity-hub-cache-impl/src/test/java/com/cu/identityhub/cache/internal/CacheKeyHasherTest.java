package com.cu.identityhub.cache.internal;

import com.cu.identityhub.cache.CacheKeyHasher;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 敏感 key 摘要工具测试。
 *
 * @author kewen
 * @since 2026-12-08
 */
class CacheKeyHasherTest {

    @Test
    void sha256IsDeterministicAndHidesRawValue() {
        CacheKeyHasher hasher = new CacheKeyHasher("");
        String first = hasher.sha256("authorization-code");
        String second = hasher.sha256("authorization-code");

        assertThat(first).isEqualTo(second);
        assertThat(first).doesNotContain("authorization-code");
        assertThat(first).doesNotContain("+").doesNotContain("/").doesNotContain("=");
    }

    @Test
    void differentValuesProduceDifferentDigests() {
        CacheKeyHasher hasher = new CacheKeyHasher("");

        assertThat(hasher.sha256("a")).isNotEqualTo(hasher.sha256("b"));
    }

    @Test
    void hmacRequiresSecretAndUsesIt() {
        CacheKeyHasher withoutSecret = new CacheKeyHasher("");
        CacheKeyHasher first = new CacheKeyHasher("secret-one");
        CacheKeyHasher second = new CacheKeyHasher("secret-two");

        assertThatThrownBy(() -> withoutSecret.hmacSha256("phone"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(first.hmacSha256("phone")).isEqualTo(first.hmacSha256("phone"));
        assertThat(first.hmacSha256("phone")).isNotEqualTo(second.hmacSha256("phone"));
        assertThat(first.hmacSha256("phone")).doesNotContain("phone");
    }
}
