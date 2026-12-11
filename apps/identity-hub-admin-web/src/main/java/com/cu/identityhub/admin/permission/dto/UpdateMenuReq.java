package com.cu.identityhub.admin.permission.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 修改菜单请求；code 不可修改。
 *
 * @param parentId      父菜单 ID，0 表示根，为空表示不修改
 * @param name          展示名称
 * @param type          菜单类型
 * @param path          前端路由路径
 * @param redirect      重定向路径
 * @param component     前端组件名
 * @param icon          图标
 * @param sortOrder     排序值
 * @param hidden        是否隐藏于侧栏
 * @param meta          前端元信息 JSON
 * @param functionId    关联功能 ID，为空表示不修改
 * @param operationCode 关联操作码，为空表示不修改
 * @param description   描述
 * @author kewen
 * @since 2026-12-10
 */
public record UpdateMenuReq(
        @JsonLongString Long parentId,
        String name,
        String type,
        String path,
        String redirect,
        String component,
        String icon,
        Integer sortOrder,
        Boolean hidden,
        String meta,
        @JsonLongString Long functionId,
        String operationCode,
        String description) {
}
