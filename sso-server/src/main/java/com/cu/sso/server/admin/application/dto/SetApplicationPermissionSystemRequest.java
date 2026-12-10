package com.cu.sso.server.admin.application.dto;

import com.cu.sso.core.json.JsonLongString;

/**
 * 设置或清除应用实例权限系统绑定的请求。
 *
 * @param systemId 权限系统 ID；为空表示清除绑定
 * @author kewen
 * @since 2026-12-10
 */
public record SetApplicationPermissionSystemRequest(@JsonLongString Long systemId) {
}
