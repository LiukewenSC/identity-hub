package com.cu.identityhub.host.permission;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证主体表达式（类型打头）的解析、格式化和错误类型。
 *
 * @author kewen
 * @since 2026-12-10
 */
class PermissionSubjectCodecTest {

    @Test
    void parsesAndFormatsEverySubjectType() {
        assertSubject("USER:E0001", null, PermissionSubjectType.USER, List.of("E0001"));
        assertSubject("ROLE:hr:admin", "hr", PermissionSubjectType.ROLE, List.of("admin"));
        assertSubject("DEPT:D001", null, PermissionSubjectType.DEPT, List.of("D001"));
        assertSubject("RELATIONDEPT:D001", null, PermissionSubjectType.RELATIONDEPT, List.of("D001"));
        assertSubject("DEPT_ROLE:D001:hr:admin", "hr", PermissionSubjectType.DEPT_ROLE, List.of("D001", "admin"));
    }

    @Test
    void rejectsUnknownTypeSegmentCountAndColonInCode() {
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("GROUP:D001"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("ROLE:admin"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("DEPT_ROLE:D001:admin"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("USER:E0001:hr"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("ROLE:hr:ad:min"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse(null))
                .isInstanceOf(PermissionException.class);
    }

    @Test
    void rejectsLegacySystemFirstFormat() {
        // 旧格式（系统段打头）不再被接受：首段不是合法类型即拒绝。
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("hr:ROLE:admin"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("hr:USER:E0001"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("hr:DEPT_ROLE:D001:admin"))
                .isInstanceOf(PermissionException.class);
    }

    private void assertSubject(String value, String systemCode, PermissionSubjectType type, List<String> codes) {
        PermissionSubject subject = PermissionSubjectCodec.parse(value);
        assertThat(subject.systemCode()).isEqualTo(systemCode);
        assertThat(subject.type()).isEqualTo(type);
        assertThat(subject.codes()).containsExactlyElementsOf(codes);
        assertThat(PermissionSubjectCodec.format(subject)).isEqualTo(value);
    }
}
