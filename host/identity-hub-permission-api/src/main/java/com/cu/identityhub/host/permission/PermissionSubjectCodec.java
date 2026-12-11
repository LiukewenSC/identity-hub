package com.cu.identityhub.host.permission;

import java.util.ArrayList;
import java.util.List;

/**
 * 主体表达式编解码器：按标识（类型）分派解析，只负责格式、类型和 code 字符校验，
 * 不解析用户、部门或角色是否存在。权限域与应用准入共用同一语法与本解析器。
 *
 * <p>段序：第一段恒为类型；`USER`/`DEPT`/`RELATIONDEPT` 只带自身 code；
 * `ROLE` 的系统 code 在第 2 段；`DEPT_ROLE` 的系统 code 在第 3 段（部门 code 之后、角色 code 之前）。</p>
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
     * @return 解析结果（非角色型 systemCode 为 null）
     * @throws PermissionException 格式、类型、段数或 code 非法时抛出
     */
    public static PermissionSubject parse(String value) {
        if (value == null || value.isBlank()) {
            throw invalid("subject", "REQUIRED");
        }
        String[] parts = value.split(SEPARATOR, -1);
        PermissionSubjectType type;
        try {
            type = PermissionSubjectType.valueOf(parts[0]);
        } catch (IllegalArgumentException e) {
            throw invalid("subject.type", "UNKNOWN_TYPE");
        }
        int expected = 1 + type.codeCount() + (type.requiresSystemCode() ? 1 : 0);
        if (parts.length != expected) {
            throw invalid("subject", "CODE_COUNT_MISMATCH");
        }
        for (int i = 1; i < parts.length; i++) {
            AuthzCode.requireValid(parts[i], "subject.part[" + i + "]");
        }
        return switch (type) {
            case USER, DEPT, RELATIONDEPT -> new PermissionSubject(null, type, List.of(parts[1]));
            case ROLE -> new PermissionSubject(parts[1], type, List.of(parts[2]));
            case DEPT_ROLE -> new PermissionSubject(parts[2], type, List.of(parts[1], parts[3]));
        };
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
        if (subject.systemCode() != null) {
            AuthzCode.requireValid(subject.systemCode(), "subject.systemCode");
        }
        List<String> codes = new ArrayList<>(subject.codes());
        for (int i = 0; i < codes.size(); i++) {
            AuthzCode.requireValid(codes.get(i), "subject.code[" + i + "]");
        }
        return subject.value();
    }

    private static PermissionException invalid(String field, String error) {
        return new PermissionException(PermissionSystemErrors.INVALID_SUBJECT, field, field + ": " + error);
    }
}
