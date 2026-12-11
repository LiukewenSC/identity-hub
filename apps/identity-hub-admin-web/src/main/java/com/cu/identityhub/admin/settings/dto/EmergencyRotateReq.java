package com.cu.identityhub.admin.settings.dto;

/**
 * 紧急轮转请求。
 *
 * @param reason 紧急原因，例如 PRIVATE_KEY_LEAK、SUSPECTED_LEAK、COMPLIANCE、OTHER
 * @author kewen
 * @since 2026-12-10
 */
public record EmergencyRotateReq(String reason) {
}
