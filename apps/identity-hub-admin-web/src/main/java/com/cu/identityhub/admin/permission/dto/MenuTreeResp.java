package com.cu.identityhub.admin.permission.dto;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 菜单树节点响应。
 *
 * @param id            菜单 ID
 * @param systemId      所属权限系统 ID
 * @param parentId      父菜单 ID；0 表示根
 * @param code          菜单 code
 * @param name          展示名称
 * @param type          菜单类型
 * @param path          前端路由路径
 * @param redirect      重定向路径
 * @param component     前端组件名
 * @param icon          图标
 * @param sortOrder     排序值
 * @param hidden        是否隐藏于侧栏
 * @param meta          前端元信息 JSON
 * @param functionId    关联功能 ID
 * @param operationCode 关联操作码
 * @param description   描述
 * @param deleted       是否软删除
 * @param createdAt     创建时间，毫秒
 * @param updatedAt     更新时间，毫秒
 * @param children      子节点
 * @author kewen
 * @since 2026-12-10
 */
public record MenuTreeResp(
        @JsonLongString long id,
        @JsonLongString long systemId,
        @JsonLongString Long parentId,
        String code,
        String name,
        String type,
        String path,
        String redirect,
        String component,
        String icon,
        int sortOrder,
        boolean hidden,
        String meta,
        @JsonLongString Long functionId,
        String operationCode,
        String description,
        boolean deleted,
        long createdAt,
        long updatedAt,
        List<MenuTreeResp> children) {
}
