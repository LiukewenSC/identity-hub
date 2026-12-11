package com.cu.identityhub.host.permission.internal;

import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;

/**
 * 权限模块内部的通用字段校验。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class Validation {

    private Validation() {
    }

    /**
     * 校验必填文本并返回去空白后的值。
     *
     * @param value     文本
     * @param field     字段名
     * @param maxLength 最大长度
     * @return 去空白后的文本
     * @throws PermissionException 为空或超长时抛出
     */
    public static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw invalid(field, "REQUIRED");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw invalid(field, "TOO_LONG");
        }
        return trimmed;
    }

    /**
     * 校验可选文本并返回去空白后的值；空白转为 null。
     *
     * @param value     文本
     * @param field     字段名
     * @param maxLength 最大长度
     * @return 去空白后的文本或 null
     * @throws PermissionException 超长时抛出
     */
    public static String optionalText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw invalid(field, "TOO_LONG");
        }
        return trimmed;
    }

    /**
     * 校验必填 ID。
     *
     * @param value  ID
     * @param field  字段名
     * @return 原 ID
     * @throws PermissionException 为空或非正数时抛出
     */
    public static long requireId(Long value, String field) {
        if (value == null || value <= 0) {
            throw invalid(field, "REQUIRED");
        }
        return value;
    }

    private static PermissionException invalid(String field, String error) {
        return new PermissionException(PermissionSystemErrors.INVALID_FIELD, field,
                field + ": " + error);
    }
}
