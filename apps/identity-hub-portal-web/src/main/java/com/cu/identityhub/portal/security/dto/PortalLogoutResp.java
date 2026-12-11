package com.cu.identityhub.portal.security.dto;

/**
 * 门户登出结果：浏览器应整页跳转的 OP 登出地址（标准 RP 发起登出）。
 *
 * @param redirectUri OP 登出端点地址；会话已不存在或无可用登出地址时为空，前端回退本地跳转
 * @author kewen
 * @since 2026-12-12
 */
public record PortalLogoutResp(String redirectUri) {
}
