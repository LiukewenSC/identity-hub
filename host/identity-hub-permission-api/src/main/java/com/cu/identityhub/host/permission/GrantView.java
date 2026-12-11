package com.cu.identityhub.host.permission;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 功能授权视图。
 *
 * @param id            授权 ID
 * @param systemId      所属权限系统 ID
 * @param functionId    功能 ID
 * @param functionCode  功能 code
 * @param operationCode 操作码
 * @param subject       主体表达式
 * @param description   描述
 * @param createdAt     创建时间，毫秒
 * @param updatedAt     更新时间，毫秒
 * @author kewen
 * @since 2026-12-10
 */
public record GrantView(
        @JsonLongString long id,
        @JsonLongString long systemId,
        @JsonLongString long functionId,
        String functionCode,
        String operationCode,
        String subject,
        String description,
        long createdAt,
        long updatedAt) {
}
