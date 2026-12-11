package com.cu.identityhub.portal.security.dto;

/**
 * 门户登录换码请求：回调页把授权码与发起时保存的校验值一并提交，服务端不保存发起状态。
 *
 * @param code 授权码
 * @param state 回调携带的 state
 * @param expectedState 发起时保存在浏览器中的 state
 * @param nonce 发起时生成的随机数
 * @param redirectUri 发起授权时使用的回调地址
 * @author kewen
 * @since 2026-12-11
 */
public record PortalExchangeReq(String code, String state, String expectedState, String nonce, String redirectUri) {
}
