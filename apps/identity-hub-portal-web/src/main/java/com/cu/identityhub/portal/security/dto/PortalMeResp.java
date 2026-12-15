package com.cu.identityhub.portal.security.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 当前门户登录人：只暴露工号、展示名与头像引用，不包含任何令牌材料。
 *
 * @param sub 登录人 subject（工号）
 * @param name 登录人展示名
 * @param avatarFileId 头像文件 ID，未设置头像时为空
 * @author kewen
 * @since 2026-12-11
 */
public record PortalMeResp(String sub, String name, @JsonLongString Long avatarFileId) {
}
