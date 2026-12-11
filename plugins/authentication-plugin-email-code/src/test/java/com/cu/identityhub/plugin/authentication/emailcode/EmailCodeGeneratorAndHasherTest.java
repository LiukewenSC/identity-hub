package com.cu.identityhub.plugin.authentication.emailcode;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证验证码生成与哈希：长度/字符集、随机盐与常量时间比较的前提条件。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailCodeGeneratorAndHasherTest {

    private final EmailCodeGenerator generator = new EmailCodeGenerator();
    private final EmailCodeHasher hasher = new EmailCodeHasher();

    @Test
    void generatesNumericCodesOfConfiguredLength() {
        for (int length : new int[]{4, 6, 8}) {
            String code = generator.generate(length);
            assertThat(code).hasSize(length).matches("\\d+");
        }
    }

    @Test
    void generatedCodesAreNotAllIdentical() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 20; i++) {
            codes.add(generator.generate(6));
        }
        assertThat(codes).hasSizeGreaterThan(1);
    }

    @Test
    void hashesAreSaltedAndDoNotContainPlaintext() {
        String saltOne = hasher.newSalt();
        String saltTwo = hasher.newSalt();
        String code = "123456";

        String first = hasher.hash(saltOne, code);
        String second = hasher.hash(saltTwo, code);

        assertThat(saltOne).isNotEqualTo(saltTwo);
        assertThat(first).hasSize(64).isNotEqualTo(code);
        assertThat(second).hasSize(64).isNotEqualTo(first);
        assertThat(hasher.matches(saltOne, code, first)).isTrue();
        assertThat(hasher.matches(saltOne, "654321", first)).isFalse();
        assertThat(hasher.matches(saltTwo, code, first)).isFalse();
    }

    @Test
    void rejectsNullInputsWhenMatching() {
        assertThat(hasher.matches(null, "123456", "hash")).isFalse();
        assertThat(hasher.matches("salt", null, "hash")).isFalse();
        assertThat(hasher.matches("salt", "123456", null)).isFalse();
    }
}
