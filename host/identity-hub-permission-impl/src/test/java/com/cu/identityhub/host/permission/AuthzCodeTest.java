package com.cu.identityhub.host.permission;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证统一授权 code 的字符规则和长度边界。
 *
 * @author kewen
 * @since 2026-12-10
 */
class AuthzCodeTest {

    @Test
    void acceptsStableCodesAndRejectsColon() {
        assertThat(AuthzCode.isValid("hr")).isTrue();
        assertThat(AuthzCode.isValid("D001")).isTrue();
        assertThat(AuthzCode.isValid("E0001")).isTrue();
        assertThat(AuthzCode.isValid("platform-admin")).isTrue();
        assertThat(AuthzCode.isValid("admin.user.read")).isTrue();
        assertThat(AuthzCode.isValid("a".repeat(64))).isTrue();

        assertThat(AuthzCode.isValid(null)).isFalse();
        assertThat(AuthzCode.isValid("")).isFalse();
        assertThat(AuthzCode.isValid("has:colon")).isFalse();
        assertThat(AuthzCode.isValid("-leading")).isFalse();
        assertThat(AuthzCode.isValid("trailing.")).isFalse();
        assertThat(AuthzCode.isValid("a".repeat(65))).isFalse();

        assertThatThrownBy(() -> AuthzCode.requireValid("has:colon", "code"))
                .isInstanceOf(PermissionException.class)
                .extracting("code")
                .isEqualTo("INVALID_CODE");
    }
}
