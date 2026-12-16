package com.cu.identityhub.core.file;

/**
 * 一张已读取图片的内容：字节、嗅探内容类型与摘要，供各取流方组装响应头与写出体。
 *
 * @param content     图片字节
 * @param contentType 嗅探得到的图片内容类型（image/png、image/jpeg 或 image/webp）
 * @param sha256Hex   内容 sha256 十六进制摘要（小写），用于 ETag
 * @author kewen
 * @since 2026-12-16
 */
public record ImageContent(byte[] content, String contentType, String sha256Hex) {
}
