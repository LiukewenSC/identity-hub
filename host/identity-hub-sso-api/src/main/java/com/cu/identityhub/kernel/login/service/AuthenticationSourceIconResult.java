package com.cu.identityhub.kernel.login.service;

/**
 * 认证源有效图片的解析结果（内部步骤）：自定义图或插件默认图的字节与响应头材料。
 *
 * @param content     图片字节
 * @param contentType 嗅探得到的图片内容类型
 * @param sha256Hex   内容 sha256 十六进制摘要，用于 ETag 条件请求
 * @author kewen
 * @since 2026-12-16
 */
public record AuthenticationSourceIconResult(byte[] content, String contentType, String sha256Hex) {
}
