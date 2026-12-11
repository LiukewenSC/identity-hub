package com.cu.identityhub.host.permission;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证主体表达式的解析、格式化和错误类型。
 *
 * @author kewen
 * @since 2026-12-10
 */
class PermissionSubjectCodecTest {

    @Test
    void parsesAndFormatsEverySubjectType() {
        assertSubject("hr:USER:E0001", PermissionSubjectType.USER, List.of("E0001"));
        assertSubject("hr:ROLE:admin", PermissionSubjectType.ROLE, List.of("admin"));
        assertSubject("hr:DEPT:D001", PermissionSubjectType.DEPT, List.of("D001"));
        assertSubject("hr:RELATIONDEPT:D001", PermissionSubjectType.RELATIONDEPT, List.of("D001"));
        assertSubject("hr:DEPT_ROLE:D001:admin", PermissionSubjectType.DEPT_ROLE, List.of("D001", "admin"));
    }

    @Test
    void rejectsUnknownTypeSegmentCountAndColonInCode() {
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("hr:GROUP:D001"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("hr:ROLE"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("hr:DEPT_ROLE:D001"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("hr:USER:E0001:extra"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse("hr:ROLE:ad:min"))
                .isInstanceOf(PermissionException.class);
        assertThatThrownBy(() -> PermissionSubjectCodec.parse(null))
                .isInstanceOf(PermissionException.class);
    }

    private void assertSubject(String value, PermissionSubjectType type, List<String> codes) {
        PermissionSubject subject = PermissionSubjectCodec.parse(value);
        assertThat(subject.systemCode()).isEqualTo("hr");
        assertThat(subject.type()).isEqualTo(type);
        assertThat(subject.codes()).containsExactlyElementsOf(codes);
        assertThat(PermissionSubjectCodec.format(subject)).isEqualTo(value);
    }
}
