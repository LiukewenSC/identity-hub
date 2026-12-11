package com.cu.identityhub.host.permission;

import java.util.ArrayList;
import java.util.List;

/**
 * 主体表达式编解码器：只负责格式、类型和 code 字符校验，不解析用户、部门或角色是否存在。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class PermissionSubjectCodec {

    /** 段分隔符；code 规则禁止冒号，因此不会与 code 冲突。 */
    private static final String SEPARATOR = ":";

    private PermissionSubjectCodec() {
    }

    /**
     * 解析主体表达式。
     *
     * @param value 主体表达式
     * @return 解析结果
     * @throws PermissionException 格式、类型、段数或 code 非法时抛出
     */
    public static PermissionSubject parse(String value) {
        if (value == null || value.isBlank()) {
            throw invalid("subject", "REQUIRED");
        }
        String[] parts = value.split(SEPARATOR, -1);
        if (parts.length < 3) {
            throw invalid("subject", "INVALID_FORMAT");
        }
        AuthzCode.requireValid(parts[0], "subject.systemCode");
        PermissionSubjectType type;
        try {
            type = PermissionSubjectType.valueOf(parts[1]);
        } catch (IllegalArgumentException e) {
            throw invalid("subject.type", "UNKNOWN_TYPE");
        }
        if (parts.length != type.codeCount() + 2) {
            throw invalid("subject", "CODE_COUNT_MISMATCH");
        }
        List<String> codes = new ArrayList<>(type.codeCount());
        for (int i = 2; i < parts.length; i++) {
            AuthzCode.requireValid(parts[i], "subject.code[" + (i - 2) + "]");
            codes.add(parts[i]);
        }
        return new PermissionSubject(parts[0], type, codes);
    }

    /**
     * 格式化主体表达式。
     *
     * @param subject 主体
     * @return 标准主体表达式
     * @throws PermissionException code 非法时抛出
     */
    public static String format(PermissionSubject subject) {
        if (subject == null) {
            throw invalid("subject", "REQUIRED");
        }
        AuthzCode.requireValid(subject.systemCode(), "subject.systemCode");
        for (int i = 0; i < subject.codes().size(); i++) {
            AuthzCode.requireValid(subject.codes().get(i), "subject.code[" + i + "]");
        }
        return subject.value();
    }

    private static PermissionException invalid(String field, String error) {
        return new PermissionException(PermissionSystemErrors.INVALID_SUBJECT, field,
                field + ": " + error);
    }
}
