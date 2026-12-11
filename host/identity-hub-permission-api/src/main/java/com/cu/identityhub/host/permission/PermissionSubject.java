package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 主体表达式：`<systemCode>:<TYPE>:<code>[:<code>]`。
 *
 * @param systemCode 权限系统 code
 * @param type       主体类型
 * @param codes      主体 code 段
 * @author kewen
 * @since 2026-12-10
 */
public record PermissionSubject(String systemCode, PermissionSubjectType type, List<String> codes) {

    /**
     * 校验并复制主体字段。
     *
     * @throws IllegalArgumentException 字段为空或 code 段数不匹配时抛出
     */
    public PermissionSubject {
        if (systemCode == null || type == null || codes == null) {
            throw new IllegalArgumentException("subject fields are required");
        }
        if (codes.size() != type.codeCount()) {
            throw new IllegalArgumentException("subject code count does not match type");
        }
        codes = List.copyOf(codes);
    }

    /** 返回标准主体表达式。 */
    public String value() {
        return systemCode + ":" + type.name() + ":" + String.join(":", codes);
    }
}
