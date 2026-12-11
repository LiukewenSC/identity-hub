package com.cu.identityhub.admin.permission.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 功能资源视图响应。
 *
 * @param id          功能 ID
 * @param systemId    所属权限系统 ID
 * @param code        功能 code
 * @param name        展示名称
 * @param description 描述
 * @param operations  操作目录
 * @param enabled     是否启用
 * @param deleted     是否软删除
 * @param createdAt   创建时间，毫秒
 * @param updatedAt   更新时间，毫秒
 * @author kewen
 * @since 2026-12-10
 */
public record FunctionResp(
        @JsonLongString long id,
        @JsonLongString long systemId,
        String code,
        String name,
        String description,
        List<FunctionOperationResp> operations,
        boolean enabled,
        boolean deleted,
        long createdAt,
        long updatedAt) {
}
