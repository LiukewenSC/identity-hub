package com.cu.identityhub.kernel.login.api.dto;

/**
 * 开始第一步认证的响应：携带跳转认证的 URL 与认证轨迹 ID。
 *
 * @param locationURL 跳转目标 URL（跳转型认证源返回完整跳转地址，内联型为空由前端渲染表单响应）
 * @param traceId     认证轨迹 ID，后续认证提交时回传
 * @author kewen
 * @since 2026-09-25
 */
public record BeginAuthResp(String locationURL, String traceId) {
}
