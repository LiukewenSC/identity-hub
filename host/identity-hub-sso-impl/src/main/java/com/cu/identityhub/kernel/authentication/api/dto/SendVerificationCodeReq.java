package com.cu.identityhub.kernel.authentication.api.dto;

/**
 * 发送验证码的请求。目标地址字段名为 destination，邮箱与手机号共用，
 * 不使用 email/phone 双字段。发送阶段不回传验证码本身。
 *
 * @param traceId      认证轨迹 ID
 * @param destination  验证码目标地址（邮箱或手机号，由当前认证源解释）
 * @author kewen
 * @since 2026-12-07
 */
public record SendVerificationCodeReq(String traceId, String destination) {
}
