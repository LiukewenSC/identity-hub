package com.cu.identityhub.kernel.login.api.dto;

/**
 * 门户自助设密请求体：已设密码的用户改密时须带旧密码，新设密码时旧密码可空。
 *
 * @param oldPassword 旧密码明文，尚无密码时可空
 * @param newPassword 新密码明文，仅本次请求内存中存在
 * @author kewen
 * @since 2026-12-12
 */
public record SetPasswordReq(String oldPassword, String newPassword) {
}
