package com.cu.identityhub.kernel.login.api.dto;

import java.util.List;

/**
 * 登出响应。
 *
 * @param redirectUri   登出后的跳转地址，固定为 /sp/index.html
 * @param spLogoutUrls  需要通知登出的 SP 地址列表，固定为空列表
 * @author kewen
 * @since 2026-09-25
 */
public record LogoutResp(String redirectUri, List<String> spLogoutUrls) {
}
